package com.x8bit.bitwarden.ui.platform.feature.search

import android.net.Uri
import androidx.lifecycle.SavedStateHandle
import app.cash.turbine.test
import app.cash.turbine.turbineScope
import com.bitwarden.core.data.manager.dispatcher.FakeDispatcherManager
import com.bitwarden.core.data.manager.model.FlagKey
import com.bitwarden.core.data.repository.model.DataState
import com.bitwarden.core.data.repository.util.bufferedMutableSharedFlow
import com.bitwarden.data.repository.model.Environment
import com.bitwarden.network.model.SendAccessTypeJson
import com.bitwarden.policies.Policy
import com.bitwarden.policies.PolicyType
import com.bitwarden.send.SendType
import com.bitwarden.ui.platform.base.BaseViewModelTest
import com.bitwarden.ui.platform.components.snackbar.model.BitwardenSnackbarData
import com.bitwarden.ui.platform.manager.snackbar.SnackbarRelayManager
import com.bitwarden.ui.platform.resource.BitwardenString
import com.bitwarden.ui.util.Text
import com.bitwarden.ui.util.asText
import com.bitwarden.ui.util.concat
import com.bitwarden.vault.CipherListView
import com.bitwarden.vault.CipherType
import com.bitwarden.vault.CipherView
import com.bitwarden.vault.LoginUriView
import com.x8bit.bitwarden.data.auth.datasource.disk.model.OnboardingStatus
import com.x8bit.bitwarden.data.auth.repository.AuthRepository
import com.x8bit.bitwarden.data.auth.repository.model.UserState
import com.x8bit.bitwarden.data.auth.repository.model.ValidatePasswordResult
import com.x8bit.bitwarden.data.autofill.accessibility.manager.AccessibilitySelectionManager
import com.x8bit.bitwarden.data.autofill.accessibility.manager.AccessibilitySelectionManagerImpl
import com.x8bit.bitwarden.data.autofill.manager.AutofillSelectionManager
import com.x8bit.bitwarden.data.autofill.manager.AutofillSelectionManagerImpl
import com.x8bit.bitwarden.data.autofill.model.AutofillSelectionData
import com.x8bit.bitwarden.data.billing.manager.PremiumStateManager
import com.x8bit.bitwarden.data.billing.manager.PremiumTrialManager
import com.x8bit.bitwarden.data.billing.repository.model.PremiumTrialState
import com.x8bit.bitwarden.data.platform.manager.FeatureFlagManager
import com.x8bit.bitwarden.data.platform.manager.PolicyManager
import com.x8bit.bitwarden.data.platform.manager.SpecialCircumstanceManager
import com.x8bit.bitwarden.data.platform.manager.SpecialCircumstanceManagerImpl
import com.x8bit.bitwarden.data.platform.manager.clipboard.BitwardenClipboardManager
import com.x8bit.bitwarden.data.platform.manager.event.OrganizationEventManager
import com.x8bit.bitwarden.data.platform.manager.model.EffectiveSendPolicy
import com.x8bit.bitwarden.data.platform.manager.model.FirstTimeState
import com.x8bit.bitwarden.data.platform.manager.model.OrganizationEvent
import com.x8bit.bitwarden.data.platform.manager.model.SpecialCircumstance
import com.x8bit.bitwarden.data.platform.repository.EnvironmentRepository
import com.x8bit.bitwarden.data.platform.repository.SettingsRepository
import com.x8bit.bitwarden.data.vault.datasource.sdk.model.createMockBankAccountView
import com.x8bit.bitwarden.data.vault.datasource.sdk.model.createMockCardView
import com.x8bit.bitwarden.data.vault.datasource.sdk.model.createMockCipherListView
import com.x8bit.bitwarden.data.vault.datasource.sdk.model.createMockCipherView
import com.x8bit.bitwarden.data.vault.datasource.sdk.model.createMockCollectionView
import com.x8bit.bitwarden.data.vault.datasource.sdk.model.createMockDecryptCipherListResult
import com.x8bit.bitwarden.data.vault.datasource.sdk.model.createMockDriversLicenseView
import com.x8bit.bitwarden.data.vault.datasource.sdk.model.createMockFolderView
import com.x8bit.bitwarden.data.vault.datasource.sdk.model.createMockLoginView
import com.x8bit.bitwarden.data.vault.datasource.sdk.model.createMockPassportView
import com.x8bit.bitwarden.data.vault.datasource.sdk.model.createMockSdkFido2CredentialList
import com.x8bit.bitwarden.data.vault.datasource.sdk.model.createMockSdkPolicy
import com.x8bit.bitwarden.data.vault.datasource.sdk.model.createMockSendView
import com.x8bit.bitwarden.data.vault.datasource.sdk.model.createMockUriView
import com.x8bit.bitwarden.data.vault.manager.model.GetCipherResult
import com.x8bit.bitwarden.data.vault.repository.VaultRepository
import com.x8bit.bitwarden.data.vault.repository.model.ArchiveCipherResult
import com.x8bit.bitwarden.data.vault.repository.model.DeleteSendResult
import com.x8bit.bitwarden.data.vault.repository.model.GenerateTotpResult
import com.x8bit.bitwarden.data.vault.repository.model.RemovePasswordSendResult
import com.x8bit.bitwarden.data.vault.repository.model.UnarchiveCipherResult
import com.x8bit.bitwarden.data.vault.repository.model.UpdateCipherResult
import com.x8bit.bitwarden.data.vault.repository.model.VaultData
import com.x8bit.bitwarden.ui.platform.feature.search.model.SearchType
import com.x8bit.bitwarden.ui.platform.feature.search.util.createMockDisplayItemForCipher
import com.x8bit.bitwarden.ui.platform.feature.search.util.filterAndOrganize
import com.x8bit.bitwarden.ui.platform.feature.search.util.toViewState
import com.x8bit.bitwarden.ui.platform.feature.vaultunlocked.VaultUnlockedGraph
import com.x8bit.bitwarden.ui.platform.model.SnackbarRelay
import com.x8bit.bitwarden.ui.tools.feature.send.model.SendItemType
import com.x8bit.bitwarden.ui.vault.feature.itemlisting.model.ListingItemOverflowAction
import com.x8bit.bitwarden.ui.vault.feature.vault.model.VaultFilterType
import com.x8bit.bitwarden.ui.vault.feature.vault.util.toFilteredList
import com.x8bit.bitwarden.ui.vault.model.VaultItemCipherType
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
import kotlinx.collections.immutable.persistentListOf
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import java.time.Clock
import java.time.Instant
import java.time.ZoneOffset

@Suppress("LargeClass")
class SearchViewModelTest : BaseViewModelTest() {

    private val accessibilitySelectionManager: AccessibilitySelectionManager =
        AccessibilitySelectionManagerImpl()
    private val autofillSelectionManager: AutofillSelectionManager =
        AutofillSelectionManagerImpl()

    private val clock: Clock = Clock.fixed(
        Instant.parse("2023-10-27T12:00:00Z"),
        ZoneOffset.UTC,
    )
    private val clipboardManager: BitwardenClipboardManager = mockk {
        every { setText(text = any<String>(), toastDescriptorOverride = any<Text>()) } just runs
    }

    private val mutableActivePoliciesFlow: MutableStateFlow<List<Policy>> =
        MutableStateFlow(emptyList())
    private val mutableEffectiveSendPolicyFlow = MutableStateFlow(DEFAULT_EFFECTIVE_SEND_POLICY)
    private val policyManager: PolicyManager = mockk<PolicyManager> {
        every { getEffectiveSendPolicy() } answers { mutableEffectiveSendPolicyFlow.value }
        every { getEffectiveSendPolicyFlow() } returns mutableEffectiveSendPolicyFlow
        every {
            getActivePolicies(type = PolicyType.ORGANIZATION_DATA_OWNERSHIP)
        } returns emptyList()
        every {
            getActivePoliciesFlow(type = PolicyType.RESTRICTED_ITEM_TYPES)
        } returns mutableActivePoliciesFlow
    }
    private val mutableVaultDataStateFlow =
        MutableStateFlow<DataState<VaultData>>(DataState.Loading)
    private val vaultRepository: VaultRepository = mockk {
        every { vaultFilterType } returns VaultFilterType.AllVaults
        every { vaultDataStateFlow } returns mutableVaultDataStateFlow
        coEvery { getCipher(any()) } returns GetCipherResult.Success(
            createMockCipherView(number = 1, clock = clock),
        )
    }
    private val mutableUserStateFlow = MutableStateFlow<UserState?>(DEFAULT_USER_STATE)
    private val authRepository: AuthRepository = mockk {
        every { userStateFlow } returns mutableUserStateFlow
    }
    private val environmentRepository: EnvironmentRepository = mockk {
        every { environment } returns Environment.Prod.Us
    }
    private val mutableIsIconLoadingDisabledFlow = MutableStateFlow(false)
    private val settingsRepository: SettingsRepository = mockk {
        every { isIconLoadingDisabled } returns false
        every { isIconLoadingDisabledFlow } returns mutableIsIconLoadingDisabledFlow
    }

