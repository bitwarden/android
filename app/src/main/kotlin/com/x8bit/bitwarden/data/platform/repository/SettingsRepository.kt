package com.x8bit.bitwarden.data.platform.repository

import com.bitwarden.data.manager.flightrecorder.FlightRecorderManager
import com.bitwarden.ui.platform.feature.settings.appearance.model.AppLanguage
import com.bitwarden.ui.platform.feature.settings.appearance.model.AppTheme
import com.x8bit.bitwarden.data.auth.repository.model.UserFingerprintResult
import com.x8bit.bitwarden.data.platform.repository.model.BiometricsKeyResult
import com.x8bit.bitwarden.data.platform.repository.model.ClearClipboardFrequency
import com.x8bit.bitwarden.data.platform.repository.model.UriMatchType
import com.x8bit.bitwarden.data.platform.repository.model.VaultSection
import com.x8bit.bitwarden.data.platform.repository.model.VaultTimeout
import com.x8bit.bitwarden.data.platform.repository.model.VaultTimeoutAction
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.StateFlow
import java.time.Instant
import javax.crypto.Cipher

/**
 * Provides an API for observing and modifying settings state.
 */
@Suppress("TooManyFunctions")
interface SettingsRepository : FlightRecorderManager {
    /**
     * The [AppLanguage] for the current user.
     */
    var appLanguage: AppLanguage

    /**
     * Tracks changes to the [AppLanguage].
     */
    val appLanguageStateFlow: StateFlow<AppLanguage>

    /**
     * The currently stored [AppTheme].
     */
    var appTheme: AppTheme

    /**
     * Tracks changes to the [AppTheme].
     */
    val appThemeStateFlow: StateFlow<AppTheme>

    /**
     * The current setting for enabling dynamic colors.
     */
    var isDynamicColorsEnabled: Boolean

    /**
     * Tracks changes to the [isDynamicColorsEnabled] value.
     */
    val isDynamicColorsEnabledFlow: StateFlow<Boolean>

    /**
     * Has the initial autofill dialog been shown to the user.
     */
    var initialAutofillDialogShown: Boolean

    /**
     * Whether the user has enabled syncing with the Bitwarden Authenticator app.
     */
    var isAuthenticatorSyncEnabled: Boolean

    /**
     * The currently stored last time the vault was synced.
     */
    var vaultLastSync: Instant?

    /**
     * Tracks changes to the [vaultLastSync].
     */
    val vaultLastSyncStateFlow: StateFlow<Instant?>

    /**
     * The current setting for getting login item icons.
     */
    var isIconLoadingDisabled: Boolean

    /**
     * Emits updates that track the [isIconLoadingDisabled] value.
     */
    val isIconLoadingDisabledFlow: Flow<Boolean>

    /**
     * The frequency in seconds at which we clear the clipboard.
     */
    var clearClipboardFrequency: ClearClipboardFrequency

    /**
     * The current setting for crash logging.
     */
    var isCrashLoggingEnabled: Boolean

    /**
     * Emits updates that track the [isCrashLoggingEnabled] value.
     */
    val isCrashLoggingEnabledFlow: Flow<Boolean>

    /**
     * The current status if a user has logged in or created an account.
     */
    var hasUserLoggedInOrCreatedAccount: Boolean

    /**
     * Emits updates that track the [hasUserLoggedInOrCreatedAccount] value.
     */
    val hasUserLoggedInOrCreatedAccountFlow: Flow<Boolean>

    /**
     * The [VaultTimeout] for the current user.
     */
    var vaultTimeout: VaultTimeout

    /**
     * The [VaultTimeoutAction] for the current user.
     */
    var vaultTimeoutAction: VaultTimeoutAction

    /**
     * The default [UriMatchType] for the current user that should be used when matching URIs for
     * items that have "default" as their chosen type.
     */
    var defaultUriMatchType: UriMatchType

    /**
     * The default organization ID for newly created items for the current user (or `null` for
     * the personal vault). Cleared on logout when the user's settings data is cleared.
     */
    var defaultItemOrganizationId: String?

