package com.x8bit.bitwarden.ui.platform.feature.settings.vault

import app.cash.turbine.test
import com.bitwarden.collections.CollectionView
import com.bitwarden.core.data.manager.BuildInfoManager
import com.bitwarden.core.data.repository.model.DataState
import com.bitwarden.core.data.repository.util.bufferedMutableSharedFlow
import com.bitwarden.data.repository.model.Environment
import com.bitwarden.policies.Policy
import com.bitwarden.policies.PolicyType
import com.bitwarden.ui.platform.base.BaseViewModelTest
import com.bitwarden.ui.platform.components.snackbar.model.BitwardenSnackbarData
import com.bitwarden.ui.platform.manager.snackbar.SnackbarRelayManager
import com.bitwarden.ui.platform.resource.BitwardenString
import com.bitwarden.ui.util.asText
import com.x8bit.bitwarden.data.auth.datasource.disk.model.OnboardingStatus
import com.x8bit.bitwarden.data.auth.repository.AuthRepository
import com.x8bit.bitwarden.data.auth.repository.model.Organization
import com.x8bit.bitwarden.data.auth.repository.model.UserState
import com.x8bit.bitwarden.data.auth.repository.model.VaultUnlockType
import com.x8bit.bitwarden.data.auth.repository.model.createMockOrganization
import com.x8bit.bitwarden.data.platform.manager.FirstTimeActionManager
import com.x8bit.bitwarden.data.platform.manager.PolicyManager
import com.x8bit.bitwarden.data.platform.manager.model.FirstTimeState
import com.x8bit.bitwarden.data.platform.repository.SettingsRepository
import com.x8bit.bitwarden.data.vault.datasource.sdk.model.createMockCollectionView
import com.x8bit.bitwarden.data.vault.datasource.sdk.model.createMockSdkPolicy
import com.x8bit.bitwarden.data.vault.repository.VaultRepository
import com.x8bit.bitwarden.ui.platform.model.SnackbarRelay
import io.mockk.every
import io.mockk.just
import io.mockk.mockk
import io.mockk.runs
import io.mockk.verify
import kotlinx.collections.immutable.persistentListOf
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

@Suppress("LargeClass")
class VaultSettingsViewModelTest : BaseViewModelTest() {
    private val buildInfoManager = mockk<BuildInfoManager> {
        every { isFdroid } returns false
    }
    private val mutableFirstTimeStateFlow = MutableStateFlow(DEFAULT_FIRST_TIME_STATE)
    private val firstTimeActionManager = mockk<FirstTimeActionManager> {
        every { currentOrDefaultUserFirstTimeState } returns DEFAULT_FIRST_TIME_STATE
        every { firstTimeStateFlow } returns mutableFirstTimeStateFlow
        every { storeShowImportLoginsSettingsBadge(any()) } just runs
    }
    private val mutablePoliciesFlow = bufferedMutableSharedFlow<List<Policy>>()
    private val policyManager = mockk<PolicyManager> {
        every { getActivePolicies(any()) } returns emptyList()
        every { getActivePoliciesFlow(any()) } returns mutablePoliciesFlow
    }

    private val mutableSnackbarSharedFlow = bufferedMutableSharedFlow<BitwardenSnackbarData>()
    private val snackbarRelayManager = mockk<SnackbarRelayManager<SnackbarRelay>> {
        every {
            getSnackbarDataFlow(SnackbarRelay.LOGINS_IMPORTED)
        } returns mutableSnackbarSharedFlow
    }
    private val mutableUserStateFlow = MutableStateFlow<UserState?>(null)
    private val authRepository = mockk<AuthRepository> {
        every { userStateFlow } returns mutableUserStateFlow
    }
    private val mutableCollectionsStateFlow =
        MutableStateFlow<DataState<List<CollectionView>>>(DataState.Loading)
    private val vaultRepository = mockk<VaultRepository> {
        every { collectionsStateFlow } returns mutableCollectionsStateFlow
    }
    private val mutableDefaultOrgIdFlow = MutableStateFlow<String?>(null)
    private val mutableDefaultCollectionIdFlow = MutableStateFlow<String?>(null)
    private val settingsRepository = mockk<SettingsRepository> {
        every { defaultItemOrganizationIdStateFlow } returns mutableDefaultOrgIdFlow
        every { defaultItemCollectionIdStateFlow } returns mutableDefaultCollectionIdFlow
        every { defaultItemOrganizationId } answers { mutableDefaultOrgIdFlow.value }
        every { defaultItemOrganizationId = any() } answers {
            val newOrgId = firstArg<String?>()
            if (newOrgId == null || newOrgId != mutableDefaultOrgIdFlow.value) {
                mutableDefaultCollectionIdFlow.value = null
            }
            mutableDefaultOrgIdFlow.value = newOrgId
        }
        every { defaultItemCollectionId } answers { mutableDefaultCollectionIdFlow.value }
        every { defaultItemCollectionId = any() } answers {
            mutableDefaultCollectionIdFlow.value = firstArg<String?>()
        }
    }

