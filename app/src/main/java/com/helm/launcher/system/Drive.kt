package com.helm.launcher.system

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.os.Bundle
import android.os.Looper
import android.os.SystemClock
import androidx.core.content.edit
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

data class DriveState(
    val hasPermission: Boolean = false,
    /** Null until there is a fresh GPS fix, so the UI can say "searching" instead of showing a false zero. */
    val speedMps: Float? = null,
    val headingDeg: Float? = null,
    val altitudeM: Double? = null,
    val lat: Double? = null,
    val lon: Double? = null,
    /** GPS has been connected on this drive. A gap after that is a tunnel, not a car that is still indoors. */
    val gpsSeen: Boolean = false,
) {
    /** Nothing to put on a speedometer yet, so the space is better used for something else. */
    val beforeDrive: Boolean get() = hasPermission && speedMps == null && !gpsSeen
}

/**
 * GPS through the plain framework API: many head units ship without Google Play services.
 */
class DriveRepo(private val context: Context, private val scope: CoroutineScope) {
    private val manager = context.getSystemService(Context.LOCATION_SERVICE) as LocationManager
    private val prefs = context.getSharedPreferences("drive", Context.MODE_PRIVATE)

    private val _state = MutableStateFlow(
        DriveState(
            lat = prefs.getString("lat", null)?.toDoubleOrNull(),
            lon = prefs.getString("lon", null)?.toDoubleOrNull(),
        )
    )
    val state: StateFlow<DriveState> = _state.asStateFlow()

    private val meter = TripMeter(
        Trip(prefs.getFloat("trip_m", 0f).toDouble(), prefs.getLong("trip_ms", 0L), prefs.getFloat("trip_max", 0f), prefs.getLong("trip_start", 0L))
    )
    private val _trip = MutableStateFlow(meter.trip)
    val trip: StateFlow<Trip> = _trip.asStateFlow()

    private val holders = mutableSetOf<String>()
    private val _awake = MutableStateFlow(false)
    /** Dashscape is on the screen, or a drive is being recorded. */
    val awake: StateFlow<Boolean> = _awake.asStateFlow()
    private var watchdog: Job? = null
    private var lastFixAt = 0L
    private var lastSave = 0L
    private val filter = SpeedFilter()

    private val listener = Listener(::onFix)
    private val roughListener = Listener(::onRough)

    private class Listener(val on: (Location) -> Unit) : LocationListener {
        override fun onLocationChanged(l: Location) = on(l)
        // Required on Android 10 and older, where these have no default implementation.
        @Deprecated("Deprecated in Java") override fun onStatusChanged(provider: String?, status: Int, extras: Bundle?) = Unit
        override fun onProviderEnabled(provider: String) = Unit
        override fun onProviderDisabled(provider: String) = Unit
    }

    fun hasPermission() = context.checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED

    /** GPS runs while at least one holder (home screen, trip service) needs it. */
    @SuppressLint("MissingPermission")
    fun acquire(holder: String) {
        val granted = hasPermission()
        _state.value = _state.value.copy(hasPermission = granted)
        val first = holders.isEmpty()
        holders += holder
        _awake.value = true
        if (!granted || (!first && watchdog?.isActive == true)) return
        runCatching {
            if (LocationManager.GPS_PROVIDER in manager.allProviders) {
                manager.requestLocationUpdates(LocationManager.GPS_PROVIDER, 500L, 0f, listener, Looper.getMainLooper())
            }
        }
        // Satellites can take minutes, and never arrive in a garage. Wi-Fi and mobile masts still know the neighbourhood.
        runCatching {
            if (LocationManager.NETWORK_PROVIDER in manager.allProviders) {
                manager.requestLocationUpdates(LocationManager.NETWORK_PROVIDER, 10_000L, 0f, roughListener, Looper.getMainLooper())
            }
        }
        if (_state.value.lat == null) runCatching {
            manager.allProviders.mapNotNull { manager.getLastKnownLocation(it) }.maxByOrNull { it.elapsedRealtimeNanos }?.let(::onRough)
        }
        watchdog?.cancel()
        watchdog = scope.launch {
            while (isActive) {
                delay(1000)
                if (_state.value.gpsSeen && SystemClock.elapsedRealtime() - lastFixAt > 600_000) _state.value = _state.value.copy(gpsSeen = false)
                if (lastFixAt != 0L && SystemClock.elapsedRealtime() - lastFixAt > 5000 && _state.value.speedMps != null) {
                    filter.reset()
                    meter.pause()
                    _state.value = _state.value.copy(speedMps = null)
                }
            }
        }
    }

