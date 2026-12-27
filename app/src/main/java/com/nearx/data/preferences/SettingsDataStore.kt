package com.nearx.data.preferences

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.nearx.domain.model.AccentColor
import com.nearx.domain.model.AppSettings
import com.nearx.domain.model.ThemeMode
import com.nearx.domain.model.UserProfile
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import javax.inject.Inject
import javax.inject.Singleton

private val Context.nearxDataStore by preferencesDataStore(name = "nearx_settings")

@Singleton
class SettingsDataStore @Inject constructor(
    @ApplicationContext private val context: Context
) {
    private val json = Json { ignoreUnknownKeys = true }

    val settings: Flow<AppSettings> = context.nearxDataStore.data.map { prefs ->
        AppSettings(
            onboardingCompleted = prefs[KEY_ONBOARDING] ?: false,
            themeMode = runCatching {
                ThemeMode.valueOf(prefs[KEY_THEME] ?: ThemeMode.DARK.name)
            }.getOrDefault(ThemeMode.DARK),
            accentColor = runCatching {
                AccentColor.valueOf(prefs[KEY_ACCENT] ?: AccentColor.VIOLET.name)
            }.getOrDefault(AccentColor.VIOLET),
            chatWallpaper = prefs[KEY_WALLPAPER] ?: "minimal",
            maxFileSizeMb = prefs[KEY_MAX_FILE_MB] ?: 50,
            autoAcceptFromPaired = prefs[KEY_AUTO_ACCEPT] ?: true,
            readReceiptsEnabled = prefs[KEY_READ_RECEIPTS] ?: true,
            typingIndicatorsEnabled = prefs[KEY_TYPING] ?: true,
            bleDiscoverable = prefs[KEY_BLE_DISCOVERABLE] ?: true,
            notificationsEnabled = prefs[KEY_NOTIFICATIONS] ?: true,
            hapticsEnabled = prefs[KEY_HAPTICS] ?: true,
            retentionDays = prefs[KEY_RETENTION_DAYS] ?: 0
        )
    }

    val userProfile: Flow<UserProfile?> = context.nearxDataStore.data.map { prefs ->
        val raw = prefs[KEY_PROFILE_JSON] ?: return@map null
        runCatching { json.decodeFromString<UserProfile>(raw) }.getOrNull()
    }

    suspend fun saveProfile(profile: UserProfile) {
        context.nearxDataStore.edit { prefs ->
            prefs[KEY_PROFILE_JSON] = json.encodeToString(profile)
        }
    }

    suspend fun updateSettings(transform: (AppSettings) -> AppSettings) {
        context.nearxDataStore.edit { prefs ->
            val current = AppSettings(
                onboardingCompleted = prefs[KEY_ONBOARDING] ?: false,
                themeMode = runCatching {
                    ThemeMode.valueOf(prefs[KEY_THEME] ?: ThemeMode.DARK.name)
                }.getOrDefault(ThemeMode.DARK),
                accentColor = runCatching {
                    AccentColor.valueOf(prefs[KEY_ACCENT] ?: AccentColor.VIOLET.name)
                }.getOrDefault(AccentColor.VIOLET),
                chatWallpaper = prefs[KEY_WALLPAPER] ?: "minimal",
                maxFileSizeMb = prefs[KEY_MAX_FILE_MB] ?: 50,
                autoAcceptFromPaired = prefs[KEY_AUTO_ACCEPT] ?: true,
                readReceiptsEnabled = prefs[KEY_READ_RECEIPTS] ?: true,
                typingIndicatorsEnabled = prefs[KEY_TYPING] ?: true,
                bleDiscoverable = prefs[KEY_BLE_DISCOVERABLE] ?: true,
                notificationsEnabled = prefs[KEY_NOTIFICATIONS] ?: true,
                hapticsEnabled = prefs[KEY_HAPTICS] ?: true,
                retentionDays = prefs[KEY_RETENTION_DAYS] ?: 0
            )
            val next = transform(current)
            prefs[KEY_ONBOARDING] = next.onboardingCompleted
            prefs[KEY_THEME] = next.themeMode.name
            prefs[KEY_ACCENT] = next.accentColor.name
            prefs[KEY_WALLPAPER] = next.chatWallpaper
            prefs[KEY_MAX_FILE_MB] = next.maxFileSizeMb
            prefs[KEY_AUTO_ACCEPT] = next.autoAcceptFromPaired
            prefs[KEY_READ_RECEIPTS] = next.readReceiptsEnabled
            prefs[KEY_TYPING] = next.typingIndicatorsEnabled
            prefs[KEY_BLE_DISCOVERABLE] = next.bleDiscoverable
            prefs[KEY_NOTIFICATIONS] = next.notificationsEnabled
            prefs[KEY_HAPTICS] = next.hapticsEnabled
            prefs[KEY_RETENTION_DAYS] = next.retentionDays
        }
    }

    suspend fun clearAll() {
        context.nearxDataStore.edit { it.clear() }
    }

    companion object {
        private val KEY_ONBOARDING = booleanPreferencesKey("onboarding_completed")
        private val KEY_THEME = stringPreferencesKey("theme_mode")
        private val KEY_ACCENT = stringPreferencesKey("accent_color")
        private val KEY_WALLPAPER = stringPreferencesKey("chat_wallpaper")
        private val KEY_MAX_FILE_MB = intPreferencesKey("max_file_mb")
        private val KEY_AUTO_ACCEPT = booleanPreferencesKey("auto_accept_paired")
        private val KEY_READ_RECEIPTS = booleanPreferencesKey("read_receipts")
        private val KEY_TYPING = booleanPreferencesKey("typing_indicators")
        private val KEY_BLE_DISCOVERABLE = booleanPreferencesKey("ble_discoverable")
        private val KEY_NOTIFICATIONS = booleanPreferencesKey("notifications_enabled")
        private val KEY_HAPTICS = booleanPreferencesKey("haptics_enabled")
        private val KEY_RETENTION_DAYS = intPreferencesKey("retention_days")
        private val KEY_PROFILE_JSON = stringPreferencesKey("user_profile_json")
    }
}
