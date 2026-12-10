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
     * Premium trial on the vault. It changes on its own as the trial counts down. While the row
     * is shown, [premiumCardStateFlow] does not offer the upgrade card.
     */
    val premiumTrialRowStateFlow: StateFlow<PremiumTrialRowState>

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
     * Marks the reverse Premium trial welcome as shown for the current user, so that it is not
     * shown again.
     */
    fun markPremiumTrialWelcomeShown()
}
