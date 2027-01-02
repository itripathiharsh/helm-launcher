package com.helm.launcher.ui

import android.media.MediaPlayer
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.ClipOp
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.em
import com.helm.launcher.AppGraph
import com.helm.launcher.data.Words
import com.helm.launcher.theme.Fonts
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.withContext
import java.util.Calendar
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sin

/** The moments of the music in res/raw/welcome.ogg, in seconds. The picture is built on them. */
object Beat {
    const val BELL = 1.08f
    /** Seven notes going down: the sun climbs one step with each. */
    val FALL = FloatArray(7) { 1.72f + it * 0.125f }
    const val HIT = 2.58f
    /** Nine notes going up, one for each letter of the name. */
    val RISE = FloatArray(9) { 2.72f + it * 0.125f }
    const val PEAK = 3.72f
    const val OPEN = 4.6f
    const val END = 5.35f
}

private val TEAL = Color(0xFF1FC9B8)
private val MINT = Color(0xFF8CEBD6)
private val SUN = Color(0xFFFFB35C)
private val ROAD = Color(0xFFF1F4F6)
private val HILL = Color(0xFF8E9AA3)
private val TRACK = Color(0xFF3B4148)
private val NIGHT = Color(0xFF08090B)

private val VEILS = floatArrayOf(8f, 10.5f, 13f, 16f, 20f)

private fun part(t: Float, from: Float, to: Float) = ((t - from) / (to - from)).coerceIn(0f, 1f)
private fun out(x: Float) = 1f - (1f - x).pow(3)
private fun soft(x: Float) = x * x * (3f - 2f * x)

/** The horizon may already be there while the unit still gets its sound going. */
internal const val WAIT = 0.6f

/** How far the sun has climbed: a small glide for every note. */
internal fun climb(t: Float) = Beat.FALL.sumOf { soft(part(t, it - 0.03f, it + 0.17f)).toDouble() }.toFloat() / Beat.FALL.size
/** How far the round opening has grown that shows the cockpit, from 0 to 1. */
internal fun opening(t: Float) = part(t, Beat.OPEN, Beat.END).let { it * it * (0.35f + 0.65f * it) }

/** The cockpit with the opening over it. The cockpit isn't drawn while it can't be seen, so a slow unit has its hands free. */
@Composable
fun WithWelcome(graph: AppGraph, content: @Composable () -> Unit) {
    val on by graph.welcome.on.collectAsStateWithLifecycle()
    if (android.os.Build.VERSION.SDK_INT >= 26) return OnStage(graph, on, content)
    // Seconds into the opening. Read while drawing only, so nothing is built anew for a frame.
    var t by remember { mutableFloatStateOf(0f) }
    Box(Modifier.fillMaxSize()) {
        Box(Modifier.fillMaxSize().drawWithContent { if (!on || t <= 0f || t > Beat.OPEN - 0.35f) drawContent() }) { content() }
        if (!on) return@Box
        var skip by remember { mutableFloatStateOf(0f) }
        LaunchedEffect(Unit) {
            t = 0f
            var player: MediaPlayer? = null
            try {
                // The cockpit is built under the first, dark picture. The music and the clock wait for it.
                repeat(2) { withFrameNanos { } }
                player = graph.welcome.take()
                runCatching { player?.start() }
                var last = withFrameNanos { it }
                while (t < Beat.END) {
                    val now = withFrameNanos { it }
                    var next = t + (now - last) / 1e9f
                    last = now
                    // Units take their time to start a sound. The first second is dark and quiet, long enough to fall in step with it.
                    if (player != null && next < 1f && skip == 0f) {
                        val heard = runCatching { player.currentPosition / 1000f }.getOrDefault(0f)
                        next = if (heard < next - 0.06f) max(t, min(next, WAIT)) else next + ((heard - next) * 0.2f).coerceIn(-0.012f, 0.05f)
                    }
                    if (skip > 0f) {
                        if (next < Beat.OPEN) next = Beat.OPEN
                        val v = 1f - part(next, Beat.OPEN, Beat.END)
                        runCatching { player?.setVolume(v, v) }
                    }
                    t = max(t, next)
                }
            } finally {
                withContext(NonCancellable) { player?.let { p -> runCatching { p.release() } } }
                graph.welcome.over()
            }
        }
        BackHandler { skip = 1f }
        WelcomePicture({ t }, greeting(), Modifier.pointerInput(Unit) { detectTapGestures { skip = 1f } })
    }
}

