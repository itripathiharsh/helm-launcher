package com.helm.launcher

import android.Manifest
import android.app.Notification
import android.content.Context
import android.graphics.Bitmap
import android.location.Location
import android.location.LocationManager
import android.os.Looper
import android.os.Process
import android.os.SystemClock
import android.service.notification.StatusBarNotification
import androidx.test.core.app.ApplicationProvider
import com.helm.launcher.data.ConfigStore
import com.helm.launcher.data.HelmConfig
import com.helm.launcher.system.DriveRepo
import com.helm.launcher.system.NextTurnReader
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.cancel
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/** The two places where the outside world is least reliable: storage during a power cut, and other apps' notifications. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [27], application = android.app.Application::class)
class DeviceRulesTest {
    /**
     * The published "Hey Helm" model crashes the whole app at the first word, because six of its steps add a frame too many.
     * This fails when somebody puts the original file back. See licenses/NOTICE-hey-helm.txt.
     */
    @Test fun wakeModelIsTheRepairedOne() {
        val assets = org.robolectric.RuntimeEnvironment.getApplication().assets
        val file = assets.open("wake/encoder.onnx").use { it.readBytes() }
        assertEquals("687a86869e34ad1e828868354fa42830a71be713da93873b52cc254dc2a35c73", java.security.MessageDigest.getInstance("SHA-256").digest(file).joinToString("") { "%02x".format(it) })
        // The words to wait for are made of parts the model knows.
        val known = assets.open("wake/tokens.txt").bufferedReader().readLines().map { it.substringBeforeLast(' ') }.toSet()
        val words = assets.open("wake/keywords.txt").bufferedReader().readLines().filter { it.isNotBlank() }
        assertTrue(words.isNotEmpty())
        words.forEach { l -> l.split(' ').filter { p -> p.first() !in "@:#" }.forEach { assertTrue(it, it in known) } }
    }

    /** One map serves every theme, so a street name must not keep the width it had in the font of the theme before. */
    @Test fun streetNamesAreMeasuredInTheFontOfTheThemeInUse() {
        val app = org.robolectric.RuntimeEnvironment.getApplication()
        fun ink(font: Int) = android.graphics.Paint().apply { typeface = app.resources.getFont(font); textSize = 20f }
        val wide = ink(R.font.b612_mono_bold); val slim = ink(R.font.barlow_semi_medium)
        val m = com.helm.launcher.map.MapLabel("Tolstoy Marg", com.helm.launcher.map.LabelKind.Road, 0.0, 0.0, 0.0, 0.0, 1)
        for (i in listOf(wide, slim, wide)) assertEquals(i.measureText(m.text) / 20f, m.width(i), 0.001f)
        assertTrue(m.width(wide) > m.width(slim) * 1.2f)
    }

    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val scope = CoroutineScope(Dispatchers.Unconfined)
    private val main = File(context.filesDir, "helm.json")

    @After fun stop() = scope.cancel()

    private fun store() = ConfigStore(context, scope)

    private fun saveTwice() = store().run { update { it.copy(speedAlert = 50) }; flush(); update { it.copy(speedAlert = 90) }; flush() }

    @Test fun setupSurvivesARestart() {
        saveTwice()
        assertEquals(90, store().config.value.speedAlert)
    }

    @Test fun aHalfWrittenFileFallsBackToThePreviousSetup() {
        saveTwice()
        main.writeText(main.readText().take(200))
        assertEquals(50, store().config.value.speedAlert)
    }

    @Test fun powerLostDuringTheSwapStillFindsTheNewSetup() {
        saveTwice()
        main.renameTo(File(main.path + ".new"))
        assertEquals(90, store().config.value.speedAlert)
    }

    @Test fun rubbishInBothFilesStartsFreshInsteadOfCrashing() {
        saveTwice()
        context.filesDir.listFiles()!!.filter { it.name.startsWith("helm") }.forEach { it.writeText("{{{{") }
        assertEquals(HelmConfig(), store().config.value)
    }

    @Test fun onlyRealBackupsAreAccepted() {
        val s = store()
        s.update { it.copy(speedAlert = 70) }
        val backup = s.export()
        s.update { it.copy(speedAlert = 0) }
        assertFalse(s.import("not a backup"))
        assertEquals(0, s.config.value.speedAlert)
        s.import(backup)
        assertEquals(70, s.config.value.speedAlert)
    }

    private fun place(from: String, lat: Double, meters: Float, mps: Float? = null) = Location(from).apply {
        latitude = lat; longitude = 77.2; accuracy = meters; time = 1; elapsedRealtimeNanos = SystemClock.elapsedRealtimeNanos(); if (mps != null) speed = mps
    }

    /** Indoors there are no satellites, but the map, search and routes still have to work. */
    @Test fun aRoughPositionIsUsedUntilGpsArrives() {
        shadowOf(context as android.app.Application).grantPermissions(Manifest.permission.ACCESS_FINE_LOCATION)
        val gps = shadowOf(context.getSystemService(Context.LOCATION_SERVICE) as LocationManager)
        gps.setProviderEnabled("gps", true); gps.setProviderEnabled("network", true)
        SystemClock.setCurrentTimeMillis(1_000_000)
        val drive = DriveRepo(context, scope)
        drive.acquire("test")
        fun send(l: Location) { gps.simulateLocation(l); shadowOf(Looper.getMainLooper()).idle() }
        send(place("network", 28.60, 100f))
        assertEquals(28.60, drive.state.value.lat!!, 1e-6)
        assertNull("a rough position has no speed", drive.state.value.speedMps)
        assertTrue("no empty speedometer before the drive", drive.state.value.beforeDrive)
        send(place("gps", 28.61, 5f, 12f))
        assertEquals(12f, drive.state.value.speedMps!!, 0.01f)
        assertFalse(drive.state.value.beforeDrive)
        assertFalse("a tunnel keeps the speedometer", drive.state.value.copy(speedMps = null).beforeDrive)
        send(place("network", 28.70, 100f))
        assertEquals("GPS wins once it is there", 28.61, drive.state.value.lat!!, 1e-6)
        drive.release("test")
    }

    @Suppress("DEPRECATION")
    private fun note(pkg: String, title: String, text: String, ongoing: Boolean = true): StatusBarNotification {
        val n = Notification.Builder(context, "c").setContentTitle(title).setContentText(text).setOngoing(ongoing).setSmallIcon(R.drawable.ic_stat_helm).build()
        return StatusBarNotification(pkg, pkg, 1, null, 0, 0, 0, n, Process.myUserHandle(), 0L)
    }

    @Test fun onlyCutOutArrowsTakeTheThemeColour() {
        fun read(fill: Int): Boolean {
            val b = Bitmap.createBitmap(48, 48, Bitmap.Config.ARGB_8888).apply { eraseColor(fill); for (i in 12..36) setPixel(i, i, -1) }
            val n = Notification.Builder(context, "c").setContentTitle("350 m").setContentText("Turn right").setOngoing(true).setSmallIcon(R.drawable.ic_stat_helm).setLargeIcon(b).build()
            return NextTurnReader.read(context, StatusBarNotification("com.waze", "com.waze", 1, null, 0, 0, 0, n, Process.myUserHandle(), 0L))!!.tintable
        }
        assertEquals(true, read(0))
        assertEquals(false, read(0xFF336699.toInt()))
    }

    @Test fun nextTurnComesFromNavigationAppsOnly() {
        val turn = NextTurnReader.read(context, note("com.google.android.apps.maps", "350 m", "Turn right onto Ring Road"))!!
        assertEquals("350 m", turn.headline)
        assertEquals("Turn right onto Ring Road", turn.detail)
        assertNull("a chat message is not a turn", NextTurnReader.read(context, note("com.whatsapp", "350 m", "Turn right")))
        assertNull("a finished trip is not a turn", NextTurnReader.read(context, note("com.waze", "You arrived at 14:20", "", ongoing = false)))
        assertNull("no distance yet", NextTurnReader.read(context, note("com.waze", "Waze is running", "Tap to open")))
    }
}
