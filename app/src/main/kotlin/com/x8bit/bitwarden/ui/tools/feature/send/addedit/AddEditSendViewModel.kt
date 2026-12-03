package com.x8bit.bitwarden.ui.tools.feature.send.addedit

import android.net.Uri
import android.os.Parcelable
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.viewModelScope
import com.bitwarden.core.data.manager.model.FlagKey
import com.bitwarden.core.data.repository.model.DataState
import com.bitwarden.core.data.repository.util.takeUntilLoaded
import com.bitwarden.data.repository.util.baseWebSendUrl
import com.bitwarden.data.repository.util.baseWebVaultUrlOrDefault
import com.bitwarden.network.model.SendAccessTypeJson
import com.bitwarden.network.model.SendTypeJson
import com.bitwarden.send.SendView
import com.bitwarden.ui.platform.base.BackgroundEvent
import com.bitwarden.ui.platform.base.BaseViewModel
import com.bitwarden.ui.platform.base.util.isValidEmail
import com.bitwarden.ui.platform.components.snackbar.model.BitwardenSnackbarData
import com.bitwarden.ui.platform.manager.snackbar.SnackbarRelayManager
import com.bitwarden.ui.platform.model.FileData
import com.bitwarden.ui.platform.resource.BitwardenString
import com.bitwarden.ui.util.Text
import com.bitwarden.ui.util.asText
import com.bitwarden.ui.util.concat
import com.x8bit.bitwarden.data.auth.repository.AuthRepository
import com.x8bit.bitwarden.data.billing.manager.PremiumStateManager
import com.x8bit.bitwarden.data.platform.manager.FeatureFlagManager
import com.x8bit.bitwarden.data.platform.manager.PolicyManager
import com.x8bit.bitwarden.data.platform.manager.SpecialCircumstanceManager
import com.x8bit.bitwarden.data.platform.manager.clipboard.BitwardenClipboardManager
import com.x8bit.bitwarden.data.platform.manager.model.EffectiveSendPolicy
import com.x8bit.bitwarden.data.platform.manager.network.NetworkConnectionManager
import com.x8bit.bitwarden.data.platform.repository.EnvironmentRepository
import com.x8bit.bitwarden.data.tools.generator.repository.GeneratorRepository
import com.x8bit.bitwarden.data.tools.generator.repository.model.GeneratorResult
import com.x8bit.bitwarden.data.vault.repository.VaultRepository
import com.x8bit.bitwarden.data.vault.repository.model.CreateSendResult
import com.x8bit.bitwarden.data.vault.repository.model.DeleteSendResult
import com.x8bit.bitwarden.data.vault.repository.model.RemovePasswordSendResult
import com.x8bit.bitwarden.data.vault.repository.model.UpdateSendResult
import com.x8bit.bitwarden.ui.platform.feature.vaultunlocked.VaultUnlockedGraph
import com.x8bit.bitwarden.ui.platform.model.SnackbarRelay
import com.x8bit.bitwarden.ui.tools.feature.generator.model.GeneratorMode
import com.x8bit.bitwarden.ui.tools.feature.send.addedit.model.AddEditSendType
import com.x8bit.bitwarden.ui.tools.feature.send.addedit.model.AuthEmail
import com.x8bit.bitwarden.ui.tools.feature.send.addedit.model.SendAuth
import com.x8bit.bitwarden.ui.tools.feature.send.addedit.util.DEFAULT_DELETION_HOURS
import com.x8bit.bitwarden.ui.tools.feature.send.addedit.util.shouldFinishOnComplete
import com.x8bit.bitwarden.ui.tools.feature.send.addedit.util.toAddEditViewState
import com.x8bit.bitwarden.ui.tools.feature.send.addedit.util.toEnforcedSendAuth
import com.x8bit.bitwarden.ui.tools.feature.send.addedit.util.toSendName
import com.x8bit.bitwarden.ui.tools.feature.send.addedit.util.toSendType
import com.x8bit.bitwarden.ui.tools.feature.send.addedit.util.toSendView
import com.x8bit.bitwarden.ui.tools.feature.send.model.SendItemType
import com.x8bit.bitwarden.ui.tools.feature.send.util.toSendUrl
import dagger.assisted.Assisted
import dagger.assisted.AssistedFactory
import dagger.assisted.AssistedInject
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.toImmutableList
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.parcelize.IgnoredOnParcel
import kotlinx.parcelize.Parcelize
import java.time.Clock
import java.time.Instant
import java.time.temporal.ChronoUnit

private const val KEY_STATE = "state"

/**
 * The maximum size an upload-able file is allowed to be (100 MiB).
 */
private const val MAX_FILE_SIZE_BYTES: Long = 100 * 1024 * 1024

/**
 * Whether this email address belongs to one of [allowedDomains], compared case-insensitively.
 */
private fun String.hasAllowedDomain(allowedDomains: List<String>): Boolean {
    val domain = substringAfterLast(delimiter = '@', missingDelimiterValue = "")
    return allowedDomains.any { it.equals(other = domain, ignoreCase = true) }
}

/**
 * Splits this comma-separated policy value into trimmed, non-blank domains.
 *
 * Returns an empty list when no domain is configured, which includes a value that holds nothing
 * usable such as `","`. An empty result is treated as no restriction rather than as a restriction
 * nothing can satisfy, since the latter would block saving with no way for the user to recover.
 */
private fun String?.splitToDomains(): ImmutableList<String> = this
    ?.split(",")
    ?.map { it.trim() }
    ?.filter { it.isNotBlank() }
    .orEmpty()
    .toImmutableList()

/**
 * Converts this [VaultUnlockedGraph.AddEditSendRoute] into the [AddEditSendType] it represents.
 */
private fun VaultUnlockedGraph.AddEditSendRoute.toAddEditSendType(): AddEditSendType =
    when (modeType) {
        ModeType.ADD -> AddEditSendType.AddItem
        ModeType.COPY -> AddEditSendType.CopyItem(sendItemId = requireNotNull(sendId))
        ModeType.EDIT -> AddEditSendType.EditItem(sendItemId = requireNotNull(sendId))
    }

/**
 * View model for the add/edit send screen.
 */
