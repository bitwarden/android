package com.x8bit.bitwarden.data.billing.manager

import com.bitwarden.core.data.manager.dispatcher.DispatcherManager
import com.bitwarden.core.data.manager.model.FlagKey
import com.bitwarden.data.manager.appstate.AppStateManager
import com.x8bit.bitwarden.data.auth.datasource.disk.AuthDiskSource
import com.x8bit.bitwarden.data.auth.datasource.disk.model.UserStateJson
import com.x8bit.bitwarden.data.billing.repository.model.PremiumTrialState
import com.x8bit.bitwarden.data.platform.manager.FeatureFlagManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.stateIn
import java.time.Clock
import java.time.Duration
import java.time.Instant
import java.time.temporal.ChronoUnit

/**
 * Default implementation of [PremiumTrialManager].
 */
class PremiumTrialManagerImpl(
    private val authDiskSource: AuthDiskSource,
    private val featureFlagManager: FeatureFlagManager,
    appStateManager: AppStateManager,
    private val clock: Clock,
    dispatcherManager: DispatcherManager,
) : PremiumTrialManager {

    private val unconfinedScope = CoroutineScope(dispatcherManager.unconfined)

    @OptIn(ExperimentalCoroutinesApi::class)
    override val premiumTrialStateFlow: StateFlow<PremiumTrialState> =
        combine(
            authDiskSource.userStateFlow,
            featureFlagManager.getFeatureFlagFlow(FlagKey.ReversePremiumTrial),
            // The delays below do not count time the device spends asleep, so the timers are
            // restarted each time the app changes foreground state.
            appStateManager.appForegroundStateFlow,
        ) { userStateJson, isReversePremiumTrialEnabled, appForegroundState ->
            // While the reverse Premium trial is turned off, the stored end date is ignored.
            userStateJson
                .activePremiumTrialEndDate()
                .takeIf { isReversePremiumTrialEnabled }
                ?.let { it to appForegroundState }
        }
            .distinctUntilChanged()
            .flatMapLatest { trialEndDateAndState ->
                trialEndDateAndState
                    ?.first
                    ?.let { premiumTrialStateChangesFlow(trialEndDate = it) }
                    ?: flowOf(PremiumTrialState.None)
            }
            .stateIn(
                scope = unconfinedScope,
                started = SharingStarted.Eagerly,
                initialValue = authDiskSource
                    .userState
                    .activePremiumTrialEndDate()
                    ?.takeIf { featureFlagManager.getFeatureFlag(FlagKey.ReversePremiumTrial) }
                    ?.toPremiumTrialState(clock = clock)
                    ?: PremiumTrialState.None,
            )

    /**
     * Emits the [PremiumTrialState] for a trial ending at [trialEndDate], then again each time the
     * number of days remaining drops and once more when the trial ends.
     */
    private fun premiumTrialStateChangesFlow(
        trialEndDate: Instant,
    ): Flow<PremiumTrialState> = flow {
        var trialState = trialEndDate.toPremiumTrialState(clock = clock)
        emit(trialState)
        // One wait per day remaining. The count is bounded so that a clock which does not
        // advance cannot keep this looping.
        var waitsLeft = (trialState as? PremiumTrialState.Active)?.daysRemaining ?: 0
        while (waitsLeft > 0) {
            val activeState = trialState as? PremiumTrialState.Active ?: break
            val nextChange = trialEndDate
                .atZone(clock.zone)
                .minusDays(activeState.daysRemaining - 1L)
                .toInstant()
            val millisUntilNextChange = Duration.between(clock.instant(), nextChange).toMillis()
            delay(timeMillis = millisUntilNextChange.coerceAtLeast(0L) + 1L)
            trialState = trialEndDate.toPremiumTrialState(clock = clock)
            emit(trialState)
            waitsLeft--
        }
    }
}

/**
 * Returns the end date of the active user's reverse Premium trial, or `null` when there is no
 * active user, the user has no trial, or the user has Premium from a subscription or an
 * organization.
 */
private fun UserStateJson?.activePremiumTrialEndDate(): Instant? =
    this
        ?.activeAccount
        ?.profile
        ?.takeUnless { it.hasPremiumPersonally == true || it.hasPremiumFromOrganization == true }
        ?.premiumTrialEndDate

/**
 * Returns the [PremiumTrialState] of a trial that ends at this [Instant], based on the provided
 * [clock]. The days remaining are calendar days in the clock's time zone, with a partial day
 * counted as a whole one.
 */
private fun Instant.toPremiumTrialState(clock: Clock): PremiumTrialState {
    val now = clock.instant().atZone(clock.zone)
    val end = this.atZone(clock.zone)
    if (!now.isBefore(end)) return PremiumTrialState.Ended(endDate = this)
    val wholeDays = ChronoUnit.DAYS.between(now, end)
    val partialDays = if (now.plusDays(wholeDays).isBefore(end)) 1L else 0L
    return PremiumTrialState.Active(
        endDate = this,
        daysRemaining = (wholeDays + partialDays).toInt(),
    )
}
