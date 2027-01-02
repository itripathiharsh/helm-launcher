package com.helm.launcher.ui

import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.drag
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.CacheDrawScope
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.addOutline
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.helm.launcher.data.Words
import com.helm.launcher.sound.CarSpeakers
import com.helm.launcher.sound.Feel
import com.helm.launcher.sound.SoundBoxes
import com.helm.launcher.sound.SoundConfig
import com.helm.launcher.sound.SoundState
import com.helm.launcher.sound.Taste
import com.helm.launcher.sound.Tuning
import com.helm.launcher.sound.UnitFacts
import com.helm.launcher.theme.HelmColors
import com.helm.launcher.theme.HelmTheme
import com.helm.launcher.theme.LocalHelm
import com.helm.launcher.theme.LocalMotion
import com.helm.launcher.theme.Themes
import com.helm.launcher.theme.still
import kotlinx.coroutines.delay
import kotlin.math.abs
import kotlin.math.ln
import kotlin.math.roundToInt
import kotlin.math.sin

interface SoundActions {
    fun change(f: (SoundConfig) -> SoundConfig)
    /** Heard at once but not kept, while a finger still moves. */
    fun hear(s: SoundConfig) = Unit
    /** The maker's own sound screen. */
    fun openOwn() = Unit
}

private enum class SoundTab(val title: String) { Feels("Sounds"), Tune("Fine-tune"), Car("My car"), Facts("Status") }

/** Black glass with cyan and violet light, whichever theme the rest wears. Sizes stay as the driver set them. */
private fun soundTheme(t: HelmTheme) = Themes.byId("obsidian").copy(
    colors = HelmColors(
        bg = Color(0xFF07090E), surface = Color(0xFF111620), surfaceHigh = Color(0xFF1D2433), primary = Color(0xFF38D5F2), secondary = Color(0xFF8E72FF),
        text = Color(0xFFF1F5FC), muted = Color(0xFFA3AFC4), outline = Color(0xFF2C3548), danger = Color(0xFFFF6B6B),
    ),
    textScale = t.textScale, iconScale = t.iconScale, light = t.light,
)

/** The sound of everything the unit plays. It never says "on" before Android has confirmed it. */
@Composable
fun SoundPage(s: SoundConfig, state: SoundState, facts: UnitFacts, playing: Boolean, moving: Boolean, a: SoundActions, onClose: () -> Unit) {
    val outer = LocalHelm.current
    val look = remember(outer) { soundTheme(outer) }
    CompositionLocalProvider(LocalHelm provides look) { Page(s, state, facts, playing, moving, a, onClose) }
}

@Composable
private fun Page(s: SoundConfig, state: SoundState, facts: UnitFacts, playing: Boolean, moving: Boolean, a: SoundActions, onClose: () -> Unit) = BoxWithConstraints(
    Modifier.fillMaxSize().room().padding(horizontal = 16.dp),
) {
    val t = LocalHelm.current
    val c = t.colors
    var tab by rememberSaveable { mutableStateOf(SoundTab.Feels) }
    val shown = if (moving) SoundTab.Feels else tab
    val on = state is SoundState.On
    val wide = maxWidth >= 700.dp

    @Composable fun Canvas(m: Modifier) = Column(m, Arrangement.spacedBy(8.dp)) {
        SoundCanvas(s, on, on && playing, !moving, Modifier.fillMaxWidth().weight(1f), { if (s.on) a.hear(s.copy(taste = it)) }) { n -> a.change { it.copy(taste = n) } }
        HText(when {
            state == SoundState.Off || state == SoundState.Refused -> "This is a preview. You hear the original sound."
            remember(s.feel, s.taste, s.car) { s.curve.held } -> "Your speakers set the limit here, so it stays clean"
            moving -> "Fine-tuning opens when you stop"
            else -> "Drag a dot up or down"
        }, t.label(18.sp), maxLines = 2)
    }
    @Composable fun Choices(m: Modifier) = Column(m, Arrangement.spacedBy(10.dp)) {
        if (!moving) Segments(SoundTab.entries.map { it to it.title }, shown) { tab = it }
        Column(Modifier.fillMaxWidth().weight(1f).verticalScroll(remember(shown) { androidx.compose.foundation.ScrollState(0) }).padding(bottom = 14.dp), Arrangement.spacedBy(10.dp)) {
            when (shown) {
                SoundTab.Feels -> Feels(s, moving, a) { tab = SoundTab.Car }
                SoundTab.Tune -> Tune(s, a)
                SoundTab.Car -> Speakers(s.car) { n -> a.change { it.copy(car = n) } }
                SoundTab.Facts -> Facts(s, state, facts, playing, a)
            }
        }
    }

    Column(Modifier.fillMaxSize()) {
        Row(Modifier.fillMaxWidth().height(76.dp), Arrangement.spacedBy(10.dp), Alignment.CenterVertically) {
            IconButton(Icon.Back, "Back", iconSize = 32.dp, onClick = onClose)
            Column(Modifier.weight(1f)) {
                HText("Sound DNA", t.title(28.sp))
                HText(when (state) {
                    SoundState.Off -> "Original sound"
                    SoundState.Working -> "Switching on…"
                    is SoundState.On -> "On, and checked"
                    SoundState.Taken -> "Another equalizer app is in charge. Close it first."
                    SoundState.Refused -> "This unit doesn't let apps change the sound"
                }, t.label(18.sp, when (state) { is SoundState.On -> c.primary; SoundState.Taken, SoundState.Refused -> c.danger; else -> c.muted }))
            }
            if (s.on) PillButton("Original sound", icon = Icon.Undo) { a.change { it.copy(on = false) } }
            else PillButton("Switch on", icon = Icon.Sound, primary = true) { a.change { it.copy(on = true) } }
        }
        if (wide) Row(Modifier.fillMaxWidth().weight(1f), Arrangement.spacedBy(16.dp)) { Canvas(Modifier.weight(1f).fillMaxHeight().padding(bottom = 14.dp)); Choices(Modifier.weight(1.08f).fillMaxHeight()) }
        else { Canvas(Modifier.fillMaxWidth().weight(0.8f)); Spacer(Modifier.height(12.dp)); Choices(Modifier.fillMaxWidth().weight(1.2f)) }
    }
}

