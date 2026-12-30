package com.x8bit.bitwarden.ui.platform.feature.settings.vault

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.rememberTopAppBarState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.bitwarden.ui.platform.base.util.EventsEffect
import com.bitwarden.ui.platform.base.util.mirrorIfRtl
import com.bitwarden.ui.platform.base.util.standardHorizontalMargin
import com.bitwarden.ui.platform.components.appbar.BitwardenTopAppBar
import com.bitwarden.ui.platform.components.badge.NotificationBadge
import com.bitwarden.ui.platform.components.button.BitwardenTextSelectionButton
import com.bitwarden.ui.platform.components.button.model.BitwardenButtonData
import com.bitwarden.ui.platform.components.card.BitwardenActionCard
import com.bitwarden.ui.platform.components.card.actionCardExitAnimation
import com.bitwarden.ui.platform.components.dialog.BitwardenSelectionDialog
import com.bitwarden.ui.platform.components.dialog.row.BitwardenSelectionRow
import com.bitwarden.ui.platform.components.model.CardStyle
import com.bitwarden.ui.platform.components.row.BitwardenTextRow
import com.bitwarden.ui.platform.components.scaffold.BitwardenScaffold
import com.bitwarden.ui.platform.components.snackbar.BitwardenSnackbarHost
import com.bitwarden.ui.platform.components.snackbar.model.rememberBitwardenSnackbarHostState
import com.bitwarden.ui.platform.components.util.rememberVectorPainter
import com.bitwarden.ui.platform.resource.BitwardenDrawable
import com.bitwarden.ui.platform.resource.BitwardenString
import com.bitwarden.ui.platform.theme.BitwardenTheme
import com.bitwarden.ui.util.Text
import com.bitwarden.ui.util.asText
import kotlinx.collections.immutable.ImmutableList

/**
 * Displays the vault settings screen.
 */
@Suppress("LongMethod")
@Composable
fun VaultSettingsScreen(
    onNavigateBack: () -> Unit,
    onNavigateToExportVault: () -> Unit,
    onNavigateToFolders: () -> Unit,
    onNavigateToImportLogins: () -> Unit,
    onNavigateToImportItems: () -> Unit,
    viewModel: VaultSettingsViewModel = hiltViewModel(),
) {
    val state by viewModel.stateFlow.collectAsStateWithLifecycle()

    val snackbarHostState = rememberBitwardenSnackbarHostState()
    EventsEffect(viewModel = viewModel) { event ->
        when (event) {
            VaultSettingsEvent.NavigateBack -> onNavigateBack()
            VaultSettingsEvent.NavigateToExportVault -> onNavigateToExportVault()
            VaultSettingsEvent.NavigateToFolders -> onNavigateToFolders()
            is VaultSettingsEvent.NavigateToImportVault -> onNavigateToImportLogins()
            is VaultSettingsEvent.NavigateToImportItems -> onNavigateToImportItems()
            is VaultSettingsEvent.ShowSnackbar -> snackbarHostState.showSnackbar(event.data)
        }
    }

    val scrollBehavior = TopAppBarDefaults.pinnedScrollBehavior(rememberTopAppBarState())
    BitwardenScaffold(
        modifier = Modifier
            .fillMaxSize()
            .nestedScroll(scrollBehavior.nestedScrollConnection),
        topBar = {
            BitwardenTopAppBar(
                title = stringResource(id = BitwardenString.vault),
                scrollBehavior = scrollBehavior,
                navigationIcon = rememberVectorPainter(id = BitwardenDrawable.ic_back),
                navigationIconContentDescription = stringResource(id = BitwardenString.back),
                onNavigationIconClick = { viewModel.trySendAction(VaultSettingsAction.BackClick) },
            )
        },
        snackbarHost = {
            BitwardenSnackbarHost(
                bitwardenHostState = snackbarHostState,
            )
        },
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState()),
        ) {
            Spacer(modifier = Modifier.height(12.dp))
            AnimatedVisibility(
                visible = state.showImportActionCard,
                label = "ImportLoginsActionCard",
                exit = actionCardExitAnimation(),
            ) {
                BitwardenActionCard(
                    cardTitle = stringResource(id = BitwardenString.import_saved_logins),
                    actionButton = BitwardenButtonData(
                        label = BitwardenString.get_started.asText(),
                        onClick = {
                            viewModel.trySendAction(VaultSettingsAction.ImportLoginsCardCtaClick)
                        },
                    ),
                    cardSubtitle = stringResource(BitwardenString.use_a_computer_to_import_logins),
                    onDismissClick = {
                        viewModel.trySendAction(VaultSettingsAction.ImportLoginsCardDismissClick)
                    },
                    leadingContent = {
                        NotificationBadge(notificationCount = 1)
                    },
                    modifier = Modifier
                        .standardHorizontalMargin()
                        .padding(bottom = 16.dp),
                )
            }
            BitwardenTextRow(
                text = stringResource(id = BitwardenString.my_folders),
                onClick = { viewModel.trySendAction(VaultSettingsAction.FoldersButtonClick) },
                withDivider = false,
                cardStyle = CardStyle.Top(),
                modifier = Modifier
                    .testTag("FoldersLabel")
                    .standardHorizontalMargin()
                    .fillMaxWidth(),
            )

            BitwardenTextRow(
                text = stringResource(BitwardenString.export_vault),
                onClick = { viewModel.trySendAction(VaultSettingsAction.ExportVaultClick) },
                withDivider = false,
                cardStyle = CardStyle.Middle(),
                modifier = Modifier
                    .testTag("ExportVaultLabel")
                    .standardHorizontalMargin()
                    .fillMaxWidth(),
            )

            BitwardenTextRow(
                text = stringResource(BitwardenString.import_items),
                onClick = { viewModel.trySendAction(VaultSettingsAction.ImportItemsClick) },
                withDivider = false,
                cardStyle = CardStyle.Bottom,
                modifier = Modifier
                    .testTag("ImportItemsLinkItemView")
                    .standardHorizontalMargin()
                    .fillMaxWidth(),
            ) {
                if (state.showImportItemsChevron) {
                    Icon(
                        painter = rememberVectorPainter(id = BitwardenDrawable.ic_chevron_right),
                        contentDescription = null,
                        tint = BitwardenTheme.colorScheme.icon.primary,
                        modifier = Modifier
                            .mirrorIfRtl()
                            .size(size = 16.dp),
                    )
                }
            }
            if (state.shouldShowDefaultItemOwnerSettings) {
                Spacer(modifier = Modifier.height(height = 16.dp))
                DefaultOwnerSelectionRow(
                    options = state.availableOwners,
                    selectedOption = state.selectedOwner,
                    onOwnerSelect = {
                        viewModel.trySendAction(
                            VaultSettingsAction.DefaultOwnerSelect(organizationId = it),
                        )
                    },
                    modifier = Modifier
                        .testTag("DefaultOwnerChooser")
                        .standardHorizontalMargin()
                        .fillMaxWidth(),
                )
                if (state.shouldShowDefaultCollection) {
                    Spacer(modifier = Modifier.height(height = 8.dp))
                    DefaultCollectionSelectionRow(
                        options = state.availableCollections,
                        selectedOption = state.selectedCollection,
                        onCollectionSelect = {
                            viewModel.trySendAction(
                                VaultSettingsAction.DefaultCollectionSelect(collectionId = it),
                            )
                        },
                        modifier = Modifier
                            .testTag("DefaultCollectionChooser")
                            .standardHorizontalMargin()
                            .fillMaxWidth(),
                    )
                }
            }
            Spacer(modifier = Modifier.height(height = 16.dp))
            Spacer(modifier = Modifier.navigationBarsPadding())
        }
    }
}

