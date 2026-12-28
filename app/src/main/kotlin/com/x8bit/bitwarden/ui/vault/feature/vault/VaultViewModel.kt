package com.x8bit.bitwarden.ui.vault.feature.vault

import android.os.Parcelable
import androidx.annotation.DrawableRes
import androidx.compose.ui.graphics.Color
import androidx.lifecycle.viewModelScope
import com.bitwarden.core.data.manager.BuildInfoManager
import com.bitwarden.core.data.manager.model.FlagKey
import com.bitwarden.core.data.repository.model.DataState
import com.bitwarden.core.util.persistentListOfNotNull
import com.bitwarden.data.datasource.disk.model.FlightRecorderDataSet
import com.bitwarden.data.repository.util.baseIconUrl
import com.bitwarden.data.repository.util.baseWebVaultUrlOrDefault
import com.bitwarden.policies.PolicyType
import com.bitwarden.ui.platform.base.BackgroundEvent
import com.bitwarden.ui.platform.base.BaseViewModel
import com.bitwarden.ui.platform.base.util.hexToColor
import com.bitwarden.ui.platform.components.account.model.AccountSummary
import com.bitwarden.ui.platform.components.account.util.initials
import com.bitwarden.ui.platform.components.icon.model.IconData
import com.bitwarden.ui.platform.components.snackbar.model.BitwardenSnackbarData
import com.bitwarden.ui.platform.manager.snackbar.SnackbarRelayManager
import com.bitwarden.ui.platform.resource.BitwardenDrawable
import com.bitwarden.ui.platform.resource.BitwardenPlurals
import com.bitwarden.ui.platform.resource.BitwardenString
import com.bitwarden.ui.util.Text
import com.bitwarden.ui.util.asPluralsText
import com.bitwarden.ui.util.asText
import com.bitwarden.vault.CipherView
import com.bitwarden.vault.DecryptCipherListResult
import com.x8bit.bitwarden.data.auth.repository.AuthRepository
import com.x8bit.bitwarden.data.auth.repository.model.LogoutReason
import com.x8bit.bitwarden.data.auth.repository.model.SwitchAccountResult
import com.x8bit.bitwarden.data.auth.repository.model.UpdateKdfMinimumsResult
import com.x8bit.bitwarden.data.auth.repository.model.UserState
import com.x8bit.bitwarden.data.auth.repository.model.ValidatePasswordResult
import com.x8bit.bitwarden.data.autofill.manager.AutofillPromptManager
import com.x8bit.bitwarden.data.autofill.manager.browser.BrowserAutofillDialogManager
import com.x8bit.bitwarden.data.autofill.model.AutofillPromptStatus
import com.x8bit.bitwarden.data.autofill.model.browser.BrowserPackage
import com.x8bit.bitwarden.data.billing.manager.PremiumStateManager
import com.x8bit.bitwarden.data.billing.manager.PremiumTrialManager
import com.x8bit.bitwarden.data.billing.manager.UPGRADED_TO_PREMIUM_LEARN_MORE_URL
import com.x8bit.bitwarden.data.billing.model.PremiumCard
import com.x8bit.bitwarden.data.billing.model.PremiumTrialRowState
import com.x8bit.bitwarden.data.billing.repository.BillingRepository
import com.x8bit.bitwarden.data.billing.repository.model.PremiumPlanPricingResult
import com.x8bit.bitwarden.data.billing.repository.model.PremiumTrialState
import com.x8bit.bitwarden.data.platform.manager.CredentialExchangeRegistryManager
import com.x8bit.bitwarden.data.platform.manager.FeatureFlagManager
import com.x8bit.bitwarden.data.platform.manager.FirstTimeActionManager
import com.x8bit.bitwarden.data.platform.manager.PolicyManager
import com.x8bit.bitwarden.data.platform.manager.ReviewPromptManager
import com.x8bit.bitwarden.data.platform.manager.SpecialCircumstanceManager
import com.x8bit.bitwarden.data.platform.manager.clipboard.BitwardenClipboardManager
import com.x8bit.bitwarden.data.platform.manager.event.OrganizationEventManager
import com.x8bit.bitwarden.data.platform.manager.model.OrganizationEvent
import com.x8bit.bitwarden.data.platform.manager.model.SpecialCircumstance
import com.x8bit.bitwarden.data.platform.manager.network.NetworkConnectionManager
import com.x8bit.bitwarden.data.platform.manager.policy.UserNotificationPolicyManager
import com.x8bit.bitwarden.data.platform.manager.policy.model.UserNotificationPolicyData
import com.x8bit.bitwarden.data.platform.repository.EnvironmentRepository
import com.x8bit.bitwarden.data.platform.repository.SettingsRepository
import com.x8bit.bitwarden.data.platform.repository.model.VaultSection
import com.x8bit.bitwarden.data.platform.util.userFriendlyMessage
import com.x8bit.bitwarden.data.vault.manager.model.GetCipherResult
import com.x8bit.bitwarden.data.vault.manager.model.SyncVaultDataResult
import com.x8bit.bitwarden.data.vault.repository.VaultRepository
import com.x8bit.bitwarden.data.vault.repository.model.ArchiveCipherResult
import com.x8bit.bitwarden.data.vault.repository.model.GenerateTotpResult
import com.x8bit.bitwarden.data.vault.repository.model.UnarchiveCipherResult
import com.x8bit.bitwarden.data.vault.repository.model.VaultData
import com.x8bit.bitwarden.ui.platform.model.SnackbarRelay
import com.x8bit.bitwarden.ui.vault.components.model.CreateVaultItemType
import com.x8bit.bitwarden.ui.vault.components.util.toVaultItemCipherTypeOrNull
import com.x8bit.bitwarden.ui.vault.feature.itemlisting.model.ListingItemOverflowAction
import com.x8bit.bitwarden.ui.vault.feature.vault.VaultState.PolicyBanner
import com.x8bit.bitwarden.ui.vault.feature.vault.model.VaultFilterData
import com.x8bit.bitwarden.ui.vault.feature.vault.model.VaultFilterType
import com.x8bit.bitwarden.ui.vault.feature.vault.util.toAccountSummaries
import com.x8bit.bitwarden.ui.vault.feature.vault.util.toAccountSummary
import com.x8bit.bitwarden.ui.vault.feature.vault.util.toActiveAccountSummary
import com.x8bit.bitwarden.ui.vault.feature.vault.util.toAppBarTitle
import com.x8bit.bitwarden.ui.vault.feature.vault.util.toSnackbarData
import com.x8bit.bitwarden.ui.vault.feature.vault.util.toVaultFilterData
import com.x8bit.bitwarden.ui.vault.feature.vault.util.toViewState
import com.x8bit.bitwarden.ui.vault.feature.vault.util.vaultFilterDataIfRequired
import com.x8bit.bitwarden.ui.vault.model.VaultItemCipherType
import com.x8bit.bitwarden.ui.vault.model.VaultItemListingType
import com.x8bit.bitwarden.ui.vault.util.toVaultItemCipherType
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.ImmutableSet
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.persistentSetOf
import kotlinx.collections.immutable.toImmutableList
import kotlinx.collections.immutable.toImmutableSet
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.merge
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.parcelize.Parcelize
import timber.log.Timber
import java.text.NumberFormat
import java.time.Clock
import java.util.Locale
import javax.inject.Inject
import kotlin.time.Duration.Companion.milliseconds

private const val VAULT_DATA_RECEIVED_DELAY: Long = 550L
private const val LOGIN_SUCCESS_SNACKBAR_DELAY: Long = 550L
private const val BROWSER_AUTOFILL_DIALOG_DELAY: Long = 550L
private const val MONTHS_PER_YEAR: Int = 12

/**
 * Manages [VaultState], handles [VaultAction], and launches [VaultEvent] for the [VaultScreen].
 */
