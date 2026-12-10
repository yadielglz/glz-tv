package com.glztv.app.player

import android.net.Uri
import androidx.media3.common.PlaybackException
import androidx.media3.common.MimeTypes
import androidx.media3.datasource.HttpDataSource

enum class PlaybackErrorCategory {
    HTTP_401, HTTP_403, HTTP_404, HTTP_5XX, TIMEOUT, NETWORK_ERROR,
    MANIFEST_ERROR, DECODER_ERROR, SOURCE_ERROR, UNKNOWN
}

data class PlaybackDiagnostics(
    val channelName: String,
    val protocol: String?,
    val resolution: String?,
    val videoCodec: String?,
    val audioCodec: String?,
    val bitrate: Int?,
    val bufferDurationMs: Long,
    val droppedFrames: Long,
    val networkTransport: String?,
    val playbackState: String,
    val lastError: PlaybackErrorCategory?,
    val frameRate: Float? = null,
    val audioChannels: Int? = null,
    val videoDecoder: String? = null
) {
    fun isSoftwareVideoDecoder(): Boolean {
        val name = videoDecoder?.trim()?.lowercase().orEmpty()
        if (name.isEmpty()) return false
        return name.startsWith("c2.android.") ||
            name.startsWith("omx.google.") ||
            name.contains(".sw.") ||
            name.contains("dav1d") ||
            name.contains("gav1") ||
            name.contains("ffmpeg")
    }

    fun decoderWarning(): String? {
        if (!isSoftwareVideoDecoder()) return null
        val codec = videoCodec?.lowercase().orEmpty()
        return if (codec.contains("av01") || codec.contains("av1")) {
            "Software AV1 decode — re-encode to H.264 for smooth TV playback"
        } else {
            "Software video decode active (high CPU)"
        }
    }

    fun videoQualityBadge(): String {
        val height = resolution
            ?.substringAfter("×", "")
            ?.trim()
            ?.toIntOrNull()
            ?: return "LIVE"
        return when {
            height >= 2000 -> "4K UHD"
            height >= 1000 -> "1080p"
            height >= 700 -> "720p"
            height > 0 -> "SD"
            else -> "LIVE"
        }
    }

    fun fpsBadge(): String? {
        val fps = frameRate ?: return null
        return when {
            fps >= 55f -> "60 FPS"
            fps >= 45f -> "50 FPS"
            else -> null
        }
    }

    fun audioChannelBadge(): String = when (audioChannels) {
        null -> "STEREO"
        1 -> "MONO"
        2 -> "STEREO"
        6 -> "5.1"
        8 -> "7.1"
        else -> if (audioChannels > 2) "${audioChannels}CH" else "STEREO"
    }
}

object PlaybackErrorCategorizer {
    fun mediaMimeType(streamUrl: String, forceHls: Boolean = false): String? {
        val decodedUrl = runCatching { Uri.decode(streamUrl) }.getOrDefault(streamUrl)
        val lowerUrl = decodedUrl.lowercase()
        val path = lowerUrl.substringBefore('?').substringBefore('#')
        val isProgressiveVideo = path.endsWith(".mp4") || path.endsWith(".m4v") ||
            path.endsWith(".mkv") || path.endsWith(".webm") || path.endsWith(".mov") ||
            lowerUrl.contains("?dl=1") || lowerUrl.contains("&dl=1") ||
            lowerUrl.contains("://dl.glztech.com/")
        return when {
            isProgressiveVideo -> null
            path.endsWith(".mpd") -> MimeTypes.APPLICATION_MPD
            lowerUrl.contains(".m3u8") -> MimeTypes.APPLICATION_M3U8
            forceHls -> MimeTypes.APPLICATION_M3U8
            else -> null
        }
    }

    fun hasExplicitExtension(streamUrl: String): Boolean {
        val decodedUrl = runCatching { Uri.decode(streamUrl) }.getOrDefault(streamUrl).lowercase()
        val path = decodedUrl.substringBefore('?').substringBefore('#')
        return path.endsWith(".m3u8") || path.endsWith(".mp4") || path.endsWith(".m4v") ||
            path.endsWith(".mkv") || path.endsWith(".webm") || path.endsWith(".mov") ||
            path.endsWith(".mpd") || decodedUrl.contains(".m3u8")
    }

    fun mimeTypeFromContentType(contentType: String?): String? {
        val ct = contentType?.substringBefore(';')?.trim()?.lowercase().orEmpty()
        return when {
            ct.contains("mpegurl") -> MimeTypes.APPLICATION_M3U8
            ct.contains("dash+xml") -> MimeTypes.APPLICATION_MPD
            else -> null
        }
    }

    fun categorize(error: Throwable): PlaybackErrorCategory {
        val causes = generateSequence(error) { it.cause }.toList()
        val httpCode = causes.filterIsInstance<HttpDataSource.InvalidResponseCodeException>()
            .firstOrNull()?.responseCode
        httpCode?.let(::httpCategory)?.let { return it }
        return when {
            causes.any { it is java.net.SocketTimeoutException } -> PlaybackErrorCategory.TIMEOUT
            error.message?.contains("manifest", ignoreCase = true) == true -> PlaybackErrorCategory.MANIFEST_ERROR
            error is PlaybackException && error.errorCode in 2000..2002 -> PlaybackErrorCategory.NETWORK_ERROR
            error is PlaybackException && error.errorCode in 3000..3999 -> PlaybackErrorCategory.DECODER_ERROR
            error is PlaybackException && error.errorCode in 1000..1999 -> PlaybackErrorCategory.SOURCE_ERROR
            causes.any { it is java.io.IOException } -> PlaybackErrorCategory.NETWORK_ERROR
            else -> PlaybackErrorCategory.UNKNOWN
        }
    }

    internal fun httpCategory(code: Int): PlaybackErrorCategory? = when {
        code == 401 -> PlaybackErrorCategory.HTTP_401
        code == 403 -> PlaybackErrorCategory.HTTP_403
        code == 404 -> PlaybackErrorCategory.HTTP_404
        code >= 500 -> PlaybackErrorCategory.HTTP_5XX
        else -> null
    }

    fun protocol(streamUrl: String): String? {
        val uri = runCatching { Uri.parse(streamUrl) }.getOrNull() ?: return null
        val lower = streamUrl.lowercase()
        val path = lower.substringBefore('?').substringBefore('#')
        return when {
            mediaMimeType(streamUrl) == MimeTypes.APPLICATION_M3U8 -> "HLS"
            path.endsWith(".mp4") || path.endsWith(".m4v") || lower.contains("://dl.glztech.com/") -> "MP4"
            uri.scheme.equals("http", true) || uri.scheme.equals("https", true) -> "HTTP"
            else -> uri.scheme?.uppercase()
        }
    }

    fun sanitizedReport(category: PlaybackErrorCategory, channelName: String, timestamp: Long): String =
        "${category.name}|${timestamp.coerceAtLeast(0)}|${sanitizeLabel(channelName)}"

    private fun sanitizeLabel(value: String): String = value
        .replace(Regex("https?://\\S+", RegexOption.IGNORE_CASE), "")
        .replace(Regex("(?i)(token|authorization|password|cookie)\\s*[:=]\\s*\\S+"), "")
        .filter { !it.isISOControl() }
        .trim()
        .take(120)
}
