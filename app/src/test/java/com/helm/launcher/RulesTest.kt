package com.helm.launcher

import androidx.compose.ui.graphics.Color
import com.helm.launcher.data.ConfigStore
import com.helm.launcher.data.FormFactor
import com.helm.launcher.data.HelmConfig
import com.helm.launcher.data.LayoutPreset
import com.helm.launcher.data.Side
import com.helm.launcher.data.ThemeTweaks
import com.helm.launcher.data.pagesFor
import com.helm.launcher.system.PlayClock
import com.helm.launcher.system.Plays
import com.helm.launcher.system.Sky
import com.helm.launcher.system.Song
import com.helm.launcher.system.SpeedFilter
import com.helm.launcher.system.Sun
import com.helm.launcher.system.TripMeter
import com.helm.launcher.system.WeatherRepo
import com.helm.launcher.theme.BackdropStyle
import com.helm.launcher.theme.EnterStyle
import com.helm.launcher.theme.Family
import com.helm.launcher.theme.Look
import com.helm.launcher.theme.Marker
import com.helm.launcher.theme.Themes
import com.helm.launcher.theme.contrast
import com.helm.launcher.ui.toDisplaySpeed
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** The promises in docs/REQUIREMENTS.md, checked for every theme. */
class RulesTest {
    @Test fun aSongCountsOnlyWhenItWasReallyHeard() {
        val c = PlayClock()
        assertFalse(c.update("a", true, 0, 200_000, 1_000))
        assertFalse("skipped after ten seconds", c.update("b", true, 0, 200_000, 11_000))
        assertFalse("paused after twenty", c.update("b", false, 20_000, 200_000, 31_000))
        assertNull(c.wait())
        assertFalse("time on pause is not listening", c.update("b", true, 20_000, 200_000, 500_000))
        assertEquals(10_000L, c.wait())
        assertTrue("half a minute in all", c.update("b", true, 30_000, 200_000, 510_000))
        assertFalse("once per listen", c.update("b", true, 60_000, 200_000, 540_000))
        assertFalse("starts again on repeat", c.update("b", true, 0, 200_000, 680_000))
        assertTrue("and counts again", c.update("b", true, 30_000, 200_000, 710_000))
        assertFalse("nothing on", c.update(null, true, 0, 0, 900_000))
        assertNull(c.wait())
    }

    @Test fun theMostPlayedSongComesFirst() {
        assertEquals("Sindoor Se", Song("p", "Sindoor Se - From \"Eetha\"").shortTitle)
        assertEquals("Kesariya", Song("p", "Kesariya (From \"Brahmastra\")").shortTitle)
        assertEquals("Far From Home", Song("p", "Far From Home").shortTitle)
        var all = emptyList<Song>()
        listOf("One", "Two", "Two", "Three").forEachIndexed { i, s -> all = Plays.add(all, Song("p", s, "x", "id$i"), i.toLong()) }
        assertEquals("ties go to the latest", listOf("Two", "Three", "One"), all.map { it.title })
        assertEquals(2, all.first().plays)
        all = Plays.add(all, Song("p", "ONE", "X"), 9)
        assertEquals("the same song in other letters", 3, all.size)
        assertEquals("the link is kept", "id0", all.first().uri)
        repeat(400) { all = Plays.add(all, Song("p", "n$it"), 100L + it) }
        assertTrue(all.size <= 200 && all.any { it.title == "Two" } && all.any { it.title == "n399" })
    }

    @Test fun everyThemeIsReadable() {
        for (t in Themes.all) {
            val c = t.colors
            for ((where, back) in listOf("bg" to c.bg, "surface" to c.surface, "surfaceHigh" to c.surfaceHigh)) {
                assertTrue("${t.id} text on $where ${contrast(c.text, back)}", contrast(c.text, back) >= 7f)
                assertTrue("${t.id} muted on $where ${contrast(c.muted, back)}", contrast(c.muted, back) >= 4.5f)
            }
            assertTrue("${t.id} primary", contrast(c.primary, c.surface) >= 4.5f)
            assertTrue("${t.id} danger", contrast(c.danger, c.surface) >= 4.5f)
            assertTrue("${t.id} on primary", contrast(c.onPrimary, c.primary) >= 4.5f)
        }
    }

