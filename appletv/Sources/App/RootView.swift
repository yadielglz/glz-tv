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

            // Frosted Glass Live Show Reminder Notification
            if let reminder = app.activeReminderBanner {
                VStack {
                    Spacer()
                    HStack {
                        Spacer()
                        reminderBanner(reminder)
                    }
                    .padding(.trailing, 64)
                    .padding(.bottom, 52)
                }
                .transition(.move(edge: .bottom).combined(with: .opacity))
                .zIndex(90)
            }

            // Frosted Glass Toast Notification
            if let toast = app.toastMessage {
                VStack {
                    Text(toast)
                        .font(.system(size: 21, weight: .semibold, design: .rounded))
                        .foregroundColor(.white)
                        .padding(.horizontal, 30)
                        .padding(.vertical, 14)
                        .background(.ultraThinMaterial, in: Capsule())
                        .overlay(Capsule().stroke(Color.white.opacity(0.24), lineWidth: 1.2))
                        .shadow(color: .black.opacity(0.55), radius: 22, y: 10)
                        .padding(.top, 44)
                    Spacer()
                }
                .transition(.opacity.combined(with: .move(edge: .top)))
                .zIndex(95)
            }

            // Optional In-App Ambient Screensaver (only on browse tabs when idle)
            if app.isScreensaverActive {
                AmbientScreensaverView()
                    .environmentObject(app)
                    .transition(.opacity)
                    .zIndex(100)
            }
        }
        .animation(.spring(response: 0.3, dampingFraction: 0.85), value: app.livePresentation)
        .animation(.easeOut(duration: 0.22), value: app.toastMessage)
        .animation(.easeInOut(duration: 0.45), value: app.isScreensaverActive)
    }

    private var pairedShell: some View {
        let mode = app.livePresentation
        let isGuideBackdrop = (mode == .guideBackdrop)

        return ZStack(alignment: .bottomTrailing) {
            // LAYER 0: Persistent Live Video Layer (Full-Screen for Fullscreen & Translucent Guide Backdrop)
            if mode == .fullscreen || mode == .guideBackdrop {
                PersistentVideoSurfaceView(
                    player: app.player.player,
                    videoGravity: mode == .fullscreen ? app.player.avVideoGravity : .resizeAspect
                )
                .ignoresSafeArea()
                .zIndex(0)
            }

            // LAYER 1: Native Apple tvOS Top Floating Glass TabView
            if mode != .fullscreen {
                ZStack(alignment: .topTrailing) {
                    if isGuideBackdrop {
                        LinearGradient(
                            colors: [
                                Color.black.opacity(0.72),
                                Color.black.opacity(0.58),
                                Color.black.opacity(0.80)
                            ],
                            startPoint: .top,
                            endPoint: .bottom
                        )
                        .ignoresSafeArea()
                    } else {
                        GlzTheme.bg.ignoresSafeArea()
                    }

                    TabView(selection: $app.activeTab) {
                        HomeView()
                            .tabItem { Label("Home", systemImage: "house.fill") }
                            .tag(AppTab.home)

                        GuideView(isLiveBackdropActive: isGuideBackdrop)
                            .tabItem { Label("Guide", systemImage: "tv.fill") }
                            .tag(AppTab.guide)

                        SportsView()
                            .tabItem { Label("Sports", systemImage: "sportscourt.fill") }
                            .tag(AppTab.sports)

                        MoviesView()
                            .tabItem { Label("Movies", systemImage: "film.fill") }
                            .tag(AppTab.movies)

                        RadioView()
                            .tabItem { Label("Radio", systemImage: "radio.fill") }
                            .tag(AppTab.radio)

                        WeatherView()
                            .tabItem { Label("Weather", systemImage: "cloud.sun.fill") }
                            .tag(AppTab.weather)

                        SettingsView()
                            .tabItem { Label("Settings", systemImage: "gearshape.fill") }
                            .tag(AppTab.settings)
                    }

                    // Compact Apple-Glass Top-Right Clock + Weather + Sleep Countdown Pill
                    topRightStatusPill
                        .padding(.top, 36)
                        .padding(.trailing, 64)
                        .allowsHitTesting(false)
                }
                .zIndex(10)
                .onExitCommand {
                    app.touchUserInteraction()
                    if app.activeTab == .guide && app.liveStreamActive {
                        app.returnToFullscreenLive()
                    } else if app.activeTab != .home {
                        app.activeTab = .home
                    }
                }
            }

            // LAYER 2A: Apple-Style Floating Corner Mini-Player (PiP) on non-Guide/non-Home tabs
            if mode == .pip, let liveCh = app.activeLiveChannel {
                floatingCornerPip(channel: liveCh)
                    .padding(.trailing, 56)
                    .padding(.bottom, 44)
                    .transition(.scale(scale: 0.92).combined(with: .opacity))
                    .zIndex(40)
            }

            // LAYER 2B: Floating Corner Mini-Radio Pill when listening to Radio on other tabs
            if mode != .fullscreen && mode != .pip && app.activeTab != .radio,
               let station = app.activeRadioStation {
                floatingMiniRadioBar(station: station)
                    .padding(.trailing, 56)
                    .padding(.bottom, 44)
                    .transition(.scale(scale: 0.92).combined(with: .opacity))
                    .zIndex(40)
            }

            // LAYER 3: Fullscreen Live / VOD Player with Apple Glass OSD & Siri Remote Controls
            if mode == .fullscreen {
                FullscreenPlayerOverlay()
                    .transition(.opacity)
                    .zIndex(60)
            }
        }
    }

    private var topRightStatusPill: some View {
        HStack(spacing: 14) {
            if app.sleepTimerRemainingSec > 0 {
                HStack(spacing: 6) {
                    Image(systemName: "moon.zzz.fill")
                        .font(.system(size: 14, weight: .bold))
                        .foregroundColor(GlzTheme.gold)
                    Text(formatSleepCountdown(remainingSeconds: app.sleepTimerRemainingSec))
                        .font(.system(size: 15, weight: .bold, design: .monospaced))
                        .foregroundColor(GlzTheme.gold)
                }
                Divider().frame(height: 16).background(Color.white.opacity(0.22))
            }

            if let w = app.weather {
                HStack(spacing: 6) {
                    Image(systemName: weatherStatusSymbol(w.code))
                        .font(.system(size: 16, weight: .semibold))
                        .foregroundColor(GlzTheme.accent)
                    Text("\(w.tempF)°")
                        .font(.system(size: 17, weight: .bold, design: .rounded))
                        .foregroundColor(.white)
                }
                Divider().frame(height: 16).background(Color.white.opacity(0.22))
            }

            if !app.currentClockText.isEmpty {
                Text(app.currentClockText)
                    .font(.system(size: 17, weight: .semibold, design: .rounded))
                    .foregroundColor(.white.opacity(0.92))
            }
        }
        .padding(.horizontal, 18)
        .padding(.vertical, 9)
        .background(.ultraThinMaterial, in: Capsule())
        .overlay(Capsule().stroke(Color.white.opacity(0.18), lineWidth: 1))
    }

    private func floatingMiniRadioBar(station: RadioStation) -> some View {
        HStack(spacing: 14) {
            RemoteImageView(urlString: station.logoUrl, contentMode: .fit)
                .frame(width: 54, height: 54)
                .clipShape(RoundedRectangle(cornerRadius: 12, style: .continuous))

            VStack(alignment: .leading, spacing: 2) {
                HStack(spacing: 6) {
                    Circle().fill(app.isRadioPlaying ? GlzTheme.accent : GlzTheme.textTertiary).frame(width: 7, height: 7)
                    Text(app.isRadioPlaying ? "LIVE RADIO" : "PAUSED")
                        .font(.system(size: 12, weight: .heavy, design: .rounded))
                        .tracking(0.8)
                        .foregroundColor(GlzTheme.accent)
                }
                Text(station.name)
                    .font(.system(size: 18, weight: .bold, design: .rounded))
                    .foregroundColor(.white)
                    .lineLimit(1)
            }
            .frame(maxWidth: 190, alignment: .leading)

            Button {
                app.toggleRadioPlayPause()
            } label: {
                Image(systemName: app.isRadioPlaying ? "pause.fill" : "play.fill")
            }
            .buttonStyle(GlzGlassIconButtonStyle(size: 42))

            Button {
                app.stopRadio()
            } label: {
                Image(systemName: "xmark")
            }
            .buttonStyle(GlzGlassIconButtonStyle(size: 42))
        }
        .padding(.horizontal, 16)
        .padding(.vertical, 12)
        .background(.regularMaterial, in: RoundedRectangle(cornerRadius: 20, style: .continuous))
        .overlay(
            RoundedRectangle(cornerRadius: 20, style: .continuous)
                .stroke(GlzTheme.accent.opacity(0.45), lineWidth: 1.5)
        )
        .shadow(color: .black.opacity(0.68), radius: 28, y: 14)
    }

    private func floatingCornerPip(channel: Channel) -> some View {
        let nowProg = app.summary(for: channel)?.now
        return VStack(spacing: 0) {
            ZStack(alignment: .topLeading) {
                PersistentVideoSurfaceView(player: app.player.player, videoGravity: .resizeAspectFill)
                    .frame(width: 400, height: 225)
                    .clipped()

                LinearGradient(
                    colors: [Color.black.opacity(0.62), .clear],
                    startPoint: .top,
                    endPoint: .center
                )
                .frame(height: 80)

                HStack(spacing: 7) {
                    Circle().fill(GlzTheme.liveRed).frame(width: 8, height: 8)
                    Text("LIVE")
                        .font(.system(size: 13, weight: .heavy, design: .rounded))
                        .tracking(0.8)
                        .foregroundColor(.white)
                }
                .padding(.horizontal, 11)
                .padding(.vertical, 5)
                .background(.ultraThinMaterial, in: Capsule())
                .overlay(Capsule().stroke(Color.white.opacity(0.22), lineWidth: 1))
                .padding(14)
            }

            HStack(spacing: 10) {
                VStack(alignment: .leading, spacing: 2) {
                    Text("CH \(channel.number) · \(channel.title)")
                        .font(.system(size: 17, weight: .bold, design: .rounded))
                        .foregroundColor(.white)
                        .lineLimit(1)
                    Text(nowProg?.title ?? "Live Broadcast")
                        .font(.system(size: 14, weight: .medium))
                        .foregroundColor(GlzTheme.textSecondary)
                        .lineLimit(1)
                }
                Spacer(minLength: 4)

                Button {
                    app.returnToFullscreenLive()
                } label: {
                    Image(systemName: "arrow.up.left.and.arrow.down.right")
                }
                .buttonStyle(GlzGlassIconButtonStyle(size: 42))

                Button {
                    app.player.toggleMute()
                } label: {
                    Image(systemName: app.player.isMuted ? "speaker.slash.fill" : "speaker.wave.2.fill")
                }
                .buttonStyle(GlzGlassIconButtonStyle(size: 42))

                Button {
                    app.stopLivePlayback()
                } label: {
                    Image(systemName: "xmark")
                }
                .buttonStyle(GlzGlassIconButtonStyle(size: 42))
            }
            .padding(.horizontal, 16)
            .padding(.vertical, 12)
            .frame(width: 400)
            .background(.regularMaterial)
        }
        .clipShape(RoundedRectangle(cornerRadius: 20, style: .continuous))
        .overlay(
            RoundedRectangle(cornerRadius: 20, style: .continuous)
                .stroke(Color.white.opacity(0.26), lineWidth: 1.5)
        )
        .shadow(color: .black.opacity(0.72), radius: 34, y: 16)
    }

    private func reminderBanner(_ rem: ProgramReminder) -> some View {
        HStack(spacing: 22) {
            VStack(alignment: .leading, spacing: 5) {
                HStack(spacing: 8) {
                    Image(systemName: "bell.fill")
                        .foregroundColor(GlzTheme.gold)
                    Text("STARTING NOW")
                        .font(.system(size: 15, weight: .heavy, design: .rounded))
                        .tracking(1.0)
                        .foregroundColor(GlzTheme.gold)
                }
                Text(rem.programTitle)
                    .font(.system(size: 24, weight: .bold, design: .rounded))
                    .foregroundColor(.white)
                    .lineLimit(1)
                Text("CH \(rem.channelNum ?? "--") · \(rem.channelTitle)")
                    .font(.system(size: 18, weight: .medium))
                    .foregroundColor(GlzTheme.textSecondary)
            }

            Button("Watch Now") {
                app.activeReminderBanner = nil
                if let ch = app.channels.first(where: { $0.canonicalKey == rem.channelKey }) {
                    app.watchChannel(ch)
                }
            }
            .buttonStyle(GlzGlassButtonStyle(prominent: true, compact: true))

            Button("Dismiss") {
                app.activeReminderBanner = nil
            }
            .buttonStyle(GlzGlassButtonStyle(compact: true))
        }
        .padding(.horizontal, 28)
        .padding(.vertical, 22)
        .background(.regularMaterial, in: RoundedRectangle(cornerRadius: 22, style: .continuous))
        .overlay(
            RoundedRectangle(cornerRadius: 22, style: .continuous)
                .stroke(GlzTheme.gold.opacity(0.55), lineWidth: 1.5)
        )
        .shadow(color: .black.opacity(0.72), radius: 28, y: 12)
    }

    private func weatherStatusSymbol(_ code: Int) -> String {
        switch code {
        case 0: return "sun.max.fill"
        case 1, 2: return "cloud.sun.fill"
        case 3: return "cloud.fill"
        case 45, 48: return "cloud.fog.fill"
        case 51...67, 80...82: return "cloud.rain.fill"
        case 71...77, 85...86: return "cloud.snow.fill"
        case 95...99: return "cloud.bolt.rain.fill"
        default: return "cloud.sun.fill"
        }
    }
}

