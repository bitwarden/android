package com.x8bit.bitwarden.ui.tools.feature.send.addedit

import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.filterToOne
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.isPopup
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import com.bitwarden.core.data.repository.util.bufferedMutableSharedFlow
import com.bitwarden.network.model.SendAccessTypeJson
import com.bitwarden.ui.platform.components.snackbar.model.BitwardenSnackbarData
import com.bitwarden.ui.platform.manager.IntentManager
import com.bitwarden.ui.platform.manager.exit.ExitManager
import com.bitwarden.ui.platform.resource.BitwardenString
import com.bitwarden.ui.util.asText
import com.bitwarden.ui.util.assertNoDialogExists
import com.bitwarden.ui.util.isEditableText
import com.bitwarden.ui.util.isProgressBar
import com.x8bit.bitwarden.ui.platform.base.BitwardenComposeTest
import com.x8bit.bitwarden.ui.platform.manager.permissions.FakePermissionManager
import com.x8bit.bitwarden.ui.tools.feature.generator.model.GeneratorMode
import com.x8bit.bitwarden.ui.tools.feature.send.addedit.model.AddEditSendType
import com.x8bit.bitwarden.ui.tools.feature.send.addedit.model.AuthEmail
import com.x8bit.bitwarden.ui.tools.feature.send.addedit.model.SendAuth
import com.x8bit.bitwarden.ui.tools.feature.send.model.SendItemType
import io.mockk.every
import io.mockk.just
import io.mockk.mockk
import io.mockk.runs
import io.mockk.verify
import kotlinx.collections.immutable.persistentListOf
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.jupiter.api.Assertions.assertEquals
import java.time.Instant

@Suppress("LargeClass")
class AddEditSendScreenTest : BitwardenComposeTest() {

    private var navgatedGeneratorMode: GeneratorMode.Modal? = null
    private var onNavigateBackCalled = false
    private var onNavigateUpToSearchOrRootCalled = false
    private var onNavigateToPlanCalled = false

    private val exitManager: ExitManager = mockk(relaxed = true) {
        every { exitApplication() } just runs
    }
    private val permissionsManager = FakePermissionManager()
    private val intentManager: IntentManager = mockk(relaxed = true) {
        every { shareText(any()) } just runs
    }
    private val mutableEventFlow = bufferedMutableSharedFlow<AddEditSendEvent>()
    private val mutableStateFlow = MutableStateFlow(DEFAULT_STATE)
    private val viewModel = mockk<AddEditSendViewModel>(relaxed = true) {
        every { eventFlow } returns mutableEventFlow
        every { stateFlow } returns mutableStateFlow
    }

    @Before
    fun setUp() {
        setContent(
            exitManager = exitManager,
            intentManager = intentManager,
            permissionsManager = permissionsManager,
        ) {
            AddEditSendScreen(
                viewModel = viewModel,
                onNavigateBack = { onNavigateBackCalled = true },
                onNavigateUpToSearchOrRoot = { onNavigateUpToSearchOrRootCalled = true },
                onNavigateToGeneratorModal = { mode ->
                    navgatedGeneratorMode = mode
                },
                onNavigateToPlan = { onNavigateToPlanCalled = true },
            )
        }
    }

    @Test
    fun `on NavigateBack should call onNavigateBack`() {
        mutableEventFlow.tryEmit(AddEditSendEvent.NavigateBack)
        assertTrue(onNavigateBackCalled)
    }

    @Test
    fun `on NavigateUpToSearchOrRoot should call onNavigateUpToSearchOrRootCalled`() {
        mutableEventFlow.tryEmit(AddEditSendEvent.NavigateUpToSearchOrRoot)
        assertTrue(onNavigateUpToSearchOrRootCalled)
    }

    @Test
    fun `on NavigateToGeneratorModal event should call onNavigateToGeneratorModal`() {
        val mode = GeneratorMode.Modal.Password

        mutableEventFlow.tryEmit(
            AddEditSendEvent.NavigateToGeneratorModal(mode),
        )

        assertEquals(mode, navgatedGeneratorMode)
    }

    @Test
    fun `on NavigateToPlanModal event should call onNavigateToPlan`() {
        mutableEventFlow.tryEmit(AddEditSendEvent.NavigateToPlanModal)
        assertTrue(onNavigateToPlanCalled)
    }

    @Test
    fun `ExitApp should call exitApplication on ExitManager`() {
        mutableEventFlow.tryEmit(AddEditSendEvent.ExitApp)
        verify {
            exitManager.exitApplication()
        }
    }

    @Test
    fun `on ShowSnackbar event should display the snackbar`() {
        val message = "message"
        val data = BitwardenSnackbarData(message = message.asText())
        mutableEventFlow.tryEmit(AddEditSendEvent.ShowSnackbar(data = data))
        composeTestRule
            .onNodeWithText(text = message)
            .assertIsDisplayed()
    }

    @Test
    fun `on ShowShareSheet should call shareText on IntentManager`() {
        val text = "sharable stuff"
        mutableEventFlow.tryEmit(AddEditSendEvent.ShowShareSheet(text))
        verify {
            intentManager.shareText(text)
        }
    }

    @Test
    fun `on close icon click should send CloseClick`() {
        composeTestRule
            .onNodeWithContentDescription("Close")
            .performClick()
        verify { viewModel.trySendAction(AddEditSendAction.CloseClick) }
    }

    @Test
    fun `on system back should send CloseClick`() {
        backDispatcher?.onBackPressed()
        verify { viewModel.trySendAction(AddEditSendAction.CloseClick) }
    }

    @Test
    fun `display navigation icon according to state`() {
        mutableStateFlow.update { it.copy(isShared = false) }
        composeTestRule.onNodeWithContentDescription("Close").assertIsDisplayed()
        mutableStateFlow.update { it.copy(isShared = true) }
        composeTestRule.onNodeWithContentDescription("Close").assertDoesNotExist()
    }

    @Test
    fun `screen title should update according to state`() {
        mutableStateFlow.update {
            it.copy(sendType = SendItemType.TEXT, addEditSendType = AddEditSendType.AddItem)
        }
        composeTestRule.onNodeWithText(text = "New text Send").assertIsDisplayed()
        mutableStateFlow.update {
            it.copy(
                sendType = SendItemType.TEXT,
                addEditSendType = AddEditSendType.EditItem(sendItemId = "send_id"),
            )
        }
        composeTestRule.onNodeWithText(text = "Edit text Send").assertIsDisplayed()

        mutableStateFlow.update {
            it.copy(sendType = SendItemType.FILE, addEditSendType = AddEditSendType.AddItem)
        }
        composeTestRule.onNodeWithText(text = "New file Send").assertIsDisplayed()
        mutableStateFlow.update {
            it.copy(
                sendType = SendItemType.FILE,
                addEditSendType = AddEditSendType.EditItem(sendItemId = "send_id"),
            )
        }
        composeTestRule.onNodeWithText(text = "Edit file Send").assertIsDisplayed()
    }

    @Test
    fun `on save click should send SaveClick`() {
        composeTestRule
            .onNodeWithText("Save")
            .performClick()
        verify { viewModel.trySendAction(AddEditSendAction.SaveClick) }
    }

    @Test
    fun `on copyPassword click should send PasswordCopyClick when passwordInput is not empty`() {
        mutableStateFlow.update {
            it.copy(
                viewState = DEFAULT_VIEW_STATE.copy(
                    common = DEFAULT_COMMON_STATE.copy(
                        hasPassword = false,
                        sendAuth = SendAuth.Password,
                        passwordInput = "somePass",
                    ),
                ),
            )
        }
        composeTestRule
            .onNodeWithTag(testTag = "CopyPasswordButton")
            .performScrollTo()
            .performClick()

        verify {
            viewModel.trySendAction(
                AddEditSendAction.PasswordCopyClick(password = "somePass"),
            )
        }
    }

