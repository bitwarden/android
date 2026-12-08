package com.x8bit.bitwarden.ui.vault.feature.vault

import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotDisplayed
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.filter
import androidx.compose.ui.test.filterToOne
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasScrollToNodeAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.isPopup
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onChildren
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTouchInput
import androidx.core.net.toUri
import com.bitwarden.core.data.repository.util.bufferedMutableSharedFlow
import com.bitwarden.core.data.util.advanceTimeByAndRunCurrent
import com.bitwarden.data.repository.model.Environment
import com.bitwarden.data.repository.util.baseIconUrl
import com.bitwarden.ui.platform.components.account.model.AccountSummary
import com.bitwarden.ui.platform.components.snackbar.model.BitwardenSnackbarData
import com.bitwarden.ui.platform.manager.IntentManager
import com.bitwarden.ui.platform.resource.BitwardenString
import com.bitwarden.ui.util.asText
import com.bitwarden.ui.util.assertLockOrLogoutDialogIsDisplayed
import com.bitwarden.ui.util.assertLogoutConfirmationDialogIsDisplayed
import com.bitwarden.ui.util.assertNoDialogExists
import com.bitwarden.ui.util.assertRemovalConfirmationDialogIsDisplayed
import com.bitwarden.ui.util.assertScrollableNodeDoesNotExist
import com.bitwarden.ui.util.assertSwitcherIsDisplayed
import com.bitwarden.ui.util.assertSwitcherIsNotDisplayed
import com.bitwarden.ui.util.isBottomSheet
import com.bitwarden.ui.util.onNodeWithTextAfterScroll
import com.bitwarden.ui.util.performAccountClick
import com.bitwarden.ui.util.performAccountIconClick
import com.bitwarden.ui.util.performAccountLongClick
import com.bitwarden.ui.util.performAddAccountClick
import com.bitwarden.ui.util.performLockAccountClick
import com.bitwarden.ui.util.performLogoutAccountClick
import com.bitwarden.ui.util.performRemoveAccountClick
import com.bitwarden.ui.util.performYesDialogButtonClick
import com.bitwarden.vault.CipherType
import com.x8bit.bitwarden.data.autofill.model.AutofillPromptStatus
import com.x8bit.bitwarden.data.autofill.model.browser.BrowserPackage
import com.x8bit.bitwarden.data.billing.model.PremiumCard
import com.x8bit.bitwarden.data.platform.repository.model.VaultSection
import com.x8bit.bitwarden.ui.platform.base.BitwardenComposeTest
import com.x8bit.bitwarden.ui.platform.feature.vaultunlocked.VaultUnlockedGraph
import com.x8bit.bitwarden.ui.platform.manager.review.AppReviewManager
import com.x8bit.bitwarden.ui.platform.model.FeatureFlagsState
import com.x8bit.bitwarden.ui.vault.components.model.CreateVaultItemType
import com.x8bit.bitwarden.ui.vault.feature.itemlisting.model.ListingItemOverflowAction
import com.x8bit.bitwarden.ui.vault.feature.vault.model.VaultFilterData
import com.x8bit.bitwarden.ui.vault.feature.vault.model.VaultFilterType
import com.x8bit.bitwarden.ui.vault.model.VaultAddEditType
import com.x8bit.bitwarden.ui.vault.model.VaultItemCipherType
import com.x8bit.bitwarden.ui.vault.model.VaultItemListingType
import io.mockk.every
import io.mockk.just
import io.mockk.mockk
import io.mockk.runs
import io.mockk.verify
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.persistentSetOf
import kotlinx.collections.immutable.toImmutableSet
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@Suppress("LargeClass")
class VaultScreenTest : BitwardenComposeTest() {
    private var onNavigateToAboutCalled = false
    private var onNavigateToAutofillCalled = false
    private var onNavigateToPlanCalled = false
    private var onNavigateToSettingsCalled = false
    private var onNavigateToPremiumTrialCalled = false
    private var onNavigateToImportLoginsCalled = false
    private var onNavigateToSetupAutofillCalled = false
    private var onNavigateToSetupBrowserAutofillCalled = false
    private var onNavigateToVaultAddItemScreenCalled = false
    private var onNavigateToVaultItemRoute: VaultUnlockedGraph.VaultItemRoute? = null
    private var onNavigateToVaultEditItemArgs: VaultUnlockedGraph.VaultAddEditRoute? = null
    private var onNavigateToVaultItemListingType: VaultItemListingType? = null
    private var onDimBottomNavBarRequestCalled = false
    private var onNavigateToVerificationCodeScreen = false
    private var onNavigateToSearchScreen = false
    private var onNavigateToAddFolderCalled = false
    private var onNavigateToAddFolderParentFolderName: String? = null
    private val intentManager = mockk<IntentManager>(relaxed = true)
    private val appReviewManager: AppReviewManager = mockk {
        every { promptForReview() } just runs
    }
    private val mutableEventFlow = bufferedMutableSharedFlow<VaultEvent>()
    private val mutableStateFlow = MutableStateFlow(DEFAULT_STATE)
    private val viewModel = mockk<VaultViewModel>(relaxed = true) {
        every { eventFlow } returns mutableEventFlow
        every { stateFlow } returns mutableStateFlow
    }

    @Before
    fun setUp() {
        setContent(
            intentManager = intentManager,
            appReviewManager = appReviewManager,
            featureFlagsState = FeatureFlagsState(isVfo1FoundationEnabled = true),
        ) {
            VaultScreen(
                viewModel = viewModel,
                onNavigateToVaultAddItemScreen = { onNavigateToVaultAddItemScreenCalled = true },
                onNavigateToVaultItemScreen = { onNavigateToVaultItemRoute = it },
                onNavigateToVaultEditItemScreen = { onNavigateToVaultEditItemArgs = it },
                onNavigateToVaultItemListingScreen = { onNavigateToVaultItemListingType = it },
                onDimBottomNavBarRequest = { onDimBottomNavBarRequestCalled = true },
                onNavigateToVerificationCodeScreen = { onNavigateToVerificationCodeScreen = true },
                onNavigateToSearchVault = { onNavigateToSearchScreen = true },
                onNavigateToImportLogins = { onNavigateToImportLoginsCalled = true },
                onNavigateToSetupAutofill = { onNavigateToSetupAutofillCalled = true },
                onNavigateToSetupBrowserAutofill = {
                    onNavigateToSetupBrowserAutofillCalled = true
                },
                onNavigateToAddFolderScreen = { folderName ->
                    onNavigateToAddFolderCalled = true
                    onNavigateToAddFolderParentFolderName = folderName
                },
                onNavigateToAboutScreen = { onNavigateToAboutCalled = true },
                onNavigateToAutofillScreen = { onNavigateToAutofillCalled = true },
                onNavigateToPlan = { onNavigateToPlanCalled = true },
                onNavigateToSettings = { onNavigateToSettingsCalled = true },
                onNavigateToPremiumTrial = { onNavigateToPremiumTrialCalled = true },
            )
        }
    }

    @Test
    fun `app bar title should update according to state`() {
        composeTestRule.onNodeWithText("My vault").assertIsDisplayed()
        composeTestRule.onNodeWithText("Vaults").assertDoesNotExist()

        mutableStateFlow.update {
            it.copy(appBarTitle = BitwardenString.vaults.asText())
        }

        composeTestRule.onNodeWithText("My vault").assertDoesNotExist()
        composeTestRule.onNodeWithText("Vaults").assertIsDisplayed()
    }

    @Test
    fun `vault filter should update according to state`() {
        composeTestRule.onNodeWithText("Vault: All").assertDoesNotExist()
        composeTestRule.onNodeWithText("Vault: My vault").assertDoesNotExist()
        composeTestRule.onNodeWithText("Vault: Test Organization").assertDoesNotExist()

        mutableStateFlow.update {
            it.copy(
                vaultFilterData = VAULT_FILTER_DATA,
                viewState = DEFAULT_CONTENT_VIEW_STATE,
            )
        }

        composeTestRule.onNodeWithText("Vault: All").assertIsDisplayed()
        composeTestRule.onNodeWithText("Vault: My vault").assertDoesNotExist()
        composeTestRule.onNodeWithText("Vault: Test Organization").assertDoesNotExist()

        mutableStateFlow.update {
            it.copy(
                vaultFilterData = VAULT_FILTER_DATA.copy(
                    vaultFilterTypes = listOf(
                        VaultFilterType.AllVaults,
                        ORGANIZATION_VAULT_FILTER,
                    ),
                ),
            )
        }

        composeTestRule.onNodeWithText("Vault: All").assertDoesNotExist()
        composeTestRule.onNodeWithText("Vault: My vault").assertDoesNotExist()
        composeTestRule.onNodeWithText("Vault: Test Organization").assertDoesNotExist()

        mutableStateFlow.update {
            it.copy(
                vaultFilterData = VAULT_FILTER_DATA.copy(
                    selectedVaultFilterType = VaultFilterType.MyVault,
                ),
            )
        }

        composeTestRule.onNodeWithText("Vault: All").assertDoesNotExist()
        composeTestRule.onNodeWithText("Vault: My vault").assertIsDisplayed()
        composeTestRule.onNodeWithText("Vault: Test Organization").assertDoesNotExist()

        mutableStateFlow.update {
            it.copy(
                vaultFilterData = VAULT_FILTER_DATA.copy(
                    selectedVaultFilterType = ORGANIZATION_VAULT_FILTER,
                ),
            )
        }

        composeTestRule.onNodeWithText("Vault: All").assertDoesNotExist()
        composeTestRule.onNodeWithText("Vault: My vault").assertDoesNotExist()
        composeTestRule.onNodeWithText("Vault: Test Organization").assertIsDisplayed()
    }

    @Test
    fun `vault filter menu click should display the filter selection dialog`() {
        // Display the vault filter
        mutableStateFlow.update {
            it.copy(
                vaultFilterData = VAULT_FILTER_DATA,
                viewState = DEFAULT_CONTENT_VIEW_STATE,
            )
        }

        composeTestRule.assertNoDialogExists()

        composeTestRule.onNodeWithContentDescription("Filter items by vault").performClick()

        composeTestRule
            .onAllNodesWithText("All vaults")
            .filterToOne(hasAnyAncestor(isDialog()))
            .assertIsDisplayed()
        composeTestRule
            .onAllNodesWithText("My vault")
            .filterToOne(hasAnyAncestor(isDialog()))
            .assertIsDisplayed()
        composeTestRule
            .onAllNodesWithText("Test Organization")
            .filterToOne(hasAnyAncestor(isDialog()))
            .assertIsDisplayed()
        composeTestRule
            .onAllNodesWithText("Cancel")
            .filterToOne(hasAnyAncestor(isDialog()))
            .assertIsDisplayed()
    }

    @Test
    fun `cancel click in the filter selection dialog should close the dialog`() {
        // Display the vault selection dialog
        mutableStateFlow.update {
            it.copy(
                vaultFilterData = VAULT_FILTER_DATA,
                viewState = DEFAULT_CONTENT_VIEW_STATE,
            )
        }
        composeTestRule.onNodeWithContentDescription("Filter items by vault").performClick()

        composeTestRule
            .onAllNodesWithText("Cancel")
            .filterToOne(hasAnyAncestor(isDialog()))
            .performClick()

        composeTestRule.assertNoDialogExists()
    }

    @Suppress("MaxLineLength")
    @Test
    fun `vault filter click in the filter selection dialog should send VaultFilterTypeSelect and close the dialog`() {
        // Display the vault selection dialog
        mutableStateFlow.update {
            it.copy(
                vaultFilterData = VAULT_FILTER_DATA,
                viewState = DEFAULT_CONTENT_VIEW_STATE,
            )
        }
        composeTestRule.onNodeWithContentDescription("Filter items by vault").performClick()

        composeTestRule
            .onAllNodesWithText("All vaults")
            .filterToOne(hasAnyAncestor(isDialog()))
            .performClick()

        verify {
            viewModel.trySendAction(VaultAction.VaultFilterTypeSelect(VaultFilterType.AllVaults))
        }
        composeTestRule.assertNoDialogExists()
    }

    @Suppress("MaxLineLength")
    @Test
    fun `account icon click should show the account switcher and trigger the nav bar dim request`() {
        val accountSummaries = DEFAULT_STATE.accountSummaries
        composeTestRule.assertSwitcherIsNotDisplayed(
            accountSummaries = accountSummaries,
        )
        assertFalse(onDimBottomNavBarRequestCalled)

        composeTestRule.performAccountIconClick()

        composeTestRule.assertSwitcherIsDisplayed(
            accountSummaries = accountSummaries,
        )
        assertTrue(onDimBottomNavBarRequestCalled)
    }

    @Suppress("MaxLineLength")
    @Test
    fun `account click in the account switcher should send SwitchAccountClick and close switcher`() {
        // Open the Account Switcher
        val accountSummaries = DEFAULT_STATE.accountSummaries
        composeTestRule.performAccountIconClick()

        composeTestRule.performAccountClick(accountSummary = LOCKED_ACCOUNT_SUMMARY)

        verify { viewModel.trySendAction(VaultAction.SwitchAccountClick(LOCKED_ACCOUNT_SUMMARY)) }
        composeTestRule.assertSwitcherIsNotDisplayed(
            accountSummaries = accountSummaries,
        )
    }

    @Suppress("MaxLineLength")
    @Test
    fun `Add Account click in the account switcher should send AddAccountClick and close switcher`() {
        // Open the Account Switcher
        val accountSummaries = DEFAULT_STATE.accountSummaries
        composeTestRule.performAccountIconClick()

        composeTestRule.performAddAccountClick()

        verify { viewModel.trySendAction(VaultAction.AddAccountClick) }
        composeTestRule.assertSwitcherIsNotDisplayed(
            accountSummaries = accountSummaries,
        )
    }

    @Suppress("MaxLineLength")
    @Test
    fun `account long click in the account switcher should show the lock-or-logout dialog and close the switcher`() {
        // Show the account switcher
        composeTestRule.performAccountIconClick()
        composeTestRule.assertNoDialogExists()

        composeTestRule.performAccountLongClick(
            accountSummary = ACTIVE_ACCOUNT_SUMMARY,
        )

        composeTestRule.assertLockOrLogoutDialogIsDisplayed(
            accountSummary = ACTIVE_ACCOUNT_SUMMARY,
        )
    }

    @Suppress("MaxLineLength")
    @Test
    fun `lock button click in the lock-or-logout dialog should send LockAccountClick action and close the dialog`() {
        // Show the lock-or-logout dialog
        composeTestRule.performAccountIconClick()
        composeTestRule.performAccountLongClick(ACTIVE_ACCOUNT_SUMMARY)

        composeTestRule.performLockAccountClick()

        verify { viewModel.trySendAction(VaultAction.LockAccountClick(ACTIVE_ACCOUNT_SUMMARY)) }
        composeTestRule.assertNoDialogExists()
    }

    @Suppress("MaxLineLength")
    @Test
    fun `logout button click in the lock-or-logout dialog should show the logout confirmation dialog and hide the lock-or-logout dialog`() {
        // Show the lock-or-logout dialog
        composeTestRule.performAccountIconClick()
        composeTestRule.performAccountLongClick(ACTIVE_ACCOUNT_SUMMARY)

        composeTestRule.performLogoutAccountClick()

        composeTestRule.assertLogoutConfirmationDialogIsDisplayed(
            accountSummary = ACTIVE_ACCOUNT_SUMMARY,
        )
    }

    @Suppress("MaxLineLength")
    @Test
    fun `logout button click in the logout confirmation dialog should send LogoutAccountClick action and close the dialog`() {
        // Show the logout confirmation dialog
        composeTestRule.performAccountIconClick()
        composeTestRule.performAccountLongClick(ACTIVE_ACCOUNT_SUMMARY)
        composeTestRule.performLogoutAccountClick()

        composeTestRule.performYesDialogButtonClick()

        verify { viewModel.trySendAction(VaultAction.LogoutAccountClick(ACTIVE_ACCOUNT_SUMMARY)) }
        composeTestRule.assertNoDialogExists()
    }

    @Suppress("MaxLineLength")
    @Test
    fun `remove account button click in the lock-or-logout dialog should show the remove account confirmation dialog and hide the lock-or-logout dialog`() {
        // Show the lock-or-logout dialog
        val activeAccountSummary = ACTIVE_ACCOUNT_SUMMARY.copy(isLoggedIn = false)
        mutableStateFlow.update {
            it.copy(accountSummaries = persistentListOf(activeAccountSummary))
        }
        composeTestRule.performAccountIconClick()
        composeTestRule.performAccountLongClick(activeAccountSummary)

        composeTestRule.performRemoveAccountClick()

        composeTestRule.assertRemovalConfirmationDialogIsDisplayed(activeAccountSummary)
    }

