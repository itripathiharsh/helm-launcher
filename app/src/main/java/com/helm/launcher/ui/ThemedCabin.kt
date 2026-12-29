package com.helm.launcher.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.coerceAtLeast
import androidx.compose.ui.unit.coerceIn
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.helm.launcher.data.FormFactor
import com.helm.launcher.data.Side
import com.helm.launcher.data.Space
import com.helm.launcher.data.Words
import com.helm.launcher.map.MapState
import com.helm.launcher.map.Trek
import com.helm.launcher.theme.CabinStyle
import com.helm.launcher.theme.LocalHelm
import com.helm.launcher.theme.PickStyle
import com.helm.launcher.theme.TileStyle
import com.helm.launcher.theme.tileBody

/** What every arrangement of the cabin works with. */
internal class Cabin(
    val k: Cockpit, val map: MapState, val space: Space, val form: FormFactor, val moving: Boolean, val items: List<RailItem>, val panelled: Boolean,
    val main: @Composable (Modifier) -> Unit,
) {
    val left = k.config.driverSide == Side.Left
    val onMap = space == Space.Map
    val portrait = form == FormFactor.Portrait
}

/** The arrangements other than the Dashscape 2 one. All of them keep the same promise: speed, song and next turn stay in reach on every page. */
@Composable
internal fun ThemedCabin(c: Cabin, style: CabinStyle, modifier: Modifier) = BoxWithConstraints(modifier.fillMaxSize()) {
    val bar = if (maxHeight < 560.dp) 76.dp else 92.dp
    when (style) {
        CabinStyle.Cluster -> Cluster(c, maxWidth, maxHeight, bar)
        CabinStyle.Islands -> Islands(c, maxWidth, maxHeight, bar)
        CabinStyle.Deck -> Deck(c, maxWidth, maxHeight, bar)
        CabinStyle.Flight -> Flight(c, maxWidth, maxHeight, bar)
        in CabinStyle.Split..CabinStyle.Track -> ModernCabin(c, style, maxWidth, maxHeight, bar)
        else -> Columns(c, maxWidth, maxHeight, if (maxHeight < 560.dp || LocalHelm.current.look.pick == PickStyle.Word) Touch else 86.dp)
    }
}

/** The driver's side first, whichever side that is. */
@Composable
internal fun Sides(left: Boolean, modifier: Modifier, gap: Dp, vararg parts: (@Composable androidx.compose.foundation.layout.RowScope.() -> Unit)?) = Row(modifier, Arrangement.spacedBy(gap)) {
    val shown = parts.filterNotNull()
    (if (left) shown else shown.asReversed()).forEach { it() }
}

@Composable
internal fun Speed(c: Cabin, modifier: Modifier) = PanelSpeed(c.k, modifier, rests = true)

/** The map as a picture inside the theme's own frame. */
@Composable
internal fun FramedMap(c: Cabin, modifier: Modifier, footEnd: Dp = 0.dp) {
    val t = LocalHelm.current
    val inset = when (t.tile) { TileStyle.Deck -> PaddingValues(11.dp); TileStyle.Paper -> PaddingValues(top = 9.dp, bottom = 2.dp); TileStyle.Hairline -> PaddingValues(vertical = 2.dp); else -> PaddingValues(if (t.tile > TileStyle.Framed) 0.dp else 3.dp) }
    Box(modifier.tileBody(t, live = true).padding(inset).then(if (t.tile == TileStyle.Deck) Modifier.clip(t.smallShape) else if (t.tile > TileStyle.Framed) Modifier.clip(t.shape) else Modifier.clipToBounds())) { MapSpace(c.k, c.map, c.form, 0.dp, 0.dp, c.moving, footEnd = footEnd) }
}

@Composable
internal fun Centre(c: Cabin, modifier: Modifier) = if (c.onMap) FramedMap(c, modifier) else c.main(modifier.enter(c.space))

/** A quiet clock for the end of a menu bar, where no panel has room for one. */
@Composable
internal fun BarClock(c: Cabin) {
    val t = LocalHelm.current
    val text = time(c.k).first
    val f = t.clock.figures
    BigFigures(text, if (f == Figures.Type) 36f else 28f, f)
}

