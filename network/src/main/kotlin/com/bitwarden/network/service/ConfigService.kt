package com.bitwarden.network.service

import com.bitwarden.network.model.ConfigResponseJson

/**
 * Provides an API for querying config endpoints.
 */
interface ConfigService {

    /**
     * Fetch app configuration without sending any user's credentials.
     *
     * This is the call to use whenever the selected environment is not known to belong to the
     * active user (ex: before signing in, or while choosing a server for another account).
     */
    suspend fun getUnauthenticatedConfig(): Result<ConfigResponseJson>

    /**
     * Fetch app configuration as the active user, so that the server can tailor it to them.
     *
     * This must only be used when the selected environment belongs to the active user.
     */
    suspend fun getAuthenticatedConfig(): Result<ConfigResponseJson>
}