@Suppress("TooManyFunctions", "LongParameterList", "LargeClass")
@HiltViewModel(assistedFactory = AddEditSendViewModel.Factory::class)
class AddEditSendViewModel @AssistedInject constructor(
    @Assisted route: VaultUnlockedGraph.AddEditSendRoute,
    savedStateHandle: SavedStateHandle,
    authRepo: AuthRepository,
    generatorRepository: GeneratorRepository,
    private val clock: Clock,
    private val clipboardManager: BitwardenClipboardManager,
    private val environmentRepo: EnvironmentRepository,
    private val featureFlagManager: FeatureFlagManager,
    private val specialCircumstanceManager: SpecialCircumstanceManager,
    private val vaultRepo: VaultRepository,
    private val policyManager: PolicyManager,
    private val networkConnectionManager: NetworkConnectionManager,
    private val snackbarRelayManager: SnackbarRelayManager<SnackbarRelay>,
    private val premiumStateManager: PremiumStateManager,
) : BaseViewModel<AddEditSendState, AddEditSendEvent, AddEditSendAction>(
    // We load the state from the savedStateHandle for testing purposes.
    initialState = savedStateHandle[KEY_STATE] ?: run {
        // Check to see if we are navigating here from an external source
        val specialCircumstance = specialCircumstanceManager.specialCircumstance
        val shareSendType = specialCircumstance.toSendType()
        val sendType = route.sendType
        val addEditSendType = route.toAddEditSendType()
        val effectiveSendPolicy = policyManager.getEffectiveSendPolicy()
        val isSendControlsEnabled = featureFlagManager.getFeatureFlag(key = FlagKey.SendControls)

        AddEditSendState(
            sendType = sendType,
            shouldFinishOnComplete = specialCircumstance.shouldFinishOnComplete(),
            isShared = shareSendType != null,
            addEditSendType = addEditSendType,
            viewState = when (addEditSendType) {
                AddEditSendType.AddItem -> AddEditSendState.ViewState.Content(
                    common = AddEditSendState.ViewState.Content.Common(
                        name = specialCircumstance.toSendName().orEmpty(),
                        currentAccessCount = null,
                        maxAccessCount = null,
                        passwordInput = "",
                        noteInput = "",
                        isHideEmailChecked = false,
                        isDeactivateChecked = false,
                        isHideEmailAddressEnabled = !effectiveSendPolicy.disableHideEmail,
                        deletionDate = clock.instant().plus(
                            effectiveSendPolicy
                                .deletionHours
                                ?.takeIf { isSendControlsEnabled }
                                ?.toLong()
                                ?: DEFAULT_DELETION_HOURS,
                            ChronoUnit.HOURS,
                        ),
                        expirationDate = null,
                        sendUrl = null,
                        hasPassword = false,
                        sendAuth = effectiveSendPolicy
                            .whoCanAccess
                            ?.takeIf { isSendControlsEnabled }
                            ?.toEnforcedSendAuth(current = SendAuth.None)
                            ?: SendAuth.None,
                    ),
                    selectedType = shareSendType ?: when (sendType) {
                        SendItemType.FILE -> {
                            AddEditSendState.ViewState.Content.SendType.File(
                                uri = null,
                                name = null,
                                displaySize = null,
                                sizeBytes = null,
                            )
                        }

                        SendItemType.TEXT -> {
                            AddEditSendState.ViewState.Content.SendType.Text(
                                input = "",
                                isHideByDefaultChecked = false,
                            )
                        }
                    },
                )

                // A copy is loaded from the send it is based on, the same way an edit is.
                is AddEditSendType.CopyItem,
                is AddEditSendType.EditItem,
                    -> AddEditSendState.ViewState.Loading
            },
            dialogState = null,
            baseWebSendUrl = environmentRepo.environment.baseWebSendUrl,
            policyDisablesSend = effectiveSendPolicy.disableSend,
            isSendControlsEnabled = isSendControlsEnabled,
            allowedDomains = effectiveSendPolicy.allowedDomains,
            allowedSendTypes = effectiveSendPolicy.allowedSendTypes,
            deletionHours = effectiveSendPolicy.deletionHours,
            whoCanAccess = effectiveSendPolicy.whoCanAccess,
            isPremium = authRepo.userStateFlow.value?.activeAccount?.isPremium == true,
        )
    },
) {
    /**
     * Factory for creating an [AddEditSendViewModel] for a specific
     * [VaultUnlockedGraph.AddEditSendRoute].
     */
    @AssistedFactory
    interface Factory {
        /**
         * Creates an [AddEditSendViewModel] for the given [route].
         */
        fun create(route: VaultUnlockedGraph.AddEditSendRoute): AddEditSendViewModel
    }

    init {
        state
            .sourceSendItemIdOrNull
            ?.let { sendItemId ->
                vaultRepo
                    .getSendStateFlow(sendItemId)
                    // We'll stop getting updates as soon as we get some loaded data.
                    .takeUntilLoaded()
                    .map { AddEditSendAction.Internal.SendDataReceive(it) }
                    .onEach(::sendAction)
                    .launchIn(viewModelScope)
            }

        generatorRepository
            .generatorResultFlow
            .map { result ->
                // Wait until we have a Content screen to update
                mutableStateFlow.first {
                    it.viewState is AddEditSendState.ViewState.Content
                }
                AddEditSendAction.Internal.GeneratorResultReceive(generatorResult = result)
            }
            .onEach(::sendAction)
            .launchIn(viewModelScope)

        // The effective policy itself depends on the feature flag, so both are observed together
        // to keep the derived state consistent whenever either one changes.
        combine(
            policyManager.getEffectiveSendPolicyFlow(),
            featureFlagManager.getFeatureFlagFlow(key = FlagKey.SendControls),
        ) { effectiveSendPolicy, isSendControlsEnabled ->
            AddEditSendAction.Internal.EffectiveSendPolicyReceive(
                effectiveSendPolicy = effectiveSendPolicy,
                isSendControlsEnabled = isSendControlsEnabled,
            )
        }
            .onEach(::sendAction)
            .launchIn(viewModelScope)
    }

    override fun handleAction(action: AddEditSendAction): Unit = when (action) {
        AddEditSendAction.CopyLinkClick -> handleCopyLinkClick()
        AddEditSendAction.DeleteClick -> handleDeleteClick()
        is AddEditSendAction.FileChoose -> handeFileChose(action)
        AddEditSendAction.RemovePasswordClick -> handleRemovePasswordClick()
        AddEditSendAction.ShareLinkClick -> handleShareLinkClick()
        is AddEditSendAction.CloseClick -> handleCloseClick()
        is AddEditSendAction.DeletionDateChange -> handleDeletionDateChange(action)
        AddEditSendAction.DismissDialogClick -> handleDismissDialogClick()
        is AddEditSendAction.SaveClick -> handleSaveClick()
        is AddEditSendAction.ChooseFileClick -> handleChooseFileClick(action)
        is AddEditSendAction.NameChange -> handleNameChange(action)
        is AddEditSendAction.MaxAccessCountChange -> handleMaxAccessCountChange(action)
        is AddEditSendAction.TextChange -> handleTextChange(action)
        is AddEditSendAction.NoteChange -> handleNoteChange(action)
        is AddEditSendAction.HideByDefaultToggle -> handleHideByDefaultToggle(action)
        is AddEditSendAction.DeactivateThisSendToggle -> handleDeactivateThisSendToggle(action)
        is AddEditSendAction.HideMyEmailToggle -> handleHideMyEmailToggle(action)
        is AddEditSendAction.Internal -> handleInternalAction(action)
        is AddEditSendAction.OpenPasswordGeneratorClick -> handleAddEditOpenPasswordGeneratorClick()
        is AddEditSendAction.PasswordCopyClick -> {
            handleCopyClick(password = action.password)
        }

        is AddEditSendAction.AuthTypeSelect -> handleAuthTypeSelect(action)
        is AddEditSendAction.AuthPasswordChange -> handleAuthPasswordChange(action)
        is AddEditSendAction.AuthEmailChange -> handleAuthEmailsChange(action)
        is AddEditSendAction.AuthEmailAdd -> handleAuthEmailsAdd()
        is AddEditSendAction.AuthEmailRemove -> handleAuthEmailsRemove(action)
        AddEditSendAction.UpgradeToPremiumClick -> handleUpgradeToPremiumClick()
    }

    private fun handleInternalAction(action: AddEditSendAction.Internal): Unit = when (action) {
        is AddEditSendAction.Internal.CreateSendResultReceive -> {
            handleCreateSendResultReceive(action)
        }

        is AddEditSendAction.Internal.UpdateSendResultReceive -> {
            handleUpdateSendResultReceive(action)
        }

        is AddEditSendAction.Internal.DeleteSendResultReceive -> {
            handleDeleteSendResultReceive(action)
        }

        is AddEditSendAction.Internal.RemovePasswordResultReceive -> {
            handleRemovePasswordResultReceive(action)
        }

        is AddEditSendAction.Internal.EffectiveSendPolicyReceive -> {
            handleEffectiveSendPolicyReceive(action)
        }

        is AddEditSendAction.Internal.SendDataReceive -> handleSendDataReceive(action)

        is AddEditSendAction.Internal.GeneratorResultReceive -> {
            handleGeneratorResultReceive(action)
        }
    }

    private fun handleCopyClick(password: String) {
        clipboardManager.setText(
            text = password,
            toastDescriptorOverride = BitwardenString.password.asText(),
        )
    }

    private fun handleCreateSendResultReceive(
        action: AddEditSendAction.Internal.CreateSendResultReceive,
    ) {
        when (val result = action.result) {
            is CreateSendResult.Error -> {
                mutableStateFlow.update {
                    it.copy(
                        dialogState = AddEditSendState.DialogState.Error(
                            title = BitwardenString.an_error_has_occurred.asText(),
                            message = result.message?.asText()
                                ?: BitwardenString.generic_error_message.asText(),
                            throwable = result.error,
                        ),
                    )
                }
            }

            is CreateSendResult.Success -> {
                mutableStateFlow.update { it.copy(dialogState = null) }
                navigateBack()
                sendEvent(
                    AddEditSendEvent.ShowShareSheet(
                        message = result.sendView.toSendUrl(state.baseWebSendUrl),
                    ),
                )
            }
        }
    }

    private fun handleUpdateSendResultReceive(
        action: AddEditSendAction.Internal.UpdateSendResultReceive,
    ) {
        when (val result = action.result) {
            is UpdateSendResult.Error -> {
                mutableStateFlow.update {
                    it.copy(
                        dialogState = AddEditSendState.DialogState.Error(
                            title = BitwardenString.an_error_has_occurred.asText(),
                            message = result
                                .errorMessage
                                ?.asText()
                                ?: BitwardenString.generic_error_message.asText(),
                            throwable = result.error,
                        ),
                    )
                }
            }

            is UpdateSendResult.Success -> {
                mutableStateFlow.update { it.copy(dialogState = null) }
                navigateBack()
                sendEvent(
                    AddEditSendEvent.ShowShareSheet(
                        message = result.sendView.toSendUrl(state.baseWebSendUrl),
                    ),
                )
                snackbarRelayManager.sendSnackbarData(
                    data = BitwardenSnackbarData(message = BitwardenString.send_updated.asText()),
                    relay = SnackbarRelay.SEND_UPDATED,
                )
            }
        }
    }

    private fun handleDeleteSendResultReceive(
        action: AddEditSendAction.Internal.DeleteSendResultReceive,
    ) {
        when (val result = action.result) {
            is DeleteSendResult.Error -> {
                mutableStateFlow.update {
                    it.copy(
                        dialogState = AddEditSendState.DialogState.Error(
                            title = BitwardenString.an_error_has_occurred.asText(),
                            message = result
                                .errorMessage
                                ?.asText()
                                ?: BitwardenString.generic_error_message.asText(),
                            throwable = result.error,
                        ),
                    )
                }
            }

            is DeleteSendResult.Success -> {
                mutableStateFlow.update { it.copy(dialogState = null) }
                navigateBack(isDeleted = true)
                snackbarRelayManager.sendSnackbarData(
                    data = BitwardenSnackbarData(message = BitwardenString.send_deleted.asText()),
                    relay = SnackbarRelay.SEND_DELETED,
                )
            }
        }
    }

    private fun handleRemovePasswordResultReceive(
        action: AddEditSendAction.Internal.RemovePasswordResultReceive,
    ) {
        when (val result = action.result) {
            is RemovePasswordSendResult.Error -> {
                mutableStateFlow.update {
                    it.copy(
                        dialogState = AddEditSendState.DialogState.Error(
                            title = BitwardenString.an_error_has_occurred.asText(),
                            message = result
                                .errorMessage
                                ?.asText()
                                ?: BitwardenString.generic_error_message.asText(),
                            result.error,
                        ),
                    )
                }
            }

            is RemovePasswordSendResult.Success -> {
                updateCommonContent { it.copy(hasPassword = false) }
                mutableStateFlow.update { it.copy(dialogState = null) }
                sendEvent(
                    AddEditSendEvent.ShowSnackbar(
                        data = BitwardenSnackbarData(
                            message = BitwardenString.password_removed.asText(),
                        ),
                    ),
                )
            }
        }
    }

    private fun handleGeneratorResultReceive(
        action: AddEditSendAction.Internal.GeneratorResultReceive,
    ) {
        (action.generatorResult as? GeneratorResult.Password)?.let { passwordData ->
            updateCommonContent {
                it.copy(passwordInput = passwordData.password)
            }
        }
    }

    private fun handleEffectiveSendPolicyReceive(
        action: AddEditSendAction.Internal.EffectiveSendPolicyReceive,
    ) {
        val effectiveSendPolicy = action.effectiveSendPolicy
        val newEnforcedDeletionHours = effectiveSendPolicy
            .deletionHours
            ?.takeIf { action.isSendControlsEnabled }
        // Captured before the state is updated below, since detecting a dropped enforcement
        // requires the previous value of `enforcedDeletionHours`.
        val newDeletionDate = state.newDeletionDateOrNull(
            newEnforcedDeletionHours = newEnforcedDeletionHours,
        )
        // Only a new Send adopts the enforced access type. An existing Send keeps the one it was
        // created with.
        val newEnforcedWhoCanAccess = effectiveSendPolicy
            .whoCanAccess
            ?.takeIf { action.isSendControlsEnabled && state.isNewSend }
        mutableStateFlow.update { currentState ->
            currentState.copy(
                policyDisablesSend = effectiveSendPolicy.disableSend,
                isSendControlsEnabled = action.isSendControlsEnabled,
                allowedDomains = effectiveSendPolicy.allowedDomains,
                allowedSendTypes = effectiveSendPolicy.allowedSendTypes,
                deletionHours = effectiveSendPolicy.deletionHours,
                whoCanAccess = effectiveSendPolicy.whoCanAccess,
            )
        }
        updateCommonContent {
            it.copy(
                deletionDate = newDeletionDate ?: it.deletionDate,
                isHideEmailAddressEnabled = !effectiveSendPolicy.disableHideEmail,
                // Dropping the enforcement deliberately leaves the current selection alone: the
                // chooser reads it straight from state, so unlocking cannot desync the two, and
                // anything already entered survives.
                sendAuth = newEnforcedWhoCanAccess
                    ?.toEnforcedSendAuth(current = it.sendAuth)
                    ?: it.sendAuth,
            )
        }
    }

    /**
     * Returns the deletion date a new Send should adopt in response to a policy change, or `null`
     * when the current date should be left alone.
     *
     * Only a new Send is affected — an existing Send keeps the deletion date it was created with.
     * Dropping the enforcement (the policy is lifted or the SendControls flag is turned off)
     * restores the default window, so the chooser and the state cannot disagree once the chooser
     * unlocks.
     */
    private fun AddEditSendState.newDeletionDateOrNull(newEnforcedDeletionHours: Int?): Instant? {
        if (!isNewSend) return null
        val hours = when {
            newEnforcedDeletionHours != null -> newEnforcedDeletionHours.toLong()
            // The enforcement was just dropped, so the default window is restored.
            enforcedDeletionHours != null -> DEFAULT_DELETION_HOURS
            else -> return null
        }
        return clock.instant().plus(hours, ChronoUnit.HOURS)
    }

    /**
     * Returns the error to show when a required field is missing, or `null` when every required
     * field is filled in. A password is required for password protected Sends unless an existing
     * one is being kept.
     */
    private fun AddEditSendState.ViewState.Content.requiredFieldErrorOrNull():
        AddEditSendState.DialogState.Error? {
        // Whitespace-only text is intentionally allowed to match web behavior.
        val isTextMissing = (selectedType as? AddEditSendState.ViewState.Content.SendType.Text)
            ?.input
            ?.isEmpty() == true
        val isPasswordMissing = common.sendAuth is SendAuth.Password &&
            common.passwordInput.isBlank() &&
            !common.hasPassword
        val missingField = when {
            common.name.isBlank() -> BitwardenString.send_name
            isTextMissing -> BitwardenString.text_to_share
            isPasswordMissing -> BitwardenString.password
            else -> return null
        }
        return AddEditSendState.DialogState.Error(
            title = BitwardenString.an_error_has_occurred.asText(),
            message = BitwardenString.validation_field_required.asText(missingField.asText()),
        )
    }

    /**
     * Returns the error to show when any of [emails] falls outside the recipient domains the
     * SendControls policy allows, or `null` when every recipient is acceptable.
     */
    private fun AddEditSendState.disallowedDomainErrorOrNull(
        emails: List<AuthEmail>,
    ): AddEditSendState.DialogState.Error? {
        val enforced = enforcedAllowedDomains
        if (enforced.isEmpty()) return null
        if (emails.all { it.value.hasAllowedDomain(enforced) }) return null
        return AddEditSendState.DialogState.Error(
            title = BitwardenString.invalid_email_addresses.asText(),
            message = BitwardenString
                .only_include_the_following_domains_x_please_review_and_try_again
                .asText(enforced.joinToString(separator = ", ")),
        )
    }

    /**
     * Maps a loaded [SendView] into the content for whichever mode this screen is in, supplying the
     * mapping with the collaborators it needs from this view model.
     *
     * @param currentState The state being updated, which is the in-flight value rather than the
     * [state] property so that the mapping sees the same policy data as the update it belongs to.
     */
    private fun SendView.toCurrentModeViewState(
        currentState: AddEditSendState,
    ): AddEditSendState.ViewState.Content = toAddEditViewState(
        state = currentState,
        clock = clock,
        baseWebSendUrl = environmentRepo.environment.baseWebSendUrl,
        isHideEmailAddressEnabled = isHideEmailAddressEnabled,
    )

    private fun handleSendDataReceive(action: AddEditSendAction.Internal.SendDataReceive) {
        when (val sendDataState = action.sendDataState) {
            is DataState.Error -> {
                mutableStateFlow.update {
                    it.copy(
                        viewState = AddEditSendState.ViewState.Error(
                            message = BitwardenString.generic_error_message.asText(),
                        ),
                    )
                }
            }

            is DataState.Loaded -> {
                mutableStateFlow.update {
                    it.copy(
                        viewState = sendDataState
                            .data
                            ?.toCurrentModeViewState(currentState = it)
                            ?: AddEditSendState.ViewState.Error(
                                message = BitwardenString.generic_error_message.asText(),
                            ),
                    )
                }
            }

            DataState.Loading -> {
                mutableStateFlow.update {
                    it.copy(viewState = AddEditSendState.ViewState.Loading)
                }
            }

            is DataState.NoNetwork -> {
                mutableStateFlow.update {
                    it.copy(
                        viewState = AddEditSendState.ViewState.Error(
                            message = BitwardenString.internet_connection_required_title
                                .asText()
                                .concat(
                                    " ".asText(),
                                    BitwardenString.internet_connection_required_message.asText(),
                                ),
                        ),
                    )
                }
            }

            is DataState.Pending -> {
                mutableStateFlow.update {
                    it.copy(
                        viewState = sendDataState
                            .data
                            ?.toCurrentModeViewState(currentState = it)
                            ?: AddEditSendState.ViewState.Error(
                                message = BitwardenString.generic_error_message.asText(),
                            ),
                    )
                }
            }
        }
    }

    private fun handleCopyLinkClick() {
        onContent {
            it.common.sendUrl?.let { sendUrl ->
                clipboardManager.setText(
                    text = sendUrl,
                    toastDescriptorOverride = BitwardenString.send_link.asText(),
                )
            }
        }
    }

    private fun handleDeleteClick() {
        onEdit { editItem ->
            mutableStateFlow.update {
                it.copy(
                    dialogState = AddEditSendState.DialogState.Loading(
                        BitwardenString.deleting.asText(),
                    ),
                )
            }
            viewModelScope.launch {
                val result = vaultRepo.deleteSend(editItem.sendItemId)
                sendAction(AddEditSendAction.Internal.DeleteSendResultReceive(result))
            }
        }
    }

    private fun handeFileChose(action: AddEditSendAction.FileChoose) {
        updateFileContent {
            it.copy(
                uri = action.fileData.uri,
                name = action.fileData.fileName,
                sizeBytes = action.fileData.sizeBytes,
            )
        }
    }

    private fun handleRemovePasswordClick() {
        onEdit { editItem ->
            mutableStateFlow.update {
                it.copy(
                    dialogState = AddEditSendState.DialogState.Loading(
                        message = BitwardenString.removing_send_password.asText(),
                    ),
                )
            }
            viewModelScope.launch {
                val result = vaultRepo.removePasswordSend(editItem.sendItemId)
                sendAction(AddEditSendAction.Internal.RemovePasswordResultReceive(result))
            }
        }
    }

    private fun handleShareLinkClick() {
        onContent {
            it.common.sendUrl?.let { sendUrl ->
                sendEvent(AddEditSendEvent.ShowShareSheet(sendUrl))
            }
        }
    }

    private fun handleNoteChange(action: AddEditSendAction.NoteChange) {
        updateCommonContent {
            it.copy(noteInput = action.input)
        }
    }

    private fun handleHideMyEmailToggle(action: AddEditSendAction.HideMyEmailToggle) {
        updateCommonContent {
            it.copy(isHideEmailChecked = action.isChecked)
        }
    }

    private fun handleDeactivateThisSendToggle(action: AddEditSendAction.DeactivateThisSendToggle) {
        updateCommonContent {
            it.copy(isDeactivateChecked = action.isChecked)
        }
    }

    private fun handleCloseClick() = navigateBack()

    private fun handleDeletionDateChange(action: AddEditSendAction.DeletionDateChange) {
        updateCommonContent {
            it.copy(deletionDate = action.deletionDate)
        }
    }

    private fun handleAuthTypeSelect(action: AddEditSendAction.AuthTypeSelect) {
        // Check if user is trying to select Email auth without Premium
        if (action.sendAuth is SendAuth.Email && !state.isPremium) {
            mutableStateFlow.update {
                it.copy(
                    dialogState = AddEditSendState.DialogState.PremiumRequired(
                        message = BitwardenString
                            .sharing_with_specific_people_is_a_premium_feature
                            .asText(),
                        isInAppUpgradeAvailable = premiumStateManager.isInAppUpgradeAvailable(),
                    ),
                )
            }
            return
        }

        updateCommonContent { commonContent ->
            commonContent.copy(
                sendAuth = when (action.sendAuth) {
                    is SendAuth.Email -> {
                        // Preserve existing emails if switching back to EMAIL
                        when (val currentAuth = commonContent.sendAuth) {
                            is SendAuth.Email -> currentAuth
                            else -> action.sendAuth
                        }
                    }

                    else -> action.sendAuth
                },
            )
        }
    }

    private fun handleAuthPasswordChange(action: AddEditSendAction.AuthPasswordChange) {
        updateCommonContent {
            it.copy(passwordInput = action.password)
        }
    }

    private fun handleAuthEmailsChange(action: AddEditSendAction.AuthEmailChange) {
        updateCommonContent { commonContent ->
            val currentAuth = commonContent.sendAuth as? SendAuth.Email
                ?: return@updateCommonContent commonContent

            val updatedEmails = currentAuth.emails.map { authEmail ->
                if (authEmail.id == action.authEmail.id) {
                    action.authEmail
                } else {
                    authEmail
                }
            }
            commonContent.copy(
                sendAuth = currentAuth.copy(emails = updatedEmails.toImmutableList()),
            )
        }
    }

    private fun handleAuthEmailsAdd() {
        updateCommonContent { commonContent ->
            val currentAuth = commonContent.sendAuth as? SendAuth.Email
                ?: return@updateCommonContent commonContent

            commonContent.copy(
                sendAuth = currentAuth.copy(
                    emails = currentAuth
                        .emails
                        .plus(AuthEmail(value = ""))
                        .toImmutableList(),
                ),
            )
        }
    }

    private fun handleAuthEmailsRemove(action: AddEditSendAction.AuthEmailRemove) {
        updateCommonContent { commonContent ->
            val currentAuth = commonContent.sendAuth as? SendAuth.Email
                ?: return@updateCommonContent commonContent

            val updatedEmails = currentAuth.emails.filterNot { it.id == action.authEmail.id }
            commonContent.copy(
                sendAuth = currentAuth.copy(
                    emails = if (updatedEmails.isEmpty()) {
                        persistentListOf(AuthEmail(value = ""))
                    } else {
                        updatedEmails.toImmutableList()
                    },
                ),
            )
        }
    }

    private fun handleUpgradeToPremiumClick() {
        if (premiumStateManager.isInAppUpgradeAvailable()) {
            sendEvent(AddEditSendEvent.NavigateToPlanModal)
        } else {
            val baseUrl = environmentRepo.environment.baseWebVaultUrlOrDefault
            sendEvent(
                AddEditSendEvent.NavigateToPremium(
                    uri = "$baseUrl/#/settings/subscription/premium?callToAction=upgradeToPremium",
                ),
            )
        }
    }

    @Suppress("LongMethod")
    private fun handleSaveClick() {
        onContent { content ->
            content.requiredFieldErrorOrNull()?.let { error ->
                mutableStateFlow.update { it.copy(dialogState = error) }
                return@onContent
            }

            // Validate email authentication if EMAIL auth type is selected
            if (content.common.sendAuth is SendAuth.Email) {
                val nonBlankEmails = content.common.sendAuth.emails.filter { it.value.isNotBlank() }

                if (nonBlankEmails.isEmpty()) {
                    mutableStateFlow.update {
                        it.copy(
                            dialogState = AddEditSendState.DialogState.Error(
                                title = BitwardenString.no_email_addresses_entered.asText(),
                                message = BitwardenString
                                    .enter_at_least_one_valid_email_address_to_share_this_send
                                    .asText(),
                            ),
                        )
                    }
                    return@onContent
                }

                if (nonBlankEmails.any { !it.value.isValidEmail() }) {
                    mutableStateFlow.update {
                        it.copy(
                            dialogState = AddEditSendState.DialogState.Error(
                                title = BitwardenString.invalid_email_addresses.asText(),
                                message = BitwardenString
                                    .one_or_more_email_addresses_are_incorrect
                                    .asText(),
                            ),
                        )
                    }
                    return@onContent
                }

                state.disallowedDomainErrorOrNull(emails = nonBlankEmails)?.let { error ->
                    mutableStateFlow.update { it.copy(dialogState = error) }
                    return@onContent
                }
            }

            (content.selectedType as? AddEditSendState.ViewState.Content.SendType.File)
                ?.let { fileType ->
                    if (!state.isPremium) {
                        // We should never get here without a Premium account, but we do one last
                        // check just in case.
                        mutableStateFlow.update {
                            it.copy(
                                dialogState = AddEditSendState.DialogState.PremiumRequired(
                                    message = BitwardenString.send_file_premium_required.asText(),
                                    isInAppUpgradeAvailable = premiumStateManager
                                        .isInAppUpgradeAvailable(),
                                ),
                            )
                        }
                        return@onContent
                    }
                    if (fileType.name.isNullOrBlank()) {
                        mutableStateFlow.update {
                            it.copy(
                                dialogState = AddEditSendState.DialogState.Error(
                                    title = BitwardenString.an_error_has_occurred.asText(),
                                    message = BitwardenString
                                        .you_must_attach_a_file_to_save_this_send
                                        .asText(),
                                ),
                            )
                        }
                        return@onContent
                    }
                    if ((fileType.sizeBytes ?: 0) > MAX_FILE_SIZE_BYTES) {
                        // Must be under 100 MB
                        mutableStateFlow.update {
                            it.copy(
                                dialogState = AddEditSendState.DialogState.Error(
                                    title = BitwardenString.an_error_has_occurred.asText(),
                                    message = BitwardenString.max_file_size.asText(),
                                ),
                            )
                        }
                        return@onContent
                    }
                }
            if (!networkConnectionManager.isNetworkConnected) {
                mutableStateFlow.update {
                    it.copy(
                        dialogState = AddEditSendState.DialogState.Error(
                            title = BitwardenString.internet_connection_required_title.asText(),
                            message = BitwardenString.internet_connection_required_message.asText(),
                        ),
                    )
                }
                return@onContent
            }
            mutableStateFlow.update {
                it.copy(
                    dialogState = AddEditSendState.DialogState.Loading(
                        message = BitwardenString.saving.asText(),
                    ),
                )
            }
            viewModelScope.launch {
                when (val addSendType = state.addEditSendType) {
                    // A copy is saved as a brand new Send, leaving the original untouched.
                    AddEditSendType.AddItem,
                    is AddEditSendType.CopyItem,
                        -> {
                        val fileType = content
                            .selectedType as? AddEditSendState.ViewState.Content.SendType.File
                        val result = vaultRepo.createSend(
                            sendView = content.toSendView(clock),
                            fileUri = fileType?.uri,
                        )
                        sendAction(AddEditSendAction.Internal.CreateSendResultReceive(result))
                    }

                    is AddEditSendType.EditItem -> {
                        val result = vaultRepo.updateSend(
                            sendId = addSendType.sendItemId,
                            sendView = content.toSendView(clock),
                        )
                        sendAction(AddEditSendAction.Internal.UpdateSendResultReceive(result))
                    }
                }
            }
        }
    }

    private fun handleDismissDialogClick() {
        mutableStateFlow.update { it.copy(dialogState = null) }
    }

    private fun handleNameChange(action: AddEditSendAction.NameChange) {
        updateCommonContent {
            it.copy(name = action.input)
        }
    }

    private fun handleTextChange(action: AddEditSendAction.TextChange) {
        updateTextContent {
            it.copy(input = action.input)
        }
    }

    private fun handleHideByDefaultToggle(action: AddEditSendAction.HideByDefaultToggle) {
        updateTextContent {
            it.copy(isHideByDefaultChecked = action.isChecked)
        }
    }

    private fun handleChooseFileClick(action: AddEditSendAction.ChooseFileClick) {
        sendEvent(AddEditSendEvent.ShowChooserSheet(action.isCameraPermissionGranted))
    }

    private fun handleMaxAccessCountChange(action: AddEditSendAction.MaxAccessCountChange) {
        updateCommonContent { common ->
            common.copy(maxAccessCount = action.value.takeUnless { it == 0 })
        }
    }

    private fun handleAddEditOpenPasswordGeneratorClick() {
        sendEvent(event = AddEditSendEvent.NavigateToGeneratorModal(GeneratorMode.Modal.Password))
    }

    private fun navigateBack(isDeleted: Boolean = false) {
        specialCircumstanceManager.specialCircumstance = null
        sendEvent(
            event = if (state.shouldFinishOnComplete) {
                AddEditSendEvent.ExitApp
            } else if (isDeleted) {
                // We need to make sure we don't land on the View Send screen
                // since it has now been deleted.
                AddEditSendEvent.NavigateUpToSearchOrRoot
            } else {
                AddEditSendEvent.NavigateBack
            },
        )
    }

    private val isHideEmailAddressEnabled: Boolean
        get() = !policyManager.getEffectiveSendPolicy().disableHideEmail

    private inline fun onContent(
        crossinline block: (AddEditSendState.ViewState.Content) -> Unit,
    ) {
        (state.viewState as? AddEditSendState.ViewState.Content)?.let(block)
    }

    private inline fun onEdit(
        crossinline block: (AddEditSendType.EditItem) -> Unit,
    ) {
        (state.addEditSendType as? AddEditSendType.EditItem)?.let(block)
    }

    private inline fun updateContent(
        crossinline block: (
            AddEditSendState.ViewState.Content,
        ) -> AddEditSendState.ViewState.Content?,
    ) {
        val currentViewState = state.viewState
        val updatedContent = (currentViewState as? AddEditSendState.ViewState.Content)
            ?.let(block)
            ?: return
        mutableStateFlow.update { it.copy(viewState = updatedContent) }
    }

    private inline fun updateCommonContent(
        crossinline block: (
            AddEditSendState.ViewState.Content.Common,
        ) -> AddEditSendState.ViewState.Content.Common,
    ) {
        updateContent { it.copy(common = block(it.common)) }
    }

    private inline fun updateFileContent(
        crossinline block: (
            AddEditSendState.ViewState.Content.SendType.File,
        ) -> AddEditSendState.ViewState.Content.SendType.File,
    ) {
        updateContent { currentContent ->
            (currentContent.selectedType as? AddEditSendState.ViewState.Content.SendType.File)
                ?.let { currentContent.copy(selectedType = block(it)) }
        }
    }

    private inline fun updateTextContent(
        crossinline block: (
            AddEditSendState.ViewState.Content.SendType.Text,
        ) -> AddEditSendState.ViewState.Content.SendType.Text,
    ) {
        updateContent { currentContent ->
            (currentContent.selectedType as? AddEditSendState.ViewState.Content.SendType.Text)
                ?.let { currentContent.copy(selectedType = block(it)) }
        }
    }
}

