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
            VStack(alignment: .leading, spacing: 48) {
                // Edge-to-Edge Apple TV+ Style Cinema Hero
                cinemaHero

                VStack(alignment: .leading, spacing: 48) {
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

    private var cinemaHero: some View {
        let primaryCh = app.activeLiveChannel ?? favoriteChannels.first ?? app.channels.first
        let primaryProg = primaryCh.flatMap { app.summary(for: $0)?.now }
        let headline = app.branding?.propertyName?.isEmpty == false ? app.branding!.propertyName! : "GLZ TV"
        let sub = app.branding?.welcomeMessage?.isEmpty == false ? app.branding!.welcomeMessage! : "Live TV, Movies, Sports & Radio."
        let heroArtwork = (app.branding?.heroImageUrl?.isEmpty == false)
            ? app.branding?.heroImageUrl
            : app.movies.first(where: { !($0.backdropUrl ?? "").isEmpty })?.backdropUrl

        return ZStack(alignment: .bottomLeading) {
            // Full-bleed widescreen backdrop melting into GlzTheme.bg
            ZStack {
                if let heroArtwork, !heroArtwork.isEmpty {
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
            .frame(height: 540)
            .clipped()
            .overlay(
                LinearGradient(
                    colors: [
                        GlzTheme.bg.opacity(0.68),
                        GlzTheme.bg.opacity(0.18),
                        GlzTheme.bg.opacity(0.75),
                        GlzTheme.bg
                    ],
                    startPoint: .top,
                    endPoint: .bottom
                )
            )
            .overlay(
                LinearGradient(
                    colors: [GlzTheme.bg.opacity(0.92), GlzTheme.bg.opacity(0.42), .clear],
                    startPoint: .leading,
                    endPoint: .trailing
                )
            )

            VStack(alignment: .leading, spacing: 18) {
                HStack(spacing: 12) {
                    Image("GlzLogo")
                        .resizable()
                        .scaledToFit()
                        .frame(height: 36)
                    if let primaryCh {
                        HStack(spacing: 7) {
                            Circle().fill(GlzTheme.liveRed).frame(width: 8, height: 8)
                            Text("ON NOW · CH \(primaryCh.number) \(primaryCh.title)")
                                .font(.system(size: 16, weight: .bold, design: .rounded))
                                .foregroundColor(.white.opacity(0.9))
                        }
                        .padding(.horizontal, 14)
                        .padding(.vertical, 6)
                        .background(.ultraThinMaterial, in: Capsule())
                        .overlay(Capsule().stroke(Color.white.opacity(0.18), lineWidth: 1))
                    }
                }

                Text(headline)
                    .font(.system(size: 60, weight: .bold, design: .rounded))
                    .foregroundColor(.white)
                    .lineLimit(1)

                Text(primaryProg?.title ?? sub)
                    .font(.system(size: 24, weight: .regular, design: .rounded))
                    .foregroundColor(GlzTheme.textSecondary)
                    .lineLimit(2)
                    .frame(maxWidth: 820, alignment: .leading)

                HStack(spacing: 20) {
                    if let ch = primaryCh {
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
        .frame(height: 540)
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
                                // Clean 16:9 Apple TV Broadcast Tile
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
                                            if badges.isLive {
                                                EpgPillView(text: "LIVE", tint: GlzTheme.liveRed)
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
