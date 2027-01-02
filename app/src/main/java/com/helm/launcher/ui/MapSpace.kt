package com.helm.launcher.ui

import com.helm.launcher.data.Words
import android.graphics.Typeface
import android.text.format.DateFormat
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFontFamilyResolver
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.min
import androidx.compose.ui.unit.sp
import com.helm.launcher.data.FormFactor
import com.helm.launcher.data.HelmConfig
import com.helm.launcher.data.Place
import com.helm.launcher.data.Side
import com.helm.launcher.data.SpeedUnit
import com.helm.launcher.map.Found
import com.helm.launcher.map.Guide
import com.helm.launcher.map.MapState
import com.helm.launcher.map.MapView
import com.helm.launcher.map.Trek
import com.helm.launcher.map.Turn
import com.helm.launcher.map.route
import com.helm.launcher.map.zoomFor
import com.helm.launcher.system.NextTurn
import com.helm.launcher.theme.face
import com.helm.launcher.theme.FaceStyle
import com.helm.launcher.theme.HelmTheme
import com.helm.launcher.theme.kept
import com.helm.launcher.theme.readableOn
import androidx.compose.foundation.background
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.composed
import androidx.compose.ui.graphics.Color
import com.helm.launcher.theme.CabinStyle
import com.helm.launcher.theme.Family
import com.helm.launcher.theme.LocalHelm
import com.helm.launcher.theme.MapPalette
import com.helm.launcher.theme.tileBody
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import java.util.Locale
import kotlin.math.roundToInt

/** What the map screen is busy with, kept outside it so other screens can send the driver here. */
@Stable
class MapDesk {
    var searching by mutableStateOf(false)
    /** OpenStreetMap tag of the nearby list that is open, if any. */
    var tag by mutableStateOf<String?>(null)
    /** The place picked next becomes a stop on the way, not a new trip. */
    var stop by mutableStateOf(false)
    fun open(nearby: String? = null) { tag = nearby; searching = true }
    fun close() { searching = false; tag = null; stop = false }
}

internal class Nearby(val tag: String, val title: String, val icon: Icon)
internal val nearby = listOf(
    Nearby("amenity:fuel", "Fuel", Icon.Fuel), Nearby("amenity:parking", "Parking", Icon.Parking), Nearby("amenity:restaurant", "Food", Icon.Food),
    Nearby("amenity:charging_station", "Charging", Icon.Charge), Nearby("amenity:hospital", "Hospital", Icon.Plus),
)

@Composable
fun rememberMapState(k: Cockpit, zoom: Float = 15.8f): MapState = remember {
    val d = k.drive()
    // Nothing known yet: show the right part of the world rather than the middle of the ocean.
    if (d.lat != null && d.lon != null) MapState(d.lat, d.lon, zoom, bearing = d.headingDeg ?: 0f)
    else MapState(20.0, java.util.TimeZone.getDefault().rawOffset / 3_600_000.0 * 15.0, 4.2f)
}

/** Keeps the camera behind the car. While guiding, the car sits exactly on the route instead of wobbling beside it. */
@Composable
fun FollowCar(k: Cockpit, map: MapState, tilt: Float, zoomOut: Float = 0f) {
    val flat = LocalHelm.current.map.flat
    LaunchedEffect(map, k, flat) {
        var first = true
        snapshotFlow { Triple(k.drive(), k.trek() as? Trek.Going, map.following) }.collectLatest { (d, going, _) ->
            val lat = d.lat ?: return@collectLatest
            val lon = d.lon ?: return@collectLatest
            val live = d.speedMps != null
            val on = going?.takeIf { live && !it.rerouting && it.progress.done > 0 }?.let { it.route.pointAt(it.progress.done) }
            val zoom = zoomFor(d.speedMps) - zoomOut
            map.drive(on?.lat ?: lat, on?.lon ?: lon, on?.heading ?: d.headingDeg, zoom, if (live && !flat) tilt else 0f, live, if (first || !k.animate) 0 else 950)
            first = false
        }
    }
}

@Composable
fun LiveMap(k: Cockpit, map: MapState, focus: Offset, modifier: Modifier = Modifier, interactive: Boolean = true, labels: Boolean = true, clear: Rect = Rect(0f, 0f, 1f, 1f), cards: List<Rect> = emptyList()) {
    val t = LocalHelm.current
    val tiles = k.tiles
    if (tiles == null) return Spacer(modifier.fillMaxSize().drawBehind { mapSketch(t.map, focus) })
    val resolver = LocalFontFamilyResolver.current
    val face = remember(t.type.body) { resolver.resolve(t.type.body, FontWeight(600)).value as? Typeface }
    MapView(tiles, map, t.map, face, k.trek().route ?: k.track?.route, { (k.trek() as? Trek.Going)?.progress?.done ?: k.track?.done ?: 0.0 }, focus, { k.drive().lat != null }, modifier, interactive, labels, clear, cards)
}

