package com.usesecuro.feature.onboarding.ui.component

import android.text.format.DateFormat
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Event
import androidx.compose.material.icons.rounded.LockOpen
import androidx.compose.material.icons.rounded.RadioButtonUnchecked
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalLocale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.PreviewLightDark
import com.usesecuro.core.designsystem.component.ShimmerBlock
import com.usesecuro.core.designsystem.component.ShimmerContainer
import com.usesecuro.core.designsystem.component.loadingSemantics
import com.usesecuro.core.designsystem.theme.SecuroTheme
import com.usesecuro.core.designsystem.theme.dims
import com.usesecuro.core.ui.badge.BadgeSize
import com.usesecuro.core.ui.badge.StatusBadge
import com.usesecuro.core.ui.form.SegmentedLabel
import com.usesecuro.feature.onboarding.repositoryapi.BillingCycle
import com.usesecuro.feature.onboarding.repositoryapi.OfferPlan
import com.usesecuro.feature.onboarding.ui.OnboardingAction
import com.usesecuro.feature.onboarding.ui.OnboardingUiState
import com.usesecuro.feature.onboarding.ui.PreviewOffer
import com.usesecuro.feature.onboarding.ui.R
import kotlinx.datetime.LocalDate
import kotlinx.datetime.toJavaLocalDate
import java.time.format.DateTimeFormatter

/**
 * Choosing a plan. The price, how often it's charged, the day the free days end and where to
 * cancel are all here, before the store's payment sheet: nothing on that sheet should surprise.
 */
@Composable
internal fun PlansStep(
    state: OnboardingUiState.Plans,
    onAction: (OnboardingAction) -> Unit,
    modifier: Modifier = Modifier,
) {
    val dims = MaterialTheme.dims
    val offer = state.offer
    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(dims.spacing.l),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        StepHeader(
            title = stringResource(R.string.feature_onboarding_ui_plans_title),
            body = when {
                offer == null -> stringResource(R.string.feature_onboarding_ui_plans_body)
                offer.trialDays > 0 -> stringResource(R.string.feature_onboarding_ui_plans_body_trial, offer.trialDays)
                else -> stringResource(R.string.feature_onboarding_ui_plans_body)
            },
        )
        when {
            state.unavailable -> PlansUnavailable(onRetry = { onAction(OnboardingAction.StartSubscription) })
            offer == null -> PlansLoading()
            else -> {
                CycleSwitch(
                    cycle = state.cycle,
                    savingsPercent = offer.plans.maxOfOrNull { it.annualSavingsPercent } ?: 0,
                    onSelect = { onAction(OnboardingAction.CycleSelected(it)) },
                )
                Column(
                    modifier = Modifier.selectableGroup(),
                    verticalArrangement = Arrangement.spacedBy(dims.spacing.m),
                ) {
                    offer.plans.forEach { plan ->
                        PlanCard(
                            plan = plan,
                            cycle = state.cycle,
                            selected = plan.id == state.selectedPlanId,
                            // The larger plan, the one the step opens with (SubscribeFlow.plansFor).
                            recommended = plan == offer.plans.last(),
                            onSelect = { onAction(OnboardingAction.PlanSelected(plan.id)) },
                        )
                    }
                }
                val plan = state.selectedPlan
                if (plan != null && state.firstCharge != null) {
                    ChargeTimeline(
                        trialDays = offer.trialDays,
                        firstCharge = state.firstCharge,
                        price = plan.price(state.cycle).price,
                    )
                }
            }
        }
    }
}

/**
 * The plans' button and its terms, pinned under the scrolling plans: on any phone the price, the
 * button and where to cancel are seen together, without scrolling to find how to go on.
 */
@Composable
internal fun PlansFooter(
    state: OnboardingUiState.Plans,
    onAction: (OnboardingAction) -> Unit,
    modifier: Modifier = Modifier,
) {
    val offer = state.offer ?: return
    val dims = MaterialTheme.dims
    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(dims.spacing.s),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        // The crowd next to the button: the last doubt before tapping is "do others pay for this?".
        PeopleProof(compactSize = true, modifier = Modifier.padding(bottom = dims.spacing.xs))
        Button(
            onClick = { onAction(OnboardingAction.ContinueToEmail) },
            enabled = state.selectedPlan != null,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Text(
                if (offer.trialDays > 0) {
                    stringResource(R.string.feature_onboarding_ui_plans_start_trial)
                } else {
                    stringResource(R.string.feature_onboarding_ui_plans_subscribe)
                },
            )
        }
        Text(
            text = stringResource(R.string.feature_onboarding_ui_plans_fine_print),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
    }
}