    @Test
    fun `BackClick should emit NavigateBack`() = runTest {
        val viewModel = createViewModel()
        viewModel.eventFlow.test {
            viewModel.trySendAction(VaultSettingsAction.BackClick)
            assertEquals(VaultSettingsEvent.NavigateBack, awaitItem())
        }
    }

    @Test
    fun `ExportVaultClick should emit NavigateToExportVault`() = runTest {
        val viewModel = createViewModel()
        viewModel.eventFlow.test {
            viewModel.trySendAction(VaultSettingsAction.ExportVaultClick)
            assertEquals(
                VaultSettingsEvent.NavigateToExportVault,
                awaitItem(),
            )
        }
    }

    @Test
    fun `ImportItemsClick should emit NavigateToImportVault when policy is not empty`() = runTest {
        every {
            policyManager.getActivePolicies(PolicyType.ORGANIZATION_DATA_OWNERSHIP)
        } returns listOf(
            createMockSdkPolicy(
                organizationId = "org-1",
                type = PolicyType.ORGANIZATION_DATA_OWNERSHIP,
                enabled = true,
            ),
        )

        val viewModel = createViewModel()
        viewModel.eventFlow.test {
            viewModel.trySendAction(VaultSettingsAction.ImportItemsClick)
            assertEquals(
                VaultSettingsEvent.NavigateToImportVault,
                awaitItem(),
            )
        }
    }

    @Test
    fun `ImportItemsClick should emit NavigateToImportItems when policy is empty`() = runTest {
        val viewModel = createViewModel()
        viewModel.eventFlow.test {
            viewModel.trySendAction(VaultSettingsAction.ImportItemsClick)
            assertEquals(
                VaultSettingsEvent.NavigateToImportItems,
                awaitItem(),
            )
        }
    }

    @Test
    fun `shouldShowImportCard should update when first time state changes`() = runTest {
        val viewModel = createViewModel()
        assertTrue(viewModel.stateFlow.value.showImportActionCard)
        mutableFirstTimeStateFlow.update {
            it.copy(showImportLoginsCardInSettings = false)
        }
        assertFalse(viewModel.stateFlow.value.showImportActionCard)
    }

    @Suppress("MaxLineLength")
    @Test
    fun `ImportLoginsCardCtaClick action should set repository value to false and send navigation event`() =
        runTest {
            val viewModel = createViewModel()
            viewModel.eventFlow.test {
                viewModel.trySendAction(VaultSettingsAction.ImportLoginsCardCtaClick)
                assertEquals(
                    VaultSettingsEvent.NavigateToImportVault,
                    awaitItem(),
                )
            }
            verify(exactly = 0) {
                firstTimeActionManager.storeShowImportLoginsSettingsBadge(showBadge = false)
            }
        }

    @Test
    fun `ImportLoginsCardDismissClick action should set repository value to false `() = runTest {
        val viewModel = createViewModel()
        viewModel.trySendAction(VaultSettingsAction.ImportLoginsCardDismissClick)
        verify(exactly = 1) {
            firstTimeActionManager.storeShowImportLoginsSettingsBadge(showBadge = false)
        }
    }

    @Suppress("MaxLineLength")
    @Test
    fun `ImportLoginsCardDismissClick action should not set repository value to false if already false`() =
        runTest {
            mutableFirstTimeStateFlow.update { it.copy(showImportLoginsCardInSettings = false) }
            val viewModel = createViewModel()
            viewModel.trySendAction(VaultSettingsAction.ImportLoginsCardDismissClick)
            verify(exactly = 0) {
                firstTimeActionManager.storeShowImportLoginsSettingsBadge(showBadge = false)
            }
        }

