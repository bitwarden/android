package com.x8bit.bitwarden.ui.vault.feature.item.util

import android.net.Uri
import com.bitwarden.ui.platform.components.icon.model.IconData
import com.bitwarden.ui.platform.resource.BitwardenDrawable
import com.bitwarden.ui.platform.resource.BitwardenString
import com.bitwarden.ui.util.asText
import com.bitwarden.vault.CipherType
import com.bitwarden.vault.LoginUriView
import com.bitwarden.vault.UriMatchType
import com.x8bit.bitwarden.data.platform.util.getDesktopAutotypePairingAppNameOrNull
import com.x8bit.bitwarden.data.vault.datasource.sdk.model.createMockCardView
import com.x8bit.bitwarden.data.vault.datasource.sdk.model.createMockDriversLicenseView
import com.x8bit.bitwarden.data.vault.datasource.sdk.model.createMockPassportView
import com.x8bit.bitwarden.ui.vault.feature.item.VaultItemState
import com.x8bit.bitwarden.ui.vault.feature.item.model.TotpCodeItemData
import com.x8bit.bitwarden.ui.vault.model.VaultCardBrand
import io.mockk.every
import io.mockk.mockk
import io.mockk.mockkStatic
import io.mockk.unmockkStatic
import kotlinx.collections.immutable.persistentListOf
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import java.time.Clock
import java.time.Instant
import java.time.ZoneOffset

@Suppress("LargeClass")
class CipherViewExtensionsTest {

    private val fixedClock: Clock = Clock.fixed(
        Instant.parse("2023-10-27T12:00:00Z"),
        ZoneOffset.UTC,
    )

    @BeforeEach
    fun setUp() {
        setupMockUri()
        mockkStatic(String::getDesktopAutotypePairingAppNameOrNull)
    }

    @AfterEach
    fun tearDown() {
        unmockkStatic(Uri::class)
        unmockkStatic(String::getDesktopAutotypePairingAppNameOrNull)
    }

    @Test
    fun `toViewState should transform full CipherView into ViewState Login Content with Premium`() {
        val cipherView = createCipherView(type = CipherType.LOGIN, isEmpty = false)
        val viewState = cipherView.toViewState(
            previousState = null,
            isPremiumUser = true,
            totpCodeItemData = TotpCodeItemData(
                periodSeconds = 30,
                timeLeftSeconds = 15,
                verificationCode = "123456",
            ),
            clock = fixedClock,
            canDelete = true,
            canRestore = true,
            canAssignToCollections = true,
            canEdit = true,
            baseIconUrl = "https://example.com/",
            isIconLoadingDisabled = true,
            relatedLocations = persistentListOf(),
            hasOrganizations = true,
            isInAppUpgradeAvailable = false,
            isDesktopAutoTypeEnabled = false,
        )

        assertEquals(
            VaultItemState.ViewState.Content(
                common = createCommonContent(isEmpty = false, isPremiumUser = true)
                    .copy(currentCipher = cipherView),
                type = createLoginContent(isEmpty = false),
            ),
            viewState,
        )
    }

    @Suppress("MaxLineLength")
    @Test
    fun `toViewState should transform full CipherView into ViewState Login Content without Premium`() {
        val isPremiumUser = false
        val cipherView = createCipherView(type = CipherType.LOGIN, isEmpty = false)
        val viewState = cipherView.toViewState(
            previousState = null,
            isPremiumUser = isPremiumUser,
            totpCodeItemData = TotpCodeItemData(
                periodSeconds = 30,
                timeLeftSeconds = 15,
                verificationCode = "123456",
            ),
            clock = fixedClock,
            canDelete = true,
            canRestore = true,
            canAssignToCollections = true,
            canEdit = true,
            baseIconUrl = "https://example.com/",
            isIconLoadingDisabled = true,
            relatedLocations = persistentListOf(),
            hasOrganizations = true,
            isInAppUpgradeAvailable = false,
            isDesktopAutoTypeEnabled = false,
        )

        assertEquals(
            VaultItemState.ViewState.Content(
                common = createCommonContent(isEmpty = false, isPremiumUser = isPremiumUser)
                    .copy(currentCipher = cipherView),
                type = createLoginContent(isEmpty = false).copy(
                    isPremiumUser = isPremiumUser,
                    canViewTotpCode = false,
                ),
            ),
            viewState,
        )
    }

