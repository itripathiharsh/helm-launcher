package com.helm.launcher.ui

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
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
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.helm.launcher.BuildConfig
import com.helm.launcher.data.HelmConfig
import com.helm.launcher.data.SpeedUnit
import com.helm.launcher.data.Words
import com.helm.launcher.system.Health
import com.helm.launcher.system.LinkState
import com.helm.launcher.system.Obd
import com.helm.launcher.system.Sister
import com.helm.launcher.system.Teller
import com.helm.launcher.theme.LocalHelm
import com.helm.launcher.theme.LocalMotion
import com.helm.launcher.theme.kept
import com.helm.launcher.theme.still
import kotlin.math.ceil
import kotlin.math.roundToInt

interface EngineActions {
    fun retry() = Unit
    /** Opens CarReadout, or tells about it when it isn't there. */
    fun readout() = Unit
    /** Straight to the newest CarReadout. */
    fun getReadout() = Unit
    fun pickAdapter() = Unit
}

/** The engine as the car itself reports it. A value the car doesn't tell stays a dash, and a lamp is only lit by the car. */
@Composable
fun EnginePage(h: Health, sister: Sister, config: HelmConfig, a: EngineActions, onClose: () -> Unit) = BoxWithConstraints(Modifier.fillMaxSize().padding(horizontal = 16.dp)) {
    val t = LocalHelm.current
    val c = t.colors
    val live = h.link == LinkState.On
    val tall = maxHeight
    val wide = maxWidth >= 640.dp
    Column(Modifier.fillMaxSize()) {
        Row(Modifier.fillMaxWidth().height(80.dp), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) {
            IconButton(Icon.Back, "Back", iconSize = 32.dp, onClick = onClose)
            if (live && h.car != null) Plain(h.car, t.title(30.sp), Modifier.weight(1f)) else HText("Your car", t.title(30.sp), Modifier.weight(1f))
            if (live && h.demo) Box(Modifier.background(AMBER, t.smallShape).padding(horizontal = 14.dp, vertical = 6.dp)) { HText("Demo car, not yours", t.body(19.sp, Color.Black)) }
            if (sister == Sister.Ready) PillButton("CarReadout", icon = Icon.Forward, onClick = a::readout)
        }
        if (!live) return@Column Waiting(h, sister, config, a)
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(bottom = 16.dp), Arrangement.spacedBy(12.dp)) {
            val room = (tall - 80.dp - 86.dp - 12.dp - 16.dp).coerceIn(248.dp, 640.dp)
            if (wide) Row(Modifier.fillMaxWidth().height(room), Arrangement.spacedBy(12.dp)) {
                Tacho(h, config, Modifier.weight(1f).fillMaxHeight().pane().padding(14.dp))
                Column(Modifier.weight(1.1f), Arrangement.spacedBy(12.dp)) { Gauges(h, config, Modifier.weight(1f)) }
            } else {
                Tacho(h, config, Modifier.fillMaxWidth().height(340.dp).pane().padding(14.dp))
                Gauges(h, config, Modifier.height(168.dp))
            }
            Lamps(h)
            Codes(h)
        }
    }
}

