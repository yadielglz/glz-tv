import SwiftUI
import GlzTVCore

struct MoviesView: View {
    @EnvironmentObject var app: AppState

    @State private var selectedFilter: String = "ALL"
    @State private var spotlightMovie: MovieItem?
    @State private var activeSeries: TvSeriesGroup?

    private var catalog: MoviesCatalog {
        groupMoviesCatalog(movies: app.movies, vodProgress: app.syncState.vodProgress)
    }

    private var heroMovie: MovieItem? {
        spotlightMovie ?? catalog.featured
    }

    var body: some View {
        ScrollView(.vertical, showsIndicators: false) {
            VStack(alignment: .leading, spacing: 40) {
                if app.movies.isEmpty {
                    VStack(spacing: 14) {
                        Image(systemName: "film.stack")
                            .font(.system(size: 54))
                            .foregroundColor(GlzTheme.textTertiary)
                        Text("No Movies Available")
                            .font(.system(size: 34, weight: .bold, design: .rounded))
                            .foregroundColor(.white)
                        Text("Publish movies or series in GLZ Hub to browse On Demand titles here.")
                            .font(.system(size: 21))
                            .foregroundColor(GlzTheme.textSecondary)
                    }
                    .frame(maxWidth: .infinity)
                    .padding(.vertical, 180)
                } else {
                    if let hero = heroMovie {
                        featuredHeroSpotlight(hero)
                    }

                    VStack(alignment: .leading, spacing: 44) {
                        // Apple Glass Genre / Series Filter Strip
                        ScrollView(.horizontal, showsIndicators: false) {
                            HStack(spacing: 14) {
                                ForEach(catalog.filterTabs, id: \.self) { tab in
                                    let label = tab == "ALL" ? "All" : (tab == "SERIES" ? "TV Series (\(catalog.series.count))" : tab)
                                    Button(label) { selectedFilter = tab }
                                        .buttonStyle(GlzFilterPillStyle(isSelected: selectedFilter == tab))
                                }
                            }
                            .padding(.vertical, 8)
                        }
                        .safeScrollClipDisabled()

                        if selectedFilter == "ALL" {
                            if !catalog.continueWatching.isEmpty {
                                posterRail(title: "Continue Watching", subtitle: "\(catalog.continueWatching.count) In Progress", items: catalog.continueWatching)
                            }
                            if !catalog.series.isEmpty {
                                seriesRail(title: "TV Series", seriesList: catalog.series)
                            }
                            if !catalog.recentlyAdded.isEmpty {
                                posterRail(title: "Recently Added", subtitle: "\(catalog.recentlyAdded.count) Movies", items: catalog.recentlyAdded)
                            }
                            ForEach(catalog.genreRails) { rail in
                                posterRail(title: rail.genre, subtitle: "\(rail.items.count) \(rail.items.count == 1 ? "Title" : "Titles")", items: rail.items)
                            }
                        } else if selectedFilter == "SERIES" {
                            seriesRail(title: "TV Series", seriesList: catalog.series)
                        } else {
                            let matching = catalog.standalone.filter { mv in
                                (mv.genres ?? []).contains { $0.caseInsensitiveCompare(selectedFilter) == .orderedSame }
                            }
                            posterRail(title: selectedFilter, subtitle: "\(matching.count) Titles", items: matching)
                        }
                    }
                    .padding(.horizontal, GlzTheme.horizontalMargin)
                    .padding(.bottom, 72)
                }
            }
        }
        .ignoresSafeArea(edges: .top)
        .sheet(item: $activeSeries) { series in
            SeriesDetailSheet(series: series)
                .environmentObject(app)
        }
    }

