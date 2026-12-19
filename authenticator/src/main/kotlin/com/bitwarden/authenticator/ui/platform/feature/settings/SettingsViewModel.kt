package com.bitwarden.authenticator.ui.platform.feature.settings

import android.os.Build
import android.os.Parcelable
import androidx.appcompat.app.AppCompatDelegate
import androidx.core.os.LocaleListCompat
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.viewModelScope
import com.bitwarden.authenticator.BuildConfig
import com.bitwarden.authenticator.data.auth.repository.AuthRepository
import com.bitwarden.authenticator.data.authenticator.repository.AuthenticatorRepository
import com.bitwarden.authenticator.data.authenticator.repository.model.SharedVerificationCodesState
import com.bitwarden.authenticator.data.authenticator.repository.util.isSyncWithBitwardenEnabled
import com.bitwarden.authenticator.data.platform.manager.clipboard.BitwardenClipboardManager
import com.bitwarden.authenticator.data.platform.manager.lock.model.AppTimeout
import com.bitwarden.authenticator.data.platform.repository.SettingsRepository
import com.bitwarden.authenticator.data.platform.repository.model.BiometricsKeyResult
import com.bitwarden.authenticator.ui.platform.feature.settings.data.model.DefaultSaveOption
import com.bitwarden.authenticator.ui.platform.model.SnackbarRelay
import com.bitwarden.authenticatorbridge.manager.AuthenticatorBridgeManager
import com.bitwarden.authenticatorbridge.manager.model.AccountSyncState
import com.bitwarden.core.util.isBuildVersionAtLeast
import com.bitwarden.ui.platform.base.BackgroundEvent
import com.bitwarden.ui.platform.base.BaseViewModel
import com.bitwarden.ui.platform.components.snackbar.model.BitwardenSnackbarData
import com.bitwarden.ui.platform.feature.settings.appearance.model.AppLanguage
import com.bitwarden.ui.platform.feature.settings.appearance.model.AppTheme
import com.bitwarden.ui.platform.manager.snackbar.SnackbarRelayManager
import com.bitwarden.ui.platform.resource.BitwardenString
import com.bitwarden.ui.util.Text
import com.bitwarden.ui.util.asText
import com.bitwarden.ui.util.concat
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.parcelize.Parcelize
import java.time.Clock
import java.time.Year
import javax.crypto.Cipher
import javax.inject.Inject

private const val KEY_STATE = "state"

/**
 * View model for the settings screen.
 */
