package com.bitwarden.network.api

import androidx.annotation.Keep
import com.bitwarden.network.model.DigitalAssetLinkStatementJson
import com.bitwarden.network.model.NetworkResult
import okhttp3.HttpUrl
import retrofit2.http.GET
import retrofit2.http.Url

/**
 * Fetches website-hosted Digital Asset Links statement lists.
 */
@Keep
internal interface DigitalAssetLinkStatementsApi {
    /**
     * Returns the statement list declared at [url].
     */
    @GET
    suspend fun getStatements(
        @Url url: HttpUrl,
    ): NetworkResult<List<DigitalAssetLinkStatementJson>>
}
