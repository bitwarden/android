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
     * known to belong to the active user. Otherwise no user's credentials are sent. There is
     * deliberately no default so that every caller has to choose.
     *
     * Note: a refresh that is not authenticated replaces whatever config is stored, including a
     * config that was fetched as the user, so user- and organization-targeted values fall back to
     * their defaults until the next authenticated fetch. Only `NetworkConfigManagerImpl` can
     * currently reach a refresh as an authenticated fetch.
     *
     * Possible future improvements, if another caller starts to refresh the config:
     * - Record how the stored config was fetched and do not let an unauthenticated fetch replace a
     *   config that was fetched as the user.
     * - Remove the unused `FeatureFlagManager.getFeatureFlag(key, forceRefresh)` overload, which
     *   is the only other path that can trigger a refresh in the app.
     */
    suspend fun getServerConfig(
        forceRefresh: Boolean,
        isAuthenticated: Boolean,
    ): ServerConfig?
}
