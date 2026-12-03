package com.bitwarden.network.interceptor

import com.bitwarden.network.util.HEADER_KEY_AUTHORIZATION
import com.bitwarden.network.util.HEADER_VALUE_BEARER_PREFIX
import com.bitwarden.network.util.parseJwtTokenDataOrNull
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.Interceptor
import okhttp3.Response
import timber.log.Timber
import java.io.IOException

/**
 * An [Interceptor] that sets the base URL of a request, like the [BaseUrlInterceptor], but sends a
 * request that carries a user's `Authorization` token to the environment that belongs to the owner
 * of that token.
 *
 * The currently selected environment can change while a user is still signed in (ex: choosing a
 * server while adding another account). A user's token must never follow it to a server that is
 * not the user's own, so a user's requests always go to that user's environment.
 *
 * This replaces the [BaseUrlInterceptor] on authenticated clients and must be added **after** the
 * interceptor that adds the `Authorization` header. Requests without an `Authorization` header use
 * the currently selected environment. A request with a token whose owner or environment cannot be
 * determined, including one whose saved environment is not a valid URL, fails with an
 * [IOException] and is never sent: falling back to the selected environment or the default
 * server would send the token to the wrong server.
 *
 * @param selectedBaseUrlProvider Provides the base URL of the currently selected environment.
 * @param ownerBaseUrlProvider Provides the base URL of the environment belonging to the user with
 * the given ID, or `null` if it is unknown.
 */
internal class OwnerBaseUrlInterceptor(
    selectedBaseUrlProvider: () -> String?,
    private val ownerBaseUrlProvider: (userId: String) -> String?,
) : Interceptor {

    private val selectedEnvironmentInterceptor = BaseUrlInterceptor(selectedBaseUrlProvider)

    @Throws(IOException::class)
    override fun intercept(chain: Interceptor.Chain): Response {
        val accessToken = chain
            .request()
            .header(name = HEADER_KEY_AUTHORIZATION)
            ?.removePrefix(prefix = HEADER_VALUE_BEARER_PREFIX)
            ?: return selectedEnvironmentInterceptor.intercept(chain)

        val userId = parseJwtTokenDataOrNull(jwtToken = accessToken)?.userId
            ?: throw blockedRequest(reason = "unable to determine the token owner")
        // The URL is parsed here because the BaseUrlInterceptor skips the rewrite when it cannot
        // parse the URL, which would leave the token on a request to the default server.
        val ownerBaseUrl = ownerBaseUrlProvider(userId)?.toHttpUrlOrNull()
            ?: throw blockedRequest(reason = "unable to determine the token owner's environment")

        return BaseUrlInterceptor { ownerBaseUrl.toString() }.intercept(chain)
    }

    private fun blockedRequest(reason: String): IOException {
        Timber.w("Blocked an authenticated request: $reason.")
        return IOException(IllegalStateException("Blocked an authenticated request: $reason."))
    }
}
