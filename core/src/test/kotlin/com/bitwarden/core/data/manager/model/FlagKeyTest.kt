package com.bitwarden.core.data.manager.model

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class FlagKeyTest {

    @Test
    fun `Feature flags have the correct key name set`() {
        assertEquals(
            FlagKey.BitwardenAuthenticationEnabled.keyName,
            "bitwarden-authentication-enabled",
        )
        assertEquals(
            FlagKey.AttachmentUpdates.keyName,
            "pm-34224-mobile-attachment-updates",
        )
        assertEquals(
            FlagKey.V2EncryptionJitPassword.keyName,
            "enable-account-encryption-v2-jit-password-registration",
        )
        assertEquals(
            FlagKey.V2EncryptionKeyConnector.keyName,
            "enable-account-encryption-v2-key-connector-registration",
        )
        assertEquals(
            FlagKey.V2EncryptionPassword.keyName,
            "pm-27278-v2-password-registration",
        )
        assertEquals(
            FlagKey.V2EncryptionTde.keyName,
            "pm-27279-v2-registration-tde-jit",
        )
        assertEquals(
            FlagKey.NewItemTypes.keyName,
            "pm-32009-new-item-types",
        )
        assertEquals(
            FlagKey.FillAssistTargetingRules.keyName,
            "fill-assist-targeting-rules",
        )
        assertEquals(
            FlagKey.ManageDevices.keyName,
            "pm-4516-devices-add-last-activity-date",
        )
        assertEquals(
            FlagKey.Vfo1Foundation.keyName,
            "vfo1-foundation",
        )
        assertEquals(
            FlagKey.SendControls.keyName,
            "pm-31885-send-controls",
        )
        assertEquals(
            FlagKey.SendControlsExistingSends.keyName,
            "pm-31885-send-controls-existing-sends",
        )
        assertEquals(
            FlagKey.IdentityAutofill.keyName,
            "pm-38138-mobile-identity-autofill",
        )
        assertEquals(
            FlagKey.SdkPinUnlock.keyName,
            "pm-31059-sdk-pin-unlock",
        )
        assertEquals(
            FlagKey.SdkPreLogin.keyName,
            "pm-27060-password-prelogin-from-sdk",
        )
        assertEquals(
            FlagKey.SdkCipherOperations.keyName,
            "pm-44389-mobile-sdk-cipher-operations",
        )
        assertEquals(
            FlagKey.UpdatedOnboardingFlow.keyName,
            "pm-44455-account-setup-onboarding-on-sign-in",
        )
        assertEquals(
            FlagKey.AutofillImprovements.keyName,
            "pm-47903-mobile-autofill-improvements-v1",
        )
        assertEquals(
            FlagKey.AutofillOffBanner.keyName,
            "pm-42672-autofill-off-banner",
        )
        assertEquals(
            FlagKey.P384Passkeys.keyName,
            "p384-passkeys",
        )
        assertEquals(
            FlagKey.DesktopAutoType.keyName,
            "windows-desktop-autotype-ga",
        )
    }

    @Test
    fun `All feature flags have the correct default value set`() {
        assertTrue(
            listOf(
                FlagKey.BitwardenAuthenticationEnabled,
                FlagKey.AttachmentUpdates,
                FlagKey.V2EncryptionJitPassword,
                FlagKey.V2EncryptionKeyConnector,
                FlagKey.V2EncryptionPassword,
                FlagKey.V2EncryptionTde,
                FlagKey.NewItemTypes,
                FlagKey.FillAssistTargetingRules,
                FlagKey.ManageDevices,
                FlagKey.Vfo1Foundation,
                FlagKey.SendControls,
                FlagKey.SendControlsExistingSends,
                FlagKey.IdentityAutofill,
                FlagKey.SdkPinUnlock,
                FlagKey.SdkPreLogin,
                FlagKey.SdkCipherOperations,
                FlagKey.UpdatedOnboardingFlow,
                FlagKey.AutofillImprovements,
                FlagKey.AutofillOffBanner,
                FlagKey.P384Passkeys,
                FlagKey.DesktopAutoType,
            ).all {
                !it.defaultValue
            },
        )
    }
}
