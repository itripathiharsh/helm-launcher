package com.helm.launcher.ui

import com.helm.launcher.BuildConfig
import com.helm.launcher.data.Words
import com.helm.launcher.system.Health
import com.helm.launcher.system.Update
import com.helm.launcher.talk.CallName
import com.helm.launcher.talk.Extra
import com.helm.launcher.map.Offline
import com.helm.launcher.data.Drive
import com.helm.launcher.data.Language
import com.helm.launcher.talk.Butler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.key
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.background
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.selected
import com.helm.launcher.system.LinkState
import com.helm.launcher.system.News
import com.helm.launcher.theme.Themes
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.helm.launcher.data.Motion
import com.helm.launcher.data.Space
import com.helm.launcher.data.DockPlace
import com.helm.launcher.data.FormFactor
import com.helm.launcher.data.HelmConfig
import com.helm.launcher.data.LayoutPreset
import com.helm.launcher.data.PaperKind
import com.helm.launcher.data.Side
import com.helm.launcher.data.SpeedUnit
import com.helm.launcher.theme.face
import com.helm.launcher.theme.LocalHelm
import kotlin.math.roundToInt

enum class SettingsPage(val title: String, val icon: Icon) {
    Look("Themes", Icon.Palette),
    Layout("Home screen", Icon.Layout),
    Driving("Driving", Icon.Gauge),
    Places("Navigation", Icon.Navigate),
    Talk("Voice", Icon.Mic),
    Car("My car", Icon.Car),
    Apps("Apps", Icon.Apps),
    System("Setup", Icon.Tools),
    Backup("Backup", Icon.Save),
}

class Access(val home: Boolean, val location: Boolean, val media: Boolean, val brightness: Boolean, val onTop: Boolean, val mediaBlocked: Boolean, val mic: Boolean = false, /** There is a sensor that can feel a crash. */ val feels: Boolean = false)

/** Everything settings can ask the outside world to do. */
interface SettingsActions {
    fun requestOnTop()
    fun requestMic() = Unit
    fun talk() = Unit
    /** Asks for the right to call without a second tap, and switches that on when it is given. */
    fun allowCalls(on: Boolean) = Unit
    fun useDriver(i: Int) = Unit
    fun editDrivers() = Unit
    fun addFuel() = Unit
    fun setOdo() = Unit
    fun clearTrips() = Unit
    /** Asks for the microphone first when it is needed. */
    fun wake(on: Boolean) = Unit
    fun nameIt() = Unit
    fun teachIt() = Unit
    fun editPaper(kind: PaperKind) = Unit
    fun editTag() = Unit
    fun pickAdapter() = Unit
    fun tryCrash() = Unit
    fun change(f: (HelmConfig) -> HelmConfig)
    fun applyPreset(p: LayoutPreset)
    fun editLayout()
    fun pickWallpaper()
    fun requestHome()
    fun requestLocation()
    fun requestMedia()
    fun requestBrightness()
    fun editPlaces()
    fun pickNavApp()
    fun pickMusicApp()
    fun pickAutoStart()
    fun manageHidden()
    fun openSound()
    fun openSoundDna() = Unit
    fun openCarSettings()
    fun openAndroidSettings()
    fun exportBackup()
    fun importBackup()
    fun rerunSetup()
    fun saveArea(km: Int) = Unit
    fun stopArea() = Unit
    fun deleteArea() = Unit
    fun getUpdate() = Unit
    val news: News get() = News.None
    fun checkUpdate() = Unit
    fun checkSpeed() = Unit
    fun playWelcome() = Unit
    /** Whether the "Hey Dashscape" extra is here. Null when this unit can't run it. */
    val wakeExtra: Extra? get() = Extra(ready = true)
    fun getWake() = Unit
    /** Whether CarReadout is installed. Null when this unit can't run it. */
    val hasReadout: Boolean? get() = null
    val hasEngine: Boolean get() = false
    fun openEngine() = Unit
    /** Opens it, or tells about it when it isn't there yet. */
    fun readout() = Unit
}

