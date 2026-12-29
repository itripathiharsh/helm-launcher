package com.helm.launcher.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.CacheDrawScope
import androidx.compose.ui.draw.DrawResult
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.lerp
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
import com.helm.launcher.theme.still

/** Something small the arrangement wants inside the dial, such as the next turn. Dials without a place for it leave it out. */
internal val LocalDialNote = compositionLocalOf<(@Composable () -> Unit)?> { null }

/** The instruments of the premium themes. */
@Composable
internal fun ShowGauge(style: GaugeStyle, s: Speed, w: Dp, h: Dp) {
    val t = LocalHelm.current
    val c = t.colors
    val side = min(w, h)
    val note = LocalDialNote.current
    val metal = Brush.verticalGradient(if (c.isLight) listOf(c.text, c.muted) else listOf(Color.White, lerp(c.muted, c.surface, 0.10f)))
    @Composable fun Number(size: Dp, m: Modifier = Modifier, ink: Brush? = null, under: Color? = null) = Box(m) { Readout(s.digits, s.unit, size, s.limit, s.over, s.resting, ink, under) }
    /** The number on the left with its unit beside it, and what it is above. */
    @Composable fun Line(size: Dp, m: Modifier = Modifier, tint: Color = c.text, below: Boolean = false) = Column(m) {
        HText(if (s.digits == null && !s.resting || s.over) s.under else "Speed", t.body(19.sp, if (s.over) c.danger else c.muted))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.Bottom) {
            HText(s.digits?.toString() ?: "–", t.number(size.value.coerceAtLeast(28f).sp, if (s.over) c.danger else tint))
            if (!below) HText(s.unit, t.body((size.value * 0.36f).coerceIn(18f, 28f).sp, c.muted), Modifier.padding(bottom = size * 0.06f))
        }
        if (below) HText(s.unit, t.body(22.sp, c.muted))
    }
    when (style) {
        GaugeStyle.Cockpit -> {
            Dial { cockpit(t, s) }
            Column(Modifier.size(side), horizontalAlignment = Alignment.CenterHorizontally) {
                Spacer(Modifier.height(side * 0.165f))
                Number(side * 0.215f, ink = metal, under = lerp(c.muted, c.text, 0.45f))
                if (note != null && side >= 250.dp) Box(Modifier.padding(top = side * 0.02f)) { note() }
            }
        }
        GaugeStyle.Nose, GaugeStyle.Bonnet, GaugeStyle.Garage -> {
            val bar = (h * 0.07f).coerceIn(16.dp, 26.dp)
            val scale = @Composable { m: Modifier -> Dial(m) { when (style) { GaugeStyle.Nose -> marks(t, s); GaugeStyle.Bonnet -> slim(t, s); else -> cells(t, s) } } }
            val tint = if (style == GaugeStyle.Garage) c.primary else c.text
            when {
                w > h * 1.6f -> Row(Modifier.fillMaxSize(), Arrangement.spacedBy(18.dp), Alignment.CenterVertically) { Line(min(h * 0.50f, w * 0.18f), tint = tint); scale(Modifier.weight(1f).height(bar)) }
                h < 210.dp -> Column(Modifier.fillMaxSize(), Arrangement.SpaceEvenly) { Line(min(h * 0.42f, w * 0.34f), tint = tint); scale(Modifier.fillMaxWidth().height(bar)) }
                else -> Column(Modifier.fillMaxSize(), Arrangement.spacedBy(10.dp)) {
                    Spacer(Modifier.weight(1f).fillMaxWidth().kept().clipToBounds().drawWithCache { val a = still("car ${style.name}", t, 0f) { parked(t, style) }; onDrawBehind { a() } })
                    Line(min(h * 0.15f, w * 0.24f).coerceIn(40.dp, 76.dp), tint = tint)
                    scale(Modifier.fillMaxWidth().height(bar))
                }
            }
        }
        GaugeStyle.Flank -> if (w > h * 1.6f) Row(Modifier.fillMaxSize(), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) { Line(min(h * 0.5f, w * 0.18f)); Dial(Modifier.weight(1f).fillMaxHeight()) { flank(t, s, true) } }
        else Column(Modifier.fillMaxSize(), Arrangement.spacedBy(6.dp)) { Line(min(h * 0.28f, w * 0.30f)); Dial(Modifier.weight(1f).fillMaxWidth()) { flank(t, s, true) } }
        GaugeStyle.Marquee -> if (w > h * 1.6f) Row(Modifier.fillMaxSize(), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) { Number(min(h * 0.5f, w * 0.18f)); Dial(Modifier.weight(1f).fillMaxHeight()) { flank(t, s, false) } }
        else Column(Modifier.fillMaxSize(), Arrangement.spacedBy(h * 0.025f, Alignment.CenterVertically), Alignment.CenterHorizontally) {
            Number(min(h * 0.24f, w * 0.40f))
            Dial(Modifier.size(min(w * 0.46f, 150.dp), (h * 0.06f).coerceIn(18.dp, 30.dp))) { cell(t, s) }
            if (note != null && h >= 330.dp) note()
            if (h >= 200.dp) Dial(Modifier.weight(1f, false).fillMaxWidth().height(h * 0.50f)) { flank(t, s, false) }
        }
        GaugeStyle.Pulse -> {
            // The car stands under the ring where there is height for it.
            val r = min(w * 0.47f, h * 0.40f)
            Dial { pulse(t, s, r.toPx()) }
            Box(Modifier.fillMaxSize(), Alignment.TopCenter) { Number(r * 0.62f, Modifier.padding(top = r * (if (r < 150.dp) 0.27f else 0.44f)), under = lerp(c.muted, c.text, 0.4f)) }
        }
        GaugeStyle.Smile -> { Dial { smile(t, s) }; Number(side * 0.27f, Modifier.offset(y = -side * 0.06f), under = c.primary) }
        GaugeStyle.Corsa -> { Dial { corsa(t, s) }; Number(side * 0.28f, under = t.map.route) }
        GaugeStyle.Lane -> {
            val phase = roll((s.digits ?: 0) > 3) { 0.35f + s.fraction() * 3f }
            Dial { lane(t, s, phase) }
            Column(Modifier.fillMaxSize()) { val n = min(h * 0.27f, w * 0.40f); Number(n, Modifier.align(Alignment.CenterHorizontally).padding(top = h * 0.02f), ink = Brush.verticalGradient(listOf(c.primary, c.primary)), under = c.primary) }
        }
        else -> if (w > h * 1.15f) Box(Modifier.fillMaxSize()) {
            Row(Modifier.fillMaxSize(), verticalAlignment = Alignment.CenterVertically) { Line(min(h * 0.24f, w * 0.17f), Modifier.width(w * 0.30f).padding(start = 8.dp), below = true); Dial(Modifier.weight(1f).fillMaxHeight()) { breeze(t, s) } }
        } else Column(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally) { Number(min(h * 0.17f, w * 0.30f)); Dial(Modifier.weight(1f).fillMaxWidth()) { breeze(t, s) } }
    }
}

