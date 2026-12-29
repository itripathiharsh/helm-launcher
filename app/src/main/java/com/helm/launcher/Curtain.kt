package com.helm.launcher

import com.helm.launcher.data.Words
import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.PixelFormat
import android.graphics.Rect
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.provider.Settings
import android.util.Log
import android.view.PixelCopy
import android.view.View
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.view.WindowManager
import android.widget.FrameLayout
import android.widget.ImageView
import androidx.annotation.RequiresApi
import androidx.compose.runtime.mutableStateOf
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
import kotlin.math.abs
import kotlin.math.sin

/**
 * A picture of Dashscape held in front of everything while a player opens behind it, so the driver never sees the screen change.
 * Needs Android's "Appear on top" switch. Without it nothing is covered and all else works the same.
 */
class Curtain(private val activity: MainActivity) {
    /** Where the card shows that something is going on, so that it keeps moving in front of the still picture. */
    class Beat(val area: Rect, val color: Int)
    var beat: Beat? = null
    /** While the picture is being taken, the card leaves that spot empty. */
    val posing = mutableStateOf(false)

    private var view: View? = null
    private var guard: Job? = null
    private val windows get() = activity.applicationContext.getSystemService(WindowManager::class.java)

    fun allowed() = Build.VERSION.SDK_INT >= 26 && Settings.canDrawOverlays(activity)

    /** True once Dashscape's picture is really on the screen. */
    suspend fun close(): Boolean {
        if (Build.VERSION.SDK_INT < 26 || !allowed() || view != null || !activity.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) return false
        delay(150) // the card that says what is starting has to be in the picture
        posing.value = true
        try { delay(50); return cover(picture() ?: return false) } finally { posing.value = false }
    }

    @RequiresApi(26)
    private suspend fun cover(picture: Bitmap): Boolean {
        val v = FrameLayout(activity.applicationContext).apply { contentDescription = Words.tr("Starting your song") }
        v.addView(ImageView(v.context).apply { setImageBitmap(picture); scaleType = ImageView.ScaleType.FIT_XY }, FrameLayout.LayoutParams(MATCH_PARENT, MATCH_PARENT))
        beat?.let { b -> v.addView(BeatView(v.context, b.color, !activity.graph.store.config.value.reduceMotion), FrameLayout.LayoutParams(b.area.width(), b.area.height()).apply { leftMargin = b.area.left; topMargin = b.area.top }) }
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
        if (runCatching { windows.addView(v, place) }.onFailure { Log.w("Dashscape", "Could not cover the player", it) }.isFailure) return false
        view = v
        // A call must never ring behind a still picture, and nothing may keep the picture up for good.
        guard = activity.lifecycleScope.launch { withTimeoutOrNull(LONGEST) { activity.graph.comms.call.first { it != null } }; remove() }
        withTimeoutOrNull(400) { suspendCancellableCoroutine { c -> v.postOnAnimation { v.postOnAnimation { if (c.isActive) c.resume(Unit) } } } }
        delay(50)
        return true
    }

    /** Waits until Dashscape itself is back behind the picture, then takes the picture away. */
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

/** Five bars that rise and fall like a level meter: something is being done. */
object Beats {
    const val BARS = 5
    /** How tall bar [i] is at [ms], as a part of the whole height. */
    fun height(i: Int, ms: Long) = 0.28f + 0.72f * abs(sin(ms / 380.0 + i * 0.85)).toFloat()
}

private class BeatView(context: Context, color: Int, private val moves: Boolean) : View(context) {
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { this.color = color }

    override fun onDraw(canvas: Canvas) {
        val ms = if (moves) SystemClock.uptimeMillis() else 0L
        val w = width / (Beats.BARS * 2 - 1f)
        for (i in 0 until Beats.BARS) { val h = height * Beats.height(i, ms); canvas.drawRoundRect(i * 2 * w, (height - h) / 2, (i * 2 + 1) * w, (height + h) / 2, w / 2, w / 2, paint) }
        if (moves) postInvalidateOnAnimation()
    }
}
