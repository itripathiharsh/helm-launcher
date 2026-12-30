package com.helm.launcher.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.drag
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.helm.launcher.data.Words
import com.helm.launcher.theme.LocalHelm
import com.helm.launcher.theme.readableOn

/** Red to red, once around. */
internal val rainbow = List(7) { Color.hsv(it * 60f % 360f, 1f, 1f) }

/** Hue 0 to 360, then strength and brightness from 0 to 1. */
internal fun hsvOf(c: Color): FloatArray = FloatArray(3).also { android.graphics.Color.colorToHSV(c.toArgb(), it) }

/**
 * Any colour there is: the line picks which, the field how strong and how bright. The theme only changes when the finger
 * lifts, because repainting everything at every step is too much for a slow unit. [shown] is what the theme makes of a pick.
 */
@Composable
internal fun ColourPicker(start: Color, shown: (Color) -> Color, onPick: (Color) -> Unit) {
    val t = LocalHelm.current
    val c = t.colors
    var hsv by remember(start) { mutableStateOf(hsvOf(start)) }
    val pick = Color.hsv(hsv[0].coerceIn(0f, 360f), hsv[1], hsv[2])
    val done by rememberUpdatedState { onPick(Color.hsv(hsv[0].coerceIn(0f, 360f), hsv[1], hsv[2])) }
    Row(Modifier.fillMaxWidth().padding(12.dp), Arrangement.spacedBy(16.dp)) {
        Column(Modifier.weight(1f), Arrangement.spacedBy(14.dp)) {
            Spacer(
                Modifier.fillMaxWidth().height(176.dp).clip(t.smallShape).semantics { contentDescription = Words.tr("How strong and how bright") }
                    .dragPoint({ x, y -> hsv = floatArrayOf(hsv[0], x, 1f - y) }) { done() }
                    .drawBehind {
                        drawRect(Color.hsv(hsv[0].coerceIn(0f, 360f), 1f, 1f))
                        drawRect(Brush.horizontalGradient(listOf(Color.White, Color.White.copy(alpha = 0f))))
                        drawRect(Brush.verticalGradient(listOf(Color.Black.copy(alpha = 0f), Color.Black)))
                        knob(Offset(size.width * hsv[1], size.height * (1f - hsv[2])), pick)
                    },
            )
            Spacer(
                Modifier.fillMaxWidth().height(64.dp).clip(t.smallShape).semantics { contentDescription = Words.tr("Which colour") }
                    .dragPoint({ x, _ -> hsv = floatArrayOf(x * 360f, hsv[1], hsv[2]) }) { done() }
                    .drawBehind { drawRect(Brush.horizontalGradient(rainbow)); knob(Offset(size.width * hsv[0] / 360f, size.height / 2), Color.hsv(hsv[0].coerceIn(0f, 360f), 1f, 1f)) },
            )
        }
        val real = shown(pick)
        Box(Modifier.width(150.dp).height(254.dp).background(real, t.smallShape), Alignment.Center) {
            Plain("#%06X".format(java.util.Locale.ROOT, real.toArgb() and 0xFFFFFF), t.title(22.sp, readableOn(real)))
        }
    }
}

private fun DrawScope.knob(at: Offset, fill: Color) {
    val r = 15.dp.toPx()
    val o = Offset(at.x.coerceIn(r, size.width - r), at.y.coerceIn(r, size.height - r))
    drawCircle(Color.Black.copy(alpha = 0.5f), r + 2.dp.toPx(), o)
    drawCircle(Color.White, r, o)
    drawCircle(fill, r - 4.dp.toPx(), o)
}

/** Reports a finger from touch to lift, both ways, from 0 to 1. The page around it stays still meanwhile. */
@Composable
private fun Modifier.dragPoint(onMove: (Float, Float) -> Unit, onDone: () -> Unit): Modifier {
    val move by rememberUpdatedState(onMove)
    val done by rememberUpdatedState(onDone)
    return pointerInput(Unit) {
        awaitEachGesture {
            val down = awaitFirstDown()
            down.consume()
            fun send(p: Offset) = move((p.x / size.width).coerceIn(0f, 1f), (p.y / size.height).coerceIn(0f, 1f))
            send(down.position)
            drag(down.id) { it.consume(); send(it.position) }
            done()
        }
    }
}

/** The way in: a ring of every colour. */
internal fun DrawScope.wheel(fill: Color?, r: Float) {
    drawCircle(Brush.sweepGradient(rainbow), r, style = Stroke(r * 0.36f))
    if (fill != null) drawCircle(fill, r * 0.72f)
}
