package com.x8bit.bitwarden.ui.tools.feature.send

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Icon
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.rememberTopAppBarState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.core.net.toUri
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.bitwarden.ui.platform.base.util.EventsEffect
import com.bitwarden.ui.platform.components.appbar.BitwardenMediumTopAppBar
import com.bitwarden.ui.platform.components.appbar.action.BitwardenOverflowActionItem
import com.bitwarden.ui.platform.components.appbar.action.BitwardenSearchActionItem
import com.bitwarden.ui.platform.components.appbar.model.OverflowMenuItemData
import com.bitwarden.ui.platform.components.badge.premiumTrialSupportingLabelData
import com.bitwarden.ui.platform.components.button.model.BitwardenButtonData
import com.bitwarden.ui.platform.components.card.BitwardenActionCard
import com.bitwarden.ui.platform.components.content.BitwardenErrorContent
import com.bitwarden.ui.platform.components.content.BitwardenLoadingContent
import com.bitwarden.ui.platform.components.dialog.BitwardenBasicDialog
import com.bitwarden.ui.platform.components.dialog.BitwardenLoadingDialog
import com.bitwarden.ui.platform.components.dialog.BitwardenSelectionDialog
import com.bitwarden.ui.platform.components.dialog.PremiumRequiredDialog
import com.bitwarden.ui.platform.components.dialog.row.BitwardenBasicDialogRow
import com.bitwarden.ui.platform.components.fab.BitwardenFloatingActionButton
import com.bitwarden.ui.platform.components.scaffold.BitwardenScaffold
import com.bitwarden.ui.platform.components.scaffold.model.rememberBitwardenPullToRefreshState
import com.bitwarden.ui.platform.components.snackbar.BitwardenSnackbarHost
import com.bitwarden.ui.platform.components.snackbar.model.rememberBitwardenSnackbarHostState
import com.bitwarden.ui.platform.components.util.rememberVectorPainter
import com.bitwarden.ui.platform.composition.LocalIntentManager
import com.bitwarden.ui.platform.manager.IntentManager
import com.bitwarden.ui.platform.resource.BitwardenDrawable
import com.bitwarden.ui.platform.resource.BitwardenString
import com.bitwarden.ui.platform.theme.BitwardenTheme
import com.bitwarden.ui.util.asText
import com.x8bit.bitwarden.data.platform.manager.model.AppResumeScreenData
import com.x8bit.bitwarden.data.platform.manager.util.AppResumeStateManager
import com.x8bit.bitwarden.data.platform.manager.util.RegisterScreenDataOnLifecycleEffect
import com.x8bit.bitwarden.ui.platform.composition.LocalAppResumeStateManager
import com.x8bit.bitwarden.ui.platform.feature.search.model.SearchType
import com.x8bit.bitwarden.ui.platform.feature.vaultunlocked.VaultUnlockedGraph
import com.x8bit.bitwarden.ui.tools.feature.send.addedit.ModeType
import com.x8bit.bitwarden.ui.tools.feature.send.handlers.SendHandlers
import com.x8bit.bitwarden.ui.tools.feature.send.model.SendItemType
import com.x8bit.bitwarden.ui.tools.feature.send.model.UpgradedToPremiumCardData
import com.x8bit.bitwarden.ui.tools.feature.send.util.selectionText
import kotlinx.collections.immutable.persistentListOf

/**
 * UI for the send screen.
 */
