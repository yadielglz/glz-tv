import SwiftUI
import GlzTVCore

struct MoviesView: View {
    @EnvironmentObject var app: AppState

    @State private var selectedFilter: String = "ALL"
    @State private var activeSeries: TvSeriesGroup?

    private var catalog: MoviesCatalog {
        groupMoviesCatalog(movies: app.movies, vodProgress: app.syncState.vodProgress)
    }

    var body: some View {
        ScrollView(.vertical, showsIndicators: false) {
            VStack(alignment: .leading, spacing: 34) {
                if app.movies.isEmpty {
                    VStack(spacing: 12) {
                        Text("No Movies Available")
                            .font(.system(size: 32, weight: .bold))
                            .foregroundColor(.white)
                        Text("Publish movies or series in GLZ Hub to stream them here on Apple TV.")
                            .font(.system(size: 20))
                            .foregroundColor(GlzTheme.textSecondary)
                    }
                    .frame(maxWidth: .infinity)
                    .padding(.vertical, 120)
                } else {
                    if let hero = catalog.featured {
                        featuredHeroSpotlight(hero)
                    }

                    // Genre / Series Filter Strip
                    ScrollView(.horizontal, showsIndicators: false) {
                        HStack(spacing: 14) {
                            ForEach(catalog.filterTabs, id: \.self) { tab in
                                let label = tab == "ALL" ? "All" : (tab == "SERIES" ? "TV Series (\(catalog.series.count))" : tab)
                                Button {
                                    selectedFilter = tab
                                } label: {
                                    Text(label)
                                        .font(.system(size: 19, weight: selectedFilter == tab ? .bold : .medium))
                                        .foregroundColor(selectedFilter == tab ? .white : GlzTheme.textSecondary)
                                        .padding(.horizontal, 18)
                                        .padding(.vertical, 9)
                                        .background(selectedFilter == tab ? GlzTheme.accent.opacity(0.28) : GlzTheme.surface)
                                        .overlay(Capsule().stroke(selectedFilter == tab ? GlzTheme.accent : Color.white.opacity(0.14), lineWidth: 1.5))
                                        .clipShape(Capsule())
                                }
                                .buttonStyle(.plain)
                            }
                        }
                    }

                    if selectedFilter == "ALL" {
                        if !catalog.continueWatching.isEmpty {
                            posterRail(title: "Continue Watching", items: catalog.continueWatching)
                        }
                        if !catalog.series.isEmpty {
                            seriesRail(title: "TV Series", seriesList: catalog.series)
                        }
                        if !catalog.recentlyAdded.isEmpty {
                            posterRail(title: "Recently Added", items: catalog.recentlyAdded)
                        }
                        ForEach(catalog.genreRails) { rail in
                            posterRail(title: rail.genre, items: rail.items)
                        }
                    } else if selectedFilter == "SERIES" {
                        seriesRail(title: "TV Series", seriesList: catalog.series)
                    } else {
                        let matching = catalog.standalone.filter { mv in
                            (mv.genres ?? []).contains { $0.caseInsensitiveCompare(selectedFilter) == .orderedSame }
                        }
                        posterRail(title: selectedFilter, items: matching)
                    }
                }
            }
            .padding(.horizontal, 54)
            .padding(.vertical, 28)
        }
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
            RemoteImageView(urlString: heroArt)
                .frame(height: 410)
                .clipped()
                .overlay(
                    LinearGradient(
                        colors: [GlzTheme.bg.opacity(0.95), GlzTheme.bg.opacity(0.75), GlzTheme.bg.opacity(0.18)],
                        startPoint: .leading,
                        endPoint: .trailing
                    )
                )

            VStack(alignment: .leading, spacing: 14) {
                Text(resumeSec > 0 ? "● CONTINUE WATCHING" : "★ FEATURED ON DEMAND")
                    .font(.system(size: 16, weight: .heavy))
                    .tracking(1.6)
                    .foregroundColor(GlzTheme.accent)

                Text(movie.title)
                    .font(.system(size: 46, weight: .black))
                    .foregroundColor(.white)
                    .lineLimit(2)

                HStack(spacing: 10) {
                    if let year = movie.releaseYear {
                        metaPill("\(year)")
                    }
                    if let mins = movie.runtimeMinutes {
                        metaPill("\(mins) min")
                    }
                    ForEach((movie.genres ?? []).prefix(3), id: \.self) { g in
                        metaPill(g)
                    }
                }

                if let desc = movie.description, !desc.isEmpty {
                    Text(desc)
                        .font(.system(size: 20))
                        .foregroundColor(GlzTheme.textSecondary)
                        .lineLimit(3)
                        .frame(maxWidth: 780, alignment: .leading)
                }

                HStack(spacing: 16) {
                    Button(resumeSec > 0 ? "▶ Resume (\(formatResumeTime(seconds: resumeSec)))" : "▶ Play Movie") {
                        app.watchMovie(movie)
                    }
                    .buttonStyle(.borderedProminent)

                    if resumeSec > 0 {
                        Button("↺ Restart") {
                            app.watchMovie(movie, restart: true)
                        }
                        .buttonStyle(.bordered)
                    }
                }
            }
            .padding(38)
        }
        .frame(maxWidth: .infinity)
        .frame(height: 410)
        .background(GlzTheme.surface)
        .cornerRadius(22)
        .overlay(RoundedRectangle(cornerRadius: 22).stroke(Color.white.opacity(0.14), lineWidth: 1))
    }

    private func metaPill(_ text: String) -> some View {
        Text(text)
            .font(.system(size: 16, weight: .bold))
            .foregroundColor(.white.opacity(0.9))
            .padding(.horizontal, 12)
            .padding(.vertical, 5)
            .background(Color.white.opacity(0.14))
            .clipShape(Capsule())
    }

    private func posterRail(title: String, items: [MovieItem]) -> some View {
        VStack(alignment: .leading, spacing: 16) {
            HStack {
                Text(title)
                    .font(.system(size: 28, weight: .bold))
                    .foregroundColor(.white)
                Spacer()
                Text("\(items.count) \(items.count == 1 ? "Title" : "Titles")")
                    .font(.system(size: 18, weight: .semibold))
                    .foregroundColor(GlzTheme.textSecondary)
            }

            ScrollView(.horizontal, showsIndicators: false) {
                HStack(spacing: 26) {
                    ForEach(items) { mv in
                        let prog = app.syncState.vodProgress[mv.id]
                        let resumeSec = (prog?.completed != true && (prog?.positionSec ?? 0) >= 10) ? (prog?.positionSec ?? 0) : 0
                        let pct: Double = (resumeSec > 0 && (prog?.durationSec ?? 0) > 0)
                            ? min(0.96, max(0.05, Double(resumeSec) / Double(prog!.durationSec)))
                            : (resumeSec > 0 ? 0.25 : 0)

                        Button {
                            app.watchMovie(mv)
                        } label: {
                            VStack(alignment: .leading, spacing: 8) {
                                ZStack(alignment: .bottomLeading) {
                                    RemoteImageView(urlString: mv.posterUrl)
                                        .frame(width: 220, height: 324)
                                        .clipped()
                                    if resumeSec > 0 {
                                        VStack(alignment: .leading, spacing: 6) {
                                            Text("▶ \(formatResumeTime(seconds: resumeSec))")
                                                .font(.system(size: 15, weight: .heavy))
                                                .foregroundColor(.white)
                                                .padding(.horizontal, 10)
                                                .padding(.vertical, 4)
                                                .background(GlzTheme.accent.opacity(0.92))
                                                .cornerRadius(6)
                                            ProgressView(value: pct)
                                                .tint(GlzTheme.accent)
                                        }
                                        .padding(10)
                                    }
                                }
                                .cornerRadius(14)

                                Text(mv.title)
                                    .font(.system(size: 19, weight: .bold))
                                    .foregroundColor(.white)
                                    .lineLimit(1)
                                    .frame(width: 220, alignment: .leading)

                                Text([mv.releaseYear.map(String.init), mv.runtimeMinutes.map { "\($0)m" }].compactMap { $0 }.joined(separator: " · "))
                                    .font(.system(size: 15))
                                    .foregroundColor(GlzTheme.textSecondary)
                            }
                        }
                        .buttonStyle(.card)
                    }
                }
                .padding(.vertical, 10)
            }
        }
    }

    private func seriesRail(title: String, seriesList: [TvSeriesGroup]) -> some View {
        VStack(alignment: .leading, spacing: 16) {
            Text(title)
                .font(.system(size: 28, weight: .bold))
                .foregroundColor(.white)

            ScrollView(.horizontal, showsIndicators: false) {
                HStack(spacing: 26) {
                    ForEach(seriesList) { series in
                        Button {
                            activeSeries = series
                        } label: {
                            VStack(alignment: .leading, spacing: 8) {
                                ZStack(alignment: .topLeading) {
                                    RemoteImageView(urlString: series.posterUrl)
                                        .frame(width: 220, height: 324)
                                        .clipped()
                                    Text("SERIES · \(series.seasonCount)S")
                                        .font(.system(size: 14, weight: .heavy))
                                        .foregroundColor(.white)
                                        .padding(.horizontal, 10)
                                        .padding(.vertical, 5)
                                        .background(GlzTheme.accent.opacity(0.92))
                                        .cornerRadius(7)
                                        .padding(10)
                                }
                                .cornerRadius(14)

                                Text(series.title)
                                    .font(.system(size: 19, weight: .bold))
                                    .foregroundColor(.white)
                                    .lineLimit(1)
                                    .frame(width: 220, alignment: .leading)

                                Text("\(series.seasonCount) \(series.seasonCount == 1 ? "Season" : "Seasons") · \(series.episodeCount) Eps")
                                    .font(.system(size: 15))
                                    .foregroundColor(GlzTheme.textSecondary)
                            }
                        }
                        .buttonStyle(.card)
                    }
                }
                .padding(.vertical, 10)
            }
        }
    }
}

