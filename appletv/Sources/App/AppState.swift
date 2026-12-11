import Foundation
import SwiftUI
import GlzTVCore

@MainActor
final class AppState: ObservableObject {
    static let appVersion: String = {
        Bundle.main.infoDictionary?["CFBundleShortVersionString"] as? String ?? "1.50.6.01"
    }()

    let client = GlzHubClient()
    let player = LivePlayerController()

    // MARK: - Auth & Pairing
    @Published var isPaired: Bool = false
    @Published var pairingCode: String = ""
    @Published var pairingStatus: String = "Connecting to GLZ Hub…"
    @Published var deviceName: String = "Apple TV"
    @Published var viewerName: String = "Viewer"

    // MARK: - Navigation & Continuous Live State
    @Published var activeTab: AppTab = .home
    @Published var playerFullscreen: Bool = false
    @Published var activeLiveChannel: Channel?
    @Published var activeMovie: MovieItem?
    @Published var activeRadioStation: RadioStation?
    @Published var isRadioPlaying: Bool = false

    // MARK: - Catalog & Metadata
    @Published var channels: [Channel] = []
    @Published var movies: [MovieItem] = []
    @Published var radioStations: [RadioStation] = []
    @Published var guideSummaries: [String: GuideSummary] = [:]
    @Published var guideError: String?
    @Published var selectedChannelSchedule: [Programme] = []
    @Published var sportsGames: [SportsGame] = []
    @Published var weather: WeatherSnapshot?
    @Published var weatherLocation: String = "San Juan"
    @Published var branding: HomeBrandingProfile?

    // MARK: - Subscriber Cloud Sync
    @Published var syncState = SubscriberSyncState()
    @Published var activeReminderBanner: ProgramReminder?
    @Published var toastMessage: String?

    // MARK: - Preferences
    @Published var captionsEnabled: Bool = false
    @Published var captionsLanguage: String = "en"
    @Published var isSyncing: Bool = false

    private var deviceToken: String?
    private var defaultHeaders: [String: String] = [:]
    private var pairingTask: Task<Void, Never>?
    private var backgroundLoopTask: Task<Void, Never>?
    private var firedReminderIds = Set<String>()
    private var lastVodSyncEpoch: TimeInterval = 0
    private var toastTask: Task<Void, Never>?

    var liveStreamActive: Bool {
        activeLiveChannel != nil && activeMovie == nil
    }

    var livePresentation: LivePresentationMode {
        if activeMovie != nil && playerFullscreen { return .fullscreen }
        return resolveLivePresentation(
            playerFullscreen: playerFullscreen,
            liveStreamActive: liveStreamActive,
            activeTab: activeTab
        )
    }

    var favoriteSet: Set<String> {
        Set(syncState.favorites.map { $0.lowercased() })
    }

    init() {
        loadLocalSyncCache()
        player.onVodTimeTick = { [weak self] sec, dur in
            self?.handleVodProgressTick(positionSec: sec, durationSec: dur)
        }
        player.onPlaybackEnded = { [weak self] in
            self?.handlePlaybackEnded()
        }
        if let savedToken = KeychainStore.string(forKey: "device_token"), !savedToken.isEmpty {
            deviceToken = savedToken
            isPaired = true
            Task { await bootstrapPairedSession() }
        } else {
            Task { await startPairingFlow() }
        }
    }

    // MARK: - Pairing Lifecycle

    func startPairingFlow() async {
        pairingTask?.cancel()
        isPaired = false
        pairingStatus = "Requesting pairing code from GLZ Hub…"
        let installId = KeychainStore.installationId()
        do {
            let response = try await client.enroll(
                installationId: installId,
                model: "Apple TV",
                appVersion: Self.appVersion
            )
            pairingCode = response.pairingCode
            deviceToken = response.deviceToken
            KeychainStore.set(response.deviceToken, forKey: "device_token")
            pairingStatus = "Enter this code in GLZ Hub (glzhub.glztech.com/pair) and choose a TV playlist."
            pollUntilClaimed(token: response.deviceToken)
        } catch {
            pairingStatus = "Could not connect to GLZ Hub: \(error.localizedDescription)"
        }
    }

    private func pollUntilClaimed(token: String) {
        pairingTask?.cancel()
        pairingTask = Task {
            while !Task.isCancelled {
                try? await Task.sleep(nanoseconds: 4_000_000_000)
                if Task.isCancelled { break }
                do {
                    let config = try await client.fetchConfig(token: token)
                    await MainActor.run {
                        self.isPaired = true
                        self.pairingCode = ""
                    }
                    await applyConfigAndRefresh(config: config, token: token)
                    startBackgroundTimers()
                    break
                } catch GlzHubError.unauthorized {
                    continue
                } catch {
                    continue
                }
            }
        }
    }