@Suppress("TooManyFunctions", "LongParameterList")
@HiltViewModel
class SettingsViewModel @Inject constructor(
    savedStateHandle: SavedStateHandle,
    clock: Clock,
    authenticatorRepository: AuthenticatorRepository,
    snackbarRelayManager: SnackbarRelayManager<SnackbarRelay>,
    private val authenticatorBridgeManager: AuthenticatorBridgeManager,
    private val authRepository: AuthRepository,
    private val settingsRepository: SettingsRepository,
    private val clipboardManager: BitwardenClipboardManager,
) : BaseViewModel<SettingsState, SettingsEvent, SettingsAction>(
    initialState = savedStateHandle[KEY_STATE]
        ?: createInitialState(
            clock = clock,
            appLanguage = settingsRepository.appLanguage,
            appTheme = settingsRepository.appTheme,
            unlockWithBiometricsEnabled = authRepository.isUnlockWithBiometricsEnabled,
            isSubmitCrashLogsEnabled = settingsRepository.isCrashLoggingEnabled,
            accountSyncState = authenticatorBridgeManager.accountSyncStateFlow.value,
            defaultSaveOption = settingsRepository.defaultSaveOption,
            sharedAccountsState = authenticatorRepository.sharedCodesStateFlow.value,
            isScreenCaptureAllowed = settingsRepository.isScreenCaptureAllowed,
            isShowNextCodeEnabled = settingsRepository.isShowNextCodeEnabled,
            isDynamicColorsEnabled = settingsRepository.isDynamicColorsEnabled,
            showWebsiteIcons = !settingsRepository.isIconLoadingDisabled,
            appTimeout = settingsRepository.appTimeoutState,
        ),
) {

    init {
        authenticatorRepository
            .sharedCodesStateFlow
            .map { SettingsAction.Internal.SharedAccountsStateUpdated(it) }
            .onEach(::sendAction)
            .launchIn(viewModelScope)
        settingsRepository
            .isDynamicColorsEnabledFlow
            .map { SettingsAction.Internal.DynamicColorsUpdated(it) }
            .onEach(::sendAction)
            .launchIn(viewModelScope)
        settingsRepository
            .isIconLoadingDisabledFlow
            .map { SettingsAction.Internal.ShowWebsiteIconsUpdated(!it) }
            .onEach(::sendAction)
            .launchIn(viewModelScope)
        settingsRepository
            .defaultSaveOptionFlow
            .map { SettingsAction.Internal.DefaultSaveOptionUpdated(it) }
            .onEach(::sendAction)
            .launchIn(viewModelScope)
        authRepository
            .isUnlockWithBiometricsEnabledFlow
            .map { SettingsAction.Internal.UnlockWithBiometricsUpdated(it) }
            .onEach(::sendAction)
            .launchIn(viewModelScope)
        settingsRepository
            .appTimeoutStateFlow
            .map { SettingsAction.Internal.AppTimeoutStateUpdated(it) }
            .onEach(::sendAction)
            .launchIn(viewModelScope)
        settingsRepository
            .isShowNextCodeEnabledFlow
            .map { SettingsAction.Internal.ShowNextCodeUpdated(it) }
            .onEach(::sendAction)
            .launchIn(viewModelScope)
        snackbarRelayManager
            .getSnackbarDataFlow(SnackbarRelay.IMPORT_SUCCESS)
            .map(SettingsEvent::ShowSnackbar)
            .onEach(::sendEvent)
            .launchIn(viewModelScope)
    }

    override fun handleAction(action: SettingsAction) {
        when (action) {
            is SettingsAction.SecurityClick -> {
                handleSecurityClick(action)
            }

            is SettingsAction.DataClick -> {
                handleVaultClick(action)
            }

            is SettingsAction.AppearanceChange -> {
                handleAppearanceChange(action)
            }

            is SettingsAction.HelpClick -> {
                handleHelpClick(action)
            }

            is SettingsAction.AboutClick -> {
                handleAboutClick(action)
            }

            is SettingsAction.BiometricSupportChanged -> {
                handleBiometricSupportChanged(action)
            }

            is SettingsAction.Internal -> handleInternalAction(action)
        }
    }

    private fun handleInternalAction(action: SettingsAction.Internal) {
        when (action) {
            is SettingsAction.Internal.BiometricsKeyResultReceive -> {
                handleBiometricsKeyResultReceive(action)
            }

            is SettingsAction.Internal.SharedAccountsStateUpdated -> {
                handleSharedAccountsStateUpdated(action)
            }

            is SettingsAction.Internal.DefaultSaveOptionUpdated -> {
                handleDefaultSaveOptionUpdated(action)
            }

            is SettingsAction.Internal.DynamicColorsUpdated -> handleDynamicColorsUpdated(action)

            is SettingsAction.Internal.UnlockWithBiometricsUpdated -> {
                handleUnlockWithBiometricsUpdated(action)
            }

            is SettingsAction.Internal.AppTimeoutStateUpdated -> {
                handleAppTimeoutStateUpdated(action)
            }

            is SettingsAction.Internal.ShowNextCodeUpdated -> {
                handleShowNextCodeUpdated(action)
            }

            is SettingsAction.Internal.ShowWebsiteIconsUpdated -> {
                handleShowWebsiteIconsUpdated(action)
            }
        }
    }

    private fun handleBiometricSupportChanged(action: SettingsAction.BiometricSupportChanged) {
        mutableStateFlow.update {
            it.copy(hasBiometricsSupport = action.isBiometricsSupported)
        }
    }

    private fun handleUnlockWithBiometricsUpdated(
        action: SettingsAction.Internal.UnlockWithBiometricsUpdated,
    ) {
        mutableStateFlow.update {
            it.copy(
                isUnlockWithBiometricsEnabled = action.isEnabled,
            )
        }
    }

    private fun handleAppTimeoutStateUpdated(
        action: SettingsAction.Internal.AppTimeoutStateUpdated,
    ) {
        mutableStateFlow.update { it.copy(appTimeout = action.appTimeout) }
    }

    private fun handleSharedAccountsStateUpdated(
        action: SettingsAction.Internal.SharedAccountsStateUpdated,
    ) {
        mutableStateFlow.update {
            it.copy(
                showDefaultSaveOptionRow = action.state.isSyncWithBitwardenEnabled,
            )
        }
    }

    private fun handleSecurityClick(action: SettingsAction.SecurityClick) {
        when (action) {
            is SettingsAction.SecurityClick.UnlockWithBiometricToggle -> {
                handleBiometricsSetupClick(action)
            }

            is SettingsAction.SecurityClick.AllowScreenCaptureToggle -> {
                handleAllowScreenCaptureToggle(action)
            }

            is SettingsAction.SecurityClick.UnlockWithBiometricToggleEnabled -> {
                handleUnlockWithBiometricToggleEnabled(action)
            }

            is SettingsAction.SecurityClick.AppTimeoutChange -> handleAppTimeoutChange(action)
        }
    }

    private fun handleBiometricsSetupClick(
        action: SettingsAction.SecurityClick.UnlockWithBiometricToggle,
    ) {
        if (action.enabled) {
            authRepository
                .createCipherOrNull()
                ?.let {
                    // Generate a new key in case the previous one was invalidated
                    sendEvent(SettingsEvent.ShowBiometricsPrompt(cipher = it))
                }
                ?: run {
                    mutableStateFlow.update {
                        it.copy(
                            dialog = SettingsState.Dialog.Error(
                                title = BitwardenString.an_error_has_occurred.asText(),
                                message = BitwardenString.generic_error_message.asText(),
                            ),
                        )
                    }
                }
        } else {
            authRepository.clearBiometrics()
            mutableStateFlow.update { it.copy(isUnlockWithBiometricsEnabled = false) }
        }
    }

    private fun handleBiometricsKeyResultReceive(
        action: SettingsAction.Internal.BiometricsKeyResultReceive,
    ) {
        when (action.result) {
            is BiometricsKeyResult.Error -> {
                mutableStateFlow.update {
                    it.copy(
                        dialog = null,
                        isUnlockWithBiometricsEnabled = false,
                    )
                }
            }

            BiometricsKeyResult.Success -> {
                mutableStateFlow.update {
                    it.copy(
                        dialog = null,
                        isUnlockWithBiometricsEnabled = true,
                    )
                }
            }
        }
    }

    private fun handleAllowScreenCaptureToggle(
        action: SettingsAction.SecurityClick.AllowScreenCaptureToggle,
    ) {
        settingsRepository.isScreenCaptureAllowed = action.enabled
        mutableStateFlow.update { it.copy(allowScreenCapture = action.enabled) }
    }

    private fun handleShowNextCodeToggle(
        action: SettingsAction.DataClick.ShowNextCodeToggle,
    ) {
        settingsRepository.isShowNextCodeEnabled = action.enabled
        mutableStateFlow.update { it.copy(isShowNextCodeEnabled = action.enabled) }
    }

    private fun handleShowNextCodeUpdated(
        action: SettingsAction.Internal.ShowNextCodeUpdated,
    ) {
        mutableStateFlow.update { it.copy(isShowNextCodeEnabled = action.isEnabled) }
    }

    private fun handleUnlockWithBiometricToggleEnabled(
        action: SettingsAction.SecurityClick.UnlockWithBiometricToggleEnabled,
    ) {
        mutableStateFlow.update {
            it.copy(
                dialog = SettingsState.Dialog.Loading(BitwardenString.saving.asText()),
                isUnlockWithBiometricsEnabled = true,
            )
        }
        viewModelScope.launch {
            val result = authRepository.setupBiometricsKey(cipher = action.cipher)
            sendAction(SettingsAction.Internal.BiometricsKeyResultReceive(result = result))
        }
    }

    private fun handleAppTimeoutChange(action: SettingsAction.SecurityClick.AppTimeoutChange) {
        settingsRepository.appTimeoutState = when (action.appTimeout) {
            AppTimeout.Type.IMMEDIATELY -> AppTimeout.Immediately
            AppTimeout.Type.ONE_MINUTE -> AppTimeout.OneMinute
            AppTimeout.Type.FIVE_MINUTES -> AppTimeout.FiveMinutes
            AppTimeout.Type.FIFTEEN_MINUTES -> AppTimeout.FifteenMinutes
            AppTimeout.Type.THIRTY_MINUTES -> AppTimeout.ThirtyMinutes
            AppTimeout.Type.ONE_HOUR -> AppTimeout.OneHour
            AppTimeout.Type.FOUR_HOURS -> AppTimeout.FourHours
            AppTimeout.Type.ON_APP_RESTART -> AppTimeout.OnAppRestart
            AppTimeout.Type.NEVER -> AppTimeout.Never
        }
    }

    private fun handleVaultClick(action: SettingsAction.DataClick) {
        when (action) {
            SettingsAction.DataClick.ExportClick -> handleExportClick()
            SettingsAction.DataClick.ImportClick -> handleImportClick()
            SettingsAction.DataClick.BackupClick -> handleBackupClick()
            SettingsAction.DataClick.SyncWithBitwardenClick -> handleSyncWithBitwardenClick()
            SettingsAction.DataClick.SyncLearnMoreClick -> handleSyncLearnMoreClick()
            is SettingsAction.DataClick.DefaultSaveOptionUpdated ->
                handleDefaultSaveOptionChosen(action)

            is SettingsAction.DataClick.ShowNextCodeToggle ->
                handleShowNextCodeToggle(action)
        }
    }

    private fun handleDefaultSaveOptionChosen(
        action: SettingsAction.DataClick.DefaultSaveOptionUpdated,
    ) {
        settingsRepository.defaultSaveOption = action.option
    }

    private fun handleDefaultSaveOptionUpdated(
        action: SettingsAction.Internal.DefaultSaveOptionUpdated,
    ) {
        mutableStateFlow.update {
            it.copy(
                defaultSaveOption = action.option,
            )
        }
    }

    private fun handleDynamicColorsUpdated(action: SettingsAction.Internal.DynamicColorsUpdated) {
        mutableStateFlow.update {
            it.copy(appearance = it.appearance.copy(isDynamicColorsEnabled = action.isEnabled))
        }
    }

    private fun handleShowWebsiteIconsUpdated(
        action: SettingsAction.Internal.ShowWebsiteIconsUpdated,
    ) {
        mutableStateFlow.update {
            it.copy(appearance = it.appearance.copy(showWebsiteIcons = action.isEnabled))
        }
    }

    private fun handleSyncWithBitwardenClick() {
        when (authenticatorBridgeManager.accountSyncStateFlow.value) {
            AccountSyncState.AppNotInstalled -> {
                sendEvent(SettingsEvent.NavigateToBitwardenPlayStoreListing)
            }

            else -> sendEvent(SettingsEvent.NavigateToBitwardenApp)
        }
    }

    private fun handleSyncLearnMoreClick() {
        sendEvent(SettingsEvent.NavigateToSyncInformation)
    }

    private fun handleExportClick() {
        sendEvent(SettingsEvent.NavigateToExport)
    }

    private fun handleImportClick() {
        sendEvent(SettingsEvent.NavigateToImport)
    }

    private fun handleBackupClick() {
        sendEvent(SettingsEvent.NavigateToBackup)
    }

    private fun handleAppearanceChange(action: SettingsAction.AppearanceChange) {
        when (action) {
            is SettingsAction.AppearanceChange.DynamicColorChange -> {
                handleDynamicColorChange(action)
            }

            is SettingsAction.AppearanceChange.LanguageChange -> {
                handleLanguageChange(action)
            }

            is SettingsAction.AppearanceChange.ThemeChange -> {
                handleThemeChange(action)
            }

            is SettingsAction.AppearanceChange.ShowWebsiteIconsChange -> {
                handleShowWebsiteIconsChange(action)
            }
        }
    }

    private fun handleShowWebsiteIconsChange(
        action: SettingsAction.AppearanceChange.ShowWebsiteIconsChange,
    ) {
        settingsRepository.isIconLoadingDisabled = !action.isEnabled
    }

    private fun handleDynamicColorChange(
        action: SettingsAction.AppearanceChange.DynamicColorChange,
    ) {
        settingsRepository.isDynamicColorsEnabled = action.isEnabled
    }

    private fun handleLanguageChange(action: SettingsAction.AppearanceChange.LanguageChange) {
        mutableStateFlow.update {
            it.copy(
                appearance = it.appearance.copy(language = action.language),
            )
        }
        settingsRepository.appLanguage = action.language
        val appLocale: LocaleListCompat = LocaleListCompat.forLanguageTags(
            action.language.localeName,
        )
        AppCompatDelegate.setApplicationLocales(appLocale)
    }

    private fun handleThemeChange(action: SettingsAction.AppearanceChange.ThemeChange) {
        mutableStateFlow.update {
            it.copy(
                appearance = it.appearance.copy(theme = action.appTheme),
            )
        }
        settingsRepository.appTheme = action.appTheme
    }

    private fun handleHelpClick(action: SettingsAction.HelpClick) {
        when (action) {
            SettingsAction.HelpClick.ShowTutorialClick -> handleShowTutorialCLick()
            SettingsAction.HelpClick.HelpCenterClick -> handleHelpCenterClick()
        }
    }

    private fun handleShowTutorialCLick() {
        sendEvent(SettingsEvent.NavigateToTutorial)
    }

    private fun handleHelpCenterClick() {
        sendEvent(SettingsEvent.NavigateToHelpCenter)
    }

    private fun handleAboutClick(action: SettingsAction.AboutClick) {
        when (action) {
            SettingsAction.AboutClick.PrivacyPolicyClick -> {
                handlePrivacyPolicyClick()
            }

            SettingsAction.AboutClick.VersionClick -> {
                handleVersionClick()
            }

            is SettingsAction.AboutClick.SubmitCrashLogsClick -> {
                handleSubmitCrashLogsClick(action.enabled)
            }
        }
    }

    private fun handleSubmitCrashLogsClick(enabled: Boolean) {
        mutableStateFlow.update { it.copy(isSubmitCrashLogsEnabled = enabled) }
        settingsRepository.isCrashLoggingEnabled = enabled
    }

    private fun handlePrivacyPolicyClick() {
        sendEvent(SettingsEvent.NavigateToPrivacyPolicy)
    }

    private fun handleVersionClick() {
        clipboardManager.setText(
            text = state.copyrightInfo.concat("\n\n".asText()).concat(state.version),
        )
    }

    @Suppress("UndocumentedPublicClass")
    companion object {
        @Suppress("LongParameterList")
        private fun createInitialState(
            clock: Clock,
            appLanguage: AppLanguage,
            appTheme: AppTheme,
            defaultSaveOption: DefaultSaveOption,
            unlockWithBiometricsEnabled: Boolean,
            isSubmitCrashLogsEnabled: Boolean,
            accountSyncState: AccountSyncState,
            sharedAccountsState: SharedVerificationCodesState,
            isScreenCaptureAllowed: Boolean,
            isShowNextCodeEnabled: Boolean,
            isDynamicColorsEnabled: Boolean,
            showWebsiteIcons: Boolean,
            appTimeout: AppTimeout,
        ): SettingsState {
            val currentYear = Year.now(clock)
            val copyrightInfo = "© Bitwarden Inc. 2015-$currentYear".asText()
            // Show sync with Bitwarden row if the OS is supported:
            val shouldShowSyncWithBitwarden =
                accountSyncState != AccountSyncState.OsVersionNotSupported
            // Show default save options only if the user had enabled sync with Bitwarden:
            // (They can enable it via the "Sync with Bitwarden" row.
            val shouldShowDefaultSaveOption = sharedAccountsState.isSyncWithBitwardenEnabled
            return SettingsState(
                appearance = SettingsState.Appearance(
                    language = appLanguage,
                    theme = appTheme,
                    isDynamicColorsSupported = isBuildVersionAtLeast(Build.VERSION_CODES.S),
                    isDynamicColorsEnabled = isDynamicColorsEnabled,
                    showWebsiteIcons = showWebsiteIcons,
                ),
                isUnlockWithBiometricsEnabled = unlockWithBiometricsEnabled,
                isSubmitCrashLogsEnabled = isSubmitCrashLogsEnabled,
                dialog = null,
                version = BitwardenString.version
                    .asText()
                    .concat(": ${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})".asText()),
                copyrightInfo = copyrightInfo,
                defaultSaveOption = defaultSaveOption,
                showSyncWithBitwarden = shouldShowSyncWithBitwarden,
                showDefaultSaveOptionRow = shouldShowDefaultSaveOption,
                allowScreenCapture = isScreenCaptureAllowed,
                isShowNextCodeEnabled = isShowNextCodeEnabled,
                hasBiometricsSupport = true,
                appTimeout = appTimeout,
            )
        }
    }
}

