package com.bitwarden.data.repository

import com.bitwarden.data.datasource.disk.model.ServerConfig
import kotlinx.coroutines.flow.StateFlow

/**
 * Provides an API for observing the server config state.
 */
interface ServerConfigRepository {

    /**
     * Emits updates that track [ServerConfig].
     */
    val serverConfigStateFlow: StateFlow<ServerConfig?>

    /**
     * Gets the state [ServerConfig]. If needed or forced by [forceRefresh],
     * updates the values using server side data.
     *
     * When [isAuthenticated] is `true` the update is requested as the active user, so the server
     * can tailor the config to them. This must only be used when the selected environment is
     * known to belong to the active user. Otherwise (the default) no user's credentials are sent.
     */
    suspend fun getServerConfig(
        forceRefresh: Boolean,
        isAuthenticated: Boolean = false,
    ): ServerConfig?
}
