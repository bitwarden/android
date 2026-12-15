package com.x8bit.bitwarden.ui.tools.feature.send

import androidx.lifecycle.SavedStateHandle
import app.cash.turbine.test
import com.bitwarden.core.data.repository.model.DataState
import com.bitwarden.core.data.repository.util.bufferedMutableSharedFlow
import com.bitwarden.data.repository.model.Environment
import com.bitwarden.data.repository.util.baseWebSendUrl
import com.bitwarden.network.model.SendAccessTypeJson
import com.bitwarden.network.model.SendTypeJson
import com.bitwarden.ui.platform.base.BaseViewModelTest
import com.bitwarden.ui.platform.components.snackbar.model.BitwardenSnackbarData
import com.bitwarden.ui.platform.manager.snackbar.SnackbarRelayManager
import com.bitwarden.ui.platform.resource.BitwardenString
import com.bitwarden.ui.util.Text
import com.bitwarden.ui.util.asText
import com.x8bit.bitwarden.data.auth.datasource.disk.model.OnboardingStatus
import com.x8bit.bitwarden.data.auth.repository.AuthRepository
import com.x8bit.bitwarden.data.auth.repository.model.UserState
import com.x8bit.bitwarden.data.billing.manager.PremiumStateManager
import com.x8bit.bitwarden.data.billing.manager.PremiumTrialManager
import com.x8bit.bitwarden.data.billing.repository.model.PremiumTrialState
import com.x8bit.bitwarden.data.platform.manager.PolicyManager
import com.x8bit.bitwarden.data.platform.manager.clipboard.BitwardenClipboardManager
import com.x8bit.bitwarden.data.platform.manager.model.EffectiveSendPolicy
import com.x8bit.bitwarden.data.platform.manager.model.FirstTimeState
import com.x8bit.bitwarden.data.platform.manager.network.NetworkConnectionManager
import com.x8bit.bitwarden.data.platform.repository.EnvironmentRepository
import com.x8bit.bitwarden.data.platform.repository.SettingsRepository
import com.x8bit.bitwarden.data.vault.repository.VaultRepository
import com.x8bit.bitwarden.data.vault.repository.model.DeleteSendResult
import com.x8bit.bitwarden.data.vault.repository.model.RemovePasswordSendResult
import com.x8bit.bitwarden.data.vault.repository.model.SendData
import com.x8bit.bitwarden.ui.platform.model.SnackbarRelay
import com.x8bit.bitwarden.ui.tools.feature.send.model.SendItemType
import com.x8bit.bitwarden.ui.tools.feature.send.util.toViewState
import io.mockk.coEvery
import io.mockk.every
import io.mockk.just
import io.mockk.mockk
import io.mockk.mockkStatic
import io.mockk.runs
import io.mockk.unmockkStatic
import io.mockk.verify
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import java.time.Instant
import kotlin.time.Duration.Companion.milliseconds

@Suppress("LargeClass")
class SendViewModelTest : BaseViewModelTest() {

    private val mutablePullToRefreshEnabledFlow = MutableStateFlow(false)
    private val mutableSendDataFlow = MutableStateFlow<DataState<SendData>>(DataState.Loading)

    private val clipboardManager: BitwardenClipboardManager = mockk {
        every { setText(text = any<String>(), toastDescriptorOverride = any<Text>()) } just runs
    }
    private val environmentRepo: EnvironmentRepository = mockk {
        every { environment } returns Environment.Prod.Us
    }
    private val mutableUserStateFlow = MutableStateFlow<UserState?>(DEFAULT_USER_STATE)
    private val authRepo: AuthRepository = mockk {
        every { userStateFlow } returns mutableUserStateFlow
    }
    private val settingsRepo: SettingsRepository = mockk {
        every { getPullToRefreshEnabledFlow() } returns mutablePullToRefreshEnabledFlow
    }
    private val vaultRepo: VaultRepository = mockk {
        every { sendDataStateFlow } returns mutableSendDataFlow
    }
    private val mutableEffectiveSendPolicyFlow = MutableStateFlow(DEFAULT_EFFECTIVE_SEND_POLICY)
    private val policyManager: PolicyManager = mockk {
        every { getEffectiveSendPolicy() } answers { mutableEffectiveSendPolicyFlow.value }
        every { getEffectiveSendPolicyFlow() } returns mutableEffectiveSendPolicyFlow
    }

