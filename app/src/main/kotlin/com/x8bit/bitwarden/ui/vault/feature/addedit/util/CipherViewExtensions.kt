@file:Suppress("TooManyFunctions")

package com.x8bit.bitwarden.ui.vault.feature.addedit.util

import com.bitwarden.collections.CollectionType
import com.bitwarden.collections.CollectionView
import com.bitwarden.core.data.util.toFormattedDateTimeStyle
import com.bitwarden.core.util.persistentListOfNotNull
import com.bitwarden.ui.platform.model.TotpData
import com.bitwarden.ui.platform.resource.BitwardenString
import com.bitwarden.ui.util.asText
import com.bitwarden.vault.CipherRepromptType
import com.bitwarden.vault.CipherType
import com.bitwarden.vault.CipherView
import com.bitwarden.vault.Fido2CredentialView
import com.bitwarden.vault.FieldType
import com.bitwarden.vault.FieldView
import com.bitwarden.vault.FolderView
import com.bitwarden.vault.LoginUriView
import com.x8bit.bitwarden.data.auth.repository.model.Organization
import com.x8bit.bitwarden.data.auth.repository.model.UserState
import com.x8bit.bitwarden.ui.platform.manager.resource.ResourceManager
import com.x8bit.bitwarden.ui.vault.feature.addedit.VaultAddEditState
import com.x8bit.bitwarden.ui.vault.feature.addedit.model.UriItem
import com.x8bit.bitwarden.ui.vault.feature.util.toDesktopAppDisplayOrNull
import com.x8bit.bitwarden.ui.vault.model.VaultAddEditType
import com.x8bit.bitwarden.ui.vault.model.VaultBankAccountType
import com.x8bit.bitwarden.ui.vault.model.VaultCardBrand
import com.x8bit.bitwarden.ui.vault.model.VaultCardExpirationMonth
import com.x8bit.bitwarden.ui.vault.model.VaultCollection
import com.x8bit.bitwarden.ui.vault.model.VaultIdentityTitle
import com.x8bit.bitwarden.ui.vault.model.VaultLinkedFieldType.Companion.fromId
import com.x8bit.bitwarden.ui.vault.model.findVaultCardBrandWithNameOrNull
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.toImmutableList
import java.time.Clock
import java.time.format.FormatStyle
import java.util.UUID

/**
 * Transforms [CipherView] into [VaultAddEditState.ViewState].
 */
