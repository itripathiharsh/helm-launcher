package com.helm.launcher.ui

import com.helm.launcher.data.Words
import android.appwidget.AppWidgetHostView
import android.appwidget.AppWidgetProviderInfo

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.exclude
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.ui.graphics.asAndroidBitmap
import com.helm.launcher.AppGraph
import com.helm.launcher.data.CarBook
import com.helm.launcher.data.Fill
import com.helm.launcher.system.Reach
import com.helm.launcher.talk.Assistant
import com.helm.launcher.talk.Butler
import com.helm.launcher.data.Person
import com.helm.launcher.data.Motion
import com.helm.launcher.data.Space
import com.helm.launcher.map.LatLng
import com.helm.launcher.map.Search
import com.helm.launcher.map.Trek
import com.helm.launcher.system.Call
import com.helm.launcher.system.Comms
import com.helm.launcher.system.Message
import com.helm.launcher.data.FormFactor
import com.helm.launcher.data.GridEngine
import com.helm.launcher.data.HelmConfig
import com.helm.launcher.data.LayoutPreset
import com.helm.launcher.data.Page
import com.helm.launcher.data.PaperKind
import com.helm.launcher.data.Place
import com.helm.launcher.data.ThemeMode
import com.helm.launcher.data.WidgetType
import com.helm.launcher.data.pagesFor
import com.helm.launcher.system.AppInfo
import com.helm.launcher.system.DriveState
import com.helm.launcher.system.HeadUnit
import com.helm.launcher.system.Health
import com.helm.launcher.system.Navigate
import com.helm.launcher.system.NextTurn
import com.helm.launcher.system.NextTurnReader
import com.helm.launcher.system.NoticeKind
import com.helm.launcher.system.NowPlaying
import com.helm.launcher.system.Road
import com.helm.launcher.system.Song
import com.helm.launcher.system.Sun
import com.helm.launcher.system.Trip
import com.helm.launcher.system.Weather
import com.helm.launcher.theme.Backdrop
import com.helm.launcher.theme.CarSigns
import com.helm.launcher.theme.LocalHelm
import com.helm.launcher.theme.Themes
import com.helm.launcher.talk.MicHelp
import com.helm.launcher.talk.MicTrouble
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import java.util.TimeZone

/** Things only an Activity can do. */
interface Host {
    fun access(): Access
    fun requestHome()
    fun requestLocation()
    fun requestMedia()
    fun requestBrightness()
    fun requestOnTop()
    val curtain: com.helm.launcher.Curtain?
    fun pickWallpaper()
    fun exportBackup()
    fun importBackup()
    fun openAndroidSettings()
    fun systemWidgets(): List<AppWidgetProviderInfo>
    fun addSystemWidget(info: AppWidgetProviderInfo, onReady: (Int) -> Unit)
    fun widgetView(id: Int): AppWidgetHostView?
    fun forgetWidget(id: Int)
    fun dimWindow(level: Float)
    /** Android's own clock and icons sit on Dashscape's background, so they need the opposite shade. */
    fun barsOver(light: Boolean) {}
    /** Voice typing in a window of its own. [onNone] when no app on this unit has one. */
    fun listen(onNone: () -> Unit, onText: (String) -> Unit)
    /** Runs [then] once the microphone may be used. */
    fun withMic(refused: (() -> Unit)? = null, then: () -> Unit) {}
    fun allowCalls(then: () -> Unit) {}
    fun withBluetooth(then: () -> Unit) {}
    fun openBluetooth() {}
    /** Counts the pictures Android draws for Dashscape. */
    val frames: com.helm.launcher.system.Frames? get() = null
}

