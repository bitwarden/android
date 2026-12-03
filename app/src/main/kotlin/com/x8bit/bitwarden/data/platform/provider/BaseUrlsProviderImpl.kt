package com.x8bit.bitwarden.data.platform.provider

import com.bitwarden.data.repository.model.Environment
import com.bitwarden.data.repository.util.baseApiUrl
import com.bitwarden.data.repository.util.baseEventsUrl
import com.bitwarden.data.repository.util.baseIdentityUrl
import com.bitwarden.data.repository.util.toEnvironmentUrlsOrDefault
import com.bitwarden.network.interceptor.BaseUrlsProvider
import com.x8bit.bitwarden.data.auth.datasource.disk.AuthDiskSource
import com.x8bit.bitwarden.data.platform.datasource.disk.EnvironmentDiskSource

/**
 * The default implementation of [BaseUrlsProvider].
 */
class BaseUrlsProviderImpl(
    private val environmentDiskSource: EnvironmentDiskSource,
    private val authDiskSource: AuthDiskSource,
) : BaseUrlsProvider {

    override fun getBaseApiUrl(): String = environmentDiskSource
        .preAuthEnvironmentUrlData
        .toEnvironmentUrlsOrDefault()
        .baseApiUrl

    override fun getBaseIdentityUrl(): String = environmentDiskSource
        .preAuthEnvironmentUrlData
        .toEnvironmentUrlsOrDefault()
        .baseIdentityUrl

    override fun getBaseEventsUrl(): String = environmentDiskSource
        .preAuthEnvironmentUrlData
        .toEnvironmentUrlsOrDefault()
        .baseEventsUrl

    override fun getBaseApiUrl(userId: String): String? = getEnvironmentForUser(userId)?.baseApiUrl

    override fun getBaseIdentityUrl(userId: String): String? =
        getEnvironmentForUser(userId)?.baseIdentityUrl

    override fun getBaseEventsUrl(userId: String): String? =
        getEnvironmentForUser(userId)?.baseEventsUrl

    override fun getBaseFillAssistUrl(): String? = environmentDiskSource.fillAssistRulesUrl

    /**
     * The environment saved with the given user's account, which (unlike the pre-auth
     * environment) is not changed by choosing a server for a different account.
     */
    private fun getEnvironmentForUser(userId: String): Environment? = authDiskSource
        .userState
        ?.accounts
        ?.get(userId)
        ?.let { it.settings.environmentUrlData.toEnvironmentUrlsOrDefault() }
}
