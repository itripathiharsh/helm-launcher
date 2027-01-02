package com.helm.launcher.ui

import androidx.compose.runtime.snapshotFlow
import kotlinx.coroutines.flow.collectLatest
import com.helm.launcher.data.Words
import android.appwidget.AppWidgetHostView
import android.os.SystemClock
import android.view.ViewGroup
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import com.helm.launcher.data.Space
import com.helm.launcher.map.Found
import com.helm.launcher.map.TileStore
import com.helm.launcher.map.Trek
import com.helm.launcher.system.Call
import com.helm.launcher.system.Message
import com.helm.launcher.data.HelmConfig
import com.helm.launcher.data.Place
import com.helm.launcher.data.SpeedUnit
import com.helm.launcher.data.ThemeMode
import com.helm.launcher.data.Tile
import com.helm.launcher.data.WidgetType
import com.helm.launcher.system.AppInfo
import com.helm.launcher.system.DriveState
import com.helm.launcher.system.Health
import com.helm.launcher.system.NextTurn
import com.helm.launcher.system.NowPlaying
import com.helm.launcher.system.Road
import com.helm.launcher.system.Song
import com.helm.launcher.system.Sky
import com.helm.launcher.system.Trip
import com.helm.launcher.system.Weather
import com.helm.launcher.system.limitNow
import com.helm.launcher.system.posted
import com.helm.launcher.theme.BarStyle
import com.helm.launcher.theme.GaugeStyle
import com.helm.launcher.theme.face
import com.helm.launcher.theme.LocalHelm
import kotlinx.coroutines.delay
import java.util.Locale

/**
 * What the widgets need, and what they can do. The real implementation is in Home.kt; tests supply
 * fixed values, which is how every theme and layout gets screenshotted without a car.
 */
interface Cockpit {
    val config: HelmConfig
    val drive: () -> DriveState
    val trip: () -> Trip
    val now: () -> NowPlaying
    val weather: () -> Weather?
    val nextTurn: () -> NextTurn?
    val minute: () -> Long
    val volume: () -> Float
    val brightness: () -> Float
    val dockApps: List<AppInfo>
    val night: Boolean
    val animate: Boolean

    val trek: () -> Trek
    val call: () -> Call?
    val messages: () -> List<Message>
    /** Null in previews, where the map is drawn as a sketch. */
    val tiles: TileStore?
    val desk: MapDesk
    val musicApps: List<AppInfo>
    /** Speed limit and cameras on the road under the car. */
    val road: () -> Road get() = { Road() }
    /** What the car's own computer says, with an adapter plugged in. */
    val health: () -> Health get() = { Health() }
    /** There is somewhere for the car's values to come from: CarReadout, or an adapter of Dashscape's own. */
    val hasEngine: Boolean get() = false
    fun openEngine() = Unit
    /** Bass, voices and the rest, for everything that plays. */
    fun openSoundDna() = Unit
    /** Keeps the menu bar the way the driver arranged it. */
    fun orderBar(names: List<String>) = Unit
    /** A newer Dashscape is out. */
    val updateReady: Boolean get() = false
    /** Most played first. */
    val songs: () -> List<Song>

    fun show(space: Space)
    fun plan(place: Place)
    fun startTrek()
    /** Asks for the same trip once more. */
    fun retryTrek() = Unit
    fun pickRoute(route: com.helm.launcher.map.Route) = Unit
    fun addStop(place: Place) = Unit
    fun clearStops() = Unit
    fun avoidTolls(on: Boolean) = Unit
    fun stopTrek()
    fun handOff(place: Place)
    fun setVoice(on: Boolean)
    suspend fun search(text: String): List<Found>?
    suspend fun around(tag: String): List<Found>?
    fun listen(onText: (String) -> Unit)
    fun useSource(pkg: String)
    fun playItem(id: Long)
    fun playSong(song: Song)
    fun forgetSong(song: Song)
    suspend fun cover(song: Song): ImageBitmap?
    fun extra(id: String)
    fun seek(fraction: Float)
    fun answer()
    fun hangUp()
    fun dial(number: String)
    fun editPeople()
    fun reply(m: Message, text: String)
    fun readAloud(m: Message)
    fun forget(m: Message)
    fun appOf(pkg: String): AppInfo?

    fun mediaPlayPause()
    fun mediaNext()
    fun mediaPrevious()
    fun openPlayer()
    fun grantMedia()
    fun grantLocation()
    fun enableWeather()
    fun navigate(place: Place)
    fun nearby(what: String)
    fun openNavigation()
    fun editPlaces()
    fun launch(app: AppInfo)
    fun appByKey(key: String): AppInfo?
    fun setVolume(f: Float)
    fun setBrightness(f: Float)
    fun setThemeMode(mode: ThemeMode)
    fun resetTrip()
    fun parkHere()
    fun clearParked()

