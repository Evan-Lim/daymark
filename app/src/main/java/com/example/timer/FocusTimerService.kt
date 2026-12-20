package com.example.timer

import android.app.Notification
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import com.example.MainActivity
import com.example.R
import com.example.data.ActiveTimerRepository
import com.example.data.LocalDay
import com.example.data.TickCloudRepository
import com.example.reminder.NotificationHelper
import com.example.widget.FocusTimerWidgetProvider
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlin.math.max

/**
 * Play-compliant Foreground Service keeping active focus sessions alive in the background
 * with a live ticking status-bar Chronometer notification and direct Stop & Save action.
 */
class FocusTimerService : Service() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        NotificationHelper.ensureChannels(this)
        when (intent?.action) {
            ACTION_START -> {
                val startMillis = intent.getLongExtra(EXTRA_START_MILLIS, System.currentTimeMillis())
                promoteToForeground(startMillis)
                FocusTimerWidgetProvider.refreshAll(applicationContext)
                return START_STICKY
            }

            ACTION_STOP_AND_SAVE -> {
                serviceScope.launch {
                    try {
                        val timerRepo = ActiveTimerRepository(applicationContext)
                        val active = timerRepo.getCurrentState()
                        val startMs = active.startTimeMillis
                        val uid = active.userId
                        timerRepo.clear()
                        if (startMs != null && !uid.isNullOrBlank()) {
                            val endMs = System.currentTimeMillis()
                            if (endMs - startMs >= 1000L) {
                                val todayIso = LocalDay.studyDateForMillis(endMs)
                                val todayStartMs = LocalDay.studyDayStartMillis(todayIso)
                                val addedTodaySec = max(0L, (endMs - max(startMs, todayStartMs)) / 1000L)
                                timerRepo.addLoggedSecondsForToday(todayIso, addedTodaySec)
                                val cloudRepo = TickCloudRepository(applicationContext)
                                cloudRepo.logFocusSession(
                                    userId = uid,
                                    startTimeMillis = startMs,
                                    endTimeMillis = endMs,
                                    label = getString(R.string.timer_default_session_label),
                                    note = "",
                                    manual = false
                                )
                            }
                        }
                        FocusTimerWidgetProvider.refreshAll(applicationContext)
                    } finally {
                        stopForeground(STOP_FOREGROUND_REMOVE)
                        stopSelf()
                    }
                }
                return START_NOT_STICKY
            }

            ACTION_STOP_SILENT -> {
                stopForeground(STOP_FOREGROUND_REMOVE)
                stopSelf()
                return START_NOT_STICKY
            }

            else -> {
                // Restored by system after memory kill: re-read persisted start timestamp
                serviceScope.launch {
                    val active = ActiveTimerRepository(applicationContext).getCurrentState()
                    val startMs = active.startTimeMillis
                    if (active.isRunning && startMs != null) {
                        promoteToForeground(startMs)
                    } else {
                        stopSelf()
                    }
                }
                return START_STICKY
            }
        }
    }

    private fun promoteToForeground(startTimeMillis: Long) {
        val notification = buildRunningNotification(startTimeMillis)
        val fgType = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE
        } else {
            0
        }
        ServiceCompat.startForeground(this, NOTIF_ID_TIMER, notification, fgType)
    }

    private fun buildRunningNotification(startTimeMillis: Long): Notification {
        val openAppIntent = PendingIntent.getActivity(
            this,
            NOTIF_ID_TIMER,
            Intent(this, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val stopIntent = PendingIntent.getService(
            this,
            NOTIF_ID_TIMER + 1,
            Intent(this, FocusTimerService::class.java).apply {
                action = ACTION_STOP_AND_SAVE
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        return NotificationCompat.Builder(this, NotificationHelper.CHANNEL_TIMER)
            .setSmallIcon(R.drawable.ic_notif_daymark)
            .setColor(ContextCompat.getColor(this, R.color.sage_primary))
            .setContentTitle(getString(R.string.notif_timer_running_title))
            .setContentText(getString(R.string.notif_timer_running_text))
            .setWhen(startTimeMillis)
            .setShowWhen(true)
            .setUsesChronometer(true)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setSilent(true)
            .setCategory(NotificationCompat.CATEGORY_STOPWATCH)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setForegroundServiceBehavior(NotificationCompat.FOREGROUND_SERVICE_IMMEDIATE)
            .setContentIntent(openAppIntent)
            .addAction(
                R.drawable.ic_notif_daymark,
                getString(R.string.notif_action_stop_timer),
                stopIntent
            )
            .build()
    }

    override fun onDestroy() {
        super.onDestroy()
        serviceScope.cancel()
    }

    companion object {
        const val ACTION_START = "com.example.timer.ACTION_START"
        const val ACTION_STOP_AND_SAVE = "com.example.timer.ACTION_STOP_AND_SAVE"
        const val ACTION_STOP_SILENT = "com.example.timer.ACTION_STOP_SILENT"
        const val EXTRA_START_MILLIS = "extra_start_millis"
        private const val NOTIF_ID_TIMER = 700_001

        fun start(context: Context, startTimeMillis: Long) {
            val intent = Intent(context, FocusTimerService::class.java).apply {
                action = ACTION_START
                putExtra(EXTRA_START_MILLIS, startTimeMillis)
            }
            ContextCompat.startForegroundService(context, intent)
        }

        fun stopSilent(context: Context) {
            val intent = Intent(context, FocusTimerService::class.java).apply {
                action = ACTION_STOP_SILENT
            }
            try {
                context.startService(intent)
            } catch (_: Exception) {
                context.stopService(Intent(context, FocusTimerService::class.java))
            }
        }
    }
}
