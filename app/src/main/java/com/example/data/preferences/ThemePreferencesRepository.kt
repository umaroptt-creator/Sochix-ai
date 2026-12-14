package com.example.data.preferences

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.model.ThemeMode
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.sochixDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "sochix_preferences"
)

class ThemePreferencesRepository(private val context: Context) {
    private val themeKey = stringPreferencesKey("theme_mode")
    private val markdownEnabledKey = booleanPreferencesKey("markdown_enabled")

    val themeMode: Flow<ThemeMode> = context.sochixDataStore.data.map { prefs ->
        val raw = prefs[themeKey]
        runCatching { if (raw != null) ThemeMode.valueOf(raw) else ThemeMode.SYSTEM }
            .getOrDefault(ThemeMode.SYSTEM)
    }

    val markdownEnabled: Flow<Boolean> = context.sochixDataStore.data.map { prefs ->
        prefs[markdownEnabledKey] ?: true
    }

    suspend fun setThemeMode(mode: ThemeMode) {
        context.sochixDataStore.edit { prefs ->
            prefs[themeKey] = mode.name
        }
    }

    suspend fun setMarkdownEnabled(enabled: Boolean) {
        context.sochixDataStore.edit { prefs ->
            prefs[markdownEnabledKey] = enabled
        }
    }
}
