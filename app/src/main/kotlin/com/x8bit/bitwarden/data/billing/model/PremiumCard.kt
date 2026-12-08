package com.x8bit.bitwarden.data.billing.model

/**
 * Represents which premium card should be displayed.
 */
enum class PremiumCard {
    UPGRADE,
    NEEDS_ATTENTION,

    /**
     * The card that tells a user in a reverse Premium trial how many days they have left.
     */
    PREMIUM_TRIAL,
    NONE,
}
