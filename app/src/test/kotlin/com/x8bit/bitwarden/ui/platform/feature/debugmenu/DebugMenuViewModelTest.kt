package com.x8bit.bitwarden.ui.platform.feature.debugmenu

import app.cash.turbine.test
import com.bitwarden.core.data.manager.model.FlagKey
import com.bitwarden.core.data.util.assertCoroutineThrows
import com.bitwarden.ui.platform.base.BaseViewModelTest
import com.x8bit.bitwarden.data.auth.repository.AuthRepository
import com.x8bit.bitwarden.data.autofill.capture.manager.AutofillCaptureManager
import com.x8bit.bitwarden.data.platform.manager.CookieAcquisitionRequestManager
import com.x8bit.bitwarden.data.platform.manager.FeatureFlagManager
import com.x8bit.bitwarden.data.platform.manager.LogsManager
import com.x8bit.bitwarden.data.platform.manager.log.SettingsLogManager
import com.x8bit.bitwarden.data.platform.manager.model.CookieAcquisitionRequest
import com.x8bit.bitwarden.data.platform.repository.DebugMenuRepository
import com.x8bit.bitwarden.data.platform.repository.util.FakeEnvironmentRepository
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.just
import io.mockk.mockk
import io.mockk.runs
import io.mockk.verify
import kotlinx.collections.immutable.ImmutableMap
import kotlinx.collections.immutable.toImmutableMap
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

class DebugMenuViewModelTest : BaseViewModelTest() {

    private val mockFeatureFlagManager = mockk<FeatureFlagManager>(relaxed = true) {
        every { getFeatureFlagFlow<Boolean>(any()) } returns flowOf(true)
    }

    private val mockAuthRepository = mockk<AuthRepository>(relaxed = true) {
        every { hasPendingAccountAddition = true } just runs
    }

    private val mockDebugMenuRepository = mockk<DebugMenuRepository>(relaxed = true) {
        coEvery { resetFeatureFlagOverrides() } just runs
        every { updateFeatureFlag<Boolean>(any(), any()) } just runs
        every { resetOnboardingStatusForCurrentUser() } just runs
        every { resetAccessibilityDisclaimer() } just runs
        every {
            modifyStateToShowOnboardingCarousel(userStateUpdateTrigger = any())
        } answers {
            // invokes the passed in lambda, allowing verification in tests.
            firstArg<() -> Unit>().invoke()
        }
    }

    private val logsManager = mockk<LogsManager> {
        every { trackNonFatalException(throwable = any()) } just runs
    }
    private val settingsLogManager = mockk<SettingsLogManager> {
        every { data } returns "settingsLogData"
    }

    private val mockCookieAcquisitionRequestManager =
        mockk<CookieAcquisitionRequestManager> {
            every { setPendingCookieAcquisition(data = any()) } just runs
        }

    private val fakeEnvironmentRepository = FakeEnvironmentRepository()

    private val mutableIsAutofillCaptureEnabledStateFlow = MutableStateFlow(false)
    private val mockAutofillCaptureManager = mockk<AutofillCaptureManager> {
        every { isCaptureSupported } returns true
        every { isCaptureEnabledStateFlow } returns mutableIsAutofillCaptureEnabledStateFlow
        every { setCaptureEnabled(isEnabled = any()) } just runs
    }

    @Test
    fun `initial state should be correct`() {
        val viewModel = createViewModel()
        assertEquals(viewModel.stateFlow.value, DEFAULT_STATE)
    }

    @Test
    fun `handleMainTypeOptionClick should update the main option state`() {
        val viewModel = createViewModel()
        assertEquals(viewModel.stateFlow.value, DEFAULT_STATE)
        viewModel.trySendAction(
            DebugMenuAction.MainTypeOptionClick(DebugMenuState.MainTypeOption.OPTIONS),
        )
        assertEquals(
            viewModel.stateFlow.value,
            DEFAULT_STATE.copy(mainTypeOption = DebugMenuState.MainTypeOption.OPTIONS),
        )
    }

