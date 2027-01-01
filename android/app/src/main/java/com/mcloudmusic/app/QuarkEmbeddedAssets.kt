package com.mcloudmusic.app

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import java.io.File
import java.net.URLEncoder
import java.util.concurrent.ConcurrentHashMap

internal const val QUARK_TAG_COVER_PREFIX = "quark-tag-cover:"

/**
 * Resolves artwork, title/artist metadata and lyrics stored inside remote MP3
 * ID3 tags. The tag is fetched lazily with a small bounded Range request and
 * cached in memory; embedded cover bytes are cached under
 * `filesDir/quark-covers/tag-<hash>.img` and shared by all tracks in the same
 * folder/album. This makes U-disk style Quark folders (which usually contain
 * only "NNN.歌手 - 歌名.mp3" files and no cover.jpg/.lrc) show real artwork and
 * find lyrics with the correct title/artist.
 */
object QuarkEmbeddedAssets {
    private const val INITIAL_FETCH_BYTES = 160 * 1024
    private const val MAX_TAG_FETCH_BYTES = 4 * 1024 * 1024
    private const val COVER_DIR_NAME = "quark-covers"

    private val tagCache = ConcurrentHashMap<String, EmbeddedTags>()
    private val tagLocks = ConcurrentHashMap<String, Mutex>()
    private val coverLocks = ConcurrentHashMap<String, Mutex>()
    /** Limit concurrent file/download + Range prefix calls so a folder with
     *  thousands of songs does not trigger Quark API rate limiting while
     *  visible album cards/track rows load their covers. */
    private val fetchPermits = Semaphore(3)

    fun isMp3Path(path: String?): Boolean =
        path?.substringAfterLast('.', "")?.equals("mp3", ignoreCase = true) == true

    fun isMp3Suffix(suffix: String?): Boolean = suffix?.equals("mp3", ignoreCase = true) == true

    private fun coverDir(context: Context): File =
        File(context.filesDir, COVER_DIR_NAME).apply { mkdirs() }

    private fun coverFile(context: Context, albumKey: String): File =
        File(coverDir(context), "tag-${folderCacheKey(albumKey)}.img")

    private fun writeAtomic(target: File, bytes: ByteArray) {
        val dir = target.parentFile ?: return
        dir.mkdirs()
        val tmp = File(dir, "${target.name}.${System.nanoTime()}.tmp")
        tmp.writeBytes(bytes)
        if (!tmp.renameTo(target)) {
            target.writeBytes(bytes)
            tmp.delete()
        }
    }

    private fun encode(value: String): String = URLEncoder.encode(value, "UTF-8")

    /** A virtual artwork model resolved by [Artwork] through this cache. */
    fun embeddedCoverModel(song: Song): String? {
        if (!song.coverFid.isNullOrBlank()) return null
        if (!isMp3Suffix(song.suffix) && !isMp3Path(song.path)) return null
        val albumKey = song.albumId?.takeIf { it.isNotBlank() } ?: song.id
        return "$QUARK_TAG_COVER_PREFIX${encode(albumKey)}|${encode(song.id)}"
    }

    fun trackCoverModel(song: Song): String? =
        song.coverFid?.takeIf { it.isNotBlank() }?.let { QUARK_COVER_PREFIX + it }
            ?: embeddedCoverModel(song)

    fun albumCoverModel(album: QuarkAlbum): String? =
        album.coverFid?.takeIf { it.isNotBlank() }?.let { QUARK_COVER_PREFIX + it }
            ?: album.tracks.firstNotNullOfOrNull { embeddedCoverModel(it) }

    fun cachedAlbumCover(context: Context, albumKey: String): File? =
        coverFile(context, albumKey).takeIf { it.isFile && it.length() > 0L }

    suspend fun tags(context: Context, songId: String?): EmbeddedTags? {
        if (songId.isNullOrBlank()) return null
        tagCache[songId]?.let { return it }
        val cookie = QuarkRuntime.cookie
        if (cookie.isBlank()) return null
        val lock = tagLocks.getOrPut(songId) { Mutex() }
        return lock.withLock {
            tagCache[songId]?.let { return@withLock it }
            val result = withContext(Dispatchers.IO) {
                for (attempt in 0 until 3) {
                    val parsed = fetchPermits.withPermit {
                        runCatching {
                            var bytes = QuarkRuntime.client.fetchPrefix(cookie, songId, INITIAL_FETCH_BYTES)
                            val needed = Id3TagParser.requiredTagBytes(bytes)
                            if (needed != null && needed > bytes.size && needed <= MAX_TAG_FETCH_BYTES) {
                                bytes = QuarkRuntime.client.fetchPrefix(cookie, songId, needed)
                            }
                            Id3TagParser.parse(bytes)
                        }.getOrNull()
                    }
                    if (parsed != null) return@withContext parsed
                    // A transient rate-limit/timeout must not permanently hide
                    // the cover for this song; retry with a short backoff.
                    delay(350L * (attempt + 1))
                }
                null
            }
            if (result != null) tagCache[songId] = result
            result
        }
    }

    suspend fun albumCoverFile(context: Context, albumKey: String, songId: String): File? {
        cachedAlbumCover(context, albumKey)?.let { return it }
        val lock = coverLocks.getOrPut(albumKey) { Mutex() }
        return lock.withLock {
            cachedAlbumCover(context, albumKey)?.let { return@withLock it }
            val tags = tags(context, songId) ?: return@withLock null
            val bytes = tags.coverBytes ?: return@withLock null
            withContext(Dispatchers.IO) {
                runCatching {
                    val target = coverFile(context, albumKey)
                    writeAtomic(target, bytes)
                    target.takeIf { it.isFile && it.length() > 0L }
                }.getOrNull()
            }
        }
    }

    fun clear(context: Context) {
        tagCache.clear()
        tagLocks.clear()
        coverLocks.clear()
        runCatching {
            File(context.filesDir, COVER_DIR_NAME).listFiles()
                ?.filter { it.name.startsWith("tag-") }
                ?.forEach { it.delete() }
        }
    }
}