    private val networkConnectionManager: NetworkConnectionManager = mockk {
        every { isNetworkConnected } returns true
    }
    private val mutableSnackbarDataFlow: MutableSharedFlow<BitwardenSnackbarData> =
        bufferedMutableSharedFlow()
    private val snackbarRelayManager: SnackbarRelayManager<SnackbarRelay> = mockk {
        every {
            getSnackbarDataFlow(relay = any(), relays = anyVararg())
        } returns mutableSnackbarDataFlow
    }
    private val mutableUpgradedToPremiumCardEligibleFlow = MutableStateFlow(false)
    private val mutablePremiumTrialStateFlow =
        MutableStateFlow<PremiumTrialState>(PremiumTrialState.None)
    private val premiumStateManager: PremiumStateManager = mockk(relaxed = true) {
        every {
            isUpgradedToPremiumCardEligibleFlow
        } returns mutableUpgradedToPremiumCardEligibleFlow
    }
    private val premiumTrialManager: PremiumTrialManager = mockk {
        every { premiumTrialStateFlow } returns mutablePremiumTrialStateFlow
    }

    @BeforeEach
    fun setup() {
        mockkStatic(SendData::toViewState)
    }

    @AfterEach
    fun tearDown() {
        unmockkStatic(SendData::toViewState)
    }

    @Test
    fun `initial state should be Empty`() {
        val viewModel = createViewModel()
        assertEquals(DEFAULT_STATE, viewModel.stateFlow.value)
    }

    @Test
    fun `AboutSendClick should emit NavigateToAboutSend`() = runTest {
        val viewModel = createViewModel()
        viewModel.eventFlow.test {
            viewModel.trySendAction(SendAction.AboutSendClick)
            assertEquals(SendEvent.NavigateToAboutSend, awaitItem())
        }
    }

    @Test
    fun `AddSendClick should display SelectSendAddType dialog`() {
        val viewModel = createViewModel()
        viewModel.trySendAction(SendAction.AddSendClick)
        assertEquals(
            DEFAULT_STATE.copy(dialogState = SendState.DialogState.SelectSendAddType),
            viewModel.stateFlow.value,
        )
    }

    @Test
    fun `AddSendClick should still display SelectSendAddType dialog when both types are allowed`() {
        mutableEffectiveSendPolicyFlow.value = DEFAULT_EFFECTIVE_SEND_POLICY.copy(
            allowedSendTypes = listOf(SendTypeJson.TEXT, SendTypeJson.FILE),
        )
        val viewModel = createViewModel()
        viewModel.trySendAction(SendAction.AddSendClick)
        assertEquals(
            DEFAULT_STATE.copy(dialogState = SendState.DialogState.SelectSendAddType),
            viewModel.stateFlow.value,
        )
    }

    @Test
    fun `AddSendClick should skip the type dialog when only text sends are allowed`() = runTest {
        mutableEffectiveSendPolicyFlow.value = DEFAULT_EFFECTIVE_SEND_POLICY.copy(
            allowedSendTypes = listOf(SendTypeJson.TEXT),
        )
        val viewModel = createViewModel()
        viewModel.eventFlow.test {
            viewModel.trySendAction(SendAction.AddSendClick)
            assertEquals(SendEvent.NavigateNewSend(sendType = SendItemType.TEXT), awaitItem())
        }
        assertEquals(
            DEFAULT_STATE.copy(singleAllowedSendType = SendItemType.TEXT),
            viewModel.stateFlow.value,
        )
    }

    @Test
    fun `AddSendClick should require premium when only file sends are allowed`() {
        mutableEffectiveSendPolicyFlow.value = DEFAULT_EFFECTIVE_SEND_POLICY.copy(
            allowedSendTypes = listOf(SendTypeJson.FILE),
        )
        mutableUserStateFlow.value = DEFAULT_USER_STATE.copy(
            accounts = listOf(DEFAULT_USER_ACCOUNT_STATE.copy(isPremium = false)),
        )
        val viewModel = createViewModel()

        viewModel.trySendAction(SendAction.AddSendClick)

        assertEquals(
            DEFAULT_STATE.copy(
                dialogState = SendState.DialogState.FileTypeRequiresPremium(
                    isInAppUpgradeAvailable = false,
                ),
                singleAllowedSendType = SendItemType.FILE,
            ),
            viewModel.stateFlow.value,
        )
    }

    @Test
    fun `AddSendClick should warn when only file sends are allowed and sends are disabled`() {
        mutableEffectiveSendPolicyFlow.value = DEFAULT_EFFECTIVE_SEND_POLICY.copy(
            allowedSendTypes = listOf(SendTypeJson.FILE),
            disableSend = true,
        )
        val viewModel = createViewModel()

        viewModel.trySendAction(SendAction.AddSendClick)

        assertEquals(
            DEFAULT_STATE.copy(
                dialogState = SendState.DialogState.Error(
                    title = null,
                    message = BitwardenString.send_disabled_warning.asText(),
                ),
                policyDisablesSend = true,
                singleAllowedSendType = SendItemType.FILE,
            ),
            viewModel.stateFlow.value,
        )
    }

    @Test
    fun `policyDisablesSend should update when the effective send policy disables sends`() =
        runTest {
            val viewModel = createViewModel()

            viewModel.stateFlow.test {
                assertEquals(DEFAULT_STATE, awaitItem())

                // While the send controls flag is disabled this is driven by the legacy
                // disable-send policy, which must continue to surface the policy warning.
                mutableEffectiveSendPolicyFlow.value =
                    DEFAULT_EFFECTIVE_SEND_POLICY.copy(disableSend = true)

                assertEquals(DEFAULT_STATE.copy(policyDisablesSend = true), awaitItem())
            }
        }