@Composable
private fun Tacho(h: Health, config: HelmConfig, modifier: Modifier) = BoxWithConstraints(modifier, Alignment.Center) {
    val t = LocalHelm.current
    val c = t.colors
    val top = ceil(((h.redline ?: 6500) + 900) / 1000f).toInt().coerceIn(5, 12)
    val shown by animateFloatAsState((h.rpm ?: 0) / 1000f, if (LocalMotion.current) tween(600) else snap(), label = "rpm")
    val measurer = rememberTextMeasurer(16)
    val d = minOf(maxWidth, maxHeight * 1.25f)
    val ink = t.number((d.value * 0.052f).coerceIn(13f, 24f).sp, c.muted)
    Dial(Modifier.width(d).height(d / 1.25f).semantics { contentDescription = "${h.rpm ?: "–"} rpm" }) {
        val rad = size.width / 2 * 0.95f
        val o = Offset(size.width / 2, size.height * 0.60f)
        val red = (h.redline ?: 6500) / 1000f
        fun at(v: Float) = 150f + 240f * (v / top).coerceIn(0f, 1f)
        fun ring(r: Float) = Offset(o.x - r, o.y - r) to Size(r * 2, r * 2)
        val wide = rad * 0.075f
        val (a0, s0) = ring(rad * 0.93f)
        val names = (0..top).map { measurer.measure("$it", ink) }
        val light = Brush.sweepGradient(0f to c.primary, 0.42f to lerp(c.primary, c.secondary, 0.6f), 0.75f to c.secondary, 1f to c.primary, center = o)
        onDrawBehind {
            drawCircle(Brush.radialGradient(listOf(c.secondary.copy(alpha = if (c.isLight) 0.10f else 0.20f), Color.Transparent), o, rad * 0.8f), rad * 0.8f, o)
            drawArc(c.text.copy(alpha = 0.09f), 150f, 240f, false, a0, s0, style = Stroke(wide))
            drawArc(c.danger.copy(alpha = 0.55f), at(red), 390f - at(red), false, a0, s0, style = Stroke(wide))
            val now = at(shown) - 150f
            if (now > 0.5f) {
                if (!t.light) drawArc(c.primary.copy(alpha = 0.16f), 150f, now, false, a0, s0, style = Stroke(wide * 2.1f))
                drawArc(if (shown > red) Brush.linearGradient(listOf(c.danger, c.danger)) else light, 150f, now, false, a0, s0, style = Stroke(wide))
            }
            for (i in 0..top * 4) {
                val e = at(i / 4f); val main = i % 4 == 0
                drawLine(if (i / 4f >= red) c.danger else c.text.copy(alpha = if (main) 0.75f else 0.28f), polar(o, rad * 0.865f, e), polar(o, rad * if (main) 0.79f else 0.83f, e), (if (main) 2.4f else 1.4f).dp.toPx())
            }
            names.forEachIndexed { i, l -> val p = polar(o, rad * 0.70f, at(i.toFloat())); drawText(l, if (i >= red) c.danger else c.muted, Offset(p.x - l.size.width / 2f, p.y - l.size.height / 2f)) }
            if (h.rpm != null) { val e = 150f + now; drawLine(c.text, polar(o, rad * 0.76f, e), polar(o, rad * 0.995f, e), 4.dp.toPx(), StrokeCap.Round) }
        }
    }
    val figures = h.rpm?.let { "%,d".format((it + 5) / 10 * 10) } ?: "–"
    val big = fitSize(figures, t.number(100.sp), d * 0.40f, d * 0.165f)
    Column(Modifier.padding(top = d * 0.05f), horizontalAlignment = Alignment.CenterHorizontally) {
        Plain(figures, t.number(big.sp))
        HText(if (h.running) "rpm" else "Engine off", t.label((big * 0.32f).coerceIn(17f, 24f).sp), Modifier.padding(top = 4.dp))
        h.kmh?.let {
            val v = if (config.speedUnit == SpeedUnit.Mph) it / 1.609344f else it.toFloat()
            Row(Modifier.padding(top = (big * 0.22f).dp), Arrangement.spacedBy(6.dp), Alignment.CenterVertically) { Plain("${v.roundToInt()}", t.title((big * 0.62f).coerceAtLeast(20f).sp)); Plain(config.speedUnit.label, t.label(17.sp)) }
        }
    }
}

/** The yellow of a warning lamp, darker where it stands on white. */
@Composable
private fun amber() = if (LocalHelm.current.colors.isLight) Color(0xFFB45300) else AMBER

/** Four instruments. Each stands on its own scale, with the part that is normal marked on it. */
@Composable
private fun Gauges(h: Health, config: HelmConfig, m: Modifier) {
    val c = LocalHelm.current.colors
    val row = @Composable { l: @Composable (Modifier) -> Unit, r: @Composable (Modifier) -> Unit -> Row(m.fillMaxWidth(), Arrangement.spacedBy(12.dp)) { l(Modifier.weight(1f).fillMaxHeight()); r(Modifier.weight(1f).fillMaxHeight()) } }
    val hot = (h.coolant ?: 0) >= 110
    val weak = h.volts != null && h.running && h.volts < 13f || h.volts != null && !h.running && h.volts < 11.8f
    row({ Scale("Engine heat", h.coolant?.let { config.temp(it.toFloat()) }, if (hot) "Too hot" else if (h.coolant == null) null else if (h.coolant < 70) "Warming up" else "Normal", h.coolant?.toFloat(), 30f, 130f, 75f..105f, if (hot) c.danger else null, it) }) {
        Scale("Fuel tank", h.fuelPercent?.toString(), h.fuelPercent?.let { if (it < 12) "Running low" else null }, h.fuelPercent?.toFloat(), 0f, 100f, null, if ((h.fuelPercent ?: 100) < 12) amber() else null, it, "%", true)
    }
    row({ Scale("Battery", h.volts?.let { "%.1f".format(it) }, if (h.volts == null) null else if (weak) (if (h.running) "Not charging" else "Weak") else if (h.running) "Charging" else "Good", h.volts, 10f, 16f, if (h.running) 13.2f..14.9f else 12.2f..13f, if (weak) c.danger else null, it, "V") }) {
        Scale("This drive", h.kmPerLitre?.let { "%.1f".format(it) }, h.litresPerHour?.let { "${"%.1f".format(it)} L/h now" }, h.kmPerLitre, 0f, 30f, null, null, it, "km/L", true)
    }
}

