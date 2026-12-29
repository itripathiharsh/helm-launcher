package com.helm.launcher.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.animation.core.withInfiniteAnimationFrameMillis
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.CacheDrawScope
import androidx.compose.ui.draw.DrawResult
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.lerp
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
import com.helm.launcher.theme.LocalMotion
import com.helm.launcher.theme.still
import kotlin.math.PI
import kotlin.math.sin

/** A dial at the right end of something opens the other way. */
internal val LocalFlip = staticCompositionLocalOf { false }

/** These are round, so they need as much height as width. */
internal val roundDials = setOf(
    GaugeStyle.Sweep, GaugeStyle.Road, GaugeStyle.Crescent, GaugeStyle.Halo, GaugeStyle.Sonar, GaugeStyle.Wing, GaugeStyle.Burst, GaugeStyle.Orb, GaugeStyle.Knob, GaugeStyle.Diamond, GaugeStyle.Dashes, GaugeStyle.Leaves,
    GaugeStyle.Cockpit, GaugeStyle.Pulse, GaugeStyle.Smile, GaugeStyle.Corsa,
)

/** Goes round and round, faster with speed, and only while the car moves. About 25 pictures a second: enough for a road, easy on a weak unit. */
@Composable
internal fun roll(on: Boolean, rate: () -> Float): State<Float> {
    val now by rememberUpdatedState(rate)
    if (!on || !LocalMotion.current) return remember { mutableFloatStateOf(0f) }
    return produceState(0f) {
        var last = 0L
        while (true) withInfiniteAnimationFrameMillis { if (last == 0L) last = it else if (it - last >= 40) { value = (value + (it - last) / 1000f * now()) % 1f; last = it } }
    }
}

/** The instruments of the modern themes. */
@Composable
internal fun ModernGauge(style: GaugeStyle, s: Speed, w: Dp, h: Dp) {
    if (style >= GaugeStyle.Cockpit) return ShowGauge(style, s, w, h)
    val t = LocalHelm.current
    val c = t.colors
    val side = min(w, h)

    @Composable fun Number(size: Dp, m: Modifier = Modifier) = Box(m) { Readout(s.digits, s.unit, size, s.limit, s.over, s.resting) }
    when (style) {
        GaugeStyle.Beam -> if (w > h * 1.7f) Row(Modifier.fillMaxSize(), Arrangement.spacedBy(16.dp), Alignment.CenterVertically) {
            val tall = min(h * 0.86f, w * 0.30f)
            HText(s.digits?.toString() ?: "–", t.number(tall.value.sp, if (s.over) c.danger else c.text))
            Column(Modifier.weight(1f), Arrangement.spacedBy(8.dp, Alignment.CenterVertically)) { Under(s, 20f); Dial(Modifier.fillMaxWidth().height((h * 0.30f).coerceIn(18.dp, 30.dp))) { beam(t, s) } }
        } else Column(Modifier.fillMaxSize(), Arrangement.spacedBy(h * 0.07f, Alignment.CenterVertically), Alignment.CenterHorizontally) {
            Number(min(h * 0.50f, w * 0.44f)); Dial(Modifier.fillMaxWidth(0.86f).height((h * 0.12f).coerceIn(18.dp, 34.dp))) { beam(t, s) }
        }
        GaugeStyle.Sweep -> { Dial { sweep(t, s) }; Number(side * 0.27f, Modifier.offset(y = side * 0.05f)) }
        GaugeStyle.Leaves -> { Dial { leaves(t, s) }; Number(side * 0.30f) }
        GaugeStyle.Crescent -> { Dial { crescent(t, s) }; Number(side * 0.27f) }
        GaugeStyle.Knob -> { Dial { knob(t, s) }; Number(side * 0.30f) }
        GaugeStyle.Dashes -> { Dial { dashes(t, s) }; Number(side * 0.30f) }
        GaugeStyle.Burst -> { Dial { burst(t, s) }; Number(side * 0.27f) }
        GaugeStyle.Diamond -> { Dial { diamond(t, s) }; Number(side * 0.15f, Modifier.offset(y = side * 0.235f)) }
        GaugeStyle.Orb -> { Dial { orb(t, s) }; Number(side * 0.30f) }
        GaugeStyle.Wing -> { val flip = LocalFlip.current; Dial { wing(t, s, flip) }; Number(min(h * 0.24f, w * 0.34f), Modifier.offset(x = w * (if (flip) -0.10f else 0.10f))) }
        GaugeStyle.Halo -> {
            Dial { halo(t, s) }
            Number(side * 0.22f, Modifier.offset(y = -side * 0.20f))
        }
        GaugeStyle.Road -> {
            val phase = roll((s.digits ?: 0) > 3) { 0.35f + s.fraction() * 3f }
            Dial { road(t, s, phase) }
            Column(Modifier.fillMaxSize()) { Number(min(h * 0.25f, w * 0.34f), Modifier.align(Alignment.CenterHorizontally).padding(top = h * 0.03f)) }
        }
        GaugeStyle.Sonar -> {
            val phase = roll((s.digits ?: 0) > 3) { 0.5f }
            Dial { sonar(t, s, phase) }
            Column(Modifier.fillMaxSize()) { Number(min(h * 0.19f, w * 0.30f), Modifier.align(Alignment.CenterHorizontally).padding(top = h * 0.02f)) }
        }
        else -> { Dial(Modifier.fillMaxSize().clip(t.smallShape)) { tank(t, s) }; Number(min(h * 0.44f, w * 0.42f)) }
    }
}