    @Test fun anyAccentStaysReadableOnAnyTheme() {
        val picks = Themes.accents + listOf(0xFF0000FF, 0xFF000000, 0xFFFFFFFF, 0xFFFF0000, 0xFF202020)
        for (t in Themes.all) for (a in picks) {
            val c = t.with(ThemeTweaks(accent = a)).colors
            assertTrue("${t.id} ${a.toString(16)}", contrast(c.primary, c.surface) >= 4.5f && contrast(c.primary, c.bg) >= 4.5f)
            assertTrue(contrast(c.onPrimary, c.primary) >= 4.5f)
        }
    }

    /** The first eight keep the Dashscape 2 look. Every later one has to change more than colour: its place for things, its dial, its menu bar. */
    @Test fun newThemesChangeMoreThanColour() {
        // Viridian 2.0 is meant to be Viridian, only without the slanted sides.
        val again = Themes.byId("viridian-2")
        val first = Themes.byId("viridian")
        assertEquals(first.copy(id = again.id, name = again.name, mood = again.mood, look = first.look.copy(full = true)), again)
        val (old, new) = Themes.all.filter { it != again }.partition { it.look.family == Family.Classic }
        assertEquals(8, old.size)
        assertTrue(old.all { it.look == Look() && it.map.bold == 1f && it.map.marker == Marker.Arrow && !it.map.flat && !it.map.dashed })
        assertEquals(new.size, new.map { it.gauge }.toSet().size)
        assertEquals(new.size, new.map { listOf(it.look.cabin, it.look.pick, it.look.art) }.toSet().size)
        assertTrue(new.none { it.gauge in old.map { o -> o.gauge } })
        // Thin lines, soft light and slow movement are what a 480-line screen shows worst.
        val crisp = new.filter { it.look.family == Family.Crisp }
        assertTrue(crisp.size >= 3)
        for (t in crisp) assertTrue(t.id, t.look.crisp && t.look.glow == 0f && t.look.enter == EnterStyle.None && t.map.flat && t.map.bold > 1f && t.backdrop == BackdropStyle.Flat)
    }

    @Test fun themesAreDistinctAndHaveBothDayAndNight() {
        assertEquals(Themes.all.size, Themes.all.map { it.id }.toSet().size)
        assertTrue(Themes.all.count { it.colors.isLight } >= 2)
        val d = HelmConfig()
        assertFalse(Themes.byId(d.nightTheme).colors.isLight)
        assertTrue(Themes.byId(d.dayTheme).colors.isLight)
        assertEquals(d.nightTheme, Themes.byId(d.nightTheme).id)
        assertEquals(d.dayTheme, Themes.byId(d.dayTheme).id)
        assertTrue(contrast(Color.White, Color.Black) > 20f)
    }