    /** Opens the voice card. With [place], a bare name is taken as somewhere to go. */
    fun talk(place: Boolean = false) = Unit
    /** Like [navigate], but sets off without another tap. */
    fun goNow(place: Place) = navigate(place)
    /** Where another navigation app was sent, when Dashscape did the sending. */
    val outsideDest: Place? get() = null
    /** The way to [outsideDest], drawn while another app guides. */
    val track: com.helm.launcher.map.Track? get() = null
    /** The driver is about to search. */
    suspend fun warmSearch() = Unit
    fun stopOutside() = false
    fun sos() = Unit
    fun shareArrival() = Unit
    fun share(text: String) = Unit
    fun write(person: com.helm.launcher.data.Person, text: String) = Unit
    /** Calls at once when the driver allowed that, and otherwise opens the phone app with the number ready. */
    fun ring(number: String) = dial(number)
    fun pinSong(song: Song, on: Boolean) = Unit
    fun pinCurrent() = false
    fun playWords(words: String, pkg: String? = null) = false
    /** The music app that is in use, playing or paused. */
    val playerInUse: String? get() = null
    fun pauseMusic() = mediaPlayPause()
    fun resumeMusic() = mediaPlayPause()
    fun toggleMute() = Unit
    val allApps: List<AppInfo> get() = musicApps
    /** Finished drives and the one going on now. */
    fun trips(): List<com.helm.launcher.data.Drive> = emptyList()
    fun logFuel(f: com.helm.launcher.data.Fill) = Unit
    fun unlogFuel(f: com.helm.launcher.data.Fill) = Unit
    fun openSettings(page: SettingsPage?) = Unit
    fun useDriver(i: Int) = Unit
    fun pickDriver() = Unit
    fun editDrivers() = Unit

    fun widgetView(id: Int): AppWidgetHostView?
    fun cachedIcon(key: String): ImageBitmap?
    suspend fun icon(key: String, px: Int): ImageBitmap?
}

fun HelmConfig.toDisplaySpeed(mps: Float): Float = (mps * speedUnit.perMps).let { if (it < 1f) 0f else (it + speedCorrection).coerceAtLeast(0f) }

internal fun Cockpit.clockTime(at: Long): String = java.text.SimpleDateFormat(if (config.clock24h) "HH:mm" else "h:mm a", Words.locale).format(java.util.Date(at))

/** When the driver arrives and where, whichever app is guiding. */
internal fun Cockpit.reaching(): Pair<String, String?>? {
    val t = trek()
    if (t is com.helm.launcher.map.Trek.Going) return clockTime(minute() + (t.progress.secondsLeft * 1000).toLong()) to t.route.dest.name.takeIf { t.route.dest.savedAt == 0L }
    return nextTurn()?.let { com.helm.launcher.system.Reach.arrivalIn(it) }?.let { it to outsideDest?.takeIf { p -> p.savedAt == 0L }?.name }
}

internal fun HelmConfig.distance(m: Double): Pair<String, String> {
    val v = if (speedUnit == SpeedUnit.Mph) m / 1609.344 else m / 1000.0
    return String.format(Locale.getDefault(), if (v < 100) "%.1f" else "%.0f", v) to if (speedUnit == SpeedUnit.Mph) "mi" else "km"
}

private fun tr(text: String) = Words.tr(text)

internal fun HelmConfig.temp(c: Float) = "${Math.round(if (fahrenheit) c * 9f / 5f + 32f else c)}°"

@Composable
fun Widget(tile: Tile, cockpit: Cockpit, modifier: Modifier = Modifier) {
    val pad = when (tile.type) {
        WidgetType.App, WidgetType.System -> 8.dp
        WidgetType.Speed -> 14.dp
        else -> 16.dp
    }
    Box(modifier.fillMaxSize().padding(pad)) {
        when (tile.type) {
            WidgetType.Speed -> SpeedWidget(cockpit)
            WidgetType.Clock -> ClockFace(cockpit.minute(), cockpit.config.clock24h)
            WidgetType.Music -> MusicWidget(cockpit)
            WidgetType.Navigate -> NavigateWidget(cockpit)
            WidgetType.Weather -> WeatherWidget(cockpit)
            WidgetType.Trip -> TripWidget(cockpit)
            WidgetType.Compass -> CompassWidget(cockpit)
            WidgetType.Apps -> AppsWidget(cockpit)
            WidgetType.App -> AppWidget(cockpit, tile.app)
            WidgetType.Quick -> QuickWidget(cockpit)
            WidgetType.Parking -> ParkingWidget(cockpit)
            WidgetType.System -> SystemWidget(cockpit, tile.appWidgetId)
        }
    }
}

