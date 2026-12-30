package com.helm.launcher

import android.os.Bundle
import com.helm.launcher.data.FormFactor
import com.helm.launcher.data.Language
import com.helm.launcher.data.Space
import com.helm.launcher.data.Words
import com.helm.launcher.data.Adapter
import com.helm.launcher.system.Health
import com.helm.launcher.system.LinkState
import com.helm.launcher.system.ReadoutLink
import com.helm.launcher.system.Sister
import com.helm.launcher.system.Teller
import com.helm.launcher.theme.CarSigns
import com.helm.launcher.theme.HelmTheme
import com.helm.launcher.theme.Themes
import com.helm.launcher.ui.Access
import com.helm.launcher.ui.EngineActions
import com.helm.launcher.ui.EnginePage
import com.helm.launcher.ui.Overlay
import com.helm.launcher.ui.SettingsPage
import com.helm.launcher.ui.SettingsScreen
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [27], application = android.app.Application::class)
class EngineLinkTest {
    private fun said(f: Bundle.() -> Unit) = ReadoutLink.read(Bundle().apply { putString("state", "on"); f() })

    @Test fun readsWhatCarReadoutSays() {
        val h = said {
            putDouble("rpm", 2140.0); putDouble("kmh", 62.0); putDouble("coolant", 89.0); putDouble("volts", 14.2); putDouble("fuel", 64.0); putInt("redline", 6200); putInt("score", 82)
            putBoolean("engineLight", true); putString("car", "Swift"); putStringArrayList("codes", arrayListOf("P0301", "P9999")); putStringArrayList("codeWords", arrayListOf("Cylinder 1 misfires", ""))
        }
        assertEquals(LinkState.On, h.link); assertTrue(h.running); assertEquals(2140, h.rpm); assertEquals(89, h.coolant); assertEquals(64, h.fuelPercent); assertEquals(82, h.score); assertTrue(h.warning)
        assertEquals(mapOf("P0301" to "Cylinder 1 misfires"), h.words); assertEquals(Teller.Readout, h.from)
    }

    /** What the car doesn't tell stays unknown, and never becomes a zero. */
    @Test fun nothingIsMadeUp() {
        val h = said { putDouble("volts", Double.NaN) }
        assertNull(h.rpm); assertNull(h.volts); assertNull(h.codes); assertNull(h.fuelPercent); assertNull(h.score); assertFalse(h.running); assertFalse(h.warning)
        val off = ReadoutLink.read(Bundle().apply { putString("state", "failed"); putDouble("rpm", 900.0) })
        assertEquals(LinkState.NoAnswer, off.link); assertNull("old values are dropped", off.rpm)
    }

    @Test fun asksLessAndLessOftenAndRespectsADisconnect() {
        val t = ReadoutLink.Tries()
        assertTrue(t.due(LinkState.Off, 0)); assertFalse(t.due(LinkState.NoAnswer, 10_000)); assertTrue(t.due(LinkState.NoAnswer, 15_000)); assertFalse(t.due(LinkState.NoAnswer, 30_000)); assertTrue(t.due(LinkState.NoAnswer, 45_000))
        assertFalse(t.due(LinkState.On, 50_000)); assertFalse("the driver disconnected it", t.due(LinkState.Off, 900_000)); assertTrue("a lost adapter is asked for again", t.due(LinkState.NoAnswer, 900_000))
    }
}

/** The page about the engine, in every state and on every shape of screen. */
class EngineShots : Shots() {
    @After fun english() = Words.use(Language.English)
    private val live = Health(LinkState.On, true, 89, 14.2f, 64, 3.8f, 16.8f, 3.0, false, emptyList(), rpm = 2140, kmh = 62, load = 34, redline = 6200, score = 92, car = "Maruti Suzuki Swift", from = Teller.Readout)
    private val sick = live.copy(coolant = 113, volts = 12.4f, fuelPercent = 9, warning = true, codes = listOf("P0301", "P0420"), rpm = 6400, score = 41)
    private val c = FakeCockpit.sample
    private fun page(n: String, t: HelmTheme, h: Health, s: Sister = Sister.Ready, own: Boolean = false) = shot(n, t) { Overlay(n, false) { com.helm.launcher.ui.WithBar(WithEngine(h), if (org.robolectric.RuntimeEnvironment.getApplication().resources.configuration.let { it.screenHeightDp > it.screenWidthDp }) FormFactor.Portrait else FormFactor.Landscape, NoHome) { EnginePage(h, s, if (own) c.copy(adapter = Adapter("OBDII", "00:11")) else c, object : EngineActions {}) {} } } }

