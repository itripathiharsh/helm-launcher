package com.helm.launcher.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.helm.launcher.theme.ClockStyle
import com.helm.launcher.theme.GaugeStyle
import com.helm.launcher.theme.LocalHelm
import com.helm.launcher.theme.LocalMotion
import com.helm.launcher.theme.kept
import kotlin.math.roundToInt

/** How a theme writes its biggest numbers. */
enum class Figures { Type, Dots, Lcd, Flip }

val ClockStyle.figures get() = when (this) { ClockStyle.Dots -> Figures.Dots; ClockStyle.Lcd -> Figures.Lcd; ClockStyle.Flip -> Figures.Flip; else -> Figures.Type }
val GaugeStyle.figures get() = when (this) { GaugeStyle.Dots -> Figures.Dots; GaugeStyle.Lcd -> Figures.Lcd; else -> Figures.Type }

/** Width of [text] for a height of one. Type differs per font and has [fitSize] for that. */
fun Figures.width(text: String): Float = when (this) {
    Figures.Dots -> (text.sumOf { (glyphs[it] ?: glyphs.getValue('-'))[0].length + 1 } - 1) / 7f
    Figures.Lcd -> text.sumOf { if (it == ':') 0.26 else 0.66 }.toFloat() - 0.10f
    Figures.Flip -> text.sumOf { if (it == ':') 0.24 else 0.70 }.toFloat() - 0.06f
    Figures.Type -> text.length * 0.56f
}

/** Big numbers in the theme's own hand. [size] is their height in dp. */
@Composable
fun BigFigures(text: String, size: Float, kind: Figures, modifier: Modifier = Modifier, color: Color = LocalHelm.current.colors.text) {
    val t = LocalHelm.current
    when (kind) {
        Figures.Type -> HText(text, t.number(size.sp, color).copy(fontFeatureSettings = null), modifier)
        Figures.Dots -> DotFigures(text, size.dp, color, modifier)
        Figures.Lcd -> LcdFigures(text, size.dp, color, modifier)
        Figures.Flip -> FlipFigures(text, size.dp, modifier)
    }
}

private val glyphs: Map<Char, List<String>> = mapOf(
    '0' to ".###.|#...#|#...#|#...#|#...#|#...#|.###.", '1' to "..#..|.##..|..#..|..#..|..#..|..#..|.###.", '2' to ".###.|#...#|....#|...#.|..#..|.#...|#####",
    '3' to ".###.|#...#|....#|..##.|....#|#...#|.###.", '4' to "...#.|..##.|.#.#.|#..#.|#####|...#.|...#.", '5' to "#####|#....|####.|....#|....#|#...#|.###.",
    '6' to ".###.|#....|#....|####.|#...#|#...#|.###.", '7' to "#####|....#|...#.|..#..|..#..|..#..|..#..", '8' to ".###.|#...#|#...#|.###.|#...#|#...#|.###.",
    '9' to ".###.|#...#|#...#|.####|....#|....#|.###.", ':' to ".|#|.|.|.|#|.", '-' to ".....|.....|.....|#####|.....|.....|.....",
).mapValues { it.value.split("|") }

/** Dots sit on whole pixels with whole-pixel gaps, so they are as sharp on 480 lines as on 1080. */
@Composable
private fun DotFigures(text: String, size: Dp, color: Color, modifier: Modifier) {
    val d = LocalDensity.current
    val off = lerp(LocalHelm.current.colors.surface, LocalHelm.current.colors.outline, 0.38f)
    val cell = with(d) { (size.toPx() / 7f).toInt().coerceAtLeast(2) }
    val shapes = text.map { glyphs[it] ?: glyphs.getValue('-') }
    val cols = shapes.sumOf { it[0].length + 1 } - 1
    val gap = (cell / 6).coerceAtLeast(1)
    Spacer(with(d) { modifier.size((cell * cols).toDp(), (cell * 7).toDp()) }.semantics { contentDescription = text }.kept().drawBehind {
        var x0 = 0
        shapes.forEach { g ->
            g.forEachIndexed { y, row -> row.forEachIndexed { x, on ->
                val at = Offset((x0 + x * cell).toFloat(), (y * cell).toFloat())
                val s = (cell - gap).toFloat()
                if (on == '#' || g[0].length > 1) { if (cell >= 9) drawCircle(if (on == '#') color else off, s / 2, at + Offset(s / 2, s / 2)) else drawRect(if (on == '#') color else off, at, Size(s, s)) }
            } }
            x0 += (g[0].length + 1) * cell
        }
    })
}

private val segmentsOf = mapOf('0' to "abcdef", '1' to "bc", '2' to "abged", '3' to "abgcd", '4' to "fgbc", '5' to "afgcd", '6' to "afgedc", '7' to "abc", '8' to "abcdefg", '9' to "abcdfg", '-' to "g")