internal fun HelmTheme.groove() = if (colors.isLight) lerp(colors.surfaceHigh, colors.outline, 0.6f) else lerp(colors.surfaceHigh, colors.outline, 0.30f)

/** From the second colour to the first, along an arc that starts at zero degrees. */
internal fun along(s: Speed, t: HelmTheme, o: Offset, sweep: Float) =
    if (s.over) Brush.sweepGradient(0f to s.accent, 1f to s.accent, center = o) else Brush.sweepGradient(0f to t.colors.secondary, (sweep / 360f).coerceAtMost(0.98f) to s.accent, 0.99f to s.accent, 1f to t.colors.secondary, center = o)

private fun CacheDrawScope.beam(t: HelmTheme, s: Speed): DrawResult {
    val h = size.height * 0.56f
    val y = size.height / 2
    val brush = Brush.horizontalGradient(listOf(if (s.over) s.accent else t.colors.secondary, s.accent))
    val back = t.groove()
    return onDrawBehind {
        drawLine(back, Offset(h / 2, y), Offset(size.width - h / 2, y), h, StrokeCap.Round)
        val x = h / 2 + (size.width - h) * s.fraction()
        drawLine(brush, Offset(h / 2, y), Offset(x, y), h, StrokeCap.Round)
        drawCircle(s.accent.copy(alpha = 0.25f), size.height * 0.5f, Offset(x, y))
        drawCircle(Color.White, h * 0.72f, Offset(x, y)); drawCircle(s.accent, h * 0.34f, Offset(x, y))
    }
}

/** One broad band of colour with a white blade at its end. */
private fun CacheDrawScope.sweep(t: HelmTheme, s: Speed): DrawResult {
    val r = square(size.minDimension * 0.02f)
    val o = r.center + Offset(0f, r.width * 0.04f)
    val rad = r.width / 2
    val thick = rad * 0.215f
    val box = around(o, rad - thick / 2)
    val start = 145f
    val all = 250f
    val brush = along(s, t, o, all)
    val back = t.groove()
    val blade = if (t.colors.isLight) t.colors.text else Color.White
    return onDrawBehind {
        val a = all * s.fraction()
        rotate(start, o) {
            drawArc(back, 0f, all, false, box.topLeft, box.size, style = Stroke(thick))
            if (a > 0.3f) {
                drawArc(brush, 0f, a, false, box.topLeft, box.size, alpha = 0.16f, style = Stroke(thick * 1.45f))
                drawArc(brush, 0f, a, false, box.topLeft, box.size, style = Stroke(thick))
            }
            val from = polar(o, rad * 0.60f, a)
            val to = polar(o, rad * 1.0f, a)
            drawLine(blade.copy(alpha = 0.22f), from, to, rad * 0.075f, StrokeCap.Round)
            drawLine(Brush.linearGradient(listOf(blade.copy(alpha = 0f), blade), from, polar(o, rad * 0.78f, a)), from, to, rad * 0.030f, StrokeCap.Round)
        }
    }
}