@Composable
private fun Scale(name: String, value: String?, note: String?, at: Float?, from: Float, to: Float, good: ClosedFloatingPointRange<Float>?, alarm: Color?, modifier: Modifier, unit: String = "", fills: Boolean = false) = BoxWithConstraints(modifier.pane().padding(horizontal = 16.dp, vertical = 12.dp)) {
    val t = LocalHelm.current
    val c = t.colors
    val tight = maxWidth < 190.dp
    val big = (maxHeight.value * 0.32f).coerceIn(28f, 56f)
    val shown by animateFloatAsState(((at ?: from) - from) / (to - from), if (LocalMotion.current) tween(600) else snap(), label = name)
    Column(Modifier.fillMaxSize(), Arrangement.SpaceBetween) {
        Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(6.dp), Alignment.CenterVertically) {
            HText(name, t.label(if (tight) 17.sp else 19.sp), Modifier.weight(1f))
            if (value != null && note != null) HText(note, t.label(if (tight) 15.sp else 17.sp, alarm ?: c.muted))
        }
        Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(5.dp), Alignment.Bottom) {
            if (value == null) HText("Not told by this car", t.label(18.sp), maxLines = 2)
            else {
                Plain(value, t.title(big.sp, alarm ?: c.text))
                if (unit.isNotEmpty()) Plain(unit, t.label((big * 0.42f).coerceAtLeast(17f).sp), Modifier.padding(bottom = (big * 0.13f).dp))
            }
        }
        Dial(Modifier.fillMaxWidth().height(22.dp)) {
            val y = size.height * 0.62f
            val thick = 6.dp.toPx()
            fun x(f: Float) = size.width * f.coerceIn(0f, 1f)
            onDrawBehind {
                drawRoundRect(c.text.copy(alpha = 0.12f), Offset(0f, y - thick / 2), Size(size.width, thick), CornerRadius(thick / 2))
                good?.let { g -> val l = x((g.start - from) / (to - from)); drawRoundRect(c.primary.copy(alpha = 0.45f), Offset(l, y - thick / 2), Size(x((g.endInclusive - from) / (to - from)) - l, thick), CornerRadius(thick / 2)) }
                if (at != null) {
                    if (fills) drawRoundRect(alarm ?: c.primary, Offset(0f, y - thick / 2), Size(x(shown).coerceAtLeast(thick), thick), CornerRadius(thick / 2))
                    val p = x(shown).coerceIn(3.dp.toPx(), size.width - 3.dp.toPx())
                    drawPath(Path().apply { moveTo(p, y - thick * 0.75f); lineTo(p - 6.dp.toPx(), 0f); lineTo(p + 6.dp.toPx(), 0f); close() }, alarm ?: c.text)
                }
            }
        }
    }
}

/** The warning lamps of a dashboard, dark until the car says otherwise. */
@Composable
private fun Lamps(h: Health) {
    val t = LocalHelm.current
    val c = t.colors
    val codes = h.codes
    Row(Modifier.fillMaxWidth().heightIn(min = 74.dp).pane().padding(horizontal = 20.dp, vertical = 8.dp), Arrangement.spacedBy(18.dp), Alignment.CenterVertically) {
        listOf(
            Triple(Icon.Engine, "Engine light", if (h.warning) amber() else null),
            Triple(Icon.Battery, "Battery warning", if (h.volts != null && h.running && h.volts < 13f) c.danger else null),
            Triple(Icon.Storm, "Heat warning", if ((h.coolant ?: 0) >= 110) c.danger else null),
            Triple(Icon.Fuel, "Fuel warning", if ((h.fuelPercent ?: 100) < 12) amber() else null),
        ).forEach { (icon, name, lit) -> HelmIcon(if (icon == Icon.Storm) Icon.Gauge else icon, lit ?: c.text.copy(alpha = 0.22f), 38.dp, description = if (lit != null) name else null) }
        Spacer(Modifier.width(1.dp).height(38.dp).background(c.text.copy(alpha = 0.14f)))
        Column(Modifier.weight(1f)) {
            HText(when {
                codes == null -> "Fault codes not read yet"
                codes.isEmpty() -> if (h.warning) "The engine light is on, without a code" else "No problems found"
                codes.size == 1 -> "1 problem found"
                else -> "${codes.size} problems found"
            }, t.body(22.sp, if (codes.isNullOrEmpty() && !h.warning) c.text else amber()), maxLines = 2)
            if (codes == null && h.from == Teller.Readout) HText("Run a check in CarReadout", t.label(17.sp))
        }
        h.score?.let { Column(horizontalAlignment = Alignment.End) { Plain("$it", t.title(34.sp)); HText("Health out of 100", t.label(16.sp)) } }
    }
}

