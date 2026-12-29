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
import com.helm.launcher.system.Getting
import com.helm.launcher.system.Update
import com.helm.launcher.talk.Extra
import com.helm.launcher.theme.LocalHelm

@Composable
private fun Point(icon: Icon, text: String) {
    val t = LocalHelm.current
    Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 4.dp), Arrangement.spacedBy(18.dp), Alignment.CenterVertically) {
        HelmIcon(icon, t.colors.primary, 32.dp); HText(text, t.body(22.sp), Modifier.weight(1f), maxLines = 3)
    }
}

@Composable
private fun Loading(part: Float, megabytes: Int) {
    val t = LocalHelm.current
    HText(if (part < 1f) "${(part * 100).toInt()}% of $megabytes MB" else "Getting it ready…", t.title(28.sp), Modifier.padding(horizontal = 12.dp))
    Box(Modifier.fillMaxWidth().padding(horizontal = 12.dp).height(18.dp).clip(t.smallShape).background(t.colors.surfaceHigh).semantics { progressBarRangeInfo = ProgressBarRangeInfo(part, 0f..1f) }) {
        Box(Modifier.fillMaxWidth(part).fillMaxHeight().background(t.colors.primary))
    }
}

/** Offers the "Hey Dashscape" extra and shows how far it is. [again] is for drivers who had it while it was still part of Dashscape. */
@Composable
fun WakeSheet(x: Extra, again: Boolean, onGet: () -> Unit, onStop: () -> Unit, onClose: () -> Unit) =
    Sheet("Hey Dashscape", onClose, if (again) "It is a download of its own now, which keeps Dashscape itself small" else "Talk to Dashscape without touching the screen", wide = true) {
        val t = LocalHelm.current
        val c = t.colors
        when {
            x.ready -> {
                Point(Icon.Check, "It's here. Say \"Hey Dashscape\", a little slowly, and then what you want.")
                PillButton("Okay", Modifier.fillMaxWidth().padding(top = 8.dp), primary = true, onClick = onClose)
                return@Sheet
            }
            x.busy -> {
                Loading(x.part ?: 0f, x.megabytes)
                Row(Modifier.fillMaxWidth().padding(vertical = 8.dp), Arrangement.spacedBy(10.dp)) {
                    PillButton("Keep using Dashscape", Modifier.weight(1f), primary = true, onClick = onClose)
                    PillButton("Stop", Modifier.weight(1f)) { onStop(); onClose() }
                }
                HText("It goes on when you close this, and \"Hey Dashscape\" switches itself on at the end.", t.label(), Modifier.padding(horizontal = 12.dp), maxLines = 3)
                return@Sheet
            }
        }
        x.trouble?.let { HText(it, t.body(22.sp, c.danger), Modifier.padding(horizontal = 12.dp), maxLines = 4) }
        Row(Modifier.fillMaxWidth().padding(vertical = 8.dp), Arrangement.spacedBy(10.dp)) {
            PillButton(if (x.trouble == null) "Download" else "Try again", Modifier.weight(1f), Icon.Save, primary = true, onClick = onGet)
            PillButton("Not now", Modifier.weight(1f), onClick = onClose)
        }
        Point(Icon.Mic, "Say \"Hey Dashscape\" in any app: Dashscape comes back to the front and listens")
        Point(Icon.Save, "A free download of ${x.megabytes} MB, once. After that it works without internet.")
        HText("You don't need it for the microphone button. That works already.", t.label(), Modifier.padding(horizontal = 12.dp), maxLines = 3)
    }

interface UpdateActions {
    fun get()
    fun install()
    fun stop()
    /** For a release without a file for this Dashscape, and when Dashscape's own way doesn't work on this unit. */
    fun browse()
}

/** A newer Dashscape: fetched here, then handed to Android, which puts it over this one. */
@Composable
fun UpdateSheet(u: Update, installed: String, x: Getting, a: UpdateActions, onClose: () -> Unit) = Sheet("Dashscape ${u.version} is out", onClose, "You have $installed", wide = true) {
    val t = LocalHelm.current
    if (x.installing) {
        HText("Installing…", t.title(28.sp), Modifier.padding(horizontal = 12.dp))
        Point(Icon.Check, "Dashscape closes for a moment. If it doesn't come back by itself, open it again.")
        return@Sheet
    }
    if (x.busy) {
        Loading(x.part ?: 0f, u.megabytes)
        Row(Modifier.fillMaxWidth().padding(vertical = 8.dp), Arrangement.spacedBy(10.dp)) {
            PillButton("Keep using Dashscape", Modifier.weight(1f), primary = true, onClick = onClose)
            PillButton("Stop", Modifier.weight(1f)) { a.stop(); onClose() }
        }
        HText("It goes on when you close this. Dashscape tells you when it is ready to install.", t.label(), Modifier.padding(horizontal = 12.dp), maxLines = 3)
        return@Sheet
    }
    x.trouble?.let { HText(it, t.body(22.sp, t.colors.danger), Modifier.padding(horizontal = 12.dp), maxLines = 4) }
    Row(Modifier.fillMaxWidth().padding(vertical = 8.dp), Arrangement.spacedBy(10.dp)) {
        when {
            !u.direct -> PillButton("Update", Modifier.weight(1f), Icon.Save, primary = true) { onClose(); a.browse() }
            x.ready -> PillButton(if (x.trouble == null) "Install" else "Try again", Modifier.weight(1f), Icon.Check, primary = true, onClick = a::install)
            else -> PillButton(if (x.trouble == null) "Update" else "Try again", Modifier.weight(1f), Icon.Save, primary = true, onClick = a::get)
        }
        if (x.trouble != null) PillButton("Use the browser", Modifier.weight(1f)) { onClose(); a.browse() }
        PillButton("Later", Modifier.weight(1f), onClick = onClose)
    }
    if (x.trouble != null) return@Sheet
    if (!u.direct) Point(Icon.Save, "Your browser downloads it. Open the file when it is done, and Android installs it over this one.")
    else {
        if (!x.ready) Point(Icon.Save, "Dashscape downloads it for you: ${u.megabytes} MB")
        Point(Icon.Lock, "Android may ask you to allow Dashscape to install apps, and then to confirm")
    }
    Point(Icon.Check, "Your setup, places and songs stay")
    if (!x.ready) HText("You can also do it later in Settings, Setup.", t.label(), Modifier.padding(horizontal = 12.dp), maxLines = 2)
}
