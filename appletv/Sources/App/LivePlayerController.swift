import AVFoundation
import Foundation
import SwiftUI
import UIKit
import GlzTVCore

/// Single persistent AVPlayer host that keeps Live TV playing continuously across
/// Fullscreen, Translucent Guide Backdrop, Home Hero Preview, and Floating Corner PiP
/// with auto-reconnect watchdog, aspect ratio modes, and Audio/Subtitle track switching.
@MainActor
final class LivePlayerController: ObservableObject {
    let player: AVPlayer = {
        let p = AVPlayer()
        p.automaticallyWaitsToMinimizeStalling = true
        return p
    }()

    let radioPlayer = AVPlayer()

    @Published var isPlaying: Bool = false
    @Published var isMuted: Bool = false
    @Published var isBuffering: Bool = false
    @Published var isReconnecting: Bool = false
    @Published var reconnectAttempt: Int = 0
    @Published var errorMessage: String?
    @Published var currentTimeSeconds: Double = 0
    @Published var durationSeconds: Double = 0
    @Published var aspectMode: VideoAspectMode = .fit
    @Published var availableAudioTracks: [MediaTrackOption] = []
    @Published var availableSubtitleTracks: [MediaTrackOption] = []

    var avVideoGravity: AVLayerVideoGravity {
        switch aspectMode {
        case .fit: return .resizeAspect
        case .fill: return .resizeAspectFill
        case .stretch: return .resize
        }
    }

    private(set) var activeStreamURL: String?
    private var activeHeaders: [String: String] = [:]
    private var activeIsLive: Bool = true
    private var activeCaptionsEnabled: Bool = false
    private var activeCaptionsLanguage: String = "en"
    private let maxAutoReconnects = 3

    private var statusObserver: NSKeyValueObservation?
    private var timeControlObserver: NSKeyValueObservation?
    private var periodicTimeObserver: Any?
    private var endObserver: NSObjectProtocol?
    private var stallObserver: NSObjectProtocol?
    private var watchdogTask: Task<Void, Never>?
    private var reconnectTask: Task<Void, Never>?

    var onVodTimeTick: ((Double, Double) -> Void)?
    var onPlaybackEnded: (() -> Void)?

    init() {
        configureAudioSession()
        timeControlObserver = player.observe(\.timeControlStatus, options: [.new]) { [weak self] p, _ in
            Task { @MainActor in
                guard let self else { return }
                let waiting = p.timeControlStatus == .waitingToPlayAtSpecifiedRate
                self.isBuffering = waiting
                self.isPlaying = p.timeControlStatus == .playing
                if self.isPlaying {
                    self.isReconnecting = false
                    self.reconnectAttempt = 0
                    self.watchdogTask?.cancel()
                } else if waiting, self.activeStreamURL != nil {
                    self.armBufferingWatchdog()
                }
            }
        }
        let interval = CMTime(seconds: 2.0, preferredTimescale: CMTimeScale(NSEC_PER_SEC))
        periodicTimeObserver = player.addPeriodicTimeObserver(forInterval: interval, queue: .main) { [weak self] time in
            Task { @MainActor in
                guard let self else { return }
                let sec = time.seconds
                let dur = self.player.currentItem?.duration.seconds ?? 0
                if sec.isFinite && sec >= 0 {
                    self.currentTimeSeconds = sec
                }
                if dur.isFinite && dur > 0 {
                    self.durationSeconds = dur
                }
                self.onVodTimeTick?(self.currentTimeSeconds, self.durationSeconds)
            }
        }
    }

    deinit {
        if let periodicTimeObserver {
            player.removeTimeObserver(periodicTimeObserver)
        }
        if let endObserver {
            NotificationCenter.default.removeObserver(endObserver)
        }
        if let stallObserver {
            NotificationCenter.default.removeObserver(stallObserver)
        }
    }

    private func configureAudioSession() {
        let session = AVAudioSession.sharedInstance()
        try? session.setCategory(.playback, mode: .moviePlayback, options: [])
        try? session.setActive(true)
    }

