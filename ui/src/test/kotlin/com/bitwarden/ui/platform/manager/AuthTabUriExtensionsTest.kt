package com.bitwarden.ui.platform.manager

import androidx.core.net.toUri
import com.bitwarden.ui.platform.base.BaseRobolectricTest
import org.junit.Assert.assertEquals
import org.junit.Test

class AuthTabUriExtensionsTest : BaseRobolectricTest() {

    @Test
    fun `withAuthTabParam on the cloud connector url appends tab and keeps the query as is`() {
        assertEquals(
            "$CLOUD_CONNECTOR?data=$DATA&parent=$PARENT&client=mobile&v=2&tab=authtab",
            "$CLOUD_CONNECTOR?data=$DATA&parent=$PARENT&client=mobile&v=2"
                .toUri()
                .withAuthTabParam()
                .toString(),
        )
    }

    @Test
    fun `withAuthTabParam on a self-hosted path prefix connector url appends tab`() {
        val url = "https://example.com/vault/webauthn-mobile-connector.html?data=$DATA"

        assertEquals("$url&tab=authtab", url.toUri().withAuthTabParam().toString())
    }

    @Test
    fun `withAuthTabParam on a connector url without a query adds one`() {
        assertEquals(
            "$CLOUD_CONNECTOR?tab=authtab",
            CLOUD_CONNECTOR.toUri().withAuthTabParam().toString(),
        )
    }

    @Test
    fun `withAuthTabParam on another url returns it unchanged`() {
        val url = "https://vault.bitwarden.com/duo-redirect-connector.html?data=$DATA".toUri()

        assertEquals(url, url.withAuthTabParam())
    }

    @Test
    fun `withAuthTabParam on a url without a path returns it unchanged`() {
        val url = "mailto:someone@example.com".toUri()

        assertEquals(url, url.withAuthTabParam())
    }

    @Test
    fun `withAuthTabParam replaces an existing tab param once`() {
        assertEquals(
            "$CLOUD_CONNECTOR?data=$DATA&v=2&tab=authtab",
            "$CLOUD_CONNECTOR?tab=other&data=$DATA&tab=&v=2"
                .toUri()
                .withAuthTabParam()
                .toString(),
        )
    }

    @Test
    fun `withAuthTabParam keeps the fragment`() {
        assertEquals(
            "$CLOUD_CONNECTOR?data=$DATA&tab=authtab#frag",
            "$CLOUD_CONNECTOR?data=$DATA#frag".toUri().withAuthTabParam().toString(),
        )
    }
}

private const val CLOUD_CONNECTOR = "https://vault.bitwarden.com/webauthn-mobile-connector.html"

// Unencoded base64 padding and plus signs must not be re-encoded.
private const val DATA = "ab+/cd=="
private const val PARENT = "https%3A%2F%2Fbitwarden.com%2Fwebauthn-callback"
