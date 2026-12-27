package com.helm.launcher.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.CacheDrawScope
import androidx.compose.ui.draw.DrawResult
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.PathMeasure
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.drawText
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.coerceAtMost
import androidx.compose.ui.unit.coerceIn
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.min
import androidx.compose.ui.unit.sp
import com.helm.launcher.theme.GaugeStyle
import com.helm.launcher.theme.HelmTheme
import com.helm.launcher.theme.LocalHelm
import com.helm.launcher.theme.crispFrame
import com.helm.launcher.theme.crispPx
import kotlin.math.abs
import kotlin.math.roundToInt

/** Everything a dial needs to know. [value] and [fraction] are read while drawing, so a moving needle recomposes nothing. */
internal class Speed(val digits: Int?, val value: () -> Float, val fraction: () -> Float, val max: Int, val unit: String, val limit: Int, val over: Boolean, val accent: Color, val measurer: TextMeasurer, val resting: Boolean) {
    /** What goes under the number. */
    val under: String get() = if (digits == null && !resting) "No GPS signal" else if (over) "Limit $limit" else unit
}

/** The instruments of the signature and the crisp themes. */
@Composable
internal fun NewGauge(style: GaugeStyle, s: Speed, w: Dp, h: Dp) {
    val t = LocalHelm.current
    val c = t.colors
    val side = min(w, h)
    @Composable fun Dial(m: Modifier = Modifier.fillMaxSize(), d: CacheDrawScope.() -> DrawResult) = Spacer(m.drawWithCache(d))
    when (style) {
        GaugeStyle.Tourer -> { Dial { tourer(t, s) }; Readout(s.digits, s.unit, side * 0.17f, s.limit, s.over, s.resting) }
        GaugeStyle.Tube -> { Dial { tube(t, s) }; Readout(s.digits, s.unit, side * 0.34f, s.limit, s.over, s.resting) }
        GaugeStyle.Ruler -> Column(Modifier.fillMaxSize(), Arrangement.Center, Alignment.CenterHorizontally) {
            val band = (h * 0.24f).coerceIn(44.dp, 84.dp)
            Box(Modifier.weight(1f), Alignment.Center) { Readout(s.digits, s.unit, min((h - band) * 0.62f, w * 0.52f), s.limit, s.over, s.resting) }
            Dial(Modifier.fillMaxWidth().height(band)) { ruler(t, s) }
        }
        GaugeStyle.Meter -> {
            val high = min(h, w * 0.74f)
            Box(Modifier.size(min(w, high * 1.6f), high), Alignment.BottomCenter) {
                Dial { meter(t, s) }
                // Printed on the lit face, so it is dark in every theme.
                Column(Modifier.padding(bottom = high * 0.055f), horizontalAlignment = Alignment.CenterHorizontally) {
                    HText(s.digits?.toString() ?: "–", t.number((high.value * 0.24f).coerceAtLeast(24f).sp, if (s.over) Color(0xFFA80F0F) else Color(0xFF22170F)).copy(shadow = null))
                    HText(s.under, t.body((high.value * 0.085f).coerceIn(16f, 22f).sp, if (s.over) Color(0xFFA80F0F) else Color(0xFF4A3829)))
                }
            }
        }
        GaugeStyle.Tape -> {
            val wide = min(w, 190.dp)
            Column(Modifier.width(wide).fillMaxHeight(), Arrangement.spacedBy(6.dp), Alignment.CenterHorizontally) {
                Box(Modifier.weight(1f).fillMaxWidth(), Alignment.Center) {
                    Dial { tape(t, s) }
                    Box(Modifier.padding(end = wide * 0.18f)) { HText(s.digits?.toString() ?: "–", t.number(min(wide * 0.30f, h * 0.30f).value.sp, if (s.over) c.danger else c.text)) }
                }
                if (h > 150.dp) Under(s, 19f)
            }
        }
        GaugeStyle.Dots, GaugeStyle.Lcd -> Column(Modifier.fillMaxSize(), Arrangement.Center, Alignment.CenterHorizontally) {
            val band = (h * 0.16f).coerceIn(20.dp, 48.dp)
            val f = style.figures
            val text = s.digits?.toString() ?: "-"
            // Sized for three figures, so the number doesn't jump at 100.
            val tall = min((h - band - 34.dp), w * (0.94f / f.width("188"))).coerceIn(28.dp, 220.dp)
            Column(Modifier.weight(1f), Arrangement.spacedBy(tall * 0.07f, Alignment.CenterVertically), Alignment.CenterHorizontally) {
                BigFigures(text, tall.value, f, color = if (s.over) c.danger else c.text)
                Under(s, 20f)
            }
            Dial(Modifier.fillMaxWidth().height(band)) { if (style == GaugeStyle.Dots) dots(t, s) else bars(t, s) }
        }
        else -> Row(Modifier.fillMaxSize(), Arrangement.spacedBy((w * 0.06f).coerceAtMost(24.dp)), Alignment.CenterVertically) {
            Dial(Modifier.width((w * 0.22f).coerceIn(36.dp, 88.dp)).fillMaxHeight()) { stack(t, s) }
            BoxWithConstraints(Modifier.weight(1f).fillMaxHeight(), Alignment.Center) { Readout(s.digits, s.unit, min(maxHeight * 0.66f, maxWidth * 0.80f), s.limit, s.over, s.resting) }
        }
    }
}

