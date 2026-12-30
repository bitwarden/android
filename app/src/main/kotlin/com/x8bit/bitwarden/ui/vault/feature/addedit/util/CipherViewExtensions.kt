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
 *
 * When adding a new item, the owner defaults in the following order: the organization of the
 * selected collection, the selected organization (e.g. from the vault filter), and finally the
 * default collection's organization. When editing, the owner is derived from the original cipher.
 */
@Suppress("LongParameterList")
fun VaultAddEditState.ViewState.appendFolderAndOwnerData(
    folderViewList: List<FolderView>,
    collectionViewList: List<CollectionView>,
    activeAccount: UserState.Account,
    isIndividualVaultDisabled: Boolean,
    resourceManager: ResourceManager,
    isVfo1FoundationEnabled: Boolean,
): VaultAddEditState.ViewState {
    return (this as? VaultAddEditState.ViewState.Content)?.let { currentContentState ->
        currentContentState.copy(
            common = currentContentState.common.copy(
                selectedFolderId = folderViewList.toSelectedFolderId(
                    cipherView = currentContentState.common.originalCipher,
                )
                    ?: currentContentState.common.selectedFolderId,
                availableFolders = folderViewList.toAvailableFolders(
                    resourceManager = resourceManager,
                ),
                selectedOwnerId = activeAccount
                    .toSelectedOwnerId(cipherView = currentContentState.common.originalCipher)
                    ?: collectionViewList
                        .firstOrNull { it.id == currentContentState.common.selectedCollectionId }
                        ?.organizationId
                    ?: activeAccount.toSelectedOrganizationOwnerIdOrNull(
                        cipherView = currentContentState.common.originalCipher,
                        selectedOrganizationId = currentContentState
                            .common
                            .selectedOrganizationId,
                    )
                    ?: collectionViewList
                        .getDefaultCollectionViewOrNull(
                            isIndividualVaultDisabled = isIndividualVaultDisabled,
                        )
                        ?.organizationId,
                availableOwners = activeAccount.toAvailableOwners(
                    collectionViewList = collectionViewList,
                    cipherView = currentContentState.common.originalCipher,
                    isIndividualVaultDisabled = isIndividualVaultDisabled,
                    isVfo1FoundationEnabled = isVfo1FoundationEnabled,
                    selectedCollectionId = currentContentState.common.selectedCollectionId
                        ?: collectionViewList
                            .getDefaultCollectionViewOrNull(
                                isIndividualVaultDisabled = isIndividualVaultDisabled,
                            )
                            ?.id,
                ),
                isUnlockWithPasswordEnabled = activeAccount.hasMasterPassword,
                hasOrganizations = activeAccount.organizations.isNotEmpty(),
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

private fun UserState.Account.toSelectedOwnerId(cipherView: CipherView?): String? =
    cipherView
        ?.organizationId
        ?.takeIf { id -> id in organizations.map { it.id } }

/**
 * Returns the [selectedOrganizationId] to use as the default owner, but only when adding a new
 * item (no original cipher) and the organization is one the account belongs to. Returns `null`
 * otherwise.
 */
private fun UserState.Account.toSelectedOrganizationOwnerIdOrNull(
    cipherView: CipherView?,
    selectedOrganizationId: String?,
): String? =
    selectedOrganizationId
        ?.takeIf { orgId ->
            cipherView == null && organizations.any { organization -> organization.id == orgId }
        }

private fun UserState.Account.toAvailableOwners(
    collectionViewList: List<CollectionView>,
    cipherView: CipherView?,
    isIndividualVaultDisabled: Boolean,
    isVfo1FoundationEnabled: Boolean,
    selectedCollectionId: String? = null,
): ImmutableList<VaultAddEditState.Owner> =
    persistentListOfNotNull(
        VaultAddEditState
            .Owner(
                name = if (isVfo1FoundationEnabled) {
                    BitwardenString.my_vault.asText()
                } else {
                    email.asText()
                },
                id = null,
                collections = emptyList(),
            )
            .takeUnless { isIndividualVaultDisabled },
        *organizations
            .map {
                VaultAddEditState.Owner(
                    name = it.name.asText(),
                    id = it.id,
                    collections = collectionViewList
                        .filter { collection ->
                            collection.organizationId == it.id &&
                                collection.id != null
                        }
                        .map { collection ->
                            VaultCollection(
                                id = collection.id.orEmpty(),
                                name = collection.name,
                                isSelected = (cipherView
                                    ?.collectionIds
                                    ?.contains(collection.id))
                                    ?: (selectedCollectionId != null &&
                                        collection.id == selectedCollectionId),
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
