package com.glztv.app.player

import com.glztv.app.Channel
import com.sun.net.httpserver.HttpServer
import okhttp3.OkHttpClient
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.net.InetSocketAddress

class StreamHealthManagerTest {

    private fun testChannel(id: String = "ch1", number: String = "206", url: String = "http://127.0.0.1/live.m3u8") =
        Channel(id, "ESPN HD", "Sports", number, "", url, emptyMap())

    @Test
    fun markUnavailableHidesChannelAndMarkHealthyRestoresImmediately() {
        val manager = StreamHealthManager()
        val ch = testChannel()

        assertFalse(manager.isHidden(ch))
        manager.markUnavailable(ch, nowMillis = 1_000L)
        assertTrue(manager.isHidden(ch))
        assertEquals(1, manager.hiddenKeys.size)

        manager.markHealthy(ch)
        assertFalse(manager.isHidden(ch))
        assertTrue(manager.hiddenKeys.isEmpty())
    }

    @Test
    fun clearAllRestoresAllHiddenChannels() {
        val manager = StreamHealthManager()
        val ch1 = testChannel(id = "ch1", number = "206", url = "http://127.0.0.1/1.m3u8")
        val ch2 = testChannel(id = "ch2", number = "209", url = "http://127.0.0.1/2.m3u8")

        manager.markUnavailable(ch1, nowMillis = 1_000L)
        manager.markUnavailable(ch2, nowMillis = 1_000L)
        assertTrue(manager.isHidden(ch1))
        assertTrue(manager.isHidden(ch2))

        manager.clearAll()
        assertFalse(manager.isHidden(ch1))
        assertFalse(manager.isHidden(ch2))
        assertTrue(manager.hiddenKeys.isEmpty())
    }

    @Test
    fun probeDueChannelsRecoversWhenStreamComesBackOnline() {
        var online = false
        val server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
        server.createContext("/live.m3u8") { exchange ->
            if (!online) {
                exchange.sendResponseHeaders(503, -1)
            } else if (exchange.requestMethod.equals("HEAD", ignoreCase = true)) {
                // Simulate providers that reject HEAD with 405 so Range GET fallback is exercised too
                exchange.sendResponseHeaders(405, -1)
            } else {
                val body = "#EXTM3U\n".toByteArray()
                exchange.sendResponseHeaders(200, body.size.toLong())
                exchange.responseBody.use { it.write(body) }
            }
            exchange.close()
        }
        server.start()

        try {
            val url = "http://127.0.0.1:${server.address.port}/live.m3u8"
            val ch = testChannel(url = url)
            val manager = StreamHealthManager()
            val client = OkHttpClient()

            val t0 = 10_000L
            manager.markUnavailable(ch, nowMillis = t0)
            assertTrue(manager.isHidden(ch))

            // Before 30s backoff elapses, probeDueChannels does nothing
            assertEquals(0, manager.probeDueChannels(client, nowMillis = t0 + 15_000L))
            assertTrue(manager.isHidden(ch))

            // At t0 + 30s while still offline -> stays hidden
            assertEquals(0, manager.probeDueChannels(client, nowMillis = t0 + 30_000L))
            assertTrue(manager.isHidden(ch))

            // Stream comes back online -> next due probe recovers it immediately
            online = true
            val farFuture = System.currentTimeMillis() + 300_000L
            val recovered = manager.probeDueChannels(client, nowMillis = farFuture)
            assertEquals(1, recovered)
            assertFalse(manager.isHidden(ch))
        } finally {
            server.stop(0)
        }
    }
}
