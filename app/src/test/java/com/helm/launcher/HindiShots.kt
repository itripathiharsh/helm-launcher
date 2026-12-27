package com.helm.launcher

import androidx.compose.runtime.Composable
import com.helm.launcher.data.FormFactor
import com.helm.launcher.data.HelmConfig
import com.helm.launcher.data.Language
import com.helm.launcher.data.Space
import com.helm.launcher.data.Words
import com.helm.launcher.map.Offline
import com.helm.launcher.map.Route
import com.helm.launcher.map.Trek
import com.helm.launcher.map.Via
import com.helm.launcher.system.Update
import com.helm.launcher.theme.Family
import com.helm.launcher.theme.HelmTheme
import com.helm.launcher.theme.Themes
import com.helm.launcher.ui.Access
import com.helm.launcher.ui.Overlay
import com.helm.launcher.ui.SettingsPage
import com.helm.launcher.ui.SettingsScreen
import com.helm.launcher.ui.SetupScreen
import org.junit.After
import org.junit.Test
import org.robolectric.annotation.Config

/** The new screens, and every screen in Hindi: the words are longer or taller than the English ones. */
class NewShots : Shots() {
    private val access = Access(home = false, location = true, media = false, brightness = false, onTop = false, mediaBlocked = false)
    private val o = Themes.byId("obsidian")
    @After fun english() = Words.use(Language.English)

    private fun panel(name: String, theme: HelmTheme, content: @Composable () -> Unit) = shot(name, theme) { Overlay(name, false, content) }
    private fun ready(): Trek.Ready = Delhi.route.let { r ->
        fun like(seconds: Double, toll: Boolean?, vias: List<Via> = emptyList()) = Route(r.dest, r.x, r.y, r.steps, seconds, vias, toll)
        val first = like(r.seconds, false, listOf(Via(Delhi.gate.copy(name = "Khan Market"), r.meters / 2)))
        Trek.Ready(first, listOf(first, like(r.seconds * 1.3, null), like(r.seconds * 1.6, null)))
    }

    @Test fun newScreens() {
        val c = FakeCockpit.sample.copy(avoidTolls = true)
        cabin("new-route", o, Space.Map, FormFactor.Landscape, FakeCockpit(c, journey = ready()))
        cabin("new-route-tall", o, Space.Map, FormFactor.Portrait, FakeCockpit(c, journey = ready()))
        panel("new-saving", o) { SettingsScreen(SettingsPage.Places, {}, c, FormFactor.Landscape, true, false, access, { it }, NoSettings, Offline(done = 40, total = 120)) {} }
        panel("new-update", o) { SettingsScreen(SettingsPage.System, {}, c, FormFactor.Landscape, true, false, access, { it }, NoSettings, update = Update("2.2.0", ""), version = "2.1.0") {} }
    }

    @Test @Config(qualifiers = "w800dp-h480dp-land-mdpi") fun tinyRoute() = cabin("new-route-tiny", o, Space.Map, FormFactor.Landscape, FakeCockpit(journey = ready()))

    /** The themes with their own layout, in their tightest places: Hindi, a choice of routes and Settings on the smallest screen. */
    @Test @Config(qualifiers = "w800dp-h480dp-land-mdpi") fun newThemesTight() = Themes.all.filter { it.look.family != Family.Classic }.forEach { t ->
        Words.use(Language.Hindi)
        cabin("new-hindi-${t.id}", t, Space.Map, FormFactor.Landscape, FakeCockpit(journey = FakeCockpit.going(900.0)))
        Words.use(Language.English)
        cabin("new-ready-${t.id}", t, Space.Map, FormFactor.Landscape, FakeCockpit(journey = ready()))
        panel("new-settings-${t.id}", t) { SettingsScreen(SettingsPage.Driving, {}, FakeCockpit.sample, FormFactor.Landscape, true, false, access, { it }, NoSettings) {} }
    }

    private fun spaces(name: String, theme: HelmTheme, form: FormFactor) {
        Words.use(Language.Hindi)
        Space.entries.forEach { cabin("$name-${it.name}", theme, it, form) }
        cabin("$name-Guiding", theme, Space.Map, form, FakeCockpit(journey = FakeCockpit.going(900.0)))
        cabin("$name-Ready", theme, Space.Map, form, FakeCockpit(journey = ready()))
    }

    @Test fun hindiCockpit() = spaces("hindi", Themes.byId("porcelain"), FormFactor.Landscape)
    @Test @Config(qualifiers = "w800dp-h480dp-land-mdpi") fun hindiTiny() = spaces("hindi-tiny", Themes.byId("apex"), FormFactor.Landscape)
    @Test @Config(qualifiers = "w768dp-h1024dp-port-mdpi") fun hindiTall() = spaces("hindi-tall", Themes.byId("heritage"), FormFactor.Portrait)

    @Test fun hindiPanels() {
        Words.use(Language.Hindi)
        for (p in SettingsPage.entries) panel("hindi-settings-${p.name}", o) { SettingsScreen(p, {}, FakeCockpit.sample, FormFactor.Landscape, true, false, access, { it }, NoSettings) {} }
        for (i in 0..3) panel("hindi-setup-$i", Themes.byId("aurora")) { androidx.compose.runtime.key(i) { SetupScreen(HelmConfig(), FormFactor.Landscape, true, access, NoSettings, i) {} } }
        cabin("hindi-parked", Themes.byId("apex"), Space.Map, FormFactor.Landscape, FakeCockpit(speed = null))
        cabin("hindi-first-run", Themes.byId("titanium"), Space.Map, FormFactor.Landscape, FakeCockpit(HelmConfig(), granted = false))
    }
}
