package com.helm.launcher.ui

import com.helm.launcher.BuildConfig
import com.helm.launcher.data.Words
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.pager.PagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.*
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.*
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.*
import com.helm.launcher.data.*
import com.helm.launcher.map.*
import com.helm.launcher.system.*
import com.helm.launcher.theme.*

import kotlinx.coroutines.delay

private val callGreen = Color(0xFF1E8E4E)
private val callRed = Color(0xFFC62B2B)
private val quick = listOf("OK", "On my way", "I'm driving, I'll call you later")

@Composable
fun PhoneSpace(k: Cockpit, moving: Boolean, modifier: Modifier = Modifier) = BoxWithConstraints(modifier.fillMaxSize()) {
    val gap = LocalHelm.current.gap.dp
    val t = LocalHelm.current
    val wide = maxWidth > 640.dp
    // Without room for the words next to the emergency button the tabs are icons, so none of them slides out of sight.
    val tight = if (wide) maxWidth < 1000.dp else maxWidth < 550.dp
    var tab by remember { mutableIntStateOf(0) }
    val messages = k.messages()
    val pane: @Composable (Modifier, @Composable () -> Unit) -> Unit = { m, body -> Box(m.fillMaxHeight().tileBody(t).padding(16.dp)) { body() } }
    if (wide) Row(Modifier.fillMaxSize(), Arrangement.spacedBy(gap)) {
        pane(Modifier.weight(1f)) {
            Column(Modifier.fillMaxSize(), Arrangement.spacedBy(12.dp)) {
                Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(8.dp)) { if (tight) { Tab(Icon.Person, "People", tab != 2) { tab = 0 }; Tab(Icon.Keypad, "Keypad", tab == 2) { tab = 2 } } else { Choice("People", tab != 2, Modifier.weight(1f), Icon.Person) { tab = 0 }; Choice("Keypad", tab == 2, Modifier.weight(1f), Icon.Keypad) { tab = 2 } }; SosButton(k) }
                Box(Modifier.weight(1f)) { if (tab == 2) Dialler(k, moving) else People(k) }
            }
        }
        pane(Modifier.weight(1f)) { Column(Modifier.fillMaxSize(), Arrangement.spacedBy(12.dp)) { HText("Messages", t.title(28.sp), Modifier.padding(start = 8.dp, top = 12.dp)); Box(Modifier.weight(1f)) { Inbox(k, messages, moving) } } }
    } else pane(Modifier.fillMaxWidth()) {
        Column(Modifier.fillMaxSize(), Arrangement.spacedBy(12.dp)) {
            if (tight) Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(8.dp)) {
                SosButton(k); Tab(Icon.Person, "People", tab == 0) { tab = 0 }; Tab(Icon.Message, "Messages", tab == 1) { tab = 1 }; Tab(Icon.Keypad, "Keypad", tab == 2) { tab = 2 }
            } else Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), Arrangement.spacedBy(8.dp)) {
                SosButton(k); Choice("People", tab == 0) { tab = 0 }; Choice("Messages", tab == 1) { tab = 1 }; Choice("Keypad", tab == 2) { tab = 2 }
            }
            Box(Modifier.weight(1f)) { when (tab) { 0 -> People(k); 1 -> Inbox(k, messages, moving); else -> Dialler(k, moving) } }
        }
    }
}

@Composable
private fun RowScope.Tab(icon: Icon, name: String, on: Boolean, onClick: () -> Unit) {
    val t = LocalHelm.current
    Box(Modifier.weight(1f).height(Touch).tap(name, onClick = onClick).face(if (on) t.colors.primary else t.colors.surfaceHigh).semantics { selected = on }, Alignment.Center) {
        HelmIcon(icon, if (on) t.colors.onPrimary else t.colors.text, 32.dp)
    }
}

/** Always in the same corner of the phone screen, and it only opens a card: nothing rings by accident. */
@Composable
private fun SosButton(k: Cockpit) = Box(Modifier.size(96.dp, Touch).tap("Emergency") { k.sos() }.face(callRed), Alignment.Center) { Plain("SOS", LocalHelm.current.title(24.sp, Color.White)) }

