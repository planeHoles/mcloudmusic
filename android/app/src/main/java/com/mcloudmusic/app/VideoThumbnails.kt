package com.mcloudmusic.app

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import java.io.File

/**
 * Local cache for Quark's server-generated video poster frames.
 *
 * The frame comes from Quark's `file/video/preview` endpoint (640×360 WebP or
 * PNG), so showing a cover in the library never downloads the full video.
 * Only visible cards request a poster, and successful responses are written to
 * `filesDir/quark-video-posters/` for instant reuse on the next launch.
 */
object VideoThumbnails {
    private const val DIR_NAME = "quark-video-posters"
    private const val MAX_POSTER_BYTES = 4 * 1024 * 1024

    private val permits = Semaphore(3)

    private fun dir(context: Context): File = File(context.filesDir, DIR_NAME).apply { mkdirs() }

    private fun fileFor(context: Context, videoId: String): File =
        File(dir(context), "${folderCacheKey(videoId)}.img")

    fun cachedFile(context: Context, videoId: String): File? =
        fileFor(context, videoId).takeIf { it.isFile && it.length() > 0L }

    suspend fun posterFile(context: Context, videoId: String): File? = withContext(Dispatchers.IO) {
        val cache = fileFor(context, videoId)
        if (cache.isFile && cache.length() > 0L) return@withContext cache
        val cookie = QuarkRuntime.cookie
        if (cookie.isBlank()) return@withContext null
        val bytes = permits.withPermit {
            runCatching { QuarkRuntime.client.fetchVideoPoster(cookie, videoId) }.getOrNull()
        } ?: return@withContext null
        if (bytes.isEmpty() || bytes.size > MAX_POSTER_BYTES) return@withContext null
        try {
            dir(context)
            val tmp = File(cache.parentFile, "${cache.name}.${System.nanoTime()}.tmp")
            tmp.writeBytes(bytes)
            if (!tmp.renameTo(cache)) {
                cache.writeBytes(bytes)
                tmp.delete()
            }
            cache.takeIf { it.isFile && it.length() > 0L }
        } catch (_: Throwable) {
            null
        }
    }

    fun clear(context: Context) {
        runCatching {
            File(context.filesDir, DIR_NAME).listFiles()?.forEach { it.delete() }
        }
    }

    fun remove(context: Context, videoId: String) {
        runCatching { fileFor(context, videoId).delete() }
    }
}