    @Test
    fun `on copyPassword click should not send PasswordCopyClick when passwordInput is empty`() {
        mutableStateFlow.update {
            it.copy(
                viewState = DEFAULT_VIEW_STATE.copy(
                    common = DEFAULT_COMMON_STATE.copy(
                        hasPassword = false,
                        sendAuth = SendAuth.Password,
                        passwordInput = "",
                    ),
                ),
            )
        }
        composeTestRule
            .onNodeWithTag(testTag = "CopyPasswordButton")
            .performScrollTo()
            .performClick()
        verify(exactly = 0) {
            viewModel.trySendAction(any())
        }
    }

    @Suppress("MaxLineLength")
    @Test
    fun `on generatePassword click should send OpenPasswordGeneratorClick when passwordInput is empty`() {
        mutableStateFlow.update {
            it.copy(
                viewState = DEFAULT_VIEW_STATE.copy(
                    common = DEFAULT_COMMON_STATE.copy(
                        hasPassword = false,
                        sendAuth = SendAuth.Password,
                    ),
                ),
            )
        }
        composeTestRule
            .onNodeWithTag(testTag = "RegeneratePasswordButton")
            .performScrollTo()
            .performClick()
        verify {
            viewModel.trySendAction(
                AddEditSendAction.OpenPasswordGeneratorClick,
            )
        }
    }

    @Suppress("MaxLineLength")
    @Test
    fun `on generatePassword click should show Password Overwrite dialog when passwordInput is not empty`() {
        mutableStateFlow.update {
            it.copy(
                viewState = DEFAULT_VIEW_STATE.copy(
                    common = DEFAULT_COMMON_STATE.copy(
                        hasPassword = false,
                        sendAuth = SendAuth.Password,
                        passwordInput = "somePass",
                    ),
                ),
            )
        }
        composeTestRule
            .onNodeWithTag(testTag = "RegeneratePasswordButton")
            .performScrollTo()
            .performClick()

        composeTestRule
            .onNodeWithText("Are you sure you want to overwrite the current password?")
            .assertIsDisplayed()
    }

    @Test
    fun `password field should be disabled when the send already has a password`() {
        mutableStateFlow.update {
            it.copy(
                viewState = DEFAULT_VIEW_STATE.copy(
                    common = DEFAULT_COMMON_STATE.copy(
                        hasPassword = true,
                        sendAuth = SendAuth.Password,
                    ),
                ),
            )
        }

        composeTestRule
            .onNodeWithTag(testTag = "SendPasswordEntry")
            .performScrollTo()
            .assertTextEquals("Password", "••••••••")
            .assertIsNotEnabled()
            .assert(!hasSetTextAction())
    }

    @Test
    fun `password field should be editable when the send has no password`() {
        mutableStateFlow.update {
            it.copy(
                viewState = DEFAULT_VIEW_STATE.copy(
                    common = DEFAULT_COMMON_STATE.copy(
                        hasPassword = false,
                        sendAuth = SendAuth.Password,
                    ),
                ),
            )
        }

        composeTestRule
            .onNodeWithTag(testTag = "SendPasswordEntry")
            .performScrollTo()
            .assert(hasSetTextAction())
    }

    @Test
    fun `password action buttons should be hidden when the send already has a password`() {
        mutableStateFlow.update {
            it.copy(
                viewState = DEFAULT_VIEW_STATE.copy(
                    common = DEFAULT_COMMON_STATE.copy(
                        hasPassword = true,
                        sendAuth = SendAuth.Password,
                    ),
                ),
            )
        }

        composeTestRule
            .onNodeWithTag(testTag = "RegeneratePasswordButton")
            .assertDoesNotExist()
        composeTestRule
            .onNodeWithTag(testTag = "CopyPasswordButton")
            .assertDoesNotExist()
        composeTestRule
            .onNodeWithContentDescription("Show")
            .assertDoesNotExist()
    }

    @Test
    fun `password action buttons should be displayed when the send has no password`() {
        mutableStateFlow.update {
            it.copy(
                viewState = DEFAULT_VIEW_STATE.copy(
                    common = DEFAULT_COMMON_STATE.copy(
                        hasPassword = false,
                        sendAuth = SendAuth.Password,
                    ),
                ),
            )
        }

        composeTestRule
            .onNodeWithTag(testTag = "RegeneratePasswordButton")
            .performScrollTo()
            .assertIsDisplayed()
        composeTestRule
            .onNodeWithTag(testTag = "CopyPasswordButton")
            .performScrollTo()
            .assertIsDisplayed()
        composeTestRule
            .onNodeWithContentDescription("Show")
            .performScrollTo()
            .assertIsDisplayed()
    }

    @Test
    fun `on overflow button click should display overflow menu`() {
        mutableStateFlow.value = DEFAULT_STATE.copy(
            addEditSendType = AddEditSendType.EditItem(sendItemId = "sendId"),
        )

        composeTestRule
            .onNodeWithContentDescription("More options")
            .performClick()

        composeTestRule
            .onNodeWithText("Remove password")
            .assert(hasAnyAncestor(isPopup()))
            .assertIsDisplayed()
        composeTestRule
            .onNodeWithText("Copy link")
            .assert(hasAnyAncestor(isPopup()))
            .assertIsDisplayed()
        composeTestRule
            .onNodeWithText("Share link")
            .assert(hasAnyAncestor(isPopup()))
            .assertIsDisplayed()
    }

    @Test
    fun `on overflow button should not be present when policy disables send`() {
        mutableStateFlow.value = DEFAULT_STATE.copy(
            addEditSendType = AddEditSendType.EditItem(sendItemId = "sendId"),
            policyDisablesSend = true,
        )

        composeTestRule
            .onNodeWithContentDescription("More")
            .assertDoesNotExist()
    }

    @Test
    fun `overflow remove password button should be hidden when hasPassword is false`() {
        mutableStateFlow.value = DEFAULT_STATE.copy(
            addEditSendType = AddEditSendType.EditItem(sendItemId = "sendId"),
            viewState = DEFAULT_VIEW_STATE.copy(
                common = DEFAULT_COMMON_STATE.copy(hasPassword = false),
            ),
        )

        composeTestRule
            .onNodeWithContentDescription("More options")
            .performClick()

        composeTestRule
            .onNodeWithText("Remove password")
            .assertDoesNotExist()
    }

    @Test
    fun `overflow remove password button should be hidden when policy restricts who can access`() {
        mutableStateFlow.value = DEFAULT_STATE.copy(
            addEditSendType = AddEditSendType.EditItem(sendItemId = "sendId"),
            isSendControlsEnabled = true,
            whoCanAccess = SendAccessTypeJson.PASSWORD_PROTECTED,
        )

        composeTestRule
            .onNodeWithContentDescription("More options")
            .performClick()

        composeTestRule
            .onNodeWithText("Remove password")
            .assertDoesNotExist()
    }

    @Test
    fun `on overflow remove password button click should send RemovePasswordClick`() {
        mutableStateFlow.value = DEFAULT_STATE.copy(
            addEditSendType = AddEditSendType.EditItem(sendItemId = "sendId"),
        )

        composeTestRule
            .onNodeWithContentDescription("More options")
            .performClick()

        composeTestRule
            .onNodeWithText("Remove password")
            .performClick()

        verify(exactly = 1) {
            viewModel.trySendAction(AddEditSendAction.RemovePasswordClick)
        }
    }

