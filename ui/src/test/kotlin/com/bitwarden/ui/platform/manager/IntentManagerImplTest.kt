package com.bitwarden.ui.platform.manager

import android.app.Activity
import android.content.Intent
import android.net.Uri
import androidx.activity.result.ActivityResultLauncher
import androidx.browser.auth.AuthTabIntent
import androidx.browser.customtabs.CustomTabsClient
import androidx.browser.customtabs.CustomTabsIntent
import androidx.core.net.toUri
import com.bitwarden.ui.platform.base.BaseRobolectricTest
import com.bitwarden.ui.platform.manager.intent.model.AuthTabData
import io.mockk.every
import io.mockk.mockk
import io.mockk.mockkConstructor
import io.mockk.mockkStatic
import io.mockk.unmockkAll
import io.mockk.verify
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import java.time.Clock
import java.time.Instant
import java.time.ZoneOffset

class IntentManagerImplTest : BaseRobolectricTest() {

    private val activity: Activity = mockk()
    private val launcher: ActivityResultLauncher<Intent> = mockk()
    private val authTabIntent: AuthTabIntent = mockk(relaxed = true)
    private val customTabsIntent: CustomTabsIntent = mockk(relaxed = true)

    private val fixedClock: Clock = Clock.fixed(
        Instant.parse("2023-10-27T12:00:00Z"),
        ZoneOffset.UTC,
    )

    private val intentManager: IntentManager = IntentManagerImpl(
        activity = activity,
        clock = fixedClock,
        buildInfoManager = mockk(),
    )

    @Before
    fun setUp() {
        mockkStatic(CustomTabsClient::class)
        every { CustomTabsClient.getPackageName(activity, null) } returns PACKAGE_NAME
        mockkConstructor(AuthTabIntent.Builder::class)
        every { anyConstructed<AuthTabIntent.Builder>().build() } returns authTabIntent
        mockkConstructor(CustomTabsIntent.Builder::class)
        every { anyConstructed<CustomTabsIntent.Builder>().build() } returns customTabsIntent
    }

    @After
    fun tearDown() {
        unmockkAll()
    }

    @Test
    fun `startAuthTab on the auth tab branch with HttpsScheme adds tab to the connector url`() {
        every { CustomTabsClient.isAuthTabSupported(activity, PACKAGE_NAME) } returns true

        intentManager.startAuthTab(
            uri = CONNECTOR_URL.toUri(),
            authTabData = AuthTabData.HttpsScheme(host = "bitwarden.com", path = "webauthn"),
            launcher = launcher,
        )

        val uri = captureAuthTabHttpsUri()
        assertEquals("$CONNECTOR_URL&tab=authtab", uri.toString())
    }

    @Test
    fun `startAuthTab on the auth tab branch with CustomScheme adds tab to the connector url`() {
        every { CustomTabsClient.isAuthTabSupported(activity, PACKAGE_NAME) } returns true

        intentManager.startAuthTab(
            uri = CONNECTOR_URL.toUri(),
            authTabData = AuthTabData.CustomScheme(callbackUrl = "bitwarden://webauthn-callback"),
            launcher = launcher,
        )

        val uris = mutableListOf<Uri>()
        verify(exactly = 1) { authTabIntent.launch(launcher, capture(uris), "bitwarden") }
        assertEquals("$CONNECTOR_URL&tab=authtab", uris.single().toString())
    }

    @Test
    fun `startAuthTab on the auth tab branch leaves another url unchanged`() {
        every { CustomTabsClient.isAuthTabSupported(activity, PACKAGE_NAME) } returns true
        val otherUrl = "https://vault.bitwarden.com/duo-redirect-connector.html?data=abc"

        intentManager.startAuthTab(
            uri = otherUrl.toUri(),
            authTabData = AuthTabData.HttpsScheme(host = "bitwarden.com", path = "duo"),
            launcher = launcher,
        )

        assertEquals(otherUrl, captureAuthTabHttpsUri().toString())
    }

    @Test
    fun `startAuthTab on the custom tab fallback launches the original uri`() {
        every { CustomTabsClient.isAuthTabSupported(activity, PACKAGE_NAME) } returns false
        val uri = CONNECTOR_URL.toUri()

        intentManager.startAuthTab(
            uri = uri,
            authTabData = AuthTabData.HttpsScheme(host = "bitwarden.com", path = "webauthn"),
            launcher = launcher,
        )

        verify(exactly = 1) { customTabsIntent.launchUrl(activity, uri) }
        verify(exactly = 0) { authTabIntent.launch(any(), any<Uri>(), any<String>()) }
        verify(exactly = 0) { authTabIntent.launch(any(), any<Uri>(), any(), any()) }
    }

    private fun captureAuthTabHttpsUri(): Uri {
        val uris = mutableListOf<Uri>()
        verify(exactly = 1) {
            authTabIntent.launch(launcher, capture(uris), "bitwarden.com", any())
        }
        return uris.single()
    }
}

private const val PACKAGE_NAME = "com.android.chrome"
private const val CONNECTOR_URL =
    "https://vault.bitwarden.com/webauthn-mobile-connector.html?data=abc&client=mobile&v=2"
