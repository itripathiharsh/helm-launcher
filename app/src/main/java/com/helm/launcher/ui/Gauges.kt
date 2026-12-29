package com.helm.launcher.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.CacheDrawScope
import androidx.compose.ui.draw.DrawResult
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.coerceAtLeast
import androidx.compose.ui.unit.coerceIn
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.min
import androidx.compose.ui.unit.sp
import com.helm.launcher.theme.GaugeStyle
import com.helm.launcher.theme.HelmTheme
import com.helm.launcher.theme.LocalHelm
import com.helm.launcher.theme.kept
import com.helm.launcher.theme.readableOn
import kotlinx.coroutines.flow.collectLatest
import kotlin.math.cos
import kotlin.math.sin

/**
 * [speed] is in display units, null while GPS is searching. The dial is painted once; only the moving
 * part is redrawn, and only the digits recompose, at most once per GPS fix.
 */
@Composable
fun SpeedGauge(speed: () -> Float?, max: Int, unit: String, limit: Int, animate: Boolean, modifier: Modifier = Modifier, resting: Boolean = false) {
    val t = LocalHelm.current
    val latest by rememberUpdatedState(speed)
    val shown = remember { Animatable(speed() ?: 0f) }
    LaunchedEffect(animate) {
        snapshotFlow { latest() ?: 0f }.collectLatest { if (animate) shown.animateTo(it, tween(650, easing = LinearOutSlowInEasing)) else shown.snapTo(it) }
    }
    val digits by remember { derivedStateOf { latest()?.let { Math.round(it) } } }
    val over = limit > 0 && (digits ?: 0) > limit
    val accent = if (over) t.colors.danger else t.colors.primary
    // Quarter steps look just as smooth, and a small change of speed paints the dial a few times instead of forty.
    val stepped by remember { derivedStateOf { Math.round(shown.value * 4) / 4f } }
    val fraction = { (stepped / max).coerceIn(0f, 1f) }
    val measurer = rememberTextMeasurer(32)

    BoxWithConstraints(modifier.fillMaxSize(), Alignment.Center) {
        val w = maxWidth
        val h = maxHeight
        val side = min(w, h)
        // A dial needs height for its scale; a shallow space gets clean digits instead.
        val wanted = t.gauge
        val style = if (side < 150.dp && wanted in setOf(GaugeStyle.Arc, GaugeStyle.Needle, GaugeStyle.Ring, GaugeStyle.Tourer, GaugeStyle.Tube) + roundDials || h < 96.dp && wanted > GaugeStyle.Digits && !(wanted == GaugeStyle.Beam && h > 50.dp && w > h * 1.7f)) GaugeStyle.Digits else wanted
        when (style) {
            GaugeStyle.Arc -> {
                Dial { arc(t, accent, max, measurer, fraction) }
                Readout(digits, unit, side * 0.36f, limit, over)
            }
            GaugeStyle.Ring -> {
                Dial { ring(t, accent, fraction) }
                Readout(digits, unit, side * 0.36f, limit, over)
            }
            GaugeStyle.Needle -> {
                Dial { needle(t, accent, max, measurer, fraction) }
                Box(Modifier.offset(y = side * 0.27f)) { Readout(digits, unit, side * 0.17f, limit, over) }
            }
            GaugeStyle.HalfDisc -> {
                val r = min(w * 0.5f, h * 0.80f)
                Box(Modifier.size(r * 2, r * 1.22f), Alignment.BottomCenter) {
                    Dial { halfDial(t, accent, max, measurer, fraction) }
                    Readout(digits, unit, r * 0.50f, limit, over)
                }
            }
            GaugeStyle.Digits -> Readout(digits, unit, min(h * 0.62f, w * 0.52f), limit, over)
            GaugeStyle.Strip, GaugeStyle.Segments -> Column(Modifier.fillMaxSize(), Arrangement.Center, Alignment.CenterHorizontally) {
                val band = (h * 0.20f).coerceIn(30.dp, 72.dp)
                if (style == GaugeStyle.Strip) Dial(Modifier.fillMaxWidth().height(band)) { strip(t, accent, fraction) }
                Box(Modifier.weight(1f), Alignment.Center) { Readout(digits, unit, min((h - band) * 0.62f, w * 0.52f), limit, over) }
                if (style == GaugeStyle.Segments) Dial(Modifier.fillMaxWidth().height(band)) { segments(t, accent, max, measurer, fraction) }
            }
            else -> NewGauge(style, Speed(digits, { stepped }, fraction, max, unit, limit, over, accent, measurer, resting), w, h)
        }
    }
}

