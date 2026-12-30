package com.x8bit.bitwarden.ui.platform.feature.premium.plan

import android.os.Parcelable
import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.viewModelScope
import com.bitwarden.core.data.util.toFormattedDateStyle
import com.bitwarden.data.repository.util.baseWebVaultUrlOrDefault
import com.bitwarden.ui.platform.base.BaseViewModel
import com.bitwarden.ui.platform.base.DeferredBackgroundEvent
import com.bitwarden.ui.platform.manager.intent.model.AuthTabData
import com.bitwarden.ui.platform.resource.BitwardenDrawable
import com.bitwarden.ui.platform.resource.BitwardenString
import com.bitwarden.ui.util.Text
import com.bitwarden.ui.util.asText
import com.x8bit.bitwarden.data.auth.repository.AuthRepository
import com.x8bit.bitwarden.data.auth.repository.model.UserState
import com.x8bit.bitwarden.data.billing.manager.PremiumStateManager
import com.x8bit.bitwarden.data.billing.manager.PremiumTrialManager
import com.x8bit.bitwarden.data.billing.repository.BillingRepository
import com.x8bit.bitwarden.data.billing.repository.model.CheckoutSessionResult
import com.x8bit.bitwarden.data.billing.repository.model.CustomerPortalResult
import com.x8bit.bitwarden.data.billing.repository.model.PremiumPlanPricingResult
import com.x8bit.bitwarden.data.billing.repository.model.PremiumSubscriptionStatus
import com.x8bit.bitwarden.data.billing.repository.model.PremiumTrialState
import com.x8bit.bitwarden.data.billing.repository.model.SubscriptionInfo
import com.x8bit.bitwarden.data.billing.repository.model.SubscriptionResult
import com.x8bit.bitwarden.data.billing.repository.model.SubscriptionStatusState
import com.x8bit.bitwarden.data.billing.repository.model.UpgradeLifecycleState
import com.x8bit.bitwarden.data.billing.repository.util.isPremiumViewEligible
import com.x8bit.bitwarden.data.billing.util.PremiumCheckoutCallbackResult
import com.x8bit.bitwarden.data.platform.manager.SpecialCircumstanceManager
import com.x8bit.bitwarden.data.platform.manager.model.SpecialCircumstance
import com.x8bit.bitwarden.data.platform.repository.EnvironmentRepository
import com.x8bit.bitwarden.data.vault.manager.model.SyncVaultDataResult
import com.x8bit.bitwarden.data.vault.repository.VaultRepository
import com.x8bit.bitwarden.ui.platform.feature.premium.plan.util.createCurrencyFormatter
import com.x8bit.bitwarden.ui.platform.feature.premium.plan.util.toBillingAmountText
import com.x8bit.bitwarden.ui.platform.feature.premium.plan.util.toDiscountMoneyText
import com.x8bit.bitwarden.ui.platform.feature.premium.plan.util.toMonthlyMoneyText
import com.x8bit.bitwarden.ui.platform.feature.premium.plan.util.toPresentMoneyText
import com.x8bit.bitwarden.ui.platform.feature.premium.plan.util.toRequiredMoneyText
import dagger.assisted.Assisted
import dagger.assisted.AssistedFactory
import dagger.assisted.AssistedInject
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.merge
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.parcelize.Parcelize
import kotlinx.serialization.Serializable
import java.text.NumberFormat
import java.time.Clock
import java.time.Instant
import java.time.format.FormatStyle
import java.util.Locale

private const val KEY_STATE = "state"
private const val PLACEHOLDER_TEXT = "--"

/**
 * The callback URL for the premium checkout custom tab.
 */
const val PREMIUM_CHECKOUT_CALLBACK_URL = "bitwarden://premium-checkout-result"

/**
 * View model for the plan screen, driving the upgrade flow for free users and
 * the subscription management surface for premium users.
 */
