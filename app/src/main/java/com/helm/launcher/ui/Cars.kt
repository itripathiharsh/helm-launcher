package com.helm.launcher.ui

import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import com.helm.launcher.theme.CarSigns

/** Cars drawn from lines instead of pictures: sharp at any size, in any paint, and a few kilobytes for all of them. No real make. */
internal class CarTop(val at: Offset, val high: Float, paint: Color, private val signs: CarSigns = CarSigns()) {
    val half = high * 0.232f
    private fun x(v: Float) = at.x + v * half
    private fun y(v: Float) = at.y - high / 2 + v * high
    /** One side is written down; the other is its mirror. */
    private fun shape(vararg p: Float) = Path().apply {
        moveTo(x(p[0]), y(p[1]))
        var i = 2
        while (i < p.size) { cubicTo(x(p[i]), y(p[i + 1]), x(p[i + 2]), y(p[i + 3]), x(p[i + 4]), y(p[i + 5])); i += 6 }
        i = p.size - 2
        lineTo(x(-p[i]), y(p[i + 1]))
        while (i >= 6) { cubicTo(x(-p[i - 2]), y(p[i - 1]), x(-p[i - 4]), y(p[i - 3]), x(-p[i - 6]), y(p[i - 5])); i -= 6 }
        close()
    }
    val body = shape(0f, 0f, 0.42f, 0f, 0.72f, 0.02f, 0.83f, 0.09f, 0.93f, 0.16f, 0.93f, 0.25f, 0.92f, 0.33f, 0.90f, 0.46f, 0.91f, 0.60f, 0.94f, 0.71f, 0.96f, 0.82f, 0.92f, 0.91f, 0.80f, 0.965f, 0.66f, 1.0f, 0.36f, 1.0f, 0f, 1.0f)
    private val front = shape(0f, 0.262f, 0.34f, 0.264f, 0.60f, 0.285f, 0.76f, 0.325f, 0.70f, 0.355f, 0.65f, 0.385f, 0.61f, 0.415f, 0.40f, 0.398f, 0.20f, 0.392f, 0f, 0.392f)
    private val roof = shape(0f, 0.392f, 0.20f, 0.392f, 0.40f, 0.398f, 0.61f, 0.415f, 0.66f, 0.50f, 0.66f, 0.62f, 0.60f, 0.715f, 0.40f, 0.728f, 0.20f, 0.732f, 0f, 0.732f)
    private val rear = shape(0f, 0.732f, 0.20f, 0.732f, 0.40f, 0.728f, 0.60f, 0.715f, 0.66f, 0.76f, 0.70f, 0.80f, 0.74f, 0.835f, 0.50f, 0.858f, 0.25f, 0.866f, 0f, 0.866f)
    private fun side(s: Float) = Path().apply {
        moveTo(x(0.80f * s), y(0.345f)); cubicTo(x(0.76f * s), y(0.375f), x(0.70f * s), y(0.40f), x(0.67f * s), y(0.43f)); cubicTo(x(0.71f * s), y(0.52f), x(0.71f * s), y(0.62f), x(0.66f * s), y(0.71f))
        cubicTo(x(0.70f * s), y(0.75f), x(0.74f * s), y(0.78f), x(0.79f * s), y(0.805f)); cubicTo(x(0.86f * s), y(0.66f), x(0.86f * s), y(0.48f), x(0.80f * s), y(0.345f)); close()
    }
    internal val sides = listOf(side(1f), side(-1f))
    private fun mirror(s: Float) = Path().apply { moveTo(x(0.88f * s), y(0.345f)); cubicTo(x(0.98f * s), y(0.325f), x(1.13f * s), y(0.33f), x(1.15f * s), y(0.35f)); cubicTo(x(1.14f * s), y(0.368f), x(1.0f * s), y(0.372f), x(0.89f * s), y(0.372f)); close() }
    internal val mirrors = listOf(mirror(1f), mirror(-1f))
    private fun lamp(s: Float) = Path().apply { moveTo(x(0.42f * s), y(0.018f)); cubicTo(x(0.62f * s), y(0.028f), x(0.76f * s), y(0.055f), x(0.83f * s), y(0.105f)); cubicTo(x(0.72f * s), y(0.085f), x(0.56f * s), y(0.055f), x(0.42f * s), y(0.040f)); close() }
    internal val lamps = listOf(lamp(1f), lamp(-1f))
    private fun tail(s: Float) = Path().apply { moveTo(x(0.40f * s), y(0.988f)); cubicTo(x(0.62f * s), y(0.985f), x(0.80f * s), y(0.965f), x(0.88f * s), y(0.915f)); cubicTo(x(0.78f * s), y(0.945f), x(0.60f * s), y(0.962f), x(0.40f * s), y(0.966f)); close() }
    internal val tails = listOf(tail(1f), tail(-1f))
    internal val creases = Path().apply { for (s in listOf(1f, -1f)) { moveTo(x(0.50f * s), y(0.05f)); cubicTo(x(0.58f * s), y(0.12f), x(0.62f * s), y(0.19f), x(0.66f * s), y(0.27f)) }; moveTo(x(-0.62f), y(0.905f)); cubicTo(x(-0.3f), y(0.925f), x(0.3f), y(0.925f), x(0.62f), y(0.905f)) }

