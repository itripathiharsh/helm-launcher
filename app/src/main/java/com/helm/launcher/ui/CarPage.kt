package com.helm.launcher.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.layout.Spacer
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.drawscope.rotate
import com.helm.launcher.theme.kept
import com.helm.launcher.theme.still
import com.helm.launcher.data.CarBook
import com.helm.launcher.data.Drive
import com.helm.launcher.data.HelmConfig
import com.helm.launcher.data.PaperKind
import com.helm.launcher.data.Papers
import com.helm.launcher.data.Service
import com.helm.launcher.data.Words
import com.helm.launcher.system.Health
import com.helm.launcher.system.LinkState
import com.helm.launcher.theme.LocalHelm
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import kotlin.math.roundToInt

private fun day(at: Long) = SimpleDateFormat("d MMM", Words.locale).format(Date(at))
private fun money(v: Double) = CarBook.currency() + if (v == 0.0 || v >= 100) "%,.0f".format(v) else "%.2f".format(v)
private fun span(ms: Long): String = (ms / 60_000).let { m -> if (m < 60) "$m min" else if (m % 60 == 0L) "${m / 60} h" else "${m / 60} h ${m % 60} min" }

/** Who drives, how far, what it costs, and when the garage is due. */
@Composable
fun CarPage(config: HelmConfig, trips: List<Drive>, a: SettingsActions, health: Health = Health(), now: Long = System.currentTimeMillis()) {
    val t = LocalHelm.current
    val c = t.colors
    val today = remember(now / 60_000) { CarBook.startOfDay(now) }
    fun far(m: Double) = config.distance(m).let { (v, u) -> "$v $u" }
    val best = CarBook.mileage(config.fills, trips)
    val month = CarBook.sum(trips, CarBook.startOfMonth(now))
    val spent = config.fills.filter { it.at >= CarBook.startOfMonth(now) }.sumOf { it.cost }

    // The car, and under it what it did.
    Column(Modifier.fillMaxWidth().pane().padding(horizontal = 24.dp, vertical = 16.dp)) {
        Spacer(Modifier.fillMaxWidth().height(170.dp).kept(24.dp).drawWithCache {
            val o = Offset(size.width / 2, size.height / 2)
            val long = minOf(size.width * 0.9f, size.height * 2.1f)
            val car = still("my car", t, 24 * density) {
                pool(o, long * 0.6f, c.secondary.copy(alpha = if (c.isLight) 0.3f else 0.5f), 0.45f)
                rotate(90f, o) { CarTop(o, long, t.look.paint, t.look.signs).draw(this, false) }
            }
            onDrawBehind { car() }
        })
        Row(Modifier.fillMaxWidth().padding(top = 8.dp), Arrangement.spacedBy(16.dp)) {
            @Composable fun Figure(v: String, name: String, plain: Boolean = false) = Column(Modifier.weight(1f)) { if (plain) Plain(v, t.title(30.sp)) else HText(v, t.title(30.sp)); HText(name, t.label(17.sp), maxLines = 2) }
            Figure(far(CarBook.sum(trips, today).meters), "today"); Figure(far(month.meters), "this month")
            Figure(money(spent), "fuel this month", true); Figure(if (best.isEmpty()) "–" else "%.1f".format(best[0].kmPerLitre), "km per litre", true)
        }
    }
    Halves({
        HealthPart(config, health, a)
        Group("Trips") {
            if (trips.isEmpty()) SettingRow("No drives yet", "They appear here by themselves, starting with the next one")
            else {
                Week(trips, today, config)
                var all by remember { mutableStateOf(false) }
                trips.asReversed().take(if (all) 40 else 3).forEach { d ->
                    fun at(ms: Long) = SimpleDateFormat(if (config.clock24h) "HH:mm" else "h:mm a", Words.locale).format(Date(ms))
                    SettingRow("${day(d.start)}, ${at(d.start)} – ${at(d.end)}", listOf(span(d.end - d.start), "${(d.maxMps * config.speedUnit.perMps).roundToInt()} ${config.speedUnit.label} top").joinToString(" · ") { Words.tr(it) }, plain = true) { HText(far(d.meters), t.title(24.sp)) }
                }
                var sure by remember { mutableStateOf(false) }
                Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp), Arrangement.spacedBy(10.dp)) {
                    if (sure) { PillButton("Yes, delete them", icon = Icon.Trash, danger = true) { sure = false; a.clearTrips() }; PillButton("Keep them") { sure = false } }
                    else { if (trips.size > 3) PillButton(if (all) "Show fewer" else "Show more") { all = !all }; PillButton("Delete all", icon = Icon.Trash, danger = true) { sure = true } }
                }
            }
            ToggleRow("Keep my trips", "All of it stays on this unit", config.keepTrips) { on -> a.change { it.copy(keepTrips = on) } }
            ToggleRow("Save my parking spot by itself", null, config.autoPark) { on -> a.change { it.copy(autoPark = on) } }
        }
        Group("Drivers") {
            if (config.drivers.isEmpty()) Link("Share the car?", "A second driver gets their own themes, places, people and songs", "Add a driver", onClick = a::editDrivers)
            else {
                Column(Modifier.padding(12.dp)) { Segments(config.drivers.mapIndexed { i, d -> i to d.name }, config.driver, plain = true) { a.useDriver(it) } }
                Link("Names", null, "Edit", onClick = a::editDrivers)
            }
        }
    }) {
        ServicePart(config, trips, a, now)
        Group("Fuel log", trailing = { PillButton("Add fuel", icon = Icon.Plus, primary = true, onClick = a::addFuel) }) {
            if (best.isEmpty()) SettingRow("Mileage", "Save two full tanks and it appears here")
            else if (best[0].costPerKm > 0) SettingRow("Cost", null) { Plain("${money(best[0].costPerKm)} ${Words.tr("per km")}", t.title(24.sp)) }
            config.fills.asReversed().take(5).forEach { f ->
                SettingRow(day(f.at), listOfNotNull("${"%.1f".format(f.litres)} L".takeIf { f.litres > 0 }, f.odo?.let { "$it km" }, "Full tank".takeIf { f.full }).joinToString(" · ") { Words.tr(it) }, plain = true) {
                    if (f.cost > 0) Plain(money(f.cost), t.title(24.sp))
                    IconButton(Icon.Trash, "Delete this fuel entry", iconSize = 26.dp, tint = c.muted) { a.change { it.copy(fills = it.fills - f) } }
                }
            }
        }
        PapersPart(config, a, now)
    }
}

