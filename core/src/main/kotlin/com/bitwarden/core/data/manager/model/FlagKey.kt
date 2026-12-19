package com.bitwarden.core.data.manager.model

/**
 * Class to hold feature flag keys.
 */
sealed class FlagKey<out T : Any> {
    /**
     * The string value of the given key. This must match the network value.
     */
    abstract val keyName: String

    /**
     * The value to be used if the flags value cannot be determined or is not remotely configured.
     */
    abstract val defaultValue: T

    @Suppress("UndocumentedPublicClass")
    companion object {
        /**
         * List of all active Authenticator flag keys.
         */
        val activeAuthenticatorFlags: List<FlagKey<*>> by lazy {
            listOf(
                BitwardenAuthenticationEnabled,
            )
        }

        /**
         * List of all active Password Manager flag keys.
         */
        val activePasswordManagerFlags: List<FlagKey<*>> by lazy {
            listOf(
                NoLogoutOnKdfChange,
                CardScanner,
                ManageDevices,
                AttachmentUpdates,
                V2EncryptionJitPassword,
                V2EncryptionKeyConnector,
                V2EncryptionPassword,
                V2EncryptionTde,
                NewItemTypes,
                DebugDisableSelfHostPremiumCheck,
                FillAssistTargetingRules,
                FedRamp,
                Vfo1Foundation,
                SendControls,
                SendControlsExistingSends,
                IdentityAutofill,
                SdkPinUnlock,
                SdkPreLogin,
                SdkCipherOperations,
                UpdatedOnboardingFlow,
                AutofillImprovements,
                AutofillOffBanner,
                DesktopAutoType,
                P384Passkeys,
                P521Passkeys,
                MlDsaPasskeys,
                ReversePremiumTrial,
            )
        }
    }

    /**
     *  Indicates the state of Bitwarden authentication.
     */
    data object BitwardenAuthenticationEnabled : FlagKey<Boolean>() {
        override val keyName: String = "bitwarden-authentication-enabled"
        override val defaultValue: Boolean = false
    }

    /**
     *  Data object holding the feature flag key for the No Logout On KDF Change feature.
     */
    data object NoLogoutOnKdfChange : FlagKey<Boolean>() {
        override val keyName: String = "pm-23995-no-logout-on-kdf-change"
        override val defaultValue: Boolean = false
    }

    /**
     * Data object holding the feature flag key for the card scanner feature.
     */
    data object CardScanner : FlagKey<Boolean>() {
        override val keyName: String = "pm-34171-card-scanner"
        override val defaultValue: Boolean = false
    }

    /**
     * Data object holding the feature flag key for the Attachment Feature Updates.
     */
    data object AttachmentUpdates : FlagKey<Boolean>() {
        override val keyName: String = "pm-34224-mobile-attachment-updates"
        override val defaultValue: Boolean = false
    }

    /**
     * Data object holding the feature flag key for the Manage Devices feature.
     */
    data object ManageDevices : FlagKey<Boolean>() {
        override val keyName: String = "pm-4516-devices-add-last-activity-date"
        override val defaultValue: Boolean = false
    }

    /**
     * Data object holding the feature flag key for Encryption V2 pertaining to JIT Password.
     */
    data object V2EncryptionJitPassword : FlagKey<Boolean>() {
        override val keyName: String = "enable-account-encryption-v2-jit-password-registration"
        override val defaultValue: Boolean = false
    }

    /**
     * Data object holding the feature flag key for Encryption V2 pertaining to Key Connector.
     */
    data object V2EncryptionKeyConnector : FlagKey<Boolean>() {
        override val keyName: String = "enable-account-encryption-v2-key-connector-registration"
        override val defaultValue: Boolean = false
    }

    /**
     * Data object holding the feature flag key for Encryption V2 pertaining to Password.
     */
    data object V2EncryptionPassword : FlagKey<Boolean>() {
        override val keyName: String = "pm-27278-v2-password-registration"
        override val defaultValue: Boolean = false
    }

    /**
     * Data object holding the feature flag key for Encryption V2 pertaining to TDE.
     */
    data object V2EncryptionTde : FlagKey<Boolean>() {
        override val keyName: String = "pm-27279-v2-registration-tde-jit"
        override val defaultValue: Boolean = false
    }

    /**
     * Data object holding the feature flag key for new vault item types
     * (Bank Account, Driver's License, Passport).
     */
    data object NewItemTypes : FlagKey<Boolean>() {
        override val keyName: String = "pm-32009-new-item-types"
        override val defaultValue: Boolean = false
    }

    /**
     * Data object holding the feature flag key for the Fill Assist Targeting Rules feature.
     */
    data object FillAssistTargetingRules : FlagKey<Boolean>() {
        override val keyName: String = "fill-assist-targeting-rules"
        override val defaultValue: Boolean = false
    }

    /**
     * Data object holding the feature flag key for the FedRAMP feature.
     */
    data object FedRamp : FlagKey<Boolean>() {
        override val keyName: String get() = "fedramp-gov-region"
        override val defaultValue: Boolean get() = false
    }

    /**
     * Data object holding the feature flag key for gating the VFO-1 naming (terminology rename)
     * work.
     */
    data object Vfo1Foundation : FlagKey<Boolean>() {
        override val keyName: String = "vfo1-foundation"
        override val defaultValue: Boolean = false
    }

