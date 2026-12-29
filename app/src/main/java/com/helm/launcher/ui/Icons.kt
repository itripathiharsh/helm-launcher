package com.helm.launcher.ui

import com.helm.launcher.data.Words
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.helm.launcher.system.Sky
import com.helm.launcher.theme.IconStyle
import com.helm.launcher.theme.LocalHelm

import com.helm.launcher.theme.Look
import kotlin.math.roundToInt

/** The other ways to draw the same icon: square ends, a tint inside, a glow around it, or fitted to whole pixels. */
private fun DrawScope.drawn(icon: Icon, line: Path, solid: Path, tint: Color, weight: Float, k: Float, look: Look) {
    val square = look.icons == IconStyle.Square
    val cap = if (square) StrokeCap.Square else StrokeCap.Round
    val join = if (square) StrokeJoin.Miter else StrokeJoin.Round
    // On a coarse screen the grid steps by half pixels and the line is a whole number of pixels, so straight lines come out clean.
    val near = (k * 2f).roundToInt() / 2f
    val grid = if (!look.crisp) k else (if (near <= k * 1.07f) near else near - 0.5f).coerceAtLeast(0.5f)
    val wide = if (look.crisp) (weight * grid * 0.92f).roundToInt().coerceAtLeast(2) / grid else weight
    val stroke = Stroke(wide, cap = cap, join = join, miter = 3f)
    val halo = if (look.glow > 0f && (look.icons != IconStyle.Round || look.crisp)) Stroke(weight * 3.2f, cap = StrokeCap.Round, join = StrokeJoin.Round) else null
    val slack = (size.minDimension - grid * 24f) / 2f
    val nudge = if (look.crisp) slack.toInt() + (if ((wide * grid).roundToInt() % 2 == 1) 0.5f else 0f) else 0f
    val inside = look.icons == IconStyle.Duo && icon in closed
    translate(nudge, nudge) {
        scale(grid, Offset.Zero) {
            if (icon.solid.isNotEmpty()) drawPath(solid, tint)
            if (icon.line.isNotEmpty()) {
                if (inside) drawPath(line, tint, alpha = 0.26f)
                if (halo != null) drawPath(line, tint, alpha = 0.16f, style = halo)
                drawPath(line, tint, style = stroke)
            }
        }
    }
}

private data class Stamp(val icon: Icon, val w: Int, val h: Int, val tint: Color, val weight: Float, val icons: IconStyle, val crisp: Boolean, val glow: Boolean)

/**
 * Icons are traced once and then shown as small pictures, on every page that has them. Tracing thirty of them for each picture
 * of a moving map took a weak head unit longer than the map itself. Only the main thread draws, so there is nothing to lock.
 */
private val stamps = object : android.util.LruCache<Stamp, ImageBitmap>(3 * 1024 * 1024) {
    override fun sizeOf(key: Stamp, value: ImageBitmap) = value.width * value.height * 4
}

private const val DOT = "0.01"