    internal fun front() = front
    internal fun roofLine() = roof
    internal fun rearGlass() = rear

    private val bright = paint.luminance() > 0.35f
    private val dark = lerp(paint, Color.Black, if (bright) 0.42f else 0.55f)
    private val light = lerp(paint, Color.White, if (bright) 0.65f else 0.22f)
    private val skin = Brush.horizontalGradient(0f to dark, 0.10f to paint, 0.30f to light, 0.5f to paint, 0.70f to light, 0.90f to paint, 1f to dark, startX = x(-0.95f), endX = x(0.95f))
    private val top = Brush.linearGradient(listOf(lerp(paint, Color.White, if (bright) 0.5f else 0.30f), lerp(paint, Color.Black, if (bright) 0.10f else 0.35f)), Offset(x(-0.6f), y(0.40f)), Offset(x(0.6f), y(0.73f)))
    private val glass = Brush.linearGradient(listOf(Color(0xFF39434F), Color(0xFF0C1016), Color(0xFF232B35)), Offset(x(-0.8f), y(0.26f)), Offset(x(0.8f), y(0.87f)))
    private val under = Brush.radialGradient(0.55f to Color.Black.copy(alpha = 0.42f), 1f to Color.Transparent, center = at, radius = high * 0.5f)
    private val line = Stroke(high * 0.0035f, cap = StrokeCap.Round)

