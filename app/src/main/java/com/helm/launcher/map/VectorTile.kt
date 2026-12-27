package com.helm.launcher.map

import android.graphics.Path
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.hypot

/** What a shape on the map is, in the order it is painted. */
enum class Ink { Park, Water, Building, Rail, Track, Service, Minor, Mid, Major, Motorway }

enum class LabelKind { City, Town, Area, Road }

/** Position and direction are in world units, so one label works at every zoom. */
class MapLabel(val text: String, val kind: LabelKind, val x: Double, val y: Double, val dx: Double, val dy: Double, val rank: Int) {
    private var width = 0f
    private var face: android.graphics.Typeface? = null

    /** How wide the name is at a text size of 1. Labels outlive a change of theme, and every theme has its own font, so it is measured again for each. */
    fun width(ink: android.graphics.Paint): Float {
        if (width == 0f || face !== ink.typeface) { width = ink.measureText(text) / ink.textSize; face = ink.typeface }
        return width
    }
}

/**
 * One decoded Mapbox Vector Tile (OpenMapTiles schema). Only what a driver needs is kept, and every
 * kind of shape is merged into a single path, so painting a tile is about a dozen draw calls.
 */
class VectorTile(val paths: Map<Ink, Path>, val labels: List<MapLabel>, val extent: Float) {
    companion object {
        fun decode(bytes: ByteArray, z: Int, tx: Int, ty: Int): VectorTile = Decoder(bytes, z, tx, ty).run()
    }
}

private class Proto(private val b: ByteArray, var p: Int, val end: Int) {
    fun more() = p < end
    fun varint(): Long {
        var shift = 0
        var out = 0L
        while (shift < 64) {
            val v = b[p++].toInt()
            out = out or ((v and 0x7F).toLong() shl shift)
            if (v and 0x80 == 0) return out
            shift += 7
        }
        throw IllegalArgumentException("Bad varint")
    }
    fun int() = varint().toInt()
    fun sub(): Proto {
        val n = int()
        require(n >= 0 && p + n <= end) { "Bad length" }
        return Proto(b, p, p + n).also { p += n }
    }
    fun text() = sub().let { String(b, it.p, it.end - it.p) }
    fun skip(wire: Int) {
        when (wire) { 0 -> varint(); 1 -> p += 8; 2 -> sub(); 5 -> p += 4; else -> throw IllegalArgumentException("Bad wire type") }
    }
}

private class Decoder(private val bytes: ByteArray, z: Int, private val tx: Int, private val ty: Int) {
    private val paths = HashMap<Ink, Path>()
    private val labels = ArrayList<MapLabel>()
    private val span = 1.0 / (1 shl z)
    private var extent = 4096f

    fun run(): VectorTile {
        val tile = Proto(bytes, 0, bytes.size)
        while (tile.more()) {
            val tag = tile.int()
            if (tag ushr 3 == 3) layer(tile.sub()) else tile.skip(tag and 7)
        }
        // Most important first, so the crowding test at draw time can stop early.
        labels.sortBy { it.rank }
        return VectorTile(paths, labels, extent)
    }

    private fun layer(l: Proto) {
        val start = l.p
        var name = ""
        var ext = 4096
        val keys = ArrayList<String>()
        val values = ArrayList<Any?>()
        val features = ArrayList<Proto>()
        while (l.more()) {
            val tag = l.int()
            when (tag ushr 3) {
                1 -> name = l.text()
                2 -> features += l.sub()
                3 -> keys += l.text()
                4 -> values += value(l.sub())
                5 -> ext = l.int()
                else -> l.skip(tag and 7)
            }
        }
        if (name !in wanted || start == l.end) return
        extent = ext.toFloat()
        for (f in features) feature(name, f, keys, values)
    }

    private fun value(v: Proto): Any? {
        var out: Any? = null
        while (v.more()) {
            val tag = v.int()
            when (tag ushr 3) {
                1 -> out = v.text()
                4, 5 -> out = v.varint()
                6 -> out = v.varint().let { (it ushr 1) xor -(it and 1) }
                7 -> out = v.varint() != 0L
                else -> v.skip(tag and 7)
            }
        }
        return out
    }

    private fun feature(layer: String, f: Proto, keys: List<String>, values: List<Any?>) {
        val props = HashMap<String, Any?>()
        var type = 0
        var geometry: Proto? = null
        while (f.more()) {
            val tag = f.int()
            when (tag ushr 3) {
                2 -> f.sub().let { t -> while (t.more()) { val k = t.int(); val v = t.int(); if (keys.getOrNull(k) in props0) props[keys[k]] = values.getOrNull(v) } }
                3 -> type = f.int()
                4 -> geometry = f.sub()
                else -> f.skip(tag and 7)
            }
        }
        val g = geometry ?: return
        val kind = props["class"] as? String ?: ""
        when (layer) {
            "water" -> shape(g, Ink.Water, true)
            "park" -> shape(g, Ink.Park, true)
            "landcover" -> if (kind == "wood" || kind == "grass") shape(g, Ink.Park, true)
            "landuse" -> if (kind == "cemetery" || kind == "stadium" || kind == "pitch") shape(g, Ink.Park, true)
            "building" -> shape(g, Ink.Building, true)
            "transportation" -> if (type == 2) ink(kind)?.let { shape(g, it, false) }
            "place" -> place(g, kind, props)
            "transportation_name" -> if (type == 2) name(props)?.let { road(g, it, kind) }
        }
    }

