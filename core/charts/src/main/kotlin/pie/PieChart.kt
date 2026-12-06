package com.usesecuro.core.charts.pie

import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationSpec
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.usesecuro.core.charts.common.Fill
import com.usesecuro.core.charts.common.ValueTransition
import com.usesecuro.core.charts.common.currentChartTheme
import com.usesecuro.core.charts.common.data.ExtraStore
import com.usesecuro.core.charts.common.data.MutableExtraStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.hypot
import kotlin.math.min

const val IDEAL_ODD_PRIME = 31

/** Slice values (any positive numbers; drawn as shares of their sum). */
class PieChartModel(values: FloatArray, val extraStore: ExtraStore = ExtraStore.Empty) {
    val values: FloatArray = values.copyOf()

    /** Each slice as a fraction of the total (0 when the total is 0). */
    val fractions: FloatArray = run {
        val total = this.values.sumOf { it.coerceAtLeast(0f).toDouble() }
        FloatArray(this.values.size) { if (total > 0) (this.values[it].coerceAtLeast(0f) / total).toFloat() else 0f }
    }

    class BuilderScope internal constructor() {
        internal var values = FloatArray(0)

        fun series(vararg values: Number) {
            this.values = FloatArray(values.size) { values[it].toFloat() }
        }

        fun series(values: Collection<Number>) {
            this.values = values.map { it.toFloat() }.toFloatArray()
        }
    }

    override fun equals(other: Any?) =
        this === other || other is PieChartModel && values.contentEquals(other.values) && extraStore == other.extraStore

    override fun hashCode() = values.contentHashCode() * IDEAL_ODD_PRIME + extraStore.hashCode()

    companion object {
        fun build(block: BuilderScope.() -> Unit) =
            PieChartModel(BuilderScope().apply(block).values)
    }
}

/** Like [com.usesecuro.core.charts.cartesian.data.CartesianChartModelProducer], for pies. */
class PieChartModelProducer {
    private val mutex = Mutex()
    private val state = MutableStateFlow<PieChartModel?>(null)

    val model: StateFlow<PieChartModel?> = state.asStateFlow()

    suspend fun runTransaction(block: Transaction.() -> Unit) {
        withContext(Dispatchers.Default) {
            mutex.withLock {
                val transaction = Transaction().apply(block)
                state.value =
                    PieChartModel(transaction.builder.values, transaction.extraStore.snapshot())
            }
        }
    }

    class Transaction internal constructor() {
        internal val builder = PieChartModel.BuilderScope()
        internal val extraStore = MutableExtraStore()

        fun pieModel(block: PieChartModel.BuilderScope.() -> Unit) = builder.block()

        fun extras(block: (MutableExtraStore) -> Unit) = block(extraStore)
    }
}

/** Sizes of the ring. Mirrors Vico's `PieSize`. */
object PieSize {
    class Inner private constructor(internal val diameter: Dp?, internal val fraction: Float) {
        companion object {
            /** A full pie. */
            val Zero = Inner(null, 0f)

            /** A hole of a fixed diameter. */
            fun fixed(diameter: Dp) = Inner(diameter, 0f)

            /** A hole a [fraction] of the outer diameter: stays proportional at any size. */
            fun fraction(fraction: Float) = Inner(null, fraction.coerceIn(0f, MAX_INNER_FRACTION))
        }
    }
}

/**
 * A pie or donut chart. Mirrors Vico's `PieChart`, plus a selected slice that grows outwards
 * (with a spring) so a tap on a slice or its legend row is easy to follow.
 */
class PieChart internal constructor(
    val sliceProvider: SliceProvider,
    val spacing: Dp,
    val innerSize: PieSize.Inner,
    val selectedSliceGrowth: Dp,
) {
    class Slice(val fill: Fill)

    fun interface SliceProvider {
        fun getSlice(index: Int, extraStore: ExtraStore): Slice

        companion object {
            fun series(vararg slices: Slice): SliceProvider = series(slices.toList())

            fun series(slices: List<Slice>): SliceProvider {
                require(slices.isNotEmpty()) { "At least one slice is needed" }
                return SliceProvider { index, _ -> slices[index % slices.size] }
            }
        }
    }
}

