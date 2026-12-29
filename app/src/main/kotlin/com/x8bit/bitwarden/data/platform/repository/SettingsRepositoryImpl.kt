package com.x8bit.bitwarden.data.platform.repository

import android.view.autofill.AutofillManager
import com.bitwarden.authenticatorbridge.util.generateSecretKey
import com.bitwarden.core.data.manager.BuildInfoManager
import com.bitwarden.core.data.manager.dispatcher.DispatcherManager
import com.bitwarden.data.manager.flightrecorder.FlightRecorderManager
import com.bitwarden.policies.Policy
import com.bitwarden.policies.PolicyType
import com.bitwarden.ui.platform.feature.settings.appearance.model.AppLanguage
import com.bitwarden.ui.platform.feature.settings.appearance.model.AppTheme
import com.x8bit.bitwarden.BuildConfig
import com.x8bit.bitwarden.data.auth.datasource.disk.AuthDiskSource
import com.x8bit.bitwarden.data.auth.repository.model.PolicyInformation
import com.x8bit.bitwarden.data.auth.repository.model.UserFingerprintResult
import com.x8bit.bitwarden.data.auth.repository.util.activeUserIdChangesFlow
import com.x8bit.bitwarden.data.auth.repository.util.policyInformation
import com.x8bit.bitwarden.data.autofill.accessibility.manager.AccessibilityEnabledManager
import com.x8bit.bitwarden.data.autofill.manager.AutofillEnabledManager
import com.x8bit.bitwarden.data.platform.datasource.disk.SettingsDiskSource
import com.x8bit.bitwarden.data.platform.error.NoActiveUserException
import com.x8bit.bitwarden.data.platform.manager.PolicyManager
import com.x8bit.bitwarden.data.platform.repository.model.BiometricsKeyResult
import com.x8bit.bitwarden.data.platform.repository.model.ClearClipboardFrequency
import com.x8bit.bitwarden.data.platform.repository.model.UriMatchType
import com.x8bit.bitwarden.data.platform.repository.model.VaultSection
import com.x8bit.bitwarden.data.platform.repository.model.VaultTimeout
import com.x8bit.bitwarden.data.platform.repository.model.VaultTimeoutAction
import com.x8bit.bitwarden.data.vault.datasource.sdk.VaultSdkSource
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import timber.log.Timber
import java.security.GeneralSecurityException
import java.time.Instant
import javax.crypto.Cipher

private val DEFAULT_IS_SCREEN_CAPTURE_ALLOWED = BuildConfig.DEBUG

/**
 * Primary implementation of [SettingsRepository].
 */