    @Suppress("MaxLineLength")
    @Test
    fun `remove account button click in the remove account confirmation dialog should send LogoutAccountClick action and close the dialog`() {
        // Show the remove account confirmation dialog
        val activeAccountSummary = ACTIVE_ACCOUNT_SUMMARY.copy(isLoggedIn = false)
        mutableStateFlow.update {
            it.copy(accountSummaries = persistentListOf(activeAccountSummary))
        }
        composeTestRule.performAccountIconClick()
        composeTestRule.performAccountLongClick(activeAccountSummary)
        composeTestRule.performRemoveAccountClick()

        composeTestRule.performYesDialogButtonClick()

        verify { viewModel.trySendAction(VaultAction.LogoutAccountClick(activeAccountSummary)) }
        composeTestRule.assertNoDialogExists()
    }

    @Test
    fun `overflow button click should show the overflow menu`() {
        composeTestRule.onNode(isPopup()).assertDoesNotExist()
        composeTestRule.onNodeWithText("Sync").assertDoesNotExist()
        composeTestRule.onNodeWithText("Lock").assertDoesNotExist()

        composeTestRule.onNodeWithContentDescription("More options").performClick()

        composeTestRule.onNode(isPopup()).assertIsDisplayed()
        composeTestRule
            .onAllNodesWithText("Sync")
            .filterToOne(hasAnyAncestor(isPopup()))
            .assertIsDisplayed()
        composeTestRule
            .onAllNodesWithText("Lock")
            .filterToOne(hasAnyAncestor(isPopup()))
            .assertIsDisplayed()
    }

    @Test
    fun `sync click in the overflow menu should send SyncClick`() {
        // Expand the overflow menu
        composeTestRule.onNodeWithContentDescription("More options").performClick()

        composeTestRule
            .onAllNodesWithText("Sync")
            .filterToOne(hasAnyAncestor(isPopup()))
            .performClick()

        verify { viewModel.trySendAction(VaultAction.SyncClick) }
    }

    @Test
    fun `lock click in the overflow menu should send LockClick`() {
        // Expand the overflow menu
        composeTestRule.onNodeWithContentDescription("More options").performClick()

        composeTestRule
            .onAllNodesWithText("Lock")
            .filterToOne(hasAnyAncestor(isPopup()))
            .performClick()

        verify { viewModel.trySendAction(VaultAction.LockClick) }
    }

    @Test
    fun `floating action button should be shown or hidden according to the state`() {
        val fabDescription = "Add item"

        mutableStateFlow.update { it.copy(viewState = VaultState.ViewState.Loading) }
        composeTestRule.onNodeWithContentDescription(fabDescription).assertDoesNotExist()

        mutableStateFlow.update {
            it.copy(viewState = VaultState.ViewState.Error("Error".asText()))
        }
        composeTestRule.onNodeWithContentDescription(fabDescription).assertDoesNotExist()

        mutableStateFlow.update { it.copy(viewState = VaultState.ViewState.NoItems) }
        composeTestRule.onNodeWithContentDescription(fabDescription).assertIsDisplayed()

        mutableStateFlow.update { it.copy(viewState = DEFAULT_CONTENT_VIEW_STATE) }
        composeTestRule.onNodeWithContentDescription(fabDescription).assertIsDisplayed()
    }

    @Test
    fun `error dialog should be shown or hidden according to the state`() {
        val errorTitle = "Error title"
        val errorMessage = "Error message"
        composeTestRule.assertNoDialogExists()
        composeTestRule
            .onNodeWithText(errorTitle)
            .assertDoesNotExist()
        composeTestRule
            .onNodeWithText(errorMessage)
            .assertDoesNotExist()

        mutableStateFlow.update {
            it.copy(
                dialog = VaultState.DialogState.Error(
                    title = errorTitle.asText(),
                    message = errorMessage.asText(),
                ),
            )
        }

        composeTestRule
            .onAllNodesWithText(errorTitle)
            .filterToOne(hasAnyAncestor(isDialog()))
            .assertIsDisplayed()
        composeTestRule
            .onAllNodesWithText(errorMessage)
            .filterToOne(hasAnyAncestor(isDialog()))
            .assertIsDisplayed()
    }

    @Test
    fun `OK button click in error dialog should send DialogDismiss`() {
        val errorTitle = "Error title"
        val errorMessage = "Error message"
        mutableStateFlow.update {
            it.copy(
                dialog = VaultState.DialogState.Error(
                    title = errorTitle.asText(),
                    message = errorMessage.asText(),
                ),
            )
        }

        composeTestRule
            .onAllNodesWithText(text = "Okay")
            .filterToOne(hasAnyAncestor(isDialog()))
            .performClick()

        verify { viewModel.trySendAction(VaultAction.DialogDismiss) }
    }

    @Test
    fun `sync error dialog should be shown or hidden according to the state`() {
        val errorTitle = "Error title"
        val errorMessage = "Error message"
        composeTestRule.assertNoDialogExists()
        composeTestRule.onNodeWithText(text = errorTitle).assertDoesNotExist()
        composeTestRule.onNodeWithText(text = errorMessage).assertDoesNotExist()

        mutableStateFlow.update {
            it.copy(
                dialog = VaultState.DialogState.SyncError(
                    title = errorTitle.asText(),
                    message = errorMessage.asText(),
                ),
            )
        }

        composeTestRule
            .onAllNodesWithText(text = errorTitle)
            .filterToOne(hasAnyAncestor(isDialog()))
            .assertIsDisplayed()
        composeTestRule
            .onAllNodesWithText(text = errorMessage)
            .filterToOne(hasAnyAncestor(isDialog()))
            .assertIsDisplayed()
    }

    @Test
    fun `Try again button click in sync error dialog should send SyncClick`() {
        mutableStateFlow.update {
            it.copy(
                dialog = VaultState.DialogState.SyncError(
                    title = "Error title".asText(),
                    message = "Error message".asText(),
                ),
            )
        }

        composeTestRule
            .onAllNodesWithText(text = "Try again")
            .filterToOne(hasAnyAncestor(isDialog()))
            .performClick()

        verify(exactly = 1) { viewModel.trySendAction(VaultAction.TryAgainClick) }
    }

    @Test
    fun `Not now button click in sync error dialog should send DialogDismiss`() {
        mutableStateFlow.update {
            it.copy(
                dialog = VaultState.DialogState.SyncError(
                    title = "Error title".asText(),
                    message = "Error message".asText(),
                ),
            )
        }

        composeTestRule
            .onAllNodesWithText(text = "Not now")
            .filterToOne(hasAnyAncestor(isDialog()))
            .performClick()

        verify(exactly = 1) { viewModel.trySendAction(VaultAction.DialogDismiss) }
    }

    @Test
    fun `ThirdPartyBrowserAutofill should be displayed according to state`() {
        composeTestRule.assertNoDialogExists()
        mutableStateFlow.update {
            it.copy(dialog = VaultState.DialogState.ThirdPartyBrowserAutofill(browserCount = 1))
        }

        composeTestRule
            .onNodeWithText(text = "Enable browser Autofill to keep filling passwords")
            .assertIsDisplayed()
            .assert(hasAnyAncestor(isDialog()))

        mutableStateFlow.update { it.copy(dialog = null) }
        composeTestRule.assertNoDialogExists()
    }

    @Suppress("MaxLineLength")
    @Test
    fun `ThirdPartyBrowserAutofill dialog Not now button should emit DismissThirdPartyAutofillDialogClick`() {
        mutableStateFlow.update {
            it.copy(dialog = VaultState.DialogState.ThirdPartyBrowserAutofill(browserCount = 2))
        }

        composeTestRule
            .onNodeWithText(text = "Not now")
            .assertIsDisplayed()
            .assert(hasAnyAncestor(isDialog()))
            .performClick()

        verify(exactly = 1) {
            viewModel.trySendAction(VaultAction.DismissThirdPartyAutofillDialogClick)
        }
    }

    @Suppress("MaxLineLength")
    @Test
    fun `ThirdPartyBrowserAutofill dialog Go to settings now button should emit EnableThirdPartyAutofillClick`() {
        mutableStateFlow.update {
            it.copy(dialog = VaultState.DialogState.ThirdPartyBrowserAutofill(browserCount = 3))
        }

        composeTestRule
            .onNodeWithText(text = "Go to settings")
            .assertIsDisplayed()
            .assert(hasAnyAncestor(isDialog()))
            .performClick()

        verify(exactly = 1) { viewModel.trySendAction(VaultAction.EnableThirdPartyAutofillClick) }
    }

    @Suppress("MaxLineLength")
    @Test
    fun `cipher decryption error dialog should be shown or hidden according to the state`() {
        val errorTitle = "Decryption error"
        val errorMessage =
            "Bitwarden could not decrypt this vault item. Copy and share this error report with customer success to avoid additional data loss."
        composeTestRule.assertNoDialogExists()
        composeTestRule
            .onNodeWithText(errorTitle)
            .assertDoesNotExist()
        composeTestRule
            .onNodeWithText(errorMessage)
            .assertDoesNotExist()

        mutableStateFlow.update {
            it.copy(
                dialog = VaultState.DialogState.CipherDecryptionError(
                    title = errorTitle.asText(),
                    message = errorMessage.asText(),
                    selectedCipherId = "1",
                ),
            )
        }

        composeTestRule
            .onAllNodesWithText(errorTitle)
            .filterToOne(hasAnyAncestor(isDialog()))
            .assertIsDisplayed()
        composeTestRule
            .onAllNodesWithText(errorMessage)
            .filterToOne(hasAnyAncestor(isDialog()))
            .assertIsDisplayed()
    }

    @Suppress("MaxLineLength")
    @Test
    fun `share and copy button click on the CipherDecryptionError screen should send ShareCipherDecryptionErrorClick`() {
        val errorTitle = "Decryption error"
        val errorMessage =
            "Bitwarden could not decrypt this vault item. Copy and share this error report with customer success to avoid additional data loss."
        val shareAndCopyText = "Copy error report"
        mutableStateFlow.update {
            it.copy(
                dialog = VaultState.DialogState.CipherDecryptionError(
                    title = errorTitle.asText(),
                    message = errorMessage.asText(),
                    selectedCipherId = "1",
                ),
            )
        }

        composeTestRule
            .onNodeWithText(shareAndCopyText)
            .performClick()

        verify {
            viewModel.trySendAction(
                VaultAction.ShareCipherDecryptionErrorClick("1"),
            )
        }
    }

    @Suppress("MaxLineLength")
    @Test
    fun `close button click on the CipherDecryptionError screen should send DialogDismiss`() {
        val errorTitle = "Decryption error"
        val errorMessage =
            "Bitwarden could not decrypt this vault item. Copy and share this error report with customer success to avoid additional data loss."
        val closeText = "Close"
        mutableStateFlow.update {
            it.copy(
                dialog = VaultState.DialogState.CipherDecryptionError(
                    title = errorTitle.asText(),
                    message = errorMessage.asText(),
                    selectedCipherId = "1",
                ),
            )
        }

        composeTestRule
            .onNodeWithText(closeText)
            .performClick()

        verify {
            viewModel.trySendAction(
                VaultAction.DialogDismiss,
            )
        }
    }

    @Suppress("MaxLineLength")
    @Test
    fun `vault load cipher decryption error dialog should be shown or hidden according to the state`() {
        val errorTitle = "Decryption error"
        val errorMessage =
            "Bitwarden could not decrypt 1 vault item. Copy and share this error report with customer success to avoid additional data loss."
        composeTestRule.assertNoDialogExists()
        composeTestRule
            .onNodeWithText(errorTitle)
            .assertDoesNotExist()
        composeTestRule
            .onNodeWithText(errorMessage)
            .assertDoesNotExist()

        mutableStateFlow.update {
            it.copy(
                dialog = VaultState.DialogState.VaultLoadCipherDecryptionError(
                    title = errorTitle.asText(),
                    cipherCount = 1,
                ),
            )
        }

        composeTestRule
            .onAllNodesWithText(errorTitle)
            .filterToOne(hasAnyAncestor(isDialog()))
            .assertIsDisplayed()
        composeTestRule
            .onAllNodesWithText(errorMessage)
            .filterToOne(hasAnyAncestor(isDialog()))
            .assertIsDisplayed()
    }

    @Suppress("MaxLineLength")
    @Test
    fun `vault load cipher decryption error dialog should show plural when error is more than one`() {
        val errorTitle = "Decryption error"
        val errorMessage =
            "Bitwarden could not decrypt 3 vault items. Copy and share this error report with customer success to avoid additional data loss."
        composeTestRule.assertNoDialogExists()
        composeTestRule
            .onNodeWithText(errorTitle)
            .assertDoesNotExist()
        composeTestRule
            .onNodeWithText(errorMessage)
            .assertDoesNotExist()

        mutableStateFlow.update {
            it.copy(
                dialog = VaultState.DialogState.VaultLoadCipherDecryptionError(
                    title = errorTitle.asText(),
                    cipherCount = 3,
                ),
            )
        }

        composeTestRule
            .onAllNodesWithText(errorTitle)
            .filterToOne(hasAnyAncestor(isDialog()))
            .assertIsDisplayed()
        composeTestRule
            .onAllNodesWithText(errorMessage)
            .filterToOne(hasAnyAncestor(isDialog()))
            .assertIsDisplayed()
    }

    @Suppress("MaxLineLength")
    @Test
    fun `share and copy button click on the VaultLoadCipherDecryptionError screen should send ShareAllCipherDecryptionErrorsClick`() {
        val errorTitle = "Decryption error"
        val shareAndCopyText = "Copy error report"
        mutableStateFlow.update {
            it.copy(
                dialog = VaultState.DialogState.VaultLoadCipherDecryptionError(
                    title = errorTitle.asText(),
                    cipherCount = 3,
                ),
            )
        }

        composeTestRule
            .onNodeWithText(shareAndCopyText)
            .performClick()

        verify {
            viewModel.trySendAction(
                VaultAction.ShareAllCipherDecryptionErrorsClick,
            )
        }
    }

    @Test
    fun `close button click on the VaultLoadCipherDecryptionError should send DialogDismiss`() {
        val errorTitle = "Decryption error"
        val closeText = "Close"
        mutableStateFlow.update {
            it.copy(
                dialog = VaultState.DialogState.VaultLoadCipherDecryptionError(
                    title = errorTitle.asText(),
                    cipherCount = 3,
                ),
            )
        }

        composeTestRule
            .onNodeWithText(closeText)
            .performClick()

        verify {
            viewModel.trySendAction(
                VaultAction.DialogDismiss,
            )
        }
    }

    @Test
    fun `vault load KDF update required dialog should be shown or hidden according to the state`() {
        val dialogTitle = "Master Password Update"
        val dialogMessage = "Your master password does not meet the current security requirements."
        composeTestRule.assertNoDialogExists()
        composeTestRule
            .onNodeWithText(dialogTitle)
            .assertDoesNotExist()
        composeTestRule
            .onNodeWithText(dialogMessage)
            .assertDoesNotExist()

        mutableStateFlow.update {
            it.copy(
                dialog = VaultState.DialogState.VaultLoadKdfUpdateRequired(
                    title = dialogTitle.asText(),
                    message = dialogMessage.asText(),
                ),
            )
        }

        composeTestRule
            .onNodeWithText(dialogTitle)
            .assertIsDisplayed()
        composeTestRule
            .onNodeWithText(dialogMessage)
            .assertIsDisplayed()
    }

    @Suppress("MaxLineLength")
    @Test
    fun `confirm button click on the VaultLoadKdfUpdateRequired dialog should send KdfUpdatePasswordRepromptSubmit`() {
        val dialogTitle = "Master Password Update"
        val dialogMessage = "Your master password does not meet the current security requirements."
        val testPassword = "test_password"
        mutableStateFlow.update {
            it.copy(
                dialog = VaultState.DialogState.VaultLoadKdfUpdateRequired(
                    title = dialogTitle.asText(),
                    message = dialogMessage.asText(),
                ),
            )
        }

        // Enter password in the input field
        composeTestRule
            .onNodeWithText("Master password")
            .performTextInput(testPassword)

        // Click confirm button
        composeTestRule
            .onNodeWithText("Submit")
            .performClick()

        verify {
            viewModel.trySendAction(
                VaultAction.KdfUpdatePasswordRepromptSubmit(testPassword),
            )
        }
    }

    @Test
    fun `later button click on the VaultLoadKdfUpdateRequired dialog should send DialogDismiss`() {
        val dialogTitle = "Master Password Update"
        val dialogMessage = "Your master password does not meet the current security requirements."
        val laterText = "Later"
        mutableStateFlow.update {
            it.copy(
                dialog = VaultState.DialogState.VaultLoadKdfUpdateRequired(
                    title = dialogTitle.asText(),
                    message = dialogMessage.asText(),
                ),
            )
        }

        composeTestRule
            .onNodeWithText(laterText)
            .performClick()

        verify {
            viewModel.trySendAction(VaultAction.DialogDismiss)
        }
    }