@Composable
fun rememberPieChart(
    sliceProvider: PieChart.SliceProvider = defaultSliceProvider(),
    spacing: Dp = 2.dp,
    innerSize: PieSize.Inner = PieSize.Inner.fraction(DEFAULT_INNER_FRACTION),
    selectedSliceGrowth: Dp = 6.dp,
): PieChart = remember(sliceProvider, spacing, innerSize, selectedSliceGrowth) {
    PieChart(sliceProvider, spacing, innerSize, selectedSliceGrowth)
}

@Composable
private fun defaultSliceProvider(): PieChart.SliceProvider {
    val colors = currentChartTheme().pieChartColors
    return remember(colors) { PieChart.SliceProvider.series(colors.map { PieChart.Slice(Fill(it)) }) }
}

@Composable
fun PieChartHost(
    chart: PieChart,
    modelProducer: PieChartModelProducer,
    modifier: Modifier = Modifier,
    selectedIndex: Int = -1,
    onSliceClick: ((Int) -> Unit)? = null,
    initialRotation: Float = TWELVE_O_CLOCK,
    animationSpec: AnimationSpec<Float>? = tween(UPDATE_PIE_ANIMATION_MILLIS),
    initialAnimationSpec: AnimationSpec<Float>? = animationSpec?.let { tween(DEFAULT_PIE_ANIMATION_MILLIS) },
    placeholder: @Composable BoxScope.() -> Unit = {},
    content: @Composable BoxScope.() -> Unit = {},
) {
    val model by modelProducer.model.collectAsState()
    val current = model
    if (current == null) {
        Box(modifier, content = placeholder)
    } else {
        PieChartHost(
            chart,
            current,
            modifier,
            selectedIndex,
            onSliceClick,
            initialRotation,
            animationSpec,
            initialAnimationSpec,
            content
        )
    }
}

/**
 * Draws [model]; [content] sits in the middle (e.g. the total inside a donut). Slices sweep in the
 * first time ([initialAnimationSpec]) and morph to new values on updates ([animationSpec], shorter; a
 * null one turns both off); the selection animates with a spring. All of it
 * is read in the draw phase only.
 */