    func unpairDevice() {
        pairingTask?.cancel()
        backgroundLoopTask?.cancel()
        stopLivePlayback()
        stopRadio()
        KeychainStore.set(nil, forKey: "device_token")
        deviceToken = nil
        channels = []
        movies = []
        radioStations = []
        guideSummaries = [:]
        isPaired = false
        Task { await startPairingFlow() }
    }

    // MARK: - Sync & Bootstrap

    func bootstrapPairedSession() async {
        guard let token = deviceToken else { return }
        await syncNow()
        startBackgroundTimers()
    }

    func syncNow() async {
        guard let token = deviceToken, !isSyncing else { return }
        isSyncing = true
        defer { isSyncing = false }
        do {
            let config = try await client.fetchConfig(token: token)
            await applyConfigAndRefresh(config: config, token: token)
        } catch GlzHubError.unauthorized {
            showToast("Device unpaired in GLZ Hub — generating new code")
            unpairDevice()
        } catch {
            showToast("Sync error: \(error.localizedDescription)")
        }
    }

    private func applyConfigAndRefresh(config: DeviceConfigResponse, token: String) async {
        deviceName = config.deviceName ?? "Apple TV"
        viewerName = config.guestName ?? "Viewer"
        defaultHeaders = config.requestHeaders ?? [:]
        movies = config.movies ?? []
        branding = config.guestExperience
        if let loc = config.weatherLocation, !loc.trimmingCharacters(in: .whitespaces).isEmpty {
            weatherLocation = loc
        }
        if let cap = config.captionsEnabled { captionsEnabled = cap }
        if let lang = config.captionsLanguage, !lang.isEmpty { captionsLanguage = lang }

        if let playlistUrl = config.playlistUrl, !playlistUrl.isEmpty {
            if let m3u = try? await client.fetchPlaylist(urlString: playlistUrl, token: token, headers: defaultHeaders) {
                channels = M3UParser.parse(m3u, defaultHeaders: defaultHeaders)
            }
        }

        async let guideResult = try? client.fetchGuide(token: token)
        async let radioResult = try? client.fetchRadioStations(token: token)
        async let cloudSyncResult = try? client.fetchSyncState(token: token)
        async let sportsResult = client.fetchSportsScoreboard()
        async let weatherResult = client.fetchWeather(location: weatherLocation)

        if let guide = await guideResult {
            guideSummaries = guide.summaries ?? [:]
            guideError = guide.guideError
        }
        if let stations = await radioResult {
            radioStations = stations
        }
        if let cloud = await cloudSyncResult {
            syncState = mergeSyncStates(local: syncState, cloud: cloud)
            saveLocalSyncCache()
        }
        sportsGames = await sportsResult
        weather = await weatherResult

        await client.sendHeartbeat(
            token: token,
            appVersion: Self.appVersion,
            activityType: activeLiveChannel != nil ? "channel" : "idle",
            activityLabel: activeLiveChannel?.title,
            syncStatus: "complete",
            syncProgress: 100,
            syncMessage: "Apple TV synced \(channels.count) channels"
        )
    }

    func loadChannelSchedule(_ channel: Channel) async {
        guard let token = deviceToken else { return }
        if let resp = try? await client.fetchGuide(token: token, channelId: channel.id) {
            selectedChannelSchedule = resp.programmes ?? []
        }
    }

    func refreshSports() async {
        sportsGames = await client.fetchSportsScoreboard()
    }

    private func startBackgroundTimers() {
        backgroundLoopTask?.cancel()
        backgroundLoopTask = Task {
            var tickCount = 0
            while !Task.isCancelled {
                try? await Task.sleep(nanoseconds: 15_000_000_000)
                if Task.isCancelled { break }
                tickCount += 1
                checkDueReminders()
                if tickCount % 8 == 0, let token = deviceToken {
                    let actType: String = activeMovie != nil ? "movie" : (activeLiveChannel != nil ? "channel" : (isRadioPlaying ? "radio" : "idle"))
                    let actLabel = activeMovie?.title ?? activeLiveChannel?.title ?? activeRadioStation?.name
                    await client.sendHeartbeat(token: token, appVersion: Self.appVersion, activityType: actType, activityLabel: actLabel)
                }
                if tickCount % 20 == 0, let token = deviceToken {
                    if let guide = try? await client.fetchGuide(token: token) {
                        guideSummaries = guide.summaries ?? guideSummaries
                        guideError = guide.guideError
                    }
                    sportsGames = await client.fetchSportsScoreboard()
                }
            }
        }
    }

    // MARK: - Continuous Live & VOD Playback

