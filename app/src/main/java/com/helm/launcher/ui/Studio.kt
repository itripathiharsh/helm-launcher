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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.drawscope.draw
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
import androidx.compose.ui.graphics.toArgb
import com.helm.launcher.data.FormFactor
import com.helm.launcher.data.HelmConfig
import com.helm.launcher.data.LayoutPreset
import com.helm.launcher.data.ThemeMode
import com.helm.launcher.data.ThemeTweaks
import com.helm.launcher.theme.face
import com.helm.launcher.theme.BackdropStyle
import com.helm.launcher.theme.CabinStyle
import com.helm.launcher.theme.paintBackdrop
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
    // Still pictures: a page full of moving roads would only cost battery.
    CompositionLocalProvider(LocalHelm provides theme, LocalDensity provides Density(real.density * 0.40f, 1f), com.helm.launcher.theme.LocalMotion provides false) {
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
    if (cabin >= CabinStyle.Split) {
        androidx.compose.foundation.layout.Spacer(Modifier.fillMaxSize().drawBehind { paintBackdrop(theme, 0f) })
        return@BoxWithConstraints if (cabin >= CabinStyle.Visor) ShowSketch(theme, w, speed, sketch, rail) else ModernSketch(theme, w, speed, sketch, rail)
    }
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
                else -> { rail(Modifier.width(96.dp).fillMaxHeight(), true); Column(Modifier.width(w * 0.34f).fillMaxHeight().tileBody(theme).padding(12.dp)) { clock(58f); speed(Modifier.weight(1f).fillMaxWidth()) }; sketch(Modifier.weight(1f).fillMaxHeight()) }
            }
        }
        if (cabin != CabinStyle.Columns && cabin != CabinStyle.Console) rail(Modifier.fillMaxWidth().height(74.dp), false)
    }
}

/** The previews already painted. The day and the night list show many of the same themes. */
private val painted = object : android.util.LruCache<String, ImageBitmap>((Runtime.getRuntime().maxMemory() / 16).coerceIn(4L shl 20, 12L shl 20).toInt()) {
    override fun sizeOf(key: String, value: ImageBitmap) = value.width * value.height * 4
}

/** [ThemePreview] painted once by the processor and shown as a picture from then on, so the list scrolls like a page of album covers. */
@Composable
private fun PreviewPicture(theme: HelmTheme, modifier: Modifier) = BoxWithConstraints(modifier) {
    // The same theme is shown on cards of different widths, in Settings and in the first setup.
    val key = "${theme.hashCode()} ${constraints.maxWidth} ${constraints.maxHeight} ${LocalDensity.current.density}"
    var picture by remember(key) { mutableStateOf(painted.get(key)) }
    val ready = picture
    if (ready != null) Spacer(Modifier.fillMaxSize().drawBehind { drawImage(ready) })
    else Box(Modifier.fillMaxSize().drawWithContent {
        val out = ImageBitmap(size.width.toInt().coerceAtLeast(1), size.height.toInt().coerceAtLeast(1))
        draw(this, layoutDirection, Canvas(out), size) { this@drawWithContent.drawContent() }
        drawImage(out)
        painted.put(key, out); picture = out
    }) { ThemePreview(theme, Modifier.fillMaxSize()) }
}

@Composable
fun ThemeCard(theme: HelmTheme, isSelected: Boolean, modifier: Modifier = Modifier, pinned: Boolean = false, onPin: (() -> Unit)? = null, onClick: () -> Unit) {
    val t = LocalHelm.current
    val c = t.colors
    val edge = androidx.compose.foundation.shape.RoundedCornerShape(14.dp)
    // Settings holds some fifty of these. Painting them all at once held a weak unit for seconds, so each waits until it is nearly in sight.
    var near by remember(theme.id) { mutableStateOf(false) }
    val screen = LocalWindowInfo.current.containerSize.height
    val watch = Modifier.onGloballyPositioned { val y = it.positionInWindow().y; near = y < screen * 1.5f && y + it.size.height > -screen * 0.5f }
    Column(modifier.then(watch).tap("Use ${theme.name}", edge, onClick = onClick).semantics { selected = isSelected }.padding(6.dp), Arrangement.spacedBy(6.dp)) {
        Box(Modifier.fillMaxWidth().height(178.dp).clip(edge).border(if (isSelected) 4.dp else 1.dp, if (isSelected) c.primary else c.outline, edge)) {
            if (near) PreviewPicture(theme, Modifier.fillMaxSize()) else Spacer(Modifier.fillMaxSize().background(theme.colors.bg))
            if (isSelected) Box(Modifier.align(Alignment.TopEnd).padding(10.dp).size(38.dp).background(c.primary, androidx.compose.foundation.shape.CircleShape), Alignment.Center) { HelmIcon(Icon.Check, c.onPrimary, 26.dp) }
        }
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f), Arrangement.spacedBy(6.dp)) { Plain(theme.name, t.body(22.sp)); HText(theme.mood, t.label(18.sp)) }
            if (onPin != null) IconButton(Icon.Bookmark, if (pinned) "Unpin ${theme.name}" else "Pin ${theme.name}", tint = if (pinned) c.onPrimary else c.muted, filled = pinned, iconSize = 30.dp, onClick = onPin)
        }
    }
}

