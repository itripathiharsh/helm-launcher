package com.helm.launcher.system

import android.content.Context
import android.content.pm.PackageInstaller
import android.os.SystemClock
import android.util.Log
import androidx.core.content.edit
import com.helm.launcher.BuildConfig
import com.helm.launcher.map.Http
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import org.json.JSONObject
import java.io.File

/** A newer Dashscape. [bytes] is known when it is a file that Dashscape can fetch itself; otherwise [url] is a page for the browser. */
data class Update(val version: String, val url: String, val bytes: Long = 0L, val sha256: String? = null, val page: String = url) {
    val direct get() = bytes > 0
    val megabytes get() = (bytes / 1_000_000f + 0.5f).toInt().coerceAtLeast(1)
}

/** How far the new Dashscape has come. [part] runs from 0 to 1 while it downloads. */
data class Getting(val part: Float? = null, val ready: Boolean = false, val installing: Boolean = false, val trouble: String? = null) {
    val busy get() = part != null
}

/** What came of the last look for a newer Dashscape. */
enum class News { None, Looking, Latest, NoInternet }

/**
 * Looks for a newer Dashscape on GitHub every few hours, and every few minutes while there is no internet: a car's hotspot often
 * comes up long after the unit. A newer one is fetched quietly, and installed when the driver says so, because Android asks for that.
 */