@Suppress("TooManyFunctions", "LargeClass", "LongParameterList")
@HiltViewModel(assistedFactory = PlanViewModel.Factory::class)
class PlanViewModel @AssistedInject constructor(
    @Assisted planMode: PlanMode,
    @Assisted shouldStartCheckout: Boolean,
    savedStateHandle: SavedStateHandle,
    private val billingRepository: BillingRepository,
    private val authRepository: AuthRepository,
    private val premiumStateManager: PremiumStateManager,
    private val premiumTrialManager: PremiumTrialManager,
    private val environmentRepository: EnvironmentRepository,
    private val specialCircumstanceManager: SpecialCircumstanceManager,
    private val vaultRepository: VaultRepository,
    private val clock: Clock,
) : BaseViewModel<PlanState, PlanEvent, PlanAction>(
    initialState = savedStateHandle[KEY_STATE] ?: run {
        val activeAccount = authRepository.userStateFlow.value?.activeAccount
        val isPremium = activeAccount?.hasPremiumBeyondTrial == true
        val showsPremiumView = isPremium ||
            premiumStateManager.subscriptionStatusStateFlow.value.isPremiumViewEligible()
        val isSelfHosted = premiumStateManager.isSelfHosted
        val isInAppUpgradeAvailable = premiumStateManager.isInAppUpgradeAvailableFlow.value
        // There are no trials on self-hosted servers.
        val isTrialShown = !showsPremiumView && !isSelfHosted
        val trialState = premiumTrialManager
            .premiumTrialStateFlow
            .value
            .takeIf { isTrialShown }
        // The price is added once the pricing has loaded.
        val premiumTrial = when (trialState) {
            is PremiumTrialState.Active -> {
                trialState.toPremiumTrialDetails(
                    trialStartDate = activeAccount?.creationDate,
                    premiumPriceText = null,
                    clock = clock,
                )
            }

            is PremiumTrialState.Ended -> {
                trialState
                    .takeUnless { premiumTrialManager.isPremiumTrialEndAcknowledgedFlow.value }
                    ?.toPremiumTrialDetails(premiumPriceText = null, clock = clock)
            }

            PremiumTrialState.None, null -> null
        }
        PlanState(
            isSelfHosted = isSelfHosted,
            isInAppUpgradeAvailable = isInAppUpgradeAvailable,
            showsPremiumView = showsPremiumView,
            planMode = planMode,
            premiumTrial = premiumTrial,
            isShowingIncludedFeatures = false,
            isCheckoutPending = shouldStartCheckout,
            viewState = when {
                showsPremiumView -> {
                    // We are loading the premium data.
                    PlanState.ViewState.Loading(
                        message = BitwardenString.loading_subscription.asText(),
                    )
                }

                isSelfHosted -> {
                    // Nothing to load, we are good to go.
                    PlanState.ViewState.Content.Free.SelfHosted
                }

                premiumTrial != null && !isInAppUpgradeAvailable -> {
                    // The trial details need no pricing, as there is no in-app upgrade.
                    PlanState.ViewState.Content.Free.PremiumTrial
                }

                else -> {
                    // We are loading the plan details.
                    PlanState.ViewState.Loading(
                        message = BitwardenString.loading.asText(),
                    )
                }
            },
            dialogState = null,
        )
    },
) {
    /**
     * Factory for creating a [PlanViewModel] for the given [PlanMode].
     */
    @AssistedFactory
    interface Factory {
        /**
         * Creates a [PlanViewModel] for the given [planMode]. When [shouldStartCheckout] is
         * `true`, the checkout starts once the pricing has loaded.
         */
        fun create(planMode: PlanMode, shouldStartCheckout: Boolean): PlanViewModel
    }

    private val currencyFormatter: NumberFormat = createCurrencyFormatter()

    init {
        stateFlow
            .onEach { savedStateHandle[KEY_STATE] = it }
            .launchIn(viewModelScope)

        merge(
            authRepository.userStateFlow.map { PlanAction.Internal.UserStateUpdateReceive(it) },
            specialCircumstanceManager
                .specialCircumstanceStateFlow
                .map { PlanAction.Internal.SpecialCircumstanceReceive(it) },
            premiumStateManager
                .subscriptionStatusStateFlow
                .map { PlanAction.Internal.SubscriptionStatusUpdateReceive(it) },
            premiumStateManager
                .upgradeLifecycleStateFlow
                .map { PlanAction.Internal.UpgradeLifecycleStateReceive(it) },
            premiumTrialManager
                .premiumTrialStateFlow
                .map { PlanAction.Internal.PremiumTrialStateReceive(it) },
            premiumStateManager
                .isInAppUpgradeAvailableFlow
                .map { PlanAction.Internal.InAppUpgradeAvailableReceive(it) },
        )
            .onEach {
                // Wait until we are in the Content state so we can update everything appropriately
                mutableStateFlow.first { it.viewState is PlanState.ViewState.Content }
            }
            .onEach(::sendAction)
            .launchIn(viewModelScope)

        when {
            state.showsPremiumView -> {
                // We are loading the premium data.
                viewModelScope.launch {
                    sendAction(
                        PlanAction.Internal.SubscriptionResultReceive(
                            result = billingRepository.getSubscription(),
                        ),
                    )
                }
            }

            state.isSelfHosted ||
                state.viewState is PlanState.ViewState.Content.Free.PremiumTrial -> {
                // Nothing to load, we are good to go.
            }

            else -> {
                // We are loading the plan details.
                viewModelScope.launch {
                    sendAction(
                        PlanAction.Internal.PricingResultReceive(
                            result = billingRepository.getPremiumPlanPricing(),
                        ),
                    )
                }
            }
        }

        premiumStateManager.dismissPlanBadge()
    }

    override fun handleAction(action: PlanAction) {
        when (action) {
            is PlanAction.BackClick -> handleBackClick()
            is PlanAction.UpgradeNowClick -> handleUpgradeNowClick()
            is PlanAction.DismissError -> handleDismissError()
            is PlanAction.ClosePricingErrorClick -> handleClosePricingErrorClick()
            is PlanAction.RetryClick -> handleRetryClick()
            is PlanAction.RetryPricingClick -> handleRetryPricingClick()
            is PlanAction.CancelWaiting -> handleCancelWaiting()
            is PlanAction.GoBackClick -> handleGoBackClick()
            is PlanAction.SyncClick -> handleSyncClick()
            is PlanAction.ContinueClick -> handleContinueClick()
            is PlanAction.ManagePlanClick -> handleManagePlanClick()
            is PlanAction.CancelPremiumClick -> handleCancelPremiumClick()
            is PlanAction.ConfirmCancelClick -> handleConfirmCancelClick()
            is PlanAction.DismissCancelConfirmation -> handleDismissCancelConfirmation()
            is PlanAction.DismissPortalError -> handleDismissPortalError()
            is PlanAction.RetryPortalClick -> handleRetryPortalClick()
            is PlanAction.RetrySubscriptionClick -> handleRetrySubscriptionClick()
            is PlanAction.SeeWhatsIncludedClick -> handleSeeWhatsIncludedClick()
            is PlanAction.ContinueWithFreePlanClick -> handleContinueWithFreePlanClick()
            is PlanAction.Internal.CheckoutUrlReceive -> handleCheckoutUrlReceive(action)
            is PlanAction.Internal.UserStateUpdateReceive -> handleUserStateUpdateReceive(action)
            is PlanAction.Internal.SpecialCircumstanceReceive -> {
                handleSpecialCircumstanceReceive(action)
            }

            is PlanAction.Internal.SyncCompleteReceive -> handleSyncCompleteReceive()
            is PlanAction.Internal.PricingResultReceive -> handlePricingResultReceive(action)
            is PlanAction.Internal.PortalUrlReceive -> handlePortalUrlReceive(action)
            is PlanAction.Internal.SubscriptionResultReceive -> {
                handleSubscriptionResultReceive(action)
            }

            is PlanAction.Internal.SubscriptionStatusUpdateReceive -> {
                handleSubscriptionStatusUpdateReceive(action)
            }

            is PlanAction.Internal.UpgradeLifecycleStateReceive -> {
                handleUpgradeLifecycleStateReceive(action)
            }

            is PlanAction.Internal.PremiumTrialStateReceive -> {
                handlePremiumTrialStateReceive(action)
            }

            is PlanAction.Internal.InAppUpgradeAvailableReceive -> {
                handleInAppUpgradeAvailableReceive(action)
            }
        }
    }

    private fun handleBackClick() {
        if (state.isShowingIncludedFeatures) {
            mutableStateFlow.update { it.copy(isShowingIncludedFeatures = false) }
            return
        }
        sendEvent(PlanEvent.NavigateBack)
    }

    private fun handleSeeWhatsIncludedClick() {
        mutableStateFlow.update { it.copy(isShowingIncludedFeatures = true) }
    }

    private fun handleContinueWithFreePlanClick() {
        // The trial has already ended on the server, so this only acknowledges it on this device.
        premiumTrialManager.acknowledgePremiumTrialEnd()
        mutableStateFlow.update { it.copy(premiumTrial = null) }
        sendEvent(PlanEvent.NavigateToVault)
    }

    private fun handlePremiumTrialStateReceive(
        action: PlanAction.Internal.PremiumTrialStateReceive,
    ) {
        if (state.showsPremiumView || state.isSelfHosted) return
        when (action.state) {
            is PremiumTrialState.Active -> updatePremiumTrial(trialState = action.state)
            is PremiumTrialState.Ended -> updatePremiumTrialEnded(trialState = action.state)
            PremiumTrialState.None -> clearPremiumTrial()
        }
    }

    private fun updatePremiumTrial(trialState: PremiumTrialState.Active) {
        val trialStartDate = authRepository.userStateFlow.value?.activeAccount?.creationDate
        mutableStateFlow.update {
            it.copy(
                premiumTrial = trialState.toPremiumTrialDetails(
                    trialStartDate = trialStartDate,
                    // The price is loaded separately, so keep the one we already have.
                    premiumPriceText = it.premiumTrial?.premiumPriceText,
                    clock = clock,
                ),
            )
        }
    }

    private fun updatePremiumTrialEnded(trialState: PremiumTrialState.Ended) {
        if (premiumTrialManager.isPremiumTrialEndAcknowledgedFlow.value) {
            clearPremiumTrial()
            return
        }
        mutableStateFlow.update {
            it.copy(
                premiumTrial = trialState.toPremiumTrialDetails(
                    // The price is loaded separately, so keep the one we already have.
                    premiumPriceText = it.premiumTrial?.premiumPriceText,
                    clock = clock,
                ),
                isShowingIncludedFeatures = false,
            )
        }
    }

    private fun clearPremiumTrial() {
        mutableStateFlow.update {
            it.copy(
                premiumTrial = null,
                isShowingIncludedFeatures = false,
            )
        }
        // The other views stay on screen without the trial details.
        if (state.viewState !is PlanState.ViewState.Content.Free.PremiumTrial) return

        val isPremium = authRepository
            .userStateFlow
            .value
            ?.activeAccount
            ?.hasPremiumBeyondTrial == true
        if (isPremium) {
            // The trial is over because the user now has Premium.
            promoteToPremiumView()
        } else {
            sendEvent(PlanEvent.NavigateBack)
        }
    }

    private fun handleInAppUpgradeAvailableReceive(
        action: PlanAction.Internal.InAppUpgradeAvailableReceive,
    ) {
        if (action.isAvailable == state.isInAppUpgradeAvailable) return
        mutableStateFlow.update { it.copy(isInAppUpgradeAvailable = action.isAvailable) }
        val isShowingTrialDetails =
            state.viewState is PlanState.ViewState.Content.Free.PremiumTrial
        if (action.isAvailable && isShowingTrialDetails) {
            handleRetryPricingClick()
        }
    }

    // region Free user handlers

    private fun handleUpgradeNowClick() {
        mutableStateFlow.update {
            it.copy(
                dialogState = PlanState.DialogState.Loading(
                    message = BitwardenString.opening_checkout.asText(),
                ),
            )
        }
        viewModelScope.launch {
            sendAction(
                PlanAction.Internal.CheckoutUrlReceive(
                    result = billingRepository.getCheckoutSessionUrl(),
                ),
            )
        }
    }

    private fun handleRetryClick() {
        handleUpgradeNowClick()
    }

    private fun handleDismissError() {
        mutableStateFlow.update { it.copy(dialogState = null) }
    }

    private fun handleClosePricingErrorClick() {
        mutableStateFlow.update { it.copy(dialogState = null) }
        sendEvent(PlanEvent.NavigateBack)
    }

    private fun handleCancelWaiting() {
        mutableStateFlow.update { it.copy(dialogState = null) }
    }

    private fun handleSyncClick() {
        mutableStateFlow.update {
            it.copy(
                dialogState = PlanState.DialogState.Loading(
                    message = BitwardenString.confirming_your_upgrade.asText(),
                ),
            )
        }
        triggerSync()
    }

    private fun handleContinueClick() {
        mutableStateFlow.update { it.copy(dialogState = null) }
        sendEvent(PlanEvent.NavigateBack)
    }

    private fun handleGoBackClick() {
        onFreeCloudContent { freeState ->
            freeState.checkoutUrl?.let { url ->
                sendEvent(
                    PlanEvent.LaunchBrowser(
                        url = url,
                        authTabData = AuthTabData.CustomScheme(
                            callbackUrl = PREMIUM_CHECKOUT_CALLBACK_URL,
                        ),
                    ),
                )
            }
        }
    }

    private fun handleCheckoutUrlReceive(
        action: PlanAction.Internal.CheckoutUrlReceive,
    ) {
        when (val result = action.result) {
            is CheckoutSessionResult.Success -> {
                sendEvent(
                    PlanEvent.LaunchBrowser(
                        url = result.url,
                        authTabData = AuthTabData.CustomScheme(
                            callbackUrl = PREMIUM_CHECKOUT_CALLBACK_URL,
                        ),
                    ),
                )
                onFreeCloudContent { freeState ->
                    mutableStateFlow.update {
                        it.copy(
                            viewState = freeState.copy(
                                checkoutUrl = result.url,
                            ),
                            dialogState = null,
                        )
                    }
                }
            }

            is CheckoutSessionResult.Error -> {
                mutableStateFlow.update {
                    it.copy(dialogState = PlanState.DialogState.CheckoutError)
                }
            }
        }
    }

    // endregion Free user handlers

    // region Premium user handlers

    private fun handleManagePlanClick() {
        val webVaultBaseUrl = environmentRepository.environment.baseWebVaultUrlOrDefault
        sendEvent(PlanEvent.LaunchUri(url = "$webVaultBaseUrl/#/settings/subscription/premium"))
    }

    private fun handleCancelPremiumClick() {
        onPremiumContent { premiumState ->
            mutableStateFlow.update {
                it.copy(
                    dialogState = PlanState.DialogState.CancelConfirmation(
                        nextRenewalDate = premiumState.nextChargeDateText
                            ?: PLACEHOLDER_TEXT,
                    ),
                )
            }
        }
    }

    private fun handleConfirmCancelClick() {
        launchPortalFetch()
    }

    private fun handleDismissCancelConfirmation() {
        mutableStateFlow.update { it.copy(dialogState = null) }
    }

    private fun handleRetryPortalClick() {
        launchPortalFetch()
    }

    private fun handleDismissPortalError() {
        mutableStateFlow.update { it.copy(dialogState = null) }
    }

    private fun launchPortalFetch() {
        mutableStateFlow.update {
            it.copy(dialogState = PlanState.DialogState.LoadingPortal)
        }
        viewModelScope.launch {
            sendAction(
                PlanAction.Internal.PortalUrlReceive(
                    result = billingRepository.getPortalUrl(),
                ),
            )
        }
    }

    private fun handlePortalUrlReceive(
        action: PlanAction.Internal.PortalUrlReceive,
    ) {
        when (val result = action.result) {
            is CustomerPortalResult.Success -> {
                mutableStateFlow.update { it.copy(dialogState = null) }
                sendEvent(PlanEvent.LaunchPortal(url = result.url))
            }

            is CustomerPortalResult.Error -> {
                mutableStateFlow.update {
                    it.copy(dialogState = PlanState.DialogState.PortalError)
                }
            }
        }
    }

    private fun handleRetrySubscriptionClick() {
        mutableStateFlow.update {
            it.copy(
                viewState = PlanState.ViewState.Loading(
                    message = BitwardenString.loading_subscription.asText(),
                ),
            )
        }
        viewModelScope.launch {
            sendAction(
                PlanAction.Internal.SubscriptionResultReceive(
                    result = billingRepository.getSubscription(),
                ),
            )
        }
    }

    private fun handleSubscriptionResultReceive(
        action: PlanAction.Internal.SubscriptionResultReceive,
    ) {
        when (val result = action.result) {
            is SubscriptionResult.Success -> {
                val info = result.subscription
                mutableStateFlow.update {
                    it.copy(
                        viewState = info.toPremiumViewState(),
                        dialogState = null,
                    )
                }
            }

            SubscriptionResult.NotFound -> {
                mutableStateFlow.update {
                    it.copy(
                        viewState = PlanState.ViewState.Loading(
                            message = BitwardenString.loading.asText(),
                        ),
                    )
                }
                viewModelScope.launch {
                    sendAction(
                        PlanAction.Internal.PricingResultReceive(
                            result = billingRepository.getPremiumPlanPricing(),
                        ),
                    )
                }
            }

            is SubscriptionResult.Error -> {
                mutableStateFlow.update {
                    it.copy(
                        viewState = PlanState.ViewState.Error(
                            message = BitwardenString.trouble_loading_subscription.asText(),
                            type = PlanState.ViewState.Error.Type.SUBSCRIPTION,
                        ),
                    )
                }
            }
        }
    }

    private fun handleUpgradeLifecycleStateReceive(
        action: PlanAction.Internal.UpgradeLifecycleStateReceive,
    ) {
        val isPending = action.state is UpgradeLifecycleState.UpgradePending
        onFreeCloudContent { freeState ->
            if (freeState.isPremiumUpgradePending == isPending) return@onFreeCloudContent
            mutableStateFlow.update {
                it.copy(
                    viewState = freeState.copy(
                        isPremiumUpgradePending = isPending,
                    ),
                )
            }
        }
    }

    private fun handleSubscriptionStatusUpdateReceive(
        action: PlanAction.Internal.SubscriptionStatusUpdateReceive,
    ) {
        val status = (action.state as? SubscriptionStatusState.Available)?.status ?: return
        // ACTIVE status for a premium account must promote too, not just trouble statuses.
        val isPremium = authRepository
            .userStateFlow
            .value
            ?.activeAccount
            ?.hasPremiumBeyondTrial == true
        if (!isPremium && !status.isPremiumViewEligible()) {
            return
        }
        // Only a confirmed-premium signal celebrates; a trouble status promotes silently.
        promoteFreeCloudToPremiumView(isConfirmedPremium = isPremium)
    }

    // endregion Premium user handlers

    // region Shared handlers

    private fun handleUserStateUpdateReceive(
        action: PlanAction.Internal.UserStateUpdateReceive,
    ) {
        val isPremium = action.userState?.activeAccount?.hasPremiumBeyondTrial == true
        val wasShowingPremiumView = state.showsPremiumView
        mutableStateFlow.update {
            it.copy(
                showsPremiumView = isPremium ||
                    premiumStateManager.subscriptionStatusStateFlow.value.isPremiumViewEligible(),
            )
        }
        if (isPremium && !wasShowingPremiumView) {
            promoteFreeCloudToPremiumView(isConfirmedPremium = true)
        }
    }

    private fun handleSpecialCircumstanceReceive(
        action: PlanAction.Internal.SpecialCircumstanceReceive,
    ) {
        when (val circumstance = action.specialCircumstance) {
            is SpecialCircumstance.PremiumCheckout -> {
                handlePremiumCheckoutCircumstance(circumstance)
            }

            SpecialCircumstance.StripePortal -> handleStripePortalCircumstance()
            else -> Unit
        }
    }

    private fun handleStripePortalCircumstance() {
        specialCircumstanceManager.specialCircumstance = null
        mutableStateFlow.update {
            it.copy(
                viewState = PlanState.ViewState.Loading(
                    message = BitwardenString.loading_subscription.asText(),
                ),
            )
        }
        viewModelScope.launch {
            sendAction(
                PlanAction.Internal.SubscriptionResultReceive(
                    result = billingRepository.getSubscription(),
                ),
            )
        }
    }

    private fun handlePremiumCheckoutCircumstance(
        checkoutResult: SpecialCircumstance.PremiumCheckout,
    ) {
        specialCircumstanceManager.specialCircumstance = null

        if (checkoutResult.callbackResult is PremiumCheckoutCallbackResult.Canceled) {
            onFreeCloudContent { freeState ->
                mutableStateFlow.update {
                    it.copy(
                        viewState = freeState.copy(
                            isAwaitingPremiumStatus = true,
                        ),
                        dialogState = PlanState.DialogState.WaitingForPayment,
                    )
                }
            }
            return
        }

        val isPremium = authRepository
            .userStateFlow
            .value
            ?.activeAccount
            ?.hasPremiumBeyondTrial == true
        if (isPremium) {
            onPremiumUpgradeSuccess()
        } else {
            onFreeCloudContent { freeState ->
                mutableStateFlow.update {
                    it.copy(
                        viewState = freeState.copy(
                            isAwaitingPremiumStatus = true,
                        ),
                        dialogState = PlanState.DialogState.Loading(
                            message = BitwardenString.confirming_your_upgrade.asText(),
                        ),
                    )
                }
            }
            triggerSync()
        }
    }

    private fun triggerSync() {
        viewModelScope.launch {
            val result = vaultRepository.syncForResult(forced = true)
            sendAction(PlanAction.Internal.SyncCompleteReceive(result))
        }
    }

    private fun handleSyncCompleteReceive() {
        onFreeCloudContent { freeState ->
            if (!freeState.isAwaitingPremiumStatus) return@onFreeCloudContent

            val activeAccount = authRepository
                .userStateFlow
                .value
                ?.activeAccount
            val isPremium = activeAccount?.hasPremiumBeyondTrial == true
            if (isPremium) {
                onPremiumUpgradeSuccess()
            } else {
                // Persist the pending-upgrade signal so the Vault banner and the Plan-screen
                // Upgrade Now CTA can suppress themselves while the server catches up.
                activeAccount?.userId?.let { userId ->
                    premiumStateManager.markPremiumUpgradePending(userId = userId)
                }
                mutableStateFlow.update {
                    it.copy(
                        dialogState = PlanState.DialogState.PendingUpgrade,
                    )
                }
            }
        }
    }

    // Fires the celebration event only when isConfirmedPremium and a checkout was actually
    // in flight; otherwise this is a silent state recovery.
    private fun promoteFreeCloudToPremiumView(isConfirmedPremium: Boolean) {
        if (state.viewState is PlanState.ViewState.Content.Free.PremiumTrial) {
            // No checkout is ever in flight from the trial details, so there is nothing to
            // celebrate.
            promoteToPremiumView()
            return
        }
        onFreeCloudContent { freeState ->
            if (isConfirmedPremium && freeState.isAwaitingPremiumStatus) {
                onPremiumUpgradeSuccess()
            } else {
                promoteToPremiumView()
            }
        }
    }

    private fun promoteToPremiumView() {
        val viewState = state.viewState
        if (viewState is PlanState.ViewState.Content.Free.Cloud ||
            viewState is PlanState.ViewState.Content.Free.PremiumTrial
        ) {
            mutableStateFlow.update {
                it.copy(
                    viewState = PlanState.ViewState.Loading(
                        message = BitwardenString.loading_subscription.asText(),
                    ),
                    premiumTrial = null,
                    isShowingIncludedFeatures = false,
                )
            }
            viewModelScope.launch {
                sendAction(
                    PlanAction.Internal.SubscriptionResultReceive(
                        result = billingRepository.getSubscription(),
                    ),
                )
            }
        }
    }

    private fun onPremiumUpgradeSuccess() {
        promoteToPremiumView()
        sendEvent(PlanEvent.NavigateToUpgradedToPremium)
    }

    private fun handlePricingResultReceive(
        action: PlanAction.Internal.PricingResultReceive,
    ) {
        when (val result = action.result) {
            is PremiumPlanPricingResult.Success -> {
                val premiumPriceText = currencyFormatter.format(result.annualPrice)
                mutableStateFlow.update {
                    it.copy(
                        viewState = PlanState.ViewState.Content.Free.Cloud(
                            rate = result
                                .annualPrice
                                .toBigDecimal()
                                .toMonthlyMoneyText(currencyFormatter),
                            checkoutUrl = null,
                            isAwaitingPremiumStatus = false,
                            isPremiumUpgradePending = premiumStateManager
                                .upgradeLifecycleStateFlow
                                .value is UpgradeLifecycleState.UpgradePending,
                        ),
                        premiumTrial = when (it.premiumTrial) {
                            is PlanState.PremiumTrialDetails.Active -> {
                                it.premiumTrial.copy(premiumPriceText = premiumPriceText)
                            }

                            is PlanState.PremiumTrialDetails.Ended -> {
                                it.premiumTrial.copy(premiumPriceText = premiumPriceText)
                            }

                            null -> null
                        },
                        dialogState = null,
                    )
                }
                startPendingCheckout()
            }

            is PremiumPlanPricingResult.Error -> {
                mutableStateFlow.update {
                    it.copy(
                        viewState = PlanState.ViewState.Error(
                            message = result.errorMessage?.asText()
                                ?: BitwardenString.pricing_unavailable.asText(),
                            type = PlanState.ViewState.Error.Type.PRICING_UNAVAILABLE,
                        ),
                    )
                }
            }
        }
    }

    private fun startPendingCheckout() {
        if (!state.isCheckoutPending) return
        mutableStateFlow.update { it.copy(isCheckoutPending = false) }
        onFreeCloudContent { freeState ->
            // The user has already paid when an upgrade is pending.
            if (!freeState.isPremiumUpgradePending) handleUpgradeNowClick()
        }
    }

    private fun handleRetryPricingClick() {
        mutableStateFlow.update {
            it.copy(
                viewState = PlanState.ViewState.Loading(
                    message = BitwardenString.loading.asText(),
                ),
            )
        }
        viewModelScope.launch {
            sendAction(
                PlanAction.Internal.PricingResultReceive(
                    result = billingRepository.getPremiumPlanPricing(),
                ),
            )
        }
    }

    private inline fun onFreeCloudContent(
        block: (PlanState.ViewState.Content.Free.Cloud) -> Unit,
    ) {
        (state.viewState as? PlanState.ViewState.Content.Free.Cloud)?.let(block)
    }

    private inline fun onPremiumContent(
        block: (PlanState.ViewState.Content.Premium) -> Unit,
    ) {
        (state.viewState as? PlanState.ViewState.Content.Premium)?.let(block)
    }

    private fun SubscriptionInfo.toPremiumViewState(): PlanState.ViewState.Content.Premium {
        val formattedTotal = currencyFormatter.format(nextChargeTotal)
        val formattedDate = nextCharge?.toLocalizedDate()
        val formattedCancelAt = cancelAt?.toLocalizedDate()
        val formattedCanceled = canceledDate?.toLocalizedDate()
        val formattedSuspension = suspensionDate?.toLocalizedDate()

        return PlanState.ViewState.Content.Premium(
            status = status,
            billingAmountText = seatsCost.toBillingAmountText(cadence, currencyFormatter),
            storageCostText = storageCost.toPresentMoneyText(currencyFormatter),
            discountAmountText = discountAmount.toDiscountMoneyText(currencyFormatter),
            estimatedTaxText = estimatedTax.toRequiredMoneyText(currencyFormatter),
            totalText = nextChargeTotal.toBillingAmountText(cadence, currencyFormatter),
            nextChargeTotalText = formattedTotal,
            nextChargeDateText = formattedDate,
            cancelAtDateText = formattedCancelAt,
            canceledDateText = formattedCanceled,
            suspensionDateText = formattedSuspension,
            gracePeriodDays = gracePeriodDays,
            showCancelButton = status.canBeCanceled(),
        )
    }

    private fun Instant.toLocalizedDate(): String =
        toFormattedDateStyle(
            dateStyle = FormatStyle.LONG,
            locale = Locale.US,
            clock = clock,
        )

    // endregion Shared handlers
}