    @Test
    fun `on overflow remove Share link button click should send ShareLinkClick`() {
        mutableStateFlow.value = DEFAULT_STATE.copy(
            addEditSendType = AddEditSendType.EditItem(sendItemId = "sendId"),
        )

        composeTestRule
            .onNodeWithContentDescription("More options")
            .performClick()

        composeTestRule
            .onNodeWithText("Share link")
            .performClick()

        verify(exactly = 1) {
            viewModel.trySendAction(AddEditSendAction.ShareLinkClick)
        }
    }

    @Test
    fun `on overflow remove Copy link button click should send CopyLinkClick`() {
        mutableStateFlow.value = DEFAULT_STATE.copy(
            addEditSendType = AddEditSendType.EditItem(sendItemId = "sendId"),
        )

        composeTestRule
            .onNodeWithContentDescription("More options")
            .performClick()

        composeTestRule
            .onNodeWithText("Copy link")
            .performClick()

        verify(exactly = 1) {
            viewModel.trySendAction(AddEditSendAction.CopyLinkClick)
        }
    }

    @Test
    fun `on Delete button click should Display delete confirmation dialog`() {
        mutableStateFlow.value = DEFAULT_STATE.copy(
            addEditSendType = AddEditSendType.EditItem(sendItemId = "sendId"),
        )

        composeTestRule
            .onNodeWithText(text = "Delete Send")
            .performScrollTo()
            .performClick()

        composeTestRule
            .onNodeWithText(text = "Are you sure you want to delete this Send?")
            .assert(hasAnyAncestor(isDialog()))
            .assertIsDisplayed()
    }

    @Test
    fun `on delete confirmation dialog yes click should send DeleteClick`() {
        mutableStateFlow.value = DEFAULT_STATE.copy(
            addEditSendType = AddEditSendType.EditItem(sendItemId = "sendId"),
        )

        composeTestRule
            .onNodeWithText(text = "Delete Send")
            .performScrollTo()
            .performClick()

        composeTestRule
            .onNodeWithText(text = "Yes")
            .assert(hasAnyAncestor(isDialog()))
            .performClick()

        verify(exactly = 1) {
            viewModel.trySendAction(AddEditSendAction.DeleteClick)
        }
    }

    @Test
    fun `policy warning should update according to state`() {
        val policyText = "Due to an enterprise policy, you are only " +
            "able to delete an existing Send."
        composeTestRule
            .onNodeWithText(policyText)
            .assertDoesNotExist()

        mutableStateFlow.update {
            it.copy(
                policyDisablesSend = true,
            )
        }

        composeTestRule
            .onNodeWithText(policyText)
            .assertIsDisplayed()
    }

    @Suppress("MaxLineLength")
    @Test
    fun `deletion date chooser should not open its options when enforced by policy`() {
        mutableStateFlow.update {
            it.copy(isSendControlsEnabled = true, deletionHours = 168)
        }

        composeTestRule
            .onNodeWithText(text = "Deletion date")
            .performScrollTo()
            .performClick()

        composeTestRule
            .onNodeWithText(text = "1 hour")
            .assertDoesNotExist()
        composeTestRule
            .onNodeWithText(text = "This date is enforced by your organization")
            .performScrollTo()
            .assertIsDisplayed()
    }

    @Suppress("MaxLineLength")
    @Test
    fun `deletion date chooser should display the enforced option when the policy maps to one`() {
        mutableStateFlow.update {
            it.copy(isSendControlsEnabled = true, deletionHours = 24)
        }

        composeTestRule
            .onNodeWithText(text = "1 day")
            .performScrollTo()
            .assertIsDisplayed()
    }

    @Suppress("MaxLineLength")
    @Test
    fun `custom deletion date chooser should not open its options when enforced by policy`() {
        mutableStateFlow.update {
            it.copy(
                addEditSendType = AddEditSendType.EditItem(sendItemId = "sendId"),
                isSendControlsEnabled = true,
                deletionHours = 168,
            )
        }

        composeTestRule
            .onNodeWithText(text = "Deletion date")
            .performScrollTo()
            .performClick()

        composeTestRule
            .onNodeWithText(text = "1 hour")
            .assertDoesNotExist()
        composeTestRule
            .onNodeWithText(text = "This date is enforced by your organization")
            .performScrollTo()
            .assertIsDisplayed()
    }

    @Suppress("MaxLineLength")
    @Test
    fun `deletion date chooser should open its options when send controls is disabled`() {
        mutableStateFlow.update {
            it.copy(isSendControlsEnabled = false, deletionHours = 168)
        }

        composeTestRule
            .onNodeWithText(text = "This date is enforced by your organization")
            .assertDoesNotExist()
        composeTestRule
            .onNodeWithText(
                text = "The Send will be permanently deleted on the specified date and time.",
            )
            .performScrollTo()
            .assertIsDisplayed()

        composeTestRule
            .onNodeWithText(text = "Deletion date")
            .performScrollTo()
            .performClick()

        composeTestRule
            .onNodeWithText(text = "1 hour")
            .assertIsDisplayed()
    }

    @Suppress("MaxLineLength")
    @Test
    fun `custom deletion date chooser should open its options when send controls is disabled`() {
        mutableStateFlow.update {
            it.copy(
                addEditSendType = AddEditSendType.EditItem(sendItemId = "sendId"),
                isSendControlsEnabled = false,
                deletionHours = 168,
            )
        }

        composeTestRule
            .onNodeWithText(text = "This date is enforced by your organization")
            .assertDoesNotExist()

        composeTestRule
            .onNodeWithText(text = "Deletion date")
            .performScrollTo()
            .performClick()

        composeTestRule
            .onNodeWithText(text = "1 hour")
            .assertIsDisplayed()
    }

    @Test
    fun `on name input change should send NameChange`() {
        composeTestRule
            .onNodeWithText("Send name (required)")
            .performTextInput("input")
        verify { viewModel.trySendAction(AddEditSendAction.NameChange("input")) }
    }

    @Test
    fun `name input should change according to the state`() {
        composeTestRule
            .onNodeWithText("Send name (required)")
            .assertTextEquals("Send name (required)", "")

        mutableStateFlow.update {
            it.copy(
                viewState = DEFAULT_VIEW_STATE.copy(
                    common = DEFAULT_COMMON_STATE.copy(name = "input"),
                ),
            )
        }
        composeTestRule
            .onNodeWithText("Send name (required)")
            .assertTextEquals("Send name (required)", "input")
    }

    @Test
    fun `Choose file button click with permission should send ChooseFileClick`() {
        permissionsManager.checkPermissionResult = true
        mutableStateFlow.value = DEFAULT_STATE.copy(
            viewState = DEFAULT_VIEW_STATE.copy(
                selectedType = AddEditSendState.ViewState.Content.SendType.File(
                    name = null,
                    displaySize = null,
                    sizeBytes = null,
                    uri = null,
                ),
            ),
        )
        composeTestRule
            .onNodeWithText("Choose file")
            .performScrollTo()
            .performClick()
        verify {
            viewModel.trySendAction(
                AddEditSendAction.ChooseFileClick(isCameraPermissionGranted = true),
            )
        }
    }

