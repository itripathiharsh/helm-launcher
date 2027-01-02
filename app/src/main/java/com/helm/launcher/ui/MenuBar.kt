package com.helm.launcher.ui

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.changedToDownIgnoreConsumed
import androidx.compose.ui.input.pointer.PointerId
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChanged
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import com.helm.launcher.data.DockPlace
import com.helm.launcher.data.HelmConfig
import com.helm.launcher.data.Side
import com.helm.launcher.data.Space
import com.helm.launcher.theme.CabinStyle
import com.helm.launcher.theme.HelmTheme
import com.helm.launcher.theme.LocalHelm
import com.helm.launcher.theme.LocalMotion
import com.helm.launcher.theme.PickStyle
import kotlin.math.abs

/** An edge of the screen the menu bar can stand on. */
internal enum class Edge { Top, Bottom, Left, Right; val upright get() = this == Left || this == Right }

/** Where the theme itself puts the menu bar. */
internal fun ownEdge(t: HelmTheme, config: HelmConfig, portrait: Boolean, h: Dp): Edge {
    val style = t.look.cabin
    val near = if (config.driverSide == Side.Left) Edge.Left else Edge.Right
    val far = if (config.driverSide == Side.Left) Edge.Right else Edge.Left
    return when {
        style == CabinStyle.Columns || style == CabinStyle.Panorama -> Edge.Top
        portrait -> Edge.Bottom
        style == CabinStyle.Console -> if (config.dockPlace == DockPlace.Bottom && h > 560.dp) Edge.Bottom else if (config.dockPlace == DockPlace.PassengerSide) far else near
        style == CabinStyle.Hero || style == CabinStyle.Sidebar || style == CabinStyle.Showroom -> near
        style == CabinStyle.Quad || style == CabinStyle.Tiles || style == CabinStyle.Triptych && t.look.pick == PickStyle.Stem -> far
        else -> Edge.Bottom
    }
}

/** The menu bar on one edge and everything else in the room that is left. */
@Composable
internal fun Beside(edge: Edge, w: Dp, h: Dp, rail: @Composable (Boolean, Modifier) -> Unit, content: @Composable () -> Unit) {
    val t = LocalHelm.current
    val gap = t.gap.dp
    val rim = if (t.look.pick == PickStyle.Flush) 0.dp else gap
    val high = if (h < 560.dp) 76.dp else 92.dp
    val wide = when {
        w < 960.dp || t.look.cabin != CabinStyle.Sidebar && t.look.cabin != CabinStyle.Tiles -> if (h < 560.dp) 80.dp else 92.dp
        else -> (w * 0.16f).coerceIn(160.dp, 230.dp)
    }
    @Composable fun Bar() {
        if (edge.upright) rail(true, Modifier.padding(top = rim, bottom = rim, start = if (edge == Edge.Left) rim else 0.dp, end = if (edge == Edge.Right) rim else 0.dp).width(wide).fillMaxHeight())
        else rail(false, Modifier.padding(start = rim, end = rim, top = if (edge == Edge.Top) rim else 0.dp, bottom = if (edge == Edge.Bottom) rim else 0.dp).fillMaxWidth().height(high))
    }
    if (edge.upright) Row(Modifier.fillMaxSize()) {
        if (edge == Edge.Left) Bar()
        Box(Modifier.weight(1f).fillMaxHeight()) { content() }
        if (edge == Edge.Right) Bar()
    } else Column(Modifier.fillMaxSize()) {
        if (edge == Edge.Top) Bar()
        Box(Modifier.weight(1f).fillMaxWidth()) { content() }
        if (edge == Edge.Bottom) Bar()
    }
}

/** The driver's own order of the keys, kept across themes. */
@Stable
internal class BarOrder(val may: () -> Boolean, val save: (List<String>) -> Unit) {
    /** A key is in the driver's hand, so nothing else may follow the finger. */
    var held = false
}

internal val LocalBarOrder = staticCompositionLocalOf<BarOrder?> { null }

