package com.helm.launcher

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.helm.launcher.data.Language
import com.helm.launcher.data.Words
import com.helm.launcher.data.FormFactor
import com.helm.launcher.system.Fetch
import com.helm.launcher.system.Getting
import com.helm.launcher.system.Update
import com.helm.launcher.system.Updates
import com.helm.launcher.talk.Extra
import com.helm.launcher.talk.Pack
import com.helm.launcher.talk.WakePack
import com.helm.launcher.theme.Themes
import com.helm.launcher.ui.Access
import com.helm.launcher.ui.SettingsActions
import com.helm.launcher.ui.SettingsPage
import com.helm.launcher.ui.SettingsScreen
import com.helm.launcher.ui.UpdateSheet
import com.helm.launcher.ui.WakeSheet
import com.sun.net.httpserver.HttpServer
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.cancel
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.tukaani.xz.LZMA2Options
import org.tukaani.xz.XZOutputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.net.InetAddress
import java.net.InetSocketAddress
import java.security.MessageDigest
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import kotlin.random.Random

/** The extra holds program code, so nothing but the exact file may ever be used, and a bad connection must not spoil it. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [27], application = android.app.Application::class)
class WakePackTest {
    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val scope = CoroutineScope(Dispatchers.Default)
    private val home = File(context.noBackupFilesDir, "voice")
    private val names = listOf("libsherpa-onnx-jni.so", "encoder.onnx", "decoder.onnx", "joiner.onnx", "tokens.txt", "keywords.txt")
    private val inside = names.associateWith { Random(it.hashCode()).nextBytes(60_000) }

    private fun packed(files: Map<String, ByteArray>): ByteArray = ByteArrayOutputStream().also { o ->
        ZipOutputStream(XZOutputStream(o, LZMA2Options(1))).use { z -> files.forEach { (n, b) -> z.putNextEntry(ZipEntry(n)); z.write(b); z.closeEntry() } }
    }.toByteArray()
    private val good = packed(inside)
    private fun pack(of: ByteArray = good) = Pack("p.zip.xz", of.size.toLong(), 400_000, MessageDigest.getInstance("SHA-256").digest(of).joinToString("") { "%02x".format(it) })

    private val asked = java.util.Collections.synchronizedList(mutableListOf<String?>())
    private var serve = good
    /** Hangs up after this many bytes, like a hotspot that drops out. */
    private var cutAfter = Int.MAX_VALUE
    private var answer = 200
    /** The connection hangs half way until this opens. */
    @Volatile private var hold: java.util.concurrent.CountDownLatch? = null
    private val threads = java.util.concurrent.Executors.newCachedThreadPool()
    private val server = HttpServer.create(InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0).apply {
        createContext("/") { x ->
            val range = x.requestHeaders.getFirst("Range"); asked += range
            val from = range?.removePrefix("bytes=")?.removeSuffix("-")?.toInt() ?: 0
            if (answer != 200) { x.sendResponseHeaders(answer, -1); x.close(); return@createContext }
            val whole = if (x.requestURI.path.endsWith(".apk")) app else serve
            val body = whole.copyOfRange(from, whole.size)
            x.sendResponseHeaders(if (range == null) 200 else 206, body.size.toLong())
            val half = if (hold == null) 0 else body.size / 2
            runCatching { x.responseBody.write(body, 0, half); x.responseBody.flush(); hold?.await(5, java.util.concurrent.TimeUnit.SECONDS); x.responseBody.write(body, half, minOf(body.size, cutAfter) - half); x.responseBody.flush() }
            x.close()
        }
        executor = threads
        start()
    }
    @org.junit.Before fun hurry() { Fetch.pause = 1 }
    @After fun stop() { hold?.countDown(); scope.cancel(); server.stop(0); threads.shutdownNow(); home.deleteRecursively(); updates.deleteRecursively() }

    private fun wake(p: Pack? = pack()) = WakePack(context, scope, "http://127.0.0.1:${server.address.port}/", p)
    private fun WakePack.finish(): Extra { get(); repeat(1000) { if (!state.value.busy) return state.value; Thread.sleep(10) }; error("never ended") }
    private fun there() = home.listFiles().orEmpty().map { it.name }

    @Test fun itArrivesWholeAndStays() {
        val w = wake()
        assertFalse(w.state.value.ready)
        assertEquals(true, w.finish().ready); assertTrue(w.wanted)
        inside.forEach { (n, b) -> assertArrayEquals(n, b, File(home, "pack-1/$n").readBytes()) }
        assertFalse("nobody may change the engine", File(home, "pack-1/${names[0]}").canWrite())
        assertEquals("the download itself is cleaned up", listOf("pack-1"), there())
        assertTrue("after a restart", wake().state.value.ready)
        w.get(); assertEquals("never twice", 1, asked.size)
    }

    @Test fun aLostConnectionCarriesOnWhereItStopped() {
        val w = wake(); cutAfter = 100_000
        assertTrue("by itself, however often it drops", w.finish().ready)
        assertEquals(listOf(null) + (100_000 until good.size step 100_000).map { "bytes=$it-" }, asked.toList())
    }

    @Test fun withoutAnyInternetItSaysSoAndCarriesOnLater() {
        cutAfter = 0
        assertTrue(wake().finish().trouble!!.startsWith("The download stopped")); assertEquals("six tries that bring nothing", 6, asked.size)
        cutAfter = Int.MAX_VALUE
        assertTrue(wake().finish().ready)
    }

    @Test fun anotherFileIsNeverUsed() {
        serve = good.clone().also { it[good.size / 2] = (it[good.size / 2] + 1).toByte() }
        val x = wake().finish()
        assertFalse(x.ready); assertTrue(x.trouble!!.contains("one piece")); assertEquals(emptyList<String>(), there())
        serve = good + ByteArray(5_000)
        assertFalse("a longer one", wake().finish().ready || File(home, "p.zip.xz").length() > good.size)
        serve = good
        assertTrue("and it can be tried again", wake().finish().ready)
    }

    @Test fun oddThingsInThePackStayOut() {
        serve = packed(inside + ("../evil.txt" to ByteArray(9)) + ("evil.txt" to ByteArray(9)))
        assertTrue(wake(pack(serve)).finish().ready)
        assertEquals(names.toSet(), File(home, "pack-1").list()!!.toSet()); assertFalse(File(home, "evil.txt").exists())
        home.deleteRecursively()
        serve = packed(inside - "joiner.onnx")
        assertFalse(wake(pack(serve)).finish().ready); assertFalse(File(home, "pack-1").exists())
    }

    @Test fun troubleIsToldAndStopStops() {
        answer = 404; assertTrue(wake().finish().trouble!!.startsWith("The download stopped"))
        answer = 200
        assertTrue(wake(Pack("p.zip.xz", good.size.toLong(), Long.MAX_VALUE / 2, "")).finish().trouble!!.contains("free space"))
        val w = wake(); w.get(); w.stop(); Thread.sleep(200)
        assertFalse(w.wanted); assertNull(w.state.value.part); assertNull(w.state.value.trouble)
        wake(null).let { it.get(); assertFalse(it.fits); assertFalse(it.state.value.busy) }
    }

    @Test fun itIsOfferedOnceAfterTheMicrophoneWasUsed() {
        val w = wake()
        assertFalse(w.offerOnce()); w.talked = true
        assertTrue(w.offerOnce()); assertFalse(w.offerOnce()); assertFalse(wake().also { it.talked = true }.offerOnce())
    }

    @Test fun thePublishedPacksAreTheOnesHelmKnows() {
        assertEquals("https://github.com/itripathiharsh/helm-launcher/releases/download/voice-1/", BuildConfig.VOICE_FROM)
        assertEquals("https://api.github.com/repos/itripathiharsh/helm-launcher/releases/latest" to "https://github.com/", BuildConfig.UPDATE_NEWS to BuildConfig.UPDATE_HOME)
        val dist = File("../dist/voice").takeIf { it.isDirectory } ?: File("dist/voice")
        WakePack.PACKS.forEach { (abi, p) -> File(dist, p.file).takeIf { it.exists() }?.let { assertEquals(abi, p.bytes, it.length()); assertEquals(abi, p.sha256, Fetch.sum(it)) } }
    }

    @Test fun aNewOneIsToldNowAndTheNextDay() {
        val day = 86_400_000L
        val u = Updates(context, scope, wanted = { true })
        val v = Update("99.0.0", "https://github.com/a")
        assertTrue(u.tell(v, day)); assertFalse(u.tell(v, day + 1000)); assertTrue(u.tell(v, 2 * day)); assertTrue("another version", u.tell(Update("99.1.0", v.url), 2 * day))
    }

    private fun release(v: String) = """{"tag_name":"v$v","html_url":"https://github.com/a/b","assets":[]}"""
    private fun Updates.settled() { repeat(500) { if (news.value != com.helm.launcher.system.News.Looking) return; Thread.sleep(10) } }

    /** The unit starts before the hotspot does, and stays open for the whole drive. */
    @Test fun aLateHotspotIsNoticedWithinMinutes() {
        var time = 0L; var online = false; var asks = 0
        val u = Updates(context, scope, ask = { asks++; if (online) release("99.0.0") else null }, clock = { time }) { true }
        u.tick(); u.settled(); assertEquals(com.helm.launcher.system.News.NoInternet, u.news.value); assertNull(u.found.value)
        time += 60_000; u.tick(); u.settled(); assertEquals("not every minute", 1, asks)
        online = true; time += 60_000; u.tick(); u.settled()
        assertEquals("99.0.0", u.found.value?.version); assertEquals(2, asks)
    }

    /** Two releases on one day: the second one used to stay unseen until the next day. */
    @Test fun theSecondReleaseOfADayIsFoundToo() {
        var time = 0L; var out = "0.1"; var asks = 0
        val u = Updates(context, scope, ask = { asks++; release(out) }, clock = { time }) { true }
        u.tick(); u.settled(); assertNull(u.found.value)
        out = "99.0.0"; time += 600_000; u.tick(); u.settled(); assertEquals("a good answer lasts a while", 1, asks)
        context.getSharedPreferences(Updates.PREFS, 0).edit().putLong("at", System.currentTimeMillis() - 3 * 3_600_000L - 1000).commit()
        u.tick(); u.settled(); assertEquals("99.0.0", u.found.value?.version)
        out = "99.1.0"; u.check(hand = true); u.settled(); assertEquals("by hand at once", "99.1.0", u.found.value?.version)
    }

    @Test fun anUpdateComesByItselfAndWaitsForOneTap() {
        val u = update(ask = { null })
        assertFalse("nothing to say yet", u.timely(u.found.value!!))
        u.tick(); repeat(1000) { if (!u.getting.value.ready) Thread.sleep(10) }
        assertTrue(u.getting.value.ready); assertFalse("quietly", u.due); assertTrue(u.timely(u.found.value!!)); assertTrue(installed.isEmpty())
        context.getSharedPreferences(Updates.PREFS, 0).edit().putString("release", release("9.0.0")).commit()
        val again = update(ask = { null }); again.tick(); repeat(1000) { if (!again.getting.value.ready) Thread.sleep(10) }
        assertTrue(again.getting.value.ready); assertEquals("after a restart without a second download", 1, asked.size)
        again.install(); repeat(200) { if (installed.isEmpty()) Thread.sleep(10) }; assertArrayEquals(app, installed.single())
    }

    // --- Dashscape's own update, over the same bad connection ---

    private val app = Random(5).nextBytes(300_000)
    private val updates = File(context.noBackupFilesDir, "update")
    private val installed = java.util.Collections.synchronizedList(mutableListOf<ByteArray>())
    /** Only GitHub is ever offered, so the test puts its own address in afterwards. */
    private fun update(fits: Boolean = true, ask: () -> String? = { null }, sum: String? = Pack("", 0, 0, MessageDigest.getInstance("SHA-256").digest(app).joinToString("") { "%02x".format(it) }).sha256): Updates {
        val u = Updates(context, scope, { fits }, { installed += it.readBytes() }, ask) { true }
        val found = Updates::class.java.getDeclaredField("_found").apply { isAccessible = true }.get(u) as kotlinx.coroutines.flow.MutableStateFlow<Update?>
        Thread.sleep(100) // the clean-up at the start
        found.value = Update("9.0.0", "http://127.0.0.1:${server.address.port}/Helm.apk", app.size.toLong(), sum)
        return u
    }
    private fun Updates.finish(): Getting { get(); repeat(1000) { if (!getting.value.busy) return getting.value; Thread.sleep(10) }; error("never ended") }

    @Test fun aNewHelmIsFetchedAndHandedOver() {
        val u = update()
        u.install(); assertTrue("nothing to install yet", installed.isEmpty() && !u.getting.value.installing)
        assertTrue(u.finish().ready); assertTrue(u.due)
        u.install(); u.install()
        repeat(200) { if (installed.isEmpty()) Thread.sleep(10) }; Thread.sleep(50)
        assertEquals("once, however often it is pressed", 1, installed.size); assertArrayEquals(app, installed[0]); assertFalse(u.due)
        u.refused(android.content.pm.PackageInstaller.STATUS_FAILURE_ABORTED)
        assertTrue("and it can be tried again without another download", u.getting.value.let { it.ready && !it.installing && it.trouble != null })
        u.install(); assertTrue(u.getting.value.installing); assertEquals(1, asked.size)
        u.refused(android.content.pm.PackageInstaller.STATUS_FAILURE_ABORTED, true)
        assertTrue("switched on on the way: it goes on by itself, once", u.getting.value.installing)
    }

    @Test fun stopAndUpdateAgainRightAway() {
        val u = update()
        repeat(5) { u.get(); u.stop() }
        assertEquals(Getting(), u.getting.value); assertFalse(u.due)
        assertTrue(u.finish().ready); assertArrayEquals(app, updates.listFiles()!!.single().readBytes())
        updates.deleteRecursively(); u.install()
        assertEquals("the file is gone: offered from the start", Getting(), u.getting.value); assertTrue(installed.isEmpty())
    }

    /** Stop, Download, Stop, Download while the first still hangs on the network. */
    private fun hurry(get: () -> Unit, stop: () -> Unit, idle: () -> Boolean) {
        val open = java.util.concurrent.CountDownLatch(1); hold = open
        get(); repeat(500) { if (asked.isEmpty()) Thread.sleep(10) }; Thread.sleep(100)
        stop(); assertTrue(idle())
        repeat(3) { get(); stop() }
        assertTrue(idle()); get(); Thread.sleep(200)
        assertEquals("the next waits until the first let go of the file", 1, asked.size); assertFalse(idle())
        stop(); open.countDown(); Thread.sleep(300)
        assertTrue("a stopped one says nothing any more", idle())
        hold = null
    }
    @Test fun aHangingUpdateStaysStopped() {
        val u = update()
        hurry(u::get, u::stop) { u.getting.value == Getting() }
        assertTrue(u.finish().ready); assertArrayEquals(app, updates.listFiles()!!.single().readBytes())
    }
    @Test fun aHangingPackStaysStopped() {
        val w = wake()
        hurry(w::get, w::stop) { w.state.value.let { !it.ready && !it.busy && it.trouble == null } }
        assertTrue(w.finish().ready); inside.forEach { (n, b) -> assertArrayEquals(n, b, File(home, "pack-1/$n").readBytes()) }
    }
    @Test fun aHundredQuickStops() {
        val u = update(); val w = wake()
        repeat(100) { u.get(); w.get(); if (it % 10 == 0) Thread.sleep(3); u.stop(); w.stop(); assertEquals(Getting(), u.getting.value) }
        assertTrue(u.finish().ready); assertArrayEquals(app, updates.listFiles()!!.single().readBytes())
        assertTrue(w.finish().ready); inside.forEach { (n, b) -> assertArrayEquals(n, b, File(home, "pack-1/$n").readBytes()) }
    }

    @Test fun aBrokenUpdateIsNeverInstalled() {
        val u = update(); cutAfter = 0
        assertTrue(u.finish().trouble!!.startsWith("The download stopped")); asked.clear()
        cutAfter = 100_000
        assertTrue(u.finish().ready); assertEquals(listOf(null, "bytes=100000-", "bytes=200000-"), asked.toList()); cutAfter = Int.MAX_VALUE
        assertTrue("another file than GitHub's", update(sum = "00").finish().let { !it.ready && it.trouble!!.contains("one piece") })
        assertEquals(0, updates.listFiles().orEmpty().size)
        assertFalse("not a newer Dashscape", update(fits = false).finish().ready)
        assertFalse("and rubbish isn't an app at all", com.helm.launcher.system.Installer.fits(context, File(context.cacheDir, "x").apply { writeBytes(app) }))
        assertTrue(installed.isEmpty())
    }
}

