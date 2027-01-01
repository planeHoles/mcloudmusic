package com.mcloudmusic.app

/**
 * Plans finite HTTP Range windows for Quark CDN playback.
 *
 * The download endpoint advertises a `range_size` window and throttles
 * open-ended requests (`Range: bytes=N-`) to roughly 0.1 MB/s, while bounded
 * requests (`Range: bytes=N-M`) are served at full speed. Media3 issues
 * open-ended ranges for progressive files, so the data source carves every
 * request into finite windows of at most [DEFAULT_CHUNK_BYTES].
 */
internal object QuarkRangePlanner {
    const val DEFAULT_CHUNK_BYTES: Long = 20L * 1024 * 1024

    /**
     * @param position absolute byte offset of the next window.
     * @param requestedRemaining bytes left in the caller's DataSpec, or
     *   [Long.MAX_VALUE] when the caller requested an open-ended stream.
     */
    fun chunkLength(
        position: Long,
        requestedRemaining: Long,
        chunkBytes: Long = DEFAULT_CHUNK_BYTES,
    ): Long {
        require(position >= 0L) { "position must not be negative" }
        require(chunkBytes > 0L) { "chunkBytes must be positive" }
        if (requestedRemaining == Long.MAX_VALUE) return chunkBytes
        require(requestedRemaining >= 0L) { "requestedRemaining must not be negative" }
        return minOf(chunkBytes, requestedRemaining)
    }
}

/**
 * Extracts the complete resource length from a bounded Range response,
 * e.g. `bytes 0-20971519/639001838` -> 639001838.
 */
internal fun parseContentRangeTotal(value: String?): Long? {
    val header = value?.trim().orEmpty()
    if (header.isEmpty()) return null
    val match = Regex("""bytes\s+\d+-\d+/(\d+)""", RegexOption.IGNORE_CASE).find(header) ?: return null
    return match.groupValues[1].toLongOrNull()?.takeIf { it > 0L }
}