@Composable
private fun People(k: Cockpit) = BoxWithConstraints(Modifier.fillMaxSize()) {
    val t = LocalHelm.current
    val c = t.colors
    val people = k.config.people.filter { it.isSet }
    if (people.isEmpty()) return@BoxWithConstraints Ask(Icon.Person, "Keep the people you call most one tap away", "Add people", k::editPeople)
    val cols = (maxWidth / 150.dp).toInt().coerceIn(2, 4)
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()), Arrangement.spacedBy(10.dp)) {
        people.chunked(cols).forEach { line ->
            Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(10.dp)) {
                line.forEach { p ->
                    Column(Modifier.weight(1f).height(148.dp).tap("Call ${p.name}") { k.dial(p.number) }.face(c.surfaceHigh.copy(alpha = 0.6f)).padding(10.dp), Arrangement.spacedBy(10.dp, Alignment.CenterVertically), Alignment.CenterHorizontally) {
                        Face(p.name, 76.dp); Plain(p.name, t.body(21.sp))
                    }
                }
                repeat(cols - line.size) { Spacer(Modifier.weight(1f)) }
            }
        }
        PillButton("Edit people", Modifier.fillMaxWidth(), Icon.Edit, onClick = k::editPeople)
    }
}

@Composable
private fun Face(name: String, size: Dp) {
    val t = LocalHelm.current
    val c = t.colors
    val letters = name.trim().split(Regex("\\s+")).filter { it.isNotEmpty() }.let { w -> (w.firstOrNull()?.take(1).orEmpty() + if (w.size > 1) w.last().take(1) else "").uppercase() }
    Box(Modifier.size(size).background(Brush.linearGradient(listOf(lerp(c.primary, Color.White, 0.18f), lerp(c.primary, c.bg, 0.18f))), CircleShape), Alignment.Center) { Plain(letters, t.title((size.value * 0.38f).sp, readableOn(c.primary))) }
}

@Composable
private fun Dialler(k: Cockpit, moving: Boolean) = BoxWithConstraints(Modifier.fillMaxSize()) {
    val t = LocalHelm.current
    val c = t.colors
    if (moving) return@BoxWithConstraints Column(Modifier.fillMaxSize(), Arrangement.spacedBy(12.dp, Alignment.CenterVertically), Alignment.CenterHorizontally) {
        HelmIcon(Icon.Lock, c.primary, 52.dp); HText("The keypad opens when you stop", t.body(color = c.muted), maxLines = 2, align = TextAlign.Center)
    }
    var number by remember { mutableStateOf("") }
    val key = minOf((maxHeight - 76.dp - 40.dp) / 5, 92.dp)
    Column(Modifier.fillMaxSize(), Arrangement.spacedBy(8.dp)) {
        Row(Modifier.fillMaxWidth().height(76.dp), verticalAlignment = Alignment.CenterVertically) {
            Plain(number.ifEmpty { Words.tr("Type a number") }, if (number.isEmpty()) t.body(24.sp, c.muted) else t.title(34.sp), Modifier.weight(1f).padding(start = 8.dp))
            if (number.isNotEmpty()) IconButton(Icon.Back, "Delete the last digit", onLong = { number = "" }) { number = number.dropLast(1) }
        }
        listOf("123", "456", "789", "*0#").forEach { row ->
            Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(8.dp)) {
                row.forEach { d ->
                    val label = d.toString()
                    Box(Modifier.weight(1f).height(key).tap(label, onLong = if (d == '0') ({ number += "+" }) else null) { if (number.length < 20) number += d }.face(c.surfaceHigh.copy(alpha = 0.7f)), Alignment.Center) { HText(label, t.title(30.sp)) }
                }
            }
        }
        Row(Modifier.fillMaxWidth().height(key).tap("Call", enabled = number.isNotEmpty()) { k.dial(number) }.face(callGreen.copy(alpha = if (number.isEmpty()) 0.45f else 1f)), Arrangement.spacedBy(12.dp, Alignment.CenterHorizontally), Alignment.CenterVertically) {
            HelmIcon(Icon.Phone, Color.White, 30.dp); HText("Call", t.body(24.sp, Color.White))
        }
    }
}