/** Three quarters of a ring, two lines running in from its ends, and your car between them. */
private fun CacheDrawScope.cockpit(t: HelmTheme, s: Speed): DrawResult {
    val sq = square(size.minDimension * 0.045f)
    val o = sq.center
    val rad = sq.width / 2
    val c = t.colors
    val thick = rad * 0.052f
    val box = around(o, rad * 0.93f)
    val car = CarBack(Offset(o.x, o.y + rad * 0.80f), rad * 0.44f, t.look.paint, t.look.signs)
    val base = still("cockpit", t, 24 * density) {
        for ((k, a) in listOf(1.0f to 0.30f, 1.055f to 0.14f)) drawArc(c.outline.copy(alpha = a), 135f, 270f, false, Offset(o.x - rad * k, o.y - rad * k), Size(rad * 2 * k, rad * 2 * k), style = Stroke(density))
        drawCircle(Brush.radialGradient(listOf(c.secondary.copy(alpha = 0.34f), c.secondary.copy(alpha = 0.12f), Color.Transparent), o + Offset(0f, rad * 0.12f), rad * 0.80f), rad * 0.80f, o + Offset(0f, rad * 0.12f))
        drawArc(lerp(c.surface, c.outline, 0.55f), 135f, 270f, false, box.topLeft, box.size, style = Stroke(thick))
        for (e in listOf(135f, 45f)) drawLine(Brush.linearGradient(listOf(c.muted.copy(alpha = 0.75f), c.muted.copy(alpha = 0.10f)), polar(o, rad * 0.90f, e), polar(o, rad * 0.36f, e)), polar(o, rad * 0.90f, e), polar(o, rad * 0.36f, e), 1.5f * density)
        car.draw(this)
    }
    return onDrawBehind {
        base()
        val a = 270f * s.fraction()
        if (a > 0.4f) {
            for ((k, al) in listOf(4.2f to 0.07f, 2.4f to 0.12f, 1f to 1f)) drawArc(s.accent, 135f, a, false, box.topLeft, box.size, alpha = al, style = Stroke(thick * k))
        }
        for (i in 0..8) { val d = 135f + 270f * i / 8f; drawLine(if (d <= 135f + a && a > 0.4f) s.accent else c.outline, polar(o, rad * 0.905f, d), polar(o, rad * 0.83f, d), 1.8f * density) }
    }
}

