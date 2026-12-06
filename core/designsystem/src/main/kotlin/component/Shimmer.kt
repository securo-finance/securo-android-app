package com.usesecuro.core.designsystem.component

import com.usesecuro.core.designsystem.theme.contentWidth
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.ui.platform.InspectorInfo
import kotlinx.coroutines.delay
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.runtime.setValue
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.animation.core.animateFloatAsState
import com.usesecuro.core.designsystem.theme.dims
import com.usesecuro.core.designsystem.theme.EffectsMotion
import androidx.compose.animation.core.Animatable
import androidx.compose.ui.graphics.drawscope.ContentDrawScope
import androidx.compose.ui.node.DrawModifierNode
import androidx.compose.ui.node.ModifierNodeElement
import androidx.compose.ui.node.invalidateDraw
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import com.usesecuro.core.designsystem.R
import com.usesecuro.core.designsystem.theme.SecuroTheme

/**
 * Loading placeholders that shimmer: a band of light sweeps over placeholder shapes. It combines
 * two references:
 * - "Easiest way to create a shimmer effect in Jetpack Compose" (ProAndroidDev): a linear gradient
 *   moving from two widths before the element to two widths after it;
 * - KMP-Shimmer-Compose (github.com/suwasto/KMP-Shimmer-Compose): a [ShimmerContainer] that
 *   shimmers every non-transparent shape of its content, a [ShimmerTheme] and [LocalShimmerLoading].
 *
 * Performance: one animation per container (not per shape), and the animated offset is read only
 * while drawing, so the sweep redraws without recomposing or relaying out anything.
 */

/** Colors and speed of the shimmer. Without one provided, colors come from the Material theme. */
@Immutable
data class ShimmerTheme(
    /** The placeholder shapes. */
    val backgroundColor: Color,
    /** The band of light. */
    val shimmerColor: Color,
    val durationMillis: Int = 1100,
)

/** Overrides the shimmer's look below it; `null` follows the Material theme (light and dark). */
@Suppress("ComposeCompositionLocalUsage") // Read across the whole tree, like Material's own locals.
val LocalShimmerTheme = staticCompositionLocalOf<ShimmerTheme?> { null }

/** Whether [ShimmerContainer]s below animate; set for a whole screen with [ShimmerSurface]. */
@Suppress("ComposeCompositionLocalUsage") // Read across the whole tree, like Material's own locals.
val LocalShimmerLoading = compositionLocalOf { true }

@Composable
@ReadOnlyComposable
fun shimmerTheme(): ShimmerTheme = LocalShimmerTheme.current ?: run {
    val base = MaterialTheme.colorScheme.surfaceContainerHighest
    ShimmerTheme(
        backgroundColor = base,
        shimmerColor = lerp(base, MaterialTheme.colorScheme.onSurface, HIGHLIGHT_FRACTION)
    )
}

/** Sets [LocalShimmerLoading] for every [ShimmerContainer] inside [content]. */
@Composable
fun ShimmerSurface(isLoading: Boolean = true, content: @Composable () -> Unit) {
    CompositionLocalProvider(LocalShimmerLoading provides isLoading, content = content)
}

/**
 * Shimmers the non-transparent parts of [content] while [isLoading]: draw the placeholder shapes
 * with [ShimmerTheme.backgroundColor] and the band sweeps over all of them as one.
 *
 * Like [ContentLoadingProgressIndicator], a skeleton only appears once loading has taken
 * [showAfter]: data that arrives sooner replaces an empty space, not a skeleton flashing for a
 * frame or two. The skeleton keeps its size meanwhile, so nothing moves when it appears.
 *
 * [chrome], when given, is drawn under [content] and doesn't shimmer: the cards' own surfaces,
 * laid out exactly like [content], so the shapes sit inside cards like the real text does.
 */
