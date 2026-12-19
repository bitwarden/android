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

    // Declared before premiumTrialRowStateFlow, which reads it while being initialized.
    @OptIn(ExperimentalCoroutinesApi::class)
    override val isPremiumTrialEndAcknowledgedFlow: StateFlow<Boolean> =
        authDiskSource
            .activeUserIdChangesFlow
            .flatMapLatest { userId ->
                userId
                    ?.let { id ->
                        settingsDiskSource
                            .getPremiumTrialEndAcknowledgedFlow(userId = id)
                            .map { it ?: false }
                    }
                    ?: flowOf(false)
            }
            .stateIn(
                scope = unconfinedScope,
                started = SharingStarted.Eagerly,
                initialValue = authDiskSource
                    .userState
                    ?.activeUserId
                    ?.let { settingsDiskSource.getPremiumTrialEndAcknowledged(userId = it) }
                    ?: false,
            )

    /**
     * Only Free users are shown the row, so that it is gone while a purchase is being confirmed.
     */
    @OptIn(ExperimentalCoroutinesApi::class)
    override val premiumTrialRowStateFlow: StateFlow<PremiumTrialRowState> =
        combine(
            premiumTrialStateFlow,
            premiumStateManager.upgradeLifecycleStateFlow,
            isPremiumTrialEndAcknowledgedFlow,
        ) { trialState, lifecycle, isEndAcknowledged ->
            PremiumTrialRowInputs(
                trialState = trialState,
                lifecycle = lifecycle,
                isEndAcknowledged = isEndAcknowledged,
            )
        }
            .distinctUntilChanged()
            .flatMapLatest { premiumTrialRowStateChangesFlow(inputs = it) }
            .stateIn(
                scope = unconfinedScope,
                started = SharingStarted.Eagerly,
                initialValue = PremiumTrialRowInputs(
                    trialState = premiumTrialStateFlow.value,
                    lifecycle = premiumStateManager.upgradeLifecycleStateFlow.value,
                    isEndAcknowledged = isPremiumTrialEndAcknowledgedFlow.value,
                )
                    .toPremiumTrialRowState(clock = clock),
            )

    @OptIn(ExperimentalCoroutinesApi::class)
    override val shouldShowPremiumTrialFreePlanDialogFlow: StateFlow<Boolean> =
        authDiskSource
            .activeUserIdChangesFlow
            .flatMapLatest { userId ->
                userId
                    ?.let { id ->
                        combine(
                            settingsDiskSource
                                .getPremiumTrialEndAcknowledgedFlow(userId = id)
                                .map { it ?: false },
                            settingsDiskSource
                                .getPremiumTrialFreePlanDialogShownFlow(userId = id)
                                .map { it ?: false },
                        ) { isEndAcknowledged, isDialogShown ->
                            isEndAcknowledged && !isDialogShown
                        }
                    }
                    ?: flowOf(false)
            }
            .stateIn(
                scope = unconfinedScope,
                started = SharingStarted.Eagerly,
                initialValue = false,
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

    /**
     * Only Free users are reminded, so that a user whose purchase is still being confirmed is
     * not asked to upgrade again.
     */
    @OptIn(ExperimentalCoroutinesApi::class)
    override val shouldShowPremiumTrialLastDayDialogFlow: StateFlow<Boolean> =
        combine(
            premiumTrialStateFlow,
            premiumStateManager.upgradeLifecycleStateFlow,
            authDiskSource.activeUserIdChangesFlow.flatMapLatest { userId ->
                userId
                    ?.let { id ->
                        settingsDiskSource
                            .getPremiumTrialLastDayDialogShownFlow(userId = id)
                            .map { it ?: false }
                    }
                    ?: flowOf(true)
            },
        ) { trialState, lifecycle, isDialogShown ->
            val daysRemaining = (trialState as? PremiumTrialState.Active)?.daysRemaining
            lifecycle == UpgradeLifecycleState.Free &&
                daysRemaining == PREMIUM_TRIAL_LAST_DAY &&
                !isDialogShown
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

    override fun markPremiumTrialLastDayDialogShown() {
        val activeUserId = authDiskSource.userState?.activeUserId ?: return
        settingsDiskSource.storePremiumTrialLastDayDialogShown(
            userId = activeUserId,
            isShown = true,
        )
    }

    override fun acknowledgePremiumTrialEnd() {
        val activeUserId = authDiskSource.userState?.activeUserId ?: return
        settingsDiskSource.storePremiumTrialEndAcknowledged(
            userId = activeUserId,
            isAcknowledged = true,
        )
    }

    override fun markPremiumTrialFreePlanDialogShown() {
        val activeUserId = authDiskSource.userState?.activeUserId ?: return
        settingsDiskSource.storePremiumTrialFreePlanDialogShown(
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

    /**
     * Emits the [PremiumTrialRowState] for the given [inputs]. When that is
     * [PremiumTrialRowState.Ended], emits again once the row's 7 days are over, so that it goes
     * away without waiting for anything else to change.
     */
    private fun premiumTrialRowStateChangesFlow(
        inputs: PremiumTrialRowInputs,
    ): Flow<PremiumTrialRowState> = flow {
        val rowState = inputs.toPremiumTrialRowState(clock = clock)
        emit(rowState)
        if (rowState != PremiumTrialRowState.Ended) return@flow
        val endedRowEndDate = (inputs.trialState as? PremiumTrialState.Ended)
            ?.endedRowEndDate
            ?: return@flow
        val millisUntilRowEnds = Duration.between(clock.instant(), endedRowEndDate).toMillis()
        delay(timeMillis = millisUntilRowEnds.coerceAtLeast(0L) + 1L)
        emit(inputs.toPremiumTrialRowState(clock = clock))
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
 * What the Premium trial row depends on.
 */
private data class PremiumTrialRowInputs(
    val trialState: PremiumTrialState,
    val lifecycle: UpgradeLifecycleState,
    val isEndAcknowledged: Boolean,
)

/**
 * When the row telling the user that this trial has ended stops being shown.
 */
private val PremiumTrialState.Ended.endedRowEndDate: Instant
    get() = endDate.plus(Duration.ofDays(PREMIUM_TRIAL_ENDED_ROW_DAYS))

/**
 * Returns the [PremiumTrialRowState] for these inputs at the [clock]'s current time.
 */
private fun PremiumTrialRowInputs.toPremiumTrialRowState(clock: Clock): PremiumTrialRowState {
    if (lifecycle != UpgradeLifecycleState.Free) return PremiumTrialRowState.None
    return when (val trialState = trialState) {
        is PremiumTrialState.Active -> {
            if (trialState.daysRemaining <= PREMIUM_TRIAL_ENDING_SOON_DAYS) {
                PremiumTrialRowState.EndingSoon(daysRemaining = trialState.daysRemaining)
            } else {
                PremiumTrialRowState.Active(daysRemaining = trialState.daysRemaining)
            }
        }

        is PremiumTrialState.Ended -> {
            PremiumTrialRowState.Ended.takeIf {
                !isEndAcknowledged && clock.instant().isBefore(trialState.endedRowEndDate)
            }
                ?: PremiumTrialRowState.None
        }

        PremiumTrialState.None -> PremiumTrialRowState.None
    }
}

/**
 * The number of days left in a reverse Premium trial from which the row says that it ends soon.
 */
private const val PREMIUM_TRIAL_ENDING_SOON_DAYS: Int = 5

/**
 * The number of days after a reverse Premium trial ends for which the row says that it has ended.
 */
private const val PREMIUM_TRIAL_ENDED_ROW_DAYS: Long = 7L

/**
 * The number of days remaining on the last day of a reverse Premium trial.
 */
private const val PREMIUM_TRIAL_LAST_DAY: Int = 1

/**
 * With this many days remaining or fewer, the trial welcome is skipped: the end-of-trial reminder
 * covers those users.
 */
private const val PREMIUM_TRIAL_WELCOME_MINIMUM_DAYS_REMAINING: Int = 5

/**
 * Added to a length of time before truncating it to whole days, to round to the nearest day.
 */
private const val HOURS_TO_ROUND_TO_NEAREST_DAY: Long = 12L
