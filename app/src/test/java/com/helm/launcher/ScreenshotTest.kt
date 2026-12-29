package com.helm.launcher

import android.appwidget.AppWidgetHostView
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Shader
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.unit.Density
import com.github.takahirom.roborazzi.captureRoboImage
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.unit.dp
import com.helm.launcher.map.Guide
import com.helm.launcher.map.Search
import com.helm.launcher.map.TileStore
import com.helm.launcher.map.Trek
import com.helm.launcher.system.Call
import com.helm.launcher.system.Message
import com.helm.launcher.ui.CallCard
import com.helm.launcher.ui.CockpitScreen
import com.helm.launcher.ui.MapDesk
import com.helm.launcher.ui.ThemeGallery
import com.helm.launcher.ui.rememberMapState
import com.helm.launcher.data.Person
import com.helm.launcher.data.Space
import com.helm.launcher.data.SpeedUnit
import com.helm.launcher.data.FormFactor
import com.helm.launcher.data.HelmConfig
import com.helm.launcher.data.LayoutPreset
import com.helm.launcher.data.Page
import com.helm.launcher.data.Place
import com.helm.launcher.data.Side
import com.helm.launcher.data.ThemeMode
import com.helm.launcher.system.AppInfo
import com.helm.launcher.system.DriveState
import com.helm.launcher.system.HourAhead
import com.helm.launcher.system.NextTurn
import com.helm.launcher.system.NowPlaying
import com.helm.launcher.system.Song
import com.helm.launcher.system.Sky
import com.helm.launcher.system.Trip
import com.helm.launcher.system.Weather
import com.helm.launcher.theme.Backdrop
import com.helm.launcher.theme.HelmTheme
import com.helm.launcher.theme.LocalHelm
import com.helm.launcher.theme.Themes
import com.helm.launcher.ui.Access
import com.helm.launcher.ui.Cockpit
import com.helm.launcher.ui.HomeActions
import com.helm.launcher.ui.Overlay
import com.helm.launcher.ui.SettingsActions
import com.helm.launcher.ui.SettingsPage
import com.helm.launcher.ui.SettingsScreen
import com.helm.launcher.ui.SetupScreen
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.util.Calendar

class Resting : FakeCockpit() {
    override val now = { NowPlaying(true, "pkg.Music", "Midnight Highway", "The Night Drivers", art, glow = glow, sources = listOf("pkg.Music"), resting = true) }
}

