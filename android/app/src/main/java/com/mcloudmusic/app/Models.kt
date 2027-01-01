package com.mcloudmusic.app

const val SOURCE_QUARK = "quark"

data class Song(
    val id: String,
    val title: String,
    val artist: String,
    val album: String,
    val coverArt: String? = null,
    val duration: Int = 0,
    val suffix: String? = null,
    val bitRate: Int? = null,
    val source: String = SOURCE_QUARK,
    /** Album grouping key; for Quark this is the album folder's FID. */
    val albumId: String? = null,
    /** FID of the folder-local cover image on Quark Drive. */
    val coverFid: String? = null,
    /** FID of the folder-local `.lrc` file on Quark Drive. */
    val lyricsFid: String? = null,
    val sizeBytes: Long = 0L,
    val path: String? = null,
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
