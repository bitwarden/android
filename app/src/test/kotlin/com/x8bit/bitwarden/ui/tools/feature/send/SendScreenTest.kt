package com.x8bit.bitwarden.ui.tools.feature.send

import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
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
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onChildren
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.core.net.toUri
import com.bitwarden.core.data.repository.util.bufferedMutableSharedFlow
import com.bitwarden.send.SendType
import com.bitwarden.ui.platform.components.snackbar.model.BitwardenSnackbarData
import com.bitwarden.ui.platform.manager.IntentManager
import com.bitwarden.ui.util.asText
import com.bitwarden.ui.util.assertNoDialogExists
import com.bitwarden.ui.util.isProgressBar
import com.x8bit.bitwarden.data.platform.manager.util.AppResumeStateManager
import com.x8bit.bitwarden.ui.platform.base.BitwardenComposeTest
import com.x8bit.bitwarden.ui.platform.feature.vaultunlocked.VaultUnlockedGraph
import com.x8bit.bitwarden.ui.tools.feature.send.addedit.ModeType
import com.x8bit.bitwarden.ui.tools.feature.send.model.SendItemType
import com.x8bit.bitwarden.ui.vault.feature.itemlisting.model.ListingItemOverflowAction
import io.mockk.every
import io.mockk.just
import io.mockk.mockk
import io.mockk.runs
import io.mockk.verify
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.persistentListOf
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@Suppress("LargeClass")
class SendScreenTest : BitwardenComposeTest() {

    private var onNavigateToAddEditSendRoute: VaultUnlockedGraph.AddEditSendRoute? = null
    private var onNavigateToSendFilesListCalled = false
    private var onNavigateToSendTextListCalled = false
    private var onNavigateToSendSearchCalled = false
    private var onNavigateToViewSendRoute: VaultUnlockedGraph.ViewSendRoute? = null
    private var onNavigateToPlanCalled = false

    private val intentManager = mockk<IntentManager> {
        every { launchUri(any()) } just runs
        every { shareText(any()) } just runs
    }
    private val mutableEventFlow = bufferedMutableSharedFlow<SendEvent>()
    private val mutableStateFlow = MutableStateFlow(DEFAULT_STATE)
    private val viewModel = mockk<SendViewModel>(relaxed = true) {
        every { eventFlow } returns mutableEventFlow
        every { stateFlow } returns mutableStateFlow
    }
    private val appResumeStateManager: AppResumeStateManager = mockk(relaxed = true)

    @Before
    fun setUp() {
        setContent(
            intentManager = intentManager,
            appResumeStateManager = appResumeStateManager,
        ) {
            SendScreen(
                viewModel = viewModel,
                onNavigateToAddEditSend = { onNavigateToAddEditSendRoute = it },
                onNavigateToViewSend = { onNavigateToViewSendRoute = it },
                onNavigateToSendFilesList = { onNavigateToSendFilesListCalled = true },
                onNavigateToSendTextList = { onNavigateToSendTextListCalled = true },
                onNavigateToSearchSend = { onNavigateToSendSearchCalled = true },
                onNavigateToPlan = { onNavigateToPlanCalled = true },
            )
        }
    }

    @Test
    fun `on NavigateToNewSend should call onNavigateToAddEditSend`() {
        val sendType = SendItemType.TEXT
        mutableEventFlow.tryEmit(SendEvent.NavigateNewSend(sendType = sendType))
        assertEquals(
            VaultUnlockedGraph.AddEditSendRoute(
                sendType = sendType,
                modeType = ModeType.ADD,
                sendId = null,
            ),
            onNavigateToAddEditSendRoute,
        )
    }

    @Test
    fun `on NavigateToEditSend should call onNavigateToAddEditSend`() {
        val sendId = "sendId1234"
        val sendType = SendItemType.FILE
        mutableEventFlow.tryEmit(SendEvent.NavigateToEditSend(sendId = sendId, sendType = sendType))
        assertEquals(
            VaultUnlockedGraph.AddEditSendRoute(
                sendType = sendType,
                modeType = ModeType.EDIT,
                sendId = sendId,
            ),
            onNavigateToAddEditSendRoute,
        )
    }

    @Test
    fun `on NavigateToViewSend should call onNavigateToViewSend`() {
        val sendId = "sendId1234"
        val sendType = SendItemType.TEXT
        mutableEventFlow.tryEmit(SendEvent.NavigateToViewSend(sendId = sendId, sendType = sendType))
        assertEquals(
            VaultUnlockedGraph.ViewSendRoute(sendId = sendId, sendType = sendType),
            onNavigateToViewSendRoute,
        )
    }

    @Test
    fun `on NavigateToFileSends should call onNavigateToSendFilesList`() {
        mutableEventFlow.tryEmit(SendEvent.NavigateToFileSends)
        assertTrue(onNavigateToSendFilesListCalled)
    }

    @Test
    fun `on NavigateToTextSends should call onNavigateToSendTextList`() {
        mutableEventFlow.tryEmit(SendEvent.NavigateToTextSends)
        assertTrue(onNavigateToSendTextListCalled)
    }

