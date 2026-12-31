package com.mcloudmusic.app

import android.content.ComponentName
import android.content.Context
import android.net.Uri
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.io.BufferedInputStream
import java.io.ByteArrayOutputStream
import java.io.InputStream
import java.io.OutputStream
import java.net.InetAddress
import java.net.ServerSocket
import java.net.Socket
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicReference
import kotlin.concurrent.thread
import kotlin.math.PI
import kotlin.math.sin

/**
 * Runs the real PlaybackService + MediaController + ExoPlayer against a
 * loopback HTTP WAV server. This isolates the Android playback stack from
 * the embedded tailnet so a failure here is definitely Media3/HTTP/audio.
 */
@RunWith(AndroidJUnit4::class)
class PlaybackServiceTest {
    @Test
    fun servicePlaysLoopbackHttpAudio() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val server = LoopbackWavServer()
        server.start()
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val controllerRef = AtomicReference<MediaController?>()
        val errorRef = AtomicReference<String?>()
        val started = CountDownLatch(1)

        try {
            val future = MediaController.Builder(
                context,
                SessionToken(context, ComponentName(context, PlaybackService::class.java)),
            ).buildAsync()
            val controller = future.get(15, TimeUnit.SECONDS)
            controllerRef.set(controller)
            val listener = object : Player.Listener {
                override fun onIsPlayingChanged(isPlaying: Boolean) {
                    if (isPlaying) started.countDown()
                }

                override fun onPlayerError(error: PlaybackException) {
                    errorRef.set("${error.errorCodeName}: ${error.message}")
                    started.countDown()
                }
            }
            instrumentation.runOnMainSync { controller.addListener(listener) }

            instrumentation.runOnMainSync {
                controller.setMediaItem(MediaItem.fromUri(Uri.parse(server.url)))
                controller.prepare()
                controller.play()
            }

            val reachedPlaying = started.await(15, TimeUnit.SECONDS)
            val stateRef = AtomicInteger()
            val playerErrorRef = AtomicReference<String?>()
            instrumentation.runOnMainSync {
                stateRef.set(controller.playbackState)
                playerErrorRef.set(controller.playerError?.message)
            }
            val state = stateRef.get()
            val playerError = playerErrorRef.get()
            if (!reachedPlaying) {
                throw AssertionError("playback did not start; state=$state; error=$playerError; server=${server.requests}")
            }
            assertNull("ExoPlayer reported an error: ${errorRef.get()}", errorRef.get())
            Thread.sleep(1200)
            val positionRef = AtomicInteger()
            val playingRef = AtomicBoolean()
            instrumentation.runOnMainSync {
                positionRef.set(controller.currentPosition.toInt())
                playingRef.set(controller.isPlaying)
            }
            val position = positionRef.get()
            assertTrue("expected playback position to advance, was $position", position > 0)
            assertTrue("expected isPlaying=true, state=$state", playingRef.get())
        } finally {
            instrumentation.runOnMainSync { controllerRef.get()?.release() }
            server.stop()
        }
    }
}

/** Minimal HTTP/1.1 server with Range support, serving a generated PCM WAV. */
private class LoopbackWavServer {
    private val wav = makeWav(seconds = 3)
    private val socket = ServerSocket(0, 16, InetAddress.getByName("127.0.0.1"))
    private var running = true
    val requests = mutableListOf<String>()
    val url: String get() = "http://127.0.0.1:${socket.localPort}/tone.wav"

    fun start() {
        thread(isDaemon = true, name = "loopback-wav-server") {
            while (running) {
                try {
                    val client = socket.accept()
                    thread(isDaemon = true) { handle(client) }
                } catch (_: Exception) {
                    if (!running) return@thread
                }
            }
        }
    }

    fun stop() {
        running = false
        runCatching { socket.close() }
    }

    private fun handle(client: Socket) {
        client.use { conn ->
            val input = BufferedInputStream(conn.getInputStream())
            val requestLine = readLine(input) ?: return
            val headers = mutableMapOf<String, String>()
            while (true) {
                val line = readLine(input) ?: break
                if (line.isEmpty()) break
                val index = line.indexOf(':')
                if (index > 0) headers[line.substring(0, index).trim().lowercase()] = line.substring(index + 1).trim()
            }
            synchronized(requests) { requests.add(requestLine) }
            val output = conn.getOutputStream()
            val range = headers["range"]
            if (range != null && range.startsWith("bytes=")) {
                val spec = range.removePrefix("bytes=").split("-", limit = 2)
                val start = spec.getOrNull(0)?.toIntOrNull()?.coerceIn(0, wav.size - 1) ?: 0
                val end = spec.getOrNull(1)?.toIntOrNull()?.coerceIn(start, wav.size - 1) ?: (wav.size - 1)
                val body = wav.copyOfRange(start, end + 1)
                val header = "HTTP/1.1 206 Partial Content\r\n" +
                    "Content-Type: audio/wav\r\n" +
                    "Accept-Ranges: bytes\r\n" +
                    "Content-Range: bytes $start-$end/${wav.size}\r\n" +
                    "Content-Length: ${body.size}\r\n" +
                    "Connection: close\r\n\r\n"
                output.write(header.toByteArray())
                output.write(body)
            } else {
                val header = "HTTP/1.1 200 OK\r\n" +
                    "Content-Type: audio/wav\r\n" +
                    "Accept-Ranges: bytes\r\n" +
                    "Content-Length: ${wav.size}\r\n" +
                    "Connection: close\r\n\r\n"
                output.write(header.toByteArray())
                output.write(wav)
            }
            output.flush()
        }
    }

    private fun readLine(input: InputStream): String? {
        val out = ByteArrayOutputStream()
        while (true) {
            val b = input.read()
            if (b < 0) return if (out.size() == 0) null else out.toString(Charsets.US_ASCII.name())
            if (b == '\n'.code) return out.toString(Charsets.US_ASCII.name()).trimEnd('\r')
            out.write(b)
        }
    }

    private fun makeWav(seconds: Int): ByteArray {
        val sampleRate = 22050
        val sampleCount = sampleRate * seconds
        val pcm = ByteArray(sampleCount * 2)
        val buffer = ByteBuffer.wrap(pcm).order(ByteOrder.LITTLE_ENDIAN)
        for (i in 0 until sampleCount) {
            val sample = (sin(2.0 * PI * 440.0 * i / sampleRate) * 6000).toInt().toShort()
            buffer.putShort(sample)
        }
        val out = ByteBuffer.allocate(44 + pcm.size).order(ByteOrder.LITTLE_ENDIAN)
        out.put("RIFF".toByteArray())
        out.putInt(36 + pcm.size)
        out.put("WAVE".toByteArray())
        out.put("fmt ".toByteArray())
        out.putInt(16)
        out.putShort(1.toShort())
        out.putShort(1.toShort())
        out.putInt(sampleRate)
        out.putInt(sampleRate * 2)
        out.putShort(2.toShort())
        out.putShort(16.toShort())
        out.put("data".toByteArray())
        out.putInt(pcm.size)
        out.put(pcm)
        return out.array()
    }
}
