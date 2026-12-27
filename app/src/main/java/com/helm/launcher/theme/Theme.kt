package com.helm.launcher.theme

import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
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

enum class GaugeStyle(val title: String) {
    Arc("Thin arc"), Needle("Needle dial"), Segments("Segments"), HalfDisc("Half disc"), Level("Liquid level"), Strip("Rev strip"),
    Ring("Glow ring"), Tape("Sliding tape"), Bar("Bold bar"), Blocks("Blocks"), TwinArcs("Twin arcs"), Digits("Number only"),
}

enum class ClockStyle(val title: String) {
    Line("One line"), Analogue("Analogue"), Stacked("Stacked"), Heavy("Heavy"), Framed("Framed"), Hands("Hands only"), Airy("Airy"),
}

enum class BackdropStyle(val title: String) {
    Hairlines("Hairlines"), Vignette("Warm glow"), Flat("Plain"), Paper("Paper layers"), Waves("Waves"), Stripe("Rally stripe"),
    Mesh("Soft aurora"), Grid("Drawing grid"), Split("Two-tone"), Horizon("Living horizon"),
}

enum class TileStyle { Filled, Outline, Glass, Bare, Raised }

enum class CornerStyle { Round, Cut, Arch, Sheet, Slant }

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
    /** Space to remove after the clock's colon, in em. One fixed-width face pushes its colon to the left of a digit-wide cell. */
    val colonTuck: Float = 0f,
)

@Immutable
data class HelmTheme(
    val id: String, val name: String, val mood: String, val colors: HelmColors, val type: HelmType,
    val backdrop: BackdropStyle, val tile: TileStyle, val corner: CornerStyle, val radius: Float,
    val gauge: GaugeStyle, val clock: ClockStyle, val iconStroke: Float = 2f, val gap: Float = 12f,
    val textScale: Float = 1f, val tileOpacity: Float = 1f,
) {
    val shape: Shape = HelmShape(corner, radius)
    /** Same shape language at control size. */
    val smallShape: Shape = HelmShape(if (corner == CornerStyle.Arch || corner == CornerStyle.Sheet) CornerStyle.Round else corner, radius * 0.6f)

    fun number(size: TextUnit, color: Color = colors.text) = TextStyle(
        color = color, fontSize = size, lineHeight = 1.0.em, fontFamily = type.display, fontWeight = type.displayWeight,
        fontFeatureSettings = "tnum", letterSpacing = type.tracking.em,
    )
    fun title(size: TextUnit = 28.sp, color: Color = colors.text) = TextStyle(
        color = color, fontSize = size * textScale, lineHeight = 1.15.em, fontFamily = type.display, fontWeight = type.displayWeight,
        fontFeatureSettings = "tnum", letterSpacing = type.tracking.em,
    )
    fun body(size: TextUnit = 22.sp, color: Color = colors.text) = TextStyle(
        color = color, fontSize = size * textScale, lineHeight = 1.25.em, fontFamily = type.body, fontWeight = type.bodyWeight, fontFeatureSettings = "tnum",
    )
    fun label(size: TextUnit = 18.sp, color: Color = colors.muted) = body(size, color)

    fun with(t: ThemeTweaks): HelmTheme = copy(
        colors = t.accent?.let { a -> colors.copy(primary = legibleAccent(Color(a or 0xFF000000L), colors)) } ?: colors,
        backdrop = BackdropStyle.entries.firstOrNull { it.name == t.backdrop } ?: backdrop,
        gauge = GaugeStyle.entries.firstOrNull { it.name == t.gauge } ?: gauge,
        clock = ClockStyle.entries.firstOrNull { it.name == t.clock } ?: clock,
        radius = radius * t.cornerScale,
        textScale = t.textScale,
        tileOpacity = t.tileOpacity,
    )
}

val LocalHelm = staticCompositionLocalOf { Themes.default }

