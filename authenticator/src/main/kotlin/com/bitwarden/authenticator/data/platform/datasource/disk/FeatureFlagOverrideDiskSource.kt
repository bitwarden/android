package com.bitwarden.authenticator.data.platform.datasource.disk

import com.bitwarden.core.data.manager.model.FlagKey

/**
 * Disk data source for saved feature flag overrides.
 */
interface FeatureFlagOverrideDiskSource {

    /**
     * Save a feature flag [FlagKey] to disk.
     */
    fun <T : Any> saveFeatureFlag(key: FlagKey<T>, value: T)

    /**
     * Get a feature flag value based on the associated [FlagKey] from disk.
     */
    fun <T : Any> getFeatureFlag(key: FlagKey<T>): T?

    /**
     * Remove the saved feature flag override for the associated [FlagKey], if one exists.
     */
    fun <T : Any> clearFeatureFlag(key: FlagKey<T>)
}
