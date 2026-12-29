package com.x8bit.bitwarden.ui.platform.feature.settings.vault

import androidx.lifecycle.viewModelScope
import com.bitwarden.collections.CollectionView
import com.bitwarden.core.data.manager.BuildInfoManager
import com.bitwarden.core.data.repository.model.DataState
import com.bitwarden.policies.PolicyType
import com.bitwarden.ui.platform.base.BackgroundEvent
import com.bitwarden.ui.platform.base.BaseViewModel
import com.bitwarden.ui.platform.components.snackbar.model.BitwardenSnackbarData
import com.bitwarden.ui.platform.manager.snackbar.SnackbarRelayManager
import com.bitwarden.ui.platform.resource.BitwardenString
import com.bitwarden.ui.util.Text
import com.bitwarden.ui.util.asText
import com.x8bit.bitwarden.data.auth.repository.AuthRepository
import com.x8bit.bitwarden.data.auth.repository.model.UserState
import com.x8bit.bitwarden.data.platform.manager.FirstTimeActionManager
import com.x8bit.bitwarden.data.platform.manager.PolicyManager
import com.x8bit.bitwarden.data.platform.repository.SettingsRepository
import com.x8bit.bitwarden.data.platform.repository.util.resolveDefaultItemOwnership
import com.x8bit.bitwarden.data.vault.repository.VaultRepository
import com.x8bit.bitwarden.ui.platform.model.SnackbarRelay
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.toImmutableList
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.flow.update
import javax.inject.Inject

/**
 * View model for the vault screen.
 */
