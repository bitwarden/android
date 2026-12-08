package com.x8bit.bitwarden.data.platform.datasource.disk

import android.content.SharedPreferences
import androidx.core.content.edit
import com.bitwarden.core.data.repository.util.bufferedMutableSharedFlow
import com.bitwarden.core.data.util.decodeFromStringOrNull
import com.bitwarden.data.datasource.disk.BaseDiskSource
import com.bitwarden.data.datasource.disk.FlightRecorderDiskSource
import com.bitwarden.ui.platform.feature.settings.appearance.model.AppLanguage
import com.bitwarden.ui.platform.feature.settings.appearance.model.AppTheme
import com.x8bit.bitwarden.data.platform.manager.model.AppResumeScreenData
import com.x8bit.bitwarden.data.platform.repository.model.UriMatchType
import com.x8bit.bitwarden.data.platform.repository.model.VaultSection
import com.x8bit.bitwarden.data.platform.repository.model.VaultTimeoutAction
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.onSubscription
import kotlinx.serialization.json.Json
import java.time.Instant

private const val APP_LANGUAGE_KEY = "appLocale"
private const val APP_THEME_KEY = "theme"
private const val PULL_TO_REFRESH_KEY = "syncOnRefresh"
private const val INLINE_AUTOFILL_ENABLED_KEY = "inlineAutofillEnabled"
private const val FILL_ASSIST_ENABLED_KEY = "fillAssistEnabled"
private const val BLOCKED_AUTOFILL_URIS_KEY = "autofillBlacklistedUris"
private const val VAULT_LAST_SYNC_TIME = "vaultLastSyncTime"
private const val VAULT_TIMEOUT_ACTION_KEY = "vaultTimeoutAction"
private const val VAULT_TIME_IN_MINUTES_KEY = "vaultTimeout"
private const val DEFAULT_URI_MATCH_TYPE_KEY = "defaultUriMatch"
private const val DISABLE_AUTO_TOTP_COPY_KEY = "disableAutoTotpCopy"
private const val DISABLE_AUTOFILL_SAVE_PROMPT_KEY = "autofillDisableSavePrompt"
private const val DISABLE_ICON_LOADING_KEY = "disableFavicon"
private const val SCREEN_CAPTURE_ALLOW_KEY = "screenCaptureAllowed"
private const val SYSTEM_BIOMETRIC_INTEGRITY_SOURCE_KEY = "biometricIntegritySource"
private const val ACCOUNT_BIOMETRIC_INTEGRITY_VALID_KEY = "accountBiometricIntegrityValid"
private const val CRASH_LOGGING_ENABLED_KEY = "crashLoggingEnabled"
private const val CLEAR_CLIPBOARD_INTERVAL_KEY = "clearClipboard"
private const val INITIAL_AUTOFILL_DIALOG_SHOWN = "addSitePromptShown"
private const val HAS_SHOWN_ACCESSIBILITY_DISCLAIMER_KEY = "hasShownAccessibilityDisclaimer"
private const val HAS_USER_LOGGED_IN_OR_CREATED_AN_ACCOUNT_KEY = "hasUserLoggedInOrCreatedAccount"
private const val SHOW_AUTOFILL_SETTING_BADGE = "showAutofillSettingBadge"
private const val SHOW_BROWSER_AUTOFILL_SETTING_BADGE = "showBrowserAutofillSettingBadge"
private const val SHOW_UNLOCK_SETTING_BADGE = "showUnlockSettingBadge"
private const val SHOW_IMPORT_LOGINS_SETTING_BADGE = "showImportLoginsSettingBadge"
private const val IS_VAULT_REGISTERED_FOR_EXPORT = "isVaultRegisteredForExport"
private const val ADD_ACTION_COUNT = "addActionCount"
private const val COPY_ACTION_COUNT = "copyActionCount"
private const val CREATE_ACTION_COUNT = "createActionCount"
private const val SHOULD_SHOW_ADD_LOGIN_COACH_MARK = "shouldShowAddLoginCoachMark"
private const val SHOULD_SHOW_GENERATOR_COACH_MARK = "shouldShowGeneratorCoachMark"
private const val RESUME_SCREEN = "resumeScreen"
private const val IS_DYNAMIC_COLORS_ENABLED = "isDynamicColorsEnabled"
private const val BROWSER_AUTOFILL_DIALOG_RESHOW_TIME = "browserAutofillDialogReshowTime"
private const val AUTOFILL_BANNER_OPTED_OUT = "autofillBannerOptedOut"
private const val AUTOFILL_BANNER_RESHOW_TIME = "autofillBannerReshowTime"
private const val INTRODUCING_ARCHIVE_ACTION_CARD_DISMISSED =
    "introducingArchiveActionCardDismissed"
private const val PREMIUM_UPGRADE_BANNER_DISMISSED = "premiumUpgradeBannerDismissed"
private const val PREMIUM_TRIAL_WELCOME_SHOWN = "premiumTrialWelcomeShown"
private const val PREMIUM_TRIAL_CARD_DISMISSED = "premiumTrialCardDismissed"
private const val PREMIUM_TRIAL_ENDING_SOON_CARD_DISMISSED = "premiumTrialEndingSoonCardDismissed"
private const val PREMIUM_TRIAL_LAST_DAY_DIALOG_SHOWN = "premiumTrialLastDayDialogShown"
private const val PREMIUM_TRIAL_ENDED_CARD_DISMISSED = "premiumTrialEndedCardDismissed"
private const val COLLAPSED_VAULT_SECTIONS = "collapsedVaultSections"
private const val VAULT_POLICY_BANNER_DISMISSED_DATE = "vaultPolicyBannerDismissedDate"
private const val UPGRADED_TO_PREMIUM_CARD_CONSUMED = "upgradedToPremiumCardConsumed"
private const val UPGRADED_TO_PREMIUM_CARD_PENDING = "upgradedToPremiumCardPending"
private const val PREMIUM_UPGRADE_PENDING = "premiumUpgradePending"
private const val SHOULD_SHOW_PLAN_BADGE = "shouldShowPlanBadge"
private const val SHOULD_OFFER_BIOMETRICS_RESTORE = "shouldOfferBiometricsRestore"

/**
 * Primary implementation of [SettingsDiskSource].
 */