@Composable
fun SettingsScreen(
    page: SettingsPage, onPage: (SettingsPage) -> Unit, config: HelmConfig, form: FormFactor, night: Boolean, moving: Boolean, access: Access,
    appName: (String?) -> String?, actions: SettingsActions, offline: Offline = Offline(), update: Update? = null, version: String = "", trips: List<Drive> = emptyList(), health: Health = Health(), onClose: () -> Unit,
) = BoxWithConstraints(Modifier.fillMaxSize()) {
    val twoPane = maxWidth > 860.dp
    val railWide = if (maxWidth > 1150.dp) 286.dp else 236.dp
    val t = LocalHelm.current
    if (moving) return@BoxWithConstraints Column(Modifier.fillMaxSize().padding(horizontal = 20.dp, vertical = 8.dp)) { PanelHeader("Settings", onClose); Parked() }
    val body = @Composable { m: Modifier -> Body(page, config, form, night, access, appName, actions, offline, update, version, trips, health, m) }
    if (twoPane) Row(Modifier.fillMaxSize().padding(start = 16.dp, end = 16.dp, top = 10.dp), Arrangement.spacedBy(16.dp)) {
        Column(Modifier.width(railWide).fillMaxHeight().padding(bottom = 14.dp)) {
            Row(Modifier.fillMaxWidth().height(76.dp), verticalAlignment = Alignment.CenterVertically) { IconButton(Icon.Back, "Back", iconSize = 32.dp, onClick = onClose); HText("Settings", t.title(28.sp)) }
            Column(Modifier.weight(1f).fillMaxWidth().pane().padding(8.dp).verticalScroll(rememberScrollState()), Arrangement.spacedBy(2.dp)) {
                SettingsPage.entries.forEach { p ->
                    Tab(p.title, p.icon, p == page, Modifier.fillMaxWidth(), state(p, config, access, appName, health)) { onPage(p) }
                    if (p == SettingsPage.Talk) Tab("Sound DNA", Icon.Sound, false, Modifier.fillMaxWidth(), Words.tr(if (config.sound.on) config.sound.feel.title else "Original sound"), actions::openSoundDna)
                }
            }
        }
        body(Modifier.weight(1f))
    } else Column(Modifier.fillMaxSize().padding(horizontal = 12.dp)) {
        Row(Modifier.fillMaxWidth().height(80.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(Icon.Back, "Back", iconSize = 32.dp, onClick = onClose)
            Row(Modifier.weight(1f).horizontalScroll(rememberScrollState()), Arrangement.spacedBy(4.dp)) { 
                SettingsPage.entries.forEach { p -> Tab(p.title, p.icon, p == page, Modifier, null) { onPage(p) }; if (p == SettingsPage.Talk) Tab("Sound DNA", Icon.Sound, false, Modifier, null, actions::openSoundDna) }
            }
        }
        body(Modifier.weight(1f))
    }
}

@Composable
private fun Parked() = Column(Modifier.fillMaxSize(), Arrangement.spacedBy(16.dp, Alignment.CenterVertically), Alignment.CenterHorizontally) {
    val t = LocalHelm.current
    HelmIcon(Icon.Lock, t.colors.primary, 72.dp)
    HText("Settings open when you stop", t.title(32.sp))
    HText("Once parked, you can switch this off under Driving.", t.body(color = t.colors.muted), align = TextAlign.Center, maxLines = 2)
}

/** Each page says in the list how it is set just now. */
@Composable
private fun state(p: SettingsPage, c: HelmConfig, a: Access, appName: (String?) -> String?, h: Health): String = when (p) {
    SettingsPage.Look -> LocalHelm.current.name
    SettingsPage.Layout -> Words.tr("Opens on ${c.openOn.title}")
    SettingsPage.Driving -> Words.tr(if (c.speedAlert == 0) "No speed warning" else "Warns above ${c.speedAlert}")
    SettingsPage.Places -> c.places.filter { it.isSet }.joinToString { Words.name(it.name) }.ifEmpty { Words.tr("No places yet") }
    SettingsPage.Talk -> Words.tr(if (c.wake && a.mic) "Always listening" else if (a.mic) "Tap to talk" else "Off")
    SettingsPage.Car -> Words.tr(if (h.link == LinkState.On) "Connected" else "Trips, fuel, service")
    SettingsPage.Apps -> appName(c.musicApp) ?: Words.tr("Music, start-up")
    SettingsPage.System -> a.steps().count { !it }.let { Words.tr(if (it == 0) "All set" else "$it still off") }
    SettingsPage.Backup -> Words.tr("Saved by itself")
}

private fun Access.steps() = listOfNotNull(home, location, if (mediaBlocked) null else media, brightness, onTop, mic)

@Composable
private fun Tab(title: String, icon: Icon, on: Boolean, modifier: Modifier, state: String?, onClick: () -> Unit) {
    val t = LocalHelm.current
    val c = t.colors
    val seen = remember { BringIntoViewRequester() }
    LaunchedEffect(on) { if (on) seen.bringIntoView() }
    Row(
        modifier.bringIntoViewRequester(seen).heightIn(min = 66.dp).tap(title, onClick = onClick).face(if (on) c.primary.copy(alpha = if (c.isLight) 0.16f else 0.20f) else Color.Transparent).semantics { selected = on }
            .drawBehind { if (on) drawLine(c.primary, Offset(3.dp.toPx(), size.height * 0.26f), Offset(3.dp.toPx(), size.height * 0.74f), 4.dp.toPx(), StrokeCap.Round) }.padding(start = 18.dp, end = 12.dp),
        Arrangement.spacedBy(14.dp), Alignment.CenterVertically,
    ) {
        HelmIcon(icon, if (on) c.primary else c.muted, 28.dp)
        Column { HText(title, t.body(21.sp, if (on) c.text else c.text.copy(alpha = 0.82f))); if (state != null) Plain(state, t.label(16.sp)) }
    }
}

@Composable
private fun Body(
    page: SettingsPage, config: HelmConfig, form: FormFactor, night: Boolean, access: Access, appName: (String?) -> String?, a: SettingsActions, offline: Offline, update: Update?, version: String, trips: List<Drive>, health: Health, modifier: Modifier,
) = key(page) {
    Column(modifier.fillMaxHeight().verticalScroll(rememberScrollState()).padding(top = 4.dp, bottom = 24.dp), Arrangement.spacedBy(14.dp)) {
        when (page) {
            SettingsPage.Look -> AppearancePage(config, night, a::pickWallpaper, a::change)
            SettingsPage.Layout -> HomePage(config, form, a)
            SettingsPage.Driving -> DrivingPage(config, access, a)
            SettingsPage.Places -> PlacesPage(config, access, appName, a, offline)
            SettingsPage.Talk -> TalkPage(config, access, a)
            SettingsPage.Car -> CarPage(config, trips, a, health)
            SettingsPage.Apps -> Halves({
                Group("Coming back to Dashscape") {
                    ToggleRow("Round button over other apps", "Drag it out of the way. Hold it to talk.", config.backButton) { on -> a.change { it.copy(backButton = on) } }
                    if (config.backButton && !access.onTop) Link("The button can't show yet", "Dashscape has to be allowed on top first", "Allow", urgent = true, onClick = a::requestOnTop)
                }
                Group("App list") {
                    Link("Hidden apps", if (config.hiddenApps.isEmpty()) "None" else "${config.hiddenApps.size} hidden", "Manage", onClick = a::manageHidden)
                    SettingRow("Pinned apps", "Hold any app in the list to keep it at the top")
                }
            }) {
                Group("By themselves") {
                    Link("Music app", appName(config.musicApp) ?: Words.tr("Automatic"), "Choose", plain = true, onClick = a::pickMusicApp)
                    Link("Start with the car", config.autoStart.mapNotNull(appName).joinToString().ifEmpty { Words.tr("Nothing starts by itself") }, "Choose", plain = true, onClick = a::pickAutoStart)
                }
            }
            SettingsPage.System -> SystemPage(config, access, a, update, version)
            SettingsPage.Backup -> {
                Halves({ BigAction(Icon.Save, "Save a copy", "One file with your themes, layout, places, songs, trips and fuel", "Save", a::exportBackup) }) {
                    BigAction(Icon.Load, "Load a copy", "Replaces everything you have now", "Load", a::importBackup)
                }
                Group { SettingRow("Dashscape also saves by itself", "After every change. The version before is kept too, in case the power cuts out.") { HelmIcon(Icon.Check, t().colors.primary, 34.dp, Modifier.padding(end = 6.dp), "Ready") } }
            }
        }
    }
}

@Composable
private fun BigAction(icon: Icon, title: String, detail: String, action: String, onClick: () -> Unit) = Column(Modifier.fillMaxWidth().pane().padding(26.dp), Arrangement.spacedBy(8.dp)) {
    HelmIcon(icon, t().colors.primary, 52.dp)
    HText(title, t().title(30.sp), Modifier.padding(top = 10.dp)); HText(detail, t().label(20.sp), Modifier.heightIn(min = 56.dp), maxLines = 3)
    PillButton(action, Modifier.padding(top = 6.dp).fillMaxWidth(), primary = true, onClick = onClick)
}

/** What Dashscape opens on, how large everything is, and where things sit. */
@Composable
private fun HomePage(config: HelmConfig, form: FormFactor, a: SettingsActions) {
    Column(Modifier.fillMaxWidth().pane().padding(22.dp), Arrangement.spacedBy(14.dp)) {
        HText("Dashscape opens on", t().title(28.sp))
        OpenOn(config) { s -> a.change { it.copy(openOn = s) } }
    }
    Halves({
        Group("Sizes") {
            // Steps, not a slider: everything on screen changes size, so a slider would move under the finger.
            fun by(v: Float, by: Int, from: Int, to: Int) = ((v * 100).roundToInt() + by).coerceIn(from, to) / 100f
            fun tweak(f: (com.helm.launcher.data.ThemeTweaks) -> com.helm.launcher.data.ThemeTweaks) = a.change { it.copy(tweaks = f(it.tweaks)) }
            fun text(n: Int) = tweak { it.copy(textScale = by(it.textScale, n, 60, 140)) }
            fun icons(n: Int) = tweak { it.copy(iconScale = by(it.iconScale, n, 60, 140)) }
            fun all(n: Int) = a.change { it.copy(uiScale = by(it.uiScale, n, 60, 160)) }
            Stepper("Text size", null, "${(config.tweaks.textScale * 100).roundToInt()}%", { text(-5) }) { text(5) }
            Stepper("Icon size", null, "${(config.tweaks.iconScale * 100).roundToInt()}%", { icons(-5) }) { icons(5) }
            Stepper("Button size", "Panels and everything on them", "${(config.uiScale * 100).roundToInt()}%", { all(-5) }) { all(5) }
        }
        Group("Seat and menu") {
            Pick("Driver's side", listOf(Side.Left to "Left", Side.Right to "Right"), config.driverSide) { s -> a.change { it.copy(driverSide = s) } }
            if (form != FormFactor.Portrait && t().look.cabin == com.helm.launcher.theme.CabinStyle.Console) Pick(
                "Side of the menu bar", listOf(DockPlace.DriverSide to "Next to me", DockPlace.PassengerSide to "Far side", DockPlace.Bottom to "Bottom"), config.dockPlace,
            ) { p -> a.change { it.copy(dockPlace = p) } }
            val how = "Press and hold an icon in the bar, then slide it to its new place"
            if (config.barOrder.isEmpty()) SettingRow("Menu bar", how) {} else Link("Menu bar", how, "Usual order") { a.change { it.copy(barOrder = emptyList()) } }
        }
    }) {
        Group("Screen") {
            Pick("Language", Language.entries.map { it to it.label }, config.language) { l -> a.change { it.copy(language = l) } }
            ToggleRow("Hide Android's bars", "Swipe from the edge to bring them back", config.hideSystemBars) { on -> a.change { it.copy(hideSystemBars = on) } }
        }
        Group("Movement") {
            Pick("Animations", Motion.entries.map { it to it.title }, config.motion, when (config.motion) {
                Motion.Full -> "Everything glides and fades"
                Motion.Less -> "The map and the dials move once a second"
                Motion.Off -> "Everything is drawn flat and stands still. The fastest."
            }) { m -> a.change { it.moving(m) } }
            ToggleRow("Welcome", "Dashscape's opening with music when a drive begins. A tap skips it.", config.welcome) { on -> a.change { it.copy(welcome = on) } }
            Link("See the welcome", null, "Play", onClick = a::playWelcome)
            Link("Speed check", "Ten seconds, to see what suits this unit", "Check", onClick = a::checkSpeed)
        }
    }
    Group("Your board") {
        Column(Modifier.padding(12.dp)) { PresetGallery(form, config) { a.applyPreset(it) } }
        Link("Arrange it yourself", "Or press and hold the board", "Edit", onClick = a::editLayout)
        ToggleRow("Lock the board", "A bump in the road can't start editing", config.lockLayout) { on -> a.change { it.copy(lockLayout = on) } }
    }
}

@Composable
private fun DrivingPage(config: HelmConfig, access: Access, a: SettingsActions) {
    Halves({
        Column(Modifier.fillMaxWidth().pane().padding(20.dp), Arrangement.spacedBy(14.dp), Alignment.CenterHorizontally) {
            LimitDial(config, a)
            Segments(SpeedUnit.entries.map { it to it.label }, config.speedUnit) { u -> a.change { it.copy(speedUnit = u, speedAlert = 0) } }
        }
        Group("Speed") {
            ToggleRow("Beep when I pass it", "Once each time", config.speedAlertSound) { on -> a.change { it.copy(speedAlertSound = on) } }
            Stepper("Match my dashboard", "Car speedometers read a little high", if (config.speedCorrection > 0) "+${config.speedCorrection}" else "${config.speedCorrection}", { a.change { it.copy(speedCorrection = (it.speedCorrection - 1).coerceAtLeast(-10)) } }) {
                a.change { it.copy(speedCorrection = (it.speedCorrection + 1).coerceAtMost(10)) }
            }
        }
        Group("Clock and weather") {
            ToggleRow("24-hour clock", null, config.clock24h) { on -> a.change { it.copy(clock24h = on) } }
            ToggleRow("Weather", null, config.weatherEnabled) { on -> a.change { it.copy(weatherEnabled = on) } }
            ToggleRow("Fahrenheit", null, config.fahrenheit) { on -> a.change { it.copy(fahrenheit = on) } }
        }
    }) {
        Group("On the road") {
            ToggleRow("Speed limit of the road", "A sign beside your speed, where the map knows it", config.roadLimits) { on -> a.change { it.copy(roadLimits = on) } }
            ToggleRow("Speed cameras", "Not allowed in every country", config.cameras) { on -> a.change { it.copy(cameras = on) } }
            Pick("Remind me to take a break", listOf(0 to "Off", 60 to "1 h", 120 to "2 h", 180 to "3 h"), config.breakAfter) { m -> a.change { it.copy(breakAfter = m) } }
            Pick("Louder at speed", listOf(0 to "Off", 1 to "A little", 2 to "Medium", 3 to "A lot"), config.speedVolume) { i -> a.change { it.copy(speedVolume = i) } }
        }
        Group("Safety") {
            ToggleRow("Lock fiddly things", "Settings, editing and the keyboard wait until you stop", config.simplifyWhileMoving) { on -> a.change { it.copy(simplifyWhileMoving = on) } }
            if (access.feels) {
                ToggleRow("Notice a crash", "Asks if you are all right. It never calls by itself.", config.crashWatch) { on -> a.change { it.copy(crashWatch = on) } }
                if (config.crashWatch) Link("New and not proven on the road", "A very deep pothole may set it off, and it can miss a real crash. Never rely on it alone.", "Try it", onClick = a::tryCrash)
            } else SettingRow("Notice a crash", "This unit has no sensor that can feel one")
            ToggleRow("Keep counting the trip in other apps", null, config.backgroundTrip) { on -> a.change { it.copy(backgroundTrip = on) } }
        }
        Group { Fold("What goes online for this",
            "Weather: your position, rounded to about 1 km, goes to open-meteo.com. No account needed.",
            "Limits and cameras: the area you are in goes to overpass-api.de, about 5 km wide. Never your exact position. Many roads in India aren't on the map yet, and then nothing is shown.",
            "Louder at speed stays on the unit. The volume you choose is the starting point.",
        ) }
    }
}

/** The speed to be warned at, set on the instrument it belongs to. */
@Composable
private fun LimitDial(config: HelmConfig, a: SettingsActions) {
    val c = t().colors
    val v = config.speedAlert
    fun down() = a.change { it.copy(speedAlert = (it.speedAlert - 5).let { n -> if (n < 20) 0 else n }) }
    fun up() = a.change { it.copy(speedAlert = if (it.speedAlert == 0) 60 else (it.speedAlert + 5).coerceAtMost(200)) }
    HText("Warn me above", t().title(26.sp))
    Row(Modifier.fillMaxWidth(), Arrangement.SpaceEvenly, Alignment.CenterVertically) {
        IconButton(Icon.Minus, "Warn me above: less", size = 72.dp, iconSize = 32.dp, fill = c.text.copy(alpha = 0.07f), onClick = ::down)
        Box(Modifier.size(214.dp).drawWithCache {
            val w = 10.dp.toPx()
            val o = Offset(size.width / 2, size.height / 2)
            val rad = size.width / 2 - w
            val box = Size(rad * 2, rad * 2)
            onDrawBehind {
                drawArc(c.text.copy(alpha = 0.12f), 135f, 270f, false, o - Offset(rad, rad), box, style = Stroke(w, cap = StrokeCap.Round))
                if (v > 0) {
                    val at = 270f * v / 200f
                    drawArc(c.primary, 135f, at, false, o - Offset(rad, rad), box, style = Stroke(w, cap = StrokeCap.Round))
                    drawArc(c.danger, 135f + at, 270f - at, false, o - Offset(rad, rad), box, alpha = 0.55f, style = Stroke(w * 0.4f, cap = StrokeCap.Round))
                }
                for (i in 0..20) { val e = 135f + 13.5f * i; val long = i % 5 == 0; drawLine(c.muted.copy(alpha = if (long) 0.8f else 0.35f), polar(o, rad - w * 1.3f, e), polar(o, rad - w * if (long) 2.3f else 1.8f, e), 1.5f.dp.toPx()) }
            }
        }, Alignment.Center) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                if (v == 0) HText("Off", t().title(48.sp, c.muted)) else { Plain("$v", t().number(66.sp)); HText(config.speedUnit.label, t().label(19.sp)) }
            }
        }
        IconButton(Icon.Plus, "Warn me above: more", size = 72.dp, iconSize = 32.dp, fill = c.text.copy(alpha = 0.07f), onClick = ::up)
    }
}

