package com.mcloudmusic.app

import org.json.JSONArray
import org.json.JSONObject
import java.util.Locale
import kotlin.math.abs

/** One file or folder returned by Quark Drive's file/sort endpoint. */
data class QuarkItem(
    val fid: String,
    val name: String,
    val isDir: Boolean,
    val size: Long = 0L,
    val formatType: String = "",
    val updatedAt: Long? = null,
    val videoWidth: Int = 0,
    val videoHeight: Int = 0,
    val videoRotation: Int = 0,
)

data class QuarkFolderPage(
    val items: List<QuarkItem>,
    val total: Long? = null,
)

data class QuarkFolderListing(
    val items: List<QuarkItem> = emptyList(),
    val complete: Boolean = true,
    val incompleteReason: String = "",
)

/** A scanned track, kept alongside the folder's own cover and lyric files. */
data class QuarkAlbum(
    val id: String,
    val name: String,
    val artist: String,
    val coverFid: String?,
    val tracks: List<Song>,
)

/** Local index of a Quark folder tree. Contains metadata only, never a cookie. */
data class QuarkIndex(
    val rootFid: String,
    val rootName: String,
    val scannedAt: Long,
    val complete: Boolean,
    val foldersScanned: Int,
    val failedFolders: Int,
    val tracks: List<Song>,
)

data class QuarkScanProgress(
    val foldersScanned: Int = 0,
    val foldersQueued: Int = 0,
    val tracks: Int = 0,
    val failedFolders: Int = 0,
    val currentFolder: String = "",
) {
    val fraction: Float
        get() = if (foldersQueued <= 0) 0f else (foldersScanned.toFloat() / foldersQueued.toFloat()).coerceIn(0f, 0.96f)
}

/** A real Quark QR login session: opaque polling token + content to encode. */
data class QuarkQrSession(
    val token: String,
    val qrContent: String,
)

/** Result of one poll against a QR login session. */
sealed interface QuarkQrPollResult {
    data object Waiting : QuarkQrPollResult
    data class Confirmed(val cookie: String) : QuarkQrPollResult
    data object Expired : QuarkQrPollResult
    data class Error(val message: String) : QuarkQrPollResult
}

open class QuarkException(message: String, cause: Throwable? = null) : Exception(message, cause)
class QuarkAuthException(message: String = "夸克网盘登录凭据已失效，请重新登录") : QuarkException(message)
class QuarkRateLimitException(message: String = "夸克网盘请求过于频繁，请稍候再试") : QuarkException(message)
class QuarkApiException(
    message: String,
    val apiStatus: Int? = null,
    val apiCode: Int? = null,
    cause: Throwable? = null,
) : QuarkException(message, cause)

private val QUARK_AUTH_STATUSES = setOf(400, 401, 403, 31001)
private val QUARK_AUTH_CODES = setOf(31001)
private val AUDIO_EXTENSIONS = setOf(
    "mp3", "flac", "m4a", "aac", "wav", "wave", "ogg", "oga", "opus", "wma",
    "ape", "alac", "aiff", "aif", "dsf", "dff", "mka", "mp4", "m4b", "mp2",
)
private val IMAGE_EXTENSIONS = setOf("jpg", "jpeg", "png", "webp", "bmp", "heic")
private val LYRIC_EXTENSIONS = setOf("lrc", "txt")
private val COVER_KEYS = listOf("download_url", "download_url_https", "downloadUrl", "url")

internal fun fileExtension(name: String): String =
    name.substringAfterLast('.', "").trim().lowercase(Locale.ROOT)

internal fun isAudioFile(name: String): Boolean = fileExtension(name) in AUDIO_EXTENSIONS
internal fun isImageFile(name: String): Boolean = fileExtension(name) in IMAGE_EXTENSIONS
internal fun isLyricFile(name: String): Boolean = fileExtension(name) in setOf("lrc")

internal fun titleFromFileName(name: String): String {
    val base = name.substringBeforeLast('.', name).trim()
    val withoutTrackNumber = base.replaceFirst(Regex("""^\d{1,3}\s*[.．、\-_]\s*"""), "").trim()
    return withoutTrackNumber.ifEmpty { base.ifEmpty { name.trim().ifEmpty { "未命名歌曲" } } }
}

internal fun formatFileSize(bytes: Long): String = when {
    bytes <= 0L -> ""
    bytes >= 1024L * 1024L * 1024L -> String.format(Locale.US, "%.1f GB", bytes / (1024.0 * 1024.0 * 1024.0))
    bytes >= 1024L * 1024L -> String.format(Locale.US, "%.1f MB", bytes / (1024.0 * 1024.0))
    bytes >= 1024L -> String.format(Locale.US, "%.0f KB", bytes / 1024.0)
    else -> "$bytes B"
}

