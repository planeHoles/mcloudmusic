package com.mcloudmusic.app

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ModelsTest {
    @Test
    fun quarkSongDefaultsAndMetadataSurvive() {
        val song = Song(
            id = "fid-1",
            title = "夜航",
            artist = "歌手甲",
            album = "夜航精选",
            coverFid = "cover-1",
            lyricsFid = "lrc-1",
            sizeBytes = 1024L,
            suffix = "flac",
            path = "歌手甲/夜航精选/夜航.flac",
        )
        assertEquals(SOURCE_QUARK, song.source)
        assertEquals("cover-1", song.coverFid)
        assertEquals("lrc-1", song.lyricsFid)
        assertEquals("flac", song.suffix)
        assertNull(song.coverArt)
        assertNull(song.albumId)
    }

    @Test
    fun lyricsModelKeepsTimedAndUntimedLines() {
        val data = LyricsData(
            synced = true,
            lines = listOf(LyricLine(0L, "第一行"), LyricLine(null, "第二行")),
            source = "lrc",
        )
        assertEquals(true, data.synced)
        assertEquals("lrc", data.source)
        assertEquals(2, data.lines.size)
        assertEquals(0L, data.lines[0].startMs)
        assertNull(data.lines[1].startMs)
    }
}