@Suppress("LongMethod", "LongParameterList")
fun CipherView.toViewState(
    isClone: Boolean,
    isPremium: Boolean,
    isIndividualVaultDisabled: Boolean,
    totpData: TotpData?,
    resourceManager: ResourceManager,
    clock: Clock,
    canDelete: Boolean,
    canAssignToCollections: Boolean,
    isDesktopAutoTypeEnabled: Boolean,
): VaultAddEditState.ViewState =
    VaultAddEditState.ViewState.Content(
        type = when (type) {
            CipherType.LOGIN -> {
                VaultAddEditState.ViewState.Content.ItemType.Login(
                    username = login?.username.orEmpty(),
                    password = login?.password.orEmpty(),
                    totp = totpData?.uri ?: login?.totp,
                    canViewPassword = this.viewPassword,
                    canEditItem = this.edit,
                    uriList = login?.uris.toUriItems(
                        isDesktopAutoTypeEnabled = isDesktopAutoTypeEnabled,
                    ),
                    fido2CredentialCreationDateTime = login
                        ?.fido2Credentials
                        .getPrimaryFido2CredentialOrNull(isClone)
                        ?.getCreationDateTime(clock),
                )
            }

            CipherType.SECURE_NOTE -> VaultAddEditState.ViewState.Content.ItemType.SecureNotes
            CipherType.CARD -> VaultAddEditState.ViewState.Content.ItemType.Card(
                cardHolderName = card?.cardholderName.orEmpty(),
                number = card?.number.orEmpty(),
                brand = card?.brand.toBrandOrDefault(),
                expirationMonth = card?.expMonth.toExpirationMonthOrDefault(),
                expirationYear = card?.expYear.orEmpty(),
                securityCode = card?.code.orEmpty(),
            )

            CipherType.IDENTITY -> VaultAddEditState.ViewState.Content.ItemType.Identity(
                selectedTitle = identity?.title.toTitleOrDefault(),
                firstName = identity?.firstName.orEmpty(),
                middleName = identity?.middleName.orEmpty(),
                lastName = identity?.lastName.orEmpty(),
                username = identity?.username.orEmpty(),
                company = identity?.company.orEmpty(),
                ssn = identity?.ssn.orEmpty(),
                passportNumber = identity?.passportNumber.orEmpty(),
                licenseNumber = identity?.licenseNumber.orEmpty(),
                email = identity?.email.orEmpty(),
                phone = identity?.phone.orEmpty(),
                address1 = identity?.address1.orEmpty(),
                address2 = identity?.address2.orEmpty(),
                address3 = identity?.address3.orEmpty(),
                city = identity?.city.orEmpty(),
                state = identity?.state.orEmpty(),
                zip = identity?.postalCode.orEmpty(),
                country = identity?.country.orEmpty(),
            )

            CipherType.SSH_KEY -> VaultAddEditState.ViewState.Content.ItemType.SshKey(
                publicKey = sshKey?.publicKey.orEmpty(),
                privateKey = sshKey?.privateKey.orEmpty(),
                fingerprint = sshKey?.fingerprint.orEmpty(),
            )

            CipherType.BANK_ACCOUNT -> VaultAddEditState.ViewState.Content.ItemType.BankAccount(
                bankName = bankAccount?.bankName.orEmpty(),
                nameOnAccount = bankAccount?.nameOnAccount.orEmpty(),
                accountType = bankAccount?.accountType.toBankAccountTypeOrDefault(),
                accountNumber = bankAccount?.accountNumber.orEmpty(),
                routingNumber = bankAccount?.routingNumber.orEmpty(),
                branchNumber = bankAccount?.branchNumber.orEmpty(),
                pin = bankAccount?.pin.orEmpty(),
                swiftCode = bankAccount?.swiftCode.orEmpty(),
                iban = bankAccount?.iban.orEmpty(),
                bankContactPhone = bankAccount?.bankContactPhone.orEmpty(),
            )

            CipherType.DRIVERS_LICENSE -> {
                VaultAddEditState.ViewState.Content.ItemType.License(
                    firstName = driversLicense?.firstName.orEmpty(),
                    middleName = driversLicense?.middleName.orEmpty(),
                    lastName = driversLicense?.lastName.orEmpty(),
                    licenseNumber = driversLicense?.licenseNumber.orEmpty(),
                    issuingCountry = driversLicense?.issuingCountry.orEmpty(),
                    issuingState = driversLicense?.issuingState.orEmpty(),
                    expirationDate = driversLicense?.expirationDate,
                    licenseClass = driversLicense?.licenseClass.orEmpty(),
                    dateOfBirth = driversLicense?.dateOfBirth,
                    issuingAuthority = driversLicense?.issuingAuthority.orEmpty(),
                    issueDate = driversLicense?.issueDate,
                )
            }

            CipherType.PASSPORT -> VaultAddEditState.ViewState.Content.ItemType.Passport(
                givenName = passport?.givenName.orEmpty(),
                surname = passport?.surname.orEmpty(),
                dateOfBirth = passport?.dateOfBirth,
                sex = passport?.sex.orEmpty(),
                birthPlace = passport?.birthPlace.orEmpty(),
                nationality = passport?.nationality.orEmpty(),
                passportNumber = passport?.passportNumber.orEmpty(),
                passportType = passport?.passportType.orEmpty(),
                nationalIdentificationNumber = passport?.nationalIdentificationNumber.orEmpty(),
                issuingCountry = passport?.issuingCountry.orEmpty(),
                issuingAuthority = passport?.issuingAuthority.orEmpty(),
                issueDate = passport?.issueDate,
                expirationDate = passport?.expirationDate,
            )
        },
        common = VaultAddEditState.ViewState.Content.Common(
            originalCipher = this,
            name = name.appendCloneTextIfRequired(
                isClone = isClone,
                resourceManager = resourceManager,
            ),
            favorite = this.favorite,
            masterPasswordReprompt = this.reprompt == CipherRepromptType.PASSWORD,
            notes = this.notes.orEmpty(),
            availableOwners = persistentListOf(),
            hasOrganizations = false,
            customFieldData = this.fields.orEmpty().map { it.toCustomField() },
            canDelete = canDelete,
            canAssignToCollections = canAssignToCollections,
            archiveCalloutText = if (this.archivedDate != null && isPremium) {
                BitwardenString.this_item_is_archived.asText()
            } else if (this.archivedDate != null) {
                BitwardenString
                    .this_item_is_archived_saving_changes_will_restore_it_to_your_vault
                    .asText()
            } else {
                null
            },
        ),
        isIndividualVaultDisabled = isIndividualVaultDisabled,
    )

