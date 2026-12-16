package com.x8bit.bitwarden.data.auth.repository.util

import com.bitwarden.core.MasterPasswordUnlockData
import com.bitwarden.data.repository.util.toEnvironmentUrlsOrDefault
import com.bitwarden.network.model.KdfJson
import com.bitwarden.network.model.KdfTypeJson
import com.bitwarden.network.model.MasterPasswordUnlockDataJson
import com.bitwarden.network.model.OrganizationType
import com.bitwarden.network.model.SyncResponseJson
import com.bitwarden.network.model.UserDecryptionOptionsJson
import com.bitwarden.policies.Policy
import com.bitwarden.policies.PolicyType
import com.bitwarden.ui.platform.base.util.toHexColorRepresentation
import com.x8bit.bitwarden.data.auth.datasource.disk.model.AccountJson
import com.x8bit.bitwarden.data.auth.datasource.disk.model.ForcePasswordResetReason
import com.x8bit.bitwarden.data.auth.datasource.disk.model.OnboardingStatus
import com.x8bit.bitwarden.data.auth.datasource.disk.model.UserStateJson
import com.x8bit.bitwarden.data.auth.datasource.sdk.util.toKdfRequestModel
import com.x8bit.bitwarden.data.auth.repository.model.UserAccountTokens
import com.x8bit.bitwarden.data.auth.repository.model.UserKeyConnectorState
import com.x8bit.bitwarden.data.auth.repository.model.UserOrganizations
import com.x8bit.bitwarden.data.auth.repository.model.UserState
import com.x8bit.bitwarden.data.auth.repository.model.VaultUnlockType
import com.x8bit.bitwarden.data.auth.util.KdfParamsConstants.DEFAULT_PBKDF2_ITERATIONS
import com.x8bit.bitwarden.data.platform.manager.model.FirstTimeState
import com.x8bit.bitwarden.data.vault.repository.model.VaultUnlockData
import com.x8bit.bitwarden.data.vault.repository.util.statusFor
import java.time.Clock

/**
 * Updates the given [UserStateJson] with the data from the [syncResponse] to return a new
 * [UserStateJson]. The original will be returned if the sync response does not match any accounts
 * in the [UserStateJson].
 */
fun UserStateJson.toUpdatedUserStateJson(
    syncResponse: SyncResponseJson,
): UserStateJson {
    val syncProfile = syncResponse.profile
    val userId = syncProfile.id
    val account = this.accounts[userId] ?: return this
    val profile = account.profile
    val masterPasswordUnlockKdf = syncResponse.userDecryption?.masterPasswordUnlock?.kdf
    val userDecryptionOptions = syncResponse
        .userDecryption
        ?.let { syncUserDecryption ->
            profile
                .userDecryptionOptions
                ?.copy(
                    hasMasterPassword = syncUserDecryption.masterPasswordUnlock != null,
                    masterPasswordUnlock = syncUserDecryption.masterPasswordUnlock,
                )
                ?: UserDecryptionOptionsJson(
                    hasMasterPassword = syncUserDecryption.masterPasswordUnlock != null,
                    trustedDeviceUserDecryptionOptions = null,
                    keyConnectorUserDecryptionOptions = null,
                    masterPasswordUnlock = syncUserDecryption.masterPasswordUnlock,
                )
        }
        ?: profile
            .userDecryptionOptions
            ?.copy(
                hasMasterPassword = false,
                masterPasswordUnlock = null,
            )
    val forcePasswordResetReason = syncProfile.getForcePasswordResetReason(
        userDecryptionOptions = userDecryptionOptions,
        previousForcePasswordResetReason = profile.forcePasswordResetReason,
    )
    val updatedProfile = profile.copy(
        forcePasswordResetReason = forcePasswordResetReason,
        avatarColorHex = syncProfile.avatarColor,
        stamp = syncProfile.securityStamp,
        hasPremiumPersonally = syncProfile.isPremium,
        hasPremiumFromOrganization = syncProfile.isPremiumFromOrganization,
        isTwoFactorEnabled = syncProfile.isTwoFactorEnabled,
        creationDate = syncProfile.creationDate,
        premiumTrialEndDate = syncProfile.premiumTrialEndDate,
        userDecryptionOptions = userDecryptionOptions,
        kdfType = masterPasswordUnlockKdf?.kdfType ?: profile.kdfType,
        kdfIterations = masterPasswordUnlockKdf?.iterations ?: profile.kdfIterations,
        kdfMemory = masterPasswordUnlockKdf?.memory ?: profile.kdfMemory,
        kdfParallelism = masterPasswordUnlockKdf?.parallelism ?: profile.kdfParallelism,
    )
    val updatedAccount = account.copy(profile = updatedProfile)
    return this.copy(
        accounts = accounts
            .toMutableMap()
            .apply { replace(userId, updatedAccount) },
    )
}

