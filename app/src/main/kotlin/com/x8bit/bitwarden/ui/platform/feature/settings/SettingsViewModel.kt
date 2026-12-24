package com.x8bit.bitwarden.ui.platform.feature.settings

import androidx.annotation.DrawableRes
import androidx.lifecycle.viewModelScope
import com.bitwarden.ui.platform.base.BaseViewModel
import com.bitwarden.ui.platform.base.DeferredBackgroundEvent
import com.bitwarden.ui.platform.resource.BitwardenDrawable
import com.bitwarden.ui.platform.resource.BitwardenPlurals
import com.bitwarden.ui.platform.resource.BitwardenString
import com.bitwarden.ui.util.Text
import com.bitwarden.ui.util.asPluralsText
import com.bitwarden.ui.util.asText
import com.x8bit.bitwarden.data.auth.repository.AuthRepository
import com.x8bit.bitwarden.data.billing.manager.PremiumStateManager
import com.x8bit.bitwarden.data.billing.manager.PremiumTrialManager
import com.x8bit.bitwarden.data.billing.manager.UPGRADED_TO_PREMIUM_LEARN_MORE_URL
import com.x8bit.bitwarden.data.billing.model.PremiumTrialRowState
import com.x8bit.bitwarden.data.billing.repository.model.PremiumTrialState
import com.x8bit.bitwarden.data.billing.repository.util.isPremiumViewEligible
import com.x8bit.bitwarden.data.platform.manager.FirstTimeActionManager
import com.x8bit.bitwarden.data.platform.manager.SpecialCircumstanceManager
import com.x8bit.bitwarden.data.platform.manager.model.SpecialCircumstance
import dagger.assisted.Assisted
import dagger.assisted.AssistedFactory
import dagger.assisted.AssistedInject
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.toImmutableList
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.update

/**
 * View model for the settings screen.
 */