/** [start], [end], [top] and [bottom] are what other panels cover; [footStart] and [footEnd] cover only the row of cards at the bottom. */
@Composable
fun MapSpace(
    k: Cockpit, map: MapState, form: FormFactor, start: Dp, end: Dp, moving: Boolean, modifier: Modifier = Modifier, top: Dp = 0.dp, bottom: Dp = 0.dp, footStart: Dp = 0.dp, footEnd: Dp = 0.dp, buttons: Boolean = true, quiet: Boolean = false,
    /** Drawn over the streets and under the cards. */
    veil: (@Composable () -> Unit)? = null,
) = BoxWithConstraints(modifier.fillMaxSize()) {
    val density = LocalDensity.current
    val free = maxWidth - start - end
    val high = maxHeight - top - bottom
    val trek = k.trek()
    // Street names are only worth drawing where nothing covers them.
    // A map in a frame is lower than the screen; there the car has to stay above the cards on purpose.
    val framed = t().look.cabin != CabinStyle.Console
    val short = framed && high < 430.dp
    val foot = when (trek) { is Trek.Ready -> if (short) 212.dp else 338.dp; is Trek.Failed -> 250.dp; else -> 136.dp }
    // [quiet]: the next turn and the way left stand somewhere else already, so the map keeps only its keys.
    val focus = Offset((start + free / 2) / maxWidth, if (!framed) 0.66f else (top + min(high * 0.66f, if (foot == 136.dp) high - 150.dp else high)) / maxHeight)
    val head = when { quiet && trek is Trek.Going -> 0.dp; trek is Trek.Going || trek is Trek.Idle && k.nextTurn() != null -> 162.dp; trek is Trek.Idle -> 98.dp; else -> 0.dp }
    // With no card at the top, the zoom buttons move up there, clear of the taller card at the bottom.
    val buttonsUp = trek is Trek.Ready || trek is Trek.Failed
    val zoomTall = if (map.following) 184.dp else 272.dp
    val zoomTop = if (buttonsUp) 0.dp else (high - zoomTall) / 2
    // Without a location the card at the foot is taller, so the buttons need more room.
    val roomForZoom = buttons && (k.drive().hasPermission || zoomTop + zoomTall <= high - foot - 28.dp) && when {
        buttonsUp -> high > foot + zoomTall + 28.dp
        !framed -> zoomTop >= head || free > 700.dp
        else -> zoomTop >= head || free > 700.dp && (zoomTop >= 114.dp || free - footStart - footEnd > 880.dp && footEnd == 0.dp)
    }
    LiveMap(k, map, focus, clear = Rect(start / maxWidth, top / maxHeight, 1f - end / maxWidth, 1f - (bottom + foot) / maxHeight), cards = listOf(
        Rect(start / maxWidth, 0f, (start + min(free, 588.dp)) / maxWidth, (top + head) / maxHeight),
        Rect((maxWidth - end - 98.dp) / maxWidth, (top + zoomTop) / maxHeight, (maxWidth - end) / maxWidth, (top + zoomTop + zoomTall) / maxHeight),
    ))
    veil?.invoke()
    FollowCar(k, map, 48f)
    val ready = trek as? Trek.Ready
    val seen = LocalShown.current
    LaunchedEffect(ready?.route, maxWidth, maxHeight) {
        // The card at the bottom takes 338 dp; the route goes in the middle of what is left above it.
        if (ready != null) snapshotFlow { seen.value }.collect { if (it) with(density) { map.frame(ready.route, Size((free - 200.dp).toPx(), (if (short) (high - foot - 60.dp).coerceAtLeast(70.dp) else (high - 438.dp).coerceAtLeast(110.dp)).toPx()), this.density, (maxHeight * focus.y - top - (high - foot + 14.dp) / 2).toPx()) } }
    }
    // Also when the driver comes back from another page.
    LaunchedEffect(trek is Trek.Going, trek is Trek.Idle) { snapshotFlow { seen.value }.collect { if (it) map.following = trek !is Trek.Ready } }

    Box(Modifier.padding(start = start, end = end, top = top, bottom = bottom).fillMaxSize().padding(14.dp)) {
        if (k.desk.searching && seen.value) { if (moving) SearchPanel(k, true); return@Box }
        val outside = k.nextTurn()
        val first = Modifier.align(Alignment.TopStart)
        when {
            trek is Trek.Going -> if (!quiet) TurnCard(k, trek, first)
            trek is Trek.Idle && outside != null -> OutsideTurn(k, outside, first)
            trek is Trek.Idle -> SearchPill(k, first)
            else -> Unit
        }
        MapButtons(map, zoom = roomForZoom, Modifier.align(if (buttonsUp) Alignment.TopEnd else Alignment.CenterEnd))
        Column(Modifier.align(Alignment.BottomStart).fillMaxWidth().padding(start = footStart, end = footEnd), Arrangement.spacedBy(6.dp)) {
            Row(Modifier.padding(start = 6.dp), Arrangement.spacedBy(14.dp), Alignment.Bottom) {
                HText("© OpenStreetMap", t().body(14.sp, t().map.label))
                if (trek is Trek.Idle && k.track != null) HText("Approximate line", t().body(14.sp, t().map.label))
                if (k.tiles?.let { it.version; it.starved } == true) HText(if (k.config.mapOnline) "No internet for this part of the map" else "Map downloads are off in Settings", t().body(18.sp, t().map.place))
            }
            when (trek) {
                Trek.Idle -> when {
                    !k.drive().hasPermission -> Note(Icon.Pin, "Dashscape needs your location to show where you are", "Allow", k::grantLocation)
                    outside != null -> OutsideBar(k, outside)
                    else -> Shortcuts(k)
                }
                is Trek.Finding -> Note(Icon.Route, "Finding the way to ${Words.name(trek.dest.name)}", "Cancel", k::stopTrek)
                is Trek.Ready -> RouteCard(k, trek, short)
                is Trek.Going -> if (quiet) TripKeys(k) else TripBar(k, trek)
                is Trek.Arrived -> Note(Icon.Flag, "You have arrived at ${Words.name(trek.dest.name)}", "Done", k::stopTrek)
                is Trek.Failed -> FailedCard(k, trek)
            }
        }
    }
}

