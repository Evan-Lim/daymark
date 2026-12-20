package com.example.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.AppDatabase
import com.example.data.LocalDay
import com.example.data.ReminderPreferences
import com.example.data.ReminderPreferencesRepository
import com.example.data.TaskEntity
import com.example.data.TaskRepository
import com.example.reminder.ReminderScheduler
import com.example.widget.DaymarkWidgetProvider
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class OverdueTaskItem(
    val task: TaskEntity,
    val overdueLabel: String,
    val daysOverdue: Int
)

data class HistoryDayGroup(
    val dateIso: String,
    val formattedDate: String,
    val tasks: List<TaskEntity>
)

data class DaymarkUiState(
    val todayIso: String = LocalDay.today(),
    val headerDateLabel: String = LocalDay.formatHeaderDate(LocalDay.today()),
    val overdueTasks: List<OverdueTaskItem> = emptyList(),
    val todayTasks: List<TaskEntity> = emptyList(),
    val completedTodayTasks: List<TaskEntity> = emptyList(),
    val historyGroups: List<HistoryDayGroup> = emptyList(),
    val reminderPrefs: ReminderPreferences = ReminderPreferences(),
    val isLoaded: Boolean = false
) {
    val totalTodayCount: Int get() = todayTasks.size + completedTodayTasks.size
    val completedTodayCount: Int get() = completedTodayTasks.size
    val completionProgress: Float
        get() = if (totalTodayCount == 0) 0f else completedTodayCount.toFloat() / totalTodayCount.toFloat()
    val isCompletelyEmpty: Boolean
        get() = isLoaded && overdueTasks.isEmpty() && todayTasks.isEmpty() && completedTodayTasks.isEmpty()
}

class DaymarkViewModel(application: Application) : AndroidViewModel(application) {
    private val appContext = application.applicationContext
    private val repository = TaskRepository(AppDatabase.getInstance(appContext).taskDao())
    private val prefsRepository = ReminderPreferencesRepository(appContext)

    private val _currentDate = MutableStateFlow(LocalDay.today())
    private val _openQuickAddRequest = MutableStateFlow(false)
    val openQuickAddRequest: StateFlow<Boolean> = _openQuickAddRequest.asStateFlow()

    private var recentlyDeletedTask: TaskEntity? = null