@Suppress("TooManyFunctions")
@HiltViewModel(assistedFactory = SettingsViewModel.Factory::class)
class SettingsViewModel @AssistedInject constructor(
    @Assisted isPreAuth: Boolean,
    specialCircumstanceManager: SpecialCircumstanceManager,
    firstTimeActionManager: FirstTimeActionManager,
    private val authRepository: AuthRepository,
    private val premiumStateManager: PremiumStateManager,
    private val premiumTrialManager: PremiumTrialManager,
) : BaseViewModel<SettingsState, SettingsEvent, SettingsAction>(
    initialState = SettingsState(
        isPreAuth = isPreAuth,
        securityCount = firstTimeActionManager.allSecuritySettingsBadgeCountFlow.value,
        autoFillCount = firstTimeActionManager.allAutofillSettingsBadgeCountFlow.value,
        vaultCount = firstTimeActionManager.allVaultSettingsBadgeCountFlow.value,
        showPlanBadge = premiumStateManager.shouldShowPlanBadgeFlow.value,
        isPlanRowEligible = premiumStateManager.isPlanRowEligibleFlow.value,
        isSelfHosted = premiumStateManager.isSelfHostedFlow.value,
        isUpgradedToPremiumCardEligible = premiumStateManager
            .isUpgradedToPremiumCardEligibleFlow
            .value,
        premiumTrialDaysRemaining = premiumTrialManager
            .premiumTrialStateFlow
            .value
            .daysRemainingOrNull(),
        isPremiumTrialEnded = premiumTrialManager
            .premiumTrialRowStateFlow
            .value is PremiumTrialRowState.Ended,
        isInAppUpgradeAvailable = premiumStateManager.isInAppUpgradeAvailableFlow.value,
    ),
) {
    /**
     * Factory for creating a [SettingsViewModel] for the given `isPreAuth` value.
     */
    @AssistedFactory
    interface Factory {
        /**
         * Creates a [SettingsViewModel] for the given [isPreAuth].
         */
        fun create(isPreAuth: Boolean): SettingsViewModel
    }

    init {
        combine(
            firstTimeActionManager.allSecuritySettingsBadgeCountFlow,
            firstTimeActionManager.allAutofillSettingsBadgeCountFlow,
            firstTimeActionManager.allVaultSettingsBadgeCountFlow,
            premiumStateManager.shouldShowPlanBadgeFlow,
        ) { securityCount, autofillCount, vaultCount, showPlanBadge ->
            SettingsAction.Internal.SettingsNotificationCountUpdate(
                securityCount = securityCount,
                autoFillCount = autofillCount,
                vaultCount = vaultCount,
                showPlanBadge = showPlanBadge,
            )
        }
            .onEach(::sendAction)
            .launchIn(viewModelScope)

        premiumStateManager
            .isPlanRowEligibleFlow
            .map { SettingsAction.Internal.PlanRowEligibilityReceive(isEligible = it) }
            .onEach(::sendAction)
            .launchIn(viewModelScope)

        premiumStateManager
            .isUpgradedToPremiumCardEligibleFlow
            .map {
                SettingsAction.Internal.UpgradedToPremiumCardEligibilityReceive(isEligible = it)
            }
            .onEach(::sendAction)
            .launchIn(viewModelScope)

        premiumStateManager
            .isSelfHostedFlow
            .map { SettingsAction.Internal.SelfHostedStatusReceive(isSelfHosted = it) }
            .onEach(::sendAction)
            .launchIn(viewModelScope)

        combine(
            premiumTrialManager.premiumTrialStateFlow,
            premiumTrialManager.premiumTrialRowStateFlow,
            premiumStateManager.isInAppUpgradeAvailableFlow,
        ) { premiumTrialState, premiumTrialRowState, isInAppUpgradeAvailable ->
            SettingsAction.Internal.PremiumTrialUpdateReceive(
                daysRemaining = premiumTrialState.daysRemainingOrNull(),
                isTrialEnded = premiumTrialRowState is PremiumTrialRowState.Ended,
                isInAppUpgradeAvailable = isInAppUpgradeAvailable,
            )
        }
            .onEach(::sendAction)
            .launchIn(viewModelScope)

        when (specialCircumstanceManager.specialCircumstance) {
            SpecialCircumstance.AccountSecurityShortcut -> {
                sendEvent(SettingsEvent.NavigateAccountSecurityShortcut)
                specialCircumstanceManager.specialCircumstance = null
            }

            else -> Unit
        }
    }

    override fun handleAction(action: SettingsAction): Unit = when (action) {
        is SettingsAction.CloseClick -> handleCloseClick()
        is SettingsAction.SettingsClick -> handleSettingsClick(action)
        SettingsAction.UpgradedToPremiumCardClick -> handleUpgradedToPremiumCardClick()
        SettingsAction.UpgradedToPremiumCardDismiss -> handleUpgradedToPremiumCardDismiss()
        is SettingsAction.Internal.SettingsNotificationCountUpdate -> {
            handleSettingsNotificationCountUpdate(action)
        }

        is SettingsAction.Internal.PlanRowEligibilityReceive -> {
            handlePlanRowEligibilityReceive(action)
        }

        is SettingsAction.Internal.UpgradedToPremiumCardEligibilityReceive -> {
            handleUpgradedToPremiumCardEligibilityReceive(action)
        }

        is SettingsAction.Internal.SelfHostedStatusReceive -> {
            handleSelfHostedStatusReceive(action)
        }

        is SettingsAction.Internal.PremiumTrialUpdateReceive -> {
            handlePremiumTrialUpdateReceive(action)
        }
    }

    private fun handlePremiumTrialUpdateReceive(
        action: SettingsAction.Internal.PremiumTrialUpdateReceive,
    ) {
        mutableStateFlow.update {
            it.copy(
                premiumTrialDaysRemaining = action.daysRemaining,
                isPremiumTrialEnded = action.isTrialEnded,
                isInAppUpgradeAvailable = action.isInAppUpgradeAvailable,
            )
        }
    }

    private fun handleSelfHostedStatusReceive(
        action: SettingsAction.Internal.SelfHostedStatusReceive,
    ) {
        mutableStateFlow.update {
            it.copy(isSelfHosted = action.isSelfHosted)
        }
    }

    private fun handleUpgradedToPremiumCardClick() {
        premiumStateManager.dismissUpgradedToPremiumCard()
        sendEvent(SettingsEvent.NavigateToUrl(url = UPGRADED_TO_PREMIUM_LEARN_MORE_URL))
    }

    private fun handleUpgradedToPremiumCardDismiss() {
        premiumStateManager.dismissUpgradedToPremiumCard()
    }

    private fun handleUpgradedToPremiumCardEligibilityReceive(
        action: SettingsAction.Internal.UpgradedToPremiumCardEligibilityReceive,
    ) {
        mutableStateFlow.update {
            it.copy(isUpgradedToPremiumCardEligible = action.isEligible)
        }
    }

    private fun handleCloseClick() {
        sendEvent(SettingsEvent.NavigateBack)
    }

    private fun handleSettingsNotificationCountUpdate(
        action: SettingsAction.Internal.SettingsNotificationCountUpdate,
    ) {
        mutableStateFlow.update {
            it.copy(
                autoFillCount = action.autoFillCount,
                securityCount = action.securityCount,
                vaultCount = action.vaultCount,
                showPlanBadge = action.showPlanBadge,
            )
        }
    }

    private fun handlePlanRowEligibilityReceive(
        action: SettingsAction.Internal.PlanRowEligibilityReceive,
    ) {
        mutableStateFlow.update { it.copy(isPlanRowEligible = action.isEligible) }
    }

    private fun handlePlanClick() {
        // Users the Plan screen shows as Premium, including lapsed subscribers, always go there
        // to manage their subscription.
        val isPremium = authRepository
            .userStateFlow
            .value
            ?.activeAccount
            ?.hasPremiumBeyondTrial == true
        val showsPremiumView = isPremium ||
            premiumStateManager.subscriptionStatusStateFlow.value.isPremiumViewEligible()
        // The Plan screen shows the trial details even without the in-app upgrade.
        val isTrialShown =
            premiumTrialManager.premiumTrialStateFlow.value is PremiumTrialState.Active ||
                premiumTrialManager.premiumTrialRowStateFlow.value is PremiumTrialRowState.Ended
        if (showsPremiumView ||
            isTrialShown ||
            premiumStateManager.isInAppUpgradeAvailable()
        ) {
            sendEvent(SettingsEvent.NavigatePlan)
            return
        }
        // The Plan screen normally clears the badge, but it won't be shown in this case.
        premiumStateManager.dismissPlanBadge()
        sendEvent(
            SettingsEvent.NavigateToUrl(url = premiumStateManager.webVaultUpgradeToPremiumUrl),
        )
    }

    private fun handleSettingsClick(action: SettingsAction.SettingsClick) {
        when (action.settings) {
            Settings.ACCOUNT_SECURITY -> {
                sendEvent(SettingsEvent.NavigateAccountSecurity)
            }

            Settings.AUTO_FILL -> {
                sendEvent(SettingsEvent.NavigateAutoFill)
            }

            Settings.VAULT -> {
                sendEvent(SettingsEvent.NavigateVault)
            }

            Settings.APPEARANCE -> {
                sendEvent(SettingsEvent.NavigateAppearance)
            }

            Settings.PLAN -> handlePlanClick()

            Settings.OTHER -> {
                sendEvent(SettingsEvent.NavigateOther)
            }

            Settings.ABOUT -> {
                sendEvent(SettingsEvent.NavigateAbout)
            }
        }
    }
}