/** One hand-drawn set on a 24-unit grid. Line weight comes from the theme, so icons always match the type. */
enum class Icon(val line: String = "", val solid: String = "") {
    Apps("M4 4h6v6h-6z M14 4h6v6h-6z M4 14h6v6h-6z M14 14h6v6h-6z"),
    Settings("M4 7h9.5 M18.5 7h1.5 M16 4.5a2.5 2.5 0 1 0 0 5a2.5 2.5 0 1 0 0 -5 M4 17h1.5 M10.5 17h9.5 M8 14.5a2.5 2.5 0 1 0 0 5a2.5 2.5 0 1 0 0 -5"),
    Play(solid = "M8 5v14l11.5 -7z"),
    Pause(solid = "M6.5 5h4v14h-4z M13.5 5h4v14h-4z"),
    Next(solid = "M5.5 5.5v13l9.5 -6.5z M16.5 5.5h2.2v13h-2.2z"),
    Previous(solid = "M18.5 5.5v13l-9.5 -6.5z M5.3 5.5h2.2v13h-2.2z"),
    Volume("M4 9.5v5h3.5l4.5 4v-13l-4.5 4z M15.5 9a4.2 4.2 0 0 1 0 6 M18 6.5a7.8 7.8 0 0 1 0 11"),
    Muted("M4 9.5v5h3.5l4.5 4v-13l-4.5 4z M16 9.5l5 5 M21 9.5l-5 5"),
    Sun("M12 8a4 4 0 1 0 0 8a4 4 0 1 0 0 -8 M12 2.5v2.2 M12 19.3v2.2 M2.5 12h2.2 M19.3 12h2.2 M5.3 5.3l1.6 1.6 M17.1 17.1l1.6 1.6 M5.3 18.7l1.6 -1.6 M17.1 6.9l1.6 -1.6"),
    Moon("M20 14.2a8.2 8.2 0 1 1 -10.2 -10.2a6.6 6.6 0 0 0 10.2 10.2z"),
    Auto("M12 3.5a8.5 8.5 0 1 0 0 17a8.5 8.5 0 1 0 0 -17", "M12 3.5a8.5 8.5 0 0 1 0 17z"),
    Navigate("M12 3l7.5 17l-7.5 -4l-7.5 4z"),
    Home("M3.5 11.5l8.5 -7.5l8.5 7.5 M6 9.8v9.7h12v-9.7 M10 19.5v-5h4v5"),
    Work("M3.5 8h17v11.5h-17z M8.5 8v-3.5h7v3.5 M3.5 13h17"),
    Fuel("M5 20v-15.5h8.5v15.5 M3.5 20h11.5 M7.5 8h3.5v3h-3.5z M13.5 12h1.8a1.7 1.7 0 0 1 1.7 1.7v2.8a1.7 1.7 0 0 0 3.4 0v-7.5l-3 -3"),
    Parking("M4 4h16v16h-16z M9.5 17v-10h3.2a3.1 3.1 0 0 1 0 6.2h-3.2"),
    Food("M7 3.5v17 M4.5 3.5v4.5a2.5 2.5 0 0 0 5 0v-4.5 M16.5 20.5v-17c-2.5 1 -3.5 4 -3.5 7v2.5h3.5"),
    Mic("M12 3.5a3 3 0 0 0 -3 3v5a3 3 0 0 0 6 0v-5a3 3 0 0 0 -3 -3z M5.5 11.5a6.5 6.5 0 0 0 13 0 M12 18v3"),
    Message("M4 5h16v11.5h-9l-4.5 4v-4h-2.5z M8 9.3h8 M8 12.3h5"),
    Keypad("M6 5v$DOT M12 5v$DOT M18 5v$DOT M6 10.5v$DOT M12 10.5v$DOT M18 10.5v$DOT M6 16v$DOT M12 16v$DOT M18 16v$DOT M12 21v$DOT"),
    Person("M12 4a4 4 0 1 0 0 8a4 4 0 1 0 0 -8 M4.5 20.5a7.5 6 0 0 1 15 0"),
    Target("M12 6.5a5.5 5.5 0 1 0 0 11a5.5 5.5 0 1 0 0 -11 M12 2.5v4 M12 17.5v4 M2.5 12h4 M17.5 12h4", "M12 10.2a1.8 1.8 0 1 0 0 3.6a1.8 1.8 0 1 0 0 -3.6z"),
    Queue("M4 6.5h16 M4 12h16 M4 17.5h9"),
    Charge("M13 2.5l-7.5 11h6l-1 8l8 -11.5h-6z"),
    GoStraight("M12 20.5v-15.5 M6 10.5l6 -6l6 6"),
    GoRight("M5.5 20.5v-6.5a4 4 0 0 1 4 -4h9.5 M14 4.5l5.5 5.5l-5.5 5.5"),
    GoSlight("M7.5 20.5v-6.5l9.5 -9 M9.5 4.5h8v8"),
    GoSharp("M6.5 20.5v-15l10.5 10.5 M9 16.5h8.5v-8.5"),
    GoBack("M17.5 20.5v-11a5 5 0 0 0 -10.5 0v8 M3 13.5l4 4.5l4 -4.5"),
    GoRound("M16.9 7.0A7.0 7.0 0 0 0 10.3 5.2 M13.9 18.7A7.0 7.0 0 0 0 18.7 13.9 M5.2 10.3A7.0 7.0 0 0 0 7.0 16.9", "M9.6 2.2L4.4 8.6L11.1 8.2z M21.7 14.8L18.7 7.1L15.7 13.1z M4.7 19.0L12.9 20.3L9.2 14.7z"),
    Flag("M6 21.5v-18 M6 4.5h12.5l-3 4l3 4h-12.5"),
    Search("M10.5 4a6.5 6.5 0 1 0 0 13a6.5 6.5 0 1 0 0 -13 M15.3 15.3l5.2 5.2"),
    Close("M6 6l12 12 M18 6l-12 12"),
    Check("M5 12.5l4.5 4.5l9.5 -10"),
    Undo("M8.5 5l-4.5 4.5l4.5 4.5 M4 9.5h10a5.3 5.3 0 0 1 0 10.5h-3"),
    Plus("M12 5v14 M5 12h14"),
    Minus("M5 12h14"),
    Trash("M4.5 6.5h15 M9 6.5v-2.5h6v2.5 M6.5 6.5l1 14h9l1 -14"),
    Resize("M19 11v8h-8 M19 19l-7 -7"),
    Edit("M4 20l1 -4.5l11 -11l3.5 3.5l-11 11z"),
    Lock("M5.5 11h13v9.5h-13z M8.5 11v-3.5a3.5 3.5 0 0 1 7 0v3.5"),
    Back("M20 12h-15 M11 5.5l-6.5 6.5l6.5 6.5"),
    Forward("M9 5l7 7l-7 7"),
    Cloud("M7 18.5a4.3 4.3 0 0 1 -0.4 -8.6a5.6 5.6 0 0 1 10.8 1.2a3.75 3.75 0 0 1 -0.4 7.4z"),
    Rain("M7 14.5a4 4 0 0 1 -0.3 -8a5.4 5.4 0 0 1 10.4 1.1a3.5 3.5 0 0 1 -0.3 6.9z M8.5 17.5l-1 3 M12.5 17.5l-1 3 M16.5 17.5l-1 3"),
    Snow("M7 14.5a4 4 0 0 1 -0.3 -8a5.4 5.4 0 0 1 10.4 1.1a3.5 3.5 0 0 1 -0.3 6.9z M8 18v$DOT M12 20.5v$DOT M16 18v$DOT"),
    Storm("M7 14.5a4 4 0 0 1 -0.3 -8a5.4 5.4 0 0 1 10.4 1.1a3.5 3.5 0 0 1 -0.3 6.9 M12.8 12.5l-3 4.5h4l-2.4 4"),
    Fog("M7 14.5a4 4 0 0 1 -0.3 -8a5.4 5.4 0 0 1 10.4 1.1a3.5 3.5 0 0 1 -0.3 6.9z M5 18h14 M7.5 21h9"),
    Partly("M9 19.5a3.6 3.6 0 0 1 -0.3 -7.2a4.8 4.8 0 0 1 9.2 1a3.2 3.2 0 0 1 -0.3 6.2z M4.8 11.6a4.2 4.2 0 0 1 7 -4.4 M8.2 2.5v1.5 M2.5 8.7h1.5 M4 4.5l1.1 1.1 M12.6 4.5l-1.1 1.1"),
    Phone("M6 3.5h3.5l1.8 4.5l-2.3 1.8a11 11 0 0 0 5.2 5.2l1.8 -2.3l4.5 1.8v3.5a2 2 0 0 1 -2.2 2a16 16 0 0 1 -14.3 -14.3a2 2 0 0 1 2 -2.2z"),
    Music("M9 18v-12.5l10.5 -2v12.5 M6.5 15.5a2.5 2.5 0 1 0 0 5a2.5 2.5 0 1 0 0 -5 M17 13.5a2.5 2.5 0 1 0 0 5a2.5 2.5 0 1 0 0 -5"),
    Compass("M12 3.5a8.5 8.5 0 1 0 0 17a8.5 8.5 0 1 0 0 -17 M15.8 8.2l-2.3 5.3l-5.3 2.3l2.3 -5.3z"),
    Pin("M12 21.5c-4.5 -4.7 -7 -8.2 -7 -11.5a7 7 0 0 1 14 0c0 3.3 -2.5 6.8 -7 11.5z M12 7.5a2.5 2.5 0 1 0 0 5a2.5 2.5 0 1 0 0 -5"),
    Star("M12 3.5l2.6 5.6l6.1 0.7l-4.5 4.2l1.2 6l-5.4 -3l-5.4 3l1.2 -6l-4.5 -4.2l6.1 -0.7z"),
    Palette("M12 3.5a8.5 8.5 0 1 0 0 17c1.5 0 2 -1 1.6 -2.2c-0.5 -1.6 0.4 -2.8 2 -2.8h2.2a2.7 2.7 0 0 0 2.7 -2.7a8.6 8.6 0 0 0 -8.5 -9.3z M7.5 12v$DOT M9.5 8v$DOT M14 7.5v$DOT M17 10.8v$DOT"),
    Layout("M4 4.5h16v15h-16z M10.5 4.5v15 M10.5 12h9.5"),
    Gauge("M5.2 18a9 9 0 1 1 13.6 0 M12 13.5l3.8 -4.5"),
    Hide("M3 12c2.5 -4 5.5 -6 9 -6s6.5 2 9 6c-2.5 4 -5.5 6 -9 6s-6.5 -2 -9 -6z M4.5 4.5l15 15"),
    Show("M3 12c2.5 -4 5.5 -6 9 -6s6.5 2 9 6c-2.5 4 -5.5 6 -9 6s-6.5 -2 -9 -6z M12 9.5a2.5 2.5 0 1 0 0 5a2.5 2.5 0 1 0 0 -5"),
    Info("M12 3.5a8.5 8.5 0 1 0 0 17a8.5 8.5 0 1 0 0 -17 M12 11v5.5 M12 7.7v$DOT"),
    Car("M4 16.5v-4.5l2.2 -5.5h11.6l2.2 5.5v4.5z M4 12h16 M6.5 16.5v2.5 M17.5 16.5v2.5 M7.3 14.3v$DOT M16.7 14.3v$DOT"),
    Sound("M6 4v8 M6 16v4 M4 14h4 M12 4v3 M12 11v9 M10 9h4 M18 4v9 M18 17v3 M16 15h4"),
    Radio("M4 9h16v11h-16z M7 9l10 -5.5 M8.5 12.5a2.3 2.3 0 1 0 0 4.6a2.3 2.3 0 1 0 0 -4.6 M14 13h3 M14 16.5h3"),
    Clock("M12 3.5a8.5 8.5 0 1 0 0 17a8.5 8.5 0 1 0 0 -17 M12 7.5v4.5l3.2 2"),
    Route("M6 15.5a2.5 2.5 0 1 0 0 5a2.5 2.5 0 1 0 0 -5 M18 3.5a2.5 2.5 0 1 0 0 5a2.5 2.5 0 1 0 0 -5 M8.5 18h7a3 3 0 0 0 0 -6h-7a3 3 0 0 1 0 -6h7"),
    Widgets("M4 4h6v6h-6z M14 4h6v6h-6z M4 14h6v6h-6z M17 13.5v7 M13.5 17h7"),
    Bookmark("M6.5 3.5h11v17l-5.5 -4.5l-5.5 4.5z"),
    Share("M12 15v-11 M7.5 8l4.5 -4.5l4.5 4.5 M6 11.5v8.5h12v-8.5"),
    Sos("M12 3.5l9 16h-18z M12 9.5v5 M12 17.2v$DOT"),
    Tools("M20 6.5a5 5 0 0 1 -6.6 5.9l-6.9 6.9a2 2 0 0 1 -2.8 -2.8l6.9 -6.9a5 5 0 0 1 5.9 -6.6l-2.9 2.9l0.5 2.9l2.9 0.5z"),
    Paper("M6 3.5h8l4.5 4.5v12.5h-12.5z M14 3.5v4.5h4.5 M9 12.5h6.5 M9 16h6.5"),
    Camera("M3.5 7.5h11.5v9h-11.5z M15 11l5.5 -2.8v7.6l-5.5 -2.8 M7 20h5"),
    Cup("M5 9h11v5.5a5 5 0 0 1 -5 5h-1a5 5 0 0 1 -5 -5z M16 10.5h1.3a2.4 2.4 0 0 1 0 4.8h-1.5 M8.5 6v-2 M12.5 6v-2"),
    Engine("M6 10h2.5l1.5 -2.5h4.5l2 2.5h1.5v-1.5h2.5v8h-2.5v-1.5h-1.5l-2 3h-6l-2.5 -2.5z M3.5 10v5 M3.5 12.5h2.5 M12 7.5v-3 M9.5 4.5h5"),
    Battery("M3.5 8.5h17v10h-17z M6.5 8.5v-2.5h3v2.5 M14.5 8.5v-2.5h3v2.5 M6.5 13.5h3 M14.5 13.5h3 M16 12v3"),
    Save("M12 4v11 M7 10.5l5 5l5 -5 M4.5 20h15"),
    Load("M12 15.5v-11 M7 9l5 -5l5 5 M4.5 20h15"),
}

