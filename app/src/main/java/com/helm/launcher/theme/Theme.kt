package com.helm.launcher.theme

import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import com.helm.launcher.R
import com.helm.launcher.data.ThemeTweaks
import com.helm.launcher.map.Ink

enum class GaugeStyle(val title: String) {
    Arc("Fine arc"), Needle("Chronograph"), Ring("Glow ring"), Strip("Rev strip"), HalfDisc("Half dial"), Segments("Segments"), Digits("Number only"),
    Tourer("Grand tourer"), Tube("Neon tube"), Ruler("Sliding ruler"), Meter("Meter needle"), Tape("Flight tape"), Stack("Big blocks"), Dots("LED dots"), Lcd("LCD digits"),
    Beam("Level line"), Sweep("Broad sweep"), Road("Open road"), Crescent("Crescent"), Halo("Twin halo"), Sonar("Car with waves"), Tank("Filling tile"), Wing("Side wing"),
    Burst("Sunburst"), Orb("Glowing orb"), Knob("Riding knob"), Diamond("Diamond needle"), Dashes("Fine dashes"), Leaves("Stepped sweep"),
    Cockpit("Open arc with car"), Nose("Car and fine marks"), Bonnet("Car and slim line"), Garage("Car and light bar"), Flank("Car from the side"), Marquee("Big number and car"),
    Pulse("Thick ring, outlined car"), Smile("Low arc"), Lane("Road ahead"), Breeze("Car in blue arcs"), Corsa("Racing bezel"),
}

enum class ClockStyle(val title: String) {
    Line("One line"), Analogue("Analogue"), Stacked("Stacked"), Hands("Hands only"), Airy("Centred"),
    Chrono("Chrome dial"), Flip("Flip clock"), Dots("LED dots"), Lcd("LCD digits"),
}

enum class BackdropStyle(val title: String) {
    Studio("Studio light"), Vignette("Warm glow"), Carbon("Carbon weave"), Mesh("Aurora"), Dunes("Dunes"), Horizon("Living horizon"), Flat("Plain"),
    Quilt("Quilted leather"), Grid("Neon grid"), Paper("Paper"), Wood("Walnut"), Radar("Radar rings"),
    Bloom("Colour glow"), Speckle("Fine dots"), Stage("Stage light"),
    Fins("Curved ribs"), Silk("Silk waves"), Peaks("Pale mountains"),
}

/** What the panels are made of. */
enum class TileStyle { Glass, Soft, Leather, Carbon, Metal, Bare, Lacquer, Neon, Paper, Deck, Bracket, Block, Framed, Plate, Frost, Aura, Speckle, Satin, Hairline, Contour }

enum class CornerStyle { Round, Cut, Slant }

/** The map is drawn in the theme's own colours, so it belongs to the dashboard instead of sitting on it. */
@Immutable
data class MapPalette(
    val id: String, val land: Color, val water: Color, val park: Color, val building: Color, val casing: Color,
    val small: Color, val mid: Color, val major: Color, val motorway: Color, val rail: Color,
    val label: Color, val place: Color, val halo: Color, val haze: Color,
    val route: Color, val routeEdge: Color, val routeDone: Color, val puck: Color,
    /** Thicker roads and bigger names, for screens with few pixels. */
    val bold: Float = 1f,
    val marker: Marker = Marker.Arrow,
    val dashed: Boolean = false,
    /** A leaned-back map looks deep but smears lines on a coarse screen; this keeps it flat and sharp. */
    val flat: Boolean = false,
) {
    fun road(ink: Ink): Color = when (ink) { Ink.Motorway -> motorway; Ink.Major -> major; Ink.Mid -> mid; else -> small }
}

@Immutable
data class HelmColors(
    val bg: Color, val surface: Color, val surfaceHigh: Color, val primary: Color, val secondary: Color,
    val text: Color, val muted: Color, val outline: Color, val danger: Color,
) {
    val isLight: Boolean get() = bg.luminance() > 0.4f
    val onPrimary: Color get() = readableOn(primary)
}

@Immutable
data class HelmType(
    val display: FontFamily, val body: FontFamily,
    val displayWeight: FontWeight = FontWeight.Medium, val bodyWeight: FontWeight = FontWeight.Medium,
    val tracking: Float = 0f, val capsLabels: Boolean = false,
)

