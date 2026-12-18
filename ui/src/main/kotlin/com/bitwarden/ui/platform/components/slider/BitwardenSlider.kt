package com.bitwarden.ui.platform.components.slider

import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.SliderState
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.bitwarden.ui.platform.base.util.cardStyle
import com.bitwarden.ui.platform.base.util.nullableTestTag
import com.bitwarden.ui.platform.base.util.toDp
import com.bitwarden.ui.platform.components.field.color.bitwardenTextFieldColors
import com.bitwarden.ui.platform.components.model.CardStyle
import com.bitwarden.ui.platform.components.slider.color.bitwardenSliderColors
import com.bitwarden.ui.platform.resource.BitwardenString
import com.bitwarden.ui.platform.theme.BitwardenTheme

/**
 * A custom Bitwarden-themed slider.
 *
 * @param value The currently set value.
 * @param range The range of values allowed.
 * @param onValueChange Lambda callback for when the value changes and whether the change was from
 * user interaction or not.
 * @param cardStyle Indicates the type of card style to be applied.
 * @param modifier The [Modifier] to be applied to this radio button.
 * @param interactionSource A [MutableInteractionSource] for observing and emitting interactions
 * for this component.
 * @param sliderTag The option test tag for the slider component.
 * @param valueTag The option test tag for the value field component.
 */
@Suppress("LongMethod")
@Composable
fun BitwardenSlider(
    value: Int,
    range: ClosedRange<Int>,
    onValueChange: (value: Int, isUserInteracting: Boolean) -> Unit,
    cardStyle: CardStyle,
    modifier: Modifier = Modifier,
    interactionSource: MutableInteractionSource = remember { MutableInteractionSource() },
    sliderTag: String? = null,
    valueTag: String? = null,
) {
    val sliderValue by rememberUpdatedState(newValue = value.coerceIn(range = range))
    var labelTextWidth by remember { mutableStateOf(value = Dp.Unspecified) }
    val density = LocalDensity.current
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = modifier
            .defaultMinSize(minHeight = 60.dp)
            .cardStyle(
                cardStyle = cardStyle,
                paddingEnd = 16.dp,
                interactionSource = interactionSource,
            )
            .semantics(mergeDescendants = true) {},
    ) {
        val layoutDirection = LocalLayoutDirection.current
        val sliderDelta = remember(layoutDirection) {
            if (layoutDirection == LayoutDirection.Ltr) 1 else -1
        }

        TextField(
            value = sliderValue.toString(),
            textStyle = BitwardenTheme.typography.bodyLarge,
            readOnly = true,
            onValueChange = { },
            label = {
                Text(
                    text = stringResource(id = BitwardenString.length),
                    style = BitwardenTheme.typography.bodySmall,
                    modifier = Modifier.onGloballyPositioned { layoutCoordinates ->
                        if (labelTextWidth == Dp.Unspecified) {
                            labelTextWidth = layoutCoordinates.size.width.toDp(density = density)
                        }
                    },
                )
            },
            singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            colors = bitwardenTextFieldColors(),
            interactionSource = interactionSource,
            modifier = Modifier
                .onPreviewKeyEvent { keyEvent ->
                    keyEvent.type == KeyEventType.KeyDown && when (keyEvent.key) {
                        Key.DirectionLeft -> {
                            onValueChange(sliderValue - sliderDelta, true)
                            true
                        }

                        Key.DirectionRight -> {
                            onValueChange(sliderValue + sliderDelta, true)
                            true
                        }

                        else -> false
                    }
                }
                .nullableTestTag(tag = valueTag)
                .wrapContentWidth()
                // We want the width to be no wider than the label + 16dp on either side
                .width(width = 16.dp + labelTextWidth + 16.dp),
        )
        val sliderState by remember(key1 = range) {
            mutableStateOf(
                value = SliderState(
                    value = sliderValue.toFloat(),
                    // Steps represent the number of discrete points between the first
                    // and last values of the range, so the slider snaps exactly to
                    // each integer in the range.
                    steps = (range.endInclusive - range.start - 1).coerceAtLeast(
                        minimumValue = 0,
                    ),
                    trackRange = range.start.toFloat()..range.endInclusive.toFloat(),
                ),
            )
        }
        sliderState.value = sliderValue.toFloat()
        Slider(
            state = sliderState,
            onValueChange = { newValue ->
                // SliderState does not update its own value while onValueChange is
                // set, so write the new position back immediately. This keeps the
                // internal drag machinery in sync without waiting for the caller's
                // state round-trip, which would otherwise make the thumb lag behind,
                // stick, or jump erratically during a drag.
                sliderState.value = newValue
                onValueChange(newValue.toInt(), true)
            },
            // Report the slider's own settled position rather than the externally
            // provided value, which may lag behind during a drag.
            onValueChangeFinished = { onValueChange(sliderState.value.toInt(), false) },
            colors = bitwardenSliderColors(),
            thumb = {
                SliderDefaults.Thumb(
                    interactionSource = remember { MutableInteractionSource() },
                    colors = bitwardenSliderColors(),
                    thumbSize = DpSize(width = 20.dp, height = 20.dp),
                    modifier = Modifier.shadow(elevation = 2.dp, shape = CircleShape),
                )
            },
            track = { sliderState ->
                SliderDefaults.Track(
                    modifier = Modifier.height(height = 4.dp),
                    drawStopIndicator = null,
                    colors = bitwardenSliderColors(),
                    sliderState = sliderState,
                    thumbTrackGapSize = 0.dp,
                )
            },
            interactionSource = interactionSource,
            modifier = Modifier
                .focusProperties { canFocus = false }
                .nullableTestTag(tag = sliderTag)
                .weight(weight = 1f),
        )
    }
}

@Preview
@Composable
private fun BitwardenSlider_preview() {
    BitwardenTheme {
        BitwardenSlider(
            value = 6,
            range = 0..10,
            onValueChange = { _, _ -> },
            cardStyle = CardStyle.Full,
        )
    }
}
