package com.helm.launcher.ui

import com.helm.launcher.data.Words
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.pager.PagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.*
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.*
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.*
import com.helm.launcher.data.*
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalDensity
import com.helm.launcher.map.*
import com.helm.launcher.system.*
import com.helm.launcher.theme.*


internal fun Space.icon() = when (this) { Space.Map -> Icon.Navigate; Space.Music -> Icon.Music; Space.Phone -> Icon.Phone; Space.Board -> Icon.Widgets; Space.Apps -> Icon.Apps }

/**
 * One cockpit. The rail switches the main area, the instrument panel never moves, and whatever the driver
 * is not looking at stays in reach: the song while on the map, the next turn while in the music.
 */
@Composable
fun CockpitScreen(
    k: Cockpit, map: MapState, space: Space, pages: List<Page>, form: FormFactor, pager: PagerState, editing: Boolean, canUndo: Boolean, moving: Boolean,
    apps: List<AppInfo>, actions: HomeActions, modifier: Modifier = Modifier,
) {
    if (editing) return CompositionLocalProvider(LocalKept provides false) { Spaces(k, map, space, pages, form, pager, true, canUndo, moving, apps, actions, emptyList(), modifier) }
    var before by remember { mutableStateOf(Space.Map) }
    LaunchedEffect(space) { if (space != Space.Apps) before = space }
    var followed by remember { mutableStateOf(true) }
    val slide = { if (space == Space.Apps) k.show(before) else k.show(Space.Apps) }
    val past = rememberPastEnd(LocalDensity.current) { if (space == Space.Board) k.show(Space.Apps) }
    CompositionLocalProvider(LocalKept provides true, LocalBarOrder provides rememberOrder(k, moving)) {
        BoxWithConstraints(modifier.fillMaxSize().slides(space, { followed = map.following }) { if (followed) map.following = true; slide() }.nestedScroll(past)) {
            ReadyPages(k, map, space, pages, form, pager, moving, apps, actions, maxWidth, maxHeight)
            if (!moving && space == Space.Map && k.desk.searching) SearchSheet(k)
        }
    }
}

/** Arranging things is for a car that stands still. */
@Composable
private fun rememberOrder(k: Cockpit, moving: Boolean): BarOrder {
    val drives by rememberUpdatedState(moving)
    return remember(k) { BarOrder({ !drives && !k.config.lockLayout }) { k.orderBar(it) } }
}

/** The engine page, or one that belongs to [space], with the menu bar around it, so every other page stays one tap away. */
@Composable
internal fun WithBar(k: Cockpit, form: FormFactor, actions: HomeActions, moving: Boolean = false, space: Space? = null, content: @Composable () -> Unit) = CompositionLocalProvider(LocalBarOrder provides rememberOrder(k, moving)) {
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val items = railItems(k, space, actions)
        Beside(ownEdge(LocalHelm.current, k.config, form == FormFactor.Portrait, maxHeight), maxWidth, maxHeight, { up, m -> AnyRail(items, up, m) }, content)
    }
}

