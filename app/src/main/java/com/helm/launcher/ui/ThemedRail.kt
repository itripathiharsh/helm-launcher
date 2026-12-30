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
import com.helm.launcher.theme.CornerStyle
import com.helm.launcher.theme.HelmShape
import com.helm.launcher.theme.PickStyle
import com.helm.launcher.theme.face
import com.helm.launcher.theme.tileBody

/** One place the menu bar can take you to. */
internal class RailItem(val icon: Icon, val title: String, val on: Boolean = false, val badge: Boolean = false, /** Left out where the keys would get too small to hit. */ val spare: Boolean = false, /** Its place before the driver moved anything, for bars that give every key a colour. */ val home: Int = 0, val onClick: () -> Unit = {})

/** What fits on a bar this [long], with keys no finger misses. */
internal fun List<RailItem>.fitting(long: Dp) = if (long / size >= 72.dp) this else filterNot { it.spare }

/** The menu bar in the theme's own material. [live] is false in the small pictures of the gallery, where nothing may catch a tap. */
@Composable
internal fun ThemedRail(all: List<RailItem>, vertical: Boolean, modifier: Modifier, live: Boolean = true, lead: (@Composable () -> Unit)? = null) {
    val t = LocalHelm.current
    val c = t.colors
    val pick = t.look.pick
    val body = when (pick) {
        PickStyle.Word -> modifier.drawBehind { drawRect(c.text, Offset(0f, size.height - 1.5f * density), Size(size.width, 1.5f * density)) }
        PickStyle.Block, PickStyle.Softkey, PickStyle.Round, PickStyle.Tile, PickStyle.Gear, PickStyle.Bare, PickStyle.Tab -> modifier
        // Black from edge to edge.
        PickStyle.Flush -> modifier.drawBehind { drawRect(Color(0xFF050506)); if (!vertical) drawRect(Color.White.copy(alpha = 0.08f), size = Size(size.width, density)) }
        PickStyle.Float, PickStyle.Tint -> modifier.tileBody(t.copy(radius = 99f)).padding(horizontal = if (vertical) 4.dp else 18.dp, vertical = if (vertical) 18.dp else 2.dp)
        PickStyle.Dock -> modifier.tileBody(t.copy(radius = 34f)).padding(horizontal = 14.dp, vertical = 4.dp)
        PickStyle.Soft -> modifier.tileBody(t.copy(radius = 28f)).padding(horizontal = 8.dp, vertical = 6.dp)
        PickStyle.Ring -> modifier.tileBody(t).padding(4.dp)
        PickStyle.Pill -> modifier.tileBody(t.copy(radius = 99f)).padding(if (vertical) 8.dp else 7.dp)
        PickStyle.Stem, PickStyle.Rows, PickStyle.Underline -> modifier.tileBody(t).then(if (vertical) Modifier.padding(horizontal = 6.dp) else Modifier.padding(6.dp))
        // Only a line of metal under it.
        PickStyle.Hair -> modifier.drawBehind {
            if (vertical) drawRect(Brush.verticalGradient(listOf(Color.Transparent, c.primary.copy(alpha = 0.6f), Color.Transparent)), Offset(size.width - density, 0f), Size(density, size.height))
            else drawRect(Brush.horizontalGradient(listOf(Color.Transparent, c.primary.copy(alpha = 0.6f), Color.Transparent)), Offset(0f, size.height - density), Size(size.width, density))
        }
        PickStyle.Key -> modifier.tileBody(t).padding(7.dp)
        PickStyle.Invert -> modifier.tileBody(t).padding(4.dp)
        else -> modifier.tileBody(t).padding(horizontal = 10.dp)
    }
    val space = when (pick) { PickStyle.Block -> 4.dp; PickStyle.Softkey -> 6.dp; PickStyle.Key -> 5.dp; PickStyle.Tile, PickStyle.Round -> 8.dp; PickStyle.Pill, PickStyle.Underline, PickStyle.Soft -> 2.dp; PickStyle.Tab -> 6.dp; else -> 0.dp }
    BoxWithConstraints(body) {
        val items = all.fitting(if (vertical) maxHeight else maxWidth - if (lead != null) 118.dp else 0.dp)
        val room = if (vertical) maxHeight / items.size else (maxWidth - if (lead != null) 118.dp else 0.dp) / items.size
        val high = maxHeight
        val named = if (vertical) room >= 84.dp && maxWidth >= 84.dp else room >= 84.dp && maxHeight >= (if (pick == PickStyle.Pill || pick == PickStyle.Underline || pick == PickStyle.Soft) 62.dp else 74.dp)
        // Wide enough down the side for the name to stand next to its picture.
        val words = named && pick != PickStyle.Gear && pick != PickStyle.Ring
        val rows = vertical && pick == PickStyle.Rows && maxWidth >= 130.dp
        val cells: @Composable (Modifier) -> Unit = { m -> Keys(all, items, vertical, space, live, m) { it, key -> Cell(t, it, it.home, words, room, live, key, rows, vertical) } }
        if (vertical) cells(Modifier.fillMaxSize())
        else Row(Modifier.fillMaxSize(), Arrangement.spacedBy(space), Alignment.CenterVertically) {
            if (lead != null) Box(Modifier.size(118.dp, high), Alignment.Center) { lead() }
            cells(Modifier.weight(1f).fillMaxHeight())
        }
    }
}

