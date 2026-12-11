package com.glztv.app

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class EpgParserTest {
    @Test
    fun parsesAndMatchesGlzXmlTvShape() {
        val xml = """
            <?xml version="1.0" encoding="UTF-8"?>
            <tv>
              <channel id="WKAQ.us">
                <display-name>Telemundo US</display-name>
              </channel>
              <programme channel="WKAQ.us"
                  start="20260729180000 -0400"
                  stop="20260729190000 -0400">
                <title>Telenoticias</title>
                <desc>Noticias de Puerto Rico.</desc>
              </programme>
            </tv>
        """.trimIndent()

        val guide = EpgParser.parse(xml)
        val channel = Channel(
            "WKAQ.us", "Telemundo PR", "TV", "1", "https://example.com/logo.png",
            "https://example.com/live.m3u8", emptyMap()
        )

        assertEquals(1, guide.programmeCount)
        assertEquals("Telenoticias", guide.forChannel(channel).single().title)
        assertTrue(guide.forChannel(channel).single().endMillis >
            guide.forChannel(channel).single().startMillis)
    }

    @Test
    fun parsesChannelLogosAndResolvesFallback() {
        val xml = """
            <?xml version="1.0" encoding="UTF-8"?>
            <tv>
              <channel id="WKAQ.us">
                <display-name>Telemundo PR</display-name>
                <icon src="https://example.com/epg_logo.png" />
              </channel>
            </tv>
        """.trimIndent()

        val guide = EpgParser.parse(xml)
        val channelWithoutLogo = Channel(
            "WKAQ.us", "Telemundo PR", "TV", "1", "",
            "https://example.com/live.m3u8", emptyMap()
        )

        assertEquals("https://example.com/epg_logo.png", guide.logoForChannel(channelWithoutLogo))
    }

    @Test
    fun prefersExactChannelNameMatchOverPrefixMatch() {
        val xml = """
            <?xml version="1.0" encoding="UTF-8"?>
            <tv>
              <channel id="hbo2">
                <display-name>HBO 2</display-name>
              </channel>
              <channel id="hbo">
                <display-name>HBO</display-name>
              </channel>
              <programme channel="hbo" start="20260729180000 +0000" stop="20260729190000 +0000">
                <title>HBO Movie</title>
                <desc>Movie</desc>
              </programme>
            </tv>
        """.trimIndent()

        val guide = EpgParser.parse(xml)
        val channel = Channel("", "HBO", "Movies", "1", "", "https://example.com/hbo.m3u8", emptyMap())
        assertEquals("HBO Movie", guide.forChannel(channel).single().title)
    }

    @Test
    fun parsesIsoTimezoneWithColon() {
        val xml = """
            <?xml version="1.0" encoding="UTF-8"?>
            <tv>
              <channel id="test">
                <display-name>Test</display-name>
              </channel>
              <programme channel="test" start="20260729180000 +02:00" stop="20260729190000 +02:00">
                <title>Iso Program</title>
                <desc>Desc</desc>
              </programme>
            </tv>
        """.trimIndent()

        val guide = EpgParser.parse(xml)
        val channel = Channel("test", "Test", "TV", "1", "", "https://example.com/live.m3u8", emptyMap())
        assertEquals("Iso Program", guide.forChannel(channel).single().title)
    }

    @Test
    fun handlesUnescapedAmpersandsAndInvalidEntities() {
        val xml = """
            <?xml version="1.0" encoding="UTF-8"?>
            <tv>
              <channel id="atnt">
                <display-name>AT&T Sports &amp; More</display-name>
              </channel>
              <programme channel="atnt" start="20260729180000 +0000" stop="20260729190000 +0000">
                <title>R&B &nbsp; &#0; Concert</title>
                <desc>Details &lt;here&gt;</desc>
              </programme>
            </tv>
        """.trimIndent()

        val guide = EpgParser.parse(xml)
        val channel = Channel("atnt", "AT&T Sports & More", "TV", "1", "", "", emptyMap())
        val progs = guide.forChannel(channel)
        assertEquals(1, progs.size)
        assertTrue(progs.single().title.contains("R&B"))
    }

    @Test
    fun handlesUnescapedLessThanSign() {
        val xml = """
            <?xml version="1.0" encoding="UTF-8"?>
            <tv>
              <channel id="score">
                <display-name>Score < 5</display-name>
              </channel>
              <programme channel="score" start="20260729180000 +0000" stop="20260729190000 +0000">
                <title>Game 1 < Game 2</title>
                <desc>Test</desc>
              </programme>
            </tv>
        """.trimIndent()

        val guide = EpgParser.parse(xml)
        val channel = Channel("score", "Score < 5", "TV", "1", "", "", emptyMap())
        val progs = guide.forChannel(channel)
        assertEquals(1, progs.size)
        assertTrue(progs.single().title.contains("Game 1"))
    }

    @Test
    fun testMatchesChannelWithNumberPrefixAndMultipleDisplayNames() {
        val xml = """
            <?xml version="1.0" encoding="UTF-8"?>
            <tv>
              <channel id="WKAQ.us">
                <display-name>WKAQ: TELEMUNDO</display-name>
                <display-name>Telemundo PR</display-name>
                <display-name>2</display-name>
              </channel>
              <programme channel="WKAQ.us" start="20260729180000 +0000" stop="20260729190000 +0000">
                <title>Telenoticias</title>
                <desc>News</desc>
              </programme>
            </tv>
        """.trimIndent()

        val guide = EpgParser.parse(xml)
        val channelWithPrefix = Channel("other_id", "2 · WKAQ: TELEMUNDO", "TV", "2", "", "", emptyMap())
        val progs = guide.forChannel(channelWithPrefix)
        assertEquals(1, progs.size)
        assertEquals("Telenoticias", progs.single().title)
    }

    @Test
    fun testNowAndNextProgrammeBinarySearchAndPrewarm() {
        val now = 1753812300000L // 2026-07-29 18:05:00 UTC
        val prog1 = Programme("ch1", now - 600000L, now + 600000L, "Show 1", "Desc 1")
        val prog2 = Programme("ch1", now + 600000L, now + 1800000L, "Show 2", "Desc 2")
        val guide = EpgGuide(
            programmes = mapOf("ch1" to listOf(prog1, prog2)),
            channelNames = mapOf("ch1" to "Channel 1")
        )
        val channel = Channel("ch1", "Channel 1", "Group", "1", "", "", emptyMap())

        guide.prewarm(listOf(channel))
        assertEquals("Show 1", guide.nowProgrammeForChannel(channel, now)?.title)
        assertEquals("Show 2", guide.nextProgrammeForChannel(channel, now + 600000L)?.title)
    }

    @Test
    fun testProgrammeTransitionsWhenNowAdvances() {
        val t0 = 1753812000000L
        val prog1 = Programme("ch1", t0, t0 + 1800000L, "Show 1", "Desc 1") // 0 to 30 min
        val prog2 = Programme("ch1", t0 + 1800000L, t0 + 3600000L, "Show 2", "Desc 2") // 30 to 60 min
        val prog3 = Programme("ch1", t0 + 3600000L, t0 + 5400000L, "Show 3", "Desc 3") // 60 to 90 min
        val guide = EpgGuide(
            programmes = mapOf("ch1" to listOf(prog1, prog2, prog3)),
            channelNames = mapOf("ch1" to "Channel 1")
        )
        val channel = Channel("ch1", "Channel 1", "Group", "1", "", "", emptyMap())

        // While watching Show 1 (at minute 15)
        val now1 = t0 + 900000L
        val current1 = guide.nowProgrammeForChannel(channel, now1)
        val next1 = guide.nextProgrammeForChannel(channel, current1?.endMillis ?: now1)
        assertEquals("Show 1", current1?.title)
        assertEquals("Show 2", next1?.title)

        // Show 1 ends and Show 2 starts (at minute 31)
        val now2 = t0 + 1860000L
        val current2 = guide.nowProgrammeForChannel(channel, now2)
        val next2 = guide.nextProgrammeForChannel(channel, current2?.endMillis ?: now2)
        assertEquals("Show 2", current2?.title)
        assertEquals("Show 3", next2?.title)
    }

    @Test
    fun synthesizesFallbackProgrammeForLiveEventChannelsWithoutCollidingOnSportsPpvName() {
        val now = 1760750000000L
        val xml = """
            <?xml version="1.0" encoding="UTF-8"?>
            <tv>
              <channel id="event.1">
                <display-name>SPORTS PPV</display-name>
              </channel>
              <programme channel="event.1" start="20251018000000 +0000" stop="20251018050000 +0000">
                <title>First Event Only</title>
                <desc>Event 1</desc>
              </programme>
            </tv>
        """.trimIndent()

        val guide = EpgParser.parse(xml)
        val secondEventChannel = Channel(
            "event.2",
            "SPORTS PPV",
            "Major League Sports (Events)",
            "30-01",
            "",
            "https://example.com/event2.m3u8",
            emptyMap(),
            "Lakers vs Celtics",
            "NBA",
            now - 1800_000L,
            now + 5400_000L
        )

        val current = guide.nowProgrammeForChannel(secondEventChannel, now)
        assertEquals("Lakers vs Celtics", current?.title)
        assertTrue(current?.description?.contains("NBA") == true)
    }

    @Test
    fun replacesMusicChoiceTransportArtifactsWithReadableMetadata() {
        val xml = """
            <?xml version="1.0" encoding="UTF-8"?>
            <tv>
              <channel id="music-choice-135">
                <display-name>Music Choice Hit List</display-name>
              </channel>
              <programme channel="music-choice-135" start="20260729180000 +0000" stop="20260729190000 +0000">
                <title>h_1330,al_c/session/segment_0042.m3u8</title>
                <desc>Today's Hit Music</desc>
              </programme>
              <channel id="music-choice-136">
                <display-name>Music Choice '80s</display-name>
              </channel>
              <programme channel="music-choice-136" start="20260729180000 +0000" stop="20260729190000 +0000">
                <title>Take On Me | h_1330,al_c/session/index.m3u8</title>
                <desc>h_1330,al_c/session/description.m3u8</desc>
              </programme>
            </tv>
        """.trimIndent()

        val guide = EpgParser.parse(xml)
        val channel135 = Channel(
            "music-choice-135", "Music Choice Hit List", "Music Choice", "135", "", "", emptyMap()
        )
        val channel136 = Channel(
            "music-choice-136", "Music Choice '80s", "Music Choice", "136", "", "", emptyMap()
        )

        assertEquals("Today's Hit Music", guide.forChannel(channel135).single().title)
        assertEquals("Take On Me", guide.forChannel(channel136).single().title)
        assertEquals("", guide.forChannel(channel136).single().description)
    }

    @Test
    fun preservesValidMusicChoiceProgrammeTitles() {
        val xml = """
            <tv>
              <channel id="music-choice"><display-name>Music Choice</display-name></channel>
              <programme channel="music-choice" start="20260729180000 +0000" stop="20260729190000 +0000">
                <title>Billboard Top 20</title><desc>Commercial-free music.</desc>
              </programme>
            </tv>
        """.trimIndent()

        val channel = Channel("music-choice", "Music Choice", "Music", "135", "", "", emptyMap())
        assertEquals("Billboard Top 20", EpgParser.parse(xml).forChannel(channel).single().title)
    }

    @Test
    fun parsesProgrammeMetadataAndPreservesChannelIcon() {
        val xml = """
            <?xml version="1.0" encoding="UTF-8"?>
            <tv>
              <channel id="espn.us">
                <display-name>ESPN</display-name>
                <icon src="https://cdn.example.com/logos/espn.png" />
              </channel>
              <programme channel="espn.us" start="20260729200000 +0000" stop="20260729223000 +0000">
                <title>NBA Finals Game 7</title>
                <desc>Championship decider live from Boston.</desc>
                <category>Sports</category>
                <category>Basketball</category>
                <icon src="https://cdn.example.com/art/nba-game7.jpg" />
                <live />
                <new />
                <video>
                  <quality>4K UHD</quality>
                </video>
              </programme>
              <programme channel="espn.us" start="20260729223000 +0000" stop="20260729233000 +0000">
                <title>SportsCenter Premiere</title>
                <desc>Post-game highlights.</desc>
                <category>News</category>
                <premiere />
                <quality>HD</quality>
              </programme>
            </tv>
        """.trimIndent()

        val guide = EpgParser.parse(xml)
        val channel = Channel("espn.us", "ESPN", "Sports", "206", "", "", emptyMap())

        // Channel logo remains strictly the <channel><icon>, unaffected by programme <icon>
        assertEquals("https://cdn.example.com/logos/espn.png", guide.logoForChannel(channel))

        val programmes = guide.forChannel(channel)
        assertEquals(2, programmes.size)

        val game = programmes[0]
        assertEquals("NBA Finals Game 7", game.title)
        assertEquals("Sports", game.category)
        assertEquals("https://cdn.example.com/art/nba-game7.jpg", game.iconUrl)
        assertTrue(game.isLive)
        assertTrue(game.isNew)
        assertEquals("4K UHD", game.quality)

        val sc = programmes[1]
        assertEquals("SportsCenter Premiere", sc.title)
        assertEquals("News", sc.category)
        assertEquals("", sc.iconUrl)
        assertTrue(!sc.isLive)
        assertTrue(sc.isNew)
        assertEquals("HD", sc.quality)
    }

    @Test
    fun resolvesEpgCategoryBucketsAcrossGenresAndChannelGroups() {
        assertEquals(EpgCategoryBucket.SPORTS, resolveEpgCategoryBucket("Sports", "General"))
        assertEquals(EpgCategoryBucket.SPORTS, resolveEpgCategoryBucket("NBA Basketball", ""))
        assertEquals(EpgCategoryBucket.MOVIES, resolveEpgCategoryBucket("Movie", "Entertainment"))
        assertEquals(EpgCategoryBucket.MOVIES, resolveEpgCategoryBucket("Feature Film", ""))
        assertEquals(EpgCategoryBucket.NEWS, resolveEpgCategoryBucket("News", "Local"))
        assertEquals(EpgCategoryBucket.NEWS, resolveEpgCategoryBucket("Telenoticias", ""))
        assertEquals(EpgCategoryBucket.KIDS, resolveEpgCategoryBucket("Kids & Family", ""))
        assertEquals(EpgCategoryBucket.KIDS, resolveEpgCategoryBucket("Animation", ""))
        assertEquals(EpgCategoryBucket.ENTERTAINMENT, resolveEpgCategoryBucket("Comedy", ""))
        assertEquals(EpgCategoryBucket.ENTERTAINMENT, resolveEpgCategoryBucket("Drama", ""))

        // Falls back to channel group when programme category is blank or unrecognized
        assertEquals(EpgCategoryBucket.SPORTS, resolveEpgCategoryBucket("", "Major League Sports"))
        assertEquals(EpgCategoryBucket.MOVIES, resolveEpgCategoryBucket("Special", "Premium Cinema"))
        assertEquals(EpgCategoryBucket.NEWS, resolveEpgCategoryBucket("", "24/7 World News"))
        assertEquals(EpgCategoryBucket.KIDS, resolveEpgCategoryBucket("", "Children"))
        assertEquals(EpgCategoryBucket.GENERAL, resolveEpgCategoryBucket("", "Local Channels"))
    }
}