/** Broad blocks that grow as they go round. */
private fun CacheDrawScope.leaves(t: HelmTheme, s: Speed): DrawResult {
    val r = square(size.minDimension * 0.015f)
    val o = r.center + Offset(0f, r.width * 0.05f)
    val rad = r.width / 2
    val c = t.colors
    val n = 27
    val blocks = List(n) { i ->
        val a = 140f + 260f * i / n + 1.6f
        val b = a + 260f / n - 3.2f
        val inner = rad * (0.82f - 0.16f * i / n)
        Path().apply { val p = polar(o, rad, a); moveTo(p.x, p.y); val q = polar(o, rad, b); lineTo(q.x, q.y); val u = polar(o, inner, b); lineTo(u.x, u.y); val v = polar(o, inner, a); lineTo(v.x, v.y); close() }
    }
    val back = t.groove()
    return onDrawBehind {
        val lit = s.fraction() * n
        blocks.forEachIndexed { i, p ->
            drawPath(p, back)
            if (i < lit) drawPath(p, if (s.over) s.accent else lerp(c.secondary, c.primary, i / (n - 1f)), alpha = (lit - i).coerceAtMost(1f))
        }
        drawCircle(c.outline.copy(alpha = 0.5f), rad * 0.56f, o, style = Stroke(density))
    }
}

/** A heavy half moon inside a scale of fine marks. */
private fun CacheDrawScope.crescent(t: HelmTheme, s: Speed): DrawResult {
    val r = square(2.dp.toPx())
    val o = r.center
    val rad = r.width / 2
    val c = t.colors
    val thick = rad * 0.17f
    val box = around(o, rad * 0.72f)
    val start = 150f
    val all = 240f
    val marks = figures(t, s.measurer, s.max, if (s.max > 150) 60 else 40, o, rad * 0.93f, start, all, (rad / density * 0.095f).coerceIn(11f, 18f))
    val brush = along(s, t.copy(colors = c.copy(secondary = lerp(c.primary, Color.Black, 0.25f))), o, all)
    val back = t.groove()
    return onDrawBehind {
        for (i in 0..60) { val a = start + all * i / 60f; if (i % 5 != 0) drawLine(c.muted.copy(alpha = 0.45f), polar(o, rad * 0.865f, a), polar(o, rad * 0.895f, a), rad * 0.010f) }
        marks.forEach { (l, p) -> drawText(l, topLeft = p) }
        rotate(start, o) {
            drawArc(back, 0f, all, false, box.topLeft, box.size, style = Stroke(thick * 0.55f, cap = StrokeCap.Round))
            val a = all * s.fraction()
            if (a > 0.5f) {
                drawArc(brush, 0f, a, false, box.topLeft, box.size, alpha = 0.18f, style = Stroke(thick * 1.7f, cap = StrokeCap.Round))
                drawArc(brush, 0f, a, false, box.topLeft, box.size, style = Stroke(thick, cap = StrokeCap.Round))
            }
            val tip = polar(o, rad * 0.72f, a)
            drawCircle(c.surface, thick * 0.34f, tip); drawCircle(c.secondary, thick * 0.20f, tip)
        }
    }
}

