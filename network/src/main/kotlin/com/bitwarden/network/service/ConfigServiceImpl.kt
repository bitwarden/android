package com.bitwarden.network.service

import com.bitwarden.network.api.AuthenticatedConfigApi
import com.bitwarden.network.api.UnauthenticatedConfigApi
import com.bitwarden.network.model.ConfigResponseJson
import com.bitwarden.network.util.toResult

/**
 * Default implementation of [ConfigService] for querying app configurations.
 */
internal class ConfigServiceImpl(
    private val unauthenticatedConfigApi: UnauthenticatedConfigApi,
    private val authenticatedConfigApi: AuthenticatedConfigApi,
) : ConfigService {
    override suspend fun getUnauthenticatedConfig(): Result<ConfigResponseJson> =
        unauthenticatedConfigApi.getConfig().toResult()

    override suspend fun getAuthenticatedConfig(): Result<ConfigResponseJson> =
        authenticatedConfigApi.getConfig().toResult()
}
