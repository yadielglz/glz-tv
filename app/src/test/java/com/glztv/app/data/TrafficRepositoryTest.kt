package com.glztv.app.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class TrafficRepositoryTest {

    @Test
    fun parseWazeGeoRss_extractsAccidentsAndSortedJams() {
        val sampleJson = """
            {
              "endTimeMillis": 1733170000000,
              "alerts": [
                {"type": "ACCIDENT", "street": "PR-22 Expreso De Diego", "city": "San Juan"},
                {"type": "POLICE", "street": "PR-18", "city": "San Juan"}
              ],
              "jams": [
                {"street": "PR-52 South", "endNode": "Caguas", "delay": 95, "level": 2},
                {"street": "PR-26 Baldorioty", "endNode": "Carolina", "delay": 420, "level": 4}
              ]
            }
        """.trimIndent()

        assertTrue(TrafficRepository.isValidWazePayload(sampleJson))
        val incidents = TrafficRepository.parseWazeGeoRss(sampleJson)
        assertEquals(3, incidents.size)
        assertEquals("PR-22 Expreso De Diego", incidents[0].road)
        assertEquals("MAJOR", incidents[0].severity)
        // Heaviest jam (level 4) sorted ahead of level 2 jam
        assertEquals("PR-26 Baldorioty", incidents[1].road)
        assertEquals("MAJOR", incidents[1].severity)
        assertTrue(incidents[1].summary.contains("+7 min"))
        assertEquals("PR-52 South", incidents[2].road)
        assertEquals("MODERATE", incidents[2].severity)
    }

    @Test
    fun parseGoogleNewsTrafficRss_parsesTrafficHeadlinesAndFiltersUnrelated() {
        val sampleXml = """
            <rss><channel>
              <item><title>Multi-car crash closes two lanes on I-95 near Miami - Local 10 News</title></item>
              <item><title>Miami Heat win big at home - ESPN</title></item>
              <item><title>Heavy highway delays reported on Palmetto Expressway - WSVN</title></item>
            </channel></rss>
        """.trimIndent()

        val incidents = TrafficRepository.parseGoogleNewsTrafficRss(sampleXml, "Miami")
        assertEquals(2, incidents.size)
        assertEquals("MIAMI", incidents[0].road)
        assertEquals("MAJOR", incidents[0].severity)
        assertEquals("Multi-car crash closes two lanes on I-95 near Miami", incidents[0].summary)
        assertEquals("MODERATE", incidents[1].severity)
        assertFalse(incidents.any { it.summary.contains("Miami Heat") })
    }
}
