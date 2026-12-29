package com.helm.launcher.ui

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.helm.launcher.data.Words
import com.helm.launcher.talk.Butler
import com.helm.launcher.talk.Pick
import com.helm.launcher.talk.Talk
import com.helm.launcher.theme.face
import com.helm.launcher.theme.LocalHelm
import com.helm.launcher.theme.tileBody

/** What Dashscape hears, word by word, and what it does with it. The map stays visible around the card. */
@Composable
fun TalkCard(talk: Talk, level: () -> Float, animate: Boolean, onEnough: () -> Unit, onAgain: () -> Unit, onPick: (Pick) -> Unit, onClose: () -> Unit) {
    val t = LocalHelm.current
    val c = t.colors
    val loud by animateFloatAsState(if (talk.listening) level() else 0f, tween(if (animate) 120 else 0), label = "voice")
    Box(Modifier.fillMaxSize().background(c.bg.copy(alpha = 0.45f)).pointerInput(Unit) { detectTapGestures { onClose() } }.padding(20.dp), Alignment.BottomCenter) {
        Row(
            Modifier.widthIn(max = 860.dp).fillMaxWidth().heightIn(min = 188.dp).tileBody(t.copy(tileOpacity = 1f), highlighted = true).pointerInput(Unit) { detectTapGestures { } }.padding(24.dp),
            Arrangement.spacedBy(24.dp), Alignment.CenterVertically,
        ) {
            Box(Modifier.size(116.dp).drawBehind { if (talk.listening) drawCircle(c.primary.copy(alpha = 0.22f), size.minDimension * (0.40f + 0.16f * loud)) }, Alignment.Center) {
                Box(Modifier.size(84.dp).tap(if (talk.listening) "Done speaking" else "Speak again", CircleShape) { if (talk.listening) onEnough() else onAgain() }.background(if (talk.listening) c.primary else c.surfaceHigh, CircleShape), Alignment.Center) {
                    HelmIcon(Icon.Mic, if (talk.listening) c.onPrimary else c.primary, 42.dp, description = "Microphone")
                }
            }
            Column(Modifier.weight(1f).semantics { liveRegion = LiveRegionMode.Polite }, Arrangement.spacedBy(8.dp)) {
                val answer = talk.answer
                if (answer != null) HText(answer.shown, t.title(27.sp), maxLines = 4)
                if (talk.listening && talk.heard.isEmpty()) {
                    if (answer == null) HText("I'm listening", t.title(30.sp))
                    val some = remember { Butler.HINTS.shuffled().take(3) }
                    if (answer == null) Plain(some.joinToString("   ·   ") { "“" + Words.tr(it) + "”" }, t.body(20.sp, c.muted), maxLines = 2)
                } else if (talk.heard.isNotEmpty()) Plain("“" + talk.heard + "”", if (answer == null) t.title(28.sp) else t.body(20.sp, c.muted), maxLines = 3)
                if (answer != null && answer.picks.isNotEmpty()) Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(top = 6.dp), Arrangement.spacedBy(10.dp)) {
                    answer.picks.forEachIndexed { i, p -> if (p.plain) Named(p.title) { onPick(p) } else PillButton(p.title, primary = i == 0) { onPick(p) } }
                }
            }
            IconButton(Icon.Close, "Close", Modifier.align(Alignment.Top), onClick = onClose)
        }
    }
}

@Composable
private fun Named(text: String, onClick: () -> Unit) {
    val t = LocalHelm.current
    Box(Modifier.heightIn(min = Touch).widthIn(max = 420.dp).tap(onClick = onClick).face(t.colors.surfaceHigh).padding(horizontal = 20.dp), Alignment.Center) { Plain(text, t.body(20.sp), maxLines = 2) }
}