@Composable
private fun Cluster(c: Cabin, w: Dp, h: Dp, bar: Dp) {
    val t = LocalHelm.current
    val gap = t.gap.dp
    if (c.portrait) return Column(Modifier.fillMaxSize().padding(gap), Arrangement.spacedBy(gap)) {
        Centre(c, Modifier.weight(1f).fillMaxWidth())
        val d = minOf(w * 0.40f, 300.dp)
        if (c.panelled) Sides(c.left, Modifier.fillMaxWidth().height(d), gap, { Speed(c, Modifier.size(d)) }, {
            Column(Modifier.weight(1f).fillMaxHeight().tileBody(t).padding(14.dp), Arrangement.SpaceBetween) { TimeAndWeather(c.k, 48, Modifier.fillMaxWidth().padding(8.dp)); Box(Modifier.fillMaxWidth().shelf().padding(10.dp)) { Shelf(c.k, c.space, false) } }
        })
        ThemedRail(c.items, false, Modifier.fillMaxWidth().height(bar))
    }
    val two = c.panelled && w >= 1100.dp
    val allowed by remember(c.k) { derivedStateOf { c.k.drive().hasPermission } }
    val foot = if (h < 560.dp) 96.dp else 160.dp
    val d = minOf(w * (if (two) 0.26f else 0.30f), h - bar - gap * 3 - foot, 400.dp).coerceAtLeast(190.dp)
    if (c.onMap) Box(Modifier.fillMaxSize().padding(bottom = bar + gap)) {
        val near = d + gap
        val far = if (two) d + gap else 0.dp
        MapSpace(c.k, c.map, c.form, if (c.left) near else far, if (c.left) far else near, c.moving)
    }
    Column(Modifier.fillMaxSize().padding(gap), Arrangement.spacedBy(gap)) {
        Sides(c.left, Modifier.weight(1f).fillMaxWidth(), gap,
            if (!c.panelled) null else ({
                Column(Modifier.width(d).fillMaxHeight(), Arrangement.spacedBy(gap)) {
                    Speed(c, Modifier.size(d).then(if (allowed) Modifier else Modifier.tileBody(t).padding(12.dp)))
                    Box(Modifier.weight(1f).fillMaxWidth().tileBody(t).padding(horizontal = if (two) 20.dp else 12.dp), Alignment.Center) {
                        if (two) DriveCard(c) else Shelf(c.k, c.space, false, d >= 260.dp)
                    }
                }
            }),
            { if (c.onMap) Spacer(Modifier.weight(1f)) else c.main(Modifier.weight(1f).fillMaxHeight().enter(c.space)) },
            if (!two) null else ({
                Column(Modifier.width(d).fillMaxHeight(), Arrangement.spacedBy(gap)) {
                    val cal = remember(c.k.minute()) { java.util.Calendar.getInstance().apply { timeInMillis = c.k.minute() } }
                    ChronoDial(cal.get(java.util.Calendar.HOUR_OF_DAY), cal.get(java.util.Calendar.MINUTE), time(c.k).second, Modifier.size(d))
                    BoxWithConstraints(Modifier.weight(1f).fillMaxWidth().tileBody(t).padding(horizontal = 12.dp), Alignment.Center) { Shelf(c.k, c.space, maxHeight > 196.dp, d >= 260.dp) }
                }
            }),
        )
        ThemedRail(c.items, false, Modifier.fillMaxWidth().height(bar), lead = if (c.panelled && !two) ({ BarClock(c) }) else null)
    }
}

