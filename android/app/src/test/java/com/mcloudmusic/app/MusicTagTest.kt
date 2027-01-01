package com.mcloudmusic.app

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.nio.charset.Charset

class MusicTagTest {
    private fun syncSafe(value: Int): ByteArray = byteArrayOf(
        ((value shr 21) and 0x7F).toByte(),
        ((value shr 14) and 0x7F).toByte(),
        ((value shr 7) and 0x7F).toByte(),
        (value and 0x7F).toByte(),
    )

    private fun frame(id: String, body: ByteArray): ByteArray {
        val header = ByteArray(10)
        id.toByteArray(Charsets.ISO_8859_1).copyInto(header, 0)
        val size = body.size
        header[4] = ((size shr 24) and 0xFF).toByte()
        header[5] = ((size shr 16) and 0xFF).toByte()
        header[6] = ((size shr 8) and 0xFF).toByte()
        header[7] = (size and 0xFF).toByte()
        return header + body
    }

    private fun textFrame(id: String, value: String, charset: Charset = Charsets.ISO_8859_1): ByteArray =
        frame(id, byteArrayOf(0) + value.toByteArray(charset))

    private fun id3v23(frames: List<ByteArray>): ByteArray {
        val payload = frames.reduce { acc, bytes -> acc + bytes }
        val header = byteArrayOf('I'.code.toByte(), 'D'.code.toByte(), '3'.code.toByte(), 3, 0, 0) + syncSafe(payload.size)
        return header + payload
    }

    @Test
    fun parsesGbkId3TextAndEmbeddedCover() {
        val jpeg = ByteArray(128) { if (it == 0) 0xFF.toByte() else if (it == 1) 0xD8.toByte() else 0x20 }
        val apic = frame(
            "APIC",
            byteArrayOf(0) +
                "image/jpeg".toByteArray(Charsets.ISO_8859_1) +
                byteArrayOf(0) + byteArrayOf(3) + byteArrayOf(0) + jpeg,
        )
        val gbk = Charset.forName("GBK")
        val tag = id3v23(
            listOf(
                textFrame("TIT2", "讲真的", gbk),
                textFrame("TPE1", "曾惜", gbk),
                textFrame("TALB", "车载音乐", gbk),
                apic,
            ),
        )
        assertEquals(tag.size, Id3TagParser.requiredTagBytes(tag))
        val parsed = Id3TagParser.parse(tag)
        assertNotNull(parsed)
        assertEquals("讲真的", parsed!!.title)
        assertEquals("曾惜", parsed.artist)
        assertEquals("车载音乐", parsed.album)
        assertEquals("image/jpeg", parsed.coverMime)
        assertArrayEquals(jpeg, parsed.coverBytes)
    }

    @Test
    fun parsesUtf8TextAndEmbeddedUsltLyrics() {
        val lyrics = "[00:01.00]第一句\n[00:03.50]第二句"
        val usltBody = byteArrayOf(3) + "eng".toByteArray(Charsets.ISO_8859_1) + byteArrayOf(0) + lyrics.toByteArray(Charsets.UTF_8)
        val tag = id3v23(
            listOf(
                textFrame("TIT2", "光年之外", Charsets.UTF_8).also {
                    // Force encoding byte 3 (UTF-8) inside the frame body.
                    it[10] = 3
                },
                frame("USLT", usltBody),
            ),
        )
        val parsed = Id3TagParser.parse(tag)
        assertNotNull(parsed)
        assertEquals("光年之外", parsed!!.title)
        assertEquals(lyrics, parsed.lyrics)
    }

    @Test
    fun rejectsNonMp3Payloads() {
        assertNull(Id3TagParser.parse(byteArrayOf(1, 2, 3, 4)))
        assertNull(Id3TagParser.parse("not an id3 tag".toByteArray()))
    }

    @Test
    fun splitsCompilationFileNamesIntoArtistAndTitle() {
        assertEquals("曾惜" to "讲真的", splitArtistAndTitle("005.曾惜 - 讲真的.mp3"))
        assertEquals("G.E.M.邓紫棋" to "光年之外", splitArtistAndTitle("008.G.E.M.邓紫棋 - 光年之外.mp3"))
        assertEquals("沙漠骆驼" to "展展与罗罗", splitArtistAndTitle("003.沙漠骆驼 - 展展与罗罗.mp3"))
        assertEquals("带泪的鱼" to "透明", splitArtistAndTitle("6 带泪的鱼 - 透明.mp3"))
        assertEquals("阿涵" to "过客（Dj-Raycus-2018_Mix）", splitArtistAndTitle("阿涵-过客（Dj-Raycus-2018_Mix）.mp3"))
        assertEquals("爱" to "雷婷", splitArtistAndTitle("爱--雷婷.mp3"))
        assertNull(splitArtistAndTitle("Two-Steps-From-Hell-Star-Sky【不改音响提升6倍音质】.mp3"))
        assertNull(splitArtistAndTitle("夜航.flac"))
    }

