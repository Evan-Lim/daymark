package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.rounded.ChevronLeft
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.data.LocalDay
import com.example.ui.DayStatistics
import com.example.ui.TickUiState
import com.example.ui.theme.HeatmapLevel0
import com.example.ui.theme.HeatmapLevel1
import com.example.ui.theme.HeatmapLevel2
import com.example.ui.theme.HeatmapLevel3
import com.example.ui.theme.HeatmapLevel4
import com.example.ui.theme.HeatmapLevel5
import com.example.ui.theme.JetBrainsMonoFamily

private val WEEKDAY_LABELS = listOf("Mon", "Tue", "Wed", "Thu", "Fri", "Sat", "Sun")

@Composable
fun StatsScreen(
    uiState: TickUiState,
    onSelectDate: (String) -> Unit,
    onStepMonth: (Int) -> Unit,
    onOpenTimelineForSelectedDate: () -> Unit,
    modifier: Modifier = Modifier
) {
    val (year, month) = uiState.selectedMonthYear
    val monthCells = remember(year, month) { LocalDay.buildMonthGrid(year, month) }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .windowInsetsPadding(WindowInsets.statusBars),
        contentAlignment = Alignment.TopCenter
    ) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 640.dp)
                .testTag("stats_screen_list"),
            contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 12.dp, bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            item(key = "stats_header") {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = stringResource(R.string.stats_title),
                        style = MaterialTheme.typography.headlineMedium,
                        color = MaterialTheme.colorScheme.onBackground
                    )

                    if (uiState.selectedDateIso != uiState.todayIso) {
                        TextButton(
                            onClick = { onSelectDate(uiState.todayIso) },
                            modifier = Modifier.testTag("stats_jump_today_button")
                        ) {
                            Text(
                                text = stringResource(R.string.today_title),
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                    }
                }
            }

            item(key = "monthly_calendar_card") {
                MonthlyHeatmapCard(
                    year = year,
                    month = month,
                    cells = monthCells,
                    dailyTotals = uiState.monthDailyTotals,
                    monthTotalSeconds = uiState.monthTotalSeconds,
                    todayIso = uiState.todayIso,
                    selectedDateIso = uiState.selectedDateIso,
                    onSelectDate = onSelectDate,
                    onStepMonth = onStepMonth
                )
            }

            item(key = "selected_day_summary") {
                SelectedDaySummaryCard(
                    stats = uiState.selectedDayStats,
                    onOpenTimeline = onOpenTimelineForSelectedDate
                )
            }

            item(key = "hourly_rhythm_card") {
                HourlyFocusChartCard(
                    hourlyMinutes = uiState.selectedDayStats.hourlyMinutes
                )
            }
        }
    }
}