@Suppress("LongMethod", "CyclomaticComplexMethod")
@Composable
fun SendScreen(
    onNavigateToAddEditSend: (VaultUnlockedGraph.AddEditSendRoute) -> Unit,
    onNavigateToViewSend: (VaultUnlockedGraph.ViewSendRoute) -> Unit,
    onNavigateToSendFilesList: () -> Unit,
    onNavigateToSendTextList: () -> Unit,
    onNavigateToSearchSend: (searchType: SearchType.Sends) -> Unit,
    onNavigateToPlan: () -> Unit,
    viewModel: SendViewModel = hiltViewModel(),
    intentManager: IntentManager = LocalIntentManager.current,
    appResumeStateManager: AppResumeStateManager = LocalAppResumeStateManager.current,
) {
    val state by viewModel.stateFlow.collectAsStateWithLifecycle()
    val pullToRefreshState = rememberBitwardenPullToRefreshState(
        isEnabled = state.isPullToRefreshEnabled,
        isRefreshing = state.isRefreshing,
        onRefresh = { viewModel.trySendAction(SendAction.RefreshPull) },
    )

    RegisterScreenDataOnLifecycleEffect(
        appResumeStateManager = appResumeStateManager,
    ) {
        AppResumeScreenData.SendScreen
    }

    val snackbarHostState = rememberBitwardenSnackbarHostState()
    EventsEffect(viewModel = viewModel) { event ->
        when (event) {
            is SendEvent.NavigateToSearch -> onNavigateToSearchSend(SearchType.Sends.All)

            is SendEvent.NavigateNewSend -> {
                onNavigateToAddEditSend(
                    VaultUnlockedGraph.AddEditSendRoute(
                        modeType = ModeType.ADD,
                        sendType = event.sendType,
                    ),
                )
            }

            is SendEvent.NavigateToEditSend -> {
                onNavigateToAddEditSend(
                    VaultUnlockedGraph.AddEditSendRoute(
                        modeType = ModeType.EDIT,
                        sendType = event.sendType,
                        sendId = event.sendId,
                    ),
                )
            }

            is SendEvent.NavigateToViewSend -> {
                onNavigateToViewSend(
                    VaultUnlockedGraph.ViewSendRoute(
                        sendId = event.sendId,
                        sendType = event.sendType,
                    ),
                )
            }

            is SendEvent.NavigateToAboutSend -> {
                intentManager.launchUri("https://bitwarden.com/products/send".toUri())
            }

            is SendEvent.ShowShareSheet -> intentManager.shareText(event.url)
            is SendEvent.ShowSnackbar -> snackbarHostState.showSnackbar(event.data)
            SendEvent.NavigateToFileSends -> onNavigateToSendFilesList()
            SendEvent.NavigateToTextSends -> onNavigateToSendTextList()
            is SendEvent.NavigateToUrl -> intentManager.launchUri(event.url.toUri())
            SendEvent.NavigateToPlanModal -> onNavigateToPlan()
        }
    }

    SendDialogs(
        dialogState = state.dialogState,
        isPremiumTrialActive = state.isPremiumTrialActive,
        onAddSendSelected = { viewModel.trySendAction(SendAction.AddSendSelected(it)) },
        onUpgradeToPremiumClick = {
            viewModel.trySendAction(SendAction.UpgradeToPremiumClick)
        },
        onDismissRequest = { viewModel.trySendAction(SendAction.DismissDialog) },
    )

    val sendHandlers = remember(viewModel) { SendHandlers.create(viewModel) }
    val scrollBehavior = TopAppBarDefaults.pinnedScrollBehavior(
        state = rememberTopAppBarState(),
    )
    BitwardenScaffold(
        modifier = Modifier.nestedScroll(scrollBehavior.nestedScrollConnection),
        topBar = {
            BitwardenMediumTopAppBar(
                title = stringResource(id = BitwardenString.send),
                scrollBehavior = scrollBehavior,
                actions = {
                    BitwardenSearchActionItem(
                        contentDescription = stringResource(id = BitwardenString.search_sends),
                        isDisplayed = state.shouldShowSearchIcon,
                        onClick = { viewModel.trySendAction(SendAction.SearchClick) },
                    )
                    BitwardenOverflowActionItem(
                        menuItemDataList = persistentListOf(
                            OverflowMenuItemData(
                                text = stringResource(id = BitwardenString.sync),
                                onClick = { viewModel.trySendAction(SendAction.SyncClick) },
                            ),
                            OverflowMenuItemData(
                                text = stringResource(id = BitwardenString.lock),
                                onClick = { viewModel.trySendAction(SendAction.LockClick) },
                            ),
                            OverflowMenuItemData(
                                text = stringResource(id = BitwardenString.about_send),
                                onClick = { viewModel.trySendAction(SendAction.AboutSendClick) },
                                isExternalLink = true,
                            ),
                        ),
                    )
                },
            )
        },
        floatingActionButton = {
            AnimatedVisibility(
                visible = state.viewState.shouldDisplayFab,
                enter = scaleIn(),
                exit = scaleOut(),
            ) {
                BitwardenFloatingActionButton(
                    onClick = { viewModel.trySendAction(SendAction.AddSendClick) },
                    painter = rememberVectorPainter(id = BitwardenDrawable.ic_plus_large),
                    contentDescription = stringResource(id = BitwardenString.add_item),
                    modifier = Modifier.testTag(tag = "AddItemButton"),
                )
            }
        },
        pullToRefreshState = pullToRefreshState,
        snackbarHost = { BitwardenSnackbarHost(bitwardenHostState = snackbarHostState) },
    ) {
        val contentModifier = Modifier.fillMaxSize()
        val upgradedToPremiumCardData = UpgradedToPremiumCardData(
            onCardClick = {
                viewModel.trySendAction(SendAction.UpgradedToPremiumCardClick)
            },
            onCardDismiss = {
                viewModel.trySendAction(SendAction.UpgradedToPremiumCardDismiss)
            },
        ).takeIf { state.isUpgradedToPremiumCardEligible }
        when (val viewState = state.viewState) {
            is SendState.ViewState.Content -> SendContent(
                policyDisablesSend = state.policyDisablesSend,
                shouldShowTypesSection = state.shouldShowTypesSection,
                state = viewState,
                upgradedToPremiumCardData = upgradedToPremiumCardData,
                sendHandlers = sendHandlers,
                modifier = contentModifier,
            )

            SendState.ViewState.Empty -> SendEmpty(
                policyDisablesSend = state.policyDisablesSend,
                onAddItemClick = { viewModel.trySendAction(SendAction.AddSendClick) },
                upgradedToPremiumCardData = upgradedToPremiumCardData,
                modifier = contentModifier,
            )

            is SendState.ViewState.Error -> BitwardenErrorContent(
                message = viewState.message(),
                buttonData = BitwardenButtonData(
                    label = BitwardenString.try_again.asText(),
                    onClick = { viewModel.trySendAction(SendAction.RefreshClick) },
                ),
                modifier = contentModifier,
            )

            SendState.ViewState.Loading -> BitwardenLoadingContent(
                modifier = contentModifier,
            )
        }
    }
}

