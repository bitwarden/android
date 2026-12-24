package com.bitwarden.authenticator.data.platform.repository

import app.cash.turbine.test
import com.bitwarden.authenticator.data.platform.datasource.disk.FeatureFlagOverrideDiskSource
import com.bitwarden.core.data.manager.model.FlagKey
import io.mockk.every
import io.mockk.just
import io.mockk.mockk
import io.mockk.verify
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Assertions
import org.junit.jupiter.api.Test

class DebugMenuRepositoryTest {
    private val mockFeatureFlagOverrideDiskSource =
        mockk<FeatureFlagOverrideDiskSource> {
            every { getFeatureFlag(FlagKey.DummyBoolean) } returns true
            every { getFeatureFlag(FlagKey.DummyString) } returns TEST_STRING_VALUE
            every { getFeatureFlag(FlagKey.DummyInt) } returns TEST_INT_VALUE
            every { saveFeatureFlag(any(), any()) } just io.mockk.runs
            every { clearFeatureFlag<Any>(any()) } just io.mockk.runs
        }

    private val debugMenuRepository =
        DebugMenuRepositoryImpl(
            featureFlagOverrideDiskSource = mockFeatureFlagOverrideDiskSource,
        )

    @Test
    fun `updateFeatureFlag should save the feature flag to disk`() {
        debugMenuRepository.updateFeatureFlag(
            FlagKey.DummyBoolean,
            true,
        )
        verify(exactly = 1) {
            mockFeatureFlagOverrideDiskSource.saveFeatureFlag(
                FlagKey.DummyBoolean,
                true,
            )
        }
    }

    @Test
    fun `updateFeatureFlag should cause the feature flag overrides updated flow to emit`() =
        runTest {
            debugMenuRepository.updateFeatureFlag(
                FlagKey.DummyBoolean,
                true,
            )
            debugMenuRepository.featureFlagOverridesUpdatedFlow.test {
                awaitItem() // initial value on subscription
                awaitItem()
                cancel()
            }
        }

    @Test
    fun `getFeatureFlag should return the feature flag boolean value from disk`() {
        Assertions.assertTrue(debugMenuRepository.getFeatureFlag(FlagKey.DummyBoolean)!!)
    }

    @Test
    fun `getFeatureFlag should return the feature flag string value from disk`() {
        Assertions.assertEquals(
            TEST_STRING_VALUE,
            debugMenuRepository.getFeatureFlag(FlagKey.DummyString),
        )
    }

    @Test
    fun `getFeatureFlag should return the feature flag int value from disk`() {
        Assertions.assertEquals(
            TEST_INT_VALUE,
            debugMenuRepository.getFeatureFlag(FlagKey.DummyInt),
        )
    }

    @Test
    fun `getFeatureFlag should return null if the feature flag does not exist in disk`() {
        every { mockFeatureFlagOverrideDiskSource.getFeatureFlag<Boolean>(any()) } returns null
        Assertions.assertNull(debugMenuRepository.getFeatureFlag(FlagKey.DummyBoolean))
    }

    @Test
    fun `resetFeatureFlagOverrides should clear the override of every active flag`() {
        debugMenuRepository.resetFeatureFlagOverrides()

        FlagKey.activeAuthenticatorFlags.forEach { flagKey ->
            verify(exactly = 1) { mockFeatureFlagOverrideDiskSource.clearFeatureFlag(flagKey) }
        }
        verify(exactly = 0) {
            mockFeatureFlagOverrideDiskSource.saveFeatureFlag<Any>(any(), any())
        }
    }

    @Test
    fun `resetFeatureFlagOverrides should emit the overrides updated flow once`() = runTest {
        debugMenuRepository.featureFlagOverridesUpdatedFlow.test {
            awaitItem() // initial value on subscription

            debugMenuRepository.resetFeatureFlagOverrides()

            awaitItem()
            expectNoEvents()
        }
    }
}

private const val TEST_STRING_VALUE = "test"
private const val TEST_INT_VALUE = 100