/** A believable car, frozen in time. */
open class FakeCockpit(override val config: HelmConfig = sample, private val playing: Boolean = true, private val turn: NextTurn? = null, private val speed: Float? = 20.1f, private val granted: Boolean = true,
    private val journey: Trek = Trek.Idle, private val ringing: Call? = null, private val posted: Float? = null) : Cockpit {
    override val road = { com.helm.launcher.system.Road(posted) }
    private val spot = (journey as? Trek.Going)?.let { it.route.pointAt(it.progress.done) }
    override val drive = { DriveState(granted, if (granted) speed else null, spot?.heading ?: 48f, 216.0, if (granted) spot?.lat ?: Delhi.car.lat else null, if (granted) spot?.lon ?: Delhi.car.lon else null) }
    override val trek = { journey }
    override val call = { ringing }
    override val messages = { if (granted) listOf(Message("a", "chat", "WhatsApp", "Ravi Mehta", "Are you still coming for dinner? We can start at eight.", 1L, android.app.Notification.Action.Builder(null, "Reply", null).build(), null), Message("b", "sms", "Messages", "Asha", "Landed. Waiting at gate 4.", 1L, null, null)) else emptyList() }
    override val tiles: TileStore? = store
    override val desk = MapDesk()
    override val musicApps = apps.slice(listOf(1, 2, 11))
    override fun show(space: Space) = Unit
    override fun plan(place: Place) = Unit
    override fun startTrek() = Unit
    override fun stopTrek() = Unit
    override fun handOff(place: Place) = Unit
    override fun setVoice(on: Boolean) = Unit
    override suspend fun search(text: String): List<com.helm.launcher.map.Found>? = Search.parse(Delhi.text("search.json"), Delhi.car)
    override suspend fun around(tag: String) = Search.parse(Delhi.text("fuel.json"), Delhi.car)
    override fun listen(onText: (String) -> Unit) = Unit
    override fun useSource(pkg: String) = Unit
    override fun playItem(id: Long) = Unit
    override val songs = { favourites }
    override fun playSong(song: Song) = Unit
    override fun forgetSong(song: Song) = Unit
    override suspend fun cover(song: Song): ImageBitmap? = if (song.title.length % 3 == 0) null else if (song.title.length % 2 == 0) art else glow
    override fun extra(id: String) = Unit
    override fun seek(fraction: Float) = Unit
    override fun answer() = Unit
    override fun hangUp() = Unit
    override fun dial(number: String) = Unit
    override fun editPeople() = Unit
    override fun reply(m: Message, text: String) = Unit
    override fun readAloud(m: Message) = Unit
    override fun forget(m: Message) = Unit
    override fun appOf(pkg: String) = apps.firstOrNull { it.pkg == pkg }
    override val trip = { Trip(42_600.0, 3_120_000L, 27.5f, 1L) }
    override val now = { if (!granted) NowPlaying() else if (playing) NowPlaying(true, "pkg.Music", "Midnight Highway", "The Night Drivers", art, true, 240_000, 96_000, android.os.SystemClock.elapsedRealtime(), tint = null, glow = glow, queue = tracks, sources = listOf("pkg.Music", "pkg.Radio")) else NowPlaying(true) }
    override val weather = {
        Weather(27f, 29f, Sky.Partly, true, 31f, 19f, listOf(Sky.Partly, Sky.Clear, Sky.Cloudy, Sky.Rain, Sky.Rain, Sky.Storm).mapIndexed { i, s -> HourAhead(15 + i, 28f - i, s, i * 10) }, 0L)
    }
    override val nextTurn = { turn }
    override val minute = { Calendar.getInstance().apply { set(2026, 11, 25, 14, 29, 0) }.timeInMillis / 60_000 * 60_000 }
    override val volume = { 0.55f }
    override val brightness = { 0.8f }
    override val dockApps = apps.take(5)
    override val night = true
    override val animate = false
    override fun mediaPlayPause() = Unit
    override fun mediaNext() = Unit
    override fun mediaPrevious() = Unit
    override fun openPlayer() = Unit
    override fun grantMedia() = Unit
    override fun grantLocation() = Unit
    override fun enableWeather() = Unit
    override fun navigate(place: Place) = Unit
    override fun nearby(what: String) = Unit
    override fun openNavigation() = Unit
    override fun editPlaces() = Unit
    override fun launch(app: AppInfo) = Unit
    override fun appByKey(key: String) = apps.firstOrNull { it.key == key }
    override fun setVolume(f: Float) = Unit
    override fun setBrightness(f: Float) = Unit
    override fun setThemeMode(mode: ThemeMode) = Unit
    override fun resetTrip() = Unit
    override fun parkHere() = Unit
    override fun clearParked() = Unit
    override fun widgetView(id: Int): AppWidgetHostView? = null
    override fun cachedIcon(key: String): ImageBitmap = icon(key)
    override suspend fun icon(key: String, px: Int): ImageBitmap = icon(key)

    companion object {
        /** One store for the whole run: the same painted tiles serve every shot of a theme. */
        val store by lazy { TileStore(androidx.test.core.app.ApplicationProvider.getApplicationContext(), kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.Dispatchers.Default), Delhi.tiles) }
        val favourites get() = tracks.mapIndexed { i, s -> Song("pkg.Music", s.title, s.artist, null, 24 - i * 2, 1L) }
        private val tracks = listOf("Midnight Highway" to "The Night Drivers", "Glass City" to "Nora Vale", "Slow Monsoon" to "Kabir & The Tides", "Paper Moons" to "Ellis Grey", "Northbound" to "The Night Drivers", "Low Tide" to "Mira Sen").mapIndexed { i, (a, b) -> NowPlaying.Track(i.toLong(), a, b, i == 0) }
        val people = listOf("Asha Rao", "Ravi Mehta", "Home", "Office", "Mum", "Garage").map { Person(it, "100") }
        fun going(at: Double): Trek { val g = Guide(Delhi.route); val p = Delhi.route.pointAt(at); g.update(p.lat, p.lon, 12f, SpeedUnit.Kmh); return Trek.Going(Delhi.route, g.progress) }
        val glow: ImageBitmap by lazy { com.helm.launcher.system.ArtLight.glow(art.asAndroidBitmap()).asImageBitmap() }
        val sample = HelmConfig(onboarded = true, weatherEnabled = true, places = listOf(Place("Home", "x"), Place("Work", "y")), people = people)
        val apps = listOf("Maps", "Radio", "Music", "Phone", "Video", "Browser", "Camera", "Files", "Gallery", "Equaliser", "Weather", "Podcasts", "Calendar", "Tyre pressure", "Dashcam", "Settings", "Bluetooth", "Notes")
            .map { AppInfo(it, "pkg.$it", it) }
        private val colors = listOf(0xFF3E7BFA, 0xFFE8554E, 0xFF2FA866, 0xFF8E5BE8, 0xFFE79A2B, 0xFF1FA7B8)
        private val icons = HashMap<String, ImageBitmap>()

        fun icon(key: String): ImageBitmap = icons.getOrPut(key) {
            Bitmap.createBitmap(144, 144, Bitmap.Config.ARGB_8888).also { b ->
                val p = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = colors[Math.floorMod(key.hashCode(), colors.size)].toInt() }
                Canvas(b).apply {
                    drawRoundRect(0f, 0f, 144f, 144f, 40f, 40f, p)
                    p.color = -1; p.textSize = 78f; p.textAlign = Paint.Align.CENTER
                    drawText(key.take(1), 72f, 100f, p)
                }
            }.asImageBitmap()
        }

        val art: ImageBitmap by lazy {
            Bitmap.createBitmap(300, 300, Bitmap.Config.ARGB_8888).also { b ->
                val p = Paint(Paint.ANTI_ALIAS_FLAG)
                p.shader = LinearGradient(0f, 0f, 300f, 300f, 0xFF283C86.toInt(), 0xFFF27A54.toInt(), Shader.TileMode.CLAMP)
                Canvas(b).apply { drawRect(0f, 0f, 300f, 300f, p); p.shader = null; p.color = 0xFFFFE9C9.toInt(); drawCircle(195f, 120f, 48f, p) }
            }.asImageBitmap()
        }
    }
}