// MARK: - Ambient Idle Screensaver

struct AmbientScreensaverView: View {
    @EnvironmentObject var app: AppState
    @State private var driftOffset: CGSize = .zero
    @State private var backdropIndex: Int = 0
    @State private var driftTask: Task<Void, Never>?

    private var backdrops: [String] {
        var urls: [String] = []
        if let hero = app.branding?.heroImageUrl, !hero.isEmpty { urls.append(hero) }
        for mv in app.movies {
            if let b = mv.backdropUrl, !b.isEmpty, !urls.contains(b) { urls.append(b) }
        }
        return urls
    }

    var body: some View {
        ZStack {
            Color.black.ignoresSafeArea()

            if !backdrops.isEmpty {
                let url = backdrops[backdropIndex % backdrops.count]
                RemoteImageView(urlString: url, contentMode: .fill)
                    .ignoresSafeArea()
                    .opacity(0.45)
                    .animation(.easeInOut(duration: 1.2), value: backdropIndex)
            } else {
                RadialGradient(
                    colors: [GlzTheme.accent.opacity(0.24), GlzTheme.bg],
                    center: .topTrailing,
                    startRadius: 80,
                    endRadius: 1100
                )
                .ignoresSafeArea()
            }

            LinearGradient(
                colors: [Color.black.opacity(0.4), Color.black.opacity(0.72)],
                startPoint: .top,
                endPoint: .bottom
            )
            .ignoresSafeArea()

            VStack(alignment: .leading, spacing: 18) {
                Image("GlzLogo")
                    .resizable()
                    .scaledToFit()
                    .frame(height: 40)
                    .opacity(0.9)

                Text(app.currentClockText.isEmpty ? "GLZ TV" : app.currentClockText)
                    .font(.system(size: 132, weight: .ultraLight, design: .rounded))
                    .foregroundColor(.white)

                HStack(spacing: 20) {
                    if let w = app.weather {
                        Text("\(w.location)  ·  \(w.tempF)°F")
                            .font(.system(size: 30, weight: .medium, design: .rounded))
                            .foregroundColor(GlzTheme.textSecondary)
                    }
                    if let ch = app.activeLiveChannel {
                        Text("·  Live: CH \(ch.number) \(ch.title)")
                            .font(.system(size: 26, weight: .semibold, design: .rounded))
                            .foregroundColor(GlzTheme.accent)
                    }
                }

                Text("Press any button on Siri Remote to wake")
                    .font(.system(size: 18, weight: .medium, design: .rounded))
                    .foregroundColor(GlzTheme.textTertiary)
                    .padding(.top, 12)
            }
            .offset(driftOffset)
            .animation(.easeInOut(duration: 8.0), value: driftOffset)
        }
        .focusable(true)
        .onTapGesture { app.touchUserInteraction() }
        .onExitCommand { app.touchUserInteraction() }
        .onPlayPauseCommand { app.touchUserInteraction() }
        .onMoveCommand { _ in app.touchUserInteraction() }
        .onAppear {
            driftTask = Task {
                let positions: [CGSize] = [
                    CGSize(width: -60, height: -30),
                    CGSize(width: 60, height: -20),
                    CGSize(width: 40, height: 40),
                    CGSize(width: -50, height: 35)
                ]
                var step = 0
                while !Task.isCancelled {
                    try? await Task.sleep(nanoseconds: 14_000_000_000)
                    if Task.isCancelled { break }
                    step += 1
                    await MainActor.run {
                        driftOffset = positions[step % positions.count]
                        if !backdrops.isEmpty { backdropIndex = step }
                    }
                }
            }
        }
        .onDisappear { driftTask?.cancel() }
    }
}

