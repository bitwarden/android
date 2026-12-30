package com.x8bit.bitwarden.ui.vault.feature.addedit.util

import com.bitwarden.collections.CollectionType
import com.bitwarden.data.repository.model.Environment
import com.bitwarden.ui.platform.resource.BitwardenString
import com.bitwarden.ui.util.asText
import com.bitwarden.vault.CardView
import com.bitwarden.vault.CipherRepromptType
import com.bitwarden.vault.CipherType
import com.bitwarden.vault.CipherView
import com.bitwarden.vault.FieldType
import com.bitwarden.vault.FieldView
import com.bitwarden.vault.IdentityView
import com.bitwarden.vault.LoginUriView
import com.bitwarden.vault.LoginView
import com.bitwarden.vault.PassportView
import com.bitwarden.vault.PasswordHistoryView
import com.bitwarden.vault.SecureNoteType
import com.bitwarden.vault.SecureNoteView
import com.bitwarden.vault.SshKeyView
import com.x8bit.bitwarden.data.auth.datasource.disk.model.OnboardingStatus
import com.x8bit.bitwarden.data.auth.repository.model.UserState
import com.x8bit.bitwarden.data.auth.repository.model.VaultUnlockType
import com.x8bit.bitwarden.data.auth.repository.model.createMockOrganization
import com.x8bit.bitwarden.data.platform.manager.model.FirstTimeState
import com.x8bit.bitwarden.data.platform.util.getDesktopAutotypePairingAppNameOrNull
import com.x8bit.bitwarden.data.vault.datasource.sdk.model.createMockCipherView
import com.x8bit.bitwarden.data.vault.datasource.sdk.model.createMockCollectionView
import com.x8bit.bitwarden.data.vault.datasource.sdk.model.createMockFolderView
import com.x8bit.bitwarden.data.vault.datasource.sdk.model.createMockSdkCipherPermissions
import com.x8bit.bitwarden.data.vault.datasource.sdk.model.createMockSdkFido2CredentialList
import com.x8bit.bitwarden.ui.platform.manager.resource.ResourceManager
import com.x8bit.bitwarden.ui.vault.feature.addedit.VaultAddEditState
import com.x8bit.bitwarden.ui.vault.feature.addedit.model.UriItem
import com.x8bit.bitwarden.ui.vault.feature.util.DesktopAppDisplay
import com.x8bit.bitwarden.ui.vault.model.VaultAddEditType
import com.x8bit.bitwarden.ui.vault.model.VaultCardBrand
import com.x8bit.bitwarden.ui.vault.model.VaultCollection
import com.x8bit.bitwarden.ui.vault.model.VaultIdentityTitle
import com.x8bit.bitwarden.ui.vault.model.VaultLinkedFieldType
import io.mockk.every
import io.mockk.mockk
import io.mockk.mockkStatic
import io.mockk.unmockkStatic
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.toImmutableList
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import java.time.Clock
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset
import java.util.UUID

@Suppress("LargeClass")
class CipherViewExtensionsTest {

    private val resourceManager: ResourceManager = mockk {
        every { getString(BitwardenString.clone) } returns "Clone"
        every { getString(BitwardenString.folder_none) } returns "No Folder"
    }

    @BeforeEach
    fun setup() {
        mockkStatic(UUID::randomUUID)
        every { UUID.randomUUID().toString() } returns TEST_ID
        mockkStatic(String::getDesktopAutotypePairingAppNameOrNull)
    }

    @AfterEach
    fun tearDown() {
        unmockkStatic(UUID::randomUUID)
        unmockkStatic(String::getDesktopAutotypePairingAppNameOrNull)
    }

    @Test
    fun `toViewState should create a Card ViewState`() {
        val cipherView = DEFAULT_CARD_CIPHER_VIEW

        val result = cipherView.toViewState(
            isClone = false,
            isPremium = false,
            isIndividualVaultDisabled = false,
            totpData = null,
            resourceManager = resourceManager,
            clock = FIXED_CLOCK,
            canDelete = true,
            canAssignToCollections = true,
            isDesktopAutoTypeEnabled = false,
        )

        assertEquals(
            VaultAddEditState.ViewState.Content(
                common = VaultAddEditState.ViewState.Content.Common(
                    originalCipher = cipherView,
                    name = "cipher",
                    favorite = false,
                    masterPasswordReprompt = true,
                    notes = "Lots of notes",
                    customFieldData = listOf(
                        VaultAddEditState.Custom.BooleanField(TEST_ID, "TestBoolean", false),
                        VaultAddEditState.Custom.TextField(TEST_ID, "TestText", "TestText"),
                        VaultAddEditState.Custom.HiddenField(TEST_ID, "TestHidden", "TestHidden"),
                        VaultAddEditState.Custom.LinkedField(
                            TEST_ID,
                            "TestLinked",
                            VaultLinkedFieldType.USERNAME,
                        ),
                    ),
                    availableFolders = emptyList(),
                    availableOwners = persistentListOf(),
                ),
                isIndividualVaultDisabled = false,
                type = VaultAddEditState.ViewState.Content.ItemType.Card(
                    cardHolderName = "Bit Warden",
                    number = "4012888888881881",
                    brand = VaultCardBrand.VISA,
                    expirationYear = "2030",
                    securityCode = "123",
                ),
            ),
            result,
        )
    }