    private val mockAuthRepository = mockk<AuthRepository>(relaxed = true)
    private val specialCircumstanceManager: SpecialCircumstanceManager =
        SpecialCircumstanceManagerImpl(
            authRepository = mockAuthRepository,
            dispatcherManager = FakeDispatcherManager(),
        )
    private val organizationEventManager = mockk<OrganizationEventManager> {
        every { trackEvent(event = any()) } just runs
    }
    private val mutableSnackbarDataFlow: MutableSharedFlow<BitwardenSnackbarData> =
        bufferedMutableSharedFlow()
    private val snackbarRelayManager: SnackbarRelayManager<SnackbarRelay> = mockk {
        every {
            getSnackbarDataFlow(relay = any(), relays = anyVararg())
        } returns mutableSnackbarDataFlow
    }
    private val mutablePremiumTrialStateFlow =
        MutableStateFlow<PremiumTrialState>(PremiumTrialState.None)
    private val premiumStateManager: PremiumStateManager = mockk {
        every { isInAppUpgradeAvailable() } returns false
    }
    private val premiumTrialManager: PremiumTrialManager = mockk {
        every { premiumTrialStateFlow } returns mutablePremiumTrialStateFlow
    }
    private val mutableVfo1FoundationFlagFlow = MutableStateFlow(true)
    private val featureFlagManager: FeatureFlagManager = mockk {
        every { getFeatureFlagFlow(FlagKey.Vfo1Foundation) } returns mutableVfo1FoundationFlagFlow
    }

    @BeforeEach
    fun setup() {
        mockkStatic(
            List<CipherListView>::toViewState,
            List<CipherListView>::filterAndOrganize,
            List<CipherListView>::toFilteredList,
        )
    }

    @AfterEach
    fun tearDown() {
        unmockkStatic(
            List<CipherListView>::toViewState,
            List<CipherListView>::filterAndOrganize,
            List<CipherListView>::toFilteredList,
        )
    }

    @Test
    fun `initial state should be correct when set`() {
        val state = DEFAULT_STATE.copy(searchType = SearchTypeData.Sends.All)
        val viewModel = createViewModel(initialState = state)
        assertEquals(state, viewModel.stateFlow.value)
    }

    @Test
    fun `initial state should be correct when UserState is not present`() {
        mutableUserStateFlow.value = null
        val viewModel = createViewModel()
        assertEquals(
            DEFAULT_STATE.copy(isPremium = false, hasMasterPassword = true),
            viewModel.stateFlow.value,
        )
    }

    @Test
    fun `initial state should be correct for Sends when UserState is not present`() {
        mutableUserStateFlow.value = null
        val viewModel = createViewModel(searchType = SearchTypeData.Sends.All)
        assertEquals(
            DEFAULT_STATE.copy(
                searchType = SearchTypeData.Sends.All,
                isPremium = false,
                hasMasterPassword = true,
            ),
            viewModel.stateFlow.value,
        )
    }

    @Test
    fun `initial state should be correct when user has PERSONAL_OWNERSHIP policy`() {
        every {
            policyManager.getActivePolicies(type = PolicyType.ORGANIZATION_DATA_OWNERSHIP)
        } returns listOf(
            createMockSdkPolicy(
                organizationId = "Test Org",
                id = "testId",
                type = PolicyType.ORGANIZATION_DATA_OWNERSHIP,
                enabled = true,
            ),
        )
        val viewModel = createViewModel()
        assertEquals(DEFAULT_STATE, viewModel.stateFlow.value)
        verify {
            policyManager.getActivePolicies(type = PolicyType.ORGANIZATION_DATA_OWNERSHIP)
        }
    }

    @Test
    fun `BackClick should emit NavigateBack`() = runTest {
        val viewModel = createViewModel()
        viewModel.eventFlow.test {
            viewModel.trySendAction(SearchAction.BackClick)
            assertEquals(SearchEvent.NavigateBack, awaitItem())
        }
    }

    @Test
    fun `DismissDialogClick should clear the dialog state`() {
        val initialState = DEFAULT_STATE.copy(
            dialogState = SearchState.DialogState.Error(
                title = null,
                message = "message".asText(),
            ),
        )
        val viewModel = createViewModel(initialState)
        viewModel.trySendAction(SearchAction.DismissDialogClick)
        assertEquals(initialState.copy(dialogState = null), viewModel.stateFlow.value)
    }

    @Test
    fun `ItemClick for vault item without totp should emit NavigateToViewCipher`() = runTest {
        val viewModel = createViewModel()
        viewModel.eventFlow.test {
            viewModel.trySendAction(
                SearchAction.ItemClick(
                    itemId = "mock",
                    itemType = SearchState.DisplayItem.ItemType.Vault(
                        type = CipherType.LOGIN,
                    ),
                ),
            )
            assertEquals(
                SearchEvent.NavigateToViewCipher(
                    cipherId = "mock",
                    cipherType = VaultItemCipherType.LOGIN,
                ),
                awaitItem(),
            )
        }
    }

    @Test
    fun `ItemClick for vault item with totp should emit NavigateToEditCipher`() = runTest {
        specialCircumstanceManager.specialCircumstance =
            SpecialCircumstance.AddTotpLoginItem(mockk())
        val viewModel = createViewModel()
        viewModel.eventFlow.test {
            viewModel.trySendAction(
                SearchAction.ItemClick(
                    itemId = "mock",
                    itemType = SearchState.DisplayItem.ItemType.Vault(
                        type = CipherType.LOGIN,
                    ),
                ),
            )
            assertEquals(
                SearchEvent.NavigateToEditCipher(
                    cipherId = "mock",
                    cipherType = VaultItemCipherType.LOGIN,
                ),
                awaitItem(),
            )
        }
    }

    @Test
    fun `ItemClick for send item should emit NavigateToViewSend`() = runTest {
        val viewModel = createViewModel(DEFAULT_STATE.copy(searchType = SearchTypeData.Sends.All))
        viewModel.eventFlow.test {
            viewModel.trySendAction(
                SearchAction.ItemClick(
                    itemId = "mock",
                    itemType = SearchState.DisplayItem.ItemType.Sends(type = SendType.TEXT),
                ),
            )
            assertEquals(
                SearchEvent.NavigateToViewSend(sendId = "mock", sendType = SendItemType.TEXT),
                awaitItem(),
            )
        }
    }

    @Test
    fun `UpgradeToPremiumClick should emit NavigateToUrl when in-app upgrade not available`() =
        runTest {
            val viewModel = createViewModel(initialState = null)
            viewModel.eventFlow.test {
                viewModel.trySendAction(SearchAction.UpgradeToPremiumClick)
                assertEquals(
                    SearchEvent.NavigateToUrl(
                        url = "https://vault.bitwarden.com/#/" +
                            "settings/subscription/premium" +
                            "?callToAction=upgradeToPremium",
                    ),
                    awaitItem(),
                )
            }
        }

    @Test
    fun `UpgradeToPremiumClick should emit NavigateToPlanModal when in-app upgrade available`() =
        runTest {
            every { premiumStateManager.isInAppUpgradeAvailable() } returns true
            val viewModel = createViewModel(initialState = null)
            viewModel.eventFlow.test {
                viewModel.trySendAction(SearchAction.UpgradeToPremiumClick)
                assertEquals(
                    SearchEvent.NavigateToPlanModal,
                    awaitItem(),
                )
            }
        }

