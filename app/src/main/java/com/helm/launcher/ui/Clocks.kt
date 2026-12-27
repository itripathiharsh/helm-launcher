package com.helm.launcher.ui

import android.text.format.DateFormat
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.layout.layout
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.helm.launcher.theme.ClockStyle
import com.helm.launcher.theme.LocalHelm
import kotlinx.coroutines.delay
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

/**
 * Re-reads the clock every second but only changes once a minute. Head units often start with the
 * wrong time and correct it from GPS a little later, so waiting for "the next minute" would lag.
 */
@Composable
fun rememberMinute(): State<Long> = produceState(System.currentTimeMillis() / 60_000L * 60_000L) {
    while (true) {
        value = System.currentTimeMillis() / 60_000L * 60_000L
        delay(1000)
    }
}

@Composable
fun ClockFace(minute: Long, h24: Boolean, modifier: Modifier = Modifier) {
    val t = LocalHelm.current
    val c = t.colors
    val cal = remember(minute) { Calendar.getInstance().apply { timeInMillis = minute } }
    val hour24 = cal.get(Calendar.HOUR_OF_DAY)
    val hour = if (h24) hour24.toString().padStart(2, '0') else ((hour24 + 11) % 12 + 1).toString()
    val min = cal.get(Calendar.MINUTE).toString().padStart(2, '0')
    val suffix = if (h24) "" else if (hour24 < 12) "AM" else "PM"
    val date = remember(minute / 86_400_000L, hour24) {
        val l = Locale.getDefault()
        SimpleDateFormat(DateFormat.getBestDateTimePattern(l, "EEEdMMM"), l).format(Date(minute))
    }

    BoxWithConstraints(modifier.fillMaxSize(), Alignment.Center) {
        val w = maxWidth
        val h = maxHeight
        val roomForDate = h > 92.dp
        val wide = w > h * 2.2f

        val text = "$hour:$min"
        val suffixShare = if (suffix.isEmpty()) 1f else 0.76f
        val line = fitSize(text, t.number(100.sp), w * (0.94f * suffixShare), h * (if (roomForDate) 0.58f else 0.86f)).coerceAtMost(260f)

        @Composable fun Time(size: Float, m: Modifier = Modifier) = Row(m, verticalAlignment = Alignment.Bottom) {
            val tuck = t.type.colonTuck
            if (tuck == 0f) HText(text, t.number(size.sp)) else {
                HText(hour, t.number(size.sp))
                HText(":", t.number(size.sp), Modifier.layout { m, c2 ->
                    val p = m.measure(c2)
                    val cut = (size * tuck).sp.roundToPx()
                    layout((p.width - cut).coerceAtLeast(0), p.height) { p.place(0, 0) }
                })
                HText(min, t.number(size.sp))
            }
            if (suffix.isNotEmpty()) HText(suffix, t.body((size * 0.24f).coerceAtLeast(18f).sp, c.muted), Modifier.padding(start = 8.dp, bottom = (size * 0.10f).dp))
        }

        when (t.clock) {
            ClockStyle.Line, ClockStyle.Heavy -> Column(Modifier.fillMaxSize(), Arrangement.Center) {
                Time(line)
                if (roomForDate) Label(date, Modifier.padding(top = 4.dp))
            }
            ClockStyle.Airy -> Column(Modifier.fillMaxSize(), Arrangement.Center, Alignment.CenterHorizontally) {
                Time(line)
                if (roomForDate) Label(date, Modifier.padding(top = 4.dp))
            }
            ClockStyle.Stacked -> if (wide || h < 150.dp) Column(Modifier.fillMaxSize(), Arrangement.Center) {
                Time(line)
                if (roomForDate) Label(date, Modifier.padding(top = 4.dp))
            } else Column(Modifier.fillMaxSize(), Arrangement.Center) {
                val s = minOf(h.value * 0.40f, w.value * 0.60f)
                HText(hour, t.number(s.sp, c.primary))
                HText(min, t.number(s.sp))
                Label(if (suffix.isEmpty()) date else "$suffix · $date", Modifier.padding(top = 6.dp))
            }
            ClockStyle.Framed -> Column(Modifier.fillMaxSize(), Arrangement.Center, Alignment.CenterHorizontally) {
                Time(line)
                Spacer(Modifier.fillMaxWidth().padding(vertical = 8.dp).height(12.dp).drawBehind {
                    val y = size.height / 2
                    val a = size.height / 2
                    drawLine(c.outline, Offset(0f, y), Offset(size.width, y), 1.5.dp.toPx())
                    for ((x, d) in listOf(0f to 1f, size.width to -1f)) {
                        drawLine(c.outline, Offset(x, y - a), Offset(x, y + a), 1.5.dp.toPx())
                        drawLine(c.outline, Offset(x, y), Offset(x + d * a * 1.4f, y - a * 0.6f), 1.5.dp.toPx())
                        drawLine(c.outline, Offset(x, y), Offset(x + d * a * 1.4f, y + a * 0.6f), 1.5.dp.toPx())
                    }
                })
                if (roomForDate) Label(date)
            }
            ClockStyle.Analogue, ClockStyle.Hands -> {
                val ticks = t.clock == ClockStyle.Analogue
                val dial = minOf(h, w * (if (w > h * 1.5f) 0.42f else 1f))
                val face: @Composable () -> Unit = {
                    Spacer(Modifier.size(dial).drawWithCache {
                        val r = size.minDimension / 2
                        val o = Offset(size.width / 2, size.height / 2)
                        val m = cal.get(Calendar.MINUTE)
                        val hourAngle = (hour24 % 12) * 30f + m * 0.5f
                        onDrawBehind {
                            drawCircle(c.surfaceHigh, r, o)
                            if (ticks) for (i in 0 until 12) rotate(i * 30f, o) {
                                val main = i % 3 == 0
                                drawLine(if (main) c.primary else c.muted, Offset(o.x, o.y - r * 0.90f), Offset(o.x, o.y - r * (if (main) 0.74f else 0.80f)), r * 0.035f, StrokeCap.Round)
                            }
                            rotate(hourAngle, o) { drawLine(c.text, Offset(o.x, o.y + r * 0.10f), Offset(o.x, o.y - r * 0.50f), r * 0.075f, StrokeCap.Round) }
                            rotate(m * 6f, o) { drawLine(c.primary, Offset(o.x, o.y + r * 0.14f), Offset(o.x, o.y - r * 0.76f), r * 0.045f, StrokeCap.Round) }
                            drawCircle(c.primary, r * 0.06f, o)
                        }
                    })
                }
                if (w > h * 1.5f) Row(Modifier.fillMaxSize(), Arrangement.spacedBy(20.dp), Alignment.CenterVertically) {
                    face()
                    Column {
                        // Hands are quick to glance at but slow to read exactly, so the digits stay.
                        Time(fitSize(text, t.number(100.sp), (w - dial - 20.dp) * suffixShare, h * 0.40f))
                        Label(date, Modifier.padding(top = 4.dp))
                    }
                } else Box { face() }
            }
        }
    }
}
