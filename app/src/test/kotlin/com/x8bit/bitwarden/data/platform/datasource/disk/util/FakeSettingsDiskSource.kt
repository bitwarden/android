package com.x8bit.bitwarden.data.platform.datasource.disk.util

import com.bitwarden.core.data.repository.util.bufferedMutableSharedFlow
import com.bitwarden.core.data.util.decodeFromStringOrNull
import com.bitwarden.data.datasource.disk.FlightRecorderDiskSource
import com.bitwarden.data.datasource.disk.util.FakeFlightRecorderDiskSource
import com.bitwarden.ui.platform.feature.settings.appearance.model.AppLanguage
import com.bitwarden.ui.platform.feature.settings.appearance.model.AppTheme
import com.x8bit.bitwarden.data.platform.datasource.disk.SettingsDiskSource
import com.x8bit.bitwarden.data.platform.manager.model.AppResumeScreenData
import com.x8bit.bitwarden.data.platform.repository.model.UriMatchType
import com.x8bit.bitwarden.data.platform.repository.model.VaultSection
import com.x8bit.bitwarden.data.platform.repository.model.VaultTimeoutAction
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.onSubscription
import kotlinx.serialization.json.Json
import org.junit.jupiter.api.Assertions.assertEquals
import java.time.Instant

/**
 * Fake, memory-based implementation of [SettingsDiskSource].
 */
