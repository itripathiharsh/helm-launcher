package com.helm.launcher.system

import java.util.Calendar
import java.util.TimeZone
import kotlin.math.asin
import kotlin.math.cos
import kotlin.math.sin

/** Solar position, accurate to well under a degree: plenty for day/night switching and scenery. */
object Sun {
    fun elevation(lat: Double, lon: Double, atMs: Long): Double {
        val d = atMs / 86_400_000.0 + 2440587.5 - 2451545.0
        val g = Math.toRadians((357.529 + 0.98560028 * d).mod(360.0))
        val q = (280.459 + 0.98564736 * d).mod(360.0)
        val l = Math.toRadians(q + 1.915 * sin(g) + 0.020 * sin(2 * g))
        val e = Math.toRadians(23.439 - 0.00000036 * d)
        val dec = asin(sin(e) * sin(l))
        val ra = Math.toDegrees(kotlin.math.atan2(cos(e) * sin(l), cos(l)))
        val gmst = (280.46061837 + 360.98564736629 * d).mod(360.0)
        val hour = Math.toRadians((gmst + lon - ra).mod(360.0))
        val la = Math.toRadians(lat)
        return Math.toDegrees(asin(sin(la) * sin(dec) + cos(la) * cos(dec) * cos(hour)))
    }

    /** With no position yet, falls back to the clock rather than guessing where the car is. */
    fun isDay(lat: Double?, lon: Double?, atMs: Long, zone: TimeZone = TimeZone.getDefault()): Boolean {
        if (lat != null && lon != null) return elevation(lat, lon, atMs) > -0.8
        val c = Calendar.getInstance(zone).apply { timeInMillis = atMs }
        return c.get(Calendar.HOUR_OF_DAY) * 60 + c.get(Calendar.MINUTE) in 390 until 1110
    }
}
