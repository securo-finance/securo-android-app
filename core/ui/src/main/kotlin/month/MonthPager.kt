package com.usesecuro.core.ui.month

import com.usesecuro.core.ui.R
import com.usesecuro.core.ui.layout.LocalSectionReselections
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.ui.platform.LocalLocale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import com.usesecuro.core.ui.layout.taps
import com.usesecuro.core.ui.pager.settleOnWholePage
import androidx.compose.foundation.interaction.collectIsDraggedAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.VisibilityThreshold
import androidx.compose.animation.core.spring
import androidx.compose.material3.MaterialTheme
import com.usesecuro.core.designsystem.theme.dims
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PagerDefaults
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import com.usesecuro.core.designsystem.component.ShimmerList
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.launch
import kotlinx.datetime.DatePeriod
import kotlinx.datetime.LocalDate
import kotlinx.datetime.minus

/**
 * A month screen: a [header] (the [MonthStrip] by default) over a pager of months, so swiping the
 * content changes the month like on the Dashboard.
 *
 * - Pages run from [monthsBack] months before [lastMonth] up to [lastMonth]; a [month] outside
 *   that range is added.
 * - Only the page of [month] (the month the screen has loaded) shows [content]; the others show
 *   [placeholder] until a swipe settles, which is cheap while pages slide.
 * - When a swipe or a tap in the header comes to rest on a month, [onMonthChange] is called; when
 *   [month] changes from elsewhere (e.g. "This month", a drill-down), the pager follows.
 * - Inside another pager (the Accounts hub), a swipe past the last month moves that pager.
 *
 * @param header receives the pages' months, the month being shown (it follows the finger) and a
 * function that slides to a month.
 */
@Composable
fun MonthPager(
    month: LocalDate,
    lastMonth: LocalDate,
    onMonthChange: (LocalDate) -> Unit,
    modifier: Modifier = Modifier,
    monthsBack: Int = DEFAULT_MONTHS_BACK,
    header: @Composable (
        months: List<LocalDate>,
        shownMonth: LocalDate,
        showMonth: (LocalDate) -> Unit
    ) -> Unit = { months, shown, show ->
        MonthStrip(
            months = months,
            selected = shown,
            onSelect = show,
            modifier = Modifier.padding(vertical = MaterialTheme.dims.spacing.xs)
        )
    },
    placeholder: @Composable () -> Unit = { MonthPagePlaceholder() },
    /**
     * The pager this one sits in (the Dashboard's or the Accounts section's tabs) is off a whole page
     * (`PagerState.isBetweenPages`). New touches then go to it, not to the months; a drag the months
     * already hold carries on, so swiping past the latest month into the next tab still works.
     */
    parentPagerMoving: Boolean = false,
    /**
     * The header slides away while a month is read down and returns on any scroll back up, on a new
     * month and on a tap of the section that's open: a long month gets the header's height back.
     */
    hidesHeaderOnScroll: Boolean = false,
    /**
     * While the header is hidden, a small pill names the month being read. Off for a screen whose
     * content already says it on top (Transactions' pinned day headers).
     */
    namesMonthWhenHidden: Boolean = true,
    content: @Composable () -> Unit,
) {
    // The range changes only when the last month does, or when the month falls outside it.
    val start = remember(lastMonth, monthsBack) { lastMonth.minus(DatePeriod(months = monthsBack)) }
    val outside = month.takeIf { it !in start..lastMonth }
    val months =
        remember(lastMonth, monthsBack, outside) { monthsForStrip(lastMonth, monthsBack, month) }
    val currentMonths by rememberUpdatedState(months)
    val currentOnMonthChange by rememberUpdatedState(onMonthChange)

    val pagerState = rememberPagerState(
        initialPage = months.indexOf(month).coerceAtLeast(0)
    ) { currentMonths.size }
    val scope = rememberCoroutineScope()
    val dragged by pagerState.interactionSource.collectIsDraggedAsState()
    val shownMonth by remember { derivedStateOf { currentMonths.getOrElse(pagerState.currentPage) { month } } }

    LaunchedEffect(pagerState) {
        // Only a page at rest counts: settledPage also changes in the instant between lifting the
        // finger and the fling starting, and loading the month then would build its content while
        // the pages still slide (dropped frames on every swipe).
        snapshotFlow { pagerState.currentPage.takeIf { !pagerState.isScrollInProgress && pagerState.currentPageOffsetFraction == 0f } }
            .filterNotNull()
            .distinctUntilChanged()
            .collect { page -> currentMonths.getOrNull(page)?.let(currentOnMonthChange) }
    }
    LaunchedEffect(month, months) {
        val target = months.indexOf(month)
        if (target >= 0 && target != pagerState.settledPage && !pagerState.isScrollInProgress) pagerState.scrollToPage(
            target
        )
    }

    val headerState = rememberHidingHeaderState()
    val reselections = LocalSectionReselections.current
    if (hidesHeaderOnScroll) {
        // Each month opens at its top, so its header comes back with it.
        LaunchedEffect(month) { headerState.show() }
        // So does a tap on the open section, which takes the month back to its top.
        LaunchedEffect(reselections) { reselections?.taps()?.collect { headerState.show() } }
    }

    HidingHeader(
        state = headerState,
        enabled = hidesHeaderOnScroll,
        modifier = modifier,
        header = {
            // The shown month changes mid-swipe: read it in its own scope, so only the header recomposes.
            PagerHeader(header, months, shownMonth = { shownMonth }) { target ->
                val page = currentMonths.indexOf(target)
                if (page >= 0) scope.launch { pagerState.animateScrollToPage(page) }
            }
        },
        // With the strip gone, the month still shows: a small pill that brings the strip back.
        collapsed = if (namesMonthWhenHidden) {
            { MonthPill(month = shownMonth, onClick = { scope.launch { headerState.show() } }) }
        } else {
            null
        },
    ) {
        HorizontalPager(
            state = pagerState,
            modifier = Modifier
                .fillMaxSize()
                .settleOnWholePage(pagerState),
            userScrollEnabled = !parentPagerMoving || dragged,
            key = { currentMonths[it].toEpochDays() },
            flingBehavior = PagerDefaults.flingBehavior(
                state = pagerState,
                // Stiffer than the default (MediumLow): the page lands in about half the time, and
                // the month's content (built only at rest) shows sooner.
                snapAnimationSpec = spring(
                    stiffness = Spring.StiffnessMedium,
                    visibilityThreshold = Int.VisibilityThreshold.toFloat()
                ),
                snapPositionalThreshold = SNAP_THRESHOLD,
            ),
        ) { page ->
            if (currentMonths[page] == month) content() else placeholder()
        }
    }
}

