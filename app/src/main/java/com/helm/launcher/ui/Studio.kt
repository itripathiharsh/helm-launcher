package com.helm.launcher.ui

import com.helm.launcher.data.Words
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.helm.launcher.data.FormFactor
import com.helm.launcher.data.HelmConfig
import com.helm.launcher.data.LayoutPreset
import com.helm.launcher.data.ThemeMode
import com.helm.launcher.data.ThemeTweaks
import com.helm.launcher.theme.face
import com.helm.launcher.theme.BackdropStyle
import com.helm.launcher.theme.CabinStyle
import com.helm.launcher.theme.ClockStyle
import com.helm.launcher.theme.Family
import com.helm.launcher.theme.PickStyle
import androidx.compose.ui.platform.LocalConfiguration
import com.helm.launcher.theme.GaugeStyle
import com.helm.launcher.theme.HelmTheme
import com.helm.launcher.theme.LocalHelm
import com.helm.launcher.theme.Themes
import com.helm.launcher.theme.renderBackdrop
import com.helm.launcher.theme.tileBody

/** The real cockpit in miniature: the theme's own map, panel, instrument and controls, so what you pick is what you get. */
@Composable
fun ThemePreview(theme: HelmTheme, modifier: Modifier = Modifier) {
    val real = LocalDensity.current
    CompositionLocalProvider(LocalHelm provides theme, LocalDensity provides Density(real.density * 0.40f, 1f)) {
        val c = theme.colors
        if (theme.look.cabin != CabinStyle.Console || theme.look.pick != PickStyle.Fill) return@CompositionLocalProvider ThemedPreview(theme, modifier)
        Box(modifier.drawBehind { mapSketch(theme.map, androidx.compose.ui.geometry.Offset(0.74f, 0.70f)) }.padding(14.dp)) {
            Row(Modifier.fillMaxSize(), Arrangement.spacedBy(12.dp)) {
                Column(Modifier.width(250.dp).fillMaxHeight().tileBody(theme).padding(16.dp)) {
                    HText("14:29", theme.number(46.sp))
                    Box(Modifier.weight(1f).fillMaxWidth().padding(vertical = 8.dp)) { SpeedGauge({ 72f }, 180, "km/h", 0, false) }
                    Row(Modifier.fillMaxWidth(), Arrangement.SpaceEvenly, Alignment.CenterVertically) {
                        HelmIcon(Icon.Previous, c.text, 38.dp)
                        Box(Modifier.size(62.dp).background(c.primary, androidx.compose.foundation.shape.CircleShape), Alignment.Center) { HelmIcon(Icon.Pause, c.onPrimary, 30.dp) }
                        HelmIcon(Icon.Next, c.text, 38.dp)
                    }
                }
                Row(Modifier.weight(1f).height(84.dp).tileBody(theme).padding(horizontal = 20.dp), Arrangement.spacedBy(14.dp), Alignment.CenterVertically) {
                    HelmIcon(Icon.Search, c.primary, 32.dp); HText("Where to?", theme.title(28.sp))
                }
            }
        }
    }
}

private val previewItems = listOf(Icon.Navigate to "Map", Icon.Music to "Music", Icon.Phone to "Phone", Icon.Widgets to "Board", Icon.Apps to "Apps").mapIndexed { i, (icon, name) -> RailItem(icon, name, i == 0) }