private fun DrawScope.parked(t: HelmTheme, style: GaugeStyle) {
    val w = size.width
    val h = size.height
    val c = t.colors
    if (style == GaugeStyle.Garage) {
        val car = CarTop(Offset(w / 2, h * 0.51f), minOf(h * 0.92f, w * 1.75f), t.look.paint, t.look.signs)
        pool(car.at, car.high * 0.55f, Color.Black, 0.8f)
        return car.draw(this, false)
    }
    // Drives in from the top of the panel: only the front half is in the picture.
    val high = minOf(w * (if (style == GaugeStyle.Bonnet) 1.62f else 1.45f), h * 2.0f)
    val at = Offset(w / 2, h * (if (style == GaugeStyle.Bonnet) 0.93f else 0.84f) - high / 2)
    val nose = Offset(w / 2, at.y + high / 2)
    val glow = if (style == GaugeStyle.Nose) lerp(c.secondary, Color.White, 0.25f) else c.muted
    pool(nose + Offset(0f, h * 0.02f), w * 0.46f, glow.copy(alpha = 0.55f), if (style == GaugeStyle.Bonnet) 0.13f else 0.42f)
    rotate(180f, at) { CarTop(at, high, t.look.paint, t.look.signs).draw(this, false) }
}

/** Sixty fine marks; the lit ones end in a taller one. */
private fun CacheDrawScope.marks(t: HelmTheme, s: Speed): DrawResult {
    val n = (size.width / (4.6f * density)).toInt().coerceIn(20, 80)
    val c = t.colors
    val step = size.width / n
    val off = t.groove()
    return onDrawBehind {
        val lit = (s.fraction() * n).toInt()
        for (i in 0 until n) {
            val on = i < lit
            val tip = i == lit - 1
            val k = if (tip) 0f else 0.18f
            drawRect(if (on) lerp(if (s.over) s.accent else c.secondary, s.accent, (i / lit.toFloat())).copy(alpha = 0.35f + 0.65f * i / lit) else off, Offset(i * step, size.height * k), Size(if (tip) step * 0.85f else step * 0.42f, size.height * (1 - 2 * k)))
        }
    }
}

private fun CacheDrawScope.slim(t: HelmTheme, s: Speed): DrawResult {
    val c = t.colors
    val y = size.height / 2
    val r = size.height * 0.34f
    val tint = if (s.over) s.accent else c.secondary
    return onDrawBehind {
        val x = r + (size.width - 2 * r) * s.fraction()
        drawLine(t.groove(), Offset(r, y), Offset(size.width - r, y), 5f * density, StrokeCap.Round)
        drawLine(tint, Offset(r, y), Offset(x, y), 5f * density, StrokeCap.Round)
        drawCircle(c.surface, r + 2 * density, Offset(x, y)); drawCircle(tint, r, Offset(x, y), style = Stroke(3f * density))
    }
}

private fun CacheDrawScope.cells(t: HelmTheme, s: Speed): DrawResult {
    val n = 24
    val gap = 3f * density
    val wide = (size.width - gap * (n - 1)) / n
    val c = t.colors
    return onDrawBehind {
        val lit = s.fraction() * n
        for (i in 0 until n) {
            val at = Offset(i * (wide + gap), size.height * 0.2f)
            val one = Size(wide, size.height * 0.6f)
            drawRoundRect(t.groove(), at, one, CornerRadius(2 * density))
            if (i < lit) {
                val on = if (s.over) s.accent else lerp(c.secondary, c.primary, i / n.toFloat())
                drawRoundRect(on.copy(alpha = 0.22f), at - Offset(density, 3 * density), Size(one.width + 2 * density, one.height + 6 * density), CornerRadius(3 * density))
                drawRoundRect(on, at, one, CornerRadius(2 * density))
            }
        }
    }
}

