package com.firmwarejourney.app.data.preferences

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import java.time.LocalDate

enum class ThemeMode {
    SYSTEM,
    LIGHT,
    DARK;

    companion object {
        fun fromString(value: String?): ThemeMode {
            return entries.firstOrNull { it.name.equals(value, ignoreCase = true) } ?: SYSTEM
        }
    }
}

private val Context.firmwareJourneyDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "firmware_journey_prefs"
)

class AppPreferences(private val context: Context) {

    private object Keys {
        val THEME_MODE = stringPreferencesKey("theme_mode")
        val ACTIVE_MODULE_ID = stringPreferencesKey("active_module_id")
        val FIRST_LAUNCH_DATE = stringPreferencesKey("first_launch_date")
        val HAS_COMPLETED_ONBOARDING = booleanPreferencesKey("has_completed_onboarding")
    }

    val themeMode: Flow<ThemeMode> = context.firmwareJourneyDataStore.data.map { prefs ->
        ThemeMode.fromString(prefs[Keys.THEME_MODE])
    }

    val activeModuleId: Flow<String?> = context.firmwareJourneyDataStore.data.map { prefs ->
        prefs[Keys.ACTIVE_MODULE_ID]
    }

    val firstLaunchDate: Flow<LocalDate> = context.firmwareJourneyDataStore.data.map { prefs ->
        prefs[Keys.FIRST_LAUNCH_DATE]?.let { runCatching { LocalDate.parse(it) }.getOrNull() }
            ?: LocalDate.now()
    }

    val hasCompletedOnboarding: Flow<Boolean> = context.firmwareJourneyDataStore.data.map { prefs ->
        prefs[Keys.HAS_COMPLETED_ONBOARDING] ?: false
    }

    suspend fun setOnboardingCompleted(completed: Boolean) {
        context.firmwareJourneyDataStore.edit { prefs ->
            prefs[Keys.HAS_COMPLETED_ONBOARDING] = completed
        }
    }

    suspend fun ensureFirstLaunchDateRecorded(today: LocalDate = LocalDate.now()) {
        context.firmwareJourneyDataStore.edit { prefs ->
            if (prefs[Keys.FIRST_LAUNCH_DATE].isNullOrBlank()) {
                prefs[Keys.FIRST_LAUNCH_DATE] = today.toString()
            }
        }
    }

    suspend fun getThemeModeSnapshot(): ThemeMode = themeMode.first()

    suspend fun getActiveModuleIdSnapshot(): String? = activeModuleId.first()

    suspend fun setThemeMode(mode: ThemeMode) {
        context.firmwareJourneyDataStore.edit { prefs ->
            prefs[Keys.THEME_MODE] = mode.name
        }
    }

    suspend fun setActiveModuleId(moduleId: String?) {
        context.firmwareJourneyDataStore.edit { prefs ->
            if (moduleId == null) {
                prefs.remove(Keys.ACTIVE_MODULE_ID)
            } else {
                prefs[Keys.ACTIVE_MODULE_ID] = moduleId
            }
        }
    }
}
