package com.x8bit.bitwarden.ui.platform.feature.overlaynav

import app.cash.turbine.test
import com.bitwarden.core.data.manager.biometrics.BiometricsSupportManager
import com.bitwarden.core.data.repository.util.bufferedMutableSharedFlow
import com.bitwarden.ui.platform.base.BaseViewModelTest
import com.x8bit.bitwarden.data.auth.repository.AuthRepository
import com.x8bit.bitwarden.data.auth.repository.model.UserState
import com.x8bit.bitwarden.data.platform.manager.CookieAcquisitionRequestManager
import com.x8bit.bitwarden.data.platform.manager.model.CookieAcquisitionRequest
import com.x8bit.bitwarden.data.platform.manager.network.NetworkPermissionManager
import com.x8bit.bitwarden.data.platform.repository.SettingsRepository
import com.x8bit.bitwarden.data.vault.repository.VaultRepository
import io.mockk.every
import io.mockk.just
import io.mockk.mockk
import io.mockk.runs
import io.mockk.verify
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

class OverlayNavViewModelTest : BaseViewModelTest() {
    private val mutableAccessibilityDisclaimerFlow = MutableStateFlow(true)
    private val mutableShouldOfferBiometricsRestoreFlow = MutableStateFlow(false)
    private var biometricsEnabledForUser = false
    private val settingsRepository: SettingsRepository = mockk {
        every { hasShownAccessibilityDisclaimerFlow } returns mutableAccessibilityDisclaimerFlow
        every {
            shouldOfferBiometricsRestoreFlow
        } returns mutableShouldOfferBiometricsRestoreFlow
        every { isUnlockWithBiometricsEnabled } answers { biometricsEnabledForUser }
        every { clearShouldOfferBiometricsRestore() } just runs
    }
    private val mutableUserStateFlow = MutableStateFlow<UserState?>(UNLOCKED_USER_STATE)
    private val authRepository: AuthRepository = mockk {
        every { userStateFlow } returns mutableUserStateFlow
    }
    private var biometricsSupportedByDevice = true
    private val biometricsSupportManager: BiometricsSupportManager = mockk {
        every {
            isBiometricsSupported(isDeviceCredentialAllowed = false)
        } answers { biometricsSupportedByDevice }
    }
    private val mutableLocalNetworkAccessFlow = MutableStateFlow(false)
    private val networkPermissionManager: NetworkPermissionManager = mockk {
        every { isLocalNetworkAccessRequiredStateFlow } returns mutableLocalNetworkAccessFlow
    }
    private val mutableCookieAcquisitionFlow = MutableStateFlow<CookieAcquisitionRequest?>(null)
    private val cookieAcquisitionRequestManager: CookieAcquisitionRequestManager = mockk {
        every { cookieAcquisitionRequestFlow } returns mutableCookieAcquisitionFlow
    }
    private val mutableShouldRotateBiometricKeyFlow = bufferedMutableSharedFlow<Unit>()
    private val vaultRepository: VaultRepository = mockk {
        every { shouldRotateBiometricKey } returns mutableShouldRotateBiometricKeyFlow
    }

    @Suppress("MaxLineLength")
    @Test
    fun `when accessibility disclaimer flow is false should emit NavigateToAccessibilityDisclosure`() =
        runTest {
            val viewModel = createViewModel()
            viewModel.eventFlow.test {
                expectNoEvents()
                mutableAccessibilityDisclaimerFlow.value = false
                assertEquals(OverlayNavEvent.NavigateToAccessibilityDisclosure, awaitItem())
            }
        }

    @Test
    fun `when local network access flow is true should emit NavigateToLocalNetworkAccess`() =
        runTest {
            val viewModel = createViewModel()
            viewModel.eventFlow.test {
                expectNoEvents()
                mutableLocalNetworkAccessFlow.value = true
                assertEquals(OverlayNavEvent.NavigateToLocalNetworkAccess, awaitItem())
            }
        }

    @Test
    fun `when a cookie acquisition request is ready should emit NavigateToCookieAcquisition`() =
        runTest {
            val viewModel = createViewModel()
            viewModel.eventFlow.test {
                expectNoEvents()
                mutableCookieAcquisitionFlow.value = CookieAcquisitionRequest(
                    hostname = "vault.bitwarden.com",
                )
                assertEquals(OverlayNavEvent.NavigateToCookieAcquisition, awaitItem())
            }
        }

