package com.helm.launcher.system

import android.content.Context
import android.util.Log
import androidx.core.content.edit
import com.helm.launcher.data.ConfigStore
import com.helm.launcher.data.Drive
import com.helm.launcher.data.Place
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json
import java.io.File
import java.io.FileOutputStream

/** A drive that isn't over yet. Kept on disk too, because switching off the engine cuts the power without a warning. */
@Serializable
data class OpenDrive(
    val start: Long, val fromLat: Double, val fromLon: Double, val meters: Double = 0.0, val movingMs: Long = 0L, val maxMps: Float = 0f,
    /** Where the car was last known to be, as opposed to the driver walking off with the tablet. */
    val lat: Double, val lon: Double,
    val drivenAt: Long, val fixAt: Long, val fixLat: Double, val fixLon: Double, val fixMps: Float = 0f,
)

/** Tells where one drive ends and the next begins, from nothing but speed and position. */
class DriveWatch(open: OpenDrive? = null) {
    var open: OpenDrive? = open
        private set
    private var quick = 0

    /** Returns a drive when this fix shows that it is over. */
    fun fix(mps: Float, lat: Double, lon: Double, now: Long): Drive? {
        val ended = check(now)
        val o = open
        if (o == null) {
            // Three in a row, so one wild fix indoors doesn't start a drive.
            quick = if (mps >= START) quick + 1 else 0
            if (quick >= 3) { quick = 0; open = OpenDrive(now, lat, lon, lat = lat, lon = lon, drivenAt = now, fixAt = now, fixLat = lat, fixLon = lon, fixMps = mps, maxMps = mps) }
            return ended
        }
        val dt = now - o.fixAt
        // The unit's clock was corrected in the middle of the drive.
        if (dt < 0) { open = o.copy(fixAt = now, drivenAt = now, start = now - o.movingMs); return ended }
        val driving = mps >= DRIVING
        // The last metres into a parking space are slow, and still the car. What comes after that is somebody walking.
        val car = driving || now - o.drivenAt <= CREEP
        val gone = if (!car) 0.0 else if (dt <= 10_000) (mps + o.fixMps) / 2.0 * (dt / 1000.0) else metersBetween(o.fixLat, o.fixLon, lat, lon)
        open = o.copy(
            meters = o.meters + gone, movingMs = o.movingMs + if (car && (mps > 0f || o.fixMps > 0f)) dt else 0L, maxMps = maxOf(o.maxMps, mps),
            lat = if (car) lat else o.lat, lon = if (car) lon else o.lon,
            drivenAt = if (driving) now else o.drivenAt, fixAt = now, fixLat = lat, fixLon = lon, fixMps = mps,
        )
        return ended
    }

    /** Call now and then: a parked car stops sending news. */
    fun check(now: Long): Drive? {
        val o = open ?: return null
        if (now - o.drivenAt < OVER) return null
        open = null
        if (o.meters < SHORTEST) return null
        return Drive(o.start, o.drivenAt, o.meters, o.movingMs, o.maxMps, o.fromLat, o.fromLon, o.lat, o.lon)
    }

    companion object {
        private const val START = 4f
        private const val DRIVING = 2.8f
        private const val CREEP = 40_000L
        /** Longer than a red light, shorter than a stop at the shops. */
        const val OVER = 4 * 60_000L
        private const val SHORTEST = 300.0

        /** A long jam or a quick stop is still the same drive when it carries on from the same spot. */
        fun join(all: List<Drive>, d: Drive): List<Drive> {
            val last = all.lastOrNull()
            return if (last != null && d.start - last.end in 0..12 * 60_000L && metersBetween(last.toLat, last.toLon, d.fromLat, d.fromLon) < 250)
                all.dropLast(1) + last.copy(end = d.end, meters = last.meters + d.meters, movingMs = last.movingMs + d.movingMs, maxMps = maxOf(last.maxMps, d.maxMps), toLat = d.toLat, toLon = d.toLon)
            else all + d
        }
    }
}

