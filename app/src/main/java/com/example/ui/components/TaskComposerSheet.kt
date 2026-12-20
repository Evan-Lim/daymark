package com.example.ui.components

import android.Manifest
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CalendarToday
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.CloudTask
import com.example.data.LocalDay
import com.example.reminder.NotificationHelper
import java.util.Calendar

private enum class ReminderPreset {
    NONE, ONE_HOUR, FIVE_PM, EIGHT_PM, CUSTOM
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TaskComposerSheet(
    editingTask: CloudTask?,
    todayIso: String,
    onDismiss: () -> Unit,
    onSave: (title: String, note: String, dueDate: String, reminderTimeMillis: Long?) -> Unit,
    onDelete: ((CloudTask) -> Unit)? = null
) {
    val context = LocalContext.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val focusRequester = remember { FocusRequester() }
    val tomorrowIso = remember(todayIso) { LocalDay.plusDays(todayIso, 1) }

    var title by remember(editingTask) { mutableStateOf(editingTask?.title ?: "") }
    var note by remember(editingTask) { mutableStateOf(editingTask?.note ?: "") }
    var selectedDueDate by remember(editingTask, todayIso) {
        mutableStateOf(editingTask?.dueDate ?: todayIso)
    }
    var reminderMillis by remember(editingTask) {
        mutableStateOf(
            editingTask?.reminderTimeMillis?.takeIf { it > System.currentTimeMillis() }
        )
    }
    var selectedPreset by remember(editingTask) {
        mutableStateOf(
            if (editingTask?.reminderTimeMillis != null && editingTask.reminderTimeMillis > System.currentTimeMillis()) {
                ReminderPreset.CUSTOM
            } else {
                ReminderPreset.NONE
            }
        )
    }
    var showDatePicker by remember { mutableStateOf(false) }
    var showTimePicker by remember { mutableStateOf(false) }

    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { }

    fun ensureNotificationPermissionIfNeeded() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            !NotificationHelper.hasNotificationPermission(context)
        ) {
            notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }

    LaunchedEffect(Unit) {
        if (editingTask == null) {
            focusRequester.requestFocus()
        }
    }