    private func featuredHeroSpotlight(_ movie: MovieItem) -> some View {
        let prog = app.syncState.vodProgress[movie.id]
        let resumeSec = (prog?.completed != true && (prog?.positionSec ?? 0) >= 10) ? (prog?.positionSec ?? 0) : 0
        let heroArt = (movie.backdropUrl?.isEmpty == false) ? movie.backdropUrl : movie.posterUrl

        return ZStack(alignment: .bottomLeading) {
            RemoteImageView(urlString: heroArt, contentMode: .fill)
                .frame(maxWidth: .infinity)
                .frame(height: 540)
                .clipped()
                .overlay(
                    LinearGradient(
                        colors: [
                            GlzTheme.bg.opacity(0.65),
                            GlzTheme.bg.opacity(0.15),
                            GlzTheme.bg.opacity(0.76),
                            GlzTheme.bg
                        ],
                        startPoint: .top,
                        endPoint: .bottom
                    )
                )
                .overlay(
                    LinearGradient(
                        colors: [GlzTheme.bg.opacity(0.95), GlzTheme.bg.opacity(0.50), .clear],
                        startPoint: .leading,
                        endPoint: .trailing
                    )
                )

            VStack(alignment: .leading, spacing: 16) {
                Text(resumeSec > 0 ? "CONTINUE WATCHING" : "FEATURED ON DEMAND")
                    .font(.system(size: 16, weight: .heavy, design: .rounded))
                    .tracking(2.0)
                    .foregroundColor(GlzTheme.accent)

                Text(movie.title)
                    .font(.system(size: 56, weight: .bold, design: .rounded))
                    .foregroundColor(.white)
                    .lineLimit(2)
                    .frame(maxWidth: 920, alignment: .leading)

                HStack(spacing: 10) {
                    if let year = movie.releaseYear { metaPill("\(year)") }
                    if let mins = movie.runtimeMinutes { metaPill("\(mins) min") }
                    ForEach((movie.genres ?? []).prefix(3), id: \.self) { g in metaPill(g) }
                }

                if let desc = movie.description, !desc.isEmpty {
                    Text(desc)
                        .font(.system(size: 21, weight: .regular))
                        .foregroundColor(GlzTheme.textSecondary)
                        .lineLimit(3)
                        .frame(maxWidth: 820, alignment: .leading)
                }

                HStack(spacing: 18) {
                    Button {
                        app.watchMovie(movie)
                    } label: {
                        Label(
                            resumeSec > 0 ? "Resume (\(formatResumeTime(seconds: resumeSec)))" : "Play Movie",
                            systemImage: "play.fill"
                        )
                    }
                    .buttonStyle(GlzGlassButtonStyle(prominent: true))

                    if resumeSec > 0 {
                        Button {
                            app.watchMovie(movie, restart: true)
                        } label: {
                            Label("Restart", systemImage: "arrow.counterclockwise")
                        }
                        .buttonStyle(GlzGlassButtonStyle())
                    }
                }
                .padding(.top, 6)
            }
            .padding(.horizontal, GlzTheme.horizontalMargin)
            .padding(.bottom, 42)
        }
        .frame(maxWidth: .infinity)
        .frame(height: 540)
        .animation(.easeInOut(duration: 0.25), value: movie.id)
    }

    private func metaPill(_ text: String) -> some View {
        Text(text)
            .font(.system(size: 16, weight: .semibold, design: .rounded))
            .foregroundColor(.white.opacity(0.92))
            .padding(.horizontal, 14)
            .padding(.vertical, 6)
            .background(.ultraThinMaterial, in: Capsule())
            .overlay(Capsule().stroke(Color.white.opacity(0.18), lineWidth: 1))
    }

    private func posterRail(title: String, subtitle: String, items: [MovieItem]) -> some View {
        VStack(alignment: .leading, spacing: 20) {
            GlzSectionHeader(title: title, subtitle: subtitle)

            ScrollView(.horizontal, showsIndicators: false) {
                HStack(spacing: 34) {
                    ForEach(items) { mv in
                        AppleMoviePosterTile(
                            movie: mv,
                            progress: app.syncState.vodProgress[mv.id],
                            onFocus: { spotlightMovie = mv }
                        ) {
                            app.watchMovie(mv)
                        }
                    }
                }
                .padding(.vertical, 18)
            }
            .safeScrollClipDisabled()
        }
    }

    private func seriesRail(title: String, seriesList: [TvSeriesGroup]) -> some View {
        VStack(alignment: .leading, spacing: 20) {
            GlzSectionHeader(title: title, subtitle: "\(seriesList.count) \(seriesList.count == 1 ? "Show" : "Shows")")

            ScrollView(.horizontal, showsIndicators: false) {
                HStack(spacing: 34) {
                    ForEach(seriesList) { series in
                        VStack(alignment: .leading, spacing: 12) {
                            Button {
                                activeSeries = series
                            } label: {
                                ZStack(alignment: .topLeading) {
                                    RemoteImageView(urlString: series.posterUrl, contentMode: .fill)
                                        .frame(width: 244, height: 366)
                                        .clipped()
                                    Text("SERIES · \(series.seasonCount)S")
                                        .font(.system(size: 14, weight: .heavy, design: .rounded))
                                        .foregroundColor(.white)
                                        .padding(.horizontal, 11)
                                        .padding(.vertical, 5)
                                        .background(GlzTheme.accentStrong.opacity(0.92), in: Capsule())
                                        .padding(14)
                                }
                                .frame(width: 244, height: 366)
                                .background(GlzTheme.surface)
                            }
                            .buttonStyle(GlzFocusCardStyle(cornerRadius: 16, scaleAmount: 1.07))

                            VStack(alignment: .leading, spacing: 2) {
                                Text(series.title)
                                    .font(.system(size: 19, weight: .semibold, design: .rounded))
                                    .foregroundColor(.white)
                                    .lineLimit(1)
                                Text("\(series.seasonCount) \(series.seasonCount == 1 ? "Season" : "Seasons") · \(series.episodeCount) Eps")
                                    .font(.system(size: 15, weight: .medium))
                                    .foregroundColor(GlzTheme.textTertiary)
                            }
                            .frame(width: 244, alignment: .leading)
                        }
                    }
                }
                .padding(.vertical, 18)
            }
            .safeScrollClipDisabled()
        }
    }
}

