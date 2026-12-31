package com.x8bit.bitwarden.ui.vault.feature.vault

import app.cash.turbine.test
import com.bitwarden.core.data.manager.BuildInfoManager
import com.bitwarden.core.data.manager.model.FlagKey
import com.bitwarden.core.data.repository.model.DataState
import com.bitwarden.core.data.repository.util.bufferedMutableSharedFlow
import com.bitwarden.data.datasource.disk.model.FlightRecorderDataSet
import com.bitwarden.data.repository.model.Environment
import com.bitwarden.data.repository.util.baseIconUrl
import com.bitwarden.network.exception.CookieRedirectException
import com.bitwarden.policies.Policy
import com.bitwarden.policies.PolicyType
import com.bitwarden.ui.platform.base.BaseViewModelTest
import com.bitwarden.ui.platform.components.account.model.AccountSummary
import com.bitwarden.ui.platform.components.snackbar.model.BitwardenSnackbarData
import com.bitwarden.ui.platform.manager.snackbar.SnackbarRelayManager
import com.bitwarden.ui.platform.resource.BitwardenDrawable
import com.bitwarden.ui.platform.resource.BitwardenPlurals
import com.bitwarden.ui.platform.resource.BitwardenString
import com.bitwarden.ui.util.Text
import com.bitwarden.ui.util.asPluralsText
import com.bitwarden.ui.util.asText
import com.bitwarden.vault.CipherListViewType
import com.bitwarden.vault.CipherType
import com.x8bit.bitwarden.data.auth.datasource.disk.model.OnboardingStatus
import com.x8bit.bitwarden.data.auth.repository.AuthRepository
import com.x8bit.bitwarden.data.auth.repository.model.LogoutReason
import com.x8bit.bitwarden.data.auth.repository.model.SwitchAccountResult
import com.x8bit.bitwarden.data.auth.repository.model.UpdateKdfMinimumsResult
import com.x8bit.bitwarden.data.auth.repository.model.UserState
import com.x8bit.bitwarden.data.auth.repository.model.ValidatePasswordResult
import com.x8bit.bitwarden.data.auth.repository.model.createMockOrganization
import com.x8bit.bitwarden.data.autofill.manager.AutofillPromptManager
import com.x8bit.bitwarden.data.autofill.manager.browser.BrowserAutofillDialogManager
import com.x8bit.bitwarden.data.autofill.model.AutofillPromptStatus
import com.x8bit.bitwarden.data.autofill.model.browser.BrowserPackage
import com.x8bit.bitwarden.data.billing.manager.PremiumStateManager
import com.x8bit.bitwarden.data.billing.manager.PremiumTrialManager
import com.x8bit.bitwarden.data.billing.model.PremiumCard
import com.x8bit.bitwarden.data.billing.model.PremiumTrialPrompt
import com.x8bit.bitwarden.data.billing.model.PremiumTrialRowState
import com.x8bit.bitwarden.data.billing.repository.BillingRepository
import com.x8bit.bitwarden.data.billing.repository.model.PremiumPlanPricingResult
import com.x8bit.bitwarden.data.platform.manager.CredentialExchangeRegistryManager
import com.x8bit.bitwarden.data.platform.manager.FeatureFlagManager
import com.x8bit.bitwarden.data.platform.manager.FirstTimeActionManager
import com.x8bit.bitwarden.data.platform.manager.PolicyManager
import com.x8bit.bitwarden.data.platform.manager.ReviewPromptManager
import com.x8bit.bitwarden.data.platform.manager.SpecialCircumstanceManager
import com.x8bit.bitwarden.data.platform.manager.clipboard.BitwardenClipboardManager
import com.x8bit.bitwarden.data.platform.manager.event.OrganizationEventManager
import com.x8bit.bitwarden.data.platform.manager.model.FirstTimeState
import com.x8bit.bitwarden.data.platform.manager.model.OrganizationEvent
import com.x8bit.bitwarden.data.platform.manager.model.RegisterExportResult
import com.x8bit.bitwarden.data.platform.manager.model.SpecialCircumstance
import com.x8bit.bitwarden.data.platform.manager.model.UnregisterExportResult
import com.x8bit.bitwarden.data.platform.manager.network.NetworkConnectionManager
import com.x8bit.bitwarden.data.platform.manager.policy.UserNotificationPolicyManager
import com.x8bit.bitwarden.data.platform.manager.policy.model.UserNotificationPolicyData
import com.x8bit.bitwarden.data.platform.repository.SettingsRepository
import com.x8bit.bitwarden.data.platform.repository.model.VaultSection
import com.x8bit.bitwarden.data.platform.repository.util.FakeEnvironmentRepository
import com.x8bit.bitwarden.data.vault.datasource.sdk.model.createMockBankAccountView
import com.x8bit.bitwarden.data.vault.datasource.sdk.model.createMockCardListView
import com.x8bit.bitwarden.data.vault.datasource.sdk.model.createMockCardView
import com.x8bit.bitwarden.data.vault.datasource.sdk.model.createMockCipherListView
import com.x8bit.bitwarden.data.vault.datasource.sdk.model.createMockCipherView
import com.x8bit.bitwarden.data.vault.datasource.sdk.model.createMockCollectionView
import com.x8bit.bitwarden.data.vault.datasource.sdk.model.createMockDecryptCipherListResult
import com.x8bit.bitwarden.data.vault.datasource.sdk.model.createMockDriversLicenseView
import com.x8bit.bitwarden.data.vault.datasource.sdk.model.createMockFolderView
import com.x8bit.bitwarden.data.vault.datasource.sdk.model.createMockLoginListView
import com.x8bit.bitwarden.data.vault.datasource.sdk.model.createMockLoginView
import com.x8bit.bitwarden.data.vault.datasource.sdk.model.createMockPassportView
import com.x8bit.bitwarden.data.vault.datasource.sdk.model.createMockSdkCipher
import com.x8bit.bitwarden.data.vault.datasource.sdk.model.createMockSdkPolicy
import com.x8bit.bitwarden.data.vault.datasource.sdk.model.createMockSendView
import com.x8bit.bitwarden.data.vault.manager.model.GetCipherResult
import com.x8bit.bitwarden.data.vault.manager.model.SyncVaultDataResult
import com.x8bit.bitwarden.data.vault.repository.VaultRepository
import com.x8bit.bitwarden.data.vault.repository.model.ArchiveCipherResult
import com.x8bit.bitwarden.data.vault.repository.model.GenerateTotpResult
import com.x8bit.bitwarden.data.vault.repository.model.UnarchiveCipherResult
import com.x8bit.bitwarden.data.vault.repository.model.VaultData
import com.x8bit.bitwarden.ui.platform.model.SnackbarRelay
import com.x8bit.bitwarden.ui.vault.components.model.CreateVaultItemType
import com.x8bit.bitwarden.ui.vault.feature.itemlisting.model.ListingItemOverflowAction
import com.x8bit.bitwarden.ui.vault.feature.vault.model.VaultFilterData
import com.x8bit.bitwarden.ui.vault.feature.vault.model.VaultFilterType
import com.x8bit.bitwarden.ui.vault.feature.vault.util.toSnackbarData
import com.x8bit.bitwarden.ui.vault.feature.vault.util.toViewState
import com.x8bit.bitwarden.ui.vault.model.VaultItemCipherType
import com.x8bit.bitwarden.ui.vault.model.VaultItemListingType
import io.mockk.awaits
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.just
import io.mockk.mockk
import io.mockk.mockkStatic
import io.mockk.runs
import io.mockk.unmockkStatic
import io.mockk.verify
import kotlinx.collections.immutable.ImmutableSet
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.persistentSetOf
import kotlinx.collections.immutable.toImmutableSet
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import java.time.Clock
import java.time.Instant
import java.time.ZoneOffset
import kotlin.time.Duration.Companion.milliseconds

@Suppress("LargeClass")
class VaultViewModelTest : BaseViewModelTest() {
    private val clock: Clock = Clock.fixed(
        Instant.parse("2023-10-27T12:00:00Z"),
        ZoneOffset.UTC,
    )

    private val mutableSnackbarDataFlow = bufferedMutableSharedFlow<BitwardenSnackbarData>()
    private val snackbarRelayManager: SnackbarRelayManager<SnackbarRelay> = mockk {
        // We return an empty flow here to avoid confusion in the tests.
        // Everything should be tested via the mutableSnackbarDataFlow.
        every { getSnackbarDataFlow(SnackbarRelay.LOGIN_SUCCESS) } returns emptyFlow()
        every {
            getSnackbarDataFlow(relay = any(), relays = anyVararg())
        } returns mutableSnackbarDataFlow
    }

    private val clipboardManager: BitwardenClipboardManager = mockk {
        every { setText(text = any<String>(), toastDescriptorOverride = any<Text>()) } just runs
    }

    private val mutableActivePoliciesFlow: MutableStateFlow<List<Policy>> =
        MutableStateFlow(emptyList())
    private val policyManager: PolicyManager = mockk {
        every {
            getActivePolicies(type = PolicyType.ORGANIZATION_DATA_OWNERSHIP)
        } returns emptyList()
        every {
            getActivePoliciesFlow(type = PolicyType.RESTRICTED_ITEM_TYPES)
        } returns mutableActivePoliciesFlow
    }

    private val mutablePullToRefreshEnabledFlow = MutableStateFlow(false)
    private val mutableIsIconLoadingDisabledFlow = MutableStateFlow(false)

    private val mutableUserStateFlow =
        MutableStateFlow<UserState?>(DEFAULT_USER_STATE)

    private val mutableVaultDataStateFlow =
        MutableStateFlow<DataState<VaultData>>(DataState.Loading)

    private var switchAccountResult: SwitchAccountResult = SwitchAccountResult.NoChange

    private val mutableFirstTimeStateFlow = MutableStateFlow(FirstTimeState())
    private val firstTimeActionManager: FirstTimeActionManager = mockk {
        every { firstTimeStateFlow } returns mutableFirstTimeStateFlow
        every { storeShowImportLogins(any()) } just runs
        every { storeShowImportLoginsSettingsBadge(any()) } just runs
    }

    private val authRepository: AuthRepository =
        mockk {
            every { userStateFlow } returns mutableUserStateFlow
            every { hasPendingAccountAddition } returns false
            every { hasPendingAccountAddition = any() } just runs
            every { logout(userId = any(), reason = any()) } just runs
            every { switchAccount(any()) } answers { switchAccountResult }
            every { activeUserId } answers { mutableUserStateFlow.value?.activeUserId }
            every { needsKdfUpdateToMinimums(userId = any()) } returns false
            coEvery {
                updateKdfToMinimumsIfNeeded(userId = any(), password = any())
            } returns UpdateKdfMinimumsResult.Success
        }
    private val environmentRepository = FakeEnvironmentRepository()

    private var mutableFlightRecorderDataFlow =
        MutableStateFlow(FlightRecorderDataSet(data = emptySet()))
    private var mutableIntroducingArchiveActionCardDismissedFlow = MutableStateFlow(false)
    private val mutableCollapsedVaultSectionsFlow = MutableStateFlow<Set<VaultSection>>(emptySet())
    private val settingsRepository: SettingsRepository = mockk {
        every { getPullToRefreshEnabledFlow() } returns mutablePullToRefreshEnabledFlow
        every { isIconLoadingDisabledFlow } returns mutableIsIconLoadingDisabledFlow
        every { isIconLoadingDisabled } returns false
        every { flightRecorderData } returns FlightRecorderDataSet(data = emptySet())
        every { flightRecorderDataFlow } returns mutableFlightRecorderDataFlow
        every { dismissFlightRecorderBanner() } just runs
        every { isAutofillEnabledStateFlow } returns MutableStateFlow(false)
        every { dismissIntroducingArchiveActionCard() } just runs
        every {
            getIntroducingArchiveActionCardDismissedFlow()
        } returns mutableIntroducingArchiveActionCardDismissedFlow
        every { collapsedVaultSections } returns emptySet()
        every { getCollapsedVaultSectionsFlow() } returns mutableCollapsedVaultSectionsFlow
        every { toggleVaultSectionCollapsed(section = any()) } just runs
    }

    private val vaultRepository: VaultRepository = mockk {
        every { vaultFilterType = any() } just runs
        every { vaultDataStateFlow } returns mutableVaultDataStateFlow
        coEvery { getValidTotpCipherIds(isPremium = any(), time = any()) } returns emptySet()
        every { sync(forced = any()) } just runs
        coEvery { syncForResult(forced = any()) } returns SyncVaultDataResult.Success(
            itemsAvailable = true,
        )
        every { syncIfNecessary() } just runs
        every { lockVaultForCurrentUser(any()) } just runs
        every { lockVault(any(), any()) } just runs
        coEvery {
            getCipher(any())
        } returns GetCipherResult.Success(createMockCipherView(number = 1))
    }

    private val organizationEventManager = mockk<OrganizationEventManager> {
        every { trackEvent(event = any()) } just runs
    }

    private val reviewPromptManager: ReviewPromptManager = mockk {
        every { shouldPromptForAppReview() } returns false
    }

    private val specialCircumstanceManager: SpecialCircumstanceManager = mockk {
        every { specialCircumstance } returns null
    }

    private val networkConnectionManager: NetworkConnectionManager = mockk {
        every { isNetworkConnected } returns true
    }
    private val browserAutofillDialogManager: BrowserAutofillDialogManager = mockk {
        every { shouldShowDialog } returns false
        every { browserCount } returns 1
        every { delayDialog() } just runs
    }
    private val mutableVaultAutofillPromptFlow = MutableStateFlow<AutofillPromptStatus?>(null)
    private val autofillPromptManager: AutofillPromptManager = mockk {
        every { vaultAutofillPromptFlow } returns mutableVaultAutofillPromptFlow
        every { snoozeVaultPrompt() } just runs
        every { optOutOfVaultPrompt() } just runs
    }

    private val buildInfoManager = mockk<BuildInfoManager> {
        every { isFdroid } returns false
    }

    private val credentialExchangeRegistryManager: CredentialExchangeRegistryManager = mockk {
        coEvery { register() } returns RegisterExportResult.Success
        coEvery { unregister() } returns UnregisterExportResult.Success
    }
    private val mutableUserNotificationPolicyDataFlow =
        MutableStateFlow<UserNotificationPolicyData?>(null)
    private val userNotificationPolicyManager: UserNotificationPolicyManager = mockk {
        every { displayData } returns null
        every { displayDataFlow } returns mutableUserNotificationPolicyDataFlow
        every { dismissBanner() } just runs
    }
    private val mutableNewItemTypesFlagFlow = MutableStateFlow(false)
    private val mutableAutofillOffBannerFlagFlow = MutableStateFlow(true)
    private val featureFlagManager: FeatureFlagManager = mockk {
        every { getFeatureFlagFlow(FlagKey.NewItemTypes) } returns mutableNewItemTypesFlagFlow
        every {
            getFeatureFlagFlow(FlagKey.AutofillOffBanner)
        } returns mutableAutofillOffBannerFlagFlow
        every {
            getFeatureFlag(FlagKey.AutofillOffBanner)
        } answers { mutableAutofillOffBannerFlagFlow.value }
    }

    private val mutablePremiumUpgradeBannerEligibleFlow =
        MutableStateFlow(PremiumCard.NONE)
    private val mutableUpgradedToPremiumCardEligibleFlow = MutableStateFlow(false)
    private val mutablePremiumTrialPromptStateFlow = MutableStateFlow(PremiumTrialPrompt.NONE)
    private val mutableIsInAppUpgradeAvailableFlow = MutableStateFlow(false)
    private val billingRepository: BillingRepository = mockk {
        coEvery {
            getPremiumPlanPricing()
        } returns PremiumPlanPricingResult.Success(annualPrice = 19.80)
    }
    private val mutablePremiumTrialRowStateFlow =
        MutableStateFlow<PremiumTrialRowState>(PremiumTrialRowState.None)
    private val mutablePremiumTrialLengthDaysFlow = MutableStateFlow<Int?>(null)
    private val premiumStateManager: PremiumStateManager = mockk {
        every {
            premiumCardStateFlow
        } returns mutablePremiumUpgradeBannerEligibleFlow
        every {
            isUpgradedToPremiumCardEligibleFlow
        } returns mutableUpgradedToPremiumCardEligibleFlow
        every { isInAppUpgradeAvailable() } returns false
        every { dismissPremiumUpgradeBanner() } just runs
        every { dismissUpgradedToPremiumCard() } just runs
        every { isInAppUpgradeAvailableFlow } returns mutableIsInAppUpgradeAvailableFlow
    }
    private val premiumTrialManager: PremiumTrialManager = mockk {
        every { premiumTrialPromptStateFlow } returns mutablePremiumTrialPromptStateFlow
        every { premiumTrialLengthDaysFlow } returns mutablePremiumTrialLengthDaysFlow
        every { markPremiumTrialWelcomeShown() } just runs
        every { markPremiumTrialLastDayDialogShown() } just runs
        every { markPremiumTrialFreePlanDialogShown() } just runs
        every { premiumTrialRowStateFlow } returns mutablePremiumTrialRowStateFlow
    }

    @AfterEach
    fun tearDown() {
        unmockkStatic(FlightRecorderDataSet::toSnackbarData)
    }

    @Test
    fun `initial state should be correct when UserState is not present`() {
        mutableUserStateFlow.update { null }
        val viewModel = createViewModel()
        assertEquals(
            DEFAULT_STATE.copy(
                accountSummaries = persistentListOf(),
                avatarColorString = "#ff000000",
                initials = "",
                showImportActionCard = false,
                isPremium = false,
            ),
            viewModel.stateFlow.value,
        )
    }

    @Test
    fun `initial state should be correct and should trigger a syncIfNecessary call`() {
        val viewModel = createViewModel()
        assertEquals(DEFAULT_STATE, viewModel.stateFlow.value)
        verify {
            vaultRepository.syncIfNecessary()
            policyManager.getActivePolicies(type = PolicyType.ORGANIZATION_DATA_OWNERSHIP)
        }
    }

    @Test
    fun `initial state should trigger a forced sync when KDF update is required`() = runTest {
        every { authRepository.needsKdfUpdateToMinimums(userId = "activeUserId") } returns true
        createViewModel()
        coVerify { vaultRepository.syncForResult(forced = true) }
        verify(exactly = 0) { vaultRepository.syncIfNecessary() }
    }

    @Test
    fun `KDF dialog is suppressed while sync is pending even when vault data loads`() = runTest {
        every { authRepository.needsKdfUpdateToMinimums(userId = "activeUserId") } returns true
        coEvery { vaultRepository.syncForResult(forced = any()) } just awaits
        mutableVaultDataStateFlow.value = DataState.Loaded(
            data = VaultData(
                decryptCipherListResult = createMockDecryptCipherListResult(
                    number = 1,
                    successes = emptyList(),
                    failures = emptyList(),
                ),
                collectionViewList = emptyList(),
                folderViewList = emptyList(),
                sendViewList = emptyList(),
            ),
        )
        val viewModel = createViewModel()
        assertEquals(
            DEFAULT_STATE.copy(
                dialog = null,
                viewState = VaultState.ViewState.NoItems,
                isAwaitingKdfSync = true,
            ),
            viewModel.stateFlow.value,
        )
    }

    @Test
    fun `KDF dialog is not shown after sync completes when KDF update is no longer needed`() =
        runTest {
            every {
                authRepository.needsKdfUpdateToMinimums(userId = "activeUserId")
            } returns true andThen false
            val viewModel = createViewModel()
            assertEquals(
                DEFAULT_STATE.copy(dialog = null),
                viewModel.stateFlow.value,
            )
        }

    @Test
    fun `KDF dialog is shown after sync completes when KDF update is still needed`() =
        runTest {
            every { authRepository.needsKdfUpdateToMinimums(userId = "activeUserId") } returns true
            val viewModel = createViewModel()
            @Suppress("MaxLineLength")
            assertEquals(
                DEFAULT_STATE.copy(
                    dialog = VaultState.DialogState.VaultLoadKdfUpdateRequired(
                        title = BitwardenString.update_your_encryption_settings.asText(),
                        message = BitwardenString
                            .the_new_recommended_encryption_settings_will_improve_your_account_desc_long
                            .asText(),
                    ),
                ),
                viewModel.stateFlow.value,
            )
        }

    @Test
    fun `IntroducingArchiveActionCardDismissedFlow updates should update the state accordingly`() =
        runTest {
            val viewModel = createViewModel()

            viewModel.stateFlow.test {
                assertEquals(DEFAULT_STATE, awaitItem())
                mutableIntroducingArchiveActionCardDismissedFlow.value = true
                assertEquals(
                    DEFAULT_STATE.copy(isIntroducingArchiveActionCardDismissed = true),
                    awaitItem(),
                )
                mutableIntroducingArchiveActionCardDismissedFlow.value = false
                assertEquals(DEFAULT_STATE, awaitItem())
            }
        }

    @Test
    fun `vaultAutofillPromptFlow updates should update the state accordingly`() = runTest {
        val viewModel = createViewModel()

        viewModel.stateFlow.test {
            assertEquals(DEFAULT_STATE, awaitItem())

            mutableVaultAutofillPromptFlow.value = AutofillPromptStatus.AutofillOff
            assertEquals(
                DEFAULT_STATE.copy(autofillPromptStatus = AutofillPromptStatus.AutofillOff),
                awaitItem(),
            )

            val browserOff = AutofillPromptStatus.BrowserOff(
                browserPackage = BrowserPackage.CHROME_STABLE,
            )
            mutableVaultAutofillPromptFlow.value = browserOff
            assertEquals(DEFAULT_STATE.copy(autofillPromptStatus = browserOff), awaitItem())

            mutableVaultAutofillPromptFlow.value = null
            assertEquals(DEFAULT_STATE, awaitItem())
        }
    }

    @Test
    fun `initial state should use the current vaultAutofillPromptFlow value`() {
        mutableVaultAutofillPromptFlow.value = AutofillPromptStatus.AutofillOff

        val viewModel = createViewModel()

        assertEquals(
            DEFAULT_STATE.copy(autofillPromptStatus = AutofillPromptStatus.AutofillOff),
            viewModel.stateFlow.value,
        )
    }

    @Test
    fun `autofill prompt should be hidden while the AutofillOffBanner flag is off`() = runTest {
        mutableAutofillOffBannerFlagFlow.value = false
        mutableVaultAutofillPromptFlow.value = AutofillPromptStatus.AutofillOff
        val viewModel = createViewModel()

        viewModel.stateFlow.test {
            assertEquals(DEFAULT_STATE, awaitItem())

            mutableAutofillOffBannerFlagFlow.value = true
            assertEquals(
                DEFAULT_STATE.copy(autofillPromptStatus = AutofillPromptStatus.AutofillOff),
                awaitItem(),
            )
        }
    }

    @Test
    fun `initial state should ignore the autofill prompt while AutofillOffBanner is off`() {
        mutableAutofillOffBannerFlagFlow.value = false
        mutableVaultAutofillPromptFlow.value = AutofillPromptStatus.AutofillOff

        val viewModel = createViewModel()

        assertEquals(DEFAULT_STATE, viewModel.stateFlow.value)
    }

    @Test
    fun `browser autofill dialog should show while the AutofillOffBanner flag is off`() = runTest {
        mutableAutofillOffBannerFlagFlow.value = false
        every { browserAutofillDialogManager.shouldShowDialog } returns true

        val viewModel = createViewModel()
        advanceTimeBy(1000.milliseconds)

        assertEquals(
            VaultState.DialogState.ThirdPartyBrowserAutofill(browserCount = 1),
            viewModel.stateFlow.value.dialog,
        )
    }

    @Test
    fun `browser autofill dialog should not show while the AutofillOffBanner flag is on`() =
        runTest {
            every { browserAutofillDialogManager.shouldShowDialog } returns true

            val viewModel = createViewModel()
            advanceTimeBy(1000.milliseconds)

            assertNull(viewModel.stateFlow.value.dialog)
        }

    @Test
    fun `CollapsedVaultSectionsFlow updates should update the state accordingly`() = runTest {
        val viewModel = createViewModel()

        viewModel.stateFlow.test {
            assertEquals(DEFAULT_STATE, awaitItem())
            mutableCollapsedVaultSectionsFlow.value = setOf(VaultSection.TYPES)
            assertEquals(
                DEFAULT_STATE.copy(collapsedSections = persistentSetOf(VaultSection.TYPES)),
                awaitItem(),
            )
            mutableCollapsedVaultSectionsFlow.value = emptySet()
            assertEquals(DEFAULT_STATE, awaitItem())
        }
    }

    @Test
    fun `SectionHeaderClick should toggle the section collapsed state`() {
        val viewModel = createViewModel()

        viewModel.trySendAction(VaultAction.SectionHeaderClick(section = VaultSection.FAVORITES))

        verify(exactly = 1) {
            settingsRepository.toggleVaultSectionCollapsed(section = VaultSection.FAVORITES)
        }
    }

    @Suppress("MaxLineLength")
    @Test
    fun `ActionCardClick with IntroducingArchive should call dismissIntroducingArchiveActionCard and emit NavigateTo`() =
        runTest {
            val viewModel = createViewModel()

            viewModel.eventFlow.test {
                viewModel.trySendAction(
                    VaultAction.ActionCardClick(VaultState.ActionCardState.IntroducingArchive),
                )
                assertEquals(
                    VaultEvent.NavigateToItemListing(VaultItemListingType.Archive),
                    awaitItem(),
                )
            }

            verify(exactly = 1) {
                settingsRepository.dismissIntroducingArchiveActionCard()
            }
        }

    @Suppress("MaxLineLength")
    @Test
    fun `DismissActionCardClick with IntroducingArchive should call dismissIntroducingArchiveActionCard`() =
        runTest {
            val viewModel = createViewModel()

            viewModel.trySendAction(
                VaultAction.DismissActionCardClick(VaultState.ActionCardState.IntroducingArchive),
            )

            verify(exactly = 1) {
                settingsRepository.dismissIntroducingArchiveActionCard()
            }
        }

    @Test
    fun `DismissActionCardClick with SetUpAutofill should snooze the vault prompt`() {
        val viewModel = createViewModel()

        viewModel.trySendAction(
            VaultAction.DismissActionCardClick(VaultState.ActionCardState.SetUpAutofill),
        )

        verify(exactly = 1) { autofillPromptManager.snoozeVaultPrompt() }
        verify(exactly = 0) { autofillPromptManager.optOutOfVaultPrompt() }
    }

