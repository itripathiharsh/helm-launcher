package com.helm.launcher

import com.helm.launcher.data.Language
import com.helm.launcher.data.Words
import com.helm.launcher.system.Welcome
import com.helm.launcher.talk.MicHelp
import com.helm.launcher.talk.MicTrouble
import com.helm.launcher.theme.Themes
import com.helm.launcher.ui.Beat
import com.helm.launcher.ui.MicSheet
import com.helm.launcher.ui.WelcomePicture
import com.helm.launcher.ui.climb
import com.helm.launcher.ui.opening
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.robolectric.annotation.Config

/** When the opening is shown, and that it keeps to its music. */
class WelcomeTest {
    private val minute = 60_000L

    @Test fun onceForEachDrive() {
        assertTrue("the very first start", Welcome.due(4, -2, 0, 0))
        assertTrue("switched on", Welcome.due(5, 4, 0, 900 * minute))
        assertTrue("slept through the night", Welcome.due(5, 5, 600 * minute, 10 * minute))
        assertFalse("back from another app", Welcome.due(5, 5, 10 * minute, 10 * minute))
        assertTrue("a short stop", Welcome.due(5, 5, 10 * minute + 5_000, 10 * minute))
        assertFalse("a unit that doesn't count its starts", Welcome.due(-1, -1, 0, 0))
    }

    @Test fun thePictureFollowsTheMusic() {
        assertEquals(0f, climb(Beat.BELL)); assertEquals(1f, climb(Beat.HIT + 0.1f), 0.001f)
        val steps = (0..600).map { it / 100f }
        assertTrue("the sun never falls back", steps.map(::climb).zipWithNext().all { (a, b) -> b >= a })
        assertTrue("the opening only grows", steps.map(::opening).zipWithNext().all { (a, b) -> b >= a })
        assertEquals("the name is whole before it opens", 0f, opening(Beat.RISE.last() + 0.42f))
        assertEquals(1f, opening(Beat.END))
        assertEquals("a note for each letter", "Dashscape".length, Beat.RISE.size)
    }

    @Test fun everyMicrophoneTroubleHasItsReason() {
        assertEquals(MicTrouble.Missing, MicHelp.why(null)); assertEquals(MicTrouble.SwitchedOff, MicHelp.why(false)); assertEquals(MicTrouble.GoogleBlocked, MicHelp.why(true))
        assertTrue(MicHelp.PAGE.endsWith("id=com.google.android.googlequicksearchbox"))
    }
}

@org.junit.runner.RunWith(org.robolectric.RobolectricTestRunner::class)
@Config(sdk = [27])
class WelcomeOnceTest {
    private fun new() = Welcome(org.robolectric.RuntimeEnvironment.getApplication(), kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.Dispatchers.Unconfined))

    @Test fun owedUntilItWasSeen() {
        val w = new()
        w.arrive(true); assertTrue(w.on.value)
        w.leave(); assertFalse("another app came in front", w.on.value)
        w.arrive(true); assertTrue("still owed", w.on.value)
        w.over(); assertFalse(w.on.value)
        w.leave(); w.arrive(true); assertFalse("seen, so not again on this drive", w.on.value)
        val later = new(); later.arrive(true); assertFalse("nor after Dashscape was closed", later.on.value)
        later.play(); assertTrue("but whenever it is asked for", later.on.value)
    }

    @Test fun everyTimeTheScreenWasDark() {
        val w = new(); w.arrive(true); w.over()
        w.dark(); w.leave(); assertFalse(w.on.value)
        val closed = new(); closed.arrive(true); assertTrue("the unit closed Dashscape in between", closed.on.value); assertTrue(closed.keyOn >= 0)
        closed.over(); closed.leave(); closed.arrive(true); assertFalse("back from another app", closed.on.value)
    }

    @Test fun notWhenItWouldBeInTheWay() {
        val w = new()
        w.arrive(false); assertFalse(w.on.value)
        w.arrive(true); assertFalse("and not later in the same drive", w.on.value)
    }
}

class WelcomeShots : Shots() {
    @After fun english() = Words.use(Language.English)
    private val t = Themes.byId("viridian")
    private fun at(n: String, s: Float, said: String = "Good evening") = shot("welcome-$n", t) { WelcomePicture({ s }, said) }

    @Test @Config(qualifiers = "w1024dp-h600dp-land-mdpi") fun film() = listOf(0.9f, 1.14f, 1.4f, 2.1f, 2.62f, 2.85f, 3.2f, 3.95f, 4.5f, 4.95f, 5.15f).forEach { at("%03d".format((it * 100).toInt()), it) }
    @Test @Config(qualifiers = "w800dp-h480dp-land-mdpi") fun tiny() { Words.use(Language.Hindi); at("tiny", 4.5f) }
    @Test @Config(qualifiers = "w768dp-h1024dp-port-mdpi") fun tall() = at("tall", 4.5f)
    @Test @Config(qualifiers = "w1920dp-h720dp-land-mdpi") fun wide() = at("wide", 4.5f)

    @Test @Config(qualifiers = "w1024dp-h600dp-land-mdpi") fun mic() = MicTrouble.entries.forEach { w -> shot("mic-${w.name.lowercase()}", t) { MicSheet(w, {}) {} } }
    @Test @Config(qualifiers = "w800dp-h480dp-land-mdpi") fun micTiny() { Words.use(Language.Hindi); shot("mic-tiny", Themes.byId("monaco")) { MicSheet(MicTrouble.Missing, {}) {} } }
}

/** The unit closes every app with the key and wakes up on its own launcher, so Dashscape has to come up by itself. */
@org.junit.runner.RunWith(org.robolectric.RobolectricTestRunner::class)
@Config(sdk = [27])
class KeyOnTest {
    private val app get() = org.robolectric.RuntimeEnvironment.getApplication() as HelmApp
    private fun home(pkg: String) {
        val i = android.content.Intent(android.content.Intent.ACTION_MAIN).addCategory(android.content.Intent.CATEGORY_HOME)
        val info = android.content.pm.ResolveInfo().apply { activityInfo = android.content.pm.ActivityInfo().apply { packageName = pkg; name = "Home"; applicationInfo = android.content.pm.ApplicationInfo().apply { packageName = pkg } } }
        @Suppress("DEPRECATION") org.robolectric.Shadows.shadowOf(app.packageManager).setResolveInfosForIntent(i, listOf(info))
    }
    private fun key(action: String) { app.sendBroadcast(android.content.Intent(action)); org.robolectric.shadows.ShadowLooper.idleMainLooper() }
    private fun started() = org.robolectric.Shadows.shadowOf(app).nextStartedActivity

    @Test fun comesUpWithTheKey() {
        home(app.packageName)
        while (started() != null) Unit
        key(android.content.Intent.ACTION_SCREEN_OFF)
        assertEquals(null, started())
        key(android.content.Intent.ACTION_SCREEN_ON)
        assertEquals(MainActivity::class.java.name, started()?.component?.className)
    }

    @Test fun staysAwayWhenItIsNotTheHomeScreen() {
        home("com.android.launcher3")
        while (started() != null) Unit
        key(android.content.Intent.ACTION_SCREEN_ON)
        assertEquals(null, started())
    }
}