    @Test fun backupSurvivesARoundTripAndOldOrBrokenFiles() {
        val json = Json { encodeDefaults = true }
        val c = HelmConfig(onboarded = true, driverSide = Side.Right, layouts = mapOf(FormFactor.Portrait to LayoutPreset.Calm.pages(FormFactor.Portrait, Side.Right)))
        assertEquals(c, ConfigStore.decode(json.encodeToString(HelmConfig.serializer(), c)))
        val old = ConfigStore.decode("""{"nightTheme":"rally","dayTheme":"paper","somethingNew":[1,2]}""")!!
        assertEquals("a Dashscape 1 theme becomes its closest new one", "apex", old.nightTheme)
        assertTrue(Themes.byId(old.dayTheme).colors.isLight)
        assertEquals(2, old.version)
        assertEquals(HelmConfig().themeMode, ConfigStore.decode("""{"themeMode":"Sideways"}""")!!.themeMode)
        assertEquals(1.6f, ConfigStore.decode("""{"uiScale":99}""")!!.uiScale)
        // A new unit starts a little smaller and without Android's bars; what a driver has already saved stays as it was.
        ConfigStore.decode("{}")!!.let { assertEquals(listOf(0.9f, 0.9f, 0.85f), listOf(it.tweaks.textScale, it.tweaks.iconScale, it.uiScale)); assertTrue(it.hideSystemBars) }
        ConfigStore.decode("""{"uiScale":1.0,"hideSystemBars":false,"tweaks":{"textScale":1.0,"iconScale":1.0}}""")!!.let { assertEquals(listOf(1f, 1f, 1f), listOf(it.tweaks.textScale, it.tweaks.iconScale, it.uiScale)); assertFalse(it.hideSystemBars) }
        assertNull(ConfigStore.decode("not json"))
        assertTrue(HelmConfig().pagesFor(FormFactor.Landscape).isNotEmpty())
    }

    @Test fun formFactorsMatchRealUnits() {
        val cases = mapOf(
            (1024f to 600f) to FormFactor.Landscape, (1280f to 720f) to FormFactor.Landscape, (2000f to 1200f) to FormFactor.Landscape, (800f to 480f) to FormFactor.Landscape,
            (1920f to 720f) to FormFactor.UltraWide, (1280f to 480f) to FormFactor.UltraWide, (768f to 1024f) to FormFactor.Portrait, (1080f to 1920f) to FormFactor.Portrait,
        )
        for ((s, f) in cases) assertEquals("$s", f, FormFactor.of(s.first, s.second))
    }

    @Test fun sunKnowsDayFromNight() {
        val noonDelhi = 1_782_023_400_000L // 21 Jun 2026 06:30 UTC, local noon
        assertTrue(Sun.elevation(28.6, 77.2, noonDelhi) > 80)
        assertTrue(Sun.isDay(28.6, 77.2, noonDelhi))
        assertFalse(Sun.isDay(28.6, 77.2, noonDelhi + 12 * 3_600_000L))
        assertTrue("midnight sun", Sun.isDay(71.0, 25.8, noonDelhi + 15 * 3_600_000L))
    }

    @Test fun tripAddsUpAndIgnoresGaps() {
        val m = TripMeter()
        for (s in 0..60) m.add(20f, s * 1000L, 5L) // 20 m/s for a minute
        assertEquals(1200.0, m.trip.meters, 0.5)
        assertEquals(20f, m.trip.averageMps, 0.1f)
        m.pause(); m.add(20f, 10_000_000L, 5L)
        assertEquals(1200.0, m.trip.meters, 0.5)
        m.reset(9L); assertEquals(0.0, m.trip.meters, 0.0)
    }

    @Test fun speedIgnoresJitterAndWorksWithoutGpsSpeed() {
        val f = SpeedFilter()
        assertEquals(0f, f.next(0.5f, 28.0, 77.0, 1000), 0f)
        assertEquals(0f, f.next(null, 28.0, 77.0, 2000), 0f)
        assertEquals(11.1f, f.next(null, 28.0001, 77.0, 3000), 0.2f)
        val c = HelmConfig(speedCorrection = 3)
        assertEquals(0f, c.toDisplaySpeed(0f), 0f)
        assertEquals(39f, c.toDisplaySpeed(10f), 0.01f)
    }

    @Test fun weatherAsksForARoundedPositionOnly() {
        val u = WeatherRepo.url(28.613939, 77.209023)
        assertTrue(u, "latitude=28.61&" in u && "longitude=77.21&" in u && u.startsWith("https://"))
        assertEquals(Sky.Storm, WeatherRepo.sky(95))
        assertEquals(Sky.Clear, WeatherRepo.sky(0))
    }
}
