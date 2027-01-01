package com.glztv.app

import com.glztv.app.GithubUpdateManager.UpdateChannel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Calendar
import java.util.TimeZone

class GithubUpdateManagerTest {
    @Test
    fun comparesSemanticVersionsNumerically() {
        assertTrue(GithubUpdateManager.compareVersions("1.10", "1.6.1") > 0)
        assertTrue(GithubUpdateManager.compareVersions("2.0", "1.99.9") > 0)
        assertTrue(GithubUpdateManager.compareVersions("1.6.2", "1.6.1-firetv") > 0)
        assertEquals(0, GithubUpdateManager.compareVersions("1.6.1", "1.6.1-firetv"))

        // New era (1.WW.D.PP) vs legacy comparison
        assertTrue(GithubUpdateManager.compareVersions("1.42.6.02", "2026.1016.12") > 0)
        assertTrue(GithubUpdateManager.compareVersions("1.42.6.02", "26.902.05") > 0)
        assertTrue(GithubUpdateManager.compareVersions("2026.1016.12", "1.42.6.02") < 0)

        // New era internal comparison
        assertTrue(GithubUpdateManager.compareVersions("1.42.6.02", "1.42.6.01") > 0)
        assertTrue(GithubUpdateManager.compareVersions("1.43.1.01", "1.42.6.02") > 0)
        assertEquals(0, GithubUpdateManager.compareVersions("1.42.6.02", "1.42.6.02"))
    }

    @Test
    fun newEraTagsMatchRespectiveChannels() {
        assertTrue(GithubUpdateManager.matchesChannel("v1.42.6.02", UpdateChannel.PRODUCTION))
        assertTrue(GithubUpdateManager.matchesChannel("v1.42.6.02", UpdateChannel.WEEKLY))
        assertTrue(GithubUpdateManager.matchesChannel("v1.42.6.02", UpdateChannel.MONTHLY))

        assertTrue(GithubUpdateManager.matchesChannel("v1.42.6.02-weekly", UpdateChannel.WEEKLY))
        assertFalse(GithubUpdateManager.matchesChannel("v1.42.6.02-weekly", UpdateChannel.PRODUCTION))
        assertFalse(GithubUpdateManager.matchesChannel("v1.42.6.02-weekly", UpdateChannel.MONTHLY))

        assertTrue(GithubUpdateManager.matchesChannel("v1.42.6.02-biweekly", UpdateChannel.BIWEEKLY))
        assertTrue(GithubUpdateManager.matchesChannel("v1.42.6.02-monthly", UpdateChannel.MONTHLY))
        assertTrue(GithubUpdateManager.matchesChannel("v1.42.6.02-testing", UpdateChannel.TESTING))
    }

    @Test
    fun stableMoviePlaybackFixIsVisibleOnEveryUpdateChannel() {
        UpdateChannel.values().forEach { channel ->
            assertTrue(
                "Stable 1.43.2.03 must be visible on ${channel.id}",
                GithubUpdateManager.matchesChannel("v1.43.2.03", channel)
            )
            assertTrue(
                "Stable 1.48.2.00 must be visible on ${channel.id}",
                GithubUpdateManager.matchesChannel("v1.48.2.00", channel)
            )
            assertTrue(
                "Stable 1.48.200 must be visible on ${channel.id}",
                GithubUpdateManager.matchesChannel("v1.48.200", channel)
            )
        }
        assertTrue(GithubUpdateManager.compareVersions("1.48.2.00", "1.43.2.03") > 0)
        assertTrue(GithubUpdateManager.compareVersions("1.48.200", "1.43.2.03") > 0)
    }