@Composable
private fun Islands(c: Cabin, w: Dp, h: Dp, bar: Dp) {
    val t = LocalHelm.current
    val col = t.colors
    val gap = t.gap.dp
    val low = h < 560.dp && !c.portrait
    // On a low screen the next turn takes the strip's place, and time and song move beside it.
    val turn by remember(c.k) { derivedStateOf { c.k.trek().let { it is Trek.Going || it is Trek.Idle && c.k.nextTurn() != null } } }
    val going by remember(c.k) { derivedStateOf { c.k.trek() is Trek.Going } }
    val beside = low && c.onMap && turn
    // While a route is being picked, the map needs all the height there is.
    val picking by remember(c.k) { derivedStateOf { c.k.trek() is Trek.Ready } }
    val bare = beside || low && c.onMap && picking
    val strip = if (bare) 0.dp else if (!low) 84.dp else if (c.space == Space.Music) 60.dp else Touch
    val s = if (c.portrait) (w * 0.30f).coerceIn(160.dp, 240.dp) else (h * 0.36f).coerceIn(164.dp, 270.dp)
    // In portrait the speed sits above the menu bar, otherwise beside it.
    val dock = bar + gap
    if (c.onMap) MapSpace(
        c.k, c.map, c.form, 0.dp, 0.dp, c.moving, top = strip, bottom = dock, buttons = !beside,
        footStart = if (c.left) s + gap - 8.dp else 0.dp, footEnd = if (c.left) 0.dp else s + gap - 8.dp,
    )
    Column(Modifier.fillMaxSize()) {
        // The song lives in the strip at the top, so nothing has to cover the map for it.
        if (!bare) Row(
            Modifier.fillMaxWidth().height(strip).then(if (c.onMap) Modifier.drawBehind { drawRect(Brush.verticalGradient(0f to col.bg.copy(alpha = 0.97f), 0.80f to col.bg.copy(alpha = 0.92f), 1f to col.bg.copy(alpha = 0f))) } else Modifier).padding(horizontal = gap + 6.dp),
            Arrangement.spacedBy(20.dp), Alignment.CenterVertically,
        ) {
            val (clock, date) = time(c.k)
            Column { BigFigures(clock, 42f, t.clock.figures); if (w > 900.dp) Label(date) }
            Box(Modifier.weight(1f)) { StripSong(c, w > 900.dp) }
            val sky = c.k.weather()
            if (sky != null && c.k.config.weatherEnabled) Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) { HelmIcon(sky.sky.icon(sky.isDay), col.secondary, 38.dp, description = sky.sky.label); HText(c.k.config.temp(sky.tempC), t.title(28.sp)) }
        }
        if (c.onMap) Spacer(Modifier.weight(1f)) else Sides(c.left, Modifier.weight(1f).fillMaxWidth().padding(horizontal = gap), gap,
            if (!c.panelled || c.portrait) null else ({
                Column(Modifier.width(s.coerceAtLeast(210.dp)).fillMaxHeight().tileBody(t).padding(12.dp), Arrangement.spacedBy(10.dp)) {
                    Speed(c, Modifier.weight(1f).fillMaxWidth())
                    if (h > 560.dp || going || c.space == Space.Music) Box(Modifier.fillMaxWidth().shelf()) { Shelf(c.k, c.space, false, false) }
                }
            }),
            { c.main(Modifier.weight(1f).fillMaxHeight().enter(c.space)) },
        )
        if (c.portrait && c.panelled && !c.onMap) Row(Modifier.fillMaxWidth().padding(start = gap, end = gap, top = gap).height(190.dp).tileBody(t).padding(12.dp), Arrangement.spacedBy(gap), Alignment.CenterVertically) {
            Speed(c, Modifier.size(166.dp)); Box(Modifier.weight(1f)) { Shelf(c.k, c.space, false) }
        }
        if (c.portrait || !c.onMap) ThemedRail(c.items, false, Modifier.fillMaxWidth().padding(gap).height(bar))
        else Sides(c.left, Modifier.fillMaxWidth().padding(gap).height(bar), gap, { Spacer(Modifier.width(s)) }, { ThemedRail(c.items, false, Modifier.weight(1f).fillMaxHeight()) })
    }
    if (beside) Box(Modifier.fillMaxSize().padding(14.dp), Alignment.TopEnd) {
        val now = c.k.now()
        Column(Modifier.width(172.dp).height(148.dp).tileBody(t).padding(horizontal = 8.dp, vertical = 6.dp), Arrangement.SpaceBetween, Alignment.CenterHorizontally) {
            BigFigures(time(c.k).first, 38f, t.clock.figures, Modifier.padding(top = 8.dp))
            Row {
                IconButton(if (now.playing) Icon.Pause else Icon.Play, if (now.playing) "Pause" else "Play", tint = col.primary, onClick = c.k::mediaPlayPause)
                IconButton(Icon.Next, "Next track", iconSize = 30.dp, onClick = c.k::mediaNext)
            }
        }
    }
    if (c.onMap) Box(Modifier.fillMaxSize().padding(start = gap, end = gap, bottom = if (c.portrait) dock + gap else gap), if (c.left) Alignment.BottomStart else Alignment.BottomEnd) {
        Speed(c, Modifier.size(s).tileBody(t).padding(12.dp))
    }
}

