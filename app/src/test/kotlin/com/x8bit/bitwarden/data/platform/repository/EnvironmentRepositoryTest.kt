package com.x8bit.bitwarden.data.platform.repository

import app.cash.turbine.test
import com.bitwarden.api.base.ClientCertificate
import com.bitwarden.core.data.manager.dispatcher.DispatcherManager
import com.bitwarden.core.data.manager.dispatcher.FakeDispatcherManager
import com.bitwarden.core.data.util.asFailure
import com.bitwarden.core.data.util.asSuccess
import com.bitwarden.data.datasource.disk.model.EnvironmentUrlDataJson
import com.bitwarden.data.repository.model.Environment
import com.bitwarden.data.repository.util.toEnvironmentUrls
import com.x8bit.bitwarden.data.auth.datasource.disk.model.AccountJson
import com.x8bit.bitwarden.data.auth.datasource.disk.model.UserStateJson
import com.x8bit.bitwarden.data.auth.datasource.disk.util.FakeAuthDiskSource
import com.x8bit.bitwarden.data.platform.datasource.disk.FakeEnvironmentDiskSource
import com.x8bit.bitwarden.data.platform.datasource.disk.model.MutualTlsCertificate
import com.x8bit.bitwarden.data.platform.datasource.sdk.EnvironmentSdkSource
import com.x8bit.bitwarden.data.platform.datasource.sdk.model.SdkValidateClientSettingsResult
import com.x8bit.bitwarden.data.platform.manager.CertificateManager
import com.x8bit.bitwarden.data.platform.manager.model.ValidateClientSettingsResult
import com.x8bit.bitwarden.data.platform.manager.util.toClientCertificateOrNull
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import io.mockk.mockkStatic
import io.mockk.unmockkStatic
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test

class EnvironmentRepositoryTest {

    private val dispatcherManager: DispatcherManager = FakeDispatcherManager()

    private val fakeEnvironmentDiskSource = FakeEnvironmentDiskSource()
    private val fakeAuthDiskSource = FakeAuthDiskSource()
    private val mockEnvironmentSdkSource = mockk<EnvironmentSdkSource>()
    private val mockCertificateManager = mockk<CertificateManager>()

    private val repository: EnvironmentRepository = EnvironmentRepositoryImpl(
        environmentDiskSource = fakeEnvironmentDiskSource,
        environmentSdkSource = mockEnvironmentSdkSource,
        authDiskSource = fakeAuthDiskSource,
        certificateManager = mockCertificateManager,
        dispatcherManager = dispatcherManager,
    )

    @BeforeEach
    fun setUp() {
        mockkStatic(
            EnvironmentUrlDataJson::toEnvironmentUrls,
            MutualTlsCertificate::toClientCertificateOrNull,
        )
    }

    @AfterEach
    fun tearDown() {
        unmockkStatic(
            EnvironmentUrlDataJson::toEnvironmentUrls,
            MutualTlsCertificate::toClientCertificateOrNull,
        )
    }

    @Test
    fun `after initialize changes to the active user should update the environment if necessary`() {
        assertEquals(
            Environment.Prod.Us,
            repository.environment,
        )
        assertEquals(
            null,
            fakeEnvironmentDiskSource.preAuthEnvironmentUrlData,
        )

        repository.initialize()

        // Updating the environment for the active user to a non-null value triggers an update
        // in the saved environment.
        fakeAuthDiskSource.userState = getMockUserState(
            environmentForActiveUser = EnvironmentUrlDataJson.DEFAULT_EU,
        )
        assertEquals(
            Environment.Prod.Eu,
            repository.environment,
        )
        assertEquals(
            EnvironmentUrlDataJson.DEFAULT_EU,
            fakeEnvironmentDiskSource.preAuthEnvironmentUrlData,
        )

        // Updating the environment for the active user to a null value leaves the current
        // environment unchanged.
        fakeAuthDiskSource.userState = getMockUserState(
            environmentForActiveUser = null,
        )
        assertEquals(
            Environment.Prod.Eu,
            repository.environment,
        )
        assertEquals(
            EnvironmentUrlDataJson.DEFAULT_EU,
            fakeEnvironmentDiskSource.preAuthEnvironmentUrlData,
        )
    }