@Suppress("TooManyFunctions", "LongParameterList", "LargeClass")
@HiltViewModel
class VaultViewModel @Inject constructor(
    private val authRepository: AuthRepository,
    private val environmentRepository: EnvironmentRepository,
    private val clipboardManager: BitwardenClipboardManager,
    private val organizationEventManager: OrganizationEventManager,
    private val clock: Clock,
    private val policyManager: PolicyManager,
    private val premiumStateManager: PremiumStateManager,
    private val premiumTrialManager: PremiumTrialManager,
    private val billingRepository: BillingRepository,
    private val settingsRepository: SettingsRepository,
    private val vaultRepository: VaultRepository,
    private val firstTimeActionManager: FirstTimeActionManager,
    private val reviewPromptManager: ReviewPromptManager,
    private val specialCircumstanceManager: SpecialCircumstanceManager,
    private val networkConnectionManager: NetworkConnectionManager,
    private val browserAutofillDialogManager: BrowserAutofillDialogManager,
    private val autofillPromptManager: AutofillPromptManager,
    private val credentialExchangeRegistryManager: CredentialExchangeRegistryManager,
    private val userNotificationPolicyManager: UserNotificationPolicyManager,
    buildInfoManager: BuildInfoManager,
    featureFlagManager: FeatureFlagManager,
    snackbarRelayManager: SnackbarRelayManager<SnackbarRelay>,
) : BaseViewModel<VaultState, VaultEvent, VaultAction>(
    initialState = run {
        val userState = authRepository.userStateFlow.value
        val accountSummaries = userState?.toAccountSummaries().orEmpty().toImmutableList()
        val activeAccount = userState?.activeAccount ?: run {
            // We use this empty account to avoid a crash that can occur during a race condition.
            // The state-based navigation brought us here but the UserState has now been set to
            // null, we just need to wait here a short while longer and state-based navigation will
            // get us out of here.
            UserState.EMPTY_ACCOUNT
        }
        val activeAccountSummary = activeAccount.toAccountSummary(isActive = true)
        val vaultFilterData = activeAccount.toVaultFilterData(
            isIndividualVaultDisabled = policyManager
                .getActivePolicies(type = PolicyType.ORGANIZATION_DATA_OWNERSHIP)
                .any(),
        )
        VaultState(
            appBarTitle = vaultFilterData.toAppBarTitle(),
            initials = activeAccountSummary.initials,
            avatarColorString = activeAccountSummary.avatarColorHex,
            accountSummaries = accountSummaries,
            vaultFilterData = vaultFilterData,
            viewState = VaultState.ViewState.Loading,
            isIconLoadingDisabled = settingsRepository.isIconLoadingDisabled,
            isPremium = activeAccount.isPremium,
            isPremiumTrialActive = activeAccount.isPremiumTrialActive,
            isPullToRefreshSettingEnabled = settingsRepository.getPullToRefreshEnabledFlow().value,
            baseIconUrl = activeAccount.environment.baseIconUrl,
            hasMasterPassword = activeAccount.hasMasterPassword,
            isRefreshing = false,
            showImportActionCard = false,
            flightRecorderSnackBar = settingsRepository
                .flightRecorderData
                .toSnackbarData(clock = clock),
            restrictItemTypesPolicyOrgIds = emptyList(),
            cipherDecryptionFailureIds = persistentListOf(),
            hasShownDecryptionFailureAlert = false,
            isIntroducingArchiveActionCardDismissed = settingsRepository
                .getIntroducingArchiveActionCardDismissedFlow()
                .value,
            autofillPromptStatus = autofillPromptManager
                .vaultAutofillPromptFlow
                .value
                .takeIf { featureFlagManager.getFeatureFlag(FlagKey.AutofillOffBanner) },
            validTotpIds = persistentSetOf(),
            collapsedSections = settingsRepository.collapsedVaultSections.toImmutableSet(),
            policyBanner = userNotificationPolicyManager.displayData?.let {
                PolicyBanner(
                    organizationId = it.organizationId,
                    header = it.headerText?.asText(),
                    message = it.descriptionText.asText(),
                    buttonText = it.buttonText?.asText(),
                )
            },
        )
    },
) {
    /**
     * Helper for retrieving the selected vault filter type from the state (or a default).
     */
    private val vaultFilterTypeOrDefault: VaultFilterType
        get() = state.vaultFilterData?.selectedVaultFilterType ?: VaultFilterType.AllVaults

    private val currencyFormatter: NumberFormat = NumberFormat.getCurrencyInstance(Locale.US)

    private var premiumPricingJob: Job = Job().apply { complete() }

    init {
        // Force a sync if a KDF update is detected as necessary to ensure we have the latest KDF
        // settings from the server. This handles the case where the user updated their KDF
        // settings on another device. Otherwise, attempt a sync based on the normal criteria.
        if (needsKdfUpdateToMinimums()) {
            mutableStateFlow.update { it.copy(isAwaitingKdfSync = true) }
            viewModelScope.launch {
                vaultRepository.syncForResult(forced = true)
                sendAction(VaultAction.Internal.KdfSyncCompletedReceive)
            }
        } else {
            vaultRepository.syncIfNecessary()
        }

        // Reset the current vault filter type for the current user
        vaultRepository.vaultFilterType = vaultFilterTypeOrDefault
        settingsRepository
            .getPullToRefreshEnabledFlow()
            .map { VaultAction.Internal.PullToRefreshEnableReceive(it) }
            .onEach(::sendAction)
            .launchIn(viewModelScope)

        settingsRepository
            .isIconLoadingDisabledFlow
            .map { VaultAction.Internal.IconLoadingSettingReceive(it) }
            .onEach(::sendAction)
            .launchIn(viewModelScope)

        vaultRepository
            .vaultDataStateFlow
            .map {
                vaultRepository.getValidTotpCipherIds(
                    isPremium = state.isPremium,
                    time = clock.instant(),
                ) to it
            }
            .map { (ids, vaultData) ->
                VaultAction.Internal.VaultDataReceive(
                    validTotpIds = ids,
                    vaultData = vaultData,
                )
            }
            .onEach {
                // When the vault data is received, the current activity is about to
                // be recreated. Adding this delay prevents the dialogs from disappearing.
                delay(VAULT_DATA_RECEIVED_DELAY.milliseconds)
                trySendAction(it)
            }
            .launchIn(viewModelScope)

        authRepository
            .userStateFlow
            .map { VaultAction.Internal.UserStateUpdateReceive(it) }
            .onEach(::sendAction)
            .launchIn(viewModelScope)

        merge(
            snackbarRelayManager
                .getSnackbarDataFlow(SnackbarRelay.LOGIN_SUCCESS)
                .onEach {
                    // When the login success relay is triggered, the current activity is about to
                    // be recreated. Adding this delay prevents the Snackbar from disappearing.
                    delay(timeMillis = LOGIN_SUCCESS_SNACKBAR_DELAY)
                },
            snackbarRelayManager.getSnackbarDataFlow(
                SnackbarRelay.CIPHER_ARCHIVED,
                SnackbarRelay.CIPHER_ARCHIVED_VIEW,
                SnackbarRelay.CIPHER_DELETED,
                SnackbarRelay.CIPHER_DELETED_SOFT,
                SnackbarRelay.CIPHER_RESTORED,
                SnackbarRelay.CIPHER_UPDATED,
                SnackbarRelay.FOLDER_CREATED,
                SnackbarRelay.LOGINS_IMPORTED,
                SnackbarRelay.PREMIUM_UPGRADED,
                SnackbarRelay.LEFT_ORGANIZATION,
                SnackbarRelay.VAULT_MIGRATED_TO_MY_ITEMS,
            ),
        )
            .map { VaultAction.Internal.SnackbarDataReceive(it) }
            .onEach(::sendAction)
            .launchIn(viewModelScope)

        settingsRepository
            .flightRecorderDataFlow
            .map { VaultAction.Internal.FlightRecorderDataReceive(data = it) }
            .onEach(::sendAction)
            .launchIn(viewModelScope)

        settingsRepository
            .getIntroducingArchiveActionCardDismissedFlow()
            .map { VaultAction.Internal.IntroducingArchiveActionCardDismissedFlowReceive(it) }
            .onEach(::sendAction)
            .launchIn(viewModelScope)

        settingsRepository
            .getCollapsedVaultSectionsFlow()
            .map { VaultAction.Internal.CollapsedSectionsReceive(collapsedSections = it) }
            .onEach(::sendAction)
            .launchIn(viewModelScope)

        userNotificationPolicyManager
            .displayDataFlow
            .map { VaultAction.Internal.UserNotificationPolicyReceive(policyInfo = it) }
            .onEach(::sendAction)
            .launchIn(viewModelScope)

        combine(
            autofillPromptManager.vaultAutofillPromptFlow,
            featureFlagManager.getFeatureFlagFlow(FlagKey.AutofillOffBanner),
        ) { autofillPromptStatus, isAutofillOffBannerEnabled ->
            autofillPromptStatus.takeIf { isAutofillOffBannerEnabled }
        }
            .map { VaultAction.Internal.AutofillPromptStatusReceive(autofillPromptStatus = it) }
            .onEach(::sendAction)
            .launchIn(viewModelScope)

        premiumStateManager
            .premiumCardStateFlow
            .map {
                VaultAction.Internal.PremiumUpgradeBannerEligibilityReceive(
                    premiumCard = it,
                )
            }
            .onEach(::sendAction)
            .launchIn(viewModelScope)

        premiumStateManager
            .isUpgradedToPremiumCardEligibleFlow
            .map {
                VaultAction.Internal.UpgradedToPremiumCardEligibilityReceive(isEligible = it)
            }
            .onEach(::sendAction)
            .launchIn(viewModelScope)

        premiumTrialManager
            .premiumTrialStateFlow
            .map { VaultAction.Internal.PremiumTrialStateReceive(premiumTrialState = it) }
            .onEach(::sendAction)
            .launchIn(viewModelScope)

        premiumTrialManager
            .premiumTrialRowStateFlow
            .map { VaultAction.Internal.PremiumTrialRowStateReceive(rowState = it) }
            .onEach(::sendAction)
            .launchIn(viewModelScope)

        premiumStateManager
            .isInAppUpgradeAvailableFlow
            .map { VaultAction.Internal.InAppUpgradeAvailabilityReceive(isAvailable = it) }
            .onEach(::sendAction)
            .launchIn(viewModelScope)

        premiumTrialManager
            .shouldShowPremiumTrialFreePlanDialogFlow
            .map {
                VaultAction.Internal.PremiumTrialFreePlanDialogEligibilityReceive(shouldShow = it)
            }
            .onEach(::sendAction)
            .launchIn(viewModelScope)

        policyManager
            .getActivePoliciesFlow(type = PolicyType.RESTRICTED_ITEM_TYPES)
            .map { policies -> policies.map { it.organizationId } }
            .map { VaultAction.Internal.PolicyUpdateReceive(it) }
            .onEach(::sendAction)
            .launchIn(viewModelScope)

        featureFlagManager.getFeatureFlagFlow(FlagKey.NewItemTypes)
            .map { VaultAction.Internal.NewItemTypesFlagUpdateReceive(isEnabled = it) }
            .onEach(::sendAction)
            .launchIn(viewModelScope)

        featureFlagManager.getFeatureFlagFlow(FlagKey.Vfo1Foundation)
            .map { VaultAction.Internal.Vfo1FoundationFlagUpdateReceive(isEnabled = it) }
            .onEach(::sendAction)
            .launchIn(viewModelScope)

        if (!buildInfoManager.isFdroid) {
            viewModelScope.launch {
                credentialExchangeRegistryManager.register()
            }
        }
        viewModelScope.launch {
            delay(timeMillis = BROWSER_AUTOFILL_DIALOG_DELAY)
            mutableStateFlow.update { vaultState ->
                vaultState.copy(
                    dialog = VaultState.DialogState
                        .ThirdPartyBrowserAutofill(browserAutofillDialogManager.browserCount)
                        .takeIf {
                            vaultState.dialog == null &&
                                !featureFlagManager.getFeatureFlag(FlagKey.AutofillOffBanner) &&
                                browserAutofillDialogManager.shouldShowDialog
                        }
                        ?: vaultState.dialog,
                )
            }
            // Start listening for the trial welcome and the last day reminder only after the
            // browser autofill dialog has had its chance to show, so that they are always the last
            // things shown. They are received together so that the welcome is always known before
            // the reminder, which waits for it.
            combine(
                premiumTrialManager.shouldShowPremiumTrialWelcomeFlow,
                premiumTrialManager.premiumTrialLengthDaysFlow,
                premiumTrialManager.shouldShowPremiumTrialLastDayDialogFlow,
                ::Triple,
            )
                .collect { (shouldShowWelcome, trialLengthDays, shouldShowLastDayDialog) ->
                    sendAction(
                        VaultAction.Internal.PremiumTrialWelcomeEligibilityReceive(
                            shouldShow = shouldShowWelcome,
                            trialLengthDays = trialLengthDays,
                        ),
                    )
                    sendAction(
                        VaultAction.Internal.PremiumTrialLastDayDialogEligibilityReceive(
                            shouldShow = shouldShowLastDayDialog,
                        ),
                    )
                }
        }
    }

    @Suppress("LongMethod")
    override fun handleAction(action: VaultAction) {
        when (action) {
            is VaultAction.AddItemClick -> handleAddItemClick(action)
            is VaultAction.CardGroupClick -> handleCardClick()
            is VaultAction.FolderClick -> handleFolderItemClick(action)
            is VaultAction.CollectionClick -> handleCollectionItemClick(action)
            is VaultAction.IdentityGroupClick -> handleIdentityClick()
            is VaultAction.VerificationCodesClick -> handleVerificationCodeClick()
            is VaultAction.LoginGroupClick -> handleLoginClick()
            is VaultAction.SearchIconClick -> handleSearchIconClick()
            is VaultAction.LockAccountClick -> handleLockAccountClick(action)
            is VaultAction.LogoutAccountClick -> handleLogoutAccountClick(action)
            is VaultAction.SwitchAccountClick -> handleSwitchAccountClick(action)
            is VaultAction.AddAccountClick -> handleAddAccountClick()
            is VaultAction.SyncClick -> handleSyncClick()
            is VaultAction.LockClick -> handleLockClick()
            is VaultAction.VaultFilterTypeSelect -> handleVaultFilterTypeSelect(action)
            is VaultAction.SecureNoteGroupClick -> handleSecureNoteClick()
            is VaultAction.SshKeyGroupClick -> handleSshKeyClick()
            is VaultAction.BankAccountGroupClick -> handleBankAccountClick()
            is VaultAction.LicenseGroupClick -> handleLicenseClick()
            is VaultAction.PassportGroupClick -> handlePassportClick()
            is VaultAction.ArchiveClick -> handleArchiveClick()
            is VaultAction.TrashClick -> handleTrashClick()
            is VaultAction.VaultItemClick -> handleVaultItemClick(action)
            is VaultAction.TryAgainClick -> handleTryAgainClick()
            is VaultAction.DialogDismiss -> handleDialogDismiss()
            is VaultAction.RefreshPull -> handleRefreshPull()
            is VaultAction.OverflowOptionClick -> handleOverflowOptionClick(action)
            is VaultAction.OverflowMasterPasswordRepromptSubmit -> {
                handleOverflowMasterPasswordRepromptSubmit(action)
            }

            is VaultAction.MasterPasswordRepromptSubmit -> {
                handleMasterPasswordRepromptSubmit(action)
            }

            is VaultAction.Internal -> handleInternalAction(action)
            VaultAction.LifecycleResumed -> handleLifecycleResumed()
            VaultAction.SelectAddItemType -> handleSelectAddItemType()
            VaultAction.DismissFlightRecorderSnackbar -> handleDismissFlightRecorderSnackbar()
            VaultAction.FlightRecorderGoToSettingsClick -> handleFlightRecorderGoToSettingsClick()
            is VaultAction.ShareCipherDecryptionErrorClick -> {
                handleShareCipherDecryptionErrorClick(action)
            }

            VaultAction.ShareAllCipherDecryptionErrorsClick -> {
                handleShareAllCipherDecryptionErrorsClick()
            }

            is VaultAction.KdfUpdatePasswordRepromptSubmit -> {
                handleKdfUpdatePasswordRepromptSubmit(action)
            }

            VaultAction.EnableThirdPartyAutofillClick -> handleEnableThirdPartyAutofillClick()
            VaultAction.DismissThirdPartyAutofillDialogClick -> {
                handleDismissThirdPartyAutofillDialogClick()
            }

            VaultAction.UpgradeToPremiumClick -> handleUpgradeToPremiumClick()
            is VaultAction.DismissActionCardClick -> handleDismissActionCardClick(action)
            VaultAction.AutofillActionCardOptOutClick -> handleAutofillActionCardOptOutClick()
            is VaultAction.ActionCardClick -> handleActionCardClick(action)
            is VaultAction.SectionHeaderClick -> handleSectionHeaderClick(action)
            VaultAction.PremiumTrialWelcomeDismiss -> handlePremiumTrialWelcomeDismiss()
            VaultAction.PremiumTrialLastDayDialogDismiss -> {
                handlePremiumTrialLastDayDialogDismiss()
            }

            VaultAction.PremiumTrialLastDayDialogKeepPremiumClick -> {
                handlePremiumTrialLastDayDialogKeepPremiumClick()
            }

            VaultAction.PremiumTrialRowClick -> handlePremiumTrialRowClick()
            VaultAction.PremiumTrialFreePlanDialogDismiss -> {
                handlePremiumTrialFreePlanDialogDismiss()
            }
        }
    }

    private fun handlePremiumTrialWelcomeDismiss() {
        premiumTrialManager.markPremiumTrialWelcomeShown()
        mutableStateFlow.update { it.copy(shouldShowPremiumTrialWelcome = false) }
    }

    private fun handlePremiumTrialLastDayDialogDismiss() {
        premiumTrialManager.markPremiumTrialLastDayDialogShown()
        mutableStateFlow.update { it.copy(shouldShowPremiumTrialLastDayDialog = false) }
    }

    private fun handlePremiumTrialLastDayDialogKeepPremiumClick() {
        handlePremiumTrialLastDayDialogDismiss()
        handleUpgradeToPremiumClick()
    }

    private fun handlePremiumTrialRowClick() {
        sendEvent(VaultEvent.NavigateToPremiumTrial)
    }

    private fun handlePremiumTrialFreePlanDialogDismiss() {
        premiumTrialManager.markPremiumTrialFreePlanDialogShown()
        mutableStateFlow.update { it.copy(shouldShowPremiumTrialFreePlanDialog = false) }
    }

    private fun handleSectionHeaderClick(action: VaultAction.SectionHeaderClick) {
        settingsRepository.toggleVaultSectionCollapsed(section = action.section)
    }

    private fun handleDismissFlightRecorderSnackbar() {
        settingsRepository.dismissFlightRecorderBanner()
    }

    private fun handleFlightRecorderGoToSettingsClick() {
        sendEvent(VaultEvent.NavigateToAbout)
    }

    private fun handleShareCipherDecryptionErrorClick(
        action: VaultAction.ShareCipherDecryptionErrorClick,
    ) {
        sendEvent(
            event = VaultEvent.ShowShareSheet(
                content = action.selectedCipherId,
            ),
        )
    }

    private fun handleShareAllCipherDecryptionErrorsClick() {
        sendEvent(
            event = VaultEvent.ShowShareSheet(
                content = state
                    .cipherDecryptionFailureIds
                    .joinToString(separator = "\n"),
            ),
        )
    }

    private fun handleEnableThirdPartyAutofillClick() {
        browserAutofillDialogManager.delayDialog()
        mutableStateFlow.update { it.copy(dialog = null) }
        sendEvent(VaultEvent.NavigateToAutofillSettings)
    }

    private fun handleDismissThirdPartyAutofillDialogClick() {
        browserAutofillDialogManager.delayDialog()
        mutableStateFlow.update { it.copy(dialog = null) }
    }

    private fun handleUpgradeToPremiumClick() {
        mutableStateFlow.update { it.copy(dialog = null) }
        if (premiumStateManager.isInAppUpgradeAvailable()) {
            sendEvent(VaultEvent.NavigateToUpgradePremium)
        } else {
            val baseUrl = environmentRepository.environment.baseWebVaultUrlOrDefault
            val url = "$baseUrl/#/settings/subscription/premium?callToAction=upgradeToPremium"
            sendEvent(VaultEvent.NavigateToUrl(url = url))
        }
    }

    private fun handleDismissActionCardClick(action: VaultAction.DismissActionCardClick) {
        when (action.actionCard) {
            VaultState.ActionCardState.UpgradedToPremium -> {
                premiumStateManager.dismissUpgradedToPremiumCard()
            }

            VaultState.ActionCardState.UpgradePremium -> {
                premiumStateManager.dismissPremiumUpgradeBanner()
            }

            VaultState.ActionCardState.PremiumNeedsAttention -> {
                // No-op: The user must address the issue
            }

            VaultState.ActionCardState.IntroducingArchive -> {
                settingsRepository.dismissIntroducingArchiveActionCard()
            }

            is VaultState.ActionCardState.ImportItems -> {
                firstTimeActionManager.storeShowImportLoginsSettingsBadge(showBadge = true)
                if (!state.showImportActionCard) return
                firstTimeActionManager.storeShowImportLogins(showImportLogins = false)
            }

            is VaultState.ActionCardState.VaultPolicyBanner -> {
                userNotificationPolicyManager.dismissBanner()
            }

            VaultState.ActionCardState.SetUpAutofill,
            is VaultState.ActionCardState.TurnOnBrowserAutofill,
                -> {
                autofillPromptManager.snoozeVaultPrompt()
            }
        }
    }

    private fun handleAutofillActionCardOptOutClick() {
        autofillPromptManager.optOutOfVaultPrompt()
    }

    private fun handleActionCardClick(action: VaultAction.ActionCardClick) {
        when (val actionCard = action.actionCard) {
            VaultState.ActionCardState.UpgradedToPremium -> {
                premiumStateManager.dismissUpgradedToPremiumCard()
                sendEvent(VaultEvent.NavigateToUrl(url = UPGRADED_TO_PREMIUM_LEARN_MORE_URL))
            }

            VaultState.ActionCardState.UpgradePremium -> {
                sendEvent(VaultEvent.NavigateToUpgradePremium)
            }

            VaultState.ActionCardState.PremiumNeedsAttention -> {
                sendEvent(VaultEvent.NavigateToUpgradePremium)
            }

            VaultState.ActionCardState.IntroducingArchive -> {
                settingsRepository.dismissIntroducingArchiveActionCard()
                sendEvent(VaultEvent.NavigateToItemListing(VaultItemListingType.Archive))
            }

            is VaultState.ActionCardState.ImportItems -> {
                sendEvent(VaultEvent.NavigateToImportLogins)
            }

            is VaultState.ActionCardState.VaultPolicyBanner -> {
                organizationEventManager.trackEvent(
                    event = OrganizationEvent.OrganizationUserNotificationBannerActionClicked(
                        organizationId = actionCard.organizationId,
                    ),
                )
                userNotificationPolicyManager.dismissBanner()
            }

            VaultState.ActionCardState.SetUpAutofill -> {
                sendEvent(VaultEvent.NavigateToSetupAutofill)
            }

            is VaultState.ActionCardState.TurnOnBrowserAutofill -> {
                sendEvent(VaultEvent.NavigateToSetupBrowserAutofill)
            }
        }
    }

    private fun handleSelectAddItemType() {
        val isNewItemTypesEnabled = state.isNewItemTypesEnabled
        // If policy is enable for any organization, exclude the card option
        val excludedOptions = persistentListOfNotNull(
            CreateVaultItemType.SSH_KEY,
            CreateVaultItemType.CARD.takeUnless {
                state.restrictItemTypesPolicyOrgIds.isEmpty()
            },
            CreateVaultItemType.BANK_ACCOUNT.takeUnless { isNewItemTypesEnabled },
            CreateVaultItemType.LICENSE.takeUnless { isNewItemTypesEnabled },
            CreateVaultItemType.PASSPORT.takeUnless { isNewItemTypesEnabled },
        )

        mutableStateFlow.update {
            it.copy(
                dialog = VaultState.DialogState.SelectVaultAddItemType(excludedOptions),
            )
        }
    }

    private fun handleLifecycleResumed() {
        when (specialCircumstanceManager.specialCircumstance) {
            is SpecialCircumstance.SearchShortcut -> {
                sendEvent(VaultEvent.NavigateToVaultSearchScreen)
                // not clearing SpecialCircumstance as it contains necessary data
                return
            }

            is SpecialCircumstance.VerificationCodeShortcut -> {
                sendEvent(VaultEvent.NavigateToVerificationCodeScreen)
                specialCircumstanceManager.specialCircumstance = null
                return
            }

            else -> Unit
        }

        if (reviewPromptManager.shouldPromptForAppReview()) {
            sendEvent(VaultEvent.PromptForAppReview)
        }
    }

    private fun handleIconLoadingSettingReceive(
        action: VaultAction.Internal.IconLoadingSettingReceive,
    ) {
        mutableStateFlow.update {
            it.copy(isIconLoadingDisabled = action.isIconLoadingDisabled)
        }

        updateViewState(
            vaultData = vaultRepository.vaultDataStateFlow.value,
            validTotpIds = state.validTotpIds,
        )
    }

    private fun handleAddItemClick(action: VaultAction.AddItemClick) {
        when (val vaultItemType = action.type) {
            CreateVaultItemType.LOGIN,
            CreateVaultItemType.CARD,
            CreateVaultItemType.IDENTITY,
            CreateVaultItemType.SECURE_NOTE,
            CreateVaultItemType.SSH_KEY,
            CreateVaultItemType.BANK_ACCOUNT,
            CreateVaultItemType.LICENSE,
            CreateVaultItemType.PASSPORT,
                -> {
                vaultItemType
                    .toVaultItemCipherTypeOrNull()
                    ?.let {
                        sendEvent(
                            VaultEvent.NavigateToAddItemScreen(
                                type = it,
                            ),
                        )
                    }
            }

            CreateVaultItemType.FOLDER -> {
                sendEvent(
                    VaultEvent.NavigateToAddFolder,
                )
            }
        }
    }

    private fun handleCardClick() {
        sendEvent(
            VaultEvent.NavigateToItemListing(VaultItemListingType.Card),
        )
    }

    private fun handleFolderItemClick(action: VaultAction.FolderClick) {
        sendEvent(
            VaultEvent.NavigateToItemListing(
                VaultItemListingType.Folder(action.folderItem.id),
            ),
        )
    }

    private fun handleCollectionItemClick(action: VaultAction.CollectionClick) {
        sendEvent(
            VaultEvent.NavigateToItemListing(
                VaultItemListingType.Collection(action.collectionItem.id),
            ),
        )
    }

    private fun handleVerificationCodeClick() {
        sendEvent(VaultEvent.NavigateToVerificationCodeScreen)
    }

    private fun handleIdentityClick() {
        sendEvent(VaultEvent.NavigateToItemListing(VaultItemListingType.Identity))
    }

    private fun handleLoginClick() {
        sendEvent(VaultEvent.NavigateToItemListing(VaultItemListingType.Login))
    }

    private fun handleSearchIconClick() {
        sendEvent(VaultEvent.NavigateToVaultSearchScreen)
    }

    private fun handleLockAccountClick(action: VaultAction.LockAccountClick) {
        vaultRepository.lockVault(userId = action.accountSummary.userId, isUserInitiated = true)
    }

    private fun handleLogoutAccountClick(action: VaultAction.LogoutAccountClick) {
        authRepository.logout(
            userId = action.accountSummary.userId,
            reason = LogoutReason.Click(source = "VaultViewModel"),
        )
        mutableStateFlow.update {
            it.copy(isSwitchingAccounts = action.accountSummary.isActive)
        }
    }

    private fun handleSwitchAccountClick(action: VaultAction.SwitchAccountClick) {
        val isSwitchingAccounts =
            when (authRepository.switchAccount(userId = action.accountSummary.userId)) {
                SwitchAccountResult.AccountSwitched -> true
                SwitchAccountResult.NoChange -> false
            }
        mutableStateFlow.update {
            it.copy(isSwitchingAccounts = isSwitchingAccounts)
        }
    }

    private fun handleAddAccountClick() {
        authRepository.hasPendingAccountAddition = true
    }

    private fun handleSyncClick() {
        if (networkConnectionManager.isNetworkConnected) {
            mutableStateFlow.update {
                it.copy(dialog = VaultState.DialogState.Syncing)
            }
            syncForResult(forced = true, isManualSync = true)
        } else {
            mutableStateFlow.update {
                it.copy(
                    dialog = VaultState.DialogState.Error(
                        BitwardenString.internet_connection_required_title.asText(),
                        BitwardenString.internet_connection_required_message.asText(),
                    ),
                )
            }
        }
    }

    private fun handleLockClick() {
        vaultRepository.lockVaultForCurrentUser(isUserInitiated = true)
    }

    private fun handleVaultFilterTypeSelect(action: VaultAction.VaultFilterTypeSelect) {
        // Update the current filter
        vaultRepository.vaultFilterType = action.vaultFilterType

        mutableStateFlow.update {
            it.copy(
                vaultFilterData = it.vaultFilterData?.copy(
                    selectedVaultFilterType = action.vaultFilterType,
                ),
            )
        }

        // Re-process the current vault data with the new filter
        updateViewState(
            vaultData = vaultRepository.vaultDataStateFlow.value,
            validTotpIds = state.validTotpIds,
        )
    }

    private fun handleArchiveClick() {
        val archivedItemsCount = (state.viewState as? VaultState.ViewState.Content)
            ?.archivedItemsCount
            ?: 0
        if (state.isPremium || archivedItemsCount > 0) {
            // We still navigate even if the user does not have Premium, since they have previously
            // archived ciphers to view.
            sendEvent(VaultEvent.NavigateToItemListing(VaultItemListingType.Archive))
        } else {
            mutableStateFlow.update {
                it.copy(
                    dialog = VaultState.DialogState.ArchiveRequiresPremium(
                        isInAppUpgradeAvailable = premiumStateManager.isInAppUpgradeAvailable(),
                    ),
                )
            }
        }
    }

    private fun handleTrashClick() {
        sendEvent(VaultEvent.NavigateToItemListing(VaultItemListingType.Trash))
    }

    private fun handleSecureNoteClick() {
        sendEvent(VaultEvent.NavigateToItemListing(VaultItemListingType.SecureNote))
    }

    private fun handleSshKeyClick() {
        sendEvent(VaultEvent.NavigateToItemListing(VaultItemListingType.SshKey))
    }

    private fun handleLicenseClick() {
        sendEvent(VaultEvent.NavigateToItemListing(VaultItemListingType.License))
    }

    private fun handlePassportClick() {
        sendEvent(VaultEvent.NavigateToItemListing(VaultItemListingType.Passport))
    }

    private fun handleBankAccountClick() {
        sendEvent(VaultEvent.NavigateToItemListing(VaultItemListingType.BankAccount))
    }

    private fun handleVaultItemClick(action: VaultAction.VaultItemClick) {
        if (action.vaultItem.hasDecryptionError) {
            showCipherDecryptionErrorItemClick(itemId = action.vaultItem.id)
            return
        }

        sendEvent(
            event = VaultEvent.NavigateToVaultItem(
                itemId = action.vaultItem.id,
                type = action.vaultItem.type,
            ),
        )
    }

    private fun handleTryAgainClick() {
        mutableStateFlow.update {
            it.copy(dialog = VaultState.DialogState.Syncing)
        }
        syncForResult(forced = true, isManualSync = true)
    }

    private fun handleDialogDismiss() {
        mutableStateFlow.update {
            it.copy(dialog = null)
        }
    }

    @Suppress("MagicNumber")
    private fun handleRefreshPull() {
        mutableStateFlow.update { it.copy(isRefreshing = true) }
        viewModelScope.launch {
            delay(250.milliseconds)
            if (networkConnectionManager.isNetworkConnected) {
                sendAction(
                    VaultAction.Internal.SyncResultReceive(
                        result = vaultRepository.syncForResult(forced = false),
                        isManualSync = false,
                    ),
                )
            } else {
                sendAction(VaultAction.Internal.InternetConnectionErrorReceived)
            }
        }
    }

    private fun syncForResult(forced: Boolean, isManualSync: Boolean) {
        viewModelScope.launch {
            sendAction(
                VaultAction.Internal.SyncResultReceive(
                    result = vaultRepository.syncForResult(forced = forced),
                    isManualSync = isManualSync,
                ),
            )
        }
    }

    private fun handleOverflowOptionClick(action: VaultAction.OverflowOptionClick) {
        when (val overflowAction = action.overflowAction) {
            is ListingItemOverflowAction.VaultAction.CopyNoteClick -> {
                handleCopyNoteClick(overflowAction)
            }

            is ListingItemOverflowAction.VaultAction.CopyNumberClick -> {
                handleCopyNumberClick(overflowAction)
            }

            is ListingItemOverflowAction.VaultAction.CopyAccountNumberClick -> {
                handleCopyAccountNumberClick(overflowAction)
            }

            is ListingItemOverflowAction.VaultAction.CopyRoutingNumberClick -> {
                handleCopyRoutingNumberClick(overflowAction)
            }

            is ListingItemOverflowAction.VaultAction.CopyLicenseNumberClick -> {
                handleCopyLicenseNumberClick(overflowAction)
            }

            is ListingItemOverflowAction.VaultAction.CopyPassportNumberClick -> {
                handleCopyPassportNumberClick(overflowAction)
            }

            is ListingItemOverflowAction.VaultAction.CopyPasswordClick -> {
                handleCopyPasswordClick(overflowAction)
            }

            is ListingItemOverflowAction.VaultAction.CopySecurityCodeClick -> {
                handleCopySecurityCodeClick(overflowAction)
            }

            is ListingItemOverflowAction.VaultAction.CopyTotpClick -> {
                handleCopyTotpClick(overflowAction)
            }

            is ListingItemOverflowAction.VaultAction.CopyUsernameClick -> {
                handleCopyUsernameClick(overflowAction)
            }

            is ListingItemOverflowAction.VaultAction.EditClick -> {
                handleEditClick(overflowAction)
            }

            is ListingItemOverflowAction.VaultAction.LaunchClick -> {
                handleLaunchClick(overflowAction)
            }

            is ListingItemOverflowAction.VaultAction.ViewClick -> {
                handleViewClick(overflowAction)
            }

            is ListingItemOverflowAction.VaultAction.ArchiveClick -> {
                handleArchiveClick(overflowAction)
            }

            is ListingItemOverflowAction.VaultAction.UnarchiveClick -> {
                handleUnarchiveClick(overflowAction)
            }
        }
    }

    private fun handleOverflowMasterPasswordRepromptSubmit(
        action: VaultAction.OverflowMasterPasswordRepromptSubmit,
    ) {
        viewModelScope.launch {
            val result = authRepository.validatePassword(action.password)
            sendAction(
                VaultAction.Internal.OverflowValidatePasswordResultReceive(
                    overflowAction = action.overflowAction,
                    result = result,
                ),
            )
        }
    }

    private fun handleMasterPasswordRepromptSubmit(
        action: VaultAction.MasterPasswordRepromptSubmit,
    ) {
        viewModelScope.launch {
            val result = authRepository.validatePassword(password = action.password)
            sendAction(
                VaultAction.Internal.ValidatePasswordResultReceive(
                    item = action.item,
                    result = result,
                ),
            )
        }
    }

    private fun handleCopyNoteClick(action: ListingItemOverflowAction.VaultAction.CopyNoteClick) {
        viewModelScope.launch {
            getCipherForCopyOrNull(action.cipherId)?.let {
                clipboardManager.setText(
                    text = it.notes.orEmpty(),
                    toastDescriptorOverride = BitwardenString.notes.asText(),
                )
            }
        }
    }

    private fun handleCopyNumberClick(
        action: ListingItemOverflowAction.VaultAction.CopyNumberClick,
    ) {
        viewModelScope.launch {
            getCipherForCopyOrNull(cipherId = action.cipherId)?.let {
                clipboardManager.setText(
                    text = it.card?.number.orEmpty(),
                    toastDescriptorOverride = BitwardenString.number.asText(),
                )
            }
        }
    }

    private fun handleCopyAccountNumberClick(
        action: ListingItemOverflowAction.VaultAction.CopyAccountNumberClick,
    ) {
        viewModelScope.launch {
            getCipherForCopyOrNull(cipherId = action.cipherId)
                ?.bankAccount
                ?.accountNumber
                ?.takeIf { it.isNotBlank() }
                ?.let {
                    clipboardManager.setText(
                        text = it,
                        toastDescriptorOverride = BitwardenString.account_number.asText(),
                    )
                }
        }
    }

    private fun handleCopyRoutingNumberClick(
        action: ListingItemOverflowAction.VaultAction.CopyRoutingNumberClick,
    ) {
        viewModelScope.launch {
            getCipherForCopyOrNull(cipherId = action.cipherId)
                ?.bankAccount
                ?.routingNumber
                ?.takeIf { it.isNotBlank() }
                ?.let {
                    clipboardManager.setText(
                        text = it,
                        toastDescriptorOverride = BitwardenString.routing_number.asText(),
                    )
                }
        }
    }

    private fun handleCopyLicenseNumberClick(
        action: ListingItemOverflowAction.VaultAction.CopyLicenseNumberClick,
    ) {
        viewModelScope.launch {
            getCipherForCopyOrNull(action.cipherId)
                ?.driversLicense
                ?.licenseNumber
                ?.takeIf { it.isNotBlank() }
                ?.let {
                    clipboardManager.setText(
                        text = it,
                        toastDescriptorOverride = BitwardenString.license_number.asText(),
                    )
                }
        }
    }

    private fun handleCopyPassportNumberClick(
        action: ListingItemOverflowAction.VaultAction.CopyPassportNumberClick,
    ) {
        viewModelScope.launch {
            getCipherForCopyOrNull(action.cipherId)
                ?.passport
                ?.passportNumber
                ?.takeIf { it.isNotBlank() }
                ?.let {
                    clipboardManager.setText(
                        text = it,
                        toastDescriptorOverride = BitwardenString.passport_number.asText(),
                    )
                }
        }
    }

    private fun handleCopyPasswordClick(
        action: ListingItemOverflowAction.VaultAction.CopyPasswordClick,
    ) {
        viewModelScope.launch {
            getCipherForCopyOrNull(cipherId = action.cipherId)?.let {
                clipboardManager.setText(
                    text = it.login?.password.orEmpty(),
                    toastDescriptorOverride = BitwardenString.password.asText(),
                )
                organizationEventManager.trackEvent(
                    event = OrganizationEvent.CipherClientCopiedPassword(
                        cipherId = action.cipherId,
                    ),
                )
            }
        }
    }

    private fun handleCopySecurityCodeClick(
        action: ListingItemOverflowAction.VaultAction.CopySecurityCodeClick,
    ) {
        viewModelScope.launch {
            getCipherForCopyOrNull(cipherId = action.cipherId)?.let {
                clipboardManager.setText(
                    text = it.card?.code.orEmpty(),
                    toastDescriptorOverride = BitwardenString.security_code.asText(),
                )
                organizationEventManager.trackEvent(
                    event = OrganizationEvent.CipherClientCopiedCardCode(
                        cipherId = action.cipherId,
                    ),
                )
            }
        }
    }

    private fun handleCopyTotpClick(
        action: ListingItemOverflowAction.VaultAction.CopyTotpClick,
    ) {
        viewModelScope.launch {
            val result = vaultRepository.generateTotp(action.cipherId, clock.instant())
            sendAction(VaultAction.Internal.GenerateTotpResultReceive(result))
        }
    }

    private fun handleCopyUsernameClick(
        action: ListingItemOverflowAction.VaultAction.CopyUsernameClick,
    ) {
        clipboardManager.setText(
            text = action.username,
            toastDescriptorOverride = BitwardenString.username.asText(),
        )
    }

    private fun handleEditClick(action: ListingItemOverflowAction.VaultAction.EditClick) {
        sendEvent(
            event = VaultEvent.NavigateToEditVaultItem(
                itemId = action.cipherId,
                type = action.cipherType.toVaultItemCipherType(),
            ),
        )
    }

    private fun handleLaunchClick(action: ListingItemOverflowAction.VaultAction.LaunchClick) {
        sendEvent(VaultEvent.NavigateToUrl(action.url))
    }

    private fun handleViewClick(action: ListingItemOverflowAction.VaultAction.ViewClick) {
        sendEvent(
            event = VaultEvent.NavigateToVaultItem(
                itemId = action.cipherId,
                type = action.cipherType.toVaultItemCipherType(),
            ),
        )
    }

    private fun handleArchiveClick(action: ListingItemOverflowAction.VaultAction.ArchiveClick) {
        if (!state.isPremium) {
            mutableStateFlow.update {
                it.copy(
                    dialog = VaultState.DialogState.ArchiveRequiresPremium(
                        isInAppUpgradeAvailable = premiumStateManager.isInAppUpgradeAvailable(),
                    ),
                )
            }
            return
        }
        mutableStateFlow.update {
            it.copy(
                dialog = VaultState.DialogState.Loading(
                    message = BitwardenString.archiving.asText(),
                ),
            )
        }
        viewModelScope.launch {
            getCipherForCopyOrNull(cipherId = action.cipherId)?.let {
                sendAction(
                    VaultAction.Internal.ArchiveCipherReceive(
                        result = vaultRepository.archiveCipher(
                            cipherId = action.cipherId,
                            cipherView = it,
                        ),
                    ),
                )
            }
        }
    }

    private fun handleUnarchiveClick(action: ListingItemOverflowAction.VaultAction.UnarchiveClick) {
        mutableStateFlow.update {
            it.copy(
                dialog = VaultState.DialogState.Loading(
                    message = BitwardenString.unarchiving.asText(),
                ),
            )
        }
        viewModelScope.launch {
            getCipherForCopyOrNull(cipherId = action.cipherId)?.let {
                sendAction(
                    VaultAction.Internal.UnarchiveCipherReceive(
                        result = vaultRepository.unarchiveCipher(
                            cipherId = action.cipherId,
                            cipherView = it,
                        ),
                    ),
                )
            }
        }
    }

    private fun showCipherDecryptionErrorItemClick(itemId: String) {
        mutableStateFlow.update {
            it.copy(
                dialog = VaultState.DialogState.CipherDecryptionError(
                    title = BitwardenString.decryption_error.asText(),
                    message = BitwardenString
                        .bitwarden_could_not_decrypt_this_vault_item_description_long.asText(),
                    selectedCipherId = itemId,
                ),
            )
        }
    }

    @Suppress("LongMethod")
    private fun handleInternalAction(action: VaultAction.Internal) {
        when (action) {
            is VaultAction.Internal.GenerateTotpResultReceive -> {
                handleGenerateTotpResultReceive(action)
            }

            is VaultAction.Internal.PullToRefreshEnableReceive -> {
                handlePullToRefreshEnableReceive(action)
            }

            is VaultAction.Internal.UserStateUpdateReceive -> handleUserStateUpdateReceive(action)
            is VaultAction.Internal.VaultDataReceive -> handleVaultDataReceive(action)
            is VaultAction.Internal.IconLoadingSettingReceive -> handleIconLoadingSettingReceive(
                action,
            )

            is VaultAction.Internal.OverflowValidatePasswordResultReceive -> {
                handleOverflowValidatePasswordResultReceive(action)
            }

            is VaultAction.Internal.ValidatePasswordResultReceive -> {
                handleValidatePasswordResultReceive(action)
            }

            is VaultAction.Internal.SnackbarDataReceive -> handleSnackbarDataReceive(action)

            VaultAction.Internal.InternetConnectionErrorReceived -> {
                handleInternetConnectionErrorReceived()
            }

            is VaultAction.Internal.FlightRecorderDataReceive -> {
                handleFlightRecorderDataReceive(action)
            }

            is VaultAction.Internal.PolicyUpdateReceive -> {
                handlePolicyUpdateReceive(action)
            }

            is VaultAction.Internal.DecryptionErrorReceive -> {
                handleDecryptionErrorReceive(action)
            }

            is VaultAction.Internal.UpdatedKdfToMinimumsReceived -> {
                handleUpdatedKdfToMinimumsReceived(action)
            }

            is VaultAction.Internal.KdfSyncCompletedReceive -> {
                handleKdfSyncCompletedReceive()
            }

            is VaultAction.Internal.SyncResultReceive -> handleSyncResultReceive(action)

            is VaultAction.Internal.NewItemTypesFlagUpdateReceive -> {
                handleNewItemTypesFlagUpdateReceive(action)
            }

            is VaultAction.Internal.Vfo1FoundationFlagUpdateReceive -> {
                handleVfo1FoundationFlagUpdateReceive(action)
            }

            is VaultAction.Internal.ArchiveCipherReceive -> handleArchiveCipherReceive(action)
            is VaultAction.Internal.UnarchiveCipherReceive -> handleUnarchiveCipherReceive(action)
            is VaultAction.Internal.IntroducingArchiveActionCardDismissedFlowReceive -> {
                handleIntroducingArchiveActionCardDismissedFlowReceive(action)
            }

            is VaultAction.Internal.AutofillPromptStatusReceive -> {
                handleAutofillPromptStatusReceive(action)
            }

            is VaultAction.Internal.CollapsedSectionsReceive -> {
                handleCollapsedSectionsReceive(action)
            }

            is VaultAction.Internal.PremiumUpgradeBannerEligibilityReceive -> {
                handlePremiumUpgradeBannerEligibilityReceive(action)
            }

            is VaultAction.Internal.UpgradedToPremiumCardEligibilityReceive -> {
                handleUpgradedToPremiumCardEligibilityReceive(action)
            }

            is VaultAction.Internal.PremiumTrialStateReceive -> {
                handlePremiumTrialStateReceive(action)
            }

            is VaultAction.Internal.PremiumTrialRowStateReceive -> {
                handlePremiumTrialRowStateReceive(action)
            }

            is VaultAction.Internal.InAppUpgradeAvailabilityReceive -> {
                handleInAppUpgradeAvailabilityReceive(action)
            }

            is VaultAction.Internal.PremiumTrialWelcomeEligibilityReceive -> {
                handlePremiumTrialWelcomeEligibilityReceive(action)
            }

            is VaultAction.Internal.PremiumTrialLastDayDialogEligibilityReceive -> {
                handlePremiumTrialLastDayDialogEligibilityReceive(action)
            }

            is VaultAction.Internal.PremiumTrialFreePlanDialogEligibilityReceive -> {
                handlePremiumTrialFreePlanDialogEligibilityReceive(action)
            }

            is VaultAction.Internal.PremiumPricingResultReceive -> {
                handlePremiumPricingResultReceive(action)
            }

            is VaultAction.Internal.UserNotificationPolicyReceive -> {
                handleUserNotificationPolicyReceive(action)
            }
        }
    }

    private fun handleSyncResultReceive(action: VaultAction.Internal.SyncResultReceive) {
        when (action.result) {
            is SyncVaultDataResult.Success -> {
                sendEvent(VaultEvent.ShowSnackbar(BitwardenString.syncing_complete.asText()))
                mutableStateFlow.update {
                    it.copy(
                        dialog = it.dialog.takeUnless { dialog ->
                            dialog == VaultState.DialogState.Syncing
                        },
                        isRefreshing = false,
                    )
                }
            }

            is SyncVaultDataResult.Error -> {
                if (action.isManualSync) {
                    mutableStateFlow.update {
                        it.copy(
                            dialog = VaultState.DialogState.SyncError(
                                title = BitwardenString.vault_sync_unsuccessful.asText(),
                                message = BitwardenString.vault_sync_failed_description.asText(),
                            ),
                            isRefreshing = false,
                        )
                    }
                } else {
                    sendEvent(
                        VaultEvent.ShowSnackbar(BitwardenString.vault_sync_unsuccessful.asText()),
                    )
                    mutableStateFlow.update { it.copy(isRefreshing = false) }
                }
            }
        }
    }

    private fun handleKdfSyncCompletedReceive() {
        mutableStateFlow.update { it.copy(isAwaitingKdfSync = false) }
        if (needsKdfUpdateToMinimums()) {
            mutableStateFlow.update {
                @Suppress("MaxLineLength")
                it.copy(
                    dialog = VaultState.DialogState.VaultLoadKdfUpdateRequired(
                        title = BitwardenString.update_your_encryption_settings.asText(),
                        message = BitwardenString
                            .the_new_recommended_encryption_settings_will_improve_your_account_desc_long
                            .asText(),
                    ),
                )
            }
        }
    }

    private fun handleUpdatedKdfToMinimumsReceived(
        action: VaultAction.Internal.UpdatedKdfToMinimumsReceived,
    ) {
        mutableStateFlow.update {
            it.copy(dialog = null)
        }

        when (val result = action.result) {
            UpdateKdfMinimumsResult.ActiveAccountNotFound -> {
                showGenericError(
                    message = BitwardenString.kdf_update_failed_active_account_not_found.asText(),
                )
                Timber.e(message = "Failed to update kdf to minimums: Active account not found")
            }

            is UpdateKdfMinimumsResult.Error -> {
                showGenericError(
                    message = BitwardenString
                        .an_error_occurred_while_trying_to_update_your_kdf_settings
                        .asText(),
                    error = result.error,
                )
                Timber.e(result.error, message = "Failed to update kdf to minimums.")
            }

            UpdateKdfMinimumsResult.Success -> {
                sendEvent(
                    event = VaultEvent.ShowSnackbar(
                        data = BitwardenSnackbarData(
                            message = BitwardenString.encryption_settings_updated.asText(),
                        ),
                    ),
                )
            }
        }
    }

    private fun handleNewItemTypesFlagUpdateReceive(
        action: VaultAction.Internal.NewItemTypesFlagUpdateReceive,
    ) {
        mutableStateFlow.update {
            it.copy(isNewItemTypesEnabled = action.isEnabled)
        }

        vaultRepository.vaultDataStateFlow.value.data?.let { vaultData ->
            updateVaultState(
                vaultData = vaultData,
                dialog = state.dialog,
                validTotpIds = state.validTotpIds,
            )
        }
    }

    private fun handleVfo1FoundationFlagUpdateReceive(
        action: VaultAction.Internal.Vfo1FoundationFlagUpdateReceive,
    ) {
        mutableStateFlow.update {
            it.copy(isVfo1FoundationEnabled = action.isEnabled)
        }

        vaultRepository.vaultDataStateFlow.value.data?.let { vaultData ->
            updateVaultState(
                vaultData = vaultData,
                dialog = state.dialog,
                validTotpIds = state.validTotpIds,
            )
        }
    }

    private fun handleArchiveCipherReceive(action: VaultAction.Internal.ArchiveCipherReceive) {
        when (val result = action.result) {
            is ArchiveCipherResult.Error -> {
                mutableStateFlow.update {
                    it.copy(
                        dialog = VaultState.DialogState.Error(
                            title = BitwardenString.an_error_has_occurred.asText(),
                            message = result.errorMessage?.asText()
                                ?: BitwardenString.unable_to_archive_selected_item.asText(),
                            error = result.error,
                        ),
                    )
                }
            }

            ArchiveCipherResult.Success -> {
                mutableStateFlow.update { it.copy(dialog = null) }
                sendEvent(VaultEvent.ShowSnackbar(BitwardenString.item_moved_to_archived.asText()))
            }
        }
    }

    private fun handleUnarchiveCipherReceive(action: VaultAction.Internal.UnarchiveCipherReceive) {
        when (val result = action.result) {
            is UnarchiveCipherResult.Error -> {
                mutableStateFlow.update {
                    it.copy(
                        dialog = VaultState.DialogState.Error(
                            title = BitwardenString.an_error_has_occurred.asText(),
                            message = result.errorMessage?.asText()
                                ?: BitwardenString.unable_to_unarchive_selected_item.asText(),
                            error = result.error,
                        ),
                    )
                }
            }

            UnarchiveCipherResult.Success -> {
                mutableStateFlow.update { it.copy(dialog = null) }
                sendEvent(VaultEvent.ShowSnackbar(BitwardenString.item_moved_to_vault.asText()))
            }
        }
    }

    private fun handleIntroducingArchiveActionCardDismissedFlowReceive(
        action: VaultAction.Internal.IntroducingArchiveActionCardDismissedFlowReceive,
    ) {
        mutableStateFlow.update {
            it.copy(isIntroducingArchiveActionCardDismissed = action.isDismissed)
        }
    }

    private fun handleAutofillPromptStatusReceive(
        action: VaultAction.Internal.AutofillPromptStatusReceive,
    ) {
        mutableStateFlow.update { it.copy(autofillPromptStatus = action.autofillPromptStatus) }
    }

    private fun handleCollapsedSectionsReceive(
        action: VaultAction.Internal.CollapsedSectionsReceive,
    ) {
        mutableStateFlow.update {
            it.copy(collapsedSections = action.collapsedSections.toImmutableSet())
        }
    }

    private fun handlePremiumUpgradeBannerEligibilityReceive(
        action: VaultAction.Internal.PremiumUpgradeBannerEligibilityReceive,
    ) {
        mutableStateFlow.update {
            it.copy(premiumCard = action.premiumCard)
        }
    }

    private fun handleUpgradedToPremiumCardEligibilityReceive(
        action: VaultAction.Internal.UpgradedToPremiumCardEligibilityReceive,
    ) {
        mutableStateFlow.update {
            it.copy(isUpgradedToPremiumCardEligible = action.isEligible)
        }
    }

    private fun handlePremiumTrialStateReceive(
        action: VaultAction.Internal.PremiumTrialStateReceive,
    ) {
        val activeTrial = action.premiumTrialState as? PremiumTrialState.Active
        mutableStateFlow.update { it.copy(premiumTrialDaysRemaining = activeTrial?.daysRemaining) }
    }

    private fun handlePremiumTrialRowStateReceive(
        action: VaultAction.Internal.PremiumTrialRowStateReceive,
    ) {
        mutableStateFlow.update { it.copy(premiumTrialRow = action.rowState.toPremiumTrialRow()) }
    }

    private fun handleInAppUpgradeAvailabilityReceive(
        action: VaultAction.Internal.InAppUpgradeAvailabilityReceive,
    ) {
        mutableStateFlow.update { it.copy(isInAppUpgradeAvailable = action.isAvailable) }
        fetchPremiumPricingIfNeeded()
    }

    private fun handlePremiumTrialWelcomeEligibilityReceive(
        action: VaultAction.Internal.PremiumTrialWelcomeEligibilityReceive,
    ) {
        mutableStateFlow.update {
            it.copy(
                shouldShowPremiumTrialWelcome = action.shouldShow,
                premiumTrialLengthDays = action.trialLengthDays,
            )
        }
    }

    private fun handlePremiumTrialFreePlanDialogEligibilityReceive(
        action: VaultAction.Internal.PremiumTrialFreePlanDialogEligibilityReceive,
    ) {
        mutableStateFlow.update {
            it.copy(shouldShowPremiumTrialFreePlanDialog = action.shouldShow)
        }
    }

    private fun handlePremiumTrialLastDayDialogEligibilityReceive(
        action: VaultAction.Internal.PremiumTrialLastDayDialogEligibilityReceive,
    ) {
        mutableStateFlow.update {
            it.copy(shouldShowPremiumTrialLastDayDialog = action.shouldShow)
        }
        fetchPremiumPricingIfNeeded()
    }

    private fun handlePremiumPricingResultReceive(
        action: VaultAction.Internal.PremiumPricingResultReceive,
    ) {
        when (val result = action.result) {
            is PremiumPlanPricingResult.Success -> {
                mutableStateFlow.update {
                    it.copy(
                        premiumMonthlyPriceText = currencyFormatter.format(
                            result.annualPrice / MONTHS_PER_YEAR,
                        ),
                    )
                }
            }

            is PremiumPlanPricingResult.Error -> {
                // The reminder leaves out the price until it can be fetched.
            }
        }
    }

    /**
     * Fetches the Premium price when the last day reminder, which shows it, can be displayed and
     * the price is not yet known. A failed fetch is tried again the next time the reminder
     * becomes displayable.
     */
    private fun fetchPremiumPricingIfNeeded() {
        val isPriceShown = state.isInAppUpgradeAvailable &&
            state.shouldShowPremiumTrialLastDayDialog
        if (!isPriceShown || state.premiumMonthlyPriceText != null || premiumPricingJob.isActive) {
            return
        }
        premiumPricingJob = viewModelScope.launch {
            sendAction(
                VaultAction.Internal.PremiumPricingResultReceive(
                    result = billingRepository.getPremiumPlanPricing(),
                ),
            )
        }
    }

    private fun handleUserNotificationPolicyReceive(
        action: VaultAction.Internal.UserNotificationPolicyReceive,
    ) {
        mutableStateFlow.update {
            it.copy(
                policyBanner = action.policyInfo?.let { policy ->
                    PolicyBanner(
                        organizationId = policy.organizationId,
                        header = policy.headerText?.asText(),
                        message = policy.descriptionText.asText(),
                        buttonText = policy.buttonText?.asText(),
                    )
                },
            )
        }
    }

    private fun handleDecryptionErrorReceive(action: VaultAction.Internal.DecryptionErrorReceive) {
        mutableStateFlow.update {
            it.copy(
                dialog = VaultState.DialogState.Error(
                    title = action.title,
                    message = action.message,
                    error = action.error,
                ),
            )
        }
    }

    private fun handlePolicyUpdateReceive(action: VaultAction.Internal.PolicyUpdateReceive) {
        mutableStateFlow.update {
            it.copy(restrictItemTypesPolicyOrgIds = action.restrictItemTypesPolicyOrdIds)
        }

        vaultRepository.vaultDataStateFlow.value.data?.let { vaultData ->
            updateVaultState(
                vaultData = vaultData,
                dialog = state.dialog,
                validTotpIds = state.validTotpIds,
            )
        }
    }

    private fun handleInternetConnectionErrorReceived() {
        mutableStateFlow.update {
            it.copy(
                isRefreshing = false,
                dialog = VaultState.DialogState.Error(
                    BitwardenString.internet_connection_required_title.asText(),
                    BitwardenString.internet_connection_required_message.asText(),
                ),
            )
        }
    }

    private fun handleFlightRecorderDataReceive(
        action: VaultAction.Internal.FlightRecorderDataReceive,
    ) {
        mutableStateFlow.update {
            it.copy(flightRecorderSnackBar = action.data.toSnackbarData(clock = clock))
        }
    }

    private fun handleSnackbarDataReceive(action: VaultAction.Internal.SnackbarDataReceive) {
        sendEvent(VaultEvent.ShowSnackbar(action.data))
    }

    private fun handleGenerateTotpResultReceive(
        action: VaultAction.Internal.GenerateTotpResultReceive,
    ) {
        when (val result = action.result) {
            is GenerateTotpResult.Error -> Unit
            is GenerateTotpResult.Success -> {
                clipboardManager.setText(
                    text = result.code,
                    toastDescriptorOverride = BitwardenString.totp.asText(),
                )
            }
        }
    }

    private fun handlePullToRefreshEnableReceive(
        action: VaultAction.Internal.PullToRefreshEnableReceive,
    ) {
        mutableStateFlow.update {
            it.copy(isPullToRefreshSettingEnabled = action.isPullToRefreshEnabled)
        }
    }

    private fun handleUserStateUpdateReceive(action: VaultAction.Internal.UserStateUpdateReceive) {
        // Leave the current data alone if there is no UserState; we are in the process of logging
        // out.
        val userState = action.userState ?: return
        val firstTimeState = userState.activeUserFirstTimeState

        // Avoid updating the UI if we are actively switching users to avoid changes while
        // navigating.
        if (state.isSwitchingAccounts) return

        val vaultFilterData = userState.activeAccount.toVaultFilterData(
            isIndividualVaultDisabled = policyManager
                .getActivePolicies(type = PolicyType.ORGANIZATION_DATA_OWNERSHIP)
                .any(),
        )
        val appBarTitle = vaultFilterData.toAppBarTitle()
        val previousIsPremium = state.isPremium
        val nextIsPremium = userState.activeAccount.isPremium

        mutableStateFlow.update {
            val accountSummaries = userState.toAccountSummaries()
            val activeAccountSummary = userState.toActiveAccountSummary()
            val isPremiumTrialActive = userState.activeAccount.isPremiumTrialActive
            it.copy(
                appBarTitle = appBarTitle,
                initials = activeAccountSummary.initials,
                avatarColorString = activeAccountSummary.avatarColorHex,
                accountSummaries = accountSummaries,
                vaultFilterData = vaultFilterData,
                isPremium = nextIsPremium,
                isPremiumTrialActive = isPremiumTrialActive,
                showImportActionCard = firstTimeState.showImportLoginsCard,
                viewState = when (val viewState = it.viewState) {
                    is VaultState.ViewState.Content -> {
                        viewState.copy(isPremiumTrialActive = isPremiumTrialActive)
                    }

                    is VaultState.ViewState.Error,
                    VaultState.ViewState.Loading,
                    VaultState.ViewState.NoItems,
                        -> viewState
                },
            )
        }

        // Archive UI fields (count, lock icon, "Premium required" subtext) are precomputed
        // from isPremium when the viewState is built. Recompute when isPremium transitions
        // so the row reflects the new entitlement immediately after upgrade.
        if (previousIsPremium != nextIsPremium) {
            updateViewState(
                vaultData = vaultRepository.vaultDataStateFlow.value,
                validTotpIds = state.validTotpIds,
            )
        }
    }

    private fun handleVaultDataReceive(action: VaultAction.Internal.VaultDataReceive) {
        // Avoid updating the UI if we are actively switching users to avoid changes while
        // navigating.
        if (state.isSwitchingAccounts) return

        updateViewState(
            vaultData = action.vaultData,
            validTotpIds = action.validTotpIds,
        )
    }

    private fun updateViewState(
        vaultData: DataState<VaultData>,
        validTotpIds: Set<String>,
    ) {
        when (vaultData) {
            is DataState.Error -> vaultErrorReceive(
                vaultData = vaultData,
                validTotpIds = validTotpIds,
            )

            is DataState.Loaded -> vaultLoadedReceive(
                vaultData = vaultData,
                validTotpIds = validTotpIds,
            )

            is DataState.Loading -> vaultLoadingReceive(validTotpIds = validTotpIds)
            is DataState.NoNetwork -> vaultNoNetworkReceive(
                vaultData = vaultData,
                validTotpIds = validTotpIds,
            )

            is DataState.Pending -> vaultPendingReceive(
                vaultData = vaultData,
                validTotpIds = validTotpIds,
            )
        }
    }

    private fun vaultErrorReceive(
        vaultData: DataState.Error<VaultData>,
        validTotpIds: Set<String>,
    ) {
        val errorMessage = vaultData.error.userFriendlyMessage?.asText()
            ?: BitwardenString.vault_sync_failed_description.asText()
        mutableStateFlow.update { currentVaultState ->
            vaultData
                .data
                ?.let {
                    currentVaultState.copy(
                        viewState = it.toViewState(
                            baseIconUrl = state.baseIconUrl,
                            isPremium = state.isPremium,
                            isPremiumTrialActive = state.isPremiumTrialActive,
                            hasMasterPassword = state.hasMasterPassword,
                            vaultFilterType = vaultFilterTypeOrDefault,
                            isIconLoadingDisabled = state.isIconLoadingDisabled,
                            restrictItemTypesPolicyOrgIds = state.restrictItemTypesPolicyOrgIds,
                            validTotpIds = validTotpIds,
                            isNewItemTypesEnabled = state.isNewItemTypesEnabled,
                            isVfo1FoundationEnabled = state.isVfo1FoundationEnabled,
                        ),
                        dialog = VaultState.DialogState.SyncError(
                            title = BitwardenString.vault_sync_unsuccessful.asText(),
                            message = errorMessage,
                        ),
                        isRefreshing = false,
                        validTotpIds = validTotpIds.toImmutableSet(),
                    )
                }
                ?: currentVaultState.copy(
                    viewState = VaultState.ViewState.Error(
                        message = errorMessage,
                    ),
                    dialog = null,
                    isRefreshing = false,
                    validTotpIds = validTotpIds.toImmutableSet(),
                )
        }
    }

    private fun vaultLoadedReceive(
        vaultData: DataState.Loaded<VaultData>,
        validTotpIds: Set<String>,
    ) {
        val shouldShowDecryptionAlert = !state.hasShownDecryptionFailureAlert &&
            vaultData.data.decryptCipherListResult.failures.isNotEmpty() &&
            state.dialog == null

        updateVaultState(
            vaultData = vaultData.data,
            dialog = getDialogVaultLoaded(
                shouldShowDecryptionAlert = shouldShowDecryptionAlert,
                vaultData = vaultData,
            ),
            validTotpIds = validTotpIds,
            hasShownDecryptionFailureAlert = if (shouldShowDecryptionAlert) {
                true
            } else {
                state.hasShownDecryptionFailureAlert
            },
        )
    }

    private fun getDialogVaultLoaded(
        shouldShowDecryptionAlert: Boolean,
        vaultData: DataState.Loaded<VaultData>,
    ): VaultState.DialogState? =
        if (!state.isAwaitingKdfSync && needsKdfUpdateToMinimums()) {
            VaultState.DialogState.VaultLoadKdfUpdateRequired(
                title = BitwardenString.update_your_encryption_settings.asText(),
                message = BitwardenString
                    .the_new_recommended_encryption_settings_will_improve_your_account_desc_long
                    .asText(),
            )
        } else if (shouldShowDecryptionAlert ||
            state.dialog is VaultState.DialogState.VaultLoadCipherDecryptionError
        ) {
            VaultState.DialogState.VaultLoadCipherDecryptionError(
                title = BitwardenString.decryption_error.asText(),
                cipherCount = vaultData.data.decryptCipherListResult.failures.size,
            )
        } else if (state.dialog is VaultState.DialogState.ThirdPartyBrowserAutofill) {
            state.dialog
        } else {
            null
        }

    private fun updateVaultState(
        vaultData: VaultData,
        validTotpIds: Set<String>,
        dialog: VaultState.DialogState? = null,
        hasShownDecryptionFailureAlert: Boolean = state.hasShownDecryptionFailureAlert,
    ) {
        mutableStateFlow.update {
            it.copy(
                viewState = vaultData.toViewState(
                    baseIconUrl = state.baseIconUrl,
                    isIconLoadingDisabled = state.isIconLoadingDisabled,
                    isPremium = state.isPremium,
                    isPremiumTrialActive = state.isPremiumTrialActive,
                    hasMasterPassword = state.hasMasterPassword,
                    vaultFilterType = vaultFilterTypeOrDefault,
                    restrictItemTypesPolicyOrgIds = state.restrictItemTypesPolicyOrgIds,
                    validTotpIds = validTotpIds,
                    isNewItemTypesEnabled = state.isNewItemTypesEnabled,
                    isVfo1FoundationEnabled = state.isVfo1FoundationEnabled,
                ),
                dialog = dialog,
                isRefreshing = false,
                cipherDecryptionFailureIds = vaultData
                    .decryptCipherListResult
                    .failures
                    .mapNotNull { cipher -> cipher.id }
                    .toImmutableList(),
                hasShownDecryptionFailureAlert = hasShownDecryptionFailureAlert,
                validTotpIds = validTotpIds.toImmutableSet(),
            )
        }
    }

    private fun vaultLoadingReceive(validTotpIds: Set<String>) {
        mutableStateFlow.update {
            it.copy(
                viewState = VaultState.ViewState.Loading,
                validTotpIds = validTotpIds.toImmutableSet(),
            )
        }
    }

    private fun vaultNoNetworkReceive(
        vaultData: DataState.NoNetwork<VaultData>,
        validTotpIds: Set<String>,
    ) {
        val data = vaultData.data ?: VaultData(
            decryptCipherListResult = DecryptCipherListResult(
                successes = emptyList(),
                failures = emptyList(),
            ),
            collectionViewList = emptyList(),
            folderViewList = emptyList(),
            sendViewList = emptyList(),
        )
        updateVaultState(
            vaultData = data,
            validTotpIds = validTotpIds,
            // Keep a sync error the sync result already surfaced.
            dialog = state.dialog as? VaultState.DialogState.SyncError,
        )
    }

    private fun vaultPendingReceive(
        vaultData: DataState.Pending<VaultData>,
        validTotpIds: Set<String>,
    ) {
        mutableStateFlow.update {
            it.copy(
                viewState = vaultData.data.toViewState(
                    baseIconUrl = state.baseIconUrl,
                    isIconLoadingDisabled = state.isIconLoadingDisabled,
                    isPremium = state.isPremium,
                    isPremiumTrialActive = state.isPremiumTrialActive,
                    hasMasterPassword = state.hasMasterPassword,
                    vaultFilterType = vaultFilterTypeOrDefault,
                    restrictItemTypesPolicyOrgIds = state.restrictItemTypesPolicyOrgIds,
                    validTotpIds = validTotpIds,
                    isNewItemTypesEnabled = state.isNewItemTypesEnabled,
                    isVfo1FoundationEnabled = state.isVfo1FoundationEnabled,
                ),
                validTotpIds = validTotpIds.toImmutableSet(),
            )
        }
    }

    private fun handleOverflowValidatePasswordResultReceive(
        action: VaultAction.Internal.OverflowValidatePasswordResultReceive,
    ) {
        when (val result = action.result) {
            is ValidatePasswordResult.Error -> {
                mutableStateFlow.update {
                    it.copy(
                        dialog = VaultState.DialogState.Error(
                            title = BitwardenString.an_error_has_occurred.asText(),
                            message = BitwardenString.generic_error_message.asText(),
                            error = result.error,
                        ),
                    )
                }
            }

            is ValidatePasswordResult.Success -> {
                if (!result.isValid) {
                    mutableStateFlow.update {
                        it.copy(
                            dialog = VaultState.DialogState.Error(
                                title = BitwardenString.an_error_has_occurred.asText(),
                                message = BitwardenString.invalid_master_password.asText(),
                            ),
                        )
                    }
                    return
                }
                // Complete the overflow action.
                trySendAction(VaultAction.OverflowOptionClick(action.overflowAction))
            }
        }
    }

    private fun handleValidatePasswordResultReceive(
        action: VaultAction.Internal.ValidatePasswordResultReceive,
    ) {
        when (val result = action.result) {
            is ValidatePasswordResult.Error -> {
                mutableStateFlow.update {
                    it.copy(
                        dialog = VaultState.DialogState.Error(
                            title = BitwardenString.an_error_has_occurred.asText(),
                            message = BitwardenString.generic_error_message.asText(),
                            error = result.error,
                        ),
                    )
                }
            }

            is ValidatePasswordResult.Success -> {
                if (result.isValid) {
                    trySendAction(VaultAction.VaultItemClick(vaultItem = action.item))
                } else {
                    mutableStateFlow.update {
                        it.copy(
                            dialog = VaultState.DialogState.Error(
                                title = BitwardenString.an_error_has_occurred.asText(),
                                message = BitwardenString.invalid_master_password.asText(),
                            ),
                        )
                    }
                }
            }
        }
    }

    private suspend fun getCipherForCopyOrNull(cipherId: String): CipherView? =
        when (val result = vaultRepository.getCipher(cipherId)) {
            GetCipherResult.CipherNotFound -> {
                Timber.e("Cipher not found while copying number")
                sendAction(
                    VaultAction.Internal.DecryptionErrorReceive(
                        title = BitwardenString.an_error_has_occurred.asText(),
                        message = BitwardenString.generic_error_message.asText(),
                        error = null,
                    ),
                )
                null
            }

            is GetCipherResult.Failure -> {
                Timber.e(result.error, "Failed to decrypt cipher while copying number.")
                sendAction(
                    VaultAction.Internal.DecryptionErrorReceive(
                        title = BitwardenString.decryption_error.asText(),
                        message = BitwardenString.failed_to_decrypt_cipher_contact_support.asText(),
                        error = result.error,
                    ),
                )
                null
            }

            is GetCipherResult.Success -> result.cipherView
        }

    private fun handleKdfUpdatePasswordRepromptSubmit(
        action: VaultAction.KdfUpdatePasswordRepromptSubmit,
    ) {
        viewModelScope.launch {
            val result = authRepository
                .activeUserId
                ?.let { userId ->
                    authRepository.updateKdfToMinimumsIfNeeded(
                        userId = userId,
                        password = action.password,
                    )
                }
                ?: UpdateKdfMinimumsResult.ActiveAccountNotFound
            sendAction(action = VaultAction.Internal.UpdatedKdfToMinimumsReceived(result))
        }
    }

    private fun needsKdfUpdateToMinimums(): Boolean =
        authRepository
            .activeUserId
            ?.let { authRepository.needsKdfUpdateToMinimums(userId = it) }
            ?: false

    private fun showGenericError(
        message: Text = BitwardenString.generic_error_message.asText(),
        error: Throwable? = null,
    ) {
        mutableStateFlow.update {
            it.copy(
                dialog = VaultState.DialogState.Error(
                    title = BitwardenString.an_error_has_occurred.asText(),
                    message = message,
                    error = error,
                ),
            )
        }
    }
}