@Composable
private fun Inbox(k: Cockpit, list: List<Message>, moving: Boolean) {
    val t = LocalHelm.current
    val c = t.colors
    if (BuildConfig.LIGHT) return Box(Modifier.fillMaxSize(), Alignment.Center) { HText("The light Dashscape can't show messages", t.body(color = c.muted), maxLines = 3) }
    if (!k.now().connected) return Ask(Icon.Message, "See WhatsApp, SMS and other messages here, and have them read to you", "Allow", k::grantMedia)
    if (list.isEmpty()) return Box(Modifier.fillMaxSize(), Alignment.Center) { HText("New messages appear here", t.body(color = c.muted)) }
    LazyColumn(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        items(list, key = { it.key }) { m ->
            Column(Modifier.fillMaxWidth().face(c.surfaceHigh.copy(alpha = 0.6f)).padding(14.dp), Arrangement.spacedBy(10.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Face(m.from, 52.dp)
                    Column(Modifier.weight(1f).padding(horizontal = 14.dp)) { Plain(m.from, t.body(24.sp)); PlainLabel(m.app) }
                    IconButton(Icon.Close, "Clear", tint = c.muted) { k.forget(m) }
                }
                // Reading is for when the car stands still.
                if (!moving) Plain(m.text, t.body(22.sp), Modifier.padding(horizontal = 4.dp), maxLines = 4)
                Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), Arrangement.spacedBy(8.dp)) {
                    if (m.reply == null) PillButton("Read aloud", icon = Icon.Volume, primary = true) { k.readAloud(m) }
                    else IconButton(Icon.Volume, "Read the message from ${m.from} aloud", filled = true) { k.readAloud(m) }
                    if (m.reply != null) quick.forEach { q -> PillButton(q) { k.reply(m, Words.tr(q)) } }
                }
            }
        }
    }
}

/** Comes up over whatever is open, so a call never means leaving the map. */
@Composable
fun CallCard(k: Cockpit, call: Call, modifier: Modifier = Modifier) {
    val t = LocalHelm.current
    val c = t.colors
    val solid = t.copy(tileOpacity = 1f)
    var secs by remember(call.key, call.ringing) { mutableLongStateOf(0L) }
    LaunchedEffect(call.key, call.ringing) { while (!call.ringing) { secs = (System.currentTimeMillis() - call.since) / 1000; delay(1000) } }
    @Composable fun Act(icon: Icon, text: String, color: Color, m: Modifier, onClick: () -> Unit) =
        Row(m.height(84.dp).tap(text, onClick = onClick).face(color).padding(horizontal = 24.dp), Arrangement.spacedBy(12.dp, Alignment.CenterHorizontally), Alignment.CenterVertically) { HelmIcon(icon, Color.White, 32.dp); HText(text, t.body(24.sp, Color.White)) }
    Column(modifier.widthIn(max = 640.dp).fillMaxWidth().tileBody(solid, highlighted = call.ringing).padding(20.dp), Arrangement.spacedBy(18.dp)) {
        Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(20.dp), Alignment.CenterVertically) {
            Face(call.name, 76.dp)
            Column(Modifier.weight(1f), Arrangement.spacedBy(4.dp)) { Plain(call.name, t.title(32.sp)); Plain(if (call.ringing) call.detail else Words.tr("On a call · ${clockOf(secs * 1000)}"), t.body(21.sp, c.muted)) }
            if (!call.ringing) Act(Icon.Phone, if (call.end != null) "End" else "Open", if (call.end != null) callRed else c.surfaceHigh, Modifier, k::hangUp)
        }
        if (call.ringing) Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(12.dp)) {
            Act(Icon.Phone, "Answer", callGreen, Modifier.weight(1f), k::answer)
            if (call.end != null) Act(Icon.Close, "Decline", callRed, Modifier.weight(1f), k::hangUp)
        }
    }
}
