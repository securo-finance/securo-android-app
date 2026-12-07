package com.usesecuro.core.designsystem.theme

import androidx.compose.ui.unit.coerceAtLeast
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.ScrollState
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * Every size the app draws with (ANDROID_CLEAN_CODE_RULES.md, Design rule 3): read them as
 * `MaterialTheme.dims`, never as `N.dp` literals. Spacing follows one scale; the other groups name
 * what each size is for, so a size can change in one place for every screen that uses it.
 *
 * In a composable that reads several values (or reads them inside `remember {}` or a draw lambda),
 * take them once: `val dims = MaterialTheme.dims`.
 */
@Immutable
data class Dims(
    val spacing: Spacing = Spacing(),
    val icon: IconSizes = IconSizes(),
    val avatar: AvatarSizes = AvatarSizes(),
    val progress: ProgressSizes = ProgressSizes(),
    val border: BorderSizes = BorderSizes(),
    val corner: CornerSizes = CornerSizes(),
    val bar: BarSizes = BarSizes(),
    val chart: ChartSizes = ChartSizes(),
    val layout: LayoutSizes = LayoutSizes(),
    val skeleton: SkeletonSizes = SkeletonSizes(),
    val component: ComponentSizes = ComponentSizes(),
)

/** Gaps and padding, smallest to largest. The "Plus" steps sit between two main steps. */
@Immutable
data class Spacing(
    val none: Dp = 0.dp,
    val hairline: Dp = 1.dp,
    val xxs: Dp = 2.dp,
    val xxsPlus: Dp = 3.dp,
    val xs: Dp = 4.dp,
    val xsPlus: Dp = 6.dp,
    val s: Dp = 8.dp,
    val sPlus: Dp = 10.dp,
    val m: Dp = 12.dp,
    val mPlus: Dp = 14.dp,
    val l: Dp = 16.dp,
    val lPlus: Dp = 20.dp,
    val xl: Dp = 24.dp,
    val xxl: Dp = 32.dp,
    val xxxl: Dp = 48.dp,
    val huge: Dp = 64.dp,
)

@Immutable
data class IconSizes(
    /** An arrow inside a line of text. */
    val extraSmall: Dp = 12.dp,
    val small: Dp = 16.dp,
    /** Material's small icon: inside buttons and chips. */
    val medium: Dp = 18.dp,
    val regular: Dp = 20.dp,
    /** A goal's icon on its colored circle. */
    val mediumLarge: Dp = 22.dp,
    /** Material's standard icon. */
    val large: Dp = 24.dp,
)

/** Round avatars: a category, account, payee, group or asset icon on its tint. */
@Immutable
data class AvatarSizes(
    /** Inside a text field. */
    val tiny: Dp = 24.dp,
    val extraSmall: Dp = 28.dp,
    val small: Dp = 32.dp,
    /** List rows. */
    val medium: Dp = 36.dp,
    val large: Dp = 40.dp,
    val extraLarge: Dp = 44.dp,
    val xxl: Dp = 48.dp,
    /** Detail headers. */
    val huge: Dp = 56.dp,
)

/** Circular progress indicators for actions in progress. */
@Immutable
data class ProgressSizes(
    val stroke: Dp = 2.dp,
    val small: Dp = 16.dp,
    val medium: Dp = 24.dp,
    val large: Dp = 28.dp,
)

@Immutable
data class BorderSizes(
    val thin: Dp = 1.dp,
    /** The ring around a selected swatch or icon. */
    val selected: Dp = 2.dp,
)

/** Corner radii, matching `SecuroShapes` where they overlap. */
@Immutable
data class CornerSizes(
    val extraSmall: Dp = 4.dp,
    val small: Dp = 6.dp,
    val medium: Dp = 10.dp,
    val mediumLarge: Dp = 12.dp,
    val large: Dp = 14.dp,
    val largePlus: Dp = 16.dp,
    val extraLarge: Dp = 18.dp,
    /** Chat bubbles. */
    val bubble: Dp = 20.dp,
    val xxl: Dp = 24.dp,
    /** Search fields in the top bar. */
    val searchField: Dp = 28.dp,
)

