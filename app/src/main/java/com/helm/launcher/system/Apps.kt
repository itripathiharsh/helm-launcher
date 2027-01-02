package com.helm.launcher.system

import com.helm.launcher.data.Words
import android.content.ActivityNotFoundException
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.LauncherActivityInfo
import android.content.pm.LauncherApps
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.os.Process
import android.os.UserHandle
import android.provider.Settings
import android.util.LruCache
import android.widget.Toast
import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.core.graphics.drawable.toBitmap
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.Collator

@Immutable
data class AppInfo(val key: String, val pkg: String, val label: String)

class AppsRepo(private val context: Context, private val scope: CoroutineScope) {
    private val launcherApps = context.getSystemService(Context.LAUNCHER_APPS_SERVICE) as LauncherApps
    private val user: UserHandle = Process.myUserHandle()
    private val _apps = MutableStateFlow<List<AppInfo>>(emptyList())
    val apps: StateFlow<List<AppInfo>> = _apps.asStateFlow()

    @Volatile private var infos: Map<String, LauncherActivityInfo> = emptyMap()
    private var loading: Job? = null

    /** Sized in bytes: a head unit gives an app as little as 128 MB in total. */
    private val icons = object : LruCache<String, ImageBitmap>(12 * 1024 * 1024) {
        override fun sizeOf(key: String, value: ImageBitmap) = value.width * value.height * 4
    }

    private val callback = object : LauncherApps.Callback() {
        override fun onPackageRemoved(p: String?, u: UserHandle?) = reload()
        override fun onPackageAdded(p: String?, u: UserHandle?) = reload()
        override fun onPackageChanged(p: String?, u: UserHandle?) { icons.evictAll(); reload() }
        override fun onPackagesAvailable(p: Array<out String>?, u: UserHandle?, replacing: Boolean) = reload()
        override fun onPackagesUnavailable(p: Array<out String>?, u: UserHandle?, replacing: Boolean) = reload()
    }

    fun start() {
        runCatching { launcherApps.registerCallback(callback, Handler(Looper.getMainLooper())) }
        reload()
    }

    fun reload() {
        loading?.cancel()
        loading = scope.launch {
            delay(if (_apps.value.isEmpty()) 0 else 300)
            val found = withContext(Dispatchers.IO) {
                val list = runCatching { launcherApps.getActivityList(null, user) }.getOrDefault(emptyList())
                    .filter { it.componentName.packageName != context.packageName }
                infos = list.associateBy { it.componentName.flattenToShortString() }
                val collator = Collator.getInstance()
                list.map { AppInfo(it.componentName.flattenToShortString(), it.componentName.packageName, it.label.toString().trim()) }
                    .distinctBy { it.key }
                    .sortedWith { a, b -> collator.compare(a.label, b.label) }
            }
            _apps.value = found
        }
    }

    fun cachedIcon(key: String): ImageBitmap? = icons.get(key)

    suspend fun icon(key: String, px: Int): ImageBitmap? = icons.get(key) ?: withContext(Dispatchers.IO) {
        runCatching { infos[key]?.getIcon(0)?.toBitmap(px, px)?.asImageBitmap()?.also { icons.put(key, it) } }.getOrNull()
    }

    fun trim() = icons.trimToSize(3 * 1024 * 1024)

    fun find(key: String): AppInfo? = _apps.value.firstOrNull { it.key == key }
    fun firstInstalled(packages: Iterable<String>): AppInfo? = packages.firstNotNullOfOrNull { p -> _apps.value.firstOrNull { it.pkg == p } }

    /** Hears which app is about to open. */
    var opening: (String) -> Unit = {}

    fun launch(key: String): Boolean {
        val component = ComponentName.unflattenFromString(key) ?: return false
        opening(component.packageName)
        return runCatching { launcherApps.startMainActivity(component, user, null, null) }.isSuccess.also { if (!it) toast("That app couldn't be opened") }
    }

    fun launchPackage(pkg: String): Boolean {
        val i = context.packageManager.getLaunchIntentForPackage(pkg) ?: return false
        opening(pkg)
        return start(i)
    }

    fun details(pkg: String) = start(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", pkg, null)))
    fun uninstall(pkg: String) = start(Intent(Intent.ACTION_DELETE, Uri.fromParts("package", pkg, null)))

    fun start(intent: Intent): Boolean = try {
        context.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)); true
    } catch (e: ActivityNotFoundException) { false } catch (e: SecurityException) { false }

    fun toast(text: String) = Toast.makeText(context, Words.tr(text), Toast.LENGTH_LONG).show()

    /** Good first dock: what most drivers use, chosen from what this unit actually has. */
    fun suggestDock(): List<String> = listOf(NextTurnReader.navApps, HeadUnit.radio, music, HeadUnit.phone, video)
        .mapNotNull { firstInstalled(it)?.key }.distinct().take(5)

    companion object {
        val music = listOf(
            "com.spotify.music", "com.google.android.apps.youtube.music", "com.jio.media.jiobeats", "com.gaana", "com.bsbportal.music",
            "com.apple.android.music", "com.amazon.mp3", "deezer.android.app", "org.videolan.vlc", "com.maxmpz.audioplayer",
        ) + HeadUnit.music
        val video = listOf("com.google.android.youtube", "org.videolan.vlc")
    }
}

/**
 * Apps built into common head-unit firmwares, found by package because brand names are unreliable:
 * the same brand ships several firmwares. Anything not installed is simply skipped.
 */
object HeadUnit {
    val radio = listOf(
        "com.syu.radio", "com.syu.carradio", "com.spd.radio", "com.spd.spdradio", "com.tw.radio", "com.microntek.radio", "com.nwd.radio",
        "com.acloud.stub.localradio", "com.jancar.radio", "com.hcn.autoradio", "com.hzbhd.radio", "com.reglink.apps.radio", "com.ts.MainUI",
    )
    val phone = listOf(
        "com.syu.bt", "com.spd.bt", "com.spd.bluetooth", "com.tw.bt", "com.microntek.bluetooth", "com.microntek.bt", "com.nwd.android.phone",
        "com.autochips.bluetooth", "com.jancar.bluetooth", "com.qf.bluetooth", "com.hzbhd.bluetooth", "com.reglink.apps.bluetooth",
        "com.google.android.dialer", "com.android.dialer",
    )
    val music = listOf(
        "com.syu.music", "com.spd.spdmedia", "com.tw.music", "com.microntek.music", "com.nwd.android.music.ui", "com.acloud.stub.localmusic",
        "com.jancar.music", "com.hcn.AutoMediaPlayer", "com.qf.musicplayer", "com.hzbhd.media", "com.reglink.apps.music",
    )
    val sound = listOf(
        "com.syu.eq", "com.spd.spdeq", "com.tw.eq", "com.nwd.audioset", "com.jancar.audiosettings", "com.hcn.autoeq", "com.qf.soundeffect",
        "com.hzbhd.eq", "com.hzbhd.ui.dsp", "com.reglink.equalizer", "com.choiceway.dsp",
    )
    val carSettings = listOf(
        "com.syu.settings", "com.dofun.carsetting", "com.xyauto.Settings", "com.jancar.settings", "com.hcn.autosetting", "com.qf.carsettings",
    )
    val phoneLink = listOf("com.zjinnova.zlink", "com.syu.carlink")

    /** Headlight signals documented for two firmware families; others fall back to sunset. */
    const val TOPWAY_DARK_ON = "com.zjinnova.zlink.action.OUT_DARK_START"
    const val TOPWAY_DARK_OFF = "com.zjinnova.zlink.action.OUT_DARK_STOP"
}
