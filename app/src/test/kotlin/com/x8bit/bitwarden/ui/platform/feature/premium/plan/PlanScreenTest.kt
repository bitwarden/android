package com.x8bit.bitwarden.ui.platform.feature.premium.plan

import android.content.Intent
import androidx.activity.result.ActivityResultLauncher
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.filterToOne
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasScrollAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.text.font.FontWeight
import androidx.core.net.toUri
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.LifecycleRegistry
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.bitwarden.core.data.repository.util.bufferedMutableSharedFlow
import com.bitwarden.ui.platform.manager.IntentManager
import com.bitwarden.ui.platform.manager.intent.model.AuthTabData
import com.bitwarden.ui.platform.resource.BitwardenString
import com.bitwarden.ui.util.asText
import com.x8bit.bitwarden.data.billing.repository.model.PremiumSubscriptionStatus
import com.x8bit.bitwarden.ui.platform.base.BitwardenComposeTest
import com.x8bit.bitwarden.ui.platform.model.AuthTabLaunchers
import io.mockk.every
import io.mockk.just
import io.mockk.mockk
import io.mockk.runs
import io.mockk.verify
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@Suppress("LargeClass")
class PlanScreenTest : BitwardenComposeTest() {

    private var onNavigateBackCalled = false
    private var onNavigateToUpgradedToPremiumCalled = false
    private var onNavigateToVaultCalled = false
    private val premiumCheckoutLauncher: ActivityResultLauncher<Intent> = mockk()
    private val stripePortalLauncher: ActivityResultLauncher<Intent> = mockk()

    private val lifecycleOwner = object : LifecycleOwner {
        override val lifecycle = LifecycleRegistry(this)
    }
    private val mutableEventFlow = bufferedMutableSharedFlow<PlanEvent>()
    private val mutableStateFlow = MutableStateFlow(DEFAULT_FREE_STATE)
    private val viewModel = mockk<PlanViewModel>(relaxed = true) {
        every { eventFlow } returns mutableEventFlow
        every { stateFlow } returns mutableStateFlow
    }
    private val intentManager = mockk<IntentManager> {
        every {
            startAuthTab(uri = any(), authTabData = any(), launcher = any())
        } just runs
        every { launchUri(any()) } just runs
    }

    @Before
    fun setUp() {
        lifecycleOwner.lifecycle.currentState = Lifecycle.State.RESUMED
        setContent(
            authTabLaunchers = AuthTabLaunchers(
                duo = mockk(),
                sso = mockk(),
                webAuthn = mockk(),
                cookie = mockk(),
                premiumCheckout = premiumCheckoutLauncher,
                stripePortal = stripePortalLauncher,
            ),
            intentManager = intentManager,
        ) {
            CompositionLocalProvider(LocalLifecycleOwner provides lifecycleOwner) {
                PlanScreen(
                    onNavigateBack = { onNavigateBackCalled = true },
                    onNavigateToUpgradedToPremium = { onNavigateToUpgradedToPremiumCalled = true },
                    onNavigateToVault = { onNavigateToVaultCalled = true },
                    viewModel = viewModel,
                )
            }
        }
    }

    // region Events

    @Test
    fun `NavigateBack event should call onNavigateBack`() {
        mutableEventFlow.tryEmit(PlanEvent.NavigateBack)
        assertTrue(onNavigateBackCalled)
    }

    @Test
    fun `NavigateBack event while the screen is paused should call onNavigateBack on resume`() {
        lifecycleOwner.lifecycle.currentState = Lifecycle.State.STARTED
        mutableEventFlow.tryEmit(PlanEvent.NavigateBack)
        composeTestRule.waitForIdle()
        assertFalse(onNavigateBackCalled)

        lifecycleOwner.lifecycle.currentState = Lifecycle.State.RESUMED
        composeTestRule.waitForIdle()
        assertTrue(onNavigateBackCalled)
    }

    @Test
    fun `NavigateToUpgradedToPremium event should call onNavigateToUpgradedToPremium`() {
        mutableEventFlow.tryEmit(PlanEvent.NavigateToUpgradedToPremium)
        assertTrue(onNavigateToUpgradedToPremiumCalled)
    }

    @Test
    fun `NavigateToVault event should call onNavigateToVault`() {
        mutableEventFlow.tryEmit(PlanEvent.NavigateToVault)
        assertTrue(onNavigateToVaultCalled)
    }

    @Test
    fun `LaunchBrowser event should call startAuthTab`() {
        val url = "https://checkout.stripe.com/session123"
        val authTabData = AuthTabData.CustomScheme(
            callbackUrl = PREMIUM_CHECKOUT_CALLBACK_URL,
        )
        mutableEventFlow.tryEmit(
            PlanEvent.LaunchBrowser(
                url = url,
                authTabData = authTabData,
            ),
        )
        verify {
            intentManager.startAuthTab(
                uri = url.toUri(),
                authTabData = authTabData,
                launcher = premiumCheckoutLauncher,
            )
        }
    }

    @Test
    fun `LaunchBrowser event while the screen is paused should call startAuthTab on resume`() {
        val url = "https://checkout.stripe.com/session123"
        val authTabData = AuthTabData.CustomScheme(
            callbackUrl = PREMIUM_CHECKOUT_CALLBACK_URL,
        )
        lifecycleOwner.lifecycle.currentState = Lifecycle.State.STARTED
        mutableEventFlow.tryEmit(
            PlanEvent.LaunchBrowser(
                url = url,
                authTabData = authTabData,
            ),
        )
        composeTestRule.waitForIdle()
        verify(exactly = 0) {
            intentManager.startAuthTab(uri = any(), authTabData = any(), launcher = any())
        }

        lifecycleOwner.lifecycle.currentState = Lifecycle.State.RESUMED
        composeTestRule.waitForIdle()
        verify(exactly = 1) {
            intentManager.startAuthTab(
                uri = url.toUri(),
                authTabData = authTabData,
                launcher = premiumCheckoutLauncher,
            )
        }
    }

    // endregion Events

    // region Free content tests

    @Test
    fun `close button click should send BackClick action for Modal mode`() {
        composeTestRule
            .onNodeWithContentDescription("Close")
            .performClick()
        verify { viewModel.trySendAction(PlanAction.BackClick) }
    }

    @Test
    fun `back button click should send BackClick action for Standard mode`() {
        mutableStateFlow.update {
            it.copy(planMode = PlanMode.Standard)
        }
        composeTestRule
            .onNodeWithContentDescription("Back")
            .performClick()
        verify { viewModel.trySendAction(PlanAction.BackClick) }
    }

    @Test
    fun `upgrade now button click should send UpgradeNowClick action`() {
        composeTestRule
            .onNodeWithTag("UpgradeNowButton")
            .performScrollTo()
            .performClick()
        verify {
            viewModel.trySendAction(PlanAction.UpgradeNowClick)
        }
    }

    @Test
    fun `price and subtitle should render from state`() {
        composeTestRule
            .onNodeWithText("\$1.65")
            .performScrollTo()
            .assertExists()
        composeTestRule
            .onNodeWithText("/ month · Cancel anytime")
            .performScrollTo()
            .assertExists()
        composeTestRule
            .onNodeWithText("You’ll complete the purchase with Stripe secure checkout.")
            .performScrollTo()
            .assertExists()
    }

