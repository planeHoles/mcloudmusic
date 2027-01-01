package com.mcloudmusic.app

import android.content.Context

class SettingsStore(context: Context) {
    private val prefs = context.getSharedPreferences("mcloud_settings", Context.MODE_PRIVATE)
    val secrets = EncryptedSecretStore(context)

    var target: String
        get() = secrets.load(SECRET_TARGET) ?: ""
        set(value) {
            val trimmed = value.trim()
            if (trimmed.isEmpty()) secrets.remove(SECRET_TARGET) else secrets.save(SECRET_TARGET, trimmed)
        }

    var controlUrl: String
        get() = prefs.getString("control_url", "") ?: ""
        set(value) {
            prefs.edit().putString("control_url", value.trim()).apply()
        }

    var hostname: String
        get() = prefs.getString("hostname", DEFAULT_HOSTNAME) ?: DEFAULT_HOSTNAME
        set(value) {
            prefs.edit().putString("hostname", value.trim().ifEmpty { DEFAULT_HOSTNAME }).apply()
        }

    /** "navidrome" (embedded Tailscale private library) or "quark" (direct cloud drive). */
    var sourceMode: String
        get() = prefs.getString("source_mode", SOURCE_NAVIDROME) ?: SOURCE_NAVIDROME
        set(value) {
            prefs.edit().putString("source_mode", value.trim().ifEmpty { SOURCE_NAVIDROME }).apply()
        }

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

    fun saveAuthKey(value: String) {
        secrets.save(SECRET_AUTH_KEY, value.trim())
    }

    fun loadAuthKey(): String? = secrets.load(SECRET_AUTH_KEY)

    fun hasAuthKey(): Boolean = secrets.has(SECRET_AUTH_KEY)

    fun clearSecrets() {
        secrets.clearAll()
        prefs.edit().clear().apply()
    }

    /** Clears only the embedded Tailscale pairing, keeping the Quark login. */
    fun clearTailnet() {
        secrets.remove(SECRET_AUTH_KEY)
        secrets.remove(SECRET_TARGET)
        prefs.edit().remove("control_url").remove("hostname").apply()
    }

    companion object {
        const val DEFAULT_HOSTNAME = "mcloudmusic-android"
        const val SECRET_AUTH_KEY = "tailnet_auth_key_v1"
        const val SECRET_TARGET = "tailnet_target_v1"
        const val SECRET_QUARK_COOKIE = "quark_cookie_v1"
    }
}