/** One shape type for every theme, so corners can be switched and scaled freely. Radii are in dp. */
@Immutable
data class HelmShape(val corner: CornerStyle, val radius: Float) : Shape {
    override fun createOutline(size: Size, layoutDirection: LayoutDirection, density: Density): Outline {
        val max = size.minDimension / 2f
        val r = (radius * density.density).coerceIn(0f, max)
        val small = (minOf(8f, radius) * density.density).coerceIn(0f, max)
        return when (corner) {
            CornerStyle.Round -> rounded(size, r, r, r, r)
            CornerStyle.Arch, CornerStyle.Sheet -> rounded(size, r, r, small, small)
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
    val b612 = FontFamily(Font(R.font.b612_regular, FontWeight.Normal), Font(R.font.b612_bold, FontWeight.Bold))
    val b612Mono = FontFamily(Font(R.font.b612_mono_regular, FontWeight.Normal), Font(R.font.b612_mono_bold, FontWeight.Bold))
}

object Themes {
    private fun c(bg: Long, surface: Long, high: Long, primary: Long, second: Long, text: Long, muted: Long, outline: Long, danger: Long) =
        HelmColors(Color(bg), Color(surface), Color(high), Color(primary), Color(second), Color(text), Color(muted), Color(outline), Color(danger))

    val all: List<HelmTheme> = listOf(
        HelmTheme(
            "plumbline", "Plumbline", "Calm and exact",
            c(0xFF0B0E11, 0xFF14191E, 0xFF1F262D, 0xFF7FD1C7, 0xFFE3B778, 0xFFEEF2F4, 0xFFA3AFB8, 0xFF5F6D78, 0xFFFF7A6B),
            HelmType(Fonts.manrope, Fonts.manrope, FontWeight(300), tracking = -0.02f),
            BackdropStyle.Hairlines, TileStyle.Filled, CornerStyle.Round, 20f, GaugeStyle.Arc, ClockStyle.Line, 1.75f, 12f,
        ),
        HelmTheme(
            "horizon", "Horizon", "The sky outside, on your dash",
            c(0xFF0A1220, 0xFF111B2C, 0xFF1D2A40, 0xFFFFC38A, 0xFF9CC4FF, 0xFFF3F5FA, 0xFFB1BCD0, 0xFF66758F, 0xFFFF8276),
            HelmType(Fonts.sora, Fonts.manrope, FontWeight(300), tracking = -0.03f),
            BackdropStyle.Horizon, TileStyle.Glass, CornerStyle.Round, 26f, GaugeStyle.Ring, ClockStyle.Airy, 1.75f, 14f,
        ),
        HelmTheme(
            "rally", "Night Rally", "Sharp and sporty",
            c(0xFF101010, 0xFF1B1B1B, 0xFF292929, 0xFFFFC53D, 0xFFF2F2F2, 0xFFFAFAF7, 0xFFB0B0AA, 0xFF707070, 0xFFFF6B5E),
            HelmType(Fonts.saira, Fonts.saira, FontWeight(600), FontWeight(500), tracking = -0.01f, capsLabels = true),
            BackdropStyle.Stripe, TileStyle.Filled, CornerStyle.Slant, 18f, GaugeStyle.Strip, ClockStyle.Line, 2.25f, 8f,
        ),
        HelmTheme(
            "ember", "Ember Coil", "Warm analogue dials",
            c(0xFF0D0806, 0xFF18100C, 0xFF251913, 0xFFFF9E4A, 0xFFE0B08A, 0xFFF7E6D8, 0xFFB89F8E, 0xFF7A6353, 0xFFFF6F61),
            HelmType(Fonts.barlowSemi, Fonts.barlow, FontWeight.Medium),
            BackdropStyle.Vignette, TileStyle.Raised, CornerStyle.Round, 32f, GaugeStyle.Needle, ClockStyle.Analogue, 2f, 12f,
        ),
        HelmTheme(
            "gridstone", "Gridstone", "Bold blocks, big numbers",
            c(0xFF16181B, 0xFF212429, 0xFF2D3138, 0xFFC6F04F, 0xFF8FB8FF, 0xFFF4F5F6, 0xFFABB1BA, 0xFF69717D, 0xFFFF7B72),
            HelmType(Fonts.grotesk, Fonts.grotesk, FontWeight(700), FontWeight(500), tracking = -0.04f),
            BackdropStyle.Flat, TileStyle.Filled, CornerStyle.Round, 4f, GaugeStyle.Segments, ClockStyle.Stacked, 2.5f, 8f,
        ),
        HelmTheme(
            "veil", "Polar Veil", "Airy northern light",
            c(0xFF0C0D1A, 0xFF161830, 0xFF222545, 0xFF8FE3B5, 0xFFB9A6FF, 0xFFEFF0FA, 0xFFA6A9C9, 0xFF636790, 0xFFFF7D8E),
            HelmType(Fonts.manrope, Fonts.manrope, FontWeight(300), tracking = -0.03f),
            BackdropStyle.Mesh, TileStyle.Glass, CornerStyle.Round, 32f, GaugeStyle.Ring, ClockStyle.Airy, 1.75f, 16f,
        ),
        HelmTheme(
            "tidepool", "Tidepool", "Fluid and soft",
            c(0xFF071318, 0xFF0D1F27, 0xFF163039, 0xFF5CD6E8, 0xFF9BE3B0, 0xFFE6F5F7, 0xFF93B1B8, 0xFF4F7580, 0xFFFF8073),
            HelmType(Fonts.sora, Fonts.sora, FontWeight(500), FontWeight(400), tracking = -0.02f),
            BackdropStyle.Waves, TileStyle.Filled, CornerStyle.Round, 44f, GaugeStyle.Level, ClockStyle.Line, 2f, 12f,
        ),
        HelmTheme(
            "blueprint", "Blueprint", "Drawn like a plan",
            c(0xFF0A1A33, 0xFF102447, 0xFF19325E, 0xFF9CC9FF, 0xFFFFD08A, 0xFFEAF2FF, 0xFFA3B8D9, 0xFF5C7AA8, 0xFFFF8A80),
            HelmType(Fonts.b612, Fonts.b612, FontWeight.Normal, FontWeight.Normal, capsLabels = true),
            BackdropStyle.Grid, TileStyle.Outline, CornerStyle.Round, 0f, GaugeStyle.Tape, ClockStyle.Framed, 1.75f, 16f,
        ),
        HelmTheme(
            "velvet", "Velvet Lounge", "Late-night listening",
            c(0xFF160B12, 0xFF23131D, 0xFF33202B, 0xFFF0A6C0, 0xFFD8B46A, 0xFFF8EBF0, 0xFFBFA3AF, 0xFF80606E, 0xFFFF7F6E),
            HelmType(Fonts.manrope, Fonts.manrope, FontWeight(300), tracking = -0.01f),
            BackdropStyle.Split, TileStyle.Raised, CornerStyle.Arch, 48f, GaugeStyle.TwinArcs, ClockStyle.Hands, 1.75f, 12f,
        ),
        HelmTheme(
            "phosphor", "Phosphor", "Old terminal, no gimmicks",
            c(0xFF050805, 0xFF0C120C, 0xFF162016, 0xFF7BE07B, 0xFFE0C060, 0xFFD9F2D9, 0xFF8FB08F, 0xFF4C6E4C, 0xFFFF7566),
            HelmType(Fonts.b612Mono, Fonts.b612Mono, FontWeight.Normal, FontWeight.Normal, tracking = -0.04f, capsLabels = true, colonTuck = 0.35f),
            BackdropStyle.Flat, TileStyle.Outline, CornerStyle.Cut, 14f, GaugeStyle.Blocks, ClockStyle.Line, 2f, 10f,
        ),
        HelmTheme(
            "adapt", "Dark Adapt", "Almost nothing, for long nights",
            c(0xFF000000, 0xFF0E0B0A, 0xFF1C1614, 0xFFF09A4A, 0xFFC98A5A, 0xFFF0D9CC, 0xFFB39282, 0xFF75594E, 0xFFFF5A4A),
            HelmType(Fonts.oxanium, Fonts.oxanium, FontWeight(300), FontWeight(500)),
            BackdropStyle.Flat, TileStyle.Bare, CornerStyle.Round, 16f, GaugeStyle.Digits, ClockStyle.Line, 1.5f, 12f,
        ),
        HelmTheme(
            "paper", "Paper Relief", "Soft daylight",
            c(0xFFF3EFE6, 0xFFFFFDF7, 0xFFE6E0D2, 0xFF0F5C4D, 0xFF8A3F16, 0xFF1E1B16, 0xFF575145, 0xFF857C6B, 0xFFA81E1E),
            HelmType(Fonts.sora, Fonts.manrope, FontWeight(400), tracking = -0.03f),
            BackdropStyle.Paper, TileStyle.Raised, CornerStyle.Sheet, 28f, GaugeStyle.HalfDisc, ClockStyle.Line, 2f, 14f,
        ),
        HelmTheme(
            "paper_night", "Paper Night", "Paper Relief after sunset",
            c(0xFF14120E, 0xFF1E1B16, 0xFF2B2720, 0xFF7CCDB8, 0xFFE8A47C, 0xFFF1ECE0, 0xFFB3AA98, 0xFF756C5C, 0xFFFF7D70),
            HelmType(Fonts.sora, Fonts.manrope, FontWeight(400), tracking = -0.03f),
            BackdropStyle.Paper, TileStyle.Raised, CornerStyle.Sheet, 28f, GaugeStyle.HalfDisc, ClockStyle.Line, 2f, 14f,
        ),
        HelmTheme(
            "concrete", "Concrete Day", "Built for direct sun",
            c(0xFFE4E7EA, 0xFFF7F8F9, 0xFFD3D8DD, 0xFF1D4ED0, 0xFF9A3412, 0xFF14181C, 0xFF474F58, 0xFF6E7883, 0xFFB3141D),
            HelmType(Fonts.barlow, Fonts.barlow, FontWeight.SemiBold),
            BackdropStyle.Flat, TileStyle.Outline, CornerStyle.Round, 8f, GaugeStyle.Bar, ClockStyle.Heavy, 2.5f, 12f,
        ),
        HelmTheme(
            "concrete_night", "Concrete Night", "Concrete Day after sunset",
            c(0xFF101316, 0xFF1A1E23, 0xFF272D34, 0xFF8DB0FF, 0xFFF0A57F, 0xFFEEF1F4, 0xFFA7B0BA, 0xFF66707B, 0xFFFF7B74),
            HelmType(Fonts.barlow, Fonts.barlow, FontWeight.SemiBold),
            BackdropStyle.Flat, TileStyle.Outline, CornerStyle.Round, 8f, GaugeStyle.Bar, ClockStyle.Heavy, 2.5f, 12f,
        ),
    )

    val default: HelmTheme get() = all[0]
    fun byId(id: String): HelmTheme = all.firstOrNull { it.id == id } ?: default

    val accents: List<Long> = listOf(
        0xFF7FD1C7, 0xFF5CD6E8, 0xFF8DB0FF, 0xFFB9A6FF, 0xFFF0A6C0, 0xFFFF7A6B, 0xFFFF9E4A, 0xFFFFC53D, 0xFFC6F04F, 0xFF7BE07B, 0xFFF2F2F2,
    )
}
