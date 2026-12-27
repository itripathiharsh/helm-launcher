package com.helm.launcher.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.helm.launcher.theme.GaugeStyle
import com.helm.launcher.theme.HelmTheme
import com.helm.launcher.theme.LocalHelm
import com.helm.launcher.theme.readableOn
import kotlinx.coroutines.flow.collectLatest
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/**
 * [speed] is in display units, null while GPS is searching. The dial is painted once; only the moving
 * part is redrawn, and only the digits recompose, at most once per GPS fix.
 */
@Composable
fun SpeedGauge(speed: () -> Float?, max: Int, unit: String, limit: Int, animate: Boolean, modifier: Modifier = Modifier) {
    val t = LocalHelm.current
    val latest by rememberUpdatedState(speed)
    val shown = remember { Animatable(speed() ?: 0f) }
    LaunchedEffect(animate) {
        snapshotFlow { latest() ?: 0f }.collectLatest { if (animate) shown.animateTo(it, tween(650, easing = LinearOutSlowInEasing)) else shown.snapTo(it) }
    }
    val digits by remember { derivedStateOf { latest()?.let { Math.round(it) } } }
    val over = limit > 0 && (digits ?: 0) > limit
    val accent = if (over) t.colors.danger else t.colors.primary
    val fraction = { (shown.value / max).coerceIn(0f, 1f) }
    val measurer = rememberTextMeasurer()

    BoxWithConstraints(modifier.fillMaxSize(), Alignment.Center) {
        val w = maxWidth
        val h = maxHeight
        val side = minOf(w, h)
        @Composable fun Readout(size: Dp, m: Modifier = Modifier, unitBelow: Boolean = true) = Readout(digits, unit, size, limit, over, m, unitBelow)
        fun dial(m: Modifier = Modifier, d: CacheDrawScope.() -> DrawResult) = m.drawWithCache(d)

        when (t.gauge) {
            GaugeStyle.Arc -> {
                Spacer(dial(Modifier.fillMaxSize()) { arc(t, accent, 6.dp.toPx(), 270f, fraction, tick = true) })
                Readout(side * 0.38f)
            }
            GaugeStyle.Ring -> {
                Spacer(dial(Modifier.fillMaxSize()) { ring(t, accent, fraction) })
                Readout(side * 0.38f)
            }
            GaugeStyle.TwinArcs -> {
                Spacer(dial(Modifier.fillMaxSize()) { twinArcs(t, accent, fraction) })
                Readout(side * 0.38f)
            }
            GaugeStyle.Needle -> {
                Spacer(dial(Modifier.fillMaxSize()) { needle(t, accent, max, measurer, fraction) })
                Readout(side * 0.20f, Modifier.offset(y = side * 0.25f))
            }
            GaugeStyle.HalfDisc -> {
                // The number sits in the mouth of the arch, with the unit just under its baseline.
                val r = minOf(w * 0.5f, h * 0.78f)
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Box(Modifier.size(r * 2, r), Alignment.BottomCenter) {
                        Spacer(dial(Modifier.fillMaxSize()) { halfDisc(t, accent, r.toPx(), fraction) })
                        Number(digits, r * 0.44f, over)
                    }
                    UnitTag(digits, unit, r * 0.44f, limit, over)
                }
            }
            GaugeStyle.Level -> {
                Spacer(dial(Modifier.fillMaxSize().clip(t.smallShape)) { level(t, accent, fraction) })
                Readout(digits, unit, minOf(h * 0.42f, w * 0.38f), limit, over, Modifier, true, t.colors.text)
            }
            GaugeStyle.Digits -> Readout(minOf(h * 0.62f, w * 0.50f))
            else -> Column(Modifier.fillMaxSize(), Arrangement.SpaceBetween, Alignment.CenterHorizontally) {
                val band = (h * 0.22f).coerceIn(36.dp, 88.dp)
                val number = minOf((h - band) * 0.60f, w * 0.44f)
                val onTop = t.gauge == GaugeStyle.Strip
                val bar: @Composable () -> Unit = {
                    Spacer(dial(Modifier.fillMaxWidth().height(band)) {
                        when (t.gauge) {
                            GaugeStyle.Strip -> strip(t, accent, fraction)
                            GaugeStyle.Segments -> segments(t, accent, 20, 1, fraction)
                            GaugeStyle.Blocks -> segments(t, accent, 16, 2, fraction)
                            GaugeStyle.Tape -> tape(t, accent, max, measurer) { shown.value }
                            else -> bar(t, accent, max, measurer, fraction)
                        }
                    })
                }
                if (onTop) bar()
                Box(Modifier.weight(1f), Alignment.Center) { Readout(number, unitBelow = h > 230.dp) }
                if (!onTop) bar()
            }
        }
    }
}

