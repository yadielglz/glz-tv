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
        }
        .animation(.spring(response: 0.3, dampingFraction: 0.85), value: app.livePresentation)
        .animation(.easeOut(duration: 0.22), value: app.toastMessage)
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

            // LAYER 1: Native Apple tvOS Top Floating Glass TabView
            if mode != .fullscreen {
                ZStack {
                    if isGuideBackdrop {
                        // Subtle broadcast dimming vignette so live video stays legible behind frosted Guide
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

            // LAYER 2: Apple-Style Floating Corner Mini-Player (PiP) on non-Guide tabs
            if mode == .pip, let liveCh = app.activeLiveChannel {
                floatingCornerPip(channel: liveCh)
                    .padding(.trailing, 56)
                    .padding(.bottom, 44)
                    .transition(.scale(scale: 0.92).combined(with: .opacity))
                    .zIndex(40)
            }

            // LAYER 3: Fullscreen Live / VOD Player with Apple Glass OSD
            if mode == .fullscreen {
                FullscreenPlayerOverlay()
                    .transition(.opacity)
                    .zIndex(60)
            }
        }
    }

    private func floatingCornerPip(channel: Channel) -> some View {
        let nowProg = app.summary(for: channel)?.now
        return VStack(spacing: 0) {
            ZStack(alignment: .topLeading) {
                PersistentVideoSurfaceView(player: app.player.player, videoGravity: .resizeAspectFill)
                    .frame(width: 400, height: 225)
                    .clipped()

                // Subtle top scrim & LIVE badge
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
}

// MARK: - Apple tvOS Glass Fullscreen Player OSD

struct FullscreenPlayerOverlay: View {
    @EnvironmentObject var app: AppState
    @State private var showOsd: Bool = true
    @State private var hideTask: Task<Void, Never>?

    var body: some View {
        ZStack {
            // Focus catcher when OSD is hidden so tapping/moving brings OSD back cleanly
            if !showOsd {
                Color.clear
                    .contentShape(Rectangle())
                    .focusable(true)
                    .onTapGesture { revealOsd() }
            }

            // Buffering Pill
            if app.player.isBuffering && app.player.errorMessage == nil {
                HStack(spacing: 14) {
                    ProgressView()
                    Text("Tuning Stream…")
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
            if showOsd {
                VStack(spacing: 0) {
                    // Top Glass Action Bar
                    HStack(spacing: 14) {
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
                        }

                        Spacer()

                        if let ch = app.activeLiveChannel, app.activeMovie == nil {
                            Button {
                                app.toggleFavorite(ch)
                                revealOsd()
                            } label: {
                                Label(
                                    app.isFavorite(ch) ? "Favorited" : "Favorite",
                                    systemImage: app.isFavorite(ch) ? "star.fill" : "star"
                                )
                            }
                            .buttonStyle(GlzGlassButtonStyle(compact: true))
                        }

                        Button {
                            app.toggleCaptions()
                            revealOsd()
                        } label: {
                            Label(app.captionsEnabled ? "CC On" : "CC Off", systemImage: "captions.bubble")
                        }
                        .buttonStyle(GlzGlassButtonStyle(compact: true))

                        Button {
                            app.player.toggleMute()
                            revealOsd()
                        } label: {
                            Image(systemName: app.player.isMuted ? "speaker.slash.fill" : "speaker.wave.2.fill")
                        }
                        .buttonStyle(GlzGlassIconButtonStyle(size: 52))
                    }
                    .padding(.horizontal, GlzTheme.horizontalMargin)
                    .padding(.top, 46)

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
        }
        .animation(.easeInOut(duration: 0.22), value: showOsd)
        .onAppear { revealOsd() }
        .onPlayPauseCommand {
            app.player.togglePlayPause()
            revealOsd()
        }
        .onExitCommand {
            if showOsd {
                showOsd = false
            } else {
                app.exitFullscreen()
            }
        }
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
        hideTask = Task {
            try? await Task.sleep(nanoseconds: 7_000_000_000)
            if !Task.isCancelled {
                await MainActor.run { showOsd = false }
            }
        }
    }
}
