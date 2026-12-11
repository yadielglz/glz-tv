import AVFoundation
import SwiftUI
import GlzTVCore

struct RootView: View {
    @EnvironmentObject var app: AppState

    var body: some View {
        ZStack {
            GlzTheme.bg.ignoresSafeArea()

            if !app.isPaired {
                PairingView()
            } else {
                pairedShell
            }

            // Live Show Reminder Notification Banner
            if let reminder = app.activeReminderBanner {
                VStack {
                    Spacer()
                    HStack {
                        Spacer()
                        reminderBanner(reminder)
                    }
                    .padding(.trailing, 54)
                    .padding(.bottom, 44)
                }
                .transition(.move(edge: .bottom).combined(with: .opacity))
                .zIndex(90)
            }

            // Toast Notification
            if let toast = app.toastMessage {
                VStack {
                    Text(toast)
                        .font(.system(size: 22, weight: .semibold))
                        .foregroundColor(.white)
                        .padding(.horizontal, 28)
                        .padding(.vertical, 14)
                        .background(GlzTheme.surfaceElevated.opacity(0.95))
                        .overlay(Capsule().stroke(GlzTheme.accent.opacity(0.6), lineWidth: 1.5))
                        .clipShape(Capsule())
                        .shadow(color: .black.opacity(0.55), radius: 16, y: 8)
                        .padding(.top, 36)
                    Spacer()
                }
                .zIndex(95)
            }
        }
        .animation(.easeOut(duration: 0.22), value: app.livePresentation)
        .animation(.easeOut(duration: 0.2), value: app.toastMessage)
    }

    private var pairedShell: some View {
        let mode = app.livePresentation
        let isGuideBackdrop = (mode == .guideBackdrop)

        return ZStack(alignment: .bottomTrailing) {
            // LAYER 0: Persistent Live Video Layer (Full-Screen for Fullscreen & Translucent Guide Backdrop)
            if mode == .fullscreen || mode == .guideBackdrop {
                PersistentVideoSurfaceView(
                    player: app.player.player,
                    videoGravity: .resizeAspect
                )
                .ignoresSafeArea()
                .zIndex(0)
            }

            // LAYER 1: Main tvOS Navigation Shell (Translucent glass over video when Guide Backdrop is active!)
            if mode != .fullscreen {
                ZStack {
                    if isGuideBackdrop {
                        Color(red: 0.025, green: 0.04, blue: 0.075)
                            .opacity(0.74)
                            .ignoresSafeArea()
                    } else {
                        GlzTheme.bg.ignoresSafeArea()
                    }

                    VStack(spacing: 0) {
                        topNavigationBar
                        Divider().background(Color.white.opacity(0.10))

                        Group {
                            switch app.activeTab {
                            case .home: HomeView()
                            case .guide: GuideView(isLiveBackdropActive: isGuideBackdrop)
                            case .sports: SportsView()
                            case .movies: MoviesView()
                            case .radio: RadioView()
                            case .weather: WeatherView()
                            case .settings: SettingsView()
                            }
                        }
                        .frame(maxWidth: .infinity, maxHeight: .infinity)
                    }
                }
                .zIndex(10)
                .onExitCommand {
                    if app.activeTab == .guide && app.liveStreamActive {
                        app.returnToFullscreenLive()
                    } else if app.activeTab != .home {
                        app.activeTab = .home
                    }
                }
            }

            // LAYER 2: Floating Corner Mini-Player (PiP) when browsing non-Guide tabs
            if mode == .pip, let liveCh = app.activeLiveChannel {
                floatingCornerPip(channel: liveCh)
                    .padding(.trailing, 48)
                    .padding(.bottom, 38)
                    .zIndex(40)
            }

            // LAYER 3: Fullscreen Live / VOD Player OSD Overlay
            if mode == .fullscreen {
                FullscreenPlayerOverlay()
                    .zIndex(60)
            }
        }
    }