    func playVideo(
        urlString: String,
        headers: [String: String] = [:],
        captionsEnabled: Bool = false,
        captionsLanguage: String = "en",
        seekToSeconds: Int = 0,
        isLive: Bool = true,
        forceReload: Bool = false
    ) {
        stopRadio()
        errorMessage = nil
        watchdogTask?.cancel()
        reconnectTask?.cancel()

        // Continuous Live Continuity: if this exact stream is already loaded and healthy, keep playing seamlessly!
        if !forceReload, activeStreamURL == urlString, player.currentItem != nil, seekToSeconds == 0, errorMessage == nil {
            player.isMuted = isMuted
            if player.timeControlStatus != .playing {
                player.play()
            }
            return
        }

        guard let url = URL(string: urlString) else {
            errorMessage = "Invalid stream URL"
            return
        }

        activeStreamURL = urlString
        activeHeaders = headers
        activeIsLive = isLive
        activeCaptionsEnabled = captionsEnabled
        activeCaptionsLanguage = captionsLanguage
        if !forceReload {
            reconnectAttempt = 0
            isReconnecting = false
        }
        availableAudioTracks = []
        availableSubtitleTracks = []

        let options: [String: Any] = headers.isEmpty ? [:] : ["AVURLAssetHTTPHeaderFieldsKey": headers]
        let asset = AVURLAsset(url: url, options: options)
        let item = AVPlayerItem(asset: asset)
        item.preferredForwardBufferDuration = isLive ? 6.0 : 12.0

        clearItemObservers()

        statusObserver = item.observe(\.status, options: [.new]) { [weak self] observedItem, _ in
            Task { @MainActor in
                guard let self else { return }
                switch observedItem.status {
                case .readyToPlay:
                    self.errorMessage = nil
                    self.isReconnecting = false
                    self.reconnectAttempt = 0
                    self.applyCaptions(enabled: captionsEnabled, language: captionsLanguage)
                    self.refreshAvailableTracks(for: observedItem)
                    if seekToSeconds >= 10 {
                        let target = CMTime(seconds: Double(seekToSeconds), preferredTimescale: 600)
                        await self.player.seek(to: target, toleranceBefore: .zero, toleranceAfter: .zero)
                    }
                case .failed:
                    let reason = observedItem.error?.localizedDescription ?? "Stream failed to load"
                    self.scheduleAutoReconnectOrFail(reason: reason)
                default:
                    break
                }
            }
        }

        endObserver = NotificationCenter.default.addObserver(
            forName: .AVPlayerItemDidPlayToEndTime,
            object: item,
            queue: .main
        ) { [weak self] _ in
            Task { @MainActor in
                guard let self else { return }
                if self.activeIsLive {
                    self.scheduleAutoReconnectOrFail(reason: "Live stream ended unexpectedly")
                } else {
                    self.onPlaybackEnded?()
                }
            }
        }

        stallObserver = NotificationCenter.default.addObserver(
            forName: .AVPlayerItemPlaybackStalled,
            object: item,
            queue: .main
        ) { [weak self] _ in
            Task { @MainActor in
                self?.armBufferingWatchdog()
            }
        }

        player.replaceCurrentItem(with: item)
        player.isMuted = isMuted
        player.play()
        armBufferingWatchdog()
    }

    private func armBufferingWatchdog() {
        watchdogTask?.cancel()
        guard activeIsLive, activeStreamURL != nil else { return }
        watchdogTask = Task {
            try? await Task.sleep(nanoseconds: 13_000_000_000)
            if Task.isCancelled { return }
            await MainActor.run {
                if self.player.timeControlStatus != .playing, self.activeStreamURL != nil, self.errorMessage == nil {
                    self.scheduleAutoReconnectOrFail(reason: "Stream stalled while buffering")
                }
            }
        }
    }