    @Test
    fun `toViewState should create a Identity ViewState`() {
        val cipherView = DEFAULT_IDENTITY_CIPHER_VIEW

        val result = cipherView.toViewState(
            isClone = false,
            isPremium = false,
            isIndividualVaultDisabled = true,
            totpData = null,
            resourceManager = resourceManager,
            clock = FIXED_CLOCK,
            canDelete = true,
            canAssignToCollections = true,
            isDesktopAutoTypeEnabled = false,
        )

        assertEquals(
            VaultAddEditState.ViewState.Content(
                common = VaultAddEditState.ViewState.Content.Common(
                    originalCipher = cipherView,
                    name = "cipher",
                    favorite = false,
                    masterPasswordReprompt = true,
                    notes = "Lots of notes",
                    customFieldData = listOf(
                        VaultAddEditState.Custom.BooleanField(TEST_ID, "TestBoolean", false),
                        VaultAddEditState.Custom.TextField(TEST_ID, "TestText", "TestText"),
                        VaultAddEditState.Custom.HiddenField(TEST_ID, "TestHidden", "TestHidden"),
                        VaultAddEditState.Custom.LinkedField(
                            TEST_ID,
                            "TestLinked",
                            VaultLinkedFieldType.USERNAME,
                        ),
                    ),
                    availableFolders = emptyList(),
                    availableOwners = persistentListOf(),
                ),
                isIndividualVaultDisabled = true,
                type = VaultAddEditState.ViewState.Content.ItemType.Identity(
                    firstName = "John",
                    middleName = "Richard",
                    lastName = "Smith",
                    username = "Dr. JSR",
                    company = "Bitwarden",
                    email = "placeholde@email.com",
                    phone = "555-555-5555",
                    city = "Minneapolis",
                    state = "MN",
                    country = "USA",
                ),
            ),
            result,
        )
    }

    @Test
    fun `toViewState should select the identity title when the stored value differs in case`() {
        val cipherView = DEFAULT_IDENTITY_CIPHER_VIEW.copy(
            identity = DEFAULT_IDENTITY_CIPHER_VIEW.identity?.copy(title = "mr"),
        )

        val result = cipherView.toViewState(
            isClone = false,
            isPremium = false,
            isIndividualVaultDisabled = true,
            totpData = null,
            resourceManager = resourceManager,
            clock = FIXED_CLOCK,
            canDelete = true,
            canAssignToCollections = true,
            isDesktopAutoTypeEnabled = false,
        )

        assertEquals(
            VaultAddEditState.ViewState.Content(
                common = VaultAddEditState.ViewState.Content.Common(
                    originalCipher = cipherView,
                    name = "cipher",
                    favorite = false,
                    masterPasswordReprompt = true,
                    notes = "Lots of notes",
                    customFieldData = listOf(
                        VaultAddEditState.Custom.BooleanField(TEST_ID, "TestBoolean", false),
                        VaultAddEditState.Custom.TextField(TEST_ID, "TestText", "TestText"),
                        VaultAddEditState.Custom.HiddenField(TEST_ID, "TestHidden", "TestHidden"),
                        VaultAddEditState.Custom.LinkedField(
                            TEST_ID,
                            "TestLinked",
                            VaultLinkedFieldType.USERNAME,
                        ),
                    ),
                    availableFolders = emptyList(),
                    availableOwners = persistentListOf(),
                ),
                isIndividualVaultDisabled = true,
                type = VaultAddEditState.ViewState.Content.ItemType.Identity(
                    selectedTitle = VaultIdentityTitle.MR,
                    firstName = "John",
                    middleName = "Richard",
                    lastName = "Smith",
                    username = "Dr. JSR",
                    company = "Bitwarden",
                    email = "placeholde@email.com",
                    phone = "555-555-5555",
                    city = "Minneapolis",
                    state = "MN",
                    country = "USA",
                ),
            ),
            result,
        )
    }

    @Suppress("MaxLineLength")
    @Test
    fun `toViewState should create a Login ViewState`() {
        val cipherView = DEFAULT_LOGIN_CIPHER_VIEW

        val result = cipherView.toViewState(
            isClone = false,
            isPremium = false,
            isIndividualVaultDisabled = false,
            totpData = null,
            resourceManager = resourceManager,
            clock = FIXED_CLOCK,
            canDelete = true,
            canAssignToCollections = true,
            isDesktopAutoTypeEnabled = false,
        )

        assertEquals(
            VaultAddEditState.ViewState.Content(
                common = VaultAddEditState.ViewState.Content.Common(
                    originalCipher = cipherView,
                    name = "cipher",
                    favorite = false,
                    masterPasswordReprompt = true,
                    notes = "Lots of notes",
                    availableFolders = emptyList(),
                    availableOwners = persistentListOf(),
                    customFieldData = listOf(
                        VaultAddEditState.Custom.BooleanField(TEST_ID, "TestBoolean", false),
                        VaultAddEditState.Custom.TextField(TEST_ID, "TestText", "TestText"),
                        VaultAddEditState.Custom.HiddenField(TEST_ID, "TestHidden", "TestHidden"),
                        VaultAddEditState.Custom.LinkedField(
                            TEST_ID,
                            "TestLinked",
                            VaultLinkedFieldType.USERNAME,
                        ),
                    ),
                ),
                isIndividualVaultDisabled = false,
                type = VaultAddEditState.ViewState.Content.ItemType.Login(
                    username = "username",
                    password = "password",
                    uriList = persistentListOf(
                        UriItem(
                            id = TEST_ID,
                            uri = "www.example.com",
                            desktopAppDisplay = null,
                            match = null,
                            checksum = null,
                        ),
                    ),
                    totp = "otpauth://totp/Example:alice@google.com?secret=JBSWY3DPEHPK3PXP&issuer=Example",
                    canViewPassword = false,
                    fido2CredentialCreationDateTime = BitwardenString.created_x.asText(
                        "Oct 27, 2023, 12:00\u202FPM",
                    ),
                ),
            ),
            result,
        )
    }

