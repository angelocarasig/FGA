package io.github.fate_grand_automata.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import io.github.fate_grand_automata.ui.prefs.StatusWrapper

@Composable
private fun DeltaButton(
    currentValue: Int,
    onCurrentValueChange: (Int) -> Unit,
    onCommit: () -> Unit,
    valueRange: IntRange,
    delta: Int,
    text: String,
    enabled: Boolean,
) {
    val canDelta = (currentValue + delta) in valueRange
    val isEnabled = enabled && canDelta

    Surface(
        color = Color.Transparent,
        contentColor = MaterialTheme.colorScheme.onBackground,
        shape = CircleShape,
    ) {
        StatusWrapper(enabled = isEnabled) {
            Text(
                text,
                modifier = Modifier
                    .holdRepeatClickable(
                        onRepeat = {
                            onCurrentValueChange((currentValue + delta).coerceIn(valueRange))
                        },
                        onEnd = onCommit,
                        enabled = isEnabled,
                    )
                    .padding(20.dp, 10.dp),
            )
        }
    }
}

/**
 * An empty text counts as the lowest allowed value.
 */
internal fun typedNumber(text: String, valueRange: IntRange): Int =
    (text.toIntOrNull() ?: valueRange.first).coerceIn(valueRange)

/**
 * Passes on every change, so the typed number is kept even if the dialog is confirmed
 * while the keyboard is still open.
 */
@Composable
private fun NumberField(
    initialValue: Int,
    onValueChange: (Int) -> Unit,
    onFinish: () -> Unit,
    valueRange: IntRange,
    modifier: Modifier = Modifier,
) {
    val focusRequester = remember { FocusRequester() }
    var wasFocused by remember { mutableStateOf(false) }
    var field by remember {
        val text = initialValue.toString()

        mutableStateOf(TextFieldValue(text, TextRange(0, text.length)))
    }

    LaunchedEffect(Unit) { focusRequester.requestFocus() }

    BasicTextField(
        value = field,
        onValueChange = {
            val isNumber = it.text.all { char -> char in '0'..'9' }

            if (isNumber && it.text.length <= valueRange.last.toString().length) {
                val textChanged = it.text != field.text
                field = it

                if (textChanged) {
                    onValueChange(typedNumber(it.text, valueRange))
                }
            }
        },
        singleLine = true,
        textStyle = LocalTextStyle.current.copy(
            color = LocalContentColor.current,
            textAlign = TextAlign.Center,
        ),
        cursorBrush = SolidColor(LocalContentColor.current),
        keyboardOptions = KeyboardOptions(
            keyboardType = KeyboardType.Number,
            imeAction = ImeAction.Done,
        ),
        keyboardActions = KeyboardActions(onDone = { onFinish() }),
        modifier = modifier
            .focusRequester(focusRequester)
            .onFocusChanged {
                if (it.isFocused) {
                    wasFocused = true
                } else if (wasFocused) {
                    onFinish()
                }
            },
    )
}

/**
 * A value between a "-" and a "+" button. Holding a button keeps stepping.
 *
 * The value text is as wide as the wider of [valueRange]'s two ends, so the buttons don't move
 * when the number of digits changes.
 *
 * @param value the value to show; the stepper keeps its own copy while a button is held
 * @param onValueChange called once a button is released, not for every step while it is held
 * @param valueRange the value never leaves this range
 * @param enabled false disables both buttons and grays out the value
 * @param delta the amount added or subtracted per step
 * @param canType tapping the value lets the user type it
 * @param valueRepresentation the text shown for a value, e.g. with a unit
 */
@Composable
fun Stepper(
    value: Int,
    onValueChange: (Int) -> Unit,
    valueRange: IntRange,
    enabled: Boolean = true,
    delta: Int = 1,
    canType: Boolean = false,
    valueRepresentation: (Int) -> String = { it.toString() },
) {
    var currentValue by remember(value) { mutableStateOf(value) }

    var isTyping by remember { mutableStateOf(false) }

    val onStep = { stepped: Int ->
        isTyping = false
        currentValue = stepped
    }
    val onCommit = { onValueChange(currentValue.coerceIn(valueRange)) }

    Row(
        verticalAlignment = Alignment.CenterVertically,
    ) {
        DeltaButton(
            currentValue = currentValue,
            onCurrentValueChange = onStep,
            onCommit = onCommit,
            valueRange = valueRange,
            delta = -delta,
            text = "-",
            enabled = enabled,
        )

        StatusWrapper(enabled = enabled) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .clickable(enabled = canType && enabled && !isTyping) { isTyping = true }
                    .padding(horizontal = 5.dp),
            ) {
                // Invisible, only there to make the Box as wide as the widest value
                for (end in listOf(valueRange.first, valueRange.last)) {
                    Text(
                        valueRepresentation(end),
                        modifier = Modifier
                            .alpha(0f)
                            .clearAndSetSemantics { },
                    )
                }

                if (isTyping && enabled) {
                    NumberField(
                        initialValue = currentValue,
                        onValueChange = {
                            currentValue = it
                            onValueChange(it)
                        },
                        onFinish = { isTyping = false },
                        valueRange = valueRange,
                        modifier = Modifier.matchParentSize(),
                    )
                } else {
                    Text(
                        valueRepresentation(currentValue),
                        textAlign = TextAlign.Center,
                    )
                }
            }
        }

        DeltaButton(
            currentValue = currentValue,
            onCurrentValueChange = onStep,
            onCommit = onCommit,
            valueRange = valueRange,
            delta = delta,
            text = "+",
            enabled = enabled,
        )
    }
}
