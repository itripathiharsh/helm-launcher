package com.helm.launcher.ui

import com.helm.launcher.BuildConfig
import com.helm.launcher.data.Words
import com.helm.launcher.system.Health
import com.helm.launcher.system.Update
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.selected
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
    fun openCarSettings()
    fun openAndroidSettings()
    fun exportBackup()
    fun importBackup()
    fun rerunSetup()
    fun saveArea(km: Int) = Unit
    fun stopArea() = Unit
    fun deleteArea() = Unit
    fun getUpdate() = Unit
    fun checkSpeed() = Unit
    /** Whether the "Hey Dashscape" extra is here. Null when this unit can't run it. */
    val wakeExtra: Extra? get() = Extra(ready = true)
    fun getWake() = Unit
    /** Whether CarReadout is installed. Null when this unit can't run it. */
    val hasReadout: Boolean? get() = null
    /** Opens it, or tells about it when it isn't there yet. */
    fun readout() = Unit
}

@Composable
fun SettingsScreen(
    page: SettingsPage, onPage: (SettingsPage) -> Unit, config: HelmConfig, form: FormFactor, night: Boolean, moving: Boolean, access: Access,
    appName: (String?) -> String?, actions: SettingsActions, offline: Offline = Offline(), update: Update? = null, version: String = "", trips: List<Drive> = emptyList(), health: Health = Health(), onClose: () -> Unit,
) = BoxWithConstraints(Modifier.fillMaxSize()) {
    val twoPane = maxWidth > 860.dp
    Column(Modifier.fillMaxSize().padding(horizontal = 20.dp, vertical = 8.dp)) {
        PanelHeader("Settings", onClose)
        if (moving) return@Column Parked()
        if (twoPane) Row(Modifier.fillMaxSize(), Arrangement.spacedBy(24.dp)) {
            Column(Modifier.width(250.dp).fillMaxHeight().verticalScroll(rememberScrollState()), Arrangement.spacedBy(4.dp)) {
                SettingsPage.entries.forEach { Tab(it, it == page, Modifier.fillMaxWidth()) { onPage(it) } }
            }
            Body(page, config, form, night, access, appName, actions, offline, update, version, trips, health, Modifier.weight(1f))
        } else {
            Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), Arrangement.spacedBy(8.dp)) {
                SettingsPage.entries.forEach { Tab(it, it == page, Modifier) { onPage(it) } }
            }
            Body(page, config, form, night, access, appName, actions, offline, update, version, trips, health, Modifier.weight(1f))
        }
    }
}

@Composable
private fun Parked() = Column(Modifier.fillMaxSize(), Arrangement.spacedBy(16.dp, Alignment.CenterVertically), Alignment.CenterHorizontally) {
    val t = LocalHelm.current
    HelmIcon(Icon.Lock, t.colors.primary, 72.dp)
    HText("Settings open when you stop", t.title(32.sp))
    HText("Once parked, you can switch this off under Driving.", t.body(color = t.colors.muted), align = TextAlign.Center, maxLines = 2)
}

@Composable
private fun Tab(page: SettingsPage, on: Boolean, modifier: Modifier, onClick: () -> Unit) {
    val t = LocalHelm.current
    val c = t.colors
    Row(
        modifier.heightIn(min = Touch).tap(page.title, onClick = onClick).face(if (on) c.surfaceHigh else c.surfaceHigh.copy(alpha = 0f))
            .semantics { selected = on }.padding(horizontal = 16.dp),
        Arrangement.spacedBy(16.dp), Alignment.CenterVertically,
    ) {
        HelmIcon(page.icon, if (on) c.primary else c.muted, 30.dp)
        HText(page.title, t.body(color = if (on) c.text else c.muted))
    }
}

