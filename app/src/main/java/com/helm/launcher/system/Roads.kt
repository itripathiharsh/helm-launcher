package com.helm.launcher.system

import android.content.Context
import android.net.Uri
import android.util.Log
import com.helm.launcher.data.HelmConfig
import com.helm.launcher.map.Http
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File
import java.util.Locale
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.hypot
import kotlin.math.sin

/** What is known about the road under the car. Nothing is guessed: an unknown limit is null. */
data class Road(val limitKmh: Float? = null, val cameraM: Int? = null)

/** One road. [ahead] and [back] are its limits in km/h along and against the way it was drawn. */
class Way(val ahead: Float?, val back: Float?, val oneway: Boolean, val lat: DoubleArray, val lon: DoubleArray) {
    private val south = lat.min() - PAD
    private val north = lat.max() + PAD
    private val west = lon.min() - PAD
    private val east = lon.max() + PAD
    fun near(a: Double, o: Double) = a in south..north && o in west..east
    private companion object { const val PAD = 0.0005 }
}

class Cam(val lat: Double, val lon: Double)

class RoadCell(val ways: List<Way>, val cams: List<Cam>) {
    /** Small enough to keep for weeks: whole numbers, a road per line. */
    fun pack(): String = buildString {
        for (w in ways) {
            append("w ").append(w.ahead ?: "-").append(' ').append(w.back ?: "-").append(' ').append(if (w.oneway) 1 else 0)
            for (i in w.lat.indices) append(' ').append(Math.round(w.lat[i] * 1e5)).append(' ').append(Math.round(w.lon[i] * 1e5))
            append('\n')
        }
        for (c in cams) append("c ").append(Math.round(c.lat * 1e5)).append(' ').append(Math.round(c.lon * 1e5)).append('\n')
    }

    companion object {
        /** About five kilometres each way, which is also all the map server learns about where the car is. */
        const val SIZE = 0.05
        fun key(lat: Double, lon: Double) = floor(lat / SIZE).toInt() to floor(lon / SIZE).toInt()

        /** Roads with a limit, the ones right beside them so that they can be told apart, and the speed cameras. */
        fun url(key: Pair<Int, Int>): String {
            val s = key.first * SIZE
            val w = key.second * SIZE
            val box = String.format(Locale.ROOT, "%.4f,%.4f,%.4f,%.4f", s, w, s + SIZE, w + SIZE)
            val ask = "[out:json][timeout:15][bbox:$box];way[highway][maxspeed]->.m;" +
                "(.m;way(around.m:30)[highway~\"^(motorway|trunk|primary|secondary|tertiary|unclassified|residential)(_link)?$\"];);out tags geom qt;node[highway=speed_camera];out qt;"
            return "https://overpass-api.de/api/interpreter?data=" + Uri.encode(ask)
        }

        fun parse(text: String): RoadCell {
            val list = JSONObject(text).getJSONArray("elements")
            val ways = ArrayList<Way>()
            val cams = ArrayList<Cam>()
            for (i in 0 until list.length()) {
                val e = list.getJSONObject(i)
                val tags = e.optJSONObject("tags")
                if (e.optString("type") == "node") { cams += Cam(e.getDouble("lat"), e.getDouble("lon")); continue }
                val line = e.optJSONArray("geometry") ?: continue
                if (tags == null || line.length() < 2) continue
                val both = limit(tags.optString("maxspeed"))
                val oneway = tags.optString("oneway").let { it == "yes" || it == "1" || it == "-1" } || tags.optString("junction") == "roundabout" || tags.optString("highway") == "motorway"
                val turned = tags.optString("oneway") == "-1"
                val points = (0 until line.length()).map { line.getJSONObject(it) }.let { if (turned) it.reversed() else it }
                ways += Way(
                    limit(tags.optString("maxspeed:forward")) ?: both, limit(tags.optString("maxspeed:backward")) ?: both, oneway,
                    DoubleArray(points.size) { points[it].getDouble("lat") }, DoubleArray(points.size) { points[it].getDouble("lon") },
                )
            }
            return RoadCell(ways, cams)
        }

        /** "50" or "30 mph". Anything else, such as a typing mistake of 2030, counts as unknown. */
        fun limit(tag: String): Float? {
            val m = Regex("(\\d{1,3})(?: ?(mph|km/h|kmh))?").matchEntire(tag.trim()) ?: return null
            val v = m.groupValues[1].toInt()
            return (if (m.groupValues[2] == "mph") v * 1.609344f else v.toFloat()).takeIf { it in 5f..150f }
        }

        fun unpack(text: String): RoadCell {
            val ways = ArrayList<Way>()
            val cams = ArrayList<Cam>()
            for (l in text.lineSequence()) {
                val p = l.split(' ')
                if (p[0] == "c" && p.size == 3) cams += Cam(p[1].toLong() / 1e5, p[2].toLong() / 1e5)
                else if (p[0] == "w" && p.size >= 8) {
                    val n = (p.size - 4) / 2
                    ways += Way(p[1].toFloatOrNull(), p[2].toFloatOrNull(), p[3] == "1", DoubleArray(n) { p[4 + it * 2].toLong() / 1e5 }, DoubleArray(n) { p[5 + it * 2].toLong() / 1e5 })
                }
            }
            return RoadCell(ways, cams)
        }
    }
}