/**
 * Models state of the Settings screen.
 */
@Parcelize
data class SettingsState(
    val appearance: Appearance,
    val defaultSaveOption: DefaultSaveOption,
    val isUnlockWithBiometricsEnabled: Boolean,
    val hasBiometricsSupport: Boolean,
    val isSubmitCrashLogsEnabled: Boolean,
    val showSyncWithBitwarden: Boolean,
    val showDefaultSaveOptionRow: Boolean,
    val dialog: Dialog?,
    val version: Text,
    val copyrightInfo: Text,
    val allowScreenCapture: Boolean,
    val isShowNextCodeEnabled: Boolean,
    val appTimeout: AppTimeout,
) : Parcelable {

    /**
     * Models the dialog state for [SettingsViewModel].
     */
    @Parcelize
    sealed class Dialog : Parcelable {
        /**
         * Displays an error dialog with a title and message.
         */
        data class Error(
            val title: Text,
            val message: Text,
        ) : Dialog()

        /**
         * Displays a loading dialog with a [message].
         */
        data class Loading(
            val message: Text,
        ) : Dialog()
    }

    /**
     * Models state of the Appearance settings.
     */
    @Parcelize
    data class Appearance(
        val language: AppLanguage,
        val theme: AppTheme,
        val isDynamicColorsSupported: Boolean,
        val isDynamicColorsEnabled: Boolean,
        val showWebsiteIcons: Boolean,
    ) : Parcelable
}