/** One consistent way to say "this needs something from you", with the button that fixes it. */
@Composable
internal fun Ask(icon: Icon, text: String, action: String, onClick: () -> Unit) = BoxWithConstraints(Modifier.fillMaxSize(), Alignment.Center) {
    val t = LocalHelm.current
    val roomForIcon = maxWidth > 340.dp
    if (maxWidth > maxHeight * 1.9f || maxHeight < 170.dp) Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(16.dp), Alignment.CenterVertically) {
        if (roomForIcon) HelmIcon(icon, t.colors.muted, 36.dp)
        HText(text, t.body(20.sp, t.colors.muted), Modifier.weight(1f), maxLines = 3)
        PillButton(action, primary = true, onClick = onClick)
    } else Column(Modifier.fillMaxWidth(), Arrangement.spacedBy(12.dp), Alignment.CenterHorizontally) {
        HText(text, t.body(20.sp, t.colors.muted), maxLines = 3, align = TextAlign.Center)
        PillButton(action, primary = true, onClick = onClick)
    }
}

/** The speed, with the road's own limit as a small sign in the corner whenever it is known. */
@Composable
fun SpeedWithLimit(k: Cockpit, modifier: Modifier = Modifier, resting: Boolean = false) = BoxWithConstraints(modifier.fillMaxSize()) {
    val speed = remember(k) { { k.drive().speedMps?.let(k.config::toDisplaySpeed) } }
    val limit by remember(k) { derivedStateOf { k.config.limitNow(k.road()) } }
    val sign by remember(k) { derivedStateOf { k.config.posted(k.road()) } }
    SpeedGauge(speed, k.config.speedUnit.dialMax, k.config.speedUnit.label, limit, k.animate, resting = resting)
    // Away from the parts of each speedometer that move.
    val corner = if (LocalHelm.current.gauge == GaugeStyle.Strip) Alignment.BottomEnd else Alignment.TopEnd
    sign?.let { LimitSign(it, if (minOf(maxWidth, maxHeight) > 190.dp) 68.dp else 52.dp, Modifier.align(corner)) }
}

@Composable
private fun SpeedWidget(k: Cockpit) {
    // Derived, so a new GPS fix redraws the gauge without recomposing this widget.
    val allowed by remember(k) { derivedStateOf { k.drive().hasPermission } }
    if (!allowed) return Ask(Icon.Gauge, "Speed comes from GPS", "Allow", k::grantLocation)
    val early by remember(k) { derivedStateOf { k.drive().beforeDrive } }
    if (early) return SpeedLater(Modifier.fillMaxSize())
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val spare = maxHeight - maxWidth > 70.dp && maxWidth > 220.dp
        Column(Modifier.fillMaxSize()) {
            SpeedWithLimit(k, Modifier.weight(1f))
            if (spare) Row(Modifier.fillMaxWidth().padding(top = 12.dp, bottom = 4.dp), Arrangement.SpaceEvenly) {
                val t = LocalHelm.current
                val trip = k.trip()
                val (dist, unit) = k.config.distance(trip.meters)
                Column(horizontalAlignment = Alignment.CenterHorizontally) { HText("$dist $unit", t.title(24.sp)); Label("Trip") }
                Column(horizontalAlignment = Alignment.CenterHorizontally) { HText("${Math.round(trip.averageMps * k.config.speedUnit.perMps)}", t.title(24.sp)); Label("Average") }
            }
        }
    }
}

