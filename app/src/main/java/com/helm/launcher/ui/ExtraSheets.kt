package com.helm.launcher.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.helm.launcher.talk.Extra
import com.helm.launcher.theme.LocalHelm

@Composable
private fun Point(icon: Icon, text: String) {
    val t = LocalHelm.current
    Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 4.dp), Arrangement.spacedBy(18.dp), Alignment.CenterVertically) {
        HelmIcon(icon, t.colors.primary, 32.dp); HText(text, t.body(22.sp), Modifier.weight(1f), maxLines = 3)
    }
}

/** Offers the "Hey Helm" extra and shows how far it is. [again] is for drivers who had it while it was still part of Helm. */
@Composable
fun WakeSheet(x: Extra, again: Boolean, onGet: () -> Unit, onStop: () -> Unit, onClose: () -> Unit) =
    Sheet("Hey Helm", onClose, if (again) "It is a download of its own now, which keeps Helm itself small" else "Talk to Helm without touching the screen", wide = true) {
        val t = LocalHelm.current
        val c = t.colors
        when {
            x.ready -> {
                Point(Icon.Check, "It's here. Say \"Hey Helm\", a little slowly, and then what you want.")
                PillButton("Okay", Modifier.fillMaxWidth().padding(top = 8.dp), primary = true, onClick = onClose)
                return@Sheet
            }
            x.busy -> {
                val part = x.part ?: 0f
                HText(if (part < 1f) "${(part * 100).toInt()}% of ${x.megabytes} MB" else "Getting it ready…", t.title(28.sp), Modifier.padding(horizontal = 12.dp))
                Box(Modifier.fillMaxWidth().padding(horizontal = 12.dp).height(18.dp).clip(t.smallShape).background(c.surfaceHigh).semantics { progressBarRangeInfo = ProgressBarRangeInfo(part, 0f..1f) }) {
                    Box(Modifier.fillMaxWidth(part).fillMaxHeight().background(c.primary))
                }
                Row(Modifier.fillMaxWidth().padding(vertical = 8.dp), Arrangement.spacedBy(10.dp)) {
                    PillButton("Keep using Helm", Modifier.weight(1f), primary = true, onClick = onClose)
                    PillButton("Stop", Modifier.weight(1f)) { onStop(); onClose() }
                }
                HText("It goes on when you close this, and \"Hey Helm\" switches itself on at the end.", t.label(), Modifier.padding(horizontal = 12.dp), maxLines = 3)
                return@Sheet
            }
        }
        x.trouble?.let { HText(it, t.body(22.sp, c.danger), Modifier.padding(horizontal = 12.dp), maxLines = 4) }
        Row(Modifier.fillMaxWidth().padding(vertical = 8.dp), Arrangement.spacedBy(10.dp)) {
            PillButton(if (x.trouble == null) "Download" else "Try again", Modifier.weight(1f), Icon.Save, primary = true, onClick = onGet)
            PillButton("Not now", Modifier.weight(1f), onClick = onClose)
        }
        Point(Icon.Mic, "Say \"Hey Helm\" in any app: Helm comes back to the front and listens")
        Point(Icon.Save, "A free download of ${x.megabytes} MB, once. After that it works without internet.")
        HText("You don't need it for the microphone button. That works already.", t.label(), Modifier.padding(horizontal = 12.dp), maxLines = 3)
    }

/** A newer Helm. It leads to the download; Android asks before anything is installed. */
@Composable
fun UpdateSheet(version: String, installed: String, onGet: () -> Unit, onClose: () -> Unit) = Sheet("Helm $version is out", onClose, "You have $installed", wide = true) {
    Row(Modifier.fillMaxWidth().padding(vertical = 8.dp), Arrangement.spacedBy(10.dp)) {
        PillButton("Update", Modifier.weight(1f), Icon.Save, primary = true) { onClose(); onGet() }
        PillButton("Later", Modifier.weight(1f), onClick = onClose)
    }
    Point(Icon.Save, "Your browser downloads it. Open the file when it is done, and Android installs it over this one.")
    Point(Icon.Check, "Your setup, places and songs stay")
    HText("You can also do it later in Settings, Setup.", LocalHelm.current.label(), Modifier.padding(horizontal = 12.dp), maxLines = 2)
}