@Composable
private fun Number(digits: Int?, size: Dp, over: Boolean) {
    val t = LocalHelm.current
    HText(digits?.toString() ?: "–", t.number(size.value.coerceAtLeast(28f).sp, if (over) t.colors.danger else t.colors.text))
}

@Composable
private fun UnitTag(digits: Int?, unit: String, size: Dp, limit: Int, over: Boolean, ink: Color = LocalHelm.current.colors.muted) {
    val t = LocalHelm.current
    when {
        digits == null -> HText("Finding GPS", t.label(18.sp, ink))
        // A filled badge as well as a colour change, so the warning doesn't rely on seeing red.
        over -> Box(Modifier.background(t.colors.danger, t.smallShape).padding(horizontal = 14.dp, vertical = 4.dp)) { HText("Limit $limit", t.body(20.sp, readableOn(t.colors.danger))) }
        else -> HText(unit, t.body((size.value * 0.2f).coerceIn(18f, 30f).sp, ink))
    }
}

@Composable
private fun Readout(digits: Int?, unit: String, size: Dp, limit: Int, over: Boolean, modifier: Modifier, unitBelow: Boolean, ink: Color = LocalHelm.current.colors.muted) {
    if (unitBelow) Column(modifier, Arrangement.spacedBy(size * 0.04f), Alignment.CenterHorizontally) { Number(digits, size, over); UnitTag(digits, unit, size, limit, over, ink) }
    else Row(modifier, Arrangement.spacedBy(12.dp), Alignment.CenterVertically) { Number(digits, size, over); UnitTag(digits, unit, size, limit, over, ink) }
}

private fun CacheDrawScope.square(inset: Float): Rect {
    val s = size.minDimension - inset * 2
    return Rect(Offset((size.width - s) / 2, (size.height - s) / 2), Size(s, s))
}

private fun HelmTheme.track(): Color = if (colors.isLight) colors.surfaceHigh else lerp(colors.surfaceHigh, colors.outline, 0.25f)

private fun CacheDrawScope.arc(t: HelmTheme, accent: Color, width: Float, sweep: Float, f: () -> Float, tick: Boolean): DrawResult {
    val r = square(width * 1.5f)
    val start = 90f + (360f - sweep) / 2
    val s = Stroke(width, cap = StrokeCap.Round)
    val track = t.track()
    return onDrawBehind {
        drawArc(track, start, sweep, false, r.topLeft, r.size, style = s)
        val a = sweep * f()
        if (a > 0.5f) drawArc(accent, start, a, false, r.topLeft, r.size, style = s)
        if (tick) rotate(start + a, r.center) {
            drawLine(t.colors.text, Offset(r.right - width * 4, r.center.y), Offset(r.right + width * 0.5f, r.center.y), width * 0.8f, StrokeCap.Round)
        }
    }
}

private fun CacheDrawScope.ring(t: HelmTheme, accent: Color, f: () -> Float): DrawResult {
    val width = size.minDimension * 0.055f
    val r = square(width * 1.4f)
    val s = Stroke(width, cap = StrokeCap.Round)
    val halo = Stroke(width * 2.4f, cap = StrokeCap.Round)
    val brush = Brush.sweepGradient(0f to t.colors.secondary, 0.5f to accent, 1f to accent, center = r.center)
    val track = t.track()
    return onDrawBehind {
        drawArc(track, 0f, 360f, false, r.topLeft, r.size, style = s)
        val a = 330f * f()
        if (a > 0.5f) rotate(-90f, r.center) {
            drawArc(accent.copy(alpha = 0.16f), 0f, a, false, r.topLeft, r.size, style = halo)
            drawArc(brush, 0f, a, false, r.topLeft, r.size, style = s)
        }
    }
}