@Composable
private fun PlacesPage(config: HelmConfig, access: Access, appName: (String?) -> String?, a: SettingsActions, offline: Offline) {
    val c = t().colors
    // Home and work are what this page is for, so they are doors, not lines.
    Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(14.dp)) {
        listOf(Icon.Home to "Home", Icon.Work to "Work").forEachIndexed { i, (icon, name) ->
            val p = config.places.getOrNull(i)?.takeIf { it.isSet }
            Column(Modifier.weight(1f).tap(name, onClick = a::editPlaces).pane().padding(20.dp), Arrangement.spacedBy(4.dp)) {
                HelmIcon(icon, if (p == null) c.muted else c.primary, 40.dp)
                Plain(p?.let { Words.name(it.name) } ?: Words.tr(name), t().title(28.sp), Modifier.padding(top = 10.dp))
                Plain(p?.query?.ifBlank { null } ?: Words.tr(if (p == null) "Tap to add" else "Saved"), t().label(19.sp), maxLines = 1)
            }
        }
    }
    Halves({
        Group("Guidance") {
            Link("Navigation app", appName(config.navApp) ?: Words.tr("Dashscape's own map"), "Choose", plain = true, onClick = a::pickNavApp)
            if (config.navApp != null) ToggleRow("Stay in Dashscape", "It guides from behind, and its turns show here", config.stayOnTop) { on -> a.change { it.copy(stayOnTop = on) } }
            if (config.navApp != null && config.stayOnTop && !access.media && !access.mediaBlocked) Link("Dashscape can't see its turns yet", "Allow music, calls and messages first. That is how the turns reach Dashscape.", "Allow", urgent = true, onClick = a::requestMedia)
            ToggleRow("Spoken turns", "Lowers the music for a moment", config.voice) { on -> a.change { it.copy(voice = on) } }
            // Another navigation app has its own switch for this.
            if (config.navApp == null) ToggleRow("Avoid tolls", "Can be much longer", config.avoidTolls) { on -> a.change { it.copy(avoidTolls = on) } }
        }
        Group("Places") {
            Link("Saved places", config.places.filter { it.isSet }.joinToString { Words.name(it.name) }.ifEmpty { Words.tr("None yet") }, "Edit", plain = true, onClick = a::editPlaces)
            if (config.recent.isEmpty()) SettingRow("Recent places", "None yet") else Link("Recent places", config.recent.joinToString { it.name }, "Clear", plain = true) { a.change { it.copy(recent = emptyList()) } }
        }
    }) {
        Group("The map") {
            ToggleRow("Download the map", "Off, only saved areas show", config.mapOnline) { on -> a.change { it.copy(mapOnline = on) } }
            SavedArea(offline, a)
        }
        Group { Fold("What goes online for this",
            "The streets around you come from openfreemap.org and stay on the unit.",
            "When you search, the text and your rough position go to photon.komoot.io. When you ask for a route, its start and end go to project-osrm.org. Nothing else is sent, and there is no account.",
            "Avoiding tolls asks valhalla1.openstreetmap.de for the route instead.",
            "With music and notification access allowed, Dashscape also shows the next turn from Google Maps, Waze, OsmAnd and others.",
        ) }
    }
}

