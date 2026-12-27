package com.helm.launcher.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.helm.launcher.data.FormFactor
import com.helm.launcher.data.HelmConfig
import com.helm.launcher.data.LayoutPreset
import com.helm.launcher.data.Side
import com.helm.launcher.data.SpeedUnit
import com.helm.launcher.theme.LocalHelm
import com.helm.launcher.theme.Themes

/** Four short steps, each of which can be skipped. The theme changes live as soon as it is tapped. */
@Composable
fun SetupScreen(config: HelmConfig, form: FormFactor, night: Boolean, access: Access, actions: SettingsActions, startAt: Int = 0, onDone: () -> Unit) {
    val t = LocalHelm.current
    val c = t.colors
    var step by rememberSaveable { mutableStateOf(startAt) }
    // Run again later, the guide leaves your own layout alone unless you pick a new one.
    val again = remember { config.onboarded }
    var preset by rememberSaveable { mutableStateOf(if (again) null else LayoutPreset.Cockpit) }
    val last = 3
    Column(Modifier.fillMaxSize().padding(24.dp)) {
        Spacer(Modifier.fillMaxWidth().height(6.dp).drawBehind {
            val g = 8.dp.toPx()
            val w = (size.width - g * last) / (last + 1)
            for (i in 0..last) drawRoundRect(if (i <= step) c.primary else c.outline.copy(alpha = 0.5f), Offset(i * (w + g), 0f), Size(w, size.height), CornerRadius(size.height / 2))
        })
        key(step) {
            Column(Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()).padding(vertical = 20.dp), Arrangement.spacedBy(12.dp)) {
                when (step) {
                    0 -> {
                        HText("Where do you sit?", t.title(40.sp), Modifier.padding(horizontal = 12.dp), maxLines = 2)
                        HText("Buttons go on your side, so you don't have to reach.", t.body(color = c.muted), Modifier.padding(horizontal = 12.dp), maxLines = 2)
                        ChoiceRow {
                            Choice("On the left", config.driverSide == Side.Left) { actions.change { it.copy(driverSide = Side.Left) } }
                            Choice("On the right", config.driverSide == Side.Right) { actions.change { it.copy(driverSide = Side.Right) } }
                        }
                        SectionTitle("Speed in")
                        ChoiceRow { SpeedUnit.entries.forEach { u -> Choice(u.label, config.speedUnit == u) { actions.change { it.copy(speedUnit = u) } } } }
                        SectionTitle("Clock")
                        ChoiceRow {
                            Choice("24-hour", config.clock24h) { actions.change { it.copy(clock24h = true) } }
                            Choice("12-hour", !config.clock24h) { actions.change { it.copy(clock24h = false) } }
                        }
                    }
                    1 -> {
                        HText("Pick a look", t.title(40.sp), Modifier.padding(horizontal = 12.dp), maxLines = 2)
                        HText(if (night) "This one is for night. There is a separate one for daytime." else "This one is for daytime. There is a separate one for night.", t.body(color = c.muted), Modifier.padding(horizontal = 12.dp), maxLines = 2)
                        val list = remember(night) { if (night) Themes.all.filter { !it.colors.isLight } else Themes.all.sortedByDescending { it.colors.isLight } }
                        ThemeGallery(if (night) config.nightTheme else config.dayTheme, list) { p ->
                            actions.change { if (night) it.copy(nightTheme = p.id) else it.copy(dayTheme = p.id) }
                        }
                    }
                    2 -> {
                        HText("Pick a layout", t.title(40.sp), Modifier.padding(horizontal = 12.dp), maxLines = 2)
                        HText(if (again && preset == null) "Tap Next to keep the one you have." else "You can move and resize everything later.", t.body(color = c.muted), Modifier.padding(horizontal = 12.dp), maxLines = 2)
                        PresetGallery(form, config, preset) { preset = it }
                    }
                    else -> {
                        HText("Last step: switch things on", t.title(40.sp), Modifier.padding(horizontal = 12.dp), maxLines = 2)
                        Grant("Speed, trip and compass", "Uses GPS. Stays on this unit.", access.location, actions::requestLocation)
                        if (!access.mediaBlocked) Grant("Song details and next turn", "Reads the music and navigation notifications. Find Helm in the list and switch it on.", access.media, actions::requestMedia)
                        Grant("Open Helm with the car", "Choose Helm, then Always. You can change back any time.", access.home, actions::requestHome)
                    }
                }
            }
        }
        Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
            if (step > 0) PillButton("Back") { step-- }
            Spacer(Modifier.weight(1f))
            PillButton(if (step == last) "Start driving" else "Next", primary = true) {
                if (step == 2) preset?.let(actions::applyPreset)
                if (step == last) onDone() else step++
            }
        }
    }
}

@Composable
private fun Grant(title: String, detail: String, ok: Boolean, onClick: () -> Unit) = SettingRow(title, detail) {
    if (ok) HelmIcon(Icon.Check, LocalHelm.current.colors.primary, 40.dp, Modifier.padding(18.dp), "Ready") else PillButton("Turn on", primary = true, onClick = onClick)
}
