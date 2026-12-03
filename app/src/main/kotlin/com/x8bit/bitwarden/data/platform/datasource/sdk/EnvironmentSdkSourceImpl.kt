package com.x8bit.bitwarden.data.platform.datasource.sdk

import com.bitwarden.api.base.ClientCertificate
import com.bitwarden.core.ValidateClientSettingsException
import com.bitwarden.data.datasource.disk.model.EnvironmentUrlDataJson
import com.bitwarden.sdk.BitwardenException
import com.x8bit.bitwarden.data.platform.datasource.sdk.model.SdkValidateClientSettingsResult
import com.x8bit.bitwarden.data.platform.manager.SdkClientManager
import com.x8bit.bitwarden.data.platform.manager.sdk.SdkRepositoryFactory
import com.bitwarden.sdk.validateClientSettings as sdkValidateClientSettings

/**
 * Primary implementation of [EnvironmentSdkSource] that serves as wrapper around SDK functionality
 * concerning the environment.
 */
internal class EnvironmentSdkSourceImpl(
    sdkClientManager: SdkClientManager,
    private val sdkRepositoryFactory: SdkRepositoryFactory,
) : BaseSdkSource(sdkClientManager = sdkClientManager),
    EnvironmentSdkSource {
    override suspend fun validateClientSettings(
        clientCertificate: ClientCertificate?,
        environmentUrlData: EnvironmentUrlDataJson,
    ): Result<SdkValidateClientSettingsResult> = runCatchingWithLogs {
        try {
            sdkValidateClientSettings(
                settings = sdkRepositoryFactory.getClientSettings(
                    environmentUrlData = environmentUrlData,
                ),
                clientCertificate = clientCertificate,
            )
            SdkValidateClientSettingsResult.Success
        } catch (e: BitwardenException.ValidateClientSettings) {
            when (val exception = e.v1) {
                is ValidateClientSettingsException.ApiUrl,
                is ValidateClientSettingsException.IdentityUrl,
                    -> SdkValidateClientSettingsResult.Error.InvalidUrl(throwable = exception)

                is ValidateClientSettingsException.ClientCertificate -> {
                    SdkValidateClientSettingsResult.Error.ClientCertificate(throwable = exception)
                }

                else -> throw exception
            }
        }
    }
}
