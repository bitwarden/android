package com.x8bit.bitwarden.ui.platform.feature.premium.plan

import androidx.lifecycle.SavedStateHandle
import app.cash.turbine.test
import com.bitwarden.data.datasource.disk.model.EnvironmentUrlDataJson
import com.bitwarden.data.repository.model.Environment
import com.bitwarden.ui.platform.base.BaseViewModelTest
import com.bitwarden.ui.platform.manager.intent.model.AuthTabData
import com.bitwarden.ui.platform.resource.BitwardenString
import com.bitwarden.ui.util.asText
import com.x8bit.bitwarden.data.auth.repository.AuthRepository
import com.x8bit.bitwarden.data.auth.repository.model.UserState
import com.x8bit.bitwarden.data.billing.manager.PremiumStateManager
import com.x8bit.bitwarden.data.billing.manager.PremiumTrialManager
import com.x8bit.bitwarden.data.billing.repository.BillingRepository
import com.x8bit.bitwarden.data.billing.repository.model.CheckoutSessionResult
import com.x8bit.bitwarden.data.billing.repository.model.CustomerPortalResult
import com.x8bit.bitwarden.data.billing.repository.model.PlanCadence
import com.x8bit.bitwarden.data.billing.repository.model.PremiumPlanPricingResult
import com.x8bit.bitwarden.data.billing.repository.model.PremiumSubscriptionStatus
import com.x8bit.bitwarden.data.billing.repository.model.PremiumTrialState
import com.x8bit.bitwarden.data.billing.repository.model.SubscriptionInfo
import com.x8bit.bitwarden.data.billing.repository.model.SubscriptionResult
import com.x8bit.bitwarden.data.billing.repository.model.SubscriptionStatusState
import com.x8bit.bitwarden.data.billing.repository.model.UpgradeLifecycleState
import com.x8bit.bitwarden.data.billing.util.PremiumCheckoutCallbackResult
import com.x8bit.bitwarden.data.platform.manager.SpecialCircumstanceManager
import com.x8bit.bitwarden.data.platform.manager.model.SpecialCircumstance
import com.x8bit.bitwarden.data.platform.repository.EnvironmentRepository
import com.x8bit.bitwarden.data.vault.manager.model.SyncVaultDataResult
import com.x8bit.bitwarden.data.vault.repository.VaultRepository
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.just
import io.mockk.mockk
import io.mockk.runs
import io.mockk.verify
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test
import java.math.BigDecimal
import java.time.Clock
import java.time.Instant
import java.time.ZoneOffset

@Suppress("LargeClass")
class PlanViewModelTest : BaseViewModelTest() {

    private val mutableUserStateFlow = MutableStateFlow<UserState?>(DEFAULT_USER_STATE)
    private val mockAuthRepository: AuthRepository = mockk {
        every { userStateFlow } returns mutableUserStateFlow
    }
    private val mockBillingRepository: BillingRepository = mockk()
    private val mutableSpecialCircumstanceStateFlow =
        MutableStateFlow<SpecialCircumstance?>(null)
    private val mockSpecialCircumstanceManager: SpecialCircumstanceManager =
        mockk(relaxed = true) {
            every { specialCircumstance } returns mutableSpecialCircumstanceStateFlow.value
            every { specialCircumstanceStateFlow } returns mutableSpecialCircumstanceStateFlow
        }
    private val mockVaultRepository: VaultRepository = mockk {
        coEvery {
            syncForResult(any())
        } returns SyncVaultDataResult.Success(itemsAvailable = true)
    }
    private val mutableSubscriptionStatusStateFlow =
        MutableStateFlow<SubscriptionStatusState>(SubscriptionStatusState.NoSubscription)
    private val mutableLifecycleStateFlow =
        MutableStateFlow<UpgradeLifecycleState>(UpgradeLifecycleState.Free)
    private var mockIsSelfHosted = false
    private val mutableIsInAppUpgradeAvailableFlow = MutableStateFlow(true)
    private val mutablePremiumTrialStateFlow =
        MutableStateFlow<PremiumTrialState>(PremiumTrialState.None)
    private val mutableIsPremiumTrialEndAcknowledgedFlow = MutableStateFlow(false)
    private val mockPremiumStateManager: PremiumStateManager = mockk(relaxed = true) {
        every { subscriptionStatusStateFlow } returns mutableSubscriptionStatusStateFlow
        every { upgradeLifecycleStateFlow } returns mutableLifecycleStateFlow
        every { isSelfHosted } answers { mockIsSelfHosted }
        every { dismissPlanBadge() } just runs
        every { isInAppUpgradeAvailableFlow } returns mutableIsInAppUpgradeAvailableFlow
    }
    private val mockPremiumTrialManager: PremiumTrialManager = mockk(relaxed = true) {
        every { premiumTrialStateFlow } returns mutablePremiumTrialStateFlow
        every {
            isPremiumTrialEndAcknowledgedFlow
        } returns mutableIsPremiumTrialEndAcknowledgedFlow
        every { acknowledgePremiumTrialEnd() } just runs
    }
    private val mutableEnvironmentFlow = MutableStateFlow<Environment>(Environment.Prod.Us)
    private val mockEnvironmentRepository: EnvironmentRepository = mockk {
        every { environment } answers { mutableEnvironmentFlow.value }
        every { environmentStateFlow } returns mutableEnvironmentFlow
    }

    // region PlanMode propagation

    @Test
    fun `initial state should use Standard PlanMode for Standard route`() =
        runTest {
            val viewModel = createViewModel(planMode = PlanMode.Standard)

            viewModel.stateFlow.test {
                assertEquals(PlanMode.Standard, awaitItem().planMode)
            }
        }

    @Test
    fun `initial state should use Modal PlanMode for Modal route`() =
        runTest {
            val viewModel = createViewModel(planMode = PlanMode.Modal)

            viewModel.stateFlow.test {
                assertEquals(PlanMode.Modal, awaitItem().planMode)
            }
        }

    // endregion PlanMode propagation

    @Test
    fun `initialization should dismiss the plan badge`() {
        createViewModel()

        verify(exactly = 1) {
            mockPremiumStateManager.dismissPlanBadge()
        }
    }

    // region Free user path

    @Test
    fun `initial state should be Free ViewState after pricing fetch`() =
        runTest {
            val viewModel = createViewModel()

            viewModel.stateFlow.test {
                assertEquals(DEFAULT_FREE_STATE, awaitItem())
            }
        }

    @Suppress("MaxLineLength")
    @Test
    fun `PremiumCheckoutResult with isSuccess false should show WaitingForPayment when not premium`() =
        runTest {
            val viewModel = createViewModel()

            viewModel.stateFlow.test {
                assertEquals(DEFAULT_FREE_STATE, awaitItem())

                mutableSpecialCircumstanceStateFlow.value =
                    SpecialCircumstance.PremiumCheckout(
                        callbackResult = PremiumCheckoutCallbackResult.Canceled,
                    )

                assertEquals(
                    DEFAULT_FREE_STATE.copy(
                        viewState = PlanState.ViewState.Content.Free.Cloud(
                            rate = "$1.67",
                            checkoutUrl = null,
                            isAwaitingPremiumStatus = true,
                            isPremiumUpgradePending = false,
                        ),
                        dialogState = PlanState.DialogState.WaitingForPayment,
                    ),
                    awaitItem(),
                )
            }

            verify {
                mockSpecialCircumstanceManager.specialCircumstance = null
            }
        }

    @Test
    fun `PremiumCheckoutResult success should navigate to UpgradedToPremium when premium`() =
        runTest {
            mutableUserStateFlow.value = DEFAULT_USER_STATE.copy(
                accounts = listOf(
                    DEFAULT_ACCOUNT.copy(isPremium = true),
                ),
            )

            // The premium subscription must resolve so the screen reaches a Content state and
            // the special-circumstance flow is processed.
            val viewModel = createViewModel(subscriptionResult = SUBSCRIPTION_SUCCESS_ACTIVE)

            viewModel.eventFlow.test {
                mutableSpecialCircumstanceStateFlow.value =
                    SpecialCircumstance.PremiumCheckout(
                        callbackResult = PremiumCheckoutCallbackResult.Success,
                    )

                assertEquals(
                    PlanEvent.NavigateToUpgradedToPremium,
                    awaitItem(),
                )
            }

            verify {
                mockSpecialCircumstanceManager.specialCircumstance = null
            }
        }

    @Test
    fun `BackClick should emit NavigateBack event`() = runTest {
        val viewModel = createViewModel()

        viewModel.eventFlow.test {
            viewModel.trySendAction(PlanAction.BackClick)
            assertEquals(PlanEvent.NavigateBack, awaitItem())
        }
    }

    @Suppress("MaxLineLength")
    @Test
    fun `UpgradeNowClick should transition to Loading then dismiss dialog and emit LaunchBrowser on success`() =
        runTest {
            val checkoutUrl = "https://checkout.stripe.com/session123"
            coEvery {
                mockBillingRepository.getCheckoutSessionUrl()
            } returns CheckoutSessionResult.Success(url = checkoutUrl)

            val viewModel = createViewModel()

            viewModel.stateEventFlow(backgroundScope) { stateFlow, eventFlow ->
                assertEquals(DEFAULT_FREE_STATE, stateFlow.awaitItem())

                viewModel.trySendAction(PlanAction.UpgradeNowClick)

                assertEquals(
                    DEFAULT_FREE_STATE.copy(
                        dialogState = PlanState.DialogState.Loading(
                            message = BitwardenString.opening_checkout.asText(),
                        ),
                    ),
                    stateFlow.awaitItem(),
                )
                assertEquals(
                    DEFAULT_FREE_STATE.copy(
                        viewState = PlanState.ViewState.Content.Free.Cloud(
                            rate = "$1.67",
                            checkoutUrl = checkoutUrl,
                            isAwaitingPremiumStatus = false,
                            isPremiumUpgradePending = false,
                        ),
                        dialogState = null,
                    ),
                    stateFlow.awaitItem(),
                )
                assertEquals(
                    PlanEvent.LaunchBrowser(
                        url = checkoutUrl,
                        authTabData = AuthTabData.CustomScheme(
                            callbackUrl = PREMIUM_CHECKOUT_CALLBACK_URL,
                        ),
                    ),
                    eventFlow.awaitItem(),
                )
            }
        }

    @Test
    fun `UpgradeNowClick should transition to Loading then Error on failure`() =
        runTest {
            coEvery {
                mockBillingRepository.getCheckoutSessionUrl()
            } returns CheckoutSessionResult.Error(
                error = RuntimeException("Network error"),
            )

            val viewModel = createViewModel()

            viewModel.stateFlow.test {
                assertEquals(DEFAULT_FREE_STATE, awaitItem())

                viewModel.trySendAction(PlanAction.UpgradeNowClick)

                assertEquals(
                    DEFAULT_FREE_STATE.copy(
                        dialogState = PlanState.DialogState.Loading(
                            message = BitwardenString.opening_checkout.asText(),
                        ),
                    ),
                    awaitItem(),
                )
                assertEquals(
                    DEFAULT_FREE_STATE.copy(
                        dialogState = PlanState.DialogState.CheckoutError,
                    ),
                    awaitItem(),
                )
            }
        }