@Composable
private fun MusicWidget(k: Cockpit) = BoxWithConstraints(Modifier.fillMaxSize()) {
    val t = LocalHelm.current
    val c = t.colors
    val now = k.now()
    val w = maxWidth
    val h = maxHeight
    val step = minOf(Touch, (w - 16.dp) / 3)
    val play = if (step < Touch) step else 84.dp
    val controls = step * 2 + play + 16.dp

    @Composable fun Art(size: Dp) = Box(
        Modifier.size(size).clip(t.smallShape).background(c.surfaceHigh).tap("Open player", onClick = k::openPlayer), Alignment.Center,
    ) {
        val art = now.art
        if (art != null) Image(art, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop, colorFilter = t.artFilter()) else HelmIcon(Icon.Music, c.primary, size * 0.42f)
    }

    @Composable fun Words(m: Modifier, size: Int, lines: Int) = Column(m.tap("Open player", onClick = k::openPlayer).padding(4.dp), Arrangement.spacedBy(2.dp, Alignment.CenterVertically)) {
        val title = when {
            now.title.isNotBlank() -> now.title
            !now.connected -> tr("Music")
            else -> tr(NOTHING_ON)
        }
        Plain(title, t.title(size.sp), maxLines = lines)
        if (now.artist.isNotBlank()) Plain(now.artist, t.body(22.sp, c.muted)) else if (!now.hasTrack) HText("Tap to open your player", t.label(20.sp), maxLines = lines)
    }

    @Composable fun Buttons(m: Modifier = Modifier, big: Dp = play) = Row(m, Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally), Alignment.CenterVertically) {
        IconButton(Icon.Previous, "Previous track", size = step, onClick = k::mediaPrevious)
        IconButton(if (now.playing) Icon.Pause else Icon.Play, if (now.playing) "Pause" else "Play", size = big, iconSize = big * 0.48f, filled = true, onClick = k::mediaPlayPause)
        IconButton(Icon.Next, "Next track", size = step, onClick = k::mediaNext)
    }

    @Composable fun Progress(m: Modifier = Modifier.fillMaxWidth()) {
        if (now.durationMs <= 0L) return
        var tick by remember { mutableLongStateOf(SystemClock.elapsedRealtime()) }
        val shown = LocalShown.current
        LaunchedEffect(now.playing, now.positionAt) { snapshotFlow { shown.value }.collectLatest { while (it) { tick = SystemClock.elapsedRealtime(); if (!now.playing) break; delay(1000) } } }
        if (t.look.bar != BarStyle.Round) Spacer(m.height(14.dp).drawBehind { level(t, now.progress(tick), 7.dp.toPx(), false) })
        else Spacer(m.height(6.dp).drawBehind {
            val y = size.height / 2
            drawLine(c.surfaceHigh, Offset(y, y), Offset(size.width - y, y), size.height, StrokeCap.Round)
            val x = (size.width - y * 2) * now.progress(tick)
            if (x > 0f) drawLine(c.primary, Offset(y, y), Offset(y + x, y), size.height, StrokeCap.Round)
        })
    }

    val wordsBeside = w - controls - 16.dp
    when {
        // Buttons still work through hardware media keys, so they stay available before access is granted.
        !now.connected && h > 190.dp -> Column(Modifier.fillMaxSize(), Arrangement.SpaceBetween, Alignment.CenterHorizontally) {
            Box(Modifier.weight(1f)) { Ask(Icon.Music, "See the song and album art here", "Allow", k::grantMedia) }
            Buttons()
        }
        h > 230.dp && w > h * 1.3f && w > 480.dp -> Row(Modifier.fillMaxSize(), Arrangement.spacedBy(24.dp), Alignment.CenterVertically) {
            Art(minOf(h, w * 0.42f))
            Column(Modifier.weight(1f).fillMaxHeight(), Arrangement.SpaceEvenly) { Words(Modifier.fillMaxWidth(), 32, 2); Progress(); Buttons(Modifier.fillMaxWidth(), 96.dp) }
        }
        h > 340.dp -> Column(Modifier.fillMaxSize(), Arrangement.SpaceBetween, Alignment.CenterHorizontally) {
            Art(minOf(h - 230.dp, w)); Words(Modifier.fillMaxWidth(), 30, 1); Progress(); Buttons(Modifier.fillMaxWidth())
        }
        h > 230.dp -> Column(Modifier.fillMaxSize(), Arrangement.SpaceBetween) {
            Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(16.dp), Alignment.CenterVertically) { if (w > 280.dp) Art(minOf(h - 130.dp, 128.dp)); Words(Modifier.weight(1f), 26, 2) }
            Progress(); Buttons(Modifier.fillMaxWidth())
        }
        wordsBeside >= 180.dp -> Row(Modifier.fillMaxSize(), Arrangement.spacedBy(16.dp), Alignment.CenterVertically) {
            val art = listOf(minOf(h, 150.dp), minOf(h, 92.dp)).firstOrNull { wordsBeside - it - 16.dp >= 200.dp }
            if (art != null) Art(art)
            Column(Modifier.weight(1f), Arrangement.spacedBy(8.dp)) { Words(Modifier.fillMaxWidth(), 26, if (h > 120.dp) 2 else 1); Progress() }
            Buttons()
        }
        h >= 140.dp -> Column(Modifier.fillMaxSize(), Arrangement.SpaceBetween) { Words(Modifier.fillMaxWidth(), 24, 1); Buttons(Modifier.fillMaxWidth(), step) }
        else -> Row(Modifier.fillMaxSize(), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) {
            Words(Modifier.weight(1f), 22, 1)
            IconButton(if (now.playing) Icon.Pause else Icon.Play, if (now.playing) "Pause" else "Play", filled = true, onClick = k::mediaPlayPause)
            if (w > 330.dp) IconButton(Icon.Next, "Next track", onClick = k::mediaNext)
        }
    }
}