    @Test
    fun `environment should pull from and update EnvironmentDiskSource`() {
        val environmentUrlDataJson = mockk<EnvironmentUrlDataJson>()
        val environment = mockk<Environment> {
            every { environmentUrlData } returns environmentUrlDataJson
        }
        every { environmentUrlDataJson.toEnvironmentUrls() } returns environment

        // The repository exposes a non-null default value when the disk source is empty
        assertNull(fakeEnvironmentDiskSource.preAuthEnvironmentUrlData)
        assertEquals(
            Environment.Prod.Us,
            repository.environment,
        )

        // Updating the repository updates the disk source
        repository.environment = environment
        assertEquals(
            environmentUrlDataJson,
            fakeEnvironmentDiskSource.preAuthEnvironmentUrlData,
        )

        // Updating the disk source updates the repository
        fakeEnvironmentDiskSource.preAuthEnvironmentUrlData = null
        assertEquals(
            Environment.Prod.Us,
            repository.environment,
        )
        fakeEnvironmentDiskSource.preAuthEnvironmentUrlData = environmentUrlDataJson
        assertEquals(
            environment,
            repository.environment,
        )
    }

    @Test
    fun `environmentStateFow should react to changes in environment`() = runTest {
        val environmentUrlDataJson = mockk<EnvironmentUrlDataJson>()
        val environment = mockk<Environment> {
            every { environmentUrlData } returns environmentUrlDataJson
            every { type } returns Environment.Type.US
        }
        every { environmentUrlDataJson.toEnvironmentUrls() } returns environment

        repository.environmentStateFlow.test {
            // The initial values of the Flow and the property are in sync
            assertEquals(
                Environment.Prod.Us,
                repository.environment,
            )
            assertEquals(
                Environment.Prod.Us,
                awaitItem(),
            )

            // Updating the property causes a flow emissions
            repository.environment = environment
            assertEquals(environment, awaitItem())
        }
    }

    @Test
    fun `loadEnvironmentForEmail should update the environment`() = runTest {
        val environmentUrlDataJson = mockk<EnvironmentUrlDataJson>()
        val environment = mockk<Environment> {
            every { environmentUrlData } returns environmentUrlDataJson
        }
        every { environmentUrlDataJson.toEnvironmentUrls() } returns environment

        fakeEnvironmentDiskSource.storePreAuthEnvironmentUrlDataForEmail(
            userEmail = EMAIL,
            environmentUrlDataJson,
        )

        repository.loadEnvironmentForEmail(userEmail = EMAIL)

        assertEquals(
            environment,
            repository.environment,
        )
    }

    @Test
    fun `loadEnvironmentForEmail returns false on fail`() = runTest {
        val result = repository.loadEnvironmentForEmail(userEmail = EMAIL)
        assertFalse(result)
    }

    @Test
    fun `saveCurrentEnvironmentForEmail should save the environment`() = runTest {
        val environmentUrlDataJson = mockk<EnvironmentUrlDataJson>()
        val environment = mockk<Environment> {
            every { environmentUrlData } returns environmentUrlDataJson
        }
        every { environmentUrlDataJson.toEnvironmentUrls() } returns environment

        repository.environment = Environment.Prod.Eu
        fakeEnvironmentDiskSource.storePreAuthEnvironmentUrlDataForEmail(
            userEmail = EMAIL,
            environmentUrlDataJson,
        )

        repository.saveCurrentEnvironmentForEmail(userEmail = EMAIL)

        assertEquals(
            Environment.Prod.Eu.environmentUrlData,
            fakeEnvironmentDiskSource
                .getPreAuthEnvironmentUrlDataForEmail(
                    userEmail = EMAIL,
                ),
        )
    }

    @Suppress("MaxLineLength")
    @Test
    fun `validateClientSettings without a keyUri should validate without a client certificate and return Success`() =
        runTest {
            val environmentUrlData = ENVIRONMENT_URL_DATA.copy(keyUri = null)
            coEvery {
                mockEnvironmentSdkSource.validateClientSettings(
                    clientCertificate = null,
                    environmentUrlData = environmentUrlData,
                )
            } returns SdkValidateClientSettingsResult.Success.asSuccess()

            assertEquals(
                ValidateClientSettingsResult.Success,
                repository.validateClientSettings(environmentUrlData = environmentUrlData),
            )
            coVerify(exactly = 0) { mockCertificateManager.getMutualTlsCertificate(keyUri = any()) }
        }

    @Suppress("MaxLineLength")
    @Test
    fun `validateClientSettings with a keyUri should validate with the client certificate and return Success`() =
        runTest {
            val clientCertificate = setupMockClientCertificate()
            coEvery {
                mockEnvironmentSdkSource.validateClientSettings(
                    clientCertificate = clientCertificate,
                    environmentUrlData = ENVIRONMENT_URL_DATA,
                )
            } returns SdkValidateClientSettingsResult.Success.asSuccess()

            assertEquals(
                ValidateClientSettingsResult.Success,
                repository.validateClientSettings(environmentUrlData = ENVIRONMENT_URL_DATA),
            )
            coVerify(exactly = 1) {
                mockEnvironmentSdkSource.validateClientSettings(
                    clientCertificate = clientCertificate,
                    environmentUrlData = ENVIRONMENT_URL_DATA,
                )
            }
        }

