package com.restroomfinder.app.data.local

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.stringPreferencesKey
import com.restroomfinder.app.domain.model.ThemePreference
import com.restroomfinder.app.domain.repository.ThemePreferencesRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import java.io.IOException
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class ThemePreferencesRepositoryImpl @Inject constructor(
    private val dataStore: DataStore<Preferences>
) : ThemePreferencesRepository {

    private object Keys {
        val THEME_PREFERENCE = stringPreferencesKey("theme_preference")
    }

    override val themePreference: Flow<ThemePreference> =
        dataStore.data
            .catch { exception ->
                if (exception is IOException) {
                    emit(emptyPreferences())
                } else {
                    throw exception
                }
            }
            .map { prefs ->
                ThemePreference.fromStorage(prefs[Keys.THEME_PREFERENCE])
            }

    override suspend fun setThemePreference(preference: ThemePreference) {
        dataStore.edit { prefs ->
            prefs[Keys.THEME_PREFERENCE] = preference.storageKey
        }
    }
}
