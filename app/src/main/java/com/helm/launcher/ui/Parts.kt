package com.helm.launcher.ui

import androidx.compose.runtime.snapshotFlow
import kotlinx.coroutines.flow.collectLatest
import android.graphics.Bitmap
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.helm.launcher.system.NowPlaying
import com.helm.launcher.theme.ArtStyle
import com.helm.launcher.theme.BarStyle
import com.helm.launcher.theme.EnterStyle
import com.helm.launcher.theme.FaceStyle
import com.helm.launcher.theme.HelmTheme
import com.helm.launcher.theme.LocalHelm
import com.helm.launcher.theme.LocalMotion
import com.helm.launcher.theme.crispFrame
import com.helm.launcher.theme.crispPx
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

/** A level along the middle of the area, in the theme's own way. [knob] is for the ones a finger can move. */
fun DrawScope.level(t: HelmTheme, at: Float, thick: Float, knob: Boolean, color: Color = t.colors.primary) {
    val c = t.colors
    val f = at.coerceIn(0f, 1f)
    val y = size.height / 2
    val w = size.width
    when (t.look.bar) {
        BarStyle.Round -> {
            drawLine(c.text.copy(alpha = 0.20f), Offset(thick / 2, y), Offset(w - thick / 2, y), thick, StrokeCap.Round)
            val x = (w - thick) * f
            if (x > 0f) drawLine(color, Offset(thick / 2, y), Offset(thick / 2 + x, y), thick, StrokeCap.Round)
            if (knob) drawCircle(c.text, thick * 1.05f, Offset(thick / 2 + x, y))
        }
        // Gas in a tube: a white core, a coloured glow, and the rest of the glass dark.
        BarStyle.Tube -> {
            val k = thick * 0.6f
            drawLine(c.secondary.copy(alpha = 0.35f), Offset(k, y), Offset(w - k, y), k, StrokeCap.Round)
            val x = k + (w - 2 * k) * f
            for ((s, a) in listOf(3.6f to 0.10f, 2.2f to 0.22f, 1f to 1f)) drawLine(color.copy(alpha = a), Offset(k, y), Offset(x, y), k * s, StrokeCap.Round)
            drawLine(Color.White.copy(alpha = 0.9f), Offset(k, y), Offset(x, y), k * 0.35f, StrokeCap.Round)
            if (knob) { drawCircle(color.copy(alpha = 0.30f), thick * 1.9f, Offset(x, y)); drawCircle(Color.White, thick * 0.75f, Offset(x, y)) }
        }
        // A ruled line with a mark on it.
        BarStyle.Hairline -> {
            val fine = 1.5f * density
            drawRect(c.text, Offset(0f, y - fine / 2), Size(w, fine))
            drawRect(color, Offset(0f, y - fine * 1.5f), Size(w * f, fine * 3f))
            val r = if (knob) thick * 1.5f else thick * 0.9f
            drawRect(color, Offset((w - fine * 2) * f, y - r), Size(fine * 2, r * 2))
        }
        // A fader: a cut in the metal, and a cap with a line on it.
        BarStyle.Slot -> {
            val s = thick * 0.8f
            drawRoundRect(Color.Black.copy(alpha = 0.6f), Offset(0f, y - s / 2), Size(w, s), CornerRadius(s / 2))
            drawRoundRect(color, Offset(0f, y - s * 0.28f), Size(w * f, s * 0.56f), CornerRadius(s / 2))
            if (knob) {
                val kw = thick * 2.4f; val kh = thick * 3f
                val x = ((w - kw) * f)
                drawRoundRect(Color.Black.copy(alpha = 0.45f), Offset(x, y - kh / 2 + 2 * density), Size(kw, kh), CornerRadius(thick * 0.35f))
                drawRoundRect(Brush.horizontalGradient(listOf(lerp(c.muted, Color.White, 0.55f), c.muted, lerp(c.muted, Color.White, 0.35f)), x, x + kw), Offset(x, y - kh / 2), Size(kw, kh), CornerRadius(thick * 0.35f))
                drawRect(Color.Black.copy(alpha = 0.75f), Offset(x + kw / 2 - density, y - kh * 0.36f), Size(2 * density, kh * 0.72f))
            }
        }
        // Colour that runs from one tone to the other, with a pearl at its end.
        BarStyle.Pearl -> {
            val k = thick * 0.9f
            val x = k / 2 + (w - k) * f
            drawLine(c.text.copy(alpha = if (c.isLight) 0.14f else 0.18f), Offset(k / 2, y), Offset(w - k / 2, y), k, StrokeCap.Round)
            val from = if (c.isLight) lerp(c.secondary, color, 0.35f) else c.secondary
            if (f > 0f) drawLine(Brush.horizontalGradient(listOf(from, color), 0f, x.coerceAtLeast(1f)), Offset(k / 2, y), Offset(x, y), k, StrokeCap.Round)
            if (knob) { drawCircle(color.copy(alpha = 0.28f), thick * 1.7f, Offset(x, y)); drawCircle(Color.White, thick * 1.05f, Offset(x, y)); drawCircle(color, thick * 0.45f, Offset(x, y)) }
        }
        // Steps on whole pixels.
        BarStyle.Cells -> {
            val gap = crispPx(2f)
            val n = ((w + gap) / (crispPx(8f) + gap)).toInt().coerceIn(1, 64)
            val cell = ((w + gap) / n - gap).toInt().coerceAtLeast(1)
            val h = if (knob) (thick * 1.8f).roundToInt() else thick.roundToInt().coerceAtLeast(3)
            val top = (y - h / 2f).roundToInt().toFloat()
            val lit = (f * n).roundToInt()
            for (i in 0 until n) drawRect(if (i < lit) color else lerp(c.surfaceHigh, c.outline, 0.55f), Offset(i * (cell + gap), top), Size(cell.toFloat(), h.toFloat()))
        }
    }
}