@Immutable
data class HelmTheme(
    val id: String, val name: String, val mood: String, val colors: HelmColors, val type: HelmType,
    val backdrop: BackdropStyle, val tile: TileStyle, val corner: CornerStyle, val radius: Float,
    val gauge: GaugeStyle, val clock: ClockStyle, val map: MapPalette, val iconStroke: Float = 2f, val gap: Float = 12f,
    val textScale: Float = 1f, val iconScale: Float = 1f, val tileOpacity: Float = 1f, val look: Look = Look(),
    /** Drawn flat: no shadow, shine or glow. */
    val light: Boolean = false,
) {
    /** The same theme for a unit that can't keep up. Layout, shapes, colours and instruments stay. */
    fun plain(): HelmTheme = copy(light = true, backdrop = BackdropStyle.Flat, tileOpacity = 1f, look = look.copy(glow = 0f), map = map.copy(flat = true))

    val shape: Shape = HelmShape(corner, radius)
    /** Same shape language at control size. */
    val smallShape: Shape = HelmShape(corner, radius * 0.62f)

    fun number(size: TextUnit, color: Color = colors.text) = TextStyle(
        color = color, fontSize = size, lineHeight = 1.0.em, fontFamily = type.display, fontWeight = type.displayWeight,
        fontFeatureSettings = "tnum", letterSpacing = type.tracking.em,
        shadow = if (look.glow > 0f) Shadow((if (color == colors.text) colors.primary else color).copy(alpha = 0.9f), Offset.Zero, look.glow) else null,
    )
    fun title(size: TextUnit = 28.sp, color: Color = colors.text) = TextStyle(
        color = color, fontSize = size * (textScale * TEXT), lineHeight = 1.15.em, fontFamily = type.display, fontWeight = type.displayWeight,
        fontFeatureSettings = "tnum", letterSpacing = type.tracking.em,
    )
    fun body(size: TextUnit = 22.sp, color: Color = colors.text) = TextStyle(
        color = color, fontSize = size * (textScale * TEXT), lineHeight = 1.25.em, fontFamily = type.body, fontWeight = type.bodyWeight, fontFeatureSettings = "tnum",
    )
    fun label(size: TextUnit = 18.sp, color: Color = colors.muted) = body(size, color)

    fun with(t: ThemeTweaks): HelmTheme = copy(
        colors = colors.copy(
            primary = t.accent?.let { legibleAccent(Color(it or 0xFF000000L), colors) } ?: colors.primary,
            secondary = t.second?.let { legibleAccent(Color(it or 0xFF000000L), colors) } ?: colors.secondary,
        ),
        map = t.accent?.let { a -> map.copy(route = legibleAccent(Color(a or 0xFF000000L), colors)) } ?: map,
        backdrop = BackdropStyle.entries.firstOrNull { it.name == t.backdrop } ?: backdrop,
        gauge = GaugeStyle.entries.firstOrNull { it.name == t.gauge } ?: gauge,
        clock = ClockStyle.entries.firstOrNull { it.name == t.clock } ?: clock,
        radius = radius * t.cornerScale,
        textScale = textScale * t.textScale,
        iconScale = iconScale * t.iconScale,
        tileOpacity = t.tileOpacity,
    )

    /** How large pictures on buttons are next to their design size. The buttons themselves stay as easy to hit. */
    val icon: Float get() = iconScale * ICON

    private companion object { const val TEXT = 0.90f; const val ICON = 0.88f }
}

val LocalHelm = staticCompositionLocalOf { Themes.default }

/** One shape type for every theme, so corners can be switched and scaled freely. Radii are in dp. */
@Immutable
data class HelmShape(val corner: CornerStyle, val radius: Float) : Shape {
    override fun createOutline(size: Size, layoutDirection: LayoutDirection, density: Density): Outline {
        val max = size.minDimension / 2f
        val r = (radius * density.density).coerceIn(0f, max)
        return when (corner) {
            CornerStyle.Round -> rounded(size, r, r, r, r)
            CornerStyle.Cut -> Outline.Generic(Path().apply {
                moveTo(r, 0f); lineTo(size.width, 0f); lineTo(size.width, size.height - r); lineTo(size.width - r, size.height)
                lineTo(0f, size.height); lineTo(0f, r); close()
            })
            CornerStyle.Slant -> Outline.Generic(Path().apply {
                moveTo(0f, 0f); lineTo(size.width, 0f); lineTo(size.width, size.height - r); lineTo(size.width - r * 1.7f, size.height)
                lineTo(0f, size.height); close()
            })
        }
    }