    @Suppress("MaxLineLength")
    @Test
    fun `toViewState should map desktop app URIs to desktopAppDisplay when DesktopAutoType is enabled`() {
        every {
            VALID_DESKTOP_APP_URI.getDesktopAutotypePairingAppNameOrNull()
        } returns "Notepad"
        every { INVALID_DESKTOP_APP_URI.getDesktopAutotypePairingAppNameOrNull() } returns null
        val cipherView = DEFAULT_LOGIN_CIPHER_VIEW.copy(
            login = DEFAULT_LOGIN_CIPHER_VIEW.login?.copy(uris = DESKTOP_APP_LOGIN_URI_VIEWS),
        )

        val result = cipherView.toViewState(
            isClone = false,
            isPremium = false,
            isIndividualVaultDisabled = false,
            totpData = null,
            resourceManager = resourceManager,
            clock = FIXED_CLOCK,
            canDelete = true,
            canAssignToCollections = true,
            isDesktopAutoTypeEnabled = true,
        )

        assertEquals(
            persistentListOf(
                UriItem(
                    id = TEST_ID,
                    uri = "www.example.com",
                    desktopAppDisplay = null,
                    match = null,
                    checksum = null,
                ),
                UriItem(
                    id = TEST_ID,
                    uri = VALID_DESKTOP_APP_URI,
                    desktopAppDisplay = DesktopAppDisplay(
                        name = "Notepad".asText(),
                        isValid = true,
                    ),
                    match = null,
                    checksum = null,
                ),
                UriItem(
                    id = TEST_ID,
                    uri = INVALID_DESKTOP_APP_URI,
                    desktopAppDisplay = DesktopAppDisplay(
                        name = BitwardenString.invalid_app_pairing.asText(),
                        isValid = false,
                    ),
                    match = null,
                    checksum = null,
                ),
            ),
            (result as VaultAddEditState.ViewState.Content)
                .let { it.type as VaultAddEditState.ViewState.Content.ItemType.Login }
                .uriList,
        )
    }

    @Suppress("MaxLineLength")
    @Test
    fun `toViewState should not map desktop app URIs to desktopAppDisplay when DesktopAutoType is disabled`() {
        every {
            VALID_DESKTOP_APP_URI.getDesktopAutotypePairingAppNameOrNull()
        } returns "Notepad"
        every { INVALID_DESKTOP_APP_URI.getDesktopAutotypePairingAppNameOrNull() } returns null
        val cipherView = DEFAULT_LOGIN_CIPHER_VIEW.copy(
            login = DEFAULT_LOGIN_CIPHER_VIEW.login?.copy(uris = DESKTOP_APP_LOGIN_URI_VIEWS),
        )

        val result = cipherView.toViewState(
            isClone = false,
            isPremium = false,
            isIndividualVaultDisabled = false,
            totpData = null,
            resourceManager = resourceManager,
            clock = FIXED_CLOCK,
            canDelete = true,
            canAssignToCollections = true,
            isDesktopAutoTypeEnabled = false,
        )

        assertEquals(
            DESKTOP_APP_LOGIN_URI_VIEWS.map {
                UriItem(
                    id = TEST_ID,
                    uri = it.uri,
                    desktopAppDisplay = null,
                    match = null,
                    checksum = null,
                )
            },
            (result as VaultAddEditState.ViewState.Content)
                .let { it.type as VaultAddEditState.ViewState.Content.ItemType.Login }
                .uriList,
        )
    }

    @Test
    fun `toViewState should create a Login ViewState with a predefined totp`() {
        val totp = "otpauth://totp/alice@google.com?secret=JBSWY3DPEHPK3PXP"
        val cipherView = DEFAULT_LOGIN_CIPHER_VIEW.copy(
            login = DEFAULT_LOGIN_CIPHER_VIEW.login?.copy(totp = null),
        )

        val result = cipherView.toViewState(
            isClone = false,
            isPremium = false,
            isIndividualVaultDisabled = false,
            totpData = mockk { every { uri } returns totp },
            resourceManager = resourceManager,
            clock = FIXED_CLOCK,
            canDelete = true,
            canAssignToCollections = true,
            isDesktopAutoTypeEnabled = false,
        )

        assertEquals(
            VaultAddEditState.ViewState.Content(
                common = VaultAddEditState.ViewState.Content.Common(
                    originalCipher = cipherView,
                    name = "cipher",
                    favorite = false,
                    masterPasswordReprompt = true,
                    notes = "Lots of notes",
                    availableFolders = emptyList(),
                    availableOwners = persistentListOf(),
                    customFieldData = listOf(
                        VaultAddEditState.Custom.BooleanField(TEST_ID, "TestBoolean", false),
                        VaultAddEditState.Custom.TextField(TEST_ID, "TestText", "TestText"),
                        VaultAddEditState.Custom.HiddenField(TEST_ID, "TestHidden", "TestHidden"),
                        VaultAddEditState.Custom.LinkedField(
                            TEST_ID,
                            "TestLinked",
                            VaultLinkedFieldType.USERNAME,
                        ),
                    ),
                ),
                isIndividualVaultDisabled = false,
                type = VaultAddEditState.ViewState.Content.ItemType.Login(
                    username = "username",
                    password = "password",
                    uriList = persistentListOf(
                        UriItem(
                            id = TEST_ID,
                            uri = "www.example.com",
                            desktopAppDisplay = null,
                            match = null,
                            checksum = null,
                        ),
                    ),
                    totp = totp,
                    canViewPassword = false,
                    fido2CredentialCreationDateTime = BitwardenString.created_x.asText(
                        "Oct 27, 2023, 12:00\u202FPM",
                    ),
                ),
            ),
            result,
        )
    }

    @Test
    fun `toViewState should create a Secure Notes ViewState`() {
        val cipherView = DEFAULT_SECURE_NOTES_CIPHER_VIEW

        val result = cipherView.toViewState(
            isClone = false,
            isPremium = false,
            isIndividualVaultDisabled = true,
            totpData = null,
            resourceManager = resourceManager,
            clock = FIXED_CLOCK,
            canDelete = true,
            canAssignToCollections = true,
            isDesktopAutoTypeEnabled = false,
        )

        assertEquals(
            VaultAddEditState.ViewState.Content(
                common = VaultAddEditState.ViewState.Content.Common(
                    originalCipher = cipherView,
                    name = "cipher",
                    favorite = false,
                    masterPasswordReprompt = true,
                    notes = "Lots of notes",
                    customFieldData = listOf(
                        VaultAddEditState.Custom.BooleanField(TEST_ID, "TestBoolean", false),
                        VaultAddEditState.Custom.TextField(TEST_ID, "TestText", "TestText"),
                        VaultAddEditState.Custom.HiddenField(TEST_ID, "TestHidden", "TestHidden"),
                    ),
                    availableFolders = emptyList(),
                    availableOwners = persistentListOf(),
                ),
                isIndividualVaultDisabled = true,
                type = VaultAddEditState.ViewState.Content.ItemType.SecureNotes,
            ),
            result,
        )
    }

