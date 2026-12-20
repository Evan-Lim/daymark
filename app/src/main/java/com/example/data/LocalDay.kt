package com.example.data

import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.concurrent.TimeUnit
import kotlin.math.roundToInt

/**
 * Calendar-safe local date utility compatible with minSdk 24 without Java 8 time desugaring.
 * Stores dates as unambiguous ISO local date strings ("yyyy-MM-dd").
 */
object LocalDay {
    private const val ISO_PATTERN = "yyyy-MM-dd"

    fun today(nowMillis: Long = System.currentTimeMillis()): String = fromMillis(nowMillis)

    fun fromMillis(millis: Long): String {
        val formatter = SimpleDateFormat(ISO_PATTERN, Locale.US)
        return formatter.format(Date(millis))
    }

    fun parseToNoonCalendar(isoDate: String): Calendar {
        val parts = isoDate.split("-")
        val year = parts.getOrNull(0)?.toIntOrNull() ?: 2026
        val month = (parts.getOrNull(1)?.toIntOrNull() ?: 1) - 1
        val day = parts.getOrNull(2)?.toIntOrNull() ?: 1
        return Calendar.getInstance().apply {
            set(Calendar.YEAR, year)
            set(Calendar.MONTH, month)
            set(Calendar.DAY_OF_MONTH, day)
            set(Calendar.HOUR_OF_DAY, 12)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
    }

    fun daysBetween(startIso: String, endIso: String): Int {
        val start = parseToNoonCalendar(startIso).timeInMillis
        val end = parseToNoonCalendar(endIso).timeInMillis
        val diffMillis = end - start
        return (diffMillis.toDouble() / TimeUnit.DAYS.toMillis(1).toDouble()).roundToInt()
    }

    fun isOverdue(dueDateIso: String, todayIso: String = today()): Boolean {
        return dueDateIso < todayIso
    }

    fun formatHeaderDate(isoDate: String): String {
        val cal = parseToNoonCalendar(isoDate)
        return SimpleDateFormat("EEEE, MMM d", Locale.getDefault()).format(cal.time)
    }

    fun formatWidgetDate(isoDate: String): String {
        val cal = parseToNoonCalendar(isoDate)
        return SimpleDateFormat("EEE, MMM d", Locale.getDefault()).format(cal.time)
    }

    fun formatHistoryDate(isoDate: String, todayIso: String = today()): String {
        val delta = daysBetween(isoDate, todayIso)
        val formatted = SimpleDateFormat("EEE, MMM d", Locale.getDefault())
            .format(parseToNoonCalendar(isoDate).time)
        return when (delta) {
            0 -> "Today · $formatted"
            1 -> "Yesterday · $formatted"
            else -> formatted
        }
    }

    fun formatOverdueLabel(dueDateIso: String, todayIso: String = today()): String {
        val days = daysBetween(dueDateIso, todayIso)
        return when {
            days <= 1 -> "Yesterday"
            else -> "$days days overdue"
        }
    }

    fun formatTime(hour: Int, minute: Int): String {
        val cal = Calendar.getInstance().apply {
            set(Calendar.HOUR_OF_DAY, hour)
            set(Calendar.MINUTE, minute)
        }
        return SimpleDateFormat("h:mm a", Locale.getDefault()).format(cal.time)
    }

    fun formatReminderTime(reminderMillis: Long, todayIso: String = today()): String {
        val reminderDay = fromMillis(reminderMillis)
        val timeFmt = SimpleDateFormat("h:mm a", Locale.getDefault())
        return if (reminderDay == todayIso) {
            timeFmt.format(Date(reminderMillis))
        } else {
            val dayFmt = SimpleDateFormat("MMM d, h:mm a", Locale.getDefault())
            dayFmt.format(Date(reminderMillis))
        }
    }

    /**
     * Computes a trigger timestamp for today at [hour]:[minute]. If that time has already passed
     * today, bumps forward to tomorrow at [hour]:[minute] so alarms always fire reliably.
     */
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
        val cal = Calendar.getInstance().apply {
            timeInMillis = nowMillis + TimeUnit.MINUTES.toMillis(minutes.toLong())
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
        return cal.timeInMillis
    }

    fun nextMidnightMillis(nowMillis: Long = System.currentTimeMillis()): Long {
        return Calendar.getInstance().apply {
            timeInMillis = nowMillis
            add(Calendar.DAY_OF_YEAR, 1)
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 5)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis
    }

    fun plusDays(isoDate: String, days: Int): String {
        val cal = parseToNoonCalendar(isoDate)
        cal.add(Calendar.DAY_OF_YEAR, days)
        return fromMillis(cal.timeInMillis)
    }
}
