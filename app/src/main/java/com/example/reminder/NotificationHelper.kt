package com.example.reminder

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.example.MainActivity
import com.example.R
import com.example.data.TaskEntity

object NotificationHelper {
    const val CHANNEL_TASKS = "ticksh_task_reminders"
    const val CHANNEL_DAILY = "ticksh_daily_nudges"
    const val CHANNEL_TIMER = "ticksh_active_timer"

    private const val NOTIF_ID_DAILY_NUDGE = 900_001
    private const val NOTIF_ID_MORNING_OVERDUE = 900_002
    private const val TASK_NOTIF_BASE = 100_000

    fun ensureChannels(context: Context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager

        val taskChannel = NotificationChannel(
            CHANNEL_TASKS,
            context.getString(R.string.notif_channel_tasks_name),
            NotificationManager.IMPORTANCE_HIGH
        ).apply {
            description = context.getString(R.string.notif_channel_tasks_desc)
        }

        val dailyChannel = NotificationChannel(
            CHANNEL_DAILY,
            context.getString(R.string.notif_channel_daily_name),
            NotificationManager.IMPORTANCE_DEFAULT
        ).apply {
            description = context.getString(R.string.notif_channel_daily_desc)
        }

        val timerChannel = NotificationChannel(
            CHANNEL_TIMER,
            context.getString(R.string.notif_channel_timer_name),
            NotificationManager.IMPORTANCE_LOW
        ).apply {
            description = context.getString(R.string.notif_channel_timer_desc)
            setShowBadge(false)
        }

        manager.createNotificationChannel(taskChannel)
        manager.createNotificationChannel(dailyChannel)
        manager.createNotificationChannel(timerChannel)
    }

    fun hasNotificationPermission(context: Context): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
        } else {
            true
        }
    }

    fun showTaskReminder(context: Context, task: TaskEntity) {
        if (!hasNotificationPermission(context)) return
        ensureChannels(context)

        val openAppIntent = PendingIntent.getActivity(
            context,
            taskNotificationId(task.id),
            Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val markDoneIntent = PendingIntent.getBroadcast(
            context,
            taskNotificationId(task.id) + 50_000,
            Intent(context, ReminderReceiver::class.java).apply {
                action = ReminderReceiver.ACTION_MARK_TASK_DONE
                putExtra(ReminderReceiver.EXTRA_TASK_ID, task.id)
                putExtra(ReminderReceiver.EXTRA_CLOUD_TASK_ID, task.cloudId)
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val contentText = if (task.note.isNotBlank()) {
            task.note
        } else {
            context.getString(R.string.notif_task_reminder_subtitle)
        }

        val notification = NotificationCompat.Builder(context, CHANNEL_TASKS)
            .setSmallIcon(R.drawable.ic_notif_daymark)
            .setColor(ContextCompat.getColor(context, R.color.sage_primary))
            .setContentTitle(task.title)
            .setContentText(contentText)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
            .setAutoCancel(true)
            .setContentIntent(openAppIntent)
            .addAction(
                R.drawable.ic_notif_daymark,
                context.getString(R.string.notif_action_mark_done),
                markDoneIntent
            )
            .build()

        NotificationManagerCompat.from(context).notify(taskNotificationId(task.id), notification)
    }

    fun showDailyNudge(
        context: Context,
        todayRemainingCount: Int,
        overdueCount: Int,
        sampleTitles: List<String>
    ) {
        if (!hasNotificationPermission(context)) return
        ensureChannels(context)

        val total = todayRemainingCount + overdueCount
        if (total <= 0) return

        val summary = buildString {
            if (todayRemainingCount > 0) append("$todayRemainingCount due today")
            if (overdueCount > 0) {
                if (isNotEmpty()) append(" · ")
                append("$overdueCount overdue")
            }
        }

        val inboxStyle = NotificationCompat.InboxStyle()
            .setBigContentTitle(context.getString(R.string.notif_daily_nudge_title))
            .setSummaryText(summary)
        sampleTitles.take(4).forEach { title -> inboxStyle.addLine("• $title") }

        val openAppIntent = PendingIntent.getActivity(
            context,
            NOTIF_ID_DAILY_NUDGE,
            Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val notification = NotificationCompat.Builder(context, CHANNEL_DAILY)
            .setSmallIcon(R.drawable.ic_notif_daymark)
            .setColor(ContextCompat.getColor(context, R.color.sage_primary))
            .setContentTitle(context.getString(R.string.notif_daily_nudge_title))
            .setContentText(summary)
            .setStyle(inboxStyle)
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .setAutoCancel(true)
            .setContentIntent(openAppIntent)
            .build()

        NotificationManagerCompat.from(context).notify(NOTIF_ID_DAILY_NUDGE, notification)
    }

    fun showMorningOverdueSummary(
        context: Context,
        overdueCount: Int,
        sampleTitles: List<String>
    ) {
        if (!hasNotificationPermission(context) || overdueCount <= 0) return
        ensureChannels(context)

        val summary = if (overdueCount == 1) {
            "1 task rolled over at 5:00 AM"
        } else {
            "$overdueCount overdue tasks waiting for review"
        }

        val inboxStyle = NotificationCompat.InboxStyle()
            .setBigContentTitle(context.getString(R.string.notif_morning_overdue_title))
            .setSummaryText(summary)
        sampleTitles.take(4).forEach { title -> inboxStyle.addLine("• $title") }

        val openAppIntent = PendingIntent.getActivity(
            context,
            NOTIF_ID_MORNING_OVERDUE,
            Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val notification = NotificationCompat.Builder(context, CHANNEL_DAILY)
            .setSmallIcon(R.drawable.ic_notif_daymark)
            .setColor(ContextCompat.getColor(context, R.color.terracotta_overdue))
            .setContentTitle(context.getString(R.string.notif_morning_overdue_title))
            .setContentText(summary)
            .setStyle(inboxStyle)
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .setAutoCancel(true)
            .setContentIntent(openAppIntent)
            .build()

        NotificationManagerCompat.from(context).notify(NOTIF_ID_MORNING_OVERDUE, notification)
    }

    fun cancelTaskNotification(context: Context, taskId: Long) {
        NotificationManagerCompat.from(context).cancel(taskNotificationId(taskId))
    }

    private fun taskNotificationId(taskId: Long): Int =
        TASK_NOTIF_BASE + (taskId % 40_000L).toInt()
}
