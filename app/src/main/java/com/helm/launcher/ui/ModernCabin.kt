package com.helm.launcher.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.coerceAtLeast
import androidx.compose.ui.unit.coerceIn
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.helm.launcher.data.Space
import com.helm.launcher.data.Words
import com.helm.launcher.map.Trek
import com.helm.launcher.system.NowPlaying
import com.helm.launcher.theme.CabinStyle
import com.helm.launcher.theme.HelmTheme
import com.helm.launcher.theme.LocalHelm
import com.helm.launcher.theme.PickStyle
import com.helm.launcher.theme.face
import com.helm.launcher.theme.readableOn
import com.helm.launcher.theme.kept
import com.helm.launcher.theme.still
import com.helm.launcher.theme.tileBody

/** The arrangements of the modern themes. Everything on them is real: what Dashscape doesn't know, it leaves out. */
@Composable
internal fun ModernCabin(c: Cabin, style: CabinStyle, w: Dp, h: Dp, bar: Dp) {
    if (c.portrait) return Upright(c, w, bar, style)
    when (style) {
        CabinStyle.Split -> Split(c, w, h, bar)
        CabinStyle.Triptych -> Triptych(c, w, h, bar)
        CabinStyle.Hero -> Hero(c, w, h)
        CabinStyle.Halo -> Halo(c, w, h, bar)
        CabinStyle.Sonar -> Sonar(c, w, h, bar)
        CabinStyle.Bento -> Bento(c, w, h, bar)
        CabinStyle.Capsule -> Capsule(c, w, h, bar)
        CabinStyle.Quad -> Quad(c, w, h)
        CabinStyle.Lounge -> Lounge(c, w, h, bar)
        CabinStyle.Tiles -> Tiles(c, w, h)
        CabinStyle.Panorama -> Panorama(c, w, h, bar)
        CabinStyle.Sidebar -> Sidebar(c, w, h)
        else -> ShowCabin(c, style, w, h, bar)
    }
}

// Small parts the arrangements share.

/** Time on the left, weather on the right, on one line. */
@Composable
internal fun TopLine(c: Cabin, modifier: Modifier = Modifier, size: Float = 30f) {
    val t = LocalHelm.current
    val sky = c.k.weather()?.takeIf { c.k.config.weatherEnabled }
    Row(modifier.fillMaxWidth(), Arrangement.SpaceBetween, Alignment.CenterVertically) {
        HText(time(c.k).first, t.number(size.sp))
        if (sky != null) Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) { HelmIcon(sky.sky.icon(sky.isDay), t.colors.primary, (size * 0.95f).dp, description = sky.sky.label); HText(c.k.config.temp(sky.tempC), t.title((size * 0.76f).sp)) }
    }
}

/** A line of status across the whole screen: day and weather, the time in the middle, the journey at the end. */
@Composable
internal fun Status(c: Cabin, high: Dp, modifier: Modifier = Modifier) {
    val t = LocalHelm.current
    val sky = c.k.weather()?.takeIf { c.k.config.weatherEnabled }
    val (clock, date) = time(c.k)
    Row(modifier.fillMaxWidth().height(high).padding(horizontal = 12.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
        Row(Modifier.weight(1f), Arrangement.spacedBy(14.dp), Alignment.CenterVertically) {
            Plain(date, t.body(21.sp))
            if (sky != null) { HText(c.k.config.temp(sky.tempC), t.body(21.sp)); HelmIcon(sky.sky.icon(sky.isDay), t.colors.primary, 30.dp, description = sky.sky.label) }
        }
        HText(clock, t.number((high.value * 0.62f).coerceIn(26f, 40f).sp))
        val there = c.k.reaching()
        val (dist, unit) = c.k.config.distance(c.k.trip().meters)
        Row(Modifier.weight(1f), Arrangement.spacedBy(10.dp, Alignment.End), Alignment.CenterVertically) {
            HelmIcon(if (there != null) Icon.Flag else Icon.Route, t.colors.primary, 26.dp)
            Plain(there?.first ?: "$dist ${Words.tr(unit)}", t.body(21.sp))
        }
    }
}

/** The day at a glance: a large clock, the date, and the sky if it is known. */
@Composable
internal fun TimeCard(c: Cabin, modifier: Modifier) = BoxWithConstraints(modifier, Alignment.CenterStart) {
    val t = LocalHelm.current
    val sky = c.k.weather()?.takeIf { c.k.config.weatherEnabled }
    val (clock, date) = time(c.k)
    val f = t.clock.figures
    val beside = maxWidth > maxHeight * 1.5f || maxHeight < 150.dp
    val size = if (beside) minOf(maxHeight.value * 0.56f, maxWidth.value * 0.24f, 84f) else minOf(maxHeight.value * 0.30f, maxWidth.value * 0.34f, 96f)
    @Composable fun Sky(big: Boolean) { if (sky != null) Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
        HelmIcon(sky.sky.icon(sky.isDay), t.colors.primary, if (big) 44.dp else 36.dp, description = sky.sky.label)
        Column { HText(c.k.config.temp(sky.tempC), t.title(if (big) 28.sp else 23.sp)); if (big) HText(sky.sky.label, t.label(17.sp)) }
    } }
    if (beside) Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween, Alignment.CenterVertically) {
        Column(Modifier.weight(1f, false), Arrangement.spacedBy(5.dp)) { BigFigures(clock, size * (if (f == Figures.Type) 1f else 0.74f), f); Label(date) }
        Sky(false)
    } else Column(Modifier.fillMaxSize(), Arrangement.SpaceEvenly, Alignment.CenterHorizontally) { BigFigures(clock, size * (if (f == Figures.Type) 1f else 0.74f), f); Label(date); Sky(true) }
}

@Composable
internal fun Stat(name: String, value: String, modifier: Modifier = Modifier, size: Int = 23) {
    val t = LocalHelm.current
    Column(modifier, Arrangement.spacedBy(2.dp), Alignment.CenterHorizontally) { Plain(value, t.title(size.sp), align = TextAlign.Center); HText(name, t.label(17.sp), align = TextAlign.Center) }
}

internal fun Cabin.tripText(): String { val (d, u) = k.config.distance(k.trip().meters); return "$d ${Words.tr(u)}" }
internal fun Cabin.averageText() = "${Math.round(k.trip().averageMps * k.config.speedUnit.perMps)} ${Words.tr(k.config.speedUnit.label)}"

@Composable
internal fun Stats(c: Cabin, modifier: Modifier, height: Boolean = false, size: Int = 23) = Row(modifier, Arrangement.SpaceEvenly) {
    Stat("Trip", c.tripText(), Modifier.weight(1f), size); Stat("Average", c.averageText(), Modifier.weight(1f), size)
    val up = c.k.drive().altitudeM
    if (height && up != null) Stat("Altitude", "${Math.round(up)} m", Modifier.weight(1f))
}

@Composable
internal fun Position(now: NowPlaying, modifier: Modifier = Modifier) {
    val t = LocalHelm.current
    if (now.durationMs <= 0) return Spacer(modifier.height(10.dp))
    val tick = rememberTick(now)
    Spacer(modifier.fillMaxWidth().height(14.dp).drawBehind { level(t, now.progress(tick), 7.dp.toPx(), false) })
}