/** Same idea for the themes that move things around: their own arrangement, menu bar, dial and clock. */
@Composable
private fun ThemedPreview(theme: HelmTheme, modifier: Modifier) = BoxWithConstraints(modifier.background(theme.colors.bg)) {
    val cabin = theme.look.cabin
    val w = maxWidth
    val gap = theme.gap.dp
    val full = cabin == CabinStyle.Cluster || cabin == CabinStyle.Islands || cabin == CabinStyle.Flight
    val sketch = @Composable { m: Modifier -> androidx.compose.foundation.layout.Spacer(m.drawBehind { mapSketch(theme.map, androidx.compose.ui.geometry.Offset(if (cabin == CabinStyle.Islands) 0.62f else 0.5f, 0.70f)) }) }
    val rail = @Composable { m: Modifier, v: Boolean -> ThemedRail(previewItems, v, m, live = false) }
    val clock = @Composable { size: Float -> BigFigures("14:29", size, theme.clock.figures) }
    val speed = @Composable { m: Modifier -> Box(m) { SpeedGauge({ 72f }, 180, "km/h", 0, false) } }
    if (full) sketch(Modifier.fillMaxSize())
    Column(Modifier.fillMaxSize().padding(gap), Arrangement.spacedBy(gap)) {
        if (cabin == CabinStyle.Columns) rail(Modifier.fillMaxWidth().height(62.dp), false)
        Row(Modifier.weight(1f).fillMaxWidth(), Arrangement.spacedBy(gap)) {
            when (cabin) {
                CabinStyle.Cluster -> { speed(Modifier.width(w * 0.33f).fillMaxHeight()); Spacer(Modifier.weight(1f)); ChronoDial(10, 9, "", Modifier.width(w * 0.33f).fillMaxHeight()) }
                CabinStyle.Islands -> Column(Modifier.weight(1f).fillMaxHeight(), Arrangement.SpaceBetween) { clock(52f); speed(Modifier.size(204.dp).tileBody(theme).padding(10.dp)) }
                CabinStyle.Flight -> { speed(Modifier.width(150.dp).fillMaxHeight().tileBody(theme).padding(8.dp)); HeadingTape({ 24f }, Modifier.weight(1f).height(50.dp)); Box(Modifier.width(170.dp).fillMaxHeight().tileBody(theme).padding(12.dp)) { clock(44f) } }
                CabinStyle.Deck -> { Column(Modifier.width(w * 0.40f).fillMaxHeight(), Arrangement.spacedBy(gap)) { Box(Modifier.fillMaxWidth().height(100.dp).tileBody(theme), Alignment.Center) { clock(62f) }; speed(Modifier.weight(1f).fillMaxWidth().tileBody(theme).padding(14.dp)) }; sketch(Modifier.weight(1f).fillMaxHeight()) }
                CabinStyle.Columns -> { Column(Modifier.width(w * 0.38f).fillMaxHeight().tileBody(theme).padding(top = 16.dp, start = 10.dp, end = 10.dp, bottom = 8.dp)) { clock(58f); speed(Modifier.weight(1f).fillMaxWidth()) }; sketch(Modifier.weight(1f).fillMaxHeight()) }
                CabinStyle.Console -> { rail(Modifier.width(96.dp).fillMaxHeight(), true); Column(Modifier.width(w * 0.34f).fillMaxHeight().tileBody(theme).padding(12.dp)) { clock(58f); speed(Modifier.weight(1f).fillMaxWidth()) }; sketch(Modifier.weight(1f).fillMaxHeight()) }
            }
        }
        if (cabin != CabinStyle.Columns && cabin != CabinStyle.Console) rail(Modifier.fillMaxWidth().height(74.dp), false)
    }
}

@Composable
fun ThemeCard(theme: HelmTheme, isSelected: Boolean, modifier: Modifier = Modifier, onClick: () -> Unit) {
    val t = LocalHelm.current
    val c = t.colors
    val edge = androidx.compose.foundation.shape.RoundedCornerShape(14.dp)
    Column(modifier.tap("Use ${theme.name}", edge, onClick = onClick).semantics { selected = isSelected }.padding(6.dp), Arrangement.spacedBy(6.dp)) {
        Box(Modifier.fillMaxWidth().height(178.dp).clip(edge).border(if (isSelected) 4.dp else 1.dp, if (isSelected) c.primary else c.outline, edge)) {
            ThemePreview(theme, Modifier.fillMaxSize())
            if (isSelected) Box(Modifier.align(Alignment.TopEnd).padding(10.dp).size(38.dp).background(c.primary, androidx.compose.foundation.shape.CircleShape), Alignment.Center) { HelmIcon(Icon.Check, c.onPrimary, 26.dp) }
        }
        Plain(theme.name, t.body(22.sp))
        HText(theme.mood, t.label(18.sp))
    }
}

