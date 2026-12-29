package com.helm.launcher.ui

import android.app.ActivityManager
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.helm.launcher.data.Motion
import com.helm.launcher.system.Frames
import com.helm.launcher.system.Pace
import com.helm.launcher.system.SpeedResult
import com.helm.launcher.theme.LocalHelm
import com.helm.launcher.theme.tileBody

/** Shown while the map turns by itself. */
@Composable
fun SpeedCard(trying: Motion, modifier: Modifier = Modifier, onStop: () -> Unit) {
    val t = LocalHelm.current
    Row(modifier.widthIn(max = 700.dp).fillMaxWidth().tileBody(t.copy(tileOpacity = 1f), highlighted = true).padding(16.dp), Arrangement.spacedBy(16.dp), Alignment.CenterVertically) {
        HelmIcon(Icon.Gauge, t.colors.primary, 44.dp)
        Column(Modifier.weight(1f)) {
            HText("Checking the speed", t.title(26.sp))
            HText(if (trying == Motion.Off) "2 of 2: animations off" else "1 of 2: with animations", t.body(20.sp, t.colors.muted), maxLines = 2)
        }
        PillButton("Stop", onClick = onStop)
    }
}

@Composable
fun SpeedSheet(r: SpeedResult, now: Motion, theme: String, version: String, onPick: (Motion) -> Unit, onClose: () -> Unit) = Sheet("Speed check", onClose, wide = true) {
    val t = LocalHelm.current
    @Composable fun Line(title: String, p: Pace) = Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp), Arrangement.spacedBy(16.dp), Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            HText(title, t.title(22.sp), maxLines = 2)
            HText("Usual picture ${p.ms} ms, slow ones ${p.worst} ms", t.body(17.sp, t.colors.muted), maxLines = 2)
        }
        Plain("${p.fps} FPS", t.title(34.sp, if (p.fps >= 27) t.colors.primary else if (p.fps >= 18) t.colors.text else t.colors.danger))
    }
    Line("With animations", r.full)
    Line("Animations off", r.off)
    HText(when (r.best) {
        Motion.Full -> "This unit is fast enough for everything."
        Motion.Less -> "Fewer animations suit this unit best."
        Motion.Off -> "This unit runs best with animations off."
    }, t.body(20.sp), Modifier.padding(horizontal = 12.dp), maxLines = 3)
    val context = LocalContext.current
    val unit = remember {
        val m = ActivityManager.MemoryInfo().also { runCatching { (context.getSystemService(android.content.Context.ACTIVITY_SERVICE) as ActivityManager).getMemoryInfo(it) } }
        val d = context.resources.displayMetrics
        Frames.unit(m.totalMem / 1_073_741_824.0, d.widthPixels, d.heightPixels)
    }
    // Above the buttons, so a photo of the result always shows it.
    Plain("$unit, $theme, Dashscape $version", t.body(16.sp, t.colors.muted), Modifier.padding(horizontal = 12.dp), maxLines = 3)
    if (r.best != now) PillButton("Use this", Modifier.fillMaxWidth(), Icon.Check, primary = true) { onClose(); onPick(r.best) }
}

/** Comes once, while parked, after Dashscape noticed on the road that it can't keep up. */
@Composable
fun SlowSheet(onOff: () -> Unit, onClose: () -> Unit) = Sheet("Dashscape runs slowly on this unit", onClose, wide = true) {
    val t = LocalHelm.current
    HText("With animations off, Dashscape draws everything flat and nothing glides or fades. Your theme, layout and colours stay.", t.body(22.sp), Modifier.padding(horizontal = 12.dp), maxLines = 5)
    Row(Modifier.fillMaxWidth().padding(vertical = 8.dp), Arrangement.spacedBy(10.dp)) {
        PillButton("Turn animations off", Modifier.weight(1f), Icon.Check, primary = true) { onClose(); onOff() }
        PillButton("Not now", Modifier.weight(1f), onClick = onClose)
    }
    HText("You can change this in Settings, Home screen.", t.label(), Modifier.padding(horizontal = 12.dp), maxLines = 2)
}
