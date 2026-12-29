package com.helm.launcher.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.helm.launcher.data.SpeedUnit
import com.helm.launcher.data.Words
import com.helm.launcher.map.Guide
import com.helm.launcher.system.Notice
import com.helm.launcher.system.NoticeKind
import com.helm.launcher.theme.face
import com.helm.launcher.theme.LocalHelm
import com.helm.launcher.theme.tileBody
import kotlinx.coroutines.delay

/** Looks like the sign at the roadside in every theme, because that is what the eye already knows. */
@Composable
fun LimitSign(limit: Int, size: Dp, modifier: Modifier = Modifier) {
    val t = LocalHelm.current
    Box(modifier.size(size).semantics { contentDescription = Words.tr("Speed limit $limit") }.background(Color.White, CircleShape).border(size * 0.115f, Color(0xFFC8202B), CircleShape), Alignment.Center) {
        Plain("$limit", t.title((size.value * if (limit > 99) 0.33f else 0.42f).sp, Color(0xFF14171A)).copy(fontWeight = FontWeight.Bold))
    }
}

/** The camera ahead, over whichever part of Dashscape is open. */
@Composable
fun CameraAhead(meters: Int, unit: SpeedUnit, modifier: Modifier = Modifier) {
    val t = LocalHelm.current
    val (v, u) = Guide.shown(meters.toDouble(), unit)
    Row(modifier.tileBody(t.copy(tileOpacity = 1f), highlighted = true).padding(horizontal = 22.dp, vertical = 14.dp), Arrangement.spacedBy(14.dp), Alignment.CenterVertically) {
        HelmIcon(Icon.Camera, t.colors.primary, 36.dp)
        HText("Speed camera in $v $u", t.title(26.sp))
    }
}

private fun NoticeKind.icon() = when (this) {
    NoticeKind.Break -> Icon.Cup
    NoticeKind.Paper -> Icon.Paper
    NoticeKind.Tag -> Icon.Paper
    NoticeKind.Engine -> Icon.Engine
    NoticeKind.Hot -> Icon.Sos
    NoticeKind.Battery -> Icon.Battery
}

/** One thing worth knowing. It leaves by itself, so nobody has to reach for it while driving. */
@Composable
fun NoticeCard(n: Notice, act: String?, modifier: Modifier = Modifier, onAct: () -> Unit, onClose: () -> Unit) {
    val t = LocalHelm.current
    val c = t.colors
    LaunchedEffect(n) { delay(if (n.kind == NoticeKind.Hot) 60_000 else 30_000); onClose() }
    Column(modifier.widthIn(max = 700.dp).fillMaxWidth().tileBody(t.copy(tileOpacity = 1f), highlighted = true).padding(20.dp), Arrangement.spacedBy(16.dp)) {
        Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(18.dp), Alignment.CenterVertically) {
            HelmIcon(n.kind.icon(), if (n.kind == NoticeKind.Hot) c.danger else c.primary, 48.dp)
            Column(Modifier.weight(1f), Arrangement.spacedBy(4.dp)) {
                HText(n.title, t.title(28.sp), maxLines = 2)
                HText(n.detail, t.body(21.sp, c.muted), maxLines = 3)
            }
        }
        Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(10.dp)) {
            if (act != null) PillButton(act, Modifier.weight(1f), primary = true) { onClose(); onAct() }
            PillButton("Okay", Modifier.weight(1f), primary = act == null, onClick = onClose)
        }
    }
}

/** Something felt like a crash. Without an answer the emergency page opens; calling stays a person's decision. */
@Composable
fun CrashCard(onFine: () -> Unit, onHelp: () -> Unit) {
    val t = LocalHelm.current
    val c = t.colors
    var left by remember { mutableIntStateOf(20) }
    LaunchedEffect(Unit) { while (left > 0) { delay(1000); left-- }; onHelp() }
    Box(Modifier.fillMaxSize().background(c.bg).pointerInput(Unit) { detectTapGestures { } }.padding(28.dp), Alignment.Center) {
        Column(Modifier.widthIn(max = 860.dp).fillMaxWidth(), Arrangement.spacedBy(18.dp), Alignment.CenterHorizontally) {
            HText("Are you all right?", t.title(44.sp), maxLines = 2, align = TextAlign.Center)
            HText("That felt like a crash. The emergency page opens in $left s.", t.body(24.sp, c.muted), maxLines = 3, align = TextAlign.Center)
            Row(Modifier.fillMaxWidth().padding(top = 10.dp), Arrangement.spacedBy(16.dp)) {
                Row(Modifier.weight(1f).height(108.dp).tap("I'm fine", onClick = onFine).face(c.primary), Arrangement.spacedBy(14.dp, Alignment.CenterHorizontally), Alignment.CenterVertically) {
                    HelmIcon(Icon.Check, c.onPrimary, 40.dp); HText("I'm fine", t.title(30.sp, c.onPrimary))
                }
                Row(Modifier.weight(1f).height(108.dp).tap("I need help", onClick = onHelp).face(Color(0xFFC62B2B)), Arrangement.spacedBy(14.dp, Alignment.CenterHorizontally), Alignment.CenterVertically) {
                    HelmIcon(Icon.Sos, Color.White, 40.dp); HText("I need help", t.title(30.sp, Color.White))
                }
            }
        }
    }
}
