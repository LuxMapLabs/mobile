package com.luxmap.feature.profile.ui.appearance

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.luxmap.core.theme.ThemeMode
import com.luxmap.core.theme.ThemePreferences
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class AppearanceViewModel
    @Inject
    constructor(
        private val preferences: ThemePreferences,
    ) : ViewModel() {
        val themeMode: StateFlow<ThemeMode> =
            preferences.themeMode.stateIn(viewModelScope, SharingStarted.Eagerly, ThemeMode.SYSTEM)

        fun select(mode: ThemeMode) {
            viewModelScope.launch { preferences.setThemeMode(mode) }
        }
    }

fun ThemeMode.label(): String =
    when (this) {
        ThemeMode.SYSTEM -> "Theo hệ thống"
        ThemeMode.LIGHT -> "Sáng"
        ThemeMode.DARK -> "Tối"
    }
