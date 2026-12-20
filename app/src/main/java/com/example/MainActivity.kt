package com.example

import android.content.Intent
import android.graphics.Color
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.animation.Crossfade
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.TaskEntity
import com.example.reminder.NotificationHelper
import com.example.ui.DaymarkViewModel
import com.example.ui.components.TaskComposerSheet
import com.example.ui.screens.HistoryScreen
import com.example.ui.screens.RemindersScreen
import com.example.ui.screens.TodayScreen
import com.example.ui.theme.DaymarkTheme

private enum class DaymarkDestination {
    TODAY, REMINDERS, HISTORY
}

class MainActivity : ComponentActivity() {

    private val viewModel: DaymarkViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT)
        )
        NotificationHelper.ensureChannels(this)
        handleIncomingIntent(intent)

        setContent {
            DaymarkTheme {
                DaymarkApp(viewModel = viewModel)
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleIncomingIntent(intent)
    }

    private fun handleIncomingIntent(intent: Intent?) {
        if (intent == null) return
        if (intent.action == ACTION_QUICK_ADD || intent.getBooleanExtra(EXTRA_OPEN_QUICK_ADD, false)) {
            viewModel.requestQuickAdd()
            intent.removeExtra(EXTRA_OPEN_QUICK_ADD)
        }
    }

    companion object {
        const val ACTION_QUICK_ADD = "com.example.action.QUICK_ADD"
        const val EXTRA_OPEN_QUICK_ADD = "extra_open_quick_add"
    }
}

@Composable
private fun DaymarkApp(viewModel: DaymarkViewModel) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val openQuickAdd by viewModel.openQuickAddRequest.collectAsStateWithLifecycle()

    var currentDestination by rememberSaveable { mutableStateOf(DaymarkDestination.TODAY) }
    var showComposer by remember { mutableStateOf(false) }
    var editingTask by remember { mutableStateOf<TaskEntity?>(null) }

    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                viewModel.refreshCurrentDate()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    LaunchedEffect(openQuickAdd) {
        if (openQuickAdd) {
            currentDestination = DaymarkDestination.TODAY
            editingTask = null
            showComposer = true
            viewModel.consumeQuickAddRequest()
        }
    }

    Crossfade(
        targetState = currentDestination,
        label = "destination_transition"
    ) { destination ->
        when (destination) {
            DaymarkDestination.TODAY -> {
                TodayScreen(
                    uiState = uiState,
                    onOpenNewTask = {
                        editingTask = null
                        showComposer = true
                    },
                    onEditTask = { task ->
                        editingTask = task
                        showComposer = true
                    },
                    onToggleTask = viewModel::toggleTaskCompletion,
                    onDeleteTask = viewModel::deleteTask,
                    onUndoDelete = viewModel::undoDelete,
                    onMoveToToday = viewModel::moveToToday,
                    onMoveAllOverdueToToday = viewModel::moveAllOverdueToToday,
                    onOpenHistory = { currentDestination = DaymarkDestination.HISTORY },
                    onOpenReminders = { currentDestination = DaymarkDestination.REMINDERS }
                )
            }

            DaymarkDestination.REMINDERS -> {
                RemindersScreen(
                    prefs = uiState.reminderPrefs,
                    onBack = { currentDestination = DaymarkDestination.TODAY },
                    onToggleDailyNudge = viewModel::setDailyNudgeEnabled,
                    onUpdateDailyNudgeTime = viewModel::setDailyNudgeTime,
                    onToggleMorningOverdue = viewModel::setMorningOverdueEnabled,
                    onUpdateMorningOverdueTime = viewModel::setMorningOverdueTime
                )
            }

            DaymarkDestination.HISTORY -> {
                HistoryScreen(
                    groups = uiState.historyGroups,
                    onBack = { currentDestination = DaymarkDestination.TODAY },
                    onClearHistory = viewModel::clearPastHistory
                )
            }
        }
    }

    if (showComposer) {
        TaskComposerSheet(
            editingTask = editingTask,
            todayIso = uiState.todayIso,
            onDismiss = {
                showComposer = false
                editingTask = null
            },
            onSave = { title, note, reminderMillis ->
                val target = editingTask
                if (target == null) {
                    viewModel.addTaskForToday(title, note, reminderMillis)
                } else {
                    viewModel.updateTask(target, title, note, reminderMillis)
                }
            },
            onDelete = { task -> viewModel.deleteTask(task) }
        )
    }
}
