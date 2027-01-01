package com.mcloudmusic.app

import java.nio.charset.Charset

/** Metadata embedded in an MP3 ID3v2 tag (title/artist/album/cover/lyrics). */
data class EmbeddedTags(
    val title: String? = null,
    val artist: String? = null,
    val album: String? = null,
    val coverBytes: ByteArray? = null,
    val coverMime: String? = null,
    val lyrics: String? = null,
)

/**
 * Small pure-Kotlin ID3v2.3/v2.4 reader used for remote MP3 files whose
 * folder on Quark Drive has no cover.jpg or matching .lrc. Many U-disk style
 * compilations embed the album art and proper title/artist tags inside the
 * MP3 itself while the folder only contains files named "NNN.歌手 - 歌名.mp3".
 *
 * Only the tag header and its frames are read; the audio payload is ignored.
 */
object Id3TagParser {
    private const val MAX_TAG_BYTES = 4 * 1024 * 1024

    private fun syncSafe(bytes: ByteArray, offset: Int): Int =
        ((bytes[offset].toInt() and 0x7F) shl 21) or
            ((bytes[offset + 1].toInt() and 0x7F) shl 14) or
            ((bytes[offset + 2].toInt() and 0x7F) shl 7) or
            (bytes[offset + 3].toInt() and 0x7F)

    private fun bigEndian(bytes: ByteArray, offset: Int): Int =
        ((bytes[offset].toInt() and 0xFF) shl 24) or
            ((bytes[offset + 1].toInt() and 0xFF) shl 16) or
            ((bytes[offset + 2].toInt() and 0xFF) shl 8) or
            (bytes[offset + 3].toInt() and 0xFF)

    /** Total bytes needed for the whole ID3 tag (header + frames), or null. */
    fun requiredTagBytes(bytes: ByteArray): Int? {
        if (bytes.size < 10) return null
        if (bytes[0] != 'I'.code.toByte() || bytes[1] != 'D'.code.toByte() || bytes[2] != '3'.code.toByte()) return null
        val size = syncSafe(bytes, 6)
        if (size <= 0 || size > MAX_TAG_BYTES) return null
        return 10 + size
    }

    fun parse(bytes: ByteArray): EmbeddedTags? {
        val total = requiredTagBytes(bytes) ?: return null
        val version = bytes[3].toInt() and 0xFF
        if (version != 3 && version != 4) return null
        val tagEnd = minOf(total, bytes.size)
        var pos = 10
        // Skip an extended header when present.
        val flags = bytes[5].toInt() and 0xFF
        if ((flags and 0x40) != 0 && pos + 4 <= tagEnd) {
            val extSize = if (version == 4) syncSafe(bytes, pos) else bigEndian(bytes, pos)
            val skip = if (version == 4) extSize else extSize + 4
            if (skip > 0 && pos + skip <= tagEnd) pos += skip
        }
        var title: String? = null
        var artist: String? = null
        var album: String? = null
        var coverBytes: ByteArray? = null
        var coverMime: String? = null
        var lyrics: String? = null
        while (pos + 10 <= tagEnd) {
            val id = String(bytes, pos, 4, Charsets.ISO_8859_1)
            if (id.all { it == '\u0000' }) break
            val frameSize = if (version == 4) syncSafe(bytes, pos + 4) else bigEndian(bytes, pos + 4)
            if (frameSize <= 0 || pos + 10 + frameSize > tagEnd) break
            val body = pos + 10
            val end = body + frameSize
            when (id) {
                "TIT2" -> title = decodeText(bytes, body, end, takeFirst = true)
                "TPE1" -> artist = decodeText(bytes, body, end, takeFirst = true)
                "TPE2" -> if (artist.isNullOrBlank()) artist = decodeText(bytes, body, end, takeFirst = true)
                "TALB" -> album = decodeText(bytes, body, end, takeFirst = true)
                "USLT" -> if (lyrics.isNullOrBlank()) lyrics = decodeLyricsFrame(bytes, body, end)
                "APIC" -> if (coverBytes == null) {
                    val picture = decodeApic(bytes, body, end)
                    if (picture != null) {
                        coverBytes = picture.first
                        coverMime = picture.second
                    }
                }
            }
            pos = end
        }
        if (title == null && artist == null && album == null && coverBytes == null && lyrics == null) return null
        return EmbeddedTags(
            title = title?.takeIf { it.isNotBlank() },
            artist = artist?.takeIf { it.isNotBlank() },
            album = album?.takeIf { it.isNotBlank() },
            coverBytes = coverBytes,
            coverMime = coverMime,
            lyrics = lyrics?.takeIf { it.isNotBlank() },
        )
    }

    private fun decodeSingleByte(raw: ByteArray): String {
        if (raw.isEmpty()) return ""
        if (raw.all { (it.toInt() and 0xFF) < 0x80 }) return String(raw, Charsets.ISO_8859_1)
        val gbk = runCatching { String(raw, Charset.forName("GB18030")) }.getOrNull()
        if (gbk != null && '\uFFFD' !in gbk) return gbk
        return String(raw, Charsets.ISO_8859_1)
    }

    private fun decodeEncoded(encoding: Int, raw: ByteArray): String = when (encoding) {
        0 -> decodeSingleByte(raw)
        1 -> {
            if (raw.size >= 2) {
                val b0 = raw[0].toInt() and 0xFF
                val b1 = raw[1].toInt() and 0xFF
                when {
                    b0 == 0xFF && b1 == 0xFE -> String(raw, 2, raw.size - 2, Charsets.UTF_16LE)
                    b0 == 0xFE && b1 == 0xFF -> String(raw, 2, raw.size - 2, Charsets.UTF_16BE)
                    else -> String(raw, Charsets.UTF_16)
                }
            } else String(raw, Charsets.UTF_16)
        }
        2 -> String(raw, Charsets.UTF_16BE)
        3 -> String(raw, Charsets.UTF_8)
        else -> decodeSingleByte(raw)
    }

