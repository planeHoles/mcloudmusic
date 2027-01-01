package com.mcloudmusic.app

import org.junit.Assert.assertEquals
import org.junit.Test

class QuarkRangeTest {
    @Test
    fun unboundedRequestIsCappedToDefaultWindow() {
        assertEquals(
            QuarkRangePlanner.DEFAULT_CHUNK_BYTES,
            QuarkRangePlanner.chunkLength(position = 0L, requestedRemaining = Long.MAX_VALUE),
        )
        assertEquals(
            QuarkRangePlanner.DEFAULT_CHUNK_BYTES,
            QuarkRangePlanner.chunkLength(position = 500_000_000L, requestedRemaining = Long.MAX_VALUE),
        )
    }

    @Test
    fun smallBoundedRequestKeepsItsExactLength() {
        assertEquals(
            1_048_576L,
            QuarkRangePlanner.chunkLength(position = 0L, requestedRemaining = 1_048_576L),
        )
    }

    @Test
    fun largeBoundedRequestIsSplitIntoFiniteWindows() {
        val total = 55L * 1024 * 1024
        assertEquals(
            QuarkRangePlanner.DEFAULT_CHUNK_BYTES,
            QuarkRangePlanner.chunkLength(position = 0L, requestedRemaining = total),
        )
        val first = QuarkRangePlanner.DEFAULT_CHUNK_BYTES
        val second = QuarkRangePlanner.chunkLength(position = first, requestedRemaining = total - first)
        assertEquals(QuarkRangePlanner.DEFAULT_CHUNK_BYTES, second)
        val third = QuarkRangePlanner.chunkLength(position = first + second, requestedRemaining = total - first - second)
        assertEquals(15L * 1024 * 1024, third)
    }

    @Test
    fun emptyRemainingProducesNoWindow() {
        assertEquals(0L, QuarkRangePlanner.chunkLength(position = 10L, requestedRemaining = 0L))
    }

    @Test
    fun customChunkSizeIsRespected() {
        assertEquals(
            2_000L,
            QuarkRangePlanner.chunkLength(position = 0L, requestedRemaining = Long.MAX_VALUE, chunkBytes = 2_000L),
        )
        assertEquals(
            1_500L,
            QuarkRangePlanner.chunkLength(position = 0L, requestedRemaining = 1_500L, chunkBytes = 2_000L),
        )
    }

    @Test
    fun parsesTotalLengthFromContentRange() {
        assertEquals(639001838L, parseContentRangeTotal("bytes 0-20971519/639001838"))
        assertEquals(54112932982L, parseContentRangeTotal("bytes 20971520-41943039/54112932982"))
        assertEquals(100L, parseContentRangeTotal("BYTES 0-9/100"))
        org.junit.Assert.assertNull(parseContentRangeTotal("bytes 0-9/*"))
        org.junit.Assert.assertNull(parseContentRangeTotal(null))
    }
}
