package com.helm.launcher.theme

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawOutline
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Fill
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import kotlin.math.PI
import kotlin.math.max
import kotlin.math.sin

/** Painted off the main thread into one bitmap, so on screen it costs a single textured rectangle. */
@Composable
fun Backdrop(theme: HelmTheme, wallpaper: String?, wallpaperDim: Float, sunElevation: Float, animate: Boolean, modifier: Modifier = Modifier) {
    val density = LocalDensity.current
    val context = LocalContext.current
    BoxWithConstraints(modifier.fillMaxSize()) {
        val w = constraints.maxWidth
        val h = constraints.maxHeight
        // Only the horizon depends on the sun; two-degree steps are invisible and avoid repainting.
        val sun = if (theme.backdrop == BackdropStyle.Horizon) (sunElevation / 2f).toInt() * 2f else 0f
        var current by remember { mutableStateOf<ImageBitmap?>(null) }
        var previous by remember { mutableStateOf<ImageBitmap?>(null) }
        val fade = remember { Animatable(1f) }
        LaunchedEffect(theme.colors, theme.backdrop, wallpaper, wallpaperDim, sun, w, h) {
            if (w == 0 || h == 0) return@LaunchedEffect
            val next = withContext(Dispatchers.Default) {
                val photo = wallpaper?.let { decodeCover(File(context.filesDir, it), w, h) }
                renderBackdrop(theme, density, IntSize(w, h), sun, photo, wallpaperDim)
            }
            previous = current
            current = next
            if (animate && previous != null) {
                fade.snapTo(0f)
                fade.animateTo(1f, tween(250))
            } else fade.snapTo(1f)
            previous = null
        }
        Spacer(Modifier.fillMaxSize().drawBehind {
            val now = current
            if (now == null) { drawRect(theme.colors.bg); return@drawBehind }
            previous?.let { drawImage(it) }
            drawImage(now, alpha = fade.value)
        })
    }
}

fun renderBackdrop(theme: HelmTheme, density: Density, size: IntSize, sun: Float, photo: Bitmap?, dim: Float): ImageBitmap {
    val out = ImageBitmap(size.width, size.height)
    val area = Size(size.width.toFloat(), size.height.toFloat())
    CanvasDrawScope().draw(density, LayoutDirection.Ltr, Canvas(out), area) {
        if (photo != null) {
            drawRect(theme.colors.bg)
            drawImage(photo.asImageBitmap())
            drawRect(theme.colors.bg.copy(alpha = dim))
        } else paintBackdrop(theme, sun)
    }
    return out
}

private fun decodeCover(file: File, w: Int, h: Int): Bitmap? = runCatching {
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeFile(file.path, bounds)
    var sample = 1
    while (bounds.outWidth / (sample * 2) >= w && bounds.outHeight / (sample * 2) >= h) sample *= 2
    val src = BitmapFactory.decodeFile(file.path, BitmapFactory.Options().apply { inSampleSize = sample }) ?: return null
    val k = max(w.toFloat() / src.width, h.toFloat() / src.height)
    val m = android.graphics.Matrix().apply { setScale(k, k); postTranslate((w - src.width * k) / 2f, (h - src.height * k) / 2f) }
    Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888).also { android.graphics.Canvas(it).drawBitmap(src, m, android.graphics.Paint(android.graphics.Paint.FILTER_BITMAP_FLAG)) }
}.getOrNull()

