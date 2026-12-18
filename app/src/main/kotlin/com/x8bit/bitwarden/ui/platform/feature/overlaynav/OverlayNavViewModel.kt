package com.x8bit.bitwarden.ui.platform.feature.overlaynav

import androidx.lifecycle.viewModelScope
import com.bitwarden.core.data.manager.biometrics.BiometricsSupportManager
import com.bitwarden.ui.platform.base.BaseViewModel
import com.bitwarden.ui.platform.base.DeferredBackgroundEvent
import com.x8bit.bitwarden.data.auth.repository.AuthRepository
import com.x8bit.bitwarden.data.platform.manager.CookieAcquisitionRequestManager
import com.x8bit.bitwarden.data.platform.manager.network.NetworkPermissionManager
import com.x8bit.bitwarden.data.platform.repository.SettingsRepository
import com.x8bit.bitwarden.data.vault.repository.VaultRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.filterNot
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onEach
import javax.inject.Inject

/**
 * Manages the overlay navigation, hosting the root-navigation and any screen that can overlay it.
 */
@HiltViewModel
class OverlayNavViewModel @Inject constructor(
    authRepository: AuthRepository,
    private val biometricsSupportManager: BiometricsSupportManager,
    cookieAcquisitionRequestManager: CookieAcquisitionRequestManager,
    networkPermissionManager: NetworkPermissionManager,
    vaultRepository: VaultRepository,
    private val settingsRepository: SettingsRepository,
) : BaseViewModel<Unit, OverlayNavEvent, OverlayNavAction>(initialState = Unit) {
    init {
        settingsRepository
            .hasShownAccessibilityDisclaimerFlow
            .filterNot { it }
            .map { OverlayNavAction.Internal.AccessibilityDisclosureRequired }
            .onEach(::trySendAction)
            .launchIn(viewModelScope)

        networkPermissionManager
            .isLocalNetworkAccessRequiredStateFlow
            .filter { it }
            .map { OverlayNavAction.Internal.LocalNetworkAccessRequired }
            .onEach(::sendAction)
            .launchIn(viewModelScope)

        cookieAcquisitionRequestManager
            .cookieAcquisitionRequestFlow
            .filterNotNull()
            .map { OverlayNavAction.Internal.CookieAcquisitionReady }
            .onEach(::sendAction)
            .launchIn(viewModelScope)

        vaultRepository
            .shouldRotateBiometricKey
            .map { OverlayNavAction.Internal.RotateBiometricsKey }
            .onEach(::sendAction)
            .launchIn(viewModelScope)

        combine(
            authRepository.userStateFlow.map { it?.activeAccount?.isVaultUnlocked == true },
            settingsRepository.shouldOfferBiometricsRestoreFlow,
        ) { isVaultUnlocked, shouldOfferRestore -> isVaultUnlocked && shouldOfferRestore }
            .distinctUntilChanged()
            .filter { it }
            .map { OverlayNavAction.Internal.BiometricsRestoreOfferReady }
            .onEach(::sendAction)
            .launchIn(viewModelScope)
    }

    override fun handleAction(action: OverlayNavAction) {
        when (action) {
            is OverlayNavAction.Internal -> handleInternal(action)
        }
    }

    private fun handleInternal(action: OverlayNavAction.Internal) {
        when (action) {
            OverlayNavAction.Internal.AccessibilityDisclosureRequired -> {
                handleAccessibilityDisclosureRequired()
            }

            OverlayNavAction.Internal.CookieAcquisitionReady -> handleCookieAcquisitionReady()
            OverlayNavAction.Internal.LocalNetworkAccessRequired -> {
                handleLocalNetworkAccessRequired()
            }

            OverlayNavAction.Internal.RotateBiometricsKey -> handleRotateBiometricsKey()
            OverlayNavAction.Internal.BiometricsRestoreOfferReady -> {
                handleBiometricsRestoreOfferReady()
            }
        }
    }

    private fun handleAccessibilityDisclosureRequired() {
        sendEvent(OverlayNavEvent.NavigateToAccessibilityDisclosure)
    }

    private fun handleCookieAcquisitionReady() {
        sendEvent(OverlayNavEvent.NavigateToCookieAcquisition)
    }

    private fun handleLocalNetworkAccessRequired() {
        sendEvent(OverlayNavEvent.NavigateToLocalNetworkAccess)
    }

    private fun handleRotateBiometricsKey() {
        sendEvent(OverlayNavEvent.NavigateToUpdateBiometrics)
    }

    private fun handleBiometricsRestoreOfferReady() {
        // The offer is consumed up front so the user is asked at most once per logout, no matter
        // how they respond to it.
        settingsRepository.clearShouldOfferBiometricsRestore()
        val canRestoreBiometrics = !settingsRepository.isUnlockWithBiometricsEnabled &&
            biometricsSupportManager.isBiometricsSupported(isDeviceCredentialAllowed = false)
        if (canRestoreBiometrics) {
            sendEvent(OverlayNavEvent.NavigateToUpdateBiometrics)
        }
    }
}

/**
 * Models events for the overlay navigation screen.
 */
sealed class OverlayNavEvent {
    /**
     * Navigate to the Update Biometrics screen.
     */
    data object NavigateToUpdateBiometrics : OverlayNavEvent(), DeferredBackgroundEvent

    /**
     * Navigate to the cookie acquisition screen.
     */
    data object NavigateToCookieAcquisition : OverlayNavEvent(), DeferredBackgroundEvent

    /**
     * Navigate to the local network access screen.
     */
    data object NavigateToLocalNetworkAccess : OverlayNavEvent(), DeferredBackgroundEvent

    /**
     * Navigate to the accessibility disclosure screen.
     */
    data object NavigateToAccessibilityDisclosure : OverlayNavEvent(), DeferredBackgroundEvent
}

/**
 * Models actions for the overlay navigation screen.
 */
sealed class OverlayNavAction {
    /**
     * Internal ViewModel actions.
     */
    sealed class Internal : OverlayNavAction() {

        /**
         * Indicates that the cookie acquisition conditions are met and navigation
         * should proceed.
         */
        data object CookieAcquisitionReady : Internal()

        /**
         * Indicates that the local network access is required.
         */
        data object LocalNetworkAccessRequired : Internal()

        /**
         * Indicates that the accessibility disclosure needs to be displayed.
         */
        data object AccessibilityDisclosureRequired : Internal()

        /**
         * Indicates that Biometrics needs to be re-initialized for key rotation.
         */
        data object RotateBiometricsKey : Internal()

        /**
         * Indicates that the user's vault is unlocked after a logout that removed their biometric
         * key and they should be asked to turn biometrics back on.
         */
        data object BiometricsRestoreOfferReady : Internal()
    }
}