    fun draw(d: DrawScope, lights: Boolean = true) = with(d) {
        // A round shadow squeezed to the shape of the car.
        drawContext.canvas.save()
        drawContext.transform.scale(0.62f, 1.10f, at)
        drawCircle(under, high * 0.5f, at)
        drawContext.canvas.restore()
        if (lights && signs.lights != false) for (s in listOf(1f, -1f)) {
            val o = Offset(x(0.62f * s), y(0.03f))
            val beam = Path().apply { moveTo(o.x - half * 0.14f, o.y); lineTo(o.x + half * 0.14f, o.y); lineTo(o.x + half * (0.5f + 0.2f * s), o.y - high * 0.22f); lineTo(o.x - half * (0.5f - 0.2f * s), o.y - high * 0.22f); close() }
            drawPath(beam, Brush.verticalGradient(listOf(Color.Transparent, Color.White.copy(alpha = if (signs.lights == true) 0.42f else 0.20f)), o.y - high * 0.22f, o.y))
        }
        mirrors.forEach { drawPath(it, dark) }
        drawPath(body, skin)
        drawPath(body, Brush.verticalGradient(0f to Color.White.copy(alpha = 0.16f), 0.16f to Color.Transparent, 0.86f to Color.Transparent, 1f to Color.Black.copy(alpha = 0.35f), startY = y(0f), endY = y(1f)))
        drawPath(creases, Color.Black.copy(alpha = 0.22f), style = line)
        drawPath(roof, top)
        drawPath(front, glass); drawPath(rear, glass)
        sides.forEach { drawPath(it, Color(0xFF10151B)) }
        clipPath(front) { drawPath(Path().apply { moveTo(x(-0.55f), y(0.25f)); lineTo(x(-0.20f), y(0.25f)); lineTo(x(-0.42f), y(0.42f)); lineTo(x(-0.72f), y(0.42f)); close() }, Color.White.copy(alpha = 0.12f)) }
        drawPath(body, Color.White.copy(alpha = if (bright) 0.5f else 0.16f), style = line)
        if (signs.lights == true) for (s in listOf(1f, -1f)) {
            for ((v, c) in listOf(0.045f to Color(0xFFDDF0FF), 0.965f to Color(0xFFFF3347))) Offset(x(0.66f * s), y(v)).let { drawCircle(Brush.radialGradient(listOf(c.copy(alpha = 0.75f), Color.Transparent), it, high * 0.055f), high * 0.055f, it) }
        }
        lamps.forEach { drawPath(it, if (signs.lights == false) Color(0xFF7F8A96) else Color(0xFFF4FAFF)) }
        tails.forEach { drawPath(it, if (signs.lights == false) Color(0xFF7A1C26) else Color(0xFFFF3347)) }
        if (signs.engine) check(at.x, y(0.165f))
    }

    /** The sign of the dashboard, on the bonnet it is about. */
    internal fun DrawScope.check(cx: Float, cy: Float) {
        val o = Offset(cx, cy)
        drawCircle(Brush.radialGradient(listOf(AMBER.copy(alpha = 0.55f), Color.Transparent), o, high * 0.10f), high * 0.10f, o)
        val k = high * 0.075f / 24f
        withTransform({ translate(cx - 12f * k, cy - 12f * k); scale(k, k, Offset.Zero) }) { drawPath(Icon.Engine.paths().first, AMBER, style = Stroke(2.4f, cap = StrokeCap.Round, join = StrokeJoin.Round)); drawPath(Icon.Engine.paths().second, AMBER) }
    }
    internal val known get() = signs
}

internal val AMBER = Color(0xFFFFB020)

/** Only the lines of the same car, with its lamps lit. */
internal fun CarTop.outline(d: DrawScope, line: Color, fill: Color, front: Color, back: Color) = with(d) {
    val s = Stroke(high * 0.0075f, cap = StrokeCap.Round)
    mirrors.forEach { drawPath(it, line.copy(alpha = 0.55f), style = s) }
    drawPath(body, fill); drawPath(body, line, style = s)
    drawPath(front(), line.copy(alpha = 0.10f)); drawPath(rearGlass(), line.copy(alpha = 0.10f))
    for (p in listOf(front(), roofLine(), rearGlass())) drawPath(p, line.copy(alpha = 0.75f), style = s)
    sides.forEach { drawPath(it, line.copy(alpha = 0.45f), style = Stroke(high * 0.005f)) }
    drawPath(creases, line.copy(alpha = 0.35f), style = Stroke(high * 0.004f))
    for ((k, a) in listOf(0.05f to 0.18f, 0.026f to 0.30f)) { lamps.forEach { drawPath(it, front.copy(alpha = a), style = Stroke(high * k, cap = StrokeCap.Round)) }; tails.forEach { drawPath(it, back.copy(alpha = a), style = Stroke(high * k, cap = StrokeCap.Round)) } }
    if (known.engine) check(at.x, at.y - high / 2 + high * 0.165f)
    if (known.lights == false) { (lamps + tails).forEach { drawPath(it, line.copy(alpha = 0.6f), style = s) }; return@with }
    lamps.forEach { drawPath(it, front); drawPath(it, front, style = Stroke(high * 0.012f, cap = StrokeCap.Round)) }
    tails.forEach { drawPath(it, back); drawPath(it, back, style = Stroke(high * 0.012f, cap = StrokeCap.Round)) }
}