/**
 * Models the state of the settings screen.
 */
data class SettingsState(
    private val isPreAuth: Boolean,
    private val autoFillCount: Int,
    private val securityCount: Int,
    private val vaultCount: Int,
    private val showPlanBadge: Boolean,
    private val isPlanRowEligible: Boolean,
    private val isSelfHosted: Boolean = false,
    private val isUpgradedToPremiumCardEligible: Boolean = false,
    private val premiumTrialDaysRemaining: Int? = null,
    private val isPremiumTrialEnded: Boolean = false,
    private val isInAppUpgradeAvailable: Boolean = false,
) {
    val shouldShowCloseButton: Boolean = isPreAuth

    private val isPremiumTrialShown: Boolean =
        premiumTrialDaysRemaining != null || isPremiumTrialEnded

    /**
     * The label of the plan row. Outside the US, where the plan cannot be upgraded in the app,
     * the row is about the user's Premium trial while it is active or has just ended.
     */
    val planRowText: Text =
        if (isPremiumTrialShown && !isInAppUpgradeAvailable) {
            BitwardenString.premium_trial.asText()
        } else {
            Settings.PLAN.text
        }

    /**
     * The description of the plan row: the days left in the user's Premium trial while it is
     * active, that the trial ended while the vault says so too, or `null` otherwise.
     */
    val planRowDescription: Text? = premiumTrialDaysRemaining
        ?.let { days ->
            if (isInAppUpgradeAvailable) {
                BitwardenPlurals.premium_trial_dot_x_days_left.asPluralsText(quantity = days, days)
            } else {
                BitwardenPlurals.x_days_left.asPluralsText(quantity = days, days)
            }
        }
        ?: BitwardenString.trial_ended_dot_free_plan.asText().takeIf { isPremiumTrialEnded }

    /**
     * Whether the description of the plan row is shown in the accent color, as it is during an
     * active Premium trial.
     */
    val isPlanRowDescriptionAccented: Boolean = premiumTrialDaysRemaining != null

    /**
     * Whether the "Upgraded to Premium" action card should be shown. The card is only visible
     * post-authentication.
     */
    val shouldShowUpgradedToPremiumCard: Boolean = !isPreAuth && isUpgradedToPremiumCardEligible

    /**
     * Whether the plan row should be shown.
     * The row is visible when all are true:
     * * In a post-authentication state.
     * * The user is eligible per [PremiumStateManager.isPlanRowEligibleFlow].
     * * Not a Self-hosted users as they manage their subscription on the web vault.
     */
    private val shouldShowPlanRow: Boolean = !isPreAuth && isPlanRowEligible && !isSelfHosted

    val settingRows: ImmutableList<Settings> = Settings
        .entries
        .filter { setting ->
            when (setting) {
                Settings.ACCOUNT_SECURITY -> !isPreAuth
                Settings.AUTO_FILL -> !isPreAuth
                Settings.VAULT -> !isPreAuth
                Settings.APPEARANCE -> true
                Settings.PLAN -> shouldShowPlanRow
                Settings.OTHER -> true
                Settings.ABOUT -> true
            }
        }
        .toImmutableList()

    val notificationBadgeCountMap: Map<Settings, Int> = mapOf(
        Settings.ACCOUNT_SECURITY to securityCount,
        Settings.AUTO_FILL to autoFillCount,
        Settings.VAULT to vaultCount,
        Settings.PLAN to if (showPlanBadge) 1 else 0,
    )
}