/** Two soft lights behind the glass. Painted once and kept as a picture: on the unit, drawing the page anew took five times as long. */
@Composable
private fun Modifier.room(): Modifier {
    val t = LocalHelm.current
    val c = t.colors
    return drawWithCache {
        val lights = if (t.light) null else still("sound room", t, 0f) {
            drawRect(c.bg)
            drawRect(Brush.radialGradient(listOf(c.primary.copy(alpha = 0.16f), Color.Transparent), Offset(size.width * 0.18f, size.height * 0.30f), size.width * 0.46f))
            drawRect(Brush.radialGradient(listOf(c.secondary.copy(alpha = 0.18f), Color.Transparent), Offset(size.width * 0.86f, size.height * 0.92f), size.width * 0.52f))
        }
        onDrawBehind { if (lights != null) lights() else drawRect(c.bg) }
    }
}

@Composable
private fun Modifier.glass(chosen: Boolean = false): Modifier {
    val t = LocalHelm.current
    val c = t.colors
    return drawWithCache {
        val edge = Path().apply { addOutline(t.smallShape.createOutline(size, layoutDirection, this@drawWithCache)) }
        val glass = still(if (chosen) "sound glass chosen" else "sound glass", t, 0f) {
            clipPath(edge) {
                drawRect(if (chosen) Brush.linearGradient(listOf(c.primary.copy(alpha = 0.30f), c.secondary.copy(alpha = 0.30f))) else Brush.verticalGradient(listOf(Color.White.copy(alpha = 0.09f), Color.White.copy(alpha = 0.04f))))
                drawPath(edge, if (chosen) Brush.linearGradient(listOf(c.primary, c.secondary)) else Brush.verticalGradient(listOf(Color.White.copy(alpha = 0.20f), Color.White.copy(alpha = 0.05f))), style = Stroke((if (chosen) 5.dp else 2.dp).toPx()))
            }
        }
        onDrawBehind { glass() }
    }
}

/** Dots a finger can take hold of. Softer has none: it would sit on top of Clarity. */
private val DOTS = Taste.entries - Taste.Soft
private const val TOP = 9f

/**
 * While a finger moves, only this picture is drawn again: the steps go to [onHear], and to [onKeep] once at the end. Keeping
 * every step would draw the whole of Dashscape each time, and that took a tenth of a second on the unit.
 */