    fun release(holder: String) {
        holders -= holder
        if (holders.isNotEmpty()) return
        _awake.value = false
        runCatching { manager.removeUpdates(listener) }
        runCatching { manager.removeUpdates(roughListener) }
        watchdog?.cancel()
        watchdog = null
        meter.pause()
        // Whatever the speed was, it is not the speed any more when the user comes back.
        filter.reset()
        _state.value = _state.value.copy(speedMps = null)
        save()
    }

    fun resetTrip() {
        meter.reset(System.currentTimeMillis())
        _trip.value = meter.trip
        save()
    }

    /** Good enough for the map, search, a route and the weather. Speed stays empty, so nothing mistakes it for a live fix. */
    private fun onRough(l: Location) {
        if (l.hasAccuracy() && l.accuracy > 5000f) return
        // In a tunnel the last satellite fix is still the better guess for a while.
        if (lastFixAt != 0L && SystemClock.elapsedRealtime() - lastFixAt < 120_000) return
        _state.value = _state.value.copy(hasPermission = true, lat = l.latitude, lon = l.longitude)
    }

    private fun onFix(l: Location) {
        if (l.hasAccuracy() && l.accuracy > 60f) return onRough(l)
        val now = SystemClock.elapsedRealtime()
        lastFixAt = now
        val speed = filter.next(if (l.hasSpeed()) l.speed else null, l.latitude, l.longitude, now)
        meter.add(speed, now, System.currentTimeMillis())
        _state.value = DriveState(
            hasPermission = true,
            speedMps = speed,
            // GPS bearing is noise when the car is standing still, so hold the last real one.
            headingDeg = if (l.hasBearing() && speed > 1.5f) l.bearing else _state.value.headingDeg,
            altitudeM = if (l.hasAltitude()) l.altitude else _state.value.altitudeM,
            lat = l.latitude,
            lon = l.longitude,
            gpsSeen = true,
        )
        _trip.value = meter.trip
        if (now - lastSave > 15_000) save()
    }

    private fun save() {
        lastSave = SystemClock.elapsedRealtime()
        val t = meter.trip
        val s = _state.value
        prefs.edit {
            putFloat("trip_m", t.meters.toFloat()); putLong("trip_ms", t.movingMs); putFloat("trip_max", t.maxMps); putLong("trip_start", t.startedAt)
            putString("lat", s.lat?.toString()); putString("lon", s.lon?.toString())
        }
    }
}

/** Removes standstill jitter and fills in speed for receivers that don't report it. */
class SpeedFilter {
    private var lastLat = 0.0
    private var lastLon = 0.0
    private var lastAt = 0L

    fun reset() { lastAt = 0L }

    fun next(reported: Float?, lat: Double, lon: Double, atMs: Long): Float {
        val dt = (atMs - lastAt) / 1000f
        val derived = if (lastAt != 0L && dt in 0.2f..5f) (metersBetween(lastLat, lastLon, lat, lon) / dt).toFloat() else 0f
        lastLat = lat; lastLon = lon; lastAt = atMs
        val raw = reported ?: derived
        return if (raw.isNaN() || raw < 0.8f) 0f else raw.coerceAtMost(120f)
    }
}

data class Trip(val meters: Double = 0.0, val movingMs: Long = 0L, val maxMps: Float = 0f, val startedAt: Long = 0L) {
    val averageMps: Float get() = if (movingMs < 1000) 0f else (meters / (movingMs / 1000.0)).toFloat()
}

class TripMeter(initial: Trip = Trip()) {
    var trip: Trip = initial
        private set
    private var lastAt = NONE
    private var lastSpeed = 0f

    fun reset(wallClock: Long) { trip = Trip(startedAt = wallClock); lastAt = NONE }
    fun pause() { lastAt = NONE }

    fun add(speedMps: Float, atMs: Long, wallClock: Long) {
        val dt = atMs - lastAt
        if (lastAt != NONE && dt in 1..10_000 && (speedMps > 0f || lastSpeed > 0f)) {
            trip = trip.copy(
                meters = trip.meters + (speedMps + lastSpeed) / 2.0 * (dt / 1000.0),
                movingMs = trip.movingMs + dt,
                maxMps = maxOf(trip.maxMps, speedMps),
                startedAt = if (trip.startedAt == 0L) wallClock else trip.startedAt,
            )
        }
        lastAt = atMs
        lastSpeed = speedMps
    }

    private companion object { const val NONE = -1L }
}

fun metersBetween(lat1: Double, lon1: Double, lat2: Double, lon2: Double): Double {
    val r = 6_371_000.0
    val dLat = Math.toRadians(lat2 - lat1)
    val dLon = Math.toRadians(lon2 - lon1)
    val a = Math.sin(dLat / 2).let { it * it } + Math.cos(Math.toRadians(lat1)) * Math.cos(Math.toRadians(lat2)) * Math.sin(dLon / 2).let { it * it }
    return 2 * r * Math.asin(Math.sqrt(a.coerceIn(0.0, 1.0)))
}