    @Suppress("MaxLineLength")
    @Test
    fun `RetryClick should transition to Loading then dismiss dialog and emit LaunchBrowser on success`() =
        runTest {
            val checkoutUrl = "https://checkout.stripe.com/session123"
            coEvery {
                mockBillingRepository.getCheckoutSessionUrl()
            } returns CheckoutSessionResult.Success(url = checkoutUrl)

            val viewModel = createViewModel(
                initialState = DEFAULT_FREE_STATE.copy(
                    dialogState = PlanState.DialogState.CheckoutError,
                ),
                pricingResult = null,
            )

            viewModel.stateEventFlow(backgroundScope) { stateFlow, eventFlow ->
                assertEquals(
                    DEFAULT_FREE_STATE.copy(
                        dialogState = PlanState.DialogState.CheckoutError,
                    ),
                    stateFlow.awaitItem(),
                )

                viewModel.trySendAction(PlanAction.RetryClick)

                assertEquals(
                    DEFAULT_FREE_STATE.copy(
                        dialogState = PlanState.DialogState.Loading(
                            message = BitwardenString.opening_checkout.asText(),
                        ),
                    ),
                    stateFlow.awaitItem(),
                )
                assertEquals(
                    DEFAULT_FREE_STATE.copy(
                        viewState = PlanState.ViewState.Content.Free.Cloud(
                            rate = "$1.67",
                            checkoutUrl = checkoutUrl,
                            isAwaitingPremiumStatus = false,
                            isPremiumUpgradePending = false,
                        ),
                        dialogState = null,
                    ),
                    stateFlow.awaitItem(),
                )
                assertEquals(
                    PlanEvent.LaunchBrowser(
                        url = checkoutUrl,
                        authTabData = AuthTabData.CustomScheme(
                            callbackUrl = PREMIUM_CHECKOUT_CALLBACK_URL,
                        ),
                    ),
                    eventFlow.awaitItem(),
                )
            }
        }

    @Test
    fun `DismissError should transition from Error to Content`() = runTest {
        val viewModel = createViewModel(
            initialState = DEFAULT_FREE_STATE.copy(
                dialogState = PlanState.DialogState.CheckoutError,
            ),
            pricingResult = null,
        )

        viewModel.stateFlow.test {
            assertEquals(
                DEFAULT_FREE_STATE.copy(
                    dialogState = PlanState.DialogState.CheckoutError,
                ),
                awaitItem(),
            )

            viewModel.trySendAction(PlanAction.DismissError)

            assertEquals(DEFAULT_FREE_STATE, awaitItem())
        }
    }

    @Test
    fun `CancelWaiting should transition from WaitingForPayment to Content`() =
        runTest {
            val viewModel = createViewModel(
                initialState = DEFAULT_FREE_STATE.copy(
                    dialogState = PlanState.DialogState.WaitingForPayment,
                ),
                pricingResult = null,
            )

            viewModel.stateFlow.test {
                assertEquals(
                    DEFAULT_FREE_STATE.copy(
                        dialogState = PlanState.DialogState.WaitingForPayment,
                    ),
                    awaitItem(),
                )

                viewModel.trySendAction(PlanAction.CancelWaiting)

                assertEquals(DEFAULT_FREE_STATE, awaitItem())
            }
        }

    @Test
    fun `GoBackClick should emit LaunchBrowser with checkout URL when URL is available`() =
        runTest {
            val checkoutUrl = "https://checkout.stripe.com/session123"
            val freeState = PlanState.ViewState.Content.Free.Cloud(
                rate = "$1.67",
                checkoutUrl = checkoutUrl,
                isAwaitingPremiumStatus = false,
                isPremiumUpgradePending = false,
            )
            val viewModel = createViewModel(
                initialState = DEFAULT_FREE_STATE.copy(
                    viewState = freeState,
                    dialogState = PlanState.DialogState.WaitingForPayment,
                ),
                pricingResult = null,
            )

            viewModel.eventFlow.test {
                viewModel.trySendAction(PlanAction.GoBackClick)
                assertEquals(
                    PlanEvent.LaunchBrowser(
                        url = checkoutUrl,
                        authTabData = AuthTabData.CustomScheme(
                            callbackUrl = PREMIUM_CHECKOUT_CALLBACK_URL,
                        ),
                    ),
                    awaitItem(),
                )
            }
        }

    @Test
    fun `GoBackClick should not emit event when checkout URL is null`() =
        runTest {
            val viewModel = createViewModel(
                initialState = DEFAULT_FREE_STATE.copy(
                    dialogState = PlanState.DialogState.WaitingForPayment,
                ),
                pricingResult = null,
            )

            viewModel.eventFlow.test {
                viewModel.trySendAction(PlanAction.GoBackClick)
                expectNoEvents()
            }
        }

    @Test
    fun `premium flip via canceled special circumstance should navigate to UpgradedToPremium`() =
        runTest {
            val viewModel = createViewModel()

            viewModel.stateEventFlow(backgroundScope) { stateFlow, eventFlow ->
                assertEquals(DEFAULT_FREE_STATE, stateFlow.awaitItem())

                // Simulate returning from checkout canceled (isSuccess = false),
                // then premium status updates.
                mutableSpecialCircumstanceStateFlow.value =
                    SpecialCircumstance.PremiumCheckout(
                        callbackResult = PremiumCheckoutCallbackResult.Canceled,
                    )

                assertEquals(
                    DEFAULT_FREE_STATE.copy(
                        viewState = PlanState.ViewState.Content.Free.Cloud(
                            rate = "$1.67",
                            checkoutUrl = null,
                            isAwaitingPremiumStatus = true,
                            isPremiumUpgradePending = false,
                        ),
                        dialogState = PlanState.DialogState.WaitingForPayment,
                    ),
                    stateFlow.awaitItem(),
                )

                // Simulate premium status flip.
                mutableUserStateFlow.value = DEFAULT_USER_STATE.copy(
                    accounts = listOf(
                        DEFAULT_ACCOUNT.copy(isPremium = true),
                    ),
                )

                // State transitions to a subscription Loading view state.
                assertEquals(
                    DEFAULT_FREE_STATE.copy(
                        viewState = PlanState.ViewState.Loading(
                            message = BitwardenString.loading_subscription.asText(),
                        ),
                        dialogState = PlanState.DialogState.WaitingForPayment,
                        showsPremiumView = true,
                    ),
                    stateFlow.awaitItem(),
                )

                assertEquals(
                    PlanEvent.NavigateToUpgradedToPremium,
                    eventFlow.awaitItem(),
                )
            }
        }

    @Suppress("MaxLineLength")
    @Test
    fun `PremiumCheckoutResult with isSuccess true should trigger sync and show PendingUpgrade when not premium`() =
        runTest {
            val viewModel = createViewModel()

            viewModel.stateFlow.test {
                assertEquals(DEFAULT_FREE_STATE, awaitItem())

                mutableSpecialCircumstanceStateFlow.value =
                    SpecialCircumstance.PremiumCheckout(
                        callbackResult = PremiumCheckoutCallbackResult.Success,
                    )

                // Loading while sync is in progress.
                awaitItem()

                // Sync completes without premium — PendingUpgrade shown.
                assertEquals(
                    DEFAULT_FREE_STATE.copy(
                        viewState = PlanState.ViewState.Content.Free.Cloud(
                            rate = "$1.67",
                            checkoutUrl = null,
                            isAwaitingPremiumStatus = true,
                            isPremiumUpgradePending = false,
                        ),
                        dialogState = PlanState.DialogState.PendingUpgrade,
                    ),
                    awaitItem(),
                )
            }

            verify {
                mockSpecialCircumstanceManager.specialCircumstance = null
                mockPremiumStateManager.markPremiumUpgradePending(userId = DEFAULT_ACCOUNT.userId)
            }
            coVerify {
                mockVaultRepository.syncForResult(forced = true)
            }
        }

    @Suppress("MaxLineLength")
    @Test
    fun `PremiumCheckoutResult with isSuccess true should trigger sync and show PendingUpgrade for a user in a reverse Premium trial`() =
        runTest {
            setUpTrialUser()
            val viewModel = createViewModel()

            viewModel.eventFlow.test {
                viewModel.stateFlow.test {
                    assertEquals(
                        DEFAULT_FREE_STATE.copy(premiumTrial = US_TRIAL_DETAILS),
                        awaitItem(),
                    )

                    mutableSpecialCircumstanceStateFlow.value =
                        SpecialCircumstance.PremiumCheckout(
                            callbackResult = PremiumCheckoutCallbackResult.Success,
                        )

                    // Loading while sync is in progress.
                    awaitItem()

                    assertEquals(
                        DEFAULT_FREE_STATE.copy(
                            viewState = PlanState.ViewState.Content.Free.Cloud(
                                rate = "$1.67",
                                checkoutUrl = null,
                                isAwaitingPremiumStatus = true,
                                isPremiumUpgradePending = false,
                            ),
                            dialogState = PlanState.DialogState.PendingUpgrade,
                            premiumTrial = US_TRIAL_DETAILS,
                        ),
                        awaitItem(),
                    )
                }
                expectNoEvents()
            }

            coVerify {
                mockVaultRepository.syncForResult(forced = true)
            }
        }

    @Test
    fun `ContinueClick dismisses the PendingUpgrade dialog and navigates back`() = runTest {
        val viewModel = createViewModel(
            initialState = DEFAULT_FREE_STATE.copy(
                viewState = PlanState.ViewState.Content.Free.Cloud(
                    rate = "$1.67",
                    checkoutUrl = null,
                    isAwaitingPremiumStatus = true,
                    isPremiumUpgradePending = true,
                ),
                dialogState = PlanState.DialogState.PendingUpgrade,
            ),
            pricingResult = null,
        )

        viewModel.eventFlow.test {
            viewModel.trySendAction(PlanAction.ContinueClick)
            assertEquals(PlanEvent.NavigateBack, awaitItem())
        }
    }

    @Test
    fun `upgradeLifecycleStateFlow updates propagate onto Free Cloud view state`() = runTest {
        val viewModel = createViewModel()

        viewModel.stateFlow.test {
            assertEquals(DEFAULT_FREE_STATE, awaitItem())

            mutableLifecycleStateFlow.value = UpgradeLifecycleState.UpgradePending

            assertEquals(
                DEFAULT_FREE_STATE.copy(
                    viewState = PlanState.ViewState.Content.Free.Cloud(
                        rate = "$1.67",
                        checkoutUrl = null,
                        isAwaitingPremiumStatus = false,
                        isPremiumUpgradePending = true,
                    ),
                ),
                awaitItem(),
            )

            mutableLifecycleStateFlow.value = UpgradeLifecycleState.Free

            assertEquals(DEFAULT_FREE_STATE, awaitItem())
        }
    }