    @Suppress("MaxLineLength")
    @Test
    fun `toViewState should transform full CipherView into ViewState Login Content without Premium but with org totp access`() {
        val isPremiumUser = false
        val cipherView = createCipherView(
            type = CipherType.LOGIN,
            isEmpty = false,
        ).copy(organizationUseTotp = true)
        val viewState = cipherView.toViewState(
            previousState = null,
            isPremiumUser = isPremiumUser,
            totpCodeItemData = TotpCodeItemData(
                periodSeconds = 30,
                timeLeftSeconds = 15,
                verificationCode = "123456",
            ),
            clock = fixedClock,
            canDelete = true,
            canRestore = true,
            canAssignToCollections = true,
            canEdit = true,
            baseIconUrl = "https://example.com/",
            isIconLoadingDisabled = true,
            relatedLocations = persistentListOf(),
            hasOrganizations = true,
            isInAppUpgradeAvailable = false,
            isDesktopAutoTypeEnabled = false,
        )

        assertEquals(
            VaultItemState.ViewState.Content(
                common = createCommonContent(isEmpty = false, isPremiumUser = isPremiumUser)
                    .copy(currentCipher = cipherView),
                type = createLoginContent(isEmpty = false).copy(
                    isPremiumUser = isPremiumUser,
                    canViewTotpCode = true,
                    isTotpProvidedByOrganization = true,
                ),
            ),
            viewState,
        )
    }

    @Test
    fun `toViewState should transform empty CipherView into ViewState Login Content`() {
        val cipherView = createCipherView(type = CipherType.LOGIN, isEmpty = true)
        val viewState = cipherView.toViewState(
            previousState = null,
            isPremiumUser = true,
            totpCodeItemData = null,
            clock = fixedClock,
            canDelete = true,
            canRestore = true,
            canAssignToCollections = true,
            canEdit = true,
            baseIconUrl = "https://example.com/",
            isIconLoadingDisabled = true,
            relatedLocations = persistentListOf(),
            hasOrganizations = true,
            isInAppUpgradeAvailable = false,
            isDesktopAutoTypeEnabled = false,
        )

        assertEquals(
            VaultItemState.ViewState.Content(
                common = createCommonContent(isEmpty = true, isPremiumUser = true).copy(
                    currentCipher = cipherView,
                ),
                type = createLoginContent(isEmpty = true),
            ),
            viewState,
        )
    }