/**
 * Determines how the Plan screen was reached.
 */
@Serializable
enum class PlanMode {
    /** Back arrow, bottom nav visible (push sub-screen from Settings). */
    Standard,

    /** Close icon, bottom nav hidden (modal overlay from Vault). */
    Modal,
}

/**
 * Models state for the plan screen.
 *
 * @property premiumTrial The details of the user's reverse Premium trial, or `null` when the user
 * has no trial or has acknowledged that it ended.
 * @property isShowingIncludedFeatures Whether a user in a Premium trial is looking at the Premium
 * features rather than at the trial details.
 * @property isCheckoutPending Whether the checkout should start once the pricing has loaded.
 */
@Parcelize
data class PlanState(
    val planMode: PlanMode,
    val viewState: ViewState,
    val dialogState: DialogState?,
    val showsPremiumView: Boolean,
    val isSelfHosted: Boolean,
    val isInAppUpgradeAvailable: Boolean,
    val premiumTrial: PremiumTrialDetails?,
    val isShowingIncludedFeatures: Boolean,
    val isCheckoutPending: Boolean,
) : Parcelable {

    /**
     * The navigation icon drawable resource for the top app bar.
     */
    @get:DrawableRes
    val navigationIcon: Int
        get() = when {
            isShowingIncludedFeatures -> BitwardenDrawable.ic_close
            planMode == PlanMode.Standard -> BitwardenDrawable.ic_back
            else -> BitwardenDrawable.ic_close
        }

    /**
     * The navigation icon content description string resource.
     */
    @get:StringRes
    val navigationIconContentDescription: Int
        get() = when {
            isShowingIncludedFeatures -> BitwardenString.close
            planMode == PlanMode.Standard -> BitwardenString.back
            else -> BitwardenString.close
        }

    /**
     * The title string resource for the top app bar.
     */
    @get:StringRes
    val title: Int
        get() = when {
            showsPremiumView -> BitwardenString.plan
            viewState is ViewState.Content.Free.PremiumTrial -> BitwardenString.premium_trial
            premiumTrial != null && !isShowingIncludedFeatures -> BitwardenString.plan
            else -> BitwardenString.premium
        }

    /**
     * The details of a reverse Premium trial, formatted for display.
     */
    sealed class PremiumTrialDetails : Parcelable {
        /**
         * The yearly price of Premium, or `null` when it is not shown.
         */
        abstract val premiumPriceText: String?

        /**
         * The details of a trial that has not ended yet.
         *
         * @property daysRemaining The number of days left in the trial.
         * @property endDateText When the trial ends.
         * @property startDateText When the trial started, or `null` when it is not known.
         */
        @Parcelize
        data class Active(
            val daysRemaining: Int,
            val endDateText: String,
            val startDateText: String?,
            override val premiumPriceText: String?,
        ) : PremiumTrialDetails()

        /**
         * The details of a trial that has ended.
         *
         * @property endDateText When the trial ended.
         */
        @Parcelize
        data class Ended(
            val endDateText: String,
            override val premiumPriceText: String?,
        ) : PremiumTrialDetails()
    }

    /**
     * Models the content state of the plan screen.
     */
    sealed class ViewState : Parcelable {

        /**
         * Displays a loading state.
         */
        @Parcelize
        data class Loading(val message: Text) : ViewState()

        /**
         * Displays an error state.
         */
        @Parcelize
        data class Error(
            val message: Text,
            val type: Type,
        ) : ViewState() {
            /**
             * The specific type of error this represents.
             */
            enum class Type {
                PRICING_UNAVAILABLE,
                SUBSCRIPTION,
            }
        }

        /**
         * Displays a plan content.
         */
        sealed class Content : ViewState() {
            /**
             * Free user view — shows the upgrade flow for cloud accounts or a
             * "manage on web vault" info card for self-hosted accounts.
             */
            sealed class Free : Content() {

                /**
                 * Free user on a cloud-hosted environment — shows upgrade pricing
                 * and feature list.
                 */
                @Parcelize
                data class Cloud(
                    val rate: String,
                    val checkoutUrl: String?,
                    val isAwaitingPremiumStatus: Boolean,
                    val isPremiumUpgradePending: Boolean,
                ) : Free()

                /**
                 * Free user on a self-hosted environment — Stripe checkout is
                 * unavailable, so the screen redirects the user to manage their
                 * subscription on the web vault.
                 */
                @Parcelize
                data object SelfHosted : Free()

                /**
                 * Free user with an active or ended reverse Premium trial who cannot upgrade in the
                 * app — shows only the trial details from [PlanState.premiumTrial], with no price
                 * or checkout.
                 */
                @Parcelize
                data object PremiumTrial : Free()
            }

            /**
             * Premium user view — shows subscription details and management options.
             *
             * Line-item text fields follow two visibility contracts that mirror the
             * canonical Web subscription card:
             *
             * - **Required** ([billingAmountText], [estimatedTaxText], [totalText]):
             *   the row is always rendered. A zero amount is formatted as `$0.00`
             *   rather than hidden. Defaults are sensible empty values used only
             *   during the initial load — the `DialogState.Loading` overlay covers
             *   the screen during the fetch, so these defaults are never surfaced
             *   to the user.
             * - **Optional** ([storageCostText], [discountAmountText]): a `null`
             *   value signals the screen to omit the row entirely (along with its
             *   leading divider). When non-null, the value is fully formatted by
             *   the view model — the screen renders it verbatim.
             */
            @Parcelize
            data class Premium(
                val status: PremiumSubscriptionStatus? = null,
                val billingAmountText: Text = "".asText(),
                val storageCostText: String? = null,
                val discountAmountText: String? = null,
                val estimatedTaxText: String = "$0.00",
                val totalText: Text = "".asText(),
                val nextChargeTotalText: String? = null,
                val nextChargeDateText: String? = null,
                val cancelAtDateText: String? = null,
                val canceledDateText: String? = null,
                val suspensionDateText: String? = null,
                val gracePeriodDays: Int? = null,
                val showCancelButton: Boolean = false,
            ) : Content()
        }
    }

    /**
     * Represents the dialog/overlay state for the plan screen.
     */
    sealed class DialogState : Parcelable {

        /**
         * Loading overlay with a configurable message.
         */
        @Parcelize
        data class Loading(
            val message: Text,
        ) : DialogState()

        /**
         * Error dialog shown when the checkout session could not be loaded.
         */
        @Parcelize
        data object CheckoutError : DialogState()

        /**
         * Waiting dialog shown when the user returns from checkout without
         * completing payment.
         */
        @Parcelize
        data object WaitingForPayment : DialogState()

        /**
         * Dialog shown after a successful checkout when premium status has not
         * yet been provisioned by the server.
         */
        @Parcelize
        data object PendingUpgrade : DialogState()

        /**
         * Confirmation dialog shown before cancelling premium.
         */
        @Parcelize
        data class CancelConfirmation(
            val nextRenewalDate: String,
        ) : DialogState()

        /**
         * Loading overlay while fetching the portal URL.
         */
        @Parcelize
        data object LoadingPortal : DialogState()

        /**
         * Error dialog shown when the portal URL could not be loaded.
         */
        @Parcelize
        data object PortalError : DialogState()
    }
}