@Composable private fun t() = LocalHelm.current

@Composable
private fun SearchPill(k: Cockpit, modifier: Modifier) {
    val t = t()
    Row(modifier.widthIn(max = 560.dp).fillMaxWidth().height(80.dp).tileBody(t).clip(t.shape), verticalAlignment = Alignment.CenterVertically) {
        Row(Modifier.weight(1f).fillMaxHeight().tap("Search for a place", t.shape) { k.desk.open() }.padding(start = 26.dp), Arrangement.spacedBy(16.dp), Alignment.CenterVertically) {
            HelmIcon(Icon.Search, t.colors.primary, 32.dp)
            HText("Where to?", t.title(27.sp))
        }
        IconButton(Icon.Mic, "Say a place", size = 80.dp) { k.talk(place = true) }
    }
}

@Composable
private fun Shortcuts(k: Cockpit) {
    val c = k.config
    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(vertical = 4.dp), Arrangement.spacedBy(10.dp)) {
        c.drivers.getOrNull(c.driver)?.let { d -> Chip(Icon.Person, d.name) { k.pickDriver() } }
        listOf(Icon.Home to c.places.getOrNull(0), Icon.Work to c.places.getOrNull(1)).forEachIndexed { i, (icon, p) ->
            Chip(icon, Words.name(p?.name?.ifBlank { null } ?: listOf("Home", "Work")[i])) { if (p?.isSet == true) k.navigate(p) else k.editPlaces() }
        }
        c.parked?.let { p -> Chip(Icon.Car, Words.tr("My car")) { k.navigate(p) } }
        nearby.take(3).forEach { n -> Chip(n.icon, Words.tr(n.title)) { k.desk.open(n.tag) } }
        c.places.drop(2).filter { it.isSet }.forEach { p -> Chip(Icon.Pin, p.name) { k.navigate(p) } }
    }
}