/**
 * Represents the overall state for the [VaultScreen].
 *
 * @property avatarColorString The color of the avatar in HEX format.
 * @property initials The initials to be displayed on the avatar.
 * @property accountSummaries List of all the current accounts.
 * @property viewState The specific view state representing loading, no items, or content state.
 * @property dialog Information about any dialogs that may need to be displayed.
 * @property isSwitchingAccounts Whether we are actively switching accounts.
 * @property isPremium Whether the user is a Premium user.
 */
@Parcelize
data class VaultState(
    val appBarTitle: Text,
    private val avatarColorString: String,
    val initials: String,
    val accountSummaries: ImmutableList<AccountSummary>,
    val vaultFilterData: VaultFilterData? = null,
    val viewState: ViewState,
    val dialog: DialogState? = null,
    val isRefreshing: Boolean,
    val showImportActionCard: Boolean,
    val flightRecorderSnackBar: BitwardenSnackbarData?,
    // Internal-use properties
    val isSwitchingAccounts: Boolean = false,
    val isPremium: Boolean,
    val hasMasterPassword: Boolean,
    private val isPullToRefreshSettingEnabled: Boolean,
    val baseIconUrl: String,
    val isIconLoadingDisabled: Boolean,
    val cipherDecryptionFailureIds: ImmutableList<String>,
    val hasShownDecryptionFailureAlert: Boolean,
    val restrictItemTypesPolicyOrgIds: List<String>,
    val isIntroducingArchiveActionCardDismissed: Boolean,
    val autofillPromptStatus: AutofillPromptStatus? = null,
    val premiumCard: PremiumCard = PremiumCard.NONE,
    val isUpgradedToPremiumCardEligible: Boolean = false,
    val isPremiumTrialActive: Boolean = false,
    val premiumTrialRow: PremiumTrialRow? = null,
    val premiumTrialDaysRemaining: Int? = null,
    val isInAppUpgradeAvailable: Boolean = false,
    val shouldShowPremiumTrialWelcome: Boolean = false,
    val shouldShowPremiumTrialLastDayDialog: Boolean = false,
    val shouldShowPremiumTrialFreePlanDialog: Boolean = false,
    val premiumMonthlyPriceText: String? = null,
    val premiumTrialLengthDays: Int? = null,
    val isAwaitingKdfSync: Boolean = false,
    val validTotpIds: ImmutableSet<String>,
    val collapsedSections: ImmutableSet<VaultSection> = persistentSetOf(),
    val isNewItemTypesEnabled: Boolean = false,
    val isVfo1FoundationEnabled: Boolean = false,
    val policyBanner: PolicyBanner?,
) : Parcelable {

    /**
     * A user who is shown the Premium trial row is not also offered the upgrade card.
     */
    private val shouldShowUpgradePremiumCard: Boolean
        get() = premiumCard == PremiumCard.UPGRADE && premiumTrialRow == null

    /**
     * Indicates what action card to display.
     */
    val actionCard: ActionCardState?
        get() = when (viewState) {
            is ViewState.Content -> {
                policyBanner
                    ?.let {
                        ActionCardState.VaultPolicyBanner(
                            organizationId = it.organizationId,
                            title = it.header,
                            message = it.message,
                            button = it.buttonText,
                        )
                    }
                    ?: autofillActionCard
                    ?: ActionCardState.UpgradedToPremium
                        .takeIf { isUpgradedToPremiumCardEligible }
                    ?: ActionCardState.UpgradePremium.takeIf { shouldShowUpgradePremiumCard }
                    ?: ActionCardState.PremiumNeedsAttention.takeIf {
                        premiumCard == PremiumCard.NEEDS_ATTENTION
                    }
                    ?: ActionCardState.IntroducingArchive.takeIf {
                        isPremium && !isIntroducingArchiveActionCardDismissed
                    }
            }

            ViewState.NoItems -> {
                policyBanner
                    ?.let {
                        ActionCardState.VaultPolicyBanner(
                            organizationId = it.organizationId,
                            title = it.header,
                            message = it.message,
                            button = it.buttonText,
                        )
                    }
                    ?: autofillActionCard
                    ?: ActionCardState.UpgradePremium.takeIf { shouldShowUpgradePremiumCard }
                    ?: ActionCardState.PremiumNeedsAttention.takeIf {
                        premiumCard == PremiumCard.NEEDS_ATTENTION
                    }
                    ?: ActionCardState
                        .ImportItems(isPremiumTrialActive = isPremiumTrialActive)
                        .takeIf { showImportActionCard }
            }

            is ViewState.Error,
            ViewState.Loading,
                -> null
        }

    /**
     * The autofill action card to display, or null if autofill needs no attention on the vault.
     */
    private val autofillActionCard: ActionCardState?
        get() = when (val prompt = autofillPromptStatus) {
            AutofillPromptStatus.AutofillOff -> ActionCardState.SetUpAutofill
            is AutofillPromptStatus.BrowserOff -> {
                ActionCardState.TurnOnBrowserAutofill(browserPackage = prompt.browserPackage)
            }

            AutofillPromptStatus.On,
            null,
                -> null
        }

    /**
     * Whether the reverse Premium trial welcome sheet should be displayed. It waits for the vault
     * to finish loading and for any dialog to be dismissed.
     */
    val isPremiumTrialWelcomeVisible: Boolean
        get() = when (viewState) {
            is ViewState.Content,
            ViewState.NoItems,
                -> shouldShowPremiumTrialWelcome && dialog == null

            is ViewState.Error,
            ViewState.Loading,
                -> false
        }

    /**
     * Whether the reminder shown on the last day of the reverse Premium trial should be
     * displayed. It waits for any dialog and for the trial welcome to be dismissed so that it
     * never shows at the same time as either.
     */
    val isPremiumTrialLastDayDialogVisible: Boolean
        get() = shouldShowPremiumTrialLastDayDialog &&
            premiumTrialDaysRemaining != null &&
            !shouldShowPremiumTrialWelcome &&
            dialog == null

    /**
     * Whether the dialog telling the user that they are on the Free plan after their reverse
     * Premium trial should be displayed. It waits for any other dialog to be dismissed.
     */
    val isPremiumTrialFreePlanDialogVisible: Boolean
        get() = shouldShowPremiumTrialFreePlanDialog && dialog == null

    /**
     * The [Color] of the avatar.
     */
    val avatarColor: Color get() = avatarColorString.hexToColor()

    /**
     * Whether the search icon should be shown.
     */
    val shouldShowSearchIcon: Boolean
        get() = viewState is ViewState.Content

    /**
     * Indicates that the pull-to-refresh should be enabled in the UI.
     */
    val isPullToRefreshEnabled: Boolean
        get() = isPullToRefreshSettingEnabled && viewState.isPullToRefreshEnabled

    /**
     * VaultFilterData that the user has access to.
     */
    val vaultFilterDataWithFilter: VaultFilterData?
        get() = viewState.vaultFilterDataIfRequired(vaultFilterData = vaultFilterData)

    /**
     * Represents the specific view states for the [VaultScreen].
     */
    @Parcelize
    sealed class ViewState : Parcelable {

        /**
         * Determines whether the Floating Action Button (FAB) should be shown for the given state.
         */
        abstract val hasFab: Boolean

        /**
         * Indicates the pull-to-refresh feature should be available during the current state.
         */
        abstract val isPullToRefreshEnabled: Boolean

        /**
         * Loading state for the [VaultScreen], signifying that the content is being processed.
         */
        @Parcelize
        data object Loading : ViewState() {
            override val hasFab: Boolean get() = false
            override val isPullToRefreshEnabled: Boolean get() = false
        }

        /**
         * Represents a state where the [VaultScreen] has no items to display.
         */
        @Parcelize
        data object NoItems : ViewState() {
            override val hasFab: Boolean get() = true
            override val isPullToRefreshEnabled: Boolean get() = true
        }

        /**
         * Represents a state where the [VaultScreen] is unable to display data due to an error
         * retrieving it. The given [message] should be displayed.
         */
        @Parcelize
        data class Error(
            val message: Text,
        ) : ViewState() {
            override val hasFab: Boolean get() = false
            override val isPullToRefreshEnabled: Boolean get() = true
        }

        /**
         * Content state for the [VaultScreen] showing the actual content or items.
         *
         * @property totpItemsCount The count of totp code items.
         * @property loginItemsCount The count of Login type items.
         * @property cardItemsCount The count of Card type items.
         * @property bankAccountItemsCount The count of Bank Account type items.
         * @property licenseItemsCount The count of License type items.
         * @property passportItemsCount The count of Passport type items.
         * @property identityItemsCount The count of Identity type items.
         * @property secureNoteItemsCount The count of Secure Notes type items.
         * @property favoriteItems The list of favorites to be displayed.
         * @property folderItems The list of folders to be displayed.
         * @property noFolderItems The list of non-folders to be displayed.
         * @property collectionItems The list of collections to be displayed.
         * @property trashItemsCount The number of items present in the trash.
         * @property archivedItemsCount The number of items present in archive.
         * @property archiveSubText The subtext to be displayed on the archive item.
         * @property archiveEndIcon The end icon to be displayed on the archive item.
         * @property showCardGroup Is the card group available for display.
         * @property showBankAccountGroup Is the bank account group available for display.
         * @property showLicenseGroup Is the license group available for display.
         * @property showPassportGroup Is the passport group available for display.
         * @property isPremiumTrialActive Whether the user's Premium trial is active.
         */
        @Parcelize
        data class Content(
            val itemTypesCount: Int,
            val totpItemsCount: Int,
            val loginItemsCount: Int,
            val cardItemsCount: Int,
            val identityItemsCount: Int,
            val secureNoteItemsCount: Int,
            val sshKeyItemsCount: Int,
            val bankAccountItemsCount: Int,
            val licenseItemsCount: Int,
            val passportItemsCount: Int,
            val favoriteItems: List<VaultItem>,
            val folderItems: List<FolderItem>,
            val noFolderItems: List<VaultItem>,
            val collectionItems: List<CollectionItem>,
            val trashItemsCount: Int,
            val archivedItemsCount: Int?,
            val archiveSubText: Text?,
            @field:DrawableRes val archiveEndIcon: Int?,
            val showCardGroup: Boolean,
            val showBankAccountGroup: Boolean,
            val showLicenseGroup: Boolean,
            val showPassportGroup: Boolean,
            val isPremiumTrialActive: Boolean,
        ) : ViewState() {
            override val hasFab: Boolean get() = true
            override val isPullToRefreshEnabled: Boolean get() = true
        }

        /**
         * Represents a folder item with a name and item count.
         *
         * @property id The unique identifier for this folder or null to indicate that it is
         * "no folder".
         * @property name The display name of this folder.
         * @property itemCount The number of items this folder contains.
         */
        @Parcelize
        data class FolderItem(
            val id: String?,
            val name: Text,
            val itemCount: Int,
        ) : Parcelable

        /**
         * Represents a collection.
         *
         * @property id The unique identifier for this collection.
         * @property name The display name of the collection.
         * @property itemCount The number of items this collection contains.
         */
        @Parcelize
        data class CollectionItem(
            val id: String,
            val name: String,
            val itemCount: Int,
        ) : Parcelable

        /**
         * A sealed class hierarchy representing different types of items in the vault.
         */
        @Parcelize
        sealed class VaultItem : Parcelable {

            /**
             * The unique identifier for this item.
             */
            abstract val id: String

            /**
             * The display name of the vault item.
             */
            abstract val name: Text

            /**
             * The icon at the start of the item.
             */
            abstract val startIcon: IconData

            /**
             * The test tag for the icon at the start of the item.
             */
            abstract val startIconTestTag: String

            /**
             * The icons shown after the item name.
             */
            abstract val extraIconList: ImmutableList<IconData>

            /**
             * An optional supporting label for the vault item that provides additional information.
             * This property is open to be overridden by subclasses that can provide their own
             * supporting label relevant to the item's type.
             */
            abstract val supportingLabel: Text?

            /**
             * The overflow options to be displayed for the vault item.
             */
            abstract val overflowOptions: ImmutableList<ListingItemOverflowAction.VaultAction>

            /**
             * Whether to prompt the user for their password when they select an overflow option.
             */
            abstract val shouldShowMasterPasswordReprompt: Boolean

            /**
             * The [VaultItemCipherType] this item represents.
             */
            abstract val type: VaultItemCipherType

            /**
             * Indicates whether this item has a decryption error.
             */
            abstract val hasDecryptionError: Boolean

            /**
             * Represents a login item within the vault.
             *
             * @property username The username associated with this login item.
             */
            @Parcelize
            data class Login(
                override val id: String,
                override val name: Text,
                override val startIcon: IconData = IconData.Local(BitwardenDrawable.ic_globe),
                override val startIconTestTag: String = "LoginCipherIcon",
                override val extraIconList: ImmutableList<IconData> = persistentListOf(),
                override val overflowOptions: ImmutableList<ListingItemOverflowAction.VaultAction>,
                override val shouldShowMasterPasswordReprompt: Boolean,
                override val hasDecryptionError: Boolean,
                val username: Text?,
            ) : VaultItem() {
                override val supportingLabel: Text? get() = username
                override val type: VaultItemCipherType get() = VaultItemCipherType.LOGIN
            }

            /**
             * Represents a card item within the vault, storing details about a user's payment card.
             *
             * @property subtitle The card summary from the SDK, e.g. "Visa, *4242".
             */
            @Parcelize
            data class Card(
                override val id: String,
                override val name: Text,
                override val startIcon: IconData = IconData.Local(
                    BitwardenDrawable.ic_payment_card,
                ),
                override val startIconTestTag: String = "CardCipherIcon",
                override val extraIconList: ImmutableList<IconData> = persistentListOf(),
                override val overflowOptions: ImmutableList<ListingItemOverflowAction.VaultAction>,
                override val shouldShowMasterPasswordReprompt: Boolean,
                override val hasDecryptionError: Boolean,
                val subtitle: Text? = null,
            ) : VaultItem() {
                override val supportingLabel: Text? get() = subtitle

                override val type: VaultItemCipherType get() = VaultItemCipherType.CARD
            }

            /**
             * Represents an identity item within the vault, containing personal identification
             * information.
             *
             * @property fullName The first and last name of the individual associated with
             * this identity item.
             */
            @Parcelize
            data class Identity(
                override val id: String,
                override val name: Text,
                override val startIcon: IconData = IconData.Local(BitwardenDrawable.ic_id_card),
                override val startIconTestTag: String = "IdentityCipherIcon",
                override val extraIconList: ImmutableList<IconData> = persistentListOf(),
                override val overflowOptions: ImmutableList<ListingItemOverflowAction.VaultAction>,
                override val hasDecryptionError: Boolean,
                override val shouldShowMasterPasswordReprompt: Boolean,
                val fullName: Text?,
            ) : VaultItem() {
                override val supportingLabel: Text? get() = fullName
                override val type: VaultItemCipherType get() = VaultItemCipherType.IDENTITY
            }

            /**
             * Represents a secure note item within the vault, designed to store secure,
             * non-categorized textual information.
             */
            @Parcelize
            data class SecureNote(
                override val id: String,
                override val name: Text,
                override val startIcon: IconData = IconData.Local(BitwardenDrawable.ic_note),
                override val startIconTestTag: String = "SecureNoteCipherIcon",
                override val extraIconList: ImmutableList<IconData> = persistentListOf(),
                override val overflowOptions: ImmutableList<ListingItemOverflowAction.VaultAction>,
                override val hasDecryptionError: Boolean,
                override val shouldShowMasterPasswordReprompt: Boolean,
            ) : VaultItem() {
                override val supportingLabel: Text? get() = null
                override val type: VaultItemCipherType get() = VaultItemCipherType.SECURE_NOTE
            }

            /**
             * Represents a SSH key item within the vault, designed to store SSH keys.
             */
            @Parcelize
            data class SshKey(
                override val id: String,
                override val name: Text,
                override val startIcon: IconData = IconData.Local(BitwardenDrawable.ic_ssh_key),
                override val startIconTestTag: String = "SshKeyCipherIcon",
                override val extraIconList: ImmutableList<IconData> = persistentListOf(),
                override val overflowOptions: ImmutableList<ListingItemOverflowAction.VaultAction>,
                override val shouldShowMasterPasswordReprompt: Boolean,
                override val hasDecryptionError: Boolean,
            ) : VaultItem() {
                override val supportingLabel: Text? get() = null
                override val type: VaultItemCipherType get() = VaultItemCipherType.SSH_KEY
            }

            /**
             * Represents a Bank Account item within the vault.
             */
            @Parcelize
            data class BankAccount(
                override val id: String,
                override val name: Text,
                override val startIcon: IconData = IconData.Local(
                    iconRes = BitwardenDrawable.ic_payment_card,
                ),
                override val startIconTestTag: String = "BankAccountCipherIcon",
                override val extraIconList: ImmutableList<IconData> = persistentListOf(),
                override val overflowOptions: ImmutableList<ListingItemOverflowAction.VaultAction>,
                override val shouldShowMasterPasswordReprompt: Boolean,
                override val hasDecryptionError: Boolean,
            ) : VaultItem() {
                override val supportingLabel: Text? get() = null
                override val type: VaultItemCipherType get() = VaultItemCipherType.BANK_ACCOUNT
            }

            /**
             * Represents a License item within the vault.
             */
            @Parcelize
            data class License(
                override val id: String,
                override val name: Text,
                override val startIcon: IconData = IconData.Local(
                    iconRes = BitwardenDrawable.ic_id_card,
                ),
                override val startIconTestTag: String = "LicenseCipherIcon",
                override val extraIconList: ImmutableList<IconData> = persistentListOf(),
                override val overflowOptions: ImmutableList<ListingItemOverflowAction.VaultAction>,
                override val shouldShowMasterPasswordReprompt: Boolean,
                override val hasDecryptionError: Boolean,
            ) : VaultItem() {
                override val supportingLabel: Text? get() = null
                override val type: VaultItemCipherType get() = VaultItemCipherType.DRIVERS_LICENSE
            }

            /**
             * Represents a Passport item within the vault.
             */
            @Parcelize
            data class Passport(
                override val id: String,
                override val name: Text,
                override val startIcon: IconData = IconData.Local(
                    iconRes = BitwardenDrawable.ic_passport,
                ),
                override val startIconTestTag: String = "PassportCipherIcon",
                override val extraIconList: ImmutableList<IconData> = persistentListOf(),
                override val overflowOptions: ImmutableList<ListingItemOverflowAction.VaultAction>,
                override val shouldShowMasterPasswordReprompt: Boolean,
                override val hasDecryptionError: Boolean,
            ) : VaultItem() {
                override val supportingLabel: Text? get() = null
                override val type: VaultItemCipherType get() = VaultItemCipherType.PASSPORT
            }
        }
    }

    /**
     * Represents an action card to be displayed.
     */
    sealed class ActionCardState {
        /**
         * Indicates that the user has a Vault Policy Banner that need to be displayed.
         */
        data class VaultPolicyBanner(
            val organizationId: String,
            val title: Text?,
            val message: Text,
            val button: Text?,
        ) : ActionCardState()

        /**
         * Indicates that the user has been upgraded to Premium and should be congratulated with
         * a link to learn more about Premium features.
         */
        data object UpgradedToPremium : ActionCardState()

        /**
         * Indicates that the user is eligible for a Premium upgrade.
         */
        data object UpgradePremium : ActionCardState()

        /**
         * Indicates that the user needs to address an issue with their Premium account.
         */
        data object PremiumNeedsAttention : ActionCardState()

        /**
         * Indicates that the archive feature is ready for use.
         */
        data object IntroducingArchive : ActionCardState()

        /**
         * Indicates that the import items card should be displayed.
         *
         * @property isPremiumTrialActive Whether the user is in a reverse Premium trial, which
         * changes the card's copy.
         */
        data class ImportItems(
            val isPremiumTrialActive: Boolean,
        ) : ActionCardState()

        /**
         * Indicates that Bitwarden is not the selected autofill service and the user should be
         * prompted to set up autofill.
         */
        data object SetUpAutofill : ActionCardState()

        /**
         * Indicates that Bitwarden is the selected autofill service, but the default browser has
         * third party autofill turned off.
         *
         * @property browserPackage The default browser that needs third party autofill turned on.
         */
        data class TurnOnBrowserAutofill(
            val browserPackage: BrowserPackage,
        ) : ActionCardState()
    }

    /**
     * Information about a dialog to display.
     */
    sealed class DialogState : Parcelable {

        /**
         * Displays a dialog to the user indicating that archiving requires a Premium account.
         */
        @Parcelize
        data class ArchiveRequiresPremium(
            val isInAppUpgradeAvailable: Boolean,
        ) : DialogState()

        /**
         * Displays a dialog with a loading indicator.
         */
        @Parcelize
        data class Loading(val message: Text) : DialogState()

        /**
         * Represents a dialog indication and ongoing manual sync.
         */
        @Parcelize
        data object Syncing : DialogState()

        /**
         * Represents a dialog for selecting a vault item type to add.
         */
        @Parcelize
        data class SelectVaultAddItemType(
            val excludedOptions: ImmutableList<CreateVaultItemType>,
        ) : DialogState()

        /**
         * Represents a dialog indicating that a cipher decryption error occurred.
         */
        @Parcelize
        data class CipherDecryptionError(
            val title: Text,
            val message: Text,
            val selectedCipherId: String,
        ) : DialogState()

        /**
         * Represents a dialog indicating that a 3rd party browser required Autofill configuration.
         */
        @Parcelize
        data class ThirdPartyBrowserAutofill(
            val browserCount: Int,
        ) : DialogState()

        /**
         * Represents a dialog indicating that there was a decryption error loading ciphers.
         */
        @Parcelize
        data class VaultLoadCipherDecryptionError(
            val title: Text,
            val cipherCount: Int,
        ) : DialogState()

        /**
         * Represents a dialog indicating that the user needs to update their kdf settings.
         */
        @Parcelize
        data class VaultLoadKdfUpdateRequired(
            val title: Text,
            val message: Text,
        ) : DialogState()

        /**
         * Represents an error dialog with the given [title] and [message].
         */
        @Parcelize
        data class Error(
            val title: Text,
            val message: Text,
            val error: Throwable? = null,
        ) : DialogState()

        /**
         * Represents an error dialog with the given [title] and [message].
         */
        @Parcelize
        data class SyncError(
            val title: Text,
            val message: Text,
        ) : DialogState()
    }

    /**
     * Represents a policy banner action card with the given [header], [message], and [buttonText].
     */
    @Parcelize
    data class PolicyBanner(
        val organizationId: String,
        val header: Text?,
        val message: Text,
        val buttonText: Text?,
    ) : Parcelable

    /**
     * The row at the top of the vault that tells the user about their reverse Premium trial.
     *
     * @property title The title of the row.
     * @property subtitle The text beneath the title, or `null` when there is none.
     */
    @Parcelize
    data class PremiumTrialRow(
        val title: Text,
        val subtitle: Text?,
    ) : Parcelable
}

