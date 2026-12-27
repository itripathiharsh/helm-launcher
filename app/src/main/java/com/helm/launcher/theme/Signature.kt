package com.helm.launcher.theme

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import com.helm.launcher.theme.Themes.c
import com.helm.launcher.theme.Themes.map

/** Themes that change the whole cabin: where things sit, what they are made of and how they move, not only their colour. */
internal fun signatureThemes(): List<HelmTheme> = listOf(
    HelmTheme(
        "monaco", "Monaco", "Twin chrome dials around the map",
        c(0xFF050A16, 0xFF0D162C, 0xFF1C2947, 0xFFD5E2F7, 0xFFFF4B40, 0xFFF6F3EA, 0xFFA9B6CF, 0xFF465677, 0xFFFF7A6E),
        HelmType(Fonts.sairaWide, Fonts.barlow, FontWeight(400), FontWeight.Medium),
        BackdropStyle.Quilt, TileStyle.Lacquer, CornerStyle.Round, 22f, GaugeStyle.Tourer, ClockStyle.Chrono,
        map("monaco", 0xFF0A1226, 0xFF0E2B4D, 0xFF10242C, 0xFF111B33, 0xFF060C1A, 0xFF22304F, 0xFF2E3F63, 0xFF4A5E88, 0xFF8092B8, 0xFFA9B7D3, 0xFFF3F0E6, 0xFFFF4B40, 0xFFFFDAD4, 0xFF44506C).copy(marker = Marker.Medal),
        1.75f,
        look = Look(Family.Signature, CabinStyle.Cluster, PickStyle.Lamp, IconStyle.Duo, FaceStyle.Chrome, BarStyle.Slot, ArtStyle.Disc, EnterStyle.Rise),
    ),
    HelmTheme(
        "neon", "Neon City", "Glowing glass floating on the map",
        c(0xFF080414, 0xFF120828, 0xFF241246, 0xFF3FE3FF, 0xFFFF4FB0, 0xFFF8F0FF, 0xFFBBA3E0, 0xFF6A38A8, 0xFFFF7B7B),
        HelmType(Fonts.oxanium, Fonts.oxanium, FontWeight(500), FontWeight(500)),
        BackdropStyle.Grid, TileStyle.Neon, CornerStyle.Cut, 26f, GaugeStyle.Tube, ClockStyle.Airy,
        map("neon", 0xFF090418, 0xFF0A1A4A, 0xFF0D1030, 0xFF150A30, 0xFF4B1F8F, 0xFF1D0E3E, 0xFF3A1670, 0xFF8A2BD6, 0xFFFF4FB0, 0xFFBFA6EA, 0xFFFFFFFF, 0xFF3FE3FF, 0xFFE4FBFF, 0xFF40306A).copy(marker = Marker.Kite),
        1.75f,
        look = Look(Family.Signature, CabinStyle.Islands, PickStyle.Glow, IconStyle.Square, FaceStyle.Neon, BarStyle.Tube, ArtStyle.Cover, EnterStyle.Zoom, glow = 22f),
    ),
    HelmTheme(
        "cassette", "Cassette", "A hi-fi stack with real keys",
        c(0xFF1A110B, 0xFF2A1F18, 0xFF43332A, 0xFFFFA245, 0xFFF0DDB4, 0xFFFAEEDA, 0xFFCBB394, 0xFF76594A, 0xFFFF8571),
        HelmType(Fonts.saira, Fonts.barlow, FontWeight(600), FontWeight.Medium, capsLabels = true),
        BackdropStyle.Wood, TileStyle.Deck, CornerStyle.Round, 12f, GaugeStyle.Meter, ClockStyle.Flip,
        map("cassette", 0xFF231913, 0xFF1F3438, 0xFF2A2C1B, 0xFF2C211A, 0xFF140D09, 0xFF3F3027, 0xFF544135, 0xFF7C5F48, 0xFFC08A4E, 0xFFD3BC9C, 0xFFFBF0DD, 0xFFFF9A3A, 0xFFFFF0D9, 0xFF5D4A3D).copy(marker = Marker.Arrow),
        2.25f, 10f,
        look = Look(Family.Signature, CabinStyle.Deck, PickStyle.Key, IconStyle.Round, FaceStyle.Key, BarStyle.Slot, ArtStyle.Tape, EnterStyle.Slide),
    ),
    HelmTheme(
        "altitude", "Altitude", "Flight deck: tapes, soft keys, black glass",
        c(0xFF000000, 0xFF070B0D, 0xFF15222A, 0xFF35E878, 0xFFF067FF, 0xFFF3F8F6, 0xFFA6BAB4, 0xFF4B6963, 0xFFFFB52E),
        HelmType(Fonts.b612, Fonts.b612, FontWeight.Bold, FontWeight.Normal, capsLabels = true),
        BackdropStyle.Radar, TileStyle.Bracket, CornerStyle.Round, 3f, GaugeStyle.Tape, ClockStyle.Line,
        map("altitude", 0xFF000000, 0xFF05263F, 0xFF04160B, 0xFF0A1114, 0xFF000000, 0xFF1C2A2F, 0xFF2B3E44, 0xFF47636A, 0xFF7E9DA3, 0xFF9DB4B0, 0xFFFFFFFF, 0xFFEE55FF, 0xFF2A0030, 0xFF3D4A4D).copy(marker = Marker.Plane),
        2f, 8f,
        look = Look(Family.Signature, CabinStyle.Flight, PickStyle.Softkey, IconStyle.Square, FaceStyle.Bezel, BarStyle.Cells, ArtStyle.Cover, EnterStyle.None),
    ),
    HelmTheme(
        "gazette", "Gazette", "Ink on paper, set like a newspaper",
        c(0xFFF3EEE2, 0xFFFBF8F0, 0xFFE9E2D2, 0xFF9C1C1C, 0xFF1D3A63, 0xFF14110D, 0xFF554D42, 0xFF8C8171, 0xFFB01212),
        HelmType(Fonts.serif, Fonts.serif, FontWeight.Bold, FontWeight.Normal, tracking = -0.02f),
        BackdropStyle.Paper, TileStyle.Paper, CornerStyle.Round, 0f, GaugeStyle.Ruler, ClockStyle.Line,
        map("gazette", 0xFFF7F2E6, 0xFFAFCBD8, 0xFFD7DFBC, 0xFFEAE2D0, 0xFF6B6152, 0xFFFFFFFF, 0xFFFFFFFF, 0xFFF3CF72, 0xFFDD6A4B, 0xFF4F473C, 0xFF14110D, 0xFF1A43B8, 0xFFFFFFFF, 0xFFA99F8D).copy(marker = Marker.Medal, dashed = true),
        1.6f, 14f,
        look = Look(Family.Signature, CabinStyle.Columns, PickStyle.Word, IconStyle.Square, FaceStyle.Ink, BarStyle.Hairline, ArtStyle.Print, EnterStyle.Slide),
    ),
)

