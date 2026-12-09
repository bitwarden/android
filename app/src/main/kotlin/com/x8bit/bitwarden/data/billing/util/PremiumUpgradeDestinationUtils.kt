package com.x8bit.bitwarden.data.billing.util

import com.bitwarden.data.repository.model.Environment
import com.bitwarden.data.repository.util.baseWebVaultUrlOrDefault
import com.x8bit.bitwarden.data.billing.manager.PremiumStateManager
import com.x8bit.bitwarden.data.billing.model.PremiumUpgradeDestination

/**
 * Returns where every "Upgrade to Premium" entry point should send the user: the in-app
 * Plan screen when the in-app upgrade is available, or the web vault's Premium upgrade page
 * for the given [environment] otherwise.
 */
fun PremiumStateManager.getPremiumUpgradeDestination(
    environment: Environment,
): PremiumUpgradeDestination =
    if (isInAppUpgradeAvailable()) {
        PremiumUpgradeDestination.PlanScreen
    } else {
        PremiumUpgradeDestination.WebVault(
            url = "${environment.baseWebVaultUrlOrDefault}/#/settings/subscription/premium" +
                "?callToAction=upgradeToPremium",
        )
    }
