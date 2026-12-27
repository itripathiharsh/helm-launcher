package com.helm.launcher.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawOutline
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.helm.launcher.data.Words
import com.helm.launcher.theme.HelmTheme
import com.helm.launcher.theme.LocalHelm
import com.helm.launcher.theme.PickStyle
import com.helm.launcher.theme.face
import com.helm.launcher.theme.tileBody

/** One place the menu bar can take you to. */
internal class RailItem(val icon: Icon, val title: String, val on: Boolean = false, val badge: Boolean = false, val onClick: () -> Unit = {})

/** The menu bar in the theme's own material. [live] is false in the small pictures of the gallery, where nothing may catch a tap. */
@Composable
internal fun ThemedRail(items: List<RailItem>, vertical: Boolean, modifier: Modifier, live: Boolean = true, lead: (@Composable () -> Unit)? = null) {
    val t = LocalHelm.current
    val c = t.colors
    val pick = t.look.pick
    val body = when (pick) {
        PickStyle.Word -> modifier.drawBehind { drawRect(c.text, Offset(0f, size.height - 1.5f * density), Size(size.width, 1.5f * density)) }
        PickStyle.Block, PickStyle.Softkey -> modifier
        PickStyle.Key -> modifier.tileBody(t).padding(7.dp)
        PickStyle.Invert -> modifier.tileBody(t).padding(4.dp)
        else -> modifier.tileBody(t).padding(horizontal = 10.dp)
    }
    val space = when (pick) { PickStyle.Block -> 4.dp; PickStyle.Softkey -> 6.dp; PickStyle.Key -> 5.dp; else -> 0.dp }
    BoxWithConstraints(body) {
        val room = if (vertical) maxHeight / items.size else (maxWidth - if (lead != null) 118.dp else 0.dp) / items.size
        val high = maxHeight
        val named = if (vertical) room >= 84.dp else room >= 84.dp && maxHeight >= 74.dp
        val cells: @Composable (Modifier) -> Unit = { m -> items.forEachIndexed { i, it -> Cell(t, it, i, named, room, live, m) } }
        if (vertical) Column(Modifier.fillMaxSize(), Arrangement.spacedBy(space)) { cells(Modifier.weight(1f).fillMaxWidth()) }
        else Row(Modifier.fillMaxSize(), Arrangement.spacedBy(space), Alignment.CenterVertically) {
            if (lead != null) Box(Modifier.size(118.dp, high), Alignment.Center) { lead() }
            cells(Modifier.weight(1f).fillMaxHeight())
        }
    }
}

@Composable
private fun Cell(t: HelmTheme, item: RailItem, index: Int, named: Boolean, room: Dp, live: Boolean, modifier: Modifier) {
    val c = t.colors
    val on = item.on
    val base = (if (live) modifier.tap(item.title, onClick = item.onClick) else modifier).semantics { selected = on; contentDescription = Words.tr(item.title) }
    @Composable fun Face(tint: Color, label: Color, m: Modifier = Modifier, size: Dp = 34.dp) = Column(m, Arrangement.spacedBy(3.dp), Alignment.CenterHorizontally) {
        HelmIcon(item.icon, tint, size)
        if (named) HText(item.title, t.body(18.sp, label), align = TextAlign.Center)
    }
    Box(
        when (t.look.pick) {
            // A lamp under the glass comes on.
            PickStyle.Lamp -> base.drawBehind {
                if (!on) return@drawBehind
                val o = Offset(size.width / 2, size.height)
                drawRect(Brush.radialGradient(listOf(c.secondary.copy(alpha = 0.42f), Color.Transparent), o, size.width * 0.55f))
                drawRoundRect(c.secondary, Offset(o.x - 26 * density, size.height - 6 * density), Size(52 * density, 4 * density), CornerRadius(2 * density))
            }
            PickStyle.Glow -> base.padding(horizontal = 3.dp, vertical = 8.dp).drawBehind {
                if (!on) return@drawBehind
                val o = t.smallShape.createOutline(size, layoutDirection, this)
                drawOutline(o, c.primary.copy(alpha = 0.16f))
                for ((w, a) in listOf(9f to 0.12f, 5f to 0.25f, 2f to 1f)) drawOutline(o, c.primary, alpha = a, style = Stroke(w * density))
            }
            PickStyle.Word -> base.drawBehind { if (on) drawRect(c.primary, Offset(8 * density, 0f), Size(size.width - 16 * density, 6 * density)) }
            // The chosen key stays down, with its lamp lit.
            PickStyle.Key -> base.offset(y = if (on) 3.dp else 0.dp).face(if (on) lerp(c.surfaceHigh, Color.Black, 0.30f) else lerp(c.surfaceHigh, c.secondary, 0.12f)).drawBehind {
                val w = 26 * density
                val at = Offset((size.width - w) / 2, 6 * density)
                if (on) drawRoundRect(c.primary.copy(alpha = 0.30f), at - Offset(4 * density, 4 * density), Size(w + 8 * density, 12 * density), CornerRadius(6 * density))
                drawRoundRect(if (on) c.primary else Color.Black.copy(alpha = 0.55f), at, Size(w, 4 * density), CornerRadius(2 * density))
            }
            PickStyle.Softkey -> base.face(if (on) c.primary else c.surfaceHigh)
            PickStyle.Block -> base.background(if (on) Color.White else t.look.blocks.getOrElse(index) { c.surfaceHigh })
            else -> base.background(if (on) c.text else Color.Transparent)
        },
        Alignment.Center,
    ) {
        when (t.look.pick) {
            PickStyle.Lamp -> Face(if (on) c.text else c.muted, if (on) c.text else c.muted)
            PickStyle.Glow -> Face(if (on) c.primary else c.text, if (on) c.primary else c.muted)
            PickStyle.Word -> HText(item.title, t.title(if (room < 100.dp) 20.sp else 25.sp, if (on) c.primary else c.text), align = TextAlign.Center)
            PickStyle.Key -> Face(if (on) c.primary else c.text, if (on) c.primary else c.text, Modifier.padding(top = 8.dp), 32.dp)
            PickStyle.Softkey -> Face(if (on) c.onPrimary else c.text, if (on) c.onPrimary else c.text, size = 30.dp)
            PickStyle.Block -> Face(if (on) Color.Black else Color.White, if (on) Color.Black else Color.White, size = 36.dp)
            else -> Face(if (on) c.bg else c.text, if (on) c.bg else c.text)
        }
        if (item.badge) Spacer(Modifier.align(Alignment.TopCenter).padding(top = 9.dp).offset(x = if (t.look.pick == PickStyle.Word) 48.dp else 25.dp).size(14.dp).background(c.danger, CircleShape))
    }
}
