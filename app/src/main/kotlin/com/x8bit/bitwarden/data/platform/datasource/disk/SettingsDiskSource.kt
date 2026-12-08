package com.x8bit.bitwarden.data.platform.datasource.disk

import com.bitwarden.data.datasource.disk.FlightRecorderDiskSource
import com.bitwarden.ui.platform.feature.settings.appearance.model.AppLanguage
import com.bitwarden.ui.platform.feature.settings.appearance.model.AppTheme
import com.x8bit.bitwarden.data.platform.manager.model.AppResumeScreenData
import com.x8bit.bitwarden.data.platform.repository.model.UriMatchType
import com.x8bit.bitwarden.data.platform.repository.model.VaultSection
import com.x8bit.bitwarden.data.platform.repository.model.VaultTimeoutAction
import kotlinx.coroutines.flow.Flow
import java.time.Instant

/**
 * Primary access point for general settings-related disk information.
 */
@Suppress("TooManyFunctions")
interface SettingsDiskSource : FlightRecorderDiskSource {

    /**
     * The currently persisted app language (or `null` if not set).
     */
    var appLanguage: AppLanguage?

    /**
     * Emits updates that track [AppLanguage].
     */
    val appLanguageFlow: Flow<AppLanguage?>

    /**
     * The currently persisted setting for whether screen capture is allowed.
     */
    var screenCaptureAllowed: Boolean?

    /**
     * Emits updates that track [screenCaptureAllowed].
     */
    val screenCaptureAllowedFlow: Flow<Boolean?>

    /**
     * Has the initial autofill dialog been shown to the user.
     */
    var initialAutofillDialogShown: Boolean?

    /**
     * Indicates if the accessibility disclaimer has been displayed to the user.
     */
    var hasShownAccessibilityDisclaimer: Boolean?

    /**
     * Emits up-to-date values indicating if the accessibility disclaimer has been displayed to
     * the user.
     */
    val hasShownAccessibilityDisclaimerFlow: Flow<Boolean?>

    /**
     * The currently persisted app theme (or `null` if not set).
     */
    var appTheme: AppTheme

    /**
     * Emits updates that track [appTheme].
     */
    val appThemeFlow: Flow<AppTheme>

    /**
     * The currently persisted dynamic colors setting (or `null` if not set).
     */
    var isDynamicColorsEnabled: Boolean?

    /**
     * Emits updates that track [isDynamicColorsEnabled].
     */
    val isDynamicColorsEnabledFlow: Flow<Boolean?>

    /**
     * The currently persisted biometric integrity source for the system.
     */
    var systemBiometricIntegritySource: String?

    /**
     * The currently persisted setting for getting login item icons (or `null` if not set).
     */
    var isIconLoadingDisabled: Boolean?

    /**
     * Emits updates that track [isIconLoadingDisabled].
     */
    val isIconLoadingDisabledFlow: Flow<Boolean?>

    /**
     * The current setting for if crash logging is enabled.
     */
    var isCrashLoggingEnabled: Boolean?

    /**
     * The current setting for if crash logging is enabled.
     */
    val isCrashLoggingEnabledFlow: Flow<Boolean?>

    /**
     * The current status if a user has logged in or created an account.
     */
    var hasUserLoggedInOrCreatedAccount: Boolean?

    /**
     * Emits updates that track [hasUserLoggedInOrCreatedAccount].
     */
    val hasUserLoggedInOrCreatedAccountFlow: Flow<Boolean?>

    /**
     * The time at which the browser autofill dialog is allowed to be shown to the user again.
     */
    var browserAutofillDialogReshowTime: Instant?

    /**
     * Whether the user has opted out of the autofill banner on the vault ("Don't remind me
     * again"). This applies to every account on the device.
     */
    var isAutofillBannerOptedOut: Boolean?

    /**
     * Emits updates that track [isAutofillBannerOptedOut].
     */
    val isAutofillBannerOptedOutFlow: Flow<Boolean?>