struct SeriesDetailSheet: View {
    @EnvironmentObject var app: AppState
    @Environment(\.dismiss) var dismiss
    let series: TvSeriesGroup

    @State private var selectedSeason: Int = 1

    var body: some View {
        VStack(alignment: .leading, spacing: 24) {
            HStack {
                VStack(alignment: .leading, spacing: 6) {
                    Text("TV SERIES · \(series.seasonCount) \(series.seasonCount == 1 ? "SEASON" : "SEASONS") · \(series.episodeCount) EPISODES")
                        .font(.system(size: 16, weight: .heavy))
                        .foregroundColor(GlzTheme.accent)
                    Text(series.title)
                        .font(.system(size: 40, weight: .black))
                        .foregroundColor(.white)
                    if !series.description.isEmpty {
                        Text(series.description)
                            .font(.system(size: 19))
                            .foregroundColor(GlzTheme.textSecondary)
                            .lineLimit(2)
                    }
                }
                Spacer()
                Button("Close") { dismiss() }
                    .buttonStyle(.bordered)
            }

            // Season Tabs
            HStack(spacing: 12) {
                ForEach(series.sortedSeasons, id: \.self) { season in
                    Button("Season \(season)") {
                        selectedSeason = season
                    }
                    .buttonStyle(.bordered)
                    .tint(selectedSeason == season ? GlzTheme.accent : .gray)
                }
            }

            ScrollView(.vertical) {
                LazyVStack(spacing: 14) {
                    ForEach(series.episodesBySeason[selectedSeason] ?? []) { ep in
                        let prog = app.syncState.vodProgress[ep.movie.id]
                        let resumeSec = (prog?.completed != true && (prog?.positionSec ?? 0) >= 10) ? (prog?.positionSec ?? 0) : 0
                        Button {
                            dismiss()
                            app.watchMovie(ep.movie)
                        } label: {
                            HStack(spacing: 18) {
                                Text("S\(ep.season)E\(ep.episode)")
                                    .font(.system(size: 18, weight: .heavy, design: .monospaced))
                                    .foregroundColor(GlzTheme.accent)
                                    .frame(width: 96)
                                    .padding(.vertical, 10)
                                    .background(GlzTheme.accent.opacity(0.16))
                                    .cornerRadius(10)

                                VStack(alignment: .leading, spacing: 4) {
                                    Text(ep.episodeTitle)
                                        .font(.system(size: 22, weight: .bold))
                                        .foregroundColor(.white)
                                    Text(resumeSec > 0 ? "Resume at \(formatResumeTime(seconds: resumeSec))" : "Play Episode")
                                        .font(.system(size: 17))
                                        .foregroundColor(resumeSec > 0 ? GlzTheme.accent : GlzTheme.textSecondary)
                                }
                                Spacer()
                                Text(resumeSec > 0 ? "▶ Resume" : "▶ Play")
                                    .font(.system(size: 18, weight: .bold))
                                    .foregroundColor(.white)
                            }
                            .padding(18)
                            .background(GlzTheme.surface)
                            .cornerRadius(14)
                        }
                        .buttonStyle(.plain)
                    }
                }
            }
        }
        .padding(48)
        .background(GlzTheme.bg.ignoresSafeArea())
        .onAppear {
            selectedSeason = series.sortedSeasons.first ?? 1
        }
    }
}
