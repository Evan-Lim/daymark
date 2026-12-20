package com.example.data

import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.concurrent.TimeUnit
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * Study-day calendar utility compatible with minSdk 24.
 *
 * Every study day resets at 5:00 AM local time:
 *  - Timestamps in [00:00, 04:59:59] belong to the previous calendar date's study day.
 *  - A study day `YYYY-MM-DD` spans [YYYY-MM-DD 05:00:00, (YYYY-MM-DD + 1) 05:00:00).
 */
object LocalDay {
    const val RESET_HOUR = 5
    private const val ISO_PATTERN = "yyyy-MM-dd"
    private val FIVE_HOURS_MS = TimeUnit.HOURS.toMillis(RESET_HOUR.toLong())
    private val FULL_DAY_MS = TimeUnit.HOURS.toMillis(24L)

    /** Returns the active 5:00 AM-anchored study date ("yyyy-MM-dd"). */
    fun today(nowMillis: Long = System.currentTimeMillis()): String = studyDateForMillis(nowMillis)

    /** Maps any epoch millisecond timestamp to its 5:00 AM-anchored study date ("yyyy-MM-dd"). */
    fun studyDateForMillis(millis: Long): String {
        val shifted = Calendar.getInstance().apply {
            timeInMillis = millis
            add(Calendar.HOUR_OF_DAY, -RESET_HOUR)
        }
        return SimpleDateFormat(ISO_PATTERN, Locale.US).format(shifted.time)
    }

    /** Raw civil calendar date (used when user picks an explicit date from DatePicker). */
    fun fromCalendarUtcMillis(utcMillis: Long): String {
        val formatter = SimpleDateFormat(ISO_PATTERN, Locale.US).apply {
            timeZone = java.util.TimeZone.getTimeZone("UTC")
        }
        return formatter.format(Date(utcMillis))
    }

