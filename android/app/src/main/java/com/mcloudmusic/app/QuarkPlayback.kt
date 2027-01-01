package com.mcloudmusic.app

import android.net.Uri
import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.DataSpec
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.datasource.HttpDataSource
import androidx.media3.datasource.TransferListener
import java.io.IOException

/**
 * Media3 DataSource factory for Quark-backed playback.
 *
 * A `quark:///<fid>` URL is resolved lazily on the ExoPlayer loader thread only
 * when that track is actually opened, so a 1,000-song queue costs zero Quark
 * link requests until songs are near playback. Cookie/Referer/UA headers are
 * attached to that request only; they are never default headers on the shared
 * client and never reach images or LRCLIB.
 *
 * Quark's CDN throttles open-ended `Range` requests to about 0.1 MB/s but
 * serves finite `Range: bytes=N-M` windows at full speed (the download API
 * even exposes a ~20 MB `range_size`). Media3 normally asks for `bytes=N-` on
 * progressive MP4 files, so [QuarkDataSource] transparently re-issues the
 * stream as bounded [QuarkRangePlanner.DEFAULT_CHUNK_BYTES] windows and stitches
 * them together for the player. Seeking simply opens the window containing the
 * requested position.
 */
@OptIn(UnstableApi::class)
class QuarkPlaybackFactory : DataSource.Factory {
    private val upstream: DefaultHttpDataSource.Factory = DefaultHttpDataSource.Factory()
        .setConnectTimeoutMs(15_000)
        .setReadTimeoutMs(40_000)
        .setAllowCrossProtocolRedirects(true)

    override fun createDataSource(): DataSource = QuarkDataSource(upstream.createDataSource())
}

@OptIn(UnstableApi::class)
private class QuarkDataSource(private val delegate: DataSource) : DataSource {
    private var baseSpec: DataSpec? = null
    private var fid: String = ""
    private var cookie: String = ""
    private var chunked: Boolean = false
    private var opened: Boolean = false
    private var nextPosition: Long = 0L
    private var remainingInRequest: Long = 0L
    private var remainingInChunk: Long = 0L
    private var chunkBytesRead: Long = 0L
    private var resourceLength: Long = C.LENGTH_UNSET.toLong()

    override fun addTransferListener(transferListener: TransferListener) {
        delegate.addTransferListener(transferListener)
    }

    override fun open(dataSpec: DataSpec): Long {
        if (!"quark".equals(dataSpec.uri.scheme, ignoreCase = true)) {
            chunked = false
            opened = false
            return delegate.open(dataSpec)
        }
        val fid = dataSpec.uri.pathSegments.lastOrNull { it.isNotBlank() }
            ?: dataSpec.uri.schemeSpecificPart.trim('/')
        if (fid.isBlank()) throw IOException("夸克曲目缺少文件标识")
        val cookie = QuarkRuntime.cookie
        if (cookie.isBlank()) throw IOException("夸克网盘未登录，请重新登录")
        val requestedLength = dataSpec.length
        val remaining = if (requestedLength == C.LENGTH_UNSET.toLong() || requestedLength < 0L) {
            Long.MAX_VALUE
        } else {
            requestedLength
        }

        baseSpec = dataSpec
        this.fid = fid
        this.cookie = cookie
        chunked = true
        opened = false
        nextPosition = dataSpec.position
        remainingInRequest = remaining
        remainingInChunk = 0L
        chunkBytesRead = 0L
        resourceLength = C.LENGTH_UNSET.toLong()
        try {
            openChunk(forceRefresh = false, allowEof = false)
            opened = true
        } catch (error: Throwable) {
            resetState()
            throw error
        }
        return if (remaining == Long.MAX_VALUE) {
            // MP3 files without a Xing/VBRI duration header need the total
            // resource length so Media3 can estimate duration from bitrate.
            // A bounded response carries it in Content-Range: bytes a-b/total.
            if (resourceLength > 0L && dataSpec.position in 0L..resourceLength) {
                resourceLength - dataSpec.position
            } else {
                C.LENGTH_UNSET.toLong()
            }
        } else {
            remaining
        }
    }

