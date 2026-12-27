package com.glztv.app

import android.content.SharedPreferences
import okhttp3.Interceptor
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class GlzHubPairingTest {
    private var requests = 0

    private fun client(code: Int, body: String, onRequest: () -> Unit = {}) = OkHttpClient.Builder()
        .addInterceptor(Interceptor { chain ->
            requests++
            onRequest()
            Response.Builder().request(chain.request()).protocol(Protocol.HTTP_1_1).code(code).message("")
                .body(body.toResponseBody("application/json".toMediaType())).build()
        }).build()

    private fun paired() = FakePrefs(GlzHubManager.DEVICE_TOKEN to "old", GlzHubManager.INSTALLATION_ID to "tv")

    @Test
    fun aPairedDeviceKeepsItsLogin() {
        val prefs = paired()
        assertThrows(IllegalStateException::class.java) {
            GlzHubManager.beginEnrollment(prefs, client(201, """{"deviceToken":"new","pairingCode":"ABC123"}"""))
        }
        assertEquals(0, requests)
        assertTrue(GlzHubManager.isEnrolled(prefs))
        assertEquals("old", prefs.getString(GlzHubManager.DEVICE_TOKEN, null))
    }

    @Test
    fun anUnpairedDeviceGetsACode() {
        val prefs = FakePrefs(GlzHubManager.INSTALLATION_ID to "tv")
        assertEquals("ABC123", GlzHubManager.beginEnrollment(prefs, client(201, """{"deviceToken":"new","pairingCode":"ABC123"}""")))
        assertEquals("new", prefs.getString(GlzHubManager.DEVICE_TOKEN, null))
    }

    @Test
    fun anAnswerToTheOldLoginLeavesTheNewPairingAlone() {
        for (answer in listOf(200 to """{"version":"9"}""", 401 to "{}")) {
            val prefs = paired()
            GlzHubManager.sync(prefs, client(answer.first, answer.second) {
                prefs.edit().putString(GlzHubManager.DEVICE_TOKEN, "new").putString(GlzHubManager.PAIRING_CODE, "ABC123").apply()
            })
            assertEquals("new", prefs.getString(GlzHubManager.DEVICE_TOKEN, null))
            assertEquals("ABC123", GlzHubManager.pairingCode(prefs))
        }
    }

    @Test
    fun aDeviceRemovedInTheHubIsToldToPairAgain() {
        val prefs = paired()
        GlzHubManager.requirePairedFor(prefs, GlzHubManager.MANAGED_PLAYLIST_URL)
        GlzHubManager.sync(prefs, client(401, "{}"))
        assertFalse(GlzHubManager.isEnrolled(prefs))
        val error = assertThrows(HubNotPairedException::class.java) {
            GlzHubManager.requirePairedFor(prefs, GlzHubManager.MANAGED_PLAYLIST_URL)
        }
        assertTrue(error.message!!.contains("Pair it again"))
        // Someone's own playlist needs no pairing.
        GlzHubManager.requirePairedFor(prefs, "https://example.com/list.m3u")
    }
}

private class FakePrefs(vararg start: Pair<String, Any?>) : SharedPreferences {
    private val values = mutableMapOf(*start)
    override fun getAll(): MutableMap<String, *> = values
    override fun getString(key: String, def: String?) = values[key] as String? ?: def
    @Suppress("UNCHECKED_CAST")
    override fun getStringSet(key: String, def: MutableSet<String>?) = values[key] as MutableSet<String>? ?: def
    override fun getInt(key: String, def: Int) = values[key] as Int? ?: def
    override fun getLong(key: String, def: Long) = values[key] as Long? ?: def
    override fun getFloat(key: String, def: Float) = values[key] as Float? ?: def
    override fun getBoolean(key: String, def: Boolean) = values[key] as Boolean? ?: def
    override fun contains(key: String) = key in values
    override fun registerOnSharedPreferenceChangeListener(l: SharedPreferences.OnSharedPreferenceChangeListener?) = Unit
    override fun unregisterOnSharedPreferenceChangeListener(l: SharedPreferences.OnSharedPreferenceChangeListener?) = Unit
    override fun edit() = object : SharedPreferences.Editor {
        private fun set(key: String, value: Any?) = apply { if (value == null) values.remove(key) else values[key] = value }
        override fun putString(key: String, value: String?) = set(key, value)
        override fun putStringSet(key: String, value: MutableSet<String>?) = set(key, value)
        override fun putInt(key: String, value: Int) = set(key, value)
        override fun putLong(key: String, value: Long) = set(key, value)
        override fun putFloat(key: String, value: Float) = set(key, value)
        override fun putBoolean(key: String, value: Boolean) = set(key, value)
        override fun remove(key: String) = set(key, null)
        override fun clear() = apply { values.clear() }
        override fun commit() = true
        override fun apply() = Unit
    }
}
