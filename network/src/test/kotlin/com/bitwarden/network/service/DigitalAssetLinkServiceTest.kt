package com.bitwarden.network.service

import com.bitwarden.core.data.util.asSuccess
import com.bitwarden.network.api.DigitalAssetLinkApi
import com.bitwarden.network.api.DigitalAssetLinkStatementsApi
import com.bitwarden.network.base.BaseServiceTest
import com.bitwarden.network.interceptor.AssetLinkStatementsInterceptor
import com.bitwarden.network.model.DigitalAssetLinkCheckResponseJson
import com.bitwarden.network.model.NetworkResult
import io.mockk.coEvery
import io.mockk.mockk
import kotlinx.coroutines.test.runTest
import okhttp3.OkHttpClient
import okhttp3.mockwebserver.MockResponse
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertSame
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.CsvSource
import org.junit.jupiter.params.provider.ValueSource
import retrofit2.create
import java.net.SocketTimeoutException
import java.net.UnknownHostException

class DigitalAssetLinkServiceTest : BaseServiceTest() {
    private val googleApi: DigitalAssetLinkApi = retrofit.create()
    private val statementsApi: DigitalAssetLinkStatementsApi = retrofit
        .newBuilder()
        .client(
            OkHttpClient.Builder()
                .addInterceptor(AssetLinkStatementsInterceptor)
                .addInterceptor { chain ->
                    val request = chain.request()
                    val testUrl = requireNotNull(url.resolve(request.url.encodedPath))
                    chain.proceed(request.newBuilder().url(testUrl).build())
                }
                .build(),
        )
        .build()
        .create()

    @Test
    fun `checkDigitalAssetLinksRelations should return the correct response`() = runTest {
        server.enqueue(MockResponse().setBody(CHECK_DIGITAL_ASSET_LINKS_RELATIONS_SUCCESS_JSON))
        assertEquals(
            DigitalAssetLinkCheckResponseJson(
                linked = true,
                maxAge = "47.535162130s",
                debugString = null,
            )
                .asSuccess(),
            checkRelations(api = googleApi),
        )
        assertEquals(1, server.requestCount)
    }

    @Test
    fun `Google rejection should be returned without fetching the statement list`() = runTest {
        server.enqueue(MockResponse().setBody("""{"linked":false}"""))

        assertEquals(false, checkRelations(api = googleApi).getOrThrow().linked)
        assertEquals(1, server.requestCount)
    }

    @Test
    fun `non-timeout Google failure should be returned without fetching the statement list`() =
        runTest {
            val error = UnknownHostException()

            assertSame(error, checkRelations(api = failingGoogleApi(error)).exceptionOrNull())
            assertEquals(0, server.requestCount)
        }

    @Test
    fun `Google timeout should fetch and validate statements on the relying party`() = runTest {
        server.enqueue(statementResponse())

        assertEquals(
            DigitalAssetLinkCheckResponseJson(linked = true, maxAge = null, debugString = null),
            checkRelations(api = failingGoogleApi(SocketTimeoutException())).getOrThrow(),
        )
        assertEquals("/.well-known/assetlinks.json", server.takeRequest().path)
    }

    @ParameterizedTest
    @CsvSource(
        "android_app, web",
        "com.x8bit.bitwarden, com.example.other",
        "00:01:02, FF:01:02",
        "delegate_permission/common.handle_all_urls, delegate_permission/common.get_login_creds",
    )
    fun `Google timeout should reject a statement with a mismatched field`(
        field: String,
        replacement: String,
    ) = runTest {
        server.enqueue(statementResponse(body = STATEMENT_LIST_JSON.replace(field, replacement)))

        val result = checkRelations(api = failingGoogleApi(SocketTimeoutException()))

        assertEquals(false, result.getOrThrow().linked)
    }

    @ParameterizedTest
    @ValueSource(strings = ["http://www.bitwarden.com", "https://www.bitwarden.com/path"])
    fun `Google timeout should reject a URL that is not an HTTPS origin`(source: String) = runTest {
        val result = checkRelations(
            api = failingGoogleApi(SocketTimeoutException()),
            source = source,
        )

        assertTrue(result.isFailure)
        assertEquals(0, server.requestCount)
    }

    @Test
    fun `malformed statements should fail validation`() = runTest {
        server.enqueue(statementResponse(body = "{}"))

        assertTrue(checkRelations(api = failingGoogleApi(SocketTimeoutException())).isFailure)
    }

    @Test
    fun `statements served with a non-JSON media type should fail validation`() = runTest {
        server.enqueue(statementResponse().setHeader("Content-Type", "text/plain"))

        assertTrue(checkRelations(api = failingGoogleApi(SocketTimeoutException())).isFailure)
    }

    @Test
    fun `an oversized statement list should fail validation`() = runTest {
        server.enqueue(statementResponse(body = STATEMENT_LIST_JSON.padEnd(1_048_577)))

        assertTrue(checkRelations(api = failingGoogleApi(SocketTimeoutException())).isFailure)
    }

    private suspend fun checkRelations(
        api: DigitalAssetLinkApi,
        source: String = "https://www.bitwarden.com",
    ): Result<DigitalAssetLinkCheckResponseJson> =
        DigitalAssetLinkServiceImpl(
            digitalAssetLinkApi = api,
            digitalAssetLinkStatementsApi = statementsApi,
        )
            .checkDigitalAssetLinksRelations(
                sourceWebSite = source,
                targetPackageName = "com.x8bit.bitwarden",
                targetCertificateFingerprint = FINGERPRINT,
                relations = listOf("delegate_permission/common.handle_all_urls"),
            )

    private fun failingGoogleApi(error: Throwable): DigitalAssetLinkApi = mockk {
        coEvery { checkDigitalAssetLinksRelations(any(), any(), any(), any()) } returns
            NetworkResult.Failure(error)
    }

    private fun statementResponse(body: String = STATEMENT_LIST_JSON): MockResponse =
        MockResponse().setHeader("Content-Type", "application/json; charset=utf-8").setBody(body)
}

private const val FINGERPRINT =
    "00:01:02:03:04:05:06:07:08:09:0A:0B:0C:0D:0E:0F:" +
        "10:11:12:13:14:15:16:17:18:19:1A:1B:1C:1D:1E:1F"

private val STATEMENT_LIST_JSON = """
[
    {"include":"https://example.com/other-statements.json"},
    {
        "relation": ["delegate_permission/common.handle_all_urls"],
        "target": {
            "namespace": "android_app",
            "package_name": "com.x8bit.bitwarden",
            "sha256_cert_fingerprints": ["${FINGERPRINT.lowercase()}"]
        }
    }
]
"""
    .trimIndent()

private val CHECK_DIGITAL_ASSET_LINKS_RELATIONS_SUCCESS_JSON = """
{
    "linked": true,
    "maxAge": "47.535162130s"
}
"""
    .trimIndent()
