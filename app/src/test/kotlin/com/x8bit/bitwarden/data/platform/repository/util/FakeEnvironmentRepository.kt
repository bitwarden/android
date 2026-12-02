package com.x8bit.bitwarden.data.platform.repository.util

import com.bitwarden.data.datasource.disk.model.EnvironmentUrlDataJson
import com.bitwarden.data.repository.model.Environment
import com.x8bit.bitwarden.data.platform.manager.model.ValidateClientSettingsResult
import com.x8bit.bitwarden.data.platform.repository.EnvironmentRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * A faked implementation of [EnvironmentRepository] based on in-memory caching.
 */
class FakeEnvironmentRepository : EnvironmentRepository {

    /**
     * The result returned by [validateClientSettings].
     */
    var validateClientSettingsResult: ValidateClientSettingsResult =
        ValidateClientSettingsResult.Success

    /**
     * The [EnvironmentUrlDataJson] passed to each [validateClientSettings] call, in order.
     */
    val validateClientSettingsCalls: MutableList<EnvironmentUrlDataJson> = mutableListOf()

    override fun initialize() = Unit

    override var environment: Environment
        get() = mutableEnvironmentStateFlow.value
        set(value) {
            mutableEnvironmentStateFlow.value = value
        }
    override val environmentStateFlow: StateFlow<Environment>
        get() = mutableEnvironmentStateFlow.asStateFlow()

    override fun saveCurrentEnvironmentForEmail(userEmail: String) = Unit

    override fun loadEnvironmentForEmail(userEmail: String): Boolean = true

    override suspend fun validateClientSettings(
        environmentUrlData: EnvironmentUrlDataJson,
    ): ValidateClientSettingsResult {
        validateClientSettingsCalls.add(environmentUrlData)
        return validateClientSettingsResult
    }

    private val mutableEnvironmentStateFlow = MutableStateFlow<Environment>(Environment.Prod.Us)
}
