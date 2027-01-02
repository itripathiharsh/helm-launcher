package com.helm.launcher.ui

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.PixelFormat
import android.media.MediaPlayer
import android.os.Handler
import android.os.Looper
import android.os.Process
import android.util.Log
import android.view.SurfaceHolder
import android.view.SurfaceView
import androidx.annotation.RequiresApi
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import com.helm.launcher.system.Welcome
import kotlinx.coroutines.runBlocking
import kotlin.concurrent.thread
import kotlin.math.max
import kotlin.math.min

/**
 * The opening on a surface and a thread of its own. When the key is turned a unit starts everything at once, and the cockpit's own thread stands
 * still for up to a second at a time. In here nothing of that is seen.
 */
@RequiresApi(26)
@SuppressLint("ViewConstructor")
internal class WelcomeStage(context: Context, private val welcome: Welcome, private val stage: (Size) -> Stage, private val tell: (Cue) -> Unit) : SurfaceView(context), SurfaceHolder.Callback {
    /** What the cockpit below has to do: draw itself once out of sight, rest, draw itself for good, and take over. */
    enum class Cue { WARM, REST, BACK, OVER }

    @Volatile var skip = false
    /** The cockpit has done what the last cue asked for. */
    @Volatile var done = false
    @Volatile private var alive = false
    private var worker: Thread? = null
    val running get() = worker != null
    private val main = Handler(Looper.getMainLooper())

    init { setZOrderOnTop(true); holder.setFormat(PixelFormat.TRANSLUCENT); holder.addCallback(this) }

    override fun surfaceCreated(h: SurfaceHolder) {}
    override fun surfaceChanged(h: SurfaceHolder, format: Int, w: Int, height: Int) {
        if (worker != null || w <= 0 || height <= 0) return
        alive = true
        worker = thread(name = "welcome") { Process.setThreadPriority(Process.THREAD_PRIORITY_URGENT_DISPLAY); run(Size(w.toFloat(), height.toFloat())) }
    }
    override fun surfaceDestroyed(h: SurfaceHolder) { alive = false; runCatching { worker?.join(500) } }

    private fun cue(c: Cue) { done = false; main.post { if (alive || c == Cue.OVER) tell(c) } }

    private fun run(size: Size) {
        var player: MediaPlayer? = null
        try {
            val s = stage(size)
            val scope = CanvasDrawScope()
            val density = Density(resources.displayMetrics.density)
            fun show(t: Float, wait: Float): Boolean {
                val c = holder.surface.takeIf { it.isValid }?.lockHardwareCanvas() ?: return false
                try { scope.draw(density, LayoutDirection.Ltr, Canvas(c), size) { with(s) { draw(t, wait, true) } } } finally { holder.surface.unlockCanvasAndPost(c) }
                return true
            }
            if (!show(0f, 0f)) return
            cue(Cue.WARM)
            val began = System.nanoTime()
            fun since() = (System.nanoTime() - began) / 1e9f
            player = runBlocking { welcome.take() }
            var t = 0f
            var wait = 0f
            var last = System.nanoTime()
            var stepped = 0
            var playing = false
            // For the record: whether it ran smoothly.
            var frames = 0; var worst = 0f; var slow = 0; var held = 0f; val where = StringBuilder()
            while (alive && t < Beat.END) {
                val now = System.nanoTime()
                val gone = (now - last) / 1e9f
                last = now
                if (t > 0f && playing) { frames++; worst = max(worst, gone); if (gone > 0.05f) { slow++; if (slow <= 12) where.append(" %.1f:%d".format(java.util.Locale.US, t, (gone * 1000).toInt())) } }
                if (stepped == 0 && (done || since() > 2f)) { stepped = 1; cue(Cue.REST) }
                var next = t + min(gone, 0.1f)
                if (skip && next < Beat.OPEN) next = Beat.OPEN
                if (!playing && !skip) {
                    // The horizon is there, and a light runs along it, until the unit lets the music out.
                    if (stepped > 0 && (player == null || welcome.heard())) { playing = true; held = since(); next = WAIT; runCatching { player?.start() }; welcome.started() }
                    else { next = min(next, WAIT); wait += gone }
                } else if (player != null && next < 1f) {
                    // The light glides on while the first note is on its way.
                    wait += gone
                    val heard = runCatching { player.currentPosition / 1000f }.getOrDefault(0f)
                    next = if (heard < next - 0.06f) max(t, min(next, WAIT)) else next + ((heard - next) * 0.2f).coerceIn(-0.012f, 0.05f)
                }
                if (stepped < 2 && next > BACK) { stepped = 2; cue(Cue.BACK) }
                // The cockpit has to be there before anyone looks through the opening.
                if (stepped == 2 && !done && next > Beat.OPEN && wait < 90f) { next = Beat.OPEN; wait = max(wait, 80f) + gone; if (wait > 81.2f) wait = 99f }
                if (skip) (1f - ((next - Beat.OPEN) / (Beat.END - Beat.OPEN)).coerceIn(0f, 1f)).let { v -> runCatching { player?.setVolume(v, v) } }
                t = max(t, next)
                if (!show(t, wait)) break
            }
            Log.i("Dashscape", "Opening: waited %.1f s, %d frames, %d slow, worst %d ms".format(java.util.Locale.US, held, frames, slow, (worst * 1000).toInt()) + where)
        } catch (e: Exception) {
            Log.w("Dashscape", "Opening stopped", e)
        } finally {
            runCatching { player?.release() }
            if (alive) cue(Cue.OVER)
        }
    }

    private companion object { const val BACK = Beat.OPEN - 0.7f }
}
