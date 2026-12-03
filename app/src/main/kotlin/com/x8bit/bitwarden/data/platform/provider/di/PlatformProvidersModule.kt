package com.x8bit.bitwarden.data.platform.provider.di

import com.bitwarden.network.interceptor.BaseUrlsProvider
import com.x8bit.bitwarden.data.auth.datasource.disk.AuthDiskSource
import com.x8bit.bitwarden.data.platform.datasource.disk.EnvironmentDiskSource
import com.x8bit.bitwarden.data.platform.provider.BaseUrlsProviderImpl
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

/**
 * This module initializes platform-specific "Provider" dependencies for the application.
 */
@Module
@InstallIn(SingletonComponent::class)
object PlatformProvidersModule {

    @Provides
    @Singleton
    fun provideBaseUrlsProvider(
        environmentDiskSource: EnvironmentDiskSource,
        authDiskSource: AuthDiskSource,
    ): BaseUrlsProvider =
        BaseUrlsProviderImpl(
            environmentDiskSource = environmentDiskSource,
            authDiskSource = authDiskSource,
        )
}
