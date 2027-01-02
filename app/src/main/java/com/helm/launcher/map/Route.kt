package com.helm.launcher.map

import android.net.Uri
import com.helm.launcher.data.Place
import com.helm.launcher.data.SpeedUnit
import com.helm.launcher.system.metersBetween
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.util.Locale
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.roundToInt

enum class Turn { Straight, SlightRight, Right, SharpRight, SlightLeft, Left, SharpLeft, UTurn, Roundabout, Arrive }

/** [along] is how far from the start the driver has to act. */
data class Step(val turn: Turn, val phrase: String, val road: String, val along: Double, val hindi: String = phrase) {
    fun say(inHindi: Boolean) = if (inHindi) hindi else phrase
}

/** A place to pass on the way, [along] metres from the start. */
class Via(val place: Place, val along: Double)

class Route(val dest: Place, val x: DoubleArray, val y: DoubleArray, val steps: List<Step>, val seconds: Double, val vias: List<Via> = emptyList(),
    /** Null when the server doesn't say. */
    val toll: Boolean? = null,
) {
    val size get() = x.size
    private val lats = DoubleArray(size) { Mercator.lat(y[it]) }
    private val lons = DoubleArray(size) { Mercator.lon(x[it]) }
    /** Metres from the start to each point. */
    val along = DoubleArray(size).also { a -> for (i in 1 until size) a[i] = a[i - 1] + metersBetween(lats[i - 1], lons[i - 1], lats[i], lons[i]) }
    val meters get() = along.last()

    fun indexAt(m: Double): Int {
        val i = along.binarySearch(m)
        return (if (i >= 0) i else -i - 2).coerceIn(-1, size - 2)
    }
    fun fractionAt(m: Double, i: Int): Float {
        if (i < 0) return 0f
        val d = along[i + 1] - along[i]
        return if (d <= 0) 0f else ((m - along[i]) / d).toFloat().coerceIn(0f, 1f)
    }

    class Spot(val lat: Double, val lon: Double, val heading: Float)

    fun pointAt(m: Double): Spot {
        val i = indexAt(m).coerceAtLeast(0)
        val k = fractionAt(m, i)
        // Looks a few points ahead, so the map turns with the bend instead of jerking at every corner.
        val j = indexAt((m + 12).coerceAtMost(meters)).coerceAtLeast(i) + 1
        val px = x[i] + (x[i + 1] - x[i]) * k
        val py = y[i] + (y[i + 1] - y[i]) * k
        val h = Math.toDegrees(kotlin.math.atan2(x[j] - px, py - y[j])).toFloat()
        return Spot(Mercator.lat(py), Mercator.lon(px), h.mod(360f))
    }

    /** Closest place on the route, looking near [around] first so a road used twice doesn't jump ahead. */
    fun snap(lat: Double, lon: Double, around: Double): Pair<Double, Double> {
        fun search(range: IntRange): Pair<Double, Double> {
            var best = Double.MAX_VALUE
            var at = 0.0
            val k = 111_320.0
            val c = cos(Math.toRadians(lat))
            for (i in range) {
                val ax = (lons[i] - lon) * k * c; val ay = (lats[i] - lat) * k
                val bx = (lons[i + 1] - lon) * k * c; val by = (lats[i + 1] - lat) * k
                val dx = bx - ax; val dy = by - ay
                val len = dx * dx + dy * dy
                val t = if (len == 0.0) 0.0 else (-(ax * dx + ay * dy) / len).coerceIn(0.0, 1.0)
                val off = hypot(ax + dx * t, ay + dy * t)
                if (off < best) { best = off; at = along[i] + (along[i + 1] - along[i]) * t }
            }
            return at to best
        }
        val from = indexAt((around - 60).coerceAtLeast(0.0)).coerceAtLeast(0)
        // The way back from a stop is often the same road, so nothing beyond the stop counts until the car is there.
        val reach = vias.firstOrNull { it.along > around + 40 }?.along ?: meters
        val to = indexAt((around + 1500).coerceAtMost(reach)).coerceAtLeast(from)
        val near = search(from..to)
        return if (near.second < 60) near else search(0..size - 2).let { if (it.second < near.second) it else near }
    }
}

