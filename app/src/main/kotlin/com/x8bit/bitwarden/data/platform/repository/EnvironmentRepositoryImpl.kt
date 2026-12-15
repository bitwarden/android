package com.x8bit.bitwarden.data.platform.repository

import com.bitwarden.core.data.manager.dispatcher.DispatcherManager
import com.bitwarden.data.datasource.disk.model.EnvironmentUrlDataJson
import com.bitwarden.data.repository.model.Environment
import com.bitwarden.data.repository.util.toEnvironmentUrls
import com.bitwarden.data.repository.util.toEnvironmentUrlsOrDefault
import com.x8bit.bitwarden.data.auth.datasource.disk.AuthDiskSource
import com.x8bit.bitwarden.data.platform.datasource.disk.EnvironmentDiskSource
import com.x8bit.bitwarden.data.platform.datasource.sdk.EnvironmentSdkSource
import com.x8bit.bitwarden.data.platform.datasource.sdk.model.SdkValidateClientSettingsResult
import com.x8bit.bitwarden.data.platform.manager.CertificateManager
import com.x8bit.bitwarden.data.platform.manager.model.ValidateClientSettingsResult
import com.x8bit.bitwarden.data.platform.manager.util.toClientCertificateOrNull
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.mapNotNull
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.withContext
import timber.log.Timber

/**
 * Primary implementation of [EnvironmentRepository].
 */
internal class EnvironmentRepositoryImpl(
    private val environmentDiskSource: EnvironmentDiskSource,
    private val environmentSdkSource: EnvironmentSdkSource,
    private val authDiskSource: AuthDiskSource,
    private val certificateManager: CertificateManager,
    private val dispatcherManager: DispatcherManager,
) : EnvironmentRepository {

    private val scope = CoroutineScope(dispatcherManager.io)

    override var environment: Environment
        get() = environmentDiskSource
            .preAuthEnvironmentUrlData
            .toEnvironmentUrlsOrDefault()
        set(value) {
            environmentDiskSource.preAuthEnvironmentUrlData = value.environmentUrlData
        }

    override val environmentStateFlow: StateFlow<Environment> = environmentDiskSource
        .preAuthEnvironmentUrlDataFlow
        .map { it.toEnvironmentUrlsOrDefault() }
        .onEach { Timber.d("Current environment: ${it.type}") }
        .stateIn(
            scope = scope,
            started = SharingStarted.Lazily,
            initialValue = environment,
        )

    override fun initialize() {
        authDiskSource
            .userStateFlow
            .mapNotNull { userState -> userState?.activeAccount?.settings?.environmentUrlData }
            .onEach { environmentUrlDataJson ->
                // If the active account has environment data, set that as the current value.
                environmentDiskSource.preAuthEnvironmentUrlData = environmentUrlDataJson
            }
            .launchIn(scope)
    }

    override fun loadEnvironmentForEmail(userEmail: String): Boolean {
        val urls = environmentDiskSource
            .getPreAuthEnvironmentUrlDataForEmail(userEmail)
            ?: return false
        environment = urls.toEnvironmentUrls()
        return true
    }

    override fun saveCurrentEnvironmentForEmail(userEmail: String) =
        environmentDiskSource
            .storePreAuthEnvironmentUrlDataForEmail(
                userEmail = userEmail,
                urls = environment.environmentUrlData,
            )

    override suspend fun validateClientSettings(
        environmentUrlData: EnvironmentUrlDataJson,
    ): ValidateClientSettingsResult = withContext(dispatcherManager.io) {
        val clientCertificate = environmentUrlData.keyUri?.let { keyUri ->
            certificateManager
                .getMutualTlsCertificate(keyUri = keyUri)
                ?.toClientCertificateOrNull()
                ?: return@withContext ValidateClientSettingsResult.Error.CertificateUnavailable
        }
        environmentSdkSource
            .validateClientSettings(
                clientCertificate = clientCertificate,
                environmentUrlData = environmentUrlData,
            )
            .fold(
                onSuccess = {
                    when (it) {
                        is SdkValidateClientSettingsResult.Error.ClientCertificate -> {
                            ValidateClientSettingsResult.Error.UnsupportedCertificate(
                                throwable = it.throwable,
                            )
                        }

                        is SdkValidateClientSettingsResult.Error.InvalidUrl -> {
                            ValidateClientSettingsResult.Error.InvalidUrls(throwable = it.throwable)
                        }

                        SdkValidateClientSettingsResult.Success -> {
                            ValidateClientSettingsResult.Success
                        }
                    }
                },
                onFailure = { ValidateClientSettingsResult.Error.Other(throwable = it) },
            )
    }
}