@Suppress("TooManyFunctions", "LongParameterList")
@HiltViewModel
class VaultSettingsViewModel @Inject constructor(
    snackbarRelayManager: SnackbarRelayManager<SnackbarRelay>,
    private val buildInfoManager: BuildInfoManager,
    private val firstTimeActionManager: FirstTimeActionManager,
    private val policyManager: PolicyManager,
    private val authRepository: AuthRepository,
    private val vaultRepository: VaultRepository,
    private val settingsRepository: SettingsRepository,
) : BaseViewModel<VaultSettingsState, VaultSettingsEvent, VaultSettingsAction>(
    initialState = run {
        val firstTimeState = firstTimeActionManager.currentOrDefaultUserFirstTimeState
        VaultSettingsState(
            showImportActionCard = firstTimeState.showImportLoginsCardInSettings,
            showImportItemsChevron = !buildInfoManager.isFdroid,
        )
    },
) {
    init {
        firstTimeActionManager
            .firstTimeStateFlow
            .map {
                VaultSettingsAction.Internal.UserFirstTimeStateChanged(
                    showImportLoginsCard = it.showImportLoginsCardInSettings,
                )
            }
            .onEach(::sendAction)
            .launchIn(viewModelScope)

        snackbarRelayManager
            .getSnackbarDataFlow(SnackbarRelay.LOGINS_IMPORTED)
            .map { VaultSettingsAction.Internal.SnackbarDataReceived(it) }
            .onEach(::sendAction)
            .launchIn(viewModelScope)

        @OptIn(ExperimentalCoroutinesApi::class)
        authRepository
            .userStateFlow
            .flatMapLatest { userState ->
                combine(
                    vaultRepository.collectionsStateFlow,
                    policyManager
                        .getActivePoliciesFlow(type = PolicyType.ORGANIZATION_DATA_OWNERSHIP)
                        .onStart {
                            emit(
                                policyManager.getActivePolicies(
                                    type = PolicyType.ORGANIZATION_DATA_OWNERSHIP,
                                ),
                            )
                        },
                    settingsRepository.defaultItemOrganizationIdStateFlow,
                    settingsRepository.defaultItemCollectionIdStateFlow,
                ) { collectionsState, ownershipPolicies, savedOrgId, savedCollectionId ->
                    VaultSettingsAction.Internal.DefaultItemOwnershipDataChanged(
                        activeAccount = userState?.activeAccount,
                        collectionsState = collectionsState,
                        ownershipPolicyOrgIds = ownershipPolicies.map { it.organizationId }.toSet(),
                        savedOrganizationId = savedOrgId,
                        savedCollectionId = savedCollectionId,
                    )
                }
            }
            .onEach(::sendAction)
            .launchIn(viewModelScope)
    }

    override fun handleAction(action: VaultSettingsAction): Unit = when (action) {
        VaultSettingsAction.BackClick -> handleBackClicked()
        is VaultSettingsAction.DefaultCollectionSelect -> handleDefaultCollectionSelect(action)
        is VaultSettingsAction.DefaultOwnerSelect -> handleDefaultOwnerSelect(action)
        VaultSettingsAction.ExportVaultClick -> handleExportVaultClicked()
        VaultSettingsAction.FoldersButtonClick -> handleFoldersButtonClicked()
        VaultSettingsAction.ImportItemsClick -> handleImportItemsClicked()
        VaultSettingsAction.ImportLoginsCardCtaClick -> handleImportLoginsCardClicked()
        VaultSettingsAction.ImportLoginsCardDismissClick -> handleImportLoginsCardDismissClicked()
        is VaultSettingsAction.Internal -> handleInternalAction(action)
    }

    private fun handleInternalAction(action: VaultSettingsAction.Internal) {
        when (action) {
            is VaultSettingsAction.Internal.UserFirstTimeStateChanged -> {
                handleUserFirstTimeStateChanged(action)
            }

            is VaultSettingsAction.Internal.SnackbarDataReceived -> {
                handleSnackbarDataReceived(action)
            }

            is VaultSettingsAction.Internal.DefaultItemOwnershipDataChanged -> {
                handleDefaultItemOwnershipDataChanged(action)
            }
        }
    }

    private fun handleDefaultOwnerSelect(action: VaultSettingsAction.DefaultOwnerSelect) {
        settingsRepository.defaultItemOrganizationId = action.organizationId
    }

    private fun handleDefaultCollectionSelect(
        action: VaultSettingsAction.DefaultCollectionSelect,
    ) {
        val effectiveOrgId = state.selectedOwnerId ?: return
        val isInvalidCollection = action.collectionId != null &&
            state.availableCollections.none { it.id == action.collectionId }
        if (isInvalidCollection) return
        if (settingsRepository.defaultItemOrganizationId != effectiveOrgId) {
            // Preserve any saved non-policy org and collection when clearing under a policy org.
            if (action.collectionId == null) return
            settingsRepository.defaultItemOrganizationId = effectiveOrgId
        }
        settingsRepository.defaultItemCollectionId = action.collectionId
    }

    private fun handleDefaultItemOwnershipDataChanged(
        action: VaultSettingsAction.Internal.DefaultItemOwnershipDataChanged,
    ) {
        val isPersonalDisabled = action.ownershipPolicyOrgIds.isNotEmpty()
        val showImportItemsChevron = !buildInfoManager.isFdroid && !isPersonalDisabled
        val enabledOrgs = action.activeAccount?.organizations?.filter { it.isEnabled }.orEmpty()
        val collections = action.collectionsState.data.orEmpty()
        val resolvedDefaults = settingsRepository.resolveDefaultItemOwnership(
            enabledOrgIds = enabledOrgs.map { it.id }.toSet(),
            collections = collections,
            savedOrganizationId = action.savedOrganizationId,
            savedCollectionId = action.savedCollectionId,
            shouldReset = action.collectionsState is DataState.Loaded &&
                action.activeAccount != null,
        )
        val policyOrgs = enabledOrgs.filter { it.id in action.ownershipPolicyOrgIds }
        val eligibleOrgs = if (policyOrgs.isNotEmpty()) policyOrgs else enabledOrgs
        mutableStateFlow.update { currentState ->
            currentState.withDefaultOwnershipData(
                showImportItemsChevron = showImportItemsChevron,
                eligibleOrgs = eligibleOrgs.map { it.id to it.name },
                collections = collections,
                resolvedDefaults = resolvedDefaults,
                isPersonalOwnershipDisabled = isPersonalDisabled,
            )
        }
    }

    private fun VaultSettingsState.withDefaultOwnershipData(
        showImportItemsChevron: Boolean,
        eligibleOrgs: List<Pair<String, String>>,
        collections: List<CollectionView>,
        resolvedDefaults: Pair<String?, String?>,
        isPersonalOwnershipDisabled: Boolean,
    ): VaultSettingsState {
        if (eligibleOrgs.isEmpty()) {
            return copy(
                showImportItemsChevron = showImportItemsChevron,
                availableOwners = persistentListOf(),
                selectedOwnerId = null,
                availableCollections = persistentListOf(),
                selectedCollectionId = null,
                isPersonalOwnershipDisabled = false,
            )
        }
        val selectedOrgId = resolvedDefaults.first
            ?.takeIf { id -> eligibleOrgs.any { it.first == id } }
            ?: if (isPersonalOwnershipDisabled) eligibleOrgs.first().first else null
        val writableOrgCollections = selectedOrgId
            ?.let { orgId ->
                collections.filter { !it.readOnly && it.organizationId == orgId && it.id != null }
            }
            .orEmpty()
        val selectedCollectionId = resolvedDefaults.second
            ?.takeIf { id ->
                selectedOrgId != null && writableOrgCollections.any { it.id == id }
            }
        return copy(
            showImportItemsChevron = showImportItemsChevron,
            availableOwners = buildOwnerOptions(
                enabledOrgItems = eligibleOrgs,
                isPersonalOwnershipDisabled = isPersonalOwnershipDisabled,
            ),
            selectedOwnerId = selectedOrgId,
            availableCollections = buildCollectionOptions(
                selectedOrgId = selectedOrgId,
                writableOrgCollections = writableOrgCollections,
            ),
            selectedCollectionId = selectedCollectionId,
            isPersonalOwnershipDisabled = isPersonalOwnershipDisabled,
        )
    }

    private fun buildOwnerOptions(
        enabledOrgItems: List<Pair<String, String>>,
        isPersonalOwnershipDisabled: Boolean,
    ): ImmutableList<VaultSettingsState.OwnerOption> = buildList {
        if (!isPersonalOwnershipDisabled) {
            add(
                VaultSettingsState.OwnerOption(
                    id = null,
                    name = BitwardenString.my_vault.asText(),
                ),
            )
        }
        addAll(
            enabledOrgItems.map { (id, name) ->
                VaultSettingsState.OwnerOption(id = id, name = name.asText())
            },
        )
    }.toImmutableList()

    private fun buildCollectionOptions(
        selectedOrgId: String?,
        writableOrgCollections: List<CollectionView>,
    ): ImmutableList<VaultSettingsState.CollectionOption> {
        if (selectedOrgId == null) return persistentListOf()
        return buildList {
            add(
                VaultSettingsState.CollectionOption(
                    id = null,
                    name = BitwardenString.none.asText(),
                ),
            )
            addAll(
                writableOrgCollections.map { collection ->
                    VaultSettingsState.CollectionOption(
                        id = collection.id,
                        name = collection.name.asText(),
                    )
                },
            )
        }.toImmutableList()
    }

    private fun handleSnackbarDataReceived(
        action: VaultSettingsAction.Internal.SnackbarDataReceived,
    ) {
        sendEvent(VaultSettingsEvent.ShowSnackbar(action.data))
    }

    private fun handleImportLoginsCardDismissClicked() {
        if (!state.showImportActionCard) return
        firstTimeActionManager.storeShowImportLoginsSettingsBadge(showBadge = false)
    }

    private fun handleImportLoginsCardClicked() {
        sendEvent(VaultSettingsEvent.NavigateToImportVault)
    }

    private fun handleUserFirstTimeStateChanged(
        action: VaultSettingsAction.Internal.UserFirstTimeStateChanged,
    ) {
        mutableStateFlow.update {
            it.copy(showImportActionCard = action.showImportLoginsCard)
        }
    }

    private fun handleBackClicked() {
        sendEvent(VaultSettingsEvent.NavigateBack)
    }

    private fun handleExportVaultClicked() {
        sendEvent(VaultSettingsEvent.NavigateToExportVault)
    }

    private fun handleFoldersButtonClicked() {
        sendEvent(VaultSettingsEvent.NavigateToFolders)
    }

    private fun handleImportItemsClicked() {
        if (!buildInfoManager.isFdroid &&
            policyManager.getActivePolicies(PolicyType.ORGANIZATION_DATA_OWNERSHIP).isEmpty()
        ) {
            sendEvent(VaultSettingsEvent.NavigateToImportItems)
        } else {
            sendEvent(VaultSettingsEvent.NavigateToImportVault)
        }
    }
}

