package com.helm.launcher.talk

import kotlin.math.abs
import kotlin.math.min
import kotlin.math.sqrt

private fun loud(s: ShortArray, n: Int): Float { var sum = 0.0; for (i in 0 until n) sum += s[i].toDouble() * s[i]; return (sqrt(sum / n.coerceAtLeast(1)) / 32768).toFloat() }

/**
 * Brings the driver's voice to the loudness the engine was made for. Some head units give the microphone almost no level: on one, a normal
 * voice came in 55 dB below full, and the engine heard next to nothing. A unit with a good level is left nearly as it is.
 * Takes about a tenth of a second of sound at a time.
 */
class Loudness {
    /** The loudest voice of the last minutes. It starts low, so the first word on a quiet unit is heard too. */
    private var voice = 0.0015f
    private var noise = 1f

    fun even(s: ShortArray, n: Int): FloatArray {
        val now = loud(s, n)
        noise = if (now < noise) now else min(now, noise * 1.02f + 1e-6f)
        voice = if (now > voice) now else voice * 0.9995f
        var peak = 1
        for (i in 0 until n) peak = maxOf(peak, abs(s[i].toInt()))
        // Noise stays noise: it isn't lifted to where it could be taken for a voice.
        val lift = min(min(VOICE / voice, NOISE / noise.coerceAtLeast(1e-6f)), MOST).coerceAtLeast(1f)
        val safe = min(lift, 0.95f * 32768 / peak).coerceAtLeast(1f)
        return FloatArray(n) { s[it] / 32768f * safe }
    }

    companion object {
        const val VOICE = 0.09f
        private const val NOISE = 0.012f
        private const val MOST = 120f
    }
}

/**
 * Lets sound through to the engine only while there is something to hear. The engine takes nearly half a processor core on a head unit, and
 * most of the time the car is just quiet or hums along evenly. The moment before is kept, so the first sound of a call is never missing.
 */
class Gate {
    private val before = ArrayDeque<FloatArray>()
    private var floor = 1f
    private var left = 0
    private var top = 0f
    /** What is usual there. An engine or a fan goes up and down a little around it. */
    private var bed = 0f
    private var seen = 0
    private var fed = 0
    /** True once, right after the last sound: what comes next has nothing to do with it. */
    var shut = false
        private set

    /** What the engine should hear now: nothing, this bit, or this bit and the moment before it. */
    @JvmOverloads fun pass(s: ShortArray, n: Int, sound: FloatArray, music: Boolean = false): List<FloatArray> {
        val now = loud(s, n)
        floor = if (now < floor) now else min(now, floor * 1.02f + 1e-6f)
        val was = left > 0
        top = maxOf(now, top * 0.997f)
        // What is left of the music jumps about more than a road does, but stays far below the driver.
        if (now > if (music) maxOf(floor * 5, FAINT * 3, top * 0.15f) else maxOf(floor * 2.2f, bed * 1.6f, FAINT)) left = STAY else if (was) left--
        bed += (min(now, bed * 2 + FAINT) - bed) * 0.03f
        seen++
        if (left > 0) fed++
        shut = was && left == 0
        if (left > 0 || shut) { val all = before.toList() + listOf(sound); before.clear(); return all }
        before.addLast(sound)
        while (before.size > BEFORE) before.removeFirst()
        return emptyList()
    }

    /** Once a minute: how much of it the engine had to listen to, in percent. */
    fun share(): Int? = if (seen < 600) null else (fed * 100 / seen).also { seen = 0; fed = 0 }

    private companion object {
        const val FAINT = 0.00015f
        const val BEFORE = 6
        const val STAY = 13
    }
}

/** Cuts one short call, "Hey Nexon", out of the sound while a name is being learned. Longer talk is passed over. */
class Takes {
    private val kept = ArrayDeque<ShortArray>()
    private var noise = 1f
    /** What is usually there: road, fan, or what is left of the music. */
    private var bed = 0f
    private var first = -1
    private var last = -1

    /** The loudest of the last half minute. Over music, only what comes near it is the driver. */
    private var top = 0f

    /** The call with a little quiet around it, once it is over. */
    @JvmOverloads fun hear(s: ShortArray, n: Int, music: Boolean = false): ShortArray? {
        val now = loud(s, n)
        noise = if (now < noise) now else min(now, noise * 1.02f + 1e-6f)
        kept.addLast(s.copyOf(n))
        top = maxOf(now, top * 0.997f)
        bed += (min(now, bed * 2 + FAINT) - bed) * 0.03f
        if (now > maxOf(noise * 4, bed * 2.5f, FAINT, if (music) top * 0.12f else 0f)) { if (first < 0) first = kept.lastIndex; last = kept.lastIndex }
        if (first < 0) { while (kept.size > BEFORE) kept.removeFirst(); return null }
        if (kept.lastIndex - last < if (music) SOON else AFTER) return null
        // Music leaves little bits around a call. Only its end counts then.
        if (music && last - first >= LONGEST) { first = last - LONGEST + 3; while (first > 2) { kept.removeFirst(); first--; last-- } }
        val call = if (last - first + 1 in (if (music) BRIEF else SHORTEST)..LONGEST) kept.flatMap { it.asList() }.toShortArray() else null
        kept.clear(); first = -1; last = -1
        return call
    }

    companion object {
        private const val FAINT = 0.0003f
        private const val BEFORE = 4
        private const val AFTER = 7
        private const val SOON = 4
        private const val SHORTEST = 4
        private const val BRIEF = 3
        private const val LONGEST = 22

        /** The loud part of a call, so every try of it can be brought to the same level. */
        fun level(call: ShortArray): Float = call.asList().chunked(1600).map { c -> loud(c.toShortArray(), c.size) }.sortedDescending().let { it[min(2, it.lastIndex)] }.coerceAtLeast(1e-5f)
    }
}
