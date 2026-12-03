package com.x8bit.bitwarden.data.platform.manager.network

import com.bitwarden.core.data.manager.dispatcher.DispatcherManager
import com.bitwarden.data.repository.ServerConfigRepository
import com.bitwarden.network.BitwardenServiceClient
import com.x8bit.bitwarden.data.auth.repository.AuthRepository
import com.x8bit.bitwarden.data.platform.repository.EnvironmentRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onEach

private const val ENVIRONMENT_DEBOUNCE_TIMEOUT_MS: Long = 500L

/**
 * Primary implementation of [NetworkConfigManager].
 */
class NetworkConfigManagerImpl(
    authRepository: AuthRepository,
    environmentRepository: EnvironmentRepository,
    serverConfigRepository: ServerConfigRepository,
    bitwardenServiceClient: BitwardenServiceClient,
    dispatcherManager: DispatcherManager,
) : NetworkConfigManager {

    private val collectionScope = CoroutineScope(dispatcherManager.unconfined)

    init {
        @OptIn(FlowPreview::class)
        combine(
            environmentRepository.environmentStateFlow,
            authRepository
                .userStateFlow
                .map { userState -> userState?.activeAccount?.let { it.userId to it.environment } }
                .distinctUntilChanged(),
        ) { selectedEnvironment, activeUser ->
            // Only fetch the config as the active user when the selected environment is that
            // user's own. This is not the case before signing in or while choosing a server for
            // another account, where the active user's credentials must not be sent.
            activeUser?.second == selectedEnvironment
        }
            .debounce(timeoutMillis = ENVIRONMENT_DEBOUNCE_TIMEOUT_MS)
            .onEach { isAuthenticated ->
                // This updates the stored service configuration by performing a network request.
                // We debounce it to avoid rapid repeated requests.
                serverConfigRepository.getServerConfig(
                    forceRefresh = true,
                    isAuthenticated = isAuthenticated,
                )
            }
            .launchIn(collectionScope)
        bitwardenServiceClient.setRefreshTokenProvider(authRepository)
    }
}