    @Suppress("MaxLineLength")
    @Test
    fun `toViewState should transform desktop app URIs into DesktopApp UriData when DesktopAutoType is enabled`() {
        val baseCipherView = createCipherView(type = CipherType.LOGIN, isEmpty = false)
        val validDesktopAppName = "Notepad"
        every {
            VALID_DESKTOP_APP_PAIRING_URI.getDesktopAutotypePairingAppNameOrNull()
        } returns validDesktopAppName
        val invalidDesktopAppUri = "desktopapp://invalid"
        every { invalidDesktopAppUri.getDesktopAutotypePairingAppNameOrNull() } returns null
        val cipherView = baseCipherView.copy(
            login = baseCipherView.login?.copy(
                uris = listOf(
                    LoginUriView(uri = "www.example.com", match = null, uriChecksum = null),
                    LoginUriView(
                        uri = VALID_DESKTOP_APP_PAIRING_URI,
                        match = UriMatchType.NEVER,
                        uriChecksum = null,
                    ),
                    LoginUriView(uri = invalidDesktopAppUri, match = null, uriChecksum = null),
                ),
            ),
        )
        val viewState = cipherView.toViewState(
            previousState = null,
            isPremiumUser = true,
            totpCodeItemData = TotpCodeItemData(
                periodSeconds = 30,
                timeLeftSeconds = 15,
                verificationCode = "123456",
            ),
            clock = fixedClock,
            canDelete = true,
            canRestore = true,
            canAssignToCollections = true,
            canEdit = true,
            baseIconUrl = "https://example.com/",
            isIconLoadingDisabled = true,
            relatedLocations = persistentListOf(),
            hasOrganizations = true,
            isInAppUpgradeAvailable = false,
            isDesktopAutoTypeEnabled = true,
        )

        assertEquals(
            VaultItemState.ViewState.Content(
                common = createCommonContent(isEmpty = false, isPremiumUser = true)
                    .copy(currentCipher = cipherView),
                type = createLoginContent(isEmpty = false).copy(
                    uris = persistentListOf(
                        VaultItemState.ViewState.Content.ItemType.Login.UriData.Website(
                            uri = "www.example.com",
                            isCopyable = true,
                            isLaunchable = true,
                        ),
                        VaultItemState.ViewState.Content.ItemType.Login.UriData.DesktopApp(
                            appName = validDesktopAppName.asText(),
                            isValid = true,
                        ),
                        VaultItemState.ViewState.Content.ItemType.Login.UriData.DesktopApp(
                            appName = BitwardenString.invalid_app_pairing.asText(),
                            isValid = false,
                        ),
                    ),
                ),
            ),
            viewState,
        )
    }

    @Suppress("MaxLineLength")
    @Test
    fun `toViewState should transform desktop app URIs into Website UriData when DesktopAutoType is disabled`() {
        val baseCipherView = createCipherView(type = CipherType.LOGIN, isEmpty = false)
        val cipherView = baseCipherView.copy(
            login = baseCipherView.login?.copy(
                uris = listOf(
                    LoginUriView(uri = "www.example.com", match = null, uriChecksum = null),
                    LoginUriView(
                        uri = VALID_DESKTOP_APP_PAIRING_URI,
                        match = UriMatchType.NEVER,
                        uriChecksum = null,
                    ),
                    LoginUriView(uri = "desktopapp://invalid", match = null, uriChecksum = null),
                ),
            ),
        )
        val viewState = cipherView.toViewState(
            previousState = null,
            isPremiumUser = true,
            totpCodeItemData = TotpCodeItemData(
                periodSeconds = 30,
                timeLeftSeconds = 15,
                verificationCode = "123456",
            ),
            clock = fixedClock,
            canDelete = true,
            canRestore = true,
            canAssignToCollections = true,
            canEdit = true,
            baseIconUrl = "https://example.com/",
            isIconLoadingDisabled = true,
            relatedLocations = persistentListOf(),
            hasOrganizations = true,
            isInAppUpgradeAvailable = false,
            isDesktopAutoTypeEnabled = false,
        )

        assertEquals(
            VaultItemState.ViewState.Content(
                common = createCommonContent(isEmpty = false, isPremiumUser = true)
                    .copy(currentCipher = cipherView),
                type = createLoginContent(isEmpty = false).copy(
                    uris = persistentListOf(
                        VaultItemState.ViewState.Content.ItemType.Login.UriData.Website(
                            uri = "www.example.com",
                            isCopyable = true,
                            isLaunchable = true,
                        ),
                        VaultItemState.ViewState.Content.ItemType.Login.UriData.Website(
                            uri = VALID_DESKTOP_APP_PAIRING_URI,
                            isCopyable = true,
                            isLaunchable = true,
                        ),
                        VaultItemState.ViewState.Content.ItemType.Login.UriData.Website(
                            uri = "desktopapp://invalid",
                            isCopyable = true,
                            isLaunchable = true,
                        ),
                    ),
                ),
            ),
            viewState,
        )
    }