/** Linear bars: progress, limits, the stacked share bar. */
@Immutable
data class BarSizes(
    val thin: Dp = 4.dp,
    val regular: Dp = 8.dp,
    val thick: Dp = 10.dp,
    /** The share bar under a group's spending. */
    val share: Dp = 12.dp,
)

@Immutable
data class ChartSizes(
    val lineThin: Dp = 1.5.dp,
    val line: Dp = 2.dp,
    val lineThick: Dp = 2.5.dp,
    val columnThin: Dp = 8.dp,
    val column: Dp = 10.dp,
    val columnMedium: Dp = 12.dp,
    val columnWide: Dp = 16.dp,
    val columnBar: Dp = 18.dp,
    /** Between the columns of one group (income next to expenses). */
    val columnGapTight: Dp = 1.dp,
    val columnGap: Dp = 2.dp,
    val columnGapWide: Dp = 3.dp,
    /** Between groups of columns (months). */
    val groupGapTight: Dp = 6.dp,
    val groupGap: Dp = 12.dp,
    val groupGapMedium: Dp = 16.dp,
    val groupGapWide: Dp = 20.dp,
    /** Between donut slices. */
    val sliceGapThin: Dp = 2.dp,
    val sliceGap: Dp = 3.dp,
    val sliceGapWide: Dp = 4.dp,
    val sparklineHeight: Dp = 64.dp,
    val heightSmall: Dp = 160.dp,
    val heightCompact: Dp = 180.dp,
    val heightMedium: Dp = 200.dp,
    val heightLarge: Dp = 220.dp,
    /** The legend dot next to a series name. */
    val legendDot: Dp = 10.dp,
    val donutSmall: Dp = 150.dp,
    val donutCompact: Dp = 152.dp,
    val donutMedium: Dp = 208.dp,
    val donutLarge: Dp = 220.dp,
    val donutMaxWidth: Dp = 480.dp,
    /** The text in a donut's hole. */
    val centerLabelSmall: Dp = 110.dp,
    val centerLabel: Dp = 124.dp,
    val centerLabelLarge: Dp = 200.dp,
    /** The Money map's room above its nodes. */
    val moneyMapTop: Dp = 44.dp,
    val moneyMapGap: Dp = 6.dp,
)

/** Widths of content, insets that line up with list text, and room left for floating buttons. */
@Immutable
data class LayoutSizes(
    /** Lists and cards on tablets and foldables. */
    val contentMaxWidth: Dp = ContentMaxWidth,
    /** Forms on tablets and foldables. */
    val formMaxWidth: Dp = 600.dp,
    /**
     * Dividers that start where a row's text does: 16 dp padding, the list avatar (`avatar.medium`,
     * 36 dp) and 12 dp, in every list.
     */
    val dividerInset: Dp = 64.dp,
    /** After a 40 dp icon tile with wider padding. */
    val dividerInsetWide: Dp = 72.dp,
    val dividerInsetNarrow: Dp = 44.dp,
    /** After a checkbox and an avatar. */
    val dividerInsetSelectable: Dp = 108.dp,
    /** A row nested under another row's text. */
    val nestedInset: Dp = 60.dp,
    /** List bottom padding that keeps the last row clear of an extended FAB. */
    val fabClearance: Dp = 96.dp,
    val fabClearanceCompact: Dp = 88.dp,
    /** The calendar's list: the FAB and the totals bar. */
    val calendarClearance: Dp = 160.dp,
    /** Room above a centered loading indicator. */
    val loadingTop: Dp = 96.dp,
    val minTouchTarget: Dp = 48.dp,
    val floatingNavBarHeight: Dp = 68.dp,
    val floatingNavBarMargin: Dp = 12.dp,
    val floatingNavBarTonalElevation: Dp = 4.dp,
    val floatingNavBarShadowElevation: Dp = 8.dp,
    /** The pill behind the selected section's icon in the floating bar (Material's active indicator). */
    val navIndicatorWidth: Dp = 56.dp,
    val navIndicatorHeight: Dp = 32.dp,
    /** How much the frosted bar blurs the content behind it. */
    val floatingNavBarBlur: Dp = 36.dp,
    /** From this window width (medium: tablets, unfolded foldables) a rail replaces the floating bar. */
    val navigationRailMinWindowWidth: Dp = 600.dp,
    val navigationRailWidth: Dp = 88.dp,
    /** From this content width (expanded: tablets in landscape) the Dashboard's cards sit in two columns. */
    val twoColumnMinWidth: Dp = 840.dp,
    /** The widest two columns of cards get. */
    val twoColumnMaxWidth: Dp = TwoColumnMaxWidth,
    /** Square-like tiles in a grid (Transactions on wide windows): as many columns as fit at this width. */
    val tileMinWidth: Dp = 200.dp,
    val tabEdgePadding: Dp = 8.dp,
    /** A text filter in a top bar (Reports' accounts): long names ellipsize instead of crowding the title. */
    val topBarFilterMaxWidth: Dp = 180.dp,
) {
    /** Bottom room a section root's list leaves so its last item clears the floating bar. */
    val floatingNavBarClearance: Dp get() = floatingNavBarHeight + floatingNavBarMargin * 2
}