    @Test
    fun `premium status flip should promote off Free view when not awaiting checkout`() =
        runTest {
            val viewModel = createViewModel(subscriptionResult = SUBSCRIPTION_SUCCESS_ACTIVE)

            viewModel.stateEventFlow(backgroundScope) { stateFlow, eventFlow ->
                assertEquals(DEFAULT_FREE_STATE, stateFlow.awaitItem())

                mutableUserStateFlow.value = DEFAULT_USER_STATE.copy(
                    accounts = listOf(
                        DEFAULT_ACCOUNT.copy(isPremium = true),
                    ),
                )

                assertEquals(
                    DEFAULT_FREE_STATE.copy(
                        viewState = PlanState.ViewState.Loading(
                            message = BitwardenString.loading_subscription.asText(),
                        ),
                        showsPremiumView = true,
                    ),
                    stateFlow.awaitItem(),
                )
                assertEquals(DEFAULT_PREMIUM_LOADED_STATE, stateFlow.awaitItem())

                eventFlow.expectNoEvents()
            }
        }

    @Suppress("MaxLineLength")
    @Test
    fun `SubscriptionStatusUpdateReceive with trouble status while awaiting checkout should promote without celebration event`() =
        runTest {
            val initialState = DEFAULT_FREE_STATE.copy(
                viewState = PlanState.ViewState.Content.Free.Cloud(
                    rate = "$1.67",
                    checkoutUrl = null,
                    isAwaitingPremiumStatus = true,
                    isPremiumUpgradePending = false,
                ),
                dialogState = PlanState.DialogState.WaitingForPayment,
            )
            val viewModel = createViewModel(
                initialState = initialState,
                pricingResult = null,
                subscriptionResult = SubscriptionResult.Success(
                    subscription = SUBSCRIPTION_INFO_ACTIVE.copy(
                        status = PremiumSubscriptionStatus.CANCELED,
                        canceledDate = Instant.parse("2026-04-21T00:00:00Z"),
                    ),
                ),
            )

            viewModel.stateEventFlow(backgroundScope) { stateFlow, eventFlow ->
                assertEquals(initialState, stateFlow.awaitItem())

                mutableSubscriptionStatusStateFlow.value = SubscriptionStatusState.Available(
                    status = PremiumSubscriptionStatus.CANCELED,
                )

                assertEquals(
                    initialState.copy(
                        viewState = PlanState.ViewState.Loading(
                            message = BitwardenString.loading_subscription.asText(),
                        ),
                    ),
                    stateFlow.awaitItem(),
                )

                assertEquals(
                    initialState.copy(
                        viewState = DEFAULT_PREMIUM_ACTIVE_VIEW_STATE.copy(
                            status = PremiumSubscriptionStatus.CANCELED,
                            canceledDateText = "April 21, 2026",
                            showCancelButton = false,
                        ),
                        dialogState = null,
                    ),
                    stateFlow.awaitItem(),
                )

                eventFlow.expectNoEvents()
            }
        }

    @Test
    fun `saved state should be restored`() = runTest {
        val savedState = DEFAULT_FREE_STATE.copy(
            dialogState = PlanState.DialogState.CheckoutError,
        )
        val viewModel = createViewModel(
            initialState = savedState,
            pricingResult = null,
        )

        viewModel.stateFlow.test {
            assertEquals(savedState, awaitItem())
        }
    }

    // endregion Free user path

    // region Self-hosted path

    @Test
    fun `initial state on self-hosted should be Free SelfHosted ViewState`() = runTest {
        mockIsSelfHosted = true
        mutableEnvironmentFlow.value = Environment.SelfHosted(
            environmentUrlData = EnvironmentUrlDataJson.DEFAULT_US,
        )
        val viewModel = createViewModel(
            pricingResult = null,
        )

        viewModel.stateFlow.test {
            assertEquals(
                PlanState(
                    planMode = PlanMode.Modal,
                    viewState = PlanState.ViewState.Content.Free.SelfHosted,
                    dialogState = null,
                    showsPremiumView = false,
                    isSelfHosted = true,
                    isInAppUpgradeAvailable = true,
                    premiumTrial = null,
                    isShowingIncludedFeatures = false,
                    isCheckoutPending = false,
                ),
                awaitItem(),
            )
        }
    }

    @Test
    fun `initial state on self-hosted should not fetch pricing`() = runTest {
        mockIsSelfHosted = true
        mutableEnvironmentFlow.value = Environment.SelfHosted(
            environmentUrlData = EnvironmentUrlDataJson.DEFAULT_US,
        )
        createViewModel(pricingResult = null)

        coVerify(exactly = 0) {
            mockBillingRepository.getPremiumPlanPricing()
        }
    }

    @Test
    fun `self-hosted with debug disable flag enabled should show Free Cloud and fetch pricing`() =
        runTest {
            // The PremiumStateManager helper reports false when the debug-disable flag is on,
            // so the view model treats the self-hosted env as cloud for premium-upgrade purposes.
            mockIsSelfHosted = false
            mutableEnvironmentFlow.value = Environment.SelfHosted(
                environmentUrlData = EnvironmentUrlDataJson.DEFAULT_US,
            )
            val viewModel = createViewModel()

            viewModel.stateFlow.test {
                assertEquals(DEFAULT_FREE_STATE, awaitItem())
            }
            coVerify(exactly = 1) {
                mockBillingRepository.getPremiumPlanPricing()
            }
        }

    // endregion Self-hosted path

    // region Pricing fetch

    @Test
    fun `initial state before pricing fetch resolves should show Loading view state`() =
        runTest {
            val viewModel = createViewModel(pricingResult = null)

            viewModel.stateFlow.test {
                assertEquals(
                    PlanState(
                        planMode = PlanMode.Modal,
                        viewState = PlanState.ViewState.Loading(
                            message = BitwardenString.loading.asText(),
                        ),
                        dialogState = null,
                        showsPremiumView = false,
                        isSelfHosted = false,
                        isInAppUpgradeAvailable = true,
                        premiumTrial = null,
                        isShowingIncludedFeatures = false,
                        isCheckoutPending = false,
                    ),
                    awaitItem(),
                )
            }
        }

    @Test
    fun `pricing fetch failure should show Error view state`() =
        runTest {
            val viewModel = createViewModel(
                pricingResult = PremiumPlanPricingResult.Error(
                    error = RuntimeException("Network error"),
                ),
            )

            viewModel.stateFlow.test {
                assertEquals(
                    PlanState(
                        planMode = PlanMode.Modal,
                        viewState = PlanState.ViewState.Error(
                            message = BitwardenString.pricing_unavailable.asText(),
                            type = PlanState.ViewState.Error.Type.PRICING_UNAVAILABLE,
                        ),
                        dialogState = null,
                        showsPremiumView = false,
                        isSelfHosted = false,
                        isInAppUpgradeAvailable = true,
                        premiumTrial = null,
                        isShowingIncludedFeatures = false,
                        isCheckoutPending = false,
                    ),
                    awaitItem(),
                )
            }
        }

    @Test
    fun `RetryPricingClick should transition to Loading then Free on success`() =
        runTest {
            val viewModel = createViewModel(
                pricingResult = PremiumPlanPricingResult.Error(
                    error = RuntimeException("Network error"),
                ),
            )

            viewModel.stateFlow.test {
                assertEquals(
                    PlanState(
                        planMode = PlanMode.Modal,
                        viewState = PlanState.ViewState.Error(
                            message = BitwardenString.pricing_unavailable.asText(),
                            type = PlanState.ViewState.Error.Type.PRICING_UNAVAILABLE,
                        ),
                        dialogState = null,
                        showsPremiumView = false,
                        isSelfHosted = false,
                        isInAppUpgradeAvailable = true,
                        premiumTrial = null,
                        isShowingIncludedFeatures = false,
                        isCheckoutPending = false,
                    ),
                    awaitItem(),
                )

                // Override mock for retry to return success.
                coEvery {
                    mockBillingRepository.getPremiumPlanPricing()
                } returns DEFAULT_PRICING_SUCCESS

                viewModel.trySendAction(PlanAction.RetryPricingClick)

                assertEquals(
                    PlanState(
                        planMode = PlanMode.Modal,
                        viewState = PlanState.ViewState.Loading(
                            message = BitwardenString.loading.asText(),
                        ),
                        dialogState = null,
                        showsPremiumView = false,
                        isSelfHosted = false,
                        isInAppUpgradeAvailable = true,
                        premiumTrial = null,
                        isShowingIncludedFeatures = false,
                        isCheckoutPending = false,
                    ),
                    awaitItem(),
                )
                assertEquals(
                    DEFAULT_FREE_STATE,
                    awaitItem(),
                )
            }
        }

    @Test
    fun `ClosePricingErrorClick should emit NavigateBack`() =
        runTest {
            val viewModel = createViewModel(
                pricingResult = PremiumPlanPricingResult.Error(
                    error = RuntimeException("Network error"),
                ),
            )

            viewModel.eventFlow.test {
                viewModel.trySendAction(PlanAction.ClosePricingErrorClick)

                assertEquals(
                    PlanEvent.NavigateBack,
                    awaitItem(),
                )
            }
        }

    @Test
    fun `init should fetch pricing for Free viewstate`() = runTest {
        createViewModel()

        coVerify(exactly = 1) {
            mockBillingRepository.getPremiumPlanPricing()
        }
    }

    @Test
    fun `init should not fetch pricing for Premium viewstate`() = runTest {
        mutableUserStateFlow.value = DEFAULT_USER_STATE.copy(
            accounts = listOf(DEFAULT_ACCOUNT.copy(isPremium = true)),
        )

        createViewModel()

        coVerify(exactly = 0) {
            mockBillingRepository.getPremiumPlanPricing()
        }
    }

    // endregion Pricing fetch

    // region Premium user path

    @Test
    fun `initial state should be Loading ViewState for premium user`() =
        runTest {
            markUserPremium()

            val viewModel = createViewModel()

            viewModel.stateFlow.test {
                assertEquals(DEFAULT_PREMIUM_LOADING_STATE, awaitItem())
            }
        }

    @Test
    fun `init should fetch subscription for Premium viewstate`() = runTest {
        markUserPremium()

        createViewModel(subscriptionResult = SUBSCRIPTION_SUCCESS_ACTIVE)

        coVerify(exactly = 1) {
            mockBillingRepository.getSubscription()
        }
    }

    @Test
    fun `init should not fetch subscription for Free viewstate`() = runTest {
        createViewModel()

        coVerify(exactly = 0) {
            mockBillingRepository.getSubscription()
        }
    }

