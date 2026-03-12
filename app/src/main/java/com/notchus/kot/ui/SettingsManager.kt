package com.notchus.kot.ui

import android.content.Context
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class SettingsManager @Inject constructor(
    @ApplicationContext private val context: Context
) {
    private val masterKey = MasterKey.Builder(context)
        .setKeyScheme(MasterKey.KeyScheme.AES256_GCM)
        .build()

    private val securePrefs = EncryptedSharedPreferences.create(
        context,
        "notchus_secure_prefs",
        masterKey,
        EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
        EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM
    )

    private val prefs = context.getSharedPreferences("notchus_prefs", Context.MODE_PRIVATE)

    fun getApiKey(): String? = securePrefs.getString("claude_api_key", null)

    fun setApiKey(key: String) {
        securePrefs.edit().putString("claude_api_key", key).apply()
    }

    fun getAiMode(): String = prefs.getString("ai_mode", "auto") ?: "auto"

    fun setAiMode(mode: String) {
        prefs.edit().putString("ai_mode", mode).apply()
    }

    fun getPomodoroDuration(): Int = prefs.getInt("pomodoro_duration", 25)

    fun setPomodoroDuration(minutes: Int) {
        prefs.edit().putInt("pomodoro_duration", minutes).apply()
    }
}