    @Test
    fun `SnackbarDataReceived action should send snackbar event`() = runTest {
        val viewModel = createViewModel()
        val expectedSnackbarData = BitwardenSnackbarData(message = "test message".asText())
        viewModel.eventFlow.test {
            mutableSnackbarSharedFlow.tryEmit(expectedSnackbarData)
            assertEquals(VaultSettingsEvent.ShowSnackbar(expectedSnackbarData), awaitItem())
        }
    }

    @Test
    fun `showImportItemsChevron should display based on policies`() = runTest {
        val viewModel = createViewModel()
        viewModel.stateFlow.test {
            // Verify chevron is shown when there are no policies (default state)
            assertEquals(
                VaultSettingsState(showImportActionCard = true, showImportItemsChevron = true),
                awaitItem(),
            )

            // Verify chevron is hidden when policies exist
            mutablePoliciesFlow.tryEmit(
                listOf(
                    createMockSdkPolicy(
                        organizationId = "org-1",
                        type = PolicyType.ORGANIZATION_DATA_OWNERSHIP,
                        enabled = true,
                    ),
                ),
            )
            assertEquals(
                VaultSettingsState(showImportActionCard = true, showImportItemsChevron = false),
                awaitItem(),
            )

            // Verify chevron is hidden when there are no policies
            mutablePoliciesFlow.tryEmit(emptyList())
            assertEquals(
                VaultSettingsState(showImportActionCard = true, showImportItemsChevron = true),
                awaitItem(),
            )
        }
    }

    @Test
    fun `showImportItemsChevron should be false when policy exists`() {
        val viewModel = createViewModel()
        mutablePoliciesFlow.tryEmit(
            listOf(
                createMockSdkPolicy(
                    organizationId = "org-1",
                    type = PolicyType.ORGANIZATION_DATA_OWNERSHIP,
                    enabled = true,
                ),
            ),
        )
        assertEquals(
            VaultSettingsState(showImportActionCard = true, showImportItemsChevron = false),
            viewModel.stateFlow.value,
        )
    }

    @Test
    fun `showImportItemsChevron should be false when isFdroid is true`() {
        every { buildInfoManager.isFdroid } returns true
        val viewModel = createViewModel()
        assertEquals(
            VaultSettingsState(
                showImportActionCard = true,
                showImportItemsChevron = false,
            ),
            viewModel.stateFlow.value,
        )
    }

    @Test
    fun `ImportItemsClick should emit NavigateToImportVault when isFdroid is true`() =
        runTest {
            every { buildInfoManager.isFdroid } returns true
            val viewModel = createViewModel()
            viewModel.eventFlow.test {
                viewModel.trySendAction(VaultSettingsAction.ImportItemsClick)
                assertEquals(
                    VaultSettingsEvent.NavigateToImportVault,
                    awaitItem(),
                )
            }
        }

    @Test
    fun `default owner settings should be hidden without enabled confirmed organizations`() =
        runTest {
            mutableUserStateFlow.value = createUserState(
                organizations = listOf(
                    createMockOrganization(number = 1, id = "org-disabled", isEnabled = false),
                ),
            )
            val viewModel = createViewModel()

            viewModel.stateFlow.test {
                assertEquals(
                    VaultSettingsState(
                        showImportActionCard = true,
                        showImportItemsChevron = true,
                        availableOwners = persistentListOf(),
                        selectedOwnerId = null,
                        availableCollections = persistentListOf(),
                        selectedCollectionId = null,
                        isPersonalOwnershipDisabled = false,
                    ),
                    awaitItem(),
                )
            }
        }

