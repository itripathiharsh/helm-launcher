package com.helm.launcher.sound

import kotlinx.serialization.Serializable
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.ln
import kotlin.math.min
import kotlin.math.pow

/** What a driver can ask for in plain words. Each one is a gentle hill or dip around [hz], [width] octaves to either side. */
@Serializable
enum class Taste(val title: String, val blurb: String, val hz: Float, val width: Float, val most: Float) {
    Depth("Depth", "The lowest rumble", 42f, 0.55f, 5f),
    Bass("Bass", "Drums and bass guitar", 75f, 0.75f, 5f),
    Punch("Punch", "The kick you feel", 125f, 0.55f, 4f),
    Warmth("Warmth", "Fuller and rounder", 260f, 0.85f, 3f),
    Vocals("Vocals", "Voices step forward", 2000f, 0.9f, 4f),
    Clarity("Clarity", "Detail and air", 8500f, 1.1f, 4f),
    Soft("Softer", "Takes the edge off", 4200f, 1.0f, -4f),
}

/** One sound to choose. [shape] is what it does by itself, in dB at [Tuning.CORNERS]; it says nothing about the car. */
@Serializable
enum class Feel(val title: String, val blurb: String, val shape: List<Float>, val needsSub: Boolean = false) {
    //                                                              31  62  125  250  500   1k   2k   4k   8k  16k
    Natural("Natural", "As it was recorded", listOf(0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f)),
    Bass("Bass DNA", "Strong, tight bass", listOf(3f, 5f, 3.5f, 0f, -1f, 0f, 0.5f, 1f, 1.5f, 1.5f)),
    Deep("Deep Bass", "The lowest notes, for a subwoofer", listOf(6f, 5f, 1.5f, -1f, -1f, 0f, 0f, 0f, 0.5f, 0.5f), needsSub = true),
    Soothing("Soothing", "Soft for long drives", listOf(1f, 1.5f, 1.5f, 1f, 0f, -0.5f, -1.5f, -2.5f, -2.5f, -2f)),
    Vocals("Pure Vocals", "Voices clear in front", listOf(-3f, -2f, -1.5f, -1f, 0.5f, 2f, 3.5f, 2.5f, 0.5f, 0f)),
    Clarity("Crystal Clarity", "Every small detail", listOf(-1f, -0.5f, -1f, -2f, -1f, 0f, 1.5f, 3f, 4f, 3.5f)),
    Concert("Concert Feel", "Big and open", listOf(2.5f, 3f, 1.5f, -0.5f, -1.5f, -1f, 0.5f, 2f, 3f, 2.5f)),
    Warm("Classic Warmth", "Like an old record", listOf(0.5f, 2f, 3f, 3f, 1f, 0f, -0.5f, -1.5f, -2.5f, -3.5f)),
    Power("Power Mode", "Full and energetic", listOf(2f, 4f, 3f, 0.5f, 0f, 0.5f, 2f, 2.5f, 2.5f, 1.5f)),
    Cinema("Cinematic", "Deep, with clear voices", listOf(4f, 3.5f, 1f, -1f, -0.5f, 1f, 2.5f, 1.5f, 1f, 0.5f)),
}

/** What the driver told about the car. Android can't find any of it out. */
@Serializable
data class CarSpeakers(val told: Boolean = false, val count: Int = 4, val sub: Boolean = false, val tweeters: Boolean = false, val amp: Boolean = false, val dsp: Boolean = false)

/** The ready curve: dB for each of [Tuning.HZ], and how far everything is turned down first so that no boost can go over the top. */
class Curve(val gains: FloatArray, val headroom: Float, /** The car's speakers kept it from going as far as asked. */ val held: Boolean) {
    val flat get() = gains.all { abs(it) < 0.05f }
}

/** Turns a wish into a curve. Knows nothing about Android or this unit, so it is the same everywhere and can be tested whole. */
object Tuning {
    val CORNERS = floatArrayOf(31f, 62f, 125f, 250f, 500f, 1000f, 2000f, 4000f, 8000f, 16000f)

    /** The middle of each band, a little under half an octave apart. */
    val HZ = FloatArray(BANDS) { (28.0 * (18000.0 / 28.0).pow(it / (BANDS - 1.0))).toFloat() }

    /** Below this hardly anything but a subwoofer plays. Between here and the bass nothing is added and nothing taken. */
    private const val RUMBLE = 33f

    /** Steps the driver can go to either side. */
    const val STEPS = 5
    private const val BANDS = 24
    private const val CUT = -8f

    fun curve(feel: Feel, taste: Map<Taste, Int>, car: CarSpeakers): Curve {
        var held = false
        val gains = FloatArray(BANDS) { i ->
            val hz = HZ[i]
            var want = at(feel.shape, hz)
            for ((k, v) in taste) want += k.most * v.coerceIn(-STEPS, STEPS) / STEPS * hill(hz, k)
            // A processor outside is already tuned to the car, so this stays a light touch on top of it.
            if (car.dsp) want *= 0.5f
            val top = most(hz, car)
            if (want > top + 0.4f) held = true
            want.coerceIn(CUT, top)
        }
        // Speakers that can't play the lowest notes only waste power on them, and the notes above get dirty.
        if (!deep(car) && gains.withIndex().any { HZ[it.index] in 45f..160f && it.value > 1f }) for (i in gains.indices) if (HZ[i] < RUMBLE) gains[i] = min(gains[i], -4f)
        return Curve(gains, gains.max().coerceAtLeast(0f), held)
    }

    private fun deep(car: CarSpeakers) = car.sub

    /** The most that may be added at [hz] with these speakers. More of them never means more boost by itself. */
    fun most(hz: Float, car: CarSpeakers): Float = when {
        hz < 45f -> if (car.sub) 6f else 0f
        hz < 160f -> if (car.sub) 6f else if (car.count <= 2) 2.5f else if (car.amp) 5f else 4f
        hz < 2500f -> 4f
        else -> if (car.tweeters) 3.5f else 5f
    }

    private fun hill(hz: Float, t: Taste): Float { val far = ln(hz / t.hz) / LN2 / t.width; return exp(-0.5f * far * far) }

    private fun at(shape: List<Float>, hz: Float): Float {
        if (hz <= CORNERS.first()) return shape.first()
        val i = CORNERS.indexOfFirst { it >= hz }
        if (i < 0) return shape.last()
        val part = ln(hz / CORNERS[i - 1]) / ln(CORNERS[i] / CORNERS[i - 1])
        return shape[i - 1] + (shape[i] - shape[i - 1]) * part
    }

    /** One wish, changed. Clarity and Softer pull at the same notes from both ends, so asking for one lets go of the other. */
    fun set(taste: Map<Taste, Int>, what: Taste, to: Int): Map<Taste, Int> {
        val v = to.coerceIn(-STEPS, STEPS)
        val rival = when (what) { Taste.Clarity -> Taste.Soft; Taste.Soft -> Taste.Clarity; else -> null }
        val next = taste + (what to v)
        return (if (rival != null && v > 0 && (taste[rival] ?: 0) > 0) next - rival else next).filterValues { it != 0 }
    }

    private const val LN2 = 0.6931472f
}
