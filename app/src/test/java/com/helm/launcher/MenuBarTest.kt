package com.helm.launcher

import android.content.Intent
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.test.click
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.dp
import com.helm.launcher.system.AppInfo
import com.helm.launcher.data.FormFactor
import com.helm.launcher.data.LayoutPreset
import com.helm.launcher.data.Space
import com.helm.launcher.data.ThemeTweaks
import com.helm.launcher.system.DriveState
import com.helm.launcher.theme.HelmTheme
import com.helm.launcher.theme.LocalHelm
import com.helm.launcher.theme.Themes
import com.helm.launcher.theme.contrast
import com.helm.launcher.ui.CockpitScreen
import com.helm.launcher.ui.ColourPicker
import com.helm.launcher.ui.Icon
import com.helm.launcher.ui.RailItem
import com.helm.launcher.ui.WithBar
import com.helm.launcher.ui.inOrder
import com.helm.launcher.ui.moved
import com.helm.launcher.ui.rememberMapState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** The menu bar in the driver's hand, the slide to the apps, the Home key and a colour of one's own. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w1280dp-h720dp-land-mdpi")
class MenuBarTest {
    @get:Rule val rule = createComposeRule()

    private inner class Car : FakeCockpit() {
        var mine by mutableStateOf(sample)
        var space by mutableStateOf(Space.Map)
        val opened = mutableListOf<Space>()
        override val config get() = mine
        override fun show(space: Space) { opened += space; this.space = space }
        val launched = mutableListOf<String>(); var pressed = 0
        override fun launch(app: AppInfo) { launched += app.label }
        override fun mediaPlayPause() { pressed++ }
        override fun orderBar(names: List<String>) { mine = mine.copy(barOrder = names) }
    }

    private fun open(theme: String, locked: Boolean = false, start: Space = Space.Map): Car {
        val k = Car(); k.space = start
        rule.setContent {
            CompositionLocalProvider(LocalHelm provides Themes.byId(theme)) {
                val pages = LayoutPreset.Cockpit.pages(FormFactor.Landscape, k.config.driverSide)
                Box(Modifier.fillMaxSize()) { CockpitScreen(k, rememberMapState(k), k.space, pages, FormFactor.Landscape, rememberPagerState { pages.size }, false, false, locked, FakeCockpit.apps, NoHome) }
            }
        }
        rule.waitForIdle()
        return k
    }

    private fun at(name: String) = rule.onNodeWithContentDescription(name).getBoundsInRoot().let { Offset((it.left + it.right).value / 2, (it.top + it.bottom).value / 2) }

    private fun carry(from: Offset, to: Offset) {
        rule.onRoot().performTouchInput { down(from); advanceEventTime(900); moveTo(from + (to - from) / 2f); moveTo(to); up() }
        rule.waitForIdle()
    }

    private fun swipe(from: Offset, to: Offset) {
        rule.onRoot().performTouchInput { down(from); for (i in 1..12) moveTo(from + (to - from) * (i / 12f)); up() }
        rule.waitForIdle()
    }

    private val usual = listOf("Map", "Music", "Phone", "Board", "Apps", "Talk", "Settings")
    private fun shown(upright: Boolean) = usual.sortedBy { at(it).let { p -> if (upright) p.y else p.x } }

    @Test fun holdingAKeyMovesIt() {
        val k = open("viridian-2")
        carry(at("Settings"), at("Music"))
        assertEquals(listOf("Map", "Settings", "Music", "Phone", "Board", "Apps", "Talk"), k.mine.barOrder)
        assertEquals(k.mine.barOrder, shown(false))
        assertTrue("holding must not press the key", k.opened.isEmpty())
        carry(at("Settings"), at("Talk"))
        assertEquals(usual.dropLast(2) + listOf("Talk", "Settings"), k.mine.barOrder)
        rule.onNodeWithContentDescription("Phone").performTouchInput { click() }; rule.waitForIdle()
        assertEquals(listOf(Space.Phone), k.opened); assertEquals(k.mine.barOrder, shown(false))
    }

