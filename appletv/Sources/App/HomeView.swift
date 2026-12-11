import SwiftUI
import GlzTVCore

struct HomeView: View {
    @EnvironmentObject var app: AppState

    private var favoriteChannels: [Channel] {
        app.channels.filter { app.isFavorite($0) }
    }

    private var continueWatchingMovies: [MovieItem] {
        groupMoviesCatalog(movies: app.movies, vodProgress: app.syncState.vodProgress).continueWatching
    }

    var body: some View {
        ScrollView(.vertical, showsIndicators: false) {
            VStack(alignment: .leading, spacing: 44) {
                // Edge-to-Edge Apple TV+ Cinema Hero (with live video preview when active!)
                cinemaHero

                VStack(alignment: .leading, spacing: 44) {
                    if let title = app.branding?.noticeTitle, !title.isEmpty,
                       let bodyText = app.branding?.noticeBody, !bodyText.isEmpty {
                        noticeBanner(title: title, body: bodyText)
                    }

                    if !app.liveEventChannels.isEmpty {
                        channelRail(
                            title: "Live Events",
                            subtitle: "\(app.liveEventChannels.count) Active Broadcasts",
                            items: app.liveEventChannels
                        )
                    }

                    if !continueWatchingMovies.isEmpty {
                        movieRail(title: "Continue Watching", subtitle: "\(continueWatchingMovies.count) In Progress", items: continueWatchingMovies)
                    }

                    if !favoriteChannels.isEmpty {
                        channelRail(title: "Favorites", subtitle: "Pinned Live Channels", items: favoriteChannels)
                    }

                    if !app.channels.isEmpty {
                        channelRail(title: "Live TV", subtitle: "On Now", items: Array(app.channels.prefix(18)))
                    }

                    if !app.movies.isEmpty {
                        movieRail(title: "On Demand Movies", subtitle: "Featured", items: Array(app.movies.prefix(14)))
                    }
                }
                .padding(.horizontal, GlzTheme.horizontalMargin)
                .padding(.bottom, 72)
            }
        }
        .ignoresSafeArea(edges: .top)
    }

    private func noticeBanner(title: String, body: String) -> some View {
        HStack(spacing: 18) {
            Image(systemName: "megaphone.fill")
                .font(.system(size: 24))
                .foregroundColor(GlzTheme.accent)
            VStack(alignment: .leading, spacing: 4) {
                Text(title)
                    .font(.system(size: 20, weight: .bold, design: .rounded))
                    .foregroundColor(.white)
                Text(body)
                    .font(.system(size: 17, weight: .regular))
                    .foregroundColor(GlzTheme.textSecondary)
                    .lineLimit(2)
            }
            Spacer()
        }
        .padding(.horizontal, 26)
        .padding(.vertical, 18)
        .background(.ultraThinMaterial, in: RoundedRectangle(cornerRadius: 20, style: .continuous))
        .overlay(
            RoundedRectangle(cornerRadius: 20, style: .continuous)
                .stroke(GlzTheme.accent.opacity(0.35), lineWidth: 1)
        )
    }

