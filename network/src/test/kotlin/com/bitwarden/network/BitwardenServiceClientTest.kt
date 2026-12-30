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
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import java.time.Clock
import java.time.Instant
import java.time.ZoneOffset

class BitwardenServiceClientTest {

    private val server = MockWebServer()

    private val baseUrlsProvider = mockk<BaseUrlsProvider> {
        every { getBaseApiUrl() } answers { server.url("/").toString() }
        every { getBaseIdentityUrl() } answers { server.url("/").toString() }
        every { getBaseEventsUrl() } answers { server.url("/").toString() }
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
            "new_access_token",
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
        mockkStatic(::parseJwtTokenDataOrNull)
        every { parseJwtTokenDataOrNull(ACCESS_TOKEN) } returns JWT_TOKEN_DATA
        bitwardenServiceClient.setRefreshTokenProvider(refreshTokenProvider)
    }

    @AfterEach
    fun tearDown() {
        server.shutdown()
        unmockkStatic(::parseJwtTokenDataOrNull)
    }

    @Test
    fun `configService getConfig should not send an authorization header`() = runTest {
        server.enqueue(MockResponse().setBody("{}"))

        bitwardenServiceClient.configService.getConfig()

        assertNull(server.takeRequest().getHeader("Authorization"))
    }

    @Test
    fun `configService getConfig should not refresh the access token on 401`() = runTest {
        server.enqueue(MockResponse().setResponseCode(401).setBody("{}"))
        server.enqueue(MockResponse().setBody("{}"))

        bitwardenServiceClient.configService.getConfig()

        assertEquals(1, server.requestCount)
        verify(exactly = 0) { refreshTokenProvider.refreshAccessTokenSynchronously(any()) }
    }
}

private const val USER_ID: String = "user_id"
private const val ACCESS_TOKEN: String = "access_token"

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