/**
 * Adds Folder and Owner data to [VaultAddEditState.ViewState].
 */
@Suppress("LongMethod", "LongParameterList")
fun VaultAddEditState.ViewState.appendFolderAndOwnerData(
    folderViewList: List<FolderView>,
    collectionViewList: List<CollectionView>,
    activeAccount: UserState.Account,
    isIndividualVaultDisabled: Boolean,
    resourceManager: ResourceManager,
    defaultOrganizationId: String? = null,
    defaultCollectionId: String? = null,
    shouldApplyDefaults: Boolean = false,
    shouldPreserveSelection: Boolean = false,
    ownershipPolicyOrgIds: Set<String> = emptySet(),
): VaultAddEditState.ViewState {
    return (this as? VaultAddEditState.ViewState.Content)?.let { currentContentState ->
        val enabledOrganizations = activeAccount.organizations.filter { it.isEnabled }
        val originalCipher = currentContentState.common.originalCipher
        val eligibleOrganizations = if (originalCipher == null) {
            enabledOrganizations.eligibleForOwnershipPolicy(
                ownershipPolicyOrgIds = ownershipPolicyOrgIds,
            )
        } else {
            enabledOrganizations
        }
        val defaults = DefaultOwnershipOptions(
            defaultOrganizationId = defaultOrganizationId,
            defaultCollectionId = defaultCollectionId,
            shouldApplyDefaults = shouldApplyDefaults,
            shouldPreserveSelection = shouldPreserveSelection,
            ownershipPolicyOrgIds = ownershipPolicyOrgIds,
        )
        val resolvedSelectedOwnerId = resolveOwnerId(
            common = currentContentState.common,
            collectionViewList = collectionViewList,
            activeAccount = activeAccount,
            isIndividualVaultDisabled = isIndividualVaultDisabled,
            defaults = defaults,
        )
        val resolvedSelectedCollectionId = if (originalCipher == null && !shouldPreserveSelection) {
            resolveAddModeCollectionId(
                contextualCollectionId = currentContentState.common.selectedCollectionId,
                collectionViewList = collectionViewList,
                effectiveOwnerId = resolvedSelectedOwnerId,
                isIndividualVaultDisabled = isIndividualVaultDisabled,
                defaults = defaults,
            )
        } else {
            null
        }
        val preservedCollectionIds = if (shouldPreserveSelection) {
            currentContentState.common.preservedCollectionIdsByOwner()
        } else {
            null
        }
        currentContentState.copy(
            common = currentContentState.common.copy(
                selectedFolderId = folderViewList.toSelectedFolderId(cipherView = originalCipher)
                    ?: currentContentState.common.selectedFolderId,
                availableFolders = folderViewList.toAvailableFolders(
                    resourceManager = resourceManager,
                ),
                selectedOwnerId = resolvedSelectedOwnerId,
                availableOwners = activeAccount.toAvailableOwners(
                    collectionViewList = collectionViewList,
                    cipherView = originalCipher,
                    isIndividualVaultDisabled = isIndividualVaultDisabled,
                    selectedOwnerId = resolvedSelectedOwnerId,
                    selectedCollectionId = resolvedSelectedCollectionId,
                    preservedCollectionIdsByOwner = preservedCollectionIds,
                    allowedOrganizationIds = eligibleOrganizations.map { it.id }.toSet(),
                ),
                isUnlockWithPasswordEnabled = activeAccount.hasMasterPassword,
                hasOrganizations = eligibleOrganizations.isNotEmpty(),
            ),
        )
    } ?: this
}