@Composable
private fun SoundCanvas(s: SoundConfig, on: Boolean, alive: Boolean, open: Boolean, modifier: Modifier, onHear: (Map<Taste, Int>) -> Unit, onKeep: (Map<Taste, Int>) -> Unit) {
    val t = LocalHelm.current
    val c = t.colors
    val measure = rememberTextMeasurer()
    val hear by rememberUpdatedState(onHear)
    val keep by rememberUpdatedState(onKeep)
    val kept by rememberUpdatedState(s.taste)
    var held by remember { mutableStateOf<Taste?>(null) }
    var taste by remember(s.taste) { mutableStateOf(s.taste) }
    val set by rememberUpdatedState { n: Map<Taste, Int> -> taste = n }
    val curve = remember(s.feel, taste, s.car) { Tuning.curve(s.feel, taste, s.car) }
    val said = Words.tr("Sound curve")
    val name = t.label(16.sp)
    val bold = t.body(17.sp)
    val marks = remember(name, measure) { listOf(60f to "60", 250f to "250", 1000f to "1k", 4000f to "4k", 14000f to "14k").map { (hz, text) -> hz to measure.measure(text, name) } }
    Box(modifier.glass().semantics { contentDescription = said }) {
        if (alive && LocalMotion.current && !t.light && LocalShown.current.value) Wave(c)
        // Kept by the graphics chip as one picture, until the curve itself changes.
        Spacer(Modifier.fillMaxSize().graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
            .then(if (!open) Modifier else Modifier.pointerInput(Unit) {
                awaitEachGesture {
                    val down = awaitFirstDown()
                    val k = DOTS.minBy { abs(xOf(it.hz) * size.width - down.position.x) }
                    down.consume(); held = k
                    val from = kept[k] ?: 0
                    var last = from
                    var next = kept
                    val whole = drag(down.id) { p ->
                        p.consume()
                        val v = (from + (down.position.y - p.position.y) / (size.height / (Tuning.STEPS * 2f + 2f))).roundToInt().coerceIn(-Tuning.STEPS, Tuning.STEPS)
                        if (v != last) { last = v; next = Tuning.set(kept, k, v); set(next); hear(next) }
                    }
                    held = null
                    // Taken away by something else: back to what was kept.
                    if (whole) { if (last != from) keep(next) } else if (last != from) { set(kept); hear(kept) }
                }
            })
            .drawWithCache {
                val mid = size.height * 0.48f
                fun y(db: Float) = mid - db / TOP * size.height * 0.40f
                val line = path(curve.gains, ::y)
                val fill = Path().apply { addPath(line); lineTo(size.width, mid); lineTo(0f, mid); close() }
                val most = if (s.car.told) path(FloatArray(Tuning.HZ.size) { Tuning.most(Tuning.HZ[it], s.car) }, ::y) else null
                val glow = Brush.horizontalGradient(listOf(c.primary, Color(0xFF5B8CFF), c.secondary))
                // Broken line: only a preview. Whole line: what you hear.
                val pen = Stroke(4.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round, pathEffect = if (on) null else PathEffect.dashPathEffect(floatArrayOf(14.dp.toPx(), 10.dp.toPx())))
                val wide = Stroke(14.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
                val dots = Stroke(2.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(4.dp.toPx(), 8.dp.toPx())))
                onDrawBehind {
                    drawLine(c.text.copy(alpha = 0.22f), Offset(0f, mid), Offset(size.width, mid), 1.5f.dp.toPx())
                    for ((hz, m) in marks) {
                        val x = xOf(hz) * size.width
                        drawLine(c.text.copy(alpha = 0.08f), Offset(x, 0f), Offset(x, size.height), 1.dp.toPx())
                        drawText(m, topLeft = Offset((x - m.size.width / 2).coerceAtMost(size.width - m.size.width - 8.dp.toPx()), size.height - m.size.height - 6.dp.toPx()))
                    }
                    // How far these speakers may be pushed.
                    if (most != null) drawPath(most, c.danger, alpha = 0.40f, style = dots)
                    drawPath(fill, glow, alpha = if (on) 0.26f else 0.10f)
                    if (on && !t.light && held == null) drawPath(line, glow, alpha = 0.22f, style = wide)
                    drawPath(line, glow, alpha = if (on) 1f else 0.7f, style = pen)
                    if (open) for (k in DOTS) {
                        val p = Offset(xOf(k.hz) * size.width, y(curve.gains[SoundBoxes.near(k.hz)]))
                        val big = held == k
                        drawCircle(c.primary.copy(alpha = if (big) 0.42f else 0.18f), (if (big) 30.dp else 19.dp).toPx(), p)
                        drawCircle(c.text, 8.dp.toPx(), p)
                    }
                    held?.let { k -> drawText(measure.measure(Words.tr(k.title) + "  " + signed(taste[k] ?: 0), bold), topLeft = Offset(16.dp.toPx(), 12.dp.toPx())) }
                }
            })
    }
}