@Composable
private fun MonthlyHeatmapCard(
    year: Int,
    month: Int,
    cells: List<LocalDay.MonthGridCell>,
    dailyTotals: Map<String, Long>,
    monthTotalSeconds: Long,
    todayIso: String,
    selectedDateIso: String,
    onSelectDate: (String) -> Unit,
    onStepMonth: (Int) -> Unit
) {
    Surface(
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(0.75.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 14.dp)
        ) {
            // Month Selector Row
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Center
            ) {
                IconButton(
                    onClick = { onStepMonth(-1) },
                    modifier = Modifier.testTag("stats_prev_month_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.ChevronLeft,
                        contentDescription = stringResource(R.string.action_prev_period),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                Text(
                    text = LocalDay.formatMonthLabel(year, month),
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.onSurface,
                    textAlign = TextAlign.Center,
                    modifier = Modifier
                        .widthIn(min = 120.dp)
                        .testTag("stats_month_label")
                )

                IconButton(
                    onClick = { onStepMonth(1) },
                    modifier = Modifier.testTag("stats_next_month_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.ChevronRight,
                        contentDescription = stringResource(R.string.action_next_period),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            Spacer(modifier = Modifier.height(6.dp))

            // Mon .. Sun Header
            Row(modifier = Modifier.fillMaxWidth()) {
                WEEKDAY_LABELS.forEach { label ->
                    Text(
                        text = label,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.weight(1f)
                    )
                }
            }

            Spacer(modifier = Modifier.height(8.dp))

            // Calendar Grid Rows (5 or 6 weeks)
            val rows = cells.chunked(7)
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                rows.forEach { week ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(3.dp)
                    ) {
                        week.forEach { cell ->
                            val seconds = if (cell.inCurrentMonth) {
                                dailyTotals[cell.isoDate] ?: 0L
                            } else {
                                0L
                            }
                            val isSelected = cell.isoDate == selectedDateIso
                            val isToday = cell.isoDate == todayIso

                            CalendarDayCell(
                                cell = cell,
                                seconds = seconds,
                                isSelected = isSelected,
                                isToday = isToday,
                                onClick = { onSelectDate(cell.isoDate) },
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(14.dp))

            // Legend (left) + Monthly Total (right)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    HeatmapLegendSwatch(color = HeatmapLevel1, label = "0+", darkText = true)
                    HeatmapLegendSwatch(color = HeatmapLevel2, label = "4+", darkText = true)
                    HeatmapLegendSwatch(color = HeatmapLevel3, label = "7+", darkText = true)
                    HeatmapLegendSwatch(color = HeatmapLevel4, label = "10+", darkText = false)
                    HeatmapLegendSwatch(color = HeatmapLevel5, label = "12+", darkText = false)
                }

                Text(
                    text = "${LocalDay.formatMonthShort(year, month)}: ${LocalDay.formatMonthlyTotal(monthTotalSeconds)}",
                    fontFamily = JetBrainsMonoFamily,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Medium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.testTag("stats_month_total")
                )
            }
        }
    }
}

@Composable
private fun CalendarDayCell(
    cell: LocalDay.MonthGridCell,
    seconds: Long,
    isSelected: Boolean,
    isToday: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val tier = heatmapTierForSeconds(seconds)
    val bgColor = when {
        !cell.inCurrentMonth -> Color.Transparent
        tier == 0 -> Color.Transparent
        tier == 1 -> HeatmapLevel1
        tier == 2 -> HeatmapLevel2
        tier == 3 -> HeatmapLevel3
        tier == 4 -> HeatmapLevel4
        else -> HeatmapLevel5
    }
    val useLightInk = cell.inCurrentMonth && tier >= 4

    val dayTextColor = when {
        !cell.inCurrentMonth -> MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.35f)
        useLightInk -> Color.White
        else -> MaterialTheme.colorScheme.onSurface
    }
    val durationTextColor = when {
        useLightInk -> Color.White.copy(alpha = 0.92f)
        else -> MaterialTheme.colorScheme.onSurface.copy(alpha = 0.85f)
    }

    val shape = RoundedCornerShape(8.dp)
    Box(
        modifier = modifier
            .height(50.dp)
            .clip(shape)
            .background(bgColor)
            .then(
                if (isSelected) {
                    Modifier.border(
                        width = 1.25.dp,
                        color = MaterialTheme.colorScheme.primary,
                        shape = shape
                    )
                } else {
                    Modifier
                }
            )
            .clickable(onClick = onClick)
            .testTag("calendar_cell_${cell.isoDate}"),
        contentAlignment = Alignment.TopCenter
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(vertical = 5.dp, horizontal = 2.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            if (isToday) {
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(4.dp))
                        .background(MaterialTheme.colorScheme.onSurface)
                        .padding(horizontal = 5.dp, vertical = 1.dp)
                ) {
                    Text(
                        text = cell.dayOfMonth.toString(),
                        fontFamily = JetBrainsMonoFamily,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.surface
                    )
                }
            } else {
                Text(
                    text = cell.dayOfMonth.toString(),
                    fontFamily = JetBrainsMonoFamily,
                    fontSize = 11.sp,
                    fontWeight = if (cell.inCurrentMonth) FontWeight.Medium else FontWeight.Normal,
                    color = dayTextColor
                )
            }

            if (cell.inCurrentMonth && seconds > 0L) {
                Text(
                    text = LocalDay.formatCompactHm(seconds),
                    fontFamily = JetBrainsMonoFamily,
                    fontSize = 9.5.sp,
                    fontWeight = FontWeight.Medium,
                    color = durationTextColor,
                    maxLines = 1
                )
            } else {
                Spacer(modifier = Modifier.height(12.dp))
            }
        }
    }
}

@Composable
private fun HeatmapLegendSwatch(
    color: Color,
    label: String,
    darkText: Boolean
) {
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(3.dp))
            .background(color)
            .padding(horizontal = 5.dp, vertical = 2.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            fontFamily = JetBrainsMonoFamily,
            fontSize = 9.sp,
            fontWeight = FontWeight.Medium,
            color = if (darkText) MaterialTheme.colorScheme.onSurface else Color.White
        )
    }
}

