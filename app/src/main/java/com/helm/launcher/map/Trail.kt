package com.helm.launcher.map

import com.helm.launcher.data.Place
import com.helm.launcher.data.SpeedUnit
import com.helm.launcher.system.DriveState
import com.helm.launcher.system.NextTurn
import com.helm.launcher.system.metersBetween
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlin.math.abs

/** A line to look at while another app does the guiding. */
class Track(val route: Route, val done: Double)

/**
 * Google Maps and the others hand over their turns but not their road. So Dashscape looks for the way to the same place itself and
 * draws the one that is as long as theirs. The turns still come from the other app; when no way fits, there is no line.
 */
class Trail(private val scope: CoroutineScope, private val drive: StateFlow<DriveState>, private val turn: StateFlow<NextTurn?>, private val dest: () -> Place?, private val avoidTolls: () -> Boolean) {
    private val _track = MutableStateFlow<Track?>(null)
    val track: StateFlow<Track?> = _track.asStateFlow()
    private var guide: Guide? = null
    private var to: Place? = null
    private var job: Job? = null
    private var lastAsk = 0L
    private var wait = FIRST
    private var doubts = 0

    init {
        scope.launch { turn.collect { check(it); look() } }
        scope.launch { drive.collect { moved(it); look() } }
    }

    private fun clear() { job?.cancel(); job = null; guide = null; to = null; lastAsk = 0L; wait = FIRST; doubts = 0; _track.value = null }

    /** Twice in a row, because the two apps never notice a corner in the same second. */
    private fun check(t: NextTurn?) {
        val g = guide ?: return
        doubts = if (t == null || agrees(g.route, g.progress.done, t.headline, t.detail)) 0 else doubts + 1
        if (doubts >= 2) { doubts = 0; guide = null; _track.value = null; lastAsk = System.currentTimeMillis() }
    }

    private fun look() {
        val t = turn.value
        val place = dest()
        if (t == null || place == null) { if (to != null) clear(); return }
        if (to != null && to != place) clear()
        val d = drive.value
        if (d.lat == null || d.lon == null || job?.isActive == true) return
        if (guide?.lost == false) return
        if (System.currentTimeMillis() - lastAsk < wait) return
        to = place
        lastAsk = System.currentTimeMillis()
        val here = LatLng(d.lat, d.lon)
        job = scope.launch {
            val toward = compass(t.detail) ?: compass(t.headline)
            val end = if (place.lat != null && place.lon != null) place else Search.find(place.query, here)?.firstOrNull()?.place?.let { place.copy(lat = it.lat, lon = it.lon) }
            val ways = end?.let { Router.find(here, toward ?: d.headingDeg.takeIf { (d.speedMps ?: 0f) > 2f }, it, avoidTolls = avoidTolls()).routes }.orEmpty()
            val best = closest(ways.filter { w -> (toward == null || leaves(w, toward)) && !loops(w) && turn.value?.let { agrees(w, 0.0, it.headline, it.detail) } != false }, turn.value?.let { metersIn(it.summary) })
            // A server that is down, or a way that doesn't fit, is not asked for every few seconds.
            wait = if (best == null) (wait * 2).coerceAtMost(180_000L) else FIRST
            guide = best?.let { Guide(it) }
            _track.value = best?.let { Track(it, 0.0) }
        }
    }

    private fun moved(d: DriveState) {
        val g = guide ?: return
        if (d.lat == null || d.lon == null || g.arrived) return
        g.update(d.lat, d.lon, d.speedMps ?: 0f, SpeedUnit.Kmh)
        // Off the line the driver is following the other app, so an old line would only be in the way.
        _track.value = if (g.lost) null else Track(g.route, g.progress.done)
    }

