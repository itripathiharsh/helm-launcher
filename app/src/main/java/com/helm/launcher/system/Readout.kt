package com.helm.launcher.system

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import androidx.core.content.edit
import com.helm.launcher.BuildConfig
import com.helm.launcher.map.Http
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** CarReadout, Dashscape's sister app. Dashscape shows the few car values that matter while driving; CarReadout looks into the car properly. */
class Readout(private val context: Context, private val scope: CoroutineScope, private val apps: AppsRepo) {
    private val prefs = context.getSharedPreferences("readout", Context.MODE_PRIVATE)

    /** Null when this Android is too old for it, or when the Dashscape from Google Play has nothing to offer. */
    val installed: Boolean? get() = if (Build.VERSION.SDK_INT < 26) null else apps.apps.value.any { it.pkg == PKG }.takeIf { it || !BuildConfig.PLAY }

    /** True a single time, and not on the first day's first look around. After that it only waits in Settings, My car. */
    fun offerOnce(now: Long): Boolean {
        if (installed != false || apps.apps.value.isEmpty() || prefs.getBoolean("offered", false)) return false
        val since = runCatching { context.packageManager.getPackageInfo(context.packageName, 0).firstInstallTime }.getOrDefault(now)
        if (now - since < HOUR) return false
        prefs.edit { putBoolean("offered", true) }
        return true
    }

    fun open() { if (!apps.launchPackage(PKG)) apps.toast("That app couldn't be opened") }

    /** The browser downloads it and Android asks before installing. Without an answer from GitHub, its website opens. */
    fun get() {
        if (BuildConfig.PLAY) return
        apps.toast("Opening the download…")
        scope.launch {
            val url = withContext(Dispatchers.IO) { Http.get(LATEST, 500_000)?.decodeToString()?.let(::download) } ?: "https://$SITE/"
            if (!apps.start(Intent(Intent.ACTION_VIEW, Uri.parse(url)))) apps.toast("This unit has no browser to download it with")
        }
    }

    companion object {
        const val PKG = "com.carreadout.app"
        const val SITE = "carreadout.pages.dev"
        private const val REPO = "itripathiharsh/OBD"
        private const val LATEST = "https://api.github.com/repos/$REPO/releases/latest"
        private const val HOUR = 3_600_000L

        /** Only a file from CarReadout's own releases. */
        fun download(release: String): String? = Updates.newer(release, "0")?.url?.takeIf { it.startsWith("https://github.com/$REPO/releases/download/") && it.endsWith(".apk") }
    }
}
