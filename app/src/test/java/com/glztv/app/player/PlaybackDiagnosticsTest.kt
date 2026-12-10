package com.glztv.app.player

import java.net.SocketTimeoutException
import androidx.media3.common.MimeTypes
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test

class PlaybackDiagnosticsTest {
    @Test fun recognizesHlsEvenWhenTheUrlOrServerCannotExposeAUsefulExtension() {
        assertEquals(
            MimeTypes.APPLICATION_M3U8,
            PlaybackErrorCategorizer.mediaMimeType("https://example.com/movie.m3u8?token=abc")
        )
        assertEquals(
            MimeTypes.APPLICATION_M3U8,
            PlaybackErrorCategorizer.mediaMimeType("https://example.com/playback?id=42", forceHls = true)
        )
        assertEquals(null, PlaybackErrorCategorizer.mediaMimeType("https://example.com/video.mp4"))
        assertEquals(null, PlaybackErrorCategorizer.mediaMimeType("https://dl.glztech.com/movies/sample.mp4", forceHls = true))
        assertEquals(null, PlaybackErrorCategorizer.mediaMimeType("https://dl.glztech.com/bppr2026?dl=1", forceHls = true))
        assertEquals(null, PlaybackErrorCategorizer.mimeTypeFromContentType("video/mp4"))
        assertEquals(MimeTypes.APPLICATION_M3U8, PlaybackErrorCategorizer.mimeTypeFromContentType("application/vnd.apple.mpegurl; charset=utf-8"))
    }

    @Test fun categorizesTimeouts() {
        assertEquals(PlaybackErrorCategory.TIMEOUT, PlaybackErrorCategorizer.categorize(SocketTimeoutException()))
    }

    @Test fun categorizesHttpFailures() {
        assertEquals(PlaybackErrorCategory.HTTP_401, PlaybackErrorCategorizer.httpCategory(401))
        assertEquals(PlaybackErrorCategory.HTTP_403, PlaybackErrorCategorizer.httpCategory(403))
        assertEquals(PlaybackErrorCategory.HTTP_404, PlaybackErrorCategorizer.httpCategory(404))
        assertEquals(PlaybackErrorCategory.HTTP_5XX, PlaybackErrorCategorizer.httpCategory(503))
    }

    @Test fun sanitizesDiagnosticReport() {
        val report = PlaybackErrorCategorizer.sanitizedReport(
            PlaybackErrorCategory.NETWORK_ERROR,
            "News https://example.com/live?token=secret authorization=hidden",
            42
        )
        assertFalse(report.contains("example.com"))
        assertFalse(report.contains("secret"))
        assertFalse(report.contains("hidden"))
        assertEquals("NETWORK_ERROR|42|News", report)
    }

    @Test fun detectsSoftwareDecodersAndWarnsOnSoftwareAv1() {
        val swAv1 = PlaybackDiagnostics(
            channelName = "Reflejos de mi Pais",
            protocol = "MP4",
            resolution = "1920 × 1080",
            videoCodec = "av01.0.14M.08",
            audioCodec = "mp4a.40.2",
            bitrate = 1_560_000,
            bufferDurationMs = 24_000,
            droppedFrames = 42,
            networkTransport = "Wi-Fi",
            playbackState = "Ready",
            lastError = null,
            videoDecoder = "c2.android.av1.decoder"
        )
        assertEquals(true, swAv1.isSoftwareVideoDecoder())
        assertEquals(true, swAv1.decoderWarning()?.contains("H.264") == true)

        val hwAvc = swAv1.copy(videoCodec = "avc1.640029", videoDecoder = "OMX.amlogic.avc.decoder.awesome")
        assertFalse(hwAvc.isSoftwareVideoDecoder())
        assertEquals(null, hwAvc.decoderWarning())
    }
}
