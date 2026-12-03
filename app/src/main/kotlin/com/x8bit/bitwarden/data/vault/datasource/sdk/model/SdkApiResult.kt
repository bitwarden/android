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
     * The server responded with an error. The [errorResponse] holds the message it sent back.
     */
    data class Error(
        val errorResponse: SdkInvalidJsonResponse,
    ) : SdkApiResult<Nothing>()
}
