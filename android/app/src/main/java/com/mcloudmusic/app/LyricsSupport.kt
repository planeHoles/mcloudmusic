package com.mcloudmusic.app

import android.content.Context
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.Request
import org.json.JSONArray
import java.net.URLEncoder
import java.util.Locale

/**
 * LRC parser supporting `[mm:ss]`, `[mm:ss.xx]`, `[mm:ss.xxx]`, several
 * timestamps on one line, `[offset:...]` and plain-text fallback.
 */
object LrcParser {
    private val TIME_TAG = Regex("""\[(\d{1,3}):(\d{1,2})(?:[.:](\d{1,3}))?]""")
    private val OFFSET_TAG = Regex("""\[offset:\s*([+-]?\d+)]""", RegexOption.IGNORE_CASE)
    private val META_TAG = Regex("""^\[(ti|ar|al|au|by|length|re|ve|tool|encoding|offset):.*]$""", RegexOption.IGNORE_CASE)

    fun parse(raw: String): LyricsData {
        val text = raw.removePrefix("\uFEFF").replace("\r\n", "\n").replace('\r', '\n')
        val offset = OFFSET_TAG.find(text)?.groupValues?.getOrNull(1)?.toLongOrNull() ?: 0L
        val timed = mutableListOf<LyricLine>()
        val plain = mutableListOf<LyricLine>()
        var hasTimed = false
        for (rawLine in text.lineSequence()) {
            val line = rawLine.trim()
            if (line.isEmpty()) continue
            val matches = TIME_TAG.findAll(line).toList()
            val content = TIME_TAG.replace(line, "").trim()
            if (matches.isEmpty()) {
                if (META_TAG.matches(line) || content.isEmpty()) continue
                // A plain lyric line is only used when the file has no timestamps.
                plain.add(LyricLine(null, content))
                continue
            }
            hasTimed = true
            if (content.isEmpty()) continue
            for (match in matches) {
                val minutes = match.groupValues[1].toLongOrNull() ?: 0L
                val seconds = match.groupValues[2].toLongOrNull() ?: 0L
                val fraction = match.groupValues[3]
                val fractionMs = when (fraction.length) {
                    0 -> 0L
                    1 -> (fraction.toLongOrNull() ?: 0L) * 100L
                    2 -> (fraction.toLongOrNull() ?: 0L) * 10L
                    else -> fraction.take(3).toLongOrNull() ?: 0L
                }
                val at = (minutes * 60_000L + seconds * 1_000L + fractionMs - offset).coerceAtLeast(0L)
                timed.add(LyricLine(at, content))
            }
        }
        return if (hasTimed && timed.isNotEmpty()) {
            LyricsData(
                synced = true,
                lines = timed.sortedWith(compareBy<LyricLine> { it.startMs ?: Long.MAX_VALUE }),
                source = "lrc",
            )
        } else {
            LyricsData(synced = false, lines = plain, source = if (plain.isEmpty()) "none" else "lrc-plain")
        }
    }
}

/** Lyrics resolver: folder-local `.lrc` first, then LRCLIB for Quark tracks. */
object LyricsRepository {
    private const val LRCLIB_USER_AGENT = "mcloudmusic/0.4.0 (https://github.com/planeHoles/mcloudmusic)"

    suspend fun load(snapshot: PlayerSnapshot, baseUrl: String, context: Context): LyricsData {
        if (snapshot.source != SOURCE_QUARK) {
            val id = snapshot.mediaId ?: return emptyLyrics()
            if (baseUrl.isBlank()) return emptyLyrics()
            return MCloudApi.lyrics(baseUrl, id)
        }
        val local = if (!snapshot.lyricsFid.isNullOrBlank()) {
            QuarkAssets.lyrics(context, snapshot.lyricsFid)
        } else null
        if (local != null && local.lines.isNotEmpty()) return local

        val title = snapshot.title.orEmpty()
        val artist = snapshot.artist.orEmpty()
        if (title.isNotBlank()) {
            val online = try {
                withContext(Dispatchers.IO) {
                    searchLrcLib(title, artist, (snapshot.duration / 1000L).toInt())
                }
            } catch (error: CancellationException) {
                throw error
            } catch (_: Throwable) {
                null
            }
            if (online != null && online.lines.isNotEmpty()) return online
        }
        return local ?: emptyLyrics()
    }

    private fun emptyLyrics(): LyricsData = LyricsData(synced = false, lines = emptyList(), source = "none")

    private fun searchLrcLib(title: String, artist: String, durationSec: Int): LyricsData? {
        val url = buildString {
            append("https://lrclib.net/api/search?track_name=")
            append(URLEncoder.encode(title, "UTF-8"))
            if (artist.isNotBlank()) {
                append("&artist_name=")
                append(URLEncoder.encode(artist, "UTF-8"))
            }
        }
        val request = Request.Builder()
            .url(url)
            .header("User-Agent", LRCLIB_USER_AGENT)
            .header("Accept", "application/json")
            .get()
            .build()
        QuarkRuntime.http.newCall(request).execute().use { response ->
            if (!response.isSuccessful) return null
            val array = JSONArray(response.body?.string().orEmpty())
            var best: org.json.JSONObject? = null
            var bestScore = Int.MIN_VALUE
            for (index in 0 until array.length()) {
                val item = array.optJSONObject(index) ?: continue
                val synced = item.optString("syncedLyrics", "")
                val plain = item.optString("plainLyrics", "")
                if (synced.isBlank() && plain.isBlank()) continue
                val candidateDuration = item.optDouble("duration", 0.0).toInt()
                var score = lyricCandidateScore(
                    wantedTitle = title,
                    wantedArtist = artist,
                    wantedDurationSec = durationSec,
                    candidateTitle = item.optString("trackName", ""),
                    candidateArtist = item.optString("artistName", ""),
                    candidateDurationSec = candidateDuration,
                )
                if (synced.isNotBlank()) score += 3 else score -= 2
                if (score > bestScore) {
                    bestScore = score
                    best = item
                }
            }
            val picked = best ?: return null
            val synced = picked.optString("syncedLyrics", "")
            return if (synced.isNotBlank()) {
                LrcParser.parse(synced).let { if (it.lines.isEmpty()) null else it.copy(source = "lrclib") }
            } else {
                val plain = picked.optString("plainLyrics", "")
                if (plain.isBlank()) return null
                val lines = plain.lines().map { it.trim() }.filter { it.isNotEmpty() }.map { LyricLine(null, it) }
                LyricsData(synced = false, lines = lines, source = "lrclib-plain")
            }
        }
    }
}

internal fun formatSyncTime(epochMs: Long): String {
    val formatter = java.text.SimpleDateFormat("MM-dd HH:mm", Locale.CHINA)
    return formatter.format(java.util.Date(epochMs))
}
