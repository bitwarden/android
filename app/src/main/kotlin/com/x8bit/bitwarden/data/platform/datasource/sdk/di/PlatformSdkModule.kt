package com.x8bit.bitwarden.data.platform.datasource.sdk.di

import com.x8bit.bitwarden.data.platform.datasource.sdk.EnvironmentSdkSource
import com.x8bit.bitwarden.data.platform.datasource.sdk.EnvironmentSdkSourceImpl
import com.x8bit.bitwarden.data.platform.manager.SdkClientManager
import com.x8bit.bitwarden.data.platform.manager.sdk.SdkRepositoryFactory
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

/**
 * Provides SDK-related dependencies for the platform package.
 */
@Module
@InstallIn(SingletonComponent::class)
object PlatformSdkModule {
    @Provides
    @Singleton
    fun providesEnvironmentSdkSource(
        sdkClientManager: SdkClientManager,
        sdkRepositoryFactory: SdkRepositoryFactory,
    ): EnvironmentSdkSource = EnvironmentSdkSourceImpl(
        sdkClientManager = sdkClientManager,
        sdkRepositoryFactory = sdkRepositoryFactory,
    )
}