    @Suppress("MaxLineLength")
    @Test
    fun `validateClientSettings should return CertificateUnavailable when the certificate cannot be loaded`() =
        runTest {
            coEvery {
                mockCertificateManager.getMutualTlsCertificate(keyUri = KEY_URI)
            } returns null

            assertEquals(
                ValidateClientSettingsResult.Error.CertificateUnavailable,
                repository.validateClientSettings(environmentUrlData = ENVIRONMENT_URL_DATA),
            )
            coVerify(exactly = 0) {
                mockEnvironmentSdkSource.validateClientSettings(
                    clientCertificate = any(),
                    environmentUrlData = any(),
                )
            }
        }

    @Suppress("MaxLineLength")
    @Test
    fun `validateClientSettings should return CertificateUnavailable when the certificate cannot be converted`() =
        runTest {
            val mutualTlsCertificate = mockk<MutualTlsCertificate> {
                every { toClientCertificateOrNull() } returns null
            }
            coEvery {
                mockCertificateManager.getMutualTlsCertificate(keyUri = KEY_URI)
            } returns mutualTlsCertificate

            assertEquals(
                ValidateClientSettingsResult.Error.CertificateUnavailable,
                repository.validateClientSettings(environmentUrlData = ENVIRONMENT_URL_DATA),
            )
            coVerify(exactly = 0) {
                mockEnvironmentSdkSource.validateClientSettings(
                    clientCertificate = any(),
                    environmentUrlData = any(),
                )
            }
        }

    @Suppress("MaxLineLength")
    @Test
    fun `validateClientSettings should return UnsupportedCertificate when the SDK rejects the client certificate`() =
        runTest {
            val clientCertificate = setupMockClientCertificate()
            val throwable = IllegalStateException("unsupported certificate")
            coEvery {
                mockEnvironmentSdkSource.validateClientSettings(
                    clientCertificate = clientCertificate,
                    environmentUrlData = ENVIRONMENT_URL_DATA,
                )
            } returns SdkValidateClientSettingsResult.Error
                .ClientCertificate(throwable = throwable)
                .asSuccess()

            assertEquals(
                ValidateClientSettingsResult.Error.UnsupportedCertificate(throwable = throwable),
                repository.validateClientSettings(environmentUrlData = ENVIRONMENT_URL_DATA),
            )
        }

    @Test
    fun `validateClientSettings should return InvalidUrls when the SDK rejects a URL`() = runTest {
        val environmentUrlData = ENVIRONMENT_URL_DATA.copy(keyUri = null)
        val throwable = IllegalStateException("invalid URL")
        coEvery {
            mockEnvironmentSdkSource.validateClientSettings(
                clientCertificate = null,
                environmentUrlData = environmentUrlData,
            )
        } returns SdkValidateClientSettingsResult.Error
            .InvalidUrl(throwable = throwable)
            .asSuccess()

        assertEquals(
            ValidateClientSettingsResult.Error.InvalidUrls(throwable = throwable),
            repository.validateClientSettings(environmentUrlData = environmentUrlData),
        )
    }

    @Test
    fun `validateClientSettings should return Other when the SDK call fails`() = runTest {
        val environmentUrlData = ENVIRONMENT_URL_DATA.copy(keyUri = null)
        val throwable = IllegalStateException("Fail!")
        coEvery {
            mockEnvironmentSdkSource.validateClientSettings(
                clientCertificate = null,
                environmentUrlData = environmentUrlData,
            )
        } returns throwable.asFailure()

        assertEquals(
            ValidateClientSettingsResult.Error.Other(throwable = throwable),
            repository.validateClientSettings(environmentUrlData = environmentUrlData),
        )
    }

    private fun setupMockClientCertificate(): ClientCertificate {
        val clientCertificate = mockk<ClientCertificate>()
        val mutualTlsCertificate = mockk<MutualTlsCertificate> {
            every { toClientCertificateOrNull() } returns clientCertificate
        }
        coEvery {
            mockCertificateManager.getMutualTlsCertificate(keyUri = KEY_URI)
        } returns mutualTlsCertificate
        return clientCertificate
    }

    private fun getMockUserState(
        environmentForActiveUser: EnvironmentUrlDataJson?,
    ): UserStateJson =
        UserStateJson(
            activeUserId = "activeUserId",
            accounts = mapOf(
                "activeUserId" to AccountJson(
                    profile = mockk(),
                    tokens = mockk(),
                    settings = AccountJson.Settings(
                        environmentUrlData = environmentForActiveUser,
                    ),
                ),
            ),
        )
}

private const val EMAIL = "email@example.com"
private const val KEY_URI = "cert://ANDROID_KEY_STORE/mockAlias"
private val ENVIRONMENT_URL_DATA = EnvironmentUrlDataJson(
    base = "https://example.com",
    keyUri = KEY_URI,
)