/**
 * For 800 x 480 units and other coarse or weak screens. A soft shadow or a one-and-a-quarter pixel line turns to mush there,
 * so these are built from whole pixels and flat colour, which also makes them the lightest themes to draw.
 */
internal fun crispThemes(): List<HelmTheme> = listOf(
    HelmTheme(
        "signal", "Signal", "Big colour blocks. Made for 480-pixel screens",
        c(0xFF000000, 0xFF12171C, 0xFF2A323A, 0xFFFFD60A, 0xFF35C2FF, 0xFFFFFFFF, 0xFFC6CFD7, 0xFF74808C, 0xFFFF7D70),
        HelmType(Fonts.sairaTall, Fonts.barlow, FontWeight(700), FontWeight.SemiBold),
        BackdropStyle.Flat, TileStyle.Block, CornerStyle.Round, 0f, GaugeStyle.Stack, ClockStyle.Line,
        map("signal", 0xFF12171C, 0xFF14426F, 0xFF173A22, 0xFF1D242B, 0xFF000000, 0xFF434E59, 0xFF62707D, 0xFF97A4B0, 0xFFE0A21B, 0xFFE6ECF1, 0xFFFFFFFF, 0xFF35C2FF, 0xFF00121C, 0xFF56626D).crisp(),
        2.5f, 4f, 1.04f,
        look = Look(
            Family.Crisp, CabinStyle.Console, PickStyle.Block, IconStyle.Square, FaceStyle.Flat, BarStyle.Cells, ArtStyle.Cover, crisp = true,
            blocks = listOf(0xFF0B5FD0, 0xFFB0186E, 0xFF0B7538, 0xFF6A3FC4, 0xFFA84E00, 0xFFC2242A, 0xFF4A5560).map { Color(it) },
        ),
    ),
    HelmTheme(
        "matrix", "Matrix", "Amber LED dots. Made for 480-pixel screens",
        c(0xFF060400, 0xFF0E0A04, 0xFF261C0B, 0xFFFFB31A, 0xFF4DFF88, 0xFFFFDA8F, 0xFFD6A146, 0xFF77561A, 0xFFFF8263),
        HelmType(Fonts.b612, Fonts.b612, FontWeight.Bold, FontWeight.Bold),
        BackdropStyle.Flat, TileStyle.Framed, CornerStyle.Round, 0f, GaugeStyle.Dots, ClockStyle.Dots,
        map("matrix", 0xFF0B0803, 0xFF10212A, 0xFF10190A, 0xFF171006, 0xFF000000, 0xFF44310D, 0xFF644813, 0xFF96691A, 0xFFDB9C2A, 0xFFE8B75C, 0xFFFFE9BD, 0xFF4DFF88, 0xFF00240E, 0xFF55441F).crisp(),
        2.5f, 6f,
        look = Look(Family.Crisp, CabinStyle.Deck, PickStyle.Invert, IconStyle.Square, FaceStyle.Framed, BarStyle.Cells, ArtStyle.Pixel, crisp = true),
    ),
    HelmTheme(
        "quartz", "Quartz", "Black on LCD, clear in full sun. Made for 480-pixel screens",
        c(0xFFC4CEB1, 0xFFD5DEC4, 0xFFB6C1A1, 0xFF1B2614, 0xFF3F5B2B, 0xFF10170C, 0xFF343F28, 0xFF4B583C, 0xFF8A0F0F),
        HelmType(Fonts.saira, Fonts.b612, FontWeight(700), FontWeight.Bold),
        BackdropStyle.Flat, TileStyle.Framed, CornerStyle.Round, 0f, GaugeStyle.Lcd, ClockStyle.Lcd,
        map("quartz", 0xFFD5DEC4, 0xFF9DB1A3, 0xFFC3CEAA, 0xFFC5CFB2, 0xFF6B7859, 0xFFF1F6E6, 0xFFF1F6E6, 0xFFA9B593, 0xFF7F8D69, 0xFF2C3621, 0xFF10170C, 0xFF10170C, 0xFFF1F6E6, 0xFF8F9B7B).crisp(),
        2.5f, 6f,
        look = Look(Family.Crisp, CabinStyle.Columns, PickStyle.Invert, IconStyle.Square, FaceStyle.Framed, BarStyle.Cells, ArtStyle.Mono, crisp = true),
    ),
)

private fun MapPalette.crisp() = copy(bold = 1.3f, marker = Marker.Block, flat = true)
