package com.usesecuro.core.ui.calculator

import com.usesecuro.core.designsystem.theme.dims
import com.usesecuro.core.ui.sheet.SecuroBottomSheet
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Backspace
import androidx.compose.material.icons.rounded.Calculate
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.sp
import com.usesecuro.core.designsystem.theme.SecuroTheme
import com.usesecuro.core.ui.R
import java.math.BigDecimal

/** Trailing icon for an amount field: opens [CalculatorSheet]. */
@Composable
fun CalculatorButton(onClick: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true) {
    IconButton(onClick = onClick, enabled = enabled, modifier = modifier) {
        Icon(Icons.Rounded.Calculate, contentDescription = stringResource(R.string.core_ui_calculator_open))
    }
}

/**
 * A bottom-sheet calculator for amount fields, starting from [initial]. "OK" hands the result
 * (rounded to cents) to [onResult] and closes; dismissing leaves the field as it was.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CalculatorSheet(initial: BigDecimal?, onResult: (BigDecimal) -> Unit, onDismiss: () -> Unit, modifier: Modifier = Modifier) {

    SecuroBottomSheet(onDismiss = onDismiss, modifier = modifier, expandedOnly = true) {
        Calculator(
            initial = initial,
            onDone = { result -> if (result != null) onResult(result) else onDismiss() },
            modifier = Modifier.navigationBarsPadding(),
        )
    }
}

@Composable
private fun Calculator(initial: BigDecimal?, onDone: (BigDecimal?) -> Unit, modifier: Modifier = Modifier) {
    val dims = MaterialTheme.dims
    var text by rememberSaveable { mutableStateOf(CalculatorInput.from(initial).text) }
    val input = CalculatorInput(text)
    val haptics = LocalHapticFeedback.current
    fun update(change: CalculatorInput.() -> CalculatorInput) {
        haptics.performHapticFeedback(HapticFeedbackType.VirtualKey)
        text = input.change().text
    }

    Column(modifier.padding(horizontal = dims.spacing.xl).padding(bottom = dims.spacing.l), verticalArrangement = Arrangement.spacedBy(dims.spacing.l)) {
        Display(input)
        val keySpacing = Arrangement.spacedBy(dims.spacing.s)
        Column(verticalArrangement = keySpacing) {
            Row(horizontalArrangement = keySpacing) {
                Digits("789", ::update)
                OperatorKey(CalculatorInput.DIVIDE, R.string.core_ui_calculator_divide, ::update)
            }
            Row(horizontalArrangement = keySpacing) {
                Digits("456", ::update)
                OperatorKey(CalculatorInput.TIMES, R.string.core_ui_calculator_times, ::update)
            }
            Row(horizontalArrangement = keySpacing) {
                Digits("123", ::update)
                OperatorKey(CalculatorInput.MINUS, R.string.core_ui_calculator_minus, ::update)
            }
            Row(horizontalArrangement = keySpacing) {
                Key(".", onClick = { update { dot() } }, description = stringResource(R.string.core_ui_calculator_dot))
                Key("0", onClick = { update { digit('0') } })
                Key("%", onClick = { update { percent() } }, description = stringResource(R.string.core_ui_calculator_percent))
                OperatorKey(CalculatorInput.PLUS, R.string.core_ui_calculator_plus, ::update)
            }
            Row(horizontalArrangement = keySpacing) {
                Key(
                    "C",
                    onClick = { update { clear() } },
                    description = stringResource(R.string.core_ui_calculator_clear),
                    container = MaterialTheme.colorScheme.errorContainer,
                    content = MaterialTheme.colorScheme.onErrorContainer,
                )
                Key(
                    stringResource(R.string.core_ui_ok),
                    onClick = {
                        haptics.performHapticFeedback(HapticFeedbackType.Confirm)
                        // An error (dividing by zero, too large) stays on the display to fix.
                        if (!input.dividesByZero && !input.tooLarge) onDone(input.usableResult)
                    },
                    weight = 2f,
                    container = MaterialTheme.colorScheme.primary,
                    content = MaterialTheme.colorScheme.onPrimary,
                )
                Surface(
                    onClick = { update { backspace() } },
                    shape = RoundedCornerShape(MaterialTheme.dims.corner.mediumLarge),
                    color = MaterialTheme.colorScheme.surfaceContainerHighest,
                    modifier = Modifier.weight(1f).height(MaterialTheme.dims.component.calculatorKeyHeight),
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(Icons.AutoMirrored.Rounded.Backspace, contentDescription = stringResource(R.string.core_ui_calculator_delete))
                    }
                }
            }
        }
    }
}

/** The expression, shrinking to fit, with the result under it once there is an operation. */
@Composable
private fun Display(input: CalculatorInput) {
    val dims = MaterialTheme.dims
    val result = input.result
    val error = when {
        input.dividesByZero -> stringResource(R.string.core_ui_calculator_divide_by_zero)
        input.tooLarge -> stringResource(R.string.core_ui_calculator_too_large)
        else -> null
    }
    val description = when {
        error != null -> error
        input.hasOperation && result != null -> "${input.text} = ${result.toFieldText()}"
        else -> input.text.ifEmpty { "0" }
    }
    Surface(
        shape = RoundedCornerShape(dims.corner.largePlus),
        color = MaterialTheme.colorScheme.surfaceContainerHighest,
        modifier = Modifier
            .fillMaxWidth()
            .semantics {
                contentDescription = description
                liveRegion = LiveRegionMode.Polite
            },
    ) {
        Column(Modifier.padding(horizontal = dims.spacing.lPlus, vertical = dims.spacing.l), horizontalAlignment = Alignment.End) {
            BasicText(
                text = input.text.ifEmpty { "0" },
                style = MaterialTheme.typography.displayMedium.copy(color = MaterialTheme.colorScheme.onSurface, textAlign = TextAlign.End),
                maxLines = 1,
                autoSize = TextAutoSize.StepBased(minFontSize = 20.sp, maxFontSize = MaterialTheme.typography.displayMedium.fontSize),
                modifier = Modifier.fillMaxWidth(),
            )
            Text(
                text = when {
                    error != null -> error
                    input.hasOperation && result != null -> "= " + result.toFieldText()
                    else -> ""
                },
                style = MaterialTheme.typography.titleMedium,
                color = if (error != null) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
            )
        }
    }
}