/** An open ring with a dark knob riding on it, a lamp in its middle. */
private fun CacheDrawScope.knob(t: HelmTheme, s: Speed): DrawResult {
    val thick = size.minDimension * 0.062f
    val r = square(thick * 1.25f)
    val o = r.center
    val rad = r.width / 2
    val c = t.colors
    val brush = along(s, t, o, 270f)
    val cap = Brush.verticalGradient(listOf(Color(0xFF3A3E46), Color(0xFF0D0E11)), -thick * 1.2f, thick * 1.2f)
    return onDrawBehind {
        val a = 270f * s.fraction()
        rotate(135f, o) {
            drawArc(Color.Black.copy(alpha = if (c.isLight) 0.10f else 0.42f), 0f, 270f, false, r.topLeft, r.size, style = Stroke(thick, cap = StrokeCap.Round))
            if (a > 0.4f) { drawArc(brush, 0f, a, false, r.topLeft, r.size, alpha = 0.15f, style = Stroke(thick * 2.1f, cap = StrokeCap.Round)); drawArc(brush, 0f, a, false, r.topLeft, r.size, style = Stroke(thick, cap = StrokeCap.Round)) }
        }
        val tip = polar(o, rad, 135f + a)
        drawCircle(Color.Black.copy(alpha = 0.45f), thick * 1.28f, tip + Offset(0f, thick * 0.14f))
        drawContext.canvas.save(); drawContext.transform.translate(tip.x, tip.y)
        drawCircle(cap, thick * 1.16f, Offset.Zero); drawCircle(Color.White.copy(alpha = 0.14f), thick * 1.13f, Offset.Zero, style = Stroke(1.2f * density))
        drawCircle(s.accent.copy(alpha = 0.35f), thick * 0.72f, Offset.Zero); drawCircle(lerp(s.accent, Color.White, 0.25f), thick * 0.40f, Offset.Zero)
        drawContext.canvas.restore()
    }
}

/** Three rings of hair-fine dashes; the middle one lights up. */
private fun CacheDrawScope.dashes(t: HelmTheme, s: Speed): DrawResult {
    val r = square(2.dp.toPx())
    val o = r.center
    val rad = r.width / 2
    val c = t.colors
    val n = 120
    val fine = (rad * 0.011f).coerceAtLeast(1.5f * density)
    val well = Brush.radialGradient(0.2f to c.primary.copy(alpha = 0.20f), 1f to Color.Transparent, center = o, radius = rad * 0.72f)
    return onDrawBehind {
        drawCircle(well, rad * 0.72f, o)
        val lit = s.fraction() * n
        for (i in 0 until n) {
            val a = 90f + 360f * i / n
            val on = i < lit
            if (i % 2 == 0) drawLine(c.muted.copy(alpha = 0.30f), polar(o, rad * 0.955f, a), polar(o, rad * 0.985f, a), fine)
            drawLine(if (on) lerp(c.primary, if (s.over) s.accent else Color.White, i / lit) else lerp(c.surfaceHigh, c.outline, 0.5f), polar(o, rad * (if (on) 0.775f else 0.81f), a), polar(o, rad * 0.905f, a), fine * (if (on) 1.5f else 1f))
            if (i % 3 == 0) drawLine(c.primary.copy(alpha = if (on) 0.55f else 0.16f), polar(o, rad * 0.705f, a), polar(o, rad * 0.735f, a), fine)
        }
        if (lit > 0.5f) { val p = polar(o, rad * 0.845f, 90f + 360f * lit / n); drawCircle(Brush.radialGradient(listOf(s.accent.copy(alpha = 0.55f), Color.Transparent), p, rad * 0.20f), rad * 0.20f, p) }
    }
}