/**
 * Models events for the settings screen.
 */
sealed class SettingsEvent {
    /**
     * Navigates back. This is only possible prior to login.
     */
    data object NavigateBack : SettingsEvent()

    /**
     * Navigate to the about screen.
     */
    data object NavigateAbout : SettingsEvent()

    /**
     * Navigate to the account security screen.
     */
    data object NavigateAccountSecurity : SettingsEvent()

    /**
     * Navigate to the account security screen via shortcut.
     */
    data object NavigateAccountSecurityShortcut : SettingsEvent(), DeferredBackgroundEvent

    /**
     * Navigate to the appearance screen.
     */
    data object NavigateAppearance : SettingsEvent()

    /**
     * Navigate to the auto-fill screen.
     */
    data object NavigateAutoFill : SettingsEvent()

    /**
     * Navigate to the other screen.
     */
    data object NavigateOther : SettingsEvent()

    /**
     * Navigate to the vault screen.
     */
    data object NavigateVault : SettingsEvent()

    /**
     * Navigate to the plan screen.
     */
    data object NavigatePlan : SettingsEvent()

    /**
     * Navigate the user to the given external [url].
     */
    data class NavigateToUrl(
        val url: String,
    ) : SettingsEvent()
}

/**
 * Models actions for the settings screen.
 */
