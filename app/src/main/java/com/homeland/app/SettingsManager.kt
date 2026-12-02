package com.homeland.app

import android.content.Context
import android.content.SharedPreferences

object SettingsManager {
    private const val PREF_NAME = "homeland_settings"
    
    // Keys
    private const val KEY_AMOLED = "amoled_mode"
    private const val KEY_INCOGNITO = "incognito_mode"
    private const val KEY_AUTO_PLAY = "auto_play_next"
    private const val KEY_GLOBAL_18 = "global_18_filter"
    private const val KEY_SERVER_REGION = "server_region"
    private const val KEY_UPDATE_ALERTS = "update_alerts"
    private const val KEY_NEW_RELEASE_ALERTS = "new_release_alerts"
    private const val KEY_PARTY_ALERTS = "party_alerts"
    private const val KEY_DOWNLOAD_ALERTS = "download_alerts"
    private const val KEY_BIOMETRIC = "biometric_login"

    private fun getPrefs(context: Context): SharedPreferences {
        return context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
    }

    // --- Getters (Default values are false unless specified) ---
    fun isAmoled(context: Context) = getPrefs(context).getBoolean(KEY_AMOLED, false)
    fun isIncognito(context: Context) = getPrefs(context).getBoolean(KEY_INCOGNITO, false)
    fun isAutoPlay(context: Context) = getPrefs(context).getBoolean(KEY_AUTO_PLAY, true)
    fun isGlobal18Filter(context: Context) = getPrefs(context).getBoolean(KEY_GLOBAL_18, false)
    fun getServerRegion(context: Context) = getPrefs(context).getString(KEY_SERVER_REGION, "Global") ?: "Global"
    fun isUpdateAlerts(context: Context) = getPrefs(context).getBoolean(KEY_UPDATE_ALERTS, true)
    fun isNewReleaseAlerts(context: Context) = getPrefs(context).getBoolean(KEY_NEW_RELEASE_ALERTS, true)
    fun isPartyAlerts(context: Context) = getPrefs(context).getBoolean(KEY_PARTY_ALERTS, true)
    fun isDownloadAlerts(context: Context) = getPrefs(context).getBoolean(KEY_DOWNLOAD_ALERTS, true)
    fun isBiometric(context: Context) = getPrefs(context).getBoolean(KEY_BIOMETRIC, false)

    // --- Setters ---
    fun setAmoled(context: Context, value: Boolean) = getPrefs(context).edit().putBoolean(KEY_AMOLED, value).apply()
    fun setIncognito(context: Context, value: Boolean) = getPrefs(context).edit().putBoolean(KEY_INCOGNITO, value).apply()
    fun setAutoPlay(context: Context, value: Boolean) = getPrefs(context).edit().putBoolean(KEY_AUTO_PLAY, value).apply()
    fun setGlobal18Filter(context: Context, value: Boolean) = getPrefs(context).edit().putBoolean(KEY_GLOBAL_18, value).apply()
    fun setServerRegion(context: Context, value: String) = getPrefs(context).edit().putString(KEY_SERVER_REGION, value).apply()
    fun setUpdateAlerts(context: Context, value: Boolean) = getPrefs(context).edit().putBoolean(KEY_UPDATE_ALERTS, value).apply()
    fun setNewReleaseAlerts(context: Context, value: Boolean) = getPrefs(context).edit().putBoolean(KEY_NEW_RELEASE_ALERTS, value).apply()
    fun setPartyAlerts(context: Context, value: Boolean) = getPrefs(context).edit().putBoolean(KEY_PARTY_ALERTS, value).apply()
    fun setDownloadAlerts(context: Context, value: Boolean) = getPrefs(context).edit().putBoolean(KEY_DOWNLOAD_ALERTS, value).apply()
    fun setBiometric(context: Context, value: Boolean) = getPrefs(context).edit().putBoolean(KEY_BIOMETRIC, value).apply()

    // --- Reset ---
    fun resetAllSettings(context: Context) {
        getPrefs(context).edit().clear().apply()
    }
}