/**
 * Models state for the add/edit send screen.
 *
 * @property allowedDomains The allowed recipient email domains as a comma-separated list, sourced
 * from [EffectiveSendPolicy.allowedDomains].
 * @property allowedSendTypes The types of Sends that are allowed to be created, sourced from
 * [EffectiveSendPolicy.allowedSendTypes]. Currently unused by the UI.
 * @property deletionHours The enforced Send deletion window in hours, sourced from
 * [EffectiveSendPolicy.deletionHours]. Currently unused by the UI.
 * @property whoCanAccess The access type Sends are restricted to, sourced from
 * [EffectiveSendPolicy.whoCanAccess].
 */
@Parcelize
data class AddEditSendState(
    val sendType: SendItemType,
    val addEditSendType: AddEditSendType,
    val dialogState: DialogState?,
    val viewState: ViewState,
    val shouldFinishOnComplete: Boolean,
    val isShared: Boolean,
    val baseWebSendUrl: String,
    val policyDisablesSend: Boolean,
    val isSendControlsEnabled: Boolean,
    val allowedDomains: String?,
    val allowedSendTypes: List<SendTypeJson>?,
    val deletionHours: Int?,
    val whoCanAccess: SendAccessTypeJson?,
    val isPremium: Boolean,
) : Parcelable {

    /**
     * Helper to determine the recipient email domains the SendControls policy restricts a Send to,
     * or an empty list when recipients may use any domain. The legacy send options policy has no
     * equivalent enforcement, so this is only in effect alongside the SendControls feature flag.
     */
    val enforcedAllowedDomains: ImmutableList<String>
        get() = allowedDomains.takeIf { isSendControlsEnabled }.splitToDomains()

    /**
     * Helper to determine the Send deletion window enforced by the SendControls policy, or `null`
     * when the deletion date is left to the user. The legacy send options policy has no equivalent
     * enforcement, so this is only in effect alongside the SendControls feature flag.
     */
    val enforcedDeletionHours: Int? get() = deletionHours.takeIf { isSendControlsEnabled }

    /**
     * Helper to determine the access type Sends are restricted to by the SendControls policy, or
     * `null` when the access type is left to the user. [SendAccessTypeJson.ANY] leaves every option
     * available, so it is not a restriction. The legacy send options policy has no equivalent
     * enforcement, so this is only in effect alongside the SendControls feature flag.
     */
    val enforcedWhoCanAccess: SendAccessTypeJson?
        get() = whoCanAccess?.takeIf { isSendControlsEnabled && it != SendAccessTypeJson.ANY }

    /**
     * Helper to determine the screen display name.
     */
    val screenDisplayName: Text
        get() = when (addEditSendType) {
            // A copy is a new Send, so it is titled the same way as one.
            AddEditSendType.AddItem,
            is AddEditSendType.CopyItem,
                -> when (sendType) {
                SendItemType.FILE -> BitwardenString.add_file_send.asText()
                SendItemType.TEXT -> BitwardenString.add_text_send.asText()
            }

            is AddEditSendType.EditItem -> when (sendType) {
                SendItemType.FILE -> BitwardenString.edit_file_send.asText()
                SendItemType.TEXT -> BitwardenString.edit_text_send.asText()
            }
        }

    /**
     * Helper to determine if the policy notice should be displayed. The notice is only relevant to
     * the legacy send options policy, which disables the affected controls rather than hiding them.
     * The SendControls policy removes those controls entirely, so there is nothing to explain.
     */
    val shouldDisplayPolicyWarning: Boolean
        get() = !policyDisablesSend &&
            !isSendControlsEnabled &&
            (viewState as? ViewState.Content)?.common?.isHideEmailAddressEnabled != true

    /**
     * Helper to determine if the "hide my email" toggle should be hidden entirely rather than
     * simply disabled. The SendControls policy hides the toggle, while the legacy send options
     * policy continues to only disable it.
     */
    val shouldHideEmailAddressToggle: Boolean
        get() = isSendControlsEnabled &&
            (viewState as? ViewState.Content)?.common?.isHideEmailAddressEnabled == false

    /**
     * Helper to determine if this screen creates a brand-new Send rather than modifying an
     * existing one. A copy is a new Send that happens to be pre-filled from another, so it counts
     * as new despite being loaded from an existing one.
     */
    val isNewSend: Boolean
        get() = when (addEditSendType) {
            AddEditSendType.AddItem,
            is AddEditSendType.CopyItem,
                -> true

            is AddEditSendType.EditItem -> false
        }

    /**
     * Helper to determine the ID of the send whose data this screen loads, or `null` when the send
     * is being created from scratch and there is nothing to load.
     */
    val sourceSendItemIdOrNull: String?
        get() = when (val type = addEditSendType) {
            AddEditSendType.AddItem -> null
            is AddEditSendType.CopyItem -> type.sendItemId
            is AddEditSendType.EditItem -> type.sendItemId
        }

    /**
     * Helper to determine if the currently displayed send has a password already set.
     */
    val hasPassword: Boolean
        get() = (viewState as? ViewState.Content)?.common?.hasPassword == true

    /**
     * Represents the specific view states for the [AddEditSendScreen].
     */
    sealed class ViewState : Parcelable {
        /**
         * Represents an error state for the [AddEditSendScreen].
         */
        @Parcelize
        data class Error(val message: Text) : ViewState()

        /**
         * Loading state for the [AddEditSendScreen], signifying that the content is being
         * processed.
         */
        @Parcelize
        data object Loading : ViewState()

        /**
         * Represents a loaded content state for the [AddEditSendScreen].
         */
        @Parcelize
        data class Content(
            val common: Common,
            val selectedType: SendType,
        ) : ViewState() {
            /**
             * Content data that is common for all item types.
             */
            @Parcelize
            data class Common(
                @IgnoredOnParcel
                val originalSendView: SendView? = null,
                val name: String,
                val currentAccessCount: Int?,
                val maxAccessCount: Int?,
                val passwordInput: String,
                val noteInput: String,
                val isHideEmailChecked: Boolean,
                val isDeactivateChecked: Boolean,
                val isHideEmailAddressEnabled: Boolean,
                val deletionDate: Instant,
                val expirationDate: Instant?,
                val sendUrl: String?,
                val hasPassword: Boolean,
                val sendAuth: SendAuth,
            ) : Parcelable

            /**
             * Models what type the user is trying to send.
             */
            sealed class SendType : Parcelable {
                /**
                 * Sending a file.
                 */
                @Parcelize
                data class File(
                    val uri: Uri?,
                    val name: String?,
                    val displaySize: String?,
                    val sizeBytes: Long?,
                ) : SendType()

                /**
                 * Sending text.
                 */
                @Parcelize
                data class Text(
                    val input: String,
                    val isHideByDefaultChecked: Boolean,
                ) : SendType()
            }
        }
    }

    /**
     * Represents the current state of any dialogs on the screen.
     */
    sealed class DialogState : Parcelable {

        /**
         * Represents a dismissible dialog with the given error [message].
         */
        @Parcelize
        data class Error(
            val title: Text?,
            val message: Text,
            val throwable: Throwable? = null,
        ) : DialogState()

        /**
         * Represents a loading dialog with the given [message].
         */
        @Parcelize
        data class Loading(
            val message: Text,
        ) : DialogState()

        /**
         * Displays a dialog to the user indicating that a Premium account is required.
         */
        @Parcelize
        data class PremiumRequired(
            val message: Text,
            val isInAppUpgradeAvailable: Boolean,
        ) : DialogState()
    }
}