data class Progress(val done: Double, val next: Step?, val then: Step?, val toNext: Double, val left: Double, val secondsLeft: Double)

/** Follows the car along a route and decides what to say and when. No Android in here, so it is fully testable. */
class Guide(val route: Route, private val hindi: () -> Boolean = { false }) {
    var progress = at(0.0)
        private set
    var lost = false
        private set
    var arrived = false
        private set
    private var strikes = 0
    private val said = HashSet<String>()

    /** Returns what to say now, or null. */
    fun update(lat: Double, lon: Double, mps: Float, unit: SpeedUnit): String? {
        val (done, off) = route.snap(lat, lon, progress.done)
        strikes = if (off > 45) strikes + 1 else 0
        lost = strikes >= 4
        if (off > 45) return null
        progress = at(done)
        val next = progress.next ?: return null
        val to = progress.toNext
        if (progress.left < 30) { arrived = true; return once("end", if (hindi()) "आप पहुँच गए हैं" else "You have arrived") }
        val id = route.steps.indexOf(next)
        val soon = (mps * 4.5).coerceIn(35.0, 140.0)
        val early = (mps * 24.0).coerceIn(220.0, 1200.0)
        return when {
            to <= soon -> { said += "$id early"; once("$id now", progress.then?.takeIf { it.along - next.along < 90 }.let { then -> if (hindi()) next.hindi + (then?.let { ", फिर ${it.hindi}" } ?: "") else next.phrase + (then?.let { ", then ${it.phrase.replaceFirstChar(Char::lowercase)}" } ?: "") }) }
            to <= early -> once("$id early", ahead(next, to, unit, hindi()))
            else -> null
        }
    }

    private fun once(key: String, text: String) = if (said.add(key)) text else null

    private fun at(done: Double): Progress {
        val i = route.steps.indexOfFirst { it.along > done + 8 }.let { if (it < 0) route.steps.lastIndex else it }
        val next = route.steps.getOrNull(i)
        val left = (route.meters - done).coerceAtLeast(0.0)
        return Progress(done, next, route.steps.getOrNull(i + 1), ((next?.along ?: done) - done).coerceAtLeast(0.0), left, if (route.meters > 0) route.seconds * left / route.meters else 0.0)
    }

    companion object {
        fun ahead(step: Step, meters: Double, unit: SpeedUnit, hindi: Boolean) =
            if (hindi) "${spokenHindi(meters, unit)} बाद, ${step.hindi}" else "In ${spoken(meters, unit)}, ${step.phrase.replaceFirstChar(Char::lowercase)}"

        fun spokenHindi(m: Double, unit: SpeedUnit): String = if (unit == SpeedUnit.Mph) {
            val miles = m / 1609.344
            if (miles < 0.19) "${(m * 3.28084 / 100).roundToInt() * 100} फ़ीट" else if (miles < 0.4) "चौथाई मील" else if (miles < 0.7) "आधा मील" else "${miles.roundToInt()} मील"
        } else if (m < 950) "${(m / 50).roundToInt() * 50} मीटर" else (m / 100).roundToInt().let { if (it % 10 == 0) "${it / 10} किलोमीटर" else "${it / 10}.${it % 10} किलोमीटर" }

        fun spoken(m: Double, unit: SpeedUnit): String = if (unit == SpeedUnit.Mph) {
            val miles = m / 1609.344
            if (miles < 0.19) "${(m * 3.28084 / 100).roundToInt() * 100} feet" else if (miles < 0.4) "a quarter mile" else if (miles < 0.7) "half a mile" else "${miles.roundToInt()} mile${if (miles.roundToInt() == 1) "" else "s"}"
        } else if (m < 950) "${(m / 50).roundToInt() * 50} metres" else (m / 100).roundToInt().let { if (it % 10 == 0) "${it / 10} kilometre${if (it == 10) "" else "s"}" else "${it / 10}.${it % 10} kilometres" }

        /** Rounded the way road signs are, so the number doesn't flicker. */
        fun shown(m: Double, unit: SpeedUnit): Pair<String, String> = if (unit == SpeedUnit.Mph) {
            val miles = m / 1609.344
            if (miles < 0.19) "${(m * 3.28084 / 50).roundToInt() * 50}" to "ft" else String.format(Locale.getDefault(), if (miles < 10) "%.1f" else "%.0f", miles) to "mi"
        } else if (m < 995) "${(m / 10).roundToInt() * 10}" to "m" else String.format(Locale.getDefault(), if (m < 9950) "%.1f" else "%.0f", m / 1000) to "km"
    }
}

