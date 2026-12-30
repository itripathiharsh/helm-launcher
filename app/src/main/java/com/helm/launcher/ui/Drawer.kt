package com.helm.launcher.ui

import com.helm.launcher.data.Words
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.runtime.snapshotFlow
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.helm.launcher.system.AppInfo
import com.helm.launcher.theme.face
import com.helm.launcher.theme.LocalHelm
import com.helm.launcher.theme.tileBody

/** Bar shared by every full-screen panel: Back is always in the same corner. */
@Composable
fun PanelHeader(title: String, onBack: () -> Unit, trailing: @Composable () -> Unit = {}) {
    val t = LocalHelm.current
    Row(Modifier.fillMaxWidth().height(84.dp), Arrangement.spacedBy(16.dp), Alignment.CenterVertically) {
        IconButton(Icon.Back, "Back", onClick = onBack)
        HText(title, t.title(32.sp), Modifier.weight(1f))
        trailing()
    }
}

@Composable
fun AppsSpace(k: Cockpit, apps: List<AppInfo>, hidden: Set<String>, moving: Boolean, onMenu: (AppInfo) -> Unit, modifier: Modifier = Modifier) {
    val t = LocalHelm.current
    var query by remember { mutableStateOf("") }
    var searching by remember { mutableStateOf(false) }
    if (moving && searching) { searching = false; query = "" }
    val shown = remember(apps, hidden, query) {
        val q = query.trim()
        apps.filter { a -> if (q.isEmpty()) a.key !in hidden else a.label.contains(q, ignoreCase = true) }
    }
    val pinned = k.dockApps
    val grid = rememberLazyGridState()
    // Next time it starts at the top again, without the last search.
    val seen = LocalShown.current
    LaunchedEffect(seen) { snapshotFlow { seen.value }.collect { if (!it) { searching = false; query = ""; grid.scrollToItem(0) } } }
    Column(modifier.fillMaxSize().tileBody(t).padding(horizontal = 16.dp).imePadding()) {
        Row(Modifier.fillMaxWidth().height(88.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
            if (searching) TextEntry(query, "Search apps", Modifier.weight(1f), focus = true) { query = it } else HText("Apps", t.title(32.sp), Modifier.weight(1f).padding(start = 10.dp))
            IconButton(if (searching) Icon.Close else Icon.Search, if (searching) "Stop searching" else if (moving) "Search is available when parked" else "Search", enabled = !moving) {
                searching = !searching; query = ""
            }
        }
        if (shown.isEmpty()) Box(Modifier.fillMaxSize(), Alignment.Center) { HText(if (query.isBlank()) "Loading apps" else "No app called \"$query\"", t.body(color = t.colors.muted)) }
        else LazyVerticalGrid(
            GridCells.Adaptive(142.dp), Modifier.fillMaxSize(), grid, contentPadding = PaddingValues(bottom = 24.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            if (query.isBlank() && pinned.isNotEmpty()) {
                item(span = { GridItemSpan(maxLineSpan) }) { Label("Pinned", Modifier.padding(start = 10.dp)) }
                items(pinned, key = { "pin " + it.key }, contentType = { 0 }) { AppCell(k, it, true, onMenu) }
                item(span = { GridItemSpan(maxLineSpan) }) { Label("All apps", Modifier.padding(start = 10.dp, top = 10.dp)) }
            }
            items(shown, key = { it.key }, contentType = { 0 }) { AppCell(k, it, false, onMenu) }
        }
    }
}

@Composable
private fun AppCell(k: Cockpit, app: AppInfo, raised: Boolean, onMenu: (AppInfo) -> Unit) {
    val t = LocalHelm.current
    Column(
        Modifier.fillMaxWidth().height(146.dp).tap(app.label, onLong = { onMenu(app) }) { k.launch(app) }
            .face(if (raised) t.colors.surfaceHigh.copy(alpha = 0.6f) else t.colors.surfaceHigh.copy(alpha = 0f)).padding(8.dp),
        Arrangement.spacedBy(10.dp, Alignment.CenterVertically), Alignment.CenterHorizontally,
    ) {
        AppIcon(app, 76.dp, k)
        Plain(app.label, t.body(19.sp))
    }
}

@Composable
fun TextEntry(value: String, hint: String, modifier: Modifier = Modifier, focus: Boolean = false, digits: Boolean = false, onChange: (String) -> Unit) {
    val t = LocalHelm.current
    val c = t.colors
    val requester = remember { FocusRequester() }
    if (focus) LaunchedEffect(Unit) { runCatching { requester.requestFocus() } }
    BasicTextField(
        value, onChange, modifier.heightIn(min = 68.dp).focusRequester(requester).semantics { contentDescription = Words.tr(hint) },
        textStyle = t.body(24.sp), singleLine = true, cursorBrush = SolidColor(c.primary), keyboardOptions = KeyboardOptions(keyboardType = if (digits) KeyboardType.Decimal else KeyboardType.Text, imeAction = ImeAction.Done),
        decorationBox = { field ->
            Box(Modifier.face(c.surfaceHigh).padding(horizontal = 20.dp, vertical = 16.dp), Alignment.CenterStart) {
                if (value.isEmpty()) HText(hint, t.body(24.sp, c.muted))
                field()
            }
        },
    )
}

/** Centre dialog. Drawn in the same window, so it opens instantly and never fights the system bars. */
@Composable
fun Sheet(title: String, onClose: () -> Unit, detail: String? = null, wide: Boolean = false, plain: Boolean = false, content: @Composable ColumnScope.() -> Unit) {
    val t = LocalHelm.current
    BackHandler(onBack = onClose)
    BoxWithConstraints(
        Modifier.fillMaxSize().background(t.colors.bg.copy(alpha = 0.78f)).pointerInput(Unit) { detectTapGestures { onClose() } }.padding(24.dp).imePadding(),
        Alignment.Center,
    ) {
        val solid = t.copy(tileOpacity = 1f, tile = if (t.tile == com.helm.launcher.theme.TileStyle.Bare) com.helm.launcher.theme.TileStyle.Glass else t.tile)
        Column(
            Modifier.widthIn(max = if (wide) 980.dp else 620.dp).fillMaxWidth().heightIn(max = maxHeight).tileBody(solid)
                .pointerInput(Unit) { detectTapGestures { } }.padding(24.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    if (plain) Plain(title, t.title(28.sp), maxLines = 2) else HText(title, t.title(28.sp), maxLines = 2)
                    if (detail != null) HText(detail, t.label(20.sp), maxLines = 4)
                }
                IconButton(Icon.Close, "Close", onClick = onClose)
            }
            Spacer(Modifier.height(12.dp))
            Column(Modifier.weight(1f, false).verticalScroll(rememberScrollState()), Arrangement.spacedBy(8.dp), content = content)
        }
    }
}

@Composable
fun MenuRow(icon: Icon, text: String, danger: Boolean = false, onClick: () -> Unit) {
    val t = LocalHelm.current
    val ink = if (danger) t.colors.danger else t.colors.text
    Row(Modifier.fillMaxWidth().heightIn(min = 76.dp).tap(text, onClick = onClick).padding(horizontal = 12.dp), Arrangement.spacedBy(20.dp), Alignment.CenterVertically) {
        HelmIcon(icon, ink, 32.dp); HText(text, t.body(color = ink))
    }
}
