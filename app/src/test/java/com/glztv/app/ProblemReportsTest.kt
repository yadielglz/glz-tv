package com.glztv.app

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ProblemReportsTest {
    @Test
    fun linksNeverLeaveTheDevice() {
        assertEquals("Unable to connect to (link)", ProblemReports.withoutLinks("Unable to connect to https://user:pass@tv.example/live/1.m3u8?token=x"))
        assertEquals("(link) and (link)", ProblemReports.withoutLinks("rtmp://a.b/c and HTTP://x.y"))
    }

    @Test
    fun aCrashIsNamedAfterItsCauseAndOurLine() {
        val cause = IllegalStateException("Bad link https://user:pass@tv.example/a")
        cause.stackTrace = arrayOf(
            StackTraceElement("java.util.ArrayList", "get", "ArrayList.java", 10),
            StackTraceElement("com.glztv.app.MainActivity", "tune", "MainActivity.kt", 42)
        )
        val crash = RuntimeException("wrapper", cause)
        assertEquals("IllegalStateException in MainActivity.kt:42", ProblemReports.crashTitle(crash))
        val detail = ProblemReports.crashDetail(crash)
        assertTrue(detail.contains("com.glztv.app.MainActivity.tune:42"))
        assertFalse(detail.contains("pass"))
    }
}
