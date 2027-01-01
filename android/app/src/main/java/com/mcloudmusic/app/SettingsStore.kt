package com.mcloudmusic.app

import android.content.Context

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
    }
}