@Composable
fun ShimmerContainer(
    modifier: Modifier = Modifier,
    isLoading: Boolean = LocalShimmerLoading.current,
    showAfter: Duration = SKELETON_DELAY,
    chrome: (@Composable () -> Unit)? = null,
    content: @Composable () -> Unit,
) {
    val theme = shimmerTheme()
    // Saved: a skeleton already shown stays shown after rotation or coming back to the screen.
    var shown by rememberSaveable { mutableStateOf(false) }
    val inPreview = LocalInspectionMode.current
    LaunchedEffect(isLoading) {
        if (isLoading && !shown) {
            delay(showAfter)
            shown = true
        }
    }
    val alpha by animateFloatAsState(
        if (shown || inPreview || !isLoading) 1f else 0f,
        EffectsMotion.fade,
        label = "skeleton"
    )
    // Read in the layer only: the fade redraws, it doesn't recompose.
    val fade = Modifier.graphicsLayer { this.alpha = alpha }
    val band = if (isLoading) Modifier.shimmerOverContent(theme) else Modifier
    if (chrome == null) {
        Box(modifier.then(fade).then(band)) { content() }
    } else {
        // The chrome (card surfaces) fades in with the shapes but stays still: only the shapes shimmer.
        Box(modifier.then(fade)) {
            chrome()
            Box(band) { content() }
        }
    }
}

/** How long loading must take before a skeleton appears. */
private val SKELETON_DELAY = 300.milliseconds

/** A single shape that shimmers on its own (for one-off placeholders), in [theme]'s colors. */
fun Modifier.shimmer(theme: ShimmerTheme, shape: Shape): Modifier =
    background(theme.backgroundColor, shape).shimmerOverContent(theme)

/** Draws the moving band over what is already drawn, only where it is not transparent. */
private fun Modifier.shimmerOverContent(theme: ShimmerTheme): Modifier =
    // Offscreen so SrcAtop keeps the band inside the shapes drawn by the content.
    graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }.then(
        ShimmerBandElement(
            theme
        )
    )

private data class ShimmerBandElement(val theme: ShimmerTheme) :
    ModifierNodeElement<ShimmerBandNode>() {
    override fun create() = ShimmerBandNode(theme)

    override fun update(node: ShimmerBandNode) = node.update(theme)

    override fun InspectorInfo.inspectableProperties() {
        name = "shimmer"
        properties["theme"] = theme
    }
}

/**
 * The band, as a [Modifier.Node]: one animation per node, run in the node's own scope (stopped
 * when it leaves the screen), and its progress read only while drawing, so the sweep redraws
 * without recomposing or relaying out anything.
 */
private class ShimmerBandNode(private var theme: ShimmerTheme) : Modifier.Node(), DrawModifierNode {
    private val progress = Animatable(0f)
    private var animation: Job? = null

    override fun onAttach() = startAnimation()

    fun update(newTheme: ShimmerTheme) {
        val restart = newTheme.durationMillis != theme.durationMillis
        theme = newTheme
        if (restart && isAttached) startAnimation()
        invalidateDraw()
    }

    private fun startAnimation() {
        animation?.cancel()
        animation = coroutineScope.launch {
            progress.snapTo(0f)
            progress.animateTo(
                1f,
                infiniteRepeatable(
                    tween(theme.durationMillis, easing = LinearEasing),
                    RepeatMode.Restart
                )
            )
        }
    }

    override fun ContentDrawScope.draw() {
        drawContent()
        val width = size.width
        val start = -BAND_LEAD * width + progress.value * BAND_TRAVEL * width
        drawRect(
            brush = Brush.linearGradient(
                colors = listOf(theme.backgroundColor, theme.shimmerColor, theme.backgroundColor),
                start = Offset(start, 0f),
                end = Offset(start + width, size.height),
            ),
            blendMode = BlendMode.SrcAtop,
        )
    }
}

// --- Ready-made skeletons ----------------------------------------------------------------------

/** Announced once as "Loading" instead of as empty shapes. */
@Composable
@ReadOnlyComposable
fun Modifier.loadingSemantics(): Modifier {
    val description = stringResource(R.string.core_designsystem_loading)
    return clearAndSetSemantics { contentDescription = description }
}

/** A placeholder shape, to be drawn inside a [ShimmerContainer]. */
@Composable
fun ShimmerBlock(
    modifier: Modifier = Modifier,
    shape: Shape = RoundedCornerShape(MaterialTheme.dims.corner.extraSmall)
) {
    Box(modifier.background(shimmerTheme().backgroundColor, shape))
}

/**
 * A line of text in [style], drawn inside a [ShimmerContainer]: as tall as the real line, with a bar
 * the size of its letters, so a skeleton built from these keeps the height of the text it stands for.
 */
@Composable
fun ShimmerTextLine(
    width: Dp,
    style: TextStyle,
    modifier: Modifier = Modifier,
    alignment: Alignment = Alignment.CenterStart,
) {
    val density = LocalDensity.current
    val line = with(density) { style.lineHeight.toDp() }
    val bar = with(density) { style.fontSize.toDp() } * LETTER_HEIGHT
    Box(modifier.width(width).height(line), contentAlignment = alignment) {
        ShimmerBlock(Modifier.fillMaxWidth().height(bar))
    }
}