// MARK: - Apple tvOS Glass Fullscreen Player OSD, Quick Channel Drawer & Audio/CC Sheet

struct FullscreenPlayerOverlay: View {
    @EnvironmentObject var app: AppState
    @State private var showOsd: Bool = true
    @State private var showQuickChannels: Bool = false
    @State private var showTracksSheet: Bool = false
    @State private var hideTask: Task<Void, Never>?

    var body: some View {
        ZStack {
            // Focus catcher when OSD & drawer are hidden:
            // Siri Remote Up/Down surfs CH+/CH- immediately; Select opens full OSD!
            if !showOsd && !showQuickChannels {
                Color.clear
                    .contentShape(Rectangle())
                    .focusable(true)
                    .onTapGesture { revealOsd() }
                    .onMoveCommand { direction in
                        if app.activeMovie == nil {
                            switch direction {
                            case .up:
                                app.surfChannel(delta: 1, showQuickBanner: true)
                            case .down:
                                app.surfChannel(delta: -1, showQuickBanner: true)
                            default:
                                revealOsd()
                            }
                        } else {
                            revealOsd()
                        }
                    }
            }

            // Sleek Auto-Hiding Channel Surf Banner (when surfing via Up/Down while OSD is hidden)
            if !showOsd && !showQuickChannels, let surfCh = app.surfBannerChannel {
                VStack {
                    Spacer()
                    channelSurfMiniBanner(surfCh)
                        .padding(.bottom, 56)
                }
                .transition(.move(edge: .bottom).combined(with: .opacity))
            }

            // Buffering / Auto-Reconnecting Pill
            if (app.player.isBuffering || app.player.isReconnecting) && app.player.errorMessage == nil {
                HStack(spacing: 14) {
                    ProgressView()
                    Text(app.player.isReconnecting
                        ? "Reconnecting Stream (\(app.player.reconnectAttempt)/3)…"
                        : "Tuning Stream…")
                        .font(.system(size: 20, weight: .semibold, design: .rounded))
                        .foregroundColor(.white)
                }
                .padding(.horizontal, 26)
                .padding(.vertical, 14)
                .background(.ultraThinMaterial, in: Capsule())
                .overlay(Capsule().stroke(Color.white.opacity(0.2), lineWidth: 1))
            }

            // Error Card
            if let err = app.player.errorMessage {
                VStack(spacing: 20) {
                    Image(systemName: "exclamationmark.triangle.fill")
                        .font(.system(size: 48))
                        .foregroundColor(GlzTheme.gold)
                    Text(err)
                        .font(.system(size: 24, weight: .semibold, design: .rounded))
                        .foregroundColor(.white)
                        .multilineTextAlignment(.center)
                    HStack(spacing: 16) {
                        Button("Retry") {
                            if let mv = app.activeMovie {
                                app.watchMovie(mv)
                            } else if let ch = app.activeLiveChannel {
                                app.player.stopVideo()
                                app.watchChannel(ch)
                            }
                        }
                        .buttonStyle(GlzGlassButtonStyle(prominent: true, compact: true))

                        Button("Back to Guide") {
                            app.exitFullscreen(toTab: .guide)
                        }
                        .buttonStyle(GlzGlassButtonStyle(compact: true))
                    }
                }
                .padding(38)
                .background(.regularMaterial, in: RoundedRectangle(cornerRadius: 24, style: .continuous))
                .overlay(RoundedRectangle(cornerRadius: 24, style: .continuous).stroke(Color.white.opacity(0.22), lineWidth: 1.5))
                .shadow(color: .black.opacity(0.65), radius: 30, y: 12)
            }

            // Apple Glass Transport & Info OSD (keeps all GLZ TV controls)
            if showOsd && !showQuickChannels {
                VStack(spacing: 0) {
                    // Top Glass Action Bar
                    HStack(spacing: 12) {
                        Button {
                            app.exitFullscreen()
                        } label: {
                            Label("Back", systemImage: "chevron.left")
                        }
                        .buttonStyle(GlzGlassButtonStyle(compact: true))

                        if app.activeMovie == nil {
                            Button {
                                app.exitFullscreen(toTab: .guide)
                            } label: {
                                Label("Guide", systemImage: "tv")
                            }
                            .buttonStyle(GlzGlassButtonStyle(compact: true))

                            Button {
                                hideTask?.cancel()
                                showQuickChannels = true
                            } label: {
                                Label("Channels", systemImage: "list.bullet")
                            }
                            .buttonStyle(GlzGlassButtonStyle(compact: true))

                            if let prev = app.previousLiveChannel {
                                Button {
                                    app.recallPreviousChannel()
                                    revealOsd()
                                } label: {
                                    Label("Last: \(prev.number)", systemImage: "arrow.uturn.backward")
                                }
                                .buttonStyle(GlzGlassButtonStyle(compact: true))
                            }
                        }

                        Spacer()

                        if let ch = app.activeLiveChannel, app.activeMovie == nil {
                            Button {
                                app.toggleFavorite(ch)
                                revealOsd()
                            } label: {
                                Label(
                                    app.isFavorite(ch) ? "Fav ★" : "Favorite",
                                    systemImage: app.isFavorite(ch) ? "star.fill" : "star"
                                )
                            }
                            .buttonStyle(GlzGlassButtonStyle(compact: true))
                        }

                        Button {
                            app.player.refreshAvailableTracks()
                            hideTask?.cancel()
                            showTracksSheet = true
                        } label: {
                            Label(app.captionsEnabled ? "Audio & CC" : "Audio/CC", systemImage: "captions.bubble")
                        }
                        .buttonStyle(GlzGlassButtonStyle(compact: true))

                        Button {
                            app.cycleAspectMode()
                            revealOsd()
                        } label: {
                            Label(app.aspectMode.label, systemImage: "aspectratio")
                        }
                        .buttonStyle(GlzGlassButtonStyle(compact: true))

                        Button {
                            app.cycleSleepTimer()
                            revealOsd()
                        } label: {
                            Label(
                                app.sleepTimerRemainingSec > 0
                                    ? formatSleepCountdown(remainingSeconds: app.sleepTimerRemainingSec)
                                    : "Sleep",
                                systemImage: "moon.zzz"
                            )
                        }
                        .buttonStyle(GlzGlassButtonStyle(compact: true))

                        Button {
                            app.player.toggleMute()
                            revealOsd()
                        } label: {
                            Image(systemName: app.player.isMuted ? "speaker.slash.fill" : "speaker.wave.2.fill")
                        }
                        .buttonStyle(GlzGlassIconButtonStyle(size: 50))
                    }
                    .padding(.horizontal, GlzTheme.horizontalMargin)
                    .padding(.top, 44)

                    Spacer()

                    // Bottom Info & Transport Scrim
                    VStack(alignment: .leading, spacing: 20) {
                        if let movie = app.activeMovie {
                            movieOsdInfo(movie)
                        } else if let ch = app.activeLiveChannel {
                            liveOsdInfo(ch)
                        }

                        HStack(spacing: 16) {
                            if app.activeMovie == nil {
                                Button {
                                    app.surfChannel(delta: -1)
                                    revealOsd()
                                } label: {
                                    Label("CH −", systemImage: "chevron.down")
                                }
                                .buttonStyle(GlzGlassButtonStyle(compact: true))
                            } else {
                                Button {
                                    app.player.seek(toSeconds: app.player.currentTimeSeconds - 15)
                                    revealOsd()
                                } label: {
                                    Label("−15s", systemImage: "gobackward.15")
                                }
                                .buttonStyle(GlzGlassButtonStyle(compact: true))

                                Button {
                                    app.player.seek(toSeconds: 0)
                                    revealOsd()
                                } label: {
                                    Label("Restart", systemImage: "arrow.counterclockwise")
                                }
                                .buttonStyle(GlzGlassButtonStyle(compact: true))
                            }

                            Button {
                                app.player.togglePlayPause()
                                revealOsd()
                            } label: {
                                Label(
                                    app.player.isPlaying ? "Pause" : "Play",
                                    systemImage: app.player.isPlaying ? "pause.fill" : "play.fill"
                                )
                            }
                            .buttonStyle(GlzGlassButtonStyle(prominent: true, compact: true))

                            if app.activeMovie == nil {
                                Button {
                                    app.surfChannel(delta: 1)
                                    revealOsd()
                                } label: {
                                    Label("CH +", systemImage: "chevron.up")
                                }
                                .buttonStyle(GlzGlassButtonStyle(compact: true))
                            } else {
                                Button {
                                    app.player.seek(toSeconds: app.player.currentTimeSeconds + 15)
                                    revealOsd()
                                } label: {
                                    Label("+15s", systemImage: "goforward.15")
                                }
                                .buttonStyle(GlzGlassButtonStyle(compact: true))
                            }

                            Spacer()
                        }
                    }
                    .padding(.horizontal, GlzTheme.horizontalMargin)
                    .padding(.top, 36)
                    .padding(.bottom, 50)
                    .frame(maxWidth: .infinity, alignment: .leading)
                    .background(
                        LinearGradient(
                            colors: [.clear, Color.black.opacity(0.68), Color.black.opacity(0.92)],
                            startPoint: .top,
                            endPoint: .bottom
                        )
                        .ignoresSafeArea(edges: .bottom)
                    )
                }
                .background(
                    LinearGradient(
                        colors: [Color.black.opacity(0.72), .clear, .clear],
                        startPoint: .top,
                        endPoint: .center
                    )
                    .ignoresSafeArea()
                )
                .transition(.opacity)
            }

            // Slide-in Apple-Glass Quick Channel Surfer Drawer over Live Video
            if showQuickChannels {
                HStack {
                    quickChannelsDrawer
                    Spacer()
                }
                .transition(.move(edge: .leading).combined(with: .opacity))
            }
        }
        .animation(.easeInOut(duration: 0.22), value: showOsd)
        .animation(.spring(response: 0.3, dampingFraction: 0.85), value: showQuickChannels)
        .onAppear { revealOsd() }
        .onPlayPauseCommand {
            app.player.togglePlayPause()
            revealOsd()
        }
        .onExitCommand {
            if showQuickChannels {
                showQuickChannels = false
                revealOsd()
            } else if showOsd {
                showOsd = false
            } else {
                app.exitFullscreen()
            }
        }
        .sheet(isPresented: $showTracksSheet, onDismiss: { revealOsd() }) {
            AudioSubtitlesSheet()
                .environmentObject(app)
        }
    }