/**
 * Models events for the add/edit send screen.
 */
sealed class AddEditSendEvent {
    /**
     * Closes the app.
     */
    data object ExitApp : AddEditSendEvent()

    /**
     * Navigate back.
     */
    data object NavigateBack : AddEditSendEvent()

    /**
     * Navigate to the generator modal.
     */
    data class NavigateToGeneratorModal(
        val generatorMode: GeneratorMode.Modal,
    ) : AddEditSendEvent()

    /**
     * Navigate up to the search screen or the root screen depending where you came from.
     */
    data object NavigateUpToSearchOrRoot : AddEditSendEvent()

    /**
     * Show file chooser sheet.
     */
    data class ShowChooserSheet(val withCameraOption: Boolean) : AddEditSendEvent()

    /**
     * Show share sheet.
     */
    data class ShowShareSheet(
        val message: String,
    ) : BackgroundEvent, AddEditSendEvent()

    /**
     * Show a snackbar.
     */
    data class ShowSnackbar(
        val data: BitwardenSnackbarData,
    ) : AddEditSendEvent()

    /**
     * Navigate to the Premium upgrade page.
     */
    data class NavigateToPremium(val uri: String) : AddEditSendEvent()

    /**
     * Navigates to the in-app plan modal for premium upgrade.
     */
    data object NavigateToPlanModal : AddEditSendEvent()
}