    @Test
    fun `ArchiveClick without Premium should show ArchiveRequiresPremium dialog`() = runTest {
        mutableUserStateFlow.update {
            it?.copy(accounts = listOf(DEFAULT_ACCOUNT.copy(isPremium = false)))
        }
        val viewModel = createViewModel(initialState = null)

        viewModel.trySendAction(
            SearchAction.OverflowOptionClick(
                overflowAction = ListingItemOverflowAction.VaultAction.ArchiveClick(
                    cipherId = "mockId-1",
                ),
            ),
        )

        assertEquals(
            DEFAULT_STATE.copy(
                isPremium = false,
                dialogState = SearchState.DialogState.ArchiveRequiresPremium(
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

            val viewModel = createViewModel(initialState = null)

            coEvery {
                vaultRepository.archiveCipher(cipherId = "mockId-1", cipherView = cipherView)
            } returns ArchiveCipherResult.Success

            viewModel.trySendAction(
                SearchAction.OverflowOptionClick(
                    overflowAction = ListingItemOverflowAction.VaultAction.ArchiveClick(
                        cipherId = "mockId-1",
                    ),
                ),
            )

            viewModel.eventFlow.test {
                assertEquals(
                    SearchEvent.ShowSnackbar(BitwardenString.item_moved_to_archived.asText()),
                    awaitItem(),
                )
            }
        }

    @Test
    fun `ArchiveClick with ArchiveCipherResult Failure should show generic error`() = runTest {
        val cipherView = createMockCipherView(number = 1, clock = clock)

        val viewModel = createViewModel(initialState = null)

        val error = Throwable("Oh dang.")
        coEvery {
            vaultRepository.archiveCipher(cipherId = "mockId-1", cipherView = cipherView)
        } returns ArchiveCipherResult.Error(error = error)

        viewModel.trySendAction(
            SearchAction.OverflowOptionClick(
                overflowAction = ListingItemOverflowAction.VaultAction.ArchiveClick(
                    cipherId = "mockId-1",
                ),
            ),
        )

        assertEquals(
            DEFAULT_STATE.copy(
                dialogState = SearchState.DialogState.Error(
                    title = BitwardenString.an_error_has_occurred.asText(),
                    message = BitwardenString.unable_to_archive_selected_item.asText(),
                    throwable = error,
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

            val viewModel = createViewModel(initialState = null)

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
                SearchAction.OverflowOptionClick(
                    overflowAction = ListingItemOverflowAction.VaultAction.ArchiveClick(
                        cipherId = "mockId-1",
                    ),
                ),
            )

            assertEquals(
                DEFAULT_STATE.copy(
                    dialogState = SearchState.DialogState.Error(
                        title = BitwardenString.an_error_has_occurred.asText(),
                        message = errorMessage.asText(),
                        throwable = error,
                    ),
                ),
                viewModel.stateFlow.value,
            )
        }

    @Test
    fun `UnarchiveClick with UnarchiveCipherResult Success should emit a ShowSnackbar event`() =
        runTest {
            val cipherView = createMockCipherView(number = 1, clock = clock)

            val viewModel = createViewModel(initialState = null)

            coEvery {
                vaultRepository.unarchiveCipher(cipherId = "mockId-1", cipherView = cipherView)
            } returns UnarchiveCipherResult.Success

            viewModel.trySendAction(
                SearchAction.OverflowOptionClick(
                    overflowAction = ListingItemOverflowAction.VaultAction.UnarchiveClick(
                        cipherId = "mockId-1",
                    ),
                ),
            )

            viewModel.eventFlow.test {
                assertEquals(
                    SearchEvent.ShowSnackbar(BitwardenString.item_moved_to_vault.asText()),
                    awaitItem(),
                )
            }
        }

    @Test
    fun `UnarchiveClick with UnarchiveCipherResult Failure should show generic error`() = runTest {
        val cipherView = createMockCipherView(number = 1, clock = clock)

        val viewModel = createViewModel(initialState = null)

        val error = Throwable("Oh dang.")
        coEvery {
            vaultRepository.unarchiveCipher(cipherId = "mockId-1", cipherView = cipherView)
        } returns UnarchiveCipherResult.Error(error = error)

        viewModel.trySendAction(
            SearchAction.OverflowOptionClick(
                overflowAction = ListingItemOverflowAction.VaultAction.UnarchiveClick(
                    cipherId = "mockId-1",
                ),
            ),
        )

        assertEquals(
            DEFAULT_STATE.copy(
                dialogState = SearchState.DialogState.Error(
                    title = BitwardenString.an_error_has_occurred.asText(),
                    message = BitwardenString.unable_to_unarchive_selected_item.asText(),
                    throwable = error,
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

            val viewModel = createViewModel(initialState = null)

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
                SearchAction.OverflowOptionClick(
                    overflowAction = ListingItemOverflowAction.VaultAction.UnarchiveClick(
                        cipherId = "mockId-1",
                    ),
                ),
            )

            assertEquals(
                DEFAULT_STATE.copy(
                    dialogState = SearchState.DialogState.Error(
                        title = BitwardenString.an_error_has_occurred.asText(),
                        message = errorMessage.asText(),
                        throwable = error,
                    ),
                ),
                viewModel.stateFlow.value,
            )
        }

    @Test
    fun `AutofillItemClick should call emitAccessibilitySelection`() = runTest {
        val cipherView = setupForAutofill(
            autofillSelectionData = AUTOFILL_SELECTION_DATA.copy(
                framework = AutofillSelectionData.Framework.ACCESSIBILITY,
            ),
        )
        val cipherId = CIPHER_ID
        val viewModel = createViewModel()

        accessibilitySelectionManager.accessibilitySelectionFlow.test {
            viewModel.trySendAction(SearchAction.AutofillItemClick(itemId = cipherId))
            assertEquals(cipherView, awaitItem())
        }
    }

    @Test
    fun `AutofillItemClick should call emitAutofillSelection`() = runTest {
        val cipherView = setupForAutofill()
        val cipherId = CIPHER_ID
        val viewModel = createViewModel()

        autofillSelectionManager.autofillSelectionFlow.test {
            viewModel.trySendAction(SearchAction.AutofillItemClick(itemId = cipherId))
            assertEquals(cipherView, awaitItem())
        }
    }

    @Test
    fun `AutofillAndSaveItemClick with request error should show error dialog`() = runTest {
        val cipherView = setupForAutofill()
        val cipherId = CIPHER_ID
        val errorMessage = "Server error"
        val error = Throwable("Oof")
        val updatedCipherView = cipherView.copy(
            login = createMockLoginView(number = 1, clock = clock).copy(
                uris = listOf(createMockUriView(number = 1)) +
                    LoginUriView(
                        uri = AUTOFILL_URI,
                        match = null,
                        uriChecksum = null,
                    ),
            ),
        )
        val viewModel = createViewModel()
        coEvery {
            vaultRepository.updateCipher(
                cipherId = cipherId,
                cipherView = updatedCipherView,
            )
        } returns UpdateCipherResult.Error(errorMessage = errorMessage, error = error)

        viewModel.stateFlow.test {
            assertEquals(INITIAL_STATE_FOR_AUTOFILL, awaitItem())

            viewModel.trySendAction(SearchAction.AutofillAndSaveItemClick(itemId = cipherId))

            assertEquals(
                INITIAL_STATE_FOR_AUTOFILL
                    .copy(
                        dialogState = SearchState.DialogState.Loading(
                            message = BitwardenString.loading.asText(),
                        ),
                    ),
                awaitItem(),
            )

            assertEquals(
                INITIAL_STATE_FOR_AUTOFILL
                    .copy(
                        dialogState = SearchState.DialogState.Error(
                            title = null,
                            message = errorMessage.asText(),
                            throwable = error,
                        ),
                    ),
                awaitItem(),
            )
        }
    }

    @Suppress("MaxLineLength")
    @Test
    fun `AutofillAndSaveItemClick with request success should post to the AccessibilitySelectionManager`() =
        runTest {
            val autofillSelectionData = AUTOFILL_SELECTION_DATA.copy(
                framework = AutofillSelectionData.Framework.ACCESSIBILITY,
            )
            val cipherView = setupForAutofill(autofillSelectionData = autofillSelectionData)
            val cipherId = CIPHER_ID
            val updatedCipherView = cipherView.copy(
                login = createMockLoginView(number = 1, clock = clock).copy(
                    uris = listOf(createMockUriView(number = 1)) +
                        LoginUriView(
                            uri = AUTOFILL_URI,
                            match = null,
                            uriChecksum = null,
                        ),
                ),
            )
            val initialState = INITIAL_STATE_FOR_AUTOFILL.copy(
                autofillSelectionData = autofillSelectionData,
            )
            val viewModel = createViewModel()
            coEvery {
                vaultRepository.updateCipher(
                    cipherId = cipherId,
                    cipherView = updatedCipherView,
                )
            } returns UpdateCipherResult.Success

            turbineScope {
                val stateTurbine = viewModel
                    .stateFlow
                    .testIn(backgroundScope)
                val selectionTurbine = accessibilitySelectionManager
                    .accessibilitySelectionFlow
                    .testIn(backgroundScope)

                assertEquals(initialState, stateTurbine.awaitItem())

                viewModel.trySendAction(SearchAction.AutofillAndSaveItemClick(itemId = cipherId))

                assertEquals(
                    initialState.copy(
                        dialogState = SearchState.DialogState.Loading(
                            message = BitwardenString.loading.asText(),
                        ),
                    ),
                    stateTurbine.awaitItem(),
                )

                assertEquals(initialState, stateTurbine.awaitItem())

                // Autofill flow is completed
                assertEquals(cipherView, selectionTurbine.awaitItem())
            }
        }

    @Suppress("MaxLineLength")
    @Test
    fun `AutofillAndSaveItemClick with request success should post to the AutofillSelectionManager`() =
        runTest {
            val cipherView = setupForAutofill()
            val cipherId = CIPHER_ID
            val updatedCipherView = cipherView.copy(
                login = createMockLoginView(number = 1, clock = clock).copy(
                    uris = listOf(createMockUriView(number = 1)) +
                        LoginUriView(
                            uri = AUTOFILL_URI,
                            match = null,
                            uriChecksum = null,
                        ),
                ),
            )
            val viewModel = createViewModel()
            coEvery {
                vaultRepository.updateCipher(
                    cipherId = cipherId,
                    cipherView = updatedCipherView,
                )
            } returns UpdateCipherResult.Success

            turbineScope {
                val stateTurbine = viewModel
                    .stateFlow
                    .testIn(backgroundScope)
                val selectionTurbine = autofillSelectionManager
                    .autofillSelectionFlow
                    .testIn(backgroundScope)

                assertEquals(INITIAL_STATE_FOR_AUTOFILL, stateTurbine.awaitItem())

                viewModel.trySendAction(SearchAction.AutofillAndSaveItemClick(itemId = cipherId))

                assertEquals(
                    INITIAL_STATE_FOR_AUTOFILL
                        .copy(
                            dialogState = SearchState.DialogState.Loading(
                                message = BitwardenString.loading.asText(),
                            ),
                        ),
                    stateTurbine.awaitItem(),
                )

                assertEquals(
                    INITIAL_STATE_FOR_AUTOFILL,
                    stateTurbine.awaitItem(),
                )

                // Autofill flow is completed
                assertEquals(cipherView, selectionTurbine.awaitItem())
            }
        }

    @Test
    fun `MasterPasswordRepromptSubmit for a request Error should show a generic error dialog`() =
        runTest {
            setupMockUri()
            setupForAutofill()
            val cipherId = CIPHER_ID
            val password = "password"
            val error = Throwable("Fail!")
            coEvery {
                authRepository.validatePassword(password = password)
            } returns ValidatePasswordResult.Error(error = error)
            val viewModel = createViewModel()
            assertEquals(
                INITIAL_STATE_FOR_AUTOFILL,
                viewModel.stateFlow.value,
            )

            viewModel.trySendAction(
                SearchAction.MasterPasswordRepromptSubmit(
                    password = password,
                    masterPasswordRepromptData = MasterPasswordRepromptData.Autofill(
                        cipherId = cipherId,
                    ),
                ),
            )

            assertEquals(
                INITIAL_STATE_FOR_AUTOFILL.copy(
                    dialogState = SearchState.DialogState.Error(
                        title = null,
                        message = BitwardenString.generic_error_message.asText(),
                        throwable = error,
                    ),
                ),
                viewModel.stateFlow.value,
            )
        }

    @Suppress("MaxLineLength")
    @Test
    fun `MasterPasswordRepromptSubmit for a request Success with an invalid password should show an invalid password dialog`() =
        runTest {
            setupMockUri()
            setupForAutofill()
            val cipherId = CIPHER_ID
            val password = "password"
            coEvery {
                authRepository.validatePassword(password = password)
            } returns ValidatePasswordResult.Success(isValid = false)
            val viewModel = createViewModel()
            assertEquals(
                INITIAL_STATE_FOR_AUTOFILL,
                viewModel.stateFlow.value,
            )

            viewModel.trySendAction(
                SearchAction.MasterPasswordRepromptSubmit(
                    password = password,
                    masterPasswordRepromptData = MasterPasswordRepromptData.Autofill(
                        cipherId = cipherId,
                    ),
                ),
            )

            assertEquals(
                INITIAL_STATE_FOR_AUTOFILL.copy(
                    dialogState = SearchState.DialogState.Error(
                        title = null,
                        message = BitwardenString.invalid_master_password.asText(),
                    ),
                ),
                viewModel.stateFlow.value,
            )
        }

    @Suppress("MaxLineLength")
    @Test
    fun `MasterPasswordRepromptSubmit for a request Success with a valid password for autofill should post to the AccessibilitySelectionManager`() =
        runTest {
            setupMockUri()
            val cipherView = setupForAutofill(
                autofillSelectionData = AUTOFILL_SELECTION_DATA.copy(
                    framework = AutofillSelectionData.Framework.ACCESSIBILITY,
                ),
            )
            val cipherId = CIPHER_ID
            val password = "password"
            coEvery {
                authRepository.validatePassword(password = password)
            } returns ValidatePasswordResult.Success(isValid = true)
            val viewModel = createViewModel()

            accessibilitySelectionManager.accessibilitySelectionFlow.test {
                viewModel.trySendAction(
                    SearchAction.MasterPasswordRepromptSubmit(
                        password = password,
                        masterPasswordRepromptData = MasterPasswordRepromptData.Autofill(
                            cipherId = cipherId,
                        ),
                    ),
                )
                assertEquals(cipherView, awaitItem())
            }
        }

    @Suppress("MaxLineLength")
    @Test
    fun `MasterPasswordRepromptSubmit for a request Success with a valid password for autofill should post to the AutofillSelectionManager`() =
        runTest {
            setupMockUri()
            val cipherView = setupForAutofill()
            val cipherId = CIPHER_ID
            val password = "password"
            coEvery {
                authRepository.validatePassword(password = password)
            } returns ValidatePasswordResult.Success(isValid = true)
            val viewModel = createViewModel()

            autofillSelectionManager.autofillSelectionFlow.test {
                viewModel.trySendAction(
                    SearchAction.MasterPasswordRepromptSubmit(
                        password = password,
                        masterPasswordRepromptData = MasterPasswordRepromptData.Autofill(
                            cipherId = cipherId,
                        ),
                    ),
                )
                assertEquals(
                    cipherView,
                    awaitItem(),
                )
            }
        }

    @Suppress("MaxLineLength")
    @Test
    fun `MasterPasswordRepromptSubmit for a request Success with a valid password for autofill-and-save should make a the cipher update request`() =
        runTest {
            setupMockUri()
            val cipherView = setupForAutofill()
            val cipherId = CIPHER_ID
            val password = "password"
            val updatedCipherView = cipherView.copy(
                login = createMockLoginView(number = 1, clock = clock).copy(
                    uris = listOf(createMockUriView(number = 1)) +
                        LoginUriView(
                            uri = AUTOFILL_URI,
                            match = null,
                            uriChecksum = null,
                        ),
                ),
            )
            coEvery {
                authRepository.validatePassword(password = password)
            } returns ValidatePasswordResult.Success(isValid = true)
            coEvery {
                vaultRepository.updateCipher(
                    cipherId = cipherId,
                    cipherView = updatedCipherView,
                )
            } just awaits
            val viewModel = createViewModel()

            viewModel.trySendAction(
                SearchAction.MasterPasswordRepromptSubmit(
                    password = password,
                    masterPasswordRepromptData = MasterPasswordRepromptData.AutofillAndSave(
                        cipherId = cipherId,
                    ),
                ),
            )

            coVerify {
                vaultRepository.updateCipher(
                    cipherId = cipherId,
                    cipherView = updatedCipherView,
                )
            }
        }

    @Suppress("MaxLineLength")
    @Test
    fun `MasterPasswordRepromptSubmit for a request Success with a valid password for totp should emit NavigateToEditCipher`() =
        runTest {
            setupMockUri()
            val cipherId = CIPHER_ID
            val password = "password"

            coEvery {
                authRepository.validatePassword(password = password)
            } returns ValidatePasswordResult.Success(isValid = true)
            val viewModel = createViewModel(initialState = DEFAULT_STATE.copy(totpData = mockk()))

            viewModel.eventFlow.test {
                viewModel.trySendAction(
                    SearchAction.MasterPasswordRepromptSubmit(
                        password = password,
                        masterPasswordRepromptData = MasterPasswordRepromptData.ViewItem(
                            cipherId = cipherId,
                            itemType = SearchState.DisplayItem.ItemType.Vault(
                                type = CipherType.LOGIN,
                            ),
                        ),
                    ),
                )
                assertEquals(
                    SearchEvent.NavigateToEditCipher(
                        cipherId = cipherId,
                        cipherType = VaultItemCipherType.LOGIN,
                    ),
                    awaitItem(),
                )
            }
        }

    @Suppress("MaxLineLength")
    @Test
    fun `MasterPasswordRepromptSubmit for a request Success with a valid password for an overflow action should perform the action`() =
        runTest {
            val cipherId = "cipherId-1234"
            val password = "password"
            val viewModel = createViewModel()
            coEvery {
                authRepository.validatePassword(password = password)
            } returns ValidatePasswordResult.Success(isValid = true)

            viewModel.eventFlow.test {
                viewModel.trySendAction(
                    SearchAction.MasterPasswordRepromptSubmit(
                        password = password,
                        masterPasswordRepromptData = MasterPasswordRepromptData.OverflowItem(
                            action = ListingItemOverflowAction.VaultAction.EditClick(
                                cipherId = cipherId,
                                cipherType = CipherType.LOGIN,
                                requiresPasswordReprompt = true,
                            ),
                        ),
                    ),
                )
                // Edit actions should navigate to the Edit screen
                assertEquals(
                    SearchEvent.NavigateToEditCipher(
                        cipherId = cipherId,
                        cipherType = VaultItemCipherType.LOGIN,
                    ),
                    awaitItem(),
                )
            }
        }

    @Test
    fun `OverflowOptionClick Send ViewClick should emit NavigateToViewSend`() = runTest {
        val sendId = "sendId"
        val viewModel = createViewModel()
        viewModel.eventFlow.test {
            viewModel.trySendAction(
                SearchAction.OverflowOptionClick(
                    ListingItemOverflowAction.SendAction.ViewClick(
                        sendId = sendId,
                        sendType = SendType.TEXT,
                    ),
                ),
            )
            assertEquals(
                SearchEvent.NavigateToViewSend(sendId = sendId, sendType = SendItemType.TEXT),
                awaitItem(),
            )
        }
    }

    @Test
    fun `OverflowOptionClick Send EditClick should emit NavigateToEditSend`() = runTest {
        val sendId = "sendId"
        val viewModel = createViewModel()
        viewModel.eventFlow.test {
            viewModel.trySendAction(
                SearchAction.OverflowOptionClick(
                    ListingItemOverflowAction.SendAction.EditClick(
                        sendId = sendId,
                        sendType = SendType.FILE,
                    ),
                ),
            )
            assertEquals(
                SearchEvent.NavigateToEditSend(sendId = sendId, sendType = SendItemType.FILE),
                awaitItem(),
            )
        }
    }

    @Test
    fun `OverflowOptionClick Send CopyUrlClick should call setText on clipboardManager`() =
        runTest {
            val sendUrl = "www.test.com"
            val viewModel = createViewModel()
            viewModel.trySendAction(
                SearchAction.OverflowOptionClick(
                    ListingItemOverflowAction.SendAction.CopyUrlClick(sendUrl = sendUrl),
                ),
            )
            verify(exactly = 1) {
                clipboardManager.setText(
                    text = sendUrl,
                    toastDescriptorOverride = BitwardenString.link.asText(),
                )
            }
        }

    @Test
    fun `OverflowOptionClick Send DeleteClick with deleteSend error should display error dialog`() =
        runTest {
            val error = Throwable("Ahhh")
            val sendId = "sendId1234"
            coEvery {
                vaultRepository.deleteSend(sendId)
            } returns DeleteSendResult.Error(error = error)
            val viewModel = createViewModel()

            viewModel.stateFlow.test {
                assertEquals(DEFAULT_STATE, awaitItem())
                viewModel.trySendAction(
                    SearchAction.OverflowOptionClick(
                        ListingItemOverflowAction.SendAction.DeleteClick(sendId = sendId),
                    ),
                )
                assertEquals(
                    DEFAULT_STATE.copy(
                        dialogState = SearchState.DialogState.Loading(
                            message = BitwardenString.deleting.asText(),
                        ),
                    ),
                    awaitItem(),
                )
                assertEquals(
                    DEFAULT_STATE.copy(
                        dialogState = SearchState.DialogState.Error(
                            title = BitwardenString.an_error_has_occurred.asText(),
                            message = BitwardenString.generic_error_message.asText(),
                            throwable = error,
                        ),
                    ),
                    awaitItem(),
                )
            }
        }

    @Test
    fun `OverflowOptionClick Send DeleteClick with deleteSend success should emit ShowSnackbar`() =
        runTest {
            val sendId = "sendId1234"
            coEvery { vaultRepository.deleteSend(sendId) } returns DeleteSendResult.Success

            val viewModel = createViewModel()
            viewModel.eventFlow.test {
                viewModel.trySendAction(
                    SearchAction.OverflowOptionClick(
                        ListingItemOverflowAction.SendAction.DeleteClick(sendId = sendId),
                    ),
                )
                assertEquals(
                    SearchEvent.ShowSnackbar(BitwardenString.send_deleted.asText()),
                    awaitItem(),
                )
            }
        }

    @Test
    fun `OverflowOptionClick Send ShareUrlClick should emit ShowShareSheet`() = runTest {
        val sendUrl = "www.test.com"
        val viewModel = createViewModel()
        viewModel.eventFlow.test {
            viewModel.trySendAction(
                SearchAction.OverflowOptionClick(
                    ListingItemOverflowAction.SendAction.ShareUrlClick(sendUrl = sendUrl),
                ),
            )
            assertEquals(SearchEvent.ShowShareSheet(sendUrl), awaitItem())
        }
    }

    @Suppress("MaxLineLength")
    @Test
    fun `OverflowOptionClick Send RemovePasswordClick with removePasswordSend error should display error dialog`() =
        runTest {
            val sendId = "sendId1234"
            coEvery {
                vaultRepository.removePasswordSend(sendId)
            } returns RemovePasswordSendResult.Error(errorMessage = null, error = null)

            val viewModel = createViewModel()
            viewModel.stateFlow.test {
                assertEquals(DEFAULT_STATE, awaitItem())
                viewModel.trySendAction(
                    SearchAction.OverflowOptionClick(
                        ListingItemOverflowAction.SendAction.RemovePasswordClick(sendId = sendId),
                    ),
                )
                assertEquals(
                    DEFAULT_STATE.copy(
                        dialogState = SearchState.DialogState.Loading(
                            message = BitwardenString.removing_send_password.asText(),
                        ),
                    ),
                    awaitItem(),
                )
                assertEquals(
                    DEFAULT_STATE.copy(
                        dialogState = SearchState.DialogState.Error(
                            title = BitwardenString.an_error_has_occurred.asText(),
                            message = BitwardenString.generic_error_message.asText(),
                        ),
                    ),
                    awaitItem(),
                )
            }
        }

    @Suppress("MaxLineLength")
    @Test
    fun `OverflowOptionClick Send RemovePasswordClick with removePasswordSend success should emit ShowSnackbar`() =
        runTest {
            val sendId = "sendId1234"
            coEvery {
                vaultRepository.removePasswordSend(sendId)
            } returns RemovePasswordSendResult.Success(mockk())

            val viewModel = createViewModel()
            viewModel.eventFlow.test {
                viewModel.trySendAction(
                    SearchAction.OverflowOptionClick(
                        ListingItemOverflowAction.SendAction.RemovePasswordClick(sendId = sendId),
                    ),
                )
                assertEquals(
                    SearchEvent.ShowSnackbar(BitwardenString.password_removed.asText()),
                    awaitItem(),
                )
            }
        }

    @Test
    fun `OverflowOptionClick Vault CopyNoteClick should call setText on the ClipboardManager`() =
        runTest {
            val notes = "notes"
            val viewModel = createViewModel()
            coEvery {
                vaultRepository.getCipher(CIPHER_ID)
            } returns GetCipherResult.Success(
                createMockCipherView(
                    number = 1,
                    notes = notes,
                ),
            )
            viewModel.trySendAction(
                SearchAction.OverflowOptionClick(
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

    @Test
    fun `OverflowOptionClick Vault CopyNumberClick should call setText on the ClipboardManager`() =
        runTest {
            val cardNumber = "12345-4321-9876-6789"
            val viewModel = createViewModel()

            coEvery {
                vaultRepository.getCipher(CIPHER_ID)
            } returns GetCipherResult.Success(
                createMockCipherView(
                    number = 1,
                    card = createMockCardView(number = 1, cardNumber = cardNumber),
                ),
            )

            viewModel.trySendAction(
                SearchAction.OverflowOptionClick(
                    ListingItemOverflowAction.VaultAction.CopyNumberClick(
                        cipherId = "mockId-1",
                        requiresPasswordReprompt = true,
                    ),
                ),
            )
            verify(exactly = 1) {
                clipboardManager.setText(
                    text = cardNumber,
                    toastDescriptorOverride = BitwardenString.number.asText(),
                )
            }
        }

    @Suppress("MaxLineLength")
    @Test
    fun `OverflowOptionClick Vault CopyAccountNumberClick should call setText on the ClipboardManager`() =
        runTest {
            val accountNumber = "12345678"
            val viewModel = createViewModel()
            coEvery {
                vaultRepository.getCipher(CIPHER_ID)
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
                SearchAction.OverflowOptionClick(
                    ListingItemOverflowAction.VaultAction.CopyAccountNumberClick(
                        cipherId = "mockId-1",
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
            val viewModel = createViewModel()
            coEvery {
                vaultRepository.getCipher(CIPHER_ID)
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
                SearchAction.OverflowOptionClick(
                    ListingItemOverflowAction.VaultAction.CopyAccountNumberClick(
                        cipherId = "mockId-1",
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
            val viewModel = createViewModel()
            coEvery {
                vaultRepository.getCipher(CIPHER_ID)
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
                SearchAction.OverflowOptionClick(
                    ListingItemOverflowAction.VaultAction.CopyRoutingNumberClick(
                        cipherId = "mockId-1",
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
            val viewModel = createViewModel()
            coEvery {
                vaultRepository.getCipher(CIPHER_ID)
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
                SearchAction.OverflowOptionClick(
                    ListingItemOverflowAction.VaultAction.CopyRoutingNumberClick(
                        cipherId = "mockId-1",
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
            val viewModel = createViewModel()
            coEvery {
                vaultRepository.getCipher(CIPHER_ID)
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
                SearchAction.OverflowOptionClick(
                    ListingItemOverflowAction.VaultAction.CopyLicenseNumberClick(
                        cipherId = "mockId-1",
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
            val viewModel = createViewModel()
            coEvery {
                vaultRepository.getCipher(CIPHER_ID)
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
                SearchAction.OverflowOptionClick(
                    ListingItemOverflowAction.VaultAction.CopyLicenseNumberClick(
                        cipherId = "mockId-1",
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
            val viewModel = createViewModel()
            coEvery {
                vaultRepository.getCipher(CIPHER_ID)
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
                SearchAction.OverflowOptionClick(
                    ListingItemOverflowAction.VaultAction.CopyPassportNumberClick(
                        cipherId = "mockId-1",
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
            val viewModel = createViewModel()
            coEvery {
                vaultRepository.getCipher(CIPHER_ID)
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
                SearchAction.OverflowOptionClick(
                    ListingItemOverflowAction.VaultAction.CopyPassportNumberClick(
                        cipherId = "mockId-1",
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
    fun `OverflowOptionClick Vault CopyTotpClick with GenerateTotpCode success should call setText on the ClipboardManager`() =
        runTest {
            val totpCode = "totpCode"
            val code = "Code"

            coEvery {
                vaultRepository.generateTotp(totpCode, clock.instant())
            } returns GenerateTotpResult.Success(code, 30)

            val viewModel = createViewModel()
            viewModel.trySendAction(
                SearchAction.OverflowOptionClick(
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
            val error = Throwable("Fail")
            coEvery {
                vaultRepository.generateTotp(totpCode, clock.instant())
            } returns GenerateTotpResult.Error(error = error)

            val viewModel = createViewModel()
            viewModel.trySendAction(
                SearchAction.OverflowOptionClick(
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
    fun `OverflowOptionClick Vault CopyPasswordClick should call setText on the ClipboardManager`() =
        runTest {
            val password = "passTheWord"
            val cipherId = "mockId-1"
            val viewModel = createViewModel()
            coEvery {
                vaultRepository.getCipher(CIPHER_ID)
            } returns GetCipherResult.Success(
                createMockCipherView(
                    number = 1,
                    password = password,
                ),
            )
            viewModel.trySendAction(
                SearchAction.OverflowOptionClick(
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
                    card = createMockCardView(number = 1, code = securityCode),
                ),
            )
            viewModel.trySendAction(
                SearchAction.OverflowOptionClick(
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
    fun `OverflowOptionClick Vault CopyUsernameClick should call setText on the ClipboardManager`() =
        runTest {
            val username = "bitwarden"
            val viewModel = createViewModel()
            viewModel.trySendAction(
                SearchAction.OverflowOptionClick(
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
    fun `OverflowOptionClick Vault EditClick should emit NavigateToEditCipher`() = runTest {
        val cipherId = "cipherId-1234"
        val viewModel = createViewModel()
        viewModel.eventFlow.test {
            viewModel.trySendAction(
                SearchAction.OverflowOptionClick(
                    ListingItemOverflowAction.VaultAction.EditClick(
                        cipherId = cipherId,
                        cipherType = CipherType.LOGIN,
                        requiresPasswordReprompt = true,
                    ),
                ),
            )
            assertEquals(
                SearchEvent.NavigateToEditCipher(
                    cipherId = cipherId,
                    cipherType = VaultItemCipherType.LOGIN,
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
                SearchAction.OverflowOptionClick(
                    ListingItemOverflowAction.VaultAction.LaunchClick(url = url),
                ),
            )
            assertEquals(SearchEvent.NavigateToUrl(url), awaitItem())
        }
    }

    @Test
    fun `OverflowOptionClick Vault ViewClick should emit NavigateToViewCipher`() = runTest {
        val cipherId = "cipherId-9876"
        val viewModel = createViewModel()
        viewModel.eventFlow.test {
            viewModel.trySendAction(
                SearchAction.OverflowOptionClick(
                    ListingItemOverflowAction.VaultAction.ViewClick(
                        cipherId = cipherId,
                        cipherType = CipherType.LOGIN,
                        requiresPasswordReprompt = true,
                    ),
                ),
            )
            assertEquals(
                SearchEvent.NavigateToViewCipher(
                    cipherId = cipherId,
                    cipherType = VaultItemCipherType.LOGIN,
                ),
                awaitItem(),
            )
        }
    }

    @Test
    fun `vaultDataStateFlow Loaded with items should update ViewState to Content`() = runTest {
        setupMockUri()
        val ciphers = listOf(createMockCipherListView(number = 1))
        val expectedViewState = SearchState.ViewState.Content(
            displayItems = persistentListOf(createMockDisplayItemForCipher(number = 1)),
        )
        every {
            ciphers.filterAndOrganize(
                searchTypeData = SearchTypeData.Vault.All,
                searchTerm = "",
            )
        } returns ciphers
        every {
            ciphers.toFilteredList(vaultFilterType = VaultFilterType.AllVaults)
        } returns ciphers
        every {
            ciphers.toViewState(
                searchTerm = "",
                baseIconUrl = "https://icons.bitwarden.net",
                isIconLoadingDisabled = false,
                isAutofill = false,
                hasMasterPassword = true,
                isPremiumUser = true,
                isVfo1FoundationEnabled = true,
            )
        } returns expectedViewState
        val dataState = DataState.Loaded(
            data = VaultData(
                decryptCipherListResult = createMockDecryptCipherListResult(
                    number = 1,
                    successes = ciphers,
                ),
                folderViewList = listOf(createMockFolderView(number = 1)),
                collectionViewList = listOf(createMockCollectionView(number = 1)),
                sendViewList = listOf(createMockSendView(number = 1)),
            ),
        )

        val viewModel = createViewModel()

        mutableVaultDataStateFlow.tryEmit(value = dataState)
        assertEquals(
            DEFAULT_STATE.copy(
                viewState = SearchState.ViewState.Content(
                    displayItems = persistentListOf(
                        createMockDisplayItemForCipher(number = 1),
                    ),
                ),
            ),
            viewModel.stateFlow.value,
        )
    }

    @Test
    @Suppress("MaxLineLength")
    fun `Vfo1FoundationFlagUpdateReceive should re-derive the view state using the latest vault data`() =
        runTest {
            setupMockUri()
            val ciphers = listOf(createMockCipherListView(number = 1))
            val expectedViewStateOn = SearchState.ViewState.Content(
                displayItems = persistentListOf(createMockDisplayItemForCipher(number = 1)),
            )
            val expectedViewStateOff = SearchState.ViewState.Content(
                displayItems = persistentListOf(createMockDisplayItemForCipher(number = 2)),
            )
            every {
                ciphers.filterAndOrganize(
                    searchTypeData = SearchTypeData.Vault.All,
                    searchTerm = "",
                )
            } returns ciphers
            every {
                ciphers.toFilteredList(vaultFilterType = VaultFilterType.AllVaults)
            } returns ciphers
            every {
                ciphers.toViewState(
                    searchTerm = "",
                    baseIconUrl = "https://icons.bitwarden.net",
                    isIconLoadingDisabled = false,
                    isAutofill = false,
                    hasMasterPassword = true,
                    isPremiumUser = true,
                    isVfo1FoundationEnabled = true,
                )
            } returns expectedViewStateOn
            every {
                ciphers.toViewState(
                    searchTerm = "",
                    baseIconUrl = "https://icons.bitwarden.net",
                    isIconLoadingDisabled = false,
                    isAutofill = false,
                    hasMasterPassword = true,
                    isPremiumUser = true,
                    isVfo1FoundationEnabled = false,
                )
            } returns expectedViewStateOff
            val dataState = DataState.Loaded(
                data = VaultData(
                    decryptCipherListResult = createMockDecryptCipherListResult(
                        number = 1,
                        successes = ciphers,
                    ),
                    folderViewList = listOf(createMockFolderView(number = 1)),
                    collectionViewList = listOf(createMockCollectionView(number = 1)),
                    sendViewList = listOf(createMockSendView(number = 1)),
                ),
            )

            val viewModel = createViewModel()

            mutableVaultDataStateFlow.tryEmit(value = dataState)

            mutableVfo1FoundationFlagFlow.value = false

            assertEquals(
                DEFAULT_STATE.copy(
                    isVfo1FoundationEnabled = false,
                    viewState = expectedViewStateOff,
                ),
                viewModel.stateFlow.value,
            )
        }

    @Test
    fun `SendPolicyUpdateReceive should update state and re-derive the view state`() =
        runTest {
            val sends = listOf(createMockSendView(number = 1))
            val expectedViewState = mockk<SearchState.ViewState.Content>()
            every {
                sends.filterAndOrganize(searchTypeData = SearchTypeData.Sends.All, searchTerm = "")
            } returns sends
            every {
                sends.toViewState(
                    searchTerm = "",
                    baseWebSendUrl = "https://send.bitwarden.com/#",
                    policyDisablesRemovePassword = true,
                    clock = clock,
                )
            } returns expectedViewState
            val initialState = DEFAULT_STATE.copy(searchType = SearchTypeData.Sends.All)
            val viewModel = createViewModel(initialState = initialState)
            mutableVaultDataStateFlow.tryEmit(
                value = DataState.Loaded(
                    data = VaultData(
                        decryptCipherListResult = createMockDecryptCipherListResult(
                            number = 1,
                            successes = emptyList(),
                        ),
                        folderViewList = emptyList(),
                        collectionViewList = emptyList(),
                        sendViewList = sends,
                    ),
                ),
            )

            mutableEffectiveSendPolicyFlow.value = DEFAULT_EFFECTIVE_SEND_POLICY.copy(
                whoCanAccess = SendAccessTypeJson.PASSWORD_PROTECTED,
            )

            assertEquals(
                initialState.copy(
                    policyDisablesRemovePassword = true,
                    viewState = expectedViewState,
                ),
                viewModel.stateFlow.value,
            )
        }

    @Test
    fun `vaultDataStateFlow Loaded with empty items should update ViewState to Empty`() = runTest {
        val dataState = DataState.Loaded(
            data = VaultData(
                decryptCipherListResult = createMockDecryptCipherListResult(
                    number = 1,
                    successes = emptyList(),
                ),
                folderViewList = emptyList(),
                collectionViewList = emptyList(),
                sendViewList = emptyList(),
            ),
        )
        val viewModel = createViewModel()

        mutableVaultDataStateFlow.tryEmit(value = dataState)
        assertEquals(
            DEFAULT_STATE.copy(viewState = SearchState.ViewState.Empty(null)),
            viewModel.stateFlow.value,
        )
    }

    @Test
    fun `vaultDataStateFlow Loaded with trash items should update ViewState to Empty`() = runTest {
        val dataState = DataState.Loaded(
            data = VaultData(
                decryptCipherListResult = createMockDecryptCipherListResult(
                    number = 1,
                    successes = listOf(createMockCipherListView(number = 1, isDeleted = true)),
                ),
                folderViewList = listOf(createMockFolderView(number = 1)),
                collectionViewList = listOf(createMockCollectionView(number = 1)),
                sendViewList = listOf(createMockSendView(number = 1)),
            ),
        )
        val viewModel = createViewModel()

        mutableVaultDataStateFlow.tryEmit(value = dataState)
        assertEquals(
            DEFAULT_STATE.copy(
                viewState = SearchState.ViewState.Empty(null),
            ),
            viewModel.stateFlow.value,
        )
    }

    @Test
    fun `vaultDataStateFlow Loading should update state to Loading`() = runTest {
        mutableVaultDataStateFlow.tryEmit(value = DataState.Loading)

        val viewModel = createViewModel()

        assertEquals(
            DEFAULT_STATE.copy(viewState = SearchState.ViewState.Loading),
            viewModel.stateFlow.value,
        )
    }

    @Test
    fun `vaultDataStateFlow Pending with data should update state to Content`() = runTest {
        setupMockUri()
        val ciphers = listOf(createMockCipherListView(number = 1))
        val expectedViewState = SearchState.ViewState.Content(
            displayItems = persistentListOf(createMockDisplayItemForCipher(number = 1)),
        )
        every {
            ciphers.filterAndOrganize(
                searchTypeData = SearchTypeData.Vault.All,
                searchTerm = "",
            )
        } returns ciphers
        every {
            ciphers.toFilteredList(vaultFilterType = VaultFilterType.AllVaults)
        } returns ciphers
        every {
            ciphers.toViewState(
                searchTerm = "",
                baseIconUrl = "https://icons.bitwarden.net",
                isIconLoadingDisabled = false,
                isAutofill = false,
                hasMasterPassword = true,
                isPremiumUser = true,
                isVfo1FoundationEnabled = true,
            )
        } returns expectedViewState
        mutableVaultDataStateFlow.tryEmit(
            value = DataState.Pending(
                data = VaultData(
                    decryptCipherListResult = createMockDecryptCipherListResult(
                        number = 1,
                        successes = ciphers,
                    ),
                    folderViewList = listOf(createMockFolderView(number = 1)),
                    collectionViewList = listOf(createMockCollectionView(number = 1)),
                    sendViewList = listOf(createMockSendView(number = 1)),
                ),
            ),
        )

        val viewModel = createViewModel()

        assertEquals(
            DEFAULT_STATE.copy(
                viewState = SearchState.ViewState.Content(
                    displayItems = persistentListOf(
                        createMockDisplayItemForCipher(number = 1),
                    ),
                ),
            ),
            viewModel.stateFlow.value,
        )
    }

    @Test
    fun `vaultDataStateFlow Pending with empty data should update state to Empty`() = runTest {
        mutableVaultDataStateFlow.tryEmit(
            value = DataState.Pending(
                data = VaultData(
                    decryptCipherListResult = createMockDecryptCipherListResult(number = 1),
                    folderViewList = listOf(createMockFolderView(number = 1)),
                    collectionViewList = listOf(createMockCollectionView(number = 1)),
                    sendViewList = listOf(createMockSendView(number = 1)),
                ),
            ),
        )

        val viewModel = createViewModel()

        assertEquals(
            DEFAULT_STATE.copy(viewState = SearchState.ViewState.Empty(message = null)),
            viewModel.stateFlow.value,
        )
    }

    @Test
    fun `vaultDataStateFlow Pending with trash data should update state to Empty`() = runTest {
        mutableVaultDataStateFlow.tryEmit(
            value = DataState.Pending(
                data = VaultData(
                    decryptCipherListResult = createMockDecryptCipherListResult(
                        number = 1,
                        successes = listOf(createMockCipherListView(number = 1, isDeleted = true)),
                    ),
                    folderViewList = listOf(createMockFolderView(number = 1)),
                    collectionViewList = listOf(createMockCollectionView(number = 1)),
                    sendViewList = listOf(createMockSendView(number = 1)),
                ),
            ),
        )

        val viewModel = createViewModel()

        assertEquals(
            DEFAULT_STATE.copy(viewState = SearchState.ViewState.Empty(message = null)),
            viewModel.stateFlow.value,
        )
    }

    @Test
    fun `vaultDataStateFlow Error without data should update state to Error`() = runTest {
        val dataState = DataState.Error<VaultData>(
            error = IllegalStateException(),
        )

        val viewModel = createViewModel()

        mutableVaultDataStateFlow.tryEmit(value = dataState)
        assertEquals(
            DEFAULT_STATE.copy(
                viewState = SearchState.ViewState.Error(
                    message = BitwardenString.generic_error_message.asText(),
                ),
            ),
            viewModel.stateFlow.value,
        )
    }

    @Test
    fun `vaultDataStateFlow Error with data should update state to Content`() = runTest {
        setupMockUri()
        val ciphers = listOf(createMockCipherListView(number = 1))
        val expectedViewState = SearchState.ViewState.Content(
            displayItems = persistentListOf(createMockDisplayItemForCipher(number = 1)),
        )
        every {
            ciphers.filterAndOrganize(
                searchTypeData = SearchTypeData.Vault.All,
                searchTerm = "",
            )
        } returns ciphers
        every {
            ciphers.toFilteredList(vaultFilterType = VaultFilterType.AllVaults)
        } returns ciphers
        every {
            ciphers.toViewState(
                searchTerm = "",
                baseIconUrl = "https://icons.bitwarden.net",
                isIconLoadingDisabled = false,
                isAutofill = false,
                hasMasterPassword = true,
                isPremiumUser = true,
                isVfo1FoundationEnabled = true,
            )
        } returns expectedViewState
        val dataState = DataState.Error(
            data = VaultData(
                decryptCipherListResult = createMockDecryptCipherListResult(number = 1),
                folderViewList = listOf(createMockFolderView(number = 1)),
                collectionViewList = listOf(createMockCollectionView(number = 1)),
                sendViewList = listOf(createMockSendView(number = 1)),
            ),
            error = IllegalStateException(),
        )

        val viewModel = createViewModel()

        mutableVaultDataStateFlow.tryEmit(value = dataState)
        assertEquals(
            DEFAULT_STATE.copy(viewState = expectedViewState),
            viewModel.stateFlow.value,
        )

        unmockkStatic(Uri::class)
    }

    @Test
    fun `vaultDataStateFlow Error with empty data should update state to Empty`() = runTest {
        val dataState = DataState.Error(
            data = VaultData(
                decryptCipherListResult = createMockDecryptCipherListResult(
                    number = 1,
                    successes = emptyList(),
                ),
                folderViewList = emptyList(),
                collectionViewList = emptyList(),
                sendViewList = emptyList(),
            ),
            error = IllegalStateException(),
        )

        val viewModel = createViewModel()

        mutableVaultDataStateFlow.tryEmit(value = dataState)
        assertEquals(
            DEFAULT_STATE.copy(
                viewState = SearchState.ViewState.Empty(message = null),
            ),
            viewModel.stateFlow.value,
        )
    }

    @Test
    fun `vaultDataStateFlow Error with trash data should update state to Empty`() = runTest {
        val dataState = DataState.Error(
            data = VaultData(
                decryptCipherListResult = createMockDecryptCipherListResult(
                    number = 1,
                    successes = listOf(createMockCipherListView(number = 1, isDeleted = true)),
                ),
                folderViewList = listOf(createMockFolderView(number = 1)),
                collectionViewList = listOf(createMockCollectionView(number = 1)),
                sendViewList = listOf(createMockSendView(number = 1)),
            ),
            error = IllegalStateException(),
        )

        val viewModel = createViewModel()

        mutableVaultDataStateFlow.tryEmit(value = dataState)
        assertEquals(
            DEFAULT_STATE.copy(
                viewState = SearchState.ViewState.Empty(message = null),
            ),
            viewModel.stateFlow.value,
        )
    }

    @Test
    fun `vaultDataStateFlow NoNetwork without data should update state to Error`() = runTest {
        val dataState = DataState.NoNetwork<VaultData>()

        val viewModel = createViewModel()

        mutableVaultDataStateFlow.tryEmit(value = dataState)
        assertEquals(
            DEFAULT_STATE.copy(
                viewState = SearchState.ViewState.Error(
                    message = BitwardenString.internet_connection_required_title
                        .asText()
                        .concat(
                            " ".asText(),
                            BitwardenString.internet_connection_required_message.asText(),
                        ),
                ),
            ),
            viewModel.stateFlow.value,
        )
    }

    @Test
    fun `vaultDataStateFlow NoNetwork with data should update state to Content`() = runTest {
        setupMockUri()
        val ciphers = listOf(createMockCipherListView(number = 1))
        val expectedViewState = SearchState.ViewState.Content(
            displayItems = persistentListOf(createMockDisplayItemForCipher(number = 1)),
        )
        every {
            ciphers.filterAndOrganize(
                searchTypeData = SearchTypeData.Vault.All,
                searchTerm = "",
            )
        } returns ciphers
        every {
            ciphers.toFilteredList(vaultFilterType = VaultFilterType.AllVaults)
        } returns ciphers
        every {
            ciphers.toViewState(
                searchTerm = "",
                baseIconUrl = "https://icons.bitwarden.net",
                isIconLoadingDisabled = false,
                isAutofill = false,
                hasMasterPassword = true,
                isPremiumUser = true,
                isVfo1FoundationEnabled = true,
            )
        } returns expectedViewState
        val dataState = DataState.NoNetwork(
            data = VaultData(
                decryptCipherListResult = createMockDecryptCipherListResult(
                    number = 1,
                    successes = ciphers,
                ),
                folderViewList = listOf(createMockFolderView(number = 1)),
                collectionViewList = listOf(createMockCollectionView(number = 1)),
                sendViewList = listOf(createMockSendView(number = 1)),
            ),
        )

        val viewModel = createViewModel()

        mutableVaultDataStateFlow.tryEmit(value = dataState)
        assertEquals(
            DEFAULT_STATE.copy(
                viewState = SearchState.ViewState.Content(
                    displayItems = persistentListOf(
                        createMockDisplayItemForCipher(number = 1),
                    ),
                ),
            ),
            viewModel.stateFlow.value,
        )

        unmockkStatic(Uri::class)
    }

    @Test
    fun `vaultDataStateFlow NoNetwork with empty data should update state to Empty`() = runTest {
        val dataState = DataState.NoNetwork(
            data = VaultData(
                decryptCipherListResult = createMockDecryptCipherListResult(
                    number = 1,
                    successes = emptyList(),
                ),
                folderViewList = emptyList(),
                collectionViewList = emptyList(),
                sendViewList = emptyList(),
            ),
        )

        val viewModel = createViewModel()

        mutableVaultDataStateFlow.tryEmit(value = dataState)
        assertEquals(
            DEFAULT_STATE.copy(
                viewState = SearchState.ViewState.Empty(message = null),
            ),
            viewModel.stateFlow.value,
        )
    }

    @Test
    fun `vaultDataStateFlow NoNetwork with trash data should update state to Empty`() = runTest {
        val dataState = DataState.NoNetwork(
            data = VaultData(
                decryptCipherListResult = createMockDecryptCipherListResult(
                    number = 1,
                    successes = listOf(createMockCipherListView(number = 1, isDeleted = true)),
                ),
                folderViewList = listOf(createMockFolderView(number = 1)),
                collectionViewList = listOf(createMockCollectionView(number = 1)),
                sendViewList = listOf(createMockSendView(number = 1)),
            ),
        )

        val viewModel = createViewModel()

        mutableVaultDataStateFlow.tryEmit(value = dataState)
        assertEquals(
            DEFAULT_STATE.copy(
                viewState = SearchState.ViewState.Empty(message = null),
            ),
            viewModel.stateFlow.value,
        )
    }

    @Test
    fun `icon loading state updates should update isIconLoadingDisabled`() = runTest {
        val viewModel = createViewModel()
        assertFalse(viewModel.stateFlow.value.isIconLoadingDisabled)

        mutableIsIconLoadingDisabledFlow.value = true
        assertTrue(viewModel.stateFlow.value.isIconLoadingDisabled)
    }

    @Test
    fun `premiumTrialStateFlow updates should update isPremiumTrialActive`() = runTest {
        val viewModel = createViewModel()
        assertFalse(viewModel.stateFlow.value.isPremiumTrialActive)

        mutablePremiumTrialStateFlow.value = PremiumTrialState.Active(
            endDate = Instant.parse("2023-11-26T12:00:00Z"),
            daysRemaining = 30,
        )
        assertTrue(viewModel.stateFlow.value.isPremiumTrialActive)

        mutablePremiumTrialStateFlow.value = PremiumTrialState.Ended(
            endDate = Instant.parse("2023-11-26T12:00:00Z"),
        )
        assertFalse(viewModel.stateFlow.value.isPremiumTrialActive)
    }

    @Test
    fun `SnackbarDataReceive should update emit ShowSnackbar`() = runTest {
        val viewModel = createViewModel()
        val snackbarData = BitwardenSnackbarData(message = "Test".asText())
        viewModel.eventFlow.test {
            mutableSnackbarDataFlow.tryEmit(snackbarData)
            assertEquals(SearchEvent.ShowSnackbar(data = snackbarData), awaitItem())
        }
    }

    @Suppress("MaxLineLength")
    @Test
    fun `RESTRICT_ITEM_TYPES policy changes should update restrictItemTypesPolicyOrgIds accordingly`() =
        runTest {
            val viewModel = createViewModel()
            assertEquals(
                DEFAULT_STATE.copy(restrictItemTypesPolicyOrgIds = persistentListOf()),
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
                DEFAULT_STATE.copy(
                    restrictItemTypesPolicyOrgIds = persistentListOf("Test Organization"),
                ),
                viewModel.stateFlow.value,
            )
        }

    @Test
    fun `DecryptCipherErrorReceive should display error dialog`() = runTest {
        val viewModel = createViewModel()
        val throwable = Throwable("Decryption failed")
        viewModel.trySendAction(
            SearchAction.Internal.DecryptCipherErrorReceive(
                error = throwable,
            ),
        )
        assertEquals(
            DEFAULT_STATE.copy(
                dialogState = SearchState.DialogState.Error(
                    title = BitwardenString.decryption_error.asText(),
                    message = BitwardenString.failed_to_decrypt_cipher_contact_support.asText(),
                    throwable = throwable,
                ),
            ),
            viewModel.stateFlow.value,
        )
    }

    @Suppress("CyclomaticComplexMethod")
    private fun createViewModel(
        initialState: SearchState? = null,
        searchType: SearchTypeData? = initialState?.searchType,
    ): SearchViewModel = SearchViewModel(
        route = VaultUnlockedGraph.SearchRoute(
            searchType = when (searchType) {
                SearchTypeData.Sends.All -> SearchType.Sends.All
                SearchTypeData.Sends.Files -> SearchType.Sends.Files
                SearchTypeData.Sends.Texts -> SearchType.Sends.Texts
                SearchTypeData.Vault.All -> SearchType.Vault.All
                SearchTypeData.Vault.Archive -> SearchType.Vault.Archive
                SearchTypeData.Vault.Cards -> SearchType.Vault.Cards
                is SearchTypeData.Vault.Collection -> SearchType.Vault.Collection(
                    collectionId = searchType.collectionId,
                )

                is SearchTypeData.Vault.Folder -> SearchType.Vault.Folder(
                    folderId = searchType.folderId,
                )

                SearchTypeData.Vault.Identities -> SearchType.Vault.Identities
                SearchTypeData.Vault.Logins -> SearchType.Vault.Logins
                SearchTypeData.Vault.NoFolder -> SearchType.Vault.NoFolder
                SearchTypeData.Vault.SecureNotes -> SearchType.Vault.SecureNotes
                SearchTypeData.Vault.SshKeys -> SearchType.Vault.SshKeys
                SearchTypeData.Vault.BankAccounts -> SearchType.Vault.BankAccounts
                SearchTypeData.Vault.Licenses -> SearchType.Vault.Licenses
                SearchTypeData.Vault.Passports -> SearchType.Vault.Passports
                SearchTypeData.Vault.Trash -> SearchType.Vault.Trash
                SearchTypeData.Vault.VerificationCodes -> SearchType.Vault.VerificationCodes
                null -> SearchType.Vault.All
            },
        ),
        savedStateHandle = SavedStateHandle().apply {
            set("state", initialState)
        },
        clock = clock,
        vaultRepo = vaultRepository,
        authRepo = authRepository,
        environmentRepo = environmentRepository,
        settingsRepo = settingsRepository,
        clipboardManager = clipboardManager,
        policyManager = policyManager,
        specialCircumstanceManager = specialCircumstanceManager,
        accessibilitySelectionManager = accessibilitySelectionManager,
        autofillSelectionManager = autofillSelectionManager,
        organizationEventManager = organizationEventManager,
        premiumStateManager = premiumStateManager,
        premiumTrialManager = premiumTrialManager,
        featureFlagManager = featureFlagManager,
        snackbarRelayManager = snackbarRelayManager,
    )

    /**
     * Generates and returns [CipherView] to be populated for autofill testing and sets up the
     * state to return that item.
     */
    private fun setupForAutofill(
        autofillSelectionData: AutofillSelectionData = AUTOFILL_SELECTION_DATA,
    ): CipherView {
        specialCircumstanceManager.specialCircumstance = SpecialCircumstance.AutofillSelection(
            autofillSelectionData = autofillSelectionData,
            shouldFinishWhenComplete = true,
        )
        val cipherListView = createMockCipherListView(number = 1)
        val ciphers = listOf(cipherListView)
        val expectedViewState = SearchState.ViewState.Content(
            displayItems = persistentListOf(createMockDisplayItemForCipher(number = 1)),
        )
        every {
            ciphers.filterAndOrganize(
                searchTypeData = SearchTypeData.Vault.All,
                searchTerm = "",
            )
        } returns ciphers
        every {
            ciphers.toFilteredList(vaultFilterType = VaultFilterType.AllVaults)
        } returns ciphers
        every {
            ciphers.toViewState(
                searchTerm = "",
                baseIconUrl = "https://icons.bitwarden.net",
                isIconLoadingDisabled = false,
                isAutofill = true,
                hasMasterPassword = true,
                isPremiumUser = true,
                isVfo1FoundationEnabled = true,
            )
        } returns expectedViewState
        val dataState = DataState.Loaded(
            data = VaultData(
                decryptCipherListResult = createMockDecryptCipherListResult(
                    number = 1,
                    successes = ciphers,
                ),
                folderViewList = listOf(createMockFolderView(number = 1)),
                collectionViewList = listOf(createMockCollectionView(number = 1)),
                sendViewList = listOf(createMockSendView(number = 1)),
            ),
        )
        mutableVaultDataStateFlow.value = dataState
        val cipherView = createMockCipherView(
            number = 1,
            fido2Credentials = createMockSdkFido2CredentialList(number = 1),
        )
        coEvery { vaultRepository.getCipher(CIPHER_ID) } returns GetCipherResult.Success(cipherView)
        return cipherView
    }

    private fun setupMockUri() {
        mockkStatic(Uri::class)
        val uriMock = mockk<Uri>()
        every { Uri.parse(any()) } returns uriMock
        every { uriMock.host } returns "www.mockuri.com"
    }
}

private val DEFAULT_STATE: SearchState = SearchState(
    searchTerm = "",
    searchType = SearchTypeData.Vault.All,
    viewState = SearchState.ViewState.Loading,
    dialogState = null,
    vaultFilterData = null,
    baseWebSendUrl = "https://send.bitwarden.com/#",
    baseIconUrl = "https://icons.bitwarden.net",
    isIconLoadingDisabled = false,
    hasMasterPassword = true,
    totpData = null,
    autofillSelectionData = null,
    isPremium = true,
    restrictItemTypesPolicyOrgIds = persistentListOf(),
    policyDisablesRemovePassword = false,
    isVfo1FoundationEnabled = true,
)

private val DEFAULT_ACCOUNT = UserState.Account(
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
    firstTimeState = FirstTimeState(showImportLoginsCard = true),
    isExportable = true,
    creationDate = null,
)
private val DEFAULT_USER_STATE = UserState(
    activeUserId = "activeUserId",
    accounts = listOf(DEFAULT_ACCOUNT),
)

private const val AUTOFILL_URI = "autofill-uri"

private const val CIPHER_ID = "mockId-1"

private val AUTOFILL_SELECTION_DATA =
    AutofillSelectionData(
        type = AutofillSelectionData.Type.LOGIN,
        framework = AutofillSelectionData.Framework.AUTOFILL,
        uri = AUTOFILL_URI,
    )

private val INITIAL_STATE_FOR_AUTOFILL =
    DEFAULT_STATE.copy(
        viewState = SearchState.ViewState.Content(
            displayItems = persistentListOf(createMockDisplayItemForCipher(number = 1)),
        ),
        autofillSelectionData = AUTOFILL_SELECTION_DATA,
    )

private val DEFAULT_EFFECTIVE_SEND_POLICY = EffectiveSendPolicy(
    allowedDomains = null,
    allowedSendTypes = null,
    deletionHours = null,
    disableHideEmail = false,
    disableSend = false,
    whoCanAccess = null,
)