    val submitAction = {
        if (title.isNotBlank()) {
            onSave(title, note, selectedDueDate, reminderMillis)
            onDismiss()
        }
    }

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
                    if (editingTask == null) R.string.composer_new_title else R.string.composer_edit_title
                ),
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.onSurface
            )

            Spacer(modifier = Modifier.height(14.dp))

            OutlinedTextField(
                value = title,
                onValueChange = { title = it },
                placeholder = {
                    Text(
                        text = stringResource(R.string.composer_title_label),
                        style = MaterialTheme.typography.bodyLarge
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
                keyboardOptions = KeyboardOptions(
                    capitalization = KeyboardCapitalization.Sentences,
                    imeAction = ImeAction.Done
                ),
                keyboardActions = KeyboardActions(onDone = { submitAction() }),
                modifier = Modifier
                    .fillMaxWidth()
                    .focusRequester(focusRequester)
                    .testTag("task_title_input")
            )

            Spacer(modifier = Modifier.height(10.dp))

            OutlinedTextField(
                value = note,
                onValueChange = { note = it },
                placeholder = {
                    Text(
                        text = stringResource(R.string.composer_note_label),
                        style = MaterialTheme.typography.bodyMedium
                    )
                },
                maxLines = 3,
                shape = MaterialTheme.shapes.medium,
                colors = OutlinedTextFieldDefaults.colors(
                    focusedContainerColor = MaterialTheme.colorScheme.surface,
                    unfocusedContainerColor = MaterialTheme.colorScheme.surface,
                    focusedBorderColor = MaterialTheme.colorScheme.primary,
                    unfocusedBorderColor = MaterialTheme.colorScheme.outlineVariant
                ),
                keyboardOptions = KeyboardOptions(
                    capitalization = KeyboardCapitalization.Sentences
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("task_note_input")
            )

            Spacer(modifier = Modifier.height(16.dp))

            // Flexible Due Date Picker (defaults to Today)
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.CalendarToday,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(15.dp)
                )
                Text(
                    text = stringResource(R.string.composer_due_section),
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }

            Spacer(modifier = Modifier.height(6.dp))

            val isCustomDue = selectedDueDate != todayIso && selectedDueDate != tomorrowIso
            LazyRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                contentPadding = PaddingValues(vertical = 2.dp)
            ) {
                item {
                    ChoiceChip(
                        label = stringResource(R.string.composer_due_today),
                        selected = selectedDueDate == todayIso,
                        onClick = { selectedDueDate = todayIso },
                        testTag = "due_chip_today"
                    )
                }
                item {
                    ChoiceChip(
                        label = stringResource(R.string.composer_due_tomorrow),
                        selected = selectedDueDate == tomorrowIso,
                        onClick = { selectedDueDate = tomorrowIso },
                        testTag = "due_chip_tomorrow"
                    )
                }
                item {
                    val customDueLabel = if (isCustomDue) {
                        LocalDay.formatDueDateChip(selectedDueDate, todayIso)
                    } else {
                        stringResource(R.string.composer_due_pick)
                    }
                    ChoiceChip(
                        label = customDueLabel,
                        selected = isCustomDue,
                        leadingIcon = Icons.Rounded.CalendarToday,
                        onClick = { showDatePicker = true },
                        testTag = "due_chip_custom"
                    )
                }
            }

            Spacer(modifier = Modifier.height(14.dp))

            // Reminder Section
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.NotificationsActive,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(15.dp)
                    )
                    Text(
                        text = stringResource(R.string.composer_reminder_section),
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }

                if (reminderMillis != null) {
                    TextButton(
                        onClick = {
                            reminderMillis = null
                            selectedPreset = ReminderPreset.NONE
                        },
                        modifier = Modifier.testTag("clear_reminder_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Close,
                            contentDescription = null,
                            modifier = Modifier.size(14.dp)
                        )
                        Spacer(modifier = Modifier.size(4.dp))
                        Text(
                            text = stringResource(R.string.action_clear_reminder),
                            style = MaterialTheme.typography.labelMedium
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(4.dp))

            LazyRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                contentPadding = PaddingValues(vertical = 2.dp)
            ) {
                item {
                    ChoiceChip(
                        label = stringResource(R.string.composer_preset_none),
                        selected = selectedPreset == ReminderPreset.NONE,
                        onClick = {
                            selectedPreset = ReminderPreset.NONE
                            reminderMillis = null
                        },
                        testTag = "reminder_chip_none"
                    )
                }
                item {
                    ChoiceChip(
                        label = stringResource(R.string.composer_preset_one_hour),
                        selected = selectedPreset == ReminderPreset.ONE_HOUR,
                        onClick = {
                            ensureNotificationPermissionIfNeeded()
                            selectedPreset = ReminderPreset.ONE_HOUR
                            reminderMillis = LocalDay.millisFromNow(60)
                        },
                        testTag = "reminder_chip_one_hour"
                    )
                }
                item {
                    ChoiceChip(
                        label = stringResource(R.string.composer_preset_evening),
                        selected = selectedPreset == ReminderPreset.FIVE_PM,
                        onClick = {
                            ensureNotificationPermissionIfNeeded()
                            selectedPreset = ReminderPreset.FIVE_PM
                            reminderMillis = LocalDay.nextTriggerMillis(17, 0)
                        },
                        testTag = "reminder_chip_five_pm"
                    )
                }
                item {
                    ChoiceChip(
                        label = stringResource(R.string.composer_preset_night),
                        selected = selectedPreset == ReminderPreset.EIGHT_PM,
                        onClick = {
                            ensureNotificationPermissionIfNeeded()
                            selectedPreset = ReminderPreset.EIGHT_PM
                            reminderMillis = LocalDay.nextTriggerMillis(20, 0)
                        },
                        testTag = "reminder_chip_eight_pm"
                    )
                }
                item {
                    val customLabel = if (selectedPreset == ReminderPreset.CUSTOM && reminderMillis != null) {
                        LocalDay.formatReminderTime(reminderMillis!!, todayIso)
                    } else {
                        stringResource(R.string.composer_preset_custom)
                    }
                    ChoiceChip(
                        label = customLabel,
                        selected = selectedPreset == ReminderPreset.CUSTOM,
                        leadingIcon = Icons.Rounded.Schedule,
                        onClick = {
                            ensureNotificationPermissionIfNeeded()
                            showTimePicker = true
                        },
                        testTag = "reminder_chip_custom"
                    )
                }
            }

            Spacer(modifier = Modifier.height(20.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (editingTask != null && onDelete != null) {
                    TextButton(
                        onClick = {
                            onDelete(editingTask)
                            onDismiss()
                        },
                        modifier = Modifier.testTag("composer_delete_button")
                    ) {
                        Text(
                            text = stringResource(R.string.action_delete),
                            color = MaterialTheme.colorScheme.error
                        )
                    }
                }

                Button(
                    onClick = submitAction,
                    enabled = title.isNotBlank(),
                    shape = MaterialTheme.shapes.medium,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.primary,
                        contentColor = MaterialTheme.colorScheme.onPrimary
                    ),
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag("save_task_button")
                ) {
                    Text(
                        text = stringResource(
                            if (editingTask == null) R.string.action_add_task else R.string.action_save_changes
                        ),
                        style = MaterialTheme.typography.labelLarge
                    )
                }
            }
        }
    }

    if (showDatePicker) {
        val datePickerState = rememberDatePickerState(
            initialSelectedDateMillis = LocalDay.toCalendarUtcMillis(selectedDueDate)
        )
        DatePickerDialog(
            onDismissRequest = { showDatePicker = false },
            confirmButton = {
                TextButton(
                    onClick = {
                        datePickerState.selectedDateMillis?.let { utcMs ->
                            selectedDueDate = LocalDay.fromCalendarUtcMillis(utcMs)
                        }
                        showDatePicker = false
                    },
                    modifier = Modifier.testTag("date_picker_confirm")
                ) {
                    Text(stringResource(R.string.action_confirm))
                }
            },
            dismissButton = {
                TextButton(onClick = { showDatePicker = false }) {
                    Text(stringResource(R.string.action_cancel))
                }
            }
        ) {
            DatePicker(state = datePickerState)
        }
    }

    if (showTimePicker) {
        val initialCal = remember(reminderMillis) {
            Calendar.getInstance().apply {
                if (reminderMillis != null) {
                    timeInMillis = reminderMillis!!
                } else {
                    add(Calendar.HOUR_OF_DAY, 1)
                    set(Calendar.MINUTE, 0)
                }
            }
        }
        DaymarkTimePickerDialog(
            initialHour = initialCal.get(Calendar.HOUR_OF_DAY),
            initialMinute = initialCal.get(Calendar.MINUTE),
            onDismiss = { showTimePicker = false },
            onConfirm = { hour, minute ->
                reminderMillis = LocalDay.nextTriggerMillis(hour, minute)
                selectedPreset = ReminderPreset.CUSTOM
                showTimePicker = false
            }
        )
    }
}

