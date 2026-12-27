package com.helm.launcher

import com.helm.launcher.data.Adapter
import com.helm.launcher.data.CarBook
import com.helm.launcher.data.FormFactor
import com.helm.launcher.data.Language
import com.helm.launcher.data.Paper
import com.helm.launcher.data.PaperKind
import com.helm.launcher.data.Space
import com.helm.launcher.data.SpeedUnit
import com.helm.launcher.data.Tag
import com.helm.launcher.data.Words
import com.helm.launcher.system.Health
import com.helm.launcher.system.LinkState
import com.helm.launcher.system.Notice
import com.helm.launcher.system.NoticeKind
import com.helm.launcher.theme.HelmTheme
import com.helm.launcher.theme.Themes
import com.helm.launcher.ui.Access
import com.helm.launcher.ui.AdapterSheet
import com.helm.launcher.ui.CameraAhead
import com.helm.launcher.ui.CrashCard
import com.helm.launcher.ui.NoticeCard
import com.helm.launcher.ui.Overlay
import com.helm.launcher.ui.PaperSheet
import com.helm.launcher.ui.SettingsPage
import com.helm.launcher.ui.SettingsScreen
import com.helm.launcher.ui.TagSheet
import org.junit.After
import org.junit.Test
import org.robolectric.annotation.Config

/** Limits, cameras, reminders, car health and the crash question. */
class AlertShots : Shots() {
    @After fun english() = Words.use(Language.English)
    private val now = System.currentTimeMillis()
    private val c = FakeCockpit.sample.copy(
        papers = listOf(Paper(PaperKind.Insurance, 20281109), Paper(PaperKind.Puc, 20200101)), tag = Tag(215.0, now - 2 * CarBook.DAY), adapter = Adapter("OBDII", "00:11"), wake = true, crashWatch = true, cameras = true, speedVolume = 2,
    )
    private val health = Health(LinkState.On, true, 88, 14.1f, 62, 4.2f, 15.4f, 3.0, true, listOf("P0301", "P0420"))
    private val access = Access(home = true, location = true, media = true, brightness = true, onTop = false, mediaBlocked = false, mic = true, feels = true)

    private fun cards(n: String, t: HelmTheme) {
        shot("$n-crash", t) { CrashCard({}) {} }
        shot("$n-break", t) { NoticeCard(Notice(NoticeKind.Break, "Time for a break?", "You have been driving for 2 h 5 min"), "Places to eat nearby", onAct = {}) {} }
        shot("$n-hot", t) { NoticeCard(Notice(NoticeKind.Hot, "The engine is too hot", "Stop as soon as it is safe and let it cool down. 118 °C"), null, onAct = {}) {} }
        shot("$n-camera", t) { CameraAhead(300, SpeedUnit.Kmh) }
        shot("$n-paper", t) { PaperSheet(PaperKind.Insurance, c.papers[0], {}) {} }
        shot("$n-tag", t) { TagSheet(c.tag, {}) {} }
        shot("$n-adapter", t) { AdapterSheet(listOf(Adapter("OBDII", "00:11"), Adapter("Car audio", "00:12")), c.adapter, {}, {}) {} }
    }
    private fun page(n: String, t: HelmTheme, p: SettingsPage) = shot(n, t) { Overlay(n, false) { SettingsScreen(p, {}, c, FormFactor.Landscape, true, false, access, { it }, NoSettings, health = health) {} } }

    @Test fun wide() = cards("alert", Themes.byId("obsidian"))
    @Test @Config(qualifiers = "w800dp-h480dp-land-mdpi") fun tiny() { Words.use(Language.Hindi); cards("alert-tiny", Themes.byId("apex")) }
    @Test @Config(qualifiers = "w768dp-h1024dp-port-mdpi") fun tall() = cards("alert-tall", Themes.byId("porcelain"))
    @Test @Config(qualifiers = "w1000dp-h2600dp-port-mdpi") fun pages() {
        page("alert-page-car", Themes.byId("obsidian"), SettingsPage.Car); page("alert-page-driving", Themes.byId("porcelain"), SettingsPage.Driving); page("alert-page-voice", Themes.byId("obsidian"), SettingsPage.Talk); page("alert-page-apps", Themes.byId("obsidian"), SettingsPage.Apps)
        Words.use(Language.Hindi); page("alert-page-car-hindi", Themes.byId("porcelain"), SettingsPage.Car); page("alert-page-driving-hindi", Themes.byId("obsidian"), SettingsPage.Driving)
    }
    /** Every kind of speedometer with the road's sign beside it. */
    @Test fun signs() = Themes.all.distinctBy { it.gauge }.forEach { t -> cabin("sign-${t.gauge.name}", t, Space.Map, FormFactor.Landscape, FakeCockpit(posted = 50f)); cabin("sign-board-${t.gauge.name}", t, Space.Board, FormFactor.Landscape, FakeCockpit(posted = 100f)) }
}
