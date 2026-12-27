package com.helm.launcher.map

import android.app.ActivityManager
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.os.Build
import android.util.LruCache
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.toArgb
import androidx.core.content.edit
import com.helm.launcher.theme.MapPalette
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import org.json.JSONObject
import java.io.File
import java.util.concurrent.ConcurrentHashMap

fun interface TileSource { suspend fun load(z: Int, x: Int, y: Int): ByteArray? }

/** OpenFreeMap: OpenStreetMap data, no key, no account. Every tile is kept on the unit, so known roads work without internet. */
class OnlineTiles(context: Context, private val allowed: () -> Boolean) : TileSource {
    private val dir = File(context.cacheDir, "map").apply { mkdirs() }
    /** Areas the driver asked to keep. Outside the cache, so neither Android nor [trim] removes them. */
    private val saved = File(context.filesDir, "map")
    private val prefs = context.getSharedPreferences("map", Context.MODE_PRIVATE)
    private val lock = Mutex()
    @Volatile private var template: String? = null

    init { trim() }

    override suspend fun load(z: Int, x: Int, y: Int): ByteArray? {
        val name = "$z-$x-$y.pbf"
        val file = listOf(File(dir, name), File(saved, name)).maxBy { it.lastModified() }
        val kept = runCatching { if (file.exists()) file.readBytes() else null }.getOrNull()?.takeIf { it.isNotEmpty() }
        val fresh = kept != null && file.isFresh()
        if (fresh || !allowed()) return kept
        val got = fetch(z, x, y) ?: return kept
        File(dir, name).put(got)
        return got
    }

    private fun File.isFresh() = System.currentTimeMillis() - lastModified() < MONTH

    private suspend fun fetch(z: Int, x: Int, y: Int): ByteArray? =
        address()?.let { Http.get(it.replace("{z}", "$z").replace("{x}", "$x").replace("{y}", "$y")) }

    private fun File.put(bytes: ByteArray) = runCatching {
        File("$path.${Thread.currentThread().id}").let { t -> t.writeBytes(bytes); t.renameTo(this).also { if (!it) t.delete() } }
    }.getOrDefault(false)

    /** Puts one tile in the saved area, from the cache when it is there already. */
    suspend fun keep(z: Int, x: Int, y: Int): Boolean {
        val name = "$z-$x-$y.pbf"
        val to = File(saved, name)
        if (to.length() > 0 && to.isFresh()) return true
        saved.mkdirs()
        val cached = File(dir, name).takeIf { it.length() > 0 && it.isFresh() }?.let { f -> runCatching { f.readBytes() }.getOrNull() }
        val bytes = cached ?: fetch(z, x, y) ?: return to.length() > 0
        return to.put(bytes)
    }

    fun savedBytes(): Long = saved.listFiles().orEmpty().sumOf { it.length() }
    fun dropSaved() { saved.listFiles()?.forEach { it.delete() } }

    /** The address carries the date of the map data, so it is looked up once a day. */
    private suspend fun address(): String? = template ?: lock.withLock {
        template?.let { return it }
        val old = prefs.getString("template", null)
        if (old != null && System.currentTimeMillis() - prefs.getLong("at", 0L) in 0..DAY) return old.also { template = it }
        val text = Http.get("https://tiles.openfreemap.org/planet")?.decodeToString()
        val found = runCatching { JSONObject(text!!).getJSONArray("tiles").getString(0) }.getOrNull()?.takeIf { it.startsWith("https://") } ?: return old
        prefs.edit { putString("template", found); putLong("at", System.currentTimeMillis()) }
        found.also { template = it }
    }

    private fun trim() = Thread {
        runCatching {
            val files = dir.listFiles().orEmpty().sortedByDescending { it.lastModified() }
            var total = 0L
            for (f in files) { total += f.length(); if (total > 120L * 1024 * 1024) f.delete() }
        }
    }.apply { priority = Thread.MIN_PRIORITY }.start()

    private companion object { const val DAY = 86_400_000L; const val MONTH = 30 * DAY }
}

data class TileKey(val z: Int, val x: Int, val y: Int) {
    val source: TileKey get() = if (z <= DATA_ZOOM) this else TileKey(DATA_ZOOM, x shr (z - DATA_ZOOM), y shr (z - DATA_ZOOM))
    companion object { const val DATA_ZOOM = 14 }
}

/**
 * Turns vector tiles into ready-painted bitmaps in the theme's own colours. The screen then only has to
 * place a dozen images per frame, which even an OpenGL ES 2 head unit does easily.
 */
class TileStore(context: Context, private val scope: CoroutineScope, private val source: TileSource) {
    /** Goes up whenever something new can be drawn. Read it while drawing to be redrawn. */
    var version by mutableIntStateOf(0)
        private set
    /** True while the map right under the car is missing. Gaps far away are not worth a word. */
    var starved by mutableStateOf(false)
        private set
    /** Nothing is being fetched or painted. */
    val idle: Boolean get() = busy.isEmpty()

    private val memory = (context.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager).memoryClass
    private val vectors = object : LruCache<TileKey, VectorTile>(if (memory < 160) 12 else 24) {}
    private val pictures = object : LruCache<String, Bitmap>(budget() * 1024 * 1024) {
        override fun sizeOf(key: String, value: Bitmap) = value.byteCount
    }

    /** From Android 8 on, pictures live outside the app's small Java heap, so the map can keep more of them. */
    private fun budget() = if (Build.VERSION.SDK_INT < 26) (memory / 4).coerceIn(24, 64) else if (memory < 160) 48 else 80

