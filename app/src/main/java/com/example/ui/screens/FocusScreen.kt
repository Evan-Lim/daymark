package com.example.ui.screens

import android.Manifest
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FloatingActionButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.example.R
import com.example.data.CloudTask
import com.example.data.LocalDay
import com.example.reminder.NotificationHelper
import com.example.ui.TickUiState
import com.example.ui.components.AllDoneTodayBanner
import com.example.ui.components.EmptyTodayView
import com.example.ui.components.OverdueSectionContainer
import com.example.ui.components.TaskRowCard
import com.example.ui.theme.JetBrainsMonoFamily
import kotlinx.coroutines.launch
import java.util.Locale

@Composable
fun FocusScreen(
    uiState: TickUiState,
    userPhotoUrl: String?,
    userInitial: String,
    onToggleTimer: () -> Unit,
    onOpenNewTask: () -> Unit,
    onEditTask: (CloudTask) -> Unit,
    onToggleTask: (CloudTask) -> Unit,
    onDeleteTask: (CloudTask) -> Unit,
    onUndoDeleteTask: () -> Unit,
    onMoveToToday: (CloudTask) -> Unit,
    onMoveAllOverdueToToday: () -> Unit,
    onOpenHistory: () -> Unit,
    onOpenReminders: () -> Unit,
    onOpenAccount: () -> Unit,
    onDismissError: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    var completedExpanded by rememberSaveable { mutableStateOf(false) }

    val notifPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { }

    val handleTimerToggle = {
        if (!uiState.isStudying &&
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            !NotificationHelper.hasNotificationPermission(context)
        ) {
            notifPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
        onToggleTimer()
    }

    val deletedMsg = stringResource(R.string.snackbar_task_deleted)
    val undoLabel = stringResource(R.string.action_undo)
    val movedMsg = stringResource(R.string.snackbar_moved_to_today)

    Scaffold(
        modifier = modifier.fillMaxSize(),
        containerColor = MaterialTheme.colorScheme.background,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
        floatingActionButton = {
            if (!uiState.hasNoTasks) {
                ExtendedFloatingActionButton(
                    onClick = onOpenNewTask,
                    icon = {
                        Icon(
                            imageVector = Icons.Rounded.Add,
                            contentDescription = null
                        )
                    },
                    text = {
                        Text(
                            text = stringResource(R.string.action_new_task),
                            style = MaterialTheme.typography.labelLarge
                        )
                    },
                    shape = RoundedCornerShape(100.dp),
                    containerColor = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary,
                    elevation = FloatingActionButtonDefaults.elevation(
                        defaultElevation = 2.dp,
                        pressedElevation = 4.dp
                    ),
                    modifier = Modifier.testTag("add_task_fab")
                )
            }
        }
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .windowInsetsPadding(WindowInsets.statusBars),
            contentAlignment = Alignment.TopCenter
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .widthIn(max = 640.dp)
            ) {
                // Top Header: Date + Hero 00:00:00 Total Time + Utility Cluster & Corner Focus Toggle
                FocusHeader(
                    dateLabel = uiState.headerDateLabel,
                    totalStudiedTodaySeconds = uiState.totalStudiedTodaySeconds,
                    isStudying = uiState.isStudying,
                    userPhotoUrl = userPhotoUrl,
                    userInitial = userInitial,
                    onToggleTimer = handleTimerToggle,
                    onOpenHistory = onOpenHistory,
                    onOpenReminders = onOpenReminders,
                    onOpenAccount = onOpenAccount
                )

                // Hairline Strip: Current Clock (left) + % of Study Day Left (right)
                DayClockStrip(
                    currentClockText = uiState.currentClockText,
                    percentLeft = uiState.percentOfDayLeft
                )

                // Unified Focus Timer Control Bar
                FocusTimerPanel(
                    isStudying = uiState.isStudying,
                    totalStudiedTodaySeconds = uiState.totalStudiedTodaySeconds,
                    currentSessionSeconds = uiState.currentSessionSeconds,
                    onToggleTimer = handleTimerToggle
                )

                HorizontalDivider(
                    thickness = 0.75.dp,
                    color = MaterialTheme.colorScheme.outlineVariant
                )

                // Error Banner (if any sync issue)
                AnimatedVisibility(visible = uiState.errorMessage != null) {
                    uiState.errorMessage?.let { msg ->
                        Surface(
                            color = MaterialTheme.colorScheme.errorContainer,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 20.dp, vertical = 8.dp),
                            shape = MaterialTheme.shapes.small,
                            border = BorderStroke(
                                0.75.dp,
                                MaterialTheme.colorScheme.error.copy(alpha = 0.25f)
                            )
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(start = 12.dp, top = 4.dp, end = 4.dp, bottom = 4.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = msg,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.error,
                                    modifier = Modifier.weight(1f)
                                )
                                IconButton(onClick = onDismissError) {
                                    Icon(
                                        imageVector = Icons.Rounded.Close,
                                        contentDescription = stringResource(R.string.action_cancel),
                                        tint = MaterialTheme.colorScheme.error,
                                        modifier = Modifier.size(16.dp)
                                    )
                                }
                            }
                        }
                    }
                }

                // Scrollable Tasks Area
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                        .testTag("focus_task_list"),
                    contentPadding = PaddingValues(
                        start = 20.dp,
                        end = 20.dp,
                        top = 14.dp,
                        bottom = 96.dp
                    ),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    if (uiState.hasNoTasks) {
                        item(key = "empty_state") {
                            EmptyTodayView(onAddClick = onOpenNewTask)
                        }
                    } else {
                        // 1. Overdue Section
                        if (uiState.overdueTasks.isNotEmpty()) {
                            item(key = "overdue_container") {
                                OverdueSectionContainer(
                                    overdueItems = uiState.overdueTasks,
                                    todayIso = uiState.todayIso,
                                    onToggleTask = onToggleTask,
                                    onEditTask = onEditTask,
                                    onDeleteTask = { task ->
                                        onDeleteTask(task)
                                        scope.launch {
                                            val res = snackbarHostState.showSnackbar(
                                                message = deletedMsg,
                                                actionLabel = undoLabel,
                                                duration = SnackbarDuration.Short
                                            )
                                            if (res == SnackbarResult.ActionPerformed) {
                                                onUndoDeleteTask()
                                            }
                                        }
                                    },
                                    onMoveToToday = { task ->
                                        onMoveToToday(task)
                                        scope.launch {
                                            snackbarHostState.showSnackbar(
                                                message = movedMsg,
                                                duration = SnackbarDuration.Short
                                            )
                                        }
                                    },
                                    onMoveAllToToday = {
                                        onMoveAllOverdueToToday()
                                        scope.launch {
                                            snackbarHostState.showSnackbar(
                                                message = movedMsg,
                                                duration = SnackbarDuration.Short
                                            )
                                        }
                                    }
                                )
                            }
                        }

                        // 2. Active Tasks Header (clean "Tasks", no "for today")
                        item(key = "tasks_header") {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(top = if (uiState.overdueTasks.isNotEmpty()) 4.dp else 0.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = stringResource(R.string.tasks_section_title).uppercase(),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                if (uiState.totalTodayTaskCount > 0) {
                                    Text(
                                        text = "${uiState.completedTodayCount} / ${uiState.totalTodayTaskCount}",
                                        fontFamily = JetBrainsMonoFamily,
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Medium,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                }
                            }
                        }

                        if (uiState.todayTasks.isEmpty() && uiState.completedTodayTasks.isNotEmpty()) {
                            item(key = "all_done_banner") {
                                AllDoneTodayBanner()
                            }
                        } else {
                            items(
                                items = uiState.todayTasks,
                                key = { "today_${it.id}" }
                            ) { task ->
                                TaskRowCard(
                                    task = task,
                                    todayIso = uiState.todayIso,
                                    onToggle = { onToggleTask(task) },
                                    onEdit = { onEditTask(task) },
                                    onDelete = {
                                        onDeleteTask(task)
                                        scope.launch {
                                            val res = snackbarHostState.showSnackbar(
                                                message = deletedMsg,
                                                actionLabel = undoLabel,
                                                duration = SnackbarDuration.Short
                                            )
                                            if (res == SnackbarResult.ActionPerformed) {
                                                onUndoDeleteTask()
                                            }
                                        }
                                    }
                                )
                            }
                        }

                        // 3. Upcoming Tasks (future due dates)
                        if (uiState.upcomingTasks.isNotEmpty()) {
                            item(key = "upcoming_header") {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(top = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text(
                                        text = stringResource(R.string.upcoming_section_title).uppercase(),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    Text(
                                        text = uiState.upcomingTasks.size.toString(),
                                        fontFamily = JetBrainsMonoFamily,
                                        fontSize = 11.sp,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                            items(
                                items = uiState.upcomingTasks,
                                key = { "upcoming_${it.id}" }
                            ) { task ->
                                TaskRowCard(
                                    task = task,
                                    todayIso = uiState.todayIso,
                                    showDueChip = true,
                                    onToggle = { onToggleTask(task) },
                                    onEdit = { onEditTask(task) },
                                    onDelete = {
                                        onDeleteTask(task)
                                        scope.launch {
                                            val res = snackbarHostState.showSnackbar(
                                                message = deletedMsg,
                                                actionLabel = undoLabel,
                                                duration = SnackbarDuration.Short
                                            )
                                            if (res == SnackbarResult.ActionPerformed) {
                                                onUndoDeleteTask()
                                            }
                                        }
                                    }
                                )
                            }
                        }

                        // 4. Collapsible Completed Section
                        if (uiState.completedTodayTasks.isNotEmpty()) {
                            item(key = "completed_header") {
                                Surface(
                                    onClick = { completedExpanded = !completedExpanded },
                                    shape = MaterialTheme.shapes.small,
                                    color = MaterialTheme.colorScheme.background,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(top = 4.dp)
                                        .testTag("completed_section_toggle")
                                ) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(vertical = 8.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                                        ) {
                                            Text(
                                                text = stringResource(R.string.completed_section_title).uppercase(),
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                            Text(
                                                text = uiState.completedTodayTasks.size.toString(),
                                                fontFamily = JetBrainsMonoFamily,
                                                fontSize = 11.sp,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                        Icon(
                                            imageVector = if (completedExpanded) {
                                                Icons.Rounded.ExpandLess
                                            } else {
                                                Icons.Rounded.ExpandMore
                                            },
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                }
                            }

                            item(key = "completed_items_group") {
                                AnimatedVisibility(
                                    visible = completedExpanded,
                                    enter = expandVertically() + fadeIn(),
                                    exit = shrinkVertically() + fadeOut()
                                ) {
                                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                        uiState.completedTodayTasks.forEach { task ->
                                            TaskRowCard(
                                                task = task,
                                                todayIso = uiState.todayIso,
                                                onToggle = { onToggleTask(task) },
                                                onEdit = { onEditTask(task) },
                                                onDelete = {
                                                    onDeleteTask(task)
                                                    scope.launch {
                                                        val res = snackbarHostState.showSnackbar(
                                                            message = deletedMsg,
                                                            actionLabel = undoLabel,
                                                            duration = SnackbarDuration.Short
                                                        )
                                                        if (res == SnackbarResult.ActionPerformed) {
                                                            onUndoDeleteTask()
                                                        }
                                                    }
                                                }
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun FocusHeader(
    dateLabel: String,
    totalStudiedTodaySeconds: Long,
    isStudying: Boolean,
    userPhotoUrl: String?,
    userInitial: String,
    onToggleTimer: () -> Unit,
    onOpenHistory: () -> Unit,
    onOpenReminders: () -> Unit,
    onOpenAccount: () -> Unit
) {
    val heroColor by animateColorAsState(
        targetValue = if (isStudying) {
            MaterialTheme.colorScheme.primary
        } else {
            MaterialTheme.colorScheme.onBackground
        },
        label = "hero_timer_color"
    )

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 20.dp, end = 12.dp, top = 12.dp, bottom = 10.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = dateLabel.uppercase(),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.primary,
                letterSpacing = 0.8.sp
            )

            // Pushed-aside utility icons + corner Focus Start/Stop toggle
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(0.dp)
            ) {
                IconButton(
                    onClick = onOpenHistory,
                    modifier = Modifier.testTag("history_nav_button")
                ) {
                    Icon(
                        imageVector = Icons.Outlined.History,
                        contentDescription = stringResource(R.string.action_open_history),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(20.dp)
                    )
                }

                IconButton(
                    onClick = onOpenReminders,
                    modifier = Modifier.testTag("reminders_nav_button")
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Notifications,
                        contentDescription = stringResource(R.string.action_open_reminders),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(20.dp)
                    )
                }

                Box(
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .clip(CircleShape)
                        .clickable(onClick = onOpenAccount)
                        .testTag("account_nav_button"),
                    contentAlignment = Alignment.Center
                ) {
                    if (!userPhotoUrl.isNullOrBlank()) {
                        AsyncImage(
                            model = userPhotoUrl,
                            contentDescription = stringResource(R.string.action_open_account),
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .size(26.dp)
                                .clip(CircleShape)
                        )
                    } else {
                        Box(
                            modifier = Modifier
                                .size(26.dp)
                                .clip(CircleShape)
                                .background(MaterialTheme.colorScheme.primaryContainer),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = userInitial,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onPrimaryContainer
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.width(2.dp))

                // Corner Start/Stop focus toggle (no subject splitting)
                Box(
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .clip(CircleShape)
                        .clickable(onClick = onToggleTimer)
                        .testTag("corner_timer_toggle_button"),
                    contentAlignment = Alignment.Center
                ) {
                    Surface(
                        shape = CircleShape,
                        color = if (isStudying) {
                            MaterialTheme.colorScheme.primaryContainer
                        } else {
                            MaterialTheme.colorScheme.primary
                        },
                        border = if (isStudying) {
                            BorderStroke(0.75.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.4f))
                        } else {
                            null
                        },
                        modifier = Modifier.size(34.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = if (isStudying) Icons.Rounded.Stop else Icons.Rounded.PlayArrow,
                                contentDescription = stringResource(R.string.timer_quick_toggle_desc),
                                tint = if (isStudying) {
                                    MaterialTheme.colorScheme.primary
                                } else {
                                    MaterialTheme.colorScheme.onPrimary
                                },
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }
            }
        }

        // Hero total time studied today in 00:00:00 (replaces "Today", larger tabular readout)
        Text(
            text = LocalDay.formatDurationHms(totalStudiedTodaySeconds),
            style = MaterialTheme.typography.displayLarge.copy(
                fontSize = 42.sp,
                lineHeight = 48.sp
            ),
            color = heroColor,
            modifier = Modifier.testTag("hero_total_study_time")
        )
    }
}

@Composable
private fun DayClockStrip(
    currentClockText: String,
    percentLeft: Double
) {
    HorizontalDivider(
        thickness = 0.75.dp,
        color = MaterialTheme.colorScheme.outlineVariant
    )
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp, vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(
            text = currentClockText,
            fontFamily = JetBrainsMonoFamily,
            fontSize = 13.sp,
            fontWeight = FontWeight.Medium,
            letterSpacing = 0.3.sp,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.testTag("live_clock_text")
        )

        val percentStr = String.format(Locale.US, "%.1f%%", percentLeft)
        Text(
            text = "$percentStr ${stringResource(R.string.timer_day_left_suffix).uppercase()}",
            fontFamily = JetBrainsMonoFamily,
            fontSize = 11.sp,
            fontWeight = FontWeight.Medium,
            letterSpacing = 0.5.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.testTag("percent_day_left_text")
        )
    }
    HorizontalDivider(
        thickness = 0.75.dp,
        color = MaterialTheme.colorScheme.outlineVariant
    )
}

@Composable
private fun FocusTimerPanel(
    isStudying: Boolean,
    totalStudiedTodaySeconds: Long,
    currentSessionSeconds: Long,
    onToggleTimer: () -> Unit
) {
    val pulseAlpha = if (isStudying) {
        val transition = rememberInfiniteTransition(label = "live_pulse")
        transition.animateFloat(
            initialValue = 1f,
            targetValue = 0.3f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 900),
                repeatMode = RepeatMode.Reverse
            ),
            label = "live_pulse_alpha"
        ).value
    } else {
        1f
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column {
                Text(
                    text = stringResource(R.string.timer_total_today).uppercase(),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(modifier = Modifier.height(1.dp))
                Text(
                    text = LocalDay.formatDurationHms(totalStudiedTodaySeconds),
                    fontFamily = JetBrainsMonoFamily,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Medium,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }

            if (isStudying) {
                Column(horizontalAlignment = Alignment.End) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(6.dp)
                                .alpha(pulseAlpha)
                                .clip(CircleShape)
                                .background(MaterialTheme.colorScheme.primary)
                        )
                        Text(
                            text = stringResource(R.string.timer_current_session).uppercase(),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                    Spacer(modifier = Modifier.height(1.dp))
                    Text(
                        text = LocalDay.formatDurationHms(currentSessionSeconds),
                        fontFamily = JetBrainsMonoFamily,
                        fontSize = 16.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.testTag("current_session_timer_text")
                    )
                }
            }
        }

        // Sleek full-width Start / Stop hairline bar (0.75dp delicate warm stone border)
        val buttonBg by animateColorAsState(
            targetValue = if (isStudying) {
                MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.72f)
            } else {
                MaterialTheme.colorScheme.surface
            },
            label = "timer_btn_bg"
        )
        val buttonBorderColor by animateColorAsState(
            targetValue = if (isStudying) {
                MaterialTheme.colorScheme.primary.copy(alpha = 0.35f)
            } else {
                MaterialTheme.colorScheme.outlineVariant
            },
            label = "timer_btn_border"
        )

        Surface(
            onClick = onToggleTimer,
            shape = MaterialTheme.shapes.medium,
            color = buttonBg,
            border = BorderStroke(0.75.dp, buttonBorderColor),
            modifier = Modifier
                .fillMaxWidth()
                .height(48.dp)
                .testTag("main_timer_toggle_button")
        ) {
            Row(
                modifier = Modifier.fillMaxSize(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Center
            ) {
                Icon(
                    imageVector = if (isStudying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                    contentDescription = null,
                    tint = if (isStudying) {
                        MaterialTheme.colorScheme.primary
                    } else {
                        MaterialTheme.colorScheme.onSurface
                    },
                    modifier = Modifier.size(19.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = stringResource(
                        if (isStudying) R.string.timer_stop else R.string.timer_start
                    ).uppercase(),
                    fontFamily = JetBrainsMonoFamily,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold,
                    letterSpacing = 1.1.sp,
                    color = if (isStudying) {
                        MaterialTheme.colorScheme.onPrimaryContainer
                    } else {
                        MaterialTheme.colorScheme.onSurface
                    }
                )
            }
        }
    }
}
