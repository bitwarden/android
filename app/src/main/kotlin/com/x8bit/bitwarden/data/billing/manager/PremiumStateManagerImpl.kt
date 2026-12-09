package com.x8bit.bitwarden.data.billing.manager

import com.bitwarden.core.data.manager.dispatcher.DispatcherManager
import com.bitwarden.core.data.manager.model.FlagKey
import com.bitwarden.core.data.repository.model.DataState
import com.bitwarden.data.repository.model.Environment
import com.x8bit.bitwarden.data.auth.datasource.disk.AuthDiskSource
import com.x8bit.bitwarden.data.auth.datasource.disk.model.UserStateJson
import com.x8bit.bitwarden.data.auth.repository.util.activeUserIdChangesFlow
import com.x8bit.bitwarden.data.billing.model.PremiumCard
import com.x8bit.bitwarden.data.billing.model.PremiumTrialRowState
import com.x8bit.bitwarden.data.billing.repository.BillingRepository
import com.x8bit.bitwarden.data.billing.repository.model.PremiumSubscriptionStatus
import com.x8bit.bitwarden.data.billing.repository.model.PremiumTrialState
import com.x8bit.bitwarden.data.billing.repository.model.SubscriptionResult
import com.x8bit.bitwarden.data.billing.repository.model.SubscriptionStatusState
import com.x8bit.bitwarden.data.billing.repository.model.UpgradeLifecycleState
import com.x8bit.bitwarden.data.platform.datasource.disk.SettingsDiskSource
import com.x8bit.bitwarden.data.platform.manager.FeatureFlagManager
import com.x8bit.bitwarden.data.platform.manager.PushManager
import com.x8bit.bitwarden.data.platform.repository.EnvironmentRepository
import com.x8bit.bitwarden.data.platform.util.isActive
import com.x8bit.bitwarden.data.platform.util.scanPairs
import com.x8bit.bitwarden.data.vault.repository.VaultRepository
import com.x8bit.bitwarden.data.vault.repository.model.VaultData
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.merge
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.stateIn
import java.time.Clock
import java.time.Duration
import java.time.Instant

/**
 * Default implementation of [PremiumStateManager].
 */
