package com.example.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.SystemClock
import android.view.View
import android.widget.RemoteViews
import androidx.core.content.ContextCompat
import com.example.MainActivity
import com.example.R
import com.example.data.ActiveTimerRepository
import com.example.data.LocalDay
import com.example.data.TeamsRepository
import com.example.data.TickCloudRepository
import com.example.timer.FocusTimerService
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlin.math.max

/**
 * Compact 2x1 home screen widget displaying today's total focus time (or live ticking Chronometer)
 * with a one-tap Start / Stop toggle button that controls FocusTimerService directly.
 */
class FocusTimerWidgetProvider : AppWidgetProvider() {

    override fun onUpdate(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetIds: IntArray
    ) {
        val pendingResult = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                updateWidgetsSync(context.applicationContext, appWidgetManager, appWidgetIds)
            } finally {
                pendingResult.finish()
            }
        }
    }

    override fun onReceive(context: Context, intent: Intent) {
        super.onReceive(context, intent)
        if (intent.action == ACTION_TOGGLE_TIMER) {
            val pendingResult = goAsync()
            CoroutineScope(Dispatchers.IO).launch {
                try {
                    val appContext = context.applicationContext
                    val timerRepo = ActiveTimerRepository(appContext)
                    val active = timerRepo.getCurrentState()
                    val signedInUid = Firebase.auth.currentUser?.uid

                    if (active.isRunning && active.startTimeMillis != null) {
                        val startMs = active.startTimeMillis
                        val uid = active.userId ?: signedInUid
                        val endMs = System.currentTimeMillis()
                        timerRepo.clear()
                        FocusTimerService.stopSilent(appContext)
                        if (!uid.isNullOrBlank()) {
                            val todayIso = LocalDay.studyDateForMillis(endMs)
                            if (endMs - startMs >= 1000L) {
                                val todayStartMs = LocalDay.studyDayStartMillis(todayIso)
                                val addedTodaySec = max(0L, (endMs - max(startMs, todayStartMs)) / 1000L)
                                timerRepo.addLoggedSecondsForToday(todayIso, addedTodaySec)
                                TickCloudRepository(appContext).logFocusSession(
                                    userId = uid,
                                    startTimeMillis = startMs,
                                    endTimeMillis = endMs,
                                    label = appContext.getString(R.string.timer_default_session_label),
                                    note = "",
                                    manual = false
                                )
                            }
                            val updatedState = timerRepo.getCurrentState()
                            val firestore = FirebaseFirestore.getInstance(
                                appContext.getString(R.string.firestore_database_id)
                            )
                            TeamsRepository(firestore).syncLiveWidgetStatus(
                                userId = uid,
                                studying = false,
                                activeSessionStartMillis = null,
                                todayStudyDate = todayIso,
                                todayStudySeconds = updatedState.loggedSecondsFor(todayIso)
                            )
                        }
                    } else if (!signedInUid.isNullOrBlank()) {
                        val nowMs = System.currentTimeMillis()
                        val todayIso = LocalDay.studyDateForMillis(nowMs)
                        timerRepo.setRunning(signedInUid, nowMs)
                        FocusTimerService.start(appContext, nowMs)
                        val firestore = FirebaseFirestore.getInstance(
                            appContext.getString(R.string.firestore_database_id)
                        )
                        TeamsRepository(firestore).syncLiveWidgetStatus(
                            userId = signedInUid,
                            studying = true,
                            activeSessionStartMillis = nowMs,
                            todayStudyDate = todayIso,
                            todayStudySeconds = active.loggedSecondsFor(todayIso)
                        )
                    } else {
                        // Not signed in yet: launch app so user can sign in with Google
                        val launchIntent = Intent(appContext, MainActivity::class.java).apply {
                            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
                        }
                        appContext.startActivity(launchIntent)
                    }

                    val manager = AppWidgetManager.getInstance(appContext)
                    val ids = manager.getAppWidgetIds(
                        ComponentName(appContext, FocusTimerWidgetProvider::class.java)
                    )
                    updateWidgetsSync(appContext, manager, ids)
                } finally {
                    pendingResult.finish()
                }
            }
        }
    }

    companion object {
        const val ACTION_TOGGLE_TIMER = "com.example.widget.ACTION_TOGGLE_TIMER"

        fun refreshAll(context: Context) {
            val appContext = context.applicationContext
            val manager = AppWidgetManager.getInstance(appContext)
            val ids = manager.getAppWidgetIds(
                ComponentName(appContext, FocusTimerWidgetProvider::class.java)
            )
            if (ids.isEmpty()) return

            CoroutineScope(Dispatchers.IO).launch {
                updateWidgetsSync(appContext, manager, ids)
            }
        }

        fun requestPinWidget(context: Context): Boolean {
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return false
            val manager = AppWidgetManager.getInstance(context)
            if (!manager.isRequestPinAppWidgetSupported) return false
            val provider = ComponentName(context, FocusTimerWidgetProvider::class.java)
            return manager.requestPinAppWidget(provider, null, null)
        }

        private suspend fun updateWidgetsSync(
            context: Context,
            appWidgetManager: AppWidgetManager,
            appWidgetIds: IntArray
        ) {
            if (appWidgetIds.isEmpty()) return
            val timerState = ActiveTimerRepository(context).getCurrentState()
            val nowMs = System.currentTimeMillis()
            val todayIso = LocalDay.studyDateForMillis(nowMs)
            val loggedTodaySec = timerState.loggedSecondsFor(todayIso)
            val isRunning = timerState.isRunning && timerState.startTimeMillis != null
            val ddayBadge = timerState.ddayBadgeFor(todayIso)

            appWidgetIds.forEach { appWidgetId ->
                val views = RemoteViews(context.packageName, R.layout.widget_focus_timer)

                if (ddayBadge != null) {
                    views.setViewVisibility(R.id.timer_widget_dday, View.VISIBLE)
                    views.setTextViewText(R.id.timer_widget_dday, ddayBadge)
                    views.setTextColor(
                        R.id.timer_widget_dday,
                        ContextCompat.getColor(
                            context,
                            if (isRunning) R.color.dark_sage_primary else R.color.sage_primary
                        )
                    )
                } else {
                    views.setViewVisibility(R.id.timer_widget_dday, View.GONE)
                }

                if (isRunning) {
                    val startMs = timerState.startTimeMillis!!
                    val todayStartMs = LocalDay.studyDayStartMillis(todayIso)
                    val liveTodayMs = max(0L, nowMs - max(startMs, todayStartMs))
                    val totalElapsedMs = (loggedTodaySec * 1000L) + liveTodayMs
                    val chronometerBase = SystemClock.elapsedRealtime() - totalElapsedMs

                    views.setInt(R.id.timer_widget_root, "setBackgroundResource", R.drawable.widget_bg_charcoal)
                    views.setTextViewText(R.id.timer_widget_status, context.getString(R.string.timer_widget_studying_label))
                    views.setTextColor(
                        R.id.timer_widget_status,
                        ContextCompat.getColor(context, R.color.dark_sage_primary)
                    )
                    views.setViewVisibility(R.id.timer_widget_idle_time, View.GONE)
                    views.setViewVisibility(R.id.timer_widget_chronometer, View.VISIBLE)
                    views.setChronometer(R.id.timer_widget_chronometer, chronometerBase, null, true)

                    views.setInt(R.id.timer_widget_toggle_btn, "setBackgroundResource", R.drawable.widget_timer_btn_running)
                    views.setImageViewResource(R.id.timer_widget_toggle_btn, R.drawable.ic_widget_stop)
                } else {
                    views.setInt(R.id.timer_widget_root, "setBackgroundResource", R.drawable.widget_bg_paper)
                    views.setTextViewText(R.id.timer_widget_status, context.getString(R.string.timer_widget_today_label))
                    views.setTextColor(
                        R.id.timer_widget_status,
                        ContextCompat.getColor(context, R.color.ink_secondary)
                    )
                    views.setChronometer(R.id.timer_widget_chronometer, SystemClock.elapsedRealtime(), null, false)
                    views.setViewVisibility(R.id.timer_widget_chronometer, View.GONE)
                    views.setViewVisibility(R.id.timer_widget_idle_time, View.VISIBLE)
                    views.setTextViewText(
                        R.id.timer_widget_idle_time,
                        LocalDay.formatDurationHms(loggedTodaySec)
                    )

                    views.setInt(R.id.timer_widget_toggle_btn, "setBackgroundResource", R.drawable.widget_timer_btn_idle)
                    views.setImageViewResource(R.id.timer_widget_toggle_btn, R.drawable.ic_widget_play)
                }

                // Tapping time area opens tick.sh
                val openAppIntent = Intent(context, MainActivity::class.java).apply {
                    flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
                }
                val openAppPending = PendingIntent.getActivity(
                    context,
                    appWidgetId + 40_000,
                    openAppIntent,
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                )
                views.setOnClickPendingIntent(R.id.timer_widget_time_area, openAppPending)

                // Tapping button toggles timer directly
                val toggleIntent = Intent(context, FocusTimerWidgetProvider::class.java).apply {
                    action = ACTION_TOGGLE_TIMER
                }
                val togglePending = PendingIntent.getBroadcast(
                    context,
                    appWidgetId + 50_000,
                    toggleIntent,
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                )
                views.setOnClickPendingIntent(R.id.timer_widget_toggle_btn, togglePending)

                appWidgetManager.updateAppWidget(appWidgetId, views)
            }
        }
    }
}
