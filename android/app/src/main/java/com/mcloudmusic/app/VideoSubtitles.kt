package com.mcloudmusic.app

import android.content.Context
import android.net.Uri
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

data class SubtitleCue(val startMs: Long, val endMs: Long, val text: String)

/**
 * Lightweight SRT / WebVTT / ASS-SSA parser used for the video player's
 * on-screen subtitle overlay. Keeping the subtitle rendering in Compose lets
 * us use the same LXGW WenKai lyric typeface and a consistent glass-friendly
 * caption style in both portrait and landscape.
 */
object VideoSubtitleParser {
    private val TIMESTAMP = Regex("""(?:(\d{1,2}):)?(\d{1,2}):(\d{2})[.,](\d{1,3})""")
    private val TAG = Regex("""<[^>]+>""")
    private val ASS_OVERRIDE = Regex("""\{[^}]*\}""")

    fun parse(raw: String, fileName: String?): List<SubtitleCue> {
        val text = raw.removePrefix("\uFEFF").replace("\r\n", "\n").replace('\r', '\n')
        return when (fileName?.substringAfterLast('.', "")?.lowercase()) {
            "ass", "ssa" -> parseAss(text)
            "vtt" -> parseCueBlocks(text, isVtt = true)
            else -> parseCueBlocks(text, isVtt = false)
        }.sortedBy { it.startMs }
    }

    private fun parseTimestamp(value: String): Long? {
        val match = TIMESTAMP.find(value.trim()) ?: return null
        val hours = match.groupValues[1].toLongOrNull() ?: 0L
        val minutes = match.groupValues[2].toLongOrNull() ?: 0L
        val seconds = match.groupValues[3].toLongOrNull() ?: 0L
        val fraction = match.groupValues[4]
        val millis = when (fraction.length) {
            1 -> fraction.toLongOrNull()?.times(100L) ?: 0L
            2 -> fraction.toLongOrNull()?.times(10L) ?: 0L
            else -> fraction.take(3).toLongOrNull() ?: 0L
        }
        return ((hours * 60L + minutes) * 60L + seconds) * 1000L + millis
    }

    private fun parseCueBlocks(raw: String, isVtt: Boolean): List<SubtitleCue> {
        val lines = raw.split('\n')
        val cues = mutableListOf<SubtitleCue>()
        var index = 0
        while (index < lines.size) {
            val line = lines[index].trim()
            if (line.isEmpty()) {
                index++
                continue
            }
            if (line.startsWith("NOTE", ignoreCase = true) || line.startsWith("STYLE", ignoreCase = true) || line == "WEBVTT") {
                index++
                while (index < lines.size && lines[index].isNotBlank()) index++
                continue
            }
            val arrow = line.indexOf("-->")
            if (arrow < 0) {
                index++
                continue
            }
            val start = parseTimestamp(line.substring(0, arrow))
            val end = parseTimestamp(line.substring(arrow + 3))
            index++
            val textLines = mutableListOf<String>()
            while (index < lines.size && lines[index].isNotBlank()) {
                textLines.add(TAG.replace(lines[index].trim(), "").trim())
                index++
            }
            if (start == null || end == null || end <= start) continue
            val caption = textLines.joinToString("\n").trim()
            if (caption.isNotEmpty()) {
                cues.add(SubtitleCue(start, end, decodeEntities(caption)))
            }
        }
        if (isVtt) {
            // The same block format covers WebVTT cue timing; numeric identifiers
            // and NOTE/STYLE blocks are already skipped above.
        }
        return cues
    }

    private fun parseAss(raw: String): List<SubtitleCue> {
        val cues = mutableListOf<SubtitleCue>()
        for (line in raw.lineSequence()) {
            val trimmed = line.trim()
            if (!trimmed.startsWith("Dialogue:", ignoreCase = true)) continue
            val fields = trimmed.substringAfter(':').split(',', limit = 10).map { it.trim() }
            if (fields.size < 10) continue
            val start = parseTimestamp(fields[1]) ?: continue
            val end = parseTimestamp(fields[2]) ?: continue
            val caption = ASS_OVERRIDE.replace(fields[9], "").replace("\\N", "\n").replace("\\n", "\n").trim()
            if (caption.isNotEmpty() && end > start) cues.add(SubtitleCue(start, end, caption))
        }
        return cues
    }

    private fun decodeEntities(text: String): String = text
        .replace("&amp;", "&")
        .replace("&lt;", "<")
        .replace("&gt;", ">")
        .replace("&nbsp;", " ")
}

/** Loads a folder-local Quark subtitle or a user-picked local content URI. */
internal suspend fun loadVideoSubtitleText(context: Context, video: VideoItem, localUri: Uri?): String? =
    withContext(Dispatchers.IO) {
        try {
            if (localUri != null) {
                return@withContext context.contentResolver.openInputStream(localUri)?.use { stream ->
                    stream.readBytes().toString(Charsets.UTF_8)
                }
            }
            val fid = video.subtitleFid?.takeIf { it.isNotBlank() } ?: return@withContext null
            val dir = File(context.filesDir, "quark-subtitles").apply { mkdirs() }
            val cache = File(dir, "${fid}.sub")
            if (cache.isFile && cache.length() > 0L) return@withContext cache.readText(Charsets.UTF_8)
            val cookie = QuarkRuntime.cookie
            if (cookie.isBlank()) return@withContext null
            val bytes = QuarkRuntime.client.fetchAsset(cookie, fid, maxBytes = 8 * 1024 * 1024)
            val tmp = File(dir, "${fid}.sub.tmp")
            tmp.writeBytes(bytes)
            if (!tmp.renameTo(cache)) {
                cache.writeBytes(bytes)
                tmp.delete()
            }
            String(bytes, Charsets.UTF_8)
        } catch (_: Throwable) {
            null
        }
    }