@Composable
private fun ChoiceChip(
    label: String,
    selected: Boolean,
    leadingIcon: androidx.compose.ui.graphics.vector.ImageVector? = null,
    onClick: () -> Unit,
    testTag: String
) {
    FilterChip(
        selected = selected,
        onClick = onClick,
        label = {
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium
            )
        },
        leadingIcon = if (leadingIcon != null) {
            {
                Icon(
                    imageVector = leadingIcon,
                    contentDescription = null,
                    modifier = Modifier.size(14.dp)
                )
            }
        } else {
            null
        },
        shape = MaterialTheme.shapes.small,
        border = FilterChipDefaults.filterChipBorder(
            enabled = true,
            selected = selected,
            borderColor = MaterialTheme.colorScheme.outlineVariant,
            selectedBorderColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.35f),
            borderWidth = 0.75.dp
        ),
        colors = FilterChipDefaults.filterChipColors(
            selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
            selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer,
            selectedLeadingIconColor = MaterialTheme.colorScheme.primary
        ),
        modifier = Modifier.testTag(testTag)
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DaymarkTimePickerDialog(
    initialHour: Int,
    initialMinute: Int,
    title: String = stringResource(R.string.composer_reminder_section),
    onDismiss: () -> Unit,
    onConfirm: (hour: Int, minute: Int) -> Unit
) {
    val state = rememberTimePickerState(
        initialHour = initialHour,
        initialMinute = initialMinute,
        is24Hour = false
    )

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.background,
        title = {
            Text(
                text = title,
                style = MaterialTheme.typography.titleLarge
            )
        },
        text = {
            TimePicker(state = state)
        },
        confirmButton = {
            TextButton(
                onClick = { onConfirm(state.hour, state.minute) },
                modifier = Modifier.testTag("time_picker_confirm")
            ) {
                Text(stringResource(R.string.action_confirm))
            }
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                modifier = Modifier.testTag("time_picker_cancel")
            ) {
                Text(stringResource(R.string.action_cancel))
            }
        }
    )
}