    /**
     * The time at which the autofill banner on the vault is allowed to be shown again after
     * being dismissed. This applies to every account on the device.
     */
    var autofillBannerReshowTime: Instant?

    /**
     * Emits updates that track [autofillBannerReshowTime].
     */
    val autofillBannerReshowTimeFlow: Flow<Instant?>

    /**
     * Clears all the settings data for the given user.
     */
    fun clearData(userId: String)

    /**
     * Retrieves the stored value of whether the introducing archive action card has been dismissed.
     */
    fun getIntroducingArchiveActionCardDismissed(userId: String): Boolean?

    /**
     * Stores whether the introducing archive action card has been dismissed.
     */
    fun storeIntroducingArchiveActionCardDismissed(
        userId: String,
        isDismissed: Boolean?,
    )

    /**
     * Emits updates that track [getIntroducingArchiveActionCardDismissed] for the given [userId].
     */
    fun getIntroducingArchiveActionCardDismissedFlow(userId: String): Flow<Boolean?>

    /**
     * Retrieves the stored set of collapsed vault sections for the given [userId].
     *
     * Returns `null` if no value has been stored, which is equivalent to every section being
     * expanded. Stored values that do not match a known [VaultSection] are skipped.
     */
    fun getCollapsedVaultSections(userId: String): Set<VaultSection>?

    /**
     * Stores the given set of [collapsedVaultSections] for the given [userId].
     */
    fun storeCollapsedVaultSections(
        userId: String,
        collapsedVaultSections: Set<VaultSection>?,
    )

    /**
     * Emits updates that track [getCollapsedVaultSections] for the given [userId].
     */
    fun getCollapsedVaultSectionsFlow(userId: String): Flow<Set<VaultSection>?>

    /**
     * Retrieves the stored value of whether the Premium upgrade banner has been dismissed.
     */
    fun getPremiumUpgradeBannerDismissed(userId: String): Boolean?

    /**
     * Stores whether the Premium upgrade banner has been dismissed.
     */
    fun storePremiumUpgradeBannerDismissed(
        userId: String,
        isDismissed: Boolean?,
    )

    /**
     * Emits updates that track [getPremiumUpgradeBannerDismissed] for the given [userId].
     */
    fun getPremiumUpgradeBannerDismissedFlow(userId: String): Flow<Boolean?>

    /**
     * Retrieves the stored value of whether the reverse Premium trial welcome has been shown.
     */
    fun getPremiumTrialWelcomeShown(userId: String): Boolean?

    /**
     * Stores whether the reverse Premium trial welcome has been shown.
     */
    fun storePremiumTrialWelcomeShown(
        userId: String,
        isShown: Boolean?,
    )

    /**
     * Emits updates that track [getPremiumTrialWelcomeShown] for the given [userId].
     */
    fun getPremiumTrialWelcomeShownFlow(userId: String): Flow<Boolean?>

    /**
     * Retrieves the stored value of whether the reverse Premium trial action card has been
     * dismissed.
     */
    fun getPremiumTrialCardDismissed(userId: String): Boolean?

    /**
     * Stores whether the reverse Premium trial action card has been dismissed.
     */
    fun storePremiumTrialCardDismissed(
        userId: String,
        isDismissed: Boolean?,
    )

    /**
     * Emits updates that track [getPremiumTrialCardDismissed] for the given [userId].
     */
    fun getPremiumTrialCardDismissedFlow(userId: String): Flow<Boolean?>

    /**
     * Retrieves the stored value of whether the action card reminding the user that their
     * reverse Premium trial ends soon has been dismissed.
     */
    fun getPremiumTrialEndingSoonCardDismissed(userId: String): Boolean?

    /**
     * Stores whether the action card reminding the user that their reverse Premium trial ends
     * soon has been dismissed.
     */
    fun storePremiumTrialEndingSoonCardDismissed(
        userId: String,
        isDismissed: Boolean?,
    )

    /**
     * Emits updates that track [getPremiumTrialEndingSoonCardDismissed] for the given [userId].
     */
    fun getPremiumTrialEndingSoonCardDismissedFlow(userId: String): Flow<Boolean?>