/** Blue lacquer, chrome and cream: large figures, a red needle, and the speed itself on the hub. */
private fun CacheDrawScope.tourer(t: HelmTheme, s: Speed): DrawResult {
    val r = square(2.dp.toPx())
    val o = r.center
    val rad = r.width / 2
    val c = t.colors
    val start = 135f
    val sweep = 270f
    val every = if (s.max > 150) 20 else 10
    val marks = figures(t, s.measurer, s.max, every, o, rad * 0.655f, start, sweep, (rad / density * 0.135f).coerceIn(12f, 28f), c.text)
    val rim = chrome(c.primary, o)
    val dark = lerp(c.surface, Color.Black, 0.25f)
    val lit = lerp(c.surfaceHigh, c.primary, 0.10f)
    // Rays pressed into the metal, brightest where the light falls.
    val face = Brush.sweepGradient(0f to dark, 0.12f to lit, 0.25f to dark, 0.40f to dark, 0.62f to lit, 0.75f to lerp(lit, Color.White, 0.10f), 0.88f to lit, 1f to dark, center = o)
    val hub = Brush.verticalGradient(listOf(lerp(c.surfaceHigh, Color.White, 0.10f), lerp(c.bg, Color.Black, 0.3f)), o.y - rad * 0.36f, o.y + rad * 0.36f)
    val hand = Path().apply { moveTo(o.x + rad * 0.88f, o.y - rad * 0.007f); lineTo(o.x + rad * 0.88f, o.y + rad * 0.007f); lineTo(o.x + rad * 0.30f, o.y + rad * 0.030f); lineTo(o.x + rad * 0.30f, o.y - rad * 0.030f); close() }
    val ring = Rect(o, rad * 0.905f)
    val steps = s.max / 5
    val hot = if (s.over) s.accent else c.secondary
    return onDrawBehind {
        drawCircle(Brush.radialGradient(0.88f to Color.Black.copy(alpha = 0.55f), 1f to Color.Transparent, center = o, radius = rad * 1.05f), rad * 1.05f, o)
        drawCircle(rim, rad, o)
        drawCircle(Color.Black, rad * 0.955f, o)
        drawCircle(face, rad * 0.94f, o)
        for (i in 0..steps) {
            val v = i * 5
            val major = v % every == 0
            val a = start + sweep * v / s.max
            drawLine(if (major) c.text else c.muted.copy(alpha = 0.75f), polar(o, rad * (if (major) 0.775f else 0.825f), a), polar(o, rad * 0.875f, a), rad * (if (major) 0.020f else 0.009f))
        }
        marks.forEach { (l, p) -> drawText(l, topLeft = p) }
        val f = s.fraction()
        if (f > 0.003f) drawArc(hot, start, sweep * f, false, ring.topLeft, ring.size, style = Stroke(rad * 0.028f))
        val a = start + sweep * f
        rotate(a, o + Offset(0f, rad * 0.03f)) { drawPath(hand, Color.Black.copy(alpha = 0.45f)) }
        rotate(a, o) { drawPath(hand, hot) }
        drawCircle(Color.Black.copy(alpha = 0.5f), rad * 0.385f, o + Offset(0f, rad * 0.02f))
        drawCircle(rim, rad * 0.37f, o)
        drawCircle(hub, rad * 0.345f, o)
    }
}

