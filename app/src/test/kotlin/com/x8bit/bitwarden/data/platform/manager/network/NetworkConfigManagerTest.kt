package com.x8bit.bitwarden.data.platform.manager.network

import com.bitwarden.core.data.manager.dispatcher.DispatcherManager
import com.bitwarden.core.data.manager.dispatcher.FakeDispatcherManager
import com.bitwarden.core.data.util.advanceTimeByAndRunCurrent
import com.bitwarden.data.repository.ServerConfigRepository
import com.bitwarden.data.repository.model.Environment
import com.bitwarden.network.BitwardenServiceClient
import com.x8bit.bitwarden.data.auth.repository.AuthRepository
import com.x8bit.bitwarden.data.auth.repository.model.AuthState
import com.x8bit.bitwarden.data.auth.repository.model.UserState
import com.x8bit.bitwarden.data.platform.repository.EnvironmentRepository
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.just
import io.mockk.mockk
import io.mockk.runs
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test

@OptIn(ExperimentalCoroutinesApi::class)
class NetworkConfigManagerTest {

    private val testDispatcher = UnconfinedTestDispatcher()
    private val dispatcherManager: DispatcherManager = FakeDispatcherManager(
        unconfined = testDispatcher,
    )
    private val mutableAuthStateFlow = MutableStateFlow<AuthState>(AuthState.Uninitialized)
    private val mutableUserStateFlow = MutableStateFlow<UserState?>(null)
    private val mutableEnvironmentStateFlow = MutableStateFlow<Environment>(Environment.Prod.Us)

    private val authRepository: AuthRepository = mockk {
        every { authStateFlow } returns mutableAuthStateFlow
        every { userStateFlow } returns mutableUserStateFlow
    }
    private val environmentRepository: EnvironmentRepository = mockk {
        every { environmentStateFlow } returns mutableEnvironmentStateFlow
    }
    private val serverConfigRepository: ServerConfigRepository = mockk {
        coEvery { getServerConfig(forceRefresh = true, isAuthenticated = any()) } returns null
    }
    private val mockBitwardenServiceClient: BitwardenServiceClient = mockk {
        every { setRefreshTokenProvider(any()) } just runs
    }

    private lateinit var networkConfigManager: NetworkConfigManager

    @BeforeEach
    fun setUp() {
        networkConfigManager = NetworkConfigManagerImpl(
            authRepository = authRepository,
            environmentRepository = environmentRepository,
            serverConfigRepository = serverConfigRepository,
            bitwardenServiceClient = mockBitwardenServiceClient,
            dispatcherManager = dispatcherManager,
        )
    }

    @Test
    fun `with no active user the config should be fetched without credentials`() {
        mutableEnvironmentStateFlow.value = Environment.Prod.Eu
        testDispatcher.advanceTimeByAndRunCurrent(delayTimeMillis = 500L)

        coVerify(exactly = 1) {
            serverConfigRepository.getServerConfig(forceRefresh = true, isAuthenticated = false)
        }
        coVerify(exactly = 0) {
            serverConfigRepository.getServerConfig(forceRefresh = true, isAuthenticated = true)
        }
    }

    @Test
    fun `when the selected environment is the active user's the config should be authenticated`() {
        mutableUserStateFlow.value = userStateWith(environment = Environment.Prod.Us)
        testDispatcher.advanceTimeByAndRunCurrent(delayTimeMillis = 500L)

        coVerify(exactly = 1) {
            serverConfigRepository.getServerConfig(forceRefresh = true, isAuthenticated = true)
        }
    }

    @Suppress("MaxLineLength")
    @Test
    fun `when the selected environment is not the active user's the config should not be authenticated`() {
        // Choosing a server for another account while a user on a different server is active.
        mutableUserStateFlow.value = userStateWith(environment = Environment.Prod.Us)
        mutableEnvironmentStateFlow.value = Environment.Prod.Eu
        testDispatcher.advanceTimeByAndRunCurrent(delayTimeMillis = 500L)

        coVerify(exactly = 1) {
            serverConfigRepository.getServerConfig(forceRefresh = true, isAuthenticated = false)
        }
        coVerify(exactly = 0) {
            serverConfigRepository.getServerConfig(forceRefresh = true, isAuthenticated = true)
        }
    }

    @Suppress("MaxLineLength")
    @Test
    fun `when the environment returns to the active user's the config should be authenticated again`() {
        mutableUserStateFlow.value = userStateWith(environment = Environment.Prod.Us)
        mutableEnvironmentStateFlow.value = Environment.Prod.Eu
        testDispatcher.advanceTimeByAndRunCurrent(delayTimeMillis = 500L)
        mutableEnvironmentStateFlow.value = Environment.Prod.Us
        testDispatcher.advanceTimeByAndRunCurrent(delayTimeMillis = 500L)

        coVerify(exactly = 1) {
            serverConfigRepository.getServerConfig(forceRefresh = true, isAuthenticated = true)
        }
    }

    @Suppress("MaxLineLength")
    @Test
    fun `switching to a user on another server should end with an authenticated fetch`() {
        mutableUserStateFlow.value = userStateWith(userId = "userA", environment = Environment.Prod.Us)
        testDispatcher.advanceTimeByAndRunCurrent(delayTimeMillis = 500L)
        // The active user changes first, and the selected environment follows shortly after.
        mutableUserStateFlow.value = userStateWith(userId = "userB", environment = Environment.Prod.Eu)
        mutableEnvironmentStateFlow.value = Environment.Prod.Eu
        testDispatcher.advanceTimeByAndRunCurrent(delayTimeMillis = 500L)

        coVerify(exactly = 2) {
            serverConfigRepository.getServerConfig(forceRefresh = true, isAuthenticated = true)
        }
    }

    private fun userStateWith(
        userId: String = "userId",
        environment: Environment,
    ): UserState = mockk {
        every { activeAccount } returns mockk {
            every { this@mockk.userId } returns userId
            every { this@mockk.environment } returns environment
        }
    }
}