fun Sky.icon(day: Boolean): Icon = when (this) {
    Sky.Clear -> if (day) Icon.Sun else Icon.Moon
    Sky.Partly -> if (day) Icon.Partly else Icon.Cloud
    Sky.Cloudy -> Icon.Cloud
    Sky.Fog -> Icon.Fog
    Sky.Rain -> Icon.Rain
    Sky.Snow -> Icon.Snow
    Sky.Storm -> Icon.Storm
}

private val parsed = arrayOfNulls<Pair<Path, Path>>(Icon.entries.size)

internal fun Icon.paths(): Pair<Path, Path> = parsed[ordinal] ?: run {
    fun parse(s: String) = if (s.isEmpty()) Path() else PathParser().parsePathString(s).toPath()
    (parse(line) to parse(solid)).also { parsed[ordinal] = it }
}

/** Icons that enclose something, and so can carry a tint inside. */
private val closed = setOf(
    Icon.Apps, Icon.Navigate, Icon.Work, Icon.Parking, Icon.Mic, Icon.Message, Icon.Cloud, Icon.Rain, Icon.Snow, Icon.Fog, Icon.Partly, Icon.Phone, Icon.Pin, Icon.Star, Icon.Layout,
    Icon.Car, Icon.Radio, Icon.Clock, Icon.Widgets, Icon.Bookmark, Icon.Paper, Icon.Camera, Icon.Cup, Icon.Battery, Icon.Lock, Icon.Moon, Icon.Sun, Icon.Charge, Icon.Compass, Icon.Info, Icon.Music, Icon.Settings, Icon.Search,
)