/**
 * Returns the [VaultState.PremiumTrialRow] to display for this [PremiumTrialRowState], or `null`
 * when the row is not shown.
 */
private fun PremiumTrialRowState.toPremiumTrialRow(): VaultState.PremiumTrialRow? =
    when (this) {
        is PremiumTrialRowState.Active -> {
            VaultState.PremiumTrialRow(
                title = BitwardenString.premium_trial.asText(),
                subtitle = BitwardenPlurals.x_days_left.asPluralsText(
                    quantity = daysRemaining,
                    daysRemaining,
                ),
            )
        }

        is PremiumTrialRowState.EndingSoon -> {
            VaultState.PremiumTrialRow(
                title = BitwardenString.premium_trial_ends_soon.asText(),
                subtitle = BitwardenPlurals.x_days_left.asPluralsText(
                    quantity = daysRemaining,
                    daysRemaining,
                ),
            )
        }

        PremiumTrialRowState.Ended -> {
            VaultState.PremiumTrialRow(
                title = BitwardenString.premium_trial_has_ended.asText(),
                subtitle = null,
            )
        }

        PremiumTrialRowState.None -> null
    }

/**
 * Models effects for the [VaultScreen].
 */
sealed class VaultEvent {
    /**
     * Navigate to the Vault Search screen.
     */
    data object NavigateToVaultSearchScreen : VaultEvent()