@Composable
private fun TalkPage(config: HelmConfig, access: Access, a: SettingsActions) {
    val c = t().colors
    val extra = a.wakeExtra
    val wake = config.wake && extra?.ready == true
    val called = config.wakeName.ifEmpty { CallName.OURS }
    Row(Modifier.fillMaxWidth().pane().padding(24.dp), Arrangement.spacedBy(26.dp), Alignment.CenterVertically) {
        Box(Modifier.size(132.dp).tap("Talk", CircleShape, onClick = if (access.mic) a::talk else a::requestMic).drawBehind {
            val r = size.minDimension / 2
            if (!c.isLight) drawCircle(Brush.radialGradient(listOf(c.primary.copy(alpha = 0.34f), Color.Transparent), radius = r * 1.25f), r * 1.25f)
            drawCircle(c.primary, r * 0.74f); drawCircle(c.primary.copy(alpha = 0.45f), r * 0.92f, style = Stroke(2.dp.toPx()))
        }, Alignment.Center) { HelmIcon(Icon.Mic, c.onPrimary, 56.dp) }
        Column(Modifier.weight(1f), Arrangement.spacedBy(6.dp)) {
            HText(if (!access.mic) "The microphone is off" else if (wake) "Say \"Hey $called\"" else "Tap and say what you want", t().title(32.sp), maxLines = 2)
            HText(if (!access.mic) "Tap the microphone to allow it" else if (wake) "In any app, in English, a little slowly" else "The same button is in the menu bar on every screen", t().label(20.sp), maxLines = 2)
        }
    }
    Halves({
        Group("Hands-free") {
            if (extra?.ready == true) {
                ToggleRow("Hey $called", "Works in any app", wake && access.mic, onChange = a::wake)
                Link("Your own name", if (config.wakeName.isEmpty()) "Call it what you like" else "\"Hey Dashscape\" works too", "Change", onClick = a::nameIt)
                if (config.wakeName.isNotEmpty()) Link("Teach it my voice", if (config.wakeTaught.isEmpty()) "Say \"Hey $called\" 3 times, so it knows how you say it" else "It knows how you say \"Hey $called\". Do it again if it misses you.", if (config.wakeTaught.isEmpty()) "Start" else "Again", urgent = config.wakeTaught.isEmpty(), onClick = a::teachIt)
            }
            else if (extra != null) SettingRow("Hey Dashscape", "One extra download of ${extra.megabytes} MB") {
                if (extra.busy) PillButton("${((extra.part ?: 0f) * 100).toInt()}%", onClick = a::getWake) else PillButton("Download", icon = Icon.Save, primary = true, onClick = a::getWake)
            }
            if (wake && !access.onTop) Link("Dashscape can't come to the front yet", "Allow it to appear on top, or \"Hey Dashscape\" only works while Dashscape is on the screen.", "Allow", urgent = true, onClick = a::requestOnTop)
            ToggleRow("Call without a second tap", "Emergency numbers always wait for your tap", config.callNow, onChange = a::allowCalls)
            Pick("I speak", Language.entries.map { it to if (it == Language.Auto) "Same as the screen" else it.label }, config.talkIn) { l -> a.change { it.copy(talkIn = l) } }
        }
        Group { if (BuildConfig.PLAY) Fold("Who hears you",
            "What you say after you tap goes to the speech service on this unit, usually Google's, which may use the internet. Dashscape works out the meaning by itself and keeps nothing.",
            "A voice button on the steering wheel works too, if your unit lets you choose Dashscape for it.",
        ) else Fold("Who hears you",
            "\"Hey Dashscape\" keeps the microphone on, and Android shows its sign for that. The sound never leaves this unit and nothing is kept.",
            "What you say after it goes to the speech service on this unit, usually Google's, which may use the internet. Dashscape works out the meaning by itself and keeps nothing.",
            "A voice button on the steering wheel works too, if your unit lets you choose Dashscape for it.",
        ) }
    }) {
        Group("Things you can say") { Butler.HINTS.forEach { h -> Plain("“" + Words.tr(h) + "”", t().body(21.sp), Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 11.dp), maxLines = 2) } }
    }
}