/**
 * Models events for the settings screen.
 */
sealed class SettingsEvent {

    /**
     * Navigate to the Tutorial screen.
     */
    data object NavigateToTutorial : SettingsEvent()

    /**
     * Navigate to the Export screen.
     */
    data object NavigateToExport : SettingsEvent()

    /**
     * Navigate to the Import screen.
     */
    data object NavigateToImport : SettingsEvent()

    /**
     * Navigate to the Backup web page.
     */
    data object NavigateToBackup : SettingsEvent()

    /**
     * Navigate to the Help Center web page.
     */
    data object NavigateToHelpCenter : SettingsEvent()

    /**
     * Navigate to the privacy policy web page.
     */
    data object NavigateToPrivacyPolicy : SettingsEvent()

    /**
     * Navigate to the sync learn more web page.
     */
    data object NavigateToSyncInformation : SettingsEvent()

    /**
     * Navigate to the Bitwarden account settings.
     */
    data object NavigateToBitwardenApp : SettingsEvent()

    /**
     * Navigate to the Bitwarden Play Store listing.
     */
    data object NavigateToBitwardenPlayStoreListing : SettingsEvent()

    /**
     * Navigate to the Bitwarden Play Store listing.
     */
    data class ShowSnackbar(
        val data: BitwardenSnackbarData,
    ) : SettingsEvent(), BackgroundEvent {
        constructor(
            message: Text,
            messageHeader: Text? = null,
            actionLabel: Text? = null,
            withDismissAction: Boolean = false,
        ) : this(
            data = BitwardenSnackbarData(
                message = message,
                messageHeader = messageHeader,
                actionLabel = actionLabel,
                withDismissAction = withDismissAction,
            ),
        )
    }