    @Test
    fun `default owner and collection should filter disabled orgs and read-only collections`() =
        runTest {
            val enabledOrg = createMockOrganization(
                number = 1,
                id = "org-1",
                name = "Acme",
                isEnabled = true,
            )
            val disabledOrg = createMockOrganization(
                number = 2,
                id = "org-2",
                name = "Disabled",
                isEnabled = false,
            )
            mutableUserStateFlow.value = createUserState(
                organizations = listOf(enabledOrg, disabledOrg),
            )
            mutableCollectionsStateFlow.value = DataState.Loaded(
                data = listOf(
                    createMockCollectionView(number = 1, name = "Writable", readOnly = false)
                        .copy(id = "col-1", organizationId = "org-1"),
                    createMockCollectionView(number = 2, name = "ReadOnly", readOnly = true)
                        .copy(id = "col-ro", organizationId = "org-1"),
                    createMockCollectionView(number = 3, name = "OtherOrg", readOnly = false)
                        .copy(id = "col-other", organizationId = "org-2"),
                ),
            )
            mutableDefaultOrgIdFlow.value = "org-1"
            mutableDefaultCollectionIdFlow.value = "col-1"

            val viewModel = createViewModel()
            viewModel.stateFlow.test {
                assertEquals(
                    VaultSettingsState(
                        showImportActionCard = true,
                        showImportItemsChevron = true,
                        availableOwners = persistentListOf(
                            VaultSettingsState.OwnerOption(
                                id = null,
                                name = BitwardenString.my_vault.asText(),
                            ),
                            VaultSettingsState.OwnerOption(id = "org-1", name = "Acme".asText()),
                        ),
                        selectedOwnerId = "org-1",
                        availableCollections = persistentListOf(
                            VaultSettingsState.CollectionOption(
                                id = null,
                                name = BitwardenString.none.asText(),
                            ),
                            VaultSettingsState.CollectionOption(
                                id = "col-1",
                                name = "Writable".asText(),
                            ),
                        ),
                        selectedCollectionId = "col-1",
                        isPersonalOwnershipDisabled = false,
                    ),
                    awaitItem(),
                )
            }
        }

    @Test
    fun `default owner should omit My vault and select first org under ownership policy`() =
        runTest {
            every {
                policyManager.getActivePolicies(type = PolicyType.ORGANIZATION_DATA_OWNERSHIP)
            } returns listOf(
                createMockSdkPolicy(
                    organizationId = "org-1",
                    type = PolicyType.ORGANIZATION_DATA_OWNERSHIP,
                    enabled = true,
                ),
            )
            mutableUserStateFlow.value = createUserState(
                organizations = listOf(
                    createMockOrganization(
                        number = 1,
                        id = "org-1",
                        name = "Acme",
                        isEnabled = true,
                    ),
                ),
            )
            mutableCollectionsStateFlow.value = DataState.Loaded(
                data = listOf(
                    createMockCollectionView(number = 1, name = "General", readOnly = false)
                        .copy(id = "col-1", organizationId = "org-1"),
                ),
            )

            val viewModel = createViewModel()
            viewModel.stateFlow.test {
                assertEquals(
                    VaultSettingsState(
                        showImportActionCard = true,
                        showImportItemsChevron = false,
                        availableOwners = persistentListOf(
                            VaultSettingsState.OwnerOption(id = "org-1", name = "Acme".asText()),
                        ),
                        selectedOwnerId = "org-1",
                        availableCollections = persistentListOf(
                            VaultSettingsState.CollectionOption(
                                id = null,
                                name = BitwardenString.none.asText(),
                            ),
                            VaultSettingsState.CollectionOption(
                                id = "col-1",
                                name = "General".asText(),
                            ),
                        ),
                        selectedCollectionId = null,
                        isPersonalOwnershipDisabled = true,
                    ),
                    awaitItem(),
                )
            }
        }

    @Test
    fun `default owner should restrict options to policy orgs while keeping saved non-policy`() =
        runTest {
            every {
                policyManager.getActivePolicies(type = PolicyType.ORGANIZATION_DATA_OWNERSHIP)
            } returns listOf(
                createMockSdkPolicy(
                    organizationId = "org-policy",
                    type = PolicyType.ORGANIZATION_DATA_OWNERSHIP,
                    enabled = true,
                ),
            )
            mutableUserStateFlow.value = createUserState(
                organizations = listOf(
                    createMockOrganization(
                        number = 1,
                        id = "org-policy",
                        name = "Policy Org",
                        isEnabled = true,
                    ),
                    createMockOrganization(
                        number = 2,
                        id = "org-free",
                        name = "Other Org",
                        isEnabled = true,
                    ),
                ),
            )
            mutableCollectionsStateFlow.value = DataState.Loaded(
                data = listOf(
                    createMockCollectionView(number = 1, name = "Policy Col", readOnly = false)
                        .copy(id = "col-policy", organizationId = "org-policy"),
                    createMockCollectionView(number = 2, name = "Other Col", readOnly = false)
                        .copy(id = "col-free", organizationId = "org-free"),
                ),
            )
            mutableDefaultOrgIdFlow.value = "org-free"
            mutableDefaultCollectionIdFlow.value = "col-free"

            val viewModel = createViewModel()
            viewModel.stateFlow.test {
                assertEquals(
                    VaultSettingsState(
                        showImportActionCard = true,
                        showImportItemsChevron = false,
                        availableOwners = persistentListOf(
                            VaultSettingsState.OwnerOption(
                                id = "org-policy",
                                name = "Policy Org".asText(),
                            ),
                        ),
                        selectedOwnerId = "org-policy",
                        availableCollections = persistentListOf(
                            VaultSettingsState.CollectionOption(
                                id = null,
                                name = BitwardenString.none.asText(),
                            ),
                            VaultSettingsState.CollectionOption(
                                id = "col-policy",
                                name = "Policy Col".asText(),
                            ),
                        ),
                        selectedCollectionId = null,
                        isPersonalOwnershipDisabled = true,
                    ),
                    awaitItem(),
                )
            }
            verify(exactly = 0) { settingsRepository.defaultItemOrganizationId = null }
            verify(exactly = 0) { settingsRepository.defaultItemCollectionId = null }
            assertEquals("org-free", mutableDefaultOrgIdFlow.value)
            assertEquals("col-free", mutableDefaultCollectionIdFlow.value)
        }