/** Google Play wants it inside the app too. */
private const val PRIVACY = "dashscape.pages.dev/privacy"

@Composable
private fun SystemPage(config: HelmConfig, access: Access, a: SettingsActions, update: Update?, version: String) {
    val steps = access.steps()
    val on = steps.count { it }
    if (update != null) Group { SettingRow("Dashscape ${update.version} is out", "Your setup, places and songs stay") { PillButton("Get it", icon = Icon.Save, primary = true, onClick = a::getUpdate) } }
    Row(Modifier.fillMaxWidth().pane().padding(24.dp), Arrangement.spacedBy(26.dp), Alignment.CenterVertically) {
        CountRing(on, steps.size, 112.dp)
        Column(Modifier.weight(1f), Arrangement.spacedBy(4.dp)) {
            HText(if (on == steps.size) "Everything is on" else "$on of ${steps.size} switched on", t().title(32.sp))
            HText(if (on == steps.size) "Dashscape has all it needs from this unit" else "Each one below opens an Android screen. Everything it reads stays on the unit.", t().label(20.sp), maxLines = 2)
        }
    }
    Halves({
        Group("What Dashscape may use") {
            Status("Open with the car", if (access.home) null else "The factory launcher still opens first", access.home, "Set as home", a::requestHome)
            Status("Location", if (access.location) null else "For speed, trip, compass and sunset", access.location, "Allow", a::requestLocation)
            if (access.mediaBlocked) SettingRow("Music, calls and messages", if (BuildConfig.LIGHT) "The light Dashscape leaves this out. The play buttons still work." else "This unit's Android version doesn't offer it. The play buttons still work.")
            else Status("Music, calls and messages", if (access.media) null else "Shows what is playing and who is calling", access.media, "Allow", a::requestMedia)
            Status("Microphone", if (access.mic) null else "Needed so Dashscape can hear you", access.mic, "Allow", a::requestMic)
            Status("Appear on top", if (access.onTop) null else "For the button that brings you back", access.onTop, "Allow", a::requestOnTop)
            Status("Screen brightness", if (access.brightness) null else "The slider only dims Dashscape for now", access.brightness, "Allow", a::requestBrightness)
            if (!access.media && !access.mediaBlocked) Fold("A switch is greyed out", "Open Android's app info for Dashscape, tap the three dots, then \"Allow restricted settings\".")
        }
    }) {
        Group("Your unit") {
            Link("The unit's own sound screen", null, "Open", onClick = a::openSound)
            Link("Car settings", null, "Open", onClick = a::openCarSettings)
            Link("Android settings", null, "Open", onClick = a::openAndroidSettings)
        }
        Group("Dashscape") {
            Link("Setup guide", null, "Start", onClick = a::rerunSetup)
            if (BuildConfig.PLAY) {
                val web = androidx.compose.ui.platform.LocalUriHandler.current
                Link("Privacy", PRIVACY, "Open") { runCatching { web.openUri("https://$PRIVACY/") } }
            }
            if (BuildConfig.PLAY) { if (version.isNotEmpty()) SettingRow(Words.tr("Version") + " " + version, null, plain = true) } else ToggleRow("Update by itself", "Looks at github.com and downloads the new one, about 3 MB. You tap once to install it.", config.updateNews) { v -> a.change { it.copy(updateNews = v) } }
            if (!BuildConfig.PLAY && version.isNotEmpty()) Link(Words.tr("Version") + " " + version, when {
                update != null -> Words.tr("Dashscape ${update.version} is out")
                a.news == News.Latest -> Words.tr("This is the newest one")
                a.news == News.NoInternet -> Words.tr("GitHub didn't answer. Dashscape keeps trying.")
                else -> null
            }, if (a.news == News.Looking) "Looking…" else "Check now", plain = true, onClick = a::checkUpdate)
        }
    }
}

