package com.helm.launcher

import android.app.Notification
import android.content.Context
import android.graphics.Bitmap
import android.os.Process
import android.service.notification.StatusBarNotification
import androidx.test.core.app.ApplicationProvider
import com.helm.launcher.data.ConfigStore
import com.helm.launcher.data.HelmConfig
import com.helm.launcher.system.NextTurnReader
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.cancel
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/** The two places where the outside world is least reliable: storage during a power cut, and other apps' notifications. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [27], application = android.app.Application::class)
class DeviceRulesTest {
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
