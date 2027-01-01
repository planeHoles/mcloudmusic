package com.mcloudmusic.app

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class QuarkModelsTest {
    @Test
    fun parsesMusicChineseAndEmojiFoldersWithMixedTypes() {
        val raw = """
            {"status":200,"code":0,"data":{"list":[
              {"fid":"d-music","file_name":"music","file_type":0},
              {"fid":"d-cn","file_name":"晨光乐队","file_type":"0"},
              {"fid":"d-emoji","file_name":"🎧 夜间歌单","format_type":"dir"},
              {"fid":"d-flag","file_name":"War","file_type":"1","dir":true},
              {"fid":"f-flac","file_name":"晚风.flac","file_type":1,"format_type":"audio/x-flac","size":44211500},
              {"fid":"f-cover","file_name":"cover.jpg","file_type":"1","format_type":"image/jpeg","size":49800}
            ]}}
        """.trimIndent()
        val page = parseQuarkFolderPage(raw)
        assertEquals(6, page.items.size)
        val music = page.items.first { it.name == "music" }
        assertTrue(music.isDir)
        assertEquals("d-music", music.fid)
        assertTrue(page.items.first { it.name == "晨光乐队" }.isDir)
        assertTrue(page.items.first { it.name == "🎧 夜间歌单" }.isDir)
        assertTrue(page.items.first { it.name == "War" }.isDir)
        val flac = page.items.first { it.name == "晚风.flac" }
        assertFalse(flac.isDir)
        assertEquals(44211500L, flac.size)
        assertEquals("audio/x-flac", flac.formatType)

        assertEquals(listOf("music"), filterQuarkFolders(page.items, "MUS").map { it.name })
        assertEquals(listOf("晨光乐队"), filterQuarkFolders(page.items, "晨光").map { it.name })
        assertEquals(listOf("🎧 夜间歌单"), filterQuarkFolders(page.items, "🎧").map { it.name })
        assertEquals(4, filterQuarkFolders(page.items, "").size)
    }

    @Test
    fun onlyEmptyListIsAnEmptyFolderNotMalformedJson() {
        val empty = parseQuarkFolderPage("""{"status":200,"code":0,"data":{"list":[]}}""")
        assertTrue(empty.items.isEmpty())

        val auth = assertThrows(QuarkAuthException::class.java) {
            parseQuarkFolderPage("""{"status":401,"code":31001,"message":"login required"}""")
        }
        assertNotNull(auth.message)

        assertThrows(QuarkApiException::class.java) {
            parseQuarkFolderPage("""{"status":200,"code":0,"data":{}}""")
        }
        assertThrows(QuarkApiException::class.java) {
            parseQuarkFolderPage("<html>gateway timeout</html>")
        }
    }

    @Test
    fun extractsDownloadUrlFromAllServerShapes() {
        assertEquals(
            "https://cdn.quark.example/a.flac",
            extractQuarkDownloadUrl(
                """{"status":200,"data":[{"fid":"f1","download_url":"https://cdn.quark.example/a.flac"}]}""",
            ),
        )
        assertEquals(
            "https://cdn.quark.example/b.flac",
            extractQuarkDownloadUrl(
                """{"status":200,"data":{"list":[{"download_url_https":"https://cdn.quark.example/b.flac"}]}}""",
            ),
        )
        assertEquals(
            "https://cdn.quark.example/c.flac",
            extractQuarkDownloadUrl(
                """{"status":200,"data":{"download_url":"https://cdn.quark.example/c.flac"}}""",
            ),
        )
        assertNull(extractQuarkDownloadUrl("""{"status":200,"data":[]}"""))
    }

    @Test
    fun siblingCoverAndLrcBecomeFirstClassTrackMetadata() {
        val tracks = buildQuarkTracks(
            folderFid = "album-fid",
            folderName = "夜航精选",
            folderPath = listOf("歌手甲", "夜航精选"),
            rootName = "music",
            audioFiles = listOf(
                QuarkItem("f-flac", "夜航.flac", false, 44211500, "audio/x-flac"),
            ),
            imageFiles = listOf(
                QuarkItem("f-pic", "random.jpg", false),
                QuarkItem("f-cover", "cover.jpg", false),
            ),
            lyricFiles = listOf(
                QuarkItem("f-lrc-other", "另一首歌.lrc", false),
                QuarkItem("f-lrc", "夜航.lrc", false),
            ),
        )
        assertEquals(1, tracks.size)
        val track = tracks.single()
        assertEquals(SOURCE_QUARK, track.source)
        assertEquals("夜航", track.title)
        assertEquals("歌手甲", track.artist)
        assertEquals("夜航精选", track.album)
        assertEquals("album-fid", track.albumId)
        assertEquals("f-cover", track.coverFid)
        assertEquals("f-lrc", track.lyricsFid)
        assertEquals("flac", track.suffix)
        assertEquals(44211500L, track.sizeBytes)
        assertNull(track.coverArt)
    }

    @Test
    fun indexCacheRoundTripsAndGroupsAlbums() {
        val tracks = buildQuarkTracks(
            folderFid = "a1",
            folderName = "专辑一",
            folderPath = listOf("歌手 A", "专辑一"),
            rootName = "music",
            audioFiles = listOf(
                QuarkItem("s1", "第一首.flac", false, 100, "audio/x-flac"),
                QuarkItem("s2", "第二首.mp3", false, 200, "audio/mpeg"),
            ),
            imageFiles = listOf(QuarkItem("c1", "cover.jpg", false)),
            lyricFiles = listOf(QuarkItem("l1", "第一首.lrc", false)),
        )
        val index = QuarkIndex(
            rootFid = "root-music",
            rootName = "music",
            scannedAt = 1_700_000_000_000L,
            complete = true,
            foldersScanned = 3,
            failedFolders = 0,
            tracks = tracks,
        )
        val parsed = parseQuarkIndex(index.toJson())
        assertNotNull(parsed)
        assertEquals(index.rootFid, parsed!!.rootFid)
        assertEquals(index.rootName, parsed.rootName)
        assertEquals(index.scannedAt, parsed.scannedAt)
        assertEquals(2, parsed.tracks.size)
        val restored = parsed.tracks.first { it.id == "s1" }
        assertEquals("c1", restored.coverFid)
        assertEquals("l1", restored.lyricsFid)
        assertEquals("第一首", restored.title)
        assertEquals(100L, restored.sizeBytes)
        assertEquals("歌手 A/专辑一/第一首.flac", restored.path)
        assertEquals(SOURCE_QUARK, restored.source)

        val albums = parsed.albums()
        assertEquals(1, albums.size)
        assertEquals("专辑一", albums.single().name)
        assertEquals("歌手 A", albums.single().artist)
        assertEquals("c1", albums.single().coverFid)
        assertEquals(2, albums.single().tracks.size)
    }

    @Test
    fun normalizesPastedCookieAndMergesOriginsWithoutLeakingCookieToUrl() {
        val normalized = normalizeQuarkCookie("Cookie: __pus=abc; __puus=def\nfoo=bar; path=/; __pus=last")
        assertEquals("__pus=last; __puus=def; foo=bar", normalized)
        assertTrue(hasQuarkSessionCookie(normalized))
        assertFalse(hasQuarkSessionCookie("foo=bar"))
        val merged = mergeQuarkCookies(listOf("__pus=a; x=1", "__puus=b; x=2"))
        assertEquals("__pus=a; x=2; __puus=b", merged)
        val rotated = mergeQuarkSetCookie(
            "__pus=a; __puus=old; x=1",
            listOf("__puus=new; Max-Age=2592000; Domain=.quark.cn; Path=/", "foo=bar; Path=/"),
        )
        assertEquals("__pus=a; __puus=new; x=1; foo=bar", rotated)
    }

    @Test
    fun fileHelpersSupportCommonAudioFormatsAndReadableMetadata() {
        assertTrue(isAudioFile("song.FLAC"))
        assertTrue(isAudioFile("podcast.m4a"))
        assertTrue(isAudioFile("voice.opus"))
        assertFalse(isAudioFile("cover.jpg"))
        assertFalse(isAudioFile("lyrics.lrc"))
        assertEquals("夜航", titleFromFileName("夜航.flac"))
        assertEquals("晨光", titleFromFileName("03.晨光.flac"))
        assertEquals("标题", titleFromFileName("01 - 标题.mp3"))
        assertEquals("999朵花", titleFromFileName("999朵花.flac"))
        assertEquals("42.2 MB", formatFileSize(44211500L))
    }

    @Test
    fun lyricCandidateScoringPrefersExactTitleArtistAndDuration() {
        val exact = lyricCandidateScore("晨光", "歌手甲", 269, "晨光", "歌手甲", 269)
        val wrong = lyricCandidateScore("晨光", "歌手甲", 269, "晨光", "其他歌手", 120)
        assertTrue(exact > wrong)
        assertEquals(12, exact)
    }
}