    @Test
    fun `toViewState should transform full CipherView into ViewState Identity Content`() {
        val cipherView = createCipherView(type = CipherType.IDENTITY, isEmpty = false)
        val viewState = cipherView.toViewState(
            previousState = null,
            isPremiumUser = true,
            totpCodeItemData = null,
            clock = fixedClock,
            canDelete = true,
            canRestore = true,
            canAssignToCollections = true,
            canEdit = true,
            baseIconUrl = "https://example.com/",
            isIconLoadingDisabled = true,
            relatedLocations = persistentListOf(),
            hasOrganizations = true,
            isInAppUpgradeAvailable = false,
            isDesktopAutoTypeEnabled = false,
        )

        assertEquals(
            VaultItemState.ViewState.Content(
                common = createCommonContent(
                    isEmpty = false,
                    isPremiumUser = true,
                    iconResId = BitwardenDrawable.ic_id_card,
                )
                    .copy(currentCipher = cipherView),
                type = createIdentityContent(isEmpty = false),
            ),
            viewState,
        )
    }

    @Test
    fun `toViewState should transform empty CipherView into ViewState Identity Content`() {
        val cipherView = createCipherView(type = CipherType.IDENTITY, isEmpty = true)
        val viewState = cipherView.toViewState(
            previousState = null,
            isPremiumUser = true,
            totpCodeItemData = null,
            clock = fixedClock,
            canDelete = true,
            canRestore = true,
            canAssignToCollections = true,
            canEdit = true,
            baseIconUrl = "https://example.com/",
            isIconLoadingDisabled = true,
            relatedLocations = persistentListOf(),
            hasOrganizations = true,
            isInAppUpgradeAvailable = false,
            isDesktopAutoTypeEnabled = false,
        )

        assertEquals(
            VaultItemState.ViewState.Content(
                common = createCommonContent(
                    isEmpty = true,
                    isPremiumUser = true,
                    iconResId = BitwardenDrawable.ic_id_card,
                )
                    .copy(currentCipher = cipherView),
                type = createIdentityContent(isEmpty = true),
            ),
            viewState,
        )
    }

    @Suppress("MaxLineLength")
    @Test
    fun `toViewState should transform CipherView with odd naming into ViewState Identity Content`() {
        val initialCipherView = createCipherView(type = CipherType.IDENTITY, isEmpty = false)
        val cipherView = initialCipherView
            .copy(
                identity = initialCipherView.identity?.copy(
                    title = "MX",
                    firstName = null,
                    middleName = "middleName",
                    lastName = null,
                ),
            )
        val viewState = cipherView.toViewState(
            previousState = null,
            isPremiumUser = true,
            totpCodeItemData = null,
            clock = fixedClock,
            canDelete = true,
            canRestore = true,
            canAssignToCollections = true,
            canEdit = true,
            baseIconUrl = "https://example.com/",
            isIconLoadingDisabled = true,
            relatedLocations = persistentListOf(),
            hasOrganizations = true,
            isInAppUpgradeAvailable = false,
            isDesktopAutoTypeEnabled = false,
        )

        assertEquals(
            VaultItemState.ViewState.Content(
                common = createCommonContent(
                    isEmpty = false,
                    isPremiumUser = true,
                    iconResId = BitwardenDrawable.ic_id_card,
                )
                    .copy(currentCipher = cipherView),
                type = createIdentityContent(
                    isEmpty = false,
                    identityName = "Mx middleName",
                ),
            ),
            viewState,
        )
    }