/** Song and controls on one line. */
@Composable
private fun StripSong(c: Cabin, roomy: Boolean) {
    val t = LocalHelm.current
    val now = c.k.now()
    if (c.space == Space.Music) return
    Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally), Alignment.CenterVertically) {
        Row(Modifier.weight(1f, fill = false).height(Touch).tap("Open music") { c.k.show(Space.Music) }.padding(horizontal = 8.dp), Arrangement.spacedBy(14.dp), Alignment.CenterVertically) {
            if (roomy) AlbumArt(now, 58.dp)
            Column(Modifier.weight(1f, fill = false)) { Plain(now.title.ifBlank { Words.tr("Music") }, t.body(21.sp)); PlainLabel(now.artist.ifBlank { Words.tr(NOTHING_ON) }) }
        }
        if (roomy) IconButton(Icon.Previous, "Previous track", iconSize = 30.dp, onClick = c.k::mediaPrevious)
        IconButton(if (now.playing) Icon.Pause else Icon.Play, if (now.playing) "Pause" else "Play", tint = t.colors.primary, onClick = c.k::mediaPlayPause)
        IconButton(Icon.Next, "Next track", iconSize = 30.dp, onClick = c.k::mediaNext)
    }
}

@Composable
private fun Columns(c: Cabin, w: Dp, h: Dp, bar: Dp) {
    val t = LocalHelm.current
    val gap = t.gap.dp
    val low = h < 560.dp
    Column(Modifier.fillMaxSize().padding(gap), Arrangement.spacedBy(gap)) {
        ThemedRail(c.items, false, Modifier.fillMaxWidth().height(bar))
        if (c.portrait) {
            Centre(c, Modifier.weight(1f).fillMaxWidth())
            if (c.panelled) LowPanel(c.k, c.space, c.left, Modifier.fillMaxWidth().height(236.dp), rests = true)
            return@Column
        }
        val side = (w * if (c.form == FormFactor.UltraWide) 0.24f else 0.31f).coerceIn(232.dp, 420.dp)
        val more = c.form == FormFactor.UltraWide && c.panelled
        Sides(c.left, Modifier.weight(1f).fillMaxWidth(), gap + 2.dp,
            if (!c.panelled) null else ({
                Column(Modifier.width(side).fillMaxHeight().tileBody(t).padding(top = if (low) 12.dp else 20.dp, start = if (t.look.crisp) 12.dp else 8.dp, end = if (t.look.crisp) 12.dp else 8.dp, bottom = 8.dp), Arrangement.spacedBy(if (low) 6.dp else 12.dp)) {
                    TimeAndWeather(c.k, if (low) 42 else 66, Modifier.fillMaxWidth())
                    Spacer(Modifier.fillMaxWidth().shelf())
                    Speed(c, Modifier.weight(1f).fillMaxWidth())
                    Box(Modifier.fillMaxWidth().shelf().padding(top = 6.dp)) { Shelf(c.k, c.space, !low, side >= 260.dp) }
                }
            }),
            { Centre(c, Modifier.weight(1f).fillMaxHeight()) },
            if (!more) null else ({ Companion(c.k, c.space, c.moving, Modifier.width((w * 0.26f).coerceIn(280.dp, 480.dp)).fillMaxHeight()) }),
        )
    }
}

