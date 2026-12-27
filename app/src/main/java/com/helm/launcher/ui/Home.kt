package com.helm.launcher.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PagerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import com.helm.launcher.data.DockPlace
import com.helm.launcher.data.FormFactor
import com.helm.launcher.data.GridEngine
import com.helm.launcher.data.Page
import com.helm.launcher.data.Side
import com.helm.launcher.data.Tile
import com.helm.launcher.theme.LocalHelm
import com.helm.launcher.theme.tileBody
import kotlin.math.roundToInt

/** Things only the home screen itself triggers. */
interface HomeActions {
    fun openApps()
    fun openSettings()
    fun startEditing()
    fun stopEditing()
    fun addWidget()
    fun addPage()
    fun removePage(index: Int)
    fun undo()
    fun changePage(index: Int, change: (Page) -> Page?)
    fun dockMenu(key: String)
}

@Composable
fun HomeScreen(
    k: Cockpit, pages: List<Page>, form: FormFactor, pager: PagerState, editing: Boolean, canUndo: Boolean, actions: HomeActions, modifier: Modifier = Modifier,
) {
    val t = LocalHelm.current
    val gap = t.gap.dp
    val content: @Composable (Modifier) -> Unit = { m ->
        Column(m) {
            HorizontalPager(pager, Modifier.weight(1f).fillMaxWidth(), beyondViewportPageCount = 1, pageSpacing = gap, userScrollEnabled = !editing) { i ->
                val page = pages.getOrNull(i) ?: Page()
                if (editing) EditablePage(k, page, form, actions, i) else LivePage(k, page, form, actions)
            }
            if (editing) EditBar(pages.size, pager.currentPage, canUndo, actions)
            else if (pages.size > 1) PageDots(pages.size) { pager.currentPage + pager.currentPageOffsetFraction }
        }
    }
    val side = when {
        form == FormFactor.Portrait || k.config.dockPlace == DockPlace.Bottom -> null
        k.config.dockPlace == DockPlace.DriverSide -> k.config.driverSide
        else -> if (k.config.driverSide == Side.Left) Side.Right else Side.Left
    }
    if (editing) return content(modifier.fillMaxSize().padding(gap))
    if (side == null) Column(modifier.fillMaxSize().padding(gap)) {
        content(Modifier.weight(1f).fillMaxWidth())
        Dock(k, false, actions, Modifier.fillMaxWidth().height(100.dp))
    } else Row(modifier.fillMaxSize().padding(gap), Arrangement.spacedBy(gap)) {
        if (side == Side.Left) Dock(k, true, actions, Modifier.width(104.dp).fillMaxHeight())
        content(Modifier.weight(1f).fillMaxHeight())
        if (side == Side.Right) Dock(k, true, actions, Modifier.width(104.dp).fillMaxHeight())
    }
}

@Composable
private fun PageDots(count: Int, position: () -> Float) {
    val c = LocalHelm.current.colors
    Spacer(Modifier.fillMaxWidth().height(18.dp).drawBehind {
        val dot = 7.dp.toPx()
        val step = 20.dp.toPx()
        val x0 = size.width / 2 - step * (count - 1) / 2
        val y = size.height - dot
        for (i in 0 until count) drawCircle(c.outline, dot / 2, Offset(x0 + i * step, y))
        val x = x0 + position().coerceIn(0f, count - 1f) * step
        drawRoundRect(c.primary, Offset(x - dot * 1.1f, y - dot / 2), Size(dot * 2.2f, dot), CornerRadius(dot / 2))
    })
}

@Composable
private fun Dock(k: Cockpit, vertical: Boolean, actions: HomeActions, modifier: Modifier) = BoxWithConstraints(modifier.tileBody(LocalHelm.current).padding(8.dp)) {
    val t = LocalHelm.current
    // Short screens show fewer apps rather than smaller buttons.
    val slots = ((if (vertical) maxHeight else maxWidth) / Touch).toInt()
    val size = minOf(if (vertical) maxHeight / slots.coerceAtLeast(1) else 84.dp, 80.dp, if (vertical) maxWidth else maxHeight)
    val items: @Composable () -> Unit = {
        IconButton(Icon.Apps, "All apps", size = size, iconSize = 40.dp, filled = true, onClick = actions::openApps)
        k.dockApps.take((slots - 2).coerceIn(0, if (vertical) 6 else 8)).forEach { app ->
            key(app.key) { Box(Modifier.size(size).tap(app.label, onLong = { actions.dockMenu(app.key) }) { k.launch(app) }, Alignment.Center) { AppIcon(app, 58.dp, k) } }
        }
        IconButton(Icon.Settings, "Settings", size = size, tint = t.colors.muted, onClick = actions::openSettings)
    }
    if (vertical) Column(Modifier.fillMaxSize(), Arrangement.SpaceBetween, Alignment.CenterHorizontally) { items() }
    else Row(Modifier.fillMaxSize(), Arrangement.SpaceEvenly, Alignment.CenterVertically) { items() }
}