/**
 * Models actions for the add/edit send screen.
 */
sealed class AddEditSendAction {

    /**
     * Represents the action to open the password generator.
     */
    data object OpenPasswordGeneratorClick : AddEditSendAction()

    /**
     * User has chosen a file to be part of the send.
     */
    data class FileChoose(val fileData: FileData) : AddEditSendAction()

    /**
     * User clicked the remove password button.
     */
    data object RemovePasswordClick : AddEditSendAction()

    /**
     * User clicked the copy link button.
     */
    data object CopyLinkClick : AddEditSendAction()

    /**
     * Represents the action triggered when a password copy button is clicked.
     *
     * @param password The [String] to be copied.
     */
    data class PasswordCopyClick(val password: String) : AddEditSendAction()

    /**
     * User clicked the share link button.
     */
    data object ShareLinkClick : AddEditSendAction()

    /**
     * User clicked the delete button.
     */
    data object DeleteClick : AddEditSendAction()

    /**
     * User clicked the close button.
     */
    data object CloseClick : AddEditSendAction()

    /**
     * User clicked to dismiss the current dialog.
     */
    data object DismissDialogClick : AddEditSendAction()

    /**
     * User clicked the save button.
     */
    data object SaveClick : AddEditSendAction()

    /**
     * Value of the name field was updated.
     */
    data class NameChange(val input: String) : AddEditSendAction()

