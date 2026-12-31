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

    fun saveAuthKey(value: String) {
        secrets.save(SECRET_AUTH_KEY, value.trim())
    }

    fun loadAuthKey(): String? = secrets.load(SECRET_AUTH_KEY)

    fun hasAuthKey(): Boolean = secrets.has(SECRET_AUTH_KEY)

    fun clearSecrets() {
        secrets.clearAll()
        prefs.edit().clear().apply()
    }

    companion object {
        const val DEFAULT_HOSTNAME = "mcloudmusic-android"
        const val SECRET_AUTH_KEY = "tailnet_auth_key_v1"
        const val SECRET_TARGET = "tailnet_target_v1"
    }
}