    @Test
    fun `ArchiveRequiresPremium dialog should display based on state`() {
        composeTestRule.assertNoDialogExists()
        mutableStateFlow.update {
            it.copy(
                dialog = VaultState.DialogState.ArchiveRequiresPremium(
                    isInAppUpgradeAvailable = true,
                ),
            )
        }

        composeTestRule
            .onNodeWithText(text = "Premium subscription required")
            .assert(hasAnyAncestor(isDialog()))
            .assertIsDisplayed()
        composeTestRule
            .onNodeWithText(text = "Explore Premium")
            .assert(hasAnyAncestor(isDialog()))
            .performClick()

        verify(exactly = 1) {
            viewModel.trySendAction(VaultAction.UpgradeToPremiumClick)
        }
    }

    @Test
    fun `loading dialog should be displayed according to state`() {
        composeTestRule.assertNoDialogExists()
        composeTestRule.onNodeWithText("Loading").assertDoesNotExist()

        mutableStateFlow.update {
            it.copy(dialog = VaultState.DialogState.Loading("Loading".asText()))
        }

        composeTestRule
            .onNodeWithText("Loading")
            .assertIsDisplayed()
            .assert(hasAnyAncestor(isDialog()))
    }

    @Test
    fun `syncing dialog should be displayed according to state`() {
        composeTestRule.assertNoDialogExists()
        composeTestRule.onNodeWithText("Loading").assertDoesNotExist()

        mutableStateFlow.update {
            it.copy(dialog = VaultState.DialogState.Syncing)
        }

        composeTestRule
            .onNodeWithText("Syncing…")
            .assertIsDisplayed()
            .assert(hasAnyAncestor(isDialog()))
    }

    @Test
    fun `Error screen should be shown according to the state`() {
        val errorMessage = "Error message"
        val tryAgainButtonText = "Try again"
        composeTestRule
            .onNodeWithText(errorMessage)
            .assertDoesNotExist()
        composeTestRule
            .onNodeWithText(tryAgainButtonText)
            .assertDoesNotExist()

        mutableStateFlow.update {
            it.copy(
                viewState = VaultState.ViewState.Error(
                    message = errorMessage.asText(),
                ),
            )
        }

        composeTestRule
            .onNodeWithText(errorMessage)
            .assertIsDisplayed()
        composeTestRule
            .onNodeWithText(tryAgainButtonText)
            .assertIsDisplayed()
    }

    @Test
    fun `try again button click on the Error screen should send TryAgainClick`() {
        val errorMessage = "Error message"
        val tryAgainButtonText = "Try again"
        mutableStateFlow.update {
            it.copy(
                viewState = VaultState.ViewState.Error(
                    message = errorMessage.asText(),
                ),
            )
        }

        composeTestRule
            .onNodeWithText(tryAgainButtonText)
            .performClick()

        verify { viewModel.trySendAction(VaultAction.TryAgainClick) }
    }

    @Test
    fun `verification code click should call VerificationCodesClick `() {
        mutableStateFlow.update {
            it.copy(
                viewState = DEFAULT_CONTENT_VIEW_STATE.copy(
                    totpItemsCount = 3,
                ),
                isPremium = true,
            )
        }

        composeTestRule
            .onNodeWithText("Verification codes")
            .performClick()

        verify { viewModel.trySendAction(VaultAction.VerificationCodesClick) }
    }

    @Test
    fun `NavigateToVerificationCodeScreen event should call onNavigateToVerificationCodeScreen`() {
        mutableEventFlow.tryEmit(VaultEvent.NavigateToVerificationCodeScreen)
        assertTrue(onNavigateToVerificationCodeScreen)
    }

    @Test
    fun `search icon click should send SearchIconClick action`() {
        mutableStateFlow.update {
            it.copy(
                viewState = VaultState.ViewState.Content(
                    itemTypesCount = 0,
                    totpItemsCount = 0,
                    loginItemsCount = 0,
                    cardItemsCount = 0,
                    identityItemsCount = 0,
                    secureNoteItemsCount = 0,
                    sshKeyItemsCount = 0,
                    bankAccountItemsCount = 0,
                    licenseItemsCount = 0,
                    passportItemsCount = 0,
                    favoriteItems = emptyList(),
                    folderItems = emptyList(),
                    noFolderItems = emptyList(),
                    collectionItems = emptyList(),
                    trashItemsCount = 0,
                    archivedItemsCount = 0,
                    archiveSubText = null,
                    archiveEndIcon = null,
                    showCardGroup = false,
                    showBankAccountGroup = false,
                    showLicenseGroup = false,
                    showPassportGroup = false,
                ),
            )
        }
        composeTestRule
            .onNodeWithContentDescription("Search vault")
            .performClick()
        verify { viewModel.trySendAction(VaultAction.SearchIconClick) }
    }

    @Test
    fun `floating action button click should send SelectAddItemType action`() {
        mutableStateFlow.update { it.copy(viewState = VaultState.ViewState.NoItems) }
        composeTestRule.onNodeWithContentDescription("Add item").performClick()
        verify { viewModel.trySendAction(VaultAction.SelectAddItemType) }
    }

    @Test
    fun `add an item button click should send AddItemClick action`() {
        mutableStateFlow.update { it.copy(viewState = VaultState.ViewState.NoItems) }
        composeTestRule
            .onNodeWithText("Add login")
            .performScrollTo()
            .performClick()
        verify { viewModel.trySendAction(VaultAction.AddItemClick(CreateVaultItemType.LOGIN)) }
    }

    @Test
    fun `NavigateToAddItemScreen event should call onNavigateToVaultAddItemScreen`() {
        mutableEventFlow.tryEmit(
            VaultEvent.NavigateToAddItemScreen(type = VaultItemCipherType.LOGIN),
        )
        assertTrue(onNavigateToVaultAddItemScreenCalled)
    }

    @Test
    fun `NavigateToVaultSearchScreen event should call onNavigateToSearchScreen`() {
        mutableEventFlow.tryEmit(VaultEvent.NavigateToVaultSearchScreen)
        assertTrue(onNavigateToSearchScreen)
    }

    @Test
    fun `NavigateToVaultItem event should call onNavigateToVaultItemScreen`() {
        val id = "id4321"
        val type = VaultItemCipherType.LOGIN
        mutableEventFlow.tryEmit(VaultEvent.NavigateToVaultItem(itemId = id, type = type))
        assertEquals(
            VaultUnlockedGraph.VaultItemRoute(vaultItemId = id, cipherType = type),
            onNavigateToVaultItemRoute,
        )
    }

    @Test
    fun `NavigateToEditVaultItem event should call onNavigateToVaultEditItemScreen`() {
        val id = "id1234"
        val type = VaultItemCipherType.CARD
        mutableEventFlow.tryEmit(
            VaultEvent.NavigateToEditVaultItem(itemId = id, type = type),
        )
        assertEquals(
            VaultUnlockedGraph.VaultAddEditRoute(
                vaultAddEditType = VaultAddEditType.EditItem(vaultItemId = id),
                vaultItemCipherType = type,
            ),
            onNavigateToVaultEditItemArgs,
        )
    }

    @Test
    @Suppress("MaxLineLength")
    fun `NavigateToItemListing event for Card type should call onNavigateToVaultItemListingType with Card type`() {
        mutableEventFlow.tryEmit(VaultEvent.NavigateToItemListing(VaultItemListingType.Card))
        assertEquals(VaultItemListingType.Card, onNavigateToVaultItemListingType)
    }

    @Test
    @Suppress("MaxLineLength")
    fun `NavigateToItemListing event for Identity type should call onNavigateToVaultItemListingType with Identity type`() {
        mutableEventFlow.tryEmit(VaultEvent.NavigateToItemListing(VaultItemListingType.Identity))
        assertEquals(VaultItemListingType.Identity, onNavigateToVaultItemListingType)
    }

    @Test
    @Suppress("MaxLineLength")
    fun `NavigateToItemListing event for Login type should call onNavigateToVaultItemListingType with Login type`() {
        mutableEventFlow.tryEmit(VaultEvent.NavigateToItemListing(VaultItemListingType.Login))
        assertEquals(VaultItemListingType.Login, onNavigateToVaultItemListingType)
    }

    @Test
    @Suppress("MaxLineLength")
    fun `NavigateToItemListing event for SecureNote type should call onNavigateToVaultItemListingType with SecureNote type`() {
        mutableEventFlow.tryEmit(VaultEvent.NavigateToItemListing(VaultItemListingType.SecureNote))
        assertEquals(VaultItemListingType.SecureNote, onNavigateToVaultItemListingType)
    }

    @Test
    @Suppress("MaxLineLength")
    fun `NavigateToItemListing event for SshKey type should call onNavigateToVaultItemListingType with SshKey type`() {
        mutableEventFlow.tryEmit(VaultEvent.NavigateToItemListing(VaultItemListingType.SshKey))
        assertEquals(VaultItemListingType.SshKey, onNavigateToVaultItemListingType)
    }

    @Test
    @Suppress("MaxLineLength")
    fun `NavigateToItemListing event for Trash type should call onNavigateToVaultItemListingType with Trash type`() {
        mutableEventFlow.tryEmit(VaultEvent.NavigateToItemListing(VaultItemListingType.Trash))
        assertEquals(VaultItemListingType.Trash, onNavigateToVaultItemListingType)
    }

    @Test
    @Suppress("MaxLineLength")
    fun `NavigateToItemListing event for Folder type should call onNavigateToVaultItemListingType with Folder type`() {
        val mockFolderId = "mockFolderId"
        mutableEventFlow.tryEmit(
            VaultEvent.NavigateToItemListing(VaultItemListingType.Folder(mockFolderId)),
        )
        assertEquals(VaultItemListingType.Folder(mockFolderId), onNavigateToVaultItemListingType)
    }

    @Test
    fun `NavigateToUrl event should call launchUri`() {
        val url = "www.test.com"
        mutableEventFlow.tryEmit(VaultEvent.NavigateToUrl(url))
        verify(exactly = 1) {
            intentManager.launchUri(url.toUri())
        }
    }

    @Test
    fun `ShowShareSheet event should call shareText`() {
        val text = "share this text"
        mutableEventFlow.tryEmit(VaultEvent.ShowShareSheet(text))
        verify(exactly = 1) {
            intentManager.shareText(text)
        }
    }

    @Test
    fun `totp section should be visible based on state`() {
        mutableStateFlow.update { state ->
            state.copy(
                viewState = DEFAULT_CONTENT_VIEW_STATE.copy(
                    totpItemsCount = 2,
                ),
            )
        }

        composeTestRule
            .onNodeWithText("TOTP")
            .performScrollTo()
            .assertIsDisplayed()

        composeTestRule
            .onNodeWithText("Verification codes")
            .assertTextEquals("Verification codes", "2")
            .assertIsDisplayed()

        mutableStateFlow.update { state ->
            state.copy(
                viewState = DEFAULT_CONTENT_VIEW_STATE.copy(
                    totpItemsCount = 0,
                ),
            )
        }

        composeTestRule
            .onNodeWithText("TOTP")
            .assertIsNotDisplayed()

        composeTestRule
            .onNodeWithText("Verification codes")
            .assertIsNotDisplayed()
    }

    @Test
    fun `clicking totp section should emit VerificationCodesClick action`() {
        mutableStateFlow.update { state ->
            state.copy(
                isPremium = true,
                viewState = DEFAULT_CONTENT_VIEW_STATE.copy(
                    totpItemsCount = 2,
                ),
            )
        }

        composeTestRule
            .onNodeWithText("Verification codes")
            .performClick()

        verify { viewModel.trySendAction(VaultAction.VerificationCodesClick) }
    }

    @Test
    fun `clicking a section header should send SectionHeaderClick with the correct section`() {
        mutableStateFlow.update { it.copy(viewState = DEFAULT_CONTENT_VIEW_STATE) }

        composeTestRule
            .onNodeWithText("TYPES")
            .performScrollTo()
            .performClick()

        verify { viewModel.trySendAction(VaultAction.SectionHeaderClick(VaultSection.TYPES)) }
    }

    @Test
    fun `section content should be displayed or hidden according to collapsed sections`() {
        val vaultItem = VaultState.ViewState.VaultItem.Login(
            id = "12345",
            name = "Favorite Item".asText(),
            username = "Bitwarden".asText(),
            overflowOptions = persistentListOf(),
            shouldShowMasterPasswordReprompt = false,
            hasDecryptionError = false,
        )
        mutableStateFlow.update {
            it.copy(
                viewState = DEFAULT_CONTENT_VIEW_STATE.copy(
                    totpItemsCount = 1,
                    favoriteItems = listOf(vaultItem),
                    folderItems = listOf(
                        VaultState.ViewState.FolderItem(
                            id = "12345",
                            name = "Test Folder".asText(),
                            itemCount = 1,
                        ),
                    ),
                    noFolderItems = listOf(
                        vaultItem.copy(id = "67890", name = "No Folder Item".asText()),
                    ),
                    collectionItems = listOf(
                        VaultState.ViewState.CollectionItem(
                            id = "12345",
                            name = "Test Collection",
                            itemCount = 1,
                        ),
                    ),
                ),
            )
        }
        val sectionContentLabels = listOf(
            "Verification codes",
            "Favorite Item",
            "Login",
            "Test Folder",
            "No Folder Item",
            "Test Collection",
            "Archive",
            "Trash",
        )
        sectionContentLabels.forEach { label ->
            composeTestRule.onNodeWithTextAfterScroll(text = label).assertIsDisplayed()
        }

        mutableStateFlow.update {
            it.copy(collapsedSections = VaultSection.entries.toImmutableSet())
        }

        listOf(
            "TOTP",
            "FAVORITES",
            "TYPES",
            "MY FOLDERS",
            "NO FOLDER",
            "SHARED FOLDERS",
            "HIDDEN ITEMS",
        ).forEach { header ->
            composeTestRule.onNodeWithTextAfterScroll(text = header).assertIsDisplayed()
        }
        sectionContentLabels.forEach { label ->
            composeTestRule.onNodeWithText(text = label).assertDoesNotExist()
        }
    }

    @Test
    fun `clicking a favorite item should send VaultItemClick with the correct item`() {
        val itemText = "Test Item"
        val username = "BitWarden"
        val vaultItem = VaultState.ViewState.VaultItem.Login(
            id = "12345",
            name = itemText.asText(),
            username = username.asText(),
            overflowOptions = persistentListOf(),
            shouldShowMasterPasswordReprompt = false,
            hasDecryptionError = false,
        )
        mutableStateFlow.update {
            it.copy(
                viewState = DEFAULT_CONTENT_VIEW_STATE.copy(
                    favoriteItems = listOf(vaultItem),
                ),
            )
        }

        // Header
        composeTestRule
            .onNodeWithText("FAVORITES")
            .performScrollTo()
            .assertIsDisplayed()
        // Item
        composeTestRule
            .onNodeWithText(itemText)
            .performScrollTo()
            .assertTextEquals(itemText, username)
            .performClick()
        verify {
            viewModel.trySendAction(VaultAction.VaultItemClick(vaultItem))
        }
    }

    @Suppress("MaxLineLength")
    @Test
    fun `clicking a favorite item with password prompt should prompt for password before dismissing upon Cancel`() {
        val itemText = "Test Item"
        val userName = "Bitwarden"
        val vaultItem = VaultState.ViewState.VaultItem.Login(
            id = "12345",
            name = itemText.asText(),
            username = userName.asText(),
            overflowOptions = persistentListOf(),
            shouldShowMasterPasswordReprompt = true,
            hasDecryptionError = false,
        )
        mutableStateFlow.update {
            it.copy(
                viewState = DEFAULT_CONTENT_VIEW_STATE.copy(
                    favoriteItems = listOf(vaultItem),
                ),
            )
        }

        composeTestRule.onNode(hasScrollToNodeAction()).performScrollToNode(hasText(itemText))
        composeTestRule
            .onNodeWithText(text = itemText)
            .assertTextEquals(itemText, userName)
            .performClick()

        composeTestRule
            .onAllNodesWithText(text = "Master password confirmation")
            .filterToOne(hasAnyAncestor(isDialog()))
            .assertIsDisplayed()
        composeTestRule
            .onAllNodesWithText(
                text = "This action is protected, to continue please re-enter your master " +
                    "password to verify your identity.",
            )
            .filterToOne(hasAnyAncestor(isDialog()))
            .assertIsDisplayed()
        composeTestRule
            .onAllNodesWithText(text = "Master password")
            .filterToOne(hasAnyAncestor(isDialog()))
            .assertIsDisplayed()
        composeTestRule
            .onAllNodesWithText(text = "Cancel")
            .filterToOne(hasAnyAncestor(isDialog()))
            .assertIsDisplayed()
            .performClick()

        verify(exactly = 0) {
            viewModel.trySendAction(
                action = VaultAction.MasterPasswordRepromptSubmit(
                    item = vaultItem,
                    password = "",
                ),
            )
        }
    }