@Suppress("LongParameterList", "LargeClass", "TooManyFunctions")
class PremiumStateManagerImpl(
    private val authDiskSource: AuthDiskSource,
    private val billingRepository: BillingRepository,
    private val settingsDiskSource: SettingsDiskSource,
    vaultRepository: VaultRepository,
    featureFlagManager: FeatureFlagManager,
    environmentRepository: EnvironmentRepository,
    pushManager: PushManager,
    private val clock: Clock,
    dispatcherManager: DispatcherManager,
) : PremiumStateManager {

    private val unconfinedScope = CoroutineScope(dispatcherManager.unconfined)

    private val subscriptionRefreshTriggerFlow =
        MutableSharedFlow<Unit>(replay = 0, extraBufferCapacity = 1)

    /**
     * Keyed on the active user's id so a logout/switch retriggers the fetch. Runs whenever
     * there is an active user regardless of `Account.isPremium` — users whose Stripe
     * subscription has moved to a terminal state need their substate surfaced even though
     * the server reports them as non-premium. Emits [SubscriptionStatusState.NoSubscription]
     * when there is no active user or when the server returns 404 (no `GatewaySubscriptionId`,
     * i.e. genuinely free users).
     */
    @OptIn(ExperimentalCoroutinesApi::class)
    override val subscriptionStatusStateFlow: StateFlow<SubscriptionStatusState> =
        authDiskSource
            .activeUserIdChangesFlow
            .flatMapLatest { userId ->
                if (userId != null) {
                    fetchSubscriptionStatusFlow()
                } else {
                    flowOf(SubscriptionStatusState.NoSubscription)
                }
            }
            .stateIn(
                scope = unconfinedScope,
                started = SharingStarted.Eagerly,
                initialValue = SubscriptionStatusState.Loading,
            )

    @OptIn(ExperimentalCoroutinesApi::class)
    override val upgradeLifecycleStateFlow: StateFlow<UpgradeLifecycleState> =
        combine(
            authDiskSource.userStateFlow,
            subscriptionStatusStateFlow,
            authDiskSource.activeUserIdChangesFlow
                .flatMapLatest { userId ->
                    userId
                        ?.let { id ->
                            settingsDiskSource
                                .getPremiumUpgradePendingFlow(id)
                                .map { it ?: false }
                        }
                        ?: flowOf(false)
                },
        ) { userState, subscriptionStatus, isPending ->
            deriveLifecycleState(
                userState = userState,
                subscriptionStatus = subscriptionStatus,
                isPending = isPending,
            )
        }
            .distinctUntilChanged()
            .stateIn(
                scope = unconfinedScope,
                started = SharingStarted.Eagerly,
                initialValue = deriveLifecycleState(
                    userState = authDiskSource.userState,
                    subscriptionStatus = subscriptionStatusStateFlow.value,
                    isPending = authDiskSource.userState
                        ?.activeUserId
                        ?.let { settingsDiskSource.getPremiumUpgradePending(userId = it) }
                        ?: false,
                ),
            )

    // Declared before premiumTrialRowStateFlow, which reads it while being initialized.
    @OptIn(ExperimentalCoroutinesApi::class)
    override val premiumTrialStateFlow: StateFlow<PremiumTrialState> =
        authDiskSource
            .userStateFlow
            .map { it.activePremiumTrialEndDate() }
            .distinctUntilChanged()
            .flatMapLatest { trialEndDate ->
                trialEndDate
                    ?.let { premiumTrialStateChangesFlow(trialEndDate = it) }
                    ?: flowOf(PremiumTrialState.None)
            }
            .distinctUntilChanged()
            .stateIn(
                scope = unconfinedScope,
                started = SharingStarted.Eagerly,
                initialValue = authDiskSource
                    .userState
                    .activePremiumTrialEndDate()
                    ?.toPremiumTrialState(clock = clock)
                    ?: PremiumTrialState.None,
            )

    // Declared before premiumCardStateFlow, which reads it while being initialized.
    /**
     * Only Free users are shown the row, so that it is gone while a purchase is being confirmed.
     */
    override val premiumTrialRowStateFlow: StateFlow<PremiumTrialRowState> =
        combine(
            premiumTrialStateFlow,
            upgradeLifecycleStateFlow,
        ) { trialState, lifecycle ->
            trialState.toPremiumTrialRowState(lifecycle = lifecycle)
        }
            .distinctUntilChanged()
            .stateIn(
                scope = unconfinedScope,
                started = SharingStarted.Eagerly,
                initialValue = premiumTrialStateFlow
                    .value
                    .toPremiumTrialRowState(lifecycle = upgradeLifecycleStateFlow.value),
            )

    /**
     * A Free user with a reverse Premium trial is offered the trial cards instead of the upgrade
     * card:
     * * While more than [PREMIUM_TRIAL_REMINDER_DAYS] days are left, none, as the trial row is
     *   shown instead.
     * * In the last [PREMIUM_TRIAL_REMINDER_DAYS] days, the ending soon card.
     * * Once the trial has ended, the ended card. When it has been dismissed, the upgrade card
     *   follows its usual rules.
     *
     * The ending soon and ended cards are time-critical, so they do not wait for the vault to
     * have a minimum number of items.
     */
    override val premiumCardStateFlow: StateFlow<PremiumCard> =
        combine(
            authDiskSource.userStateFlow.map { it?.activeAccount },
            billingRepository.isInAppBillingSupportedFlow,
            upgradeLifecycleStateFlow,
            premiumCardDismissalsFlow(),
            combine(
                vaultRepository.vaultDataStateFlow.map { it.activeVaultItemCount() },
                premiumTrialStateFlow,
                ::Pair,
            ),
        ) {
                account,
                isInAppBillingSupported,
                lifecycle,
                dismissals,
                (itemCount, trialState),
            ->
            val profile = account?.profile ?: return@combine PremiumCard.NONE
            val isAccountOldEnough = profile.creationDate.isOlderThanDays(
                days = PREMIUM_UPGRADE_MINIMUM_ACCOUNT_AGE_DAYS,
                clock = clock,
            )
            val upgradeCard = PremiumCard.UPGRADE
                .takeIf {
                    isInAppBillingSupported &&
                        isAccountOldEnough &&
                        itemCount >= PREMIUM_UPGRADE_MINIMUM_VAULT_ITEMS &&
                        !dismissals.isUpgradeCardDismissed
                }
                ?: PremiumCard.NONE
            when (lifecycle) {
                UpgradeLifecycleState.Free -> {
                    trialState.toFreeUserPremiumCard(
                        dismissals = dismissals,
                        upgradeCard = upgradeCard,
                    )
                }

                UpgradeLifecycleState.UpgradePending -> PremiumCard.NONE
                is UpgradeLifecycleState.Premium -> {
                    when (val card = lifecycle.subscriptionStatus.premiumCardState()) {
                        PremiumCard.UPGRADE -> upgradeCard
                        else -> card
                    }
                }
            }
        }
            .stateIn(
                scope = unconfinedScope,
                started = SharingStarted.Eagerly,
                initialValue = PremiumCard.NONE,
            )

    @OptIn(ExperimentalCoroutinesApi::class)
    override val shouldShowPremiumTrialWelcomeFlow: StateFlow<Boolean> =
        combine(
            premiumTrialStateFlow,
            authDiskSource.activeUserIdChangesFlow.flatMapLatest { userId ->
                userId
                    ?.let { id ->
                        settingsDiskSource
                            .getPremiumTrialWelcomeShownFlow(userId = id)
                            .map { it ?: false }
                    }
                    ?: flowOf(true)
            },
        ) { trialState, isWelcomeShown ->
            trialState is PremiumTrialState.Active &&
                trialState.daysRemaining > PREMIUM_TRIAL_WELCOME_MINIMUM_DAYS_REMAINING &&
                !isWelcomeShown
        }
            .distinctUntilChanged()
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
            upgradeLifecycleStateFlow,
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
            .distinctUntilChanged()
            .stateIn(
                scope = unconfinedScope,
                started = SharingStarted.Eagerly,
                initialValue = false,
            )

    override val isSelfHostedFlow: StateFlow<Boolean> =
        combine(
            environmentRepository.environmentStateFlow,
            featureFlagManager.getFeatureFlagFlow(FlagKey.DebugDisableSelfHostPremiumCheck),
        ) { environment, isDebugBypassEnabled ->
            environment is Environment.SelfHosted && !isDebugBypassEnabled
        }
            .stateIn(
                scope = unconfinedScope,
                started = SharingStarted.Eagerly,
                initialValue = environmentRepository.environment is Environment.SelfHosted &&
                    !featureFlagManager.getFeatureFlag(FlagKey.DebugDisableSelfHostPremiumCheck),
            )

    /**
     * * Free users always see the Plan row so they can purchase Premium, regardless of the
     *   subscription state.
     * * Personal Premium users only see the row once their subscription is available; it is
     *   hidden while the subscription is loading, when the fetch fails, and when the server
     *   reports no subscription (404).
     * * Organization-only Premium never surfaces the Plan row, since the user has no personal
     *   subscription to manage.
     * * The row is also hidden when there is no active user.
     */
    override val isPlanRowEligibleFlow: StateFlow<Boolean> =
        combine(
            authDiskSource.userStateFlow,
            subscriptionStatusStateFlow,
        ) { userState, subscriptionStatus ->
            val profile = userState?.activeAccount?.profile ?: return@combine false
            val isPremiumFromSelf = profile.hasPremiumPersonally == true
            val isPremiumFromOrg = profile.hasPremiumFromOrganization == true
            val hasPremium = isPremiumFromSelf || isPremiumFromOrg
            val isOrgOnlyPremium = isPremiumFromOrg && !isPremiumFromSelf
            val hasSubscription = subscriptionStatus.hasSubscription
            val hasIneligiblePremium = hasPremium && !hasSubscription
            // The Plan Row is hidden if the user has premium but does not have
            // a subscription or the premium status was granted by an organization.
            !(hasIneligiblePremium || isOrgOnlyPremium)
        }
            .stateIn(
                scope = unconfinedScope,
                started = SharingStarted.Eagerly,
                initialValue = false,
            )

    @OptIn(ExperimentalCoroutinesApi::class)
    override val shouldShowPlanBadgeFlow: StateFlow<Boolean> =
        combine(
            authDiskSource
                .activeUserIdChangesFlow
                .flatMapLatest { activeUserId ->
                    activeUserId
                        ?.let { userId ->
                            settingsDiskSource
                                .getShouldShowPlanBadgeFlow(userId = userId)
                                .map { it ?: true }
                        }
                        ?: flowOf(true)
                },
            authDiskSource.userStateFlow,
            subscriptionStatusStateFlow,
        ) { shouldShowPlanBadge, userState, subscriptionStatus ->
            val profile = userState?.activeAccount?.profile
            if (!shouldShowPlanBadge || profile == null) {
                // The user has dismissed the badge or there is no user, so we hide the badge.
                false
            } else {
                val isPremiumFromSelf = profile.hasPremiumPersonally == true
                val isPremiumFromOrg = profile.hasPremiumFromOrganization == true
                val hasPremium = isPremiumFromSelf || isPremiumFromOrg
                val hasSubscription = subscriptionStatus.hasSubscription
                // Only free users see the badge, so they should not have premium
                // and not have a subscription.
                !hasPremium && !hasSubscription
            }
        }
            .distinctUntilChanged()
            .stateIn(
                scope = unconfinedScope,
                started = SharingStarted.Eagerly,
                initialValue = authDiskSource.userState
                    ?.activeUserId
                    ?.let { settingsDiskSource.getShouldShowPlanBadge(userId = it) }
                    ?: true,
            )

    /**
     * The card surfaces only while the active user holds personal Premium. This guards against
     * non-personal upgrade signals (e.g., the debug menu trigger or a stray
     * `PREMIUM_STATUS_CHANGED` push for an organization grant) marking the card pending for users
     * with no personal subscription to celebrate.
     */
    @OptIn(ExperimentalCoroutinesApi::class)
    override val isUpgradedToPremiumCardEligibleFlow: StateFlow<Boolean> =
        authDiskSource
            .activeUserIdChangesFlow
            .flatMapLatest { userId ->
                if (userId == null) {
                    flowOf(false)
                } else {
                    combine(
                        settingsDiskSource
                            .getUpgradedToPremiumCardPendingFlow(userId)
                            .map { it ?: false },
                        settingsDiskSource
                            .getUpgradedToPremiumCardConsumedFlow(userId)
                            .map { it ?: false },
                        authDiskSource
                            .userStateFlow
                            .map {
                                it?.activeAccount?.profile?.hasPremiumPersonally == true
                            },
                    ) { isPending, isConsumed, isPremiumFromSelf ->
                        isPending && !isConsumed && isPremiumFromSelf
                    }
                }
            }
            .distinctUntilChanged()
            .stateIn(
                scope = unconfinedScope,
                started = SharingStarted.Eagerly,
                initialValue = false,
            )

    init {
        // Personal premium upgrade signaled via push notification (standard flavor only). The
        // server emits PREMIUM_STATUS_CHANGED with the user's personal isPremium flag.
        pushManager
            .premiumStatusChangedFlow
            .onEach { data ->
                if (data.isPremium) {
                    markUpgradedToPremiumCardPending(userId = data.userId)
                }
                // Push always re-fetches: a status push can mean either "newly premium" or
                // "subscription moved into a trouble state" (e.g. past_due → unpaid).
                subscriptionRefreshTriggerFlow.tryEmit(Unit)
            }
            .launchIn(unconfinedScope)

        // Sync-delta detection: observe the active user's personal premium flag transitioning
        // false → true (e.g., F-Droid users without push support). Keyed on
        // `hasPremiumPersonally` so that organization-granted premium does not trigger the
        // personal-upgrade card.
        authDiskSource
            .userStateFlow
            .map { state ->
                state?.activeAccount?.profile?.let {
                    it.userId to (it.hasPremiumPersonally == true)
                }
            }
            .distinctUntilChanged()
            .scanPairs()
            .onEach { (previous, current) ->
                if (current == null) return@onEach
                val (currentUserId, currentIsPremiumFromSelf) = current
                if (!currentIsPremiumFromSelf) return@onEach
                // Same user transitioning from non-personal-premium to personal-premium counts as
                // an upgrade.
                if (previous?.first == currentUserId && !previous.second) {
                    markUpgradedToPremiumCardPending(userId = currentUserId)
                    clearPremiumUpgradePending(userId = currentUserId)
                }
            }
            .launchIn(unconfinedScope)
    }

    override val isSelfHosted: Boolean get() = isSelfHostedFlow.value

    override val isInAppUpgradeAvailableFlow: StateFlow<Boolean>
        get() = billingRepository.isInAppBillingSupportedFlow

    override fun isInAppUpgradeAvailable(): Boolean =
        billingRepository.isInAppBillingSupportedFlow.value

    override fun dismissPremiumUpgradeBanner() {
        val activeUserId = authDiskSource.userState?.activeUserId ?: return
        settingsDiskSource.storePremiumUpgradeBannerDismissed(
            userId = activeUserId,
            isDismissed = true,
        )
    }

    override fun dismissUpgradedToPremiumCard() {
        val activeUserId = authDiskSource.userState?.activeUserId ?: return
        settingsDiskSource.storeUpgradedToPremiumCardConsumed(
            userId = activeUserId,
            isConsumed = true,
        )
        settingsDiskSource.storeUpgradedToPremiumCardPending(
            userId = activeUserId,
            isPending = false,
        )
    }

    override fun markPremiumTrialWelcomeShown() {
        val activeUserId = authDiskSource.userState?.activeUserId ?: return
        settingsDiskSource.storePremiumTrialWelcomeShown(
            userId = activeUserId,
            isShown = true,
        )
    }

    override fun dismissPremiumTrialEndingSoonCard() {
        val activeUserId = authDiskSource.userState?.activeUserId ?: return
        settingsDiskSource.storePremiumTrialEndingSoonCardDismissed(
            userId = activeUserId,
            isDismissed = true,
        )
    }

    override fun markPremiumTrialLastDayDialogShown() {
        val activeUserId = authDiskSource.userState?.activeUserId ?: return
        settingsDiskSource.storePremiumTrialLastDayDialogShown(
            userId = activeUserId,
            isShown = true,
        )
    }

    override fun dismissPremiumTrialEndedCard() {
        val activeUserId = authDiskSource.userState?.activeUserId ?: return
        settingsDiskSource.storePremiumTrialEndedCardDismissed(
            userId = activeUserId,
            isDismissed = true,
        )
    }

    override fun dismissPlanBadge() {
        authDiskSource.userState?.activeUserId?.let {
            settingsDiskSource.storeShouldShowPlanBadge(userId = it, shouldShow = false)
        }
    }

    override fun markPremiumUpgradePending(userId: String) {
        settingsDiskSource.storePremiumUpgradePending(
            userId = userId,
            isPending = true,
        )
    }

    private fun clearPremiumUpgradePending(userId: String) {
        settingsDiskSource.storePremiumUpgradePending(
            userId = userId,
            isPending = null,
        )
    }

    private fun deriveLifecycleState(
        userState: UserStateJson?,
        subscriptionStatus: SubscriptionStatusState,
        isPending: Boolean,
    ): UpgradeLifecycleState {
        val profile = userState?.activeAccount?.profile ?: return UpgradeLifecycleState.Free
        val hasPremium = profile.hasPremiumPersonally == true ||
            profile.hasPremiumFromOrganization == true
        return when {
            hasPremium -> UpgradeLifecycleState.Premium(subscriptionStatus = subscriptionStatus)
            isPending -> UpgradeLifecycleState.UpgradePending
            else -> UpgradeLifecycleState.Free
        }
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
            val millisRemaining = Duration.between(clock.instant(), trialEndDate).toMillis()
            val millisUntilNextChange = millisRemaining -
                (activeState.daysRemaining - 1) * MILLIS_PER_DAY
            delay(timeMillis = millisUntilNextChange.coerceAtLeast(0L) + 1L)
            trialState = trialEndDate.toPremiumTrialState(clock = clock)
            emit(trialState)
            waitsLeft--
        }
    }

    /**
     * Emits which of the Premium action cards the active user has dismissed.
     */
    @OptIn(ExperimentalCoroutinesApi::class)
    private fun premiumCardDismissalsFlow(): Flow<PremiumCardDismissals> =
        authDiskSource.activeUserIdChangesFlow.flatMapLatest { userId ->
            userId
                ?.let { id ->
                    combine(
                        settingsDiskSource
                            .getPremiumUpgradeBannerDismissedFlow(id)
                            .map { it ?: false },
                        settingsDiskSource
                            .getPremiumTrialEndingSoonCardDismissedFlow(id)
                            .map { it ?: false },
                        settingsDiskSource
                            .getPremiumTrialEndedCardDismissedFlow(id)
                            .map { it ?: false },
                        ::PremiumCardDismissals,
                    )
                }
                ?: flowOf(PremiumCardDismissals())
        }

    private fun markUpgradedToPremiumCardPending(userId: String) {
        // Don't re-arm the card if the user has already consumed it for this account.
        if (settingsDiskSource.getUpgradedToPremiumCardConsumed(userId = userId) == true) {
            return
        }
        settingsDiskSource.storeUpgradedToPremiumCardPending(
            userId = userId,
            isPending = true,
        )
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    private fun fetchSubscriptionStatusFlow(): Flow<SubscriptionStatusState> =
        merge(
            flowOf(Unit),
            subscriptionRefreshTriggerFlow,
        )
            .flatMapLatest {
                flow {
                    emit(SubscriptionStatusState.Loading)
                    emit(billingRepository.getSubscription().toSubscriptionStatusState())
                    // This is here to ensure that other places that call
                    // getSubscription also update this flow
                    emitAll(
                        billingRepository
                            .getSubscriptionFlow()
                            .map { it.toSubscriptionStatusState() },
                    )
                }
            }
            .distinctUntilChanged()

    private fun SubscriptionResult.toSubscriptionStatusState(): SubscriptionStatusState =
        when (val result = this) {
            is SubscriptionResult.Success -> {
                SubscriptionStatusState.Available(status = result.subscription.status)
            }

            SubscriptionResult.NotFound -> SubscriptionStatusState.NoSubscription
            is SubscriptionResult.Error -> SubscriptionStatusState.Error(throwable = result.error)
        }
}