/**
 * Models events for the plan screen.
 */
sealed class PlanEvent {

    /**
     * Launch the user's browser with the given checkout [url] via AuthTab.
     */
    data class LaunchBrowser(
        val url: String,
        val authTabData: AuthTabData,
    ) : PlanEvent(), DeferredBackgroundEvent

    /**
     * Launch the user's browser with the given portal [url].
     */
    data class LaunchPortal(
        val url: String,
    ) : PlanEvent()

    /**
     * Launch the user's browser with the given web vault [url].
     */
    data class LaunchUri(
        val url: String,
    ) : PlanEvent()

    /**
     * Navigate back to the previous screen.
     */
    data object NavigateBack : PlanEvent(), DeferredBackgroundEvent

    /**
     * Navigate to the vault.
     */
    data object NavigateToVault : PlanEvent()

    /**
     * Navigate to the full-screen "Upgraded to Premium" screen. The destination registrant
     * encodes the originating [PlanMode] when issuing the navigation; the screen's dismiss
     * uses that mode to choose pop semantics.
     */
    data object NavigateToUpgradedToPremium : PlanEvent()
}

/**
 * Models actions for the plan screen.
 */
sealed class PlanAction {

    /**
     * The user clicked the back/close button.
     */
    data object BackClick : PlanAction()