    /**
     * Navigate to the Add Item screen.
     */
    data class NavigateToAddItemScreen(
        val type: VaultItemCipherType,
    ) : VaultEvent()

    /**
     * Navigate to the item details screen.
     */
    data class NavigateToVaultItem(
        val itemId: String,
        val type: VaultItemCipherType,
    ) : VaultEvent()

    /**
     * Navigate to the item edit screen.
     */
    data class NavigateToEditVaultItem(
        val itemId: String,
        val type: VaultItemCipherType,
    ) : VaultEvent()

    /**
     * Navigate to the item listing screen.
     */
    data class NavigateToItemListing(
        val itemListingType: VaultItemListingType,
    ) : VaultEvent()

    /**
     * Navigates to the given [url].
     */
    data class NavigateToUrl(
        val url: String,
    ) : VaultEvent()

    /**
     * Navigate to the verification code screen.
     */
    data object NavigateToVerificationCodeScreen : VaultEvent()

    /**
     * Navigate to the import logins screen.
     */
    data object NavigateToImportLogins : VaultEvent()

    /**
     * Navigate to the setup autofill screen.
     */
    data object NavigateToSetupAutofill : VaultEvent()

    /**
     * Navigate to the setup browser autofill screen.
     */
    data object NavigateToSetupBrowserAutofill : VaultEvent()

