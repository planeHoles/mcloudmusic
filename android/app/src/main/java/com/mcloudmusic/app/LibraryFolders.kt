package com.mcloudmusic.app

import org.json.JSONArray
import org.json.JSONObject
import java.security.MessageDigest
import java.util.Locale

/** A user-added Quark folder shown in the Music or Video tab's folder list. */
data class LibraryFolder(val fid: String, val name: String)

/** Stable, filesystem-safe key for per-folder index files. */
internal fun folderCacheKey(fid: String): String {
    val digest = MessageDigest.getInstance("SHA-256").digest(fid.toByteArray(Charsets.UTF_8))
    return digest.take(12).joinToString("") { String.format(Locale.ROOT, "%02x", it) }
}

internal fun encodeLibraryFolders(folders: List<LibraryFolder>): String {
    val array = JSONArray()
    val seen = HashSet<String>()
    for (folder in folders) {
        val fid = folder.fid.trim()
        if (fid.isEmpty() || !seen.add(fid)) continue
        array.put(
            JSONObject()
                .put("fid", fid)
                .put("name", folder.name.trim().ifEmpty { "夸克网盘" }),
        )
    }
    return array.toString()
}

internal fun decodeLibraryFolders(raw: String): List<LibraryFolder> {
    if (raw.isBlank()) return emptyList()
    val array = runCatching { JSONArray(raw) }.getOrNull() ?: return emptyList()
    val result = ArrayList<LibraryFolder>(array.length())
    val seen = HashSet<String>()
    for (index in 0 until array.length()) {
        val obj = array.optJSONObject(index) ?: continue
        val fid = obj.optString("fid").trim()
        if (fid.isEmpty() || !seen.add(fid)) continue
        val name = obj.optString("name").trim().ifEmpty { "夸克网盘" }
        result.add(LibraryFolder(fid, name))
    }
    return result
}
