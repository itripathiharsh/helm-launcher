package com.helm.launcher.theme

import androidx.compose.foundation.background
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.CacheDrawScope
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.addOutline
import androidx.compose.ui.graphics.drawOutline
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.lerp
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.roundToInt
import kotlin.math.sin

/** What to paint, worked out once. */
internal fun painting(what: DrawScope.() -> Unit) = what

/** A line width that lands on whole pixels and never gets thinner than two of them. */
fun DrawScope.crispPx(dp: Float): Float = (dp * density).roundToInt().coerceAtLeast(2).toFloat()

/** A frame made of four filled bars, so its edges fall exactly between pixels. */
fun DrawScope.crispFrame(color: Color, w: Float) {
    drawRect(color, Offset.Zero, Size(size.width, w))
    drawRect(color, Offset(0f, size.height - w), Size(size.width, w))
    drawRect(color, Offset(0f, w), Size(w, size.height - 2 * w))
    drawRect(color, Offset(size.width - w, w), Size(w, size.height - 2 * w))
}

/** The panel materials of the signature and the crisp themes. */
internal fun CacheDrawScope.newTile(theme: HelmTheme, highlighted: Boolean): DrawScope.() -> Unit {
    val c = theme.colors
    val o = theme.shape.createOutline(size, layoutDirection, this)
    val a = theme.tileOpacity
    val px = density
    val h = size.height
    val w = size.width
    fun down(vararg s: Pair<Float, Color>) = Brush.verticalGradient(*s, endY = h.coerceAtLeast(1f))
    return when (theme.tile) {
        // Piano lacquer: a hard reflection across the top, and a chrome rim that is bright, dark, then bright again.
        TileStyle.Lacquer -> {
            val body = down(0f to lerp(c.surface, c.surfaceHigh, 0.8f).copy(alpha = a), 0.5f to c.surface.copy(alpha = a), 1f to lerp(c.surface, c.bg, 0.7f).copy(alpha = a))
            val shape = Path().apply { addOutline(o) }
            val shine = Path().apply { moveTo(0f, 0f); lineTo(w, 0f); lineTo(w, h * 0.16f); quadraticTo(w * 0.5f, h * 0.30f, 0f, h * 0.42f); close() }
            val gloss = Brush.verticalGradient(listOf(Color.White.copy(alpha = 0.13f), Color.White.copy(alpha = 0.03f)), endY = (h * 0.42f).coerceAtLeast(1f))
            val chrome = down(0f to lerp(c.primary, Color.White, 0.6f), 0.28f to lerp(c.primary, Color.Black, 0.45f), 0.5f to lerp(c.primary, Color.Black, 0.65f), 0.72f to lerp(c.primary, Color.Black, 0.25f), 1f to lerp(c.primary, Color.Black, 0.72f))
            painting {
                drawOutline(o, body)
                clipPath(shape) { drawPath(shine, gloss) }
                drawOutline(o, Color.Black.copy(alpha = 0.7f), style = Stroke(5f * px))
                drawOutline(o, chrome, style = Stroke(2.5f * px))
                if (highlighted) drawOutline(o, c.secondary, style = Stroke(3f * px))
            }
        }
        // A lit tube: a thin white core inside two wider, fainter rings.
        TileStyle.Neon -> {
            val tube = Brush.linearGradient(listOf(c.primary, c.secondary), Offset.Zero, Offset(w, h))
            val body = down(0f to c.surface.copy(alpha = 0.90f * a), 1f to c.bg.copy(alpha = 0.94f * a))
            val edge = if (highlighted) 1.6f else 1f
            painting {
                drawOutline(o, body)
                drawOutline(o, tube, alpha = 0.10f * edge, style = Stroke(13f * px))
                drawOutline(o, tube, alpha = 0.20f * edge, style = Stroke(6.5f * px))
                drawOutline(o, tube, style = Stroke(2f * px * edge))
            }
        }
        // No box at all: a heavy rule above, a fine one below, as columns are set apart in print.
        TileStyle.Paper -> painting {
            drawRect(c.surface.copy(alpha = a))
            drawRect(c.text, size = Size(w, 4f * px))
            drawRect(c.text, Offset(0f, 6.5f * px), Size(w, 1f * px))
            drawRect(c.text, Offset(0f, h - 1.25f * px), Size(w, 1.25f * px))
            if (highlighted) drawOutline(o, c.primary, style = Stroke(4f * px))
        }
        // A brushed faceplate with a raised edge and a screw in every corner.
        TileStyle.Deck -> {
            val body = down(0f to lerp(c.surfaceHigh, c.surface, 0.25f).copy(alpha = a), 0.12f to c.surface.copy(alpha = a), 1f to lerp(c.surface, c.bg, 0.35f).copy(alpha = a))
            val shape = Path().apply { addOutline(o) }
            val screws = w > 150f * px && h > 84f * px
            val rnd = kotlin.random.Random(3)
            val grain = List((h / (2.5f * px)).toInt().coerceIn(0, 420)) { rnd.nextFloat() }
            painting {
                drawOutline(o, body)
                clipPath(shape) {
                    grain.forEachIndexed { i, g -> drawRect((if (g > 0.5f) Color.White else Color.Black).copy(alpha = 0.035f * g + 0.01f), Offset(0f, i * 2.5f * px), Size(w, px)) }
                    drawRect(Color.White.copy(alpha = 0.20f), size = Size(w, 1.5f * px))
                    drawRect(Color.Black.copy(alpha = 0.50f), Offset(0f, h - 3f * px), Size(w, 3f * px))
                }
                drawOutline(o, Color.Black.copy(alpha = 0.65f), style = Stroke(1.5f * px))
                if (screws) for (i in 0..3) screw(Offset(if (i % 2 == 0) 11f * px else w - 11f * px, if (i < 2) 11f * px else h - 11f * px), 4.5f * px, i * 37f + 20f, c)
                if (highlighted) drawOutline(o, c.primary, style = Stroke(3f * px))
            }
        }
        // Glass with only its corners marked, like symbols on a flight display.
        TileStyle.Bracket -> {
            val l = minOf(22f * px, w / 3, h / 3)
            val corners = Path().apply {
                val i = 1f * px
                moveTo(i, l); lineTo(i, i); lineTo(l, i); moveTo(w - l, i); lineTo(w - i, i); lineTo(w - i, l)
                moveTo(w - i, h - l); lineTo(w - i, h - i); lineTo(w - l, h - i); moveTo(l, h - i); lineTo(i, h - i); lineTo(i, h - l)
            }
            painting {
                drawRect(c.surface.copy(alpha = 0.90f * a))
                drawPath(corners, if (highlighted) c.primary else c.muted, style = Stroke((if (highlighted) 4f else 2f) * px, cap = StrokeCap.Square))
            }
        }
        // One calm colour, a touch lighter at the top.
        TileStyle.Plate -> {
            val body = down(0f to lerp(c.surface, if (c.isLight) Color.White else c.surfaceHigh, 0.30f).copy(alpha = a), 1f to c.surface.copy(alpha = a))
            val rim = Color.White.copy(alpha = if (c.isLight) 0.9f else 0.055f)
            painting { drawOutline(o, body); drawOutline(o, if (highlighted) c.primary else rim, style = Stroke((if (highlighted) 3f else 1.2f) * px)) }
        }
        // Frosted glass: the light behind it comes through a little, and its top edge catches some.
        TileStyle.Frost -> {
            val body = if (c.isLight) down(0f to Color.White.copy(alpha = 0.96f * a), 1f to c.surface.copy(alpha = 0.90f * a))
            else Brush.linearGradient(listOf(lerp(c.surfaceHigh, c.secondary, 0.10f).copy(alpha = 0.90f * a), c.surface.copy(alpha = 0.90f * a), lerp(c.surface, c.bg, 0.45f).copy(alpha = 0.92f * a)), Offset.Zero, Offset(w * 0.7f, h))
            val rim = if (c.isLight) down(0f to Color.White, 1f to c.outline.copy(alpha = 0.55f)) else Brush.linearGradient(listOf(Color.White.copy(alpha = 0.34f), Color.White.copy(alpha = 0.06f), lerp(c.primary, Color.White, 0.3f).copy(alpha = 0.22f)), Offset.Zero, Offset(w, h))
            painting { drawOutline(o, body); drawOutline(o, rim, style = Stroke(1.4f * px)); if (highlighted) drawOutline(o, c.primary, style = Stroke(3f * px)) }
        }
        // Dark, with coloured light spilling in at two corners.
        TileStyle.Aura -> {
            val shape = Path().apply { addOutline(o) }
            val r = max(w, h) * 0.75f
            val one = Brush.radialGradient(listOf(c.secondary.copy(alpha = 0.22f), Color.Transparent), Offset(0f, 0f), r)
            val two = Brush.radialGradient(listOf(c.primary.copy(alpha = 0.12f), Color.Transparent), Offset(w, h), r)
            val rim = Brush.linearGradient(listOf(lerp(c.secondary, Color.White, 0.3f).copy(alpha = 0.42f), Color.White.copy(alpha = 0.05f), c.primary.copy(alpha = 0.30f)), Offset.Zero, Offset(w, h))
            painting {
                drawOutline(o, c.surface.copy(alpha = 0.95f * a))
                clipPath(shape) { drawRect(one); drawRect(two) }
                drawOutline(o, rim, style = Stroke(1.4f * px)); if (highlighted) drawOutline(o, c.primary, style = Stroke(3f * px))
            }
        }
        // Black glass over a field of dots that fades out towards the top.
        TileStyle.Speckle -> {
            val step = 13f * px
            val dots = buildList { var y = h - step * 0.8f; while (y > h * 0.45f) { val k = ((y / h) - 0.45f) / 0.55f; var x = step * 0.8f; while (x < w - step * 0.4f) { add(Offset(x, y) to 0.30f * k * k); x += step }; y -= step } }.takeIf { it.size < 1400 }.orEmpty()
            val body = down(0f to c.surface.copy(alpha = a), 1f to lerp(c.surface, c.secondary, 0.10f).copy(alpha = a))
            val shape = Path().apply { addOutline(o) }
            painting {
                drawOutline(o, body)
                clipPath(shape) { dots.forEach { (p, k) -> drawCircle(c.secondary.copy(alpha = k), 1.2f * px, p) } }
                if (highlighted) drawOutline(o, c.primary, style = Stroke(3f * px))
            }
        }
        // Satin metal: lighter at the top, a fine bright edge there.
        TileStyle.Satin -> {
            val body = down(0f to lerp(c.surfaceHigh, Color.White, 0.05f).copy(alpha = a), 0.45f to c.surface.copy(alpha = a), 1f to lerp(c.surface, c.bg, 0.45f).copy(alpha = a))
            painting {
                drawOutline(o, body)
                drawRect(Color.White.copy(alpha = 0.16f), Offset(3f * px, 0f), Size((w - 6f * px).coerceAtLeast(0f), 1.2f * px))
                drawOutline(o, if (highlighted) c.primary else Color.Black.copy(alpha = 0.5f), style = Stroke((if (highlighted) 3f else 1f) * px))
            }
        }
        // No frame at all, only a line of metal above and below that fades towards its ends.
        TileStyle.Hairline -> {
            val metal = Brush.horizontalGradient(0f to c.primary.copy(alpha = 0f), 0.18f to c.primary.copy(alpha = 0.85f), 0.5f to lerp(c.primary, Color.White, 0.55f), 0.82f to c.primary.copy(alpha = 0.85f), 1f to c.primary.copy(alpha = 0f), startX = 0f, endX = w.coerceAtLeast(1f))
            val body = down(0f to lerp(c.surface, c.primary, 0.07f).copy(alpha = 0.96f * a), 0.4f to c.surface.copy(alpha = 0.96f * a), 1f to c.surface.copy(alpha = 0.96f * a))
            painting {
                drawOutline(o, body)
                drawRect(metal, size = Size(w, 1.8f * px)); drawRect(metal, Offset(0f, h - 1.2f * px), Size(w, 1.2f * px), alpha = 0.7f)
                if (highlighted) drawOutline(o, c.primary, style = Stroke(3f * px))
            }
        }
        // Flat, with one clear thin line around it.
        TileStyle.Contour -> {
            val rim = lerp(c.outline, c.text, 0.12f)
            painting { drawOutline(o, c.surface.copy(alpha = a)); drawOutline(o, if (highlighted) c.primary else rim, style = Stroke((if (highlighted) 3f else 1.3f) * px)) }
        }
        TileStyle.Block -> painting { drawRect(c.surface.copy(alpha = a)); if (highlighted) crispFrame(c.primary, crispPx(4f)) }
        else -> painting { drawRect(c.surface.copy(alpha = a)); crispFrame(if (highlighted) c.primary else c.outline, crispPx(if (highlighted) 4f else 2f)) }
    }
}