@Composable
fun OpenOn(config: HelmConfig, onPick: (Space) -> Unit) = listOf(Space.Map to Icon.Navigate, Space.Music to Icon.Music, Space.Phone to Icon.Phone, Space.Board to Icon.Widgets).let { l ->
    Segments(l.map { it.first to it.first.title }, config.openOn, icons = l.map { it.second }, onPick = onPick)
}

/** The streets around the car, kept for good. Saving goes on while other screens are open. */
@Composable
private fun SavedArea(o: Offline, a: SettingsActions) {
    val mb = "${(o.bytes / 1_048_576.0).roundToInt().coerceAtLeast(1)} MB"
    SettingRow("Streets without internet", when {
        o.running -> "Saving ${o.done * 100 / o.total}%. You can leave this page."
        o.missed > 0 -> "Some streets are missing. Check your internet, then save the area again."
        o.bytes > 0 -> "$mb saved on this unit"
        else -> "Saves the map around where you are now"
    }) { if (o.running) PillButton("Cancel", onClick = a::stopArea) else if (o.bytes > 0) PillButton("Delete", danger = true, onClick = a::deleteArea) }
    if (!o.running) Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp), Arrangement.spacedBy(10.dp)) { listOf(10, 25, 50).forEach { km -> PillButton("$km km", Modifier.weight(1f), onClick = { a.saveArea(km) }) } }
}

@Composable
private fun t() = LocalHelm.current

@Composable
private fun Status(title: String, detail: String?, ok: Boolean, action: String, onClick: () -> Unit) =
    if (ok) SettingRow(title, detail) { HelmIcon(Icon.Check, t().colors.primary, 34.dp, Modifier.padding(end = 6.dp), "Ready") } else Link(title, detail, action, urgent = false, onClick = onClick)

@Composable
internal fun Stepper(title: String, detail: String?, value: String, down: () -> Unit, up: () -> Unit) = SettingRow(title, detail) { Steps(title, value, down, up) }
