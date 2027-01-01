package com.mcloudmusic.app

import android.content.Context
import android.os.Handler
import androidx.annotation.OptIn
import androidx.media3.common.util.UnstableApi
import androidx.media3.decoder.ffmpeg.FfmpegAudioRenderer
import androidx.media3.decoder.ffmpeg.FfmpegLibrary
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.Renderer
import androidx.media3.exoplayer.audio.AudioRendererEventListener
import androidx.media3.exoplayer.audio.AudioSink
import androidx.media3.exoplayer.mediacodec.MediaCodecSelector

/**
 * ExoPlayer renderer factory for QuarkMedia.
 *
 * The platform MediaCodec audio renderer is registered first and remains the
 * preferred path whenever the device has a hardware decoder. Jellyfin's Media3
 * FFmpeg extension is appended as a software fallback for common film audio
 * codecs that many phones lack: DTS/DTS-HD (dca), AC3, EAC3, TrueHD/MLP,
 * AAC, ALAC, FLAC and MP3. Without this fallback a typical multi-track MKV
 * (e.g. DTS-HD MA + Dolby Digital audio in a 4K movie) plays video silently
 * on devices without a DTS/AC3 decoder.
 */
@OptIn(UnstableApi::class)
internal class QuarkRenderersFactory(context: Context) : DefaultRenderersFactory(context) {
    override fun buildAudioRenderers(
        context: Context,
        extensionRendererMode: Int,
        mediaCodecSelector: MediaCodecSelector,
        enableDecoderFallback: Boolean,
        audioSink: AudioSink,
        eventHandler: Handler,
        eventListener: AudioRendererEventListener,
        out: ArrayList<Renderer>,
    ) {
        super.buildAudioRenderers(
            context,
            extensionRendererMode,
            mediaCodecSelector,
            enableDecoderFallback,
            audioSink,
            eventHandler,
            eventListener,
            out,
        )
        val ffmpegAvailable = runCatching { FfmpegLibrary.isAvailable() }.getOrDefault(false)
        if (ffmpegAvailable) {
            out.add(FfmpegAudioRenderer(eventHandler, eventListener, audioSink))
        }
    }
}
