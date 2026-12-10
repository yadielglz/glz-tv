package com.glztv.app

import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class GlzHubSyncStateTest {

    @Test
    fun canonicalizesChannelKeysAndFormatsResumeTime() {
        assertEquals("espn.us", GlzHubManager.canonicalChannelKey("  ESPN.US  "))
        assertEquals("02:05", GlzHubManager.formatResumeTime(125))
        assertEquals("00:10", GlzHubManager.formatResumeTime(10))
        assertEquals("95:00", GlzHubManager.formatResumeTime(5700))
    }

    @Test
    fun detectsVodCompletionThreshold() {
        assertFalse(GlzHubManager.isVodCompleted(50, 50)) // < 60s duration guard
        assertFalse(GlzHubManager.isVodCompleted(900, 1000)) // 90%
        assertTrue(GlzHubManager.isVodCompleted(940, 1000)) // 94%
        assertTrue(GlzHubManager.isVodCompleted(5300, 5400)) // 98%
    }

    @Test
    fun parsesAndSerializesSyncStateCleanly() {
        val now = 1_750_000_000_000L
        val json = JSONObject().apply {
            put("favorites", JSONArray(listOf("  ESPN.us ", "cnn", "espn.us")))
            put(
                "vodProgress",
                JSONObject().apply {
                    put(
                        "movie:m1",
                        JSONObject()
                            .put("positionSec", 420)
                            .put("durationSec", 5400)
                            .put("title", "Sample Film")
                            .put("posterUrl", "https://example.com/p.jpg")
                            .put("updatedAt", now)
                    )
                    put(
                        "m2",
                        JSONObject()
                            .put("positionSec", 5) // < 10s should be ignored
                            .put("durationSec", 5400)
                            .put("updatedAt", now)
                    )
                    put(
                        "m3",
                        JSONObject()
                            .put("positionSec", 5200) // >= 94% completed should be omitted from active
                            .put("durationSec", 5400)
                            .put("updatedAt", now)
                    )
                }
            )
            put(
                "reminders",
                JSONArray().apply {
                    put(
                        JSONObject()
                            .put("id", "espn.us:${now + 600_000L}")
                            .put("channelKey", "ESPN.us")
                            .put("channelTitle", "ESPN")
                            .put("channelNum", "206")
                            .put("programTitle", "SportsCenter")
                            .put("startMs", now + 600_000L)
                            .put("stopMs", now + 4_200_000L)
                    )
                    put(
                        JSONObject()
                            .put("id", "expired:1")
                            .put("channelKey", "old")
                            .put("channelTitle", "Old")
                            .put("programTitle", "Expired Show")
                            .put("startMs", now - 7_200_000L)
                            .put("stopMs", now - 3_600_000L)
                    )
                }
            )
        }

        val state = GlzHubManager.parseSyncStateJson(json, nowMs = now)
        assertEquals(listOf("espn.us", "cnn"), state.favorites)
        assertEquals(setOf("m1"), state.vodProgress.keys)
        assertEquals(420, state.vodProgress["m1"]?.positionSec)
        assertEquals(1, state.reminders.size)
        assertEquals("SportsCenter", state.reminders.first().programTitle)

        // Round-trip serialization
        val vodOut = GlzHubManager.serializeVodProgressJson(state.vodProgress)
        val vodBack = GlzHubManager.parseVodProgressJson(vodOut)
        assertEquals(420, vodBack["m1"]?.positionSec)

        val remOut = GlzHubManager.serializeRemindersJson(state.reminders)
        val remBack = GlzHubManager.parseRemindersJson(remOut, nowMs = now)
        assertEquals(1, remBack.size)
        assertEquals("206", remBack.first().channelNum)
    }

    @Test
    fun mergesCloudFavoritesByIdAndNameCaseInsensitively() {
        val ch1 = Channel("ESPN.US", "ESPN HD", "Sports", "206", "", "https://a/1.m3u8", emptyMap())
        val ch2 = Channel("ch-2", "Discovery Channel", "Docs", "278", "", "https://a/2.m3u8", emptyMap())
        val merged = GlzHubManager.mergeCloudFavorites(
            localFavorites = setOf("local-only"),
            cloudFavorites = listOf("espn.us", "discovery channel"),
            channels = listOf(ch1, ch2)
        )
        assertEquals(setOf("local-only", "ESPN.US", "ch-2"), merged)
    }

    @Test
    fun mergesVodProgressUsingLatestTimestamp() {
        val local = mapOf(
            "m1" to GlzHubManager.VodProgressEntry(positionSec = 100, durationSec = 3600, updatedAt = 1000L),
            "m2" to GlzHubManager.VodProgressEntry(positionSec = 500, durationSec = 3600, updatedAt = 3000L)
        )
        val cloud = mapOf(
            "m1" to GlzHubManager.VodProgressEntry(positionSec = 250, durationSec = 3600, updatedAt = 2000L),
            "m2" to GlzHubManager.VodProgressEntry(positionSec = 120, durationSec = 3600, updatedAt = 1500L)
        )
        val merged = GlzHubManager.mergeVodProgress(local, cloud)
        assertEquals(250, merged["m1"]?.positionSec)
        assertEquals(500, merged["m2"]?.positionSec)
    }
}
