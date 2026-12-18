package com.x8bit.bitwarden.data.platform.manager

import com.bitwarden.core.data.manager.model.FlagKey
import com.x8bit.bitwarden.data.platform.repository.DebugMenuRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine

/**
 * The [FeatureFlagManager] implementation for the debug menu. This manager uses the
 * values returned from the [debugMenuRepository] if they are available. otherwise it will use
 * the default [FeatureFlagManager].
 */
class DebugMenuFeatureFlagManagerImpl(
    private val defaultFeatureFlagManager: FeatureFlagManager,
    private val debugMenuRepository: DebugMenuRepository,
) : FeatureFlagManager by defaultFeatureFlagManager {

    override val sdkFeatureFlags: Map<String, Boolean>
        get() = defaultFeatureFlagManager
            .sdkFeatureFlags
            .mapValues { (keyName, defaultValue) ->
                FlagKey
                    .activePasswordManagerFlags
                    .firstOrNull { it.keyName == keyName }
                    ?.let { debugMenuRepository.getFeatureFlag(it) as? Boolean }
                    ?: defaultValue
            }

    override fun <T : Any> getFeatureFlagFlow(key: FlagKey<T>): Flow<T> =
        combine(
            debugMenuRepository.featureFlagOverridesUpdatedFlow,
            defaultFeatureFlagManager.getFeatureFlagFlow(key = key),
        ) { _, defaultValue ->
            debugMenuRepository.getFeatureFlag(key) ?: defaultValue
        }

    override suspend fun <T : Any> getFeatureFlag(key: FlagKey<T>, forceRefresh: Boolean): T {
        return debugMenuRepository
            .getFeatureFlag(key)
            ?: defaultFeatureFlagManager.getFeatureFlag(key = key, forceRefresh = forceRefresh)
    }

    override fun <T : Any> getFeatureFlag(key: FlagKey<T>): T {
        return debugMenuRepository
            .getFeatureFlag(key)
            ?: defaultFeatureFlagManager.getFeatureFlag(key = key)
    }
}
