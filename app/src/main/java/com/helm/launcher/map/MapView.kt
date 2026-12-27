package com.helm.launcher.map

import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Typeface
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableDoubleStateOf
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import com.helm.launcher.theme.MapPalette
import com.helm.launcher.theme.Marker
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.hypot
import kotlin.math.ln
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin

/** Where the camera looks and where the car is. All of it is read while drawing, so moving never recomposes. */
@Stable
class MapState(lat: Double, lon: Double, zoom: Float = 15.6f, tilt: Float = 0f, bearing: Float = 0f) {
    var x by mutableDoubleStateOf(Mercator.x(lon))
    var y by mutableDoubleStateOf(Mercator.y(lat))
    var zoom by mutableFloatStateOf(zoom)
    var bearing by mutableFloatStateOf(bearing)
    var tilt by mutableFloatStateOf(tilt)
    var following by mutableStateOf(true)
    var carX by mutableDoubleStateOf(x)
    var carY by mutableDoubleStateOf(y)
    var carHeading by mutableFloatStateOf(bearing)

    /** Smoothly moves the car, and the camera with it while following, until the next GPS fix takes over. */
    suspend fun drive(lat: Double, lon: Double, heading: Float?, toZoom: Float, toTilt: Float, headingUp: Boolean, ms: Int) {
        val tx = Mercator.x(lon)
        val ty = Mercator.y(lat)
        val fx = carX; val fy = carY; val fh = carHeading; val fb = bearing; val fz = zoom; val ft = tilt; val cx = x; val cy = y
        val th = fh + turn(fh, heading ?: fh)
        val tb = fb + turn(fb, if (headingUp) heading ?: fh else 0f)
        // A jump across town is not a drive: go straight there.
        val far = hypot(tx - fx, ty - fy) * 40_000_000 > 3000
        fun at(k: Float) {
            carX = fx + (tx - fx) * k; carY = fy + (ty - fy) * k; carHeading = fh + (th - fh) * k
            if (!following) return
            x = cx + (tx - cx) * k; y = cy + (ty - cy) * k
            bearing = fb + (tb - fb) * k; zoom = fz + (toZoom - fz) * k; tilt = ft + (toTilt - ft) * k
        }
        if (ms <= 0 || far) return at(1f)
        var start = 0L
        var last = 0L
        while (true) {
            val now = withFrameNanos { it }
            if (start == 0L) start = now
            val k = ((now - start) / 1_000_000f / ms).coerceIn(0f, 1f)
            // Thirty steps a second look smooth on a map and leave a cheap head unit half its time, and a cooler screen.
            if (k < 1f && now - last < 30_000_000L) continue
            last = now
            at(k)
            if (k >= 1f) return
        }
    }

    /** Shows the whole route from above. [free] is the part of the map no panel covers and [drop] how far the car's usual place is below its middle, in pixels. */
    fun frame(route: Route, free: Size, density: Float, drop: Float) {
        following = false
        var l = 1.0; var r = 0.0; var t = 1.0; var b = 0.0
        for (i in 0 until route.size) { l = min(l, route.x[i]); r = max(r, route.x[i]); t = min(t, route.y[i]); b = max(b, route.y[i]) }
        x = (l + r) / 2; y = (t + b) / 2; bearing = 0f; tilt = 0f
        val need = max((r - l) / free.width.coerceAtLeast(1f), (b - t) / free.height.coerceAtLeast(1f)).coerceAtLeast(1e-9)
        zoom = (ln(1.0 / (need * 512 * density)) / ln(2.0)).toFloat().coerceIn(4f, 16.5f)
        y += drop / (512.0 * density * 2.0.pow(zoom.toDouble()))
    }

    fun zoomBy(d: Float) { zoom = (zoom + d).coerceIn(4f, 18f) }

    private fun turn(from: Float, to: Float): Float { val d = (to - from).mod(360f); return if (d > 180f) d - 360f else d }
}

/**
 * [focus] is where the car sits, as fractions of the view; panels cover part of the map, so it is rarely the centre.
 * [clear] is the part no panel covers, also as fractions. Names stay inside it, whole, and out of [cards], the boxes on top of it.
 */
