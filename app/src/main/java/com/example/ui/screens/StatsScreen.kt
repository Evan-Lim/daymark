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
import androidx.compose.foundation.layout.heightIn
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
import androidx.compose.ui.text.PlatformTextStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.data.LocalDay
import com.example.ui.DayStatistics
import com.example.ui.StatsPeriod
import com.example.ui.TickUiState
import com.example.ui.theme.DarkHeatmapLevel0
import com.example.ui.theme.DarkHeatmapLevel1
import com.example.ui.theme.DarkHeatmapLevel2
import com.example.ui.theme.DarkHeatmapLevel3
import com.example.ui.theme.DarkHeatmapLevel4
import com.example.ui.theme.DarkHeatmapLevel5
import com.example.ui.theme.HeatmapLevel0
import com.example.ui.theme.HeatmapLevel1
import com.example.ui.theme.HeatmapLevel2
import com.example.ui.theme.HeatmapLevel3
import com.example.ui.theme.HeatmapLevel4
import com.example.ui.theme.HeatmapLevel5
import com.example.ui.theme.JetBrainsMonoFamily
import com.example.ui.theme.LocalIsDarkFocusTheme

private val WEEKDAY_LABELS = listOf("Mon", "Tue", "Wed", "Thu", "Fri", "Sat", "Sun")

