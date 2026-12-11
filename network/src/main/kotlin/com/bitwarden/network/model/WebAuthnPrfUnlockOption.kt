package com.bitwarden.network.model

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/**
 * Represents the Web Authn options received on sync.
 */
@Serializable
data class WebAuthnPrfUnlockOption(
    @SerialName("encryptedPrivateKey")
    val encryptedPrivateKey: String,

    @SerialName("encryptedUserKey")
    val encryptedUserKey: String,

    @SerialName("credentialId")
    val credentialId: String?,

    @SerialName("transports")
    val transports: List<String>?,
)