    @Test
    fun `DismissActionCardClick with TurnOnBrowserAutofill should snooze the vault prompt`() {
        val viewModel = createViewModel()

        viewModel.trySendAction(
            VaultAction.DismissActionCardClick(
                VaultState.ActionCardState.TurnOnBrowserAutofill(
                    browserPackage = BrowserPackage.CHROME_STABLE,
                ),
            ),
        )

        verify(exactly = 1) { autofillPromptManager.snoozeVaultPrompt() }
        verify(exactly = 0) { autofillPromptManager.optOutOfVaultPrompt() }
    }

    @Test
    fun `AutofillActionCardOptOutClick should opt out of the vault prompt`() {
        val viewModel = createViewModel()

        viewModel.trySendAction(VaultAction.AutofillActionCardOptOutClick)

        verify(exactly = 1) { autofillPromptManager.optOutOfVaultPrompt() }
        verify(exactly = 0) { autofillPromptManager.snoozeVaultPrompt() }
    }

    @Test
    fun `PremiumUpgradeBannerEligibleFlow updates should update state`() =
        runTest {
            val viewModel = createViewModel()

            viewModel.stateFlow.test {
                assertEquals(DEFAULT_STATE, awaitItem())
                mutablePremiumUpgradeBannerEligibleFlow.value = PremiumCard.UPGRADE
                assertEquals(
                    DEFAULT_STATE.copy(
                        premiumCard = PremiumCard.UPGRADE,
                    ),
                    awaitItem(),
                )
                mutablePremiumUpgradeBannerEligibleFlow.value = PremiumCard.NONE
                assertEquals(DEFAULT_STATE, awaitItem())
            }
        }

    @Test
    fun `DismissActionCardClick with UpgradePremium should call dismissPremiumUpgradeBanner`() =
        runTest {
            val viewModel = createViewModel()

            viewModel.trySendAction(
                VaultAction.DismissActionCardClick(
                    VaultState.ActionCardState.UpgradePremium,
                ),
            )

            verify(exactly = 1) {
                premiumStateManager.dismissPremiumUpgradeBanner()
            }
        }

    @Test
    fun `ActionCardClick with UpgradePremium should emit NavigateToUpgradePremium`() =
        runTest {
            val viewModel = createViewModel()

            viewModel.eventFlow.test {
                viewModel.trySendAction(
                    VaultAction.ActionCardClick(
                        VaultState.ActionCardState.UpgradePremium,
                    ),
                )
                assertEquals(
                    VaultEvent.NavigateToUpgradePremium,
                    awaitItem(),
                )
            }
        }

    @Test
    fun `ActionCardClick with PremiumNeedsAttention should emit NavigateToUpgradePremium`() =
        runTest {
            val viewModel = createViewModel()

            viewModel.eventFlow.test {
                viewModel.trySendAction(
                    VaultAction.ActionCardClick(
                        VaultState.ActionCardState.PremiumNeedsAttention,
                    ),
                )
                assertEquals(
                    VaultEvent.NavigateToUpgradePremium,
                    awaitItem(),
                )
            }
        }

    @Test
    fun `DismissActionCardClick with PremiumNeedsAttention should do nothing`() =
        runTest {
            val viewModel = createViewModel()

            viewModel.eventFlow.test {
                viewModel.trySendAction(
                    VaultAction.DismissActionCardClick(
                        VaultState.ActionCardState.PremiumNeedsAttention,
                    ),
                )
                expectNoEvents()
            }
            verify(exactly = 0) {
                premiumStateManager.dismissPremiumUpgradeBanner()
                premiumStateManager.dismissUpgradedToPremiumCard()
            }
        }

    @Test
    fun `actionCard should return UpgradePremium when eligible and content is showing`() {
        val contentViewState = DEFAULT_CONTENT_VIEW_STATE
        val state = createMockVaultState(viewState = contentViewState).copy(
            premiumCard = PremiumCard.UPGRADE,
        )

        assertEquals(
            VaultState.ActionCardState.UpgradePremium,
            state.actionCard,
        )
    }

    @Test
    fun `actionCard should not return UpgradePremium while the Premium trial row is shown`() {
        val trialRow = VaultState.PremiumTrialRow(
            title = BitwardenString.premium_trial.asText(),
            subtitle = BitwardenPlurals.x_days_left.asPluralsText(quantity = 30, 30),
        )
        val contentState = createMockVaultState(viewState = DEFAULT_CONTENT_VIEW_STATE).copy(
            premiumCard = PremiumCard.UPGRADE,
            premiumTrialRow = trialRow,
        )
        assertEquals(VaultState.ActionCardState.IntroducingArchive, contentState.actionCard)

        val noItemsState = createMockVaultState(viewState = VaultState.ViewState.NoItems).copy(
            premiumCard = PremiumCard.UPGRADE,
            premiumTrialRow = trialRow,
        )
        assertEquals(
            VaultState.ActionCardState.ImportItems(isPremiumTrialActive = false),
            noItemsState.actionCard,
        )

        // Once the row is gone, the upgrade card is offered again.
        assertEquals(
            VaultState.ActionCardState.UpgradePremium,
            contentState.copy(premiumTrialRow = null).actionCard,
        )
    }

    @Test
    fun `actionCard should return UpgradedToPremium when eligible and content is showing`() {
        val contentViewState = DEFAULT_CONTENT_VIEW_STATE
        val state = createMockVaultState(viewState = contentViewState).copy(
            isUpgradedToPremiumCardEligible = true,
            premiumCard = PremiumCard.UPGRADE,
            isPremium = true,
            isIntroducingArchiveActionCardDismissed = false,
        )

        assertEquals(
            VaultState.ActionCardState.UpgradedToPremium,
            state.actionCard,
        )
    }

    @Test
    fun `DismissActionCardClick with UpgradedToPremium should call dismissUpgradedToPremiumCard`() =
        runTest {
            val viewModel = createViewModel()

            viewModel.trySendAction(
                VaultAction.DismissActionCardClick(
                    VaultState.ActionCardState.UpgradedToPremium,
                ),
            )

            verify(exactly = 1) {
                premiumStateManager.dismissUpgradedToPremiumCard()
            }
        }

    @Test
    fun `ActionCardClick with UpgradedToPremium dismisses card and emits NavigateToUrl`() =
        runTest {
            val viewModel = createViewModel()

            viewModel.eventFlow.test {
                viewModel.trySendAction(
                    VaultAction.ActionCardClick(
                        VaultState.ActionCardState.UpgradedToPremium,
                    ),
                )
                assertEquals(
                    VaultEvent.NavigateToUrl(
                        url = "https://bitwarden.com/help/password-manager-plans/",
                    ),
                    awaitItem(),
                )
            }
            verify(exactly = 1) {
                premiumStateManager.dismissUpgradedToPremiumCard()
            }
        }

    @Test
    fun `actionCard should return IntroducingArchive when not eligible for Premium upgrade`() {
        val contentViewState = DEFAULT_CONTENT_VIEW_STATE
        val state = createMockVaultState(viewState = contentViewState).copy(
            premiumCard = PremiumCard.NONE,
            isPremium = true,
            isIntroducingArchiveActionCardDismissed = false,
        )

        assertEquals(
            VaultState.ActionCardState.IntroducingArchive,
            state.actionCard,
        )
    }

    @Test
    fun `actionCard should return null when not eligible for either card`() {
        val contentViewState = DEFAULT_CONTENT_VIEW_STATE
        val state = createMockVaultState(viewState = contentViewState).copy(
            premiumCard = PremiumCard.NONE,
            isPremium = false,
            isIntroducingArchiveActionCardDismissed = false,
        )

        assertNull(state.actionCard)
    }

    @Suppress("MaxLineLength")
    @Test
    fun `initial state should include a policy banner when the user notification policy manager has display data`() {
        every { userNotificationPolicyManager.displayData } returns USER_NOTIFICATION_POLICY_DATA
        mutableUserNotificationPolicyDataFlow.value = USER_NOTIFICATION_POLICY_DATA

        val viewModel = createViewModel()

        assertEquals(
            DEFAULT_STATE.copy(policyBanner = POLICY_BANNER),
            viewModel.stateFlow.value,
        )
    }

    @Test
    fun `UserNotificationPolicyReceive should update the policy banner in the state`() = runTest {
        val viewModel = createViewModel()

        viewModel.stateFlow.test {
            assertEquals(DEFAULT_STATE, awaitItem())

            mutableUserNotificationPolicyDataFlow.value = USER_NOTIFICATION_POLICY_DATA
            assertEquals(DEFAULT_STATE.copy(policyBanner = POLICY_BANNER), awaitItem())

            mutableUserNotificationPolicyDataFlow.value = null
            assertEquals(DEFAULT_STATE, awaitItem())
        }
    }

    @Suppress("MaxLineLength")
    @Test
    fun `UserNotificationPolicyReceive should update the policy banner in the state when optional text is null`() =
        runTest {
            val viewModel = createViewModel()

            viewModel.stateFlow.test {
                assertEquals(DEFAULT_STATE, awaitItem())

                mutableUserNotificationPolicyDataFlow.value = USER_NOTIFICATION_POLICY_DATA.copy(
                    headerText = null,
                    buttonText = null,
                )
                assertEquals(
                    DEFAULT_STATE.copy(
                        policyBanner = POLICY_BANNER.copy(header = null, buttonText = null),
                    ),
                    awaitItem(),
                )
            }
        }

    @Suppress("MaxLineLength")
    @Test
    fun `DismissActionCardClick with VaultPolicyBanner should call dismissBanner`() = runTest {
        val viewModel = createViewModel()

        viewModel.trySendAction(
            VaultAction.DismissActionCardClick(VAULT_POLICY_BANNER_ACTION_CARD),
        )

        verify(exactly = 1) {
            userNotificationPolicyManager.dismissBanner()
        }
        verify(exactly = 0) {
            organizationEventManager.trackEvent(event = any())
        }
    }

    @Suppress("MaxLineLength")
    @Test
    fun `ActionCardClick with VaultPolicyBanner should track the banner action click and call dismissBanner`() =
        runTest {
            val viewModel = createViewModel()

            viewModel.eventFlow.test {
                viewModel.trySendAction(
                    VaultAction.ActionCardClick(VAULT_POLICY_BANNER_ACTION_CARD),
                )
                expectNoEvents()
            }

            verify(exactly = 1) {
                organizationEventManager.trackEvent(
                    event = OrganizationEvent.OrganizationUserNotificationBannerActionClicked(
                        organizationId = "mockOrganizationId",
                    ),
                )
                userNotificationPolicyManager.dismissBanner()
            }
        }

    @Suppress("MaxLineLength")
    @Test
    fun `actionCard should return VaultPolicyBanner when a policy banner is present and content is showing`() {
        val state = createMockVaultState(viewState = DEFAULT_CONTENT_VIEW_STATE).copy(
            policyBanner = POLICY_BANNER,
            isUpgradedToPremiumCardEligible = true,
            premiumCard = PremiumCard.UPGRADE,
            showImportActionCard = true,
        )

        assertEquals(
            VAULT_POLICY_BANNER_ACTION_CARD,
            state.actionCard,
        )
    }

    @Suppress("MaxLineLength")
    @Test
    fun `actionCard should return VaultPolicyBanner when a policy banner is present and NoItems is showing`() {
        val state = createMockVaultState(viewState = VaultState.ViewState.NoItems).copy(
            policyBanner = POLICY_BANNER,
            premiumCard = PremiumCard.UPGRADE,
            showImportActionCard = true,
        )

        assertEquals(
            VAULT_POLICY_BANNER_ACTION_CARD,
            state.actionCard,
        )
    }

    @Test
    fun `actionCard should return SetUpAutofill when autofill is off`() {
        val state = createMockVaultState(viewState = DEFAULT_CONTENT_VIEW_STATE).copy(
            autofillPromptStatus = AutofillPromptStatus.AutofillOff,
        )

        assertEquals(VaultState.ActionCardState.SetUpAutofill, state.actionCard)
    }

    @Test
    fun `actionCard should return TurnOnBrowserAutofill when the browser is off`() {
        val state = createMockVaultState(viewState = DEFAULT_CONTENT_VIEW_STATE).copy(
            autofillPromptStatus = AutofillPromptStatus.BrowserOff(
                browserPackage = BrowserPackage.CHROME_STABLE,
            ),
        )

        assertEquals(
            VaultState.ActionCardState.TurnOnBrowserAutofill(
                browserPackage = BrowserPackage.CHROME_STABLE,
            ),
            state.actionCard,
        )
    }

    @Test
    fun `actionCard should rank the autofill card above Premium and archive cards`() {
        val state = createMockVaultState(viewState = DEFAULT_CONTENT_VIEW_STATE).copy(
            autofillPromptStatus = AutofillPromptStatus.AutofillOff,
            isUpgradedToPremiumCardEligible = true,
            premiumCard = PremiumCard.UPGRADE,
            isPremium = true,
            isIntroducingArchiveActionCardDismissed = false,
        )

        assertEquals(VaultState.ActionCardState.SetUpAutofill, state.actionCard)
    }

    @Test
    fun `actionCard should rank the autofill card above import on an empty vault`() {
        val state = createMockVaultState(viewState = VaultState.ViewState.NoItems).copy(
            autofillPromptStatus = AutofillPromptStatus.AutofillOff,
            premiumCard = PremiumCard.UPGRADE,
            showImportActionCard = true,
        )

        assertEquals(VaultState.ActionCardState.SetUpAutofill, state.actionCard)
    }

    @Test
    fun `actionCard should rank the policy banner above the autofill card`() {
        val contentState = createMockVaultState(viewState = DEFAULT_CONTENT_VIEW_STATE).copy(
            policyBanner = POLICY_BANNER,
            autofillPromptStatus = AutofillPromptStatus.AutofillOff,
        )
        val noItemsState = createMockVaultState(viewState = VaultState.ViewState.NoItems).copy(
            policyBanner = POLICY_BANNER,
            autofillPromptStatus = AutofillPromptStatus.AutofillOff,
        )

        assertEquals(VAULT_POLICY_BANNER_ACTION_CARD, contentState.actionCard)
        assertEquals(VAULT_POLICY_BANNER_ACTION_CARD, noItemsState.actionCard)
    }

    @Test
    fun `actionCard should skip the autofill card when there is no autofill prompt`() {
        listOf(AutofillPromptStatus.On, null).forEach { prompt ->
            val state = createMockVaultState(viewState = DEFAULT_CONTENT_VIEW_STATE).copy(
                autofillPromptStatus = prompt,
                premiumCard = PremiumCard.UPGRADE,
            )

            assertEquals(VaultState.ActionCardState.UpgradePremium, state.actionCard)
        }
    }

    @Test
    fun `UserState updates with a null value should do nothing`() {
        val viewModel = createViewModel()
        assertEquals(
            DEFAULT_STATE,
            viewModel.stateFlow.value,
        )

        mutableUserStateFlow.value = null

        assertEquals(
            DEFAULT_STATE,
            viewModel.stateFlow.value,
        )
    }

    @Test
    fun `UserState updates with a non-null value when switching accounts should do nothing`() {
        val viewModel = createViewModel()

        // Ensure we are currently switching accounts
        val initialState = DEFAULT_STATE.copy(isSwitchingAccounts = true)
        switchAccountResult = SwitchAccountResult.AccountSwitched
        val updatedUserId = "lockedUserId"
        viewModel.trySendAction(
            VaultAction.SwitchAccountClick(
                accountSummary = mockk {
                    every { userId } returns updatedUserId
                },
            ),
        )
        assertEquals(
            initialState,
            viewModel.stateFlow.value,
        )

        mutableUserStateFlow.value = DEFAULT_USER_STATE.copy(activeUserId = updatedUserId)

        assertEquals(
            initialState,
            viewModel.stateFlow.value,
        )
    }

    @Suppress("MaxLineLength")
    @Test
    fun `UserState updates with a non-null value when not switching accounts should update the account information in the state when personal ownership enabled`() {
        val viewModel = createViewModel()
        assertEquals(
            DEFAULT_STATE,
            viewModel.stateFlow.value,
        )

        mutableUserStateFlow.value =
            DEFAULT_USER_STATE.copy(
                accounts = listOf(
                    UserState.Account(
                        userId = "activeUserId",
                        name = "Other User",
                        email = "active@bitwarden.com",
                        avatarColorHex = "#00aaaa",
                        environment = Environment.Prod.Us,
                        isPremium = true,
                        isPremiumFromSelf = true,
                        isLoggedIn = true,
                        isVaultUnlocked = true,
                        needsPasswordReset = false,
                        isBiometricsEnabled = false,
                        needsMasterPassword = false,
                        organizations = listOf(
                            createMockOrganization(
                                number = 1,
                                id = "organiationId",
                                name = "Test Organization",
                                keyConnectorUrl = null,
                            ),
                        ),
                        trustedDevice = null,
                        hasMasterPassword = true,
                        isUsingKeyConnector = false,
                        onboardingStatus = OnboardingStatus.COMPLETE,
                        firstTimeState = DEFAULT_FIRST_TIME_STATE,
                        isExportable = true,
                        creationDate = null,
                    ),
                ),
            )

        assertEquals(
            DEFAULT_STATE.copy(
                appBarTitle = BitwardenString.vaults.asText(),
                avatarColorString = "#00aaaa",
                initials = "OU",
                accountSummaries = persistentListOf(
                    AccountSummary(
                        userId = "activeUserId",
                        name = "Other User",
                        email = "active@bitwarden.com",
                        avatarColorHex = "#00aaaa",
                        environmentLabel = "bitwarden.com",
                        isActive = true,
                        isLoggedIn = true,
                        isVaultUnlocked = true,
                    ),
                ),
                vaultFilterData = VaultFilterData(
                    selectedVaultFilterType = VaultFilterType.AllVaults,
                    vaultFilterTypes = listOf(
                        VaultFilterType.AllVaults,
                        VaultFilterType.MyVault,
                        VaultFilterType.OrganizationVault(
                            organizationId = "organiationId",
                            organizationName = "Test Organization",
                        ),
                    ),
                ),
            ),
            viewModel.stateFlow.value,
        )
    }

    @Suppress("MaxLineLength")
    @Test
    fun `UserState updates with a non-null value when not switching accounts should update the account information in the state when personal ownership disabled`() {
        every {
            policyManager.getActivePolicies(type = PolicyType.ORGANIZATION_DATA_OWNERSHIP)
        } returns listOf(
            createMockSdkPolicy(
                organizationId = "Test Organization",
                id = "testId",
                type = PolicyType.ORGANIZATION_DATA_OWNERSHIP,
                enabled = true,
            ),
        )
        val viewModel = createViewModel()
        assertEquals(
            DEFAULT_STATE,
            viewModel.stateFlow.value,
        )

        mutableUserStateFlow.value =
            DEFAULT_USER_STATE.copy(
                accounts = listOf(
                    UserState.Account(
                        userId = "activeUserId",
                        name = "Other User",
                        email = "active@bitwarden.com",
                        avatarColorHex = "#00aaaa",
                        environment = Environment.Prod.Us,
                        isPremium = true,
                        isPremiumFromSelf = true,
                        isLoggedIn = true,
                        isVaultUnlocked = true,
                        needsPasswordReset = false,
                        isBiometricsEnabled = false,
                        needsMasterPassword = false,
                        organizations = listOf(
                            createMockOrganization(
                                number = 1,
                                id = "organizationId",
                                name = "Test Organization",
                                keyConnectorUrl = null,
                            ),
                        ),
                        trustedDevice = null,
                        hasMasterPassword = true,
                        isUsingKeyConnector = false,
                        onboardingStatus = OnboardingStatus.COMPLETE,
                        firstTimeState = DEFAULT_FIRST_TIME_STATE,
                        isExportable = true,
                        creationDate = null,
                    ),
                ),
            )

        assertEquals(
            DEFAULT_STATE.copy(
                appBarTitle = BitwardenString.vaults.asText(),
                avatarColorString = "#00aaaa",
                initials = "OU",
                accountSummaries = persistentListOf(
                    AccountSummary(
                        userId = "activeUserId",
                        name = "Other User",
                        email = "active@bitwarden.com",
                        avatarColorHex = "#00aaaa",
                        environmentLabel = "bitwarden.com",
                        isActive = true,
                        isLoggedIn = true,
                        isVaultUnlocked = true,
                    ),
                ),
                vaultFilterData = VaultFilterData(
                    selectedVaultFilterType = VaultFilterType.AllVaults,
                    vaultFilterTypes = listOf(
                        VaultFilterType.AllVaults,
                        VaultFilterType.OrganizationVault(
                            organizationId = "organizationId",
                            organizationName = "Test Organization",
                        ),
                    ),
                ),
            ),
            viewModel.stateFlow.value,
        )
    }

    @Suppress("MaxLineLength")
    @Test
    fun `RESTRICT_ITEM_TYPES policy changes should update restrictItemTypesPolicyOrgIds accordingly`() =
        runTest {
            val viewModel = createViewModel()
            assertEquals(
                DEFAULT_STATE,
                viewModel.stateFlow.value,
            )
            mutableActivePoliciesFlow.emit(
                listOf(
                    createMockSdkPolicy(
                        organizationId = "Test Organization",
                        id = "testId",
                        type = PolicyType.RESTRICTED_ITEM_TYPES,
                        enabled = true,
                    ),
                ),
            )

            assertEquals(
                DEFAULT_STATE.copy(restrictItemTypesPolicyOrgIds = listOf("Test Organization")),
                viewModel.stateFlow.value,
            )
        }

    @Test
    fun `Flight Recorder changes should update flightRecorderSnackbar accordingly`() = runTest {
        mockkStatic(FlightRecorderDataSet::toSnackbarData)
        val viewModel = createViewModel()

        viewModel.stateFlow.test {
            assertEquals(DEFAULT_STATE.copy(flightRecorderSnackBar = null), awaitItem())

            val snackbarData = mockk<BitwardenSnackbarData>()
            mutableFlightRecorderDataFlow.value = mockk<FlightRecorderDataSet> {
                every { toSnackbarData(clock = clock) } returns snackbarData
            }
            assertEquals(DEFAULT_STATE.copy(flightRecorderSnackBar = snackbarData), awaitItem())

            mutableFlightRecorderDataFlow.value = mockk<FlightRecorderDataSet> {
                every { toSnackbarData(clock = clock) } returns null
            }
            assertEquals(DEFAULT_STATE.copy(flightRecorderSnackBar = null), awaitItem())
        }
    }

    @Test
    fun `on DismissFlightRecorderSnackbar should call dismissFlightRecorderBanner`() {
        val viewModel = createViewModel()

        viewModel.trySendAction(VaultAction.DismissFlightRecorderSnackbar)

        verify(exactly = 1) {
            settingsRepository.dismissFlightRecorderBanner()
        }
    }

    @Test
    fun `on EnableThirdPartyAutofillClick should send NavigateToAutofillSettings`() = runTest {
        val viewModel = createViewModel()

        viewModel.eventFlow.test {
            viewModel.trySendAction(VaultAction.EnableThirdPartyAutofillClick)
            assertEquals(VaultEvent.NavigateToAutofillSettings, awaitItem())
        }
        verify(exactly = 1) {
            browserAutofillDialogManager.delayDialog()
        }
    }

    @Test
    fun `on DismissThirdPartyAutofillDialogClick should call delay dialog`() = runTest {
        val viewModel = createViewModel()

        viewModel.trySendAction(VaultAction.DismissThirdPartyAutofillDialogClick)

        verify(exactly = 1) {
            browserAutofillDialogManager.delayDialog()
        }
    }

