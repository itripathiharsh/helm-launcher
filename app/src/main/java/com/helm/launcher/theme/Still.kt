package com.helm.launcher.theme

import android.graphics.Bitmap
import android.os.Build
import android.util.LruCache
import androidx.compose.ui.draw.CacheDrawScope
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.nativeCanvas
import kotlin.math.ceil

private data class StillKey(val what: String, val theme: HelmTheme, val w: Int, val h: Int, val density: Float)

/** Pictures as large as the screen, held by the graphics chip itself, so showing one again copies nothing. */
private val onChip = object : LruCache<StillKey, ImageBitmap>(16 shl 20) {
    override fun sizeOf(key: StillKey, value: ImageBitmap) = value.width * value.height * 4
}

/** Only the main thread draws, so there is nothing to lock. */
private val stills = object : LruCache<StillKey, ImageBitmap>((Runtime.getRuntime().maxMemory() / 16).coerceIn(4L shl 20, 16L shl 20).toInt()) {
    override fun sizeOf(key: StillKey, value: ImageBitmap) = value.width * value.height * 4
}

/**
 * Paints the part of a drawing that never moves once, by the processor, and shows it as a picture from then on. Shapes with many
 * curves, such as the cars, are what weak graphics chips are worst at: one car on a dusk road could hold the screen for seconds.
 * [room] is how far, in pixels, the drawing may reach past its edges. [large] is for a picture that fills the screen or most of it.
 */
internal fun CacheDrawScope.still(what: String, theme: HelmTheme, room: Float, large: Boolean = false, paint: DrawScope.() -> Unit): DrawScope.() -> Unit {
    val r = ceil(room).toInt()
    val w = ceil(size.width).toInt(); val h = ceil(size.height).toInt()
    if (w <= 0 || h <= 0) return {}
    val key = StillKey(what, theme, w, h, density)
    fun picture() = stills.get(key) ?: ImageBitmap(w + 2 * r, h + 2 * r).also {
        CanvasDrawScope().draw(this, layoutDirection, Canvas(it).apply { translate(r.toFloat(), r.toFloat()) }, size, paint)
        stills.put(key, it)
    }
    val at = Offset(-r.toFloat(), -r.toFloat())
    if (large && Build.VERSION.SDK_INT >= 26) {
        val chip = onChip.get(key) ?: runCatching { picture().asAndroidBitmap().copy(Bitmap.Config.HARDWARE, false)?.asImageBitmap() }.getOrNull()?.also { onChip.put(key, it); stills.remove(key) }
        // A preview painted into a bitmap can't take a picture from the chip.
        if (chip != null) return { drawImage(if (drawContext.canvas.nativeCanvas.isHardwareAccelerated) chip else picture(), at) }
    }
    val kept = picture()
    return { drawImage(kept, at) }
}