private fun SyncResponseJson.Profile.getForcePasswordResetReason(
    userDecryptionOptions: UserDecryptionOptionsJson?,
    previousForcePasswordResetReason: ForcePasswordResetReason?,
): ForcePasswordResetReason? {
    val hasManageResetPasswordPermission = this.organizations.orEmpty().any {
        it.type == OrganizationType.OWNER ||
            it.type == OrganizationType.ADMIN ||
            it.permissions.shouldManageResetPassword
    }
    // This reason only applies to TDE users. Key Connector users who are promoted to an
    // owner or admin role must not be forced to set a master password.
    val isTdeUser = userDecryptionOptions?.trustedDeviceUserDecryptionOptions != null
    return ForcePasswordResetReason
        .TDE_USER_WITHOUT_PASSWORD_HAS_PASSWORD_RESET_PERMISSION
        .takeIf {
            isTdeUser &&
                !userDecryptionOptions.hasMasterPassword &&
                hasManageResetPasswordPermission
        }
        ?: previousForcePasswordResetReason
}

/**
 * Updates the [UserStateJson] by setting the `forcePasswordResetReason` value for the given
 * [userId]. If the user is not present in the `UserStateJson`, nothing is updated.
 */
fun UserStateJson.updateForcePasswordReset(
    userId: String,
    reason: ForcePasswordResetReason?,
): UserStateJson {
    val account = accounts[userId] ?: return this
    val profile = account.profile
    val updatedProfile = profile.copy(forcePasswordResetReason = reason)
    val updatedAccount = account.copy(profile = updatedProfile)
    return this.copy(
        accounts = accounts
            .toMutableMap()
            .apply { replace(userId, updatedAccount) },
    )
}

/**
 * Updates the [UserStateJson] by setting the `hasMasterPassword` and `masterPasswordUnlock` values
 * for the given [userId]. If the user is not present in the `UserStateJson`, nothing is updated.
 */
fun UserStateJson.updateMasterPasswordUnlock(
    userId: String,
    masterPasswordUnlock: MasterPasswordUnlockData?,
): UserStateJson {
    val account = accounts[userId] ?: return this
    val profile = account.profile
    val userDecryptionOptions = profile.userDecryptionOptions
    val masterPasswordUnlockJson = masterPasswordUnlock?.let {
        MasterPasswordUnlockDataJson(
            salt = it.salt,
            kdf = it.kdf.toKdfRequestModel(),
            masterKeyWrappedUserKey = it.masterKeyWrappedUserKey,
            containedKeyId = it.containedKeyId,
        )
    }
    val updatedProfile = profile.copy(
        userDecryptionOptions = userDecryptionOptions
            ?.copy(
                hasMasterPassword = masterPasswordUnlockJson != null,
                masterPasswordUnlock = masterPasswordUnlockJson,
            )
            ?: UserDecryptionOptionsJson(
                hasMasterPassword = masterPasswordUnlockJson != null,
                keyConnectorUserDecryptionOptions = null,
                trustedDeviceUserDecryptionOptions = null,
                masterPasswordUnlock = masterPasswordUnlockJson,
            ),
    )
    val updatedAccount = account.copy(profile = updatedProfile)
    return this.copy(
        accounts = accounts
            .toMutableMap()
            .apply { replace(userId, updatedAccount) },
    )
}