/** The opening above the cockpit, on a thread of its own. See [WelcomeStage]. */
@androidx.annotation.RequiresApi(26)
@Composable
private fun OnStage(graph: AppGraph, on: Boolean, content: @Composable () -> Unit) {
    var cue by remember(on) { mutableStateOf(WelcomeStage.Cue.REST) }
    val seen = !on || cue != WelcomeStage.Cue.REST
    val shown by androidx.compose.runtime.rememberUpdatedState(seen)
    Box(Modifier.fillMaxSize()) {
        // Drawn once early on, still out of sight, so nothing has to be made ready when the opening shows it.
        Box(Modifier.fillMaxSize().drawWithContent { if (shown) drawContent() else drawRect(NIGHT) }) { content() }
        if (!on) return@Box
        val pen = rememberTextMeasurer(4)
        val said = Words.tr(greeting())
        val density = androidx.compose.ui.platform.LocalDensity.current.density
        val view = remember { arrayOfNulls<WelcomeStage>(1) }
        androidx.compose.ui.viewinterop.AndroidView({ c ->
            WelcomeStage(c, graph.welcome, { size -> Stage(size, pen, said, density) }) { if (it == WelcomeStage.Cue.OVER) graph.welcome.over() else cue = it }.also { view[0] = it }
        }, Modifier.fillMaxSize())
        LaunchedEffect(cue) { repeat(3) { withFrameNanos { } }; view[0]?.done = true }
        // Whatever goes wrong with it, the opening never keeps anyone from the cockpit.
        LaunchedEffect(Unit) { kotlinx.coroutines.delay(3_000); if (view[0]?.running == true) kotlinx.coroutines.delay(12_000); graph.welcome.over() }
        BackHandler { view[0]?.skip = true }
        Spacer(Modifier.fillMaxSize().pointerInput(Unit) { detectTapGestures { view[0]?.skip = true } })
    }
}

internal fun greeting(hour: Int = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)) = when (hour) {
    in 5..11 -> "Good morning"
    in 12..16 -> "Good afternoon"
    else -> "Good evening"
}

/**
 * A sunrise that turns into Dashscape's mark. A spark on the horizon, the sun climbs and draws the dial behind it, the road rolls
 * in, the name lands letter by letter, and then the driver goes through the dial into the cockpit.
 */
@Composable
fun WelcomePicture(at: () -> Float, greeting: String, modifier: Modifier = Modifier) {
    val pen = rememberTextMeasurer(4)
    val said = Words.tr(greeting)
    Spacer(modifier.fillMaxSize().drawWithCache {
        val s = Stage(size, pen, said, density)
        onDrawBehind { with(s) { draw(at()) } }
    })
}

/** Everything that stays the same from frame to frame, made once for a screen size. */
internal class Stage(private val size: Size, pen: TextMeasurer, said: String, private val density: Float) {
    private val low = min(size.height, size.width * 0.72f)
    /** One step of the mark's own 108 by 108 drawing. */
    private val u = low * 0.0078f
    private val r = 25.5f * u
    private val mid = Offset(size.width / 2f, size.height / 2f - low * 0.13f)
    private val far = hypot(size.width, size.height)
    private fun on(degrees: Float, radius: Float = r) = (degrees * PI.toFloat() / 180f).let { Offset(mid.x + cos(it) * radius, mid.y + sin(it) * radius) }

    private fun shape(d: String, holes: Boolean = false) = PathParser().parsePathString(d).toPath().apply {
        if (holes) fillType = PathFillType.EvenOdd
        // The dial's centre in the drawing is 54, 57.
        transform(androidx.compose.ui.graphics.Matrix().apply { translate(mid.x - 54f * u, mid.y - 57f * u); scale(u, u) })
    }
    private val hill = shape("M54 63.5C62 54.5 71 54 82 63C81 66.3 79.8 69 78.3 71C68 72.5 60 70 54 63.5Z")
    private val road = shape("M26 66C35 54 45 54 53 62.5C60 70 68 72.5 78.3 71C72.5 79.5 63.8 84 54 84C41 84 29.8 77 26 66ZM43 82C47 76.5 57 76 56 71.2C55.4 68.4 50 67.8 47.4 64.6C49.4 68.6 52 69.6 51 72C49.4 75.4 38.4 75 35.6 78.6Z", true)
    private val hole = Path()

