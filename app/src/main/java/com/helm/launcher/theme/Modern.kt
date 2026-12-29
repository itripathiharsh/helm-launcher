package com.helm.launcher.theme

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.text.font.FontWeight
import com.helm.launcher.theme.Themes.c

/** A map in the theme's own dark tones. Only the route, the water and the parks need a colour of their own. */
internal fun HelmColors.night(id: String, route: Long, water: Long, park: Long, marker: Marker = Marker.Arrow): MapPalette {
    val land = lerp(surface, Color.Black, 0.22f)
    fun up(k: Float) = lerp(land, lerp(surfaceHigh, muted, 0.55f), k)
    return MapPalette(
        id, land, Color(water), Color(park), up(0.14f), lerp(land, Color.Black, 0.45f), up(0.32f), up(0.46f), up(0.66f), up(0.92f), up(0.30f),
        lerp(muted, text, 0.10f), text, land, land, Color(route), lerp(Color(route), Color.White, 0.80f), up(0.60f), Color.White, marker = marker,
    )
}

internal fun HelmColors.day(id: String, land: Long, route: Long, water: Long, park: Long, marker: Marker = Marker.Arrow): MapPalette {
    val l = Color(land)
    return MapPalette(
        id, l, Color(water), Color(park), lerp(l, outline, 0.30f), lerp(l, outline, 0.85f), Color.White, Color.White, lerp(Color.White, outline, 0.22f), lerp(Color.White, outline, 0.50f), lerp(l, muted, 0.28f),
        muted, text, l, l, Color(route), lerp(Color(route), Color.Black, 0.40f), lerp(l, outline, 0.9f), Color.White, marker = marker,
    )
}