/** A dial is kept apart from its panel, so a moving needle repaints the dial alone. The glow of a pointer may reach past the edge. */
@Composable
internal fun Dial(m: Modifier = Modifier.fillMaxSize(), d: CacheDrawScope.() -> DrawResult) = Spacer(m.kept(24.dp).drawWithCache(d))

/** Stands in for the speedometer until there is a speed to show. */
@Composable
fun SpeedLater(modifier: Modifier = Modifier) {
    val t = LocalHelm.current
    Column(modifier, Arrangement.spacedBy(10.dp, Alignment.CenterVertically), Alignment.CenterHorizontally) {
        HelmIcon(Icon.Gauge, t.colors.muted, 44.dp)
        HText("Speed shows here when you drive", t.body(19.sp, t.colors.muted), maxLines = 3, align = TextAlign.Center)
    }
}

@Composable
internal fun Readout(digits: Int?, unit: String, size: Dp, limit: Int, over: Boolean, resting: Boolean = false, ink: Brush? = null, note: Color? = null) {
    val t = LocalHelm.current
    Column(verticalArrangement = Arrangement.spacedBy(size * 0.05f), horizontalAlignment = Alignment.CenterHorizontally) {
        HText(digits?.toString() ?: "–", t.number(size.value.coerceAtLeast(28f).sp, if (over) t.colors.danger else t.colors.text).let { if (ink != null && !over) it.copy(brush = ink) else it })
        when {
            digits == null && !resting -> Label("No GPS signal")
            // A filled badge as well as a colour change, so the warning doesn't rely on seeing red.
            over -> Box(Modifier.background(t.colors.danger, t.smallShape).padding(horizontal = 14.dp, vertical = 3.dp)) { HText("Limit $limit", t.body(19.sp, readableOn(t.colors.danger))) }
            else -> HText(unit, t.body((size.value * 0.19f).coerceIn(18f, 26f).sp, note ?: t.colors.muted))
        }
    }
}

internal fun CacheDrawScope.square(inset: Float): Rect {
    val s = size.minDimension - inset * 2
    return Rect(Offset((size.width - s) / 2, (size.height - s) / 2), Size(s, s))
}

private fun HelmTheme.track(): Color = if (colors.isLight) lerp(colors.surfaceHigh, colors.outline, 0.55f) else lerp(colors.surfaceHigh, colors.outline, 0.45f)

internal fun polar(c: Offset, r: Float, deg: Float): Offset {
    val a = Math.toRadians(deg.toDouble())
    return Offset(c.x + (r * cos(a)).toFloat(), c.y + (r * sin(a)).toFloat())
}

/** Scale numbers sitting on a circle. */
internal fun CacheDrawScope.figures(t: HelmTheme, m: TextMeasurer, max: Int, every: Int, c: Offset, r: Float, start: Float, sweep: Float, sp: Float, color: Color = t.colors.muted) = (0..max step every).map { v ->
    val l = m.measure(v.toString(), t.number(sp.sp, color).copy(shadow = null))
    val p = polar(c, r, start + sweep * v / max)
    l to Offset(p.x - l.size.width / 2f, p.y - l.size.height / 2f)
}

/** Seventy-odd fine marks that light up behind a bright pointer, like a high-end watch bezel. */
private fun CacheDrawScope.arc(t: HelmTheme, accent: Color, max: Int, m: TextMeasurer, f: () -> Float): DrawResult {
    val r = square(3.dp.toPx())
    val c = r.center
    val rad = r.width / 2
    val start = 135f
    val sweep = 270f
    val n = 72
    val track = t.track()
    val every = if (max > 150) 60 else 40
    val marks = figures(t, m, max, every, c, rad * 0.74f, start, sweep, (rad / density * 0.105f).coerceIn(12f, 20f))
    val from = t.colors.secondary
    return onDrawBehind {
        val lit = f() * n
        for (i in 0..n) {
            val major = i % (n * every / 2 / max).coerceAtLeast(1) == 0
            val a = start + sweep * i / n
            val on = i <= lit && lit > 0.2f
            val color = if (on) lerp(from, accent, (i / lit.coerceAtLeast(1f)).coerceIn(0f, 1f)) else track
            drawLine(color, polar(c, rad * (if (major) 0.87f else 0.905f), a), polar(c, rad * 0.985f, a), rad * (if (on) 0.017f else 0.012f), StrokeCap.Round)
        }
        marks.forEach { (l, p) -> drawText(l, topLeft = p) }
        if (lit > 0.2f) {
            val a = start + sweep * f()
            drawCircle(Brush.radialGradient(listOf(from.copy(alpha = 0.40f), from.copy(alpha = 0f)), polar(c, rad * 0.92f, a), rad * 0.24f), rad * 0.24f, polar(c, rad * 0.92f, a))
            drawLine(accent, polar(c, rad * 0.82f, a), polar(c, rad, a), rad * 0.034f, StrokeCap.Round)
        }
    }
}

