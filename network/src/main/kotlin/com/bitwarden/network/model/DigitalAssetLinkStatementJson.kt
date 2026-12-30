package com.bitwarden.network.model

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/**
 * A statement in a website's Digital Asset Links file. Include entries have no local target.
 */
@Serializable
internal data class DigitalAssetLinkStatementJson(
    @SerialName("relation")
    val relations: List<String> = emptyList(),
    @SerialName("target")
    val target: Target? = null,
) {
    /**
     * The asset the statement grants relations to.
     */
    @Serializable
    data class Target(
        @SerialName("namespace")
        val namespace: String,
        @SerialName("package_name")
        val packageName: String? = null,
        @SerialName("sha256_cert_fingerprints")
        val certificateFingerprints: List<String> = emptyList(),
    )
}