/** Decides which road the car is on. Says nothing rather than showing the limit of the road next to it. */
class RoadSense {
    private var way: Way? = null
    private var shown: Float? = null
    private var sureAt = 0L

    fun reset() { way = null; shown = null }

    fun limit(cells: List<RoadCell>, lat: Double, lon: Double, heading: Float?, mps: Float, now: Long): Float? {
        // Waiting at a light the compass is of no use, and the road is still the same one.
        if (mps < 2f || heading == null) { if (now - sureAt > 180_000) reset(); return shown }
        class Near(val way: Way, val limit: Float?, val score: Double)
        val near = ArrayList<Near>()
        val kx = 111_320.0 * cos(Math.toRadians(lat))
        for (c in cells) for (w in c.ways) {
            if (!w.near(lat, lon)) continue
            var best = Double.MAX_VALUE
            var along = true
            for (i in 0 until w.lat.lastIndex) {
                val ax = (w.lon[i] - lon) * kx
                val ay = (w.lat[i] - lat) * 111_320.0
                val dx = (w.lon[i + 1] - w.lon[i]) * kx
                val dy = (w.lat[i + 1] - w.lat[i]) * 111_320.0
                val long = dx * dx + dy * dy
                if (long == 0.0) continue
                val t = (-(ax * dx + ay * dy) / long).coerceIn(0.0, 1.0)
                val far = hypot(ax + t * dx, ay + t * dy)
                if (far > REACH) continue
                val off = turn(Math.toDegrees(Math.atan2(dx, dy)), heading.toDouble())
                val with = off <= 90
                val slant = if (with) off else 180 - off
                if (slant > SLANT || !with && w.oneway) continue
                val score = far + slant * 0.3
                if (score < best) { best = score; along = with }
            }
            if (best < Double.MAX_VALUE) near += Near(w, if (along) w.ahead else w.back, if (w === way) best - STAY else best)
        }
        val first = near.minByOrNull { it.score }
        val clear = first != null && near.none { it !== first && it.limit != first.limit && it.score < first.score + UNSURE }
        if (first != null && clear) { way = first.way; shown = first.limit; sureAt = now }
        // Where one road joins the next, both fit for a moment. The old answer holds that long and no longer.
        else if (now - sureAt > 5_000) reset()
        return shown
    }

    companion object {
        private const val REACH = 24.0
        private const val SLANT = 32.0
        private const val STAY = 6.0
        private const val UNSURE = 7.0

        fun turn(a: Double, b: Double): Double = abs(((a - b) % 360 + 540) % 360 - 180)

        /** The nearest camera on the road ahead, with the metres to it. */
        fun camera(cells: List<RoadCell>, lat: Double, lon: Double, heading: Float?, mps: Float): Pair<Cam, Double>? {
            if (heading == null || mps < 5f) return null
            val reach = (mps * 22.0).coerceIn(250.0, 700.0)
            val kx = 111_320.0 * cos(Math.toRadians(lat))
            return cells.asSequence().flatMap { it.cams }.mapNotNull { c ->
                val dx = (c.lon - lon) * kx
                val dy = (c.lat - lat) * 111_320.0
                val far = hypot(dx, dy)
                if (far > reach || far < 15) return@mapNotNull null
                val off = Math.toRadians(turn(Math.toDegrees(Math.atan2(dx, dy)), heading.toDouble()))
                if (cos(off) <= 0 || far * sin(off) > 22 + far * 0.07) null else c to far
            }.minByOrNull { it.second }
        }
    }
}

