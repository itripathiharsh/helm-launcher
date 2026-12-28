package com.helm.launcher.theme

import android.util.LruCache
import androidx.compose.ui.draw.CacheDrawScope
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.graphics.drawscope.DrawScope
import kotlin.math.ceil

private data class StillKey(val what: String, val theme: HelmTheme, val w: Int, val h: Int, val density: Float)

/** Only the main thread draws, so there is nothing to lock. */
private val stills = object : LruCache<StillKey, ImageBitmap>((Runtime.getRuntime().maxMemory() / 16).coerceIn(4L shl 20, 16L shl 20).toInt()) {
    override fun sizeOf(key: StillKey, value: ImageBitmap) = value.width * value.height * 4
}

/**
 * Paints the part of a drawing that never moves once, by the processor, and shows it as a picture from then on. Shapes with many
 * curves, such as the cars, are what weak graphics chips are worst at: one car on a dusk road could hold the screen for seconds.
 * [room] is how far, in pixels, the drawing may reach past its edges.
 */
internal fun CacheDrawScope.still(what: String, theme: HelmTheme, room: Float, paint: DrawScope.() -> Unit): DrawScope.() -> Unit {
    val r = ceil(room).toInt()
    val w = ceil(size.width).toInt(); val h = ceil(size.height).toInt()
    if (w <= 0 || h <= 0) return {}
    val key = StillKey(what, theme, w, h, density)
    val picture = stills.get(key) ?: ImageBitmap(w + 2 * r, h + 2 * r).also {
        CanvasDrawScope().draw(this, layoutDirection, Canvas(it).apply { translate(r.toFloat(), r.toFloat()) }, size, paint)
        stills.put(key, it)
    }
    return { drawImage(picture, Offset(-r.toFloat(), -r.toFloat())) }
}
