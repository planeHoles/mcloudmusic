package com.mcloudmusic.app

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.sin

class SongRecognizerTest {
    private fun noise(seconds: Int = 12): ShortArray {
        var seed = 12345
        return ShortArray(SIGNATURE_RATE * seconds) {
            seed = seed * 1664525 + 1013904223
            (seed ushr 16).toShort()
        }
    }

    private fun tone(rate: Int): ShortArray = ShortArray(rate * 2) { i ->
        (sin(2 * PI * i / rate) * 12000).toInt().toShort()
    }

    // Same noise and expected values as the song-recognizer reference test.
    @Test
    fun signatureMatchesTheReference() {
        val signature = Signature.of(noise())
        assertEquals(13241, signature.uri.length)
        assertEquals(-771824122, signature.uri.hashCode())
    }

    @Test
    fun signatureHasShazamsHeader() {
        val uri = Signature.of(noise()).uri
        assertTrue(uri.startsWith("data:audio/vnd.shazam.sig;base64,gCX+y"))
    }

    @Test
    fun silenceHasNoPeaks() {
        assertEquals(0, Signature.of(ShortArray(SIGNATURE_RATE * 10)).peaks)
    }

    @Test
    fun resampleKeepsLengthAndPitch() {
        val resampled = resample(tone(44_100), 44_100)
        assertEquals(SIGNATURE_RATE * 2, resampled.size)
        val expected = tone(SIGNATURE_RATE)
        val off = expected.indices.maxOf { abs(expected[it] - resampled[it]) }
        assertTrue("off by $off", off <= 2)
    }

    @Test
    fun parsesShazamTrackResponse() {
        val json = """
            {
              "track": {
                "title": "千寻",
                "subtitle": "A-Lin",
                "images": {"coverart": "https://img.example/small.jpg", "coverarthq": "https://img.example/big.jpg"},
                "sections": [
                  {"type": "LYRICS", "metadata": []},
                  {"type": "SONG", "metadata": [
                    {"title": "Album", "text": "千古玦尘 电视剧影视原声带"}
                  ]}
                ],
                "share": {"href": "https://www.shazam.com/track/123"}
              }
            }
        """.trimIndent()
        val track = parseShazamResponse(json)!!
        assertEquals("千寻", track.title)
        assertEquals("A-Lin", track.artist)
        assertEquals("千古玦尘 电视剧影视原声带", track.album)
        assertEquals("https://img.example/big.jpg", track.coverUrl)
        assertEquals("https://www.shazam.com/track/123", track.shazamUrl)
    }

    @Test
    fun noMatchResponseReturnsNull() {
        assertNull(parseShazamResponse("""{"matches":[]}"""))
        assertNull(parseShazamResponse("not-json"))
        assertNull(parseShazamResponse("""{"track":{"subtitle":"No title"}}"""))
    }
}