private class LiveCockpit(
    private val graph: AppGraph, private val host: Host, private val cfg: State<HelmConfig>, driveState: State<DriveState>, tripState: State<Trip>,
    nowState: State<NowPlaying>, weatherState: State<Weather?>, turnState: State<NextTurn?>, minuteState: State<Long>, volumeState: State<Float>,
    brightnessState: State<Float>, private val dockState: State<List<AppInfo>>, private val nightState: State<Boolean>, private val trekState: State<Trek>, private val trackState: State<com.helm.launcher.map.Track?>, private val callState: State<Call?>, private val messageState: State<List<Message>>, private val songState: State<List<Song>>, private val updateState: State<com.helm.launcher.system.Update?>, private val roadState: State<Road>, private val healthState: State<Health>,
    override val desk: MapDesk, private val onShow: (Space) -> Unit, private val onOpen: (Popup) -> Unit, private val onSettings: (SettingsPage?) -> Unit, private val onEngine: () -> Unit, private val onSound: () -> Unit,
) : Cockpit {
    lateinit var assistant: Assistant
    /** The screen's own copies stand still while another app is in front, and the voice works there too. */
    private fun <T> live(shown: State<T>, now: kotlinx.coroutines.flow.StateFlow<T>): T = if (graph.away) now.value else shown.value
    override val config get() = live(cfg, graph.store.config)
    override val drive = { live(driveState, graph.drive.state) }
    override val trip = { live(tripState, graph.drive.trip) }
    override val now = { live(nowState, graph.media.now) }
    override val weather = { live(weatherState, graph.weather.weather) }
    override val nextTurn = { live(turnState, graph.nextTurn) }
    override val minute = { minuteState.value }
    override val volume = { live(volumeState, graph.controls.volume) }
    override val brightness = { live(brightnessState, graph.controls.brightness) }
    override val dockApps get() = dockState.value
    override val night get() = nightState.value
    override val animate get() = !cfg.value.reduceMotion

    override val trek = { live(trekState, graph.nav.trek) }
    override val call = { live(callState, graph.comms.call) }
    override val messages = { live(messageState, graph.comms.messages) }
    override val tiles get() = graph.tiles
    override val musicApps: List<AppInfo> get() = graph.apps.apps.value.filter { it.pkg in com.helm.launcher.system.AppsRepo.music }
    private val here get() = drive().let { d -> if (d.lat != null && d.lon != null) LatLng(d.lat, d.lon) else null }

    override fun show(space: Space) = onShow(space)
    override fun plan(place: Place) = plan(place, false)
    private fun plan(place: Place, start: Boolean) {
        onShow(Space.Map)
        graph.store.update { c -> if (c.places.any { it.isSet && it.query == place.query && it.lat == place.lat && it.lon == place.lon } || place.savedAt > 0) c else c.copy(recent = (listOf(place) + c.recent.filter { it.name != place.name }).take(8)) }
        graph.nav.plan(place, start = start)
    }
    override fun startTrek() = graph.nav.go()
    override fun retryTrek() = graph.nav.again()
    override fun pickRoute(route: com.helm.launcher.map.Route) = graph.nav.pick(route)
    override fun addStop(place: Place) { onShow(Space.Map); graph.nav.addStop(place) }
    override fun clearStops() = graph.nav.clearStops()
    override fun avoidTolls(on: Boolean) { graph.store.update { it.copy(avoidTolls = on) }; graph.nav.again() }
    override val road = { roadState.value }
    override val health = { live(healthState, graph.health) }
    override val hasEngine get() = graph.sister.sister.value != com.helm.launcher.system.Sister.None || config.adapter != null
    override fun openEngine() = onEngine()
    override fun openSoundDna() = onSound()
    override fun orderBar(names: List<String>) = graph.store.update { it.copy(barOrder = names) }
    override val updateReady get() = updateState.value != null
    override fun stopTrek() = graph.nav.stop()
    override fun handOff(place: Place) { graph.nav.stop(); graph.outside.open(place, nav) }
    override fun setVoice(on: Boolean) { graph.store.update { it.copy(voice = on) }; if (!on) graph.voice.hush() }
    override suspend fun search(text: String) = Search.find(text, here)
    override suspend fun around(tag: String) = here?.let { Search.nearby(tag, it) }
    override fun listen(onText: (String) -> Unit) = host.listen({ micTrouble(MicHelp.why(graph.app)) }, onText)
    /** Says why, and what helps. Nobody sets up an app at the wheel, so on the road it is only a word. */
    fun micTrouble(why: MicTrouble) { if (config.simplifyWhileMoving && (drive().speedMps ?: 0f) > 2f) graph.apps.toast("The microphone needs setting up first. Tap it again when you have parked.") else onOpen(Popup.Mic(why)) }
    override fun useSource(pkg: String) { graph.media.use(pkg) }
    override fun playItem(id: Long) = graph.media.playItem(id)
    override val songs = { live(songState, graph.plays.songs) }
    override fun playSong(song: Song) = graph.media.start(song, host.curtain) { silent(song) }
    private fun silent(song: Song) = graph.apps.toast("${appOf(song.pkg)?.label ?: "The player"} didn't start ${song.title}")
    override fun forgetSong(song: Song) = graph.plays.forget(song)
    override suspend fun cover(song: Song) = graph.plays.cover(song)
    override fun extra(id: String) = graph.media.extra(id)
    override fun seek(fraction: Float) = graph.media.seekTo(fraction)
    override fun answer() { graph.comms.answer() }
    override fun hangUp() { graph.comms.hangUp() }
    override fun dial(number: String) { if (!Comms.dial(graph.apps, number)) graph.apps.toast("This unit has no phone app") }
    override fun editPeople() = onOpen(Popup.People)
    override fun ring(number: String) { if (!config.callNow || !com.helm.launcher.system.Comms.ring(graph.apps, number)) dial(number) }

    override fun talk(place: Boolean) {
        if (!assistant.available()) return listen { assistant.act(listOf(it), place) }
        host.withMic({ micTrouble(MicTrouble.Blocked) }) { assistant.listen(place) }
    }
    override fun sos() = onOpen(Popup.Sos)
    override fun shareArrival() { reaching()?.let { (time, where) -> onOpen(Popup.Share(Reach.arriving(where, time))) } }
    override fun share(text: String) { Reach.share(graph.apps, text) }
    override fun write(person: Person, text: String) { if (!Reach.write(graph.app, graph.apps, person, text)) graph.apps.toast("This unit has no app to send that with") }
    override fun pinSong(song: Song, on: Boolean) = graph.plays.pin(song, on)
    override fun pinCurrent(): Boolean { val s = graph.media.current() ?: return false; graph.plays.pin(s, true, now().art?.asAndroidBitmap()); return true }
    override fun playWords(words: String, pkg: String?): Boolean {
        val app = pkg ?: playerInUse ?: player ?: return false
        graph.media.search(words, app, host.curtain) { graph.apps.toast("Tap the song in ${appOf(app)?.label ?: "the player"} to play it") }
        return true
    }
    override val playerInUse get() = now().let { n -> n.pkg?.takeIf { !n.resting && it in com.helm.launcher.system.AppsRepo.music } }
    override fun pauseMusic() = graph.media.pause()
    override fun resumeMusic() = graph.media.play(host.curtain, ::silent)
    override fun toggleMute() = graph.controls.toggleMute()
    override val allApps: List<AppInfo> get() = graph.apps.apps.value
    override fun trips() = graph.trips.all()
    override fun logFuel(f: Fill) = graph.store.update { it.copy(fills = (it.fills + f).takeLast(300)) }
    override fun unlogFuel(f: Fill) = graph.store.update { it.copy(fills = it.fills - f) }
    override fun openSettings(page: SettingsPage?) = onSettings(page)
    override fun useDriver(i: Int) { graph.store.update { it.handTo(i) }; graph.apps.toast("Hello ${config.drivers.getOrNull(config.driver)?.name.orEmpty()}") }
    override fun pickDriver() = onOpen(Popup.Who)
    override fun editDrivers() = onOpen(Popup.Drivers)
    override fun reply(m: Message, text: String) { if (graph.comms.reply(m, text)) { graph.apps.toast("Sent to ${m.from}"); graph.comms.forget(m.key) } else graph.apps.toast("${m.app} didn't accept the reply") }
    override fun readAloud(m: Message) = graph.voice.say(if (Words.hindi) "${m.from} का संदेश: ${m.text}" else "${m.from} says: ${m.text}", "${m.from} says: ${m.text}")
    override fun forget(m: Message) = graph.comms.forget(m.key)
    override fun appOf(pkg: String) = graph.apps.apps.value.firstOrNull { it.pkg == pkg }

    private val player get() = config.musicApp?.let { graph.apps.find(it)?.pkg } ?: graph.apps.firstInstalled(com.helm.launcher.system.AppsRepo.music)?.pkg
    private val nav get() = config.navApp?.let { graph.apps.find(it)?.pkg }

    override fun mediaPlayPause() = graph.media.playPause(host.curtain, ::silent)
    override fun mediaNext() = graph.media.next()
    override fun mediaPrevious() = graph.media.previous()
    override fun openPlayer() { if (!graph.media.openPlayer(player)) graph.apps.toast("Choose a music app in Settings, Apps") }
    override fun grantMedia() = host.requestMedia()
    override fun grantLocation() = host.requestLocation()
    override fun enableWeather() = graph.store.update { it.copy(weatherEnabled = true) }
    // Dashscape guides by itself unless the driver chose another app in Settings.
    override fun navigate(place: Place) = lead(place, false)
    override fun goNow(place: Place) = lead(place, true)
    override val outsideDest get() = graph.outside.dest
    override val track get() = trackState.value
    override suspend fun warmSearch() = kotlinx.coroutines.coroutineScope { launch { Search.warm() }; if (nav == null || config.stayOnTop) launch { com.helm.launcher.map.Router.warm() }; Unit }
    override fun stopOutside() = graph.nextTurn.value?.stop?.let { runCatching { it.send() }.isSuccess } ?: false
    private fun lead(place: Place, start: Boolean) {
        val other = nav ?: return plan(place, start)
        // Without notification access the turns can't reach Dashscape, so there would be nothing to stay for.
        if (!config.stayOnTop || !graph.media.hasAccess()) return graph.outside.open(place, other)
        desk.close(); onShow(Space.Map)
        graph.outside.start(place, other, host.curtain)
    }
    override fun nearby(what: String) { desk.open(what); onShow(Space.Map) }
    override fun openNavigation() {
        val pkg = graph.nextTurn.value?.pkg ?: nav
        if (pkg == null || !graph.apps.launchPackage(pkg)) { desk.open(); onShow(Space.Map) }
    }
    override fun editPlaces() = onOpen(Popup.Places)
    override fun launch(app: AppInfo) { graph.apps.launch(app.key) }
    override fun appByKey(key: String) = graph.apps.find(key)
    override fun setVolume(f: Float) = graph.controls.setVolume(f)
    override fun setBrightness(f: Float) {
        graph.controls.setBrightness(f)
        if (!graph.controls.canSetSystemBrightness()) host.dimWindow(graph.controls.brightness.value)
    }
    override fun setThemeMode(mode: ThemeMode) = graph.store.update { it.copy(themeMode = mode) }
    override fun resetTrip() = graph.drive.resetTrip()
    override fun parkHere() {
        val d = graph.drive.state.value
        // Only a live fix counts: the remembered position may be from another day.
        if (d.speedMps == null || d.lat == null || d.lon == null) return graph.apps.toast("This needs GPS, which has no signal here. Try near a window or outside.")
        graph.store.update { it.copy(parked = Place("Parked car", lat = d.lat, lon = d.lon, savedAt = System.currentTimeMillis())) }
    }
    override fun clearParked() = graph.store.update { it.copy(parked = null) }
    override fun widgetView(id: Int) = host.widgetView(id)
    override fun cachedIcon(key: String): ImageBitmap? = graph.apps.cachedIcon(key)
    override suspend fun icon(key: String, px: Int): ImageBitmap? = graph.apps.icon(key, px)
}