internal fun chrome(c: Color, o: Offset) = Brush.sweepGradient(
    0f to lerp(c, Color.Black, 0.55f), 0.10f to lerp(c, Color.White, 0.5f), 0.24f to lerp(c, Color.Black, 0.60f), 0.42f to lerp(c, Color.Black, 0.25f), 0.55f to lerp(c, Color.Black, 0.62f),
    0.68f to lerp(c, Color.White, 0.85f), 0.80f to lerp(c, Color.Black, 0.45f), 0.92f to lerp(c, Color.White, 0.25f), 1f to lerp(c, Color.Black, 0.55f), center = o,
)

/** A six-sided tube that fills with light. */
private fun CacheDrawScope.tube(t: HelmTheme, s: Speed): DrawResult {
    val c = t.colors
    val o = Offset(size.width / 2, size.height / 2 + size.minDimension * 0.03f)
    val th = size.minDimension * 0.030f
    val rad = size.minDimension / 2 - th * 2.4f
    fun shape(r: Float) = Path().apply { listOf(118f, 180f, 240f, 300f, 0f, 62f).forEachIndexed { i, a -> val p = corner(o, r, a); if (i == 0) moveTo(p.x, p.y) else lineTo(p.x, p.y) } }
    val way = shape(rad)
    val inner = shape(rad * 0.84f)
    val soft = PathEffect.cornerPathEffect(rad * 0.16f)
    val m = PathMeasure().apply { setPath(way, false) }
    val part = Path()
    val brush = if (s.over) Brush.linearGradient(listOf(s.accent, s.accent)) else Brush.linearGradient(listOf(c.secondary, s.accent), Offset(o.x - rad, o.y + rad), Offset(o.x + rad, o.y - rad))
    fun line(k: Float) = Stroke(th * k, cap = StrokeCap.Round, join = StrokeJoin.Round, pathEffect = soft)
    val halos = listOf(5.5f to 0.07f, 3.6f to 0.13f, 2.1f to 0.28f).map { (k, a) -> line(k) to a }
    val body = line(1f)
    val core = line(0.32f)
    val fine = line(0.18f)
    val track = lerp(c.surfaceHigh, c.secondary, 0.22f)
    return onDrawBehind {
        drawPath(way, track, style = body)
        drawPath(inner, c.secondary.copy(alpha = 0.55f), style = fine)
        val f = s.fraction()
        if (f > 0.004f) {
            part.rewind()
            m.getSegment(0f, m.length * f, part, true)
            for ((st, a) in halos) drawPath(part, brush, alpha = a, style = st)
            drawPath(part, brush, style = body)
            drawPath(part, Color.White.copy(alpha = 0.92f), style = core)
        }
    }
}

/** The scale slides under a fixed red mark. */
private fun CacheDrawScope.ruler(t: HelmTheme, s: Speed): DrawResult {
    val c = t.colors
    val labels = (0..s.max step 20).map { s.measurer.measure(it.toString(), t.number(17.sp, c.muted)) }
    val unit = size.width / 90f
    val top = 9.dp.toPx()
    return onDrawBehind {
        val v = s.value().coerceIn(0f, s.max.toFloat())
        val mid = size.width / 2
        clipRect {
            drawRect(c.text, Offset(0f, top), Size(size.width, 1.5f * density))
            for (i in 0..s.max / 2) {
                val n = i * 2
                val x = mid + (n - v) * unit
                if (x < -40f || x > size.width + 40f) continue
                val major = n % 20 == 0
                val len = if (major) 0.40f else if (n % 10 == 0) 0.28f else 0.15f
                drawRect(if (s.limit in 1 until n) c.danger else c.text, Offset(x - density * (if (major) 1f else 0.5f), top), Size(density * (if (major) 2f else 1f), size.height * len))
                if (major && x > labels[n / 20].size.width * 0.6f && x < size.width - labels[n / 20].size.width * 0.6f) labels[n / 20].let { drawText(it, topLeft = Offset(x - it.size.width / 2f, top + size.height * 0.42f)) }
            }
        }
        drawPath(Path().apply { moveTo(mid - top, 0f); lineTo(mid + top, 0f); lineTo(mid, top * 1.5f); close() }, s.accent)
        drawRect(s.accent, Offset(mid - density, 0f), Size(2 * density, size.height * 0.62f))
    }
}