/** The car lying across the panel. [wheels] lights a mark at every wheel: green, and red over the limit. */
private fun CacheDrawScope.flank(t: HelmTheme, s: Speed, wheels: Boolean): DrawResult {
    val o = Offset(size.width / 2, size.height / 2)
    val long = minOf(size.width * 0.94f, size.height * (if (wheels) 1.62f else 1.95f))
    val car = still("flank $wheels", t, 24 * density) {
        pool(o + Offset(0f, long * 0.05f), long * 0.55f, if (t.colors.isLight) t.colors.muted else Color.Black, 0.5f)
        rotate(90f, o) { CarTop(o, long, t.look.paint, t.look.signs).draw(this, false) }
    }
    return onDrawBehind {
        car()
        if (wheels) for (x in listOf(-0.30f, 0.29f)) for (y in listOf(-1f, 1f)) {
            val at = Offset(o.x + x * long - long * 0.095f, o.y + y * long * 0.282f - 2.5f * density)
            // They fill with the speed, from the tail to the nose.
            val on = if (s.over) s.accent else Color(0xFF37C96B)
            val part = long * 0.19f * s.fraction()
            drawRoundRect(t.colors.outline, at, Size(long * 0.19f, 5 * density), CornerRadius(2.5f * density))
            if (part > 5 * density) {
                drawRoundRect(on.copy(alpha = 0.22f), at - Offset(2 * density, 3 * density), Size(part + 4 * density, 11 * density), CornerRadius(5 * density))
                drawRoundRect(on, at, Size(part, 5 * density), CornerRadius(2.5f * density))
            }
        }
    }
}

/** A bar that fills with the speed. */
private fun CacheDrawScope.cell(t: HelmTheme, s: Speed): DrawResult {
    // A plain bar for the speed: anything shaped like a battery would be read as one.
    val body = Size(size.width, minOf(size.height, 12 * density))
    val at = Offset(0f, (size.height - body.height) / 2)
    val r = CornerRadius(body.height / 2)
    return onDrawBehind {
        drawRoundRect(t.groove(), at, body, r)
        val f = s.fraction()
        if (f > 0.02f) drawRoundRect(Brush.horizontalGradient(listOf(if (s.over) s.accent else t.colors.secondary, s.accent), 0f, size.width), at, Size((body.width * f).coerceAtLeast(body.height), body.height), r)
    }
}

/** One thick ring, green into cyan, with only the lines of your car under it. */
private fun CacheDrawScope.pulse(t: HelmTheme, s: Speed, rad: Float): DrawResult {
    val c = t.colors
    val o = Offset(size.width / 2, rad * 1.04f)
    val thick = rad * 0.105f
    val box = around(o, rad * 0.93f)
    val high = rad * 1.22f
    val at = Offset(o.x, minOf(size.height - high / 2, o.y + rad * 0.42f + high / 2))
    val warm = t.map.route
    val brush = along(s, t, o, 270f)
    val base = still("pulse", t, 24 * density) {
        drawCircle(Brush.radialGradient(listOf(warm.copy(alpha = 0.24f), warm.copy(alpha = 0.08f), Color.Transparent), o, rad * 0.86f), rad * 0.86f, o)
        rotate(135f, o) { drawArc(lerp(c.surface, c.outline, 0.45f), 0f, 270f, false, box.topLeft, box.size, style = Stroke(thick, cap = StrokeCap.Round)) }
        CarTop(at, high, t.look.paint, t.look.signs).outline(this, lerp(c.muted, Color.White, 0.25f), lerp(c.bg, c.surface, 0.5f), c.secondary, Color(0xFFFF2A2A))
    }
    return onDrawBehind {
        base()
        val a = 270f * s.fraction()
        if (a > 0.5f) rotate(135f, o) { for ((k, al) in listOf(2.4f to 0.08f, 1.6f to 0.14f, 1f to 1f)) drawArc(brush, 0f, a, false, box.topLeft, box.size, alpha = al, style = Stroke(thick * k, cap = StrokeCap.Round)) }
    }
}