    @Suppress("MaxLineLength")
    @Test
    fun `clicking a favorite item with password prompt should prompt for password before sending VaultItemClick upon Submit`() {
        val itemText = "Test Item"
        val userName = "Bitwarden"
        val password = "password1234"
        val vaultItem = VaultState.ViewState.VaultItem.Login(
            id = "12345",
            name = itemText.asText(),
            username = userName.asText(),
            overflowOptions = persistentListOf(),
            shouldShowMasterPasswordReprompt = true,
            hasDecryptionError = false,
        )
        mutableStateFlow.update {
            it.copy(
                viewState = DEFAULT_CONTENT_VIEW_STATE.copy(
                    favoriteItems = listOf(vaultItem),
                ),
            )
        }

        composeTestRule.onNode(hasScrollToNodeAction()).performScrollToNode(hasText(itemText))
        composeTestRule
            .onNodeWithText(text = itemText)
            .assertTextEquals(itemText, userName)
            .performClick()

        composeTestRule
            .onAllNodesWithText(text = "Master password confirmation")
            .filterToOne(hasAnyAncestor(isDialog()))
            .assertIsDisplayed()
        composeTestRule
            .onAllNodesWithText(
                text = "This action is protected, to continue please re-enter your master " +
                    "password to verify your identity.",
            )
            .filterToOne(hasAnyAncestor(isDialog()))
            .assertIsDisplayed()
        composeTestRule
            .onAllNodesWithText(text = "Master password")
            .filterToOne(hasAnyAncestor(isDialog()))
            .assertIsDisplayed()
            .performTextInput(text = password)
        composeTestRule
            .onAllNodesWithText(text = "Submit")
            .filterToOne(hasAnyAncestor(isDialog()))
            .assertIsDisplayed()
            .performClick()

        verify(exactly = 1) {
            viewModel.trySendAction(
                action = VaultAction.MasterPasswordRepromptSubmit(
                    item = vaultItem,
                    password = password,
                ),
            )
        }
    }

    @Suppress("MaxLineLength")
    @Test
    fun `on vault item archive overflow option click should display archive confirmation dialog and emits ArchiveClick on confirmation`() {
        val itemText = "Test Item"
        val userName = "Bitwarden"
        val cipherId = "12345"
        val archiveAction = ListingItemOverflowAction.VaultAction.ArchiveClick(cipherId = cipherId)
        val vaultItem = VaultState.ViewState.VaultItem.Login(
            id = cipherId,
            name = itemText.asText(),
            username = userName.asText(),
            overflowOptions = persistentListOf(archiveAction),
            shouldShowMasterPasswordReprompt = false,
            hasDecryptionError = false,
        )
        mutableStateFlow.update {
            it.copy(
                viewState = DEFAULT_CONTENT_VIEW_STATE.copy(
                    favoriteItems = listOf(vaultItem),
                ),
            )
        }

        composeTestRule.onNode(hasScrollToNodeAction()).performScrollToNode(hasText(itemText))
        composeTestRule
            .onNodeWithText(text = itemText)
            .onChildren()
            .filterToOne(hasContentDescription(value = "More options"))
            .assertIsDisplayed()
            .performClick()

        composeTestRule
            .onNodeWithText(text = "Archive")
            .assert(hasAnyAncestor(isDialog()))
            .performClick()

        composeTestRule
            .onAllNodesWithText(text = "Archive item")
            .filterToOne(hasAnyAncestor(isDialog()))
            .assertIsDisplayed()
        composeTestRule
            .onAllNodesWithText(text = "Archive")
            .filterToOne(hasAnyAncestor(isDialog()))
            .assertIsDisplayed()
            .performClick()

        verify(exactly = 1) {
            viewModel.trySendAction(VaultAction.OverflowOptionClick(overflowAction = archiveAction))
        }
    }

    @Suppress("MaxLineLength")
    @Test
    fun `clicking a favorite item overflow with password prompt should prompt for password before dismissing upon Cancel`() {
        val itemText = "Test Item"
        val userName = "Bitwarden"
        val cipherId = "12345"
        val vaultItem = VaultState.ViewState.VaultItem.Login(
            id = cipherId,
            name = itemText.asText(),
            username = userName.asText(),
            overflowOptions = persistentListOf(
                ListingItemOverflowAction.VaultAction.ViewClick(
                    cipherId = cipherId,
                    cipherType = CipherType.LOGIN,
                    requiresPasswordReprompt = true,
                ),
            ),
            shouldShowMasterPasswordReprompt = true,
            hasDecryptionError = false,
        )
        mutableStateFlow.update {
            it.copy(
                viewState = DEFAULT_CONTENT_VIEW_STATE.copy(
                    favoriteItems = listOf(vaultItem),
                ),
            )
        }

        composeTestRule.onNode(hasScrollToNodeAction()).performScrollToNode(hasText(itemText))
        composeTestRule
            .onNodeWithText(text = itemText)
            .onChildren()
            .filterToOne(hasContentDescription(value = "More options"))
            .performClick()

        composeTestRule
            .onNodeWithText(text = "View")
            .assert(hasAnyAncestor(isDialog()))
            .performClick()

        composeTestRule
            .onAllNodesWithText(text = "Master password confirmation")
            .filterToOne(hasAnyAncestor(isDialog()))
            .assertIsDisplayed()
        composeTestRule
            .onAllNodesWithText(
                text = "This action is protected, to continue please re-enter your master " +
                    "password to verify your identity.",
            )
            .filterToOne(hasAnyAncestor(isDialog()))
            .assertIsDisplayed()
        composeTestRule
            .onAllNodesWithText(text = "Master password")
            .filterToOne(hasAnyAncestor(isDialog()))
            .assertIsDisplayed()
        composeTestRule
            .onAllNodesWithText(text = "Cancel")
            .filterToOne(hasAnyAncestor(isDialog()))
            .assertIsDisplayed()
            .performClick()

        verify(exactly = 0) {
            viewModel.trySendAction(
                action = VaultAction.MasterPasswordRepromptSubmit(
                    item = vaultItem,
                    password = "",
                ),
            )
        }
    }

    @Suppress("MaxLineLength")
    @Test
    fun `clicking a favorite item overflow with password prompt should prompt for password before sending VaultItemClick upon Submit`() {
        val itemText = "Test Item"
        val userName = "Bitwarden"
        val password = "password1234"
        val cipherId = "12345"
        val overflowAction = ListingItemOverflowAction.VaultAction.ViewClick(
            cipherId = cipherId,
            cipherType = CipherType.LOGIN,
            requiresPasswordReprompt = true,
        )
        val vaultItem = VaultState.ViewState.VaultItem.Login(
            id = cipherId,
            name = itemText.asText(),
            username = userName.asText(),
            overflowOptions = persistentListOf(overflowAction),
            shouldShowMasterPasswordReprompt = true,
            hasDecryptionError = false,
        )
        mutableStateFlow.update {
            it.copy(
                viewState = DEFAULT_CONTENT_VIEW_STATE.copy(
                    favoriteItems = persistentListOf(vaultItem),
                ),
            )
        }

        composeTestRule.onNode(hasScrollToNodeAction()).performScrollToNode(hasText(itemText))
        composeTestRule
            .onNodeWithText(text = itemText)
            .onChildren()
            .filterToOne(hasContentDescription(value = "More options"))
            .performClick()

        composeTestRule
            .onNodeWithText(text = "View")
            .assert(hasAnyAncestor(isDialog()))
            .performClick()

        composeTestRule
            .onAllNodesWithText(text = "Master password confirmation")
            .filterToOne(hasAnyAncestor(isDialog()))
            .assertIsDisplayed()
        composeTestRule
            .onAllNodesWithText(
                text = "This action is protected, to continue please re-enter your master " +
                    "password to verify your identity.",
            )
            .filterToOne(hasAnyAncestor(isDialog()))
            .assertIsDisplayed()
        composeTestRule
            .onAllNodesWithText(text = "Master password")
            .filterToOne(hasAnyAncestor(isDialog()))
            .assertIsDisplayed()
            .performTextInput(text = password)
        composeTestRule
            .onAllNodesWithText(text = "Submit")
            .filterToOne(hasAnyAncestor(isDialog()))
            .assertIsDisplayed()
            .performClick()

        verify(exactly = 1) {
            viewModel.trySendAction(
                action = VaultAction.OverflowMasterPasswordRepromptSubmit(
                    overflowAction = overflowAction,
                    password = password,
                ),
            )
        }
    }

    @Test
    fun `clicking a folder item should send FolderClick with the correct item`() {
        val folderText = "Test Folder"
        val count = 3
        val folderItem = VaultState.ViewState.FolderItem(
            id = "12345",
            name = folderText.asText(),
            itemCount = count,
        )

        mutableStateFlow.update {
            it.copy(
                viewState = DEFAULT_CONTENT_VIEW_STATE.copy(
                    folderItems = listOf(folderItem),
                ),
            )
        }

        composeTestRule.onNode(hasScrollToNodeAction()).performScrollToNode(hasText(folderText))
        composeTestRule
            .onNodeWithText(folderText)
            .assertTextEquals(folderText, count.toString())
            .performClick()
        verify {
            viewModel.trySendAction(VaultAction.FolderClick(folderItem))
        }
    }

    @Test
    fun `action cards should be displayed according to state`() {
        composeTestRule
            .onNodeWithText(text = "Introducing archive")
            .assertDoesNotExist()

        mutableStateFlow.value = DEFAULT_STATE.copy(
            isPremium = true,
            viewState = DEFAULT_CONTENT_VIEW_STATE,
        )

        composeTestRule
            .onNodeWithText(text = "Introducing archive")
            .assertIsDisplayed()
    }

    @Test
    fun `IntroducingArchive action card go to archive button click should send ArchiveClick`() {
        mutableStateFlow.value = DEFAULT_STATE.copy(
            isPremium = true,
            viewState = DEFAULT_CONTENT_VIEW_STATE,
        )

        composeTestRule
            .onNodeWithText(text = "Go to archive")
            .assertIsDisplayed()
            .performClick()

        verify(exactly = 1) {
            viewModel.trySendAction(
                VaultAction.ActionCardClick(
                    actionCard = VaultState.ActionCardState.IntroducingArchive,
                ),
            )
        }
    }

    @Test
    fun `IntroducingArchive action card dismiss button click should send DismissActionCardClick`() {
        mutableStateFlow.value = DEFAULT_STATE.copy(
            isPremium = true,
            viewState = DEFAULT_CONTENT_VIEW_STATE,
        )

        composeTestRule
            .onNodeWithContentDescription(label = "Close")
            .assertIsDisplayed()
            .performClick()

        verify(exactly = 1) {
            viewModel.trySendAction(
                VaultAction.DismissActionCardClick(VaultState.ActionCardState.IntroducingArchive),
            )
        }
    }

    @Test
    fun `SetUpAutofill action card should display when autofill is off`() {
        mutableStateFlow.value = DEFAULT_STATE.copy(
            viewState = DEFAULT_CONTENT_VIEW_STATE,
            autofillPromptStatus = AutofillPromptStatus.AutofillOff,
        )

        composeTestRule.onNodeWithText(text = "Set up autofill").assertIsDisplayed()
        composeTestRule
            .onNodeWithText(
                text = "Bitwarden can suggest your passwords and other credentials when you " +
                    "sign in to apps and websites.",
            )
            .assertIsDisplayed()
        composeTestRule.onNodeWithText(text = "Turn on autofill").assertIsDisplayed()
        composeTestRule.onNodeWithText(text = "Don’t remind me again").assertIsDisplayed()
    }

    @Test
    fun `SetUpAutofill action card CTA click should send ActionCardClick`() {
        mutableStateFlow.value = DEFAULT_STATE.copy(
            viewState = DEFAULT_CONTENT_VIEW_STATE,
            autofillPromptStatus = AutofillPromptStatus.AutofillOff,
        )

        composeTestRule.onNodeWithText(text = "Turn on autofill").performClick()

        verify(exactly = 1) {
            viewModel.trySendAction(
                VaultAction.ActionCardClick(VaultState.ActionCardState.SetUpAutofill),
            )
        }
    }

    @Test
    fun `SetUpAutofill action card opt out click should send AutofillActionCardOptOutClick`() {
        mutableStateFlow.value = DEFAULT_STATE.copy(
            viewState = DEFAULT_CONTENT_VIEW_STATE,
            autofillPromptStatus = AutofillPromptStatus.AutofillOff,
        )

        composeTestRule.onNodeWithText(text = "Don’t remind me again").performClick()

        verify(exactly = 1) {
            viewModel.trySendAction(VaultAction.AutofillActionCardOptOutClick)
        }
    }

    @Test
    fun `SetUpAutofill action card dismiss click should send DismissActionCardClick`() {
        mutableStateFlow.value = DEFAULT_STATE.copy(
            viewState = DEFAULT_CONTENT_VIEW_STATE,
            autofillPromptStatus = AutofillPromptStatus.AutofillOff,
        )

        composeTestRule.onNodeWithContentDescription(label = "Close").performClick()

        verify(exactly = 1) {
            viewModel.trySendAction(
                VaultAction.DismissActionCardClick(VaultState.ActionCardState.SetUpAutofill),
            )
        }
    }

    @Test
    fun `TurnOnBrowserAutofill action card should display the default browser name`() {
        mutableStateFlow.value = DEFAULT_STATE.copy(
            viewState = DEFAULT_CONTENT_VIEW_STATE,
            autofillPromptStatus = AutofillPromptStatus.BrowserOff(
                browserPackage = BrowserPackage.BRAVE_RELEASE,
            ),
        )

        composeTestRule.onNodeWithText(text = "Turn on autofill in Brave").assertIsDisplayed()
        composeTestRule
            .onNodeWithText(
                text = "Brave needs one more setting before Bitwarden can fill your passwords.",
            )
            .assertIsDisplayed()
        composeTestRule.onNodeWithText(text = "Turn on in Brave").assertIsDisplayed()
        composeTestRule.onNodeWithText(text = "Don’t remind me again").assertIsDisplayed()
    }

    @Test
    fun `TurnOnBrowserAutofill action card CTA click should send ActionCardClick`() {
        mutableStateFlow.value = DEFAULT_STATE.copy(
            viewState = DEFAULT_CONTENT_VIEW_STATE,
            autofillPromptStatus = AutofillPromptStatus.BrowserOff(
                browserPackage = BrowserPackage.CHROME_STABLE,
            ),
        )

        composeTestRule.onNodeWithText(text = "Turn on in Chrome").performClick()

        verify(exactly = 1) {
            viewModel.trySendAction(
                VaultAction.ActionCardClick(
                    VaultState.ActionCardState.TurnOnBrowserAutofill(
                        browserPackage = BrowserPackage.CHROME_STABLE,
                    ),
                ),
            )
        }
    }

    @Test
    fun `TurnOnBrowserAutofill action card opt out click should send OptOutClick`() {
        mutableStateFlow.value = DEFAULT_STATE.copy(
            viewState = DEFAULT_CONTENT_VIEW_STATE,
            autofillPromptStatus = AutofillPromptStatus.BrowserOff(
                browserPackage = BrowserPackage.CHROME_STABLE,
            ),
        )

        composeTestRule.onNodeWithText(text = "Don’t remind me again").performClick()

        verify(exactly = 1) {
            viewModel.trySendAction(VaultAction.AutofillActionCardOptOutClick)
        }
    }

    @Test
    fun `TurnOnBrowserAutofill action card dismiss click should send DismissActionCardClick`() {
        mutableStateFlow.value = DEFAULT_STATE.copy(
            viewState = DEFAULT_CONTENT_VIEW_STATE,
            autofillPromptStatus = AutofillPromptStatus.BrowserOff(
                browserPackage = BrowserPackage.CHROME_STABLE,
            ),
        )

        composeTestRule.onNodeWithContentDescription(label = "Close").performClick()

        verify(exactly = 1) {
            viewModel.trySendAction(
                VaultAction.DismissActionCardClick(
                    VaultState.ActionCardState.TurnOnBrowserAutofill(
                        browserPackage = BrowserPackage.CHROME_STABLE,
                    ),
                ),
            )
        }
    }