/**
 * Returns a [PremiumCard] for the given [SubscriptionStatusState] and subscription substate.
 */
private fun SubscriptionStatusState.premiumCardState(): PremiumCard =
    when (this) {
        is SubscriptionStatusState.Available -> {
            when (this.status) {
                PremiumSubscriptionStatus.PAST_DUE,
                PremiumSubscriptionStatus.UNPAID,
                PremiumSubscriptionStatus.UPDATE_PAYMENT,
                    -> PremiumCard.NEEDS_ATTENTION

                PremiumSubscriptionStatus.EXPIRED,
                PremiumSubscriptionStatus.PAUSED,
                    -> PremiumCard.UPGRADE

                PremiumSubscriptionStatus.ACTIVE,
                PremiumSubscriptionStatus.CANCELED,
                PremiumSubscriptionStatus.PENDING_CANCELLATION,
                    -> PremiumCard.NONE
            }
        }

        is SubscriptionStatusState.Error,
        SubscriptionStatusState.Loading,
        SubscriptionStatusState.NoSubscription,
            -> PremiumCard.NONE
    }

/**
 * Returns the end date of the active user's reverse Premium trial, or `null` when there is no
 * active user, the user has no trial, or the user has bought Premium.
 */
private fun UserStateJson?.activePremiumTrialEndDate(): Instant? =
    this
        ?.activeAccount
        ?.profile
        ?.takeUnless { it.hasPremiumPersonally == true }
        ?.premiumTrialEndDate