@Composable
private fun NavigateWidget(k: Cockpit) = BoxWithConstraints(Modifier.fillMaxSize()) {
    val t = LocalHelm.current
    val c = t.colors
    val going = k.trek() as? Trek.Going
    if (going != null) return@BoxWithConstraints Box(Modifier.fillMaxSize().tap("Open the map") { k.show(Space.Map) }, Alignment.CenterStart) { TurnLine(k, going, minOf(this@BoxWithConstraints.maxHeight, 120.dp)) }
    val turn = k.nextTurn()
    if (turn != null) {
        val sign = minOf(maxHeight, maxWidth * 0.34f, 190.dp)
        val roomy = maxHeight > 200.dp
        Row(Modifier.fillMaxSize().tap("Open navigation", onClick = k::openNavigation), Arrangement.spacedBy(24.dp), Alignment.CenterVertically) {
            Box(Modifier.size(sign).face(c.primary).padding(sign * 0.14f), Alignment.Center) {
                if (turn.icon != null) Image(turn.icon, null, Modifier.fillMaxSize(), colorFilter = if (turn.tintable) ColorFilter.tint(c.onPrimary) else null) else HelmIcon(Icon.Navigate, c.onPrimary, sign * 0.6f)
            }
            Column(Modifier.weight(1f), Arrangement.spacedBy(6.dp)) {
                Plain(turn.headline, t.title(if (roomy) 52.sp else 36.sp), maxLines = if (roomy) 2 else 1)
                if (turn.detail.isNotBlank()) Plain(turn.detail, t.body(if (roomy) 28.sp else 24.sp), maxLines = 2)
                if (turn.summary.isNotBlank()) Plain(turn.summary, t.label(22.sp))
            }
        }
        return@BoxWithConstraints
    }

    val names = Words::name
    class Go(val icon: Icon, val label: String, val act: () -> Unit)
    val home = k.config.places.getOrNull(0)
    val work = k.config.places.getOrNull(1)
    val targets = buildList {
        add(Go(Icon.Home, (home?.name ?: "Home").let(names)) { if (home?.isSet == true) k.navigate(home) else k.editPlaces() })
        add(Go(Icon.Work, (work?.name ?: "Work").let(names)) { if (work?.isSet == true) k.navigate(work) else k.editPlaces() })
        add(Go(Icon.Fuel, tr("Fuel")) { k.nearby("amenity:fuel") })
        add(Go(Icon.Food, tr("Food")) { k.nearby("amenity:restaurant") })
        add(Go(Icon.Parking, tr("Parking")) { k.nearby("amenity:parking") })
        k.config.places.drop(2).filter { it.isSet }.forEach { p -> add(Go(Icon.Pin, p.name) { k.navigate(p) }) }
    }
    val showSearch = maxHeight > 176.dp
    val most = (maxWidth / 104.dp).toInt().coerceIn(2, 6)
    val rows = ((maxHeight - if (showSearch) 86.dp else 0.dp) / 92.dp).toInt().coerceIn(1, 3)
    val shown = targets.take(most * rows)
    // Fewest columns that still show everything, so nobody ends up alone on the last row.
    val cols = (2..most).firstOrNull { (shown.size + it - 1) / it <= rows } ?: most
    Column(Modifier.fillMaxSize(), Arrangement.spacedBy(10.dp)) {
        if (showSearch) Row(
            Modifier.fillMaxWidth().height(Touch).tap("Open navigation", onClick = k::openNavigation).face(c.primary).padding(horizontal = 24.dp),
            Arrangement.spacedBy(14.dp), Alignment.CenterVertically,
        ) { HelmIcon(Icon.Navigate, c.onPrimary, 32.dp); HText("Where to?", t.title(26.sp, c.onPrimary)) }
        shown.chunked(cols).forEach { line ->
            Row(Modifier.weight(1f).fillMaxWidth(), Arrangement.spacedBy(10.dp)) { line.forEach { g -> BigTarget(g.icon, g.label, g.act) } }
        }
    }
}