@Composable
fun Chip(icon: Icon, text: String, modifier: Modifier = Modifier, onClick: () -> Unit) {
    val t = t()
    val shape = t.copy(radius = t.radius.coerceAtMost(26f))
    Row(modifier.height(Touch).tileBody(shape, lift = 0.6f).tap(text, shape.shape, onClick = onClick).padding(horizontal = 22.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
        HelmIcon(icon, t.colors.primary, 28.dp)
        Plain(text, t.body(22.sp))
    }
}

@Composable
private fun MapButtons(map: MapState, zoom: Boolean, modifier: Modifier) {
    val t = t()
    Column(modifier, Arrangement.spacedBy(12.dp), Alignment.End) {
        if (!map.following) IconButton(Icon.Target, "Back to my car", Modifier.tileBody(t, lift = 0.6f), tint = t.colors.primary) { map.following = true }
        // On the smallest screens a tall card needs that space, and two fingers still zoom.
        if (zoom) Column(Modifier.tileBody(t, lift = 0.6f)) {
            IconButton(Icon.Plus, "Zoom in") { map.following = false; map.zoomBy(0.8f) }
            IconButton(Icon.Minus, "Zoom out") { map.following = false; map.zoomBy(-0.8f) }
        }
    }
}

@Composable
private fun Note(icon: Icon, text: String, action: String, onClick: () -> Unit) {
    val t = t()
    Row(Modifier.widthIn(max = 760.dp).fillMaxWidth().heightIn(min = 104.dp).tileBody(t).padding(horizontal = 24.dp, vertical = 14.dp), Arrangement.spacedBy(18.dp), Alignment.CenterVertically) {
        HelmIcon(icon, t.colors.primary, 36.dp)
        HText(text, t.body(if (t.look.family == Family.Classic) 24.sp else 22.sp), Modifier.weight(1f), maxLines = if (t.look.family == Family.Classic) 2 else 3)
        PillButton(action, primary = true, onClick = onClick)
    }
}

@Composable
private fun FailedCard(k: Cockpit, f: Trek.Failed) {
    val t = t()
    Column(Modifier.widthIn(max = 760.dp).fillMaxWidth().tileBody(t).padding(20.dp), Arrangement.spacedBy(14.dp)) {
        HText(f.why, t.body(24.sp), Modifier.padding(horizontal = 6.dp), maxLines = 2)
        Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(10.dp)) {
            PillButton("Try again", Modifier.weight(1f), primary = true) { k.retryTrek() }
            PillButton("Other app", Modifier.weight(1f)) { k.handOff(f.dest) }
            IconButton(Icon.Close, "Close", fill = t.colors.surfaceHigh, onClick = k::stopTrek)
        }
    }
}

/** Arrival is what people actually plan around, so it is a clock time and not only a duration. */
@Composable
private fun arrival(k: Cockpit, seconds: Double): String = k.clockTime(k.minute() + (seconds * 1000).toLong())

internal fun minutes(seconds: Double): Pair<String, String> {
    val m = (seconds / 60).roundToInt().coerceAtLeast(1)
    return if (m < 60) "$m" to "min" else "${m / 60}:${(m % 60).toString().padStart(2, '0')}" to "h"
}

@Composable
private fun Figure(value: String, unit: String, size: Int, modifier: Modifier = Modifier) {
    val t = t()
    Row(modifier, Arrangement.spacedBy(6.dp), Alignment.Bottom) {
        HText(value, t.number(size.sp))
        if (unit.isNotEmpty()) HText(unit, t.body((size * 0.48f).coerceAtLeast(18f).sp, t.colors.muted), Modifier.padding(bottom = (size * 0.04f).dp))
    }
}