/** The same car seen from behind, for the dials that look down the road. [at] is the middle of the ground under it. */
internal class CarBack(val at: Offset, val wide: Float, paint: Color, private val signs: CarSigns = CarSigns()) {
    val high = wide * 0.70f
    private fun x(v: Float) = at.x + v * wide
    private fun y(v: Float) = at.y - high + v * high
    private val body = Path().apply {
        moveTo(x(0f), y(0f)); cubicTo(x(0.17f), y(0f), x(0.24f), y(0.015f), x(0.275f), y(0.07f)); cubicTo(x(0.32f), y(0.17f), x(0.35f), y(0.27f), x(0.385f), y(0.355f))
        cubicTo(x(0.45f), y(0.375f), x(0.49f), y(0.42f), x(0.495f), y(0.50f)); cubicTo(x(0.505f), y(0.62f), x(0.50f), y(0.75f), x(0.475f), y(0.86f)); cubicTo(x(0.46f), y(0.915f), x(0.40f), y(0.93f), x(0.32f), y(0.93f))
        lineTo(x(-0.32f), y(0.93f)); cubicTo(x(-0.40f), y(0.93f), x(-0.46f), y(0.915f), x(-0.475f), y(0.86f)); cubicTo(x(-0.50f), y(0.75f), x(-0.505f), y(0.62f), x(-0.495f), y(0.50f))
        cubicTo(x(-0.49f), y(0.42f), x(-0.45f), y(0.375f), x(-0.385f), y(0.355f)); cubicTo(x(-0.35f), y(0.27f), x(-0.32f), y(0.17f), x(-0.275f), y(0.07f)); cubicTo(x(-0.24f), y(0.015f), x(-0.17f), y(0f), x(0f), y(0f)); close()
    }
    private val glass = Path().apply {
        moveTo(x(-0.225f), y(0.085f)); cubicTo(x(-0.10f), y(0.060f), x(0.10f), y(0.060f), x(0.225f), y(0.085f)); cubicTo(x(0.265f), y(0.17f), x(0.295f), y(0.25f), x(0.315f), y(0.335f))
        cubicTo(x(0.12f), y(0.375f), x(-0.12f), y(0.375f), x(-0.315f), y(0.335f)); cubicTo(x(-0.295f), y(0.25f), x(-0.265f), y(0.17f), x(-0.225f), y(0.085f)); close()
    }
    private val lamp = Path().apply {
        moveTo(x(-0.485f), y(0.470f)); cubicTo(x(-0.40f), y(0.475f), x(-0.30f), y(0.500f), x(-0.20f), y(0.510f)); lineTo(x(0.20f), y(0.510f)); cubicTo(x(0.30f), y(0.500f), x(0.40f), y(0.475f), x(0.485f), y(0.470f))
        lineTo(x(0.492f), y(0.560f)); cubicTo(x(0.40f), y(0.575f), x(0.32f), y(0.560f), x(0.22f), y(0.540f)); lineTo(x(-0.22f), y(0.540f)); cubicTo(x(-0.32f), y(0.560f), x(-0.40f), y(0.575f), x(-0.492f), y(0.560f)); close()
    }
    private val low = Path().apply { moveTo(x(-0.40f), y(0.80f)); lineTo(x(0.40f), y(0.80f)); cubicTo(x(0.42f), y(0.86f), x(0.40f), y(0.93f), x(0.33f), y(0.93f)); lineTo(x(-0.33f), y(0.93f)); cubicTo(x(-0.40f), y(0.93f), x(-0.42f), y(0.86f), x(-0.40f), y(0.80f)); close() }
    private val bright = paint.luminance() > 0.35f
    private val skin = Brush.verticalGradient(0f to lerp(paint, Color.White, if (bright) 0.5f else 0.35f), 0.10f to paint, 0.38f to lerp(paint, Color.White, if (bright) 0.4f else 0.24f), 0.50f to paint, 1f to lerp(paint, Color.Black, 0.55f), startY = y(0f), endY = y(0.93f))
    private val pane = Brush.verticalGradient(listOf(Color(0xFF11151C), Color(0xFF39424F)), y(0.07f), y(0.36f))
    private val red = Color(0xFFFF2F45)
    private val shade = Brush.radialGradient(0.2f to Color.Black.copy(alpha = 0.70f), 1f to Color.Transparent, center = Offset(at.x, at.y), radius = wide * 0.62f)
    private val shine = Brush.radialGradient(listOf(red.copy(alpha = 0.50f), Color.Transparent), Offset(at.x, y(0.52f)), wide * 0.60f)

