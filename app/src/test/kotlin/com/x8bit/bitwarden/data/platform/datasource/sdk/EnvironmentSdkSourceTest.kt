package com.x8bit.bitwarden.data.platform.datasource.sdk

import com.bitwarden.api.base.ClientCertificate
import com.bitwarden.core.ClientSettings
import com.bitwarden.core.ValidateClientSettingsException
import com.bitwarden.core.data.util.asFailure
import com.bitwarden.core.data.util.asSuccess
import com.bitwarden.data.datasource.disk.model.EnvironmentUrlDataJson
import com.bitwarden.sdk.BitwardenException
import com.bitwarden.sdk.validateClientSettings
import com.x8bit.bitwarden.data.platform.datasource.sdk.model.SdkValidateClientSettingsResult
import com.x8bit.bitwarden.data.platform.manager.SdkClientManager
import com.x8bit.bitwarden.data.platform.manager.sdk.SdkRepositoryFactory
import io.mockk.every
import io.mockk.just
import io.mockk.mockk
import io.mockk.mockkStatic
import io.mockk.runs
import io.mockk.unmockkStatic
import io.mockk.verify
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test

class EnvironmentSdkSourceTest {

    private val clientSettings: ClientSettings = mockk()
    private val sdkClientManager: SdkClientManager = mockk()
    private val sdkRepoFactory: SdkRepositoryFactory = mockk {
        every {
            getClientSettings(environmentUrlData = ENVIRONMENT_URL_DATA)
        } returns clientSettings
    }

    private val environmentSdkSource: EnvironmentSdkSource = EnvironmentSdkSourceImpl(
        sdkClientManager = sdkClientManager,
        sdkRepositoryFactory = sdkRepoFactory,
    )

    @BeforeEach
    fun setup() {
        mockkStatic(::validateClientSettings)
        every { validateClientSettings(settings = any(), clientCertificate = any()) } just runs
    }

    @AfterEach
    fun tearDown() {
        unmockkStatic(::validateClientSettings)
    }

    @Test
    fun `validateClientSettings should return Success when the SDK accepts the settings`() =
        runTest {
            val clientCertificate = mockk<ClientCertificate>()

            val result = environmentSdkSource.validateClientSettings(
                clientCertificate = clientCertificate,
                environmentUrlData = ENVIRONMENT_URL_DATA,
            )

            assertEquals(SdkValidateClientSettingsResult.Success.asSuccess(), result)
            verify(exactly = 1) {
                sdkRepoFactory.getClientSettings(environmentUrlData = ENVIRONMENT_URL_DATA)
                validateClientSettings(
                    settings = clientSettings,
                    clientCertificate = clientCertificate,
                )
            }
        }

    @Test
    fun `validateClientSettings should pass a null certificate through to the SDK`() = runTest {
        val result = environmentSdkSource.validateClientSettings(
            clientCertificate = null,
            environmentUrlData = ENVIRONMENT_URL_DATA,
        )

        assertEquals(SdkValidateClientSettingsResult.Success.asSuccess(), result)
        verify(exactly = 1) {
            validateClientSettings(settings = clientSettings, clientCertificate = null)
        }
    }

    @Test
    fun `validateClientSettings should map ApiUrl errors to InvalidUrl`() = runTest {
        val error = ValidateClientSettingsException.ApiUrl("invalid API URL")
        every {
            validateClientSettings(settings = clientSettings, clientCertificate = null)
        } throws BitwardenException.ValidateClientSettings(v1 = error)

        val result = environmentSdkSource.validateClientSettings(
            clientCertificate = null,
            environmentUrlData = ENVIRONMENT_URL_DATA,
        )

        assertEquals(
            SdkValidateClientSettingsResult.Error.InvalidUrl(throwable = error).asSuccess(),
            result,
        )
    }

    @Test
    fun `validateClientSettings should map IdentityUrl errors to InvalidUrl`() = runTest {
        val error = ValidateClientSettingsException.IdentityUrl("invalid identity URL")
        every {
            validateClientSettings(settings = clientSettings, clientCertificate = null)
        } throws BitwardenException.ValidateClientSettings(v1 = error)

        val result = environmentSdkSource.validateClientSettings(
            clientCertificate = null,
            environmentUrlData = ENVIRONMENT_URL_DATA,
        )

        assertEquals(
            SdkValidateClientSettingsResult.Error.InvalidUrl(throwable = error).asSuccess(),
            result,
        )
    }

    @Test
    fun `validateClientSettings should map ClientCertificate errors to ClientCertificate`() =
        runTest {
            val clientCertificate = mockk<ClientCertificate>()
            val error = ValidateClientSettingsException.ClientCertificate("unsupported key")
            every {
                validateClientSettings(
                    settings = clientSettings,
                    clientCertificate = clientCertificate,
                )
            } throws BitwardenException.ValidateClientSettings(v1 = error)

            val result = environmentSdkSource.validateClientSettings(
                clientCertificate = clientCertificate,
                environmentUrlData = ENVIRONMENT_URL_DATA,
            )

            assertEquals(
                SdkValidateClientSettingsResult.Error.ClientCertificate(throwable = error)
                    .asSuccess(),
                result,
            )
        }

    @Test
    fun `validateClientSettings should return a failure for unhandled validation errors`() =
        runTest {
            val error = ValidateClientSettingsException.ProxyUrl("invalid proxy URL")
            every {
                validateClientSettings(settings = clientSettings, clientCertificate = null)
            } throws BitwardenException.ValidateClientSettings(v1 = error)

            val result = environmentSdkSource.validateClientSettings(
                clientCertificate = null,
                environmentUrlData = ENVIRONMENT_URL_DATA,
            )

            assertEquals(error.asFailure(), result)
        }

    @Test
    fun `validateClientSettings should return a failure when building the settings fails`() =
        runTest {
            val error = IllegalStateException("Fail")
            every {
                sdkRepoFactory.getClientSettings(environmentUrlData = ENVIRONMENT_URL_DATA)
            } throws error

            val result = environmentSdkSource.validateClientSettings(
                clientCertificate = null,
                environmentUrlData = ENVIRONMENT_URL_DATA,
            )

            assertEquals(error.asFailure(), result)
            verify(exactly = 0) {
                validateClientSettings(settings = any(), clientCertificate = any())
            }
        }
}

private val ENVIRONMENT_URL_DATA: EnvironmentUrlDataJson = EnvironmentUrlDataJson(
    base = "https://vault.example.com",
)
