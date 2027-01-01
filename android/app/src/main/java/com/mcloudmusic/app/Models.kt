package com.mcloudmusic.app

import org.json.JSONArray
import org.json.JSONObject

const val SOURCE_NAVIDROME = "navidrome"
const val SOURCE_QUARK = "quark"

data class Song(
    val id: String,
    val title: String,
    val artist: String,
    val album: String,
    val coverArt: String?,
    val duration: Int,
    val suffix: String?,
    val bitRate: Int?,
    val source: String = SOURCE_NAVIDROME,
    /** Album grouping key; for Quark this is the album folder's FID. */
    val albumId: String? = null,
    /** FID of the folder-local cover image on Quark Drive. */
    val coverFid: String? = null,
    /** FID of the folder-local `.lrc` file on Quark Drive. */
    val lyricsFid: String? = null,
    val sizeBytes: Long = 0L,
    val path: String? = null,
)

data class Album(
    val id: String,
    val name: String,
    val artist: String,
    val coverArt: String?,
    val songCount: Int,
)

data class Artist(
    val id: String,
    val name: String,
    val coverArt: String?,
    val albumCount: Int,
)

data class HomeData(
    val featuredAlbum: Album?,
    val featuredSongs: List<Song>,
    val randomTracks: List<Song>,
    val recent: List<Album>,
    val artists: List<Artist>,
)

data class SearchData(
    val songs: List<Song>,
    val albums: List<Album>,
    val artists: List<Artist>,
)

data class AlbumPayload(
    val album: Album,
    val songs: List<Song>,
)

data class LyricLine(
    val startMs: Long?,
    val text: String,
)

data class LyricsData(
    val synced: Boolean,
    val lines: List<LyricLine>,
    val source: String,
)

data class HealthData(
    val ok: Boolean,
    val navidromeOk: Boolean,
    val navidromeVersion: String?,
    val tailscaleState: String?,
    val songs: Int,
    val albums: Int,
    val artists: Int,
)

data class TailnetStatus(
    val state: String = "stopped",
    val proxyAddress: String = "",
    val target: String = "",
    val nodeIP: String = "",
    val hostname: String = "",
    val activeConnections: Int = 0,
    val error: String = "",
    val authUrl: String = "",
    val lastDialError: String = "",
)

fun parseTailnetStatus(raw: String): TailnetStatus = try {
    val json = JSONObject(raw)
    TailnetStatus(
        state = json.optString("state", "stopped"),
        proxyAddress = json.optString("proxyAddress", ""),
        target = json.optString("target", ""),
        nodeIP = json.optString("nodeIP", ""),
        hostname = json.optString("hostname", ""),
        activeConnections = json.optInt("activeConnections", 0),
        error = json.optString("error", ""),
        authUrl = json.optString("authUrl", ""),
        lastDialError = json.optString("lastDialError", ""),
    )
} catch (_: Exception) {
    TailnetStatus()
}

private fun JSONObject.nullableString(key: String): String? =
    if (isNull(key)) null else optString(key).takeIf { it.isNotBlank() }

private fun JSONObject.optIntOrNull(key: String): Int? =
    if (has(key) && !isNull(key)) optInt(key) else null

fun parseSong(json: JSONObject): Song = Song(
    id = json.optString("id"),
    title = json.optString("title", "未命名歌曲"),
    artist = json.optString("artist", "未知艺术家"),
    album = json.optString("album", "未知专辑"),
    coverArt = json.nullableString("coverArt"),
    duration = json.optInt("duration", 0),
    suffix = json.nullableString("suffix"),
    bitRate = json.optIntOrNull("bitRate"),
    source = SOURCE_NAVIDROME,
)

fun parseAlbum(json: JSONObject): Album = Album(
    id = json.optString("id"),
    name = json.optString("name", "未命名专辑"),
    artist = json.optString("artist", "未知艺术家"),
    coverArt = json.nullableString("coverArt"),
    songCount = json.optInt("songCount", 0),
)

fun parseArtist(json: JSONObject): Artist = Artist(
    id = json.optString("id"),
    name = json.optString("name", "未知艺术家"),
    coverArt = json.nullableString("coverArt"),
    albumCount = json.optInt("albumCount", 0),
)

private fun JSONArray?.songs(): List<Song> {
    if (this == null) return emptyList()
    return buildList {
        for (index in 0 until length()) {
            optJSONObject(index)?.let { add(parseSong(it)) }
        }
    }
}

private fun JSONArray?.albums(): List<Album> {
    if (this == null) return emptyList()
    return buildList {
        for (index in 0 until length()) {
            optJSONObject(index)?.let { add(parseAlbum(it)) }
        }
    }
}

private fun JSONArray?.artists(): List<Artist> {
    if (this == null) return emptyList()
    return buildList {
        for (index in 0 until length()) {
            optJSONObject(index)?.let { add(parseArtist(it)) }
        }
    }
}

fun parseHome(raw: String): HomeData {
    val root = JSONObject(raw)
    val featured = root.optJSONObject("featured")
    return HomeData(
        featuredAlbum = featured?.optJSONObject("album")?.let { parseAlbum(it) },
        featuredSongs = featured?.optJSONArray("songs").songs(),
        randomTracks = root.optJSONArray("randomTracks").songs(),
        recent = root.optJSONArray("recent").albums(),
        artists = root.optJSONArray("artists").artists(),
    )
}

fun parseSearch(raw: String): SearchData {
    val root = JSONObject(raw)
    return SearchData(
        songs = root.optJSONArray("songs").songs(),
        albums = root.optJSONArray("albums").albums(),
        artists = root.optJSONArray("artists").artists(),
    )
}

fun parseHealth(raw: String): HealthData {
    val root = JSONObject(raw)
    val navidrome = root.optJSONObject("navidrome")
    val tailscale = root.optJSONObject("tailscale")
    val library = root.optJSONObject("library")
    return HealthData(
        ok = root.optBoolean("ok", false),
        navidromeOk = navidrome?.optBoolean("ok", false) ?: false,
        navidromeVersion = navidrome?.nullableString("version"),
        tailscaleState = tailscale?.nullableString("state"),
        songs = library?.optInt("songs", 0) ?: 0,
        albums = library?.optInt("albums", 0) ?: 0,
        artists = library?.optInt("artists", 0) ?: 0,
    )
}

fun parseAlbumPayload(raw: String): AlbumPayload {
    val root = JSONObject(raw)
    return AlbumPayload(
        album = parseAlbum(root.optJSONObject("album") ?: JSONObject()),
        songs = root.optJSONArray("songs").songs(),
    )
}

fun parseLyrics(raw: String): LyricsData {
    val root = JSONObject(raw)
    val array = root.optJSONArray("lines")
    val lines = buildList {
        if (array != null) {
            for (index in 0 until array.length()) {
                val item = array.optJSONObject(index) ?: continue
                val text = item.optString("text", "")
                if (text.isBlank()) continue
                val start = if (item.has("start") && !item.isNull("start")) item.optLong("start", 0L) else null
                add(LyricLine(start, text))
            }
        }
    }
    return LyricsData(
        synced = root.optBoolean("synced", false),
        lines = lines,
        source = root.optString("source", "none"),
    )
}