/** Rows like a list of transactions or accounts: an avatar, two lines of text and an amount. */
@Composable
fun ShimmerList(modifier: Modifier = Modifier, rows: Int = 8) {
    val dims = MaterialTheme.dims
    ShimmerContainer(modifier.loadingSemantics()) {
        Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
            repeat(rows) { index ->
                Row(
                    modifier = Modifier.contentWidth().padding(
                        horizontal = dims.spacing.l,
                        vertical = dims.spacing.m
                    ),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(dims.spacing.m),
                ) {
                    ShimmerBlock(Modifier.size(dims.avatar.medium), CircleShape)
                    Column(
                        Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(dims.spacing.xsPlus)
                    ) {
                        // Varied widths look like real text rather than a grid.
                        ShimmerBlock(
                            Modifier.fillMaxWidth(if (index % 2 == 0) LONG_LINE else SHORT_LINE)
                                .height(dims.skeleton.textLine)
                        )
                        ShimmerBlock(
                            Modifier.fillMaxWidth(CAPTION_LINE).height(dims.skeleton.captionLine)
                        )
                    }
                    ShimmerBlock(
                        Modifier.width(dims.skeleton.amountWidth).height(dims.skeleton.textLine)
                    )
                }
            }
        }
    }
}

/** Card-shaped blocks, for screens made of cards (Dashboard, Budgets, Reports, account details). */
@Composable
fun ShimmerCards(
    modifier: Modifier = Modifier,
    heights: List<Dp> = listOf(
        MaterialTheme.dims.skeleton.summary,
        MaterialTheme.dims.skeleton.cardCompact,
        MaterialTheme.dims.skeleton.cardSmall,
        MaterialTheme.dims.skeleton.chart
    )
) {
    val dims = MaterialTheme.dims
    ShimmerContainer(modifier.loadingSemantics()) {
        Column(
            Modifier.fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(dims.spacing.l),
        ) {
            heights.forEach { height ->
                ShimmerBlock(
                    Modifier.contentWidth().height(height),
                    RoundedCornerShape(dims.corner.largePlus)
                )
            }
        }
    }
}

/** Form fields, for editors while the item loads. */
@Composable
fun ShimmerForm(modifier: Modifier = Modifier, fields: Int = 5) {
    val dims = MaterialTheme.dims
    ShimmerContainer(modifier.loadingSemantics()) {
        Column(
            Modifier.fillMaxWidth().padding(dims.spacing.l),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(dims.spacing.lPlus),
        ) {
            repeat(fields) { ShimmerBlock(Modifier.contentWidth().height(dims.skeleton.field)) }
        }
    }
}

/** A few lines of text being written, e.g. an answer on its way. */
@Composable
fun ShimmerLines(modifier: Modifier = Modifier, lines: Int = 2) {
    val dims = MaterialTheme.dims
    ShimmerContainer(modifier.loadingSemantics()) {
        Column(verticalArrangement = Arrangement.spacedBy(dims.spacing.s)) {
            repeat(lines) { index ->
                ShimmerBlock(
                    Modifier.width(if (index == lines - 1) dims.skeleton.shortLineWidth else dims.skeleton.lineWidth)
                        .height(dims.skeleton.shortLine)
                )
            }
        }
    }
}

@Preview(showBackground = true)
@Composable
private fun ShimmerListPreview() {
    SecuroTheme { ShimmerList(rows = 4) }
}

@Preview(showBackground = true)
@Composable
private fun ShimmerCardsPreview() {
    val dims = MaterialTheme.dims
    SecuroTheme { ShimmerCards(Modifier.padding(dims.spacing.l)) }
}

/** The band is the background nudged this far toward the text color. */
private const val HIGHLIGHT_FRACTION = 0.08f

/** The band starts two widths to the left and travels four, so it enters and leaves fully. */
private const val BAND_LEAD = 2
private const val BAND_TRAVEL = 4

/** Line widths in list skeletons, as fractions of the row. */
/** A text bar's height against the font size: about the height of its letters, not the whole line. */
private const val LETTER_HEIGHT = 0.7f

private const val LONG_LINE = 0.7f
private const val SHORT_LINE = 0.55f
private const val CAPTION_LINE = 0.4f