/** Rays all the way round, on a field of dots. */
private fun CacheDrawScope.burst(t: HelmTheme, s: Speed): DrawResult {
    val r = square(2.dp.toPx())
    val o = r.center
    val rad = r.width / 2
    val c = t.colors
    val step = rad * 0.092f
    val dots = buildList { for (i in -11..11) for (j in -11..11) { val p = Offset(i * step, j * step); val d = p.getDistance() / rad; if (d < 0.66f) add((o + p) to (0.05f + 0.30f * d)) } }
    val hand = Path().apply { moveTo(rad * 0.62f, 0f); lineTo(rad * 0.70f, -rad * 0.045f); lineTo(rad * 0.70f, rad * 0.045f); close() }
    val field = still("burst", t, 0f) { dots.forEach { (p, a) -> drawCircle(c.secondary.copy(alpha = a), step * 0.13f, p) } }
    return onDrawBehind {
        field()
        val f = s.fraction()
        for (i in 0 until 72) {
            val a = -90f + i * 5f
            val on = i / 72f <= f && f > 0.004f
            val long = i % 6 == 0
            drawLine(if (on) lerp(c.secondary, s.accent, 0.35f + 0.65f * i / 72f) else c.muted.copy(alpha = if (long) 0.45f else 0.22f), polar(o, rad * (if (on || long) 0.76f else 0.82f), a), polar(o, rad * 0.97f, a), rad * (if (on) 0.030f else 0.013f), StrokeCap.Round)
        }
        drawContext.canvas.save(); drawContext.transform.translate(o.x, o.y); drawContext.transform.rotate(-90f + 360f * f, Offset.Zero)
        drawPath(hand, s.accent)
        drawContext.canvas.restore()
    }
}

/** Two hairlines, marks between them, and a long slim needle that comes to a point at both ends. */
private fun CacheDrawScope.diamond(t: HelmTheme, s: Speed): DrawResult {
    val r = square(2.dp.toPx())
    val o = r.center
    val rad = r.width / 2
    val c = t.colors
    val metal = Brush.sweepGradient(listOf(lerp(c.primary, Color.Black, 0.55f), c.primary, lerp(c.primary, Color.White, 0.6f), c.primary, lerp(c.primary, Color.Black, 0.55f), c.primary, lerp(c.primary, Color.Black, 0.55f)), o)
    val every = if (s.max > 150) 40 else 20
    val marks = figures(t, s.measurer, s.max, every, o, rad * 0.70f, 135f, 270f, (rad / density * 0.115f).coerceIn(11f, 22f), c.text)
    val near = Path().apply { moveTo(rad * 0.86f, 0f); lineTo(0f, -rad * 0.045f); lineTo(-rad * 0.26f, 0f); close() }
    val far = Path().apply { moveTo(rad * 0.86f, 0f); lineTo(0f, rad * 0.045f); lineTo(-rad * 0.26f, 0f); close() }
    val hot = if (s.over) s.accent else c.primary
    return onDrawBehind {
        drawCircle(metal, rad * 0.985f, o, style = Stroke(1.6f * density))
        drawCircle(metal, rad * 0.84f, o, alpha = 0.55f, style = Stroke(1f * density))
        for (i in 0..54) { val a = 135f + i * 5f; val long = i % 6 == 0; drawLine(if (long) c.primary else c.muted.copy(alpha = 0.55f), polar(o, rad * (if (long) 0.86f else 0.90f), a), polar(o, rad * 0.955f, a), rad * (if (long) 0.018f else 0.008f)) }
        marks.forEach { (l, p) -> drawText(l, topLeft = p) }
        val a = 270f * s.fraction()
        if (a > 0.3f) { val b = around(o, rad * 0.985f); drawArc(hot, 135f, a, false, b.topLeft, b.size, style = Stroke(rad * 0.030f, cap = StrokeCap.Round)) }
        drawContext.canvas.save(); drawContext.transform.translate(o.x, o.y); drawContext.transform.rotate(135f + a, Offset.Zero)
        drawPath(near, lerp(hot, Color.White, 0.45f)); drawPath(far, lerp(hot, Color.Black, 0.35f))
        drawContext.canvas.restore()
        drawCircle(c.surface, rad * 0.035f, o); drawCircle(hot, rad * 0.035f, o, style = Stroke(1.5f * density))
    }
}

