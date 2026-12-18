package com.x8bit.bitwarden.data.auth.manager

import androidx.annotation.StringRes
import com.bitwarden.core.data.manager.dispatcher.DispatcherManager
import com.bitwarden.core.data.manager.toast.ToastManager
import com.bitwarden.core.data.repository.util.bufferedMutableSharedFlow
import com.bitwarden.ui.platform.resource.BitwardenString
import com.x8bit.bitwarden.data.auth.datasource.disk.AuthDiskSource
import com.x8bit.bitwarden.data.auth.manager.model.LogoutEvent
import com.x8bit.bitwarden.data.auth.repository.model.LogoutReason
import com.x8bit.bitwarden.data.platform.datasource.disk.PushDiskSource
import com.x8bit.bitwarden.data.platform.datasource.disk.SettingsDiskSource
import com.x8bit.bitwarden.data.platform.manager.BiometricsEncryptionManager
import com.x8bit.bitwarden.data.platform.manager.CredentialExchangeRegistryManager
import com.x8bit.bitwarden.data.platform.manager.policy.UserNotificationPolicyManager
import com.x8bit.bitwarden.data.tools.generator.datasource.disk.GeneratorDiskSource
import com.x8bit.bitwarden.data.tools.generator.datasource.disk.PasswordHistoryDiskSource
import com.x8bit.bitwarden.data.vault.datasource.disk.VaultDiskSource
import com.x8bit.bitwarden.data.vault.datasource.sdk.VaultSdkSource
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.launch
import timber.log.Timber

/**
 * Primary implementation of [UserLogoutManager].
 */