    private fun rounded(s: Size, tl: Float, tr: Float, br: Float, bl: Float): Outline {
        fun c(v: Float) = androidx.compose.ui.geometry.CornerRadius(v, v)
        return Outline.Rounded(androidx.compose.ui.geometry.RoundRect(0f, 0f, s.width, s.height, c(tl), c(tr), c(br), c(bl)))
    }
}

fun contrast(a: Color, b: Color): Float {
    val x = a.luminance() + 0.05f
    val y = b.luminance() + 0.05f
    return if (x > y) x / y else y / x
}

fun readableOn(fill: Color): Color = if (contrast(Color.White, fill) >= 4.5f) Color.White else Color.Black

/** Nudges a user-picked accent lighter or darker until it is readable on the theme's surfaces. */
fun legibleAccent(pick: Color, c: HelmColors): Color {
    val target = if (c.isLight) Color.Black else Color.White
    var out = pick
    var step = 0
    while (step < 20 && minOf(contrast(out, c.surface), contrast(out, c.bg)) < 4.5f) {
        step++
        val k = step / 20f
        out = Color(pick.red + (target.red - pick.red) * k, pick.green + (target.green - pick.green) * k, pick.blue + (target.blue - pick.blue) * k)
    }
    return out
}

object Fonts {
    @OptIn(ExperimentalTextApi::class)
    private fun variable(res: Int, vararg weights: Int): FontFamily = FontFamily(
        weights.map { w -> Font(res, FontWeight(w), variationSettings = FontVariation.Settings(FontVariation.weight(w))) }
    )

    val manrope = variable(R.font.manrope, 300, 500, 600)
    val barlow = FontFamily(
        Font(R.font.barlow_regular, FontWeight.Normal), Font(R.font.barlow_medium, FontWeight.Medium), Font(R.font.barlow_semibold, FontWeight.SemiBold),
    )
    val barlowSemi = FontFamily(Font(R.font.barlow_semi_medium, FontWeight.Medium), Font(R.font.barlow_semi_semibold, FontWeight.SemiBold))
    val grotesk = variable(R.font.space_grotesk, 400, 500, 700)
    val sora = variable(R.font.sora, 300, 400, 500, 600)
    val saira = variable(R.font.saira, 500, 600, 700)
    val oxanium = variable(R.font.oxanium, 300, 500, 600)

    /** One file holds every width of Saira, from tall and narrow to wide and low. */
    @OptIn(ExperimentalTextApi::class)
    private fun saira(width: Float, vararg weights: Int): FontFamily = FontFamily(
        weights.map { w -> Font(R.font.saira, FontWeight(w), variationSettings = FontVariation.Settings(FontVariation.weight(w), FontVariation.width(width))) }
    )
    val sairaWide = saira(125f, 300, 400, 500, 600)
    val sairaTall = saira(62f, 600, 700, 800)
    /** The unit's own book face, so it costs nothing. */
    val serif = FontFamily.Serif
    val b612 = FontFamily(Font(R.font.b612_regular, FontWeight.Normal), Font(R.font.b612_bold, FontWeight.Bold))
    val b612Mono = FontFamily(Font(R.font.b612_mono_regular, FontWeight.Normal), Font(R.font.b612_mono_bold, FontWeight.Bold))
}

object Themes {
    internal fun c(bg: Long, surface: Long, high: Long, primary: Long, second: Long, text: Long, muted: Long, outline: Long, danger: Long) =
        HelmColors(Color(bg), Color(surface), Color(high), Color(primary), Color(second), Color(text), Color(muted), Color(outline), Color(danger))

    internal fun map(
        id: String, land: Long, water: Long, park: Long, building: Long, casing: Long, small: Long, mid: Long, major: Long, motorway: Long,
        label: Long, place: Long, route: Long, edge: Long, done: Long, puck: Long = 0xFFFFFFFF,
    ) = MapPalette(
        id, Color(land), Color(water), Color(park), Color(building), Color(casing), Color(small), Color(mid), Color(major), Color(motorway), lerp(Color(land), Color(label), 0.28f),
        Color(label), Color(place), Color(land), Color(land), Color(route), Color(edge), Color(done), Color(puck),
    )