    @Suppress("MaxLineLength")
    @Test
    fun `Choose file button click without permission should request permission and send ChooseFileClick`() {
        permissionsManager.checkPermissionResult = false
        permissionsManager.getPermissionsResult = false
        mutableStateFlow.value = DEFAULT_STATE.copy(
            viewState = DEFAULT_VIEW_STATE.copy(
                selectedType = AddEditSendState.ViewState.Content.SendType.File(
                    name = null,
                    displaySize = null,
                    sizeBytes = null,
                    uri = null,
                ),
            ),
        )
        composeTestRule
            .onNodeWithText("Choose file")
            .performScrollTo()
            .performClick()
        verify {
            viewModel.trySendAction(
                AddEditSendAction.ChooseFileClick(isCameraPermissionGranted = false),
            )
        }
    }

    @Test
    fun `text input change should send TextChange`() {
        composeTestRule
            .onAllNodesWithText(TEXT_TO_SHARE_LABEL)
            .filterToOne(isEditableText)
            .performScrollTo()
            .performTextInput("input")
        verify(exactly = 1) {
            viewModel.trySendAction(AddEditSendAction.TextChange("input"))
        }
    }

    @Test
    fun `text input should change according to the state`() {
        composeTestRule
            .onAllNodesWithText(TEXT_TO_SHARE_LABEL)
            .filterToOne(hasSetTextAction())
            .assertTextEquals(TEXT_TO_SHARE_LABEL, "")

        mutableStateFlow.update {
            it.copy(
                viewState = DEFAULT_VIEW_STATE.copy(
                    selectedType = AddEditSendState.ViewState.Content.SendType.Text(
                        input = "input",
                        isHideByDefaultChecked = false,
                    ),
                ),
            )
        }
        composeTestRule
            .onAllNodesWithText(TEXT_TO_SHARE_LABEL)
            .filterToOne(hasSetTextAction())
            .assertTextEquals(TEXT_TO_SHARE_LABEL, "input")
    }

    @Test
    fun `hide by default toggle should send HideByDefaultToggle`() {
        composeTestRule
            .onNodeWithText(text = "When accessing the Send", substring = true)
            .performClick()
        viewModel.trySendAction(AddEditSendAction.HideByDefaultToggle(true))
    }

    @Test
    fun `hide text toggle should change according to the state`() {
        composeTestRule
            .onNodeWithText("When accessing the Send,", substring = true)
            .assertIsOff()

        mutableStateFlow.update {
            it.copy(
                viewState = DEFAULT_VIEW_STATE.copy(
                    selectedType = AddEditSendState.ViewState.Content.SendType.Text(
                        input = "",
                        isHideByDefaultChecked = true,
                    ),
                ),
            )
        }
        composeTestRule
            .onNodeWithText("When accessing the Send,", substring = true)
            .assertIsOn()
    }

    @Test
    fun `options sections should start hidden and show after options clicked`() {
        composeTestRule
            .onNodeWithContentDescription("Expiration date", substring = true)
            .assertDoesNotExist()
        composeTestRule
            .onNodeWithText("Maximum access count")
            .assertDoesNotExist()
        composeTestRule
            .onNodeWithText("New password")
            .assertDoesNotExist()
        composeTestRule
            .onNodeWithText("Private notes")
            .assertDoesNotExist()
        composeTestRule
            .onNodeWithText("Hide my email address from recipients")
            .assertDoesNotExist()
        composeTestRule
            .onNodeWithText("Additional options")
            .performScrollTo()
            .performClick()
        composeTestRule
            .onNodeWithText("Maximum access count")
            .assertExists()
        composeTestRule
            .onNodeWithText("Private notes")
            .assertExists()
        composeTestRule
            .onNodeWithText("Hide my email address from recipients")
            .assertExists()
    }

    @Test
    fun `max access count decrement should be disabled when max access count is null`() = runTest {
        // Expand options section:
        composeTestRule
            .onNodeWithText("Additional options")
            .performScrollTo()
            .performClick()

        composeTestRule
            .onNodeWithContentDescription("Decrease Maximum access count")
            .performScrollTo()
            .performClick()
    }

    @Test
    fun `max access count decrement should send MaxAccessCountChange`() = runTest {
        mutableStateFlow.update {
            it.copy(
                viewState = DEFAULT_VIEW_STATE.copy(
                    common = DEFAULT_COMMON_STATE.copy(maxAccessCount = 3),
                ),
            )
        }
        // Expand options section:
        composeTestRule
            .onNodeWithText("Additional options")
            .performScrollTo()
            .performClick()

        composeTestRule
            .onNodeWithContentDescription("Decrease Maximum access count")
            .performScrollTo()
            .performClick()
        verify { viewModel.trySendAction(AddEditSendAction.MaxAccessCountChange(2)) }
    }

    @Test
    fun `on max access count increment should send MaxAccessCountChange`() = runTest {
        // Expand options section:
        composeTestRule
            .onNodeWithText("Additional options")
            .performScrollTo()
            .performClick()

        composeTestRule
            .onNodeWithContentDescription("Increase Maximum access count")
            .performScrollTo()
            .performClick()
        verify { viewModel.trySendAction(AddEditSendAction.MaxAccessCountChange(1)) }
    }

    @Test
    fun `password input should change according to the state`() {
        val commonState = DEFAULT_COMMON_STATE.copy(
            hasPassword = false,
            sendAuth = SendAuth.Password,
            passwordInput = "",
        )
        mutableStateFlow.update {
            it.copy(viewState = DEFAULT_VIEW_STATE.copy(common = commonState))
        }
        composeTestRule
            .onNodeWithText("Password")
            .assertTextEquals("Password", "")

        mutableStateFlow.update {
            it.copy(
                viewState = DEFAULT_VIEW_STATE.copy(
                    common = commonState.copy(passwordInput = "input"),
                ),
            )
        }
        composeTestRule
            .onNodeWithText("Password")
            .assertTextEquals("Password", "•••••")
    }

    @Test
    fun `on notes input change should send NoteChange`() = runTest {
        // Expand options section:
        composeTestRule
            .onNodeWithText("Additional options")
            .performScrollTo()
            .performClick()

        composeTestRule
            .onNodeWithText("Private notes")
            .performTextInput("input")
        verify { viewModel.trySendAction(AddEditSendAction.NoteChange("input")) }
    }

    @Test
    fun `note input should change according to the state`() {
        // Expand options section:
        composeTestRule
            .onNodeWithText("Additional options")
            .performScrollTo()
            .performClick()
        composeTestRule
            .onNodeWithText("Private notes")
            .assertTextEquals("Private notes", "")

        mutableStateFlow.update {
            it.copy(
                viewState = DEFAULT_VIEW_STATE.copy(
                    common = DEFAULT_COMMON_STATE.copy(noteInput = "input"),
                ),
            )
        }
        composeTestRule
            .onNodeWithText("Private notes")
            .assertTextEquals("Private notes", "input")
    }

    @Test
    fun `on hide email toggle should send HideMyEmailToggle`() = runTest {
        // Expand options section:
        composeTestRule
            .onNodeWithText("Additional options")
            .performScrollTo()
            .performClick()

        composeTestRule
            .onNodeWithText("Hide my email address", substring = true)
            .performScrollTo()
            .performClick()
        verify { viewModel.trySendAction(AddEditSendAction.HideMyEmailToggle(true)) }
    }

    @Test
    fun `hide email toggle should change according to the state`() {
        // Expand options section:
        composeTestRule
            .onNodeWithText("Additional options")
            .performScrollTo()
            .performClick()
        composeTestRule
            .onNodeWithText("Hide my email", substring = true)
            .assertIsOff()

        mutableStateFlow.update {
            it.copy(
                viewState = DEFAULT_VIEW_STATE.copy(
                    common = DEFAULT_COMMON_STATE.copy(isHideEmailChecked = true),
                ),
            )
        }
        composeTestRule
            .onNodeWithText("Hide my email", substring = true)
            .assertIsOn()
    }