@Suppress("LargeClass", "LongParameterList", "TooManyFunctions")
class SettingsRepositoryImpl(
    private val autofillManager: AutofillManager,
    private val autofillEnabledManager: AutofillEnabledManager,
    private val authDiskSource: AuthDiskSource,
    private val buildInfoManager: BuildInfoManager,
    private val settingsDiskSource: SettingsDiskSource,
    private val vaultSdkSource: VaultSdkSource,
    flightRecorderManager: FlightRecorderManager,
    accessibilityEnabledManager: AccessibilityEnabledManager,
    policyManager: PolicyManager,
    dispatcherManager: DispatcherManager,
) : SettingsRepository,
    FlightRecorderManager by flightRecorderManager {
    private val activeUserId: String? get() = authDiskSource.userState?.activeUserId

    private val unconfinedScope = CoroutineScope(dispatcherManager.unconfined)

    override var appLanguage: AppLanguage
        get() = settingsDiskSource.appLanguage ?: AppLanguage.DEFAULT
        set(value) {
            settingsDiskSource.appLanguage = value
        }

    override val appLanguageStateFlow: StateFlow<AppLanguage> = settingsDiskSource
        .appLanguageFlow
        .map { it ?: AppLanguage.DEFAULT }
        .stateIn(
            scope = unconfinedScope,
            started = SharingStarted.Eagerly,
            initialValue = appLanguage,
        )

    override var appTheme: AppTheme by settingsDiskSource::appTheme

    override val appThemeStateFlow: StateFlow<AppTheme> = settingsDiskSource
        .appThemeFlow
        .stateIn(
            scope = unconfinedScope,
            started = SharingStarted.Eagerly,
            initialValue = settingsDiskSource.appTheme,
        )

    override var isDynamicColorsEnabled: Boolean
        get() = settingsDiskSource.isDynamicColorsEnabled ?: false
        set(value) {
            settingsDiskSource.isDynamicColorsEnabled = value
        }

    override val isDynamicColorsEnabledFlow: StateFlow<Boolean> = settingsDiskSource
        .isDynamicColorsEnabledFlow
        .map { it ?: false }
        .stateIn(
            scope = unconfinedScope,
            started = SharingStarted.Eagerly,
            initialValue = isDynamicColorsEnabled,
        )

    override var initialAutofillDialogShown: Boolean
        get() = settingsDiskSource.initialAutofillDialogShown ?: false
        set(value) {
            settingsDiskSource.initialAutofillDialogShown = value
        }

    override var vaultLastSync: Instant?
        get() = vaultLastSyncStateFlow.value
        set(value) {
            val userId = activeUserId ?: return
            settingsDiskSource.storeLastSyncTime(userId = userId, lastSyncTime = value)
        }

    @OptIn(ExperimentalCoroutinesApi::class)
    override val vaultLastSyncStateFlow: StateFlow<Instant?> = authDiskSource
        .activeUserIdChangesFlow
        .flatMapLatest { userId ->
            userId
                ?.let { settingsDiskSource.getLastSyncTimeFlow(userId = it) }
                ?: flowOf(value = null)
        }
        .stateIn(
            scope = unconfinedScope,
            started = SharingStarted.Eagerly,
            initialValue = activeUserId
                ?.let { settingsDiskSource.getLastSyncTime(userId = it) },
        )

    override var isAuthenticatorSyncEnabled: Boolean
        // Authenticator sync is enabled if there is an authenticator sync unlock key for
        // the current active user:
        get() = activeUserId
            ?.let { authDiskSource.getAuthenticatorSyncUnlockKey(userId = it) != null }
            ?: false
        set(value) {
            val userId = activeUserId ?: return
            // When turning off authenticator sync, set authenticator sync unlock key to
            // null for the current active user:
            if (!value) {
                authDiskSource.storeAuthenticatorSyncUnlockKey(
                    userId = userId,
                    authenticatorSyncUnlockKey = null,
                )
                return
            }
            // When turning on authenticator sync, get a user encryption key from the vault SDK
            // and store it as a authenticator sync unlock key. Also, generate a
            // symmetric sync key if needed:
            generateSymmetricSyncKeyIfNecessary()
            unconfinedScope.launch {
                vaultSdkSource
                    .getUserEncryptionKey(userId = userId)
                    .getOrNull()
                    ?.let {
                        authDiskSource.storeAuthenticatorSyncUnlockKey(
                            userId = userId,
                            authenticatorSyncUnlockKey = it,
                        )
                    }
            }
        }

    override var isIconLoadingDisabled: Boolean
        get() = settingsDiskSource.isIconLoadingDisabled ?: false
        set(value) {
            settingsDiskSource.isIconLoadingDisabled = value
        }

    override val isIconLoadingDisabledFlow: StateFlow<Boolean> = settingsDiskSource
        .isIconLoadingDisabledFlow
        .map { it ?: false }
        .stateIn(
            scope = unconfinedScope,
            started = SharingStarted.Eagerly,
            initialValue = settingsDiskSource
                .isIconLoadingDisabled
                ?: false,
        )
    override var clearClipboardFrequency: ClearClipboardFrequency
        get() = activeUserId
            ?.let { userId ->
                settingsDiskSource
                    .getClearClipboardFrequencySeconds(userId)
                    .toClearClipboardFrequency()
            }
            ?: ClearClipboardFrequency.NEVER
        set(value) {
            val userId = activeUserId ?: return
            settingsDiskSource.storeClearClipboardFrequencySeconds(userId, value.frequencySeconds)
        }

    override var isCrashLoggingEnabled: Boolean
        get() = settingsDiskSource.isCrashLoggingEnabled ?: true
        set(value) {
            settingsDiskSource.isCrashLoggingEnabled = value
        }

    override val isCrashLoggingEnabledFlow: Flow<Boolean> = settingsDiskSource
        .isCrashLoggingEnabledFlow
        .map { it ?: isCrashLoggingEnabled }
        .stateIn(
            scope = unconfinedScope,
            started = SharingStarted.Eagerly,
            initialValue = isCrashLoggingEnabled,
        )

    override var hasUserLoggedInOrCreatedAccount: Boolean
        get() = settingsDiskSource.hasUserLoggedInOrCreatedAccount ?: false
        set(value) {
            settingsDiskSource.hasUserLoggedInOrCreatedAccount = value
        }

    override val hasUserLoggedInOrCreatedAccountFlow: Flow<Boolean> = settingsDiskSource
        .hasUserLoggedInOrCreatedAccountFlow
        .map { it ?: hasUserLoggedInOrCreatedAccount }
        .stateIn(
            scope = unconfinedScope,
            started = SharingStarted.Eagerly,
            initialValue = hasUserLoggedInOrCreatedAccount,
        )

    override var vaultTimeout: VaultTimeout
        get() = activeUserId
            ?.let {
                getVaultTimeoutStateFlow(userId = it).value
            }
            ?: VaultTimeout.Never
        set(value) {
            val userId = activeUserId ?: return
            storeVaultTimeout(
                userId = userId,
                vaultTimeout = value,
            )
        }

    override var vaultTimeoutAction: VaultTimeoutAction
        get() = activeUserId
            ?.let {
                getVaultTimeoutActionStateFlow(userId = it).value
            }
            .orDefault()
        set(value) {
            val userId = activeUserId ?: return
            storeVaultTimeoutAction(
                userId = userId,
                vaultTimeoutAction = value,
            )
        }

    override var defaultUriMatchType: UriMatchType
        get() = activeUserId
            ?.let {
                settingsDiskSource.getDefaultUriMatchType(userId = it)
            }
            ?: UriMatchType.DOMAIN
        set(value) {
            val userId = activeUserId ?: return
            settingsDiskSource.storeDefaultUriMatchType(
                userId = userId,
                uriMatchType = value,
            )
        }

    override var defaultItemOrganizationId: String?
        get() = defaultItemOrganizationIdStateFlow.value
        set(value) {
            val userId = activeUserId ?: return
            val currentOrgId = settingsDiskSource.getDefaultItemOrganizationId(userId = userId)
            // Clear the collection first so observers never see a mismatched org/collection pair.
            if (value == null || value != currentOrgId) {
                settingsDiskSource.storeDefaultItemCollectionId(
                    userId = userId,
                    collectionId = null,
                )
            }
            settingsDiskSource.storeDefaultItemOrganizationId(
                userId = userId,
                organizationId = value,
            )
        }

    @OptIn(ExperimentalCoroutinesApi::class)
    override val defaultItemOrganizationIdStateFlow: StateFlow<String?> = authDiskSource
        .activeUserIdChangesFlow
        .flatMapLatest { userId ->
            userId
                ?.let { settingsDiskSource.getDefaultItemOrganizationIdFlow(userId = it) }
                ?: flowOf(value = null)
        }
        .stateIn(
            scope = unconfinedScope,
            started = SharingStarted.Eagerly,
            initialValue = activeUserId
                ?.let { settingsDiskSource.getDefaultItemOrganizationId(userId = it) },
        )

    override var defaultItemCollectionId: String?
        get() = defaultItemCollectionIdStateFlow.value
        set(value) {
            val userId = activeUserId ?: return
            if (
                value != null &&
                settingsDiskSource.getDefaultItemOrganizationId(userId = userId) == null
            ) {
                settingsDiskSource.storeDefaultItemCollectionId(
                    userId = userId,
                    collectionId = null,
                )
                return
            }
            settingsDiskSource.storeDefaultItemCollectionId(
                userId = userId,
                collectionId = value,
            )
        }

    @OptIn(ExperimentalCoroutinesApi::class)
    override val defaultItemCollectionIdStateFlow: StateFlow<String?> = authDiskSource
        .activeUserIdChangesFlow
        .flatMapLatest { userId ->
            userId
                ?.let { settingsDiskSource.getDefaultItemCollectionIdFlow(userId = it) }
                ?: flowOf(value = null)
        }
        .stateIn(
            scope = unconfinedScope,
            started = SharingStarted.Eagerly,
            initialValue = activeUserId
                ?.let { settingsDiskSource.getDefaultItemCollectionId(userId = it) },
        )

    override val isUnlockWithBiometricsEnabled: Boolean
        get() = activeUserId
            ?.let { authDiskSource.getUserBiometricUnlockKey(userId = it) != null }
            ?: false

    override val isUnlockWithBiometricsEnabledFlow: Flow<Boolean>
        get() = activeUserId
            ?.let { userId ->
                authDiskSource
                    .getUserBiometricUnlockKeyFlow(userId)
                    .map { it != null }
            }
            ?: flowOf(false)

    @OptIn(ExperimentalCoroutinesApi::class)
    override val shouldOfferBiometricsRestoreFlow: Flow<Boolean> = authDiskSource
        .activeUserIdChangesFlow
        .flatMapLatest { userId ->
            userId
                ?.let { settingsDiskSource.getShouldOfferBiometricsRestoreFlow(userId = it) }
                ?.map { it ?: false }
                ?: flowOf(false)
        }

    override fun clearShouldOfferBiometricsRestore() {
        val userId = activeUserId ?: return
        settingsDiskSource.storeShouldOfferBiometricsRestore(userId = userId, shouldOffer = null)
    }

    override val isUnlockWithPinEnabled: Boolean
        get() = activeUserId
            ?.let { authDiskSource.getEncryptedPin(userId = it) != null }
            ?: false

    override val isUnlockWithPinEnabledFlow: Flow<Boolean>
        get() = activeUserId
            ?.let { userId ->
                combine(
                    authDiskSource.getPinProtectedUserKeyFlow(userId = userId),
                    authDiskSource.getEphemeralPinProtectedUserKeyEnvelopeFlow(userId = userId),
                    authDiskSource.getPersistentPinProtectedUserKeyEnvelopeFlow(userId = userId),
                ) { pinUserKey, ephemeralPinUserKeyEnvelope, persistentPinUserKeyEnvelope ->
                    pinUserKey != null ||
                        ephemeralPinUserKeyEnvelope != null ||
                        persistentPinUserKeyEnvelope != null
                }
            }
            ?: flowOf(false)

    override val isPasswordOnRestartRequiredWithPin: Boolean
        get() = activeUserId
            ?.let { authDiskSource.getEphemeralPinProtectedUserKeyEnvelope(userId = it) != null }
            ?: false

    override var isInlineAutofillEnabled: Boolean
        get() = activeUserId
            ?.let { settingsDiskSource.getInlineAutofillEnabled(userId = it) }
            ?: true
        set(value) {
            val userId = activeUserId ?: return
            settingsDiskSource.storeInlineAutofillEnabled(
                userId = userId,
                isInlineAutofillEnabled = value,
            )
        }

    override var isFillAssistEnabled: Boolean
        get() = activeUserId
            ?.let { settingsDiskSource.getFillAssistEnabled(userId = it) }
            ?: false
        set(value) {
            val userId = activeUserId ?: return
            settingsDiskSource.storeFillAssistEnabled(
                userId = userId,
                isFillAssistEnabled = value,
            )
        }

    override val isFillAssistEnabledFlow: Flow<Boolean>
        get() = activeUserId
            ?.let { userId ->
                settingsDiskSource
                    .getFillAssistEnabledFlow(userId = userId)
                    .map { it ?: false }
            }
            ?: flowOf(false)

    override var isAutoCopyTotpDisabled: Boolean
        get() = activeUserId
            ?.let { settingsDiskSource.getAutoCopyTotpDisabled(userId = it) }
            ?: false
        set(value) {
            val userId = activeUserId ?: return
            settingsDiskSource.storeAutoCopyTotpDisabled(
                userId = userId,
                isAutomaticallyCopyTotpDisabled = value,
            )
        }

    override var isAutofillSavePromptDisabled: Boolean
        get() = activeUserId
            ?.let { settingsDiskSource.getAutofillSavePromptDisabled(userId = it) }
            ?: false
        set(value) {
            val userId = activeUserId ?: return
            settingsDiskSource.storeAutofillSavePromptDisabled(
                userId = userId,
                isAutofillSavePromptDisabled = value,
            )
        }

    override var blockedAutofillUris: List<String>
        get() = activeUserId
            ?.let { settingsDiskSource.getBlockedAutofillUris(userId = it) }
            ?: emptyList()
        set(value) {
            val userId = activeUserId ?: return
            settingsDiskSource.storeBlockedAutofillUris(
                userId = userId,
                blockedAutofillUris = value,
            )
        }

    override val isAccessibilityEnabledStateFlow: StateFlow<Boolean> =
        accessibilityEnabledManager.isAccessibilityEnabledStateFlow

    override val isAutofillEnabledStateFlow: StateFlow<Boolean> =
        autofillEnabledManager.isAutofillEnabledStateFlow

    override var isScreenCaptureAllowed: Boolean
        get() = settingsDiskSource.screenCaptureAllowed ?: DEFAULT_IS_SCREEN_CAPTURE_ALLOWED
        set(value) {
            settingsDiskSource.screenCaptureAllowed = value
        }

    override val isScreenCaptureAllowedStateFlow: StateFlow<Boolean> = settingsDiskSource
        .screenCaptureAllowedFlow
        .map { isAllowed -> isAllowed ?: DEFAULT_IS_SCREEN_CAPTURE_ALLOWED }
        .stateIn(
            scope = unconfinedScope,
            started = SharingStarted.Eagerly,
            initialValue = isScreenCaptureAllowed,
        )

    override val hasShownAccessibilityDisclaimerFlow: StateFlow<Boolean> = settingsDiskSource
        .hasShownAccessibilityDisclaimerFlow
        .map { buildInfoManager.isFdroid || it ?: false }
        .stateIn(
            scope = unconfinedScope,
            started = SharingStarted.Eagerly,
            initialValue = buildInfoManager.isFdroid ||
                settingsDiskSource.hasShownAccessibilityDisclaimer ?: false,
        )

    init {
        policyManager
            .getActivePoliciesFlow(type = PolicyType.MAXIMUM_VAULT_TIMEOUT)
            .onEach { updateVaultUnlockSettingsIfNecessary(it) }
            .launchIn(unconfinedScope)
    }

    override fun accessibilityDisclaimerHasBeenShown() {
        settingsDiskSource.hasShownAccessibilityDisclaimer = true
    }

    override fun disableAutofill() {
        autofillManager.disableAutofillServices()

        // Manually indicate that autofill is no longer supported without needing a foreground state
        // change.
        autofillEnabledManager.isAutofillEnabled = false
    }

    override suspend fun getUserFingerprint(): UserFingerprintResult {
        val userId = activeUserId
            ?: return UserFingerprintResult.Error(error = NoActiveUserException())

        return vaultSdkSource
            .getUserFingerprint(userId)
            .fold(
                onFailure = { UserFingerprintResult.Error(error = it) },
                onSuccess = { UserFingerprintResult.Success(it) },
            )
    }

    override fun setDefaultsIfNecessary(userId: String) {
        // Set Vault Settings defaults
        val hasMasterPassword = authDiskSource
            .userState
            ?.activeAccount
            ?.profile
            ?.userDecryptionOptions
            ?.hasMasterPassword != false
        val timeoutAction = settingsDiskSource.getVaultTimeoutAction(userId = userId)
        val hasPin = authDiskSource.getPinProtectedUserKeyEnvelope(userId = userId) != null
        val hasBiometrics = authDiskSource.getUserBiometricUnlockKey(userId = userId) != null
        // The timeout action cannot be "lock" if you do not have master password, pin, or
        // biometrics unlock enabled.
        val hasInvalidTimeoutAction = timeoutAction == VaultTimeoutAction.LOCK &&
            !hasPin &&
            !hasBiometrics &&
            !hasMasterPassword
        if (!isVaultTimeoutActionSet(userId = userId) || hasInvalidTimeoutAction) {
            storeVaultTimeout(userId, VaultTimeout.FifteenMinutes)
            storeVaultTimeoutAction(
                userId = userId,
                vaultTimeoutAction = if (!hasMasterPassword) {
                    // Always logout by default when there is no master password
                    VaultTimeoutAction.LOGOUT
                } else {
                    VaultTimeoutAction.LOCK
                },
            )
        }
    }

    override fun getVaultTimeoutStateFlow(userId: String): StateFlow<VaultTimeout> =
        settingsDiskSource
            .getVaultTimeoutInMinutesFlow(userId = userId)
            .map { it.toVaultTimeout() }
            .stateIn(
                scope = unconfinedScope,
                started = SharingStarted.Eagerly,
                initialValue = settingsDiskSource
                    .getVaultTimeoutInMinutes(userId = userId)
                    .toVaultTimeout(),
            )

    override fun storeVaultTimeout(userId: String, vaultTimeout: VaultTimeout) {
        settingsDiskSource.storeVaultTimeoutInMinutes(
            userId = userId,
            vaultTimeoutInMinutes = vaultTimeout.vaultTimeoutInMinutes,
        )
    }

    override fun getVaultTimeoutActionStateFlow(
        userId: String,
    ): StateFlow<VaultTimeoutAction> =
        settingsDiskSource
            .getVaultTimeoutActionFlow(userId = userId)
            .map { it.orDefault() }
            .stateIn(
                scope = unconfinedScope,
                started = SharingStarted.Eagerly,
                initialValue = settingsDiskSource
                    .getVaultTimeoutAction(userId = userId)
                    .orDefault(),
            )

    override fun isVaultTimeoutActionSet(
        userId: String,
    ): Boolean = settingsDiskSource.getVaultTimeoutAction(userId = userId) != null

    override fun storeVaultTimeoutAction(
        userId: String,
        vaultTimeoutAction: VaultTimeoutAction?,
    ) {
        settingsDiskSource.storeVaultTimeoutAction(
            userId = userId,
            vaultTimeoutAction = vaultTimeoutAction,
        )
    }

    override fun getPullToRefreshEnabledFlow(): StateFlow<Boolean> {
        val userId = activeUserId ?: return MutableStateFlow(false)
        return settingsDiskSource
            .getPullToRefreshEnabledFlow(userId = userId)
            .map { it ?: false }
            .stateIn(
                scope = unconfinedScope,
                started = SharingStarted.Eagerly,
                initialValue = settingsDiskSource
                    .getPullToRefreshEnabled(userId = userId)
                    ?: false,
            )
    }

    override fun storePullToRefreshEnabled(isPullToRefreshEnabled: Boolean) {
        activeUserId?.let {
            settingsDiskSource.storePullToRefreshEnabled(
                userId = it,
                isPullToRefreshEnabled = isPullToRefreshEnabled,
            )
        }
    }

    override fun getIntroducingArchiveActionCardDismissedFlow(): StateFlow<Boolean> {
        val userId = activeUserId ?: return MutableStateFlow(value = false)
        return settingsDiskSource
            .getIntroducingArchiveActionCardDismissedFlow(userId = userId)
            .map { it ?: false }
            .stateIn(
                scope = unconfinedScope,
                started = SharingStarted.Eagerly,
                initialValue = settingsDiskSource
                    .getIntroducingArchiveActionCardDismissed(userId = userId)
                    ?: false,
            )
    }

    override fun dismissIntroducingArchiveActionCard() {
        activeUserId?.let {
            settingsDiskSource.storeIntroducingArchiveActionCardDismissed(
                userId = it,
                isDismissed = true,
            )
        }
    }

    override val collapsedVaultSections: Set<VaultSection>
        get() = activeUserId
            ?.let { settingsDiskSource.getCollapsedVaultSections(userId = it) }
            .orEmpty()

    override fun getCollapsedVaultSectionsFlow(): Flow<Set<VaultSection>> {
        val userId = activeUserId ?: return flowOf(emptySet())
        return settingsDiskSource
            .getCollapsedVaultSectionsFlow(userId = userId)
            .map { it.orEmpty() }
    }

    override fun toggleVaultSectionCollapsed(section: VaultSection) {
        val userId = activeUserId ?: return
        val collapsedSections = settingsDiskSource
            .getCollapsedVaultSections(userId = userId)
            .orEmpty()
        settingsDiskSource.storeCollapsedVaultSections(
            userId = userId,
            collapsedVaultSections = if (section in collapsedSections) {
                collapsedSections - section
            } else {
                collapsedSections + section
            },
        )
    }

    override fun getPremiumUpgradeBannerDismissedFlow(): StateFlow<Boolean> {
        val userId = activeUserId ?: return MutableStateFlow(value = false)
        return settingsDiskSource
            .getPremiumUpgradeBannerDismissedFlow(userId = userId)
            .map { it ?: false }
            .stateIn(
                scope = unconfinedScope,
                started = SharingStarted.Eagerly,
                initialValue = settingsDiskSource
                    .getPremiumUpgradeBannerDismissed(userId = userId)
                    ?: false,
            )
    }

    override fun dismissPremiumUpgradeBanner() {
        activeUserId?.let {
            settingsDiskSource.storePremiumUpgradeBannerDismissed(
                userId = it,
                isDismissed = true,
            )
        }
    }

    override suspend fun setupBiometricsKey(cipher: Cipher): BiometricsKeyResult {
        val userId = activeUserId
            ?: return BiometricsKeyResult.Error(error = NoActiveUserException())
        return vaultSdkSource
            .getUserEncryptionKey(userId = userId)
            .onSuccess { biometricsKey ->
                authDiskSource.storeUserBiometricUnlockKey(
                    userId = userId,
                    biometricsKey = try {
                        cipher
                            .doFinal(biometricsKey.encodeToByteArray())
                            .toString(Charsets.ISO_8859_1)
                    } catch (e: GeneralSecurityException) {
                        Timber.w(e, "setupBiometricsKey failed encrypt the biometric key")
                        return BiometricsKeyResult.Error(error = e)
                    },
                )
                authDiskSource.storeUserBiometricInitVector(userId = userId, iv = cipher.iv)
            }
            .fold(
                onSuccess = { BiometricsKeyResult.Success },
                onFailure = { BiometricsKeyResult.Error(error = it) },
            )
    }

    override fun storeUnlockPin(
        pin: String,
        shouldRequireMasterPasswordOnRestart: Boolean,
    ) {
        val userId = activeUserId ?: return
        unconfinedScope.launch {
            vaultSdkSource
                .enrollPin(
                    userId = userId,
                    pin = pin,
                )
                .fold(
                    onSuccess = { enrollPinResponse ->
                        authDiskSource.apply {
                            storeEncryptedPin(
                                userId = userId,
                                encryptedPin = enrollPinResponse.userKeyEncryptedPin,
                            )
                            if (shouldRequireMasterPasswordOnRestart) {
                                storeEphemeralPinProtectedUserKeyEnvelope(
                                    userId = userId,
                                    pinProtectedUserKeyEnvelope = enrollPinResponse
                                        .pinProtectedUserKeyEnvelope,
                                )
                            } else {
                                storePersistentPinProtectedUserKeyEnvelope(
                                    userId = userId,
                                    pinProtectedUserKeyEnvelope = enrollPinResponse
                                        .pinProtectedUserKeyEnvelope,
                                )
                            }
                            // Remove any legacy pin protected user keys.
                            storePinProtectedUserKey(userId = userId, pinProtectedUserKey = null)
                        }
                    },
                    onFailure = {
                        // PIN derivation should only fail when the user's vault is locked. This
                        // should not be a concern when this method is actually called so we should
                        // be able to safely ignore this.
                    },
                )
        }
    }

    override fun clearUnlockPin() {
        val userId = activeUserId ?: return
        authDiskSource.apply {
            storeEncryptedPin(userId = userId, encryptedPin = null)
            storeEphemeralPinProtectedUserKeyEnvelope(
                userId = userId,
                pinProtectedUserKeyEnvelope = null,
            )
            storePersistentPinProtectedUserKeyEnvelope(
                userId = userId,
                pinProtectedUserKeyEnvelope = null,
            )
            storePinProtectedUserKey(userId = userId, pinProtectedUserKey = null)
            // The SDK only repopulates this on unlock when it is absent, so a stale value here
            // would survive a later PIN change.
            storePinLength(userId = userId, pinLength = null)
        }
    }

    override fun getUserHasLoggedInValue(userId: String): Boolean =
        settingsDiskSource.getUserHasSignedInPreviously(userId)

    override fun storeUserHasLoggedInValue(userId: String) {
        settingsDiskSource.storeUseHasLoggedInPreviously(userId)
    }

    override fun isAppRegisteredForExport(): Boolean {
        return settingsDiskSource.getAppRegisteredForExport() == true
    }

    override fun storeAppRegisteredForExport(isRegistered: Boolean) {
        settingsDiskSource.storeAppRegisteredForExport(isRegistered)
    }

    override fun getAppRegisteredForExportFlow(userId: String): StateFlow<Boolean> {
        return settingsDiskSource
            .getAppRegisteredForExportFlow(userId)
            .map { it ?: false }
            .stateIn(
                scope = unconfinedScope,
                started = SharingStarted.Eagerly,
                initialValue = settingsDiskSource
                    .getAppRegisteredForExport()
                    ?: false,
            )
    }

    /**
     * If there isn't already one generated, generate a symmetric sync key that would be used
     * for communicating via IPC.
     */
    private fun generateSymmetricSyncKeyIfNecessary() {
        // If there is already an authenticator sync symmetric key, do nothing:
        if (authDiskSource.authenticatorSyncSymmetricKey != null) {
            return
        }
        // Otherwise, generate and store a key:
        val secretKey = generateSecretKey().getOrNull() ?: return
        authDiskSource.authenticatorSyncSymmetricKey = secretKey.encoded
    }

    /**
     * Check the parameters of the vault unlock policy against the user's
     * settings to determine whether to update the user's settings.
     */
    private fun updateVaultUnlockSettingsIfNecessary(
        policies: List<Policy>,
    ) {
        // The vault timeout policy can only be implemented in organizations that have
        // the single organization policy, meaning that if this is enabled, the user is
        // only in one organization and hence there is only one result in the list.
        val vaultUnlockPolicy = policies
            .firstOrNull()
            ?.policyInformation as? PolicyInformation.VaultTimeout
            ?: return

        when (vaultUnlockPolicy.type) {
            PolicyInformation.VaultTimeout.Type.NEVER -> {
                vaultTimeout = VaultTimeout.Never
            }

            PolicyInformation.VaultTimeout.Type.ON_APP_RESTART,
            PolicyInformation.VaultTimeout.Type.ON_SYSTEM_LOCK,
                -> {
                vaultTimeout = VaultTimeout.OnAppRestart
            }

            PolicyInformation.VaultTimeout.Type.IMMEDIATELY -> {
                vaultTimeout = VaultTimeout.Immediately
            }

            PolicyInformation.VaultTimeout.Type.CUSTOM,
            null,
                -> {
                // Null values are treated as CUSTOM for legacy servers that do no provide a type.
                // Is there isn't a minutes value or if the current value is within range, we
                // leave everything alone.
                vaultUnlockPolicy.minutes?.let { maxMinutes ->
                    if ((vaultTimeout.vaultTimeoutInMinutes ?: Int.MAX_VALUE) > maxMinutes) {
                        vaultTimeout = VaultTimeout.Custom(maxMinutes)
                    }
                }
            }
        }
        vaultUnlockPolicy.action?.let {
            vaultTimeoutAction = when (it) {
                PolicyInformation.VaultTimeout.Action.LOCK -> VaultTimeoutAction.LOCK
                PolicyInformation.VaultTimeout.Action.LOGOUT -> VaultTimeoutAction.LOGOUT
            }
        }
    }
}

