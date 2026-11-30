package com.keepgoing.app.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

enum class ThemeMode { System, Light, Dark }

data class AppSettings(
    val themeMode: ThemeMode = ThemeMode.System,
    val dynamicColor: Boolean = false,
    val gridLayout: Boolean = true,
    val newItemsAtBottom: Boolean = true,
    val moveCheckedToBottom: Boolean = true,
    val morningHour: Int = 8,
    val afternoonHour: Int = 13,
    val eveningHour: Int = 18,
    val snoozeMinutes: Int = 60,
    val onboardingDone: Boolean = false,
)

private val Context.dataStore: DataStore<Preferences> by preferencesDataStore(name = "settings")

class SettingsRepository(private val context: Context) {

    private object Keys {
        val theme = stringPreferencesKey("theme")
        val dynamic = booleanPreferencesKey("dynamic_color")
        val grid = booleanPreferencesKey("grid_layout")
        val newBottom = booleanPreferencesKey("new_items_bottom")
        val checkedBottom = booleanPreferencesKey("checked_bottom")
        val morning = intPreferencesKey("morning_hour")
        val afternoon = intPreferencesKey("afternoon_hour")
        val evening = intPreferencesKey("evening_hour")
        val snooze = intPreferencesKey("snooze_minutes")
        val onboarding = booleanPreferencesKey("onboarding_done")
    }

    val settings: Flow<AppSettings> = context.dataStore.data.map { p ->
        val d = AppSettings()
        AppSettings(
            themeMode = p[Keys.theme]?.let { runCatching { ThemeMode.valueOf(it) }.getOrNull() } ?: d.themeMode,
            dynamicColor = p[Keys.dynamic] ?: d.dynamicColor,
            gridLayout = p[Keys.grid] ?: d.gridLayout,
            newItemsAtBottom = p[Keys.newBottom] ?: d.newItemsAtBottom,
            moveCheckedToBottom = p[Keys.checkedBottom] ?: d.moveCheckedToBottom,
            morningHour = p[Keys.morning] ?: d.morningHour,
            afternoonHour = p[Keys.afternoon] ?: d.afternoonHour,
            eveningHour = p[Keys.evening] ?: d.eveningHour,
            snoozeMinutes = p[Keys.snooze] ?: d.snoozeMinutes,
            onboardingDone = p[Keys.onboarding] ?: d.onboardingDone,
        )
    }

    suspend fun current(): AppSettings = settings.first()

    suspend fun setThemeMode(mode: ThemeMode) = context.dataStore.edit { it[Keys.theme] = mode.name }
    suspend fun setDynamicColor(v: Boolean) = context.dataStore.edit { it[Keys.dynamic] = v }
    suspend fun setGridLayout(v: Boolean) = context.dataStore.edit { it[Keys.grid] = v }
    suspend fun setNewItemsAtBottom(v: Boolean) = context.dataStore.edit { it[Keys.newBottom] = v }
    suspend fun setMoveCheckedToBottom(v: Boolean) = context.dataStore.edit { it[Keys.checkedBottom] = v }
    suspend fun setMorningHour(v: Int) = context.dataStore.edit { it[Keys.morning] = v }
    suspend fun setAfternoonHour(v: Int) = context.dataStore.edit { it[Keys.afternoon] = v }
    suspend fun setEveningHour(v: Int) = context.dataStore.edit { it[Keys.evening] = v }
    suspend fun setSnoozeMinutes(v: Int) = context.dataStore.edit { it[Keys.snooze] = v }
    suspend fun setOnboardingDone() = context.dataStore.edit { it[Keys.onboarding] = true }
}
