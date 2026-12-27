package com.helm.launcher.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.helm.launcher.data.DriverSlot
import com.helm.launcher.data.Fill
import com.helm.launcher.data.HelmConfig
import com.helm.launcher.data.Odo
import com.helm.launcher.map.LatLng
import com.helm.launcher.system.DriveState
import com.helm.launcher.system.Reach
import com.helm.launcher.theme.LocalHelm
import java.util.Locale

/** Everything a caller is asked for in an emergency, large enough to read out under stress. */
@Composable
fun SosSheet(drive: DriveState, look: suspend (LatLng) -> String?, onCall: () -> Unit, onSend: (String) -> Unit, onClose: () -> Unit) = Sheet("Emergency", onClose, wide = true) {
    val t = LocalHelm.current
    val c = t.colors
    Row(Modifier.fillMaxWidth().height(if (LocalConfiguration.current.screenHeightDp < 540) 80.dp else 108.dp).tap("Call 112", onClick = onCall).background(Color(0xFFC62B2B), t.smallShape), Arrangement.spacedBy(18.dp, Alignment.CenterHorizontally), Alignment.CenterVertically) {
        HelmIcon(Icon.Phone, Color.White, 44.dp); HText("Call 112", t.title(36.sp, Color.White))
    }
    HText("Opens your phone app with 112 ready. Press call there.", t.label(), Modifier.padding(horizontal = 12.dp), maxLines = 2)
    val here = if (drive.lat != null && drive.lon != null) LatLng(drive.lat, drive.lon) else null
    if (here == null) return@Sheet HText("Helm can't tell where you are yet", t.body(24.sp), Modifier.padding(12.dp), maxLines = 2)
    val address by produceState<String?>(null, here.lat.toInt(), here.lon.toInt()) { value = look(here) }
    Column(Modifier.fillMaxWidth().background(c.surfaceHigh.copy(alpha = 0.6f), t.smallShape).padding(20.dp), Arrangement.spacedBy(8.dp)) {
        Label(if (drive.speedMps != null) "You are here. Read this out." else "Your last known place. It may be old.")
        address?.let { Plain(it, t.title(28.sp), maxLines = 3) }
        Plain(String.format(Locale.ROOT, "%.5f, %.5f", here.lat, here.lon), if (address == null) t.title(34.sp) else t.body(26.sp))
    }
    PillButton("Send my location to someone", Modifier.fillMaxWidth(), Icon.Share) { onSend(Reach.here(here.lat, here.lon)) }
}

@Composable
fun ShareSheet(k: Cockpit, text: String, onClose: () -> Unit) = Sheet("Share my arrival time", onClose, text) {
    k.config.people.filter { it.isSet }.forEach { p -> NameRow(Icon.Person, p.name) { onClose(); k.write(p, text) } }
    MenuRow(Icon.Share, "Someone else") { onClose(); k.share(text) }
    if (k.config.people.any { it.isSet }) HText("WhatsApp opens with the text ready. You press send.", LocalHelm.current.label(), Modifier.padding(12.dp), maxLines = 2)
}

@Composable
private fun NameRow(icon: Icon, name: String, on: Boolean = false, onClick: () -> Unit) {
    val t = LocalHelm.current
    Row(Modifier.fillMaxWidth().heightIn(min = 76.dp).tap(name, onClick = onClick).padding(horizontal = 12.dp), Arrangement.spacedBy(20.dp), Alignment.CenterVertically) {
        HelmIcon(icon, t.colors.primary, 32.dp); Plain(name, t.body(24.sp), Modifier.weight(1f)); if (on) HelmIcon(Icon.Check, t.colors.primary, 34.dp, description = "Chosen")
    }
}

@Composable
fun WhoSheet(config: HelmConfig, onPick: (Int) -> Unit, onEdit: () -> Unit, onClose: () -> Unit) = Sheet("Who is driving?", onClose, "Changes the themes, places, people and songs") {
    config.drivers.forEachIndexed { i, d -> NameRow(Icon.Person, d.name, i == config.driver) { onPick(i); onClose() } }
    MenuRow(Icon.Edit, "Edit drivers", onClick = onEdit)
}