@Composable
internal fun Spaces(
    k: Cockpit, map: MapState, space: Space, pages: List<Page>, form: FormFactor, pager: PagerState, editing: Boolean, canUndo: Boolean, moving: Boolean,
    apps: List<AppInfo>, actions: HomeActions, items: List<RailItem>, modifier: Modifier,
) {
    val t = LocalHelm.current
    val gap = t.gap.dp
    if (editing) return BoardSpace(k, pages, form, pager, true, canUndo, actions, modifier.fillMaxSize().padding(gap))
    val panelled = space == Space.Map || space == Space.Music || space == Space.Phone
    val main: @Composable (Modifier) -> Unit = { m ->
        // The pages themselves can hold any number of panels.
        CompositionLocalProvider(LocalKept provides false) {
            when (space) {
                Space.Map -> Spacer(m)
                Space.Music -> MusicSpace(k, m)
                Space.Phone -> PhoneSpace(k, moving, m)
                Space.Board -> BoardSpace(k, pages, form, pager, false, canUndo, actions, m)
                Space.Apps -> AppsSpace(k, apps, k.config.hiddenApps, moving, actions::appMenu, m)
            }
        }
    }
    if (t.look.cabin != CabinStyle.Console) return ThemedCabin(Cabin(k, map, space, form, moving, items, panelled, main), t.look.cabin, modifier)
    val left = k.config.driverSide == Side.Left
    if (form == FormFactor.Portrait) return Column(modifier.fillMaxSize().padding(gap), Arrangement.spacedBy(gap)) {
        Box(Modifier.weight(1f).fillMaxWidth()) {
            if (space == Space.Map) Box(Modifier.fillMaxSize().tileBody(t, live = true).clip(t.shape)) { MapSpace(k, map, form, 0.dp, 0.dp, moving) } else main(Modifier.fillMaxSize())
        }
        if (panelled) LowPanel(k, space, left, Modifier.fillMaxWidth().height(236.dp))
        AnyRail(items, false, Modifier.fillMaxWidth().height(100.dp))
    }
    BoxWithConstraints(modifier.fillMaxSize()) {
        val ultra = form == FormFactor.UltraWide
        val bottomRail = k.config.dockPlace == DockPlace.Bottom && maxHeight > 560.dp
        val railWidth = if (maxHeight > 560.dp) 108.dp else 88.dp
        val panel = if (ultra) (maxWidth * 0.24f).coerceIn(264.dp, 440.dp) else (maxWidth * 0.30f).coerceIn(226.dp, 400.dp)
        val companion = if (ultra && panelled) (maxWidth * 0.26f).coerceIn(280.dp, 480.dp) else 0.dp
        val railNearDriver = k.config.dockPlace != DockPlace.PassengerSide
        if (space == Space.Map) {
            val railCover = if (bottomRail) 0.dp else railWidth + gap
            val near = gap + panel + if (railNearDriver) railCover else 0.dp
            val far = (if (railNearDriver) 0.dp else railCover) + if (companion > 0.dp) companion + gap else 0.dp
            Box(Modifier.fillMaxSize().padding(bottom = if (bottomRail) 100.dp + gap else 0.dp)) { MapSpace(k, map, form, if (left) near else far, if (left) far else near, moving) }
        }
        Column(Modifier.fillMaxSize().padding(gap), Arrangement.spacedBy(gap)) {
            Row(Modifier.weight(1f).fillMaxWidth(), Arrangement.spacedBy(gap)) {
                val parts = buildList<@Composable () -> Unit> {
                    if (railNearDriver && !bottomRail) add { AnyRail(items, true, Modifier.width(railWidth).fillMaxHeight()) }
                    if (panelled) add { TallPanel(k, space, Modifier.width(panel).fillMaxHeight()) }
                    add { main(Modifier.weight(1f).fillMaxHeight()) }
                    if (companion > 0.dp) add { Companion(k, space, moving, Modifier.width(companion).fillMaxHeight()) }
                    if (!railNearDriver && !bottomRail) add { AnyRail(items, true, Modifier.width(railWidth).fillMaxHeight()) }
                }
                (if (left) parts else parts.asReversed()).forEach { it() }
            }
            if (bottomRail) AnyRail(items, false, Modifier.fillMaxWidth().height(100.dp))
        }
    }
}

/** Without a [space] it is the engine page that is open. */
internal fun railItems(k: Cockpit, space: Space?, actions: HomeActions): List<RailItem> = buildList {
    Space.entries.forEach { s -> add(RailItem(s.icon(), s.title, s == space, s == Space.Phone && s != space && k.messages().isNotEmpty(), home = size) { k.show(s) }) }
    if (k.hasEngine) add(RailItem(Icon.Engine, "Car", space == null, badge = k.health().let { !it.demo && (it.warning || !it.codes.isNullOrEmpty()) }, spare = true, home = size) { k.openEngine() })
    add(RailItem(Icon.Mic, "Talk", home = size) { k.talk() })
    add(RailItem(Icon.Settings, "Settings", badge = k.updateReady, home = size, onClick = actions::openSettings))
}.inOrder(k.config.barOrder)

@Composable
private fun AnyRail(items: List<RailItem>, vertical: Boolean, modifier: Modifier, live: Boolean = true, lead: (@Composable () -> Unit)? = null) =
    if (LocalHelm.current.look.pick != PickStyle.Fill) ThemedRail(items, vertical, modifier, live, if (vertical) null else lead) else ClassicRail(items, vertical, modifier, live)

@Composable
private fun ClassicRail(all: List<RailItem>, vertical: Boolean, modifier: Modifier, live: Boolean) = BoxWithConstraints(modifier.tileBody(LocalHelm.current).padding(horizontal = if (vertical) 6.dp else 8.dp, vertical = if (vertical) 0.dp else 6.dp)) {
    val t = LocalHelm.current
    val c = t.colors
    val items = all.fitting(if (vertical) maxHeight else maxWidth)
    val count = items.size
    val named = if (vertical) maxHeight / count >= 96.dp && maxWidth >= 88.dp else maxWidth / count >= 96.dp && maxHeight >= 78.dp
    @Composable fun Item(icon: Icon, title: String, on: Boolean, badge: Boolean, m: Modifier, tint: Color = c.text, onClick: () -> Unit) = Box(m.tap(title, onClick = onClick).semantics { selected = on; contentDescription = Words.tr(title) }, Alignment.Center) {
        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(5.dp)) {
            Box(Modifier.size(if (named) 70.dp else 64.dp, if (named) 50.dp else 60.dp).background(if (on) c.primary else Color.Transparent, t.smallShape), Alignment.Center) {
                HelmIcon(icon, if (on) c.onPrimary else tint, 36.dp)
                if (badge) Box(Modifier.align(Alignment.TopEnd).padding(4.dp).size(14.dp).background(c.danger, CircleShape))
            }
            if (named) HText(title, t.body(18.sp, if (on) c.text else c.muted))
        }
    }
    Keys(all, items, vertical, 0.dp, live, Modifier.fillMaxSize()) { it, m -> Item(it.icon, it.title, it.on, it.badge, m, if (it.icon == Icon.Mic) c.primary else c.text, it.onClick) }
}

