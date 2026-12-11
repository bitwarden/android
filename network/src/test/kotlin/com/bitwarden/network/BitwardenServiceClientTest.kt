package com.bitwarden.network

import com.bitwarden.network.interceptor.AuthTokenProvider
import com.bitwarden.network.interceptor.BaseUrlsProvider
import com.bitwarden.network.model.AuthTokenData
import com.bitwarden.network.model.BitwardenServiceClientConfig
import com.bitwarden.network.model.JwtTokenDataJson
import com.bitwarden.network.provider.RefreshTokenProvider
import com.bitwarden.network.ssl.CertificateProvider
import com.bitwarden.network.util.parseJwtTokenDataOrNull
import io.mockk.every
import io.mockk.mockk
import io.mockk.mockkStatic
import io.mockk.unmockkStatic
import io.mockk.verify
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import okhttp3.mockwebserver.RecordedRequest
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import java.time.Clock
import java.time.Instant
import java.time.ZoneOffset
import java.util.concurrent.TimeUnit

/**
 * End-to-end tests of the [BitwardenServiceClient] wiring: which requests carry the active user's
 * token, and that a user's access or refresh token is never sent to an environment that is not
 * their own.
 */
class BitwardenServiceClientTest {

    // The environment currently selected (ex: on the login screen).
    private val server = MockWebServer()

    // Another environment, such as the one that belongs to the signed-in user.
    private val otherServer = MockWebServer()

    private val selectedBaseUrl: String get() = server.url("/").toString()

    // The environment saved for the token owner, which is not changed by selecting a server.
    private var ownerApiBaseUrl: () -> String? = { selectedBaseUrl }
    private var ownerIdentityBaseUrl: () -> String? = { selectedBaseUrl }

    private val baseUrlsProvider = mockk<BaseUrlsProvider> {
        every { getBaseApiUrl() } answers { selectedBaseUrl }
        every { getBaseIdentityUrl() } answers { selectedBaseUrl }
        every { getBaseEventsUrl() } answers { selectedBaseUrl }
        every { getBaseApiUrl(userId = any()) } answers { ownerApiBaseUrl() }
        every { getBaseIdentityUrl(userId = any()) } answers { ownerIdentityBaseUrl() }
        every { getBaseEventsUrl(userId = any()) } answers { ownerApiBaseUrl() }
        every { getBaseFillAssistUrl() } returns null
    }
    private val authTokenProvider = mockk<AuthTokenProvider> {
        every { getAuthTokenDataOrNull() } returns AUTH_TOKEN_DATA
        every { getAuthTokenDataOrNull(userId = any()) } returns AUTH_TOKEN_DATA
    }
    private val certificateProvider = mockk<CertificateProvider> {
        every { chooseClientAlias(any(), any(), any()) } returns ""
        every { getCertificateChain(any()) } returns emptyArray()
        every { getPrivateKey(any()) } returns null
    }
    private val refreshTokenProvider = mockk<RefreshTokenProvider> {
        every { refreshAccessTokenSynchronously(userId = any()) } returns Result.success(
            REFRESHED_ACCESS_TOKEN,
        )
    }

    private val bitwardenServiceClient = bitwardenServiceClient(
        config = BitwardenServiceClientConfig(
            clientData = BitwardenServiceClientConfig.ClientData(
                userAgent = "userAgent",
                clientName = "clientName",
                clientVersion = "clientVersion",
            ),
            appIdProvider = mockk {
                every { uniqueAppId } returns "appId"
            },
            baseUrlsProvider = baseUrlsProvider,
            authTokenProvider = authTokenProvider,
            certificateProvider = certificateProvider,
            cookieProvider = mockk(relaxed = true) {
                every { needsBootstrap(any()) } returns false
                every { getCookies(any()) } returns emptyList()
            },
            permissionProvider = mockk(relaxed = true) {
                every { hasLocalNetworkAccessPermission } returns true
            },
            clock = FIXED_CLOCK,
        ),
        json = Json { ignoreUnknownKeys = true },
    )

    @BeforeEach
    fun setUp() {
        server.start()
        otherServer.start()
        mockkStatic(::parseJwtTokenDataOrNull)
        every { parseJwtTokenDataOrNull(ACCESS_TOKEN) } returns JWT_TOKEN_DATA
        every { parseJwtTokenDataOrNull(REFRESHED_ACCESS_TOKEN) } returns JWT_TOKEN_DATA
        bitwardenServiceClient.setRefreshTokenProvider(refreshTokenProvider)
    }