    private var quickChannelsDrawer: some View {
        VStack(alignment: .leading, spacing: 18) {
            HStack {
                Text("Quick Channels")
                    .font(.system(size: 28, weight: .bold, design: .rounded))
                    .foregroundColor(.white)
                Spacer()
                Button("Close") {
                    showQuickChannels = false
                    revealOsd()
                }
                .buttonStyle(GlzGlassButtonStyle(compact: true))
            }

            ScrollView(.vertical, showsIndicators: false) {
                LazyVStack(spacing: 10) {
                    ForEach(app.channels) { ch in
                        let summary = app.summary(for: ch)
                        let active = app.activeLiveChannel?.id == ch.id
                        Button {
                            app.watchChannel(ch)
                            showQuickChannels = false
                            revealOsd()
                        } label: {
                            HStack(spacing: 14) {
                                Text(ch.number)
                                    .font(.system(size: 19, weight: .bold, design: .monospaced))
                                    .foregroundColor(active ? GlzTheme.liveRed : GlzTheme.accent)
                                    .frame(width: 56, alignment: .trailing)
                                RemoteImageView(urlString: ch.logoUrl, contentMode: .fit)
                                    .frame(width: 52, height: 34)
                                    .cornerRadius(6)
                                VStack(alignment: .leading, spacing: 2) {
                                    Text(ch.title)
                                        .font(.system(size: 19, weight: .bold, design: .rounded))
                                        .foregroundColor(.white)
                                        .lineLimit(1)
                                    Text(summary?.now?.title ?? ch.group)
                                        .font(.system(size: 15, weight: .medium))
                                        .foregroundColor(GlzTheme.textSecondary)
                                        .lineLimit(1)
                                }
                                Spacer()
                            }
                            .padding(.horizontal, 16)
                            .padding(.vertical, 14)
                        }
                        .buttonStyle(GlzFocusRowStyle(accent: GlzTheme.accent, isActive: active, translucent: true))
                    }
                }
                .padding(.vertical, 6)
            }
            .safeScrollClipDisabled()
        }
        .padding(32)
        .frame(width: 620)
        .frame(maxHeight: .infinity)
        .background(.regularMaterial)
        .overlay(
            Rectangle()
                .fill(Color.white.opacity(0.16))
                .frame(width: 1),
            alignment: .trailing
        )
        .ignoresSafeArea(edges: .vertical)
    }