/** Pure decoration while music plays. It doesn't measure anything, and the Status page says so. */
@Composable
private fun Wave(c: HelmColors) {
    // About fifteen pictures a second are plenty for a slow wave, and leave the unit free for the map.
    val phase = produceState(0f) { while (true) { delay(66); value += 0.10f } }
    Spacer(Modifier.fillMaxSize().graphicsLayer { }.drawBehind { ribbon(c, phase.value, size.height * 0.48f) })
}

private val LOWEST = ln(28f)
private val HIGHEST = ln(18000f)
private fun xOf(hz: Float) = ((ln(hz) - LOWEST) / (HIGHEST - LOWEST)).coerceIn(0f, 1f)
private fun signed(v: Int) = if (v > 0) "+$v" else "$v"

private fun CacheDrawScope.path(gains: FloatArray, y: (Float) -> Float) = Path().apply {
    var px = 0f; var py = y(gains[0])
    moveTo(px, py)
    for (i in 1 until gains.size) { val x = size.width * i / (gains.size - 1); val ny = y(gains[i]); val m = (px + x) / 2; cubicTo(m, py, m, ny, x, ny); px = x; py = ny }
}

private fun DrawScope.ribbon(c: HelmColors, phase: Float, mid: Float) {
    for (n in 0..1) {
        val p = Path()
        for (i in 0..32) {
            val x = size.width * i / 32f
            val y = mid + sin(i * 0.42f + phase * (1f + n * 0.4f) + n * 2f) * size.height * (0.10f + 0.05f * n) * sin(Math.PI.toFloat() * i / 32f)
            if (i == 0) p.moveTo(x, y) else p.lineTo(x, y)
        }
        drawPath(p, if (n == 0) c.primary else c.secondary, alpha = 0.22f, style = Stroke(3.dp.toPx()))
    }
}

@Composable
private fun Feels(s: SoundConfig, moving: Boolean, a: SoundActions, onCar: () -> Unit) {
    val t = LocalHelm.current
    if (!s.car.told && !moving) Link("Tell Dashscape about your speakers", "Four taps. Until then it plays safe.", "Start", urgent = true, onClick = onCar)
    if (s.mine.isNotEmpty()) {
        Label("My own")
        s.mine.forEach { m ->
            Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) {
                Card(Words.tr(m.name), Words.tr(m.feel.title), s.uses(m), Modifier.weight(1f)) { a.change { it.use(m) } }
                if (!moving) IconButton(Icon.Trash, "Delete", tint = t.colors.muted) { a.change { it.drop(m) } }
            }
        }
    }
    val own = s.mine.any(s::uses)
    Feel.entries.chunked(2).forEach { line ->
        Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(10.dp)) {
            line.forEach { f ->
                Card(Words.tr(f.title), Words.tr(if (f.needsSub && !s.car.sub) "Needs a subwoofer to be heard" else f.blurb), s.feel == f && !own, Modifier.weight(1f)) { a.change { it.copy(on = true, feel = f) } }
            }
        }
    }
}

@Composable
private fun Card(title: String, blurb: String, chosen: Boolean, modifier: Modifier, onClick: () -> Unit) {
    val t = LocalHelm.current
    Row(modifier.heightIn(min = 88.dp).glass(chosen).semantics { selected = chosen }.tap(title, onClick = onClick).padding(horizontal = 16.dp, vertical = 10.dp), Arrangement.spacedBy(10.dp), Alignment.CenterVertically) {
        Column(Modifier.weight(1f), Arrangement.spacedBy(2.dp)) { Plain(title, t.title(22.sp)); Plain(blurb, t.label(17.sp), maxLines = 2) }
        if (chosen) HelmIcon(Icon.Check, t.colors.primary, 28.dp)
    }
}

@Composable
private fun Tune(s: SoundConfig, a: SoundActions) {
    Taste.entries.forEach { k ->
        val v = s.taste[k] ?: 0
        fun to(n: Int) = a.change { it.copy(taste = Tuning.set(it.taste, k, n)) }
        // Softer only goes one way: less than soft is what Clarity is for.
        Box(Modifier.fillMaxWidth().glass(v != 0)) { Stepper(k.title, k.blurb, signed(v), { to(if (k == Taste.Soft) (v - 1).coerceAtLeast(0) else v - 1) }, { to(v + 1) }) }
    }
    Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(10.dp)) {
        PillButton("Reset", Modifier.weight(1f), icon = Icon.Undo, enabled = s.taste.isNotEmpty()) { a.change { it.copy(taste = emptyMap()) } }
        PillButton("Save this sound", Modifier.weight(1.4f), icon = Icon.Save, primary = true, enabled = s.mine.none(s::uses) && s.mine.size < SoundConfig.MOST) {
            a.change { n -> n.keep((1..SoundConfig.MOST + 1).map { "My sound $it" }.first { name -> n.mine.none { it.name == name } }) }
        }
    }
}