    @Test
    fun `toViewState should create SSH Key ViewState`() {
        val cipherView = DEFAULT_SSH_KEY_CIPHER_VIEW

        val result = cipherView.toViewState(
            isClone = false,
            isPremium = false,
            isIndividualVaultDisabled = false,
            totpData = null,
            resourceManager = resourceManager,
            clock = FIXED_CLOCK,
            canDelete = true,
            canAssignToCollections = true,
            isDesktopAutoTypeEnabled = false,
        )

        assertEquals(
            VaultAddEditState.ViewState.Content(
                common = VaultAddEditState.ViewState.Content.Common(
                    originalCipher = cipherView,
                    name = "cipher",
                    favorite = false,
                    masterPasswordReprompt = true,
                    notes = "Lots of notes",
                    customFieldData = listOf(
                        VaultAddEditState.Custom.BooleanField(TEST_ID, "TestBoolean", false),
                        VaultAddEditState.Custom.TextField(TEST_ID, "TestText", "TestText"),
                        VaultAddEditState.Custom.HiddenField(TEST_ID, "TestHidden", "TestHidden"),
                        VaultAddEditState.Custom.LinkedField(
                            TEST_ID,
                            "TestLinked",
                            VaultLinkedFieldType.USERNAME,
                        ),
                    ),
                    availableFolders = emptyList(),
                    availableOwners = persistentListOf(),
                ),
                isIndividualVaultDisabled = false,
                type = VaultAddEditState.ViewState.Content.ItemType.SshKey(
                    publicKey = "PublicKey",
                    privateKey = "PrivateKey",
                    fingerprint = "Fingerprint",
                ),
            ),
            result,
        )
    }

    @Test
    fun `toViewState should create a Passport ViewState`() {
        val cipherView = DEFAULT_PASSPORT_CIPHER_VIEW

        val result = cipherView.toViewState(
            isClone = false,
            isPremium = false,
            isIndividualVaultDisabled = false,
            totpData = null,
            resourceManager = resourceManager,
            clock = FIXED_CLOCK,
            canDelete = true,
            canAssignToCollections = true,
            isDesktopAutoTypeEnabled = false,
        )

        assertEquals(
            VaultAddEditState.ViewState.Content(
                common = VaultAddEditState.ViewState.Content.Common(
                    originalCipher = cipherView,
                    name = "cipher",
                    favorite = false,
                    masterPasswordReprompt = true,
                    notes = "Lots of notes",
                    customFieldData = listOf(
                        VaultAddEditState.Custom.BooleanField(TEST_ID, "TestBoolean", false),
                        VaultAddEditState.Custom.TextField(TEST_ID, "TestText", "TestText"),
                        VaultAddEditState.Custom.HiddenField(TEST_ID, "TestHidden", "TestHidden"),
                    ),
                    availableFolders = emptyList(),
                    availableOwners = persistentListOf(),
                ),
                isIndividualVaultDisabled = false,
                type = VaultAddEditState.ViewState.Content.ItemType.Passport(
                    givenName = "the given name",
                    surname = "the surname",
                    dateOfBirth = LocalDate.of(1990, 8, 10),
                    sex = "the sex",
                    birthPlace = "the birth place",
                    nationality = "the nationality",
                    passportNumber = "the passport number",
                    passportType = "the passport type",
                    nationalIdentificationNumber = "the national identification number",
                    issuingCountry = "the issuing country",
                    issuingAuthority = "the issuing authority",
                    issueDate = LocalDate.of(2021, 3, 20),
                    expirationDate = LocalDate.of(2031, 3, 20),
                ),
            ),
            result,
        )
    }

    @Test
    fun `toViewState with isClone true should append clone text to the cipher name`() {
        val cipherView = DEFAULT_SECURE_NOTES_CIPHER_VIEW

        val result = cipherView.toViewState(
            isClone = true,
            isPremium = false,
            isIndividualVaultDisabled = false,
            totpData = null,
            resourceManager = resourceManager,
            clock = FIXED_CLOCK,
            canDelete = true,
            canAssignToCollections = true,
            isDesktopAutoTypeEnabled = false,
        )

        assertEquals(
            VaultAddEditState.ViewState.Content(
                common = VaultAddEditState.ViewState.Content.Common(
                    originalCipher = cipherView,
                    name = "cipher - Clone",
                    favorite = false,
                    masterPasswordReprompt = true,
                    notes = "Lots of notes",
                    customFieldData = listOf(
                        VaultAddEditState.Custom.BooleanField(TEST_ID, "TestBoolean", false),
                        VaultAddEditState.Custom.TextField(TEST_ID, "TestText", "TestText"),
                        VaultAddEditState.Custom.HiddenField(TEST_ID, "TestHidden", "TestHidden"),
                    ),
                    availableFolders = emptyList(),
                    availableOwners = persistentListOf(),
                ),
                isIndividualVaultDisabled = false,
                type = VaultAddEditState.ViewState.Content.ItemType.SecureNotes,
            ),
            result,
        )
    }

