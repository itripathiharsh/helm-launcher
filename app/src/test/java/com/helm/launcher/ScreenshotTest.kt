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
import com.helm.launcher.system.Sky
import com.helm.launcher.system.Trip
import com.helm.launcher.system.Weather
import com.helm.launcher.theme.Backdrop
import com.helm.launcher.theme.HelmTheme
import com.helm.launcher.theme.LocalHelm
import com.helm.launcher.theme.Themes
import com.helm.launcher.ui.Access
import com.helm.launcher.ui.Cockpit
import com.helm.launcher.ui.DrawerScreen
import com.helm.launcher.ui.HomeActions
import com.helm.launcher.ui.HomeScreen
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

/** A believable car, frozen in time. */
open class FakeCockpit(override val config: HelmConfig = sample, private val playing: Boolean = true, private val turn: NextTurn? = null, private val speed: Float? = 20.1f, private val granted: Boolean = true) : Cockpit {
    override val drive = { DriveState(granted, if (granted) speed else null, 48f, 216.0, 28.61, 77.21) }
    override val trip = { Trip(42_600.0, 3_120_000L, 27.5f, 1L) }
    override val now = { if (!granted) NowPlaying() else if (playing) NowPlaying(true, "music", "Midnight Highway", "The Night Drivers", art, true, 240_000, 96_000, android.os.SystemClock.elapsedRealtime()) else NowPlaying(true) }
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
        val sample = HelmConfig(onboarded = true, weatherEnabled = true, places = listOf(Place("Home", "x"), Place("Work", "y")))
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
    override fun openApps() = Unit
    override fun openSettings() = Unit
    override fun startEditing() = Unit
    override fun stopEditing() = Unit
    override fun addWidget() = Unit
    override fun addPage() = Unit
    override fun removePage(index: Int) = Unit
    override fun undo() = Unit
    override fun changePage(index: Int, change: (Page) -> Page?) = Unit
    override fun dockMenu(key: String) = Unit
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

    protected fun shot(name: String, theme: HelmTheme, content: @Composable () -> Unit) {
        body = {
            val s = LocalConfiguration.current
            val auto = (minOf(s.screenWidthDp, s.screenHeightDp) / 720f).coerceIn(1f, 1.7f)
            CompositionLocalProvider(LocalHelm provides theme, LocalDensity provides Density(LocalDensity.current.density * auto, 1f)) {
                Box(Modifier.fillMaxSize()) { Backdrop(theme, null, 0f, 1f, false); content() }
            }
        }
        if (!started) { started = true; rule.setContent { body?.invoke() } }
        // The backdrop is painted on a worker thread, so give it a moment to land.
        rule.waitForIdle(); Thread.sleep(120); rule.waitForIdle()
        rule.onRoot().captureRoboImage("build/shots/$name.png")
    }

    protected fun home(name: String, theme: HelmTheme, preset: LayoutPreset, form: FormFactor, k: FakeCockpit = FakeCockpit(), page: Int = 0, editing: Boolean = false) = shot(name, theme) {
        val pages = preset.pages(form, k.config.driverSide)
        HomeScreen(k, pages, form, rememberPagerState(page) { pages.size }, editing, true, NoHome)
    }
}

class ThemeShotsA : Shots() {
    @Test fun themes() = Themes.all.take(8).forEach { home("theme-${it.id}", it, LayoutPreset.Cockpit, FormFactor.Landscape) }
}

class ThemeShotsB : Shots() {
    @Test fun themes() = Themes.all.drop(8).forEach { home("theme-${it.id}", it, LayoutPreset.Cockpit, FormFactor.Landscape) }
}

class LayoutShots : Shots() {
    @Test @Config(qualifiers = "w1024dp-h600dp-land-mdpi")
    fun small() {
        LayoutPreset.entries.forEach { home("small-${it.name}", Themes.byId("plumbline"), it, FormFactor.Landscape) }
        home("small-page2", Themes.byId("rally"), LayoutPreset.Navigator, FormFactor.Landscape, page = 1)
    }

    @Test @Config(qualifiers = "w1280dp-h480dp-land-mdpi")
    fun ultraWide() = LayoutPreset.entries.forEach { home("wide-${it.name}", Themes.byId("horizon"), it, FormFactor.UltraWide) }

    @Test @Config(qualifiers = "w768dp-h1024dp-port-mdpi")
    fun portrait() = LayoutPreset.entries.forEach { home("tall-${it.name}", Themes.byId("gridstone"), it, FormFactor.Portrait) }

    /** The cheapest units still sold: 800x480 and a phone-like density that would shrink everything. */
    @Test @Config(qualifiers = "w800dp-h480dp-land-mdpi")
    fun tiny() {
        LayoutPreset.entries.forEach { home("tiny-${it.name}", Themes.byId("concrete_night"), it, FormFactor.Landscape) }
        home("tiny-editing", Themes.byId("velvet"), LayoutPreset.Cockpit, FormFactor.Landscape, editing = true)
    }

    @Test @Config(qualifiers = "w768dp-h1024dp-port-mdpi")
    fun portraitEditing() = home("tall-editing", Themes.byId("horizon"), LayoutPreset.Control, FormFactor.Portrait, editing = true)

    @Test @Config(qualifiers = "w2000dp-h1200dp-land-mdpi")
    fun big() = home("big-Control", Themes.byId("veil"), LayoutPreset.Control, FormFactor.Landscape)
}

class PanelShots : Shots() {
    private val access = Access(home = false, location = true, media = false, brightness = false, mediaBlocked = false)

    private fun panel(name: String, theme: HelmTheme, content: @Composable () -> Unit) = shot(name, theme) { Overlay(name, false, content) }

    @Test fun panels() {
        val t = Themes.byId("plumbline")
        val c = FakeCockpit.sample
        panel("panel-apps", t) { DrawerScreen(FakeCockpit(), FakeCockpit.apps, emptySet(), false, {}, {}) }
        for (p in SettingsPage.entries) panel("panel-settings-${p.name}", t) { SettingsScreen(p, {}, c, FormFactor.Landscape, true, false, access, { it }, NoSettings, {}) }
        panel("panel-locked", t) { SettingsScreen(SettingsPage.Look, {}, c, FormFactor.Landscape, true, true, access, { it }, NoSettings, {}) }
    }

    @Test fun setup() {
        for (i in 0..3) panel("setup-$i", Themes.byId("horizon")) { androidx.compose.runtime.key(i) { SetupScreen(FakeCockpit.sample, FormFactor.Landscape, true, access, NoSettings, i) {} } }
    }

    @Test fun states() {
        val rally = Themes.byId("rally")
        home("state-editing", Themes.byId("plumbline"), LayoutPreset.Control, FormFactor.Landscape, editing = true)
        home("state-first-run", Themes.byId("tidepool"), LayoutPreset.Control, FormFactor.Landscape, FakeCockpit(HelmConfig(), granted = false))
        home("state-speeding", rally, LayoutPreset.Cockpit, FormFactor.Landscape, FakeCockpit(FakeCockpit.sample.copy(speedAlert = 60, driverSide = Side.Right)))
        home("state-no-gps", Themes.byId("blueprint"), LayoutPreset.Cockpit, FormFactor.Landscape, FakeCockpit(speed = null, playing = false))
        home("state-next-turn", Themes.byId("concrete"), LayoutPreset.Navigator, FormFactor.Landscape, FakeCockpit(turn = NextTurn("maps", "350 m", "Turn right onto Ring Road", "18 min · 9.4 km · 14:47", null)))
    }
}