object NoHome : HomeActions {
    override fun openSettings() = Unit
    override fun startEditing() = Unit
    override fun stopEditing() = Unit
    override fun addWidget() = Unit
    override fun addPage() = Unit
    override fun removePage(index: Int) = Unit
    override fun undo() = Unit
    override fun changePage(index: Int, change: (Page) -> Page?) = Unit
    override fun appMenu(app: AppInfo) = Unit
}

object NoSettings : SettingsActions {
    override fun change(f: (HelmConfig) -> HelmConfig) = Unit
    override fun applyPreset(p: LayoutPreset) = Unit
    override fun editLayout() = Unit
    override fun pickWallpaper() = Unit
    override fun requestHome() = Unit
    override fun requestLocation() = Unit
    override fun requestMedia() = Unit
    override fun requestBrightness() = Unit
    override fun requestOnTop() = Unit
    override fun editPlaces() = Unit
    override fun pickNavApp() = Unit
    override fun pickMusicApp() = Unit
    override fun pickAutoStart() = Unit
    override fun manageHidden() = Unit
    override fun openSound() = Unit
    override fun openCarSettings() = Unit
    override fun openAndroidSettings() = Unit
    override fun exportBackup() = Unit
    override fun importBackup() = Unit
    override fun rerunSetup() = Unit
}

