package com.x8bit.bitwarden.data.billing.manager

import com.bitwarden.core.data.manager.dispatcher.DispatcherManager
import com.bitwarden.core.data.manager.model.FlagKey
import com.bitwarden.data.manager.appstate.AppStateManager
import com.x8bit.bitwarden.data.auth.datasource.disk.AuthDiskSource
import com.x8bit.bitwarden.data.auth.datasource.disk.model.UserStateJson
import com.x8bit.bitwarden.data.auth.repository.util.activeUserIdChangesFlow
import com.x8bit.bitwarden.data.billing.model.PremiumTrialRowState
import com.x8bit.bitwarden.data.billing.repository.model.PremiumTrialState
import com.x8bit.bitwarden.data.billing.repository.model.UpgradeLifecycleState
import com.x8bit.bitwarden.data.platform.datasource.disk.SettingsDiskSource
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
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import java.time.Clock
import java.time.Duration
import java.time.Instant
import java.time.temporal.ChronoUnit

/**
 * Default implementation of [PremiumTrialManager].
 */
@Suppress("LongParameterList")
class PremiumTrialManagerImpl(
    private val authDiskSource: AuthDiskSource,
    private val settingsDiskSource: SettingsDiskSource,
    private val featureFlagManager: FeatureFlagManager,
    private val premiumStateManager: PremiumStateManager,
    appStateManager: AppStateManager,
    private val clock: Clock,
    dispatcherManager: DispatcherManager,
) : PremiumTrialManager {

    private val unconfinedScope = CoroutineScope(dispatcherManager.unconfined)

    // Declared before premiumTrialRowStateFlow, which reads it while being initialized.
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
     * Only Free users are shown the row, so that it is gone while a purchase is being confirmed.
     */
    override val premiumTrialRowStateFlow: StateFlow<PremiumTrialRowState> =
        combine(
            premiumTrialStateFlow,
            premiumStateManager.upgradeLifecycleStateFlow,
        ) { trialState, lifecycle ->
            trialState.toPremiumTrialRowState(lifecycle = lifecycle)
        }
            .stateIn(
                scope = unconfinedScope,
                started = SharingStarted.Eagerly,
                initialValue = premiumTrialStateFlow
                    .value
                    .toPremiumTrialRowState(
                        lifecycle = premiumStateManager.upgradeLifecycleStateFlow.value,
                    ),
            )

    override val premiumTrialLengthDaysFlow: StateFlow<Int?> =
        authDiskSource
            .userStateFlow
            .map { it.activePremiumTrialLengthDays() }
            .stateIn(
                scope = unconfinedScope,
                started = SharingStarted.Eagerly,
                initialValue = authDiskSource.userState.activePremiumTrialLengthDays(),
            )

    @OptIn(ExperimentalCoroutinesApi::class)
    override val shouldShowPremiumTrialWelcomeFlow: StateFlow<Boolean> =
        combine(
            premiumTrialStateFlow,
            premiumTrialLengthDaysFlow,
            authDiskSource.activeUserIdChangesFlow.flatMapLatest { userId ->
                userId
                    ?.let { id ->
                        settingsDiskSource
                            .getPremiumTrialWelcomeShownFlow(userId = id)
                            .map { it ?: false }
                    }
                    ?: flowOf(true)
            },
        ) { trialState, trialLengthDays, isWelcomeShown ->
            trialState is PremiumTrialState.Active &&
                trialState.daysRemaining > PREMIUM_TRIAL_WELCOME_MINIMUM_DAYS_REMAINING &&
                trialLengthDays != null &&
                !isWelcomeShown
        }
            .stateIn(
                scope = unconfinedScope,
                started = SharingStarted.Eagerly,
                initialValue = false,
            )

    override fun markPremiumTrialWelcomeShown() {
        val activeUserId = authDiskSource.userState?.activeUserId ?: return
        settingsDiskSource.storePremiumTrialWelcomeShown(
            userId = activeUserId,
            isShown = true,
        )
    }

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
 * Returns the length in days of the active user's reverse Premium trial, from the account's
 * creation date to the trial's end date, rounded to the nearest day. Returns `null` when either
 * date is missing or the trial would be shorter than a day.
 */
private fun UserStateJson?.activePremiumTrialLengthDays(): Int? {
    val profile = this?.activeAccount?.profile
    val creationDate = profile?.creationDate ?: return null
    val trialEndDate = profile.premiumTrialEndDate ?: return null
    return Duration
        .between(creationDate, trialEndDate)
        .plusHours(HOURS_TO_ROUND_TO_NEAREST_DAY)
        .toDays()
        .takeIf { it >= 1L }
        ?.toInt()
}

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

/**
 * Returns the [PremiumTrialRowState] for a user with this [PremiumTrialState] in the given
 * [lifecycle].
 */
private fun PremiumTrialState.toPremiumTrialRowState(
    lifecycle: UpgradeLifecycleState,
): PremiumTrialRowState {
    if (lifecycle != UpgradeLifecycleState.Free) return PremiumTrialRowState.None
    return when (this) {
        is PremiumTrialState.Active -> PremiumTrialRowState.Active(daysRemaining = daysRemaining)
        is PremiumTrialState.Ended,
        PremiumTrialState.None,
            -> PremiumTrialRowState.None
    }
}

/**
 * With this many days remaining or fewer, the trial welcome is skipped: the end-of-trial reminder
 * covers those users.
 */
private const val PREMIUM_TRIAL_WELCOME_MINIMUM_DAYS_REMAINING: Int = 5

/**
 * Added to a length of time before truncating it to whole days, to round to the nearest day.
 */
private const val HOURS_TO_ROUND_TO_NEAREST_DAY: Long = 12L