private fun CacheDrawScope.twinArcs(t: HelmTheme, accent: Color, f: () -> Float): DrawResult {
    val width = 5.dp.toPx()
    val r = square(width * 1.5f)
    val s = Stroke(width, cap = StrokeCap.Round)
    val track = t.track()
    return onDrawBehind {
        drawArc(track, 125f, 110f, false, r.topLeft, r.size, style = s)
        drawArc(track, 55f, -110f, false, r.topLeft, r.size, style = s)
        val a = 110f * f()
        if (a > 0.5f) {
            drawArc(accent, 125f, a, false, r.topLeft, r.size, style = s)
            drawArc(t.colors.secondary, 55f, -a, false, r.topLeft, r.size, style = s)
        }
    }
}

private fun CacheDrawScope.needle(t: HelmTheme, accent: Color, max: Int, m: TextMeasurer, f: () -> Float): DrawResult {
    val r = square(2.dp.toPx())
    val c = r.center
    val rad = r.width / 2
    val sweep = 270f
    val start = 135f
    val every = if (max > 150) 20 else 10
    val style = t.number((rad / density * 0.13f).coerceIn(12f, 30f).sp, t.colors.muted)
    val marks = (0..max step every).map { v ->
        val a = Math.toRadians((start + sweep * v / max).toDouble())
        val l = m.measure(v.toString(), style)
        val p = Offset(c.x + (rad * 0.74f * cos(a)).toFloat(), c.y + (rad * 0.74f * sin(a)).toFloat())
        l to Offset(p.x - l.size.width / 2f, p.y - l.size.height / 2f)
    }
    val face = Brush.radialGradient(listOf(t.colors.surfaceHigh, t.colors.surface), c, rad)
    val hand = Path().apply {
        moveTo(c.x + rad * 0.86f, c.y); lineTo(c.x, c.y - rad * 0.035f); lineTo(c.x - rad * 0.12f, c.y - rad * 0.02f)
        lineTo(c.x - rad * 0.12f, c.y + rad * 0.02f); lineTo(c.x, c.y + rad * 0.035f); close()
    }
    val steps = max / (every / 2)
    return onDrawBehind {
        drawCircle(face, rad, c)
        drawCircle(t.colors.outline.copy(alpha = 0.6f), rad - 1.dp.toPx(), c, style = Stroke(1.5.dp.toPx()))
        for (i in 0..steps) rotate(start + sweep * i / steps, c) {
            val major = i % 2 == 0
            drawLine(if (major) t.colors.text else t.colors.outline, Offset(c.x + rad * (if (major) 0.87f else 0.91f), c.y), Offset(c.x + rad * 0.96f, c.y), (if (major) 3f else 1.5f).dp.toPx())
        }
        marks.forEach { (l, p) -> drawText(l, topLeft = p) }
        rotate(start + sweep * f(), c) { drawPath(hand, accent) }
        drawCircle(accent, rad * 0.075f, c)
        drawCircle(t.colors.surface, rad * 0.035f, c)
    }
}

private fun CacheDrawScope.halfDisc(t: HelmTheme, accent: Color, r: Float, f: () -> Float): DrawResult {
    val c = Offset(size.width / 2, r)
    val box = Offset(c.x - r, c.y - r)
    val s = Size(r * 2, r * 2)
    val hole = r * 0.62f
    val ring = Path().apply {
        arcTo(Rect(c, r), 180f, 180f, true); arcTo(Rect(c, hole), 0f, -180f, false); close()
    }
    val track = t.track()
    return onDrawBehind {
        drawPath(ring, track)
        val a = 180f * f()
        if (a > 0.3f) {
            val fill = Path().apply { arcTo(Rect(box, s), 180f, a, true); arcTo(Rect(c, hole), 180f + a, -a, false); close() }
            drawPath(fill, accent)
        }
    }
}

private fun CacheDrawScope.level(t: HelmTheme, accent: Color, f: () -> Float): DrawResult {
    val amp = size.height * 0.022f
    fun wave(phase: Float) = Path().apply {
        moveTo(0f, size.height * 1.2f)
        var x = 0f
        while (x <= size.width + 6f) { lineTo(x, amp * sin(x / size.width * 2f * PI.toFloat() * 1.5f + phase)); x += 6f }
        lineTo(size.width, size.height * 1.2f); close()
    }
    val back = wave(0f)
    val front = wave(2.2f)
    val deep = lerp(t.colors.surface, accent, 0.34f)
    val pale = lerp(t.colors.surface, accent, 0.18f)
    return onDrawBehind {
        val v = f()
        if (v <= 0.001f) return@onDrawBehind
        val y = size.height * (1f - v)
        translate(0f, y - amp * 1.6f) { drawPath(back, pale) }
        translate(0f, y) { drawPath(front, deep) }
    }
}