private fun CacheDrawScope.ring(t: HelmTheme, accent: Color, f: () -> Float): DrawResult {
    val width = size.minDimension * 0.046f
    val r = square(width * 2.1f)
    val s = Stroke(width, cap = StrokeCap.Round)
    val track = t.track()
    // The colour runs along the arc itself, so the leading end is always the bright one.
    val brush = Brush.sweepGradient(0f to t.colors.secondary, 0.38f to lerp(t.colors.secondary, accent, 0.5f), 0.75f to accent, 1f to accent, center = r.center)
    val halos = listOf(4.2f to 0.05f, 3.0f to 0.08f, 2.0f to 0.14f).map { (k, a) -> Stroke(width * k, cap = StrokeCap.Round) to a }
    val well = Brush.radialGradient(0.0f to accent.copy(alpha = 0.10f), 0.8f to accent.copy(alpha = 0.02f), 1f to accent.copy(alpha = 0f), center = r.center, radius = r.width / 2)
    return onDrawBehind {
        drawCircle(well, r.width / 2, r.center)
        rotate(135f, r.center) {
            drawArc(track, 0f, 270f, false, r.topLeft, r.size, style = s)
            val a = 270f * f()
            if (a > 0.5f) {
                for ((st, al) in halos) drawArc(brush, 0f, a, false, r.topLeft, r.size, alpha = al, style = st)
                drawArc(brush, 0f, a, false, r.topLeft, r.size, style = s)
                val tip = polar(r.center, r.width / 2, a)
                drawCircle(accent.copy(alpha = 0.35f), width * 1.1f, tip)
                drawCircle(Color.White, width * 0.32f, tip)
            }
        }
    }
}

/** A real instrument: metal bezel, recessed face, applied figures and a needle that throws a shadow. */
private fun CacheDrawScope.needle(t: HelmTheme, accent: Color, max: Int, m: TextMeasurer, f: () -> Float): DrawResult {
    val r = square(3.dp.toPx())
    val c = r.center
    val rad = r.width / 2
    val sweep = 270f
    val start = 135f
    val k = t.colors
    val every = 20
    val marks = figures(t, m, max, every, c, rad * 0.665f, start, sweep, (rad / density * 0.125f).coerceIn(12f, 26f)).map { it }
    val metal = Brush.sweepGradient(
        0f to lerp(k.primary, Color.Black, 0.45f), 0.12f to lerp(k.primary, Color.White, 0.35f), 0.30f to lerp(k.primary, Color.Black, 0.50f), 0.55f to lerp(k.primary, Color.Black, 0.20f),
        0.68f to lerp(k.primary, Color.White, 0.55f), 0.85f to lerp(k.primary, Color.Black, 0.35f), 1f to lerp(k.primary, Color.Black, 0.45f), center = c,
    )
    val face = Brush.radialGradient(0f to lerp(k.surfaceHigh, k.surface, 0.2f), 0.7f to k.surface, 1f to lerp(k.surface, Color.Black, if (k.isLight) 0.10f else 0.45f), center = c, radius = rad * 0.93f)
    val hub = Brush.radialGradient(listOf(lerp(k.primary, Color.White, 0.5f), lerp(k.primary, Color.Black, 0.45f)), Offset(c.x - rad * 0.03f, c.y - rad * 0.03f), rad * 0.11f)
    val hand = Path().apply {
        moveTo(c.x + rad * 0.86f, c.y - rad * 0.006f); lineTo(c.x + rad * 0.86f, c.y + rad * 0.006f)
        lineTo(c.x - rad * 0.20f, c.y + rad * 0.030f); lineTo(c.x - rad * 0.20f, c.y - rad * 0.030f); close()
    }
    val hot = if (accent == k.primary) Color(0xFFFF6A3D) else accent
    val steps = max / 5
    return onDrawBehind {
        drawCircle(Brush.radialGradient(0.90f to Color.Black.copy(alpha = 0.35f), 1f to Color.Transparent, center = c, radius = rad * 1.04f), rad * 1.04f, c)
        drawCircle(metal, rad, c)
        drawCircle(Color.Black.copy(alpha = 0.55f), rad * 0.955f, c)
        drawCircle(face, rad * 0.935f, c)
        for (i in 0..steps) {
            val v = i * 5
            val major = v % every == 0
            val mid = v % 10 == 0
            val a = start + sweep * v / max
            drawLine(
                if (major) k.primary else if (mid) k.text else k.muted.copy(alpha = 0.6f), polar(c, rad * (if (major) 0.80f else if (mid) 0.84f else 0.865f), a), polar(c, rad * 0.90f, a),
                rad * (if (major) 0.024f else if (mid) 0.013f else 0.008f),
            )
        }
        marks.forEach { (l, p) -> drawText(l, topLeft = p) }
        val a = start + sweep * f()
        rotate(a, c + Offset(0f, rad * 0.025f)) { drawPath(hand, Color.Black.copy(alpha = 0.35f), alpha = 0.8f) }
        rotate(a, c) { drawPath(hand, hot) }
        drawCircle(Color.Black.copy(alpha = 0.4f), rad * 0.115f, c + Offset(0f, rad * 0.015f))
        drawCircle(hub, rad * 0.105f, c)
        drawCircle(k.surface, rad * 0.030f, c)
    }
}

