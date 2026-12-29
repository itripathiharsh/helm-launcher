package com.helm.launcher.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawOutline
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.helm.launcher.data.Words
import com.helm.launcher.theme.HelmTheme
import com.helm.launcher.theme.LocalHelm
import com.helm.launcher.theme.TileStyle
import com.helm.launcher.theme.face
import com.helm.launcher.theme.tileBody
import kotlin.math.ceil

/** The theme's own panel, for pages that are read: solid, and never the kind that is only an outline on nothing. */
@Composable
internal fun Modifier.pane(): Modifier {
    val t = LocalHelm.current
    return tileBody(t.readable(), lift = 0.35f)
}

internal fun HelmTheme.readable() = copy(tileOpacity = 1f, tile = if (tile == TileStyle.Bare) TileStyle.Glass else tile)

/** Things that belong together, on one panel, with a hairline between them. */
@Composable
fun Group(title: String? = null, modifier: Modifier = Modifier, trailing: @Composable () -> Unit = {}, content: @Composable () -> Unit) {
    val t = LocalHelm.current
    Column(modifier.fillMaxWidth().pane().padding(horizontal = 10.dp, vertical = 8.dp)) {
        if (title != null) Row(Modifier.fillMaxWidth().padding(start = 12.dp, end = 12.dp, top = 10.dp, bottom = 4.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
            HText(title, t.title(24.sp), Modifier.weight(1f)); trailing()
        }
        Lined(content = content)
    }
}

/** A column that rules a line between its rows, however many there are just now. */
@Composable
fun Lined(modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    val c = LocalHelm.current.colors
    var at by remember { mutableStateOf(emptyList<Int>()) }
    Layout(content, modifier.fillMaxWidth().drawBehind {
        val ink = c.text.copy(alpha = if (c.isLight) 0.12f else 0.10f)
        at.forEach { drawRect(ink, Offset(12.dp.toPx(), it.toFloat()), Size(size.width - 24.dp.toPx(), 1.dp.toPx())) }
    }) { list, box ->
        val rows = list.map { it.measure(box.copy(minHeight = 0)) }.filter { it.height > 0 }
        var y = 0
        val tops = rows.map { r -> y.also { y += r.height } }
        at = tops.drop(1)
        layout(box.maxWidth, y) { rows.forEachIndexed { i, r -> r.place(0, tops[i]) } }
    }
}

/** Two stacks side by side where there is room, one after the other where there isn't. */
@Composable
fun Halves(left: @Composable ColumnScope.() -> Unit, right: @Composable ColumnScope.() -> Unit) = BoxWithConstraints(Modifier.fillMaxWidth()) {
    if (maxWidth >= 820.dp) Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
        Column(Modifier.weight(1f), Arrangement.spacedBy(14.dp), content = left); Column(Modifier.weight(1f), Arrangement.spacedBy(14.dp), content = right)
    } else Column(verticalArrangement = Arrangement.spacedBy(14.dp)) { left(); right() }
}

/** A row that goes somewhere. All of it can be tapped; the word at its end says what happens. */
@Composable
fun Link(title: String, detail: String?, action: String, plain: Boolean = false, icon: Icon? = null, urgent: Boolean = false, onClick: () -> Unit) {
    val t = LocalHelm.current
    val c = t.colors
    SettingRow(title, detail, onClick = onClick, plain = plain) {
        val ink = if (urgent) c.danger else c.primary
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            if (icon != null) HelmIcon(icon, ink, 24.dp)
            HText(action, t.body(20.sp, ink)); HelmIcon(Icon.Forward, c.muted, 22.dp)
        }
    }
}