    @Test
    fun `on ShareCipherDecryptionErrorClick should send ShowShareSheet`() = runTest {
        val viewModel = createViewModel()

        viewModel.eventFlow.test {
            viewModel.trySendAction(
                action = VaultAction.ShareCipherDecryptionErrorClick(selectedCipherId = "1"),
            )
            assertEquals(VaultEvent.ShowShareSheet("1"), awaitItem())
        }
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    @Test
    fun `on ShareAllCipherDecryptionErrorsClick should send ShowShareSheet`() = runTest {
        val viewModel = createViewModel()
        val vaultData = VaultData(
            decryptCipherListResult = createMockDecryptCipherListResult(number = 1)
                .copy(
                    failures = listOf(
                        createMockSdkCipher(number = 1),
                        createMockSdkCipher(number = 2),
                    ),
                ),
            collectionViewList = listOf(createMockCollectionView(number = 1)),
            folderViewList = listOf(createMockFolderView(number = 1)),
            sendViewList = listOf(createMockSendView(number = 1)),
        )
        viewModel.eventFlow.test {
            mutableVaultDataStateFlow.tryEmit(
                value = DataState.Loaded(
                    data = vaultData,
                ),
            )
            advanceTimeBy(1500.milliseconds)
            viewModel.trySendAction(
                action = VaultAction.ShareAllCipherDecryptionErrorsClick,
            )
            assertEquals(
                VaultEvent.ShowShareSheet("mockId-1\nmockId-2"),
                awaitItem(),
            )
        }
    }

    @Test
    fun `on FlightRecorderGoToSettingsClick should send NavigateToAbout`() = runTest {
        val viewModel = createViewModel()

        viewModel.eventFlow.test {
            viewModel.trySendAction(VaultAction.FlightRecorderGoToSettingsClick)
            assertEquals(VaultEvent.NavigateToAbout, awaitItem())
        }
    }

    @Test
    fun `UpgradeToPremiumClick should emit NavigateToUrl when in-app upgrade not available`() =
        runTest {
            val viewModel = createViewModel()
            viewModel.eventFlow.test {
                viewModel.trySendAction(VaultAction.UpgradeToPremiumClick)
                assertEquals(
                    VaultEvent.NavigateToUrl(
                        url = "https://vault.bitwarden.com/#/" +
                            "settings/subscription/premium" +
                            "?callToAction=upgradeToPremium",
                    ),
                    awaitItem(),
                )
            }
        }

    @Suppress("MaxLineLength")
    @Test
    fun `UpgradeToPremiumClick should emit NavigateToUpgradePremium when in-app upgrade available`() =
        runTest {
            every { premiumStateManager.isInAppUpgradeAvailable() } returns true
            val viewModel = createViewModel()
            viewModel.eventFlow.test {
                viewModel.trySendAction(VaultAction.UpgradeToPremiumClick)
                assertEquals(
                    VaultEvent.NavigateToUpgradePremium,
                    awaitItem(),
                )
            }
        }

    @Test
    fun `ArchiveClick without Premium should show ArchiveRequiresPremium dialog`() = runTest {
        mutableUserStateFlow.update { userState ->
            userState?.copy(
                accounts = DEFAULT_USER_STATE.accounts.map { it.copy(isPremium = false) },
            )
        }
        val viewModel = createViewModel()

        viewModel.trySendAction(
            VaultAction.OverflowOptionClick(
                overflowAction = ListingItemOverflowAction.VaultAction.ArchiveClick(
                    cipherId = "mockId-1",
                ),
            ),
        )

        assertEquals(
            DEFAULT_STATE.copy(
                isPremium = false,
                dialog = VaultState.DialogState.ArchiveRequiresPremium(
                    isInAppUpgradeAvailable = false,
                ),
            ),
            viewModel.stateFlow.value,
        )
    }

    @Test
    fun `ArchiveClick with ArchiveCipherResult Success should emit a ShowSnackbar event`() =
        runTest {
            val cipherView = createMockCipherView(number = 1, clock = clock)

            val viewModel = createViewModel()

            coEvery {
                vaultRepository.archiveCipher(cipherId = "mockId-1", cipherView = cipherView)
            } returns ArchiveCipherResult.Success

            viewModel.trySendAction(
                VaultAction.OverflowOptionClick(
                    overflowAction = ListingItemOverflowAction.VaultAction.ArchiveClick(
                        cipherId = "mockId-1",
                    ),
                ),
            )

            viewModel.eventFlow.test {
                assertEquals(
                    VaultEvent.ShowSnackbar(BitwardenString.item_moved_to_archived.asText()),
                    awaitItem(),
                )
            }
        }

    @Test
    fun `ArchiveClick with ArchiveCipherResult Failure should show generic error`() = runTest {
        val cipherView = createMockCipherView(number = 1, clock = clock)

        val viewModel = createViewModel()

        val error = Throwable("Oh dang.")
        coEvery {
            vaultRepository.archiveCipher(cipherId = "mockId-1", cipherView = cipherView)
        } returns ArchiveCipherResult.Error(error = error)

        viewModel.trySendAction(
            VaultAction.OverflowOptionClick(
                overflowAction = ListingItemOverflowAction.VaultAction.ArchiveClick(
                    cipherId = "mockId-1",
                ),
            ),
        )

        assertEquals(
            DEFAULT_STATE.copy(
                dialog = VaultState.DialogState.Error(
                    title = BitwardenString.an_error_has_occurred.asText(),
                    message = BitwardenString.unable_to_archive_selected_item.asText(),
                    error = error,
                ),
            ),
            viewModel.stateFlow.value,
        )
    }

    @Suppress("MaxLineLength")
    @Test
    fun `ArchiveClick with ArchiveCipherResult error with errorMessage should display that message`() =
        runTest {
            val cipherView = createMockCipherView(number = 1, clock = clock)

            val viewModel = createViewModel()

            val errorMessage = "You do not have permission to edit this."
            val error = Throwable("Oh dang.")
            coEvery {
                vaultRepository.archiveCipher(
                    cipherId = "mockId-1",
                    cipherView = cipherView,
                )
            } returns ArchiveCipherResult.Error(
                errorMessage = errorMessage,
                error = error,
            )

            viewModel.trySendAction(
                VaultAction.OverflowOptionClick(
                    overflowAction = ListingItemOverflowAction.VaultAction.ArchiveClick(
                        cipherId = "mockId-1",
                    ),
                ),
            )

            assertEquals(
                DEFAULT_STATE.copy(
                    dialog = VaultState.DialogState.Error(
                        title = BitwardenString.an_error_has_occurred.asText(),
                        message = errorMessage.asText(),
                        error = error,
                    ),
                ),
                viewModel.stateFlow.value,
            )
        }

    @Test
    fun `UnarchiveClick with UnarchiveCipherResult Success should emit a ShowSnackbar event`() =
        runTest {
            val cipherView = createMockCipherView(number = 1, clock = clock)

            val viewModel = createViewModel()

            coEvery {
                vaultRepository.unarchiveCipher(cipherId = "mockId-1", cipherView = cipherView)
            } returns UnarchiveCipherResult.Success

            viewModel.trySendAction(
                VaultAction.OverflowOptionClick(
                    overflowAction = ListingItemOverflowAction.VaultAction.UnarchiveClick(
                        cipherId = "mockId-1",
                    ),
                ),
            )

            viewModel.eventFlow.test {
                assertEquals(
                    VaultEvent.ShowSnackbar(BitwardenString.item_moved_to_vault.asText()),
                    awaitItem(),
                )
            }
        }

    @Test
    fun `UnarchiveClick with UnarchiveCipherResult Failure should show generic error`() = runTest {
        val cipherView = createMockCipherView(number = 1, clock = clock)

        val viewModel = createViewModel()

        val error = Throwable("Oh dang.")
        coEvery {
            vaultRepository.unarchiveCipher(cipherId = "mockId-1", cipherView = cipherView)
        } returns UnarchiveCipherResult.Error(error = error)

        viewModel.trySendAction(
            VaultAction.OverflowOptionClick(
                overflowAction = ListingItemOverflowAction.VaultAction.UnarchiveClick(
                    cipherId = "mockId-1",
                ),
            ),
        )

        assertEquals(
            DEFAULT_STATE.copy(
                dialog = VaultState.DialogState.Error(
                    title = BitwardenString.an_error_has_occurred.asText(),
                    message = BitwardenString.unable_to_unarchive_selected_item.asText(),
                    error = error,
                ),
            ),
            viewModel.stateFlow.value,
        )
    }

    @Suppress("MaxLineLength")
    @Test
    fun `UnarchiveClick with UnarchiveCipherResult error with errorMessage should display that message`() =
        runTest {
            val cipherView = createMockCipherView(number = 1, clock = clock)

            val viewModel = createViewModel()

            val errorMessage = "You do not have permission to edit this."
            val error = Throwable("Oh dang.")
            coEvery {
                vaultRepository.unarchiveCipher(
                    cipherId = "mockId-1",
                    cipherView = cipherView,
                )
            } returns UnarchiveCipherResult.Error(
                errorMessage = errorMessage,
                error = error,
            )

            viewModel.trySendAction(
                VaultAction.OverflowOptionClick(
                    overflowAction = ListingItemOverflowAction.VaultAction.UnarchiveClick(
                        cipherId = "mockId-1",
                    ),
                ),
            )

            assertEquals(
                DEFAULT_STATE.copy(
                    dialog = VaultState.DialogState.Error(
                        title = BitwardenString.an_error_has_occurred.asText(),
                        message = errorMessage.asText(),
                        error = error,
                    ),
                ),
                viewModel.stateFlow.value,
            )
        }

    @Test
    fun `on LockAccountClick should call lockVault for the given account`() {
        val accountUserId = "userId"
        val accountSummary = mockk<AccountSummary> {
            every { userId } returns accountUserId
            every { isActive } returns false
        }
        val viewModel = createViewModel()

        viewModel.trySendAction(VaultAction.LockAccountClick(accountSummary))

        verify { vaultRepository.lockVault(userId = accountUserId, isUserInitiated = true) }
    }

    @Suppress("MaxLineLength")
    @Test
    fun `on LogoutAccountClick for an active account should call logout for the given account and set isSwitchingAccounts to true`() {
        val accountUserId = "userId"
        val accountSummary = mockk<AccountSummary> {
            every { userId } returns accountUserId
            every { isActive } returns true
        }
        val viewModel = createViewModel()

        viewModel.trySendAction(VaultAction.LogoutAccountClick(accountSummary))

        assertEquals(
            DEFAULT_STATE.copy(
                isSwitchingAccounts = true,
            ),
            viewModel.stateFlow.value,
        )
        verify(exactly = 1) {
            authRepository.logout(
                userId = accountUserId,
                reason = LogoutReason.Click(source = "VaultViewModel"),
            )
        }
    }

    @Suppress("MaxLineLength")
    @Test
    fun `on LogoutAccountClick for an inactive account should call logout for the given account and set isSwitchingAccounts to false`() {
        val accountUserId = "userId"
        val accountSummary = mockk<AccountSummary> {
            every { userId } returns accountUserId
            every { isActive } returns false
        }
        val viewModel = createViewModel()

        viewModel.trySendAction(VaultAction.LogoutAccountClick(accountSummary))

        assertEquals(
            DEFAULT_STATE.copy(
                isSwitchingAccounts = false,
            ),
            viewModel.stateFlow.value,
        )
        verify(exactly = 1) {
            authRepository.logout(
                userId = accountUserId,
                reason = LogoutReason.Click(source = "VaultViewModel"),
            )
        }
    }

    @Suppress("MaxLineLength")
    @Test
    fun `on SwitchAccountClick when result is NoChange should try to switch to the given account and set isSwitchingAccounts to false`() =
        runTest {
            val viewModel = createViewModel()
            switchAccountResult = SwitchAccountResult.NoChange
            val updatedUserId = "lockedUserId"
            viewModel.trySendAction(
                VaultAction.SwitchAccountClick(
                    accountSummary = mockk {
                        every { userId } returns updatedUserId
                    },
                ),
            )
            verify { authRepository.switchAccount(userId = updatedUserId) }
            assertEquals(
                DEFAULT_STATE.copy(isSwitchingAccounts = false),
                viewModel.stateFlow.value,
            )
        }

    @Suppress("MaxLineLength")
    @Test
    fun `on SwitchAccountClick when result is AccountSwitched should switch to the given account and set isSwitchingAccounts to true`() =
        runTest {
            val viewModel = createViewModel()
            switchAccountResult = SwitchAccountResult.AccountSwitched
            val updatedUserId = "lockedUserId"
            viewModel.trySendAction(
                VaultAction.SwitchAccountClick(
                    accountSummary = mockk {
                        every { userId } returns updatedUserId
                    },
                ),
            )
            verify { authRepository.switchAccount(userId = updatedUserId) }
            assertEquals(
                DEFAULT_STATE.copy(isSwitchingAccounts = true),
                viewModel.stateFlow.value,
            )
        }

    @Test
    fun `on AddAccountClick should set hasPendingAccountAddition to true on the AuthRepository`() {
        val viewModel = createViewModel()
        viewModel.trySendAction(VaultAction.AddAccountClick)
        verify {
            authRepository.hasPendingAccountAddition = true
        }
    }

    @Test
    fun `on SyncClick should call sync on the VaultRepository and show the syncing dialog`() {
        coEvery { vaultRepository.syncForResult(forced = true) } just awaits
        val viewModel = createViewModel()
        viewModel.trySendAction(VaultAction.SyncClick)
        assertEquals(
            DEFAULT_STATE.copy(
                dialog = VaultState.DialogState.Syncing,
            ),
            viewModel.stateFlow.value,
        )
        coVerify {
            vaultRepository.syncForResult(forced = true)
        }
    }

    @Test
    fun `on SyncClick should show the no network dialog if not connection is available`() {
        val viewModel = createViewModel()
        every {
            networkConnectionManager.isNetworkConnected
        } returns false
        viewModel.trySendAction(VaultAction.SyncClick)
        assertEquals(
            DEFAULT_STATE.copy(
                dialog = VaultState.DialogState.Error(
                    BitwardenString.internet_connection_required_title.asText(),
                    BitwardenString.internet_connection_required_message.asText(),
                ),
            ),
            viewModel.stateFlow.value,
        )
        coVerify(exactly = 0) {
            vaultRepository.syncForResult(forced = true)
        }
    }

    @Test
    fun `on LockClick should call lockVaultForCurrentUser on the VaultRepository`() {
        val viewModel = createViewModel()
        viewModel.trySendAction(VaultAction.LockClick)
        verify {
            vaultRepository.lockVaultForCurrentUser(isUserInitiated = true)
        }
    }

    @Suppress("MaxLineLength")
    @Test
    fun `on VaultFilterTypeSelect should update the selected filter type and re-filter any existing data`() {
        // Update to state with filters and content
        val vaultData = VaultData(
            decryptCipherListResult = createMockDecryptCipherListResult(number = 1),
            collectionViewList = listOf(createMockCollectionView(number = 1)),
            folderViewList = listOf(createMockFolderView(number = 1)),
            sendViewList = listOf(createMockSendView(number = 1)),
        )
        mutableVaultDataStateFlow.tryEmit(
            value = DataState.Loaded(
                data = vaultData,
            ),
        )
        mutableUserStateFlow.value = DEFAULT_USER_STATE
            .copy(
                accounts = listOf(
                    DEFAULT_USER_STATE.accounts[0].copy(
                        organizations = listOf(
                            createMockOrganization(
                                number = 1,
                                id = "testOrganizationId",
                                name = "Test Organization",
                                keyConnectorUrl = null,
                            ),
                        ),
                    ),
                    DEFAULT_USER_STATE.accounts[1],
                ),
            )
        val viewModel = createViewModel()
        val initialState = createMockVaultState(
            viewState = vaultData.toViewState(
                isPremium = true,
                isPremiumTrialActive = false,
                vaultFilterType = VaultFilterType.AllVaults,
                isIconLoadingDisabled = viewModel.stateFlow.value.isIconLoadingDisabled,
                baseIconUrl = viewModel.stateFlow.value.baseIconUrl,
                hasMasterPassword = true,
                restrictItemTypesPolicyOrgIds = emptyList(),
                validTotpIds = emptySet(),
                isNewItemTypesEnabled = false,
            ),
        )
            .copy(
                appBarTitle = BitwardenString.vaults.asText(),
                vaultFilterData = VAULT_FILTER_DATA,
            )
        assertEquals(
            initialState,
            viewModel.stateFlow.value,
        )

        viewModel.trySendAction(VaultAction.VaultFilterTypeSelect(VaultFilterType.MyVault))

        assertEquals(
            initialState.copy(
                vaultFilterData = VAULT_FILTER_DATA.copy(
                    selectedVaultFilterType = VaultFilterType.MyVault,
                ),
                viewState = vaultData.toViewState(
                    isPremium = true,
                    isPremiumTrialActive = false,
                    vaultFilterType = VaultFilterType.MyVault,
                    isIconLoadingDisabled = viewModel.stateFlow.value.isIconLoadingDisabled,
                    baseIconUrl = viewModel.stateFlow.value.baseIconUrl,
                    hasMasterPassword = true,
                    restrictItemTypesPolicyOrgIds = emptyList(),
                    validTotpIds = emptySet(),
                    isNewItemTypesEnabled = false,
                ),
            ),
            viewModel.stateFlow.value,
        )
        verify { vaultRepository.vaultFilterType = VaultFilterType.MyVault }
    }

    @Test
    fun `vaultDataStateFlow Loaded with items should update state to Content`() = runTest {
        mutableVaultDataStateFlow.tryEmit(
            value = DataState.Loaded(
                data = VaultData(
                    decryptCipherListResult = createMockDecryptCipherListResult(
                        number = 1,
                        successes = listOf(
                            createMockCipherListView(
                                number = 1,
                                type = CipherListViewType.Login(
                                    createMockLoginListView(number = 1),
                                ),
                            ),
                            createMockCipherListView(
                                number = 2,
                                type = CipherListViewType.Card(
                                    createMockCardListView(number = 2),
                                ),
                            ),
                            createMockCipherListView(
                                number = 3,
                                type = CipherListViewType.Identity,
                            ),
                            createMockCipherListView(
                                number = 4,
                                type = CipherListViewType.SecureNote,
                            ),
                            createMockCipherListView(
                                number = 5,
                                type = CipherListViewType.SshKey,
                            ),
                        ),
                    ),
                    collectionViewList = listOf(
                        createMockCollectionView(number = 1),
                        createMockCollectionView(number = 2),
                        createMockCollectionView(number = 3),
                        createMockCollectionView(number = 4),
                        createMockCollectionView(number = 5),
                    ),
                    folderViewList = listOf(
                        createMockFolderView(number = 1),
                        createMockFolderView(number = 2),
                        createMockFolderView(number = 3),
                        createMockFolderView(number = 4),
                        createMockFolderView(number = 5),
                    ),
                    sendViewList = listOf(createMockSendView(number = 1)),
                ),
            ),
        )

        val viewModel = createViewModel()

        assertEquals(
            createMockVaultState(
                viewState = VaultState.ViewState.Content(
                    loginItemsCount = 1,
                    cardItemsCount = 1,
                    identityItemsCount = 1,
                    secureNoteItemsCount = 1,
                    favoriteItems = listOf(),
                    folderItems = listOf(
                        VaultState.ViewState.FolderItem(
                            id = "mockId-1",
                            name = "mockName-1".asText(),
                            itemCount = 1,
                        ),
                        VaultState.ViewState.FolderItem(
                            id = "mockId-2",
                            name = "mockName-2".asText(),
                            itemCount = 1,
                        ),
                        VaultState.ViewState.FolderItem(
                            id = "mockId-3",
                            name = "mockName-3".asText(),
                            itemCount = 1,
                        ),
                        VaultState.ViewState.FolderItem(
                            id = "mockId-4",
                            name = "mockName-4".asText(),
                            itemCount = 1,
                        ),
                        VaultState.ViewState.FolderItem(
                            id = "mockId-5",
                            name = "mockName-5".asText(),
                            itemCount = 1,
                        ),
                        VaultState.ViewState.FolderItem(
                            id = null,
                            name = BitwardenString.folder_none.asText(),
                            itemCount = 0,
                        ),
                    ),
                    collectionItems = listOf(
                        VaultState.ViewState.CollectionItem(
                            id = "mockId-1",
                            name = "mockName-1",
                            itemCount = 1,
                        ),
                        VaultState.ViewState.CollectionItem(
                            id = "mockId-2",
                            name = "mockName-2",
                            itemCount = 1,
                        ),
                        VaultState.ViewState.CollectionItem(
                            id = "mockId-3",
                            name = "mockName-3",
                            itemCount = 1,
                        ),
                        VaultState.ViewState.CollectionItem(
                            id = "mockId-4",
                            name = "mockName-4",
                            itemCount = 1,
                        ),
                        VaultState.ViewState.CollectionItem(
                            id = "mockId-5",
                            name = "mockName-5",
                            itemCount = 1,
                        ),
                    ),
                    noFolderItems = listOf(),
                    trashItemsCount = 0,
                    totpItemsCount = 0,
                    itemTypesCount = CipherType.entries.size,
                    sshKeyItemsCount = 1,
                    bankAccountItemsCount = 0,
                    licenseItemsCount = 0,
                    passportItemsCount = 0,
                    archivedItemsCount = 0,
                    archiveSubText = null,
                    archiveEndIcon = null,
                    showCardGroup = true,
                    showBankAccountGroup = false,
                    showLicenseGroup = false,
                    showPassportGroup = false,
                    isPremiumTrialActive = false,
                ),
            ),
            viewModel.stateFlow.value,
        )
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    @Suppress("MaxLineLength")
    @Test
    fun `vaultDataStateFlow Loaded with items when manually syncing with the sync button should update state to Content, show a success Snackbar, and dismiss pull to refresh`() =
        runTest {
            val expectedState = createMockVaultState(
                viewState = VaultState.ViewState.Content(
                    loginItemsCount = 1,
                    cardItemsCount = 0,
                    identityItemsCount = 0,
                    secureNoteItemsCount = 0,
                    favoriteItems = listOf(),
                    folderItems = listOf(),
                    collectionItems = listOf(),
                    noFolderItems = listOf(),
                    trashItemsCount = 0,
                    totpItemsCount = 0,
                    itemTypesCount = CipherType.entries.size,
                    sshKeyItemsCount = 0,
                    bankAccountItemsCount = 0,
                    licenseItemsCount = 0,
                    passportItemsCount = 0,
                    archivedItemsCount = 0,
                    archiveSubText = null,
                    archiveEndIcon = null,
                    showCardGroup = true,
                    showBankAccountGroup = false,
                    showLicenseGroup = false,
                    showPassportGroup = false,
                    isPremiumTrialActive = false,
                ),
            )
            val viewModel = createViewModel()
            viewModel.trySendAction(VaultAction.SyncClick)

            viewModel.eventFlow.test {
                mutableVaultDataStateFlow.tryEmit(
                    value = DataState.Loaded(
                        data = VaultData(
                            decryptCipherListResult = createMockDecryptCipherListResult(
                                number = 1,
                                successes = listOf(createMockCipherListView(number = 1)),
                            ),
                            collectionViewList = emptyList(),
                            folderViewList = emptyList(),
                            sendViewList = emptyList(),
                        ),
                    ),
                )
                // Allow time for state to update
                advanceTimeBy(1500.milliseconds)
                assertEquals(expectedState, viewModel.stateFlow.value)
                assertEquals(
                    VaultEvent.ShowSnackbar(BitwardenString.syncing_complete.asText()),
                    awaitItem(),
                )
                expectNoEvents()
            }
        }

    @Test
    fun `vaultDataStateFlow Loaded with empty items should update state to NoItems`() = runTest {
        mutableVaultDataStateFlow.tryEmit(
            value = DataState.Loaded(
                data = VaultData(
                    decryptCipherListResult = createMockDecryptCipherListResult(
                        number = 1,
                        successes = emptyList(),
                    ),
                    collectionViewList = emptyList(),
                    folderViewList = emptyList(),
                    sendViewList = emptyList(),
                ),
            ),
        )
        val viewModel = createViewModel()
        assertEquals(
            createMockVaultState(viewState = VaultState.ViewState.NoItems),
            viewModel.stateFlow.value,
        )
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    @Suppress("MaxLineLength")
    @Test
    fun `vaultDataStateFlow Loaded with empty items when manually syncing with the sync button should update state to NoItems, show a success Snackbar, and dismiss pull to refresh`() =
        runTest {
            val expectedState = createMockVaultState(
                viewState = VaultState.ViewState.NoItems,
            )
            val viewModel = createViewModel()
            viewModel.trySendAction(VaultAction.SyncClick)

            viewModel.eventFlow.test {
                mutableVaultDataStateFlow.value = DataState.Loaded(
                    data = VaultData(
                        decryptCipherListResult = createMockDecryptCipherListResult(
                            number = 1,
                            successes = emptyList(),
                        ),
                        collectionViewList = emptyList(),
                        folderViewList = emptyList(),
                        sendViewList = emptyList(),
                    ),
                )
                // Allow time for state to update
                advanceTimeBy(1500.milliseconds)
                assertEquals(expectedState, viewModel.stateFlow.value)
                assertEquals(
                    VaultEvent.ShowSnackbar(BitwardenString.syncing_complete.asText()),
                    awaitItem(),
                )
                expectNoEvents()
            }
        }

    @Test
    fun `vaultDataStateFlow Pending with items should update state to Content`() {
        mutableVaultDataStateFlow.tryEmit(
            value = DataState.Pending(
                data = VaultData(
                    decryptCipherListResult = createMockDecryptCipherListResult(
                        number = 1,
                        successes = listOf(createMockCipherListView(number = 1)),
                    ),
                    collectionViewList = listOf(createMockCollectionView(number = 1)),
                    folderViewList = listOf(createMockFolderView(number = 1)),
                    sendViewList = listOf(createMockSendView(number = 1)),
                ),
            ),
        )

        val viewModel = createViewModel()

        assertEquals(
            createMockVaultState(
                viewState = VaultState.ViewState.Content(
                    loginItemsCount = 1,
                    cardItemsCount = 0,
                    identityItemsCount = 0,
                    secureNoteItemsCount = 0,
                    favoriteItems = listOf(),
                    folderItems = listOf(
                        VaultState.ViewState.FolderItem(
                            id = "mockId-1",
                            name = "mockName-1".asText(),
                            itemCount = 1,
                        ),
                        VaultState.ViewState.FolderItem(
                            id = null,
                            name = BitwardenString.folder_none.asText(),
                            itemCount = 0,
                        ),
                    ),
                    collectionItems = listOf(
                        VaultState.ViewState.CollectionItem(
                            id = "mockId-1",
                            name = "mockName-1",
                            itemCount = 1,
                        ),
                    ),
                    noFolderItems = listOf(),
                    trashItemsCount = 0,
                    totpItemsCount = 0,
                    itemTypesCount = CipherType.entries.size,
                    sshKeyItemsCount = 0,
                    bankAccountItemsCount = 0,
                    licenseItemsCount = 0,
                    passportItemsCount = 0,
                    archivedItemsCount = 0,
                    archiveSubText = null,
                    archiveEndIcon = null,
                    showCardGroup = true,
                    showBankAccountGroup = false,
                    showLicenseGroup = false,
                    showPassportGroup = false,
                    isPremiumTrialActive = false,
                ),
            ),
            viewModel.stateFlow.value,
        )
    }

    @Test
    fun `vaultDataStateFlow Pending with empty items should update state to NoItems`() = runTest {
        mutableVaultDataStateFlow.tryEmit(
            value = DataState.Pending(
                data = VaultData(
                    decryptCipherListResult = createMockDecryptCipherListResult(
                        number = 1,
                        successes = emptyList(),
                    ),
                    collectionViewList = emptyList(),
                    folderViewList = emptyList(),
                    sendViewList = emptyList(),
                ),
            ),
        )
        val viewModel = createViewModel()
        assertEquals(
            createMockVaultState(viewState = VaultState.ViewState.NoItems),
            viewModel.stateFlow.value,
        )
    }

    @Test
    fun `vaultDataStateFlow Loading should update state to Loading`() = runTest {
        mutableVaultDataStateFlow.tryEmit(value = DataState.Loading)

        val viewModel = createViewModel()

        assertEquals(
            createMockVaultState(viewState = VaultState.ViewState.Loading),
            viewModel.stateFlow.value,
        )
    }

    @Test
    fun `vaultDataStateFlow Error without data should update state to Error`() = runTest {
        mutableVaultDataStateFlow.tryEmit(
            value = DataState.Error(error = IllegalStateException()),
        )

        val viewModel = createViewModel()

        assertEquals(
            createMockVaultState(
                viewState = VaultState.ViewState.Error(
                    message = BitwardenString.vault_sync_failed_description.asText(),
                ),
            ),
            viewModel.stateFlow.value,
        )
    }

    @Suppress("MaxLineLength")
    @Test
    fun `vaultDataStateFlow Error with CookieRedirectException should show user-friendly message`() =
        runTest {
            val message = "Your request was interrupted because " +
                "the app needed to re-authenticate. Please try again."
            mutableVaultDataStateFlow.tryEmit(
                value = DataState.Error(
                    error = CookieRedirectException(hostname = "example.com", message = message),
                ),
            )

            val viewModel = createViewModel()

            assertEquals(
                createMockVaultState(
                    viewState = VaultState.ViewState.Error(
                        message = message.asText(),
                    ),
                ),
                viewModel.stateFlow.value,
            )
        }

    @Suppress("MaxLineLength")
    @Test
    fun `vaultDataStateFlow Error with items should update state to Content and show an error dialog`() =
        runTest {
            mutableVaultDataStateFlow.tryEmit(
                value = DataState.Error(
                    error = IllegalStateException(),
                    data = VaultData(
                        decryptCipherListResult = createMockDecryptCipherListResult(
                            number = 1,
                            successes = listOf(createMockCipherListView(number = 1)),
                        ),
                        collectionViewList = listOf(createMockCollectionView(number = 1)),
                        folderViewList = listOf(createMockFolderView(number = 1)),
                        sendViewList = listOf(createMockSendView(number = 1)),
                    ),
                ),
            )

            val viewModel = createViewModel()

            assertEquals(
                createMockVaultState(
                    viewState = VaultState.ViewState.Content(
                        loginItemsCount = 1,
                        cardItemsCount = 0,
                        identityItemsCount = 0,
                        secureNoteItemsCount = 0,
                        favoriteItems = listOf(),
                        folderItems = listOf(
                            VaultState.ViewState.FolderItem(
                                id = "mockId-1",
                                name = "mockName-1".asText(),
                                itemCount = 1,
                            ),
                            VaultState.ViewState.FolderItem(
                                id = null,
                                name = BitwardenString.folder_none.asText(),
                                itemCount = 0,
                            ),
                        ),
                        collectionItems = listOf(
                            VaultState.ViewState.CollectionItem(
                                id = "mockId-1",
                                name = "mockName-1",
                                itemCount = 1,
                            ),
                        ),
                        noFolderItems = listOf(),
                        trashItemsCount = 0,
                        totpItemsCount = 0,
                        itemTypesCount = CipherType.entries.size,
                        sshKeyItemsCount = 0,
                        bankAccountItemsCount = 0,
                        licenseItemsCount = 0,
                        passportItemsCount = 0,
                        archivedItemsCount = 0,
                        archiveSubText = null,
                        archiveEndIcon = null,
                        showCardGroup = true,
                        showBankAccountGroup = false,
                        showLicenseGroup = false,
                        showPassportGroup = false,
                        isPremiumTrialActive = false,
                    ),
                    dialog = VaultState.DialogState.SyncError(
                        title = BitwardenString.vault_sync_unsuccessful.asText(),
                        message = BitwardenString.vault_sync_failed_description.asText(),
                    ),
                ),
                viewModel.stateFlow.value,
            )
        }

    @Suppress("MaxLineLength")
    @Test
    fun `vaultDataStateFlow Error with CookieRedirectException with items should show user-friendly error dialog`() =
        runTest {
            val message = "Your request was interrupted because " +
                "the app needed to re-authenticate. Please try again."
            mutableVaultDataStateFlow.tryEmit(
                value = DataState.Error(
                    error = CookieRedirectException(hostname = "example.com", message = message),
                    data = VaultData(
                        decryptCipherListResult = createMockDecryptCipherListResult(
                            number = 1,
                            successes = listOf(createMockCipherListView(number = 1)),
                        ),
                        collectionViewList = listOf(createMockCollectionView(number = 1)),
                        folderViewList = listOf(createMockFolderView(number = 1)),
                        sendViewList = listOf(createMockSendView(number = 1)),
                    ),
                ),
            )

            val viewModel = createViewModel()

            assertEquals(
                createMockVaultState(
                    viewState = VaultState.ViewState.Content(
                        loginItemsCount = 1,
                        cardItemsCount = 0,
                        identityItemsCount = 0,
                        secureNoteItemsCount = 0,
                        favoriteItems = listOf(),
                        folderItems = listOf(
                            VaultState.ViewState.FolderItem(
                                id = "mockId-1",
                                name = "mockName-1".asText(),
                                itemCount = 1,
                            ),
                            VaultState.ViewState.FolderItem(
                                id = null,
                                name = BitwardenString.folder_none.asText(),
                                itemCount = 0,
                            ),
                        ),
                        collectionItems = listOf(
                            VaultState.ViewState.CollectionItem(
                                id = "mockId-1",
                                name = "mockName-1",
                                itemCount = 1,
                            ),
                        ),
                        noFolderItems = listOf(),
                        trashItemsCount = 0,
                        totpItemsCount = 0,
                        itemTypesCount = CipherType.entries.size,
                        sshKeyItemsCount = 0,
                        bankAccountItemsCount = 0,
                        licenseItemsCount = 0,
                        passportItemsCount = 0,
                        archivedItemsCount = 0,
                        archiveSubText = null,
                        archiveEndIcon = null,
                        showCardGroup = true,
                        showBankAccountGroup = false,
                        showLicenseGroup = false,
                        showPassportGroup = false,
                        isPremiumTrialActive = false,
                    ),
                    dialog = VaultState.DialogState.SyncError(
                        title = BitwardenString.vault_sync_unsuccessful.asText(),
                        message = (
                            "Your request was interrupted because the app needed to " +
                                "re-authenticate. Please try again."
                            ).asText(),
                    ),
                ),
                viewModel.stateFlow.value,
            )
        }

    @Suppress("MaxLineLength")
    @Test
    fun `vaultDataStateFlow Error with empty items should update state to NoItems and show an error dialog`() =
        runTest {
            mutableVaultDataStateFlow.tryEmit(
                value = DataState.Error(
                    error = IllegalStateException(),
                    data = VaultData(
                        decryptCipherListResult = createMockDecryptCipherListResult(
                            number = 1,
                            successes = emptyList(),
                        ),
                        collectionViewList = emptyList(),
                        folderViewList = emptyList(),
                        sendViewList = emptyList(),
                    ),
                ),
            )
            val viewModel = createViewModel()
            assertEquals(
                createMockVaultState(
                    viewState = VaultState.ViewState.NoItems,
                    dialog = VaultState.DialogState.SyncError(
                        title = BitwardenString.vault_sync_unsuccessful.asText(),
                        message = BitwardenString.vault_sync_failed_description.asText(),
                    ),
                ),
                viewModel.stateFlow.value,
            )
        }

    @Test
    fun `vaultDataStateFlow NoNetwork without data should update state to NoItems`() = runTest {
        mutableVaultDataStateFlow.tryEmit(
            value = DataState.NoNetwork(),
        )

        val viewModel = createViewModel()

        assertEquals(
            createMockVaultState(
                viewState = VaultState.ViewState.NoItems,
            ),
            viewModel.stateFlow.value,
        )
    }

    @Test
    fun `vaultDataStateFlow NoNetwork with items should update state to Content`() =
        runTest {
            mutableVaultDataStateFlow.tryEmit(
                value = DataState.NoNetwork(
                    data = VaultData(
                        decryptCipherListResult = createMockDecryptCipherListResult(
                            number = 1,
                            successes = listOf(createMockCipherListView(number = 1)),
                        ),
                        collectionViewList = listOf(createMockCollectionView(number = 1)),
                        folderViewList = listOf(createMockFolderView(number = 1)),
                        sendViewList = listOf(createMockSendView(number = 1)),
                    ),
                ),
            )

            val viewModel = createViewModel()

            assertEquals(
                createMockVaultState(
                    viewState = VaultState.ViewState.Content(
                        loginItemsCount = 1,
                        cardItemsCount = 0,
                        identityItemsCount = 0,
                        secureNoteItemsCount = 0,
                        favoriteItems = listOf(),
                        folderItems = listOf(
                            VaultState.ViewState.FolderItem(
                                id = "mockId-1",
                                name = "mockName-1".asText(),
                                itemCount = 1,
                            ),
                            VaultState.ViewState.FolderItem(
                                id = null,
                                name = BitwardenString.folder_none.asText(),
                                itemCount = 0,
                            ),
                        ),
                        collectionItems = listOf(
                            VaultState.ViewState.CollectionItem(
                                id = "mockId-1",
                                name = "mockName-1",
                                itemCount = 1,
                            ),
                        ),
                        noFolderItems = listOf(),
                        trashItemsCount = 0,
                        totpItemsCount = 0,
                        itemTypesCount = CipherType.entries.size,
                        sshKeyItemsCount = 0,
                        bankAccountItemsCount = 0,
                        licenseItemsCount = 0,
                        passportItemsCount = 0,
                        archivedItemsCount = 0,
                        archiveSubText = null,
                        archiveEndIcon = null,
                        showCardGroup = true,
                        showBankAccountGroup = false,
                        showLicenseGroup = false,
                        showPassportGroup = false,
                        isPremiumTrialActive = false,
                    ),
                    dialog = null,
                ),
                viewModel.stateFlow.value,
            )
        }

    @OptIn(ExperimentalCoroutinesApi::class)
    @Test
    fun `SyncClick with a sync error should show SyncError and keep content`() = runTest {
        val vaultData = VaultData(
            decryptCipherListResult = createMockDecryptCipherListResult(
                number = 1,
                successes = listOf(createMockCipherListView(number = 1)),
            ),
            collectionViewList = listOf(createMockCollectionView(number = 1)),
            folderViewList = listOf(createMockFolderView(number = 1)),
            sendViewList = listOf(createMockSendView(number = 1)),
        )
        mutableVaultDataStateFlow.value = DataState.Loaded(data = vaultData)
        coEvery {
            vaultRepository.syncForResult(forced = true)
        } returns SyncVaultDataResult.Error(throwable = Throwable("Fail"))
        val viewModel = createViewModel()
        advanceTimeBy(1500.milliseconds)
        val contentState = viewModel.stateFlow.value

        viewModel.eventFlow.test {
            viewModel.trySendAction(VaultAction.SyncClick)
            mutableVaultDataStateFlow.value = DataState.NoNetwork(data = vaultData)
            advanceTimeBy(1500.milliseconds)
            assertEquals(
                contentState.copy(
                    dialog = VaultState.DialogState.SyncError(
                        title = BitwardenString.vault_sync_unsuccessful.asText(),
                        message = BitwardenString.vault_sync_failed_description.asText(),
                    ),
                ),
                viewModel.stateFlow.value,
            )
            expectNoEvents()
        }
    }

    @Test
    fun `vaultDataStateFlow updates should do nothing when switching accounts`() {
        val viewModel = createViewModel()

        // Ensure we are currently switching accounts
        val initialState = DEFAULT_STATE.copy(isSwitchingAccounts = true)
        switchAccountResult = SwitchAccountResult.AccountSwitched
        val updatedUserId = "lockedUserId"
        viewModel.trySendAction(
            VaultAction.SwitchAccountClick(
                accountSummary = mockk {
                    every { userId } returns updatedUserId
                },
            ),
        )
        assertEquals(
            initialState,
            viewModel.stateFlow.value,
        )

        mutableVaultDataStateFlow.value = DataState.Loaded(
            data = VaultData(
                decryptCipherListResult = createMockDecryptCipherListResult(
                    number = 1,
                    successes = emptyList(),
                ),
                collectionViewList = emptyList(),
                folderViewList = emptyList(),
                sendViewList = emptyList(),
            ),
        )

        assertEquals(
            initialState,
            viewModel.stateFlow.value,
        )
    }

    @Test
    fun `vaultDataStateFlow Loaded should include SSH key vault items`() =
        runTest {
            mutableVaultDataStateFlow.tryEmit(
                value = DataState.Loaded(
                    data = VaultData(
                        decryptCipherListResult = createMockDecryptCipherListResult(
                            number = 1,
                            successes = listOf(
                                createMockCipherListView(number = 1),
                                createMockCipherListView(
                                    number = 1,
                                    type = CipherListViewType.SshKey,
                                ),
                            ),
                        ),
                        collectionViewList = listOf(),
                        folderViewList = listOf(),
                        sendViewList = listOf(),
                    ),
                ),
            )

            val viewModel = createViewModel()

            assertEquals(
                createMockVaultState(
                    viewState = VaultState.ViewState.Content(
                        loginItemsCount = 1,
                        cardItemsCount = 0,
                        identityItemsCount = 0,
                        secureNoteItemsCount = 0,
                        favoriteItems = listOf(),
                        folderItems = listOf(),
                        collectionItems = listOf(),
                        noFolderItems = listOf(),
                        trashItemsCount = 0,
                        totpItemsCount = 0,
                        itemTypesCount = CipherType.entries.size,
                        sshKeyItemsCount = 1,
                        bankAccountItemsCount = 0,
                        licenseItemsCount = 0,
                        passportItemsCount = 0,
                        archivedItemsCount = 0,
                        archiveSubText = null,
                        archiveEndIcon = null,
                        showCardGroup = true,
                        showBankAccountGroup = false,
                        showLicenseGroup = false,
                        showPassportGroup = false,
                        isPremiumTrialActive = false,
                    ),
                ),
                viewModel.stateFlow.value,
            )
        }

    @Test
    fun `VerificationCodesClick should emit NavigateToVerificationCodeScreen`() = runTest {
        val viewModel = createViewModel()
        viewModel.eventFlow.test {
            viewModel.trySendAction(VaultAction.VerificationCodesClick)
            assertEquals(VaultEvent.NavigateToVerificationCodeScreen, awaitItem())
        }
    }

    @Test
    fun `AddItemClick should emit NavigateToAddItemScreen with correct type`() = runTest {
        val viewModel = createViewModel()
        val cipherType = CreateVaultItemType.CARD
        viewModel.eventFlow.test {
            viewModel.trySendAction(VaultAction.AddItemClick(cipherType))
            assertEquals(VaultEvent.NavigateToAddItemScreen(VaultItemCipherType.CARD), awaitItem())
        }
    }

    @Test
    fun `CardGroupClick should emit NavigateToItemListing event with Card type`() = runTest {
        val viewModel = createViewModel()
        viewModel.eventFlow.test {
            viewModel.trySendAction(VaultAction.CardGroupClick)
            assertEquals(
                VaultEvent.NavigateToItemListing(VaultItemListingType.Card),
                awaitItem(),
            )
        }
    }

    @Test
    @Suppress("MaxLineLength")
    fun `FolderClick should emit NavigateToItemListing event for Folder type with correct folder ID`() =
        runTest {
            val viewModel = createViewModel()
            val folderId = "12345"
            val folder = mockk<VaultState.ViewState.FolderItem> {
                every { id } returns folderId
            }
            viewModel.eventFlow.test {
                viewModel.trySendAction(VaultAction.FolderClick(folder))
                assertEquals(
                    VaultEvent.NavigateToItemListing(VaultItemListingType.Folder(folderId)),
                    awaitItem(),
                )
            }
        }

    @Suppress("MaxLineLength")
    @Test
    fun `CollectionClick should emit NavigateToItemListing event with Collection type with the correct collection ID`() =
        runTest {
            val viewModel = createViewModel()
            val collectionId = "12345"
            val collection = mockk<VaultState.ViewState.CollectionItem> {
                every { id } returns collectionId
            }
            viewModel.eventFlow.test {
                viewModel.trySendAction(VaultAction.CollectionClick(collection))
                assertEquals(
                    VaultEvent.NavigateToItemListing(VaultItemListingType.Collection(collectionId)),
                    awaitItem(),
                )
            }
        }

    @Test
    fun `IdentityGroupClick should emit NavigateToItemListing event with Identity type`() =
        runTest {
            val viewModel = createViewModel()
            viewModel.eventFlow.test {
                viewModel.trySendAction(VaultAction.IdentityGroupClick)
                assertEquals(
                    VaultEvent.NavigateToItemListing(VaultItemListingType.Identity),
                    awaitItem(),
                )
            }
        }

    @Test
    fun `LoginGroupClick should emit NavigateToItemListing event with Login type`() = runTest {
        val viewModel = createViewModel()
        viewModel.eventFlow.test {
            viewModel.trySendAction(VaultAction.LoginGroupClick)
            assertEquals(
                VaultEvent.NavigateToItemListing(VaultItemListingType.Login),
                awaitItem(),
            )
        }
    }

    @Test
    fun `PasskeyGroupClick should emit NavigateToItemListing event with Passkey type`() = runTest {
        val viewModel = createViewModel()
        viewModel.eventFlow.test {
            viewModel.trySendAction(VaultAction.PasskeyGroupClick)
            assertEquals(
                VaultEvent.NavigateToItemListing(VaultItemListingType.Passkey),
                awaitItem(),
            )
        }
    }

    @Test
    fun `SearchIconClick should emit NavigateToVaultSearchScreen`() = runTest {
        val viewModel = createViewModel()
        viewModel.eventFlow.test {
            viewModel.trySendAction(VaultAction.SearchIconClick)
            assertEquals(VaultEvent.NavigateToVaultSearchScreen, awaitItem())
        }
    }

    @Test
    fun `SecureNoteGroupClick should emit NavigateToItemListing event with SecureNote type`() =
        runTest {
            val viewModel = createViewModel()
            viewModel.eventFlow.test {
                viewModel.trySendAction(VaultAction.SecureNoteGroupClick)
                assertEquals(
                    VaultEvent.NavigateToItemListing(VaultItemListingType.SecureNote),
                    awaitItem(),
                )
            }
        }

    @Test
    fun `SshKeyGroupClick should emit NavigateToItemListing event with SshKey type`() = runTest {
        val viewModel = createViewModel()
        viewModel.eventFlow.test {
            viewModel.trySendAction(VaultAction.SshKeyGroupClick)
            assertEquals(
                VaultEvent.NavigateToItemListing(VaultItemListingType.SshKey),
                awaitItem(),
            )
        }
    }

    @Test
    fun `BankAccountGroupClick should emit NavigateToItemListing event with BankAccount type`() =
        runTest {
            val viewModel = createViewModel()
            viewModel.eventFlow.test {
                viewModel.trySendAction(VaultAction.BankAccountGroupClick)
                assertEquals(
                    VaultEvent.NavigateToItemListing(VaultItemListingType.BankAccount),
                    awaitItem(),
                )
            }
        }

    @Test
    fun `LicenseGroupClick should emit NavigateToItemListing event with License type`() =
        runTest {
            val viewModel = createViewModel()
            viewModel.eventFlow.test {
                viewModel.trySendAction(VaultAction.LicenseGroupClick)
                assertEquals(
                    VaultEvent.NavigateToItemListing(VaultItemListingType.License),
                    awaitItem(),
                )
            }
        }

    @Test
    fun `PassportGroupClick should emit NavigateToItemListing for Passport types`() =
        runTest {
            val viewModel = createViewModel()
            viewModel.eventFlow.test {
                viewModel.trySendAction(VaultAction.PassportGroupClick)
                assertEquals(
                    VaultEvent.NavigateToItemListing(VaultItemListingType.Passport),
                    awaitItem(),
                )
            }
        }

    @Test
    fun `ArchiveClick with Premium should emit NavigateToItemListing event with Archive type`() =
        runTest {
            val viewModel = createViewModel()
            viewModel.eventFlow.test {
                viewModel.trySendAction(VaultAction.ArchiveClick)
                assertEquals(
                    VaultEvent.NavigateToItemListing(VaultItemListingType.Archive),
                    awaitItem(),
                )
            }
        }

    @Suppress("MaxLineLength")
    @Test
    fun `ArchiveClick without Premium and with archived ciphers should emit NavigateToItemListing event with Archive type`() =
        runTest {
            mutableUserStateFlow.update {
                DEFAULT_USER_STATE.copy(
                    accounts = listOf(
                        DEFAULT_ACTIVE_ACCOUNT.copy(isPremium = false),
                        DEFAULT_INACTIVE_ACCOUNT,
                    ),
                )
            }
            mutableVaultDataStateFlow.update {
                DataState.Loaded(
                    VaultData(
                        decryptCipherListResult = createMockDecryptCipherListResult(
                            number = 1,
                            successes = listOf(
                                createMockCipherListView(number = 1, isArchived = true),
                            ),
                            failures = emptyList(),
                        ),
                        collectionViewList = emptyList(),
                        folderViewList = emptyList(),
                        sendViewList = emptyList(),
                    ),
                )
            }
            val viewModel = createViewModel()
            viewModel.eventFlow.test {
                viewModel.trySendAction(VaultAction.ArchiveClick)
                assertEquals(
                    VaultEvent.NavigateToItemListing(VaultItemListingType.Archive),
                    awaitItem(),
                )
            }
        }

    @Suppress("MaxLineLength")
    @Test
    fun `ArchiveClick without Premium and archived ciphers should display the ArchiveRequiresPremium dialog`() =
        runTest {
            mutableUserStateFlow.update {
                DEFAULT_USER_STATE.copy(
                    accounts = listOf(
                        DEFAULT_ACTIVE_ACCOUNT.copy(isPremium = false),
                        DEFAULT_INACTIVE_ACCOUNT,
                    ),
                )
            }
            mutableVaultDataStateFlow.update {
                DataState.Loaded(
                    VaultData(
                        decryptCipherListResult = createMockDecryptCipherListResult(
                            number = 1,
                            successes = listOf(
                                createMockCipherListView(number = 1, isArchived = false),
                            ),
                            failures = emptyList(),
                        ),
                        collectionViewList = emptyList(),
                        folderViewList = emptyList(),
                        sendViewList = emptyList(),
                    ),
                )
            }
            val viewModel = createViewModel()

            viewModel.trySendAction(VaultAction.ArchiveClick)
            assertEquals(
                DEFAULT_STATE.copy(
                    isPremium = false,
                    dialog = VaultState.DialogState.ArchiveRequiresPremium(
                        isInAppUpgradeAvailable = false,
                    ),
                    viewState = VaultState.ViewState.Content(
                        loginItemsCount = 1,
                        cardItemsCount = 0,
                        identityItemsCount = 0,
                        secureNoteItemsCount = 0,
                        favoriteItems = listOf(),
                        folderItems = listOf(),
                        collectionItems = listOf(),
                        noFolderItems = listOf(),
                        trashItemsCount = 0,
                        totpItemsCount = 0,
                        itemTypesCount = CipherType.entries.size,
                        sshKeyItemsCount = 0,
                        bankAccountItemsCount = 0,
                        licenseItemsCount = 0,
                        passportItemsCount = 0,
                        archivedItemsCount = null,
                        archiveSubText = BitwardenString.premium_subscription_required.asText(),
                        archiveEndIcon = BitwardenDrawable.ic_locked,
                        showCardGroup = true,
                        showBankAccountGroup = false,
                        showLicenseGroup = false,
                        showPassportGroup = false,
                        isPremiumTrialActive = false,
                    ),
                ),
                viewModel.stateFlow.value,
            )
        }

    @Test
    fun `isPremium transitioning from false to true should refresh archive viewState fields`() =
        runTest {
            mutableUserStateFlow.update {
                DEFAULT_USER_STATE.copy(
                    accounts = listOf(
                        DEFAULT_ACTIVE_ACCOUNT.copy(isPremium = false),
                        DEFAULT_INACTIVE_ACCOUNT,
                    ),
                )
            }
            mutableVaultDataStateFlow.update {
                DataState.Loaded(
                    VaultData(
                        decryptCipherListResult = createMockDecryptCipherListResult(
                            number = 1,
                            successes = listOf(
                                createMockCipherListView(number = 1, isArchived = false),
                            ),
                            failures = emptyList(),
                        ),
                        collectionViewList = emptyList(),
                        folderViewList = emptyList(),
                        sendViewList = emptyList(),
                    ),
                )
            }
            val viewModel = createViewModel()

            assertEquals(
                VaultState.ViewState.Content(
                    loginItemsCount = 1,
                    cardItemsCount = 0,
                    identityItemsCount = 0,
                    secureNoteItemsCount = 0,
                    favoriteItems = listOf(),
                    folderItems = listOf(),
                    collectionItems = listOf(),
                    noFolderItems = listOf(),
                    trashItemsCount = 0,
                    totpItemsCount = 0,
                    itemTypesCount = CipherType.entries.size,
                    sshKeyItemsCount = 0,
                    bankAccountItemsCount = 0,
                    licenseItemsCount = 0,
                    passportItemsCount = 0,
                    archivedItemsCount = null,
                    archiveSubText = BitwardenString.premium_subscription_required.asText(),
                    archiveEndIcon = BitwardenDrawable.ic_locked,
                    showCardGroup = true,
                    showBankAccountGroup = false,
                    showLicenseGroup = false,
                    showPassportGroup = false,
                    isPremiumTrialActive = false,
                ),
                viewModel.stateFlow.value.viewState,
            )

            mutableUserStateFlow.update {
                DEFAULT_USER_STATE.copy(
                    accounts = listOf(
                        DEFAULT_ACTIVE_ACCOUNT.copy(isPremium = true),
                        DEFAULT_INACTIVE_ACCOUNT,
                    ),
                )
            }

            assertEquals(
                VaultState.ViewState.Content(
                    loginItemsCount = 1,
                    cardItemsCount = 0,
                    identityItemsCount = 0,
                    secureNoteItemsCount = 0,
                    favoriteItems = listOf(),
                    folderItems = listOf(),
                    collectionItems = listOf(),
                    noFolderItems = listOf(),
                    trashItemsCount = 0,
                    totpItemsCount = 0,
                    itemTypesCount = CipherType.entries.size,
                    sshKeyItemsCount = 0,
                    bankAccountItemsCount = 0,
                    licenseItemsCount = 0,
                    passportItemsCount = 0,
                    archivedItemsCount = 0,
                    archiveSubText = null,
                    archiveEndIcon = null,
                    showCardGroup = true,
                    showBankAccountGroup = false,
                    showLicenseGroup = false,
                    showPassportGroup = false,
                    isPremiumTrialActive = false,
                ),
                viewModel.stateFlow.value.viewState,
            )
        }

    @Test
    fun `TrashClick should emit NavigateToItemListing event with Trash type`() = runTest {
        val viewModel = createViewModel()
        viewModel.eventFlow.test {
            viewModel.trySendAction(VaultAction.TrashClick)
            assertEquals(
                VaultEvent.NavigateToItemListing(VaultItemListingType.Trash),
                awaitItem(),
            )
        }
    }

    @Test
    fun `VaultItemClick should emit NavigateToVaultItem with the correct item ID`() = runTest {
        val viewModel = createViewModel()
        val itemId = "54321"
        val item = mockk<VaultState.ViewState.VaultItem> {
            every { id } returns itemId
            every { type } returns VaultItemCipherType.LOGIN
            every { hasDecryptionError } returns false
        }
        viewModel.eventFlow.test {
            viewModel.trySendAction(VaultAction.VaultItemClick(item))
            assertEquals(
                VaultEvent.NavigateToVaultItem(itemId = itemId, type = VaultItemCipherType.LOGIN),
                awaitItem(),
            )
        }
    }

    @Test
    fun `VaultItemClick should show alert if hasDecryptionError is true`() = runTest {
        val viewModel = createViewModel()
        val itemId = "54321"
        val item = mockk<VaultState.ViewState.VaultItem> {
            every { id } returns itemId
            every { type } returns VaultItemCipherType.LOGIN
            every { hasDecryptionError } returns true
        }

        viewModel.trySendAction(VaultAction.VaultItemClick(item))
        assertEquals(
            DEFAULT_STATE.copy(
                dialog = VaultState.DialogState.CipherDecryptionError(
                    title = BitwardenString.decryption_error.asText(),
                    message = BitwardenString
                        .bitwarden_could_not_decrypt_this_vault_item_description_long.asText(),
                    selectedCipherId = itemId,
                ),
            ),
            viewModel.stateFlow.value,
        )
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    @Suppress("MaxLineLength")
    @Test
    fun `vaultDataStateFlow Loaded with decryption failures should show VaultLoadCipherDecryptionError dialog when hasShownDecryptionFailureAlert is false`() =
        runTest {
            mutableVaultDataStateFlow.value = DataState.Loaded(
                data = VaultData(
                    decryptCipherListResult = createMockDecryptCipherListResult(
                        number = 1,
                        successes = emptyList(),
                        failures = listOf(
                            createMockSdkCipher(number = 1).copy(
                                deletedDate = null,
                            ),
                            createMockSdkCipher(number = 2).copy(
                                archivedDate = null,
                                deletedDate = null,
                            ),
                        ),
                    ),
                    collectionViewList = emptyList(),
                    folderViewList = emptyList(),
                    sendViewList = emptyList(),
                ),
            )
            val viewModel = createViewModel()

            assertEquals(
                createMockVaultState(
                    viewState = VaultState.ViewState.Content(
                        loginItemsCount = 1,
                        cardItemsCount = 0,
                        identityItemsCount = 0,
                        secureNoteItemsCount = 0,
                        favoriteItems = listOf(),
                        folderItems = listOf(),
                        collectionItems = listOf(),
                        noFolderItems = listOf(),
                        trashItemsCount = 0,
                        totpItemsCount = 0,
                        itemTypesCount = CipherType.entries.size,
                        sshKeyItemsCount = 0,
                        bankAccountItemsCount = 0,
                        licenseItemsCount = 0,
                        passportItemsCount = 0,
                        archivedItemsCount = 1,
                        archiveSubText = null,
                        archiveEndIcon = null,
                        showCardGroup = true,
                        showBankAccountGroup = false,
                        showLicenseGroup = false,
                        showPassportGroup = false,
                        isPremiumTrialActive = false,
                    ),
                    dialog = VaultState.DialogState.VaultLoadCipherDecryptionError(
                        title = BitwardenString.decryption_error.asText(),
                        cipherCount = 2,
                    ),
                ).copy(
                    hasShownDecryptionFailureAlert = true,
                    cipherDecryptionFailureIds = persistentListOf(
                        "mockId-1",
                        "mockId-2",
                    ),
                ),
                viewModel.stateFlow.value,
            )
        }

    @OptIn(ExperimentalCoroutinesApi::class)
    @Suppress("MaxLineLength")
    @Test
    fun `vaultDataStateFlow Loaded with decryption failures should not show dialog when hasShownDecryptionFailureAlert is true`() =
        runTest {
            val dataState = DataState.Loaded(
                data = VaultData(
                    decryptCipherListResult = createMockDecryptCipherListResult(number = 1)
                        .copy(
                            failures = listOf(
                                createMockSdkCipher(number = 1).copy(
                                    archivedDate = null,
                                    deletedDate = null,
                                ),
                                createMockSdkCipher(number = 2).copy(
                                    archivedDate = null,
                                    deletedDate = null,
                                ),
                            ),
                        ),
                    collectionViewList = emptyList(),
                    folderViewList = emptyList(),
                    sendViewList = emptyList(),
                ),
            )
            mutableVaultDataStateFlow.value = dataState
            val viewModel = createViewModel()

            // Clear the dialog by dismissing it
            viewModel.trySendAction(VaultAction.DialogDismiss)

            // Emit new data with failures - should not show dialog again
            mutableVaultDataStateFlow.tryEmit(value = dataState)

            // Advance time to allow state updates
            advanceTimeBy(1500.milliseconds)

            assertEquals(
                createMockVaultState(
                    viewState = VaultState.ViewState.Content(
                        loginItemsCount = 3,
                        cardItemsCount = 0,
                        identityItemsCount = 0,
                        secureNoteItemsCount = 0,
                        favoriteItems = listOf(),
                        folderItems = listOf(),
                        collectionItems = listOf(),
                        noFolderItems = listOf(),
                        trashItemsCount = 0,
                        totpItemsCount = 0,
                        itemTypesCount = CipherType.entries.size,
                        sshKeyItemsCount = 0,
                        bankAccountItemsCount = 0,
                        licenseItemsCount = 0,
                        passportItemsCount = 0,
                        archivedItemsCount = 0,
                        archiveSubText = null,
                        archiveEndIcon = null,
                        showCardGroup = true,
                        showBankAccountGroup = false,
                        showLicenseGroup = false,
                        showPassportGroup = false,
                        isPremiumTrialActive = false,
                    ),
                    dialog = null,
                ).copy(
                    hasShownDecryptionFailureAlert = true,
                    cipherDecryptionFailureIds = persistentListOf(
                        "mockId-1",
                        "mockId-2",
                    ),
                ),
                viewModel.stateFlow.value,
            )
        }

    @Test
    fun `TryAgainClick should sync the vault data`() {
        val viewModel = createViewModel()

        viewModel.trySendAction(VaultAction.TryAgainClick)

        coVerify { vaultRepository.syncForResult(forced = true) }
    }

    @Test
    fun `DialogDismiss should clear the active dialog`() {

        mutableVaultDataStateFlow.value = DataState.Error(
            error = IllegalStateException(),
            data = VaultData(
                decryptCipherListResult = createMockDecryptCipherListResult(
                    number = 1,
                    successes = emptyList(),
                ),
                collectionViewList = emptyList(),
                folderViewList = emptyList(),
                sendViewList = emptyList(),
            ),
        )
        val viewModel = createViewModel()
        val initialState = DEFAULT_STATE.copy(
            viewState = VaultState.ViewState.NoItems,
            dialog = VaultState.DialogState.SyncError(
                title = BitwardenString.vault_sync_unsuccessful.asText(),
                message = BitwardenString.vault_sync_failed_description.asText(),
            ),
        )
        assertEquals(
            initialState,
            viewModel.stateFlow.value,
        )

        viewModel.trySendAction(VaultAction.DialogDismiss)

        assertEquals(
            initialState.copy(dialog = null),
            viewModel.stateFlow.value,
        )
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    @Test
    fun `RefreshPull should call vault repository sync`() = runTest {
        val viewModel = createViewModel()
        viewModel.trySendAction(VaultAction.RefreshPull)
        advanceTimeBy(300.milliseconds)
        coVerify(exactly = 1) {
            vaultRepository.syncForResult(forced = false)
        }
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    @Test
    fun `RefreshPull should show network error if no internet connection`() = runTest {
        val viewModel = createViewModel()
        every {
            networkConnectionManager.isNetworkConnected
        } returns false

        viewModel.trySendAction(VaultAction.RefreshPull)
        advanceTimeBy(300.milliseconds)
        assertEquals(
            DEFAULT_STATE.copy(
                isRefreshing = false,
                dialog = VaultState.DialogState.Error(
                    BitwardenString.internet_connection_required_title.asText(),
                    BitwardenString.internet_connection_required_message.asText(),
                ),
            ),
            viewModel.stateFlow.value,
        )
        coVerify(exactly = 0) {
            vaultRepository.syncForResult(forced = false)
        }
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    @Test
    fun `RefreshPull with a sync error should show unsuccessful snackbar`() = runTest {
        val vaultData = VaultData(
            decryptCipherListResult = createMockDecryptCipherListResult(
                number = 1,
                successes = listOf(createMockCipherListView(number = 1)),
            ),
            collectionViewList = listOf(createMockCollectionView(number = 1)),
            folderViewList = listOf(createMockFolderView(number = 1)),
            sendViewList = listOf(createMockSendView(number = 1)),
        )
        mutableVaultDataStateFlow.value = DataState.Loaded(data = vaultData)
        coEvery {
            vaultRepository.syncForResult(forced = false)
        } returns SyncVaultDataResult.Error(throwable = Throwable("Fail"))
        val viewModel = createViewModel()
        advanceTimeBy(1500.milliseconds)
        val contentState = viewModel.stateFlow.value

        viewModel.eventFlow.test {
            viewModel.trySendAction(VaultAction.RefreshPull)
            advanceTimeBy(300.milliseconds)
            assertEquals(
                contentState.copy(isRefreshing = false, dialog = null),
                viewModel.stateFlow.value,
            )
            assertEquals(
                VaultEvent.ShowSnackbar(BitwardenString.vault_sync_unsuccessful.asText()),
                awaitItem(),
            )
            expectNoEvents()
        }
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    @Test
    fun `RefreshPull with a successful sync should show syncing complete`() = runTest {
        val viewModel = createViewModel()
        viewModel.eventFlow.test {
            viewModel.trySendAction(VaultAction.RefreshPull)
            advanceTimeBy(300.milliseconds)
            assertEquals(DEFAULT_STATE.copy(isRefreshing = false), viewModel.stateFlow.value)
            assertEquals(
                VaultEvent.ShowSnackbar(BitwardenString.syncing_complete.asText()),
                awaitItem(),
            )
            expectNoEvents()
        }
    }

    @Test
    fun `PullToRefreshEnableReceive should update isPullToRefreshEnabled`() = runTest {
        val viewModel = createViewModel()

        viewModel.trySendAction(
            VaultAction.Internal.PullToRefreshEnableReceive(isPullToRefreshEnabled = true),
        )

        assertEquals(
            DEFAULT_STATE.copy(isPullToRefreshSettingEnabled = true),
            viewModel.stateFlow.value,
        )
    }

    @Test
    fun `icon loading state updates should update isIconLoadingDisabled`() {
        val viewModel = createViewModel()

        assertFalse(viewModel.stateFlow.value.isIconLoadingDisabled)

        mutableIsIconLoadingDisabledFlow.value = true
        assertTrue(viewModel.stateFlow.value.isIconLoadingDisabled)
    }

    @Test
    fun `OverflowOptionClick Vault CopyNoteClick should call setText on the ClipboardManager`() =
        runTest {
            val notes = "mockNotes-1"
            val viewModel = createViewModel()
            viewModel.trySendAction(
                VaultAction.OverflowOptionClick(
                    ListingItemOverflowAction.VaultAction.CopyNoteClick(
                        cipherId = "mockId-1",
                        requiresPasswordReprompt = false,
                    ),
                ),
            )
            verify(exactly = 1) {
                clipboardManager.setText(
                    text = notes,
                    toastDescriptorOverride = BitwardenString.notes.asText(),
                )
            }
        }

    @Suppress("MaxLineLength")
    @Test
    fun `OverflowOptionClick Vault CopyNoteClick should not call setText on the ClipboardManager when decryption fails`() =
        runTest {
            val cipherId = "cipherId"
            val throwable = Throwable("Decryption failed")
            coEvery {
                vaultRepository.getCipher(cipherId = cipherId)
            } returns GetCipherResult.Failure(error = throwable)

            val viewModel = createViewModel()
            viewModel.trySendAction(
                VaultAction.OverflowOptionClick(
                    ListingItemOverflowAction.VaultAction.CopyNoteClick(
                        cipherId = cipherId,
                        requiresPasswordReprompt = false,
                    ),
                ),
            )
            verify(exactly = 0) {
                clipboardManager.setText(
                    text = any<String>(),
                    toastDescriptorOverride = any<Text>(),
                )
            }
            assertEquals(
                DEFAULT_STATE.copy(
                    dialog = VaultState.DialogState.Error(
                        title = BitwardenString.decryption_error.asText(),
                        message = BitwardenString.failed_to_decrypt_cipher_contact_support.asText(),
                        error = throwable,
                    ),
                ),
                viewModel.stateFlow.value,
            )
        }

    @Suppress("MaxLineLength")
    @Test
    fun `OverflowOptionClick Vault CopyNoteClick should not call setText on the ClipboardManager when cipher is not found`() =
        runTest {
            val cipherId = "cipherId"
            coEvery {
                vaultRepository.getCipher(cipherId = cipherId)
            } returns GetCipherResult.CipherNotFound

            val viewModel = createViewModel()
            viewModel.trySendAction(
                VaultAction.OverflowOptionClick(
                    ListingItemOverflowAction.VaultAction.CopyNoteClick(
                        cipherId = cipherId,
                        requiresPasswordReprompt = false,
                    ),
                ),
            )
            verify(exactly = 0) {
                clipboardManager.setText(
                    text = any<String>(),
                    toastDescriptorOverride = any<Text>(),
                )
            }
            assertEquals(
                DEFAULT_STATE.copy(
                    dialog = VaultState.DialogState.Error(
                        title = BitwardenString.an_error_has_occurred.asText(),
                        message = BitwardenString.generic_error_message.asText(),
                        error = null,
                    ),
                ),
                viewModel.stateFlow.value,
            )
        }

    @Test
    fun `OverflowOptionClick Vault CopyNumberClick should call setText on the ClipboardManager`() =
        runTest {
            val number = "12345-4321-9876-6789"
            val viewModel = createViewModel()
            coEvery {
                vaultRepository.getCipher("mockId-1")
            } returns GetCipherResult.Success(
                createMockCipherView(
                    number = 1,
                    cipherType = CipherType.CARD,
                    card = createMockCardView(number = 1, cardNumber = number),
                ),
            )
            viewModel.trySendAction(
                VaultAction.OverflowOptionClick(
                    ListingItemOverflowAction.VaultAction.CopyNumberClick(
                        cipherId = "mockId-1",
                        requiresPasswordReprompt = true,
                    ),
                ),
            )
            verify(exactly = 1) {
                clipboardManager.setText(
                    text = number,
                    toastDescriptorOverride = BitwardenString.number.asText(),
                )
            }
        }

    @Suppress("MaxLineLength")
    @Test
    fun `OverflowOptionClick Vault CopyNumberClick should not call setText on the ClipboardManager when decryption fails`() =
        runTest {
            val cipherId = "cipherId"
            val throwable = Throwable("Decryption failed")
            coEvery {
                vaultRepository.getCipher(cipherId = cipherId)
            } returns GetCipherResult.Failure(error = throwable)

            val viewModel = createViewModel()
            viewModel.trySendAction(
                VaultAction.OverflowOptionClick(
                    ListingItemOverflowAction.VaultAction.CopyNumberClick(
                        cipherId = cipherId,
                        requiresPasswordReprompt = true,
                    ),
                ),
            )
            verify(exactly = 0) {
                clipboardManager.setText(
                    text = any<String>(),
                    toastDescriptorOverride = any<Text>(),
                )
            }
            assertEquals(
                DEFAULT_STATE.copy(
                    dialog = VaultState.DialogState.Error(
                        title = BitwardenString.decryption_error.asText(),
                        message = BitwardenString.failed_to_decrypt_cipher_contact_support.asText(),
                        error = throwable,
                    ),
                ),
                viewModel.stateFlow.value,
            )
        }

    @Suppress("MaxLineLength")
    @Test
    fun `OverflowOptionClick Vault CopyNumberClick should not call setText on the ClipboardManager when cipher is not found`() =
        runTest {
            val cipherId = "cipherId"
            coEvery {
                vaultRepository.getCipher(cipherId = cipherId)
            } returns GetCipherResult.CipherNotFound

            val viewModel = createViewModel()
            viewModel.trySendAction(
                VaultAction.OverflowOptionClick(
                    ListingItemOverflowAction.VaultAction.CopyNumberClick(
                        cipherId = cipherId,
                        requiresPasswordReprompt = true,
                    ),
                ),
            )
            verify(exactly = 0) {
                clipboardManager.setText(
                    text = any<String>(),
                    toastDescriptorOverride = any<Text>(),
                )
            }
            assertEquals(
                DEFAULT_STATE.copy(
                    dialog = VaultState.DialogState.Error(
                        title = BitwardenString.an_error_has_occurred.asText(),
                        message = BitwardenString.generic_error_message.asText(),
                        error = null,
                    ),
                ),
                viewModel.stateFlow.value,
            )
        }

    @Suppress("MaxLineLength")
    @Test
    fun `OverflowOptionClick Vault CopyAccountNumberClick should call setText on the ClipboardManager`() =
        runTest {
            val accountNumber = "12345678"
            val cipherId = "mockId-1"
            val viewModel = createViewModel()
            coEvery {
                vaultRepository.getCipher(cipherId)
            } returns GetCipherResult.Success(
                createMockCipherView(
                    number = 1,
                    cipherType = CipherType.BANK_ACCOUNT,
                    bankAccount = createMockBankAccountView(
                        number = 1,
                        accountNumber = accountNumber,
                    ),
                ),
            )
            viewModel.trySendAction(
                VaultAction.OverflowOptionClick(
                    ListingItemOverflowAction.VaultAction.CopyAccountNumberClick(
                        cipherId = cipherId,
                        requiresPasswordReprompt = true,
                    ),
                ),
            )
            verify(exactly = 1) {
                clipboardManager.setText(
                    text = accountNumber,
                    toastDescriptorOverride = BitwardenString.account_number.asText(),
                )
            }
        }

    @Suppress("MaxLineLength")
    @Test
    fun `OverflowOptionClick Vault CopyAccountNumberClick should not copy when account number is blank`() =
        runTest {
            val cipherId = "mockId-1"
            val viewModel = createViewModel()
            coEvery {
                vaultRepository.getCipher(cipherId)
            } returns GetCipherResult.Success(
                createMockCipherView(
                    number = 1,
                    cipherType = CipherType.BANK_ACCOUNT,
                    bankAccount = createMockBankAccountView(
                        number = 1,
                        accountNumber = "",
                    ),
                ),
            )
            viewModel.trySendAction(
                VaultAction.OverflowOptionClick(
                    ListingItemOverflowAction.VaultAction.CopyAccountNumberClick(
                        cipherId = cipherId,
                        requiresPasswordReprompt = false,
                    ),
                ),
            )
            verify(exactly = 0) {
                clipboardManager.setText(
                    text = any<String>(),
                    toastDescriptorOverride = any<Text>(),
                )
            }
        }

    @Suppress("MaxLineLength")
    @Test
    fun `OverflowOptionClick Vault CopyRoutingNumberClick should call setText on the ClipboardManager`() =
        runTest {
            val routingNumber = "021000021"
            val cipherId = "mockId-1"
            val viewModel = createViewModel()
            coEvery {
                vaultRepository.getCipher(cipherId)
            } returns GetCipherResult.Success(
                createMockCipherView(
                    number = 1,
                    cipherType = CipherType.BANK_ACCOUNT,
                    bankAccount = createMockBankAccountView(
                        number = 1,
                        routingNumber = routingNumber,
                    ),
                ),
            )
            viewModel.trySendAction(
                VaultAction.OverflowOptionClick(
                    ListingItemOverflowAction.VaultAction.CopyRoutingNumberClick(
                        cipherId = cipherId,
                        requiresPasswordReprompt = true,
                    ),
                ),
            )
            verify(exactly = 1) {
                clipboardManager.setText(
                    text = routingNumber,
                    toastDescriptorOverride = BitwardenString.routing_number.asText(),
                )
            }
        }

    @Suppress("MaxLineLength")
    @Test
    fun `OverflowOptionClick Vault CopyRoutingNumberClick should not copy when routing number is null`() =
        runTest {
            val cipherId = "mockId-1"
            val viewModel = createViewModel()
            coEvery {
                vaultRepository.getCipher(cipherId)
            } returns GetCipherResult.Success(
                createMockCipherView(
                    number = 1,
                    cipherType = CipherType.BANK_ACCOUNT,
                    bankAccount = createMockBankAccountView(
                        number = 1,
                        routingNumber = null,
                    ),
                ),
            )
            viewModel.trySendAction(
                VaultAction.OverflowOptionClick(
                    ListingItemOverflowAction.VaultAction.CopyRoutingNumberClick(
                        cipherId = cipherId,
                        requiresPasswordReprompt = false,
                    ),
                ),
            )
            verify(exactly = 0) {
                clipboardManager.setText(
                    text = any<String>(),
                    toastDescriptorOverride = any<Text>(),
                )
            }
        }

    @Suppress("MaxLineLength")
    @Test
    fun `OverflowOptionClick Vault CopyLicenseNumberClick should call setText on the ClipboardManager`() =
        runTest {
            val licenseNumber = "D123-4567-8901-23"
            val cipherId = "mockId-1"
            val viewModel = createViewModel()
            coEvery {
                vaultRepository.getCipher(cipherId)
            } returns GetCipherResult.Success(
                createMockCipherView(
                    number = 1,
                    cipherType = CipherType.DRIVERS_LICENSE,
                    driversLicense = createMockDriversLicenseView(
                        number = 1,
                        licenseNumber = licenseNumber,
                    ),
                ),
            )
            viewModel.trySendAction(
                VaultAction.OverflowOptionClick(
                    ListingItemOverflowAction.VaultAction.CopyLicenseNumberClick(
                        cipherId = cipherId,
                        requiresPasswordReprompt = true,
                    ),
                ),
            )
            verify(exactly = 1) {
                clipboardManager.setText(
                    text = licenseNumber,
                    toastDescriptorOverride = BitwardenString.license_number.asText(),
                )
            }
        }

    @Suppress("MaxLineLength")
    @Test
    fun `OverflowOptionClick Vault CopyLicenseNumberClick should not copy when license number is null`() =
        runTest {
            val cipherId = "mockId-1"
            val viewModel = createViewModel()
            coEvery {
                vaultRepository.getCipher(cipherId)
            } returns GetCipherResult.Success(
                createMockCipherView(
                    number = 1,
                    cipherType = CipherType.DRIVERS_LICENSE,
                    driversLicense = createMockDriversLicenseView(
                        number = 1,
                        licenseNumber = null,
                    ),
                ),
            )
            viewModel.trySendAction(
                VaultAction.OverflowOptionClick(
                    ListingItemOverflowAction.VaultAction.CopyLicenseNumberClick(
                        cipherId = cipherId,
                        requiresPasswordReprompt = false,
                    ),
                ),
            )
            verify(exactly = 0) {
                clipboardManager.setText(
                    text = any<String>(),
                    toastDescriptorOverride = any<Text>(),
                )
            }
        }

    @Suppress("MaxLineLength")
    @Test
    fun `OverflowOptionClick Vault CopyPassportNumberClick should call setText on the ClipboardManager`() =
        runTest {
            val passportNumber = "P12345678"
            val cipherId = "mockId-1"
            val viewModel = createViewModel()
            coEvery {
                vaultRepository.getCipher(cipherId)
            } returns GetCipherResult.Success(
                createMockCipherView(
                    number = 1,
                    cipherType = CipherType.PASSPORT,
                    passport = createMockPassportView(
                        number = 1,
                        passportNumber = passportNumber,
                    ),
                ),
            )
            viewModel.trySendAction(
                VaultAction.OverflowOptionClick(
                    ListingItemOverflowAction.VaultAction.CopyPassportNumberClick(
                        cipherId = cipherId,
                        requiresPasswordReprompt = true,
                    ),
                ),
            )
            verify(exactly = 1) {
                clipboardManager.setText(
                    text = passportNumber,
                    toastDescriptorOverride = BitwardenString.passport_number.asText(),
                )
            }
        }

    @Suppress("MaxLineLength")
    @Test
    fun `OverflowOptionClick Vault CopyPassportNumberClick should not copy when passport number is null`() =
        runTest {
            val cipherId = "mockId-1"
            val viewModel = createViewModel()
            coEvery {
                vaultRepository.getCipher(cipherId)
            } returns GetCipherResult.Success(
                createMockCipherView(
                    number = 1,
                    cipherType = CipherType.PASSPORT,
                    passport = createMockPassportView(
                        number = 1,
                        passportNumber = null,
                    ),
                ),
            )
            viewModel.trySendAction(
                VaultAction.OverflowOptionClick(
                    ListingItemOverflowAction.VaultAction.CopyPassportNumberClick(
                        cipherId = cipherId,
                        requiresPasswordReprompt = false,
                    ),
                ),
            )
            verify(exactly = 0) {
                clipboardManager.setText(
                    text = any<String>(),
                    toastDescriptorOverride = any<Text>(),
                )
            }
        }

    @Suppress("MaxLineLength")
    @Test
    fun `OverflowOptionClick Vault CopyPasswordClick should call setText on the ClipboardManager`() =
        runTest {
            val password = "mockPassword-1"
            val cipherId = "cipherId"
            val viewModel = createViewModel()
            viewModel.trySendAction(
                VaultAction.OverflowOptionClick(
                    ListingItemOverflowAction.VaultAction.CopyPasswordClick(
                        requiresPasswordReprompt = true,
                        cipherId = cipherId,
                    ),
                ),
            )
            verify(exactly = 1) {
                clipboardManager.setText(
                    text = password,
                    toastDescriptorOverride = BitwardenString.password.asText(),
                )
                organizationEventManager.trackEvent(
                    event = OrganizationEvent.CipherClientCopiedPassword(cipherId = cipherId),
                )
            }
        }

    @Suppress("MaxLineLength")
    @Test
    fun `OverflowOptionClick Vault CopyPasswordClick should not call setText on the ClipboardManager when decryption fails`() =
        runTest {
            val cipherId = "cipherId"
            val throwable = Throwable("Decryption failed")
            coEvery {
                vaultRepository.getCipher(cipherId = cipherId)
            } returns GetCipherResult.Failure(error = throwable)

            val viewModel = createViewModel()
            viewModel.trySendAction(
                VaultAction.OverflowOptionClick(
                    ListingItemOverflowAction.VaultAction.CopyPasswordClick(
                        requiresPasswordReprompt = true,
                        cipherId = cipherId,
                    ),
                ),
            )
            verify(exactly = 0) {
                clipboardManager.setText(
                    text = any<String>(),
                    toastDescriptorOverride = any<Text>(),
                )
                organizationEventManager.trackEvent(event = any())
            }
            assertEquals(
                DEFAULT_STATE.copy(
                    dialog = VaultState.DialogState.Error(
                        title = BitwardenString.decryption_error.asText(),
                        message = BitwardenString.failed_to_decrypt_cipher_contact_support.asText(),
                        error = throwable,
                    ),
                ),
                viewModel.stateFlow.value,
            )
        }

    @Suppress("MaxLineLength")
    @Test
    fun `OverflowOptionClick Vault CopyPasswordClick should not call setText on the ClipboardManager when cipher is not found`() =
        runTest {
            val cipherId = "cipherId"
            coEvery {
                vaultRepository.getCipher(cipherId = cipherId)
            } returns GetCipherResult.CipherNotFound

            val viewModel = createViewModel()
            viewModel.trySendAction(
                VaultAction.OverflowOptionClick(
                    ListingItemOverflowAction.VaultAction.CopyPasswordClick(
                        requiresPasswordReprompt = true,
                        cipherId = cipherId,
                    ),
                ),
            )
            verify(exactly = 0) {
                clipboardManager.setText(
                    text = any<String>(),
                    toastDescriptorOverride = any<Text>(),
                )
                organizationEventManager.trackEvent(event = any())
            }
            assertEquals(
                DEFAULT_STATE.copy(
                    dialog = VaultState.DialogState.Error(
                        title = BitwardenString.an_error_has_occurred.asText(),
                        message = BitwardenString.generic_error_message.asText(),
                        error = null,
                    ),
                ),
                viewModel.stateFlow.value,
            )
        }

    @Suppress("MaxLineLength")
    @Test
    fun `OverflowOptionClick Vault CopyTotpClick with GenerateTotpCode success should call setText on the ClipboardManager`() =
        runTest {
            val totpCode = "totpCode"
            val code = "Code"

            coEvery {
                vaultRepository.generateTotp(totpCode, clock.instant())
            } returns GenerateTotpResult.Success(code, 30)

            val viewModel = createViewModel()
            viewModel.trySendAction(
                VaultAction.OverflowOptionClick(
                    ListingItemOverflowAction.VaultAction.CopyTotpClick(
                        cipherId = totpCode,
                        requiresPasswordReprompt = false,
                    ),
                ),
            )

            verify(exactly = 1) {
                clipboardManager.setText(
                    text = code,
                    toastDescriptorOverride = BitwardenString.totp.asText(),
                )
            }
        }

    @Suppress("MaxLineLength")
    @Test
    fun `OverflowOptionClick Vault CopyTotpClick with GenerateTotpCode failure should not call setText on the ClipboardManager`() =
        runTest {
            val totpCode = "totpCode"

            coEvery {
                vaultRepository.generateTotp(totpCode, clock.instant())
            } returns GenerateTotpResult.Error(error = Throwable("Fail"))

            val viewModel = createViewModel()
            viewModel.trySendAction(
                VaultAction.OverflowOptionClick(
                    ListingItemOverflowAction.VaultAction.CopyTotpClick(
                        cipherId = totpCode,
                        requiresPasswordReprompt = false,
                    ),
                ),
            )

            verify(exactly = 0) {
                clipboardManager.setText(
                    text = any<String>(),
                    toastDescriptorOverride = any<Text>(),
                )
            }
        }

    @Suppress("MaxLineLength")
    @Test
    fun `OverflowOptionClick Vault CopySecurityCodeClick should call setText on the ClipboardManager`() =
        runTest {
            val securityCode = "234"
            val cipherId = "cipherId"
            val viewModel = createViewModel()

            coEvery {
                vaultRepository.getCipher(cipherId = cipherId)
            } returns GetCipherResult.Success(
                createMockCipherView(
                    number = 1,
                    cipherType = CipherType.CARD,
                    card = createMockCardView(number = 1, code = securityCode),
                ),
            )

            viewModel.trySendAction(
                VaultAction.OverflowOptionClick(
                    ListingItemOverflowAction.VaultAction.CopySecurityCodeClick(
                        cipherId = cipherId,
                        requiresPasswordReprompt = true,
                    ),
                ),
            )
            verify(exactly = 1) {
                clipboardManager.setText(
                    text = securityCode,
                    toastDescriptorOverride = BitwardenString.security_code.asText(),
                )
                organizationEventManager.trackEvent(
                    event = OrganizationEvent.CipherClientCopiedCardCode(cipherId = cipherId),
                )
            }
        }

    @Suppress("MaxLineLength")
    @Test
    fun `OverflowOptionClick Vault CopySecurityCodeClick should send DecryptionErrorReceive when decryption fails`() =
        runTest {
            val cipherId = "cipherId"
            val throwable = Throwable("Decryption failed")
            coEvery {
                vaultRepository.getCipher(cipherId = cipherId)
            } returns GetCipherResult.Failure(error = throwable)

            val viewModel = createViewModel()
            viewModel.trySendAction(
                VaultAction.OverflowOptionClick(
                    ListingItemOverflowAction.VaultAction.CopySecurityCodeClick(
                        cipherId = cipherId,
                        requiresPasswordReprompt = true,
                    ),
                ),
            )
            verify(exactly = 0) {
                clipboardManager.setText(
                    text = any<String>(),
                    toastDescriptorOverride = any<Text>(),
                )
                organizationEventManager.trackEvent(event = any())
            }
            assertEquals(
                DEFAULT_STATE.copy(
                    dialog = VaultState.DialogState.Error(
                        title = BitwardenString.decryption_error.asText(),
                        message = BitwardenString.failed_to_decrypt_cipher_contact_support.asText(),
                        error = throwable,
                    ),
                ),
                viewModel.stateFlow.value,
            )
        }

    @Suppress("MaxLineLength")
    @Test
    fun `OverflowOptionClick Vault CopySecurityCodeClick should send DecryptionErrorReceive when cipher is not found`() =
        runTest {
            val cipherId = "cipherId"
            coEvery {
                vaultRepository.getCipher(cipherId = cipherId)
            } returns GetCipherResult.CipherNotFound

            val viewModel = createViewModel()
            viewModel.trySendAction(
                VaultAction.OverflowOptionClick(
                    ListingItemOverflowAction.VaultAction.CopySecurityCodeClick(
                        cipherId = cipherId,
                        requiresPasswordReprompt = true,
                    ),
                ),
            )
            verify(exactly = 0) {
                clipboardManager.setText(
                    text = any<String>(),
                    toastDescriptorOverride = any<Text>(),
                )
                organizationEventManager.trackEvent(event = any())
            }
            assertEquals(
                DEFAULT_STATE.copy(
                    dialog = VaultState.DialogState.Error(
                        title = BitwardenString.an_error_has_occurred.asText(),
                        message = BitwardenString.generic_error_message.asText(),
                        error = null,
                    ),
                ),
                viewModel.stateFlow.value,
            )
        }

    @Suppress("MaxLineLength")
    @Test
    fun `OverflowOptionClick Vault CopyUsernameClick should call setText on the ClipboardManager`() =
        runTest {
            val username = "bitwarden"
            val viewModel = createViewModel()
            viewModel.trySendAction(
                VaultAction.OverflowOptionClick(
                    ListingItemOverflowAction.VaultAction.CopyUsernameClick(
                        username = username,
                    ),
                ),
            )
            verify(exactly = 1) {
                clipboardManager.setText(
                    text = username,
                    toastDescriptorOverride = BitwardenString.username.asText(),
                )
            }
        }

    @Test
    fun `OverflowOptionClick Vault EditClick should emit NavigateToEditVaultItem`() = runTest {
        val cipherId = "cipherId-1234"
        val viewModel = createViewModel()
        viewModel.eventFlow.test {
            viewModel.trySendAction(
                VaultAction.OverflowOptionClick(
                    ListingItemOverflowAction.VaultAction.EditClick(
                        cipherId = cipherId,
                        cipherType = CipherType.LOGIN,
                        requiresPasswordReprompt = true,
                    ),
                ),
            )
            assertEquals(
                VaultEvent.NavigateToEditVaultItem(
                    itemId = cipherId,
                    type = VaultItemCipherType.LOGIN,
                ),
                awaitItem(),
            )
        }
    }

    @Test
    fun `OverflowOptionClick Vault LaunchClick should emit NavigateToUrl`() = runTest {
        val url = "www.test.com"
        val viewModel = createViewModel()
        viewModel.eventFlow.test {
            viewModel.trySendAction(
                VaultAction.OverflowOptionClick(
                    ListingItemOverflowAction.VaultAction.LaunchClick(url = url),
                ),
            )
            assertEquals(VaultEvent.NavigateToUrl(url), awaitItem())
        }
    }

    @Test
    fun `OverflowOptionClick Vault ViewClick without reprompt should emit NavigateToUrl`() =
        runTest {
            val cipherId = "cipherId-9876"
            val viewModel = createViewModel()
            viewModel.eventFlow.test {
                viewModel.trySendAction(
                    VaultAction.OverflowOptionClick(
                        ListingItemOverflowAction.VaultAction.ViewClick(
                            cipherId = cipherId,
                            cipherType = CipherType.LOGIN,
                            requiresPasswordReprompt = false,
                        ),
                    ),
                )
                assertEquals(
                    VaultEvent.NavigateToVaultItem(
                        itemId = cipherId,
                        type = VaultItemCipherType.LOGIN,
                    ),
                    awaitItem(),
                )
            }
        }

    @Suppress("MaxLineLength")
    @Test
    fun `OverflowMasterPasswordRepromptSubmit for a request Error should show a generic error dialog`() =
        runTest {
            val password = "password"
            val error = Throwable("Fail!")
            coEvery {
                authRepository.validatePassword(password = password)
            } returns ValidatePasswordResult.Error(error = error)

            val viewModel = createViewModel()
            viewModel.stateFlow.test {
                assertEquals(
                    DEFAULT_STATE,
                    awaitItem(),
                )

                viewModel.trySendAction(
                    VaultAction.OverflowMasterPasswordRepromptSubmit(
                        overflowAction = ListingItemOverflowAction.VaultAction.CopyPasswordClick(
                            requiresPasswordReprompt = true,
                            cipherId = "cipherId",
                        ),
                        password = password,
                    ),
                )

                assertEquals(
                    DEFAULT_STATE.copy(
                        dialog = VaultState.DialogState.Error(
                            title = BitwardenString.an_error_has_occurred.asText(),
                            message = BitwardenString.generic_error_message.asText(),
                            error = error,
                        ),
                    ),
                    awaitItem(),
                )
            }
        }

    @Suppress("MaxLineLength")
    @Test
    fun `OverflowMasterPasswordRepromptSubmit for a request Success with an invalid password should show an invalid password dialog`() =
        runTest {
            val password = "password"
            coEvery {
                authRepository.validatePassword(password = password)
            } returns ValidatePasswordResult.Success(isValid = false)

            val viewModel = createViewModel()
            viewModel.stateFlow.test {
                assertEquals(
                    DEFAULT_STATE,
                    awaitItem(),
                )

                viewModel.trySendAction(
                    VaultAction.OverflowMasterPasswordRepromptSubmit(
                        overflowAction = ListingItemOverflowAction.VaultAction.CopyPasswordClick(
                            requiresPasswordReprompt = true,
                            cipherId = "cipherId",
                        ),
                        password = password,
                    ),
                )

                assertEquals(
                    DEFAULT_STATE.copy(
                        dialog = VaultState.DialogState.Error(
                            title = BitwardenString.an_error_has_occurred.asText(),
                            message = BitwardenString.invalid_master_password.asText(),
                        ),
                    ),
                    awaitItem(),
                )
            }
        }

    @Suppress("MaxLineLength")
    @Test
    fun `OverflowMasterPasswordRepromptSubmit for a request Success with a valid password should continue the action`() =
        runTest {
            val password = "password"
            val cipherId = "cipherId"
            val cipherView = createMockCipherView(
                number = 1,
                login = createMockLoginView(number = 1, password = password),
            )
            coEvery {
                authRepository.validatePassword(password = password)
            } returns ValidatePasswordResult.Success(isValid = true)
            coEvery {
                vaultRepository.getCipher(cipherId)
            } returns GetCipherResult.Success(cipherView)

            val viewModel = createViewModel()

            viewModel.trySendAction(
                VaultAction.OverflowMasterPasswordRepromptSubmit(
                    overflowAction = ListingItemOverflowAction.VaultAction.CopyPasswordClick(
                        requiresPasswordReprompt = true,
                        cipherId = cipherId,
                    ),
                    password = password,
                ),
            )

            verify(exactly = 1) {
                clipboardManager.setText(
                    text = password,
                    toastDescriptorOverride = BitwardenString.password.asText(),
                )
                organizationEventManager.trackEvent(
                    event = OrganizationEvent.CipherClientCopiedPassword(cipherId = cipherId),
                )
            }
        }

    @Test
    fun `MasterPasswordRepromptSubmit for a request Error should show a generic error dialog`() =
        runTest {
            val password = "password"
            val error = Throwable("Fail!")
            coEvery {
                authRepository.validatePassword(password = password)
            } returns ValidatePasswordResult.Error(error = error)

            val viewModel = createViewModel()
            viewModel.stateFlow.test {
                assertEquals(
                    DEFAULT_STATE,
                    awaitItem(),
                )

                viewModel.trySendAction(
                    VaultAction.MasterPasswordRepromptSubmit(
                        item = VaultState.ViewState.VaultItem.Login(
                            id = "cipherId",
                            name = "name".asText(),
                            shouldShowMasterPasswordReprompt = true,
                            username = null,
                            overflowOptions = persistentListOf(),
                            hasDecryptionError = false,
                        ),
                        password = password,
                    ),
                )

                assertEquals(
                    DEFAULT_STATE.copy(
                        dialog = VaultState.DialogState.Error(
                            title = BitwardenString.an_error_has_occurred.asText(),
                            message = BitwardenString.generic_error_message.asText(),
                            error = error,
                        ),
                    ),
                    awaitItem(),
                )
            }
        }

    @Suppress("MaxLineLength")
    @Test
    fun `MasterPasswordRepromptSubmit for a request Success with an invalid password should show an invalid password dialog`() =
        runTest {
            val password = "password"
            coEvery {
                authRepository.validatePassword(password = password)
            } returns ValidatePasswordResult.Success(isValid = false)

            val viewModel = createViewModel()
            viewModel.stateFlow.test {
                assertEquals(
                    DEFAULT_STATE,
                    awaitItem(),
                )

                viewModel.trySendAction(
                    VaultAction.MasterPasswordRepromptSubmit(
                        item = VaultState.ViewState.VaultItem.Card(
                            id = "cipherId",
                            name = "name".asText(),
                            shouldShowMasterPasswordReprompt = true,
                            overflowOptions = persistentListOf(),
                            hasDecryptionError = false,
                        ),
                        password = password,
                    ),
                )

                assertEquals(
                    DEFAULT_STATE.copy(
                        dialog = VaultState.DialogState.Error(
                            title = BitwardenString.an_error_has_occurred.asText(),
                            message = BitwardenString.invalid_master_password.asText(),
                        ),
                    ),
                    awaitItem(),
                )
            }
        }

    @Suppress("MaxLineLength")
    @Test
    fun `MasterPasswordRepromptSubmit for a request Success with a valid password should continue the action`() =
        runTest {
            val password = "password"
            val item = VaultState.ViewState.VaultItem.Identity(
                id = "cipherId",
                name = "name".asText(),
                shouldShowMasterPasswordReprompt = true,
                fullName = null,
                overflowOptions = persistentListOf(),
                hasDecryptionError = false,
            )
            coEvery {
                authRepository.validatePassword(password = password)
            } returns ValidatePasswordResult.Success(isValid = true)

            val viewModel = createViewModel()

            viewModel.eventFlow.test {
                viewModel.trySendAction(
                    VaultAction.MasterPasswordRepromptSubmit(
                        item = item,
                        password = password,
                    ),
                )
                assertEquals(
                    VaultEvent.NavigateToVaultItem(itemId = item.id, type = item.type),
                    awaitItem(),
                )
            }
        }

    @Test
    fun `when user first time state updates, vault state is updated`() = runTest {
        val viewModel = createViewModel()
        viewModel.stateFlow.test {
            assertEquals(
                DEFAULT_STATE,
                awaitItem(),
            )
            mutableUserStateFlow.value = DEFAULT_USER_STATE.copy(
                accounts = DEFAULT_USER_STATE.accounts.map {
                    it.copy(
                        firstTimeState = DEFAULT_FIRST_TIME_STATE.copy(
                            showImportLoginsCard = false,
                        ),
                    )
                },
            )

            assertEquals(
                DEFAULT_STATE.copy(
                    showImportActionCard = false,
                ),
                awaitItem(),
            )
        }
    }

    @Suppress("MaxLineLength")
    @Test
    fun `DismissActionCardClick with ImportItems should call storeShowImportLogins false and storeShowImportLoginsSettingsBadge true`() {
        val viewModel = createViewModel()
        viewModel.trySendAction(
            VaultAction.DismissActionCardClick(
                VaultState.ActionCardState.ImportItems(isPremiumTrialActive = false),
            ),
        )
        verify(exactly = 1) {
            firstTimeActionManager.storeShowImportLogins(false)
            firstTimeActionManager.storeShowImportLoginsSettingsBadge(true)
        }
    }

    @Suppress("MaxLineLength")
    @Test
    fun `DismissActionCardClick with ImportItems should not call storeShowImportLogins if value is already false`() {
        mutableUserStateFlow.value = DEFAULT_USER_STATE.copy(
            accounts = DEFAULT_USER_STATE.accounts.map {
                it.copy(
                    firstTimeState = DEFAULT_FIRST_TIME_STATE.copy(
                        showImportLoginsCard = false,
                    ),
                )
            },
        )
        val viewModel = createViewModel()
        viewModel.trySendAction(
            VaultAction.DismissActionCardClick(
                VaultState.ActionCardState.ImportItems(isPremiumTrialActive = false),
            ),
        )
        verify(exactly = 1) {
            firstTimeActionManager.storeShowImportLoginsSettingsBadge(true)
        }
        verify(exactly = 0) {
            firstTimeActionManager.storeShowImportLogins(false)
        }
    }

    @Test
    fun `ActionCardClick with ImportItems should emit NavigateToImportLogins`() =
        runTest {
            val viewModel = createViewModel()
            viewModel.eventFlow.test {
                viewModel.trySendAction(
                    VaultAction.ActionCardClick(
                        VaultState.ActionCardState.ImportItems(isPremiumTrialActive = false),
                    ),
                )
                assertEquals(VaultEvent.NavigateToImportLogins, awaitItem())
            }
            verify(exactly = 0) {
                firstTimeActionManager.storeShowImportLogins(false)
            }
        }

    @Test
    fun `ActionCardClick with SetUpAutofill should emit NavigateToSetupAutofill`() = runTest {
        val viewModel = createViewModel()

        viewModel.eventFlow.test {
            viewModel.trySendAction(
                VaultAction.ActionCardClick(VaultState.ActionCardState.SetUpAutofill),
            )
            assertEquals(VaultEvent.NavigateToSetupAutofill, awaitItem())
        }
        // Opening the setup screen must not hide the banner (Scenario F).
        verify(exactly = 0) { autofillPromptManager.snoozeVaultPrompt() }
        verify(exactly = 0) { autofillPromptManager.optOutOfVaultPrompt() }
    }

    @Test
    fun `ActionCardClick with TurnOnBrowserAutofill should emit NavigateToSetupBrowserAutofill`() =
        runTest {
            val viewModel = createViewModel()

            viewModel.eventFlow.test {
                viewModel.trySendAction(
                    VaultAction.ActionCardClick(
                        VaultState.ActionCardState.TurnOnBrowserAutofill(
                            browserPackage = BrowserPackage.CHROME_STABLE,
                        ),
                    ),
                )
                assertEquals(VaultEvent.NavigateToSetupBrowserAutofill, awaitItem())
            }
            verify(exactly = 0) { autofillPromptManager.snoozeVaultPrompt() }
            verify(exactly = 0) { autofillPromptManager.optOutOfVaultPrompt() }
        }

    @Suppress("MaxLineLength")
    @Test
    fun `actionCard should return ImportItems when NoItems is showing and showImportActionCard is true`() {
        val state = createMockVaultState(viewState = VaultState.ViewState.NoItems).copy(
            premiumCard = PremiumCard.NONE,
            showImportActionCard = true,
        )

        assertEquals(
            VaultState.ActionCardState.ImportItems(isPremiumTrialActive = false),
            state.actionCard,
        )
    }

    @Suppress("MaxLineLength")
    @Test
    fun `actionCard should return ImportItems with trial copy when NoItems is showing and the trial is active`() {
        val state = createMockVaultState(viewState = VaultState.ViewState.NoItems).copy(
            premiumCard = PremiumCard.NONE,
            showImportActionCard = true,
            isPremiumTrialActive = true,
        )

        assertEquals(
            VaultState.ActionCardState.ImportItems(isPremiumTrialActive = true),
            state.actionCard,
        )
    }

    @Test
    fun `UserStateReceive should update isPremiumTrialActive from the active account`() =
        runTest {
            val viewModel = createViewModel()
            viewModel.stateFlow.test {
                assertEquals(DEFAULT_STATE, awaitItem())

                mutableUserStateFlow.value = PREMIUM_TRIAL_USER_STATE
                assertEquals(DEFAULT_STATE.copy(isPremiumTrialActive = true), awaitItem())
            }
        }

    @Test
    fun `premiumTrialRowStateFlow updates should update the Premium trial row`() = runTest {
        val viewModel = createViewModel()

        viewModel.stateFlow.test {
            assertEquals(DEFAULT_STATE, awaitItem())

            mutablePremiumTrialRowStateFlow.value = PremiumTrialRowState.Active(daysRemaining = 30)
            assertEquals(
                DEFAULT_STATE.copy(
                    premiumTrialRow = VaultState.PremiumTrialRow(
                        title = BitwardenString.premium_trial.asText(),
                        subtitle = BitwardenPlurals.x_days_left.asPluralsText(
                            quantity = 30,
                            30,
                        ),
                    ),
                ),
                awaitItem(),
            )

            mutablePremiumTrialRowStateFlow.value = PremiumTrialRowState.EndingSoon(
                daysRemaining = 1,
            )
            assertEquals(
                DEFAULT_STATE.copy(
                    premiumTrialRow = VaultState.PremiumTrialRow(
                        title = BitwardenString.premium_trial_ends_soon.asText(),
                        subtitle = BitwardenPlurals.x_days_left.asPluralsText(
                            quantity = 1,
                            1,
                        ),
                    ),
                ),
                awaitItem(),
            )

            mutablePremiumTrialRowStateFlow.value = PremiumTrialRowState.Ended
            assertEquals(
                DEFAULT_STATE.copy(
                    premiumTrialRow = VaultState.PremiumTrialRow(
                        title = BitwardenString.premium_trial_has_ended.asText(),
                        subtitle = null,
                    ),
                ),
                awaitItem(),
            )

            mutablePremiumTrialRowStateFlow.value = PremiumTrialRowState.None
            assertEquals(DEFAULT_STATE, awaitItem())
        }
    }

    @Suppress("MaxLineLength")
    @Test
    fun `FREE_PLAN prompt should show the Free plan dialog after the delay until it is dismissed`() =
        runTest {
            mutablePremiumTrialPromptStateFlow.value = PremiumTrialPrompt.FREE_PLAN
            val viewModel = createViewModelWithScreenResumed()
            assertEquals(DEFAULT_STATE, viewModel.stateFlow.value)
            assertFalse(viewModel.stateFlow.value.isPremiumTrialFreePlanDialogVisible)

            advanceTimeBy(1000.milliseconds)

            assertEquals(
                DEFAULT_STATE.copy(premiumTrialPrompt = PremiumTrialPrompt.FREE_PLAN),
                viewModel.stateFlow.value,
            )
            assertTrue(viewModel.stateFlow.value.isPremiumTrialFreePlanDialogVisible)

            viewModel.trySendAction(VaultAction.PremiumTrialFreePlanDialogDismiss)

            verify(exactly = 1) { premiumTrialManager.markPremiumTrialFreePlanDialogShown() }
            assertEquals(DEFAULT_STATE, viewModel.stateFlow.value)
            assertFalse(viewModel.stateFlow.value.isPremiumTrialFreePlanDialogVisible)
        }

    @Test
    fun `Free plan dialog should not be visible while another dialog is showing`() {
        val state = DEFAULT_STATE.copy(
            premiumTrialPrompt = PremiumTrialPrompt.FREE_PLAN,
            dialog = VaultState.DialogState.Syncing,
        )

        assertFalse(state.isPremiumTrialFreePlanDialogVisible)
        assertTrue(state.copy(dialog = null).isPremiumTrialFreePlanDialogVisible)
    }

    @Test
    fun `PremiumTrialRowClick should emit NavigateToPremiumTrial`() = runTest {
        val viewModel = createViewModel()

        viewModel.eventFlow.test {
            viewModel.trySendAction(VaultAction.PremiumTrialRowClick)
            assertEquals(VaultEvent.NavigateToPremiumTrial, awaitItem())
        }
    }

    @Test
    fun `UserStateReceive should update the Content viewState when isPremiumTrialActive changes`() =
        runTest {
            val vaultData = VaultData(
                decryptCipherListResult = createMockDecryptCipherListResult(
                    number = 1,
                    failures = emptyList(),
                ),
                collectionViewList = emptyList(),
                folderViewList = emptyList(),
                sendViewList = emptyList(),
            )
            mutableVaultDataStateFlow.value = DataState.Loaded(data = vaultData)
            val initialViewState = vaultData.toViewState(
                isPremium = true,
                isPremiumTrialActive = false,
                vaultFilterType = VaultFilterType.AllVaults,
                isIconLoadingDisabled = false,
                baseIconUrl = Environment.Prod.Us.baseIconUrl,
                hasMasterPassword = true,
                restrictItemTypesPolicyOrgIds = emptyList(),
                validTotpIds = emptySet(),
                isNewItemTypesEnabled = false,
            ) as VaultState.ViewState.Content
            val initialState = createMockVaultState(viewState = initialViewState)
            val viewModel = createViewModel()
            assertEquals(initialState, viewModel.stateFlow.value)

            mutableUserStateFlow.value = DEFAULT_USER_STATE.copy(
                accounts = DEFAULT_USER_STATE.accounts.map {
                    it.copy(isPremiumTrialActive = true)
                },
            )

            assertEquals(
                initialState.copy(
                    isPremiumTrialActive = true,
                    viewState = initialViewState.copy(
                        archiveSubText = BitwardenString.included_in_your_trial.asText(),
                        isPremiumTrialActive = true,
                    ),
                ),
                viewModel.stateFlow.value,
            )

            mutableUserStateFlow.value = DEFAULT_USER_STATE

            assertEquals(initialState, viewModel.stateFlow.value)
        }

    @Suppress("MaxLineLength")
    @Test
    fun `vaultDataStateFlow updates with items should set isPremiumTrialActive in the Content viewState`() =
        runTest {
            mutableUserStateFlow.value = DEFAULT_USER_STATE.copy(
                accounts = DEFAULT_USER_STATE.accounts.map {
                    it.copy(isPremiumTrialActive = true)
                },
            )
            val vaultData = VaultData(
                decryptCipherListResult = createMockDecryptCipherListResult(
                    number = 1,
                    failures = emptyList(),
                ),
                collectionViewList = emptyList(),
                folderViewList = emptyList(),
                sendViewList = emptyList(),
            )
            val loadingState = DEFAULT_STATE.copy(isPremiumTrialActive = true)
            val contentState = loadingState.copy(
                viewState = vaultData.toViewState(
                    isPremium = true,
                    isPremiumTrialActive = true,
                    vaultFilterType = VaultFilterType.AllVaults,
                    isIconLoadingDisabled = false,
                    baseIconUrl = Environment.Prod.Us.baseIconUrl,
                    hasMasterPassword = true,
                    restrictItemTypesPolicyOrgIds = emptyList(),
                    validTotpIds = emptySet(),
                    isNewItemTypesEnabled = false,
                ),
            )
            val viewModel = createViewModel()

            listOf(
                DataState.Loaded(data = vaultData) to contentState,
                DataState.Pending(data = vaultData) to contentState,
                DataState.NoNetwork(data = vaultData) to contentState,
                DataState.Error(data = vaultData, error = IllegalStateException()) to
                    contentState.copy(
                        dialog = VaultState.DialogState.SyncError(
                            title = BitwardenString.vault_sync_unsuccessful.asText(),
                            message = BitwardenString.vault_sync_failed_description.asText(),
                        ),
                    ),
            ).forEach { (dataState, expectedState) ->
                mutableVaultDataStateFlow.value = DataState.Loading
                advanceTimeBy(1000.milliseconds)
                assertEquals(loadingState, viewModel.stateFlow.value)

                mutableVaultDataStateFlow.value = dataState
                advanceTimeBy(1000.milliseconds)

                assertEquals(expectedState, viewModel.stateFlow.value)
            }
        }

    @Test
    fun `WELCOME prompt should show the trial welcome after the delay`() =
        runTest {
            emitNoItemsVaultData()
            mutablePremiumTrialLengthDaysFlow.value = 30
            mutablePremiumTrialPromptStateFlow.value = PremiumTrialPrompt.WELCOME
            val viewModel = createViewModelWithScreenResumed()
            assertFalse(viewModel.stateFlow.value.isPremiumTrialWelcomeVisible)

            advanceTimeBy(1000.milliseconds)

            assertEquals(
                NO_ITEMS_STATE.copy(
                    premiumTrialPrompt = PremiumTrialPrompt.WELCOME,
                    premiumTrialLengthDays = 30,
                ),
                viewModel.stateFlow.value,
            )
            assertTrue(viewModel.stateFlow.value.isPremiumTrialWelcomeVisible)

            mutablePremiumTrialLengthDaysFlow.value = 14
            assertEquals(
                NO_ITEMS_STATE.copy(
                    premiumTrialPrompt = PremiumTrialPrompt.WELCOME,
                    premiumTrialLengthDays = 14,
                ),
                viewModel.stateFlow.value,
            )

            mutablePremiumTrialPromptStateFlow.value = PremiumTrialPrompt.NONE
            assertEquals(
                NO_ITEMS_STATE.copy(premiumTrialLengthDays = 14),
                viewModel.stateFlow.value,
            )
        }

    @Test
    fun `trial welcome should be visible once the vault has loaded with items`() = runTest {
        mutableVaultDataStateFlow.value = DataState.Loaded(
            data = VaultData(
                decryptCipherListResult = createMockDecryptCipherListResult(number = 1),
                collectionViewList = emptyList(),
                folderViewList = emptyList(),
                sendViewList = emptyList(),
            ),
        )
        mutablePremiumTrialLengthDaysFlow.value = 30
        mutablePremiumTrialPromptStateFlow.value = PremiumTrialPrompt.WELCOME
        val viewModel = createViewModelWithScreenResumed()

        advanceTimeBy(1000.milliseconds)

        val state = viewModel.stateFlow.value
        assertTrue(state.viewState is VaultState.ViewState.Content)
        assertEquals(
            createMockVaultState(viewState = state.viewState).copy(
                premiumTrialPrompt = PremiumTrialPrompt.WELCOME,
                premiumTrialLengthDays = 30,
            ),
            state,
        )
        assertTrue(state.isPremiumTrialWelcomeVisible)
    }

    @Test
    fun `trial welcome should not be visible while the vault is loading`() = runTest {
        mutablePremiumTrialLengthDaysFlow.value = 30
        mutablePremiumTrialPromptStateFlow.value = PremiumTrialPrompt.WELCOME
        val viewModel = createViewModelWithScreenResumed()

        advanceTimeBy(1000.milliseconds)

        assertEquals(
            DEFAULT_STATE.copy(
                premiumTrialPrompt = PremiumTrialPrompt.WELCOME,
                premiumTrialLengthDays = 30,
            ),
            viewModel.stateFlow.value,
        )
        assertFalse(viewModel.stateFlow.value.isPremiumTrialWelcomeVisible)

        emitNoItemsVaultData()
        advanceTimeBy(1000.milliseconds)

        assertEquals(
            NO_ITEMS_STATE.copy(
                premiumTrialPrompt = PremiumTrialPrompt.WELCOME,
                premiumTrialLengthDays = 30,
            ),
            viewModel.stateFlow.value,
        )
        assertTrue(viewModel.stateFlow.value.isPremiumTrialWelcomeVisible)
    }

    @Test
    fun `trial welcome should not be visible when the vault failed to load`() = runTest {
        mutableVaultDataStateFlow.value = DataState.Error(error = IllegalStateException())
        mutablePremiumTrialLengthDaysFlow.value = 30
        mutablePremiumTrialPromptStateFlow.value = PremiumTrialPrompt.WELCOME
        val viewModel = createViewModelWithScreenResumed()

        advanceTimeBy(1000.milliseconds)

        assertEquals(
            createMockVaultState(
                viewState = VaultState.ViewState.Error(
                    message = BitwardenString.vault_sync_failed_description.asText(),
                ),
            ).copy(
                premiumTrialPrompt = PremiumTrialPrompt.WELCOME,
                premiumTrialLengthDays = 30,
            ),
            viewModel.stateFlow.value,
        )
        assertFalse(viewModel.stateFlow.value.isPremiumTrialWelcomeVisible)
    }

    @Suppress("MaxLineLength")
    @Test
    fun `trial welcome should wait for the browser autofill dialog and show once it is dismissed`() =
        runTest {
            emitNoItemsVaultData()
            mutableAutofillOffBannerFlagFlow.value = false
            every { browserAutofillDialogManager.shouldShowDialog } returns true
            mutablePremiumTrialLengthDaysFlow.value = 30
            mutablePremiumTrialPromptStateFlow.value = PremiumTrialPrompt.WELCOME
            val viewModel = createViewModelWithScreenResumed()

            advanceTimeBy(1000.milliseconds)

            assertEquals(
                NO_ITEMS_STATE.copy(
                    dialog = VaultState.DialogState.ThirdPartyBrowserAutofill(browserCount = 1),
                    premiumTrialPrompt = PremiumTrialPrompt.WELCOME,
                    premiumTrialLengthDays = 30,
                ),
                viewModel.stateFlow.value,
            )
            assertFalse(viewModel.stateFlow.value.isPremiumTrialWelcomeVisible)

            viewModel.trySendAction(VaultAction.DismissThirdPartyAutofillDialogClick)

            assertEquals(
                NO_ITEMS_STATE.copy(
                    premiumTrialPrompt = PremiumTrialPrompt.WELCOME,
                    premiumTrialLengthDays = 30,
                ),
                viewModel.stateFlow.value,
            )
            assertTrue(viewModel.stateFlow.value.isPremiumTrialWelcomeVisible)
        }

    @Test
    fun `PremiumTrialWelcomeDismiss should mark the welcome shown and hide it`() = runTest {
        emitNoItemsVaultData()
        mutablePremiumTrialLengthDaysFlow.value = 30
        mutablePremiumTrialPromptStateFlow.value = PremiumTrialPrompt.WELCOME
        val viewModel = createViewModelWithScreenResumed()
        advanceTimeBy(1000.milliseconds)
        assertTrue(viewModel.stateFlow.value.isPremiumTrialWelcomeVisible)

        viewModel.trySendAction(VaultAction.PremiumTrialWelcomeDismiss)

        verify(exactly = 1) { premiumTrialManager.markPremiumTrialWelcomeShown() }
        assertEquals(NO_ITEMS_STATE.copy(premiumTrialLengthDays = 30), viewModel.stateFlow.value)
    }

    @Test
    fun `the monthly price should be fetched once for a US user shown the last day reminder`() =
        runTest {
            mutableUserStateFlow.value = PREMIUM_TRIAL_USER_STATE
            mutableIsInAppUpgradeAvailableFlow.value = true
            mutablePremiumTrialPromptStateFlow.value = PremiumTrialPrompt.LAST_DAY
            val viewModel = createViewModelWithScreenResumed()
            advanceTimeBy(1000.milliseconds)

            val expectedState = DEFAULT_STATE.copy(
                isPremiumTrialActive = true,
                isInAppUpgradeAvailable = true,
                premiumTrialPrompt = PremiumTrialPrompt.LAST_DAY,
                premiumMonthlyPrice = VaultState.PremiumMonthlyPrice.Available(text = "$1.65"),
            )
            assertEquals(expectedState, viewModel.stateFlow.value)

            // The price is kept when in-app upgrade availability is received again.
            mutableIsInAppUpgradeAvailableFlow.value = false
            mutableIsInAppUpgradeAvailableFlow.value = true
            assertEquals(expectedState, viewModel.stateFlow.value)
            coVerify(exactly = 1) { billingRepository.getPremiumPlanPricing() }
        }

    @Test
    fun `US last day reminder should wait for the price request to finish`() = runTest {
        val pricingResult = CompletableDeferred<PremiumPlanPricingResult>()
        coEvery { billingRepository.getPremiumPlanPricing() } coAnswers { pricingResult.await() }
        mutableIsInAppUpgradeAvailableFlow.value = true
        mutablePremiumTrialPromptStateFlow.value = PremiumTrialPrompt.LAST_DAY
        val viewModel = createViewModelWithScreenResumed()

        advanceTimeBy(1000.milliseconds)

        val pendingState = DEFAULT_STATE.copy(
            isInAppUpgradeAvailable = true,
            premiumTrialPrompt = PremiumTrialPrompt.LAST_DAY,
        )
        assertEquals(pendingState, viewModel.stateFlow.value)
        assertFalse(viewModel.stateFlow.value.isPremiumTrialLastDayDialogVisible)

        pricingResult.complete(PremiumPlanPricingResult.Success(annualPrice = 19.80))

        assertEquals(
            pendingState.copy(
                premiumMonthlyPrice = VaultState.PremiumMonthlyPrice.Available(text = "$1.65"),
            ),
            viewModel.stateFlow.value,
        )
        assertTrue(viewModel.stateFlow.value.isPremiumTrialLastDayDialogVisible)
    }

    @Test
    fun `the monthly price should not be fetched for a Non-US user`() = runTest {
        mutableIsInAppUpgradeAvailableFlow.value = false
        mutablePremiumTrialPromptStateFlow.value = PremiumTrialPrompt.LAST_DAY
        val viewModel = createViewModelWithScreenResumed()
        advanceTimeBy(1000.milliseconds)

        assertEquals(
            DEFAULT_STATE.copy(premiumTrialPrompt = PremiumTrialPrompt.LAST_DAY),
            viewModel.stateFlow.value,
        )
        coVerify(exactly = 0) { billingRepository.getPremiumPlanPricing() }
    }

    @Test
    fun `the monthly price should not be fetched while no reminder shows it`() = runTest {
        mutableIsInAppUpgradeAvailableFlow.value = true
        mutablePremiumUpgradeBannerEligibleFlow.value = PremiumCard.NONE
        val viewModel = createViewModel()
        advanceTimeBy(1000.milliseconds)

        mutablePremiumUpgradeBannerEligibleFlow.value = PremiumCard.UPGRADE

        assertEquals(
            DEFAULT_STATE.copy(isInAppUpgradeAvailable = true, premiumCard = PremiumCard.UPGRADE),
            viewModel.stateFlow.value,
        )
        coVerify(exactly = 0) { billingRepository.getPremiumPlanPricing() }
    }

    @Suppress("MaxLineLength")
    @Test
    fun `a failed price fetch should leave out the price and be retried when the last day reminder is due`() =
        runTest {
            coEvery {
                billingRepository.getPremiumPlanPricing()
            } returns PremiumPlanPricingResult.Error(error = Throwable("Fail"))
            mutableIsInAppUpgradeAvailableFlow.value = true
            mutablePremiumTrialPromptStateFlow.value = PremiumTrialPrompt.LAST_DAY
            val viewModel = createViewModelWithScreenResumed()
            advanceTimeBy(1000.milliseconds)

            val stateWithoutPrice = DEFAULT_STATE.copy(
                isInAppUpgradeAvailable = true,
                premiumTrialPrompt = PremiumTrialPrompt.LAST_DAY,
                premiumMonthlyPrice = VaultState.PremiumMonthlyPrice.Unavailable,
            )
            assertEquals(stateWithoutPrice, viewModel.stateFlow.value)
            assertTrue(viewModel.stateFlow.value.isPremiumTrialLastDayDialogVisible)

            // The reminder waits again while the retry is pending.
            val pricingResult = CompletableDeferred<PremiumPlanPricingResult>()
            coEvery {
                billingRepository.getPremiumPlanPricing()
            } coAnswers { pricingResult.await() }
            mutablePremiumTrialPromptStateFlow.value = PremiumTrialPrompt.NONE
            mutablePremiumTrialPromptStateFlow.value = PremiumTrialPrompt.LAST_DAY
            assertEquals(
                stateWithoutPrice.copy(
                    premiumMonthlyPrice = VaultState.PremiumMonthlyPrice.Pending,
                ),
                viewModel.stateFlow.value,
            )
            assertFalse(viewModel.stateFlow.value.isPremiumTrialLastDayDialogVisible)

            pricingResult.complete(PremiumPlanPricingResult.Success(annualPrice = 19.80))

            assertEquals(
                stateWithoutPrice.copy(
                    premiumMonthlyPrice = VaultState.PremiumMonthlyPrice.Available(text = "$1.65"),
                ),
                viewModel.stateFlow.value,
            )
            coVerify(exactly = 2) { billingRepository.getPremiumPlanPricing() }
        }

    @Test
    fun `a failed price fetch should not be retried when only the trial length changes`() =
        runTest {
            coEvery {
                billingRepository.getPremiumPlanPricing()
            } returns PremiumPlanPricingResult.Error(error = Throwable("Fail"))
            mutableIsInAppUpgradeAvailableFlow.value = true
            mutablePremiumTrialPromptStateFlow.value = PremiumTrialPrompt.LAST_DAY
            val viewModel = createViewModelWithScreenResumed()
            advanceTimeBy(1000.milliseconds)

            mutablePremiumTrialLengthDaysFlow.value = 30

            assertEquals(
                DEFAULT_STATE.copy(
                    isInAppUpgradeAvailable = true,
                    premiumTrialPrompt = PremiumTrialPrompt.LAST_DAY,
                    premiumMonthlyPrice = VaultState.PremiumMonthlyPrice.Unavailable,
                    premiumTrialLengthDays = 30,
                ),
                viewModel.stateFlow.value,
            )
            coVerify(exactly = 1) { billingRepository.getPremiumPlanPricing() }
        }

    @Test
    fun `LAST_DAY prompt should show the last day reminder after the delay`() =
        runTest {
            mutableUserStateFlow.value = PREMIUM_TRIAL_USER_STATE
            mutablePremiumTrialPromptStateFlow.value = PremiumTrialPrompt.LAST_DAY
            val viewModel = createViewModelWithScreenResumed()
            val hiddenState = DEFAULT_STATE.copy(isPremiumTrialActive = true)
            assertEquals(hiddenState, viewModel.stateFlow.value)
            assertFalse(viewModel.stateFlow.value.isPremiumTrialLastDayDialogVisible)

            advanceTimeBy(1000.milliseconds)

            assertEquals(
                hiddenState.copy(premiumTrialPrompt = PremiumTrialPrompt.LAST_DAY),
                viewModel.stateFlow.value,
            )
            assertTrue(viewModel.stateFlow.value.isPremiumTrialLastDayDialogVisible)

            // A purchase or the trial ending hides it.
            mutablePremiumTrialPromptStateFlow.value = PremiumTrialPrompt.NONE
            assertEquals(hiddenState, viewModel.stateFlow.value)
            assertFalse(viewModel.stateFlow.value.isPremiumTrialLastDayDialogVisible)
        }

    @Suppress("MaxLineLength")
    @Test
    fun `last day reminder should wait for the browser autofill dialog and show once it is dismissed`() =
        runTest {
            mutableAutofillOffBannerFlagFlow.value = false
            every { browserAutofillDialogManager.shouldShowDialog } returns true
            mutablePremiumTrialPromptStateFlow.value = PremiumTrialPrompt.LAST_DAY
            val viewModel = createViewModelWithScreenResumed()

            advanceTimeBy(1000.milliseconds)

            val autofillDialogState = DEFAULT_STATE.copy(
                dialog = VaultState.DialogState.ThirdPartyBrowserAutofill(browserCount = 1),
                premiumTrialPrompt = PremiumTrialPrompt.LAST_DAY,
            )
            assertEquals(autofillDialogState, viewModel.stateFlow.value)
            assertFalse(viewModel.stateFlow.value.isPremiumTrialLastDayDialogVisible)

            viewModel.trySendAction(VaultAction.DismissThirdPartyAutofillDialogClick)

            assertEquals(autofillDialogState.copy(dialog = null), viewModel.stateFlow.value)
            assertTrue(viewModel.stateFlow.value.isPremiumTrialLastDayDialogVisible)
        }

    @Test
    fun `trial prompt should wait for the delay to pass after the screen is resumed`() = runTest {
        mutablePremiumTrialPromptStateFlow.value = PremiumTrialPrompt.LAST_DAY
        val viewModel = createViewModel()

        advanceTimeBy(1000.milliseconds)
        assertEquals(DEFAULT_STATE, viewModel.stateFlow.value)

        viewModel.trySendAction(VaultAction.LifecycleResumed)
        advanceTimeBy(550.milliseconds)
        assertEquals(DEFAULT_STATE, viewModel.stateFlow.value)

        advanceTimeBy(1.milliseconds)
        assertEquals(
            DEFAULT_STATE.copy(premiumTrialPrompt = PremiumTrialPrompt.LAST_DAY),
            viewModel.stateFlow.value,
        )
    }

    @Test
    fun `trial prompt should show when the screen is resumed for a search shortcut`() = runTest {
        every {
            specialCircumstanceManager.specialCircumstance
        } returns SpecialCircumstance.SearchShortcut("")
        mutablePremiumTrialPromptStateFlow.value = PremiumTrialPrompt.LAST_DAY
        val viewModel = createViewModelWithScreenResumed()

        advanceTimeBy(1000.milliseconds)

        assertEquals(
            DEFAULT_STATE.copy(premiumTrialPrompt = PremiumTrialPrompt.LAST_DAY),
            viewModel.stateFlow.value,
        )
    }

    @Test
    fun `trial prompt should be collected once when the screen is resumed again`() = runTest {
        mutablePremiumTrialPromptStateFlow.value = PremiumTrialPrompt.LAST_DAY
        val viewModel = createViewModelWithScreenResumed()
        advanceTimeBy(1000.milliseconds)

        viewModel.trySendAction(VaultAction.LifecycleResumed)
        advanceTimeBy(1000.milliseconds)

        assertEquals(1, mutablePremiumTrialPromptStateFlow.subscriptionCount.value)
        assertEquals(
            DEFAULT_STATE.copy(premiumTrialPrompt = PremiumTrialPrompt.LAST_DAY),
            viewModel.stateFlow.value,
        )
    }

    @Test
    fun `last day reminder should not be visible while a dialog is showing`() {
        val state = DEFAULT_STATE.copy(
            premiumTrialPrompt = PremiumTrialPrompt.LAST_DAY,
            dialog = VaultState.DialogState.Syncing,
        )

        assertFalse(state.isPremiumTrialLastDayDialogVisible)
        assertTrue(state.copy(dialog = null).isPremiumTrialLastDayDialogVisible)
    }

    @Suppress("MaxLineLength")
    @Test
    fun `PremiumTrialLastDayDialogDismiss should mark the reminder shown and hide it without navigating`() =
        runTest {
            mutablePremiumTrialPromptStateFlow.value = PremiumTrialPrompt.LAST_DAY
            val viewModel = createViewModelWithScreenResumed()
            advanceTimeBy(1000.milliseconds)
            val shownState = DEFAULT_STATE.copy(premiumTrialPrompt = PremiumTrialPrompt.LAST_DAY)
            assertEquals(shownState, viewModel.stateFlow.value)
            assertTrue(viewModel.stateFlow.value.isPremiumTrialLastDayDialogVisible)

            viewModel.eventFlow.test {
                viewModel.trySendAction(VaultAction.PremiumTrialLastDayDialogDismiss)
                expectNoEvents()
            }

            verify(exactly = 1) { premiumTrialManager.markPremiumTrialLastDayDialogShown() }
            assertEquals(
                shownState.copy(premiumTrialPrompt = PremiumTrialPrompt.NONE),
                viewModel.stateFlow.value,
            )
            assertFalse(viewModel.stateFlow.value.isPremiumTrialLastDayDialogVisible)
        }

    @Suppress("MaxLineLength")
    @Test
    fun `PremiumTrialLastDayDialogKeepPremiumClick should mark the reminder shown and emit NavigateToPremiumCheckout`() =
        runTest {
            mutableIsInAppUpgradeAvailableFlow.value = true
            mutablePremiumTrialPromptStateFlow.value = PremiumTrialPrompt.LAST_DAY
            val viewModel = createViewModelWithScreenResumed()
            advanceTimeBy(1000.milliseconds)
            val shownState = DEFAULT_STATE.copy(
                isInAppUpgradeAvailable = true,
                premiumTrialPrompt = PremiumTrialPrompt.LAST_DAY,
                premiumMonthlyPrice = VaultState.PremiumMonthlyPrice.Available(text = "$1.65"),
            )
            assertEquals(shownState, viewModel.stateFlow.value)

            viewModel.eventFlow.test {
                viewModel.trySendAction(VaultAction.PremiumTrialLastDayDialogKeepPremiumClick)
                assertEquals(VaultEvent.NavigateToPremiumCheckout, awaitItem())
            }

            verify(exactly = 1) { premiumTrialManager.markPremiumTrialLastDayDialogShown() }
            assertEquals(
                shownState.copy(premiumTrialPrompt = PremiumTrialPrompt.NONE),
                viewModel.stateFlow.value,
            )
            assertFalse(viewModel.stateFlow.value.isPremiumTrialLastDayDialogVisible)
        }

    @Test
    fun `buying Premium should clear the last day reminder`() = runTest {
        mutableIsInAppUpgradeAvailableFlow.value = true
        mutablePremiumTrialPromptStateFlow.value = PremiumTrialPrompt.LAST_DAY
        val viewModel = createViewModelWithScreenResumed()
        advanceTimeBy(1000.milliseconds)
        assertEquals(
            DEFAULT_STATE.copy(
                isInAppUpgradeAvailable = true,
                premiumTrialPrompt = PremiumTrialPrompt.LAST_DAY,
                premiumMonthlyPrice = VaultState.PremiumMonthlyPrice.Available(text = "$1.65"),
            ),
            viewModel.stateFlow.value,
        )
        assertTrue(viewModel.stateFlow.value.isPremiumTrialLastDayDialogVisible)

        mutablePremiumTrialPromptStateFlow.value = PremiumTrialPrompt.NONE

        val state = viewModel.stateFlow.value
        assertEquals(
            DEFAULT_STATE.copy(
                isInAppUpgradeAvailable = true,
                premiumMonthlyPrice = VaultState.PremiumMonthlyPrice.Available(text = "$1.65"),
            ),
            state,
        )
        assertFalse(state.isPremiumTrialLastDayDialogVisible)
        assertNull(
            state
                .copy(
                    viewState = DEFAULT_CONTENT_VIEW_STATE,
                    isIntroducingArchiveActionCardDismissed = true,
                )
                .actionCard,
        )
    }

    @Test
    fun `actionCard should return UpgradePremium when NoItems is showing and eligible`() {
        val state = createMockVaultState(viewState = VaultState.ViewState.NoItems).copy(
            premiumCard = PremiumCard.UPGRADE,
            showImportActionCard = true,
        )

        assertEquals(
            VaultState.ActionCardState.UpgradePremium,
            state.actionCard,
        )
    }

    @Test
    fun `actionCard should return PremiumNeedsAttention when NoItems is showing and eligible`() {
        val state = createMockVaultState(viewState = VaultState.ViewState.NoItems).copy(
            premiumCard = PremiumCard.NEEDS_ATTENTION,
            showImportActionCard = true,
        )

        assertEquals(
            VaultState.ActionCardState.PremiumNeedsAttention,
            state.actionCard,
        )
    }

    @Test
    fun `actionCard should return null when NoItems is showing and not eligible for any card`() {
        val state = createMockVaultState(viewState = VaultState.ViewState.NoItems).copy(
            premiumCard = PremiumCard.NONE,
            showImportActionCard = false,
        )

        assertNull(state.actionCard)
    }

    @Test
    fun `actionCard should return null when Loading is showing`() {
        val state = createMockVaultState(viewState = VaultState.ViewState.Loading).copy(
            premiumCard = PremiumCard.UPGRADE,
            showImportActionCard = true,
        )

        assertNull(state.actionCard)
    }

    @Test
    fun `actionCard should return null when Error is showing`() {
        val state = createMockVaultState(
            viewState = VaultState.ViewState.Error(message = "error".asText()),
        ).copy(
            premiumCard = PremiumCard.UPGRADE,
            showImportActionCard = true,
        )

        assertNull(state.actionCard)
    }

    @Test
    fun `when SnackbarRelay flow updates, snackbar is shown`() = runTest {
        val viewModel = createViewModel()
        val expectedSnackbarData = BitwardenSnackbarData(message = "test message".asText())
        viewModel.eventFlow.test {
            mutableSnackbarDataFlow.tryEmit(expectedSnackbarData)
            assertEquals(VaultEvent.ShowSnackbar(expectedSnackbarData), awaitItem())
        }
    }

    @Test
    fun `when PREMIUM_UPGRADED relay emits, snackbar is shown`() =
        runTest {
            val viewModel = createViewModel()
            val expectedSnackbarData = BitwardenSnackbarData(
                message = BitwardenString.upgraded_to_premium.asText(),
            )
            viewModel.eventFlow.test {
                mutableSnackbarDataFlow.tryEmit(expectedSnackbarData)
                assertEquals(
                    VaultEvent.ShowSnackbar(expectedSnackbarData),
                    awaitItem(),
                )
            }
        }

    @Test
    fun `when account switch action is handled, clear snackbar relay buffer should be called`() =
        runTest {
            val viewModel = createViewModel()
            switchAccountResult = SwitchAccountResult.AccountSwitched
            viewModel.trySendAction(
                VaultAction.SwitchAccountClick(
                    accountSummary = mockk {
                        every { userId } returns "updatedUserId"
                    },
                ),
            )
        }

    @Suppress("MaxLineLength")
    @Test
    fun `when LifecycleResumed action is handled, PromptForAppReview is sent if criteria is met`() =
        runTest {
            every { reviewPromptManager.shouldPromptForAppReview() } returns true
            val viewModel = createViewModel()
            viewModel.eventFlow.test {
                viewModel.trySendAction(VaultAction.LifecycleResumed)
                assertEquals(VaultEvent.PromptForAppReview, awaitItem())
            }
        }

    @Suppress("MaxLineLength")
    @Test
    fun `when LifecycleResumed action is handled, PromptForAppReview is not sent if criteria is not met`() =
        runTest {
            every { reviewPromptManager.shouldPromptForAppReview() } returns false
            val viewModel = createViewModel()
            viewModel.eventFlow.test {
                viewModel.trySendAction(VaultAction.LifecycleResumed)
                expectNoEvents()
            }
        }

    @Test
    @Suppress("MaxLineLength")
    fun `init should send NavigateToVerificationCodeScreen when special circumstance is VerificationCodeShortcut`() =
        runTest {
            every {
                specialCircumstanceManager.specialCircumstance
            } returns SpecialCircumstance.VerificationCodeShortcut
            every { specialCircumstanceManager.specialCircumstance = null } just runs
            val viewModel = createViewModel()
            viewModel.eventFlow.test {
                viewModel.trySendAction(VaultAction.LifecycleResumed)
                assertEquals(
                    VaultEvent.NavigateToVerificationCodeScreen, awaitItem(),
                )
            }
            verify { specialCircumstanceManager.specialCircumstance = null }
        }

    @Test
    @Suppress("MaxLineLength")
    fun `init should send NavigateToVaultSearchScreen when special circumstance is SearchShortcut`() =
        runTest {
            every {
                specialCircumstanceManager.specialCircumstance
            } returns SpecialCircumstance.SearchShortcut("")
            every { specialCircumstanceManager.specialCircumstance = null } just runs
            val viewModel = createViewModel()
            viewModel.eventFlow.test {
                viewModel.trySendAction(VaultAction.LifecycleResumed)
                assertEquals(
                    VaultEvent.NavigateToVaultSearchScreen, awaitItem(),
                )
            }
        }

    @Test
    fun `SelectAddItemType action should set dialog state to SelectVaultAddItemType`() {
        val viewModel = createViewModel()
        viewModel.trySendAction(VaultAction.SelectAddItemType)
        val expectedState = DEFAULT_STATE.copy(
            dialog = VaultState.DialogState.SelectVaultAddItemType(
                excludedOptions = persistentListOf(
                    CreateVaultItemType.SSH_KEY,
                    CreateVaultItemType.BANK_ACCOUNT,
                    CreateVaultItemType.LICENSE,
                    CreateVaultItemType.PASSPORT,
                ),
            ),
        )
        assertEquals(
            expectedState,
            viewModel.stateFlow.value,
        )
    }

    @Suppress("MaxLineLength")
    @Test
    fun `SelectAddItemType action should set dialog state to SelectVaultAddItemType accordingly when RESTRICT_ITEM_TYPES is enabled`() =
        runTest {
            val viewModel = createViewModel()
            mutableActivePoliciesFlow.emit(
                listOf(
                    createMockSdkPolicy(
                        organizationId = "Test Organization",
                        id = "testId",
                        type = PolicyType.RESTRICTED_ITEM_TYPES,
                        enabled = true,
                    ),
                ),
            )

            viewModel.trySendAction(VaultAction.SelectAddItemType)
            val expectedState = DEFAULT_STATE.copy(
                dialog = VaultState.DialogState.SelectVaultAddItemType(
                    excludedOptions = persistentListOf(
                        CreateVaultItemType.SSH_KEY,
                        CreateVaultItemType.CARD,
                        CreateVaultItemType.BANK_ACCOUNT,
                        CreateVaultItemType.LICENSE,
                        CreateVaultItemType.PASSPORT,
                    ),
                ),
                restrictItemTypesPolicyOrgIds = listOf("Test Organization"),
            )
            assertEquals(
                expectedState,
                viewModel.stateFlow.value,
            )
        }

    @Suppress("MaxLineLength")
    @Test
    fun `SelectAddItemType action should not exclude bank account, license, or passport when NewItemTypes flag is enabled`() {
        mutableNewItemTypesFlagFlow.value = true
        val viewModel = createViewModel()

        viewModel.trySendAction(VaultAction.SelectAddItemType)

        val expectedState = DEFAULT_STATE.copy(
            dialog = VaultState.DialogState.SelectVaultAddItemType(
                excludedOptions = persistentListOf(CreateVaultItemType.SSH_KEY),
            ),
            isNewItemTypesEnabled = true,
        )
        assertEquals(
            expectedState,
            viewModel.stateFlow.value,
        )
    }

    @Test
    fun `InternetConnectionErrorReceived should show network error if no internet connection`() =
        runTest {
            val viewModel = createViewModel()
            viewModel.trySendAction(VaultAction.Internal.InternetConnectionErrorReceived)
            assertEquals(
                DEFAULT_STATE.copy(
                    isRefreshing = false,
                    dialog = VaultState.DialogState.Error(
                        BitwardenString.internet_connection_required_title.asText(),
                        BitwardenString.internet_connection_required_message.asText(),
                    ),
                ),
                viewModel.stateFlow.value,
            )
        }

    @Test
    fun `DecryptionErrorReceived should show decryption error dialog`() = runTest {
        val viewModel = createViewModel()
        val throwable = Throwable("Decryption failed")
        viewModel.trySendAction(
            VaultAction.Internal.DecryptionErrorReceive(
                title = BitwardenString.decryption_error.asText(),
                message = BitwardenString.failed_to_decrypt_cipher_contact_support.asText(),
                error = throwable,
            ),
        )
        assertEquals(
            DEFAULT_STATE.copy(
                dialog = VaultState.DialogState.Error(
                    title = BitwardenString.decryption_error.asText(),
                    message = BitwardenString.failed_to_decrypt_cipher_contact_support.asText(),
                    error = throwable,
                ),
            ),
            viewModel.stateFlow.value,
        )
    }

    @Test
    @Suppress("MaxLineLength")
    fun `UpdatedKdfToMinimumsReceived with Success should clear dialog and send a ShowSnackbar event`() =
        runTest {
            val viewModel = createViewModel()
            viewModel.eventFlow.test {
                viewModel.trySendAction(
                    action = VaultAction.Internal.UpdatedKdfToMinimumsReceived(
                        result = UpdateKdfMinimumsResult.Success,
                    ),
                )
                assertEquals(
                    DEFAULT_STATE.copy(dialog = null),
                    viewModel.stateFlow.value,
                )
                assertEquals(
                    VaultEvent.ShowSnackbar(BitwardenString.encryption_settings_updated.asText()),
                    awaitItem(),
                )
            }
        }

    @Test
    fun `UpdatedKdfToMinimumsReceived with ActiveAccountNotFound should show error dialog`() =
        runTest {
            val viewModel = createViewModel()
            viewModel.trySendAction(
                action = VaultAction.Internal.UpdatedKdfToMinimumsReceived(
                    result = UpdateKdfMinimumsResult.ActiveAccountNotFound,
                ),
            )
            assertEquals(
                DEFAULT_STATE.copy(
                    dialog = VaultState.DialogState.Error(
                        title = BitwardenString.an_error_has_occurred.asText(),
                        message = BitwardenString
                            .kdf_update_failed_active_account_not_found
                            .asText(),
                    ),
                ),
                viewModel.stateFlow.value,
            )
        }

    @Test
    fun `UpdatedKdfToMinimumsReceived with Error should show error dialog`() = runTest {
        val testError = Exception("Test error")
        val viewModel = createViewModel()
        viewModel.trySendAction(
            action = VaultAction.Internal.UpdatedKdfToMinimumsReceived(
                result = UpdateKdfMinimumsResult.Error(testError),
            ),
        )
        assertEquals(
            DEFAULT_STATE.copy(
                dialog = VaultState.DialogState.Error(
                    title = BitwardenString.an_error_has_occurred.asText(),
                    message = BitwardenString
                        .an_error_occurred_while_trying_to_update_your_kdf_settings
                        .asText(),
                    error = testError,
                ),
            ),
            viewModel.stateFlow.value,
        )
    }

    @Test
    @Suppress("MaxLineLength")
    fun `vaultDataStateFlow Loaded with needsKdfUpdateToMinimums true should show KdfUpdateRequired dialog`() =
        runTest {
            coEvery { authRepository.needsKdfUpdateToMinimums(userId = "activeUserId") } returns true
            mutableVaultDataStateFlow.value = DataState.Loaded(
                data = VaultData(
                    decryptCipherListResult = createMockDecryptCipherListResult(
                        number = 1,
                        successes = listOf(
                            createMockCipherListView(
                                number = 1,
                                type = CipherListViewType.Login(
                                    createMockLoginListView(number = 1),
                                ),
                            ),
                            createMockCipherListView(
                                number = 2,
                                type = CipherListViewType.Login(
                                    createMockLoginListView(number = 2),
                                ),
                            ),
                        ),
                        failures = emptyList(),
                    ),
                    collectionViewList = emptyList(),
                    folderViewList = emptyList(),
                    sendViewList = emptyList(),
                ),
            )
            val viewModel = createViewModel()

            assertEquals(
                createMockVaultState(
                    viewState = VaultState.ViewState.Content(
                        loginItemsCount = 2,
                        cardItemsCount = 0,
                        identityItemsCount = 0,
                        secureNoteItemsCount = 0,
                        favoriteItems = listOf(),
                        folderItems = listOf(),
                        collectionItems = listOf(),
                        noFolderItems = listOf(),
                        trashItemsCount = 0,
                        totpItemsCount = 0,
                        itemTypesCount = CipherType.entries.size,
                        sshKeyItemsCount = 0,
                        bankAccountItemsCount = 0,
                        licenseItemsCount = 0,
                        passportItemsCount = 0,
                        archivedItemsCount = 0,
                        archiveSubText = null,
                        archiveEndIcon = null,
                        showCardGroup = true,
                        showBankAccountGroup = false,
                        showLicenseGroup = false,
                        showPassportGroup = false,
                        isPremiumTrialActive = false,
                    ),
                    dialog = VaultState.DialogState.VaultLoadKdfUpdateRequired(
                        title = BitwardenString.update_your_encryption_settings.asText(),
                        message = BitwardenString
                            .the_new_recommended_encryption_settings_will_improve_your_account_desc_long
                            .asText(),
                    ),
                ),
                viewModel.stateFlow.value,
            )
        }

    @Test
    @Suppress("MaxLineLength")
    fun `vaultDataStateFlow Loaded with needsKdfUpdateToMinimums false should not show KdfUpdateRequired dialog`() =
        runTest {
            coEvery { authRepository.needsKdfUpdateToMinimums(userId = "activeUserId") } returns false
            mutableVaultDataStateFlow.value = DataState.Loaded(
                data = VaultData(
                    decryptCipherListResult = createMockDecryptCipherListResult(
                        number = 1,
                        successes = listOf(
                            createMockCipherListView(
                                number = 1,
                                type = CipherListViewType.Login(
                                    createMockLoginListView(number = 1),
                                ),
                            ),
                            createMockCipherListView(
                                number = 2,
                                type = CipherListViewType.Login(
                                    createMockLoginListView(number = 2),
                                ),
                            ),
                        ),
                        failures = emptyList(),
                    ),
                    collectionViewList = emptyList(),
                    folderViewList = emptyList(),
                    sendViewList = emptyList(),
                ),
            )
            val viewModel = createViewModel()

            assertEquals(
                createMockVaultState(
                    viewState = VaultState.ViewState.Content(
                        loginItemsCount = 2,
                        cardItemsCount = 0,
                        identityItemsCount = 0,
                        secureNoteItemsCount = 0,
                        favoriteItems = listOf(),
                        folderItems = listOf(),
                        collectionItems = listOf(),
                        noFolderItems = listOf(),
                        trashItemsCount = 0,
                        totpItemsCount = 0,
                        itemTypesCount = CipherType.entries.size,
                        sshKeyItemsCount = 0,
                        bankAccountItemsCount = 0,
                        licenseItemsCount = 0,
                        passportItemsCount = 0,
                        archivedItemsCount = 0,
                        archiveSubText = null,
                        archiveEndIcon = null,
                        showCardGroup = true,
                        showBankAccountGroup = false,
                        showLicenseGroup = false,
                        showPassportGroup = false,
                        isPremiumTrialActive = false,
                    ),
                    dialog = null,
                ),
                viewModel.stateFlow.value,
            )
        }

    @Test
    fun `on KdfUpdatePasswordRepromptSubmit should call updateKdfToMinimumsIfNeeded`() = runTest {
        val password = "mock_password"
        coEvery {
            authRepository.updateKdfToMinimumsIfNeeded(
                userId = "activeUserId",
                password = password,
            )
        } returns UpdateKdfMinimumsResult.Success

        val viewModel = createViewModel()

        viewModel.trySendAction(
            action = VaultAction.KdfUpdatePasswordRepromptSubmit(password = password),
        )

        coVerify(exactly = 1) {
            authRepository.updateKdfToMinimumsIfNeeded(
                userId = "activeUserId",
                password = password,
            )
        }
    }

    @Test
    fun `on KdfUpdatePasswordRepromptSubmit with no active user should show an error`() =
        runTest {
            val viewModel = createViewModel()
            mutableUserStateFlow.value = null

            viewModel.trySendAction(
                action = VaultAction.KdfUpdatePasswordRepromptSubmit(password = "mock_password"),
            )

            assertEquals(
                VaultState.DialogState.Error(
                    title = BitwardenString.an_error_has_occurred.asText(),
                    message = BitwardenString.kdf_update_failed_active_account_not_found.asText(),
                    error = null,
                ),
                viewModel.stateFlow.value.dialog,
            )
            coVerify(exactly = 0) {
                authRepository.updateKdfToMinimumsIfNeeded(userId = any(), password = any())
            }
        }

    @Test
    fun `credentialExchangeRegistryManager should register when not fdroid`() = runTest {
        createViewModel()

        coVerify(exactly = 1) {
            credentialExchangeRegistryManager.register()
        }
    }

    @Test
    fun `credentialExchangeRegistryManager should not register when fdroid`() = runTest {
        every { buildInfoManager.isFdroid } returns true
        createViewModel()

        coVerify(exactly = 0) {
            credentialExchangeRegistryManager.register()
        }
    }

    @Test
    fun `vault data loaded with premium user should set validTotpIds from getValidTotpCipherIds`() =
        runTest {
            val validTotpIds = setOf("mockId-1")
            coEvery {
                vaultRepository.getValidTotpCipherIds(isPremium = true, time = clock.instant())
            } returns validTotpIds
            val viewModel = createViewModel()

            viewModel.stateFlow.test {
                assertEquals(DEFAULT_STATE, awaitItem())

                mutableVaultDataStateFlow.tryEmit(
                    DataState.Loaded(
                        VaultData(
                            decryptCipherListResult = createMockDecryptCipherListResult(
                                number = 1,
                                successes = listOf(createMockCipherListView(number = 1)),
                            ),
                            collectionViewList = emptyList(),
                            folderViewList = emptyList(),
                            sendViewList = emptyList(),
                        ),
                    ),
                )

                // Content state with default totpItemsCount (0 from toViewState)
                awaitItem()

                val contentViewState = DEFAULT_CONTENT_VIEW_STATE.copy(
                    itemTypesCount = 8,
                    totpItemsCount = validTotpIds.size,
                    loginItemsCount = 1,
                    archivedItemsCount = 0,
                )
                assertEquals(
                    createMockVaultState(
                        viewState = contentViewState,
                        validTotpIds = validTotpIds.toImmutableSet(),
                    ),
                    awaitItem(),
                )
            }
        }

    @Suppress("MaxLineLength")
    @Test
    fun `vault data loaded with non-premium user should set validTotpIds from getValidTotpCipherIds`() =
        runTest {
            mutableUserStateFlow.update {
                it?.copy(
                    accounts = it.accounts.map { account ->
                        if (account.userId == "activeUserId") {
                            account.copy(isPremium = false)
                        } else {
                            account
                        }
                    },
                )
            }
            val validTotpIds = setOf("mockId-1")
            coEvery {
                vaultRepository.getValidTotpCipherIds(isPremium = false, time = clock.instant())
            } returns validTotpIds

            val viewModel = createViewModel()

            viewModel.stateFlow.test {
                awaitItem() // initial Loading state

                mutableVaultDataStateFlow.tryEmit(
                    DataState.Loaded(
                        VaultData(
                            decryptCipherListResult = createMockDecryptCipherListResult(
                                number = 1,
                                successes = listOf(createMockCipherListView(number = 1)),
                            ),
                            collectionViewList = emptyList(),
                            folderViewList = emptyList(),
                            sendViewList = emptyList(),
                        ),
                    ),
                )

                // Content state with default totpItemsCount (0 from toViewState)
                awaitItem()

                val contentViewState = DEFAULT_CONTENT_VIEW_STATE.copy(
                    itemTypesCount = 8,
                    loginItemsCount = 1,
                    totpItemsCount = validTotpIds.size,
                    archivedItemsCount = null,
                    archiveSubText = BitwardenString.premium_subscription_required.asText(),
                    archiveEndIcon = BitwardenDrawable.ic_locked,
                )
                assertEquals(
                    createMockVaultState(
                        viewState = contentViewState,
                        validTotpIds = validTotpIds.toImmutableSet(),
                    ).copy(isPremium = false),
                    awaitItem(),
                )
            }
        }

    private fun emitNoItemsVaultData() {
        mutableVaultDataStateFlow.value = DataState.Loaded(
            data = VaultData(
                decryptCipherListResult = createMockDecryptCipherListResult(
                    number = 1,
                    successes = emptyList(),
                ),
                collectionViewList = emptyList(),
                folderViewList = emptyList(),
                sendViewList = emptyList(),
            ),
        )
    }

    private fun createViewModelWithScreenResumed(): VaultViewModel =
        createViewModel().apply { trySendAction(VaultAction.LifecycleResumed) }

    private fun createViewModel(): VaultViewModel =
        VaultViewModel(
            authRepository = authRepository,
            environmentRepository = environmentRepository,
            clipboardManager = clipboardManager,
            policyManager = policyManager,
            premiumStateManager = premiumStateManager,
            premiumTrialManager = premiumTrialManager,
            billingRepository = billingRepository,
            clock = clock,
            settingsRepository = settingsRepository,
            vaultRepository = vaultRepository,
            organizationEventManager = organizationEventManager,
            firstTimeActionManager = firstTimeActionManager,
            snackbarRelayManager = snackbarRelayManager,
            reviewPromptManager = reviewPromptManager,
            specialCircumstanceManager = specialCircumstanceManager,
            networkConnectionManager = networkConnectionManager,
            browserAutofillDialogManager = browserAutofillDialogManager,
            autofillPromptManager = autofillPromptManager,
            credentialExchangeRegistryManager = credentialExchangeRegistryManager,
            userNotificationPolicyManager = userNotificationPolicyManager,
            buildInfoManager = buildInfoManager,
            featureFlagManager = featureFlagManager,
        )
}

private val ORGANIZATION_VAULT_FILTER = VaultFilterType.OrganizationVault(
    organizationId = "testOrganizationId",
    organizationName = "Test Organization",
)

private val VAULT_FILTER_DATA = VaultFilterData(
    selectedVaultFilterType = VaultFilterType.AllVaults,
    vaultFilterTypes = listOf(
        VaultFilterType.AllVaults,
        VaultFilterType.MyVault,
        ORGANIZATION_VAULT_FILTER,
    ),
)

private val USER_NOTIFICATION_POLICY_DATA: UserNotificationPolicyData =
    UserNotificationPolicyData(
        organizationId = "mockOrganizationId",
        headerText = "mockHeaderText",
        descriptionText = "mockDescriptionText",
        buttonText = "mockButtonText",
    )

private val POLICY_BANNER: VaultState.PolicyBanner = VaultState.PolicyBanner(
    organizationId = "mockOrganizationId",
    header = "mockHeaderText".asText(),
    message = "mockDescriptionText".asText(),
    buttonText = "mockButtonText".asText(),
)

private val VAULT_POLICY_BANNER_ACTION_CARD: VaultState.ActionCardState.VaultPolicyBanner =
    VaultState.ActionCardState.VaultPolicyBanner(
        organizationId = "mockOrganizationId",
        title = "mockHeaderText".asText(),
        message = "mockDescriptionText".asText(),
        button = "mockButtonText".asText(),
    )

private val DEFAULT_STATE: VaultState =
    createMockVaultState(viewState = VaultState.ViewState.Loading)

private val NO_ITEMS_STATE: VaultState =
    createMockVaultState(viewState = VaultState.ViewState.NoItems)

private val DEFAULT_FIRST_TIME_STATE = FirstTimeState(
    showImportLoginsCard = true,
)

private val DEFAULT_ACTIVE_ACCOUNT = UserState.Account(
    userId = "activeUserId",
    name = "Active User",
    email = "active@bitwarden.com",
    avatarColorHex = "#aa00aa",
    environment = Environment.Prod.Us,
    isPremium = true,
    isPremiumFromSelf = true,
    isLoggedIn = true,
    isVaultUnlocked = true,
    needsPasswordReset = false,
    isBiometricsEnabled = false,
    organizations = emptyList(),
    needsMasterPassword = false,
    trustedDevice = null,
    hasMasterPassword = true,
    isUsingKeyConnector = false,
    onboardingStatus = OnboardingStatus.COMPLETE,
    firstTimeState = DEFAULT_FIRST_TIME_STATE,
    isExportable = true,
    creationDate = Instant.parse("2023-10-01T12:00:00Z"),
)

private val DEFAULT_INACTIVE_ACCOUNT = UserState.Account(
    userId = "lockedUserId",
    name = "Locked User",
    email = "locked@bitwarden.com",
    avatarColorHex = "#00aaaa",
    environment = Environment.Prod.Us,
    isPremium = false,
    isPremiumFromSelf = false,
    isLoggedIn = true,
    isVaultUnlocked = false,
    needsPasswordReset = false,
    isBiometricsEnabled = false,
    organizations = emptyList(),
    needsMasterPassword = false,
    trustedDevice = null,
    hasMasterPassword = true,
    isUsingKeyConnector = false,
    onboardingStatus = OnboardingStatus.COMPLETE,
    firstTimeState = DEFAULT_FIRST_TIME_STATE,
    isExportable = true,
    creationDate = Instant.parse("2023-10-01T12:00:00Z"),
)

private val DEFAULT_USER_STATE = UserState(
    activeUserId = "activeUserId",
    accounts = listOf(
        DEFAULT_ACTIVE_ACCOUNT,
        DEFAULT_INACTIVE_ACCOUNT,
    ),
)

private val PREMIUM_TRIAL_USER_STATE = DEFAULT_USER_STATE.copy(
    accounts = listOf(
        DEFAULT_ACTIVE_ACCOUNT.copy(isPremiumTrialActive = true),
        DEFAULT_INACTIVE_ACCOUNT,
    ),
)

private fun createMockVaultState(
    viewState: VaultState.ViewState,
    dialog: VaultState.DialogState? = null,
    validTotpIds: ImmutableSet<String> = persistentSetOf(),
): VaultState =
    VaultState(
        appBarTitle = BitwardenString.my_vault.asText(),
        avatarColorString = "#aa00aa",
        initials = "AU",
        accountSummaries = persistentListOf(
            AccountSummary(
                userId = "activeUserId",
                name = "Active User",
                email = "active@bitwarden.com",
                avatarColorHex = "#aa00aa",
                environmentLabel = "bitwarden.com",
                isActive = true,
                isLoggedIn = true,
                isVaultUnlocked = true,
            ),
            AccountSummary(
                userId = "lockedUserId",
                name = "Locked User",
                email = "locked@bitwarden.com",
                avatarColorHex = "#00aaaa",
                environmentLabel = "bitwarden.com",
                isActive = false,
                isLoggedIn = true,
                isVaultUnlocked = false,
            ),
        ),
        viewState = viewState,
        dialog = dialog,
        isSwitchingAccounts = false,
        isPremium = true,
        isPremiumTrialActive = false,
        premiumTrialRow = null,
        isInAppUpgradeAvailable = false,
        premiumTrialPrompt = PremiumTrialPrompt.NONE,
        premiumMonthlyPrice = VaultState.PremiumMonthlyPrice.Pending,
        isPullToRefreshSettingEnabled = false,
        baseIconUrl = Environment.Prod.Us.baseIconUrl,
        isIconLoadingDisabled = false,
        hasMasterPassword = true,
        showImportActionCard = true,
        isRefreshing = false,
        flightRecorderSnackBar = null,
        cipherDecryptionFailureIds = persistentListOf(),
        hasShownDecryptionFailureAlert = false,
        restrictItemTypesPolicyOrgIds = emptyList(),
        isIntroducingArchiveActionCardDismissed = false,
        premiumCard = PremiumCard.NONE,
        validTotpIds = validTotpIds.toImmutableSet(),
        policyBanner = null,
    )

private val DEFAULT_CONTENT_VIEW_STATE = VaultState.ViewState.Content(
    itemTypesCount = 0,
    loginItemsCount = 0,
    cardItemsCount = 0,
    identityItemsCount = 0,
    secureNoteItemsCount = 0,
    sshKeyItemsCount = 0,
    bankAccountItemsCount = 0,
    licenseItemsCount = 0,
    passportItemsCount = 0,
    totpItemsCount = 0,
    favoriteItems = emptyList(),
    folderItems = emptyList(),
    noFolderItems = emptyList(),
    collectionItems = emptyList(),
    trashItemsCount = 0,
    archivedItemsCount = null,
    archiveSubText = null,
    archiveEndIcon = null,
    showCardGroup = true,
    showBankAccountGroup = false,
    showLicenseGroup = false,
    showPassportGroup = false,
    isPremiumTrialActive = false,
)