    @Test
    fun `toViewState with archived cipher should set archiveCalloutText`() {
        val cipherView = DEFAULT_SECURE_NOTES_CIPHER_VIEW.copy(archivedDate = FIXED_CLOCK.instant())

        val result = cipherView.toViewState(
            isClone = false,
            isPremium = true,
            isIndividualVaultDisabled = false,
            totpData = null,
            resourceManager = resourceManager,
            clock = FIXED_CLOCK,
            canDelete = true,
            canAssignToCollections = true,
            isDesktopAutoTypeEnabled = false,
        )

        assertEquals(
            VaultAddEditState.ViewState.Content(
                common = VaultAddEditState.ViewState.Content.Common(
                    originalCipher = cipherView,
                    name = "cipher",
                    favorite = false,
                    masterPasswordReprompt = true,
                    notes = "Lots of notes",
                    customFieldData = listOf(
                        VaultAddEditState.Custom.BooleanField(TEST_ID, "TestBoolean", false),
                        VaultAddEditState.Custom.TextField(TEST_ID, "TestText", "TestText"),
                        VaultAddEditState.Custom.HiddenField(TEST_ID, "TestHidden", "TestHidden"),
                    ),
                    availableFolders = emptyList(),
                    availableOwners = persistentListOf(),
                    archiveCalloutText = BitwardenString.this_item_is_archived.asText(),
                ),
                isIndividualVaultDisabled = false,
                type = VaultAddEditState.ViewState.Content.ItemType.SecureNotes,
            ),
            result,
        )
    }

    @Test
    fun `toViewState with archived cipher and no Premium account should set archiveCalloutText`() {
        val cipherView = DEFAULT_SECURE_NOTES_CIPHER_VIEW.copy(
            deletedDate = FIXED_CLOCK.instant(),
            archivedDate = FIXED_CLOCK.instant(),
        )

        val result = cipherView.toViewState(
            isClone = false,
            isPremium = false,
            isIndividualVaultDisabled = false,
            totpData = null,
            resourceManager = resourceManager,
            clock = FIXED_CLOCK,
            canDelete = true,
            canAssignToCollections = true,
            isDesktopAutoTypeEnabled = false,
        )

        assertEquals(
            VaultAddEditState.ViewState.Content(
                common = VaultAddEditState.ViewState.Content.Common(
                    originalCipher = cipherView,
                    name = "cipher",
                    favorite = false,
                    masterPasswordReprompt = true,
                    notes = "Lots of notes",
                    customFieldData = listOf(
                        VaultAddEditState.Custom.BooleanField(TEST_ID, "TestBoolean", false),
                        VaultAddEditState.Custom.TextField(TEST_ID, "TestText", "TestText"),
                        VaultAddEditState.Custom.HiddenField(TEST_ID, "TestHidden", "TestHidden"),
                    ),
                    availableFolders = emptyList(),
                    availableOwners = persistentListOf(),
                    archiveCalloutText = BitwardenString
                        .this_item_is_archived_saving_changes_will_restore_it_to_your_vault
                        .asText(),
                ),
                isIndividualVaultDisabled = false,
                type = VaultAddEditState.ViewState.Content.ItemType.SecureNotes,
            ),
            result,
        )
    }

    @Test
    fun `validateCipherOrReturnErrorState with valid cipher should return provided state`() {
        val providedState = VaultAddEditState.ViewState.Loading

        val result = createMockCipherView(number = 1)
            .validateCipherOrReturnErrorState(
                currentAccount = createAccount(),
                vaultAddEditType = VaultAddEditType.AddItem(),
            ) { _, _ -> providedState }

        assertEquals(providedState, result)
    }

    @Test
    fun `validateCipherOrReturnErrorState with EditItem null cipher type should return Error`() {
        val providedState = VaultAddEditState.ViewState.Loading

        val result = null
            .validateCipherOrReturnErrorState(
                currentAccount = createAccount(),
                vaultAddEditType = VaultAddEditType.EditItem(vaultItemId = "mockId-1"),
            ) { _, _ -> providedState }

        assertEquals(
            VaultAddEditState.ViewState.Error(BitwardenString.generic_error_message.asText()),
            result,
        )
    }

    @Test
    fun `validateCipherOrReturnErrorState with null account type should return Error`() {
        val providedState = VaultAddEditState.ViewState.Loading

        val result = createMockCipherView(number = 1)
            .validateCipherOrReturnErrorState(
                currentAccount = null,
                vaultAddEditType = VaultAddEditType.AddItem(),
            ) { _, _ -> providedState }

        assertEquals(
            VaultAddEditState.ViewState.Error(BitwardenString.generic_error_message.asText()),
            result,
        )
    }

    @Test
    fun `appendFolderAndOwnerData should append folder and owner data`() {
        val viewState = createSecureNoteViewState(
            availableOwners = listOf(
                USER_OWNER,
                ORGANIZATION_OWNER,
            ),
            availableFolders = listOf(
                NO_FOLDER_ITEM,
                MOCK_FOLDER_ITEM,
            ),
            selectedFolderId = null,
            selectedOwnerId = null,
        )
        val account = createAccount()
        val folderView = listOf(createMockFolderView(number = 1))
        val collectionList = listOf(createMockCollectionView(number = 1))

        val result = viewState.appendFolderAndOwnerData(
            folderViewList = folderView,
            collectionViewList = collectionList,
            activeAccount = account,
            isIndividualVaultDisabled = false,
            resourceManager = resourceManager,
            isVfo1FoundationEnabled = true,
        )

        val expected = createSecureNoteViewState(
            availableOwners = listOf(
                USER_OWNER,
                ORGANIZATION_OWNER,
            ),
            availableFolders = listOf(
                NO_FOLDER_ITEM,
                MOCK_FOLDER_ITEM,
            ),
            selectedFolderId = MOCK_FOLDER_ITEM.id,
            selectedOwnerId = ORGANIZATION_OWNER.id,
        )
        assertEquals(
            expected,
            result,
        )
    }

    @Suppress("MaxLineLength")
    @Test
    fun `appendFolderAndOwnerData should append correct owner data if individual vault is disabled`() {
        val mockCipherView = createMockCipherView(number = 1, organizationId = null)
        val viewState = createSecureNoteViewState(
            cipherView = mockCipherView,
            availableOwners = listOf(USER_OWNER, ORGANIZATION_OWNER),
            availableFolders = emptyList(),
            selectedOwnerId = null,
            selectedFolderId = null,
        )
        val account = createAccount()
        val collectionList = listOf(
            createMockCollectionView(
                number = 1,
                type = CollectionType.DEFAULT_USER_COLLECTION,
            ),
        )
        val result = viewState.appendFolderAndOwnerData(
            folderViewList = emptyList(),
            collectionViewList = collectionList,
            activeAccount = account,
            isIndividualVaultDisabled = true,
            resourceManager = resourceManager,
            isVfo1FoundationEnabled = true,
        )

        val expected = createSecureNoteViewState(
            cipherView = mockCipherView,
            availableOwners = listOf(ORGANIZATION_OWNER_DEFAULT_COLLECTION),
            availableFolders = listOf(NO_FOLDER_ITEM),
        )

        assertEquals(
            expected,
            result,
        )
    }