    private func scheduleAutoReconnectOrFail(reason: String) {
        guard activeIsLive, let url = activeStreamURL, reconnectAttempt < maxAutoReconnects else {
            isReconnecting = false
            errorMessage = reason
            return
        }
        reconnectAttempt += 1
        isReconnecting = true
        errorMessage = nil
        let delaySec = UInt64(reconnectAttempt * 2)
        reconnectTask?.cancel()
        reconnectTask = Task {
            try? await Task.sleep(nanoseconds: delaySec * 1_000_000_000)
            if Task.isCancelled { return }
            await MainActor.run {
                guard self.activeStreamURL == url else { return }
                self.playVideo(
                    urlString: url,
                    headers: self.activeHeaders,
                    captionsEnabled: self.activeCaptionsEnabled,
                    captionsLanguage: self.activeCaptionsLanguage,
                    seekToSeconds: 0,
                    isLive: true,
                    forceReload: true
                )
            }
        }
    }

    private func clearItemObservers() {
        statusObserver?.invalidate()
        statusObserver = nil
        if let endObserver {
            NotificationCenter.default.removeObserver(endObserver)
            self.endObserver = nil
        }
        if let stallObserver {
            NotificationCenter.default.removeObserver(stallObserver)
            self.stallObserver = nil
        }
    }

    func stopVideo() {
        watchdogTask?.cancel()
        reconnectTask?.cancel()
        clearItemObservers()
        player.pause()
        player.replaceCurrentItem(with: nil)
        activeStreamURL = nil
        isPlaying = false
        isBuffering = false
        isReconnecting = false
        reconnectAttempt = 0
        errorMessage = nil
        currentTimeSeconds = 0
        durationSeconds = 0
        availableAudioTracks = []
        availableSubtitleTracks = []
    }

    func togglePlayPause() {
        if player.timeControlStatus == .playing {
            player.pause()
        } else {
            player.play()
        }
    }

    func toggleMute() {
        isMuted.toggle()
        player.isMuted = isMuted
    }

    func setMuted(_ muted: Bool) {
        isMuted = muted
        player.isMuted = muted
    }

    func seek(toSeconds seconds: Double) {
        let target = CMTime(seconds: max(0, seconds), preferredTimescale: 600)
        player.seek(to: target, toleranceBefore: .zero, toleranceAfter: .zero)
    }

    // MARK: - Audio & Subtitle Track Discovery & Switching

    func refreshAvailableTracks(for item: AVPlayerItem? = nil) {
        guard let currentItem = item ?? player.currentItem else { return }
        Task {
            let audibleGroup = try? await currentItem.asset.loadMediaSelectionGroup(for: .audible)
            let legibleGroup = try? await currentItem.asset.loadMediaSelectionGroup(for: .legible)
            await MainActor.run {
                let currentSelection = currentItem.currentMediaSelection
                if let audibleGroup {
                    let selectedAudio = currentSelection.selectedMediaOption(in: audibleGroup)
                    self.availableAudioTracks = audibleGroup.options.enumerated().map { idx, opt in
                        let lang = opt.locale?.language.languageCode?.identifier.lowercased() ?? ""
                        let title = opt.displayName.isEmpty ? "Audio \(idx + 1)" : opt.displayName
                        return MediaTrackOption(
                            id: "audio:\(idx)",
                            title: title,
                            languageCode: lang,
                            isSelected: opt == selectedAudio
                        )
                    }
                }
                if let legibleGroup {
                    let selectedSub = currentSelection.selectedMediaOption(in: legibleGroup)
                    var tracks: [MediaTrackOption] = [
                        MediaTrackOption(id: "sub:off", title: "Off", languageCode: "", isSelected: selectedSub == nil)
                    ]
                    for (idx, opt) in legibleGroup.options.enumerated() {
                        let lang = opt.locale?.language.languageCode?.identifier.lowercased() ?? ""
                        let title = opt.displayName.isEmpty ? "Captions \(idx + 1)" : opt.displayName
                        tracks.append(MediaTrackOption(
                            id: "sub:\(idx)",
                            title: title,
                            languageCode: lang,
                            isSelected: opt == selectedSub
                        ))
                    }
                    self.availableSubtitleTracks = tracks
                }
            }
        }
    }

