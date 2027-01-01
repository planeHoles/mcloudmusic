/*
 * QuarkMedia — Shazam audio lookup adapter.
 *
 * The request shape and response parsing are adapted from song-recognizer by
 * KnightHat (GPL-3.0-or-later, https://github.com/knighthat/song-recognizer);
 * this version uses the app's existing OkHttp and org.json stack instead of
 * Ktor and kotlinx.serialization.
 *
 * This program is free software: you can redistribute it and/or modify it
 * under the terms of the GNU General Public License as published by the Free
 * Software Foundation, either version 3 of the License, or (at your option)
 * any later version.
 */

package com.mcloudmusic.app

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import java.io.IOException
import java.util.Locale
import java.util.TimeZone
import java.util.UUID

internal data class RecognizedTrack(
    val title: String,
    val artist: String,
    val album: String? = null,
    val coverUrl: String? = null,
    val shazamUrl: String? = null,
)

internal class ShazamRecognizeException(message: String, cause: Throwable? = null) : Exception(message, cause)

/**
 * Port of the call in song-recognizer's Shazam.kt using OkHttp + org.json.
 * Shazam has no public API: this posts a fingerprint signature to the same
 * undocumented endpoint its Android app calls. It can change at any time and
 * may be blocked in some networks. Only audio peaks are sent; raw audio never
 * leaves the phone.
 */
internal class ShazamRecognizer(private val http: OkHttpClient = QuarkRuntime.http) {
    private val gate = Mutex()
    private var lastRequestAtMs = 0L

    suspend fun recognize(pcm: ShortArray, sampleRate: Int = 16_000): RecognizedTrack? {
        val signature = withContext(Dispatchers.Default) { Signature.of(resample(pcm, sampleRate)) }
        // Silence or noise has nothing to match; do not hit the network.
        if (signature.peaks == 0) return null
        val locale = Locale.getDefault()
        val language = locale.language.ifBlank { "en" }
        val country = locale.country.ifBlank { "US" }
        val body = withContext(Dispatchers.Default) {
            requestBody(signature, TimeZone.getDefault().id).toString()
        }
        val text = gate.withLock {
            val wait = lastRequestAtMs + REQUEST_GAP_MS - System.currentTimeMillis()
            if (wait > 0L) delay(wait)
            try {
                send(body, language, country)
            } finally {
                lastRequestAtMs = System.currentTimeMillis()
            }
        } ?: return null
        return withContext(Dispatchers.Default) {
            // Shazam answers HTTP 200 with an empty/no-track body for "no match".
            parseShazamResponse(text)
        }
    }

    private fun requestBody(signature: Signature, timeZone: String): JSONObject {
        val now = System.currentTimeMillis()
        return JSONObject()
            .put(
                "signature",
                JSONObject()
                    .put("uri", signature.uri)
                    .put("samplems", signature.sampleMillis)
                    .put("timestamp", now),
            )
            .put("timestamp", now)
            .put("timezone", timeZone)
    }

    private suspend fun send(body: String, language: String, country: String): String? =
        withContext(Dispatchers.IO) {
            val url = "$BASE_URL/$language/$country/android/-/tag/" +
                "${UUID.randomUUID().toString().uppercase(Locale.ROOT)}/${UUID.randomUUID()}"
            val httpUrl = url.toHttpUrlOrNull()?.newBuilder()
                ?.addQueryParameter("sync", "true")
                ?.addQueryParameter("webv3", "true")
                ?.addQueryParameter("sampling", "true")
                ?.addQueryParameter("connected", "")
                ?.addQueryParameter("shazamapiversion", "v3")
                ?.addQueryParameter("sharehub", "true")
                ?.addQueryParameter("video", "v3")
                ?.build()
                ?: throw ShazamRecognizeException("识别服务地址无效")
            val request = Request.Builder()
                .url(httpUrl)
                .header("User-Agent", DEFAULT_USER_AGENT)
                .header("Content-Language", "${language}_$country")
                .post(body.toRequestBody(JSON_MEDIA_TYPE))
                .build()
            try {
                http.newCall(request).execute().use { response ->
                    if (response.code == 404) return@use null
                    if (!response.isSuccessful) {
                        val message = if (response.code == 429) {
                            "识别请求过于频繁，请稍等几秒再试"
                        } else {
                            "识别服务暂时不可用（HTTP ${response.code}）"
                        }
                        throw ShazamRecognizeException(message)
                    }
                    response.body?.string()
                }
            } catch (error: CancellationException) {
                throw error
            } catch (error: ShazamRecognizeException) {
                throw error
            } catch (error: IOException) {
                throw ShazamRecognizeException("网络连接失败，请检查网络后再试", error)
            }
        }

    companion object {
        private const val BASE_URL = "https://amp.shazam.com/discovery/v5"
        private const val REQUEST_GAP_MS = 3_000L
        private const val DEFAULT_USER_AGENT = "Dalvik/2.1.0 (Linux; U; Android 14)"
        private val JSON_MEDIA_TYPE = "application/json".toMediaType()
    }
}

/** Parses Shazam's `{ "track": { ... } }` answer; returns null for a no-match answer. */
internal fun parseShazamResponse(text: String): RecognizedTrack? {
    val root = runCatching { JSONObject(text) }.getOrNull() ?: return null
    val track = root.optJSONObject("track") ?: return null
    val title = track.optString("title").trim().takeIf { it.isNotEmpty() } ?: return null
    val artist = track.optString("subtitle").trim()
    var album: String? = null
    val sections = track.optJSONArray("sections")
    if (sections != null) {
        for (i in 0 until sections.length()) {
            val section = sections.optJSONObject(i) ?: continue
            if (section.optString("type") != "SONG") continue
            val metadata = section.optJSONArray("metadata") ?: continue
            for (j in 0 until metadata.length()) {
                val entry = metadata.optJSONObject(j) ?: continue
                if (entry.optString("title") == "Album") {
                    album = entry.optString("text").trim().takeIf { it.isNotEmpty() }
                    break
                }
            }
            if (album != null) break
        }
    }
    val images = track.optJSONObject("images")
    val cover = images?.optString("coverarthq")?.trim()?.takeIf { it.isNotEmpty() }
        ?: images?.optString("coverart")?.trim()?.takeIf { it.isNotEmpty() }
    val share = track.optJSONObject("share")
    val shazamUrl = share?.optString("href")?.trim()?.takeIf { it.isNotEmpty() }
        ?: track.optString("url").trim().takeIf { it.isNotEmpty() }
    return RecognizedTrack(
        title = title,
        artist = artist,
        album = album,
        coverUrl = cover,
        shazamUrl = shazamUrl,
    )
}