/** The lit window of an old amplifier: cream paper, a black needle, red past the limit. */
private fun CacheDrawScope.meter(t: HelmTheme, s: Speed): DrawResult {
    val c = t.colors
    val w = size.width
    val h = size.height
    val o = Offset(w / 2, h * 1.18f)
    val rad = h * 0.92f
    // As wide a swing as the window has room for.
    val half = Math.toDegrees(kotlin.math.asin(((w / 2 - h * 0.11f) / (rad * 1.10f)).coerceIn(0.35f, 0.788f)).toDouble()).toFloat()
    val start = 270f - half
    val sweep = half * 2
    val ink = Color(0xFF22170F)
    val red = Color(0xFFB3261E)
    val every = if (s.max > 150) 40 else 20
    val marks = figures(t, s.measurer, s.max, every, o, rad * 1.095f, start, sweep, (h / density * 0.095f).coerceIn(12f, 22f), ink)
    val glass = Brush.verticalGradient(listOf(Color(0xFFFFF3D2), Color(0xFFF3D79B)), 0f, h)
    val lamp = Brush.radialGradient(listOf(Color(0xCCFFFFFF), Color(0x00FFFFFF)), Offset(w / 2, h * 0.1f), w * 0.5f)
    val r = CornerRadius(h * 0.06f)
    val b = 5.dp.toPx()
    val arc = Rect(o, rad)
    val from = if (s.limit > 0) (s.limit.toFloat() / s.max).coerceAtMost(1f) else 1f
    return onDrawBehind {
        drawRoundRect(Color(0xFF0C0806), cornerRadius = r)
        drawRoundRect(glass, Offset(b, b), Size(w - 2 * b, h - 2 * b), r)
        drawRoundRect(lamp, Offset(b, b), Size(w - 2 * b, h - 2 * b), r)
        clipRect(b, b, w - b, h - b) {
            drawArc(ink, start, sweep * from, false, arc.topLeft, arc.size, style = Stroke(1.8f * density))
            if (from < 1f) drawArc(red, start + sweep * from, sweep * (1 - from), false, arc.topLeft, arc.size, style = Stroke(5f * density))
            for (i in 0..s.max / 5) {
                val v = i * 5
                val a = start + sweep * v / s.max
                val major = v % every == 0
                drawLine(if (v > from * s.max) red else ink, polar(o, rad, a), polar(o, rad * (if (major) 1.05f else 1.03f), a), (if (major) 2.4f else 1.2f) * density)
            }
            marks.forEach { (l, p) -> drawText(l, topLeft = p) }
            val a = start + sweep * s.fraction()
            drawLine(ink.copy(alpha = 0.22f), polar(o + Offset(3 * density, 5 * density), rad * 0.68f, a), polar(o + Offset(3 * density, 5 * density), rad * 1.04f, a), 3f * density)
            drawLine(if (s.over) red else ink, polar(o, rad * 0.68f, a), polar(o, rad * 1.05f, a), 2.6f * density)
        }
        drawRect(Color.White.copy(alpha = 0.25f), Offset(b * 1.6f, b * 1.4f), Size(w - b * 3.2f, 1.2f * density))
    }
}