@Composable
private fun CycleSwitch(cycle: BillingCycle, savingsPercent: Int, onSelect: (BillingCycle) -> Unit) {
    val options = listOf(
        BillingCycle.MONTHLY to stringResource(R.string.feature_onboarding_ui_plans_monthly),
        BillingCycle.ANNUAL to if (savingsPercent > 0) {
            stringResource(R.string.feature_onboarding_ui_plans_annual_savings, savingsPercent)
        } else {
            stringResource(R.string.feature_onboarding_ui_plans_annual)
        },
    )
    SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
        options.forEachIndexed { index, (value, label) ->
            SegmentedButton(
                selected = cycle == value,
                onClick = { onSelect(value) },
                shape = SegmentedButtonDefaults.itemShape(index, options.size),
            ) { SegmentedLabel(label) }
        }
    }
}

/** One plan: a radio card with its price per month and what it adds, the whole card tappable. */
@Composable
private fun PlanCard(
    plan: OfferPlan,
    cycle: BillingCycle,
    selected: Boolean,
    recommended: Boolean,
    onSelect: () -> Unit,
) {
    val dims = MaterialTheme.dims
    val colors = MaterialTheme.colorScheme
    val price = plan.price(cycle)
    // On a short phone the recommended plan, the one the step opens on, sits below the fold:
    // scroll it into view, so what the button buys is on screen before it is tapped.
    val requester = remember { BringIntoViewRequester() }
    LaunchedEffect(selected) {
        if (selected) requester.bringIntoView()
    }
    Box(modifier = Modifier.bringIntoViewRequester(requester)) {
    Surface(
        shape = MaterialTheme.shapes.large,
        color = if (selected) colors.primaryContainer else colors.surfaceContainer,
        border = BorderStroke(
            if (selected) dims.border.selected else dims.border.thin,
            if (selected) colors.primary else colors.outlineVariant,
        ),
        modifier = Modifier
            .fillMaxWidth()
            .selectable(selected = selected, onClick = onSelect, role = Role.RadioButton),
    ) {
        Column(
            modifier = Modifier.padding(dims.spacing.l),
            verticalArrangement = Arrangement.spacedBy(dims.spacing.xs),
        ) {
            // Radio, name and price on one line, as a list of choices reads: what, then how much.
            Row(
                horizontalArrangement = Arrangement.spacedBy(dims.spacing.m),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                // The radio's state is the card's own (selectable); the glyph only shows it.
                // The empty ring takes the secondary text colour, not the border one: a border
                // shade nearly vanishes on the card, and the ring is what says "this is a choice".
                Icon(
                    imageVector = if (selected) Icons.Rounded.CheckCircle else Icons.Rounded.RadioButtonUnchecked,
                    contentDescription = null,
                    tint = if (selected) colors.primary else colors.onSurfaceVariant,
                )
                Text(
                    text = plan.name,
                    style = MaterialTheme.typography.titleMedium,
                    modifier = Modifier.weight(1f),
                )
                Text(
                    text = stringResource(R.string.feature_onboarding_ui_plans_per_month, price.pricePerMonth),
                    style = MaterialTheme.typography.titleLarge,
                    color = if (selected) colors.primary else colors.onSurface,
                    textAlign = TextAlign.End,
                )
            }
            if (cycle == BillingCycle.ANNUAL) {
                Text(
                    text = stringResource(R.string.feature_onboarding_ui_plans_billed_yearly, price.price),
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.onSurfaceVariant,
                    textAlign = TextAlign.End,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
            Spacer(Modifier.height(dims.spacing.xs))
            planFeatures(plan.id).forEach { feature ->
                Row(
                    horizontalArrangement = Arrangement.spacedBy(dims.spacing.s),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Check,
                        contentDescription = null,
                        tint = colors.primary,
                        modifier = Modifier.size(dims.icon.small),
                    )
                    Text(stringResource(feature), style = MaterialTheme.typography.bodyMedium)
                }
            }
        }
    }
        if (recommended) RecommendedBadge(Modifier.align(Alignment.TopEnd))
    }
}

/**
 * "Recommended" on the card's top edge, half outside it like a tag: it marks the plan without
 * taking a line of the card, so the decision still fits on one screen.
 */
@Composable
private fun RecommendedBadge(modifier: Modifier = Modifier) {
    StatusBadge(
        text = stringResource(R.string.feature_onboarding_ui_plans_recommended),
        color = MaterialTheme.colorScheme.onPrimary,
        containerColor = MaterialTheme.colorScheme.primary,
        size = BadgeSize.Regular,
        icon = Icons.Rounded.AutoAwesome,
        modifier = modifier
            .padding(end = MaterialTheme.dims.spacing.l)
            .layout { measurable, constraints ->
                // Centred on the card's border: half of the tag sits above the card.
                val placeable = measurable.measure(constraints)
                layout(placeable.width, placeable.height) { placeable.place(0, -placeable.height / 2) }
            },
    )
}

/** What each plan adds, in three lines; the site's price page has the full list. */
private fun planFeatures(planId: String): List<Int> = when (planId) {
    "essencial" -> listOf(
        R.string.feature_onboarding_ui_plan_essencial_people,
        R.string.feature_onboarding_ui_plan_essencial_banks,
        R.string.feature_onboarding_ui_plan_assistant,
    )
    "completo" -> listOf(
        R.string.feature_onboarding_ui_plan_completo_people,
        R.string.feature_onboarding_ui_plan_completo_banks,
        R.string.feature_onboarding_ui_plan_completo_groups,
    )
    else -> emptyList()
}

/** Today free, the first charge on a named day: a date reads as a promise, "33 days" as a sum to do. */
@Composable
private fun ChargeTimeline(trialDays: Int, firstCharge: LocalDate, price: String) {
    val dims = MaterialTheme.dims
    val locale = LocalLocale.current.platformLocale
    val day = firstCharge.toJavaLocalDate()
        .format(DateTimeFormatter.ofPattern(DateFormat.getBestDateTimePattern(locale, "dMMMM"), locale))
    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(dims.spacing.s),
    ) {
        if (trialDays > 0) {
            TimelineRow(
                icon = Icons.Rounded.LockOpen,
                title = stringResource(R.string.feature_onboarding_ui_plans_today),
                body = stringResource(R.string.feature_onboarding_ui_plans_today_body),
            )
            TimelineRow(
                icon = Icons.Rounded.Event,
                title = day,
                body = stringResource(R.string.feature_onboarding_ui_plans_first_charge, price),
            )
        } else {
            TimelineRow(
                icon = Icons.Rounded.Event,
                title = stringResource(R.string.feature_onboarding_ui_plans_today),
                body = stringResource(R.string.feature_onboarding_ui_plans_charge_now, price),
            )
        }
    }
}