@Composable
fun MapView(
    store: TileStore, state: MapState, p: MapPalette, face: Typeface?, route: Route?, doneMeters: () -> Double, focus: Offset, showCar: () -> Boolean,
    modifier: Modifier = Modifier, interactive: Boolean = true, labels: Boolean = true, clear: Rect = Rect(0f, 0f, 1f, 1f), cards: List<Rect> = emptyList(),
) {
    val density = LocalDensity.current.density
    val painter = remember(store, p, density, face) { MapPainter(store, p, density, face) }
    val at by rememberUpdatedState(focus)
    val open by rememberUpdatedState(clear)
    val boxes by rememberUpdatedState(cards)
    val touch = if (!interactive) Modifier else Modifier.pointerInput(state) {
        detectTransformGestures { _, pan, pinch, _ ->
            if (pan == Offset.Zero && pinch == 1f) return@detectTransformGestures
            state.following = false
            val world = 512.0 * density * 2.0.pow(state.zoom.toDouble())
            val a = Math.toRadians(state.bearing.toDouble())
            val dx = pan.x.toDouble()
            val dy = pan.y / cos(Math.toRadians(state.tilt.toDouble()))
            state.x = (state.x - (dx * cos(a) - dy * sin(a)) / world).mod(1.0)
            state.y = (state.y - (dx * sin(a) + dy * cos(a)) / world).coerceIn(0.0, 1.0)
            if (pinch != 1f) state.zoomBy((ln(pinch.toDouble()) / ln(2.0)).toFloat())
        }
    }
    Spacer(modifier.fillMaxSize().clipToBounds().then(touch).drawBehind { with(painter) { paint(state, route, doneMeters(), at, showCar(), labels, open, boxes) } })
}