    // region Free user actions

    /**
     * The user clicked the upgrade now button.
     */
    data object UpgradeNowClick : PlanAction()

    /**
     * The user dismissed the checkout error dialog.
     */
    data object DismissError : PlanAction()

    /**
     * The user clicked retry on the checkout error dialog.
     */
    data object RetryClick : PlanAction()

    /**
     * The user clicked retry on the pricing error screen.
     */
    data object RetryPricingClick : PlanAction()

    /**
     * The user clicked the close button on the pricing error dialog.
     */
    data object ClosePricingErrorClick : PlanAction()

    /**
     * The user dismissed the waiting for payment dialog.
     */
    data object CancelWaiting : PlanAction()

    /**
     * The user in a Premium trial clicked to see the features included in Premium.
     */
    data object SeeWhatsIncludedClick : PlanAction()

    /**
     * The user whose Premium trial has ended chose to continue on the Free plan.
     */
    data object ContinueWithFreePlanClick : PlanAction()

    /**
     * The user clicked go back on the waiting for payment dialog.
     */
    data object GoBackClick : PlanAction()

    /**
     * The user clicked sync on the pending upgrade dialog.
     */
    data object SyncClick : PlanAction()

    /**
     * The user chose to continue without waiting for upgrade.
     */
    data object ContinueClick : PlanAction()