    /**
     * Retrieves the stored value of whether the dialog shown on the last day of the reverse
     * Premium trial has been shown.
     */
    fun getPremiumTrialLastDayDialogShown(userId: String): Boolean?

    /**
     * Stores whether the dialog shown on the last day of the reverse Premium trial has been
     * shown.
     */
    fun storePremiumTrialLastDayDialogShown(
        userId: String,
        isShown: Boolean?,
    )

    /**
     * Emits updates that track [getPremiumTrialLastDayDialogShown] for the given [userId].
     */
    fun getPremiumTrialLastDayDialogShownFlow(userId: String): Flow<Boolean?>

    /**
     * Retrieves the stored value of whether the action card telling the user that their reverse
     * Premium trial has ended has been dismissed.
     */
    fun getPremiumTrialEndedCardDismissed(userId: String): Boolean?

    /**
     * Stores whether the action card telling the user that their reverse Premium trial has ended
     * has been dismissed.
     */
    fun storePremiumTrialEndedCardDismissed(
        userId: String,
        isDismissed: Boolean?,
    )

    /**
     * Emits updates that track [getPremiumTrialEndedCardDismissed] for the given [userId].
     */
    fun getPremiumTrialEndedCardDismissedFlow(userId: String): Flow<Boolean?>

    /**
     * Retrieves the stored value of whether the vault policy banner has been dismissed.
     */
    fun getVaultPolicyBannerDismissedDate(userId: String): Instant?

    /**
     * Stores whether the vault policy banner has been dismissed.
     */
    fun storeVaultPolicyBannerDismissedDate(
        userId: String,
        dismissalRevisionDate: Instant?,
    )

    /**
     * Emits updates that track [getVaultPolicyBannerDismissedDate] for the given [userId].
     */
    fun getVaultPolicyBannerDismissedDateFlow(userId: String): Flow<Instant?>

    /**
     * Retrieves the stored value of whether the "Upgraded to Premium" action card has been
     * consumed (either dismissed via the close icon or actioned via the Learn more CTA).
     */
    fun getUpgradedToPremiumCardConsumed(userId: String): Boolean?

    /**
     * Stores whether the "Upgraded to Premium" action card has been consumed for the given
     * [userId].
     */
    fun storeUpgradedToPremiumCardConsumed(
        userId: String,
        isConsumed: Boolean?,
    )

    /**
     * Emits updates that track [getUpgradedToPremiumCardConsumed] for the given [userId].
     */
    fun getUpgradedToPremiumCardConsumedFlow(userId: String): Flow<Boolean?>

    /**
     * Retrieves the stored value of whether a Free → Premium upgrade has been observed for the
     * given [userId] but the resulting "Upgraded to Premium" action card has not yet been
     * consumed.
     */
    fun getUpgradedToPremiumCardPending(userId: String): Boolean?

    /**
     * Stores whether a Free → Premium upgrade has been observed for the given [userId] and is
     * awaiting consumption of the resulting "Upgraded to Premium" action card.
     */
    fun storeUpgradedToPremiumCardPending(
        userId: String,
        isPending: Boolean?,
    )

    /**
     * Emits updates that track [getUpgradedToPremiumCardPending] for the given [userId].
     */
    fun getUpgradedToPremiumCardPendingFlow(userId: String): Flow<Boolean?>

    /**
     * Retrieves the stored value of whether a Premium upgrade is awaiting server confirmation
     * for the given [userId].
     */
    fun getPremiumUpgradePending(userId: String): Boolean?

    /**
     * Stores whether a Premium upgrade is awaiting server confirmation for the given [userId].
     */
    fun storePremiumUpgradePending(
        userId: String,
        isPending: Boolean?,
    )

    /**
     * Emits updates that track [getPremiumUpgradePending] for the given [userId].
     */
    fun getPremiumUpgradePendingFlow(userId: String): Flow<Boolean?>

    /**
     * Retrieves the stored value of whether the plan badge should be shown for the given
     * [userId].
     */
    fun getShouldShowPlanBadge(userId: String): Boolean?