@Composable
private fun Body(
    page: SettingsPage, config: HelmConfig, form: FormFactor, night: Boolean, access: Access, appName: (String?) -> String?, a: SettingsActions, offline: Offline, update: Update?, version: String, trips: List<Drive>, health: Health, modifier: Modifier,
) = key(page) {
    Column(modifier.fillMaxHeight().verticalScroll(rememberScrollState()).padding(bottom = 32.dp), Arrangement.spacedBy(6.dp)) {
        when (page) {
            SettingsPage.Look -> AppearancePage(config, night, a::pickWallpaper, a::change)

            SettingsPage.Layout -> {
                SectionTitle("Dashscape opens on")
                OpenOn(config) { s -> a.change { it.copy(openOn = s) } }
                SectionTitle("Your board")
                PresetGallery(form, config) { a.applyPreset(it) }
                SettingRow("Arrange it yourself", "Move, resize, add and remove widgets. You can also press and hold the board.") { PillButton("Edit", icon = Icon.Edit, onClick = a::editLayout) }
                ToggleRow("Lock the board", "Press and hold does nothing, so a bump in the road can't start editing", config.lockLayout) { on -> a.change { it.copy(lockLayout = on) } }
                SectionTitle("Driver's side")
                ChoiceRow {
                    Choice("Driver on the left", config.driverSide == Side.Left) { a.change { it.copy(driverSide = Side.Left) } }
                    Choice("Driver on the right", config.driverSide == Side.Right) { a.change { it.copy(driverSide = Side.Right) } }
                }
                if (form != FormFactor.Portrait) {
                    SectionTitle("Menu bar")
                    if (LocalHelm.current.look.cabin != com.helm.launcher.theme.CabinStyle.Console) HText("The theme you use now has its own place for it", LocalHelm.current.label(), Modifier.padding(horizontal = 12.dp), maxLines = 2)
                    ChoiceRow {
                        Choice("Next to me", config.dockPlace == DockPlace.DriverSide) { a.change { it.copy(dockPlace = DockPlace.DriverSide) } }
                        Choice("Far side", config.dockPlace == DockPlace.PassengerSide) { a.change { it.copy(dockPlace = DockPlace.PassengerSide) } }
                        Choice("Bottom", config.dockPlace == DockPlace.Bottom) { a.change { it.copy(dockPlace = DockPlace.Bottom) } }
                    }
                }
                SectionTitle("Language")
                ChoiceRow { Language.entries.forEach { l -> Choice(l.label, config.language == l) { a.change { it.copy(language = l) } } } }
                SectionTitle("Screen")
                // Steps, not a slider: everything on screen changes size, so a slider would move under the finger.
                fun resize(by: Int) = a.change { it.copy(uiScale = ((it.uiScale * 100).roundToInt() + by).coerceIn(80, 160) / 100f) }
                Stepper("Button size", "Bigger is easier to hit, smaller fits more", "${(config.uiScale * 100).roundToInt()}%", { resize(-5) }) { resize(5) }
                ToggleRow("Hide Android's bars", "Uses the whole screen. Swipe from the edge to bring them back.", config.hideSystemBars) { on -> a.change { it.copy(hideSystemBars = on) } }
                SectionTitle("Animations")
                ChoiceRow { Motion.entries.forEach { m -> Choice(m.title, config.motion == m) { a.change { it.moving(m) } } } }
                HText(when (config.motion) {
                    Motion.Full -> "Everything glides and fades."
                    Motion.Less -> "The map and the dials move once a second. Buttons still react softly."
                    Motion.Off -> "Nothing moves by itself, and everything is drawn flat. The fastest Dashscape can be."
                }, t().body(20.sp, t().colors.muted), Modifier.padding(horizontal = 12.dp), maxLines = 3)
                SettingRow("Speed check", "Turns the map for ten seconds and counts the pictures") { PillButton("Check", icon = Icon.Gauge, onClick = a::checkSpeed) }
            }

            SettingsPage.Driving -> {
                SectionTitle("Speed")
                ChoiceRow {
                    SpeedUnit.entries.forEach { u -> Choice(u.label, config.speedUnit == u) { a.change { it.copy(speedUnit = u, speedAlert = 0) } } }
                }
                Stepper("Warn me above", "The speed turns red and shows your limit", if (config.speedAlert == 0) "Off" else "${config.speedAlert} ${config.speedUnit.label}", { a.change { it.copy(speedAlert = (it.speedAlert - 5).let { v -> if (v < 20) 0 else v }) } }) {
                    a.change { it.copy(speedAlert = if (it.speedAlert == 0) 60 else (it.speedAlert + 5).coerceAtMost(200)) }
                }
                ToggleRow("Beep when I pass it", "Once each time, not over and over", config.speedAlertSound) { on -> a.change { it.copy(speedAlertSound = on) } }
                Stepper("Match my dashboard", "Car speedometers read a little high. Add the difference here.", if (config.speedCorrection > 0) "+${config.speedCorrection}" else "${config.speedCorrection}", { a.change { it.copy(speedCorrection = (it.speedCorrection - 1).coerceAtLeast(-10)) } }) {
                    a.change { it.copy(speedCorrection = (it.speedCorrection + 1).coerceAtMost(10)) }
                }
                SectionTitle("On the road")
                ToggleRow("Speed limit of the road", "Shown as a sign beside your speed. Many roads in India aren't on the map yet, and then nothing is shown.", config.roadLimits) { on -> a.change { it.copy(roadLimits = on) } }
                ToggleRow("Speed cameras", "Says when one is ahead. Only knows the ones people have put on the map. Not allowed in every country.", config.cameras) { on -> a.change { it.copy(cameras = on) } }
                if (config.roadLimits || config.cameras) HText("For this, the area you are in goes to overpass-api.de, about 5 km wide. Never your exact position.", t().label(), Modifier.padding(horizontal = 12.dp), maxLines = 3)
                SettingRow("Time for a break", "Dashscape speaks up when you have driven this long without a stop of 15 minutes")
                ChoiceRow { listOf(0 to "Off", 60 to "1 h", 120 to "2 h", 180 to "3 h").forEach { (m, s) -> Choice(s, config.breakAfter == m) { a.change { it.copy(breakAfter = m) } } } }
                SettingRow("Louder at speed", "The music goes up as the road gets louder, and down again when you slow. The volume you choose stays the starting point.")
                ChoiceRow { listOf("Off", "A little", "Medium", "A lot").forEachIndexed { i, s -> Choice(s, config.speedVolume == i) { a.change { it.copy(speedVolume = i) } } } }
                if (access.feels) {
                    ToggleRow("Notice a crash", "After a hard knock and a sudden stop, Dashscape asks if you are all right. Without an answer the emergency page opens. Dashscape never calls by itself.", config.crashWatch) { on -> a.change { it.copy(crashWatch = on) } }
                    if (config.crashWatch) SettingRow("New and not proven on the road", "A very deep pothole may set it off, and it can miss a real crash. Never rely on it alone.") { PillButton("Try it", onClick = a::tryCrash) }
                } else SettingRow("Notice a crash", "This unit has no sensor that can feel one")
                SectionTitle("While moving")
                ToggleRow("Lock fiddly things", "Settings, editing and the keyboard wait until you stop", config.simplifyWhileMoving) { on -> a.change { it.copy(simplifyWhileMoving = on) } }
                ToggleRow("Keep counting the trip in other apps", "Shows a small notification while it records", config.backgroundTrip) { on -> a.change { it.copy(backgroundTrip = on) } }
                SectionTitle("Clock and weather")
                ToggleRow("24-hour clock", null, config.clock24h) { on -> a.change { it.copy(clock24h = on) } }
                ToggleRow("Weather", "Sends your position, rounded to about 1 km, to open-meteo.com. No account needed.", config.weatherEnabled) { on -> a.change { it.copy(weatherEnabled = on) } }
                ToggleRow("Fahrenheit", null, config.fahrenheit) { on -> a.change { it.copy(fahrenheit = on) } }
            }

            SettingsPage.Places -> {
                SettingRow("Navigation app", appName(config.navApp) ?: Words.tr("Dashscape's own map, with spoken turns"), plain = true) { PillButton("Choose", onClick = a::pickNavApp) }
                SettingRow("Saved places", config.places.filter { it.isSet }.joinToString { Words.name(it.name) }.ifEmpty { Words.tr("Add home and work to start navigating in one tap") }, plain = true) { PillButton("Edit", icon = Icon.Edit, onClick = a::editPlaces) }
                if (config.navApp != null) ToggleRow("Stay in Dashscape", "The other app guides behind Dashscape, and Dashscape shows its turns. Off, it stays in front.", config.stayOnTop) { on -> a.change { it.copy(stayOnTop = on) } }
                if (config.navApp != null && config.stayOnTop && !access.media && !access.mediaBlocked) SettingRow("Dashscape can't see its turns yet", "Allow music, calls and messages first. That is how the turns reach Dashscape.") { PillButton("Allow", primary = true, onClick = a::requestMedia) }
                ToggleRow("Spoken turns", "Uses the voice already on your unit and lowers the music for a moment", config.voice) { on -> a.change { it.copy(voice = on) } }
                // Another navigation app has its own switch for this.
                if (config.navApp == null) ToggleRow("Avoid tolls", "Asks valhalla1.openstreetmap.de for the route instead. It can be much longer.", config.avoidTolls) { on -> a.change { it.copy(avoidTolls = on) } }
                ToggleRow("Download the map", "Gets the streets around you from openfreemap.org and keeps them on the unit. Off, only saved areas show.", config.mapOnline) { on -> a.change { it.copy(mapOnline = on) } }
                SavedArea(offline, a)
                SettingRow("Recent places", if (config.recent.isEmpty()) Words.tr("None yet") else config.recent.joinToString { it.name }, plain = true) { if (config.recent.isNotEmpty()) PillButton("Clear") { a.change { it.copy(recent = emptyList()) } } }
                HText("When you search, the text and your rough position go to photon.komoot.io. When you ask for a route, its start and end go to project-osrm.org. Nothing else is sent, and there is no account.", t().label(), Modifier.padding(12.dp), maxLines = 5)
                HText("With music and notification access allowed, Dashscape also shows the next turn from Google Maps, Waze, OsmAnd and others.", t().label(), Modifier.padding(12.dp), maxLines = 4)
            }

            SettingsPage.Talk -> {
                val extra = a.wakeExtra
                val wake = config.wake && extra?.ready == true
                Status("Microphone", if (!access.mic) "Needed so Dashscape can hear you" else if (wake) "Dashscape waits for \"Hey Dashscape\"" else "Dashscape listens only after you tap the microphone", access.mic, "Allow", a::requestMic)
                if (extra?.ready == true) ToggleRow("Hey Dashscape", "Say it in any app: Dashscape comes back to the front and listens. Say it in English, a little slowly.", wake && access.mic, onChange = a::wake)
                else if (extra != null) SettingRow("Hey Dashscape", "Say it in any app: Dashscape comes back to the front and listens. Needs an extra download of ${extra.megabytes} MB, once.") {
                    if (extra.busy) PillButton("${((extra.part ?: 0f) * 100).toInt()}%", onClick = a::getWake) else PillButton("Download", icon = Icon.Save, primary = true, onClick = a::getWake)
                }
                if (wake) HText("The microphone stays on, and Android shows its sign for that. The sound never leaves this unit and nothing is kept.", t().label(), Modifier.padding(horizontal = 12.dp), maxLines = 3)
                if (wake && !access.onTop) SettingRow("Dashscape can't come to the front yet", "Allow it to appear on top, or \"Hey Dashscape\" only works while Dashscape is on the screen.") { PillButton("Allow", primary = true, onClick = a::requestOnTop) }
                SettingRow("Try it", "Tap the microphone in the menu bar on any screen, then say what you want") { PillButton("Talk", icon = Icon.Mic, primary = true, onClick = a::talk) }
                SectionTitle("I speak")
                ChoiceRow { Language.entries.forEach { l -> Choice(if (l == Language.Auto) "Same as the screen" else l.label, config.talkIn == l) { a.change { it.copy(talkIn = l) } } } }
                ToggleRow("Call without a second tap", "\"Call Mum\" rings at once. Emergency numbers always wait for your tap.", config.callNow, onChange = a::allowCalls)
                SectionTitle("Things you can say")
                Butler.HINTS.chunked(2).forEach { two -> Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp), Arrangement.spacedBy(16.dp)) { two.forEach { h -> Plain("“" + Words.tr(h) + "”", t().body(21.sp), Modifier.weight(1f).padding(vertical = 5.dp), maxLines = 2) } } }
                HText("What you say goes to the speech service on this unit, usually Google's, which may use the internet. Dashscape works out the meaning by itself and keeps nothing.", t().label(), Modifier.padding(12.dp), maxLines = 4)
                HText("A voice button on the steering wheel works too, if your unit lets you choose Dashscape for it.", t().label(), Modifier.padding(12.dp), maxLines = 3)
            }

            SettingsPage.Car -> CarPage(config, trips, a, health)

            SettingsPage.Apps -> {
                ToggleRow("Dashscape button over other apps", "A small round button that brings you back here. Drag it out of the way, or hold it to talk.", config.backButton) { on -> a.change { it.copy(backButton = on) } }
                if (config.backButton && !access.onTop) SettingRow("The button can't show yet", "Allow Dashscape to appear on top first") { PillButton("Allow", primary = true, onClick = a::requestOnTop) }
                SettingRow("Music app", (appName(config.musicApp) ?: "Automatic") + ". Opens when nothing is playing.") { PillButton("Choose", onClick = a::pickMusicApp) }
                SettingRow("Start with the car", config.autoStart.mapNotNull(appName).joinToString().ifEmpty { Words.tr("Nothing starts by itself") }, plain = true) { PillButton("Choose", onClick = a::pickAutoStart) }
                SettingRow("Hidden apps", if (config.hiddenApps.isEmpty()) "None" else "${config.hiddenApps.size} hidden") { PillButton("Manage", onClick = a::manageHidden) }
                SettingRow("Pinned apps", "Press and hold any app in the app list to pin it to the top")
            }

            SettingsPage.System -> {
                if (update != null) SettingRow("Dashscape ${update.version} is out", "Your setup, places and songs stay") { PillButton("Get it", icon = Icon.Save, primary = true, onClick = a::getUpdate) }
                Status("Home screen", if (access.home) "Dashscape opens with the car" else "The factory launcher still opens first", access.home, "Set as home", a::requestHome)
                Status("Location", if (access.location) "Speed, trip and compass are working" else "Needed for speed, trip, compass and sunset", access.location, "Allow", a::requestLocation)
                if (access.mediaBlocked) SettingRow("Music, calls and messages", if (BuildConfig.LIGHT) "The light Dashscape leaves this out. The play buttons still work." else "This unit's Android version doesn't offer it. The play buttons still work.")
                else Status(
                    "Music, calls and messages", when {
                        access.media -> "Songs, calls, messages and turns are shown"

                        else -> "Lets Dashscape show what is playing, who is calling and new messages. All of it stays on the unit."
                    }, access.media, "Allow", a::requestMedia,
                )
                if (!access.media && !access.mediaBlocked) HText(
                    "If the switch is greyed out: open Android's app info for Dashscape, tap the three dots, then \"Allow restricted settings\".",
                    t().label(), Modifier.padding(horizontal = 12.dp), maxLines = 3,
                )
                Status("Screen brightness", if (access.brightness) "The slider dims every app" else "The slider only dims Dashscape for now", access.brightness, "Allow", a::requestBrightness)
                Status("Appear on top", if (access.onTop) "Dashscape stays on screen while a song or navigation app starts, and its button brings you back from other apps" else "Needed for the button that brings you back from other apps", access.onTop, "Allow", a::requestOnTop)
                SectionTitle("Your unit")
                ChoiceRow {
                    PillButton("Sound", icon = Icon.Sound, onClick = a::openSound)
                    PillButton("Car settings", icon = Icon.Car, onClick = a::openCarSettings)
                    PillButton("Android settings", icon = Icon.Settings, onClick = a::openAndroidSettings)
                }
                SettingRow("Setup guide", "Go through the first steps again") { PillButton("Open", onClick = a::rerunSetup) }
                ToggleRow("Tell me about new versions", "Asks github.com once a day. Nothing is installed by itself.", config.updateNews) { on -> a.change { it.copy(updateNews = on) } }
                if (version.isNotEmpty()) Label("Dashscape $version", Modifier.padding(12.dp))
            }

            SettingsPage.Backup -> {
                HText("Your setup saves itself after every change, and Dashscape keeps the previous version in case the power cuts out.", t().body(20.sp, t().colors.muted), Modifier.padding(12.dp), maxLines = 4)
                SettingRow("Save a copy", "One small file with your themes, layout, places, songs, trips and fuel. Keep it on a USB stick.") { PillButton("Save", icon = Icon.Save, onClick = a::exportBackup) }
                SettingRow("Load a copy", "Replaces everything you have now") { PillButton("Load", icon = Icon.Load, onClick = a::importBackup) }
            }
        }
    }
}