    /**
     * Shows the prompt for biometrics using with the given [cipher].
     */
    data class ShowBiometricsPrompt(
        val cipher: Cipher,
    ) : SettingsEvent()
}

/**
 * Models actions for the settings screen.
 */
sealed class SettingsAction {
    /**
     * Indicates an update on device biometrics support.
     */
    data class BiometricSupportChanged(val isBiometricsSupported: Boolean) : SettingsAction()

    /**
     * Models actions for the Security section of settings.
     */
    sealed class SecurityClick : SettingsAction() {
        /**
         * Indicates the user clicked unlock with biometrics toggle.
         */
        data class UnlockWithBiometricToggle(val enabled: Boolean) : SecurityClick()

        /**
         * User toggled the unlock with biometrics switch to on.
         */
        data class UnlockWithBiometricToggleEnabled(
            val cipher: Cipher,
        ) : SecurityClick()

        /**
         * Indicates the user clicked allow screen capture toggle.
         */
        data class AllowScreenCaptureToggle(val enabled: Boolean) : SecurityClick()

        /**
         * Indicates the user changed the app timeout setting.
         */
        data class AppTimeoutChange(
            val appTimeout: AppTimeout.Type,
        ) : SecurityClick()
    }

    /**
     * Models actions for the Vault section of settings.
     */
    sealed class DataClick : SettingsAction() {

