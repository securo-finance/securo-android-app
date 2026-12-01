package com.usesecuro.core.ui.form

import com.usesecuro.core.common.money.fitsAmountInput
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.text.input.KeyboardActionHandler
import androidx.compose.foundation.text.KeyboardActionScope
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.InputTransformation
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.TextObfuscationMode
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.foundation.text.input.setTextAndPlaceCursorAtEnd
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.OutlinedSecureTextField
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldColors
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.semantics.isSensitiveData
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.ImeAction
import com.usesecuro.core.common.money.withoutLeadingZeros

/**
 * The app's text field: Material's state-based field ([TextFieldState]) kept in step with a
 * [value] the caller owns (a ViewModel's String). Typing reports through [onValueChange]; a [value]
 * set from outside (a picked suggestion, a cleared field, a choice the caller rewrote) replaces the
 * text with the cursor at its end. The text opens with the cursor at its end too.
 */
@Composable
fun SecuroTextField(
    value: String,
    onValueChange: (String) -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    readOnly: Boolean = false,
    textStyle: TextStyle = LocalTextStyle.current,
    label: @Composable (() -> Unit)? = null,
    placeholder: @Composable (() -> Unit)? = null,
    leadingIcon: @Composable (() -> Unit)? = null,
    trailingIcon: @Composable (() -> Unit)? = null,
    prefix: @Composable (() -> Unit)? = null,
    suffix: @Composable (() -> Unit)? = null,
    supportingText: @Composable (() -> Unit)? = null,
    isError: Boolean = false,
    keyboardOptions: KeyboardOptions = KeyboardOptions.Default,
    keyboardActions: KeyboardActions = KeyboardActions.Default,
    singleLine: Boolean = false,
    maxLines: Int = if (singleLine) 1 else Int.MAX_VALUE,
    minLines: Int = 1,
    inputTransformation: InputTransformation? = null,
    interactionSource: MutableInteractionSource? = null,
    shape: Shape = OutlinedTextFieldDefaults.shape,
    colors: TextFieldColors = OutlinedTextFieldDefaults.colors(),
    /**
     * The password field's state: `true` shows it, `false` hides it, `null` for any other field. A
     * password field is sensitive data for accessibility, shown or hidden.
     */
    passwordVisible: Boolean? = null,
) {
    val state = rememberSyncedState(value, onValueChange)
    val lineLimits =
        if (singleLine) TextFieldLineLimits.SingleLine else TextFieldLineLimits.MultiLine(
            minLines,
            maxLines
        )
    val onKeyboardAction = keyboardActionHandler(keyboardActions, keyboardOptions.imeAction)
    if (passwordVisible != null) {
        OutlinedSecureTextField(
            state = state,
            // Compose hands the typed password to accessibility services as plain text, masked or
            // not; on Android 14+ this keeps it from any service that isn't an accessibility tool
            // (a screen reader), like the system does for its own password fields.
            modifier = modifier.semantics { isSensitiveData = true },
            enabled = enabled,
            textStyle = textStyle,
            label = label?.let { { it() } },
            placeholder = placeholder,
            leadingIcon = leadingIcon,
            trailingIcon = trailingIcon,
            supportingText = supportingText,
            isError = isError,
            inputTransformation = inputTransformation,
            textObfuscationMode = if (passwordVisible) TextObfuscationMode.Visible else TextObfuscationMode.RevealLastTyped,
            keyboardOptions = keyboardOptions,
            onKeyboardAction = onKeyboardAction,
            shape = shape,
            colors = colors,
            interactionSource = interactionSource,
        )
    } else {
        OutlinedTextField(
            state = state,
            modifier = modifier,
            enabled = enabled,
            readOnly = readOnly,
            textStyle = textStyle,
            label = label?.let { { it() } },
            placeholder = placeholder,
            leadingIcon = leadingIcon,
            trailingIcon = trailingIcon,
            prefix = prefix,
            suffix = suffix,
            supportingText = supportingText,
            isError = isError,
            inputTransformation = inputTransformation,
            keyboardOptions = keyboardOptions,
            onKeyboardAction = onKeyboardAction,
            lineLimits = lineLimits,
            shape = shape,
            colors = colors,
            interactionSource = interactionSource,
        )
    }
}