    private var topNavigationBar: some View {
        HStack(spacing: 18) {
            HStack(spacing: 12) {
                Image("GlzLogo")
                    .resizable()
                    .scaledToFit()
                    .frame(height: 36)
                Text("GLZ TV")
                    .font(.system(size: 26, weight: .black))
                    .foregroundColor(.white)
            }
            .padding(.trailing, 18)

            ForEach(AppTab.allCases) { tab in
                Button {
                    app.activeTab = tab
                } label: {
                    HStack(spacing: 8) {
                        Image(systemName: tab.systemImage)
                            .font(.system(size: 18, weight: .semibold))
                        Text(tab.title)
                            .font(.system(size: 21, weight: app.activeTab == tab ? .bold : .medium))
                    }
                    .foregroundColor(app.activeTab == tab ? .white : GlzTheme.textSecondary)
                    .padding(.horizontal, 18)
                    .padding(.vertical, 10)
                    .background(app.activeTab == tab ? GlzTheme.accent.opacity(0.24) : Color.clear)
                    .overlay(
                        Capsule().stroke(app.activeTab == tab ? GlzTheme.accent : Color.clear, lineWidth: 1.5)
                    )
                    .clipShape(Capsule())
                }
                .buttonStyle(.plain)
            }

            Spacer()

            if app.liveStreamActive, let ch = app.activeLiveChannel {
                Button {
                    app.returnToFullscreenLive()
                } label: {
                    HStack(spacing: 8) {
                        Circle()
                            .fill(GlzTheme.liveRed)
                            .frame(width: 10, height: 10)
                        Text("Return to \(ch.title)")
                            .font(.system(size: 18, weight: .bold))
                            .lineLimit(1)
                    }
                    .foregroundColor(.white)
                    .padding(.horizontal, 18)
                    .padding(.vertical, 9)
                    .background(GlzTheme.liveRed.opacity(0.85))
                    .clipShape(Capsule())
                }
                .buttonStyle(.plain)
            }
        }
        .padding(.horizontal, 54)
        .padding(.vertical, 20)
    }

    private func floatingCornerPip(channel: Channel) -> some View {
        let nowProg = app.summary(for: channel)?.now
        return VStack(spacing: 0) {
            ZStack(alignment: .topLeading) {
                PersistentVideoSurfaceView(player: app.player.player, videoGravity: .resizeAspectFill)
                    .frame(width: 400, height: 225)
                    .clipped()

                HStack(spacing: 6) {
                    Circle().fill(GlzTheme.liveRed).frame(width: 8, height: 8)
                    Text("LIVE")
                        .font(.system(size: 14, weight: .heavy))
                        .foregroundColor(.white)
                }
                .padding(.horizontal, 10)
                .padding(.vertical, 4)
                .background(Color.black.opacity(0.72))
                .clipShape(Capsule())
                .padding(12)
            }

            HStack(spacing: 10) {
                VStack(alignment: .leading, spacing: 2) {
                    Text("CH \(channel.number) · \(channel.title)")
                        .font(.system(size: 17, weight: .bold))
                        .foregroundColor(.white)
                        .lineLimit(1)
                    Text(nowProg?.title ?? "Live Broadcast")
                        .font(.system(size: 14))
                        .foregroundColor(GlzTheme.textSecondary)
                        .lineLimit(1)
                }
                Spacer(minLength: 4)

                Button {
                    app.returnToFullscreenLive()
                } label: {
                    Image(systemName: "arrow.up.left.and.arrow.down.right")
                        .font(.system(size: 16, weight: .bold))
                        .padding(8)
                }
                .buttonStyle(.plain)

                Button {
                    app.player.toggleMute()
                } label: {
                    Image(systemName: app.player.isMuted ? "speaker.slash.fill" : "speaker.wave.2.fill")
                        .font(.system(size: 16, weight: .bold))
                        .padding(8)
                }
                .buttonStyle(.plain)

                Button {
                    app.stopLivePlayback()
                } label: {
                    Image(systemName: "xmark")
                        .font(.system(size: 16, weight: .bold))
                        .padding(8)
                }
                .buttonStyle(.plain)
            }
            .padding(.horizontal, 14)
            .padding(.vertical, 10)
            .frame(width: 400)
            .background(GlzTheme.surface.opacity(0.95))
        }
        .cornerRadius(16)
        .overlay(
            RoundedRectangle(cornerRadius: 16)
                .stroke(GlzTheme.accent.opacity(0.65), lineWidth: 2)
        )
        .shadow(color: .black.opacity(0.75), radius: 28, y: 12)
    }

