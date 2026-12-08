package com.bitwarden.ui.platform.components.badge

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.bitwarden.annotation.OmitFromCoverage
import com.bitwarden.ui.platform.components.model.SupportingLabelData
import com.bitwarden.ui.platform.components.util.rememberVectorPainter
import com.bitwarden.ui.platform.feature.settings.appearance.model.AppTheme
import com.bitwarden.ui.platform.resource.BitwardenDrawable
import com.bitwarden.ui.platform.resource.BitwardenString
import com.bitwarden.ui.platform.theme.BitwardenTheme

/**
 * A label that marks a Premium feature as included in the user's Premium trial: a decorative
 * diamond followed by "Included in your trial" in the accent color. Screen readers read only the
 * text.
 *
 * @param modifier The [Modifier] to apply to this label.
 */
@Composable
fun BitwardenPremiumTrialLabel(
    modifier: Modifier = Modifier,
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(space = 8.dp),
        modifier = modifier.testTag(tag = "PremiumTrialLabel"),
    ) {
        Icon(
            painter = rememberVectorPainter(id = BitwardenDrawable.ic_diamond_small),
            contentDescription = null,
            tint = BitwardenTheme.colorScheme.accent.foregroundPrimaryStrong,
        )
        Text(
            text = stringResource(id = BitwardenString.included_in_your_trial),
            style = BitwardenTheme.typography.labelMedium,
            color = BitwardenTheme.colorScheme.accent.foregroundPrimaryStrong,
        )
    }
}

/**
 * Creates the [SupportingLabelData] that marks a menu or dialog row as a Premium feature included
 * in the user's Premium trial: "Included in your trial" beneath the row's text and a decorative
 * diamond at the end of the row, both in the accent color.
 */
@Composable
fun premiumTrialSupportingLabelData(): SupportingLabelData =
    SupportingLabelData(
        text = stringResource(id = BitwardenString.included_in_your_trial),
        color = BitwardenTheme.colorScheme.accent.foregroundPrimaryStrong,
        iconRes = BitwardenDrawable.ic_diamond_small,
    )

@OmitFromCoverage
@Preview
@Composable
private fun BitwardenPremiumTrialLabel_Preview() {
    BitwardenTheme {
        Column {
            BitwardenPremiumTrialLabel(modifier = Modifier.padding(all = 16.dp))
        }
    }
}

@OmitFromCoverage
@Preview
@Composable
private fun BitwardenPremiumTrialLabel_PreviewDark() {
    BitwardenTheme(theme = AppTheme.DARK) {
        Column {
            BitwardenPremiumTrialLabel(modifier = Modifier.padding(all = 16.dp))
        }
    }
}