/** A ball of light that grows brighter as you go faster. */
private fun CacheDrawScope.orb(t: HelmTheme, s: Speed): DrawResult {
    val r = square(size.minDimension * 0.05f)
    val o = r.center
    val rad = r.width / 2
    val c = t.colors
    val a = if (s.over) s.accent else c.secondary
    val aura = Brush.radialGradient(0.45f to a.copy(alpha = 0.60f), 0.75f to a.copy(alpha = 0.16f), 1f to Color.Transparent, center = o, radius = rad * 1.12f)
    val ball = Brush.radialGradient(0f to lerp(a, c.bg, 0.55f), 0.72f to lerp(a, c.bg, 0.72f), 0.94f to lerp(a, c.bg, 0.25f), 1f to lerp(a, Color.White, 0.40f), center = o + Offset(0f, rad * 0.05f), radius = rad * 0.72f)
    val gloss = Brush.verticalGradient(listOf(Color.White.copy(alpha = 0.26f), Color.Transparent), o.y - rad * 0.66f, o.y - rad * 0.10f)
    val ring = around(o, rad * 0.90f)
    val brush = along(s, t, o, 330f)
    return onDrawBehind {
        val f = s.fraction()
        drawCircle(aura, rad * 1.12f, o, alpha = 0.55f + 0.45f * f)
        drawCircle(ball, rad * 0.70f, o)
        drawOval(gloss, Offset(o.x - rad * 0.46f, o.y - rad * 0.66f), Size(rad * 0.92f, rad * 0.56f))
        rotate(105f, o) {
            drawArc(c.text.copy(alpha = 0.14f), 0f, 330f, false, ring.topLeft, ring.size, style = Stroke(rad * 0.035f, cap = StrokeCap.Round))
            if (f > 0.003f) drawArc(brush, 0f, 330f * f, false, ring.topLeft, ring.size, style = Stroke(rad * 0.075f, cap = StrokeCap.Round))
        }
        drawCircle(Color.White, rad * 0.055f, polar(o, rad * 0.90f, 105f + 330f * f))
    }
}

/** A wing along one end, marks on its inner edge. */
private fun CacheDrawScope.wing(t: HelmTheme, s: Speed, flip: Boolean): DrawResult {
    val c = t.colors
    val rad = minOf(size.height * 0.49f, size.width * 0.78f)
    val thick = rad * 0.13f
    val dir = if (flip) -1f else 1f
    val o = Offset(if (flip) size.width - rad - 2f else rad + 2f, size.height / 2)
    // Rises from the bottom, along the outside, to the top.
    val start = if (flip) 65f else 115f
    val all = 130f * dir
    val box = around(o, rad - thick / 2)
    val brush = Brush.verticalGradient(listOf(s.accent, if (s.over) s.accent else c.secondary), o.y - rad, o.y + rad)
    val back = t.groove()
    return onDrawBehind {
        drawArc(back, start, all, false, box.topLeft, box.size, style = Stroke(thick, cap = StrokeCap.Round))
        val f = s.fraction()
        if (f > 0.003f) {
            drawArc(brush, start, all * f, false, box.topLeft, box.size, alpha = 0.17f, style = Stroke(thick * 2.2f, cap = StrokeCap.Round))
            drawArc(brush, start, all * f, false, box.topLeft, box.size, style = Stroke(thick, cap = StrokeCap.Round))
        }
        drawCircle(Color.White, thick * 0.30f, polar(o, rad - thick / 2, start + all * f))
        for (i in 0..24) { val a = start + all * i / 24f; val long = i % 6 == 0; drawLine(if (i / 24f <= f) c.text else c.muted.copy(alpha = 0.45f), polar(o, rad * (if (long) 0.72f else 0.76f), a), polar(o, rad * 0.80f, a), rad * (if (long) 0.016f else 0.009f)) }
    }
}