    private fun px(v: Float) = with(Density(density, 1f)) { v.toSp() }
    private val name = "Dashscape"
    private val face = TextStyle(ROAD, px(low * 0.112f), FontWeight.Light, fontFamily = Fonts.sora, letterSpacing = 0.05.em)
    private val whole = pen.measure(name, face)
    private val letters = name.map { pen.measure(it.toString(), face) }
    private val word = Offset(mid.x - whole.size.width / 2f, mid.y + r + low * 0.085f)
    private val places = name.indices.map { whole.getHorizontalPosition(it, true) }
    private val hello = pen.measure(said, TextStyle(MINT, px(low * 0.036f), FontWeight.Normal, fontFamily = Fonts.sora, letterSpacing = if (said.all { it.code < 128 }) 0.22.em else 0.02.em))
    private val helloAt = Offset(mid.x - hello.size.width / 2f, word.y + whole.size.height + low * 0.018f)

    private val dawn = Brush.radialGradient(0f to Color(0xFF12454A), 0.45f to Color(0xFF0B2229), 1f to Color.Transparent, center = mid, radius = low * 0.95f)
    private val warm = Brush.radialGradient(0f to SUN.copy(alpha = 0.55f), 0.4f to SUN.copy(alpha = 0.14f), 1f to Color.Transparent, center = Offset.Zero, radius = r * 1.5f)
    private val flash = Brush.radialGradient(0f to Color(0xFFEFFFFB), 0.12f to Color(0xFFB8F5E8).copy(alpha = 0.7f), 0.35f to MINT.copy(alpha = 0.22f), 1f to Color.Transparent, center = mid, radius = low * 0.8f)
    private val line = Brush.horizontalGradient(0f to Color.Transparent, 0.5f to MINT, 1f to Color.Transparent, startX = mid.x - size.width * 0.42f, endX = mid.x + size.width * 0.42f)
    private val trail = Brush.linearGradient(listOf(TEAL, MINT), on(180f), on(290f))
    private val box = Size(r * 2, r * 2)
    private val corner = Offset(mid.x - r, mid.y - r)
    /** The parts of the mark, each painted once. Shapes like these cost an old unit far more than a finished picture of them. */
    private val side = (100 * u).toInt().coerceAtLeast(1)
    private val at = Offset(mid.x - side / 2f, mid.y - side / 2f)
    private fun once(density: Float, paint: DrawScope.() -> Unit) = ImageBitmap(side, side).also { b ->
        CanvasDrawScope().draw(Density(density), LayoutDirection.Ltr, Canvas(b), Size(side.toFloat(), side.toFloat())) { translate(-at.x, -at.y) { paint() } }
    }
    private val hills = once(density) { drawPath(hill, HILL) }
    private val roads = once(density) { drawPath(road, ROAD) }
    private val dial = once(density) { arc(109.7f, 6f * u) }

    private fun DrawScope.arc(drawn: Float, thick: Float) {
        // Several thin veils instead of a blur, which old units can't do.
        for (veil in VEILS) drawArc(TEAL, 180f, drawn, false, corner, box, 0.045f, Stroke(veil * u, cap = StrokeCap.Round))
        drawArc(trail, 180f, drawn, false, corner, box, 1f, Stroke(thick, cap = StrokeCap.Round))
    }

    /** Fixed places that only look scattered. */
    private val sparks = List(40) { i -> Triple((i * 137.508f + (i * i * 7) % 23) % 360f, 0.55f + (i * 0.618f) % 1f * 0.75f, 0.35f + (i * 0.377f) % 1f * 0.65f) }

    /** [wait] is how long the horizon has been waiting. [alone]: on a surface of its own, where the opening is wiped out instead of left out. */
    fun DrawScope.draw(t: Float, wait: Float = 0f, alone: Boolean = false) {
        val open = opening(t)
        if (alone) drawRect(if (open >= 1f) Color.Transparent else NIGHT, blendMode = BlendMode.Src)
        if (open >= 1f) return
        val gap = open * far
        if (alone) {
            scene(t, gap)
            if (gap > 0f) drawCircle(Color.Black, gap, mid, blendMode = BlendMode.Clear)
            if (t < 1.2f && wait > 0f) runner(t, wait)
        } else if (gap > 0f) { hole.reset(); hole.addOval(Rect(mid, gap)); clipPath(hole, ClipOp.Difference) { scene(t, gap) } } else scene(t, 0f)
        // The rim the driver passes through.
        if (gap > 0f) {
            val a = 1f - open
            for (veil in VEILS) drawCircle(TEAL.copy(alpha = 0.06f * a), gap, mid, style = Stroke((veil - 6f) * 1.6f * u + gap * 0.02f))
            drawCircle(MINT.copy(alpha = 0.9f * a), gap, mid, style = Stroke(1.1f * u))
        }
    }

