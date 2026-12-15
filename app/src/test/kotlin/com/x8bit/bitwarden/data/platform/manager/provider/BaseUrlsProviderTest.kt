package com.x8bit.bitwarden.data.platform.manager.provider

import com.bitwarden.data.datasource.disk.model.EnvironmentUrlDataJson
import com.bitwarden.data.repository.model.Environment
import com.x8bit.bitwarden.data.auth.datasource.disk.model.AccountJson
import com.x8bit.bitwarden.data.auth.datasource.disk.model.UserStateJson
import com.x8bit.bitwarden.data.auth.datasource.disk.util.FakeAuthDiskSource
import com.x8bit.bitwarden.data.platform.datasource.disk.FakeEnvironmentDiskSource
import com.x8bit.bitwarden.data.platform.provider.BaseUrlsProviderImpl
import io.mockk.every
import io.mockk.mockk
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test

class BaseUrlsProviderTest {

    private val fakeEnvironmentDiskSource = FakeEnvironmentDiskSource()
    private val fakeAuthDiskSource = FakeAuthDiskSource()
    private val baseUrlsManager = BaseUrlsProviderImpl(
        environmentDiskSource = fakeEnvironmentDiskSource,
        authDiskSource = fakeAuthDiskSource,
    )

    @Test
    fun `getBaseApiUrl should return correct api URL when preAuthEnvironmentUrlData is set`() {
        fakeEnvironmentDiskSource.preAuthEnvironmentUrlData = Environment.Prod.Eu.environmentUrlData
        assertEquals(
            "https://api.bitwarden.eu",
            baseUrlsManager.getBaseApiUrl(),
        )
    }

    @Test
    fun `getBaseApiUrl should return default value when preAuthEnvironmentUrlData is null`() {
        fakeEnvironmentDiskSource.preAuthEnvironmentUrlData = null
        assertEquals(
            "https://api.bitwarden.com",
            baseUrlsManager.getBaseApiUrl(),
        )
    }

    @Test
    fun `getBaseIdentityUrl should return correct api URL when preAuthEnvironmentUrlData is set`() {
        fakeEnvironmentDiskSource.preAuthEnvironmentUrlData = Environment.Prod.Eu.environmentUrlData
        assertEquals(
            "https://identity.bitwarden.eu",
            baseUrlsManager.getBaseIdentityUrl(),
        )
    }

    @Test
    fun `getBaseIdentityUrl should return default value when preAuthEnvironmentUrlData is null`() {
        fakeEnvironmentDiskSource.preAuthEnvironmentUrlData = null
        assertEquals(
            "https://identity.bitwarden.com",
            baseUrlsManager.getBaseIdentityUrl(),
        )
    }

    @Test
    fun `getBaseEventsUrl should return correct api URL when preAuthEnvironmentUrlData is set`() {
        fakeEnvironmentDiskSource.preAuthEnvironmentUrlData = Environment.Prod.Eu.environmentUrlData
        assertEquals(
            "https://events.bitwarden.eu",
            baseUrlsManager.getBaseEventsUrl(),
        )
    }

    @Test
    fun `getBaseEventsUrl should return default value when preAuthEnvironmentUrlData is null`() {
        fakeEnvironmentDiskSource.preAuthEnvironmentUrlData = null
        assertEquals(
            "https://events.bitwarden.com",
            baseUrlsManager.getBaseEventsUrl(),
        )
    }

    @Test
    fun `getBaseFillAssistUrl should return url from disk source when present`() {
        fakeEnvironmentDiskSource.fillAssistRulesUrl = "https://example.com/"
        assertEquals("https://example.com/", baseUrlsManager.getBaseFillAssistUrl())
    }

    @Test
    fun `getBaseFillAssistUrl should return null when not set`() {
        fakeEnvironmentDiskSource.fillAssistRulesUrl = null
        assertNull(baseUrlsManager.getBaseFillAssistUrl())
    }

    @Test
    fun `per-user URLs should come from the user's account, not the pre-auth environment`() {
        fakeAuthDiskSource.userState = userStateWith(
            userId = USER_ID,
            environmentUrlData = Environment.Prod.Us.environmentUrlData,
        )
        // Simulates choosing a different server while adding another account.
        fakeEnvironmentDiskSource.preAuthEnvironmentUrlData = Environment.Prod.Eu.environmentUrlData

        assertEquals("https://api.bitwarden.eu", baseUrlsManager.getBaseApiUrl())
        assertEquals("https://api.bitwarden.com", baseUrlsManager.getBaseApiUrl(USER_ID))
        assertEquals("https://identity.bitwarden.com", baseUrlsManager.getBaseIdentityUrl(USER_ID))
        assertEquals("https://events.bitwarden.com", baseUrlsManager.getBaseEventsUrl(USER_ID))
    }

    @Test
    fun `per-user URLs should default to the US environment when the account has none`() {
        fakeAuthDiskSource.userState = userStateWith(userId = USER_ID, environmentUrlData = null)

        assertEquals("https://api.bitwarden.com", baseUrlsManager.getBaseApiUrl(USER_ID))
    }

    @Test
    fun `per-user URLs should be null when the user is unknown`() {
        fakeAuthDiskSource.userState = userStateWith(userId = USER_ID, environmentUrlData = null)

        assertNull(baseUrlsManager.getBaseApiUrl("unknown"))
        assertNull(baseUrlsManager.getBaseIdentityUrl("unknown"))
        assertNull(baseUrlsManager.getBaseEventsUrl("unknown"))
    }

    @Test
    fun `per-user URLs should be null when there is no user state`() {
        fakeAuthDiskSource.userState = null

        assertNull(baseUrlsManager.getBaseApiUrl(USER_ID))
    }

    private fun userStateWith(
        userId: String,
        environmentUrlData: EnvironmentUrlDataJson?,
    ): UserStateJson {
        val account = mockk<AccountJson> {
            every { settings } returns AccountJson.Settings(environmentUrlData = environmentUrlData)
        }
        return UserStateJson(activeUserId = userId, accounts = mapOf(userId to account))
    }
}

private const val USER_ID: String = "mockUserId"