    fun toCalendarUtcMillis(isoDate: String): Long {
        val (year, month, day) = parseYmd(isoDate)
        return Calendar.getInstance(java.util.TimeZone.getTimeZone("UTC")).apply {
            set(Calendar.YEAR, year)
            set(Calendar.MONTH, month - 1)
            set(Calendar.DAY_OF_MONTH, day)
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis
    }

    fun fromMillis(millis: Long): String = studyDateForMillis(millis)

    fun parseYmd(isoDate: String): Triple<Int, Int, Int> {
        val parts = isoDate.split("-")
        val year = parts.getOrNull(0)?.toIntOrNull() ?: 2026
        val month = parts.getOrNull(1)?.toIntOrNull() ?: 1
        val day = parts.getOrNull(2)?.toIntOrNull() ?: 1
        return Triple(year, month, day)
    }

    fun formatYmd(year: Int, month1Based: Int, day: Int): String {
        return String.format(Locale.US, "%04d-%02d-%02d", year, month1Based, day)
    }

    fun parseToNoonCalendar(isoDate: String): Calendar {
        val (year, month, day) = parseYmd(isoDate)
        return Calendar.getInstance().apply {
            set(Calendar.YEAR, year)
            set(Calendar.MONTH, month - 1)
            set(Calendar.DAY_OF_MONTH, day)
            set(Calendar.HOUR_OF_DAY, 12)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
    }

    /** Exact local epoch millis for [studyDateIso] at 05:00:00.000 AM. */
    fun studyDayStartMillis(studyDateIso: String): Long {
        val (year, month, day) = parseYmd(studyDateIso)
        return Calendar.getInstance().apply {
            set(Calendar.YEAR, year)
            set(Calendar.MONTH, month - 1)
            set(Calendar.DAY_OF_MONTH, day)
            set(Calendar.HOUR_OF_DAY, RESET_HOUR)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis
    }

    /** Exact local epoch millis for the end of [studyDateIso] (next day at 05:00:00.000 AM). */
    fun studyDayEndMillis(studyDateIso: String): Long {
        return studyDayStartMillis(plusDays(studyDateIso, 1))
    }

    /** Exact percentage (0.0..100.0) of the active 5:00 AM–5:00 AM study day remaining. */
    fun percentOfDayLeft(nowMillis: Long = System.currentTimeMillis()): Double {
        val activeDay = studyDateForMillis(nowMillis)
        val start = studyDayStartMillis(activeDay)
        val end = studyDayEndMillis(activeDay)
        val span = max(1L, end - start)
        val remaining = (end - nowMillis).coerceIn(0L, span)
        return (remaining.toDouble() / span.toDouble()) * 100.0
    }

    /**
     * Splits a continuous [startMillis, endMillis] focus session across any 5:00 AM daily reset
     * boundaries so each segment is attributed accurately to its own study day.
     */
    fun splitSessionAcrossReset(
        startMillis: Long,
        endMillis: Long
    ): List<Triple<String, Long, Long>> {
        if (endMillis <= startMillis) return emptyList()
        val segments = mutableListOf<Triple<String, Long, Long>>()
        var cursor = startMillis
        while (cursor < endMillis) {
            val studyDate = studyDateForMillis(cursor)
            val boundaryEnd = studyDayEndMillis(studyDate)
            val segmentEnd = min(endMillis, boundaryEnd)
            if (segmentEnd > cursor) {
                segments.add(Triple(studyDate, cursor, segmentEnd))
            }
            if (segmentEnd <= cursor) break
            cursor = segmentEnd
        }
        return segments
    }

    fun daysBetween(startIso: String, endIso: String): Int {
        val start = parseToNoonCalendar(startIso).timeInMillis
        val end = parseToNoonCalendar(endIso).timeInMillis
        val diffMillis = end - start
        return (diffMillis.toDouble() / FULL_DAY_MS.toDouble()).roundToInt()
    }

    fun isOverdue(dueDateIso: String, todayIso: String = today()): Boolean = dueDateIso < todayIso

    fun isUpcoming(dueDateIso: String, todayIso: String = today()): Boolean = dueDateIso > todayIso

    fun formatHeaderDate(isoDate: String): String {
        val cal = parseToNoonCalendar(isoDate)
        return SimpleDateFormat("EEEE, MMM d", Locale.getDefault()).format(cal.time)
    }

    fun formatShortDayHeader(isoDate: String): String {
        val cal = parseToNoonCalendar(isoDate)
        return SimpleDateFormat("EEE, MMM d", Locale.getDefault()).format(cal.time)
    }

    fun formatWidgetDate(isoDate: String): String = formatShortDayHeader(isoDate)

    fun formatMonthLabel(year: Int, month1Based: Int): String {
        val cal = Calendar.getInstance().apply {
            set(Calendar.YEAR, year)
            set(Calendar.MONTH, month1Based - 1)
            set(Calendar.DAY_OF_MONTH, 1)
        }
        return SimpleDateFormat("MMM yyyy", Locale.getDefault()).format(cal.time)
    }

    fun formatMonthShort(year: Int, month1Based: Int): String {
        val cal = Calendar.getInstance().apply {
            set(Calendar.YEAR, year)
            set(Calendar.MONTH, month1Based - 1)
            set(Calendar.DAY_OF_MONTH, 1)
        }
        return SimpleDateFormat("MMM", Locale.getDefault()).format(cal.time)
    }

    fun formatHistoryDate(isoDate: String, todayIso: String = today()): String {
        val delta = daysBetween(isoDate, todayIso)
        val formatted = formatShortDayHeader(isoDate)
        return when (delta) {
            0 -> "Today · $formatted"
            1 -> "Yesterday · $formatted"
            else -> formatted
        }
    }

    fun formatDueDateChip(dueDateIso: String, todayIso: String = today()): String {
        val delta = daysBetween(todayIso, dueDateIso)
        return when (delta) {
            0 -> "Today"
            1 -> "Tomorrow"
            -1 -> "Yesterday"
            else -> SimpleDateFormat("MMM d", Locale.getDefault())
                .format(parseToNoonCalendar(dueDateIso).time)
        }
    }

    fun formatOverdueLabel(dueDateIso: String, todayIso: String = today()): String {
        val days = daysBetween(dueDateIso, todayIso)
        return if (days <= 1) "Yesterday" else "$days days overdue"
    }

    /** Formats target [examDateIso] relative to [todayIso]: "D-Day", "D-14", or "D+2". */
    fun formatDdayBadge(examDateIso: String, todayIso: String = today()): String {
        val daysUntil = daysBetween(todayIso, examDateIso)
        return when {
            daysUntil == 0 -> "D-Day"
            daysUntil > 0 -> "D-$daysUntil"
            else -> "D+${-daysUntil}"
        }
    }

    fun formatExamShortDate(examDateIso: String): String {
        val cal = parseToNoonCalendar(examDateIso)
        return SimpleDateFormat("MMM d", Locale.getDefault()).format(cal.time)
    }

    fun formatClockHms(nowMillis: Long = System.currentTimeMillis()): String {
        return SimpleDateFormat("HH:mm:ss", Locale.getDefault()).format(Date(nowMillis))
    }

    fun formatDurationHms(totalSeconds: Long): String {
        val safe = max(0L, totalSeconds)
        val hours = safe / 3600L
        val minutes = (safe % 3600L) / 60L
        val seconds = safe % 60L
        return String.format(Locale.US, "%02d:%02d:%02d", hours, minutes, seconds)
    }

    /** Formats e.g. 9h 11m 30s -> "9:11:30" (clean YPT-style stat readout). */
    fun formatStatHms(totalSeconds: Long): String {
        val safe = max(0L, totalSeconds)
        val hours = safe / 3600L
        val minutes = (safe % 3600L) / 60L
        val seconds = safe % 60L
        return String.format(Locale.US, "%d:%02d:%02d", hours, minutes, seconds)
    }

    /** Compact cell format "3:05" for calendar heatmap cells. */
    fun formatCompactHm(totalSeconds: Long): String {
        val safe = max(0L, totalSeconds)
        val totalMinutes = safe / 60L
        if (totalMinutes <= 0L && safe > 0L) return "0:01"
        val hours = totalMinutes / 60L
        val minutes = totalMinutes % 60L
        return String.format(Locale.US, "%d:%02d", hours, minutes)
    }

    /** Monthly total format "79h 53m". */
    fun formatMonthlyTotal(totalSeconds: Long): String {
        val totalMinutes = max(0L, totalSeconds) / 60L
        val hours = totalMinutes / 60L
        val minutes = totalMinutes % 60L
        return "${hours}h ${minutes}m"
    }

    /** Human-readable timeline duration like "2h 39m", "27m 24s", "1m 8s", "42s". */
    fun formatTimelineDuration(totalSeconds: Long): String {
        val safe = max(0L, totalSeconds)
        val hours = safe / 3600L
        val minutes = (safe % 3600L) / 60L
        val seconds = safe % 60L
        return when {
            hours > 0L && minutes > 0L -> "${hours}h ${minutes}m"
            hours > 0L -> "${hours}h"
            minutes > 0L && seconds > 0L -> "${minutes}m ${seconds}s"
            minutes > 0L -> "${minutes}m"
            else -> "${seconds}s"
        }
    }

    fun formatShortTime(millis: Long): String {
        return SimpleDateFormat("h:mm a", Locale.getDefault()).format(Date(millis))
    }

    fun formatTime(hour: Int, minute: Int): String {
        val cal = Calendar.getInstance().apply {
            set(Calendar.HOUR_OF_DAY, hour)
            set(Calendar.MINUTE, minute)
        }
        return SimpleDateFormat("h:mm a", Locale.getDefault()).format(cal.time)
    }

    fun formatReminderTime(reminderMillis: Long, todayIso: String = today()): String {
        val reminderDay = studyDateForMillis(reminderMillis)
        val timeFmt = SimpleDateFormat("h:mm a", Locale.getDefault())
        return if (reminderDay == todayIso) {
            timeFmt.format(Date(reminderMillis))
        } else {
            val dayFmt = SimpleDateFormat("MMM d, h:mm a", Locale.getDefault())
            dayFmt.format(Date(reminderMillis))
        }
    }

    fun nextTriggerMillis(hour: Int, minute: Int, nowMillis: Long = System.currentTimeMillis()): Long {
        val cal = Calendar.getInstance().apply {
            timeInMillis = nowMillis
            set(Calendar.HOUR_OF_DAY, hour)
            set(Calendar.MINUTE, minute)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
        if (cal.timeInMillis <= nowMillis + 15_000L) {
            cal.add(Calendar.DAY_OF_YEAR, 1)
        }
        return cal.timeInMillis
    }

    fun millisFromNow(minutes: Int, nowMillis: Long = System.currentTimeMillis()): Long {
        return Calendar.getInstance().apply {
            timeInMillis = nowMillis + TimeUnit.MINUTES.toMillis(minutes.toLong())
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis
    }

    /** Next 5:00:05 AM daily reset trigger for widget & rollover updates. */
    fun nextDailyResetMillis(nowMillis: Long = System.currentTimeMillis()): Long {
        val activeDay = studyDateForMillis(nowMillis)
        return studyDayEndMillis(activeDay) + 5_000L
    }

    fun nextMidnightMillis(nowMillis: Long = System.currentTimeMillis()): Long = nextDailyResetMillis(nowMillis)

    fun plusDays(isoDate: String, days: Int): String {
        val cal = parseToNoonCalendar(isoDate)
        cal.add(Calendar.DAY_OF_YEAR, days)
        return SimpleDateFormat(ISO_PATTERN, Locale.US).format(cal.time)
    }

    data class MonthGridCell(
        val isoDate: String,
        val dayOfMonth: Int,
        val inCurrentMonth: Boolean
    )

    /** Builds a Monday-first calendar grid (35 or 42 cells) for the given [year] and [month1Based]. */
    fun buildMonthGrid(year: Int, month1Based: Int): List<MonthGridCell> {
        val firstOfMonth = Calendar.getInstance().apply {
            set(Calendar.YEAR, year)
            set(Calendar.MONTH, month1Based - 1)
            set(Calendar.DAY_OF_MONTH, 1)
            set(Calendar.HOUR_OF_DAY, 12)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
        val daysInMonth = firstOfMonth.getActualMaximum(Calendar.DAY_OF_MONTH)
        // Calendar.MONDAY == 2 .. Calendar.SATURDAY == 7, Calendar.SUNDAY == 1
        val dow = firstOfMonth.get(Calendar.DAY_OF_WEEK)
        val leadingEmpty = if (dow == Calendar.SUNDAY) 6 else dow - Calendar.MONDAY
        val totalCells = if (leadingEmpty + daysInMonth <= 35) 35 else 42

        val cursor = (firstOfMonth.clone() as Calendar).apply {
            add(Calendar.DAY_OF_MONTH, -leadingEmpty)
        }
        val fmt = SimpleDateFormat(ISO_PATTERN, Locale.US)
        val result = ArrayList<MonthGridCell>(totalCells)
        repeat(totalCells) {
            val cellMonth = cursor.get(Calendar.MONTH) + 1
            val cellDay = cursor.get(Calendar.DAY_OF_MONTH)
            result.add(
                MonthGridCell(
                    isoDate = fmt.format(cursor.time),
                    dayOfMonth = cellDay,
                    inCurrentMonth = cellMonth == month1Based
                )
            )
            cursor.add(Calendar.DAY_OF_MONTH, 1)
        }
        return result
    }

    /** Maps a local timestamp within [studyDateIso] to an hour bucket 0..23 (0 = 5 AM, 19 = midnight, 23 = 4 AM). */
    fun studyHourBucket(millis: Long, studyDateIso: String): Int {
        val start = studyDayStartMillis(studyDateIso)
        val elapsedHours = ((millis - start) / TimeUnit.HOURS.toMillis(1)).toInt()
        return elapsedHours.coerceIn(0, 23)
    }

    /** Returns the Monday ISO date ("yyyy-MM-dd") for the calendar week containing [isoDate]. */
    fun weekStartIso(isoDate: String): String {
        val cal = parseToNoonCalendar(isoDate)
        val dow = cal.get(Calendar.DAY_OF_WEEK)
        val offsetToMonday = if (dow == Calendar.SUNDAY) -6 else Calendar.MONDAY - dow
        cal.add(Calendar.DAY_OF_YEAR, offsetToMonday)
        return SimpleDateFormat(ISO_PATTERN, Locale.US).format(cal.time)
    }

    /** Returns the 7 ISO dates [Mon, Tue, Wed, Thu, Fri, Sat, Sun] starting from [weekStartMondayIso]. */
    fun weekDaysIso(weekStartMondayIso: String): List<String> {
        return (0..6).map { offset -> plusDays(weekStartMondayIso, offset) }
    }

    /** Formats a Mon–Sun range cleanly, e.g., "Dec 14 – Dec 20" or "Dec 29 – Jan 4". */
    fun formatWeekRangeLabel(weekStartMondayIso: String): String {
        val startCal = parseToNoonCalendar(weekStartMondayIso)
        val endIso = plusDays(weekStartMondayIso, 6)
        val endCal = parseToNoonCalendar(endIso)
        val fmt = SimpleDateFormat("MMM d", Locale.getDefault())
        return "${fmt.format(startCal.time)} – ${fmt.format(endCal.time)}"
    }

    /** Compact live session duration pill text: "04:12" under 1h, "1:04:12" at 1h+. */
    fun formatLiveSessionPill(totalSeconds: Long): String {
        val safe = max(0L, totalSeconds)
        val hours = safe / 3600L
        val minutes = (safe % 3600L) / 60L
        val seconds = safe % 60L
        return if (hours > 0L) {
            String.format(Locale.US, "%d:%02d:%02d", hours, minutes, seconds)
        } else {
            String.format(Locale.US, "%02d:%02d", minutes, seconds)
        }
    }
}

