package com.helm.launcher

import android.annotation.SuppressLint
import android.content.Context
import android.content.res.Configuration
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.RippleDrawable
import android.content.res.ColorStateList
import android.os.Build
import android.provider.Settings
import android.util.Log
import android.view.Gravity
import android.view.HapticFeedbackConstants
import android.view.MotionEvent
import android.view.ViewConfiguration
import android.view.WindowManager
import android.widget.ImageView
import androidx.core.content.edit
import com.helm.launcher.data.Words
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * The way back from any other app: a small round button that floats over it. A tap brings Dashscape to the front, holding it
 * starts listening, and it can be dragged out of the way. Needs Android's "Appear on top" switch.
 */
class Bubble(private val context: Context, private val scope: CoroutineScope, private val wanted: () -> Boolean, private val busy: () -> Boolean) {
    private val windows = context.getSystemService(Context.WINDOW_SERVICE) as WindowManager
    private val prefs = context.getSharedPreferences("bubble", Context.MODE_PRIVATE)
    private var view: Button? = null
    private var coming: Job? = null

    /** Dashscape has left the screen. */
    fun show() {
        coming?.cancel()
        if (Build.VERSION.SDK_INT < 26) return
        coming = scope.launch {
            // While Dashscape opens a song or a route behind itself, it is about to return without any help.
            do delay(700) while (busy())
            if (view == null && wanted() && Settings.canDrawOverlays(context)) add()
        }
    }

    fun hide() {
        coming?.cancel(); coming = null
        view?.let { runCatching { windows.removeViewImmediate(it) } }
        view = null
    }

    @SuppressLint("NewApi")
    private fun add() {
        val b = Button(context)
        val p = WindowManager.LayoutParams(
            b.size, b.size, WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS or WindowManager.LayoutParams.FLAG_HARDWARE_ACCELERATED,
            PixelFormat.TRANSLUCENT,
        ).apply { title = "HelmButton"; gravity = Gravity.TOP or Gravity.START }
        b.place(p)
        if (runCatching { windows.addView(b, p) }.onFailure { Log.w("Dashscape", "Could not show the Dashscape button", it) }.isSuccess) view = b
    }

    private inner class Button(c: Context) : ImageView(c) {
        private val dp = resources.displayMetrics.let { minOf(it.widthPixels, it.heightPixels) / 720f }.coerceAtLeast(resources.displayMetrics.density)
        val size = (72 * dp).roundToInt()
        private val slop = ViewConfiguration.get(c).scaledTouchSlop
        private var params = WindowManager.LayoutParams()
        private var fromX = 0f; private var fromY = 0f; private var startX = 0; private var startY = 0
        private var dragging = false
        private var held = false
        private val hold = Runnable { held = true; performHapticFeedback(HapticFeedbackConstants.LONG_PRESS); MainActivity.front(context, talk = true) }

        init {
            setImageResource(R.drawable.ic_mark)
            scaleType = ScaleType.FIT_CENTER
            val ring = GradientDrawable().apply { shape = GradientDrawable.OVAL; setColor(Color.argb(235, 14, 19, 24)); setStroke((2 * dp).roundToInt(), Color.argb(255, 127, 209, 199)) }
            background = RippleDrawable(ColorStateList.valueOf(Color.argb(90, 255, 255, 255)), ring, null)
            contentDescription = Words.tr("Back to Dashscape")
            isClickable = true
            setOnClickListener { MainActivity.front(context) }
        }

        private fun screen() = resources.displayMetrics.let { it.widthPixels to it.heightPixels }

        /** Kept as a share of the screen, so it stays in place when the screen turns. */
        fun place(p: WindowManager.LayoutParams) {
            val (w, h) = screen()
            params = p
            p.x = if (prefs.getBoolean("left", false)) 0 else w - size
            p.y = (prefs.getFloat("y", 0.42f) * h).roundToInt().coerceIn(0, (h - size).coerceAtLeast(0))
        }

        private fun move() { runCatching { windows.updateViewLayout(this, params) } }

        override fun onConfigurationChanged(c: Configuration?) { super.onConfigurationChanged(c); place(params); move() }

        @SuppressLint("ClickableViewAccessibility")
        override fun onTouchEvent(e: MotionEvent): Boolean {
            when (e.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    fromX = e.rawX; fromY = e.rawY; startX = params.x; startY = params.y; dragging = false; held = false
                    isPressed = true
                    postDelayed(hold, ViewConfiguration.getLongPressTimeout().toLong())
                }
                MotionEvent.ACTION_MOVE -> {
                    val dx = e.rawX - fromX
                    val dy = e.rawY - fromY
                    if (!dragging && !held && (abs(dx) > slop || abs(dy) > slop)) { dragging = true; isPressed = false; removeCallbacks(hold) }
                    if (dragging) {
                        val (w, h) = screen()
                        params.x = (startX + dx).roundToInt().coerceIn(0, (w - size).coerceAtLeast(0))
                        params.y = (startY + dy).roundToInt().coerceIn(0, (h - size).coerceAtLeast(0))
                        move()
                    }
                }
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                    removeCallbacks(hold)
                    isPressed = false
                    if (dragging) {
                        val (w, h) = screen()
                        // It rests at the edge, where it covers the least.
                        val left = params.x + size / 2 < w / 2
                        prefs.edit { putBoolean("left", left); putFloat("y", params.y / h.toFloat()) }
                        params.x = if (left) 0 else w - size
                        move()
                    } else if (!held && e.actionMasked == MotionEvent.ACTION_UP) performClick()
                }
            }
            return true
        }

        override fun performClick(): Boolean = super.performClick()
    }
}