    private val runner = Brush.radialGradient(0f to Color.White, 0.18f to MINT.copy(alpha = 0.8f), 1f to Color.Transparent, center = Offset.Zero, radius = 9f * u)
    /** A light that glides along the horizon while the unit wakes up. It comes to rest in the middle, where the sun is about to rise. */
    private fun DrawScope.runner(t: Float, wait: Float) {
        val home = 1f - soft(part(t, WAIT, Beat.BELL))
        val seen = soft(part(wait, 0.2f, 0.9f)) * (1f - part(t, Beat.BELL, Beat.BELL + 0.1f))
        if (seen <= 0f) return
        val x = mid.x + sin(wait * 1.9f) * size.width * 0.3f * home * soft(part(wait, 0f, 1.2f))
        translate(x, mid.y) { scale(1.6f, 0.5f, Offset.Zero) { drawCircle(runner, 9f * u, Offset.Zero, seen * 0.85f) } }
    }

    private fun DrawScope.scene(t: Float, gap: Float) {
        // Before that there is only the window behind it, which has this very colour.
        if (t > Beat.OPEN - 0.4f || t <= 0f) drawRect(NIGHT)
        val hit = part(t, Beat.HIT, Beat.HIT + 0.5f)
        val since = t - Beat.HIT
        drawRect(dawn, alpha = 0.25f * soft(part(t, 0.1f, 1f)) + 0.2f * climb(t) + 0.55f * out(hit))

        val leaving = soft(part(t, Beat.OPEN, Beat.OPEN + 0.45f))
        // The camera comes a little closer all the time, and through the dial at the end.
        val near = 1.1f - 0.1f * soft(part(t, 0f, Beat.PEAK)) + 0.02f * part(t, Beat.PEAK, Beat.OPEN)
        val z = max(near, if (gap > 0f) near + gap / r * 0.9f else 0f)

        // The horizon, before there is anything else.
        val born = out(part(t, 0.12f, 1.05f))
        val dim = 1f - soft(part(t, Beat.HIT, Beat.HIT + 0.5f))
        if (born > 0f && dim > 0f) {
            val half = size.width * 0.42f * born
            drawRect(line, Offset(mid.x - half, mid.y - 0.3f * u), Size(half * 2, 0.6f * u), 0.75f * born * dim)
            drawRect(line, Offset(mid.x - half, mid.y - 1.6f * u), Size(half * 2, 3.2f * u), 0.12f * born * dim)
        }

        if (since > 0f) {
            // Light flies past as the road comes in.
            val fly = out(part(since, 0f, 1.5f))
            val glow = (1f - part(since, 0.1f, 1.4f)).pow(2)
            if (glow > 0f) for ((angle, reach, bright) in sparks) {
                val from = r * (0.9f + 0.7f * reach) + fly * reach * far * 0.55f
                val long = ((1f - fly) * r * 2.4f + 2f * u) * bright * bright
                drawLine((if (angle.toInt() % 5 == 0) SUN else MINT).copy(alpha = 0.7f * glow * bright), on(angle, from), on(angle, from + long), (0.2f + 0.55f * bright) * u, StrokeCap.Round)
            }
            val ring = part(since, 0f, 1f)
            if (ring < 1f) drawCircle(MINT.copy(alpha = 0.55f * (1f - ring).pow(2)), r * (1.15f + 3.4f * out(ring)), mid, style = Stroke((2.4f * (1f - ring) + 0.3f) * u))
            val burst = (1f - part(since, 0f, 0.55f)).pow(2)
            if (burst > 0f) drawRect(flash, alpha = burst)
        }

        withTransform({ scale(z, z, mid) }) { mark(t, 1f - leaving) }

        val words = 1f - soft(part(t, Beat.OPEN, Beat.OPEN + 0.22f))
        if (words > 0f) name(t, words)
    }