    @Suppress("MaxLineLength")
    @Test
    fun `appendFolderAndOwnerData should default the owner to the selected collection's organization`() {
        val viewState = createSecureNoteViewState(
            cipherView = null,
            availableOwners = listOf(USER_OWNER, ORGANIZATION_OWNER),
            availableFolders = emptyList(),
            selectedOwnerId = null,
            selectedFolderId = null,
            selectedCollectionId = "mockId-1",
        )
        val account = createAccount()
        val collectionList = listOf(createMockCollectionView(number = 1))

        val result = viewState.appendFolderAndOwnerData(
            folderViewList = emptyList(),
            collectionViewList = collectionList,
            activeAccount = account,
            isIndividualVaultDisabled = false,
            resourceManager = resourceManager,
            isVfo1FoundationEnabled = true,
        )

        val expected = createSecureNoteViewState(
            cipherView = null,
            availableOwners = listOf(USER_OWNER, ORGANIZATION_OWNER),
            availableFolders = listOf(NO_FOLDER_ITEM),
            selectedOwnerId = ORGANIZATION_OWNER.id,
            selectedFolderId = null,
            selectedCollectionId = "mockId-1",
        )
        assertEquals(expected, result)
    }

    @Test
    fun `appendFolderAndOwnerData should default the owner to the selected organization`() {
        val viewState = createSecureNoteViewState(
            cipherView = null,
            availableOwners = listOf(USER_OWNER, ORGANIZATION_OWNER_UNSELECTED_COLLECTION),
            availableFolders = emptyList(),
            selectedOwnerId = null,
            selectedFolderId = null,
            selectedCollectionId = null,
            selectedOrganizationId = "mockOrganizationId-1",
        )
        val account = createAccount()
        val collectionList = listOf(createMockCollectionView(number = 1))

        val result = viewState.appendFolderAndOwnerData(
            folderViewList = emptyList(),
            collectionViewList = collectionList,
            activeAccount = account,
            isIndividualVaultDisabled = false,
            resourceManager = resourceManager,
            isVfo1FoundationEnabled = true,
        )

        val expected = createSecureNoteViewState(
            cipherView = null,
            availableOwners = listOf(USER_OWNER, ORGANIZATION_OWNER_UNSELECTED_COLLECTION),
            availableFolders = listOf(NO_FOLDER_ITEM),
            selectedOwnerId = "mockOrganizationId-1",
            selectedFolderId = null,
            selectedCollectionId = null,
            selectedOrganizationId = "mockOrganizationId-1",
        )
        assertEquals(expected, result)
    }

    @Test
    fun `appendFolderAndOwnerData should ignore a selected organization the user is not in`() {
        val viewState = createSecureNoteViewState(
            cipherView = null,
            availableOwners = listOf(USER_OWNER, ORGANIZATION_OWNER_UNSELECTED_COLLECTION),
            availableFolders = emptyList(),
            selectedOwnerId = null,
            selectedFolderId = null,
            selectedCollectionId = null,
            selectedOrganizationId = "unknownOrganizationId",
        )
        val account = createAccount()
        val collectionList = listOf(createMockCollectionView(number = 1))

        val result = viewState.appendFolderAndOwnerData(
            folderViewList = emptyList(),
            collectionViewList = collectionList,
            activeAccount = account,
            isIndividualVaultDisabled = false,
            resourceManager = resourceManager,
            isVfo1FoundationEnabled = true,
        )

        val expected = createSecureNoteViewState(
            cipherView = null,
            availableOwners = listOf(USER_OWNER, ORGANIZATION_OWNER_UNSELECTED_COLLECTION),
            availableFolders = listOf(NO_FOLDER_ITEM),
            selectedOwnerId = null,
            selectedFolderId = null,
            selectedCollectionId = null,
            selectedOrganizationId = "unknownOrganizationId",
        )
        assertEquals(expected, result)
    }

    @Test
    fun `appendFolderAndOwnerData should ignore the selected organization when editing`() {
        val viewState = createSecureNoteViewState(
            cipherView = createMockCipherView(number = 1, organizationId = null),
            availableOwners = listOf(USER_OWNER, ORGANIZATION_OWNER),
            availableFolders = emptyList(),
            selectedOwnerId = null,
            selectedFolderId = null,
            selectedCollectionId = null,
            selectedOrganizationId = "mockOrganizationId-1",
        )

        val result = viewState.appendFolderAndOwnerData(
            folderViewList = emptyList(),
            collectionViewList = listOf(createMockCollectionView(number = 1)),
            activeAccount = createAccount(),
            isIndividualVaultDisabled = false,
            resourceManager = resourceManager,
            isVfo1FoundationEnabled = true,
        )

        assertNull((result as VaultAddEditState.ViewState.Content).common.selectedOwnerId)
    }

    @Suppress("MaxLineLength")
    @Test
    fun `appendFolderAndOwnerData should leave the owner unselected when no collection is selected`() {
        val viewState = createSecureNoteViewState(
            cipherView = null,
            availableOwners = listOf(USER_OWNER, ORGANIZATION_OWNER),
            availableFolders = emptyList(),
            selectedOwnerId = null,
            selectedFolderId = null,
            selectedCollectionId = null,
        )
        val account = createAccount()
        val collectionList = listOf(createMockCollectionView(number = 1))

        val result = viewState.appendFolderAndOwnerData(
            folderViewList = emptyList(),
            collectionViewList = collectionList,
            activeAccount = account,
            isIndividualVaultDisabled = false,
            resourceManager = resourceManager,
            isVfo1FoundationEnabled = true,
        )

        val expected = createSecureNoteViewState(
            cipherView = null,
            availableOwners = listOf(USER_OWNER, ORGANIZATION_OWNER_UNSELECTED_COLLECTION),
            availableFolders = listOf(NO_FOLDER_ITEM),
            selectedOwnerId = null,
            selectedFolderId = null,
            selectedCollectionId = null,
        )
        assertEquals(expected, result)
    }

