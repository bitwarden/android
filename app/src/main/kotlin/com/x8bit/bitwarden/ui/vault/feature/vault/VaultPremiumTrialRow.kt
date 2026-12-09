package com.x8bit.bitwarden.ui.vault.feature.vault

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.bitwarden.annotation.OmitFromCoverage
import com.bitwarden.ui.platform.components.icon.model.IconData
import com.bitwarden.ui.platform.components.model.CardStyle
import com.bitwarden.ui.platform.components.row.BitwardenPushRow
import com.bitwarden.ui.platform.resource.BitwardenDrawable
import com.bitwarden.ui.platform.theme.BitwardenTheme
import com.bitwarden.ui.util.asText

/**
 * The row at the top of the vault that tells the user about their reverse Premium trial: a
 * diamond, the [VaultState.PremiumTrialRow.title] and, beneath it, the
 * [VaultState.PremiumTrialRow.subtitle], both accented.
 *
 * @param premiumTrialRow The row to display.
 * @param onClick Invoked when the row is clicked.
 * @param modifier The [Modifier] to apply to this row.
 */
@Composable
fun VaultPremiumTrialRow(
    premiumTrialRow: VaultState.PremiumTrialRow,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    BitwardenPushRow(
        text = premiumTrialRow.title(),
        description = premiumTrialRow.subtitle?.invoke(),
        descriptionColor = BitwardenTheme.colorScheme.accent.foregroundPrimaryStrong,
        leadingIcon = IconData.Local(iconRes = BitwardenDrawable.ic_diamond_small),
        leadingIconTint = BitwardenTheme.colorScheme.accent.foregroundPrimaryStrong,
        onClick = onClick,
        cardStyle = CardStyle.Full,
        modifier = modifier.testTag(tag = "PremiumTrialRow"),
    )
}

@OmitFromCoverage
@Preview
@Composable
private fun VaultPremiumTrialRow_preview() {
    BitwardenTheme {
        Column {
            VaultPremiumTrialRow(
                premiumTrialRow = VaultState.PremiumTrialRow(
                    title = "Premium trial".asText(),
                    subtitle = "30 days left".asText(),
                ),
                onClick = {},
                modifier = Modifier.padding(all = 16.dp),
            )
        }
    }
}