/** Plain rows instead of a nested lazy list, so the whole settings page scrolls as one. */
@Composable
fun ThemeGallery(chosen: String, themes: List<HelmTheme>, onPick: (HelmTheme) -> Unit) = BoxWithConstraints(Modifier.fillMaxWidth()) {
    val cols = (maxWidth / 270.dp).toInt().coerceIn(1, 4)
    // On a unit with few pixels the themes made for it come first.
    val small = LocalConfiguration.current.let { minOf(it.screenWidthDp, it.screenHeightDp) * it.densityDpi / 160 } < 540
    val order = if (small) listOf(Family.Crisp, Family.Signature, Family.Classic) else listOf(Family.Signature, Family.Crisp, Family.Classic)
    Column(Modifier.fillMaxWidth(), Arrangement.spacedBy(12.dp)) {
        order.forEach { family ->
            val some = themes.filter { it.look.family == family }
            if (some.isNotEmpty()) Label(family.title, Modifier.padding(start = 12.dp, top = 6.dp))
            some.chunked(cols).forEach { line ->
                Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(8.dp)) {
                    line.forEach { ThemeCard(it, it.id == chosen, Modifier.weight(1f)) { onPick(it) } }
                    repeat(cols - line.size) { Spacer(Modifier.weight(1f)) }
                }
            }
        }
    }
}

@Composable
fun SectionTitle(text: String) = HText(text, LocalHelm.current.title(24.sp), Modifier.padding(top = 20.dp, bottom = 4.dp, start = 12.dp))

@Composable
fun ChoiceRow(content: @Composable () -> Unit) =
    FlowRow(Modifier.fillMaxWidth().padding(horizontal = 12.dp), Arrangement.spacedBy(10.dp), Arrangement.spacedBy(10.dp)) { content() }

@Composable
fun AppearancePage(config: HelmConfig, night: Boolean, onPickWallpaper: () -> Unit, change: ((HelmConfig) -> HelmConfig) -> Unit) {
    val t = LocalHelm.current
    val c = t.colors
    fun tweak(f: (ThemeTweaks) -> ThemeTweaks) = change { it.copy(tweaks = f(it.tweaks)) }

    SectionTitle("When to use which")
    ChoiceRow {
        Choice("Auto", config.themeMode == ThemeMode.Auto, icon = Icon.Auto) { change { it.copy(themeMode = ThemeMode.Auto) } }
        Choice("Always day", config.themeMode == ThemeMode.Day, icon = Icon.Sun) { change { it.copy(themeMode = ThemeMode.Day) } }
        Choice("Always night", config.themeMode == ThemeMode.Night, icon = Icon.Moon) { change { it.copy(themeMode = ThemeMode.Night) } }
    }
    HText("Auto follows sunrise and sunset where you are, and your headlights if the unit reports them.", t.label(), Modifier.padding(horizontal = 12.dp), maxLines = 3)

    SectionTitle(if (night) "Night theme (in use now)" else "Night theme")
    ThemeGallery(Themes.current(config.nightTheme), remember { Themes.all.filter { !it.colors.isLight } }) { p -> change { it.copy(nightTheme = p.id) } }
    SectionTitle(if (night) "Day theme" else "Day theme (in use now)")
    ThemeGallery(Themes.current(config.dayTheme), remember { Themes.all.sortedByDescending { it.colors.isLight } }) { p -> change { it.copy(dayTheme = p.id) } }

    SectionTitle("Make it yours")
    HText("These sit on top of whichever theme is active.", t.label(), Modifier.padding(horizontal = 12.dp), maxLines = 2)
    SettingRow("Accent colour", "Match it to your cabin lights. Helm adjusts it if it would be hard to read.")
    ChoiceRow {
        Choice("Theme's own", config.tweaks.accent == null) { tweak { it.copy(accent = null) } }
        Themes.accents.forEachIndexed { i, a ->
            val on = config.tweaks.accent == a
            Box(
                Modifier.size(Touch).tap("Accent ${i + 1}") { tweak { it.copy(accent = a) } }.semantics { selected = on; contentDescription = Words.tr("Accent colour ${i + 1}") }
                    .face(Color(a)).border(if (on) 4.dp else 0.dp, if (on) c.text else Color.Transparent, t.smallShape),
                Alignment.Center,
            ) { if (on) HelmIcon(Icon.Check, com.helm.launcher.theme.readableOn(Color(a)), 34.dp) }
        }
    }
    SettingRow("Speed gauge", null)
    ChoiceRow {
        Choice("Theme's own", config.tweaks.gauge == null) { tweak { it.copy(gauge = null) } }
        GaugeStyle.entries.forEach { g -> Choice(g.title, config.tweaks.gauge == g.name) { tweak { it.copy(gauge = g.name) } } }
    }
    SettingRow("Clock", null)
    ChoiceRow {
        Choice("Theme's own", config.tweaks.clock == null) { tweak { it.copy(clock = null) } }
        ClockStyle.entries.forEach { g -> Choice(g.title, config.tweaks.clock == g.name) { tweak { it.copy(clock = g.name) } } }
    }
    SettingRow("Background", null)
    ChoiceRow {
        Choice("Theme's own", config.tweaks.backdrop == null && config.tweaks.wallpaper == null) { tweak { it.copy(backdrop = null, wallpaper = null) } }
        Choice("My photo", config.tweaks.wallpaper != null, onClick = onPickWallpaper)
        BackdropStyle.entries.forEach { b -> Choice(b.title, config.tweaks.backdrop == b.name && config.tweaks.wallpaper == null) { tweak { it.copy(backdrop = b.name, wallpaper = null) } } }
    }
    if (config.tweaks.wallpaper != null) SettingLevel("Darken photo", config.tweaks.wallpaperDim / 0.9f) { v -> tweak { it.copy(wallpaperDim = v * 0.9f) } }
    SettingLevel("Panel solidity", (config.tweaks.tileOpacity - 0.3f) / 0.7f) { v -> tweak { it.copy(tileOpacity = 0.3f + v * 0.7f) } }
    SettingLevel("Corner roundness", config.tweaks.cornerScale / 2f) { v -> tweak { it.copy(cornerScale = v * 2f) } }
    SettingLevel("Text size", (config.tweaks.textScale - 0.85f) / 0.45f) { v -> tweak { it.copy(textScale = 0.85f + v * 0.45f) } }
    SettingRow("Undo my changes", "Goes back to the themes as designed") { PillButton("Reset") { change { it.copy(tweaks = ThemeTweaks()) } } }
}