@Composable
private fun ServicePart(config: HelmConfig, trips: List<Drive>, a: SettingsActions, now: Long) {
    val t = LocalHelm.current
    val c = t.colors
    val km = CarBook.odometer(config.odo, trips)
    val s = config.service
    val due = CarBook.due(s, km)
    Group("Service") {
        if (due != null) {
            val over = due.km <= 0 || due.at < now
            val days = ((due.at - now) / CarBook.DAY).toInt()
            // Whichever comes first is what counts, so the bar shows that one.
            val used = maxOf(if (due.km == Int.MAX_VALUE) 0f else 1f - due.km / (s.everyKm).toFloat(), 1f - (due.at - now) / (due.at - s.lastAt).coerceAtLeast(1).toFloat()).coerceIn(0f, 1f)
            Column(Modifier.fillMaxWidth().padding(12.dp), Arrangement.spacedBy(8.dp)) {
                HText(if (over) "Due now" else if (due.km == Int.MAX_VALUE) "$days days left" else "${due.km} km left", t.title(32.sp, if (over) c.danger else c.text))
                Spacer(Modifier.fillMaxWidth().height(8.dp).drawBehind {
                    val r = CornerRadius(size.height / 2)
                    drawRoundRect(c.text.copy(alpha = 0.12f), cornerRadius = r); drawRoundRect(if (over) c.danger else c.primary, size = Size((size.width * used).coerceAtLeast(size.height), size.height), cornerRadius = r)
                })
                HText("or by ${SimpleDateFormat("d MMM yyyy", Words.locale).format(Date(due.at))}", t.label())
            }
        }
        Link("Last service", if (due == null) "Tap on the day of a service, and Dashscape reminds you of the next one" else day(s.lastAt), "Done today", plain = due != null) { a.change { it.copy(service = Service(s.everyKm, s.everyMonths, System.currentTimeMillis(), km ?: 0)) } }
        Link("Car's km", if (km == null) "Needed to remind you by distance" else "$km km", if (km == null) "Set km" else "Edit", onClick = a::setOdo)
        Stepper("Every", null, "${s.everyKm} km", { a.change { it.copy(service = s.copy(everyKm = (s.everyKm - 1000).coerceAtLeast(1000))) } }) { a.change { it.copy(service = s.copy(everyKm = (s.everyKm + 1000).coerceAtMost(40_000))) } }
        Stepper("Or after", null, "${s.everyMonths} months", { a.change { it.copy(service = s.copy(everyMonths = (s.everyMonths - 1).coerceAtLeast(1))) } }) { a.change { it.copy(service = s.copy(everyMonths = (s.everyMonths + 1).coerceAtMost(36))) } }
    }
}

/** The last seven days, today on the right. */
@Composable
private fun Week(trips: List<Drive>, today: Long, config: HelmConfig) {
    val t = LocalHelm.current
    val c = t.colors
    val days = remember(trips, today) {
        (6 downTo 0).map { back ->
            val from = Calendar.getInstance().apply { timeInMillis = today; add(Calendar.DAY_OF_YEAR, -back) }.timeInMillis
            val to = Calendar.getInstance().apply { timeInMillis = from; add(Calendar.DAY_OF_YEAR, 1) }.timeInMillis
            from to trips.filter { it.end in from until to }.sumOf { it.meters }
        }
    }
    val most = days.maxOf { it.second }.coerceAtLeast(1.0)
    Row(Modifier.fillMaxWidth().height(150.dp).padding(horizontal = 12.dp, vertical = 8.dp), Arrangement.spacedBy(10.dp), Alignment.Bottom) {
        days.forEachIndexed { i, (from, m) ->
            Column(Modifier.weight(1f).fillMaxHeight(), Arrangement.spacedBy(4.dp, Alignment.Bottom), Alignment.CenterHorizontally) {
                if (m > 0) Plain(config.distance(m).first, t.body(17.sp, c.muted))
                Box(Modifier.fillMaxWidth().height(4.dp + 76.dp * (m / most).toFloat()).background(if (i == 6) c.primary else c.text.copy(alpha = if (m > 0) 0.28f else 0.10f), t.copy(radius = 8f).smallShape))
                Plain(SimpleDateFormat("EEE", Words.locale).format(Date(from)), t.body(17.sp, if (i == 6) c.text else c.muted))
            }
        }
    }
}