    @Test
    fun sanitizesReleaseNotesStrippingGithubBoilerplate() {
        val raw = """
            ## What's Changed
            * feat(radio): add sleep timer and favorites by @yadielglz in https://github.com/yadielglz/glz-tv/pull/42
            - fix(ui): seamless closed captions without blanking (#43)
            **Full Changelog**: https://github.com/yadielglz/glz-tv/compare/v1.48.2.00...v1.48.2.50
        """.trimIndent()
        val bullets = GithubUpdateManager.sanitizeReleaseNotes(raw)
        assertEquals(2, bullets.size)
        assertEquals("Add sleep timer and favorites", bullets[0])
        assertEquals("Seamless closed captions without blanking", bullets[1])
    }

    @Test
    fun parsesWeekDayReleaseDateCorrectly() {
        val millis = GithubUpdateManager.parseReleaseDate("1.42.6.02")
        org.junit.Assert.assertNotNull(millis)
        val tz = TimeZone.getTimeZone("GMT-5")
        val cal = Calendar.getInstance(tz).apply { timeInMillis = millis!! }
        assertEquals(2026, cal.get(Calendar.YEAR))
        assertEquals(42, cal.get(Calendar.WEEK_OF_YEAR))
        assertEquals(Calendar.FRIDAY, cal.get(Calendar.DAY_OF_WEEK))
    }

    @Test
    fun productionChannelTakesStableTagsFromTheFloorOnward() {
        assertTrue(GithubUpdateManager.matchesChannel("v26.902.05", UpdateChannel.PRODUCTION))
        assertTrue(GithubUpdateManager.matchesChannel("v27.101.01", UpdateChannel.PRODUCTION))
        // Everything before the floor is not offered to Production
        assertFalse(GithubUpdateManager.matchesChannel("v26.828.01", UpdateChannel.PRODUCTION))
        assertFalse(GithubUpdateManager.matchesChannel("v26.902.05-rc2", UpdateChannel.PRODUCTION))
        assertFalse(GithubUpdateManager.matchesChannel("v26.902.05-weekly", UpdateChannel.PRODUCTION))
    }

    @Test
    fun monthlyChannelAcceptsMonthlyAndStableTags() {
        assertTrue(GithubUpdateManager.matchesChannel("v26.902.05-monthly", UpdateChannel.MONTHLY))
        assertTrue(GithubUpdateManager.matchesChannel("v26.902.05", UpdateChannel.MONTHLY))
        assertFalse(GithubUpdateManager.matchesChannel("v26.902.05-weekly", UpdateChannel.MONTHLY))
        assertFalse(GithubUpdateManager.matchesChannel("v26.902.05-testing", UpdateChannel.MONTHLY))
    }

    @Test
    fun weeklyChannelAcceptsWeeklyAndLegacyFamilyBuildsPlusStable() {
        assertTrue(GithubUpdateManager.matchesChannel("v26.902.05-weekly", UpdateChannel.WEEKLY))
        assertTrue(GithubUpdateManager.matchesChannel("v26.902.05-family1", UpdateChannel.WEEKLY))
        assertTrue(GithubUpdateManager.matchesChannel("v26.902.05", UpdateChannel.WEEKLY))
        assertFalse(GithubUpdateManager.matchesChannel("v26.902.05-rc1", UpdateChannel.WEEKLY))
        assertFalse(GithubUpdateManager.matchesChannel("v26.902.05-testing", UpdateChannel.WEEKLY))
    }

    @Test
    fun biweeklyChannelAcceptsBiweeklyAndLegacyRcBuildsPlusStable() {
        assertTrue(GithubUpdateManager.matchesChannel("v26.902.05-biweekly", UpdateChannel.BIWEEKLY))
        assertTrue(GithubUpdateManager.matchesChannel("v26.902.05-rc3", UpdateChannel.BIWEEKLY))
        assertTrue(GithubUpdateManager.matchesChannel("v26.902.05", UpdateChannel.BIWEEKLY))
        assertFalse(GithubUpdateManager.matchesChannel("v26.902.05-weekly", UpdateChannel.BIWEEKLY))
        assertFalse(GithubUpdateManager.matchesChannel("v26.902.05-testing", UpdateChannel.BIWEEKLY))
    }