    @Test fun usual() {
        page("engine-live", Themes.byId("obsidian"), live); page("engine-sick", Themes.byId("obsidian"), sick); page("engine-day", Themes.byId("porcelain"), live); page("engine-demo", Themes.byId("monaco"), live.copy(demo = true))
        page("engine-sparse", Themes.byId("dune"), Health(LinkState.On, true, rpm = 820, codes = null, from = Teller.Own), Sister.None, own = true)
        for (s in Sister.entries) page("engine-wait-$s", Themes.byId("aurora"), Health(if (s == Sister.Ready) LinkState.NoAnswer else LinkState.Off), s)
    }
    @Test @Config(qualifiers = "w800dp-h480dp-land-mdpi") fun tiny() { page("engine-tiny", Themes.byId("apex"), live); page("engine-tiny-sick", Themes.byId("gazette"), sick); page("engine-tiny-wait", Themes.byId("apex"), Health(), Sister.None); Words.use(Language.Hindi); page("engine-tiny-hindi", Themes.byId("obsidian"), sick) }
    @Test @Config(qualifiers = "w1024dp-h600dp-land-mdpi") fun small() = Themes.all.filterIndexed { i, _ -> i % 4 == 0 }.forEach { page("engine-small-${it.id}", it, live) }
    @Test @Config(qualifiers = "w1280dp-h480dp-land-mdpi") fun wide() = page("engine-wide", Themes.byId("neon"), live)
    @Test @Config(qualifiers = "w768dp-h1024dp-port-mdpi") fun tall() { page("engine-tall", Themes.byId("titanium"), sick); page("engine-tall-wait", Themes.byId("titanium"), Health(), Sister.Old) }

    private class WithEngine(private val h: Health) : FakeCockpit() { override val hasEngine = true; override val health = { h } }
    @Test fun key() = listOf("obsidian", "fjord", "breeze").forEach { cabin("engine-key-$it", Themes.byId(it), Space.Map, FormFactor.Landscape, WithEngine(sick)) }
    @Test @Config(qualifiers = "w800dp-h480dp-land-mdpi") fun keyTiny() = listOf("apex", "breeze").forEach { cabin("engine-key-tiny-$it", Themes.byId(it), Space.Map, FormFactor.Landscape, WithEngine(live)) }

    /** Lamps on, lamps off, not known, and the engine light. */
    @Test fun lamps() = listOf("halo", "sonar", "breeze", "pulse", "road").forEach { g ->
        val t = Themes.all.firstOrNull { it.gauge.name.equals(g, true) } ?: return@forEach
        listOf("on" to CarSigns(true), "off" to CarSigns(false), "unknown" to CarSigns(), "engine" to CarSigns(true, true)).forEach { (n, s) -> cabin("lamps-$g-$n", t.copy(look = t.look.copy(signs = s)), Space.Board, FormFactor.Landscape) }
    }
}

/** Every page of Settings on the screens Dashscape runs on. */
class SettingsShots : Shots() {
    @After fun english() = Words.use(Language.English)
    private val access = Access(home = true, location = true, media = false, brightness = true, onTop = false, mediaBlocked = false, mic = true, feels = true)
    private fun all(n: String, form: FormFactor, vararg ids: String) = SettingsPage.entries.forEachIndexed { i, p ->
        val t = Themes.byId(ids[i % ids.size])
        shot("set-$n-${p.name}", t) { Overlay("$n${p.name}", false) { SettingsScreen(p, {}, FakeCockpit.sample, form, !t.colors.isLight, false, access, { it?.substringAfterLast('.') }, NoSettings, version = "2.11.0") {} } }
    }
    @Test fun usual() = all("usual", FormFactor.Landscape, "obsidian")
    @Test @Config(qualifiers = "w1024dp-h600dp-land-mdpi") fun small() = all("small", FormFactor.Landscape, "monaco", "porcelain", "gazette")
    @Test @Config(qualifiers = "w800dp-h480dp-land-mdpi") fun tiny() { Words.use(Language.Hindi); all("tiny", FormFactor.Landscape, "apex") }
    @Test @Config(qualifiers = "w768dp-h1024dp-port-mdpi") fun tall() = all("tall", FormFactor.Portrait, "titanium")
}