/** Shared by the shards below, which run side by side so the whole set finishes quickly. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w1280dp-h720dp-land-mdpi")
abstract class Shots {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()

    protected fun size(w: Int, h: Int, dpi: String = "mdpi") = RuntimeEnvironment.setQualifiers("w${w}dp-h${h}dp-${if (w > h) "land" else "port"}-$dpi")

    private var body by mutableStateOf<(@Composable () -> Unit)?>(null)
    private var started = false

    protected fun shot(name: String, theme: HelmTheme, mapped: Boolean = false, content: @Composable () -> Unit) {
        body = {
            val s = LocalConfiguration.current
            val auto = (minOf(s.screenWidthDp, s.screenHeightDp) / 720f).coerceIn(1f, 1.7f)
            CompositionLocalProvider(LocalHelm provides theme, LocalDensity provides Density(LocalDensity.current.density * auto, 1f)) {
                Box(Modifier.fillMaxSize()) { Backdrop(theme, null, 0f, 1f, false); content() }
            }
        }
        if (!started) { started = true; rule.setContent { body?.invoke() } }
        // The backdrop is painted on a worker thread, so give it a moment to land.
        // The same goes for map tiles.
        rule.waitForIdle(); settle(120)
        if (mapped) {
            // Nothing is drawn here except while a picture is taken, and drawing is what asks for tiles: take one, wait, take the real one.
            rule.onRoot().captureRoboImage("build/tmp/tests/first.png")
            var quiet = 0; val end = System.currentTimeMillis() + 20_000
            while (quiet < 4 && System.currentTimeMillis() < end) { settle(40); quiet = if (FakeCockpit.store.idle) quiet + 1 else 0 }
            check(quiet == 4) { "$name: the map never came to rest" }
        }
        rule.onRoot().captureRoboImage("build/shots/$name.png")
    }

    private fun settle(ms: Long) { Thread.sleep(ms); org.robolectric.shadows.ShadowLooper.idleMainLooper(ms, java.util.concurrent.TimeUnit.MILLISECONDS); rule.waitForIdle() }

    protected fun cabin(name: String, theme: HelmTheme, space: Space, form: FormFactor, k: FakeCockpit = FakeCockpit(), moving: Boolean = false, before: (FakeCockpit) -> Unit = {}) {
        before(k)
        shot(name, theme, space == Space.Map || form == FormFactor.UltraWide) {
            androidx.compose.runtime.key(name) {
                val pages = LayoutPreset.Cockpit.pages(form, k.config.driverSide)
                CockpitScreen(k, rememberMapState(k), space, pages, form, rememberPagerState { pages.size }, false, false, moving, FakeCockpit.apps, NoHome)
                k.call()?.let { Box(Modifier.fillMaxSize().padding(16.dp), androidx.compose.ui.Alignment.BottomCenter) { CallCard(k, it) } }
            }
        }
    }

    protected fun home(name: String, theme: HelmTheme, preset: LayoutPreset, form: FormFactor, k: FakeCockpit = FakeCockpit(), page: Int = 0, editing: Boolean = false) = shot(name, theme) {
        val pages = preset.pages(form, k.config.driverSide)
        androidx.compose.runtime.key(name) { CockpitScreen(k, rememberMapState(k), Space.Board, pages, form, rememberPagerState(page) { pages.size }, editing, true, false, FakeCockpit.apps, NoHome) }
    }
}

private val ringing = Call("c", "dialer", "Asha Rao", "Incoming call", 0L, android.app.PendingIntent.getActivity(androidx.test.core.app.ApplicationProvider.getApplicationContext(), 1, android.content.Intent("a"), android.app.PendingIntent.FLAG_IMMUTABLE), android.app.PendingIntent.getActivity(androidx.test.core.app.ApplicationProvider.getApplicationContext(), 2, android.content.Intent("b"), android.app.PendingIntent.FLAG_IMMUTABLE), null)

/** Every theme in the two places a driver spends the day. */
class ThemeShotsA : Shots() {
    @Test fun themes() = Themes.all.take(4).forEach { cabin("theme-${it.id}", it, Space.Map, FormFactor.Landscape, FakeCockpit(journey = FakeCockpit.going(900.0))); cabin("music-${it.id}", it, Space.Music, FormFactor.Landscape) }
}

class ThemeShotsB : Shots() {
    @Test fun themes() = Themes.all.drop(4).forEach { cabin("theme-${it.id}", it, Space.Map, FormFactor.Landscape, FakeCockpit(journey = FakeCockpit.going(900.0))); cabin("music-${it.id}", it, Space.Music, FormFactor.Landscape) }
}

class BoardShots : Shots() {
    @Test fun themes() = Themes.all.forEach { home("board-${it.id}", it, LayoutPreset.Cockpit, FormFactor.Landscape) }

    @Test fun states() {
        home("state-editing", Themes.byId("obsidian"), LayoutPreset.Control, FormFactor.Landscape, editing = true)
        home("state-first-run", Themes.byId("titanium"), LayoutPreset.Control, FormFactor.Landscape, FakeCockpit(HelmConfig(), granted = false))
        home("state-parked", Themes.byId("porcelain"), LayoutPreset.Control, FormFactor.Landscape, FakeCockpit(speed = null))
        home("state-next-turn", Themes.byId("porcelain"), LayoutPreset.Navigator, FormFactor.Landscape, FakeCockpit(turn = NextTurn("maps", "350 m", "Turn right onto Ring Road", "18 min · 9.4 km · 14:47", null)))
    }
}

/** All five spaces on every shape of screen Dashscape supports. */
class SizeShots : Shots() {
    private fun all(name: String, theme: String, form: FormFactor) = Themes.byId(theme).let { t ->
        Space.entries.forEach { cabin("$name-${it.name}", t, it, form) }
        cabin("$name-Guiding", t, Space.Map, form, FakeCockpit(journey = FakeCockpit.going(900.0)))
    }
    @Test @Config(qualifiers = "w1024dp-h600dp-land-mdpi") fun small() = all("small", "obsidian", FormFactor.Landscape)
    @Test @Config(qualifiers = "w1280dp-h480dp-land-mdpi") fun ultraWide() = all("wide", "aurora", FormFactor.UltraWide)
    @Test @Config(qualifiers = "w1920dp-h720dp-land-mdpi") fun ultraWideBig() = all("widebig", "heritage", FormFactor.UltraWide)
    @Test @Config(qualifiers = "w768dp-h1024dp-port-mdpi") fun portrait() = all("tall", "titanium", FormFactor.Portrait)
    /** The cheapest units still sold. */
    @Test @Config(qualifiers = "w800dp-h480dp-land-mdpi") fun tiny() = all("tiny", "apex", FormFactor.Landscape)
    @Test @Config(qualifiers = "w1000dp-h600dp-land-xhdpi") fun big() = cabin("big-Map", Themes.byId("dune"), Space.Map, FormFactor.Landscape)
}