/** On and off, told by place as well as by colour. */
fun DrawScope.switch(t: HelmTheme, on: Boolean) {
    val c = t.colors
    val w = size.width
    val h = size.height
    when (t.look.bar) {
        BarStyle.Hairline, BarStyle.Cells -> {
            val b = crispPx(2f)
            drawRect(if (on) c.primary else c.surfaceHigh)
            crispFrame(if (on) c.primary else c.outline, b)
            val s = (h - 4 * b).roundToInt().toFloat()
            drawRect(if (on) c.onPrimary else c.muted, Offset(if (on) w - s - 2 * b else 2 * b, 2 * b), Size(s, s))
        }
        BarStyle.Slot -> {
            // A rocker: one half pressed in, with a lamp on the other.
            val r = CornerRadius(h * 0.16f)
            drawRoundRect(Color.Black.copy(alpha = 0.7f), cornerRadius = r)
            val x = if (on) w * 0.46f else w * 0.04f
            drawRoundRect(Brush.verticalGradient(listOf(lerp(c.surfaceHigh, Color.White, 0.35f), c.surfaceHigh)), Offset(x, h * 0.08f), Size(w * 0.50f, h * 0.84f), r)
            drawCircle(if (on) c.primary else c.outline, h * 0.13f, Offset(if (on) w * 0.24f else w * 0.76f, h / 2))
            if (on) drawCircle(c.primary.copy(alpha = 0.28f), h * 0.26f, Offset(w * 0.24f, h / 2))
        }
        BarStyle.Pearl -> {
            val r = h / 2
            if (on) drawRoundRect(Brush.horizontalGradient(listOf(lerp(c.primary, c.secondary, if (c.isLight) 0.2f else 0.6f), c.primary)), cornerRadius = CornerRadius(r)) else drawRoundRect(c.surfaceHigh, cornerRadius = CornerRadius(r))
            drawRoundRect(if (on) Color.White.copy(alpha = 0.25f) else c.outline, cornerRadius = CornerRadius(r), style = Stroke(1.5f * density))
            drawCircle(Color.Black.copy(alpha = 0.22f), r * 0.74f, Offset(if (on) w - r else r, r + 2 * density))
            drawCircle(if (on || c.isLight) Color.White else c.muted, r * 0.72f, Offset(if (on) w - r else r, r))
        }
        else -> {
            val r = h / 2
            val col = if (on) c.primary else c.outline
            if (on) drawRoundRect(col.copy(alpha = 0.25f), cornerRadius = CornerRadius(r), style = Stroke(8 * density))
            drawRoundRect(col, cornerRadius = CornerRadius(r), style = Stroke(2.5f * density))
            drawCircle(if (on) c.primary else c.muted, r * 0.60f, Offset(if (on) w - r else r, r))
        }
    }
}

