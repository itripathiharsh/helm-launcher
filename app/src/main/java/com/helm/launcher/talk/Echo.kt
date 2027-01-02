package com.helm.launcher.talk

import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

/**
 * Takes the unit's own music out of the microphone. Some head units deliver two channels: the microphone, and a copy of what the speakers
 * play. Asked for one channel, they give both mixed together, and the driver's voice drowns in the copy. From the two apart, the way of the music
 * through the cabin can be learned and subtracted, so mostly the voice is left. Learns all the time, in the frequency domain, in blocks of 16 ms.
 * What speakers and cabin add to the music can't be subtracted like that, so [rest] turns down the tones in which some of it is still heard.
 */
class Echo {
    private val fft = Fft(2 * B)
    private val hr = Array(P) { FloatArray(2 * B) }
    private val hi = Array(P) { FloatArray(2 * B) }
    private val xr = Array(P) { FloatArray(2 * B) }
    private val xi = Array(P) { FloatArray(2 * B) }
    private var head = 0
    private val old = FloatArray(B)
    private val power = FloatArray(2 * B)
    private val yr = FloatArray(2 * B)
    private val yi = FloatArray(2 * B)
    private val gr = FloatArray(2 * B)
    private val mic = FloatArray(B)
    private val ref = FloatArray(B)
    private val ready = FloatArray(B)
    private var filled = 0
    private val window = FloatArray(2 * B) { kotlin.math.sqrt(0.5 - 0.5 * cos(PI * it / B)).toFloat() }
    private val lastRest = FloatArray(B)
    private val lastMusic = FloatArray(B)
    private val tail = FloatArray(B)
    private val leak = FloatArray(B + 1) { 0.05f }
    private val loud = FloatArray(B + 1)
    private val gain = FloatArray(B + 1) { 1f }
    private val er = FloatArray(2 * B)
    private val ei = FloatArray(2 * B)
    private val mr = FloatArray(2 * B)
    private val mi = FloatArray(2 * B)
    private val left = FloatArray(B)
    private val low = arrayOf(Low(), Low())

    /** Everything below the voice is only rumble. */
    private class Low { var x = 0f; var y = 0f; fun of(v: Float): Float { y = 0.96f * (y + v - x); x = v; return y } }

    /** [sound] holds both channels in turns, [n] values in all. [music] is the channel with the copy. What comes out is two blocks late. */
    fun clean(sound: ShortArray, n: Int, music: Int): ShortArray = ShortArray(n / 2) { i ->
        mic[filled] = low[0].of(sound[2 * i + 1 - music].toFloat())
        ref[filled] = low[1].of(sound[2 * i + music].toFloat())
        val out = ready[filled]
        if (++filled == B) { filled = 0; block() }
        out.toInt().coerceIn(-32768, 32767).toShort()
    }

    private fun block() {
        head = (head + P - 1) % P
        val r = xr[head]; val im = xi[head]
        for (i in 0 until B) { r[i] = old[i]; r[B + i] = ref[i]; old[i] = ref[i] }
        im.fill(0f)
        fft.run(r, im, false)
        yr.fill(0f); yi.fill(0f)
        gr.fill(0f)
        for (p in 0 until P) {
            val a = xr[(head + p) % P]; val b = xi[(head + p) % P]; val c = hr[p]; val d = hi[p]
            for (k in 0..B) { yr[k] += a[k] * c[k] - b[k] * d[k]; yi[k] += a[k] * d[k] + b[k] * c[k]; gr[k] += a[k] * a[k] + b[k] * b[k] }
        }
        mirror(yr, yi)
        for (k in 0..B) power[k] = max(0.8f * power[k] + 0.2f * gr[k], gr[k] * 0.2f)
        fft.run(yr, yi, true)
        var ee = 0f; var yy = 0f; var rr = 0f
        for (i in 0 until B) { val y = yr[B + i]; val e = mic[i] - y; left[i] = e; ee += e * e; yy += y * y; rr += ref[i] * ref[i] }
        rest()
        if (rr / B < SILENT) return
        // While the driver speaks there is far more left over than music could explain, and that is no time to learn from it.
        val step = STEP * min(1f, (yy / B + 30f) / (ee / B + 1f))
        for (i in 0 until B) { yr[i] = 0f; yr[B + i] = left[i] }
        yi.fill(0f)
        fft.run(yr, yi, false)
        for (p in 0 until P) {
            val a = xr[(head + p) % P]; val b = xi[(head + p) % P]
            val c = hr[p]; val d = hi[p]
            for (k in 0..B) { val w = step / (power[k] + 1e4f); c[k] += (a[k] * yr[k] + b[k] * yi[k]) * w; d[k] += (a[k] * yi[k] - b[k] * yr[k]) * w }
        }
        // Each part may only reach back its own 16 ms. One part a block is put in order, that is enough and far cheaper.
        turn = (turn + 1) % P
        val c = hr[turn]; val d = hi[turn]
        mirror(c, d)
        fft.run(c, d, true)
        for (i in 0 until B) c[B + i] = 0f
        d.fill(0f)
        fft.run(c, d, false)
    }