    @Test
    fun `on NavigateToSearch should call onNavigateToSendSearch`() {
        mutableEventFlow.tryEmit(SendEvent.NavigateToSearch)
        assertTrue(onNavigateToSendSearchCalled)
    }

    @Test
    fun `on NavigateToAboutSend should call launchUri on intentManager`() {
        mutableEventFlow.tryEmit(SendEvent.NavigateToAboutSend)
        verify {
            intentManager.launchUri("https://bitwarden.com/products/send".toUri())
        }
    }

    @Test
    fun `on ShowSnackbar event should display the snackbar`() {
        val message = "message"
        val data = BitwardenSnackbarData(message = message.asText())
        mutableEventFlow.tryEmit(SendEvent.ShowSnackbar(data = data))
        composeTestRule
            .onNodeWithText(text = message)
            .assertIsDisplayed()
    }

    @Test
    fun `on ShowShareSheet should call shareText on IntentManager`() {
        val text = "sharable stuff"
        mutableEventFlow.tryEmit(SendEvent.ShowShareSheet(text))
        verify {
            intentManager.shareText(text)
        }
    }

    @Test
    fun `on overflow item click should display menu`() {
        composeTestRule
            .onNodeWithContentDescription(label = "More options")
            .performClick()

        composeTestRule
            .onAllNodesWithText(text = "Sync")
            .filterToOne(hasAnyAncestor(isPopup()))
            .assertIsDisplayed()
        composeTestRule
            .onAllNodesWithText(text = "Lock")
            .filterToOne(hasAnyAncestor(isPopup()))
            .assertIsDisplayed()
        composeTestRule
            .onAllNodesWithText(text = "About Send")
            .filterToOne(hasAnyAncestor(isPopup()))
            .assertIsDisplayed()
    }

    @Test
    fun `on sync click should send SyncClick`() {
        composeTestRule
            .onNodeWithContentDescription(label = "More options")
            .performClick()

        composeTestRule
            .onAllNodesWithText(text = "Sync")
            .filterToOne(hasAnyAncestor(isPopup()))
            .performClick()

        verify {
            viewModel.trySendAction(SendAction.SyncClick)
        }
    }

    @Test
    fun `on lock click should send LockClick`() {
        composeTestRule
            .onNodeWithContentDescription(label = "More options")
            .performClick()

        composeTestRule
            .onAllNodesWithText(text = "Lock")
            .filterToOne(hasAnyAncestor(isPopup()))
            .performClick()

        verify {
            viewModel.trySendAction(SendAction.LockClick)
        }
    }

    @Test
    fun `on about send click should send AboutSendClick`() {
        composeTestRule
            .onNodeWithContentDescription(label = "More options")
            .performClick()

        composeTestRule
            .onAllNodesWithText(text = "About Send")
            .filterToOne(hasAnyAncestor(isPopup()))
            .performClick()

        verify {
            viewModel.trySendAction(SendAction.AboutSendClick)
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
                viewState = SendState.ViewState.Empty,
                policyDisablesSend = true,
            )
        }

