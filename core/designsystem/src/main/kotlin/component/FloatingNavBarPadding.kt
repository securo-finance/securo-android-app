package com.usesecuro.core.designsystem.component

import androidx.compose.ui.platform.InspectorInfo
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.Measurable
import androidx.compose.ui.layout.MeasureResult
import androidx.compose.ui.layout.MeasureScope
import androidx.compose.ui.node.CompositionLocalConsumerModifierNode
import androidx.compose.ui.node.LayoutModifierNode
import androidx.compose.ui.node.ModifierNodeElement
import androidx.compose.ui.node.currentValueOf
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.constrainHeight
import androidx.compose.ui.unit.offset
import com.usesecuro.core.designsystem.theme.LocalDims

/**
 * Lifts a section root's floating action button above the floating bar. Lists use
 * `dims.layout.floatingNavBarClearance` in their content padding instead, so they still scroll behind it.
 */
fun Modifier.floatingNavBarPadding(): Modifier = this then FloatingNavBarPaddingElement

private data object FloatingNavBarPaddingElement :
    ModifierNodeElement<FloatingNavBarPaddingNode>() {
    override fun create() = FloatingNavBarPaddingNode()

    override fun update(node: FloatingNavBarPaddingNode) = Unit

    override fun InspectorInfo.inspectableProperties() {
        name = "floatingNavBarPadding"
    }
}

private class FloatingNavBarPaddingNode : Modifier.Node(), LayoutModifierNode,
    CompositionLocalConsumerModifierNode {
    override fun MeasureScope.measure(
        measurable: Measurable,
        constraints: Constraints
    ): MeasureResult {
        val bottom = currentValueOf(LocalDims).layout.floatingNavBarClearance.roundToPx()
        val placeable = measurable.measure(constraints.offset(vertical = -bottom))
        return layout(placeable.width, constraints.constrainHeight(placeable.height + bottom)) {
            placeable.place(0, 0)
        }
    }
}
