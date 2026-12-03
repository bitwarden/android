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

class UserEnvironmentInterceptorTest {
    private var ownerBaseUrl: String? = OWNER_BASE_URL
    private val interceptor = UserEnvironmentInterceptor { userId ->
        ownerBaseUrl.takeIf { userId == USER_ID }
    }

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
    fun `intercept should proceed when there is no authorization header`() {
        val request = Request.Builder().url("https://other.example.com/accounts").build()

        val response = interceptor.intercept(FakeInterceptorChain(request))

        assertEquals(request, response.request)
    }

    @Test
    fun `intercept should proceed when the destination is the token owner's environment`() {
        val request = authorizedRequest(url = "https://api.bitwarden.com/accounts")

        val response = interceptor.intercept(FakeInterceptorChain(request))

        assertEquals(request, response.request)
    }

    @Test
    fun `intercept should proceed when only the path differs from the owner's environment`() {
        ownerBaseUrl = "https://self-hosted.example.com/api"
        val request = authorizedRequest(url = "https://self-hosted.example.com/api/accounts")

        val response = interceptor.intercept(FakeInterceptorChain(request))

        assertEquals(request, response.request)
    }

    @Test
    fun `intercept should throw when the destination host is not the owner's environment`() {
        val request = authorizedRequest(url = "https://attacker.example.com/api/config")

        assertThrows(IOException::class.java) {
            interceptor.intercept(FakeInterceptorChain(request))
        }
    }

    @Test
    fun `intercept should throw when the destination port is not the owner's environment`() {
        val request = authorizedRequest(url = "https://api.bitwarden.com:8443/accounts")

        assertThrows(IOException::class.java) {
            interceptor.intercept(FakeInterceptorChain(request))
        }
    }

    @Test
    fun `intercept should throw when the destination scheme is not the owner's environment`() {
        val request = authorizedRequest(url = "http://api.bitwarden.com/accounts")

        assertThrows(IOException::class.java) {
            interceptor.intercept(FakeInterceptorChain(request))
        }
    }

    @Test
    fun `intercept should throw when the owner's environment is unknown`() {
        ownerBaseUrl = null
        val request = authorizedRequest(url = "https://api.bitwarden.com/accounts")

        assertThrows(IOException::class.java) {
            interceptor.intercept(FakeInterceptorChain(request))
        }
    }

    @Test
    fun `intercept should throw when the token owner cannot be determined`() {
        every { parseJwtTokenDataOrNull(ACCESS_TOKEN) } returns null
        val request = authorizedRequest(url = "https://api.bitwarden.com/accounts")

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
private const val OWNER_BASE_URL: String = "https://api.bitwarden.com"

private val JWT_TOKEN_DATA = JwtTokenDataJson(
    userId = USER_ID,
    email = "test@bitwarden.com",
    isEmailVerified = true,
    name = "Bitwarden Tester",
    expirationAsEpochTime = 1697495714,
    hasPremium = false,
    authenticationMethodsReference = listOf("Application"),
)