    @Test
    fun `feature list items should render`() {
        composeTestRule
            .onNodeWithText("Breeze through 2FA with built-in codes")
            .assertExists()
        composeTestRule
            .onNodeWithText("Run reports to find risky passwords")
            .assertExists()
        composeTestRule
            .onNodeWithText("Keep documents safe and encrypted")
            .assertExists()
        composeTestRule
            .onNodeWithText("Add a trusted emergency contact")
            .assertExists()
        composeTestRule
            .onNodeWithText("Identify unsecure websites")
            .assertExists()
        composeTestRule
            .onNodeWithText("Flag accounts with inactive 2FA")
            .assertExists()
        composeTestRule
            .onNodeWithText("Share files securely with anyone using Send")
            .assertExists()
        composeTestRule
            .onNodeWithText("Receive 24/7 priority support")
            .assertExists()
    }

    @Test
    fun `stripe footer should render`() {
        composeTestRule
            .onNodeWithTag("StripeFooterText")
            .assertExists()
    }

    @Test
    fun `loading dialog should render when dialogState is Loading`() {
        composeTestRule
            .onAllNodesWithText("Opening checkout\u2026")
            .filterToOne(hasAnyAncestor(isDialog()))
            .assertDoesNotExist()

        mutableStateFlow.update {
            it.copy(
                dialogState = PlanState.DialogState.Loading(
                    message = BitwardenString.opening_checkout.asText(),
                ),
            )
        }

        composeTestRule
            .onAllNodesWithText("Opening checkout\u2026")
            .filterToOne(hasAnyAncestor(isDialog()))
            .assertExists()
    }

    @Test
    fun `error dialog should render when dialogState is Error`() {
        composeTestRule
            .onAllNodesWithText("Secure checkout didn\u2019t load")
            .filterToOne(hasAnyAncestor(isDialog()))
            .assertDoesNotExist()

        mutableStateFlow.update {
            it.copy(
                dialogState = PlanState.DialogState.CheckoutError,
            )
        }

        composeTestRule
            .onAllNodesWithText("Secure checkout didn\u2019t load")
            .filterToOne(hasAnyAncestor(isDialog()))
            .assertExists()
    }

    @Test
    fun `error dialog try again click should send RetryClick action`() {
        mutableStateFlow.update {
            it.copy(
                dialogState = PlanState.DialogState.CheckoutError,
            )
        }
        composeTestRule
            .onAllNodesWithText("Try again")
            .filterToOne(hasAnyAncestor(isDialog()))
            .performClick()
        verify { viewModel.trySendAction(PlanAction.RetryClick) }
    }

    @Test
    fun `error dialog close click should send DismissError action`() {
        mutableStateFlow.update {
            it.copy(
                dialogState = PlanState.DialogState.CheckoutError,
            )
        }
        composeTestRule
            .onAllNodesWithText("Close")
            .filterToOne(hasAnyAncestor(isDialog()))
            .performClick()
        verify {
            viewModel.trySendAction(PlanAction.DismissError)
        }
    }

    @Test
    fun `waiting for payment dialog should render when dialogState is WaitingForPayment`() {
        composeTestRule
            .onAllNodesWithText("Payment not received yet")
            .filterToOne(hasAnyAncestor(isDialog()))
            .assertDoesNotExist()

        mutableStateFlow.update {
            it.copy(
                dialogState =
                    PlanState.DialogState.WaitingForPayment,
            )
        }

        composeTestRule
            .onAllNodesWithText("Payment not received yet")
            .filterToOne(hasAnyAncestor(isDialog()))
            .assertExists()
    }

    @Test
    fun `waiting for payment dialog go back click should send GoBackClick action`() {
        mutableStateFlow.update {
            it.copy(
                dialogState =
                    PlanState.DialogState.WaitingForPayment,
            )
        }
        composeTestRule
            .onAllNodesWithText("Go back")
            .filterToOne(hasAnyAncestor(isDialog()))
            .performClick()
        verify {
            viewModel.trySendAction(PlanAction.GoBackClick)
        }
    }

    @Test
    fun `waiting for payment dialog close click should send CancelWaiting action`() {
        mutableStateFlow.update {
            it.copy(
                dialogState =
                    PlanState.DialogState.WaitingForPayment,
            )
        }
        composeTestRule
            .onAllNodesWithText("Close")
            .filterToOne(hasAnyAncestor(isDialog()))
            .performClick()
        verify {
            viewModel.trySendAction(PlanAction.CancelWaiting)
        }
    }

    // endregion Free content tests

    // region PendingUpgrade dialog tests

    @Test
    fun `pending upgrade dialog should render when dialogState is PendingUpgrade`() {
        composeTestRule
            .onAllNodesWithText("Upgrade pending")
            .filterToOne(hasAnyAncestor(isDialog()))
            .assertDoesNotExist()

        mutableStateFlow.update {
            it.copy(
                dialogState = PlanState.DialogState.PendingUpgrade,
            )
        }

        composeTestRule
            .onAllNodesWithText("Upgrade pending")
            .filterToOne(hasAnyAncestor(isDialog()))
            .assertExists()
    }

    @Test
    fun `pending upgrade dialog should display sync now button`() {
        mutableStateFlow.update {
            it.copy(
                dialogState = PlanState.DialogState.PendingUpgrade,
            )
        }
        composeTestRule
            .onAllNodesWithText("Sync now")
            .filterToOne(hasAnyAncestor(isDialog()))
            .assertExists()
    }

    @Test
    fun `pending upgrade dialog should display continue button`() {
        mutableStateFlow.update {
            it.copy(
                dialogState = PlanState.DialogState.PendingUpgrade,
            )
        }
        composeTestRule
            .onAllNodesWithText("Continue")
            .filterToOne(hasAnyAncestor(isDialog()))
            .assertExists()
    }

    @Test
    fun `pending upgrade dialog sync now click should send SyncClick action`() {
        mutableStateFlow.update {
            it.copy(
                dialogState = PlanState.DialogState.PendingUpgrade,
            )
        }
        composeTestRule
            .onAllNodesWithText("Sync now")
            .filterToOne(hasAnyAncestor(isDialog()))
            .performClick()
        verify { viewModel.trySendAction(PlanAction.SyncClick) }
    }

    @Test
    fun `pending upgrade dialog continue click should send ContinueClick action`() {
        mutableStateFlow.update {
            it.copy(
                dialogState = PlanState.DialogState.PendingUpgrade,
            )
        }
        composeTestRule
            .onAllNodesWithText("Continue")
            .filterToOne(hasAnyAncestor(isDialog()))
            .performClick()
        verify { viewModel.trySendAction(PlanAction.ContinueClick) }
    }

    // endregion PendingUpgrade dialog tests

    // region Loading and Error content

    @Test
    fun `loading content should render message when viewState is Loading`() {
        mutableStateFlow.update {
            it.copy(
                viewState = PlanState.ViewState.Loading(
                    message = BitwardenString.loading_subscription.asText(),
                ),
            )
        }
        composeTestRule
            .onNodeWithText("Loading subscription…")
            .assertIsDisplayed()
    }

    @Test
    fun `error content should render message and try again button when viewState is Error`() {
        composeTestRule
            .onNodeWithText("Pricing unavailable")
            .assertDoesNotExist()

        mutableStateFlow.update {
            it.copy(
                viewState = PlanState.ViewState.Error(
                    message = BitwardenString.pricing_unavailable.asText(),
                    type = PlanState.ViewState.Error.Type.PRICING_UNAVAILABLE,
                ),
            )
        }

        composeTestRule
            .onNodeWithText("Pricing unavailable")
            .assertIsDisplayed()
        composeTestRule
            .onNodeWithText("Try again")
            .assertIsDisplayed()
    }