    @Test
    fun `init opens Premium view when account is free but status is in a trouble state`() =
        runTest {
            mutableSubscriptionStatusStateFlow.value = SubscriptionStatusState.Available(
                status = PremiumSubscriptionStatus.CANCELED,
            )
            val viewModel = createViewModel(
                subscriptionResult = SubscriptionResult.Success(
                    subscription = SUBSCRIPTION_INFO_ACTIVE.copy(
                        status = PremiumSubscriptionStatus.CANCELED,
                        canceledDate = Instant.parse("2026-04-21T00:00:00Z"),
                    ),
                ),
            )

            viewModel.stateFlow.test {
                assertEquals(
                    DEFAULT_PREMIUM_LOADED_STATE.copy(
                        viewState = DEFAULT_PREMIUM_ACTIVE_VIEW_STATE.copy(
                            status = PremiumSubscriptionStatus.CANCELED,
                            canceledDateText = "April 21, 2026",
                            showCancelButton = false,
                        ),
                    ),
                    awaitItem(),
                )
            }
        }

    @Test
    fun `SubscriptionStatusUpdateReceive promotes Free view to Premium on trouble status`() =
        runTest {
            val viewModel = createViewModel(
                subscriptionResult = SubscriptionResult.Success(
                    subscription = SUBSCRIPTION_INFO_ACTIVE.copy(
                        status = PremiumSubscriptionStatus.CANCELED,
                        canceledDate = Instant.parse("2026-04-21T00:00:00Z"),
                    ),
                ),
            )

            viewModel.stateFlow.test {
                assertEquals(DEFAULT_FREE_STATE, awaitItem())
                mutableSubscriptionStatusStateFlow.value = SubscriptionStatusState.Available(
                    status = PremiumSubscriptionStatus.CANCELED,
                )
                val loadingState = awaitItem()
                assertEquals(
                    PlanState.ViewState.Loading(
                        message = BitwardenString.loading_subscription.asText(),
                    ),
                    loadingState.viewState,
                )
                assertEquals(null, loadingState.dialogState)
                val loadedState = awaitItem()
                assertEquals(
                    DEFAULT_PREMIUM_ACTIVE_VIEW_STATE.copy(
                        status = PremiumSubscriptionStatus.CANCELED,
                        canceledDateText = "April 21, 2026",
                        showCancelButton = false,
                    ),
                    loadedState.viewState,
                )
            }
        }

    @Suppress("MaxLineLength")
    @Test
    fun `SubscriptionStatusUpdateReceive with ACTIVE status promotes premium account off Free view`() =
        runTest {
            markUserPremium()
            val viewModel = createViewModel(subscriptionResult = SubscriptionResult.NotFound)

            viewModel.stateEventFlow(backgroundScope) { stateFlow, eventFlow ->
                // The NotFound fallback leaves the account premium while the view is still
                // showing Free.Cloud content.
                assertEquals(
                    DEFAULT_FREE_STATE.copy(showsPremiumView = true),
                    stateFlow.awaitItem(),
                )

                coEvery {
                    mockBillingRepository.getSubscription()
                } returns SUBSCRIPTION_SUCCESS_ACTIVE
                mutableSubscriptionStatusStateFlow.value = SubscriptionStatusState.Available(
                    status = PremiumSubscriptionStatus.ACTIVE,
                )

                assertEquals(
                    DEFAULT_FREE_STATE.copy(
                        viewState = PlanState.ViewState.Loading(
                            message = BitwardenString.loading_subscription.asText(),
                        ),
                        showsPremiumView = true,
                    ),
                    stateFlow.awaitItem(),
                )
                assertEquals(DEFAULT_PREMIUM_LOADED_STATE, stateFlow.awaitItem())

                eventFlow.expectNoEvents()
            }
        }

    @Suppress("MaxLineLength")
    @Test
    fun `SubscriptionStatusUpdateReceive with ACTIVE status does not promote a user in a reverse Premium trial`() =
        runTest {
            setUpTrialUser()
            val viewModel = createViewModel()

            viewModel.stateEventFlow(backgroundScope) { stateFlow, eventFlow ->
                assertEquals(
                    DEFAULT_FREE_STATE.copy(premiumTrial = US_TRIAL_DETAILS),
                    stateFlow.awaitItem(),
                )

                mutableSubscriptionStatusStateFlow.value = SubscriptionStatusState.Available(
                    status = PremiumSubscriptionStatus.ACTIVE,
                )

                stateFlow.expectNoEvents()
                eventFlow.expectNoEvents()
            }
        }

    @Test
    fun `SubscriptionResultReceive NotFound falls back to Free view and fetches pricing`() =
        runTest {
            markUserPremium()

            val viewModel = createViewModel(
                subscriptionResult = SubscriptionResult.NotFound,
            )

            viewModel.stateFlow.test {
                // The account is premium, so showsPremiumView stays true even though the
                // missing subscription drops the screen back to the Free Cloud upgrade view.
                assertEquals(DEFAULT_FREE_STATE.copy(showsPremiumView = true), awaitItem())
            }
        }

    @Suppress("MaxLineLength")
    @Test
    fun `SubscriptionResultReceive NotFound keeps Loading view state up while pricing fetch is pending`() =
        runTest {
            markUserPremium()

            val viewModel = createViewModel(
                subscriptionResult = SubscriptionResult.NotFound,
                pricingResult = null,
            )

            viewModel.stateFlow.test {
                assertEquals(
                    DEFAULT_PREMIUM_LOADING_STATE.copy(
                        viewState = PlanState.ViewState.Loading(
                            message = BitwardenString.loading.asText(),
                        ),
                    ),
                    awaitItem(),
                )
            }
        }

    @Test
    fun `SubscriptionResultReceive Success should populate Premium state from SubscriptionInfo`() =
        runTest {
            markUserPremium()

            val viewModel = createViewModel(
                subscriptionResult = SUBSCRIPTION_SUCCESS_ACTIVE,
            )

            viewModel.stateFlow.test {
                assertEquals(DEFAULT_PREMIUM_LOADED_STATE, awaitItem())
            }
        }

    @Test
    fun `SubscriptionResultReceive Success with Canceled status should hide cancel button`() =
        runTest {
            markUserPremium()

            val viewModel = createViewModel(
                subscriptionResult = SubscriptionResult.Success(
                    subscription = SUBSCRIPTION_INFO_ACTIVE.copy(
                        status = PremiumSubscriptionStatus.CANCELED,
                        canceledDate = Instant.parse("2026-04-21T00:00:00Z"),
                    ),
                ),
            )

            viewModel.stateFlow.test {
                assertEquals(
                    DEFAULT_PREMIUM_LOADED_STATE.copy(
                        viewState = DEFAULT_PREMIUM_ACTIVE_VIEW_STATE.copy(
                            status = PremiumSubscriptionStatus.CANCELED,
                            canceledDateText = "April 21, 2026",
                            showCancelButton = false,
                        ),
                    ),
                    awaitItem(),
                )
            }
        }

    @Test
    fun `SubscriptionResultReceive Success with UpdatePayment status should describe update`() =
        runTest {
            markUserPremium()

            val viewModel = createViewModel(
                subscriptionResult = SubscriptionResult.Success(
                    subscription = SUBSCRIPTION_INFO_ACTIVE.copy(
                        status = PremiumSubscriptionStatus.UPDATE_PAYMENT,
                        suspensionDate = Instant.parse("2026-04-21T00:00:00Z"),
                    ),
                ),
            )

            viewModel.stateFlow.test {
                assertEquals(
                    DEFAULT_PREMIUM_LOADED_STATE.copy(
                        viewState = DEFAULT_PREMIUM_ACTIVE_VIEW_STATE.copy(
                            status = PremiumSubscriptionStatus.UPDATE_PAYMENT,
                            suspensionDateText = "April 21, 2026",
                            showCancelButton = false,
                        ),
                    ),
                    awaitItem(),
                )
            }
        }

    @Test
    fun `SubscriptionResultReceive Success with PastDue status should describe grace period`() =
        runTest {
            markUserPremium()

            val viewModel = createViewModel(
                subscriptionResult = SubscriptionResult.Success(
                    subscription = SUBSCRIPTION_INFO_ACTIVE.copy(
                        status = PremiumSubscriptionStatus.PAST_DUE,
                        suspensionDate = Instant.parse("2026-04-21T00:00:00Z"),
                        gracePeriodDays = 7,
                    ),
                ),
            )

            viewModel.stateFlow.test {
                assertEquals(
                    DEFAULT_PREMIUM_LOADED_STATE.copy(
                        viewState = DEFAULT_PREMIUM_ACTIVE_VIEW_STATE.copy(
                            status = PremiumSubscriptionStatus.PAST_DUE,
                            suspensionDateText = "April 21, 2026",
                            gracePeriodDays = 7,
                        ),
                    ),
                    awaitItem(),
                )
            }
        }

    @Test
    fun `SubscriptionResultReceive Success with PastDue and null gracePeriodDays uses fallback`() =
        runTest {
            markUserPremium()

            val viewModel = createViewModel(
                subscriptionResult = SubscriptionResult.Success(
                    subscription = SUBSCRIPTION_INFO_ACTIVE.copy(
                        status = PremiumSubscriptionStatus.PAST_DUE,
                        suspensionDate = Instant.parse("2026-04-21T00:00:00Z"),
                        gracePeriodDays = null,
                    ),
                ),
            )

            viewModel.stateFlow.test {
                assertEquals(
                    DEFAULT_PREMIUM_LOADED_STATE.copy(
                        viewState = DEFAULT_PREMIUM_ACTIVE_VIEW_STATE.copy(
                            status = PremiumSubscriptionStatus.PAST_DUE,
                            suspensionDateText = "April 21, 2026",
                            gracePeriodDays = null,
                        ),
                    ),
                    awaitItem(),
                )
            }
        }

    @Test
    fun `SubscriptionResultReceive Success with Paused status should describe paused`() =
        runTest {
            markUserPremium()

            val viewModel = createViewModel(
                subscriptionResult = SubscriptionResult.Success(
                    subscription = SUBSCRIPTION_INFO_ACTIVE.copy(
                        status = PremiumSubscriptionStatus.PAUSED,
                    ),
                ),
            )

            viewModel.stateFlow.test {
                assertEquals(
                    DEFAULT_PREMIUM_LOADED_STATE.copy(
                        viewState = DEFAULT_PREMIUM_ACTIVE_VIEW_STATE.copy(
                            status = PremiumSubscriptionStatus.PAUSED,
                        ),
                    ),
                    awaitItem(),
                )
            }
        }

    @Test
    fun `SubscriptionResultReceive Success with Expired status should hide cancel button`() =
        runTest {
            markUserPremium()

            val viewModel = createViewModel(
                subscriptionResult = SubscriptionResult.Success(
                    subscription = SUBSCRIPTION_INFO_ACTIVE.copy(
                        status = PremiumSubscriptionStatus.EXPIRED,
                    ),
                ),
            )

            viewModel.stateFlow.test {
                assertEquals(
                    DEFAULT_PREMIUM_LOADED_STATE.copy(
                        viewState = DEFAULT_PREMIUM_ACTIVE_VIEW_STATE.copy(
                            status = PremiumSubscriptionStatus.EXPIRED,
                            showCancelButton = false,
                        ),
                    ),
                    awaitItem(),
                )
            }
        }

