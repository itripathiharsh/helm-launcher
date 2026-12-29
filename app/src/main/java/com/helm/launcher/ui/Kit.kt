package com.helm.launcher.ui

import com.helm.launcher.data.Words
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.IndicationNodeFactory
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.horizontalDrag
import androidx.compose.foundation.interaction.FocusInteraction
import androidx.compose.foundation.indication
import androidx.compose.foundation.interaction.InteractionSource
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.PressInteraction
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawOutline
import androidx.compose.ui.graphics.drawscope.ContentDrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.layout
import androidx.compose.ui.node.DelegatableNode
import androidx.compose.ui.node.DrawModifierNode
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.semantics.toggleableState
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import com.helm.launcher.theme.BarStyle
import com.helm.launcher.theme.FaceStyle
import com.helm.launcher.theme.LocalHelm
import com.helm.launcher.theme.face
import kotlinx.coroutines.launch

/** Google's minimum for in-car touch targets. */
val Touch = 76.dp

@Composable
/** Dashscape's own words, shown in the driver's language. */
fun HText(text: String, style: TextStyle, modifier: Modifier = Modifier, maxLines: Int = 1, align: TextAlign? = null) = Plain(Words.tr(text), style, modifier, maxLines, align)

/** Names of songs, people, apps and places: shown exactly as they are. */
@Composable
fun Plain(text: String, look: TextStyle, modifier: Modifier = Modifier, maxLines: Int = 1, align: TextAlign? = null) {
    // Spacing between letters would tear the line that joins a Hindi word.
    val style = if (Words.inHindi(text)) look.copy(letterSpacing = 0.em) else look
    if (style.lineHeight == 1.em) BasicText(text, modifier.oneEmTall(style), style, softWrap = false, maxLines = 1)
    else BasicText(text, modifier, if (align == null) style else style.copy(textAlign = align), overflow = TextOverflow.Ellipsis, maxLines = maxLines)
}

/** Some fonts claim far more height than their digits use. Big numbers take exactly one em, so the text below them always fits. */
private fun Modifier.oneEmTall(style: TextStyle) = layout { m, c ->
    val p = m.measure(c.copy(minHeight = 0, maxHeight = Constraints.Infinity))
    val h = style.fontSize.roundToPx()
    layout(p.width, h) { p.place(0, (h - p.height) / 2) }
}

/** Largest size, in sp, at which [text] fits the box. Fonts differ too much in width to guess. */
@Composable
fun fitSize(text: String, style: TextStyle, width: Dp, height: Dp): Float {
    val measurer = rememberTextMeasurer(2)
    val density = LocalDensity.current
    val at100 = remember(text, style, density) { with(density) { measurer.measure(text, style.copy(fontSize = 100.sp), softWrap = false, maxLines = 1).size.width.toDp().value } }
    return minOf(width.value * 99f / at100.coerceAtLeast(1f), height.value).coerceAtLeast(12f)
}

/** Label text that follows the theme's upper-case habit. */
@Composable
fun Label(text: String, modifier: Modifier = Modifier, color: Color = LocalHelm.current.colors.muted, maxLines: Int = 1, align: TextAlign? = null) = PlainLabel(Words.tr(text), modifier, color, maxLines, align)

@Composable
fun PlainLabel(text: String, modifier: Modifier = Modifier, color: Color = LocalHelm.current.colors.muted, maxLines: Int = 1, align: TextAlign? = null) {
    val t = LocalHelm.current
    Plain(if (t.type.capsLabels) text.uppercase() else text, t.label(color = color), modifier, maxLines, align)
}

/** Press feedback happens purely while drawing; a visible ring covers units with a rotary knob or remote. */
private data class PressFeedback(val color: Color, val focus: Color, val shape: Shape, val sinks: Boolean, val still: Boolean) : IndicationNodeFactory {
    override fun create(interactionSource: InteractionSource): DelegatableNode = PressNode(interactionSource, color, focus, shape, sinks, still)
}

/** [sinks]: a real key goes down under the finger instead of shrinking. [still]: it only lights up, at once. */
private class PressNode(val source: InteractionSource, val color: Color, val focus: Color, val shape: Shape, val sinks: Boolean, val still: Boolean) : Modifier.Node(), DrawModifierNode {
    private val press = Animatable(0f)
    private var focused by mutableStateOf(false)

