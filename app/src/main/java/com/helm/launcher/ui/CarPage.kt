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
import com.helm.launcher.data.CarBook
import com.helm.launcher.data.Drive
import com.helm.launcher.data.HelmConfig
import com.helm.launcher.data.PaperKind
import com.helm.launcher.data.Papers
import com.helm.launcher.data.Service
import com.helm.launcher.data.Words
import com.helm.launcher.system.Health
import com.helm.launcher.system.LinkState
import com.helm.launcher.system.Obd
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
fun CarPage(config: HelmConfig, trips: List<Drive>, a: SettingsActions, health: Health = Health(), now: Long = System.currentTimeMillis()) = Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
    val t = LocalHelm.current
    val today = remember(now / 60_000) { CarBook.startOfDay(now) }
    fun far(m: Double) = config.distance(m).let { (v, u) -> "$v $u" }

    SectionTitle("Drivers")
    if (config.drivers.isEmpty()) SettingRow("Share the car?", "Give a second driver their own themes, places, people and songs") { PillButton("Add a driver", icon = Icon.Plus, onClick = a::editDrivers) }
    else ChoiceRow {
        config.drivers.forEachIndexed { i, d -> Choice(d.name, i == config.driver, icon = Icon.Person) { a.useDriver(i) } }
        PillButton("Edit", icon = Icon.Edit, onClick = a::editDrivers)
    }

    SectionTitle("Trips")
    val day = CarBook.sum(trips, today)
    val month = CarBook.sum(trips, CarBook.startOfMonth(now))
    Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp), Arrangement.spacedBy(24.dp)) {
        listOf("Today" to day, "This month" to month).forEach { (title, s) ->
            Column(Modifier.weight(1f), Arrangement.spacedBy(2.dp)) { Label(title); HText(far(s.meters), t.title(34.sp)); HText(span(s.movingMs), t.label()) }
        }
        Column(Modifier.weight(1f), Arrangement.spacedBy(2.dp)) {
            val spent = config.fills.filter { it.at >= CarBook.startOfMonth(now) }.sumOf { it.cost }
            Label("Fuel this month"); Plain(money(spent), t.title(34.sp))
        }
    }
    if (trips.isEmpty()) HText("Your drives appear here by themselves, starting with the next one.", t.label(), Modifier.padding(12.dp), maxLines = 2)
    else {
        Week(trips, today, config)
        var all by remember { mutableStateOf(false) }
        trips.asReversed().take(if (all) 40 else 4).forEach { d ->
            fun at(ms: Long) = SimpleDateFormat(if (config.clock24h) "HH:mm" else "h:mm a", Words.locale).format(Date(ms))
            SettingRow("${day(d.start)}, ${at(d.start)} – ${at(d.end)}", listOf(far(d.meters), span(d.end - d.start), "${(d.maxMps * config.speedUnit.perMps).roundToInt()} ${config.speedUnit.label} top").joinToString(" · ") { Words.tr(it) }, plain = true)
        }
        Row(Modifier.padding(horizontal = 12.dp), Arrangement.spacedBy(10.dp)) {
            if (trips.size > 4) PillButton(if (all) "Show fewer" else "Show more") { all = !all }
            var sure by remember { mutableStateOf(false) }
            if (sure) { PillButton("Yes, delete them", icon = Icon.Trash, danger = true) { sure = false; a.clearTrips() }; PillButton("Keep them") { sure = false } }
            else PillButton("Delete all trips", icon = Icon.Trash, danger = true) { sure = true }
        }
    }
    ToggleRow("Keep my trips", "Distance, times, and where each drive started and ended. All of it stays on this unit.", config.keepTrips) { on -> a.change { it.copy(keepTrips = on) } }
    ToggleRow("Save my parking spot by itself", "When a drive ends, Dashscape remembers where the car is", config.autoPark) { on -> a.change { it.copy(autoPark = on) } }

    SectionTitle("Fuel log")
    val best = CarBook.mileage(config.fills, trips)
    SettingRow(
        if (best.isEmpty()) "Mileage" else "${"%.1f".format(best[0].kmPerLitre)} km per litre",
        if (best.isEmpty()) "Save two full tanks and it appears here" else if (best[0].costPerKm > 0) "${money(best[0].costPerKm)} per km" else null,
    ) { PillButton("Add fuel", icon = Icon.Fuel, primary = true, onClick = a::addFuel) }
    config.fills.asReversed().take(5).forEach { f ->
        SettingRow(day(f.at), listOfNotNull(money(f.cost).takeIf { f.cost > 0 }, "${"%.1f".format(f.litres)} L".takeIf { f.litres > 0 }, f.odo?.let { "$it km" }, "Full tank".takeIf { f.full }).joinToString(" · ") { Words.tr(it) }, plain = true) {
            IconButton(Icon.Trash, "Delete this fuel entry", tint = t.colors.muted) { a.change { c -> c.copy(fills = c.fills - f) } }
        }
    }

    PapersPart(config, a, now)
    HealthPart(config, health, a)
    a.hasReadout?.let { there ->
        SettingRow("CarReadout", if (there) "Looks deeper into your car. Dashscape lets go of the adapter while it is open." else "A free app that looks deeper into your car: fault codes, live values, and checks for a used or new car") {
            ReadoutIcon(56.dp)
            PillButton(if (there) "Open" else "Take a look", icon = if (there) null else Icon.Info, onClick = a::readout)
        }
    }

    SectionTitle("Service")
    val km = CarBook.odometer(config.odo, trips)
    SettingRow("Car's km", if (km == null) "Needed to remind you by distance" else "$km km") { PillButton(if (km == null) "Set" else "Edit", icon = Icon.Edit, onClick = a::setOdo) }
    val s = config.service
    Stepper("Every", "Distance between two services", "${s.everyKm} km", { a.change { it.copy(service = s.copy(everyKm = (s.everyKm - 1000).coerceAtLeast(1000))) } }) { a.change { it.copy(service = s.copy(everyKm = (s.everyKm + 1000).coerceAtMost(40_000))) } }
    Stepper("Or after", "Whichever comes first", "${s.everyMonths} months", { a.change { it.copy(service = s.copy(everyMonths = (s.everyMonths - 1).coerceAtLeast(1))) } }) { a.change { it.copy(service = s.copy(everyMonths = (s.everyMonths + 1).coerceAtMost(36))) } }
    val due = CarBook.due(s, km)
    SettingRow(
        "Last service", if (due == null) "Tap the button on the day of a service, and Dashscape reminds you of the next one" else listOfNotNull(
            Words.tr("Done on ${day(s.lastAt)}"), if (due.km <= 0 || due.at < now) Words.tr("Due now") else listOfNotNull(Words.tr("${due.km} km left").takeIf { due.km != Int.MAX_VALUE }, Words.tr("due by ${day(due.at)}")).joinToString(", "),
        ).joinToString(" · "), plain = due != null,
    ) { PillButton("Done today", icon = Icon.Check) { a.change { it.copy(service = Service(s.everyKm, s.everyMonths, System.currentTimeMillis(), km ?: 0)) } } }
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
    SectionTitle("Car papers")
    PaperKind.entries.forEach { kind ->
        val p = config.papers.firstOrNull { it.kind == kind }
        val left = p?.let { Papers.daysLeft(it.until, now) }
        SettingRow(kind.title, when {
            p == null || left == null -> "Enter the date once, and Dashscape reminds you before it runs out"
            left < 0 -> "It has run out"
            left == 0 -> "Valid until today"
            else -> "Valid until ${SimpleDateFormat("d MMM yyyy", Words.locale).format(Date(Papers.millis(p.until)))}"
        }) {
            if (left != null && left <= 30) HelmIcon(Icon.Sos, LocalHelm.current.colors.danger, 34.dp, description = "Runs out soon")
            PillButton(if (p == null) "Set" else "Edit", icon = Icon.Edit) { a.editPaper(kind) }
        }
    }
    val tag = config.tag
    SettingRow(
        if (tag == null) "FASTag" else "FASTag: ${money(tag.balance)}",
        if (tag == null) "Dashscape reminds you when it gets low. Bank messages about tolls keep it up to date, if this unit gets them." else "As of ${day(tag.at)}. Reminds you below ${money(tag.low.toDouble())}.",
    ) {
        if (tag?.isLow == true) HelmIcon(Icon.Sos, LocalHelm.current.colors.danger, 34.dp, description = "Runs out soon")
        PillButton(if (tag == null) "Set" else "Edit", icon = Icon.Edit, onClick = a::editTag)
    }
}