    private val classic: List<HelmTheme> = listOf(
        HelmTheme(
            "obsidian", "Obsidian", "Black glass, white light",
            c(0xFF08090B, 0xFF13151A, 0xFF22252C, 0xFFF1F3F6, 0xFF6DB0FF, 0xFFF4F6F8, 0xFF9DA5B0, 0xFF3C424C, 0xFFFF6F61),
            HelmType(Fonts.manrope, Fonts.manrope, FontWeight(300), tracking = -0.035f),
            BackdropStyle.Studio, TileStyle.Glass, CornerStyle.Round, 30f, GaugeStyle.Arc, ClockStyle.Line,
            map("obsidian", 0xFF0E1014, 0xFF14202E, 0xFF12181A, 0xFF171A20, 0xFF0A0C0F, 0xFF23272F, 0xFF2D323C, 0xFF3B424E, 0xFF515A69, 0xFFA2ABB8, 0xFFE4E8EE, 0xFF4A9DFF, 0xFFD6E9FF, 0xFF3A4350),
            1.75f,
        ),
        HelmTheme(
            "heritage", "Heritage", "British green, brass and cream",
            c(0xFF08120E, 0xFF0F1D17, 0xFF1B2F27, 0xFFE7C588, 0xFFA8C3A0, 0xFFF7EEDB, 0xFFAFB59F, 0xFF41574B, 0xFFFF8272),
            HelmType(Fonts.barlowSemi, Fonts.barlow, FontWeight.Medium),
            BackdropStyle.Vignette, TileStyle.Leather, CornerStyle.Round, 26f, GaugeStyle.Needle, ClockStyle.Analogue,
            map("heritage", 0xFF0D1A15, 0xFF12302F, 0xFF13271D, 0xFF14241D, 0xFF08110D, 0xFF22362D, 0xFF2D4438, 0xFF4E5C45, 0xFF7E7550, 0xFFB4BBA2, 0xFFF1E6CC, 0xFFF0C26B, 0xFFFFF3D9, 0xFF4B5545, 0xFFFFF6E3),
        ),
        HelmTheme(
            "apex", "Apex", "Carbon, red line, race type",
            c(0xFF0A0A0B, 0xFF151517, 0xFF26262A, 0xFFFF5A47, 0xFFF4F4F5, 0xFFFAFAFA, 0xFFA9A9B0, 0xFF47474E, 0xFFFFC24A),
            HelmType(Fonts.saira, Fonts.saira, FontWeight(600), FontWeight(500), tracking = -0.015f, capsLabels = true),
            BackdropStyle.Carbon, TileStyle.Carbon, CornerStyle.Slant, 24f, GaugeStyle.Strip, ClockStyle.Line,
            map("apex", 0xFF111113, 0xFF191D24, 0xFF161817, 0xFF1A1A1D, 0xFF09090A, 0xFF28282C, 0xFF35353A, 0xFF48484F, 0xFF66666F, 0xFFA8A8B0, 0xFFF2F2F3, 0xFFFF4B36, 0xFFFFD9D3, 0xFF4A3A39),
            2.25f, 10f,
        ),
        HelmTheme(
            "aurora", "Aurora", "Northern light over deep blue",
            c(0xFF0A0B1C, 0xFF14162F, 0xFF23264A, 0xFF8DF0C4, 0xFFB7A2FF, 0xFFF1F1FC, 0xFFA9ACD0, 0xFF454A78, 0xFFFF8196),
            HelmType(Fonts.sora, Fonts.manrope, FontWeight(300), tracking = -0.045f),
            BackdropStyle.Mesh, TileStyle.Glass, CornerStyle.Round, 38f, GaugeStyle.Ring, ClockStyle.Airy,
            map("aurora", 0xFF101230, 0xFF0F2A4A, 0xFF14243A, 0xFF181A3C, 0xFF0A0B20, 0xFF262A54, 0xFF333868, 0xFF484D88, 0xFF6A66B0, 0xFFA9AEDB, 0xFFECEBFF, 0xFF6DF2B8, 0xFFE2FFF2, 0xFF3D4672),
            1.75f, 14f,
        ),
        HelmTheme(
            "titanium", "Titanium", "Machined metal, clear numbers",
            c(0xFF12151A, 0xFF1D2127, 0xFF2D333B, 0xFF6BE0D2, 0xFFFFC07A, 0xFFF1F4F6, 0xFFA7B1BC, 0xFF4B555F, 0xFFFF8074),
            HelmType(Fonts.grotesk, Fonts.grotesk, FontWeight(500), FontWeight(500), tracking = -0.045f),
            BackdropStyle.Studio, TileStyle.Metal, CornerStyle.Cut, 22f, GaugeStyle.Segments, ClockStyle.Line,
            map("titanium", 0xFF1A1E24, 0xFF20323F, 0xFF1E2828, 0xFF22272E, 0xFF13161B, 0xFF313840, 0xFF3D4650, 0xFF525D69, 0xFF72808E, 0xFFAEB8C2, 0xFFEEF2F5, 0xFF3FE0CC, 0xFFDDFFFA, 0xFF46525C),
            2f, 10f,
        ),
        HelmTheme(
            "nocturne", "Nocturne", "Almost nothing, for long nights",
            c(0xFF000000, 0xFF0C0907, 0xFF1B1410, 0xFFF0954A, 0xFFC0733F, 0xFFF0D6C4, 0xFFAD8B78, 0xFF3E2E25, 0xFFFF6A58),
            HelmType(Fonts.oxanium, Fonts.oxanium, FontWeight(300), FontWeight(500)),
            BackdropStyle.Flat, TileStyle.Bare, CornerStyle.Round, 22f, GaugeStyle.Digits, ClockStyle.Line,
            map("nocturne", 0xFF000000, 0xFF0A0D10, 0xFF070604, 0xFF0B0806, 0xFF000000, 0xFF1C140F, 0xFF271B14, 0xFF38271C, 0xFF4F3625, 0xFF94745F, 0xFFD9B8A2, 0xFFE8812F, 0xFF5C2F0E, 0xFF33231A, 0xFFF6DDCB),
            1.5f,
        ),
        HelmTheme(
            "porcelain", "Porcelain", "Bright, soft and precise",
            c(0xFFE6E9EE, 0xFFFFFFFF, 0xFFEDF0F5, 0xFF1450D2, 0xFF0B7F78, 0xFF0F141B, 0xFF4F5966, 0xFFB9C1CC, 0xFFB81222),
            HelmType(Fonts.manrope, Fonts.manrope, FontWeight(500), tracking = -0.04f),
            BackdropStyle.Studio, TileStyle.Soft, CornerStyle.Round, 30f, GaugeStyle.Arc, ClockStyle.Line,
            map("porcelain", 0xFFEEF0F3, 0xFFB4D4EE, 0xFFD3E8D4, 0xFFE2E5EA, 0xFFCDD3DB, 0xFFFFFFFF, 0xFFFFFFFF, 0xFFFFF1CF, 0xFFFFD98F, 0xFF4E5865, 0xFF161C25, 0xFF1F63F0, 0xFF0C3C9E, 0xFFA3AFC0),
        ),
        HelmTheme(
            "dune", "Dune", "Sunlit sand and copper",
            c(0xFFEADFCD, 0xFFFFFBF3, 0xFFF3EADB, 0xFFA63E14, 0xFF7A5A12, 0xFF261A10, 0xFF5E4E3E, 0xFFC9B99F, 0xFFAF1420),
            HelmType(Fonts.sora, Fonts.manrope, FontWeight(400), tracking = -0.045f),
            BackdropStyle.Dunes, TileStyle.Soft, CornerStyle.Round, 34f, GaugeStyle.HalfDisc, ClockStyle.Line,
            map("dune", 0xFFF3EADB, 0xFFB5D3D3, 0xFFD9DFB9, 0xFFE8DCC8, 0xFFD5C5AB, 0xFFFFFDF8, 0xFFFFFDF8, 0xFFFFE6BF, 0xFFF7C489, 0xFF66533F, 0xFF2A1D12, 0xFFC4481A, 0xFF7C2807, 0xFFBDA98E),
        ),
    )