    @Test
    fun `UpgradePremium action card should display when eligible`() {
        mutableStateFlow.value = DEFAULT_STATE.copy(
            premiumCard = PremiumCard.UPGRADE,
            viewState = DEFAULT_CONTENT_VIEW_STATE,
        )

        composeTestRule
            .onNodeWithText(text = "Unlock advanced security features")
            .assertIsDisplayed()
        composeTestRule
            .onNodeWithText(text = "Learn more")
            .assertIsDisplayed()
    }

    @Test
    fun `UpgradePremium action card CTA click should send ActionCardClick`() {
        mutableStateFlow.value = DEFAULT_STATE.copy(
            premiumCard = PremiumCard.UPGRADE,
            viewState = DEFAULT_CONTENT_VIEW_STATE,
        )

        composeTestRule
            .onNodeWithText(text = "Learn more")
            .assertIsDisplayed()
            .performClick()

        verify(exactly = 1) {
            viewModel.trySendAction(
                VaultAction.ActionCardClick(
                    actionCard = VaultState.ActionCardState.UpgradePremium,
                ),
            )
        }
    }

    @Test
    fun `UpgradePremium action card dismiss click should send DismissActionCardClick`() {
        mutableStateFlow.value = DEFAULT_STATE.copy(
            premiumCard = PremiumCard.UPGRADE,
            viewState = DEFAULT_CONTENT_VIEW_STATE,
        )

        composeTestRule
            .onNodeWithContentDescription(label = "Close")
            .assertIsDisplayed()
            .performClick()

        verify(exactly = 1) {
            viewModel.trySendAction(
                VaultAction.DismissActionCardClick(VaultState.ActionCardState.UpgradePremium),
            )
        }
    }

    @Test
    fun `US PremiumTrial action card should display the days left and the US copy`() {
        mutableStateFlow.value = DEFAULT_STATE.copy(
            premiumCard = PremiumCard.PREMIUM_TRIAL,
            premiumTrialDaysRemaining = 30,
            isInAppUpgradeAvailable = true,
            viewState = DEFAULT_CONTENT_VIEW_STATE,
        )

        composeTestRule
            .onNodeWithText(text = "Premium trial • 30 days left")
            .assertIsDisplayed()
        composeTestRule
            .onNodeWithText(
                text = "Try Premium features like archive, verification codes, and more. " +
                    "Upgrade anytime in Settings › Plan.",
            )
            .assertIsDisplayed()
        composeTestRule
            .onNodeWithText(text = "Go to settings")
            .assertIsDisplayed()
        composeTestRule
            .onNodeWithText(text = "Unlock advanced security features")
            .assertDoesNotExist()
    }

    @Test
    fun `Non-US PremiumTrial action card should display the Non-US copy`() {
        mutableStateFlow.value = DEFAULT_STATE.copy(
            premiumCard = PremiumCard.PREMIUM_TRIAL,
            premiumTrialDaysRemaining = 30,
            isInAppUpgradeAvailable = false,
            viewState = DEFAULT_CONTENT_VIEW_STATE,
        )

        composeTestRule
            .onNodeWithText(text = "Premium trial • 30 days left")
            .assertIsDisplayed()
        composeTestRule
            .onNodeWithText(
                text = "Try Premium features like archive, verification codes, and more.",
            )
            .assertIsDisplayed()
        composeTestRule
            .onNodeWithText(text = "See trial details in Settings")
            .assertIsDisplayed()
    }

    @Test
    fun `PremiumTrial action card should use the singular for one day left`() {
        mutableStateFlow.value = DEFAULT_STATE.copy(
            premiumCard = PremiumCard.PREMIUM_TRIAL,
            premiumTrialDaysRemaining = 1,
            isInAppUpgradeAvailable = true,
            viewState = DEFAULT_CONTENT_VIEW_STATE,
        )

        composeTestRule
            .onNodeWithText(text = "Premium trial • 1 day left")
            .assertIsDisplayed()
    }

    @Test
    fun `PremiumTrial action card should update when the days left change`() {
        mutableStateFlow.value = DEFAULT_STATE.copy(
            premiumCard = PremiumCard.PREMIUM_TRIAL,
            premiumTrialDaysRemaining = 30,
            isInAppUpgradeAvailable = true,
            viewState = DEFAULT_CONTENT_VIEW_STATE,
        )
        composeTestRule
            .onNodeWithText(text = "Premium trial • 30 days left")
            .assertIsDisplayed()

        mutableStateFlow.update { it.copy(premiumTrialDaysRemaining = 29) }

        composeTestRule
            .onNodeWithText(text = "Premium trial • 29 days left")
            .assertIsDisplayed()
    }

    @Test
    fun `PremiumTrial action card CTA click should send ActionCardClick`() {
        mutableStateFlow.value = DEFAULT_STATE.copy(
            premiumCard = PremiumCard.PREMIUM_TRIAL,
            premiumTrialDaysRemaining = 30,
            isInAppUpgradeAvailable = true,
            viewState = DEFAULT_CONTENT_VIEW_STATE,
        )

        composeTestRule
            .onNodeWithText(text = "Go to settings")
            .performClick()

        verify(exactly = 1) {
            viewModel.trySendAction(
                VaultAction.ActionCardClick(
                    actionCard = VaultState.ActionCardState.PremiumTrial(
                        daysRemaining = 30,
                        isInAppUpgradeAvailable = true,
                    ),
                ),
            )
        }
    }

    @Test
    fun `PremiumTrial action card dismiss click should send DismissActionCardClick`() {
        mutableStateFlow.value = DEFAULT_STATE.copy(
            premiumCard = PremiumCard.PREMIUM_TRIAL,
            premiumTrialDaysRemaining = 30,
            isInAppUpgradeAvailable = false,
            viewState = DEFAULT_CONTENT_VIEW_STATE,
        )

        composeTestRule
            .onNodeWithContentDescription(label = "Close")
            .performClick()

        verify(exactly = 1) {
            viewModel.trySendAction(
                VaultAction.DismissActionCardClick(
                    VaultState.ActionCardState.PremiumTrial(
                        daysRemaining = 30,
                        isInAppUpgradeAvailable = false,
                    ),
                ),
            )
        }
    }

    @Test
    fun `PremiumNeedsAttention action card should display when eligible`() {
        mutableStateFlow.value = DEFAULT_STATE.copy(
            premiumCard = PremiumCard.NEEDS_ATTENTION,
            viewState = DEFAULT_CONTENT_VIEW_STATE,
        )

        composeTestRule
            .onNodeWithText(text = "Your subscription needs attention")
            .assertIsDisplayed()
        composeTestRule
            .onNodeWithText(text = "View plan")
            .assertIsDisplayed()
    }

    @Test
    fun `PremiumNeedsAttention action card CTA click should send ActionCardClick`() {
        mutableStateFlow.value = DEFAULT_STATE.copy(
            premiumCard = PremiumCard.NEEDS_ATTENTION,
            viewState = DEFAULT_CONTENT_VIEW_STATE,
        )

        composeTestRule
            .onNodeWithText(text = "View plan")
            .assertIsDisplayed()
            .performClick()

        verify(exactly = 1) {
            viewModel.trySendAction(
                VaultAction.ActionCardClick(
                    actionCard = VaultState.ActionCardState.PremiumNeedsAttention,
                ),
            )
        }
    }

    @Test
    fun `UpgradedToPremium action card should display when eligible`() {
        mutableStateFlow.value = DEFAULT_STATE.copy(
            isUpgradedToPremiumCardEligible = true,
            viewState = DEFAULT_CONTENT_VIEW_STATE,
        )

        composeTestRule
            .onNodeWithText(text = "Upgraded to Premium")
            .assertIsDisplayed()
        composeTestRule
            .onNodeWithText(text = "Learn more")
            .assertIsDisplayed()
        composeTestRule
            .onNodeWithContentDescription(label = "Learn more, External link")
            .assertIsDisplayed()
    }

    @Test
    fun `UpgradedToPremium action card CTA click should send ActionCardClick`() {
        mutableStateFlow.value = DEFAULT_STATE.copy(
            isUpgradedToPremiumCardEligible = true,
            viewState = DEFAULT_CONTENT_VIEW_STATE,
        )

        composeTestRule
            .onNodeWithText(text = "Learn more")
            .assertIsDisplayed()
            .performClick()

        verify(exactly = 1) {
            viewModel.trySendAction(
                VaultAction.ActionCardClick(
                    actionCard = VaultState.ActionCardState.UpgradedToPremium,
                ),
            )
        }
    }

    @Test
    fun `UpgradedToPremium action card dismiss click should send DismissActionCardClick`() {
        mutableStateFlow.value = DEFAULT_STATE.copy(
            isUpgradedToPremiumCardEligible = true,
            viewState = DEFAULT_CONTENT_VIEW_STATE,
        )

        composeTestRule
            .onNodeWithContentDescription(label = "Close")
            .assertIsDisplayed()
            .performClick()

        verify(exactly = 1) {
            viewModel.trySendAction(
                VaultAction.DismissActionCardClick(VaultState.ActionCardState.UpgradedToPremium),
            )
        }
    }

    @Test
    fun `collection data should update according to the state`() {
        val collectionsHeader = "SHARED FOLDERS"
        val collectionName = "Test Collection"
        val collectionCount = 3
        val collectionItem = VaultState.ViewState.CollectionItem(
            id = "12345",
            name = collectionName,
            itemCount = collectionCount,
        )

        composeTestRule.assertScrollableNodeDoesNotExist(collectionsHeader, substring = true)
        composeTestRule.assertScrollableNodeDoesNotExist(collectionName, substring = true)

        mutableStateFlow.update {
            it.copy(
                viewState = DEFAULT_CONTENT_VIEW_STATE.copy(
                    collectionItems = listOf(collectionItem),
                ),
            )
        }

        composeTestRule
            .onNodeWithTextAfterScroll(collectionsHeader, substring = true)
            .assertTextEquals(collectionsHeader, "1")
            .assertIsDisplayed()
        composeTestRule
            .onNodeWithTextAfterScroll(collectionName)
            .assertTextEquals(collectionName, collectionCount.toString())
    }

    @Test
    fun `clicking a collection item should send CollectionClick with the correct item`() {
        val collectionName = "Test Collection"
        val collectionCount = 3
        val collectionItem = VaultState.ViewState.CollectionItem(
            id = "12345",
            name = collectionName,
            itemCount = collectionCount,
        )

        mutableStateFlow.update {
            it.copy(
                viewState = DEFAULT_CONTENT_VIEW_STATE.copy(
                    collectionItems = listOf(collectionItem),
                ),
            )
        }

        composeTestRule.onNode(hasScrollToNodeAction()).performScrollToNode(hasText(collectionName))
        composeTestRule
            .onNodeWithText(collectionName)
            .assertTextEquals(collectionName, collectionCount.toString())
            .performClick()
        verify {
            viewModel.trySendAction(VaultAction.CollectionClick(collectionItem))
        }
    }

    @Test
    fun `clicking a no folder item without password prompt should send VaultItemClick`() {
        val itemText = "Test Item"
        val userName = "BitWarden"
        val vaultItem = VaultState.ViewState.VaultItem.Login(
            id = "12345",
            name = itemText.asText(),
            username = userName.asText(),
            overflowOptions = persistentListOf(),
            shouldShowMasterPasswordReprompt = false,
            hasDecryptionError = false,
        )
        mutableStateFlow.update {
            it.copy(
                viewState = DEFAULT_CONTENT_VIEW_STATE.copy(
                    noFolderItems = listOf(vaultItem),
                ),
            )
        }

        composeTestRule.onNode(hasScrollToNodeAction()).performScrollToNode(hasText(itemText))
        composeTestRule
            .onNodeWithText(itemText)
            .assertTextEquals(itemText, userName)
            .performClick()
        verify {
            viewModel.trySendAction(VaultAction.VaultItemClick(vaultItem))
        }
    }

    @Suppress("MaxLineLength")
    @Test
    fun `clicking a no folder overflow item with password prompt should prompt for password before dismissing upon Cancel`() {
        val itemText = "Test Item"
        val userName = "Bitwarden"
        val cipherId = "12345"
        val overflowAction = ListingItemOverflowAction.VaultAction.ViewClick(
            cipherId = cipherId,
            cipherType = CipherType.LOGIN,
            requiresPasswordReprompt = true,
        )
        val vaultItem = VaultState.ViewState.VaultItem.Login(
            id = cipherId,
            name = itemText.asText(),
            username = userName.asText(),
            overflowOptions = persistentListOf(overflowAction),
            shouldShowMasterPasswordReprompt = true,
            hasDecryptionError = false,
        )
        mutableStateFlow.update {
            it.copy(
                viewState = DEFAULT_CONTENT_VIEW_STATE.copy(
                    noFolderItems = listOf(vaultItem),
                ),
            )
        }

        // Scroll past the item so its overflow button is not covered by the FAB.
        composeTestRule
            .onNode(hasScrollToNodeAction())
            .performScrollToNode(hasText("Trash"))
        composeTestRule
            .onNodeWithText(text = itemText)
            .onChildren()
            .filterToOne(hasContentDescription(value = "More options"))
            .performClick()

        composeTestRule
            .onNodeWithText(text = "View")
            .assert(hasAnyAncestor(isDialog()))
            .performClick()

        composeTestRule
            .onAllNodesWithText(text = "Master password confirmation")
            .filterToOne(hasAnyAncestor(isDialog()))
            .assertIsDisplayed()
        composeTestRule
            .onAllNodesWithText(
                text = "This action is protected, to continue please re-enter your master " +
                    "password to verify your identity.",
            )
            .filterToOne(hasAnyAncestor(isDialog()))
            .assertIsDisplayed()
        composeTestRule
            .onAllNodesWithText(text = "Master password")
            .filterToOne(hasAnyAncestor(isDialog()))
            .assertIsDisplayed()
        composeTestRule
            .onAllNodesWithText(text = "Cancel")
            .filterToOne(hasAnyAncestor(isDialog()))
            .assertIsDisplayed()
            .performClick()

        verify(exactly = 0) {
            viewModel.trySendAction(
                action = VaultAction.OverflowMasterPasswordRepromptSubmit(
                    overflowAction = overflowAction,
                    password = "",
                ),
            )
        }
    }

    @Suppress("MaxLineLength")
    @Test
    fun `clicking a no folder overflow item with password prompt should prompt for password before sending VaultItemClick upon Submit`() {
        val itemText = "Test Item"
        val userName = "Bitwarden"
        val password = "password1234"
        val cipherId = "12345"
        val overflowAction = ListingItemOverflowAction.VaultAction.ViewClick(
            cipherId = cipherId,
            cipherType = CipherType.LOGIN,
            requiresPasswordReprompt = true,
        )
        val vaultItem = VaultState.ViewState.VaultItem.Login(
            id = cipherId,
            name = itemText.asText(),
            username = userName.asText(),
            overflowOptions = persistentListOf(overflowAction),
            shouldShowMasterPasswordReprompt = true,
            hasDecryptionError = false,
        )
        mutableStateFlow.update {
            it.copy(
                viewState = DEFAULT_CONTENT_VIEW_STATE.copy(
                    noFolderItems = listOf(vaultItem),
                ),
            )
        }

        // Scroll past the item so its overflow button is not covered by the FAB.
        composeTestRule
            .onNode(hasScrollToNodeAction())
            .performScrollToNode(hasText("Trash"))
        composeTestRule
            .onNodeWithText(text = itemText)
            .onChildren()
            .filterToOne(hasContentDescription(value = "More options"))
            .performClick()

        composeTestRule
            .onNodeWithText(text = "View")
            .assert(hasAnyAncestor(isDialog()))
            .performClick()

        composeTestRule
            .onAllNodesWithText(text = "Master password confirmation")
            .filterToOne(hasAnyAncestor(isDialog()))
            .assertIsDisplayed()
        composeTestRule
            .onAllNodesWithText(
                text = "This action is protected, to continue please re-enter your master " +
                    "password to verify your identity.",
            )
            .filterToOne(hasAnyAncestor(isDialog()))
            .assertIsDisplayed()
        composeTestRule
            .onAllNodesWithText(text = "Master password")
            .filterToOne(hasAnyAncestor(isDialog()))
            .assertIsDisplayed()
            .performTextInput(text = password)
        composeTestRule
            .onAllNodesWithText(text = "Submit")
            .filterToOne(hasAnyAncestor(isDialog()))
            .assertIsDisplayed()
            .performClick()

        verify(exactly = 1) {
            viewModel.trySendAction(
                action = VaultAction.OverflowMasterPasswordRepromptSubmit(
                    overflowAction = overflowAction,
                    password = password,
                ),
            )
        }
    }

