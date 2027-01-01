package com.mcloudmusic.app

import android.net.Uri
import androidx.annotation.OptIn
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.DataSpec
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.datasource.HttpDataSource
import androidx.media3.datasource.TransferListener
import java.io.IOException

/**
 * Media3 DataSource factory for both library modes.
 *
 * Normal http(s) URLs (Navidrome via the BFF) pass through untouched. A
 * `quark:///<fid>` URL is resolved lazily on the ExoPlayer loader thread only
 * when that track is actually opened, so a 1,000-song queue costs zero Quark
 * link requests until songs are near playback. Cookie/Referer/UA headers are
 * attached to that request only; they are never default headers on the shared
 * client and never reach Navidrome, Coil or LRCLIB.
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
    override fun addTransferListener(transferListener: TransferListener) {
        delegate.addTransferListener(transferListener)
    }

    override fun open(dataSpec: DataSpec): Long {
        if (!"quark".equals(dataSpec.uri.scheme, ignoreCase = true)) {
            return delegate.open(dataSpec)
        }
        val fid = dataSpec.uri.pathSegments.lastOrNull { it.isNotBlank() }
            ?: dataSpec.uri.schemeSpecificPart.trim('/')
        if (fid.isBlank()) throw IOException("夸克曲目缺少文件标识")
        val cookie = QuarkRuntime.cookie
        if (cookie.isBlank()) throw IOException("夸克网盘未登录，请重新登录")

        val first = prepare(dataSpec, cookie, fid, force = false)
        return try {
            delegate.open(first)
        } catch (error: HttpDataSource.InvalidResponseCodeException) {
            if (error.responseCode !in RECOVERABLE_HTTP_CODES) throw error
            QuarkRuntime.client.invalidate(fid)
            val refreshed = prepare(dataSpec, cookie, fid, force = true)
            delegate.open(refreshed)
        }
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

    override fun read(buffer: ByteArray, offset: Int, length: Int): Int =
        delegate.read(buffer, offset, length)

    override fun getUri(): Uri? = delegate.uri

    override fun getResponseHeaders(): Map<String, List<String>> = delegate.responseHeaders

    override fun close() {
        delegate.close()
    }

    companion object {
        private val RECOVERABLE_HTTP_CODES = setOf(401, 403, 412)
    }
}
