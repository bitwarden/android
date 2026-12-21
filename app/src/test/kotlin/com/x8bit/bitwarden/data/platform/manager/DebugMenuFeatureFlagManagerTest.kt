package com.x8bit.bitwarden.data.platform.manager

import app.cash.turbine.test
import com.bitwarden.core.data.manager.model.FlagKey
import com.bitwarden.core.data.repository.util.bufferedMutableSharedFlow
import com.x8bit.bitwarden.data.platform.repository.DebugMenuRepository
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.just
import io.mockk.mockk
import io.mockk.runs
import io.mockk.verify
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class DebugMenuFeatureFlagManagerTest {

    private val mutableDefaultFlagFlow = MutableStateFlow(false)
    private val mockFeatureFlagManager = mockk<FeatureFlagManager>(relaxed = true) {
        every { getFeatureFlag<Boolean>(any()) } returns true
        every { getFeatureFlagFlow(FlagKey.DummyBoolean) } returns mutableDefaultFlagFlow
    }

    private val mutableOverridesUpdateFlow = bufferedMutableSharedFlow<Unit>()
    private val mockDebugMenuRepository = mockk<DebugMenuRepository>(relaxed = true) {
        every { updateFeatureFlag(any(), any()) } just runs
        every { featureFlagOverridesUpdatedFlow } returns mutableOverridesUpdateFlow
    }

    private val debugMenuFeatureFlagManager = DebugMenuFeatureFlagManagerImpl(
        defaultFeatureFlagManager = mockFeatureFlagManager,
        debugMenuRepository = mockDebugMenuRepository,
    )

    @Test
    fun `If value exists in repository return that value for requested FlagKey`() {
        val flagKey = FlagKey.DummyBoolean
        val expectedValue = true
        every { mockDebugMenuRepository.getFeatureFlag(flagKey) } returns expectedValue

        assertTrue(debugMenuFeatureFlagManager.getFeatureFlag(flagKey))

        verify(exactly = 0) { mockFeatureFlagManager.getFeatureFlag(flagKey) }
    }

    @Test
    fun `If value does not exist in repository return that value from the default manager`() {
        val flagKey = FlagKey.DummyBoolean

        every { mockDebugMenuRepository.getFeatureFlag(flagKey) } returns null

        assertTrue(debugMenuFeatureFlagManager.getFeatureFlag(flagKey))

        verify(exactly = 1) { mockFeatureFlagManager.getFeatureFlag(flagKey) }
    }

    @Suppress("MaxLineLength")
    @Test
    fun `get feature flag with force refresh will call the default manager to use as the fallback value`() =
        runTest {
            val flagKey = FlagKey.DummyBoolean
            val expectedValue = true

            coEvery {
                mockFeatureFlagManager.getFeatureFlag(key = flagKey, forceRefresh = true)
            } returns expectedValue
            every { mockDebugMenuRepository.getFeatureFlag(flagKey) } returns null

            assertTrue(
                debugMenuFeatureFlagManager.getFeatureFlag(
                    key = flagKey,
                    forceRefresh = true,
                ),
            )

            coVerify(exactly = 1) {
                mockFeatureFlagManager.getFeatureFlag(
                    key = flagKey,
                    forceRefresh = true,
                )
            }
        }

    @Test
    fun `when repository update flow emits, the feature flag flow will refresh to the value`() =
        runTest {
            val flagKey = FlagKey.DummyBoolean
            every { mockDebugMenuRepository.getFeatureFlag(flagKey) } returns null

            debugMenuFeatureFlagManager.getFeatureFlagFlow(flagKey).test {
                mutableOverridesUpdateFlow.emit(Unit)
                assertEquals(false, awaitItem())

                every { mockDebugMenuRepository.getFeatureFlag(flagKey) } returns true
                mutableOverridesUpdateFlow.emit(Unit)
                assertEquals(true, awaitItem())
            }
        }

    @Test
    fun `sdkFeatureFlags should apply debug overrides to matching flag keys`() {
        every { mockFeatureFlagManager.sdkFeatureFlags } returns mapOf(
            "enableCipherKeyEncryption" to true,
            "p384-passkeys" to false,
            "p521-passkeys" to false,
            "ml-dsa-passkeys" to false,
        )
        every { mockDebugMenuRepository.getFeatureFlag(FlagKey.P384Passkeys) } returns true
        every { mockDebugMenuRepository.getFeatureFlag(FlagKey.P521Passkeys) } returns true
        every { mockDebugMenuRepository.getFeatureFlag(FlagKey.MlDsaPasskeys) } returns true

        assertEquals(
            mapOf(
                "enableCipherKeyEncryption" to true,
                "p384-passkeys" to true,
                "p521-passkeys" to true,
                "ml-dsa-passkeys" to true,
            ),
            debugMenuFeatureFlagManager.sdkFeatureFlags,
        )
    }

    @Test
    fun `sdkFeatureFlags should use the default values when there is no debug override`() {
        val defaultFlags = mapOf(
            "enableCipherKeyEncryption" to true,
            "p384-passkeys" to true,
            "p521-passkeys" to true,
            "ml-dsa-passkeys" to true,
        )
        every { mockFeatureFlagManager.sdkFeatureFlags } returns defaultFlags
        every { mockDebugMenuRepository.getFeatureFlag(FlagKey.P384Passkeys) } returns null
        every { mockDebugMenuRepository.getFeatureFlag(FlagKey.P521Passkeys) } returns null
        every { mockDebugMenuRepository.getFeatureFlag(FlagKey.MlDsaPasskeys) } returns null

        assertEquals(defaultFlags, debugMenuFeatureFlagManager.sdkFeatureFlags)
    }

    @Suppress("MaxLineLength")
    @Test
    fun `when repository update flow emits the flow will refresh to the value from default manager if repo returns null`() =
        runTest {
            val flagKey = FlagKey.DummyBoolean
            every { mockDebugMenuRepository.getFeatureFlag(flagKey) } returns true

            debugMenuFeatureFlagManager.getFeatureFlagFlow(flagKey).test {
                mutableOverridesUpdateFlow.emit(Unit)
                assertEquals(true, awaitItem())

                every { mockDebugMenuRepository.getFeatureFlag(flagKey) } returns null
                mutableOverridesUpdateFlow.emit(Unit)
                assertEquals(false, awaitItem())
            }
        }

    @Test
    fun `default flow emission should update the flag flow when there is no override`() =
        runTest {
            val flagKey = FlagKey.DummyBoolean
            every { mockDebugMenuRepository.getFeatureFlag(flagKey) } returns null

            debugMenuFeatureFlagManager.getFeatureFlagFlow(flagKey).test {
                mutableOverridesUpdateFlow.emit(Unit)
                assertEquals(false, awaitItem())

                mutableDefaultFlagFlow.value = true
                assertEquals(true, awaitItem())
            }
        }

    @Test
    fun `default flow emission should not replace an existing override value`() =
        runTest {
            val flagKey = FlagKey.DummyBoolean
            every { mockDebugMenuRepository.getFeatureFlag(flagKey) } returns false
            mutableDefaultFlagFlow.value = true

            debugMenuFeatureFlagManager.getFeatureFlagFlow(flagKey).test {
                mutableOverridesUpdateFlow.emit(Unit)
                assertEquals(false, awaitItem())

                mutableDefaultFlagFlow.value = false
                assertEquals(false, awaitItem())

                mutableDefaultFlagFlow.value = true
                assertEquals(false, awaitItem())
            }
        }
}