@Composable
fun SettingLevel(title: String, value: Float, onChange: (Float) -> Unit) {
    val t = LocalHelm.current
    Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp), Arrangement.spacedBy(20.dp), Alignment.CenterVertically) {
        HText(title, t.body(), Modifier.width(210.dp), maxLines = 2)
        LevelBar({ value }, title, Modifier.weight(1f).height(72.dp), onChange = onChange)
    }
}

/** Little floor plan of a preset, drawn from its real tile positions. */
@Composable
fun PresetCard(preset: LayoutPreset, form: FormFactor, config: HelmConfig, modifier: Modifier = Modifier, isSelected: Boolean = false, onClick: () -> Unit) {
    val t = LocalHelm.current
    val c = t.colors
    val page = remember(preset, form, config.driverSide) { preset.pages(form, config.driverSide).first() }
    Column(modifier.tap(preset.title, onClick = onClick).face(c.surfaceHigh.copy(alpha = 0.6f)).semantics { selected = isSelected }.padding(16.dp), Arrangement.spacedBy(6.dp)) {
        Spacer(Modifier.fillMaxWidth().height(if (form == FormFactor.Portrait) 170.dp else 96.dp).drawWithCache {
            val g = 5.dp.toPx()
            val cw = size.width / form.cols
            val ch = size.height / form.rows
            onDrawBehind {
                page.tiles.forEachIndexed { i, tile ->
                    drawRoundRect(
                        if (i == 0) c.primary else c.outline, androidx.compose.ui.geometry.Offset(tile.x * cw, tile.y * ch),
                        androidx.compose.ui.geometry.Size(tile.w * cw - g, tile.h * ch - g), androidx.compose.ui.geometry.CornerRadius(5.dp.toPx()),
                    )
                }
            }
        })
        Row(Modifier.padding(top = 4.dp), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) {
            if (isSelected) HelmIcon(Icon.Check, c.primary, 24.dp)
            HText(preset.title, t.body(22.sp))
        }
        HText(preset.blurb, t.label(18.sp), maxLines = 2)
    }
}

@Composable
fun PresetGallery(form: FormFactor, config: HelmConfig, chosen: LayoutPreset? = null, onPick: (LayoutPreset) -> Unit) = BoxWithConstraints(Modifier.fillMaxWidth()) {
    val cols = (maxWidth / 280.dp).toInt().coerceIn(1, 5)
    Column(Modifier.fillMaxWidth(), Arrangement.spacedBy(12.dp)) {
        LayoutPreset.entries.chunked(cols).forEach { line ->
            Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(12.dp)) {
                line.forEach { PresetCard(it, form, config, Modifier.weight(1f), it == chosen) { onPick(it) } }
                repeat(cols - line.size) { Spacer(Modifier.weight(1f)) }
            }
        }
    }
}
