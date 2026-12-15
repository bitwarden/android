package com.x8bit.bitwarden.ui.platform.components.footer

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import com.bitwarden.ui.platform.components.text.BitwardenHyperTextLink
import com.bitwarden.ui.platform.resource.BitwardenString
import com.bitwarden.ui.platform.theme.BitwardenTheme

/**
 * A footer that informs the user that desktop app autofill can only be used with the Bitwarden
 * desktop app, along with a "Learn more" link to an external resource.
 *
 * @param onLearnMoreClick Invoked when the user clicks the "Learn more" link.
 * @param modifier The [Modifier] to be applied to the footer.
 */
@Composable
fun DesktopAppsFooter(
    onLearnMoreClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    BitwardenHyperTextLink(
        annotatedResId = BitwardenString
            .desktop_app_autofill_can_only_be_used_on_the_bitwarden_desktop_app_learn_more,
        annotationKey = "learnMore",
        accessibilityString = stringResource(id = BitwardenString.learn_more),
        onClick = onLearnMoreClick,
        style = BitwardenTheme.typography.bodySmall,
        color = BitwardenTheme.colorScheme.text.secondary,
        textAlign = TextAlign.Start,
        isExternalLink = true,
        modifier = modifier,
    )
}