private fun CacheDrawScope.strip(t: HelmTheme, accent: Color, f: () -> Float): DrawResult {
    val n = 28
    val gap = 4.dp.toPx()
    val lean = size.height * 0.35f
    val w = (size.width - lean - gap * (n - 1)) / n
    val cells = List(n) { i ->
        val x = i * (w + gap)
        val top = size.height * (0.52f - 0.52f * (i / (n - 1f)))
        val k = (size.height - top) / size.height
        Path().apply { moveTo(x + lean * k, top); lineTo(x + w + lean * k, top); lineTo(x + w, size.height); lineTo(x, size.height); close() }
    }
    val track = t.track()
    return onDrawBehind {
        val lit = f() * n
        cells.forEachIndexed { i, p -> drawPath(p, if (i < lit) (if (i >= n * 0.8f) t.colors.danger else accent) else track) }
    }
}

private fun CacheDrawScope.segments(t: HelmTheme, accent: Color, n: Int, rows: Int, f: () -> Float): DrawResult {
    val gap = (if (rows > 1) 4 else 6).dp.toPx()
    val w = (size.width - gap * (n - 1)) / n
    val h = (size.height - gap * (rows - 1)) / rows
    val track = t.track()
    return onDrawBehind {
        val lit = f() * n
        for (i in 0 until n) for (r in 0 until rows) {
            val color = if (i < lit) accent else track
            drawRect(color, Offset(i * (w + gap), r * (h + gap)), Size(w, h))
        }
    }
}

private fun CacheDrawScope.bar(t: HelmTheme, accent: Color, max: Int, m: TextMeasurer, f: () -> Float): DrawResult {
    val style = t.label()
    val a = m.measure("0", style)
    val b = m.measure(max.toString(), style)
    val h = size.height - a.size.height - 6.dp.toPx()
    val r = CornerRadius(t.radius.coerceAtMost(10f) * density * 0.6f)
    val track = t.track()
    return onDrawBehind {
        drawRoundRect(track, size = Size(size.width, h), cornerRadius = r)
        clipRect(right = size.width * f(), bottom = h) { drawRoundRect(accent, size = Size(size.width, h), cornerRadius = r) }
        drawText(a, topLeft = Offset(0f, size.height - a.size.height))
        drawText(b, topLeft = Offset(size.width - b.size.width, size.height - b.size.height))
    }
}

private fun CacheDrawScope.tape(t: HelmTheme, accent: Color, max: Int, m: TextMeasurer, speed: () -> Float): DrawResult {
    val style = t.number(18.sp, t.colors.muted)
    val labels = (0..max step 10).map { m.measure(it.toString(), style) }
    val step = 46.dp.toPx()
    return onDrawBehind {
        clipRect {
            val mid = size.width / 2
            val v = speed()
            drawLine(t.colors.outline, Offset(0f, 0f), Offset(size.width, 0f), 2.dp.toPx())
            val from = ((v / 5f) - mid / step * 2 - 1).toInt().coerceAtLeast(0)
            val to = ((v / 5f) + mid / step * 2 + 2).toInt().coerceAtMost(max / 5)
            for (i in from..to) {
                val x = mid + (i * 5 - v) / 10f * step
                val major = i % 2 == 0
                drawLine(if (major) t.colors.text else t.colors.outline, Offset(x, 0f), Offset(x, (if (major) 14 else 8).dp.toPx()), 2.dp.toPx())
                if (major) labels.getOrNull(i / 2)?.let { l -> drawText(l, topLeft = Offset(x - l.size.width / 2f, 18.dp.toPx())) }
            }
            drawPath(Path().apply { moveTo(mid - 9.dp.toPx(), 0f); lineTo(mid + 9.dp.toPx(), 0f); lineTo(mid, 16.dp.toPx()); close() }, accent)
        }
    }
}