/** Best first. When there are none, [trouble] says why. */
class Ways(val routes: List<Route>, val trouble: Trouble? = null)

/**
 * OSRM and Valhalla: open-source routing on OpenStreetMap data. OSRM is quicker; Valhalla can keep off toll roads.
 * Each address is one constant, so a private server can take over.
 */
object Router {
    private const val SERVER = "https://router.project-osrm.org"
    val hosts = listOf("photon.komoot.io", "router.project-osrm.org", "tiles.openfreemap.org")

    /** Gets the connection ready while the driver is still typing. */
    suspend fun warm() { withContext(Dispatchers.IO) { Http.get("$SERVER/") } }

    private const val NO_TOLLS = "https://valhalla1.openstreetmap.de"

    suspend fun find(from: LatLng, heading: Float?, dest: Place, vias: List<Place> = emptyList(), avoidTolls: Boolean = false): Ways {
        val stops = vias + dest
        if (stops.any { it.lat == null || it.lon == null }) return Ways(emptyList(), Trouble.Refused)
        return withContext(Dispatchers.IO) {
            val free = if (!avoidTolls) null else ask(tollFree(from, heading, stops)) { valhalla(it, dest, vias) }.takeIf { it.trouble == null }
            free ?: osrm(from, stops).let { url ->
                // The way the car points matters: without it a route may start with a U-turn. If no road matches, ask again without.
                val hint = heading?.let { "&bearings=${it.roundToInt().mod(360)},60" + ";".repeat(stops.size) }
                hint?.let { h -> ask(url + h) { osrm(it, dest, vias) } }?.takeIf { it.trouble != Trouble.Refused } ?: ask(url) { osrm(it, dest, vias) }
            }
        }
    }

    private suspend fun ask(url: String, read: (String) -> List<Route>): Ways {
        val r = Net.soon(url)
        val routes = r.body?.let { b -> runCatching { read(b.decodeToString()) }.getOrNull() }.orEmpty()
        return Ways(routes, if (routes.isEmpty()) r.trouble ?: Trouble.Refused else null)
    }

    private fun osrm(from: LatLng, stops: List<Place>): String {
        val points = stops.joinToString("") { String.format(Locale.ROOT, ";%.5f,%.5f", it.lon, it.lat) }
        return String.format(Locale.ROOT, "%s/route/v1/driving/%.5f,%.5f", SERVER, from.lon, from.lat) + points + "?steps=true&overview=full&geometries=polyline6" + if (stops.size == 1) "&alternatives=2" else ""
    }

    private fun tollFree(from: LatLng, heading: Float?, stops: List<Place>): String {
        val start = JSONObject().put("lat", from.lat).put("lon", from.lon)
        if (heading != null) start.put("heading", heading.roundToInt().mod(360)).put("heading_tolerance", 60)
        val all = JSONArray().put(start)
        for (s in stops) all.put(JSONObject().put("lat", s.lat).put("lon", s.lon))
        val ask = JSONObject().put("locations", all).put("costing", "auto").put("costing_options", JSONObject().put("auto", JSONObject().put("exclude_tolls", true)))
        if (stops.size == 1) ask.put("alternates", 2)
        return "$NO_TOLLS/route?json=${Uri.encode(ask.toString())}"
    }

