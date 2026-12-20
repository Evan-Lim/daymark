package com.example.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.view.View
import android.widget.RemoteViews
import com.example.MainActivity
import com.example.R
import com.example.data.AppDatabase
import com.example.data.LocalDay
import com.example.data.TaskRepository
import com.example.data.TickCloudRepository
import com.example.reminder.ReminderScheduler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

class DaymarkWidgetProvider : AppWidgetProvider() {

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
        if (intent.action == ACTION_TOGGLE_TASK) {
            val taskId = intent.getLongExtra(EXTRA_TASK_ID, -1L)
            if (taskId > 0L) {
                val pendingResult = goAsync()
                CoroutineScope(Dispatchers.IO).launch {
                    try {
                        val appContext = context.applicationContext
                        val repo = TaskRepository(AppDatabase.getInstance(appContext).taskDao())
                        val updated = repo.toggleCompletion(taskId)
                        if (updated != null && updated.isCompleted) {
                            ReminderScheduler.cancelTaskReminder(appContext, taskId)
                            if (updated.cloudId.isNotBlank()) {
                                TickCloudRepository(appContext).markTaskCompletedByCloudId(updated.cloudId)
                            }
                        }
                        val manager = AppWidgetManager.getInstance(appContext)
                        val ids = manager.getAppWidgetIds(
                            ComponentName(appContext, DaymarkWidgetProvider::class.java)
                        )
                        updateWidgetsSync(appContext, manager, ids)
                    } finally {
                        pendingResult.finish()
                    }
                }
            }
        }
    }

    companion object {
        const val ACTION_TOGGLE_TASK = "com.example.widget.ACTION_TOGGLE_TASK"
        const val EXTRA_TASK_ID = "extra_widget_task_id"

        fun refreshAll(context: Context) {
            val appContext = context.applicationContext
            val manager = AppWidgetManager.getInstance(appContext)
            val ids = manager.getAppWidgetIds(
                ComponentName(appContext, DaymarkWidgetProvider::class.java)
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
            val provider = ComponentName(context, DaymarkWidgetProvider::class.java)
            return manager.requestPinAppWidget(provider, null, null)
        }

        @Suppress("DEPRECATION")
        private fun updateWidgetsSync(
            context: Context,
            appWidgetManager: AppWidgetManager,
            appWidgetIds: IntArray
        ) {
            if (appWidgetIds.isEmpty()) return
            val todayIso = LocalDay.today()
            val dao = AppDatabase.getInstance(context).taskDao()
            val activeTasks = dao.getActiveTasksForWidgetSync(todayIso)
            val overdueCount = activeTasks.count { LocalDay.isOverdue(it.dueDate, todayIso) }
            val todayCount = activeTasks.size - overdueCount

            val subtitleText = buildString {
                append(LocalDay.formatWidgetDate(todayIso))
                append(" · ")
                when {
                    activeTasks.isEmpty() -> append(context.getString(R.string.widget_all_done_label))
                    todayCount > 0 -> append("$todayCount remaining")
                    else -> append("Review overdue")
                }
            }

            appWidgetIds.forEach { appWidgetId ->
                val views = RemoteViews(context.packageName, R.layout.widget_daymark)
                views.setTextViewText(R.id.widget_title, context.getString(R.string.app_name))
                views.setTextViewText(R.id.widget_subtitle, subtitleText)

                if (overdueCount > 0) {
                    views.setViewVisibility(R.id.widget_overdue_badge, View.VISIBLE)
                    views.setTextViewText(R.id.widget_overdue_badge, "$overdueCount overdue")
                } else {
                    views.setViewVisibility(R.id.widget_overdue_badge, View.GONE)
                }

                val openAppIntent = Intent(context, MainActivity::class.java).apply {
                    flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
                }
                val openAppPending = PendingIntent.getActivity(
                    context,
                    appWidgetId,
                    openAppIntent,
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                )
                views.setOnClickPendingIntent(R.id.widget_header, openAppPending)

                val quickAddIntent = Intent(context, MainActivity::class.java).apply {
                    action = MainActivity.ACTION_QUICK_ADD
                    putExtra(MainActivity.EXTRA_OPEN_QUICK_ADD, true)
                    flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
                }
                val quickAddPending = PendingIntent.getActivity(
                    context,
                    appWidgetId + 10_000,
                    quickAddIntent,
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                )
                views.setOnClickPendingIntent(R.id.widget_quick_add_btn, quickAddPending)

                val serviceIntent = Intent(context, DaymarkWidgetService::class.java).apply {
                    putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, appWidgetId)
                    data = Uri.parse(toUri(Intent.URI_INTENT_SCHEME))
                }
                views.setRemoteAdapter(R.id.widget_task_list, serviceIntent)
                views.setEmptyView(R.id.widget_task_list, R.id.widget_empty_view)

                val toggleTemplateIntent = Intent(context, DaymarkWidgetProvider::class.java).apply {
                    action = ACTION_TOGGLE_TASK
                }
                val mutableFlag = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                    PendingIntent.FLAG_MUTABLE
                } else {
                    0
                }
                val toggleTemplatePending = PendingIntent.getBroadcast(
                    context,
                    appWidgetId + 20_000,
                    toggleTemplateIntent,
                    PendingIntent.FLAG_UPDATE_CURRENT or mutableFlag
                )
                views.setPendingIntentTemplate(R.id.widget_task_list, toggleTemplatePending)

                appWidgetManager.updateAppWidget(appWidgetId, views)
                appWidgetManager.notifyAppWidgetViewDataChanged(appWidgetId, R.id.widget_task_list)
            }
        }
    }
}