    @Test
    fun `error content try again click for PRICING_UNAVAILABLE should send RetryPricingClick`() {
        mutableStateFlow.update {
            it.copy(
                viewState = PlanState.ViewState.Error(
                    message = BitwardenString.pricing_unavailable.asText(),
                    type = PlanState.ViewState.Error.Type.PRICING_UNAVAILABLE,
                ),
            )
        }
        composeTestRule
            .onNodeWithText("Try again")
            .performClick()
        verify { viewModel.trySendAction(PlanAction.RetryPricingClick) }
    }

    @Test
    fun `error content should render subscription message when type is SUBSCRIPTION`() {
        mutableStateFlow.update {
            it.copy(
                viewState = PlanState.ViewState.Error(
                    message = BitwardenString.trouble_loading_subscription.asText(),
                    type = PlanState.ViewState.Error.Type.SUBSCRIPTION,
                ),
            )
        }
        composeTestRule
            .onNodeWithText(
                "We couldn’t load your subscription details. Please try again.",
            )
            .assertIsDisplayed()
    }

    @Test
    fun `error content try again click for SUBSCRIPTION should send RetrySubscriptionClick`() {
        mutableStateFlow.update {
            it.copy(
                viewState = PlanState.ViewState.Error(
                    message = BitwardenString.trouble_loading_subscription.asText(),
                    type = PlanState.ViewState.Error.Type.SUBSCRIPTION,
                ),
            )
        }
        composeTestRule
            .onNodeWithText("Try again")
            .performClick()
        verify { viewModel.trySendAction(PlanAction.RetrySubscriptionClick) }
    }

    // endregion Loading and Error content

    // region Premium content rendering

    @Test
    fun `premium content should render subscription card when viewState is Premium`() {
        mutableStateFlow.update { it.copy(viewState = DEFAULT_PREMIUM_VIEW_STATE) }
        composeTestRule
            .onNodeWithTag("BillingAmountRow")
            .assertExists()
    }

    @Test
    fun `premium plan name should render`() {
        mutableStateFlow.update { it.copy(viewState = DEFAULT_PREMIUM_VIEW_STATE) }
        composeTestRule
            .onAllNodesWithText("Premium")
            .filterToOne(hasAnyAncestor(hasScrollAction()))
            .performScrollTo()
            .assertIsDisplayed()
    }

    @Test
    fun `status badge should render with Active label for ACTIVE status`() {
        mutableStateFlow.update {
            it.copy(
                viewState = DEFAULT_PREMIUM_VIEW_STATE.copy(
                    status = PremiumSubscriptionStatus.ACTIVE,
                ),
            )
        }
        composeTestRule
            .onNodeWithText("Active")
            .assertIsDisplayed()
    }

    @Test
    fun `status badge should render with Canceled label for CANCELED status`() {
        mutableStateFlow.update {
            it.copy(
                viewState = DEFAULT_PREMIUM_VIEW_STATE.copy(
                    status = PremiumSubscriptionStatus.CANCELED,
                ),
            )
        }
        composeTestRule
            .onNodeWithText("Canceled")
            .assertIsDisplayed()
    }

    @Test
    fun `status badge should render with Expired label for EXPIRED status`() {
        mutableStateFlow.update {
            it.copy(
                viewState = DEFAULT_PREMIUM_VIEW_STATE.copy(
                    status = PremiumSubscriptionStatus.EXPIRED,
                ),
            )
        }
        composeTestRule
            .onNodeWithText("Expired")
            .assertIsDisplayed()
    }

    @Test
    fun `status badge should render with Update payment label for UPDATE_PAYMENT status`() {
        mutableStateFlow.update {
            it.copy(
                viewState = DEFAULT_PREMIUM_VIEW_STATE.copy(
                    status = PremiumSubscriptionStatus.UPDATE_PAYMENT,
                ),
            )
        }
        composeTestRule
            .onNodeWithText("Update payment")
            .assertIsDisplayed()
    }

    @Test
    fun `status badge should render with Past due label for PAST_DUE status`() {
        mutableStateFlow.update {
            it.copy(
                viewState = DEFAULT_PREMIUM_VIEW_STATE.copy(
                    status = PremiumSubscriptionStatus.PAST_DUE,
                ),
            )
        }
        composeTestRule
            .onNodeWithText("Past due")
            .assertIsDisplayed()
    }

    @Test
    fun `status badge should render with Paused label for PAUSED status`() {
        mutableStateFlow.update {
            it.copy(
                viewState = DEFAULT_PREMIUM_VIEW_STATE.copy(
                    status = PremiumSubscriptionStatus.PAUSED,
                ),
            )
        }
        composeTestRule
            .onNodeWithText("Paused")
            .assertIsDisplayed()
    }

    @Test
    fun `status badge should render with Pending cancellation label for PENDING_CANCELLATION`() {
        mutableStateFlow.update {
            it.copy(
                viewState = DEFAULT_PREMIUM_VIEW_STATE.copy(
                    status = PremiumSubscriptionStatus.PENDING_CANCELLATION,
                ),
            )
        }
        composeTestRule
            .onNodeWithText("Pending cancellation")
            .assertIsDisplayed()
    }

    @Test
    fun `status badge should not render when status is null`() {
        mutableStateFlow.update {
            it.copy(
                viewState = DEFAULT_PREMIUM_VIEW_STATE.copy(status = null),
            )
        }
        composeTestRule.onNodeWithText("Active").assertDoesNotExist()
        composeTestRule.onNodeWithText("Canceled").assertDoesNotExist()
        composeTestRule.onNodeWithText("Expired").assertDoesNotExist()
        composeTestRule.onNodeWithText("Past due").assertDoesNotExist()
        composeTestRule.onNodeWithText("Paused").assertDoesNotExist()
        composeTestRule.onNodeWithText("Pending cancellation").assertDoesNotExist()
        composeTestRule.onNodeWithText("Update payment").assertDoesNotExist()
    }

    @Test
    fun `description text should render for ACTIVE status`() {
        mutableStateFlow.update { it.copy(viewState = DEFAULT_PREMIUM_VIEW_STATE) }
        composeTestRule
            .onNodeWithText("Your next charge is for $45.55 USD due on April 2, 2026.")
            .assertIsDisplayed()
    }

    @Test
    fun `description text should not render when status is null`() {
        mutableStateFlow.update {
            it.copy(viewState = DEFAULT_PREMIUM_VIEW_STATE.copy(status = null))
        }
        composeTestRule
            .onNodeWithText("Your next charge is for $45.55 USD due on April 2, 2026.")
            .assertDoesNotExist()
    }

    @Test
    fun `ACTIVE description should bold the next charge total and date`() {
        mutableStateFlow.update { it.copy(viewState = DEFAULT_PREMIUM_VIEW_STATE) }
        val node = composeTestRule
            .onNodeWithText("Your next charge is for $45.55 USD due on April 2, 2026.")
        node.assertTextRangeHasBoldSpan(boldSubstring = "$45.55")
        node.assertTextRangeHasBoldSpan(boldSubstring = "April 2, 2026")
    }