/** The song, in whatever room there is: cover on top, cover beside, or one line. */
@Composable
internal fun Player(c: Cabin, modifier: Modifier) = BoxWithConstraints(modifier, Alignment.Center) {
    val t = LocalHelm.current
    val k = c.k
    val now = k.now()
    val h = maxHeight
    val w = maxWidth
    val title = now.title.ifBlank { Words.tr("Music") }
    val by = now.artist.ifBlank { Words.tr(NOTHING_ON) }
    val open = Modifier.tap("Open music") { k.show(Space.Music) }
    @Composable fun Keys(big: Dp) {
        if (w >= big + Touch * 2 + big * 0.36f) return Transport(k, now, big, Touch, Modifier.fillMaxWidth())
        Row(Modifier.fillMaxWidth(), Arrangement.SpaceEvenly) {
            if (t.look.full && w >= Touch * 3) IconButton(Icon.Previous, "Previous track", onClick = k::mediaPrevious)
            IconButton(if (now.playing) Icon.Pause else Icon.Play, if (now.playing) "Pause" else "Play", filled = true, onClick = k::mediaPlayPause)
            IconButton(Icon.Next, "Next track", onClick = k::mediaNext)
        }
    }
    when {
        h >= 290.dp && h > w * 0.86f -> Column(Modifier.fillMaxSize(), Arrangement.SpaceBetween, Alignment.CenterHorizontally) {
            val art = minOf(w * 0.78f, h - 190.dp, 300.dp)
            Column(open.fillMaxWidth(), Arrangement.spacedBy(10.dp), Alignment.CenterHorizontally) {
                AlbumArt(now, art, Modifier.padding(top = 4.dp, bottom = 6.dp))
                Column(horizontalAlignment = Alignment.CenterHorizontally) { Plain(title, t.title(23.sp), align = TextAlign.Center); PlainLabel(by) }
            }
            Position(now)
            Keys(80.dp)
        }
        h >= 158.dp -> Column(Modifier.fillMaxSize(), Arrangement.SpaceBetween) {
            val bar = h >= 186.dp
            Row(open.fillMaxWidth().weight(1f), Arrangement.spacedBy(14.dp), Alignment.CenterVertically) {
                AlbumArt(now, (h - 80.dp - (if (bar) 26.dp else 8.dp)).coerceIn(48.dp, minOf(200.dp, w * 0.45f)))
                Column(Modifier.weight(1f), Arrangement.spacedBy(2.dp)) { Plain(title, t.title(22.sp), maxLines = if (h > 210.dp) 2 else 1); PlainLabel(by) }
            }
            if (bar) Position(now, Modifier.padding(vertical = 2.dp))
            Keys(76.dp)
        }
        else -> Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) {
            Row(open.weight(1f).height(minOf(h, 92.dp)), Arrangement.spacedBy(14.dp), Alignment.CenterVertically) {
                if (w >= 240.dp) AlbumArt(now, minOf(h - 4.dp, 80.dp, w * 0.24f))
                Column(Modifier.weight(1f), Arrangement.spacedBy(2.dp)) {
                    Plain(title, t.body(21.sp)); PlainLabel(by)
                    if (h >= 88.dp && w >= 330.dp) Position(now, Modifier.padding(top = 2.dp))
                }
            }
            if (w >= 460.dp) IconButton(Icon.Previous, "Previous track", iconSize = 30.dp, onClick = k::mediaPrevious)
            IconButton(if (now.playing) Icon.Pause else Icon.Play, if (now.playing) "Pause" else "Play", filled = w >= 330.dp, onClick = k::mediaPlayPause)
            if (w >= 330.dp) IconButton(Icon.Next, "Next track", iconSize = 30.dp, onClick = k::mediaNext)
        }
    }
}

/** What isn't on the page now: the song beside the map, the map beside the song. */
@Composable
internal fun Second(c: Cabin, modifier: Modifier, pad: Dp = 16.dp) {
    val t = LocalHelm.current
    val going by remember(c.k) { derivedStateOf { c.k.trek() is Trek.Going } }
    if (c.onMap || c.space != Space.Music && !going) return Player(c, modifier.tileBody(t).padding(pad))
    BoxWithConstraints(modifier.tileBody(t, live = true).clip(t.shape)) {
        if (maxHeight < 165.dp) return@BoxWithConstraints Box(Modifier.fillMaxSize().padding(horizontal = 12.dp), Alignment.Center) { Shelf(c.k, c.space, false) }
        Column(Modifier.fillMaxSize()) {
            Box(Modifier.weight(1f).fillMaxWidth()) {
                val map = rememberMapState(c.k)
                LiveMap(c.k, map, Offset(0.5f, 0.68f), interactive = false)
                FollowCar(c.k, map, 48f)
                Box(Modifier.fillMaxSize().tap("Open the map", t.shape) { c.k.show(Space.Map) })
            }
            Box(Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 8.dp)) { Shelf(c.k, c.space, false) }
        }
    }
}

/** Your car from above with the drive beside it. */
@Composable
internal fun CarCard(c: Cabin, modifier: Modifier) = BoxWithConstraints(modifier, Alignment.Center) {
    val t = LocalHelm.current
    val wide = maxWidth >= 300.dp
    val high = if (wide) maxHeight else maxHeight - 56.dp
    val car = @Composable { m: Modifier -> Spacer(m.kept(24.dp).drawWithCache {
        val top = CarTop(Offset(size.width / 2, size.height / 2), size.height * 0.94f, t.look.paint, t.look.signs)
        val all = still("car card", t, 24 * density) { pool(Offset(size.width / 2, size.height / 2), size.height * 0.50f, t.colors.secondary.copy(alpha = if (t.colors.isLight) 0.35f else 0.6f), 1f); top.draw(this, lights = !t.colors.isLight) }
        onDrawBehind { all() }
    }) }
    if (high < 90.dp) return@BoxWithConstraints Stats(c, Modifier.fillMaxWidth())
    val small = if (maxWidth < 200.dp) 19 else 23
    if (wide) Row(Modifier.fillMaxSize(), Arrangement.SpaceBetween, Alignment.CenterVertically) {
        Stat("Trip", c.tripText(), Modifier.weight(1f)); car(Modifier.width(high * 0.52f).height(high)); Stat("Average", c.averageText(), Modifier.weight(1f))
    } else Column(Modifier.fillMaxSize(), Arrangement.SpaceBetween, Alignment.CenterHorizontally) { car(Modifier.fillMaxWidth().weight(1f).padding(vertical = 4.dp)); Stats(c, Modifier.fillMaxWidth(), size = small) }
}

/** The last minutes of speed. Kept outside the screen, so it survives a change of page. */
internal object SpeedTrail {
    val points = mutableStateListOf<Float>()
    fun add(mps: Float) { points += mps; if (points.size > 90) points.removeAt(0) }
}