    @Test
    fun `DefaultCollectionSelect null under policy org should keep saved non-policy`() =
        runTest {
            every {
                policyManager.getActivePolicies(type = PolicyType.ORGANIZATION_DATA_OWNERSHIP)
            } returns listOf(
                createMockSdkPolicy(
                    organizationId = "org-policy",
                    type = PolicyType.ORGANIZATION_DATA_OWNERSHIP,
                    enabled = true,
                ),
            )
            mutableUserStateFlow.value = createUserState(
                organizations = listOf(
                    createMockOrganization(
                        number = 1,
                        id = "org-policy",
                        name = "Policy Org",
                        isEnabled = true,
                    ),
                    createMockOrganization(
                        number = 2,
                        id = "org-free",
                        name = "Other Org",
                        isEnabled = true,
                    ),
                ),
            )
            mutableCollectionsStateFlow.value = DataState.Loaded(
                data = listOf(
                    createMockCollectionView(number = 1, name = "Policy Col", readOnly = false)
                        .copy(id = "col-policy", organizationId = "org-policy"),
                    createMockCollectionView(number = 2, name = "Other Col", readOnly = false)
                        .copy(id = "col-free", organizationId = "org-free"),
                ),
            )
            mutableDefaultOrgIdFlow.value = "org-free"
            mutableDefaultCollectionIdFlow.value = "col-free"

            val viewModel = createViewModel()
            viewModel.stateFlow.test {
                assertEquals(
                    VaultSettingsState(
                        showImportActionCard = true,
                        showImportItemsChevron = false,
                        availableOwners = persistentListOf(
                            VaultSettingsState.OwnerOption(
                                id = "org-policy",
                                name = "Policy Org".asText(),
                            ),
                        ),
                        selectedOwnerId = "org-policy",
                        availableCollections = persistentListOf(
                            VaultSettingsState.CollectionOption(
                                id = null,
                                name = BitwardenString.none.asText(),
                            ),
                            VaultSettingsState.CollectionOption(
                                id = "col-policy",
                                name = "Policy Col".asText(),
                            ),
                        ),
                        selectedCollectionId = null,
                        isPersonalOwnershipDisabled = true,
                    ),
                    awaitItem(),
                )

                viewModel.trySendAction(
                    VaultSettingsAction.DefaultCollectionSelect(collectionId = null),
                )
                expectNoEvents()
            }
            verify(exactly = 0) { settingsRepository.defaultItemOrganizationId = any() }
            verify(exactly = 0) { settingsRepository.defaultItemCollectionId = any() }
            assertEquals("org-free", mutableDefaultOrgIdFlow.value)
            assertEquals("col-free", mutableDefaultCollectionIdFlow.value)
        }

