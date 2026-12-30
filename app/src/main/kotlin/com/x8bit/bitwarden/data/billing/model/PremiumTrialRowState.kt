package com.x8bit.bitwarden.data.billing.model

/**
 * The row at the top of the vault that tells a user about their reverse Premium trial.
 */
sealed class PremiumTrialRowState {

    /**
     * The row is not shown.
     */
    data object None : PremiumTrialRowState()

    /**
     * The trial is running.
     *
     * @property daysRemaining The number of days left in the trial.
     */
    data class Active(
        val daysRemaining: Int,
    ) : PremiumTrialRowState()

    /**
     * The trial is in its last days.
     *
     * @property daysRemaining The number of days left in the trial.
     */
    data class EndingSoon(
        val daysRemaining: Int,
    ) : PremiumTrialRowState()

    /**
     * The trial has ended recently and the user has not acknowledged it.
     */
    data object Ended : PremiumTrialRowState()
}
