package com.x8bit.bitwarden.ui.platform.feature.settings.vault

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotDisplayed
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import com.bitwarden.core.data.repository.util.bufferedMutableSharedFlow
import com.bitwarden.ui.platform.components.snackbar.model.BitwardenSnackbarData
import com.bitwarden.ui.platform.resource.BitwardenString
import com.bitwarden.ui.util.asText
import com.x8bit.bitwarden.ui.platform.base.BitwardenComposeTest
import io.mockk.every
import io.mockk.just
import io.mockk.mockk
import io.mockk.runs
import io.mockk.verify
import kotlinx.collections.immutable.persistentListOf
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class VaultSettingsScreenTest : BitwardenComposeTest() {

    private var onNavigateToImportLoginsCalled = false
    private var onNavigateToImportItemsCalled = false
    private var onNavigateBackCalled = false
    private var onNavigateToExportVaultCalled = false
    private var onNavigateToFoldersCalled = false
    private val mutableEventFlow = bufferedMutableSharedFlow<VaultSettingsEvent>()
    private val mutableStateFlow = MutableStateFlow(DEFAULT_STATE)

    val viewModel = mockk<VaultSettingsViewModel>(relaxed = true) {
        every { eventFlow } returns mutableEventFlow
        every { stateFlow } returns mutableStateFlow
    }

    @Before
    fun setup() {
        setContent {
            VaultSettingsScreen(
                viewModel = viewModel,
                onNavigateBack = { onNavigateBackCalled = true },
                onNavigateToExportVault = { onNavigateToExportVaultCalled = true },
                onNavigateToFolders = { onNavigateToFoldersCalled = true },
                onNavigateToImportLogins = { onNavigateToImportLoginsCalled = true },
                onNavigateToImportItems = { onNavigateToImportItemsCalled = true },
            )
        }
    }

    @Test
    fun `on back click should send BackClick`() {
        every { viewModel.trySendAction(VaultSettingsAction.BackClick) } just runs
        composeTestRule.onNodeWithContentDescription("Back").performClick()
        verify { viewModel.trySendAction(VaultSettingsAction.BackClick) }
    }

    @Test
    fun `export vault click should send ExportVaultClick`() {
        composeTestRule.onNodeWithText("Export vault").performClick()
        verify {
            viewModel.trySendAction(VaultSettingsAction.ExportVaultClick)
        }
    }

    @Test
    fun `NavigateBack should call onNavigateBack`() {
        mutableEventFlow.tryEmit(VaultSettingsEvent.NavigateBack)
        assertTrue(onNavigateBackCalled)
    }

    @Test
    fun `NavigateToExportVault should call onNavigateToExportVault`() {
        mutableEventFlow.tryEmit(VaultSettingsEvent.NavigateToExportVault)
        assertTrue(onNavigateToExportVaultCalled)
    }

    @Test
    fun `NavigateToFolders should call onNavigateToFolders`() {
        mutableEventFlow.tryEmit(VaultSettingsEvent.NavigateToFolders)
        assertTrue(onNavigateToFoldersCalled)
    }

    @Test
    fun `send action right when import items is clicked`() {
        composeTestRule.onNodeWithText("Import items").performClick()
        verify { viewModel.trySendAction(VaultSettingsAction.ImportItemsClick) }
    }

    @Test
    fun `NavigateToImportVault should invoke lambda`() {
        mutableEventFlow.tryEmit(VaultSettingsEvent.NavigateToImportVault)
        assertTrue(onNavigateToImportLoginsCalled)
    }

    @Test
    fun `when new show action card is true the import logins card should show`() {
        mutableStateFlow.update { it.copy(showImportActionCard = true) }
        composeTestRule
            .onNodeWithText("Import saved logins")
            .performScrollTo()
            .assertIsDisplayed()
        mutableStateFlow.update {
            it.copy(showImportActionCard = false)
        }
        composeTestRule
            .onNodeWithText("Import saved logins")
            .assertDoesNotExist()
    }

    @Test
    fun `when action card is visible clicking the close icon should send correct action`() {
        mutableStateFlow.update { it.copy(showImportActionCard = true) }
        composeTestRule
            .onNodeWithContentDescription("Close")
            .performScrollTo()
            .performClick()
        verify {
            viewModel.trySendAction(VaultSettingsAction.ImportLoginsCardDismissClick)
        }
    }

    @Test
    fun `when action card is visible get started button should send correct action`() {
        mutableStateFlow.update { it.copy(showImportActionCard = true) }
        composeTestRule
            .onNodeWithText("Get started")
            .performScrollTo()
            .performClick()
        verify {
            viewModel.trySendAction(VaultSettingsAction.ImportLoginsCardCtaClick)
        }
    }

    @Test
    fun `when ShowSnackbar is sent snackbar should be displayed`() {
        val data = BitwardenSnackbarData("message".asText())
        mutableEventFlow.tryEmit(VaultSettingsEvent.ShowSnackbar(data))
        composeTestRule.onNodeWithText("message").assertIsDisplayed()
    }

    @Test
    fun `when snackbar is displayed clicking on it should dismiss`() {
        val data = BitwardenSnackbarData("message".asText())
        mutableEventFlow.tryEmit(VaultSettingsEvent.ShowSnackbar(data))
        composeTestRule
            .onNodeWithText("message")
            .assertIsDisplayed()
            .performClick()
        composeTestRule
            .onNodeWithText("message")
            .assertIsNotDisplayed()
    }

    @Test
    fun `default owner and collection choosers should be hidden when no orgs are available`() {
        composeTestRule.onNodeWithTag("DefaultOwnerChooser").assertDoesNotExist()
        composeTestRule.onNodeWithTag("DefaultCollectionChooser").assertDoesNotExist()
    }

    @Test
    fun `default owner chooser should display and send DefaultOwnerSelect when selected`() {
        mutableStateFlow.update {
            it.copy(
                availableOwners = persistentListOf(
                    VaultSettingsState.OwnerOption(
                        id = null,
                        name = BitwardenString.my_vault.asText(),
                    ),
                    VaultSettingsState.OwnerOption(id = "org-1", name = "Acme".asText()),
                ),
                selectedOwnerId = null,
            )
        }

        composeTestRule.onNodeWithTag("DefaultCollectionChooser").assertDoesNotExist()
        composeTestRule
            .onNodeWithTag("DefaultOwnerChooser")
            .performScrollTo()
            .assertIsDisplayed()
            .performClick()
        composeTestRule.onNodeWithText("Acme").performClick()

        verify {
            viewModel.trySendAction(
                VaultSettingsAction.DefaultOwnerSelect(organizationId = "org-1"),
            )
        }
    }

    @Test
    fun `default collection chooser should display and send select action when org is selected`() {
        mutableStateFlow.update {
            it.copy(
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
                        name = "Engineering".asText(),
                    ),
                ),
                selectedCollectionId = null,
            )
        }

        composeTestRule
            .onNodeWithTag("DefaultCollectionChooser")
            .performScrollTo()
            .assertIsDisplayed()
            .performClick()
        composeTestRule.onNodeWithText("Engineering").performClick()

        verify {
            viewModel.trySendAction(
                VaultSettingsAction.DefaultCollectionSelect(collectionId = "col-1"),
            )
        }
    }

    @Test
    fun `default owner chooser should hide My vault when personal ownership is disabled`() {
        mutableStateFlow.update {
            it.copy(
                availableOwners = persistentListOf(
                    VaultSettingsState.OwnerOption(id = "org-1", name = "Acme".asText()),
                ),
                selectedOwnerId = "org-1",
                isPersonalOwnershipDisabled = true,
            )
        }

        composeTestRule
            .onNodeWithTag("DefaultOwnerChooser")
            .performScrollTo()
            .assertIsDisplayed()
            .performClick()
        composeTestRule.onNodeWithText("My vault").assertDoesNotExist()
    }

    @Test
    fun `default owner and collection choosers should select duplicate names by ID`() {
        mutableStateFlow.update {
            it.copy(
                availableOwners = persistentListOf(
                    VaultSettingsState.OwnerOption(
                        id = null,
                        name = BitwardenString.my_vault.asText(),
                    ),
                    VaultSettingsState.OwnerOption(id = "org-1", name = "Acme".asText()),
                    VaultSettingsState.OwnerOption(id = "org-2", name = "Acme".asText()),
                ),
                selectedOwnerId = "org-1",
                availableCollections = persistentListOf(
                    VaultSettingsState.CollectionOption(
                        id = null,
                        name = BitwardenString.none.asText(),
                    ),
                    VaultSettingsState.CollectionOption(id = "col-1", name = "Shared".asText()),
                    VaultSettingsState.CollectionOption(id = "col-2", name = "Shared".asText()),
                ),
                selectedCollectionId = "col-1",
            )
        }

        composeTestRule
            .onNodeWithTag("DefaultOwnerChooser")
            .performScrollTo()
            .performClick()
        // Index 0 is the field's displayed label; index 1 is org-1; index 2 is org-2.
        composeTestRule.onAllNodesWithText("Acme")[2].performClick()
        verify {
            viewModel.trySendAction(
                VaultSettingsAction.DefaultOwnerSelect(organizationId = "org-2"),
            )
        }

        composeTestRule
            .onNodeWithTag("DefaultCollectionChooser")
            .performScrollTo()
            .performClick()
        // Index 0 is the field's displayed label; index 1 is col-1; index 2 is col-2.
        composeTestRule.onAllNodesWithText("Shared")[2].performClick()
        verify {
            viewModel.trySendAction(
                VaultSettingsAction.DefaultCollectionSelect(collectionId = "col-2"),
            )
        }
    }
}

private val DEFAULT_STATE: VaultSettingsState = VaultSettingsState(
    showImportActionCard = false,
    showImportItemsChevron = true,
)