    /**
     * Indicates that we should prompt the user for app review.
     */
    data object PromptForAppReview : VaultEvent()

    /**
     * Show a snackbar with the given [data].
     */
    data class ShowSnackbar(
        val data: BitwardenSnackbarData,
    ) : VaultEvent(), BackgroundEvent {
        constructor(
            message: Text,
            messageHeader: Text? = null,
            actionLabel: Text? = null,
            withDismissAction: Boolean = false,
        ) : this(
            data = BitwardenSnackbarData(
                message = message,
                messageHeader = messageHeader,
                actionLabel = actionLabel,
                withDismissAction = withDismissAction,
            ),
        )
    }

    /**
     * Show a share sheet with the given content.
     */
    data class ShowShareSheet(val content: String) : VaultEvent()

    /**
     * Navigate to the add folder screen
     */
    data object NavigateToAddFolder : VaultEvent()

    /**
     * Navigate to settings.
     */
    data object NavigateToAbout : VaultEvent()

    /**
     * Navigate to Autofill settings screen.
     */
    data object NavigateToAutofillSettings : VaultEvent()

    /**
     * Navigate to the premium upgrade plan screen.
     */
    data object NavigateToUpgradePremium : VaultEvent()

    /**
     * Navigate to the Plan page in the Settings tab, which shows the Premium trial.
     */
    data object NavigateToPremiumTrial : VaultEvent()
}