    val all: List<HelmTheme> = classic + signatureThemes() + crispThemes() + modernThemes() + premiumThemes()

    /** Names from Dashscape 1, so an updated unit opens in the closest new look instead of a random one. */
    private val renamed = mapOf(
        "plumbline" to "obsidian", "horizon" to "aurora", "rally" to "apex", "ember" to "heritage", "gridstone" to "titanium", "veil" to "aurora", "tidepool" to "titanium",
        "blueprint" to "aurora", "velvet" to "heritage", "phosphor" to "heritage", "adapt" to "nocturne", "paper" to "dune", "paper_night" to "heritage", "concrete" to "porcelain", "concrete_night" to "obsidian",
    )

    val default: HelmTheme get() = all[0]
    fun byId(id: String): HelmTheme = all.firstOrNull { it.id == id } ?: all.firstOrNull { it.id == renamed[id] } ?: default
    fun current(id: String): String = byId(id).id

    val accents: List<Long> = listOf(
        0xFF6DB0FF, 0xFF6BE0D2, 0xFF8DF0C4, 0xFFB6E35A, 0xFFE7C588, 0xFFFFB04A, 0xFFFF8A3D, 0xFFFF5A47, 0xFFF58FB4, 0xFFB7A2FF, 0xFFF1F3F6,
    )
}
