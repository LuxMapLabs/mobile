package com.luxmap.core.theme

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import javax.inject.Inject
import javax.inject.Singleton

private val Context.appearanceDataStore: DataStore<Preferences> by preferencesDataStore(name = "appearance")

@Singleton
class ThemePreferences
    @Inject
    constructor(
        @ApplicationContext private val context: Context,
    ) {
        val themeMode: Flow<ThemeMode> =
            context.appearanceDataStore.data.map { prefs -> ThemeMode.fromStored(prefs[THEME_MODE_KEY]) }

        suspend fun setThemeMode(mode: ThemeMode) {
            context.appearanceDataStore.edit { prefs -> prefs[THEME_MODE_KEY] = mode.stored }
        }

        private companion object {
            val THEME_MODE_KEY = stringPreferencesKey("theme_mode")
        }
    }