private enum class Screen { Home, Settings, Setup, Engine, Sound }

private sealed interface Popup {
    data class AppMenu(val key: String) : Popup
    data object AddWidget : Popup
    data object SystemWidgets : Popup
    data object Places : Popup
    data object People : Popup
    data object Sos : Popup
    data class Share(val text: String) : Popup
    data object Who : Popup
    data object Drivers : Popup
    data object Fuel : Popup
    data object Odometer : Popup
    data class Paper(val kind: PaperKind) : Popup
    data object Tag : Popup
    data object Adapters : Popup
    data object Readout : Popup
    data class Wake(val again: Boolean = false) : Popup
    /** [teach] goes straight to learning the driver's voice. */
    data class CallIt(val teach: Boolean = false) : Popup
    data class Mic(val why: MicTrouble) : Popup
    data object Update : Popup
    data object Slow : Popup
    data class Speed(val result: com.helm.launcher.system.SpeedResult) : Popup
    data class PickApp(val title: String, val only: List<AppInfo>?, val none: String?, val chosen: (HelmConfig) -> Set<String>, val multi: Boolean, val onPick: (String?) -> Unit) : Popup
}

@Composable
fun HelmRoot(graph: AppGraph, host: Host, homePressed: SharedFlow<Unit>, talkPressed: SharedFlow<Unit>) {
    val configState = graph.store.config.collectAsStateWithLifecycle()
    val config by configState
    val drive = graph.drive.state.collectAsStateWithLifecycle()
    val trip = graph.drive.trip.collectAsStateWithLifecycle()
    val now = graph.media.now.collectAsStateWithLifecycle()
    val weather = graph.weather.weather.collectAsStateWithLifecycle()
    val turn = graph.nextTurn.collectAsStateWithLifecycle()
    val volume = graph.controls.volume.collectAsStateWithLifecycle()
    val brightness = graph.controls.brightness.collectAsStateWithLifecycle()
    val trek = graph.nav.trek.collectAsStateWithLifecycle()
    val track = graph.trail.track.collectAsStateWithLifecycle()
    val call = graph.comms.call.collectAsStateWithLifecycle()
    val messages = graph.comms.messages.collectAsStateWithLifecycle()
    val songs = graph.plays.songs.collectAsStateWithLifecycle()
    val coming = graph.media.coming.collectAsStateWithLifecycle()
    val leading = graph.outside.coming.collectAsStateWithLifecycle()
    val opening = graph.media.opening.collectAsStateWithLifecycle()
    val drives by graph.trips.drives.collectAsStateWithLifecycle()
    val driving by graph.trips.driving.collectAsStateWithLifecycle()
    val headlights = graph.controls.headlights.collectAsStateWithLifecycle()
    val apps by graph.apps.apps.collectAsStateWithLifecycle()
    val canUndo by graph.store.canUndo.collectAsStateWithLifecycle()
    val update = graph.updates.found.collectAsStateWithLifecycle()
    val getting by graph.updates.getting.collectAsStateWithLifecycle()
    val news by graph.updates.news.collectAsStateWithLifecycle()
    val extra by graph.wakePack.state.collectAsStateWithLifecycle()
    val offline by graph.offline.state.collectAsStateWithLifecycle()
    val road = graph.roads.road.collectAsStateWithLifecycle()
    val health = graph.health.collectAsStateWithLifecycle()
    val sister by graph.sister.sister.collectAsStateWithLifecycle()
    val notice by graph.pilot.notice.collectAsStateWithLifecycle()
    val crash by graph.pilot.crash.collectAsStateWithLifecycle()
    val minute = rememberMinute()

    val dock = remember { derivedStateOf { val all = graph.apps.apps.value.associateBy { it.key }; apps.size; config.dock.mapNotNull(all::get) } }
    val night = remember {
        derivedStateOf {
            when (config.themeMode) {
                ThemeMode.Day -> false
                ThemeMode.Night -> true
                ThemeMode.Auto -> headlights.value ?: !Sun.isDay(drive.value.lat, drive.value.lon, minute.value)
            }
        }
    }
    val sun = remember {
        derivedStateOf {
            // Without a position, the time zone is close enough to paint a believable sky.
            val lon = drive.value.lon ?: (TimeZone.getDefault().rawOffset / 3_600_000.0 * 15.0)
            Sun.elevation(drive.value.lat ?: 25.0, lon, minute.value).toFloat()
        }
    }

    var screen by rememberSaveable { mutableStateOf(if (config.onboarded) Screen.Home else Screen.Setup) }
    var settingsPage by rememberSaveable { mutableStateOf(SettingsPage.Look) }
    var space by rememberSaveable { mutableStateOf(config.openOn) }
    val desk = remember { MapDesk() }
    var editing by rememberSaveable { mutableStateOf(false) }
    var popup by remember { mutableStateOf<Popup?>(null) }
    var moving by remember { mutableStateOf(false) }
    val locked = moving && config.simplifyWhileMoving

    // Asked by voice over another app, what is to be seen has to come to the front as well.
    fun front() { if (graph.away) com.helm.launcher.MainActivity.front(graph.app) }
    val cockpit = remember {
        LiveCockpit(graph, host, configState, drive, trip, now, weather, turn, minute, volume, brightness, dock, night, trek, track, call, messages, songs, update, road, health, desk, { space = it; screen = Screen.Home; front() }, { popup = it; front() }, { p -> p?.let { settingsPage = it }; screen = Screen.Settings; front() }, { screen = Screen.Engine; front() }, { screen = Screen.Sound; front() })
    }
    val assistant = remember { Assistant(graph.app, graph.scope, Butler(cockpit), graph.voice, graph.mic) { graph.store.config.value }.also { cockpit.assistant = it; it.blocked = { cockpit.micTrouble(MicTrouble.GoogleBlocked) } } }
    val talk by assistant.talk.collectAsStateWithLifecycle()
    LaunchedEffect(Unit) { talkPressed.collect { popup = null; cockpit.talk() } }
    val stage = remember { com.helm.launcher.Stage(assistant) { cockpit.talk() } }
    androidx.compose.runtime.DisposableEffect(stage) { graph.stage = stage; onDispose { if (graph.stage === stage) graph.stage = null } }
    // The microphone never stays open behind another app.
    androidx.lifecycle.compose.LifecycleEventEffect(androidx.lifecycle.Lifecycle.Event.ON_STOP) { if (talk?.listening == true) assistant.close() }
    LaunchedEffect(moving, config.service, config.onboarded) {
        if (moving || !config.onboarded) return@LaunchedEffect
        val due = CarBook.due(config.service, CarBook.odometer(config.odo, graph.trips.all())) ?: return@LaunchedEffect
        val now = System.currentTimeMillis()
        if (due.soon(now) && graph.trips.remindOnce(now)) { delay(4000); graph.apps.toast(if (due.km <= 0 || due.at < now) "The car's service is due" else "The car's service is due soon. See Settings, My car.") }
    }
    val map = rememberMapState(cockpit)
    LaunchedEffect(space) { if (space != Space.Map) desk.close() }

    LaunchedEffect(Unit) {
        snapshotFlow { drive.value.speedMps }.collectLatest { s ->
            when {
                s == null -> { delay(20_000); moving = false }
                s > 2f -> moving = true
                s < 0.8f -> moving = false
            }
        }
    }
    LaunchedEffect(locked) { if (locked) { editing = false; if (popup !is Popup.AppMenu && popup !is Popup.Sos && popup !is Popup.Share && popup !is Popup.Who) popup = null } }
    // Once parked, and once a day after that, for a unit that is never really switched off.
    LaunchedEffect(moving, config.onboarded, config.papers, config.tag, CarBook.startOfDay(minute.value)) {
        if (!moving && config.onboarded && (config.papers.isNotEmpty() || config.tag != null)) { delay(6000); graph.pilot.remind(System.currentTimeMillis()) }
    }

    // On the road, where the map moves, Dashscape looks now and then whether this unit keeps up. Three good answers are enough for one trip.
    var crawls by remember { mutableStateOf(false) }
    LaunchedEffect(moving, config.motion, config.slowAsked, crawls) {
        val frames = host.frames
        if (!moving || config.motion == Motion.Off || config.slowAsked || crawls || frames == null) return@LaunchedEffect
        repeat(3) { delay(20_000); if (frames.measure(10_000).slow) { crawls = true; return@LaunchedEffect } }
    }
    /** The speed check: what is tried at the moment, or null. */
    var trying by remember { mutableStateOf<Motion?>(null) }

    // News waits until the car is parked and nothing else is going on, and comes one at a time. It goes away by itself when the car moves.
    val owner = androidx.lifecycle.compose.LocalLifecycleOwner.current
    LaunchedEffect(talk != null) { if (talk != null) graph.wakePack.talked = true }
    LaunchedEffect(extra.ready) { if (extra.ready && graph.wakePack.wanted) { graph.wakePack.wanted = false; host.withMic { graph.store.update { it.copy(wake = true) } } } }
    LaunchedEffect(moving, config.onboarded) {
        if (moving && (popup is Popup.Readout || popup is Popup.Wake || popup is Popup.CallIt || popup is Popup.Update || popup is Popup.Slow || popup is Popup.Speed)) popup = null
        if (moving || !config.onboarded) return@LaunchedEffect
        delay(10_000)
        while (true) {
            val quiet = screen == Screen.Home && popup == null && trying == null && !editing && !desk.searching && graph.pilot.notice.value == null && !graph.pilot.crash.value && call.value == null &&
                assistant.talk.value == null && trek.value is Trek.Idle && owner.lifecycle.currentState.isAtLeast(androidx.lifecycle.Lifecycle.State.RESUMED)
            if (quiet) {
                val now = System.currentTimeMillis()
                val pack = graph.wakePack
                popup = when {
                    crawls && config.motion != Motion.Off && !config.slowAsked -> { graph.store.update { it.copy(slowAsked = true) }; Popup.Slow }
                    update.value?.let { graph.updates.timely(it) && graph.updates.tell(it, now) } == true -> Popup.Update
                    // Switched on, but the extra isn't here: Dashscape came from a version that still had it inside, or the setup from a backup.
                    graph.store.config.value.wake && !pack.state.value.ready -> { graph.store.update { it.copy(wake = false) }; if (pack.fits) { pack.seen(); Popup.Wake(true) } else null }
                    pack.offerOnce() -> Popup.Wake()
                    graph.readout.offerOnce(now) -> Popup.Readout
                    else -> null
                }
                if (popup != null) return@LaunchedEffect
            }
            delay(20_000)
        }
    }
    LaunchedEffect(config.updateNews) { while (true) { graph.updates.tick(); delay(60_000) } }
    // Once the new Dashscape is here: straight on to Android's question if the driver is still looking, or a reminder when the car stands still.
    LaunchedEffect(getting.ready, moving) {
        if (!getting.ready || moving) return@LaunchedEffect
        while (graph.updates.due) {
            if (popup == Popup.Update && owner.lifecycle.currentState.isAtLeast(androidx.lifecycle.Lifecycle.State.RESUMED)) graph.updates.install()
            else if (popup == null && !editing && call.value == null && assistant.talk.value == null && trek.value is Trek.Idle && !graph.pilot.crash.value) { graph.updates.due = false; popup = Popup.Update }
            delay(2_000)
        }
    }
    LaunchedEffect(config.weatherEnabled, minute.value, drive.value.lat == null) {
        val d = drive.value
        if (config.weatherEnabled && d.lat != null && d.lon != null) graph.weather.refresh(d.lat, d.lon)
    }
    LaunchedEffect(apps.isEmpty()) {
        if (apps.isNotEmpty() && !config.onboarded && config.dock.isEmpty()) graph.store.update { it.copy(dock = graph.apps.suggestDock()) }
    }

    val screenDp = LocalConfiguration.current
    val base = LocalDensity.current
    // Big panels often report phone density, which would make every button tiny. Vendor font scaling is ignored on purpose.
    val auto = (minOf(screenDp.screenWidthDp, screenDp.screenHeightDp) / 720f).coerceIn(1f, 1.7f)
    val motion = trying ?: config.motion
    // The car in a theme shows what the real one does, as far as the unit tells.
    val signs by remember { derivedStateOf { CarSigns(headlights.value, health.value.let { it.warning && !it.demo }) } }
    val theme = remember(night.value, config.nightTheme, config.dayTheme, config.tweaks, motion == Motion.Off, signs) {
        Themes.byId(if (night.value) config.nightTheme else config.dayTheme).with(config.tweaks).let { if (motion == Motion.Off) it.plain() else it }
            .let { it.copy(look = it.look.copy(signs = signs)) }
    }

    androidx.compose.runtime.SideEffect { stage.theme = theme; stage.scale = auto * config.uiScale }

    CompositionLocalProvider(LocalDensity provides Density(base.density * auto * config.uiScale, 1f), LocalHelm provides theme, com.helm.launcher.theme.LocalMotion provides (motion == Motion.Full)) {
        BoxWithConstraints(Modifier.fillMaxSize()) {
            Backdrop(theme, config.tweaks.wallpaper, config.tweaks.wallpaperDim, sun.value, motion == Motion.Full)
            val form = FormFactor.of(maxWidth.value, maxHeight.value)
            val pages = config.pagesFor(form)
            val pager = rememberPagerState { pages.size }
            val scope = rememberCoroutineScope()

            suspend fun turnTo(page: Int) = if (config.motion == Motion.Off) pager.scrollToPage(page) else pager.animateScrollToPage(page)

            // Turns the map as fast as the unit can draw it, first with everything and then without.
            LaunchedEffect(trying != null) {
                val frames = host.frames
                if (trying == null || frames == null) { trying = null; return@LaunchedEffect }
                popup = null; editing = false; desk.close(); screen = Screen.Home; space = Space.Map
                val was = map.bearing; val followed = map.following
                map.following = false
                val turning = launch { while (true) withFrameNanos { map.bearing += 0.7f } }
                try {
                    val found = listOf(Motion.Full, Motion.Off).map { trying = it; delay(1500); frames.measure(3500) }
                    popup = Popup.Speed(com.helm.launcher.system.SpeedResult(found[0], found[1]))
                } finally { turning.cancel(); map.bearing = was; map.following = followed; trying = null }
            }
            LaunchedEffect(moving) { if (moving) trying = null }

            LaunchedEffect(Unit) {
                homePressed.collect {
                    popup = null; editing = false; trying = null
                    desk.close(); map.following = true
                    if (screen != Screen.Setup) { screen = Screen.Home; space = config.openOn }
                    turnTo(0)
                }
            }

            fun edit() {
                if (locked) graph.apps.toast("You can arrange widgets when parked")
                else if (!config.lockLayout) { screen = Screen.Home; space = Space.Board; editing = true }
                else graph.apps.toast("The layout is locked in Settings, Home screen")
            }

            val home = object : HomeActions {
                override fun openSettings() { screen = Screen.Settings }
                override fun startEditing() = edit()
                override fun stopEditing() { editing = false }
                override fun addWidget() { popup = Popup.AddWidget }
                override fun addPage() {
                    graph.store.updatePages(form) { it + Page() }
                    scope.launch { delay(50); turnTo(graph.store.pages(form).lastIndex) }
                }
                override fun removePage(index: Int) = graph.store.updatePages(form) { list -> list.filterIndexed { i, _ -> i != index }.ifEmpty { listOf(Page()) } }
                override fun undo() = graph.store.undo()
                override fun changePage(index: Int, change: (Page) -> Page?) = graph.store.updatePages(form) { list ->
                    val next = list.getOrNull(index)?.let(change) ?: return@updatePages list
                    list.toMutableList().also { it[index] = next }
                }
                override fun appMenu(app: AppInfo) { popup = Popup.AppMenu(app.key) }
            }

            fun addTile(type: WidgetType, app: String? = null, widgetId: Int? = null): Boolean {
                val page = pager.currentPage.coerceIn(0, pages.lastIndex)
                val next = GridEngine.add(graph.store.pages(form)[page], type, form, app, widgetId)
                if (next == null) { graph.apps.toast("This page is full. Add a new page or shrink something."); return false }
                home.changePage(page) { next }
                return true
            }

            val settings = object : SettingsActions {
                override fun change(f: (HelmConfig) -> HelmConfig) {
                    val before = graph.store.config.value
                    graph.store.update(f)
                    val after = graph.store.config.value
                    // Moving the driver across the car mirrors the layout too, so "my side" stays true.
                    if (before.driverSide != after.driverSide && after.layouts.isNotEmpty()) {
                        graph.store.update { c -> c.copy(layouts = c.layouts.mapValues { (f2, list) -> list.map { GridEngine.mirror(it, f2) } }) }
                        graph.store.clearUndo()
                    }
                }
                override fun applyPreset(p: LayoutPreset) {
                    graph.store.updatePages(form) { p.pages(form, graph.store.config.value.driverSide) }
                    if (screen == Screen.Settings) { screen = Screen.Home; space = Space.Board; graph.apps.toast("${p.title} is ready. To go back, press and hold the board, then Undo.") }
                }
                override fun editLayout() = edit()
                override fun pickWallpaper() = host.pickWallpaper()
                override fun requestHome() = host.requestHome()
                override fun requestLocation() = host.requestLocation()
                override fun requestMedia() = host.requestMedia()
                override fun requestBrightness() = host.requestBrightness()
                override fun requestOnTop() = host.requestOnTop()
                override fun requestMic() = host.withMic { }
                override fun talk() = cockpit.talk()
                override fun allowCalls(on: Boolean) { if (on) host.allowCalls { graph.store.update { it.copy(callNow = true) } } else graph.store.update { it.copy(callNow = false) } }
                override fun useDriver(i: Int) = cockpit.useDriver(i)
                override fun editDrivers() { popup = Popup.Drivers }
                override fun addFuel() { popup = Popup.Fuel }
                override fun setOdo() { popup = Popup.Odometer }
                override fun clearTrips() = graph.trips.clear()
                override fun wake(on: Boolean) { if (on) host.withMic { graph.store.update { it.copy(wake = true) } } else graph.store.update { it.copy(wake = false) } }
                override fun nameIt() { popup = Popup.CallIt() }
                override fun teachIt() { popup = Popup.CallIt(teach = true) }
                override fun editPaper(kind: PaperKind) { popup = Popup.Paper(kind) }
                override fun editTag() { popup = Popup.Tag }
                override fun checkSpeed() { if (!moving) trying = Motion.Full else graph.apps.toast("The speed check works when parked") }
                override fun pickAdapter() = host.withBluetooth { popup = Popup.Adapters }
                override fun tryCrash() = graph.pilot.tryCrash()
                override val hasReadout get() = apps.let { graph.readout.installed }
                override val hasEngine get() = cockpit.hasEngine
                override fun openEngine() = cockpit.openEngine()
                override fun openSoundDna() = cockpit.openSoundDna()
                override fun readout() { if (graph.readout.installed == true) graph.readout.open() else popup = Popup.Readout }
                override fun editPlaces() { popup = Popup.Places }
                override fun pickNavApp() {
                    val known = apps.filter { it.pkg in NextTurnReader.navApps }
                    popup = Popup.PickApp("Navigation app", known.ifEmpty { null }, "Dashscape's own map", { setOfNotNull(it.navApp) }, false) { k -> graph.store.update { it.copy(navApp = k) } }
                }
                override fun pickMusicApp() {
                    popup = Popup.PickApp("Music app", null, "Automatic", { setOfNotNull(it.musicApp) }, false) { k -> graph.store.update { it.copy(musicApp = k) } }
                }
                override fun pickAutoStart() {
                    popup = Popup.PickApp("Start with the car", null, null, { it.autoStart.toSet() }, true) { k ->
                        if (k != null) graph.store.update { it.copy(autoStart = if (k in it.autoStart) it.autoStart - k else (it.autoStart + k).takeLast(3)) }
                    }
                }
                override fun manageHidden() {
                    popup = Popup.PickApp("Tick apps to hide them", null, null, { it.hiddenApps }, true) { k ->
                        if (k != null) graph.store.update { it.copy(hiddenApps = if (k in it.hiddenApps) it.hiddenApps - k else it.hiddenApps + k) }
                    }
                }
                override fun openSound() { graph.apps.firstInstalled(HeadUnit.sound)?.let { graph.apps.launch(it.key) } ?: graph.apps.toast("No sound app found on this unit") }
                override fun openCarSettings() { graph.apps.firstInstalled(HeadUnit.carSettings)?.let { graph.apps.launch(it.key) } ?: host.openAndroidSettings() }
                override fun openAndroidSettings() = host.openAndroidSettings()
                override fun exportBackup() = host.exportBackup()
                override fun importBackup() = host.importBackup()
                override fun rerunSetup() { screen = Screen.Setup }
                override fun saveArea(km: Int) {
                    val d = drive.value
                    if (d.lat == null || d.lon == null) graph.apps.toast("Dashscape can't tell where you are yet. Go near a window or outside, then try again.") else graph.offline.save(d.lat, d.lon, km)
                }
                override fun stopArea() = graph.offline.cancel()
                override fun deleteArea() = graph.offline.delete()
                override val wakeExtra get() = extra.takeIf { graph.wakePack.fits }
                override fun getWake() { graph.wakePack.seen(); popup = Popup.Wake() }
                override val news get() = news
                override fun checkUpdate() = graph.updates.check(hand = true)
                override fun getUpdate() { popup = Popup.Update }
                override fun playWelcome() = graph.welcome.play()
            }
            val updating = object : UpdateActions {
                override fun get() = graph.updates.get()
                override fun install() = graph.updates.install()
                override fun stop() = graph.updates.stop()
                override fun browse() { update.value?.let { if (!graph.apps.start(android.content.Intent(android.content.Intent.ACTION_VIEW, android.net.Uri.parse(it.page)))) graph.apps.toast("This unit has no browser to download it with") } }
            }

            BackHandler(enabled = true) {
                when {
                    trying != null -> trying = null
                    popup != null -> popup = null
                    editing -> editing = false
                    screen == Screen.Settings || screen == Screen.Engine || screen == Screen.Sound -> screen = Screen.Home
                    desk.searching -> desk.close()
                    space == Space.Board && pager.currentPage != 0 -> scope.launch { turnTo(0) }
                    space != config.openOn -> space = config.openOn
                }
            }

            LaunchedEffect(theme.colors.isLight) { host.barsOver(theme.colors.isLight) }
            val inset = Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing)
            // The keyboard slides over the cockpit. Only the panel being typed in makes room for it.
            val still = Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing.exclude(WindowInsets.ime))
            val covered = screen != Screen.Home
            Box(still.graphicsLayer { alpha = if (covered) 0f else 1f }.then(if (covered) Modifier.clearAndSetSemantics { } else Modifier)) {
                CockpitScreen(cockpit, map, space, pages, form, pager, editing, canUndo > 0, locked, apps, home)
            }
            if (covered) Overlay(screen, motion == Motion.Full) {
                Box(inset) {
                    when (screen) {
                        Screen.Settings -> SettingsScreen(
                            settingsPage, { settingsPage = it }, config, form, night.value, locked, rememberAccess(host, minute.value), { k -> k?.let { graph.apps.find(it)?.label } }, settings, offline, update.value, graph.updates.installed,
                            remember(drives, driving) { graph.trips.all() }, health.value,
                        ) { screen = Screen.Home }
                        Screen.Setup -> SetupScreen(config, form, night.value, rememberAccess(host, minute.value), settings) {
                            graph.store.update { it.copy(onboarded = true) }; graph.store.flush(); screen = Screen.Home; space = graph.store.config.value.openOn
                        }
                        Screen.Engine -> WithBar(cockpit, form, home, moving) { EnginePage(health.value, sister, config, object : EngineActions {
                            override fun retry() = graph.sister.retry()
                            override fun readout() = settings.readout()
                            override fun getReadout() = graph.readout.get()
                            override fun pickAdapter() { if (locked) graph.apps.toast("Settings open when you stop") else settings.pickAdapter() }
                        }) { screen = Screen.Home } }
                        Screen.Sound -> WithBar(cockpit, form, home, moving, Space.Music) {
                            val sounds by graph.sound.state.collectAsStateWithLifecycle()
                            val facts = remember(apps) { com.helm.launcher.sound.UnitFacts.read(graph.apps.firstInstalled(HeadUnit.sound) != null) }
                            val playing by androidx.compose.runtime.produceState(false) { while (true) { value = com.helm.launcher.sound.UnitFacts.playing(graph.app); kotlinx.coroutines.delay(2000) } }
                            SoundPage(config.sound, sounds, facts, playing, locked, object : SoundActions {
                                override fun change(f: (com.helm.launcher.sound.SoundConfig) -> com.helm.launcher.sound.SoundConfig) = graph.store.update { it.copy(sound = f(it.sound)) }
                                override fun hear(s: com.helm.launcher.sound.SoundConfig) = graph.sound.hear(s)
                                override fun openOwn() = settings.openSound()
                            }) { screen = Screen.Home }
                        }
                        Screen.Home -> Unit
                    }
                }
            }
            Starting(cockpit, coming.value, leading.value, opening.value, host.curtain)
            road.value.cameraM?.let { CameraAhead(it, config.speedUnit, Modifier.align(Alignment.TopCenter).windowInsetsPadding(WindowInsets.safeDrawing).padding(16.dp)) }
            notice?.takeIf { call.value == null && popup == null && talk == null && screen != Screen.Setup }?.let { n ->
                val act = when (n.kind) { NoticeKind.Break -> "Places to eat nearby"; NoticeKind.Hot, NoticeKind.Battery, NoticeKind.Engine -> "Look at the engine"; else -> if (locked) null else "Open My car" }
                NoticeCard(n, act, Modifier.align(Alignment.BottomCenter).windowInsetsPadding(WindowInsets.safeDrawing).padding(16.dp), {
                    if (n.kind == NoticeKind.Break) cockpit.nearby("amenity:restaurant") else if (act == "Look at the engine") cockpit.openEngine() else cockpit.openSettings(SettingsPage.Car)
                }, graph.pilot::dismiss)
            }
            // Over everything else, because a ringing phone can't wait for the right screen.
            call.value?.takeIf { it.ringing || space != Space.Phone || covered }?.let { CallCard(cockpit, it, Modifier.align(androidx.compose.ui.Alignment.BottomCenter).windowInsetsPadding(WindowInsets.safeDrawing).padding(16.dp)) }
            popup?.let { if (it == Popup.Update) update.value?.let { u -> UpdateSheet(u, graph.updates.installed, getting, updating) { popup = null } } else Popups(it, graph, host, cockpit, config, apps, editing, ::addTile, { popup = it }) }
            talk?.let {
                BackHandler(onBack = assistant::close)
                Box(inset) { TalkCard(it, { assistant.level.value }, motion == Motion.Full, assistant::enough, { cockpit.talk() }, assistant::pick, assistant::close) }
            }
            trying?.let { SpeedCard(it, Modifier.align(Alignment.BottomCenter).windowInsetsPadding(WindowInsets.safeDrawing).padding(16.dp)) { trying = null } }
            // Above everything, even a call.
            if (crash) CrashCard(graph.pilot::crashOver) { graph.pilot.crashOver(); assistant.close(); popup = Popup.Sos }
        }
    }
}

