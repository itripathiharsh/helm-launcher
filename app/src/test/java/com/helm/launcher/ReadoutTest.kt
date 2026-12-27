package com.helm.launcher

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageInfo
import androidx.test.core.app.ApplicationProvider
import com.helm.launcher.data.Adapter
import com.helm.launcher.data.FormFactor
import com.helm.launcher.data.HelmConfig
import com.helm.launcher.data.Language
import com.helm.launcher.data.Words
import com.helm.launcher.system.AppInfo
import com.helm.launcher.system.AppsRepo
import com.helm.launcher.system.CarLink
import com.helm.launcher.system.LinkState
import com.helm.launcher.system.Readout
import com.helm.launcher.theme.Themes
import com.helm.launcher.ui.Access
import com.helm.launcher.ui.ReadoutSheet
import com.helm.launcher.ui.SettingsActions
import com.helm.launcher.ui.SettingsPage
import com.helm.launcher.ui.SettingsScreen
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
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

/** The suggestion must never nag, and only ever lead to CarReadout itself. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [27], application = android.app.Application::class)
class ReadoutTest {
    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val scope = CoroutineScope(Dispatchers.Unconfined)
    private val apps = AppsRepo(context, scope)
    @After fun stop() = scope.cancel()

    @Suppress("UNCHECKED_CAST")
    private fun have(vararg packages: String) {
        val f = AppsRepo::class.java.getDeclaredField("_apps").apply { isAccessible = true }
        (f.get(apps) as MutableStateFlow<List<AppInfo>>).value = packages.map { AppInfo("$it/.Main", it, it) }
    }
    private val later = 10L * 86_400_000 + System.currentTimeMillis()

    @Test fun itIsOfferedOnceAndOnlyWhenItIsMissing() {
        val r = Readout(context, scope, apps)
        assertFalse("the list of apps isn't read yet", r.offerOnce(later))
        have("com.spotify.music", Readout.PKG)
        assertEquals(true, r.installed); assertFalse(r.offerOnce(later))
        have("com.spotify.music")
        assertEquals(false, r.installed)
        val since = context.packageManager.getPackageInfo(context.packageName, 0).firstInstallTime
        assertFalse("not in the first hour", r.offerOnce(since + 60_000))
        assertTrue(r.offerOnce(later))
        assertFalse(r.offerOnce(later)); assertFalse("also after a restart", Readout(context, scope, apps).offerOnce(later))
    }

    @Test fun anOldAndroidNeverHearsOfIt() {
        have("com.spotify.music")
        val real = android.os.Build.VERSION.SDK_INT
        fun pretend(sdk: Int) = org.robolectric.util.ReflectionHelpers.setStaticField(android.os.Build.VERSION::class.java, "SDK_INT", sdk)
        pretend(25)
        try { Readout(context, scope, apps).let { assertNull(it.installed); assertFalse(it.offerOnce(later)) } } finally { pretend(real) }
    }

    @Test fun theDownloadIsCarReadoutsOwn() {
        fun release(link: String) = """{"tag_name":"v1.9.1","html_url":"https://github.com/itripathiharsh/OBD/releases/tag/v1.9.1","assets":[{"browser_download_url":"$link"}]}"""
        val good = "https://github.com/itripathiharsh/OBD/releases/download/v1.9.1/CarReadout-1.9.1.apk"
        assertEquals(good, Readout.download(release(good)))
        assertNull(Readout.download(release("https://github.com/someone/else/releases/download/v1/CarReadout.apk")))
        assertNull(Readout.download(release("https://example.com/CarReadout.apk")))
        assertNull(Readout.download("""{"message":"Not Found"}"""))
    }

    /** Two apps can't use one adapter. */
    @Test fun helmLetsGoOfTheAdapterWhileCarReadoutIsOpen() {
        val link = CarLink(context, scope, MutableStateFlow(HelmConfig(adapter = Adapter("OBDII", "00:11:22:33:44:55"))), MutableStateFlow(true))
        fun settled(want: (LinkState) -> Boolean) = (1..200).any { Thread.sleep(10); want(link.health.value.link) }
        assertTrue(settled { it != LinkState.Off })
        link.lent.value = true
        assertTrue(settled { it == LinkState.Off })
        link.lent.value = false
        assertTrue(settled { it != LinkState.Off })
    }

    @Test fun openingItFromAnywhereInHelmIsNoticed() {
        val opened = mutableListOf<String>(); apps.opening = { opened += it }
        val main = ComponentName(Readout.PKG, "${Readout.PKG}.Main")
        shadowOf(context.packageManager).run {
            installPackage(PackageInfo().apply { packageName = Readout.PKG }); addActivityIfNotPresent(main)
            addIntentFilterForActivity(main, IntentFilter(Intent.ACTION_MAIN).apply { addCategory(Intent.CATEGORY_LAUNCHER) })
        }
        Readout(context, scope, apps).open(); apps.launch(main.flattenToString())
        assertEquals(listOf(Readout.PKG, Readout.PKG), opened)
    }
}

class ReadoutShots : Shots() {
    @After fun english() = Words.use(Language.English)
    private val access = Access(home = false, location = true, media = false, brightness = false, onTop = false, mediaBlocked = false)

    @Test @Config(qualifiers = "w800dp-h480dp-land-mdpi") fun small() {
        Themes.all.forEach { t -> shot("readout-tiny-${t.id}", t) { ReadoutSheet({}, {}) } }
        Words.use(Language.Hindi); shot("readout-tiny-hindi", Themes.byId("aurora")) { ReadoutSheet({}, {}) }
    }
    @Test fun usual() { listOf("aurora", "monaco", "gazette").forEach { shot("readout-$it", Themes.byId(it)) { ReadoutSheet({}, {}) } }; Words.use(Language.Hindi); shot("readout-hindi", Themes.byId("aurora")) { ReadoutSheet({}, {}) } }
    @Test @Config(qualifiers = "w600dp-h1024dp-port-mdpi") fun tall() = shot("readout-tall", Themes.byId("neon")) { ReadoutSheet({}, {}) }
    @Test @Config(qualifiers = "w1000dp-h2600dp-port-mdpi") fun page() = listOf(false, true).forEach { there ->
        val a = object : SettingsActions by NoSettings { override val hasReadout = there }
        shot("readout-page-$there", Themes.byId("aurora")) { SettingsScreen(SettingsPage.Car, {}, FakeCockpit.sample, FormFactor.Landscape, true, false, access, { it }, a) {} }
    }
}