    @Test
    fun `SubscriptionResultReceive Success with Monthly cadence formats per-month rate`() =
        runTest {
            markUserPremium()

            val viewModel = createViewModel(
                subscriptionResult = SubscriptionResult.Success(
                    subscription = SUBSCRIPTION_INFO_ACTIVE.copy(
                        cadence = PlanCadence.MONTHLY,
                    ),
                ),
            )

            viewModel.stateFlow.test {
                assertEquals(
                    DEFAULT_PREMIUM_LOADED_STATE.copy(
                        viewState = DEFAULT_PREMIUM_ACTIVE_VIEW_STATE.copy(
                            billingAmountText = BitwardenString
                                .billing_rate_per_month
                                .asText("$19.80"),
                            totalText = BitwardenString
                                .billing_rate_per_month
                                .asText("$45.55"),
                        ),
                    ),
                    awaitItem(),
                )
            }
        }

    @Test
    fun `SubscriptionResultReceive Success with zero seatsCost still renders billing row`() =
        runTest {
            markUserPremium()

            val viewModel = createViewModel(
                subscriptionResult = SubscriptionResult.Success(
                    subscription = SUBSCRIPTION_INFO_ACTIVE.copy(
                        seatsCost = BigDecimal.ZERO,
                    ),
                ),
            )

            viewModel.stateFlow.test {
                assertEquals(
                    DEFAULT_PREMIUM_LOADED_STATE.copy(
                        viewState = DEFAULT_PREMIUM_ACTIVE_VIEW_STATE.copy(
                            billingAmountText = BitwardenString
                                .billing_rate_per_year
                                .asText("$0.00"),
                        ),
                    ),
                    awaitItem(),
                )
            }
        }

    @Test
    fun `SubscriptionResultReceive Success with null line items hides discount and storage rows`() =
        runTest {
            markUserPremium()

            val viewModel = createViewModel(
                subscriptionResult = SubscriptionResult.Success(
                    subscription = SUBSCRIPTION_INFO_ACTIVE.copy(
                        storageCost = null,
                        discountAmount = null,
                    ),
                ),
            )

            viewModel.stateFlow.test {
                assertEquals(
                    DEFAULT_PREMIUM_LOADED_STATE.copy(
                        viewState = DEFAULT_PREMIUM_ACTIVE_VIEW_STATE.copy(
                            storageCostText = null,
                            discountAmountText = null,
                        ),
                    ),
                    awaitItem(),
                )
            }
        }

    @Test
    fun `SubscriptionResultReceive Success renders zero storage row but hides zero discount`() =
        runTest {
            markUserPremium()

            val viewModel = createViewModel(
                subscriptionResult = SubscriptionResult.Success(
                    subscription = SUBSCRIPTION_INFO_ACTIVE.copy(
                        storageCost = BigDecimal.ZERO,
                        discountAmount = BigDecimal.ZERO,
                        estimatedTax = BigDecimal.ZERO,
                    ),
                ),
            )

            viewModel.stateFlow.test {
                assertEquals(
                    DEFAULT_PREMIUM_LOADED_STATE.copy(
                        viewState = DEFAULT_PREMIUM_ACTIVE_VIEW_STATE.copy(
                            storageCostText = "$0.00",
                            discountAmountText = null,
                            estimatedTaxText = "$0.00",
                        ),
                    ),
                    awaitItem(),
                )
            }
        }

    @Test
    fun `SubscriptionResultReceive Success with zero nextChargeTotal renders zero total row`() =
        runTest {
            markUserPremium()

            val viewModel = createViewModel(
                subscriptionResult = SubscriptionResult.Success(
                    subscription = SUBSCRIPTION_INFO_ACTIVE.copy(
                        nextChargeTotal = BigDecimal.ZERO,
                    ),
                ),
            )

            viewModel.stateFlow.test {
                assertEquals(
                    DEFAULT_PREMIUM_LOADED_STATE.copy(
                        viewState = DEFAULT_PREMIUM_ACTIVE_VIEW_STATE.copy(
                            totalText = BitwardenString
                                .billing_rate_per_year
                                .asText("$0.00"),
                            nextChargeTotalText = "$0.00",
                        ),
                    ),
                    awaitItem(),
                )
            }
        }

    @Test
    fun `SubscriptionResultReceive Success with Monthly cadence renders total with month suffix`() =
        runTest {
            markUserPremium()

            val viewModel = createViewModel(
                subscriptionResult = SubscriptionResult.Success(
                    subscription = SUBSCRIPTION_INFO_ACTIVE.copy(
                        cadence = PlanCadence.MONTHLY,
                        nextChargeTotal = BigDecimal.ZERO,
                    ),
                ),
            )

            viewModel.stateFlow.test {
                assertEquals(
                    DEFAULT_PREMIUM_LOADED_STATE.copy(
                        viewState = DEFAULT_PREMIUM_ACTIVE_VIEW_STATE.copy(
                            billingAmountText = BitwardenString
                                .billing_rate_per_month
                                .asText("$19.80"),
                            totalText = BitwardenString
                                .billing_rate_per_month
                                .asText("$0.00"),
                            nextChargeTotalText = "$0.00",
                        ),
                    ),
                    awaitItem(),
                )
            }
        }

    @Test
    fun `SubscriptionResultReceive Success with null nextCharge shows placeholder date`() =
        runTest {
            markUserPremium()

            val viewModel = createViewModel(
                subscriptionResult = SubscriptionResult.Success(
                    subscription = SUBSCRIPTION_INFO_ACTIVE.copy(
                        nextCharge = null,
                    ),
                ),
            )

            viewModel.stateFlow.test {
                assertEquals(
                    DEFAULT_PREMIUM_LOADED_STATE.copy(
                        viewState = DEFAULT_PREMIUM_ACTIVE_VIEW_STATE.copy(
                            nextChargeDateText = null,
                        ),
                    ),
                    awaitItem(),
                )
            }
        }

    @Test
    fun `SubscriptionResultReceive Error should show Error view state`() = runTest {
        markUserPremium()

        val viewModel = createViewModel(
            subscriptionResult = SubscriptionResult.Error(error = RuntimeException("boom")),
        )

        viewModel.stateFlow.test {
            assertEquals(
                DEFAULT_PREMIUM_LOADING_STATE.copy(
                    viewState = PlanState.ViewState.Error(
                        message = BitwardenString.trouble_loading_subscription.asText(),
                        type = PlanState.ViewState.Error.Type.SUBSCRIPTION,
                    ),
                ),
                awaitItem(),
            )
        }
    }

    @Test
    fun `RetrySubscriptionClick should transition to Loading then refetch subscription`() =
        runTest {
            markUserPremium()

            val viewModel = createViewModel(
                subscriptionResult = SUBSCRIPTION_SUCCESS_ACTIVE,
            )

            viewModel.stateFlow.test {
                assertEquals(DEFAULT_PREMIUM_LOADED_STATE, awaitItem())

                viewModel.trySendAction(PlanAction.RetrySubscriptionClick)

                assertEquals(
                    DEFAULT_PREMIUM_LOADED_STATE.copy(
                        viewState = PlanState.ViewState.Loading(
                            message = BitwardenString.loading_subscription.asText(),
                        ),
                    ),
                    awaitItem(),
                )
                assertEquals(DEFAULT_PREMIUM_LOADED_STATE, awaitItem())
            }
            coVerify(exactly = 2) { mockBillingRepository.getSubscription() }
        }

    @Test
    fun `ManagePlanClick should emit LaunchUri with web vault subscription URL`() = runTest {
        markUserPremium()

        val viewModel = createViewModel(subscriptionResult = SUBSCRIPTION_SUCCESS_ACTIVE)

        viewModel.stateEventFlow(backgroundScope) { stateFlow, eventFlow ->
            assertEquals(DEFAULT_PREMIUM_LOADED_STATE, stateFlow.awaitItem())

            viewModel.trySendAction(PlanAction.ManagePlanClick)

            assertEquals(
                PlanEvent.LaunchUri(
                    url = "https://vault.bitwarden.com/#/settings/subscription/premium",
                ),
                eventFlow.awaitItem(),
            )
        }
        coVerify(exactly = 0) { mockBillingRepository.getPortalUrl() }
    }

    @Test
    fun `ManagePlanClick should fall back to base URL when webVault is null`() = runTest {
        markUserPremium()
        every { mockEnvironmentRepository.environment } returns Environment.SelfHosted(
            environmentUrlData = EnvironmentUrlDataJson(base = "https://self-hosted.example"),
        )

        val viewModel = createViewModel(subscriptionResult = SUBSCRIPTION_SUCCESS_ACTIVE)

        viewModel.stateEventFlow(backgroundScope) { stateFlow, eventFlow ->
            assertEquals(DEFAULT_PREMIUM_LOADED_STATE, stateFlow.awaitItem())

            viewModel.trySendAction(PlanAction.ManagePlanClick)

            assertEquals(
                PlanEvent.LaunchUri(
                    url = "https://self-hosted.example/#/settings/subscription/premium",
                ),
                eventFlow.awaitItem(),
            )
        }
    }

    @Test
    fun `CancelPremiumClick should show CancelConfirmation with next renewal date`() = runTest {
        markUserPremium()

        val viewModel = createViewModel(
            subscriptionResult = SUBSCRIPTION_SUCCESS_ACTIVE,
        )

        viewModel.stateFlow.test {
            assertEquals(DEFAULT_PREMIUM_LOADED_STATE, awaitItem())

            viewModel.trySendAction(PlanAction.CancelPremiumClick)

            assertEquals(
                DEFAULT_PREMIUM_LOADED_STATE.copy(
                    dialogState = PlanState.DialogState.CancelConfirmation(
                        nextRenewalDate = "April 2, 2026",
                    ),
                ),
                awaitItem(),
            )
        }
    }

    @Test
    fun `DismissCancelConfirmation should clear dialog`() = runTest {
        markUserPremium()

        val viewModel = createViewModel(
            subscriptionResult = SUBSCRIPTION_SUCCESS_ACTIVE,
        )

        viewModel.stateFlow.test {
            assertEquals(DEFAULT_PREMIUM_LOADED_STATE, awaitItem())

            viewModel.trySendAction(PlanAction.CancelPremiumClick)
            assertEquals(
                DEFAULT_PREMIUM_LOADED_STATE.copy(
                    dialogState = PlanState.DialogState.CancelConfirmation(
                        nextRenewalDate = "April 2, 2026",
                    ),
                ),
                awaitItem(),
            )

            viewModel.trySendAction(PlanAction.DismissCancelConfirmation)
            assertEquals(DEFAULT_PREMIUM_LOADED_STATE, awaitItem())
        }
    }