/** Permission state can only change outside the app, so it is re-read whenever the user comes back. */
@Composable
private fun rememberAccess(host: Host, minute: Long): Access {
    val owner = androidx.lifecycle.compose.LocalLifecycleOwner.current
    val state by owner.lifecycle.currentStateFlow.collectAsStateWithLifecycle()
    return remember(state, minute) { host.access() }
}

@Composable
internal fun Overlay(which: Any, animate: Boolean, content: @Composable () -> Unit) {
    val p = remember(which) { Animatable(if (animate) 0f else 1f) }
    LaunchedEffect(which) { if (animate) p.animateTo(1f, tween(170)) }
    Box(Modifier.fillMaxSize().pointerInput(Unit) { detectTapGestures { } }.graphicsLayer { alpha = p.value; translationY = (1f - p.value) * 28.dp.toPx() }) {
        val c = LocalHelm.current.colors
        Spacer(Modifier.fillMaxSize().drawBehind { drawRect(c.bg.copy(alpha = 0.88f), Offset(0f, -40.dp.toPx()), Size(size.width, size.height + 80.dp.toPx())) })
        content()
    }
}

@Composable
private fun Popups(
    p: Popup, graph: AppGraph, host: Host, k: Cockpit, config: HelmConfig, apps: List<AppInfo>, editing: Boolean,
    addTile: (WidgetType, String?, Int?) -> Boolean, show: (Popup?) -> Unit,
) {
    val close = { show(null) }
    val t = LocalHelm.current
    when (p) {
        is Popup.AppMenu -> {
            val app = apps.firstOrNull { it.key == p.key }
            // Uninstalled while its menu was open.
            if (app == null) return LaunchedEffect(Unit) { close() }
            Sheet(app.label, close, plain = true) {
                val pinned = app.key in config.dock
                if (pinned) MenuRow(Icon.Close, "Unpin") { graph.store.update { it.copy(dock = it.dock - app.key) }; close() }
                else MenuRow(Icon.Star, "Pin to the top") {
                    if (config.dock.size >= 12) graph.apps.toast("Twelve apps are pinned already. Unpin one first.")
                    else graph.store.update { it.copy(dock = it.dock + app.key) }
                    close()
                }
                if (pinned && config.dock.first() != app.key) MenuRow(Icon.Load, "Move to the front") { graph.store.update { it.copy(dock = listOf(app.key) + (it.dock - app.key)) }; close() }
                MenuRow(Icon.Widgets, "Add as a button on the board") { if (addTile(WidgetType.App, app.key, null)) graph.apps.toast("Added to the board"); close() }
                val hidden = app.key in config.hiddenApps
                MenuRow(if (hidden) Icon.Show else Icon.Hide, if (hidden) "Show in the app list" else "Hide from the app list") {
                    graph.store.update { it.copy(hiddenApps = if (hidden) it.hiddenApps - app.key else it.hiddenApps + app.key) }; close()
                }
                MenuRow(Icon.Info, "App info") { graph.apps.details(app.pkg); close() }
                MenuRow(Icon.Trash, "Uninstall", danger = true) { graph.apps.uninstall(app.pkg); close() }
            }
        }
        Popup.AddWidget -> Sheet("Add a widget", close, wide = true) {
            WidgetType.entries.chunked(2).forEach { line ->
                Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(8.dp)) {
                    line.forEach { w ->
                        Row(
                            Modifier.weight(1f).heightIn(min = 84.dp).tap(w.title) {
                                when (w) {
                                    WidgetType.System -> show(Popup.SystemWidgets)
                                    WidgetType.App -> show(Popup.PickApp("Which app?", null, null, { emptySet() }, false) { k -> if (k != null) addTile(WidgetType.App, k, null) })
                                    else -> { addTile(w, null, null); close() }
                                }
                            }.padding(12.dp),
                            Arrangement.spacedBy(16.dp), Alignment.CenterVertically,
                        ) {
                            HelmIcon(w.icon(), t.colors.primary, 38.dp)
                            androidx.compose.foundation.layout.Column(Modifier.weight(1f)) { HText(w.title, t.body()); HText(w.blurb, t.label(), maxLines = 2) }
                        }
                    }
                    if (line.size == 1) Spacer(Modifier.weight(1f))
                }
            }
        }
        Popup.SystemWidgets -> {
            val context = androidx.compose.ui.platform.LocalContext.current
            val list = remember { host.systemWidgets() }
            Sheet("Android widgets", close, if (list.isEmpty()) "No installed app offers one" else "From the apps on this unit") {
                list.forEach { info -> MenuRow(Icon.Widgets, info.loadLabel(context.packageManager)) { host.addSystemWidget(info) { id -> if (!addTile(WidgetType.System, null, id)) host.forgetWidget(id) }; close() } }
            }
        }
        is Popup.PickApp -> Sheet(p.title, close, if (p.multi) "Tap to switch on or off" else null) {
            val chosen = p.chosen(config)
            if (p.none != null) PickRow(null, p.none, chosen.isEmpty(), graph) { p.onPick(null); close() }
            (p.only ?: apps).forEach { a -> PickRow(a, a.label, a.key in chosen, graph) { p.onPick(a.key); if (!p.multi) close() } }
        }
        Popup.Places -> PlacesSheet(graph, config, close)
        Popup.People -> PeopleSheet(graph, config, close)
        Popup.Sos -> SosSheet(graph.drive.state.collectAsStateWithLifecycle().value, Search::at, { k.dial("112") }, { k.share(it) }, close)
        is Popup.Share -> ShareSheet(k, p.text, close)
        Popup.Who -> WhoSheet(config, k::useDriver, { show(Popup.Drivers) }, close)
        Popup.Drivers -> DriversSheet(config, graph.store::update, { i -> graph.store.update { it.without(i) }; graph.plays.removeDriver(i) }, close)
        Popup.Fuel -> FuelSheet(k::logFuel, close)
        is Popup.Paper -> PaperSheet(p.kind, config.papers.firstOrNull { it.kind == p.kind }, { n -> graph.store.update { c -> c.copy(papers = c.papers.filter { it.kind != p.kind } + listOfNotNull(n)) } }, close)
        Popup.Tag -> TagSheet(config.tag, { n -> graph.store.update { it.copy(tag = n) } }, close)
        Popup.Adapters -> AdapterSheet(remember { graph.car.paired() }, config.adapter, { a -> graph.store.update { it.copy(adapter = a) } }, host::openBluetooth, close)
        is Popup.Mic -> MicSheet(p.why, close) { if (p.why == MicTrouble.Missing) MicHelp.get(graph.apps) else graph.apps.details(if (p.why == MicTrouble.Blocked) graph.app.packageName else MicHelp.GOOGLE) }
        Popup.Readout -> ReadoutSheet(graph.readout::get, close)
        Popup.Slow -> SlowSheet({ graph.store.update { it.moving(Motion.Off) } }, close)
        is Popup.Speed -> SpeedSheet(p.result, config.motion, LocalHelm.current.name, graph.updates.installed, { m -> graph.store.update { it.moving(m) } }, close)
        is Popup.Wake -> WakeSheet(graph.wakePack.state.collectAsStateWithLifecycle().value, p.again, graph.wakePack::get, graph.wakePack::stop, close)
        is Popup.CallIt -> {
            // While this is open the name is only counted, so trying it doesn't open anything.
            val mic = graph.mic
            fun teach() { mic.tries.value = 0; mic.lesson.value = emptyList() }
            DisposableEffect(Unit) { mic.trying = true; if (p.teach && config.wake && config.wakeName.isNotEmpty()) teach() else mic.tries.value = 0; onDispose { mic.trying = false; mic.lesson.value = null } }
            LaunchedEffect(config.wakeTaught) { mic.tries.value = 0 }
            CallNameSheet(config.wakeName, config.wake, mic.tries.collectAsStateWithLifecycle().value, mic.lesson.collectAsStateWithLifecycle().value?.size, mic.thinking.collectAsStateWithLifecycle().value, config.wakeTaught.isNotEmpty(), { n ->
                graph.store.update { it.copy(wakeName = n, wakeTaught = emptyList()) }
                if (n.isEmpty()) mic.lesson.value = null else teach()
            }, ::teach, { host.withMic { graph.store.update { it.copy(wake = true) } } }, close)
        }
        Popup.Update -> Unit
        Popup.Odometer -> OdoSheet(CarBook.odometer(config.odo, graph.trips.all()), { o -> graph.store.update { it.copy(odo = o) } }, close)
    }
}

