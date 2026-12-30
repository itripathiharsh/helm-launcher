package com.helm.launcher

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.helm.launcher.data.FormFactor
import com.helm.launcher.data.HelmConfig
import com.helm.launcher.data.Side
import com.helm.launcher.data.LayoutPreset
import com.helm.launcher.data.Space
import com.helm.launcher.theme.Family
import com.helm.launcher.theme.HelmTheme
import com.helm.launcher.theme.Themes
import com.helm.launcher.ui.ThemeGallery
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.performClick
import org.junit.Assert.assertTrue
import org.junit.Test
import com.helm.launcher.ui.SpeedTrail
import org.robolectric.annotation.Config

/** The themes that rearrange the cabin, on every page and every shape of screen. Several classes, so they can run side by side. */
abstract class NewThemeShots(private val family: Family, private val part: Int = 0, private val parts: Int = 1) : Shots() {
    private val themes = Themes.all.filter { it.look.family == family }.filterIndexed { i, _ -> i % parts == part }
    init { SpeedTrail.points.clear(); repeat(60) { SpeedTrail.add((13 + 6 * kotlin.math.sin(it / 6.0) + 3 * kotlin.math.sin(it / 2.3)).toFloat()) } }
    private fun going() = FakeCockpit(journey = FakeCockpit.going(900.0))
    private fun pages(size: String, form: FormFactor, spaces: List<Space> = Space.entries) = themes.forEach { t -> spaces.forEach { s -> page(size, t, s, form) } }
    private fun page(size: String, t: HelmTheme, s: Space, form: FormFactor) = cabin("new-$size-${t.id}-${s.name}", t, s, form, if (s == Space.Map) going() else FakeCockpit())

    @Test fun usual() = pages("hd", FormFactor.Landscape)
    @Test @Config(qualifiers = "w800dp-h480dp-land-mdpi") fun tiny() = pages("tiny", FormFactor.Landscape)
    @Test @Config(qualifiers = "w1024dp-h600dp-land-mdpi") fun small() = pages("small", FormFactor.Landscape, listOf(Space.Map, Space.Music))
    @Test @Config(qualifiers = "w1280dp-h480dp-land-mdpi") fun wide() = pages("wide", FormFactor.UltraWide, listOf(Space.Map, Space.Music))
    @Test @Config(qualifiers = "w768dp-h1024dp-port-mdpi") fun tall() = pages("tall", FormFactor.Portrait, listOf(Space.Map, Space.Music))

    /** Idle map, right-hand drive, over the limit; then parked with no speed yet; then a first run with nothing allowed. */
    @Test @Config(qualifiers = "w1024dp-h600dp-land-mdpi") fun states() = themes.forEach { t ->
        cabin("new-idle-${t.id}", t, Space.Map, FormFactor.Landscape, FakeCockpit(FakeCockpit.sample.copy(speedAlert = 60, driverSide = Side.Right)))
        cabin("new-parked-${t.id}", t, Space.Map, FormFactor.Landscape, FakeCockpit(speed = null))
        cabin("new-first-${t.id}", t, Space.Map, FormFactor.Landscape, FakeCockpit(HelmConfig(), granted = false))
        home("new-board-${t.id}", t, LayoutPreset.Control, FormFactor.Landscape)
    }
}

/** Every place in the menu bar answers a finger, on the smallest screen, in every new theme. */
class NewThemeTaps : Shots() {
    @Test @Config(qualifiers = "w800dp-h480dp-land-mdpi") fun everyPlaceIsReachable() = Themes.all.filter { it.look.family != Family.Classic }.forEach { t ->
        val opened = mutableListOf<Space>()
        val k = object : FakeCockpit() { override fun show(space: Space) { opened += space } }
        cabin("new-tap-${t.id}", t, Space.Board, FormFactor.Landscape, k)
        for (s in Space.entries) {
            val all = rule.onAllNodesWithContentDescription(s.title).fetchSemanticsNodes().indices
            for (i in all) { val n = rule.onAllNodesWithContentDescription(s.title)[i]; if (n.fetchSemanticsNode().config.contains(SemanticsActions.OnClick)) { n.performClick(); rule.waitForIdle() } }
            assertTrue("${t.id}: ${s.title} did not open", s in opened)
            val size = rule.onAllNodesWithContentDescription(s.title)[0].fetchSemanticsNode().size
            assertTrue("${t.id}: ${s.title} is ${size.width} x ${size.height}", size.width >= 62 && size.height >= 62)
        }
    }
}

class SignatureShots : NewThemeShots(Family.Signature)
class CrispShots : NewThemeShots(Family.Crisp)
class ModernShots : NewThemeShots(Family.Modern, 0, 2)
class ModernShotsToo : NewThemeShots(Family.Modern, 1, 2)
class PremiumShots : NewThemeShots(Family.Premium, 0, 2)
class PremiumShotsToo : NewThemeShots(Family.Premium, 1, 2)

class GalleryShots : Shots() {
    @Test @Config(qualifiers = "w1280dp-h2800dp-port-mdpi") fun gallery() = shot("new-gallery", Themes.byId("obsidian")) { Box(Modifier.fillMaxSize().padding(24.dp)) { ThemeGallery("monaco", Themes.all) {} } }
}

/** The menu bar in the driver's own order, and the colours of one's own. */
class CarriedBarShots : Shots() {
    private val order = listOf("Music", "Map", "Settings", "Phone", "Apps", "Board", "Talk")
    @Test fun moved() = listOf("viridian-2", "obsidian", "signal").forEach { cabin("bar-$it", Themes.byId(it), Space.Map, FormFactor.Landscape, FakeCockpit(FakeCockpit.sample.copy(barOrder = order))) }
    @Test fun colours() = listOf("viridian-2", "breeze").forEach { val t = Themes.byId(it).with(com.helm.launcher.data.ThemeTweaks(accent = 0xFFFF3B8D, second = 0xFF35C2FF)); cabin("own-$it", t, Space.Map, FormFactor.Landscape) }
}
