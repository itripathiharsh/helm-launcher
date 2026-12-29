package com.helm.launcher.system

import android.content.Context
import android.util.Log
import androidx.compose.runtime.Immutable
import androidx.core.content.edit
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.util.Locale

enum class Sky(val label: String) { Clear("Clear sky"), Partly("Partly cloudy"), Cloudy("Cloudy"), Fog("Fog"), Rain("Rain"), Snow("Snow"), Storm("Storm") }

@Immutable
data class HourAhead(val hour: Int, val tempC: Float, val sky: Sky, val rainChance: Int)

@Immutable
data class Weather(val tempC: Float, val feelsC: Float, val sky: Sky, val isDay: Boolean, val highC: Float, val lowC: Float, val hours: List<HourAhead>, val fetchedAt: Long)

/** Open-Meteo: free, no key, no account. Only a position rounded to about 1 km is sent, and only once the user turns weather on. */
class WeatherRepo(context: Context) {
    private val prefs = context.getSharedPreferences("weather", Context.MODE_PRIVATE)
    private val _weather = MutableStateFlow(runCatching { prefs.getString("json", null)?.let { parse(it, prefs.getLong("at", 0L)) } }.getOrNull())
    val weather: StateFlow<Weather?> = _weather.asStateFlow()
    private val lock = Mutex()
    private var lastTry = 0L

    suspend fun refresh(lat: Double, lon: Double, force: Boolean = false) {
        val now = System.currentTimeMillis()
        val age = now - (_weather.value?.fetchedAt ?: 0L)
        if (!force && (age in 0..30 * 60_000L || now - lastTry in 0..60_000L)) return
        if (!lock.tryLock()) return
        try {
            lastTry = now
            val text = withContext(Dispatchers.IO) { download(url(lat, lon)) } ?: return
            val parsed = runCatching { parse(text, now) }.getOrNull() ?: return
            _weather.value = parsed
            prefs.edit { putString("json", text); putLong("at", now) }
        } finally { lock.unlock() }
    }

    private fun download(url: String): String? {
        val c = runCatching { URL(url).openConnection() as HttpURLConnection }.getOrNull() ?: return null
        return try {
            c.connectTimeout = 8000
            c.readTimeout = 8000
            if (c.responseCode == 200) c.inputStream.bufferedReader().use { it.readText() } else null
        } catch (e: Exception) {
            Log.i("Dashscape", "Weather unavailable: ${e.javaClass.simpleName}")
            null
        } finally { c.disconnect() }
    }

    companion object {
        fun url(lat: Double, lon: Double) = String.format(
            Locale.ROOT,
            "https://api.open-meteo.com/v1/forecast?latitude=%.2f&longitude=%.2f&current=temperature_2m,apparent_temperature,is_day,weather_code" +
                "&hourly=temperature_2m,weather_code,precipitation_probability&daily=temperature_2m_max,temperature_2m_min&forecast_days=2&timezone=auto",
            lat, lon,
        )

        fun parse(text: String, at: Long): Weather {
            val o = JSONObject(text)
            val cur = o.getJSONObject("current")
            val hourly = o.getJSONObject("hourly")
            val times = hourly.getJSONArray("time")
            val nowKey = cur.getString("time").take(13)
            val from = (0 until times.length()).firstOrNull { times.getString(it).take(13) > nowKey } ?: times.length()
            val hours = (from until minOf(from + 6, times.length())).map { i ->
                HourAhead(
                    times.getString(i).substring(11, 13).toInt(),
                    hourly.getJSONArray("temperature_2m").getDouble(i).toFloat(),
                    sky(hourly.getJSONArray("weather_code").getInt(i)),
                    hourly.getJSONArray("precipitation_probability").optInt(i, 0),
                )
            }
            val daily = o.getJSONObject("daily")
            return Weather(
                cur.getDouble("temperature_2m").toFloat(), cur.getDouble("apparent_temperature").toFloat(), sky(cur.getInt("weather_code")),
                cur.getInt("is_day") == 1, daily.getJSONArray("temperature_2m_max").getDouble(0).toFloat(),
                daily.getJSONArray("temperature_2m_min").getDouble(0).toFloat(), hours, at,
            )
        }

        /** WMO weather codes. */
        fun sky(code: Int): Sky = when (code) {
            0 -> Sky.Clear
            1, 2 -> Sky.Partly
            3 -> Sky.Cloudy
            45, 48 -> Sky.Fog
            71, 73, 75, 77, 85, 86 -> Sky.Snow
            95, 96, 99 -> Sky.Storm
            in 51..67, in 80..82 -> Sky.Rain
            else -> Sky.Cloudy
        }
    }
}
