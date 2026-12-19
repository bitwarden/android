package com.bitwarden.ui.platform.components.debug

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import com.bitwarden.core.data.manager.model.FlagKey
import com.bitwarden.ui.platform.components.model.CardStyle
import com.bitwarden.ui.platform.components.toggle.BitwardenSwitch
import com.bitwarden.ui.platform.resource.BitwardenString

/**
 * Creates a list item for a [FlagKey].
 */
@Composable
fun <T : Any> FlagKey<T>.ListItemContent(
    currentValue: T,
    onValueChange: (key: FlagKey<T>, value: T) -> Unit,
    cardStyle: CardStyle,
    modifier: Modifier = Modifier,
) = when (val flagKey = this) {
    is FlagKey.DummyInt,
    FlagKey.DummyString,
        -> Unit

    FlagKey.DummyBoolean,
    FlagKey.BitwardenAuthenticationEnabled,
    FlagKey.NoLogoutOnKdfChange,
    FlagKey.CardScanner,
    FlagKey.ManageDevices,
    FlagKey.AttachmentUpdates,
    FlagKey.V2EncryptionJitPassword,
    FlagKey.V2EncryptionKeyConnector,
    FlagKey.V2EncryptionPassword,
    FlagKey.V2EncryptionTde,
    FlagKey.NewItemTypes,
    FlagKey.FillAssistTargetingRules,
    FlagKey.DebugDisableSelfHostPremiumCheck,
    FlagKey.FedRamp,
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
    FlagKey.DesktopAutoType,
    FlagKey.P384Passkeys,
    FlagKey.P521Passkeys,
    FlagKey.MlDsaPasskeys,
    FlagKey.ReversePremiumTrial,
        -> {
        @Suppress("UNCHECKED_CAST")
        BooleanFlagItem(
            label = flagKey.getDisplayLabel(),
            key = flagKey as FlagKey<Boolean>,
            currentValue = currentValue as Boolean,
            onValueChange = onValueChange as (FlagKey<Boolean>, Boolean) -> Unit,
            cardStyle = cardStyle,
            modifier = modifier,
        )
    }
}

/**
 * The UI layout for a boolean backed flag key.
 */
@Composable
private fun BooleanFlagItem(
    label: String,
    key: FlagKey<Boolean>,
    currentValue: Boolean,
    onValueChange: (key: FlagKey<Boolean>, value: Boolean) -> Unit,
    cardStyle: CardStyle,
    modifier: Modifier = Modifier,
) {
    BitwardenSwitch(
        label = label,
        isChecked = currentValue,
        onCheckedChange = { onValueChange(key, it) },
        cardStyle = cardStyle,
        modifier = modifier,
    )
}

@Composable
private fun <T : Any> FlagKey<T>.getDisplayLabel(): String = when (this) {
    FlagKey.DummyBoolean,
    is FlagKey.DummyInt,
    FlagKey.DummyString,
        -> this.keyName

    FlagKey.NoLogoutOnKdfChange -> stringResource(BitwardenString.avoid_logout_on_kdf_change)
    FlagKey.BitwardenAuthenticationEnabled -> {
        stringResource(BitwardenString.bitwarden_authentication_enabled)
    }

    FlagKey.CardScanner -> stringResource(BitwardenString.scan_card)
    FlagKey.ManageDevices -> stringResource(BitwardenString.manage_devices)
    FlagKey.AttachmentUpdates -> stringResource(BitwardenString.attachment_updates)
    FlagKey.V2EncryptionJitPassword -> stringResource(BitwardenString.v2_encryption_jit_password)
    FlagKey.V2EncryptionKeyConnector -> stringResource(BitwardenString.v2_encryption_key_connector)
    FlagKey.V2EncryptionPassword -> stringResource(BitwardenString.v2_encryption_password)
    FlagKey.V2EncryptionTde -> stringResource(BitwardenString.v2_encryption_tde)
    FlagKey.NewItemTypes -> stringResource(BitwardenString.new_item_types)
    FlagKey.FillAssistTargetingRules -> stringResource(BitwardenString.fill_assist_targeting_rules)
    FlagKey.DebugDisableSelfHostPremiumCheck -> {
        stringResource(BitwardenString.debug_disable_self_host_premium_check)
    }

    FlagKey.FedRamp -> stringResource(BitwardenString.fed_ramp)
    FlagKey.Vfo1Foundation -> stringResource(BitwardenString.vfo1_foundation)
    FlagKey.SendControls -> stringResource(BitwardenString.send_controls)
    FlagKey.SendControlsExistingSends -> {
        stringResource(BitwardenString.send_controls_existing_sends)
    }

    FlagKey.IdentityAutofill -> stringResource(BitwardenString.identity_autofill)
    FlagKey.SdkPinUnlock -> stringResource(BitwardenString.sdk_pin_unlock)
    FlagKey.SdkPreLogin -> stringResource(BitwardenString.sdk_pre_login)
    FlagKey.SdkCipherOperations -> stringResource(BitwardenString.sdk_cipher_operations)
    FlagKey.UpdatedOnboardingFlow -> stringResource(BitwardenString.updated_onboarding_flow)
    FlagKey.AutofillImprovements -> stringResource(BitwardenString.autofill_improvements)
    FlagKey.AutofillOffBanner -> stringResource(BitwardenString.autofill_off_banner)
    FlagKey.DesktopAutoType -> stringResource(BitwardenString.desktop_auto_type)
    FlagKey.P384Passkeys -> stringResource(BitwardenString.p384_passkeys)
    FlagKey.P521Passkeys -> stringResource(BitwardenString.p521_passkeys)
    FlagKey.MlDsaPasskeys -> stringResource(BitwardenString.ml_dsa_passkeys)
    FlagKey.ReversePremiumTrial -> stringResource(BitwardenString.reverse_premium_trial)
}
