package com.helm.launcher

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.ServiceInfo
import android.media.browse.MediaBrowser
import android.media.session.MediaController
import android.media.session.MediaSession
import android.media.session.MediaSessionManager
import android.provider.Settings
import androidx.test.core.app.ApplicationProvider
import com.helm.launcher.system.MediaRepo
import com.helm.launcher.system.Plays
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.cancel
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowLooper
import java.io.File
import java.util.concurrent.TimeUnit

/** On a real unit Bluetooth or the radio is already there while the last music app is still being started. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [27], application = android.app.Application::class)
class MediaWakeTest {
    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val scope = CoroutineScope(Dispatchers.Main)
    private val sessions = shadowOf(context.getSystemService(Context.MEDIA_SESSION_SERVICE) as MediaSessionManager)

    @After fun stop() = scope.cancel()

    private fun player(pkg: String): MediaController = MediaSession(context, pkg).controller.also { shadowOf(it).setPackageName(pkg) }
    private fun MediaRepo.browser() = MediaRepo::class.java.getDeclaredField("browser").apply { isAccessible = true }.get(this) as MediaBrowser?

    private fun waking(): MediaRepo {
        Settings.Secure.putString(context.contentResolver, "enabled_notification_listeners", "${context.packageName}/com.helm.launcher.system.HelmListener")
        File(context.filesDir, "plays.json").writeText("""[{"pkg":"music.app","title":"Song","plays":1,"lastAt":5}]""")
        val service = ComponentName("music.app", "music.app.Browse")
        shadowOf(context.packageManager).apply {
            addOrUpdateService(ServiceInfo().apply { packageName = service.packageName; name = service.className })
            addIntentFilterForService(service, IntentFilter("android.media.browse.MediaBrowserService"))
        }
        // Answers the bind but never the greeting, like an app that is still starting.
        shadowOf(context as android.app.Application).setComponentNameAndServiceForBindServiceForIntent(Intent("android.media.browse.MediaBrowserService").setComponent(service), service, android.os.Binder().apply { attachInterface(null, "none") })
        val repo = MediaRepo(context, scope, Plays(context, scope)) { null }
        repo.refresh()
        ShadowLooper.idleMainLooper(1_499, TimeUnit.MILLISECONDS)
        assertNull(repo.browser())
        ShadowLooper.idleMainLooper(1, TimeUnit.MILLISECONDS)
        assertNotNull("the last music app is being started", repo.browser())
        assertEquals("still connecting", false, repo.browser()!!.isConnected)
        return repo
    }

    @Test fun `another player turning up while the music app starts does no harm`() {
        val repo = waking()
        sessions.addController(player("com.android.bluetooth"))
        ShadowLooper.idleMainLooper()
        assertNotNull(repo.browser())
        assertEquals(listOf("music.app", "com.android.bluetooth"), repo.now.value.sources)
    }

    @Test fun `the helper connection ends once the music app is there itself`() {
        val repo = waking()
        sessions.addController(player("music.app"))
        ShadowLooper.idleMainLooper()
        assertNull(repo.browser())
    }
}