@Composable
private fun RowScope.BigTarget(icon: Icon, label: String, onClick: () -> Unit) {
    val t = LocalHelm.current
    BoxWithConstraints(Modifier.weight(1f).fillMaxHeight().tap(label, onClick = onClick).face(t.colors.surfaceHigh), Alignment.Center) {
        val room = maxHeight > 84.dp
        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)) {
            HelmIcon(icon, t.colors.primary, if (room) 34.dp else 28.dp)
            Plain(label, t.label(if (room) 20.sp else 18.sp, t.colors.text), Modifier.padding(horizontal = 6.dp))
        }
    }
}

@Composable
private fun WeatherWidget(k: Cockpit) = BoxWithConstraints(Modifier.fillMaxSize()) {
    val t = LocalHelm.current
    val c = t.colors
    val w = k.weather()
    if (!k.config.weatherEnabled) return@BoxWithConstraints Ask(Icon.Partly, "Weather where you are", "Turn on", k::enableWeather)
    if (w == null) return@BoxWithConstraints Box(Modifier.fillMaxSize(), Alignment.Center) {
        HText(if (k.drive().lat == null) "Weather appears once Dashscape knows where you are" else "Waiting for internet", t.body(20.sp, c.muted), maxLines = 3)
    }
    val narrow = maxWidth < 150.dp
    val big = minOf(maxHeight * 0.42f, 72.dp)
    val now: @Composable (Modifier) -> Unit = { m ->
        Row(m, Arrangement.spacedBy(if (narrow) 6.dp else 14.dp), Alignment.CenterVertically) {
            HelmIcon(w.sky.icon(w.isDay), c.primary, if (narrow) minOf(big, 38.dp) else big, description = w.sky.label)
            Column {
                HText(k.config.temp(w.tempC), t.number(big.value.coerceAtLeast(40f).sp))
                Label("${k.config.temp(w.highC)}${if (narrow) "/" else " / "}${k.config.temp(w.lowC)}")
            }
        }
    }
    val roomForHours = maxHeight > 210.dp
    val beside = ((maxWidth - 210.dp) / 72.dp).toInt()
    val hoursBeside = !roomForHours && beside >= 2 && maxHeight > 88.dp
    val count = if (hoursBeside) beside else (maxWidth / 78.dp).toInt()
    val hours: @Composable (Modifier) -> Unit = { m ->
        Row(m, Arrangement.SpaceBetween, Alignment.CenterVertically) {
            w.hours.take(count.coerceIn(0, 6)).forEach { h ->
                Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Label(h.hour.toString().padStart(2, '0'))
                    HelmIcon(h.sky.icon(h.hour in 6..18), if (h.sky == Sky.Rain || h.sky == Sky.Storm) c.secondary else c.text, 30.dp)
                    HText(k.config.temp(h.tempC), t.body(20.sp))
                }
            }
        }
    }
    when {
        roomForHours -> Column(Modifier.fillMaxSize(), Arrangement.SpaceEvenly) { now(Modifier.fillMaxWidth()); hours(Modifier.fillMaxWidth()) }
        hoursBeside -> Row(Modifier.fillMaxSize(), Arrangement.spacedBy(24.dp), Alignment.CenterVertically) { now(Modifier); hours(Modifier.weight(1f)) }
        else -> now(Modifier.align(Alignment.CenterStart))
    }
}

@Composable
private fun TripWidget(k: Cockpit) = BoxWithConstraints(Modifier.fillMaxSize()) {
    val t = LocalHelm.current
    val trip = k.trip()
    val (dist, unit) = k.config.distance(trip.meters)
    val mins = trip.movingMs / 60_000
    val time = if (mins < 60) "$mins min" else "${mins / 60}h ${(mins % 60).toString().padStart(2, '0')}"
    val avg = Math.round(trip.averageMps * k.config.speedUnit.perMps)
    val top = Math.round(trip.maxMps * k.config.speedUnit.perMps)
    val tall = maxHeight > 190.dp

    @Composable fun Stat(label: String, value: String, m: Modifier = Modifier) = Column(m) { HText(value, t.title(26.sp)); Label(label) }
    val wide = maxWidth > 400.dp
    Column(Modifier.fillMaxSize(), Arrangement.SpaceEvenly) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Row(Modifier.weight(1f).tap("Trips and fuel") { k.openSettings(SettingsPage.Car) }, verticalAlignment = Alignment.Bottom) {
                HText(dist, t.number(if (this@BoxWithConstraints.maxWidth < 280.dp) 36.sp else if (tall) 60.sp else 46.sp))
                HText(unit, t.body(22.sp, t.colors.muted), Modifier.padding(start = 8.dp, bottom = 6.dp))
            }
            if (!tall && wide) { Stat("Driving", time); Spacer(Modifier.width(24.dp)); Stat("Average", "$avg"); Spacer(Modifier.width(12.dp)) }
            IconButton(Icon.Undo, "Reset trip", iconSize = 28.dp, tint = t.colors.muted, onClick = k::resetTrip)
        }
        if (tall) Row(Modifier.fillMaxWidth()) {
            Stat("Driving", time, Modifier.weight(1f)); Stat("Average", "$avg", Modifier.weight(1f)); if (wide) Stat("Top", "$top", Modifier.weight(1f))
        } else if (!wide) Label("$time · avg $avg")
    }
}