struct SeriesDetailSheet: View {
    @EnvironmentObject var app: AppState
    @Environment(\.dismiss) var dismiss
    let series: TvSeriesGroup

    @State private var selectedSeason: Int = 1

    var body: some View {
        ZStack {
            GlzTheme.bg.ignoresSafeArea()
            VStack(alignment: .leading, spacing: 26) {
                HStack(alignment: .top) {
                    VStack(alignment: .leading, spacing: 8) {
                        Text("TV SERIES  ·  \(series.seasonCount) \(series.seasonCount == 1 ? "SEASON" : "SEASONS")  ·  \(series.episodeCount) EPISODES")
                            .font(.system(size: 16, weight: .heavy, design: .rounded))
                            .tracking(1.4)
                            .foregroundColor(GlzTheme.accent)
                        Text(series.title)
                            .font(.system(size: 46, weight: .bold, design: .rounded))
                            .foregroundColor(.white)
                        if !series.description.isEmpty {
                            Text(series.description)
                                .font(.system(size: 20))
                                .foregroundColor(GlzTheme.textSecondary)
                                .lineLimit(2)
                                .frame(maxWidth: 920, alignment: .leading)
                        }
                    }
                    Spacer()
                    Button("Close") { dismiss() }
                        .buttonStyle(GlzGlassButtonStyle(compact: true))
                }

                // Season Glass Pills
                HStack(spacing: 14) {
                    ForEach(series.sortedSeasons, id: \.self) { season in
                        Button("Season \(season)") { selectedSeason = season }
                            .buttonStyle(GlzFilterPillStyle(isSelected: selectedSeason == season))
                    }
                }

                ScrollView(.vertical, showsIndicators: false) {
                    LazyVStack(spacing: 14) {
                        ForEach(series.episodesBySeason[selectedSeason] ?? []) { ep in
                            let prog = app.syncState.vodProgress[ep.movie.id]
                            let resumeSec = (prog?.completed != true && (prog?.positionSec ?? 0) >= 10) ? (prog?.positionSec ?? 0) : 0

                            Button {
                                dismiss()
                                app.watchMovie(ep.movie)
                            } label: {
                                HStack(spacing: 22) {
                                    Text("S\(ep.season)E\(ep.episode)")
                                        .font(.system(size: 18, weight: .bold, design: .monospaced))
                                        .foregroundColor(GlzTheme.accent)
                                        .frame(width: 96)
                                        .padding(.vertical, 12)
                                        .background(GlzTheme.accent.opacity(0.18), in: RoundedRectangle(cornerRadius: 10, style: .continuous))

                                    VStack(alignment: .leading, spacing: 4) {
                                        Text(ep.episodeTitle)
                                            .font(.system(size: 22, weight: .bold, design: .rounded))
                                            .foregroundColor(.white)
                                        Text(resumeSec > 0 ? "Resume at \(formatResumeTime(seconds: resumeSec))" : "Play Episode")
                                            .font(.system(size: 17, weight: .medium))
                                            .foregroundColor(resumeSec > 0 ? GlzTheme.accent : GlzTheme.textSecondary)
                                    }

                                    Spacer()

                                    Label(resumeSec > 0 ? "Resume" : "Play", systemImage: "play.fill")
                                        .font(.system(size: 18, weight: .bold, design: .rounded))
                                        .foregroundColor(.white)
                                        .padding(.horizontal, 18)
                                        .padding(.vertical, 9)
                                        .background(Color.white.opacity(0.14), in: Capsule())
                                }
                                .padding(.horizontal, 24)
                                .padding(.vertical, 18)
                            }
                            .buttonStyle(GlzFocusRowStyle(accent: GlzTheme.accent, isActive: resumeSec > 0, translucent: false))
                        }
                    }
                    .padding(.vertical, 10)
                }
                .safeScrollClipDisabled()
            }
            .padding(.horizontal, GlzTheme.horizontalMargin)
            .padding(.vertical, 48)
        }
        .onAppear {
            selectedSeason = series.sortedSeasons.first ?? 1
        }
    }
}
