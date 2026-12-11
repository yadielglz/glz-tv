import AVFoundation
import Foundation
import SwiftUI
import UIKit
import GlzTVCore

/// Single persistent AVPlayer host that keeps Live TV playing continuously across
/// Fullscreen, Translucent Guide Backdrop, and Floating Corner Mini-Player (PiP)
/// with zero stream teardown or reconnect.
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
    @Published var errorMessage: String?
    @Published var currentTimeSeconds: Double = 0
    @Published var durationSeconds: Double = 0

    private(set) var activeStreamURL: String?
    private var statusObserver: NSKeyValueObservation?
    private var timeControlObserver: NSKeyValueObservation?
    private var periodicTimeObserver: Any?
    private var endObserver: NSObjectProtocol?

    var onVodTimeTick: ((Double, Double) -> Void)?
    var onPlaybackEnded: (() -> Void)?

    init() {
        configureAudioSession()
        timeControlObserver = player.observe(\.timeControlStatus, options: [.new]) { [weak self] p, _ in
            Task { @MainActor in
                guard let self else { return }
                self.isBuffering = p.timeControlStatus == .waitingToPlayAtSpecifiedRate
                self.isPlaying = p.timeControlStatus == .playing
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
        seekToSeconds: Int = 0
    ) {
        stopRadio()
        errorMessage = nil

        // Continuous Live Continuity: if this exact stream is already loaded and healthy, keep playing seamlessly!
        if activeStreamURL == urlString, player.currentItem != nil, seekToSeconds == 0, errorMessage == nil {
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
        let options: [String: Any] = headers.isEmpty ? [:] : ["AVURLAssetHTTPHeaderFieldsKey": headers]
        let asset = AVURLAsset(url: url, options: options)
        let item = AVPlayerItem(asset: asset)
        item.preferredForwardBufferDuration = 6.0

        statusObserver?.invalidate()
        if let endObserver {
            NotificationCenter.default.removeObserver(endObserver)
            self.endObserver = nil
        }

        statusObserver = item.observe(\.status, options: [.new]) { [weak self] observedItem, _ in
            Task { @MainActor in
                guard let self else { return }
                switch observedItem.status {
                case .readyToPlay:
                    self.errorMessage = nil
                    self.applyCaptions(enabled: captionsEnabled, language: captionsLanguage)
                    if seekToSeconds >= 10 {
                        let target = CMTime(seconds: Double(seekToSeconds), preferredTimescale: 600)
                        await self.player.seek(to: target, toleranceBefore: .zero, toleranceAfter: .zero)
                    }
                case .failed:
                    self.errorMessage = observedItem.error?.localizedDescription ?? "Stream failed to load"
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
                self?.onPlaybackEnded?()
            }
        }

        player.replaceCurrentItem(with: item)
        player.isMuted = isMuted
        player.play()
    }

    func stopVideo() {
        statusObserver?.invalidate()
        statusObserver = nil
        if let endObserver {
            NotificationCenter.default.removeObserver(endObserver)
            self.endObserver = nil
        }
        player.pause()
        player.replaceCurrentItem(with: nil)
        activeStreamURL = nil
        isPlaying = false
        isBuffering = false
        errorMessage = nil
        currentTimeSeconds = 0
        durationSeconds = 0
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

    func seek(toSeconds seconds: Double) {
        let target = CMTime(seconds: max(0, seconds), preferredTimescale: 600)
        player.seek(to: target, toleranceBefore: .zero, toleranceAfter: .zero)
    }

    func applyCaptions(enabled: Bool, language: String) {
        guard let item = player.currentItem else { return }
        Task {
            guard let group = try? await item.asset.loadMediaSelectionGroup(for: .legible) else { return }
            await MainActor.run {
                if !enabled {
                    item.select(nil, in: group)
                    return
                }
                let preferred = group.options.first { opt in
                    let code = opt.locale?.language.languageCode?.identifier.lowercased() ?? ""
                    return code == language.lowercased()
                } ?? group.options.first
                if let preferred {
                    item.select(preferred, in: group)
                }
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
/// fullscreen, translucent guide backdrop, and corner PiP transitions.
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
        uiView.playerLayer.videoGravity = videoGravity
    }
}

final class PlayerLayerUIView: UIView {
    override class var layerClass: AnyClass { AVPlayerLayer.self }
    var playerLayer: AVPlayerLayer { layer as! AVPlayerLayer }
}
