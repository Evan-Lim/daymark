package com.example.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

private val Context.timerDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "ticksh_active_timer"
)

data class ActiveTimerState(
    val startTimeMillis: Long? = null,
    val userId: String? = null
) {
    val isRunning: Boolean get() = startTimeMillis != null && !userId.isNullOrBlank()
}

class ActiveTimerRepository(private val context: Context) {
    private object Keys {
        val START_TIME_MILLIS = longPreferencesKey("active_start_time_millis")
        val USER_ID = stringPreferencesKey("active_user_id")
    }

    val timerStateFlow: Flow<ActiveTimerState> = context.timerDataStore.data.map { prefs ->
        ActiveTimerState(
            startTimeMillis = prefs[Keys.START_TIME_MILLIS],
            userId = prefs[Keys.USER_ID]
        )
    }

    suspend fun getCurrentState(): ActiveTimerState = timerStateFlow.first()

    suspend fun setRunning(userId: String, startTimeMillis: Long) {
        context.timerDataStore.edit { prefs ->
            prefs[Keys.USER_ID] = userId
            prefs[Keys.START_TIME_MILLIS] = startTimeMillis
        }
    }

    suspend fun clear() {
        context.timerDataStore.edit { prefs ->
            prefs.remove(Keys.START_TIME_MILLIS)
            prefs.remove(Keys.USER_ID)
        }
    }
}