private class MapPainter(private val store: TileStore, private val p: MapPalette, private val d: Float, face: Typeface?) {
    private val picture = Paint(Paint.FILTER_BITMAP_FLAG or Paint.ANTI_ALIAS_FLAG)
    private val cam = Matrix()
    private val back = Matrix()
    private val box = RectF()
    private val src = android.graphics.Rect()
    private val line = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeJoin = Paint.Join.ROUND; strokeCap = Paint.Cap.ROUND }
    private val base = face ?: Typeface.DEFAULT
    private val inks = LabelKind.entries.associateWith { k ->
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            typeface = base
            textAlign = Paint.Align.CENTER
            textSize = d * (if (p.bold > 1f) 1.12f else 1f) * when (k) { LabelKind.City -> 26f; LabelKind.Town -> 22f; LabelKind.Area -> 18f; LabelKind.Road -> 18f }
            letterSpacing = if (k == LabelKind.Area) 0.04f else 0.01f
            strokeJoin = Paint.Join.ROUND
        }
    }
    private val taken = ArrayList<RectF>()
    private val names = HashMap<String, Offset>()
    private val two = FloatArray(4)
    private val puck = Path().apply { moveTo(0f, -1f); lineTo(0.72f, 0.82f); lineTo(0f, 0.42f); lineTo(-0.72f, 0.82f); close() }
    private val dash = android.graphics.DashPathEffect(floatArrayOf(22f * d, 9f * d), 0f)
    private val shape: Path = when (p.marker) {
        // A dart with a deep notch.
        Marker.Kite -> Path().apply { moveTo(0f, -1.15f); lineTo(0.80f, 0.95f); lineTo(0f, 0.30f); lineTo(-0.80f, 0.95f); close() }
        Marker.Plane -> Path().apply {
            val right = floatArrayOf(0f, -1.1f, 0.13f, -0.85f, 0.15f, -0.30f, 1.05f, 0.28f, 1.05f, 0.48f, 0.15f, 0.22f, 0.11f, 0.72f, 0.42f, 0.95f, 0.42f, 1.10f, 0f, 1.0f)
            moveTo(right[0], right[1]); for (i in 1 until 10) lineTo(right[i * 2], right[i * 2 + 1]); for (i in 8 downTo 1) lineTo(-right[i * 2], right[i * 2 + 1]); close()
        }
        Marker.Block -> Path().apply { moveTo(0f, -1.05f); lineTo(0.95f, 0.10f); lineTo(0.42f, 0.10f); lineTo(0.42f, 0.90f); lineTo(-0.42f, 0.90f); lineTo(-0.42f, 0.10f); lineTo(-0.95f, 0.10f); close() }
        else -> puck
    }
    private var routePts = FloatArray(0)
    private var pool: List<MapLabel> = emptyList()
    private var poolOf: Set<TileKey> = emptySet()
    private var poolAt = -1

    fun DrawScope.paint(s: MapState, route: Route?, done: Double, focus: Offset, car: Boolean, withLabels: Boolean, clear: Rect, cards: List<Rect>) {
        store.version
        val w = size.width
        val h = size.height
        if (w < 2f || h < 2f) return
        drawRect(p.land)
        val world = 512.0 * d * 2.0.pow(s.zoom.toDouble())
        val anchor = Offset(w * focus.x, h * focus.y)
        val th = Math.toRadians(s.tilt.toDouble())
        val dist = 2.1 * h.coerceAtLeast(w * 0.5f)
        val a = Math.toRadians(-s.bearing.toDouble())
        // Turn, lean back, then move to where the car sits on screen.
        val lean = Matrix().apply { setValues(floatArrayOf(1f, 0f, 0f, 0f, cos(th).toFloat(), 0f, 0f, (-sin(th) / dist).toFloat(), 1f)) }
        cam.setRotate(Math.toDegrees(a).toFloat())
        cam.postConcat(lean)
        cam.postTranslate(anchor.x, anchor.y)
        cam.invert(back)

        // Which part of the world is on screen.
        val corners = floatArrayOf(0f, 0f, w, 0f, w, h, 0f, h)
        back.mapPoints(corners)
        var l = Float.MAX_VALUE; var t = Float.MAX_VALUE; var r = -Float.MAX_VALUE; var b = -Float.MAX_VALUE
        for (i in 0 until 4) { l = min(l, corners[i * 2]); r = max(r, corners[i * 2]); t = min(t, corners[i * 2 + 1]); b = max(b, corners[i * 2 + 1]) }

        var z = s.zoom.roundToInt().coerceIn(3, 17)
        val px = (512 * d.coerceIn(1f, 1.5f)).roundToInt()
        val room = store.room(px)
        val keys = ArrayList<TileKey>()
        // A leaned-back map reaches far. When that takes more tiles than fit in memory, use the next coarser set.
        while (true) { cover(keys, s, z, world, l, t, r, b, w, h); if (keys.size <= room || z <= 3) break; z-- }
        val n = 1 shl z
        val side = world / n
        val cx = s.x * n; val cy = s.y * n
        keys.sortBy { hypot(it.x + 0.5 - cx, it.y + 0.5 - cy) }
        store.want(keys.map { it.copy(x = it.x.mod(n)) }, p, px)

        drawIntoCanvas { canvas ->
            val c = canvas.nativeCanvas
            c.save()
            c.concat(cam)
            for (k in keys) {
                val left = ((k.x.toDouble() / n - s.x) * world).toFloat()
                val top = ((k.y.toDouble() / n - s.y) * world).toFloat()
                // Half a pixel of overlap hides the seams that appear once the map is turned.
                box.set(left - 0.6f, top - 0.6f, left + side.toFloat() + 0.6f, top + side.toFloat() + 0.6f)
                val real = k.copy(x = k.x.mod(n))
                val exact = store.picture(real, p, px)
                if (exact != null) { c.drawBitmap(exact, null, box, picture); continue }
                for (up in 1..4) {
                    val parent = store.picture(TileKey(z - up, real.x shr up, real.y shr up), p, px) ?: continue
                    val part = px shr up
                    val ox = (real.x and ((1 shl up) - 1)) * part
                    val oy = (real.y and ((1 shl up) - 1)) * part
                    src.set(ox, oy, ox + part, oy + part)
                    c.drawBitmap(parent, src, box, picture)
                    break
                }
            }
            c.restore()
            if (route != null) route(c, s, route, done, world, max(w, h) * 2.6f, th, dist)
        }
        if (s.tilt > 1f) {
            // Distance fades into the sky colour, which gives the leaned-back map its depth.
            val haze = h * 0.30f * (s.tilt / 45f)
            drawRect(Brush.verticalGradient(listOf(p.haze, p.haze.copy(alpha = 0f)), endY = haze), size = Size(w, haze))
        }
        if (withLabels) drawIntoCanvas { labels(it.nativeCanvas, s, keys, n, world, w, h, l, t, r, b, clear, cards, car) }
        if (route != null) target(s, route, world, cards)
        if (car) car(s, world, th)
    }

    private fun cover(keys: ArrayList<TileKey>, s: MapState, z: Int, world: Double, l: Float, t: Float, r: Float, b: Float, w: Float, h: Float) {
        keys.clear()
        val n = 1 shl z
        val side = (world / n).toFloat()
        val x0 = floor((s.x + l / world) * n).toInt(); val x1 = floor((s.x + r / world) * n).toInt()
        val y0 = floor((s.y + t / world) * n).toInt().coerceAtLeast(0); val y1 = floor((s.y + b / world) * n).toInt().coerceAtMost(n - 1)
        for (ty in y0..y1) for (tx in x0..x1) if (keys.size < 90 && onScreen(((tx.toDouble() / n - s.x) * world).toFloat(), ((ty.toDouble() / n - s.y) * world).toFloat(), side, w, h)) keys += TileKey(z, tx, ty)
    }

    private fun onScreen(x: Float, y: Float, side: Float, w: Float, h: Float): Boolean {
        val q = floatArrayOf(x, y, x + side, y, x + side, y + side, x, y + side)
        cam.mapPoints(q)
        var l = Float.MAX_VALUE; var t = Float.MAX_VALUE; var r = -Float.MAX_VALUE; var b = -Float.MAX_VALUE
        for (i in 0 until 4) { l = min(l, q[i * 2]); r = max(r, q[i * 2]); t = min(t, q[i * 2 + 1]); b = max(b, q[i * 2 + 1]) }
        return r > 0 && l < w && b > 0 && t < h
    }

    private fun route(c: android.graphics.Canvas, s: MapState, route: Route, done: Double, world: Double, reach: Float, th: Double, dist: Double) {
        if (routePts.size < route.size * 2) routePts = FloatArray(route.size * 2)
        val pts = routePts
        val a = Math.toRadians(-s.bearing.toDouble())
        val behind = (dist / sin(th).coerceAtLeast(0.01) * 0.6).coerceAtMost(reach.toDouble())
        val ok = BooleanArray(route.size)
        for (i in 0 until route.size) {
            val lx = (route.x[i] - s.x) * world
            val ly = (route.y[i] - s.y) * world
            pts[i * 2] = lx.toFloat(); pts[i * 2 + 1] = ly.toFloat()
            ok[i] = hypot(lx, ly) < reach && lx * sin(a) + ly * cos(a) < behind
        }
        cam.mapPoints(pts, 0, pts, 0, route.size)
        val ahead = Path()
        val passed = Path()
        // The exact place between two points where the car is, so the line shrinks smoothly.
        val from = route.indexAt(done)
        var open = false
        for (i in 0 until route.size) {
            if (!ok[i]) { open = false; continue }
            val path = if (i <= from) passed else ahead
            val x = pts[i * 2]; val y = pts[i * 2 + 1]
            if (i == from + 1 && i > 0 && ok[i - 1]) {
                val k = route.fractionAt(done, from)
                val sx = pts[i * 2 - 2] + (x - pts[i * 2 - 2]) * k
                val sy = pts[i * 2 - 1] + (y - pts[i * 2 - 1]) * k
                if (open) passed.lineTo(sx, sy)
                ahead.moveTo(sx, sy); ahead.lineTo(x, y); open = true
                continue
            }
            if (open) path.lineTo(x, y) else path.moveTo(x, y)
            open = true
        }
        line.color = p.routeDone.toArgb(); line.strokeWidth = 7f * d; c.drawPath(passed, line)
        val k = if (p.flat) 1.2f else 1f
        if (!p.flat && !p.dashed) { line.color = p.route.copy(alpha = 0.22f).toArgb(); line.strokeWidth = 24f * d; c.drawPath(ahead, line) }
        line.color = p.routeEdge.toArgb(); line.strokeWidth = 14f * d * k; c.drawPath(ahead, line)
        line.color = p.route.toArgb(); line.strokeWidth = 9.5f * d * k
        if (p.dashed) { line.strokeCap = Paint.Cap.BUTT; line.pathEffect = dash }
        c.drawPath(ahead, line)
        line.strokeCap = Paint.Cap.ROUND; line.pathEffect = null
    }

    private fun labels(c: android.graphics.Canvas, s: MapState, keys: List<TileKey>, n: Int, world: Double, w: Float, h: Float, l: Float, t: Float, r0: Float, b: Float, clear: Rect, cards: List<Rect>, car: Boolean) {
        taken.clear(); names.clear()
        for (box in cards) if (!box.isEmpty) taken += RectF(box.left * w, box.top * h, box.right * w, box.bottom * h)
        if (car) {
            // Keep names off the car itself.
            two[0] = ((s.carX - s.x) * world).toFloat(); two[1] = ((s.carY - s.y) * world).toFloat()
            cam.mapPoints(two)
            taken += RectF(two[0] - 40f * d, two[1] - 44f * d, two[0] + 40f * d, two[1] + 40f * d)
        }
        val sources = LinkedHashSet<TileKey>()
        keys.forEach { sources += it.copy(x = it.x.mod(n)).source }
        val z = s.zoom
        var placed = 0
        // Thousands of names, most important first. The order only changes when other tiles come into view.
        if (poolAt != store.version || poolOf != sources) {
            pool = sources.flatMap { store.vector(it)?.labels.orEmpty() }.sortedBy { it.rank }
            poolOf = sources; poolAt = store.version
        }
        for (i in pool.indices) {
            val m = pool[i]
            if (placed >= 26) break
            if (!fits(m, z)) continue
            val lx = ((m.x - s.x) * world).toFloat()
            val ly = ((m.y - s.y) * world).toFloat()
            if (lx < l || lx > r0 || ly < t || ly > b) continue
            two[0] = lx; two[1] = ly
            two[2] = lx + (m.dx * world * 0.5).toFloat(); two[3] = ly + (m.dy * world * 0.5).toFloat()
            cam.mapPoints(two)
            val x = two[0]; val y = two[1]
            if (x < 0f || x > w || y < 34f * d || y > h) continue
            val ink = inks.getValue(m.kind)
            val tw = m.width(ink) * ink.textSize
            var angle = 0f
            if (m.kind == LabelKind.Road) {
                if (hypot(two[2] - x, two[3] - y) * 2f < tw * 1.05f) continue
                angle = Math.toDegrees(atan2((two[3] - y).toDouble(), (two[2] - x).toDouble())).toFloat()
                if (angle > 90f) angle -= 180f
                if (angle < -90f) angle += 180f
            }
            val r = Math.toRadians(angle.toDouble())
            val hw = (abs(cos(r)) * tw / 2 + abs(sin(r)) * ink.textSize / 2).toFloat() + 10f * d
            val hh = (abs(sin(r)) * tw / 2 + abs(cos(r)) * ink.textSize / 2).toFloat() + 6f * d
            val area = RectF(x - hw, y - hh, x + hw, y + hh)
            if (area.left < clear.left * w || area.right > clear.right * w || area.bottom > clear.bottom * h) continue
            if (taken.any { RectF.intersects(it, area) }) continue
            val twin = names[m.text]
            if (twin != null && (twin - Offset(x, y)).getDistance() < 420f * d) continue
            names[m.text] = Offset(x, y)
            taken += area
            c.save()
            c.translate(x, y)
            if (angle != 0f) c.rotate(angle)
            val base = -(ink.ascent() + ink.descent()) / 2
            ink.style = Paint.Style.STROKE; ink.strokeWidth = 4f * d; ink.color = p.halo.toArgb()
            c.drawText(m.text, 0f, base, ink)
            ink.style = Paint.Style.FILL; ink.color = (if (m.kind == LabelKind.Road) p.label else p.place).toArgb()
            c.drawText(m.text, 0f, base, ink)
            c.restore()
            placed++
        }
    }

    private fun fits(m: MapLabel, z: Float) = when (m.kind) {
        LabelKind.City -> z < 14.5f
        LabelKind.Town -> z in 8f..15.5f
        LabelKind.Area -> z in 11.5f..16.2f && (z > 13.2f || m.rank < 90)
        LabelKind.Road -> z > (if (m.rank <= 65) 12.5f else if (m.rank <= 85) 14f else 15.2f)
    }

    private fun DrawScope.target(s: MapState, route: Route, world: Double, cards: List<Rect>) {
        for (v in route.vias) {
            two[0] = ((Mercator.x(v.place.lon ?: continue) - s.x) * world).toFloat(); two[1] = ((Mercator.y(v.place.lat ?: continue) - s.y) * world).toFloat()
            if (hypot(two[0], two[1]) > size.maxDimension * 2.5f) continue
            cam.mapPoints(two)
            val o = Offset(two[0], two[1])
            drawCircle(p.route, 12f * d, o)
            drawCircle(p.routeEdge, 6f * d, o)
        }
        val i = route.size - 1
        two[0] = ((route.x[i] - s.x) * world).toFloat(); two[1] = ((route.y[i] - s.y) * world).toFloat()
        if (hypot(two[0], two[1]) > size.maxDimension * 2.5f) return
        cam.mapPoints(two)
        val o = Offset(two[0], two[1])
        // Half a pin sticking out from behind a card says nothing.
        if (cards.any { it.contains(Offset(o.x / size.width, o.y / size.height)) }) return
        val r = 15f * d
        val head = o - Offset(0f, r * 1.9f)
        drawOval(Color.Black.copy(alpha = 0.28f), o - Offset(r * 0.7f, r * 0.25f), Size(r * 1.4f, r * 0.5f))
        val pin = androidx.compose.ui.graphics.Path().apply {
            arcTo(Rect(head, r), 150f, 240f, true)
            lineTo(o.x, o.y); close()
        }
        drawPath(pin, p.route)
        drawCircle(p.routeEdge, r * 0.42f, head)
    }

    /** The car in the theme's own shape: an outline that stands out from any road, then the colour of the route. */
    private fun marked(c: android.graphics.Canvas) {
        val medal = p.marker == Marker.Medal
        if (medal) {
            line.style = Paint.Style.FILL
            line.color = p.puck.toArgb(); c.drawCircle(0f, 0f, 1.12f, line)
            line.color = p.route.toArgb(); c.drawCircle(0f, 0f, 0.95f, line)
            c.translate(0f, -0.06f); c.scale(0.66f, 0.66f)
        } else {
            line.style = Paint.Style.FILL_AND_STROKE
            line.color = (if (p.marker == Marker.Block) p.routeEdge else p.casing).toArgb(); line.strokeWidth = 0.42f; c.drawPath(shape, line)
            line.color = p.puck.toArgb(); line.strokeWidth = 0.16f; c.drawPath(shape, line)
        }
        line.style = Paint.Style.FILL
        line.color = (if (medal || p.marker == Marker.Plane) p.puck else p.route).toArgb()
        if (!medal && p.marker != Marker.Plane) c.scale(0.84f, 0.84f)
        c.drawPath(shape, line)
        line.style = Paint.Style.STROKE
    }

    private fun DrawScope.car(s: MapState, world: Double, th: Double) {
        two[0] = ((s.carX - s.x) * world).toFloat(); two[1] = ((s.carY - s.y) * world).toFloat()
        if (hypot(two[0], two[1]) > size.maxDimension * 2f) return
        cam.mapPoints(two)
        val o = Offset(two[0], two[1])
        val r = 27f * d
        if (!p.flat) drawCircle(Brush.radialGradient(listOf(p.route.copy(alpha = 0.42f), p.route.copy(alpha = 0f)), o, r * 2.6f), r * 2.6f, o)
        drawIntoCanvas {
            val c = it.nativeCanvas
            c.save()
            c.translate(o.x, o.y)
            c.scale(1f, cos(th).toFloat().coerceAtLeast(0.6f))
            c.rotate(s.carHeading - s.bearing)
            c.scale(r, r)
            if (p.marker != Marker.Arrow) { marked(c); c.restore(); return@drawIntoCanvas }
            line.style = Paint.Style.FILL_AND_STROKE
            line.color = Color.Black.copy(alpha = 0.30f).toArgb(); line.strokeWidth = 0.34f
            c.save(); c.translate(0f, 0.10f); c.drawPath(puck, line); c.restore()
            line.color = p.puck.toArgb(); line.strokeWidth = 0.24f
            c.drawPath(puck, line)
            line.style = Paint.Style.FILL
            line.color = p.route.toArgb()
            c.scale(0.86f, 0.86f)
            c.drawPath(puck, line)
            line.style = Paint.Style.STROKE
            c.restore()
        }
    }
}

/** Closer in town, further out at speed: roughly the next fifteen seconds of road. */
fun zoomFor(mps: Float?): Float = when {
    mps == null -> 15.8f
    mps < 8f -> 16.5f
    mps < 17f -> 16f
    mps < 25f -> 15.3f
    else -> 14.6f
}