    @Test
    fun compilationFolderUsesFilenameArtistAndTitle() {
        val tracks = buildQuarkTracks(
            folderFid = "udisk-category-fid",
            folderName = "01抖音流行最新歌曲-不改音响提升数倍",
            folderPath = listOf("01抖音流行最新歌曲-不改音响提升数倍"),
            rootName = "U盘车载专用 3068 首 24G",
            audioFiles = listOf(
                QuarkItem("mp3-fid", "005.曾惜 - 讲真的.mp3", false, 9_664_017, "audio/mpeg"),
            ),
            imageFiles = emptyList(),
            lyricFiles = emptyList(),
        )
        val song = tracks.single()
        assertEquals("讲真的", song.title)
        assertEquals("曾惜", song.artist)
        assertEquals("01抖音流行最新歌曲-不改音响提升数倍", song.album)
        assertNull(song.coverFid)
        val model = QuarkEmbeddedAssets.embeddedCoverModel(song)
        assertNotNull(model)
        assertTrue(model!!.startsWith(QUARK_TAG_COVER_PREFIX))
    }

    @Test
    fun buildsSwappedAndLegacyFilenameLyricQueries() {
        val swapped = LyricsRepository.buildLyricQueries(
            title = "展展与罗罗",
            artist = "沙漠骆驼",
            album = "车载音乐",
            embedded = EmbeddedTags(title = "展展与罗罗", artist = "沙漠骆驼", album = "车载音乐"),
        )
        assertTrue(swapped.any { it.title == "沙漠骆驼" && it.artist == "展展与罗罗" })
        val legacy = LyricsRepository.buildLyricQueries(
            title = "沙漠骆驼 - 展展与罗罗",
            artist = "01抖音流行最新歌曲-不改音响提升数倍",
            album = "01抖音流行最新歌曲-不改音响提升数倍",
            embedded = null,
        )
        assertTrue(legacy.any { it.title == "沙漠骆驼" && it.artist == "展展与罗罗" })
    }

    @Test
    fun cleansNoisyTitlesAndArtistsForLyricSearch() {
        assertEquals("渺小", LyricsRepository.cleanTrackTitle("渺小 (Live)"))
        assertEquals("过客", LyricsRepository.cleanTrackTitle("过客（Dj-Raycus-2018_Mix）"))
        assertEquals("ANU-FLY-飞", LyricsRepository.cleanTrackTitle("001_ANU-FLY-飞【不改音响提升6倍音质】"))
        assertEquals("带泪的鱼", LyricsRepository.cleanArtist("6 带泪的鱼"))
        val live = LyricsRepository.buildLyricQueries(
            title = "渺小 (Live)",
            artist = "陈楚生",
            album = "律动车载音乐",
            embedded = EmbeddedTags(title = "渺小 (Live)", artist = "陈楚生", album = "律动车载音乐"),
        )
        assertTrue(live.any { it.title == "渺小" && it.artist == "陈楚生" })
        val reversed = LyricsRepository.buildLyricQueries(
            title = "雷婷",
            artist = "爱",
            album = "律动车载音乐",
            embedded = null,
        )
        assertTrue(reversed.any { it.title == "爱" && it.artist == "雷婷" })
    }

    @Test
    fun titleOnlyLyricQueryIsReservedForUnreliableArtist() {
        val known = LyricsRepository.buildLyricQueries(
            title = "透明",
            artist = "带泪的鱼",
            album = "律动车载音乐",
            embedded = null,
        )
        assertTrue(known.none { it.artist.isEmpty() })
        val unknown = LyricsRepository.buildLyricQueries(
            title = "Adventures",
            artist = "03经典怀旧金曲",
            album = "03经典怀旧金曲",
            embedded = null,
        )
        assertTrue(unknown.any { it.title == "Adventures" && it.artist.isEmpty() })
    }
}