sealed class SettingsAction {
    /**
     * The user has clicked the close button.
     */
    data object CloseClick : SettingsAction()

    /**
     * User clicked a settings row.
     */
    data class SettingsClick(
        val settings: Settings,
    ) : SettingsAction()

    /**
     * User clicked the "Learn more" CTA on the "Upgraded to Premium" action card.
     */
    data object UpgradedToPremiumCardClick : SettingsAction()

    /**
     * User clicked the dismiss icon on the "Upgraded to Premium" action card.
     */
    data object UpgradedToPremiumCardDismiss : SettingsAction()

    /**
     * Models internal actions for the settings screen.
     */
    sealed class Internal : SettingsAction() {
        /**
         * Update the notification count for the settings rows.
         */
        data class SettingsNotificationCountUpdate(
            val autoFillCount: Int,
            val securityCount: Int,
            val vaultCount: Int,
            val showPlanBadge: Boolean,
        ) : Internal()

        /**
         * Indicates that the Plan row eligibility has been updated.
         */
        data class PlanRowEligibilityReceive(
            val isEligible: Boolean,
        ) : Internal()

        /**
         * Indicates that the "Upgraded to Premium" action card eligibility has been updated.
         */
        data class UpgradedToPremiumCardEligibilityReceive(
            val isEligible: Boolean,
        ) : Internal()

        /**
         * Indicates that the effective self-hosted status for premium gating has been updated —
         * driven by environment changes or by the debug-only self-host-bypass flag.
         */
        data class SelfHostedStatusReceive(
            val isSelfHosted: Boolean,
        ) : Internal()

        /**
         * Indicates that the active user's Premium trial, or whether the in-app upgrade flow is
         * available, has been updated.
         *
         * @property daysRemaining The days left in an active Premium trial, or `null` when there
         * is no active trial.
         * @property isTrialEnded Whether the vault is telling the user that their trial ended.
         */
        data class PremiumTrialUpdateReceive(
            val daysRemaining: Int?,
            val isTrialEnded: Boolean,
            val isInAppUpgradeAvailable: Boolean,
        ) : Internal()
    }
}

/**
 * Returns the days left in the trial when it is active, or `null` otherwise.
 */
private fun PremiumTrialState.daysRemainingOrNull(): Int? =
    (this as? PremiumTrialState.Active)?.daysRemaining

/**
 * Enum representing the settings rows, such as "account security" or "vault".
 *
 * @property text The [Text] of the string that represents the label of each setting.
 * @property testTag The value that should be set for the test tag. This is used in Appium testing.
 */
enum class Settings(
    val text: Text,
    @field:DrawableRes val vectorIconRes: Int,
    val testTag: String,
) {
    ACCOUNT_SECURITY(
        text = BitwardenString.account_security.asText(),
        vectorIconRes = BitwardenDrawable.ic_locked,
        testTag = "AccountSecuritySettingsButton",
    ),
    AUTO_FILL(
        text = BitwardenString.autofill_noun.asText(),
        vectorIconRes = BitwardenDrawable.ic_check_mark,
        testTag = "AutofillSettingsButton",
    ),
    VAULT(
        text = BitwardenString.vault.asText(),
        vectorIconRes = BitwardenDrawable.ic_vault_thin,
        testTag = "VaultSettingsButton",
    ),
    APPEARANCE(
        text = BitwardenString.appearance.asText(),
        vectorIconRes = BitwardenDrawable.ic_paintbrush,
        testTag = "AppearanceSettingsButton",
    ),
    PLAN(
        text = BitwardenString.plan.asText(),
        vectorIconRes = BitwardenDrawable.ic_plan,
        testTag = "PlanSettingsButton",
    ),
    OTHER(
        text = BitwardenString.other.asText(),
        vectorIconRes = BitwardenDrawable.ic_filter,
        testTag = "OtherSettingsButton",
    ),
    ABOUT(
        text = BitwardenString.about.asText(),
        vectorIconRes = BitwardenDrawable.ic_info_circle,
        testTag = "AboutSettingsButton",
    ),
}