    func watchChannel(_ channel: Channel) {
        if activeMovie != nil {
            saveCurrentVodProgress(forcePush: true)
            activeMovie = nil
        }
        stopRadio()
        activeLiveChannel = channel
        playerFullscreen = true
        player.playVideo(
            urlString: channel.streamUrl,
            headers: channel.headers,
            captionsEnabled: captionsEnabled,
            captionsLanguage: captionsLanguage
        )
        Task {
            if let token = deviceToken {
                await client.sendHeartbeat(token: token, appVersion: Self.appVersion, activityType: "channel", activityLabel: channel.title)
            }
        }
    }

    func returnToFullscreenLive() {
        guard let ch = activeLiveChannel else { return }
        activeMovie = nil
        playerFullscreen = true
        player.playVideo(
            urlString: ch.streamUrl,
            headers: ch.headers,
            captionsEnabled: captionsEnabled,
            captionsLanguage: captionsLanguage
        )
    }

    /// Never kills live playback! Transitions seamlessly from Fullscreen Live into
    /// either Translucent Guide Backdrop (on Guide) or Floating Corner PiP (all other tabs).
    func exitFullscreen(toTab targetTab: AppTab? = nil) {
        if activeMovie != nil {
            saveCurrentVodProgress(forcePush: true)
            activeMovie = nil
            playerFullscreen = false
            player.stopVideo()
            if let targetTab { activeTab = targetTab }
            return
        }
        playerFullscreen = false
        if let targetTab {
            activeTab = targetTab
        }
    }

    func stopLivePlayback() {
        if activeMovie != nil {
            saveCurrentVodProgress(forcePush: true)
            activeMovie = nil
        }
        activeLiveChannel = nil
        playerFullscreen = false
        player.stopVideo()
    }

    func surfChannel(delta: Int) {
        guard !channels.isEmpty else { return }
        let idx = channels.firstIndex(where: { $0.id == activeLiveChannel?.id }) ?? 0
        let next = channels[(idx + delta + channels.count) % channels.count]
        watchChannel(next)
    }

    func watchMovie(_ movie: MovieItem, restart: Bool = false) {
        if activeLiveChannel != nil {
            activeLiveChannel = nil
        }
        stopRadio()
        var resumeSec = 0
        if restart {
            syncState.vodProgress.removeValue(forKey: movie.id)
            saveLocalSyncCache()
        } else if let entry = syncState.vodProgress[movie.id], entry.completed != true, entry.positionSec >= 10 {
            resumeSec = entry.positionSec
            showToast("Resuming at \(formatResumeTime(seconds: resumeSec))")
        }
        activeMovie = movie
        playerFullscreen = true
        lastVodSyncEpoch = Date().timeIntervalSince1970
        player.playVideo(
            urlString: movie.streamUrl,
            headers: movie.requestHeaders ?? defaultHeaders,
            captionsEnabled: captionsEnabled,
            captionsLanguage: captionsLanguage,
            seekToSeconds: resumeSec
        )
        Task {
            if let token = deviceToken {
                await client.sendHeartbeat(token: token, appVersion: Self.appVersion, activityType: "movie", activityLabel: movie.title)
            }
        }
    }

    func toggleCaptions() {
        captionsEnabled.toggle()
        player.applyCaptions(enabled: captionsEnabled, language: captionsLanguage)
        showToast(captionsEnabled ? "Captions ON" : "Captions OFF")
    }

    // MARK: - Radio

    func playRadio(_ station: RadioStation) {
        if activeLiveChannel != nil { stopLivePlayback() }
        activeRadioStation = station
        isRadioPlaying = true
        player.playRadio(station: station)
        Task {
            if let token = deviceToken {
                await client.sendHeartbeat(token: token, appVersion: Self.appVersion, activityType: "radio", activityLabel: station.name)
            }
        }
    }

    func toggleRadioPlayPause() {
        player.toggleRadioPlayPause()
        isRadioPlaying.toggle()
    }

    func stopRadio() {
        player.stopRadio()
        activeRadioStation = nil
        isRadioPlaying = false
    }

    // MARK: - Favorites, VOD Resume & Show Reminders (Cloud Synced)

    func isFavorite(_ channel: Channel) -> Bool {
        favoriteSet.contains(channel.canonicalKey)
    }

    func toggleFavorite(_ channel: Channel) {
        let key = channel.canonicalKey
        if let idx = syncState.favorites.firstIndex(where: { $0.lowercased() == key }) {
            syncState.favorites.remove(at: idx)
            showToast("Removed \(channel.title) from Favorites")
        } else {
            syncState.favorites.append(key)
            showToast("Added \(channel.title) to Favorites")
        }
        saveLocalSyncCache()
        pushCloudPatch(["favorites": syncState.favorites, "favoritesMode": "replace"])
    }

    func isReminded(channel: Channel, programme: Programme) -> Bool {
        let id = "\(channel.canonicalKey):\(Int64(programme.start * 1000))"
        return syncState.reminders.contains { $0.id == id }
    }