    @Suppress("MaxLineLength")
    @Test
    fun `clicking a no folder item with password prompt should prompt for password before dismissing upon Cancel`() {
        val itemText = "Test Item"
        val userName = "Bitwarden"
        val vaultItem = VaultState.ViewState.VaultItem.Login(
            id = "12345",
            name = itemText.asText(),
            username = userName.asText(),
            overflowOptions = persistentListOf(),
            shouldShowMasterPasswordReprompt = true,
            hasDecryptionError = false,
        )
        mutableStateFlow.update {
            it.copy(
                viewState = DEFAULT_CONTENT_VIEW_STATE.copy(
                    noFolderItems = listOf(vaultItem),
                ),
            )
        }

        composeTestRule.onNode(hasScrollToNodeAction()).performScrollToNode(hasText(itemText))
        composeTestRule
            .onNodeWithText(text = itemText)
            .assertTextEquals(itemText, userName)
            .performClick()

        composeTestRule
            .onAllNodesWithText(text = "Master password confirmation")
            .filterToOne(hasAnyAncestor(isDialog()))
            .assertIsDisplayed()
        composeTestRule
            .onAllNodesWithText(
                text = "This action is protected, to continue please re-enter your master " +
                    "password to verify your identity.",
            )
            .filterToOne(hasAnyAncestor(isDialog()))
            .assertIsDisplayed()
        composeTestRule
            .onAllNodesWithText(text = "Master password")
            .filterToOne(hasAnyAncestor(isDialog()))
            .assertIsDisplayed()
        composeTestRule
            .onAllNodesWithText(text = "Cancel")
            .filterToOne(hasAnyAncestor(isDialog()))
            .assertIsDisplayed()
            .performClick()

        verify(exactly = 0) {
            viewModel.trySendAction(
                action = VaultAction.MasterPasswordRepromptSubmit(
                    item = vaultItem,
                    password = "",
                ),
            )
        }
    }

    @Suppress("MaxLineLength")
    @Test
    fun `clicking a no folder item with password prompt should prompt for password before sending VaultItemClick upon Submit`() {
        val itemText = "Test Item"
        val userName = "Bitwarden"
        val password = "password1234"
        val vaultItem = VaultState.ViewState.VaultItem.Login(
            id = "12345",
            name = itemText.asText(),
            username = userName.asText(),
            overflowOptions = persistentListOf(),
            shouldShowMasterPasswordReprompt = true,
            hasDecryptionError = false,
        )
        mutableStateFlow.update {
            it.copy(
                viewState = DEFAULT_CONTENT_VIEW_STATE.copy(
                    noFolderItems = listOf(vaultItem),
                ),
            )
        }

        composeTestRule.onNode(hasScrollToNodeAction()).performScrollToNode(hasText(itemText))
        composeTestRule
            .onNodeWithText(text = itemText)
            .assertTextEquals(itemText, userName)
            .performClick()

        composeTestRule
            .onAllNodesWithText(text = "Master password confirmation")
            .filterToOne(hasAnyAncestor(isDialog()))
            .assertIsDisplayed()
        composeTestRule
            .onAllNodesWithText(
                text = "This action is protected, to continue please re-enter your master " +
                    "password to verify your identity.",
            )
            .filterToOne(hasAnyAncestor(isDialog()))
            .assertIsDisplayed()
        composeTestRule
            .onAllNodesWithText(text = "Master password")
            .filterToOne(hasAnyAncestor(isDialog()))
            .assertIsDisplayed()
            .performTextInput(text = password)
        composeTestRule
            .onAllNodesWithText(text = "Submit")
            .filterToOne(hasAnyAncestor(isDialog()))
            .assertIsDisplayed()
            .performClick()

        verify(exactly = 1) {
            viewModel.trySendAction(
                action = VaultAction.MasterPasswordRepromptSubmit(
                    item = vaultItem,
                    password = password,
                ),
            )
        }
    }

    @Test
    fun `login item count should update according to state`() {
        val rowText = "Login"
        mutableStateFlow.update {
            it.copy(viewState = DEFAULT_CONTENT_VIEW_STATE)
        }
        composeTestRule.onNode(hasScrollToNodeAction()).performScrollToNode(hasText(rowText))
        composeTestRule.onNodeWithText(rowText).assertTextEquals(rowText, 0.toString())

        val count = 45
        mutableStateFlow.update {
            it.copy(
                viewState = DEFAULT_CONTENT_VIEW_STATE.copy(
                    loginItemsCount = count,
                ),
            )
        }

        composeTestRule.onNode(hasScrollToNodeAction()).performScrollToNode(hasText(rowText))
        composeTestRule.onNodeWithText(rowText).assertTextEquals(rowText, count.toString())
    }

    @Test
    fun `clicking a login item should send LoginGroupClick action`() {
        val rowText = "Login"
        mutableStateFlow.update {
            it.copy(viewState = DEFAULT_CONTENT_VIEW_STATE)
        }

        composeTestRule.onNode(hasScrollToNodeAction()).performScrollToNode(hasText(rowText))
        composeTestRule.onNodeWithText(rowText).performClick()
        verify {
            viewModel.trySendAction(VaultAction.LoginGroupClick)
        }
    }

    @Test
    fun `card section should be visible based on state`() {
        mutableStateFlow.update { state ->
            state.copy(
                viewState = DEFAULT_CONTENT_VIEW_STATE.copy(
                    cardItemsCount = 1,
                    showCardGroup = true,
                    showBankAccountGroup = false,
                    showLicenseGroup = false,
                    showPassportGroup = false,
                ),
            )
        }

        composeTestRule
            .onNodeWithText("Card")
            .performScrollTo()
            .assertIsDisplayed()

        mutableStateFlow.update { state ->
            state.copy(
                viewState = DEFAULT_CONTENT_VIEW_STATE.copy(
                    cardItemsCount = 0,
                    showCardGroup = false,
                    showBankAccountGroup = false,
                    showLicenseGroup = false,
                    showPassportGroup = false,
                ),
            )
        }

        composeTestRule
            .onNodeWithText("Card")
            .assertIsNotDisplayed()
    }

    @Test
    fun `card item count should update according to state`() {
        val rowText = "Card"
        mutableStateFlow.update {
            it.copy(viewState = DEFAULT_CONTENT_VIEW_STATE)
        }
        composeTestRule.onNode(hasScrollToNodeAction()).performScrollToNode(hasText(rowText))
        composeTestRule.onNodeWithText(rowText).assertTextEquals(rowText, 0.toString())

        val count = 3
        mutableStateFlow.update {
            it.copy(
                viewState = DEFAULT_CONTENT_VIEW_STATE.copy(
                    cardItemsCount = count,
                ),
            )
        }

        composeTestRule.onNode(hasScrollToNodeAction()).performScrollToNode(hasText(rowText))
        composeTestRule.onNodeWithText(rowText).assertTextEquals(rowText, count.toString())
    }

    @Test
    fun `clicking a card item should send CardGroupClick action`() {
        val rowText = "Card"
        mutableStateFlow.update {
            it.copy(viewState = DEFAULT_CONTENT_VIEW_STATE)
        }

        composeTestRule.onNode(hasScrollToNodeAction()).performScrollToNode(hasText(rowText))
        composeTestRule.onNodeWithText(rowText).performClick()
        verify {
            viewModel.trySendAction(VaultAction.CardGroupClick)
        }
    }

    @Test
    fun `identity item count should update according to state`() {
        val rowText = "Identity"
        mutableStateFlow.update {
            it.copy(viewState = DEFAULT_CONTENT_VIEW_STATE)
        }
        composeTestRule.onNode(hasScrollToNodeAction()).performScrollToNode(hasText(rowText))
        composeTestRule.onNodeWithText(rowText).assertTextEquals(rowText, 0.toString())

        val count = 14
        mutableStateFlow.update {
            it.copy(
                viewState = DEFAULT_CONTENT_VIEW_STATE.copy(
                    identityItemsCount = count,
                ),
            )
        }

        composeTestRule.onNode(hasScrollToNodeAction()).performScrollToNode(hasText(rowText))
        composeTestRule.onNodeWithText(rowText).assertTextEquals(rowText, count.toString())
    }

    @Test
    fun `clicking an identity item should send IdentityGroupClick action`() {
        val rowText = "Identity"
        mutableStateFlow.update {
            it.copy(viewState = DEFAULT_CONTENT_VIEW_STATE)
        }

        composeTestRule.onNode(hasScrollToNodeAction()).performScrollToNode(hasText(rowText))
        composeTestRule.onNodeWithText(rowText).performClick()
        verify {
            viewModel.trySendAction(VaultAction.IdentityGroupClick)
        }
    }

    @Test
    fun `secure note item count should update according to state`() {
        val rowText = "Secure note"
        mutableStateFlow.update {
            it.copy(viewState = DEFAULT_CONTENT_VIEW_STATE)
        }
        composeTestRule.onNode(hasScrollToNodeAction()).performScrollToNode(hasText(rowText))
        composeTestRule.onNodeWithText(rowText).assertTextEquals(rowText, 0.toString())

        val count = 7
        mutableStateFlow.update {
            it.copy(
                viewState = DEFAULT_CONTENT_VIEW_STATE.copy(
                    secureNoteItemsCount = count,
                ),
            )
        }

        composeTestRule.onNode(hasScrollToNodeAction()).performScrollToNode(hasText(rowText))
        composeTestRule.onNodeWithText(rowText).assertTextEquals(rowText, count.toString())
    }

    @Test
    fun `clicking a secure note item should send SecureNoteGroupClick action`() {
        val rowText = "Secure note"
        mutableStateFlow.update {
            it.copy(viewState = DEFAULT_CONTENT_VIEW_STATE)
        }

        composeTestRule.onNode(hasScrollToNodeAction()).performScrollToNode(hasText(rowText))
        composeTestRule.onNodeWithText(rowText).performClick()
        verify {
            viewModel.trySendAction(VaultAction.SecureNoteGroupClick)
        }
    }

    @Test
    fun `archive count should update according to state`() {
        val rowText = "Archive"
        mutableStateFlow.update {
            it.copy(viewState = DEFAULT_CONTENT_VIEW_STATE)
        }
        // Header
        composeTestRule
            .onNodeWithTextAfterScroll(text = "HIDDEN ITEMS")
            .assertIsDisplayed()
        // Item
        composeTestRule
            .onNodeWithTextAfterScroll(rowText)
            .assertTextEquals(rowText, 0.toString())

        val archiveCount = 7
        mutableStateFlow.update {
            it.copy(viewState = DEFAULT_CONTENT_VIEW_STATE.copy(archivedItemsCount = archiveCount))
        }

        // Header
        composeTestRule
            .onNodeWithTextAfterScroll(text = "HIDDEN ITEMS")
            .assertIsDisplayed()
        // Item
        composeTestRule
            .onNodeWithTextAfterScroll(rowText)
            .assertTextEquals(rowText, archiveCount.toString())
    }

    @Test
    fun `clicking archive item should send ArchiveClick action`() {
        val rowText = "Archive"
        mutableStateFlow.update {
            it.copy(viewState = DEFAULT_CONTENT_VIEW_STATE)
        }

        composeTestRule.onNode(hasScrollToNodeAction()).performScrollToNode(hasText(rowText))
        composeTestRule.onAllNodes(hasText(rowText)).filterToOne(hasClickAction()).performClick()
        verify {
            viewModel.trySendAction(VaultAction.ArchiveClick)
        }
    }

    @Suppress("MaxLineLength")
    @Test
    fun `archive row should show that Archive is included in the trial in place of its count during an active trial`() {
        val rowText = "Archive"
        mutableStateFlow.update {
            it.copy(
                viewState = DEFAULT_CONTENT_VIEW_STATE.copy(archivedItemsCount = 7),
                isPremiumTrialActive = true,
            )
        }

        composeTestRule
            .onNodeWithTextAfterScroll(rowText)
            .assert(hasText("Included in your trial"))
            .assert(!hasText("7"))
    }

    @Test
    fun `archive row should show its count and no trial label without an active trial`() {
        val rowText = "Archive"
        mutableStateFlow.update {
            it.copy(
                viewState = DEFAULT_CONTENT_VIEW_STATE.copy(archivedItemsCount = 7),
                isPremiumTrialActive = false,
            )
        }

        composeTestRule
            .onNodeWithTextAfterScroll(rowText)
            .assertTextEquals(rowText, "7")
        composeTestRule
            .onAllNodesWithText(text = "Included in your trial")
            .assertCountEquals(0)
    }

    @Suppress("MaxLineLength")
    @Test
    fun `vault item options should mark Archive as included in the trial during an active trial`() {
        val itemText = "Test Item"
        mutableStateFlow.update {
            it.copy(
                viewState = DEFAULT_CONTENT_VIEW_STATE.copy(
                    favoriteItems = listOf(createTrialLabelVaultItem(name = itemText)),
                ),
                isPremiumTrialActive = true,
            )
        }

        composeTestRule.onNode(hasScrollToNodeAction()).performScrollToNode(hasText(itemText))
        composeTestRule
            .onNodeWithText(text = itemText)
            .onChildren()
            .filterToOne(hasContentDescription(value = "More options"))
            .performClick()

        composeTestRule
            .onAllNodesWithText(text = "Included in your trial")
            .filter(hasAnyAncestor(isDialog()))
            .assertCountEquals(1)
        composeTestRule
            .onNodeWithContentDescription(label = "Archive, Included in your trial")
            .assert(hasAnyAncestor(isDialog()))
            .assertIsDisplayed()
        composeTestRule
            .onNodeWithContentDescription(label = "View")
            .assert(hasAnyAncestor(isDialog()))
            .assertIsDisplayed()
    }

    @Test
    fun `vault item options should not mark Archive as included in the trial without a trial`() {
        val itemText = "Test Item"
        mutableStateFlow.update {
            it.copy(
                viewState = DEFAULT_CONTENT_VIEW_STATE.copy(
                    favoriteItems = listOf(createTrialLabelVaultItem(name = itemText)),
                ),
                isPremiumTrialActive = false,
            )
        }

        composeTestRule.onNode(hasScrollToNodeAction()).performScrollToNode(hasText(itemText))
        composeTestRule
            .onNodeWithText(text = itemText)
            .onChildren()
            .filterToOne(hasContentDescription(value = "More options"))
            .performClick()

        composeTestRule
            .onNodeWithContentDescription(label = "Archive")
            .assert(hasAnyAncestor(isDialog()))
            .assertIsDisplayed()
        composeTestRule
            .onAllNodesWithText(text = "Included in your trial")
            .assertCountEquals(0)
    }

    @Test
    fun `long clicking a vault item should show its options`() {
        val itemText = "Test Item"
        mutableStateFlow.update {
            it.copy(
                viewState = DEFAULT_CONTENT_VIEW_STATE.copy(
                    favoriteItems = listOf(createTrialLabelVaultItem(name = itemText)),
                ),
            )
        }

        composeTestRule.onNode(hasScrollToNodeAction()).performScrollToNode(hasText(itemText))
        composeTestRule
            .onNodeWithText(text = itemText)
            .performTouchInput { longClick() }

        composeTestRule
            .onNodeWithText(text = "Archive")
            .assert(hasAnyAncestor(isDialog()))
            .assertIsDisplayed()
    }

    @Test
    fun `vault item long click should be exposed to accessibility services as more options`() {
        val itemText = "Test Item"
        mutableStateFlow.update {
            it.copy(
                viewState = DEFAULT_CONTENT_VIEW_STATE.copy(
                    favoriteItems = listOf(createTrialLabelVaultItem(name = itemText)),
                ),
            )
        }

        composeTestRule.onNode(hasScrollToNodeAction()).performScrollToNode(hasText(itemText))
        composeTestRule
            .onNodeWithText(text = itemText)
            .assert(
                SemanticsMatcher("has a More options long click label") {
                    it.config.getOrNull(SemanticsActions.OnLongClick)?.label == "More options"
                },
            )
            .performSemanticsAction(SemanticsActions.OnLongClick)

        composeTestRule
            .onNodeWithText(text = "Archive")
            .assert(hasAnyAncestor(isDialog()))
            .assertIsDisplayed()
    }

    private fun createTrialLabelVaultItem(name: String): VaultState.ViewState.VaultItem.Login =
        VaultState.ViewState.VaultItem.Login(
            id = "12345",
            name = name.asText(),
            username = "Bitwarden".asText(),
            overflowOptions = persistentListOf(
                ListingItemOverflowAction.VaultAction.ViewClick(
                    cipherId = "12345",
                    cipherType = CipherType.LOGIN,
                    requiresPasswordReprompt = false,
                ),
                ListingItemOverflowAction.VaultAction.ArchiveClick(cipherId = "12345"),
            ),
            shouldShowMasterPasswordReprompt = false,
            hasDecryptionError = false,
        )