    fun parse(text: String, dest: Place): Route? = osrm(text, dest, emptyList()).firstOrNull()

    fun osrm(text: String, dest: Place, vias: List<Place>): List<Route> {
        val o = JSONObject(text)
        if (o.optString("code") != "Ok") return emptyList()
        val all = o.getJSONArray("routes")
        return (0 until all.length()).mapNotNull { n ->
            val r = all.getJSONObject(n)
            val (ys, xs) = polyline(r.getString("geometry"))
            val b = Builder(dest, vias)
            val legs = r.getJSONArray("legs")
            for (l in 0 until legs.length()) {
                val list = legs.getJSONObject(l).getJSONArray("steps")
                for (i in 0 until list.length()) {
                    val s = list.getJSONObject(i)
                    val m = s.getJSONObject("maneuver")
                    b.add(m.optString("type"), m.optString("modifier"), s.optString("name").ifEmpty { s.optString("ref") }, m.optInt("exit"), s.optDouble("distance", 0.0))
                }
            }
            b.build(ys, xs, r.getDouble("duration"), null)
        }
    }

    fun valhalla(text: String, dest: Place, vias: List<Place>): List<Route> {
        val o = JSONObject(text)
        val more = o.optJSONArray("alternates")
        val trips = listOf(o.getJSONObject("trip")) + (0 until (more?.length() ?: 0)).map { more!!.getJSONObject(it).getJSONObject("trip") }
        return trips.mapNotNull { t ->
            val ys = ArrayList<Double>()
            val xs = ArrayList<Double>()
            val b = Builder(dest, vias)
            val legs = t.getJSONArray("legs")
            for (l in 0 until legs.length()) {
                val leg = legs.getJSONObject(l)
                val (y, x) = polyline(leg.getString("shape"))
                ys += y; xs += x
                val list = leg.getJSONArray("maneuvers")
                for (i in 0 until list.length()) {
                    val m = list.getJSONObject(i)
                    val (type, mod) = turnOf(m.getInt("type"))
                    b.add(type, mod, m.optJSONArray("street_names")?.optString(0).orEmpty(), m.optInt("roundabout_exit_count"), m.optDouble("length", 0.0) * 1000)
                }
            }
            val sum = t.getJSONObject("summary")
            b.build(ys, xs, sum.getDouble("time"), sum.optBoolean("has_toll"))
        }
    }

    /** Valhalla numbers its turns; these are the same turns in OSRM's words. */
    private fun turnOf(n: Int): Pair<String, String> = when (n) {
        1, 2, 3 -> "depart" to ""
        4, 5, 6 -> "arrive" to ""
        9 -> "turn" to "slight right"; 10 -> "turn" to "right"; 11 -> "turn" to "sharp right"
        12, 13 -> "turn" to "uturn"
        14 -> "turn" to "sharp left"; 15 -> "turn" to "left"; 16 -> "turn" to "slight left"
        18 -> "on ramp" to "right"; 19 -> "on ramp" to "left"; 20 -> "off ramp" to "right"; 21 -> "off ramp" to "left"
        22 -> "fork" to "straight"; 23 -> "fork" to "right"; 24 -> "fork" to "left"
        25, 37, 38 -> "merge" to "straight"
        26 -> "roundabout" to ""
        else -> "continue" to "straight"
    }

    /** Collects the turns of every leg and lays them along one line. */
    private class Builder(private val dest: Place, private val stops: List<Place>) {
        private val steps = ArrayList<Step>()
        private val vias = ArrayList<Via>()
        private var along = 0.0