    fun draw(d: DrawScope) = with(d) {
        drawContext.canvas.save()
        drawContext.transform.scale(1f, 0.20f, at)
        drawCircle(shade, wide * 0.62f, at)
        drawContext.canvas.restore()
        for (s in listOf(-1f, 1f)) drawRoundRect(Color(0xFF07080A), Offset(x(0.385f * s) - wide * 0.06f, y(0.76f)), Size(wide * 0.12f, high * 0.24f), CornerRadius(wide * 0.022f))
        for (s in listOf(-1f, 1f)) drawOval(Color(0xFF12161C), Offset(x(0.445f * s) - wide * 0.05f, y(0.27f)), Size(wide * 0.10f, high * 0.085f))
        drawPath(body, skin)
        drawPath(glass, pane)
        clipPath(glass) { drawPath(Path().apply { moveTo(x(0.02f), y(0.05f)); lineTo(x(0.13f), y(0.05f)); lineTo(x(0.05f), y(0.40f)); lineTo(x(-0.10f), y(0.40f)); close() }, Color.White.copy(alpha = 0.10f)) }
        drawPath(body, Color.White.copy(alpha = 0.18f), style = Stroke(wide * 0.004f))
        drawPath(low, Color(0xFF0B0D11))
        drawRoundRect(Color(0xFFE9EDF2), Offset(x(-0.085f), y(0.635f)), Size(wide * 0.17f, high * 0.085f), CornerRadius(wide * 0.008f))
        for (i in 0..4) drawRect(Color(0xFF3A414B), Offset(x(-0.062f + i * 0.027f), y(0.660f)), Size(wide * 0.014f, high * 0.036f))
        for (s in listOf(-1f, 1f)) drawRoundRect(Color(0xFF9BA3AE), Offset(x(0.27f * s) - wide * 0.045f, y(0.845f)), Size(wide * 0.09f, high * 0.035f), CornerRadius(wide * 0.01f))
        if (signs.lights == false) return@with drawPath(lamp, Color(0xFF7A1C26))
        drawCircle(shine, wide * 0.60f, Offset(at.x, y(0.52f)), alpha = if (signs.lights == true) 1f else 0.8f)
        drawPath(lamp, red)
        drawLine(Color.White.copy(alpha = 0.85f), Offset(x(-0.455f), y(0.512f)), Offset(x(-0.24f), y(0.528f)), wide * 0.006f, StrokeCap.Round)
        drawLine(Color.White.copy(alpha = 0.85f), Offset(x(0.455f), y(0.512f)), Offset(x(0.24f), y(0.528f)), wide * 0.006f, StrokeCap.Round)
    }
}

/** Light on the floor under a car. */
internal fun DrawScope.pool(at: Offset, r: Float, color: Color, flat: Float = 0.34f) {
    drawContext.canvas.save()
    drawContext.transform.scale(1f, flat, at)
    drawCircle(Brush.radialGradient(listOf(color.copy(alpha = 0.55f), color.copy(alpha = 0.18f), Color.Transparent), at, r), r, at)
    drawContext.canvas.restore()
}

internal fun around(o: Offset, r: Float) = Rect(o, r)
