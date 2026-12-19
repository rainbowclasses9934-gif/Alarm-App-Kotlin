package com.example.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.alarmPrefsDataStore: DataStore<Preferences> by preferencesDataStore(name = "prabhat_prefs")

class PreferencesRepository(private val context: Context) {

    private object Keys {
        val USE_24_HOUR = booleanPreferencesKey("use_24_hour")
        val START_OF_WEEK = stringPreferencesKey("start_of_week")
        val VOLUME_BTN_ACTION = stringPreferencesKey("volume_btn_action")
        val FLIP_TO_SNOOZE = booleanPreferencesKey("flip_to_snooze")
        val UPCOMING_MINUTES = intPreferencesKey("upcoming_minutes")
        val DEFAULT_SNOOZE = intPreferencesKey("default_snooze")
        val DEFAULT_VOLUME = intPreferencesKey("default_volume")
        val DEFAULT_GRADUAL = intPreferencesKey("default_gradual")
        val DEFAULT_MISSION = stringPreferencesKey("default_mission")
        val THEME_MODE = stringPreferencesKey("theme_mode")
        val SORT_ENABLED_FIRST = booleanPreferencesKey("sort_enabled_first")
        val WORLD_ZONES = stringPreferencesKey("world_zones")
    }

    val preferences: Flow<AlarmPreferences> = context.alarmPrefsDataStore.data.map { prefs ->
        AlarmPreferences(
            use24HourFormat = prefs[Keys.USE_24_HOUR] ?: false,
            startOfWeek = runCatching {
                StartOfWeek.valueOf(prefs[Keys.START_OF_WEEK] ?: StartOfWeek.MONDAY.name)
            }.getOrDefault(StartOfWeek.MONDAY),
            volumeButtonAction = runCatching {
                VolumeButtonAction.valueOf(prefs[Keys.VOLUME_BTN_ACTION] ?: VolumeButtonAction.SNOOZE.name)
            }.getOrDefault(VolumeButtonAction.SNOOZE),
            flipToSnooze = prefs[Keys.FLIP_TO_SNOOZE] ?: false,
            upcomingNotificationMinutes = prefs[Keys.UPCOMING_MINUTES] ?: 60,
            defaultSnoozeMinutes = prefs[Keys.DEFAULT_SNOOZE] ?: 5,
            defaultVolumePercent = prefs[Keys.DEFAULT_VOLUME] ?: 85,
            defaultGradualSeconds = prefs[Keys.DEFAULT_GRADUAL] ?: 30,
            defaultMission = runCatching {
                DismissalMission.valueOf(prefs[Keys.DEFAULT_MISSION] ?: DismissalMission.NONE.name)
            }.getOrDefault(DismissalMission.NONE),
            themeMode = runCatching {
                ThemeMode.valueOf(prefs[Keys.THEME_MODE] ?: ThemeMode.DARK.name)
            }.getOrDefault(ThemeMode.DARK),
            sortByEnabledFirst = prefs[Keys.SORT_ENABLED_FIRST] ?: false,
            worldClockZoneIds = prefs[Keys.WORLD_ZONES]
                ?.split(",")
                ?.filter { it.isNotBlank() }
                ?: listOf("Asia/Kolkata", "Asia/Dubai", "Europe/London", "America/New_York", "Asia/Tokyo")
        )
    }

    suspend fun update(transform: (AlarmPreferences) -> AlarmPreferences) {
        context.alarmPrefsDataStore.edit { prefs ->
            val current = AlarmPreferences(
                use24HourFormat = prefs[Keys.USE_24_HOUR] ?: false,
                startOfWeek = runCatching {
                    StartOfWeek.valueOf(prefs[Keys.START_OF_WEEK] ?: StartOfWeek.MONDAY.name)
                }.getOrDefault(StartOfWeek.MONDAY),
                volumeButtonAction = runCatching {
                    VolumeButtonAction.valueOf(prefs[Keys.VOLUME_BTN_ACTION] ?: VolumeButtonAction.SNOOZE.name)
                }.getOrDefault(VolumeButtonAction.SNOOZE),
                flipToSnooze = prefs[Keys.FLIP_TO_SNOOZE] ?: false,
                upcomingNotificationMinutes = prefs[Keys.UPCOMING_MINUTES] ?: 60,
                defaultSnoozeMinutes = prefs[Keys.DEFAULT_SNOOZE] ?: 5,
                defaultVolumePercent = prefs[Keys.DEFAULT_VOLUME] ?: 85,
                defaultGradualSeconds = prefs[Keys.DEFAULT_GRADUAL] ?: 30,
                defaultMission = runCatching {
                    DismissalMission.valueOf(prefs[Keys.DEFAULT_MISSION] ?: DismissalMission.NONE.name)
                }.getOrDefault(DismissalMission.NONE),
                themeMode = runCatching {
                    ThemeMode.valueOf(prefs[Keys.THEME_MODE] ?: ThemeMode.DARK.name)
                }.getOrDefault(ThemeMode.DARK),
                sortByEnabledFirst = prefs[Keys.SORT_ENABLED_FIRST] ?: false,
                worldClockZoneIds = prefs[Keys.WORLD_ZONES]
                    ?.split(",")
                    ?.filter { it.isNotBlank() }
                    ?: listOf("Asia/Kolkata", "Asia/Dubai", "Europe/London", "America/New_York", "Asia/Tokyo")
            )
            val updated = transform(current)
            prefs[Keys.USE_24_HOUR] = updated.use24HourFormat
            prefs[Keys.START_OF_WEEK] = updated.startOfWeek.name
            prefs[Keys.VOLUME_BTN_ACTION] = updated.volumeButtonAction.name
            prefs[Keys.FLIP_TO_SNOOZE] = updated.flipToSnooze
            prefs[Keys.UPCOMING_MINUTES] = updated.upcomingNotificationMinutes
            prefs[Keys.DEFAULT_SNOOZE] = updated.defaultSnoozeMinutes
            prefs[Keys.DEFAULT_VOLUME] = updated.defaultVolumePercent
            prefs[Keys.DEFAULT_GRADUAL] = updated.defaultGradualSeconds
            prefs[Keys.DEFAULT_MISSION] = updated.defaultMission.name
            prefs[Keys.THEME_MODE] = updated.themeMode.name
            prefs[Keys.SORT_ENABLED_FIRST] = updated.sortByEnabledFirst
            prefs[Keys.WORLD_ZONES] = updated.worldClockZoneIds.joinToString(",")
        }
    }
}
