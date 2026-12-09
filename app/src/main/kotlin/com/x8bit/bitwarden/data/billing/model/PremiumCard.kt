package com.x8bit.bitwarden.data.billing.model

/**
 * Represents which premium card should be displayed.
 */
enum class PremiumCard {
    UPGRADE,
    NEEDS_ATTENTION,

    /**
     * The card that reminds a user in the last days of a reverse Premium trial that it ends soon.
     */
    PREMIUM_TRIAL_ENDING_SOON,

    /**
     * The card that tells a user that their reverse Premium trial has ended.
     */
    PREMIUM_TRIAL_ENDED,
    NONE,
}
