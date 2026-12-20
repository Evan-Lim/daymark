package com.example.reminder

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import com.example.data.AppDatabase
import com.example.data.LocalDay
import com.example.data.ReminderPreferences
import com.example.data.ReminderPreferencesRepository
import com.example.data.TaskEntity

object ReminderScheduler {
    private const val REQUEST_DAILY_NUDGE = 800_001
    private const val REQUEST_MORNING_OVERDUE = 800_002
    private const val REQUEST_MIDNIGHT_ROLLOVER = 800_003
    private const val TASK_REQUEST_BASE = 200_000

    fun scheduleTaskReminder(context: Context, task: TaskEntity) {
        val triggerAt = task.reminderTimeMillis ?: run {
            cancelTaskReminder(context, task.id)
            return
        }
        if (task.isCompleted || triggerAt <= System.currentTimeMillis()) {
            cancelTaskReminder(context, task.id)
            return
        }
        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        val pendingIntent = taskPendingIntent(context, task.id)
        scheduleCompat(alarmManager, triggerAt, pendingIntent)
    }

    fun cancelTaskReminder(context: Context, taskId: Long) {
        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        alarmManager.cancel(taskPendingIntent(context, taskId))
        NotificationHelper.cancelTaskNotification(context, taskId)
    }

    fun syncDailySchedules(context: Context, prefs: ReminderPreferences) {
        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager

        // Evening daily nudge
        val dailyIntent = dailyNudgePendingIntent(context)
        if (prefs.dailyNudgeEnabled) {
            val triggerAt = LocalDay.nextTriggerMillis(prefs.dailyNudgeHour, prefs.dailyNudgeMinute)
            scheduleCompat(alarmManager, triggerAt, dailyIntent)
        } else {
            alarmManager.cancel(dailyIntent)
        }

        // Morning overdue summary
        val morningIntent = morningOverduePendingIntent(context)
        if (prefs.morningOverdueEnabled) {
            val triggerAt = LocalDay.nextTriggerMillis(prefs.morningOverdueHour, prefs.morningOverdueMinute)
            scheduleCompat(alarmManager, triggerAt, morningIntent)
        } else {
            alarmManager.cancel(morningIntent)
        }

        // Midnight rollover widget refresh
        scheduleMidnightRollover(context)
    }

    fun scheduleMidnightRollover(context: Context) {
        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        val midnightIntent = midnightPendingIntent(context)
        scheduleCompat(alarmManager, LocalDay.nextMidnightMillis(), midnightIntent)
    }

    suspend fun rescheduleAll(context: Context) {
        val prefs = ReminderPreferencesRepository(context).getCurrentPreferences()
        syncDailySchedules(context, prefs)
        val futureTasks = AppDatabase.getInstance(context)
            .taskDao()
            .getFutureReminderTasks(System.currentTimeMillis())
        futureTasks.forEach { task ->
            scheduleTaskReminder(context, task)
        }
    }

    private fun scheduleCompat(
        alarmManager: AlarmManager,
        triggerAtMillis: Long,
        pendingIntent: PendingIntent
    ) {
        // Uses setAndAllowWhileIdle so no restricted SCHEDULE_EXACT_ALARM permission is needed.
        alarmManager.setAndAllowWhileIdle(
            AlarmManager.RTC_WAKEUP,
            triggerAtMillis,
            pendingIntent
        )
    }

    private fun taskPendingIntent(context: Context, taskId: Long): PendingIntent {
        val intent = Intent(context, ReminderReceiver::class.java).apply {
            action = ReminderReceiver.ACTION_TASK_REMINDER
            putExtra(ReminderReceiver.EXTRA_TASK_ID, taskId)
        }
        return PendingIntent.getBroadcast(
            context,
            TASK_REQUEST_BASE + (taskId % 100_000L).toInt(),
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    private fun dailyNudgePendingIntent(context: Context): PendingIntent {
        val intent = Intent(context, ReminderReceiver::class.java).apply {
            action = ReminderReceiver.ACTION_DAILY_NUDGE
        }
        return PendingIntent.getBroadcast(
            context,
            REQUEST_DAILY_NUDGE,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    private fun morningOverduePendingIntent(context: Context): PendingIntent {
        val intent = Intent(context, ReminderReceiver::class.java).apply {
            action = ReminderReceiver.ACTION_MORNING_OVERDUE
        }
        return PendingIntent.getBroadcast(
            context,
            REQUEST_MORNING_OVERDUE,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    private fun midnightPendingIntent(context: Context): PendingIntent {
        val intent = Intent(context, ReminderReceiver::class.java).apply {
            action = ReminderReceiver.ACTION_MIDNIGHT_ROLLOVER
        }
        return PendingIntent.getBroadcast(
            context,
            REQUEST_MIDNIGHT_ROLLOVER,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }
}