/** [rests]: before the first GPS fix the instrument stays where it is, with nothing on it, because the cabin is built around it. */
@Composable
internal fun PanelSpeed(k: Cockpit, modifier: Modifier, rests: Boolean = false) {
    val allowed by remember(k) { derivedStateOf { k.drive().hasPermission } }
    val early by remember(k) { derivedStateOf { k.drive().beforeDrive } }
    Box(modifier) {
        if (!allowed) Ask(Icon.Gauge, "Speed comes from GPS", "Allow", k::grantLocation)
        else if (early && !rests) SpeedLater(Modifier.fillMaxSize())
        else SpeedWithLimit(k, resting = early)
    }
}

@Composable
internal fun time(k: Cockpit): Pair<String, String> {
    val at = java.util.Date(k.minute())
    val l = Words.locale
    return java.text.SimpleDateFormat(if (k.config.clock24h) "HH:mm" else "h:mm", l).format(at) to java.text.SimpleDateFormat("EEE d MMM", l).format(at)
}

@Composable
internal fun TimeAndWeather(k: Cockpit, size: Int, modifier: Modifier) {
    val t = LocalHelm.current
    val (clock, date) = time(k)
    val w = k.weather()
    Row(modifier, Arrangement.SpaceBetween, Alignment.CenterVertically) {
        Column(verticalArrangement = Arrangement.spacedBy(5.dp)) { BigFigures(clock, size * (if (t.clock.figures == Figures.Type) 1f else 0.94f), t.clock.figures); Label(date) }
        if (w != null && k.config.weatherEnabled) Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(3.dp)) {
            HelmIcon(w.sky.icon(w.isDay), t.colors.primary, (size * 0.72f).dp, description = w.sky.label)
            HText(k.config.temp(w.tempC), t.body(22.sp))
        }
    }
}