    @Test
    fun `CANCELED description should bold the canceled date`() {
        mutableStateFlow.update {
            it.copy(
                viewState = DEFAULT_PREMIUM_VIEW_STATE.copy(
                    status = PremiumSubscriptionStatus.CANCELED,
                    canceledDateText = "April 21, 2026",
                ),
            )
        }
        composeTestRule
            .onNodeWithText(
                "Your subscription was canceled on April 21, 2026. " +
                    "Resubscribe to continue using Premium features.",
            )
            .assertTextRangeHasBoldSpan(boldSubstring = "April 21, 2026")
    }

    @Test
    fun `CANCELED description falls back to suspension date when canceled date is null`() {
        mutableStateFlow.update {
            it.copy(
                viewState = DEFAULT_PREMIUM_VIEW_STATE.copy(
                    status = PremiumSubscriptionStatus.CANCELED,
                    canceledDateText = null,
                    suspensionDateText = "May 15, 2026",
                ),
            )
        }
        composeTestRule
            .onNodeWithText(
                "Your subscription was canceled on May 15, 2026. " +
                    "Resubscribe to continue using Premium features.",
            )
            .assertTextRangeHasBoldSpan(boldSubstring = "May 15, 2026")
    }

    @Test
    fun `UPDATE_PAYMENT description should bold the suspension date`() {
        mutableStateFlow.update {
            it.copy(
                viewState = DEFAULT_PREMIUM_VIEW_STATE.copy(
                    status = PremiumSubscriptionStatus.UPDATE_PAYMENT,
                    suspensionDateText = "April 21, 2026",
                ),
            )
        }
        composeTestRule
            .onNodeWithText(
                "We couldn’t process your payment. Update your payment method before " +
                    "your subscription ends on April 21, 2026.",
            )
            .assertTextRangeHasBoldSpan(boldSubstring = "April 21, 2026")
    }

    @Test
    fun `PAST_DUE description should bold the suspension date`() {
        mutableStateFlow.update {
            it.copy(
                viewState = DEFAULT_PREMIUM_VIEW_STATE.copy(
                    status = PremiumSubscriptionStatus.PAST_DUE,
                    suspensionDateText = "April 21, 2026",
                    gracePeriodDays = 7,
                ),
            )
        }
        composeTestRule
            .onNodeWithText(
                "You have a grace period of 7 days from your subscription expiration date. " +
                    "Please resolve the past due invoices by April 21, 2026.",
            )
            .assertTextRangeHasBoldSpan(boldSubstring = "April 21, 2026")
    }

    @Test
    fun `PAUSED description should render plain text`() {
        mutableStateFlow.update {
            it.copy(
                viewState = DEFAULT_PREMIUM_VIEW_STATE.copy(
                    status = PremiumSubscriptionStatus.PAUSED,
                ),
            )
        }
        composeTestRule
            .onNodeWithText(
                "Your subscription is paused. Resume to continue using premium features.",
            )
            .assertIsDisplayed()
    }

    @Test
    fun `PENDING_CANCELLATION description should bold the cancel-at date`() {
        mutableStateFlow.update {
            it.copy(
                viewState = DEFAULT_PREMIUM_VIEW_STATE.copy(
                    status = PremiumSubscriptionStatus.PENDING_CANCELLATION,
                    cancelAtDateText = "May 1, 2026",
                ),
            )
        }
        composeTestRule
            .onNodeWithText(
                "Your subscription is scheduled to cancel on May 1, 2026. " +
                    "You can reinstate it anytime before then.",
            )
            .assertTextRangeHasBoldSpan(boldSubstring = "May 1, 2026")
    }

    @Test
    fun `EXPIRED description should bold the suspension date`() {
        mutableStateFlow.update {
            it.copy(
                viewState = DEFAULT_PREMIUM_VIEW_STATE.copy(
                    status = PremiumSubscriptionStatus.EXPIRED,
                    suspensionDateText = "April 21, 2026",
                ),
            )
        }
        composeTestRule
            .onNodeWithText(
                "Your subscription expired on April 21, 2026. " +
                    "Resubscribe to continue using Premium features.",
            )
            .assertTextRangeHasBoldSpan(boldSubstring = "April 21, 2026")
    }

    // endregion Premium content rendering

    // region Line items

    @Test
    fun `billing amount row should display billingAmountText value`() {
        mutableStateFlow.update { it.copy(viewState = DEFAULT_PREMIUM_VIEW_STATE) }
        composeTestRule
            .onNodeWithTag("BillingAmountRow")
            .assertExists()
        composeTestRule
            .onNodeWithText("$19.80 / year")
            .assertIsDisplayed()
    }

    @Test
    fun `storage cost row should display storageCostText value when populated`() {
        mutableStateFlow.update { it.copy(viewState = DEFAULT_PREMIUM_VIEW_STATE) }
        composeTestRule
            .onNodeWithTag("StorageCostRow")
            .assertExists()
        composeTestRule
            .onNodeWithText("$24.00")
            .assertIsDisplayed()
    }

    @Test
    fun `storage cost row should not render when storageCostText is null`() {
        mutableStateFlow.update {
            it.copy(viewState = DEFAULT_PREMIUM_VIEW_STATE.copy(storageCostText = null))
        }
        composeTestRule
            .onNodeWithTag("StorageCostRow")
            .assertDoesNotExist()
    }

    @Test
    fun `discount row should display discountAmountText value when populated`() {
        mutableStateFlow.update { it.copy(viewState = DEFAULT_PREMIUM_VIEW_STATE) }
        composeTestRule
            .onNodeWithTag("DiscountRow")
            .assertExists()
        composeTestRule
            .onNodeWithText("-$2.10")
            .assertIsDisplayed()
    }

    @Test
    fun `discount row should not render when discountAmountText is null`() {
        mutableStateFlow.update {
            it.copy(viewState = DEFAULT_PREMIUM_VIEW_STATE.copy(discountAmountText = null))
        }
        composeTestRule
            .onNodeWithTag("DiscountRow")
            .assertDoesNotExist()
    }

    @Test
    fun `estimated tax row should always display estimatedTaxText value`() {
        mutableStateFlow.update { it.copy(viewState = DEFAULT_PREMIUM_VIEW_STATE) }
        composeTestRule
            .onNodeWithTag("EstimatedTaxRow")
            .assertExists()
        composeTestRule
            .onNodeWithText("$3.85")
            .assertIsDisplayed()
    }

    @Test
    fun `estimated tax row should display dollar zero zero when amount is zero`() {
        mutableStateFlow.update {
            it.copy(viewState = DEFAULT_PREMIUM_VIEW_STATE.copy(estimatedTaxText = "$0.00"))
        }
        composeTestRule
            .onNodeWithTag("EstimatedTaxRow")
            .assertExists()
        composeTestRule
            .onNodeWithText("$0.00")
            .assertIsDisplayed()
    }

    @Test
    fun `total row should always display totalText value with cadence suffix`() {
        mutableStateFlow.update { it.copy(viewState = DEFAULT_PREMIUM_VIEW_STATE) }
        composeTestRule
            .onNodeWithTag("TotalRow")
            .assertExists()
        composeTestRule
            .onNodeWithText("$45.55 / year")
            .assertIsDisplayed()
    }

