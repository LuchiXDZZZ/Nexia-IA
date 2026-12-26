package com.example.data

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.nexiaPreferences by preferencesDataStore(name = "nexia_settings")

data class UserPreferences(
    val darkTheme: Boolean = true,
    val selectedMode: NexiaMode = NexiaMode.BALANCED,
)

class PreferencesRepository(private val context: Context) {
    private val darkThemeKey = booleanPreferencesKey("dark_theme")
    private val selectedModeKey = stringPreferencesKey("selected_mode")

    val preferences: Flow<UserPreferences> = context.nexiaPreferences.data.map { prefs ->
        UserPreferences(
            darkTheme = prefs[darkThemeKey] ?: true,
            selectedMode = NexiaMode.fromName(prefs[selectedModeKey]),
        )
    }

    suspend fun setDarkTheme(enabled: Boolean) {
        context.nexiaPreferences.edit { prefs ->
            prefs[darkThemeKey] = enabled
        }
    }

    suspend fun setSelectedMode(mode: NexiaMode) {
        context.nexiaPreferences.edit { prefs ->
            prefs[selectedModeKey] = mode.name
        }
    }
}
