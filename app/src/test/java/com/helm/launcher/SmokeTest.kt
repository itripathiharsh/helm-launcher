package com.helm.launcher

import android.Manifest
import android.app.Application
import android.content.Context
import android.location.Location
import android.location.LocationManager
import android.os.SystemClock
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasAnyDescendant
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.core.app.ApplicationProvider
import com.helm.launcher.data.ConfigStore
import com.helm.launcher.data.FormFactor
import com.helm.launcher.data.LayoutPreset
import com.helm.launcher.data.Side
import com.helm.launcher.data.WidgetType
import com.helm.launcher.data.pagesFor
import com.helm.launcher.ui.SettingsPage
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.ExternalResource
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** Drives the real activity the way an owner would: first start, daily use, arranging, then a drive. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
abstract class Smoke {
    @get:Rule(order = 0) val unit = object : ExternalResource() {
        override fun before() {
            // Some vendor firmwares ship with text at 150 %. Dashscape has its own size setting and must not break.
            RuntimeEnvironment.setFontScale(1.5f)
            val app = ApplicationProvider.getApplicationContext<Application>()
            shadowOf(app).grantPermissions(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION)
            shadowOf(gps(app)).setProviderEnabled(LocationManager.GPS_PROVIDER, true)
        }
    }
    @get:Rule(order = 1) val rule = createAndroidComposeRule<MainActivity>()

    private fun gps(c: Context) = c.getSystemService(Context.LOCATION_SERVICE) as LocationManager
    private val app get() = ApplicationProvider.getApplicationContext<Application>()
    private val store get() = app.graph.store

    private fun named(label: String): SemanticsMatcher = hasClickAction() and (hasContentDescription(label) or hasText(label) or hasAnyDescendant(hasText(label)))

    private fun press(label: String) {
        val node = rule.onAllNodes(named(label))[0]
        runCatching { node.performScrollTo() }
        node.performClick()
        rule.waitForIdle()
    }

    private fun sees(text: String) = rule.onAllNodesWithText(text)[0].assertIsDisplayed()

    private fun drive(mps: Float, step: Int) {
        val fix = Location(LocationManager.GPS_PROVIDER).apply {
            latitude = 28.61 + step * mps / 111_000.0; longitude = 77.21; speed = mps; bearing = 0f; accuracy = 5f
            time = System.currentTimeMillis(); elapsedRealtimeNanos = SystemClock.elapsedRealtimeNanos()
        }
        shadowOf(gps(app)).simulateLocation(fix)
        shadowOf(android.os.Looper.getMainLooper()).idleFor(java.time.Duration.ofSeconds(1))
        rule.waitForIdle()
    }

    private fun setUpHelm() {
        // A tap during the opening only skips it.
        rule.waitUntil(20_000) { !app.graph.welcome.on.value }
        rule.waitForIdle()
        sees("First, switch these on"); press("Next")
        sees("Where do you sit?"); press("On the right"); press("mph"); press("Next")
        sees("Pick a look"); press("Next")
        sees("What should Dashscape open on?"); press("Navigator"); press("Start driving")
    }

    @Test fun firstStartToEverydayUse() {
        setUpHelm()
        val c = store.config.value
        assertTrue(c.onboarded)
        assertEquals(Side.Right, c.driverSide)
        assertEquals(LayoutPreset.Navigator.pages(FormFactor.Landscape, Side.Right), c.pagesFor(FormFactor.Landscape))

        press("Apps"); press("Music"); press("Phone"); press("Board"); press("Map"); sees("Where to?")
        press("Where to?"); press("Back to the map")
        press("Settings")
        SettingsPage.entries.forEach { press(it.title) }

        press("Home screen"); repeat(20) { press("Button size: more") }
        assertEquals("size stops at the largest that still works", 1.6f, store.config.value.uiScale, 0.001f)
        SettingsPage.entries.forEach { press(it.title) }
        press("Home screen"); repeat(20) { press("Button size: less") }; assertEquals("and at the smallest", 0.6f, store.config.value.uiScale, 0.001f)
        repeat(12) { press("Icon size: less"); press("Text size: less") }; assertEquals(0.6f, store.config.value.tweaks.iconScale, 0.001f); assertEquals(0.6f, store.config.value.tweaks.textScale, 0.001f)

        press("Setup"); press("Setup guide"); press("Next"); press("Next"); press("Next"); sees("Your own page of widgets. Leave it as it is to keep the one you have."); press("Start driving")
        assertEquals("running the guide again keeps the layout", c.layouts, store.config.value.layouts)
    }