/** Turns a cover into what this theme can print or light up. Null leaves it alone. */
fun HelmTheme.artFilter(): ColorFilter? = when (look.art) {
    ArtStyle.Print -> ColorFilter.colorMatrix(ColorMatrix().apply { setToSaturation(0f) })
    // Every shade between the darkest and the lightest ink the display has.
    ArtStyle.Mono, ArtStyle.Pixel -> {
        val dark = if (colors.isLight) colors.text else colors.bg
        val light = if (colors.isLight) colors.surface else colors.text
        fun row(a: Float, b: Float) = floatArrayOf(0.30f * (b - a), 0.59f * (b - a), 0.11f * (b - a), 0f, a * 255f)
        ColorFilter.colorMatrix(ColorMatrix(row(dark.red, light.red) + row(dark.green, light.green) + row(dark.blue, light.blue) + floatArrayOf(0f, 0f, 0f, 1f, 0f)))
    }
    else -> null
}

/** Album covers for themes that do more than frame them. */
@Composable
fun ThemedArt(now: NowPlaying, size: Dp, modifier: Modifier, lift: Dp) {
    val t = LocalHelm.current
    when (t.look.art) {
        ArtStyle.Disc -> Disc(now, size, modifier, lift)
        ArtStyle.Tape -> if (size > 140.dp) Cassette(now, size, modifier) else PlainArt(now, size, modifier)
        ArtStyle.Lift -> Lifted(now, size, modifier)
        ArtStyle.Fan -> Fanned(now, size, modifier)
        else -> PlainArt(now, size, modifier)
    }
}

/** The cover floats on its own colours. */
@Composable
private fun Lifted(now: NowPlaying, size: Dp, modifier: Modifier) {
    val c = LocalHelm.current.colors
    Box(modifier.size(size)) {
        val glow = now.glow
        if (size > 60.dp) Spacer(Modifier.fillMaxSize().drawBehind {
            val s = this.size
            // Drawn a little larger than the cover and see-through, in rings, so nothing has to be blurred while the screen is drawn.
            for ((k, a) in listOf(1.13f to 0.10f, 1.09f to 0.14f, 1.05f to 0.20f)) {
                val e = s.width * k
                val at = Offset((s.width - e) / 2, (s.height - e) / 2 + s.height * 0.045f)
                val r = CornerRadius(e * 0.10f)
                drawRoundRect(if (glow != null) lerp(c.primary, Color.Black, if (c.isLight) 0.1f else 0f) else c.primary, at, Size(e, e), r, alpha = a)
            }
        })
        PlainArt(now, size, Modifier)
    }
}

/** Two more records behind the one that plays. */
@Composable
private fun Fanned(now: NowPlaying, size: Dp, modifier: Modifier) {
    val c = LocalHelm.current.colors
    if (size < 90.dp) return PlainArt(now, size, modifier)
    Box(modifier.size(size), Alignment.Center) {
        for ((k, dx) in listOf(0.62f to 0.19f, 0.74f to 0.10f)) for (s in listOf(-1f, 1f)) {
            Box(Modifier.size(size * k).graphicsLayer { translationX = s * dx * size.toPx() }.clip(LocalHelm.current.smallShape).background(lerp(c.surfaceHigh, c.primary, if (k < 0.7f) 0.16f else 0.32f))) {
                val g = now.glow
                if (g != null) Image(g, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop, alpha = if (k < 0.7f) 0.30f else 0.55f)
            }
        }
        PlainArt(now, size * 0.86f, Modifier.shadow(10.dp, LocalHelm.current.shape))
    }
}

@Composable
private fun PlainArt(now: NowPlaying, size: Dp, modifier: Modifier) {
    val t = LocalHelm.current
    val c = t.colors
    val shape = if (size > 140.dp) t.shape else t.smallShape
    val filter = remember(t) { t.artFilter() }
    Box(modifier.size(size).clip(shape).background(c.surfaceHigh), Alignment.Center) {
        val art = now.art
        if (art == null) HelmIcon(Icon.Music, c.primary, size * 0.40f)
        else if (t.look.art == ArtStyle.Pixel) {
            val small = remember(art, size) { coarse(art, if (size > 140.dp) 48 else 24) }
            Spacer(Modifier.fillMaxSize().drawBehind { drawImage(small, dstSize = IntSize(this.size.width.roundToInt(), this.size.height.roundToInt()), colorFilter = filter, filterQuality = FilterQuality.None) })
        } else Image(art, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop, colorFilter = filter)
        if (t.look.art == ArtStyle.Print || t.look.crisp) Spacer(Modifier.fillMaxSize().drawBehind { crispFrame(c.text, crispPx(2f)) })
    }
}