/**
 * Returns the [PremiumTrialState] of a trial that ends at this [Instant], based on the provided
 * [clock]. The days remaining are rounded up, as the other Bitwarden clients do.
 */
private fun Instant.toPremiumTrialState(clock: Clock): PremiumTrialState {
    val millisRemaining = Duration.between(clock.instant(), this).toMillis()
    return if (millisRemaining <= 0L) {
        PremiumTrialState.Ended(endDate = this)
    } else {
        PremiumTrialState.Active(
            endDate = this,
            daysRemaining = ((millisRemaining + MILLIS_PER_DAY - 1L) / MILLIS_PER_DAY).toInt(),
        )
    }
}

/**
 * Returns `true` if this [Instant] is older than the given number of [days] based on
 * the provided [clock]. Returns `false` if the receiver is `null`.
 */
private fun Instant?.isOlderThanDays(days: Long, clock: Clock): Boolean {
    this ?: return false
    val now = clock.instant()
    val ageInDays = Duration.between(this, now).toDays()
    return ageInDays >= days
}

/**
 * Extracts the count of active (non-deleted, non-archived) vault items from the
 * current [DataState].
 */
private fun DataState<VaultData>.activeVaultItemCount(): Int =
    data
        ?.decryptCipherListResult
        ?.successes
        ?.count { it.isActive }
        ?: 0