    /**
     * Value of the send text field updated.
     */
    data class TextChange(val input: String) : AddEditSendAction()

    /**
     * Value of the note text field updated.
     */
    data class NoteChange(val input: String) : AddEditSendAction()

    /**
     * User clicked the choose file button.
     */
    data class ChooseFileClick(
        val isCameraPermissionGranted: Boolean,
    ) : AddEditSendAction()

    /**
     * User toggled the "hide text by default" toggle.
     */
    data class HideByDefaultToggle(val isChecked: Boolean) : AddEditSendAction()

    /**
     * User incremented the max access count.
     */
    data class MaxAccessCountChange(val value: Int) : AddEditSendAction()

    /**
     * User toggled the "hide my email" toggle.
     */
    data class HideMyEmailToggle(val isChecked: Boolean) : AddEditSendAction()

    /**
     * User toggled the "deactivate this send" toggle.
     */
    data class DeactivateThisSendToggle(val isChecked: Boolean) : AddEditSendAction()

    /**
     * The user changed the deletion date.
     */
    data class DeletionDateChange(val deletionDate: Instant) : AddEditSendAction()

    /**
     * The user selected an authentication type.
     */
    data class AuthTypeSelect(val sendAuth: SendAuth) : AddEditSendAction()

    /**
     * The user changed the authentication password.
     */
    data class AuthPasswordChange(val password: String) : AddEditSendAction()