    private func reminderBanner(_ rem: ProgramReminder) -> some View {
        HStack(spacing: 20) {
            VStack(alignment: .leading, spacing: 4) {
                Text("STARTING NOW")
                    .font(.system(size: 15, weight: .heavy))
                    .foregroundColor(GlzTheme.gold)
                Text(rem.programTitle)
                    .font(.system(size: 24, weight: .bold))
                    .foregroundColor(.white)
                    .lineLimit(1)
                Text("CH \(rem.channelNum ?? "--") · \(rem.channelTitle)")
                    .font(.system(size: 18))
                    .foregroundColor(GlzTheme.textSecondary)
            }

            Button("Watch Now") {
                app.activeReminderBanner = nil
                if let ch = app.channels.first(where: { $0.canonicalKey == rem.channelKey }) {
                    app.watchChannel(ch)
                }
            }
            .buttonStyle(.borderedProminent)

            Button("Dismiss") {
                app.activeReminderBanner = nil
            }
            .buttonStyle(.bordered)
        }
        .padding(24)
        .background(GlzTheme.surface.opacity(0.96))
        .cornerRadius(18)
        .overlay(RoundedRectangle(cornerRadius: 18).stroke(GlzTheme.gold.opacity(0.65), lineWidth: 2))
        .shadow(color: .black.opacity(0.7), radius: 24, y: 10)
    }
}

struct FullscreenPlayerOverlay: View {
    @EnvironmentObject var app: AppState
    @State private var showOsd: Bool = true
    @State private var hideTask: Task<Void, Never>?