private fun DrawScope.screw(at: Offset, r: Float, turn: Float, c: HelmColors) {
    drawCircle(Color.Black.copy(alpha = 0.6f), r * 1.25f, at)
    drawCircle(Brush.verticalGradient(listOf(lerp(c.muted, Color.White, 0.2f), lerp(c.muted, Color.Black, 0.55f)), at.y - r, at.y + r), r, at)
    val a = turn * PI.toFloat() / 180f
    val d = Offset(cos(a) * r * 0.75f, sin(a) * r * 0.75f)
    drawLine(Color.Black.copy(alpha = 0.7f), at - d, at + d, r * 0.36f)
}

/** What a button, a selected item or a shelf is made of. The Dashscape 2 look is a flat fill, and stays exactly that. */
@Composable
fun Modifier.face(color: Color, shape: Shape = LocalHelm.current.smallShape): Modifier {
    val t = LocalHelm.current
    if (t.look.face == FaceStyle.Flat || t.light && t.look.face !in setOf(FaceStyle.Ink, FaceStyle.Bezel, FaceStyle.Framed)) return background(color, shape)
    if (color.alpha == 0f) return this
    return then(Modifier.drawWithCache { val p = faceOf(t, color, shape); onDrawBehind(p) })
}

private fun CacheDrawScope.faceOf(t: HelmTheme, color: Color, shape: Shape): DrawScope.() -> Unit {
    val c = t.colors
    val o = shape.createOutline(size, layoutDirection, this)
    val px = density
    val h = size.height
    // Main actions and warnings are solid; everything else may be a frame.
    val solid = color.alpha > 0.98f && contrast(color, c.surface) > 2.4f
    fun down(vararg s: Pair<Float, Color>) = Brush.verticalGradient(*s, endY = h.coerceAtLeast(1f))
    return when (t.look.face) {
        FaceStyle.Chrome -> {
            val body = if (solid) down(0f to lerp(color, Color.White, 0.55f), 0.47f to color, 0.50f to lerp(color, Color.Black, 0.22f), 1f to lerp(color, Color.White, 0.10f))
            else down(0f to lerp(color, Color.White, 0.12f), 0.5f to color, 1f to lerp(color, Color.Black, 0.25f))
            val rim = down(0f to Color.White.copy(alpha = if (solid) 0.9f else 0.34f), 1f to Color.Black.copy(alpha = 0.5f))
            painting { drawOutline(o, body); drawOutline(o, rim, style = Stroke(1.5f * px)) }
        }
        FaceStyle.Neon -> painting {
            if (solid) {
                drawOutline(o, color, alpha = 0.14f, style = Stroke(15f * px)); drawOutline(o, color, alpha = 0.26f, style = Stroke(7f * px))
                drawOutline(o, color)
            } else {
                drawOutline(o, color, alpha = 0.55f)
                drawOutline(o, c.secondary, alpha = 0.18f, style = Stroke(5f * px)); drawOutline(o, c.secondary, alpha = 0.85f, style = Stroke(1.5f * px))
            }
        }
        FaceStyle.Ink -> painting { if (solid) drawOutline(o, color) else drawOutline(o, c.text, style = Stroke(1.5f * px)) }
        // A key stands four dp proud of the deck, on a darker foot.
        FaceStyle.Key -> {
            val foot = 4f * px
            val top = shape.createOutline(Size(size.width, (h - foot).coerceAtLeast(1f)), layoutDirection, this)
            val body = Brush.verticalGradient(listOf(lerp(color, Color.White, if (solid) 0.22f else 0.11f), color, lerp(color, Color.Black, 0.10f)), endY = h)
            painting {
                drawOutline(o, lerp(color, Color.Black, 0.62f).copy(alpha = 1f))
                drawOutline(top, body)
                drawOutline(top, Color.White.copy(alpha = if (solid) 0.35f else 0.13f), style = Stroke(1f * px))
            }
        }
        // Lit from inside, with a soft light around it.
        FaceStyle.Gel -> {
            val body = if (solid) Brush.linearGradient(listOf(lerp(color, Color.White, 0.22f), color, lerp(color, if (color == c.primary && contrast(c.secondary, readableOn(color)) >= 3f) c.secondary else color, 0.55f)), Offset.Zero, Offset(size.width, h))
            else down(0f to lerp(color, Color.White, 0.07f), 1f to color)
            painting {
                if (solid) { drawOutline(o, color, alpha = 0.10f, style = Stroke(16f * px)); drawOutline(o, color, alpha = 0.18f, style = Stroke(8f * px)) }
                drawOutline(o, body)
                drawOutline(o, Color.White.copy(alpha = if (solid) 0.35f else 0.07f), style = Stroke(1f * px))
            }
        }
        // Stands a little proud of the panel, with a soft shadow under it.
        FaceStyle.Raised -> {
            val body = if (solid) down(0f to lerp(color, Color.White, 0.20f), 1f to color)
            else if (color.alpha < 0.9f) down(0f to color, 1f to color)
            else if (c.isLight) down(0f to Color.White.copy(alpha = color.alpha), 1f to lerp(color, Color.White, 0.45f))
            else down(0f to lerp(color, Color.White, 0.09f), 1f to lerp(color, Color.Black, 0.10f))
            val cast = if (solid) lerp(color, Color.Black, 0.25f) else if (c.isLight) c.muted else Color.Black
            painting {
                if (color.alpha > 0.5f) { drawContext.canvas.save(); drawContext.transform.translate(0f, 2.5f * px); for ((k, al) in listOf(9f to 0.05f, 5f to 0.08f, 2f to 0.12f)) drawOutline(o, cast, alpha = al * (if (c.isLight) 1f else 1.6f), style = Stroke(k * px)); drawContext.canvas.restore() }
                drawOutline(o, body)
                drawOutline(o, Color.White.copy(alpha = if (c.isLight) 0.9f else if (solid) 0.30f else 0.08f), style = Stroke(1f * px))
            }
        }
        FaceStyle.Frost -> {
            val rim = Brush.linearGradient(listOf(Color.White.copy(alpha = if (solid) 0.75f else 0.32f), Color.White.copy(alpha = 0.05f), c.primary.copy(alpha = 0.35f)), Offset.Zero, Offset(size.width, h))
            val body = if (solid) down(0f to lerp(color, Color.White, 0.18f), 1f to color) else down(0f to lerp(color, Color.White, 0.10f).copy(alpha = color.alpha * 0.75f), 1f to color.copy(alpha = color.alpha * 0.60f))
            painting { drawOutline(o, body); drawOutline(o, rim, style = Stroke(1.2f * px)) }
        }
        FaceStyle.Bezel -> painting { if (solid) drawOutline(o, color) else { drawOutline(o, c.bg); drawOutline(o, c.outline, style = Stroke(2f * px)) } }
        else -> painting { if (solid) drawRect(color) else { drawRect(color); crispFrame(c.outline, crispPx(2f)) } }
    }
}