private fun JSONObject.optText(key: String): String {
    if (!has(key) || isNull(key)) return ""
    val value = opt(key) ?: return ""
    return when (value) {
        is String -> value.trim()
        is JSONObject, is JSONArray -> ""
        else -> value.toString().trim()
    }
}

private fun JSONObject.optLongValue(vararg keys: String): Long {
    for (key in keys) {
        if (!has(key) || isNull(key)) continue
        val raw = opt(key)?.toString()?.trim() ?: continue
        raw.toLongOrNull()?.let { return it }
        raw.toDoubleOrNull()?.let { return it.toLong() }
    }
    return 0L
}

private fun JSONObject.optBooleanValue(key: String): Boolean {
    if (!has(key) || isNull(key)) return false
    return when (val value = opt(key)) {
        is Boolean -> value
        is Number -> value.toInt() != 0
        is String -> value.equals("true", true) || value == "1"
        else -> false
    }
}

/**
 * Folder detection is deliberately more forgiving than Tingyu v0.1.3's
 * `file_type == 0`: Quark has returned both numeric and string file types,
 * and some responses carry `dir: true` or `format_type: "dir"` instead.
 * Names are never inspected or filtered by character set.
 */
internal fun isQuarkDirectory(item: JSONObject): Boolean {
    val fileType = item.optText("file_type").lowercase(Locale.ROOT)
    val formatType = item.optText("format_type").lowercase(Locale.ROOT)
    return fileType == "0" || fileType == "dir" || fileType == "folder" ||
        formatType == "dir" || formatType == "folder" ||
        item.optBooleanValue("dir") || item.optBooleanValue("is_dir")
}

internal fun parseQuarkItem(item: JSONObject): QuarkItem? {
    val fid = item.optText("fid").ifEmpty { item.optText("file_id").ifEmpty { item.optText("fileId") } }
    val name = item.optText("file_name").ifEmpty { item.optText("filename").ifEmpty { item.optText("name") } }
    if (fid.isEmpty() || name.isEmpty()) return null
    val isDir = isQuarkDirectory(item)
    val format = item.optText("format_type").ifEmpty { if (isDir) "dir" else "file" }
    val updatedAt = item.optLongValue("updated_at", "last_update_at").takeIf { it > 0 }
    val rawVideoRotation = item.optLongValue("video_rotate", "rotate").toInt()
    return QuarkItem(
        fid = fid,
        name = name,
        isDir = isDir,
        size = item.optLongValue("size"),
        formatType = format,
        updatedAt = updatedAt,
        videoWidth = item.optLongValue("video_width", "width").coerceIn(0L, Int.MAX_VALUE.toLong()).toInt(),
        videoHeight = item.optLongValue("video_height", "height").coerceIn(0L, Int.MAX_VALUE.toLong()).toInt(),
        videoRotation = if (rawVideoRotation == -1) 0 else rawVideoRotation,
    )
}

internal fun checkQuarkStatus(root: JSONObject) {
    val status = root.optInt("status", -1)
    val code = root.optInt("code", 0)
    val message = root.optText("message").ifEmpty { root.optText("msg") }
    if (status in QUARK_AUTH_STATUSES || code in QUARK_AUTH_CODES || message.lowercase(Locale.ROOT).contains("login")) {
        throw QuarkAuthException()
    }
    if (status == 429 || code == 429) throw QuarkRateLimitException()
    if (status != 200) {
        throw QuarkApiException(message.ifBlank { "夸克接口返回 status $status" }, status, code)
    }
}

/** Parses one page of `GET /1/clouddrive/file/sort`. Pure JVM-testable. */
internal fun parseQuarkFolderPage(raw: String): QuarkFolderPage {
    val root = try {
        JSONObject(raw)
    } catch (error: Exception) {
        throw QuarkApiException("夸克返回了无法解析的目录内容", cause = error)
    }
    checkQuarkStatus(root)
    val data = root.optJSONObject("data")
        ?: throw QuarkApiException("夸克返回的目录缺少 data")
    val list = data.optJSONArray("list")
        ?: throw QuarkApiException("夸克返回的目录缺少 list")
    val items = buildList {
        for (index in 0 until list.length()) {
            val obj = list.optJSONObject(index) ?: continue
            parseQuarkItem(obj)?.let { add(it) }
        }
    }
    val total = if (data.has("total") && !data.isNull("total")) {
        data.opt("total")?.toString()?.trim()?.toLongOrNull()
    } else null
    return QuarkFolderPage(items = items, total = total)
}