@Suppress("TooManyFunctions", "LargeClass")
class SettingsDiskSourceImpl(
    private val sharedPreferences: SharedPreferences,
    private val json: Json,
    flightRecorderDiskSource: FlightRecorderDiskSource,
) : BaseDiskSource(sharedPreferences = sharedPreferences),
    SettingsDiskSource,
    FlightRecorderDiskSource by flightRecorderDiskSource {
    private val mutableAppLanguageFlow = bufferedMutableSharedFlow<AppLanguage?>(replay = 1)
    private val mutableAppThemeFlow = bufferedMutableSharedFlow<AppTheme>(replay = 1)

    private val mutableLastSyncFlowMap = mutableMapOf<String, MutableSharedFlow<Instant?>>()

    private val mutableVaultTimeoutActionFlowMap =
        mutableMapOf<String, MutableSharedFlow<VaultTimeoutAction?>>()

    private val mutableVaultTimeoutInMinutesFlowMap =
        mutableMapOf<String, MutableSharedFlow<Int?>>()

    private val mutablePullToRefreshEnabledFlowMap =
        mutableMapOf<String, MutableSharedFlow<Boolean?>>()

    private val mutableFillAssistEnabledFlowMap =
        mutableMapOf<String, MutableSharedFlow<Boolean?>>()

    private val mutableShowBrowserAutofillSettingBadgeFlowMap =
        mutableMapOf<String, MutableSharedFlow<Boolean?>>()

    private val mutableShowAutoFillSettingBadgeFlowMap =
        mutableMapOf<String, MutableSharedFlow<Boolean?>>()

    private val mutableShowUnlockSettingBadgeFlowMap =
        mutableMapOf<String, MutableSharedFlow<Boolean?>>()

    private val mutableShowImportLoginsSettingBadgeFlowMap =
        mutableMapOf<String, MutableSharedFlow<Boolean?>>()

    private val mutableIntroducingArchiveActionCardDismissedFlowMap =
        mutableMapOf<String, MutableSharedFlow<Boolean?>>()

    private val mutablePremiumUpgradeBannerDismissedFlowMap =
        mutableMapOf<String, MutableSharedFlow<Boolean?>>()

    private val mutablePremiumTrialWelcomeShownFlowMap =
        mutableMapOf<String, MutableSharedFlow<Boolean?>>()

    private val mutablePremiumTrialCardDismissedFlowMap =
        mutableMapOf<String, MutableSharedFlow<Boolean?>>()

    private val mutablePremiumTrialEndingSoonCardDismissedFlowMap =
        mutableMapOf<String, MutableSharedFlow<Boolean?>>()

    private val mutablePremiumTrialLastDayDialogShownFlowMap =
        mutableMapOf<String, MutableSharedFlow<Boolean?>>()

    private val mutablePremiumTrialEndedCardDismissedFlowMap =
        mutableMapOf<String, MutableSharedFlow<Boolean?>>()

    private val mutableCollapsedVaultSectionsFlowMap =
        mutableMapOf<String, MutableSharedFlow<Set<VaultSection>?>>()

    private val mutableVaultPolicyBannerDismissedDateFlowMap =
        mutableMapOf<String, MutableSharedFlow<Instant?>>()

    private val mutableUpgradedToPremiumCardConsumedFlowMap =
        mutableMapOf<String, MutableSharedFlow<Boolean?>>()

    private val mutableUpgradedToPremiumCardPendingFlowMap =
        mutableMapOf<String, MutableSharedFlow<Boolean?>>()

    private val mutablePremiumUpgradePendingFlowMap =
        mutableMapOf<String, MutableSharedFlow<Boolean?>>()

    private val mutableShouldShowPlanBadgeFlowMap =
        mutableMapOf<String, MutableSharedFlow<Boolean?>>()

    private val mutableShouldOfferBiometricsRestoreFlowMap =
        mutableMapOf<String, MutableSharedFlow<Boolean?>>()

    private val mutableIsIconLoadingDisabledFlow = bufferedMutableSharedFlow<Boolean?>()

    private val mutableIsCrashLoggingEnabledFlow = bufferedMutableSharedFlow<Boolean?>()

    private val mutableHasUserLoggedInOrCreatedAccountFlow = bufferedMutableSharedFlow<Boolean?>()

    private val mutableIsAutofillBannerOptedOutFlow = bufferedMutableSharedFlow<Boolean?>()

    private val mutableAutofillBannerReshowTimeFlow = bufferedMutableSharedFlow<Instant?>()

    private val mutableHasSeenAddLoginCoachMarkFlow = bufferedMutableSharedFlow<Boolean?>()

    private val mutableHasSeenGeneratorCoachMarkFlow = bufferedMutableSharedFlow<Boolean?>()

    private val mutableScreenCaptureAllowedFlow = bufferedMutableSharedFlow<Boolean?>()

    private val mutableVaultRegisteredForExportFlow = bufferedMutableSharedFlow<Boolean?>()

    private val mutableIsDynamicColorsEnabledFlow = bufferedMutableSharedFlow<Boolean?>()

    private val mutableHasShownAccessibilityDisclaimerFlow = bufferedMutableSharedFlow<Boolean?>()

    init {
        migrateScreenCaptureSetting()
    }

    override var appLanguage: AppLanguage?
        get() = getString(key = APP_LANGUAGE_KEY)
            ?.let { storedValue ->
                AppLanguage.entries.firstOrNull { storedValue == it.localeName }
            }
        set(value) {
            putString(
                key = APP_LANGUAGE_KEY,
                value = value?.localeName,
            )
            mutableAppLanguageFlow.tryEmit(value)
        }

    override val appLanguageFlow: Flow<AppLanguage?>
        get() = mutableAppLanguageFlow.onSubscription { emit(appLanguage) }

    override var screenCaptureAllowed: Boolean?
        get() = getBoolean(key = SCREEN_CAPTURE_ALLOW_KEY)
        set(value) {
            putBoolean(key = SCREEN_CAPTURE_ALLOW_KEY, value = value)
            mutableScreenCaptureAllowedFlow.tryEmit(value)
        }

    override val screenCaptureAllowedFlow: Flow<Boolean?>
        get() = mutableScreenCaptureAllowedFlow.onSubscription { emit(screenCaptureAllowed) }

    override var initialAutofillDialogShown: Boolean?
        get() = getBoolean(key = INITIAL_AUTOFILL_DIALOG_SHOWN)
        set(value) {
            putBoolean(
                key = INITIAL_AUTOFILL_DIALOG_SHOWN,
                value = value,
            )
        }

    override var hasShownAccessibilityDisclaimer: Boolean?
        set(value) {
            putBoolean(HAS_SHOWN_ACCESSIBILITY_DISCLAIMER_KEY, value)
            mutableHasShownAccessibilityDisclaimerFlow.tryEmit(value)
        }
        get() = getBoolean(HAS_SHOWN_ACCESSIBILITY_DISCLAIMER_KEY)

    override val hasShownAccessibilityDisclaimerFlow: Flow<Boolean?>
        get() = mutableHasShownAccessibilityDisclaimerFlow
            .onSubscription { emit(hasShownAccessibilityDisclaimer) }

    override var systemBiometricIntegritySource: String?
        get() = getString(key = SYSTEM_BIOMETRIC_INTEGRITY_SOURCE_KEY)
        set(value) {
            putString(key = SYSTEM_BIOMETRIC_INTEGRITY_SOURCE_KEY, value = value)
        }

    override var appTheme: AppTheme
        get() = getString(key = APP_THEME_KEY)
            ?.let { storedValue ->
                AppTheme.entries.firstOrNull { storedValue == it.value }
            }
            ?: AppTheme.DEFAULT
        set(newValue) {
            putString(
                key = APP_THEME_KEY,
                value = newValue.value,
            )
            mutableAppThemeFlow.tryEmit(appTheme)
        }

    override val appThemeFlow: Flow<AppTheme>
        get() = mutableAppThemeFlow
            .onSubscription { emit(appTheme) }

    override var isDynamicColorsEnabled: Boolean?
        get() = getBoolean(key = IS_DYNAMIC_COLORS_ENABLED)
        set(value) {
            putBoolean(
                key = IS_DYNAMIC_COLORS_ENABLED,
                value = value,
            )
            mutableIsDynamicColorsEnabledFlow.tryEmit(value)
        }

    override val isDynamicColorsEnabledFlow: Flow<Boolean?>
        get() = mutableIsDynamicColorsEnabledFlow
            .onSubscription { emit(getBoolean(IS_DYNAMIC_COLORS_ENABLED)) }

    override var isIconLoadingDisabled: Boolean?
        get() = getBoolean(key = DISABLE_ICON_LOADING_KEY)
        set(value) {
            putBoolean(key = DISABLE_ICON_LOADING_KEY, value = value)
            mutableIsIconLoadingDisabledFlow.tryEmit(value)
        }

    override val isIconLoadingDisabledFlow: Flow<Boolean?>
        get() = mutableIsIconLoadingDisabledFlow
            .onSubscription { emit(getBoolean(DISABLE_ICON_LOADING_KEY)) }

    override var isCrashLoggingEnabled: Boolean?
        get() = getBoolean(key = CRASH_LOGGING_ENABLED_KEY)
        set(value) {
            putBoolean(key = CRASH_LOGGING_ENABLED_KEY, value = value)
            mutableIsCrashLoggingEnabledFlow.tryEmit(value)
        }

    override val isCrashLoggingEnabledFlow: Flow<Boolean?>
        get() = mutableIsCrashLoggingEnabledFlow
            .onSubscription { emit(getBoolean(CRASH_LOGGING_ENABLED_KEY)) }

    override var hasUserLoggedInOrCreatedAccount: Boolean?
        get() = getBoolean(key = HAS_USER_LOGGED_IN_OR_CREATED_AN_ACCOUNT_KEY)
        set(value) {
            putBoolean(key = HAS_USER_LOGGED_IN_OR_CREATED_AN_ACCOUNT_KEY, value = value)
            mutableHasUserLoggedInOrCreatedAccountFlow.tryEmit(value)
        }

    override val hasUserLoggedInOrCreatedAccountFlow: Flow<Boolean?>
        get() = mutableHasUserLoggedInOrCreatedAccountFlow
            .onSubscription { emit(getBoolean(HAS_USER_LOGGED_IN_OR_CREATED_AN_ACCOUNT_KEY)) }

    override var browserAutofillDialogReshowTime: Instant?
        get() = getLong(key = BROWSER_AUTOFILL_DIALOG_RESHOW_TIME)?.let { Instant.ofEpochMilli(it) }
        set(value) {
            putLong(key = BROWSER_AUTOFILL_DIALOG_RESHOW_TIME, value = value?.toEpochMilli())
        }

    override var isAutofillBannerOptedOut: Boolean?
        get() = getBoolean(key = AUTOFILL_BANNER_OPTED_OUT)
        set(value) {
            putBoolean(key = AUTOFILL_BANNER_OPTED_OUT, value = value)
            mutableIsAutofillBannerOptedOutFlow.tryEmit(value)
        }

    override val isAutofillBannerOptedOutFlow: Flow<Boolean?>
        get() = mutableIsAutofillBannerOptedOutFlow
            .onSubscription { emit(isAutofillBannerOptedOut) }

    override var autofillBannerReshowTime: Instant?
        get() = getLong(key = AUTOFILL_BANNER_RESHOW_TIME)?.let { Instant.ofEpochMilli(it) }
        set(value) {
            putLong(key = AUTOFILL_BANNER_RESHOW_TIME, value = value?.toEpochMilli())
            mutableAutofillBannerReshowTimeFlow.tryEmit(value)
        }

    override val autofillBannerReshowTimeFlow: Flow<Instant?>
        get() = mutableAutofillBannerReshowTimeFlow
            .onSubscription { emit(autofillBannerReshowTime) }

    override fun clearData(userId: String) {
        storeVaultTimeoutInMinutes(userId = userId, vaultTimeoutInMinutes = null)
        storeVaultTimeoutAction(userId = userId, vaultTimeoutAction = null)
        storeDefaultUriMatchType(userId = userId, uriMatchType = null)
        storeAutoCopyTotpDisabled(userId = userId, isAutomaticallyCopyTotpDisabled = null)
        storeAutofillSavePromptDisabled(userId = userId, isAutofillSavePromptDisabled = null)
        storePullToRefreshEnabled(userId = userId, isPullToRefreshEnabled = null)
        storeInlineAutofillEnabled(userId = userId, isInlineAutofillEnabled = null)
        storeFillAssistEnabled(userId = userId, isFillAssistEnabled = null)
        storeBlockedAutofillUris(userId = userId, blockedAutofillUris = null)
        storeLastSyncTime(userId = userId, lastSyncTime = null)
        storeClearClipboardFrequencySeconds(userId = userId, frequency = null)
        storeAppResumeScreen(userId = userId, screenData = null)
        storeVaultPolicyBannerDismissedDate(userId = userId, dismissalRevisionDate = null)
        storeCollapsedVaultSections(userId = userId, collapsedVaultSections = null)
        storeShouldShowPlanBadge(userId = userId, shouldShow = null)

        // The following are intentionally not cleared so they can be
        // restored after logging out and back in:
        // - screen capture allowed
        // - show autofill setting badge
        // - show unlock setting badge
        // - should show add login coach mark
        // - should show generator coach mark
        // - should show introducing archive action card dismissed
        // - Premium upgrade banner dismissed
        // - Premium trial welcome shown
        // - Premium trial action card dismissed
        // - Premium trial ending soon action card dismissed
        // - Premium trial last day dialog shown
        // - Premium trial ended action card dismissed
        // - Upgraded to Premium action card consumed
        // - Upgraded to Premium action card pending
        // - Premium upgrade pending
        // - Has shown accessibility disclaimer dialog
        // - Account Biometric Integrity
        // - Should offer biometrics restore
    }

    override fun getIntroducingArchiveActionCardDismissed(userId: String): Boolean? =
        getBoolean(
            key = INTRODUCING_ARCHIVE_ACTION_CARD_DISMISSED.appendIdentifier(identifier = userId),
        )

    override fun storeIntroducingArchiveActionCardDismissed(
        userId: String,
        isDismissed: Boolean?,
    ) {
        putBoolean(
            key = INTRODUCING_ARCHIVE_ACTION_CARD_DISMISSED.appendIdentifier(identifier = userId),
            value = isDismissed,
        )
        getMutableIntroducingArchiveActionCardDismissedFlow(userId = userId).tryEmit(isDismissed)
    }

    override fun getIntroducingArchiveActionCardDismissedFlow(userId: String): Flow<Boolean?> =
        getMutableIntroducingArchiveActionCardDismissedFlow(userId = userId)
            .onSubscription { emit(getIntroducingArchiveActionCardDismissed(userId = userId)) }

    override fun getCollapsedVaultSections(userId: String): Set<VaultSection>? =
        getString(key = COLLAPSED_VAULT_SECTIONS.appendIdentifier(identifier = userId))
            ?.let { json.decodeFromStringOrNull<Set<String>>(it) }
            ?.mapNotNull { storedValue ->
                // Unknown values are skipped so the remaining sections are preserved.
                VaultSection.entries.firstOrNull { it.value == storedValue }
            }
            ?.toSet()

    override fun storeCollapsedVaultSections(
        userId: String,
        collapsedVaultSections: Set<VaultSection>?,
    ) {
        putString(
            key = COLLAPSED_VAULT_SECTIONS.appendIdentifier(identifier = userId),
            value = collapsedVaultSections?.let { sections ->
                json.encodeToString(sections.map { it.value }.toSet())
            },
        )
        getMutableCollapsedVaultSectionsFlow(userId = userId).tryEmit(collapsedVaultSections)
    }

    override fun getCollapsedVaultSectionsFlow(userId: String): Flow<Set<VaultSection>?> =
        getMutableCollapsedVaultSectionsFlow(userId = userId)
            .onSubscription { emit(getCollapsedVaultSections(userId = userId)) }

    override fun getPremiumUpgradeBannerDismissed(userId: String): Boolean? =
        getBoolean(
            key = PREMIUM_UPGRADE_BANNER_DISMISSED.appendIdentifier(identifier = userId),
        )

    override fun storePremiumUpgradeBannerDismissed(
        userId: String,
        isDismissed: Boolean?,
    ) {
        putBoolean(
            key = PREMIUM_UPGRADE_BANNER_DISMISSED.appendIdentifier(identifier = userId),
            value = isDismissed,
        )
        getMutablePremiumUpgradeBannerDismissedFlow(userId = userId).tryEmit(isDismissed)
    }

    override fun getPremiumUpgradeBannerDismissedFlow(userId: String): Flow<Boolean?> =
        getMutablePremiumUpgradeBannerDismissedFlow(userId = userId)
            .onSubscription { emit(getPremiumUpgradeBannerDismissed(userId = userId)) }

    override fun getPremiumTrialWelcomeShown(userId: String): Boolean? =
        getBoolean(
            key = PREMIUM_TRIAL_WELCOME_SHOWN.appendIdentifier(identifier = userId),
        )

    override fun storePremiumTrialWelcomeShown(
        userId: String,
        isShown: Boolean?,
    ) {
        putBoolean(
            key = PREMIUM_TRIAL_WELCOME_SHOWN.appendIdentifier(identifier = userId),
            value = isShown,
        )
        getMutablePremiumTrialWelcomeShownFlow(userId = userId).tryEmit(isShown)
    }

    override fun getPremiumTrialWelcomeShownFlow(userId: String): Flow<Boolean?> =
        getMutablePremiumTrialWelcomeShownFlow(userId = userId)
            .onSubscription { emit(getPremiumTrialWelcomeShown(userId = userId)) }

    override fun getPremiumTrialCardDismissed(userId: String): Boolean? =
        getBoolean(
            key = PREMIUM_TRIAL_CARD_DISMISSED.appendIdentifier(identifier = userId),
        )

    override fun storePremiumTrialCardDismissed(
        userId: String,
        isDismissed: Boolean?,
    ) {
        putBoolean(
            key = PREMIUM_TRIAL_CARD_DISMISSED.appendIdentifier(identifier = userId),
            value = isDismissed,
        )
        getMutablePremiumTrialCardDismissedFlow(userId = userId).tryEmit(isDismissed)
    }

    override fun getPremiumTrialCardDismissedFlow(userId: String): Flow<Boolean?> =
        getMutablePremiumTrialCardDismissedFlow(userId = userId)
            .onSubscription { emit(getPremiumTrialCardDismissed(userId = userId)) }

    override fun getPremiumTrialEndingSoonCardDismissed(userId: String): Boolean? =
        getBoolean(
            key = PREMIUM_TRIAL_ENDING_SOON_CARD_DISMISSED.appendIdentifier(identifier = userId),
        )

    override fun storePremiumTrialEndingSoonCardDismissed(
        userId: String,
        isDismissed: Boolean?,
    ) {
        putBoolean(
            key = PREMIUM_TRIAL_ENDING_SOON_CARD_DISMISSED.appendIdentifier(identifier = userId),
            value = isDismissed,
        )
        getMutablePremiumTrialEndingSoonCardDismissedFlow(userId = userId).tryEmit(isDismissed)
    }

    override fun getPremiumTrialEndingSoonCardDismissedFlow(userId: String): Flow<Boolean?> =
        getMutablePremiumTrialEndingSoonCardDismissedFlow(userId = userId)
            .onSubscription { emit(getPremiumTrialEndingSoonCardDismissed(userId = userId)) }

    override fun getPremiumTrialLastDayDialogShown(userId: String): Boolean? =
        getBoolean(
            key = PREMIUM_TRIAL_LAST_DAY_DIALOG_SHOWN.appendIdentifier(identifier = userId),
        )

    override fun storePremiumTrialLastDayDialogShown(
        userId: String,
        isShown: Boolean?,
    ) {
        putBoolean(
            key = PREMIUM_TRIAL_LAST_DAY_DIALOG_SHOWN.appendIdentifier(identifier = userId),
            value = isShown,
        )
        getMutablePremiumTrialLastDayDialogShownFlow(userId = userId).tryEmit(isShown)
    }

    override fun getPremiumTrialLastDayDialogShownFlow(userId: String): Flow<Boolean?> =
        getMutablePremiumTrialLastDayDialogShownFlow(userId = userId)
            .onSubscription { emit(getPremiumTrialLastDayDialogShown(userId = userId)) }

    override fun getPremiumTrialEndedCardDismissed(userId: String): Boolean? =
        getBoolean(
            key = PREMIUM_TRIAL_ENDED_CARD_DISMISSED.appendIdentifier(identifier = userId),
        )

    override fun storePremiumTrialEndedCardDismissed(
        userId: String,
        isDismissed: Boolean?,
    ) {
        putBoolean(
            key = PREMIUM_TRIAL_ENDED_CARD_DISMISSED.appendIdentifier(identifier = userId),
            value = isDismissed,
        )
        getMutablePremiumTrialEndedCardDismissedFlow(userId = userId).tryEmit(isDismissed)
    }

    override fun getPremiumTrialEndedCardDismissedFlow(userId: String): Flow<Boolean?> =
        getMutablePremiumTrialEndedCardDismissedFlow(userId = userId)
            .onSubscription { emit(getPremiumTrialEndedCardDismissed(userId = userId)) }

    override fun getVaultPolicyBannerDismissedDate(
        userId: String,
    ): Instant? =
        getLong(key = VAULT_POLICY_BANNER_DISMISSED_DATE.appendIdentifier(identifier = userId))
            ?.let { Instant.ofEpochMilli(it) }

    override fun storeVaultPolicyBannerDismissedDate(
        userId: String,
        dismissalRevisionDate: Instant?,
    ) {
        putLong(
            key = VAULT_POLICY_BANNER_DISMISSED_DATE.appendIdentifier(identifier = userId),
            value = dismissalRevisionDate?.toEpochMilli(),
        )
        getMutableVaultPolicyBannerDismissedDateFlow(userId = userId).tryEmit(dismissalRevisionDate)
    }

    override fun getVaultPolicyBannerDismissedDateFlow(
        userId: String,
    ): Flow<Instant?> = getMutableVaultPolicyBannerDismissedDateFlow(userId = userId)
        .onSubscription { emit(getVaultPolicyBannerDismissedDate(userId = userId)) }

    override fun getUpgradedToPremiumCardConsumed(userId: String): Boolean? =
        getBoolean(
            key = UPGRADED_TO_PREMIUM_CARD_CONSUMED.appendIdentifier(identifier = userId),
        )

    override fun storeUpgradedToPremiumCardConsumed(
        userId: String,
        isConsumed: Boolean?,
    ) {
        putBoolean(
            key = UPGRADED_TO_PREMIUM_CARD_CONSUMED.appendIdentifier(identifier = userId),
            value = isConsumed,
        )
        getMutableUpgradedToPremiumCardConsumedFlow(userId = userId).tryEmit(isConsumed)
    }

    override fun getUpgradedToPremiumCardConsumedFlow(userId: String): Flow<Boolean?> =
        getMutableUpgradedToPremiumCardConsumedFlow(userId = userId)
            .onSubscription { emit(getUpgradedToPremiumCardConsumed(userId = userId)) }

    override fun getUpgradedToPremiumCardPending(userId: String): Boolean? =
        getBoolean(
            key = UPGRADED_TO_PREMIUM_CARD_PENDING.appendIdentifier(identifier = userId),
        )

    override fun storeUpgradedToPremiumCardPending(
        userId: String,
        isPending: Boolean?,
    ) {
        putBoolean(
            key = UPGRADED_TO_PREMIUM_CARD_PENDING.appendIdentifier(identifier = userId),
            value = isPending,
        )
        getMutableUpgradedToPremiumCardPendingFlow(userId = userId).tryEmit(isPending)
    }

    override fun getUpgradedToPremiumCardPendingFlow(userId: String): Flow<Boolean?> =
        getMutableUpgradedToPremiumCardPendingFlow(userId = userId)
            .onSubscription { emit(getUpgradedToPremiumCardPending(userId = userId)) }

    override fun getPremiumUpgradePending(userId: String): Boolean? =
        getBoolean(
            key = PREMIUM_UPGRADE_PENDING.appendIdentifier(identifier = userId),
        )

    override fun storePremiumUpgradePending(
        userId: String,
        isPending: Boolean?,
    ) {
        putBoolean(
            key = PREMIUM_UPGRADE_PENDING.appendIdentifier(identifier = userId),
            value = isPending,
        )
        getMutablePremiumUpgradePendingFlow(userId = userId).tryEmit(isPending)
    }

    override fun getPremiumUpgradePendingFlow(userId: String): Flow<Boolean?> =
        getMutablePremiumUpgradePendingFlow(userId = userId)
            .onSubscription { emit(getPremiumUpgradePending(userId = userId)) }

    override fun getShouldShowPlanBadge(
        userId: String,
    ): Boolean? = getBoolean(key = SHOULD_SHOW_PLAN_BADGE.appendIdentifier(identifier = userId))

    override fun storeShouldShowPlanBadge(
        userId: String,
        shouldShow: Boolean?,
    ) {
        putBoolean(
            key = SHOULD_SHOW_PLAN_BADGE.appendIdentifier(identifier = userId),
            value = shouldShow,
        )
        getMutableShouldShowPlanBadgeFlow(userId = userId).tryEmit(shouldShow)
    }

    override fun getShouldShowPlanBadgeFlow(userId: String): Flow<Boolean?> =
        getMutableShouldShowPlanBadgeFlow(userId = userId)
            .onSubscription { emit(getShouldShowPlanBadge(userId = userId)) }

    override fun getShouldOfferBiometricsRestore(
        userId: String,
    ): Boolean? = getBoolean(
        key = SHOULD_OFFER_BIOMETRICS_RESTORE.appendIdentifier(identifier = userId),
    )

    override fun storeShouldOfferBiometricsRestore(userId: String, shouldOffer: Boolean?) {
        putBoolean(
            key = SHOULD_OFFER_BIOMETRICS_RESTORE.appendIdentifier(identifier = userId),
            value = shouldOffer,
        )
        getMutableShouldOfferBiometricsRestoreFlow(userId = userId).tryEmit(shouldOffer)
    }

    override fun getShouldOfferBiometricsRestoreFlow(userId: String): Flow<Boolean?> =
        getMutableShouldOfferBiometricsRestoreFlow(userId = userId)
            .onSubscription { emit(getShouldOfferBiometricsRestore(userId = userId)) }

    override fun getAccountBiometricIntegrityValidity(
        userId: String,
        systemBioIntegrityState: String,
    ): Boolean? =
        getBoolean(
            key = ACCOUNT_BIOMETRIC_INTEGRITY_VALID_KEY
                .appendIdentifier(userId)
                .appendIdentifier(systemBioIntegrityState),
        )

    override fun storeAccountBiometricIntegrityValidity(
        userId: String,
        systemBioIntegrityState: String,
        value: Boolean?,
    ) {
        putBoolean(
            key = ACCOUNT_BIOMETRIC_INTEGRITY_VALID_KEY
                .appendIdentifier(userId)
                .appendIdentifier(systemBioIntegrityState),
            value = value,
        )
    }

    override fun getAutoCopyTotpDisabled(userId: String): Boolean? =
        getBoolean(key = DISABLE_AUTO_TOTP_COPY_KEY.appendIdentifier(userId))

    override fun storeAutoCopyTotpDisabled(
        userId: String,
        isAutomaticallyCopyTotpDisabled: Boolean?,
    ) {
        putBoolean(
            key = DISABLE_AUTO_TOTP_COPY_KEY.appendIdentifier(userId),
            value = isAutomaticallyCopyTotpDisabled,
        )
    }

    override fun getLastSyncTime(userId: String): Instant? =
        getLong(key = VAULT_LAST_SYNC_TIME.appendIdentifier(userId))
            ?.let { Instant.ofEpochMilli(it) }

    override fun storeLastSyncTime(userId: String, lastSyncTime: Instant?) {
        putLong(
            key = VAULT_LAST_SYNC_TIME.appendIdentifier(userId),
            value = lastSyncTime?.toEpochMilli(),
        )
        getMutableLastSyncFlow(userId = userId).tryEmit(lastSyncTime)
    }

    override fun getLastSyncTimeFlow(userId: String): Flow<Instant?> =
        getMutableLastSyncFlow(userId = userId)
            .onSubscription { emit(getLastSyncTime(userId = userId)) }

    override fun getVaultTimeoutInMinutes(userId: String): Int? =
        getInt(key = VAULT_TIME_IN_MINUTES_KEY.appendIdentifier(userId))

    override fun getVaultTimeoutInMinutesFlow(userId: String): Flow<Int?> =
        getMutableVaultTimeoutInMinutesFlow(userId = userId)
            .onSubscription { emit(getVaultTimeoutInMinutes(userId = userId)) }

    override fun storeVaultTimeoutInMinutes(
        userId: String,
        vaultTimeoutInMinutes: Int?,
    ) {
        putInt(
            key = VAULT_TIME_IN_MINUTES_KEY.appendIdentifier(userId),
            value = vaultTimeoutInMinutes,
        )
        getMutableVaultTimeoutInMinutesFlow(userId = userId).tryEmit(vaultTimeoutInMinutes)
    }

    override fun getClearClipboardFrequencySeconds(userId: String): Int? =
        getInt(key = CLEAR_CLIPBOARD_INTERVAL_KEY.appendIdentifier(userId))

    override fun storeClearClipboardFrequencySeconds(userId: String, frequency: Int?) {
        putInt(
            key = CLEAR_CLIPBOARD_INTERVAL_KEY.appendIdentifier(userId),
            value = frequency,
        )
    }

    override fun getVaultTimeoutAction(userId: String): VaultTimeoutAction? =
        getString(key = VAULT_TIMEOUT_ACTION_KEY.appendIdentifier(userId))?.let { storedValue ->
            VaultTimeoutAction.entries.firstOrNull { storedValue == it.value }
        }

    override fun getVaultTimeoutActionFlow(userId: String): Flow<VaultTimeoutAction?> =
        getMutableVaultTimeoutActionFlow(userId = userId)
            .onSubscription { emit(getVaultTimeoutAction(userId = userId)) }

    override fun storeVaultTimeoutAction(
        userId: String,
        vaultTimeoutAction: VaultTimeoutAction?,
    ) {
        putString(
            key = VAULT_TIMEOUT_ACTION_KEY.appendIdentifier(userId),
            value = vaultTimeoutAction?.value,
        )
        getMutableVaultTimeoutActionFlow(userId = userId).tryEmit(vaultTimeoutAction)
    }

    override fun getDefaultUriMatchType(userId: String): UriMatchType? =
        getInt(key = DEFAULT_URI_MATCH_TYPE_KEY.appendIdentifier(userId))?.let { storedValue ->
            UriMatchType.entries.find { it.value == storedValue }
        }

    override fun storeDefaultUriMatchType(
        userId: String,
        uriMatchType: UriMatchType?,
    ) {
        putInt(
            key = DEFAULT_URI_MATCH_TYPE_KEY.appendIdentifier(userId),
            value = uriMatchType?.value,
        )
    }

    override fun getAutofillSavePromptDisabled(userId: String): Boolean? =
        getBoolean(key = DISABLE_AUTOFILL_SAVE_PROMPT_KEY.appendIdentifier(userId))

    override fun storeAutofillSavePromptDisabled(
        userId: String,
        isAutofillSavePromptDisabled: Boolean?,
    ) {
        putBoolean(
            key = DISABLE_AUTOFILL_SAVE_PROMPT_KEY.appendIdentifier(userId),
            value = isAutofillSavePromptDisabled,
        )
    }

    override fun getPullToRefreshEnabled(userId: String): Boolean? =
        getBoolean(key = PULL_TO_REFRESH_KEY.appendIdentifier(userId))

    override fun getPullToRefreshEnabledFlow(userId: String): Flow<Boolean?> =
        getMutablePullToRefreshEnabledFlowMap(userId = userId)
            .onSubscription { emit(getPullToRefreshEnabled(userId = userId)) }

    override fun storePullToRefreshEnabled(userId: String, isPullToRefreshEnabled: Boolean?) {
        putBoolean(
            key = PULL_TO_REFRESH_KEY.appendIdentifier(userId),
            value = isPullToRefreshEnabled,
        )
        getMutablePullToRefreshEnabledFlowMap(userId = userId).tryEmit(isPullToRefreshEnabled)
    }

    override fun getInlineAutofillEnabled(userId: String): Boolean? =
        getBoolean(key = INLINE_AUTOFILL_ENABLED_KEY.appendIdentifier(userId))

    override fun storeInlineAutofillEnabled(
        userId: String,
        isInlineAutofillEnabled: Boolean?,
    ) {
        putBoolean(
            key = INLINE_AUTOFILL_ENABLED_KEY.appendIdentifier(userId),
            value = isInlineAutofillEnabled,
        )
    }

    override fun getFillAssistEnabled(userId: String): Boolean? =
        getBoolean(key = FILL_ASSIST_ENABLED_KEY.appendIdentifier(userId))

    override fun getFillAssistEnabledFlow(userId: String): Flow<Boolean?> =
        getMutableFillAssistEnabledFlow(userId = userId)
            .onSubscription { emit(getFillAssistEnabled(userId = userId)) }

    override fun storeFillAssistEnabled(userId: String, isFillAssistEnabled: Boolean?) {
        putBoolean(
            key = FILL_ASSIST_ENABLED_KEY.appendIdentifier(userId),
            value = isFillAssistEnabled,
        )
        getMutableFillAssistEnabledFlow(userId = userId).tryEmit(isFillAssistEnabled)
    }

    override fun getBlockedAutofillUris(userId: String): List<String>? =
        getString(key = BLOCKED_AUTOFILL_URIS_KEY.appendIdentifier(userId))?.let {
            json.decodeFromStringOrNull(it)
        }

    override fun storeBlockedAutofillUris(
        userId: String,
        blockedAutofillUris: List<String>?,
    ) {
        putString(
            key = BLOCKED_AUTOFILL_URIS_KEY.appendIdentifier(userId),
            value = blockedAutofillUris?.let { json.encodeToString(it) },
        )
    }

    override fun storeUseHasLoggedInPreviously(userId: String) {
        putBoolean(
            key = HAS_USER_LOGGED_IN_OR_CREATED_AN_ACCOUNT_KEY.appendIdentifier(userId),
            value = true,
        )
    }

    override fun getUserHasSignedInPreviously(userId: String): Boolean =
        getBoolean(
            key = HAS_USER_LOGGED_IN_OR_CREATED_AN_ACCOUNT_KEY.appendIdentifier(userId),
        ) == true

    override fun getShowBrowserAutofillSettingBadge(userId: String): Boolean? =
        getBoolean(key = SHOW_BROWSER_AUTOFILL_SETTING_BADGE.appendIdentifier(userId))

    override fun storeShowBrowserAutofillSettingBadge(userId: String, showBadge: Boolean?) {
        putBoolean(
            key = SHOW_BROWSER_AUTOFILL_SETTING_BADGE.appendIdentifier(userId),
            value = showBadge,
        )
        getMutableShowBrowserAutofillSettingBadgeFlow(userId).tryEmit(showBadge)
    }

    override fun getShowBrowserAutofillSettingBadgeFlow(userId: String): Flow<Boolean?> =
        getMutableShowBrowserAutofillSettingBadgeFlow(userId = userId)
            .onSubscription { emit(getShowBrowserAutofillSettingBadge(userId)) }

    override fun getShowAutoFillSettingBadge(userId: String): Boolean? =
        getBoolean(
            key = SHOW_AUTOFILL_SETTING_BADGE.appendIdentifier(userId),
        )

    override fun storeShowAutoFillSettingBadge(userId: String, showBadge: Boolean?) {
        putBoolean(
            key = SHOW_AUTOFILL_SETTING_BADGE.appendIdentifier(userId),
            value = showBadge,
        )
        getMutableShowAutoFillSettingBadgeFlow(userId).tryEmit(showBadge)
    }

    override fun getShowAutoFillSettingBadgeFlow(userId: String): Flow<Boolean?> =
        getMutableShowAutoFillSettingBadgeFlow(userId)
            .onSubscription { emit(getShowAutoFillSettingBadge(userId)) }

    override fun getShowUnlockSettingBadge(userId: String): Boolean? =
        getBoolean(
            key = SHOW_UNLOCK_SETTING_BADGE.appendIdentifier(userId),
        )

    override fun storeShowUnlockSettingBadge(userId: String, showBadge: Boolean?) {
        putBoolean(
            key = SHOW_UNLOCK_SETTING_BADGE.appendIdentifier(userId),
            value = showBadge,
        )
        getMutableShowUnlockSettingBadgeFlow(userId).tryEmit(showBadge)
    }

    override fun getShowUnlockSettingBadgeFlow(userId: String): Flow<Boolean?> =
        getMutableShowUnlockSettingBadgeFlow(userId = userId)
            .onSubscription { emit(getShowUnlockSettingBadge(userId)) }

    override fun getShowImportLoginsSettingBadge(userId: String): Boolean? {
        return getBoolean(
            key = SHOW_IMPORT_LOGINS_SETTING_BADGE.appendIdentifier(userId),
        )
    }

    override fun storeShowImportLoginsSettingBadge(userId: String, showBadge: Boolean?) {
        putBoolean(
            key = SHOW_IMPORT_LOGINS_SETTING_BADGE.appendIdentifier(userId),
            showBadge,
        )
        getMutableShowImportLoginsSettingBadgeFlow(userId).tryEmit(showBadge)
    }

    override fun getShowImportLoginsSettingBadgeFlow(userId: String): Flow<Boolean?> =
        getMutableShowImportLoginsSettingBadgeFlow(userId)
            .onSubscription { emit(getShowImportLoginsSettingBadge(userId)) }

    override fun getAppRegisteredForExport(): Boolean? =
        getBoolean(IS_VAULT_REGISTERED_FOR_EXPORT)

    override fun storeAppRegisteredForExport(isRegistered: Boolean?) {
        putBoolean(IS_VAULT_REGISTERED_FOR_EXPORT, isRegistered)
        mutableVaultRegisteredForExportFlow.tryEmit(isRegistered)
    }

    override fun getAppRegisteredForExportFlow(userId: String): Flow<Boolean?> =
        mutableVaultRegisteredForExportFlow
            .onSubscription { emit(getAppRegisteredForExport()) }

    override fun getAddCipherActionCount(): Int? = getInt(
        key = ADD_ACTION_COUNT,
    )

    override fun storeAddCipherActionCount(count: Int?) {
        putInt(
            key = ADD_ACTION_COUNT,
            value = count,
        )
    }

    override fun getGeneratedResultActionCount(): Int? = getInt(
        key = COPY_ACTION_COUNT,
    )

    override fun storeGeneratedResultActionCount(count: Int?) {
        putInt(
            key = COPY_ACTION_COUNT,
            value = count,
        )
    }

    override fun getCreateSendActionCount(): Int? = getInt(
        key = CREATE_ACTION_COUNT,
    )

    override fun storeCreateSendActionCount(count: Int?) {
        putInt(
            key = CREATE_ACTION_COUNT,
            value = count,
        )
    }

    override fun getShouldShowAddLoginCoachMark(): Boolean? =
        getBoolean(key = SHOULD_SHOW_ADD_LOGIN_COACH_MARK)

    override fun storeShouldShowAddLoginCoachMark(shouldShow: Boolean?) {
        putBoolean(
            key = SHOULD_SHOW_ADD_LOGIN_COACH_MARK,
            value = shouldShow,
        )
        mutableHasSeenAddLoginCoachMarkFlow.tryEmit(shouldShow)
    }

    override fun getShouldShowAddLoginCoachMarkFlow(): Flow<Boolean?> =
        mutableHasSeenAddLoginCoachMarkFlow.onSubscription {
            emit(getBoolean(key = SHOULD_SHOW_ADD_LOGIN_COACH_MARK))
        }

    override fun getShouldShowGeneratorCoachMark(): Boolean? =
        getBoolean(key = SHOULD_SHOW_GENERATOR_COACH_MARK)

    override fun storeShouldShowGeneratorCoachMark(shouldShow: Boolean?) {
        putBoolean(
            key = SHOULD_SHOW_GENERATOR_COACH_MARK,
            value = shouldShow,
        )
        mutableHasSeenGeneratorCoachMarkFlow.tryEmit(shouldShow)
    }

    override fun getShouldShowGeneratorCoachMarkFlow(): Flow<Boolean?> =
        mutableHasSeenGeneratorCoachMarkFlow.onSubscription {
            emit(getShouldShowGeneratorCoachMark())
        }

    override fun storeAppResumeScreen(userId: String, screenData: AppResumeScreenData?) {
        putString(
            key = RESUME_SCREEN.appendIdentifier(userId),
            value = screenData?.let { json.encodeToString(it) },
        )
    }

    override fun getAppResumeScreen(userId: String): AppResumeScreenData? =
        getString(RESUME_SCREEN.appendIdentifier(userId))?.let { json.decodeFromStringOrNull(it) }

    private fun getMutableIntroducingArchiveActionCardDismissedFlow(
        userId: String,
    ): MutableSharedFlow<Boolean?> =
        mutableIntroducingArchiveActionCardDismissedFlowMap.getOrPut(userId) {
            bufferedMutableSharedFlow(replay = 1)
        }

    private fun getMutableCollapsedVaultSectionsFlow(
        userId: String,
    ): MutableSharedFlow<Set<VaultSection>?> =
        mutableCollapsedVaultSectionsFlowMap.getOrPut(userId) {
            bufferedMutableSharedFlow(replay = 1)
        }

    private fun getMutablePremiumUpgradeBannerDismissedFlow(
        userId: String,
    ): MutableSharedFlow<Boolean?> =
        mutablePremiumUpgradeBannerDismissedFlowMap.getOrPut(userId) {
            bufferedMutableSharedFlow(replay = 1)
        }

    private fun getMutablePremiumTrialWelcomeShownFlow(
        userId: String,
    ): MutableSharedFlow<Boolean?> =
        mutablePremiumTrialWelcomeShownFlowMap.getOrPut(userId) {
            bufferedMutableSharedFlow(replay = 1)
        }

    private fun getMutablePremiumTrialCardDismissedFlow(
        userId: String,
    ): MutableSharedFlow<Boolean?> =
        mutablePremiumTrialCardDismissedFlowMap.getOrPut(userId) {
            bufferedMutableSharedFlow(replay = 1)
        }

    private fun getMutablePremiumTrialEndingSoonCardDismissedFlow(
        userId: String,
    ): MutableSharedFlow<Boolean?> =
        mutablePremiumTrialEndingSoonCardDismissedFlowMap.getOrPut(userId) {
            bufferedMutableSharedFlow(replay = 1)
        }

    private fun getMutablePremiumTrialLastDayDialogShownFlow(
        userId: String,
    ): MutableSharedFlow<Boolean?> =
        mutablePremiumTrialLastDayDialogShownFlowMap.getOrPut(userId) {
            bufferedMutableSharedFlow(replay = 1)
        }

    private fun getMutablePremiumTrialEndedCardDismissedFlow(
        userId: String,
    ): MutableSharedFlow<Boolean?> =
        mutablePremiumTrialEndedCardDismissedFlowMap.getOrPut(userId) {
            bufferedMutableSharedFlow(replay = 1)
        }

    private fun getMutableVaultPolicyBannerDismissedDateFlow(
        userId: String,
    ): MutableSharedFlow<Instant?> =
        mutableVaultPolicyBannerDismissedDateFlowMap.getOrPut(userId) {
            bufferedMutableSharedFlow(replay = 1)
        }

    private fun getMutableUpgradedToPremiumCardConsumedFlow(
        userId: String,
    ): MutableSharedFlow<Boolean?> =
        mutableUpgradedToPremiumCardConsumedFlowMap.getOrPut(userId) {
            bufferedMutableSharedFlow(replay = 1)
        }

    private fun getMutableUpgradedToPremiumCardPendingFlow(
        userId: String,
    ): MutableSharedFlow<Boolean?> =
        mutableUpgradedToPremiumCardPendingFlowMap.getOrPut(userId) {
            bufferedMutableSharedFlow(replay = 1)
        }

    private fun getMutablePremiumUpgradePendingFlow(
        userId: String,
    ): MutableSharedFlow<Boolean?> =
        mutablePremiumUpgradePendingFlowMap.getOrPut(userId) {
            bufferedMutableSharedFlow(replay = 1)
        }

    private fun getMutableShouldShowPlanBadgeFlow(
        userId: String,
    ): MutableSharedFlow<Boolean?> =
        mutableShouldShowPlanBadgeFlowMap.getOrPut(userId) {
            bufferedMutableSharedFlow(replay = 1)
        }

    private fun getMutableShouldOfferBiometricsRestoreFlow(
        userId: String,
    ): MutableSharedFlow<Boolean?> =
        mutableShouldOfferBiometricsRestoreFlowMap.getOrPut(userId) {
            bufferedMutableSharedFlow(replay = 1)
        }

    private fun getMutableLastSyncFlow(
        userId: String,
    ): MutableSharedFlow<Instant?> =
        mutableLastSyncFlowMap.getOrPut(userId) {
            bufferedMutableSharedFlow(replay = 1)
        }

    private fun getMutableVaultTimeoutActionFlow(
        userId: String,
    ): MutableSharedFlow<VaultTimeoutAction?> =
        mutableVaultTimeoutActionFlowMap.getOrPut(userId) {
            bufferedMutableSharedFlow(replay = 1)
        }

    private fun getMutableVaultTimeoutInMinutesFlow(
        userId: String,
    ): MutableSharedFlow<Int?> =
        mutableVaultTimeoutInMinutesFlowMap.getOrPut(userId) {
            bufferedMutableSharedFlow(replay = 1)
        }

    private fun getMutablePullToRefreshEnabledFlowMap(
        userId: String,
    ): MutableSharedFlow<Boolean?> =
        mutablePullToRefreshEnabledFlowMap.getOrPut(userId) {
            bufferedMutableSharedFlow(replay = 1)
        }

    private fun getMutableFillAssistEnabledFlow(
        userId: String,
    ): MutableSharedFlow<Boolean?> =
        mutableFillAssistEnabledFlowMap.getOrPut(userId) {
            bufferedMutableSharedFlow(replay = 1)
        }

    private fun getMutableShowBrowserAutofillSettingBadgeFlow(
        userId: String,
    ): MutableSharedFlow<Boolean?> =
        mutableShowBrowserAutofillSettingBadgeFlowMap.getOrPut(userId) {
            bufferedMutableSharedFlow(replay = 1)
        }

    private fun getMutableShowAutoFillSettingBadgeFlow(
        userId: String,
    ): MutableSharedFlow<Boolean?> = mutableShowAutoFillSettingBadgeFlowMap.getOrPut(userId) {
        bufferedMutableSharedFlow(replay = 1)
    }

    private fun getMutableShowUnlockSettingBadgeFlow(userId: String): MutableSharedFlow<Boolean?> =
        mutableShowUnlockSettingBadgeFlowMap.getOrPut(userId) {
            bufferedMutableSharedFlow(replay = 1)
        }

    private fun getMutableShowImportLoginsSettingBadgeFlow(
        userId: String,
    ): MutableSharedFlow<Boolean?> =
        mutableShowImportLoginsSettingBadgeFlowMap.getOrPut(userId) {
            bufferedMutableSharedFlow(replay = 1)
        }

    /**
     * Migrates the user-scoped screen capture state to an app-wide state.
     *
     * In the case that multiple users have different values stored for this feature, we will
     * default to _not_ allowing screen capture.
     */
    private fun migrateScreenCaptureSetting() {
        val screenCaptureSettings = sharedPreferences.all.filter {
            // The underscore is important to not grab the new app-scoped key
            it.key.contains(other = "${SCREEN_CAPTURE_ALLOW_KEY}_")
        }
        if (screenCaptureSettings.isEmpty()) return
        screenCaptureAllowed = screenCaptureSettings.all { it.value == true }
        screenCaptureSettings.forEach { sharedPreferences.edit(commit = true) { remove(it.key) } }
    }
}