    @Test
    fun `total row should display monthly cadence suffix when cadence is monthly`() {
        mutableStateFlow.update {
            it.copy(
                viewState = DEFAULT_PREMIUM_VIEW_STATE.copy(
                    totalText = BitwardenString.billing_rate_per_month.asText("$0.00"),
                ),
            )
        }
        composeTestRule
            .onNodeWithTag("TotalRow")
            .assertExists()
        composeTestRule
            .onNodeWithText("$0.00 / month")
            .assertIsDisplayed()
    }

    @Test
    fun `discount and storage rows should both hide when both texts are null`() {
        mutableStateFlow.update {
            it.copy(
                viewState = DEFAULT_PREMIUM_VIEW_STATE.copy(
                    storageCostText = null,
                    discountAmountText = null,
                ),
            )
        }
        composeTestRule
            .onNodeWithTag("StorageCostRow")
            .assertDoesNotExist()
        composeTestRule
            .onNodeWithTag("DiscountRow")
            .assertDoesNotExist()
        // Billing, Tax, and Total are always rendered.
        composeTestRule.onNodeWithTag("BillingAmountRow").assertExists()
        composeTestRule.onNodeWithTag("EstimatedTaxRow").assertExists()
        composeTestRule.onNodeWithTag("TotalRow").assertExists()
    }

    // endregion Line items

    // region Terminal-state feature list

    @Test
    fun `CANCELED status should render feature list instead of line items`() {
        mutableStateFlow.update {
            it.copy(
                viewState = DEFAULT_PREMIUM_VIEW_STATE.copy(
                    status = PremiumSubscriptionStatus.CANCELED,
                ),
            )
        }
        composeTestRule.onNodeWithText("Built-in authenticator").assertIsDisplayed()
        composeTestRule.onNodeWithText("Emergency access").assertIsDisplayed()
        composeTestRule.onNodeWithText("Secure file storage").assertIsDisplayed()
        composeTestRule.onNodeWithText("Breach monitoring").assertIsDisplayed()
        composeTestRule.onNodeWithTag("BillingAmountRow").assertDoesNotExist()
        composeTestRule.onNodeWithTag("StorageCostRow").assertDoesNotExist()
        composeTestRule.onNodeWithTag("DiscountRow").assertDoesNotExist()
        composeTestRule.onNodeWithTag("EstimatedTaxRow").assertDoesNotExist()
        composeTestRule.onNodeWithTag("TotalRow").assertDoesNotExist()
    }

    @Test
    fun `EXPIRED status should render feature list instead of line items`() {
        mutableStateFlow.update {
            it.copy(
                viewState = DEFAULT_PREMIUM_VIEW_STATE.copy(
                    status = PremiumSubscriptionStatus.EXPIRED,
                ),
            )
        }
        composeTestRule.onNodeWithText("Built-in authenticator").assertIsDisplayed()
        composeTestRule.onNodeWithText("Emergency access").assertIsDisplayed()
        composeTestRule.onNodeWithText("Secure file storage").assertIsDisplayed()
        composeTestRule.onNodeWithText("Breach monitoring").assertIsDisplayed()
        composeTestRule.onNodeWithTag("BillingAmountRow").assertDoesNotExist()
        composeTestRule.onNodeWithTag("StorageCostRow").assertDoesNotExist()
        composeTestRule.onNodeWithTag("DiscountRow").assertDoesNotExist()
        composeTestRule.onNodeWithTag("EstimatedTaxRow").assertDoesNotExist()
        composeTestRule.onNodeWithTag("TotalRow").assertDoesNotExist()
    }

    @Test
    fun `UPDATE_PAYMENT status should keep line items and not render feature list`() {
        mutableStateFlow.update {
            it.copy(
                viewState = DEFAULT_PREMIUM_VIEW_STATE.copy(
                    status = PremiumSubscriptionStatus.UPDATE_PAYMENT,
                ),
            )
        }
        composeTestRule.onNodeWithTag("BillingAmountRow").assertExists()
        composeTestRule.onNodeWithTag("EstimatedTaxRow").assertExists()
        composeTestRule.onNodeWithTag("TotalRow").assertExists()
        composeTestRule.onNodeWithText("Built-in authenticator").assertDoesNotExist()
        composeTestRule.onNodeWithText("Breach monitoring").assertDoesNotExist()
    }

    // endregion Terminal-state feature list

    // region Action buttons

    @Test
    fun `manage plan button click should show continue to web app confirmation dialog`() {
        mutableStateFlow.update { it.copy(viewState = DEFAULT_PREMIUM_VIEW_STATE) }
        composeTestRule
            .onAllNodesWithText("Continue to web app?")
            .filterToOne(hasAnyAncestor(isDialog()))
            .assertDoesNotExist()

        composeTestRule
            .onNodeWithTag("ManagePlanButton")
            .performScrollTo()
            .performClick()

        composeTestRule
            .onAllNodesWithText("Continue to web app?")
            .filterToOne(hasAnyAncestor(isDialog()))
            .assertExists()
        composeTestRule
            .onAllNodesWithText(
                "Manage your subscription plan in the Bitwarden web app.",
            )
            .filterToOne(hasAnyAncestor(isDialog()))
            .assertExists()
        verify(exactly = 0) { viewModel.trySendAction(PlanAction.ManagePlanClick) }
    }

    @Test
    fun `manage plan dialog continue click should send ManagePlanClick action and dismiss`() {
        mutableStateFlow.update { it.copy(viewState = DEFAULT_PREMIUM_VIEW_STATE) }
        composeTestRule
            .onNodeWithTag("ManagePlanButton")
            .performScrollTo()
            .performClick()

        composeTestRule
            .onAllNodesWithText("Continue")
            .filterToOne(hasAnyAncestor(isDialog()))
            .performClick()

        verify { viewModel.trySendAction(PlanAction.ManagePlanClick) }
        composeTestRule
            .onAllNodesWithText("Continue to web app?")
            .filterToOne(hasAnyAncestor(isDialog()))
            .assertDoesNotExist()
    }

    @Test
    fun `manage plan dialog cancel click should dismiss without sending action`() {
        mutableStateFlow.update { it.copy(viewState = DEFAULT_PREMIUM_VIEW_STATE) }
        composeTestRule
            .onNodeWithTag("ManagePlanButton")
            .performScrollTo()
            .performClick()

        composeTestRule
            .onAllNodesWithText("Cancel")
            .filterToOne(hasAnyAncestor(isDialog()))
            .performClick()

        verify(exactly = 0) { viewModel.trySendAction(PlanAction.ManagePlanClick) }
        composeTestRule
            .onAllNodesWithText("Continue to web app?")
            .filterToOne(hasAnyAncestor(isDialog()))
            .assertDoesNotExist()
    }

    @Test
    fun `manage plan button should announce external-link affordance`() {
        mutableStateFlow.update { it.copy(viewState = DEFAULT_PREMIUM_VIEW_STATE) }
        composeTestRule
            .onNodeWithContentDescription(label = "Manage plan, External link")
            .performScrollTo()
            .assertIsDisplayed()
    }

    @Test
    fun `cancel premium button should render when showCancelButton is true`() {
        mutableStateFlow.update {
            it.copy(
                viewState = DEFAULT_PREMIUM_VIEW_STATE.copy(showCancelButton = true),
            )
        }
        composeTestRule
            .onNodeWithTag("CancelPremiumButton")
            .assertExists()
    }

    @Test
    fun `cancel premium button should announce external-link affordance`() {
        mutableStateFlow.update {
            it.copy(
                viewState = DEFAULT_PREMIUM_VIEW_STATE.copy(showCancelButton = true),
            )
        }
        composeTestRule
            .onNodeWithContentDescription(label = "Cancel Premium, External link")
            .performScrollTo()
            .assertIsDisplayed()
    }