@Composable
private fun Deck(c: Cabin, w: Dp, h: Dp, bar: Dp) {
    val t = LocalHelm.current
    val gap = t.gap.dp
    val low = h < 560.dp
    @Composable fun Clock(m: Modifier, high: Dp) = Box(m.tileBody(t).padding(horizontal = if (low) 10.dp else 22.dp, vertical = 6.dp), Alignment.Center) { TimeAndWeather(c.k, ((high.value - 12f) * (if (low) 0.50f else 0.56f)).toInt(), Modifier.fillMaxWidth()) }
    Column(Modifier.fillMaxSize().padding(gap), Arrangement.spacedBy(gap)) {
        if (c.portrait) {
            Centre(c, Modifier.weight(1f).fillMaxWidth())
            if (c.panelled) Sides(c.left, Modifier.fillMaxWidth().height(240.dp), gap, { Speed(c, Modifier.weight(0.46f).fillMaxHeight().tileBody(t).padding(18.dp)) }, {
                Column(Modifier.weight(0.54f).fillMaxHeight(), Arrangement.spacedBy(gap)) { Clock(Modifier.weight(1f).fillMaxWidth(), 116.dp); Box(Modifier.fillMaxWidth().tileBody(t).padding(14.dp)) { Shelf(c.k, c.space, false) } }
            })
        } else {
            val rack = (w * if (c.form == FormFactor.UltraWide) 0.25f else 0.30f).coerceIn(236.dp, 420.dp)
            val more = c.form == FormFactor.UltraWide && c.panelled
            Sides(c.left, Modifier.weight(1f).fillMaxWidth(), gap,
                if (!c.panelled) null else ({
                    Column(Modifier.width(rack).fillMaxHeight(), Arrangement.spacedBy(gap)) {
                        val high = if (low) 84.dp else 124.dp
                        Clock(Modifier.fillMaxWidth().height(high), high)
                        Speed(c, Modifier.weight(1f).fillMaxWidth().tileBody(t).padding(if (low) 10.dp else 20.dp))
                        Box(Modifier.fillMaxWidth().tileBody(t).padding(if (low) 6.dp else 18.dp)) { Shelf(c.k, c.space, h > 640.dp, rack >= 260.dp) }
                    }
                }),
                { Centre(c, Modifier.weight(1f).fillMaxHeight()) },
                if (!more) null else ({ Companion(c.k, c.space, c.moving, Modifier.width((w * 0.26f).coerceIn(280.dp, 480.dp)).fillMaxHeight()) }),
            )
        }
        ThemedRail(c.items, false, Modifier.fillMaxWidth().height(bar + if (t.look.crisp) 0.dp else 6.dp))
    }
}