@Composable
private fun DefaultOwnerSelectionRow(
    options: ImmutableList<VaultSettingsState.OwnerOption>,
    selectedOption: VaultSettingsState.OwnerOption?,
    onOwnerSelect: (String?) -> Unit,
    modifier: Modifier = Modifier,
) {
    KeyedSelectionButton(
        label = stringResource(id = BitwardenString.default_owner),
        supportingText = stringResource(id = BitwardenString.default_owner_description),
        options = options.map { KeyedSelectionOption(id = it.id, name = it.name) },
        selectedOptionId = selectedOption?.id,
        selectedOptionLabel = selectedOption?.name?.invoke(),
        onOptionSelect = onOwnerSelect,
        modifier = modifier,
    )
}

@Composable
private fun DefaultCollectionSelectionRow(
    options: ImmutableList<VaultSettingsState.CollectionOption>,
    selectedOption: VaultSettingsState.CollectionOption?,
    onCollectionSelect: (String?) -> Unit,
    modifier: Modifier = Modifier,
) {
    KeyedSelectionButton(
        label = stringResource(id = BitwardenString.default_collection),
        supportingText = stringResource(id = BitwardenString.default_collection_description),
        options = options.map { KeyedSelectionOption(id = it.id, name = it.name) },
        selectedOptionId = selectedOption?.id,
        selectedOptionLabel = selectedOption?.name?.invoke(),
        onOptionSelect = onCollectionSelect,
        modifier = modifier,
    )
}

@Composable
private fun KeyedSelectionButton(
    label: String,
    supportingText: String,
    options: List<KeyedSelectionOption>,
    selectedOptionId: String?,
    selectedOptionLabel: String?,
    onOptionSelect: (String?) -> Unit,
    modifier: Modifier = Modifier,
) {
    var shouldShowDialog by rememberSaveable { mutableStateOf(value = false) }
    BitwardenTextSelectionButton(
        label = label,
        selectedOption = selectedOptionLabel,
        onClick = { shouldShowDialog = true },
        cardStyle = CardStyle.Full,
        supportingText = supportingText,
        semanticRole = Role.DropdownList,
        modifier = modifier,
    )
    if (shouldShowDialog) {
        BitwardenSelectionDialog(
            title = label,
            onDismissRequest = { shouldShowDialog = false },
        ) {
            options.forEach { option ->
                BitwardenSelectionRow(
                    text = option.name,
                    isSelected = option.id == selectedOptionId,
                    onClick = {
                        shouldShowDialog = false
                        onOptionSelect(option.id)
                    },
                )
            }
        }
    }
}

private data class KeyedSelectionOption(
    val id: String?,
    val name: Text,
)

@Preview
@Composable
private fun KeyedSelectionButton_preview() {
    BitwardenTheme {
        KeyedSelectionButton(
            label = "Default owner",
            supportingText = "Choose the default vault or organization for newly created items.",
            options = listOf(
                KeyedSelectionOption(id = null, name = "My vault".asText()),
                KeyedSelectionOption(id = "org-1", name = "Acme".asText()),
            ),
            selectedOptionId = "org-1",
            selectedOptionLabel = "Acme",
            onOptionSelect = {},
        )
    }
}
