import XCTest
@testable import GlzTVCore

final class GlzTVCoreTests: XCTestCase {
    func testM3UParserParsesChannelsHeadersAndSkipsRadio() {
        let m3u = """
        #EXTM3U
        #EXTINF:-1 tvg-id="espn.us" tvg-chno="206" tvg-logo="https://img.example/espn.png" group-title="Sports",ESPN HD
        #EXTVLCOPT:http-user-agent=GlzAppleTV/1.0
        https://stream.example/espn.m3u8
        #EXTINF:-1 radio="true" tvg-id="fm1",Magic FM
        https://stream.example/fm.mp3
        #EXTINF:-1 tvg-id="ev1" group-title="Live Events" x-event-title="Celtics vs Heat" x-event-league="NBA",NBA Event 1
        https://stream.example/nba.m3u8
        """
        let channels = M3UParser.parse(m3u)
        XCTAssertEqual(channels.count, 2)
        XCTAssertEqual(channels[0].tvgId, "espn.us")
        XCTAssertEqual(channels[0].number, "206")
        XCTAssertEqual(channels[0].headers["User-Agent"], "GlzAppleTV/1.0")
        XCTAssertEqual(channels[1].isLiveEvent, true)
        XCTAssertEqual(channels[1].eventLeague, "NBA")
    }

    func testResolveLivePresentationNeverKillsLiveAcrossTabs() {
        XCTAssertEqual(resolveLivePresentation(playerFullscreen: true, liveStreamActive: true, activeTab: .guide), .fullscreen)
        XCTAssertEqual(resolveLivePresentation(playerFullscreen: false, liveStreamActive: true, activeTab: .guide), .guideBackdrop)
        XCTAssertEqual(resolveLivePresentation(playerFullscreen: false, liveStreamActive: true, activeTab: .home), .pip)
        XCTAssertEqual(resolveLivePresentation(playerFullscreen: false, liveStreamActive: true, activeTab: .movies), .pip)
        XCTAssertEqual(resolveLivePresentation(playerFullscreen: false, liveStreamActive: true, activeTab: .sports), .pip)
        XCTAssertEqual(resolveLivePresentation(playerFullscreen: false, liveStreamActive: false, activeTab: .guide), .hidden)
    }

    func testEpgCategoryBucketAndBadges() {
        XCTAssertEqual(resolveEpgCategoryBucket(category: "NBA Basketball", channelGroup: "Sports"), .sports)
        XCTAssertEqual(resolveEpgCategoryBucket(category: "Feature Film", channelGroup: "HBO"), .movies)
        XCTAssertEqual(resolveEpgCategoryBucket(category: "Breaking News", channelGroup: "CNN"), .news)
        XCTAssertEqual(resolveEpgCategoryBucket(category: "Animated", channelGroup: "Kids"), .kids)
        XCTAssertEqual(resolveEpgCategoryBucket(category: "Comedy", channelGroup: "Local"), .entertainment)
        XCTAssertEqual(resolveEpgCategoryBucket(category: nil, channelGroup: nil), .general)

        let now: Double = 1_700_000_000
        let prog = Programme(
            title: "Finals 4K",
            description: "Game 7",
            start: now - 300,
            end: now + 3300,
            category: "Sports",
            icon: "https://img.example/nba.jpg",
            isNew: true,
            isLive: true,
            quality: "4K"
        )
        let ch = Channel(id: "espn.us", tvgId: "espn.us", number: "206", title: "ESPN HD", group: "Sports", streamUrl: "https://s.example/a.m3u8")
        let badges = resolveEpgBadges(programme: prog, channel: ch, nowSeconds: now)
        XCTAssertEqual(badges.bucket, .sports)
        XCTAssertTrue(badges.isLive)
        XCTAssertTrue(badges.isNew)
        XCTAssertEqual(badges.quality, "4K")
    }

    func testMoviesCatalogAndSeriesGrouping() {
        let items: [MovieItem] = [
            MovieItem(id: "m1", title: "Dune", streamUrl: "https://vod.example/dune.m3u8", backdropUrl: "https://img.example/dune.jpg", releaseYear: 2024, genres: ["Sci-Fi", "Action"]),
            MovieItem(id: "m2", title: "Heat", streamUrl: "https://vod.example/heat.mp4", releaseYear: 1995, genres: ["Action"]),
            MovieItem(id: "e1", title: "Andor S01E01 - Kassa", streamUrl: "https://vod.example/a1.m3u8", genres: ["Sci-Fi"]),
            MovieItem(id: "e2", title: "Andor S01E02 - That Would Be Me", streamUrl: "https://vod.example/a2.m3u8", genres: ["Sci-Fi"]),
            MovieItem(id: "e3", title: "Andor - Season 2 Episode 1 - Premiere", streamUrl: "https://vod.example/a3.m3u8", genres: ["Sci-Fi"])
        ]
        let progress: [String: VodProgressEntry] = [
            "m2": VodProgressEntry(positionSec: 420, durationSec: 3600, updatedAt: 9000)
        ]

        let catalog = groupMoviesCatalog(movies: items, vodProgress: progress)
        XCTAssertEqual(catalog.featured?.id, "m1")
        XCTAssertEqual(catalog.continueWatching.map(\.id), ["m2"])
        XCTAssertEqual(catalog.series.count, 1)
        XCTAssertEqual(catalog.series[0].title, "Andor")
        XCTAssertEqual(catalog.series[0].seasonCount, 2)
        XCTAssertEqual(catalog.series[0].episodeCount, 3)
        XCTAssertTrue(catalog.filterTabs.contains("SERIES"))
        XCTAssertEqual(catalog.genreRails.first(where: { $0.genre == "Action" })?.items.count, 2)
    }

    func testResumeFormattingCompletionAndCloudMerge() {
        XCTAssertEqual(formatResumeTime(seconds: 65), "1:05")
        XCTAssertEqual(formatResumeTime(seconds: 3665), "1:01:05")
        XCTAssertFalse(isVodCompleted(positionSec: 1200, durationSec: 3600))
        XCTAssertTrue(isVodCompleted(positionSec: 3450, durationSec: 3600))

        let local = SubscriberSyncState(
            favorites: ["cnn.us"],
            vodProgress: ["m1": VodProgressEntry(positionSec: 200, durationSec: 3600, updatedAt: 1000)]
        )
        let cloud = SubscriberSyncState(
            favorites: ["ESPN.US"],
            vodProgress: ["m1": VodProgressEntry(positionSec: 900, durationSec: 3600, updatedAt: 5000)]
        )
        let merged = mergeSyncStates(local: local, cloud: cloud)
        XCTAssertEqual(merged.favorites, ["espn.us", "cnn.us"])
        XCTAssertEqual(merged.vodProgress["m1"]?.positionSec, 900)
    }
}