/**
 * Returns `true` if the user has a subscription, `false` otherwise.
 */
private val SubscriptionStatusState.hasSubscription: Boolean
    get() = when (this) {
        is SubscriptionStatusState.Available -> true
        is SubscriptionStatusState.Error,
        SubscriptionStatusState.Loading,
        SubscriptionStatusState.NoSubscription,
            -> false
    }

/**
 * Returns the [PremiumCard] for a Free user with this [PremiumTrialState], given the cards the
 * user has dismissed and the [upgradeCard] the user would see without a trial.
 */
private fun PremiumTrialState.toFreeUserPremiumCard(
    dismissals: PremiumCardDismissals,
    upgradeCard: PremiumCard,
): PremiumCard =
    when (this) {
        PremiumTrialState.None -> upgradeCard
        is PremiumTrialState.Active -> {
            // Before the last days, the trial row tells the user about the trial.
            PremiumCard.PREMIUM_TRIAL_ENDING_SOON
                .takeIf { daysRemaining <= PREMIUM_TRIAL_REMINDER_DAYS }
                ?.takeUnless { dismissals.isPremiumTrialEndingSoonCardDismissed }
                ?: PremiumCard.NONE
        }

        is PremiumTrialState.Ended -> {
            if (dismissals.isPremiumTrialEndedCardDismissed) {
                upgradeCard
            } else {
                PremiumCard.PREMIUM_TRIAL_ENDED
            }
        }
    }

/**
 * Which of the Premium action cards the active user has dismissed.
 */
private data class PremiumCardDismissals(
    val isUpgradeCardDismissed: Boolean = false,
    val isPremiumTrialEndingSoonCardDismissed: Boolean = false,
    val isPremiumTrialEndedCardDismissed: Boolean = false,
)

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
 * The number of days left in a reverse Premium trial from which the user is reminded that it
 * ends soon.
 */
private const val PREMIUM_TRIAL_REMINDER_DAYS: Int = 5

/**
 * The number of days remaining on the last day of a reverse Premium trial.
 */
private const val PREMIUM_TRIAL_LAST_DAY: Int = 1
private const val PREMIUM_UPGRADE_MINIMUM_VAULT_ITEMS: Int = 5
private const val PREMIUM_UPGRADE_MINIMUM_ACCOUNT_AGE_DAYS: Long = 7L
private const val MILLIS_PER_DAY: Long = 24L * 60L * 60L * 1000L

/**
 * With this many days remaining or fewer, the trial welcome is skipped: the end-of-trial reminder
 * covers those users.
 */
private const val PREMIUM_TRIAL_WELCOME_MINIMUM_DAYS_REMAINING: Int = 5