    @Suppress("MaxLineLength")
    @Test
    fun `toViewState should transform CipherView with odd address into ViewState Identity Content`() {
        val initialCipherView = createCipherView(type = CipherType.IDENTITY, isEmpty = false)
        val cipherView = initialCipherView.copy(
            identity = initialCipherView.identity?.copy(
                address1 = null,
                address2 = null,
                address3 = "address3",
                city = null,
                state = "state",
                postalCode = null,
                country = null,
            ),
        )
        val result = cipherView.toViewState(
            previousState = null,
            isPremiumUser = true,
            totpCodeItemData = null,
            clock = fixedClock,
            canDelete = true,
            canRestore = true,
            canAssignToCollections = true,
            canEdit = true,
            baseIconUrl = "https://example.com/",
            isIconLoadingDisabled = true,
            relatedLocations = persistentListOf(),
            hasOrganizations = true,
            isInAppUpgradeAvailable = false,
            isDesktopAutoTypeEnabled = false,
        )

        assertEquals(
            VaultItemState.ViewState.Content(
                common = createCommonContent(
                    isEmpty = false,
                    isPremiumUser = true,
                    iconResId = BitwardenDrawable.ic_id_card,
                ).copy(
                    currentCipher = cipherView.copy(
                        identity = cipherView.identity?.copy(
                            address1 = null,
                            address2 = null,
                            address3 = "address3",
                            city = null,
                            state = "state",
                            postalCode = null,
                            country = null,
                        ),
                    ),
                ),
                type = createIdentityContent(
                    isEmpty = false,
                    address = """
                        address3
                        -, state, -
                    """.trimIndent(),
                ),
            ),
            result,
        )
    }

    @Test
    fun `toViewState should transform full CipherView into ViewState Secure Note Content`() {
        val cipherView = createCipherView(type = CipherType.SECURE_NOTE, isEmpty = false)
        val viewState = cipherView.toViewState(
            previousState = null,
            isPremiumUser = true,
            totpCodeItemData = null,
            clock = fixedClock,
            canDelete = true,
            canRestore = true,
            canAssignToCollections = true,
            canEdit = true,
            baseIconUrl = "https://example.com/",
            isIconLoadingDisabled = true,
            relatedLocations = persistentListOf(),
            hasOrganizations = true,
            isInAppUpgradeAvailable = false,
            isDesktopAutoTypeEnabled = false,
        )

        assertEquals(
            VaultItemState.ViewState.Content(
                common = createCommonContent(
                    isEmpty = false,
                    isPremiumUser = true,
                    iconResId = BitwardenDrawable.ic_note,
                )
                    .copy(currentCipher = cipherView),
                type = VaultItemState.ViewState.Content.ItemType.SecureNote,
            ),
            viewState,
        )
    }

    @Suppress("MaxLineLength")
    @Test
    fun `toViewState should transform empty Secure Note CipherView into ViewState Secure Note Content`() {
        val cipherView = createCipherView(type = CipherType.SECURE_NOTE, isEmpty = true)
        val viewState = cipherView.toViewState(
            previousState = null,
            isPremiumUser = true,
            totpCodeItemData = null,
            clock = fixedClock,
            canDelete = true,
            canRestore = true,
            canAssignToCollections = true,
            canEdit = true,
            baseIconUrl = "https://example.com/",
            isIconLoadingDisabled = true,
            relatedLocations = persistentListOf(),
            hasOrganizations = true,
            isInAppUpgradeAvailable = false,
            isDesktopAutoTypeEnabled = false,
        )

        val expectedState = VaultItemState.ViewState.Content(
            common = createCommonContent(
                isEmpty = true,
                isPremiumUser = true,
                iconResId = BitwardenDrawable.ic_note,
            )
                .copy(currentCipher = cipherView),
            type = VaultItemState.ViewState.Content.ItemType.SecureNote,
        )

        assertEquals(expectedState, viewState)
    }

