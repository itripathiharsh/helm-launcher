package com.helm.launcher.data

import kotlinx.serialization.Serializable
import java.util.Calendar
import java.util.Currency
import java.util.Locale
import java.util.TimeZone

/** One finished drive. Times are wall clock, in milliseconds. */
@Serializable
data class Drive(
    val start: Long, val end: Long, val meters: Double, val movingMs: Long, val maxMps: Float,
    val fromLat: Double, val fromLon: Double, val toLat: Double, val toLon: Double,
)

/** One visit to the pump. [odo] is what the car's own counter said, when the driver typed it in. */
@Serializable
data class Fill(val at: Long, val cost: Double = 0.0, val litres: Double = 0.0, val odo: Int? = null, val full: Boolean = true)

/** What the car's counter showed at a moment. Drives after it are added on top. */
@Serializable
data class Odo(val km: Int, val at: Long)

@Serializable
data class Service(val everyKm: Int = 10_000, val everyMonths: Int = 12, val lastAt: Long = 0L, val lastKm: Int = 0) {
    val isSet: Boolean get() = lastAt > 0L
}

/** Sums over the trips and the fuel, kept apart from the screens so they can be checked. */
object CarBook {
    class Mileage(val kmPerLitre: Double, val costPerKm: Double)
    class Due(val km: Int, val at: Long) { fun soon(now: Long) = km < 500 || at - now < 14 * DAY }
    class Sum(val drives: Int, val meters: Double, val movingMs: Long)

    const val DAY = 86_400_000L

    fun metersSince(trips: List<Drive>, from: Long, until: Long = Long.MAX_VALUE) = trips.filter { it.end in (from + 1)..until }.sumOf { it.meters }

    fun odometer(odo: Odo?, trips: List<Drive>): Int? = odo?.let { it.km + (metersSince(trips, it.at) / 1000).toInt() }

    /**
     * From one full tank to the next, because only then is it known how much was burnt. The counter's own numbers are
     * used when both fills have one; otherwise the distance Dashscape measured.
     */
    fun mileage(fills: List<Fill>, trips: List<Drive>): List<Mileage> {
        val all = fills.sortedBy { it.at }
        val full = all.filter { it.full && it.litres > 0 }
        return full.zipWithNext().mapNotNull { (a, b) ->
            val between = all.filter { it.at > a.at && it.at <= b.at }
            val litres = between.sumOf { it.litres }
            val km = if (a.odo != null && b.odo != null) (b.odo - a.odo).toDouble() else metersSince(trips, a.at, b.at) / 1000
            // A tank that lasted no distance is a typing mistake or a drive Dashscape didn't see. So is a part fill without its litres.
            if (km < 20 || litres <= 0 || between.any { it.litres <= 0 } || km / litres !in 1.0..100.0) null else Mileage(km / litres, between.sumOf { it.cost } / km)
        }.asReversed()
    }

    fun due(s: Service, km: Int?): Due? = if (!s.isSet) null else Due(
        if (km == null) Int.MAX_VALUE else s.lastKm + s.everyKm - km,
        Calendar.getInstance().apply { timeInMillis = s.lastAt; add(Calendar.MONTH, s.everyMonths) }.timeInMillis,
    )

    fun sum(trips: List<Drive>, from: Long) = trips.filter { it.end >= from }.let { t -> Sum(t.size, t.sumOf { it.meters }, t.sumOf { it.movingMs }) }

    fun startOfDay(now: Long): Long = Calendar.getInstance().apply { timeInMillis = now; set(Calendar.HOUR_OF_DAY, 0); set(Calendar.MINUTE, 0); set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0) }.timeInMillis
    fun startOfMonth(now: Long): Long = Calendar.getInstance().apply { timeInMillis = startOfDay(now); set(Calendar.DAY_OF_MONTH, 1) }.timeInMillis

    /** Head units often run in American English wherever they are, so the clock's zone is asked first. */
    fun currency(zone: String = TimeZone.getDefault().id, locale: Locale = Locale.getDefault()): String =
        if (zone == "Asia/Kolkata" || zone == "Asia/Calcutta") "₹" else runCatching { Currency.getInstance(locale).getSymbol(locale) }.getOrDefault("")
}