/**
 * Retrieves the default user collection from a list of [CollectionView]s, but only if the
 * individual vault is disabled.
 *
 * This is used to pre-select the default collection for a new item when the user is part of an
 * organization and the "Individual Vault" policy is enabled, which prevents them from creating
 * items in their personal vault.
 *
 * @param isIndividualVaultDisabled A boolean indicating if the policy disabling the individual
 * vault is active.
 *
 * @return The [CollectionView] corresponding to the default user collection if the individual vault
 * is disabled, otherwise `null`.
 */
fun List<CollectionView>.getDefaultCollectionViewOrNull(
    isIndividualVaultDisabled: Boolean,
): CollectionView? =
    if (isIndividualVaultDisabled) {
        firstOrNull { it.type == CollectionType.DEFAULT_USER_COLLECTION }
    } else {
        null
    }

/**
 * Validates a [CipherView] otherwise returning a [VaultAddEditState.ViewState.Error].
 */
fun CipherView?.validateCipherOrReturnErrorState(
    currentAccount: UserState.Account?,
    vaultAddEditType: VaultAddEditType,
    lambda: (
        currentAccount: UserState.Account,
        cipherView: CipherView?,
    ) -> VaultAddEditState.ViewState,
): VaultAddEditState.ViewState =
    if (currentAccount == null ||
        (vaultAddEditType is VaultAddEditType.EditItem && this == null)
    ) {
        VaultAddEditState.ViewState.Error(BitwardenString.generic_error_message.asText())
    } else {
        lambda(currentAccount, this)
    }

private fun List<FolderView>.toSelectedFolderId(cipherView: CipherView?): String? =
    cipherView
        ?.folderId
        ?.takeIf { id -> id in map { it.id } }

/**
 * Maps a list of [FolderView]s to a list of available [VaultAddEditState.Folder]s with
 * a default first item of "None."
 */
fun List<FolderView>.toAvailableFolders(
    resourceManager: ResourceManager,
): List<VaultAddEditState.Folder> =
    listOf(
        VaultAddEditState.Folder(
            id = null,
            name = resourceManager.getString(BitwardenString.folder_none),
        ),
    )
        .plus(
            map { VaultAddEditState.Folder(name = it.name, id = it.id) },
        )

private data class DefaultOwnershipOptions(
    val defaultOrganizationId: String?,
    val defaultCollectionId: String?,
    val shouldApplyDefaults: Boolean,
    val shouldPreserveSelection: Boolean,
    val ownershipPolicyOrgIds: Set<String> = emptySet(),
)

private fun List<Organization>.eligibleForOwnershipPolicy(
    ownershipPolicyOrgIds: Set<String>,
): List<Organization> {
    val policyOrgs = filter { it.id in ownershipPolicyOrgIds }
    return if (policyOrgs.isNotEmpty()) policyOrgs else this
}