@Composable
private fun SelectedDaySummaryCard(
    stats: DayStatistics,
    onOpenTimeline: () -> Unit
) {
    Surface(
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(0.75.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("selected_day_stats_card")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(18.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = stats.formattedDate,
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.onSurface
                )

                TextButton(
                    onClick = onOpenTimeline,
                    modifier = Modifier.testTag("stats_open_timeline_button")
                ) {
                    Text(
                        text = stringResource(R.string.tab_timeline),
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.primary
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.ArrowForward,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(16.dp)
                    )
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            // 2x2 Detailed Metrics Grid (YPT-inspired)
            Row(modifier = Modifier.fillMaxWidth()) {
                StatMetricCell(
                    label = stringResource(R.string.stats_total_focus),
                    value = LocalDay.formatStatHms(stats.totalFocusSeconds),
                    modifier = Modifier.weight(1f)
                )
                StatMetricCell(
                    label = stringResource(R.string.stats_max_focus),
                    value = LocalDay.formatStatHms(stats.maxFocusSeconds),
                    modifier = Modifier.weight(1f)
                )
            }

            Spacer(modifier = Modifier.height(16.dp))

            Row(modifier = Modifier.fillMaxWidth()) {
                StatMetricCell(
                    label = stringResource(R.string.stats_start_time),
                    value = stats.firstStartMillis?.let { LocalDay.formatShortTime(it) } ?: "—",
                    modifier = Modifier.weight(1f)
                )
                StatMetricCell(
                    label = stringResource(R.string.stats_end_time),
                    value = stats.lastEndMillis?.let { LocalDay.formatShortTime(it) } ?: "—",
                    modifier = Modifier.weight(1f)
                )
            }

            Spacer(modifier = Modifier.height(16.dp))
            HorizontalDivider(
                thickness = 0.75.dp,
                color = MaterialTheme.colorScheme.outlineVariant
            )
            Spacer(modifier = Modifier.height(12.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "${stats.sessionCount} ${stringResource(R.string.stats_sessions_count).lowercase()}",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    text = "${stats.completedTasksCount} ${stringResource(R.string.stats_tasks_completed).lowercase()}",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.primary
                )
            }
        }
    }
}

@Composable
private fun StatMetricCell(
    label: String,
    value: String,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.primary
        )
        Spacer(modifier = Modifier.height(4.dp))
        Text(
            text = value,
            fontFamily = JetBrainsMonoFamily,
            fontSize = 21.sp,
            fontWeight = FontWeight.SemiBold,
            letterSpacing = (-0.4).sp,
            color = MaterialTheme.colorScheme.onSurface
        )
    }
}

@Composable
private fun HourlyFocusChartCard(
    hourlyMinutes: List<Int>
) {
    val barColor = MaterialTheme.colorScheme.primary
    val trackColor = HeatmapLevel0
    val gridColor = MaterialTheme.colorScheme.outlineVariant

    Surface(
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(0.75.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(18.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = stringResource(R.string.stats_hourly_focus),
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = "60m max",
                    fontFamily = JetBrainsMonoFamily,
                    fontSize = 10.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            Spacer(modifier = Modifier.height(14.dp))

            Canvas(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(92.dp)
            ) {
                val count = 24
                val gap = 4.dp.toPx()
                val totalGaps = gap * (count - 1)
                val barWidth = ((size.width - totalGaps) / count).coerceAtLeast(2f)
                val corner = CornerRadius(3.dp.toPx(), 3.dp.toPx())

                // Subtle 50% and baseline hairlines
                drawLine(
                    color = gridColor.copy(alpha = 0.65f),
                    start = Offset(0f, size.height * 0.5f),
                    end = Offset(size.width, size.height * 0.5f),
                    strokeWidth = 0.75.dp.toPx()
                )
                drawLine(
                    color = gridColor,
                    start = Offset(0f, size.height),
                    end = Offset(size.width, size.height),
                    strokeWidth = 0.75.dp.toPx()
                )

                for (i in 0 until count) {
                    val mins = hourlyMinutes.getOrElse(i) { 0 }.coerceIn(0, 60)
                    val x = i * (barWidth + gap)

                    // Subtle background track
                    drawRoundRect(
                        color = trackColor,
                        topLeft = Offset(x, 0f),
                        size = Size(barWidth, size.height),
                        cornerRadius = corner
                    )

                    if (mins > 0) {
                        val fraction = mins / 60f
                        val barHeight = (size.height * fraction).coerceAtLeast(4.dp.toPx())
                        drawRoundRect(
                            color = barColor,
                            topLeft = Offset(x, size.height - barHeight),
                            size = Size(barWidth, barHeight),
                            cornerRadius = corner
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(6.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                listOf("5A", "11A", "5P", "11P", "4A").forEach { tick ->
                    Text(
                        text = tick,
                        fontFamily = JetBrainsMonoFamily,
                        fontSize = 10.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}

private fun heatmapTierForSeconds(seconds: Long): Int {
    val hours = seconds / 3600.0
    return when {
        seconds <= 0L -> 0
        hours < 4.0 -> 1
        hours < 7.0 -> 2
        hours < 10.0 -> 3
        hours < 12.0 -> 4
        else -> 5
    }
}
