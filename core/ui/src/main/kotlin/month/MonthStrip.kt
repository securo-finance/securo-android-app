package com.usesecuro.core.ui.month

import com.usesecuro.core.designsystem.theme.dims
import androidx.compose.foundation.gestures.animateScrollBy
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import kotlinx.coroutines.flow.first
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.platform.LocalLocale
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import com.usesecuro.core.designsystem.theme.SecuroTheme
import java.time.format.TextStyle
import java.util.Locale
import kotlinx.datetime.DatePeriod
import kotlinx.datetime.LocalDate
import kotlinx.datetime.minus
import kotlinx.datetime.toJavaLocalDate

/**
 * Horizontal list of months ("July 2026  August 2026  September 2026"), oldest first. The
 * [selected] month is drawn in the primary color and kept centered; tapping a month selects it.
 *
 * Inside the section pager it scrolls first, and only its leftover moves the pager, so swiping
 * past the newest month still reaches the next section.
 */
@Composable
fun MonthStrip(
    months: List<LocalDate>,
    selected: LocalDate,
    onSelect: (LocalDate) -> Unit,
    modifier: Modifier = Modifier,
) {
    val dims = MaterialTheme.dims
    val locale = LocalLocale.current.platformLocale
    val selectedIndex = months.indexOf(selected)
    val listState = rememberLazyListState(initialFirstVisibleItemIndex = selectedIndex.coerceAtLeast(0))
    // The first centering happens at once; later ones (a swipe or a tap) animate.
    var centered by remember { mutableStateOf(false) }
    // Keyed on the months too: when the range moves (Budgets' next month joins the strip and the
    // first month leaves it), the selected month can keep its index while the row has shifted.
    LaunchedEffect(selected, months) {
        if (selectedIndex < 0) return@LaunchedEffect
        listState.center(selectedIndex, animate = centered)
        centered = true
    }

    LazyRow(
        state = listState,
        contentPadding = PaddingValues(horizontal = dims.spacing.m),
        modifier = modifier
            .fillMaxWidth()
            .fadeScrollableEdges(listState, dims.spacing.xxl)
            .selectableGroup(),
    ) {
        itemsIndexed(months, key = { _, month -> month.toEpochDays() }) { _, month ->
            val isSelected = month == selected
            Text(
                text = formatMonthYear(month, locale),
                style = MaterialTheme.typography.titleSmall,
                fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Normal,
                color = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier
                    .clip(CircleShape)
                    .selectable(selected = isSelected, role = Role.Tab, onClick = { onSelect(month) })
                    .padding(horizontal = dims.spacing.m, vertical = dims.spacing.sPlus),
            )
        }
    }
}

/**
 * Fades the row's edges where more months are hidden, so a month cut at the border ("Septem…")
 * reads as "there's more this way" rather than as a clipped label. The start edge follows the
 * layout direction, so right-to-left layouts fade their right side for earlier months.
 */
private fun Modifier.fadeScrollableEdges(state: LazyListState, width: Dp): Modifier =
    graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
        .drawWithContent {
            drawContent()
            val fade = width.toPx().coerceAtMost(size.width / 2)
            val rtl = layoutDirection == LayoutDirection.Rtl
            val leftHidden = if (rtl) state.canScrollForward else state.canScrollBackward
            val rightHidden = if (rtl) state.canScrollBackward else state.canScrollForward
            if (leftHidden) {
                drawRect(
                    brush = Brush.horizontalGradient(listOf(Color.Transparent, Color.Black), endX = fade),
                    size = Size(fade, size.height),
                    blendMode = BlendMode.DstIn,
                )
            }
            if (rightHidden) {
                drawRect(
                    brush = Brush.horizontalGradient(
                        listOf(Color.Black, Color.Transparent),
                        startX = size.width - fade,
                        endX = size.width,
                    ),
                    topLeft = Offset(size.width - fade, 0f),
                    size = Size(fade, size.height),
                    blendMode = BlendMode.DstIn,
                )
            }
        }

/** Scrolls so the item at [index] sits in the middle of the list. */
private suspend fun LazyListState.center(index: Int, animate: Boolean) {
    fun offsetToCenter(): Int? {
        val info = layoutInfo
        val item = info.visibleItemsInfo.firstOrNull { it.index == index } ?: return null
        val viewportCenter = (info.viewportStartOffset + info.viewportEndOffset) / 2
        return item.offset + item.size / 2 - viewportCenter
    }

    // Far away items are not laid out yet: bring the item in first, then measure it.
    if (offsetToCenter() == null) {
        if (animate) animateScrollToItem(index) else scrollToItem(index)
    }
    val delta = offsetToCenter() ?: return
    if (animate) animateScrollBy(delta.toFloat()) else scrollBy(delta.toFloat())
}

/** "September 2026", in the user's language. */
fun formatMonthYear(month: LocalDate, locale: Locale): String {
    val date = month.toJavaLocalDate()
    val name = date.month.getDisplayName(TextStyle.FULL_STANDALONE, locale).replaceFirstChar { it.titlecase(locale) }
    return "$name ${date.year}"
}

/**
 * Months from [back] months before [latest] up to [latest], oldest first, as [MonthStrip] expects.
 * Stretches to include [selected] when it falls outside, so the selection is always in the list.
 */
fun monthsForStrip(latest: LocalDate, back: Int, selected: LocalDate): List<LocalDate> {
    val selectedMonth = LocalDate(selected.year, selected.month, 1)
    val end = maxOf(latest, selectedMonth)
    val first = minOf(latest.minus(DatePeriod(months = back)), selectedMonth)
    val count = (end.year - first.year) * MONTHS_PER_YEAR + (end.month.ordinal - first.month.ordinal) + 1
    return monthsUpTo(end, count)
}

/** The [count] months up to and including [latest], oldest first, as [MonthStrip] expects. */
fun monthsUpTo(latest: LocalDate, count: Int): List<LocalDate> =
    List(count) { latest.minus(DatePeriod(months = count - 1 - it)) }

@Preview(showBackground = true)
@Composable
private fun MonthStripPreview() {
    SecuroTheme {
        val months = monthsUpTo(LocalDate(2026, 9, 1), 12)
        MonthStrip(months = months, selected = months[months.lastIndex - 1], onSelect = {})
    }
}

private const val MONTHS_PER_YEAR = 12