        fun add(type: String, mod: String, road: String, exit: Int, meters: Double) {
            val quiet = type == "depart" || ((type == "new name" || type == "continue" || type == "notification") && (mod == "straight" || mod.startsWith("slight"))) || type.startsWith("exit ")
            val stop = if (type == "arrive") stops.getOrNull(vias.size) else null
            if (stop != null) { steps += Step(Turn.Arrive, "Stop at ${stop.name}", stop.name, along, "${stop.name} पर रुकें"); vias += Via(stop, along) }
            else if (!quiet) steps += step(type, mod, road, exit, along, dest)
            along += meters
        }

        fun build(ys: List<Double>, xs: List<Double>, seconds: Double, toll: Boolean?): Route? {
            if (xs.size < 2) return null
            val line = Route(dest, DoubleArray(xs.size) { Mercator.x(xs[it]) }, DoubleArray(ys.size) { Mercator.y(ys[it]) }, steps, seconds)
            // The server measures roads a touch differently; stretch its distances onto our own line.
            val k = if (along > 0) line.meters / along else 1.0
            return Route(dest, line.x, line.y, steps.map { it.copy(along = it.along * k) }, seconds, vias.map { Via(it.place, it.along * k) }, toll)
        }
    }

    private fun step(type: String, mod: String, road: String, exit: Int, along: Double, dest: Place): Step {
        val turn = when {
            type == "arrive" -> Turn.Arrive
            type == "roundabout" || type == "rotary" -> Turn.Roundabout
            mod == "uturn" -> Turn.UTurn
            mod == "sharp right" -> Turn.SharpRight
            mod == "right" -> Turn.Right
            mod == "slight right" -> Turn.SlightRight
            mod == "sharp left" -> Turn.SharpLeft
            mod == "left" -> Turn.Left
            mod == "slight left" -> Turn.SlightLeft
            else -> Turn.Straight
        }
        val side = if ("left" in mod) "left" else "right"
        val onto = if (road.isNotEmpty()) " onto $road" else ""
        val phrase = when {
            type == "arrive" -> "Arrive at ${dest.name}"
            turn == Turn.Roundabout -> if (exit > 0) "At the roundabout, take the ${ordinal(exit)} exit$onto" else "Go around the roundabout$onto"
            turn == Turn.UTurn -> "Make a U-turn"
            type == "on ramp" -> "Take the ramp on the $side$onto"
            type == "off ramp" -> "Take the exit on the $side$onto"
            type == "merge" -> "Merge$onto"
            type == "fork" -> if (mod == "straight") "Keep straight$onto" else "Keep $side$onto"
            turn == Turn.Straight -> "Go straight$onto"
            turn == Turn.SlightLeft || turn == Turn.SlightRight -> "Bear $side$onto"
            else -> "Turn $mod$onto"
        }
        val way = if (side == "left") "बाएँ" else "दाएँ"
        val by = if (road.isNotEmpty()) "$road पर " else ""
        val hindi = when {
            type == "arrive" -> "${dest.name} पहुँचें"
            turn == Turn.Roundabout -> if (exit > 0) "गोलचक्कर से ${ordinalHindi(exit)} निकास लें" + (if (by.isEmpty()) "" else " और ${by}जाएँ") else "गोलचक्कर से घूमकर ${by}जाएँ"
            turn == Turn.UTurn -> "यू-टर्न लें"
            type == "on ramp" -> "$way ओर के रैंप से ${by}जाएँ"
            type == "off ramp" -> "$way ओर के निकास से ${by}जाएँ"
            type == "merge" -> if (by.isEmpty()) "मुख्य सड़क में मिलें" else "$road में मिलें"
            type == "fork" -> if (mod == "straight") "${by}सीधे चलते रहें" else "${by}$way ओर रहें"
            turn == Turn.Straight -> "${by}सीधे जाएँ"
            turn == Turn.SlightLeft || turn == Turn.SlightRight -> "${by}हल्का $way मुड़ें"
            turn == Turn.SharpLeft || turn == Turn.SharpRight -> "${by}तीखा $way मुड़ें"
            else -> "${by}$way मुड़ें"
        }
        return Step(turn, phrase, if (type == "arrive") dest.name else road, along, hindi)
    }

