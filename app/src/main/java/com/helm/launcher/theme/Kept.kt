package com.helm.launcher.theme

import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.layout.Measurable
import androidx.compose.ui.layout.MeasureResult
import androidx.compose.ui.layout.MeasureScope
import androidx.compose.ui.node.CompositionLocalConsumerModifierNode
import androidx.compose.ui.node.LayoutModifierNode
import androidx.compose.ui.node.ModifierNodeElement
import androidx.compose.ui.node.currentValueOf
import androidx.compose.ui.node.invalidateMeasurement
import androidx.compose.ui.platform.InspectorInfo
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.offset

/**
 * Whether [kept] does anything here. Every kept picture takes graphics memory, also when it is scrolled out of sight, so only
 * the few panels around the moving map get it. Long pages and the theme previews, with hundreds of panels, never do.
 */
internal val LocalKept = staticCompositionLocalOf { false }

/** How many pictures are kept right now, for the tests. */
internal var keptPictures = 0
    private set

/**
 * Keeps what is inside as a finished picture, painted again only when something in it changes. While driving, the map
 * moves thirty times a second and Android draws the whole window each time; without this every panel, icon and letter
 * on top of the map would be worked out again too, which is what made Dashscape slow on weak head units.
 *
 * A kept picture ends at its edges. [bleed] is the room around them for light that spills over.
 */
fun Modifier.kept(bleed: Dp = 0.dp): Modifier = then(KeptElement(bleed)).padding(bleed)

private data class KeptElement(val bleed: Dp) : ModifierNodeElement<KeptNode>() {
    override fun create() = KeptNode(bleed)
    override fun update(node: KeptNode) { node.bleed = bleed; node.invalidateMeasurement() }
    override fun InspectorInfo.inspectableProperties() { name = "kept" }
}

private class KeptNode(var bleed: Dp) : Modifier.Node(), LayoutModifierNode, CompositionLocalConsumerModifierNode {
    private var counted = false

    override fun MeasureScope.measure(measurable: Measurable, constraints: Constraints): MeasureResult {
        val keep = currentValueOf(LocalKept)
        if (keep != counted) { counted = keep; keptPictures += if (keep) 1 else -1 }
        val b = bleed.roundToPx()
        val p = measurable.measure(constraints.offset(2 * b, 2 * b))
        return layout((p.width - 2 * b).coerceAtLeast(0), (p.height - 2 * b).coerceAtLeast(0)) {
            if (keep) p.placeWithLayer(-b, -b) { compositingStrategy = CompositingStrategy.Offscreen } else p.place(-b, -b)
        }
    }

    override fun onDetach() { if (counted) { counted = false; keptPictures-- } }
}