    // endregion Free user actions

    // region Premium user actions

    /**
     * The user clicked manage plan.
     */
    data object ManagePlanClick : PlanAction()

    /**
     * The user clicked cancel premium.
     */
    data object CancelPremiumClick : PlanAction()

    /**
     * The user confirmed the cancel premium action.
     */
    data object ConfirmCancelClick : PlanAction()

    /**
     * The user dismissed the cancel confirmation dialog.
     */
    data object DismissCancelConfirmation : PlanAction()

    /**
     * The user dismissed the portal error dialog.
     */
    data object DismissPortalError : PlanAction()

    /**
     * The user clicked retry on the portal error dialog.
     */
    data object RetryPortalClick : PlanAction()

    /**
     * The user clicked retry on the subscription error dialog.
     */
    data object RetrySubscriptionClick : PlanAction()

    // endregion Premium user actions

    /**
     * Models actions the view model sends itself.
     */
    sealed class Internal : PlanAction() {

        /**
         * A checkout URL result has been received from the repository.
         */
        data class CheckoutUrlReceive(
            val result: CheckoutSessionResult,
        ) : Internal()

        /**
         * A user state update has been received.
         */
        data class UserStateUpdateReceive(
            val userState: UserState?,
        ) : Internal()

        /**
         * A special circumstance update has been received.
         */
        data class SpecialCircumstanceReceive(
            val specialCircumstance: SpecialCircumstance?,
        ) : Internal()