@Stable
private class Cells(val w: Float, val h: Float, val gap: Float, form: FormFactor) {
    val cw = (w - gap * (form.cols - 1)) / form.cols
    val ch = (h - gap * (form.rows - 1)) / form.rows
    fun x(c: Int) = c * (cw + gap)
    fun y(r: Int) = r * (ch + gap)
    fun width(n: Int) = n * cw + (n - 1) * gap
    fun height(n: Int) = n * ch + (n - 1) * gap
}

/** Places tiles by grid cell. Rounded from both edges so neighbouring gaps never differ by a pixel. */
@Composable
fun TileGrid(page: Page, form: FormFactor, modifier: Modifier = Modifier, tile: @Composable (Tile) -> Unit) {
    val gap = LocalHelm.current.gap.dp
    Layout({ page.tiles.forEach { key(it.id) { Box { tile(it) } } } }, modifier.fillMaxSize()) { measurables, c ->
        val g = Cells(c.maxWidth.toFloat(), c.maxHeight.toFloat(), gap.toPx(), form)
        val placed = measurables.mapIndexed { i, m ->
            val s = page.tiles[i]
            val x = g.x(s.x).roundToInt()
            val y = g.y(s.y).roundToInt()
            val w = (g.x(s.x) + g.width(s.w)).roundToInt() - x
            val h = (g.y(s.y) + g.height(s.h)).roundToInt() - y
            m.measure(Constraints.fixed(w.coerceAtLeast(0), h.coerceAtLeast(0))) to IntOffset(x, y)
        }
        layout(c.maxWidth, c.maxHeight) { placed.forEach { (p, o) -> p.place(o) } }
    }
}

@Composable
private fun LivePage(k: Cockpit, page: Page, form: FormFactor, actions: HomeActions) {
    val t = LocalHelm.current
    val hold by rememberUpdatedState(actions::startEditing)
    Box(Modifier.fillMaxSize().pointerInput(Unit) { detectTapGestures(onLongPress = { hold() }) }) {
        if (page.tiles.isEmpty()) Column(Modifier.align(Alignment.Center), Arrangement.spacedBy(16.dp), Alignment.CenterHorizontally) {
            HText("This page is empty", t.title())
            PillButton("Add widgets", icon = Icon.Plus, primary = true, onClick = actions::startEditing)
        }
        TileGrid(page, form) { tile -> Box(Modifier.fillMaxSize().tileBody(t).clip(t.shape)) { Widget(tile, k) } }
    }
}

private enum class Grab { Move, Resize }

