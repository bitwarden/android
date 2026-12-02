package com.x8bit.bitwarden.data.vault.datasource.sdk.model

import com.bitwarden.network.model.SdkInvalidJsonResponse

/**
 * Models the outcome of a request the Bitwarden SDK sent to the server.
 */
sealed class SdkApiResult<out T> {

    /**
     * The server accepted the request.
     */
    data class Success<T>(
        val data: T,
    ) : SdkApiResult<T>()

    /**
     * The server refused the request and sent back an [errorResponse] with a message.
     */
    data class Rejected(
        val errorResponse: SdkInvalidJsonResponse,
    ) : SdkApiResult<Nothing>()
}