private fun coarse(art: ImageBitmap, n: Int): ImageBitmap = runCatching { Bitmap.createScaledBitmap(art.asAndroidBitmap(), n, n, true).asImageBitmap() }.getOrDefault(art)

/** Turns only while music plays, and only if the driver has not asked for less movement. */
@Composable
private fun turning(on: Boolean, ms: Int): State<Float> =
    if (on && LocalMotion.current) rememberInfiniteTransition(label = "turn").animateFloat(0f, 360f, infiniteRepeatable(tween(ms, easing = LinearEasing)), label = "turn")
    else remember { mutableFloatStateOf(0f) }

@Composable
private fun Disc(now: NowPlaying, size: Dp, modifier: Modifier, lift: Dp) {
    val c = LocalHelm.current.colors
    val turn = turning(now.playing && size > 140.dp, 9000)
    Box(modifier.size(size).shadow(lift, CircleShape).clip(CircleShape).background(Color(0xFF07080B)), Alignment.Center) {
        val art = now.art
        Box(Modifier.size(size * 0.64f).graphicsLayer { rotationZ = turn.value }.clip(CircleShape).background(c.surfaceHigh), Alignment.Center) {
            if (art != null) Image(art, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop) else HelmIcon(Icon.Music, c.primary, size * 0.26f)
        }
        // The light stays where it is while the record turns under it.
        Spacer(Modifier.fillMaxSize().drawWithCache {
            val o = Offset(this.size.width / 2, this.size.height / 2)
            val r = this.size.minDimension / 2
            val shine = Brush.sweepGradient(
                0f to Color.Transparent, 0.10f to Color.White.copy(alpha = 0.20f), 0.20f to Color.Transparent, 0.50f to Color.Transparent, 0.60f to Color.White.copy(alpha = 0.16f), 0.70f to Color.Transparent, 1f to Color.Transparent, center = o,
            )
            onDrawBehind {
                for (i in 0..9) drawCircle(Color.White.copy(alpha = if (i % 3 == 0) 0.10f else 0.05f), r * (0.67f + i * 0.032f), o, style = Stroke(1f * density))
                drawCircle(shine, r * 0.82f, o, style = Stroke(r * 0.34f))
                drawCircle(lerp(c.primary, Color.Black, 0.2f), r * 0.985f, o, style = Stroke(r * 0.025f))
                drawCircle(lerp(c.primary, Color.Black, 0.2f), r * 0.65f, o, style = Stroke(2f * density))
                drawCircle(Color(0xFF07080B), r * 0.055f, o); drawCircle(c.primary, r * 0.055f, o, style = Stroke(1.5f * density))
            }
        })
    }
}

