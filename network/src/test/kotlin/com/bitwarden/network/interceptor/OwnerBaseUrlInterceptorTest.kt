package com.bitwarden.network.interceptor

import com.bitwarden.network.model.JwtTokenDataJson
import com.bitwarden.network.util.parseJwtTokenDataOrNull
import io.mockk.every
import io.mockk.mockkStatic
import io.mockk.unmockkStatic
import okhttp3.Request
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import java.io.IOException

class OwnerBaseUrlInterceptorTest {
    private var selectedBaseUrl: String? = SELECTED_BASE_URL
    private var ownerBaseUrl: String? = OWNER_BASE_URL
    private val interceptor = OwnerBaseUrlInterceptor(
        selectedBaseUrlProvider = { selectedBaseUrl },
        ownerBaseUrlProvider = { userId -> ownerBaseUrl.takeIf { userId == USER_ID } },
    )

    @BeforeEach
    fun setUp() {
        mockkStatic(::parseJwtTokenDataOrNull)
        every { parseJwtTokenDataOrNull(ACCESS_TOKEN) } returns JWT_TOKEN_DATA
    }

    @AfterEach
    fun tearDown() {
        unmockkStatic(::parseJwtTokenDataOrNull)
    }

    @Test
    fun `intercept should use the selected environment when there is no authorization header`() {
        val request = Request.Builder().url("https://api.bitwarden.com/config").build()

        val response = interceptor.intercept(FakeInterceptorChain(request))

        assertEquals("https://selected.example.com/config", response.request.url.toString())
    }

    @Test
    fun `intercept should proceed unchanged when no environment is selected`() {
        selectedBaseUrl = null
        val request = Request.Builder().url("https://api.bitwarden.com/config").build()

        val response = interceptor.intercept(FakeInterceptorChain(request))

        assertEquals(request, response.request)
    }

    @Test
    fun `intercept should send a token to its owner's environment, not the selected one`() {
        val request = authorizedRequest(url = "https://api.bitwarden.com/accounts/revision-date")

        val response = interceptor.intercept(FakeInterceptorChain(request))

        assertEquals(
            "https://owner.example.com/accounts/revision-date",
            response.request.url.toString(),
        )
    }

    @Test
    fun `intercept should keep the path of the owner's environment`() {
        ownerBaseUrl = "https://owner.example.com/api"
        val request = authorizedRequest(url = "https://api.bitwarden.com/accounts/revision-date")

        val response = interceptor.intercept(FakeInterceptorChain(request))

        assertEquals(
            "https://owner.example.com/api/accounts/revision-date",
            response.request.url.toString(),
        )
    }

    @Test
    fun `intercept should still send a token to its owner's environment when none is selected`() {
        selectedBaseUrl = null
        val request = authorizedRequest(url = "https://api.bitwarden.com/accounts/revision-date")

        val response = interceptor.intercept(FakeInterceptorChain(request))

        assertEquals(
            "https://owner.example.com/accounts/revision-date",
            response.request.url.toString(),
        )
    }

    @Test
    fun `intercept should throw rather than use the selected environment for an unknown owner`() {
        ownerBaseUrl = null
        val request = authorizedRequest(url = "https://api.bitwarden.com/accounts/revision-date")

        assertThrows(IOException::class.java) {
            interceptor.intercept(FakeInterceptorChain(request))
        }
    }

    @Test
    fun `intercept should throw rather than send a token when the owner's URL has a bad port`() {
        // Passes the environment screen's validation, but is not a URL that can be requested.
        ownerBaseUrl = "https://vault.example.com:84430"
        val request = authorizedRequest(url = "https://api.bitwarden.com/accounts/revision-date")

        assertThrows(IOException::class.java) {
            interceptor.intercept(FakeInterceptorChain(request))
        }
    }

    @Test
    fun `intercept should throw rather than send a token when the owner's URL has no scheme`() {
        ownerBaseUrl = "vault.example.com"
        val request = authorizedRequest(url = "https://api.bitwarden.com/accounts/revision-date")

        assertThrows(IOException::class.java) {
            interceptor.intercept(FakeInterceptorChain(request))
        }
    }

    @Test
    fun `intercept should throw when the token owner cannot be determined`() {
        every { parseJwtTokenDataOrNull(ACCESS_TOKEN) } returns null
        val request = authorizedRequest(url = "https://api.bitwarden.com/accounts/revision-date")

        assertThrows(IOException::class.java) {
            interceptor.intercept(FakeInterceptorChain(request))
        }
    }

    private fun authorizedRequest(url: String): Request = Request
        .Builder()
        .url(url)
        .header("Authorization", "Bearer $ACCESS_TOKEN")
        .build()
}

private const val USER_ID: String = "user_id"
private const val ACCESS_TOKEN: String = "access_token"
private const val SELECTED_BASE_URL: String = "https://selected.example.com"
private const val OWNER_BASE_URL: String = "https://owner.example.com"

private val JWT_TOKEN_DATA = JwtTokenDataJson(
    userId = USER_ID,
    email = "test@bitwarden.com",
    isEmailVerified = true,
    name = "Bitwarden Tester",
    expirationAsEpochTime = 1697495714,
    hasPremium = false,
    authenticationMethodsReference = listOf("Application"),
)
