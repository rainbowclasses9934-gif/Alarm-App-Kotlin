package com.example.data

import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import kotlin.math.abs

object TimeUtils {

    private val hindiLocale = Locale("hi", "IN")

    fun formatTime(hour24: Int, minute: Int, use24Hour: Boolean): Pair<String, String> {
        return if (use24Hour) {
            String.format(Locale.US, "%02d:%02d", hour24, minute) to ""
        } else {
            val isPm = hour24 >= 12
            val hour12 = when {
                hour24 == 0 -> 12
                hour24 > 12 -> hour24 - 12
                else -> hour24
            }
            String.format(Locale.US, "%02d:%02d", hour12, minute) to if (isPm) "PM" else "AM"
        }
    }

    fun formatTimeInline(hour24: Int, minute: Int, use24Hour: Boolean): String {
        val (time, period) = formatTime(hour24, minute, use24Hour)
        return if (period.isEmpty()) time else "$time $period"
    }

    fun formatDateHindi(millis: Long): String {
        val sdf = SimpleDateFormat("EEE, d MMM yyyy", hindiLocale)
        return sdf.format(Date(millis))
    }

    fun formatUtcDateHindi(utcMidnightMillis: Long): String {
        val sdf = SimpleDateFormat("EEE, d MMM yyyy", hindiLocale).apply {
            timeZone = TimeZone.getTimeZone("UTC")
        }
        return sdf.format(Date(utcMidnightMillis))
    }

    fun formatShortDateHindi(millis: Long): String {
        val sdf = SimpleDateFormat("d MMM", hindiLocale)
        return sdf.format(Date(millis))
    }

    fun computeNextTriggerMillis(
        alarm: AlarmItem,
        nowMillis: Long = System.currentTimeMillis()
    ): Long {
        val now = Calendar.getInstance().apply { timeInMillis = nowMillis }

        // Specific date for one-time future alarm (Material 3 DatePicker emits UTC midnight)
        if (!alarm.isRepeating && alarm.specificDateMillis != null) {
            val utcCal = Calendar.getInstance(TimeZone.getTimeZone("UTC")).apply {
                timeInMillis = alarm.specificDateMillis
            }
            val target = Calendar.getInstance().apply {
                set(Calendar.YEAR, utcCal.get(Calendar.YEAR))
                set(Calendar.MONTH, utcCal.get(Calendar.MONTH))
                set(Calendar.DAY_OF_MONTH, utcCal.get(Calendar.DAY_OF_MONTH))
                set(Calendar.HOUR_OF_DAY, alarm.hour)
                set(Calendar.MINUTE, alarm.minute)
                set(Calendar.SECOND, 0)
                set(Calendar.MILLISECOND, 0)
            }
            if (target.timeInMillis > nowMillis) {
                return target.timeInMillis
            }
        }

        val candidate = Calendar.getInstance().apply {
            timeInMillis = nowMillis
            set(Calendar.HOUR_OF_DAY, alarm.hour)
            set(Calendar.MINUTE, alarm.minute)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }

        if (!alarm.isRepeating) {
            if (candidate.timeInMillis <= nowMillis) {
                candidate.add(Calendar.DAY_OF_YEAR, 1)
            }
            if (alarm.skipNextOccurrenceMillis > 0L && abs(candidate.timeInMillis - alarm.skipNextOccurrenceMillis) < 90_000L) {
                candidate.add(Calendar.DAY_OF_YEAR, 1)
            }
            return candidate.timeInMillis
        }

        // Repeating alarm: find next matching day
        for (offset in 0..14) {
            val check = Calendar.getInstance().apply {
                timeInMillis = nowMillis
                add(Calendar.DAY_OF_YEAR, offset)
                set(Calendar.HOUR_OF_DAY, alarm.hour)
                set(Calendar.MINUTE, alarm.minute)
                set(Calendar.SECOND, 0)
                set(Calendar.MILLISECOND, 0)
            }
            if (check.timeInMillis <= nowMillis) continue
            val repeatDay = RepeatDay.fromCalendarDay(check.get(Calendar.DAY_OF_WEEK))
            if (alarm.isDaySelected(repeatDay)) {
                val isSkipped = alarm.skipNextOccurrenceMillis > 0L &&
                    abs(check.timeInMillis - alarm.skipNextOccurrenceMillis) < 90_000L
                if (!isSkipped) {
                    return check.timeInMillis
                }
            }
        }

        if (candidate.timeInMillis <= nowMillis) {
            candidate.add(Calendar.DAY_OF_YEAR, 1)
        }
        return candidate.timeInMillis
    }