    @Test
    fun testingChannelAcceptsTestingAndLegacyBetaBuildsPlusStable() {
        assertTrue(GithubUpdateManager.matchesChannel("v26.902.05-testing", UpdateChannel.TESTING))
        assertTrue(GithubUpdateManager.matchesChannel("v26.902.05-beta2", UpdateChannel.TESTING))
        assertTrue(GithubUpdateManager.matchesChannel("v26.902.05", UpdateChannel.TESTING))
        assertFalse(GithubUpdateManager.matchesChannel("v26.902.05-rc1", UpdateChannel.TESTING))
        assertFalse(GithubUpdateManager.matchesChannel("v26.902.05-weekly", UpdateChannel.TESTING))
    }

    @Test
    fun channelIdRoundTripsAndSupportsLegacyAliases() {
        // Direct IDs
        assertEquals(UpdateChannel.PRODUCTION, UpdateChannel.from("production"))
        assertEquals(UpdateChannel.WEEKLY, UpdateChannel.from("weekly"))
        assertEquals(UpdateChannel.BIWEEKLY, UpdateChannel.from("biweekly"))
        assertEquals(UpdateChannel.MONTHLY, UpdateChannel.from("monthly"))
        assertEquals(UpdateChannel.TESTING, UpdateChannel.from("testing"))

        // Legacy aliases
        assertEquals(UpdateChannel.TESTING, UpdateChannel.from("beta"))
        assertEquals(UpdateChannel.WEEKLY, UpdateChannel.from("family"))
        assertEquals(UpdateChannel.BIWEEKLY, UpdateChannel.from("rc"))

        // Defaults
        assertEquals(UpdateChannel.PRODUCTION, UpdateChannel.from(null))
        assertEquals(UpdateChannel.PRODUCTION, UpdateChannel.from("nonsense"))
    }

    @Test
    fun monthlyMilestoneDeadlineCalculatesCorrectDateAndForceOverdue() {
        val tz = TimeZone.getTimeZone("GMT-5")
        // October 16, 2026 release (2026.1016.15)
        val releaseCal = Calendar.getInstance(tz).apply {
            set(2026, Calendar.OCTOBER, 16, 0, 0, 0)
            set(Calendar.MILLISECOND, 0)
        }
        val releaseMillis = releaseCal.timeInMillis

        val deadline = GithubUpdateManager.getMonthlyMilestoneDeadline(releaseMillis)
        val deadlineCal = Calendar.getInstance(tz).apply { timeInMillis = deadline }

        // Must be Nov 13, 2026 at 23:59:00 GMT-5
        assertEquals(2026, deadlineCal.get(Calendar.YEAR))
        assertEquals(Calendar.NOVEMBER, deadlineCal.get(Calendar.MONTH))
        assertEquals(13, deadlineCal.get(Calendar.DAY_OF_MONTH))
        assertEquals(23, deadlineCal.get(Calendar.HOUR_OF_DAY))
        assertEquals(59, deadlineCal.get(Calendar.MINUTE))

        // Before milestone deadline (e.g. Nov 10, 2026)
        val checkNov10 = Calendar.getInstance(tz).apply {
            set(2026, Calendar.NOVEMBER, 10, 12, 0, 0)
        }.timeInMillis
        val statusNov10 = GithubUpdateManager.checkMilestoneStatus("2026.1016.15", checkNov10)
        assertFalse("Should not be past milestone on Nov 10", statusNov10.isPastMilestone)
        assertFalse("Should not force update on Nov 10", statusNov10.isForceRequired)

        // After milestone deadline, but within 7 days grace (e.g. Nov 15, 2026)
        val checkNov15 = Calendar.getInstance(tz).apply {
            set(2026, Calendar.NOVEMBER, 15, 12, 0, 0)
        }.timeInMillis
        val statusNov15 = GithubUpdateManager.checkMilestoneStatus("2026.1016.15", checkNov15)
        assertTrue("Should be past milestone on Nov 15", statusNov15.isPastMilestone)
        assertFalse("Should not force update yet on Nov 15", statusNov15.isForceRequired)

        // 7+ days past milestone deadline (e.g. Nov 21, 2026) -> Force update required!
        val checkNov21 = Calendar.getInstance(tz).apply {
            set(2026, Calendar.NOVEMBER, 21, 12, 0, 0)
        }.timeInMillis
        val statusNov21 = GithubUpdateManager.checkMilestoneStatus("2026.1016.15", checkNov21)
        assertTrue("Should be past milestone on Nov 21", statusNov21.isPastMilestone)
        assertTrue("Should force update on Nov 21 (7+ days past mark)", statusNov21.isForceRequired)
    }