    @Suppress("LongParameterList")
    private fun createSecureNoteViewState(
        cipherView: CipherView? = createMockCipherView(number = 1),
        availableOwners: List<VaultAddEditState.Owner> = listOf(
            USER_OWNER,
            ORGANIZATION_OWNER,
        ),
        availableFolders: List<VaultAddEditState.Folder> = listOf(
            NO_FOLDER_ITEM,
            MOCK_FOLDER_ITEM,
        ),
        selectedFolderId: String? = availableFolders.firstOrNull()?.id,
        selectedOwnerId: String? = availableOwners.firstOrNull()?.id,
        selectedCollectionId: String? = null,
        selectedOrganizationId: String? = null,
    ): VaultAddEditState.ViewState.Content =
        VaultAddEditState.ViewState.Content(
            common = VaultAddEditState.ViewState.Content.Common(
                originalCipher = cipherView,
                name = "cipher",
                favorite = false,
                masterPasswordReprompt = true,
                notes = "Lots of notes",
                customFieldData = listOf(
                    VaultAddEditState.Custom.BooleanField(
                        itemId = TEST_ID,
                        name = "TestBoolean",
                        value = false,
                    ),
                    VaultAddEditState.Custom.TextField(
                        itemId = TEST_ID,
                        name = "TestText",
                        value = "TestText",
                    ),
                    VaultAddEditState.Custom.HiddenField(
                        itemId = TEST_ID,
                        name = "TestHidden",
                        value = "TestHidden",
                    ),
                ),
                availableFolders = emptyList(),
                availableOwners = persistentListOf(),
                selectedCollectionId = selectedCollectionId,
                selectedOrganizationId = selectedOrganizationId,
            )
                .let {
                    if (availableOwners.isNotEmpty()) {
                        it.copy(
                            selectedOwnerId = selectedOwnerId,
                            hasOrganizations = true,
                            availableOwners = availableOwners.toImmutableList(),
                        )
                    } else {
                        it
                    }
                }
                .let {
                    if (availableFolders.isNotEmpty()) {
                        it.copy(
                            selectedFolderId = selectedFolderId,
                            availableFolders = availableFolders,
                        )
                    } else {
                        it
                    }
                },
            isIndividualVaultDisabled = true,
            type = VaultAddEditState.ViewState.Content.ItemType.SecureNotes,
        )

    private fun createAccount(): UserState.Account =
        UserState.Account(
            userId = "activeUserId",
            name = "activeName",
            email = "activeEmail",
            avatarColorHex = "#ffecbc49",
            environment = Environment.Prod.Eu,
            isPremium = true,
            isPremiumFromSelf = true,
            isLoggedIn = false,
            isVaultUnlocked = false,
            needsPasswordReset = false,
            organizations = listOf(
                createMockOrganization(
                    number = 1,
                    id = "mockOrganizationId-1",
                    name = "organizationName",
                    keyConnectorUrl = null,
                ),
            ),
            isBiometricsEnabled = true,
            vaultUnlockType = VaultUnlockType.MASTER_PASSWORD,
            needsMasterPassword = false,
            trustedDevice = null,
            hasMasterPassword = true,
            isUsingKeyConnector = false,
            onboardingStatus = OnboardingStatus.COMPLETE,
            firstTimeState = FirstTimeState(showImportLoginsCard = true),
            isExportable = true,
            creationDate = null,
        )
}

private val FIXED_CLOCK: Clock = Clock.fixed(
    Instant.parse("2023-10-27T12:00:00Z"),
    ZoneOffset.UTC,
)

private val DEFAULT_BASE_CIPHER_VIEW: CipherView = CipherView(
    id = "id1234",
    organizationId = null,
    folderId = null,
    collectionIds = emptyList(),
    key = null,
    name = "cipher",
    notes = "Lots of notes",
    type = CipherType.LOGIN,
    login = null,
    identity = null,
    card = null,
    secureNote = null,
    bankAccount = null,
    driversLicense = null,
    passport = null,
    favorite = false,
    reprompt = CipherRepromptType.PASSWORD,
    organizationUseTotp = false,
    edit = true,
    viewPassword = false,
    localData = null,
    attachments = null,
    fields = listOf(
        FieldView(
            name = "TestBoolean",
            value = false.toString(),
            type = FieldType.BOOLEAN,
            linkedId = null,
        ),
        FieldView(
            name = "TestText",
            value = "TestText",
            type = FieldType.TEXT,
            linkedId = null,
        ),
        FieldView(
            name = "TestHidden",
            value = "TestHidden",
            type = FieldType.HIDDEN,
            linkedId = null,
        ),
        FieldView(
            name = "TestLinked",
            value = null,
            type = FieldType.LINKED,
            linkedId = VaultLinkedFieldType.USERNAME.id,
        ),
    ),
    passwordHistory = listOf(
        PasswordHistoryView(
            password = "old_password",
            lastUsedDate = FIXED_CLOCK.instant(),
        ),
    ),
    permissions = createMockSdkCipherPermissions(),
    creationDate = FIXED_CLOCK.instant(),
    deletedDate = null,
    revisionDate = FIXED_CLOCK.instant(),
    archivedDate = null,
    sshKey = null,
    attachmentDecryptionFailures = null,
    partial = false,
)

private val DEFAULT_CARD_CIPHER_VIEW: CipherView = DEFAULT_BASE_CIPHER_VIEW.copy(
    type = CipherType.CARD,
    card = CardView(
        cardholderName = "Bit Warden",
        expMonth = "04",
        expYear = "2030",
        code = "123",
        brand = "Visa",
        number = "4012888888881881",
    ),
)

