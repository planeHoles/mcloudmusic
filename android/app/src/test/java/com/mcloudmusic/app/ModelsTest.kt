package com.mcloudmusic.app

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ModelsTest {
    @Test
    fun parsesHomePayloadFromBff() {
        val raw = """
            {
              "featured": {
                "album": {"id":"a1","name":"Album X","artist":"Artist A","coverArt":"al-1","songCount":2},
                "songs": [
                  {"id":"s1","title":"Sample Song","artist":"Artist A","album":"Album X","coverArt":"mf-1","duration":215,"suffix":"flac","bitRate":848}
                ]
              },
              "randomTracks": [],
              "recent": [],
              "artists": []
            }
        """.trimIndent()
        val home = parseHome(raw)
        assertEquals("Album X", home.featuredAlbum?.name)
        assertEquals(1, home.featuredSongs.size)
        assertEquals("Sample Song", home.featuredSongs[0].title)
        assertEquals(848, home.featuredSongs[0].bitRate)
    }

    @Test
    fun parsesHealthAndMissingCoverArt() {
        val raw = """
            {
              "ok": true,
              "navidrome": {"ok": true, "version": "1.16.1", "latencyMs": 12},
              "tailscale": {"state": "Running"},
              "library": {"songs": 10, "albums": 4, "artists": 3}
            }
        """.trimIndent()
        val health = parseHealth(raw)
        assertTrue(health.ok)
        assertTrue(health.navidromeOk)
        assertEquals("1.16.1", health.navidromeVersion)
        assertEquals(10, health.songs)
        assertEquals(4, health.albums)
        assertEquals(3, health.artists)

        val album = parseAlbum(org.json.JSONObject("""{"id":"a2","name":"No Cover","artist":"Artist B"}"""))
        assertNull(album.coverArt)
        assertFalse(album.name.isBlank())
    }

    @Test
    fun parsesTailnetStatusWithoutExposingSecrets() {
        val status = parseTailnetStatus(
            """{"state":"running","proxyAddress":"127.0.0.1:45678","target":"mac-mini.example:4580","nodeIP":"100.64.0.10","hostname":"mcloudmusic-android","activeConnections":2,"error":"","lastDialError":"dial tcp: i/o timeout"}""",
        )
        assertEquals("running", status.state)
        assertEquals("127.0.0.1:45678", status.proxyAddress)
        assertEquals("100.64.0.10", status.nodeIP)
        assertEquals(2, status.activeConnections)
        assertEquals("", status.error)
        assertEquals("dial tcp: i/o timeout", status.lastDialError)
    }

    @Test
    fun invalidTailnetStatusFallsBackToStopped() {
        val status = parseTailnetStatus("not json")
        assertEquals("stopped", status.state)
        assertEquals("", status.proxyAddress)
    }

    @Test
    fun parsesAlbumDetailAndSyncedLyrics() {
        val album = parseAlbumPayload(
            """{"album":{"id":"a1","name":"Album X","artist":"Artist A","songCount":2},"songs":[{"id":"s1","title":"Sample Song","artist":"Artist A","album":"Album X","duration":200}]}""",
        )
        assertEquals("Album X", album.album.name)
        assertEquals(1, album.songs.size)
        assertEquals("Sample Song", album.songs[0].title)

        val lyrics = parseLyrics(
            """{"songId":"s1","synced":true,"source":"structured","lines":[{"start":0,"text":"Title"},{"start":1200,"text":"First line"},{"start":null,"text":"UnsYNCED"}]}""",
        )
        assertTrue(lyrics.synced)
        assertEquals("structured", lyrics.source)
        assertEquals(3, lyrics.lines.size)
        assertEquals(1200L, lyrics.lines[1].startMs)
        assertNull(lyrics.lines[2].startMs)
    }
}
