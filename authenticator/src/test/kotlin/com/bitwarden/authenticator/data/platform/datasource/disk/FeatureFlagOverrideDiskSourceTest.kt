package com.bitwarden.authenticator.data.platform.datasource.disk

import androidx.core.content.edit
import com.bitwarden.core.data.manager.model.FlagKey
import com.bitwarden.data.datasource.disk.base.FakeSharedPreferences
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class FeatureFlagOverrideDiskSourceTest {
    private val fakeSharedPreferences = FakeSharedPreferences()

    private val featureFlagOverrideDiskSource = FeatureFlagOverrideDiskSourceImpl(
        sharedPreferences = fakeSharedPreferences,
    )

    @Test
    fun `call to save feature flag should update SharedPreferences for booleans`() {
        val key = FlagKey.DummyBoolean
        assertFalse(
            fakeSharedPreferences.getBoolean(
                "$BASE_STORAGE_PREFIX${key.keyName}",
                false,
            ),
        )
        val value = true
        featureFlagOverrideDiskSource.saveFeatureFlag(key, value)
        assertTrue(
            fakeSharedPreferences.getBoolean(
                "$BASE_STORAGE_PREFIX${key.keyName}",
                false,
            ),
        )
    }

    @Test
    fun `call to get feature flag should return correct value for booleans`() {
        val key = FlagKey.DummyBoolean
        fakeSharedPreferences.edit {
            putBoolean("$BASE_STORAGE_PREFIX${key.keyName}", true)
        }

        val actual = featureFlagOverrideDiskSource.getFeatureFlag(key)
        assertTrue(actual!!)
    }

    @Test
    fun `call to save feature flag should update SharedPreferences for strings`() {
        val key = FlagKey.DummyString
        assertNull(
            fakeSharedPreferences.getString(
                "$BASE_STORAGE_PREFIX${key.keyName}",
                null,
            ),
        )
        val expectedValue = "string"
        featureFlagOverrideDiskSource.saveFeatureFlag(key, expectedValue)
        assertEquals(
            fakeSharedPreferences.getString(
                "$BASE_STORAGE_PREFIX${key.keyName}",
                null,
            ),
            expectedValue,
        )
    }

    @Test
    fun `call to get feature flag should return correct value for strings`() {
        val key = FlagKey.DummyString
        assertNull(featureFlagOverrideDiskSource.getFeatureFlag(key))
        val expectedValue = "string"
        fakeSharedPreferences.edit {
            putString("$BASE_STORAGE_PREFIX${key.keyName}", expectedValue)
        }

        val actual = featureFlagOverrideDiskSource.getFeatureFlag(key)
        assertEquals(actual, expectedValue)
    }

    @Test
    fun `call to save feature flag should update SharedPreferences for ints`() {
        val key = FlagKey.DummyInt
        assertEquals(
            fakeSharedPreferences.getInt(
                "$BASE_STORAGE_PREFIX${key.keyName}",
                0,
            ),
            0,
        )
        val expectedValue = 1
        featureFlagOverrideDiskSource.saveFeatureFlag(key, expectedValue)
        assertEquals(
            fakeSharedPreferences.getInt(
                "$BASE_STORAGE_PREFIX${key.keyName}",
                0,
            ),
            expectedValue,
        )
    }

    @Test
    fun `call to get feature flag should return correct value for ints`() {
        val key = FlagKey.DummyInt
        assertNull(featureFlagOverrideDiskSource.getFeatureFlag(key))
        val expectedValue = 1
        fakeSharedPreferences.edit {
            putInt("$BASE_STORAGE_PREFIX${key.keyName}", expectedValue)
        }

        val actual = featureFlagOverrideDiskSource.getFeatureFlag(key)
        assertEquals(actual, expectedValue)
    }
    @Test
    fun `call to clear feature flag should remove the saved boolean value`() {
        val key = FlagKey.DummyBoolean
        featureFlagOverrideDiskSource.saveFeatureFlag(key, true)

        featureFlagOverrideDiskSource.clearFeatureFlag(key)

        assertFalse(fakeSharedPreferences.contains("$BASE_STORAGE_PREFIX${key.keyName}"))
        assertNull(featureFlagOverrideDiskSource.getFeatureFlag(key))
    }

    @Test
    fun `call to clear feature flag should remove the saved string value`() {
        val key = FlagKey.DummyString
        featureFlagOverrideDiskSource.saveFeatureFlag(key, "string")

        featureFlagOverrideDiskSource.clearFeatureFlag(key)

        assertFalse(fakeSharedPreferences.contains("$BASE_STORAGE_PREFIX${key.keyName}"))
        assertNull(featureFlagOverrideDiskSource.getFeatureFlag(key))
    }

    @Test
    fun `call to clear feature flag should remove the saved int value`() {
        val key = FlagKey.DummyInt
        featureFlagOverrideDiskSource.saveFeatureFlag(key, 1)

        featureFlagOverrideDiskSource.clearFeatureFlag(key)

        assertFalse(fakeSharedPreferences.contains("$BASE_STORAGE_PREFIX${key.keyName}"))
        assertNull(featureFlagOverrideDiskSource.getFeatureFlag(key))
    }
}

private const val BASE_STORAGE_PREFIX = "bwPreferencesStorage:"
