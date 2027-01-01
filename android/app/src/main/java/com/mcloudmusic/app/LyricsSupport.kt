package com.mcloudmusic.app

import android.content.Context
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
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

/** Lyrics resolver: folder-local `.lrc` / embedded ID3 USLT → LRCLIB → NetEase. */
object LyricsRepository {
    private const val LRCLIB_USER_AGENT = "QuarkMedia/0.14.0 (https://github.com/planeHoles/mcloudmusic)"
    private const val NETEASE_MOBILE_UA =
        "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/120.0.0.0 Mobile Safari/537.36"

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
        val queries = buildLyricQueries(title, artist, album, embedded)

        // 1) NetEase Cloud Music lyrics first: its Chinese catalogue covers
        // most popular/live/cover songs and the search+lyric endpoints answer
        // quickly in mainland China. Only public unauthenticated read
        // endpoints are used; HTTP-200 no-match returns null and the next
        // candidate/provider is tried.
        for (query in queries.take(8)) {
            val online = try {
                withContext(Dispatchers.IO) {
                    searchNetease(query.title, query.artist, durationSec)
                }
            } catch (error: CancellationException) {
                throw error
            } catch (_: Throwable) {
                break
            }
            if (online != null && online.lines.isNotEmpty()) return online
        }

        // 2) LRCLIB — open, community-maintained lyrics database; this is
        // also the fallback for users whose network cannot reach NetEase.
        for (query in queries.take(10)) {
            val online = try {
                withContext(Dispatchers.IO) {
                    searchLrcLib(query.title, query.artist, durationSec)
                }
            } catch (error: CancellationException) {
                throw error
            } catch (_: Throwable) {
                break
            }
            if (online != null && online.lines.isNotEmpty()) return online
        }
        return local ?: emptyLyrics()
    }

    /** Removes track numbers, bracketed version labels and common car-USB
     *  noise from a title before using it as a search query. */
    internal fun cleanTrackTitle(raw: String): String {
        var value = raw.trim()
        value = value.replaceFirst(Regex("""^\d{1,3}\s*[.．、\-_]\s*"""), "").trim()
        value = value.replace(Regex("""[（(【\[].*?[）)】\]]"""), " ").trim()
        value = value.replace(Regex("""\s*[-_]\s*Muse\d*\s*$""", RegexOption.IGNORE_CASE), "").trim()
        value = value.replace(Regex("""\s+"""), " ").trim()
        return value.ifEmpty { raw.trim() }
    }

    internal fun cleanArtist(raw: String): String {
        var value = raw.trim()
        val match = Regex("""^(\d{1,3})\s+(\S.*)$""").matchEntire(value)
        if (match != null) {
            val rest = match.groupValues[2]
            val first = rest.firstOrNull()?.code ?: 0
            if (first > 0x2E80) value = rest
        }
        value = value.replace(Regex("""[（(【\[].*?[）)】\]]"""), " ").trim()
        return value.replace(Regex("""\s+"""), " ").trim().ifEmpty { raw.trim() }
    }

    /**
     * Builds lyric search queries from embedded ID3 tags, scanner metadata,
     * filename "A - B" fallbacks and cleaned title variants. Swapped queries
     * handle files tagged with artist/title in reverse order. Title-only
     * queries are only emitted when the artist looks like a folder/category
     * label, since searching a popular title without an artist often returns
     * lyrics for a different song with the same name.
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
        fun addPair(rawTitle: String?, rawArtist: String?, rawAlbum: String?) {
            val tt = rawTitle?.trim().orEmpty()
            if (tt.isEmpty()) return
            val aa = rawArtist?.trim().orEmpty()
            val alb = rawAlbum?.trim().orEmpty()
            val ct = cleanTrackTitle(tt)
            val ca = cleanArtist(aa)
            add(tt, aa, alb)
            if (ct != tt) add(ct, aa, alb)
            if (aa.isNotBlank()) {
                add(aa, tt, alb)
                if (ct != tt) add(aa, ct, alb)
                if (ca != aa && ca.isNotBlank()) {
                    add(tt, ca, alb)
                    if (ct != tt) add(ct, ca, alb)
                    add(ca, tt, alb)
                    if (ct != tt) add(ca, ct, alb)
                }
            }
            val parsed = splitArtistAndTitle("$tt.mp3")
            if (parsed != null) {
                val pt = cleanTrackTitle(parsed.second)
                val pa = cleanArtist(parsed.first)
                add(parsed.second, parsed.first, alb)
                add(parsed.first, parsed.second, alb)
                add(pt, pa, alb)
                add(pa, pt, alb)
            }
            val unreliableArtist = aa.isBlank() ||
                normalizeForMatch(aa) == normalizeForMatch(alb) ||
                normalizeForMatch(aa) == normalizeForMatch(tt)
            if (unreliableArtist) {
                add(tt, "", alb)
                if (ct != tt) add(ct, "", alb)
            }
        }
        embedded?.let { addPair(it.title, it.artist, it.album) }
        addPair(title, artist, album)
        return result.take(12)
    }

    private fun emptyLyrics(): LyricsData = LyricsData(synced = false, lines = emptyList(), source = "none")

    private fun titlesMatch(wantedTitle: String, candidateTitle: String): Boolean {
        val wanted = normalizeForMatch(cleanTrackTitle(wantedTitle))
        val candidate = normalizeForMatch(cleanTrackTitle(candidateTitle))
        return wanted.isNotEmpty() && wanted == candidate
    }

    private fun artistsMatch(wantedArtist: String, candidateArtist: String): Boolean {
        val wanted = normalizeForMatch(cleanArtist(wantedArtist)).replace('和', '与')
        if (wanted.isEmpty()) return true
        val candidate = normalizeForMatch(cleanArtist(candidateArtist)).replace('和', '与')
        if (candidate.isEmpty()) return false
        return candidate == wanted || candidate.contains(wanted) || wanted.contains(candidate)
    }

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
            var best: JSONObject? = null
            var bestScore = Int.MIN_VALUE
            for (index in 0 until array.length()) {
                val item = array.optJSONObject(index) ?: continue
                val synced = item.optString("syncedLyrics", "")
                val plain = item.optString("plainLyrics", "")
                if (synced.isBlank() && plain.isBlank()) continue
                val candidateDuration = item.optDouble("duration", 0.0).toInt()
                val candidateTitle = item.optString("trackName", "")
                val candidateArtist = item.optString("artistName", "")
                if (!titlesMatch(title, candidateTitle)) continue
                if (artist.isNotBlank() && !artistsMatch(artist, candidateArtist)) continue
                var score = lyricCandidateScore(
                    wantedTitle = title,
                    wantedArtist = artist,
                    wantedDurationSec = durationSec,
                    candidateTitle = candidateTitle,
                    candidateArtist = candidateArtist,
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

    private fun searchNetease(title: String, artist: String, durationSec: Int): LyricsData? {
        if (title.isBlank()) return null
        val keyword = listOf(artist, title).filter { it.isNotBlank() }.joinToString(" ")
        val searchUrl = "https://music.163.com/api/search/get?s=" + URLEncoder.encode(keyword, "UTF-8") +
            "&type=1&offset=0&total=true&limit=5"
        val searchRequest = Request.Builder()
            .url(searchUrl)
            .header("User-Agent", NETEASE_MOBILE_UA)
            .header("Referer", "https://music.163.com/")
            .header("Accept", "application/json, text/plain, */*")
            .get()
            .build()
        val searchCall = QuarkRuntime.http.newCall(searchRequest)
        searchCall.timeout().timeout(6, TimeUnit.SECONDS)
        var bestId = 0L
        searchCall.execute().use { response ->
            if (!response.isSuccessful) return null
            val root = runCatching { JSONObject(response.body?.string().orEmpty()) }.getOrNull() ?: return null
            val songs = root.optJSONObject("result")?.optJSONArray("songs") ?: return null
            var bestScore = Int.MIN_VALUE
            for (index in 0 until songs.length()) {
                val song = songs.optJSONObject(index) ?: continue
                val songName = song.optString("name")
                val artistsArray = song.optJSONArray("artists")
                val artistNames = buildList {
                    if (artistsArray != null) {
                        for (i in 0 until artistsArray.length()) {
                            artistsArray.optJSONObject(i)?.optString("name")?.takeIf { it.isNotBlank() }?.let { add(it) }
                        }
                    }
                }.joinToString(" / ")
                val candidateDuration = (song.optLong("duration", 0L) / 1000L).toInt()
                if (!titlesMatch(title, songName)) continue
                if (artist.isNotBlank() && !artistsMatch(artist, artistNames)) continue
                val score = lyricCandidateScore(
                    wantedTitle = title,
                    wantedArtist = artist,
                    wantedDurationSec = durationSec,
                    candidateTitle = songName,
                    candidateArtist = artistNames,
                    candidateDurationSec = candidateDuration,
                )
                if (score > bestScore) {
                    bestScore = score
                    bestId = song.optLong("id", 0L)
                }
            }
        }
        if (bestId <= 0L) return null
        val lyricRequest = Request.Builder()
            .url("https://music.163.com/api/song/lyric?id=$bestId&lv=-1&kv=-1&tv=-1")
            .header("User-Agent", NETEASE_MOBILE_UA)
            .header("Referer", "https://music.163.com/")
            .header("Accept", "application/json, text/plain, */*")
            .get()
            .build()
        val lyricCall = QuarkRuntime.http.newCall(lyricRequest)
        lyricCall.timeout().timeout(6, TimeUnit.SECONDS)
        lyricCall.execute().use { response ->
            if (!response.isSuccessful) return null
            val root = runCatching { JSONObject(response.body?.string().orEmpty()) }.getOrNull() ?: return null
            val lrc = root.optJSONObject("lrc")?.optString("lyric").orEmpty()
            if (lrc.isBlank()) return null
            val parsed = LrcParser.parse(lrc)
            return if (parsed.lines.isNotEmpty()) parsed.copy(source = "netease") else null
        }
    }
}

internal fun formatSyncTime(epochMs: Long): String {
    val formatter = java.text.SimpleDateFormat("MM-dd HH:mm", Locale.CHINA)
    return formatter.format(java.util.Date(epochMs))
}