/** A full ring lit from the bottom up, one colour on each side, with your car inside it. */
private fun CacheDrawScope.halo(t: HelmTheme, s: Speed): DrawResult {
    val thick = size.minDimension * 0.040f
    val r = square(thick * 2f)
    val o = r.center
    val rad = r.width / 2
    val c = t.colors
    val well = Brush.radialGradient(0f to lerp(c.surface, c.bg, 0.2f), 0.80f to c.bg.copy(alpha = 0.85f), 1f to Color.Transparent, center = o, radius = rad)
    val left = Brush.verticalGradient(listOf(lerp(c.secondary, Color.White, 0.25f), c.secondary, lerp(c.secondary, Color.Black, 0.35f)), o.y - rad, o.y + rad)
    val right = Brush.verticalGradient(listOf(lerp(s.accent, Color.White, 0.25f), s.accent, lerp(s.accent, Color.Black, 0.35f)), o.y - rad, o.y + rad)
    val car = CarTop(o + Offset(0f, rad * 0.40f), rad * 0.86f, t.look.paint, t.look.signs)
    val inside = still("halo", t, 24 * density) {
        drawCircle(well, rad, o)
        pool(o + Offset(0f, rad * 0.44f), rad * 0.62f, c.primary, 0.8f)
        car.draw(this)
    }
    return onDrawBehind {
        inside()
        val a = 180f * s.fraction()
        fun half(b: Brush, from: Float, by: Float) {
            drawArc(b, 90f, if (by > 0) 180f else -180f, false, r.topLeft, r.size, alpha = 0.30f, style = Stroke(thick * 0.45f))
            if (a < 5f) return
            for ((k, al) in listOf(4.2f to 0.08f, 2.4f to 0.16f, 1f to 1f)) drawArc(b, from, by, false, r.topLeft, r.size, alpha = al, style = Stroke(thick * k, cap = StrokeCap.Round))
        }
        half(left, 90f + 3f, a - 4f)
        half(right, 90f - 3f, -(a - 4f))
        if (a >= 5f) for (e in listOf(90f + a, 90f - a)) drawCircle(Color.White, thick * 0.30f, polar(o, rad, e))
    }
}

/** Your car on the road ahead, the speed in the sky above it. */
private fun CacheDrawScope.road(t: HelmTheme, s: Speed, phase: State<Float>): DrawResult {
    val c = t.colors
    val w = size.width
    val h = size.height
    val o = Offset(w / 2, h * 0.44f)
    val wide = minOf(w * 0.52f, h * 0.50f)
    val ground = h * 0.93f
    val car = CarBack(Offset(w / 2, ground), wide, t.look.paint, t.look.signs)
    fun lane(k: Float) = Path().apply { moveTo(o.x + w * 0.010f * k, o.y); lineTo(o.x + w * 0.50f * k - w * 0.012f, h); lineTo(o.x + w * 0.50f * k + w * 0.012f, h); close() }
    val lanes = listOf(lane(-1f), lane(1f))
    val floor = Path().apply { moveTo(o.x - w * 0.012f, o.y); lineTo(o.x + w * 0.012f, o.y); lineTo(o.x + w * 0.50f, h); lineTo(o.x - w * 0.50f, h); close() }
    val glow = Brush.radialGradient(listOf(c.secondary.copy(alpha = 0.55f), c.primary.copy(alpha = 0.18f), Color.Transparent), o, w * 0.55f)
    val tar = Brush.verticalGradient(listOf(lerp(c.surface, c.secondary, 0.25f).copy(alpha = 0f), lerp(c.surfaceHigh, c.bg, 0.35f)), o.y, h)
    val edge = Brush.verticalGradient(listOf(Color.Transparent, s.accent), o.y, h * 0.85f)
    val scene = still(if (s.over) "road over" else "road", t, 24 * density) {
        drawContext.canvas.save(); drawContext.transform.scale(1f, 0.42f, o)
        drawCircle(glow, w * 0.55f, o)
        drawContext.canvas.restore()
        drawPath(floor, tar)
        lanes.forEach { drawPath(it, edge) }
    }
    val parked = still("road car", t, 24 * density) { car.draw(this) }
    return onDrawBehind {
        scene()
        // Dashes come closer faster the nearer they are, as they do from a driver's seat, and end under the car, clear of the speed bar.
        val under = (ground - o.y) / (h - o.y)
        for (side in listOf(-1f, 1f)) for (i in 0..5) {
            val a = (i + phase.value) / 6f
            val from = a * a
            val to = ((a + 0.055f) * (a + 0.055f)).coerceAtMost(under)
            if (from >= under) continue
            val x = 0.17f * w * side
            drawLine(c.text.copy(alpha = 0.10f + 0.40f * a), Offset(o.x + x * from, o.y + (h - o.y) * from), Offset(o.x + x * to, o.y + (h - o.y) * to), (1f + 4f * a) * density, StrokeCap.Round)
        }
        parked()
        val f = s.fraction()
        val y = h - 2.5f * density
        drawLine(c.text.copy(alpha = 0.12f), Offset(w * 0.08f, y), Offset(w * 0.92f, y), 5f * density, StrokeCap.Round)
        if (f > 0.003f) drawLine(Brush.horizontalGradient(listOf(c.secondary, s.accent), w * 0.08f, w * 0.92f), Offset(w * 0.08f, y), Offset(w * (0.08f + 0.84f * f), y), 5f * density, StrokeCap.Round)
    }
}