@Composable
internal fun TrailCard(c: Cabin, modifier: Modifier) {
    val t = LocalHelm.current
    val col = t.colors
    LaunchedEffect(c.k) { snapshotFlow { c.k.drive() }.collect { d -> d.speedMps?.let(SpeedTrail::add) } }
    Row(modifier.face(col.surfaceHigh).padding(horizontal = 18.dp, vertical = 10.dp), Arrangement.spacedBy(16.dp), Alignment.CenterVertically) {
        Stat("Average", c.averageText())
        Spacer(Modifier.weight(1f).fillMaxHeight().kept(6.dp).drawBehind {
            val p = SpeedTrail.points
            val mid = size.height / 2
            drawLine(col.text.copy(alpha = 0.22f), Offset(0f, mid), Offset(size.width, mid), density)
            if (p.size < 3) return@drawBehind
            val top = (p.max() * 1.1f).coerceAtLeast(4f)
            fun at(i: Int) = Offset((size.width - 6 * density) * i / (p.size - 1), size.height * (0.94f - 0.88f * p[i] / top))
            val line = Path().apply { moveTo(at(0).x, at(0).y); for (i in 1 until p.size) { val a = at(i - 1); val b = at(i); cubicTo((a.x + b.x) / 2, a.y, (a.x + b.x) / 2, b.y, b.x, b.y) } }
            drawPath(line, Brush.horizontalGradient(listOf(col.secondary.copy(alpha = 0.15f), col.primary)), style = Stroke(3 * density, cap = StrokeCap.Round, join = StrokeJoin.Round))
            drawCircle(col.primary, 5 * density, at(p.size - 1))
        })
    }
}

/** One tap to a place: home, work, and what a driver looks for on the way. */
@Composable
internal fun GoTiles(c: Cabin, modifier: Modifier, count: Int, round: Boolean = false) = Row(modifier, Arrangement.spacedBy(if (round) 6.dp else LocalHelm.current.gap.dp), Alignment.CenterVertically) {
    val t = LocalHelm.current
    val places = c.k.config.places
    @Composable fun Go(icon: Icon, name: String, onClick: () -> Unit) {
        val m = Modifier.weight(1f).fillMaxHeight()
        if (round) Box(m, Alignment.Center) { IconButton(icon, name, Modifier, fill = t.colors.surfaceHigh, tint = t.colors.primary, onClick = onClick) }
        else Column(m.tileBody(t).tap(name, t.shape, onClick = onClick).padding(4.dp), Arrangement.spacedBy(5.dp, Alignment.CenterVertically), Alignment.CenterHorizontally) { HelmIcon(icon, t.colors.primary, 32.dp); Plain(name, t.label(18.sp, t.colors.text)) }
    }
    listOf(Icon.Home to "Home", Icon.Work to "Work").take(count).forEachIndexed { i, (icon, plain) ->
        val p = places.getOrNull(i)
        Go(icon, Words.name(p?.name?.ifBlank { null } ?: plain)) { if (p?.isSet == true) { c.k.show(Space.Map); c.k.navigate(p) } else c.k.editPlaces() }
    }
    nearby.take((count - 2).coerceAtLeast(0)).forEach { n -> Go(n.icon, Words.tr(n.title)) { c.k.show(Space.Map); c.k.desk.open(n.tag) } }
}

/** Dial, time and song in one tall panel: what every arrangement comes down to on the lowest screens. */
@Composable
internal fun Tall(c: Cabin, modifier: Modifier, framed: Boolean = true, clock: Boolean = true) {
    val t = LocalHelm.current
    Column((if (framed) modifier.tileBody(t) else modifier).padding(if (framed) 12.dp else 0.dp), Arrangement.spacedBy(8.dp)) {
        if (clock) TopLine(c, Modifier.padding(horizontal = 4.dp))
        Speed(c, Modifier.weight(1f).fillMaxWidth())
        Box(Modifier.fillMaxWidth().shelf().padding(horizontal = 6.dp)) { Shelf(c.k, c.space, false, false) }
    }
}

internal val Cabin.allowed get() = k.drive().hasPermission

// The arrangements.

/** Portrait: the page on top, then dial and song next to each other. */
@Composable
private fun Upright(c: Cabin, w: Dp, bar: Dp, style: CabinStyle) {
    val gap = LocalHelm.current.gap.dp
    val open = style == CabinStyle.Halo || style == CabinStyle.Lounge || style == CabinStyle.Visor || style == CabinStyle.Track || style == CabinStyle.Atelier
    val t = LocalHelm.current
    Column(Modifier.fillMaxSize().padding(gap), Arrangement.spacedBy(gap)) {
        if (style == CabinStyle.Split || style == CabinStyle.Tiles || style == CabinStyle.Showroom || style == CabinStyle.Quarters || style == CabinStyle.Atelier) Status(c, 52.dp)
        if (style == CabinStyle.Panorama) ThemedRail(c.items, false, Modifier.fillMaxWidth().height(bar))
        Centre(c, Modifier.weight(1f).fillMaxWidth())
        if (c.panelled) Sides(c.left, Modifier.fillMaxWidth().height((w * 0.41f).coerceIn(230.dp, 350.dp)), gap,
            { Speed(c, Modifier.weight(0.46f).fillMaxHeight().then(if (open && c.allowed) Modifier else Modifier.tileBody(t).padding(12.dp))) },
            { Column(Modifier.weight(0.54f).fillMaxHeight(), Arrangement.spacedBy(gap)) { TimeCard(c, Modifier.fillMaxWidth().weight(0.33f).tileBody(t).padding(horizontal = 18.dp, vertical = 8.dp)); Second(c, Modifier.fillMaxWidth().weight(0.67f), 12.dp) } },
        )
        if (style != CabinStyle.Panorama) ThemedRail(c.items, false, Modifier.fillMaxWidth().height(bar))
    }
}

@Composable
private fun Split(c: Cabin, w: Dp, h: Dp, bar: Dp) {
    val t = LocalHelm.current
    val gap = t.gap.dp
    val low = h < 560.dp
    Column(Modifier.fillMaxSize().padding(start = gap, end = gap, bottom = gap), Arrangement.spacedBy(if (low) 8.dp else gap)) {
        Status(c, if (low) 46.dp else 58.dp)
        Sides(c.left, Modifier.weight(1f).fillMaxWidth(), gap,
            if (!c.panelled) null else ({
                Column(Modifier.width((w * 0.36f).coerceIn(270.dp, 460.dp)).fillMaxHeight(), Arrangement.spacedBy(gap)) {
                    Speed(c, (if (c.allowed) Modifier.height(if (low) 92.dp else 128.dp) else Modifier.weight(1f)).fillMaxWidth().tileBody(t).padding(horizontal = 18.dp, vertical = 8.dp))
                    if (c.allowed) Second(c, Modifier.weight(1f).fillMaxWidth(), if (low) 12.dp else 18.dp)
                }
            }),
            { Centre(c, Modifier.weight(1f).fillMaxHeight()) },
        )
        ThemedRail(c.items, false, Modifier.fillMaxWidth().height(bar))
    }
}

/** Fuel from the car's own computer, or the way still to go: the bar shows whichever is known. */
@Composable
internal fun WayBar(c: Cabin) {
    val t = LocalHelm.current
    val trek = c.k.trek() as? Trek.Going
    val fuel = c.k.health().fuelPercent
    val (name, value, part) = when {
        trek != null -> { val (d, u) = c.k.config.distance(trek.progress.left); Triple("To go", "$d ${Words.tr(u)}", (trek.progress.done / (trek.progress.done + trek.progress.left).coerceAtLeast(1.0)).toFloat().coerceIn(0f, 1f)) }
        fuel != null -> Triple("Fuel", "$fuel%", fuel / 100f)
        else -> return
    }
    Column(Modifier.fillMaxWidth(), Arrangement.spacedBy(8.dp), Alignment.CenterHorizontally) {
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) { HText(name, t.label(19.sp)); Plain(value, t.title(23.sp)) }
        Spacer(Modifier.fillMaxWidth().height(22.dp).drawBehind { level(t, part, 20.dp.toPx(), false) })
    }
}

