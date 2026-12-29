package com.x8bit.bitwarden.ui.vault.feature.vault

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import com.bitwarden.ui.platform.components.dialog.BitwardenBasicDialog
import com.bitwarden.ui.platform.resource.BitwardenString

/**
 * The dialog that tells the user that they are on the Free plan after they acknowledged the end
 * of their reverse Premium trial. It says where to upgrade: in Settings when the user can upgrade
 * from the app, and in the Bitwarden web app otherwise.
 *
 * @param isInAppUpgradeAvailable Whether the user can upgrade from the app.
 * @param onDismiss Invoked when the user dismisses the dialog.
 */
@Composable
fun VaultPremiumTrialFreePlanDialog(
    isInAppUpgradeAvailable: Boolean,
    onDismiss: () -> Unit,
) {
    BitwardenBasicDialog(
        title = stringResource(id = BitwardenString.youre_on_a_free_plan_now),
        message = if (isInAppUpgradeAvailable) {
            val message = stringResource(id = BitwardenString.nothing_was_deleted_upgrade_anytime)
            val howToUpgrade = stringResource(
                id = BitwardenString.to_upgrade_go_to_settings_and_select_plan,
            )
            "$message\n\n$howToUpgrade"
        } else {
            stringResource(id = BitwardenString.nothing_was_deleted_upgrade_anytime_in_the_web_app)
        },
        confirmButtonLabel = stringResource(id = BitwardenString.got_it),
        onDismissRequest = onDismiss,
    )
}