/** A tape running behind a fixed window, as pilots read it. */
private fun CacheDrawScope.tape(t: HelmTheme, s: Speed): DrawResult {
    val c = t.colors
    val w = size.width
    val h = size.height
    val per = h / 86f
    val labels = (0..s.max step 20).map { s.measurer.measure(it.toString(), t.number((w / density * 0.135f).coerceIn(15f, 24f).sp, c.muted)) }
    val mid = h / 2
    val box = (minOf(w * 0.42f, h * 0.40f)).roundToInt().toFloat()
    val right = w * 0.90f
    return onDrawBehind {
        val v = s.value().coerceIn(0f, s.max.toFloat())
        drawRect(c.surfaceHigh, size = Size(right, h))
        clipRect {
            for (i in 0..s.max / 5) {
                val n = i * 5
                val y = mid - (n - v) * per
                if (y < -30f || y > h + 30f) continue
                val major = n % 10 == 0
                drawRect(c.text, Offset(right - w * (if (major) 0.13f else 0.07f), y - density), Size(w * (if (major) 0.13f else 0.07f), 2 * density))
                if (n % 20 == 0) labels[n / 20].let { drawText(it, topLeft = Offset(right - w * 0.18f - it.size.width, y - it.size.height / 2f)) }
            }
            if (s.limit > 0) { val y = mid - (s.limit - v) * per; if (y > 0f) drawRect(c.danger, Offset(right, 0f), Size(w * 0.05f, y.coerceAtMost(h))) }
        }
        drawRect(c.outline, Offset(right - density, 0f), Size(2 * density, h))
        val window = Path().apply { moveTo(0f, mid - box / 2); lineTo(right - w * 0.10f, mid - box / 2); lineTo(right - w * 0.10f, mid - w * 0.06f); lineTo(right, mid); lineTo(right - w * 0.10f, mid + w * 0.06f); lineTo(right - w * 0.10f, mid + box / 2); lineTo(0f, mid + box / 2); close() }
        drawPath(window, Color.Black)
        drawPath(window, if (s.over) c.danger else s.accent, style = Stroke(2.5f * density))
    }
}

/** Ten fat steps, readable from the corner of the eye. */
private fun CacheDrawScope.stack(t: HelmTheme, s: Speed): DrawResult {
    val c = t.colors
    val n = 10
    return onDrawBehind {
        val gap = crispPx(3f)
        val cell = ((size.height + gap) / n - gap).toInt().coerceAtLeast(2).toFloat()
        val lit = s.fraction() * n
        for (i in 0 until n) {
            val y = (size.height - cell - i * (cell + gap)).roundToInt().toFloat()
            drawRect(lerp(c.surfaceHigh, c.outline, 0.30f), Offset(0f, y), Size(size.width.roundToInt().toFloat(), cell))
            val f = (lit - i).coerceIn(0f, 1f)
            if (f > 0f) { val k = (cell * f).roundToInt().toFloat(); drawRect(s.accent, Offset(0f, y + cell - k), Size(size.width.roundToInt().toFloat(), k)) }
        }
    }
}

private fun CacheDrawScope.dots(t: HelmTheme, s: Speed): DrawResult {
    val c = t.colors
    return onDrawBehind {
        val rows = 3
        val cell = (size.height / rows).toInt().coerceAtLeast(3)
        val gap = (cell / 5).coerceAtLeast(1)
        val cols = (size.width / cell).toInt().coerceAtLeast(1)
        val left = ((size.width - cols * cell + gap) / 2).toInt()
        val lit = (s.fraction() * cols).roundToInt()
        for (x in 0 until cols) for (y in 0 until rows) drawRect(if (x < lit) s.accent else lerp(c.surface, c.outline, 0.38f), Offset((left + x * cell).toFloat(), (y * cell).toFloat()), Size((cell - gap).toFloat(), (cell - gap).toFloat()))
    }
}

private fun CacheDrawScope.bars(t: HelmTheme, s: Speed): DrawResult = onDrawBehind {
    val c = t.colors
    val n = 24
    val gap = crispPx(2f)
    val cell = ((size.width + gap) / n - gap).toInt().coerceAtLeast(2).toFloat()
    val lit = (s.fraction() * n).roundToInt()
    for (i in 0 until n) {
        val tall = (size.height * (0.35f + 0.65f * i / (n - 1f))).roundToInt().toFloat()
        drawRect(if (i < lit) s.accent else c.text.copy(alpha = 0.10f), Offset(i * (cell + gap), size.height - tall), Size(cell, tall))
    }
}