@Composable
private fun Codes(h: Health) {
    val t = LocalHelm.current
    if (h.codes.isNullOrEmpty()) return
    Group {
        h.codes.forEach { code ->
            Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 14.dp), Arrangement.spacedBy(20.dp), Alignment.CenterVertically) {
                Plain(code, t.title(26.sp), Modifier.widthIn(min = 92.dp)); HText(h.words[code] ?: Obd.meaning(code), t.body(21.sp), Modifier.weight(1f), maxLines = 3)
            }
        }
    }
}

/** Nothing to read yet. One sentence says why, and one button does something about it. */
@Composable
private fun Waiting(h: Health, sister: Sister, config: HelmConfig, a: EngineActions) = BoxWithConstraints(Modifier.fillMaxSize().padding(bottom = 16.dp), Alignment.Center) {
    val t = LocalHelm.current
    val c = t.colors
    val own = sister != Sister.Ready && config.adapter != null
    val low = maxHeight < 420.dp
    Column(Modifier.fillMaxSize().pane().padding(24.dp), Arrangement.spacedBy(10.dp, Alignment.CenterVertically), Alignment.CenterHorizontally) {
        Spacer(Modifier.widthIn(max = 620.dp).fillMaxWidth().weight(1f, false).height(if (low) 120.dp else 240.dp).kept(24.dp).drawWithCache {
            val o = Offset(size.width / 2, size.height / 2)
            val long = minOf(size.width * 0.96f, size.height * 2.0f)
            val car = still("engine waits", t, 24 * density) {
                pool(o, long * 0.55f, c.secondary.copy(alpha = if (c.isLight) 0.3f else 0.5f), 0.5f)
                rotate(90f, o) { CarTop(o, long, t.look.paint, t.look.signs).draw(this, false) }
            }
            onDrawBehind { car() }
        })
        val (head, line) = when {
            sister == Sister.Ready || own -> when (h.link) {
                LinkState.Looking -> "Connecting to your car" to "This takes a few seconds"
                LinkState.NoAnswer -> "Your car doesn't answer" to "Is the adapter plugged in, and the ignition on?"
                else -> "Not connected to your car" to "The engine, battery and fuel show here once the adapter answers"
            }
            sister == Sister.Old -> "CarReadout needs an update" to "The newer one can show your car's values here"
            sister == Sister.Refused -> "CarReadout can't share with this test version" to "CarReadout is fine. It shares its values only with the released Dashscape."
            sister == Sister.NoAdapter -> "One step left, in CarReadout" to "Connect your adapter there once. After that the values come here by themselves."
            BuildConfig.PLAY -> "See what your engine is doing" to "A small OBD2 Bluetooth plug (ELM327) under the dashboard"
            else -> "See what your engine is doing" to "CarReadout reads your car through a small OBD2 plug, and its values show here without opening it"
        }
        HText(head, t.title(32.sp), Modifier.padding(top = 8.dp), maxLines = 2, align = TextAlign.Center)
        HText(line, t.label(21.sp), Modifier.widthIn(max = 620.dp), maxLines = 3, align = TextAlign.Center)
        Row(Modifier.padding(top = 8.dp), Arrangement.spacedBy(12.dp)) {
            when {
                sister == Sister.Ready -> { if (h.link != LinkState.Looking) PillButton("Try again", primary = true, onClick = a::retry); PillButton("Open CarReadout", onClick = a::readout) }
                own -> PillButton("Change the adapter", onClick = a::pickAdapter)
                sister == Sister.Old -> { if (!BuildConfig.PLAY) PillButton("Get the update", primary = true, onClick = a::getReadout); PillButton("Open CarReadout", onClick = a::readout) }
                sister == Sister.Refused || sister == Sister.NoAdapter -> PillButton("Open CarReadout", primary = true, onClick = a::readout)
                BuildConfig.PLAY -> PillButton("Connect an adapter", primary = true, onClick = a::pickAdapter)
                else -> { PillButton("Get CarReadout", primary = true, onClick = a::readout); PillButton("Use only an adapter", onClick = a::pickAdapter) }
            }
        }
    }
}
