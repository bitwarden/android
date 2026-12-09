package com.x8bit.bitwarden.data.billing.model

/**
 * Where the user should be sent when they choose to upgrade to Premium.
 */
sealed class PremiumUpgradeDestination {
    /**
     * The in-app Plan screen, where the upgrade is completed inside the app.
     */
    data object PlanScreen : PremiumUpgradeDestination()

    /**
     * The web vault's Premium upgrade page, opened at [url].
     */
    data class WebVault(val url: String) : PremiumUpgradeDestination()
}