/** What must be renewed, and what is left on the FASTag. */
@Composable
private fun PapersPart(config: HelmConfig, a: SettingsActions, now: Long) {
  Group("Car papers") {
    PaperKind.entries.forEach { kind ->
        val p = config.papers.firstOrNull { it.kind == kind }
        val left = p?.let { Papers.daysLeft(it.until, now) }
        val soon = left != null && left <= 30
        Link(kind.title, when {
            p == null || left == null -> "Reminds you before it runs out"
            left < 0 -> "It has run out"
            left == 0 -> "Valid until today"
            else -> "Valid until ${SimpleDateFormat("d MMM yyyy", Words.locale).format(Date(Papers.millis(p.until)))}"
        }, if (p == null) "Set" else "Edit", icon = Icon.Sos.takeIf { soon }, urgent = soon) { a.editPaper(kind) }
    }
    val tag = config.tag
    Link(
        if (tag == null) "FASTag" else "FASTag: ${money(tag.balance)}",
        if (tag == null) "Reminds you when it gets low" else "As of ${day(tag.at)}. Reminds you below ${money(tag.low.toDouble())}.",
        if (tag == null) "Set" else "Edit", icon = Icon.Sos.takeIf { tag?.isLow == true }, urgent = tag?.isLow == true, onClick = a::editTag,
    )
  }
}

/** What the car's own computer says, in short. The whole of it has a page of its own. */
@Composable
private fun HealthPart(config: HelmConfig, h: Health, a: SettingsActions) {
    val t = LocalHelm.current
    val c = t.colors
    Group("Car health") {
        if (h.link == LinkState.On) {
            val codes = h.codes
            Row(Modifier.fillMaxWidth().padding(12.dp), Arrangement.spacedBy(16.dp)) {
                @Composable fun Value(title: String, v: String?) = Column(Modifier.weight(1f)) { HText(v ?: "–", t.title(26.sp)); HText(title, t.label(17.sp)) }
                Value("Engine", h.coolant?.let { config.temp(it.toFloat()) }); Value("Battery", h.volts?.let { "${"%.1f".format(it)} V" }); Value("Fuel tank", h.fuelPercent?.let { "$it%" })
            }
            val bad = h.warning || !codes.isNullOrEmpty()
            Link(if (h.demo) "Demo car, not yours" else when { codes.isNullOrEmpty() -> if (h.warning) "The engine light is on, without a code" else if (codes == null) "Fault codes not read yet" else "No problems found"; codes.size == 1 -> "1 problem found"; else -> "${codes.size} problems found" }, null, "See all", icon = Icon.Engine.takeIf { bad }, urgent = bad, onClick = a::openEngine)
        } else Link("Live engine page", if (a.hasEngine) "Not connected just now" else "Speed of the engine, heat, battery, fuel and fault codes", "Open", onClick = a::openEngine)
        a.hasReadout?.let { there -> Row(Modifier.fillMaxWidth().tap("CarReadout", onClick = a::readout).padding(12.dp), Arrangement.spacedBy(16.dp), Alignment.CenterVertically) {
            ReadoutIcon(50.dp)
            Column(Modifier.weight(1f)) { Plain("CarReadout", t.body()); HText(if (there) "Looks deeper into your car" else "Free, and brings your car's values here", t.label(), maxLines = 2) }
            HText(if (there) "Open" else "Take a look", t.body(20.sp, c.primary)); HelmIcon(Icon.Forward, c.muted, 22.dp)
        } }
        // CarReadout keeps its own adapter. This one is for a car without it.
        val adapter = config.adapter
        if (adapter != null) {
            Link(adapter.name, Words.tr(when (h.link) { LinkState.On -> if (h.running) "Connected, engine on" else "Connected, engine off"; LinkState.NoAnswer -> "No answer. Is it plugged in, and the ignition on?"; else -> "Not connected just now" }), "Change", plain = true, onClick = a::pickAdapter)
            Link("Forget this adapter", null, "Forget") { a.change { it.copy(adapter = null) } }
        } else if (a.hasReadout != true) Link(if (a.hasReadout == null) "Connect an adapter" else "Connect an adapter without it", "A small OBD2 Bluetooth plug (ELM327) under the dashboard", "Connect", onClick = a::pickAdapter)
    }
}