/** The car from above, sending out waves: the faster, the further they reach. */
private fun CacheDrawScope.sonar(t: HelmTheme, s: Speed, phase: State<Float>): DrawResult {
    val c = t.colors
    val w = size.width
    val h = size.height
    val o = Offset(w / 2, h * 0.67f)
    val high = minOf(h * 0.56f, w * 1.0f)
    val car = CarTop(o, high, t.look.paint, t.look.signs)
    val gap = high * 0.115f
    val light = still("sonar light", t, 24 * density) { pool(o, high * 0.60f, c.secondary, 1f) }
    val parked = still("sonar car", t, 24 * density) { car.draw(this) }
    return onDrawBehind {
        light()
        val lit = 1f + s.fraction() * 6f
        for (i in 0..5) {
            val r = high * 0.42f + gap * (i + phase.value)
            val far = ((i + phase.value) / 6f)
            val col = if (i < lit) s.accent else c.muted
            val a = (if (i < lit) 0.85f else 0.22f) * (1f - far) * (if (i == 0) phase.value.coerceAtLeast(if (phase.value == 0f) 1f else 0f) else 1f)
            val b = around(o, r)
            for (start in listOf(-20f - 42f, 180f - 22f)) drawArc(col.copy(alpha = a), start, 84f, false, b.topLeft, b.size, style = Stroke((3.2f - 1.6f * far) * density, cap = StrokeCap.Round))
        }
        parked()
    }
}

/** The whole tile fills up. */
private fun CacheDrawScope.tank(t: HelmTheme, s: Speed): DrawResult {
    val c = t.colors
    val w = size.width
    val h = size.height
    val a = if (s.over) lerp(c.danger, Color.Black, 0.62f) else c.secondary
    val brush = Brush.verticalGradient(listOf(lerp(a, Color.White, 0.10f), lerp(a, Color.Black, 0.30f)))
    val wave = Path()
    fun level(f: Float, shift: Float) { wave.rewind(); val y = h - h * f; val amp = h * 0.022f; wave.moveTo(0f, h); var x = 0f; while (x <= w) { wave.lineTo(x, y + amp * sin(x / w * 2f * PI.toFloat() * 1.4f + shift)); x += w / 40f }; wave.lineTo(w, y); wave.lineTo(w, h); wave.close() }
    return onDrawBehind {
        val f = 0.05f + 0.95f * s.fraction()
        level(f + 0.03f, 2.2f); drawPath(wave, a, alpha = 0.35f)
        level(f, 0f); drawPath(wave, brush)
        for (i in 1..9) drawRoundRect(c.text.copy(alpha = if (i == 5) 0.55f else 0.28f), Offset(w - (if (i == 5) 24f else 16f) * density, h * i / 10f), Size((if (i == 5) 24f else 16f) * density, 2f * density), CornerRadius(density))
    }
}