/**
 * Models actions for the [VaultScreen].
 */
sealed class VaultAction {
    /**
     * User has clicked the go to settings button.
     */
    data object FlightRecorderGoToSettingsClick : VaultAction()

    /**
     * User has dismissed the flight recorder.
     */
    data object DismissFlightRecorderSnackbar : VaultAction()

    /**
     * User has triggered a pull to refresh.
     */
    data object RefreshPull : VaultAction()

    /**
     * Click the add an item button.
     * This can either be the floating action button or actual add an item button.
     */
    data class AddItemClick(val type: CreateVaultItemType) : VaultAction()

    /**
     * Click the search icon.
     */
    data object SearchIconClick : VaultAction()

    /**
     * Indicates the user has clicked on the given [accountSummary] information in order to lock
     * the associated account's vault.
     */
    data class LockAccountClick(
        val accountSummary: AccountSummary,
    ) : VaultAction()

    /**
     * Indicates the user has clicked on the given [accountSummary] information in order to log out
     * of that account.
     */
    data class LogoutAccountClick(
        val accountSummary: AccountSummary,
    ) : VaultAction()

    /**
     * User clicked an account in the account switcher.
     */
    data class SwitchAccountClick(
        val accountSummary: AccountSummary,
    ) : VaultAction()

    /**
     * User clicked on Add Account in the account switcher.
     */
    data object AddAccountClick : VaultAction()