    private func channelSurfMiniBanner(_ ch: Channel) -> some View {
        let nowProg = app.summary(for: ch)?.now
        return HStack(spacing: 18) {
            Text("CH \(ch.number)")
                .font(.system(size: 26, weight: .heavy, design: .monospaced))
                .foregroundColor(GlzTheme.accent)
            RemoteImageView(urlString: ch.logoUrl, contentMode: .fit)
                .frame(width: 64, height: 42)
                .cornerRadius(8)
            VStack(alignment: .leading, spacing: 3) {
                Text(ch.title)
                    .font(.system(size: 24, weight: .bold, design: .rounded))
                    .foregroundColor(.white)
                Text(nowProg?.title ?? "Live Broadcast")
                    .font(.system(size: 18, weight: .medium))
                    .foregroundColor(GlzTheme.textSecondary)
                    .lineLimit(1)
            }
        }
        .padding(.horizontal, 30)
        .padding(.vertical, 18)
        .background(.regularMaterial, in: Capsule())
        .overlay(Capsule().stroke(Color.white.opacity(0.24), lineWidth: 1.2))
        .shadow(color: .black.opacity(0.65), radius: 24, y: 10)
    }

    private func liveOsdInfo(_ ch: Channel) -> some View {
        let summary = app.summary(for: ch)
        let nowProg = summary?.now
        let nextProg = summary?.next
        let badges = resolveEpgBadges(programme: nowProg, channel: ch)

        return HStack(alignment: .bottom, spacing: 24) {
            if !ch.logoUrl.isEmpty {
                RemoteImageView(urlString: ch.logoUrl, contentMode: .fit)
                    .frame(width: 112, height: 70)
                    .padding(10)
                    .background(.ultraThinMaterial, in: RoundedRectangle(cornerRadius: 14, style: .continuous))
                    .overlay(RoundedRectangle(cornerRadius: 14, style: .continuous).stroke(Color.white.opacity(0.2), lineWidth: 1))
            }

            VStack(alignment: .leading, spacing: 8) {
                HStack(spacing: 10) {
                    HStack(spacing: 6) {
                        Circle().fill(GlzTheme.liveRed).frame(width: 9, height: 9)
                        Text("LIVE")
                            .font(.system(size: 15, weight: .heavy, design: .rounded))
                            .foregroundColor(.white)
                    }
                    .padding(.horizontal, 10)
                    .padding(.vertical, 3)
                    .background(GlzTheme.liveRed.opacity(0.85), in: Capsule())

                    Text("CH \(ch.number)")
                        .font(.system(size: 19, weight: .bold, design: .rounded))
                        .foregroundColor(GlzTheme.accent)
                    Text("·  \(ch.title)")
                        .font(.system(size: 19, weight: .semibold))
                        .foregroundColor(.white.opacity(0.85))
                    if badges.isNew { EpgPillView(text: "NEW", tint: GlzTheme.gold) }
                    if !badges.quality.isEmpty { EpgPillView(text: badges.quality, tint: GlzTheme.accent) }
                }

                Text(nowProg?.title ?? ch.title)
                    .font(.system(size: 38, weight: .bold, design: .rounded))
                    .foregroundColor(.white)
                    .lineLimit(1)

                if let nowProg {
                    HStack(spacing: 14) {
                        ProgressView(value: nowProg.progress())
                            .tint(GlzTheme.color(for: badges.bucket))
                            .frame(maxWidth: 460)
                        if let nextProg {
                            Text("Up Next: \(nextProg.title)")
                                .font(.system(size: 17, weight: .medium))
                                .foregroundColor(GlzTheme.textSecondary)
                                .lineLimit(1)
                        }
                    }
                }
            }
            Spacer()
        }
    }

