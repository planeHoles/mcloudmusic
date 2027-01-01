package com.mcloudmusic.app

import android.content.Context
import org.json.JSONObject

/** Quark-only client preferences. Credentials live encrypted in Keystore. */
class SettingsStore(context: Context) {
    private val prefs = context.getSharedPreferences("mcloud_settings", Context.MODE_PRIVATE)
    val secrets = EncryptedSecretStore(context)

    /** "dark" (Ember), "light" (Morning) or "ocean" (Tidal). */
    var themeMode: String
        get() = prefs.getString("theme_mode", "dark") ?: "dark"
        set(value) {
            prefs.edit().putString("theme_mode", value.trim().ifEmpty { "dark" }).apply()
        }

    /** Quark session cookie: encrypted at rest with Android Keystore AES-256-GCM. */
    var quarkCookie: String
        get() = secrets.load(SECRET_QUARK_COOKIE) ?: ""
        set(value) {
            val trimmed = value.trim()
            if (trimmed.isEmpty()) secrets.remove(SECRET_QUARK_COOKIE) else secrets.save(SECRET_QUARK_COOKIE, trimmed)
        }

    var quarkRootFid: String
        get() = prefs.getString("quark_root_fid", "") ?: ""
        set(value) {
            prefs.edit().putString("quark_root_fid", value.trim()).apply()
        }

    var quarkRootName: String
        get() = prefs.getString("quark_root_name", "") ?: ""
        set(value) {
            prefs.edit().putString("quark_root_name", value.trim()).apply()
        }

    /**
     * Music folders shown as a list in the Music tab. The legacy single-root
     * settings above are migrated on first read.
     */
    var musicFolders: List<LibraryFolder>
        get() = readFolders("music_folders", "quark_root_fid", "quark_root_name")
        set(value) {
            prefs.edit()
                .putString("music_folders", encodeLibraryFolders(value))
                .remove("quark_root_fid")
                .remove("quark_root_name")
                .apply()
        }

    var videoRootFid: String
        get() = prefs.getString("video_root_fid", "") ?: ""
        set(value) {
            prefs.edit().putString("video_root_fid", value.trim()).apply()
        }

    var videoRootName: String
        get() = prefs.getString("video_root_name", "") ?: ""
        set(value) {
            prefs.edit().putString("video_root_name", value.trim()).apply()
        }

    /** Video folders shown as a list in the Video tab, independent of music. */
    var videoFolders: List<LibraryFolder>
        get() = readFolders("video_folders", "video_root_fid", "video_root_name")
        set(value) {
            prefs.edit()
                .putString("video_folders", encodeLibraryFolders(value))
                .remove("video_root_fid")
                .remove("video_root_name")
                .apply()
        }

    /** Swipe-to-delete overlay style: clear / shimmer / frost / drop. */
    var deleteGlassStyle: String
        get() = prefs.getString("delete_glass_style", "drop") ?: "drop"
        set(value) {
            prefs.edit().putString("delete_glass_style", value.trim().ifEmpty { "drop" }).apply()
        }

    /**
     * Files hidden locally via "从列表移除" (never deleted from Quark Drive).
     * Persisted per imported folder FID so a restart or cloud re-scan keeps
     * them hidden, while removing and re-importing that folder restores them.
     */
    fun hiddenMusicIds(folderFid: String): Set<String> =
        readHiddenIds(HIDDEN_MUSIC_KEY)[folderFid.trim()].orEmpty()

    fun hideMusic(folderFid: String, trackId: String) {
        val folder = folderFid.trim()
        val track = trackId.trim()
        if (folder.isEmpty() || track.isEmpty()) return
        synchronized(hiddenLock) {
            val map = readHiddenIds(HIDDEN_MUSIC_KEY).toMutableMap()
            map[folder] = map[folder].orEmpty() + track
            writeHiddenIds(HIDDEN_MUSIC_KEY, map)
        }
    }

    fun clearHiddenMusic(folderFid: String) {
        val folder = folderFid.trim()
        if (folder.isEmpty()) return
        synchronized(hiddenLock) {
            val map = readHiddenIds(HIDDEN_MUSIC_KEY).toMutableMap()
            if (map.remove(folder) != null) writeHiddenIds(HIDDEN_MUSIC_KEY, map)
        }
    }

    fun clearAllHiddenMusic() {
        synchronized(hiddenLock) {
            prefs.edit().remove(HIDDEN_MUSIC_KEY).apply()
        }
    }

    fun hiddenVideoIds(folderFid: String): Set<String> =
        readHiddenIds(HIDDEN_VIDEO_KEY)[folderFid.trim()].orEmpty()

    fun hideVideo(folderFid: String, videoId: String) {
        val folder = folderFid.trim()
        val video = videoId.trim()
        if (folder.isEmpty() || video.isEmpty()) return
        synchronized(hiddenLock) {
            val map = readHiddenIds(HIDDEN_VIDEO_KEY).toMutableMap()
            map[folder] = map[folder].orEmpty() + video
            writeHiddenIds(HIDDEN_VIDEO_KEY, map)
        }
    }

    fun clearHiddenVideo(folderFid: String) {
        val folder = folderFid.trim()
        if (folder.isEmpty()) return
        synchronized(hiddenLock) {
            val map = readHiddenIds(HIDDEN_VIDEO_KEY).toMutableMap()
            if (map.remove(folder) != null) writeHiddenIds(HIDDEN_VIDEO_KEY, map)
        }
    }

    fun clearAllHiddenVideos() {
        synchronized(hiddenLock) {
            prefs.edit().remove(HIDDEN_VIDEO_KEY).apply()
        }
    }

    private fun readHiddenIds(key: String): Map<String, Set<String>> {
        val raw = prefs.getString(key, null) ?: return emptyMap()
        return runCatching {
            val root = JSONObject(raw)
            val result = LinkedHashMap<String, Set<String>>()
            val folderNames = root.keys()
            while (folderNames.hasNext()) {
                val folder = folderNames.next()
                val ids = root.optJSONArray(folder) ?: continue
                val set = LinkedHashSet<String>()
                for (index in 0 until ids.length()) {
                    val id = ids.optString(index).trim()
                    if (id.isNotEmpty()) set.add(id)
                }
                if (set.isNotEmpty()) result[folder] = set
            }
            result
        }.getOrDefault(emptyMap())
    }

    private fun writeHiddenIds(key: String, value: Map<String, Set<String>>) {
        if (value.isEmpty()) {
            prefs.edit().remove(key).apply()
            return
        }
        val root = JSONObject()
        for ((folder, ids) in value) {
            if (ids.isEmpty()) continue
            val array = org.json.JSONArray()
            ids.sorted().forEach { array.put(it) }
            root.put(folder, array)
        }
        prefs.edit().putString(key, root.toString()).apply()
    }

    private fun readFolders(listKey: String, legacyFidKey: String, legacyNameKey: String): List<LibraryFolder> {
        val stored = prefs.getString(listKey, null)
        if (stored != null) return decodeLibraryFolders(stored)
        val fid = prefs.getString(legacyFidKey, "").orEmpty().trim()
        if (fid.isEmpty()) return emptyList()
        val name = prefs.getString(legacyNameKey, "").orEmpty().trim().ifEmpty { "夸克网盘" }
        return listOf(LibraryFolder(fid, name))
    }

    companion object {
        const val SECRET_QUARK_COOKIE = "quark_cookie_v1"
        private const val HIDDEN_MUSIC_KEY = "hidden_music_by_folder_v1"
        private const val HIDDEN_VIDEO_KEY = "hidden_video_by_folder_v1"
        private val hiddenLock = Any()
    }
}
