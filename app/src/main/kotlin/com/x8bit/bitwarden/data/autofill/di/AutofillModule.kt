package com.x8bit.bitwarden.data.autofill.di

import android.content.Context
import android.view.autofill.AutofillManager
import com.bitwarden.core.data.manager.BuildInfoManager
import com.bitwarden.core.data.manager.dispatcher.DispatcherManager
import com.bitwarden.data.manager.appstate.AppStateManager
import com.x8bit.bitwarden.data.auth.repository.AuthRepository
import com.x8bit.bitwarden.data.autofill.builder.FillResponseBuilder
import com.x8bit.bitwarden.data.autofill.builder.FillResponseBuilderImpl
import com.x8bit.bitwarden.data.autofill.builder.FilledDataBuilder
import com.x8bit.bitwarden.data.autofill.builder.FilledDataBuilderImpl
import com.x8bit.bitwarden.data.autofill.builder.SaveInfoBuilder
import com.x8bit.bitwarden.data.autofill.builder.SaveInfoBuilderImpl
import com.x8bit.bitwarden.data.autofill.capture.manager.AutofillCaptureManager
import com.x8bit.bitwarden.data.autofill.capture.manager.AutofillCaptureManagerImpl
import com.x8bit.bitwarden.data.autofill.manager.AutofillCompletionManager
import com.x8bit.bitwarden.data.autofill.manager.AutofillCompletionManagerImpl
import com.x8bit.bitwarden.data.autofill.manager.AutofillEnabledManager
import com.x8bit.bitwarden.data.autofill.manager.AutofillEnabledManagerImpl
import com.x8bit.bitwarden.data.autofill.manager.AutofillPromptManager
import com.x8bit.bitwarden.data.autofill.manager.AutofillPromptManagerImpl
import com.x8bit.bitwarden.data.autofill.manager.AutofillTotpManager
import com.x8bit.bitwarden.data.autofill.manager.AutofillTotpManagerImpl
import com.x8bit.bitwarden.data.autofill.manager.browser.BrowserAutofillDialogManager
import com.x8bit.bitwarden.data.autofill.manager.browser.BrowserAutofillDialogManagerImpl
import com.x8bit.bitwarden.data.autofill.manager.browser.BrowserThirdPartyAutofillEnabledManager
import com.x8bit.bitwarden.data.autofill.manager.browser.BrowserThirdPartyAutofillEnabledManagerImpl
import com.x8bit.bitwarden.data.autofill.manager.FillAssistManager
import com.x8bit.bitwarden.data.autofill.parser.AutofillParser
import com.x8bit.bitwarden.data.autofill.parser.AutofillParserImpl
import com.x8bit.bitwarden.data.autofill.processor.AutofillProcessor
import com.x8bit.bitwarden.data.autofill.processor.AutofillProcessorImpl
import com.x8bit.bitwarden.data.autofill.provider.AutofillCipherProvider
import com.x8bit.bitwarden.data.autofill.provider.AutofillCipherProviderImpl
import com.x8bit.bitwarden.data.platform.datasource.disk.SettingsDiskSource
import com.x8bit.bitwarden.data.platform.manager.FeatureFlagManager
import com.x8bit.bitwarden.data.platform.manager.FirstTimeActionManager
import com.x8bit.bitwarden.data.platform.manager.PolicyManager
import com.x8bit.bitwarden.data.platform.manager.ciphermatching.CipherMatchingManager
import com.x8bit.bitwarden.data.platform.manager.clipboard.BitwardenClipboardManager
import com.x8bit.bitwarden.data.platform.manager.event.OrganizationEventManager
import com.x8bit.bitwarden.data.platform.repository.SettingsRepository
import com.x8bit.bitwarden.data.vault.repository.VaultRepository
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import kotlinx.serialization.json.Json
import java.time.Clock
import javax.inject.Singleton

/**
 * Provides dependencies within the autofill package.
 */
@Module
@InstallIn(SingletonComponent::class)
object AutofillModule {

    @Singleton
    @Provides
    fun providesAutofillManager(
        @ApplicationContext context: Context,
    ): AutofillManager = context.getSystemService(AutofillManager::class.java)

    @Singleton
    @Provides
    fun providesAutofillEnabledManager(): AutofillEnabledManager =
        AutofillEnabledManagerImpl()

    @Singleton
    @Provides
    fun providesBrowserAutofillEnabledManager(): BrowserThirdPartyAutofillEnabledManager =
        BrowserThirdPartyAutofillEnabledManagerImpl()

    @Singleton
    @Provides
    fun providesAutofillPromptManager(
        autofillEnabledManager: AutofillEnabledManager,
        browserThirdPartyAutofillEnabledManager: BrowserThirdPartyAutofillEnabledManager,
        appStateManager: AppStateManager,
        settingsDiskSource: SettingsDiskSource,
        clock: Clock,
        dispatcherManager: DispatcherManager,
    ): AutofillPromptManager = AutofillPromptManagerImpl(
        autofillEnabledManager = autofillEnabledManager,
        browserThirdPartyAutofillEnabledManager = browserThirdPartyAutofillEnabledManager,
        appStateManager = appStateManager,
        settingsDiskSource = settingsDiskSource,
        clock = clock,
        dispatcherManager = dispatcherManager,
    )

