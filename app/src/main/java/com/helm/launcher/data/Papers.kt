package com.helm.launcher.data

import kotlinx.serialization.Serializable
import java.util.Calendar
import java.util.GregorianCalendar

@Serializable
enum class PaperKind(val title: String) { Insurance("Insurance"), Puc("PUC certificate"), Licence("Driving licence"), Registration("Registration (RC)") }

/** [until] is the last good day, written like 20270305, so no time zone can move it. */
@Serializable
data class Paper(val kind: PaperKind, val until: Int)

/** What was on the FASTag when somebody last looked. */
@Serializable
data class Tag(val balance: Double, val at: Long, val low: Int = 300) { val isLow: Boolean get() = balance < low }

object Papers {
    /** Null when there is no such day. A year may be typed with two digits. */
    fun day(d: String, m: String, y: String): Int? {
        val year = y.trim().toIntOrNull()?.let { if (it < 100) 2000 + it else it } ?: return null
        if (year !in 2000..2100) return null
        val c = GregorianCalendar().apply { isLenient = false; clear() }
        return runCatching {
            c.set(year, m.trim().toInt() - 1, d.trim().toInt())
            c.timeInMillis
            year * 10_000 + m.trim().toInt() * 100 + d.trim().toInt()
        }.getOrNull()
    }

    fun millis(day: Int): Long = GregorianCalendar(day / 10_000, day / 100 % 100 - 1, day % 100).timeInMillis

    /** 0 on the last good day, below 0 once it has run out. */
    fun daysLeft(until: Int, now: Long): Int {
        val today = CarBook.startOfDay(now)
        // Rounded, because a day in which the clocks change isn't 24 hours long.
        return Math.round((millis(until) - today) / CarBook.DAY.toDouble()).toInt()
    }

    /** The driver is told once in each stage: a month, two weeks and a week ahead, then every day, and every week after it ran out. */
    fun stage(days: Int): Int = when {
        days > 30 -> 0
        days > 14 -> 1
        days > 7 -> 2
        days > 3 -> 3
        days >= 0 -> 7 - days
        else -> 8 + (-days - 1) / 7
    }

    fun say(p: Paper, now: Long): String = daysLeft(p.until, now).let { d ->
        when {
            d < 0 -> "${p.kind.title} has run out"
            d == 0 -> "${p.kind.title} runs out today"
            d == 1 -> "${p.kind.title} runs out tomorrow"
            else -> "${p.kind.title} runs out in $d days"
        }
    }

    /** The balance in a bank's message about the FASTag, or null when it is about something else. */
    fun balanceIn(text: String): Double? {
        val t = text.lowercase()
        if ("fastag" !in t && "fas tag" !in t) return null
        val m = Regex("(?:bal|balance)\\b[^0-9₹]{0,40}?(?:rs\\.?|inr|₹)?\\s*([0-9][0-9,]*(?:\\.[0-9]{1,2})?)").findAll(t).lastOrNull() ?: return null
        return m.groupValues[1].replace(",", "").toDoubleOrNull()?.takeIf { it < 1_000_000 }
    }
}
