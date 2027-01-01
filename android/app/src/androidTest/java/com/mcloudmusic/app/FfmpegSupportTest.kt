package com.mcloudmusic.app

import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.Format
import androidx.media3.common.MimeTypes
import androidx.media3.common.util.UnstableApi
import androidx.media3.decoder.ffmpeg.FfmpegAudioRenderer
import androidx.media3.decoder.ffmpeg.FfmpegLibrary
import androidx.media3.exoplayer.RendererCapabilities
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Verifies that the bundled FFmpeg audio fallback loads on the device and can
 * decode the audio codecs found in the 4K multi-audio MKV sample:
 * DTS / DTS-HD, AC3, EAC3 and TrueHD (plus common AAC/FLAC/MP3).
 */
@OptIn(UnstableApi::class)
@RunWith(AndroidJUnit4::class)
class FfmpegSupportTest {
    @Test
    fun ffmpegDecoderSupportsFilmAndCommonAudioCodecs() {
        assertTrue("FFmpeg native library must load", FfmpegLibrary.isAvailable())
        println("FFmpeg version: ${FfmpegLibrary.getVersion()}")
        val renderer = FfmpegAudioRenderer()
        val formats = listOf(
            "dts" to MimeTypes.AUDIO_DTS,
            "dts-hd" to MimeTypes.AUDIO_DTS_HD,
            "ac3" to MimeTypes.AUDIO_AC3,
            "eac3" to MimeTypes.AUDIO_E_AC3,
            "truehd" to MimeTypes.AUDIO_TRUEHD,
            "aac" to MimeTypes.AUDIO_AAC,
            "flac" to MimeTypes.AUDIO_FLAC,
            "mp3" to MimeTypes.AUDIO_MPEG,
        )
        for ((codecs, mime) in formats) {
            val format = Format.Builder()
                .setSampleMimeType(mime)
                .setCodecs(codecs)
                .build()
            val support = renderer.supportsFormat(format)
            println("FFmpeg support $mime ($codecs) => $support")
            assertEquals(
                "expected FORMAT_HANDLED for $codecs",
                C.FORMAT_HANDLED,
                RendererCapabilities.getFormatSupport(support),
            )
        }
    }
}