        composeTestRule
            .onNodeWithText(policyText)
            .assertIsDisplayed()
    }

    @Test
    fun `fab should be displayed according to state`() {
        mutableStateFlow.update {
            it.copy(viewState = SendState.ViewState.Loading)
        }
        composeTestRule.onNodeWithContentDescription("Add item").assertDoesNotExist()

        mutableStateFlow.update {
            it.copy(viewState = SendState.ViewState.Empty)
        }
        composeTestRule.onNodeWithContentDescription("Add item").assertIsDisplayed()

        mutableStateFlow.update {
            it.copy(viewState = SendState.ViewState.Error("Fail".asText()))
        }
        composeTestRule.onNodeWithContentDescription("Add item").assertDoesNotExist()

        mutableStateFlow.update {
            it.copy(viewState = DEFAULT_CONTENT_VIEW_STATE)
        }
        composeTestRule.onNodeWithContentDescription("Add item").assertIsDisplayed()
    }

    @Test
    fun `on add item FAB click should send AddItemClick`() {
        mutableStateFlow.update {
            it.copy(viewState = SendState.ViewState.Empty)
        }
        composeTestRule
            .onNodeWithContentDescription("Add item")
            .performClick()
        verify { viewModel.trySendAction(SendAction.AddSendClick) }
    }

    @Test
    fun `on add item click should send AddItemClick`() {
        mutableStateFlow.update {
            it.copy(viewState = SendState.ViewState.Empty)
        }
        composeTestRule
            .onNodeWithText("New send")
            .performScrollTo()
            .performClick()
        verify { viewModel.trySendAction(SendAction.AddSendClick) }
    }

    @Test
    fun `on search click should send SearchClick`() {
        mutableStateFlow.update {
            it.copy(
                viewState = SendState.ViewState.Content(
                    textTypeCount = 0,
                    fileTypeCount = 0,
                    sendItems = emptyList(),
                ),
            )
        }
        composeTestRule
            .onNodeWithContentDescription("Search Sends")
            .performClick()
        verify { viewModel.trySendAction(SendAction.SearchClick) }
    }

    @Test
    fun `progressbar should be displayed according to state`() {
        mutableStateFlow.update {
            it.copy(viewState = SendState.ViewState.Loading)
        }
        composeTestRule.onNode(isProgressBar).assertIsDisplayed()

        mutableStateFlow.update {
            it.copy(viewState = SendState.ViewState.Empty)
        }
        composeTestRule.onNode(isProgressBar).assertDoesNotExist()

        mutableStateFlow.update {
            it.copy(viewState = SendState.ViewState.Error("Fail".asText()))
        }
        composeTestRule.onNode(isProgressBar).assertDoesNotExist()

        mutableStateFlow.update {
            it.copy(viewState = DEFAULT_CONTENT_VIEW_STATE)
        }
        composeTestRule.onNode(isProgressBar).assertDoesNotExist()
    }

    @Test
    fun `error should be displayed according to state`() {
        mutableStateFlow.update {
            it.copy(viewState = SendState.ViewState.Error("Fail".asText()))
        }
        composeTestRule.onNodeWithText("Fail").assertIsDisplayed()
        composeTestRule.onNodeWithText("Try again").assertIsDisplayed()
    }

    @Test
    fun `on try again click should send send RefreshClick`() {
        mutableStateFlow.update {
            it.copy(viewState = SendState.ViewState.Error("Fail".asText()))
        }

        composeTestRule.onNodeWithText("Try again").performClick()

        verify {
            viewModel.trySendAction(SendAction.RefreshClick)
        }
    }

    @Test
    fun `types section should be displayed according to state`() {
        mutableStateFlow.update {
            it.copy(viewState = DEFAULT_CONTENT_VIEW_STATE, singleAllowedSendType = null)
        }
        composeTestRule.onNode(hasScrollToNodeAction()).performScrollToNode(hasText("Text"))
        composeTestRule.onNodeWithTag("SendTextFilter").assertIsDisplayed()
        composeTestRule.onNodeWithTag("SendFileFilter").assertIsDisplayed()

        // Filtering by type is meaningless when only one type is allowed, so the whole section
        // is removed rather than partially rendered.
        mutableStateFlow.update {
            it.copy(
                viewState = DEFAULT_CONTENT_VIEW_STATE,
                singleAllowedSendType = SendItemType.TEXT,
            )
        }
        composeTestRule.onNodeWithTag("SendTextFilter").assertDoesNotExist()
        composeTestRule.onNodeWithTag("SendFileFilter").assertDoesNotExist()
        composeTestRule.onNodeWithText("Types").assertDoesNotExist()
    }

    @Test
    fun `text type count should be updated according to state`() {
        val rowText = "Text"
        mutableStateFlow.update {
            it.copy(viewState = DEFAULT_CONTENT_VIEW_STATE)
        }
        composeTestRule.onNode(hasScrollToNodeAction()).performScrollToNode(hasText(rowText))
        composeTestRule
            .onAllNodes(hasText(rowText))
            .filterToOne(hasClickAction())
            .assertTextEquals(rowText, 1.toString())

        mutableStateFlow.update {
            it.copy(viewState = DEFAULT_CONTENT_VIEW_STATE.copy(textTypeCount = 3))
        }
        composeTestRule.onNode(hasScrollToNodeAction()).performScrollToNode(hasText(rowText))
        composeTestRule
            .onAllNodes(hasText(rowText))
            .filterToOne(hasClickAction())
            .assertTextEquals(rowText, 3.toString())
    }

    @Test
    fun `text type row click should send TextTypeClick`() {
        val rowText = "Text"
        mutableStateFlow.update {
            it.copy(viewState = DEFAULT_CONTENT_VIEW_STATE)
        }
        composeTestRule.onNode(hasScrollToNodeAction()).performScrollToNode(hasText(rowText))
        composeTestRule
            .onAllNodes(hasText(rowText))
            .filterToOne(hasClickAction())
            .performClick()

        verify {
            viewModel.trySendAction(SendAction.TextTypeClick)
        }
    }

    @Test
    fun `file type count should be updated according to state`() {
        val rowText = "File"
        mutableStateFlow.update {
            it.copy(viewState = DEFAULT_CONTENT_VIEW_STATE)
        }
        composeTestRule.onNode(hasScrollToNodeAction()).performScrollToNode(hasText(rowText))
        composeTestRule
            .onAllNodes(hasText(rowText))
            .filterToOne(hasClickAction())
            .assertTextEquals(rowText, 1.toString())

        mutableStateFlow.update {
            it.copy(viewState = DEFAULT_CONTENT_VIEW_STATE.copy(fileTypeCount = 3))
        }
        composeTestRule.onNode(hasScrollToNodeAction()).performScrollToNode(hasText(rowText))
        composeTestRule
            .onAllNodes(hasText(rowText))
            .filterToOne(hasClickAction())
            .assertTextEquals(rowText, 3.toString())
    }

    @Test
    fun `file type row click should send FileTypeClick`() {
        val rowText = "File"
        mutableStateFlow.update {
            it.copy(viewState = DEFAULT_CONTENT_VIEW_STATE)
        }
        composeTestRule.onNode(hasScrollToNodeAction()).performScrollToNode(hasText(rowText))
        composeTestRule
            .onAllNodes(hasText(rowText))
            .filterToOne(hasClickAction())
            .performClick()

        verify {
            viewModel.trySendAction(SendAction.FileTypeClick)
        }
    }

    @Test
    fun `on send item click should send SendClick`() {
        val rowText = "mockName-1"
        mutableStateFlow.update {
            it.copy(viewState = DEFAULT_CONTENT_VIEW_STATE)
        }
        composeTestRule.onNode(hasScrollToNodeAction()).performScrollToNode(hasText(rowText))
        composeTestRule
            .onAllNodes(hasText(rowText))
            .filterToOne(hasClickAction())
            .performClick()

        verify {
            viewModel.trySendAction(SendAction.SendClick(DEFAULT_SEND_ITEM))
        }
    }

    @Test
    fun `send item overflow button should update according to state`() {
        mutableStateFlow.update {
            it.copy(
                viewState = SendState.ViewState.Content(
                    textTypeCount = 0,
                    fileTypeCount = 1,
                    sendItems = listOf(DEFAULT_SEND_ITEM),
                ),
            )
        }
        composeTestRule
            .onNodeWithText(DEFAULT_SEND_ITEM.name)
            .onChildren()
            .filterToOne(hasContentDescription("More options"))
            .assertIsDisplayed()

        mutableStateFlow.update {
            it.copy(
                policyDisablesSend = true,
            )
        }

        composeTestRule
            .onNodeWithText(DEFAULT_SEND_ITEM.name)
            .onChildren()
            .filter(hasContentDescription("More options"))
            .assertCountEquals(0)
    }

    @Test
    fun `on send item overflow click should display dialog`() {
        mutableStateFlow.update {
            it.copy(
                viewState = SendState.ViewState.Content(
                    textTypeCount = 0,
                    fileTypeCount = 1,
                    sendItems = listOf(
                        DEFAULT_SEND_ITEM,
                        DEFAULT_SEND_ITEM.copy(id = "mockId-2", name = "mockName-2"),
                    ),
                ),
            )
        }
        composeTestRule.assertNoDialogExists()

        // We scroll to the last item but click the first one to avoid clicking the FAB by mistake
        composeTestRule
            .onNodeWithText("mockName-2")
            .performScrollTo()
            .assertIsDisplayed()

        composeTestRule
            .onNodeWithText("mockName-1")
            .onChildren()
            .filterToOne(hasContentDescription("More options"))
            .assertIsDisplayed()
            .performClick()

        composeTestRule
            .onAllNodesWithText(DEFAULT_SEND_ITEM.name)
            .filterToOne(hasAnyAncestor(isDialog()))
            .assertIsDisplayed()
    }

    @Test
    fun `on send item overflow dialog view click should send SendClick`() {
        mutableStateFlow.update {
            it.copy(
                viewState = SendState.ViewState.Content(
                    textTypeCount = 0,
                    fileTypeCount = 1,
                    sendItems = listOf(
                        DEFAULT_SEND_ITEM,
                        DEFAULT_SEND_ITEM.copy(id = "mockId-2", name = "mockName-2"),
                    ),
                ),
            )
        }
        composeTestRule.assertNoDialogExists()

        // We scroll to the last item but click the first one to avoid clicking the FAB by mistake
        composeTestRule
            .onNodeWithText("mockName-2")
            .performScrollTo()
            .assertIsDisplayed()

        composeTestRule
            .onNodeWithText("mockName-1")
            .onChildren()
            .filterToOne(hasContentDescription("More options"))
            .assertIsDisplayed()
            .performClick()

        composeTestRule
            .onNodeWithText("View")
            .assert(hasAnyAncestor(isDialog()))
            .performClick()

        verify {
            viewModel.trySendAction(SendAction.ViewClick(DEFAULT_SEND_ITEM))
        }

        composeTestRule.assertNoDialogExists()
    }

    @Test
    fun `on send item overflow dialog edit click should send EditClick`() {
        mutableStateFlow.update {
            it.copy(
                viewState = SendState.ViewState.Content(
                    textTypeCount = 0,
                    fileTypeCount = 1,
                    sendItems = listOf(
                        DEFAULT_SEND_ITEM,
                        DEFAULT_SEND_ITEM.copy(id = "mockId-2", name = "mockName-2"),
                    ),
                ),
            )
        }
        composeTestRule.assertNoDialogExists()

        // We scroll to the last item but click the first one to avoid clicking the FAB by mistake
        composeTestRule
            .onNodeWithText("mockName-2")
            .performScrollTo()
            .assertIsDisplayed()

        composeTestRule
            .onNodeWithText("mockName-1")
            .onChildren()
            .filterToOne(hasContentDescription("More options"))
            .assertIsDisplayed()
            .performClick()

        composeTestRule
            .onNodeWithText("Edit")
            .assert(hasAnyAncestor(isDialog()))
            .performClick()

        verify {
            viewModel.trySendAction(SendAction.EditClick(DEFAULT_SEND_ITEM))
        }

        composeTestRule.assertNoDialogExists()
    }

    @Suppress("MaxLineLength")
    @Test
    fun `on send item overflow dialog only the overflow items present on the send should be displayed`() {
        mutableStateFlow.update {
            it.copy(
                viewState = SendState.ViewState.Content(
                    textTypeCount = 0,
                    fileTypeCount = 1,
                    sendItems = listOf(
                        DEFAULT_SEND_ITEM.copy(
                            // A disabled send has no edit action available.
                            overflowItems = persistentListOf(
                                ListingItemOverflowAction.SendAction.ViewClick(
                                    sendId = "mockId-1",
                                    sendType = SendType.FILE,
                                ),
                                ListingItemOverflowAction.SendAction.DeleteClick(
                                    sendId = "mockId-1",
                                ),
                            ),
                        ),
                        DEFAULT_SEND_ITEM.copy(id = "mockId-2", name = "mockName-2"),
                    ),
                ),
            )
        }
        composeTestRule.assertNoDialogExists()

        // We scroll to the last item but click the first one to avoid clicking the FAB by mistake
        composeTestRule
            .onNodeWithText("mockName-2")
            .performScrollTo()
            .assertIsDisplayed()

        composeTestRule
            .onNodeWithText("mockName-1")
            .onChildren()
            .filterToOne(hasContentDescription("More options"))
            .assertIsDisplayed()
            .performClick()

        composeTestRule
            .onNodeWithText("View")
            .assert(hasAnyAncestor(isDialog()))
            .assertIsDisplayed()
        composeTestRule
            .onNodeWithText("Delete")
            .assert(hasAnyAncestor(isDialog()))
            .assertIsDisplayed()
        composeTestRule
            .onNodeWithText("Edit")
            .assertDoesNotExist()
        composeTestRule
            .onNodeWithText("Copy link")
            .assertDoesNotExist()
        composeTestRule
            .onNodeWithText("Share link")
            .assertDoesNotExist()
        composeTestRule
            .onNodeWithText("Remove password")
            .assertDoesNotExist()
    }

    @Test
    fun `on send item overflow dialog copy click should send CopyClick`() {
        mutableStateFlow.update {
            it.copy(
                viewState = SendState.ViewState.Content(
                    textTypeCount = 0,
                    fileTypeCount = 1,
                    sendItems = listOf(
                        DEFAULT_SEND_ITEM,
                        DEFAULT_SEND_ITEM.copy(id = "mockId-2", name = "mockName-2"),
                    ),
                ),
            )
        }
        composeTestRule.assertNoDialogExists()

        // We scroll to the last item but click the first one to avoid clicking the FAB by mistake
        composeTestRule
            .onNodeWithText("mockName-2")
            .performScrollTo()
            .assertIsDisplayed()

        composeTestRule
            .onNodeWithText("mockName-1")
            .onChildren()
            .filterToOne(hasContentDescription("More options"))
            .assertIsDisplayed()
            .performClick()

        composeTestRule
            .onNodeWithText("Copy link")
            .assert(hasAnyAncestor(isDialog()))
            .performClick()

        verify {
            viewModel.trySendAction(SendAction.CopyClick(DEFAULT_SEND_ITEM))
        }

        composeTestRule.assertNoDialogExists()
    }

    @Test
    fun `on send item overflow dialog share link click should send ShareClick`() {
        mutableStateFlow.update {
            it.copy(
                viewState = SendState.ViewState.Content(
                    textTypeCount = 0,
                    fileTypeCount = 1,
                    sendItems = listOf(
                        DEFAULT_SEND_ITEM,
                        DEFAULT_SEND_ITEM.copy(id = "mockId-2", name = "mockName-2"),
                    ),
                ),
            )
        }
        composeTestRule.assertNoDialogExists()

        // We scroll to the last item but click the first one to avoid clicking the FAB by mistake
        composeTestRule
            .onNodeWithText("mockName-2")
            .performScrollTo()
            .assertIsDisplayed()

        composeTestRule
            .onNodeWithText("mockName-1")
            .onChildren()
            .filterToOne(hasContentDescription("More options"))
            .assertIsDisplayed()
            .performClick()

        composeTestRule
            .onNodeWithText("Share link")
            .assert(hasAnyAncestor(isDialog()))
            .performClick()

        verify {
            viewModel.trySendAction(SendAction.ShareClick(DEFAULT_SEND_ITEM))
        }

        composeTestRule.assertNoDialogExists()
    }

    @Test
    fun `on send item overflow dialog remove password click should send RemovePasswordClick`() {
        mutableStateFlow.update {
            it.copy(
                viewState = SendState.ViewState.Content(
                    textTypeCount = 0,
                    fileTypeCount = 1,
                    sendItems = listOf(
                        DEFAULT_SEND_ITEM,
                        DEFAULT_SEND_ITEM.copy(id = "mockId-2", name = "mockName-2"),
                    ),
                ),
            )
        }
        composeTestRule.assertNoDialogExists()

        // We scroll to the last item but click the first one to avoid clicking the FAB by mistake
        composeTestRule
            .onNodeWithText("mockName-2")
            .performScrollTo()
            .assertIsDisplayed()

        composeTestRule
            .onNodeWithText("mockName-1")
            .onChildren()
            .filterToOne(hasContentDescription("More options"))
            .assertIsDisplayed()
            .performClick()

        composeTestRule
            .onNodeWithText("Remove password")
            .assert(hasAnyAncestor(isDialog()))
            .performClick()

        verify {
            viewModel.trySendAction(SendAction.RemovePasswordClick(DEFAULT_SEND_ITEM))
        }

        composeTestRule.assertNoDialogExists()
    }

    @Test
    fun `on send item overflow dialog delete click should show confirmation dialog`() {
        mutableStateFlow.update {
            it.copy(
                viewState = SendState.ViewState.Content(
                    textTypeCount = 0,
                    fileTypeCount = 1,
                    sendItems = listOf(
                        DEFAULT_SEND_ITEM,
                        DEFAULT_SEND_ITEM.copy(id = "mockId-2", name = "mockName-2"),
                    ),
                ),
            )
        }
        composeTestRule.assertNoDialogExists()

        // We scroll to the last item but click the first one to avoid clicking the FAB by mistake
        composeTestRule
            .onNodeWithText("mockName-2")
            .performScrollTo()
            .assertIsDisplayed()

        composeTestRule
            .onNodeWithText("mockName-1")
            .onChildren()
            .filterToOne(hasContentDescription("More options"))
            .assertIsDisplayed()
            .performClick()

        composeTestRule
            .onNodeWithText("Delete")
            .assert(hasAnyAncestor(isDialog()))
            .performClick()

        composeTestRule
            .onNodeWithText("Are you sure you want to delete this Send?")
            .assert(hasAnyAncestor(isDialog()))
            .assertIsDisplayed()
    }

    @Test
    fun `on delete confirmation dialog yes click should send DeleteSendClick`() {
        mutableStateFlow.update {
            it.copy(
                viewState = SendState.ViewState.Content(
                    textTypeCount = 0,
                    fileTypeCount = 1,
                    sendItems = listOf(
                        DEFAULT_SEND_ITEM,
                        DEFAULT_SEND_ITEM.copy(id = "mockId-2", name = "mockName-2"),
                    ),
                ),
            )
        }
        composeTestRule.assertNoDialogExists()

        // We scroll to the last item but click the first one to avoid clicking the FAB by mistake
        composeTestRule
            .onNodeWithText("mockName-2")
            .performScrollTo()
            .assertIsDisplayed()

        composeTestRule
            .onNodeWithText("mockName-1")
            .onChildren()
            .filterToOne(hasContentDescription("More options"))
            .assertIsDisplayed()
            .performClick()

        composeTestRule
            .onNodeWithText("Delete")
            .assert(hasAnyAncestor(isDialog()))
            .performClick()

        composeTestRule
            .onNodeWithText("Yes")
            .assert(hasAnyAncestor(isDialog()))
            .performClick()

        verify {
            viewModel.trySendAction(SendAction.DeleteSendClick(DEFAULT_SEND_ITEM))
        }

        composeTestRule.assertNoDialogExists()
    }

    @Test
    fun `on send item overflow dialog cancel click should close the dialog`() {
        mutableStateFlow.update {
            it.copy(
                viewState = SendState.ViewState.Content(
                    textTypeCount = 0,
                    fileTypeCount = 1,
                    sendItems = listOf(
                        DEFAULT_SEND_ITEM,
                        DEFAULT_SEND_ITEM.copy(id = "mockId-2", name = "mockName-2"),
                    ),
                ),
            )
        }
        composeTestRule.assertNoDialogExists()

        // We scroll to the last item but click the first one to avoid clicking the FAB by mistake
        composeTestRule
            .onNodeWithText("mockName-2")
            .performScrollTo()
            .assertIsDisplayed()

        composeTestRule
            .onNodeWithText("mockName-1")
            .onChildren()
            .filterToOne(hasContentDescription("More options"))
            .assertIsDisplayed()
            .performClick()

        composeTestRule
            .onNodeWithText("Cancel")
            .assert(hasAnyAncestor(isDialog()))
            .performClick()
        composeTestRule.assertNoDialogExists()
    }

    @Test
    fun `error dialog should be displayed according to state`() {
        val errorMessage = "Failure"
        composeTestRule.onNode(isDialog()).assertDoesNotExist()
        composeTestRule.onNodeWithText(errorMessage).assertDoesNotExist()

        mutableStateFlow.update {
            it.copy(
                dialogState = SendState.DialogState.Error(
                    title = null,
                    message = errorMessage.asText(),
                ),
            )
        }

        composeTestRule
            .onNodeWithText(errorMessage)
            .assertIsDisplayed()
            .assert(hasAnyAncestor(isDialog()))

        composeTestRule
            .onNodeWithText(text = "Okay")
            .assert(hasAnyAncestor(isDialog()))
            .performClick()

        verify(exactly = 1) {
            viewModel.trySendAction(SendAction.DismissDialog)
        }
    }

    @Test
    fun `loading dialog should be displayed according to state`() {
        val loadingMessage = "syncing"
        composeTestRule.assertNoDialogExists()
        composeTestRule.onNodeWithText(loadingMessage).assertDoesNotExist()

        mutableStateFlow.update {
            it.copy(dialogState = SendState.DialogState.Loading(loadingMessage.asText()))
        }

        composeTestRule
            .onNodeWithText(loadingMessage)
            .assertIsDisplayed()
            .assert(hasAnyAncestor(isDialog()))
    }

    @Test
    fun `select send type dialog should be displayed according to state`() {
        composeTestRule.assertNoDialogExists()

        mutableStateFlow.update {
            it.copy(dialogState = SendState.DialogState.SelectSendAddType)
        }

        composeTestRule
            .onNodeWithText(text = "Type")
            .assert(hasAnyAncestor(isDialog()))
            .assertIsDisplayed()
        composeTestRule
            .onNodeWithText(text = "File")
            .assert(hasAnyAncestor(isDialog()))
            .assertIsDisplayed()
        composeTestRule
            .onNodeWithText(text = "Text")
            .assert(hasAnyAncestor(isDialog()))
            .assertIsDisplayed()
    }

    @Suppress("MaxLineLength")
    @Test
    fun `SelectSendAddType dialog should mark File as included in the trial during an active trial`() {
        mutableStateFlow.update {
            it.copy(
                dialogState = SendState.DialogState.SelectSendAddType,
                isPremiumTrialActive = true,
            )
        }

        composeTestRule
            .onNodeWithText(text = "File")
            .assert(hasAnyAncestor(isDialog()))
            .assert(hasText("Included in your trial"))
        composeTestRule
            .onNodeWithText(text = "Text")
            .assert(hasAnyAncestor(isDialog()))
            .assert(!hasText("Included in your trial"))
    }

    @Test
    fun `SelectSendAddType dialog should not mark File as included in the trial without a trial`() {
        mutableStateFlow.update {
            it.copy(
                dialogState = SendState.DialogState.SelectSendAddType,
                isPremiumTrialActive = false,
            )
        }

        composeTestRule
            .onNodeWithText(text = "File")
            .assert(hasAnyAncestor(isDialog()))
            .assertIsDisplayed()
        composeTestRule
            .onAllNodesWithText(text = "Included in your trial")
            .assertCountEquals(0)
    }

    @Test
    fun `SelectSendAddType dialog should list Text before File`() {
        mutableStateFlow.update {
            it.copy(dialogState = SendState.DialogState.SelectSendAddType)
        }

        composeTestRule
            .onAllNodesWithTag(testTag = "AlertSelectionOption")
            .filter(hasAnyAncestor(isDialog()))
            .apply {
                get(index = 0).assert(hasText("Text"))
                get(index = 1).assert(hasText("File"))
            }
    }

    @Test
    fun `select file type from dialog should send appropriate AddSendSelected event`() {
        composeTestRule.assertNoDialogExists()

        mutableStateFlow.update {
            it.copy(dialogState = SendState.DialogState.SelectSendAddType)
        }

        composeTestRule
            .onNodeWithText(text = "File")
            .assert(hasAnyAncestor(isDialog()))
            .performClick()

        verify(exactly = 1) {
            viewModel.trySendAction(SendAction.AddSendSelected(sendType = SendItemType.FILE))
        }
    }

    @Test
    fun `select text type from dialog should send appropriate AddSendSelected event`() {
        composeTestRule.assertNoDialogExists()

        mutableStateFlow.update {
            it.copy(dialogState = SendState.DialogState.SelectSendAddType)
        }

        composeTestRule
            .onNodeWithText(text = "Text")
            .assert(hasAnyAncestor(isDialog()))
            .performClick()

        verify(exactly = 1) {
            viewModel.trySendAction(SendAction.AddSendSelected(sendType = SendItemType.TEXT))
        }
    }

    @Test
    fun `FileTypeRequiresPremium dialog should be displayed according to state`() {
        composeTestRule.assertNoDialogExists()

        mutableStateFlow.update {
            it.copy(
                dialogState = SendState.DialogState.FileTypeRequiresPremium(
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
                "Free accounts are restricted to sharing text only. " +
                    "A Premium membership is required to use files with Send.",
            )
            .assertIsDisplayed()
            .assert(hasAnyAncestor(isDialog()))
    }

    @Test
    fun `FileTypeRequiresPremium dialog Cancel click should send DismissDialog`() {
        mutableStateFlow.update {
            it.copy(
                dialogState = SendState.DialogState.FileTypeRequiresPremium(
                    isInAppUpgradeAvailable = true,
                ),
            )
        }

        composeTestRule
            .onNodeWithText("Cancel")
            .performClick()

        verify { viewModel.trySendAction(SendAction.DismissDialog) }
    }

    @Test
    fun `FileTypeRequiresPremium dialog Upgrade click should send UpgradeToPremiumClick`() {
        mutableStateFlow.update {
            it.copy(
                dialogState = SendState.DialogState.FileTypeRequiresPremium(
                    isInAppUpgradeAvailable = true,
                ),
            )
        }

        composeTestRule
            .onNodeWithText("Explore Premium")
            .performClick()

        verify { viewModel.trySendAction(SendAction.UpgradeToPremiumClick) }
    }

    @Test
    fun `on NavigateToPlanModal event should call onNavigateToPlan`() {
        mutableEventFlow.tryEmit(SendEvent.NavigateToPlanModal)
        assertTrue(onNavigateToPlanCalled)
    }

    @Test
    fun `UpgradedToPremium action card should display when eligible`() {
        mutableStateFlow.update {
            it.copy(
                viewState = DEFAULT_CONTENT_VIEW_STATE,
                isUpgradedToPremiumCardEligible = true,
            )
        }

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
    fun `UpgradedToPremium action card CTA click should send UpgradedToPremiumCardClick`() {
        mutableStateFlow.update {
            it.copy(
                viewState = DEFAULT_CONTENT_VIEW_STATE,
                isUpgradedToPremiumCardEligible = true,
            )
        }

        composeTestRule
            .onNodeWithText(text = "Learn more")
            .performClick()

        verify(exactly = 1) {
            viewModel.trySendAction(SendAction.UpgradedToPremiumCardClick)
        }
    }

    @Test
    fun `UpgradedToPremium action card dismiss click should send UpgradedToPremiumCardDismiss`() {
        mutableStateFlow.update {
            it.copy(
                viewState = DEFAULT_CONTENT_VIEW_STATE,
                isUpgradedToPremiumCardEligible = true,
            )
        }

        composeTestRule
            .onNodeWithContentDescription(label = "Close")
            .performClick()

        verify(exactly = 1) {
            viewModel.trySendAction(SendAction.UpgradedToPremiumCardDismiss)
        }
    }

    @Test
    fun `UpgradedToPremium action card should display in Empty viewState when eligible`() {
        mutableStateFlow.update {
            it.copy(
                viewState = SendState.ViewState.Empty,
                isUpgradedToPremiumCardEligible = true,
            )
        }

        composeTestRule
            .onNodeWithText(text = "Upgraded to Premium")
            .assertIsDisplayed()
        composeTestRule
            .onNodeWithText(text = "Learn more")
            .assertIsDisplayed()
    }

    @Test
    fun `UpgradedToPremium action card should not display in Loading viewState`() {
        mutableStateFlow.update {
            it.copy(
                viewState = SendState.ViewState.Loading,
                isUpgradedToPremiumCardEligible = true,
            )
        }

        composeTestRule
            .onNodeWithText(text = "Upgraded to Premium")
            .assertDoesNotExist()
    }

    @Test
    fun `UpgradedToPremium action card should not display in Error viewState`() {
        mutableStateFlow.update {
            it.copy(
                viewState = SendState.ViewState.Error("Fail".asText()),
                isUpgradedToPremiumCardEligible = true,
            )
        }

        composeTestRule
            .onNodeWithText(text = "Upgraded to Premium")
            .assertDoesNotExist()
    }
}

private val DEFAULT_STATE: SendState = SendState(
    viewState = SendState.ViewState.Loading,
    dialogState = null,
    isPullToRefreshSettingEnabled = false,
    policyDisablesRemovePassword = false,
    policyDisablesSend = false,
    singleAllowedSendType = null,
    isRefreshing = false,
    isPremiumUser = false,
    isPremiumTrialActive = false,
)

private val DEFAULT_SEND_OVERFLOW_ITEMS: ImmutableList<ListingItemOverflowAction.SendAction> =
    persistentListOf(
        ListingItemOverflowAction.SendAction.CopyUrlClick(
            sendUrl = "www.test.com/#/send/mockAccessId-1/mockKey-1",
        ),
        ListingItemOverflowAction.SendAction.ShareUrlClick(
            sendUrl = "www.test.com/#/send/mockAccessId-1/mockKey-1",
        ),
        ListingItemOverflowAction.SendAction.ViewClick(
            sendId = "mockId-1",
            sendType = SendType.FILE,
        ),
        ListingItemOverflowAction.SendAction.EditClick(
            sendId = "mockId-1",
            sendType = SendType.FILE,
        ),
        ListingItemOverflowAction.SendAction.RemovePasswordClick(sendId = "mockId-1"),
        ListingItemOverflowAction.SendAction.DeleteClick(sendId = "mockId-1"),
    )

private val DEFAULT_SEND_ITEM: SendState.ViewState.Content.SendItem =
    SendState.ViewState.Content.SendItem(
        id = "mockId-1",
        name = "mockName-1",
        deletionDate = "1",
        type = SendState.ViewState.Content.SendItem.Type.FILE,
        iconList = persistentListOf(),
        shareUrl = "www.test.com/#/send/mockAccessId-1/mockKey-1",
        hasPassword = true,
        overflowItems = DEFAULT_SEND_OVERFLOW_ITEMS,
    )

private val DEFAULT_CONTENT_VIEW_STATE: SendState.ViewState.Content = SendState.ViewState.Content(
    textTypeCount = 1,
    fileTypeCount = 1,
    sendItems = listOf(
        DEFAULT_SEND_ITEM,
        SendState.ViewState.Content.SendItem(
            id = "mockId-2",
            name = "mockName-2",
            deletionDate = "1",
            type = SendState.ViewState.Content.SendItem.Type.TEXT,
            iconList = persistentListOf(),
            shareUrl = "www.test.com/#/send/mockAccessId-1/mockKey-1",
            hasPassword = true,
            overflowItems = DEFAULT_SEND_OVERFLOW_ITEMS,
        ),
    ),
)
