package com.helm.launcher.talk

import android.annotation.SuppressLint
import android.content.Context
import android.os.Build
import android.os.Process
import android.util.Log
import com.helm.launcher.BuildConfig
import com.helm.launcher.system.Fetch
import com.helm.launcher.system.OneAtATime
import com.helm.launcher.system.Trouble
import androidx.core.content.edit
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope

import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

import org.tukaani.xz.XZInputStream
import java.io.File
import java.util.zip.ZipInputStream

/** One download: what it is called, and exactly what it must be. */
class Pack(val file: String, val bytes: Long, val unpacked: Long, val sha256: String)

/** Where the "Hey Dashscape" extra stands. [part] runs from 0 to 1 while it downloads. */
data class Extra(val ready: Boolean = false, val part: Float? = null, val trouble: String? = null, val megabytes: Int = 10) {
    val busy get() = part != null
}

/**
 * What "Hey Dashscape" needs to hear its name: an engine and a model, far larger than the rest of Dashscape together. Only drivers
 * who want it download it, once. It holds program code, so a file is only used when it is exactly the one this Dashscape was built for.
 */
class WakePack(context: Context, scope: CoroutineScope, private val from: String = BuildConfig.VOICE_FROM, private val pack: Pack? = if (BuildConfig.PLAY) null else forThisUnit()) {
    private val home = File(context.noBackupFilesDir, "voice")
    private val folder = File(home, "pack-$NUMBER")
    private val prefs = context.getSharedPreferences("wake", Context.MODE_PRIVATE)
    private val size = ((pack?.bytes ?: 0) / 1_000_000f + 0.5f).toInt()
    private val _state = MutableStateFlow(Extra(!BuildConfig.PLAY && folder.isDirectory, megabytes = size))
    val state: StateFlow<Extra> = _state.asStateFlow()
    private val downloads = OneAtATime(scope, _state)

    /** False on a unit the engine isn't made for. */
    val fits get() = pack != null
    /** The driver asked for it, so it goes on by itself once it is here. */
    @Volatile var wanted = false
    /** The microphone was used: the moment "Hey Dashscape" starts to make sense. */
    @Volatile var talked = false

    fun offerOnce(): Boolean {
        if (!talked || !fits || _state.value.ready || _state.value.busy || prefs.getBoolean("offered", false)) return false
        seen()
        return true
    }

    /** Its popup has been on the screen, whoever asked for it. */
    fun seen() = prefs.edit { putBoolean("offered", true) }

    fun get() {
        if (BuildConfig.PLAY) return
        val p = pack ?: return
        if (_state.value.ready) return
        wanted = true
        downloads.start(Extra(part = 0f, megabytes = size)) { tell ->
            try {
                // Stop may have come just after it was in place.
                if (!folder.isDirectory) { fetch(p) { tell(Extra(part = it, megabytes = size)) }; unpack(p) }
                Extra(ready = true, megabytes = size)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Trouble) {
                Extra(trouble = e.text, megabytes = size)
            } catch (e: Exception) {
                Log.i("Dashscape", "Voice download: ${e.javaClass.simpleName}")
                Extra(trouble = "The download stopped. Check your internet connection and try again: it carries on from here.", megabytes = size)
            }
        }
    }

    fun stop() {
        wanted = false
        if (!_state.value.ready) downloads.stop(Extra(megabytes = size))
    }

    private suspend fun fetch(p: Pack, tell: (Float) -> Unit) {
        home.mkdirs()
        // Whatever an older or broken-off download left behind.
        home.listFiles()?.forEach { if (it.name != p.file && it != folder) it.deleteRecursively() }
        val f = File(home, p.file)
        if (home.usableSpace < p.bytes - f.length() + p.unpacked + SPARE) throw Trouble("This unit needs more free space for it, about 60 MB")
        Fetch.into(f, from + p.file, p.bytes, tell)
        currentCoroutineContext().ensureActive()
        tell(1f)
        if (Fetch.sum(f) != p.sha256) { f.delete(); throw Trouble("The file didn't arrive in one piece. Try again.") }
    }

    /** Appears under its real name only when everything is in place, so a power cut can't leave half of it behind. */
    private suspend fun unpack(p: Pack) {
        val new = File(home, "new").apply { deleteRecursively(); mkdirs() }
        val f = File(home, p.file)
        var files = 0
        ZipInputStream(XZInputStream(f.inputStream().buffered(64 * 1024), 32 * 1024)).use { z ->
            while (true) {
                val e = z.nextEntry ?: break
                if (e.name !in FILES) continue
                currentCoroutineContext().ensureActive()
                File(new, e.name).outputStream().use { out -> z.copyTo(out, 64 * 1024); out.fd.sync() }
                files++
            }
        }
        if (files != FILES.size) throw Trouble("The file didn't arrive in one piece. Try again.")
        // Android wants program code that nobody can change any more.
        File(new, ENGINE).setReadOnly()
        folder.deleteRecursively()
        if (!new.renameTo(folder)) throw Trouble("This unit needs more free space for it, about 60 MB")
        f.delete()
    }

    /** The files, with the engine loaded. Throws when it isn't there or can't run. */
    @SuppressLint("UnsafeDynamicallyLoadedCode")
    fun open(): File {
        // Google Play allows no program code that came from somewhere else.
        if (BuildConfig.PLAY) error("Not downloaded")
        check(_state.value.ready) { "Not downloaded" }
        synchronized(LOCK) { if (!loaded) { System.load(File(folder, ENGINE).path); loaded = true } }
        return folder
    }


    companion object {
        private const val NUMBER = 1
        private const val ENGINE = "libsherpa-onnx-jni.so"
        private const val SPARE = 15_000_000L
        private val FILES = setOf(ENGINE, "encoder.onnx", "decoder.onnx", "joiner.onnx", "tokens.txt", "keywords.txt")
        private val LOCK = Any()
        private var loaded = false

        /** Written by voice/pack.sh. */
        val PACKS = mapOf(
            "arm64-v8a" to Pack("hey-helm-1-arm64-v8a.zip.xz", 10_120_432, 31_772_046, "57714d70c1433adf0c0553ae8ba5ecd35059dc06c6ac3ace304404d80382728d"),
            "armeabi-v7a" to Pack("hey-helm-1-armeabi-v7a.zip.xz", 10_239_884, 23_306_390, "b1c2064358461590585e6381ebce9a3f6df0897c2bcf64cf113faf6fc62019cb"),
        )

        /** Some units have a 64-bit chip and still run apps as 32-bit. The engine has to match the app, not the chip. */
        fun forThisUnit(): Pack? = (if (Process.is64Bit()) Build.SUPPORTED_64_BIT_ABIS else Build.SUPPORTED_32_BIT_ABIS).firstNotNullOfOrNull { PACKS[it] }
    }
}
