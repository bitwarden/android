package com.x8bit.bitwarden.data.platform.manager.sdk

import com.bitwarden.core.ClientManagedTokens
import com.bitwarden.core.ClientSettings
import com.bitwarden.core.StateBridgeForeignImpl
import com.bitwarden.sdk.Repositories
import com.bitwarden.sdk.ServerCommunicationConfigRepository

/**
 * Creates and manages sdk repositories.
 */
interface SdkRepositoryFactory {
    /**
     * Creates a [StateBridgeForeignImpl] for use with the Bitwarden SDK.
     */
    fun getStateBridge(userId: String): StateBridgeForeignImpl

    /**
     * Retrieves or creates a [Repositories] for use with the Bitwarden SDK.
     */
    fun getRepositories(userId: String?): Repositories

    /**
     * Retrieves or creates a [ClientManagedTokens] for use with the Bitwarden SDK.
     */
    fun getClientManagedTokens(
        userId: String?,
        accessToken: String?,
    ): ClientManagedTokens

    /**
     * Retrieves or creates a [ClientSettings] for use with the Bitwarden SDK.
     *
     * When the given [userId] belongs to a known account, the settings use that account's own
     * environment, which is not affected by the environment currently selected (ex: when choosing
     * a server for another account). Otherwise the currently selected environment is used.
     */
    fun getClientSettings(userId: String?): ClientSettings

    /**
     * Retrieves or creates a [ServerCommunicationConfigRepository] for use with the Bitwarden SDK.
     */
    fun getServerCommunicationConfigRepository(): ServerCommunicationConfigRepository
}
