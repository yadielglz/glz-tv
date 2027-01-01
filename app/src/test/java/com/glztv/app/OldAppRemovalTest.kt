package com.glztv.app

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class OldAppRemovalTest {
    private val hour = 60 * 60_000L
    private val now = 1_000 * hour
    private fun due(installed: Boolean = true, paired: Boolean = true, hasSettings: Boolean = true, askedAt: Long = 0L) =
        OldAppRemoval.isDue(installed, paired, hasSettings, askedAt, now)

    @Test
    fun onlyOnceTheNewAppWorks() {
        assertTrue(due())
        assertFalse("nothing to remove", due(installed = false))
        assertFalse("still shows a pairing code", due(paired = false))
        assertFalse("settings not in yet", due(hasSettings = false))
    }

    @Test
    fun anAnswerLastsADay() {
        assertFalse(due(askedAt = now - 23 * hour))
        assertTrue(due(askedAt = now - 24 * hour))
        assertTrue("the box's clock was ahead", due(askedAt = now + hour))
    }
}