/** Heading across the top of the map: letters slide past a fixed mark. */
@Composable
internal fun HeadingTape(heading: () -> Float?, modifier: Modifier) {
    val t = LocalHelm.current
    val c = t.colors
    val m = androidx.compose.ui.text.rememberTextMeasurer(24)
    Spacer(modifier.drawWithCache {
        val names = listOf("N", "3", "6", "E", "12", "15", "S", "21", "24", "W", "30", "33").mapIndexed { i, n -> m.measure(n, t.number(20.sp, if (i % 3 == 0) c.text else c.muted)) }
        val per = size.width / 130f
        onDrawBehind {
            drawRect(c.surface.copy(alpha = 0.92f))
            val at = heading() ?: 0f
            val mid = size.width / 2
            clipRect {
                for (i in 0 until 72) {
                    var d = i * 5f - at
                    d = ((d + 540f) % 360f) - 180f
                    if (abs(d) > 70f) continue
                    val x = mid + d * per
                    val major = i % 2 == 0
                    drawRect(c.text, Offset(x - density / 2, size.height - (if (major) 12f else 7f) * density), Size(density * 1.5f, (if (major) 12f else 7f) * density))
                    if (i % 6 == 0) names[i / 6].let { drawText(it, topLeft = Offset(x - it.size.width / 2f, 5 * density)) }
                }
            }
            drawRect(c.outline, Offset(0f, size.height - 2 * density), Size(size.width, 2 * density))
            drawPath(Path().apply { val k = 8 * density; moveTo(mid - k, size.height + 1); lineTo(mid + k, size.height + 1); lineTo(mid, size.height - k * 1.5f); close() }, c.primary)
        }
    })
}

/** The clock that matches [tourer], so the two sit side by side as a pair. */
@Composable
internal fun ChronoDial(hour24: Int, minute: Int, day: String, modifier: Modifier) {
    val t = LocalHelm.current
    val c = t.colors
    val m = androidx.compose.ui.text.rememberTextMeasurer(16)
    Spacer(modifier.drawWithCache {
        val r = square(2.dp.toPx())
        val o = r.center
        val rad = r.width / 2
        val rim = chrome(c.primary, o)
        val dark = lerp(c.surface, Color.Black, 0.25f)
        val lit = lerp(c.surfaceHigh, c.primary, 0.10f)
        val face = Brush.sweepGradient(0f to dark, 0.12f to lit, 0.25f to dark, 0.40f to dark, 0.62f to lit, 0.75f to lerp(lit, Color.White, 0.10f), 0.88f to lit, 1f to dark, center = o)
        val nums = (1..12).map { n -> val l = m.measure(n.toString(), t.number((rad / density * 0.17f).coerceIn(12f, 34f).sp)); val p = polar(o, rad * 0.655f, n * 30f - 90f); l to Offset(p.x - l.size.width / 2f, p.y - l.size.height / 2f) }
        val date = m.measure(day, t.body((rad / density * 0.095f).coerceIn(12f, 20f).sp, c.muted))
        onDrawBehind {
            drawCircle(Brush.radialGradient(0.88f to Color.Black.copy(alpha = 0.55f), 1f to Color.Transparent, center = o, radius = rad * 1.05f), rad * 1.05f, o)
            drawCircle(rim, rad, o); drawCircle(Color.Black, rad * 0.955f, o); drawCircle(face, rad * 0.94f, o)
            for (i in 0 until 60) { val big = i % 5 == 0; drawLine(if (big) c.text else c.muted.copy(alpha = 0.7f), polar(o, rad * (if (big) 0.80f else 0.845f), i * 6f), polar(o, rad * 0.885f, i * 6f), rad * (if (big) 0.020f else 0.008f)) }
            nums.forEach { (l, p) -> drawText(l, topLeft = p) }
            drawText(date, topLeft = Offset(o.x - date.size.width / 2f, o.y + rad * 0.24f))
            fun hand(deg: Float, len: Float, w: Float, color: Color) {
                for (k in 0..1) { val off = if (k == 0) Offset(0f, rad * 0.025f) else Offset.Zero; drawLine(if (k == 0) Color.Black.copy(alpha = 0.45f) else color, polar(o, rad * 0.10f, deg + 90f) + off, polar(o, rad * len, deg - 90f) + off, rad * w, StrokeCap.Round) }
            }
            hand((hour24 % 12) * 30f + minute * 0.5f, 0.44f, 0.058f, c.text)
            hand(minute * 6f, 0.76f, 0.036f, c.secondary)
            drawCircle(rim, rad * 0.085f, o); drawCircle(c.bg, rad * 0.035f, o)
        }
    })
}

@Composable
private fun Under(s: Speed, size: Float) {
    val t = LocalHelm.current
    HText(s.under, t.body(size.sp, if (s.over) t.colors.danger else t.colors.muted))
}