    private fun decodeText(bytes: ByteArray, start: Int, end: Int, takeFirst: Boolean): String? {
        if (start >= end) return null
        val encoding = bytes[start].toInt() and 0xFF
        val decoded = decodeEncoded(encoding, bytes.copyOfRange(start + 1, end))
        var text = decoded.trim { it == '\u0000' || it == '\uFEFF' || it.isWhitespace() }
        if (takeFirst) text = text.substringBefore('\u0000').trim()
        return text.takeIf { it.isNotEmpty() }
    }

    private fun decodeLyricsFrame(bytes: ByteArray, start: Int, end: Int): String? {
        if (end - start < 5) return null
        val encoding = bytes[start].toInt() and 0xFF
        var pos = start + 4 // encoding + 3-byte language
        pos = skipEncodedTerminator(bytes, pos, end, encoding)
        if (pos > end) return null
        val text = decodeEncoded(encoding, bytes.copyOfRange(pos, end))
            .replace("\u0000", "")
            .trim()
        return text.takeIf { it.isNotEmpty() }
    }

    private fun skipEncodedTerminator(bytes: ByteArray, start: Int, end: Int, encoding: Int): Int {
        var pos = start
        if (encoding == 1 || encoding == 2) {
            while (pos + 1 < end) {
                if (bytes[pos].toInt() == 0 && bytes[pos + 1].toInt() == 0) return pos + 2
                pos += 2
            }
            return end
        }
        while (pos < end) {
            if (bytes[pos].toInt() == 0) return pos + 1
            pos++
        }
        return end
    }

    private fun decodeApic(bytes: ByteArray, start: Int, end: Int): Pair<ByteArray, String>? {
        if (end - start < 4) return null
        val encoding = bytes[start].toInt() and 0xFF
        var pos = start + 1
        val mimeEnd = (pos until end).firstOrNull { bytes[it].toInt() == 0 } ?: return null
        val mime = String(bytes, pos, mimeEnd - pos, Charsets.ISO_8859_1).trim().lowercase()
        pos = mimeEnd + 1
        if (pos >= end) return null
        pos++ // picture type
        pos = skipEncodedTerminator(bytes, pos, end, encoding)
        if (pos >= end) return null
        val image = bytes.copyOfRange(pos, end)
        if (image.size < 64) return null
        val actualMime = when {
            mime.startsWith("image/") -> mime
            image.size >= 3 && image[0] == 0xFF.toByte() && image[1] == 0xD8.toByte() -> "image/jpeg"
            image.size >= 8 && image[0] == 0x89.toByte() && image[1] == 'P'.code.toByte() -> "image/png"
            else -> "image/jpeg"
        }
        return image to actualMime
    }
}

/** Splits "NNN.歌手 - 歌名.mp3" style names into (artist, title). */
internal fun splitArtistAndTitle(fileName: String?): Pair<String, String>? {
    if (fileName.isNullOrBlank()) return null
    val base = fileName.substringBeforeLast('.', fileName).trim()
    val withoutTrackNumber = base.replaceFirst(Regex("""^\d{1,3}\s*[.．、\-_]\s*"""), "").trim()
    val separators = listOf(" - ", " – ", " — ", "－", "–", "—")
    for (separator in separators) {
        val index = withoutTrackNumber.indexOf(separator)
        if (index <= 0) continue
        val left = withoutTrackNumber.substring(0, index).trim()
        val right = withoutTrackNumber.substring(index + separator.length).trim()
        if (left.isNotEmpty() && right.isNotEmpty()) return cleanArtistSide(left) to right
    }
    // Many car-USB rips use "歌手-歌名" or "歌名--歌手" without spaces.
    // Only split a single hyphen outside brackets; names such as
    // "Two-Steps-From-Hell-Star-Sky" contain several hyphens and stay intact.
    val doubleDash = withoutTrackNumber.indexOf("--")
    if (doubleDash > 0) {
        val left = withoutTrackNumber.substring(0, doubleDash).trim()
        val right = withoutTrackNumber.substring(doubleDash + 2).trim()
        if (left.isNotEmpty() && right.isNotEmpty()) return cleanArtistSide(left) to right
    }
    val outsideHyphens = ArrayList<Int>()
    var depth = 0
    for (index in withoutTrackNumber.indices) {
        when (withoutTrackNumber[index]) {
            '（', '(', '【', '[' -> depth++
            '）', ')', '】', ']' -> if (depth > 0) depth--
            '-', '－' -> if (depth == 0 && index > 0) outsideHyphens.add(index)
        }
    }
    if (outsideHyphens.size == 1) {
        val index = outsideHyphens.single()
        val left = withoutTrackNumber.substring(0, index).trim()
        val right = withoutTrackNumber.substring(index + 1).trim()
        if (left.isNotEmpty() && right.isNotEmpty()) return cleanArtistSide(left) to right
    }
    return null
}

/** Strips a leading track number only when the artist side is CJK text
 *  (e.g. "6 带泪的鱼" -> "带泪的鱼"), leaving names like "08 7B" intact. */
private fun cleanArtistSide(left: String): String {
    val match = Regex("""^(\d{1,3})\s+(\S.*)$""").matchEntire(left) ?: return left
    val rest = match.groupValues[2]
    val first = rest.firstOrNull()?.code ?: return left
    return if (first > 0x2E80) rest else left
}