/**
 * Updates the [UserStateJson] by setting the KDF values for the given [userId]. If the user is
 * not present in the `UserStateJson`, nothing is updated.
 */
fun UserStateJson.updateKdf(
    userId: String,
    kdf: KdfJson?,
): UserStateJson {
    val account = accounts[userId] ?: return this
    val profile = account.profile
    val updatedProfile = profile.copy(
        kdfType = kdf?.kdfType,
        kdfIterations = kdf?.iterations,
        kdfMemory = kdf?.memory,
        kdfParallelism = kdf?.parallelism,
    )
    val updatedAccount = account.copy(profile = updatedProfile)
    return this.copy(
        accounts = accounts
            .toMutableMap()
            .apply { replace(userId, updatedAccount) },
    )
}

/**
 * Updates the KDF settings of the user with the given [userId] to minimum requirements. If the
 * user is not present in the [UserStateJson], nothing is updated.
 */
fun UserStateJson.toUserStateJsonKdfUpdatedMinimums(userId: String): UserStateJson =
    this.updateKdf(
        userId = userId,
        kdf = KdfJson(
            kdfType = KdfTypeJson.PBKDF2_SHA256,
            iterations = DEFAULT_PBKDF2_ITERATIONS,
            memory = null,
            parallelism = null,
        ),
    )

/**
 * Converts the given [UserStateJson] to a [UserState] using the given [vaultState].
 *
 * When [isReversePremiumTrialEnabled] is `false`, the stored reverse Premium trial end date is
 * ignored, so no account is reported as being in a trial or as Premium because of one.
 */