/** One of a few, in one joined piece. The names share its width, on as many lines as they need. */
@Composable
fun <T> Segments(options: List<Pair<T, String>>, chosen: T, modifier: Modifier = Modifier, icons: List<Icon>? = null, plain: Boolean = false, onPick: (T) -> Unit) = BoxWithConstraints(modifier.fillMaxWidth()) {
    val t = LocalHelm.current
    val c = t.colors
    val style = t.body(20.sp)
    val measurer = rememberTextMeasurer(16)
    val density = LocalDensity.current
    val names = options.map { if (plain) it.second else Words.tr(it.second) }
    val long = remember(names, style, density) { with(density) { names.map { measurer.measure(it, style, softWrap = false, maxLines = 1).size.width.toDp() + 22.dp } } }
    val room = maxWidth - 8.dp - 2.dp * (options.size - 1)
    val all = long.fold(0.dp) { a, b -> a + b }
    // Without room for everything, the pictures go before the line breaks.
    val pictures = icons?.takeIf { all + 34.dp * options.size <= room }
    val each = long.map { if (pictures != null) it + 34.dp else it }
    val widest = each.max()
    val even = widest * options.size <= room
    val fit = if (all <= room) options.size else (room / widest).toInt().coerceIn(1, options.size)
    // Four in two lines of two, not three and a lonely one.
    val cols = if (fit >= options.size) options.size else ceil(options.size / ceil(options.size / fit.toFloat())).toInt()
    Column(Modifier.fillMaxWidth().background(c.text.copy(alpha = if (c.isLight) 0.06f else 0.07f), t.smallShape).padding(4.dp), Arrangement.spacedBy(2.dp)) {
        options.indices.chunked(cols).forEach { line ->
            Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(2.dp)) {
                line.forEach { i ->
                    val (value, name) = options[i]
                    val on = value == chosen
                    val ink = if (on) c.onPrimary else c.text
                    Row(
                        Modifier.weight(if (even || cols < options.size) 1f else each[i].value).height(60.dp).tap(name) { onPick(value) }.face(if (on) c.primary else Color.Transparent).semantics { selected = on }.padding(horizontal = 8.dp),
                        Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally), Alignment.CenterVertically,
                    ) {
                        pictures?.get(i)?.let { HelmIcon(it, ink, 26.dp) }
                        Plain(names[i], t.body(20.sp, ink))
                    }
                }
            }
        }
    }
}

/** A question with its [Segments] under it. */
@Composable
fun <T> Pick(title: String?, options: List<Pair<T, String>>, chosen: T, detail: String? = null, icons: List<Icon>? = null, onPick: (T) -> Unit) = Column(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 12.dp), Arrangement.spacedBy(10.dp)) {
    val t = LocalHelm.current
    if (title != null) Column(verticalArrangement = Arrangement.spacedBy(2.dp)) { HText(title, t.body()); if (detail != null) HText(detail, t.label(), maxLines = 3) }
    Segments(options, chosen, icons = icons, onPick = onPick)
}

/** Less and more in one piece, with the value between them. */
@Composable
fun Steps(title: String, value: String, down: () -> Unit, up: () -> Unit, wide: Dp = 104.dp) {
    val t = LocalHelm.current
    val c = t.colors
    Row(Modifier.background(c.text.copy(alpha = if (c.isLight) 0.06f else 0.07f), t.smallShape), verticalAlignment = Alignment.CenterVertically) {
        IconButton(Icon.Minus, "$title: less", size = 66.dp, iconSize = 28.dp, onClick = down)
        HText(value, t.title(24.sp), Modifier.size(wide, 32.dp), align = TextAlign.Center)
        IconButton(Icon.Plus, "$title: more", size = 66.dp, iconSize = 28.dp, onClick = up)
    }
}

/** What a careful driver wants to know and everyone else can skip. */
@Composable
fun Fold(title: String, vararg text: String) {
    val t = LocalHelm.current
    var open by rememberSaveable(title) { mutableStateOf(false) }
    Column {
        SettingRow(title, null, onClick = { open = !open }) { HelmIcon(if (open) Icon.Minus else Icon.Plus, t.colors.muted, 26.dp) }
        if (open) Column(Modifier.padding(start = 12.dp, end = 12.dp, bottom = 14.dp), Arrangement.spacedBy(8.dp)) { text.forEach { HText(it, t.label(), maxLines = 8) } }
    }
}

/** How much of something is done: a ring with the count in it. */
@Composable
fun CountRing(done: Int, of: Int, size: Dp, modifier: Modifier = Modifier) {
    val t = LocalHelm.current
    val c = t.colors
    Box(modifier.size(size).semantics { contentDescription = "$done / $of" }.drawBehind {
        val w = size.toPx() * 0.075f
        val gap = 360f / of
        for (i in 0 until of) drawArc(if (i < done) c.primary else c.text.copy(alpha = 0.14f), -90f + gap * i + 5f, gap - 10f, false, Offset(w / 2, w / 2), Size(this.size.width - w, this.size.height - w), style = Stroke(w, cap = StrokeCap.Round))
    }, Alignment.Center) { Plain("$done", t.number((size.value * 0.40f).sp)) }
}

/** A line in the theme's material, for a scale without a finger on it. */
internal fun androidx.compose.ui.graphics.drawscope.DrawScope.outlineOf(t: HelmTheme, color: Color, wide: Float) =
    drawOutline(t.smallShape.createOutline(size, layoutDirection, this), color, style = Stroke(wide))
