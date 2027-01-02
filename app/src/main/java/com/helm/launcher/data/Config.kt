package com.helm.launcher.data

import kotlinx.serialization.Serializable

enum class Motion(val title: String) { Full("All"), Less("Fewer"), Off("Off") }

/** Everything the user can change. Saved as one small JSON file, which is also the backup format. */
@Serializable
data class HelmConfig(
    val version: Int = 2,
    val onboarded: Boolean = false,
    val nightTheme: String = "obsidian",
    val dayTheme: String = "porcelain",
    val themeMode: ThemeMode = ThemeMode.Auto,
    val tweaks: ThemeTweaks = ThemeTweaks(),
    val driverSide: Side = Side.Left,
    val dockPlace: DockPlace = DockPlace.DriverSide,
    /** The keys of the menu bar as the driver arranged them. Empty: as Dashscape brings them. */
    val barOrder: List<String> = emptyList(),
    val dock: List<String> = emptyList(),
    val hiddenApps: Set<String> = emptySet(),
    val layouts: Map<FormFactor, List<Page>> = emptyMap(),
    val speedUnit: SpeedUnit = SpeedUnit.Kmh,
    val speedCorrection: Int = 0,
    /** In [speedUnit]; 0 means off. */
    val speedAlert: Int = 0,
    val speedAlertSound: Boolean = false,
    val fahrenheit: Boolean = false,
    val clock24h: Boolean = true,
    val weatherEnabled: Boolean = false,
    val places: List<Place> = emptyList(),
    val navApp: String? = null,
    val musicApp: String? = null,
    val autoStart: List<String> = emptyList(),
    val simplifyWhileMoving: Boolean = true,
    val backgroundTrip: Boolean = false,
    val reduceMotion: Boolean = false,
    /** Nothing moves by itself at all, and everything is drawn flat. For units that can't keep up. */
    val still: Boolean = false,
    /** Dashscape offers that by itself a single time. */
    val slowAsked: Boolean = false,
    val hideSystemBars: Boolean = true,
    /** On top of the automatic scale; lets big screens with wrong density get finger-sized buttons. */
    val uiScale: Float = 0.85f,
    val lockLayout: Boolean = false,
    /** What the main area shows when Dashscape opens. */
    val openOn: Space = Space.Map,
    /** Spoken turns. */
    val voice: Boolean = true,
    /** Off means the map only uses roads already saved on the unit. */
    val mapOnline: Boolean = true,
    val avoidTolls: Boolean = false,
    val language: Language = Language.Auto,
    /** Asks GitHub once a day whether a newer Dashscape is out. */
    val updateNews: Boolean = true,
    val people: List<Person> = emptyList(),
    val recent: List<Place> = emptyList(),
    val parked: Place? = null,
    /** With another navigation app: open it behind Dashscape and show its turns here. */
    val stayOnTop: Boolean = true,
    val autoPark: Boolean = true,
    val keepTrips: Boolean = true,
    /** The language the driver speaks to Dashscape, when that isn't the one on the screen. */
    val talkIn: Language = Language.Auto,
    /** Asked by voice, a call rings without a second tap. */
    val callNow: Boolean = false,
    /** Empty until a second driver is added. The one at the wheel uses the fields above; the others wait in [DriverSlot.look]. */
    val drivers: List<DriverSlot> = emptyList(),
    val driver: Int = 0,
    val fills: List<Fill> = emptyList(),
    val odo: Odo? = null,
    val service: Service = Service(),
    /** A small button over other apps that brings Dashscape back. */
    val backButton: Boolean = true,
    /** Waits for "Hey Dashscape" without a tap. */
    val wake: Boolean = false,
    /** What the driver calls Dashscape after "Hey". Empty is Dashscape. */
    val wakeName: String = "",
    /** How the driver says the name, in the parts the engine heard. */
    val wakeTaught: List<String> = emptyList(),
    val roadLimits: Boolean = true,
    /** Drivers may not use camera warnings in some countries, so there they start switched off. */
    val cameras: Boolean = java.util.TimeZone.getDefault().id !in NO_CAMERAS,
    val papers: List<Paper> = emptyList(),
    val tag: Tag? = null,
    /** Louder music at speed: 0 is off, 3 is a lot. */
    val speedVolume: Int = 0,
    /** Minutes at the wheel before Dashscape suggests a break; 0 is off. */
    val breakAfter: Int = 120,
    val crashWatch: Boolean = false,
    val adapter: Adapter? = null,
    /** Themes the driver keeps in front, in the order they were pinned. */
    val pinnedThemes: List<String> = emptyList(),
    val sound: com.helm.launcher.sound.SoundConfig = com.helm.launcher.sound.SoundConfig(),
    /** The opening with music, once for each drive. */
    val welcome: Boolean = true,
) {
    val motion: Motion get() = if (still) Motion.Off else if (reduceMotion) Motion.Less else Motion.Full
    fun moving(m: Motion): HelmConfig = copy(reduceMotion = m != Motion.Full, still = m == Motion.Off)

    fun pinTheme(id: String): HelmConfig = copy(pinnedThemes = if (id in pinnedThemes) pinnedThemes - id else pinnedThemes + id)

    /** Takes a driver out. With only one left there is nothing to choose between. */
    fun without(gone: Int): HelmConfig {
        if (gone !in drivers.indices) return this
        val stay = if (driver == gone) handTo(if (gone == 0) 1 else 0) else this
        val left = stay.drivers.filterIndexed { i, _ -> i != gone }
        return if (left.size < 2) stay.copy(drivers = emptyList(), driver = 0) else stay.copy(drivers = left, driver = if (stay.driver > gone) stay.driver - 1 else stay.driver)
    }

    private fun look() = DriverLook(nightTheme, dayTheme, themeMode, tweaks, openOn, places, people, recent, musicApp, uiScale, pinnedThemes)

    /** Changes places with another driver: this one's things are put away and the other's come out. */
    fun handTo(next: Int): HelmConfig {
        if (next == driver || next !in drivers.indices) return this
        // Someone new starts with the same looks, but not with the other driver's places and people.
        val l = drivers[next].look ?: look().copy(places = emptyList(), people = emptyList(), recent = emptyList())
        return copy(
            drivers = drivers.mapIndexed { i, d -> when (i) { driver -> d.copy(look = look()); next -> d.copy(look = null); else -> d } }, driver = next,
            nightTheme = l.nightTheme, dayTheme = l.dayTheme, themeMode = l.themeMode, tweaks = l.tweaks, openOn = l.openOn,
            places = l.places, people = l.people, recent = l.recent, musicApp = l.musicApp, uiScale = l.uiScale, pinnedThemes = l.pinnedThemes,
        )
    }
}