/** Loading skeletons: placeholder lines and the cards they stand in for. */
@Immutable
data class SkeletonSizes(
    val captionLine: Dp = 10.dp,
    val shortLine: Dp = 12.dp,
    val textLine: Dp = 14.dp,
    val amountWidth: Dp = 56.dp,
    /** A short title or label ("Summary", "Total balance"). */
    val titleWidth: Dp = 72.dp,
    /** A headline amount or a long card title. */
    val headlineWidth: Dp = 160.dp,
    val shortLineWidth: Dp = 120.dp,
    val lineWidth: Dp = 200.dp,
    val field: Dp = 56.dp,
    val header: Dp = 40.dp,
    val row: Dp = 72.dp,
    val cardSmall: Dp = 88.dp,
    val cardCompact: Dp = 96.dp,
    val cardMedium: Dp = 110.dp,
    val summary: Dp = 120.dp,
    val cardTall: Dp = 140.dp,
    val chartSmall: Dp = 160.dp,
    val chart: Dp = 220.dp,
    val chartTall: Dp = 240.dp,
    val chartLarge: Dp = 260.dp,
    val calendar: Dp = 320.dp,
    val chartFull: Dp = 360.dp,
    /** A chart card with its title, chips, toggles and legend (the Assets portfolio chart). */
    val chartCard: Dp = 460.dp,
)

/** Sizes that belong to one component. */
@Immutable
data class ComponentSizes(
    /** The Securo logo's width where the brand is shown (onboarding's server step). */
    val logo: Dp = 96.dp,
    val calendarMarkHeight: Dp = 3.dp,
    val calendarMarkHalf: Dp = 10.dp,
    val calendarMarkLegend: Dp = 14.dp,
    val calendarMarkFull: Dp = 18.dp,
    val colorPanelHeight: Dp = 200.dp,
    val hueBarHeight: Dp = 28.dp,
    val colorPreview: Dp = 40.dp,
    val swatch: Dp = 32.dp,
    val swatchLarge: Dp = 36.dp,
    val colorThumbRing: Dp = 3.dp,
    val colorThumbOutline: Dp = 1.dp,
    val colorThumbRadius: Dp = 11.dp,
    val colorThumbOutlineRadius: Dp = 13.dp,
    val calculatorKeyHeight: Dp = 60.dp,
    val iconGridCell: Dp = 56.dp,
    val attachmentCardHeight: Dp = 168.dp,
    val attachmentAddTileHeight: Dp = 120.dp,
    /** A photo attached to a chat message, in the field and in its bubble. */
    val chatPhoto: Dp = 72.dp,
    /** Widest a file's name runs on a chat file chip before it is shortened in the middle. */
    val chatFileNameWidth: Dp = 160.dp,
    /** The live level of a voice message being recorded. */
    val voiceWaveHeight: Dp = 24.dp,
    /** The red dot that says the microphone is on. */
    val voiceDot: Dp = 8.dp,
    val priorityFieldWidth: Dp = 112.dp,
    val splitPartWidth: Dp = 140.dp,
    val segmentedFieldWidth: Dp = 144.dp,
    val positionColumnWidth: Dp = 20.dp,
    /** The snackbar's lift off the screen it floats over. */
    val snackbarShadowElevation: Dp = 6.dp,
    /** How far a snackbar rises as it comes in. */
    val snackbarEnterOffset: Dp = 24.dp,
    /** The dialog's lift off the dimmed screen. */
    val dialogShadowElevation: Dp = 8.dp,
)

