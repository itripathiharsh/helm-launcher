package com.helm.launcher

import androidx.compose.ui.test.performClick
import com.helm.launcher.data.FormFactor
import com.helm.launcher.data.HelmConfig
import com.helm.launcher.data.Language
import com.helm.launcher.data.Words
import com.helm.launcher.sound.CarSpeakers
import com.helm.launcher.sound.Feel
import com.helm.launcher.sound.SoundBox
import com.helm.launcher.sound.SoundBoxes
import com.helm.launcher.sound.SoundConfig
import com.helm.launcher.sound.SoundDna
import com.helm.launcher.sound.SoundState
import com.helm.launcher.sound.Taste
import com.helm.launcher.sound.Tuning
import com.helm.launcher.sound.UnitFacts
import com.helm.launcher.theme.HelmTheme
import com.helm.launcher.theme.Themes
import com.helm.launcher.ui.Overlay
import com.helm.launcher.ui.SoundActions
import com.helm.launcher.ui.SoundPage
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.serialization.json.Json
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.robolectric.annotation.Config
import kotlin.math.abs

/** Which sound comes out of which wish, for which car. */
class TuningTest {
    private val a = CarSpeakers(true, 4)
    private val b = CarSpeakers(true, 4, sub = true, amp = true)
    private val c = CarSpeakers(true, 6, tweeters = true, dsp = true)
    private val cars = listOf(CarSpeakers(), CarSpeakers(true, 2), a, b, c, CarSpeakers(true, 8, true, true, true, false))
    private fun at(f: FloatArray, hz: Float) = f[SoundBoxes.near(hz)]

    @Test fun naturalChangesNothing() = cars.forEach { val k = Tuning.curve(Feel.Natural, emptyMap(), it); assertTrue(k.flat); assertEquals(0f, k.headroom) }

    /** Every sound with every wish at both ends, in every car: never past the speakers, and never over the top. */
    @Test fun nothingIsEverPushedTooFar() {
        val wishes = listOf(emptyMap(), Taste.entries.associateWith { 5 }, Taste.entries.associateWith { -5 }) + Taste.entries.map { mapOf(it to 5) } + Taste.entries.map { mapOf(it to 99) }
        for (car in cars) for (f in Feel.entries) for (w in wishes) {
            val k = Tuning.curve(f, w, car)
            k.gains.forEachIndexed { i, g -> assertTrue("$f $w at ${Tuning.HZ[i]}: $g", g <= Tuning.most(Tuning.HZ[i], car) + 0.001f && g >= -8f) }
            assertTrue("$f $w: louder than the original", k.gains.max() - k.headroom <= 0.001f)
        }
    }

    @Test fun theSameWishDiffersFromCarToCar() {
        val bass = listOf(a, b, c).map { Tuning.curve(Feel.Bass, emptyMap(), it).gains }
        assertFalse(bass[0].contentEquals(bass[1])); assertFalse(bass[1].contentEquals(bass[2])); assertFalse(bass[0].contentEquals(bass[2]))
        assertTrue("four plain speakers are spared the lowest notes", at(bass[0], 32f) <= -4f)
        assertTrue("a subwoofer gets them", at(bass[1], 32f) > 2f)
        assertEquals("more speakers alone change nothing", Tuning.most(80f, a), Tuning.most(80f, a.copy(count = 8)))
        assertTrue("said when the speakers are the limit", Tuning.curve(Feel.Deep, emptyMap(), a).held)
        assertFalse(Tuning.curve(Feel.Deep, emptyMap(), b).held)
    }

    /** Neighbours far apart run into each other. */
    @Test fun theLowestNotesSlopeInsteadOfFallingOff() {
        for (car in cars) for (f in Feel.entries) for (w in listOf(emptyMap(), mapOf(Taste.Bass to 5), mapOf(Taste.Depth to 5, Taste.Punch to 5))) {
            val g = Tuning.curve(f, w, car).gains
            for (i in 0 until SoundBoxes.near(125f)) assertTrue("$f $w at ${Tuning.HZ[i]}: ${g[i]} to ${g[i + 1]}", abs(g[i] - g[i + 1]) <= 4.51f)
        }
    }

    /** In the car the first of Android's steps once took the rumble's setting for all the bass. Each step belongs to the band nearest to it. */
    @Test fun everyStepOfAndroidGetsItsOwnSetting() {
        val e = SoundBoxes.edges()
        assertEquals(Tuning.HZ.size, e.size)
        assertTrue("in order", e.toList().zipWithNext().all { (a, b) -> a < b })
        var from = 0
        val owner = HashMap<Int, Int>()
        for (i in e.indices) { val to = (0.5f + e[i] / SoundBoxes.STEP).toInt(); for (k in from..to) owner[k] = i; from = maxOf(from, to + 1) }
        for (k in 1..850) assertEquals("step $k", SoundBoxes.near(k * SoundBoxes.STEP), owner[k])
        val bass = Tuning.curve(Feel.Bass, emptyMap(), a).gains
        assertTrue("the steps around 60 Hz are both raised", bass[owner[2]!!] >= 3f && bass[owner[3]!!] >= 3f)
        assertEquals("the rumble is lowered", -4f, bass[owner[1]!!])
    }