@Composable
private fun Flight(c: Cabin, w: Dp, h: Dp, bar: Dp) {
    val t = LocalHelm.current
    val gap = t.gap.dp
    val low = h < 560.dp
    val compass = if (low) 48.dp else 58.dp
    if (c.portrait) return Column(Modifier.fillMaxSize().padding(gap), Arrangement.spacedBy(gap)) {
        Box(Modifier.weight(1f).fillMaxWidth()) {
            if (c.onMap) { MapSpace(c.k, c.map, c.form, 0.dp, 0.dp, c.moving, top = compass); HeadingTape({ c.k.drive().headingDeg }, Modifier.fillMaxWidth().height(compass)) } else c.main(Modifier.fillMaxSize())
        }
        if (c.panelled) Sides(c.left, Modifier.fillMaxWidth().height(240.dp), gap, { Speed(c, Modifier.width(190.dp).fillMaxHeight()) }, {
            Column(Modifier.weight(1f).fillMaxHeight().tileBody(t).padding(16.dp), Arrangement.SpaceBetween) { TimeAndWeather(c.k, 46, Modifier.fillMaxWidth()); Box(Modifier.fillMaxWidth().shelf().padding(top = 8.dp)) { Shelf(c.k, c.space, false) } }
        })
        ThemedRail(c.items, false, Modifier.fillMaxWidth().height(bar))
    }
    val tape = if (w < 1000.dp) 164.dp else 178.dp
    val pages = c.panelled && w >= 1000.dp
    val info = (w * 0.25f).coerceIn(290.dp, 340.dp)
    if (c.onMap) Box(Modifier.fillMaxSize().padding(bottom = bar + gap)) {
        val near = tape + gap
        val far = if (pages) info + gap else 0.dp
        MapSpace(c.k, c.map, c.form, if (c.left) near else far, if (c.left) far else near, c.moving, top = compass + gap)
    }
    Column(Modifier.fillMaxSize().padding(gap), Arrangement.spacedBy(gap)) {
        Sides(c.left, Modifier.weight(1f).fillMaxWidth(), gap,
            if (!c.panelled) null else ({
                Column(Modifier.width(tape).fillMaxHeight().tileBody(t).padding(8.dp), Arrangement.spacedBy(6.dp)) {
                    Speed(c, Modifier.weight(1f).fillMaxWidth())
                    if (!pages) Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween) {
                        val now = c.k.now()
                        IconButton(if (now.playing) Icon.Pause else Icon.Play, if (now.playing) "Pause" else "Play", size = 72.dp, onClick = c.k::mediaPlayPause)
                        IconButton(Icon.Next, "Next track", size = 72.dp, onClick = c.k::mediaNext)
                    }
                }
            }),
            { Box(Modifier.weight(1f).fillMaxHeight()) { if (c.onMap) HeadingTape({ c.k.drive().headingDeg }, Modifier.fillMaxWidth().height(compass)) else c.main(Modifier.fillMaxSize()) } },
            if (!pages) null else ({
                Column(Modifier.width(info).fillMaxHeight().tileBody(t).padding(horizontal = 12.dp, vertical = if (low) 10.dp else 16.dp), Arrangement.SpaceBetween) {
                    TimeAndWeather(c.k, if (low) 42 else 52, Modifier.fillMaxWidth())
                    if (h >= 440.dp) FlightData(c)
                    Box(Modifier.fillMaxWidth().shelf().padding(top = 10.dp)) { Shelf(c.k, c.space, !low, true) }
                }
            }),
        )
        ThemedRail(c.items, false, Modifier.fillMaxWidth().height(bar), lead = if (c.panelled && !pages) ({ BarClock(c) }) else null)
    }
}

/** Under the speed when a real clock already shows the time: the weather, and as much of the drive as fits. */
@Composable
private fun DriveCard(c: Cabin) = BoxWithConstraints(Modifier.fillMaxWidth()) {
    val t = LocalHelm.current
    val sky = if (c.k.config.weatherEnabled) c.k.weather() else null
    val lines = ((maxHeight - if (sky != null) 66.dp else 12.dp) / 38.dp).toInt().coerceIn(if (sky == null) 1 else 0, 3)
    Column(Modifier.fillMaxWidth(), Arrangement.spacedBy(if (lines > 1) 14.dp else 4.dp)) {
        if (sky != null) Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
            HelmIcon(sky.sky.icon(sky.isDay), t.colors.primary, 40.dp); HText(c.k.config.temp(sky.tempC), t.number(34.sp)); Label(sky.sky.label, Modifier.weight(1f))
        }
        if (lines > 0) FlightData(c, listOf(2, 3, 1).take(lines))
    }
}

/** Heading, height, trip and average, set out like the data block of a flight display. */
@Composable
internal fun FlightData(c: Cabin, which: List<Int> = listOf(0, 1, 2, 3)) {
    val t = LocalHelm.current
    val drive = c.k.drive()
    val trip = c.k.trip()
    val (dist, unit) = c.k.config.distance(trip.meters)
    val rows = listOf(
        "Heading" to (drive.headingDeg?.let { "%03d°".format(Math.round(it).mod(360)) } ?: "–"),
        "Altitude" to (drive.altitudeM?.let { Math.round(it).toString() + " m" } ?: "–"),
        "Trip" to "$dist ${Words.tr(unit)}",
        "Average" to "${Math.round(trip.averageMps * c.k.config.speedUnit.perMps)} ${Words.tr(c.k.config.speedUnit.label)}",
    )
    Column(Modifier.fillMaxWidth(), Arrangement.spacedBy(10.dp)) {
        which.map { rows[it] }.forEach { (name, value) -> Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween, Alignment.CenterVertically) { Label(name); Plain(value, t.title(23.sp, t.colors.primary), align = TextAlign.End) } }
    }
}