        /**
         * Indicates the user clicked export.
         */
        data object ExportClick : DataClick()

        /**
         * Indicates the user clicked import.
         */
        data object ImportClick : DataClick()

        /**
         * Indicates the user click backup.
         */
        data object BackupClick : DataClick()

        /**
         * Indicates the user clicked sync with Bitwarden.
         */
        data object SyncWithBitwardenClick : DataClick()

        /**
         * Indicates the user clicked sync learn more button.
         */
        data object SyncLearnMoreClick : DataClick()

        /**
         * User confirmed a new [DefaultSaveOption].
         */
        data class DefaultSaveOptionUpdated(val option: DefaultSaveOption) : DataClick()

        /**
         * Indicates the user toggled the show next code switch.
         */
        data class ShowNextCodeToggle(val enabled: Boolean) : DataClick()
    }

    /**
     * Models actions for the Help section of settings.
     */
    sealed class HelpClick : SettingsAction() {

        /**
         * Indicates the user clicked launch tutorial.
         */
        data object ShowTutorialClick : HelpClick()

        /**
         * Indicates teh user clicked About.
         */
        data object HelpCenterClick : HelpClick()
    }

    /**
     * Models actions for the Appearance section of settings.
     */
    sealed class AppearanceChange : SettingsAction() {
        /**
         * Indicates the user changed the language.
         */
        data class LanguageChange(
            val language: AppLanguage,
        ) : AppearanceChange()