/** [SecuroTextField] filled instead of outlined: the search fields in top bars. */
@Composable
fun SecuroFilledTextField(
    value: String,
    onValueChange: (String) -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    textStyle: TextStyle = LocalTextStyle.current,
    label: @Composable (() -> Unit)? = null,
    placeholder: @Composable (() -> Unit)? = null,
    leadingIcon: @Composable (() -> Unit)? = null,
    trailingIcon: @Composable (() -> Unit)? = null,
    keyboardOptions: KeyboardOptions = KeyboardOptions.Default,
    keyboardActions: KeyboardActions = KeyboardActions.Default,
    singleLine: Boolean = false,
    maxLines: Int = if (singleLine) 1 else Int.MAX_VALUE,
    interactionSource: MutableInteractionSource? = null,
    shape: Shape = TextFieldDefaults.shape,
    colors: TextFieldColors = TextFieldDefaults.colors(),
) {
    val state = rememberSyncedState(value, onValueChange)
    TextField(
        state = state,
        modifier = modifier,
        enabled = enabled,
        textStyle = textStyle,
        label = label?.let { { it() } },
        placeholder = placeholder,
        leadingIcon = leadingIcon,
        trailingIcon = trailingIcon,
        keyboardOptions = keyboardOptions,
        onKeyboardAction = keyboardActionHandler(keyboardActions, keyboardOptions.imeAction),
        lineLimits = if (singleLine) TextFieldLineLimits.SingleLine else TextFieldLineLimits.MultiLine(
            maxHeightInLines = maxLines
        ),
        shape = shape,
        colors = colors,
        interactionSource = interactionSource,
    )
}

/**
 * Numbers without the zeros that lead nowhere (`007` is `7`, `0,50` stays), as typed or pasted;
 * the cursor stays after what was typed. For amounts, quantities, rates and counts, not for codes.
 */
val NoLeadingZeros: InputTransformation = InputTransformation {
    val before = toString()
    val after = withoutLeadingZeros(before)
    if (after != before) {
        val cursor = selection.end + (after.length - before.length)
        replace(0, length, after)
        selection = TextRange(cursor.coerceIn(0, after.length))
    }
}

/**
 * [NoLeadingZeros] for money: a keystroke that would give more than 2 decimals or too many digits
 * ([fitsAmountInput]) is refused, so the field never holds an amount that can't be saved.
 */
val AmountInput: InputTransformation = InputTransformation {
    with(NoLeadingZeros) { transformInput() }
    if (!fitsAmountInput(toString())) revertAllChanges()
}

/**
 * The field's state, following [value]: what the user types goes to [onValueChange]; a [value] that
 * isn't what the field last reported (set from outside) replaces the text, cursor at the end.
 */
@Composable
private fun rememberSyncedState(value: String, onValueChange: (String) -> Unit): TextFieldState {
    val state = rememberTextFieldState(value)
    // What the field last reported, so a value catching up with fast typing isn't written back over it.
    var reported by remember { mutableStateOf(value) }
    val latestOnValueChange by rememberUpdatedState(onValueChange)
    LaunchedEffect(value) {
        if (value != reported && value != state.text.toString()) {
            reported = value
            state.setTextAndPlaceCursorAtEnd(value)
        }
    }
    LaunchedEffect(state) {
        snapshotFlow { state.text.toString() }.collect { text ->
            if (text != reported) {
                reported = text
                latestOnValueChange(text)
            }
        }
    }
    return state
}

/** The value-based fields' [KeyboardActions], for the state-based field's single handler. */
private fun keyboardActionHandler(
    actions: KeyboardActions,
    imeAction: ImeAction
): KeyboardActionHandler? {
    val action = when (imeAction) {
        ImeAction.Done -> actions.onDone
        ImeAction.Go -> actions.onGo
        ImeAction.Next -> actions.onNext
        ImeAction.Previous -> actions.onPrevious
        ImeAction.Search -> actions.onSearch
        ImeAction.Send -> actions.onSend
        else -> null
    } ?: return null
    return KeyboardActionHandler { performDefaultAction ->
        val scope = object : KeyboardActionScope {
            override fun defaultKeyboardAction(imeAction: ImeAction) = performDefaultAction()
        }
        scope.action()
    }
}