/** A car reader that is paired with this unit. */
@Serializable
data class Adapter(val name: String, val address: String)

private val NO_CAMERAS = setOf("Europe/Berlin", "Europe/Busingen", "Europe/Paris", "Europe/Zurich")

/** What belongs to a person and not to the car. */
@Serializable
data class DriverLook(
    val nightTheme: String = "obsidian", val dayTheme: String = "porcelain", val themeMode: ThemeMode = ThemeMode.Auto, val tweaks: ThemeTweaks = ThemeTweaks(),
    val openOn: Space = Space.Map, val places: List<Place> = emptyList(), val people: List<Person> = emptyList(), val recent: List<Place> = emptyList(),
    val musicApp: String? = null, val uiScale: Float = 0.85f, val pinnedThemes: List<String> = emptyList(),
)

@Serializable
data class DriverSlot(val name: String, val look: DriverLook? = null)

/** The jobs a driver has, each one tap away from every other. */
@Serializable
enum class Space(val title: String) { Map("Map"), Music("Music"), Phone("Phone"), Board("Board"), Apps("Apps") }

@Serializable
data class Person(val name: String, val number: String = "") {
    val isSet: Boolean get() = name.isNotBlank() && number.any(Char::isDigit)
}

@Serializable
enum class ThemeMode { Auto, Day, Night }

