package com.anantyan.wavault.core.datastore

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import com.anantyan.wavault.core.model.MAX_FONT_SCALE
import com.anantyan.wavault.core.model.MIN_FONT_SCALE
import com.anantyan.wavault.core.model.ThemeMode
import com.anantyan.wavault.core.model.UserPreferences
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import java.io.IOException
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class UserPreferencesDataSource @Inject constructor(
    private val dataStore: DataStore<Preferences>,
) {
    val preferences: Flow<UserPreferences> = dataStore.data
        .catch { exception ->
            if (exception is IOException) {
                emit(emptyPreferences())
            } else {
                throw exception
            }
        }
        .map { prefs ->
            val themeName = prefs[KEY_THEME_MODE]
            val themeMode = themeName
                ?.let { runCatching { ThemeMode.valueOf(it) }.getOrNull() }
                ?: ThemeMode.SYSTEM

            UserPreferences(
                themeMode = themeMode,
                dynamicColor = prefs[KEY_DYNAMIC_COLOR] ?: false,
                fontScale = (prefs[KEY_FONT_SCALE] ?: 1.0f).coerceIn(MIN_FONT_SCALE, MAX_FONT_SCALE),
                biometricLockEnabled = prefs[KEY_BIOMETRIC_LOCK_ENABLED] ?: false,
                ownerPhoneNumber = prefs[KEY_OWNER_PHONE_NUMBER].orEmpty(),
                ownerDisplayName = prefs[KEY_OWNER_DISPLAY_NAME].orEmpty(),
            )
        }

    suspend fun setThemeMode(mode: ThemeMode) {
        dataStore.edit { prefs ->
            prefs[KEY_THEME_MODE] = mode.name
        }
    }

    suspend fun setDynamicColor(enabled: Boolean) {
        dataStore.edit { prefs ->
            prefs[KEY_DYNAMIC_COLOR] = enabled
        }
    }

    suspend fun setFontScale(scale: Float) {
        dataStore.edit { prefs ->
            prefs[KEY_FONT_SCALE] = scale.coerceIn(MIN_FONT_SCALE, MAX_FONT_SCALE)
        }
    }

    suspend fun setBiometricLockEnabled(enabled: Boolean) {
        dataStore.edit { prefs ->
            prefs[KEY_BIOMETRIC_LOCK_ENABLED] = enabled
        }
    }

    suspend fun setOwnerIdentity(phoneNumber: String, displayName: String) {
        dataStore.edit { prefs ->
            prefs[KEY_OWNER_PHONE_NUMBER] = phoneNumber.trim()
            prefs[KEY_OWNER_DISPLAY_NAME] = displayName.trim()
        }
    }

    private companion object {
        val KEY_THEME_MODE = stringPreferencesKey("theme_mode")
        val KEY_DYNAMIC_COLOR = booleanPreferencesKey("dynamic_color")
        val KEY_FONT_SCALE = floatPreferencesKey("font_scale")
        val KEY_BIOMETRIC_LOCK_ENABLED = booleanPreferencesKey("biometric_lock_enabled")
        val KEY_OWNER_PHONE_NUMBER = stringPreferencesKey("owner_phone_number")
        val KEY_OWNER_DISPLAY_NAME = stringPreferencesKey("owner_display_name")
    }
}
