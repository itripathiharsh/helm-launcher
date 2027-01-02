package com.helm.launcher.sound

import android.media.audiofx.AudioEffect
import android.media.audiofx.DynamicsProcessing
import android.media.audiofx.Equalizer
import android.os.Build
import androidx.annotation.RequiresApi
import kotlin.math.abs
import kotlin.math.ln

/** The only door to the hardware. A new kind of unit is one more of these; nothing else has to know. */
interface SoundBox {
    /** Bands it really has. */
    val bands: Int
    /** Something stands behind the curve that catches peaks. */
    val limiter: Boolean

    /** Hands the values over. [headroom] is taken off everything. Throws when Android refuses. */
    fun put(gains: FloatArray, headroom: Float)

    /** Reads back from Android whether this is truly in place, and doesn't trust what was sent. */
    fun holds(gains: FloatArray, headroom: Float): Boolean

    /** False when another app has taken the equalizer. */
    val mine: Boolean
    fun on(on: Boolean): Boolean
    fun close()
}

/** Which one this unit can run. Nothing is known for sure before it is tried, because makers may switch effects off. */
object SoundBoxes {
    /** Every app's sound together. */
    const val EVERYTHING = 0
    private const val POLITE = 0

    fun open(): SoundBox? {
        if (Build.VERSION.SDK_INT >= 28) runCatching { return Dynamics() }
        return runCatching { Bands() }.getOrNull()
    }

    /**
     * How much sound Android looks at together, in milliseconds. It works in steps of 23 Hz with 40 ms, but of 47 with 20 and of 94
     * with 10: then the setting for the rumble took the real bass with it, 5.4 dB at 60 Hz, measured in the car.
     */
    private const val SLICE = 40f
    internal const val STEP = 48000f / 2048

    /** Where each band has to end so that every step of Android's gets the setting of the band closest to it. */
    internal fun edges(): FloatArray {
        val last = IntArray(Tuning.HZ.size) { -1 }
        for (k in 1..1024) last[near(k * STEP)] = k
        var before = 0
        return FloatArray(last.size) { i -> before = maxOf(before, last[i]); if (i == last.size - 1) 20000f else (before + 0.3f + i * 0.001f) * STEP }
    }

    /** Android 9 and newer: fine bands, and a limiter behind them. */
    @RequiresApi(28)
    class Dynamics : SoundBox {
        private val edges = edges()
        private val fx = DynamicsProcessing(POLITE, EVERYTHING, DynamicsProcessing.Config.Builder(
            DynamicsProcessing.VARIANT_FAVOR_FREQUENCY_RESOLUTION, 2, true, Tuning.HZ.size, false, 0, false, 0, true,
        ).setPreferredFrameDuration(SLICE).setPreEqAllChannelsTo(DynamicsProcessing.Eq(true, true, Tuning.HZ.size).also { e -> edges.forEachIndexed { i, hz -> e.setBand(i, DynamicsProcessing.EqBand(true, hz, 0f)) } })
            .setLimiterAllChannelsTo(DynamicsProcessing.Limiter(true, true, 0, 1f, 60f, 10f, -1f, 0f)).build())
        private val sent = FloatArray(Tuning.HZ.size)
        private var down = 0f

        override val bands get() = Tuning.HZ.size
        override val limiter get() = runCatching { fx.getLimiterByChannelIndex(0).let { it.isEnabled && it.ratio > 1f } }.getOrDefault(false)
        override val mine get() = fx.hasControl()

        override fun put(gains: FloatArray, headroom: Float) {
            // Down first and up last, so that nothing is ever louder on the way than at either end.
            if (headroom > down) { fx.setInputGainAllChannelsTo(-headroom); down = headroom }
            gains.forEachIndexed { i, g -> if (abs(g - sent[i]) > 0.01f) { fx.setPreEqBandAllChannelsTo(i, DynamicsProcessing.EqBand(true, edges[i], g)); sent[i] = g } }
            if (headroom < down) { fx.setInputGainAllChannelsTo(-headroom); down = headroom }
        }

        override fun holds(gains: FloatArray, headroom: Float) = fx.enabled && abs(fx.getInputGainByChannelIndex(0) + headroom) < 0.1f &&
            listOf(0, gains.size / 4, gains.size / 2, gains.size - 1, gains.indices.maxBy { abs(gains[it]) }).all { abs(fx.getPreEqBandByChannelIndex(0, it).gain - gains[it]) < 0.1f }

        override fun on(on: Boolean) = fx.setEnabled(on) == AudioEffect.SUCCESS && fx.enabled == on
        override fun close() { runCatching { fx.setEnabled(false) }; fx.release() }
    }

    /** Older units: the few bands their equalizer has. It can't turn everything down, so every band goes lower instead. */
    class Bands : SoundBox {
        private val fx = Equalizer(POLITE, EVERYTHING)
        private val low = fx.bandLevelRange[0]
        private val high = fx.bandLevelRange[1]
        private val mid = FloatArray(fx.numberOfBands.toInt()) { fx.getCenterFreq(it.toShort()) / 1000f }

        override val bands get() = mid.size
        override val limiter get() = false
        override val mine get() = fx.hasControl()

        private fun level(i: Int, gains: FloatArray, headroom: Float) = ((gains[near(mid[i])] - headroom) * 100).toInt().coerceIn(low.toInt(), high.toInt()).toShort()
        override fun put(gains: FloatArray, headroom: Float) = mid.indices.forEach { fx.setBandLevel(it.toShort(), level(it, gains, headroom)) }
        // Some equalizers round to whole steps.
        override fun holds(gains: FloatArray, headroom: Float) = fx.enabled && mid.indices.all { abs(fx.getBandLevel(it.toShort()) - level(it, gains, headroom)) <= 100 }
        override fun on(on: Boolean) = fx.setEnabled(on) == AudioEffect.SUCCESS && fx.enabled == on
        override fun close() { runCatching { fx.setEnabled(false) }; fx.release() }
    }

    /** The curve's band that is closest to [hz]. */
    fun near(hz: Float) = Tuning.HZ.indices.minBy { abs(ln(Tuning.HZ[it] / hz)) }
}
