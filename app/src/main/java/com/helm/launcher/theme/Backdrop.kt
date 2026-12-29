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
import androidx.compose.ui.draw.CacheDrawScope
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawOutline
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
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
        BackdropStyle.Studio -> {
            // One soft lamp above the windscreen: enough to give the panels something to sit in.
            val lamp = if (c.isLight) Color.White else lerp(c.surfaceHigh, c.text, 0.10f)
            drawRect(Brush.radialGradient(listOf(lamp.copy(alpha = if (c.isLight) 0.95f else 0.62f), lamp.copy(alpha = 0f)), Offset(w * 0.62f, -h * 0.25f), max(w, h) * 0.85f))
            drawRect(Brush.verticalGradient(listOf(Color.Transparent, Color.Black.copy(alpha = if (c.isLight) 0.05f else 0.35f)), startY = h * 0.45f))
        }
        BackdropStyle.Vignette -> {
            drawRect(Brush.radialGradient(listOf(lerp(c.surfaceHigh, c.primary, 0.13f), c.surface, c.bg), Offset(w * 0.42f, h * 0.30f), max(w, h) * 0.72f))
            drawRect(Brush.verticalGradient(listOf(Color.Transparent, Color.Black.copy(alpha = if (c.isLight) 0.06f else 0.35f)), startY = h * 0.5f))
        }
        BackdropStyle.Carbon -> {
            weave(c.surfaceHigh, 9f * u, 0.55f)
            drawRect(Brush.radialGradient(listOf(c.bg.copy(alpha = 0f), c.bg.copy(alpha = 0.92f)), Offset(w * 0.55f, h * 0.15f), max(w, h) * 0.75f))
        }
        BackdropStyle.Mesh -> {
            fun glow(color: Color, x: Float, y: Float, r: Float, a: Float) =
                drawRect(Brush.radialGradient(listOf(color.copy(alpha = a), color.copy(alpha = a * 0.35f), color.copy(alpha = 0f)), Offset(w * x, h * y), max(w, h) * r))
            glow(c.secondary, 0.20f, -0.05f, 0.60f, 0.40f)
            glow(c.primary, 0.80f, 0.05f, 0.50f, 0.26f)
            glow(lerp(c.primary, c.secondary, 0.6f), 0.60f, 1.10f, 0.55f, 0.24f)
        }
        BackdropStyle.Dunes -> {
            drawRect(Brush.verticalGradient(listOf(lerp(c.bg, Color.White, if (c.isLight) 0.55f else 0.04f), c.bg), endY = h * 0.6f))
            for (i in 0..3) {
                val top = h * (0.38f + i * 0.17f)
                val ridge = Path().apply {
                    moveTo(0f, top + h * 0.09f)
                    cubicTo(w * (0.22f + i * 0.05f), top - h * 0.14f, w * (0.50f + i * 0.04f), top + h * 0.20f, w, top - h * 0.03f * (i + 1))
                    lineTo(w, h); lineTo(0f, h); close()
                }
                val near = lerp(c.bg, c.primary, 0.05f + i * 0.035f)
                drawPath(ridge, Brush.verticalGradient(listOf(lerp(near, Color.White, if (c.isLight) 0.40f else 0.05f), near), startY = top - h * 0.05f, endY = top + h * 0.28f))
            }
        }
        BackdropStyle.Horizon -> paintHorizon(sun, u)
        else -> paintNewBackdrop(theme, u)
    }
}

