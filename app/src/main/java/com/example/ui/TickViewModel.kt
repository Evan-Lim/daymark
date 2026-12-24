package com.example.ui

import android.content.Context
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.ActiveTimerRepository
import com.example.data.ActiveTimerState
import com.example.data.CloudExam
import com.example.data.CloudTask
import com.example.data.FocusSession
import com.example.data.LocalDay
import com.example.data.ReminderPreferences
import com.example.data.ReminderPreferencesRepository
import com.example.data.TaskEntity
import com.example.data.TickCloudRepository
import com.example.reminder.ReminderScheduler
import com.example.timer.FocusTimerService
import com.example.widget.DaymarkWidgetProvider
import com.example.widget.FocusTimerWidgetProvider
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlin.math.max
import kotlin.math.min

private const val VM_TAG = "TickViewModel"

data class OverdueCloudTaskItem(
    val task: CloudTask,
    val overdueLabel: String,
    val daysOverdue: Int
)

data class CloudHistoryDayGroup(
    val dateIso: String,
    val formattedDate: String,
    val tasks: List<CloudTask>
)

data class DayStatistics(
    val dateIso: String,
    val formattedDate: String,
    val totalFocusSeconds: Long,
    val maxFocusSeconds: Long,
    val firstStartMillis: Long?,
    val lastEndMillis: Long?,
    val hourlyMinutes: List<Int>,
    val sessionCount: Int,
    val completedTasksCount: Int
)

sealed interface TimelineEntry {
    data class Gap(
        val startMillis: Long,
        val endMillis: Long,
        val durationSeconds: Long,
        val isShortBreak: Boolean
    ) : TimelineEntry

    data class Session(
        val session: FocusSession
    ) : TimelineEntry

    data class LiveRunning(
        val startMillis: Long,
        val nowMillis: Long,
        val durationSeconds: Long
    ) : TimelineEntry
}

enum class StatsPeriod {
    MONTHLY,
    WEEKLY
}

data class TickUiState(
    val userId: String = "",
    val todayIso: String = LocalDay.today(),
    val headerDateLabel: String = LocalDay.formatHeaderDate(LocalDay.today()),
    val nowMillis: Long = System.currentTimeMillis(),
    val currentClockText: String = LocalDay.formatClockHms(),
    val percentOfDayLeft: Double = LocalDay.percentOfDayLeft(),
    val isStudying: Boolean = false,
    val activeSessionStartMillis: Long? = null,
    val currentSessionSeconds: Long = 0L,
    val loggedTodaySeconds: Long = 0L,
    val totalStudiedTodaySeconds: Long = 0L,
    val recentDailyTotals: Map<String, Long> = emptyMap(),
    val overdueTasks: List<OverdueCloudTaskItem> = emptyList(),
    val todayTasks: List<CloudTask> = emptyList(),
    val upcomingTasks: List<CloudTask> = emptyList(),
    val completedTodayTasks: List<CloudTask> = emptyList(),
    val historyGroups: List<CloudHistoryDayGroup> = emptyList(),
    val allSessions: List<FocusSession> = emptyList(),
    val upcomingExams: List<CloudExam> = emptyList(),
    val pastExams: List<CloudExam> = emptyList(),
    val closestExam: CloudExam? = null,
    val closestExamBadge: String? = null,
    val statsPeriod: StatsPeriod = StatsPeriod.MONTHLY,
    val selectedMonthYear: Pair<Int, Int> = run {
        val (y, m, _) = LocalDay.parseYmd(LocalDay.today())
        y to m
    },
    val selectedWeekStartIso: String = LocalDay.weekStartIso(LocalDay.today()),
    val selectedDateIso: String = LocalDay.today(),
    val monthDailyTotals: Map<String, Long> = emptyMap(),
    val monthTotalSeconds: Long = 0L,
    val monthDailyAverageSeconds: Long = 0L,
    val monthBestDaySeconds: Long = 0L,
    val weekDailyTotals: List<Pair<String, Long>> = emptyList(),
    val weekTotalSeconds: Long = 0L,
    val weekDailyAverageSeconds: Long = 0L,
    val weekBestDaySeconds: Long = 0L,
    val selectedDayStats: DayStatistics = DayStatistics(
        dateIso = LocalDay.today(),
        formattedDate = LocalDay.formatShortDayHeader(LocalDay.today()),
        totalFocusSeconds = 0L,
        maxFocusSeconds = 0L,
        firstStartMillis = null,
        lastEndMillis = null,
        hourlyMinutes = List(24) { 0 },
        sessionCount = 0,
        completedTasksCount = 0
    ),
    val timelineEntries: List<TimelineEntry> = emptyList(),
    val reminderPrefs: ReminderPreferences = ReminderPreferences(),
    val isLoaded: Boolean = false,
    val errorMessage: String? = null
) {
    val totalTodayTaskCount: Int get() = todayTasks.size + completedTodayTasks.size
    val completedTodayCount: Int get() = completedTodayTasks.size
    val taskProgress: Float
        get() = if (totalTodayTaskCount == 0) 0f else completedTodayCount.toFloat() / totalTodayTaskCount.toFloat()
    val hasNoTasks: Boolean
        get() = isLoaded && overdueTasks.isEmpty() && todayTasks.isEmpty() && upcomingTasks.isEmpty() && completedTodayTasks.isEmpty()
}