    @Suppress("MaxLineLength")
    @Test
    fun `hide email toggle should be disabled when restricted and send controls is disabled`() =
        runTest {
            // Expand options section:
            composeTestRule
                .onNodeWithText("Additional options")
                .performScrollTo()
                .performClick()

            mutableStateFlow.update {
                it.copy(
                    viewState = DEFAULT_VIEW_STATE.copy(
                        common = DEFAULT_COMMON_STATE.copy(
                            isHideEmailAddressEnabled = false,
                        ),
                    ),
                    isSendControlsEnabled = false,
                )
            }

            // Legacy behavior: the toggle remains visible but is not interactive.
            composeTestRule
                .onNodeWithText("Hide my email address", substring = true)
                .performScrollTo()
                .assertIsDisplayed()
                .assertIsNotEnabled()

            mutableStateFlow.update {
                it.copy(
                    viewState = DEFAULT_VIEW_STATE.copy(
                        common = DEFAULT_COMMON_STATE.copy(
                            isHideEmailAddressEnabled = true,
                        ),
                    ),
                )
            }

            composeTestRule
                .onNodeWithText("Hide my email address", substring = true)
                .performScrollTo()
                .assertIsDisplayed()
                .assertIsEnabled()
        }

    @Suppress("MaxLineLength")
    @Test
    fun `hide email toggle should be hidden when restricted and send controls is enabled`() =
        runTest {
            // Expand options section:
            composeTestRule
                .onNodeWithText("Additional options")
                .performScrollTo()
                .performClick()

            mutableStateFlow.update {
                it.copy(
                    viewState = DEFAULT_VIEW_STATE.copy(
                        common = DEFAULT_COMMON_STATE.copy(
                            isHideEmailAddressEnabled = false,
                        ),
                    ),
                    isSendControlsEnabled = true,
                )
            }

            // The toggle is hidden entirely rather than simply disabled.
            composeTestRule
                .onNodeWithText("Hide my email address", substring = true)
                .assertDoesNotExist()

            mutableStateFlow.update {
                it.copy(
                    viewState = DEFAULT_VIEW_STATE.copy(
                        common = DEFAULT_COMMON_STATE.copy(
                            isHideEmailAddressEnabled = true,
                        ),
                    ),
                )
            }

            composeTestRule
                .onNodeWithText("Hide my email address", substring = true)
                .performScrollTo()
                .assertIsDisplayed()
                .assertIsEnabled()
        }

    @Test
    fun `progressbar should be displayed according to state`() {
        mutableStateFlow.update {
            it.copy(viewState = AddEditSendState.ViewState.Loading)
        }
        composeTestRule.onNode(isProgressBar).assertIsDisplayed()

        mutableStateFlow.update {
            it.copy(viewState = AddEditSendState.ViewState.Error("Fail".asText()))
        }
        composeTestRule.onNode(isProgressBar).assertDoesNotExist()

        mutableStateFlow.update {
            it.copy(viewState = DEFAULT_VIEW_STATE)
        }
        composeTestRule.onNode(isProgressBar).assertDoesNotExist()
    }

    @Test
    fun `error should be displayed according to state`() {
        val errorMessage = "Fail"
        mutableStateFlow.update {
            it.copy(viewState = AddEditSendState.ViewState.Error(errorMessage.asText()))
        }
        composeTestRule.onNodeWithText(errorMessage).assertIsDisplayed()

        mutableStateFlow.update {
            it.copy(viewState = AddEditSendState.ViewState.Loading)
        }
        composeTestRule.onNodeWithText(errorMessage).assertDoesNotExist()
    }

    @Test
    fun `error dialog should be displayed according to state`() {
        val errorTitle = "Fail Title"
        val errorMessage = "Fail Message"
        composeTestRule.onNode(isDialog()).assertDoesNotExist()
        composeTestRule.onNodeWithText(errorMessage).assertDoesNotExist()

        mutableStateFlow.update {
            it.copy(
                dialogState = AddEditSendState.DialogState.Error(
                    title = errorTitle.asText(),
                    message = errorMessage.asText(),
                ),
            )
        }

        composeTestRule
            .onNodeWithText(errorMessage)
            .assertIsDisplayed()
            .assert(hasAnyAncestor(isDialog()))
    }

    @Test
    fun `error dialog Ok click should send DismissDialogClick`() {
        mutableStateFlow.update {
            it.copy(
                dialogState = AddEditSendState.DialogState.Error(
                    title = "Fail Title".asText(),
                    message = "Fail Message".asText(),
                ),
            )
        }
        composeTestRule
            .onNodeWithText(text = "Okay")
            .performClick()
        verify { viewModel.trySendAction(AddEditSendAction.DismissDialogClick) }
    }

    @Test
    fun `loading dialog should be displayed according to state`() {
        val loadingMessage = "syncing"
        composeTestRule.assertNoDialogExists()
        composeTestRule.onNodeWithText(loadingMessage).assertDoesNotExist()

        mutableStateFlow.update {
            it.copy(dialogState = AddEditSendState.DialogState.Loading(loadingMessage.asText()))
        }

        composeTestRule
            .onNodeWithText(loadingMessage)
            .assertIsDisplayed()
            .assert(hasAnyAncestor(isDialog()))
    }

    @Test
    fun `EmailAuthRequiresPremium dialog should be displayed according to state`() {
        composeTestRule.assertNoDialogExists()

        mutableStateFlow.update {
            it.copy(
                dialogState = AddEditSendState.DialogState.PremiumRequired(
                    message = BitwardenString
                        .sharing_with_specific_people_is_a_premium_feature
                        .asText(),
                    isInAppUpgradeAvailable = true,
                ),
            )
        }

        composeTestRule
            .onNodeWithText("Premium subscription required")
            .assertIsDisplayed()
            .assert(hasAnyAncestor(isDialog()))
        composeTestRule
            .onNodeWithText(
                "Sharing with specific people is a Premium feature. " +
                    "Your current plan does not include access to this feature.",
            )
            .assertIsDisplayed()
            .assert(hasAnyAncestor(isDialog()))
    }

    @Test
    fun `EmailAuthRequiresPremium dialog Cancel click should send DismissDialogClick`() {
        mutableStateFlow.update {
            it.copy(
                dialogState = AddEditSendState.DialogState.PremiumRequired(
                    message = BitwardenString
                        .sharing_with_specific_people_is_a_premium_feature
                        .asText(),
                    isInAppUpgradeAvailable = true,
                ),
            )
        }

        composeTestRule
            .onNodeWithText("Cancel")
            .performClick()

        verify { viewModel.trySendAction(AddEditSendAction.DismissDialogClick) }
    }

    @Test
    fun `EmailAuthRequiresPremium dialog Upgrade click should send UpgradeToPremiumClick`() {
        mutableStateFlow.update {
            it.copy(
                dialogState = AddEditSendState.DialogState.PremiumRequired(
                    message = BitwardenString
                        .sharing_with_specific_people_is_a_premium_feature
                        .asText(),
                    isInAppUpgradeAvailable = true,
                ),
            )
        }

        composeTestRule
            .onNodeWithText("Explore Premium")
            .performClick()

        verify { viewModel.trySendAction(AddEditSendAction.UpgradeToPremiumClick) }
    }