    companion object {
        private const val FIRST = 12_000L

        /** How far is left according to the other app, from words such as "36 min · 30 km · 15:05 ETA". */
        fun metersIn(summary: String): Double? {
            val m = Regex("""(\d+(?:[.,]\d+)*)[\s\u00A0\u202F]*(km|mi|m|ft|किमी|कि\.मी\.|मी)(?![\p{L}\p{M}])""").find(summary) ?: return null
            val raw = m.groupValues[1]
            val n = (if (Regex("""\d{1,3}([.,]\d{3})+""").matches(raw)) raw.filter(Char::isDigit) else raw.replace(',', '.')).toDoubleOrNull() ?: return null
            return n * when (m.groupValues[2]) { "mi" -> 1609.344; "m", "मी" -> 1.0; "ft" -> 0.3048; else -> 1000.0 }
        }

        /** The way to set off, from words such as "Head southwest on MG Road". Only there: "Turn left onto North Avenue" says nothing about it. */
        fun compass(words: String): Float? {
            val w = words.trim().lowercase()
            fun at(n: String, s: String, e: String, o: String) = when {
                n in w && e in w -> 45f; s in w && e in w -> 135f; s in w && o in w -> 225f; n in w && o in w -> 315f
                n in w -> 0f; e in w -> 90f; s in w -> 180f; o in w -> 270f
                else -> null
            }
            Regex("^head (north|south)?-?(east|west)?\\b").find(w)?.let { m -> val (a, b) = m.destructured; if (a.isEmpty() && b.isEmpty()) return null; return when (a + b) { "north" -> 0f; "northeast" -> 45f; "east" -> 90f; "southeast" -> 135f; "south" -> 180f; "southwest" -> 225f; "west" -> 270f; else -> 315f } }
            return if ("की ओर" in w || "दिशा" in w) at("उत्तर", "दक्षिण", "पूर्व", "पश्चिम") else null
        }

        /** Whether a way sets off in that direction. A line that goes the other way than the turn is worse than none. */
        fun leaves(way: Route, toward: Float): Boolean {
            val a = way.pointAt(0.0); val b = way.pointAt(minOf(40.0, way.meters))
            val h = Math.toDegrees(kotlin.math.atan2(Mercator.x(b.lon) - Mercator.x(a.lon), Mercator.y(a.lat) - Mercator.y(b.lat)))
            return abs((h - toward + 540).mod(360.0) - 180) <= 70
        }

        /** Whether a way comes back to where it began, which is what asking for a direction gives when no real way goes there. */
        fun loops(way: Route): Boolean {
            val a = way.pointAt(0.0)
            return generateSequence(150.0) { it + 15 }.takeWhile { it < minOf(1500.0, way.meters - 100) }.any { m -> way.pointAt(m).let { metersBetween(a.lat, a.lon, it.lat, it.lon) } < 45 }
        }

        /** Whether the way bends to the side the other app names, about where it says. True when its words name no clear corner. */
        fun agrees(way: Route, done: Double, headline: String, detail: String): Boolean {
            val w = detail.lowercase()
            val side = when {
                Regex("^turn left\\b").containsMatchIn(w) || Regex("^(बाएं|बाएँ) मुड़").containsMatchIn(w) -> -1
                Regex("^turn right\\b").containsMatchIn(w) || Regex("^(दाएं|दाएँ) मुड़").containsMatchIn(w) -> 1
                else -> return true
            }
            val d = metersIn(headline)?.takeIf { it <= 2_000 } ?: return true
            var m = (done + d * 0.75 - 40).coerceAtLeast(0.0)
            val end = minOf(done + d * 1.25 + 50, way.meters - 30)
            if (m > end) return true
            while (m <= end) {
                val bend = (way.pointAt(m + 25).heading - way.pointAt((m - 25).coerceAtLeast(0.0)).heading + 540f).mod(360f) - 180f
                if (bend * side >= 30f && abs(bend) < 170f) return true
                m += 8
            }
            return false
        }

        /** The way whose length fits what the other app says; the best one when it says nothing. */
        fun closest(ways: List<Route>, meters: Double?): Route? {
            if (meters == null) return ways.firstOrNull()
            return ways.minByOrNull { abs(it.meters - meters) }?.takeIf { abs(it.meters - meters) <= maxOf(meters * 0.15, 700.0) }
        }
    }
}