    @Test
    fun oldPhoneOnlyReleasesAreIgnored() {
        assertTrue(GithubUpdateManager.isMobileTag("v1.48.5.37-M"))
        assertTrue(GithubUpdateManager.isMobileTag("v1.48.5.35M"))
        assertTrue(GithubUpdateManager.isMobileTag("v1.48.5.36-mobile"))
        assertTrue(GithubUpdateManager.isMobileTag("v1.50.6.04-mob"))
        assertFalse(GithubUpdateManager.isMobileTag("v1.48.5.37"))
        assertFalse(GithubUpdateManager.isMobileTag("v1.50.6.04"))

        // Releases with only a phone app in them, from before both shipped together
        UpdateChannel.values().forEach { channel ->
            assertFalse(
                "TV ${channel.id} must ignore -M mobile tag",
                GithubUpdateManager.matchesChannel("v1.48.5.37-M", channel)
            )
            assertFalse(
                "TV ${channel.id} must ignore M mobile tag",
                GithubUpdateManager.matchesChannel("v1.48.5.35M", channel)
            )
            assertFalse(
                "TV ${channel.id} must ignore -mobile tag",
                GithubUpdateManager.matchesChannel("v1.48.5.36-mobile", channel)
            )
            assertFalse(
                "TV ${channel.id} must ignore -mob tag",
                GithubUpdateManager.matchesChannel("v1.50.6.04-mob", channel)
            )
            assertTrue(
                "TV ${channel.id} must accept regular stable ATV tag",
                GithubUpdateManager.matchesChannel("v1.48.5.37", channel)
            )
        }

        // Version progression across mobile tags
        assertTrue(GithubUpdateManager.compareVersions("1.48.5.37", "1.48.5.35M") > 0)
        assertTrue(GithubUpdateManager.compareVersions("1.48.5.37-M".substringBefore("-"), "1.48.5.36") > 0)
        assertTrue(GithubUpdateManager.compareVersions("1.50.6.04-mob".substringBefore("-"), "1.50.6.03") > 0)
    }

    @Test
    fun theChoiceDecidesTheLayoutExceptOnTvHardware() {
        fun phone(hub: String?, installed: Boolean, tv: Boolean = false) = DeviceFormFactor.showsPhoneLayout(hub, installed, tv)
        assertTrue(phone("mobile", installed = false)) // a phone that got the TV file
        assertFalse(phone("tv", installed = true))
        listOf(null, "auto").forEach {
            assertTrue(phone(it, installed = true))
            assertFalse(phone(it, installed = false))
        }
        assertFalse(phone("mobile", installed = true, tv = true))
    }

    @Test
    fun theTypeChosenInSetupGoesWithThePairingRequest() {
        assertEquals("Android Mobile", GlzHubManager.enrollmentPlatform("mobile", installedIsPhoneApp = false))
        assertEquals("Android TV", GlzHubManager.enrollmentPlatform("tv", installedIsPhoneApp = true))
        listOf(null, "auto").forEach {
            assertEquals("Android Mobile", GlzHubManager.enrollmentPlatform(it, installedIsPhoneApp = true))
            assertEquals("Android TV", GlzHubManager.enrollmentPlatform(it, installedIsPhoneApp = false))
        }
    }