/** The arc hangs below the number and fills from the left. */
private fun CacheDrawScope.smile(t: HelmTheme, s: Speed): DrawResult {
    val sq = square(size.minDimension * 0.04f)
    val o = sq.center
    val rad = sq.width / 2
    val c = t.colors
    val thick = rad * 0.105f
    val box = around(o, rad * 0.90f)
    val inner = around(o, rad * 0.74f)
    val all = 196f
    val brush = Brush.horizontalGradient(listOf(s.accent, if (s.over) s.accent else lerp(c.primary, Color(0xFF2F6BFF), 0.55f)), o.x - rad, o.x + rad)
    return onDrawBehind {
        drawCircle(c.outline.copy(alpha = 0.40f), rad * 0.985f, o, style = Stroke(density))
        drawCircle(Brush.radialGradient(listOf(c.primary.copy(alpha = 0.10f), Color.Transparent), o, rad * 0.8f), rad * 0.8f, o)
        for (i in 0..44) { val d = 188f + 164f * i / 44f; drawLine(c.muted.copy(alpha = if (i % 11 == 0) 0.7f else 0.25f), polar(o, rad * 0.90f, d), polar(o, rad * 0.945f, d), 1.4f * density) }
        drawArc(lerp(c.surface, c.outline, 0.45f), 188f, -all, false, box.topLeft, box.size, style = Stroke(thick, cap = StrokeCap.Round))
        // The last stretch of the scale, as a rev counter marks its red end.
        drawArc(c.secondary, 188f - all * 0.98f, all * 0.24f, false, inner.topLeft, inner.size, style = Stroke(thick * 0.34f, cap = StrokeCap.Round))
        val a = all * s.fraction()
        if (a > 0.5f) for ((k, al) in listOf(2.3f to 0.08f, 1.5f to 0.15f, 1f to 1f)) drawArc(brush, 188f, -a, false, box.topLeft, box.size, alpha = al, style = Stroke(thick * k, cap = StrokeCap.Round))
        for (e in listOf(-1f, 1f)) drawLine(Brush.verticalGradient(listOf(Color.Transparent, c.primary.copy(alpha = 0.75f)), o.y + rad * 0.34f, o.y + rad * 0.70f), Offset(o.x + e * rad * 0.10f, o.y + rad * 0.34f), Offset(o.x + e * rad * 0.24f, o.y + rad * 0.70f), 2f * density)
    }
}

/** The road runs to the horizon under the number, and lights up towards it as you go faster. */
private fun CacheDrawScope.lane(t: HelmTheme, s: Speed, phase: State<Float>): DrawResult {
    val c = t.colors
    val w = size.width
    val h = size.height
    val top = h * 0.44f
    val far = w * 0.075f
    val near = minOf(w * 0.40f, h * 0.36f)
    fun x(e: Float, k: Float) = w / 2 + e * (far + (near - far) * k)
    fun band(k1: Float, k2: Float) = Path().apply { moveTo(x(-0.86f, k1), top + (h - top) * k1); lineTo(x(0.86f, k1), top + (h - top) * k1); lineTo(x(0.86f, k2), top + (h - top) * k2); lineTo(x(-0.86f, k2), top + (h - top) * k2); close() }
    val n = 9
    val bands = List(n) { i -> val a = (i / n.toFloat()); val b = ((i + 0.72f) / n); band(a * a * 0.9f + a * 0.1f, b * b * 0.9f + b * 0.1f) }.reversed()
    val edge = Brush.verticalGradient(listOf(c.text.copy(alpha = 0.05f), c.text.copy(alpha = 0.85f)), top, h)
    return onDrawBehind {
        val lit = s.fraction() * n
        bands.forEachIndexed { i, p -> if (i < lit) drawPath(p, s.accent, alpha = (0.50f - i * 0.035f) * (lit - i).coerceAtMost(1f)) else drawPath(p, c.outline, alpha = 0.16f) }
        for (e in listOf(-1f, 1f)) drawLine(edge, Offset(x(e, 0f), top), Offset(x(e, 1f), h), 3f * density)
        for (i in 0..4) { val a = (i + phase.value) / 5f; val k = a * a; val k2 = (a + 0.09f).coerceAtMost(1f).let { it * it }; drawLine(Color.White.copy(alpha = 0.25f + 0.65f * k), Offset(w / 2, top + (h - top) * k), Offset(w / 2, top + (h - top) * k2), (1f + 4f * k) * density) }
    }
}