private fun CacheDrawScope.halfDial(t: HelmTheme, accent: Color, max: Int, m: TextMeasurer, f: () -> Float): DrawResult {
    val rad = size.width / 2 - 2.dp.toPx()
    val c = Offset(size.width / 2, rad + 2.dp.toPx())
    val thick = rad * 0.13f
    val mid = rad - thick / 2
    val box = Rect(c, mid)
    val s = Stroke(thick, cap = StrokeCap.Round)
    val track = t.track()
    val brush = Brush.linearGradient(listOf(t.colors.secondary, accent), Offset(c.x - rad, c.y), Offset(c.x + rad * 0.4f, c.y - rad))
    val marks = figures(t, m, max, if (max > 150) 60 else 40, c, rad * 0.70f, 172f, 196f, (rad / density * 0.105f).coerceIn(12f, 20f))
    return onDrawBehind {
        drawArc(track, 172f, 196f, false, box.topLeft, box.size, style = s)
        marks.forEach { (l, p) -> drawText(l, topLeft = p) }
        val a = 196f * f()
        if (a > 0.5f) {
            drawArc(brush, 172f, a, false, box.topLeft, box.size, style = s)
            val tip = polar(c, mid, 172f + a)
            drawCircle(Color.Black.copy(alpha = 0.18f), thick * 0.74f, tip + Offset(0f, thick * 0.12f))
            drawCircle(Color.White, thick * 0.66f, tip)
            drawCircle(accent, thick * 0.34f, tip)
        }
    }
}

/** Rises towards the red end like a race car's shift lights. */
private fun CacheDrawScope.strip(t: HelmTheme, accent: Color, f: () -> Float): DrawResult {
    val n = 36
    val gap = 3.5.dp.toPx()
    val lean = size.height * 0.30f
    val w = (size.width - lean - gap * (n - 1)) / n
    val cells = List(n) { i ->
        val x = i * (w + gap)
        val p = i / (n - 1f)
        val top = size.height * (0.62f - 0.62f * p * p)
        val k = (size.height - top) / size.height
        Path().apply { moveTo(x + lean * k, top); lineTo(x + w + lean * k, top); lineTo(x + w, size.height); lineTo(x, size.height); close() }
    }
    val track = t.track()
    return onDrawBehind {
        val lit = f() * n
        cells.forEachIndexed { i, p ->
            val on = i < lit
            drawPath(p, if (!on) track else lerp(t.colors.text, accent, (i / (n * 0.45f)).coerceIn(0f, 1f)))
        }
    }
}

private fun CacheDrawScope.segments(t: HelmTheme, accent: Color, max: Int, m: TextMeasurer, f: () -> Float): DrawResult {
    val n = 30
    val gap = 4.dp.toPx()
    val w = (size.width - gap * (n - 1)) / n
    val style = t.number(15.sp, t.colors.muted)
    val marks = (0..3).map { m.measure("${max * it / 3}", style) }
    val h = size.height - marks[0].size.height - 6.dp.toPx()
    val track = t.track()
    return onDrawBehind {
        val lit = f() * n
        for (i in 0 until n) {
            val on = i < lit
            val fill = if (on) Brush.verticalGradient(listOf(lerp(accent, Color.White, 0.30f), accent), endY = h) else Brush.verticalGradient(listOf(track.copy(alpha = 0.7f), track), endY = h)
            drawRect(fill, Offset(i * (w + gap), 0f), Size(w, h))
        }
        marks.forEachIndexed { i, l -> drawText(l, topLeft = Offset(((size.width - l.size.width) * i / 3f), size.height - l.size.height)) }
    }
}
