package com.bitwarden.network.api

import com.bitwarden.network.model.ConfigResponseJson
import com.bitwarden.network.model.NetworkResult
import retrofit2.http.GET

/**
 * This interface defines the API service for fetching configuration data as the active user, so
 * that the server can tailor it to that user.
 */
internal interface AuthenticatedConfigApi {

    @GET("config")
    suspend fun getConfig(): NetworkResult<ConfigResponseJson>
}