class PanelShots : Shots() {
    private val access = Access(home = false, location = true, media = false, brightness = false, onTop = false, mediaBlocked = false)

    private fun panel(name: String, theme: HelmTheme, content: @Composable () -> Unit) = shot(name, theme) { Overlay(name, false, content) }

    @Test fun panels() {
        val t = Themes.byId("obsidian")
        val c = FakeCockpit.sample
        for (p in SettingsPage.entries) panel("panel-settings-${p.name}", t) { SettingsScreen(p, {}, c, FormFactor.Landscape, true, false, access, { it }, NoSettings) {} }
        panel("panel-locked", t) { SettingsScreen(SettingsPage.Look, {}, c, FormFactor.Landscape, true, true, access, { it }, NoSettings) {} }
        shot("panel-gallery", t) { Box(Modifier.fillMaxSize().padding(24.dp)) { ThemeGallery("obsidian", Themes.all) {} } }
    }

    @Test fun setup() {
        for (i in 0..3) panel("setup-$i", Themes.byId("aurora")) { androidx.compose.runtime.key(i) { SetupScreen(FakeCockpit.sample, FormFactor.Landscape, true, access, NoSettings, i) {} } }
        panel("setup-portrait", Themes.byId("apex")) { Box(Modifier.width(600.dp)) { SetupScreen(HelmConfig(), FormFactor.Portrait, true, access, NoSettings) {} } }
        val on = Access(home = true, location = true, media = true, brightness = true, onTop = true, mediaBlocked = false)
        panel("setup-all-on", Themes.byId("dune")) { SetupScreen(FakeCockpit.sample, FormFactor.Landscape, true, on, NoSettings) {} }
    }

    @Test fun moments() {
        val o = Themes.byId("obsidian")
        cabin("moment-route", o, Space.Map, FormFactor.Landscape, FakeCockpit(journey = Trek.Ready(Delhi.route)))
        cabin("moment-search", o, Space.Map, FormFactor.Landscape, before = { it.desk.open("amenity:fuel") })
        cabin("moment-call", Themes.byId("heritage"), Space.Map, FormFactor.Landscape, FakeCockpit(ringing = ringing))
        cabin("moment-phone-moving", o, Space.Phone, FormFactor.Landscape, moving = true)
        cabin("moment-phone-day", Themes.byId("porcelain"), Space.Phone, FormFactor.Landscape)
        cabin("moment-speeding", Themes.byId("apex"), Space.Map, FormFactor.Landscape, FakeCockpit(FakeCockpit.sample.copy(speedAlert = 60, driverSide = Side.Right)))
        cabin("moment-first-run", Themes.byId("titanium"), Space.Map, FormFactor.Landscape, FakeCockpit(HelmConfig(), granted = false))
        val parked = FakeCockpit(speed = null)
        cabin("moment-parked", Themes.byId("apex"), Space.Map, FormFactor.Landscape, parked)
        cabin("moment-parked-gold", Themes.byId("heritage"), Space.Music, FormFactor.Landscape, parked)
        cabin("moment-parked-tall", o, Space.Map, FormFactor.Portrait, parked)
        shot("moment-starting", Themes.byId("apex")) { com.helm.launcher.ui.Starting(FakeCockpit(), FakeCockpit.favourites.first()) }
        shot("moment-starting-quiet", Themes.byId("porcelain")) { com.helm.launcher.ui.Starting(FakeCockpit(), FakeCockpit.favourites.first(), opening = false) }
        // The song from the last drive, waiting for one tap.
        cabin("last-song", o, Space.Music, FormFactor.Landscape, Resting())
        cabin("last-song-home", o, Space.Map, FormFactor.Landscape, Resting())
        cabin("last-song-tall", Themes.byId("monaco"), Space.Music, FormFactor.Portrait, Resting())
        shot("gallery-pins", o) { Box(Modifier.fillMaxSize().padding(24.dp)) { ThemeGallery("obsidian", Themes.all, listOf("monaco", "apex"), {}) {} } }
        cabin("moment-no-music", Themes.byId("dune"), Space.Music, FormFactor.Landscape, FakeCockpit(playing = false))
    }
}