    private fun DrawScope.mark(t: Float, seen: Float) {
        if (seen <= 0f) return
        val up = climb(t)
        val sunAt = 180f + 137.2f * up
        val lit = part(t, Beat.BELL, Beat.BELL + 0.12f)

        val sun = on(sunAt)
        val ping = 1f - part(t, Beat.BELL, Beat.BELL + 0.5f)
        // It answers every beat with a little more light.
        val beat = max(Beat.FALL.maxOf { a -> if (t < a) 0f else 1f - part(t, a, a + 0.12f) } * 0.5f, if (t < Beat.PEAK) 0f else 1f - part(t, Beat.PEAK, Beat.PEAK + 0.6f))
        if (lit > 0f) translate(sun.x, sun.y) { drawCircle(warm, r * 1.5f, Offset.Zero, lit * seen * (0.45f + 0.55f * max(ping, beat))) }

        // One small line of the dial for each falling note.
        val ticks = 1f - soft(part(t, Beat.HIT + 0.25f, Beat.HIT + 0.9f))
        if (ticks > 0f) Beat.FALL.forEachIndexed { i, at ->
            val on = part(t, at, at + 0.06f)
            if (on > 0f) {
                val a = 180f + 137.2f * (i + 1) / 7f
                val fresh = 1f - part(t, at, at + 0.4f)
                drawLine(MINT.copy(alpha = on * ticks * seen * (0.35f + 0.65f * fresh)), on(a, r * 1.3f), on(a, r * (1.4f + 0.12f * fresh)), 0.9f * u, StrokeCap.Round)
            }
        }

        val land = out(part(t, Beat.HIT - 0.04f, Beat.HIT + 0.62f))
        if (land > 0f) {
            drawImage(hills, at + Offset(0f, (1f - land) * 24f * u), land * seen)
            drawImage(roads, at + Offset((1f - land) * -10f * u, (1f - land) * 34f * u), land * seen)
            drawArc(TRACK, 344.1f, 15.9f * land, false, corner, box, land * seen, Stroke(6f * u, cap = StrokeCap.Round))
        }

        val drawn = min(sunAt - 180f - 27.5f * up, 109.7f)
        if (drawn >= 109.6f) drawImage(dial, at, seen)
        else if (drawn > 0.3f) arc(drawn, 6f * u * min(1f, drawn / 12f))
        // Hands the pictures to the graphics chip while it is still dark, not in the middle of the music.
        if (t < 0.2f) for (b in arrayOf(hills, roads, dial)) drawImage(b, at, 0.005f)

        if (lit > 0f) {
            val wave = part(t, Beat.BELL, Beat.BELL + 0.75f)
            if (wave < 1f) drawCircle(SUN.copy(alpha = 0.8f * (1f - wave).pow(2) * seen), r * 1.7f * out(wave), sun, style = Stroke((1.6f * (1f - wave) + 0.25f) * u))
            val grow = 0.45f + 0.55f * soft(up)
            drawCircle(androidx.compose.ui.graphics.lerp(SUN, Color.White, 0.75f * ping), 6f * u * lit * (grow + 0.35f * ping + 0.08f * beat), sun, seen)
        }
    }

    private fun DrawScope.name(t: Float, seen: Float) {
        letters.forEachIndexed { i, l ->
            val x = part(t, Beat.RISE[i] - 0.02f, Beat.RISE[i] + 0.42f)
            if (x <= 0f) return@forEachIndexed
            val fresh = 1f - part(t, Beat.RISE[i], Beat.RISE[i] + 0.35f)
            drawText(l, androidx.compose.ui.graphics.lerp(ROAD, MINT, fresh), Offset(word.x + places[i], word.y + (1f - out(x)) * low * 0.045f), out(x) * seen)
        }
        // On the last, highest note light runs over the name.
        val run = part(t, Beat.PEAK, Beat.PEAK + 0.75f)
        if (run > 0f && run < 1f) {
            val w = whole.size.width.toFloat()
            val x = word.x - w * 0.3f + w * 1.6f * soft(run)
            drawText(whole, Brush.horizontalGradient(0f to Color.Transparent, 0.5f to Color.White, 1f to Color.Transparent, startX = x - w * 0.16f, endX = x + w * 0.16f), word, sinHill(run) * seen)
        }
        val h = soft(part(t, Beat.PEAK, Beat.PEAK + 0.4f))
        if (h > 0f) drawText(hello, MINT, Offset(helloAt.x, helloAt.y + (1f - h) * low * 0.015f), h * seen * 0.9f)
    }

    private fun sinHill(x: Float) = 1f - abs(2f * x - 1f).pow(3)
}