    private fun ink(kind: String): Ink? = when (kind) {
        "motorway" -> Ink.Motorway
        "trunk", "primary" -> Ink.Major
        "secondary", "tertiary" -> Ink.Mid
        "minor", "busway" -> Ink.Minor
        "service" -> Ink.Service
        "track", "path" -> Ink.Track
        "rail", "transit" -> Ink.Rail
        else -> null
    }

    private fun name(p: Map<String, Any?>) = ((p["name:en"] ?: p["name:latin"] ?: p["name"]) as? String)?.trim()?.takeIf { it.isNotEmpty() && it.length <= 40 }

    private inline fun walk(g: Proto, move: (Float, Float) -> Unit, line: (Float, Float) -> Unit, close: () -> Unit) {
        var x = 0
        var y = 0
        while (g.more()) {
            val cmd = g.int()
            val n = cmd ushr 3
            when (cmd and 7) {
                1, 2 -> repeat(n) {
                    val a = g.int(); val b = g.int()
                    x += (a ushr 1) xor -(a and 1)
                    y += (b ushr 1) xor -(b and 1)
                    if (cmd and 7 == 1) move(x.toFloat(), y.toFloat()) else line(x.toFloat(), y.toFloat())
                }
                7 -> close()
                else -> return
            }
        }
    }

    private fun shape(g: Proto, ink: Ink, area: Boolean) {
        val p = paths.getOrPut(ink) { Path() }
        walk(g, { x, y -> p.moveTo(x, y) }, { x, y -> p.lineTo(x, y) }, { if (area) p.close() })
    }

    private fun worldX(x: Float) = (tx + x / extent) * span
    private fun worldY(y: Float) = (ty + y / extent) * span

    private fun place(g: Proto, kind: String, props: Map<String, Any?>) {
        val text = name(props) ?: return
        val (k, base) = when (kind) {
            "city" -> LabelKind.City to 0
            "town" -> LabelKind.Town to 20
            "village", "suburb" -> LabelKind.Area to 40
            "quarter", "neighbourhood", "hamlet" -> LabelKind.Area to 90
            else -> return
        }
        val rank = (props["rank"] as? Long)?.toInt() ?: 10
        walk(g, { x, y -> if (x in 0f..extent && y in 0f..extent) labels += MapLabel(text, k, worldX(x), worldY(y), 0.0, 0.0, base + rank) }, { _, _ -> }, {})
    }

    /** A road's name goes on its longest nearly straight stretch, where it is easiest to read. */
    private fun road(g: Proto, text: String, kind: String) {
        val xs = ArrayList<Float>()
        val ys = ArrayList<Float>()
        val rank = when (kind) { "motorway" -> 60; "trunk", "primary" -> 65; "secondary" -> 75; "tertiary" -> 85; "minor" -> 100; else -> return }
        fun flush() {
            var from = 0
            var bestA = -1
            var bestB = -1
            var best = 0f
            for (i in 1 until xs.size) {
                val turn = if (i - from < 2) 0.0 else abs(wrap(atan2(ys[i] - ys[i - 1], xs[i] - xs[i - 1]).toDouble() - atan2(ys[from + 1] - ys[from], xs[from + 1] - xs[from]).toDouble()))
                if (turn > 0.22) from = i - 1
                val d = hypot(xs[i] - xs[from], ys[i] - ys[from])
                if (d > best) { best = d; bestA = from; bestB = i }
            }
            if (bestA >= 0 && best > extent * 0.03f) {
                val mx = (xs[bestA] + xs[bestB]) / 2
                val my = (ys[bestA] + ys[bestB]) / 2
                if (mx in 0f..extent && my in 0f..extent) labels += MapLabel(
                    text, LabelKind.Road, worldX(mx), worldY(my), (xs[bestB] - xs[bestA]) / extent * span, (ys[bestB] - ys[bestA]) / extent * span, rank,
                )
            }
            xs.clear(); ys.clear()
        }
        walk(g, { x, y -> flush(); xs += x; ys += y }, { x, y -> xs += x; ys += y }, {})
        flush()
    }

    private fun wrap(a: Double): Double { var v = a; while (v > Math.PI) v -= 2 * Math.PI; while (v < -Math.PI) v += 2 * Math.PI; return v }

    private companion object {
        val wanted = setOf("water", "park", "landcover", "landuse", "building", "transportation", "place", "transportation_name")
        val props0 = setOf("class", "name", "name:latin", "name:en", "rank")
    }
}