    /**
     * Stores whether the plan badge should be shown for the given [userId].
     */
    fun storeShouldShowPlanBadge(userId: String, shouldShow: Boolean?)

    /**
     * Emits updates that track [getShouldShowPlanBadge] for the given [userId].
     */
    fun getShouldShowPlanBadgeFlow(userId: String): Flow<Boolean?>

    /**
     * Retrieves whether the given [userId] should be asked to turn biometric unlock back on the
     * next time they unlock their vault.
     */
    fun getShouldOfferBiometricsRestore(userId: String): Boolean?

    /**
     * Stores whether the given [userId] should be asked to turn biometric unlock back on the next
     * time they unlock their vault.
     */
    fun storeShouldOfferBiometricsRestore(userId: String, shouldOffer: Boolean?)

    /**
     * Emits updates that track [getShouldOfferBiometricsRestore] for the given [userId].
     */
    fun getShouldOfferBiometricsRestoreFlow(userId: String): Flow<Boolean?>

    /**
     * Retrieves the biometric integrity validity for the given [userId] and
     * [systemBioIntegrityState].
     */
    fun getAccountBiometricIntegrityValidity(
        userId: String,
        systemBioIntegrityState: String,
    ): Boolean?

    /**
     * Stores the biometric integrity validity for the given [userId] and [systemBioIntegrityState].
     */
    fun storeAccountBiometricIntegrityValidity(
        userId: String,
        systemBioIntegrityState: String,
        value: Boolean?,
    )

    /**
     * Retrieves the preference indicating whether the TOTP code should be automatically copied to
     * the clipboard for autofill suggestions associated with the specified [userId].
     */
    fun getAutoCopyTotpDisabled(userId: String): Boolean?

    /**
     * Stores the given [isAutomaticallyCopyTotpDisabled] for the given [userId].
     */
    fun storeAutoCopyTotpDisabled(
        userId: String,
        isAutomaticallyCopyTotpDisabled: Boolean?,
    )

    /**
     * Gets the last time the app synced the vault data for a given [userId] (or `null` if the
     * vault has never been synced).
     */
    fun getLastSyncTime(userId: String): Instant?

    /**
     * Emits updates that track [getLastSyncTime] for the given [userId]. This will replay the
     * last known value, if any.
     */
    fun getLastSyncTimeFlow(userId: String): Flow<Instant?>

    /**
     * Stores the given [lastSyncTime] for the given [userId].
     */
    fun storeLastSyncTime(userId: String, lastSyncTime: Instant?)

    /**
     * Gets the current vault timeout (in minutes) for the given [userId] (or `null` if the vault
     * should never time out).
     */
    fun getVaultTimeoutInMinutes(userId: String): Int?

    /**
     * Emits updates that track [getVaultTimeoutInMinutes] for the given [userId]. This will replay
     * the last known value, if any.
     */
    fun getVaultTimeoutInMinutesFlow(userId: String): Flow<Int?>

    /**
     * Stores the given [vaultTimeoutInMinutes] for the given [userId].
     */
    fun storeVaultTimeoutInMinutes(userId: String, vaultTimeoutInMinutes: Int?)

    /**
     * Gets the current [VaultTimeoutAction] for the given [userId].
     */
    fun getVaultTimeoutAction(userId: String): VaultTimeoutAction?

    /**
     * Emits updates that track [getVaultTimeoutAction] for the given [userId]. This will replay
     * the last known value, if any.
     */
    fun getVaultTimeoutActionFlow(userId: String): Flow<VaultTimeoutAction?>

    /**
     * Stores the given [vaultTimeoutAction] for the given [userId].
     */
    fun storeVaultTimeoutAction(
        userId: String,
        vaultTimeoutAction: VaultTimeoutAction?,
    )

    /**
     * Gets the clipboard clearing frequency in seconds for the given [userId].
     */
    fun getClearClipboardFrequencySeconds(userId: String): Int?

    /**
     * Stores the clipboard clearing frequency in seconds for the given [userId].
     */
    fun storeClearClipboardFrequencySeconds(userId: String, frequency: Int?)

