package com.x8bit.bitwarden.data.vault.datasource.sdk.model

import com.bitwarden.vault.CipherView

/**
 * Models the outcomes of updating the collections of a cipher for the Bitwarden SDK.
 */
sealed class UpdateCipherCollectionsResult {

    /**
     * The collections were updated, and the user still has access to the cipher.
     */
    data class Updated(
        val cipherView: CipherView,
    ) : UpdateCipherCollectionsResult()

    /**
     * The collections were updated, and the user no longer has access to the cipher.
     */
    data object NoLongerAccessible : UpdateCipherCollectionsResult()
}
