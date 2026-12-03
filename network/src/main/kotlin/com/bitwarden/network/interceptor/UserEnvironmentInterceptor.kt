package com.bitwarden.network.interceptor

import com.bitwarden.network.util.HEADER_KEY_AUTHORIZATION
import com.bitwarden.network.util.HEADER_VALUE_BEARER_PREFIX
import com.bitwarden.network.util.hasSameOriginAs
import com.bitwarden.network.util.parseJwtTokenDataOrNull
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.Interceptor
import okhttp3.Response
import timber.log.Timber
import java.io.IOException

/**
 * An [Interceptor] that ensures a request carrying a user's `Authorization` token is only sent to
 * the environment that belongs to that user.
 *
 * The destination of a request is resolved from the shared, pre-authentication environment, which
 * can change while a user is still signed in (ex: choosing a server while adding another
 * account). Without this check, the signed-in user's access token would be sent to whichever
 * server was selected.
 *
 * This must be added **after** the [BaseUrlInterceptor] so that it inspects the final
 * destination of the request. Requests without an `Authorization` header are left untouched.
 * Requests that cannot be verified fail closed with an [IOException] and are never sent.
 *
 * @param ownerBaseUrlProvider Provides the base URL of the environment belonging to the user with
 * the given ID, or `null` if it is unknown.
 */
internal class UserEnvironmentInterceptor(
    private val ownerBaseUrlProvider: (userId: String) -> String?,
) : Interceptor {

    @Throws(IOException::class)
    override fun intercept(chain: Interceptor.Chain): Response {
        val request = chain.request()
        val accessToken = request
            .header(name = HEADER_KEY_AUTHORIZATION)
            ?.removePrefix(prefix = HEADER_VALUE_BEARER_PREFIX)
            ?: return chain.proceed(request)

        val userId = parseJwtTokenDataOrNull(jwtToken = accessToken)?.userId
            ?: throw blockedRequest(reason = "unable to determine the token owner")
        val ownerUrl = ownerBaseUrlProvider(userId)?.toHttpUrlOrNull()
            ?: throw blockedRequest(reason = "unable to determine the token owner's environment")

        if (!request.url.hasSameOriginAs(other = ownerUrl)) {
            throw blockedRequest(reason = "destination is not the token owner's environment")
        }
        return chain.proceed(request)
    }

    private fun blockedRequest(reason: String): IOException {
        Timber.w("Blocked an authenticated request: $reason.")
        return IOException(IllegalStateException("Blocked an authenticated request: $reason."))
    }
}