    /**
     * Debug-only flag that, when enabled, makes self-hosted environments behave as cloud
     * environments for premium-upgrade gating. Used by QA to test the premium upgrade flow
     * against internal self-hosted environments.
     */
    data object DebugDisableSelfHostPremiumCheck : FlagKey<Boolean>() {
        override val keyName: String = "debug-disable-self-host-premium-check"
        override val defaultValue: Boolean = false
    }

    /**
     * Data object holding the feature flag key for the consolidated Send Controls policy.
     */
    data object SendControls : FlagKey<Boolean>() {
        override val keyName: String = "pm-31885-send-controls"
        override val defaultValue: Boolean = false
    }

    /**
     * Data object holding the feature flag key for enforcing the Send Controls policy against
     * Sends created before the policy existed.
     */
    data object SendControlsExistingSends : FlagKey<Boolean>() {
        override val keyName: String = "pm-31885-send-controls-existing-sends"
        override val defaultValue: Boolean = false
    }

    /**
     * Data object holding the feature flag key for gating identity autofill (offering saved
     * Identity items as autofill suggestions).
     */
    data object IdentityAutofill : FlagKey<Boolean>() {
        override val keyName: String = "pm-38138-mobile-identity-autofill"
        override val defaultValue: Boolean = false
    }

    /**
     * Data object holding the feature flag key for gating PIN unlock through SDK.
     */
    data object SdkPinUnlock : FlagKey<Boolean>() {
        override val keyName: String = "pm-31059-sdk-pin-unlock"
        override val defaultValue: Boolean = false
    }

    /**
     * Data object holding the feature flag key for the Pre-Login flow via the SDK.
     */
    data object SdkPreLogin : FlagKey<Boolean>() {
        override val keyName: String = "pm-27060-password-prelogin-from-sdk"
        override val defaultValue: Boolean = false
    }

    /**
     * Data object holding the feature flag key for performing cipher operations (create, edit,
     * delete, restore, share, collections, and attachments) through the SDK.
     */
    data object SdkCipherOperations : FlagKey<Boolean>() {
        override val keyName: String = "pm-44389-mobile-sdk-cipher-operations"
        override val defaultValue: Boolean = false
    }

    /**
     * Data object holding the feature flag key for the Update onboarding flow.
     */
    data object UpdatedOnboardingFlow : FlagKey<Boolean>() {
        override val keyName: String = "pm-44455-account-setup-onboarding-on-sign-in"
        override val defaultValue: Boolean = false
    }

    /**
     * Data object holding the feature flag key for the autofill improvements: the fixes for
     * fields that are classified wrongly (and so filled wrongly), and saving a login that is
     * split over more than one screen.
     */
    data object AutofillImprovements : FlagKey<Boolean>() {
        override val keyName: String = "pm-47903-mobile-autofill-improvements-v1"
        override val defaultValue: Boolean = false
    }

    /**
     * Data object holding the feature flag key for the autofill off banner, which prompts the
     * user on the vault and in Settings > Autofill when autofill or browser autofill is off.
     * When disabled, the previous flag-based autofill prompts and badges are used instead.
     */
    data object AutofillOffBanner : FlagKey<Boolean>() {
        override val keyName: String = "pm-42672-autofill-off-banner"
        override val defaultValue: Boolean = false
    }

    /**
     * Data object holding the feature flag key for creating ES384 (P-384) passkeys through the
     * SDK.
     */
    data object P384Passkeys : FlagKey<Boolean>() {
        override val keyName: String = "p384-passkeys"
        override val defaultValue: Boolean = false
    }

    /**
     * Data object holding the feature flag key for creating ES512 (P-521) passkeys through the
     * SDK.
     */
    data object P521Passkeys : FlagKey<Boolean>() {
        override val keyName: String = "p521-passkeys"
        override val defaultValue: Boolean = false
    }

    /**
     * Data object holding the feature flag key for creating ML-DSA passkeys through the
     * SDK.
     */
    data object MlDsaPasskeys : FlagKey<Boolean>() {
        override val keyName: String = "ml-dsa-passkeys"
        override val defaultValue: Boolean = false
    }

    /**
     * Data object holding the feature flag key for the Desktop Auto-Type feature.
     */
    data object DesktopAutoType : FlagKey<Boolean>() {
        override val keyName: String = "windows-desktop-autotype-ga"
        override val defaultValue: Boolean = false
    }

    /**
     * Data object holding the feature flag key for the reverse Premium trial, which gives new
     * Free accounts Premium features for a limited time. When disabled, the app ignores the
     * trial end date the server sends, so the user is treated as not being in a trial.
     */
    data object ReversePremiumTrial : FlagKey<Boolean>() {
        override val keyName: String = "pm-35254-reverse-premium-trial"
        override val defaultValue: Boolean = false
    }

    //region Dummy keys for testing
    /**
     * Data object holding the key for a [Boolean] flag to be used in tests.
     */
    data object DummyBoolean : FlagKey<Boolean>() {
        override val keyName: String = "dummy-boolean"
        override val defaultValue: Boolean = false
    }

    /**
     * Data object holding the key for an [Int] flag to be used in tests.
     */
    data object DummyInt : FlagKey<Int>() {
        override val keyName: String = "dummy-int"
        override val defaultValue: Int = Int.MIN_VALUE
    }

    /**
     * Data object holding the key for a [String] flag to be used in tests.
     */
    data object DummyString : FlagKey<String>() {
        override val keyName: String = "dummy-string"
        override val defaultValue: String = "defaultValue"
    }
    //endregion Dummy keys for testing
}