    /**
     * Opens one finite Range window. A stale link is refreshed once on
     * 401/403/412; 416 is only treated as EOF when advancing to a later window
     * (the initial open still reports it to the caller).
     */
    private fun openChunk(forceRefresh: Boolean, allowEof: Boolean) {
        val spec = baseSpec ?: throw IOException("夸克视频缺少请求信息")
        val chunkLength = QuarkRangePlanner.chunkLength(nextPosition, remainingInRequest)
        if (chunkLength <= 0L) {
            remainingInChunk = 0L
            return
        }
        val chunkSpec = spec.buildUpon()
            .setPosition(nextPosition)
            .setLength(chunkLength)
            .build()
        var force = forceRefresh
        for (attempt in 0 until 2) {
            val prepared = prepare(chunkSpec, cookie, fid, force)
            try {
                delegate.open(prepared)
                val contentRange = delegate.responseHeaders.entries
                    .firstOrNull { it.key.equals("Content-Range", ignoreCase = true) }
                    ?.value?.firstOrNull()
                parseContentRangeTotal(contentRange)?.let { resourceLength = it }
                remainingInChunk = chunkLength
                chunkBytesRead = 0L
                return
            } catch (error: HttpDataSource.InvalidResponseCodeException) {
                if (allowEof && error.responseCode == 416) {
                    remainingInChunk = 0L
                    remainingInRequest = 0L
                    return
                }
                if (error.responseCode !in RECOVERABLE_HTTP_CODES || force) throw error
                QuarkRuntime.client.invalidate(fid)
                force = true
            }
        }
        throw IOException("夸克资源直链刷新失败")
    }

    private fun prepare(dataSpec: DataSpec, cookie: String, fid: String, force: Boolean): DataSpec {
        val (direct, effectiveCookie) = try {
            QuarkRuntime.client.getDownloadUrlAndCookie(cookie, fid, force)
        } catch (error: QuarkAuthException) {
            throw IOException(error.message ?: "夸克网盘登录凭据已失效", error)
        } catch (error: QuarkException) {
            throw IOException(error.message ?: "夸克直链解析失败", error)
        }
        // Quark rotates __puus on the download response; the CDN checks the
        // rotated cookie together with the freshly minted link (otherwise 412).
        val headers = QuarkClient.playbackHeaders(effectiveCookie)
        return dataSpec.buildUpon()
            .setUri(Uri.parse(direct))
            .build()
            .withRequestHeaders(headers)
    }

    override fun read(buffer: ByteArray, offset: Int, length: Int): Int {
        if (!chunked) return delegate.read(buffer, offset, length)
        if (!opened) return C.RESULT_END_OF_INPUT
        if (length == 0) return 0
        while (true) {
            if (remainingInChunk <= 0L) {
                if (remainingInRequest <= 0L) {
                    opened = false
                    return C.RESULT_END_OF_INPUT
                }
                closeDelegateQuietly()
                openChunk(forceRefresh = false, allowEof = true)
                if (remainingInChunk <= 0L) {
                    opened = false
                    return C.RESULT_END_OF_INPUT
                }
            }
            val toRead = minOf(length.toLong(), remainingInChunk).toInt().coerceAtLeast(1)
            val read = delegate.read(buffer, offset, toRead)
            if (read > 0) {
                chunkBytesRead += read
                remainingInChunk -= read
                if (remainingInRequest != Long.MAX_VALUE) remainingInRequest -= read
                nextPosition += read
                return read
            }
            if (read == C.RESULT_END_OF_INPUT) {
                if (remainingInChunk <= 0L) continue
                if (chunkBytesRead <= 0L) {
                    // The server closed this window without sending a byte: the
                    // file ended or this window is genuinely empty.
                    opened = false
                    return C.RESULT_END_OF_INPUT
                }
                // A premature end of one window: resume at the next unread byte
                // with a fresh finite request. If that was the real EOF the next
                // window answers 416 and we finish cleanly.
                remainingInChunk = 0L
                closeDelegateQuietly()
                continue
            }
            return read
        }
    }

    private fun closeDelegateQuietly() {
        try {
            delegate.close()
        } catch (_: IOException) {
            // The next open reconnects regardless; a close failure is harmless.
        }
    }

    override fun getUri(): Uri? = delegate.uri

    override fun getResponseHeaders(): Map<String, List<String>> = delegate.responseHeaders

    override fun close() {
        resetState()
        delegate.close()
    }

    private fun resetState() {
        chunked = false
        opened = false
        baseSpec = null
        remainingInChunk = 0L
        remainingInRequest = 0L
        chunkBytesRead = 0L
    }

    companion object {
        private val RECOVERABLE_HTTP_CODES = setOf(401, 403, 412)
    }
}