/** Plain rows instead of a nested lazy list, so the whole settings page scrolls as one. Pinned themes come before all others. */
@Composable
fun ThemeGallery(chosen: String, themes: List<HelmTheme>, pins: List<String> = emptyList(), onPin: ((HelmTheme) -> Unit)? = null, onPick: (HelmTheme) -> Unit) = BoxWithConstraints(Modifier.fillMaxWidth()) {
    val cols = (maxWidth / 270.dp).toInt().coerceIn(1, 4)
    // On a unit with few pixels the themes made for it come first.
    val small = LocalConfiguration.current.let { minOf(it.screenWidthDp, it.screenHeightDp) * it.densityDpi / 160 } < 540
    val order = if (small) listOf(Family.Crisp, Family.Premium, Family.Modern, Family.Signature, Family.Classic) else listOf(Family.Premium, Family.Modern, Family.Signature, Family.Crisp, Family.Classic)
    val groups = listOf("Pinned" to pins.mapNotNull { id -> themes.firstOrNull { it.id == id } }) + order.map { f -> f.title to themes.filter { it.look.family == f && it.id !in pins } }
    Column(Modifier.fillMaxWidth(), Arrangement.spacedBy(12.dp)) {
        groups.forEach { (title, some) ->
            if (some.isNotEmpty()) Label(title, Modifier.padding(start = 12.dp, top = 6.dp))
            some.chunked(cols).forEach { line ->
                Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(8.dp)) {
                    line.forEach { theme -> ThemeCard(theme, theme.id == chosen, Modifier.weight(1f), theme.id in pins, onPin?.let { pin -> { pin(theme) } }) { onPick(theme) } }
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

private enum class LookPart { Night, Day, Mine }

/** The theme in use, large and drawn from the real thing, then one list at a time. */
@Composable
fun AppearancePage(config: HelmConfig, night: Boolean, onPickWallpaper: () -> Unit, change: ((HelmConfig) -> HelmConfig) -> Unit) {
    val t = LocalHelm.current
    val c = t.colors
    var part by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf(if (night) LookPart.Night else LookPart.Day) }
    val using = Themes.current(if (night) config.nightTheme else config.dayTheme)
    val shown = Themes.byId(using).with(config.tweaks)
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val wide = maxWidth >= 620.dp
        val picture = @Composable { m: Modifier -> Box(m.clip(androidx.compose.foundation.shape.RoundedCornerShape(16.dp)).border(1.dp, c.outline, androidx.compose.foundation.shape.RoundedCornerShape(16.dp))) { androidx.compose.runtime.key(shown) { PreviewPicture(shown, Modifier.fillMaxSize()) } } }
        val words = @Composable { m: Modifier ->
            Column(m, Arrangement.spacedBy(4.dp)) {
                Plain(shown.name, t.title(44.sp)); HText(shown.mood, t.label(20.sp), maxLines = 2)
                Spacer(Modifier.height(14.dp))
                Segments(listOf(ThemeMode.Auto to "Auto", ThemeMode.Day to "Day", ThemeMode.Night to "Night"), config.themeMode, icons = listOf(Icon.Auto, Icon.Sun, Icon.Moon)) { m2 -> change { it.copy(themeMode = m2) } }
                HText(if (config.themeMode == ThemeMode.Auto) "Follows the sun, and your headlights if the unit reports them" else "Stays like this until you change it", t.label(), Modifier.padding(start = 4.dp, top = 8.dp), maxLines = 2)
            }
        }
        if (wide) Row(Modifier.fillMaxWidth().pane().padding(16.dp), Arrangement.spacedBy(26.dp), Alignment.CenterVertically) { picture(Modifier.weight(1.1f).height(248.dp)); words(Modifier.weight(1f).padding(end = 8.dp)) }
        else Column(Modifier.fillMaxWidth().pane().padding(16.dp), Arrangement.spacedBy(16.dp)) { picture(Modifier.fillMaxWidth().height(220.dp)); words(Modifier.fillMaxWidth()) }
    }
    Segments(listOf(LookPart.Night to "Night themes", LookPart.Day to "Day themes", LookPart.Mine to "Make it yours"), part) { part = it }

    val pin = { p: HelmTheme -> change { it.pinTheme(p.id) } }
    when (part) {
        LookPart.Night -> ThemeGallery(Themes.current(config.nightTheme), remember { Themes.all.filter { !it.colors.isLight } }, config.pinnedThemes, pin) { p -> change { it.copy(nightTheme = p.id) } }
        LookPart.Day -> ThemeGallery(Themes.current(config.dayTheme), remember { Themes.all.sortedByDescending { it.colors.isLight } }, config.pinnedThemes, pin) { p -> change { it.copy(dayTheme = p.id) } }
        LookPart.Mine -> Mine(config, Themes.byId(using), onPickWallpaper, change)
    }
}

/** Changes on top of whichever theme is active, each picked from a picture of itself. */
@Composable
internal fun Mine(config: HelmConfig, own: HelmTheme, onPickWallpaper: () -> Unit, change: ((HelmConfig) -> HelmConfig) -> Unit) {
    val t = LocalHelm.current
    val c = t.colors
    fun tweak(f: (ThemeTweaks) -> ThemeTweaks) = change { it.copy(tweaks = f(it.tweaks)) }
    val w = config.tweaks
    var mixing by remember { mutableStateOf(false) }
    var second by remember { mutableStateOf(false) }
    Group("Colour and shape") {
        FlowRow(Modifier.fillMaxWidth().padding(12.dp), Arrangement.spacedBy(6.dp), Arrangement.spacedBy(6.dp)) {
            (listOf<Long?>(null) + Themes.accents).forEachIndexed { i, a ->
                val on = w.accent == a
                val ink = a?.let { Color(it) } ?: own.colors.primary
                Box(
                    Modifier.size(70.dp).tap(if (a == null) "Theme's own" else "Accent $i", androidx.compose.foundation.shape.CircleShape) { tweak { it.copy(accent = a) } }.semantics { selected = on; contentDescription = Words.tr(if (a == null) "Theme's own" else "Accent colour $i") }
                        .drawBehind { val r = size.minDimension / 2; drawCircle(ink, r * 0.66f); if (on) drawCircle(c.text, r * 0.88f, style = androidx.compose.ui.graphics.drawscope.Stroke(3.dp.toPx())) },
                    Alignment.Center,
                ) { if (on) HelmIcon(Icon.Check, com.helm.launcher.theme.readableOn(ink), 28.dp) else if (a == null) HelmIcon(Icon.Palette, com.helm.launcher.theme.readableOn(ink), 26.dp) }
            }
            val mine = w.accent?.takeIf { it !in Themes.accents }?.let { Color(it) }
            Box(
                Modifier.size(70.dp).tap("Your own colour", androidx.compose.foundation.shape.CircleShape) { mixing = !mixing }.semantics { selected = mine != null; contentDescription = Words.tr("Your own colour") }
                    .drawBehind { val r = size.minDimension / 2; wheel(mine, r * 0.66f); if (mine != null) drawCircle(c.text, r * 0.88f, style = androidx.compose.ui.graphics.drawscope.Stroke(3.dp.toPx())) },
                Alignment.Center,
            ) { if (mine != null) HelmIcon(Icon.Check, com.helm.launcher.theme.readableOn(mine), 28.dp) else HelmIcon(Icon.Plus, c.text, 24.dp) }
        }
        if (mixing) Column(Modifier.padding(top = 12.dp)) {
            Box(Modifier.padding(horizontal = 12.dp)) { Segments(listOf(false to "Main colour", true to "Second colour"), second) { second = it } }
            val made = if (second) w.second else w.accent
            val from = if (second) own.colors.secondary else own.colors.primary
            androidx.compose.runtime.key(second) {
                ColourPicker(made?.let { Color(it) } ?: from, { com.helm.launcher.theme.legibleAccent(it, own.colors) }) { p ->
                    val a = p.toArgb().toLong() and 0xFFFFFFFFL
                    tweak { if (second) it.copy(second = a) else it.copy(accent = a) }
                }
            }
            HText("Very dark or very pale picks are shifted a little, so you can still read them on this theme.", t.label(18.sp), Modifier.padding(horizontal = 12.dp).padding(bottom = 10.dp), maxLines = 3)
            if (made != null) Link(if (second) "Second colour" else "Main colour", null, "Back to the theme's own") { tweak { if (second) it.copy(second = null) else it.copy(accent = null) } }
        }
        SettingLevel("Corner roundness", w.cornerScale / 2f) { v -> tweak { it.copy(cornerScale = v * 2f) } }
        SettingLevel("Panel solidity", (w.tileOpacity - 0.3f) / 0.7f) { v -> tweak { it.copy(tileOpacity = 0.3f + v * 0.7f) } }
    }
    Group("Speed gauge") {
        Reel(listOf<GaugeStyle?>(null) + GaugeStyle.entries, GaugeStyle.entries.firstOrNull { it.name == w.gauge }, { it?.title ?: "Theme's own" }, { g -> tweak { it.copy(gauge = g?.name) } }) { g -> Tiny(t.copy(gauge = g ?: own.gauge)) { SpeedGauge({ 72f }, 180, "km/h", 0, false, Modifier.fillMaxSize().padding(10.dp)) } }
    }
    Group("Clock") {
        Reel(listOf<ClockStyle?>(null) + ClockStyle.entries, ClockStyle.entries.firstOrNull { it.name == w.clock }, { it?.title ?: "Theme's own" }, { g -> tweak { it.copy(clock = g?.name) } }) { g -> Tiny(t.copy(clock = g ?: own.clock)) { Box(Modifier.fillMaxSize(), Alignment.Center) { BigFigures("14:29", 92f, (g ?: own.clock).figures) } } }
    }
    Group("Background") {
        Reel(listOf<BackdropStyle?>(null) + BackdropStyle.entries, BackdropStyle.entries.firstOrNull { it.name == w.backdrop && w.wallpaper == null }, { it?.title ?: "Theme's own" }, { b -> tweak { it.copy(backdrop = b?.name, wallpaper = null) } }, w.wallpaper == null) { b ->
            val look = t.copy(backdrop = b ?: own.backdrop)
            Spacer(Modifier.fillMaxSize().drawBehind { paintBackdrop(look, 0.2f) })
        }
        if (w.wallpaper == null) Link("My photo", null, "Choose", onClick = onPickWallpaper)
        else { Link("My photo", "In use", "Change", onClick = onPickWallpaper); SettingLevel("Darken photo", w.wallpaperDim / 0.9f) { v -> tweak { it.copy(wallpaperDim = v * 0.9f) } } }
    }
    // Sizes are set on the page about the screen, and a reset of the look leaves them alone.
    Group { Link("Undo my changes", "Goes back to the themes as designed", "Reset") { change { it.copy(tweaks = ThemeTweaks(textScale = it.tweaks.textScale, iconScale = it.tweaks.iconScale)) } } }
}

/** Pictures of the real thing in one line that slides sideways. */
@Composable
private fun <T> Reel(options: List<T>, chosen: T, name: (T) -> String, onPick: (T) -> Unit, any: Boolean = true, picture: @Composable (T) -> Unit) {
    val t = LocalHelm.current
    val c = t.colors
    val list = androidx.compose.foundation.lazy.rememberLazyListState((options.indexOf(chosen) - 1).coerceAtLeast(0))
    androidx.compose.foundation.lazy.LazyRow(Modifier.fillMaxWidth().padding(vertical = 6.dp), list, androidx.compose.foundation.layout.PaddingValues(horizontal = 12.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        items(options.size) { i ->
            val o = options[i]
            val on = any && o == chosen
            Column(Modifier.width(166.dp).tap(name(o)) { onPick(o) }.semantics { selected = on }, Arrangement.spacedBy(6.dp)) {
                Box(Modifier.fillMaxWidth().height(126.dp).clip(t.smallShape).background(c.bg).border(if (on) 3.dp else 1.dp, if (on) c.primary else c.outline.copy(alpha = 0.6f), t.smallShape)) { picture(o) }
                Row(Modifier.fillMaxWidth().padding(horizontal = 4.dp), Arrangement.spacedBy(6.dp), Alignment.CenterVertically) { if (on) HelmIcon(Icon.Check, c.primary, 20.dp); HText(name(o), t.label(17.sp, if (on) c.text else c.muted)) }
            }
        }
    }
}

/** An instrument at a fraction of its size. */
@Composable
private fun Tiny(theme: HelmTheme, content: @Composable () -> Unit) {
    val real = LocalDensity.current
    CompositionLocalProvider(LocalHelm provides theme, LocalDensity provides Density(real.density * 0.42f, 1f), com.helm.launcher.theme.LocalMotion provides false) { content() }
}

@Composable
fun SettingLevel(title: String, value: Float, onChange: (Float) -> Unit) {
    val t = LocalHelm.current
    Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp), Arrangement.spacedBy(20.dp), Alignment.CenterVertically) {
        HText(title, t.body(), Modifier.width(200.dp), maxLines = 2)
        LevelBar({ value }, title, Modifier.weight(1f).height(64.dp), onChange = onChange)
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