@Composable
private fun TimelineRow(icon: ImageVector, title: String, body: String) {
    val dims = MaterialTheme.dims
    Row(horizontalArrangement = Arrangement.spacedBy(dims.spacing.m)) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(dims.icon.regular),
        )
        Text(
            text = title,
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.primary,
            modifier = Modifier.weight(TIMELINE_DATE_WEIGHT),
        )
        Text(
            text = body,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.weight(1f),
        )
    }
}

@Composable
private fun PlansLoading() {
    val dims = MaterialTheme.dims
    ShimmerContainer(Modifier.loadingSemantics()) {
        Column(verticalArrangement = Arrangement.spacedBy(dims.spacing.m)) {
            ShimmerBlock(Modifier.fillMaxWidth().height(dims.skeleton.field))
            repeat(LOADING_CARDS) { ShimmerBlock(Modifier.fillMaxWidth().height(dims.skeleton.cardTall)) }
        }
    }
}

@Composable
private fun PlansUnavailable(onRetry: () -> Unit) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(
            text = stringResource(R.string.feature_onboarding_ui_plans_unavailable),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
        TextButton(onClick = onRetry) { Text(stringResource(R.string.feature_onboarding_ui_try_again)) }
    }
}

private const val LOADING_CARDS = 2

/** The date column of the timeline, against 1 for its sentence. */
private const val TIMELINE_DATE_WEIGHT = 0.4f

@PreviewLightDark
@Composable
private fun PlansStepPreview() {
    val state = OnboardingUiState.Plans(
        offer = PreviewOffer,
        selectedPlanId = "completo",
        firstCharge = LocalDate(2027, 1, 16),
    )
    SecuroTheme {
        Surface {
            Column {
                PlansStep(state = state, onAction = {})
                PlansFooter(state = state, onAction = {})
            }
        }
    }
}