    @Test
    fun `cancel premium button should not render when showCancelButton is false`() {
        mutableStateFlow.update {
            it.copy(
                viewState = DEFAULT_PREMIUM_VIEW_STATE.copy(showCancelButton = false),
            )
        }
        composeTestRule
            .onNodeWithTag("CancelPremiumButton")
            .assertDoesNotExist()
    }

    @Test
    fun `cancel premium button click should send CancelPremiumClick action`() {
        mutableStateFlow.update {
            it.copy(
                viewState = DEFAULT_PREMIUM_VIEW_STATE.copy(showCancelButton = true),
            )
        }
        composeTestRule
            .onNodeWithTag("CancelPremiumButton")
            .performScrollTo()
            .performClick()
        verify { viewModel.trySendAction(PlanAction.CancelPremiumClick) }
    }

    // endregion Action buttons

    // region Premium-flow dialogs

    @Test
    fun `loading portal dialog should render when dialogState is LoadingPortal`() {
        composeTestRule
            .onAllNodesWithText("Loading portal…")
            .filterToOne(hasAnyAncestor(isDialog()))
            .assertDoesNotExist()

        mutableStateFlow.update {
            it.copy(
                viewState = DEFAULT_PREMIUM_VIEW_STATE,
                dialogState = PlanState.DialogState.LoadingPortal,
            )
        }

        composeTestRule
            .onAllNodesWithText("Loading portal…")
            .filterToOne(hasAnyAncestor(isDialog()))
            .assertExists()
    }

    @Test
    fun `portal error dialog should render when dialogState is PortalError`() {
        composeTestRule
            .onAllNodesWithText("Something went wrong")
            .filterToOne(hasAnyAncestor(isDialog()))
            .assertDoesNotExist()

        mutableStateFlow.update {
            it.copy(
                viewState = DEFAULT_PREMIUM_VIEW_STATE,
                dialogState = PlanState.DialogState.PortalError,
            )
        }

        composeTestRule
            .onAllNodesWithText("Something went wrong")
            .filterToOne(hasAnyAncestor(isDialog()))
            .assertExists()
        composeTestRule
            .onAllNodesWithText(
                "We had trouble loading the management portal, so try again.",
            )
            .filterToOne(hasAnyAncestor(isDialog()))
            .assertExists()
        composeTestRule
            .onAllNodesWithText("Try again")
            .filterToOne(hasAnyAncestor(isDialog()))
            .assertExists()
        composeTestRule
            .onAllNodesWithText("Close")
            .filterToOne(hasAnyAncestor(isDialog()))
            .assertExists()
    }

    @Test
    fun `portal error dialog dismiss click should send DismissPortalError action`() {
        mutableStateFlow.update {
            it.copy(
                viewState = DEFAULT_PREMIUM_VIEW_STATE,
                dialogState = PlanState.DialogState.PortalError,
            )
        }
        composeTestRule
            .onAllNodesWithText("Close")
            .filterToOne(hasAnyAncestor(isDialog()))
            .performClick()
        verify { viewModel.trySendAction(PlanAction.DismissPortalError) }
    }

    @Test
    fun `portal error dialog try again click should send RetryPortalClick action`() {
        mutableStateFlow.update {
            it.copy(
                viewState = DEFAULT_PREMIUM_VIEW_STATE,
                dialogState = PlanState.DialogState.PortalError,
            )
        }
        composeTestRule
            .onAllNodesWithText("Try again")
            .filterToOne(hasAnyAncestor(isDialog()))
            .performClick()
        verify { viewModel.trySendAction(PlanAction.RetryPortalClick) }
    }

    @Test
    fun `cancel confirmation dialog should render when dialogState is CancelConfirmation`() {
        composeTestRule
            .onAllNodesWithText("Cancel Premium")
            .filterToOne(hasAnyAncestor(isDialog()))
            .assertDoesNotExist()

        mutableStateFlow.update {
            it.copy(
                viewState = DEFAULT_PREMIUM_VIEW_STATE,
                dialogState = PlanState.DialogState.CancelConfirmation(
                    nextRenewalDate = "April 2, 2026",
                ),
            )
        }

        composeTestRule
            .onAllNodesWithText("Continue to Stripe?")
            .filterToOne(hasAnyAncestor(isDialog()))
            .assertExists()
        composeTestRule
            .onAllNodesWithText(
                "You’ll be taken to Stripe to manage your subscription cancellation.",
            )
            .filterToOne(hasAnyAncestor(isDialog()))
            .assertExists()
    }

    @Test
    fun `cancel confirmation dialog confirm click should send ConfirmCancelClick action`() {
        mutableStateFlow.update {
            it.copy(
                viewState = DEFAULT_PREMIUM_VIEW_STATE,
                dialogState = PlanState.DialogState.CancelConfirmation(
                    nextRenewalDate = "April 2, 2026",
                ),
            )
        }
        composeTestRule
            .onAllNodesWithText("Continue")
            .filterToOne(hasAnyAncestor(isDialog()))
            .performClick()
        verify { viewModel.trySendAction(PlanAction.ConfirmCancelClick) }
    }

    @Test
    fun `cancel confirmation dialog dismiss click should send DismissCancelConfirmation action`() {
        mutableStateFlow.update {
            it.copy(
                viewState = DEFAULT_PREMIUM_VIEW_STATE,
                dialogState = PlanState.DialogState.CancelConfirmation(
                    nextRenewalDate = "April 2, 2026",
                ),
            )
        }
        composeTestRule
            .onAllNodesWithText("Cancel")
            .filterToOne(hasAnyAncestor(isDialog()))
            .performClick()
        verify { viewModel.trySendAction(PlanAction.DismissCancelConfirmation) }
    }

    // endregion Premium-flow dialogs

    // region Self-hosted free flow

    @Test
    fun `manage subscription info callout should render when self-hosted free`() {
        mutableStateFlow.update {
            it.copy(viewState = PlanState.ViewState.Content.Free.SelfHosted)
        }
        composeTestRule
            .onNodeWithText(
                "To manage your Premium subscription, " +
                    "you’ll need to login to your web vault on a computer.",
            )
            .assertIsDisplayed()
        composeTestRule
            .onNodeWithTag("SelfHostedManageOnWebVaultCallout")
            .assertIsDisplayed()
    }

    @Test
    fun `premium features header should render when self-hosted free`() {
        mutableStateFlow.update {
            it.copy(viewState = PlanState.ViewState.Content.Free.SelfHosted)
        }
        composeTestRule
            .onNodeWithText("Unlock more advanced features with a Premium plan.")
            .assertIsDisplayed()
    }

    @Test
    fun `premium feature list items should render when self-hosted free`() {
        mutableStateFlow.update {
            it.copy(viewState = PlanState.ViewState.Content.Free.SelfHosted)
        }
        composeTestRule
            .onNodeWithText("Built-in authenticator")
            .assertIsDisplayed()
        composeTestRule
            .onNodeWithText("Emergency access")
            .assertIsDisplayed()
        composeTestRule
            .onNodeWithText("Secure file storage")
            .assertIsDisplayed()
        composeTestRule
            .onNodeWithText("Breach monitoring")
            .assertIsDisplayed()
    }

    // endregion Self-hosted free flow