    @Test
    fun `toViewState should transform full CipherView into ViewState SSH Key Content`() {
        val cipherView = createCipherView(type = CipherType.SSH_KEY, isEmpty = false)
        val viewState = cipherView.toViewState(
            previousState = null,
            isPremiumUser = true,
            totpCodeItemData = null,
            clock = fixedClock,
            canDelete = true,
            canRestore = true,
            canAssignToCollections = true,
            canEdit = true,
            baseIconUrl = "https://example.com/",
            isIconLoadingDisabled = true,
            relatedLocations = persistentListOf(),
            hasOrganizations = true,
            isInAppUpgradeAvailable = false,
            isDesktopAutoTypeEnabled = false,
        )
        assertEquals(
            VaultItemState.ViewState.Content(
                common = createCommonContent(
                    isEmpty = false,
                    isPremiumUser = true,
                    iconResId = BitwardenDrawable.ic_ssh_key,
                ).copy(
                    currentCipher = cipherView.copy(
                        name = "mockName",
                        sshKey = cipherView.sshKey?.copy(
                            publicKey = "publicKey",
                            privateKey = "privateKey",
                            fingerprint = "fingerprint",
                        ),
                    ),
                ),
                type = createSshKeyContent(isEmpty = false),
            ),
            viewState,
        )
    }

    @Test
    fun `toViewState should transform full CipherView into ViewState Drivers License Content`() {
        val cipherView = createCipherView(type = CipherType.DRIVERS_LICENSE, isEmpty = false)
            .copy(driversLicense = createMockDriversLicenseView(number = 1))
        val viewState = cipherView.toViewState(
            previousState = null,
            isPremiumUser = true,
            totpCodeItemData = null,
            clock = fixedClock,
            canDelete = true,
            canRestore = true,
            canAssignToCollections = true,
            canEdit = true,
            baseIconUrl = "https://example.com/",
            isIconLoadingDisabled = true,
            relatedLocations = persistentListOf(),
            hasOrganizations = true,
            isInAppUpgradeAvailable = false,
            isDesktopAutoTypeEnabled = false,
        )

        assertEquals(
            VaultItemState.ViewState.Content(
                common = createCommonContent(
                    isEmpty = false,
                    isPremiumUser = true,
                    iconResId = BitwardenDrawable.ic_note,
                )
                    .copy(currentCipher = cipherView),
                type = VaultItemState.ViewState.Content.ItemType.DriversLicense(
                    firstName = "mockFirstName-1",
                    middleName = "mockMiddleName-1",
                    lastName = "mockLastName-1",
                    licenseNumber = "mockLicenseNumber-1",
                    dateOfBirth = "May 11, 2006",
                    issuingCountry = "mockIssuingCountry-1",
                    issuingState = "mockIssuingState-1",
                    issuingAuthority = "mockIssuingAuthority-1",
                    issueDate = "June 15, 2024",
                    expirationDate = "November 25, 2031",
                    licenseClass = "mockLicenseClass-1",
                ),
            ),
            viewState,
        )
    }

    @Test
    fun `toViewState should transform empty CipherView into ViewState Drivers License Content`() {
        val cipherView = createCipherView(type = CipherType.DRIVERS_LICENSE, isEmpty = true)
        val viewState = cipherView.toViewState(
            previousState = null,
            isPremiumUser = true,
            totpCodeItemData = null,
            clock = fixedClock,
            canDelete = true,
            canRestore = true,
            canAssignToCollections = true,
            canEdit = true,
            baseIconUrl = "https://example.com/",
            isIconLoadingDisabled = true,
            relatedLocations = persistentListOf(),
            hasOrganizations = true,
            isInAppUpgradeAvailable = false,
            isDesktopAutoTypeEnabled = false,
        )

        assertEquals(
            VaultItemState.ViewState.Content(
                common = createCommonContent(
                    isEmpty = true,
                    isPremiumUser = true,
                    iconResId = BitwardenDrawable.ic_note,
                )
                    .copy(currentCipher = cipherView),
                type = VaultItemState.ViewState.Content.ItemType.DriversLicense(
                    firstName = null,
                    middleName = null,
                    lastName = null,
                    licenseNumber = null,
                    dateOfBirth = null,
                    issuingCountry = null,
                    issuingState = null,
                    issuingAuthority = null,
                    issueDate = null,
                    expirationDate = null,
                    licenseClass = null,
                ),
            ),
            viewState,
        )
    }

