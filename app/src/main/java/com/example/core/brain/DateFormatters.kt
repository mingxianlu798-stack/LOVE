package com.example.core.brain

import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

object DateFormatters {
    private val keyFormat = ThreadLocal.withInitial {
        SimpleDateFormat("yyyy-MM-dd", Locale.CHINA)
    }
    private val timeFormat = ThreadLocal.withInitial {
        SimpleDateFormat("HH:mm", Locale.CHINA)
    }
    private val monthDayFormat = ThreadLocal.withInitial {
        SimpleDateFormat("M月d日", Locale.CHINA)
    }

    fun todayKey(nowMillis: Long = System.currentTimeMillis()): String =
        keyFormat.get()!!.format(Date(nowMillis))

    fun currentHour(nowMillis: Long = System.currentTimeMillis()): Int {
        val cal = Calendar.getInstance()
        cal.timeInMillis = nowMillis
        return cal.get(Calendar.HOUR_OF_DAY)
    }

    fun formatClock(timestamp: Long): String =
        timeFormat.get()!!.format(Date(timestamp))

    fun formatMonthDay(dateKey: String): String {
        val parsed = parseDate(dateKey) ?: return dateKey
        return monthDayFormat.get()!!.format(parsed)
    }

    fun formatDayNumber(dateKey: String): String {
        val parts = dateKey.split("-")
        return parts.getOrNull(2)?.toIntOrNull()?.toString()?.padStart(2, '0') ?: dateKey
    }

    fun formatYearMonthChinese(dateKey: String): String {
        val parts = dateKey.split("-")
        if (parts.size < 2) return dateKey
        val year = parts[0]
        val month = parts[1].toIntOrNull() ?: return dateKey
        val monthName = when (month) {
            1 -> "一月"
            2 -> "二月"
            3 -> "三月"
            4 -> "四月"
            5 -> "五月"
            6 -> "六月"
            7 -> "七月"
            8 -> "八月"
            9 -> "九月"
            10 -> "十月"
            11 -> "十一月"
            12 -> "十二月"
            else -> "${month}月"
        }
        return "$year · $monthName"
    }

    fun formatWeekdayChinese(dateKey: String): String {
        val parsed = parseDate(dateKey) ?: return ""
        val cal = Calendar.getInstance()
        cal.time = parsed
        return when (cal.get(Calendar.DAY_OF_WEEK)) {
            Calendar.MONDAY -> "周一"
            Calendar.TUESDAY -> "周二"
            Calendar.WEDNESDAY -> "周三"
            Calendar.THURSDAY -> "周四"
            Calendar.FRIDAY -> "周五"
            Calendar.SATURDAY -> "周六"
            Calendar.SUNDAY -> "周日"
            else -> ""
        }
    }

    fun formatFriendlyDateHeader(dateKey: String, nowMillis: Long = System.currentTimeMillis()): String {
        val today = todayKey(nowMillis)
        if (dateKey == today) return "今天 · ${formatMonthDay(dateKey)}"
        val yesterday = todayKey(nowMillis - 24L * 60 * 60 * 1000)
        if (dateKey == yesterday) return "昨天 · ${formatMonthDay(dateKey)}"
        val weekday = formatWeekdayChinese(dateKey)
        return "${formatMonthDay(dateKey)} $weekday"
    }

    private fun parseDate(dateKey: String): Date? = try {
        keyFormat.get()!!.parse(dateKey)
    } catch (_: Exception) {
        null
    }
}