@Composable
private fun RouteCard(k: Cockpit, r: Trek.Ready, short: Boolean) = BoxWithConstraints(Modifier.widthIn(max = 760.dp).fillMaxWidth()) {
    val t = t()
    // On a narrow card Start needs the whole width, so the other app goes in the row that scrolls.
    val roomy = maxWidth > 480.dp
    val (time, unit) = minutes(r.route.seconds)
    val (dist, du) = Guide.shown(r.route.meters, k.config.speedUnit)
    val pad = if (short) 12.dp else 20.dp
    Column(Modifier.fillMaxWidth().tileBody(t).padding(pad), Arrangement.spacedBy(if (short) 8.dp else 16.dp)) {
        Row(Modifier.padding(horizontal = 6.dp), Arrangement.spacedBy(20.dp), Alignment.CenterVertically) {
            Column(Modifier.weight(1f), Arrangement.spacedBy(4.dp)) {
                Plain((r.route.vias.map { it.place.name } + Words.name(r.route.dest.name)).joinToString(" › "), t.title(28.sp))
                val tolls = when { !k.config.avoidTolls -> ""; r.route.toll == false -> " · no tolls"; else -> " · may have tolls" }
                Label("$dist $du · arrive ${arrival(k, r.route.seconds)}$tolls")
            }
            Figure(time, unit, if (short) 44 else 54)
        }
        // On a low map one row has to do: Start and Cancel stay put, everything else scrolls between them.
        Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(10.dp)) {
        if (short) PillButton("Start", Modifier, Icon.Navigate, primary = true, onClick = k::startTrek)
        Row(Modifier.weight(1f).horizontalScroll(rememberScrollState()), Arrangement.spacedBy(10.dp)) {
            if (r.options.size > 1) r.options.filter { !short || it !== r.route }.forEach { o ->
                val (m, mu) = minutes(o.seconds)
                val (d, unitOf) = Guide.shown(o.meters, k.config.speedUnit)
                Choice("${Words.tr("$m $mu")} · $d $unitOf", o === r.route) { k.pickRoute(o) }
            }
            PillButton("Add a stop", icon = Icon.Plus) { k.desk.open(); k.desk.stop = true }
            if (r.route.vias.isNotEmpty()) PillButton("Remove stops", icon = Icon.Close, onClick = k::clearStops)
            Choice("Avoid tolls", k.config.avoidTolls) { k.avoidTolls(!k.config.avoidTolls) }
            if (!roomy || short) PillButton("Other app") { k.handOff(r.route.dest) }
        }
        if (short) IconButton(Icon.Close, "Cancel this route", fill = t.colors.surfaceHigh, onClick = k::stopTrek)
        }
        if (!short) Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(10.dp)) {
            PillButton("Start", Modifier.weight(1f), Icon.Navigate, primary = true, onClick = k::startTrek)
            if (roomy) PillButton("Other app") { k.handOff(r.route.dest) }
            IconButton(Icon.Close, "Cancel this route", fill = t.colors.surfaceHigh, onClick = k::stopTrek)
        }
    }
}

@Composable
private fun TripBar(k: Cockpit, g: Trek.Going) = BoxWithConstraints(Modifier.widthIn(max = 760.dp).fillMaxWidth()) {
    val t = t()
    // The wider figures of the newer themes need more room before everything fits.
    val roomy = maxWidth > if (t.look.family == Family.Classic) 560.dp else 660.dp
    val (time, unit) = minutes(g.progress.secondsLeft)
    val (dist, du) = Guide.shown(g.progress.left, k.config.speedUnit)
    Row(Modifier.fillMaxWidth().height(100.dp).tileBody(t).padding(start = 26.dp, end = 12.dp), Arrangement.spacedBy(if (roomy) 28.dp else 16.dp), Alignment.CenterVertically) {
        HText(arrival(k, g.progress.secondsLeft), t.number(if (roomy) 44.sp else 36.sp))
        Column(Modifier.weight(1f)) { HText("$time $unit", t.body(22.sp)); Label("$dist $du") }
        IconButton(Icon.Share, "Share my arrival time") { k.shareArrival() }
        // On the narrowest units the minutes left matter more than this switch, which Settings has too.
        if (roomy) IconButton(if (k.config.voice) Icon.Volume else Icon.Muted, if (k.config.voice) "Mute spoken turns" else "Turn on spoken turns") { k.setVoice(!k.config.voice) }
        if (roomy) PillButton("End", danger = true, onClick = k::stopTrek) else IconButton(Icon.Close, "End", tint = t.colors.danger, fill = t.colors.surfaceHigh, onClick = k::stopTrek)
    }
}

fun Turn.icon(): Pair<Icon, Boolean> = when (this) {
    Turn.Straight -> Icon.GoStraight to false
    Turn.SlightRight -> Icon.GoSlight to false
    Turn.Right -> Icon.GoRight to false
    Turn.SharpRight -> Icon.GoSharp to false
    Turn.SlightLeft -> Icon.GoSlight to true
    Turn.Left -> Icon.GoRight to true
    Turn.SharpLeft -> Icon.GoSharp to true
    Turn.UTurn -> Icon.GoBack to false
    Turn.Roundabout -> Icon.GoRound to false
    Turn.Arrive -> Icon.Flag to false
}

@Composable
internal fun Arrow(k: Cockpit, turn: Turn, size: Dp, tint: androidx.compose.ui.graphics.Color) {
    val (icon, turned) = turn.icon()
    // Where people sit on the right, traffic runs clockwise around a roundabout.
    val flip = if (turn == Turn.Roundabout) k.config.driverSide == Side.Right else turned
    HelmIcon(icon, tint, size, Modifier.graphicsLayer { scaleX = if (flip) -1f else 1f }, heavy = if (turn == Turn.Roundabout) 1.05f else 1.45f)
}

