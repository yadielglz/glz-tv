import Foundation
import SwiftUI
import UIKit
import GlzTVCore

@MainActor
final class AppState: ObservableObject {
    static let appVersion: String = {
        Bundle.main.infoDictionary?["CFBundleShortVersionString"] as? String ?? "2.01.01.06"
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
    @Published var activeTab: AppTab = .home {
        didSet { touchUserInteraction() }
    }
    @Published var playerFullscreen: Bool = false {
        didSet { touchUserInteraction() }
    }
    @Published var activeLiveChannel: Channel?
    @Published var previousLiveChannel: Channel?
    @Published var surfBannerChannel: Channel?
    @Published var activeMovie: MovieItem?
    @Published var activeRadioStation: RadioStation?
    @Published var isRadioPlaying: Bool = false

    // MARK: - Catalog & Metadata
    @Published var channels: [Channel] = []
    @Published var movies: [MovieItem] = []
    @Published var radioStations: [RadioStation] = []
    @Published var guideSummaries: [String: GuideSummary] = [:]
    @Published var epgSchedulesByChannelId: [String: [Programme]] = [:]
    @Published var epgMatchedCount: Int = 0
    @Published var guideError: String?
    @Published var selectedChannelSchedule: [Programme] = []
    @Published var sportsGames: [SportsGame] = []
    @Published var weather: WeatherSnapshot?
    @Published var weatherLocation: String = "San Juan"
    @Published var branding: HomeBrandingProfile?

    // MARK: - Subscriber Cloud Sync & Notifications
    @Published var syncState = SubscriberSyncState()
    @Published var activeReminderBanner: ProgramReminder?
    @Published var toastMessage: String?

    // MARK: - Preferences, Timers & Hub Sync
    @Published var guideViewMode: GuideViewMode = .grid
    @Published var aspectMode: VideoAspectMode = .fit
    @Published var osdTimeoutSeconds: Int = 7
    @Published var resumeLastChannel: Bool = true
    @Published var screensaverTimeout: ScreensaverTimeout = .m5
    @Published var isScreensaverActive: Bool = false
    @Published var sleepTimerOption: SleepTimerOption = .off
    @Published var sleepTimerRemainingSec: Int = 0
    @Published var captionsEnabled: Bool = false
    @Published var captionsLanguage: String = "en"
    @Published var isSyncing: Bool = false
    @Published var lastConfigVersion: Int?
    @Published var hubForcedSummary: String = ""
    @Published var currentClockText: String = ""

    private var deviceToken: String?
    private var defaultHeaders: [String: String] = [:]
    private var configuredEpgUrl: String?
    private var m3uEpgUrl: String?
    private var lastForceRefreshToken: String?
    private var homePreviewChannelId: String?
    private var hasAppliedInitialLaunchPolicy: Bool = false
    private var normalizedGuideLookup: [String: GuideSummary] = [:]
    private var pairingTask: Task<Void, Never>?
    private var backgroundLoopTask: Task<Void, Never>?
    private var sleepTimerTask: Task<Void, Never>?
    private var surfBannerTask: Task<Void, Never>?
    private var firedReminderIds = Set<String>()
    private var lastVodSyncEpoch: TimeInterval = 0
    private var lastInteractionDate: Date = Date()
    private var toastTask: Task<Void, Never>?

    var liveStreamActive: Bool {
        activeLiveChannel != nil && activeMovie == nil
    }

    var liveEventChannels: [Channel] {
        channels.filter { $0.isLiveEvent }
    }

    /// On Home tab, live video renders inside the Home Hero backdrop instead of a duplicate corner PiP!
    var isHomeHeroLiveActive: Bool {
        liveStreamActive && !playerFullscreen && activeTab == .home
    }

    var livePresentation: LivePresentationMode {
        if activeMovie != nil && playerFullscreen { return .fullscreen }
        if isHomeHeroLiveActive { return .hidden }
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
        loadLocalPreferences()
        loadLocalSyncCache()
        updateClockText()
        player.aspectMode = aspectMode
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

    // MARK: - User Preferences Persistence

    private func loadLocalPreferences() {
        let d = UserDefaults.standard
        if let rawGuide = d.string(forKey: "glz_pref_guide_mode"), let mode = GuideViewMode(rawValue: rawGuide) {
            guideViewMode = mode
        }
        if let rawAspect = d.string(forKey: "glz_pref_aspect"), let mode = VideoAspectMode(rawValue: rawAspect) {
            aspectMode = mode
        }
        let savedOsd = d.integer(forKey: "glz_pref_osd_timeout")
        if [5, 7, 10, 15].contains(savedOsd) {
            osdTimeoutSeconds = savedOsd
        }
        if d.object(forKey: "glz_pref_resume_last") != nil {
            resumeLastChannel = d.bool(forKey: "glz_pref_resume_last")
        }
        if d.object(forKey: "glz_pref_screensaver") != nil,
           let ss = ScreensaverTimeout(rawValue: d.integer(forKey: "glz_pref_screensaver")) {
            screensaverTimeout = ss
        }
        if d.object(forKey: "glz_pref_captions") != nil {
            captionsEnabled = d.bool(forKey: "glz_pref_captions")
        }
        if let lang = d.string(forKey: "glz_pref_captions_lang"), !lang.isEmpty {
            captionsLanguage = lang
        }
    }

    func setGuideViewMode(_ mode: GuideViewMode) {
        guideViewMode = mode
        UserDefaults.standard.set(mode.rawValue, forKey: "glz_pref_guide_mode")
        touchUserInteraction()
    }

    func cycleAspectMode() {
        aspectMode = aspectMode.next
        player.aspectMode = aspectMode
        UserDefaults.standard.set(aspectMode.rawValue, forKey: "glz_pref_aspect")
        showToast("Aspect Ratio: \(aspectMode.label)")
        touchUserInteraction()
    }

    func cycleOsdTimeout() {
        let steps = [5, 7, 10, 15]
        let idx = steps.firstIndex(of: osdTimeoutSeconds) ?? 1
        osdTimeoutSeconds = steps[(idx + 1) % steps.count]
        UserDefaults.standard.set(osdTimeoutSeconds, forKey: "glz_pref_osd_timeout")
        touchUserInteraction()
    }

    func toggleResumeLastChannel() {
        resumeLastChannel.toggle()
        UserDefaults.standard.set(resumeLastChannel, forKey: "glz_pref_resume_last")
        touchUserInteraction()
    }

    func cycleScreensaverTimeout() {
        screensaverTimeout = screensaverTimeout.next
        UserDefaults.standard.set(screensaverTimeout.rawValue, forKey: "glz_pref_screensaver")
        touchUserInteraction()
    }

    func cycleCaptionsLanguage() {
        let langs = ["en", "es", "fr"]
        let idx = langs.firstIndex(of: captionsLanguage.lowercased()) ?? 0
        captionsLanguage = langs[(idx + 1) % langs.count]
        UserDefaults.standard.set(captionsLanguage, forKey: "glz_pref_captions_lang")
        player.applyCaptions(enabled: captionsEnabled, language: captionsLanguage)
        showToast("Captions Language: \(captionsLanguage.uppercased())")
        touchUserInteraction()
    }

    func touchUserInteraction() {
        lastInteractionDate = Date()
        if isScreensaverActive {
            isScreensaverActive = false
        }
    }

    // MARK: - Sleep Timer

    func cycleSleepTimer() {
        setSleepTimer(sleepTimerOption.next)
    }

    func setSleepTimer(_ option: SleepTimerOption) {
        sleepTimerTask?.cancel()
        sleepTimerOption = option
        if option == .off {
            sleepTimerRemainingSec = 0
            showToast("Sleep Timer: Off")
            return
        }
        sleepTimerRemainingSec = option.rawValue * 60
        showToast("Sleep Timer set for \(option.label)")
        sleepTimerTask = Task {
            while !Task.isCancelled {
                try? await Task.sleep(nanoseconds: 1_000_000_000)
                if Task.isCancelled { break }
                await MainActor.run {
                    if self.sleepTimerRemainingSec <= 1 {
                        self.sleepTimerRemainingSec = 0
                        self.sleepTimerOption = .off
                        self.sleepTimerTask?.cancel()
                        self.stopLivePlayback()
                        self.stopRadio()
                        self.activeTab = .home
                        self.showToast("Sleep Timer expired — playback stopped")
                    } else {
                        self.sleepTimerRemainingSec -= 1
                    }
                }
            }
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
                    await applyConfigAndRefresh(config: config, token: token, isSilentPush: false)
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
        sleepTimerTask?.cancel()
        stopLivePlayback()
        stopRadio()
        KeychainStore.set(nil, forKey: "device_token")
        deviceToken = nil
        channels = []
        movies = []
        radioStations = []
        guideSummaries = [:]
        epgSchedulesByChannelId = [:]
        normalizedGuideLookup = [:]
        epgMatchedCount = 0
        guideError = nil
        configuredEpgUrl = nil
        m3uEpgUrl = nil
        lastConfigVersion = nil
        lastForceRefreshToken = nil
        hasAppliedInitialLaunchPolicy = false
        isPaired = false
        Task { await startPairingFlow() }
    }

    // MARK: - Sync & Bootstrap

    func bootstrapPairedSession() async {
        guard let token = deviceToken else { return }
        await syncNow()
        startBackgroundTimers()
    }

    func syncNow(isSilentPush: Bool = false) async {
        guard let token = deviceToken, !isSyncing else { return }
        isSyncing = true
        defer { isSyncing = false }
        do {
            let config = try await client.fetchConfig(token: token)
            await applyConfigAndRefresh(config: config, token: token, isSilentPush: isSilentPush)
        } catch GlzHubError.unauthorized {
            showToast("Device unpaired in GLZ Hub — generating new code")
            unpairDevice()
        } catch {
            if !isSilentPush {
                showToast("Sync error: \(error.localizedDescription)")
            }
        }
    }

    private func applyConfigAndRefresh(config: DeviceConfigResponse, token: String, isSilentPush: Bool) async {
        deviceName = config.deviceName ?? "Apple TV"
        viewerName = config.guestName ?? "Viewer"
        defaultHeaders = config.requestHeaders ?? [:]
        configuredEpgUrl = config.epgUrl
        homePreviewChannelId = config.homePreviewChannelId
        movies = config.movies ?? []
        branding = config.guestExperience
        lastConfigVersion = config.version ?? lastConfigVersion
        lastForceRefreshToken = config.forceRefreshToken ?? lastForceRefreshToken

        var forcedParts: [String] = []
        if let loc = config.weatherLocation, !loc.trimmingCharacters(in: .whitespaces).isEmpty {
            weatherLocation = loc
            forcedParts.append("Weather: \(loc)")
        }
        if let cap = config.captionsEnabled {
            captionsEnabled = cap
            UserDefaults.standard.set(cap, forKey: "glz_pref_captions")
            player.applyCaptions(enabled: captionsEnabled, language: captionsLanguage)
        }
        if let lang = config.captionsLanguage, !lang.isEmpty {
            captionsLanguage = lang
            UserDefaults.standard.set(lang, forKey: "glz_pref_captions_lang")
            player.applyCaptions(enabled: captionsEnabled, language: captionsLanguage)
        }
        if let osdSec = config.osdTimeoutSeconds, osdSec >= 3 && osdSec <= 30 {
            osdTimeoutSeconds = osdSec
            forcedParts.append("OSD: \(osdSec)s")
        }
        if let resLast = config.resumeLastChannel {
            resumeLastChannel = resLast
            forcedParts.append(resLast ? "Resume Last CH" : "Start Home")
        }
        if let dest = config.startDestination, !dest.isEmpty {
            forcedParts.append("Start: \(dest.capitalized)")
        }
        hubForcedSummary = forcedParts.joined(separator: " · ")

        if let playlistUrl = config.playlistUrl, !playlistUrl.isEmpty {
            if let m3u = try? await client.fetchPlaylist(urlString: playlistUrl, token: token, headers: defaultHeaders) {
                m3uEpgUrl = M3UParser.extractEpgUrl(m3u)
                channels = M3UParser.parse(m3u, defaultHeaders: defaultHeaders)
            }
        }

        async let epgTask: Void = loadEpgForCurrentLineup(token: token)
        async let radioResult = try? client.fetchRadioStations(token: token)
        async let cloudSyncResult = try? client.fetchSyncState(token: token)
        async let sportsResult = client.fetchSportsScoreboard()
        async let weatherResult = client.fetchWeather(location: weatherLocation)

        await epgTask
        if let stations = await radioResult {
            radioStations = stations
        }
        if let cloud = await cloudSyncResult {
            syncState = mergeSyncStates(local: syncState, cloud: cloud)
            saveLocalSyncCache()
        }
        sportsGames = await sportsResult
        weather = await weatherResult

        // Execute inline GLZ Hub remote commands cleanly without breaking playback
        if let commands = config.commands, !commands.isEmpty {
            handleRemoteCommands(commands)
        }

        // Apply launch policy once on initial session bootstrap
        if !hasAppliedInitialLaunchPolicy {
            hasAppliedInitialLaunchPolicy = true
            applyInitialLaunchPolicy(config: config)
        } else if isSilentPush {
            showToast("Updated from GLZ Hub (\(channels.count) channels)")
        }

        _ = await client.sendHeartbeat(
            token: token,
            appVersion: Self.appVersion,
            activityType: activeLiveChannel != nil ? "channel" : (activeMovie != nil ? "movie" : (isRadioPlaying ? "radio" : "idle")),
            activityLabel: activeMovie?.title ?? activeLiveChannel?.title ?? activeRadioStation?.name,
            syncStatus: "complete",
            syncProgress: 100,
            syncMessage: "Apple TV synced \(channels.count) channels (\(epgMatchedCount) EPG)"
        )
    }

    private func applyInitialLaunchPolicy(config: DeviceConfigResponse) {
        guard !channels.isEmpty else { return }

        // 1. Honor Resume Last Watched Channel if enabled and we have a saved channel
        if resumeLastChannel,
           let savedKey = UserDefaults.standard.string(forKey: "glz_last_channel_key"),
           !savedKey.isEmpty,
           let lastCh = channels.first(where: { $0.canonicalKey == savedKey || $0.id == savedKey }) {
            watchChannel(lastCh)
            return
        }

        // 2. Honor Start Destination from GLZ Hub
        let destRaw = (config.startDestination ?? "").trimmingCharacters(in: .whitespacesAndNewlines).lowercased()
        if destRaw == "live", let first = channels.first {
            watchChannel(first)
            return
        }
        let targetTab = resolveStartTab(startDestination: config.startDestination)
        activeTab = targetTab

        // 3. On Home tab, auto-start Home Hero Live Preview channel if configured in GLZ Hub
        if targetTab == .home {
            startHomeHeroPreviewIfConfigured()
        }
    }

    private func startHomeHeroPreviewIfConfigured() {
        guard activeLiveChannel == nil, activeMovie == nil, !isRadioPlaying, !channels.isEmpty else { return }
        if let previewId = homePreviewChannelId?.trimmingCharacters(in: .whitespacesAndNewlines), !previewId.isEmpty {
            let match = channels.first {
                $0.id.caseInsensitiveCompare(previewId) == .orderedSame ||
                $0.tvgId.caseInsensitiveCompare(previewId) == .orderedSame ||
                $0.number == previewId ||
                $0.title.caseInsensitiveCompare(previewId) == .orderedSame
            }
            if let ch = match {
                activeLiveChannel = ch
                playerFullscreen = false
                player.playVideo(
                    urlString: ch.streamUrl,
                    headers: ch.headers,
                    captionsEnabled: captionsEnabled,
                    captionsLanguage: captionsLanguage,
                    isLive: true
                )
            }
        }
    }

    private func handleRemoteCommands(_ commands: [DeviceCommand]) {
        for cmd in commands {
            let name = cmd.command.trimmingCharacters(in: .whitespacesAndNewlines).lowercased()
            switch name {
            case "tune_channel", "play_channel":
                if let target = cmd.payload?["channel"] ?? cmd.payload?["channelId"] ?? cmd.payload?["tvgId"],
                   let ch = channels.first(where: {
                       $0.id.caseInsensitiveCompare(target) == .orderedSame ||
                       $0.tvgId.caseInsensitiveCompare(target) == .orderedSame ||
                       $0.number == target ||
                       $0.title.caseInsensitiveCompare(target) == .orderedSame
                   }) {
                    watchChannel(ch)
                    showToast("Tuned to \(ch.title) from GLZ Hub")
                }
            case "refresh_epg":
                if let token = deviceToken {
                    Task { await loadEpgForCurrentLineup(token: token) }
                }
            default:
                break
            }
        }
    }

    // MARK: - Two-Layer Resilient EPG + Full Timeline Hydration

    private func loadEpgForCurrentLineup(token: String) async {
        let lineup = channels
        var serverError: String?

        // Layer 1: Fast GLZ Hub server-projected Now/Next summaries (/api/v1/devices/guide)
        do {
            let guide = try await client.fetchGuide(token: token)
            let rawSummaries = guide.summaries ?? [:]
            let lookup = buildNormalizedSummaryLookup(from: rawSummaries)
            let matched = lineup.reduce(into: 0) { count, ch in
                if resolveGuideSummary(for: ch, summaries: rawSummaries, normalizedLookup: lookup) != nil {
                    count += 1
                }
            }
            if matched > 0 {
                guideSummaries = rawSummaries
                normalizedGuideLookup = lookup
                epgMatchedCount = matched
                guideError = guide.guideError
                // Hydrate full 6-24h schedules in background so Horizontal Time-Grid is rich!
                Task { await hydrateFullXmltvSchedules(token: token, lineup: lineup, overwriteSummariesIfEmpty: false) }
                return
            }
            serverError = guide.guideError ?? (lineup.isEmpty ? nil : "Guide API returned 0 matching channels.")
        } catch {
            serverError = error.localizedDescription
        }

        guard !lineup.isEmpty else {
            guideSummaries = [:]
            normalizedGuideLookup = [:]
            epgSchedulesByChannelId = [:]
            epgMatchedCount = 0
            guideError = serverError
            return
        }

        // Layer 2: Direct XMLTV (.xml / .xml.gz) fallback parsed natively on Apple TV
        let directErr = await hydrateFullXmltvSchedules(token: token, lineup: lineup, overwriteSummariesIfEmpty: true)
        if epgMatchedCount == 0 {
            guideError = serverError ?? directErr ?? "No EPG programmes available for this playlist."
        }
    }

    @discardableResult
    private func hydrateFullXmltvSchedules(
        token: String,
        lineup: [Channel],
        overwriteSummariesIfEmpty: Bool
    ) async -> String? {
        let candidateUrls = collectCandidateEpgUrls()
        var mergedSummaries: [String: GuideSummary] = overwriteSummariesIfEmpty ? [:] : guideSummaries
        var mergedSchedules: [String: [Programme]] = [:]
        var lastDirectError: String?

        for url in candidateUrls.prefix(4) {
            do {
                let xmlData = try await client.fetchDirectXmltv(urlString: url, token: token, headers: defaultHeaders)
                let parsed = await Task.detached(priority: .utility) {
                    XMLTVParser.parse(data: xmlData, channels: lineup)
                }.value
                for (k, v) in parsed.summaries where mergedSummaries[k] == nil {
                    mergedSummaries[k] = v
                }
                for (cid, list) in parsed.schedulesByChannelId where mergedSchedules[cid] == nil {
                    mergedSchedules[cid] = list
                }
                if !mergedSchedules.isEmpty {
                    epgSchedulesByChannelId = mergedSchedules
                }
                let lookupNow = buildNormalizedSummaryLookup(from: mergedSummaries)
                let matchedNow = lineup.reduce(into: 0) { count, ch in
                    if resolveGuideSummary(for: ch, summaries: mergedSummaries, normalizedLookup: lookupNow) != nil {
                        count += 1
                    }
                }
                if matchedNow > 0 {
                    guideSummaries = mergedSummaries
                    normalizedGuideLookup = lookupNow
                    epgMatchedCount = matchedNow
                    guideError = nil
                    if mergedSchedules.count >= max(1, (lineup.count * 3) / 4) {
                        return nil
                    }
                }
            } catch {
                lastDirectError = error.localizedDescription
            }
        }
        return lastDirectError
    }

    private func collectCandidateEpgUrls() -> [String] {
        var urls: [String] = []
        func appendSplit(_ raw: String?) {
            guard let raw, !raw.isEmpty else { return }
            let parts = raw
                .replacingOccurrences(of: "\r\n", with: "\n")
                .components(separatedBy: CharacterSet(charactersIn: "\n,"))
            for part in parts {
                let trimmed = part.trimmingCharacters(in: .whitespacesAndNewlines)
                if (trimmed.lowercased().hasPrefix("http://") || trimmed.lowercased().hasPrefix("https://")),
                   !urls.contains(trimmed) {
                    urls.append(trimmed)
                }
            }
        }
        appendSplit(configuredEpgUrl)
        appendSplit(m3uEpgUrl)
        let fallback = "https://play.glztech.com/epg.xml.gz"
        if !urls.contains(fallback) {
            urls.append(fallback)
        }
        return urls
    }

    func programmes(for channel: Channel) -> [Programme] {
        epgSchedulesByChannelId[channel.id] ?? []
    }

    func loadChannelSchedule(_ channel: Channel) async {
        if let localList = epgSchedulesByChannelId[channel.id], !localList.isEmpty {
            let now = Date().timeIntervalSince1970
            selectedChannelSchedule = localList.filter { $0.end > now }
            return
        }
        selectedChannelSchedule = []
        guard let token = deviceToken else { return }
        let queryId = channel.tvgId.isEmpty ? channel.title : channel.tvgId
        if let resp = try? await client.fetchGuide(token: token, channelId: queryId),
           let progs = resp.programmes, !progs.isEmpty {
            selectedChannelSchedule = progs
        } else if queryId != channel.id,
                  let resp = try? await client.fetchGuide(token: token, channelId: channel.id) {
            selectedChannelSchedule = resp.programmes ?? []
        }
    }

    func refreshSports() async {
        sportsGames = await client.fetchSportsScoreboard()
    }

    // MARK: - Background Timers (Clock, 30s Hub Push Poll, Reminders, Idle Screensaver)

    private func updateClockText() {
        let df = DateFormatter()
        df.timeStyle = .short
        currentClockText = df.string(from: Date())
    }

    private func startBackgroundTimers() {
        backgroundLoopTask?.cancel()
        backgroundLoopTask = Task {
            var tickCount = 0
            while !Task.isCancelled {
                try? await Task.sleep(nanoseconds: 15_000_000_000)
                if Task.isCancelled { break }
                tickCount += 1
                updateClockText()
                checkDueReminders()
                checkIdleScreensaver()

                // Every 30s: send heartbeat AND check if GLZ Hub pushed a config/playlist/EPG update or command
                if tickCount % 2 == 0, let token = deviceToken {
                    let actType: String = activeMovie != nil ? "movie" : (activeLiveChannel != nil ? "channel" : (isRadioPlaying ? "radio" : "idle"))
                    let actLabel = activeMovie?.title ?? activeLiveChannel?.title ?? activeRadioStation?.name
                    if let hb = await client.sendHeartbeat(token: token, appVersion: Self.appVersion, activityType: actType, activityLabel: actLabel) {
                        if shouldTriggerRemoteConfigSync(lastConfigVersion: lastConfigVersion, heartbeat: hb) {
                            await syncNow(isSilentPush: true)
                        } else if let remoteVer = hb.configVersion, lastConfigVersion == nil {
                            lastConfigVersion = remoteVer
                        }
                    }
                }

                // Every 5 min: refresh EPG + Sports + Weather silently
                if tickCount % 20 == 0, let token = deviceToken {
                    await loadEpgForCurrentLineup(token: token)
                    sportsGames = await client.fetchSportsScoreboard()
                    weather = await client.fetchWeather(location: weatherLocation)
                }
            }
        }
    }

    private func checkIdleScreensaver() {
        guard screensaverTimeout != .off,
              isPaired,
              !playerFullscreen,
              !isScreensaverActive else { return }
        let elapsed = Date().timeIntervalSince(lastInteractionDate)
        if elapsed >= Double(screensaverTimeout.rawValue * 60) {
            isScreensaverActive = true
        }
    }

    // MARK: - Continuous Live & VOD Playback

    func watchChannel(_ channel: Channel) {
        touchUserInteraction()
        if activeMovie != nil {
            saveCurrentVodProgress(forcePush: true)
            activeMovie = nil
        }
        stopRadio()
        if let cur = activeLiveChannel, cur.id != channel.id {
            previousLiveChannel = cur
        }
        activeLiveChannel = channel
        playerFullscreen = true
        UserDefaults.standard.set(channel.canonicalKey, forKey: "glz_last_channel_key")
        player.playVideo(
            urlString: channel.streamUrl,
            headers: channel.headers,
            captionsEnabled: captionsEnabled,
            captionsLanguage: captionsLanguage,
            isLive: true
        )
        Task {
            if let token = deviceToken {
                _ = await client.sendHeartbeat(token: token, appVersion: Self.appVersion, activityType: "channel", activityLabel: channel.title)
            }
        }
    }

    func recallPreviousChannel() {
        guard let prev = previousLiveChannel else {
            showToast("No previous channel yet")
            return
        }
        watchChannel(prev)
    }

    func returnToFullscreenLive() {
        guard let ch = activeLiveChannel else { return }
        touchUserInteraction()
        activeMovie = nil
        playerFullscreen = true
        player.playVideo(
            urlString: ch.streamUrl,
            headers: ch.headers,
            captionsEnabled: captionsEnabled,
            captionsLanguage: captionsLanguage,
            isLive: true
        )
    }

    /// Never kills live playback! Transitions seamlessly from Fullscreen Live into
    /// either Translucent Guide Backdrop (on Guide), Home Hero Live Preview (on Home),
    /// or Floating Corner PiP (all other tabs).
    func exitFullscreen(toTab targetTab: AppTab? = nil) {
        touchUserInteraction()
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

    func surfChannel(delta: Int, showQuickBanner: Bool = false) {
        guard !channels.isEmpty else { return }
        let idx = channels.firstIndex(where: { $0.id == activeLiveChannel?.id }) ?? 0
        let next = channels[(idx + delta + channels.count) % channels.count]
        watchChannel(next)
        if showQuickBanner {
            surfBannerTask?.cancel()
            surfBannerChannel = next
            surfBannerTask = Task {
                try? await Task.sleep(nanoseconds: 3_500_000_000)
                if !Task.isCancelled {
                    await MainActor.run { self.surfBannerChannel = nil }
                }
            }
        }
    }

    /// YouTube titles open in the YouTube app: tvOS has no web view, so YouTube's player can't be embedded.
    func openInYouTubeApp(_ movie: MovieItem) {
        let candidates: [String]
        if let id = movie.youtubeId, !id.isEmpty {
            candidates = ["youtube://watch/\(id)", "youtube://www.youtube.com/watch?v=\(id)", "https://www.youtube.com/watch?v=\(id)"]
        } else if let list = movie.youtubePlaylistId, !list.isEmpty {
            candidates = ["youtube://www.youtube.com/playlist?list=\(list)", "https://www.youtube.com/playlist?list=\(list)"]
        } else {
            return
        }
        stopRadio()
        func attempt(_ index: Int) {
            guard index < candidates.count, let url = URL(string: candidates[index]) else {
                showToast("Install the YouTube app to watch \(movie.title).")
                return
            }
            UIApplication.shared.open(url, options: [:]) { [weak self] opened in
                Task { @MainActor in
                    if opened {
                        self?.showToast("Opening \(movie.title) in YouTube")
                    } else {
                        attempt(index + 1)
                    }
                }
            }
        }
        attempt(0)
    }

    func watchMovie(_ movie: MovieItem, restart: Bool = false) {
        touchUserInteraction()
        if movie.isYouTube {
            openInYouTubeApp(movie)
            return
        }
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
            seekToSeconds: resumeSec,
            isLive: false
        )
        Task {
            if let token = deviceToken {
                _ = await client.sendHeartbeat(token: token, appVersion: Self.appVersion, activityType: "movie", activityLabel: movie.title)
            }
        }
    }

    func toggleCaptions() {
        captionsEnabled.toggle()
        UserDefaults.standard.set(captionsEnabled, forKey: "glz_pref_captions")
        player.applyCaptions(enabled: captionsEnabled, language: captionsLanguage)
        showToast(captionsEnabled ? "Captions ON (\(captionsLanguage.uppercased()))" : "Captions OFF")
    }

    // MARK: - Radio

    func playRadio(_ station: RadioStation) {
        touchUserInteraction()
        if activeLiveChannel != nil { stopLivePlayback() }
        activeRadioStation = station
        isRadioPlaying = true
        player.playRadio(station: station)
        Task {
            if let token = deviceToken {
                _ = await client.sendHeartbeat(token: token, appVersion: Self.appVersion, activityType: "radio", activityLabel: station.name)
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
        syncRemindersToCloud()
    }

    func removeReminder(id: String) {
        syncState.reminders.removeAll { $0.id == id }
        showToast("Reminder removed")
        syncRemindersToCloud()
    }

    private func syncRemindersToCloud() {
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
        resolveGuideSummary(for: channel, summaries: guideSummaries, normalizedLookup: normalizedGuideLookup)
    }
}