private fun VaultAddEditState.ViewState.Content.Common.preservedCollectionIdsByOwner():
    Map<String?, Set<String>> =
    availableOwners.associate { owner ->
        owner.id to owner.collections.filter { it.isSelected }.map { it.id }.toSet()
    }

private fun resolveOwnerId(
    common: VaultAddEditState.ViewState.Content.Common,
    collectionViewList: List<CollectionView>,
    activeAccount: UserState.Account,
    isIndividualVaultDisabled: Boolean,
    defaults: DefaultOwnershipOptions,
): String? {
    val enabledOrganizations = activeAccount.organizations.filter { it.isEnabled }
    val eligibleOrganizations = enabledOrganizations.eligibleForOwnershipPolicy(
        ownershipPolicyOrgIds = defaults.ownershipPolicyOrgIds,
    )
    val originalCipher = common.originalCipher
    return when {
        defaults.shouldPreserveSelection -> {
            common
                .selectedOwnerId
                ?.takeIf { id -> eligibleOrganizations.any { it.id == id } }
                ?: eligibleOrganizations.firstOrNull()?.id.takeIf { isIndividualVaultDisabled }
        }

        originalCipher != null -> {
            activeAccount.toSelectedOwnerId(cipherView = originalCipher)
                ?: resolvePolicyFallbackOwnerId(
                    collectionViewList = collectionViewList,
                    enabledOrganizations = enabledOrganizations,
                    isIndividualVaultDisabled = isIndividualVaultDisabled,
                    allowFirstOrgFallback = false,
                )
        }

        else -> {
            resolveAddModeOwnerId(
                contextualCollectionId = common.selectedCollectionId,
                collectionViewList = collectionViewList,
                enabledOrganizations = eligibleOrganizations,
                isIndividualVaultDisabled = isIndividualVaultDisabled,
                defaults = defaults,
            )
        }
    }
}

private fun resolvePolicyFallbackOwnerId(
    collectionViewList: List<CollectionView>,
    enabledOrganizations: List<Organization>,
    isIndividualVaultDisabled: Boolean,
    allowFirstOrgFallback: Boolean,
): String? {
    if (!isIndividualVaultDisabled) return null
    val enabledOrgIds = enabledOrganizations.map { it.id }.toSet()
    return collectionViewList
        .filter { it.organizationId in enabledOrgIds }
        .getDefaultCollectionViewOrNull(isIndividualVaultDisabled = true)
        ?.organizationId
        ?: enabledOrganizations.firstOrNull()?.id.takeIf { allowFirstOrgFallback }
}

private fun resolveAddModeOwnerId(
    contextualCollectionId: String?,
    collectionViewList: List<CollectionView>,
    enabledOrganizations: List<Organization>,
    isIndividualVaultDisabled: Boolean,
    defaults: DefaultOwnershipOptions,
): String? {
    val contextualOrgId = contextualCollectionId
        ?.let { id ->
            collectionViewList.firstOrNull { it.id == id && !it.readOnly }?.organizationId
        }
        ?.takeIf { orgId -> enabledOrganizations.any { it.id == orgId } }
    if (contextualOrgId != null) {
        return contextualOrgId
    }
    if (defaults.shouldApplyDefaults && defaults.defaultOrganizationId != null) {
        val validDefaultOrgId = defaults.defaultOrganizationId.takeIf { id ->
            enabledOrganizations.any { it.id == id }
        }
        if (validDefaultOrgId != null) {
            return validDefaultOrgId
        }
    }
    return resolvePolicyFallbackOwnerId(
        collectionViewList = collectionViewList,
        enabledOrganizations = enabledOrganizations,
        isIndividualVaultDisabled = isIndividualVaultDisabled,
        allowFirstOrgFallback = true,
    )
}