/** Backgrounds of the signature themes, painted once into a picture like all the others. */
internal fun DrawScope.paintNewBackdrop(theme: HelmTheme, u: Float) {
    val c = theme.colors
    val w = size.width
    val h = size.height
    when (theme.backdrop) {
        // Diamond stitching in soft leather: each diamond is lit from above, each seam is a shadow with a thread in it.
        BackdropStyle.Quilt -> {
            val s = 92f * u
            var row = -1
            while (row * s / 2 < h + s) {
                val y = row * s / 2
                var x = if (row % 2 == 0) 0f else s / 2
                while (x < w + s) {
                    val d = Path().apply { moveTo(x, y - s / 2); lineTo(x + s / 2, y); lineTo(x, y + s / 2); lineTo(x - s / 2, y); close() }
                    drawPath(d, Brush.radialGradient(listOf(lerp(c.surface, c.surfaceHigh, 0.8f), lerp(c.bg, c.surface, 0.35f)), Offset(x, y - s * 0.12f), s * 0.52f))
                    drawPath(d, Color.Black.copy(alpha = 0.55f), style = Stroke(3f * u))
                    x += s
                }
                row++
            }
            drawRect(Brush.radialGradient(listOf(c.bg.copy(alpha = 0f), c.bg.copy(alpha = 0.75f)), Offset(w * 0.5f, h * 0.2f), max(w, h) * 0.8f))
        }
        BackdropStyle.Grid -> {
            val line = h * 0.60f
            drawRect(Brush.verticalGradient(listOf(c.bg, lerp(c.bg, c.secondary, 0.22f)), endY = line), size = Size(w, line))
            val sun = Offset(w * 0.5f, line - h * 0.02f)
            val r = h * 0.30f
            drawCircle(Brush.radialGradient(listOf(c.secondary.copy(alpha = 0.40f), Color.Transparent), sun, r * 2.1f), r * 2.1f, sun)
            drawCircle(Brush.verticalGradient(listOf(Color(0xFFFFD36B), c.secondary), sun.y - r, sun.y + r * 0.6f), r, sun)
            for (i in 0..5) drawRect(lerp(c.bg, c.secondary, 0.16f), Offset(sun.x - r * 1.05f, line - r * 0.62f + i * r * 0.13f), Size(r * 2.1f, (2f + i * 1.7f) * u))
            drawRect(c.bg, Offset(0f, line), Size(w, h - line))
            for (i in -14..14) drawLine(c.primary.copy(alpha = 0.40f), Offset(w / 2 + i * w * 0.045f, line), Offset(w / 2 + i * w * 0.24f, h), 1.6f * u)
            for (i in 1..9) { val k = i / 9f; drawLine(c.primary.copy(alpha = 0.18f + 0.35f * k), Offset(0f, line + (h - line) * k * k), Offset(w, line + (h - line) * k * k), 1.6f * u) }
            drawLine(c.primary, Offset(0f, line), Offset(w, line), 2.5f * u)
        }
        // Two lamps out of sight, one in each of the theme's colours.
        BackdropStyle.Bloom -> {
            val k = if (c.isLight) 0.20f else 0.30f
            drawRect(Brush.verticalGradient(listOf(lerp(c.bg, if (c.isLight) Color.White else c.surfaceHigh, 0.35f), c.bg)))
            drawRect(Brush.radialGradient(listOf(c.secondary.copy(alpha = k * 1.2f), Color.Transparent), Offset(w * 0.04f, h * 0.10f), w * 0.55f))
            drawRect(Brush.radialGradient(listOf(c.primary.copy(alpha = k * 0.75f), Color.Transparent), Offset(w * 0.98f, h * 0.95f), w * 0.50f))
            drawRect(Brush.radialGradient(listOf(lerp(c.secondary, c.primary, 0.5f).copy(alpha = k * 0.55f), Color.Transparent), Offset(w * 0.52f, h * 0.55f), w * 0.34f))
        }
        BackdropStyle.Speckle -> {
            drawRect(Brush.linearGradient(listOf(lerp(c.bg, Color.White, if (c.isLight) 0.4f else 0.10f), c.bg, lerp(c.bg, Color.Black, 0.16f)), Offset.Zero, Offset(w, h)))
            val s = 15f * u
            var y = s / 2
            while (y < h) { var x = s / 2; while (x < w) { drawCircle(c.text.copy(alpha = 0.03f + 0.13f * (y / h) * (x / w)), 1.4f * u, Offset(x, y)); x += s }; y += s }
        }
        // A dark hall with light on its floor.
        BackdropStyle.Stage -> {
            drawRect(Brush.verticalGradient(0f to lerp(c.bg, Color.Black, 0.25f), 0.62f to c.bg, 1f to lerp(c.bg, c.surfaceHigh, 0.55f)))
            drawRect(Brush.radialGradient(listOf(lerp(c.primary, c.secondary, 0.4f).copy(alpha = 0.22f), Color.Transparent), Offset(w * 0.5f, h * 1.05f), w * 0.55f))
            drawRect(Brush.radialGradient(listOf(c.text.copy(alpha = 0.05f), Color.Transparent), Offset(w * 0.5f, -h * 0.1f), w * 0.5f))
        }
        // Broad ribs that fan out from one corner, each lit along one edge.
        BackdropStyle.Fins -> {
            val o = Offset(-w * 0.10f, h * 1.55f)
            val step = 46f * u
            var r = h * 0.55f
            while (r < w * 1.6f) {
                drawCircle(lerp(c.bg, Color.Black, 0.40f), r, o, style = Stroke(step * 0.5f))
                drawCircle(lerp(c.bg, c.surfaceHigh, 0.75f), r - step * 0.42f, o, style = Stroke(step * 0.30f))
                drawCircle(lerp(c.surfaceHigh, c.text, 0.10f), r - step * 0.56f, o, style = Stroke(1.4f * u))
                r += step
            }
            drawRect(Brush.radialGradient(listOf(c.bg.copy(alpha = 0.05f), c.bg.copy(alpha = 0.80f)), Offset(w * 0.75f, h * 0.15f), max(w, h) * 0.75f))
        }
        // Sheets of thin cloth, one over the other.
        BackdropStyle.Silk -> {
            drawRect(Brush.linearGradient(listOf(lerp(c.bg, Color.White, if (c.isLight) 0.75f else 0.05f), c.bg), Offset.Zero, Offset(w, h)))
            for (i in 0..6) {
                val y = h * (0.02f + i * 0.13f)
                val p = Path().apply {
                    moveTo(0f, y + h * 0.10f)
                    cubicTo(w * 0.18f, y - h * (0.16f - i * 0.02f), w * 0.34f, y + h * 0.34f, w * 0.55f, y + h * 0.06f)
                    cubicTo(w * 0.72f, y - h * 0.16f, w * 0.86f, y + h * (0.30f + i * 0.02f), w, y - h * 0.02f)
                    lineTo(w, y + h * 0.30f); cubicTo(w * 0.80f, y + h * 0.52f, w * 0.62f, y + h * 0.10f, w * 0.42f, y + h * 0.36f); cubicTo(w * 0.26f, y + h * 0.54f, w * 0.12f, y + h * 0.18f, 0f, y + h * 0.34f); close()
                }
                val deep = lerp(c.secondary, c.bg, 0.35f)
                drawPath(p, Brush.linearGradient(listOf(deep.copy(alpha = 0.26f), Color.White.copy(alpha = if (c.isLight) 0.34f else 0.04f), deep.copy(alpha = 0.16f)), Offset(0f, y), Offset(w, y + h * 0.4f)))
                drawPath(p, Color.White.copy(alpha = if (c.isLight) 0.55f else 0.06f), style = Stroke(1.2f * u))
            }
        }
        BackdropStyle.Peaks -> {
            drawRect(Brush.verticalGradient(0f to lerp(c.bg, Color.White, if (c.isLight) 0.85f else 0.06f), 1f to c.bg))
            val rnd = kotlin.random.Random(9)
            for (i in 0..2) {
                val base = h * (0.80f + i * 0.08f)
                val p = Path().apply {
                    moveTo(0f, h); lineTo(0f, base)
                    var x = 0f
                    while (x < w) { val s = w * (0.05f + rnd.nextFloat() * 0.07f); val up = h * (0.05f + rnd.nextFloat() * 0.13f) * (1f - i * 0.22f); lineTo(x + s, base - up); lineTo(x + s * 1.35f, base - up * 0.72f); x += s * 2f; lineTo(x, base - h * 0.01f) }
                    lineTo(w, h); close()
                }
                drawPath(p, Brush.verticalGradient(listOf(lerp(c.bg, c.muted, 0.10f + i * 0.05f), lerp(c.bg, Color.White, if (c.isLight) 0.5f else 0f)), base - h * 0.18f, base + h * 0.12f))
            }
        }
        BackdropStyle.Paper -> {
            val rnd = kotlin.random.Random(11)
            repeat(900) {
                val p = Offset(rnd.nextFloat() * w, rnd.nextFloat() * h)
                drawLine(c.text.copy(alpha = 0.02f + 0.04f * rnd.nextFloat()), p, p + Offset((rnd.nextFloat() - 0.5f) * 14f * u, (rnd.nextFloat() - 0.5f) * 5f * u), 1f * u)
            }
            drawRect(Brush.radialGradient(listOf(Color.Transparent, c.muted.copy(alpha = 0.14f)), Offset(w / 2, h / 2), max(w, h) * 0.75f))
        }
        BackdropStyle.Wood -> {
            drawRect(Brush.horizontalGradient(listOf(lerp(c.bg, Color(0xFF7A4524), 0.45f), lerp(c.bg, Color(0xFF7A4524), 0.70f), lerp(c.bg, Color(0xFF7A4524), 0.40f))))
            val rnd = kotlin.random.Random(5)
            repeat(150) { i ->
                val y = h * i / 150f + rnd.nextFloat() * 4f * u
                val swing = (6f + rnd.nextFloat() * 16f) * u
                val shift = rnd.nextFloat() * 6f
                val line = Path().apply {
                    moveTo(0f, y)
                    var x = 0f
                    while (x < w) { x += 26f * u; lineTo(x, y + swing * sin(x / w * 5f + shift) * 0.4f) }
                }
                drawPath(line, Color.Black.copy(alpha = 0.07f + rnd.nextFloat() * 0.20f), style = Stroke((0.8f + rnd.nextFloat() * 2.4f) * u))
            }
            drawRect(Brush.verticalGradient(listOf(Color.White.copy(alpha = 0.05f), Color.Black.copy(alpha = 0.45f))))
        }
        else -> {
            val o = Offset(w * 0.5f, h * 1.02f)
            for (i in 1..7) drawCircle(c.primary.copy(alpha = 0.16f - i * 0.012f), h * 0.18f * i, o, style = Stroke(1.5f * u))
            for (i in 0..12) { val a = (180f + i * 15f) * PI.toFloat() / 180f; drawLine(c.primary.copy(alpha = 0.10f), o, o + Offset(cos(a) * w, sin(a) * w), 1.2f * u) }
        }
    }
}