    @Test
    fun `when the biometric key should be rotated should emit NavigateToUpdateBiometrics`() =
        runTest {
            val viewModel = createViewModel()
            viewModel.eventFlow.test {
                expectNoEvents()
                mutableShouldRotateBiometricKeyFlow.tryEmit(Unit)
                assertEquals(OverlayNavEvent.NavigateToUpdateBiometrics, awaitItem())
            }
        }

    @Test
    fun `when the vault unlocks with a pending restore offer should open update biometrics`() =
        runTest {
            mutableUserStateFlow.value = LOCKED_USER_STATE
            mutableShouldOfferBiometricsRestoreFlow.value = true
            val viewModel = createViewModel()
            viewModel.eventFlow.test {
                expectNoEvents()
                mutableUserStateFlow.value = UNLOCKED_USER_STATE
                assertEquals(OverlayNavEvent.NavigateToUpdateBiometrics, awaitItem())
            }
            verify(exactly = 1) { settingsRepository.clearShouldOfferBiometricsRestore() }
        }

    @Test
    fun `when a restore offer becomes pending while unlocked should open update biometrics`() =
        runTest {
            val viewModel = createViewModel()
            viewModel.eventFlow.test {
                expectNoEvents()
                mutableShouldOfferBiometricsRestoreFlow.value = true
                assertEquals(OverlayNavEvent.NavigateToUpdateBiometrics, awaitItem())
            }
            verify(exactly = 1) { settingsRepository.clearShouldOfferBiometricsRestore() }
        }

    @Test
    fun `when the vault is locked with a pending restore offer should not navigate or clear it`() =
        runTest {
            mutableUserStateFlow.value = LOCKED_USER_STATE
            mutableShouldOfferBiometricsRestoreFlow.value = true
            val viewModel = createViewModel()
            viewModel.eventFlow.test {
                expectNoEvents()
            }
            verify(exactly = 0) { settingsRepository.clearShouldOfferBiometricsRestore() }
        }

    @Test
    fun `when there is no pending restore offer should not navigate to update biometrics`() =
        runTest {
            val viewModel = createViewModel()
            viewModel.eventFlow.test {
                expectNoEvents()
            }
            verify(exactly = 0) { settingsRepository.clearShouldOfferBiometricsRestore() }
        }

    @Test
    fun `when biometrics are already on should consume the restore offer without navigating`() =
        runTest {
            biometricsEnabledForUser = true
            val viewModel = createViewModel()
            viewModel.eventFlow.test {
                expectNoEvents()
                mutableShouldOfferBiometricsRestoreFlow.value = true
                expectNoEvents()
            }
            verify(exactly = 1) { settingsRepository.clearShouldOfferBiometricsRestore() }
        }

    @Test
    fun `when biometrics are unsupported should consume the restore offer without navigating`() =
        runTest {
            biometricsSupportedByDevice = false
            val viewModel = createViewModel()
            viewModel.eventFlow.test {
                expectNoEvents()
                mutableShouldOfferBiometricsRestoreFlow.value = true
                expectNoEvents()
            }
            verify(exactly = 1) { settingsRepository.clearShouldOfferBiometricsRestore() }
        }

    private fun createViewModel(): OverlayNavViewModel = OverlayNavViewModel(
        authRepository = authRepository,
        biometricsSupportManager = biometricsSupportManager,
        cookieAcquisitionRequestManager = cookieAcquisitionRequestManager,
        networkPermissionManager = networkPermissionManager,
        vaultRepository = vaultRepository,
        settingsRepository = settingsRepository,
    )
}

private val UNLOCKED_USER_STATE = UserState(
    activeUserId = "activeUserId",
    accounts = listOf(
        UserState.EMPTY_ACCOUNT.copy(userId = "activeUserId", isVaultUnlocked = true),
    ),
)

private val LOCKED_USER_STATE = UNLOCKED_USER_STATE.copy(
    accounts = listOf(
        UserState.EMPTY_ACCOUNT.copy(userId = "activeUserId", isVaultUnlocked = false),
    ),
)