    // region LaunchPortal event

    @Test
    fun `LaunchPortal event should call startAuthTab with stripePortal launcher`() {
        val url = "https://portal"
        mutableEventFlow.tryEmit(PlanEvent.LaunchPortal(url = url))
        verify {
            intentManager.startAuthTab(
                uri = url.toUri(),
                authTabData = AuthTabData.CustomScheme(
                    callbackUrl = PREMIUM_CHECKOUT_CALLBACK_URL,
                ),
                launcher = stripePortalLauncher,
            )
        }
    }

    // endregion LaunchPortal event

    // region LaunchUri event

    @Test
    fun `LaunchUri event should call intentManager launchUri`() {
        val url = "https://vault.bitwarden.com/#/settings/subscription/premium"
        mutableEventFlow.tryEmit(PlanEvent.LaunchUri(url = url))
        verify { intentManager.launchUri(url.toUri()) }
    }

    // endregion LaunchUri event

    @Test
    fun `US trial details should show the badge, end date, rows and both buttons`() {
        mutableStateFlow.value = US_TRIAL_STATE

        composeTestRule.onNodeWithText("Plan").assertIsDisplayed()
        composeTestRule.onNodeWithText("Premium").assertIsDisplayed()
        composeTestRule.onNodeWithText("30 days").assertIsDisplayed()
        composeTestRule
            .onNodeWithText(
                "Your free trial ends on January 2, 2027. Then you’ll switch to the Free plan.",
            )
            .assertIsDisplayed()
        composeTestRule.onNodeWithText("Trial started").assertIsDisplayed()
        composeTestRule.onNodeWithText("December 3, 2026").assertIsDisplayed()
        composeTestRule.onNodeWithText("Premium price").assertIsDisplayed()
        composeTestRule.onNodeWithText("$19.80 / year").assertIsDisplayed()
        composeTestRule.onNodeWithText("After the trial").assertIsDisplayed()
        composeTestRule.onNodeWithText("Free plan").assertIsDisplayed()
        composeTestRule
            .onNodeWithTag("PremiumTrialUpgradeButton")
            .performScrollTo()
            .assertIsDisplayed()
            .assert(hasText("Keep Premium"))
        composeTestRule.onNodeWithText("Upgrade to Premium").assertDoesNotExist()
        composeTestRule
            .onNodeWithText("See what’s included")
            .performScrollTo()
            .assertIsDisplayed()
        // The Free upgrade view is not shown.
        composeTestRule.onNodeWithText("Unlock advanced protection").assertDoesNotExist()
    }

    @Test
    fun `trial details should use the singular for one day left`() {
        mutableStateFlow.value = US_TRIAL_STATE.copy(
            premiumTrial = US_TRIAL_DETAILS.copy(daysRemaining = 1),
        )

        composeTestRule.onNodeWithText("1 day").assertIsDisplayed()
    }

    @Test
    fun `trial details should hide Trial started when the start date is unknown`() {
        mutableStateFlow.value = US_TRIAL_STATE.copy(
            premiumTrial = US_TRIAL_DETAILS.copy(startDateText = null),
        )

        composeTestRule.onNodeWithText("Trial started").assertDoesNotExist()
        composeTestRule.onNodeWithText("After the trial").assertIsDisplayed()
    }

    @Test
    fun `US trial Keep Premium click should send UpgradeNowClick`() {
        mutableStateFlow.value = US_TRIAL_STATE

        composeTestRule
            .onNodeWithTag("PremiumTrialUpgradeButton")
            .performScrollTo()
            .performClick()

        verify { viewModel.trySendAction(PlanAction.UpgradeNowClick) }
    }

    @Test
    fun `US trial Keep Premium should be hidden while an upgrade is pending`() {
        mutableStateFlow.value = US_TRIAL_STATE.copy(
            viewState = US_TRIAL_STATE.viewState.let {
                (it as PlanState.ViewState.Content.Free.Cloud).copy(isPremiumUpgradePending = true)
            },
        )

        composeTestRule.onNodeWithTag("PremiumTrialUpgradeButton").assertDoesNotExist()
        composeTestRule
            .onNodeWithText("See what’s included")
            .performScrollTo()
            .assertIsDisplayed()
    }

    @Test
    fun `US trial Keep Premium should be hidden when in-app upgrade is unavailable`() {
        mutableStateFlow.value = US_TRIAL_STATE.copy(isInAppUpgradeAvailable = false)

        composeTestRule.onNodeWithTag("PremiumTrialUpgradeButton").assertDoesNotExist()
    }

    @Test
    fun `See what's included click should send SeeWhatsIncludedClick`() {
        mutableStateFlow.value = US_TRIAL_STATE

        composeTestRule
            .onNodeWithText("See what’s included")
            .performScrollTo()
            .performClick()

        verify { viewModel.trySendAction(PlanAction.SeeWhatsIncludedClick) }
    }

    @Test
    fun `showing the included features should show the existing Premium upgrade content`() {
        mutableStateFlow.value = US_TRIAL_STATE.copy(isShowingIncludedFeatures = true)

        composeTestRule.onNodeWithText("Premium").assertIsDisplayed()
        composeTestRule.onNodeWithText("Unlock advanced protection").assertIsDisplayed()
        composeTestRule.onNodeWithText("Trial started").assertDoesNotExist()
        composeTestRule
            .onNodeWithTag("UpgradeNowButton")
            .performScrollTo()
            .assertIsDisplayed()

        composeTestRule.onNodeWithContentDescription("Close").performClick()
        verify { viewModel.trySendAction(PlanAction.BackClick) }
    }

    @Test
    fun `Non-US trial details should show the web app copy and no price or buttons`() {
        mutableStateFlow.value = NON_US_TRIAL_STATE

        composeTestRule.onNodeWithText("Premium trial").assertIsDisplayed()
        composeTestRule.onNodeWithText("30 days").assertIsDisplayed()
        composeTestRule
            .onNodeWithText(
                "Your free trial ends on January 2, 2027. Then you’ll switch to the Free plan, " +
                    "and your items stay in your vault.",
            )
            .assertIsDisplayed()
        composeTestRule
            .onNodeWithText(
                "To keep Premium after your trial, upgrade in the Bitwarden web app.",
            )
            .assertIsDisplayed()
        composeTestRule.onNodeWithText("Trial started").assertIsDisplayed()
        composeTestRule.onNodeWithText("After the trial").assertIsDisplayed()
        composeTestRule.onNodeWithText("Premium price").assertDoesNotExist()
        composeTestRule.onNodeWithText("Keep Premium").assertDoesNotExist()
        composeTestRule.onNodeWithText("See what’s included").assertDoesNotExist()
    }

    @Test
    fun `US trial ended details should show the copy, rows and both buttons`() {
        mutableStateFlow.value = US_TRIAL_ENDED_STATE

        composeTestRule.onNodeWithText("Plan").assertIsDisplayed()
        composeTestRule.onNodeWithText("Premium trial has ended").assertIsDisplayed()
        composeTestRule
            .onNodeWithText(
                "You can still upgrade to keep using the Premium features you love, or " +
                    "downgrade to the Bitwarden Free plan.",
            )
            .assertIsDisplayed()
        composeTestRule.onNodeWithText("Trial ended").assertIsDisplayed()
        composeTestRule.onNodeWithText("January 2, 2027").assertIsDisplayed()
        composeTestRule.onNodeWithText("Premium price").assertIsDisplayed()
        composeTestRule.onNodeWithText("$19.80 / year").assertIsDisplayed()
        composeTestRule
            .onNodeWithTag("PremiumTrialEndedUpgradeButton")
            .performScrollTo()
            .assertIsDisplayed()
            .assert(hasText("Upgrade to Premium"))
        composeTestRule
            .onNodeWithText("Downgrade to Free")
            .performScrollTo()
            .assertIsDisplayed()
        composeTestRule.onNodeWithText("Unlock advanced protection").assertDoesNotExist()
    }