@Composable
private fun Triptych(c: Cabin, w: Dp, h: Dp, bar: Dp) {
    val t = LocalHelm.current
    val gap = t.gap.dp
    val low = h < 560.dp
    val three = c.panelled && w >= 960.dp
    val stem = t.look.pick == PickStyle.Stem
    val rail = if (stem) (if (low) 80.dp else 88.dp) else 0.dp
    val room = w - gap * (if (stem) 3 else 2) - rail
    val body: @Composable (Modifier) -> Unit = { m ->
        Sides(c.left, m, gap,
            if (!c.panelled) null else ({
                val side = (room * (if (three) 0.27f else 0.35f)).coerceIn(236.dp, 420.dp)
                if (low || h < 640.dp) Tall(c, Modifier.width(side).fillMaxHeight(), clock = !three)
                else Column(Modifier.width(side).fillMaxHeight().tileBody(t).padding(18.dp), Arrangement.spacedBy(14.dp)) {
                    // The dial as large as the panel is wide, and the last minutes of driving in what is left.
                    Speed(c, Modifier.weight(1f, false).fillMaxWidth().aspectRatio(1f))
                    if (!c.allowed) Spacer(Modifier.weight(1f))
                    TrailCard(c, Modifier.fillMaxWidth().heightIn(min = 96.dp).height((h - (if (stem) 0.dp else bar + gap) - gap * 2 - side - 14.dp).coerceIn(96.dp, 300.dp)))
                }
            }),
            if (!three) null else ({
                Column(Modifier.width((room * 0.23f).coerceIn(206.dp, 360.dp)).fillMaxHeight().tileBody(t).padding(if (low) 12.dp else 18.dp), Arrangement.spacedBy(if (low) 6.dp else 14.dp), Alignment.CenterHorizontally) {
                    val (clock, date) = time(c.k)
                    BigFigures(clock, if (low) 46f else 58f, t.clock.figures); Label(date)
                    WayBar(c)
                    CarCard(c, Modifier.weight(1f).fillMaxWidth())
                    if (h >= 560.dp) GoTiles(c, Modifier.fillMaxWidth().height(Touch), 2, round = true)
                }
            }),
            {
                Column(Modifier.weight(1f).fillMaxHeight(), Arrangement.spacedBy(gap)) {
                    Centre(c, Modifier.weight(1f).fillMaxWidth())
                    if (c.panelled && h >= 640.dp && c.space != Space.Music) Second(c, Modifier.fillMaxWidth().height(if (h > 760.dp) 192.dp else 116.dp), 14.dp)
                }
            },
        )
    }
    if (stem) Row(Modifier.fillMaxSize().padding(gap), Arrangement.spacedBy(gap)) {
        // Away from the driver, so the dial stays closest.
        if (!c.left) ThemedRail(c.items, true, Modifier.width(rail).fillMaxHeight())
        body(Modifier.weight(1f).fillMaxHeight())
        if (c.left) ThemedRail(c.items, true, Modifier.width(rail).fillMaxHeight())
    } else Column(Modifier.fillMaxSize().padding(gap), Arrangement.spacedBy(gap)) { body(Modifier.weight(1f).fillMaxWidth()); ThemedRail(c.items, false, Modifier.fillMaxWidth().height(bar)) }
}

@Composable
private fun Hero(c: Cabin, w: Dp, h: Dp) {
    val t = LocalHelm.current
    val gap = t.gap.dp
    val low = h < 560.dp
    Sides(c.left, Modifier.fillMaxSize().padding(gap), gap,
        { ThemedRail(c.items, true, Modifier.width(if (low) 76.dp else 88.dp).fillMaxHeight()) },
        if (!c.panelled) null else ({
            Column(Modifier.width((w * (if (low && w < 960.dp) 0.31f else 0.34f)).coerceIn(236.dp, 500.dp)).fillMaxHeight().tileBody(t).padding(14.dp), Arrangement.spacedBy(10.dp)) {
                TopLine(c, Modifier.padding(horizontal = 4.dp), if (low) 28f else 34f)
                Speed(c, Modifier.weight(1f).fillMaxWidth())
                if (low) Box(Modifier.fillMaxWidth().shelf().padding(horizontal = 6.dp)) { Shelf(c.k, c.space, false, false) } else Stats(c, Modifier.fillMaxWidth().shelf().padding(vertical = 10.dp), w >= 1100.dp)
            }
        }),
        {
            Column(Modifier.weight(1f).fillMaxHeight(), Arrangement.spacedBy(gap)) {
                Centre(c, Modifier.weight(1f).fillMaxWidth())
                if (c.panelled && !low) Row(Modifier.fillMaxWidth().height(if (h > 700.dp) 192.dp else 108.dp), Arrangement.spacedBy(gap)) {
                    Second(c, Modifier.weight(1.7f).fillMaxHeight(), 14.dp)
                    if (w >= 1100.dp) GoTiles(c, Modifier.weight(1f).fillMaxHeight(), 2)
                }
            }
        },
    )
}

@Composable
private fun Halo(c: Cabin, w: Dp, h: Dp, bar: Dp) {
    val t = LocalHelm.current
    val gap = t.gap.dp
    val low = h < 560.dp
    val three = c.panelled && w >= 1180.dp && !low
    Column(Modifier.fillMaxSize().padding(gap), Arrangement.spacedBy(gap), Alignment.CenterHorizontally) {
        Sides(c.left, Modifier.weight(1f).fillMaxWidth(), gap,
            if (!three) null else ({
                Column(Modifier.width((w * 0.232f).coerceIn(240.dp, 360.dp)).fillMaxHeight(), Arrangement.spacedBy(gap)) {
                    TimeCard(c, Modifier.fillMaxWidth().height(116.dp).tileBody(t).padding(18.dp))
                    Second(c, Modifier.weight(1f).fillMaxWidth())
                }
            }),
            if (!c.panelled) null else ({
                if (three) Column(Modifier.width((w * 0.30f).coerceIn(340.dp, 560.dp)).fillMaxHeight(), Arrangement.spacedBy(gap)) {
                    Speed(c, Modifier.weight(1f).fillMaxWidth()); Stats(c, Modifier.fillMaxWidth().tileBody(t).padding(vertical = 12.dp))
                } else if (low) Tall(c, Modifier.width((w * 0.36f).coerceIn(250.dp, 420.dp)).fillMaxHeight(), framed = false)
                else Column(Modifier.width((w * 0.36f).coerceIn(300.dp, 420.dp)).fillMaxHeight(), Arrangement.spacedBy(gap)) {
                    TopLine(c, Modifier.padding(horizontal = 8.dp), 34f)
                    Speed(c, Modifier.weight(1f).fillMaxWidth())
                    Second(c, Modifier.fillMaxWidth().height(96.dp), 12.dp)
                }
            }),
            { Centre(c, Modifier.weight(1f).fillMaxHeight()) },
        )
        ThemedRail(c.items, false, Modifier.widthIn(max = 860.dp).fillMaxWidth().height(bar))
    }
}