    @Test fun everySoundIsItsOwn() {
        val all = Feel.entries.map { it to Tuning.curve(it, emptyMap(), b).gains }
        for ((n, x) in all) for ((m, y) in all) if (n < m) assertTrue("$n and $m sound the same", x.indices.sumOf { abs(x[it] - y[it]).toDouble() } / x.size > 0.5)
        Feel.entries.forEach { assertEquals(it.name, Tuning.CORNERS.size, it.shape.size) }
    }

    @Test fun wishesDoWhatTheySay() {
        for (k in Taste.entries) { val g = Tuning.curve(Feel.Natural, mapOf(k to 5), b).gains; assertTrue(k.name, if (k == Taste.Soft) at(g, k.hz) < -3f else at(g, k.hz) > 2f) }
        assertEquals("one lets go of the other", mapOf(Taste.Clarity to 2), Tuning.set(mapOf(Taste.Soft to 4), Taste.Clarity, 2))
        assertEquals(mapOf(Taste.Soft to 1), Tuning.set(mapOf(Taste.Clarity to 4), Taste.Soft, 1))
        assertEquals("less clarity may stay soft", mapOf(Taste.Soft to 4, Taste.Clarity to -2), Tuning.set(mapOf(Taste.Soft to 4), Taste.Clarity, -2))
        assertEquals("zero is not kept", emptyMap<Taste, Int>(), Tuning.set(mapOf(Taste.Bass to 1), Taste.Bass, 0))
    }

    @Test fun ownSoundsAndTheBackup() {
        val s = SoundConfig(feel = Feel.Warm, taste = mapOf(Taste.Bass to 3), car = b).keep("My sound 1")
        assertTrue(s.uses(s.mine.single())); assertEquals(1, s.keep("My sound 1").mine.size)
        val back = Json.decodeFromString(HelmConfig.serializer(), Json.encodeToString(HelmConfig.serializer(), HelmConfig(sound = s)))
        assertEquals(s, back.sound)
        assertEquals("a setup from before", SoundConfig(), Json.decodeFromString(HelmConfig.serializer(), "{}").sound)
        assertFalse("off until asked for", HelmConfig().sound.on)
        var many = s; repeat(20) { many = many.keep("n$it") }; assertEquals(SoundConfig.MOST, many.mine.size)
    }
}

/** What is said about the sound must be what Android answers. */
class SoundDnaTest {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    @After fun end() = scope.cancel()

    private class Fake(override var mine: Boolean = true, val honest: Boolean = true, val starts: Boolean = true) : SoundBox {
        override val bands = 24; override val limiter = true
        @Volatile var now = FloatArray(Tuning.HZ.size); @Volatile var down = 0f; @Volatile var running = false; @Volatile var closed = false; @Volatile var dead = false
        val loudest = java.util.Collections.synchronizedList(ArrayList<Float>()); val steps = java.util.Collections.synchronizedList(ArrayList<FloatArray>())
        override fun put(gains: FloatArray, headroom: Float) { if (dead) error("dead"); now = gains.copyOf(); down = headroom; steps += now; loudest += gains.max() - headroom }
        override fun holds(gains: FloatArray, headroom: Float) = !dead && honest && running && now.contentEquals(gains) && down == headroom
        override fun on(on: Boolean): Boolean { running = on && starts; return running == on }
        override fun close() { closed = true; running = false }
    }

    private fun wait(what: String, ok: () -> Boolean) { val end = System.currentTimeMillis() + 5000; while (!ok()) { check(System.currentTimeMillis() < end) { "Never came: $what" }; Thread.sleep(5) } }

    @Test fun onChangedAndOffAgain() {
        val made = java.util.Collections.synchronizedList(ArrayList<Fake>())
        val wish = MutableStateFlow(SoundConfig())
        val dna = SoundDna(scope, wish, { Fake().also(made::add) })
        Thread.sleep(150); assertTrue("switched off it costs nothing", made.isEmpty()); assertEquals(SoundState.Off, dna.state.value)
        wish.value = SoundConfig(on = true, feel = Feel.Power)
        wait("on") { dna.state.value is SoundState.On }
        val box = made.single()
        assertTrue(box.now.contentEquals(wish.value.curve.gains))
        wish.value = wish.value.copy(feel = Feel.Soothing)
        wait("the next sound") { box.now.contentEquals(wish.value.curve.gains) }
        assertEquals("the same effect goes on", 1, made.size)
        assertTrue("never louder than the original on the way", box.loudest.all { it <= 0.01f })
        val jumps = box.steps.zipWithNext { x, y -> x.indices.maxOf { abs(x[it] - y[it]) } }
        assertTrue("no jump: ${jumps.max()}", jumps.max() < 2f)
        wish.value = wish.value.copy(on = false)
        wait("off") { dna.state.value == SoundState.Off }
        assertTrue(box.closed); assertTrue("ends flat", box.now.all { it == 0f } && box.down == 0f)
    }