    fun formatCountdownHindi(targetMillis: Long, nowMillis: Long = System.currentTimeMillis()): String {
        val diff = (targetMillis - nowMillis).coerceAtLeast(0L)
        val totalMinutes = (diff / 60_000L) + if (diff % 60_000L > 0L) 1 else 0
        val days = totalMinutes / (24 * 60)
        val hours = (totalMinutes % (24 * 60)) / 60
        val minutes = totalMinutes % 60

        return buildString {
            when {
                totalMinutes <= 0L -> append("1 मिनट से भी कम में")
                days > 0 -> {
                    append("$days दिन")
                    if (hours > 0) append(" $hours घंटे")
                    if (minutes > 0 && days < 2) append(" $minutes मिनट")
                    append(" में")
                }
                hours > 0 -> {
                    append("$hours घंटे")
                    if (minutes > 0) append(" $minutes मिनट")
                    append(" में")
                }
                else -> append("$minutes मिनट में")
            }
        }
    }

    fun formatRepeatSummaryHindi(alarm: AlarmItem): String {
        if (!alarm.isRepeating) {
            val specific = alarm.specificDateMillis
            return if (specific != null && specific > System.currentTimeMillis() - 86_400_000L) {
                formatUtcDateHindi(specific)
            } else {
                "केवल एक बार"
            }
        }
        return when (alarm.repeatDaysMask) {
            RepeatDay.EVERYDAY_MASK -> "हर दिन"
            RepeatDay.WEEKDAYS_MASK -> "सोम – शुक्र"
            RepeatDay.WEEKENDS_MASK -> "शनि – रवि"
            else -> RepeatDay.entries
                .filter { alarm.isDaySelected(it) }
                .joinToString(", ") { it.shortHi }
        }
    }

    fun formatZoneTime(zoneId: String, use24Hour: Boolean, nowMillis: Long = System.currentTimeMillis()): Triple<String, String, String> {
        val tz = TimeZone.getTimeZone(zoneId)
        val localTz = TimeZone.getDefault()
        val cal = Calendar.getInstance(tz).apply { timeInMillis = nowMillis }
        val timeStr = formatTimeInline(cal.get(Calendar.HOUR_OF_DAY), cal.get(Calendar.MINUTE), use24Hour)
        val dateStr = SimpleDateFormat("EEE, d MMM", hindiLocale).apply { timeZone = tz }.format(Date(nowMillis))
        val diffMinutes = (tz.getOffset(nowMillis) - localTz.getOffset(nowMillis)) / 60_000
        val diffStr = when {
            diffMinutes == 0 -> "स्थानीय समय"
            else -> {
                val sign = if (diffMinutes > 0) "+" else "-"
                val absM = abs(diffMinutes)
                val h = absM / 60
                val m = absM % 60
                if (m == 0) "$sign$h घंटे" else "$sign$h:${String.format(Locale.US, "%02d", m)} घंटे"
            }
        }
        return Triple(timeStr, dateStr, diffStr)
    }

    /** Calculates recommended bedtimes based on 90-min sleep cycles + 14 min to fall asleep. */
    fun calculateBedtimesForWake(wakeHour: Int, wakeMinute: Int): List<Pair<Int, Int>> {
        val results = mutableListOf<Pair<Int, Int>>()
        // 6 cycles (9h), 5 cycles (7.5h), 4 cycles (6h), 3 cycles (4.5h)
        for (cycles in listOf(6, 5, 4, 3)) {
            val totalMinutes = cycles * 90 + 14
            val cal = Calendar.getInstance().apply {
                set(Calendar.HOUR_OF_DAY, wakeHour)
                set(Calendar.MINUTE, wakeMinute)
                add(Calendar.MINUTE, -totalMinutes)
            }
            results.add(cal.get(Calendar.HOUR_OF_DAY) to cal.get(Calendar.MINUTE))
        }
        return results
    }

    fun formatDurationMs(ms: Long, showMillis: Boolean = false): String {
        val clamped = ms.coerceAtLeast(0L)
        val totalSeconds = clamped / 1000L
        val hours = totalSeconds / 3600L
        val minutes = (totalSeconds % 3600L) / 60L
        val seconds = totalSeconds % 60L
        val hundredths = (clamped % 1000L) / 10L
        return if (showMillis) {
            if (hours > 0) {
                String.format(Locale.US, "%02d:%02d:%02d.%02d", hours, minutes, seconds, hundredths)
            } else {
                String.format(Locale.US, "%02d:%02d.%02d", minutes, seconds, hundredths)
            }
        } else {
            if (hours > 0) {
                String.format(Locale.US, "%02d:%02d:%02d", hours, minutes, seconds)
            } else {
                String.format(Locale.US, "%02d:%02d", minutes, seconds)
            }
        }
    }
}