    @Test
    fun `switching user without emitted policies should not leak previous user policies`() =
        runTest {
            val org1 = createMockOrganization(
                number = 1,
                id = "org-1",
                name = "Org One",
                isEnabled = true,
            )
            val org2 = createMockOrganization(
                number = 2,
                id = "org-2",
                name = "Org Two",
                isEnabled = true,
            )
            mutableUserStateFlow.value = createUserState(
                userId = "user-1",
                organizations = listOf(org1),
            )
            val viewModel = createViewModel()

            viewModel.stateFlow.test {
                assertEquals(
                    VaultSettingsState(
                        showImportActionCard = true,
                        showImportItemsChevron = true,
                        availableOwners = persistentListOf(
                            VaultSettingsState.OwnerOption(
                                id = null,
                                name = BitwardenString.my_vault.asText(),
                            ),
                            VaultSettingsState.OwnerOption(
                                id = "org-1",
                                name = "Org One".asText(),
                            ),
                        ),
                        selectedOwnerId = null,
                        availableCollections = persistentListOf(),
                        selectedCollectionId = null,
                        isPersonalOwnershipDisabled = false,
                    ),
                    awaitItem(),
                )

                mutablePoliciesFlow.tryEmit(
                    listOf(
                        createMockSdkPolicy(
                            organizationId = "org-1",
                            type = PolicyType.ORGANIZATION_DATA_OWNERSHIP,
                            enabled = true,
                        ),
                    ),
                )
                assertEquals(
                    VaultSettingsState(
                        showImportActionCard = true,
                        showImportItemsChevron = false,
                        availableOwners = persistentListOf(
                            VaultSettingsState.OwnerOption(
                                id = "org-1",
                                name = "Org One".asText(),
                            ),
                        ),
                        selectedOwnerId = "org-1",
                        availableCollections = persistentListOf(
                            VaultSettingsState.CollectionOption(
                                id = null,
                                name = BitwardenString.none.asText(),
                            ),
                        ),
                        selectedCollectionId = null,
                        isPersonalOwnershipDisabled = true,
                    ),
                    awaitItem(),
                )

                // New user has no emitted policy yet; user-1's policy must not leak.
                mutableUserStateFlow.value = createUserState(
                    userId = "user-2",
                    organizations = listOf(org2),
                )
                assertEquals(
                    VaultSettingsState(
                        showImportActionCard = true,
                        showImportItemsChevron = true,
                        availableOwners = persistentListOf(
                            VaultSettingsState.OwnerOption(
                                id = null,
                                name = BitwardenString.my_vault.asText(),
                            ),
                            VaultSettingsState.OwnerOption(
                                id = "org-2",
                                name = "Org Two".asText(),
                            ),
                        ),
                        selectedOwnerId = null,
                        availableCollections = persistentListOf(),
                        selectedCollectionId = null,
                        isPersonalOwnershipDisabled = false,
                    ),
                    awaitItem(),
                )
            }
        }

    @Test
    fun `safe auto-reset should clear invalid saved defaults only when collections loaded`() =
        runTest {
            mutableUserStateFlow.value = createUserState(
                organizations = listOf(
                    createMockOrganization(
                        number = 1,
                        id = "org-1",
                        name = "Acme",
                        isEnabled = true,
                    ),
                ),
            )
            mutableDefaultOrgIdFlow.value = "org-missing"
            mutableDefaultCollectionIdFlow.value = "col-missing"

            val viewModel = createViewModel()
            viewModel.stateFlow.test {
                // Not loaded yet: do not clear.
                assertEquals(
                    VaultSettingsState(
                        showImportActionCard = true,
                        showImportItemsChevron = true,
                        availableOwners = persistentListOf(
                            VaultSettingsState.OwnerOption(
                                id = null,
                                name = BitwardenString.my_vault.asText(),
                            ),
                            VaultSettingsState.OwnerOption(id = "org-1", name = "Acme".asText()),
                        ),
                        selectedOwnerId = null,
                        availableCollections = persistentListOf(),
                        selectedCollectionId = null,
                        isPersonalOwnershipDisabled = false,
                    ),
                    awaitItem(),
                )
                verify(exactly = 0) { settingsRepository.defaultItemOrganizationId = null }
                verify(exactly = 0) { settingsRepository.defaultItemCollectionId = null }

                // Loaded with missing org: clear org and collection.
                mutableCollectionsStateFlow.value = DataState.Loaded(data = emptyList())
                verify(exactly = 1) { settingsRepository.defaultItemOrganizationId = null }
                assertNull(mutableDefaultOrgIdFlow.value)
                assertNull(mutableDefaultCollectionIdFlow.value)

                // Loaded with valid org but read-only collection: clear only collection.
                mutableCollectionsStateFlow.value = DataState.Loading
                mutableDefaultOrgIdFlow.value = "org-1"
                mutableDefaultCollectionIdFlow.value = "col-ro"
                assertEquals(
                    VaultSettingsState(
                        showImportActionCard = true,
                        showImportItemsChevron = true,
                        availableOwners = persistentListOf(
                            VaultSettingsState.OwnerOption(
                                id = null,
                                name = BitwardenString.my_vault.asText(),
                            ),
                            VaultSettingsState.OwnerOption(id = "org-1", name = "Acme".asText()),
                        ),
                        selectedOwnerId = "org-1",
                        availableCollections = persistentListOf(
                            VaultSettingsState.CollectionOption(
                                id = null,
                                name = BitwardenString.none.asText(),
                            ),
                        ),
                        selectedCollectionId = null,
                        isPersonalOwnershipDisabled = false,
                    ),
                    expectMostRecentItem(),
                )
                mutableCollectionsStateFlow.value = DataState.Loaded(
                    data = listOf(
                        createMockCollectionView(number = 1, name = "RO", readOnly = true)
                            .copy(id = "col-ro", organizationId = "org-1"),
                    ),
                )
                verify(exactly = 1) { settingsRepository.defaultItemCollectionId = null }
                assertEquals("org-1", mutableDefaultOrgIdFlow.value)
                assertNull(mutableDefaultCollectionIdFlow.value)
                cancelAndIgnoreRemainingEvents()
            }
        }

