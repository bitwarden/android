package com.bitwarden.ui.platform.components.dialog.row

import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.bitwarden.annotation.OmitFromCoverage
import com.bitwarden.ui.platform.base.util.interactiveBorder
import com.bitwarden.ui.platform.components.badge.premiumTrialSupportingLabelData
import com.bitwarden.ui.platform.components.dialog.BitwardenSelectionDialog
import com.bitwarden.ui.platform.components.model.SupportingLabelData
import com.bitwarden.ui.platform.components.util.rememberVectorPainter
import com.bitwarden.ui.platform.theme.BitwardenTheme

/**
 * A simple clickable row for use within a [BitwardenSelectionDialog] as an alternative to a
 * [BitwardenSelectionRow].
 *
 * @param text The text to display in the row.
 * @param onClick A callback to be invoked when the row is clicked.
 * @param modifier A [Modifier] for the composable.
 * @param supportingLabel An optional label displayed beneath the [text], with an optional icon at
 * the end of the row.
 * @param interactionSource A [MutableInteractionSource] for observing and emitting interactions
 * for this component.
 */
@Composable
fun BitwardenBasicDialogRow(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    supportingLabel: SupportingLabelData? = null,
    interactionSource: MutableInteractionSource = remember { MutableInteractionSource() },
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(space = 16.dp),
        modifier = modifier
            .clickable(
                interactionSource = interactionSource,
                indication = ripple(color = BitwardenTheme.colorScheme.background.pressed),
                onClick = onClick,
                role = Role.Button,
            )
            .interactiveBorder(
                interactionSource = interactionSource,
                shape = BitwardenTheme.shapes.row,
            )
            .padding(
                vertical = 16.dp,
                horizontal = 24.dp,
            )
            .fillMaxWidth()
            .testTag("AlertSelectionOption"),
    ) {
        Column(modifier = Modifier.weight(weight = 1f)) {
            Text(
                text = text,
                style = BitwardenTheme.typography.bodyLarge,
            )
            supportingLabel?.let {
                Text(
                    text = it.text,
                    style = BitwardenTheme.typography.bodyMedium,
                    color = it.color,
                )
            }
        }
        supportingLabel?.iconRes?.let { iconRes ->
            Icon(
                painter = rememberVectorPainter(id = iconRes),
                contentDescription = null,
                tint = supportingLabel.color,
                modifier = Modifier.size(size = 16.dp),
            )
        }
    }
}

@OmitFromCoverage
@Preview
@Composable
private fun BitwardenBasicDialogRow_preview() {
    BitwardenTheme {
        Column {
            BitwardenBasicDialogRow(
                text = "Text",
                onClick = {},
            )
            BitwardenBasicDialogRow(
                text = "File",
                onClick = {},
                supportingLabel = premiumTrialSupportingLabelData(),
            )
        }
    }
}