@Suppress("LongParameterList")
internal class UserLogoutManagerImpl(
    private val authDiskSource: AuthDiskSource,
    private val generatorDiskSource: GeneratorDiskSource,
    private val passwordHistoryDiskSource: PasswordHistoryDiskSource,
    private val pushDiskSource: PushDiskSource,
    private val settingsDiskSource: SettingsDiskSource,
    private val toastManager: ToastManager,
    private val vaultDiskSource: VaultDiskSource,
    private val vaultSdkSource: VaultSdkSource,
    private val credentialExchangeRegistryManager: CredentialExchangeRegistryManager,
    private val biometricsEncryptionManager: BiometricsEncryptionManager,
    private val userNotificationPolicyManager: UserNotificationPolicyManager,
    dispatcherManager: DispatcherManager,
) : UserLogoutManager {
    private val unconfinedScope = CoroutineScope(dispatcherManager.unconfined)
    private val mainScope = CoroutineScope(dispatcherManager.main)
    private val ioScope = CoroutineScope(dispatcherManager.io)

    private val mutableLogoutEventFlow: MutableSharedFlow<LogoutEvent> =
        bufferedMutableSharedFlow()
    override val logoutEventFlow: SharedFlow<LogoutEvent> = mutableLogoutEventFlow.asSharedFlow()

    override fun logout(userId: String, reason: LogoutReason) {
        authDiskSource.userState ?: return
        Timber.d("logout reason=$reason")
        val isSecurityStamp = reason == LogoutReason.SecurityStamp
        if (isSecurityStamp) {
            showToast(message = BitwardenString.login_expired)
        }

        val ableToSwitchToNewAccount = switchUserIfAvailable(
            currentUserId = userId,
            isSecurityStamp = isSecurityStamp,
        )

        if (!ableToSwitchToNewAccount) {
            // Update the user information and log out.
            authDiskSource.userState = null
            // Unregister the application from CXP Export since there are no other accounts.
            ioScope.launch { credentialExchangeRegistryManager.unregister() }
        }

        clearData(userId = userId, reason = reason)

        mutableLogoutEventFlow.tryEmit(LogoutEvent(loggedOutUserId = userId))
    }

    override fun softLogout(userId: String, reason: LogoutReason) {
        Timber.d("softLogout reason=$reason")
        val isSecurityStamp = reason == LogoutReason.SecurityStamp
        if (isSecurityStamp) {
            showToast(message = BitwardenString.login_expired)
        }

        // Save any data that will still need to be retained after otherwise clearing all data
        val vaultTimeoutInMinutes = settingsDiskSource.getVaultTimeoutInMinutes(userId = userId)
        val vaultTimeoutAction = settingsDiskSource.getVaultTimeoutAction(userId = userId)
        val encryptedPin = authDiskSource.getEncryptedPin(userId = userId)
        val pinLength = authDiskSource.getPinLength(userId = userId)
        val pinProtectedUserKey = authDiskSource.getPinProtectedUserKey(userId = userId)
        val ephemeralPinProtectedUserKeyEnvelope = authDiskSource
            .getEphemeralPinProtectedUserKeyEnvelope(userId = userId)
        val persistentPinProtectedUserKeyEnvelope = authDiskSource
            .getPersistentPinProtectedUserKeyEnvelope(userId = userId)
        val shouldClearOnSoftLogout = userNotificationPolicyManager
            .shouldClearOnSoftLogout(userId = userId)
        val vaultPolicyBannerDismissedDate = settingsDiskSource
            .getVaultPolicyBannerDismissedDate(userId = userId)
        val shouldShowPlanBadge = settingsDiskSource.getShouldShowPlanBadge(userId = userId)

        clearData(userId = userId, reason = reason)
        mutableLogoutEventFlow.tryEmit(LogoutEvent(loggedOutUserId = userId))

        // Restore data that is still required
        settingsDiskSource.apply {
            storeVaultTimeoutInMinutes(
                userId = userId,
                vaultTimeoutInMinutes = vaultTimeoutInMinutes,
            )
            storeVaultTimeoutAction(userId = userId, vaultTimeoutAction = vaultTimeoutAction)
            storeShouldShowPlanBadge(userId = userId, shouldShow = shouldShowPlanBadge)
            if (!shouldClearOnSoftLogout) {
                // We make sure the data is preserved if it should not be cleared.
                storeVaultPolicyBannerDismissedDate(
                    userId = userId,
                    dismissalRevisionDate = vaultPolicyBannerDismissedDate,
                )
            }
        }
        authDiskSource.apply {
            storeEncryptedPin(userId = userId, encryptedPin = encryptedPin)
            storePinLength(userId = userId, pinLength = pinLength)
            storePinProtectedUserKey(userId = userId, pinProtectedUserKey = pinProtectedUserKey)
            storeEphemeralPinProtectedUserKeyEnvelope(
                userId = userId,
                pinProtectedUserKeyEnvelope = ephemeralPinProtectedUserKeyEnvelope,
            )
            storePersistentPinProtectedUserKeyEnvelope(
                userId = userId,
                pinProtectedUserKeyEnvelope = persistentPinProtectedUserKeyEnvelope,
            )
        }
    }

    /**
     * Clears the biometric key for the logout reasons that require it. The disk sources keep
     * biometric data when they are cleared, so a logout removes it only here.
     *
     * When the key is cleared for a user who had biometrics on, that is remembered so they are
     * asked to turn biometrics back on the next time they unlock their vault.
     */
    private fun clearBiometrics(userId: String, reason: LogoutReason) {
        if (!reason.shouldClearBiometrics()) return
        // Only a user who has biometrics on has anything to clear or to offer back.
        if (authDiskSource.getUserBiometricUnlockKey(userId = userId) == null) return
        biometricsEncryptionManager.clearBiometrics(userId = userId)
        settingsDiskSource.storeShouldOfferBiometricsRestore(
            userId = userId,
            shouldOffer = true,
        )
    }

    private fun clearData(userId: String, reason: LogoutReason) {
        vaultSdkSource.clearCrypto(userId = userId)
        authDiskSource.clearData(userId = userId)
        generatorDiskSource.clearData(userId = userId)
        pushDiskSource.clearData(userId = userId)
        settingsDiskSource.clearData(userId = userId)
        unconfinedScope.launch {
            passwordHistoryDiskSource.clearPasswordHistories(userId = userId)
            vaultDiskSource.deleteVaultData(userId = userId)
        }

        clearBiometrics(userId = userId, reason = reason)
    }

    private fun showToast(@StringRes message: Int) {
        mainScope.launch { toastManager.show(messageId = message) }
    }

    private fun switchUserIfAvailable(
        currentUserId: String,
        isSecurityStamp: Boolean,
    ): Boolean {
        val currentUserState = authDiskSource.userState ?: return false

        val currentAccountsMap = currentUserState.accounts

        // Remove the active user from the accounts map
        val updatedAccounts = currentAccountsMap.filterKeys { it != currentUserId }

        // Check if there is a new active user
        return if (updatedAccounts.isNotEmpty()) {
            if (currentUserId == currentUserState.activeUserId && !isSecurityStamp) {
                showToast(message = BitwardenString.account_switched_automatically)
            }

            // If we logged out a non-active user, we want to leave the active user unchanged.
            // If we logged out the active user, we want to set the active user to the first one
            // in the list.
            val updatedActiveUserId = currentUserState
                .activeUserId
                .takeUnless { it == currentUserId }
                ?: updatedAccounts.entries.first().key

            // Update the user information and emit an updated token
            authDiskSource.userState = currentUserState.copy(
                activeUserId = updatedActiveUserId,
                accounts = updatedAccounts,
            )
            true
        } else {
            false
        }
    }
}

/**
 * Whether biometric unlock data should be wiped for this logout reason.
 *
 * Only a timeout, a token failure or a biometric lockout keep it, so biometrics is available
 * again after the next login without asking. Every other reason, including a manual logout,
 * clears it.
 */
private fun LogoutReason.shouldClearBiometrics(): Boolean {
    return when (this) {
        LogoutReason.AccountDelete,
        is LogoutReason.Click,
        LogoutReason.Notification,
        LogoutReason.PasswordReset,
        LogoutReason.SecurityStamp,
        LogoutReason.TooManyUnlockAttempts,
        LogoutReason.LeftOrganization,
        is LogoutReason.InvalidState,
        LogoutReason.Biometrics.NoLongerSupported,
            -> true

        LogoutReason.Timeout,
        LogoutReason.InvalidGrant,
        LogoutReason.RefreshForbidden,
        LogoutReason.RefreshUnauthorized,
        LogoutReason.Biometrics.Lockout,
            -> false
    }
}
