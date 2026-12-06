package com.restroomfinder.app.domain.repository

import com.restroomfinder.app.domain.model.ThemePreference
import kotlinx.coroutines.flow.Flow

interface ThemePreferencesRepository {
    val themePreference: Flow<ThemePreference>
    suspend fun setThemePreference(preference: ThemePreference)
}