@Suppress("LargeClass")
class FakeSettingsDiskSource(
    flightRecorderDiskSource: FakeFlightRecorderDiskSource = FakeFlightRecorderDiskSource(),
) : SettingsDiskSource,
    FlightRecorderDiskSource by flightRecorderDiskSource {

    private val mutableAppLanguageFlow = bufferedMutableSharedFlow<AppLanguage?>(replay = 1)

    private val mutableAppThemeFlow = bufferedMutableSharedFlow<AppTheme>(replay = 1)

    private val mutableScreenCaptureAllowedFlow = bufferedMutableSharedFlow<Boolean?>(replay = 1)

    private val mutableLastSyncCallFlowMap = mutableMapOf<String, MutableSharedFlow<Instant?>>()

    private val mutableVaultTimeoutActionsFlowMap =
        mutableMapOf<String, MutableSharedFlow<VaultTimeoutAction?>>()

    private val mutableVaultTimeoutInMinutesFlowMap =
        mutableMapOf<String, MutableSharedFlow<Int?>>()

    private val mutablePullToRefreshEnabledFlowMap =
        mutableMapOf<String, MutableSharedFlow<Boolean?>>()

    private val mutableFillAssistEnabledFlowMap =
        mutableMapOf<String, MutableSharedFlow<Boolean?>>()

    private val mutableIsIconLoadingDisabled =
        bufferedMutableSharedFlow<Boolean?>()

    private val mutableIsCrashLoggingEnabled =
        bufferedMutableSharedFlow<Boolean?>()

    private val mutableHasUserLoggedInOrCreatedAccount =
        bufferedMutableSharedFlow<Boolean?>()

    private val mutableIsAutofillBannerOptedOut = bufferedMutableSharedFlow<Boolean?>()

    private val mutableAutofillBannerReshowTime = bufferedMutableSharedFlow<Instant?>()

    private val mutableShouldShowAddLoginCoachMarkFlow = bufferedMutableSharedFlow<Boolean?>()

    private val mutableShouldShowGeneratorCoachMarkFlow =
        bufferedMutableSharedFlow<Boolean?>()

    private var storedAppLanguage: AppLanguage? = null
    private var storedAppTheme: AppTheme = AppTheme.DEFAULT
    private val storedLastSyncTime = mutableMapOf<String, Instant?>()
    private val storedVaultTimeoutActions = mutableMapOf<String, VaultTimeoutAction?>()
    private val storedVaultTimeoutInMinutes = mutableMapOf<String, Int?>()
    private val storedUriMatchTypes = mutableMapOf<String, UriMatchType?>()
    private val storedClearClipboardFrequency = mutableMapOf<String, Int?>()
    private val storedDisableAutoTotpCopy = mutableMapOf<String, Boolean?>()
    private val storedDisableAutofillSavePrompt = mutableMapOf<String, Boolean?>()
    private val storedPullToRefreshEnabled = mutableMapOf<String, Boolean?>()
    private var storedIntroducingArchiveActionCardDismissed = mutableMapOf<String, Boolean?>()
    private var storedCollapsedVaultSections = mutableMapOf<String, Set<VaultSection>?>()
    private var storedPremiumUpgradeBannerDismissed = mutableMapOf<String, Boolean?>()
    private var storedPremiumTrialWelcomeShown = mutableMapOf<String, Boolean?>()
    private var storedPremiumTrialCardDismissed = mutableMapOf<String, Boolean?>()
    private val storedPremiumTrialEndingSoonCardDismissed = mutableMapOf<String, Boolean?>()
    private val storedPremiumTrialLastDayDialogShown = mutableMapOf<String, Boolean?>()
    private val storedPremiumTrialEndedCardDismissed = mutableMapOf<String, Boolean?>()
    private val storedVaultPolicyBannerDismissedDate = mutableMapOf<String, Instant?>()
    private val storedUpgradedToPremiumCardConsumed = mutableMapOf<String, Boolean?>()
    private val storedUpgradedToPremiumCardPending = mutableMapOf<String, Boolean?>()
    private val storedPremiumUpgradePending = mutableMapOf<String, Boolean?>()
    private val storedShouldShowPlanBadge = mutableMapOf<String, Boolean?>()
    private val storedShouldOfferBiometricsRestore = mutableMapOf<String, Boolean?>()
    private val storedInlineAutofillEnabled = mutableMapOf<String, Boolean?>()
    private val storedFillAssistEnabled = mutableMapOf<String, Boolean?>()
    private val storedBlockedAutofillUris = mutableMapOf<String, List<String>?>()
    private var storedIsIconLoadingDisabled: Boolean? = null
    private var storedIsCrashLoggingEnabled: Boolean? = null
    private var storedHasUserLoggedInOrCreatedAccount: Boolean? = null
    private var storedInitialAutofillDialogShown: Boolean? = null
    private var storedScreenCaptureAllowed: Boolean? = null
    private var storedSystemBiometricIntegritySource: String? = null
    private val storedAccountBiometricIntegrityValidity = mutableMapOf<String, Boolean?>()
    private val storedAppResumeScreenData = mutableMapOf<String, String?>()
    private val userSignIns = mutableMapOf<String, Boolean>()
    private val userShowAutoFillBadge = mutableMapOf<String, Boolean?>()
    private val userShowBrowserAutofillBadge = mutableMapOf<String, Boolean?>()
    private val userShowUnlockBadge = mutableMapOf<String, Boolean?>()
    private val userShowImportLoginsBadge = mutableMapOf<String, Boolean?>()
    private var vaultRegisteredForExport: Boolean? = null
    private var addCipherActionCount: Int? = null
    private var generatedActionCount: Int? = null
    private var createSendActionCount: Int? = null
    private var hasSeenAddLoginCoachMark: Boolean? = null
    private var hasSeenGeneratorCoachMark: Boolean? = null
    private var storedIsDynamicColorsEnabled: Boolean? = null
    private var storedHasShownAccessibilityDisclaimer: Boolean? = null
    private var storedBrowserAutofillDialogReshowTime: Instant? = null
    private var storedIsAutofillBannerOptedOut: Boolean? = null
    private var storedAutofillBannerReshowTime: Instant? = null

    private val mutableShowAutoFillSettingBadgeFlowMap =
        mutableMapOf<String, MutableSharedFlow<Boolean?>>()

    private val mutableShowBrowserAutofillSettingBadgeFlowMap =
        mutableMapOf<String, MutableSharedFlow<Boolean?>>()

    private val mutableShowUnlockSettingBadgeFlowMap =
        mutableMapOf<String, MutableSharedFlow<Boolean?>>()

    private val mutableShowImportLoginsSettingBadgeFlowMap =
        mutableMapOf<String, MutableSharedFlow<Boolean?>>()

    private val mutableIsDynamicColorsEnabled =
        bufferedMutableSharedFlow<Boolean?>()

    private val mutableHasShownAccessibilityDisclaimerFlow = bufferedMutableSharedFlow<Boolean?>()

    private val mutableVaultRegisteredForExportFlow =
        bufferedMutableSharedFlow<Boolean?>()

    private val mutableIntroducingArchiveActionCardDismissedFlow =
        mutableMapOf<String, MutableSharedFlow<Boolean?>>()

    private val mutableCollapsedVaultSectionsFlow =
        mutableMapOf<String, MutableSharedFlow<Set<VaultSection>?>>()

    private val mutablePremiumUpgradeBannerDismissedFlow =
        mutableMapOf<String, MutableSharedFlow<Boolean?>>()

    private val mutablePremiumTrialWelcomeShownFlow =
        mutableMapOf<String, MutableSharedFlow<Boolean?>>()

    private val mutablePremiumTrialCardDismissedFlow =
        mutableMapOf<String, MutableSharedFlow<Boolean?>>()

    private val mutablePremiumTrialEndingSoonCardDismissedFlow =
        mutableMapOf<String, MutableSharedFlow<Boolean?>>()

    private val mutablePremiumTrialLastDayDialogShownFlow =
        mutableMapOf<String, MutableSharedFlow<Boolean?>>()

    private val mutablePremiumTrialEndedCardDismissedFlow =
        mutableMapOf<String, MutableSharedFlow<Boolean?>>()

    private val mutableVaultPolicyBannerDismissedFlow =
        mutableMapOf<String, MutableSharedFlow<Instant?>>()

    private val mutableUpgradedToPremiumCardConsumedFlow =
        mutableMapOf<String, MutableSharedFlow<Boolean?>>()

    private val mutableUpgradedToPremiumCardPendingFlow =
        mutableMapOf<String, MutableSharedFlow<Boolean?>>()

    private val mutablePremiumUpgradePendingFlow =
        mutableMapOf<String, MutableSharedFlow<Boolean?>>()

    private val mutableShouldShowPlanBadgeFlow = mutableMapOf<String, MutableSharedFlow<Boolean?>>()

    private val mutableShouldOfferBiometricsRestoreFlow =
        mutableMapOf<String, MutableSharedFlow<Boolean?>>()

    override var appLanguage: AppLanguage?
        get() = storedAppLanguage
        set(value) {
            storedAppLanguage = value
            mutableAppLanguageFlow.tryEmit(value)
        }

    override val appLanguageFlow: Flow<AppLanguage?>
        get() = mutableAppLanguageFlow.onSubscription { emit(appLanguage) }

    override var appTheme: AppTheme
        get() = storedAppTheme
        set(value) {
            storedAppTheme = value
            mutableAppThemeFlow.tryEmit(value)
        }

    override val appThemeFlow: Flow<AppTheme>
        get() = mutableAppThemeFlow.onSubscription {
            emit(appTheme)
        }

    override var isDynamicColorsEnabled: Boolean?
        get() = storedIsDynamicColorsEnabled
        set(value) {
            storedIsDynamicColorsEnabled = value
            mutableIsDynamicColorsEnabled.tryEmit(value)
        }

    override val isDynamicColorsEnabledFlow: Flow<Boolean?>
        get() = mutableIsDynamicColorsEnabled.onSubscription {
            emit(isDynamicColorsEnabled)
        }

    override var hasShownAccessibilityDisclaimer: Boolean?
        get() = storedHasShownAccessibilityDisclaimer
        set(value) {
            storedHasShownAccessibilityDisclaimer = value
            mutableHasShownAccessibilityDisclaimerFlow.tryEmit(value)
        }

    override val hasShownAccessibilityDisclaimerFlow: Flow<Boolean?>
        get() = mutableHasShownAccessibilityDisclaimerFlow.onSubscription {
            emit(hasShownAccessibilityDisclaimer)
        }

    override var screenCaptureAllowed: Boolean?
        get() = storedScreenCaptureAllowed
        set(value) {
            storedScreenCaptureAllowed = value
            mutableScreenCaptureAllowedFlow.tryEmit(value)
        }

    override val screenCaptureAllowedFlow: Flow<Boolean?>
        get() = mutableScreenCaptureAllowedFlow.onSubscription { emit(screenCaptureAllowed) }

    override var systemBiometricIntegritySource: String?
        get() = storedSystemBiometricIntegritySource
        set(value) {
            storedSystemBiometricIntegritySource = value
        }

    override var isIconLoadingDisabled: Boolean?
        get() = storedIsIconLoadingDisabled
        set(value) {
            storedIsIconLoadingDisabled = value
            mutableIsIconLoadingDisabled.tryEmit(value)
        }

    override var initialAutofillDialogShown: Boolean?
        get() = storedInitialAutofillDialogShown
        set(value) {
            storedInitialAutofillDialogShown = value
        }

    override val isIconLoadingDisabledFlow: Flow<Boolean?>
        get() = mutableIsIconLoadingDisabled.onSubscription {
            emit(isIconLoadingDisabled)
        }

    override var isCrashLoggingEnabled: Boolean?
        get() = storedIsCrashLoggingEnabled
        set(value) {
            storedIsCrashLoggingEnabled = value
            mutableIsCrashLoggingEnabled.tryEmit(value)
        }

    override val isCrashLoggingEnabledFlow: Flow<Boolean?>
        get() = mutableIsCrashLoggingEnabled.onSubscription {
            emit(isCrashLoggingEnabled)
        }

    override var hasUserLoggedInOrCreatedAccount: Boolean?
        get() = storedHasUserLoggedInOrCreatedAccount
        set(value) {
            storedHasUserLoggedInOrCreatedAccount = value
            mutableHasUserLoggedInOrCreatedAccount.tryEmit(value)
        }

    override val hasUserLoggedInOrCreatedAccountFlow: Flow<Boolean?>
        get() = mutableHasUserLoggedInOrCreatedAccount.onSubscription {
            emit(hasUserLoggedInOrCreatedAccount)
        }

    override var browserAutofillDialogReshowTime: Instant?
        get() = storedBrowserAutofillDialogReshowTime
        set(value) {
            storedBrowserAutofillDialogReshowTime = value
        }

    override var isAutofillBannerOptedOut: Boolean?
        get() = storedIsAutofillBannerOptedOut
        set(value) {
            storedIsAutofillBannerOptedOut = value
            mutableIsAutofillBannerOptedOut.tryEmit(value)
        }

    override val isAutofillBannerOptedOutFlow: Flow<Boolean?>
        get() = mutableIsAutofillBannerOptedOut.onSubscription { emit(isAutofillBannerOptedOut) }

    override var autofillBannerReshowTime: Instant?
        get() = storedAutofillBannerReshowTime
        set(value) {
            storedAutofillBannerReshowTime = value
            mutableAutofillBannerReshowTime.tryEmit(value)
        }

    override val autofillBannerReshowTimeFlow: Flow<Instant?>
        get() = mutableAutofillBannerReshowTime.onSubscription { emit(autofillBannerReshowTime) }

    override fun getAccountBiometricIntegrityValidity(
        userId: String,
        systemBioIntegrityState: String,
    ): Boolean? = storedAccountBiometricIntegrityValidity["${userId}_$systemBioIntegrityState"]

    override fun storeAccountBiometricIntegrityValidity(
        userId: String,
        systemBioIntegrityState: String,
        value: Boolean?,
    ) {
        storedAccountBiometricIntegrityValidity["${userId}_$systemBioIntegrityState"] = value
    }

    override fun clearData(userId: String) {
        storedVaultTimeoutActions.remove(userId)
        storedVaultTimeoutInMinutes.remove(userId)
        storedUriMatchTypes.remove(userId)
        storedDisableAutoTotpCopy.remove(userId)
        storedDisableAutofillSavePrompt.remove(userId)
        storedPullToRefreshEnabled.remove(userId)
        storedInlineAutofillEnabled.remove(userId)
        storedFillAssistEnabled.remove(userId)
        storedBlockedAutofillUris.remove(userId)
        storedClearClipboardFrequency.remove(userId)
        storedVaultPolicyBannerDismissedDate.remove(userId)
        storedCollapsedVaultSections.remove(userId)
        storedShouldShowPlanBadge.remove(userId)

        mutableVaultTimeoutActionsFlowMap.remove(userId)
        mutableVaultTimeoutInMinutesFlowMap.remove(userId)
        mutableLastSyncCallFlowMap.remove(userId)
        mutableShouldShowPlanBadgeFlow.remove(userId)
    }

    override fun getLastSyncTime(userId: String): Instant? = storedLastSyncTime[userId]

    override fun getLastSyncTimeFlow(userId: String): Flow<Instant?> =
        getMutableLastSyncTimeFlow(userId = userId)
            .onSubscription { emit(getLastSyncTime(userId = userId)) }

    override fun storeLastSyncTime(userId: String, lastSyncTime: Instant?) {
        storedLastSyncTime[userId] = lastSyncTime
        getMutableLastSyncTimeFlow(userId = userId).tryEmit(lastSyncTime)
    }

    override fun getVaultTimeoutInMinutes(userId: String): Int? =
        storedVaultTimeoutInMinutes[userId]

    override fun getVaultTimeoutInMinutesFlow(userId: String): Flow<Int?> =
        getMutableVaultTimeoutInMinutesFlow(userId = userId)
            .onSubscription { emit(getVaultTimeoutInMinutes(userId = userId)) }

    override fun storeVaultTimeoutInMinutes(
        userId: String,
        vaultTimeoutInMinutes: Int?,
    ) {
        storedVaultTimeoutInMinutes[userId] = vaultTimeoutInMinutes
        getMutableVaultTimeoutInMinutesFlow(userId = userId).tryEmit(vaultTimeoutInMinutes)
    }

    override fun getVaultTimeoutAction(userId: String): VaultTimeoutAction? =
        storedVaultTimeoutActions[userId]

    override fun getVaultTimeoutActionFlow(userId: String): Flow<VaultTimeoutAction?> =
        getMutableVaultTimeoutActionsFlow(userId = userId)
            .onSubscription { emit(getVaultTimeoutAction(userId = userId)) }

    override fun storeVaultTimeoutAction(
        userId: String,
        vaultTimeoutAction: VaultTimeoutAction?,
    ) {
        storedVaultTimeoutActions[userId] = vaultTimeoutAction
        getMutableVaultTimeoutActionsFlow(userId = userId).tryEmit(vaultTimeoutAction)
    }

    override fun getClearClipboardFrequencySeconds(userId: String): Int? =
        storedClearClipboardFrequency[userId]

    override fun storeClearClipboardFrequencySeconds(userId: String, frequency: Int?) {
        storedClearClipboardFrequency[userId] = frequency
    }

    override fun getDefaultUriMatchType(userId: String): UriMatchType? =
        storedUriMatchTypes[userId]

    override fun storeDefaultUriMatchType(
        userId: String,
        uriMatchType: UriMatchType?,
    ) {
        storedUriMatchTypes[userId] = uriMatchType
    }

    override fun getAutoCopyTotpDisabled(userId: String): Boolean? =
        storedDisableAutoTotpCopy[userId]

    override fun storeAutoCopyTotpDisabled(
        userId: String,
        isAutomaticallyCopyTotpDisabled: Boolean?,
    ) {
        storedDisableAutoTotpCopy[userId] = isAutomaticallyCopyTotpDisabled
    }

    override fun getAutofillSavePromptDisabled(userId: String): Boolean? =
        storedDisableAutofillSavePrompt[userId]

    override fun storeAutofillSavePromptDisabled(
        userId: String,
        isAutofillSavePromptDisabled: Boolean?,
    ) {
        storedDisableAutofillSavePrompt[userId] = isAutofillSavePromptDisabled
    }

    override fun getPullToRefreshEnabled(userId: String): Boolean? =
        storedPullToRefreshEnabled[userId]

    override fun getPullToRefreshEnabledFlow(userId: String): Flow<Boolean?> =
        getMutablePullToRefreshEnabledFlow(userId = userId)
            .onSubscription { emit(getPullToRefreshEnabled(userId = userId)) }

    override fun storePullToRefreshEnabled(userId: String, isPullToRefreshEnabled: Boolean?) {
        storedPullToRefreshEnabled[userId] = isPullToRefreshEnabled
        getMutablePullToRefreshEnabledFlow(userId = userId).tryEmit(isPullToRefreshEnabled)
    }

    override fun getIntroducingArchiveActionCardDismissed(userId: String): Boolean? =
        storedIntroducingArchiveActionCardDismissed[userId]

    override fun getIntroducingArchiveActionCardDismissedFlow(userId: String): Flow<Boolean?> =
        getMutableIntroducingArchiveActionCardDismissedFlow(userId = userId)
            .onSubscription { emit(getIntroducingArchiveActionCardDismissed(userId = userId)) }

    override fun storeIntroducingArchiveActionCardDismissed(userId: String, isDismissed: Boolean?) {
        storedIntroducingArchiveActionCardDismissed[userId] = isDismissed
        getMutableIntroducingArchiveActionCardDismissedFlow(userId = userId).tryEmit(isDismissed)
    }

    override fun getCollapsedVaultSections(userId: String): Set<VaultSection>? =
        storedCollapsedVaultSections[userId]

    override fun storeCollapsedVaultSections(
        userId: String,
        collapsedVaultSections: Set<VaultSection>?,
    ) {
        storedCollapsedVaultSections[userId] = collapsedVaultSections
        getMutableCollapsedVaultSectionsFlow(userId = userId).tryEmit(collapsedVaultSections)
    }

    override fun getCollapsedVaultSectionsFlow(userId: String): Flow<Set<VaultSection>?> =
        getMutableCollapsedVaultSectionsFlow(userId = userId)
            .onSubscription { emit(getCollapsedVaultSections(userId = userId)) }

    override fun getPremiumUpgradeBannerDismissed(userId: String): Boolean? =
        storedPremiumUpgradeBannerDismissed[userId]

    override fun getPremiumUpgradeBannerDismissedFlow(userId: String): Flow<Boolean?> =
        getMutablePremiumUpgradeBannerDismissedFlow(userId = userId)
            .onSubscription { emit(getPremiumUpgradeBannerDismissed(userId = userId)) }

    override fun storePremiumUpgradeBannerDismissed(userId: String, isDismissed: Boolean?) {
        storedPremiumUpgradeBannerDismissed[userId] = isDismissed
        getMutablePremiumUpgradeBannerDismissedFlow(userId = userId).tryEmit(isDismissed)
    }

    override fun getPremiumTrialWelcomeShown(userId: String): Boolean? =
        storedPremiumTrialWelcomeShown[userId]

    override fun getPremiumTrialWelcomeShownFlow(userId: String): Flow<Boolean?> =
        getMutablePremiumTrialWelcomeShownFlow(userId = userId)
            .onSubscription { emit(getPremiumTrialWelcomeShown(userId = userId)) }

    override fun storePremiumTrialWelcomeShown(userId: String, isShown: Boolean?) {
        storedPremiumTrialWelcomeShown[userId] = isShown
        getMutablePremiumTrialWelcomeShownFlow(userId = userId).tryEmit(isShown)
    }

    override fun getPremiumTrialCardDismissed(userId: String): Boolean? =
        storedPremiumTrialCardDismissed[userId]

    override fun getPremiumTrialCardDismissedFlow(userId: String): Flow<Boolean?> =
        getMutablePremiumTrialCardDismissedFlow(userId = userId)
            .onSubscription { emit(getPremiumTrialCardDismissed(userId = userId)) }

    override fun storePremiumTrialCardDismissed(userId: String, isDismissed: Boolean?) {
        storedPremiumTrialCardDismissed[userId] = isDismissed
        getMutablePremiumTrialCardDismissedFlow(userId = userId).tryEmit(isDismissed)
    }

    override fun getPremiumTrialEndingSoonCardDismissed(userId: String): Boolean? =
        storedPremiumTrialEndingSoonCardDismissed[userId]

    override fun getPremiumTrialEndingSoonCardDismissedFlow(userId: String): Flow<Boolean?> =
        getMutablePremiumTrialEndingSoonCardDismissedFlow(userId = userId)
            .onSubscription { emit(getPremiumTrialEndingSoonCardDismissed(userId = userId)) }

    override fun storePremiumTrialEndingSoonCardDismissed(userId: String, isDismissed: Boolean?) {
        storedPremiumTrialEndingSoonCardDismissed[userId] = isDismissed
        getMutablePremiumTrialEndingSoonCardDismissedFlow(userId = userId).tryEmit(isDismissed)
    }

    override fun getPremiumTrialLastDayDialogShown(userId: String): Boolean? =
        storedPremiumTrialLastDayDialogShown[userId]

    override fun getPremiumTrialLastDayDialogShownFlow(userId: String): Flow<Boolean?> =
        getMutablePremiumTrialLastDayDialogShownFlow(userId = userId)
            .onSubscription { emit(getPremiumTrialLastDayDialogShown(userId = userId)) }

    override fun storePremiumTrialLastDayDialogShown(userId: String, isShown: Boolean?) {
        storedPremiumTrialLastDayDialogShown[userId] = isShown
        getMutablePremiumTrialLastDayDialogShownFlow(userId = userId).tryEmit(isShown)
    }

    override fun getPremiumTrialEndedCardDismissed(userId: String): Boolean? =
        storedPremiumTrialEndedCardDismissed[userId]

    override fun getPremiumTrialEndedCardDismissedFlow(userId: String): Flow<Boolean?> =
        getMutablePremiumTrialEndedCardDismissedFlow(userId = userId)
            .onSubscription { emit(getPremiumTrialEndedCardDismissed(userId = userId)) }

    override fun storePremiumTrialEndedCardDismissed(userId: String, isDismissed: Boolean?) {
        storedPremiumTrialEndedCardDismissed[userId] = isDismissed
        getMutablePremiumTrialEndedCardDismissedFlow(userId = userId).tryEmit(isDismissed)
    }

    override fun getVaultPolicyBannerDismissedDate(
        userId: String,
    ): Instant? = storedVaultPolicyBannerDismissedDate[userId]

    override fun getVaultPolicyBannerDismissedDateFlow(
        userId: String,
    ): Flow<Instant?> = getMutableVaultPolicyBannerDismissedFlow(userId = userId)
        .onSubscription { emit(getVaultPolicyBannerDismissedDate(userId = userId)) }

    override fun storeVaultPolicyBannerDismissedDate(
        userId: String,
        dismissalRevisionDate: Instant?,
    ) {
        storedVaultPolicyBannerDismissedDate[userId] = dismissalRevisionDate
        getMutableVaultPolicyBannerDismissedFlow(userId = userId).tryEmit(dismissalRevisionDate)
    }

    override fun getUpgradedToPremiumCardConsumed(userId: String): Boolean? =
        storedUpgradedToPremiumCardConsumed[userId]

    override fun storeUpgradedToPremiumCardConsumed(userId: String, isConsumed: Boolean?) {
        storedUpgradedToPremiumCardConsumed[userId] = isConsumed
        getMutableUpgradedToPremiumCardConsumedFlow(userId = userId).tryEmit(isConsumed)
    }

    override fun getUpgradedToPremiumCardConsumedFlow(userId: String): Flow<Boolean?> =
        getMutableUpgradedToPremiumCardConsumedFlow(userId = userId)
            .onSubscription { emit(getUpgradedToPremiumCardConsumed(userId = userId)) }

    override fun getUpgradedToPremiumCardPending(userId: String): Boolean? =
        storedUpgradedToPremiumCardPending[userId]

    override fun storeUpgradedToPremiumCardPending(userId: String, isPending: Boolean?) {
        storedUpgradedToPremiumCardPending[userId] = isPending
        getMutableUpgradedToPremiumCardPendingFlow(userId = userId).tryEmit(isPending)
    }

    override fun getUpgradedToPremiumCardPendingFlow(userId: String): Flow<Boolean?> =
        getMutableUpgradedToPremiumCardPendingFlow(userId = userId)
            .onSubscription { emit(getUpgradedToPremiumCardPending(userId = userId)) }

    override fun getPremiumUpgradePending(userId: String): Boolean? =
        storedPremiumUpgradePending[userId]

    override fun storePremiumUpgradePending(userId: String, isPending: Boolean?) {
        storedPremiumUpgradePending[userId] = isPending
        getMutablePremiumUpgradePendingFlow(userId = userId).tryEmit(isPending)
    }

    override fun getPremiumUpgradePendingFlow(userId: String): Flow<Boolean?> =
        getMutablePremiumUpgradePendingFlow(userId = userId)
            .onSubscription { emit(getPremiumUpgradePending(userId = userId)) }

    override fun getShouldShowPlanBadge(
        userId: String,
    ): Boolean? = storedShouldShowPlanBadge[userId]

    override fun storeShouldShowPlanBadge(userId: String, shouldShow: Boolean?) {
        storedShouldShowPlanBadge[userId] = shouldShow
        getMutableShouldShowPlanBadgeFlow(userId = userId).tryEmit(shouldShow)
    }

    override fun getShouldShowPlanBadgeFlow(userId: String): Flow<Boolean?> =
        getMutableShouldShowPlanBadgeFlow(userId = userId)
            .onSubscription { emit(getShouldShowPlanBadge(userId = userId)) }

    override fun getShouldOfferBiometricsRestore(
        userId: String,
    ): Boolean? = storedShouldOfferBiometricsRestore[userId]

    override fun storeShouldOfferBiometricsRestore(userId: String, shouldOffer: Boolean?) {
        storedShouldOfferBiometricsRestore[userId] = shouldOffer
        getMutableShouldOfferBiometricsRestoreFlow(userId = userId).tryEmit(shouldOffer)
    }

    override fun getShouldOfferBiometricsRestoreFlow(userId: String): Flow<Boolean?> =
        getMutableShouldOfferBiometricsRestoreFlow(userId = userId)
            .onSubscription { emit(getShouldOfferBiometricsRestore(userId = userId)) }

    override fun getInlineAutofillEnabled(userId: String): Boolean? =
        storedInlineAutofillEnabled[userId]

    override fun storeInlineAutofillEnabled(
        userId: String,
        isInlineAutofillEnabled: Boolean?,
    ) {
        storedInlineAutofillEnabled[userId] = isInlineAutofillEnabled
    }

    override fun getFillAssistEnabled(userId: String): Boolean? =
        storedFillAssistEnabled[userId]

    override fun getFillAssistEnabledFlow(userId: String): Flow<Boolean?> =
        getMutableFillAssistEnabledFlow(userId = userId)
            .onSubscription { emit(getFillAssistEnabled(userId = userId)) }

    override fun storeFillAssistEnabled(userId: String, isFillAssistEnabled: Boolean?) {
        storedFillAssistEnabled[userId] = isFillAssistEnabled
        getMutableFillAssistEnabledFlow(userId = userId).tryEmit(isFillAssistEnabled)
    }

    override fun getBlockedAutofillUris(userId: String): List<String>? =
        storedBlockedAutofillUris[userId]

    override fun storeBlockedAutofillUris(
        userId: String,
        blockedAutofillUris: List<String>?,
    ) {
        storedBlockedAutofillUris[userId] = blockedAutofillUris
    }

    override fun storeUseHasLoggedInPreviously(userId: String) {
        userSignIns[userId] = true
    }

    override fun getUserHasSignedInPreviously(userId: String): Boolean = userSignIns[userId] == true

    override fun getShowAutoFillSettingBadge(userId: String): Boolean? =
        userShowAutoFillBadge[userId]

    override fun storeShowAutoFillSettingBadge(userId: String, showBadge: Boolean?) {
        userShowAutoFillBadge[userId] = showBadge
        getMutableShowAutoFillSettingBadgeFlow(userId).tryEmit(showBadge)
    }

    override fun getShowAutoFillSettingBadgeFlow(userId: String): Flow<Boolean?> =
        getMutableShowAutoFillSettingBadgeFlow(userId = userId).onSubscription {
            emit(getShowAutoFillSettingBadge(userId = userId))
        }

    override fun getShowBrowserAutofillSettingBadge(userId: String): Boolean? =
        userShowBrowserAutofillBadge[userId]

    override fun storeShowBrowserAutofillSettingBadge(userId: String, showBadge: Boolean?) {
        userShowBrowserAutofillBadge[userId] = showBadge
        getMutableShowBrowserAutofillSettingBadgeFlow(userId = userId).tryEmit(showBadge)
    }

    override fun getShowBrowserAutofillSettingBadgeFlow(userId: String): Flow<Boolean?> =
        getMutableShowBrowserAutofillSettingBadgeFlow(userId = userId).onSubscription {
            emit(getShowBrowserAutofillSettingBadge(userId = userId))
        }

    override fun getShowUnlockSettingBadge(userId: String): Boolean? =
        userShowUnlockBadge[userId]

    override fun storeShowUnlockSettingBadge(userId: String, showBadge: Boolean?) {
        userShowUnlockBadge[userId] = showBadge
        getMutableShowUnlockSettingBadgeFlow(userId).tryEmit(showBadge)
    }

    override fun getShowUnlockSettingBadgeFlow(userId: String): Flow<Boolean?> =
        getMutableShowUnlockSettingBadgeFlow(userId = userId).onSubscription {
            emit(getShowUnlockSettingBadge(userId = userId))
        }

    override fun getShowImportLoginsSettingBadge(userId: String): Boolean? =
        userShowImportLoginsBadge[userId]

    override fun storeShowImportLoginsSettingBadge(userId: String, showBadge: Boolean?) {
        userShowImportLoginsBadge[userId] = showBadge
        getMutableShowImportLoginsSettingBadgeFlow(userId).tryEmit(showBadge)
    }

    override fun getShowImportLoginsSettingBadgeFlow(userId: String): Flow<Boolean?> =
        getMutableShowImportLoginsSettingBadgeFlow(userId = userId).onSubscription {
            emit(getShowImportLoginsSettingBadge(userId = userId))
        }

    override fun getAppRegisteredForExport(): Boolean =
        vaultRegisteredForExport ?: false

    override fun storeAppRegisteredForExport(isRegistered: Boolean?) {
        vaultRegisteredForExport = isRegistered
        mutableVaultRegisteredForExportFlow.tryEmit(isRegistered)
    }

    override fun getAppRegisteredForExportFlow(userId: String): Flow<Boolean?> =
        mutableVaultRegisteredForExportFlow.onSubscription {
            emit(getAppRegisteredForExport())
        }

    override fun getAddCipherActionCount(): Int? {
        return addCipherActionCount
    }

    override fun storeAddCipherActionCount(count: Int?) {
        addCipherActionCount = count
    }

    override fun getGeneratedResultActionCount(): Int? {
        return generatedActionCount
    }

    override fun storeGeneratedResultActionCount(count: Int?) {
        generatedActionCount = count
    }

    override fun getCreateSendActionCount(): Int? {
        return createSendActionCount
    }

    override fun storeCreateSendActionCount(count: Int?) {
        createSendActionCount = count
    }

    override fun getShouldShowAddLoginCoachMark(): Boolean? {
        return hasSeenAddLoginCoachMark
    }

    override fun storeShouldShowAddLoginCoachMark(shouldShow: Boolean?) {
        hasSeenAddLoginCoachMark = shouldShow
        mutableShouldShowAddLoginCoachMarkFlow.tryEmit(shouldShow)
    }

    override fun getShouldShowAddLoginCoachMarkFlow(): Flow<Boolean?> =
        mutableShouldShowAddLoginCoachMarkFlow.onSubscription {
            emit(getShouldShowAddLoginCoachMark())
        }

    override fun getShouldShowGeneratorCoachMark(): Boolean? =
        hasSeenGeneratorCoachMark

    override fun storeShouldShowGeneratorCoachMark(shouldShow: Boolean?) {
        hasSeenGeneratorCoachMark = shouldShow
        mutableShouldShowGeneratorCoachMarkFlow.tryEmit(shouldShow)
    }

    override fun getShouldShowGeneratorCoachMarkFlow(): Flow<Boolean?> =
        mutableShouldShowGeneratorCoachMarkFlow.onSubscription {
            emit(hasSeenGeneratorCoachMark)
        }

    override fun storeAppResumeScreen(userId: String, screenData: AppResumeScreenData?) {
        storedAppResumeScreenData[userId] = screenData.let { Json.encodeToString(it) }
    }

    override fun getAppResumeScreen(userId: String): AppResumeScreenData? {
        return storedAppResumeScreenData[userId]?.let { Json.decodeFromStringOrNull(it) }
    }

    /**
     * Asserts that the stored introducing archive action card dismissed matches the [expected] one.
     */
    fun assertIntroducingArchiveActionCardDismissed(userId: String, expected: Boolean?) {
        assertEquals(expected, storedIntroducingArchiveActionCardDismissed[userId])
    }

    /**
     * Asserts that the stored collapsed vault sections match the [expected] ones.
     */
    fun assertCollapsedVaultSections(userId: String, expected: Set<VaultSection>?) {
        assertEquals(expected, storedCollapsedVaultSections[userId])
    }

    /**
     * Asserts that the stored Premium trial welcome shown matches the [expected] one.
     */
    fun assertPremiumTrialWelcomeShown(userId: String, expected: Boolean?) {
        assertEquals(expected, storedPremiumTrialWelcomeShown[userId])
    }

    /**
     * Asserts that the stored Premium trial action card dismissed matches the [expected] one.
     */
    fun assertPremiumTrialCardDismissed(userId: String, expected: Boolean?) {
        assertEquals(expected, storedPremiumTrialCardDismissed[userId])
    }

    /**
     * Asserts that the stored Premium trial ending soon action card dismissed matches the
     * [expected] one.
     */
    fun assertPremiumTrialEndingSoonCardDismissed(userId: String, expected: Boolean?) {
        assertEquals(expected, storedPremiumTrialEndingSoonCardDismissed[userId])
    }

    /**
     * Asserts that the stored Premium trial last day dialog shown matches the [expected] one.
     */
    fun assertPremiumTrialLastDayDialogShown(userId: String, expected: Boolean?) {
        assertEquals(expected, storedPremiumTrialLastDayDialogShown[userId])
    }

    /**
     * Asserts that the stored Premium trial ended action card dismissed matches the [expected]
     * one.
     */
    fun assertPremiumTrialEndedCardDismissed(userId: String, expected: Boolean?) {
        assertEquals(expected, storedPremiumTrialEndedCardDismissed[userId])
    }

    /**
     * Asserts that the stored Premium upgrade banner dismissed matches the [expected] one.
     */
    fun assertPremiumUpgradeBannerDismissed(userId: String, expected: Boolean?) {
        assertEquals(expected, storedPremiumUpgradeBannerDismissed[userId])
    }

    /**
     * Asserts that the stored vault policy banner dismissed value matches the [expected] one.
     */
    fun assertVaultPolicyBannerDismissedDate(userId: String, expected: Instant?) {
        assertEquals(expected, storedVaultPolicyBannerDismissedDate[userId])
    }

    /**
     * Asserts that the stored "Upgraded to Premium" card consumed value matches the [expected] one.
     */
    fun assertUpgradedToPremiumCardConsumed(userId: String, expected: Boolean?) {
        assertEquals(expected, storedUpgradedToPremiumCardConsumed[userId])
    }

    /**
     * Asserts that the stored "Upgraded to Premium" card pending value matches the [expected] one.
     */
    fun assertUpgradedToPremiumCardPending(userId: String, expected: Boolean?) {
        assertEquals(expected, storedUpgradedToPremiumCardPending[userId])
    }

    /**
     * Asserts that the stored "Premium upgrade pending" value matches the [expected] one.
     */
    fun assertPremiumUpgradePending(userId: String, expected: Boolean?) {
        assertEquals(expected, storedPremiumUpgradePending[userId])
    }

    /**
     * Asserts that the stored "should show plan badge" value matches the [expected] one.
     */
    fun assertShouldShowPlanBadge(userId: String, expected: Boolean?) {
        assertEquals(expected, storedShouldShowPlanBadge[userId])
    }

    /**
     * Asserts that the stored last sync time matches the [expected] one.
     */
    fun assertLastSyncTime(userId: String, expected: Instant?) {
        assertEquals(expected, storedLastSyncTime[userId])
    }

    /**
     *  Asserts that the stored vault timeout matches the [expected] one.
     */
    fun assertVaultTimeoutInMinutes(userId: String, expected: Int?) {
        assertEquals(expected, storedVaultTimeoutInMinutes[userId])
    }

    /**
     *  Asserts that the stored vault timeout action matches the [expected] one.
     */
    fun assertVaultTimeoutAction(userId: String, expected: VaultTimeoutAction?) {
        assertEquals(expected, storedVaultTimeoutActions[userId])
    }

    /**
     * Asserts that the stored browser autofill dialog reshow time matches the [expected] one.
     */
    fun assertBrowserAutofillDialogReshowTime(expected: Instant?) {
        assertEquals(expected, storedBrowserAutofillDialogReshowTime)
    }

    //region Private helper functions
    private fun getMutableLastSyncTimeFlow(
        userId: String,
    ): MutableSharedFlow<Instant?> =
        mutableLastSyncCallFlowMap.getOrPut(userId) {
            bufferedMutableSharedFlow(replay = 1)
        }

    private fun getMutableVaultTimeoutActionsFlow(
        userId: String,
    ): MutableSharedFlow<VaultTimeoutAction?> =
        mutableVaultTimeoutActionsFlowMap.getOrPut(userId) {
            bufferedMutableSharedFlow(replay = 1)
        }

    private fun getMutableVaultTimeoutInMinutesFlow(
        userId: String,
    ): MutableSharedFlow<Int?> =
        mutableVaultTimeoutInMinutesFlowMap.getOrPut(userId) {
            bufferedMutableSharedFlow(replay = 1)
        }

    private fun getMutablePullToRefreshEnabledFlow(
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

    private fun getMutableIntroducingArchiveActionCardDismissedFlow(
        userId: String,
    ): MutableSharedFlow<Boolean?> =
        mutableIntroducingArchiveActionCardDismissedFlow.getOrPut(userId) {
            bufferedMutableSharedFlow(replay = 1)
        }

    private fun getMutableCollapsedVaultSectionsFlow(
        userId: String,
    ): MutableSharedFlow<Set<VaultSection>?> =
        mutableCollapsedVaultSectionsFlow.getOrPut(userId) {
            bufferedMutableSharedFlow(replay = 1)
        }

    private fun getMutablePremiumUpgradeBannerDismissedFlow(
        userId: String,
    ): MutableSharedFlow<Boolean?> =
        mutablePremiumUpgradeBannerDismissedFlow.getOrPut(userId) {
            bufferedMutableSharedFlow(replay = 1)
        }

    private fun getMutablePremiumTrialWelcomeShownFlow(
        userId: String,
    ): MutableSharedFlow<Boolean?> =
        mutablePremiumTrialWelcomeShownFlow.getOrPut(userId) {
            bufferedMutableSharedFlow(replay = 1)
        }

    private fun getMutablePremiumTrialCardDismissedFlow(
        userId: String,
    ): MutableSharedFlow<Boolean?> =
        mutablePremiumTrialCardDismissedFlow.getOrPut(userId) {
            bufferedMutableSharedFlow(replay = 1)
        }

    private fun getMutablePremiumTrialEndingSoonCardDismissedFlow(
        userId: String,
    ): MutableSharedFlow<Boolean?> =
        mutablePremiumTrialEndingSoonCardDismissedFlow.getOrPut(userId) {
            bufferedMutableSharedFlow(replay = 1)
        }

    private fun getMutablePremiumTrialLastDayDialogShownFlow(
        userId: String,
    ): MutableSharedFlow<Boolean?> =
        mutablePremiumTrialLastDayDialogShownFlow.getOrPut(userId) {
            bufferedMutableSharedFlow(replay = 1)
        }

    private fun getMutablePremiumTrialEndedCardDismissedFlow(
        userId: String,
    ): MutableSharedFlow<Boolean?> =
        mutablePremiumTrialEndedCardDismissedFlow.getOrPut(userId) {
            bufferedMutableSharedFlow(replay = 1)
        }

    private fun getMutableVaultPolicyBannerDismissedFlow(
        userId: String,
    ): MutableSharedFlow<Instant?> =
        mutableVaultPolicyBannerDismissedFlow.getOrPut(userId) {
            bufferedMutableSharedFlow(replay = 1)
        }

    private fun getMutableUpgradedToPremiumCardConsumedFlow(
        userId: String,
    ): MutableSharedFlow<Boolean?> =
        mutableUpgradedToPremiumCardConsumedFlow.getOrPut(userId) {
            bufferedMutableSharedFlow(replay = 1)
        }

    private fun getMutableUpgradedToPremiumCardPendingFlow(
        userId: String,
    ): MutableSharedFlow<Boolean?> =
        mutableUpgradedToPremiumCardPendingFlow.getOrPut(userId) {
            bufferedMutableSharedFlow(replay = 1)
        }

    private fun getMutablePremiumUpgradePendingFlow(
        userId: String,
    ): MutableSharedFlow<Boolean?> =
        mutablePremiumUpgradePendingFlow.getOrPut(userId) {
            bufferedMutableSharedFlow(replay = 1)
        }

    private fun getMutableShouldShowPlanBadgeFlow(
        userId: String,
    ): MutableSharedFlow<Boolean?> =
        mutableShouldShowPlanBadgeFlow.getOrPut(userId) {
            bufferedMutableSharedFlow(replay = 1)
        }

    private fun getMutableShouldOfferBiometricsRestoreFlow(
        userId: String,
    ): MutableSharedFlow<Boolean?> =
        mutableShouldOfferBiometricsRestoreFlow.getOrPut(userId) {
            bufferedMutableSharedFlow(replay = 1)
        }

    private fun getMutableShowAutoFillSettingBadgeFlow(
        userId: String,
    ): MutableSharedFlow<Boolean?> = mutableShowAutoFillSettingBadgeFlowMap.getOrPut(userId) {
        bufferedMutableSharedFlow(replay = 1)
    }

    private fun getMutableShowBrowserAutofillSettingBadgeFlow(
        userId: String,
    ): MutableSharedFlow<Boolean?> =
        mutableShowBrowserAutofillSettingBadgeFlowMap.getOrPut(userId) {
            bufferedMutableSharedFlow(replay = 1)
        }

    private fun getMutableShowUnlockSettingBadgeFlow(userId: String): MutableSharedFlow<Boolean?> =
        mutableShowUnlockSettingBadgeFlowMap.getOrPut(userId) {
            bufferedMutableSharedFlow(replay = 1)
        }

    private fun getMutableShowImportLoginsSettingBadgeFlow(
        userId: String,
    ): MutableSharedFlow<Boolean?> = mutableShowImportLoginsSettingBadgeFlowMap.getOrPut(userId) {
        bufferedMutableSharedFlow(replay = 1)
    }
    //endregion Private helper functions
}
