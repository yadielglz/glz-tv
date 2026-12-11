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

    func testM3UParserExtractsEpgUrlAndDecodesEntities() {
        let m3u = """
        #EXTM3U x-tvg-url="https://glzhub.glztech.com/api/v1/guides/abc-123.xml.gz"
        #EXTINF:-1 tvg-id="ae.us" tvg-chno="118" group-title="Arts &amp; Culture",A&amp;E HD
        https://stream.example/ae.m3u8
        """
        XCTAssertEqual(M3UParser.extractEpgUrl(m3u), "https://glzhub.glztech.com/api/v1/guides/abc-123.xml.gz")
        let channels = M3UParser.parse(m3u)
        XCTAssertEqual(channels.count, 1)
        XCTAssertEqual(channels[0].title, "A&E HD")
        XCTAssertEqual(channels[0].group, "Arts & Culture")
    }

    func testXmltvParserMatchesExactCaseInsensitiveAndCoreNames() {
        let now = XMLTVParser.parseXmltvDate("20261211183000 +0000")!
        let xml = """
        <?xml version="1.0" encoding="UTF-8"?>
        <tv>
          <channel id="ESPN.us"><display-name>ESPN</display-name></channel>
          <channel id="ae_feed"><display-name>A&amp;E Network</display-name></channel>
          <programme start="20261211180000 +0000" stop="20261211190000 +0000" channel="ESPN.us">
            <title>SportsCenter Live</title>
            <desc>Top highlights from around the league.</desc>
            <category>Sports</category>
            <icon src="https://img.example/sc.jpg"/>
            <live/>
            <new/>
            <quality>4K</quality>
          </programme>
          <programme start="20261211190000 +0000" stop="20261211200000 +0000" channel="ESPN.us">
            <title>NBA Countdown</title>
            <desc>Pregame coverage.</desc>
            <category>Sports</category>
          </programme>
          <programme start="20261211130000 -0500" stop="20261211140000 -0500" channel="ae_feed">
            <title>First 48</title>
            <desc>Crime documentary.</desc>
            <category>Documentary</category>
          </programme>
        </tv>
        """
        let channels = [
            Channel(id: "espn.us", tvgId: "espn.us", number: "206", title: "ESPN HD", group: "Sports", streamUrl: "https://s.example/espn.m3u8"),
            Channel(id: "118:A&E HD", tvgId: "", number: "118", title: "A&E HD", group: "Entertainment", streamUrl: "https://s.example/ae.m3u8")
        ]
        let parsed = XMLTVParser.parse(data: Data(xml.utf8), channels: channels, nowSeconds: now)
        XCTAssertEqual(parsed.totalProgrammes, 3)
        XCTAssertEqual(parsed.matchedChannels, 2)

        let lookup = buildNormalizedSummaryLookup(from: parsed.summaries)
        let espn = resolveGuideSummary(for: channels[0], summaries: parsed.summaries, normalizedLookup: lookup)
        XCTAssertEqual(espn?.now?.title, "SportsCenter Live")
        XCTAssertEqual(espn?.now?.isLive, true)
        XCTAssertEqual(espn?.now?.isNew, true)
        XCTAssertEqual(espn?.now?.quality, "4K")
        XCTAssertEqual(espn?.now?.icon, "https://img.example/sc.jpg")
        XCTAssertEqual(espn?.next?.title, "NBA Countdown")

        let ae = resolveGuideSummary(for: channels[1], summaries: parsed.summaries, normalizedLookup: lookup)
        XCTAssertEqual(ae?.now?.title, "First 48")
    }

    func testResolveGuideSummaryHandlesEmptyTvgIdAndCaseMismatch() {
        let now: Double = 1_700_000_000
        let prog = Programme(title: "Evening News", description: "Top stories", start: now - 300, end: now + 1500)
        // Server roku-guide keys by title when tvg-id is absent, or different case for tvg-id
        let summaries: [String: GuideSummary] = [
            "WAPA TV": GuideSummary(now: prog, next: nil),
            "CNN.US": GuideSummary(now: prog, next: nil)
        ]
        let lookup = buildNormalizedSummaryLookup(from: summaries)
        let wapa = Channel(id: "4:WAPA TV", tvgId: "", number: "4", title: "WAPA TV", group: "Local", streamUrl: "https://s.example/wapa.m3u8")
        let cnn = Channel(id: "cnn.us", tvgId: "cnn.us", number: "202", title: "CNN HD", group: "News", streamUrl: "https://s.example/cnn.m3u8")
        XCTAssertEqual(resolveGuideSummary(for: wapa, summaries: summaries, normalizedLookup: lookup)?.now?.title, "Evening News")
        XCTAssertEqual(resolveGuideSummary(for: cnn, summaries: summaries, normalizedLookup: lookup)?.now?.title, "Evening News")
    }

    func testHorizontalTimelineProjectionClipsAndAlignsBlocks() {
        let start = floorToHalfHour(1_700_000_500) // snaps to :00 or :30
        XCTAssertEqual(Int(start) % 1800, 0)
        let slots = buildTimelineSlots(windowStart: start, windowMinutes: 180)
        XCTAssertEqual(slots.count, 6)

        let ch = Channel(id: "espn.us", tvgId: "espn.us", number: "206", title: "ESPN", group: "Sports", streamUrl: "https://s.example/espn.m3u8")
        let progs = [
            Programme(title: "SportsCenter", description: "", start: start - 1800, end: start + 3600), // 1h visible (1/3)
            Programme(title: "NBA Live", description: "", start: start + 3600, end: start + 14400)     // 2h visible (2/3)
        ]
        let blocks = projectChannelToTimeline(channel: ch, programmes: progs, summary: nil, windowStart: start, windowMinutes: 180, nowSeconds: start + 600)
        XCTAssertEqual(blocks.count, 2)
        XCTAssertEqual(blocks[0].title, "SportsCenter")
        XCTAssertEqual(blocks[0].widthFraction, 1.0 / 3.0, accuracy: 0.001)
        XCTAssertTrue(blocks[0].isAiring)
        XCTAssertEqual(blocks[1].title, "NBA Live")
        XCTAssertEqual(blocks[1].widthFraction, 2.0 / 3.0, accuracy: 0.001)
        XCTAssertFalse(blocks[1].isAiring)

        // Fallback when channel has no programmes
        let fallback = projectChannelToTimeline(channel: ch, programmes: [], summary: nil, windowStart: start, windowMinutes: 180, nowSeconds: start + 600)
        XCTAssertEqual(fallback.count, 1)
        XCTAssertTrue(fallback[0].isFallback)
        XCTAssertEqual(fallback[0].widthFraction, 1.0, accuracy: 0.001)
    }

    func testRemoteSyncSleepAspectAndExpandedSportsFilters() {
        XCTAssertFalse(shouldTriggerRemoteConfigSync(lastConfigVersion: 5, heartbeat: HeartbeatResponse(ok: true, configVersion: 5, pendingCommandsCount: 0)))
        XCTAssertTrue(shouldTriggerRemoteConfigSync(lastConfigVersion: 5, heartbeat: HeartbeatResponse(ok: true, configVersion: 6, pendingCommandsCount: 0)))
        XCTAssertTrue(shouldTriggerRemoteConfigSync(lastConfigVersion: 5, heartbeat: HeartbeatResponse(ok: true, configVersion: 5, pendingCommandsCount: 1)))

        XCTAssertEqual(VideoAspectMode.fit.next, .fill)
        XCTAssertEqual(VideoAspectMode.fill.next, .stretch)
        XCTAssertEqual(VideoAspectMode.stretch.next, .fit)
        XCTAssertEqual(SleepTimerOption.off.next, .m15)
        XCTAssertEqual(SleepTimerOption.m120.next, .off)
        XCTAssertEqual(formatSleepCountdown(remainingSeconds: 905), "15:05")
        XCTAssertEqual(formatSleepCountdown(remainingSeconds: 4500), "1h 15m")
        XCTAssertEqual(resolveStartTab(startDestination: "guide"), .guide)
        XCTAssertEqual(resolveStartTab(startDestination: "movies"), .movies)

        let ncaaf = SportsGame(id: "1", league: "NCAAF", away: SportsTeam(name: "A", abbr: "A", score: "7"), home: SportsTeam(name: "B", abbr: "B", score: "14"), statusText: "Q2", isLive: true, isFinal: false, broadcast: "ESPN")
        let mls = SportsGame(id: "2", league: "MLS", away: SportsTeam(name: "C", abbr: "C", score: "1"), home: SportsTeam(name: "D", abbr: "D", score: "1"), statusText: "65'", isLive: true, isFinal: false, broadcast: "FS1")
        XCTAssertTrue(matchesSportsFilter(game: ncaaf, filter: "NCAA"))
        XCTAssertFalse(matchesSportsFilter(game: ncaaf, filter: "SOCCER"))
        XCTAssertTrue(matchesSportsFilter(game: mls, filter: "SOCCER"))
        XCTAssertTrue(matchesSportsFilter(game: mls, filter: "LIVE"))
    }
}