    @Test fun inEveryThemeAndOnABarAtTheSide() {
        val k = Car(); var t by mutableStateOf<HelmTheme>(Themes.all[0])
        rule.setContent { CompositionLocalProvider(LocalHelm provides t) { WithBar(k, FormFactor.Landscape, NoHome) { Box(Modifier.fillMaxSize()) } } }
        for (theme in Themes.all) {
            t = theme; k.mine = k.mine.copy(barOrder = emptyList()); rule.waitForIdle()
            val upright = at("Map").let { m -> at("Settings").let { kotlin.math.abs(it.y - m.y) > kotlin.math.abs(it.x - m.x) } }
            carry(at("Map"), at("Board"))
            assertEquals(theme.id, listOf("Music", "Phone", "Board", "Map", "Apps", "Talk", "Settings"), k.mine.barOrder)
            assertEquals(theme.id, k.mine.barOrder, shown(upright))
        }
        assertTrue(k.opened.isEmpty())
    }

    @Test fun aKeyWithoutRoomKeepsItsPlace() {
        val all = usual.toMutableList().apply { add(5, "Car") }
        assertEquals(listOf("Settings", "Map", "Music", "Phone", "Board", "Car", "Apps", "Talk"), moved(all, usual, 6, 0))
        val items = all.map { RailItem(Icon.Mic, it) }
        assertEquals("a key the driver never saw stands behind its neighbour", listOf("Settings", "Apps", "Car", "Map", "Music", "Phone", "Board", "Talk"),
            items.inOrder(listOf("Settings", "Apps", "Map", "Music", "Phone", "Board", "Talk", "Gone")).map { it.title })
        assertEquals(all, items.inOrder(emptyList()).map { it.title })
    }

    @Test fun notWhileDriving() { val k = open("viridian-2", locked = true); carry(at("Map"), at("Phone")); assertTrue(k.mine.barOrder.isEmpty()) }

    /** Every page is built once. A page behind can't be seen, read out or tapped, and does no work. */
    @Test fun pagesStayReady() {
        var speed by mutableStateOf(10f); var asked = 0
        val k = object : FakeCockpit() { var at by mutableStateOf(Space.Map); override fun show(space: Space) { at = space }; override val drive = { asked++; DriveState(true, speed, 48f, 216.0, 28.6, 77.2) } }
        rule.setContent {
            CompositionLocalProvider(LocalHelm provides Themes.byId("breeze")) {
                val pages = LayoutPreset.Cockpit.pages(FormFactor.Landscape, k.config.driverSide)
                Box(Modifier.fillMaxSize()) { CockpitScreen(k, rememberMapState(k), k.at, pages, FormFactor.Landscape, rememberPagerState { pages.size }, false, false, false, FakeCockpit.apps, NoHome) }
            }
        }
        for (s in listOf(Space.Music, Space.Phone, Space.Board, Space.Apps, Space.Map)) { k.at = s; rule.waitForIdle(); rule.onNodeWithContentDescription("Settings").getBoundsInRoot() }
        asked = 0; speed = 20f; rule.waitForIdle()
        val all = asked
        k.at = Space.Apps; rule.waitForIdle(); asked = 0; speed = 5f; rule.waitForIdle()
        assertTrue("pages behind must not follow the speed: $all, $asked", asked <= all)
        k.at = Space.Map; rule.waitForIdle()
        rule.onNodeWithText("18").getBoundsInRoot()
    }

    @Test fun slidingOpensTheAppsAndGoesBack() {
        val k = open("viridian-2")
        swipe(Offset(560f, 200f), Offset(330f, 205f)); assertEquals(Space.Apps, k.space)
        swipe(Offset(500f, 60f), Offset(800f, 62f)); assertEquals(Space.Map, k.space)
    }

    /** An app or a button takes the touch at once, but only a tap is for it. */
    @Test fun slidingBackMayStartOnAnApp() {
        val k = open("viridian-2")
        for (far in listOf(230f, -230f)) for (pause in listOf(16L, 60L, 130L)) {
            k.space = Space.Apps; rule.waitForIdle()
            val from = rule.onNodeWithText("Camera").getBoundsInRoot().let { Offset((it.left + it.right).value / 2, (it.top + it.bottom).value / 2) }
            rule.onRoot().performTouchInput { down(from); for (i in 1..12) { advanceEventTime(pause); moveTo(from + Offset(far, 4f) * (i / 12f)) }; up() }
            rule.waitForIdle()
            assertEquals("$far $pause", Space.Map, k.space)
        }
        assertTrue("a slide opens no app", k.launched.isEmpty())
        k.space = Space.Apps; rule.waitForIdle()
        rule.onNodeWithText("Camera").performTouchInput { click() }; rule.waitForIdle()
        assertEquals(listOf("Camera"), k.launched)
    }

