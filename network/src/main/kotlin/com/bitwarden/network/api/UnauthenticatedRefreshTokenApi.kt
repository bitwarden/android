package com.bitwarden.network.api

import com.bitwarden.network.model.RefreshTokenResponseJson
import okhttp3.HttpUrl
import retrofit2.Call
import retrofit2.http.Field
import retrofit2.http.FormUrlEncoded
import retrofit2.http.POST
import retrofit2.http.Url

/**
 * Defines the raw call to refresh an access token. It takes the full URL so the refresh token is
 * only ever sent to the identity server that belongs to the token's owner.
 */
internal interface UnauthenticatedRefreshTokenApi {

    /**
     * This call needs to be synchronous so we need it to return a [Call] directly. The identity
     * service will wrap it up for us.
     */
    @POST
    @FormUrlEncoded
    fun refreshTokenCall(
        @Url url: HttpUrl,
        @Field(value = "client_id") clientId: String,
        @Field(value = "refresh_token") refreshToken: String,
        @Field(value = "grant_type") grantType: String,
    ): Call<RefreshTokenResponseJson.Success>
}