    @Test
    fun `handleUpdateFeatureFlag should update the feature flag`() {
        val viewModel = createViewModel()
        assertEquals(viewModel.stateFlow.value, DEFAULT_STATE)
        viewModel.trySendAction(
            DebugMenuAction.Internal.UpdateFeatureFlagMap(UPDATED_MAP_VALUE),
        )
        assertEquals(
            viewModel.stateFlow.value,
            DEFAULT_STATE.copy(featureFlags = UPDATED_MAP_VALUE),
        )
    }

    @Test
    fun `handleResetFeatureFlagValues should reset the feature flag values`() = runTest {
        val viewModel = createViewModel()
        viewModel.trySendAction(DebugMenuAction.ResetFeatureFlagValues)
        coVerify(exactly = 1) { mockDebugMenuRepository.resetFeatureFlagOverrides() }
    }

    @Test
    fun `handleNavigateBack should send NavigateBack event`() = runTest {
        val viewModel = createViewModel()
        viewModel.trySendAction(DebugMenuAction.NavigateBack)
        viewModel.eventFlow.test {
            assertEquals(DebugMenuEvent.NavigateBack, awaitItem())
        }
    }

    @Test
    fun `GenerateCrashClick should throw an IllegalStateException`() {
        val viewModel = createViewModel()
        assertCoroutineThrows<IllegalStateException> {
            viewModel.trySendAction(DebugMenuAction.GenerateCrashClick)
        }
    }

    @Test
    fun `GenerateErrorReportClick should log an IllegalStateException`() {
        val viewModel = createViewModel()
        viewModel.trySendAction(DebugMenuAction.GenerateErrorReportClick)
        verify(exactly = 1) {
            logsManager.trackNonFatalException(throwable = any())
        }
    }

    @Test
    fun `handleUpdateFeatureFlag should update the feature flag via the repository`() {
        val viewModel = createViewModel()
        viewModel.trySendAction(DebugMenuAction.UpdateFeatureFlag(FlagKey.DummyBoolean, false))
        verify(exactly = 1) {
            mockDebugMenuRepository.updateFeatureFlag(FlagKey.DummyBoolean, false)
        }
    }

    @Test
    fun `handleResetOnboardingStatus should reset the onboarding status`() {
        val viewModel = createViewModel()
        viewModel.trySendAction(DebugMenuAction.RestartOnboarding)
        verify(exactly = 1) { mockDebugMenuRepository.resetOnboardingStatusForCurrentUser() }
    }

    @Suppress("MaxLineLength")
    @Test
    fun `handleResetOnboardingCarousel should reset the onboarding carousel and update user state pending account action`() {
        val viewModel = createViewModel()
        viewModel.trySendAction(DebugMenuAction.RestartOnboardingCarousel)
        verify(exactly = 1) {
            mockDebugMenuRepository.modifyStateToShowOnboardingCarousel(any())
            mockAuthRepository.hasPendingAccountAddition = true
        }
    }

    @Test
    fun `ResetAccessibilityDisclaimer should call repository to reset values`() {
        val viewModel = createViewModel()
        viewModel.trySendAction(DebugMenuAction.ResetAccessibilityDisclaimer)
        verify(exactly = 1) {
            mockDebugMenuRepository.resetAccessibilityDisclaimer()
        }
    }

    @Test
    fun `handleResetCoachMarkTourStatuses should call repository to reset values`() {
        val viewModel = createViewModel()
        viewModel.trySendAction(DebugMenuAction.ResetCoachMarkTourStatuses)
        verify(exactly = 1) {
            mockDebugMenuRepository.resetCoachMarkTourStatuses()
        }
    }

