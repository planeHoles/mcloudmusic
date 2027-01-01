package com.mcloudmusic.app

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class LrcParserTest {
    @Test
    fun parsesSyncedLrcWithMetadataAndMultipleTimestampTags() {
        val raw = "\uFEFF[ti:晨光]\n[ar:歌手甲]\n[al:示例专辑]\n[by:test]\n" +
            "[00:00.00]晨光\n" +
            "[00:12.34]第一句示例歌词\n" +
            "[00:15.5][00:20.500]第二句示例歌词\n"
        val lyrics = LrcParser.parse(raw)
        assertTrue(lyrics.synced)
        assertEquals("lrc", lyrics.source)
        assertEquals(4, lyrics.lines.size)
        assertEquals(0L, lyrics.lines[0].startMs)
        assertEquals("晨光", lyrics.lines[0].text)
        assertEquals(12_340L, lyrics.lines[1].startMs)
        assertEquals(15_500L, lyrics.lines[2].startMs)
        assertEquals(20_500L, lyrics.lines[3].startMs)
        assertEquals("第二句示例歌词", lyrics.lines[2].text)
        assertEquals("第二句示例歌词", lyrics.lines[3].text)
    }

    @Test
    fun appliesOffsetAndSortsByTime() {
        val raw = "[offset:500]\n[00:02.00]第二行\n[00:01.00]第一行\n[00:10.00]\n"
        val lyrics = LrcParser.parse(raw)
        assertTrue(lyrics.synced)
        assertEquals(2, lyrics.lines.size)
        assertEquals(500L, lyrics.lines[0].startMs)
        assertEquals("第一行", lyrics.lines[0].text)
        assertEquals(1_500L, lyrics.lines[1].startMs)
        assertEquals("第二行", lyrics.lines[1].text)
    }

    @Test
    fun plainTextFallsBackToUnsyncedLines() {
        val lyrics = LrcParser.parse("第一行\n\n第二行\n第三行")
        assertFalse(lyrics.synced)
        assertEquals("lrc-plain", lyrics.source)
        assertEquals(listOf("第一行", "第二行", "第三行"), lyrics.lines.map { it.text })
        assertTrue(lyrics.lines.all { it.startMs == null })
    }

    @Test
    fun emptyInputProducesEmptyLyrics() {
        val lyrics = LrcParser.parse("  \n\n")
        assertFalse(lyrics.synced)
        assertTrue(lyrics.lines.isEmpty())
        assertEquals("none", lyrics.source)
        assertNull(lyrics.lines.firstOrNull())
    }
}
