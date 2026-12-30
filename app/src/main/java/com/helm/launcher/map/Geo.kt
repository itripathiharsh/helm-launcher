package com.helm.launcher.map

import android.util.Log
import java.net.HttpURLConnection
import java.net.URL
import kotlin.math.PI
import kotlin.math.atan
import kotlin.math.cos
import kotlin.math.ln
import kotlin.math.sinh
import kotlin.math.tan

data class LatLng(val lat: Double, val lon: Double)

/** Web Mercator with the whole world as a 0..1 square, which is how map tiles are cut. */
object Mercator {
    fun x(lon: Double) = (lon + 180.0) / 360.0
    fun y(lat: Double): Double {
        val r = Math.toRadians(lat.coerceIn(-85.05, 85.05))
        return (1.0 - ln(tan(r) + 1.0 / cos(r)) / PI) / 2.0
    }
    fun lon(x: Double) = x * 360.0 - 180.0
    fun lat(y: Double) = Math.toDegrees(atan(sinh(PI * (1.0 - 2.0 * y))))
}

internal object Http {
    /** Blocking; call it off the main thread. Null means "not available right now", whatever the reason. */
    fun get(url: String, limit: Int = 8_000_000): ByteArray? {
        val c = runCatching { URL(url).openConnection() as HttpURLConnection }.getOrNull() ?: return null
        return try {
            c.connectTimeout = 8000
            c.readTimeout = 12000
            c.setRequestProperty("User-Agent", "Dashscape-launcher/2.13 (Android)")
            if (c.responseCode != 200) null
            else c.inputStream.use { s -> s.readBytes().takeIf { it.size <= limit } }
        } catch (e: Exception) {
            Log.i("Dashscape", "Request failed: ${e.javaClass.simpleName}")
            null
        } finally { c.disconnect() }
    }
}
