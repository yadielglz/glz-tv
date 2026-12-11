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
            VStack(alignment: .leading, spacing: 40) {
                // Hero Welcome & Live Quick Launch
                heroBanner

                if !continueWatchingMovies.isEmpty {
                    movieRail(title: "Continue Watching", items: continueWatchingMovies)
                }

                if !favoriteChannels.isEmpty {
                    channelRail(title: "★ Favorite Channels", items: favoriteChannels)
                }

                if !app.channels.isEmpty {
                    channelRail(title: "Live TV Lineup", items: Array(app.channels.prefix(18)))
                }

                if !app.movies.isEmpty {
                    movieRail(title: "Featured Movies", items: Array(app.movies.prefix(14)))
                }
            }
            .padding(.horizontal, 54)
            .padding(.vertical, 32)
        }
    }

    private var heroBanner: some View {
        let primaryCh = app.activeLiveChannel ?? favoriteChannels.first ?? app.channels.first
        let headline = app.branding?.propertyName?.isEmpty == false ? app.branding!.propertyName! : "GLZ TV"
        let sub = app.branding?.welcomeMessage?.isEmpty == false ? app.branding!.welcomeMessage! : "Live TV, Movies, Sports & Radio."

        return ZStack(alignment: .bottomLeading) {
            RemoteImageView(urlString: app.branding?.heroImageUrl)
                .frame(height: 300)
                .clipped()
                .overlay(
                    LinearGradient(
                        colors: [GlzTheme.bg.opacity(0.95), GlzTheme.bg.opacity(0.68), GlzTheme.bg.opacity(0.25)],
                        startPoint: .leading,
                        endPoint: .trailing
                    )
                )

            VStack(alignment: .leading, spacing: 14) {
                Text(headline)
                    .font(.system(size: 46, weight: .black))
                    .foregroundColor(.white)
                Text(sub)
                    .font(.system(size: 22))
                    .foregroundColor(GlzTheme.textSecondary)

                HStack(spacing: 18) {
                    if let ch = primaryCh {
                        Button("▶ Watch \(ch.title)") {
                            app.watchChannel(ch)
                        }
                        .buttonStyle(.borderedProminent)
                    }
                    Button("Open Guide") {
                        app.activeTab = .guide
                    }
                    .buttonStyle(.bordered)
                }
            }
            .padding(36)
        }
        .frame(maxWidth: .infinity)
        .frame(height: 300)
        .background(GlzTheme.surface)
        .cornerRadius(22)
        .overlay(RoundedRectangle(cornerRadius: 22).stroke(Color.white.opacity(0.12), lineWidth: 1))
    }

    private func channelRail(title: String, items: [Channel]) -> some View {
        VStack(alignment: .leading, spacing: 16) {
            Text(title)
                .font(.system(size: 28, weight: .bold))
                .foregroundColor(.white)

            ScrollView(.horizontal, showsIndicators: false) {
                HStack(spacing: 24) {
                    ForEach(items) { ch in
                        let summary = app.summary(for: ch)
                        let badges = resolveEpgBadges(programme: summary?.now, channel: ch)
                        Button {
                            app.watchChannel(ch)
                        } label: {
                            VStack(alignment: .leading, spacing: 10) {
                                HStack(spacing: 12) {
                                    RemoteImageView(urlString: ch.logoUrl, contentMode: .fit)
                                        .frame(width: 58, height: 40)
                                        .cornerRadius(8)
                                    VStack(alignment: .leading, spacing: 2) {
                                        Text("CH \(ch.number)")
                                            .font(.system(size: 16, weight: .heavy))
                                            .foregroundColor(GlzTheme.color(for: badges.bucket))
                                        Text(ch.title)
                                            .font(.system(size: 20, weight: .bold))
                                            .foregroundColor(.white)
                                            .lineLimit(1)
                                    }
                                    Spacer()
                                }
                                Text(summary?.now?.title ?? ch.group)
                                    .font(.system(size: 17))
                                    .foregroundColor(GlzTheme.textSecondary)
                                    .lineLimit(1)
                            }
                            .padding(18)
                            .frame(width: 340, alignment: .leading)
                            .background(GlzTheme.surface)
                            .overlay(
                                HStack(spacing: 0) {
                                    Rectangle()
                                        .fill(GlzTheme.color(for: badges.bucket))
                                        .frame(width: 5)
                                    Spacer()
                                }
                            )
                            .cornerRadius(14)
                        }
                        .buttonStyle(.card)
                    }
                }
                .padding(.vertical, 8)
            }
        }
    }

    private func movieRail(title: String, items: [MovieItem]) -> some View {
        VStack(alignment: .leading, spacing: 16) {
            Text(title)
                .font(.system(size: 28, weight: .bold))
                .foregroundColor(.white)

            ScrollView(.horizontal, showsIndicators: false) {
                HStack(spacing: 26) {
                    ForEach(items) { mv in
                        let prog = app.syncState.vodProgress[mv.id]
                        let resumeSec = (prog?.completed != true && (prog?.positionSec ?? 0) >= 10) ? (prog?.positionSec ?? 0) : 0
                        Button {
                            app.watchMovie(mv)
                        } label: {
                            VStack(alignment: .leading, spacing: 8) {
                                ZStack(alignment: .bottomLeading) {
                                    RemoteImageView(urlString: mv.posterUrl)
                                        .frame(width: 220, height: 320)
                                        .clipped()
                                    if resumeSec > 0 {
                                        Text("▶ \(formatResumeTime(seconds: resumeSec))")
                                            .font(.system(size: 15, weight: .heavy))
                                            .foregroundColor(.white)
                                            .padding(.horizontal, 10)
                                            .padding(.vertical, 4)
                                            .background(GlzTheme.accent.opacity(0.92))
                                            .cornerRadius(6)
                                            .padding(10)
                                    }
                                }
                                .cornerRadius(12)

                                Text(mv.title)
                                    .font(.system(size: 19, weight: .bold))
                                    .foregroundColor(.white)
                                    .lineLimit(1)
                                    .frame(width: 220, alignment: .leading)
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
