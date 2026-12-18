package com.bitwarden.ui.platform.components.dialog

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.material3.TimeInput
import androidx.compose.material3.TimeInputColors
import androidx.compose.material3.TimePicker
import androidx.compose.material3.TimePickerColors
import androidx.compose.material3.TimePickerDialog
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.testTag
import androidx.compose.ui.semantics.testTagsAsResourceId
import androidx.compose.ui.unit.dp
import com.bitwarden.ui.platform.components.button.BitwardenStandardIconButton
import com.bitwarden.ui.platform.components.button.BitwardenTextButton
import com.bitwarden.ui.platform.components.field.color.bitwardenTextFieldColors
import com.bitwarden.ui.platform.resource.BitwardenDrawable
import com.bitwarden.ui.platform.resource.BitwardenString
import com.bitwarden.ui.platform.theme.BitwardenTheme

/**
 * A custom composable representing a dialog that displays the time picker dialog.
 *
 * @param initialHour The initial hour to display.
 * @param initialMinute The initial minute to display.
 * @param onTimeSelect The callback to be invoked when a new time is selected.
 * @param onDismissRequest The callback to be invoked when a time has been selected.
 * @param is24Hour Indicates if the time selector should use a 24 hour format or a 12 hour format
 * with AM/PM.
 */
@Suppress("LongMethod")
@Composable
fun BitwardenTimePickerDialog(
    initialHour: Int,
    initialMinute: Int,
    onTimeSelect: (hour: Int, minute: Int) -> Unit,
    onDismissRequest: () -> Unit,
    is24Hour: Boolean,
    modifier: Modifier = Modifier,
) {
    var showTimeInput by rememberSaveable { mutableStateOf(value = false) }
    val timePickerState = rememberTimePickerState(
        initialHour = initialHour,
        initialMinute = initialMinute,
        is24Hour = is24Hour,
    )
    TimePickerDialog(
        onDismissRequest = onDismissRequest,
        title = {
            Text(
                text = stringResource(id = BitwardenString.select_time),
                color = BitwardenTheme.colorScheme.text.secondary,
                style = BitwardenTheme.typography.labelMedium,
                modifier = Modifier
                    .testTag(tag = "AlertTitleText")
                    .fillMaxWidth()
                    .padding(bottom = 20.dp),
            )
        },
        confirmButton = {
            BitwardenTextButton(
                modifier = Modifier.testTag(tag = "AcceptAlertButton"),
                label = stringResource(id = BitwardenString.okay),
                onClick = { onTimeSelect(timePickerState.hour, timePickerState.minute) },
            )
        },
        dismissButton = {
            BitwardenTextButton(
                modifier = Modifier.testTag(tag = "DismissAlertButton"),
                label = stringResource(id = BitwardenString.cancel),
                onClick = onDismissRequest,
            )
        },
        modeToggleButton = {
            BitwardenStandardIconButton(
                vectorIconRes = BitwardenDrawable.ic_keyboard,
                contentDescription = stringResource(id = BitwardenString.switch_input_mode),
                onClick = { showTimeInput = !showTimeInput },
            )
        },
        containerColor = BitwardenTheme.colorScheme.background.primary,
        shape = BitwardenTheme.shapes.dialog,
        modifier = modifier.semantics {
            testTagsAsResourceId = true
            testTag = "AlertPopup"
        },
    ) {
        if (showTimeInput) {
            TimeInput(
                state = timePickerState,
                colors = bitwardenTimeInoutColors(),
            )
        } else {
            TimePicker(
                state = timePickerState,
                colors = bitwardenTimePickerColors(),
            )
        }
    }
}

@Composable
private fun bitwardenTimeInoutColors(): TimeInputColors = TimeInputColors(
    containerColor = BitwardenTheme.colorScheme.filledButton.background,
    periodSelectorBorderColor = BitwardenTheme.colorScheme.stroke.border,
    periodSelectorSelectedContainerColor = BitwardenTheme
        .colorScheme
        .filledButton
        .backgroundReversed,
    periodSelectorSelectedContentColor = BitwardenTheme.colorScheme.filledButton.foregroundReversed,
    periodSelectorContainerColor = BitwardenTheme.colorScheme.filledButton.foreground,
    periodSelectorContentColor = BitwardenTheme.colorScheme.text.secondary,
    timeTextFieldColors = bitwardenTextFieldColors(
        focusedIndicatorColor = BitwardenTheme.colorScheme.outlineButton.border,
        unfocusedIndicatorColor = BitwardenTheme.colorScheme.outlineButton.border,
        disabledIndicatorColor = BitwardenTheme.colorScheme.outlineButton.border,
        focusedContainerColor = BitwardenTheme.colorScheme.background.tertiary,
        unfocusedContainerColor = BitwardenTheme.colorScheme.background.secondary,
    ),
)

@Composable
private fun bitwardenTimePickerColors(): TimePickerColors = TimePickerColors(
    clockDialColor = BitwardenTheme.colorScheme.filledButton.backgroundReversed,
    clockDialContentColor = BitwardenTheme.colorScheme.text.primary,
    clockDialSelectedContentColor = BitwardenTheme.colorScheme.background.secondary,
    containerColor = BitwardenTheme.colorScheme.filledButton.foreground,
    selectorColor = BitwardenTheme.colorScheme.filledButton.background,
    periodSelectorBorderColor = BitwardenTheme.colorScheme.stroke.border,
    periodSelectorSelectedContainerColor = BitwardenTheme
        .colorScheme
        .filledButton
        .backgroundReversed,
    periodSelectorSelectedContentColor = BitwardenTheme.colorScheme.filledButton.foregroundReversed,
    periodSelectorContainerColor = BitwardenTheme.colorScheme.filledButton.foreground,
    periodSelectorContentColor = BitwardenTheme.colorScheme.text.secondary,
    timeSelectorSelectedContainerColor = BitwardenTheme.colorScheme.background.tertiary,
    timeSelectorSelectedContentColor = BitwardenTheme.colorScheme.text.primary,
    timeSelectorContainerColor = BitwardenTheme.colorScheme.filledButton.foreground,
    timeSelectorContentColor = BitwardenTheme.colorScheme.text.primary,
)