/**
 * Models the state for the VaultSettingScreen.
 *
 * @property showImportActionCard Whether the import logins action card should be shown.
 * @property showImportItemsChevron Whether the import items chevron indicator should be shown.
 * @property availableOwners Selectable default owner options for newly created items.
 * @property selectedOwnerId The currently selected default organization ID, or `null` for personal.
 * @property availableCollections Selectable default collection options for the selected owner.
 * @property selectedCollectionId The currently selected default collection ID, or `null` for none.
 * @property isPersonalOwnershipDisabled Whether personal item ownership is disabled by policy.
 */
data class VaultSettingsState(
    val showImportActionCard: Boolean,
    val showImportItemsChevron: Boolean,
    val availableOwners: ImmutableList<OwnerOption> = persistentListOf(),
    val selectedOwnerId: String? = null,
    val availableCollections: ImmutableList<CollectionOption> = persistentListOf(),
    val selectedCollectionId: String? = null,
    val isPersonalOwnershipDisabled: Boolean = false,
) {
    /**
     * Whether the default owner selection section should be shown.
     */
    val shouldShowDefaultItemOwnerSettings: Boolean
        get() = availableOwners.any { it.id != null }

    /**
     * Whether the default collection selection dropdown should be shown.
     */
    val shouldShowDefaultCollection: Boolean
        get() = shouldShowDefaultItemOwnerSettings && selectedOwnerId != null

    /**
     * The currently selected default owner option, if available.
     */
    val selectedOwner: OwnerOption?
        get() = availableOwners.firstOrNull { it.id == selectedOwnerId }
            ?: availableOwners.firstOrNull()

    /**
     * The currently selected default collection option, if available.
     */
    val selectedCollection: CollectionOption?
        get() = availableCollections.firstOrNull { it.id == selectedCollectionId }
            ?: availableCollections.firstOrNull()

    /**
     * Models a selectable default owner option.
     *
     * @property id The organization ID, or `null` for the user's personal vault.
     * @property name The display label for this option.
     */
    data class OwnerOption(
        val id: String?,
        val name: Text,
    )

    /**
     * Models a selectable default collection option.
     *
     * @property id The collection ID, or `null` for no default collection.
     * @property name The display label for this option.
     */
    data class CollectionOption(
        val id: String?,
        val name: Text,
    )
}