@Composable
private fun Sonar(c: Cabin, w: Dp, h: Dp, bar: Dp) {
    val t = LocalHelm.current
    val gap = t.gap.dp
    val low = h < 560.dp
    Column(Modifier.fillMaxSize().padding(gap), Arrangement.spacedBy(gap), Alignment.CenterHorizontally) {
        Sides(c.left, Modifier.weight(1f).fillMaxWidth(), gap,
            if (!c.panelled) null else ({
                val m = Modifier.width((w * 0.36f).coerceIn(250.dp, 540.dp)).fillMaxHeight()
                if (low) Tall(c, m) else Speed(c, m.tileBody(t).padding(16.dp))
            }),
            {
                Column(Modifier.weight(1f).fillMaxHeight(), Arrangement.spacedBy(gap)) {
                    if (c.panelled && !low) Row(Modifier.fillMaxWidth().height(if (h > 700.dp) 124.dp else 100.dp), Arrangement.spacedBy(gap)) {
                        // The sky card is lit in the theme's own violet, white on top of it.
                        CompositionLocalProvider(LocalHelm provides t.lit()) { TimeCard(c, Modifier.weight(1f).fillMaxHeight().clip(t.shape).background(Brush.linearGradient(listOf(lerp(t.colors.secondary, Color.White, 0.06f), lerp(t.colors.secondary, t.colors.bg, 0.45f)))).padding(horizontal = 18.dp, vertical = 10.dp)) }
                        Second(c, Modifier.weight(1.4f).fillMaxHeight(), 12.dp)
                    }
                    Centre(c, Modifier.weight(1f).fillMaxWidth())
                }
            },
        )
        ThemedRail(c.items, false, Modifier.widthIn(max = 900.dp).fillMaxWidth().height(bar))
    }
}

/** For text on a panel in the theme's second colour. */
internal fun HelmTheme.lit(): HelmTheme { val ink = readableOn(colors.secondary); return copy(colors = colors.copy(text = ink, muted = ink.copy(alpha = 0.86f), primary = ink)) }

/** For the one tile that is white among dark ones. */
internal fun HelmTheme.white() = copy(colors = colors.copy(bg = Color.White, surface = Color.White, surfaceHigh = Color(0xFFE9EAF1), primary = colors.secondary, text = Color(0xFF0D111C), muted = Color(0xFF4A5062)))

@Composable
private fun Bento(c: Cabin, w: Dp, h: Dp, bar: Dp) {
    val t = LocalHelm.current
    val gap = t.gap.dp
    val low = h < 560.dp
    val more = c.panelled && w >= 1100.dp
    @Composable fun White(m: Modifier) = CompositionLocalProvider(LocalHelm provides t.white()) { TimeCard(c, m.background(Color.White, t.shape).padding(horizontal = 16.dp, vertical = 8.dp)) }
    Column(Modifier.fillMaxSize().padding(gap), Arrangement.spacedBy(gap)) {
        Sides(c.left, Modifier.weight(1f).fillMaxWidth(), gap,
            if (!c.panelled) null else ({
                Column(Modifier.width((w * (if (more) 0.24f else 0.32f)).coerceIn(248.dp, 400.dp)).fillMaxHeight(), Arrangement.spacedBy(gap)) {
                    White(Modifier.fillMaxWidth().height(if (low) 86.dp else 112.dp))
                    Speed(c, Modifier.weight(1f).fillMaxWidth().tileBody(t).then(if (c.allowed) Modifier else Modifier.padding(12.dp)))
                    if (!more) Second(c, Modifier.fillMaxWidth().height(if (low) 92.dp else 108.dp), if (low) 8.dp else 14.dp)
                }
            }),
            { Centre(c, Modifier.weight(1f).fillMaxHeight()) },
            if (!more) null else ({
                Column(Modifier.width((w * 0.232f).coerceIn(232.dp, 360.dp)).fillMaxHeight(), Arrangement.spacedBy(gap)) {
                    Second(c, Modifier.weight(1f).fillMaxWidth(), if (low) 12.dp else 16.dp)
                    GoTiles(c, Modifier.fillMaxWidth().height(if (low) 88.dp else 104.dp), 2)
                    if (h > 640.dp) Stats(c, Modifier.fillMaxWidth().tileBody(t).padding(vertical = 14.dp))
                }
            }),
        )
        ThemedRail(c.items, false, Modifier.fillMaxWidth().height(bar))
    }
}

@Composable
private fun Capsule(c: Cabin, w: Dp, h: Dp, bar: Dp) {
    val t = LocalHelm.current
    val gap = t.gap.dp
    val low = h < 560.dp
    val three = c.panelled && w >= 960.dp && !low
    val high = h - bar - gap * 3
    Column(Modifier.fillMaxSize().padding(gap), Arrangement.spacedBy(gap), Alignment.CenterHorizontally) {
        if (!c.panelled || !c.allowed) Sides(c.left, Modifier.weight(1f).fillMaxWidth(), gap, if (!c.panelled) null else ({ Tall(c, Modifier.width(280.dp).fillMaxHeight()) }), { Centre(c, Modifier.weight(1f).fillMaxHeight()) })
        else Box(Modifier.weight(1f).fillMaxWidth().tileBody(t.copy(radius = if (three) high.value * 0.44f else 60f))) {
            val inner = t.copy(radius = if (three) 26f else 34f)
            Sides(c.left, Modifier.fillMaxSize().padding(if (three) 14.dp else 10.dp), if (three) 14.dp else 10.dp,
                {
                    val side = (w * (if (three) 0.23f else 0.32f)).coerceIn(226.dp, 420.dp)
                    CompositionLocalProvider(LocalFlip provides !c.left) {
                        if (three) Speed(c, Modifier.width(side).fillMaxHeight())
                        else Column(Modifier.width(side).fillMaxHeight().padding(vertical = 4.dp), Arrangement.spacedBy(4.dp)) {
                            TopLine(c, Modifier.padding(horizontal = 26.dp), 27f)
                            Speed(c, Modifier.weight(1f).fillMaxWidth())
                            Box(Modifier.padding(start = 22.dp)) { Shelf(c.k, c.space, false, false) }
                        }
                    }
                },
                { CompositionLocalProvider(LocalHelm provides inner) { Centre(c, Modifier.weight(1f).fillMaxHeight()) } },
                if (!three) null else ({ FarWing(c, Modifier.width((w * 0.20f).coerceIn(200.dp, 360.dp)).fillMaxHeight()) }),
            )
        }
        ThemedRail(c.items, false, Modifier.widthIn(max = 900.dp).fillMaxWidth().height(bar))
    }
}