/** Your car with an arc at each corner. They open with speed. */
private fun CacheDrawScope.breeze(t: HelmTheme, s: Speed): DrawResult {
    val c = t.colors
    val o = Offset(size.width / 2, size.height / 2)
    val high = minOf(size.height * 0.80f, size.width * 0.96f)
    val car = still("breeze", t, 24 * density) {
        pool(o, high * 0.62f, c.secondary.copy(alpha = 0.45f), 1f)
        CarTop(o, high, t.look.paint, t.look.signs).draw(this, false)
    }
    val rings = listOf(0.52f to 3.4f, 0.585f to 2f)
    return onDrawBehind {
        car()
        val f = s.fraction()
        for ((k, wide) in rings) {
            val b = around(o, high * k)
            for (mid in listOf(-45f, 45f, 135f, 225f)) {
                drawArc(c.outline.copy(alpha = 0.55f), mid - 32f, 64f, false, b.topLeft, b.size, style = Stroke(wide * density, cap = StrokeCap.Round))
                if (f > 0.01f) drawArc(s.accent, mid - 32f * f, 64f * f, false, b.topLeft, b.size, alpha = if (wide > 3f) 1f else 0.5f, style = Stroke((wide + 0.8f) * density, cap = StrokeCap.Round))
            }
        }
    }
}

/** Black glass in a heavy bezel, one broad sweep of colour, and the rest of the scale in fine marks. */
private fun CacheDrawScope.corsa(t: HelmTheme, s: Speed): DrawResult {
    val sq = square(size.minDimension * 0.008f)
    val o = sq.center
    val rad = sq.width / 2
    val c = t.colors
    val thick = rad * 0.095f
    val box = around(o, rad * 0.835f)
    val start = 120f
    val all = 300f
    val brush = Brush.sweepGradient(0f to s.accent, all / 720f to if (s.over) s.accent else lerp(c.primary, c.secondary, 0.35f), all / 360f to if (s.over) s.accent else c.secondary, 1f to s.accent, center = o)
    val dash = PathEffect.dashPathEffect(floatArrayOf(rad * 0.055f, rad * 0.035f))
    val base = still("corsa", t, 0f) {
        drawCircle(Brush.verticalGradient(listOf(lerp(c.surfaceHigh, Color.White, 0.10f), c.surfaceHigh, lerp(c.surfaceHigh, Color.Black, 0.35f)), o.y - rad, o.y + rad), rad, o)
        drawCircle(lerp(c.bg, Color.Black, 0.4f), rad * 0.945f, o)
        drawCircle(Color.White.copy(alpha = 0.07f), rad * 0.945f, o, style = Stroke(1.5f * density))
        for (i in 0..60) { val d = start + all * i / 60f; drawLine(c.muted.copy(alpha = if (i % 10 == 0) 0.95f else 0.40f), polar(o, rad * (if (i % 10 == 0) 0.79f else 0.81f), d), polar(o, rad * 0.86f, d), 1.6f * density) }
        drawCircle(c.muted.copy(alpha = 0.45f), rad * 0.665f, o, style = Stroke(1.3f * density, pathEffect = dash))
    }
    return onDrawBehind {
        base()
        val a = all * s.fraction()
        if (a > 0.5f) rotate(start, o) {
            drawArc(lerp(c.bg, Color.Black, 0.4f), 0f, a, false, box.topLeft, box.size, style = Stroke(thick * 1.3f))
            for ((k, al) in listOf(2.0f to 0.10f, 1f to 1f)) drawArc(brush, 0f, a, false, box.topLeft, box.size, alpha = al, style = Stroke(thick * k, cap = StrokeCap.Round))
        }
        val long = rad * 0.46f
        val y = o.y + rad * 0.45f
        drawLine(c.outline, Offset(o.x - long / 2, y), Offset(o.x + long / 2, y), rad * 0.022f, StrokeCap.Round)
        if (s.fraction() > 0.01f) drawLine(s.accent, Offset(o.x - long / 2, y), Offset(o.x - long / 2 + long * s.fraction(), y), rad * 0.022f, StrokeCap.Round)
    }
}