    @Test
    fun `on NavigateToPremium event should call launchUri on IntentManager`() = runTest {
        val uri = "https://vault.bitwarden.com/#/settings/subscription/premium"
        mutableEventFlow.tryEmit(AddEditSendEvent.NavigateToPremium(uri))

        verify { intentManager.launchUri(any()) }
    }

    @Test
    fun `policy send options text should be displayed based on state`() {
        val text = "One or more organization policies are affecting your Send options."

        mutableStateFlow.update {
            it.copy(
                viewState = DEFAULT_VIEW_STATE,
                policyDisablesSend = true,
            )
        }

        composeTestRule
            .onNodeWithText(text)
            .assertDoesNotExist()

        mutableStateFlow.update {
            it.copy(
                viewState = DEFAULT_VIEW_STATE.copy(
                    common = DEFAULT_COMMON_STATE.copy(
                        isHideEmailAddressEnabled = false,
                    ),
                ),
                policyDisablesSend = false,
            )
        }

        composeTestRule
            .onNodeWithText(text)
            .assertIsDisplayed()

        // The notice is not relevant once send controls removes the affected options entirely.
        mutableStateFlow.update { it.copy(isSendControlsEnabled = true) }

        composeTestRule
            .onNodeWithText(text)
            .assertDoesNotExist()
    }

    //region Authentication UI Tests

    @Test
    fun `selecting EMAIL auth type should display email fields`() {
        mutableStateFlow.update {
            it.copy(
                viewState = DEFAULT_VIEW_STATE.copy(
                    common = DEFAULT_COMMON_STATE.copy(
                        sendAuth = SendAuth.None,
                    ),
                ),
            )
        }

        // Click to expand dropdown
        composeTestRule
            .onNodeWithTag("SendAuthTypeChooser")
            .performScrollTo()
            .performClick()

        // Select "Specific people"
        composeTestRule
            .onNodeWithText("Specific people")
            .performClick()

        verify {
            viewModel.trySendAction(
                match {
                    it is AddEditSendAction.AuthTypeSelect &&
                        it.sendAuth is SendAuth.Email
                },
            )
        }
    }

    @Test
    fun `selecting PASSWORD auth type should display password field`() {
        mutableStateFlow.update {
            it.copy(
                viewState = DEFAULT_VIEW_STATE.copy(
                    common = DEFAULT_COMMON_STATE.copy(
                        hasPassword = false,
                        sendAuth = SendAuth.None,
                    ),
                ),
            )
        }

        // Click to expand dropdown
        composeTestRule
            .onNodeWithTag("SendAuthTypeChooser")
            .performScrollTo()
            .performClick()

        // Select "Anyone with a password set by you"
        composeTestRule
            .onNodeWithText("Anyone with a password set by you")
            .performClick()

        verify {
            viewModel.trySendAction(
                AddEditSendAction.AuthTypeSelect(
                    SendAuth.Password,
                ),
            )
        }
    }

    @Test
    fun `typing in auth password field should send AuthPasswordChange action`() {
        mutableStateFlow.update {
            it.copy(
                viewState = DEFAULT_VIEW_STATE.copy(
                    common = DEFAULT_COMMON_STATE.copy(
                        hasPassword = false,
                        passwordInput = "",
                        sendAuth = SendAuth.None,
                    ),
                ),
            )
        }

        // Switch to PASSWORD auth type first
        composeTestRule
            .onNodeWithTag("SendAuthTypeChooser")
            .performScrollTo()
            .performClick()
        composeTestRule
            .onNodeWithText("Anyone with a password set by you")
            .performClick()

        // Update state to show password field with authType set to PASSWORD
        mutableStateFlow.update {
            it.copy(
                viewState = DEFAULT_VIEW_STATE.copy(
                    common = DEFAULT_COMMON_STATE.copy(
                        hasPassword = false,
                        passwordInput = "",
                        sendAuth = SendAuth.Password,
                    ),
                ),
            )
        }

        composeTestRule
            .onNodeWithText("Password")
            .performTextInput("testpassword")

        verify {
            viewModel.trySendAction(AddEditSendAction.AuthPasswordChange("testpassword"))
        }
    }

    @Test
    fun `typing in email field should send AuthEmailChange action`() {
        mutableStateFlow.update {
            it.copy(
                viewState = DEFAULT_VIEW_STATE.copy(
                    common = DEFAULT_COMMON_STATE.copy(
                        sendAuth = SendAuth.None,
                    ),
                ),
            )
        }

        // Switch to EMAIL auth type first
        composeTestRule
            .onNodeWithTag("SendAuthTypeChooser")
            .performScrollTo()
            .performClick()
        composeTestRule
            .onNodeWithText("Specific people")
            .performClick()

        // Update state to show email field with authType set to EMAIL
        val testEmail = AuthEmail(id = "test-id", value = "")
        mutableStateFlow.update {
            it.copy(
                viewState = DEFAULT_VIEW_STATE.copy(
                    common = DEFAULT_COMMON_STATE.copy(
                        sendAuth = SendAuth.Email(emails = persistentListOf(testEmail)),
                    ),
                ),
            )
        }

        composeTestRule
            .onNodeWithTag("SendRecipientEmailEntry")
            .performTextInput("test@example.com")

        verify {
            viewModel.trySendAction(
                AddEditSendAction.AuthEmailChange(
                    AuthEmail(
                        value = "test@example.com",
                        id = "test-id",
                    ),
                ),
            )
        }
    }

    @Test
    fun `clicking add email button should send AuthEmailAdd action`() {
        mutableStateFlow.update {
            it.copy(
                viewState = DEFAULT_VIEW_STATE.copy(
                    common = DEFAULT_COMMON_STATE.copy(
                        hasPassword = false,
                        sendAuth = SendAuth.Email(
                            emails = persistentListOf(
                                AuthEmail(
                                    id = "id1",
                                    value = "test@example.com",
                                ),
                            ),
                        ),
                    ),
                ),
            )
        }

        composeTestRule
            .onNodeWithText("Add email")
            .performScrollTo()
            .performClick()

        verify {
            viewModel.trySendAction(AddEditSendAction.AuthEmailAdd)
        }
    }

    @Test
    fun `clicking delete email button should send AuthEmailRemove action`() {
        val email1 = AuthEmail(id = "id1", value = "test1@example.com")
        val email2 = AuthEmail(id = "id2", value = "test2@example.com")
        mutableStateFlow.update {
            it.copy(
                viewState = DEFAULT_VIEW_STATE.copy(
                    common = DEFAULT_COMMON_STATE.copy(
                        hasPassword = false,
                        sendAuth = SendAuth.Email(emails = persistentListOf(email1, email2)),
                    ),
                ),
            )
        }

        // Switch to EMAIL auth type
        composeTestRule
            .onNodeWithTag("SendAuthTypeChooser")
            .performScrollTo()
            .performClick()
        composeTestRule
            .onNodeWithText("Specific people")
            .performClick()

        // Update state to show email fields with authType set to EMAIL
        mutableStateFlow.update {
            it.copy(
                viewState = DEFAULT_VIEW_STATE.copy(
                    common = DEFAULT_COMMON_STATE.copy(
                        sendAuth = SendAuth.Email(
                            emails = persistentListOf(email1, email2),
                        ),
                    ),
                ),
            )
        }

        composeTestRule
            .onAllNodesWithContentDescription("Delete")[0]
            .performScrollTo()
            .performClick()

        verify {
            viewModel.trySendAction(
                AddEditSendAction.AuthEmailRemove(
                    AuthEmail(
                        value = "test1@example.com",
                        id = "id1",
                    ),
                ),
            )
        }
    }