    @Test
    fun `DefaultCollectionSelect should persist effectiveOrgId when saved org is null`() =
        runTest {
            every {
                policyManager.getActivePolicies(type = PolicyType.ORGANIZATION_DATA_OWNERSHIP)
            } returns listOf(
                createMockSdkPolicy(
                    organizationId = "org-1",
                    type = PolicyType.ORGANIZATION_DATA_OWNERSHIP,
                    enabled = true,
                ),
            )
            mutableUserStateFlow.value = createUserState(
                organizations = listOf(
                    createMockOrganization(
                        number = 1,
                        id = "org-1",
                        name = "Acme",
                        isEnabled = true,
                    ),
                ),
            )
            mutableCollectionsStateFlow.value = DataState.Loaded(
                data = listOf(
                    createMockCollectionView(number = 1, name = "General", readOnly = false)
                        .copy(id = "col-1", organizationId = "org-1"),
                ),
            )
            val viewModel = createViewModel()
            viewModel.stateFlow.test {
                val baseOwners = persistentListOf(
                    VaultSettingsState.OwnerOption(id = "org-1", name = "Acme".asText()),
                )
                val baseCollections = persistentListOf(
                    VaultSettingsState.CollectionOption(
                        id = null,
                        name = BitwardenString.none.asText(),
                    ),
                    VaultSettingsState.CollectionOption(id = "col-1", name = "General".asText()),
                )
                assertEquals(
                    VaultSettingsState(
                        showImportActionCard = true,
                        showImportItemsChevron = false,
                        availableOwners = baseOwners,
                        selectedOwnerId = "org-1",
                        availableCollections = baseCollections,
                        selectedCollectionId = null,
                        isPersonalOwnershipDisabled = true,
                    ),
                    awaitItem(),
                )
                assertNull(mutableDefaultOrgIdFlow.value)

                // Unknown collection ID is ignored.
                viewModel.trySendAction(
                    VaultSettingsAction.DefaultCollectionSelect(collectionId = "col-unknown"),
                )
                verify(exactly = 0) { settingsRepository.defaultItemCollectionId = "col-unknown" }

                viewModel.trySendAction(
                    VaultSettingsAction.DefaultCollectionSelect(collectionId = "col-1"),
                )
                verify(exactly = 1) { settingsRepository.defaultItemOrganizationId = "org-1" }
                verify(exactly = 1) { settingsRepository.defaultItemCollectionId = "col-1" }
                assertEquals(
                    VaultSettingsState(
                        showImportActionCard = true,
                        showImportItemsChevron = false,
                        availableOwners = baseOwners,
                        selectedOwnerId = "org-1",
                        availableCollections = baseCollections,
                        selectedCollectionId = "col-1",
                        isPersonalOwnershipDisabled = true,
                    ),
                    expectMostRecentItem(),
                )
            }
        }

