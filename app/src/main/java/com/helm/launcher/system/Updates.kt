package com.helm.launcher.system

import android.content.Context
import androidx.core.content.edit
import com.helm.launcher.map.Http
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import org.json.JSONObject

data class Update(val version: String, val url: String)

/** Looks for a newer Helm on GitHub, once a day at most. It only tells the driver; nothing is ever installed by itself. */
class Updates(context: Context, private val scope: CoroutineScope, private val wanted: () -> Boolean) {
    private val prefs = context.getSharedPreferences("updates", Context.MODE_PRIVATE)
    val installed: String = runCatching { context.packageManager.getPackageInfo(context.packageName, 0).versionName }.getOrNull().orEmpty()

    private val _found = MutableStateFlow(prefs.getString("release", null)?.let { newer(it, installed) })
    val found: StateFlow<Update?> = _found.asStateFlow()

    @Volatile private var tried = 0L

    fun check() {
        if (!wanted()) { _found.value = null; return }
        val now = System.currentTimeMillis()
        if (now - prefs.getLong("at", 0L) in 0..DAY || now - tried in 0..HOUR) return
        tried = now
        scope.launch(Dispatchers.IO) {
            // No release yet, or no internet: ask again next time Helm opens.
            val text = Http.get(LATEST, 500_000)?.decodeToString() ?: return@launch
            prefs.edit { putString("release", text); putLong("at", now) }
            _found.value = newer(text, installed)
        }
    }

    /** True the first time a new version is seen, and after "Later" again once a week. */
    fun tell(u: Update, now: Long): Boolean {
        if (prefs.getString("told", null) == u.version && now - prefs.getLong("toldAt", 0L) in 0 until WEEK) return false
        prefs.edit { putString("told", u.version); putLong("toldAt", now) }
        return true
    }

    companion object {
        private const val LATEST = "https://api.github.com/repos/itripathiharsh/helm-launcher/releases/latest"
        private const val HOME = "https://github.com/"
        private const val DAY = 86_400_000L
        private const val HOUR = 3_600_000L
        private const val WEEK = 7 * DAY

        fun newer(release: String, installed: String): Update? = runCatching {
            val o = JSONObject(release)
            val version = o.getString("tag_name").trim().removePrefix("v")
            if (o.optBoolean("draft") || o.optBoolean("prerelease") || !isAfter(version, installed)) return null
            val files = o.optJSONArray("assets")
            val apk = (0 until (files?.length() ?: 0)).map { files!!.getJSONObject(it).optString("browser_download_url") }.firstOrNull { it.endsWith(".apk") }
            (apk ?: o.getString("html_url")).takeIf { it.startsWith(HOME) }?.let { Update(version, it) }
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