    @Test
    fun `trash count should update according to state`() {
        val rowText = "Trash"
        mutableStateFlow.update {
            it.copy(viewState = DEFAULT_CONTENT_VIEW_STATE)
        }
        // Header
        composeTestRule
            .onNodeWithTextAfterScroll(text = "HIDDEN ITEMS")
            .assertIsDisplayed()
        // Item
        composeTestRule
            .onNodeWithTextAfterScroll(rowText)
            .assertTextEquals(rowText, 0.toString())

        val trashCount = 5
        mutableStateFlow.update {
            it.copy(
                viewState = DEFAULT_CONTENT_VIEW_STATE.copy(
                    trashItemsCount = trashCount,
                ),
            )
        }

        // Header
        composeTestRule
            .onNodeWithTextAfterScroll(text = "HIDDEN ITEMS")
            .assertIsDisplayed()
        // Item
        composeTestRule
            .onNodeWithTextAfterScroll(rowText)
            .assertTextEquals(rowText, trashCount.toString())
    }

    @Test
    fun `clicking trash item should send TrashClick action`() {
        val rowText = "Trash"
        mutableStateFlow.update {
            it.copy(viewState = DEFAULT_CONTENT_VIEW_STATE)
        }

        composeTestRule.onNode(hasScrollToNodeAction()).performScrollToNode(hasText(rowText))
        composeTestRule.onAllNodes(hasText(rowText)).filterToOne(hasClickAction()).performClick()
        verify {
            viewModel.trySendAction(VaultAction.TrashClick)
        }
    }

    @Test
    fun `action card for importing logins should show based on state`() {
        mutableStateFlow.update {
            it.copy(
                viewState = VaultState.ViewState.NoItems,
            )
        }
        val importSavedLogins = "Import saved logins"
        composeTestRule
            .onNodeWithText(importSavedLogins)
            .assertDoesNotExist()

        mutableStateFlow.update {
            it.copy(
                viewState = VaultState.ViewState.NoItems,
                showImportActionCard = true,
            )
        }
        composeTestRule
            .onNodeWithText(importSavedLogins)
            .assertIsDisplayed()
    }

    @Test
    fun `when import action card is showing, clicking it should send ActionCardClick action`() {
        mutableStateFlow.update {
            it.copy(
                viewState = VaultState.ViewState.NoItems,
                showImportActionCard = true,
            )
        }
        composeTestRule
            .onNodeWithText("Get started")
            .performClick()

        verify {
            viewModel.trySendAction(
                VaultAction.ActionCardClick(
                    VaultState.ActionCardState.ImportItems(isPremiumTrialActive = false),
                ),
            )
        }
    }

    @Suppress("MaxLineLength")
    @Test
    fun `when import action card is showing, dismissing it should send DismissActionCardClick action`() {
        mutableStateFlow.update {
            it.copy(
                viewState = VaultState.ViewState.NoItems,
                showImportActionCard = true,
            )
        }
        composeTestRule
            .onNodeWithContentDescription("Close")
            .performClick()
        verify {
            viewModel.trySendAction(
                VaultAction.DismissActionCardClick(
                    VaultState.ActionCardState.ImportItems(isPremiumTrialActive = false),
                ),
            )
        }
    }

    @Test
    fun `import action card should show the trial copy when the trial is active`() {
        mutableStateFlow.update {
            it.copy(
                viewState = VaultState.ViewState.NoItems,
                showImportActionCard = true,
            )
        }
        val trialSubtitle =
            "Add logins, IDs, cards, and other items to get started using Premium features."
        val defaultSubtitle = "Use a computer to import logins from an existing password manager"
        composeTestRule.onNodeWithText(defaultSubtitle).assertIsDisplayed()
        composeTestRule.onNodeWithText(trialSubtitle).assertDoesNotExist()

        mutableStateFlow.update { it.copy(isPremiumTrialActive = true) }

        composeTestRule.onNodeWithText("Import saved logins").assertIsDisplayed()
        composeTestRule.onNodeWithText(trialSubtitle).assertIsDisplayed()
        composeTestRule.onNodeWithText("Get started").performClick()
        verify {
            viewModel.trySendAction(
                VaultAction.ActionCardClick(
                    VaultState.ActionCardState.ImportItems(isPremiumTrialActive = true),
                ),
            )
        }
    }

    @Test
    fun `trial welcome bottom sheet should show based on state`() {
        val headline = "Welcome to your free Bitwarden vault"
        composeTestRule.onNodeWithText(headline).assertDoesNotExist()

        mutableStateFlow.update { it.copy(shouldShowPremiumTrialWelcome = true) }

        composeTestRule
            .onNodeWithText(headline)
            .assert(hasAnyAncestor(isBottomSheet))
            .assertIsDisplayed()
        composeTestRule
            .onNodeWithText(
                "We’ve unlocked Premium for your first 30 days. No card needed. After that, " +
                    "you’ll switch to the Free plan and can upgrade anytime to keep using " +
                    "Premium features.",
            )
            .assertIsDisplayed()
        listOf(
            "Breeze through 2FA with built-in codes",
            "Keep documents safe and encrypted",
            "Share files securely with anyone using Send",
            "Archive items you don’t need without deleting them",
        ).forEach {
            composeTestRule.onNodeWithText(it).assert(hasAnyAncestor(isBottomSheet))
        }

        mutableStateFlow.update { it.copy(shouldShowPremiumTrialWelcome = false) }

        composeTestRule.onNodeWithText(headline).assertDoesNotExist()
    }

    @Test
    fun `trial welcome bottom sheet should not show while a dialog is showing`() {
        mutableStateFlow.update {
            it.copy(
                shouldShowPremiumTrialWelcome = true,
                dialog = VaultState.DialogState.Syncing,
            )
        }

        composeTestRule.onNodeWithText("Welcome to your free Bitwarden vault").assertDoesNotExist()
    }

    @Test
    fun `trial welcome Continue click should send PremiumTrialWelcomeDismiss action`() {
        mutableStateFlow.update { it.copy(shouldShowPremiumTrialWelcome = true) }

        composeTestRule
            .onAllNodesWithText("Continue")
            .filterToOne(hasAnyAncestor(isBottomSheet))
            .performScrollTo()
            .performSemanticsAction(SemanticsActions.OnClick)
        dispatcher.advanceTimeByAndRunCurrent(1000L)

        verify(exactly = 1) {
            viewModel.trySendAction(VaultAction.PremiumTrialWelcomeDismiss)
        }
    }

    @Suppress("MaxLineLength")
    @Test
    fun `US PremiumTrialEndingSoon action card should display the days left, the copy and the price`() {
        mutableStateFlow.value = DEFAULT_STATE.copy(
            premiumCard = PremiumCard.PREMIUM_TRIAL_ENDING_SOON,
            premiumTrialDaysRemaining = 5,
            isInAppUpgradeAvailable = true,
            premiumMonthlyPriceText = "$1.65",
            viewState = DEFAULT_CONTENT_VIEW_STATE,
        )

        composeTestRule
            .onNodeWithText(text = "Premium trial: 5 days left")
            .assertIsDisplayed()
        composeTestRule
            .onNodeWithText(
                text = "Keep using archive, verification codes, and more after your trial " +
                    "ends. $1.65 / month, cancel anytime.",
            )
            .assertIsDisplayed()
        composeTestRule
            .onNodeWithText(text = "Keep Premium")
            .assertIsDisplayed()
        composeTestRule
            .onNodeWithText(text = "Premium trial • 5 days left")
            .assertDoesNotExist()
    }

    @Suppress("MaxLineLength")
    @Test
    fun `US PremiumTrialEndingSoon action card should leave out the price when it is not known`() {
        mutableStateFlow.value = DEFAULT_STATE.copy(
            premiumCard = PremiumCard.PREMIUM_TRIAL_ENDING_SOON,
            premiumTrialDaysRemaining = 1,
            isInAppUpgradeAvailable = true,
            premiumMonthlyPriceText = null,
            viewState = DEFAULT_CONTENT_VIEW_STATE,
        )

        composeTestRule
            .onNodeWithText(text = "Premium trial: 1 day left")
            .assertIsDisplayed()
        composeTestRule
            .onNodeWithText(
                text = "Keep using archive, verification codes, and more after your trial ends.",
            )
            .assertIsDisplayed()
    }

    @Test
    fun `Non-US PremiumTrialEndingSoon action card should display the Non-US copy`() {
        mutableStateFlow.value = DEFAULT_STATE.copy(
            premiumCard = PremiumCard.PREMIUM_TRIAL_ENDING_SOON,
            premiumTrialDaysRemaining = 2,
            isInAppUpgradeAvailable = false,
            viewState = DEFAULT_CONTENT_VIEW_STATE,
        )

        composeTestRule
            .onNodeWithText(text = "Premium trial • 2 days left")
            .assertIsDisplayed()
        composeTestRule
            .onNodeWithText(
                text = "Your trial ends in 2 days. Then you’ll switch to the Free plan. You can " +
                    "upgrade now by going to the Bitwarden web app.",
            )
            .assertIsDisplayed()
        composeTestRule
            .onNodeWithText(text = "Got it")
            .assertIsDisplayed()
        composeTestRule
            .onNodeWithText(text = "Keep Premium")
            .assertDoesNotExist()
    }

    @Test
    fun `Non-US PremiumTrialEndingSoon action card should use the singular for one day left`() {
        mutableStateFlow.value = DEFAULT_STATE.copy(
            premiumCard = PremiumCard.PREMIUM_TRIAL_ENDING_SOON,
            premiumTrialDaysRemaining = 1,
            isInAppUpgradeAvailable = false,
            viewState = DEFAULT_CONTENT_VIEW_STATE,
        )

        composeTestRule
            .onNodeWithText(text = "Premium trial • 1 day left")
            .assertIsDisplayed()
        composeTestRule
            .onNodeWithText(
                text = "Your trial ends in 1 day. Then you’ll switch to the Free plan. You can " +
                    "upgrade now by going to the Bitwarden web app.",
            )
            .assertIsDisplayed()
    }

    @Test
    fun `PremiumTrialEndingSoon action card button and dismiss clicks should send actions`() {
        mutableStateFlow.value = DEFAULT_STATE.copy(
            premiumCard = PremiumCard.PREMIUM_TRIAL_ENDING_SOON,
            premiumTrialDaysRemaining = 5,
            isInAppUpgradeAvailable = true,
            premiumMonthlyPriceText = "$1.65",
            viewState = DEFAULT_CONTENT_VIEW_STATE,
        )
        val actionCard = VaultState.ActionCardState.PremiumTrialEndingSoon(
            daysRemaining = 5,
            isInAppUpgradeAvailable = true,
            monthlyPriceText = "$1.65",
        )

        composeTestRule
            .onNodeWithText(text = "Keep Premium")
            .performClick()
        composeTestRule
            .onNodeWithContentDescription(label = "Close")
            .performClick()

        verify(exactly = 1) {
            viewModel.trySendAction(VaultAction.ActionCardClick(actionCard = actionCard))
            viewModel.trySendAction(VaultAction.DismissActionCardClick(actionCard = actionCard))
        }
    }

    @Test
    fun `US PremiumTrialEnded action card should display the US copy and send actions`() {
        mutableStateFlow.value = DEFAULT_STATE.copy(
            premiumCard = PremiumCard.PREMIUM_TRIAL_ENDED,
            isInAppUpgradeAvailable = true,
            viewState = DEFAULT_CONTENT_VIEW_STATE,
        )
        val actionCard = VaultState.ActionCardState.PremiumTrialEnded(
            isInAppUpgradeAvailable = true,
        )

        composeTestRule
            .onNodeWithText(text = "Your Premium trial has ended")
            .assertIsDisplayed()
        composeTestRule
            .onNodeWithText(
                text = "You’re now on the Free plan. You can upgrade to keep using the Premium " +
                    "features you love.",
            )
            .assertIsDisplayed()
        composeTestRule
            .onNodeWithText(text = "Upgrade to Premium")
            .performClick()
        composeTestRule
            .onNodeWithContentDescription(label = "Close")
            .performClick()

        verify(exactly = 1) {
            viewModel.trySendAction(VaultAction.ActionCardClick(actionCard = actionCard))
            viewModel.trySendAction(VaultAction.DismissActionCardClick(actionCard = actionCard))
        }
    }

    @Test
    fun `Non-US PremiumTrialEnded action card should display the Non-US copy and send actions`() {
        mutableStateFlow.value = DEFAULT_STATE.copy(
            premiumCard = PremiumCard.PREMIUM_TRIAL_ENDED,
            isInAppUpgradeAvailable = false,
            viewState = VaultState.ViewState.NoItems,
        )
        val actionCard = VaultState.ActionCardState.PremiumTrialEnded(
            isInAppUpgradeAvailable = false,
        )

        composeTestRule
            .onNodeWithText(text = "Your Premium trial has ended")
            .assertIsDisplayed()
        composeTestRule
            .onNodeWithText(
                text = "You’re now on the Free plan. You can upgrade in the Bitwarden web app " +
                    "to keep using the Premium features you love.",
            )
            .assertIsDisplayed()
        composeTestRule
            .onNodeWithText(text = "Upgrade to Premium")
            .assertDoesNotExist()
        composeTestRule
            .onNodeWithText(text = "Got it")
            .performClick()

        verify(exactly = 1) {
            viewModel.trySendAction(VaultAction.ActionCardClick(actionCard = actionCard))
        }
    }

    @Test
    fun `US last day reminder should show based on state with the price`() {
        val title = "Your Premium trial ends in 1 day"
        composeTestRule.onNodeWithText(title).assertDoesNotExist()

        mutableStateFlow.update {
            it.copy(
                premiumTrialDaysRemaining = 1,
                isInAppUpgradeAvailable = true,
                premiumMonthlyPriceText = "$1.65",
                shouldShowPremiumTrialLastDayDialog = true,
            )
        }

        composeTestRule
            .onNodeWithText(title)
            .assert(hasAnyAncestor(isDialog()))
            .assertIsDisplayed()
        composeTestRule
            .onNodeWithText(
                "Upgrade now to keep using the Premium features you love. If you choose not " +
                    "to, you’ll be downgraded to the Free plan. $1.65 / month, cancel anytime.",
            )
            .assert(hasAnyAncestor(isDialog()))
            .assertIsDisplayed()

        mutableStateFlow.update { it.copy(shouldShowPremiumTrialLastDayDialog = false) }

        composeTestRule.onNodeWithText(title).assertDoesNotExist()
    }

    @Test
    fun `US last day reminder should leave out the price when it is not known`() {
        mutableStateFlow.update {
            it.copy(
                premiumTrialDaysRemaining = 1,
                isInAppUpgradeAvailable = true,
                premiumMonthlyPriceText = null,
                shouldShowPremiumTrialLastDayDialog = true,
            )
        }

        composeTestRule
            .onNodeWithText(
                "Upgrade now to keep using the Premium features you love. If you choose not " +
                    "to, you’ll be downgraded to the Free plan.",
            )
            .assert(hasAnyAncestor(isDialog()))
            .assertIsDisplayed()
    }

    @Test
    fun `US last day reminder buttons should send their actions`() {
        mutableStateFlow.update {
            it.copy(
                premiumTrialDaysRemaining = 1,
                isInAppUpgradeAvailable = true,
                shouldShowPremiumTrialLastDayDialog = true,
            )
        }

        composeTestRule
            .onAllNodesWithText("Keep Premium")
            .filterToOne(hasAnyAncestor(isDialog()))
            .performClick()
        composeTestRule
            .onAllNodesWithText("Not now")
            .filterToOne(hasAnyAncestor(isDialog()))
            .performClick()

        verify(exactly = 1) {
            viewModel.trySendAction(VaultAction.PremiumTrialLastDayDialogKeepPremiumClick)
            viewModel.trySendAction(VaultAction.PremiumTrialLastDayDialogDismiss)
        }
    }

    @Test
    fun `Non-US last day reminder should show the Non-US copy and Got it`() {
        mutableStateFlow.update {
            it.copy(
                premiumTrialDaysRemaining = 1,
                isInAppUpgradeAvailable = false,
                shouldShowPremiumTrialLastDayDialog = true,
            )
        }

        composeTestRule
            .onNodeWithText("Your Premium trial ends in 1 day")
            .assert(hasAnyAncestor(isDialog()))
            .assertIsDisplayed()
        composeTestRule
            .onNodeWithText(
                "When your trial ends, you’ll switch to the Free plan. To keep Premium, " +
                    "upgrade in the Bitwarden web app.",
            )
            .assert(hasAnyAncestor(isDialog()))
            .assertIsDisplayed()
        composeTestRule.onNodeWithText("Keep Premium").assertDoesNotExist()
        composeTestRule.onNodeWithText("Not now").assertDoesNotExist()

        composeTestRule
            .onAllNodesWithText("Got it")
            .filterToOne(hasAnyAncestor(isDialog()))
            .performClick()

        verify(exactly = 1) {
            viewModel.trySendAction(VaultAction.PremiumTrialLastDayDialogDismiss)
        }
    }