    /**
     * User clicked the Sync option in the overflow menu.
     */
    data object SyncClick : VaultAction()

    /**
     * User clicked the Lock option in the overflow menu.
     */
    data object LockClick : VaultAction()

    /**
     * User selected a [VaultFilterType] from the Vault Filter menu.
     */
    data class VaultFilterTypeSelect(
        val vaultFilterType: VaultFilterType,
    ) : VaultAction()

    /**
     * Action to trigger when a specific vault item is clicked.
     */
    data class VaultItemClick(
        val vaultItem: VaultState.ViewState.VaultItem,
    ) : VaultAction()

    /**
     * Action to trigger when a specific folder item is clicked.
     */
    data class FolderClick(
        val folderItem: VaultState.ViewState.FolderItem,
    ) : VaultAction()

    /**
     * Action to trigger when a specific collection item is clicked.
     */
    data class CollectionClick(
        val collectionItem: VaultState.ViewState.CollectionItem,
    ) : VaultAction()

    /**
     * User clicked on the verification codes button.
     */
    data object VerificationCodesClick : VaultAction()

    /**
     * User clicked the login types button.
     */
    data object LoginGroupClick : VaultAction()

    /**
     * User clicked the card types button.
     */
    data object CardGroupClick : VaultAction()

    /**
     * User clicked the identity types button.
     */
    data object IdentityGroupClick : VaultAction()

    /**
     * User clicked the secure notes types button.
     */
    data object SecureNoteGroupClick : VaultAction()

    /**
     * Click to enabled 3rd party autofill for a browser.
     */
    data object EnableThirdPartyAutofillClick : VaultAction()

    /**
     * Click to dismiss 3rd party autofill dialog.
     */
    data object DismissThirdPartyAutofillDialogClick : VaultAction()

    /**
     * Click to share cipher decryption error details.
     */
    data class ShareCipherDecryptionErrorClick(
        val selectedCipherId: String,
    ) : VaultAction()

    /**
     * Click to submit the update kdf password reprompt form.
     */
    data class KdfUpdatePasswordRepromptSubmit(
        val password: String,
    ) : VaultAction()

    /**
     * Click to share all cipher decryption error details.
     */
    data object ShareAllCipherDecryptionErrorsClick : VaultAction()

    /**
     * User clicked the SSH key types button.
     */
    data object SshKeyGroupClick : VaultAction()

    /**
     * User clicked the bank account types button.
     */
    data object BankAccountGroupClick : VaultAction()

    /**
     * User clicked the license types button.
     */
    data object LicenseGroupClick : VaultAction()

    /**
     * User clicked the passport types button.
     */
    data object PassportGroupClick : VaultAction()

    /**
     * User clicked the archive button.
     */
    data object ArchiveClick : VaultAction()

    /**
     * User clicked the trash button.
     */
    data object TrashClick : VaultAction()

    /**
     * The user has requested that any visible dialogs are dismissed.
     */
    data object DialogDismiss : VaultAction()

    /**
     * User clicked the Try Again button when there is an error displayed.
     */
    data object TryAgainClick : VaultAction()

    /**
     * User clicked an overflow action.
     */
    data class OverflowOptionClick(
        val overflowAction: ListingItemOverflowAction.VaultAction,
    ) : VaultAction()

    /**
     * User submitted their master password to authenticate before continuing with
     * the selected overflow action.
     */
    data class OverflowMasterPasswordRepromptSubmit(
        val overflowAction: ListingItemOverflowAction.VaultAction,
        val password: String,
    ) : VaultAction()

    /**
     * User submitted their master password to authenticate before continuing with the primary
     * action.
     */
    data class MasterPasswordRepromptSubmit(
        val item: VaultState.ViewState.VaultItem,
        val password: String,
    ) : VaultAction()

    /**
     * The lifecycle of the VaultScreen has entered a resumed state.
     */
    data object LifecycleResumed : VaultAction()

    /**
     * User has clicked button to bring up the add item selection dialog.
     */
    data object SelectAddItemType : VaultAction()

    /**
     * User clicked the upgrade to Premium button.
     */
    data object UpgradeToPremiumClick : VaultAction()

    /**
     * User clicked the dismiss button on an action card.
     */
    data class DismissActionCardClick(
        val actionCard: VaultState.ActionCardState,
    ) : VaultAction()

    /**
     * User clicked "Don't remind me again" on an autofill action card.
     */
    data object AutofillActionCardOptOutClick : VaultAction()

    /**
     * User clicked the header of the given [section] to expand or collapse it.
     */
    data class SectionHeaderClick(
        val section: VaultSection,
    ) : VaultAction()

    /**
     * User clicked the primary button on an action card.
     */
    data class ActionCardClick(
        val actionCard: VaultState.ActionCardState,
    ) : VaultAction()

    /**
     * User dismissed the reverse Premium trial welcome sheet.
     */
    data object PremiumTrialWelcomeDismiss : VaultAction()

    /**
     * User dismissed the reminder shown on the last day of the reverse Premium trial without
     * upgrading.
     */
    data object PremiumTrialLastDayDialogDismiss : VaultAction()

    /**
     * User clicked Keep Premium on the reminder shown on the last day of the reverse Premium
     * trial.
     */
    data object PremiumTrialLastDayDialogKeepPremiumClick : VaultAction()

    /**
     * User clicked the reverse Premium trial row.
     */
    data object PremiumTrialRowClick : VaultAction()

    /**
     * User dismissed the dialog telling them that they are on the Free plan after their reverse
     * Premium trial.
     */
    data object PremiumTrialFreePlanDialogDismiss : VaultAction()

    /**
     * Models actions that the [VaultViewModel] itself might send.
     */
    sealed class Internal : VaultAction() {

        /**
         * Indicates that the user notification policy has changed.
         */
        data class UserNotificationPolicyReceive(
            val policyInfo: UserNotificationPolicyData?,
        ) : Internal()

        /**
         * Indicates that the icon loading setting has been changed.
         */
        data class IconLoadingSettingReceive(
            val isIconLoadingDisabled: Boolean,
        ) : Internal()

        /**
         * Indicates that the there is not internet connection.
         */
        data object InternetConnectionErrorReceived : Internal()

        /**
         * Indicates a result for generating a verification code has been received.
         */
        data class GenerateTotpResultReceive(
            val result: GenerateTotpResult,
        ) : Internal()

        /**
         * Indicates that the pull to refresh feature toggle has changed.
         */
        data class PullToRefreshEnableReceive(val isPullToRefreshEnabled: Boolean) : Internal()

        /**
         * Indicates a change in user state has been received.
         */
        data class UserStateUpdateReceive(
            val userState: UserState?,
        ) : Internal()

        /**
         * Indicates a vault data was received.
         */
        data class VaultDataReceive(
            val validTotpIds: Set<String>,
            val vaultData: DataState<VaultData>,
        ) : Internal()

        /**
         * Indicates that a result for verifying the user's master password has been received.
         */
        data class OverflowValidatePasswordResultReceive(
            val overflowAction: ListingItemOverflowAction.VaultAction,
            val result: ValidatePasswordResult,
        ) : Internal()

        /**
         * Indicates that a result for verifying the user's master password has been received.
         */
        data class ValidatePasswordResultReceive(
            val item: VaultState.ViewState.VaultItem,
            val result: ValidatePasswordResult,
        ) : Internal()

        /**
         * Indicates that a snackbar data was received.
         */
        data class SnackbarDataReceive(
            val data: BitwardenSnackbarData,
        ) : Internal()

        /**
         * Indicates that the flight recorder data was received.
         */
        data class FlightRecorderDataReceive(
            val data: FlightRecorderDataSet,
        ) : Internal()

        /**
         * Indicates that a policy update has been received.
         */
        data class PolicyUpdateReceive(
            val restrictItemTypesPolicyOrdIds: List<String>,
        ) : Internal()

        /**
         * Indicates that a decryption error has occurred.
         */
        data class DecryptionErrorReceive(
            val title: Text,
            val message: Text,
            val error: Throwable?,
        ) : Internal()

        /**
         * Indicates that a result for updating the kdf has been received.
         */
        data class UpdatedKdfToMinimumsReceived(
            val result: UpdateKdfMinimumsResult,
        ) : Internal()

        /**
         * Indicates the forced sync triggered for a KDF update check has completed.
         */
        data object KdfSyncCompletedReceive : Internal()

        /**
         * Indicates a vault sync started from the vault screen has completed.
         *
         * @property isManualSync whether the sync was started from the sync button or "try again"
         * rather than pull to refresh.
         */
        data class SyncResultReceive(
            val result: SyncVaultDataResult,
            val isManualSync: Boolean,
        ) : Internal()

        /**
         * Indicates that the New Item Types feature flag has been updated.
         */
        data class NewItemTypesFlagUpdateReceive(
            val isEnabled: Boolean,
        ) : Internal()

        /**
         * Indicates that the VFO-1 foundation feature flag has been updated.
         */
        data class Vfo1FoundationFlagUpdateReceive(
            val isEnabled: Boolean,
        ) : Internal()

        /**
         * Indicates that the archive cipher result has been received.
         */
        data class ArchiveCipherReceive(
            val result: ArchiveCipherResult,
        ) : Internal()

        /**
         * Indicates that the unarchive cipher result has been received.
         */
        data class UnarchiveCipherReceive(
            val result: UnarchiveCipherResult,
        ) : Internal()

        /**
         * Indicates that the archive action card dismissed state has been updated.
         */
        data class IntroducingArchiveActionCardDismissedFlowReceive(
            val isDismissed: Boolean,
        ) : Internal()

        /**
         * Indicates that the autofill prompt to show on the vault has been updated.
         */
        data class AutofillPromptStatusReceive(
            val autofillPromptStatus: AutofillPromptStatus?,
        ) : Internal()

        /**
         * Indicates that the set of collapsed vault sections has been updated.
         */
        data class CollapsedSectionsReceive(
            val collapsedSections: Set<VaultSection>,
        ) : Internal()

        /**
         * Indicates that the Premium upgrade banner eligibility has been updated.
         */
        data class PremiumUpgradeBannerEligibilityReceive(
            val premiumCard: PremiumCard,
        ) : Internal()

        /**
         * Indicates that the "Upgraded to Premium" action card eligibility has been updated.
         */
        data class UpgradedToPremiumCardEligibilityReceive(
            val isEligible: Boolean,
        ) : Internal()

        /**
         * Indicates that the reverse Premium trial state has been updated.
         */
        data class PremiumTrialStateReceive(
            val premiumTrialState: PremiumTrialState,
        ) : Internal()

        /**
         * Indicates that the reverse Premium trial row state has been updated.
         */
        data class PremiumTrialRowStateReceive(
            val rowState: PremiumTrialRowState,
        ) : Internal()

        /**
         * Indicates whether the in-app upgrade flow is available has been updated.
         */
        data class InAppUpgradeAvailabilityReceive(
            val isAvailable: Boolean,
        ) : Internal()

        /**
         * Indicates whether the reverse Premium trial welcome should be shown, or the length of
         * the trial it describes, has been updated.
         */
        data class PremiumTrialWelcomeEligibilityReceive(
            val shouldShow: Boolean,
            val trialLengthDays: Int?,
        ) : Internal()

        /**
         * Indicates whether the reminder for the last day of the reverse Premium trial should be
         * shown has been updated.
         */
        data class PremiumTrialLastDayDialogEligibilityReceive(
            val shouldShow: Boolean,
        ) : Internal()

        /**
         * Indicates whether the dialog telling the user that they are on the Free plan after their
         * reverse Premium trial should be shown has been updated.
         */
        data class PremiumTrialFreePlanDialogEligibilityReceive(
            val shouldShow: Boolean,
        ) : Internal()

        /**
         * Indicates that the Premium pricing has been fetched.
         */
        data class PremiumPricingResultReceive(
            val result: PremiumPlanPricingResult,
        ) : Internal()
    }
}