    @Test
    fun `toViewState should transform full CipherView into ViewState Passport Content`() {
        val cipherView = createCipherView(type = CipherType.PASSPORT, isEmpty = false)
            .copy(passport = createMockPassportView(number = 1))
        val viewState = cipherView.toViewState(
            previousState = null,
            isPremiumUser = true,
            totpCodeItemData = null,
            clock = fixedClock,
            canDelete = true,
            canRestore = true,
            canAssignToCollections = true,
            canEdit = true,
            baseIconUrl = "https://example.com/",
            isIconLoadingDisabled = true,
            relatedLocations = persistentListOf(),
            hasOrganizations = true,
            isInAppUpgradeAvailable = false,
            isDesktopAutoTypeEnabled = false,
        )

        assertEquals(
            VaultItemState.ViewState.Content(
                common = createCommonContent(
                    isEmpty = false,
                    isPremiumUser = true,
                    iconResId = BitwardenDrawable.ic_passport,
                )
                    .copy(currentCipher = cipherView),
                type = VaultItemState.ViewState.Content.ItemType.Passport(
                    givenName = "mockGivenName-1",
                    surname = "mockSurname-1",
                    dateOfBirth = "May 11, 2006",
                    sex = "mockSex-1",
                    birthPlace = "mockBirthPlace-1",
                    nationality = "mockNationality-1",
                    passportNumber = "mockPassportNumber-1",
                    passportType = "mockPassportType-1",
                    nationalIdentificationNumber = "mockNationalIdentificationNumber-1",
                    issuingCountry = "mockIssuingCountry-1",
                    issuingAuthority = "mockIssuingAuthority-1",
                    issueDate = "June 15, 2024",
                    expirationDate = "November 25, 2031",
                ),
            ),
            viewState,
        )
    }

    @Test
    fun `toViewState should transform empty CipherView into ViewState Passport Content`() {
        val cipherView = createCipherView(type = CipherType.PASSPORT, isEmpty = true)
        val viewState = cipherView.toViewState(
            previousState = null,
            isPremiumUser = true,
            totpCodeItemData = null,
            clock = fixedClock,
            canDelete = true,
            canRestore = true,
            canAssignToCollections = true,
            canEdit = true,
            baseIconUrl = "https://example.com/",
            isIconLoadingDisabled = true,
            relatedLocations = persistentListOf(),
            hasOrganizations = true,
            isInAppUpgradeAvailable = false,
            isDesktopAutoTypeEnabled = false,
        )

        assertEquals(
            VaultItemState.ViewState.Content(
                common = createCommonContent(
                    isEmpty = true,
                    isPremiumUser = true,
                    iconResId = BitwardenDrawable.ic_passport,
                )
                    .copy(currentCipher = cipherView),
                type = VaultItemState.ViewState.Content.ItemType.Passport(
                    givenName = null,
                    surname = null,
                    dateOfBirth = null,
                    sex = null,
                    birthPlace = null,
                    nationality = null,
                    passportNumber = null,
                    passportType = null,
                    nationalIdentificationNumber = null,
                    issuingCountry = null,
                    issuingAuthority = null,
                    issueDate = null,
                    expirationDate = null,
                ),
            ),
            viewState,
        )
    }

    @Suppress("MaxLineLength")
    @Test
    fun `toViewState should transform full CipherView into ViewState with iconData based on cipher type`() {
        mapOf(
            CipherType.LOGIN to BitwardenDrawable.ic_globe,
            CipherType.IDENTITY to BitwardenDrawable.ic_id_card,
            CipherType.CARD to BitwardenDrawable.ic_payment_card,
            CipherType.SECURE_NOTE to BitwardenDrawable.ic_note,
            CipherType.SSH_KEY to BitwardenDrawable.ic_ssh_key,
            CipherType.BANK_ACCOUNT to BitwardenDrawable.ic_payment_card,
        )
            .forEach {
                val cipherView = createCipherView(type = it.key, isEmpty = false)
                val viewState = cipherView.toViewState(
                    previousState = null,
                    isPremiumUser = true,
                    totpCodeItemData = null,
                    clock = fixedClock,
                    canDelete = true,
                    canRestore = true,
                    canAssignToCollections = true,
                    canEdit = true,
                    baseIconUrl = "https://example.com/",
                    isIconLoadingDisabled = true,
                    relatedLocations = persistentListOf(),
                    hasOrganizations = true,
                    isInAppUpgradeAvailable = false,
                    isDesktopAutoTypeEnabled = false,
                )
                assertEquals(
                    it.value,
                    (viewState.asContentOrNull()?.common?.iconData as? IconData.Local)?.iconRes,
                )
            }
    }