/** The other end of the capsule: the hour as an arc, the clock in it, the song's two keys under that. */
@Composable
private fun FarWing(c: Cabin, modifier: Modifier) = BoxWithConstraints(modifier, Alignment.Center) {
    val t = LocalHelm.current
    val col = t.colors
    val part = (c.k.minute() / 60_000L % 60) / 60f
    Spacer(Modifier.fillMaxSize().kept(12.dp).drawWithCache {
        val rad = minOf(size.height * 0.49f, size.width * 0.86f)
        val thick = rad * 0.13f
        val out = c.left
        val o = Offset(if (out) size.width - rad - 2f else rad + 2f, size.height / 2)
        val box = around(o, rad - thick / 2)
        val start = if (out) 65f else 115f
        val all = if (out) -130f else 130f
        val brush = Brush.verticalGradient(listOf(col.primary, lerp(col.primary, col.secondary, 0.65f)), o.y - rad, o.y + rad)
        onDrawBehind {
            drawArc(col.surfaceHigh, start, all, false, box.topLeft, box.size, style = Stroke(thick, cap = StrokeCap.Round))
            for ((k, a) in listOf(2.2f to 0.15f, 1f to 1f)) drawArc(brush, start, all * part.coerceAtLeast(0.01f), false, box.topLeft, box.size, alpha = a, style = Stroke(thick * k, cap = StrokeCap.Round))
        }
    })
    val now = c.k.now()
    Column(Modifier.padding(start = if (c.left) 0.dp else 34.dp, end = if (c.left) 34.dp else 0.dp), Arrangement.spacedBy(8.dp), Alignment.CenterHorizontally) {
        val sky = c.k.weather()?.takeIf { c.k.config.weatherEnabled }
        BigFigures(time(c.k).first, minOf(this@BoxWithConstraints.maxWidth.value * 0.24f, 60f), t.clock.figures)
        if (sky != null) Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) { HelmIcon(sky.sky.icon(sky.isDay), col.primary, 28.dp, description = sky.sky.label); HText(c.k.config.temp(sky.tempC), t.title(22.sp)) }
        if (c.space != Space.Music) {
            Plain(now.title.ifBlank { Words.tr("Music") }, t.label(18.sp, col.text), Modifier.widthIn(max = this@BoxWithConstraints.maxWidth * 0.66f).padding(top = 10.dp), align = TextAlign.Center)
            Row { IconButton(if (now.playing) Icon.Pause else Icon.Play, if (now.playing) "Pause" else "Play", tint = col.primary, onClick = c.k::mediaPlayPause); IconButton(Icon.Next, "Next track", iconSize = 30.dp, onClick = c.k::mediaNext) }
        }
    }
}

@Composable
private fun Quad(c: Cabin, w: Dp, h: Dp) {
    val t = LocalHelm.current
    val gap = t.gap.dp
    val low = h < 560.dp
    Sides(c.left, Modifier.fillMaxSize().padding(gap), gap,
        {
            val side = (w * 0.30f).coerceIn(248.dp, 430.dp)
            if (!c.panelled) c.main(Modifier.weight(1f).fillMaxHeight().enter(c.space))
            else if (low) Sides(c.left, Modifier.weight(1f).fillMaxHeight(), gap, { Tall(c, Modifier.width(side).fillMaxHeight()) }, { Centre(c, Modifier.weight(1f).fillMaxHeight()) })
            else Column(Modifier.weight(1f).fillMaxHeight(), Arrangement.spacedBy(gap)) {
                Sides(c.left, Modifier.weight(1f).fillMaxWidth(), gap, { Speed(c, Modifier.width(side).fillMaxHeight().tileBody(t).padding(18.dp)) }, { Centre(c, Modifier.weight(1f).fillMaxHeight()) })
                Sides(c.left, Modifier.fillMaxWidth().height(if (h > 700.dp) 176.dp else 124.dp), gap,
                    { TimeCard(c, Modifier.width(side).fillMaxHeight().tileBody(t).padding(horizontal = 20.dp, vertical = 12.dp)) },
                    { Second(c, Modifier.weight(1f).fillMaxHeight()) },
                )
            }
        },
        { ThemedRail(c.items, true, Modifier.width(if (low) 76.dp else 88.dp).fillMaxHeight()) },
    )
}

@Composable
private fun Lounge(c: Cabin, w: Dp, h: Dp, bar: Dp) {
    val t = LocalHelm.current
    val gap = t.gap.dp
    val low = h < 560.dp
    val three = c.panelled && w >= 1180.dp && !low
    Column(Modifier.fillMaxSize().padding(gap), Arrangement.spacedBy(gap), Alignment.CenterHorizontally) {
        Sides(c.left, Modifier.weight(1f).fillMaxWidth(), gap,
            if (!c.panelled) null else ({
                if (low) Tall(c, Modifier.width((w * 0.33f).coerceIn(250.dp, 400.dp)).fillMaxHeight())
                else if (!three) Column(Modifier.width((w * 0.33f).coerceIn(280.dp, 400.dp)).fillMaxHeight(), Arrangement.spacedBy(gap)) {
                    Column(Modifier.weight(1f).fillMaxWidth().tileBody(t).padding(14.dp)) { TopLine(c, Modifier.padding(horizontal = 6.dp), 32f); Speed(c, Modifier.weight(1f).fillMaxWidth()) }
                    Second(c, Modifier.fillMaxWidth().height(100.dp), 12.dp)
                } else Column(Modifier.width((w * 0.275f).coerceIn(330.dp, 520.dp)).fillMaxHeight(), Arrangement.spacedBy(gap)) {
                    Speed(c, Modifier.weight(1f).fillMaxWidth())
                    CarCard(c, Modifier.weight(0.78f).fillMaxWidth().tileBody(t).padding(horizontal = 14.dp, vertical = 8.dp))
                }
            }),
            if (!three) null else ({
                Column(Modifier.width((w * 0.232f).coerceIn(240.dp, 360.dp)).fillMaxHeight(), Arrangement.spacedBy(gap)) {
                    TimeCard(c, Modifier.fillMaxWidth().height(120.dp).tileBody(t).padding(18.dp)); Second(c, Modifier.weight(1f).fillMaxWidth())
                }
            }),
            {
                Column(Modifier.weight(1f).fillMaxHeight(), Arrangement.spacedBy(gap)) {
                    Centre(c, Modifier.weight(1f).fillMaxWidth())
                    // On the map these places are already on it.
                    if (c.panelled && !low && !c.onMap) GoTiles(c, Modifier.fillMaxWidth().height(92.dp), 4)
                }
            },
        )
        ThemedRail(c.items, false, Modifier.widthIn(max = 820.dp).fillMaxWidth().height(bar))
    }
}

@Composable
private fun Tiles(c: Cabin, w: Dp, h: Dp) {
    val t = LocalHelm.current
    val gap = t.gap.dp
    val low = h < 560.dp
    val names = w >= 960.dp
    Column(Modifier.fillMaxSize().padding(start = gap, end = gap, bottom = gap)) {
        Status(c, if (low) 34.dp else 54.dp)
        Sides(c.left, Modifier.weight(1f).fillMaxWidth(), gap,
            if (!c.panelled) null else ({
                Column(Modifier.width((w * 0.29f).coerceIn(230.dp, 420.dp)).fillMaxHeight(), Arrangement.spacedBy(gap)) {
                    Speed(c, Modifier.weight(1.1f).fillMaxWidth().tileBody(t).padding(12.dp))
                    if (h > 760.dp) Stats(c, Modifier.fillMaxWidth().tileBody(t).padding(vertical = 12.dp))
                    Second(c, if (low) Modifier.fillMaxWidth().height(182.dp) else Modifier.weight(1f).fillMaxWidth(), if (low) 8.dp else 14.dp)
                }
            }),
            { Centre(c, Modifier.weight(1f).fillMaxHeight()) },
            { ThemedRail(c.items, true, Modifier.width(if (names) (w * 0.17f).coerceIn(172.dp, 240.dp) else 76.dp).fillMaxHeight()) },
        )
    }
}