    @Test
    fun `auth type chooser should label Specific people as included in the trial during a trial`() {
        mutableStateFlow.update {
            it.copy(
                isPremium = true,
                isPremiumTrialActive = true,
                viewState = DEFAULT_VIEW_STATE.copy(
                    common = DEFAULT_COMMON_STATE.copy(sendAuth = SendAuth.None),
                ),
            )
        }

        composeTestRule
            .onNodeWithTag("SendAuthTypeChooser")
            .performScrollTo()
            .performClick()

        composeTestRule
            .onNodeWithText("Specific people")
            .assert(hasText("Included in your trial"))
        composeTestRule
            .onAllNodesWithText("Included in your trial")
            .assertCountEquals(1)
    }

    @Test
    fun `auth type chooser should not label Specific people when there is no trial`() {
        mutableStateFlow.update {
            it.copy(
                isPremium = true,
                isPremiumTrialActive = false,
                viewState = DEFAULT_VIEW_STATE.copy(
                    common = DEFAULT_COMMON_STATE.copy(sendAuth = SendAuth.None),
                ),
            )
        }

        composeTestRule
            .onNodeWithTag("SendAuthTypeChooser")
            .performScrollTo()
            .performClick()

        composeTestRule
            .onAllNodesWithText("Included in your trial")
            .assertCountEquals(0)
    }

    @Test
    fun `auth type chooser should show EMAIL option for Premium users`() {
        mutableStateFlow.update {
            it.copy(
                isPremium = true,
                viewState = DEFAULT_VIEW_STATE.copy(
                    common = DEFAULT_COMMON_STATE.copy(
                        sendAuth = SendAuth.None,
                    ),
                ),
            )
        }

        // Click to expand dropdown
        composeTestRule
            .onNodeWithTag("SendAuthTypeChooser")
            .performScrollTo()
            .performClick()

        // "Specific people" should be visible
        composeTestRule
            .onNodeWithText("Specific people")
            .assertIsDisplayed()
    }

    @Test
    fun `email fields should display provided emails from state`() {
        val email1 = AuthEmail(id = "id1", value = "user1@example.com")
        val email2 = AuthEmail(id = "id2", value = "user2@example.com")
        mutableStateFlow.update {
            it.copy(
                viewState = DEFAULT_VIEW_STATE.copy(
                    common = DEFAULT_COMMON_STATE.copy(
                        sendAuth = SendAuth.Email(emails = persistentListOf(email1, email2)),
                    ),
                ),
            )
        }

        // Switch to EMAIL auth type
        composeTestRule
            .onNodeWithTag("SendAuthTypeChooser")
            .performScrollTo()
            .performClick()

        composeTestRule
            .onNodeWithText("Specific people")
            .performClick()

        // Update state to show emails with authType set to EMAIL
        mutableStateFlow.update {
            it.copy(
                viewState = DEFAULT_VIEW_STATE.copy(
                    common = DEFAULT_COMMON_STATE.copy(
                        sendAuth = SendAuth.Email(emails = persistentListOf(email1, email2)),
                    ),
                ),
            )
        }

        // Verify both email fields are present
        composeTestRule
            .onAllNodesWithText("Email")
            .assertCountEquals(2)
    }

    @Test
    fun `supporting text should display for EMAIL auth type`() {
        mutableStateFlow.update {
            it.copy(
                viewState = DEFAULT_VIEW_STATE.copy(
                    common = DEFAULT_COMMON_STATE.copy(
                        sendAuth = SendAuth.None,
                    ),
                ),
            )
        }

        // Click to select EMAIL
        composeTestRule
            .onNodeWithTag("SendAuthTypeChooser")
            .performScrollTo()
            .performClick()

        composeTestRule
            .onNodeWithText("Specific people")
            .performClick()

        // Update state with authType set to EMAIL
        mutableStateFlow.update {
            it.copy(
                viewState = DEFAULT_VIEW_STATE.copy(
                    common = DEFAULT_COMMON_STATE.copy(
                        sendAuth = SendAuth.Email(
                            emails = persistentListOf(
                                AuthEmail(
                                    id = "id1",
                                    value = "",
                                ),
                            ),
                        ),
                    ),
                ),
            )
        }

        composeTestRule
            .onNodeWithText(
                "After sharing this Send link, individuals will need to verify " +
                    "their email with a code to view this Send",
            )
            .assertIsDisplayed()
    }

    @Test
    fun `supporting text should display for PASSWORD auth type`() {
        mutableStateFlow.update {
            it.copy(
                viewState = DEFAULT_VIEW_STATE.copy(
                    common = DEFAULT_COMMON_STATE.copy(sendAuth = SendAuth.Password),
                ),
            )
        }

        composeTestRule
            .onNodeWithText("Individuals will need to enter this password to view this Send")
            .performScrollTo()
            .assertIsDisplayed()
    }

    @Test
    fun `clicking generate password with empty password should send OpenPasswordGeneratorClick`() {
        mutableStateFlow.update {
            it.copy(
                viewState = DEFAULT_VIEW_STATE.copy(
                    common = DEFAULT_COMMON_STATE.copy(
                        hasPassword = false,
                        passwordInput = "",
                        sendAuth = SendAuth.Password,
                    ),
                ),
            )
        }

        composeTestRule
            .onAllNodesWithContentDescription("Generate password")
            .filterToOne(hasAnyAncestor(hasSetTextAction()))
            .performScrollTo()
            .performClick()

        verify {
            viewModel.trySendAction(AddEditSendAction.OpenPasswordGeneratorClick)
        }
    }

    @Test
    fun `clicking generate password in auth section with existing password should show dialog`() {
        mutableStateFlow.update {
            it.copy(
                viewState = DEFAULT_VIEW_STATE.copy(
                    common = DEFAULT_COMMON_STATE.copy(
                        hasPassword = false,
                        passwordInput = "existing-password",
                        sendAuth = SendAuth.Password,
                    ),
                ),
            )
        }

        composeTestRule
            .onAllNodesWithContentDescription("Generate password")
            .filterToOne(hasAnyAncestor(hasSetTextAction()))
            .performScrollTo()
            .performClick()

        composeTestRule
            .onAllNodesWithText("Password")
            .filterToOne(hasAnyAncestor(isDialog()))
            .assertIsDisplayed()
        composeTestRule
            .onNodeWithText(
                "Are you sure you want to overwrite the current password?",
                substring = true,
            )
            .assertIsDisplayed()
    }

    @Test
    fun `clicking Yes on password override dialog should send OpenPasswordGeneratorClick`() {
        mutableStateFlow.update {
            it.copy(
                viewState = DEFAULT_VIEW_STATE.copy(
                    common = DEFAULT_COMMON_STATE.copy(
                        hasPassword = false,
                        passwordInput = "existing-password",
                        sendAuth = SendAuth.Password,
                    ),
                ),
            )
        }

        // Open dialog
        composeTestRule
            .onAllNodesWithContentDescription("Generate password")
            .filterToOne(hasAnyAncestor(hasSetTextAction()))
            .performScrollTo()
            .performClick()

        // Click Yes
        composeTestRule
            .onAllNodesWithText("Yes")
            .filterToOne(hasAnyAncestor(isDialog()))
            .performClick()

        verify {
            viewModel.trySendAction(AddEditSendAction.OpenPasswordGeneratorClick)
        }
    }