    /** How many tiles one view may use. More than this would push each other out of memory for ever. */
    fun room(px: Int) = (pictures.maxSize() / (px * px * 4) - 4).coerceAtLeast(6)

    private val busy = ConcurrentHashMap.newKeySet<String>()
    private val failed = ConcurrentHashMap<TileKey, Long>()
    private val decoding = ConcurrentHashMap<TileKey, Mutex>()
    @Volatile private var wanted: Set<String> = emptySet()
    @Volatile private var centre: TileKey? = null
    private val pool = Dispatchers.IO.limitedParallelism(3)

    fun vector(key: TileKey): VectorTile? = vectors.get(key)
    fun picture(key: TileKey, p: MapPalette, px: Int): Bitmap? = pictures.get(name(key, p, px))

    private fun name(k: TileKey, p: MapPalette, px: Int) = "${k.z}/${k.x}/${k.y}/${p.id}/$px"

    /** Called every frame with what is on screen; anything that scrolled away before its turn is dropped. */
    fun want(keys: List<TileKey>, p: MapPalette, px: Int) {
        val names = keys.map { name(it, p, px) }
        wanted = names.toHashSet()
        centre = keys.firstOrNull()?.source
        // This runs while drawing, so the note on screen is changed a moment later.
        if (missing() != starved) scope.launch(Dispatchers.Main) { starved = missing() }
        keys.forEachIndexed { i, k ->
            val n = names[i]
            if (pictures.get(n) != null) return@forEachIndexed
            val f = failed[k.source]
            if (f != null && System.currentTimeMillis() - f < RETRY) return@forEachIndexed
            if (!busy.add(n)) return@forEachIndexed
            scope.launch(pool) {
                try {
                    if (n in wanted) {
                        val v = tile(k.source)
                        if (v == null) failed[k.source] = System.currentTimeMillis()
                        else { failed.remove(k.source); pictures.put(n, paint(v, k, p, px)) }
                    }
                } finally {
                    busy.remove(n)
                    scope.launch(Dispatchers.Main) { version++; starved = missing() }
                }
            }
        }
    }

    private fun missing() = centre?.let { failed.containsKey(it) } == true

    private suspend fun tile(k: TileKey): VectorTile? = vectors.get(k) ?: decoding.getOrPut(k) { Mutex() }.withLock {
        vectors.get(k) ?: source.load(k.z, k.x, k.y)?.let { b -> runCatching { VectorTile.decode(b, k.z, k.x, k.y) }.getOrNull() }?.also { vectors.put(k, it) }
    }

    fun trim() { pictures.trimToSize(8 * 1024 * 1024); vectors.trimToSize(4) }

    companion object {
        private const val RETRY = 15_000L

        fun paint(v: VectorTile, k: TileKey, p: MapPalette, px: Int): Bitmap {
            val out = Bitmap.createBitmap(px, px, Bitmap.Config.ARGB_8888)
            val c = Canvas(out)
            c.drawColor(p.land.toArgb())
            val s = k.source
            val up = 1 shl (k.z - s.z)
            val scale = px.toFloat() * up / v.extent
            val q = px / 512f
            c.translate(-(k.x - s.x * up) * px.toFloat(), -(k.y - s.y * up) * px.toFloat())
            c.scale(scale, scale)
            val fill = Paint(Paint.ANTI_ALIAS_FLAG)
            val line = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeCap = Paint.Cap.ROUND; strokeJoin = Paint.Join.ROUND }
            fun area(ink: Ink, color: Int) { v.paths[ink]?.let { fill.color = color; c.drawPath(it, fill) } }
            fun stroke(ink: Ink, color: Int, width: Float) { if (width > 0f) v.paths[ink]?.let { line.color = color; line.strokeWidth = width * q / scale; c.drawPath(it, line) } }

            area(Ink.Park, p.park.toArgb())
            area(Ink.Water, p.water.toArgb())
            if (k.z >= 15) area(Ink.Building, p.building.toArgb())
            stroke(Ink.Rail, p.rail.toArgb(), if (k.z >= 13) 1.6f else 0.8f)
            if (k.z >= 16) stroke(Ink.Track, p.rail.toArgb(), 1.5f)
            val roads = listOf(Ink.Service, Ink.Minor, Ink.Mid, Ink.Major, Ink.Motorway)
            for (r in roads) (width(r, k.z) * p.bold).let { w -> if (w >= 3f) stroke(r, p.casing.toArgb(), w + 2.5f * p.bold) }
            for (r in roads) stroke(r, p.road(r).toArgb(), width(r, k.z) * p.bold)
            return out
        }

        /** Line weights in pixels, zoom 9 to 17. Zero hides that class of road. */
        fun width(ink: Ink, z: Int): Float {
            val row = when (ink) {
                Ink.Motorway -> floatArrayOf(2f, 2.6f, 3.2f, 4.2f, 5.5f, 7.5f, 11f, 17f, 27f)
                Ink.Major -> floatArrayOf(1.2f, 1.6f, 2.2f, 3f, 4.2f, 6f, 9.5f, 15f, 25f)
                Ink.Mid -> floatArrayOf(0f, 0.6f, 1.1f, 1.8f, 2.8f, 4.4f, 7.5f, 12.5f, 22f)
                Ink.Minor -> floatArrayOf(0f, 0f, 0f, 0f, 1f, 2.2f, 4.8f, 9f, 17f)
                Ink.Service -> floatArrayOf(0f, 0f, 0f, 0f, 0f, 0f, 2f, 4.5f, 8f)
                else -> return 0f
            }
            return row[(z - 9).coerceIn(0, 8)]
        }
    }
}