    val uiState: StateFlow<DaymarkUiState> = combine(
        repository.allTasks,
        prefsRepository.preferencesFlow,
        _currentDate
    ) { allTasks, prefs, todayIso ->
        val overdue = allTasks
            .filter { !it.isCompleted && LocalDay.isOverdue(it.dueDate, todayIso) }
            .sortedWith(compareBy<TaskEntity> { it.dueDate }.thenByDescending { it.createdAtMillis })
            .map { task ->
                OverdueTaskItem(
                    task = task,
                    overdueLabel = LocalDay.formatOverdueLabel(task.dueDate, todayIso),
                    daysOverdue = LocalDay.daysBetween(task.dueDate, todayIso)
                )
            }

        val todayActive = allTasks
            .filter { !it.isCompleted && it.dueDate >= todayIso }
            .sortedWith(
                compareBy<TaskEntity> { it.reminderTimeMillis == null }
                    .thenBy { it.reminderTimeMillis ?: Long.MAX_VALUE }
                    .thenByDescending { it.createdAtMillis }
            )

        val completedToday = allTasks
            .filter { it.isCompleted && it.completedDate == todayIso }
            .sortedByDescending { it.completedAtMillis ?: it.createdAtMillis }

        val historyGroups = allTasks
            .filter { it.isCompleted && it.completedDate != null && it.completedDate < todayIso }
            .groupBy { it.completedDate!! }
            .entries
            .sortedByDescending { it.key }
            .map { (dateIso, items) ->
                HistoryDayGroup(
                    dateIso = dateIso,
                    formattedDate = LocalDay.formatHistoryDate(dateIso, todayIso),
                    tasks = items.sortedByDescending { it.completedAtMillis ?: it.createdAtMillis }
                )
            }

        DaymarkUiState(
            todayIso = todayIso,
            headerDateLabel = LocalDay.formatHeaderDate(todayIso),
            overdueTasks = overdue,
            todayTasks = todayActive,
            completedTodayTasks = completedToday,
            historyGroups = historyGroups,
            reminderPrefs = prefs,
            isLoaded = true
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = DaymarkUiState()
    )

    init {
        viewModelScope.launch {
            ReminderScheduler.rescheduleAll(appContext)
        }
    }

    fun refreshCurrentDate() {
        val latest = LocalDay.today()
        if (_currentDate.value != latest) {
            _currentDate.value = latest
            DaymarkWidgetProvider.refreshAll(appContext)
        }
    }

    fun requestQuickAdd() {
        _openQuickAddRequest.value = true
    }

    fun consumeQuickAddRequest() {
        _openQuickAddRequest.value = false
    }

    fun addTaskForToday(title: String, note: String, reminderTimeMillis: Long?) {
        if (title.isBlank()) return
        viewModelScope.launch {
            val todayIso = LocalDay.today()
            _currentDate.value = todayIso
            val created = repository.createTaskForToday(
                title = title,
                note = note,
                reminderTimeMillis = reminderTimeMillis,
                todayIso = todayIso
            )
            ReminderScheduler.scheduleTaskReminder(appContext, created)
            DaymarkWidgetProvider.refreshAll(appContext)
        }
    }

    fun updateTask(task: TaskEntity, newTitle: String, newNote: String, newReminderTimeMillis: Long?) {
        if (newTitle.isBlank()) return
        viewModelScope.launch {
            val updated = repository.updateTaskDetails(
                task = task,
                newTitle = newTitle,
                newNote = newNote,
                newReminderTimeMillis = newReminderTimeMillis
            )
            ReminderScheduler.scheduleTaskReminder(appContext, updated)
            DaymarkWidgetProvider.refreshAll(appContext)
        }
    }

    fun toggleTaskCompletion(taskId: Long) {
        viewModelScope.launch {
            val updated = repository.toggleCompletion(taskId)
            if (updated != null) {
                if (updated.isCompleted) {
                    ReminderScheduler.cancelTaskReminder(appContext, updated.id)
                } else {
                    ReminderScheduler.scheduleTaskReminder(appContext, updated)
                }
                DaymarkWidgetProvider.refreshAll(appContext)
            }
        }
    }

    fun moveToToday(task: TaskEntity) {
        viewModelScope.launch {
            val todayIso = LocalDay.today()
            _currentDate.value = todayIso
            repository.moveToToday(task, todayIso)
            DaymarkWidgetProvider.refreshAll(appContext)
        }
    }

    fun moveAllOverdueToToday() {
        viewModelScope.launch {
            val todayIso = LocalDay.today()
            _currentDate.value = todayIso
            repository.moveAllOverdueToToday(todayIso)
            DaymarkWidgetProvider.refreshAll(appContext)
        }
    }

    fun deleteTask(task: TaskEntity) {
        viewModelScope.launch {
            recentlyDeletedTask = task
            repository.deleteTask(task.id)
            ReminderScheduler.cancelTaskReminder(appContext, task.id)
            DaymarkWidgetProvider.refreshAll(appContext)
        }
    }

    fun undoDelete() {
        val snapshot = recentlyDeletedTask ?: return
        recentlyDeletedTask = null
        viewModelScope.launch {
            val restored = repository.restoreTask(snapshot)
            if (!restored.isCompleted) {
                ReminderScheduler.scheduleTaskReminder(appContext, restored)
            }
            DaymarkWidgetProvider.refreshAll(appContext)
        }
    }

    fun setDailyNudgeEnabled(enabled: Boolean) {
        viewModelScope.launch {
            prefsRepository.setDailyNudgeEnabled(enabled)
            ReminderScheduler.syncDailySchedules(appContext, prefsRepository.getCurrentPreferences())
        }
    }

    fun setDailyNudgeTime(hour: Int, minute: Int) {
        viewModelScope.launch {
            prefsRepository.setDailyNudgeTime(hour, minute)
            ReminderScheduler.syncDailySchedules(appContext, prefsRepository.getCurrentPreferences())
        }
    }

    fun setMorningOverdueEnabled(enabled: Boolean) {
        viewModelScope.launch {
            prefsRepository.setMorningOverdueEnabled(enabled)
            ReminderScheduler.syncDailySchedules(appContext, prefsRepository.getCurrentPreferences())
        }
    }

    fun setMorningOverdueTime(hour: Int, minute: Int) {
        viewModelScope.launch {
            prefsRepository.setMorningOverdueTime(hour, minute)
            ReminderScheduler.syncDailySchedules(appContext, prefsRepository.getCurrentPreferences())
        }
    }

    fun clearPastHistory() {
        viewModelScope.launch {
            repository.clearPastHistory(LocalDay.today())
        }
    }
}