/** Themes in the manner of today's car screens: cards, light and your own car in the picture. Each has its own arrangement, dial, menu bar and material. */
internal fun modernThemes(): List<HelmTheme> = buildList {
    val m = Family.Modern
    c(0xFFE6EDF8, 0xFFFBFCFF, 0xFFE8EEF8, 0xFF1557E0, 0xFF56A4FF, 0xFF14203A, 0xFF4C5972, 0xFFBFCCE0, 0xFFB81222).let { k ->
        add(HelmTheme(
            "skyline", "Skyline", "White cards and one bright blue", k,
            HelmType(Fonts.sora, Fonts.manrope, FontWeight(500), FontWeight(600), tracking = -0.03f),
            BackdropStyle.Bloom, TileStyle.Frost, CornerStyle.Round, 24f, GaugeStyle.Beam, ClockStyle.Line,
            k.day("skyline", 0xFFEAEEF4, 0xFF1F6BFF, 0xFF8EC4EA, 0xFFCBE6C6), 2f, 12f,
            look = Look(m, CabinStyle.Split, PickStyle.Underline, IconStyle.Round, FaceStyle.Raised, BarStyle.Pearl, ArtStyle.Lift, EnterStyle.Rise, paint = Color(0xFFF2F5FA)),
        ))
    }
    c(0xFF0E1326, 0xFF1D233C, 0xFF2A355E, 0xFF5BF08F, 0xFF35D0E4, 0xFFF7F9FF, 0xFFABB4D0, 0xFF45517F, 0xFFFF8080).let { k ->
        add(HelmTheme(
            "voltage", "Voltage", "Three panels, a sweep of mint light", k,
            HelmType(Fonts.manrope, Fonts.manrope, FontWeight(600), FontWeight(500), tracking = -0.03f),
            BackdropStyle.Flat, TileStyle.Plate, CornerStyle.Round, 22f, GaugeStyle.Sweep, ClockStyle.Airy,
            k.night("voltage", 0xFF36A9F2, 0xFF17294E, 0xFF1A2E3C, Marker.Kite), 2f, 14f,
            look = Look(m, CabinStyle.Triptych, PickStyle.Softkey, IconStyle.Round, FaceStyle.Gel, BarStyle.Pearl, ArtStyle.Cover, EnterStyle.Rise, paint = Color(0xFF474C57)),
        ))
    }
    c(0xFF0B0716, 0xFF181029, 0xFF281C46, 0xFFFF8B66, 0xFF9B6BFF, 0xFFF7F2FF, 0xFFB7AAD2, 0xFF4B3B7A, 0xFFFF7F93).let { k ->
        add(HelmTheme(
            "afterglow", "Afterglow", "Your car on a dusk road", k,
            HelmType(Fonts.sora, Fonts.manrope, FontWeight(400), FontWeight(500), tracking = -0.04f),
            BackdropStyle.Bloom, TileStyle.Frost, CornerStyle.Round, 22f, GaugeStyle.Road, ClockStyle.Line,
            k.night("afterglow", 0xFFB48CFF, 0xFF15204A, 0xFF1A1F38, Marker.Kite), 1.75f, 12f,
            look = Look(m, CabinStyle.Hero, PickStyle.Stem, IconStyle.Round, FaceStyle.Frost, BarStyle.Pearl, ArtStyle.Cover, EnterStyle.Rise, paint = Color(0xFF6B3A44)),
        ))
    }
    c(0xFF181A25, 0xFF252836, 0xFF343849, 0xFF45C6F0, 0xFFF0689F, 0xFFF4F6FB, 0xFFB2B8CA, 0xFF4F556D, 0xFFFF8A80).let { k ->
        add(HelmTheme(
            "harbour", "Harbour", "Slate panels, blue arc, pink spark", k,
            HelmType(Fonts.grotesk, Fonts.manrope, FontWeight(500), FontWeight(500), tracking = -0.04f),
            BackdropStyle.Flat, TileStyle.Plate, CornerStyle.Round, 18f, GaugeStyle.Crescent, ClockStyle.Stacked,
            k.night("harbour", 0xFFF0689F, 0xFF1B3346, 0xFF26323A), 1.75f, 12f,
            look = Look(m, CabinStyle.Triptych, PickStyle.Stem, IconStyle.Round, FaceStyle.Raised, BarStyle.Pearl, ArtStyle.Cover, EnterStyle.Slide, paint = Color(0xFFE9ECF1)),
        ))
    }
    c(0xFFD9DFE4, 0xFFF4F7F9, 0xFFE3E9ED, 0xFF08754C, 0xFF14B9C0, 0xFF10191D, 0xFF46545C, 0xFFB4C0C8, 0xFFB01224).let { k ->
        add(HelmTheme(
            "meadow", "Meadow", "Mint light in full daylight", k,
            HelmType(Fonts.manrope, Fonts.manrope, FontWeight(600), FontWeight(600), tracking = -0.03f),
            BackdropStyle.Flat, TileStyle.Plate, CornerStyle.Round, 22f, GaugeStyle.Leaves, ClockStyle.Airy,
            k.day("meadow", 0xFFE9EDF0, 0xFF0B8A58, 0xFFA3CFE0, 0xFFC4E2C2, Marker.Kite), 2.1f, 14f,
            look = Look(m, CabinStyle.Triptych, PickStyle.Pill, IconStyle.Round, FaceStyle.Raised, BarStyle.Pearl, ArtStyle.Cover, EnterStyle.Rise, paint = Color(0xFF363B43)),
        ))
    }
    c(0xFF050708, 0xFF0F1315, 0xFF1D2427, 0xFF2FE6A8, 0xFFFF4D5E, 0xFFF4F8F7, 0xFFA5B1B0, 0xFF3D484B, 0xFFFFA15C).let { k ->
        add(HelmTheme(
            "eclipse", "Eclipse", "One ring of red and green light", k,
            HelmType(Fonts.oxanium, Fonts.barlow, FontWeight(500), FontWeight.Medium),
            BackdropStyle.Bloom, TileStyle.Aura, CornerStyle.Round, 20f, GaugeStyle.Halo, ClockStyle.Line,
            k.night("eclipse", 0xFFFF7A3C, 0xFF0C2830, 0xFF0F2019, Marker.Kite), 1.9f, 12f,
            look = Look(m, CabinStyle.Halo, PickStyle.Pill, IconStyle.Square, FaceStyle.Gel, BarStyle.Pearl, ArtStyle.Cover, EnterStyle.Zoom, paint = Color(0xFF23282B)),
        ))
    }
    c(0xFF0F0B1C, 0xFF1C1731, 0xFF2D264C, 0xFF9DA6FF, 0xFF5A48F0, 0xFFF5F4FF, 0xFFB3AED0, 0xFF4B437A, 0xFFFF8291).let { k ->
        add(HelmTheme(
            "sonar", "Sonar", "White car in waves of violet", k,
            HelmType(Fonts.sora, Fonts.manrope, FontWeight(400), FontWeight(500), tracking = -0.035f),
            BackdropStyle.Bloom, TileStyle.Aura, CornerStyle.Round, 26f, GaugeStyle.Sonar, ClockStyle.Line,
            k.night("sonar", 0xFF8E9BFF, 0xFF16244F, 0xFF1C2440), 1.9f, 12f,
            look = Look(m, CabinStyle.Sonar, PickStyle.Round, IconStyle.Round, FaceStyle.Gel, BarStyle.Pearl, ArtStyle.Lift, EnterStyle.Zoom, paint = Color(0xFFF3F4F8)),
        ))
    }
    c(0xFF090D18, 0xFF171B28, 0xFF272C3D, 0xFFA39CFF, 0xFF5143DB, 0xFFF6F7FC, 0xFFAFB5C8, 0xFF434A61, 0xFFFF8484).let { k ->
        add(HelmTheme(
            "mosaic", "Mosaic", "Tiles of every size, violet and white", k,
            HelmType(Fonts.grotesk, Fonts.grotesk, FontWeight(700), FontWeight(500), tracking = -0.035f),
            BackdropStyle.Flat, TileStyle.Plate, CornerStyle.Round, 20f, GaugeStyle.Tank, ClockStyle.Stacked,
            k.night("mosaic", 0xFF9B92FF, 0xFF13264A, 0xFF18272F), 2f, 10f,
            look = Look(m, CabinStyle.Bento, PickStyle.Tile, IconStyle.Duo, FaceStyle.Flat, BarStyle.Pearl, ArtStyle.Cover, EnterStyle.Zoom, paint = Color(0xFF8C92A4)),
        ))
    }
    c(0xFF23262F, 0xFF0C0D12, 0xFF20232C, 0xFF56E39A, 0xFF7F6CFF, 0xFFF7F8FA, 0xFFB4B9C5, 0xFF454A57, 0xFFFF8080).let { k ->
        add(HelmTheme(
            "capsule", "Capsule", "One black capsule, light at both ends", k,
            HelmType(Fonts.saira, Fonts.barlow, FontWeight(500), FontWeight.Medium, tracking = -0.01f),
            BackdropStyle.Stage, TileStyle.Plate, CornerStyle.Round, 30f, GaugeStyle.Wing, ClockStyle.Airy,
            k.night("capsule", 0xFF56E39A, 0xFF10263A, 0xFF12241B, Marker.Kite), 1.9f, 12f,
            look = Look(m, CabinStyle.Capsule, PickStyle.Round, IconStyle.Round, FaceStyle.Gel, BarStyle.Pearl, ArtStyle.Cover, EnterStyle.Zoom, paint = Color(0xFF5B616E)),
        ))
    }
    c(0xFF1237D2, 0xFF060912, 0xFF151B2E, 0xFF9DB8FF, 0xFF3D6BFF, 0xFFFFFFFF, 0xFFC4D1FF, 0xFF34447C, 0xFFFF8E8E).let { k ->
        add(HelmTheme(
            "cobalt", "Cobalt", "Black glass on electric blue", k,
            HelmType(Fonts.grotesk, Fonts.grotesk, FontWeight(500), FontWeight(500), tracking = -0.04f),
            BackdropStyle.Speckle, TileStyle.Speckle, CornerStyle.Round, 24f, GaugeStyle.Burst, ClockStyle.Dots,
            k.night("cobalt", 0xFF4C7BFF, 0xFF0C1E52, 0xFF0D1A2B), 1.8f, 12f,
            look = Look(m, CabinStyle.Quad, PickStyle.Stem, IconStyle.Square, FaceStyle.Raised, BarStyle.Pearl, ArtStyle.Cover, EnterStyle.Slide, paint = Color(0xFF2F4FC0)),
        ))
    }
    c(0xFF120820, 0xFF221237, 0xFF371D59, 0xFFE492FF, 0xFF9A3DFF, 0xFFFBF4FF, 0xFFC9B2E0, 0xFF5E3B8C, 0xFFFF8AA0).let { k ->
        add(HelmTheme(
            "orchid", "Orchid", "Frosted tiles around a glowing orb", k,
            HelmType(Fonts.sora, Fonts.manrope, FontWeight(400), FontWeight(500), tracking = -0.04f),
            BackdropStyle.Bloom, TileStyle.Frost, CornerStyle.Round, 28f, GaugeStyle.Orb, ClockStyle.Airy,
            k.night("orchid", 0xFFE492FF, 0xFF1D1E58, 0xFF241C40), 1.8f, 12f,
            look = Look(m, CabinStyle.Lounge, PickStyle.Pill, IconStyle.Duo, FaceStyle.Frost, BarStyle.Pearl, ArtStyle.Lift, EnterStyle.Rise, paint = Color(0xFFF0ECF6)),
        ))
    }
    c(0xFF0C0D10, 0xFF2A2D35, 0xFF393D47, 0xFF52CDF6, 0xFF3787FF, 0xFFF5F6F8, 0xFFBEC3CD, 0xFF5A5F6C, 0xFFFF938A).let { k ->
        add(HelmTheme(
            "graphite", "Graphite", "Satin grey tiles and a named menu", k,
            HelmType(Fonts.barlowSemi, Fonts.barlow, FontWeight.Medium, FontWeight.Medium, capsLabels = true),
            BackdropStyle.Flat, TileStyle.Satin, CornerStyle.Round, 5f, GaugeStyle.Knob, ClockStyle.Line,
            k.night("graphite", 0xFF45C8F5, 0xFF1E3546, 0xFF26332E), 1.7f, 10f,
            look = Look(m, CabinStyle.Tiles, PickStyle.Rows, IconStyle.Duo, FaceStyle.Raised, BarStyle.Pearl, ArtStyle.Cover, EnterStyle.Slide, paint = Color(0xFF5E636D)),
        ))
    }
    c(0xFF060404, 0xFF110C0B, 0xFF251A17, 0xFFE9A781, 0xFF45CFC6, 0xFFFAF1EB, 0xFFC1A79A, 0xFF5C4238, 0xFFFF7F6E).let { k ->
        add(HelmTheme(
            "copperline", "Copperline", "Hairlines of copper on black", k,
            HelmType(Fonts.sairaWide, Fonts.barlow, FontWeight(300), FontWeight.Medium),
            BackdropStyle.Stage, TileStyle.Hairline, CornerStyle.Round, 2f, GaugeStyle.Diamond, ClockStyle.Line,
            k.night("copperline", 0xFF45CFC6, 0xFF0B2B31, 0xFF14201A, Marker.Medal), 1.5f, 14f,
            look = Look(m, CabinStyle.Panorama, PickStyle.Hair, IconStyle.Square, FaceStyle.Frost, BarStyle.Hairline, ArtStyle.Cover, EnterStyle.Slide, paint = Color(0xFF6E4A38)),
        ))
    }
    c(0xFF040A1C, 0xFF0B1632, 0xFF182850, 0xFF74B6FF, 0xFF2F66E8, 0xFFF3F7FF, 0xFFA8B8DA, 0xFF35487C, 0xFFFF8787).let { k ->
        add(HelmTheme(
            "midnight", "Midnight", "Deep blue with a ring of fine light", k,
            HelmType(Fonts.manrope, Fonts.manrope, FontWeight(300), FontWeight(500), tracking = -0.035f),
            BackdropStyle.Stage, TileStyle.Plate, CornerStyle.Round, 16f, GaugeStyle.Dashes, ClockStyle.Hands,
            k.night("midnight", 0xFF5AA5FF, 0xFF0A2458, 0xFF0F2438), 1.7f, 12f,
            look = Look(m, CabinStyle.Sidebar, PickStyle.Rows, IconStyle.Round, FaceStyle.Gel, BarStyle.Pearl, ArtStyle.Fan, EnterStyle.Rise, paint = Color(0xFFB9C3D6)),
        ))
    }
}
