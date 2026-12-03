package com.bitwarden.network.interceptor

import com.bitwarden.network.util.hasSameOriginAs
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.Interceptor
import okhttp3.Response
import timber.log.Timber
import java.io.IOException

/**
 * An [Interceptor] for calls that are useful both before and after signing in (ex: fetching the
 * server config). The active user's auth token is only added when the currently selected
 * environment is the one that belongs to that user. In every other case the request proceeds
 * anonymously, without any token.
 *
 * This matters because the currently selected environment can be changed while a user is signed
 * in (ex: choosing a server while adding another account). The active user's token must never be
 * sent to a server that is not their own.
 *
 * @param authTokenManager Adds the active user's token (refreshing it when needed).
 * @param authTokenProvider Used to determine who the active user is.
 * @param currentBaseUrlProvider Provides the base URL that the request will be sent to.
 * @param ownerBaseUrlProvider Provides the base URL of the environment belonging to the user with
 * the given ID, or `null` if it is unknown.
 */
internal class ConditionalAuthTokenInterceptor(
    private val authTokenManager: AuthTokenManager,
    private val authTokenProvider: AuthTokenProvider,
    private val currentBaseUrlProvider: () -> String,
    private val ownerBaseUrlProvider: (userId: String) -> String?,
) : Interceptor {

    @Throws(IOException::class)
    override fun intercept(chain: Interceptor.Chain): Response {
        val activeUserId = authTokenProvider
            .getAuthTokenDataOrNull()
            ?.userId
            ?: return chain.proceed(chain.request())

        val currentUrl = currentBaseUrlProvider().toHttpUrlOrNull()
        val ownerUrl = ownerBaseUrlProvider(activeUserId)?.toHttpUrlOrNull()
        if (currentUrl == null || ownerUrl == null || !currentUrl.hasSameOriginAs(ownerUrl)) {
            Timber.d("Proceeding without token: the environment is not the active user's.")
            return chain.proceed(chain.request())
        }
        return authTokenManager.intercept(chain)
    }
}