        /**
         * A vault sync has completed.
         */
        data class SyncCompleteReceive(
            val result: SyncVaultDataResult,
        ) : Internal()

        /**
         * A pricing result has been received from the repository.
         */
        data class PricingResultReceive(
            val result: PremiumPlanPricingResult,
        ) : Internal()

        /**
         * A portal URL result has been received from the repository.
         */
        data class PortalUrlReceive(
            val result: CustomerPortalResult,
        ) : Internal()

        /**
         * A subscription result has been received from the repository.
         */
        data class SubscriptionResultReceive(
            val result: SubscriptionResult,
        ) : Internal()

        /**
         * The shared subscription status state for the active user has updated.
         */
        data class SubscriptionStatusUpdateReceive(
            val state: SubscriptionStatusState,
        ) : Internal()

        /**
         * The shared [UpgradeLifecycleState] for the active user has updated.
         */
        data class UpgradeLifecycleStateReceive(
            val state: UpgradeLifecycleState,
        ) : Internal()

        /**
         * The active user's [PremiumTrialState] has updated.
         */
        data class PremiumTrialStateReceive(
            val state: PremiumTrialState,
        ) : Internal()

        /**
         * Whether in-app billing is available has updated.
         */
        data class InAppUpgradeAvailableReceive(
            val isAvailable: Boolean,
        ) : Internal()
    }
}

