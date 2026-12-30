package com.helm.launcher.theme

import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color

/** Headings in the theme gallery. */
enum class Family(val title: String) { Premium("Premium"), Modern("Modern"), Signature("Signature"), Crisp("Sharp on small screens"), Classic("Classic") }

/** Where everything sits. Each one works on every shape of screen Dashscape supports. */
enum class CabinStyle {
    /** Menu bar and one tall panel beside the map. */
    Console,
    /** Two round instruments with the map between them. */
    Cluster,
    /** The map is the whole screen and everything floats on it. */
    Islands,
    /** Words along the top, columns below, the map framed like a picture. */
    Columns,
    /** Separate units stacked like a hi-fi, with keys along the bottom. */
    Deck,
    /** Speed on a tape, heading across the top, soft keys below. */
    Flight,
    /** Player and map side by side under a status line. */
    Split,
    /** Dial, car and map as three equal panels. */
    Triptych,
    /** Your car on the road, large, with everything else beside it. */
    Hero,
    /** One lit ring without a frame. */
    Halo,
    /** The car from above on one side, cards on the other. */
    Sonar,
    /** Tiles of many sizes. */
    Bento,
    /** Everything inside one long capsule. */
    Capsule,
    /** Four black panels on colour. */
    Quad,
    /** Soft tiles around a glowing middle. */
    Lounge,
    /** Square tiles beside a menu with names. */
    Tiles,
    /** Long and low: menu on top, compass at the end. */
    Panorama,
    /** A named menu down the side. */
    Sidebar,
    /** A six-sided cockpit drawn with one line of light: song, dial and map inside it. */
    Visor,
    /** Your car in its own panel, the map large beside it with trip and song on it. */
    Showroom,
    /** The map and four cards, over a black bar. */
    Quarters,
    /** Your own apps down one side, map and song in the middle, the car at the other end. */
    Parade,
    /** One thick ring in the middle, glass cards around it. */
    Arena,
    /** Dial, car with its figures, then map and song. */
    Trio,
    /** Everything inside a lit frame, the road in the middle. */
    Lens,
    /** White and open: the car stands free, cards beside it. */
    Atelier,
    /** A racing dial in a heavy bezel between two technical panels. */
    Track,
}

/** How the menu bar looks and how it shows where you are. */
enum class PickStyle { Fill, Lamp, Glow, Word, Key, Softkey, Block, Invert, Underline, Pill, Stem, Round, Tile, Rows, Hair, Gear, Bare, Tab, Flush, Dock, Float, Tint, Soft, Ring }

enum class IconStyle { Round, Square, Duo }

/** What buttons are made of. */
enum class FaceStyle { Flat, Chrome, Neon, Ink, Key, Bezel, Framed, Gel, Raised, Frost }

/** Song position, sliders and switches. */
enum class BarStyle { Round, Tube, Hairline, Slot, Cells, Pearl }

enum class ArtStyle { Cover, Disc, Tape, Print, Pixel, Mono, Lift, Fan }

/** How a new page arrives. */
enum class EnterStyle { None, Rise, Zoom, Slide }

/** Your car on the map. */
enum class Marker { Arrow, Medal, Kite, Plane, Block }

/**
 * Everything about a theme that is not a colour, a font or a dial. The defaults are the Dashscape 2 look, so a theme that says nothing keeps it.
 *
 * [crisp] is for screens with few pixels: whole-pixel edges, no soft shadows or fades, a flat map, and nothing thinner than two pixels.
 */
@Immutable
data class Look(
    val family: Family = Family.Classic,
    val cabin: CabinStyle = CabinStyle.Console,
    val pick: PickStyle = PickStyle.Fill,
    val icons: IconStyle = IconStyle.Round,
    val face: FaceStyle = FaceStyle.Flat,
    val bar: BarStyle = BarStyle.Round,
    val art: ArtStyle = ArtStyle.Cover,
    val enter: EnterStyle = EnterStyle.None,
    val glow: Float = 0f,
    val crisp: Boolean = false,
    /** One colour per item of the menu bar, for [PickStyle.Block] and [PickStyle.Tint]. */
    val blocks: List<Color> = emptyList(),
    /** The colour of your car, where the theme shows it. */
    val paint: Color = Color(0xFF4A505C),
    /** The next turn on the map stands on this colour, if there is one. */
    val turn: Color = Color.Unspecified,
    /** For [CabinStyle.Visor]: the frame follows the edge of the screen instead of slanting in at the sides. */
    val full: Boolean = false,
    /** What is known about the real car just now. Not part of the design. */
    val signs: CarSigns = CarSigns(),
)

/** [lights]: the headlights, null when the unit does not say. [engine]: the engine warning light is on. */
@Immutable
data class CarSigns(val lights: Boolean? = null, val engine: Boolean = false)

/** False when the driver asked for less movement. */
val LocalMotion = staticCompositionLocalOf { true }
