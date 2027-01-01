package com.mcloudmusic.app

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class LibraryFoldersTest {
    @Test
    fun roundTripsMultipleFoldersInAddOrder() {
        val folders = listOf(
            LibraryFolder("fid|one", "叶惠美"),
            LibraryFolder("~2fid-two", "渤海小吏《B站充电专属视频合集》"),
            LibraryFolder("fid/three", "emoji 🎵 \"quoted\""),
        )
        assertEquals(folders, decodeLibraryFolders(encodeLibraryFolders(folders)))
    }

    @Test
    fun duplicateFidsAreCollapsedAndBlankFidsIgnored() {
        val encoded = encodeLibraryFolders(
            listOf(
                LibraryFolder("same-fid", "first"),
                LibraryFolder("same-fid", "second"),
                LibraryFolder("  ", "empty"),
                LibraryFolder("other-fid", "  "),
            ),
        )
        val decoded = decodeLibraryFolders(encoded)
        assertEquals(2, decoded.size)
        assertEquals("first", decoded[0].name)
        assertEquals("夸克网盘", decoded[1].name)
    }

    @Test
    fun malformedOrEmptyPayloadFailsClosed() {
        assertTrue(decodeLibraryFolders("").isEmpty())
        assertTrue(decodeLibraryFolders("not-json").isEmpty())
        assertTrue(decodeLibraryFolders("{}").isEmpty())
        assertTrue(decodeLibraryFolders("[{\"fid\":\"\"}]").isEmpty())
    }

    @Test
    fun cacheKeyIsSafeStableAndDistinctPerFolder() {
        val a = folderCacheKey("~abc|def")
        val b = folderCacheKey("~abc|deg")
        assertTrue(a.matches(Regex("[0-9a-f]{24}")))
        assertEquals(a, folderCacheKey("~abc|def"))
        assertNotEquals(a, b)
        assertNotEquals(folderCacheKey("music-root"), folderCacheKey("video-root"))
    }
}
