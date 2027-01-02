package com.helm.launcher.ui

import com.helm.launcher.talk.CallName
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.runtime.setValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.getValue
import androidx.compose.foundation.background
import androidx.compose.foundation.shape.CircleShape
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
import com.helm.launcher.talk.MicHelp
import com.helm.launcher.talk.MicTrouble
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
        HText("The microphone button works without this download.", t.label(), Modifier.padding(horizontal = 12.dp), maxLines = 3)
    }

/** The microphone button can't work yet: why, and what to do about it. */
@Composable
fun MicSheet(why: MicTrouble, onClose: () -> Unit, onFix: () -> Unit) = Sheet("The microphone isn't ready yet", onClose, when (why) {
    MicTrouble.Missing -> "Your unit has no app that turns speech into text. The free Google app adds it."
    MicTrouble.SwitchedOff -> "The Google app turns speech into text, but it is switched off on this unit."
    MicTrouble.GoogleBlocked -> "The Google app turns speech into text, but it can't listen yet."
    MicTrouble.Blocked -> "Dashscape isn't allowed to use the microphone."
}, wide = true) {
    val t = LocalHelm.current
    Row(Modifier.fillMaxWidth().padding(vertical = 8.dp), Arrangement.spacedBy(10.dp)) {
        PillButton(if (why == MicTrouble.Missing) "Open the Play Store" else "Open its settings", Modifier.weight(1f), if (why == MicTrouble.Missing) Icon.Save else Icon.Tools, primary = true) { onClose(); onFix() }
        PillButton("Not now", Modifier.weight(1f), onClick = onClose)
    }
    when (why) {
        MicTrouble.Missing -> {
            Point(Icon.Save, "Install \"Google\", made by Google LLC")
            Point(Icon.Check, "Open it once and allow the microphone")
            Point(Icon.Mic, "Come back here and tap the microphone again")
            Plain(MicHelp.PAGE.removePrefix("https://"), t.label(), Modifier.padding(horizontal = 12.dp), maxLines = 2)
        }
        MicTrouble.SwitchedOff -> { Point(Icon.Check, "Tap Enable there"); Point(Icon.Mic, "Come back here and tap the microphone again") }
        MicTrouble.GoogleBlocked -> {
            Point(Icon.Check, "Tap Permissions there and allow the microphone")
            Point(Icon.Save, "If it still doesn't listen, update the Google app in the Play Store")
        }
        MicTrouble.Blocked -> { Point(Icon.Check, "Tap Permissions there and allow the microphone"); Point(Icon.Mic, "Come back here and tap the microphone again") }
    }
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

/**
 * The driver's own name for Dashscape. They say it three times, so Dashscape knows how it sounds from them, and try it out right there.
 * [lesson] is how many of the three it has, or null when it isn't learning. [heard] counts how often it was heard since then.
 */
@Composable
fun CallNameSheet(now: String, on: Boolean, heard: Int, lesson: Int?, thinking: Boolean, taught: Boolean, onSave: (String) -> Unit, onTeach: () -> Unit, onSwitchOn: () -> Unit, onClose: () -> Unit) =
    Sheet("What do you want to call it?", onClose, "You say \"Hey\" and then this name", wide = true) {
        val t = LocalHelm.current
        var typed by remember { mutableStateOf(now) }
        val name = CallName.clean(typed)
        val wrong = if (name.isEmpty()) null else CallName.wrong(name)
        val saved = name == now
        val called = now.ifEmpty { CallName.OURS }
        val focus = LocalFocusManager.current
        Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(10.dp), Alignment.CenterVertically) {
            Plain("Hey", t.title(30.sp), Modifier.padding(horizontal = 12.dp))
            TextEntry(typed, "Name", Modifier.weight(1f), focus = now.isEmpty()) { typed = it.take(CallName.LONGEST) }
            PillButton("Save", icon = Icon.Check, primary = true, enabled = name.isNotEmpty() && wrong == null && !saved) { typed = name; focus.clearFocus(); onSave(if (name.equals(CallName.OURS, true)) "" else name) }
        }
        when {
            wrong == CallName.Wrong.Letters -> HText("Write it in English letters, without numbers", t.body(22.sp, t.colors.danger), Modifier.padding(12.dp), maxLines = 3)
            wrong == CallName.Wrong.Short -> HText("Take at least 4 letters. A shorter name turns up in ordinary talk, and it would answer all the time.", t.body(22.sp, t.colors.danger), Modifier.padding(12.dp), maxLines = 3)
            !saved -> Unit
            !on -> PillButton("Switch it on", Modifier.fillMaxWidth().padding(vertical = 8.dp), Icon.Mic, primary = true, onClick = onSwitchOn)
            lesson != null -> {
                Point(Icon.Mic, if (thinking) "One moment" else if (lesson == 0) "Now teach it your voice: say \"Hey $called\"" else "Got it. Say \"Hey $called\" again")
                Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp), Arrangement.spacedBy(10.dp)) {
                    repeat(CallName.LESSONS) { Box(Modifier.weight(1f).height(10.dp).clip(CircleShape).background(if (it < lesson) t.colors.primary else t.colors.primary.copy(alpha = 0.2f))) }
                }
                HText("${CallName.LESSONS} times in all. Stop the music first, and wait for the next step after each one.", t.label(), Modifier.padding(horizontal = 12.dp), maxLines = 3)
            }
            heard > 0 -> Point(Icon.Check, if (heard == 1) "Heard you! Say it once more to be sure." else "Heard you $heard times. This name works.")
            taught -> {
                Point(Icon.Mic, "Now try it: say \"Hey $called\"")
                HText("Not heard after a few tries? Teach it again, or take a longer name.", t.label(), Modifier.padding(horizontal = 12.dp), maxLines = 3)
            }
        }
        if (now.isNotEmpty()) HText("\"Hey Dashscape\" stays on too.", t.label(), Modifier.padding(horizontal = 12.dp), maxLines = 2)
        if (saved && on && lesson == null || now.isNotEmpty()) Row(Modifier.padding(top = 8.dp), Arrangement.spacedBy(10.dp)) {
            if (saved && on && lesson == null) PillButton(if (taught) "Teach it again" else "Teach it my voice", icon = Icon.Mic, onClick = onTeach)
            if (now.isNotEmpty()) PillButton("Use only \"Hey Dashscape\"") { typed = ""; onSave("") }
        }
    }