@Composable
fun PieChartHost(
    chart: PieChart,
    model: PieChartModel,
    modifier: Modifier = Modifier,
    selectedIndex: Int = -1,
    onSliceClick: ((Int) -> Unit)? = null,
    initialRotation: Float = TWELVE_O_CLOCK,
    animationSpec: AnimationSpec<Float>? = tween(UPDATE_PIE_ANIMATION_MILLIS),
    initialAnimationSpec: AnimationSpec<Float>? = animationSpec?.let { tween(DEFAULT_PIE_ANIMATION_MILLIS) },
    content: @Composable BoxScope.() -> Unit = {},
) {
    val state = remember(chart) { PieChartState() }
    val progress = remember(chart) { Animatable(1f) }
    val selection = remember(chart) { Animatable(1f) }
    val emptyColor = currentChartTheme().guidelineColor
    // Right-to-left layouts mirror the pie (see [PieChartState.draw]).
    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    val onClick by rememberUpdatedState(onSliceClick)
    // Survives leaving and returning to the screen, so the entrance animation plays only once.
    var hasAppeared by rememberSaveable { mutableStateOf(false) }
    // Previews and screenshot tests render still frames: draw the chart finished, not at the start.
    val still = LocalInspectionMode.current
    // Effects don't run there either, so the model is handed over while composing.
    if (still) {
        remember(state, model) {
            state.transition.setTarget(arrayOf(model.fractions), 1f, 0f)
            state.extraStore = model.extraStore
            model // what was handed over (remember mustn't return Unit)
        }
    }

    LaunchedEffect(state, model) {
        val first = state.transition.isEmpty
        state.transition.setTarget(arrayOf(model.fractions), progress.value, 0f)
        state.extraStore = model.extraStore
        state.version.intValue++
        val spec = when {
            still -> null
            !first -> animationSpec
            hasAppeared -> null
            else -> initialAnimationSpec
        }
        hasAppeared = true
        if (spec == null) {
            progress.snapTo(1f)
        } else {
            progress.snapTo(0f)
            progress.animateTo(1f, spec)
        }
    }
    LaunchedEffect(state, selectedIndex) {
        if (selectedIndex == state.selected) return@LaunchedEffect
        state.previousSelected = state.selected
        state.selected = selectedIndex
        selection.snapTo(0f)
        selection.animateTo(
            1f,
            spring(
                dampingRatio = Spring.DampingRatioMediumBouncy,
                stiffness = Spring.StiffnessMediumLow
            )
        )
    }

    Box(modifier, contentAlignment = Alignment.Center) {
        Spacer(
            modifier = Modifier
                .matchParentSize()
                .then(
                    if (onSliceClick == null) {
                        Modifier
                    } else {
                        Modifier.pointerInput(state, chart, rtl) {
                            detectTapGestures { offset ->
                                val geometry = state.geometry(
                                    chart,
                                    this,
                                    Size(size.width.toFloat(), size.height.toFloat())
                                )
                                val index = pieSliceAt(
                                    dx = offset.x - size.width / 2f,
                                    mirrored = rtl,
                                    dy = offset.y - size.height / 2f,
                                    innerRadius = geometry.innerRadius,
                                    outerRadius = geometry.outerRadius + geometry.growth,
                                    rotation = initialRotation,
                                    fractions = state.transition.target.firstOrNull() ?: FloatArray(
                                        0
                                    ),
                                )
                                if (index >= 0) onClick?.invoke(index)
                            }
                        }
                    },
                )
                .drawBehind {
                    state.draw(
                        this,
                        chart,
                        progress.value,
                        selection.value,
                        initialRotation,
                        emptyColor
                    )
                },
        )
        content()
    }
}

internal class PieChartState {
    val transition = ValueTransition()
    val version = mutableIntStateOf(0)
    var extraStore: ExtraStore = ExtraStore.Empty
    var selected = -1
    var previousSelected = -1

    class Geometry(val innerRadius: Float, val outerRadius: Float, val growth: Float)

    fun geometry(chart: PieChart, density: androidx.compose.ui.unit.Density, size: Size): Geometry {
        val growth = with(density) { chart.selectedSliceGrowth.toPx() }
        val outer = (min(size.width, size.height) / 2 - growth).coerceAtLeast(0f)
        val inner = chart.innerSize.diameter?.let { with(density) { it.toPx() } / 2 }
            ?: (outer * chart.innerSize.fraction)
        return Geometry(inner.coerceAtMost(outer), outer, growth)
    }

    fun draw(
        scope: DrawScope,
        chart: PieChart,
        fraction: Float,
        selection: Float,
        rotation: Float,
        emptyColor: Color
    ) {
        if (scope.layoutDirection == LayoutDirection.Rtl) {
            // Mirrored around the center: slices run counterclockwise from the same start.
            scope.scale(scaleX = -1f, scaleY = 1f, pivot = scope.center) {
                drawSlices(
                    this,
                    chart,
                    fraction,
                    selection,
                    rotation,
                    emptyColor
                )
            }
        } else {
            drawSlices(scope, chart, fraction, selection, rotation, emptyColor)
        }
    }