@Composable
private fun Panorama(c: Cabin, w: Dp, h: Dp, bar: Dp) {
    val t = LocalHelm.current
    val gap = t.gap.dp
    val low = h < 560.dp
    val more = c.panelled && w >= 1180.dp
    Column(Modifier.fillMaxSize().padding(start = gap, end = gap, bottom = gap), Arrangement.spacedBy(gap)) {
        ThemedRail(c.items, false, Modifier.fillMaxWidth().height(if (low) Touch else bar - 6.dp))
        Sides(c.left, Modifier.weight(1f).fillMaxWidth(), gap,
            if (!c.panelled) null else ({
                Column(Modifier.width((w * (if (more) 0.25f else 0.31f)).coerceIn(246.dp, 440.dp)).fillMaxHeight().tileBody(t).padding(14.dp), Arrangement.spacedBy(10.dp)) {
                    TimeAndWeather(c.k, if (low) 34 else 50, Modifier.fillMaxWidth().padding(horizontal = 4.dp))
                    Speed(c, Modifier.weight(1f).fillMaxWidth())
                    if (!more) Box(Modifier.fillMaxWidth().shelf().padding(top = 4.dp)) { Shelf(c.k, c.space, false, !low) }
                }
            }),
            { Centre(c, Modifier.weight(1f).fillMaxHeight()) },
            if (!more) null else ({
                Column(Modifier.width((w * 0.22f).coerceIn(256.dp, 380.dp)).fillMaxHeight(), Arrangement.spacedBy(gap)) {
                    Column(Modifier.weight(1f).fillMaxWidth().tileBody(t).padding(14.dp), Arrangement.spacedBy(10.dp), Alignment.CenterHorizontally) {
                        Rose({ c.k.drive().headingDeg }, Modifier.weight(1f).fillMaxWidth())
                        if (!low) FlightData(c, listOf(1, 2, 3)) else FlightData(c, listOf(1))
                    }
                    Second(c, Modifier.fillMaxWidth().height(if (low) 100.dp else if (h > 700.dp) 196.dp else 170.dp), if (low) 10.dp else 14.dp)
                }
            }),
        )
    }
}

/** A compass: the card turns, the car stays. Without a heading it rests on north, greyed out. */
@Composable
internal fun Rose(heading: () -> Float?, modifier: Modifier) {
    val t = LocalHelm.current
    val c = t.colors
    val measurer = androidx.compose.ui.text.rememberTextMeasurer(8)
    Spacer(modifier.kept(2.dp).drawWithCache {
        val r = square(2.dp.toPx())
        val o = r.center
        val rad = r.width / 2
        // North, east, south, west: the same letters on every compass and in every language Dashscape speaks.
        val letters = listOf("N", "E", "S", "W").map { measurer.measure(it, t.number((rad / density * 0.24f).coerceIn(12f, 28f).sp, if (it == "N") c.primary else c.text)) }
        fun leaf(s: Float) = Path().apply { moveTo(o.x, o.y - rad * 0.50f); lineTo(o.x + s * rad * 0.10f, o.y); lineTo(o.x, o.y + rad * 0.50f); close() }
        val light = leaf(1f); val dark = leaf(-1f)
        onDrawBehind {
            val at = heading()
            val turn = -(at ?: 0f)
            val a = if (at == null) 0.4f else 1f
            drawCircle(c.text.copy(alpha = 0.75f * a), rad * 0.98f, o, style = Stroke(1.6f * density))
            for (i in 0 until 72) { val d = turn + i * 5f; val long = i % 6 == 0; drawLine((if (long) c.text else c.muted).copy(alpha = (if (long) 0.95f else 0.5f) * a), polar(o, rad * (if (long) 0.84f else 0.89f), d), polar(o, rad * 0.94f, d), (if (long) 1.8f else 1f) * density) }
            letters.forEachIndexed { i, l -> val p = polar(o, rad * 0.67f, turn - 90f + i * 90f); drawText(l, topLeft = Offset(p.x - l.size.width / 2f, p.y - l.size.height / 2f), alpha = a) }
            drawContext.canvas.save(); drawContext.transform.rotate(turn, o)
            drawPath(light, lerp(c.primary, Color.White, 0.4f), alpha = a); drawPath(dark, lerp(c.primary, Color.Black, 0.45f), alpha = a)
            drawContext.canvas.restore()
            drawPath(Path().apply { moveTo(o.x, o.y - rad); lineTo(o.x - rad * 0.06f, o.y - rad * 1.0f + rad * 0.10f); lineTo(o.x + rad * 0.06f, o.y - rad + rad * 0.10f); close() }, c.secondary)
        }
    })
}

@Composable
private fun Sidebar(c: Cabin, w: Dp, h: Dp) {
    val t = LocalHelm.current
    val gap = t.gap.dp
    val low = h < 560.dp
    val big = w >= 1180.dp && !low
    Sides(c.left, Modifier.fillMaxSize().padding(gap), gap,
        { ThemedRail(c.items, true, Modifier.width(if (w >= 960.dp) (w * 0.16f).coerceIn(160.dp, 230.dp) else 76.dp).fillMaxHeight()) },
        if (!c.panelled) null else ({
            val m = Modifier.width((w * (if (big) 0.27f else 0.30f)).coerceIn(244.dp, 430.dp)).fillMaxHeight()
            if (low) Tall(c, m) else Column(m, Arrangement.spacedBy(gap)) {
                Column(Modifier.weight(1.15f).fillMaxWidth().tileBody(t).padding(14.dp), Arrangement.spacedBy(8.dp)) { if (!big) TopLine(c, Modifier.padding(horizontal = 4.dp), 32f); Speed(c, Modifier.weight(1f).fillMaxWidth()) }
                Second(c, if (h < 680.dp) Modifier.fillMaxWidth().height(186.dp) else Modifier.weight(1f).fillMaxWidth(), 14.dp)
            }
        }),
        {
            Column(Modifier.weight(1f).fillMaxHeight(), Arrangement.spacedBy(gap)) {
                Centre(c, Modifier.weight(1f).fillMaxWidth())
                if (big && c.panelled) Row(Modifier.fillMaxWidth().height(112.dp), Arrangement.spacedBy(gap)) {
                    TimeCard(c, Modifier.weight(1f).fillMaxHeight().tileBody(t).padding(horizontal = 20.dp, vertical = 10.dp))
                    Box(Modifier.weight(1f).fillMaxHeight().tileBody(t).padding(10.dp), Alignment.Center) { Stats(c, Modifier.fillMaxWidth()) }
                }
            }
        },
    )
}

// The small picture in the gallery.

@Composable
internal fun SketchPlayer(t: HelmTheme, modifier: Modifier, tall: Boolean) {
    val c = t.colors
    val art = @Composable { m: Modifier -> Box(m.clip(t.smallShape).background(Brush.linearGradient(listOf(c.secondary, c.primary)))) }
    val play = @Composable { d: Dp -> Box(Modifier.size(d).face(c.primary, CircleShape), Alignment.Center) { HelmIcon(Icon.Pause, c.onPrimary, d * 0.5f) } }
    if (tall) Column(modifier, Arrangement.SpaceBetween, Alignment.CenterHorizontally) {
        art(Modifier.size(104.dp)); Spacer(Modifier.fillMaxWidth().height(12.dp).drawBehind { level(t, 0.42f, 7.dp.toPx(), true) })
        Row(Modifier.fillMaxWidth(), Arrangement.SpaceEvenly, Alignment.CenterVertically) { HelmIcon(Icon.Previous, c.text, 34.dp); play(62.dp); HelmIcon(Icon.Next, c.text, 34.dp) }
    } else Row(modifier, Arrangement.spacedBy(14.dp), Alignment.CenterVertically) {
        art(Modifier.size(56.dp)); Spacer(Modifier.weight(1f).height(12.dp).drawBehind { level(t, 0.42f, 7.dp.toPx(), true) }); play(54.dp)
    }
}

