package com.usesecuro.core.designsystem.component

import android.os.Build
import android.view.View
import android.view.ViewTreeObserver
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.BlurEffect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.addOutline
import androidx.compose.ui.graphics.drawOutline
import androidx.compose.ui.graphics.drawscope.ContentDrawScope
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.node.DrawModifierNode
import androidx.compose.ui.node.GlobalPositionAwareModifierNode
import androidx.compose.ui.node.ModifierNodeElement
import androidx.compose.ui.node.invalidateDraw
import androidx.compose.ui.node.requireGraphicsContext
import androidx.compose.ui.node.requireView
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntSize

/**
 * Frosted glass with Compose and the platform alone: [glassBackdropSource] records the content it
 * wraps into a graphics layer (drawn as usual), and [glassBackground] draws, behind the element it
 * is on, the part of that recording under the element, blurred and tinted. The blur is the
 * platform's RenderEffect (Android 12+); older versions get a nearly opaque tint instead.
 */
@Stable
class GlassBackdrop {
    internal var layer: GraphicsLayer? = null
    internal var position: Offset = Offset.Zero
}

@Composable
fun rememberGlassBackdrop(): GlassBackdrop = remember { GlassBackdrop() }

/** The content glass elements blur; it draws unchanged. */
fun Modifier.glassBackdropSource(backdrop: GlassBackdrop): Modifier =
    this then SourceElement(backdrop)

/**
 * Glass behind this element, in [shape]: [backdrop]'s content under it, blurred by [blurRadius],
 * then [tint] over it. Below Android 12 (no blur), [fallback] instead.
 */
fun Modifier.glassBackground(
    backdrop: GlassBackdrop,
    shape: Shape,
    tint: Color,
    fallback: Color,
    blurRadius: Dp,
): Modifier = this then GlassElement(backdrop, shape, tint, fallback, blurRadius)

private data class SourceElement(val backdrop: GlassBackdrop) : ModifierNodeElement<SourceNode>() {
    override fun create() = SourceNode(backdrop)

    override fun update(node: SourceNode) {
        node.update(backdrop)
    }
}

private class SourceNode(private var backdrop: GlassBackdrop) :
    Modifier.Node(),
    DrawModifierNode,
    GlobalPositionAwareModifierNode {
    private var layer: GraphicsLayer? = null

    fun update(backdrop: GlassBackdrop) {
        if (this.backdrop === backdrop) return
        if (this.backdrop.layer === layer) this.backdrop.layer = null
        this.backdrop = backdrop
        backdrop.layer = layer
    }

    override fun onAttach() {
        layer = requireGraphicsContext().createGraphicsLayer().also { backdrop.layer = it }
    }

    override fun onDetach() {
        layer?.let { requireGraphicsContext().releaseGraphicsLayer(it) }
        if (backdrop.layer === layer) backdrop.layer = null
        layer = null
    }

    override fun onGloballyPositioned(coordinates: LayoutCoordinates) {
        backdrop.position = coordinates.positionInRoot()
    }

    override fun ContentDrawScope.draw() {
        val layer = layer ?: return drawContent()
        layer.record { this@draw.drawContent() }
        drawLayer(layer)
    }
}

private data class GlassElement(
    val backdrop: GlassBackdrop,
    val shape: Shape,
    val tint: Color,
    val fallback: Color,
    val blurRadius: Dp,
) : ModifierNodeElement<GlassNode>() {
    override fun create() = GlassNode(backdrop, shape, tint, fallback, blurRadius)

    override fun update(node: GlassNode) {
        node.backdrop = backdrop
        node.shape = shape
        node.tint = tint
        node.fallback = fallback
        node.blurRadius = blurRadius
        node.invalidateDraw()
    }
}

private class GlassNode(
    var backdrop: GlassBackdrop,
    var shape: Shape,
    var tint: Color,
    var fallback: Color,
    var blurRadius: Dp,
) : Modifier.Node(),
    DrawModifierNode,
    GlobalPositionAwareModifierNode {
    private var position = Offset.Zero
    private var blurred: GraphicsLayer? = null
    private var view: View? = null

    // The content under the glass changes without telling it (a list scrolls in its own layer):
    // redraw with every frame the window draws. It costs one layer replay; the blur runs on the
    // render thread.
    private val everyFrame = ViewTreeObserver.OnPreDrawListener {
        invalidateDraw()
        true
    }

    override fun onAttach() {
        blurred = requireGraphicsContext().createGraphicsLayer()
        view =
            requireView().also { it.viewTreeObserver.addOnPreDrawListener(everyFrame) }
    }

    override fun onDetach() {
        view?.viewTreeObserver?.takeIf { it.isAlive }?.removeOnPreDrawListener(everyFrame)
        view = null
        blurred?.let { requireGraphicsContext().releaseGraphicsLayer(it) }
        blurred = null
    }

    override fun onGloballyPositioned(coordinates: LayoutCoordinates) {
        position = coordinates.positionInRoot()
    }

    override fun ContentDrawScope.draw() {
        val outline = shape.createOutline(size, layoutDirection, this)
        val source = backdrop.layer
        val blurred = blurred
        if (source != null && blurred != null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val radius = blurRadius.toPx()
            blurred.renderEffect = BlurEffect(radius, radius, TileMode.Clamp)
            val offset = position - backdrop.position
            blurred.record(IntSize(size.width.toInt(), size.height.toInt())) {
                translate(-offset.x, -offset.y) { drawLayer(source) }
            }
            clipPath(Path().apply { addOutline(outline) }) { drawLayer(blurred) }
            drawOutline(outline, tint)
        } else {
            drawOutline(outline, fallback)
        }
        drawContent()
    }
}