/** Resolution-independent, so theme previews use exactly the same painting as the real screen. */
fun DrawScope.paintBackdrop(theme: HelmTheme, sun: Float) {
    val c = theme.colors
    val w = size.width
    val h = size.height
    val u = minOf(w, h) / 600f
    drawRect(c.bg)
    when (theme.backdrop) {
        BackdropStyle.Flat -> Unit
        BackdropStyle.Hairlines -> {
            drawRect(Brush.verticalGradient(listOf(c.surface.copy(alpha = 0.55f), Color.Transparent), endY = h * 0.7f))
            val step = 32f * u
            var x = step / 2
            var i = 0
            while (x < w) {
                val strong = i % 8 == 0
                drawLine(c.outline.copy(alpha = if (strong) 0.30f else 0.12f), Offset(x, 0f), Offset(x, h), max(1f, u))
                x += step; i++
            }
        }
        BackdropStyle.Vignette -> {
            drawRect(Brush.radialGradient(listOf(lerp(c.surfaceHigh, c.primary, 0.22f), c.surface, c.bg), Offset(w * 0.3f, h * 0.5f), max(w, h) * 0.75f))
        }
        BackdropStyle.Paper -> {
            val shade = if (c.isLight) 0.05f else 0.35f
            for (i in 0..3) {
                val top = h * (0.18f + i * 0.21f)
                val sheet = Path().apply {
                    moveTo(0f, top + h * 0.10f)
                    cubicTo(w * 0.28f, top - h * 0.10f, w * 0.55f, top + h * 0.20f, w, top - h * 0.02f * (i + 1))
                    lineTo(w, h); lineTo(0f, h); close()
                }
                translate(0f, -5f * u) { drawPath(sheet, Color.Black.copy(alpha = shade * 0.5f)) }
                translate(0f, -2f * u) { drawPath(sheet, Color.Black.copy(alpha = shade)) }
                drawPath(sheet, lerp(c.bg, c.surfaceHigh, 0.22f * (i + 1)))
            }
        }
        BackdropStyle.Waves -> {
            for (i in 0..3) {
                val base = h * (0.56f + i * 0.12f)
                val amp = h * (0.06f - i * 0.008f)
                val wave = Path().apply {
                    moveTo(0f, h)
                    var x = 0f
                    while (x <= w + 8f) {
                        lineTo(x, base + amp * sin((x / w) * 2f * PI.toFloat() * (1.1f + i * 0.35f) + i * 1.7f))
                        x += 8f
                    }
                    lineTo(w, h); close()
                }
                drawPath(wave, lerp(c.bg, c.primary, 0.05f + i * 0.045f))
            }
        }
        BackdropStyle.Stripe -> {
            fun band(from: Float, to: Float, color: Color) = drawPath(Path().apply {
                moveTo(w * from + h * 0.42f, 0f); lineTo(w * to + h * 0.42f, 0f); lineTo(w * to - h * 0.42f, h); lineTo(w * from - h * 0.42f, h); close()
            }, color)
            band(0.40f, 0.56f, lerp(c.bg, c.primary, 0.16f))
            band(0.575f, 0.60f, lerp(c.bg, c.primary, 0.42f))
            band(0.615f, 0.625f, lerp(c.bg, c.primary, 0.42f))
        }
        BackdropStyle.Mesh -> {
            fun glow(color: Color, x: Float, y: Float, r: Float, a: Float) =
                drawRect(Brush.radialGradient(listOf(color.copy(alpha = a), color.copy(alpha = a * 0.35f), Color.Transparent), Offset(w * x, h * y), max(w, h) * r))
            glow(c.secondary, 0.12f, 0.05f, 0.62f, 0.42f)
            glow(c.primary, 0.85f, 0.20f, 0.55f, 0.34f)
            glow(lerp(c.primary, c.secondary, 0.5f), 0.55f, 1.05f, 0.60f, 0.30f)
        }
        BackdropStyle.Grid -> {
            val step = 20f * u
            fun lines(length: Float, across: Boolean) {
                var p = 0f
                var i = 0
                while (p <= length) {
                    val col = c.outline.copy(alpha = if (i % 5 == 0) 0.34f else 0.13f)
                    if (across) drawLine(col, Offset(p, 0f), Offset(p, h), max(1f, u)) else drawLine(col, Offset(0f, p), Offset(w, p), max(1f, u))
                    p += step; i++
                }
            }
            lines(w, true); lines(h, false)
        }
        BackdropStyle.Split -> {
            drawRect(Brush.verticalGradient(listOf(lerp(c.bg, c.primary, 0.10f), lerp(c.bg, c.primary, 0.20f)), endY = h * 0.58f), size = Size(w, h * 0.58f))
            drawLine(c.secondary.copy(alpha = 0.55f), Offset(0f, h * 0.58f), Offset(w, h * 0.58f), max(1f, 1.5f * u))
        }
        BackdropStyle.Horizon -> paintHorizon(sun, u)
    }
}

private class Sky(val at: Float, val top: Long, val mid: Long, val low: Long, val hill: Long)

/** Colours are held dark enough at every hour that the theme's text stays readable on its glass tiles. */
private val skies = listOf(
    Sky(-18f, 0xFF050914, 0xFF0A1224, 0xFF141F38, 0xFF070C18),
    Sky(-8f, 0xFF0B1330, 0xFF27305C, 0xFF6B4A6E, 0xFF0C1226),
    Sky(-1f, 0xFF1B2A55, 0xFF7A4E77, 0xFFE58A5C, 0xFF1A1830),
    Sky(6f, 0xFF2B4F86, 0xFF7F93B5, 0xFFF0BE8E, 0xFF22304A),
    Sky(25f, 0xFF1F5C9E, 0xFF4C8AC4, 0xFFA9CDE6, 0xFF1F4256),
    Sky(90f, 0xFF1A5BA6, 0xFF4389CC, 0xFF9CC9EA, 0xFF1D475A),
)

