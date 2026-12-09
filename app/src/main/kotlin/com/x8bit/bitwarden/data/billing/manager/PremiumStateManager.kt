package com.x8bit.bitwarden.data.billing.manager

import com.x8bit.bitwarden.data.billing.model.PremiumCard
import com.x8bit.bitwarden.data.billing.model.PremiumTrialRowState
import com.x8bit.bitwarden.data.billing.repository.model.PremiumTrialState
import com.x8bit.bitwarden.data.billing.repository.model.SubscriptionStatusState
import com.x8bit.bitwarden.data.billing.repository.model.UpgradeLifecycleState
import kotlinx.coroutines.flow.StateFlow

/**
 * URL opened when the user taps the "Learn more" CTA on the "Upgraded to Premium" action card.
 */
const val UPGRADED_TO_PREMIUM_LEARN_MORE_URL: String =
    "https://bitwarden.com/help/password-manager-plans/"

/**
 * Manages Premium upgrade state for the active user.
 */
interface PremiumStateManager {

    /**
     * Emits a [PremiumCard] for the current user indicating what Premium card should be displayed.
     */
    val premiumCardStateFlow: StateFlow<PremiumCard>

    /**
     * Emits `true` while the active user is eligible to see the "Upgraded to Premium" action
     * card and `false` otherwise. Eligibility persists across app launches until the user
     * consumes the card via [dismissUpgradedToPremiumCard].
     */
    val isUpgradedToPremiumCardEligibleFlow: StateFlow<Boolean>

    /**
     * Emits `true` when the active user is eligible to see the Plan row in Settings, or `false`
     * otherwise.
     */
    val isPlanRowEligibleFlow: StateFlow<Boolean>

    /**
     * Emits `true` when the plan badge should be shown for the active user.
     */
    val shouldShowPlanBadgeFlow: StateFlow<Boolean>

    /**
     * Emits the active user's latest [SubscriptionStatusState].
     */
    val subscriptionStatusStateFlow: StateFlow<SubscriptionStatusState>

    /**
     * Emits the active user's current [UpgradeLifecycleState].
     */
    val upgradeLifecycleStateFlow: StateFlow<UpgradeLifecycleState>

    /**
     * Emits the active user's current [PremiumTrialState]. It changes on its own as the days
     * remaining count down and when the trial ends.
     */
    val premiumTrialStateFlow: StateFlow<PremiumTrialState>

    /**
     * Emits the [PremiumTrialRowState] of the row that tells a Free user about their reverse
     * Premium trial on the vault. It changes on its own as the trial counts down. While the row
     * is shown, [premiumCardStateFlow] does not offer the upgrade card.
     */
    val premiumTrialRowStateFlow: StateFlow<PremiumTrialRowState>

    /**
     * Emits `true` while the active user is in a reverse Premium trial with more than 5 days
     * remaining and has not yet been shown the trial welcome, and `false` otherwise.
     */
    val shouldShowPremiumTrialWelcomeFlow: StateFlow<Boolean>

    /**
     * Emits `true` while the active user is on the last day of a reverse Premium trial, has not
     * bought Premium and has not yet been shown the last day reminder, and `false` otherwise.
     */
    val shouldShowPremiumTrialLastDayDialogFlow: StateFlow<Boolean>

    /**
     * Emits whether the current state should be treated as self-hosted for premium upgrade
     * gating. Reactive equivalent of [isSelfHosted].
     */
    val isSelfHostedFlow: StateFlow<Boolean>

    /**
     * `true` when the current state should be treated as self-hosted for premium upgrade
     * gating, or `false` otherwise.
     */
    val isSelfHosted: Boolean

    /**
     * Emits whether the in-app upgrade flow is available. Reactive equivalent of
     * [isInAppUpgradeAvailable].
     */
    val isInAppUpgradeAvailableFlow: StateFlow<Boolean>

    /**
     * Returns `true` when the in-app upgrade flow is available, or `false` otherwise.
     */
    fun isInAppUpgradeAvailable(): Boolean

    /**
     * Marks the Premium upgrade banner as dismissed for the current user.
     */
    fun dismissPremiumUpgradeBanner()

    /**
     * Marks the "Upgraded to Premium" action card as consumed for the current user. This is
     * called for both the dismiss (X) and Learn more interactions — once consumed, the card
     * never re-appears for that user.
     */
    fun dismissUpgradedToPremiumCard()

    /**
     * Marks the reverse Premium trial welcome as shown for the current user, so that it is not
     * shown again.
     */
    fun markPremiumTrialWelcomeShown()

    /**
     * Marks the action card reminding the user that their reverse Premium trial ends soon as
     * dismissed for the current user, so that it is not shown again.
     */
    fun dismissPremiumTrialEndingSoonCard()

    /**
     * Marks the reminder shown on the last day of the reverse Premium trial as shown for the
     * current user, so that it is not shown again.
     */
    fun markPremiumTrialLastDayDialogShown()

    /**
     * Marks the action card telling the user that their reverse Premium trial has ended as
     * dismissed for the current user, so that it is not shown again.
     */
    fun dismissPremiumTrialEndedCard()

    /**
     * Marks the plan badge as dismissed for the current user so it is no longer shown.
     */
    fun dismissPlanBadge()

    /**
     * Marks the active user as having a Premium upgrade in flight (Stripe checkout completed
     * but the server has not yet flipped `isPremium`).
     */
    fun markPremiumUpgradePending(userId: String)
}
