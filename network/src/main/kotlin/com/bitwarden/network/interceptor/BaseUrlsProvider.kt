package com.bitwarden.network.interceptor

/**
 * Provides base URLs for different API groups.
 */
interface BaseUrlsProvider {
    /**
     * Gets the base URL for "/api" calls.
     */
    fun getBaseApiUrl(): String

    /**
     * Gets the base URL for "/identity" calls.
     */
    fun getBaseIdentityUrl(): String

    /**
     * Gets the base URL for "/events" calls.
     */
    fun getBaseEventsUrl(): String

    /**
     * Gets the base URL for "/api" calls for the environment that belongs to the given [userId],
     * or `null` if the user's environment is unknown.
     *
     * Unlike [getBaseApiUrl], this is not affected by the environment currently selected for a
     * pre-authentication flow (ex: choosing a server while adding another account).
     */
    fun getBaseApiUrl(userId: String): String?

    /**
     * Gets the base URL for "/identity" calls for the environment that belongs to the given
     * [userId], or `null` if the user's environment is unknown.
     *
     * Unlike [getBaseIdentityUrl], this is not affected by the environment currently selected for
     * a pre-authentication flow (ex: choosing a server while adding another account).
     */
    fun getBaseIdentityUrl(userId: String): String?

    /**
     * Gets the base URL for "/events" calls for the environment that belongs to the given
     * [userId], or `null` if the user's environment is unknown.
     *
     * Unlike [getBaseEventsUrl], this is not affected by the environment currently selected for a
     * pre-authentication flow (ex: choosing a server while adding another account).
     */
    fun getBaseEventsUrl(userId: String): String?

    /**
     * Gets the base URL for fill-assist calls, or null if the server does not provide
     * fill-assist targeting rules.
     */
    fun getBaseFillAssistUrl(): String?
}
