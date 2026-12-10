package com.x8bit.bitwarden.data.billing.repository.model

import java.time.Instant

/**
 * The usual number of days of Premium a new Free account is given by a reverse Premium trial.
 * The server sets each trial's actual end date, so this is only used to describe the trial when
 * its length cannot be worked out from the account.
 */
const val DEFAULT_PREMIUM_TRIAL_LENGTH_DAYS: Int = 30

/**
 * Represents the active user's reverse Premium trial: Premium features given to a new Free
 * account for a limited time, with no subscription.
 */
sealed class PremiumTrialState {

    /**
     * The user has no trial, or has bought Premium since it started.
     */
    data object None : PremiumTrialState()

    /**
     * The trial is running and the user has Premium features until [endDate].
     *
     * @property endDate When the trial ends.
     * @property daysRemaining The number of days left, counting a started day as a whole one, so
     * this is never below 1.
     */
    data class Active(
        val endDate: Instant,
        val daysRemaining: Int,
    ) : PremiumTrialState()

    /**
     * The trial ended at [endDate] and the user has not bought Premium.
     */
    data class Ended(
        val endDate: Instant,
    ) : PremiumTrialState()
}
