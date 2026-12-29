package com.helm.launcher.ui

import com.helm.launcher.data.Words
import com.helm.launcher.data.Language
import android.os.Build
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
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
                    0 -> SwitchOn(config, access, actions)
                    1 -> {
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
                    2 -> {
                        HText("Pick a look", t.title(40.sp), Modifier.padding(horizontal = 12.dp), maxLines = 2)
                        HText(if (night) "This one is for night. There is a separate one for daytime." else "This one is for daytime. There is a separate one for night.", t.body(color = c.muted), Modifier.padding(horizontal = 12.dp), maxLines = 2)
                        val list = remember(night) { if (night) Themes.all.filter { !it.colors.isLight } else Themes.all.sortedByDescending { it.colors.isLight } }
                        ThemeGallery(Themes.current(if (night) config.nightTheme else config.dayTheme), list) { p ->
                            actions.change { if (night) it.copy(nightTheme = p.id) else it.copy(dayTheme = p.id) }
                        }
                    }
                    else -> {
                        HText("What should Dashscape open on?", t.title(40.sp), Modifier.padding(horizontal = 12.dp), maxLines = 2)
                        HText("Everything else stays one tap away in the menu bar.", t.body(color = c.muted), Modifier.padding(horizontal = 12.dp), maxLines = 2)
                        OpenOn(config) { s -> actions.change { it.copy(openOn = s) } }
                        SectionTitle("Your board")
                        HText(if (again && preset == null) "Your own page of widgets. Leave it as it is to keep the one you have." else "Your own page of widgets. You can move and resize everything later.", t.body(color = c.muted), Modifier.padding(horizontal = 12.dp), maxLines = 2)
                        PresetGallery(form, config, preset) { preset = it }
                    }
                }
            }
        }
        Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
            if (step > 0) PillButton("Back") { step-- }
            Spacer(Modifier.weight(1f))
            PillButton(if (step == last) "Start driving" else "Next", primary = true) {
                if (step == last) preset?.let(actions::applyPreset)
                if (step == last) onDone() else step++
            }
        }
    }
}

/** Everything that starts switched off, on one page, so nobody has to find it in Settings later. */
@Composable
private fun SwitchOn(config: HelmConfig, access: Access, actions: SettingsActions) {
    val t = LocalHelm.current
    val rows = buildList<@Composable () -> Unit> {
        add { Grant("Location", "For speed, map and navigation. Searches and routes are looked up online, only when you ask.", access.location, actions::requestLocation) }
        if (!access.mediaBlocked) add { Grant("Music, calls and messages", "Find Dashscape in the list and switch it on. What it reads stays on this unit.", access.media, actions::requestMedia) }
        add { Grant("Open Dashscape with the car", "Choose Dashscape, then Always. You can change back any time.", access.home, actions::requestHome) }
        if (Build.VERSION.SDK_INT >= 26) add { Grant("Appear on top", "Find Dashscape and switch it on. A small Dashscape button then brings you back from any other app.", access.onTop, actions::requestOnTop) }
        add { Grant("Voice", "Lets you say it: \"Take me home\", \"Play Kesariya\", \"Call Mum\". Dashscape listens only after you tap, unless you switch on \"Hey Dashscape\" later.", access.mic, actions::requestMic) }
        add { Grant("Screen brightness", "Lets Dashscape's slider dim every app, not just Dashscape.", access.brightness, actions::requestBrightness) }
        add { Grant("Weather", "Looks up the forecast for your rough position online.", config.weatherEnabled) { actions.change { it.copy(weatherEnabled = true) } } }
    }
    val done = listOf(access.location, access.media || access.mediaBlocked, access.home, access.onTop || Build.VERSION.SDK_INT < 26, access.mic, access.brightness, config.weatherEnabled).all { it }
    Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) {
        HText(if (done) "Everything is on" else "First, switch these on", t.title(40.sp), Modifier.weight(1f).padding(horizontal = 12.dp), maxLines = 2)
        listOf(Language.English to !Words.hindi, Language.Hindi to Words.hindi).forEach { (l, on) -> Choice(l.label, on) { actions.change { it.copy(language = l) } } }
    }
    HText(if (done) "Tap Next to set up your cockpit." else "Most open an Android screen. Switch Dashscape on there, then go back. You can skip any of them.", t.body(color = t.colors.muted), Modifier.padding(horizontal = 12.dp), maxLines = 2)
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        if (maxWidth < 860.dp) Column(verticalArrangement = Arrangement.spacedBy(12.dp)) { rows.forEach { it() } }
        else Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            rows.chunked((rows.size + 1) / 2).forEach { half -> Column(Modifier.weight(1f), Arrangement.spacedBy(12.dp)) { half.forEach { it() } } }
        }
    }
    if (Build.VERSION.SDK_INT >= 33 && !access.media) HText(
        "If a switch is greyed out: open Android's app info for Dashscape, tap the three dots, then \"Allow restricted settings\".",
        t.label(), Modifier.padding(horizontal = 12.dp), maxLines = 3,
    )
}

@Composable
private fun Grant(title: String, detail: String, ok: Boolean, onClick: () -> Unit) = SettingRow(title, detail) {
    if (ok) HelmIcon(Icon.Check, LocalHelm.current.colors.primary, 40.dp, Modifier.padding(18.dp), "Ready") else PillButton("Turn on", primary = true, onClick = onClick)
}