    @Test
    fun `clicking No on password override dialog should dismiss dialog`() {
        mutableStateFlow.update {
            it.copy(
                viewState = DEFAULT_VIEW_STATE.copy(
                    common = DEFAULT_COMMON_STATE.copy(
                        hasPassword = false,
                        passwordInput = "existing-password",
                        sendAuth = SendAuth.Password,
                    ),
                ),
            )
        }

        // Open dialog
        composeTestRule
            .onAllNodesWithContentDescription("Generate password")
            .filterToOne(hasAnyAncestor(hasSetTextAction()))
            .performScrollTo()
            .performClick()

        composeTestRule.onNode(isDialog()).assertExists()

        // Click No
        composeTestRule
            .onAllNodesWithText("No")
            .filterToOne(hasAnyAncestor(isDialog()))
            .performClick()

        composeTestRule.assertNoDialogExists()
    }

    @Test
    fun `clicking copy password in auth section should send PasswordCopyClick`() {
        mutableStateFlow.update {
            it.copy(
                viewState = DEFAULT_VIEW_STATE.copy(
                    common = DEFAULT_COMMON_STATE.copy(
                        hasPassword = false,
                        passwordInput = "test-password",
                        sendAuth = SendAuth.Password,
                    ),
                ),
            )
        }

        composeTestRule
            .onAllNodesWithContentDescription("Copy password")
            .filterToOne(hasAnyAncestor(hasSetTextAction()))
            .performScrollTo()
            .performClick()

        verify {
            viewModel.trySendAction(AddEditSendAction.PasswordCopyClick("test-password"))
        }
    }

    @Test
    fun `copy password button in auth section should be disabled when password is empty`() {
        mutableStateFlow.update {
            it.copy(
                viewState = DEFAULT_VIEW_STATE.copy(
                    common = DEFAULT_COMMON_STATE.copy(
                        hasPassword = false,
                        passwordInput = "",
                        sendAuth = SendAuth.Password,
                    ),
                ),
            )
        }

        composeTestRule
            .onAllNodesWithContentDescription("Copy password")
            .filterToOne(hasAnyAncestor(hasSetTextAction()))
            .performScrollTo()
            .assertIsNotEnabled()
    }

    @Test
    fun `who can view chooser should not open its options when enforced by policy`() {
        mutableStateFlow.update {
            it.copy(
                isSendControlsEnabled = true,
                whoCanAccess = SendAccessTypeJson.SPECIFIC_PEOPLE,
                viewState = DEFAULT_VIEW_STATE.copy(
                    common = DEFAULT_COMMON_STATE.copy(sendAuth = SendAuth.Email()),
                ),
            )
        }

        composeTestRule
            .onNodeWithTag("SendVisibilityChooser")
            .performScrollTo()
            .assertIsNotEnabled()

        composeTestRule
            .onNodeWithTag("SendAuthTypeChooser")
            .performScrollTo()
            .performClick()

        // The enforced option is displayed, but the other options are never composed.
        composeTestRule
            .onNodeWithText("Anyone with the link")
            .assertDoesNotExist()
        composeTestRule
            .onNodeWithText("Anyone with a password set by you")
            .assertDoesNotExist()
        composeTestRule
            .onNodeWithText("Specific people")
            .performScrollTo()
            .assertIsDisplayed()
    }

    @Test
    fun `who can view chooser should display the enforced option when locked to a password`() {
        mutableStateFlow.update {
            it.copy(
                isSendControlsEnabled = true,
                whoCanAccess = SendAccessTypeJson.PASSWORD_PROTECTED,
                viewState = DEFAULT_VIEW_STATE.copy(
                    common = DEFAULT_COMMON_STATE.copy(sendAuth = SendAuth.Password),
                ),
            )
        }

        composeTestRule
            .onNodeWithText("Anyone with a password set by you")
            .performScrollTo()
            .assertIsDisplayed()
        composeTestRule
            .onNodeWithText("Individuals will need to enter this password to view this Send")
            .performScrollTo()
            .assertIsDisplayed()
    }

    @Test
    fun `who can view chooser should open its options when send controls is disabled`() {
        mutableStateFlow.update {
            it.copy(
                isSendControlsEnabled = false,
                whoCanAccess = SendAccessTypeJson.SPECIFIC_PEOPLE,
                viewState = DEFAULT_VIEW_STATE.copy(
                    common = DEFAULT_COMMON_STATE.copy(sendAuth = SendAuth.None),
                ),
            )
        }

        composeTestRule
            .onNodeWithTag("SendAuthTypeChooser")
            .performScrollTo()
            .performClick()

        composeTestRule
            .onNodeWithText("Specific people")
            .assertIsDisplayed()
    }

    @Test
    fun `who can view chooser should open its options when the policy allows any access type`() {
        mutableStateFlow.update {
            it.copy(
                isSendControlsEnabled = true,
                whoCanAccess = SendAccessTypeJson.ANY,
                viewState = DEFAULT_VIEW_STATE.copy(
                    common = DEFAULT_COMMON_STATE.copy(sendAuth = SendAuth.None),
                ),
            )
        }

        composeTestRule
            .onNodeWithTag("SendAuthTypeChooser")
            .performScrollTo()
            .performClick()

        // ANY leaves every option available, so nothing is locked.
        composeTestRule
            .onNodeWithText("Specific people")
            .assertIsDisplayed()
        composeTestRule
            .onNodeWithText("Anyone with a password set by you")
            .assertIsDisplayed()
    }

    @Test
    fun `who can view chooser should open its options when the policy leaves it unset`() {
        mutableStateFlow.update {
            it.copy(
                isSendControlsEnabled = true,
                whoCanAccess = null,
                viewState = DEFAULT_VIEW_STATE.copy(
                    common = DEFAULT_COMMON_STATE.copy(sendAuth = SendAuth.None),
                ),
            )
        }

        composeTestRule
            .onNodeWithTag("SendAuthTypeChooser")
            .performScrollTo()
            .performClick()

        composeTestRule
            .onNodeWithText("Specific people")
            .assertIsDisplayed()
    }
    //endregion Authentication UI Tests
}

private val DEFAULT_COMMON_STATE = AddEditSendState.ViewState.Content.Common(
    name = "",
    currentAccessCount = null,
    maxAccessCount = null,
    passwordInput = "",
    noteInput = "",
    isHideEmailChecked = false,
    isDeactivateChecked = false,
    deletionDate = Instant.parse("2023-10-27T12:00:00Z"),
    expirationDate = null,
    sendUrl = null,
    hasPassword = true,
    isHideEmailAddressEnabled = true,
    sendAuth = SendAuth.None,
)

private val DEFAULT_SELECTED_TYPE_STATE = AddEditSendState.ViewState.Content.SendType.Text(
    input = "",
    isHideByDefaultChecked = false,
)

private val DEFAULT_VIEW_STATE = AddEditSendState.ViewState.Content(
    common = DEFAULT_COMMON_STATE,
    selectedType = DEFAULT_SELECTED_TYPE_STATE,
)

private val DEFAULT_STATE = AddEditSendState(
    addEditSendType = AddEditSendType.AddItem,
    viewState = DEFAULT_VIEW_STATE,
    dialogState = null,
    shouldFinishOnComplete = false,
    isShared = false,
    baseWebSendUrl = "https://vault.bitwarden.com/#/send/",
    policyDisablesSend = false,
    isSendControlsEnabled = false,
    allowedDomains = null,
    allowedSendTypes = null,
    deletionHours = null,
    whoCanAccess = null,
    sendType = SendItemType.TEXT,
    isPremium = true,
    isPremiumTrialActive = false,
)

private const val TEXT_TO_SHARE_LABEL = "Text to share (required)"