@Composable
private fun RowScope.Digits(digits: String, update: (CalculatorInput.() -> CalculatorInput) -> Unit) {
    digits.forEach { digit -> Key(digit.toString(), onClick = { update { digit(digit) } }) }
}

@Composable
private fun RowScope.OperatorKey(operator: Char, description: Int, update: (CalculatorInput.() -> CalculatorInput) -> Unit) {
    Key(
        operator.toString(),
        onClick = { update { operator(operator) } },
        description = stringResource(description),
        container = MaterialTheme.colorScheme.surfaceContainerHighest,
    )
}

@Composable
private fun RowScope.Key(
    label: String,
    onClick: () -> Unit,
    description: String? = null,
    weight: Float = 1f,
    container: Color = MaterialTheme.colorScheme.secondaryContainer,
    content: Color = MaterialTheme.colorScheme.onSecondaryContainer,
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(MaterialTheme.dims.corner.mediumLarge),
        color = container,
        contentColor = content,
        modifier = Modifier
            .weight(weight)
            .height(MaterialTheme.dims.component.calculatorKeyHeight)
            .then(if (description != null) Modifier.semantics { contentDescription = description } else Modifier),
    ) {
        Box(contentAlignment = Alignment.Center) {
            Text(label, style = MaterialTheme.typography.headlineSmall)
        }
    }
}

@Preview
@Composable
private fun CalculatorPreview() {
    SecuroTheme {
        Surface { Calculator(initial = BigDecimal("230"), onDone = {}) }
    }
}