    @Singleton
    @Provides
    fun providesBrowserAutofillDialogManager(
        autofillEnabledManager: AutofillEnabledManager,
        browserThirdPartyAutofillEnabledManager: BrowserThirdPartyAutofillEnabledManager,
        clock: Clock,
        firstTimeActionManager: FirstTimeActionManager,
        settingsDiskSource: SettingsDiskSource,
    ): BrowserAutofillDialogManager = BrowserAutofillDialogManagerImpl(
        autofillEnabledManager = autofillEnabledManager,
        browserThirdPartyAutofillEnabledManager = browserThirdPartyAutofillEnabledManager,
        clock = clock,
        firstTimeActionManager = firstTimeActionManager,
        settingsDiskSource = settingsDiskSource,
    )

    @Singleton
    @Provides
    fun provideAutofillCompletionManager(
        autofillParser: AutofillParser,
        dispatcherManager: DispatcherManager,
        organizationEventManager: OrganizationEventManager,
        totpManager: AutofillTotpManager,
    ): AutofillCompletionManager =
        AutofillCompletionManagerImpl(
            autofillParser = autofillParser,
            dispatcherManager = dispatcherManager,
            organizationEventManager = organizationEventManager,
            totpManager = totpManager,
        )

    @Singleton
    @Provides
    fun providesAutofillParser(
        settingsRepository: SettingsRepository,
        fillAssistManager: FillAssistManager,
        featureFlagManager: FeatureFlagManager,
    ): AutofillParser =
        AutofillParserImpl(
            settingsRepository = settingsRepository,
            fillAssistManager = fillAssistManager,
            featureFlagManager = featureFlagManager,
        )

    @Singleton
    @Provides
    fun providesAutofillTotpManager(
        clock: Clock,
        clipboardManager: BitwardenClipboardManager,
        authRepository: AuthRepository,
        settingsRepository: SettingsRepository,
        vaultRepository: VaultRepository,
    ): AutofillTotpManager =
        AutofillTotpManagerImpl(
            clock = clock,
            clipboardManager = clipboardManager,
            authRepository = authRepository,
            settingsRepository = settingsRepository,
            vaultRepository = vaultRepository,
        )

    @Singleton
    @Provides
    fun providesAutofillCipherProvider(
        authRepository: AuthRepository,
        cipherMatchingManager: CipherMatchingManager,
        vaultRepository: VaultRepository,
        policyManager: PolicyManager,
    ): AutofillCipherProvider =
        AutofillCipherProviderImpl(
            authRepository = authRepository,
            cipherMatchingManager = cipherMatchingManager,
            vaultRepository = vaultRepository,
            policyManager = policyManager,
        )

    @Singleton
    @Provides
    fun providesAutofillCaptureManager(
        @ApplicationContext context: Context,
        buildInfoManager: BuildInfoManager,
        featureFlagManager: FeatureFlagManager,
        settingsRepository: SettingsRepository,
        fillAssistManager: FillAssistManager,
        clock: Clock,
        json: Json,
        dispatcherManager: DispatcherManager,
    ): AutofillCaptureManager = AutofillCaptureManagerImpl(
        context = context,
        buildInfoManager = buildInfoManager,
        featureFlagManager = featureFlagManager,
        settingsRepository = settingsRepository,
        fillAssistManager = fillAssistManager,
        clock = clock,
        json = json,
        dispatcherManager = dispatcherManager,
    )

    @Singleton
    @Provides
    fun providesAutofillProcessor(
        autofillCaptureManager: AutofillCaptureManager,
        dispatcherManager: DispatcherManager,
        featureFlagManager: FeatureFlagManager,
        filledDataBuilder: FilledDataBuilder,
        fillResponseBuilder: FillResponseBuilder,
        parser: AutofillParser,
        policyManager: PolicyManager,
        saveInfoBuilder: SaveInfoBuilder,
        settingsRepository: SettingsRepository,
    ): AutofillProcessor =
        AutofillProcessorImpl(
            autofillCaptureManager = autofillCaptureManager,
            dispatcherManager = dispatcherManager,
            featureFlagManager = featureFlagManager,
            filledDataBuilder = filledDataBuilder,
            fillResponseBuilder = fillResponseBuilder,
            parser = parser,
            policyManager = policyManager,
            saveInfoBuilder = saveInfoBuilder,
            settingsRepository = settingsRepository,
        )

    @Singleton
    @Provides
    fun providesFillDataBuilder(
        autofillCipherProvider: AutofillCipherProvider,
    ): FilledDataBuilder = FilledDataBuilderImpl(
        autofillCipherProvider = autofillCipherProvider,
    )

    @Singleton
    @Provides
    fun providesFillResponseBuilder(): FillResponseBuilder = FillResponseBuilderImpl()

    @Singleton
    @Provides
    fun providesSaveInfoBuilder(
        featureFlagManager: FeatureFlagManager,
        settingsRepository: SettingsRepository,
    ): SaveInfoBuilder =
        SaveInfoBuilderImpl(
            featureFlagManager = featureFlagManager,
            settingsRepository = settingsRepository,
        )
}