private fun firstDownloadUrlFromObject(obj: JSONObject): String? {
    for (key in COVER_KEYS) {
        val value = obj.optText(key)
        if (value.startsWith("http://", true) || value.startsWith("https://", true)) return value
    }
    val list = obj.optJSONArray("list") ?: return null
    for (index in 0 until list.length()) {
        val entry = list.optJSONObject(index) ?: continue
        firstDownloadUrlFromObject(entry)?.let { return it }
    }
    return null
}

/** Extracts `download_url` from the several shapes Quark has returned. */
internal fun extractQuarkDownloadUrl(raw: String): String? {
    val root = try {
        JSONObject(raw)
    } catch (error: Exception) {
        throw QuarkApiException("夸克返回了无法解析的直链响应", cause = error)
    }
    checkQuarkStatus(root)
    return when (val data = root.opt("data")) {
        is JSONObject -> firstDownloadUrlFromObject(data)
        is JSONArray -> firstDownloadUrlFromArray(data)
        else -> null
    }
}

private fun firstDownloadUrlFromArray(array: JSONArray): String? {
    for (index in 0 until array.length()) {
        val entry = array.optJSONObject(index) ?: continue
        firstDownloadUrlFromObject(entry)?.let { return it }
    }
    return null
}

internal fun QuarkIndex.albums(): List<QuarkAlbum> {
    val grouped = LinkedHashMap<String, MutableList<Song>>()
    val meta = HashMap<String, Pair<String, String?>>()
    for (track in tracks) {
        val key = track.albumId?.takeIf { it.isNotBlank() } ?: "${track.artist}\u0000${track.album}"
        grouped.getOrPut(key) { mutableListOf() }.add(track)
        meta.getOrPut(key) { track.album to track.coverFid }
    }
    return grouped.map { (key, songs) ->
        val (album, cover) = meta.getValue(key)
        QuarkAlbum(
            id = key,
            name = album.ifBlank { "未知专辑" },
            artist = songs.firstOrNull()?.artist?.ifBlank { "未知艺术家" } ?: "未知艺术家",
            coverFid = cover ?: songs.firstNotNullOfOrNull { it.coverFid },
            tracks = songs,
        )
    }.sortedWith(
        compareByDescending<QuarkAlbum> { it.coverFid != null }
            .thenByDescending { it.tracks.size }
            .thenBy { it.name },
    )
}

internal fun filterQuarkFolders(items: List<QuarkItem>, query: String): List<QuarkItem> {
    val needle = query.trim()
    return items.filter { it.isDir && (needle.isEmpty() || it.name.contains(needle, ignoreCase = true)) }
}

/**
 * Builds one track from a file that lives in [folder]. If the same folder has
 * a matching `.lrc` (or any `.lrc`) and an image such as `cover.jpg`, they are
 * attached as first-class metadata instead of depending on online enrichment.
 */
internal fun buildQuarkTracks(
    folderFid: String,
    folderName: String,
    folderPath: List<String>,
    rootName: String,
    audioFiles: List<QuarkItem>,
    imageFiles: List<QuarkItem>,
    lyricFiles: List<QuarkItem>,
): List<Song> {
    if (audioFiles.isEmpty()) return emptyList()
    val cover = imageFiles.sortedWith(
        compareBy<QuarkItem> { item ->
            val base = titleFromFileName(item.name).lowercase(Locale.ROOT)
            when (base) {
                "cover", "folder", "front", "album" -> 0
                else -> 1
            }
        }.thenBy { it.name },
    ).firstOrNull()
    val artist = when {
        folderPath.size >= 2 -> folderPath.first()
        folderPath.size == 1 -> folderPath.last()
        else -> "未知艺术家"
    }
    val album = when {
        folderPath.size >= 2 -> folderPath.last()
        folderPath.size == 1 -> folderPath.last()
        else -> rootName.ifBlank { folderName }.ifBlank { "未知专辑" }
    }
    return audioFiles.map { audio ->
        val baseName = audio.name.substringBeforeLast('.', audio.name)
        val lyric = lyricFiles.firstOrNull {
            it.name.substringBeforeLast('.', it.name).equals(baseName, ignoreCase = true)
        } ?: lyricFiles.firstOrNull()
        val extension = fileExtension(audio.name)
        // Compilation folders often contain "NNN.歌手 - 歌名.mp3" with no
        // per-artist subfolders. Prefer the filename's artist/title split so
        // lyrics lookup and the UI do not treat the whole filename as a title.
        val parsedName = splitArtistAndTitle(audio.name)
        Song(
            id = audio.fid,
            title = parsedName?.second ?: titleFromFileName(audio.name),
            artist = parsedName?.first?.takeIf { it.isNotBlank() } ?: artist,
            album = album,
            coverArt = null,
            duration = 0,
            suffix = extension.ifBlank { null },
            bitRate = null,
            source = SOURCE_QUARK,
            albumId = folderFid,
            coverFid = cover?.fid,
            lyricsFid = lyric?.fid,
            sizeBytes = audio.size,
            path = (folderPath + audio.name).joinToString("/"),
        )
    }
}