/** The app's sizes; [SecuroTheme] provides them. */
@Suppress("ComposeCompositionLocalUsage") // Read across the whole tree, like Material's own locals.
val LocalDims = staticCompositionLocalOf { Dims() }

/** The app's sizes, next to `MaterialTheme.colorScheme` and `MaterialTheme.typography`. */
val MaterialTheme.dims: Dims
    @Composable
    @ReadOnlyComposable
    get() = LocalDims.current

/**
 * Side padding that centers content of at most [LayoutSizes.contentMaxWidth] in [available] width
 * (0 on phones). For a lazy list's `contentPadding`, so the whole width keeps scrolling.
 */
fun Dims.contentSidePadding(available: Dp): Dp =
    ((available - layout.contentMaxWidth) / 2).coerceAtLeast(0.dp)

/** The widest content gets ([LayoutSizes.contentMaxWidth]): lists and cards stay readable on tablets and foldables. */
val ContentMaxWidth: Dp = 720.dp

/** The widest two columns of cards get ([LayoutSizes.twoColumnMaxWidth]). */
val TwoColumnMaxWidth: Dp = 1200.dp

/** Fills the width up to [ContentMaxWidth], centred by the caller (`wrapContentWidth`, a centred column). */
fun Modifier.contentWidth(): Modifier = widthIn(max = ContentMaxWidth).fillMaxWidth()

/** Fills the width up to [TwoColumnMaxWidth]: a line over two columns of cards, lined up with them. */
fun Modifier.wideContentWidth(): Modifier = widthIn(max = TwoColumnMaxWidth).fillMaxWidth()

/**
 * Scrolls vertically from anywhere across the width it's given, with the content centered and at
 * most [maxWidth] wide: on a tablet, a drag in the empty sides beside a form scrolls it too (a
 * scroll inside the narrow column didn't). Put `fillMaxSize()` (and `imePadding()`) before it.
 */
fun Modifier.centeredScroll(state: ScrollState, maxWidth: Dp = ContentMaxWidth): Modifier =
    verticalScroll(state).wrapContentWidth().widthIn(max = maxWidth).fillMaxWidth()

/**
 * The sizes for content beside a navigation rail (wide windows): no floating bar to clear at the
 * bottom, and room for Material's medium FAB, 80 dp tall instead of 56, which the FABs switch to
 * there (`SecuroExtendedFab`, `SecuroFab`, `ExpandableFab`): the same gap above it as on phones.
 */
fun Dims.forNavigationRail(): Dims =
    copy(
        layout = layout.copy(
            floatingNavBarHeight = 0.dp,
            floatingNavBarMargin = 0.dp,
            fabClearance = layout.fabClearance + MediumFabGrowth,
            fabClearanceCompact = layout.fabClearanceCompact + MediumFabGrowth,
            calendarClearance = layout.calendarClearance + MediumFabGrowth,
        ),
    )

/** How much taller Material's medium FAB is than the standard one (80 dp against 56). */
private val MediumFabGrowth: Dp = 24.dp
