package com.x8bit.bitwarden.data.platform.repository

import com.bitwarden.data.datasource.disk.model.EnvironmentUrlDataJson
import com.bitwarden.data.repository.model.Environment
import com.x8bit.bitwarden.data.platform.manager.model.ValidateClientSettingsResult
import kotlinx.coroutines.flow.StateFlow

/**
 * Provides an API for observing and modifying environment state.
 */
interface EnvironmentRepository {
    /**
     * The currently set environment.
     */
    var environment: Environment

    /**
     * Emits updates that track [environment].
     */
    val environmentStateFlow: StateFlow<Environment>

    /**
     * Initializes the [EnvironmentRepository].
     */
    fun initialize()

    /**
     * Stores the current environment for the given [userEmail].
     */
    fun saveCurrentEnvironmentForEmail(userEmail: String)

    /**
     * Loads the environment for the given [userEmail].
     * returns boolean indicates if the load was successful
     */
    fun loadEnvironmentForEmail(userEmail: String): Boolean

    /**
     * Validates that the [environmentUrlData] is valid for an mTLS configuration.
     */
    suspend fun validateClientSettings(
        environmentUrlData: EnvironmentUrlDataJson,
    ): ValidateClientSettingsResult
}
