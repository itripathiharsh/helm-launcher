package com.helm.launcher.system

import android.os.Build
import android.os.Handler
import android.os.Looper
import android.util.Log
import android.view.FrameMetrics
import android.view.Window
import com.helm.launcher.data.Motion
import kotlinx.coroutines.delay

/** How fast Dashscape draws here. [ms] is the work in a usual picture, [worst] in one of the slowest (nineteen in twenty are quicker). */
data class Pace(val fps: Int, val ms: Int, val worst: Int, val pictures: Int) {
    /** Too much work for a picture to keep up with a moving map. */
    val slow: Boolean get() = pictures >= 15 && ms > 45

    companion object {
        fun of(work: List<Long>, nanos: Long): Pace {
            if (work.isEmpty() || nanos <= 0) return Pace(0, 0, 0, 0)
            val s = work.sorted()
            fun at(part: Double) = Math.round(s[((s.size - 1) * part).toInt()] / 1_000_000.0).toInt()
            return Pace(Math.round(work.size * 1e9 / nanos).toInt(), at(0.5), at(0.95), work.size)
        }
    }
}

/** What the speed check found: the theme as it is, and the same with animations off. */
data class SpeedResult(val full: Pace, val off: Pace) {
    val best: Motion get() = when {
        full.fps >= 27 -> Motion.Full
        full.fps >= 18 -> Motion.Less
        else -> Motion.Off
    }
}

/** Android itself counts the pictures of Dashscape's window, and tells how long each one took. */
class Frames(private val window: Window) {
    private val parts = intArrayOf(
        FrameMetrics.INPUT_HANDLING_DURATION, FrameMetrics.ANIMATION_DURATION, FrameMetrics.LAYOUT_MEASURE_DURATION, FrameMetrics.DRAW_DURATION,
        FrameMetrics.SYNC_DURATION, FrameMetrics.COMMAND_ISSUE_DURATION, FrameMetrics.SWAP_BUFFERS_DURATION,
    )

    /** Watches for [ms] milliseconds. Call it on the main thread. */
    suspend fun measure(ms: Long): Pace {
        val work = ArrayList<Long>()
        val listener = Window.OnFrameMetricsAvailableListener { _, m, _ -> work += parts.sumOf { m.getMetric(it).coerceAtLeast(0) } }
        val from = System.nanoTime()
        // Some head units ship a cut-down Android; a speed check is never worth a crash.
        if (runCatching { window.addOnFrameMetricsAvailableListener(listener, Handler(Looper.getMainLooper())) }.isFailure) return Pace.of(emptyList(), 0)
        try { delay(ms) } finally { runCatching { window.removeOnFrameMetricsAvailableListener(listener) } }
        return Pace.of(work, System.nanoTime() - from).also { Log.i("HelmSpeed", "$it") }
    }

    companion object {
        /** Says which unit it was, for a photo of the result. */
        fun unit(gb: Double, w: Int, h: Int) = "${Build.MANUFACTURER} ${Build.MODEL}, Android ${Build.VERSION.RELEASE}, ${Runtime.getRuntime().availableProcessors()} CPU, ${"%.1f".format(java.util.Locale.US, gb)} GB, $w x $h"
    }
}