    @Test
    fun `DefaultOwnerSelect and DefaultCollectionSelect should update settingsRepository`() =
        runTest {
            mutableUserStateFlow.value = createUserState(
                organizations = listOf(
                    createMockOrganization(
                        number = 1,
                        id = "org-1",
                        name = "Acme",
                        isEnabled = true,
                    ),
                ),
            )
            mutableCollectionsStateFlow.value = DataState.Loaded(
                data = listOf(
                    createMockCollectionView(number = 1, name = "General", readOnly = false)
                        .copy(id = "col-1", organizationId = "org-1"),
                ),
            )
            val viewModel = createViewModel()
            val expectedOwners = persistentListOf(
                VaultSettingsState.OwnerOption(id = null, name = BitwardenString.my_vault.asText()),
                VaultSettingsState.OwnerOption(id = "org-1", name = "Acme".asText()),
            )
            val expectedCollections = persistentListOf(
                VaultSettingsState.CollectionOption(
                    id = null,
                    name = BitwardenString.none.asText(),
                ),
                VaultSettingsState.CollectionOption(id = "col-1", name = "General".asText()),
            )

            viewModel.stateFlow.test {
                assertEquals(
                    VaultSettingsState(
                        showImportActionCard = true,
                        showImportItemsChevron = true,
                        availableOwners = expectedOwners,
                        selectedOwnerId = null,
                        availableCollections = persistentListOf(),
                        selectedCollectionId = null,
                        isPersonalOwnershipDisabled = false,
                    ),
                    awaitItem(),
                )

                viewModel.trySendAction(
                    VaultSettingsAction.DefaultOwnerSelect(organizationId = "org-1"),
                )
                verify { settingsRepository.defaultItemOrganizationId = "org-1" }
                assertEquals(
                    VaultSettingsState(
                        showImportActionCard = true,
                        showImportItemsChevron = true,
                        availableOwners = expectedOwners,
                        selectedOwnerId = "org-1",
                        availableCollections = expectedCollections,
                        selectedCollectionId = null,
                        isPersonalOwnershipDisabled = false,
                    ),
                    awaitItem(),
                )

                viewModel.trySendAction(
                    VaultSettingsAction.DefaultCollectionSelect(collectionId = "col-1"),
                )
                verify { settingsRepository.defaultItemCollectionId = "col-1" }
                assertEquals(
                    VaultSettingsState(
                        showImportActionCard = true,
                        showImportItemsChevron = true,
                        availableOwners = expectedOwners,
                        selectedOwnerId = "org-1",
                        availableCollections = expectedCollections,
                        selectedCollectionId = "col-1",
                        isPersonalOwnershipDisabled = false,
                    ),
                    awaitItem(),
                )

                viewModel.trySendAction(
                    VaultSettingsAction.DefaultOwnerSelect(organizationId = null),
                )
                assertEquals(
                    VaultSettingsState(
                        showImportActionCard = true,
                        showImportItemsChevron = true,
                        availableOwners = expectedOwners,
                        selectedOwnerId = null,
                        availableCollections = persistentListOf(),
                        selectedCollectionId = null,
                        isPersonalOwnershipDisabled = false,
                    ),
                    expectMostRecentItem(),
                )
            }
        }

    private fun createViewModel(): VaultSettingsViewModel = VaultSettingsViewModel(
        buildInfoManager = buildInfoManager,
        firstTimeActionManager = firstTimeActionManager,
        snackbarRelayManager = snackbarRelayManager,
        policyManager = policyManager,
        authRepository = authRepository,
        vaultRepository = vaultRepository,
        settingsRepository = settingsRepository,
    )

    private fun createUserState(
        organizations: List<Organization>,
        userId: String = "user-1",
    ): UserState = UserState(
        activeUserId = userId,
        accounts = listOf(
            UserState.Account(
                userId = userId,
                name = "Test User",
                email = "test@example.com",
                avatarColorHex = "#ff000000",
                environment = Environment.Prod.Us,
                isPremium = false,
                isPremiumFromSelf = false,
                isLoggedIn = true,
                isVaultUnlocked = true,
                needsPasswordReset = false,
                organizations = organizations,
                isBiometricsEnabled = false,
                vaultUnlockType = VaultUnlockType.MASTER_PASSWORD,
                needsMasterPassword = false,
                trustedDevice = null,
                hasMasterPassword = true,
                isUsingKeyConnector = false,
                onboardingStatus = OnboardingStatus.COMPLETE,
                firstTimeState = FirstTimeState(showImportLoginsCard = false),
                isExportable = true,
                creationDate = null,
            ),
        ),
        hasPendingAccountAddition = false,
    )
}

private val DEFAULT_FIRST_TIME_STATE = FirstTimeState(showImportLoginsCardInSettings = true)