    @Test
    fun `US trial ended buttons should send their actions`() {
        mutableStateFlow.value = US_TRIAL_ENDED_STATE

        composeTestRule
            .onNodeWithTag("PremiumTrialEndedUpgradeButton")
            .performScrollTo()
            .performClick()
        verify { viewModel.trySendAction(PlanAction.UpgradeNowClick) }

        composeTestRule
            .onNodeWithText("Downgrade to Free")
            .performScrollTo()
            .performClick()
        verify { viewModel.trySendAction(PlanAction.ContinueWithFreePlanClick) }
    }

    @Test
    fun `US trial ended Upgrade to Premium should be hidden while an upgrade is pending`() {
        mutableStateFlow.value = US_TRIAL_ENDED_STATE.copy(
            viewState = (US_TRIAL_ENDED_STATE.viewState as PlanState.ViewState.Content.Free.Cloud)
                .copy(isPremiumUpgradePending = true),
        )

        composeTestRule.onNodeWithTag("PremiumTrialEndedUpgradeButton").assertDoesNotExist()
        composeTestRule
            .onNodeWithText("Downgrade to Free")
            .performScrollTo()
            .assertIsDisplayed()
    }

    @Test
    fun `Non-US trial ended details should show the web app copy and Continue with Free plan`() {
        mutableStateFlow.value = NON_US_TRIAL_ENDED_STATE

        composeTestRule.onNodeWithText("Premium trial").assertIsDisplayed()
        composeTestRule.onNodeWithText("Premium trial has ended").assertIsDisplayed()
        composeTestRule
            .onNodeWithText(
                "You can upgrade in the Bitwarden web app to keep using the Premium features " +
                    "you love, or continue on the Free plan.",
            )
            .assertIsDisplayed()
        composeTestRule.onNodeWithText("Trial ended").assertIsDisplayed()
        composeTestRule.onNodeWithText("Premium price").assertDoesNotExist()
        composeTestRule.onNodeWithText("Upgrade to Premium").assertDoesNotExist()
        composeTestRule.onNodeWithText("Downgrade to Free").assertDoesNotExist()

        composeTestRule
            .onNodeWithText("Continue with Free plan")
            .performScrollTo()
            .performClick()
        verify { viewModel.trySendAction(PlanAction.ContinueWithFreePlanClick) }
    }

    @Test
    fun `Free user without a trial should see the Free upgrade content as today`() {
        mutableStateFlow.value = DEFAULT_FREE_STATE

        composeTestRule.onNodeWithText("Premium").assertIsDisplayed()
        composeTestRule.onNodeWithText("Unlock advanced protection").assertIsDisplayed()
        composeTestRule.onNodeWithText("Trial started").assertDoesNotExist()
        composeTestRule.onNodeWithText("See what’s included").assertDoesNotExist()
    }
}

private val US_TRIAL_DETAILS = PlanState.PremiumTrialDetails.Active(
    daysRemaining = 30,
    endDateText = "January 2, 2027",
    startDateText = "December 3, 2026",
    premiumPriceText = "$19.80",
)

private val US_TRIAL_STATE = PlanState(
    planMode = PlanMode.Standard,
    viewState = PlanState.ViewState.Content.Free.Cloud(
        rate = "$1.65",
        checkoutUrl = null,
        isAwaitingPremiumStatus = false,
        isPremiumUpgradePending = false,
    ),
    dialogState = null,
    showsPremiumView = false,
    isSelfHosted = false,
    isInAppUpgradeAvailable = true,
    premiumTrial = US_TRIAL_DETAILS,
    isShowingIncludedFeatures = false,
    isCheckoutPending = false,
)

private val NON_US_TRIAL_STATE = US_TRIAL_STATE.copy(
    viewState = PlanState.ViewState.Content.Free.PremiumTrial,
    isInAppUpgradeAvailable = false,
    premiumTrial = US_TRIAL_DETAILS.copy(premiumPriceText = null),
)

private val US_TRIAL_ENDED_STATE = US_TRIAL_STATE.copy(
    premiumTrial = PlanState.PremiumTrialDetails.Ended(
        endDateText = "January 2, 2027",
        premiumPriceText = "$19.80",
    ),
)

private val NON_US_TRIAL_ENDED_STATE = US_TRIAL_ENDED_STATE.copy(
    viewState = PlanState.ViewState.Content.Free.PremiumTrial,
    premiumTrial = PlanState.PremiumTrialDetails.Ended(
        endDateText = "January 2, 2027",
        premiumPriceText = null,
    ),
)

private val DEFAULT_FREE_STATE = PlanState(
    planMode = PlanMode.Modal,
    viewState = PlanState.ViewState.Content.Free.Cloud(
        rate = "$1.65",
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

private val DEFAULT_PREMIUM_VIEW_STATE = PlanState.ViewState.Content.Premium(
    status = PremiumSubscriptionStatus.ACTIVE,
    billingAmountText = BitwardenString.billing_rate_per_year.asText("$19.80"),
    storageCostText = "$24.00",
    discountAmountText = "-$2.10",
    estimatedTaxText = "$3.85",
    totalText = BitwardenString.billing_rate_per_year.asText("$45.55"),
    nextChargeTotalText = "$45.55",
    nextChargeDateText = "April 2, 2026",
    showCancelButton = true,
)

/**
 * Asserts that exactly the [boldSubstring] within this node's rendered text carries a heavy
 * font-weight span style. Fails if the substring cannot be located, if no heavy span aligns with
 * it, or if any heavy span partially overlaps it. Other heavy spans on disjoint ranges are fine.
 */
private fun SemanticsNodeInteraction.assertTextRangeHasBoldSpan(boldSubstring: String) {
    val texts = fetchSemanticsNode().config.getOrNull(SemanticsProperties.Text)
    val match = texts?.firstOrNull { it.text.contains(boldSubstring) }
    requireNotNull(match) {
        "No rendered text contained substring \"$boldSubstring\". Found: $texts"
    }
    val start = match.text.indexOf(boldSubstring)
    val end = start + boldSubstring.length
    val heavySpans = match.spanStyles.filter { range ->
        val weight = range.item.fontWeight
        weight != null && weight.weight >= FontWeight.SemiBold.weight
    }
    val coversExactly = heavySpans.any { it.start == start && it.end == end }
    require(coversExactly) {
        "Expected a heavy-weight span to cover exactly \"$boldSubstring\" " +
            "(indices $start..$end) but spans were: ${match.spanStyles}"
    }
    val partialOverlaps = heavySpans.filter { span ->
        val overlaps = span.start < end && span.end > start
        val matchesExactly = span.start == start && span.end == end
        overlaps && !matchesExactly
    }
    require(partialOverlaps.isEmpty()) {
        "Heavy-weight span(s) partially overlap \"$boldSubstring\" " +
            "(indices $start..$end): $partialOverlaps"
    }
}