    private fun drawSlices(
        scope: DrawScope,
        chart: PieChart,
        fraction: Float,
        selection: Float,
        rotation: Float,
        emptyColor: Color
    ) {
        version.intValue
        val geometry = geometry(chart, scope, scope.size)
        val center = scope.center
        val ringWidth = geometry.outerRadius - geometry.innerRadius
        val values = if (transition.isEmpty) null else transition.values(fraction).first()
        val total = values?.sum() ?: 0f
        if (values == null || total <= 0f || ringWidth <= 0f) {
            val radius = (geometry.innerRadius + geometry.outerRadius) / 2
            scope.drawCircle(
                emptyColor,
                radius,
                center,
                style = Stroke(ringWidth.coerceAtLeast(1f))
            )
            return
        }
        val visible = values.count { it > 0f }
        val midRadius = (geometry.innerRadius + geometry.outerRadius) / 2
        val gapDegrees =
            if (visible > 1) with(scope) { chart.spacing.toPx() } / (2 * PI.toFloat() * midRadius) * FULL_TURN else 0f
        var start = rotation
        for (i in values.indices) {
            val sweep = values[i] * FULL_TURN
            if (sweep <= 0f) continue
            val grow = geometry.growth * growthOf(i, selection)
            val width = ringWidth + grow
            val radius = midRadius + grow / 2
            val slice = chart.sliceProvider.getSlice(i, extraStore)
            val arcSweep = (sweep - gapDegrees).coerceAtLeast(MIN_SWEEP_DEGREES)
            val topLeft = Offset(center.x - radius, center.y - radius)
            val arcSize = Size(radius * 2, radius * 2)
            val brush = slice.fill.brush(center.y - radius, center.y + radius)
            if (brush == null) {
                scope.drawArc(
                    slice.fill.color,
                    start + gapDegrees / 2,
                    arcSweep,
                    false,
                    topLeft,
                    arcSize,
                    style = Stroke(width)
                )
            } else {
                scope.drawArc(
                    brush,
                    start + gapDegrees / 2,
                    arcSweep,
                    false,
                    topLeft,
                    arcSize,
                    style = Stroke(width)
                )
            }
            start += sweep
        }
    }

    private fun growthOf(index: Int, selection: Float): Float = when (index) {
        selected -> selection
        previousSelected -> 1f - selection
        else -> 0f
    }.coerceAtLeast(0f)
}

/**
 * The slice under a point ([dx], [dy] from the center), or -1. A [mirrored] pie (right-to-left
 * layouts) is drawn flipped around its center, so the point is flipped back first.
 */
internal fun pieSliceAt(
    dx: Float,
    dy: Float,
    innerRadius: Float,
    outerRadius: Float,
    rotation: Float,
    fractions: FloatArray,
    mirrored: Boolean = false,
): Int {
    val distance = hypot(dx, dy)
    if (distance !in innerRadius..outerRadius) return -1
    val x = if (mirrored) -dx else dx
    val angle = Math.toDegrees(atan2(dy, x).toDouble()).toFloat()
    val relative = ((angle - rotation) % FULL_TURN + FULL_TURN) % FULL_TURN
    var start = 0f
    for (i in fractions.indices) {
        val end = start + fractions[i] * FULL_TURN
        if (fractions[i] > 0f && relative >= start && relative < end) return i
        start = end
    }
    return -1
}

/** The first sweep: the slices arriving, seen once. */
private const val DEFAULT_PIE_ANIMATION_MILLIS = 700

/** A morph to new values the person asked for (another period): short, so they read it sooner. */
private const val UPDATE_PIE_ANIMATION_MILLIS = 300

private const val FULL_TURN = 360f

/** Slices start at the top. */
private const val TWELVE_O_CLOCK = -90f

/** A donut keeps some ring: the hole is at most 95% of it. */
private const val MAX_INNER_FRACTION = 0.95f
private const val DEFAULT_INNER_FRACTION = 0.64f

/** A tiny slice still shows as a sliver. */
private const val MIN_SWEEP_DEGREES = 0.5f