    @Test
    fun `last day reminder should not show while the welcome or another dialog is showing`() {
        mutableStateFlow.update {
            it.copy(
                premiumTrialDaysRemaining = 1,
                isInAppUpgradeAvailable = true,
                shouldShowPremiumTrialLastDayDialog = true,
                shouldShowPremiumTrialWelcome = true,
            )
        }
        composeTestRule.onNodeWithText("Your Premium trial ends in 1 day").assertDoesNotExist()
        composeTestRule
            .onNodeWithText("Welcome to your free Bitwarden vault")
            .assertIsDisplayed()

        mutableStateFlow.update {
            it.copy(
                shouldShowPremiumTrialWelcome = false,
                dialog = VaultState.DialogState.Syncing,
            )
        }
        composeTestRule.onNodeWithText("Your Premium trial ends in 1 day").assertDoesNotExist()
    }

    @Test
    fun `when NavigateToImportLogins is sent, it should call onNavigateToImportLogins`() {
        mutableEventFlow.tryEmit(VaultEvent.NavigateToImportLogins)
        assertTrue(onNavigateToImportLoginsCalled)
    }

    @Test
    fun `when NavigateToSetupAutofill is sent, it should call onNavigateToSetupAutofill`() {
        mutableEventFlow.tryEmit(VaultEvent.NavigateToSetupAutofill)
        assertTrue(onNavigateToSetupAutofillCalled)
    }

    @Test
    fun `when NavigateToSetupBrowserAutofill is sent, it should call its callback`() {
        mutableEventFlow.tryEmit(VaultEvent.NavigateToSetupBrowserAutofill)
        assertTrue(onNavigateToSetupBrowserAutofillCalled)
    }

    @Test
    fun `when NavigateToAbout is sent, it should call onNavigateToAbout`() {
        mutableEventFlow.tryEmit(VaultEvent.NavigateToAbout)
        assertTrue(onNavigateToAboutCalled)
    }

    @Test
    fun `when NavigateToAutofillSettings is sent, it should call onNavigateToAutofillSettings`() {
        mutableEventFlow.tryEmit(VaultEvent.NavigateToAutofillSettings)
        assertTrue(onNavigateToAutofillCalled)
    }

    @Test
    fun `when NavigateToUpgradePremium is sent, it should call onNavigateToPlan`() {
        mutableEventFlow.tryEmit(VaultEvent.NavigateToUpgradePremium)
        assertTrue(onNavigateToPlanCalled)
    }

    @Test
    fun `when NavigateToSettings is sent, it should call onNavigateToSettings`() {
        mutableEventFlow.tryEmit(VaultEvent.NavigateToSettings)
        assertTrue(onNavigateToSettingsCalled)
    }

    @Test
    fun `when NavigateToPremiumTrial is sent, it should call onNavigateToPremiumTrial`() {
        mutableEventFlow.tryEmit(VaultEvent.NavigateToPremiumTrial)
        assertTrue(onNavigateToPremiumTrialCalled)
    }

    @Test
    fun `when ShowSnackbar is sent snackbar should be displayed`() {
        val data = BitwardenSnackbarData("message".asText())
        mutableEventFlow.tryEmit(VaultEvent.ShowSnackbar(data))
        composeTestRule.onNodeWithText("message").assertIsDisplayed()
    }

    @Test
    fun `when snackbar is displayed clicking on it should dismiss`() {
        val data = BitwardenSnackbarData("message".asText())
        mutableEventFlow.tryEmit(VaultEvent.ShowSnackbar(data))
        composeTestRule
            .onNodeWithText("message")
            .assertIsDisplayed()
            .performClick()
        composeTestRule
            .onNodeWithText("message")
            .assertIsNotDisplayed()
    }

    @Test
    fun `SSH key group header should display correctly based on state`() {
        val count = 1
        // Verify SSH key group is displayed when showSshKeys is true
        mutableStateFlow.update {
            it.copy(
                viewState = DEFAULT_CONTENT_VIEW_STATE.copy(
                    sshKeyItemsCount = count,
                ),
            )
        }
        composeTestRule
            .onNodeWithText("SSH key")
            .assertTextEquals("SSH key", count.toString())
            .assertIsDisplayed()
    }

    @Test
    fun `SSH key vault items should display correctly based on state`() {
        // Verify SSH key vault items are displayed when showSshKeys is true
        mutableStateFlow.update {
            it.copy(
                viewState = DEFAULT_CONTENT_VIEW_STATE.copy(
                    noFolderItems = listOf(
                        VaultState.ViewState.VaultItem.SshKey(
                            id = "mockId",
                            name = "mockSshKey".asText(),
                            overflowOptions = persistentListOf(),
                            shouldShowMasterPasswordReprompt = false,
                            hasDecryptionError = false,
                        ),
                    ),
                ),
            )
        }
        composeTestRule
            .onNodeWithTextAfterScroll("mockSshKey")
            .assertIsDisplayed()
    }

    @Test
    fun `Bank account group header should display correctly based on state`() {
        val count = 2
        mutableStateFlow.update {
            it.copy(
                viewState = DEFAULT_CONTENT_VIEW_STATE.copy(
                    bankAccountItemsCount = count,
                    showBankAccountGroup = true,
                    showLicenseGroup = true,
                    showPassportGroup = true,
                ),
            )
        }
        composeTestRule
            .onNodeWithTextAfterScroll("Bank account")
            .assertTextEquals("Bank account", count.toString())
            .assertIsDisplayed()
    }

    @Test
    fun `clicking a bank account group should send BankAccountGroupClick action`() {
        val rowText = "Bank account"
        mutableStateFlow.update {
            it.copy(
                viewState = DEFAULT_CONTENT_VIEW_STATE.copy(
                    bankAccountItemsCount = 1,
                    showBankAccountGroup = true,
                    showLicenseGroup = true,
                    showPassportGroup = true,
                ),
            )
        }

        composeTestRule.onNode(hasScrollToNodeAction()).performScrollToNode(hasText(rowText))
        composeTestRule.onNodeWithText(rowText).performClick()
        verify {
            viewModel.trySendAction(VaultAction.BankAccountGroupClick)
        }
    }

    @Test
    fun `License group header should display correctly based on state`() {
        val count = 3
        mutableStateFlow.update {
            it.copy(
                viewState = DEFAULT_CONTENT_VIEW_STATE.copy(
                    licenseItemsCount = count,
                    passportItemsCount = 0,
                    showLicenseGroup = true,
                    showPassportGroup = true,
                ),
            )
        }
        composeTestRule
            .onNodeWithTextAfterScroll("License")
            .assertTextEquals("License", count.toString())
            .assertIsDisplayed()
    }

    @Test
    fun `License group should not display when showLicenseGroup is false`() {
        mutableStateFlow.update {
            it.copy(
                viewState = DEFAULT_CONTENT_VIEW_STATE.copy(
                    licenseItemsCount = 0,
                    passportItemsCount = 0,
                    showLicenseGroup = false,
                    showPassportGroup = false,
                ),
            )
        }
        composeTestRule
            .onNodeWithTag("LicenseFilter")
            .assertDoesNotExist()
    }

    @Test
    fun `clicking a license group should send LicenseGroupClick action`() {
        val rowText = "License"
        mutableStateFlow.update {
            it.copy(
                viewState = DEFAULT_CONTENT_VIEW_STATE.copy(
                    licenseItemsCount = 1,
                    passportItemsCount = 0,
                    showLicenseGroup = true,
                    showPassportGroup = true,
                ),
            )
        }

        composeTestRule.onNode(hasScrollToNodeAction()).performScrollToNode(hasText(rowText))
        composeTestRule.onNodeWithText(rowText).performClick()
        verify {
            viewModel.trySendAction(VaultAction.LicenseGroupClick)
        }
    }

    @Test
    fun `Passport group header should display correctly based on state`() {
        val count = 3
        mutableStateFlow.update {
            it.copy(
                viewState = DEFAULT_CONTENT_VIEW_STATE.copy(
                    licenseItemsCount = 0,
                    passportItemsCount = count,
                    showLicenseGroup = false,
                    showPassportGroup = true,
                ),
            )
        }
        composeTestRule
            .onNodeWithTextAfterScroll("Passport")
            .assertTextEquals("Passport", count.toString())
            .assertIsDisplayed()
    }

    @Test
    fun `Passport group should not display when showPassportGroup is false`() {
        mutableStateFlow.update {
            it.copy(
                viewState = DEFAULT_CONTENT_VIEW_STATE.copy(
                    licenseItemsCount = 0,
                    passportItemsCount = 0,
                    showLicenseGroup = false,
                    showPassportGroup = false,
                ),
            )
        }
        composeTestRule
            .onNodeWithTag("PassportFilter")
            .assertDoesNotExist()
    }

    @Test
    fun `clicking a passport group should send PassportGroupClick action`() {
        val rowText = "Passport"
        mutableStateFlow.update {
            it.copy(
                viewState = DEFAULT_CONTENT_VIEW_STATE.copy(
                    licenseItemsCount = 0,
                    passportItemsCount = 1,
                    showLicenseGroup = false,
                    showPassportGroup = true,
                ),
            )
        }

        composeTestRule.onNode(hasScrollToNodeAction()).performScrollToNode(hasText(rowText))
        composeTestRule.onNodeWithText(rowText).performClick()
        verify {
            viewModel.trySendAction(VaultAction.PassportGroupClick)
        }
    }

    @Test
    fun `LifecycleResumed action is sent when the screen is resumed`() {
        verify { viewModel.trySendAction(VaultAction.LifecycleResumed) }
    }

    @Test
    fun `PromptForAppReview triggers app review manager`() {
        mutableEventFlow.tryEmit(VaultEvent.PromptForAppReview)
        dispatcher.advanceTimeByAndRunCurrent(4000L)
        verify(exactly = 1) { appReviewManager.promptForReview() }
    }

    @Suppress("MaxLineLength")
    @Test
    fun `NavigateToAddItemScreen event calls onNavigateToAddFolder callback when cipher item type is FOLDER`() {
        mutableEventFlow.tryEmit(VaultEvent.NavigateToAddFolder)
        assertTrue(onNavigateToAddFolderCalled)
        assertNull(onNavigateToAddFolderParentFolderName)
    }

    @Test
    fun `SelectVaultAddItemType dialog state show vault item type selection dialog`() {
        mutableStateFlow.update {
            it.copy(
                dialog = VaultState.DialogState.SelectVaultAddItemType(
                    persistentListOf(CreateVaultItemType.SSH_KEY),
                ),
            )
        }

        composeTestRule
            .onNode(isDialog())
            .assertIsDisplayed()

        composeTestRule
            .onAllNodesWithText("Type")
            .filterToOne(hasAnyAncestor(isDialog()))
            .assertIsDisplayed()
    }

    @Test
    fun `SelectVaultAddItemType dialog state hide vault item type selection if excluded`() {
        mutableStateFlow.update {
            it.copy(
                dialog = VaultState.DialogState.SelectVaultAddItemType(
                    persistentListOf(
                        CreateVaultItemType.SSH_KEY,
                        CreateVaultItemType.CARD,
                    ),
                ),
            )
        }

        composeTestRule
            .onNode(isDialog())
            .assertIsDisplayed()

        composeTestRule
            .onAllNodesWithText("Type")
            .filterToOne(hasAnyAncestor(isDialog()))
            .assertIsDisplayed()

        composeTestRule
            .onAllNodesWithText("Card")
            .filterToOne(hasAnyAncestor(isDialog()))
            .assertDoesNotExist()

        composeTestRule
            .onAllNodesWithText("SSH key")
            .filterToOne(hasAnyAncestor(isDialog()))
            .assertDoesNotExist()

        composeTestRule
            .onAllNodesWithText("Card")
            .filterToOne(hasAnyAncestor(isDialog()))
            .assertDoesNotExist()
    }

    @Test
    fun `when option is selected in SelectVaultAddItemType dialog add item action is sent`() {
        mutableStateFlow.update {
            it.copy(
                dialog = VaultState.DialogState.SelectVaultAddItemType(
                    persistentListOf(CreateVaultItemType.SSH_KEY),
                ),
            )
        }

        composeTestRule
            .onNode(isDialog())
            .assertIsDisplayed()

        composeTestRule
            .onAllNodesWithText("Card")
            .filterToOne(hasAnyAncestor(isDialog()))
            .performClick()

        verify(exactly = 1) {
            viewModel.trySendAction(VaultAction.DialogDismiss)
            viewModel.trySendAction(
                VaultAction.AddItemClick(
                    CreateVaultItemType.CARD,
                ),
            )
        }
    }

    @Test
    fun `on FlightRecorder Snackbar close click sends the DismissFlightRecorderSnackbar`() =
        runTest {
            mutableStateFlow.update {
                it.copy(
                    flightRecorderSnackBar = BitwardenSnackbarData(
                        message = BitwardenString.flight_recorder_banner_message.asText(
                            "4/12/25",
                            "9:15 AM",
                        ),
                        messageHeader = BitwardenString.flight_recorder_banner_title.asText(),
                        actionLabel = BitwardenString.go_to_settings.asText(),
                        withDismissAction = true,
                    ),
                )
            }

            composeTestRule.onNodeWithText(text = "Flight recorder on").assertIsDisplayed()
            composeTestRule.onNodeWithContentDescription(label = "Close").performClick()
            verify(exactly = 1) {
                viewModel.trySendAction(VaultAction.DismissFlightRecorderSnackbar)
            }
        }

    @Suppress("MaxLineLength")
    @Test
    fun `on FlightRecorder Snackbar go to setting click sends the FlightRecorderGoToSettingsClick`() =
        runTest {
            mutableStateFlow.update {
                it.copy(
                    flightRecorderSnackBar = BitwardenSnackbarData(
                        message = BitwardenString.flight_recorder_banner_message.asText(
                            "4/12/25",
                            "9:15 AM",
                        ),
                        messageHeader = BitwardenString.flight_recorder_banner_title.asText(),
                        actionLabel = BitwardenString.go_to_settings.asText(),
                        withDismissAction = true,
                    ),
                )
            }

            composeTestRule.onNodeWithText(text = "Flight recorder on").assertIsDisplayed()
            composeTestRule.onNodeWithText(text = "Go to settings").performClick()
            verify(exactly = 1) {
                viewModel.trySendAction(VaultAction.FlightRecorderGoToSettingsClick)
            }
        }
}

private val ACTIVE_ACCOUNT_SUMMARY = AccountSummary(
    userId = "activeUserId",
    name = "Active User",
    email = "active@bitwarden.com",
    avatarColorHex = "#aa00aa",
    environmentLabel = "bitwarden.com",
    isActive = true,
    isLoggedIn = true,
    isVaultUnlocked = true,
)

private val LOCKED_ACCOUNT_SUMMARY = AccountSummary(
    userId = "lockedUserId",
    name = "Locked User",
    email = "locked@bitwarden.com",
    avatarColorHex = "#00aaaa",
    environmentLabel = "bitwarden.com",
    isActive = false,
    isLoggedIn = true,
    isVaultUnlocked = false,
)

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

private val DEFAULT_STATE: VaultState = VaultState(
    appBarTitle = BitwardenString.my_vault.asText(),
    avatarColorString = "#aa00aa",
    initials = "AU",
    accountSummaries = persistentListOf(
        ACTIVE_ACCOUNT_SUMMARY,
        LOCKED_ACCOUNT_SUMMARY,
    ),
    viewState = VaultState.ViewState.Loading,
    isPremium = false,
    isPullToRefreshSettingEnabled = false,
    baseIconUrl = Environment.Prod.Us.baseIconUrl,
    isIconLoadingDisabled = false,
    hasMasterPassword = true,
    isRefreshing = false,
    showImportActionCard = false,
    flightRecorderSnackBar = null,
    cipherDecryptionFailureIds = persistentListOf(),
    hasShownDecryptionFailureAlert = false,
    restrictItemTypesPolicyOrgIds = emptyList(),
    isIntroducingArchiveActionCardDismissed = false,
    validTotpIds = persistentSetOf(),
    policyBanner = null,
)

private val DEFAULT_CONTENT_VIEW_STATE: VaultState.ViewState.Content = VaultState.ViewState.Content(
    loginItemsCount = 0,
    cardItemsCount = 0,
    identityItemsCount = 0,
    secureNoteItemsCount = 0,
    favoriteItems = emptyList(),
    folderItems = emptyList(),
    noFolderItems = emptyList(),
    collectionItems = emptyList(),
    trashItemsCount = 0,
    totpItemsCount = 0,
    itemTypesCount = 4,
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
)
