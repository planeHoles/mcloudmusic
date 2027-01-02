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

    @Test
    fun parsesVideoDimensionsAndKeepsPortraitFlagThroughIndexRoundTrip() {
        val page = parseQuarkFolderPage(
            """{"status":200,"code":0,"data":{"total":2,"list":[
                {"fid":"v1","file_name":"vertical.mp4","dir":false,"size":100,"format_type":"video/mp4","video_width":720,"video_height":1280,"video_rotate":-1},
                {"fid":"v2","file_name":"wide.mp4","dir":false,"size":200,"format_type":"video/mp4","video_width":1920,"video_height":1080}
            ]}}""",
        )
        assertEquals(2, page.items.size)
        val verticalFile = page.items.first { it.fid == "v1" }
        assertEquals(720, verticalFile.videoWidth)
        assertEquals(1280, verticalFile.videoHeight)
        assertEquals(0, verticalFile.videoRotation)

        val videos = buildVideoItems(
            folderFid = "folder-x",
            folderName = "X-Video",
            folderPath = listOf("X-Video", "2027-01-02"),
            rootName = "X-Video",
            videoFiles = page.items,
            imageFiles = emptyList(),
            subtitleFiles = emptyList(),
        )
        val vertical = videos.first { it.id == "v1" }
        val wide = videos.first { it.id == "v2" }
        assertTrue(vertical.isPortraitVideo)
        assertFalse(wide.isPortraitVideo)

        val index = VideoIndex(
            rootFid = "root-x",
            rootName = "X-Video",
            scannedAt = 1_700_000_000_000L,
            complete = true,
            foldersScanned = 1,
            failedFolders = 0,
            videos = videos,
        )
        val restored = parseVideoIndex(index.toJson())
        val restoredVertical = restored?.videos?.first { it.id == "v1" }
        assertEquals(720, restoredVertical?.videoWidth)
        assertEquals(1280, restoredVertical?.videoHeight)
        assertEquals(0, restoredVertical?.videoRotation)
        assertTrue(restoredVertical?.isPortraitVideo == true)
        assertFalse(restored?.videos?.first { it.id == "v2" }?.isPortraitVideo == true)
    }

    @Test
    fun detectsPortraitAfterApplyingRotationAndRejectsUnknownSize() {
        assertTrue(isPortraitVideoSize(720, 1280))
        assertFalse(isPortraitVideoSize(1280, 720))
        assertTrue(isPortraitVideoSize(1280, 720, rotationDegrees = 90))
        assertTrue(isPortraitVideoSize(1280, 720, rotationDegrees = 270))
        assertFalse(isPortraitVideoSize(1280, 720, rotationDegrees = 180))
        assertFalse(isPortraitVideoSize(0, 1280))
        assertFalse(isPortraitVideoSize(720, 0))
        assertFalse(isPortraitVideoSize(-720, 1280))
    }
}