    private var turn = 0
    private fun mirror(r: FloatArray, i: FloatArray) { for (k in 1 until B) { r[2 * B - k] = r[k]; i[2 * B - k] = -i[k] } }

    private fun rest() {
        for (i in 0 until B) {
            er[i] = lastRest[i] * window[i]; er[B + i] = left[i] * window[B + i]; lastRest[i] = left[i]
            mr[i] = lastMusic[i] * window[i]; mr[B + i] = yr[B + i] * window[B + i]; lastMusic[i] = yr[B + i]
        }
        ei.fill(0f); mi.fill(0f)
        fft.run(er, ei, false)
        fft.run(mr, mi, false)
        for (k in 0..B) {
            val e = er[k] * er[k] + ei[k] * ei[k]
            val m = mr[k] * mr[k] + mi[k] * mi[k]
            loud[k] = 0.6f * loud[k] + 0.4f * m
            // How much of the music is still there in this tone. It falls fast and rises slowly, so a voice isn't taken for music.
            val q = e / (m + 100f)
            leak[k] = (if (q > leak[k]) min(leak[k] * 1.03f + 1e-4f, q) else leak[k] * 0.9f + 0.1f * q).coerceIn(0.003f, 3f)
            gain[k] = 0.4f * gain[k] + 0.6f * max(1f - 2.5f * leak[k] * loud[k] / (e + 1f), 0.1f)
            er[k] *= gain[k]; ei[k] *= gain[k]
            if (k in 1 until B) { er[2 * B - k] = er[k]; ei[2 * B - k] = -ei[k] }
        }
        fft.run(er, ei, true)
        for (i in 0 until B) { ready[i] = tail[i] + er[i] * window[i]; tail[i] = er[B + i] * window[B + i] }
    }

    companion object {
        private const val B = 256
        private const val P = 6
        private const val STEP = 0.6f
        private const val SILENT = 9f
    }
}

/** Finds out which of two channels is a copy of the music, if any. Two real microphones must never be subtracted from each other. */
class Copy(private var known: Int = NONE) {
    private val louder = IntArray(2)
    private var against = 0

    /** [NONE], or the channel with the copy. [playing]: music is on at this moment. */
    fun find(sound: ShortArray, n: Int, playing: Boolean): Int {
        var a = 0.0; var b = 0.0; var ma = 0.0; var mb = 0.0
        for (i in 0 until n - 1 step 2) { ma += sound[i]; mb += sound[i + 1] }
        val m = n / 2
        ma /= m; mb /= m
        for (i in 0 until n - 1 step 2) { a += (sound[i] - ma).let { it * it }; b += (sound[i + 1] - mb).let { it * it } }
        a = kotlin.math.sqrt(a / m); b = kotlin.math.sqrt(b / m)
        if (playing) {
            if (max(a, b) > LOUD) for (c in 0..1) if (if (c == 0) a > MORE * b else b > MORE * a) louder[c]++ else louder[c] = max(0, louder[c] - 2)
            if (known == NONE && against < DOUBT) for (c in 0..1) if (louder[c] >= SURE) known = c
        } else if (known != NONE && (if (known == 0) a else b) > max(LOUD, 0.6 * (if (known == 0) b else a))) {
            // It hears something although nothing plays, so it is a microphone after all.
            if (++against >= DOUBT) { known = NONE; louder.fill(0) }
        }
        return known
    }

    companion object {
        const val NONE = -1
        private const val LOUD = 40.0
        private const val MORE = 2.5
        private const val SURE = 15
        private const val DOUBT = 30
    }
}

/** A plain Fourier transform for a fixed size, a power of two. */
internal class Fft(private val n: Int) {
    private val bits = Integer.numberOfTrailingZeros(n)
    private val c = FloatArray(n / 2) { cos(2 * PI * it / n).toFloat() }
    private val s = FloatArray(n / 2) { sin(2 * PI * it / n).toFloat() }
    private val turned = IntArray(n) { Integer.reverse(it) ushr (32 - bits) }

    fun run(re: FloatArray, im: FloatArray, back: Boolean) {
        for (i in 0 until n) { val j = turned[i]; if (j > i) { val a = re[i]; re[i] = re[j]; re[j] = a; val b = im[i]; im[i] = im[j]; im[j] = b } }
        var half = 1
        while (half < n) {
            val step = n / (2 * half)
            var from = 0
            while (from < n) {
                for (k in 0 until half) {
                    val w = c[k * step]; val v = if (back) s[k * step] else -s[k * step]
                    val i = from + k; val j = i + half
                    val a = re[j] * w - im[j] * v; val b = re[j] * v + im[j] * w
                    re[j] = re[i] - a; im[j] = im[i] - b; re[i] += a; im[i] += b
                }
                from += 2 * half
            }
            half *= 2
        }
        if (back) { val f = 1f / n; for (i in 0 until n) { re[i] *= f; im[i] *= f } }
    }
}