/** Next turn on one line: used in the big card, the small panel and the widget alike. */
@Composable
fun TurnLine(k: Cockpit, g: Trek.Going, height: Dp, modifier: Modifier = Modifier) {
    val t = t()
    val c = t.colors
    val next = g.progress.next
    val (dist, unit) = Guide.shown(g.progress.toNext, k.config.speedUnit)
    val big = height > 100.dp
    Row(modifier.height(height), Arrangement.spacedBy(if (big) 22.dp else 14.dp), Alignment.CenterVertically) {
        Box(Modifier.size(height).face(c.primary), Alignment.Center) { Arrow(k, next?.turn ?: Turn.Straight, height * 0.62f, c.onPrimary) }
        Column(Modifier.weight(1f), Arrangement.spacedBy(if (big) 6.dp else 2.dp)) {
            if (g.rerouting) HText("Finding a new way", t.title(if (big) 32.sp else 24.sp))
            else {
                Figure(dist, unit, if (big) 56 else 34)
                Plain(next?.road?.ifEmpty { next.say(Words.hindi) } ?: Words.name(g.route.dest.name), t.body(if (big) 25.sp else 20.sp))
            }
        }
    }
}

/** Only what has to be a key while a trip runs. */
@Composable
private fun TripKeys(k: Cockpit) = Row(Modifier.padding(bottom = 2.dp), Arrangement.spacedBy(10.dp)) {
    val t = t()
    IconButton(Icon.Share, "Share my arrival time", Modifier.tileBody(t, lift = 0.6f)) { k.shareArrival() }
    IconButton(Icon.Close, "End", Modifier.tileBody(t, lift = 0.6f), tint = t.colors.danger, onClick = k::stopTrek)
}

/** Themes that give the next turn its own colour get everything on it in a colour that reads well there. */
private fun HelmTheme.turned(): HelmTheme {
    if (look.turn == Color.Unspecified) return this
    val ink = readableOn(look.turn)
    return copy(colors = colors.copy(surface = look.turn, text = ink, muted = ink.copy(alpha = 0.86f), primary = look.turn), look = look.copy(face = FaceStyle.Flat))
}

private fun Modifier.turnBody(t: HelmTheme): Modifier = composed { if (t.look.turn == Color.Unspecified) widthIn(max = 560.dp).fillMaxWidth().tileBody(t) else widthIn(max = 420.dp).fillMaxWidth().kept().background(t.look.turn, t.shape) }

