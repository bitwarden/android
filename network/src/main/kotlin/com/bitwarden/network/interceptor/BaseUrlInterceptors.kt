package com.bitwarden.network.interceptor

import com.bitwarden.annotation.OmitFromCoverage

/**
 * An overall container for various [BaseUrlInterceptor] implementations for different API groups.
 */
@OmitFromCoverage
internal class BaseUrlInterceptors(
    private val baseUrlsProvider: BaseUrlsProvider,
) {
    /**
     * An interceptor for "/api" calls.
     */
    val apiInterceptor: BaseUrlInterceptor = BaseUrlInterceptor {
        baseUrlsProvider.getBaseApiUrl()
    }

    /**
     * An interceptor for "/identity" calls.
     */
    val identityInterceptor: BaseUrlInterceptor = BaseUrlInterceptor {
        baseUrlsProvider.getBaseIdentityUrl()
    }

    /**
     * An interceptor for "/events" calls.
     */
    val eventsInterceptor: BaseUrlInterceptor = BaseUrlInterceptor {
        baseUrlsProvider.getBaseEventsUrl()
    }

    /**
     * An interceptor for authenticated "/api" calls, which are sent to the environment of the
     * user that the call is made for.
     */
    val authenticatedApiInterceptor: OwnerBaseUrlInterceptor = OwnerBaseUrlInterceptor(
        selectedBaseUrlProvider = { baseUrlsProvider.getBaseApiUrl() },
        ownerBaseUrlProvider = { baseUrlsProvider.getBaseApiUrl(userId = it) },
    )

    /**
     * An interceptor for authenticated "/events" calls, which are sent to the environment of the
     * user that the call is made for.
     */
    val authenticatedEventsInterceptor: OwnerBaseUrlInterceptor = OwnerBaseUrlInterceptor(
        selectedBaseUrlProvider = { baseUrlsProvider.getBaseEventsUrl() },
        ownerBaseUrlProvider = { baseUrlsProvider.getBaseEventsUrl(userId = it) },
    )

    /**
     * An interceptor for fill-assist calls.
     */
    val fillAssistInterceptor: BaseUrlInterceptor = BaseUrlInterceptor {
        baseUrlsProvider.getBaseFillAssistUrl()
    }
}