/** Four taps. Whatever is said here is shown later as told, never as found. */
@Composable
private fun Speakers(car: CarSpeakers, onCar: (CarSpeakers) -> Unit) {
    val t = LocalHelm.current
    HText("Android can't see your speakers, so tell it here. This keeps weak speakers safe and lets strong ones play.", t.label(18.sp), maxLines = 3)
    Box(Modifier.fillMaxWidth().glass(car.told)) { Pick("Speakers", listOf(2 to "2", 4 to "4", 6 to "6", 8 to "8"), car.count) { onCar(car.copy(told = true, count = it)) } }
    listOf<Triple<Pair<String, String>, Boolean, (Boolean) -> CarSpeakers>>(
        Triple("Subwoofer" to "A big box or a driver for the deepest notes", car.sub) { car.copy(told = true, sub = it) },
        Triple("Separate tweeters" to "Small ones, often near the windscreen", car.tweeters) { car.copy(told = true, tweeters = it) },
        Triple("Outside amplifier" to "A box of its own, not the one in the unit", car.amp) { car.copy(told = true, amp = it) },
        Triple("Outside sound processor (DSP)" to "Already tuned to the car, so Dashscape stays gentle", car.dsp) { car.copy(told = true, dsp = it) },
    ).forEach { (words, on, next) -> Box(Modifier.fillMaxWidth().glass(on)) { ToggleRow(words.first, words.second, on) { onCar(next(it)) } } }
    if (!car.told) PillButton("That's all my car has", Modifier.fillMaxWidth(), icon = Icon.Check, primary = true) { onCar(car.copy(told = true)) }
}

/** What was found, what was told and what was checked, kept apart. */
@Composable
private fun Facts(s: SoundConfig, state: SoundState, f: UnitFacts, playing: Boolean, a: SoundActions) {
    @Composable fun Fact(title: String, value: String, how: String) = Box(Modifier.fillMaxWidth().glass()) {
        SettingRow(title, value) { Label(how) }
    }
    when (state) {
        is SoundState.On -> {
            Fact("Equalizer", "${state.bands} bands, on for every app", "Checked")
            Fact("Protection", if (state.limiter) "A limiter catches loud peaks" else "Turned down a little before any boost", "Checked")
        }
        SoundState.Refused -> Fact("Equalizer", "This unit doesn't let apps change the sound", "Checked")
        SoundState.Taken -> Fact("Equalizer", "Another equalizer app is in charge. Close it first.", "Checked")
        else -> Fact("Equalizer", "Checked when you switch it on", "Not yet")
    }
    Fact("Just now", if (playing) "Sound is going through Android, so this reaches it" else "Nothing is playing through Android", "Checked")
    Fact("Unit", listOf(f.name, "Android " + f.android, f.chip).filter(String::isNotBlank).joinToString(" · "), "Found")
    Fact("Speakers", if (!s.car.told) "Not told yet" else listOfNotNull("${s.car.count}", Words.tr("Subwoofer").takeIf { s.car.sub }, Words.tr("Separate tweeters").takeIf { s.car.tweeters }, Words.tr("Outside amplifier").takeIf { s.car.amp }, "DSP".takeIf { s.car.dsp }).joinToString(" · "), "Told by you")
    if (f.ownScreen) Box(Modifier.fillMaxWidth().glass()) { Link("The unit's own sound screen", "Dashscape never changes it. Set it to Flat for the cleanest result.", "Open", onClick = a::openOwn) }
    Box(Modifier.fillMaxWidth().glass()) { Fold("What this can and can't do",
        "It changes the sound of every app that plays through Android on this unit, and the spoken turns with it.",
        "Radio, and on some units music from a phone, goes straight to the speakers. No app can reach it there. \"Just now\" above shows what is true while you listen.",
        "Everything is turned down a little before a boost, so it may be quieter at first. Turn the volume up as you like.",
        "The moving wave is only decoration. The curve is what is really set.",
        "If Dashscape is closed, the original sound is back by itself.",
    ) }
}