@Composable
private fun TurnCard(k: Cockpit, g: Trek.Going, modifier: Modifier) = CompositionLocalProvider(LocalHelm provides t().turned()) {
    val t = t()
    Column(modifier.turnBody(t).padding(if (t.look.turn == Color.Unspecified) 16.dp else 12.dp), Arrangement.spacedBy(12.dp)) {
        TurnLine(k, g, 112.dp)
        val p = g.progress
        val then = p.then
        // Two turns close together are the ones people miss.
        if (then != null && p.next != null && then.along - p.next.along < 250) Row(Modifier.padding(start = 8.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
            Label("Then"); Arrow(k, then.turn, 28.dp, t.colors.text); Plain(then.road.ifEmpty { then.say(Words.hindi) }, t.body(20.sp))
        }
    }
}

/** The foot of the map while another app guides: what [TripBar] is for Dashscape's own trips. */
@Composable
private fun OutsideBar(k: Cockpit, n: NextTurn) {
    val t = t()
    val at = com.helm.launcher.system.Reach.arrivalIn(n)
    val app = k.appOf(n.pkg)
    BoxWithConstraints(Modifier.widthIn(max = 760.dp).fillMaxWidth()) { Row(Modifier.fillMaxWidth().height(100.dp).tileBody(t).padding(start = 26.dp, end = 12.dp), Arrangement.spacedBy(16.dp), Alignment.CenterVertically) {
        if (at != null) Column(Modifier.weight(1f)) { Label("Arriving"); Plain(at, t.title(32.sp)) }
        else HText(if (app != null) "${app.label} is guiding" else "Another app is guiding", t.body(24.sp), Modifier.weight(1f))
        // On a narrow map the time itself matters more than sharing it.
        if (at != null && this@BoxWithConstraints.maxWidth >= 360.dp) IconButton(Icon.Share, "Share my arrival time") { k.shareArrival() }
        PillButton("Open", onClick = k::openNavigation)
        if (n.stop != null) PillButton("End", danger = true) { k.stopOutside() }
    } }
}

/** Google Maps, Waze or another app is guiding: show its turn here, one tap from the app itself. */
@Composable
private fun OutsideTurn(k: Cockpit, n: NextTurn, modifier: Modifier) = CompositionLocalProvider(LocalHelm provides t().turned()) {
    val t = t()
    val c = t.colors
    Row(modifier.turnBody(t).tap("Open navigation", t.shape, onClick = k::openNavigation).padding(16.dp), Arrangement.spacedBy(22.dp), Alignment.CenterVertically) {
        Box(Modifier.size(112.dp).face(c.primary).padding(16.dp), Alignment.Center) {
            if (n.icon != null) Image(n.icon, null, Modifier.fillMaxSize(), colorFilter = if (n.tintable) ColorFilter.tint(c.onPrimary) else null) else HelmIcon(Icon.Navigate, c.onPrimary, 64.dp)
        }
        Column(Modifier.weight(1f), Arrangement.spacedBy(4.dp)) {
            Plain(n.headline, t.title(40.sp))
            if (n.detail.isNotBlank()) Plain(n.detail, t.body(23.sp), maxLines = 2)
            if (n.summary.isNotBlank()) PlainLabel(n.summary)
        }
    }
}

/** Typing takes the whole screen: on a low one the keyboard covers more than half, and what is found has to stay in sight above it. */
@Composable
internal fun SearchSheet(k: Cockpit) {
    val t = t()
    Box(Modifier.fillMaxSize().background(t.colors.bg).pointerInput(Unit) { detectTapGestures { } }.padding(8.dp)) { SearchPanel(k, false) }
}

@Composable
private fun SearchPanel(k: Cockpit, moving: Boolean) = BoxWithConstraints(Modifier.fillMaxSize().imePadding()) {
    val tight = maxHeight < 330.dp
    val t = t()
    val c = t.colors
    var text by remember { mutableStateOf("") }
    var results by remember { mutableStateOf<List<Found>?>(null) }
    var busy by remember { mutableStateOf(false) }
    var failed by remember { mutableStateOf(false) }
    val tag = k.desk.tag
    LaunchedEffect(Unit) { k.warmSearch() }
    LaunchedEffect(text, tag) {
        failed = false
        if (tag == null && text.trim().length < 3) { results = null; busy = false; return@LaunchedEffect }
        busy = true
        // Waits for a pause in typing, so the search service gets one question and not one per letter.
        if (tag == null) delay(550)
        val got = if (tag != null) k.around(tag) else k.search(text.trim())
        failed = got == null; results = got; busy = false
    }
    fun go(p: Place) { val stop = k.desk.stop; k.desk.close(); if (stop) k.addStop(p) else k.navigate(p) }
    Column(Modifier.fillMaxSize().tileBody(t).padding(if (tight) 8.dp else 16.dp), Arrangement.spacedBy(if (tight) 4.dp else 12.dp)) {
        Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) {
            IconButton(Icon.Back, "Back to the map") { k.desk.close() }
            if (tag != null) HText("${nearby.firstOrNull { it.tag == tag }?.title ?: "Places"} near you", t.title(28.sp), Modifier.weight(1f))
            else if (moving) HText("Pick a place, or say it", t.title(26.sp), Modifier.weight(1f))
            else TextEntry(text, if (k.desk.stop) "Where do you want to stop?" else "Search for a place or address", Modifier.weight(1f), focus = true) { text = it }
            IconButton(Icon.Mic, "Say a place", filled = moving) { k.listen { said -> k.desk.tag = null; if (moving) go(Place(said.replaceFirstChar(Char::uppercase), said)) else text = said } }
        }
        // Once something is typed, the room above the keyboard belongs to the results.
        if (tag != null || text.trim().length < 3) Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), Arrangement.spacedBy(8.dp)) {
            nearby.forEach { n -> Choice(n.title, tag == n.tag, icon = n.icon) { k.desk.tag = if (tag == n.tag) null else n.tag } }
        }
        val saved = k.config.places.filter { it.isSet }.map { Found(it, "Saved place", null) }
        val recent = k.config.recent.map { Found(it, "Recent", null) }
        // Places the driver knows are there at once, before the internet answers.
        val known = if (tag != null || text.trim().length < 3) emptyList() else (saved + recent).filter { Words.name(it.place.name).contains(text.trim(), true) || it.place.name.contains(text.trim(), true) }.distinctBy { it.place.name }
        val list = results?.let { r -> known + r.filter { f -> known.none { it.place.name == f.place.name && it.place.lat == f.place.lat } } } ?: if (busy || failed) known else saved + recent
        when {
            busy && list.isEmpty() -> Hint("Searching")
            failed && list.isEmpty() -> Hint(if (k.drive().lat == null && tag != null) "Dashscape can't tell where you are yet. Go near a window or outside." else "Couldn't search. Check your internet connection.")
            list.isEmpty() -> Hint(if (results != null) "Nothing found nearby" else "Places you visit will appear here")
            else -> LazyColumn(Modifier.weight(1f).fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                items(list) { f ->
                    Row(Modifier.fillMaxWidth().heightIn(min = if (tight) 64.dp else 84.dp).tap("Go to ${f.place.name}") { go(f.place) }.padding(horizontal = 12.dp, vertical = if (tight) 2.dp else 8.dp), Arrangement.spacedBy(18.dp), Alignment.CenterVertically) {
                        Box(Modifier.size(if (tight) 44.dp else 52.dp).face(c.surfaceHigh), Alignment.Center) { HelmIcon(if (f.detail == "Recent") Icon.Clock else if (f.detail == "Saved place") Icon.Star else nearby.firstOrNull { it.tag == tag }?.icon ?: Icon.Pin, c.primary, 28.dp) }
                        Column(Modifier.weight(1f)) { Plain(Words.name(f.place.name), t.body(24.sp)); if (f.detail.isNotEmpty()) PlainLabel(if (f.detail == "Recent" || f.detail == "Saved place") Words.tr(f.detail) else f.detail) }
                        f.meters?.let { m -> Guide.shown(m, k.config.speedUnit).let { (v, u) -> HText("$v $u", t.body(22.sp, c.muted)) } }
                    }
                }
            }
        }
    }
}