    private fun ordinalHindi(n: Int) = when (n) { 1 -> "पहला"; 2 -> "दूसरा"; 3 -> "तीसरा"; 4 -> "चौथा"; 5 -> "पाँचवाँ"; 6 -> "छठा"; else -> "${n}वाँ" }

    private fun ordinal(n: Int) = when (n) { 1 -> "first"; 2 -> "second"; 3 -> "third"; 4 -> "fourth"; 5 -> "fifth"; else -> "${n}th" }

    /** Encoded polyline with six decimals: latitudes, then longitudes. */
    fun polyline(s: String): Pair<List<Double>, List<Double>> {
        val lat = ArrayList<Double>()
        val lon = ArrayList<Double>()
        var i = 0
        var a = 0
        var b = 0
        fun next(): Int {
            var shift = 0
            var out = 0
            while (true) {
                val v = s[i++].code - 63
                out = out or ((v and 0x1F) shl shift)
                if (v < 0x20) break
                shift += 5
            }
            return (out ushr 1) xor -(out and 1)
        }
        while (i < s.length) { a += next(); b += next(); lat += a / 1e6; lon += b / 1e6 }
        return lat to lon
    }
}

data class Found(val place: Place, val detail: String, val meters: Double?)

/** Photon: open search on OpenStreetMap names. Only called when the driver asks for something. */
object Search {
    private const val SERVER = "https://photon.komoot.io"

    /** Gets the connection ready while the driver is still typing. */
    suspend fun warm() { withContext(Dispatchers.IO) { Http.get("$SERVER/status") } }

    suspend fun find(text: String, near: LatLng?): List<Found>? {
        val here = near?.let { String.format(Locale.ROOT, "&lat=%.3f&lon=%.3f", it.lat, it.lon) }.orEmpty()
        return ask("$SERVER/api/?limit=10&q=${Uri.encode(text)}$here", near)
    }

    /** [tag] is an OpenStreetMap tag such as amenity:fuel. */
    suspend fun nearby(tag: String, near: LatLng): List<Found>? =
        ask(String.format(Locale.ROOT, "%s/reverse?lat=%.4f&lon=%.4f&radius=12&limit=12&osm_tag=%s", SERVER, near.lat, near.lon, tag), near)?.sortedBy { it.meters }

    /** The street and area at a point, for reading out to someone on the phone. */
    suspend fun at(p: LatLng): String? = ask(String.format(Locale.ROOT, "%s/reverse?lat=%.5f&lon=%.5f&limit=1", SERVER, p.lat, p.lon), null)?.firstOrNull()
        ?.let { f -> listOf(f.place.name, f.detail).filter { it.isNotBlank() }.joinToString(", ") }

    private suspend fun ask(url: String, near: LatLng?) = withContext(Dispatchers.IO) { Net.soon(url).body?.let { runCatching { parse(it.decodeToString(), near) }.getOrNull() } }

    fun parse(text: String, near: LatLng?): List<Found> {
        val list = JSONObject(text).getJSONArray("features")
        return (0 until list.length()).mapNotNull { i ->
            val f = list.getJSONObject(i)
            val p = f.getJSONObject("properties")
            val c = f.getJSONObject("geometry").getJSONArray("coordinates")
            val lon = c.getDouble(0)
            val lat = c.getDouble(1)
            fun s(k: String) = p.optString(k).trim()
            val street = listOf(s("housenumber"), s("street")).filter { it.isNotEmpty() }.joinToString(" ")
            val name = s("name").ifEmpty { street }.ifEmpty { return@mapNotNull null }
            val detail = listOf(street, s("locality"), s("district"), s("city"), s("state")).filter { it.isNotEmpty() && it != name }.distinct().take(3).joinToString(", ")
            Found(Place(name.take(60), lat = lat, lon = lon), detail, near?.let { metersBetween(it.lat, it.lon, lat, lon) })
        }.distinctBy { it.place.name to it.detail }
    }
}
