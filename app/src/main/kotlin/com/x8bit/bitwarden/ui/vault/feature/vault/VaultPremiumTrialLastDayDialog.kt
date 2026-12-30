package com.x8bit.bitwarden.ui.vault.feature.vault

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import com.bitwarden.ui.platform.components.dialog.BitwardenBasicDialog
import com.bitwarden.ui.platform.components.dialog.BitwardenTwoButtonDialog
import com.bitwarden.ui.platform.resource.BitwardenString

/**
 * The reminder shown on the last day of a reverse Premium trial. When the user can upgrade from
 * the app it offers to keep Premium; otherwise it points to the Bitwarden web app.
 *
 * @param isInAppUpgradeAvailable Whether the user can upgrade from the app.
 * @param monthlyPriceText The formatted monthly price of Premium, or `null` when it is not known.
 * @param onKeepPremiumClick Invoked when the user chooses to keep Premium.
 * @param onDismiss Invoked when the user dismisses the dialog without upgrading.
 */
@Composable
fun VaultPremiumTrialLastDayDialog(
    isInAppUpgradeAvailable: Boolean,
    monthlyPriceText: String?,
    onKeepPremiumClick: () -> Unit,
    onDismiss: () -> Unit,
) {
    val title = stringResource(id = BitwardenString.your_premium_trial_ends_in_1_day)
    if (isInAppUpgradeAvailable) {
        BitwardenTwoButtonDialog(
            title = title,
            message = withMonthlyPrice(
                text = stringResource(id = BitwardenString.upgrade_now_to_keep_using_premium),
                monthlyPriceText = monthlyPriceText,
            ),
            confirmButtonText = stringResource(id = BitwardenString.keep_premium),
            dismissButtonText = stringResource(id = BitwardenString.not_now),
            onConfirmClick = onKeepPremiumClick,
            onDismissClick = onDismiss,
            onDismissRequest = onDismiss,
        )
    } else {
        BitwardenBasicDialog(
            title = title,
            message = stringResource(
                id = BitwardenString.when_your_trial_ends_youll_switch_to_the_free_plan,
            ),
            confirmButtonLabel = stringResource(id = BitwardenString.got_it),
            onDismissRequest = onDismiss,
        )
    }
}

/**
 * Returns the [text] of the reminder followed by the monthly price of Premium, or the [text]
 * alone when the [monthlyPriceText] is not known.
 */
@Composable
private fun withMonthlyPrice(
    text: String,
    monthlyPriceText: String?,
): String =
    monthlyPriceText
        ?.let {
            "$text ${stringResource(id = BitwardenString.x_per_month_cancel_anytime, it)}"
        }
        ?: text