/**
 * Models events for the vault screen.
 */
sealed class VaultSettingsEvent {
    /**
     * Navigate back.
     */
    data object NavigateBack : VaultSettingsEvent()

    /**
     * Navigate to the import vault URL.
     */
    data object NavigateToImportVault : VaultSettingsEvent()

    /**
     * Navigate to the import vault URL.
     */
    data object NavigateToImportItems : VaultSettingsEvent()

    /**
     * Navigate to the Export Vault screen.
     */
    data object NavigateToExportVault : VaultSettingsEvent()

    /**
     * Navigate to the Folders screen.
     */
    data object NavigateToFolders : VaultSettingsEvent()

    /**
     * Shows a snackbar with the given [data].
     */
    data class ShowSnackbar(val data: BitwardenSnackbarData) : VaultSettingsEvent(), BackgroundEvent
}

/**
 * Models actions for the vault screen.
 */
sealed class VaultSettingsAction {
    /**
     * User clicked back button.
     */
    data object BackClick : VaultSettingsAction()

    /**
     * Indicates that the user selected a default owner.
     */
    data class DefaultOwnerSelect(
        val organizationId: String?,
    ) : VaultSettingsAction()

    /**
     * Indicates that the user selected a default collection.
     */
    data class DefaultCollectionSelect(
        val collectionId: String?,
    ) : VaultSettingsAction()

    /**
     * Indicates that the user clicked the Export Vault button.
     */
    data object ExportVaultClick : VaultSettingsAction()

    /**
     * Indicates that the user clicked the Folders button.
     */
    data object FoldersButtonClick : VaultSettingsAction()

    /**
     * Indicates that the user clicked the Import Items button.
     */
    data object ImportItemsClick : VaultSettingsAction()

    /**
     * Indicates that the user clicked the CTA on the action card.
     */
    data object ImportLoginsCardCtaClick : VaultSettingsAction()

    /**
     * Indicates that the user dismissed the action card.
     */
    data object ImportLoginsCardDismissClick : VaultSettingsAction()

    /**
     * Internal actions not performed by user interation
     */
    sealed class Internal : VaultSettingsAction() {
        /**
         * Indicates that default item ownership inputs have changed.
         *
         * @property activeAccount The currently active account, if available.
         * @property collectionsState The latest vault collections state.
         * @property ownershipPolicyOrgIds Organization IDs enforcing personal ownership policy.
         * @property savedOrganizationId The persisted default organization ID, if any.
         * @property savedCollectionId The persisted default collection ID, if any.
         */
        data class DefaultItemOwnershipDataChanged(
            val activeAccount: UserState.Account?,
            val collectionsState: DataState<List<CollectionView>>,
            val ownershipPolicyOrgIds: Set<String>,
            val savedOrganizationId: String?,
            val savedCollectionId: String?,
        ) : Internal()

        /**
         * Indicates user first time state has changed.
         */
        data class UserFirstTimeStateChanged(
            val showImportLoginsCard: Boolean,
        ) : Internal()

        /**
         * Indicates that the snackbar data has been received.
         */
        data class SnackbarDataReceived(val data: BitwardenSnackbarData) : Internal()
    }
}