/** Fetches the speed limits around a moving car, a small area at a time, and keeps them for weeks. */
class Roads(context: Context, private val scope: CoroutineScope, private val config: StateFlow<HelmConfig>) {
    private val dir = File(context.cacheDir, "roads")
    private val sense = RoadSense()
    private val held = LinkedHashMap<Pair<Int, Int>, RoadCell>()
    private val busy = HashSet<Pair<Int, Int>>()
    private var quietUntil = 0L
    private var wait = 30_000L
    private val _road = MutableStateFlow(Road())
    val road: StateFlow<Road> = _road.asStateFlow()
    /** The camera that is ahead now, so that it is announced only once. */
    var camera: Cam? = null
        private set

    fun moved(d: DriveState, now: Long) {
        val c = config.value
        val mps = d.speedMps
        if (!c.roadLimits && !c.cameras || d.lat == null || d.lon == null) return none()
        if (mps == null) { camera = null; _road.value = _road.value.copy(cameraM = null); return }
        val here = RoadCell.key(d.lat, d.lon)
        // Asked for only while driving, a minute before it is needed.
        val soon = d.headingDeg?.let { h -> val r = Math.toRadians(h.toDouble()); RoadCell.key(d.lat + cos(r) * 0.012, d.lon + sin(r) * 0.012 / cos(Math.toRadians(d.lat))) } ?: here
        for (k in setOf(here, soon)) if (k !in held && k !in busy && (mps > 3f || file(k).exists())) load(k, now)
        val cells = listOfNotNull(held[here], held[soon].takeIf { soon != here })
        val limit = if (c.roadLimits) sense.limit(cells, d.lat, d.lon, d.headingDeg, mps, now) else null
        val cam = if (c.cameras) RoadSense.camera(cells, d.lat, d.lon, d.headingDeg, mps) else null
        camera = cam?.first
        _road.value = Road(limit, cam?.second?.let { (Math.round(it / 50) * 50).toInt().coerceAtLeast(50) })
    }

    private fun none() { if (_road.value != Road()) { sense.reset(); camera = null; _road.value = Road() } }

    private fun file(k: Pair<Int, Int>) = File(dir, "${k.first}_${k.second}.txt")

    private fun load(k: Pair<Int, Int>, now: Long) {
        busy += k
        scope.launch {
            val cell = withContext(Dispatchers.IO) {
                val f = file(k)
                val kept = runCatching { RoadCell.unpack(f.readText()) }.getOrNull()
                if (kept != null && now - f.lastModified() < KEEP || now < quietUntil || !config.value.mapOnline) return@withContext kept
                val fresh = Http.get(RoadCell.url(k), 6_000_000)?.let { b -> runCatching { RoadCell.parse(b.decodeToString()) }.getOrNull() }
                if (fresh == null) { quietUntil = System.currentTimeMillis() + wait; wait = (wait * 2).coerceAtMost(900_000L); return@withContext kept }
                wait = 30_000L
                runCatching {
                    dir.mkdirs(); f.writeText(fresh.pack())
                    dir.listFiles()?.takeIf { it.size > MOST }?.sortedBy { it.lastModified() }?.take(50)?.forEach(File::delete)
                }.onFailure { Log.w("Dashscape", "Could not keep the speed limits", it) }
                fresh
            }
            if (cell != null) { held[k] = cell; while (held.size > 6) held.remove(held.keys.first()) }
            busy -= k
        }
    }

    private companion object { const val KEEP = 45 * 86_400_000L; const val MOST = 400 }
}