class ExtraShots : Shots() {
    @After fun english() = Words.use(Language.English)
    private val access = Access(home = false, location = true, media = false, brightness = false, onTop = false, mediaBlocked = false)
    private val stopped = Extra(trouble = "The download stopped. Check your internet connection and try again: it carries on from here.")

    @Test @Config(qualifiers = "w800dp-h480dp-land-mdpi") fun small() {
        Themes.all.forEachIndexed { i, t ->
            if (i % 2 == 0) shot("extra-tiny-${t.id}", t) { WakeSheet(Extra(), false, {}, {}, {}) } else shot("extra-tiny-${t.id}", t) { New() }
        }
        Words.use(Language.Hindi)
        val a = Themes.byId("aurora")
        shot("extra-hindi-offer", a) { WakeSheet(Extra(), false, {}, {}, {}) }
        shot("extra-hindi-busy", a) { WakeSheet(Extra(part = 0.37f), false, {}, {}, {}) }
        shot("extra-hindi-stopped", a) { WakeSheet(stopped, true, {}, {}, {}) }
        shot("extra-hindi-update", a) { New() }
        shot("extra-hindi-update-trouble", a) { New(Getting(ready = true, trouble = "This unit didn't install the update. The browser may still work.")) }
    }
    @androidx.compose.runtime.Composable private fun New(x: Getting = Getting(), u: Update = Update("2.7.0", "https://github.com/a", 2_834_102)) = UpdateSheet(u, "2.6.0", x, object : com.helm.launcher.ui.UpdateActions {
        override fun get() = Unit
        override fun install() = Unit
        override fun stop() = Unit
        override fun browse() = Unit
    }) {}
    @Test fun usual() {
        val a = Themes.byId("aurora")
        shot("extra-offer", a) { WakeSheet(Extra(), false, {}, {}, {}) }
        shot("extra-busy", Themes.byId("monaco")) { WakeSheet(Extra(part = 0.37f), false, {}, {}, {}) }
        shot("extra-unpacking", a) { WakeSheet(Extra(part = 1f), false, {}, {}, {}) }
        shot("extra-stopped", Themes.byId("gazette")) { WakeSheet(stopped, true, {}, {}, {}) }
        shot("extra-ready", a) { WakeSheet(Extra(ready = true), false, {}, {}, {}) }
        shot("extra-update", a) { New() }
        shot("extra-update-page", a) { New(u = Update("2.7.0", "https://github.com/a")) }
        shot("extra-update-busy", a) { New(Getting(part = 0.6f)) }
        shot("extra-update-ready", a) { New(Getting(ready = true)) }
        shot("extra-update-installing", a) { New(Getting(ready = true, installing = true)) }
        shot("extra-update-trouble", Themes.byId("monaco")) { New(Getting(ready = true, trouble = "This unit didn't install the update. The browser may still work.")) }
        listOf(Extra(), Extra(part = 0.37f), Extra(ready = true)).forEachIndexed { i, x ->
            val s = object : SettingsActions by NoSettings { override val wakeExtra = x }
            shot("extra-page-$i", a) { SettingsScreen(SettingsPage.Talk, {}, FakeCockpit.sample, FormFactor.Landscape, true, false, access, { it }, s) {} }
        }
    }
}
