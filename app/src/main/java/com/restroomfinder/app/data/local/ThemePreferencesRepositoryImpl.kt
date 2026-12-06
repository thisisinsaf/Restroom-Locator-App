package com.restroomfinder.app.data.local

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.restroomfinder.app.domain.model.ThemePreference
import com.restroomfinder.app.domain.repository.ThemePreferencesRepository
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import java.io.IOException
import javax.inject.Inject
import javax.inject.Singleton

private val Context.userPreferencesDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "restroom_finder_preferences"
)

@Singleton
class ThemePreferencesRepositoryImpl @Inject constructor(
    @param:ApplicationContext private val context: Context
) : ThemePreferencesRepository {

    private object Keys {
        val THEME_PREFERENCE = stringPreferencesKey("theme_preference")
    }

    override val themePreference: Flow<ThemePreference> =
        context.userPreferencesDataStore.data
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
        context.userPreferencesDataStore.edit { prefs ->
            prefs[Keys.THEME_PREFERENCE] = preference.storageKey
        }
    }
}
