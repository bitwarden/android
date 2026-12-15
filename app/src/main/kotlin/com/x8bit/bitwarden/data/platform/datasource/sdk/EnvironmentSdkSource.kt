package com.x8bit.bitwarden.data.platform.datasource.sdk

import com.bitwarden.api.base.ClientCertificate
import com.bitwarden.data.datasource.disk.model.EnvironmentUrlDataJson
import com.bitwarden.sdk.Client
import com.x8bit.bitwarden.data.platform.datasource.sdk.model.SdkValidateClientSettingsResult

/**
 * Source of environment information and functionality from the Bitwarden SDK.
 */
interface EnvironmentSdkSource {
    /**
     * Validates that a [Client] could be built for the given [environmentUrlData] and
     * [ClientCertificate].
     */
    suspend fun validateClientSettings(
        clientCertificate: ClientCertificate?,
        environmentUrlData: EnvironmentUrlDataJson,
    ): Result<SdkValidateClientSettingsResult>
}