/** Seven segments, the unlit ones faintly there, like a wristwatch. */
@Composable
private fun LcdFigures(text: String, size: Dp, color: Color, modifier: Modifier) {
    val d = LocalDensity.current
    val h = with(d) { size.roundToPx() }
    val dw = (h * 0.56f).roundToInt()
    val step = (h * 0.66f).roundToInt()
    val colon = (h * 0.26f).roundToInt()
    val width = text.sumOf { if (it == ':') colon else step } - (h * 0.10f).roundToInt()
    Spacer(with(d) { modifier.size(width.toDp(), h.toDp()) }.semantics { contentDescription = text }.drawWithCache {
        val th = (h * 0.125f).roundToInt().coerceAtLeast(2).toFloat()
        val parts = lcdParts(dw.toFloat(), h.toFloat(), th)
        onDrawBehind {
            var x = 0f
            text.forEach { ch ->
                if (ch == ':') {
                    val s = th
                    val cx = (x + (colon - h * 0.10f - s) / 2f).roundToInt().toFloat()
                    drawRect(color, Offset(cx, (h * 0.28f).roundToInt().toFloat()), Size(s, s)); drawRect(color, Offset(cx, (h * 0.62f).roundToInt().toFloat()), Size(s, s))
                    x += colon
                } else {
                    val on = segmentsOf[ch] ?: "g"
                    parts.forEach { (name, p) -> p.translate(Offset(x, 0f)); drawPath(p, if (name in on) color else color.copy(alpha = 0.07f)); p.translate(Offset(-x, 0f)) }
                    x += step
                }
            }
        }
    })
}

private fun lcdParts(w: Float, h: Float, t: Float): Map<Char, Path> {
    val g = (t * 0.10f).coerceAtLeast(1f)
    val m = h / 2
    fun flat(y: Float) = Path().apply { val i = t / 2; moveTo(i + g, y + i); lineTo(t + g, y); lineTo(w - t - g, y); lineTo(w - i - g, y + i); lineTo(w - t - g, y + t); lineTo(t + g, y + t); close() }
    fun tall(x: Float, a: Float, b: Float) = Path().apply { val i = t / 2; moveTo(x + i, a + g); lineTo(x + t, a + i + g); lineTo(x + t, b - i - g); lineTo(x + i, b - g); lineTo(x, b - i - g); lineTo(x, a + i + g); close() }
    val i = t / 2
    return mapOf(
        'a' to flat(0f), 'g' to flat(m - i), 'd' to flat(h - t),
        'f' to tall(0f, i, m), 'b' to tall(w - t, i, m), 'e' to tall(0f, m, h - i), 'c' to tall(w - t, m, h - i),
    )
}

/** Split-flap cards. When a number changes, its upper half falls. */
@Composable
private fun FlipFigures(text: String, size: Dp, modifier: Modifier) {
    val t = LocalHelm.current
    val c = t.colors
    val move = LocalMotion.current
    val m = rememberTextMeasurer(24)
    var old by remember { mutableStateOf(text) }
    val fall = remember { Animatable(1f) }
    LaunchedEffect(text) {
        if (old != text) { if (move && old.length == text.length) { fall.snapTo(0f); fall.animateTo(1f, tween(420)) }; old = text }
    }
    val h = size.value
    val style = t.number((h * 0.84f).sp).copy(shadow = null)
    Spacer(modifier.size((Figures.Flip.width(text) * h).dp, size).semantics { contentDescription = text }.drawWithCache {
        val u = this.size.height
        val now = text.map { m.measure(it.toString(), style) }
        val then = old.map { m.measure(it.toString(), style) }
        val card = lerp(c.bg, Color(0xFF0A0706), 0.6f)
        val top = Brush.verticalGradient(listOf(lerp(card, Color.White, 0.30f), lerp(card, Color.White, 0.17f)), endY = u / 2)
        val low = Brush.verticalGradient(listOf(lerp(card, Color.White, 0.08f), lerp(card, Color.White, 0.20f)), startY = u / 2, endY = u)
        val r = CornerRadius(u * 0.09f)
        fun DrawScope.half(x: Float, upper: Boolean, l: androidx.compose.ui.text.TextLayoutResult) = clipRect(x, if (upper) 0f else u / 2, x + u * 0.64f, if (upper) u / 2 else u) {
            drawRoundRect(if (upper) top else low, Offset(x, 0f), Size(u * 0.64f, u), r)
            drawText(l, topLeft = Offset(x + (u * 0.64f - l.size.width) / 2f, (u - l.size.height) / 2f))
        }
        onDrawBehind {
            var x = 0f
            text.forEachIndexed { i, ch ->
                if (ch == ':') {
                    for (y in listOf(0.34f, 0.66f)) drawCircle(c.primary, u * 0.045f, Offset(x + u * 0.09f, u * y))
                    x += u * 0.24f
                    return@forEachIndexed
                }
                val f = if (old.length == text.length && old[i] != ch) fall.value else 1f
                val was = if (f < 1f) then[i] else now[i]
                half(x, true, now[i]); half(x, false, was)
                if (f < 0.5f) scale(1f, 1f - f * 2f, Offset(x, u / 2)) { half(x, true, was) } else if (f < 1f) scale(1f, f * 2f - 1f, Offset(x, u / 2)) { half(x, false, now[i]) }
                drawRect(Color.Black, Offset(x, u / 2 - u * 0.008f), Size(u * 0.64f, (u * 0.016f).coerceAtLeast(1.5f)))
                for (k in 0..1) drawRect(lerp(c.muted, Color.Black, 0.5f), Offset(x + (if (k == 0) 0f else u * 0.615f), u * 0.45f), Size(u * 0.025f, u * 0.10f))
                x += u * 0.70f
            }
        }
    })
}