    @Test
    fun `RetryPortalClick should show LoadingPortal then emit LaunchPortal on success`() =
        runTest {
            markUserPremium()

            val viewModel = createViewModel(
                subscriptionResult = SUBSCRIPTION_SUCCESS_ACTIVE,
                portalResult = CustomerPortalResult.Success(url = "https://portal"),
            )

            viewModel.stateEventFlow(backgroundScope) { stateFlow, eventFlow ->
                assertEquals(DEFAULT_PREMIUM_LOADED_STATE, stateFlow.awaitItem())

                viewModel.trySendAction(PlanAction.RetryPortalClick)

                assertEquals(
                    DEFAULT_PREMIUM_LOADED_STATE.copy(
                        dialogState = PlanState.DialogState.LoadingPortal,
                    ),
                    stateFlow.awaitItem(),
                )
                assertEquals(
                    PlanEvent.LaunchPortal(url = "https://portal"),
                    eventFlow.awaitItem(),
                )
                assertEquals(DEFAULT_PREMIUM_LOADED_STATE, stateFlow.awaitItem())
            }
        }

    @Test
    fun `RetryPortalClick should show PortalError on failure`() = runTest {
        markUserPremium()

        val viewModel = createViewModel(
            subscriptionResult = SUBSCRIPTION_SUCCESS_ACTIVE,
            portalResult = CustomerPortalResult.Error(error = RuntimeException("boom")),
        )

        viewModel.stateFlow.test {
            assertEquals(DEFAULT_PREMIUM_LOADED_STATE, awaitItem())

            viewModel.trySendAction(PlanAction.RetryPortalClick)

            assertEquals(
                DEFAULT_PREMIUM_LOADED_STATE.copy(
                    dialogState = PlanState.DialogState.LoadingPortal,
                ),
                awaitItem(),
            )
            assertEquals(
                DEFAULT_PREMIUM_LOADED_STATE.copy(
                    dialogState = PlanState.DialogState.PortalError,
                ),
                awaitItem(),
            )
        }
    }

    @Suppress("MaxLineLength")
    @Test
    fun `StripePortal circumstance should clear circumstance, show loading, and refetch subscription`() =
        runTest {
            markUserPremium()

            val viewModel = createViewModel(
                subscriptionResult = SUBSCRIPTION_SUCCESS_ACTIVE,
            )

            viewModel.stateFlow.test {
                assertEquals(DEFAULT_PREMIUM_LOADED_STATE, awaitItem())

                mutableSpecialCircumstanceStateFlow.value =
                    SpecialCircumstance.StripePortal

                assertEquals(
                    DEFAULT_PREMIUM_LOADED_STATE.copy(
                        viewState = PlanState.ViewState.Loading(
                            message = BitwardenString.loading_subscription.asText(),
                        ),
                    ),
                    awaitItem(),
                )
                assertEquals(DEFAULT_PREMIUM_LOADED_STATE, awaitItem())
            }

            verify { mockSpecialCircumstanceManager.specialCircumstance = null }
            coVerify(exactly = 2) { mockBillingRepository.getSubscription() }
        }

    @Test
    fun `StripePortal return applies PENDING_CANCELLATION status to view state`() =
        runTest {
            markUserPremium()
            val cancelAt = Instant.parse("2026-05-01T00:00:00Z")
            val pendingResult = SubscriptionResult.Success(
                subscription = SUBSCRIPTION_INFO_ACTIVE.copy(
                    status = PremiumSubscriptionStatus.PENDING_CANCELLATION,
                    cancelAt = cancelAt,
                ),
            )
            val viewModel = createViewModel(
                subscriptionResult = SUBSCRIPTION_SUCCESS_ACTIVE,
            )

            viewModel.stateFlow.test {
                assertEquals(DEFAULT_PREMIUM_LOADED_STATE, awaitItem())

                // Re-stub the second fetch (portal-return refetch) to return PENDING_CANCELLATION.
                coEvery { mockBillingRepository.getSubscription() } returns pendingResult
                mutableSpecialCircumstanceStateFlow.value =
                    SpecialCircumstance.StripePortal

                assertEquals(
                    DEFAULT_PREMIUM_LOADED_STATE.copy(
                        viewState = PlanState.ViewState.Loading(
                            message = BitwardenString.loading_subscription.asText(),
                        ),
                    ),
                    awaitItem(),
                )
                assertEquals(
                    DEFAULT_PREMIUM_LOADED_STATE.copy(
                        viewState = DEFAULT_PREMIUM_ACTIVE_VIEW_STATE.copy(
                            status = PremiumSubscriptionStatus.PENDING_CANCELLATION,
                            cancelAtDateText = "May 1, 2026",
                            showCancelButton = false,
                        ),
                    ),
                    awaitItem(),
                )
            }
        }

    @Suppress("MaxLineLength")
    @Test
    fun `toPremiumViewState for PENDING_CANCELLATION should populate cancelAtDateText and hide cancel button`() =
        runTest {
            markUserPremium()
            val cancelAt = Instant.parse("2026-05-01T00:00:00Z")
            val viewModel = createViewModel(
                subscriptionResult = SubscriptionResult.Success(
                    subscription = SUBSCRIPTION_INFO_ACTIVE.copy(
                        status = PremiumSubscriptionStatus.PENDING_CANCELLATION,
                        cancelAt = cancelAt,
                    ),
                ),
            )

            viewModel.stateFlow.test {
                assertEquals(
                    DEFAULT_PREMIUM_LOADED_STATE.copy(
                        viewState = DEFAULT_PREMIUM_ACTIVE_VIEW_STATE.copy(
                            status = PremiumSubscriptionStatus.PENDING_CANCELLATION,
                            cancelAtDateText = "May 1, 2026",
                            showCancelButton = false,
                        ),
                    ),
                    awaitItem(),
                )
            }
        }

    @Test
    fun `init opens Premium view when free account holds PENDING_CANCELLATION status`() =
        runTest {
            mutableSubscriptionStatusStateFlow.value = SubscriptionStatusState.Available(
                status = PremiumSubscriptionStatus.PENDING_CANCELLATION,
            )
            val cancelAt = Instant.parse("2026-05-01T00:00:00Z")
            val viewModel = createViewModel(
                subscriptionResult = SubscriptionResult.Success(
                    subscription = SUBSCRIPTION_INFO_ACTIVE.copy(
                        status = PremiumSubscriptionStatus.PENDING_CANCELLATION,
                        cancelAt = cancelAt,
                    ),
                ),
            )

            viewModel.stateFlow.test {
                assertEquals(
                    DEFAULT_PREMIUM_LOADED_STATE.copy(
                        viewState = DEFAULT_PREMIUM_ACTIVE_VIEW_STATE.copy(
                            status = PremiumSubscriptionStatus.PENDING_CANCELLATION,
                            cancelAtDateText = "May 1, 2026",
                            showCancelButton = false,
                        ),
                    ),
                    awaitItem(),
                )
            }
        }

    private fun markUserPremium() {
        mutableUserStateFlow.value = DEFAULT_USER_STATE.copy(
            accounts = listOf(DEFAULT_ACCOUNT.copy(isPremium = true)),
        )
    }

    // endregion Premium user path

    @Test
    fun `US trial user should see the trial details with the Premium price`() = runTest {
        setUpTrialUser()

        val viewModel = createViewModel(planMode = PlanMode.Standard)

        assertEquals(DEFAULT_US_TRIAL_STATE, viewModel.stateFlow.value)
    }

    @Test
    fun `trial details should omit the start date when the creation date is unknown`() =
        runTest {
            setUpTrialUser(creationDate = null)

            val viewModel = createViewModel(planMode = PlanMode.Standard)

            assertEquals(
                DEFAULT_US_TRIAL_STATE.copy(
                    premiumTrial = US_TRIAL_DETAILS.copy(startDateText = null),
                ),
                viewModel.stateFlow.value,
            )
        }

    @Test
    fun `Non-US trial user should see only the trial details without fetching pricing`() =
        runTest {
            setUpTrialUser()
            mutableIsInAppUpgradeAvailableFlow.value = false

            val viewModel = createViewModel(planMode = PlanMode.Standard)

            assertEquals(DEFAULT_NON_US_TRIAL_STATE, viewModel.stateFlow.value)
            coVerify(exactly = 0) { mockBillingRepository.getPremiumPlanPricing() }
        }

    @Test
    fun `self-hosted user should not see trial details`() = runTest {
        setUpTrialUser()
        mockIsSelfHosted = true

        val viewModel = createViewModel(planMode = PlanMode.Standard)

        assertEquals(
            DEFAULT_FREE_STATE.copy(
                planMode = PlanMode.Standard,
                viewState = PlanState.ViewState.Content.Free.SelfHosted,
                isSelfHosted = true,
            ),
            viewModel.stateFlow.value,
        )
    }

    @Test
    fun `US user whose trial has ended should see the trial ended details with the price`() =
        runTest {
            mutablePremiumTrialStateFlow.value = PremiumTrialState.Ended(endDate = TRIAL_END_DATE)

            val viewModel = createViewModel(planMode = PlanMode.Standard)

            assertEquals(DEFAULT_US_TRIAL_ENDED_STATE, viewModel.stateFlow.value)
        }

    @Test
    fun `Non-US user whose trial has ended should see the trial ended details without pricing`() =
        runTest {
            mutablePremiumTrialStateFlow.value = PremiumTrialState.Ended(endDate = TRIAL_END_DATE)
            mutableIsInAppUpgradeAvailableFlow.value = false

            val viewModel = createViewModel(planMode = PlanMode.Standard)

            assertEquals(DEFAULT_NON_US_TRIAL_ENDED_STATE, viewModel.stateFlow.value)
            coVerify(exactly = 0) { mockBillingRepository.getPremiumPlanPricing() }
        }

    @Test
    fun `acknowledged ended trial should leave the plan page as it is for a Free user`() =
        runTest {
            mutablePremiumTrialStateFlow.value = PremiumTrialState.Ended(endDate = TRIAL_END_DATE)
            mutableIsPremiumTrialEndAcknowledgedFlow.value = true
            listOf(true, false).forEach { isInAppUpgradeAvailable ->
                mutableIsInAppUpgradeAvailableFlow.value = isInAppUpgradeAvailable

                val viewModel = createViewModel()

                assertEquals(
                    DEFAULT_FREE_STATE.copy(isInAppUpgradeAvailable = isInAppUpgradeAvailable),
                    viewModel.stateFlow.value,
                )
            }
        }

    @Test
    fun `self-hosted user should not see the trial ended details`() = runTest {
        mutablePremiumTrialStateFlow.value = PremiumTrialState.Ended(endDate = TRIAL_END_DATE)
        mockIsSelfHosted = true

        val viewModel = createViewModel()

        assertEquals(
            DEFAULT_FREE_STATE.copy(
                viewState = PlanState.ViewState.Content.Free.SelfHosted,
                isSelfHosted = true,
            ),
            viewModel.stateFlow.value,
        )
    }

