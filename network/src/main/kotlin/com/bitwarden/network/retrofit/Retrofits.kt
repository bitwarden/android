package com.bitwarden.network.retrofit

import com.bitwarden.network.interceptor.BaseUrlInterceptors
import retrofit2.Retrofit
import retrofit2.http.Url

/**
 * A collection of various [Retrofit] instances that serve different purposes.
 */
internal interface Retrofits {
    /**
     * Allows access to "/api" calls that must be authenticated.
     *
     * The base URL can be dynamically determined via the [BaseUrlInterceptors].
     */
    val authenticatedApiRetrofit: Retrofit

    /**
     * Allows access to "/events" calls that must be authenticated.
     *
     * The base URL can be dynamically determined via the [BaseUrlInterceptors].
     */
    val authenticatedEventsRetrofit: Retrofit

    /**
     * Allows access to "/api" calls that are useful both before and after signing in.
     *
     * The active user's token is only sent when the selected environment belongs to that user,
     * otherwise the call is made anonymously. The base URL can be dynamically determined via the
     * [BaseUrlInterceptors].
     */
    val optionallyAuthenticatedApiRetrofit: Retrofit

    /**
     * Allows access to "/api" calls that do not require authentication.
     *
     * The base URL can be dynamically determined via the [BaseUrlInterceptors].
     */
    val unauthenticatedApiRetrofit: Retrofit

    /**
     * Allows access to "/identity" calls that do not require authentication.
     *
     * The base URL can be dynamically determined via the [BaseUrlInterceptors].
     */
    val unauthenticatedIdentityRetrofit: Retrofit

    /**
     * Allows access to fill-assist calls. The base URL is determined dynamically via the
     * [BaseUrlInterceptors.fillAssistInterceptor].
     */
    val fillAssistRetrofit: Retrofit

    /**
     * Allows access to static API calls (ex: external APIs).
     *
     * @param isAuthenticated Indicates if the [Retrofit] instance should use authentication.
     * @param baseUrl The static base url associated with this retrofit instance. This can be
     * overridden with the [Url] annotation.
     */
    fun createStaticRetrofit(
        isAuthenticated: Boolean = false,
        baseUrl: String = "https://api.bitwarden.com",
    ): Retrofit
}