private fun DrawScope.paintHorizon(sun: Float, u: Float) {
    val s = sun.coerceIn(-18f, 90f)
    val hi = skies.indexOfFirst { it.at >= s }.coerceAtLeast(1)
    val a = skies[hi - 1]
    val b = skies[hi]
    val k = ((s - a.at) / (b.at - a.at)).coerceIn(0f, 1f)
    fun mix(pick: (Sky) -> Long) = lerp(Color(pick(a)), Color(pick(b)), k)
    val w = size.width
    val h = size.height
    val line = h * 0.74f
    drawRect(Brush.verticalGradient(0f to mix(Sky::top), 0.62f to mix(Sky::mid), 1f to mix(Sky::low), endY = line))

    val night = ((-s - 4f) / 10f).coerceIn(0f, 1f)
    if (night > 0f) {
        val rnd = kotlin.random.Random(7)
        repeat(110) {
            val y = rnd.nextFloat() * line * 0.85f
            drawCircle(Color.White.copy(alpha = night * (0.15f + rnd.nextFloat() * 0.55f)), (0.5f + rnd.nextFloat()) * u, Offset(rnd.nextFloat() * w, y))
        }
    }
    if (s > -5f) {
        val center = Offset(w * 0.72f, line - (s + 1f).coerceAtMost(45f) / 45f * line * 0.72f)
        val glow = if (s < 10f) Color(0xFFFFB27A) else Color(0xFFFFF1D0)
        drawCircle(Brush.radialGradient(listOf(glow.copy(alpha = 0.55f), Color.Transparent), center, h * 0.55f), h * 0.55f, center)
        drawCircle(glow, h * 0.035f, center)
    }
    val hill = mix(Sky::hill)
    val haze = mix(Sky::low)
    for (i in 0..3) {
        val base = line - h * (0.10f - i * 0.075f)
        val amp = h * (0.055f - i * 0.006f)
        val ridge = Path().apply {
            moveTo(0f, h)
            var x = 0f
            while (x <= w + 6f) {
                val t = x / w * 2f * PI.toFloat()
                lineTo(x, base - amp * (sin(t * (1.3f + i * 0.4f) + i * 2.1f) + 0.45f * sin(t * (3.1f + i) + i)))
                x += 6f
            }
            lineTo(w, h); close()
        }
        drawPath(ridge, lerp(hill, haze, 0.42f - i * 0.14f))
    }
}

/** Tile body. Kept to one or two fills per tile: overdraw is what makes cheap head units stutter. */
fun Modifier.tileBody(theme: HelmTheme, highlighted: Boolean = false): Modifier = drawWithCache {
    val c = theme.colors
    val outline = theme.shape.createOutline(size, layoutDirection, this)
    val a = theme.tileOpacity
    val px = density
    val raised = if (theme.tile != TileStyle.Raised) null else {
        val hi = if (c.isLight) Color.White else lerp(c.surface, c.surfaceHigh, 0.85f)
        Brush.verticalGradient(listOf(hi.copy(alpha = a), c.surface.copy(alpha = a)))
    }
    onDrawBehind {
        when (theme.tile) {
            TileStyle.Bare -> Unit
            TileStyle.Filled -> drawOutlineCompat(outline, c.surface.copy(alpha = a))
            TileStyle.Outline -> {
                drawOutlineCompat(outline, c.surface.copy(alpha = 0.92f * a))
                drawOutlineCompat(outline, c.outline, Stroke(2f * px))
            }
            TileStyle.Glass -> {
                drawOutlineCompat(outline, c.surface.copy(alpha = 0.86f * a))
                drawOutlineCompat(outline, c.text.copy(alpha = 0.14f), Stroke(px))
            }
            TileStyle.Raised -> {
                drawOutlineCompat(outline, raised!!)
                drawOutlineCompat(outline, c.outline.copy(alpha = if (c.isLight) 0.30f else 0.40f), Stroke(px))
            }
        }
        if (theme.corner == CornerStyle.Slant && theme.tile != TileStyle.Bare) drawRect(c.primary, size = Size(4f * px, size.height))
        if (highlighted) drawOutlineCompat(outline, c.primary, Stroke(3f * px))
    }
}

private fun DrawScope.drawOutlineCompat(o: Outline, color: Color, stroke: Stroke? = null) =
    drawOutline(o, color, style = stroke ?: Fill)

private fun DrawScope.drawOutlineCompat(o: Outline, brush: Brush) =
    drawOutline(o, brush)
