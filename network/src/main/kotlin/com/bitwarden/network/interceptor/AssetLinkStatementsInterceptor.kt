package com.bitwarden.network.interceptor

import okhttp3.Interceptor
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.Response
import java.io.IOException
import java.net.HttpURLConnection.HTTP_OK

private val JSON_MEDIA_TYPE = "application/json".toMediaType()
private const val MAX_STATEMENT_LIST_BYTES = 1_048_576L

/**
 * Requires a successful JSON response and bounds the size of the website's statement list.
 */
internal object AssetLinkStatementsInterceptor : Interceptor {
    @Throws(IOException::class)
    override fun intercept(chain: Interceptor.Chain): Response {
        val response = chain.proceed(chain.request())
        val contentType = response.body.contentType()
        val isJson = contentType != null &&
            contentType.type == JSON_MEDIA_TYPE.type &&
            contentType.subtype == JSON_MEDIA_TYPE.subtype
        try {
            if (
                response.code == HTTP_OK &&
                isJson &&
                response.peekBody(MAX_STATEMENT_LIST_BYTES + 1).contentLength() <=
                MAX_STATEMENT_LIST_BYTES
            ) {
                return response
            }
            throw IOException("Invalid Digital Asset Links statement list response")
        } catch (exception: IOException) {
            response.close()
            throw exception
        }
    }
}