    @Test fun arrangingSavesAndUndoes() {
        setUpHelm()
        press("Settings"); press("Home screen"); press("Edit")
        press("Add page"); press("Add widget"); press("Compass")
        fun compasses() = store.config.value.pagesFor(FormFactor.Landscape).sumOf { p -> p.tiles.count { it.type == WidgetType.Compass } }
        val added = compasses()
        press("Undo"); assertEquals(added - 1, compasses())
        press("Add widget"); press("Compass"); assertEquals(added, compasses())
        press("Done")

        // Ignition off: whatever is on disk is all that survives.
        rule.activityRule.scenario.moveToState(androidx.lifecycle.Lifecycle.State.CREATED)
        val reread = ConfigStore(app, CoroutineScope(Dispatchers.Unconfined)).config.value
        assertEquals(store.config.value, reread)
    }

    /** The question comes up over everything, and only a tap on "I need help" opens the emergency page before the time is up. */
    @Test fun asksAfterACrash() {
        setUpHelm()
        app.graph.pilot.tryCrash(); sees("Are you all right?"); press("I'm fine")
        assertFalse(rule.onAllNodesWithText("Are you all right?").fetchSemanticsNodes().isNotEmpty()); assertFalse(rule.onAllNodesWithText("Emergency").fetchSemanticsNodes().isNotEmpty())
        app.graph.pilot.tryCrash(); sees("Are you all right?"); press("I need help"); sees("Emergency")
    }

    @Test fun papersAreSavedAndRemindedOf() {
        setUpHelm()
        press("Settings"); press("My car")
        rule.onAllNodesWithText("Set")[0].performScrollTo().performClick(); rule.waitForIdle(); sees("The last day it is valid, as printed on the paper")
        press("Back")
        store.update { it.copy(papers = listOf(com.helm.launcher.data.Paper(com.helm.launcher.data.PaperKind.Puc, 20200101))) }
        rule.waitForIdle(); app.graph.pilot.remind(System.currentTimeMillis()); sees("PUC certificate has run out"); press("Okay")
        app.graph.pilot.remind(System.currentTimeMillis()); rule.waitForIdle()
        assertFalse("not twice", rule.onAllNodesWithText("PUC certificate has run out").fetchSemanticsNodes().isNotEmpty())
    }

    @Test fun drivingLocksSettingsAndCountsTheTrip() {
        setUpHelm()
        repeat(12) { drive(20f, it) }
        assertEquals(20f, app.graph.drive.state.value.speedMps!!, 0.1f)
        sees("45")
        assertTrue("trip counted ${app.graph.drive.trip.value.meters} m", app.graph.drive.trip.value.meters > 100)
        press("Settings"); sees("Settings open when you stop"); press("Back")

        repeat(3) { drive(0f, 12) }
        press("Settings")
        assertFalse(rule.onAllNodesWithText("Settings open when you stop").fetchSemanticsNodes().isNotEmpty())
    }
}

/** What most head units really run, whatever version their settings screen claims. */
@Config(sdk = [27], qualifiers = "w1024dp-h600dp-land-mdpi")
class SmokeAndroid8 : Smoke()

@Config(sdk = [35], qualifiers = "w1024dp-h600dp-land-mdpi")
class SmokeAndroid15 : Smoke()