    func toggleReminder(channel: Channel, programme: Programme) {
        let startMs = Int64(programme.start * 1000)
        let stopMs = Int64(programme.end * 1000)
        let id = "\(channel.canonicalKey):\(startMs)"
        if let idx = syncState.reminders.firstIndex(where: { $0.id == id }) {
            syncState.reminders.remove(at: idx)
            showToast("Reminder removed")
        } else {
            let rem = ProgramReminder(
                id: id,
                channelKey: channel.canonicalKey,
                channelTitle: channel.title,
                channelNum: channel.number,
                programTitle: programme.title,
                startMs: startMs,
                stopMs: stopMs
            )
            syncState.reminders.append(rem)
            syncState.reminders.sort { $0.startMs < $1.startMs }
            showToast("Reminder set for \(programme.title)")
        }
        saveLocalSyncCache()
        let encoded = syncState.reminders.map { r -> [String: Any] in
            [
                "id": r.id,
                "channelKey": r.channelKey,
                "channelTitle": r.channelTitle,
                "channelNum": r.channelNum ?? "",
                "programTitle": r.programTitle,
                "startMs": r.startMs,
                "stopMs": r.stopMs
            ]
        }
        pushCloudPatch(["reminders": encoded, "remindersMode": "replace"])
    }

    private func checkDueReminders() {
        let nowMs = Int64(Date().timeIntervalSince1970 * 1000)
        let due = findDueReminders(reminders: syncState.reminders, firedIds: firedReminderIds, nowMs: nowMs)
        if let first = due.first {
            firedReminderIds.insert(first.id)
            activeReminderBanner = first
        }
    }

    private func handleVodProgressTick(positionSec: Double, durationSec: Double) {
        guard activeMovie != nil else { return }
        let now = Date().timeIntervalSince1970
        if now - lastVodSyncEpoch >= 12 {
            lastVodSyncEpoch = now
            saveCurrentVodProgress(forcePush: true)
        }
    }

    private func handlePlaybackEnded() {
        guard let mv = activeMovie else { return }
        syncState.vodProgress.removeValue(forKey: mv.id)
        saveLocalSyncCache()
        let nowMs = Int64(Date().timeIntervalSince1970 * 1000)
        pushCloudPatch([
            "vodProgress": [
                mv.id: [
                    "positionSec": 0,
                    "durationSec": Int(player.durationSeconds),
                    "updatedAt": nowMs,
                    "completed": true
                ]
            ]
        ])
        activeMovie = nil
        playerFullscreen = false
    }

    private func saveCurrentVodProgress(forcePush: Bool) {
        guard let mv = activeMovie else { return }
        let pos = Int(player.currentTimeSeconds)
        let dur = Int(player.durationSeconds)
        guard pos >= 10 else { return }
        let completed = isVodCompleted(positionSec: pos, durationSec: dur)
        let nowMs = Int64(Date().timeIntervalSince1970 * 1000)
        if completed {
            syncState.vodProgress.removeValue(forKey: mv.id)
        } else {
            syncState.vodProgress[mv.id] = VodProgressEntry(
                positionSec: pos,
                durationSec: dur,
                title: mv.title,
                posterUrl: mv.posterUrl,
                updatedAt: nowMs,
                completed: false
            )
        }
        saveLocalSyncCache()
        if forcePush {
            pushCloudPatch([
                "vodProgress": [
                    mv.id: [
                        "positionSec": completed ? 0 : pos,
                        "durationSec": dur,
                        "title": mv.title,
                        "posterUrl": mv.posterUrl ?? "",
                        "updatedAt": nowMs,
                        "completed": completed
                    ]
                ]
            ])
        }
    }

    private func pushCloudPatch(_ patch: [String: Any]) {
        guard let token = deviceToken else { return }
        Task {
            if let merged = try? await client.pushSyncState(token: token, payload: patch) {
                syncState = merged
                saveLocalSyncCache()
            }
        }
    }

    private func loadLocalSyncCache() {
        guard let data = UserDefaults.standard.data(forKey: "glz_sync_state_v1"),
              let cached = try? JSONDecoder().decode(SubscriberSyncState.self, from: data) else { return }
        syncState = cached
    }

    private func saveLocalSyncCache() {
        if let data = try? JSONEncoder().encode(syncState) {
            UserDefaults.standard.set(data, forKey: "glz_sync_state_v1")
        }
    }

    func showToast(_ message: String) {
        toastTask?.cancel()
        toastMessage = message
        toastTask = Task {
            try? await Task.sleep(nanoseconds: 3_200_000_000)
            if !Task.isCancelled { toastMessage = nil }
        }
    }

    func summary(for channel: Channel) -> GuideSummary? {
        guideSummaries[channel.id] ?? guideSummaries[channel.tvgId]
    }
}
