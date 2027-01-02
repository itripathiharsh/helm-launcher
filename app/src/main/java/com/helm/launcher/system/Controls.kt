package com.helm.launcher.system

import com.helm.launcher.data.Words
import android.app.Activity
import android.app.role.RoleManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.media.AudioManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.core.content.ContextCompat
import com.helm.launcher.data.Place
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** Volume, brightness and headlight state. */
class Controls(private val context: Context) {
    private val audio = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager

    private val _volume = MutableStateFlow(readVolume())
    val volume: StateFlow<Float> = _volume.asStateFlow()

    /** Applied to the launcher window; also to the whole system when the user has allowed that. */
    private val _brightness = MutableStateFlow(readBrightness())
    val brightness: StateFlow<Float> = _brightness.asStateFlow()

    /** Null when this head unit has not sent a headlight signal. */
    private val _headlights = MutableStateFlow<Boolean?>(null)
    val headlights: StateFlow<Boolean?> = _headlights.asStateFlow()

    private var beforeMute = 0.4f

    private val receiver = object : BroadcastReceiver() {
        override fun onReceive(c: Context, i: Intent) {
            when (i.action) {
                // A unit that wakes up reports every kind of volume at once. Only this one is shown.
                VOLUME_CHANGED -> if (i.getIntExtra("android.media.EXTRA_VOLUME_STREAM_TYPE", AudioManager.STREAM_MUSIC) == AudioManager.STREAM_MUSIC) _volume.value = readVolume()
                HeadUnit.TOPWAY_DARK_ON -> _headlights.value = true
                HeadUnit.TOPWAY_DARK_OFF -> _headlights.value = false
            }
        }
    }

    fun start() {
        val filter = IntentFilter().apply { addAction(VOLUME_CHANGED); addAction(HeadUnit.TOPWAY_DARK_ON); addAction(HeadUnit.TOPWAY_DARK_OFF) }
        runCatching { ContextCompat.registerReceiver(context, receiver, filter, ContextCompat.RECEIVER_EXPORTED) }
        refresh()
    }

    fun refresh() {
        _volume.value = readVolume()
        _brightness.value = readBrightness()
    }

    fun setVolume(f: Float) {
        val max = audio.getStreamMaxVolume(AudioManager.STREAM_MUSIC)
        runCatching { audio.setStreamVolume(AudioManager.STREAM_MUSIC, Math.round(f.coerceIn(0f, 1f) * max), 0) }
        _volume.value = f.coerceIn(0f, 1f)
    }

    val volumeSteps get() = audio.getStreamMaxVolume(AudioManager.STREAM_MUSIC).coerceAtLeast(1)
    fun volumeStep() = audio.getStreamVolume(AudioManager.STREAM_MUSIC)
    fun setVolumeStep(step: Int) { runCatching { audio.setStreamVolume(AudioManager.STREAM_MUSIC, step.coerceIn(0, volumeSteps), 0) }; _volume.value = readVolume() }

    fun toggleMute() {
        if (_volume.value > 0.001f) { beforeMute = _volume.value; setVolume(0f) } else setVolume(beforeMute)
    }

    fun canSetSystemBrightness(): Boolean = Settings.System.canWrite(context)

    fun setBrightness(f: Float) {
        val v = f.coerceIn(0.04f, 1f)
        _brightness.value = v
        if (canSetSystemBrightness()) runCatching {
            Settings.System.putInt(context.contentResolver, Settings.System.SCREEN_BRIGHTNESS_MODE, Settings.System.SCREEN_BRIGHTNESS_MODE_MANUAL)
            Settings.System.putInt(context.contentResolver, Settings.System.SCREEN_BRIGHTNESS, (v * 255).toInt())
        }
    }

    private fun readVolume(): Float {
        val max = audio.getStreamMaxVolume(AudioManager.STREAM_MUSIC).coerceAtLeast(1)
        return audio.getStreamVolume(AudioManager.STREAM_MUSIC) / max.toFloat()
    }

    private fun readBrightness(): Float =
        runCatching { Settings.System.getInt(context.contentResolver, Settings.System.SCREEN_BRIGHTNESS) / 255f }.getOrDefault(0.7f).coerceIn(0.04f, 1f)

    private companion object { const val VOLUME_CHANGED = "android.media.VOLUME_CHANGED_ACTION" }
}

/** Becoming the home app, with fallbacks because some head-unit ROMs remove the usual screens. */
object HomeRole {
    fun isDefault(context: Context): Boolean =
        context.packageManager.resolveActivity(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME), 0)?.activityInfo?.packageName == context.packageName

    fun request(activity: Activity) {
        if (Build.VERSION.SDK_INT >= 29) {
            val roles = activity.getSystemService(RoleManager::class.java)
            if (roles != null && roles.isRoleAvailable(RoleManager.ROLE_HOME) && !roles.isRoleHeld(RoleManager.ROLE_HOME)) {
                // Needs startActivityForResult: the role dialog closes itself when it can't see its caller.
                @Suppress("DEPRECATION")
                if (runCatching { activity.startActivityForResult(roles.createRequestRoleIntent(RoleManager.ROLE_HOME), 7) }.isSuccess) return
            }
        }
        val tries = listOf(
            Intent(Settings.ACTION_HOME_SETTINGS),
            Intent(Settings.ACTION_MANAGE_DEFAULT_APPS_SETTINGS),
            Intent.createChooser(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME), Words.tr("Choose your home screen")),
        )
        for (i in tries) if (runCatching { activity.startActivity(i) }.isSuccess) return
    }
}

/** Starts navigation in the driver's chosen app, using the link styles that nearly all of them accept. */
object Navigate {
    /** Every link the chosen app may understand, the best one first. */
    fun asks(place: Place, navApp: String?): List<Intent> {
        val target = if (place.lat != null && place.lon != null) "${place.lat},${place.lon}" else Uri.encode(place.query)
        val hasPoint = place.lat != null && place.lon != null
        val google = Intent(Intent.ACTION_VIEW, Uri.parse("google.navigation:q=$target"))
        val waze = Intent(Intent.ACTION_VIEW, Uri.parse(if (hasPoint) "https://waze.com/ul?ll=$target&navigate=yes" else "https://waze.com/ul?q=$target&navigate=yes"))
        val geo = Intent(Intent.ACTION_VIEW, Uri.parse(if (hasPoint) "geo:$target?q=$target(${Uri.encode(place.name)})" else "geo:0,0?q=$target"))
        return when (navApp) {
            null -> listOf(google, geo)
            "com.waze" -> listOf(waze.setPackage(navApp), geo.setPackage(navApp))
            "com.google.android.apps.maps" -> listOf(google.setPackage(navApp), geo.setPackage(navApp))
            else -> listOf(geo.setPackage(navApp))
        }
    }

    fun to(apps: AppsRepo, place: Place, navApp: String?): Boolean {
        val asks = asks(place, navApp)
        if (asks.any { apps.start(it) }) return true
        // The chosen app may have been uninstalled since.
        return apps.start(Intent(asks.last()).setPackage(null)) || run { apps.toast("No navigation app found"); false }
    }

    fun nearby(apps: AppsRepo, what: String, navApp: String?): Boolean {
        val i = Intent(Intent.ACTION_VIEW, Uri.parse("geo:0,0?q=${Uri.encode(what)}"))
        if (navApp != null && apps.start(Intent(i).setPackage(navApp))) return true
        return apps.start(i) || run { apps.toast("No navigation app found"); false }
    }
}