/** The arrangement in miniature, for the theme gallery. No taps, no live data. */
@Composable
internal fun ModernSketch(t: HelmTheme, w: Dp, speed: @Composable (Modifier) -> Unit, map: @Composable (Modifier) -> Unit, rail: @Composable (Modifier, Boolean) -> Unit) {
    val gap = t.gap.dp
    val look = t.look
    val road = @Composable { m: Modifier -> map(m.clip(t.shape)) }
    val clock = @Composable { size: Float -> HText("14:29", t.number(size.sp)) }
    val dial = @Composable { m: Modifier -> speed(m.tileBody(t).padding(12.dp)) }
    val full = Modifier.fillMaxSize().padding(gap)
    val side = @Composable { m: Modifier -> rail(m.width(76.dp).fillMaxHeight(), true) }
    @Composable fun Under(body: @Composable androidx.compose.foundation.layout.RowScope.() -> Unit) = Column(full, Arrangement.spacedBy(gap)) { Row(Modifier.weight(1f).fillMaxWidth(), Arrangement.spacedBy(gap), content = body); rail(Modifier.fillMaxWidth().height(70.dp), false) }
    val rest = Modifier.fillMaxHeight()
    when (look.cabin) {
        CabinStyle.Split -> Under { Column(Modifier.width(w * 0.38f).fillMaxHeight(), Arrangement.spacedBy(gap)) { speed(Modifier.fillMaxWidth().height(86.dp).tileBody(t).padding(horizontal = 14.dp, vertical = 6.dp)); SketchPlayer(t, Modifier.weight(1f).fillMaxWidth().tileBody(t).padding(16.dp), true) }; road(rest.weight(1f)) }
        CabinStyle.Triptych -> if (look.pick == PickStyle.Stem) Row(full, Arrangement.spacedBy(gap)) { dial(rest.width(w * 0.36f)); road(rest.weight(1f)); side(Modifier) }
        else Under { dial(rest.width(w * 0.36f)); Column(rest.width(w * 0.20f).tileBody(t).padding(10.dp), Arrangement.spacedBy(8.dp), Alignment.CenterHorizontally) { clock(36f); SketchCar(t, Modifier.weight(1f).fillMaxWidth()) }; road(rest.weight(1f)) }
        CabinStyle.Hero, CabinStyle.Sidebar -> Row(full, Arrangement.spacedBy(gap)) { side(Modifier); dial(rest.width(w * 0.40f)); Column(rest.weight(1f), Arrangement.spacedBy(gap)) { road(Modifier.weight(1f).fillMaxWidth()); SketchPlayer(t, Modifier.fillMaxWidth().height(84.dp).tileBody(t).padding(horizontal = 14.dp), false) } }
        CabinStyle.Halo -> Under { speed(rest.width(w * 0.42f)); road(rest.weight(1f)) }
        CabinStyle.Sonar -> Under { dial(rest.width(w * 0.40f)); Column(rest.weight(1f), Arrangement.spacedBy(gap)) { Box(Modifier.fillMaxWidth().height(80.dp).clip(t.shape).background(Brush.linearGradient(listOf(t.colors.secondary, lerp(t.colors.secondary, t.colors.bg, 0.45f)))).padding(horizontal = 18.dp), Alignment.CenterStart) { HText("14:29", t.number(44.sp, readableOn(t.colors.secondary))) }; road(Modifier.weight(1f).fillMaxWidth()) } }
        CabinStyle.Bento -> Under { Column(rest.width(w * 0.36f), Arrangement.spacedBy(gap)) { Box(Modifier.fillMaxWidth().height(76.dp).background(Color.White, t.shape), Alignment.Center) { HText("14:29", t.number(44.sp, Color(0xFF0D111C))) }; speed(Modifier.weight(1f).fillMaxWidth().tileBody(t)) }; road(rest.weight(1f)) }
        CabinStyle.Capsule -> Under { Row(Modifier.weight(1f).fillMaxHeight().tileBody(t.copy(radius = 110f)).padding(12.dp), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) { speed(rest.width(w * 0.34f)); road(rest.weight(1f)); Box(rest.width(w * 0.20f), Alignment.Center) { clock(38f) } } }
        CabinStyle.Quad -> Row(full, Arrangement.spacedBy(gap)) { Column(rest.weight(1f), Arrangement.spacedBy(gap)) { Row(Modifier.weight(1f).fillMaxWidth(), Arrangement.spacedBy(gap)) { dial(rest.width(w * 0.38f)); road(rest.weight(1f)) }; Row(Modifier.fillMaxWidth().height(88.dp), Arrangement.spacedBy(gap)) { Box(rest.width(w * 0.38f).tileBody(t), Alignment.Center) { BigFigures("14:29", 34f, t.clock.figures) }; SketchPlayer(t, rest.weight(1f).tileBody(t).padding(horizontal = 14.dp), false) } }; side(Modifier) }
        CabinStyle.Lounge -> Under { Column(rest.width(w * 0.24f), Arrangement.spacedBy(gap)) { Box(Modifier.fillMaxWidth().height(74.dp).tileBody(t), Alignment.Center) { clock(38f) }; SketchCar(t, Modifier.weight(1f).fillMaxWidth().tileBody(t).padding(6.dp)) }; speed(rest.width(w * 0.36f)); road(rest.weight(1f)) }
        CabinStyle.Tiles -> Row(full, Arrangement.spacedBy(gap)) { Column(rest.width(w * 0.36f), Arrangement.spacedBy(gap)) { dial(Modifier.weight(1f).fillMaxWidth()); SketchPlayer(t, Modifier.fillMaxWidth().height(84.dp).tileBody(t).padding(horizontal = 14.dp), false) }; road(rest.weight(1f)); rail(rest.width(150.dp), true) }
        else -> Column(full, Arrangement.spacedBy(gap)) { rail(Modifier.fillMaxWidth().height(64.dp), false); Row(Modifier.weight(1f).fillMaxWidth(), Arrangement.spacedBy(gap)) { dial(rest.width(w * 0.36f)); road(rest.weight(1f)); Box(rest.width(w * 0.24f).tileBody(t).padding(12.dp)) { Rose({ 24f }, Modifier.fillMaxSize()) } } }
    }
}

@Composable
internal fun SketchCar(t: HelmTheme, modifier: Modifier) = Spacer(modifier.drawWithCache {
    val o = Offset(size.width / 2, size.height / 2)
    val car = CarTop(o, minOf(size.height * 0.94f, size.width * 1.9f), t.look.paint, t.look.signs)
    onDrawBehind { pool(o, car.high * 0.5f, t.colors.secondary.copy(alpha = 0.6f), 1f); car.draw(this, false) }
})