private val DEFAULT_IDENTITY_CIPHER_VIEW: CipherView = DEFAULT_BASE_CIPHER_VIEW.copy(
    type = CipherType.IDENTITY,
    identity = IdentityView(
        title = "Dr.",
        firstName = "John",
        lastName = "Smith",
        middleName = "Richard",
        address1 = null,
        address2 = null,
        address3 = null,
        city = "Minneapolis",
        state = "MN",
        postalCode = null,
        country = "USA",
        company = "Bitwarden",
        email = "placeholde@email.com",
        phone = "555-555-5555",
        ssn = null,
        username = "Dr. JSR",
        passportNumber = null,
        licenseNumber = null,
    ),
)

private const val VALID_DESKTOP_APP_URI: String = "desktopapp://autotype?valid"
private const val INVALID_DESKTOP_APP_URI: String = "desktopapp://invalid"

private val DESKTOP_APP_LOGIN_URI_VIEWS: List<LoginUriView> = listOf(
    LoginUriView(uri = "www.example.com", match = null, uriChecksum = null),
    LoginUriView(uri = VALID_DESKTOP_APP_URI, match = null, uriChecksum = null),
    LoginUriView(uri = INVALID_DESKTOP_APP_URI, match = null, uriChecksum = null),
)

private val DEFAULT_LOGIN_CIPHER_VIEW: CipherView = DEFAULT_BASE_CIPHER_VIEW.copy(
    type = CipherType.LOGIN,
    login = LoginView(
        username = "username",
        password = "password",
        passwordRevisionDate = FIXED_CLOCK.instant(),
        uris = listOf(
            LoginUriView(
                uri = "www.example.com",
                match = null,
                uriChecksum = null,
            ),
        ),
        totp = "otpauth://totp/Example:alice@google.com?secret=JBSWY3DPEHPK3PXP&issuer=Example",
        autofillOnPageLoad = false,
        fido2Credentials = createMockSdkFido2CredentialList(number = 1, clock = FIXED_CLOCK),
    ),
)

private val DEFAULT_SECURE_NOTES_CIPHER_VIEW: CipherView = DEFAULT_BASE_CIPHER_VIEW.copy(
    type = CipherType.SECURE_NOTE,
    fields = listOf(
        FieldView(
            name = "TestBoolean",
            value = false.toString(),
            type = FieldType.BOOLEAN,
            linkedId = null,
        ),
        FieldView(
            name = "TestText",
            value = "TestText",
            type = FieldType.TEXT,
            linkedId = null,
        ),
        FieldView(
            name = "TestHidden",
            value = "TestHidden",
            type = FieldType.HIDDEN,
            linkedId = null,
        ),
    ),
    secureNote = SecureNoteView(type = SecureNoteType.GENERIC),
)

private val DEFAULT_SSH_KEY_CIPHER_VIEW: CipherView = DEFAULT_BASE_CIPHER_VIEW.copy(
    type = CipherType.SSH_KEY,
    sshKey = SshKeyView(
        publicKey = "PublicKey",
        privateKey = "PrivateKey",
        fingerprint = "Fingerprint",
    ),
)

private val DEFAULT_PASSPORT_CIPHER_VIEW: CipherView = DEFAULT_BASE_CIPHER_VIEW.copy(
    type = CipherType.PASSPORT,
    fields = listOf(
        FieldView(
            name = "TestBoolean",
            value = false.toString(),
            type = FieldType.BOOLEAN,
            linkedId = null,
        ),
        FieldView(
            name = "TestText",
            value = "TestText",
            type = FieldType.TEXT,
            linkedId = null,
        ),
        FieldView(
            name = "TestHidden",
            value = "TestHidden",
            type = FieldType.HIDDEN,
            linkedId = null,
        ),
    ),
    passport = PassportView(
        surname = "the surname",
        givenName = "the given name",
        dateOfBirth = LocalDate.parse("1990-08-10"),
        birthPlace = "the birth place",
        sex = "the sex",
        nationality = "the nationality",
        passportNumber = "the passport number",
        passportType = "the passport type",
        issuingCountry = "the issuing country",
        issuingAuthority = "the issuing authority",
        issueDate = LocalDate.parse("2021-03-20"),
        expirationDate = LocalDate.parse("2031-03-20"),
        nationalIdentificationNumber = "the national identification number",
    ),
)

private const val TEST_ID = "testID"
private val NO_FOLDER_ITEM = VaultAddEditState.Folder(
    id = null,
    name = "No Folder",
)
private val MOCK_FOLDER_ITEM = VaultAddEditState.Folder(
    id = "mockId-1",
    name = "mockName-1",
)
private val ORGANIZATION_OWNER = VaultAddEditState.Owner(
    id = "mockOrganizationId-1",
    name = "organizationName".asText(),
    collections = listOf(
        VaultCollection(
            id = "mockId-1",
            name = "mockName-1",
            isSelected = true,
            isDefaultUserCollection = false,
        ),
    ),
)

private val ORGANIZATION_OWNER_DEFAULT_COLLECTION = VaultAddEditState.Owner(
    id = "mockOrganizationId-1",
    name = "organizationName".asText(),
    collections = listOf(
        VaultCollection(
            id = "mockId-1",
            name = "mockName-1",
            isSelected = true,
            isDefaultUserCollection = true,
        ),
    ),
)
private val ORGANIZATION_OWNER_UNSELECTED_COLLECTION = VaultAddEditState.Owner(
    id = "mockOrganizationId-1",
    name = "organizationName".asText(),
    collections = listOf(
        VaultCollection(
            id = "mockId-1",
            name = "mockName-1",
            isSelected = false,
            isDefaultUserCollection = false,
        ),
    ),
)

private val USER_OWNER = VaultAddEditState.Owner(
    id = null,
    name = BitwardenString.my_vault.asText(),
    collections = emptyList(),
)
