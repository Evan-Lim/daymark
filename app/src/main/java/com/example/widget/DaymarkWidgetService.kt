package com.example.widget

import android.content.Context
import android.content.Intent
import android.view.View
import android.widget.RemoteViews
import android.widget.RemoteViewsService
import androidx.core.content.ContextCompat
import com.example.R
import com.example.data.AppDatabase
import com.example.data.LocalDay
import com.example.data.TaskEntity

class DaymarkWidgetService : RemoteViewsService() {
    override fun onGetViewFactory(intent: Intent): RemoteViewsFactory {
        return DaymarkWidgetFactory(applicationContext)
    }
}

private class DaymarkWidgetFactory(
    private val context: Context
) : RemoteViewsService.RemoteViewsFactory {

    private var tasks: List<TaskEntity> = emptyList()
    private var todayIso: String = LocalDay.today()

    override fun onCreate() {
        // Data is loaded in onDataSetChanged() on a background thread.
    }

    override fun onDataSetChanged() {
        todayIso = LocalDay.today()
        val dao = AppDatabase.getInstance(context).taskDao()
        tasks = dao.getActiveTasksForWidgetSync(todayIso)
    }

    override fun onDestroy() {
        tasks = emptyList()
    }

    override fun getCount(): Int = tasks.size

    override fun getViewAt(position: Int): RemoteViews {
        val views = RemoteViews(context.packageName, R.layout.widget_task_item)
        if (position !in tasks.indices) return views

        val task = tasks[position]
        val isOverdue = LocalDay.isOverdue(task.dueDate, todayIso)

        views.setTextViewText(R.id.widget_item_title, task.title)
        views.setImageViewResource(
            R.id.widget_item_checkbox,
            if (isOverdue) R.drawable.widget_checkbox_overdue else R.drawable.widget_checkbox_sage
        )

        val metaParts = mutableListOf<String>()
        if (isOverdue) {
            metaParts.add(LocalDay.formatOverdueLabel(task.dueDate, todayIso))
        }
        task.reminderTimeMillis?.let { reminderMs ->
            if (reminderMs > System.currentTimeMillis()) {
                metaParts.add(LocalDay.formatReminderTime(reminderMs, todayIso))
            }
        }

        if (metaParts.isNotEmpty()) {
            views.setViewVisibility(R.id.widget_item_meta, View.VISIBLE)
            views.setTextViewText(R.id.widget_item_meta, metaParts.joinToString(" · "))
            val metaColor = ContextCompat.getColor(
                context,
                if (isOverdue) R.color.terracotta_overdue else R.color.sage_primary
            )
            views.setTextColor(R.id.widget_item_meta, metaColor)
        } else {
            views.setViewVisibility(R.id.widget_item_meta, View.GONE)
        }

        val fillInIntent = Intent().apply {
            putExtra(DaymarkWidgetProvider.EXTRA_TASK_ID, task.id)
        }
        views.setOnClickFillInIntent(R.id.widget_item_row, fillInIntent)

        return views
    }

    override fun getLoadingView(): RemoteViews? = null

    override fun getViewTypeCount(): Int = 1

    override fun getItemId(position: Int): Long {
        return tasks.getOrNull(position)?.id ?: position.toLong()
    }

    override fun hasStableIds(): Boolean = true
}