    /**
     * Tracks changes to [defaultItemOrganizationId] for the active user.
     */
    val defaultItemOrganizationIdStateFlow: StateFlow<String?>

    /**
     * The default collection ID for newly created items in the default organization for the
     * current user (or `null` if none is selected). Non-null values are ignored (and any stale
     * orphaned collection ID is cleared) when [defaultItemOrganizationId] is `null`. Cleared on
     * logout when the user's settings data is cleared.
     */
    var defaultItemCollectionId: String?

    /**
     * Tracks changes to [defaultItemCollectionId] for the active user.
     */
    val defaultItemCollectionIdStateFlow: StateFlow<String?>

    /**
     * Whether biometric unlocking is enabled for the current user.
     */
    val isUnlockWithBiometricsEnabled: Boolean

    /**
     * Emits updates whenever there is a change in the user status for biometric unlocking.
     */
    val isUnlockWithBiometricsEnabledFlow: Flow<Boolean>

    /**
     * Emits whether the current user should be asked to turn biometric unlock back on after
     * logging in again.
     */
    val shouldOfferBiometricsRestoreFlow: Flow<Boolean>

    /**
     * Marks the offer to turn biometric unlock back on as handled for the current user so they
     * are not asked again.
     */
    fun clearShouldOfferBiometricsRestore()

    /**
     * Whether PIN unlocking is enabled for the current user.
     */
    val isUnlockWithPinEnabled: Boolean

    /**
     * Emits updates whenever there is a change in the user status for PIN unlocking.
     */
    val isUnlockWithPinEnabledFlow: Flow<Boolean>

    /**
     * Whether Master Password is required on restart when PIN unlocking is enabled for the
     * current user.
     */
    val isPasswordOnRestartRequiredWithPin: Boolean

    /**
     * Whether inline autofill is enabled for the current user.
     */
    var isInlineAutofillEnabled: Boolean

    /**
     * Whether fill assist is enabled for the current user.
     */
    var isFillAssistEnabled: Boolean

    /**
     * Emits updates that track [isFillAssistEnabled] for the current user.
     */
    val isFillAssistEnabledFlow: Flow<Boolean>

    /**
     * Whether the auto copying totp when autofilling is disabled for the current user.
     */
    var isAutoCopyTotpDisabled: Boolean

    /**
     * Whether the autofill save prompt is disabled for the current user.
     */
    var isAutofillSavePromptDisabled: Boolean

    /**
     * A list of blocked autofill URI's for the current user.
     */
    var blockedAutofillUris: List<String>

    /**
     * Emits updates whenever there is a change in the app's status for accessibility-based
     * autofill.
     *
     * Note that the correct value is only populated upon subscription so calling [StateFlow.value]
     * may result in an out-of-date value.
     */
    val isAccessibilityEnabledStateFlow: StateFlow<Boolean>

    /**
     * Emits updates whenever there is a change in the app's status for supporting autofill.
     *
     * Note that the correct value is only populated upon subscription so calling [StateFlow.value]
     * may result in an out-of-date value.
     */
    val isAutofillEnabledStateFlow: StateFlow<Boolean>

    /**
     * Sets whether screen capture is allowed for the current user.
     */
    var isScreenCaptureAllowed: Boolean

    /**
     * Whether screen capture is allowed for the current user.
     */
    val isScreenCaptureAllowedStateFlow: StateFlow<Boolean>

    /**
     * Whether the accessibility disclaimer has been displayed to the user.
     */
    val hasShownAccessibilityDisclaimerFlow: StateFlow<Boolean>

    /**
     * Stores that the accessibility disclaimer has been displayed to the user.
     */
    fun accessibilityDisclaimerHasBeenShown()

    /**
     * Disables autofill if it is currently enabled.
     */
    fun disableAutofill()

    /**
     * Gets the unique fingerprint phrase for the current user.
     */
    suspend fun getUserFingerprint(): UserFingerprintResult

    /**
     * Sets default values for various settings for the given [userId] if necessary. This is
     * typically used when logging into a new account.
     */
    fun setDefaultsIfNecessary(userId: String)