@Composable
fun HelmIcon(icon: Icon, tint: Color, full: Dp = 32.dp, modifier: Modifier = Modifier, description: String? = null, heavy: Float = 1f) {
    val look = LocalHelm.current.look
    val size = full * LocalHelm.current.icon
    val weight = LocalHelm.current.iconStroke * heavy
    val named = if (description == null) modifier else modifier.semantics { contentDescription = Words.tr(description) }
    Spacer(
        named.size(size).drawWithCache {
            // Round line ends and a glow reach a little past the edge.
            val room = kotlin.math.ceil(this.size.minDimension / 24f * weight * if (look.glow > 0f) 1.7f else 0.8f).toInt() + 1
            val w = kotlin.math.ceil(this.size.width).toInt().coerceAtLeast(1); val h = kotlin.math.ceil(this.size.height).toInt().coerceAtLeast(1)
            val key = Stamp(icon, w, h, tint, weight, look.icons, look.crisp, look.glow > 0f)
            val picture = stamps.get(key) ?: ImageBitmap(w + 2 * room, h + 2 * room).also { out ->
                val (line, solid) = icon.paths()
                val area = this.size
                CanvasDrawScope().draw(this, layoutDirection, Canvas(out).apply { translate(room.toFloat(), room.toFloat()) }, area) { drawn(icon, line, solid, tint, weight, area.minDimension / 24f, look) }
                stamps.put(key, out)
            }
            onDrawBehind { drawImage(picture, Offset(-room.toFloat(), -room.toFloat())) }
        }
    )
}
