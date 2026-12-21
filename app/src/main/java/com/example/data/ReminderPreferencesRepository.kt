package com.example.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

private val Context.reminderDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "daymark_reminder_prefs"
)

data class ReminderPreferences(
    val dailyNudgeEnabled: Boolean = true,
    val dailyNudgeHour: Int = 20,
    val dailyNudgeMinute: Int = 0,
    val morningOverdueEnabled: Boolean = false,
    val morningOverdueHour: Int = 9,
    val morningOverdueMinute: Int = 0,
    val showSimulatedLeaderboard: Boolean = true
)

class ReminderPreferencesRepository(private val context: Context) {
    private object Keys {
        val DAILY_NUDGE_ENABLED = booleanPreferencesKey("daily_nudge_enabled")
        val DAILY_NUDGE_HOUR = intPreferencesKey("daily_nudge_hour")
        val DAILY_NUDGE_MINUTE = intPreferencesKey("daily_nudge_minute")
        val MORNING_OVERDUE_ENABLED = booleanPreferencesKey("morning_overdue_enabled")
        val MORNING_OVERDUE_HOUR = intPreferencesKey("morning_overdue_hour")
        val MORNING_OVERDUE_MINUTE = intPreferencesKey("morning_overdue_minute")
        val SHOW_SIMULATED_LEADERBOARD = booleanPreferencesKey("show_simulated_leaderboard")
    }

    val preferencesFlow: Flow<ReminderPreferences> = context.reminderDataStore.data.map { prefs ->
        ReminderPreferences(
            dailyNudgeEnabled = prefs[Keys.DAILY_NUDGE_ENABLED] ?: true,
            dailyNudgeHour = prefs[Keys.DAILY_NUDGE_HOUR] ?: 20,
            dailyNudgeMinute = prefs[Keys.DAILY_NUDGE_MINUTE] ?: 0,
            morningOverdueEnabled = prefs[Keys.MORNING_OVERDUE_ENABLED] ?: false,
            morningOverdueHour = prefs[Keys.MORNING_OVERDUE_HOUR] ?: 9,
            morningOverdueMinute = prefs[Keys.MORNING_OVERDUE_MINUTE] ?: 0,
            showSimulatedLeaderboard = prefs[Keys.SHOW_SIMULATED_LEADERBOARD] ?: true
        )
    }

    suspend fun getCurrentPreferences(): ReminderPreferences = preferencesFlow.first()

    suspend fun setDailyNudgeEnabled(enabled: Boolean) {
        context.reminderDataStore.edit { it[Keys.DAILY_NUDGE_ENABLED] = enabled }
    }

    suspend fun setDailyNudgeTime(hour: Int, minute: Int) {
        context.reminderDataStore.edit {
            it[Keys.DAILY_NUDGE_HOUR] = hour
            it[Keys.DAILY_NUDGE_MINUTE] = minute
        }
    }

    suspend fun setMorningOverdueEnabled(enabled: Boolean) {
        context.reminderDataStore.edit { it[Keys.MORNING_OVERDUE_ENABLED] = enabled }
    }

    suspend fun setMorningOverdueTime(hour: Int, minute: Int) {
        context.reminderDataStore.edit {
            it[Keys.MORNING_OVERDUE_HOUR] = hour
            it[Keys.MORNING_OVERDUE_MINUTE] = minute
        }
    }

    suspend fun setShowSimulatedLeaderboard(enabled: Boolean) {
        context.reminderDataStore.edit { it[Keys.SHOW_SIMULATED_LEADERBOARD] = enabled }
    }
}