@Composable
fun DriversSheet(config: HelmConfig, onSave: ((HelmConfig) -> HelmConfig) -> Unit, onRemove: (Int) -> Unit, onClose: () -> Unit) {
    val first = config.drivers.isEmpty()
    var names by remember(config.drivers.size) { mutableStateOf(if (first) listOf("", "") else config.drivers.map { it.name }) }
    var leaving by remember(config.drivers.size) { mutableStateOf<Int?>(null) }
    fun save() {
        val clean = names.map { it.trim() }
        if (first) { if (clean.all { it.isNotEmpty() }) onSave { it.copy(drivers = clean.map { n -> DriverSlot(n) }, driver = 0) } }
        else onSave { c -> c.copy(drivers = clean.mapIndexedNotNull { i, n -> (c.drivers.getOrNull(i) ?: DriverSlot("")).let { d -> d.copy(name = n.ifEmpty { d.name }) }.takeIf { it.name.isNotEmpty() } }) }
        onClose()
    }
    Sheet("Drivers", ::save, if (first) "The first one keeps everything you have now. The second starts with the same look and an empty list of places, people and songs." else "Each driver has their own themes, places, people and songs.", wide = true) {
        val out = leaving
        if (out != null) {
            HText("Remove ${config.drivers[out].name}? Their places, people and songs go too.", LocalHelm.current.body(24.sp), Modifier.padding(12.dp), maxLines = 3)
            Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(10.dp, Alignment.End)) {
                PillButton("Cancel") { leaving = null }
                PillButton("Remove", icon = Icon.Trash, danger = true) { leaving = null; onRemove(out) }
            }
            return@Sheet
        }
        names.forEachIndexed { i, n ->
            Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(10.dp), Alignment.CenterVertically) {
                TextEntry(n, if (first && i == 0) "Your name" else "Name", Modifier.weight(1f), focus = first && i == 0) { v -> names = names.toMutableList().also { it[i] = v.take(20) } }
                if (!first && i < config.drivers.size) IconButton(Icon.Trash, "Remove this driver", tint = LocalHelm.current.colors.danger) { leaving = i }
            }
        }
        Row(Modifier.fillMaxWidth().padding(top = 8.dp), Arrangement.spacedBy(10.dp, Alignment.End)) {
            if (!first && names.size < 4) PillButton("Add a driver", icon = Icon.Plus) { names = names + "" }
            PillButton("Save", icon = Icon.Check, primary = true, enabled = !first || names.all { it.isNotBlank() }, onClick = ::save)
        }
    }
}

private fun number(s: String) = s.replace(',', '.').toDoubleOrNull()

@Composable
fun FuelSheet(onSave: (Fill) -> Unit, onClose: () -> Unit) = Sheet("Add fuel", onClose, wide = true) {
    var cost by remember { mutableStateOf("") }
    var litres by remember { mutableStateOf("") }
    var odo by remember { mutableStateOf("") }
    var full by remember { mutableStateOf(true) }
    Pair3 {
        TextEntry(cost, "Paid", Modifier.weight(1f), focus = true, digits = true) { cost = it.take(8) }
        TextEntry(litres, "Litres", Modifier.weight(1f), digits = true) { litres = it.take(7) }
        TextEntry(odo, "Car's km (optional)", Modifier.weight(1.4f), digits = true) { v -> odo = v.filter(Char::isDigit).take(7) }
    }
    ToggleRow("The tank is full now", "Mileage is worked out from one full tank to the next", full) { full = it }
    Row(Modifier.fillMaxWidth(), Arrangement.End) {
        val f = Fill(System.currentTimeMillis(), number(cost) ?: 0.0, number(litres) ?: 0.0, odo.toIntOrNull(), full)
        PillButton("Save", icon = Icon.Check, primary = true, enabled = f.cost > 0 || f.litres > 0) { onSave(f); onClose() }
    }
}

@Composable
private fun Pair3(content: @Composable androidx.compose.foundation.layout.RowScope.() -> Unit) = Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(10.dp), Alignment.CenterVertically, content)

@Composable
fun OdoSheet(now: Int?, onSave: (Odo) -> Unit, onClose: () -> Unit) = Sheet("Car's km", onClose, "Type what the car's own counter shows. Helm adds every drive to it.") {
    var text by remember { mutableStateOf(now?.toString().orEmpty()) }
    TextEntry(text, "Km", Modifier.fillMaxWidth(), focus = true, digits = true) { v -> text = v.filter(Char::isDigit).take(7) }
    Row(Modifier.fillMaxWidth(), Arrangement.End) { PillButton("Save", icon = Icon.Check, primary = true, enabled = text.isNotEmpty()) { onSave(Odo(text.toInt(), System.currentTimeMillis())); onClose() } }
}