/** The panel before a drive. There is no speed yet, so time and weather get the room instead of an empty dial. */
@Composable
private fun BigClock(k: Cockpit, modifier: Modifier) = BoxWithConstraints(modifier) {
    val t = LocalHelm.current
    val (clock, date) = time(k)
    val w = k.weather()?.takeIf { k.config.weatherEnabled }
    val tall = maxHeight > 230.dp
    val wide = maxWidth.value
    val size = min(maxWidth / 3.1f, maxHeight * 0.30f).coerceIn(44.dp, 124.dp)
    Column(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally) {
        Column(Modifier.weight(1f), Arrangement.Center, Alignment.CenterHorizontally) {
            BigFigures(clock, if (t.clock.figures == Figures.Type) size.value else minOf(size.value, wide / t.clock.figures.width(clock) * 0.94f), t.clock.figures)
            Spacer(Modifier.height(size * 0.10f))
            HText(date, t.body(22.sp, t.colors.muted))
            if (w != null && tall) Row(Modifier.padding(top = size * 0.30f), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
                HelmIcon(w.sky.icon(w.isDay), t.colors.primary, 38.dp)
                HText(k.config.temp(w.tempC), t.title(28.sp))
                HText(w.sky.label, t.body(20.sp, t.colors.muted), Modifier.weight(1f, fill = false))
            }
        }
        Row(Modifier.padding(top = 8.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
            HelmIcon(Icon.Gauge, t.colors.muted, 28.dp)
            HText("Speed shows here when you drive", t.body(18.sp, t.colors.muted), Modifier.weight(1f, fill = false), maxLines = 2)
        }
    }
}

@Composable
private fun TallPanel(k: Cockpit, space: Space, modifier: Modifier) = BoxWithConstraints(modifier.tileBody(LocalHelm.current)) {
    val t = LocalHelm.current
    val roomy = maxHeight > 560.dp
    val pad = if (roomy) 22.dp else 14.dp
    Column(Modifier.fillMaxSize()) {
        val early by remember(k) { derivedStateOf { k.drive().beforeDrive } }
        if (early) BigClock(k, Modifier.weight(1f).fillMaxWidth().padding(pad))
        else {
            TimeAndWeather(k, if (roomy) 54 else 38, Modifier.fillMaxWidth().padding(start = pad, end = pad, top = pad))
            PanelSpeed(k, Modifier.weight(1f).fillMaxWidth().padding(horizontal = pad, vertical = if (roomy) 14.dp else 6.dp))
        }
        // A quieter shelf at the foot of the same panel, instead of yet another box.
        Box(Modifier.fillMaxWidth().padding(8.dp).shelf().padding(if (roomy) 14.dp else 8.dp)) { Shelf(k, space, roomy, this@BoxWithConstraints.maxWidth >= 260.dp) }
    }
}

/** What the driver left behind: music while on the map, the next turn everywhere else. */
@Composable
internal fun Shelf(k: Cockpit, space: Space, tall: Boolean, wide: Boolean = true) {
    val t = LocalHelm.current
    val going = k.trek() as? Trek.Going
    if (space != Space.Map && going != null) return Box(Modifier.fillMaxWidth().tap("Open the map") { k.show(Space.Map) }) { TurnLine(k, going, 76.dp) }
    if (space == Space.Music) return Row(Modifier.fillMaxWidth().height(Touch).tap("Where to?") { k.desk.open(); k.show(Space.Map) }.padding(horizontal = 10.dp), Arrangement.spacedBy(14.dp), Alignment.CenterVertically) {
        HelmIcon(Icon.Search, t.colors.primary, 30.dp); HText("Where to?", t.title(24.sp))
    }
    val now = k.now()
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(4.dp), Alignment.CenterVertically) {
            Row(Modifier.weight(1f).heightIn(min = Touch).tap("Open music") { k.show(Space.Music) }, Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
                // On the narrowest panels the name of the song matters more than its cover.
                if (tall || wide) AlbumArt(now, if (tall) 72.dp else 52.dp)
                Column(Modifier.weight(1f)) { Plain(now.title.ifBlank { Words.tr("Music") }, t.body(if (tall) 22.sp else 19.sp)); PlainLabel(now.artist.ifBlank { Words.tr(NOTHING_ON) }) }
            }
            if (!tall) IconButton(if (now.playing) Icon.Pause else Icon.Play, if (now.playing) "Pause" else "Play", onClick = k::mediaPlayPause)
        }
        if (tall) {
            if (now.durationMs > 0) {
                val tick = rememberTick(now)
                val c = t.colors
                if (t.look.bar != BarStyle.Round) Spacer(Modifier.fillMaxWidth().height(12.dp).drawBehind { level(t, now.progress(tick), 6.dp.toPx(), false) })
                else Spacer(Modifier.fillMaxWidth().height(5.dp).drawBehind {
                    val y = size.height / 2
                    drawLine(c.text.copy(alpha = 0.18f), Offset(y, y), Offset(size.width - y, y), size.height, StrokeCap.Round)
                    drawLine(c.primary, Offset(y, y), Offset(y + (size.width - 2 * y) * now.progress(tick), y), size.height, StrokeCap.Round)
                })
            }
            Transport(k, now, 80.dp, Touch, Modifier.fillMaxWidth())
        }
    }
}

@Composable
internal fun LowPanel(k: Cockpit, space: Space, left: Boolean, modifier: Modifier, rests: Boolean = false) = Row(modifier.tileBody(LocalHelm.current).padding(12.dp), Arrangement.spacedBy(16.dp), Alignment.CenterVertically) {
    val speed: @Composable () -> Unit = { PanelSpeed(k, Modifier.weight(0.40f).fillMaxHeight(), rests) }
    val rest: @Composable () -> Unit = {
        Column(Modifier.weight(0.60f).fillMaxHeight(), Arrangement.SpaceBetween) {
            TimeAndWeather(k, 50, Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp))
            Box(Modifier.fillMaxWidth().shelf().padding(10.dp)) { Shelf(k, space, false) }
        }
    }
    if (left) { speed(); rest() } else { rest(); speed() }
}

/** Very wide screens have room for a second job. */
@Composable
internal fun Companion(k: Cockpit, space: Space, moving: Boolean, modifier: Modifier) {
    val t = LocalHelm.current
    if (space == Space.Map) return MusicSpace(k, modifier)
    val map = rememberMapState(k)
    Box(modifier.tileBody(t, live = true).clip(t.shape)) {
        LiveMap(k, map, Offset(0.5f, 0.68f), interactive = false)
        FollowCar(k, map, 48f)
        Box(Modifier.fillMaxSize().tap("Open the map", t.shape) { k.show(Space.Map) })
    }
}