@Composable
private fun Cell(t: HelmTheme, item: RailItem, index: Int, named: Boolean, room: Dp, live: Boolean, modifier: Modifier, rows: Boolean = false, vertical: Boolean = false) {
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
            // A raised card with a line of light under the picture.
            PickStyle.Underline -> base.then(if (on) Modifier.face(c.surfaceHigh) else Modifier).drawBehind {
                if (!on) return@drawBehind
                drawRect(Brush.radialGradient(listOf(c.primary.copy(alpha = 0.14f), Color.Transparent), Offset(size.width / 2, size.height * 0.4f), size.width * 0.5f))
                drawRoundRect(c.primary, Offset(size.width / 2 - 20 * density, size.height - 6 * density), Size(40 * density, 4 * density), CornerRadius(2 * density))
            }
            PickStyle.Pill -> base.then(if (on) Modifier.face(c.primary, HelmShape(CornerStyle.Round, 99f)) else Modifier)
            // A lamp behind the picture, and a stem of light at the edge.
            PickStyle.Stem -> base.drawBehind {
                if (!on) return@drawBehind
                val o = Offset(size.width / 2, size.height / 2)
                val r = size.minDimension * 0.62f
                drawCircle(Brush.radialGradient(listOf(c.primary.copy(alpha = 0.34f), Color.Transparent), o, r), r, o)
                if (vertical) drawRoundRect(c.primary, Offset(-2 * density, size.height * 0.26f), Size(4 * density, size.height * 0.48f), CornerRadius(2 * density))
                else drawRoundRect(c.primary, Offset(size.width * 0.32f, size.height - 3 * density), Size(size.width * 0.36f, 4 * density), CornerRadius(2 * density))
            }
            PickStyle.Round -> base
            PickStyle.Tile -> base.tileBody(t).then(if (on) Modifier.background(c.text, t.shape) else Modifier)
            PickStyle.Rows -> base.drawBehind {
                if (!on) drawRect(c.text.copy(alpha = 0.07f), Offset(8 * density, size.height - density), Size((size.width - 16 * density).coerceAtLeast(0f), density))
                else {
                    val way = listOf(c.primary.copy(alpha = 0.34f), c.primary.copy(alpha = 0.03f))
                    drawRoundRect(if (vertical) Brush.horizontalGradient(way) else Brush.verticalGradient(way.reversed()), cornerRadius = CornerRadius(t.radius.coerceAtMost(12f) * density))
                    if (vertical) drawRoundRect(c.primary, Offset(0f, size.height * 0.20f), Size(4 * density, size.height * 0.60f), CornerRadius(2 * density))
                    else drawRoundRect(c.primary, Offset(size.width * 0.25f, size.height - 4 * density), Size(size.width * 0.50f, 4 * density), CornerRadius(2 * density))
                }
            }
            PickStyle.Hair -> base.drawBehind {
                if (!on) return@drawBehind
                val fade = listOf(Color.Transparent, c.primary, lerp(c.primary, Color.White, 0.6f), c.primary, Color.Transparent)
                drawRect(Brush.verticalGradient(listOf(Color.Transparent, c.primary.copy(alpha = 0.26f))))
                drawRect(Brush.horizontalGradient(fade), Offset(0f, size.height - 3 * density), Size(size.width, 3 * density))
                drawRect(Brush.horizontalGradient(fade), Offset(0f, 0f), Size(size.width, density), alpha = 0.6f)
            }
            // The chosen place sits in a dark square, as the gear does on an instrument panel.
            PickStyle.Gear -> base.drawBehind {
                if (!on) return@drawBehind
                val d = minOf(size.width, size.height) * 0.80f
                drawRoundRect(lerp(c.surfaceHigh, Color.White, 0.05f), Offset((size.width - d) / 2, (size.height - d) / 2), Size(d, d), CornerRadius(d * 0.26f))
            }
            PickStyle.Bare -> base
            // Cut into the edge of the panel next to it.
            PickStyle.Tab -> base.drawBehind {
                if (!on) return@drawBehind
                val r = CornerRadius(16 * density)
                if (vertical) { drawRoundRect(c.surfaceHigh, Offset(8 * density, 0f), Size(size.width - 8 * density, size.height), r); drawRect(c.surfaceHigh, Offset(size.width / 2, 0f), Size(size.width / 2, size.height)) }
                else drawRoundRect(c.surfaceHigh, Offset(4 * density, 2 * density), Size(size.width - 8 * density, size.height - 4 * density), r)
            }
            PickStyle.Flush -> base.drawBehind {
                if (!on) return@drawBehind
                drawRect(Brush.verticalGradient(listOf(Color.Transparent, c.primary.copy(alpha = 0.20f))))
                if (vertical) drawRect(c.primary, Offset(0f, size.height * 0.2f), Size(4 * density, size.height * 0.6f))
                else drawRoundRect(c.primary, Offset(size.width / 2 - 30 * density, size.height - 5 * density), Size(60 * density, 5 * density), CornerRadius(2 * density))
            }
            PickStyle.Dock, PickStyle.Float -> base
            PickStyle.Tint -> base.drawBehind {
                if (!on) return@drawBehind
                val own = t.look.blocks.getOrElse(index) { c.primary }
                val d = minOf(size.width, size.height) * 0.84f
                drawRoundRect(own.copy(alpha = 0.20f), Offset((size.width - d * 1.25f) / 2, (size.height - d) / 2), Size(d * 1.25f, d), CornerRadius(d / 2))
            }
            PickStyle.Soft -> base.then(if (on) Modifier.background(lerp(c.surface, c.primary, if (c.isLight) 0.11f else 0.22f), HelmShape(CornerStyle.Round, 20f)) else Modifier)
            PickStyle.Ring -> base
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
            PickStyle.Underline -> Face(if (on) c.primary else c.text, if (on) c.primary else c.muted, Modifier.padding(bottom = 3.dp))
            PickStyle.Pill -> Face(if (on) c.onPrimary else c.text, if (on) c.onPrimary else c.muted, size = 30.dp)
            PickStyle.Stem, PickStyle.Hair -> Face(if (on) c.primary else c.text, if (on) c.primary else c.muted)
            PickStyle.Tile -> Face(if (on) c.bg else c.text, if (on) c.bg else c.muted, size = 32.dp)
            PickStyle.Round -> BoxWithConstraints(Modifier.fillMaxSize(), Alignment.Center) {
                val d = minOf(maxWidth, maxHeight) - 4.dp
                Box(Modifier.size(d).face(if (on) c.primary else c.surfaceHigh, CircleShape), Alignment.Center) { HelmIcon(item.icon, if (on) c.onPrimary else c.text, d * 0.46f) }
            }
            PickStyle.Gear -> Face(if (on) c.text else c.muted, c.text, size = 32.dp)
            PickStyle.Bare -> Face(if (on) c.primary else c.muted, if (on) c.primary else c.muted, size = if (on) 38.dp else 34.dp)
            PickStyle.Tab -> Face(c.text, if (on) c.text else c.muted)
            PickStyle.Flush -> Face(if (on) c.primary else Color.White, if (on) c.primary else Color(0xFFB9BCC4))
            PickStyle.Dock -> Face(if (on) c.primary else c.text, if (on) c.primary else c.text, size = 32.dp)
            // In the colour of the route, the one warm thing on the screen.
            PickStyle.Float -> Face(if (on) t.map.route else c.text, if (on) t.map.route else c.muted, size = 32.dp)
            PickStyle.Tint -> { val own = t.look.blocks.getOrElse(index) { c.primary }; Face(own, if (on) own else c.muted, size = 32.dp) }
            PickStyle.Soft -> Face(if (on) c.primary else c.text, if (on) c.primary else c.muted, size = 31.dp)
            PickStyle.Ring -> BoxWithConstraints(Modifier.fillMaxSize(), Alignment.Center) {
                val d = minOf(maxWidth, maxHeight) - 14.dp
                Box(Modifier.size(d).drawBehind {
                    val r = size.minDimension / 2 - 1.5f * density
                    if (on) { drawCircle(c.primary.copy(alpha = 0.16f), r); drawCircle(c.primary.copy(alpha = 0.25f), r, style = Stroke(7 * density)) }
                    drawCircle(if (on) c.primary else lerp(c.outline, c.text, 0.10f), r, style = Stroke((if (on) 2.6f else 1.6f) * density))
                }, Alignment.Center) { HelmIcon(item.icon, if (on) c.primary else c.text, d * 0.44f) }
            }
            PickStyle.Rows -> if (rows) Row(Modifier.fillMaxSize().padding(start = 16.dp, end = 6.dp), Arrangement.spacedBy(14.dp), Alignment.CenterVertically) {
                HelmIcon(item.icon, if (on) c.primary else c.muted, 30.dp)
                val name = Words.tr(item.title)
                Plain(if (t.type.capsLabels) name.uppercase() else name, t.body(20.sp, if (on) c.text else c.muted), Modifier.weight(1f))
            } else Face(if (on) c.primary else c.text, if (on) c.text else c.muted)
            PickStyle.Block -> Face(if (on) Color.Black else Color.White, if (on) Color.Black else Color.White, size = 36.dp)
            else -> Face(if (on) c.bg else c.text, if (on) c.bg else c.text)
        }
        if (item.badge && rows) Spacer(Modifier.align(Alignment.CenterEnd).padding(end = 12.dp).size(14.dp).background(c.danger, CircleShape))
        else if (item.badge) Spacer(Modifier.align(Alignment.TopCenter).padding(top = 9.dp).offset(x = if (t.look.pick == PickStyle.Word) 48.dp else 25.dp).size(14.dp).background(c.danger, CircleShape))
    }
}
