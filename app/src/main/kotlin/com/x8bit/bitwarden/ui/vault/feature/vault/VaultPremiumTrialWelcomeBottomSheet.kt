package com.x8bit.bitwarden.ui.vault.feature.vault

import android.content.res.Configuration
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.bitwarden.ui.platform.base.util.standardHorizontalMargin
import com.bitwarden.ui.platform.components.bottomsheet.BitwardenModalBottomSheetWithoutTopBar
import com.bitwarden.ui.platform.components.button.BitwardenFilledButton
import com.bitwarden.ui.platform.components.util.rememberVectorPainter
import com.bitwarden.ui.platform.resource.BitwardenDrawable
import com.bitwarden.ui.platform.resource.BitwardenPlurals
import com.bitwarden.ui.platform.resource.BitwardenString
import com.bitwarden.ui.platform.theme.BitwardenTheme
import com.bitwarden.ui.util.Text
import com.bitwarden.ui.util.asText
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.persistentListOf

/**
 * The bottom sheet that welcomes a user to their reverse Premium trial.
 *
 * @param isVisible Whether the bottom sheet is shown.
 * @param trialLengthDays The number of days of Premium the trial gives.
 * @param onDismiss Invoked once the bottom sheet has been dismissed, whether by the continue
 * button, swiping it down, or pressing back.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun VaultPremiumTrialWelcomeBottomSheet(
    isVisible: Boolean,
    trialLengthDays: Int,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
) {
    BitwardenModalBottomSheetWithoutTopBar(
        showBottomSheet = isVisible,
        onDismiss = onDismiss,
        modifier = modifier.statusBarsPadding(),
    ) { animatedOnDismiss ->
        VaultPremiumTrialWelcomeContent(
            trialLengthDays = trialLengthDays,
            onContinueClick = animatedOnDismiss,
        )
    }
}

@Composable
private fun VaultPremiumTrialWelcomeContent(
    trialLengthDays: Int,
    onContinueClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState()),
    ) {
        Spacer(modifier = Modifier.height(height = 32.dp))
        Image(
            painter = rememberVectorPainter(id = BitwardenDrawable.ill_vault),
            contentDescription = null,
            modifier = Modifier
                .standardHorizontalMargin()
                .size(size = 100.dp),
        )
        Spacer(modifier = Modifier.height(height = 24.dp))
        Text(
            text = stringResource(id = BitwardenString.welcome_to_your_free_bitwarden_vault),
            style = BitwardenTheme.typography.titleMedium,
            color = BitwardenTheme.colorScheme.text.primary,
            textAlign = TextAlign.Center,
            modifier = Modifier.standardHorizontalMargin(),
        )
        Spacer(modifier = Modifier.height(height = 8.dp))
        Text(
            text = pluralStringResource(
                id = BitwardenPlurals.weve_unlocked_premium_for_your_first_x_days_no_card_needed,
                count = trialLengthDays,
                trialLengthDays,
            ),
            style = BitwardenTheme.typography.bodyMedium,
            color = BitwardenTheme.colorScheme.text.primary,
            textAlign = TextAlign.Center,
            modifier = Modifier.standardHorizontalMargin(),
        )
        Spacer(modifier = Modifier.height(height = 24.dp))
        PremiumTrialBenefits(
            modifier = Modifier
                .fillMaxWidth()
                .standardHorizontalMargin()
                .padding(horizontal = 16.dp),
        )
        Spacer(modifier = Modifier.height(height = 12.dp))
        BitwardenFilledButton(
            label = stringResource(id = BitwardenString.continue_text),
            onClick = onContinueClick,
            modifier = Modifier
                .standardHorizontalMargin()
                .fillMaxWidth(),
        )
        Spacer(modifier = Modifier.height(height = 16.dp))
        Spacer(modifier = Modifier.navigationBarsPadding())
    }
}

@Composable
private fun PremiumTrialBenefits(
    modifier: Modifier = Modifier,
    benefits: ImmutableList<Text> = persistentListOf(
        BitwardenString.breeze_through_2fa_with_built_in_codes.asText(),
        BitwardenString.keep_documents_safe_and_encrypted.asText(),
        BitwardenString.share_files_securely_with_anyone_using_send.asText(),
        BitwardenString.archive_items_you_dont_need_without_deleting_them.asText(),
    ),
) {
    Column(modifier = modifier) {
        benefits.forEach {
            Row(verticalAlignment = Alignment.Top) {
                Icon(
                    painter = rememberVectorPainter(id = BitwardenDrawable.ic_checkmark_small),
                    contentDescription = null,
                    tint = BitwardenTheme.colorScheme.icon.secondary,
                    // Center the icon on the first line of text.
                    modifier = Modifier.padding(top = 2.dp),
                )
                Spacer(modifier = Modifier.width(width = 8.dp))
                Text(
                    text = it(),
                    style = BitwardenTheme.typography.bodyMedium,
                    color = BitwardenTheme.colorScheme.text.primary,
                )
            }
            Spacer(modifier = Modifier.height(height = 12.dp))
        }
    }
}

@Preview(name = "Light theme")
@Preview(name = "Dark theme", uiMode = Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun VaultPremiumTrialWelcomeContent_preview() {
    BitwardenTheme {
        Column(
            modifier = Modifier.background(BitwardenTheme.colorScheme.background.primary),
        ) {
            VaultPremiumTrialWelcomeContent(
                trialLengthDays = 30,
                onContinueClick = {},
            )
        }
    }
}