    @Suppress("MaxLineLength")
    @Test
    fun `toViewState should transform full CipherView into ViewState Card content with iconData based on payment card brand`() {
        mapOf<VaultCardBrand, Int>()
            .forEach {
                val cipherView = createCipherView(type = CipherType.CARD, isEmpty = false)
                    .copy(card = createMockCardView(number = 1, brand = it.key.toString()))
                val viewState = cipherView.toViewState(
                    previousState = null,
                    isPremiumUser = true,
                    totpCodeItemData = null,
                    clock = fixedClock,
                    canDelete = true,
                    canRestore = true,
                    canAssignToCollections = true,
                    canEdit = true,
                    baseIconUrl = "https://example.com/",
                    isIconLoadingDisabled = true,
                    relatedLocations = persistentListOf(),
                    hasOrganizations = true,
                    isInAppUpgradeAvailable = false,
                    isDesktopAutoTypeEnabled = false,
                )
                assertEquals(
                    IconData.Local(it.value),
                    (viewState
                        .asContentOrNull()
                        ?.type as? VaultItemState.ViewState.Content.ItemType.Card)
                        ?.paymentCardBrandIconData,
                )
            }
    }

    @Test
    fun `toViewState should format card number when transforming card content`() {
        val cipherView = createCipherView(type = CipherType.CARD, isEmpty = false)
            .copy(
                card = createMockCardView(
                    number = 1,
                    cardNumber = "4111111111111111",
                    brand = VaultCardBrand.VISA.name,
                ),
            )
        val viewState = cipherView.toViewState(
            previousState = null,
            isPremiumUser = true,
            totpCodeItemData = null,
            clock = fixedClock,
            canDelete = true,
            canRestore = true,
            canAssignToCollections = true,
            canEdit = true,
            baseIconUrl = "https://example.com/",
            isIconLoadingDisabled = true,
            relatedLocations = persistentListOf(),
            hasOrganizations = true,
            isInAppUpgradeAvailable = false,
            isDesktopAutoTypeEnabled = false,
        )

        assertEquals(
            "4111 1111 1111 1111",
            (viewState.asContentOrNull()?.type as? VaultItemState.ViewState.Content.ItemType.Card)
                ?.number
                ?.number,
        )
    }

    private fun setupMockUri() {
        mockkStatic(Uri::class)
        val uriMock = mockk<Uri>()
        every { Uri.parse(any()) } returns uriMock
        every { uriMock.host } returns "www.mockuri.com"
    }
}

private const val VALID_DESKTOP_APP_PAIRING_URI: String =
    "desktopapp://autotype?version=1.0.0&data=" +
        "eyJtZXRhZGF0YSI6eyJzY2hlbWFWZXJzaW9uIjp7Im1ham9yIjoxLCJtaW5vciI6MCwicGF0Y2giOjB9LCJwYWly" +
        "aW5nVGltZXN0YW1wIjoxNzAwMDAwMDAwfSwiYXBwRGF0YSI6eyJuYW1lIjoiTm90ZXBhZCIsIm5vcm1hbGl6ZWRQ" +
        "YXRoIjoiQzpcXFdpbmRvd3NcXG5vdGVwYWQuZXhlIn0sImNsaWVudERhdGEiOnsicGFja2FnaW5nVHlwZSI6Indp" +
        "bmRvd3MtbXNpeCJ9fQ"
