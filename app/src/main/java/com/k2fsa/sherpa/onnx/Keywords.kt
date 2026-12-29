// The part of sherpa-onnx 2.0.4's Android interface that Helm uses (https://github.com/k2-fsa/sherpa-onnx, Apache License 2.0).
// Changed for Helm: only the keyword spotter is left, and the engine is loaded by WakePack from Helm's own folder instead of
// from the app. The engine finds these classes, fields and functions by name, so none of them can be renamed.
@file:Suppress("unused")

package com.k2fsa.sherpa.onnx

import android.content.res.AssetManager

class FeatureConfig(var sampleRate: Int = 16000, var featureDim: Int = 80, var dither: Float = 0f)
class QnnConfig(var backendLib: String = "", var contextBinary: String = "", var systemLib: String = "", var htpPerfMode: Boolean = false)
class OnlineTransducerModelConfig(var encoder: String = "", var decoder: String = "", var joiner: String = "", var qnnConfig: QnnConfig = QnnConfig())
class OnlineParaformerModelConfig(var encoder: String = "", var decoder: String = "")
class OnlineZipformer2CtcModelConfig(var model: String = "")
class OnlineNeMoCtcModelConfig(var model: String = "")
class OnlineToneCtcModelConfig(var model: String = "")
class KaldiModelConfig(var modelDir: String = "")

class OnlineModelConfig(
    var transducer: OnlineTransducerModelConfig = OnlineTransducerModelConfig(),
    var paraformer: OnlineParaformerModelConfig = OnlineParaformerModelConfig(),
    var zipformer2Ctc: OnlineZipformer2CtcModelConfig = OnlineZipformer2CtcModelConfig(),
    var neMoCtc: OnlineNeMoCtcModelConfig = OnlineNeMoCtcModelConfig(),
    var toneCtc: OnlineToneCtcModelConfig = OnlineToneCtcModelConfig(),
    var kaldi: KaldiModelConfig = KaldiModelConfig(),
    var tokens: String = "", var numThreads: Int = 1, var debug: Boolean = false, var provider: String = "cpu",
    var modelType: String = "", var modelingUnit: String = "", var bpeVocab: String = "",
)

class KeywordSpotterConfig(
    var featConfig: FeatureConfig = FeatureConfig(), var modelConfig: OnlineModelConfig = OnlineModelConfig(), var maxActivePaths: Int = 4,
    var keywordsFile: String = "keywords.txt", var keywordsScore: Float = 1.5f, var keywordsThreshold: Float = 0.25f, var numTrailingBlanks: Int = 2,
)

class KeywordSpotterResult(val keyword: String, val tokens: Array<String>, val timestamps: FloatArray)

class OnlineStream(var ptr: Long = 0) {
    fun acceptWaveform(samples: FloatArray, sampleRate: Int) = acceptWaveform(ptr, samples, sampleRate)
    fun release() { if (ptr != 0L) { delete(ptr); ptr = 0 } }
    protected fun finalize() = release()

    private external fun acceptWaveform(ptr: Long, samples: FloatArray, sampleRate: Int)
    private external fun inputFinished(ptr: Long)
    private external fun delete(ptr: Long)
}

class KeywordSpotter(val config: KeywordSpotterConfig) {
    private var ptr: Long = newFromFile(config).also { check(it != 0L) { "The engine refused its model" } }

    /** The engine answers 0 when it cannot read the words, and would stop the whole app if that were used. */
    fun createStream(keywords: String = "") = OnlineStream(createStream(ptr, keywords).also { check(it != 0L) { "The engine refused its words" } })
    fun decode(s: OnlineStream) = decode(ptr, s.ptr)
    fun reset(s: OnlineStream) = reset(ptr, s.ptr)
    fun isReady(s: OnlineStream) = isReady(ptr, s.ptr)
    fun getResult(s: OnlineStream) = getResult(ptr, s.ptr)
    fun release() { if (ptr != 0L) { delete(ptr); ptr = 0 } }
    protected fun finalize() = release()

    private external fun delete(ptr: Long)
    private external fun newFromAsset(assetManager: AssetManager, config: KeywordSpotterConfig): Long
    private external fun newFromFile(config: KeywordSpotterConfig): Long
    private external fun createStream(ptr: Long, keywords: String): Long
    private external fun isReady(ptr: Long, streamPtr: Long): Boolean
    private external fun decode(ptr: Long, streamPtr: Long)
    private external fun reset(ptr: Long, streamPtr: Long)
    private external fun getResult(ptr: Long, streamPtr: Long): KeywordSpotterResult
}
