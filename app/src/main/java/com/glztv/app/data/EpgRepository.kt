package com.glztv.app.data

import android.content.Context
import com.glztv.app.EpgCache
import com.glztv.app.EpgGuide
import com.glztv.app.EpgParser
import okhttp3.OkHttpClient

class EpgRepository(
    context: Context,
    private val preferences: PreferencesRepository,
    client: OkHttpClient
) {
    private val appContext = context.applicationContext
    private val sourceClient = SourceClient(client)

    fun cached(): EpgGuide? {
        val url = preferences.epgUrl.takeIf(String::isNotBlank) ?: return null
        EpgMemoryCache.get(url)?.let { return it }
        return EpgCache.read(appContext, url)?.also {
            EpgMemoryCache.set(url, it)
        }
    }

    fun load(forceRefresh: Boolean = false): EpgGuide {
        val sourceUrl = preferences.epgUrl
        if (sourceUrl.isBlank()) return EpgGuide.Empty
        val existingCache = cached()
        val validCache = existingCache?.takeIf { it.programmeCount > 0 }
        if (!forceRefresh && validCache != null) return validCache

        val etagKey = "epg_etag_${sourceUrl.hashCode()}"
        val savedEtag = if (!forceRefresh && validCache != null) {
            preferences.sharedPreferences.getString(etagKey, null)
        } else null

        repeat(if (forceRefresh) 2 else 1) { attempt ->
            runCatching {
                val cutoff = System.currentTimeMillis() - 2L * 3600_000L
                sourceClient.fetchStreamIfModified(sourceUrl, preferences.requestHeaders, savedEtag) { stream ->
                    EpgParser.parse(stream, cutoffMillis = cutoff)
                }
            }.onSuccess { result ->
                return when (result) {
                    ConditionalFetchResult.NotModified -> validCache ?: EpgGuide.Empty
                    is ConditionalFetchResult.Modified -> {
                        val fetched = result.value
                        if (fetched.programmeCount == 0 && validCache != null) {
                            return validCache
                        }
                        if (fetched.programmeCount > 0) {
                            EpgCache.write(appContext, sourceUrl, fetched)
                            EpgMemoryCache.set(sourceUrl, fetched)
                            if (!result.etag.isNullOrBlank()) {
                                preferences.sharedPreferences.edit().putString(etagKey, result.etag).apply()
                            }
                        }
                        fetched
                    }
                }
            }.onFailure {
                if (attempt == 0 && forceRefresh) Thread.sleep(300L)
            }
        }
        return validCache ?: EpgGuide.Empty
    }
}