@Composable
private fun CompassWidget(k: Cockpit) = BoxWithConstraints(Modifier.fillMaxSize(), Alignment.Center) {
    val t = LocalHelm.current
    val c = t.colors
    val d = k.drive()
    if (!d.hasPermission) return@BoxWithConstraints Ask(Icon.Compass, "Heading comes from GPS", "Allow", k::grantLocation)
    val h = d.headingDeg
    val names = listOf("N", "NE", "E", "SE", "S", "SW", "W", "NW")
    val side = minOf(maxWidth, maxHeight)
    Spacer(Modifier.fillMaxSize().drawBehind {
        val r = size.minDimension / 2 - 4.dp.toPx()
        val o = Offset(size.width / 2, size.height / 2)
        for (i in 0 until 24) rotate(i * 15f - (h ?: 0f), o) {
            val main = i % 6 == 0
            drawLine(if (i == 0) c.danger else if (main) c.text else c.outline, Offset(o.x, o.y - r), Offset(o.x, o.y - r + (if (main) 16 else 9).dp.toPx()), (if (main) 4 else 2).dp.toPx(), StrokeCap.Round)
        }
        drawCircle(c.primary, 5.dp.toPx(), Offset(o.x, o.y - r + 28.dp.toPx()))
    })
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        HText(h?.let { names[(((it + 22.5f) / 45f).toInt()) % 8] } ?: "–", t.number((side.value * 0.26f).coerceAtLeast(36f).sp))
        val alt = d.altitudeM?.let { if (k.config.speedUnit == SpeedUnit.Mph) "${Math.round(it * 3.28084)} ft" else "${Math.round(it)} m" }
        HText(if (h == null) "Drive to set" else alt ?: "${Math.round(h)}°", t.label(20.sp))
    }
}

@Composable
fun AppIcon(app: AppInfo, full: Dp, k: Cockpit, modifier: Modifier = Modifier) {
    val t = LocalHelm.current
    val size = full * t.icon
    val px = with(LocalDensity.current) { size.roundToPx() }.coerceIn(48, 256)
    var image by remember(app.key) { mutableStateOf(k.cachedIcon(app.key)) }
    LaunchedEffect(app.key) { if (image == null) image = k.icon(app.key, px) }
    val bitmap = image
    Box(modifier.size(size), Alignment.Center) {
        if (bitmap != null) Image(bitmap, null, Modifier.fillMaxSize())
        else Box(Modifier.fillMaxSize().face(t.colors.surfaceHigh), Alignment.Center) { Plain(app.label.take(1).uppercase(), t.title((size.value * 0.45f).sp, t.colors.primary)) }
    }
}

@Composable
private fun AppsWidget(k: Cockpit) = BoxWithConstraints(Modifier.fillMaxSize(), Alignment.Center) {
    val t = LocalHelm.current
    val apps = k.dockApps
    if (apps.isEmpty()) return@BoxWithConstraints HText("Pin apps from the app list to see them here", t.body(20.sp, t.colors.muted), maxLines = 3)
    val cols = (maxWidth / 130.dp).toInt().coerceIn(1, 6)
    val rows = (maxHeight / 124.dp).toInt().coerceAtLeast(1)
    val shown = apps.take(cols * rows)
    // Few apps in a big tile get bigger buttons instead of empty space.
    val best = (1..cols).firstOrNull { c -> (shown.size + c - 1) / c <= rows } ?: cols
    Column(Modifier.fillMaxSize(), Arrangement.spacedBy(10.dp)) {
        shown.chunked(best).forEach { line ->
            Row(Modifier.weight(1f).fillMaxWidth(), Arrangement.spacedBy(10.dp)) {
                line.forEach { a -> Box(Modifier.weight(1f).fillMaxHeight()) { BigApp(k, a) } }
                repeat(best - line.size) { Spacer(Modifier.weight(1f)) }
            }
        }
    }
}