private fun resolveAddModeCollectionId(
    contextualCollectionId: String?,
    collectionViewList: List<CollectionView>,
    effectiveOwnerId: String?,
    isIndividualVaultDisabled: Boolean,
    defaults: DefaultOwnershipOptions,
): String? {
    val isValidContextual = contextualCollectionId != null &&
        effectiveOwnerId != null &&
        collectionViewList.any {
            it.id == contextualCollectionId &&
                it.organizationId == effectiveOwnerId &&
                !it.readOnly
        }
    if (isValidContextual) {
        return contextualCollectionId
    }
    if (defaults.shouldApplyDefaults && effectiveOwnerId != null) {
        val writableOrgCollections = collectionViewList.filter {
            !it.readOnly && it.organizationId == effectiveOwnerId && it.id != null
        }
        if (writableOrgCollections.size == 1) {
            return writableOrgCollections.single().id
        }
        val validDefaultCollectionId = defaults.defaultCollectionId?.takeIf { id ->
            writableOrgCollections.any { it.id == id }
        }
        if (validDefaultCollectionId != null) {
            return validDefaultCollectionId
        }
    }
    return resolvePolicyDefaultCollectionId(
        collectionViewList = collectionViewList,
        effectiveOwnerId = effectiveOwnerId,
        isIndividualVaultDisabled = isIndividualVaultDisabled,
        ownershipPolicyOrgIds = defaults.ownershipPolicyOrgIds,
    )
}

private fun resolvePolicyDefaultCollectionId(
    collectionViewList: List<CollectionView>,
    effectiveOwnerId: String?,
    isIndividualVaultDisabled: Boolean,
    ownershipPolicyOrgIds: Set<String>,
): String? {
    if (!isIndividualVaultDisabled || effectiveOwnerId == null) return null
    if (effectiveOwnerId !in ownershipPolicyOrgIds) return null
    return collectionViewList
        .filter { it.organizationId == effectiveOwnerId }
        .getDefaultCollectionViewOrNull(isIndividualVaultDisabled = true)
        ?.id
}

private fun UserState.Account.toSelectedOwnerId(cipherView: CipherView?): String? =
    cipherView
        ?.organizationId
        ?.takeIf { id -> id in organizations.filter { it.isEnabled }.map { it.id } }

@Suppress("LongParameterList")
private fun UserState.Account.toAvailableOwners(
    collectionViewList: List<CollectionView>,
    cipherView: CipherView?,
    isIndividualVaultDisabled: Boolean,
    selectedOwnerId: String? = null,
    selectedCollectionId: String? = null,
    preservedCollectionIdsByOwner: Map<String?, Set<String>>? = null,
    allowedOrganizationIds: Set<String> = organizations
        .filter { it.isEnabled }
        .map { it.id }
        .toSet(),
): ImmutableList<VaultAddEditState.Owner> =
    persistentListOfNotNull(
        VaultAddEditState
            .Owner(
                name = BitwardenString.my_vault.asText(),
                id = null,
                collections = emptyList(),
            )
            .takeUnless { isIndividualVaultDisabled },
        *organizations
            .filter { it.isEnabled && it.id in allowedOrganizationIds }
            .map { organization ->
                val preservedIds = preservedCollectionIdsByOwner?.get(organization.id)
                VaultAddEditState.Owner(
                    name = organization.name.asText(),
                    id = organization.id,
                    collections = collectionViewList
                        .filter { collection ->
                            collection.organizationId == organization.id &&
                                collection.id != null
                        }
                        .map { collection ->
                            VaultCollection(
                                id = collection.id.orEmpty(),
                                name = collection.name,
                                isSelected = (cipherView
                                    ?.collectionIds
                                    ?.contains(collection.id))
                                    ?: if (preservedCollectionIdsByOwner != null) {
                                        collection.id in preservedIds.orEmpty()
                                    } else {
                                        selectedCollectionId != null &&
                                            organization.id == selectedOwnerId &&
                                            collection.id == selectedCollectionId
                                    },
                                isDefaultUserCollection =
                                    collection.type == CollectionType.DEFAULT_USER_COLLECTION,
                            )
                        },
                )
            }
            .toTypedArray(),
    )

