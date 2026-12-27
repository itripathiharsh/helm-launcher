package com.helm.launcher

import com.helm.launcher.data.Words
import android.annotation.SuppressLint
import android.graphics.Bitmap
import android.graphics.PixelFormat
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.util.Log
import android.view.PixelCopy
import android.view.View
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.view.WindowManager
import android.widget.ImageView
import androidx.annotation.RequiresApi
import androidx.core.graphics.createBitmap
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.coroutines.resume

/**
 * A picture of Helm held in front of everything while a player opens behind it, so the driver never sees the screen change.
 * Needs Android's "Appear on top" switch. Without it nothing is covered and all else works the same.
 */
class Curtain(private val activity: MainActivity) {
    private var view: View? = null
    private var guard: Job? = null
    private val windows get() = activity.applicationContext.getSystemService(WindowManager::class.java)

    fun allowed() = Build.VERSION.SDK_INT >= 26 && Settings.canDrawOverlays(activity)

    /** True once Helm's picture is really on the screen. */
    suspend fun close(): Boolean {
        if (Build.VERSION.SDK_INT < 26 || !allowed() || view != null || !activity.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) return false
        delay(200) // the card that says what is starting has to be in the picture
        val picture = picture() ?: return false
        val v = ImageView(activity.applicationContext).apply { setImageBitmap(picture); scaleType = ImageView.ScaleType.FIT_XY; contentDescription = Words.tr("Starting your song") }
        val hidden = activity.graph.store.config.value.hideSystemBars
        @Suppress("DEPRECATION")
        if (hidden) v.systemUiVisibility = View.SYSTEM_UI_FLAG_HIDE_NAVIGATION or View.SYSTEM_UI_FLAG_FULLSCREEN or View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY or
            View.SYSTEM_UI_FLAG_LAYOUT_STABLE or View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN or View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION
        val place = WindowManager.LayoutParams(
            MATCH_PARENT, MATCH_PARENT, WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS or WindowManager.LayoutParams.FLAG_HARDWARE_ACCELERATED,
            PixelFormat.OPAQUE,
        ).apply {
            title = "HelmCurtain"
            windowAnimations = 0
            if (Build.VERSION.SDK_INT >= 28) layoutInDisplayCutoutMode = if (Build.VERSION.SDK_INT >= 30) WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS else WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
            if (Build.VERSION.SDK_INT >= 30) { fitInsetsTypes = 0 }
        }
        if (runCatching { windows.addView(v, place) }.onFailure { Log.w("Helm", "Could not cover the player", it) }.isFailure) return false
        view = v
        // A call must never ring behind a still picture, and nothing may keep the picture up for good.
        guard = activity.lifecycleScope.launch { withTimeoutOrNull(LONGEST) { activity.graph.comms.call.first { it != null } }; remove() }
        withTimeoutOrNull(400) { suspendCancellableCoroutine { c -> v.postOnAnimation { v.postOnAnimation { if (c.isActive) c.resume(Unit) } } } }
        delay(50)
        return true
    }

    /** Waits until Helm itself is back behind the picture, then takes the picture away. */
    suspend fun open() {
        if (view == null) return
        withTimeoutOrNull(1_500) { activity.lifecycle.currentStateFlow.first { it == Lifecycle.State.RESUMED } }
        delay(150)
        remove()
    }

    fun remove() {
        guard?.cancel(); guard = null
        view?.let { runCatching { windows.removeViewImmediate(it) } }
        view = null
    }

    @SuppressLint("NewApi")
    @RequiresApi(26)
    private suspend fun picture(): Bitmap? = withTimeoutOrNull(500) {
        val root = activity.window.decorView
        val b = runCatching { createBitmap(root.width, root.height) }.getOrNull() ?: return@withTimeoutOrNull null
        suspendCancellableCoroutine { c ->
            runCatching { PixelCopy.request(activity.window, b, { if (c.isActive) c.resume(if (it == PixelCopy.SUCCESS) b else null) }, Handler(Looper.getMainLooper())) }
                .onFailure { if (c.isActive) c.resume(null) }
        }
    }

    companion object { private const val LONGEST = 15_000L }
}