    private func movieOsdInfo(_ movie: MovieItem) -> some View {
        VStack(alignment: .leading, spacing: 10) {
            Text("ON DEMAND")
                .font(.system(size: 15, weight: .heavy, design: .rounded))
                .tracking(1.4)
                .foregroundColor(GlzTheme.accent)
            Text(movie.title)
                .font(.system(size: 38, weight: .bold, design: .rounded))
                .foregroundColor(.white)
                .lineLimit(1)
            if app.player.durationSeconds > 0 {
                HStack(spacing: 14) {
                    Text(formatResumeTime(seconds: Int(app.player.currentTimeSeconds)))
                        .font(.system(size: 18, weight: .semibold, design: .monospaced))
                    ProgressView(value: app.player.currentTimeSeconds, total: max(1, app.player.durationSeconds))
                        .tint(.white)
                    Text(formatResumeTime(seconds: Int(app.player.durationSeconds)))
                        .font(.system(size: 18, weight: .semibold, design: .monospaced))
                }
                .foregroundColor(GlzTheme.textSecondary)
            }
        }
    }

    private func revealOsd() {
        showOsd = true
        hideTask?.cancel()
        let delayNs = UInt64(max(3, app.osdTimeoutSeconds)) * 1_000_000_000
        hideTask = Task {
            try? await Task.sleep(nanoseconds: delayNs)
            if !Task.isCancelled {
                await MainActor.run {
                    if !showQuickChannels && !showTracksSheet {
                        showOsd = false
                    }
                }
            }
        }
    }
}