    @Test fun neverSaysOnWhenItIsNot() {
        for ((want, box) in listOf<Pair<SoundState, () -> SoundBox?>>(
            SoundState.Refused to { null }, SoundState.Refused to { Fake(honest = false) }, SoundState.Refused to { Fake(starts = false) }, SoundState.Taken to { Fake(mine = false) },
        )) {
            val seen = java.util.Collections.synchronizedList(ArrayList<SoundState>())
            val dna = SoundDna(scope, MutableStateFlow(SoundConfig(on = true, feel = Feel.Bass)), box)
            wait("$want") { dna.state.value.also(seen::add) == want }
            assertTrue(seen.none { it is SoundState.On })
        }
    }

    /** A finger on the curve is heard at once, and what was kept comes back when it is taken away. */
    @Test fun aMovingFingerIsHeardBeforeItIsKept() {
        val made = java.util.Collections.synchronizedList(ArrayList<Fake>())
        val wish = MutableStateFlow(SoundConfig(on = true, feel = Feel.Bass))
        val dna = SoundDna(scope, wish, { Fake().also(made::add) })
        wait("on") { dna.state.value is SoundState.On }
        val moved = wish.value.copy(taste = mapOf(Taste.Vocals to 4))
        dna.hear(moved)
        wait("the finger") { made[0].now.contentEquals(moved.curve.gains) }
        dna.hear(wish.value)
        wait("back again") { made[0].now.contentEquals(wish.value.curve.gains) }
        assertEquals(1, made.size); assertTrue(dna.state.value is SoundState.On)
    }

    /** Android's sound service can restart. Then everything is gone, and nobody tells. */
    @Test fun comesBackAfterAndroidForgets() {
        val made = java.util.Collections.synchronizedList(ArrayList<Fake>())
        val dna = SoundDna(scope, MutableStateFlow(SoundConfig(on = true, feel = Feel.Clarity)), { Fake().also(made::add) })
        wait("on") { dna.state.value is SoundState.On }
        made[0].dead = true
        dna.check()
        wait("a new one") { made.size == 2 && dna.state.value is SoundState.On }
        assertTrue(made[0].closed); assertNotEquals(0f, made[1].now.max())
    }
}

class SoundShots : Shots() {
    @After fun english() = Words.use(Language.English)
    private val car = CarSpeakers(true, 4, sub = true, amp = true)
    private val unit = UnitFacts("ac8257_demo", "9", "mt8167", true)
    private val on = SoundState.On(24, true)
    private val quiet = object : SoundActions { override fun change(f: (SoundConfig) -> SoundConfig) = Unit }
    private fun page(n: String, s: SoundConfig, state: SoundState, moving: Boolean = false, t: HelmTheme = Themes.byId("viridian"), tab: String? = null) {
        val q = org.robolectric.RuntimeEnvironment.getApplication().resources.configuration
        val form = if (q.screenWidthDp > q.screenHeightDp) FormFactor.Landscape else FormFactor.Portrait
        fun draw() = shot(n, t) { Overlay(n, false) { com.helm.launcher.ui.WithBar(FakeCockpit(), form, NoHome, space = com.helm.launcher.data.Space.Music) { SoundPage(s, state, unit, false, moving, quiet) {} } } }
        draw()
        if (tab != null) { rule.onNode(androidx.compose.ui.test.hasText(Words.tr(tab)) and androidx.compose.ui.test.hasClickAction(), useUnmergedTree = false).performClick(); draw() }
    }

    private val bass = SoundConfig(true, Feel.Bass, mapOf(Taste.Vocals to 2), car).keep("My sound 1").copy(taste = mapOf(Taste.Bass to 3))
    @Test @Config(qualifiers = "w1024dp-h600dp-land-mdpi") fun small() {
        page("sound-off", SoundConfig(), SoundState.Off); page("sound-on", bass, on); page("sound-moving", bass, on, moving = true)
        page("sound-refused", bass, SoundState.Refused); page("sound-taken", bass, SoundState.Taken, t = Themes.byId("alabaster"))
    }
    @Test @Config(qualifiers = "w1024dp-h600dp-land-mdpi") fun tune() = page("sound-tune", bass, on, tab = "Fine-tune")
    @Test @Config(qualifiers = "w1024dp-h600dp-land-mdpi") fun speakers() = page("sound-car", bass, on, tab = "My car")
    @Test @Config(qualifiers = "w1024dp-h600dp-land-mdpi") fun status() = page("sound-status", bass, on, tab = "Status")
    @Test @Config(qualifiers = "w800dp-h480dp-land-mdpi") fun tiny() { Words.use(Language.Hindi); page("sound-tiny", bass, on) }
    @Test @Config(qualifiers = "w768dp-h1024dp-port-mdpi") fun tall() = page("sound-tall", bass, on)
}