@Composable
fun StatsScreen(
    uiState: TickUiState,
    onSelectDate: (String) -> Unit,
    onStepMonth: (Int) -> Unit,
    onSelectStatsPeriod: (StatsPeriod) -> Unit,
    onStepWeek: (Int) -> Unit,
    onOpenTimelineForSelectedDate: () -> Unit,
    modifier: Modifier = Modifier
) {
    val (year, month) = uiState.selectedMonthYear
    val monthCells = remember(year, month) { LocalDay.buildMonthGrid(year, month) }
    val todayMonthYear = remember(uiState.todayIso) {
        LocalDay.parseYmd(uiState.todayIso).let { (y, m, _) -> y to m }
    }
    val todayWeekStart = remember(uiState.todayIso) { LocalDay.weekStartIso(uiState.todayIso) }
    val showTodayJump = uiState.selectedDateIso != uiState.todayIso ||
        (uiState.statsPeriod == StatsPeriod.MONTHLY && uiState.selectedMonthYear != todayMonthYear) ||
        (uiState.statsPeriod == StatsPeriod.WEEKLY && uiState.selectedWeekStartIso != todayWeekStart)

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
            contentPadding = PaddingValues(start = 14.dp, end = 14.dp, top = 4.dp, bottom = 20.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            item(key = "stats_header") {
                // Fixed 48dp height row so appearing/disappearing "Today" button NEVER pushes "Statistics" down
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = stringResource(R.string.stats_title),
                        style = MaterialTheme.typography.headlineSmall,
                        color = MaterialTheme.colorScheme.onBackground
                    )

                    if (showTodayJump) {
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

            item(key = "stats_period_toggle") {
                StatsPeriodSegmentedRow(
                    selectedPeriod = uiState.statsPeriod,
                    onSelectPeriod = onSelectStatsPeriod
                )
            }

            if (uiState.statsPeriod == StatsPeriod.MONTHLY) {
                item(key = "monthly_calendar_card") {
                    MonthlyHeatmapCard(
                        year = year,
                        month = month,
                        cells = monthCells,
                        dailyTotals = uiState.monthDailyTotals,
                        monthTotalSeconds = uiState.monthTotalSeconds,
                        monthDailyAverageSeconds = uiState.monthDailyAverageSeconds,
                        monthBestDaySeconds = uiState.monthBestDaySeconds,
                        todayIso = uiState.todayIso,
                        selectedDateIso = uiState.selectedDateIso,
                        onSelectDate = onSelectDate,
                        onStepMonth = onStepMonth
                    )
                }
            } else {
                item(key = "weekly_focus_card") {
                    WeeklyFocusCard(
                        weekStartIso = uiState.selectedWeekStartIso,
                        weekDailyTotals = uiState.weekDailyTotals,
                        weekTotalSeconds = uiState.weekTotalSeconds,
                        weekDailyAverageSeconds = uiState.weekDailyAverageSeconds,
                        weekBestDaySeconds = uiState.weekBestDaySeconds,
                        todayIso = uiState.todayIso,
                        selectedDateIso = uiState.selectedDateIso,
                        onSelectDate = onSelectDate,
                        onStepWeek = onStepWeek
                    )
                }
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
private fun StatsPeriodSegmentedRow(
    selectedPeriod: StatsPeriod,
    onSelectPeriod: (StatsPeriod) -> Unit
) {
    Surface(
        shape = RoundedCornerShape(6.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(0.75.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(3.dp),
            horizontalArrangement = Arrangement.spacedBy(3.dp)
        ) {
            listOf(
                StatsPeriod.MONTHLY to Pair(stringResource(R.string.period_monthly), "stats_period_monthly"),
                StatsPeriod.WEEKLY to Pair(stringResource(R.string.period_weekly), "stats_period_weekly")
            ).forEach { (period, labelAndTag) ->
                val isSelected = selectedPeriod == period
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .clip(RoundedCornerShape(4.dp))
                        .background(
                            if (isSelected) MaterialTheme.colorScheme.primaryContainer
                            else Color.Transparent
                        )
                        .clickable { onSelectPeriod(period) }
                        .testTag(labelAndTag.second),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = labelAndTag.first,
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium,
                        color = if (isSelected) {
                            MaterialTheme.colorScheme.onPrimaryContainer
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        }
                    )
                }
            }
        }
    }
}

@Composable
private fun WeeklyFocusCard(
    weekStartIso: String,
    weekDailyTotals: List<Pair<String, Long>>,
    weekTotalSeconds: Long,
    weekDailyAverageSeconds: Long,
    weekBestDaySeconds: Long,
    todayIso: String,
    selectedDateIso: String,
    onSelectDate: (String) -> Unit,
    onStepWeek: (Int) -> Unit
) {
    val isDark = LocalIsDarkFocusTheme.current
    val trackColor = if (isDark) DarkHeatmapLevel0 else HeatmapLevel0
    val maxSeconds = remember(weekDailyTotals) {
        (weekDailyTotals.maxOfOrNull { it.second } ?: 0L).coerceAtLeast(3600L)
    }

    val durationTextStyle = TextStyle(
        fontFamily = JetBrainsMonoFamily,
        fontSize = 9.5.sp,
        lineHeight = 11.sp,
        fontWeight = FontWeight.Medium,
        platformStyle = PlatformTextStyle(includeFontPadding = false)
    )
    val dayNumStyle = TextStyle(
        fontFamily = JetBrainsMonoFamily,
        fontSize = 10.5.sp,
        lineHeight = 12.sp,
        platformStyle = PlatformTextStyle(includeFontPadding = false)
    )

    Surface(
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(0.75.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("stats_weekly_card")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Center
            ) {
                IconButton(
                    onClick = { onStepWeek(-1) },
                    modifier = Modifier.testTag("stats_prev_week_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.ChevronLeft,
                        contentDescription = stringResource(R.string.action_prev_period),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                Text(
                    text = LocalDay.formatWeekRangeLabel(weekStartIso),
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                    textAlign = TextAlign.Center,
                    modifier = Modifier
                        .widthIn(min = 136.dp)
                        .testTag("stats_week_label")
                )

                IconButton(
                    onClick = { onStepWeek(1) },
                    modifier = Modifier.testTag("stats_next_week_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.ChevronRight,
                        contentDescription = stringResource(R.string.action_next_period),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            Spacer(modifier = Modifier.height(6.dp))

            // 3-metric weekly summary strip
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(6.dp))
                    .background(MaterialTheme.colorScheme.surfaceContainerLow)
                    .border(0.75.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(6.dp))
                    .padding(vertical = 8.dp, horizontal = 6.dp),
                horizontalArrangement = Arrangement.SpaceEvenly
            ) {
                WeeklySummaryMetric(
                    label = stringResource(R.string.stats_week_total),
                    value = LocalDay.formatMonthlyTotal(weekTotalSeconds),
                    modifier = Modifier.weight(1f)
                )
                WeeklySummaryMetric(
                    label = stringResource(R.string.stats_daily_avg),
                    value = LocalDay.formatMonthlyTotal(weekDailyAverageSeconds),
                    modifier = Modifier.weight(1f)
                )
                WeeklySummaryMetric(
                    label = stringResource(R.string.stats_best_day),
                    value = LocalDay.formatMonthlyTotal(weekBestDaySeconds),
                    modifier = Modifier.weight(1f)
                )
            }

            Spacer(modifier = Modifier.height(12.dp))

            // Interactive 7-day Mon–Sun bar chart (tap any day to inspect below)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(3.dp),
                verticalAlignment = Alignment.Bottom
            ) {
                weekDailyTotals.forEachIndexed { idx, (isoDate, seconds) ->
                    val isSelected = isoDate == selectedDateIso
                    val isToday = isoDate == todayIso
                    val dayOfMonth = LocalDay.parseYmd(isoDate).third
                    val fraction = if (seconds > 0L) {
                        (seconds.toFloat() / maxSeconds.toFloat()).coerceIn(0.06f, 1f)
                    } else {
                        0f
                    }
                    val colShape = RoundedCornerShape(5.dp)

                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .clip(colShape)
                            .then(
                                if (isSelected) {
                                    Modifier
                                        .background(MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f))
                                        .border(1.25.dp, MaterialTheme.colorScheme.primary, colShape)
                                } else {
                                    Modifier
                                }
                            )
                            .clickable { onSelectDate(isoDate) }
                            .padding(vertical = 6.dp, horizontal = 2.dp)
                            .testTag("weekly_bar_$isoDate"),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        if (seconds > 0L) {
                            Text(
                                text = LocalDay.formatCompactHm(seconds),
                                style = durationTextStyle.copy(
                                    color = if (isSelected) {
                                        MaterialTheme.colorScheme.primary
                                    } else {
                                        MaterialTheme.colorScheme.onSurfaceVariant
                                    }
                                ),
                                maxLines = 1,
                                softWrap = false,
                                overflow = TextOverflow.Clip
                            )
                        } else {
                            Spacer(modifier = Modifier.height(11.dp))
                        }

                        Spacer(modifier = Modifier.height(5.dp))

                        // Vertical bar container
                        Box(
                            modifier = Modifier
                                .width(20.dp)
                                .height(84.dp)
                                .clip(RoundedCornerShape(3.dp))
                                .background(trackColor),
                            contentAlignment = Alignment.BottomCenter
                        ) {
                            if (fraction > 0f) {
                                val barHeightDp = (84f * fraction).dp.coerceAtLeast(4.dp)
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(barHeightDp)
                                        .clip(RoundedCornerShape(topStart = 3.dp, topEnd = 3.dp))
                                        .background(
                                            if (isSelected) {
                                                MaterialTheme.colorScheme.primary
                                            } else {
                                                MaterialTheme.colorScheme.primary.copy(alpha = 0.65f)
                                            }
                                        )
                                )
                            }
                        }

                        Spacer(modifier = Modifier.height(6.dp))

                        Text(
                            text = WEEKDAY_LABELS.getOrElse(idx) { "" },
                            style = MaterialTheme.typography.labelSmall,
                            fontSize = 10.sp,
                            fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium,
                            color = if (isSelected) {
                                MaterialTheme.colorScheme.onSurface
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            },
                            maxLines = 1
                        )

                        Spacer(modifier = Modifier.height(3.dp))

                        if (isToday) {
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(3.dp))
                                    .background(MaterialTheme.colorScheme.onSurface)
                                    .padding(horizontal = 4.dp, vertical = 1.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = dayOfMonth.toString(),
                                    style = dayNumStyle.copy(
                                        fontWeight = FontWeight.SemiBold,
                                        color = MaterialTheme.colorScheme.surface
                                    ),
                                    maxLines = 1
                                )
                            }
                        } else {
                            Text(
                                text = dayOfMonth.toString(),
                                style = dayNumStyle.copy(
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                ),
                                maxLines = 1
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun WeeklySummaryMetric(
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
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1
        )
        Spacer(modifier = Modifier.height(2.dp))
        Text(
            text = value,
            fontFamily = JetBrainsMonoFamily,
            fontSize = 13.5.sp,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 1
        )
    }
}

@Composable
private fun MonthlyHeatmapCard(
    year: Int,
    month: Int,
    cells: List<LocalDay.MonthGridCell>,
    dailyTotals: Map<String, Long>,
    monthTotalSeconds: Long,
    monthDailyAverageSeconds: Long,
    monthBestDaySeconds: Long,
    todayIso: String,
    selectedDateIso: String,
    onSelectDate: (String) -> Unit,
    onStepMonth: (Int) -> Unit
) {
    val isDark = LocalIsDarkFocusTheme.current
    val l1 = if (isDark) DarkHeatmapLevel1 else HeatmapLevel1
    val l2 = if (isDark) DarkHeatmapLevel2 else HeatmapLevel2
    val l3 = if (isDark) DarkHeatmapLevel3 else HeatmapLevel3
    val l4 = if (isDark) DarkHeatmapLevel4 else HeatmapLevel4
    val l5 = if (isDark) DarkHeatmapLevel5 else HeatmapLevel5

    Surface(
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(0.75.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 10.dp)
        ) {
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
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                    textAlign = TextAlign.Center,
                    modifier = Modifier
                        .widthIn(min = 108.dp)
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

            // 3-metric monthly summary strip matching Weekly view
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 2.dp)
                    .clip(RoundedCornerShape(6.dp))
                    .background(MaterialTheme.colorScheme.surfaceContainerLow)
                    .border(0.75.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(6.dp))
                    .padding(vertical = 8.dp, horizontal = 6.dp)
                    .testTag("stats_month_summary_bar"),
                horizontalArrangement = Arrangement.SpaceEvenly
            ) {
                WeeklySummaryMetric(
                    label = stringResource(R.string.stats_month_total),
                    value = LocalDay.formatMonthlyTotal(monthTotalSeconds),
                    modifier = Modifier.weight(1f)
                )
                WeeklySummaryMetric(
                    label = stringResource(R.string.stats_daily_avg),
                    value = LocalDay.formatMonthlyTotal(monthDailyAverageSeconds),
                    modifier = Modifier.weight(1f)
                )
                WeeklySummaryMetric(
                    label = stringResource(R.string.stats_best_day),
                    value = LocalDay.formatMonthlyTotal(monthBestDaySeconds),
                    modifier = Modifier.weight(1f)
                )
            }

            Spacer(modifier = Modifier.height(10.dp))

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

            Spacer(modifier = Modifier.height(6.dp))

            val rows = cells.chunked(7)
            Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                rows.forEach { week ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        week.forEach { cell ->
                            val seconds = if (cell.inCurrentMonth) {
                                dailyTotals[cell.isoDate] ?: 0L
                            } else {
                                0L
                            }
                            CalendarDayCell(
                                cell = cell,
                                seconds = seconds,
                                isSelected = cell.isoDate == selectedDateIso,
                                isToday = cell.isoDate == todayIso,
                                isDark = isDark,
                                onClick = { onSelectDate(cell.isoDate) },
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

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
                    HeatmapLegendSwatch(color = l1, label = "0+", darkText = !isDark)
                    HeatmapLegendSwatch(color = l2, label = "4+", darkText = !isDark)
                    HeatmapLegendSwatch(color = l3, label = "7+", darkText = !isDark)
                    HeatmapLegendSwatch(color = l4, label = "10+", darkText = isDark)
                    HeatmapLegendSwatch(color = l5, label = "12+", darkText = isDark)
                }

                Text(
                    text = "${LocalDay.formatMonthShort(year, month)}: ${LocalDay.formatMonthlyTotal(monthTotalSeconds)}",
                    fontFamily = JetBrainsMonoFamily,
                    fontSize = 11.5.sp,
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
    isDark: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val tier = heatmapTierForSeconds(seconds)
    val bgColor = when {
        !cell.inCurrentMonth -> Color.Transparent
        tier == 0 -> Color.Transparent
        tier == 1 -> if (isDark) DarkHeatmapLevel1 else HeatmapLevel1
        tier == 2 -> if (isDark) DarkHeatmapLevel2 else HeatmapLevel2
        tier == 3 -> if (isDark) DarkHeatmapLevel3 else HeatmapLevel3
        tier == 4 -> if (isDark) DarkHeatmapLevel4 else HeatmapLevel4
        else -> if (isDark) DarkHeatmapLevel5 else HeatmapLevel5
    }

    val invertedContrast = if (isDark) tier >= 4 else tier >= 4
    val dayTextColor = when {
        !cell.inCurrentMonth -> MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.32f)
        isDark && invertedContrast -> Color(0xFF112015)
        !isDark && invertedContrast -> Color.White
        else -> MaterialTheme.colorScheme.onSurface
    }
    val durationTextColor = when {
        isDark && invertedContrast -> Color(0xFF112015).copy(alpha = 0.9f)
        !isDark && invertedContrast -> Color.White.copy(alpha = 0.92f)
        else -> MaterialTheme.colorScheme.onSurface.copy(alpha = 0.85f)
    }

    val shape = RoundedCornerShape(4.dp)
    val dayNumberStyle = TextStyle(
        fontFamily = JetBrainsMonoFamily,
        fontSize = 11.sp,
        lineHeight = 13.sp,
        platformStyle = PlatformTextStyle(includeFontPadding = false)
    )
    val durationStyle = TextStyle(
        fontFamily = JetBrainsMonoFamily,
        fontSize = 9.5.sp,
        lineHeight = 11.sp,
        fontWeight = FontWeight.Medium,
        platformStyle = PlatformTextStyle(includeFontPadding = false)
    )

    Box(
        modifier = modifier
            .heightIn(min = 52.dp)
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
        contentAlignment = Alignment.Center
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 5.dp, horizontal = 2.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(4.dp, Alignment.CenterVertically)
        ) {
            if (isToday) {
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(3.dp))
                        .background(MaterialTheme.colorScheme.onSurface)
                        .padding(horizontal = 4.dp, vertical = 2.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = cell.dayOfMonth.toString(),
                        style = dayNumberStyle.copy(
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.surface
                        ),
                        maxLines = 1,
                        softWrap = false
                    )
                }
            } else {
                Text(
                    text = cell.dayOfMonth.toString(),
                    style = dayNumberStyle.copy(
                        fontWeight = if (cell.inCurrentMonth) FontWeight.Medium else FontWeight.Normal,
                        color = dayTextColor
                    ),
                    maxLines = 1,
                    softWrap = false
                )
            }

            if (cell.inCurrentMonth && seconds > 0L) {
                Text(
                    text = LocalDay.formatCompactHm(seconds),
                    style = durationStyle.copy(color = durationTextColor),
                    maxLines = 1,
                    softWrap = false,
                    overflow = TextOverflow.Clip
                )
            } else {
                Spacer(modifier = Modifier.height(11.dp))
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
            .clip(RoundedCornerShape(2.dp))
            .background(color)
            .padding(horizontal = 5.dp, vertical = 2.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            fontFamily = JetBrainsMonoFamily,
            fontSize = 8.5.sp,
            fontWeight = FontWeight.Medium,
            color = if (darkText) Color(0xFF1C211E) else Color.White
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
                .padding(horizontal = 14.dp, vertical = 12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = stats.formattedDate,
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface
                )

                TextButton(
                    onClick = onOpenTimeline,
                    modifier = Modifier.testTag("stats_open_timeline_button")
                ) {
                    Text(
                        text = stringResource(R.string.tab_timeline),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary
                    )
                    Spacer(modifier = Modifier.width(3.dp))
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.ArrowForward,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(15.dp)
                    )
                }
            }

            Spacer(modifier = Modifier.height(6.dp))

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

            Spacer(modifier = Modifier.height(12.dp))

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

            Spacer(modifier = Modifier.height(12.dp))
            HorizontalDivider(
                thickness = 0.75.dp,
                color = MaterialTheme.colorScheme.outlineVariant
            )
            Spacer(modifier = Modifier.height(8.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "${stats.sessionCount} ${stringResource(R.string.stats_sessions_count).lowercase()}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    text = "${stats.completedTasksCount} ${stringResource(R.string.stats_tasks_completed).lowercase()}",
                    style = MaterialTheme.typography.bodySmall,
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
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.primary
        )
        Spacer(modifier = Modifier.height(3.dp))
        Text(
            text = value,
            fontFamily = JetBrainsMonoFamily,
            fontSize = 19.sp,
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
    val isDark = LocalIsDarkFocusTheme.current
    val barColor = MaterialTheme.colorScheme.primary
    val trackColor = if (isDark) DarkHeatmapLevel0 else HeatmapLevel0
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
                .padding(horizontal = 14.dp, vertical = 12.dp)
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

            Spacer(modifier = Modifier.height(10.dp))

            Canvas(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(80.dp)
            ) {
                val count = 24
                val gap = 3.dp.toPx()
                val totalGaps = gap * (count - 1)
                val barWidth = ((size.width - totalGaps) / count).coerceAtLeast(2f)
                val corner = CornerRadius(2.dp.toPx(), 2.dp.toPx())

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

                    drawRoundRect(
                        color = trackColor,
                        topLeft = Offset(x, 0f),
                        size = Size(barWidth, size.height),
                        cornerRadius = corner
                    )

                    if (mins > 0) {
                        val fraction = mins / 60f
                        val barHeight = (size.height * fraction).coerceAtLeast(3.dp.toPx())
                        drawRoundRect(
                            color = barColor,
                            topLeft = Offset(x, size.height - barHeight),
                            size = Size(barWidth, barHeight),
                            cornerRadius = corner
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(5.dp))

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