@Composable
private fun PickRow(app: AppInfo?, label: String, on: Boolean, graph: AppGraph, onClick: () -> Unit) {
    val t = LocalHelm.current
    var icon by remember(app?.key) { mutableStateOf(app?.let { graph.apps.cachedIcon(it.key) }) }
    if (app != null && icon == null) LaunchedEffect(app.key) { icon = graph.apps.icon(app.key, 96) }
    Row(Modifier.fillMaxWidth().heightIn(min = Touch).tap(label, onClick = onClick).padding(horizontal = 12.dp), Arrangement.spacedBy(16.dp), Alignment.CenterVertically) {
        icon?.let { androidx.compose.foundation.Image(it, null, Modifier.heightIn(max = 48.dp)) }
        if (app == null) HText(label, t.body(), Modifier.weight(1f)) else Plain(label, t.body(), Modifier.weight(1f))
        if (on) HelmIcon(Icon.Check, t.colors.primary, 34.dp, description = "Chosen")
    }
}

@Composable
private fun PlacesSheet(graph: AppGraph, config: HelmConfig, close: () -> Unit) {
    val t = LocalHelm.current
    var draft by remember {
        val saved = config.places
        mutableStateOf(List(maxOf(4, saved.size)) { i -> saved.getOrNull(i) ?: Place(listOf("Home", "Work").getOrElse(i) { "" }) })
    }
    fun save() {
        // Home and Work keep their slots even when empty, because the Navigate widget looks them up by position.
        graph.store.update { c -> c.copy(places = draft.filterIndexed { i, p -> i < 2 || (p.isSet && p.name.isNotBlank()) }) }
        close()
    }
    Sheet("Your places", ::save, "Type an address the way you would in your navigation app, or save where you are now.", wide = true) {
        draft.forEachIndexed { i, p ->
            fun set(next: Place) { draft = draft.toMutableList().also { it[i] = next } }
            Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(10.dp), Alignment.CenterVertically) {
                TextEntry(p.name, "Name", Modifier.weight(0.32f)) { set(p.copy(name = it.take(24))) }
                TextEntry(if (p.lat != null) "Saved position" else p.query, "Address", Modifier.weight(0.68f)) { v -> set(p.copy(query = v.removePrefix("Saved position"), lat = null, lon = null)) }
                IconButton(Icon.Pin, "Use where I am now for ${p.name.ifBlank { "this place" }}", tint = t.colors.primary) {
                    val d = graph.drive.state.value
                    if (d.speedMps != null && d.lat != null && d.lon != null) set(p.copy(query = "", lat = d.lat, lon = d.lon, name = p.name.ifBlank { Words.tr("Place ${i + 1}") }))
                    else graph.apps.toast("This needs GPS, which has no signal here. Try near a window or outside.")
                }
            }
        }
        Row(Modifier.fillMaxWidth().padding(top = 8.dp), Arrangement.End) { PillButton("Save", icon = Icon.Check, primary = true, onClick = ::save) }
    }
}