    override fun onAttach() {
        coroutineScope.launch {
            source.interactions.collect {
                when (it) {
                    is PressInteraction.Press -> launch { if (still) press.snapTo(1f) else press.animateTo(1f, tween(70)) }
                    is PressInteraction.Release, is PressInteraction.Cancel -> launch { if (still) press.snapTo(0f) else press.animateTo(0f, tween(180)) }
                    is FocusInteraction.Focus -> focused = true
                    is FocusInteraction.Unfocus -> focused = false
                }
            }
        }
    }

    override fun ContentDrawScope.draw() {
        val p = press.value
        if (p == 0f || still) drawContent() else if (sinks) translate(top = 3.dp.toPx() * p) { this@draw.drawContent() } else scale(1f - 0.035f * p) { this@draw.drawContent() }
        if (p > 0f || focused) {
            val o = shape.createOutline(size, layoutDirection, this)
            if (p > 0f) drawOutline(o, color.copy(alpha = 0.10f * p))
            if (focused) drawOutline(o, focus, style = Stroke(3.dp.toPx()))
        }
    }
}

@Composable
fun Modifier.tap(
    label: String? = null, shape: Shape = LocalHelm.current.smallShape, enabled: Boolean = true, onLong: (() -> Unit)? = null, onClick: () -> Unit,
): Modifier {
    val c = LocalHelm.current.colors
    val sinks = LocalHelm.current.look.face == FaceStyle.Key
    val still = LocalHelm.current.light
    val feedback = remember(c, shape, sinks, still) { PressFeedback(c.text, c.primary, shape, sinks, still) }
    return combinedClickable(
        interactionSource = null, indication = feedback, enabled = enabled, onClickLabel = label?.let(Words::tr), role = Role.Button, onLongClick = onLong, onClick = onClick,
    )
}

@Composable
fun IconButton(
    icon: Icon, description: String, modifier: Modifier = Modifier, size: Dp = Touch, iconSize: Dp = 36.dp, filled: Boolean = false,
    tint: Color? = null, fill: Color? = null, enabled: Boolean = true, onLong: (() -> Unit)? = null, onClick: () -> Unit,
) {
    val t = LocalHelm.current
    val back = fill ?: if (filled) t.colors.primary else Color.Transparent
    val front = tint ?: if (filled) t.colors.onPrimary else t.colors.text
    Box(
        modifier.size(size).tap(description, onLong = onLong, enabled = enabled, onClick = onClick)
            // The main button of a modern theme is round, as on its music page.
            .then(if (filled && t.look.face >= FaceStyle.Gel) Modifier.padding(3.dp).face(back, CircleShape) else Modifier.face(back))
            .semantics { contentDescription = Words.tr(description) },
        Alignment.Center,
    ) { HelmIcon(icon, if (enabled) front else front.copy(alpha = 0.4f), iconSize) }
}

@Composable
fun PillButton(
    text: String, modifier: Modifier = Modifier, icon: Icon? = null, primary: Boolean = false, danger: Boolean = false, enabled: Boolean = true, onClick: () -> Unit,
) {
    val t = LocalHelm.current
    val c = t.colors
    val fill = when { primary -> c.primary; else -> c.surfaceHigh }
    val ink = when { primary -> c.onPrimary; danger -> c.danger; else -> c.text }
    Reach(modifier, enabled, onClick) { m ->
        Row(m.face(if (enabled) fill else fill.copy(alpha = 0.4f)).padding(horizontal = 22.dp), Arrangement.Center, Alignment.CenterVertically) {
            if (icon != null) { HelmIcon(icon, ink, 26.dp); Spacer(Modifier.width(10.dp)) }
            HText(text, t.body(21.sp, ink))
        }
    }
}

/** A button drawn slimmer than it is: a finger may land a little above or below it. */
@Composable
private fun Reach(modifier: Modifier, enabled: Boolean, onClick: () -> Unit, face: @Composable (Modifier) -> Unit) {
    val t = LocalHelm.current
    val c = t.colors
    val source = remember { MutableInteractionSource() }
    val feedback = remember(c, t.smallShape, t.light) { PressFeedback(c.text, c.primary, t.smallShape, t.look.face == FaceStyle.Key, t.light) }
    Box(modifier.defaultMinSize(minHeight = Touch).combinedClickable(source, null, enabled, role = Role.Button, onClick = onClick), Alignment.Center, propagateMinConstraints = true) {
        face(Modifier.padding(vertical = 7.dp).defaultMinSize(minHeight = Touch - 14.dp).indication(source, feedback))
    }
}