// MARK: - Audio & Subtitles Track Picker Sheet

struct AudioSubtitlesSheet: View {
    @EnvironmentObject var app: AppState
    @Environment(\.dismiss) var dismiss

    var body: some View {
        ZStack {
            GlzTheme.bg.ignoresSafeArea()
            VStack(alignment: .leading, spacing: 28) {
                HStack {
                    VStack(alignment: .leading, spacing: 4) {
                        Text("PLAYBACK TRACKS")
                            .font(.system(size: 16, weight: .heavy, design: .rounded))
                            .tracking(1.6)
                            .foregroundColor(GlzTheme.accent)
                        Text("Audio & Subtitles")
                            .font(.system(size: 42, weight: .bold, design: .rounded))
                            .foregroundColor(.white)
                    }
                    Spacer()
                    Button("Done") { dismiss() }
                        .buttonStyle(GlzGlassButtonStyle(prominent: true, compact: true))
                }

                HStack(alignment: .top, spacing: 36) {
                    // Audio Tracks Column
                    VStack(alignment: .leading, spacing: 16) {
                        Text("Audio Language")
                            .font(.system(size: 24, weight: .bold, design: .rounded))
                            .foregroundColor(.white)
                        if app.player.availableAudioTracks.isEmpty {
                            Text("Default stream audio active (no alternate audio tracks advertised).")
                                .font(.system(size: 18))
                                .foregroundColor(GlzTheme.textSecondary)
                        } else {
                            ScrollView(.vertical, showsIndicators: false) {
                                LazyVStack(spacing: 12) {
                                    ForEach(app.player.availableAudioTracks) { track in
                                        Button {
                                            app.player.selectAudioTrack(id: track.id)
                                            app.showToast("Audio: \(track.title)")
                                        } label: {
                                            HStack {
                                                Text(track.title)
                                                    .font(.system(size: 21, weight: .semibold, design: .rounded))
                                                    .foregroundColor(.white)
                                                Spacer()
                                                if track.isSelected {
                                                    Image(systemName: "checkmark.circle.fill")
                                                        .foregroundColor(GlzTheme.accent)
                                                }
                                            }
                                            .padding(.horizontal, 22)
                                            .padding(.vertical, 16)
                                        }
                                        .buttonStyle(GlzFocusRowStyle(accent: GlzTheme.accent, isActive: track.isSelected, translucent: false))
                                    }
                                }
                            }
                            .safeScrollClipDisabled()
                        }
                    }
                    .frame(maxWidth: .infinity, alignment: .leading)

                    // Subtitles / CC Column
                    VStack(alignment: .leading, spacing: 16) {
                        HStack {
                            Text("Subtitles & Closed Captions")
                                .font(.system(size: 24, weight: .bold, design: .rounded))
                                .foregroundColor(.white)
                            Spacer()
                            Button(app.captionsEnabled ? "CC Default: ON" : "CC Default: OFF") {
                                app.toggleCaptions()
                            }
                            .buttonStyle(GlzGlassButtonStyle(compact: true))
                        }

                        if app.player.availableSubtitleTracks.isEmpty {
                            Text("No subtitle/CC tracks advertised in this stream.")
                                .font(.system(size: 18))
                                .foregroundColor(GlzTheme.textSecondary)
                        } else {
                            ScrollView(.vertical, showsIndicators: false) {
                                LazyVStack(spacing: 12) {
                                    ForEach(app.player.availableSubtitleTracks) { track in
                                        Button {
                                            app.player.selectSubtitleTrack(id: track.id)
                                            app.showToast("Subtitles: \(track.title)")
                                        } label: {
                                            HStack {
                                                Text(track.title)
                                                    .font(.system(size: 21, weight: .semibold, design: .rounded))
                                                    .foregroundColor(.white)
                                                Spacer()
                                                if track.isSelected {
                                                    Image(systemName: "checkmark.circle.fill")
                                                        .foregroundColor(GlzTheme.accent)
                                                }
                                            }
                                            .padding(.horizontal, 22)
                                            .padding(.vertical, 16)
                                        }
                                        .buttonStyle(GlzFocusRowStyle(accent: GlzTheme.accent, isActive: track.isSelected, translucent: false))
                                    }
                                }
                            }
                            .safeScrollClipDisabled()
                        }
                    }
                    .frame(maxWidth: .infinity, alignment: .leading)
                }
                Spacer()
            }
            .padding(.horizontal, GlzTheme.horizontalMargin)
            .padding(.vertical, 48)
        }
    }
}
