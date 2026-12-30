package com.bitwarden.authenticator.data.platform.repository

import app.cash.turbine.test
import com.bitwarden.authenticator.data.platform.datasource.disk.SettingsDiskSource
import com.bitwarden.authenticator.data.platform.manager.lock.model.AppTimeout
import com.bitwarden.authenticator.ui.platform.feature.settings.data.model.DefaultSaveOption
import com.bitwarden.core.data.manager.dispatcher.FakeDispatcherManager
import com.bitwarden.core.data.repository.util.bufferedMutableSharedFlow
import com.bitwarden.ui.platform.feature.settings.appearance.model.AppTheme
import io.mockk.every
import io.mockk.just
import io.mockk.mockk
import io.mockk.runs
import io.mockk.verify
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class SettingsRepositoryTest {

    private val mutableAppTimeoutInMinutesFlow = MutableStateFlow<Int?>(null)
    private val mutableDynamicColorsFlow = bufferedMutableSharedFlow<Boolean?>()
    private val mutableShowNextCodeFlow = bufferedMutableSharedFlow<Boolean?>()
    private val mutableIconLoadingDisabledFlow = bufferedMutableSharedFlow<Boolean?>()
    private val settingsDiskSource: SettingsDiskSource = mockk {
        // The repository eagerly shares these flows when it is constructed.
        every { getAlertThresholdSeconds() } returns 7
        every { getAlertThresholdSecondsFlow() } returns emptyFlow()
        every { appTheme } returns AppTheme.DEFAULT
        every { appThemeFlow } returns emptyFlow()
        every { isDynamicColorsEnabled } returns null
        every { isDynamicColorsEnabledFlow } returns mutableDynamicColorsFlow
        every { hasSeenWelcomeTutorial } returns false
        every { hasSeenWelcomeTutorialFlow } returns emptyFlow()
        every { getScreenCaptureAllowed() } returns null
        every { getScreenCaptureAllowedFlow() } returns emptyFlow()
        every { isCrashLoggingEnabled } returns null
        every { isCrashLoggingEnabledFlow } returns emptyFlow()
        every { isShowNextCodeEnabled } returns null
        every { isShowNextCodeEnabledFlow } returns mutableShowNextCodeFlow
        every { isIconLoadingDisabled } returns null
        every { isIconLoadingDisabledFlow } returns mutableIconLoadingDisabledFlow
        every { appTimeoutInMinutesFlow } returns mutableAppTimeoutInMinutesFlow
        every { appTimeoutInMinutes } answers { mutableAppTimeoutInMinutesFlow.value }
    }

    private val settingsRepository: SettingsRepository = SettingsRepositoryImpl(
        settingsDiskSource = settingsDiskSource,
        flightRecorderManager = mockk(),
        dispatcherManager = FakeDispatcherManager(),
    )

    @Test
    fun `hasUserDismissedDownloadBitwardenCard should return false when disk source is null`() {
        every { settingsDiskSource.hasUserDismissedDownloadBitwardenCard } returns null
        assertFalse(settingsRepository.hasUserDismissedDownloadBitwardenCard)
    }

    @Test
    fun `hasUserDismissedDownloadBitwardenCard should return false when disk source is false`() {
        every { settingsDiskSource.hasUserDismissedDownloadBitwardenCard } returns false
        assertFalse(settingsRepository.hasUserDismissedDownloadBitwardenCard)
    }

    @Test
    fun `hasUserDismissedDownloadBitwardenCard should return true when disk source is true`() {
        every { settingsDiskSource.hasUserDismissedDownloadBitwardenCard } returns true
        assertTrue(settingsRepository.hasUserDismissedDownloadBitwardenCard)
    }

    @Test
    fun `hasUserDismissedSyncWithBitwardenCard should return false when disk source is null`() {
        every { settingsDiskSource.hasUserDismissedSyncWithBitwardenCard } returns null
        assertFalse(settingsRepository.hasUserDismissedSyncWithBitwardenCard)
    }

    @Test
    fun `hasUserDismissedSyncWithBitwardenCard should return false when disk source is false`() {
        every { settingsDiskSource.hasUserDismissedSyncWithBitwardenCard } returns false
        assertFalse(settingsRepository.hasUserDismissedSyncWithBitwardenCard)
    }

    @Test
    fun `hasUserDismissedSyncWithBitwardenCard should return true when disk source is true`() {
        every { settingsDiskSource.hasUserDismissedSyncWithBitwardenCard } returns true
        assertTrue(settingsRepository.hasUserDismissedSyncWithBitwardenCard)
    }

    @Test
    fun `hasUserDismissedSyncWithBitwardenCard set should set disk source`() {
        every { settingsDiskSource.hasUserDismissedSyncWithBitwardenCard = true } just runs
        settingsRepository.hasUserDismissedSyncWithBitwardenCard = true
        verify { settingsRepository.hasUserDismissedSyncWithBitwardenCard = true }
    }

    @Test
    fun `defaultSaveOption should pull from and update SettingsDiskSource`() {
        // Reading from repository should read from disk source:
        every { settingsDiskSource.defaultSaveOption } returns DefaultSaveOption.NONE
        assertEquals(
            DefaultSaveOption.NONE,
            settingsRepository.defaultSaveOption,
        )
        verify { settingsDiskSource.defaultSaveOption }

        // Writing to repository should write to disk source:
        every { settingsDiskSource.defaultSaveOption = DefaultSaveOption.BITWARDEN_APP } just runs
        settingsRepository.defaultSaveOption = DefaultSaveOption.BITWARDEN_APP
        verify { settingsDiskSource.defaultSaveOption = DefaultSaveOption.BITWARDEN_APP }
    }

    @Test
    fun `defaultSaveOptionFlow should match SettingsDiskSource`() = runTest {
        // Reading from repository should read from disk source:
        val expectedOptions = listOf(
            DefaultSaveOption.NONE,
            DefaultSaveOption.LOCAL,
            DefaultSaveOption.BITWARDEN_APP,
            DefaultSaveOption.NONE,
        )
        every { settingsDiskSource.defaultSaveOptionFlow } returns flow {
            expectedOptions.forEach { emit(it) }
        }

        settingsRepository.defaultSaveOptionFlow.test {
            expectedOptions.forEach {
                assertEquals(it, awaitItem())
            }
            awaitComplete()
        }
    }

    @Test
    fun `isDynamicColorsEnabled should pull from and update SettingsDiskSource`() {
        // Reading from repository should read from disk source:
        every { settingsDiskSource.isDynamicColorsEnabled } returns null
        assertFalse(settingsRepository.isDynamicColorsEnabled)
        verify { settingsDiskSource.isDynamicColorsEnabled }

        // Writing to repository should write to disk source:
        every { settingsDiskSource.isDynamicColorsEnabled = true } just runs
        settingsRepository.isDynamicColorsEnabled = true
        verify { settingsDiskSource.isDynamicColorsEnabled = true }
    }

    @Test
    fun `isDynamicColorsEnabledFlow should match SettingsDiskSource`() = runTest {
        settingsRepository.isDynamicColorsEnabledFlow.test {
            assertFalse(awaitItem())
            mutableDynamicColorsFlow.emit(true)
            assertTrue(awaitItem())
            mutableDynamicColorsFlow.emit(false)
            assertFalse(awaitItem())
            expectNoEvents()
        }
    }

    @Test
    fun `appTimeoutState should pull from and update SettingsDiskSource`() {
        // Reading from repository should read from disk source:
        assertEquals(AppTimeout.Never, settingsRepository.appTimeoutState)
        verify { settingsDiskSource.appTimeoutInMinutes }

        // Writing to repository should write to disk source:
        every { settingsDiskSource.appTimeoutInMinutes = 5 } just runs
        settingsRepository.appTimeoutState = AppTimeout.FiveMinutes
        verify { settingsDiskSource.appTimeoutInMinutes = 5 }
    }

    @Test
    fun `appTimeoutStateFlow should match SettingsDiskSource`() = runTest {
        settingsRepository.appTimeoutStateFlow.test {
            assertEquals(AppTimeout.Never, awaitItem())
            mutableAppTimeoutInMinutesFlow.emit(1)
            assertEquals(AppTimeout.OneMinute, awaitItem())
            mutableAppTimeoutInMinutesFlow.emit(240)
            assertEquals(AppTimeout.FourHours, awaitItem())
            expectNoEvents()
        }
    }

    @Test
    fun `isShowNextCodeEnabled should default to false when disk source returns null`() {
        every { settingsDiskSource.isShowNextCodeEnabled } returns null
        assertFalse(settingsRepository.isShowNextCodeEnabled)
    }

    @Test
    fun `isShowNextCodeEnabled should return disk source value when set`() {
        every { settingsDiskSource.isShowNextCodeEnabled } returns true
        assertTrue(settingsRepository.isShowNextCodeEnabled)
    }

    @Test
    fun `isShowNextCodeEnabled setter should write to disk source`() {
        every { settingsDiskSource.isShowNextCodeEnabled = true } just runs
        settingsRepository.isShowNextCodeEnabled = true
        verify { settingsDiskSource.isShowNextCodeEnabled = true }
    }

    @Test
    fun `isShowNextCodeEnabledFlow should map null to false and emit updates`() = runTest {
        every { settingsDiskSource.isShowNextCodeEnabled } returns null

        settingsRepository.isShowNextCodeEnabledFlow.test {
            assertFalse(awaitItem())
            mutableShowNextCodeFlow.emit(true)
            assertTrue(awaitItem())
            mutableShowNextCodeFlow.emit(false)
            assertFalse(awaitItem())
            expectNoEvents()
        }
    }

    @Test
    fun `isIconLoadingDisabled should default to false when disk source returns null`() {
        every { settingsDiskSource.isIconLoadingDisabled } returns null
        assertFalse(settingsRepository.isIconLoadingDisabled)
    }

    @Test
    fun `isIconLoadingDisabled should return disk source value when set`() {
        every { settingsDiskSource.isIconLoadingDisabled } returns true
        assertTrue(settingsRepository.isIconLoadingDisabled)
    }

    @Test
    fun `isIconLoadingDisabled setter should write to disk source`() {
        every { settingsDiskSource.isIconLoadingDisabled = true } just runs
        settingsRepository.isIconLoadingDisabled = true
        verify { settingsDiskSource.isIconLoadingDisabled = true }
    }

    @Test
    fun `isIconLoadingDisabledFlow should map null to false and emit updates`() = runTest {
        every { settingsDiskSource.isIconLoadingDisabled } returns null

        settingsRepository.isIconLoadingDisabledFlow.test {
            assertFalse(awaitItem())
            mutableIconLoadingDisabledFlow.emit(true)
            assertTrue(awaitItem())
            mutableIconLoadingDisabledFlow.emit(false)
            assertFalse(awaitItem())
            expectNoEvents()
        }
    }

    @Test
    fun `previouslySyncedBitwardenAccountIds should pull from and update SettingsDiskSource`() {
        // Reading from repository should read from disk source:
        every { settingsDiskSource.previouslySyncedBitwardenAccountIds } returns emptySet()
        assertEquals(
            emptySet<String>(),
            settingsRepository.previouslySyncedBitwardenAccountIds,
        )
        verify { settingsDiskSource.previouslySyncedBitwardenAccountIds }

        // Writing to repository should write to disk source:
        every {
            settingsDiskSource.previouslySyncedBitwardenAccountIds = setOf("1", "2", "3")
        } just runs
        settingsRepository.previouslySyncedBitwardenAccountIds = setOf("1", "2", "3")
        verify { settingsDiskSource.previouslySyncedBitwardenAccountIds = setOf("1", "2", "3") }
    }
}
