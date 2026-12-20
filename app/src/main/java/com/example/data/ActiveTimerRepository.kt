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
    val userId: String? = null,
    val cachedStudyDate: String? = null,
    val cachedLoggedSecondsToday: Long = 0L,
    val closestExamDateIso: String? = null
) {
    val isRunning: Boolean get() = startTimeMillis != null && !userId.isNullOrBlank()

    fun loggedSecondsFor(todayIso: String): Long {
        return if (cachedStudyDate == todayIso) cachedLoggedSecondsToday else 0L
    }

    fun ddayBadgeFor(todayIso: String): String? {
        val target = closestExamDateIso ?: return null
        if (target < todayIso) return null
        return LocalDay.formatDdayBadge(target, todayIso)
    }
}

class ActiveTimerRepository(private val context: Context) {
    private object Keys {
        val START_TIME_MILLIS = longPreferencesKey("active_start_time_millis")
        val USER_ID = stringPreferencesKey("active_user_id")
        val CACHED_STUDY_DATE = stringPreferencesKey("cached_study_date")
        val CACHED_LOGGED_SECONDS = longPreferencesKey("cached_logged_seconds_today")
        val CLOSEST_EXAM_DATE_ISO = stringPreferencesKey("closest_exam_date_iso")
    }

    val timerStateFlow: Flow<ActiveTimerState> = context.timerDataStore.data.map { prefs ->
        ActiveTimerState(
            startTimeMillis = prefs[Keys.START_TIME_MILLIS],
            userId = prefs[Keys.USER_ID],
            cachedStudyDate = prefs[Keys.CACHED_STUDY_DATE],
            cachedLoggedSecondsToday = prefs[Keys.CACHED_LOGGED_SECONDS] ?: 0L,
            closestExamDateIso = prefs[Keys.CLOSEST_EXAM_DATE_ISO]
        )
    }

    suspend fun getCurrentState(): ActiveTimerState = timerStateFlow.first()

    suspend fun setRunning(userId: String, startTimeMillis: Long) {
        context.timerDataStore.edit { prefs ->
            prefs[Keys.USER_ID] = userId
            prefs[Keys.START_TIME_MILLIS] = startTimeMillis
        }
    }

    suspend fun updateTodayLoggedMirror(studyDate: String, loggedSeconds: Long) {
        context.timerDataStore.edit { prefs ->
            prefs[Keys.CACHED_STUDY_DATE] = studyDate
            prefs[Keys.CACHED_LOGGED_SECONDS] = loggedSeconds.coerceAtLeast(0L)
        }
    }

    suspend fun updateClosestExamDate(examDateIso: String?) {
        context.timerDataStore.edit { prefs ->
            if (examDateIso.isNullOrBlank()) {
                prefs.remove(Keys.CLOSEST_EXAM_DATE_ISO)
            } else {
                prefs[Keys.CLOSEST_EXAM_DATE_ISO] = examDateIso
            }
        }
    }

    suspend fun addLoggedSecondsForToday(studyDate: String, addedSeconds: Long) {
        context.timerDataStore.edit { prefs ->
            val prevDate = prefs[Keys.CACHED_STUDY_DATE]
            val prevSec = if (prevDate == studyDate) (prefs[Keys.CACHED_LOGGED_SECONDS] ?: 0L) else 0L
            prefs[Keys.CACHED_STUDY_DATE] = studyDate
            prefs[Keys.CACHED_LOGGED_SECONDS] = (prevSec + addedSeconds).coerceAtLeast(0L)
        }
    }

    suspend fun clear() {
        context.timerDataStore.edit { prefs ->
            prefs.remove(Keys.START_TIME_MILLIS)
            prefs.remove(Keys.USER_ID)
        }
    }

    suspend fun clearAllForSignOut() {
        context.timerDataStore.edit { prefs ->
            prefs.clear()
        }
    }
}