    @AfterEach
    fun tearDown() {
        unmockkStatic(::parseJwtTokenDataOrNull)
        server.shutdown()
        otherServer.shutdown()
    }

    //region Unauthenticated config

    @Test
    fun `getUnauthenticatedConfig should not send an authorization header`() = runTest {
        server.enqueue(MockResponse().setBody(CONFIG_RESPONSE_JSON))

        val result = bitwardenServiceClient.configService.getUnauthenticatedConfig()

        assertTrue(result.isSuccess)
        assertNull(server.nextRequest().getHeader("Authorization"))
    }

    @Test
    fun `getUnauthenticatedConfig should still be sent to the selected environment`() = runTest {
        // The user who is signed in belongs to a different environment than the selected one,
        // which is the case while choosing a server for another account.
        ownerApiBaseUrl = { otherServer.url("/").toString() }
        server.enqueue(MockResponse().setBody(CONFIG_RESPONSE_JSON))

        val result = bitwardenServiceClient.configService.getUnauthenticatedConfig()

        assertTrue(result.isSuccess)
        assertEquals(0, otherServer.requestCount)
        assertNull(server.nextRequest().getHeader("Authorization"))
    }

    @Test
    fun `getUnauthenticatedConfig should not refresh the access token on 401`() = runTest {
        server.enqueue(MockResponse().setResponseCode(401))
        server.enqueue(MockResponse().setBody(CONFIG_RESPONSE_JSON))

        val result = bitwardenServiceClient.configService.getUnauthenticatedConfig()

        assertTrue(result.isFailure)
        assertEquals(1, server.requestCount)
        verify(exactly = 0) { refreshTokenProvider.refreshAccessTokenSynchronously(any()) }
    }

    //endregion Unauthenticated config

    //region Authenticated config

    @Test
    fun `getAuthenticatedConfig should send the token to the user's own environment`() = runTest {
        server.enqueue(MockResponse().setBody(CONFIG_RESPONSE_JSON))

        val result = bitwardenServiceClient.configService.getAuthenticatedConfig()

        assertTrue(result.isSuccess)
        assertEquals("Bearer $ACCESS_TOKEN", server.nextRequest().getHeader("Authorization"))
    }

    @Test
    fun `getAuthenticatedConfig should be sent to the user's environment, not the selected`() =
        runTest {
            ownerApiBaseUrl = { otherServer.url("/").toString() }
            otherServer.enqueue(MockResponse().setBody(CONFIG_RESPONSE_JSON))

            val result = bitwardenServiceClient.configService.getAuthenticatedConfig()

            assertTrue(result.isSuccess)
            assertEquals(0, server.requestCount)
            assertEquals(
                "Bearer $ACCESS_TOKEN",
                otherServer.nextRequest().getHeader("Authorization"),
            )
        }

    //endregion Authenticated config

    //region Other authenticated calls

    @Test
    fun `authenticated calls should send the token to the user's own environment`() = runTest {
        server.enqueue(MockResponse().setBody("1234"))

        val result = bitwardenServiceClient.syncService.getAccountRevisionDateMillis()

        assertEquals(1234L, result.getOrNull())
        assertEquals("Bearer $ACCESS_TOKEN", server.nextRequest().getHeader("Authorization"))
    }

    @Test
    fun `authenticated calls should be sent to the user's environment, not the selected`() =
        runTest {
            ownerApiBaseUrl = { otherServer.url("/").toString() }
            otherServer.enqueue(MockResponse().setBody("1234"))

            val result = bitwardenServiceClient.syncService.getAccountRevisionDateMillis()

            assertEquals(1234L, result.getOrNull())
            assertEquals(0, server.requestCount)
            assertEquals(
                "Bearer $ACCESS_TOKEN",
                otherServer.nextRequest().getHeader("Authorization"),
            )
        }

    @Test
    fun `authenticated calls should not be sent anywhere when the user's environment is unknown`() =
        runTest {
            ownerApiBaseUrl = { null }
            server.enqueue(MockResponse().setBody("1234"))

            val result = bitwardenServiceClient.syncService.getAccountRevisionDateMillis()

            assertTrue(result.isFailure)
            assertEquals(0, server.requestCount)
            assertEquals(0, otherServer.requestCount)
        }

