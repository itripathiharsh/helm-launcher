package com.helm.launcher.theme

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import com.helm.launcher.theme.Themes.c

/** Whole cockpits, each drawn after a show car's screens. No two share a layout and a dial. */
internal fun premiumThemes(): List<HelmTheme> = buildList {
    val m = Family.Premium
    c(0xFF07090C, 0xFF0E1217, 0xFF232A32, 0xFF12D69B, 0xFF7E6BE8, 0xFFF4F6F8, 0xFFA2ABB6, 0xFF3A424D, 0xFFFF7272).let { k ->
        val first = HelmTheme(
            "viridian", "Viridian", "A cockpit drawn with one line of green light", k,
            HelmType(Fonts.manrope, Fonts.manrope, FontWeight(700), FontWeight(600), tracking = -0.02f),
            BackdropStyle.Flat, TileStyle.Contour, CornerStyle.Round, 20f, GaugeStyle.Cockpit, ClockStyle.Line,
            k.night("viridian", 0xFF9B8CF0, 0xFF0C1A26, 0xFF0D1A17, Marker.Kite).copy(land = k.bg, halo = k.bg, haze = k.bg), 1.9f, 12f,
            look = Look(m, CabinStyle.Visor, PickStyle.Gear, IconStyle.Round, FaceStyle.Flat, BarStyle.Hairline, ArtStyle.Fan, EnterStyle.Zoom, paint = Color(0xFFF1F2F5)),
        )
        add(first)
        // The same cockpit without the slanted sides: the line follows the edge of the screen, and nothing is left over in the corners.
        add(first.copy(id = "viridian-2", name = "Viridian 2.0", mood = "The same green line, out to every corner", look = first.look.copy(full = true)))
    }
    c(0xFF191A21, 0xFF262730, 0xFF34353F, 0xFF6BA6FF, 0xFF1F6BFF, 0xFFF3F4F8, 0xFFB1B3C0, 0xFF4C4E5C, 0xFFFF8A84).let { k ->
        add(HelmTheme(
            "riviera", "Riviera", "A blue car in a slate showroom", k,
            HelmType(Fonts.grotesk, Fonts.manrope, FontWeight(500), FontWeight(500), tracking = -0.03f),
            BackdropStyle.Fins, TileStyle.Plate, CornerStyle.Round, 18f, GaugeStyle.Nose, ClockStyle.Line,
            k.night("riviera", 0xFF2F7BFF, 0xFF1E2A44, 0xFF25302F), 1.9f, 14f,
            look = Look(m, CabinStyle.Showroom, PickStyle.Bare, IconStyle.Round, FaceStyle.Flat, BarStyle.Pearl, ArtStyle.Cover, EnterStyle.Rise, paint = Color(0xFF1F6FF2), turn = Color(0xFF1F62E6)),
        ))
    }
    c(0xFFE1EAF0, 0xFFFFFFFF, 0xFFEEF1F5, 0xFF14171C, 0xFF2F7CF0, 0xFF0B0D10, 0xFF535B66, 0xFFC6CED7, 0xFFB3121F).let { k ->
        add(HelmTheme(
            "alabaster", "Alabaster", "White rooms, one black car", k,
            HelmType(Fonts.grotesk, Fonts.manrope, FontWeight(500), FontWeight(600), tracking = -0.03f),
            BackdropStyle.Silk, TileStyle.Frost, CornerStyle.Round, 20f, GaugeStyle.Bonnet, ClockStyle.Line,
            k.day("alabaster", 0xFFF7F8FA, 0xFF0B0B0D, 0xFFBFD9EA, 0xFFDDEBDD), 2f, 14f,
            look = Look(m, CabinStyle.Showroom, PickStyle.Tab, IconStyle.Round, FaceStyle.Raised, BarStyle.Pearl, ArtStyle.Lift, EnterStyle.Rise, paint = Color(0xFF17181B), turn = Color(0xFF08090B)),
        ))
    }
    c(0xFF101118, 0xFF1D1E27, 0xFF2C2D38, 0xFFEBD57E, 0xFFF0B429, 0xFFF6F4EC, 0xFFB0AEA4, 0xFF474851, 0xFFFF877B).let { k ->
        add(HelmTheme(
            "bullion", "Bullion", "Near black, with gold where it matters", k,
            HelmType(Fonts.manrope, Fonts.manrope, FontWeight(600), FontWeight(600), tracking = -0.02f),
            BackdropStyle.Stage, TileStyle.Plate, CornerStyle.Round, 16f, GaugeStyle.Garage, ClockStyle.Line,
            k.night("bullion", 0xFFF0DC8C, 0xFF1A2438, 0xFF222A26, Marker.Medal), 2f, 12f,
            look = Look(m, CabinStyle.Showroom, PickStyle.Stem, IconStyle.Duo, FaceStyle.Raised, BarStyle.Cells, ArtStyle.Cover, EnterStyle.Slide, paint = Color(0xFF7A5C40)),
        ))
    }
    c(0xFF0D0E10, 0xFF18191C, 0xFF2A2C31, 0xFFFF7F35, 0xFF3E8BFF, 0xFFF7F8F9, 0xFFB2B5BC, 0xFF4A4D55, 0xFFFF7D7D).let { k ->
        val sea = k.copy(surface = Color(0xFF102C42), surfaceHigh = Color(0xFF1D4762), muted = Color(0xFF9FBACB))
        add(HelmTheme(
            "fjord", "Fjord", "Deep blue map, four cards, orange light", k,
            HelmType(Fonts.manrope, Fonts.manrope, FontWeight(600), FontWeight(500), tracking = -0.02f),
            BackdropStyle.Flat, TileStyle.Contour, CornerStyle.Round, 10f, GaugeStyle.Flank, ClockStyle.Line,
            sea.night("fjord", 0xFF4B93FF, 0xFF0A1D33, 0xFF0F3A3C), 1.9f, 10f,
            look = Look(m, CabinStyle.Quarters, PickStyle.Flush, IconStyle.Round, FaceStyle.Flat, BarStyle.Pearl, ArtStyle.Cover, EnterStyle.Slide, paint = Color(0xFFF1F2F4)),
        ))
    }
    c(0xFF171E2C, 0xFF232A36, 0xFF343E50, 0xFF7AB6FF, 0xFF8059E0, 0xFFF6F8FC, 0xFFB3BCCB, 0xFF4B566A, 0xFFFF8989).let { k ->
        add(HelmTheme(
            "parade", "Parade", "Your apps, a white car, light behind it all", k,
            HelmType(Fonts.manrope, Fonts.manrope, FontWeight(400), FontWeight(600), tracking = -0.03f),
            BackdropStyle.Bloom, TileStyle.Plate, CornerStyle.Round, 16f, GaugeStyle.Marquee, ClockStyle.Line,
            k.night("parade", 0xFFFFFFFF, 0xFF1C2C44, 0xFF253238), 2f, 12f,
            look = Look(m, CabinStyle.Parade, PickStyle.Dock, IconStyle.Round, FaceStyle.Gel, BarStyle.Pearl, ArtStyle.Cover, EnterStyle.Rise, paint = Color(0xFFF4F5F7)),
        ))
    }
    c(0xFF07080B, 0xFF14161A, 0xFF23272E, 0xFF22CFF2, 0xFF08EE86, 0xFFFAFBFC, 0xFFA9AFB9, 0xFF3D434D, 0xFFFF6F6F).let { k ->
        add(HelmTheme(
            "pulse", "Pulse", "One thick ring, green into cyan", k,
            HelmType(Fonts.manrope, Fonts.manrope, FontWeight(800), FontWeight(600), tracking = -0.03f),
            BackdropStyle.Bloom, TileStyle.Frost, CornerStyle.Round, 22f, GaugeStyle.Pulse, ClockStyle.Line,
            k.night("pulse", 0xFFFF7D2E, 0xFF10222E, 0xFF13241F), 2f, 14f,
            look = Look(m, CabinStyle.Arena, PickStyle.Float, IconStyle.Round, FaceStyle.Frost, BarStyle.Pearl, ArtStyle.Cover, EnterStyle.Zoom, paint = Color(0xFF23272E)),
        ))
    }
    c(0xFF08090D, 0xFF15171D, 0xFF262A33, 0xFF25C4FF, 0xFFFF5A4E, 0xFFF7F9FC, 0xFFA8AEBB, 0xFF3F4552, 0xFFFF7A70).let { k ->
        add(HelmTheme(
            "vector", "Vector", "Blue arc, red mark, your car in lines", k,
            HelmType(Fonts.sora, Fonts.manrope, FontWeight(600), FontWeight(500), tracking = -0.04f),
            BackdropStyle.Stage, TileStyle.Plate, CornerStyle.Round, 16f, GaugeStyle.Smile, ClockStyle.Line,
            k.night("vector", 0xFF9FC4FF, 0xFF12233A, 0xFF162522, Marker.Kite), 1.9f, 12f,
            look = Look(
                m, CabinStyle.Trio, PickStyle.Tint, IconStyle.Round, FaceStyle.Gel, BarStyle.Pearl, ArtStyle.Cover, EnterStyle.Slide, paint = Color(0xFF23272E),
                blocks = listOf(0xFF39CBFF, 0xFFFF6A5E, 0xFF45DE8C, 0xFFFFB648, 0xFFB79BFF, 0xFF4FE0D0, 0xFFC9CFDA).map { Color(it) },
            ),
        ))
    }
    c(0xFF141617, 0xFF202324, 0xFF313638, 0xFF17E3D6, 0xFF45E07C, 0xFFF5F8F8, 0xFFABB4B5, 0xFF454C4E, 0xFFFF7B7B).let { k ->
        add(HelmTheme(
            "lagoon", "Lagoon", "Everything inside a frame of turquoise", k,
            HelmType(Fonts.barlowSemi, Fonts.barlow, FontWeight.SemiBold, FontWeight.Medium),
            BackdropStyle.Flat, TileStyle.Contour, CornerStyle.Round, 22f, GaugeStyle.Lane, ClockStyle.Line,
            k.night("lagoon", 0xFF17E3D6, 0xFF122C33, 0xFF1D2C25), 2f, 12f,
            look = Look(m, CabinStyle.Lens, PickStyle.Bare, IconStyle.Square, FaceStyle.Gel, BarStyle.Round, ArtStyle.Cover, EnterStyle.Zoom, paint = Color(0xFFDDE4E5)),
        ))
    }
    c(0xFFE7EEF6, 0xFFFFFFFF, 0xFFEDF2F9, 0xFF1460E0, 0xFF63B3FF, 0xFF10151D, 0xFF505B6B, 0xFFC7D2E0, 0xFFB51221).let { k ->
        add(HelmTheme(
            "breeze", "Breeze", "Open, white and quiet", k,
            HelmType(Fonts.manrope, Fonts.manrope, FontWeight(500), FontWeight(600), tracking = -0.02f),
            BackdropStyle.Peaks, TileStyle.Frost, CornerStyle.Round, 22f, GaugeStyle.Breeze, ClockStyle.Line,
            k.day("breeze", 0xFFEEF2F7, 0xFF2B7BFF, 0xFFA9CFEA, 0xFFD0E7CE, Marker.Kite), 2f, 14f,
            look = Look(m, CabinStyle.Atelier, PickStyle.Soft, IconStyle.Round, FaceStyle.Raised, BarStyle.Pearl, ArtStyle.Lift, EnterStyle.Rise, paint = Color(0xFFF3F5F8)),
        ))
    }
    c(0xFF05070B, 0xFF0C0F14, 0xFF1D2230, 0xFF1FCDEB, 0xFF1F63FF, 0xFFFFFFFF, 0xFFA3ABBA, 0xFF363D4E, 0xFFFF6B6B).let { k ->
        add(HelmTheme(
            "corsa", "Corsa", "A racing dial in a heavy bezel", k,
            HelmType(Fonts.manrope, Fonts.manrope, FontWeight(800), FontWeight(600), tracking = -0.03f),
            BackdropStyle.Flat, TileStyle.Contour, CornerStyle.Round, 12f, GaugeStyle.Corsa, ClockStyle.Line,
            k.night("corsa", 0xFFFFB020, 0xFF0C1D33, 0xFF10201D, Marker.Kite), 2f, 12f,
            look = Look(m, CabinStyle.Track, PickStyle.Ring, IconStyle.Square, FaceStyle.Framed, BarStyle.Round, ArtStyle.Cover, EnterStyle.Slide, paint = Color(0xFF1D2230)),
        ))
    }
}