@Composable
private fun EditablePage(k: Cockpit, page: Page, form: FormFactor, actions: HomeActions, index: Int) {
    val t = LocalHelm.current
    val c = t.colors
    var held by remember { mutableStateOf<Int?>(null) }
    var grab by remember { mutableStateOf(Grab.Move) }
    var drag by remember { mutableStateOf(Offset.Zero) }
    var refused by remember { mutableStateOf(false) }
    var area by remember { mutableStateOf(Size.Zero) }
    val gapPx = with(LocalDensity.current) { t.gap.dp.toPx() }
    val current by rememberUpdatedState(page)

    fun target(tile: Tile): Tile {
        val g = Cells(area.width, area.height, gapPx, form)
        val dx = (drag.x / (g.cw + g.gap)).roundToInt()
        val dy = (drag.y / (g.ch + g.gap)).roundToInt()
        return if (grab == Grab.Move) tile.copy(x = (tile.x + dx).coerceIn(0, form.cols - tile.w), y = (tile.y + dy).coerceIn(0, form.rows - tile.h))
        else GridEngine.resize(current, tile.id, tile.w + dx, tile.h + dy, form).tiles.first { it.id == tile.id }
    }

    fun drop() {
        val tile = current.tiles.firstOrNull { it.id == held }
        if (tile != null) {
            val to = target(tile)
            if (to != tile) {
                refused = false
                actions.changePage(index) { p ->
                    (if (grab == Grab.Move) GridEngine.place(p, to, form) else GridEngine.resize(p, tile.id, to.w, to.h, form)).also { refused = it == null }
                }
            }
        }
        held = null
        drag = Offset.Zero
    }

    Box(
        Modifier.fillMaxSize().drawBehind {
            area = size
            val g = Cells(size.width, size.height, gapPx, form)
            val dash = Stroke(1.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(6.dp.toPx(), 6.dp.toPx())))
            for (x in 0 until form.cols) for (y in 0 until form.rows)
                drawRoundRect(c.outline.copy(alpha = 0.35f), Offset(g.x(x), g.y(y)), Size(g.cw, g.ch), CornerRadius(6.dp.toPx()), dash)
            current.tiles.firstOrNull { it.id == held }?.let { target(it) }?.let { to ->
                drawRoundRect(c.primary.copy(alpha = 0.35f), Offset(g.x(to.x), g.y(to.y)), Size(g.width(to.w), g.height(to.h)), CornerRadius(12.dp.toPx()))
            }
        },
    ) {
        TileGrid(page, form) { tile ->
            val mine = held == tile.id
            fun dragging(mode: Grab): Modifier = Modifier.pointerInput(tile.id, mode, form) {
                detectDragGestures(
                    onDragStart = { grab = mode; held = tile.id; drag = Offset.Zero },
                    onDragEnd = { drop() }, onDragCancel = { held = null; drag = Offset.Zero },
                ) { change, by -> change.consume(); drag += by }
            }
            Box(
                Modifier.fillMaxSize().zIndex(if (mine) 1f else 0f)
                    .graphicsLayer {
                        if (held == tile.id && grab == Grab.Move) { translationX = drag.x; translationY = drag.y; scaleX = 1.02f; scaleY = 1.02f; alpha = 0.9f }
                    }.tileBody(t, highlighted = mine),
            ) {
                Box(Modifier.fillMaxSize().clip(t.shape)) { Widget(tile, k) }
                // Sits on top so the widget underneath can't be pressed while arranging.
                Box(Modifier.fillMaxSize().then(dragging(Grab.Move)).background(c.bg.copy(alpha = 0.62f), t.shape), Alignment.Center) {
                    // Centred in what the two handles leave free.
                    HText(tile.type.title, t.body(20.sp), Modifier.padding(end = 60.dp).background(c.surfaceHigh, t.smallShape).padding(horizontal = 12.dp, vertical = 8.dp))
                }
                IconButton(Icon.Close, "Remove ${tile.type.title}", Modifier.align(Alignment.TopEnd), size = 56.dp, iconSize = 26.dp, fill = c.surfaceHigh, tint = c.danger) {
                    actions.changePage(index) { GridEngine.remove(it, tile.id) }
                }
                Box(Modifier.align(Alignment.BottomEnd).size(60.dp).then(dragging(Grab.Resize)).background(c.primary, t.smallShape), Alignment.Center) {
                    HelmIcon(Icon.Resize, c.onPrimary, 28.dp, description = "Drag to resize ${tile.type.title}")
                }
            }
        }
        if (refused) Box(Modifier.align(Alignment.TopCenter).background(c.surfaceHigh, t.smallShape).padding(16.dp)) { HText("No room there. Shrink or remove something first.", t.body(20.sp)) }
    }
}

@Composable
private fun EditBar(pageCount: Int, page: Int, canUndo: Boolean, actions: HomeActions) = BoxWithConstraints(Modifier.fillMaxWidth().padding(top = 12.dp)) {
    val quiet = LocalHelm.current.colors.surfaceHigh
    val short = maxWidth < 900.dp
    Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
        PillButton(if (short) "Widget" else "Add widget", icon = Icon.Plus, onClick = actions::addWidget)
        if (pageCount < 5) PillButton(if (short) "Page" else "Add page", icon = Icon.Plus, onClick = actions::addPage)
        IconButton(Icon.Undo, "Undo", enabled = canUndo, fill = quiet, onClick = actions::undo)
        if (pageCount > 1) {
            if (short) IconButton(Icon.Trash, "Delete page", fill = quiet, tint = LocalHelm.current.colors.danger) { actions.removePage(page) }
            else PillButton("Delete page", danger = true) { actions.removePage(page) }
        }
        Spacer(Modifier.weight(1f))
        PillButton("Done", icon = Icon.Check, primary = true, onClick = actions::stopEditing)
    }
}