fun QuarkIndex.toJson(): String {
    val root = JSONObject()
    root.put("version", 1)
    root.put("rootFid", rootFid)
    root.put("rootName", rootName)
    root.put("scannedAt", scannedAt)
    root.put("complete", complete)
    root.put("foldersScanned", foldersScanned)
    root.put("failedFolders", failedFolders)
    val array = JSONArray()
    for (track in tracks) {
        array.put(
            JSONObject()
                .put("id", track.id)
                .put("title", track.title)
                .put("artist", track.artist)
                .put("album", track.album)
                .put("albumId", track.albumId ?: "")
                .put("coverFid", track.coverFid ?: "")
                .put("lyricsFid", track.lyricsFid ?: "")
                .put("suffix", track.suffix ?: "")
                .put("sizeBytes", track.sizeBytes)
                .put("path", track.path ?: ""),
        )
    }
    root.put("tracks", array)
    return root.toString()
}

fun parseQuarkIndex(raw: String): QuarkIndex? = try {
    val root = JSONObject(raw)
    val array = root.optJSONArray("tracks") ?: JSONArray()
    val tracks = buildList {
        for (index in 0 until array.length()) {
            val item = array.optJSONObject(index) ?: continue
            val id = item.optString("id").trim()
            if (id.isEmpty()) continue
            val path = item.optString("path").takeIf { it.isNotBlank() }
            val titleFromPath = path?.substringAfterLast('/')?.takeIf { it.isNotBlank() }?.let { titleFromFileName(it) }
            add(
                Song(
                    id = id,
                    title = titleFromPath ?: item.optString("title", "未命名歌曲").ifBlank { "未命名歌曲" },
                    artist = item.optString("artist", "未知艺术家").ifBlank { "未知艺术家" },
                    album = item.optString("album", "未知专辑").ifBlank { "未知专辑" },
                    coverArt = null,
                    duration = 0,
                    suffix = item.optString("suffix").takeIf { it.isNotBlank() },
                    bitRate = null,
                    source = SOURCE_QUARK,
                    albumId = item.optString("albumId").takeIf { it.isNotBlank() },
                    coverFid = item.optString("coverFid").takeIf { it.isNotBlank() },
                    lyricsFid = item.optString("lyricsFid").takeIf { it.isNotBlank() },
                    sizeBytes = item.optLong("sizeBytes", 0L),
                    path = path,
                ),
            )
        }
    }
    QuarkIndex(
        rootFid = root.optString("rootFid"),
        rootName = root.optString("rootName"),
        scannedAt = root.optLong("scannedAt", 0L),
        complete = root.optBoolean("complete", true),
        foldersScanned = root.optInt("foldersScanned", 0),
        failedFolders = root.optInt("failedFolders", 0),
        tracks = tracks,
    )
} catch (_: Exception) {
    null
}

/** Lightweight title/artist normalisation shared by fallback lyric matching. */
internal fun normalizeForMatch(value: String): String =
    value.lowercase(Locale.ROOT).filter { it.isLetterOrDigit() }

internal fun lyricCandidateScore(
    wantedTitle: String,
    wantedArtist: String,
    wantedDurationSec: Int,
    candidateTitle: String,
    candidateArtist: String,
    candidateDurationSec: Int,
): Int {
    val title = normalizeForMatch(wantedTitle)
    val artist = normalizeForMatch(wantedArtist)
    var score = 0
    if (title.isNotEmpty() && normalizeForMatch(candidateTitle) == title) score += 6
    if (artist.isNotEmpty()) {
        val candidate = normalizeForMatch(candidateArtist)
        if (candidate == artist) score += 4
        else if (candidate.contains(artist) || artist.contains(candidate)) score += 2
    }
    if (wantedDurationSec > 0 && candidateDurationSec > 0 && abs(wantedDurationSec - candidateDurationSec) <= 3) score += 2
    return score
}
