package com.bitwarden.network.interceptor

import com.bitwarden.network.model.AuthTokenData
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import okhttp3.Interceptor
import okhttp3.Request
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test

class ConditionalAuthTokenInterceptorTest {
    private var activeAuthTokenData: AuthTokenData? = AUTH_TOKEN_DATA
    private var currentBaseUrl: String = USER_BASE_URL
    private var ownerBaseUrl: String? = USER_BASE_URL

    private val authTokenProvider = mockk<AuthTokenProvider> {
        every { getAuthTokenDataOrNull() } answers { activeAuthTokenData }
    }
    private val authTokenManager = mockk<AuthTokenManager> {
        every { intercept(any()) } answers {
            val chain = firstArg<Interceptor.Chain>()
            chain.proceed(
                chain.request().newBuilder().header("Authorization", "Bearer token").build(),
            )
        }
    }
    private val interceptor = ConditionalAuthTokenInterceptor(
        authTokenManager = authTokenManager,
        authTokenProvider = authTokenProvider,
        currentBaseUrlProvider = { currentBaseUrl },
        ownerBaseUrlProvider = { userId -> ownerBaseUrl.takeIf { userId == USER_ID } },
    )
    private val request = Request.Builder().url("https://example.com/config").build()

    @Test
    fun `intercept should add the token when the environment is the active user's`() {
        val response = interceptor.intercept(FakeInterceptorChain(request))

        assertEquals("Bearer token", response.request.header("Authorization"))
    }

    @Test
    fun `intercept should proceed anonymously when there is no active user`() {
        activeAuthTokenData = null

        val response = interceptor.intercept(FakeInterceptorChain(request))

        assertNull(response.request.header("Authorization"))
        verify(exactly = 0) { authTokenManager.intercept(any()) }
    }

    @Test
    fun `intercept should proceed anonymously when the environment is not the active user's`() {
        currentBaseUrl = "https://self-hosted.example.com/api"

        val response = interceptor.intercept(FakeInterceptorChain(request))

        assertNull(response.request.header("Authorization"))
        verify(exactly = 0) { authTokenManager.intercept(any()) }
    }

    @Test
    fun `intercept should proceed anonymously when the user's environment is unknown`() {
        ownerBaseUrl = null

        val response = interceptor.intercept(FakeInterceptorChain(request))

        assertNull(response.request.header("Authorization"))
        verify(exactly = 0) { authTokenManager.intercept(any()) }
    }
}

private const val USER_ID: String = "user_id"
private const val USER_BASE_URL: String = "https://api.bitwarden.com"

private val AUTH_TOKEN_DATA = AuthTokenData(
    userId = USER_ID,
    accessToken = "access_token",
    expiresAtSec = Long.MAX_VALUE,
)
