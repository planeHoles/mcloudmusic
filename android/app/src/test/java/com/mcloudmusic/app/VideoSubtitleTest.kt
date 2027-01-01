package com.mcloudmusic.app

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class VideoSubtitleTest {
    @Test
    fun parsesSrtWithMultilineAndChineseCaptions() {
        val raw = "\uFEFF1\r\n00:00:00,000 --> 00:00:04,000\r\n这是本地字幕测试第一行\r\n\r\n" +
            "2\r\n00:00:04,500 --> 00:00:09,000\r\nSubtitle rendering works\r\n第二行\r\n"
        val cues = VideoSubtitleParser.parse(raw, "demo.srt")
        assertEquals(2, cues.size)
        assertEquals(0L, cues[0].startMs)
        assertEquals(4_000L, cues[0].endMs)
        assertEquals("这是本地字幕测试第一行", cues[0].text)
        assertEquals(4_500L, cues[1].startMs)
        assertEquals("Subtitle rendering works\n第二行", cues[1].text)
    }

    @Test
    fun parsesWebVttWithoutHoursAndWithTags() {
        val raw = "WEBVTT\n\nNOTE ignore me\n\ncue-1\n00:01.250 --> 00:03.500 align:start\nHello <b>world</b>\n"
        val cues = VideoSubtitleParser.parse(raw, "captions.vtt")
        assertEquals(1, cues.size)
        assertEquals(1_250L, cues.single().startMs)
        assertEquals(3_500L, cues.single().endMs)
        assertEquals("Hello world", cues.single().text)
    }

    @Test
    fun parsesAssDialogueAndStripsOverrideTags() {
        val raw = "[Script Info]\nTitle: test\n[Events]\n" +
            "Dialogue: 0,0:00:01.50,0:00:04.25,Default,,0,0,0,,{\\an8}Ass 字幕\\N第二行\n"
        val cues = VideoSubtitleParser.parse(raw, "styled.ass")
        assertEquals(1, cues.size)
        assertEquals(1_500L, cues.single().startMs)
        assertEquals(4_250L, cues.single().endMs)
        assertEquals("Ass 字幕\n第二行", cues.single().text)
    }

    @Test
    fun malformedCuesAreIgnored() {
        val raw = "not a cue\n\n00:00:05,000 --> 00:00:02,000\nbackwards\n"
        assertTrue(VideoSubtitleParser.parse(raw, "bad.srt").isEmpty())
    }
}