        /**
         * Indicates the user selected a new theme.
         */
        data class ThemeChange(
            val appTheme: AppTheme,
        ) : AppearanceChange()

        /**
         * Indicates the user selected a new theme.
         */
        data class DynamicColorChange(
            val isEnabled: Boolean,
        ) : AppearanceChange()

        /**
         * Indicates the user toggled the show website icons switch.
         */
        data class ShowWebsiteIconsChange(
            val isEnabled: Boolean,
        ) : AppearanceChange()
    }

    /**
     * Models actions for the About section of settings.
     */
    sealed class AboutClick : SettingsAction() {

        /**
         * Indicates the user clicked privacy policy.
         */
        data object PrivacyPolicyClick : AboutClick()

        /**
         * Indicates the user clicked version.
         */
        data object VersionClick : AboutClick()

        /**
         * Indicates the user clicked submit crash logs toggle.
         */
        data class SubmitCrashLogsClick(val enabled: Boolean) : AboutClick()
    }

    /**
     * Models actions that the Settings screen itself may send.
     */
    sealed class Internal : SettingsAction() {

        /**
         * Indicates the biometrics key validation results has been received.
         */
        data class BiometricsKeyResultReceive(val result: BiometricsKeyResult) : Internal()

        /**
         * Indicates that shared account state was updated.
         */
        data class SharedAccountsStateUpdated(
            val state: SharedVerificationCodesState,
        ) : Internal()

        /**
         * Indicates that the default save option on disk was updated.
         */
        data class DefaultSaveOptionUpdated(
            val option: DefaultSaveOption,
        ) : Internal()

        /**
         * Indicates that the dynamic colors state on disk was updated.
         */
        data class DynamicColorsUpdated(
            val isEnabled: Boolean,
        ) : Internal()

        /**
         * Indicates that the biometric state on disk was updated.
         */
        data class UnlockWithBiometricsUpdated(
            val isEnabled: Boolean,
        ) : Internal()

        /**
         * Indicates that the app timeout state on disk was updated.
         */
        data class AppTimeoutStateUpdated(
            val appTimeout: AppTimeout,
        ) : Internal()

        /**
         * Indicates that the show next code state on disk was updated.
         */
        data class ShowNextCodeUpdated(
            val isEnabled: Boolean,
        ) : Internal()

        /**
         * Indicates that the show website icons state on disk was updated.
         */
        data class ShowWebsiteIconsUpdated(
            val isEnabled: Boolean,
        ) : Internal()
    }
}