@Composable
private fun SendDialogs(
    dialogState: SendState.DialogState?,
    isPremiumTrialActive: Boolean,
    onAddSendSelected: (SendItemType) -> Unit,
    onUpgradeToPremiumClick: () -> Unit,
    onDismissRequest: () -> Unit,
) {
    when (dialogState) {
        is SendState.DialogState.Error -> BitwardenBasicDialog(
            title = dialogState.title?.invoke(),
            message = dialogState.message(),
            onDismissRequest = onDismissRequest,
            throwable = dialogState.throwable,
        )

        is SendState.DialogState.Loading -> BitwardenLoadingDialog(
            text = dialogState.message(),
        )

        SendState.DialogState.SelectSendAddType -> BitwardenSelectionDialog(
            title = stringResource(id = BitwardenString.type),
            onDismissRequest = onDismissRequest,
        ) {
            val premiumTrialSupportingLabel = premiumTrialSupportingLabelData()
            listOf(SendItemType.TEXT, SendItemType.FILE).forEach { sendItemType ->
                BitwardenBasicDialogRow(
                    text = sendItemType.selectionText(),
                    onClick = { onAddSendSelected(sendItemType) },
                    supportingLabel = premiumTrialSupportingLabel.takeIf {
                        isPremiumTrialActive && sendItemType == SendItemType.FILE
                    },
                )
            }
        }

        is SendState.DialogState.FileTypeRequiresPremium -> {
            PremiumRequiredDialog(
                message = stringResource(id = BitwardenString.send_file_premium_required),
                isInAppUpgradeAvailable = dialogState.isInAppUpgradeAvailable,
                onUpgradeToPremiumClick = onUpgradeToPremiumClick,
                onDismissRequest = onDismissRequest,
            )
        }

        null -> Unit
    }
}

/**
 * Action card rendered at the top of the Send list when the user has just upgraded to premium.
 * Owned by the screen so it can be hosted inside each view state's scrollable container.
 */
@Composable
internal fun UpgradedToPremiumActionCard(
    onActionClick: () -> Unit,
    onDismissClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    BitwardenActionCard(
        cardTitle = stringResource(id = BitwardenString.upgraded_to_premium),
        cardSubtitle = stringResource(
            id = BitwardenString.you_now_have_access_to_all_advanced_security_features,
        ),
        actionButton = BitwardenButtonData(
            label = BitwardenString.learn_more.asText(),
            onClick = onActionClick,
            isExternalLink = true,
        ),
        leadingContent = {
            Icon(
                painter = rememberVectorPainter(id = BitwardenDrawable.ic_star),
                contentDescription = null,
                tint = BitwardenTheme.colorScheme.icon.secondary,
            )
        },
        onDismissClick = onDismissClick,
        modifier = modifier,
    )
}
