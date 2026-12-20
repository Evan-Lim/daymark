package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.ChevronLeft
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.data.FocusSession
import com.example.data.LocalDay
import com.example.ui.TickUiState
import com.example.ui.TimelineEntry
import com.example.ui.components.DaymarkTimePickerDialog
import com.example.ui.theme.JetBrainsMonoFamily
import kotlinx.coroutines.launch
import java.util.Calendar
import kotlin.math.max
import kotlin.math.min

private data class SessionEditorDraft(
    val existingSession: FocusSession? = null,
    val startMillis: Long,
    val endMillis: Long,
    val label: String,
    val note: String
)

@Composable
fun TimelineScreen(
    uiState: TickUiState,
    onStepDate: (Int) -> Unit,
    onJumpToToday: () -> Unit,
    onStopLiveTimer: () -> Unit,
    onLogManualSession: (startMillis: Long, endMillis: Long, label: String, note: String) -> Unit,
    onUpdateSession: (FocusSession, Long, Long, String, String) -> Unit,
    onDeleteSession: (FocusSession) -> Unit,
    onUndoDeleteSession: () -> Unit,
    modifier: Modifier = Modifier
) {
    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    var editorDraft by remember { mutableStateOf<SessionEditorDraft?>(null) }

    val deletedMsg = stringResource(R.string.timeline_session_deleted)
    val undoLabel = stringResource(R.string.action_undo)

    Scaffold(
        modifier = modifier.fillMaxSize(),
        containerColor = MaterialTheme.colorScheme.background,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        snackbarHost = { SnackbarHost(hostState = snackbarHostState) }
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
                // Header & Date Switcher
                TimelineTopBar(
                    selectedDateIso = uiState.selectedDateIso,
                    todayIso = uiState.todayIso,
                    totalDaySeconds = uiState.selectedDayStats.totalFocusSeconds,
                    onStepDate = onStepDate,
                    onJumpToToday = onJumpToToday,
                    onAddManualSession = {
                        val dayStart = LocalDay.studyDayStartMillis(uiState.selectedDateIso)
                        val defaultEnd = min(
                            System.currentTimeMillis(),
                            LocalDay.studyDayEndMillis(uiState.selectedDateIso)
                        ).coerceAtLeast(dayStart + 3_600_000L)
                        val defaultStart = max(dayStart, defaultEnd - 1_800_000L)
                        editorDraft = SessionEditorDraft(
                            existingSession = null,
                            startMillis = defaultStart,
                            endMillis = defaultEnd,
                            label = "Focus session",
                            note = ""
                        )
                    }
                )

                val entries = uiState.timelineEntries
                if (entries.isEmpty()) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f)
                            .padding(32.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = stringResource(R.string.timeline_empty_day),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center
                        )
                    }
                } else {
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f)
                            .testTag("timeline_list"),
                        contentPadding = PaddingValues(
                            start = 12.dp,
                            end = 12.dp,
                            top = 8.dp,
                            bottom = 20.dp
                        ),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        itemsIndexed(
                            items = entries,
                            key = { idx, item ->
                                when (item) {
                                    is TimelineEntry.Gap -> "gap_${item.startMillis}_${item.endMillis}_$idx"
                                    is TimelineEntry.Session -> "session_${item.session.id}"
                                    is TimelineEntry.LiveRunning -> "live_${item.startMillis}"
                                }
                            }
                        ) { _, entry ->
                            when (entry) {
                                is TimelineEntry.Gap -> {
                                    if (entry.isShortBreak) {
                                        ShortBreakRow(
                                            gap = entry,
                                            onAddInGap = {
                                                editorDraft = SessionEditorDraft(
                                                    existingSession = null,
                                                    startMillis = entry.startMillis,
                                                    endMillis = entry.endMillis,
                                                    label = "Focus session",
                                                    note = ""
                                                )
                                            }
                                        )
                                    } else {
                                        IdleGapBannerRow(
                                            gap = entry,
                                            onAddInGap = {
                                                editorDraft = SessionEditorDraft(
                                                    existingSession = null,
                                                    startMillis = entry.startMillis,
                                                    endMillis = entry.endMillis,
                                                    label = "Focus session",
                                                    note = ""
                                                )
                                            }
                                        )
                                    }
                                }

                                is TimelineEntry.Session -> {
                                    TimelineSessionRow(
                                        session = entry.session,
                                        onEdit = {
                                            editorDraft = SessionEditorDraft(
                                                existingSession = entry.session,
                                                startMillis = entry.session.startTimeMillis,
                                                endMillis = entry.session.endTimeMillis,
                                                label = entry.session.label,
                                                note = entry.session.note
                                            )
                                        },
                                        onDelete = {
                                            onDeleteSession(entry.session)
                                            scope.launch {
                                                val res = snackbarHostState.showSnackbar(
                                                    message = deletedMsg,
                                                    actionLabel = undoLabel,
                                                    duration = SnackbarDuration.Short
                                                )
                                                if (res == SnackbarResult.ActionPerformed) {
                                                    onUndoDeleteSession()
                                                }
                                            }
                                        }
                                    )
                                }

                                is TimelineEntry.LiveRunning -> {
                                    TimelineLiveSessionRow(
                                        live = entry,
                                        onStop = onStopLiveTimer
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    editorDraft?.let { draft ->
        SessionEditorSheet(
            studyDateIso = uiState.selectedDateIso,
            draft = draft,
            onDismiss = { editorDraft = null },
            onSave = { startMs, endMs, label, note ->
                if (draft.existingSession == null) {
                    onLogManualSession(startMs, endMs, label, note)
                } else {
                    onUpdateSession(draft.existingSession, startMs, endMs, label, note)
                }
                editorDraft = null
            }
        )
    }
}

@Composable
private fun TimelineTopBar(
    selectedDateIso: String,
    todayIso: String,
    totalDaySeconds: Long,
    onStepDate: (Int) -> Unit,
    onJumpToToday: () -> Unit,
    onAddManualSession: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 14.dp, end = 6.dp, top = 4.dp, bottom = 4.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(48.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column {
                Text(
                    text = stringResource(R.string.timeline_title),
                    style = MaterialTheme.typography.headlineSmall,
                    color = MaterialTheme.colorScheme.onBackground
                )
                Text(
                    text = "5:00 AM – 5:00 AM · ${LocalDay.formatStatHms(totalDaySeconds)}",
                    fontFamily = JetBrainsMonoFamily,
                    fontSize = 10.5.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            Row(verticalAlignment = Alignment.CenterVertically) {
                if (selectedDateIso != todayIso) {
                    TextButton(
                        onClick = onJumpToToday,
                        modifier = Modifier.testTag("timeline_today_button")
                    ) {
                        Text(
                            text = stringResource(R.string.today_title),
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                }
                IconButton(
                    onClick = onAddManualSession,
                    modifier = Modifier.testTag("timeline_add_session_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Add,
                        contentDescription = stringResource(R.string.timeline_add_session),
                        tint = MaterialTheme.colorScheme.primary
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(6.dp))

        // Compact Date Switcher Pill
        Surface(
            shape = MaterialTheme.shapes.medium,
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(0.75.dp, MaterialTheme.colorScheme.outlineVariant),
            modifier = Modifier
                .fillMaxWidth()
                .padding(end = 8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                IconButton(
                    onClick = { onStepDate(-1) },
                    modifier = Modifier.testTag("timeline_prev_day_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.ChevronLeft,
                        contentDescription = stringResource(R.string.action_prev_period),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                Text(
                    text = LocalDay.formatShortDayHeader(selectedDateIso),
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.testTag("timeline_date_label")
                )

                IconButton(
                    onClick = { onStepDate(1) },
                    modifier = Modifier.testTag("timeline_next_day_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.ChevronRight,
                        contentDescription = stringResource(R.string.action_next_period),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}

@Composable
private fun IdleGapBannerRow(
    gap: TimelineEntry.Gap,
    onAddInGap: () -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Spacer(modifier = Modifier.width(66.dp))
        Surface(
            shape = MaterialTheme.shapes.small,
            color = MaterialTheme.colorScheme.surfaceContainerLow,
            border = BorderStroke(0.75.dp, MaterialTheme.colorScheme.outlineVariant),
            modifier = Modifier.weight(1f)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 12.dp, end = 2.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = "${LocalDay.formatShortTime(gap.startMillis)} ~ ${LocalDay.formatShortTime(gap.endMillis)}   ${LocalDay.formatTimelineDuration(gap.durationSeconds)}",
                    fontFamily = JetBrainsMonoFamily,
                    fontSize = 11.5.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                IconButton(
                    onClick = onAddInGap,
                    modifier = Modifier.testTag("gap_add_button_${gap.startMillis}")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Add,
                        contentDescription = stringResource(R.string.timeline_add_session),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun ShortBreakRow(
    gap: TimelineEntry.Gap,
    onAddInGap: () -> Unit
) {
    val barHeight = proportionalBarHeight(gap.durationSeconds, minDp = 20.dp, maxDp = 46.dp)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(IntrinsicSize.Min),
        verticalAlignment = Alignment.Top
    ) {
        TimelineTimeAxis(timeText = LocalDay.formatShortTime(gap.startMillis))

        Surface(
            shape = MaterialTheme.shapes.medium,
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(0.75.dp, MaterialTheme.colorScheme.outlineVariant),
            modifier = Modifier.weight(1f)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 12.dp, top = 10.dp, end = 4.dp, bottom = 10.dp),
                verticalAlignment = Alignment.Top
            ) {
                // Outlined sage break capsule
                Box(
                    modifier = Modifier
                        .width(6.dp)
                        .height(barHeight)
                        .clip(RoundedCornerShape(100.dp))
                        .border(
                            width = 1.25.dp,
                            color = MaterialTheme.colorScheme.outline,
                            shape = RoundedCornerShape(100.dp)
                        )
                )
                Spacer(modifier = Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.timeline_break_label),
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = LocalDay.formatTimelineDuration(gap.durationSeconds),
                        fontFamily = JetBrainsMonoFamily,
                        fontSize = 12.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = "${LocalDay.formatShortTime(gap.startMillis)} ~ ${LocalDay.formatShortTime(gap.endMillis)}",
                        fontFamily = JetBrainsMonoFamily,
                        fontSize = 10.5.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.78f)
                    )
                }

                IconButton(
                    onClick = onAddInGap,
                    modifier = Modifier.testTag("break_add_button_${gap.startMillis}")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Add,
                        contentDescription = stringResource(R.string.timeline_add_session),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun TimelineSessionRow(
    session: FocusSession,
    onEdit: () -> Unit,
    onDelete: () -> Unit
) {
    var menuExpanded by remember { mutableStateOf(false) }
    val barHeight = proportionalBarHeight(session.durationSeconds, minDp = 24.dp, maxDp = 126.dp)

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(IntrinsicSize.Min),
        verticalAlignment = Alignment.Top
    ) {
        TimelineTimeAxis(timeText = LocalDay.formatShortTime(session.startTimeMillis))

        Surface(
            onClick = onEdit,
            shape = MaterialTheme.shapes.medium,
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(0.75.dp, MaterialTheme.colorScheme.outlineVariant),
            modifier = Modifier
                .weight(1f)
                .testTag("timeline_session_card_${session.id}")
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 12.dp, top = 12.dp, end = 4.dp, bottom = 12.dp),
                verticalAlignment = Alignment.Top
            ) {
                // Proportional solid sage duration bar
                Box(
                    modifier = Modifier
                        .width(6.dp)
                        .height(barHeight)
                        .clip(RoundedCornerShape(100.dp))
                        .background(MaterialTheme.colorScheme.primary)
                )

                Spacer(modifier = Modifier.width(12.dp))

                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = session.label.ifBlank { stringResource(R.string.timer_default_session_label) },
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                    Spacer(modifier = Modifier.height(3.dp))
                    Text(
                        text = LocalDay.formatTimelineDuration(session.durationSeconds),
                        fontFamily = JetBrainsMonoFamily,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Medium,
                        color = MaterialTheme.colorScheme.primary
                    )
                    Spacer(modifier = Modifier.height(3.dp))
                    Text(
                        text = "${LocalDay.formatShortTime(session.startTimeMillis)} ~ ${LocalDay.formatShortTime(session.endTimeMillis)}",
                        fontFamily = JetBrainsMonoFamily,
                        fontSize = 10.5.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    if (session.note.isNotBlank()) {
                        Spacer(modifier = Modifier.height(5.dp))
                        Text(
                            text = session.note,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                Box {
                    IconButton(
                        onClick = { menuExpanded = true },
                        modifier = Modifier.testTag("session_menu_button_${session.id}")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.MoreVert,
                            contentDescription = stringResource(R.string.action_more_options),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                    DropdownMenu(
                        expanded = menuExpanded,
                        onDismissRequest = { menuExpanded = false },
                        containerColor = MaterialTheme.colorScheme.surface
                    ) {
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.action_edit)) },
                            onClick = {
                                menuExpanded = false
                                onEdit()
                            }
                        )
                        DropdownMenuItem(
                            text = {
                                Text(
                                    text = stringResource(R.string.action_delete),
                                    color = MaterialTheme.colorScheme.error
                                )
                            },
                            onClick = {
                                menuExpanded = false
                                onDelete()
                            }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun TimelineLiveSessionRow(
    live: TimelineEntry.LiveRunning,
    onStop: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(IntrinsicSize.Min),
        verticalAlignment = Alignment.Top
    ) {
        TimelineTimeAxis(timeText = LocalDay.formatShortTime(live.startMillis))

        Surface(
            shape = MaterialTheme.shapes.medium,
            color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f),
            border = BorderStroke(0.75.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.35f)),
            modifier = Modifier
                .weight(1f)
                .testTag("timeline_live_session_card")
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 12.dp, top = 12.dp, end = 8.dp, bottom = 12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .width(6.dp)
                        .height(44.dp)
                        .clip(RoundedCornerShape(100.dp))
                        .background(MaterialTheme.colorScheme.primary)
                )
                Spacer(modifier = Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(6.dp)
                                .clip(CircleShape)
                                .background(MaterialTheme.colorScheme.primary)
                        )
                        Text(
                            text = stringResource(R.string.timer_running_label),
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                    }
                    Spacer(modifier = Modifier.height(3.dp))
                    Text(
                        text = LocalDay.formatDurationHms(live.durationSeconds),
                        fontFamily = JetBrainsMonoFamily,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.primary
                    )
                }

                IconButton(
                    onClick = onStop,
                    modifier = Modifier.testTag("timeline_stop_live_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Stop,
                        contentDescription = stringResource(R.string.timer_stop),
                        tint = MaterialTheme.colorScheme.primary
                    )
                }
            }
        }
    }
}

@Composable
private fun TimelineTimeAxis(timeText: String) {
    val dashColor = MaterialTheme.colorScheme.outlineVariant
    Row(
        modifier = Modifier
            .width(66.dp)
            .fillMaxHeight()
            .padding(end = 6.dp),
        verticalAlignment = Alignment.Top,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(
            text = timeText,
            fontFamily = JetBrainsMonoFamily,
            fontSize = 10.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            modifier = Modifier.padding(top = 12.dp)
        )
        Canvas(
            modifier = Modifier
                .width(6.dp)
                .fillMaxHeight()
        ) {
            val x = size.width / 2f
            drawLine(
                color = dashColor,
                start = Offset(x, 0f),
                end = Offset(x, size.height),
                strokeWidth = 1.dp.toPx(),
                pathEffect = PathEffect.dashPathEffect(floatArrayOf(6f, 6f), 0f)
            )
        }
    }
}

private fun proportionalBarHeight(durationSeconds: Long, minDp: Dp, maxDp: Dp): Dp {
    val minutes = (durationSeconds / 60f).coerceIn(0f, 180f)
    val ratio = minutes / 180f
    return minDp + (maxDp - minDp) * ratio
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SessionEditorSheet(
    studyDateIso: String,
    draft: SessionEditorDraft,
    onDismiss: () -> Unit,
    onSave: (startMillis: Long, endMillis: Long, label: String, note: String) -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var label by remember(draft) { mutableStateOf(draft.label) }
    var note by remember(draft) { mutableStateOf(draft.note) }
    var startMillis by remember(draft) { mutableStateOf(draft.startMillis) }
    var endMillis by remember(draft) { mutableStateOf(draft.endMillis) }
    var pickingStart by remember { mutableStateOf<Boolean?>(null) }

    val isRangeValid = endMillis > startMillis

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.background,
        contentColor = MaterialTheme.colorScheme.onBackground,
        shape = RoundedCornerShape(topStart = 12.dp, topEnd = 12.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .imePadding()
                .padding(horizontal = 16.dp)
                .padding(bottom = 16.dp)
        ) {
            Text(
                text = stringResource(
                    if (draft.existingSession == null) {
                        R.string.timeline_add_session
                    } else {
                        R.string.timeline_edit_session
                    }
                ),
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.onSurface
            )

            Spacer(modifier = Modifier.height(14.dp))

            OutlinedTextField(
                value = label,
                onValueChange = { label = it },
                placeholder = {
                    Text(
                        text = stringResource(R.string.timeline_session_label_hint),
                        style = MaterialTheme.typography.bodyMedium
                    )
                },
                singleLine = true,
                shape = MaterialTheme.shapes.medium,
                colors = OutlinedTextFieldDefaults.colors(
                    focusedContainerColor = MaterialTheme.colorScheme.surface,
                    unfocusedContainerColor = MaterialTheme.colorScheme.surface,
                    focusedBorderColor = MaterialTheme.colorScheme.primary,
                    unfocusedBorderColor = MaterialTheme.colorScheme.outlineVariant
                ),
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("session_label_input")
            )

            Spacer(modifier = Modifier.height(10.dp))

            OutlinedTextField(
                value = note,
                onValueChange = { note = it },
                placeholder = {
                    Text(
                        text = stringResource(R.string.timeline_session_note_hint),
                        style = MaterialTheme.typography.bodyMedium
                    )
                },
                maxLines = 2,
                shape = MaterialTheme.shapes.medium,
                colors = OutlinedTextFieldDefaults.colors(
                    focusedContainerColor = MaterialTheme.colorScheme.surface,
                    unfocusedContainerColor = MaterialTheme.colorScheme.surface,
                    focusedBorderColor = MaterialTheme.colorScheme.primary,
                    unfocusedBorderColor = MaterialTheme.colorScheme.outlineVariant
                ),
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("session_note_input")
            )

            Spacer(modifier = Modifier.height(14.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                TimeRangePill(
                    caption = stringResource(R.string.timeline_start_label),
                    timeText = LocalDay.formatShortTime(startMillis),
                    onClick = { pickingStart = true },
                    testTag = "session_start_time_button",
                    modifier = Modifier.weight(1f)
                )
                TimeRangePill(
                    caption = stringResource(R.string.timeline_end_label),
                    timeText = LocalDay.formatShortTime(endMillis),
                    onClick = { pickingStart = false },
                    testTag = "session_end_time_button",
                    modifier = Modifier.weight(1f)
                )
            }

            if (!isRangeValid) {
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = "End time must be after start time (within the 5 AM – 5 AM day).",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error
                )
            }

            Spacer(modifier = Modifier.height(20.dp))

            Button(
                onClick = {
                    if (isRangeValid) {
                        onSave(
                            startMillis,
                            endMillis,
                            label.trim().ifEmpty { "Focus session" },
                            note.trim()
                        )
                    }
                },
                enabled = isRangeValid,
                shape = MaterialTheme.shapes.medium,
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .testTag("save_session_button")
            ) {
                Text(
                    text = stringResource(R.string.action_save_changes),
                    style = MaterialTheme.typography.labelLarge
                )
            }
        }
    }

    pickingStart?.let { isStart ->
        val currentMs = if (isStart) startMillis else endMillis
        val cal = remember(currentMs) {
            Calendar.getInstance().apply { timeInMillis = currentMs }
        }
        DaymarkTimePickerDialog(
            initialHour = cal.get(Calendar.HOUR_OF_DAY),
            initialMinute = cal.get(Calendar.MINUTE),
            title = stringResource(
                if (isStart) R.string.timeline_start_label else R.string.timeline_end_label
            ),
            onDismiss = { pickingStart = null },
            onConfirm = { hour, minute ->
                val mapped = mapTimeToStudyDayMillis(studyDateIso, hour, minute)
                if (isStart) {
                    startMillis = mapped
                } else {
                    endMillis = mapped
                }
                pickingStart = null
            }
        )
    }
}

@Composable
private fun TimeRangePill(
    caption: String,
    timeText: String,
    onClick: () -> Unit,
    testTag: String,
    modifier: Modifier = Modifier
) {
    Surface(
        onClick = onClick,
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(0.75.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = modifier.testTag(testTag)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Icon(
                imageVector = Icons.Rounded.Schedule,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(16.dp)
            )
            Column {
                Text(
                    text = caption.uppercase(),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    text = timeText,
                    fontFamily = JetBrainsMonoFamily,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Medium,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }
        }
    }
}

/**
 * Places an (hour, minute) choice inside [studyDateIso]'s 5:00 AM – 5:00 AM window.
 * Hours 0..4 automatically map to the next calendar morning (still part of [studyDateIso]).
 */
private fun mapTimeToStudyDayMillis(studyDateIso: String, hour: Int, minute: Int): Long {
    val targetIso = if (hour < LocalDay.RESET_HOUR) {
        LocalDay.plusDays(studyDateIso, 1)
    } else {
        studyDateIso
    }
    val (y, m, d) = LocalDay.parseYmd(targetIso)
    return Calendar.getInstance().apply {
        set(Calendar.YEAR, y)
        set(Calendar.MONTH, m - 1)
        set(Calendar.DAY_OF_MONTH, d)
        set(Calendar.HOUR_OF_DAY, hour)
        set(Calendar.MINUTE, minute)
        set(Calendar.SECOND, 0)
        set(Calendar.MILLISECOND, 0)
    }.timeInMillis
}