/** A choice in a row of options. Selection is shown by fill and by a tick, never by colour alone. */
@Composable
fun Choice(text: String, isSelected: Boolean, modifier: Modifier = Modifier, icon: Icon? = null, onClick: () -> Unit) {
    val t = LocalHelm.current
    val c = t.colors
    val ink = if (isSelected) c.onPrimary else c.text
    Reach(modifier.semantics { selected = isSelected }, true, onClick) { m ->
        Row(m.face(if (isSelected) c.primary else c.surfaceHigh).padding(horizontal = 18.dp), Arrangement.Center, Alignment.CenterVertically) {
            if (isSelected) { HelmIcon(Icon.Check, ink, 24.dp); Spacer(Modifier.width(8.dp)) }
            else if (icon != null) { HelmIcon(icon, ink, 24.dp); Spacer(Modifier.width(8.dp)) }
            HText(text, t.body(21.sp, ink))
        }
    }
}

@Composable
fun ToggleRow(title: String, detail: String?, on: Boolean, modifier: Modifier = Modifier, onChange: (Boolean) -> Unit) {
    val t = LocalHelm.current
    val c = t.colors
    SettingRow(title, detail, modifier.semantics { toggleableState = if (on) ToggleableState.On else ToggleableState.Off }, onClick = { onChange(!on) }) {
        Box(Modifier.size(68.dp, 38.dp).drawBehind {
            if (t.look.bar != BarStyle.Round) return@drawBehind switch(t, on)
            val r = size.height / 2
            drawRoundRect(if (on) c.primary else c.surfaceHigh, cornerRadius = CornerRadius(r))
            if (!on) drawRoundRect(c.outline, cornerRadius = CornerRadius(r), style = Stroke(2.dp.toPx()))
            drawCircle(if (on) c.onPrimary else c.muted, r * 0.66f, Offset(if (on) size.width - r else r, r))
        })
    }
}

@Composable
fun SettingRow(title: String, detail: String?, modifier: Modifier = Modifier, onClick: (() -> Unit)? = null, plain: Boolean = false, trailing: @Composable () -> Unit = {}) {
    val t = LocalHelm.current
    val base = modifier.fillMaxWidth().heightIn(min = Touch)
    Row(
        (if (onClick != null) base.tap(title, onClick = onClick) else base).padding(vertical = 10.dp, horizontal = 12.dp),
        Arrangement.spacedBy(20.dp), Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f), Arrangement.spacedBy(2.dp)) {
            HText(title, t.body(), maxLines = 2)
            if (detail != null) { if (plain) Plain(detail, t.label(), maxLines = 3) else HText(detail, t.label(), maxLines = 3) }
        }
        trailing()
    }
}

/** Reports where along its width a finger is, from touch down to lift. */
@Composable
fun Modifier.dragLevel(onChange: (Float) -> Unit): Modifier {
    val change by rememberUpdatedState(onChange)
    return pointerInput(Unit) {
        awaitEachGesture {
            val down = awaitFirstDown()
            down.consume()
            fun send(x: Float) = change((x / size.width).coerceIn(0f, 1f))
            send(down.position.x)
            horizontalDrag(down.id) { it.consume(); send(it.position.x) }
        }
    }
}

/** Chunky level bar: the whole height is the target, so it can be hit without aiming. */
@Composable
fun LevelBar(value: () -> Float, description: String, modifier: Modifier = Modifier, icon: Icon? = null, onChange: (Float) -> Unit) {
    val t = LocalHelm.current
    val c = t.colors
    val change by rememberUpdatedState(onChange)
    Box(
        modifier.heightIn(min = 64.dp).clip(t.smallShape)
            .semantics {
                contentDescription = Words.tr(description)
                progressBarRangeInfo = ProgressBarRangeInfo(value().coerceIn(0f, 1f), 0f..1f)
                setProgress { change(it.coerceIn(0f, 1f)); true }
            }
            .dragLevel { change(it) }
            .drawBehind {
                drawRect(c.surfaceHigh)
                val x = size.width * value().coerceIn(0f, 1f)
                drawRect(c.primary, size = Size(x, size.height))
            },
        Alignment.CenterStart,
    ) {
        if (icon != null) {
            // Drawn twice and clipped so the icon stays readable on both halves of the bar.
            Box(Modifier.padding(start = 20.dp)) { HelmIcon(icon, c.text, 30.dp) }
            Box(Modifier.fillMaxSize().drawClipped(value)) { Box(Modifier.align(Alignment.CenterStart).padding(start = 20.dp)) { HelmIcon(icon, c.onPrimary, 30.dp) } }
        }
    }
}

private fun Modifier.drawClipped(value: () -> Float) = drawWithContent {
    clipRect(right = size.width * value().coerceIn(0f, 1f)) { this@drawWithContent.drawContent() }
}