/**
 * Converts a stored [Int] representing a vault timeout in minutes to a [VaultTimeout].
 */
private fun Int?.toVaultTimeout(): VaultTimeout =
    when (this) {
        VaultTimeout.Immediately.vaultTimeoutInMinutes -> VaultTimeout.Immediately
        VaultTimeout.OneMinute.vaultTimeoutInMinutes -> VaultTimeout.OneMinute
        VaultTimeout.FiveMinutes.vaultTimeoutInMinutes -> VaultTimeout.FiveMinutes
        VaultTimeout.FifteenMinutes.vaultTimeoutInMinutes -> VaultTimeout.FifteenMinutes
        VaultTimeout.ThirtyMinutes.vaultTimeoutInMinutes -> VaultTimeout.ThirtyMinutes
        VaultTimeout.OneHour.vaultTimeoutInMinutes -> VaultTimeout.OneHour
        VaultTimeout.FourHours.vaultTimeoutInMinutes -> VaultTimeout.FourHours
        VaultTimeout.OnAppRestart.vaultTimeoutInMinutes -> VaultTimeout.OnAppRestart
        null -> VaultTimeout.Never
        else -> VaultTimeout.Custom(vaultTimeoutInMinutes = this)
    }

/**
 * Converts the given Int into a [ClearClipboardFrequency] item.
 */
private fun Int?.toClearClipboardFrequency(): ClearClipboardFrequency =
    ClearClipboardFrequency.entries.firstOrNull { it.frequencySeconds == this }
        ?: ClearClipboardFrequency.NEVER

/**
 * Returns the given [VaultTimeoutAction] or a default value if `null`.
 */
private fun VaultTimeoutAction?.orDefault(): VaultTimeoutAction =
    this ?: VaultTimeoutAction.LOCK
