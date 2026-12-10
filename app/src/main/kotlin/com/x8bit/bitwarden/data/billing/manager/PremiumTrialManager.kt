package com.x8bit.bitwarden.data.billing.manager

import com.x8bit.bitwarden.data.billing.model.PremiumTrialRowState
import com.x8bit.bitwarden.data.billing.repository.model.PremiumTrialState
import kotlinx.coroutines.flow.StateFlow

/**
 * Manages the active user's reverse Premium trial: the limited time for which a new Free account
 * is given Premium features. Everything here reports no trial while the reverse Premium trial
 * feature flag is off.
 */
interface PremiumTrialManager {
    /**
     * Emits the active user's current [PremiumTrialState]. It changes on its own as the days
     * remaining count down and when the trial ends.
     */
    val premiumTrialStateFlow: StateFlow<PremiumTrialState>

    /**
     * Emits the [PremiumTrialRowState] of the row that tells a Free user about their reverse
     * Premium trial on the vault: while it runs, then for 7 days after it ends until the user
     * acknowledges the end with [acknowledgePremiumTrialEnd]. It changes on its own as the trial
     * counts down and when those 7 days are over. While the row is shown,
     * [premiumCardStateFlow] does not offer the upgrade card.
     */
    val premiumTrialRowStateFlow: StateFlow<PremiumTrialRowState>

    /**
     * Emits whether the active user has acknowledged the end of their reverse Premium trial with
     * [acknowledgePremiumTrialEnd].
     */
    val isPremiumTrialEndAcknowledgedFlow: StateFlow<Boolean>

    /**
     * Emits `true` once the active user has acknowledged the end of their reverse Premium trial
     * until they have been told that they are on the Free plan, and `false` otherwise.
     */
    val shouldShowPremiumTrialFreePlanDialogFlow: StateFlow<Boolean>

    /**
     * Emits the length in days of the active user's reverse Premium trial: the time from when the
     * account was created to when the trial ends. Emits the usual trial length when that cannot
     * be worked out.
     */
    val premiumTrialLengthDaysFlow: StateFlow<Int>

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
     * Marks the reverse Premium trial welcome as shown for the current user, so that it is not
     * shown again.
     */
    fun markPremiumTrialWelcomeShown()

    /**
     * Marks the reminder shown on the last day of the reverse Premium trial as shown for the
     * current user, so that it is not shown again.
     */
    fun markPremiumTrialLastDayDialogShown()

    /**
     * Records that the current user has acknowledged the end of their reverse Premium trial and
     * continues on the Free plan. This only changes what this device shows.
     */
    fun acknowledgePremiumTrialEnd()

    /**
     * Marks the dialog telling the current user that they are on the Free plan after their
     * reverse Premium trial as shown, so that it is not shown again.
     */
    fun markPremiumTrialFreePlanDialogShown()
}