@Composable
private fun PeopleSheet(graph: AppGraph, config: HelmConfig, close: () -> Unit) {
    var draft by remember { mutableStateOf(List(8) { i -> config.people.getOrNull(i) ?: Person("") }) }
    fun save() { graph.store.update { c -> c.copy(people = draft.filter { it.isSet }) }; close() }
    Sheet("People you call", ::save, "They stay on this unit. Tapping one opens your phone app with the number ready.", wide = true) {
        draft.forEachIndexed { i, p ->
            fun set(next: Person) { draft = draft.toMutableList().also { it[i] = next } }
            Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(10.dp), Alignment.CenterVertically) {
                TextEntry(p.name, "Name", Modifier.weight(0.45f)) { set(p.copy(name = it.take(24))) }
                TextEntry(p.number, "Number", Modifier.weight(0.55f)) { v -> set(p.copy(number = v.filter { it.isDigit() || it in "+*# -" }.take(24))) }
            }
        }
        Row(Modifier.fillMaxWidth().padding(top = 8.dp), Arrangement.End) { PillButton("Save", icon = Icon.Check, primary = true, onClick = ::save) }
    }
}

private fun WidgetType.icon(): Icon = when (this) {
    WidgetType.Speed -> Icon.Gauge
    WidgetType.Clock -> Icon.Clock
    WidgetType.Music -> Icon.Music
    WidgetType.Navigate -> Icon.Navigate
    WidgetType.Weather -> Icon.Partly
    WidgetType.Trip -> Icon.Route
    WidgetType.Compass -> Icon.Compass
    WidgetType.Apps -> Icon.Star
    WidgetType.App -> Icon.Plus
    WidgetType.Quick -> Icon.Volume
    WidgetType.Parking -> Icon.Parking
    WidgetType.System -> Icon.Widgets
}