    /**
     * Gets updates for the [VaultTimeout] associated with the given [userId].
     */
    fun getVaultTimeoutStateFlow(userId: String): StateFlow<VaultTimeout>

    /**
     * Stores the given [vaultTimeout] for the given [userId].
     */
    fun storeVaultTimeout(userId: String, vaultTimeout: VaultTimeout)

    /**
     * Gets updates for the [VaultTimeoutAction] associated with the given [userId].
     *
     * Note that in cases where no value has been set, a default will be returned. Use
     * [isVaultTimeoutActionSet] to see if there is an actual value set.
     */
    fun getVaultTimeoutActionStateFlow(userId: String): StateFlow<VaultTimeoutAction>

    /**
     * Returns `true` if a [VaultTimeoutAction] is set for the given [userId], and `false`
     * otherwise.
     */
    fun isVaultTimeoutActionSet(userId: String): Boolean

    /**
     * Stores the given [VaultTimeoutAction] for the given [userId].
     */
    fun storeVaultTimeoutAction(userId: String, vaultTimeoutAction: VaultTimeoutAction?)

    /**
     * Gets updates for the pull to refresh enabled.
     */
    fun getPullToRefreshEnabledFlow(): StateFlow<Boolean>

    /**
     * Stores the given [isPullToRefreshEnabled] for the active user.
     */
    fun storePullToRefreshEnabled(isPullToRefreshEnabled: Boolean)

    /**
     * Gets updates for whether the introducing archive action card is dismissed.
     */
    fun getIntroducingArchiveActionCardDismissedFlow(): StateFlow<Boolean>

    /**
     * Stores that the introducing archive action card has been dismissed for the active user.
     */
    fun dismissIntroducingArchiveActionCard()

    /**
     * The set of collapsed vault sections for the active user.
     */
    val collapsedVaultSections: Set<VaultSection>

    /**
     * Gets updates for the set of collapsed vault sections for the active user.
     */
    fun getCollapsedVaultSectionsFlow(): Flow<Set<VaultSection>>

    /**
     * Toggles whether the given [section] is collapsed for the active user.
     */
    fun toggleVaultSectionCollapsed(section: VaultSection)

    /**
     * Gets updates for whether the Premium upgrade banner is dismissed.
     */
    fun getPremiumUpgradeBannerDismissedFlow(): StateFlow<Boolean>

    /**
     * Stores that the Premium upgrade banner has been dismissed for the active user.
     */
    fun dismissPremiumUpgradeBanner()

    /**
     * Stores the encrypted user key for biometrics, allowing it to be used to unlock the current
     * user's vault.
     */
    suspend fun setupBiometricsKey(cipher: Cipher): BiometricsKeyResult

    /**
     * Stores the given PIN, allowing it to be used to unlock the current user's vault.
     *
     * When [shouldRequireMasterPasswordOnRestart] is `true`, the user's master password is required
     * on app startup but they may use their PIN to unlock their vault if it becomes locked while
     * the app is still open.
     */
    fun storeUnlockPin(
        pin: String,
        shouldRequireMasterPasswordOnRestart: Boolean,
    )

    /**
     * Clears any previously set unlock PIN for the current user.
     */
    fun clearUnlockPin()

    /**
     * Returns true if the given [userId] has previously logged in on this device.
     *
     * This assumes the device storage has not been cleared since installation.
     */
    fun getUserHasLoggedInValue(userId: String): Boolean

    /**
     * Record that a user has logged in on this device.
     */
    fun storeUserHasLoggedInValue(userId: String)

    /**
     * Returns true if the application has previously registered for export via the credential
     * exchange protocol.
     */
    fun isAppRegisteredForExport(): Boolean

    /**
     * Stores that the application has previously registered for export via the credential
     * exchange protocol.
     */
    fun storeAppRegisteredForExport(isRegistered: Boolean)

    /**
     * Gets updates for the [isAppRegisteredForExport] value for the given [userId].
     */
    fun getAppRegisteredForExportFlow(userId: String): StateFlow<Boolean>
}