class TickViewModel(
    private val currentUserId: String,
    private val cloudRepository: TickCloudRepository,
    private val activeTimerRepository: ActiveTimerRepository,
    private val prefsRepository: ReminderPreferencesRepository,
    private val appContext: Context
) : ViewModel() {

    private val _selectedDateIso = MutableStateFlow(LocalDay.today())
    private val _selectedMonthYear = MutableStateFlow(
        LocalDay.parseYmd(LocalDay.today()).let { (y, m, _) -> y to m }
    )
    private val _selectedWeekStartIso = MutableStateFlow(LocalDay.weekStartIso(LocalDay.today()))
    private val _statsPeriod = MutableStateFlow(StatsPeriod.MONTHLY)
    private val _errorMessage = MutableStateFlow<String?>(null)
    private val _openQuickAddRequest = MutableStateFlow(false)
    val openQuickAddRequest: StateFlow<Boolean> = _openQuickAddRequest.asStateFlow()

    private var recentlyDeletedTask: CloudTask? = null
    private var recentlyDeletedSession: FocusSession? = null
    private var lastLocallyStoppedStartMs: Long? = null
    private var confirmedRemoteStartMs: Long? = null
    private var lastLocalStartWallMs: Long = 0L

    private val tickerFlow = flow {
        while (true) {
            emit(System.currentTimeMillis())
            delay(1_000L)
        }
    }

    private val tasksFlow = cloudRepository.observeTasks(currentUserId)
        .onEach { tasks ->
            cloudRepository.syncTasksToLocalWidgetCache(tasks)
            DaymarkWidgetProvider.refreshAll(appContext)
        }
        .catch { error ->
            val firestoreError = generateSequence(error) { it.cause }
                .filterIsInstance<FirebaseFirestoreException>()
                .firstOrNull()
            if (firestoreError == null && error is CancellationException) throw error
            val root = firestoreError ?: error
            Log.w(VM_TAG, "Error observing tasks", root)
            _errorMessage.value = root.localizedMessage ?: "Unable to sync tasks"
            emit(emptyList())
        }

    private val sessionsFlow = cloudRepository.observeSessions(currentUserId)
        .onEach { sessions ->
            val todayIso = LocalDay.today()
            val loggedToday = sessions
                .filter { it.studyDate == todayIso }
                .sumOf { it.durationSeconds }
            activeTimerRepository.updateTodayLoggedMirror(todayIso, loggedToday)
            FocusTimerWidgetProvider.refreshAll(appContext)
        }
        .catch { error ->
            val firestoreError = generateSequence(error) { it.cause }
                .filterIsInstance<FirebaseFirestoreException>()
                .firstOrNull()
            if (firestoreError == null && error is CancellationException) throw error
            val root = firestoreError ?: error
            Log.w(VM_TAG, "Error observing sessions", root)
            _errorMessage.value = root.localizedMessage ?: "Unable to sync focus sessions"
            emit(emptyList())
        }

    private val examsFlow = cloudRepository.observeExams(currentUserId)
        .onEach { exams ->
            val todayIso = LocalDay.today()
            val closestDate = exams
                .filter { it.examDate >= todayIso }
                .minByOrNull { it.examDate }
                ?.examDate
            activeTimerRepository.updateClosestExamDate(closestDate)
            FocusTimerWidgetProvider.refreshAll(appContext)
        }
        .catch { error ->
            val firestoreError = generateSequence(error) { it.cause }
                .filterIsInstance<FirebaseFirestoreException>()
                .firstOrNull()
            if (firestoreError == null && error is CancellationException) throw error
            val root = firestoreError ?: error
            Log.w(VM_TAG, "Error observing exams", root)
            _errorMessage.value = root.localizedMessage ?: "Unable to sync exam dates"
            emit(emptyList())
        }

    private data class CloudSnapshot(
        val tasks: List<CloudTask>,
        val sessions: List<FocusSession>,
        val exams: List<CloudExam>
    )

    private val cloudSnapshotFlow = combine(tasksFlow, sessionsFlow, examsFlow) { tasks, sessions, exams ->
        CloudSnapshot(tasks, sessions, exams)
    }

    private data class CoreSnapshot(
        val cloud: CloudSnapshot,
        val timerState: ActiveTimerState,
        val prefs: ReminderPreferences,
        val nowMillis: Long
    )

    private val coreFlow = combine(
        cloudSnapshotFlow,
        activeTimerRepository.timerStateFlow,
        prefsRepository.preferencesFlow,
        tickerFlow
    ) { cloud, timerState, prefs, nowMillis ->
        CoreSnapshot(cloud, timerState, prefs, nowMillis)
    }

    private data class SelectionSnapshot(
        val selectedDateIso: String,
        val selectedMonthYear: Pair<Int, Int>,
        val selectedWeekStartIso: String,
        val statsPeriod: StatsPeriod
    )

    private val selectionFlow = combine(
        _selectedDateIso,
        _selectedMonthYear,
        _selectedWeekStartIso,
        _statsPeriod
    ) { selectedDateIso, selectedMonthYear, selectedWeekStartIso, statsPeriod ->
        SelectionSnapshot(selectedDateIso, selectedMonthYear, selectedWeekStartIso, statsPeriod)
    }

    val uiState: StateFlow<TickUiState> = combine(
        coreFlow,
        selectionFlow,
        _errorMessage
    ) { core, selection, errorMsg ->
        buildUiState(core, selection, errorMsg)
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000L),
        initialValue = TickUiState(userId = currentUserId)
    )

    init {
        viewModelScope.launch {
            Firebase.auth.currentUser?.let { user ->
                if (user.uid == currentUserId) {
                    cloudRepository.ensureUserProfile(user)
                }
            }
            ReminderScheduler.rescheduleAll(appContext)
            val active = activeTimerRepository.getCurrentState()
            if (active.isRunning && active.userId == currentUserId && active.startTimeMillis != null) {
                FocusTimerService.start(appContext, active.startTimeMillis)
            } else if (active.isRunning && active.userId != currentUserId) {
                activeTimerRepository.clear()
                FocusTimerService.stopSilent(appContext)
            }
            FocusTimerWidgetProvider.refreshAll(appContext)
        }
    }

    private fun buildUiState(
        core: CoreSnapshot,
        selection: SelectionSnapshot,
        errorMsg: String?
    ): TickUiState {
        val selectedDateIso = selection.selectedDateIso
        val selectedMonthYear = selection.selectedMonthYear
        val selectedWeekStartIso = selection.selectedWeekStartIso
        val statsPeriod = selection.statsPeriod
        val tasks = core.cloud.tasks
        val sessions = core.cloud.sessions
        val exams = core.cloud.exams
        val nowMs = core.nowMillis
        val todayIso = LocalDay.studyDateForMillis(nowMs)
        val isTimerForMe = core.timerState.isRunning && core.timerState.userId == currentUserId
        val activeStartMs = if (isTimerForMe) core.timerState.startTimeMillis else null
        val currentSessionSec = if (activeStartMs != null) {
            max(0L, (nowMs - activeStartMs) / 1000L)
        } else {
            0L
        }

        val todayStartMs = LocalDay.studyDayStartMillis(todayIso)
        val liveTodaySec = if (activeStartMs != null) {
            val effectiveStart = max(activeStartMs, todayStartMs)
            max(0L, (nowMs - effectiveStart) / 1000L)
        } else {
            0L
        }

        val loggedTodaySec = sessions
            .filter { it.studyDate == todayIso }
            .sumOf { it.durationSeconds }
        val totalTodaySec = loggedTodaySec + liveTodaySec

        // 35-day rolling daily totals synced to PublicProfile for Today / Weekly / Monthly leaderboards
        val recent35Dates = (0..34).map { offset -> LocalDay.plusDays(todayIso, -offset) }.toSet()
        val recentDailyMap = mutableMapOf<String, Long>()
        for (sess in sessions) {
            if (sess.studyDate in recent35Dates) {
                recentDailyMap[sess.studyDate] = (recentDailyMap[sess.studyDate] ?: 0L) + sess.durationSeconds
            }
        }

        // Exam D-Days partitioning: closest upcoming (examDate >= todayIso) featured on Home
        val upcomingExams = exams
            .filter { it.examDate >= todayIso }
            .sortedWith(compareBy<CloudExam> { it.examDate }.thenBy { it.createdAtMillis })
        val pastExams = exams
            .filter { it.examDate < todayIso }
            .sortedWith(compareByDescending<CloudExam> { it.examDate }.thenByDescending { it.createdAtMillis })
        val closestExam = upcomingExams.firstOrNull()
        val closestExamBadge = closestExam?.let { LocalDay.formatDdayBadge(it.examDate, todayIso) }

        // Tasks partitioning using 5:00 AM study date
        val overdue = tasks
            .filter { !it.completed && LocalDay.isOverdue(it.dueDate, todayIso) }
            .sortedWith(compareBy<CloudTask> { it.dueDate }.thenByDescending { it.createdAtMillis })
            .map { task ->
                OverdueCloudTaskItem(
                    task = task,
                    overdueLabel = LocalDay.formatOverdueLabel(task.dueDate, todayIso),
                    daysOverdue = LocalDay.daysBetween(task.dueDate, todayIso)
                )
            }

        val todayActive = tasks
            .filter { !it.completed && it.dueDate == todayIso }
            .sortedWith(
                compareBy<CloudTask> { it.reminderTimeMillis == null }
                    .thenBy { it.reminderTimeMillis ?: Long.MAX_VALUE }
                    .thenByDescending { it.createdAtMillis }
            )

        val upcoming = tasks
            .filter { !it.completed && LocalDay.isUpcoming(it.dueDate, todayIso) }
            .sortedWith(compareBy<CloudTask> { it.dueDate }.thenByDescending { it.createdAtMillis })

        val completedToday = tasks
            .filter { it.completed && it.completedDate == todayIso }
            .sortedByDescending { it.completedAtMillis ?: it.createdAtMillis }

        val historyGroups = tasks
            .filter { it.completed && it.completedDate != null && it.completedDate < todayIso }
            .groupBy { it.completedDate!! }
            .entries
            .sortedByDescending { it.key }
            .map { (dateIso, items) ->
                CloudHistoryDayGroup(
                    dateIso = dateIso,
                    formattedDate = LocalDay.formatHistoryDate(dateIso, todayIso),
                    tasks = items.sortedByDescending { it.completedAtMillis ?: it.createdAtMillis }
                )
            }

        // Monthly heatmap map
        val (selYear, selMonth) = selectedMonthYear
        val monthPrefix = String.format(java.util.Locale.US, "%04d-%02d-", selYear, selMonth)
        val dailyTotalsMap = mutableMapOf<String, Long>()
        for (session in sessions) {
            if (session.studyDate.startsWith(monthPrefix)) {
                dailyTotalsMap[session.studyDate] =
                    (dailyTotalsMap[session.studyDate] ?: 0L) + session.durationSeconds
            }
        }
        if (liveTodaySec > 0L && todayIso.startsWith(monthPrefix)) {
            dailyTotalsMap[todayIso] = (dailyTotalsMap[todayIso] ?: 0L) + liveTodaySec
        }
        val monthTotalSec = dailyTotalsMap.values.sum()
        val monthBestDaySec = dailyTotalsMap.values.maxOrNull() ?: 0L
        val (todayY, todayM, todayD) = LocalDay.parseYmd(todayIso)
        val daysInSelectedMonth = java.util.Calendar.getInstance().apply {
            set(java.util.Calendar.YEAR, selYear)
            set(java.util.Calendar.MONTH, selMonth - 1)
            set(java.util.Calendar.DAY_OF_MONTH, 1)
        }.getActualMaximum(java.util.Calendar.DAY_OF_MONTH)
        val elapsedDaysInMonth = if (selYear == todayY && selMonth == todayM) {
            todayD.coerceIn(1, daysInSelectedMonth)
        } else {
            daysInSelectedMonth
        }
        val monthDailyAvgSec = if (elapsedDaysInMonth > 0) monthTotalSec / elapsedDaysInMonth else 0L

        // Weekly Mon–Sun totals (5:00 AM study-day anchored)
        val weekDays = LocalDay.weekDaysIso(selectedWeekStartIso)
        val weekDaySet = weekDays.toSet()
        val weekMap = mutableMapOf<String, Long>()
        for (session in sessions) {
            if (session.studyDate in weekDaySet) {
                weekMap[session.studyDate] = (weekMap[session.studyDate] ?: 0L) + session.durationSeconds
            }
        }
        if (liveTodaySec > 0L && todayIso in weekDaySet) {
            weekMap[todayIso] = (weekMap[todayIso] ?: 0L) + liveTodaySec
        }
        val weekDailyTotals = weekDays.map { iso -> iso to (weekMap[iso] ?: 0L) }
        val weekTotalSec = weekDailyTotals.sumOf { it.second }
        val elapsedDaysInWeek = if (todayIso in weekDaySet) {
            (LocalDay.daysBetween(selectedWeekStartIso, todayIso) + 1).coerceIn(1, 7)
        } else {
            7
        }
        val weekDailyAvgSec = if (elapsedDaysInWeek > 0) weekTotalSec / elapsedDaysInWeek else 0L
        val weekBestDaySec = weekDailyTotals.maxOfOrNull { it.second } ?: 0L

        // Selected day detailed stats
        val daySessions = sessions
            .filter { it.studyDate == selectedDateIso }
            .sortedBy { it.startTimeMillis }

        val extraLiveForSelected = if (selectedDateIso == todayIso && activeStartMs != null) {
            liveTodaySec
        } else {
            0L
        }
        val dayTotalSec = daySessions.sumOf { it.durationSeconds } + extraLiveForSelected
        val dayMaxFocus = max(
            daySessions.maxOfOrNull { it.durationSeconds } ?: 0L,
            extraLiveForSelected
        )
        val firstStart = listOfNotNull(
            daySessions.firstOrNull()?.startTimeMillis,
            if (selectedDateIso == todayIso && activeStartMs != null) max(activeStartMs, todayStartMs) else null
        ).minOrNull()
        val lastEnd = listOfNotNull(
            daySessions.lastOrNull()?.endTimeMillis,
            if (selectedDateIso == todayIso && activeStartMs != null) nowMs else null
        ).maxOrNull()

        val hourlySeconds = LongArray(24)
        for (sess in daySessions) {
            accumulateHourlyBuckets(sess.startTimeMillis, sess.endTimeMillis, selectedDateIso, hourlySeconds)
        }
        if (selectedDateIso == todayIso && activeStartMs != null && nowMs > activeStartMs) {
            accumulateHourlyBuckets(max(activeStartMs, todayStartMs), nowMs, selectedDateIso, hourlySeconds)
        }
        val hourlyMinutes = hourlySeconds.map { (it / 60L).toInt().coerceIn(0, 60) }

        val completedOnSelectedDay = tasks.count { it.completed && it.completedDate == selectedDateIso }
        val selectedStats = DayStatistics(
            dateIso = selectedDateIso,
            formattedDate = LocalDay.formatShortDayHeader(selectedDateIso),
            totalFocusSeconds = dayTotalSec,
            maxFocusSeconds = dayMaxFocus,
            firstStartMillis = firstStart,
            lastEndMillis = lastEnd,
            hourlyMinutes = hourlyMinutes,
            sessionCount = daySessions.size + if (extraLiveForSelected > 0L) 1 else 0,
            completedTasksCount = completedOnSelectedDay
        )

        val timelineEntries = buildTimelineEntries(
            dateIso = selectedDateIso,
            todayIso = todayIso,
            nowMs = nowMs,
            sessions = daySessions,
            activeStartMs = if (selectedDateIso == todayIso) activeStartMs else null
        )

        return TickUiState(
            userId = currentUserId,
            todayIso = todayIso,
            headerDateLabel = LocalDay.formatHeaderDate(todayIso),
            nowMillis = nowMs,
            currentClockText = LocalDay.formatClockHms(nowMs),
            percentOfDayLeft = LocalDay.percentOfDayLeft(nowMs),
            isStudying = isTimerForMe,
            activeSessionStartMillis = activeStartMs,
            currentSessionSeconds = currentSessionSec,
            loggedTodaySeconds = loggedTodaySec,
            totalStudiedTodaySeconds = totalTodaySec,
            recentDailyTotals = recentDailyMap,
            overdueTasks = overdue,
            todayTasks = todayActive,
            upcomingTasks = upcoming,
            completedTodayTasks = completedToday,
            historyGroups = historyGroups,
            allSessions = sessions,
            upcomingExams = upcomingExams,
            pastExams = pastExams,
            closestExam = closestExam,
            closestExamBadge = closestExamBadge,
            statsPeriod = statsPeriod,
            selectedMonthYear = selectedMonthYear,
            selectedWeekStartIso = selectedWeekStartIso,
            selectedDateIso = selectedDateIso,
            monthDailyTotals = dailyTotalsMap,
            monthTotalSeconds = monthTotalSec,
            monthDailyAverageSeconds = monthDailyAvgSec,
            monthBestDaySeconds = monthBestDaySec,
            weekDailyTotals = weekDailyTotals,
            weekTotalSeconds = weekTotalSec,
            weekDailyAverageSeconds = weekDailyAvgSec,
            weekBestDaySeconds = weekBestDaySec,
            selectedDayStats = selectedStats,
            timelineEntries = timelineEntries,
            reminderPrefs = core.prefs,
            isLoaded = true,
            errorMessage = errorMsg
        )
    }

    private fun accumulateHourlyBuckets(
        startMs: Long,
        endMs: Long,
        studyDateIso: String,
        buckets: LongArray
    ) {
        val dayStart = LocalDay.studyDayStartMillis(studyDateIso)
        val dayEnd = LocalDay.studyDayEndMillis(studyDateIso)
        val clampedStart = max(startMs, dayStart)
        val clampedEnd = min(endMs, dayEnd)
        if (clampedEnd <= clampedStart) return

        val hourMs = 3_600_000L
        var cursor = clampedStart
        while (cursor < clampedEnd) {
            val bucketIdx = ((cursor - dayStart) / hourMs).toInt().coerceIn(0, 23)
            val bucketEnd = dayStart + (bucketIdx + 1) * hourMs
            val sliceEnd = min(clampedEnd, bucketEnd)
            buckets[bucketIdx] += max(0L, (sliceEnd - cursor) / 1000L)
            cursor = sliceEnd
        }
    }

    private fun buildTimelineEntries(
        dateIso: String,
        todayIso: String,
        nowMs: Long,
        sessions: List<FocusSession>,
        activeStartMs: Long?
    ): List<TimelineEntry> {
        val dayStart = LocalDay.studyDayStartMillis(dateIso)
        val dayEnd = LocalDay.studyDayEndMillis(dateIso)
        val effectiveEnd = when {
            dateIso == todayIso -> min(nowMs, dayEnd)
            dateIso > todayIso -> dayStart
            else -> dayEnd
        }

        val entries = mutableListOf<TimelineEntry>()
        var cursor = dayStart

        for (session in sessions) {
            val sStart = max(session.startTimeMillis, dayStart)
            val sEnd = min(session.endTimeMillis, dayEnd)
            if (sStart - cursor >= 60_000L) {
                val gapSec = (sStart - cursor) / 1000L
                val isShortBreak = entries.isNotEmpty() && gapSec < 3600L
                entries.add(TimelineEntry.Gap(cursor, sStart, gapSec, isShortBreak))
            }
            entries.add(TimelineEntry.Session(session))
            cursor = max(cursor, sEnd)
        }

        if (activeStartMs != null) {
            val liveStart = max(activeStartMs, dayStart)
            if (liveStart - cursor >= 60_000L) {
                val gapSec = (liveStart - cursor) / 1000L
                val isShortBreak = entries.isNotEmpty() && gapSec < 3600L
                entries.add(TimelineEntry.Gap(cursor, liveStart, gapSec, isShortBreak))
            }
            val liveDuration = max(0L, (nowMs - liveStart) / 1000L)
            entries.add(TimelineEntry.LiveRunning(liveStart, nowMs, liveDuration))
            cursor = max(cursor, nowMs)
        } else if (effectiveEnd - cursor >= 60_000L) {
            val gapSec = (effectiveEnd - cursor) / 1000L
            entries.add(TimelineEntry.Gap(cursor, effectiveEnd, gapSec, isShortBreak = false))
        }

        return entries
    }

    // --- Focus Timer Actions ---

    fun toggleFocusTimer() {
        if (uiState.value.isStudying) {
            stopAndSaveFocusTimer()
        } else {
            startFocusTimer()
        }
    }

    fun startFocusTimer() {
        viewModelScope.launch {
            val nowMs = System.currentTimeMillis()
            lastLocalStartWallMs = nowMs
            lastLocallyStoppedStartMs = null
            confirmedRemoteStartMs = null
            activeTimerRepository.setRunning(currentUserId, nowMs)
            FocusTimerService.start(appContext, nowMs)
            FocusTimerWidgetProvider.refreshAll(appContext)
        }
    }

    fun stopAndSaveFocusTimer() {
        viewModelScope.launch {
            val active = activeTimerRepository.getCurrentState()
            val startMs = active.startTimeMillis
            if (startMs != null) {
                lastLocallyStoppedStartMs = startMs
            }
            confirmedRemoteStartMs = null
            activeTimerRepository.clear()
            FocusTimerService.stopSilent(appContext)
            if (startMs != null) {
                val endMs = System.currentTimeMillis()
                if (endMs - startMs >= 1000L) {
                    val todayIso = LocalDay.studyDateForMillis(endMs)
                    val todayStartMs = LocalDay.studyDayStartMillis(todayIso)
                    val addedTodaySec = max(0L, (endMs - max(startMs, todayStartMs)) / 1000L)
                    activeTimerRepository.addLoggedSecondsForToday(todayIso, addedTodaySec)
                    val result = cloudRepository.logFocusSession(
                        userId = currentUserId,
                        startTimeMillis = startMs,
                        endTimeMillis = endMs,
                        label = "Focus session",
                        note = "",
                        manual = false
                    )
                    result.onFailure { err ->
                        _errorMessage.value = err.localizedMessage ?: "Failed to save focus session"
                    }
                }
            }
            FocusTimerWidgetProvider.refreshAll(appContext)
        }
    }

    fun wasJustStoppedLocally(startMillis: Long?): Boolean {
        return startMillis != null && startMillis == lastLocallyStoppedStartMs
    }

    /**
     * Reconciles Android's local active timer with the user's live studying state in
     * `/publicProfiles/{uid}` so Start/Stop pressed on Web or Windows immediately
     * reflects on Android (including dark mode, notification, and 2x1 widget).
     */
    fun reconcileRemoteTimerState(
        remoteStudying: Boolean,
        remoteStartMillis: Long?,
        remoteUpdatedMillis: Long?
    ) {
        viewModelScope.launch {
            val local = activeTimerRepository.getCurrentState()
            val localRunning = local.isRunning && local.userId == currentUserId && local.startTimeMillis != null
            val localStart = if (localRunning) local.startTimeMillis else null

            if (remoteStudying && remoteStartMillis != null && remoteStartMillis > 0L) {
                if (remoteStartMillis == lastLocallyStoppedStartMs) {
                    // Stale echo of the session we just stopped locally; wait for server to settle.
                    return@launch
                }
                confirmedRemoteStartMs = remoteStartMillis
                if (!localRunning || localStart != remoteStartMillis) {
                    activeTimerRepository.setRunning(currentUserId, remoteStartMillis)
                    FocusTimerService.start(appContext, remoteStartMillis)
                    FocusTimerWidgetProvider.refreshAll(appContext)
                }
            } else {
                // Server reports not studying.
                lastLocallyStoppedStartMs = null
                if (localRunning && localStart != null) {
                    val wasConfirmedOnServer = confirmedRemoteStartMs == localStart
                    val updatedAfterLocalStart = remoteUpdatedMillis != null && remoteUpdatedMillis > localStart + 2_500L
                    val pastGraceWindow = (System.currentTimeMillis() - lastLocalStartWallMs) > 4_000L
                    if (wasConfirmedOnServer || (updatedAfterLocalStart && pastGraceWindow)) {
                        confirmedRemoteStartMs = null
                        activeTimerRepository.clear()
                        FocusTimerService.stopSilent(appContext)
                        FocusTimerWidgetProvider.refreshAll(appContext)
                    }
                } else {
                    confirmedRemoteStartMs = null
                }
            }
        }
    }

    suspend fun stopTimerBeforeSignOut() {
        val active = activeTimerRepository.getCurrentState()
        val startMs = active.startTimeMillis
        activeTimerRepository.clearAllForSignOut()
        FocusTimerService.stopSilent(appContext)
        if (startMs != null && active.userId == currentUserId) {
            val endMs = System.currentTimeMillis()
            if (endMs - startMs >= 1000L) {
                cloudRepository.logFocusSession(
                    userId = currentUserId,
                    startTimeMillis = startMs,
                    endTimeMillis = endMs,
                    label = "Focus session",
                    note = "",
                    manual = false
                )
            }
        }
        cloudRepository.clearLocalWidgetCache()
        DaymarkWidgetProvider.refreshAll(appContext)
        FocusTimerWidgetProvider.refreshAll(appContext)
    }

    // --- Exam D-Day Actions ---

    fun addExam(title: String, examDate: String) {
        if (title.isBlank()) return
        viewModelScope.launch {
            cloudRepository.createExam(currentUserId, title, examDate).onFailure { err ->
                _errorMessage.value = err.localizedMessage ?: "Failed to save exam date"
            }
        }
    }

    fun updateExam(exam: CloudExam, newTitle: String, newDate: String) {
        if (newTitle.isBlank()) return
        viewModelScope.launch {
            cloudRepository.updateExam(currentUserId, exam.id, newTitle, newDate).onFailure { err ->
                _errorMessage.value = err.localizedMessage ?: "Failed to update exam date"
            }
        }
    }

    fun deleteExam(exam: CloudExam) {
        viewModelScope.launch {
            cloudRepository.deleteExam(currentUserId, exam.id).onFailure { err ->
                _errorMessage.value = err.localizedMessage ?: "Failed to delete exam date"
            }
        }
    }

    // --- Timeline & Stats Actions ---

    fun selectDate(isoDate: String) {
        _selectedDateIso.value = isoDate
        val (y, m, _) = LocalDay.parseYmd(isoDate)
        _selectedMonthYear.value = y to m
        _selectedWeekStartIso.value = LocalDay.weekStartIso(isoDate)
    }

    fun setStatsPeriod(period: StatsPeriod) {
        _statsPeriod.value = period
        if (period == StatsPeriod.WEEKLY) {
            _selectedWeekStartIso.value = LocalDay.weekStartIso(_selectedDateIso.value)
        }
    }

    fun stepWeek(deltaWeeks: Int) {
        val nextMonday = LocalDay.plusDays(_selectedWeekStartIso.value, deltaWeeks * 7)
        _selectedWeekStartIso.value = nextMonday
        val currentSelected = _selectedDateIso.value
        val nextWeekDays = LocalDay.weekDaysIso(nextMonday)
        if (currentSelected !in nextWeekDays) {
            val todayIso = LocalDay.today()
            val targetDate = if (todayIso in nextWeekDays) todayIso else nextMonday
            _selectedDateIso.value = targetDate
            val (y, m, _) = LocalDay.parseYmd(targetDate)
            _selectedMonthYear.value = y to m
        }
    }

    fun stepSelectedDate(deltaDays: Int) {
        selectDate(LocalDay.plusDays(_selectedDateIso.value, deltaDays))
    }

    fun stepMonth(deltaMonths: Int) {
        val (y, m) = _selectedMonthYear.value
        val cal = java.util.Calendar.getInstance().apply {
            set(java.util.Calendar.YEAR, y)
            set(java.util.Calendar.MONTH, m - 1)
            set(java.util.Calendar.DAY_OF_MONTH, 1)
            add(java.util.Calendar.MONTH, deltaMonths)
        }
        _selectedMonthYear.value = cal.get(java.util.Calendar.YEAR) to (cal.get(java.util.Calendar.MONTH) + 1)
    }

    fun logManualSession(
        startTimeMillis: Long,
        endTimeMillis: Long,
        label: String,
        note: String
    ) {
        viewModelScope.launch {
            val result = cloudRepository.logFocusSession(
                userId = currentUserId,
                startTimeMillis = startTimeMillis,
                endTimeMillis = endTimeMillis,
                label = label,
                note = note,
                manual = true
            )
            result.onFailure { err ->
                _errorMessage.value = err.localizedMessage ?: "Failed to log session"
            }
        }
    }

    fun updateFocusSession(
        session: FocusSession,
        newStartMillis: Long,
        newEndMillis: Long,
        newLabel: String,
        newNote: String
    ) {
        viewModelScope.launch {
            val studyDate = LocalDay.studyDateForMillis(newStartMillis)
            val result = cloudRepository.updateFocusSession(
                userId = currentUserId,
                sessionId = session.id,
                studyDate = studyDate,
                startTimeMillis = newStartMillis,
                endTimeMillis = newEndMillis,
                label = newLabel,
                note = newNote
            )
            result.onFailure { err ->
                _errorMessage.value = err.localizedMessage ?: "Failed to update session"
            }
        }
    }

    fun deleteFocusSession(session: FocusSession) {
        viewModelScope.launch {
            recentlyDeletedSession = session
            val result = cloudRepository.deleteFocusSession(currentUserId, session.id)
            result.onFailure { err ->
                _errorMessage.value = err.localizedMessage ?: "Failed to delete session"
            }
        }
    }

    fun undoDeleteSession() {
        val snap = recentlyDeletedSession ?: return
        recentlyDeletedSession = null
        viewModelScope.launch {
            cloudRepository.logFocusSession(
                userId = currentUserId,
                startTimeMillis = snap.startTimeMillis,
                endTimeMillis = snap.endTimeMillis,
                label = snap.label,
                note = snap.note,
                manual = snap.manual
            )
        }
    }

    // --- Task Actions ---

    fun requestQuickAdd() {
        _openQuickAddRequest.value = true
    }

    fun consumeQuickAddRequest() {
        _openQuickAddRequest.value = false
    }

    fun addTask(title: String, note: String, dueDate: String, reminderTimeMillis: Long?) {
        if (title.isBlank()) return
        viewModelScope.launch {
            val result = cloudRepository.createTask(
                userId = currentUserId,
                title = title,
                note = note,
                dueDate = dueDate,
                reminderTimeMillis = reminderTimeMillis
            )
            result.onSuccess { created ->
                if (created.reminderTimeMillis != null) {
                    scheduleLocalReminderForCloudTask(created)
                }
            }.onFailure { err ->
                _errorMessage.value = err.localizedMessage ?: "Failed to add task"
            }
        }
    }

    fun updateTask(
        task: CloudTask,
        newTitle: String,
        newNote: String,
        newDueDate: String,
        newReminderTimeMillis: Long?
    ) {
        if (newTitle.isBlank()) return
        viewModelScope.launch {
            val result = cloudRepository.updateTask(
                userId = currentUserId,
                taskId = task.id,
                title = newTitle,
                note = newNote,
                dueDate = newDueDate,
                reminderTimeMillis = newReminderTimeMillis
            )
            result.onSuccess {
                val updated = task.copy(
                    title = newTitle.trim(),
                    note = newNote.trim(),
                    dueDate = newDueDate,
                    reminderTimeMillis = newReminderTimeMillis
                )
                scheduleLocalReminderForCloudTask(updated)
            }.onFailure { err ->
                _errorMessage.value = err.localizedMessage ?: "Failed to update task"
            }
        }
    }

    fun toggleTaskCompletion(task: CloudTask) {
        viewModelScope.launch {
            val result = cloudRepository.toggleTaskCompletion(currentUserId, task)
            result.onSuccess { updated ->
                val localId = TickCloudRepository.stableLocalId(updated.id)
                if (updated.completed) {
                    ReminderScheduler.cancelTaskReminder(appContext, localId)
                } else {
                    scheduleLocalReminderForCloudTask(updated)
                }
            }.onFailure { err ->
                _errorMessage.value = err.localizedMessage ?: "Failed to update task"
            }
        }
    }

    fun moveTaskToToday(task: CloudTask) {
        viewModelScope.launch {
            val today = LocalDay.today()
            cloudRepository.moveTaskToDate(currentUserId, task.id, today).onFailure { err ->
                _errorMessage.value = err.localizedMessage ?: "Failed to reschedule task"
            }
        }
    }

    fun moveAllOverdueToToday() {
        viewModelScope.launch {
            val today = LocalDay.today()
            val overdue = uiState.value.overdueTasks
            for (item in overdue) {
                cloudRepository.moveTaskToDate(currentUserId, item.task.id, today)
            }
        }
    }

    fun deleteTask(task: CloudTask) {
        viewModelScope.launch {
            recentlyDeletedTask = task
            ReminderScheduler.cancelTaskReminder(appContext, TickCloudRepository.stableLocalId(task.id))
            cloudRepository.deleteTask(currentUserId, task.id).onFailure { err ->
                _errorMessage.value = err.localizedMessage ?: "Failed to delete task"
            }
        }
    }

    fun undoDeleteTask() {
        val snap = recentlyDeletedTask ?: return
        recentlyDeletedTask = null
        viewModelScope.launch {
            cloudRepository.restoreTask(currentUserId, snap).onSuccess {
                if (!snap.completed) {
                    scheduleLocalReminderForCloudTask(snap)
                }
            }
        }
    }

    fun clearPastHistory() {
        viewModelScope.launch {
            val pastTasks = uiState.value.historyGroups.flatMap { it.tasks }
            for (task in pastTasks) {
                cloudRepository.deleteTask(currentUserId, task.id)
            }
        }
    }

    // --- Reminder Preferences ---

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

    fun dismissError() {
        _errorMessage.value = null
    }

    private fun scheduleLocalReminderForCloudTask(task: CloudTask) {
        val entity = TaskEntity(
            id = TickCloudRepository.stableLocalId(task.id),
            cloudId = task.id,
            title = task.title,
            note = task.note,
            dueDate = task.dueDate,
            isCompleted = task.completed,
            completedAtMillis = task.completedAtMillis,
            completedDate = task.completedDate,
            reminderTimeMillis = task.reminderTimeMillis,
            createdAtMillis = task.createdAtMillis
        )
        ReminderScheduler.scheduleTaskReminder(appContext, entity)
    }
}
