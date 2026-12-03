package com.x8bit.bitwarden.data.platform.datasource.sdk.model

/**
 * Models the result of validating the client settings for an environment before saving it.
 */
sealed class SdkValidateClientSettingsResult {
    /**
     * The settings and the mTLS certificate are valid.
     */
    data object Success : SdkValidateClientSettingsResult()

    /**
     * The settings or the mTLS certificate are invalid.
     */
    sealed class Error : SdkValidateClientSettingsResult() {
        /**
         * The underlying error.
         */
        abstract val throwable: Throwable

        /**
         * The identity or API URL is invalid.
         */
        data class InvalidUrl(
            override val throwable: Throwable,
        ) : Error()

        /**
         * The mTLS certificate cannot complete a TLS handshake.
         */
        data class ClientCertificate(
            override val throwable: Throwable,
        ) : Error()
    }
}