/** Every drive, oldest first, and where the car was left after the last one. Kept on the unit only. */
class TripLog(context: Context, private val scope: CoroutineScope, private val drive: DriveRepo, private val store: ConfigStore) {
    private val file = File(context.filesDir, "trips.json")
    private val prefs = context.getSharedPreferences("journey", Context.MODE_PRIVATE)
    private val json = Json { ignoreUnknownKeys = true }
    private val list = ListSerializer(Drive.serializer())
    private val writing = Mutex()
    private var kept = 0L

    private val _drives = MutableStateFlow(runCatching { json.decodeFromString(list, file.readText()) }.getOrDefault(emptyList()))
    val drives: StateFlow<List<Drive>> = _drives.asStateFlow()

    private val _driving = MutableStateFlow<OpenDrive?>(null)
    /** The drive going on now, up to a quarter of a minute old. */
    val driving: StateFlow<OpenDrive?> = _driving.asStateFlow()

    private val watch = DriveWatch(prefs.getString(OPEN, null)?.let { runCatching { json.decodeFromString(OpenDrive.serializer(), it) }.getOrNull() })

    init {
        scope.launch {
            drive.state.collect { d ->
                val mps = d.speedMps
                val now = System.currentTimeMillis()
                if (mps != null && d.lat != null && d.lon != null) ended(watch.fix(mps, d.lat, d.lon, now))
                if (watch.open != null && now - kept > 15_000 || watch.open == null && kept != 0L) keep(now)
            }
        }
        scope.launch { while (true) { if (watch.open != null) { ended(watch.check(System.currentTimeMillis())); if (watch.open == null) keep(0L) }; delay(20_000) } }
    }

    private fun keep(now: Long) {
        kept = if (watch.open == null) 0L else now
        _driving.value = watch.open
        prefs.edit { putString(OPEN, watch.open?.let { json.encodeToString(OpenDrive.serializer(), it) }) }
    }

    private fun ended(d: Drive?) {
        if (d == null) return
        if (store.config.value.keepTrips) { _drives.value = DriveWatch.join(_drives.value, d).takeLast(KEEP); save() }
        if (store.config.value.autoPark) store.update { c ->
            val old = c.parked
            // Someone who was taken to their parked car hasn't moved it.
            if (old?.lat != null && old.lon != null && old.savedAt > d.start - 60_000 && metersBetween(old.lat, old.lon, d.toLat, d.toLon) < 100) c
            else c.copy(parked = Place("Parked car", lat = d.toLat, lon = d.toLon, savedAt = d.end))
        }
    }

    /** For sums that should include the drive going on now. */
    fun all(): List<Drive> = _drives.value + listOfNotNull(_driving.value?.let { Drive(it.start, it.fixAt, it.meters, it.movingMs, it.maxMps, it.fromLat, it.fromLon, it.lat, it.lon) })

    /** True once a day, so the reminder doesn't greet the driver at every stop. */
    fun remindOnce(now: Long): Boolean {
        if (now - prefs.getLong(REMINDED, 0L) < 20 * 3_600_000L) return false
        prefs.edit { putLong(REMINDED, now) }
        return true
    }

    fun replace(all: List<Drive>) { _drives.value = all.sortedBy { it.start }.takeLast(KEEP); save() }
    fun clear() { _drives.value = emptyList(); save() }

    private fun save() {
        scope.launch(Dispatchers.IO) {
            writing.withLock {
                runCatching {
                    val next = File("${file.path}.new")
                    FileOutputStream(next).use { it.write(json.encodeToString(list, _drives.value).toByteArray()); it.fd.sync() }
                    if (!next.renameTo(file)) { file.delete(); next.renameTo(file) }
                }.onFailure { Log.w("Dashscape", "Could not save the trips", it) }
            }
        }
    }

    private companion object { const val KEEP = 1000; const val OPEN = "open"; const val REMINDED = "reminded" }
}