    private var cinemaHero: some View {
        let primaryCh = app.activeLiveChannel ?? favoriteChannels.first ?? app.channels.first
        let primaryProg = primaryCh.flatMap { app.summary(for: $0)?.now }
        let headline = app.branding?.propertyName?.isEmpty == false ? app.branding!.propertyName! : "GLZ TV"
        let sub = app.branding?.welcomeMessage?.isEmpty == false ? app.branding!.welcomeMessage! : "Live TV, Movies, Sports & Radio."
        let heroArtwork = (app.branding?.heroImageUrl?.isEmpty == false)
            ? app.branding?.heroImageUrl
            : app.movies.first(where: { !($0.backdropUrl ?? "").isEmpty })?.backdropUrl
        let showLiveVideoInHero = app.isHomeHeroLiveActive

        return ZStack(alignment: .bottomLeading) {
            ZStack {
                if showLiveVideoInHero {
                    PersistentVideoSurfaceView(player: app.player.player, videoGravity: .resizeAspectFill)
                } else if let heroArtwork, !heroArtwork.isEmpty {
                    RemoteImageView(urlString: heroArtwork, contentMode: .fill)
                } else {
                    RadialGradient(
                        colors: [GlzTheme.accent.opacity(0.28), GlzTheme.bgElevated, GlzTheme.bg],
                        center: .topTrailing,
                        startRadius: 60,
                        endRadius: 960
                    )
                }
            }
            .frame(maxWidth: .infinity)
            .frame(height: 560)
            .clipped()
            .overlay(
                LinearGradient(
                    colors: [
                        GlzTheme.bg.opacity(showLiveVideoInHero ? 0.56 : 0.68),
                        GlzTheme.bg.opacity(0.14),
                        GlzTheme.bg.opacity(0.74),
                        GlzTheme.bg
                    ],
                    startPoint: .top,
                    endPoint: .bottom
                )
            )
            .overlay(
                LinearGradient(
                    colors: [GlzTheme.bg.opacity(0.92), GlzTheme.bg.opacity(0.38), .clear],
                    startPoint: .leading,
                    endPoint: .trailing
                )
            )

            VStack(alignment: .leading, spacing: 18) {
                HStack(spacing: 12) {
                    if let customLogo = app.branding?.logoUrl, !customLogo.isEmpty {
                        RemoteImageView(urlString: customLogo, contentMode: .fit)
                            .frame(maxWidth: 160, maxHeight: 40)
                    } else {
                        Image("GlzLogo")
                            .resizable()
                            .scaledToFit()
                            .frame(height: 36)
                    }

                    if let primaryCh {
                        HStack(spacing: 7) {
                            Circle().fill(GlzTheme.liveRed).frame(width: 8, height: 8)
                            Text(showLiveVideoInHero
                                ? "LIVE PREVIEW · CH \(primaryCh.number) \(primaryCh.title)"
                                : "ON NOW · CH \(primaryCh.number) \(primaryCh.title)")
                                .font(.system(size: 16, weight: .bold, design: .rounded))
                                .foregroundColor(.white.opacity(0.92))
                        }
                        .padding(.horizontal, 14)
                        .padding(.vertical, 6)
                        .background(.ultraThinMaterial, in: Capsule())
                        .overlay(Capsule().stroke(Color.white.opacity(0.18), lineWidth: 1))
                    }
                }

                Text(showLiveVideoInHero ? (primaryProg?.title ?? primaryCh?.title ?? headline) : headline)
                    .font(.system(size: 56, weight: .bold, design: .rounded))
                    .foregroundColor(.white)
                    .lineLimit(1)

                Text(showLiveVideoInHero
                    ? ((primaryProg?.description.isEmpty == false ? primaryProg!.description : nil) ?? sub)
                    : (primaryProg?.title ?? sub))
                    .font(.system(size: 23, weight: .regular, design: .rounded))
                    .foregroundColor(GlzTheme.textSecondary)
                    .lineLimit(2)
                    .frame(maxWidth: 840, alignment: .leading)

                HStack(spacing: 18) {
                    if showLiveVideoInHero {
                        Button {
                            app.returnToFullscreenLive()
                        } label: {
                            Label("Expand Fullscreen", systemImage: "arrow.up.left.and.arrow.down.right")
                        }
                        .buttonStyle(GlzGlassButtonStyle(prominent: true))

                        Button {
                            app.player.toggleMute()
                        } label: {
                            Label(app.player.isMuted ? "Unmute" : "Mute", systemImage: app.player.isMuted ? "speaker.slash.fill" : "speaker.wave.2.fill")
                        }
                        .buttonStyle(GlzGlassButtonStyle())
                    } else if let ch = primaryCh {
                        Button {
                            app.watchChannel(ch)
                        } label: {
                            Label("Watch \(ch.title)", systemImage: "play.fill")
                        }
                        .buttonStyle(GlzGlassButtonStyle(prominent: true))
                    }

                    Button {
                        app.activeTab = .guide
                    } label: {
                        Label("TV Guide", systemImage: "tv")
                    }
                    .buttonStyle(GlzGlassButtonStyle())
                }
                .padding(.top, 6)
            }
            .padding(.horizontal, GlzTheme.horizontalMargin)
            .padding(.bottom, 44)
        }
        .frame(maxWidth: .infinity)
        .frame(height: 560)
    }