@Suppress("LongParameterList", "LongMethod")
fun UserStateJson.toUserState(
    vaultState: List<VaultUnlockData>,
    userAccountTokens: List<UserAccountTokens>,
    userOrganizationsList: List<UserOrganizations>,
    userIsUsingKeyConnectorList: List<UserKeyConnectorState>,
    hasPendingAccountAddition: Boolean,
    onboardingStatus: OnboardingStatus?,
    firstTimeState: FirstTimeState,
    isBiometricsEnabledProvider: (userId: String) -> Boolean,
    vaultUnlockTypeProvider: (userId: String) -> VaultUnlockType,
    isDeviceTrustedProvider: (userId: String) -> Boolean,
    getUserPolicies: (userId: String, policy: PolicyType) -> List<Policy>,
    isReversePremiumTrialEnabled: Boolean,
    clock: Clock,
): UserState =
    UserState(
        activeUserId = this.activeUserId,
        accounts = this
            .accounts
            .values
            .map { accountJson ->
                val profile = accountJson.profile
                val userId = profile.userId
                val vaultUnlocked = vaultState.statusFor(userId) == VaultUnlockData.Status.UNLOCKED
                val needsPasswordReset = profile.forcePasswordResetReason != null
                val decryptionOptions = profile.userDecryptionOptions
                val trustedDeviceOptions = decryptionOptions?.trustedDeviceUserDecryptionOptions
                val keyConnectorOptions = decryptionOptions?.keyConnectorUserDecryptionOptions
                val organizations = userOrganizationsList
                    .find { it.userId == userId }
                    ?.organizations
                    .orEmpty()
                val hasManageResetPasswordPermission = organizations.any {
                    it.role == OrganizationType.OWNER ||
                        it.role == OrganizationType.ADMIN ||
                        it.shouldManageResetPassword
                }
                val trustedDevice = trustedDeviceOptions?.let {
                    UserState.TrustedDevice(
                        isDeviceTrusted = isDeviceTrustedProvider(userId),
                        hasAdminApproval = it.hasAdminApproval,
                        hasLoginApprovingDevice = it.hasLoginApprovingDevice,
                        hasResetPasswordPermission = it.hasManageResetPasswordPermission,
                    )
                }
                // If a user does not have a Master Password we want to check if they have another
                // method for unlocking the vault. A TDE user needs a password only if they have
                // the reset password permission via their organization(s). A Key Connector user
                // never needs one, even after being promoted to owner or admin. Any other user
                // without a password needs to set one.
                val userNeedsMasterPassword = when {
                    trustedDevice != null -> hasManageResetPasswordPermission
                    keyConnectorOptions != null -> false
                    else -> true
                }
                val needsMasterPassword = decryptionOptions?.hasMasterPassword == false &&
                    userNeedsMasterPassword

                // The trial is ignored while the reverse Premium trial feature flag is off.
                val premiumTrialEndDate = profile
                    .premiumTrialEndDate
                    .takeIf { isReversePremiumTrialEnabled }
                val isPremiumTrialActive = premiumTrialEndDate != null &&
                    profile.isPremiumTrialActive(clock = clock)

                val hasPersonalOwnershipRestrictedOrg = getUserPolicies(
                    userId,
                    PolicyType.ORGANIZATION_DATA_OWNERSHIP,
                )
                    .any { it.enabled }

                val hasPersonalVaultExportRestrictedOrg = getUserPolicies(
                    userId,
                    PolicyType.DISABLE_PERSONAL_VAULT_EXPORT,
                )
                    .any { it.enabled }

                UserState.Account(
                    userId = userId,
                    name = profile.name,
                    email = profile.email,
                    avatarColorHex = profile.avatarColorHex ?: userId.toHexColorRepresentation(),
                    environment = accountJson
                        .settings
                        .environmentUrlData
                        .toEnvironmentUrlsOrDefault(),
                    isPremium = profile.hasPremiumPersonally == true ||
                        profile.hasPremiumFromOrganization == true ||
                        isPremiumTrialActive,
                    isPremiumFromSelf = profile.hasPremiumPersonally == true,
                    isLoggedIn = userAccountTokens
                        .find { it.userId == userId }
                        ?.isLoggedIn == true,
                    isVaultUnlocked = vaultUnlocked,
                    needsPasswordReset = needsPasswordReset,
                    organizations = organizations,
                    isBiometricsEnabled = isBiometricsEnabledProvider(userId),
                    vaultUnlockType = vaultUnlockTypeProvider(userId),
                    needsMasterPassword = needsMasterPassword,
                    hasMasterPassword = decryptionOptions?.hasMasterPassword != false,
                    trustedDevice = trustedDevice,
                    isUsingKeyConnector = userIsUsingKeyConnectorList
                        .find { it.userId == userId }
                        ?.isUsingKeyConnector == true,
                    // If the user exists with no onboarding status we can assume they have been
                    // using the app prior to the release of the onboarding flow.
                    onboardingStatus = onboardingStatus ?: OnboardingStatus.COMPLETE,
                    firstTimeState = firstTimeState,
                    isExportable = !hasPersonalOwnershipRestrictedOrg &&
                        !hasPersonalVaultExportRestrictedOrg,
                    creationDate = profile.creationDate,
                    isPremiumTrialActive = isPremiumTrialActive,
                    premiumTrialEndDate = premiumTrialEndDate,
                )
            },
        hasPendingAccountAddition = hasPendingAccountAddition,
    )

/**
 * Returns `true` when this profile is in a reverse Premium trial that has not ended yet according
 * to the [clock]. A user who has Premium from a subscription or an organization is never
 * considered to be in a trial.
 */
fun AccountJson.Profile.isPremiumTrialActive(clock: Clock): Boolean =
    this.hasPremiumPersonally != true &&
        this.hasPremiumFromOrganization != true &&
        this.premiumTrialEndDate?.isAfter(clock.instant()) == true