    @Test
    fun `authenticated calls should refresh the token on 401 for the user's own environment`() =
        runTest {
            server.enqueue(MockResponse().setResponseCode(401))
            server.enqueue(MockResponse().setBody("1234"))

            val result = bitwardenServiceClient.syncService.getAccountRevisionDateMillis()

            assertEquals(1234L, result.getOrNull())
            assertEquals(2, server.requestCount)
            verify(exactly = 1) { refreshTokenProvider.refreshAccessTokenSynchronously(USER_ID) }
        }

    @Test
    fun `authenticated calls should refresh the token while another environment is selected`() =
        runTest {
            ownerApiBaseUrl = { otherServer.url("/").toString() }
            otherServer.enqueue(MockResponse().setResponseCode(401))
            otherServer.enqueue(MockResponse().setBody("1234"))

            val result = bitwardenServiceClient.syncService.getAccountRevisionDateMillis()

            assertEquals(1234L, result.getOrNull())
            assertEquals(0, server.requestCount)
            assertEquals(2, otherServer.requestCount)
            verify(exactly = 1) { refreshTokenProvider.refreshAccessTokenSynchronously(USER_ID) }
        }

    //endregion Other authenticated calls

    //region Token refresh

    @Test
    fun `refreshTokenSynchronously should send the refresh token to the user's own environment`() {
        ownerIdentityBaseUrl = { otherServer.url("/identity").toString() }
        otherServer.enqueue(MockResponse().setBody(REFRESH_TOKEN_RESPONSE_JSON))

        val result = bitwardenServiceClient.identityService.refreshTokenSynchronously(
            userId = USER_ID,
            refreshToken = REFRESH_TOKEN,
        )

        assertTrue(result.isSuccess)
        assertEquals(0, server.requestCount)
        val request = otherServer.nextRequest()
        assertEquals("/identity/connect/token", request.path)
        assertTrue(request.body.readUtf8().contains("refresh_token=$REFRESH_TOKEN"))
    }

    @Test
    fun `refreshTokenSynchronously should not be sent anywhere when the environment is unknown`() {
        ownerIdentityBaseUrl = { null }

        val result = bitwardenServiceClient.identityService.refreshTokenSynchronously(
            userId = USER_ID,
            refreshToken = REFRESH_TOKEN,
        )

        assertTrue(result.isFailure)
        assertEquals(0, server.requestCount)
        assertEquals(0, otherServer.requestCount)
    }

    //endregion Token refresh

    private fun MockWebServer.nextRequest(): RecordedRequest {
        return requireNotNull(takeRequest(5, TimeUnit.SECONDS)) {
            "No request reached the server"
        }
    }
}

private const val USER_ID: String = "user_id"
private const val ACCESS_TOKEN: String = "access_token"
private const val REFRESHED_ACCESS_TOKEN: String = "refreshed_access_token"
private const val REFRESH_TOKEN: String = "refresh_token"

private val FIXED_CLOCK: Clock = Clock.fixed(
    Instant.parse("2023-10-27T12:00:00Z"),
    ZoneOffset.UTC,
)

private val AUTH_TOKEN_DATA = AuthTokenData(
    userId = USER_ID,
    accessToken = ACCESS_TOKEN,
    expiresAtSec = FIXED_CLOCK.instant().plusSeconds(3600L).epochSecond,
)

private val JWT_TOKEN_DATA = JwtTokenDataJson(
    userId = USER_ID,
    email = "test@bitwarden.com",
    isEmailVerified = true,
    name = "Bitwarden Tester",
    expirationAsEpochTime = 1697495714,
    hasPremium = false,
    authenticationMethodsReference = listOf("Application"),
)

private const val CONFIG_RESPONSE_JSON: String = """
{
  "object": null,
  "version": null,
  "gitHash": null,
  "server": null,
  "environment": null,
  "featureStates": null,
  "communication": null,
  "settings": null
}
"""

private const val REFRESH_TOKEN_RESPONSE_JSON: String = """
{
  "access_token": "$REFRESHED_ACCESS_TOKEN",
  "expires_in": 3600,
  "refresh_token": "$REFRESH_TOKEN",
  "token_type": "Bearer"
}
"""