/** Puts [this] into the driver's [order]. What the driver has never moved stays behind the key it normally follows. */
internal fun List<RailItem>.inOrder(order: List<String>): List<RailItem> {
    if (order.isEmpty()) return this
    val out = order.distinct().mapNotNull { n -> firstOrNull { it.title == n } }.toMutableList()
    forEachIndexed { i, it -> if (it !in out) out.add(if (i == 0) 0 else out.indexOf(this[i - 1]) + 1, it) }
    return out
}

/** The whole order after a move among the [seen] keys. A key that had no room on this bar keeps its place. */
internal fun moved(all: List<String>, seen: List<String>, from: Int, to: Int): List<String> {
    val now = seen.toMutableList().apply { add(to, removeAt(from)) }.iterator()
    return all.map { if (it in seen) now.next() else it }
}

/** The keys in a row. Press and hold takes one out, the others make room, and letting go leaves it there. */
@Composable
internal fun Keys(all: List<RailItem>, items: List<RailItem>, vertical: Boolean, space: Dp, live: Boolean, modifier: Modifier, face: @Composable (RailItem, Modifier) -> Unit) {
    val names = all.map { it.title }
    // Shown at once, until the saved order comes back.
    var mine by remember(names) { mutableStateOf<List<String>?>(null) }
    val row = mine?.let { m -> items.sortedBy { m.indexOf(it.title) } } ?: items
    val order = LocalBarOrder.current.takeIf { live }
    val c = LocalHelm.current
    val soft = LocalMotion.current
    val touch = LocalHapticFeedback.current
    var held by remember { mutableStateOf<String?>(null) }
    var to by remember { mutableIntStateOf(0) }
    var finger by remember { mutableFloatStateOf(0f) }
    var long by remember { mutableIntStateOf(0) }
    val gap = with(LocalDensity.current) { space.toPx() }
    val pitch = (long + gap) / items.size.coerceAtLeast(1)
    val from = row.indexOfFirst { it.title == held }
    val seen = if (from < 0) row else row.toMutableList().apply { add(to.coerceIn(indices), removeAt(from)) }

    val nowRow by rememberUpdatedState(row.map { it.title })
    val nowAll by rememberUpdatedState(mine ?: names)
    val nowPitch by rememberUpdatedState(pitch)
    val hand = if (order == null) Modifier else Modifier.pointerInput(order, vertical) {
        awaitEachGesture {
            val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
            fun along(p: Offset) = if (vertical) p.y else p.x
            fun slot(p: Offset) = (along(p) / nowPitch.coerceAtLeast(1f)).toInt().coerceIn(nowRow.indices)
            val left = withTimeoutOrNull(viewConfiguration.longPressTimeoutMillis) {
                while (true) {
                    val e = awaitPointerEvent(PointerEventPass.Initial).changes.firstOrNull { it.id == down.id }
                    if (e == null || !e.pressed || (e.position - down.position).getDistance() > viewConfiguration.touchSlop) break
                }
            }
            if (left != null || nowRow.size < 2 || !order.may()) return@awaitEachGesture
            val start = slot(down.position)
            try {
                to = start; finger = along(down.position); held = nowRow[start]; order.held = true
                touch.performHapticFeedback(HapticFeedbackType.LongPress)
                while (true) {
                    val e = awaitPointerEvent(PointerEventPass.Initial)
                    e.changes.forEach { it.consume() }
                    val p = e.changes.firstOrNull { it.id == down.id } ?: break
                    finger = along(p.position); to = slot(p.position)
                    if (!p.pressed) { if (to != start) { val next = moved(nowAll, nowRow, start, to); mine = next; order.save(next) }; break }
                }
            } finally { held = null; order.held = false }
        }
    }
    val body = modifier.onSizeChanged { long = if (vertical) it.height else it.width }.then(hand)
    @Composable fun One(i: Int, item: RailItem, m: Modifier) {
        val up = item.title == held
        // Whoever makes room glides there. Without a key in the hand nothing moves.
        val at by animateFloatAsState(i.toFloat(), if (soft && held != null && !up) tween(140) else snap(), label = "slot")
        face(item, m.zIndex(if (up) 1f else 0f).graphicsLayer {
            val off = if (up) finger - (i * nowPitch + (nowPitch - gap) / 2) else (at - i) * nowPitch
            if (vertical) translationY = off else translationX = off
            if (up) { scaleX = 1.12f; scaleY = 1.12f } else if (held != null) alpha = 0.6f
        }.then(if (up) Modifier.background(c.colors.primary.copy(alpha = 0.24f), c.smallShape) else Modifier))
    }
    if (vertical) Column(body, Arrangement.spacedBy(space)) { seen.forEachIndexed { i, it -> key(it.title) { One(i, it, Modifier.weight(1f).fillMaxWidth()) } } }
    else Row(body, Arrangement.spacedBy(space), Alignment.CenterVertically) { seen.forEachIndexed { i, it -> key(it.title) { One(i, it, Modifier.weight(1f).fillMaxHeight()) } } }
}