@Serializable
enum class Side { Left, Right }

@Serializable
enum class DockPlace { DriverSide, PassengerSide, Bottom }

@Serializable
enum class SpeedUnit(val label: String, val perMps: Float, val dialMax: Int) {
    Kmh("km/h", 3.6f, 180),
    Mph("mph", 2.2369363f, 120),
}

/** User adjustments layered over whichever theme is active. Null means "as the theme designed it". */
@Serializable
data class ThemeTweaks(
    val accent: Long? = null,
    /** The second colour of the theme: halos, scales and the start of a sweep. */
    val second: Long? = null,
    val backdrop: String? = null,
    val gauge: String? = null,
    val clock: String? = null,
    val cornerScale: Float = 1f,
    val textScale: Float = 0.9f,
    val iconScale: Float = 0.9f,
    val tileOpacity: Float = 1f,
    /** File name inside the app's private storage, so a removed SD card can't break the home screen. */
    val wallpaper: String? = null,
    val wallpaperDim: Float = 0.45f,
)

@Serializable
data class Place(val name: String, val query: String = "", val lat: Double? = null, val lon: Double? = null, val savedAt: Long = 0L) {
    val isSet: Boolean get() = query.isNotBlank() || (lat != null && lon != null)
}

@Serializable
enum class FormFactor(val cols: Int, val rows: Int) {
    Landscape(12, 6),
    UltraWide(18, 6),
    Portrait(6, 12);

    companion object {
        fun of(width: Float, height: Float): FormFactor {
            val ratio = if (height <= 0f) 1.7f else width / height
            return when {
                ratio < 1.05f -> Portrait
                ratio > 2.2f -> UltraWide
                else -> Landscape
            }
        }
    }
}

@Serializable
enum class WidgetType(val title: String, val blurb: String, val minW: Int, val minH: Int, val defW: Int, val defH: Int) {
    Speed("Speed", "GPS speed in your theme's gauge", 2, 2, 4, 4),
    Clock("Clock", "Time and date", 2, 1, 4, 2),
    Music("Now playing", "Controls whatever is playing", 3, 2, 5, 3),
    Navigate("Navigate", "One tap to home, work, fuel and more", 3, 2, 5, 3),
    Weather("Weather", "Now and the next few hours", 2, 2, 4, 2),
    Trip("Trip", "Distance, time and average speed", 2, 2, 4, 2),
    Compass("Compass", "Heading and altitude", 2, 2, 3, 3),
    Apps("Favourite apps", "Your dock apps as big tiles", 2, 2, 4, 3),
    App("Single app", "One app as a large button", 1, 1, 2, 2),
    Quick("Quick controls", "Volume, brightness and day/night", 2, 2, 4, 2),
    Parking("Parked car", "Save where you left the car", 2, 2, 3, 2),
    System("Android widget", "Any widget from your installed apps", 2, 1, 4, 3),
}

@Serializable
data class Tile(
    val id: Int,
    val type: WidgetType,
    val x: Int,
    val y: Int,
    val w: Int,
    val h: Int,
    /** Component key for [WidgetType.App]. */
    val app: String? = null,
    /** Bound id for [WidgetType.System]. */
    val appWidgetId: Int? = null,
) {
    fun overlaps(o: Tile): Boolean = x < o.x + o.w && o.x < x + w && y < o.y + o.h && o.y < y + h
    fun fits(form: FormFactor): Boolean = x >= 0 && y >= 0 && x + w <= form.cols && y + h <= form.rows
}

@Serializable
data class Page(val tiles: List<Tile> = emptyList())
