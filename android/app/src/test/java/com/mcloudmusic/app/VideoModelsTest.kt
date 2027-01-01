package com.mcloudmusic.app

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class VideoModelsTest {
    @Test
    fun recognizesVideoAndSubtitleExtensions() {
        assertTrue(isVideoFile("movie.MP4"))
        assertTrue(isVideoFile("电影.mkv"))
        assertTrue(isVideoFile("clip.webm"))
        assertFalse(isVideoFile("cover.jpg"))
        assertFalse(isVideoFile("subtitle.srt"))
        assertTrue(isSubtitleFile("movie.zh.srt"))
        assertTrue(isSubtitleFile("captions.vtt"))
        assertTrue(isSubtitleFile("styled.ass"))
        assertFalse(isSubtitleFile("movie.mp4"))
    }

    @Test
    fun matchesSiblingSubtitleAndCoverByFileName() {
        val videos = buildVideoItems(
            folderFid = "folder-1",
            folderName = "电影",
            folderPath = listOf("电影", "夜航"),
            rootName = "视频",
            videoFiles = listOf(
                QuarkItem("v1", "夜航.mkv", false, 1_000_000L, "video/x-matroska"),
                QuarkItem("v2", "预告.mp4", false, 200_000L, "video/mp4"),
            ),
            imageFiles = listOf(
                QuarkItem("img2", "random.jpg", false),
                QuarkItem("img1", "poster.jpg", false),
            ),
            subtitleFiles = listOf(
                QuarkItem("s2", "预告.srt", false),
                QuarkItem("s1", "夜航.ass", false),
            ),
        )
        assertEquals(2, videos.size)
        val movie = videos.first { it.id == "v1" }
        assertEquals("夜航", movie.title)
        assertEquals("夜航", movie.collection)
        assertEquals("MKV", movie.suffix)
        assertEquals("img1", movie.coverFid)
        assertEquals("s1", movie.subtitleFid)
        assertEquals("text/x-ssa", movie.subtitleMime)
        val trailer = videos.first { it.id == "v2" }
        assertEquals("s2", trailer.subtitleFid)
        assertEquals("application/x-subrip", trailer.subtitleMime)
        assertEquals("img1", trailer.coverFid)
    }

    @Test
    fun videoMissingSubtitleHasNullMimeAndIndexRoundTrips() {
        val videos = buildVideoItems(
            folderFid = "f1",
            folderName = "片段",
            folderPath = emptyList(),
            rootName = "我的视频",
            videoFiles = listOf(QuarkItem("v1", "01.旅行.mp4", false, 4096L, "video/mp4")),
            imageFiles = emptyList(),
            subtitleFiles = emptyList(),
        )
        val video = videos.single()
        assertEquals("旅行", video.title)
        assertEquals("我的视频", video.collection)
        assertEquals("MP4", video.suffix)
        assertNull(video.subtitleMime)
        assertNull(video.subtitleFid)

        val index = VideoIndex(
            rootFid = "root",
            rootName = "我的视频",
            scannedAt = 1_700_000_000_000L,
            complete = true,
            foldersScanned = 2,
            failedFolders = 0,
            videos = videos,
        )
        val restored = parseVideoIndex(index.toJson())
        assertEquals("root", restored?.rootFid)
        assertEquals(1, restored?.videos?.size)
        assertEquals("v1", restored?.videos?.single()?.id)
    }
}