    @Test
    fun `state should update when the allowed send types change while the screen is open`() =
        runTest {
            val viewModel = createViewModel()

            viewModel.stateFlow.test {
                assertEquals(DEFAULT_STATE, awaitItem())

                mutableEffectiveSendPolicyFlow.value = DEFAULT_EFFECTIVE_SEND_POLICY.copy(
                    allowedSendTypes = listOf(SendTypeJson.FILE),
                )

                assertEquals(
                    DEFAULT_STATE.copy(singleAllowedSendType = SendItemType.FILE),
                    awaitItem(),
                )
            }
        }

    @Test
    fun `AddSendSelected with text type should emit NavigateNewSend`() = runTest {
        val viewModel = createViewModel()
        val sendType = SendItemType.TEXT
        viewModel.eventFlow.test {
            viewModel.trySendAction(SendAction.AddSendSelected(sendType = sendType))
            assertEquals(SendEvent.NavigateNewSend(sendType = sendType), awaitItem())
        }
    }

    @Test
    fun `AddSendSelected with file type and disabled send policy should display warning dialog`() {
        mutableEffectiveSendPolicyFlow.value =
            DEFAULT_EFFECTIVE_SEND_POLICY.copy(disableSend = true)
        val state = DEFAULT_STATE.copy(policyDisablesSend = true)
        val viewModel = createViewModel(state = state)
        viewModel.trySendAction(SendAction.AddSendSelected(sendType = SendItemType.FILE))
        assertEquals(
            state.copy(
                dialogState = SendState.DialogState.Error(
                    title = null,
                    message = BitwardenString.send_disabled_warning.asText(),
                ),
            ),
            viewModel.stateFlow.value,
        )
    }

    @Test
    fun `AddSendSelected file without Premium and upgrade unavailable shows premium dialog`() {
        every { premiumStateManager.isInAppUpgradeAvailable() } returns false
        val state = DEFAULT_STATE.copy(isPremiumUser = false, policyDisablesSend = false)
        val viewModel = createViewModel(state = state)
        viewModel.trySendAction(SendAction.AddSendSelected(sendType = SendItemType.FILE))
        assertEquals(
            state.copy(
                dialogState = SendState.DialogState.FileTypeRequiresPremium(
                    isInAppUpgradeAvailable = false,
                ),
            ),
            viewModel.stateFlow.value,
        )
    }

    @Test
    fun `AddSendSelected file without Premium with upgrade available shows premium dialog`() {
        every { premiumStateManager.isInAppUpgradeAvailable() } returns true
        val state = DEFAULT_STATE.copy(isPremiumUser = false, policyDisablesSend = false)
        val viewModel = createViewModel(state = state)
        viewModel.trySendAction(SendAction.AddSendSelected(sendType = SendItemType.FILE))
        assertEquals(
            state.copy(
                dialogState = SendState.DialogState.FileTypeRequiresPremium(
                    isInAppUpgradeAvailable = true,
                ),
            ),
            viewModel.stateFlow.value,
        )
    }

    @Test
    fun `UpgradeToPremiumClick with in-app upgrade available should emit NavigateToPlanModal`() =
        runTest {
            every { premiumStateManager.isInAppUpgradeAvailable() } returns true
            val state = DEFAULT_STATE.copy(
                dialogState = SendState.DialogState.FileTypeRequiresPremium(
                    isInAppUpgradeAvailable = true,
                ),
            )
            val viewModel = createViewModel(state = state)
            viewModel.eventFlow.test {
                viewModel.trySendAction(SendAction.UpgradeToPremiumClick)
                assertEquals(SendEvent.NavigateToPlanModal, awaitItem())
            }
            assertEquals(state.copy(dialogState = null), viewModel.stateFlow.value)
        }

    @Test
    fun `UpgradeToPremiumClick without in-app upgrade should emit NavigateToUrl to web vault`() =
        runTest {
            every { premiumStateManager.isInAppUpgradeAvailable() } returns false
            val url = "https://vault.bitwarden.com/#/settings/subscription/premium" +
                "?callToAction=upgradeToPremium"
            every { premiumStateManager.webVaultUpgradeToPremiumUrl } returns url
            val state = DEFAULT_STATE.copy(
                dialogState = SendState.DialogState.FileTypeRequiresPremium(
                    isInAppUpgradeAvailable = false,
                ),
            )
            val viewModel = createViewModel(state = state)
            viewModel.eventFlow.test {
                viewModel.trySendAction(SendAction.UpgradeToPremiumClick)
                assertEquals(
                    SendEvent.NavigateToUrl(url = url),
                    awaitItem(),
                )
            }
            assertEquals(state.copy(dialogState = null), viewModel.stateFlow.value)
        }