/**
 * Returns the [PlanState.PremiumTrialDetails.Ended] of this ended trial. The date is formatted for
 * the user's locale in the [clock]'s time zone.
 */
private fun PremiumTrialState.Ended.toPremiumTrialDetails(
    premiumPriceText: String?,
    clock: Clock,
): PlanState.PremiumTrialDetails.Ended =
    PlanState.PremiumTrialDetails.Ended(
        endDateText = endDate.toFormattedDateStyle(
            dateStyle = FormatStyle.LONG,
            clock = clock,
        ),
        premiumPriceText = premiumPriceText,
    )

/**
 * Returns the [PlanState.PremiumTrialDetails.Active] of this active trial. The dates are formatted
 * for the user's locale in the [clock]'s time zone.
 */
private fun PremiumTrialState.Active.toPremiumTrialDetails(
    trialStartDate: Instant?,
    premiumPriceText: String?,
    clock: Clock,
): PlanState.PremiumTrialDetails.Active =
    PlanState.PremiumTrialDetails.Active(
        daysRemaining = daysRemaining,
        endDateText = endDate.toFormattedDateStyle(
            dateStyle = FormatStyle.LONG,
            clock = clock,
        ),
        startDateText = trialStartDate?.toFormattedDateStyle(
            dateStyle = FormatStyle.LONG,
            clock = clock,
        ),
        premiumPriceText = premiumPriceText,
    )

/**
 * Returns `true` when this status corresponds to a subscription that the user can still
 * cancel through the Stripe portal — i.e., a live subscription. Terminal states (canceled,
 * expired, pending cancellation) and states whose primary action is recovering payment
 * (update payment) do not present a cancel action.
 */
private fun PremiumSubscriptionStatus.canBeCanceled(): Boolean = when (this) {
    PremiumSubscriptionStatus.CANCELED,
    PremiumSubscriptionStatus.EXPIRED,
    PremiumSubscriptionStatus.PENDING_CANCELLATION,
    PremiumSubscriptionStatus.UNPAID,
    PremiumSubscriptionStatus.UPDATE_PAYMENT,
        -> false

    PremiumSubscriptionStatus.ACTIVE,
    PremiumSubscriptionStatus.PAST_DUE,
    PremiumSubscriptionStatus.PAUSED,
        -> true
}