@Composable
private fun Hint(text: String) = Box(Modifier.fillMaxWidth().height(160.dp), Alignment.Center) { HText(text, t().body(22.sp, t().colors.muted), maxLines = 2) }

/** A stand-in map in the theme's colours, for the theme gallery. */
fun DrawScope.mapSketch(p: MapPalette, focus: Offset) {
    val w = size.width
    val h = size.height
    drawRect(p.land)
    fun line(width: Float, color: androidx.compose.ui.graphics.Color, vararg q: Float) {
        val path = Path().apply { moveTo(w * q[0], h * q[1]); var i = 2; while (i < q.size) { lineTo(w * q[i], h * q[i + 1]); i += 2 } }
        drawPath(path, color, style = Stroke(width, cap = StrokeCap.Round, join = StrokeJoin.Round))
    }
    val u = h / 100f
    drawPath(Path().apply { moveTo(w * 0.70f, 0f); quadraticTo(w * 0.78f, h * 0.35f, w, h * 0.42f); lineTo(w, 0f); close() }, p.water)
    drawPath(Path().apply { moveTo(0f, h * 0.62f); lineTo(w * 0.24f, h * 0.55f); lineTo(w * 0.30f, h); lineTo(0f, h); close() }, p.park)
    for (i in 0..7) { line(1.4f * u, p.small, i * 0.14f - 0.1f, 1f, i * 0.14f + 0.08f, 0f); line(1.4f * u, p.small, 0f, i * 0.15f + 0.05f, 1f, i * 0.15f - 0.06f) }
    line(3.4f * u, p.mid, 0f, 0.36f, 0.45f, 0.30f, 1f, 0.55f)
    line(4.6f * u, p.major, 0.30f, 1f, 0.44f, 0.42f, 0.38f, 0f)
    line(6f * u, p.motorway, 0f, 0.84f, 0.5f, 0.74f, 1f, 0.80f)
    val o = Offset(w * focus.x, h * focus.y)
    val way = Path().apply { moveTo(o.x, o.y); lineTo(o.x, h * 0.40f); quadraticTo(o.x, h * 0.28f, o.x + w * 0.10f, h * 0.26f); lineTo(w * 0.94f, h * 0.16f) }
    drawPath(way, p.routeEdge, style = Stroke(6f * u, cap = StrokeCap.Round, join = StrokeJoin.Round))
    drawPath(way, p.route, style = Stroke(4.2f * u, cap = StrokeCap.Round, join = StrokeJoin.Round))
    val r = 6.5f * u
    val car = Path().apply { moveTo(o.x, o.y - r); lineTo(o.x + r * 0.75f, o.y + r * 0.85f); lineTo(o.x, o.y + r * 0.42f); lineTo(o.x - r * 0.75f, o.y + r * 0.85f); close() }
    drawPath(car, p.puck, style = Stroke(2.4f * u, join = StrokeJoin.Round))
    drawPath(car, p.route)
}