private fun FieldView.toCustomField() =
    when (this.type) {
        FieldType.TEXT -> VaultAddEditState.Custom.TextField(
            itemId = UUID.randomUUID().toString(),
            name = this.name.orEmpty(),
            value = this.value.orEmpty(),
        )

        FieldType.HIDDEN -> VaultAddEditState.Custom.HiddenField(
            itemId = UUID.randomUUID().toString(),
            name = this.name.orEmpty(),
            value = this.value.orEmpty(),
        )

        FieldType.BOOLEAN -> VaultAddEditState.Custom.BooleanField(
            itemId = UUID.randomUUID().toString(),
            name = this.name.orEmpty(),
            value = this.value.toBoolean(),
        )

        FieldType.LINKED -> VaultAddEditState.Custom.LinkedField(
            itemId = UUID.randomUUID().toString(),
            name = this.name.orEmpty(),
            vaultLinkedFieldType = fromId(requireNotNull(this.linkedId)),
        )
    }

private fun String?.toTitleOrDefault(): VaultIdentityTitle =
    VaultIdentityTitle
        .entries
        // Other clients may store the title with different casing (e.g. "Mr" instead of "MR"),
        // so the lookup ignores case to keep the title selected when the item is opened.
        .find { it.name.equals(this, ignoreCase = true) }
        ?: VaultIdentityTitle.SELECT

private fun String?.toBrandOrDefault(): VaultCardBrand =
    this
        ?.findVaultCardBrandWithNameOrNull()
        ?: VaultCardBrand.SELECT

private fun String?.toExpirationMonthOrDefault(): VaultCardExpirationMonth =
    VaultCardExpirationMonth
        .entries
        .find { it.number == this }
        ?: VaultCardExpirationMonth.SELECT

private fun String?.toBankAccountTypeOrDefault(): VaultBankAccountType =
    this?.let { VaultBankAccountType.parse(it) } ?: VaultBankAccountType.SELECT

private fun String.appendCloneTextIfRequired(
    isClone: Boolean,
    resourceManager: ResourceManager,
): String =
    if (isClone) {
        plus(" - ${resourceManager.getString(BitwardenString.clone)}")
    } else {
        this
    }

private fun List<LoginUriView>?.toUriItems(
    isDesktopAutoTypeEnabled: Boolean,
): ImmutableList<UriItem> =
    if (this.isNullOrEmpty()) {
        persistentListOf(
            UriItem(
                id = UUID.randomUUID().toString(),
                uri = "",
                desktopAppDisplay = null,
                match = null,
                checksum = null,
            ),
        )
    } else {
        this
            .map { loginUriView ->
                UriItem(
                    id = UUID.randomUUID().toString(),
                    uri = loginUriView.uri,
                    desktopAppDisplay = loginUriView.uri?.toDesktopAppDisplayOrNull()?.takeIf {
                        isDesktopAutoTypeEnabled
                    },
                    match = loginUriView.match,
                    checksum = loginUriView.uriChecksum,
                )
            }
            .toImmutableList()
    }

/**
 * Retrieves the cipher's primary (first) FIDO2 credential, or null if there is no FIDO2 credential
 * assigned.
 */
private fun List<Fido2CredentialView>?.getPrimaryFido2CredentialOrNull(
    isClone: Boolean,
): Fido2CredentialView? {
    if (isNullOrEmpty() || isClone) return null

    return first()
}

/**
 * Return the creation date and time of the primary FIDO2 credential, formatted as
 * "MMM d, yyyy, hh:mm a".
 */
private fun Fido2CredentialView.getCreationDateTime(clock: Clock) =
    BitwardenString.created_x.asText(
        creationDate.toFormattedDateTimeStyle(
            dateStyle = FormatStyle.MEDIUM,
            timeStyle = FormatStyle.SHORT,
            clock = clock,
        ),
    )