    /**
     * Gets the default [UriMatchType] for the given [userId].
     */
    fun getDefaultUriMatchType(userId: String): UriMatchType?

    /**
     * Stores the given default [uriMatchType] for the given [userId].
     */
    fun storeDefaultUriMatchType(userId: String, uriMatchType: UriMatchType?)

    /**
     * Gets the value for whether the autofill save prompt should be disabled for the
     * given [userId].
     */
    fun getAutofillSavePromptDisabled(userId: String): Boolean?

    /**
     * Stores the given [isAutofillSavePromptDisabled] for the given [userId].
     */
    fun storeAutofillSavePromptDisabled(
        userId: String,
        isAutofillSavePromptDisabled: Boolean?,
    )

    /**
     * Gets the current state of the pull to refresh feature for the given [userId].
     */
    fun getPullToRefreshEnabled(userId: String): Boolean?

    /**
     * Emits updates that track [getPullToRefreshEnabled] for the given [userId]. This will replay
     * the last known value, if any.
     */
    fun getPullToRefreshEnabledFlow(userId: String): Flow<Boolean?>

    /**
     * Stores the given [isPullToRefreshEnabled] for the given [userId].
     */
    fun storePullToRefreshEnabled(userId: String, isPullToRefreshEnabled: Boolean?)

    /**
     * Gets the value determining if inline autofill is enabled for the given [userId].
     */
    fun getInlineAutofillEnabled(userId: String): Boolean?

    /**
     * Stores the given [isInlineAutofillEnabled] value for the given [userId].
     */
    fun storeInlineAutofillEnabled(userId: String, isInlineAutofillEnabled: Boolean?)

    /**
     * Gets the value determining if fill assist is enabled for the given [userId].
     */
    fun getFillAssistEnabled(userId: String): Boolean?

    /**
     * Emits updates that track [getFillAssistEnabled] for the given [userId]. This will replay
     * the last known value, if any.
     */
    fun getFillAssistEnabledFlow(userId: String): Flow<Boolean?>

    /**
     * Stores the given [isFillAssistEnabled] value for the given [userId].
     */
    fun storeFillAssistEnabled(userId: String, isFillAssistEnabled: Boolean?)

    /**
     * Gets a list of blocked autofill URI's for the given [userId].
     */
    fun getBlockedAutofillUris(userId: String): List<String>?

    /**
     * Stores the list of [blockedAutofillUris] for the given [userId].
     */
    fun storeBlockedAutofillUris(
        userId: String,
        blockedAutofillUris: List<String>?,
    )

    /**
     * Records a user sign in for the given [userId]. This data is expected to remain on
     * disk until storage is cleared or the app is uninstalled.
     */
    fun storeUseHasLoggedInPreviously(userId: String)

    /**
     * Checks if a user has signed in previously for the given [userId].
     *
     * @see [storeUseHasLoggedInPreviously]
     */
    fun getUserHasSignedInPreviously(userId: String): Boolean

    /**
     * Gets whether the given [userId] has signaled they want to enable autofill in
     * onboarding.
     */
    fun getShowBrowserAutofillSettingBadge(userId: String): Boolean?

    /**
     * Stores the given value for whether the given [userId] has signaled they want to
     * enable the browser autofill integration in onboarding.
     */
    fun storeShowBrowserAutofillSettingBadge(userId: String, showBadge: Boolean?)

    /**
     * Emits updates that track [getShowAutoFillSettingBadge] for the given [userId].
     */
    fun getShowBrowserAutofillSettingBadgeFlow(userId: String): Flow<Boolean?>

    /**
     * Gets whether the given [userId] has signaled they want to enable autofill in
     * onboarding.
     */
    fun getShowAutoFillSettingBadge(userId: String): Boolean?

    /**
     * Stores the given value for whether the given [userId] has signaled they want to
     * enable autofill in onboarding.
     */
    fun storeShowAutoFillSettingBadge(userId: String, showBadge: Boolean?)