private val FAR = 90.dp
private val EDGE = 44.dp

/**
 * A finger sliding sideways opens the apps, and sliding again goes back. Whatever moves sideways by itself keeps the
 * finger: a song's position, a row of keys and the map, except where the finger starts at the very edge of the screen.
 */
@Composable
internal fun Modifier.slides(space: Space, onTouch: () -> Unit, onSlide: () -> Unit): Modifier {
    val order = LocalBarOrder.current
    val go by rememberUpdatedState(onSlide)
    val touch by rememberUpdatedState(onTouch)
    return pointerInput(space) {
        awaitEachGesture {
            val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
            touch()
            val edge = space == Space.Map && (down.position.x < EDGE.toPx() || down.position.x > size.width - EDGE.toPx())
            var mine = false
            while (true) {
                val e = awaitPointerEvent(if (edge) PointerEventPass.Initial else PointerEventPass.Final)
                val c = e.changes.firstOrNull { it.id == down.id }
                if (c == null || !c.pressed || e.changes.size > 1 || order?.held == true) return@awaitEachGesture
                // The touch itself doesn't count: every button takes that, before anyone knows whether it is a tap or a slide.
                if (c.changedToDownIgnoreConsumed()) continue
                // A key taken along by the finger is let go, but whoever follows the finger has it.
                if (!edge && c.isConsumed) return@awaitEachGesture
                if (!c.positionChanged()) continue
                val by = c.position - down.position
                if (!mine && abs(by.y) > viewConfiguration.touchSlop && abs(by.y) > abs(by.x)) return@awaitEachGesture
                if (abs(by.x) > viewConfiguration.touchSlop / 2 && abs(by.x) > 1.5f * abs(by.y)) mine = true
                // By twice the usual distance a row of keys has taken the finger. Nobody did, so a button below is no longer held.
                if (mine && (edge || abs(by.x) > viewConfiguration.touchSlop * 2)) c.consume()
                if (abs(by.x) > FAR.toPx() && abs(by.x) > 2f * abs(by.y)) { c.consume(); go(); rest(down.id); return@awaitEachGesture }
            }
        }
    }
}

/** The rest of this touch belongs to nobody. */
private suspend fun androidx.compose.ui.input.pointer.AwaitPointerEventScope.rest(id: PointerId) {
    while (true) {
        val e = awaitPointerEvent(PointerEventPass.Initial)
        e.changes.forEach { it.consume() }
        if (e.changes.none { it.id == id && it.pressed }) return
    }
}

/** On the board the pages turn first. Past the last one, the apps come. */
@Composable
internal fun rememberPastEnd(density: Density, onPast: () -> Unit): NestedScrollConnection {
    val go by rememberUpdatedState(onPast)
    return remember(density) {
        object : NestedScrollConnection {
            var far = 0f
            override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource): Offset {
                if (source != NestedScrollSource.UserInput || available.x == 0f && consumed.x == 0f) return Offset.Zero
                if (consumed.x != 0f || available.x > 0f) { far = 0f; return Offset.Zero }
                far += available.x
                if (far < -with(density) { FAR.toPx() }) { far = 0f; go() }
                return Offset.Zero
            }
            override suspend fun onPreFling(available: androidx.compose.ui.unit.Velocity): androidx.compose.ui.unit.Velocity { far = 0f; return super.onPreFling(available) }
        }
    }
}
