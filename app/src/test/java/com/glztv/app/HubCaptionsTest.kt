package com.glztv.app

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class HubCaptionsTest {
    @Test
    fun `a sync leaves captions alone until they are changed in the Hub`() {
        assertFalse("same as last time", GlzHubManager.hubChanged("false", seen = "false", previousVersion = "204"))
        assertTrue("changed in the Hub", GlzHubManager.hubChanged("true", seen = "false", previousVersion = "204"))
        assertFalse("first sync after the update", GlzHubManager.hubChanged("false", seen = null, previousVersion = "204"))
        assertTrue("newly paired", GlzHubManager.hubChanged("true", seen = null, previousVersion = null))
    }
}
