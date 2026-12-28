package com.voicall.voicecall.data

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

private val Context.themeDataStore by preferencesDataStore(name = "voicall_theme")

private val DARK_THEME = booleanPreferencesKey("dark_theme")

object ThemePreferences {
    private val _darkTheme = MutableStateFlow(false)
    val darkTheme: StateFlow<Boolean> = _darkTheme

    suspend fun load(context: Context) {
        _darkTheme.value = context.themeDataStore.data
            .map { preferences -> preferences[DARK_THEME] ?: false }
            .first()
    }

    suspend fun setDarkTheme(context: Context, enabled: Boolean) {
        context.themeDataStore.edit { preferences ->
            preferences[DARK_THEME] = enabled
        }
        _darkTheme.value = enabled
    }
}