/** Two-by-two twill, the pattern everyone recognises as carbon fibre. */
fun DrawScope.weave(tone: Color, cell: Float, strength: Float) {
    val light = tone.copy(alpha = strength)
    val dark = Color.Black.copy(alpha = strength * 0.7f)
    var row = 0
    var y = 0f
    while (y < size.height) {
        var x = -cell * 4 + (row % 4) * cell
        while (x < size.width) {
            drawRect(Brush.horizontalGradient(listOf(dark, light, dark), startX = x, endX = x + cell * 2), Offset(x, y), Size(cell * 2 - 1f, cell - 1f))
            x += cell * 4
        }
        y += cell; row++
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

/**
 * Panel body: a soft shadow, a gradient that catches light from above, and a hairline edge that is bright on top
 * and fades out below. The shadow is the platform's own, so it costs nothing extra on a weak GPU.
 */
@Composable
fun Modifier.tileBody(theme: HelmTheme, highlighted: Boolean = false, lift: Float = 1f, live: Boolean = false): Modifier {
    val deep = when (theme.tile) {
        TileStyle.Bare, TileStyle.Neon, TileStyle.Paper, TileStyle.Bracket, TileStyle.Block, TileStyle.Framed, TileStyle.Plate, TileStyle.Aura, TileStyle.Speckle, TileStyle.Hairline, TileStyle.Contour -> 0f
        // Seen through, a shadow would show as a grey edge inside the panel.
        TileStyle.Frost -> if (theme.colors.isLight) 6f else 0f
        TileStyle.Soft -> 10f
        else -> 14f
    } * lift
    val lifted = if (theme.light || deep <= 0f || theme.tileOpacity < 0.95f) this
    else shadow(deep.dp, theme.shape, clip = false, ambientColor = Color.Black.copy(alpha = 0.5f), spotColor = Color.Black.copy(alpha = if (theme.colors.isLight) 0.35f else 0.9f))
    // A panel with the moving map in it changes all the time, so keeping it would only be one more copy.
    return (if (live) lifted else lifted.kept(if (theme.tile == TileStyle.Neon) 8.dp else 4.dp)).then(Modifier.tileFace(theme, highlighted))
}

private fun Modifier.tileFace(theme: HelmTheme, highlighted: Boolean): Modifier = drawWithCache {
    val what = if (theme.light && theme.tile !in quiet) flatTile(theme, highlighted) else if (theme.tile > TileStyle.Bare) newTile(theme, highlighted) else oldTile(theme, highlighted)
    onDrawBehind(what)
}

/** Materials that are flat already. */
private val quiet = setOf(TileStyle.Bare, TileStyle.Paper, TileStyle.Bracket, TileStyle.Block, TileStyle.Framed)

private fun CacheDrawScope.flatTile(theme: HelmTheme, highlighted: Boolean): DrawScope.() -> Unit {
    val c = theme.colors
    val o = theme.shape.createOutline(size, layoutDirection, this)
    return painting { drawOutline(o, c.surface); drawOutline(o, if (highlighted) c.primary else c.outline.copy(alpha = 0.7f), style = Stroke((if (highlighted) 3f else 1.25f) * density)) }
}

private fun CacheDrawScope.oldTile(theme: HelmTheme, highlighted: Boolean): DrawScope.() -> Unit {
    val c = theme.colors
    val o = theme.shape.createOutline(size, layoutDirection, this)
    val a = theme.tileOpacity
    val px = density
    val h = size.height
    fun down(top: Color, bottom: Color, end: Float = h) = Brush.verticalGradient(listOf(top, bottom), endY = end.coerceAtLeast(1f))
    val white = Color.White
    val body: Brush
    val sheen: Brush?
    val edge: Brush
    when (theme.tile) {
        TileStyle.Glass -> {
            body = down(lerp(c.surface, c.surfaceHigh, 0.75f).copy(alpha = 0.985f * a), lerp(c.surface, c.bg, 0.35f).copy(alpha = 0.99f * a))
            sheen = Brush.radialGradient(listOf(white.copy(alpha = 0.075f), white.copy(alpha = 0f)), Offset(size.width * 0.25f, 0f), max(size.width, h) * 0.75f)
            edge = down(white.copy(alpha = 0.26f), white.copy(alpha = 0.05f))
        }
        TileStyle.Soft -> {
            body = down(c.surface.copy(alpha = a), lerp(c.surface, c.surfaceHigh, 0.75f).copy(alpha = a))
            sheen = null
            edge = down(white, c.outline.copy(alpha = 0.45f))
        }
        TileStyle.Leather -> {
            body = down(lerp(c.surface, c.surfaceHigh, 0.55f).copy(alpha = a), lerp(c.surface, c.bg, 0.45f).copy(alpha = a))
            sheen = Brush.radialGradient(listOf(c.primary.copy(alpha = 0.07f), c.primary.copy(alpha = 0f)), Offset(size.width / 2, 0f), max(size.width, h) * 0.7f)
            edge = down(c.primary.copy(alpha = 0.62f), c.primary.copy(alpha = 0.14f))
        }
        TileStyle.Carbon -> {
            body = down(lerp(c.surface, c.surfaceHigh, 0.45f).copy(alpha = a), lerp(c.surface, c.bg, 0.6f).copy(alpha = a))
            sheen = down(white.copy(alpha = 0.05f), white.copy(alpha = 0f), h * 0.45f)
            edge = down(white.copy(alpha = 0.24f), white.copy(alpha = 0.05f))
        }
        TileStyle.Metal -> {
            body = Brush.linearGradient(
                0f to lerp(c.surfaceHigh, white, 0.05f).copy(alpha = a), 0.35f to c.surface.copy(alpha = a), 0.62f to lerp(c.surface, c.surfaceHigh, 0.45f).copy(alpha = a), 1f to lerp(c.surface, c.bg, 0.35f).copy(alpha = a),
                start = Offset.Zero, end = Offset(size.width, h),
            )
            sheen = null
            edge = down(white.copy(alpha = 0.34f), Color.Black.copy(alpha = 0.55f))
        }
        else -> {
            body = down(c.bg.copy(alpha = 0.985f * a), c.bg.copy(alpha = 0.985f * a))
            sheen = null
            edge = down(c.outline.copy(alpha = 0.55f), c.outline.copy(alpha = 0.20f))
        }
    }
    val rim = Stroke(1.25f * px)
    return painting {
        drawOutline(o, body)
        if (sheen != null) drawOutline(o, sheen)
        drawOutline(o, edge, style = rim)
        if (theme.tile == TileStyle.Carbon) drawRect(c.primary, Offset(0f, h * 0.10f), Size(3.5f * px, minOf(h * 0.22f, 64f * px)))
        if (highlighted) drawOutline(o, c.primary, style = Stroke(3f * px))
    }
}