class Updates(
    private val context: Context, private val scope: CoroutineScope, private val fits: (File) -> Boolean = { Installer.fits(context, it) }, private val install: (File) -> Unit = { Installer.start(context, it) },
    private val ask: () -> String? = { Http.get(LATEST, 500_000)?.decodeToString() }, private val clock: () -> Long = SystemClock::elapsedRealtime,
    private val wanted: () -> Boolean,
) {
    private val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
    private val home = File(context.noBackupFilesDir, "update")
    val installed: String = runCatching { context.packageManager.getPackageInfo(context.packageName, 0).versionName }.getOrNull().orEmpty()

    private val _found = MutableStateFlow(prefs.getString("release", null)?.takeUnless { BuildConfig.PLAY }?.let { newer(it, installed) })
    val found: StateFlow<Update?> = _found.asStateFlow()

    private val _news = MutableStateFlow(News.None)
    val news: StateFlow<News> = _news.asStateFlow()

    /** When it last asked and last fetched, on a clock that a unit without the right time can't upset. */
    @Volatile private var asked = NEVER
    @Volatile private var fetched = NEVER
    @Volatile private var misses = 0
    /** The driver looked by hand, or stopped a download: not everything is up to the clock then. */
    @Volatile private var byHand = false
    @Volatile private var held = false

    private val _getting = MutableStateFlow(Getting())
    val getting: StateFlow<Getting> = _getting.asStateFlow()
    private val downloads = OneAtATime(scope, _getting)
    /** Asked for and not shown to the driver yet as being here. */
    @Volatile var due = false
    /** The installation under way began before Dashscape was allowed to install apps. */
    @Volatile private var asksFirst = false

    init {
        // This may be the new one's first start: its own file has done its job.
        if (_found.value == null) downloads.between { if (_found.value == null) home.deleteRecursively() }
    }

    private fun file(u: Update) = File(home, "helm-${u.version.filter { it.isLetterOrDigit() || it == '.' }}.apk")

    /** Downloads the new Dashscape. A broken-off download carries on where it stopped. */
    fun get() {
        due = true
        held = false
        fetch()
    }

    private fun fetch() {
        if (BuildConfig.PLAY) return
        val u = _found.value?.takeIf { it.direct } ?: return
        downloads.start(Getting(part = 0f)) { tell ->
            try {
                val f = file(u)
                home.mkdirs()
                home.listFiles()?.forEach { if (it.name != f.name) it.deleteRecursively() }
                // Android needs room for its own copy and for unpacking it.
                if (home.usableSpace < u.bytes * 4 + SPARE) throw Trouble("This unit needs more free space for the update")
                Fetch.into(f, u.url, u.bytes) { tell(Getting(part = it)) }
                if (u.sha256 != null && Fetch.sum(f) != u.sha256 || !fits(f)) { f.delete(); throw Trouble("The file didn't arrive in one piece. Try again.") }
                misses = 0
                Getting(ready = true)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Trouble) {
                misses++
                Getting(trouble = e.text)
            } catch (e: Exception) {
                misses++
                Log.i("Dashscape", "Update download: ${e.javaClass.simpleName}")
                Getting(trouble = "The download stopped. Check your internet connection and try again: it carries on from here.")
            }
        }
    }

    fun stop() {
        due = false
        held = true
        downloads.stop(Getting())
    }

    /** Dashscape closes when this works. */
    fun install() {
        if (BuildConfig.PLAY) return
        val u = _found.value ?: return
        if (!_getting.value.ready || _getting.value.installing) return
        due = false
        // An even newer one was found meanwhile: offer that one from the start.
        if (!file(u).exists()) { _getting.value = Getting(); return }
        _getting.value = Getting(ready = true, installing = true)
        asksFirst = !Installer.allowed(context)
        prefs.edit { putLong(INSTALLING, System.currentTimeMillis()) }
        scope.launch(Dispatchers.IO) {
            runCatching { install(file(u)) }.onFailure { Log.w("Dashscape", "Could not install the update", it); refused(PackageInstaller.STATUS_FAILURE) }
        }
    }

    /** Android's own question is on the screen, or could not be put there. */
    fun asking(shown: Boolean) { if (shown) _getting.value = Getting(ready = true) else refused(PackageInstaller.STATUS_FAILURE) }

    /** [allowed]: Dashscape may install apps by now. */
    fun refused(status: Int, allowed: Boolean = false) {
        prefs.edit { remove(INSTALLING) }
        // Android gives up when it sends the driver to its switch for this. They switched it on, so go on where it stopped.
        if (status == PackageInstaller.STATUS_FAILURE_ABORTED && asksFirst && allowed) { _getting.value = Getting(ready = true); return install() }
        _getting.value = Getting(
            ready = true,
            trouble = when (status) {
                PackageInstaller.STATUS_FAILURE_ABORTED -> "The update wasn't installed. You can try again whenever you like."
                PackageInstaller.STATUS_FAILURE_STORAGE -> "This unit needs more free space for the update"
                PackageInstaller.STATUS_FAILURE_BLOCKED -> "This unit blocked the update"
                else -> "This unit didn't install the update. The browser may still work."
            },
        )
    }

    /** Called every minute while Dashscape is open. */
    fun tick() {
        if (BuildConfig.PLAY) return
        if (!wanted()) { if (!byHand) _found.value = null; return }
        val since = System.currentTimeMillis() - prefs.getLong("at", 0L)
        if (since !in 0..EVERY) check()
        // Quietly, so that installing is all that is left to do. After a restart this only looks the finished file over.
        val g = _getting.value
        if (_found.value?.direct == true && !held && !g.busy && !g.ready && clock() - fetched >= AGAIN) { fetched = clock(); fetch() }
    }

    /** Looks now. [hand]: the driver asked for it. */
    fun check(hand: Boolean = false) {
        if (BuildConfig.PLAY) return
        if (_news.value == News.Looking || !hand && clock() - asked < AGAIN) return
        if (hand) { byHand = true; held = false; fetched = NEVER }
        asked = clock()
        _news.value = News.Looking
        scope.launch(Dispatchers.IO) {
            val text = runCatching(ask).getOrNull()
            if (text != null) {
                prefs.edit { putString("release", text); putLong("at", System.currentTimeMillis()) }
                _found.value = newer(text, installed)
            }
            _news.value = if (text != null) News.Latest else News.NoInternet
        }
    }

    /** Worth a word to the driver: it is here, or it can't come by itself. */
    fun timely(u: Update) = !u.direct || _getting.value.ready || misses >= 3

    /** True the first time a new version is seen, and after "Later" again the next day. */
    fun tell(u: Update, now: Long): Boolean {
        if (prefs.getString("told", null) == u.version && now - prefs.getLong("toldAt", 0L) in 0 until DAY) return false
        prefs.edit { putString("told", u.version); putLong("toldAt", now) }
        return true
    }

    companion object {
        private const val LATEST = BuildConfig.UPDATE_NEWS
        private const val HOME = BuildConfig.UPDATE_HOME
        private const val DAY = 86_400_000L
        private const val EVERY = 3 * 3_600_000L
        private const val AGAIN = 2 * 60_000L
        private const val NEVER = -DAY
        private const val LARGEST = 200_000_000L

        const val PREFS = "updates"
        const val INSTALLING = "installing"
        private const val SPARE = 20_000_000L

        /**
         * Each kind of Dashscape takes only its own file. The light one's ends in "-light.bin", because Helms before 2.6 take the
         * first .apk they see. Where there is none it goes to the release's page: the full one may be refused by its unit.
         */
        fun newer(release: String, installed: String, light: Boolean = BuildConfig.LIGHT): Update? = runCatching {
            val o = JSONObject(release)
            val version = o.getString("tag_name").trim().removePrefix("v")
            if (o.optBoolean("draft") || o.optBoolean("prerelease") || !isAfter(version, installed)) return null
            val files = o.optJSONArray("assets")
            val apk = (0 until (files?.length() ?: 0)).map { files!!.getJSONObject(it) }.firstOrNull { a ->
                a.optString("browser_download_url").let { if (light) it.endsWith("-light.bin") else it.endsWith(".apk") && !it.endsWith("-light.apk") }
            }
            val page = o.getString("html_url").takeIf { it.startsWith(HOME) } ?: return null
            if (apk == null) return Update(version, page)
            val sum = apk.optString("digest").takeIf { it.startsWith("sha256:") }?.removePrefix("sha256:")?.lowercase()
            apk.getString("browser_download_url").takeIf { it.startsWith(HOME) }?.let { Update(version, it, apk.optLong("size").takeIf { n -> n < LARGEST } ?: 0L, sum, if (light) page else it) }
        }.getOrNull()

        fun isAfter(a: String, b: String): Boolean {
            fun parts(s: String) = s.split('.').map { p -> p.takeWhile(Char::isDigit).toIntOrNull() ?: 0 }
            val x = parts(a)
            val y = parts(b)
            for (i in 0 until maxOf(x.size, y.size)) (x.getOrElse(i) { 0 } compareTo y.getOrElse(i) { 0 }).let { if (it != 0) return it > 0 }
            return false
        }
    }
}
