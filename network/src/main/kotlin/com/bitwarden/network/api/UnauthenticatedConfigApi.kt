package com.bitwarden.network.api

import com.bitwarden.network.model.ConfigResponseJson
import com.bitwarden.network.model.NetworkResult
import retrofit2.http.GET

/**
 * This interface defines the API service for fetching configuration data without sending any
 * user's credentials.
 */
internal interface UnauthenticatedConfigApi {

    @GET("config")
    suspend fun getConfig(): NetworkResult<ConfigResponseJson>
}