    @Test fun slidingMayStartOnAButtonButNotOnTheSong() {
        val k = open("viridian-2", start = Space.Music)
        val song = at("Song position")
        swipe(song, song + Offset(-200f, 2f)); assertEquals("the song's position keeps the finger", Space.Music, k.space)
        val play = at("Pause")
        swipe(play, play + Offset(-200f, 2f)); assertEquals(Space.Apps, k.space)
        assertEquals("a slide presses nothing", 0, k.pressed)
    }

    @Test fun theMapKeepsItsFingerExceptAtTheEdge() {
        val k = open("viridian-2")
        swipe(Offset(1000f, 330f), Offset(780f, 335f)); assertEquals(Space.Map, k.space)
        swipe(Offset(1265f, 330f), Offset(1040f, 335f)); assertEquals(Space.Apps, k.space)
    }

    @Test fun upAndDownIsNoSlide() { val k = open("viridian-2"); swipe(Offset(560f, 200f), Offset(520f, 500f)); assertTrue(k.opened.isEmpty()) }

    @Test fun pastTheLastPageOfTheBoard() {
        val k = open("viridian-2", start = Space.Board)
        repeat(6) { if (k.space == Space.Board) swipe(Offset(900f, 640f - 300f), Offset(300f, 342f)) }
        assertEquals(Space.Apps, k.space)
    }

    @Test fun theEnginePageKeepsTheBar() {
        val k = object : FakeCockpit() { val opened = mutableListOf<Space>(); override val hasEngine = true; override fun show(space: Space) { opened += space } }
        var t by mutableStateOf<HelmTheme>(Themes.all[0])
        rule.setContent { CompositionLocalProvider(LocalHelm provides t) { WithBar(k, FormFactor.Landscape, NoHome) { Box(Modifier.fillMaxSize()) } } }
        for (theme in Themes.all) {
            t = theme; rule.waitForIdle(); k.opened.clear()
            rule.onNodeWithContentDescription("Map").performTouchInput { click() }; rule.waitForIdle()
            assertEquals(theme.id, listOf(Space.Map), k.opened)
        }
    }

    @Test fun anyColour() {
        val picked = mutableListOf<Color>()
        rule.setContent { CompositionLocalProvider(LocalHelm provides Themes.byId("viridian-2")) { ColourPicker(Color(0xFF12D69B), { it }) { picked += it } } }
        rule.onNodeWithContentDescription("How strong and how bright").performTouchInput { down(center); moveTo(Offset(width - 1f, 1f)); up() }
        rule.onNodeWithContentDescription("Which colour").performTouchInput { down(center); moveTo(Offset(width * 2 / 3f, 10f)); up() }
        rule.waitForIdle()
        assertEquals("one pick per touch", 2, picked.size)
        assertTrue(picked.last().toString(), picked.last().blue > 0.97f && picked.last().red < 0.04f && picked.last().green < 0.04f)
    }

    @Test fun ownColoursCanBeReadOnEveryTheme() {
        for (t in Themes.all) for (p in listOf(0xFF000000, 0xFFFFFFFF, 0xFF0000FF, 0xFF00FF00, 0xFFFF0000)) {
            val c = t.with(ThemeTweaks(accent = p, second = p)).colors
            for (ink in listOf(c.primary, c.secondary)) assertTrue("${t.id} $p", minOf(contrast(ink, c.bg), contrast(ink, c.surface)) >= 4.4f)
        }
        assertEquals(Themes.all[0].colors, Themes.all[0].with(ThemeTweaks()).colors)
    }

    @Test fun everyKindOfHomeKey() {
        assertTrue(MainActivity.isHome(Intent()))
        assertTrue(MainActivity.isHome(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME)))
        assertFalse(MainActivity.isHome(Intent(MainActivity.RETURN)))
    }
}