/** A tape with the cover on its label. The reels show how much of the song is left on each side. */
@Composable
private fun Cassette(now: NowPlaying, size: Dp, modifier: Modifier) {
    val c = LocalHelm.current.colors
    val turn = turning(now.playing, 3600)
    val tick = rememberTick(now)
    Box(modifier.size(size), Alignment.TopCenter) {
        Spacer(Modifier.fillMaxSize().drawBehind {
            val w = this.size.width
            val h = this.size.height
            val r = CornerRadius(w * 0.045f)
            drawRoundRect(Color.Black.copy(alpha = 0.5f), Offset(0f, h * 0.012f), Size(w, h * 0.988f), r)
            drawRoundRect(Brush.verticalGradient(listOf(Color(0xFFF3E7CF), Color(0xFFD9C7A5))), size = Size(w, h * 0.985f), cornerRadius = r)
            // The foot where the heads go in.
            drawPath(Path().apply { moveTo(w * 0.17f, h * 0.985f); lineTo(w * 0.21f, h * 0.865f); lineTo(w * 0.79f, h * 0.865f); lineTo(w * 0.83f, h * 0.985f); close() }, Color(0xFFBFAA85))
            for (x in listOf(0.30f, 0.42f, 0.58f, 0.70f)) drawCircle(Color(0xFF3A2A1E), w * 0.016f, Offset(w * x, h * 0.925f))
            for ((x, y) in listOf(0.045f to 0.045f, 0.955f to 0.045f, 0.045f to 0.94f, 0.955f to 0.94f)) drawCircle(Color(0xFF8E7A5B), w * 0.014f, Offset(w * x, h * y))
            for ((i, col) in listOf(Color(0xFFD9542B), Color(0xFFF0953A), Color(0xFFF6C65B)).withIndex()) drawRect(col, Offset(w * 0.08f, h * (0.555f + i * 0.021f)), Size(w * 0.84f, h * 0.021f))
        })
        Box(Modifier.size(size * 0.84f, size * 0.49f).graphicsLayer { translationY = size.toPx() * 0.07f }.background(c.surfaceHigh), Alignment.Center) {
            val art = now.art
            if (art != null) Image(art, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop) else HelmIcon(Icon.Music, c.primary, size * 0.22f)
        }
        Spacer(Modifier.fillMaxSize().drawBehind {
            val w = this.size.width
            val h = this.size.height
            val y = h * 0.735f
            drawRoundRect(Color(0xFF1A120D), Offset(w * 0.14f, h * 0.64f), Size(w * 0.72f, h * 0.19f), CornerRadius(h * 0.095f))
            val f = if (now.durationMs > 0) now.progress(tick) else 0.35f
            for ((x, full) in listOf(0.29f to 1f - f, 0.71f to f)) {
                val o = Offset(w * x, y)
                drawCircle(Color(0xFF4B3224), w * (0.050f + 0.036f * full), o)
                drawCircle(Color(0xFFF7EDDA), w * 0.042f, o)
                rotate(-turn.value, o) { for (i in 0..5) rotate(i * 60f, o) { drawRect(Color(0xFF1A120D), Offset(o.x - w * 0.006f, o.y - w * 0.042f), Size(w * 0.012f, w * 0.018f)) } }
                drawCircle(Color(0xFF1A120D), w * 0.017f, o)
            }
            drawRect(Color(0xFF4B3224), Offset(w * 0.42f, y - h * 0.025f), Size(w * 0.16f, h * 0.05f))
        })
    }
}

/** Four cores or fewer: painting a whole page several times to fade it in only shows as a delay there. */
private val fewCores = Runtime.getRuntime().availableProcessors() <= 4

/** How a page arrives in this theme. Old themes and the ones for weak units simply appear. */
fun Modifier.enter(key: Any): Modifier = composed {
    val style = LocalHelm.current.look.enter
    if (fewCores || style == EnterStyle.None || !LocalMotion.current) return@composed Modifier
    val p = remember(key) { Animatable(0f) }
    // A page that waits behind another one is ready to come in again.
    val shown = LocalShown.current
    LaunchedEffect(key) { snapshotFlow { shown.value }.collectLatest { if (it) p.animateTo(1f, tween(150)) else p.snapTo(0f) } }
    Modifier.graphicsLayer {
        val left = 1f - p.value
        alpha = 1f - left * 0.85f
        when (style) {
            EnterStyle.Rise -> translationY = left * 28.dp.toPx()
            EnterStyle.Slide -> translationX = left * 40.dp.toPx()
            else -> { scaleX = 1f - left * 0.05f; scaleY = scaleX }
        }
    }
}

/** Points on a regular shape, used by the tube dial. */
internal fun corner(o: Offset, r: Float, deg: Float): Offset { val a = Math.toRadians(deg.toDouble()); return Offset(o.x + (r * cos(a)).toFloat(), o.y + (r * sin(a)).toFloat()) }

/** The quiet part of a panel, set apart the way the theme sets things apart. */
@Composable
internal fun Modifier.shelf(): Modifier {
    val t = LocalHelm.current
    val c = t.colors
    return when (t.look.face) {
        FaceStyle.Flat, FaceStyle.Gel, FaceStyle.Raised -> background(c.surfaceHigh.copy(alpha = 0.55f), t.smallShape)
        FaceStyle.Frost -> if (t.radius < 6f) drawBehind { drawRect(Brush.horizontalGradient(listOf(Color.Transparent, c.primary.copy(alpha = 0.7f), Color.Transparent)), size = Size(size.width, 1.2f * density)) } else background(Color.White.copy(alpha = 0.06f), t.smallShape)
        FaceStyle.Chrome, FaceStyle.Key -> background(Color.Black.copy(alpha = 0.28f), t.smallShape)
        else -> drawBehind { val w = if (t.look.crisp) crispPx(2f) else 1.5f * density; drawRect(if (t.look.face == FaceStyle.Neon) c.secondary.copy(alpha = 0.6f) else if (c.isLight) c.text else c.outline, size = Size(size.width, w)) }
    }
}
