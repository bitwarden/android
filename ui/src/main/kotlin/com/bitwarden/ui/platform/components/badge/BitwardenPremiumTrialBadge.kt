package com.bitwarden.ui.platform.components.badge

import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.bitwarden.annotation.OmitFromCoverage
import com.bitwarden.ui.platform.components.util.rememberVectorPainter
import com.bitwarden.ui.platform.feature.settings.appearance.model.AppTheme
import com.bitwarden.ui.platform.resource.BitwardenDrawable
import com.bitwarden.ui.platform.theme.BitwardenTheme

/**
 * A pill-shaped badge for the user's Premium trial: a decorative diamond followed by the [label],
 * in the accent colors. Screen readers read only the [label].
 *
 * @param label The text to display in the badge, such as the number of days left in the trial.
 * @param modifier The [Modifier] to apply to this badge.
 */
@Composable
fun BitwardenPremiumTrialBadge(
    label: String,
    modifier: Modifier = Modifier,
) {
    Surface(
        shape = BitwardenTheme.shapes.badge,
        color = BitwardenTheme.colorScheme.accent.backgroundPrimarySoft,
        modifier = modifier
            .height(height = 24.dp)
            .border(
                width = 1.dp,
                color = BitwardenTheme.colorScheme.accent.borderPrimarySoft,
                shape = BitwardenTheme.shapes.badge,
            )
            .testTag(tag = "PremiumTrialBadge"),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(space = 4.dp),
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
        ) {
            Icon(
                painter = rememberVectorPainter(id = BitwardenDrawable.ic_diamond_small),
                contentDescription = null,
                tint = BitwardenTheme.colorScheme.accent.foregroundPrimaryStrong,
            )
            Text(
                text = label,
                style = BitwardenTheme.typography.labelMedium,
                color = BitwardenTheme.colorScheme.accent.foregroundPrimaryStrong,
            )
        }
    }
}

@OmitFromCoverage
@Preview
@Composable
private fun BitwardenPremiumTrialBadge_Preview() {
    BitwardenTheme {
        Column {
            BitwardenPremiumTrialBadge(label = "30 days", modifier = Modifier.padding(all = 16.dp))
        }
    }
}

@OmitFromCoverage
@Preview
@Composable
private fun BitwardenPremiumTrialBadge_PreviewDark() {
    BitwardenTheme(theme = AppTheme.DARK) {
        Column {
            BitwardenPremiumTrialBadge(label = "30 days", modifier = Modifier.padding(all = 16.dp))
        }
    }
}