    @Test
    fun eachDevicePicksItsOwnFileFromTheSharedRelease() {
        val both = listOf(
            "GLZ-TV-Mobile-1.53.4.20.apk", "GLZ-TV-Mobile-1.53.4.20.apk.sha256",
            "GLZ-TV-1.53.4.20.apk", "GLZ-TV-1.53.4.20.apk.sha256", "Glz-TV-Roku-1.53.4.20.zip"
        )
        listOf(both, both.reversed()).forEach { names ->
            assertEquals("GLZ-TV-1.53.4.20.apk", GithubUpdateManager.apkFor(names, isMobileBuild = false))
            assertEquals("GLZ-TV-Mobile-1.53.4.20.apk", GithubUpdateManager.apkFor(names, isMobileBuild = true))
        }
        // Releases from before have no phone app in them, so phones skip those.
        assertEquals(null, GithubUpdateManager.apkFor(listOf("GLZ-TV-1.53.4.15.apk"), isMobileBuild = true))
    }

    @Test
    fun aWeekCanRunPastDayNineAndIntoYearTwo() {
        listOf("v1.53.8.10", "v1.53.10.05", "v1.53.14.20", "v2.0.0.10", "v2.01.01.02").forEach { tag ->
            assertTrue(tag, GithubUpdateManager.matchesChannel(tag, UpdateChannel.PRODUCTION))
        }
        // The old numbering must stay out: it would read as year 26.
        listOf("v26.828.01", "v26.825.09").forEach { tag ->
            assertFalse(tag, GithubUpdateManager.isNewEra(tag))
            assertFalse(tag, GithubUpdateManager.matchesChannel(tag, UpdateChannel.PRODUCTION))
        }
        assertFalse(GithubUpdateManager.isNewEra("2026.1016.12"))
        assertTrue(GithubUpdateManager.compareVersions("1.53.10.05", "1.53.9.90") > 0)
        listOf("1.53.14.20", "2.0.0.10", "2.01.01.02", "2.01.01.10", "2.01.02.02", "2.02.01.02", "2.12.05.02").zipWithNext { older, newer ->
            assertTrue("$newer after $older", GithubUpdateManager.compareVersions(newer, older) > 0)
        }
    }

    @Test
    fun releaseDatesFollowTheMonthAndBeforeThatLongWeeks() {
        fun date(version: String): String {
            val cal = Calendar.getInstance(TimeZone.getTimeZone("GMT-5")).apply { timeInMillis = GithubUpdateManager.parseReleaseDate(version)!! }
            return "${cal.get(Calendar.YEAR)}-${cal.get(Calendar.MONTH) + 1}-${cal.get(Calendar.DAY_OF_MONTH)}"
        }
        assertEquals("2027-1-1", date("2.0.0.10"))
        assertEquals("2027-1-1", date("2.01.01.02"))
        assertEquals("2027-2-8", date("2.02.02.04"))
        assertEquals("2027-12-29", date("2.12.05.02"))
        assertEquals(
            24 * 60 * 60_000L,
            GithubUpdateManager.parseReleaseDate("1.53.8.10")!! - GithubUpdateManager.parseReleaseDate("1.53.7.10")!!
        )
    }

    @Test
    fun anUpdateInstallsItselfOnlyWhileNobodyUsesTheTv() {
        val minute = 60_000L
        assertTrue(GithubUpdateManager.mayInstallNow(screensaver = true, busy = false, idleMillis = 0))
        assertTrue(GithubUpdateManager.mayInstallNow(screensaver = false, busy = false, idleMillis = 20 * minute))
        assertFalse(GithubUpdateManager.mayInstallNow(screensaver = false, busy = false, idleMillis = 19 * minute))
        assertFalse(GithubUpdateManager.mayInstallNow(screensaver = true, busy = true, idleMillis = 90 * minute))
    }
}