    @Test
    fun `AddSendSelected with file type should emit NavigateNewSend`() = runTest {
        val state = DEFAULT_STATE.copy(isPremiumUser = true, policyDisablesSend = false)
        mutableUserStateFlow.value = PREMIUM_USER_STATE
        val viewModel = createViewModel(state = state)
        val sendType = SendItemType.FILE
        viewModel.eventFlow.test {
            viewModel.trySendAction(SendAction.AddSendSelected(sendType = sendType))
            assertEquals(SendEvent.NavigateNewSend(sendType = sendType), awaitItem())
        }
    }

    @Test
    fun `LockClick should lock the vault`() {
        val viewModel = createViewModel()
        every { vaultRepo.lockVaultForCurrentUser(any()) } just runs

        viewModel.trySendAction(SendAction.LockClick)

        verify {
            vaultRepo.lockVaultForCurrentUser(isUserInitiated = true)
        }
    }

    @Test
    fun `RefreshClick should call sync`() {
        val viewModel = createViewModel()
        every { vaultRepo.sync(forced = true) } just runs

        viewModel.trySendAction(SendAction.RefreshClick)

        verify {
            vaultRepo.sync(forced = true)
        }
    }

    @Test
    fun `SearchClick should emit NavigateToSearch`() = runTest {
        val viewModel = createViewModel()
        viewModel.eventFlow.test {
            viewModel.trySendAction(SendAction.SearchClick)
            assertEquals(SendEvent.NavigateToSearch, awaitItem())
        }
    }