    private func channelRail(title: String, subtitle: String, items: [Channel]) -> some View {
        VStack(alignment: .leading, spacing: 20) {
            GlzSectionHeader(title: title, subtitle: subtitle)

            ScrollView(.horizontal, showsIndicators: false) {
                HStack(spacing: 34) {
                    ForEach(items) { ch in
                        let summary = app.summary(for: ch)
                        let nowProg = summary?.now
                        let badges = resolveEpgBadges(programme: nowProg, channel: ch)
                        let accent = GlzTheme.color(for: badges.bucket)
                        let isLiveNow = app.activeLiveChannel?.id == ch.id

                        Button {
                            app.watchChannel(ch)
                        } label: {
                            VStack(spacing: 0) {
                                ZStack(alignment: .bottomLeading) {
                                    if let art = nowProg?.icon, !art.isEmpty {
                                        RemoteImageView(urlString: art, contentMode: .fill)
                                    } else {
                                        LinearGradient(
                                            colors: [accent.opacity(0.28), GlzTheme.surfaceElevated, GlzTheme.surface],
                                            startPoint: .topLeading,
                                            endPoint: .bottomTrailing
                                        )
                                        RemoteImageView(urlString: ch.logoUrl, contentMode: .fit)
                                            .frame(width: 150, height: 86)
                                            .frame(maxWidth: .infinity, maxHeight: .infinity)
                                            .padding(.bottom, 26)
                                    }

                                    LinearGradient(
                                        colors: [.clear, Color.black.opacity(0.84)],
                                        startPoint: .center,
                                        endPoint: .bottom
                                    )

                                    VStack(alignment: .leading, spacing: 6) {
                                        HStack(spacing: 8) {
                                            if isLiveNow {
                                                Circle().fill(GlzTheme.liveRed).frame(width: 8, height: 8)
                                            }
                                            Text("CH \(ch.number)  ·  \(ch.title)")
                                                .font(.system(size: 15, weight: .bold, design: .rounded))
                                                .foregroundColor(accent)
                                                .lineLimit(1)
                                            Spacer()
                                            if badges.isLive || ch.isLiveEvent {
                                                EpgPillView(text: ch.isLiveEvent && !ch.eventLeague.isEmpty ? ch.eventLeague : "LIVE", tint: GlzTheme.liveRed)
                                            }
                                        }
                                        Text(nowProg?.title ?? ch.group)
                                            .font(.system(size: 20, weight: .bold, design: .rounded))
                                            .foregroundColor(.white)
                                            .lineLimit(1)

                                        if let nowProg {
                                            ProgressView(value: nowProg.progress())
                                                .tint(accent)
                                        }
                                    }
                                    .padding(18)
                                }
                                .frame(width: 376, height: 212)
                            }
                            .background(GlzTheme.surface)
                        }
                        .buttonStyle(GlzFocusCardStyle(cornerRadius: 18, scaleAmount: 1.06))
                    }
                }
                .padding(.vertical, 18)
            }
            .safeScrollClipDisabled()
        }
    }

    private func movieRail(title: String, subtitle: String, items: [MovieItem]) -> some View {
        VStack(alignment: .leading, spacing: 20) {
            GlzSectionHeader(title: title, subtitle: subtitle)

            ScrollView(.horizontal, showsIndicators: false) {
                HStack(spacing: 34) {
                    ForEach(items) { mv in
                        AppleMoviePosterTile(movie: mv, progress: app.syncState.vodProgress[mv.id]) {
                            app.watchMovie(mv)
                        }
                    }
                }
                .padding(.vertical, 18)
            }
            .safeScrollClipDisabled()
        }
    }
}

/// Shared Apple TV+ 2:3 Cinema Poster Tile with smooth focus elevation and clean metadata below.
struct AppleMoviePosterTile: View {
    let movie: MovieItem
    let progress: VodProgressEntry?
    var onFocus: (() -> Void)? = nil
    let action: () -> Void

    @FocusState private var tileFocused: Bool

    var body: some View {
        let resumeSec = (progress?.completed != true && (progress?.positionSec ?? 0) >= 10) ? (progress?.positionSec ?? 0) : 0
        let pct: Double = (resumeSec > 0 && (progress?.durationSec ?? 0) > 0)
            ? min(0.96, max(0.05, Double(resumeSec) / Double(progress!.durationSec)))
            : (resumeSec > 0 ? 0.25 : 0)

        VStack(alignment: .leading, spacing: 12) {
            Button(action: action) {
                ZStack(alignment: .bottomLeading) {
                    RemoteImageView(urlString: movie.posterUrl, contentMode: .fill)
                        .frame(width: 244, height: 366)
                        .clipped()

                    if resumeSec > 0 {
                        LinearGradient(colors: [.clear, Color.black.opacity(0.86)], startPoint: .center, endPoint: .bottom)
                        VStack(alignment: .leading, spacing: 6) {
                            Text("▶ \(formatResumeTime(seconds: resumeSec))")
                                .font(.system(size: 14, weight: .heavy, design: .rounded))
                                .foregroundColor(.white)
                                .padding(.horizontal, 10)
                                .padding(.vertical, 4)
                                .background(.ultraThinMaterial, in: Capsule())
                            ProgressView(value: pct)
                                .tint(.white)
                        }
                        .padding(14)
                    }
                }
                .frame(width: 244, height: 366)
                .background(GlzTheme.surface)
            }
            .buttonStyle(GlzFocusCardStyle(cornerRadius: 16, scaleAmount: 1.07))
            .focused($tileFocused)
            .onChange(of: tileFocused) { isFocused in
                if isFocused { onFocus?() }
            }

            VStack(alignment: .leading, spacing: 2) {
                Text(movie.title)
                    .font(.system(size: 19, weight: tileFocused ? .bold : .semibold, design: .rounded))
                    .foregroundColor(tileFocused ? .white : .white.opacity(0.88))
                    .lineLimit(1)
                let meta = [movie.releaseYear.map(String.init), movie.runtimeMinutes.map { "\($0)m" }].compactMap { $0 }.joined(separator: " · ")
                if !meta.isEmpty {
                    Text(meta)
                        .font(.system(size: 15, weight: .medium))
                        .foregroundColor(GlzTheme.textTertiary)
                        .lineLimit(1)
                }
            }
            .frame(width: 244, alignment: .leading)
        }
    }
}