    /**
     * Emits updates that track [getShowAutoFillSettingBadge] for the given [userId].
     */
    fun getShowAutoFillSettingBadgeFlow(userId: String): Flow<Boolean?>

    /**
     * Gets whether the given [userId] has signaled they want to enable unlock options
     * later, during onboarding.
     */
    fun getShowUnlockSettingBadge(userId: String): Boolean?

    /**
     * Stores the given value for whether the given [userId] has signaled they want to
     * set up unlock options later, during onboarding.
     */
    fun storeShowUnlockSettingBadge(userId: String, showBadge: Boolean?)

    /**
     * Emits updates that track [getShowUnlockSettingBadge] for the given [userId].
     */
    fun getShowUnlockSettingBadgeFlow(userId: String): Flow<Boolean?>

    /**
     * Gets whether the given [userId] has signaled they want to import logins later.
     */
    fun getShowImportLoginsSettingBadge(userId: String): Boolean?

    /**
     * Stores the given value for whether the given [userId] has signaled they want to
     * set import logins later, during first time usage.
     */
    fun storeShowImportLoginsSettingBadge(userId: String, showBadge: Boolean?)

    /**
     * Emits updates that track [getShowImportLoginsSettingBadge] for the given [userId].
     */
    fun getShowImportLoginsSettingBadgeFlow(userId: String): Flow<Boolean?>

    /**
     * Gets whether the application has registered for export via the credential exchange
     * protocol.
     */
    fun getAppRegisteredForExport(): Boolean?

    /**
     * Stores the given value for whether the application has registered for export via
     * the credential exchange protocol.
     */
    fun storeAppRegisteredForExport(isRegistered: Boolean?)

    /**
     * Emits updates that track [getAppRegisteredForExport].
     */
    fun getAppRegisteredForExportFlow(userId: String): Flow<Boolean?>

    /**
     * Gets the number of qualifying add cipher actions for the device.
     */
    fun getAddCipherActionCount(): Int?

    /**
     * Stores the given [count] completed "add" cipher actions taken place on the device.
     */
    fun storeAddCipherActionCount(count: Int?)

    /**
     * Gets the number of qualifying generated result actions for the device.
     */
    fun getGeneratedResultActionCount(): Int?

    /**
     * Stores the given [count] completed generated password or username result actions taken
     * for the device.
     */
    fun storeGeneratedResultActionCount(count: Int?)

    /**
     * Gets the number of qualifying create send actions for the device.
     */
    fun getCreateSendActionCount(): Int?

    /**
     * Stores the given [count] completed create send actions for the device.
     */
    fun storeCreateSendActionCount(count: Int?)

    /**
     * Gets the Boolean value of if the Add Login CoachMark tour has been interacted with.
     */
    fun getShouldShowAddLoginCoachMark(): Boolean?

    /**
     * Stores a value for if the Add Login CoachMark tour has been interacted with
     */
    fun storeShouldShowAddLoginCoachMark(shouldShow: Boolean?)

    /**
     * Returns an [Flow] to observe updates to the "ShouldShowAddLoginCoachMark" value.
     */
    fun getShouldShowAddLoginCoachMarkFlow(): Flow<Boolean?>

    /**
     * Gets the Boolean value of if the Generator CoachMark tour has been interacted with.
     */
    fun getShouldShowGeneratorCoachMark(): Boolean?

    /**
     * Stores a value for if the Generator CoachMark tour has been interacted with
     */
    fun storeShouldShowGeneratorCoachMark(shouldShow: Boolean?)

    /**
     * Returns an [Flow] to observe updates to the "ShouldShowGeneratorCoachMark" value.
     */
    fun getShouldShowGeneratorCoachMarkFlow(): Flow<Boolean?>

    /**
     * Stores the given [screenData] as the screen to resume to identified by [userId].
     */
    fun storeAppResumeScreen(userId: String, screenData: AppResumeScreenData?)

    /**
     * Gets the screen data to resume to for the device identified by [userId] or null if no screen
     */
    fun getAppResumeScreen(userId: String): AppResumeScreenData?
}