@Composable
private fun BigApp(k: Cockpit, app: AppInfo) {
    val t = LocalHelm.current
    BoxWithConstraints(Modifier.fillMaxSize().tap(app.label) { k.launch(app) }.face(t.colors.surfaceHigh.copy(alpha = 0.55f)), Alignment.Center) {
        val icon = minOf(maxHeight * 0.52f, maxWidth * 0.62f, 104.dp)
        val roomForName = maxHeight > 96.dp
        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
            AppIcon(app, icon, k)
            if (roomForName) Plain(app.label, t.label(20.sp, t.colors.text), Modifier.padding(horizontal = 8.dp))
        }
    }
}

@Composable
private fun AppWidget(k: Cockpit, key: String?) {
    val t = LocalHelm.current
    val app = key?.let(k::appByKey)
    if (app == null) Box(Modifier.fillMaxSize(), Alignment.Center) { HText("App not installed", t.label(), maxLines = 2) } else BigApp(k, app)
}

@Composable
private fun QuickWidget(k: Cockpit) = BoxWithConstraints(Modifier.fillMaxSize()) {
    val bars = maxHeight > 140.dp
    val modes = maxHeight > 228.dp
    Column(Modifier.fillMaxSize(), Arrangement.spacedBy(12.dp, Alignment.CenterVertically)) {
        LevelBar(k.volume, "Volume", Modifier.weight(1f, false).height(84.dp).fillMaxWidth(), if (k.volume() <= 0.001f) Icon.Muted else Icon.Volume, k::setVolume)
        if (bars) LevelBar(k.brightness, "Brightness", Modifier.weight(1f, false).height(84.dp).fillMaxWidth(), Icon.Sun, k::setBrightness)
        if (modes) Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(8.dp)) {
            val labels = this@BoxWithConstraints.maxWidth > 440.dp
            for ((mode, icon) in listOf(ThemeMode.Day to Icon.Sun, ThemeMode.Night to Icon.Moon, ThemeMode.Auto to Icon.Auto)) {
                if (labels) Choice(mode.name, k.config.themeMode == mode, Modifier.weight(1f), icon) { k.setThemeMode(mode) }
                else IconButton(icon, "${mode.name} theme", Modifier.weight(1f), filled = k.config.themeMode == mode) { k.setThemeMode(mode) }
            }
        }
    }
}

@Composable
private fun ParkingWidget(k: Cockpit) = BoxWithConstraints(Modifier.fillMaxSize()) {
    val t = LocalHelm.current
    val p = k.config.parked
    if (p == null) return@BoxWithConstraints Ask(Icon.Car, "Remember where you park", "Save spot", k::parkHere)
    val ago = remember(k.minute(), p.savedAt) {
        val m = ((System.currentTimeMillis() - p.savedAt) / 60_000).coerceAtLeast(0)
        when { m < 1 -> "just now"; m < 60 -> "$m min ago"; m < 1440 -> "${m / 60} h ago"; else -> "${m / 1440} days ago" }
    }
    val words: @Composable (Modifier) -> Unit = { m -> Column(m) { HText("Car saved", t.title(24.sp)); Label(ago) } }
    if (maxWidth > 380.dp && maxHeight < 190.dp) Row(Modifier.fillMaxSize(), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) {
        words(Modifier.weight(1f)); IconButton(Icon.Navigate, "Guide me to the car", filled = true) { k.navigate(p) }; IconButton(Icon.Close, "Forget this spot", onClick = k::clearParked)
    } else Column(Modifier.fillMaxSize(), Arrangement.SpaceEvenly) {
        words(Modifier.fillMaxWidth())
        Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(8.dp)) { IconButton(Icon.Navigate, "Guide me to the car", filled = true) { k.navigate(p) }; IconButton(Icon.Close, "Forget this spot", onClick = k::clearParked) }
    }
}

@Composable
private fun SystemWidget(k: Cockpit, id: Int?) = BoxWithConstraints(Modifier.fillMaxSize(), Alignment.Center) {
    val t = LocalHelm.current
    val view = remember(id) { id?.let(k::widgetView) }
    if (view == null) return@BoxWithConstraints HText("This widget's app is no longer installed", t.body(20.sp, t.colors.muted), maxLines = 3)
    val w = maxWidth.value.toInt()
    val h = maxHeight.value.toInt()
    LaunchedEffect(view, w, h) {
        @Suppress("DEPRECATION")
        runCatching { view.updateAppWidgetSize(null, w, h, w, h) }
    }
    AndroidView({ (view.parent as? ViewGroup)?.removeView(view); view }, Modifier.fillMaxSize())
}
