package com.mcloudmusic.app

import android.content.Context
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.Request
import org.json.JSONArray
import java.net.URLEncoder
import java.util.Locale
import java.util.concurrent.TimeUnit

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

/** Lyrics resolver: folder-local `.lrc` / embedded ID3 USLT → LRCLIB. */
object LyricsRepository {
    private const val LRCLIB_USER_AGENT = "QuarkMedia/0.13.0 (https://github.com/planeHoles/mcloudmusic)"

    internal data class LyricQuery(val title: String, val artist: String, val album: String)

    suspend fun load(snapshot: PlayerSnapshot, context: Context): LyricsData {
        val local = if (!snapshot.lyricsFid.isNullOrBlank()) {
            QuarkAssets.lyrics(context, snapshot.lyricsFid)
        } else null
        if (local != null && local.lines.isNotEmpty()) return local

        // Remote MP3 files often carry ID3 title/artist/album, embedded USLT
        // lyrics and an APIC cover even when their Quark folder has no .lrc or
        // cover.jpg (e.g. "U盘车载专用" style compilations).
        val embedded = if (QuarkEmbeddedAssets.isMp3Path(snapshot.path)) {
            try {
                withContext(Dispatchers.IO) { QuarkEmbeddedAssets.tags(context, snapshot.mediaId) }
            } catch (error: CancellationException) {
                throw error
            } catch (_: Throwable) {
                null
            }
        } else null
        if (!embedded?.lyrics.isNullOrBlank()) {
            val parsed = LrcParser.parse(embedded?.lyrics.orEmpty())
            if (parsed.lines.isNotEmpty()) return parsed.copy(source = "id3")
        }

        val title = snapshot.title.orEmpty().trim()
        val artist = snapshot.artist.orEmpty().trim()
        val album = snapshot.album.orEmpty().trim()
        val durationSec = (snapshot.duration / 1000L).toInt()
        for (query in buildLyricQueries(title, artist, album, embedded)) {
            val online = try {
                withContext(Dispatchers.IO) {
                    searchLrcLib(query.title, query.artist, durationSec)
                }
            } catch (error: CancellationException) {
                throw error
            } catch (_: Throwable) {
                // A network outage/timeout will usually affect every query;
                // stop here instead of waiting through all fallback candidates.
                break
            }
            if (online != null && online.lines.isNotEmpty()) return online
        }
        return local ?: emptyLyrics()
    }

    /**
     * Builds LRCLIB queries from embedded ID3 tags, scanner metadata and
     * filename "A - B" fallbacks. The swapped query handles files tagged with
     * artist/title in reverse order (common among car-USB compilations).
     */
    internal fun buildLyricQueries(
        title: String,
        artist: String,
        album: String,
        embedded: EmbeddedTags?,
    ): List<LyricQuery> {
        val result = ArrayList<LyricQuery>()
        val seen = HashSet<Triple<String, String, String>>()
        fun add(wantedTitle: String?, wantedArtist: String?, wantedAlbum: String? = "") {
            val t = wantedTitle?.trim().orEmpty()
            if (t.isEmpty()) return
            val a = wantedArtist?.trim().orEmpty()
            val al = wantedAlbum?.trim().orEmpty()
            val key = Triple(t.lowercase(), a.lowercase(), al.lowercase())
            if (seen.add(key)) result.add(LyricQuery(t, a, al))
        }
        embedded?.let { add(it.title, it.artist, it.album) }
        add(title, artist, album)
        if (artist.isNotBlank()) add(artist, title, album)
        val parsed = splitArtistAndTitle("$title.mp3")
        if (parsed != null) {
            add(parsed.second, parsed.first, album)
            add(parsed.first, parsed.second, album)
        }
        // Last resort: search by title only when the artist is noisy/unknown.
        add(title, "", album)
        return result.take(6)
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
        val call = QuarkRuntime.http.newCall(request)
        call.timeout().timeout(8, TimeUnit.SECONDS)
        call.execute().use { response ->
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