    func selectAudioTrack(id: String) {
        guard let currentItem = player.currentItem,
              id.hasPrefix("audio:"),
              let idx = Int(id.dropFirst("audio:".count)) else { return }
        Task {
            guard let group = try? await currentItem.asset.loadMediaSelectionGroup(for: .audible),
                  idx >= 0, idx < group.options.count else { return }
            await MainActor.run {
                currentItem.select(group.options[idx], in: group)
                self.refreshAvailableTracks(for: currentItem)
            }
        }
    }

    func selectSubtitleTrack(id: String) {
        guard let currentItem = player.currentItem else { return }
        Task {
            guard let group = try? await currentItem.asset.loadMediaSelectionGroup(for: .legible) else { return }
            await MainActor.run {
                if id == "sub:off" {
                    currentItem.select(nil, in: group)
                } else if id.hasPrefix("sub:"), let idx = Int(id.dropFirst("sub:".count)),
                          idx >= 0, idx < group.options.count {
                    currentItem.select(group.options[idx], in: group)
                }
                self.refreshAvailableTracks(for: currentItem)
            }
        }
    }

    func applyCaptions(enabled: Bool, language: String) {
        activeCaptionsEnabled = enabled
        activeCaptionsLanguage = language
        guard let item = player.currentItem else { return }
        Task {
            guard let group = try? await item.asset.loadMediaSelectionGroup(for: .legible) else { return }
            await MainActor.run {
                if !enabled {
                    item.select(nil, in: group)
                    self.refreshAvailableTracks(for: item)
                    return
                }
                let preferred = group.options.first { opt in
                    let code = opt.locale?.language.languageCode?.identifier.lowercased() ?? ""
                    return code == language.lowercased()
                } ?? group.options.first
                if let preferred {
                    item.select(preferred, in: group)
                }
                self.refreshAvailableTracks(for: item)
            }
        }
    }

    // MARK: - Background Radio

    func playRadio(station: RadioStation) {
        stopVideo()
        guard let url = URL(string: station.streamUrl) else { return }
        let headers = station.requestHeaders ?? [:]
        let options: [String: Any] = headers.isEmpty ? [:] : ["AVURLAssetHTTPHeaderFieldsKey": headers]
        let asset = AVURLAsset(url: url, options: options)
        radioPlayer.replaceCurrentItem(with: AVPlayerItem(asset: asset))
        radioPlayer.play()
    }

    func toggleRadioPlayPause() {
        if radioPlayer.timeControlStatus == .playing {
            radioPlayer.pause()
        } else {
            radioPlayer.play()
        }
    }

    func stopRadio() {
        radioPlayer.pause()
        radioPlayer.replaceCurrentItem(with: nil)
    }
}

/// Hardware-accelerated AVPlayerLayer wrapper that stays smoothly mounted across
/// fullscreen, translucent guide backdrop, Home Hero preview, and corner PiP transitions.
struct PersistentVideoSurfaceView: UIViewRepresentable {
    let player: AVPlayer
    var videoGravity: AVLayerVideoGravity = .resizeAspect

    func makeUIView(context: Context) -> PlayerLayerUIView {
        let view = PlayerLayerUIView()
        view.playerLayer.player = player
        view.playerLayer.videoGravity = videoGravity
        view.backgroundColor = .black
        return view
    }

    func updateUIView(_ uiView: PlayerLayerUIView, context: Context) {
        if uiView.playerLayer.player !== player {
            uiView.playerLayer.player = player
        }
        if uiView.playerLayer.videoGravity != videoGravity {
            uiView.playerLayer.videoGravity = videoGravity
        }
    }
}

final class PlayerLayerUIView: UIView {
    override class var layerClass: AnyClass { AVPlayerLayer.self }
    var playerLayer: AVPlayerLayer { layer as! AVPlayerLayer }
}
