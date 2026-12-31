package com.mcloudmusic.app

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

/**
 * All traffic goes to the loopback proxy owned by the embedded tsnet node.
 * Android itself never opens a socket to the tailnet hostname; Go's tsnet
 * resolves MagicDNS and dials the Mac mini inside the userspace network.
 */
object MCloudApi {
    suspend fun health(baseUrl: String): HealthData = withContext(Dispatchers.IO) {
        parseHealth(get("$baseUrl/api/health"))
    }

    suspend fun home(baseUrl: String): HomeData = withContext(Dispatchers.IO) {
        parseHome(get("$baseUrl/api/home"))
    }

    suspend fun search(baseUrl: String, query: String): SearchData = withContext(Dispatchers.IO) {
        val encoded = URLEncoder.encode(query.trim(), "UTF-8")
        parseSearch(get("$baseUrl/api/search?q=$encoded"))
    }

    suspend fun album(baseUrl: String, albumId: String): AlbumPayload = withContext(Dispatchers.IO) {
        val encoded = URLEncoder.encode(albumId, "UTF-8")
        parseAlbumPayload(get("$baseUrl/api/album/$encoded"))
    }

    suspend fun lyrics(baseUrl: String, songId: String): LyricsData = withContext(Dispatchers.IO) {
        val encoded = URLEncoder.encode(songId, "UTF-8")
        parseLyrics(get("$baseUrl/api/lyrics/$encoded"))
    }

    fun coverUrl(baseUrl: String, coverArt: String?, size: Int = 420): String? {
        if (coverArt.isNullOrBlank()) return null
        return "$baseUrl/api/cover/${URLEncoder.encode(coverArt, "UTF-8")}?size=$size"
    }

    fun streamUrl(baseUrl: String, songId: String): String =
        "$baseUrl/api/stream/${URLEncoder.encode(songId, "UTF-8")}"

    private fun get(url: String): String {
        val connection = URL(url).openConnection() as HttpURLConnection
        connection.requestMethod = "GET"
        connection.connectTimeout = 15_000
        connection.readTimeout = 35_000
        connection.setRequestProperty("Accept", "application/json")
        try {
            val code = connection.responseCode
            val stream = if (code in 200..299) connection.inputStream else connection.errorStream
            val body = stream?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }.orEmpty()
            if (code !in 200..299) {
                throw IOException("HTTP $code: ${body.take(200)}")
            }
            return body
        } finally {
            connection.disconnect()
        }
    }
}