@Composable
fun OpenOn(config: HelmConfig, onPick: (Space) -> Unit) = ChoiceRow {
    listOf(Space.Map to Icon.Navigate, Space.Music to Icon.Music, Space.Phone to Icon.Phone, Space.Board to Icon.Widgets).forEach { (s, i) -> Choice(s.title, config.openOn == s, icon = i) { onPick(s) } }
}

/** The streets around the car, kept for good. Saving goes on while other screens are open. */
@Composable
private fun SavedArea(o: Offline, a: SettingsActions) {
    val mb = "${(o.bytes / 1_048_576.0).roundToInt().coerceAtLeast(1)} MB"
    SettingRow("Streets without internet", when {
        o.running -> "Saving ${o.done * 100 / o.total}%. You can leave this page."
        o.missed > 0 -> "Some streets are missing. Check your internet, then save the area again."
        o.bytes > 0 -> "$mb saved on this unit. New routes and searches still need internet."
        else -> "Saves the map around where you are now. New routes and searches still need internet."
    }) { if (o.running) PillButton("Cancel", onClick = a::stopArea) else if (o.bytes > 0) PillButton("Delete", danger = true, onClick = a::deleteArea) }
    if (!o.running) ChoiceRow { listOf(10, 25, 50).forEach { km -> PillButton("$km km around me", onClick = { a.saveArea(km) }) } }
}

@Composable
private fun t() = LocalHelm.current

@Composable
private fun Status(title: String, detail: String, ok: Boolean, action: String, onClick: () -> Unit) = SettingRow(title, detail) {
    val c = LocalHelm.current.colors
    if (ok) HelmIcon(Icon.Check, c.primary, 40.dp, Modifier.padding(18.dp), "Ready") else PillButton(action, primary = true, onClick = onClick)
}

@Composable
internal fun Stepper(title: String, detail: String, value: String, down: () -> Unit, up: () -> Unit) = SettingRow(title, detail) {
    val t = LocalHelm.current
    Row(verticalAlignment = Alignment.CenterVertically) {
        IconButton(Icon.Minus, "$title: less", fill = t.colors.surfaceHigh, onClick = down)
        HText(value, t.body(24.sp), Modifier.width(150.dp), align = TextAlign.Center)
        IconButton(Icon.Plus, "$title: more", fill = t.colors.surfaceHigh, onClick = up)
    }
}