    @Suppress("MaxLineLength")
    @Test
    fun `ContinueWithFreePlanClick should acknowledge the end of the trial and emit NavigateToVault`() =
        runTest {
            mutablePremiumTrialStateFlow.value = PremiumTrialState.Ended(endDate = TRIAL_END_DATE)
            val viewModel = createViewModel(planMode = PlanMode.Standard)

            viewModel.eventFlow.test {
                viewModel.trySendAction(PlanAction.ContinueWithFreePlanClick)
                assertEquals(PlanEvent.NavigateToVault, awaitItem())
            }
            verify(exactly = 1) { mockPremiumTrialManager.acknowledgePremiumTrialEnd() }
            assertEquals(
                DEFAULT_US_TRIAL_ENDED_STATE.copy(premiumTrial = null),
                viewModel.stateFlow.value,
            )
        }

    @Test
    fun `SeeWhatsIncludedClick should show the Premium features until BackClick`() = runTest {
        setUpTrialUser()
        val viewModel = createViewModel(planMode = PlanMode.Standard)

        viewModel.stateEventFlow(backgroundScope) { stateFlow, eventFlow ->
            assertEquals(DEFAULT_US_TRIAL_STATE, stateFlow.awaitItem())

            viewModel.trySendAction(PlanAction.SeeWhatsIncludedClick)
            assertEquals(
                DEFAULT_US_TRIAL_STATE.copy(isShowingIncludedFeatures = true),
                stateFlow.awaitItem(),
            )

            viewModel.trySendAction(PlanAction.BackClick)
            assertEquals(DEFAULT_US_TRIAL_STATE, stateFlow.awaitItem())
            eventFlow.expectNoEvents()

            viewModel.trySendAction(PlanAction.BackClick)
            assertEquals(PlanEvent.NavigateBack, eventFlow.awaitItem())
        }
    }

    @Test
    fun `UpgradeNowClick from the trial details should open the existing checkout`() = runTest {
        setUpTrialUser()
        coEvery {
            mockBillingRepository.getCheckoutSessionUrl()
        } returns CheckoutSessionResult.Success(url = "https://checkout.stripe.com/session")
        val viewModel = createViewModel(planMode = PlanMode.Standard)

        viewModel.eventFlow.test {
            viewModel.trySendAction(PlanAction.UpgradeNowClick)
            assertEquals(
                PlanEvent.LaunchBrowser(
                    url = "https://checkout.stripe.com/session",
                    authTabData = AuthTabData.CustomScheme(
                        callbackUrl = "bitwarden://premium-checkout-result",
                    ),
                ),
                awaitItem(),
            )
        }
        assertEquals(
            DEFAULT_US_TRIAL_STATE.copy(
                viewState = DEFAULT_US_TRIAL_STATE.viewState.let {
                    (it as PlanState.ViewState.Content.Free.Cloud).copy(
                        checkoutUrl = "https://checkout.stripe.com/session",
                    )
                },
            ),
            viewModel.stateFlow.value,
        )
    }

    @Test
    fun `UpgradeNowClick from the trial details should show the opening checkout loading`() =
        runTest {
            setUpTrialUser()
            coEvery { mockBillingRepository.getCheckoutSessionUrl() } coAnswers {
                awaitCancellation()
            }
            val viewModel = createViewModel(planMode = PlanMode.Standard)

            viewModel.trySendAction(PlanAction.UpgradeNowClick)

            assertEquals(
                DEFAULT_US_TRIAL_STATE.copy(
                    dialogState = PlanState.DialogState.Loading(
                        message = BitwardenString.opening_checkout.asText(),
                    ),
                ),
                viewModel.stateFlow.value,
            )
        }

    @Test
    fun `a pending checkout should start once when the pricing has loaded`() = runTest {
        setUpTrialUser()
        coEvery {
            mockBillingRepository.getCheckoutSessionUrl()
        } returns CheckoutSessionResult.Success(url = "https://checkout.stripe.com/session")
        val viewModel = createViewModel(planMode = PlanMode.Standard, shouldStartCheckout = true)

        viewModel.eventFlow.test {
            assertEquals(
                PlanEvent.LaunchBrowser(
                    url = "https://checkout.stripe.com/session",
                    authTabData = AuthTabData.CustomScheme(
                        callbackUrl = "bitwarden://premium-checkout-result",
                    ),
                ),
                awaitItem(),
            )

            viewModel.trySendAction(PlanAction.RetryPricingClick)
            expectNoEvents()
        }
        assertEquals(DEFAULT_US_TRIAL_STATE, viewModel.stateFlow.value)
        coVerify(exactly = 1) { mockBillingRepository.getCheckoutSessionUrl() }
    }

    @Test
    fun `a pending checkout should wait for the pricing to be retried after it failed`() = runTest {
        setUpTrialUser()
        coEvery { mockBillingRepository.getCheckoutSessionUrl() } coAnswers { awaitCancellation() }
        val viewModel = createViewModel(
            planMode = PlanMode.Standard,
            shouldStartCheckout = true,
            pricingResult = PremiumPlanPricingResult.Error(error = Throwable("Fail")),
        )
        assertEquals(
            DEFAULT_US_TRIAL_STATE.copy(
                viewState = PlanState.ViewState.Error(
                    message = BitwardenString.pricing_unavailable.asText(),
                    type = PlanState.ViewState.Error.Type.PRICING_UNAVAILABLE,
                ),
                premiumTrial = US_TRIAL_DETAILS.copy(premiumPriceText = null),
                isCheckoutPending = true,
            ),
            viewModel.stateFlow.value,
        )
        coVerify(exactly = 0) { mockBillingRepository.getCheckoutSessionUrl() }

        coEvery { mockBillingRepository.getPremiumPlanPricing() } returns DEFAULT_PRICING_SUCCESS
        viewModel.trySendAction(PlanAction.RetryPricingClick)

        assertEquals(
            DEFAULT_US_TRIAL_STATE.copy(
                dialogState = PlanState.DialogState.Loading(
                    message = BitwardenString.opening_checkout.asText(),
                ),
            ),
            viewModel.stateFlow.value,
        )
        coVerify(exactly = 1) { mockBillingRepository.getCheckoutSessionUrl() }
    }

    @Test
    fun `a checkout that already started should not start again when the state is restored`() =
        runTest {
            setUpTrialUser()

            val viewModel = createViewModel(
                initialState = DEFAULT_US_TRIAL_STATE,
                planMode = PlanMode.Standard,
                shouldStartCheckout = true,
            )

            assertEquals(DEFAULT_US_TRIAL_STATE, viewModel.stateFlow.value)
            coVerify(exactly = 0) { mockBillingRepository.getCheckoutSessionUrl() }
        }

    @Test
    fun `a pending checkout should not start while an upgrade is pending`() = runTest {
        setUpTrialUser()
        mutableLifecycleStateFlow.value = UpgradeLifecycleState.UpgradePending

        val viewModel = createViewModel(planMode = PlanMode.Standard, shouldStartCheckout = true)

        assertEquals(
            DEFAULT_US_TRIAL_STATE.copy(
                viewState = DEFAULT_US_TRIAL_STATE.viewState.let {
                    (it as PlanState.ViewState.Content.Free.Cloud).copy(
                        isPremiumUpgradePending = true,
                    )
                },
            ),
            viewModel.stateFlow.value,
        )
        coVerify(exactly = 0) { mockBillingRepository.getCheckoutSessionUrl() }
    }

    @Test
    fun `trial days remaining updates should update the trial details`() = runTest {
        setUpTrialUser()
        val viewModel = createViewModel(planMode = PlanMode.Standard)

        viewModel.stateFlow.test {
            assertEquals(DEFAULT_US_TRIAL_STATE, awaitItem())

            mutablePremiumTrialStateFlow.value = PremiumTrialState.Active(
                endDate = TRIAL_END_DATE,
                daysRemaining = 1,
            )
            assertEquals(
                DEFAULT_US_TRIAL_STATE.copy(
                    premiumTrial = US_TRIAL_DETAILS.copy(daysRemaining = 1),
                ),
                awaitItem(),
            )
        }
    }

    @Test
    fun `US trial ending should show the trial ended details`() = runTest {
        setUpTrialUser()
        val viewModel = createViewModel(planMode = PlanMode.Standard)

        viewModel.stateFlow.test {
            assertEquals(DEFAULT_US_TRIAL_STATE, awaitItem())

            viewModel.trySendAction(PlanAction.SeeWhatsIncludedClick)
            assertEquals(
                DEFAULT_US_TRIAL_STATE.copy(isShowingIncludedFeatures = true),
                awaitItem(),
            )

            mutablePremiumTrialStateFlow.value = PremiumTrialState.Ended(endDate = TRIAL_END_DATE)
            assertEquals(DEFAULT_US_TRIAL_ENDED_STATE, awaitItem())
        }
    }

    @Test
    fun `US trial extended after it ended should show the trial details with the price`() =
        runTest {
            setUpTrialUser()
            val activeTrialState = mutablePremiumTrialStateFlow.value
            mutablePremiumTrialStateFlow.value = PremiumTrialState.Ended(endDate = TRIAL_END_DATE)
            val viewModel = createViewModel(planMode = PlanMode.Standard)

            viewModel.stateFlow.test {
                assertEquals(DEFAULT_US_TRIAL_ENDED_STATE, awaitItem())

                mutablePremiumTrialStateFlow.value = activeTrialState
                assertEquals(DEFAULT_US_TRIAL_STATE, awaitItem())
            }
        }

    @Test
    fun `Non-US trial ending should show the trial ended details`() = runTest {
        setUpTrialUser()
        mutableIsInAppUpgradeAvailableFlow.value = false
        val viewModel = createViewModel(planMode = PlanMode.Standard)

        viewModel.stateFlow.test {
            assertEquals(DEFAULT_NON_US_TRIAL_STATE, awaitItem())

            mutablePremiumTrialStateFlow.value = PremiumTrialState.Ended(endDate = TRIAL_END_DATE)
            assertEquals(DEFAULT_NON_US_TRIAL_ENDED_STATE, awaitItem())
        }
    }

    @Test
    fun `Trial details should load pricing once in-app upgrade becomes available`() = runTest {
        setUpTrialUser()
        mutableIsInAppUpgradeAvailableFlow.value = false
        val viewModel = createViewModel(planMode = PlanMode.Standard)

        viewModel.stateFlow.test {
            assertEquals(DEFAULT_NON_US_TRIAL_STATE, awaitItem())

            mutableIsInAppUpgradeAvailableFlow.value = true

            assertEquals(
                DEFAULT_NON_US_TRIAL_STATE.copy(
                    isInAppUpgradeAvailable = true,
                    viewState = PlanState.ViewState.Loading(
                        message = BitwardenString.loading.asText(),
                    ),
                ),
                awaitItem(),
            )
            assertEquals(DEFAULT_US_TRIAL_STATE, awaitItem())
        }
    }