    @Test
    fun `ClearSsoCookies should call clearSsoCookies on DebugMenuRepository`() {
        val viewModel = createViewModel()
        viewModel.trySendAction(DebugMenuAction.ClearSsoCookies)
        verify(exactly = 1) {
            mockDebugMenuRepository.clearSsoCookies()
        }
    }

    @Suppress("MaxLineLength")
    @Test
    fun `ResetPremiumUpgradeBanner should call resetPremiumUpgradeBannerDismiss on DebugMenuRepository`() {
        val viewModel = createViewModel()
        viewModel.trySendAction(DebugMenuAction.ResetPremiumUpgradeBanner)
        verify(exactly = 1) {
            mockDebugMenuRepository.resetPremiumUpgradeBannerDismiss()
        }
    }

    @Test
    fun `ShowUpgradedToPremiumCard should call showUpgradedToPremiumCard on DebugMenuRepository`() {
        val viewModel = createViewModel()
        viewModel.trySendAction(DebugMenuAction.ShowUpgradedToPremiumCard)
        verify(exactly = 1) {
            mockDebugMenuRepository.showUpgradedToPremiumCard()
        }
    }

    @Test
    fun `TriggerCookieAcquisition should set pending cookie acquisition`() =
        runTest {
            val viewModel = createViewModel()
            viewModel.trySendAction(DebugMenuAction.TriggerCookieAcquisition)
            verify(exactly = 1) {
                mockCookieAcquisitionRequestManager.setPendingCookieAcquisition(
                    data = CookieAcquisitionRequest(
                        hostname = "https://vault.bitwarden.com",
                    ),
                )
            }
            viewModel.eventFlow.test { expectNoEvents() }
        }

    @Test
    fun `ShareSettingsClick should emit ShareText with the settings log data`() = runTest {
        val viewModel = createViewModel()

        viewModel.eventFlow.test {
            viewModel.trySendAction(DebugMenuAction.ShareSettingsClick)
            assertEquals(
                DebugMenuEvent.ShareText(text = "settingsLogData"),
                awaitItem(),
            )
        }
    }

    @Test
    fun `AutofillCaptureToggle should call setCaptureEnabled on AutofillCaptureManager`() {
        val viewModel = createViewModel()

        viewModel.trySendAction(DebugMenuAction.AutofillCaptureToggle(isEnabled = true))

        verify(exactly = 1) { mockAutofillCaptureManager.setCaptureEnabled(isEnabled = true) }
    }

    @Test
    fun `isCaptureEnabledStateFlow updates should update isAutofillCaptureEnabled`() {
        val viewModel = createViewModel()

        mutableIsAutofillCaptureEnabledStateFlow.value = true

        assertEquals(
            DEFAULT_STATE.copy(isAutofillCaptureEnabled = true),
            viewModel.stateFlow.value,
        )
    }

    private fun createViewModel(): DebugMenuViewModel = DebugMenuViewModel(
        featureFlagManager = mockFeatureFlagManager,
        debugMenuRepository = mockDebugMenuRepository,
        authRepository = mockAuthRepository,
        logsManager = logsManager,
        settingsLogManager = settingsLogManager,
        cookieAcquisitionRequestManager = mockCookieAcquisitionRequestManager,
        environmentRepository = fakeEnvironmentRepository,
        autofillCaptureManager = mockAutofillCaptureManager,
    )
}

private val DEFAULT_MAP_VALUE: ImmutableMap<FlagKey<Any>, Any> = FlagKey
    .activePasswordManagerFlags
    .associateWith { true }
    .toImmutableMap()

private val UPDATED_MAP_VALUE: ImmutableMap<FlagKey<Any>, Any> = FlagKey
    .activePasswordManagerFlags
    .associateWith { false }
    .toImmutableMap()

private val DEFAULT_STATE = DebugMenuState(
    featureFlags = DEFAULT_MAP_VALUE,
    mainTypeOption = DebugMenuState.MainTypeOption.FLAGS,
    isAutofillCaptureSupported = true,
    isAutofillCaptureEnabled = false,
)