    @Test
    fun `DeleteSendClick with deleteSend error should display error dialog`() = runTest {
        val sendId = "sendId1234"
        val sendItem = mockk<SendState.ViewState.Content.SendItem> {
            every { id } returns sendId
        }
        val error = Throwable("Oops")
        coEvery { vaultRepo.deleteSend(sendId) } returns DeleteSendResult.Error(error = error)

        val viewModel = createViewModel()
        viewModel.stateFlow.test {
            assertEquals(DEFAULT_STATE, awaitItem())
            viewModel.trySendAction(SendAction.DeleteSendClick(sendItem))
            assertEquals(
                DEFAULT_STATE.copy(
                    dialogState = SendState.DialogState.Loading(BitwardenString.deleting.asText()),
                ),
                awaitItem(),
            )
            assertEquals(
                DEFAULT_STATE.copy(
                    dialogState = SendState.DialogState.Error(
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
    fun `DeleteSendClick with deleteSend error with message should display error message`() =
        runTest {
            val sendId = "sendId1234"
            val sendItem = mockk<SendState.ViewState.Content.SendItem> {
                every { id } returns sendId
            }
            val errorMessage = "User-friendly error"
            val error = Throwable("Oops")
            coEvery {
                vaultRepo.deleteSend(sendId)
            } returns DeleteSendResult.Error(errorMessage = errorMessage, error = error)

            val viewModel = createViewModel()
            viewModel.stateFlow.test {
                assertEquals(DEFAULT_STATE, awaitItem())
                viewModel.trySendAction(SendAction.DeleteSendClick(sendItem))
                assertEquals(
                    DEFAULT_STATE.copy(
                        dialogState = SendState.DialogState.Loading(
                            BitwardenString.deleting.asText(),
                        ),
                    ),
                    awaitItem(),
                )
                assertEquals(
                    DEFAULT_STATE.copy(
                        dialogState = SendState.DialogState.Error(
                            title = BitwardenString.an_error_has_occurred.asText(),
                            message = errorMessage.asText(),
                            throwable = error,
                        ),
                    ),
                    awaitItem(),
                )
            }
        }

    @Test
    fun `DeleteSendClick with deleteSend success should emit ShowSnackbar`() = runTest {
        val sendId = "sendId1234"
        val sendItem = mockk<SendState.ViewState.Content.SendItem> {
            every { id } returns sendId
        }
        coEvery { vaultRepo.deleteSend(sendId) } returns DeleteSendResult.Success

        val viewModel = createViewModel()
        viewModel.eventFlow.test {
            viewModel.trySendAction(SendAction.DeleteSendClick(sendItem))
            assertEquals(SendEvent.ShowSnackbar(BitwardenString.send_deleted.asText()), awaitItem())
        }
    }

    @Test
    fun `RemovePasswordClick with removePasswordSend error should display error dialog`() =
        runTest {
            val sendId = "sendId1234"
            val sendItem = mockk<SendState.ViewState.Content.SendItem> {
                every { id } returns sendId
            }
            coEvery {
                vaultRepo.removePasswordSend(sendId)
            } returns RemovePasswordSendResult.Error(errorMessage = null, error = null)

            val viewModel = createViewModel()
            viewModel.stateFlow.test {
                assertEquals(DEFAULT_STATE, awaitItem())
                viewModel.trySendAction(SendAction.RemovePasswordClick(sendItem))
                assertEquals(
                    DEFAULT_STATE.copy(
                        dialogState = SendState.DialogState.Loading(
                            message = BitwardenString.removing_send_password.asText(),
                        ),
                    ),
                    awaitItem(),
                )
                assertEquals(
                    DEFAULT_STATE.copy(
                        dialogState = SendState.DialogState.Error(
                            title = BitwardenString.an_error_has_occurred.asText(),
                            message = BitwardenString.generic_error_message.asText(),
                        ),
                    ),
                    awaitItem(),
                )
            }
        }

    @Test
    fun `RemovePasswordClick with removePasswordSend success should emit ShowSnackbar`() = runTest {
        val sendId = "sendId1234"
        val sendItem = mockk<SendState.ViewState.Content.SendItem> {
            every { id } returns sendId
        }
        coEvery {
            vaultRepo.removePasswordSend(sendId)
        } returns RemovePasswordSendResult.Success(mockk())

        val viewModel = createViewModel()
        viewModel.eventFlow.test {
            viewModel.trySendAction(SendAction.RemovePasswordClick(sendItem))
            assertEquals(
                SendEvent.ShowSnackbar(
                    BitwardenString.password_removed.asText(),
                ),
                awaitItem(),
            )
        }
    }

    @Test
    fun `SyncClick should call sync`() {
        val viewModel = createViewModel()
        every { vaultRepo.sync(forced = true) } just runs

        viewModel.trySendAction(SendAction.SyncClick)

        assertEquals(
            DEFAULT_STATE.copy(
                dialogState = SendState.DialogState.Loading(BitwardenString.syncing.asText()),
            ),
            viewModel.stateFlow.value,
        )
        verify {
            vaultRepo.sync(forced = true)
        }
    }

    @Test
    fun `on SyncClick should show the no network dialog if no connection is available`() {
        val viewModel = createViewModel()
        every {
            networkConnectionManager.isNetworkConnected
        } returns false
        viewModel.trySendAction(SendAction.SyncClick)
        assertEquals(
            DEFAULT_STATE.copy(
                dialogState = SendState.DialogState.Error(
                    BitwardenString.internet_connection_required_title.asText(),
                    BitwardenString.internet_connection_required_message.asText(),
                ),
            ),
            viewModel.stateFlow.value,
        )
        verify(exactly = 0) {
            vaultRepo.sync(forced = true)
        }
    }

    @Test
    fun `CopyClick should call setText on the ClipboardManager`() = runTest {
        val viewModel = createViewModel()
        val testUrl = "www.test.com/"
        val sendItem = mockk<SendState.ViewState.Content.SendItem> {
            every { shareUrl } returns testUrl
        }
        viewModel.trySendAction(SendAction.CopyClick(sendItem))
        verify(exactly = 1) {
            clipboardManager.setText(
                text = testUrl,
                toastDescriptorOverride = BitwardenString.send_link.asText(),
            )
        }
    }

    @Test
    fun `SendClick should emit NavigateToViewSend`() = runTest {
        val sendId = "sendId1234"
        val sendItem = mockk<SendState.ViewState.Content.SendItem> {
            every { id } returns sendId
            every { type } returns SendState.ViewState.Content.SendItem.Type.FILE
        }
        val viewModel = createViewModel()

        viewModel.eventFlow.test {
            viewModel.trySendAction(SendAction.SendClick(sendItem))
            assertEquals(
                SendEvent.NavigateToViewSend(sendId = sendId, sendType = SendItemType.FILE),
                awaitItem(),
            )
        }
    }

    @Test
    fun `EditClick with file type should emit NavigateToAddEditSend`() = runTest {
        val sendId = "sendId1234"
        val sendItem = mockk<SendState.ViewState.Content.SendItem> {
            every { id } returns sendId
            every { type } returns SendState.ViewState.Content.SendItem.Type.FILE
        }
        val viewModel = createViewModel()

        viewModel.eventFlow.test {
            viewModel.trySendAction(SendAction.EditClick(sendItem = sendItem))
            assertEquals(
                SendEvent.NavigateToEditSend(sendId = sendId, sendType = SendItemType.FILE),
                awaitItem(),
            )
        }
    }

    @Test
    fun `EditClick with text type should emit NavigateToAddEditSend`() = runTest {
        val sendId = "sendId1234"
        val sendItem = mockk<SendState.ViewState.Content.SendItem> {
            every { id } returns sendId
            every { type } returns SendState.ViewState.Content.SendItem.Type.TEXT
        }
        val viewModel = createViewModel()

        viewModel.eventFlow.test {
            viewModel.trySendAction(SendAction.EditClick(sendItem = sendItem))
            assertEquals(
                SendEvent.NavigateToEditSend(sendId = sendId, sendType = SendItemType.TEXT),
                awaitItem(),
            )
        }
    }

    @Test
    fun `ViewClick should emit NavigateToViewSend`() = runTest {
        val sendId = "sendId1234"
        val sendItem = mockk<SendState.ViewState.Content.SendItem> {
            every { id } returns sendId
            every { type } returns SendState.ViewState.Content.SendItem.Type.TEXT
        }
        val viewModel = createViewModel()

        viewModel.eventFlow.test {
            viewModel.trySendAction(SendAction.ViewClick(sendItem))
            assertEquals(
                SendEvent.NavigateToViewSend(sendId = sendId, sendType = SendItemType.TEXT),
                awaitItem(),
            )
        }
    }

    @Test
    fun `ShareClick should emit ShowShareSheet`() = runTest {
        val viewModel = createViewModel()
        val testUrl = "www.test.com"
        val sendItem = mockk<SendState.ViewState.Content.SendItem> {
            every { shareUrl } returns testUrl
        }
        viewModel.eventFlow.test {
            viewModel.trySendAction(SendAction.ShareClick(sendItem))
            assertEquals(SendEvent.ShowShareSheet(testUrl), awaitItem())
        }
    }

    @Test
    fun `FileTypeClick should emit NavigateToFileSends`() = runTest {
        val viewModel = createViewModel()
        viewModel.eventFlow.test {
            viewModel.trySendAction(SendAction.FileTypeClick)
            assertEquals(SendEvent.NavigateToFileSends, awaitItem())
        }
    }

    @Test
    fun `TextTypeClick should emit NavigateToTextSends`() = runTest {
        val viewModel = createViewModel()
        viewModel.eventFlow.test {
            viewModel.trySendAction(SendAction.TextTypeClick)
            assertEquals(SendEvent.NavigateToTextSends, awaitItem())
        }
    }

    @Test
    fun `DismissDialog should clear the dialogState`() = runTest {
        val initialState = DEFAULT_STATE.copy(
            dialogState = SendState.DialogState.Error(
                title = null,
                message = "Test".asText(),
            ),
        )
        val viewModel = createViewModel(initialState)

        viewModel.trySendAction(SendAction.DismissDialog)
        assertEquals(initialState.copy(dialogState = null), viewModel.stateFlow.value)
    }

    @Suppress("MaxLineLength")
    @Test
    fun `VaultRepository SendData Error should update view state to Error when there is no data`() =
        runTest {
            val dialogState = SendState.DialogState.Loading(BitwardenString.syncing.asText())
            val viewModel = createViewModel(state = DEFAULT_STATE.copy(dialogState = dialogState))

            viewModel.eventFlow.test {
                mutableSendDataFlow.value = DataState.Error(Throwable("Fail"))
            }

            assertEquals(
                DEFAULT_STATE.copy(
                    viewState = SendState.ViewState.Error(
                        message = BitwardenString.generic_error_message.asText(),
                    ),
                    dialogState = null,
                    isRefreshing = false,
                ),
                viewModel.stateFlow.value,
            )
        }

    @Suppress("MaxLineLength")
    @Test
    fun `VaultRepository SendData Error should update view state to data view state when there is data`() =
        runTest {
            val dialogState = SendState.DialogState.Loading(BitwardenString.syncing.asText())
            val viewModel = createViewModel(state = DEFAULT_STATE.copy(dialogState = dialogState))
            val viewState = mockk<SendState.ViewState.Content>()
            val sendData = mockk<SendData> {
                every {
                    toViewState(
                        baseWebSendUrl = Environment.Prod.Us.baseWebSendUrl,
                        policyDisablesRemovePassword = false,
                    )
                } returns viewState
            }

            viewModel.eventFlow.test {
                mutableSendDataFlow.value = DataState.Error(
                    error = Throwable("Fail"),
                    data = sendData,
                )
            }

            assertEquals(
                DEFAULT_STATE.copy(
                    viewState = viewState,
                    dialogState = null,
                    isRefreshing = false,
                ),
                viewModel.stateFlow.value,
            )
        }

    @Test
    fun `VaultRepository SendData Loaded should update view state`() = runTest {
        val dialogState = SendState.DialogState.Loading(BitwardenString.syncing.asText())
        val viewModel = createViewModel(state = DEFAULT_STATE.copy(dialogState = dialogState))
        val viewState = mockk<SendState.ViewState.Content>()
        val sendData = mockk<SendData> {
            every {
                toViewState(
                    baseWebSendUrl = Environment.Prod.Us.baseWebSendUrl,
                    policyDisablesRemovePassword = false,
                )
            } returns viewState
        }

        viewModel.eventFlow.test {
            mutableSendDataFlow.value = DataState.Loaded(sendData)
        }

        assertEquals(
            DEFAULT_STATE.copy(
                viewState = viewState,
                dialogState = null,
                isRefreshing = false,
            ),
            viewModel.stateFlow.value,
        )
    }

    @Test
    fun `VaultRepository SendData Loading should update view state to Loading`() {
        val dialogState = SendState.DialogState.Loading(BitwardenString.syncing.asText())
        val viewModel = createViewModel(state = DEFAULT_STATE.copy(dialogState = dialogState))

        mutableSendDataFlow.value = DataState.Loading

        assertEquals(
            DEFAULT_STATE.copy(viewState = SendState.ViewState.Loading, dialogState = dialogState),
            viewModel.stateFlow.value,
        )
    }

    @Suppress("MaxLineLength")
    @Test
    fun `VaultRepository SendData NoNetwork should update view state to Empty when there is no data`() =
        runTest {
            val dialogState = SendState.DialogState.Loading(BitwardenString.syncing.asText())
            val viewModel = createViewModel(state = DEFAULT_STATE.copy(dialogState = dialogState))

            viewModel.eventFlow.test {
                mutableSendDataFlow.value = DataState.NoNetwork()
            }

            assertEquals(
                DEFAULT_STATE.copy(
                    viewState = SendState.ViewState.Empty,
                    dialogState = null,
                    isRefreshing = false,
                ),
                viewModel.stateFlow.value,
            )
        }

    @Test
    fun `send policy update should rebuild the view state`() {
        val viewState = mockk<SendState.ViewState.Content>()
        val restrictedViewState = mockk<SendState.ViewState.Content>()
        val sendData = mockk<SendData> {
            every {
                toViewState(
                    baseWebSendUrl = Environment.Prod.Us.baseWebSendUrl,
                    policyDisablesRemovePassword = false,
                )
            } returns viewState
            every {
                toViewState(
                    baseWebSendUrl = Environment.Prod.Us.baseWebSendUrl,
                    policyDisablesRemovePassword = true,
                )
            } returns restrictedViewState
        }
        mutableSendDataFlow.value = DataState.Loaded(sendData)
        val viewModel = createViewModel()
        assertEquals(DEFAULT_STATE.copy(viewState = viewState), viewModel.stateFlow.value)

        mutableEffectiveSendPolicyFlow.value = DEFAULT_EFFECTIVE_SEND_POLICY.copy(
            whoCanAccess = SendAccessTypeJson.PASSWORD_PROTECTED,
        )

        assertEquals(
            DEFAULT_STATE.copy(
                viewState = restrictedViewState,
                policyDisablesRemovePassword = true,
            ),
            viewModel.stateFlow.value,
        )
    }

    @Test
    fun `VaultRepository SendData Pending should update view state`() {
        val dialogState = SendState.DialogState.Loading(BitwardenString.syncing.asText())
        val viewModel = createViewModel(state = DEFAULT_STATE.copy(dialogState = dialogState))
        val viewState = mockk<SendState.ViewState.Content>()
        val sendData = mockk<SendData> {
            every {
                toViewState(
                    baseWebSendUrl = Environment.Prod.Us.baseWebSendUrl,
                    policyDisablesRemovePassword = false,
                )
            } returns viewState
        }

        mutableSendDataFlow.value = DataState.Pending(sendData)

        assertEquals(
            DEFAULT_STATE.copy(viewState = viewState, dialogState = dialogState),
            viewModel.stateFlow.value,
        )
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    @Test
    fun `RefreshPull should call vault repository sync`() = runTest {
        every { vaultRepo.sync(forced = false) } just runs
        val viewModel = createViewModel()

        viewModel.trySendAction(SendAction.RefreshPull)
        advanceTimeBy(300.milliseconds)
        verify(exactly = 1) {
            vaultRepo.sync(forced = false)
        }
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    @Test
    fun `RefreshPull should show network error if no internet connection`() = runTest {
        val viewModel = createViewModel()
        every {
            networkConnectionManager.isNetworkConnected
        } returns false

        viewModel.trySendAction(SendAction.RefreshPull)
        advanceTimeBy(300.milliseconds)
        assertEquals(
            DEFAULT_STATE.copy(
                isRefreshing = false,
                dialogState = SendState.DialogState.Error(
                    BitwardenString.internet_connection_required_title.asText(),
                    BitwardenString.internet_connection_required_message.asText(),
                ),
            ),
            viewModel.stateFlow.value,
        )
        verify(exactly = 0) {
            vaultRepo.sync(forced = false)
        }
    }

    @Test
    fun `PullToRefreshEnableReceive should update isPullToRefreshEnabled`() = runTest {
        val viewModel = createViewModel()

        viewModel.trySendAction(
            SendAction.Internal.PullToRefreshEnableReceive(isPullToRefreshEnabled = true),
        )

        assertEquals(
            DEFAULT_STATE.copy(isPullToRefreshSettingEnabled = true),
            viewModel.stateFlow.value,
        )
    }

    @Test
    fun `UserStateReceive should update isPremiumUser`() = runTest {
        val viewModel = createViewModel()
        viewModel.stateFlow.test {
            assertEquals(DEFAULT_STATE, awaitItem())
            viewModel.trySendAction(SendAction.Internal.UserStateReceive(PREMIUM_USER_STATE))
            assertEquals(DEFAULT_STATE.copy(isPremiumUser = true), awaitItem())
            viewModel.trySendAction(SendAction.Internal.UserStateReceive(DEFAULT_USER_STATE))
            assertEquals(DEFAULT_STATE.copy(isPremiumUser = false), awaitItem())
        }
    }

    @Test
    fun `SnackbarDataReceive should update emit ShowSnackbar`() = runTest {
        val viewModel = createViewModel()
        val snackbarData = BitwardenSnackbarData(message = "Test".asText())
        viewModel.eventFlow.test {
            mutableSnackbarDataFlow.tryEmit(snackbarData)
            assertEquals(SendEvent.ShowSnackbar(data = snackbarData), awaitItem())
        }
    }

    @Test
    fun `premiumTrialStateFlow updates should update isPremiumTrialActive`() = runTest {
        val viewModel = createViewModel()
        viewModel.stateFlow.test {
            assertEquals(DEFAULT_STATE, awaitItem())

            mutablePremiumTrialStateFlow.value = PremiumTrialState.Active(
                endDate = Instant.parse("2023-11-26T12:00:00Z"),
                daysRemaining = 30,
            )
            assertEquals(DEFAULT_STATE.copy(isPremiumTrialActive = true), awaitItem())

            mutablePremiumTrialStateFlow.value = PremiumTrialState.Ended(
                endDate = Instant.parse("2023-11-26T12:00:00Z"),
            )
            assertEquals(DEFAULT_STATE, awaitItem())
        }
    }

    @Test
    fun `Upgraded to Premium card eligibility flow updates state`() = runTest {
        val viewModel = createViewModel()
        viewModel.stateFlow.test {
            assertEquals(DEFAULT_STATE, awaitItem())
            mutableUpgradedToPremiumCardEligibleFlow.value = true
            assertEquals(
                DEFAULT_STATE.copy(isUpgradedToPremiumCardEligible = true),
                awaitItem(),
            )
        }
    }

    @Test
    fun `UpgradedToPremiumCardClick dismisses card and emits NavigateToUrl`() = runTest {
        val viewModel = createViewModel()
        viewModel.eventFlow.test {
            viewModel.trySendAction(SendAction.UpgradedToPremiumCardClick)
            assertEquals(
                SendEvent.NavigateToUrl(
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
    fun `UpgradedToPremiumCardDismiss dismisses card without navigating`() = runTest {
        val viewModel = createViewModel()
        viewModel.trySendAction(SendAction.UpgradedToPremiumCardDismiss)
        verify(exactly = 1) {
            premiumStateManager.dismissUpgradedToPremiumCard()
        }
    }

    @Suppress("LongParameterList")
    private fun createViewModel(
        state: SendState? = null,
        bitwardenClipboardManager: BitwardenClipboardManager = clipboardManager,
        authRepository: AuthRepository = authRepo,
        environmentRepository: EnvironmentRepository = environmentRepo,
        settingsRepository: SettingsRepository = settingsRepo,
        vaultRepository: VaultRepository = vaultRepo,
        policyManager: PolicyManager = this.policyManager,
    ): SendViewModel = SendViewModel(
        savedStateHandle = SavedStateHandle().apply {
            set("state", state)
        },
        clipboardManager = bitwardenClipboardManager,
        authRepo = authRepository,
        environmentRepo = environmentRepository,
        settingsRepo = settingsRepository,
        vaultRepo = vaultRepository,
        policyManager = policyManager,
        networkConnectionManager = networkConnectionManager,
        snackbarRelayManager = snackbarRelayManager,
        premiumStateManager = premiumStateManager,
        premiumTrialManager = premiumTrialManager,
    )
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
)

private val DEFAULT_EFFECTIVE_SEND_POLICY = EffectiveSendPolicy(
    allowedDomains = null,
    allowedSendTypes = null,
    deletionHours = null,
    disableHideEmail = false,
    disableSend = false,
    whoCanAccess = null,
)

private val DEFAULT_USER_ACCOUNT_STATE = UserState.Account(
    userId = "user_id_1",
    name = "Bit",
    email = "bitwarden@gmail.com",
    avatarColorHex = "#ff00ff",
    environment = Environment.Prod.Us,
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
    onboardingStatus = OnboardingStatus.COMPLETE,
    firstTimeState = FirstTimeState(showImportLoginsCard = true),
    isExportable = true,
    creationDate = null,
)

private val DEFAULT_USER_STATE = UserState(
    activeUserId = "user_id_1",
    accounts = listOf(DEFAULT_USER_ACCOUNT_STATE),
)

private val PREMIUM_USER_STATE = UserState(
    activeUserId = "user_id_1",
    accounts = listOf(DEFAULT_USER_ACCOUNT_STATE.copy(isPremium = true)),
)
