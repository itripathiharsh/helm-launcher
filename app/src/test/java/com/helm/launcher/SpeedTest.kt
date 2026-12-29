package com.helm.launcher

import com.helm.launcher.data.HelmConfig
import com.helm.launcher.data.Motion
import com.helm.launcher.data.Space
import com.helm.launcher.data.FormFactor
import com.helm.launcher.system.Pace
import com.helm.launcher.system.SpeedResult
import com.helm.launcher.theme.BackdropStyle
import com.helm.launcher.theme.Themes
import com.helm.launcher.theme.keptPictures
import com.helm.launcher.ui.SettingsPage
import com.helm.launcher.ui.SettingsScreen
import com.helm.launcher.ui.Access
import com.helm.launcher.ui.SlowSheet
import com.helm.launcher.ui.SpeedCard
import com.helm.launcher.ui.SpeedSheet
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SpeedTest {
    private val ms = 1_000_000L

    @Test fun countsPictures() {
        val p = Pace.of(List(90) { 20 * ms } + List(10) { 200 * ms }, 5_000 * ms)
        assertEquals(20, p.fps); assertEquals(20, p.ms); assertEquals(200, p.worst); assertEquals(100, p.pictures)
        assertEquals(Pace(0, 0, 0, 0), Pace.of(emptyList(), 1000 * ms))
        assertEquals(Pace(0, 0, 0, 0), Pace.of(listOf(ms), 0))
    }

    @Test fun onlyRealWorkCountsAsSlow() {
        assertTrue(Pace.of(List(100) { 78 * ms }, 7_000 * ms).slow)
        assertFalse(Pace.of(List(100) { 17 * ms }, 3_000 * ms).slow)
        // A handful of pictures, as while nothing moves, says nothing.
        assertFalse(Pace.of(List(5) { 90 * ms }, 5_000 * ms).slow)
    }

    @Test fun suggestsWhatTheUnitCanDo() {
        fun best(fps: Int) = SpeedResult(Pace(fps, 0, 0, 99), Pace(60, 0, 0, 99)).best
        assertEquals(Motion.Full, best(30)); assertEquals(Motion.Less, best(20)); assertEquals(Motion.Off, best(9))
    }

    @Test fun threeStepsInAndOut() {
        assertEquals(Motion.Full, HelmConfig().motion)
        Motion.entries.forEach { a -> Motion.entries.forEach { b -> assertEquals(b, HelmConfig().moving(a).moving(b).motion) } }
        // A setup from an older Dashscape, where there was only one switch.
        assertEquals(Motion.Less, HelmConfig(reduceMotion = true).motion)
    }

    @Test fun offKeepsTheTheme() = Themes.all.forEach { t ->
        val p = t.plain()
        assertEquals(t.colors, p.colors); assertEquals(t.gauge, p.gauge); assertEquals(t.look.cabin, p.look.cabin); assertEquals(t.shape.javaClass, p.shape.javaClass)
        assertTrue(p.light && p.map.flat); assertEquals(BackdropStyle.Flat, p.backdrop); assertEquals(0f, p.look.glow, 0f)
    }
}

class SpeedShots : Shots() {
    private val access = Access(home = true, location = true, media = true, brightness = false, onTop = true, mediaBlocked = false)
    private val result = SpeedResult(Pace(15, 66, 91, 50), Pace(48, 19, 28, 160))

    @Test fun sheets() {
        val t = Themes.byId("obsidian")
        shot("speed-result", t) { SpeedSheet(result, Motion.Full, "Obsidian", "2.8.0", {}, {}) }
        shot("speed-slow", t) { SlowSheet({}, {}) }
        shot("speed-card", t) { SpeedCard(Motion.Full) {} }
        shot("speed-setting", t) { SettingsScreen(SettingsPage.Layout, {}, FakeCockpit.sample.moving(Motion.Off), FormFactor.Landscape, true, false, access, { it }, NoSettings) {} }
    }

    /** Has to fit whole, because drivers photograph it. */
    @Test fun small() {
        size(800, 480)
        shot("speed-result-small", Themes.byId("obsidian").plain()) { SpeedSheet(result, Motion.Full, "Obsidian", "2.8.0", {}, {}) }
        com.helm.launcher.data.Words.use(com.helm.launcher.data.Language.Hindi)
        try { shot("speed-result-hindi", Themes.byId("afterglow")) { SpeedSheet(result, Motion.Full, "Obsidian", "2.8.0", {}, {}) }; shot("speed-slow-hindi", Themes.byId("signal")) { SlowSheet({}, {}) } } finally { com.helm.launcher.data.Words.use(com.helm.launcher.data.Language.English) }
    }

    /** Animations off: flat, but still the same theme. */
    @Test fun flatA() = flat(0)
    @Test fun flatB() = flat(1)
    private fun flat(part: Int) { size(800, 480); Themes.all.filterIndexed { i, _ -> i % 2 == part }.forEach { cabin("flat-${it.id}", it.plain(), Space.Map, FormFactor.Landscape) } }

    /** Every kept picture costs graphics memory: a handful around the map, none in long pages. The theme gallery once froze Dashscape with hundreds. */
    @Test fun fewPicturesKept() {
        size(800, 480)
        val t = Themes.byId("harbour")
        Themes.all.forEach { cabin("kept", it, Space.Map, FormFactor.Landscape); assertTrue("${it.id}: $keptPictures", keptPictures in 1..24) }
        for (s in listOf(Space.Music, Space.Phone, Space.Board, Space.Apps)) { cabin("kept", t, s, FormFactor.Landscape); assertTrue("$s: $keptPictures", keptPictures <= 16) }
        shot("kept", t) { SettingsScreen(SettingsPage.Look, {}, FakeCockpit.sample, FormFactor.Landscape, true, false, access, { it }, NoSettings) {} }
        assertEquals(0, keptPictures)
    }
}
