package com.example.data.security

import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

object DateUtils {
    private val monthFormat = SimpleDateFormat("yyyy-MM", Locale.US)
    private val dateFormat = SimpleDateFormat("yyyy-MM-dd", Locale.US)
    private val timeFormat = SimpleDateFormat("hh:mm a", Locale.US)
    private val dateTimeFormat = SimpleDateFormat("dd MMM, hh:mm a", Locale.US)

    fun currentMonth(): String = monthFormat.format(Date())

    fun todayIso(): String = dateFormat.format(Date())

    fun dayOfMonth(): Int = Calendar.getInstance().get(Calendar.DAY_OF_MONTH)

    fun defaultDueDateForMonth(month: String): String {
        return "$month-05"
    }

    fun shiftMonth(month: String, deltaMonths: Int): String {
        val parsed = runCatching { monthFormat.parse(month) }.getOrNull() ?: Date()
        val cal = Calendar.getInstance().apply {
            time = parsed
            add(Calendar.MONTH, deltaMonths)
        }
        return monthFormat.format(cal.time)
    }

    fun formatMonthDisplay(month: String, isBengali: Boolean): String {
        val parts = month.split("-")
        if (parts.size != 2) return month
        val year = parts[0]
        val m = parts[1].toIntOrNull() ?: return month
        val enMonths = listOf(
            "January", "February", "March", "April", "May", "June",
            "July", "August", "September", "October", "November", "December"
        )
        val bnMonths = listOf(
            "জানুয়ারি", "ফেব্রুয়ারি", "মার্চ", "এপ্রিল", "মে", "জুন",
            "জুলাই", "আগস্ট", "সেপ্টেম্বর", "অক্টোবর", "নভেম্বর", "ডিসেম্বর"
        )
        val label = if (m in 1..12) {
            if (isBengali) bnMonths[m - 1] else enMonths[m - 1]
        } else month
        return "$label $year"
    }

    fun formatTime(millis: Long): String = timeFormat.format(Date(millis))

    fun formatDateTime(millis: Long): String = dateTimeFormat.format(Date(millis))

    fun isPastDue(dueDateIso: String, todayIso: String = todayIso()): Boolean {
        return todayIso > dueDateIso
    }

    fun formatBdt(amount: Long): String {
        val negative = amount < 0
        val absVal = kotlin.math.abs(amount)
        val formatted = formatBangladeshiNumber(absVal)
        return if (negative) "-৳$formatted" else "৳$formatted"
    }

    private fun formatBangladeshiNumber(value: Long): String {
        val str = value.toString()
        if (str.length <= 3) return str
        val lastThree = str.takeLast(3)
        val rest = str.dropLast(3)
        val grouped = rest.reversed().chunked(2).joinToString(",").reversed()
        return "$grouped,$lastThree"
    }
}
