package com.example.reminder

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.example.data.ActiveTimerRepository
import com.example.data.AppDatabase
import com.example.data.LocalDay
import com.example.data.ReminderPreferencesRepository
import com.example.data.TaskRepository
import com.example.data.TickCloudRepository
import com.example.timer.FocusTimerService
import com.example.widget.DaymarkWidgetProvider
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

class ReminderReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val action = intent.action ?: return
        val pendingResult = goAsync()

        CoroutineScope(Dispatchers.IO).launch {
            try {
                val appContext = context.applicationContext
                val db = AppDatabase.getInstance(appContext)
                val repo = TaskRepository(db.taskDao())

                when (action) {
                    ACTION_TASK_REMINDER -> {
                        val taskId = intent.getLongExtra(EXTRA_TASK_ID, -1L)
                        if (taskId > 0L) {
                            val task = repo.getTaskById(taskId)
                            if (task != null && !task.isCompleted) {
                                NotificationHelper.showTaskReminder(appContext, task)
                            }
                        }
                    }

                    ACTION_MARK_TASK_DONE -> {
                        val taskId = intent.getLongExtra(EXTRA_TASK_ID, -1L)
                        val cloudId = intent.getStringExtra(EXTRA_CLOUD_TASK_ID).orEmpty()
                        if (taskId > 0L) {
                            repo.markTaskCompleted(taskId)
                            ReminderScheduler.cancelTaskReminder(appContext, taskId)
                        }
                        if (cloudId.isNotBlank()) {
                            TickCloudRepository(appContext).markTaskCompletedByCloudId(cloudId)
                        }
                        DaymarkWidgetProvider.refreshAll(appContext)
                    }

                    ACTION_DAILY_NUDGE -> {
                        val today = LocalDay.today()
                        val active = repo.getActiveTasksForWidgetSync(today)
                        val overdue = active.filter { LocalDay.isOverdue(it.dueDate, today) }
                        val dueToday = active.filter { it.dueDate == today }
                        if (active.isNotEmpty()) {
                            NotificationHelper.showDailyNudge(
                                context = appContext,
                                todayRemainingCount = dueToday.size,
                                overdueCount = overdue.size,
                                sampleTitles = active.map { it.title }
                            )
                        }
                        val prefs = ReminderPreferencesRepository(appContext).getCurrentPreferences()
                        ReminderScheduler.syncDailySchedules(appContext, prefs)
                    }

                    ACTION_MORNING_OVERDUE -> {
                        val today = LocalDay.today()
                        val overdue = repo.getOverdueTasksSync(today)
                        if (overdue.isNotEmpty()) {
                            NotificationHelper.showMorningOverdueSummary(
                                context = appContext,
                                overdueCount = overdue.size,
                                sampleTitles = overdue.map { it.title }
                            )
                        }
                        val prefs = ReminderPreferencesRepository(appContext).getCurrentPreferences()
                        ReminderScheduler.syncDailySchedules(appContext, prefs)
                    }

                    ACTION_MIDNIGHT_ROLLOVER -> {
                        DaymarkWidgetProvider.refreshAll(appContext)
                        ReminderScheduler.scheduleMidnightRollover(appContext)
                    }

                    Intent.ACTION_BOOT_COMPLETED,
                    Intent.ACTION_DATE_CHANGED,
                    Intent.ACTION_TIME_CHANGED,
                    Intent.ACTION_TIMEZONE_CHANGED -> {
                        ReminderScheduler.rescheduleAll(appContext)
                        DaymarkWidgetProvider.refreshAll(appContext)
                        // Restore active focus timer foreground notification if user had one running
                        val timerState = ActiveTimerRepository(appContext).getCurrentState()
                        val startMs = timerState.startTimeMillis
                        if (timerState.isRunning && startMs != null) {
                            FocusTimerService.start(appContext, startMs)
                        }
                    }
                }
            } finally {
                pendingResult.finish()
            }
        }
    }

    companion object {
        const val ACTION_TASK_REMINDER = "com.example.action.TASK_REMINDER"
        const val ACTION_DAILY_NUDGE = "com.example.action.DAILY_NUDGE"
        const val ACTION_MORNING_OVERDUE = "com.example.action.MORNING_OVERDUE"
        const val ACTION_MARK_TASK_DONE = "com.example.action.MARK_TASK_DONE"
        const val ACTION_MIDNIGHT_ROLLOVER = "com.example.action.MIDNIGHT_ROLLOVER"
        const val EXTRA_TASK_ID = "extra_task_id"
        const val EXTRA_CLOUD_TASK_ID = "extra_cloud_task_id"
    }
}