@Composable
private fun PagerHeader(
    header: @Composable (months: List<LocalDate>, shownMonth: LocalDate, showMonth: (LocalDate) -> Unit) -> Unit,
    months: List<LocalDate>,
    shownMonth: () -> LocalDate,
    showMonth: (LocalDate) -> Unit,
) {
    header(months, shownMonth(), showMonth)
}

/**
 * The month being read, in a small floating pill, while the month strip is hidden: a list read far
 * down still says which month its numbers belong to. A tap brings the strip back.
 */
@Composable
internal fun MonthPill(month: LocalDate, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val dims = MaterialTheme.dims
    val locale = LocalLocale.current.platformLocale
    val label = stringResource(R.string.core_ui_show_months)
    Surface(
        onClick = onClick,
        shape = CircleShape,
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        contentColor = MaterialTheme.colorScheme.primary,
        shadowElevation = dims.component.snackbarShadowElevation,
        // TalkBack says what the tap does: "December 2026, double-tap to show months".
        modifier = modifier.semantics { onClick(label = label) { onClick(); true } },
    ) {
        Text(
            text = formatMonthYear(month, locale),
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier.padding(horizontal = dims.spacing.l, vertical = dims.spacing.s),
        )
    }
}

/** A month's content while pages slide: shimmering rows, cheap to draw (the sweep only redraws). */
@Composable
fun MonthPagePlaceholder() {
    val dims = MaterialTheme.dims
    ShimmerList(
        Modifier
            .fillMaxSize()
            .padding(top = dims.spacing.s)
    )
}

/** Ten years of months before the last one. */
const val DEFAULT_MONTHS_BACK = 120

/** A short swipe (a fifth of the width) is enough to change month. */
private const val SNAP_THRESHOLD = 0.2f