/** What the car's own computer says through an adapter. */
@Composable
private fun HealthPart(config: HelmConfig, h: Health, a: SettingsActions) {
    val t = LocalHelm.current
    SectionTitle("Car health")
    val adapter = config.adapter
    if (adapter == null) return SettingRow("Plug-in car reader", "Shows engine warnings, real fuel use and the battery. Needs an OBD2 Bluetooth adapter (ELM327) in the socket under the dashboard. Most cars since 2010 have one.") { PillButton("Connect", icon = Icon.Plus, onClick = a::pickAdapter) }
    SettingRow(adapter.name, Words.tr(when (h.link) {
        LinkState.On -> if (h.running) "Connected, engine on" else "Connected, engine off"
        LinkState.NoAnswer -> "No answer. Is it plugged in, and the ignition on?"
        else -> "Connecting…"
    }), plain = true) { PillButton("Change", icon = Icon.Edit, onClick = a::pickAdapter); PillButton("Forget") { a.change { it.copy(adapter = null) } } }
    if (h.link != LinkState.On) return
    Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp), Arrangement.spacedBy(24.dp)) {
        @Composable fun Value(title: String, v: String?) = Column(Modifier.weight(1f), Arrangement.spacedBy(2.dp)) { Label(title); HText(v ?: "–", t.title(30.sp)) }
        Value("Engine", h.coolant?.let { config.temp(it.toFloat()) })
        Value("Battery", h.volts?.let { "${"%.1f".format(it)} V" })
        Value("This drive", h.kmPerLitre?.let { "${"%.1f".format(it)} km/L" })
        Value("Fuel tank", h.fuelPercent?.let { "$it%" })
    }
    val codes = h.codes
    if (codes == null) return
    if (codes.isEmpty()) return SettingRow("No problems found", if (h.warning) "But the engine light is on. A garage can read more." else "The car's computer has nothing to report") { HelmIcon(Icon.Check, t.colors.primary, 40.dp, Modifier.padding(18.dp), "Ready") }
    codes.forEach { c -> SettingRow(c, Obd.meaning(c)) { HelmIcon(Icon.Engine, t.colors.danger, 36.dp) } }
    HText("Show these codes to your garage. Dashscape only reads the car and never changes anything in it.", t.label(), Modifier.padding(horizontal = 12.dp), maxLines = 3)
}
