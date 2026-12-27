package com.helm.launcher

import com.helm.launcher.data.CarBook
import com.helm.launcher.data.Drive
import com.helm.launcher.data.DriverSlot
import com.helm.launcher.data.Fill
import com.helm.launcher.data.FormFactor
import com.helm.launcher.data.Language
import com.helm.launcher.data.Odo
import com.helm.launcher.data.Service
import com.helm.launcher.data.Space
import com.helm.launcher.data.Words
import com.helm.launcher.system.NextTurn
import com.helm.launcher.talk.Answer
import com.helm.launcher.talk.Pick
import com.helm.launcher.talk.Talk
import com.helm.launcher.theme.HelmTheme
import com.helm.launcher.theme.Themes
import com.helm.launcher.ui.Access
import com.helm.launcher.ui.DriversSheet
import com.helm.launcher.ui.FuelSheet
import com.helm.launcher.ui.OdoSheet
import com.helm.launcher.ui.Overlay
import com.helm.launcher.ui.SettingsPage
import com.helm.launcher.ui.SettingsScreen
import com.helm.launcher.ui.ShareSheet
import com.helm.launcher.ui.SosSheet
import com.helm.launcher.ui.Starting
import com.helm.launcher.ui.TalkCard
import com.helm.launcher.ui.WhoSheet
import org.junit.After
import org.junit.Test
import org.robolectric.annotation.Config

/** Voice, emergency, sharing, trips, fuel and drivers, in both languages and on the smallest unit. */
class CarShots : Shots() {
    @After fun english() = Words.use(Language.English)
    private val now = System.currentTimeMillis()
    private val trips = (12 downTo 0).map { i -> (now - i * 13 * 3_600_000L).let { Drive(it - 2_400_000, it - 60_000, 4_000.0 + 3_700 * (i % 5), 1_800_000, 21f, 26.85, 80.95, 26.9, 80.9) } }
    private val c = FakeCockpit.sample.copy(
        drivers = listOf(DriverSlot("Asha"), DriverSlot("Ravi")), odo = Odo(23_400, now - 20 * CarBook.DAY), service = Service(lastAt = now - 200 * CarBook.DAY, lastKm = 14_000),
        fills = listOf(Fill(now - 15 * CarBook.DAY, 2400.0, 24.5, 22_900), Fill(now - 5 * CarBook.DAY, 2150.0, 21.8, 23_290)),
    )
    private val maps = NextTurn("pkg.Maps", "250 m", "Turn right onto Hazratganj Road", "18 min · 7.2 km · 14:47 ETA", null)
    private fun sheets(n: String, t: HelmTheme) {
        val k = FakeCockpit(c)
        shot("$n-sos", t) { SosSheet(k.drive(), { "Kartavya Path, Khan Market, New Delhi 110001" }, {}, {}) {} }
        shot("$n-share", t) { ShareSheet(k, "I should reach Lulu Mall at 10:54.") {} }
        shot("$n-who", t) { WhoSheet(c, {}, {}) {} }
        shot("$n-drivers", t) { DriversSheet(c, {}, {}) {} }
        shot("$n-fuel", t) { FuelSheet({}) {} }
        shot("$n-odo", t) { OdoSheet(23_400, {}) {} }
        shot("$n-listening", t) { TalkCard(Talk(true), { 0.6f }, false, {}, {}, {}) {} }
        shot("$n-asks", t) { TalkCard(Talk(true, "reply I'm on my way", Answer("Send \"I'm on my way\" to Ravi Mehta?", picks = listOf(Pick("Send") {}, Pick("Cancel") {}), asks = true)), { 0.2f }, false, {}, {}, {}) {} }
        shot("$n-found", t) { TalkCard(Talk(false, "go to hazratganj", Answer(listOf("Taking you to Hazratganj", "Lucknow, Uttar Pradesh"), picks = listOf(Pick("Hazratganj Market, Lucknow", plain = true) {}, Pick("Hazratganj Crossing, Lucknow", plain = true) {}))), { 0f }, false, {}, {}, {}) {} }
    }
    private fun page(n: String, t: HelmTheme, form: FormFactor) = shot(n, t) { Overlay(n, false) { SettingsScreen(SettingsPage.Car, {}, c, form, true, false, Access(home = true, location = true, media = true, brightness = true, onTop = true, mediaBlocked = false, mic = true), { it }, NoSettings, trips = trips) {} } }
    private fun outside(n: String, t: HelmTheme, form: FormFactor) = cabin(n, t, Space.Map, form, FakeCockpit(c, turn = maps))

    @Test fun english1() { sheets("car", Themes.byId("obsidian")); outside("car-outside", Themes.byId("apex"), FormFactor.Landscape); shot("car-leading", Themes.byId("apex")) { Starting(FakeCockpit(), null, Delhi.gate) } }
    @Test @Config(qualifiers = "w1000dp-h2600dp-port-mdpi") fun wholePage() { page("car-page", Themes.byId("porcelain"), FormFactor.Landscape); Words.use(Language.Hindi); page("car-page-hindi", Themes.byId("obsidian"), FormFactor.Landscape) }
    @Test @Config(qualifiers = "w800dp-h480dp-land-mdpi") fun tiny() { Words.use(Language.Hindi); sheets("cartiny", Themes.byId("apex")); outside("cartiny-outside", Themes.byId("apex"), FormFactor.Landscape) }
    @Test @Config(qualifiers = "w768dp-h1024dp-port-mdpi") fun tall() { sheets("cartall", Themes.byId("dune")); outside("cartall-outside", Themes.byId("dune"), FormFactor.Portrait) }
}