    /**
     * The user changed the authentication email.
     */
    data class AuthEmailChange(val authEmail: AuthEmail) : AddEditSendAction()

    /**
     * The user added a new authentication email field.
     */
    data object AuthEmailAdd : AddEditSendAction()

    /**
     * The user removed an authentication email field.
     */
    data class AuthEmailRemove(val authEmail: AuthEmail) : AddEditSendAction()

    /**
     * User clicked upgrade to Premium from the email auth Premium dialog.
     */
    data object UpgradeToPremiumClick : AddEditSendAction()

    /**
     * Models actions that the [AddEditSendViewModel] itself might send.
     */
    sealed class Internal : AddEditSendAction() {
        /**
         * Indicates a result for creating a send has been received.
         */
        data class CreateSendResultReceive(val result: CreateSendResult) : Internal()

        /**
         * Indicates an updated effective send policy has been received.
         */
        data class EffectiveSendPolicyReceive(
            val effectiveSendPolicy: EffectiveSendPolicy,
            val isSendControlsEnabled: Boolean,
        ) : Internal()

        /**
         * Indicates that the vault totp code result has been received.
         */
        data class GeneratorResultReceive(
            val generatorResult: GeneratorResult,
        ) : Internal()

        /**
         * Indicates a result for updating a send has been received.
         */
        data class UpdateSendResultReceive(val result: UpdateSendResult) : Internal()

        /**
         * Indicates a result for removing the password from a send has been received.
         */
        data class RemovePasswordResultReceive(val result: RemovePasswordSendResult) : Internal()

        /**
         * Indicates a result for deleting the send has been received.
         */
        data class DeleteSendResultReceive(val result: DeleteSendResult) : Internal()

        /**
         * Indicates that the send item data has been received.
         */
        data class SendDataReceive(val sendDataState: DataState<SendView?>) : Internal()
    }
}
