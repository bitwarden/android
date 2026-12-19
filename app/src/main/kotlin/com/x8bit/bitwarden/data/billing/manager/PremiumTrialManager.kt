package com.x8bit.bitwarden.data.billing.manager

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
}
