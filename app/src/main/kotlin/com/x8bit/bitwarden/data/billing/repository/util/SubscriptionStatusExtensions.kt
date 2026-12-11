package com.x8bit.bitwarden.data.billing.repository.util

import com.x8bit.bitwarden.data.billing.repository.model.PremiumSubscriptionStatus
import com.x8bit.bitwarden.data.billing.repository.model.SubscriptionStatusState

/**
 * Returns `true` when this status should route the Plan screen to the Premium view even
 * if `Account.isPremium=false`. Trouble states (canceled, past due, paused, update payment)
 * carry enough context to render a status badge and Manage/Resubscribe affordances, which
 * the Free view does not surface.
 */
fun PremiumSubscriptionStatus.isPremiumViewEligible(): Boolean = when (this) {
    PremiumSubscriptionStatus.CANCELED,
    PremiumSubscriptionStatus.EXPIRED,
    PremiumSubscriptionStatus.PAST_DUE,
    PremiumSubscriptionStatus.PAUSED,
    PremiumSubscriptionStatus.PENDING_CANCELLATION,
    PremiumSubscriptionStatus.UNPAID,
    PremiumSubscriptionStatus.UPDATE_PAYMENT,
        -> true

    PremiumSubscriptionStatus.ACTIVE -> false
}

/**
 * Returns `true` when the current [SubscriptionStatusState] indicates that the Plan screen
 * should render the Premium view, even if the user account's `isPremium` flag is `false`.
 */
fun SubscriptionStatusState.isPremiumViewEligible(): Boolean =
    this is SubscriptionStatusState.Available && this.status.isPremiumViewEligible()