    @Test
    fun `Non-US trial ending once acknowledged should leave the plan page`() = runTest {
        setUpTrialUser()
        mutableIsInAppUpgradeAvailableFlow.value = false
        mutableIsPremiumTrialEndAcknowledgedFlow.value = true
        val viewModel = createViewModel(planMode = PlanMode.Standard)

        viewModel.stateEventFlow(backgroundScope) { stateFlow, eventFlow ->
            assertEquals(DEFAULT_NON_US_TRIAL_STATE, stateFlow.awaitItem())

            mutablePremiumTrialStateFlow.value = PremiumTrialState.Ended(endDate = TRIAL_END_DATE)

            assertEquals(
                DEFAULT_NON_US_TRIAL_STATE.copy(premiumTrial = null),
                stateFlow.awaitItem(),
            )
            assertEquals(PlanEvent.NavigateBack, eventFlow.awaitItem())
        }
    }

    @Test
    fun `Non-US trial user who becomes Premium should see the Premium view`() = runTest {
        setUpTrialUser()
        mutableIsInAppUpgradeAvailableFlow.value = false
        val viewModel = createViewModel(planMode = PlanMode.Standard)

        viewModel.stateFlow.test {
            assertEquals(DEFAULT_NON_US_TRIAL_STATE, awaitItem())

            mutableUserStateFlow.value = DEFAULT_USER_STATE.copy(
                accounts = listOf(DEFAULT_ACCOUNT.copy(isPremium = true)),
            )
            assertEquals(
                DEFAULT_PREMIUM_LOADING_STATE.copy(
                    planMode = PlanMode.Standard,
                    isInAppUpgradeAvailable = false,
                ),
                awaitItem(),
            )
        }
    }

    @Test
    fun `US trial user completing checkout should be celebrated and moved to the Premium view`() =
        runTest {
            setUpTrialUser()
            coEvery { mockVaultRepository.syncForResult(forced = true) } coAnswers {
                // The sync reports the purchase: the user now has Premium beyond the trial.
                mutablePremiumTrialStateFlow.value = PremiumTrialState.None
                mutableUserStateFlow.value = DEFAULT_USER_STATE.copy(
                    accounts = listOf(DEFAULT_ACCOUNT.copy(isPremium = true)),
                )
                SyncVaultDataResult.Success(itemsAvailable = true)
            }
            val viewModel = createViewModel(
                planMode = PlanMode.Standard,
                subscriptionResult = SUBSCRIPTION_SUCCESS_ACTIVE,
            )

            viewModel.eventFlow.test {
                mutableSpecialCircumstanceStateFlow.value = SpecialCircumstance.PremiumCheckout(
                    callbackResult = PremiumCheckoutCallbackResult.Success,
                )
                assertEquals(PlanEvent.NavigateToUpgradedToPremium, awaitItem())
                expectNoEvents()
            }
            assertEquals(
                DEFAULT_PREMIUM_LOADED_STATE.copy(planMode = PlanMode.Standard),
                viewModel.stateFlow.value,
            )
        }

    private fun setUpTrialUser(creationDate: Instant? = TRIAL_START_DATE) {
        mutableUserStateFlow.value = DEFAULT_USER_STATE.copy(
            accounts = listOf(
                DEFAULT_ACCOUNT.copy(
                    isPremium = true,
                    isPremiumTrialActive = true,
                    premiumTrialEndDate = TRIAL_END_DATE,
                    creationDate = creationDate,
                ),
            ),
        )
        mutablePremiumTrialStateFlow.value = PremiumTrialState.Active(
            endDate = TRIAL_END_DATE,
            daysRemaining = 30,
        )
    }

    @Suppress("LongParameterList")
    private fun createViewModel(
        initialState: PlanState? = null,
        planMode: PlanMode = PlanMode.Modal,
        shouldStartCheckout: Boolean = false,
        pricingResult: PremiumPlanPricingResult? = DEFAULT_PRICING_SUCCESS,
        subscriptionResult: SubscriptionResult? = null,
        portalResult: CustomerPortalResult? = null,
        clock: Clock = FIXED_CLOCK,
    ): PlanViewModel {
        coEvery {
            mockBillingRepository.getPremiumPlanPricing()
        } coAnswers {
            pricingResult ?: awaitCancellation()
        }
        coEvery {
            mockBillingRepository.getSubscription()
        } coAnswers {
            subscriptionResult ?: awaitCancellation()
        }
        coEvery {
            mockBillingRepository.getPortalUrl()
        } coAnswers {
            portalResult ?: awaitCancellation()
        }
        val savedStateHandle = SavedStateHandle().apply {
            set("state", initialState)
        }
        return PlanViewModel(
            planMode = planMode,
            shouldStartCheckout = shouldStartCheckout,
            savedStateHandle = savedStateHandle,
            authRepository = mockAuthRepository,
            billingRepository = mockBillingRepository,
            premiumStateManager = mockPremiumStateManager,
            premiumTrialManager = mockPremiumTrialManager,
            specialCircumstanceManager = mockSpecialCircumstanceManager,
            vaultRepository = mockVaultRepository,
            environmentRepository = mockEnvironmentRepository,
            clock = clock,
        )
    }
}

private val DEFAULT_ACCOUNT = UserState.Account(
    userId = "user-id-1",
    name = "Test User",
    email = "test@bitwarden.com",
    avatarColorHex = "#000000",
    environment = mockk(),
    isPremium = false,
    isPremiumFromSelf = false,
    isLoggedIn = true,
    isVaultUnlocked = true,
    needsPasswordReset = false,
    isBiometricsEnabled = false,
    organizations = emptyList(),
    needsMasterPassword = false,
    trustedDevice = null,
    hasMasterPassword = true,
    isUsingKeyConnector = false,
    onboardingStatus = mockk(),
    firstTimeState = mockk(),
    isExportable = false,
    creationDate = null,
)

private val DEFAULT_USER_STATE = UserState(
    activeUserId = "user-id-1",
    accounts = listOf(DEFAULT_ACCOUNT),
    hasPendingAccountAddition = false,
)

private val DEFAULT_FREE_STATE = PlanState(
    planMode = PlanMode.Modal,
    viewState = PlanState.ViewState.Content.Free.Cloud(
        rate = "$1.67",
        checkoutUrl = null,
        isAwaitingPremiumStatus = false,
        isPremiumUpgradePending = false,
    ),
    dialogState = null,
    showsPremiumView = false,
    isSelfHosted = false,
    isInAppUpgradeAvailable = true,
    premiumTrial = null,
    isShowingIncludedFeatures = false,
    isCheckoutPending = false,
)

private const val ANNUAL_PRICE = 19.99

private val FIXED_CLOCK: Clock = Clock.fixed(
    Instant.parse("2026-04-21T00:00:00Z"),
    ZoneOffset.UTC,
)

private val SUBSCRIPTION_INFO_ACTIVE = SubscriptionInfo(
    status = PremiumSubscriptionStatus.ACTIVE,
    cadence = PlanCadence.ANNUALLY,
    seatsCost = BigDecimal("19.80"),
    storageCost = BigDecimal("24.00"),
    discountAmount = BigDecimal("2.10"),
    estimatedTax = BigDecimal("3.85"),
    nextChargeTotal = BigDecimal("45.55"),
    nextCharge = Instant.parse("2026-04-02T00:00:00Z"),
    cancelAt = null,
    canceledDate = null,
    suspensionDate = null,
    gracePeriodDays = null,
)

private val SUBSCRIPTION_SUCCESS_ACTIVE =
    SubscriptionResult.Success(subscription = SUBSCRIPTION_INFO_ACTIVE)

private val DEFAULT_PRICING_SUCCESS = PremiumPlanPricingResult.Success(
    annualPrice = ANNUAL_PRICE,
)

private val DEFAULT_PREMIUM_ACTIVE_VIEW_STATE = PlanState.ViewState.Content.Premium(
    status = PremiumSubscriptionStatus.ACTIVE,
    billingAmountText = BitwardenString.billing_rate_per_year.asText("$19.80"),
    storageCostText = "$24.00",
    discountAmountText = "\u2212$2.10",
    estimatedTaxText = "$3.85",
    totalText = BitwardenString.billing_rate_per_year.asText("$45.55"),
    nextChargeTotalText = "$45.55",
    nextChargeDateText = "April 2, 2026",
    showCancelButton = true,
)

private val DEFAULT_PREMIUM_LOADED_STATE = PlanState(
    planMode = PlanMode.Modal,
    viewState = DEFAULT_PREMIUM_ACTIVE_VIEW_STATE,
    dialogState = null,
    showsPremiumView = true,
    isSelfHosted = false,
    isInAppUpgradeAvailable = true,
    premiumTrial = null,
    isShowingIncludedFeatures = false,
    isCheckoutPending = false,
)

private val TRIAL_START_DATE: Instant = Instant.parse("2026-12-03T10:00:00Z")
private val TRIAL_END_DATE: Instant = Instant.parse("2027-01-02T12:00:00Z")

private val US_TRIAL_DETAILS = PlanState.PremiumTrialDetails.Active(
    daysRemaining = 30,
    endDateText = "January 2, 2027",
    startDateText = "December 3, 2026",
    premiumPriceText = "$19.99",
)

private val DEFAULT_US_TRIAL_STATE = DEFAULT_FREE_STATE.copy(
    planMode = PlanMode.Standard,
    premiumTrial = US_TRIAL_DETAILS,
)

private val DEFAULT_NON_US_TRIAL_STATE = DEFAULT_FREE_STATE.copy(
    planMode = PlanMode.Standard,
    viewState = PlanState.ViewState.Content.Free.PremiumTrial,
    isInAppUpgradeAvailable = false,
    premiumTrial = US_TRIAL_DETAILS.copy(premiumPriceText = null),
)

private val DEFAULT_US_TRIAL_ENDED_STATE = DEFAULT_FREE_STATE.copy(
    planMode = PlanMode.Standard,
    premiumTrial = PlanState.PremiumTrialDetails.Ended(
        endDateText = "January 2, 2027",
        premiumPriceText = "$19.99",
    ),
)

private val DEFAULT_NON_US_TRIAL_ENDED_STATE = DEFAULT_FREE_STATE.copy(
    planMode = PlanMode.Standard,
    viewState = PlanState.ViewState.Content.Free.PremiumTrial,
    isInAppUpgradeAvailable = false,
    premiumTrial = PlanState.PremiumTrialDetails.Ended(
        endDateText = "January 2, 2027",
        premiumPriceText = null,
    ),
)

private val DEFAULT_PREMIUM_LOADING_STATE = PlanState(
    planMode = PlanMode.Modal,
    viewState = PlanState.ViewState.Loading(
        message = BitwardenString.loading_subscription.asText(),
    ),
    dialogState = null,
    showsPremiumView = true,
    isSelfHosted = false,
    isInAppUpgradeAvailable = true,
    premiumTrial = null,
    isShowingIncludedFeatures = false,
    isCheckoutPending = false,
)