    var body: some View {
        ZStack {
            // Invisible tap/focus catcher when OSD is hidden
            if !showOsd {
                Color.clear
                    .contentShape(Rectangle())
                    .focusable(true)
                    .onTapGesture { revealOsd() }
            }

            if let err = app.player.errorMessage {
                VStack(spacing: 16) {
                    Image(systemName: "exclamationmark.triangle.fill")
                        .font(.system(size: 46))
                        .foregroundColor(GlzTheme.gold)
                    Text(err)
                        .font(.system(size: 24, weight: .semibold))
                        .foregroundColor(.white)
                    Button("Back to Guide") {
                        app.exitFullscreen(toTab: .guide)
                    }
                    .buttonStyle(.borderedProminent)
                }
                .padding(32)
                .background(GlzTheme.surface.opacity(0.92))
                .cornerRadius(18)
            }

            if showOsd {
                VStack {
                    // Top OSD Bar
                    HStack(spacing: 14) {
                        Button("← Back") { app.exitFullscreen() }
                        if app.activeMovie == nil {
                            Button("Guide") { app.exitFullscreen(toTab: .guide) }
                        }
                        Spacer()
                        if let ch = app.activeLiveChannel, app.activeMovie == nil {
                            Button(app.isFavorite(ch) ? "★ Favorited" : "☆ Favorite") {
                                app.toggleFavorite(ch)
                                revealOsd()
                            }
                        }
                        Button(app.captionsEnabled ? "CC: ON" : "CC: OFF") {
                            app.toggleCaptions()
                            revealOsd()
                        }
                        Button(app.player.isMuted ? "Unmute" : "Mute") {
                            app.player.toggleMute()
                            revealOsd()
                        }
                    }
                    .padding(.horizontal, 56)
                    .padding(.top, 38)

                    Spacer()

                    // Bottom Info & Transport Bar
                    VStack(alignment: .leading, spacing: 16) {
                        if let movie = app.activeMovie {
                            Text("ON DEMAND")
                                .font(.system(size: 16, weight: .heavy))
                                .foregroundColor(GlzTheme.accent)
                            Text(movie.title)
                                .font(.system(size: 36, weight: .black))
                                .foregroundColor(.white)
                            if app.player.durationSeconds > 0 {
                                HStack(spacing: 14) {
                                    Text(formatResumeTime(seconds: Int(app.player.currentTimeSeconds)))
                                        .font(.system(size: 18, design: .monospaced))
                                    ProgressView(value: app.player.currentTimeSeconds, total: max(1, app.player.durationSeconds))
                                        .tint(GlzTheme.accent)
                                    Text(formatResumeTime(seconds: Int(app.player.durationSeconds)))
                                        .font(.system(size: 18, design: .monospaced))
                                }
                                .foregroundColor(GlzTheme.textSecondary)
                            }
                        } else if let ch = app.activeLiveChannel {
                            let prog = app.summary(for: ch)?.now
                            HStack(spacing: 12) {
                                Circle().fill(GlzTheme.liveRed).frame(width: 10, height: 10)
                                Text("CH \(ch.number) · \(ch.group)")
                                    .font(.system(size: 18, weight: .bold))
                                    .foregroundColor(GlzTheme.accent)
                            }
                            Text(ch.title)
                                .font(.system(size: 36, weight: .black))
                                .foregroundColor(.white)
                            Text(prog?.title ?? "Live Broadcast")
                                .font(.system(size: 22, weight: .medium))
                                .foregroundColor(GlzTheme.textSecondary)
                        }

                        HStack(spacing: 16) {
                            if app.activeMovie == nil {
                                Button("CH −") { app.surfChannel(delta: -1); revealOsd() }
                            } else {
                                Button("↺ −15s") { app.player.seek(toSeconds: app.player.currentTimeSeconds - 15); revealOsd() }
                                Button("Restart") { app.player.seek(toSeconds: 0); revealOsd() }
                            }

                            Button(app.player.isPlaying ? "Pause" : "Play") {
                                app.player.togglePlayPause()
                                revealOsd()
                            }
                            .buttonStyle(.borderedProminent)

                            if app.activeMovie == nil {
                                Button("CH +") { app.surfChannel(delta: 1); revealOsd() }
                            } else {
                                Button("+15s ↻") { app.player.seek(toSeconds: app.player.currentTimeSeconds + 15); revealOsd() }
                            }
                        }
                    }
                    .padding(.horizontal, 56)
                    .padding(.bottom, 44)
                    .frame(maxWidth: .infinity, alignment: .leading)
                    .background(
                        LinearGradient(
                            colors: [.clear, Color.black.opacity(0.88)],
                            startPoint: .top,
                            endPoint: .bottom
                        )
                    )
                }
                .background(
                    LinearGradient(
                        colors: [Color.black.opacity(0.70), .clear, .clear],
                        startPoint: .top,
                        endPoint: .bottom
                    )
                    .ignoresSafeArea()
                )
            }
        }
        .onAppear { revealOsd() }
        .onPlayPauseCommand {
            app.player.togglePlayPause()
            revealOsd()
        }
        .onExitCommand {
            if showOsd {
                showOsd = false
            } else {
                // Never kills Live TV — returns seamlessly to Guide translucent backdrop or PiP!
                app.exitFullscreen()
            }
        }
    }

    private func revealOsd() {
        showOsd = true
        hideTask?.cancel()
        hideTask = Task {
            try? await Task.sleep(nanoseconds: 7_000_000_000)
            if !Task.isCancelled {
                await MainActor.run { showOsd = false }
            }
        }
    }
}
