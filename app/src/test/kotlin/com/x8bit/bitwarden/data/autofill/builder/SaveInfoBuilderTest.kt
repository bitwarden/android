package com.x8bit.bitwarden.data.autofill.builder

import android.service.autofill.FillRequest
import android.service.autofill.SaveInfo
import android.view.View
import android.view.autofill.AutofillId
import com.bitwarden.core.data.manager.model.FlagKey
import com.bitwarden.core.data.util.mockBuilder
import com.x8bit.bitwarden.data.autofill.model.AutofillPartition
import com.x8bit.bitwarden.data.autofill.model.AutofillView
import com.x8bit.bitwarden.data.platform.manager.FeatureFlagManager
import com.x8bit.bitwarden.data.platform.repository.SettingsRepository
import io.mockk.every
import io.mockk.mockk
import io.mockk.mockkConstructor
import io.mockk.mockkObject
import io.mockk.unmockkConstructor
import io.mockk.unmockkObject
import io.mockk.verify
import kotlinx.coroutines.flow.MutableStateFlow
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import timber.log.Timber

class SaveInfoBuilderTest {
    private lateinit var saveInfoBuilder: SaveInfoBuilder

    private val mutableAutofillImprovementsFlag = MutableStateFlow(true)
    private val featureFlagManager: FeatureFlagManager = mockk {
        every {
            getFeatureFlag(FlagKey.AutofillImprovements)
        } answers { mutableAutofillImprovementsFlag.value }
    }
    private val settingsRepository: SettingsRepository = mockk()

    private val fillRequest: FillRequest = mockk {
        every { id } returns 55
    }
    private val autofillIdOptional: AutofillId = mockk()
    private val autofillViewDataOptional = AutofillView.Data(
        autofillId = autofillIdOptional,
        autofillOptions = emptyList(),
        autofillType = View.AUTOFILL_TYPE_TEXT,
        isFocused = true,
        textValue = null,
        hasPasswordTerms = false,
        website = null,
    )
    private val autofillIdValid: AutofillId = mockk()
    private val autofillViewDataValid = AutofillView.Data(
        autofillId = autofillIdValid,
        autofillOptions = emptyList(),
        autofillType = View.AUTOFILL_TYPE_TEXT,
        isFocused = true,
        textValue = null,
        hasPasswordTerms = false,
        website = null,
    )
    private val autofillPartitionCard: AutofillPartition.Card = AutofillPartition.Card(
        views = listOf(
            AutofillView.Card.Number(
                data = autofillViewDataValid,
            ),
            AutofillView.Card.SecurityCode(
                data = autofillViewDataOptional,
            ),
        ),
    )
    private val autofillPartitionLogin: AutofillPartition.Login = AutofillPartition.Login(
        views = listOf(
            AutofillView.Login.Password(
                data = autofillViewDataValid,
            ),
            AutofillView.Login.Username(
                data = autofillViewDataOptional,
            ),
        ),
    )
    private val autofillPartitionLoginUsernameOnly: AutofillPartition.Login =
        AutofillPartition.Login(
            views = listOf(
                AutofillView.Login.Username(
                    data = autofillViewDataValid,
                ),
            ),
        )
    private val autofillPartitionLoginEmailOnly: AutofillPartition.Login =
        AutofillPartition.Login(
            views = listOf(
                AutofillView.Login.Email(
                    data = autofillViewDataValid,
                ),
            ),
        )
    private val saveInfo: SaveInfo = mockk()

    @BeforeEach
    fun setup() {
        mockkObject(Timber.Forest)
        mockkConstructor(SaveInfo.Builder::class)
        saveInfoBuilder = SaveInfoBuilderImpl(
            featureFlagManager = featureFlagManager,
            settingsRepository = settingsRepository,
        )
        every { anyConstructed<SaveInfo.Builder>().build() } returns saveInfo
    }

    @AfterEach
    fun teardown() {
        unmockkConstructor(SaveInfo.Builder::class)
        unmockkObject(Timber.Forest)
    }

    private fun verifyLogged(reason: String) {
        verify(exactly = 1) { Timber.d(match<String> { it.contains(reason) }) }
    }

    @Test
    fun `build should return null if autofill disabled`() {
        // Setup
        every { settingsRepository.isAutofillSavePromptDisabled } returns true

        // Test
        val actual = saveInfoBuilder.build(
            autofillPartition = autofillPartitionCard,
            fillRequest = fillRequest,
            packageName = PACKAGE_NAME,
        )

        // Verify
        assertNull(actual)
    }

    @Test
    fun `build should log SAVE_INFO_DISABLED when save prompt disabled`() {
        // Setup
        every { settingsRepository.isAutofillSavePromptDisabled } returns true

        // Test
        val actual = saveInfoBuilder.build(
            autofillPartition = autofillPartitionCard,
            fillRequest = fillRequest,
            packageName = PACKAGE_NAME,
        )

        // Verify
        verifyLogged("SAVE_INFO_DISABLED")
    }

    @Suppress("MaxLineLength")
    @Test
    fun `build should return null for an identity partition since it never supports save requests`() {
        // Setup
        every { settingsRepository.isAutofillSavePromptDisabled } returns false
        val autofillPartitionIdentity = AutofillPartition.Identity(
            views = listOf(
                AutofillView.Identity.Email(
                    data = autofillViewDataValid,
                ),
            ),
        )

        // Test
        val actual = saveInfoBuilder.build(
            autofillPartition = autofillPartitionIdentity,
            fillRequest = fillRequest,
            packageName = PACKAGE_NAME,
        )

        // Verify
        assertNull(actual)
    }

    @Test
    fun `build should return null if autofill enabled and can't perform autofill`() {
        // Setup
        every { settingsRepository.isAutofillSavePromptDisabled } returns false

        // Test
        val actual = saveInfoBuilder.build(
            autofillPartition = AUTOFILL_PARTITION_LOGIN_EMPTY,
            fillRequest = fillRequest,
            packageName = PACKAGE_NAME,
        )

        // Verify
        assertNull(actual)
    }

    @Test
    fun `build should log SAVE_INFO_NO_PASSWORD_FIELD when no required save ids`() {
        // Setup
        every { settingsRepository.isAutofillSavePromptDisabled } returns false

        // Test
        val actual = saveInfoBuilder.build(
            autofillPartition = AUTOFILL_PARTITION_LOGIN_EMPTY,
            fillRequest = fillRequest,
            packageName = PACKAGE_NAME,
        )

        // Verify
        verifyLogged("SAVE_INFO_NO_PASSWORD_FIELD")
    }

    @Suppress("MaxLineLength")
    @Test
    fun `build should return null if autofill possible but flags indicate compat mode and is login`() {
        // Setup
        every { settingsRepository.isAutofillSavePromptDisabled } returns false
        every { fillRequest.flags } returns FillRequest.FLAG_COMPATIBILITY_MODE_REQUEST

        // Test
        val actual = saveInfoBuilder.build(
            autofillPartition = autofillPartitionLogin,
            fillRequest = fillRequest,
            packageName = PACKAGE_NAME,
        )

        // Verify
        assertNull(actual)
    }

    @Test
    fun `build should log SAVE_INFO_COMPAT_LOGIN when compat mode and login`() {
        // Setup
        every { settingsRepository.isAutofillSavePromptDisabled } returns false
        every { fillRequest.flags } returns FillRequest.FLAG_COMPATIBILITY_MODE_REQUEST

        // Test
        val actual = saveInfoBuilder.build(
            autofillPartition = autofillPartitionLogin,
            fillRequest = fillRequest,
            packageName = PACKAGE_NAME,
        )

        // Verify
        verifyLogged("SAVE_INFO_COMPAT_LOGIN")
    }

    @Suppress("MaxLineLength")
    @Test
    fun `build should return SaveInfo with flag set if autofill possible, flags indicate compat mode, and is card`() {
        // Setup
        every { settingsRepository.isAutofillSavePromptDisabled } returns false
        every { fillRequest.flags } returns FillRequest.FLAG_COMPATIBILITY_MODE_REQUEST
        mockBuilder<SaveInfo.Builder> {
            it.setOptionalIds(arrayOf(autofillIdOptional))
        }
        mockBuilder<SaveInfo.Builder> {
            it.setFlags(SaveInfo.FLAG_SAVE_ON_ALL_VIEWS_INVISIBLE)
        }

        // Test
        val actual = saveInfoBuilder.build(
            autofillPartition = autofillPartitionCard,
            fillRequest = fillRequest,
            packageName = PACKAGE_NAME,
        )

        // Verify
        assertEquals(saveInfo, actual)
        verify(exactly = 1) {
            anyConstructed<SaveInfo.Builder>().setOptionalIds(arrayOf(autofillIdOptional))
            anyConstructed<SaveInfo.Builder>().setFlags(SaveInfo.FLAG_SAVE_ON_ALL_VIEWS_INVISIBLE)
        }
    }

    @Suppress("MaxLineLength")
    @Test
    fun `build should set the save on all views invisible flag outside of compat mode when the improvements are enabled`() {
        // Setup
        every { settingsRepository.isAutofillSavePromptDisabled } returns false
        every { fillRequest.flags } returns 0
        mockBuilder<SaveInfo.Builder> {
            it.setOptionalIds(arrayOf(autofillIdOptional))
        }
        mockBuilder<SaveInfo.Builder> {
            it.setFlags(SaveInfo.FLAG_SAVE_ON_ALL_VIEWS_INVISIBLE)
        }

        // Test
        val actual = saveInfoBuilder.build(
            autofillPartition = autofillPartitionCard,
            fillRequest = fillRequest,
            packageName = PACKAGE_NAME,
        )

        // Verify
        assertEquals(saveInfo, actual)
        verify(exactly = 1) {
            anyConstructed<SaveInfo.Builder>().setFlags(SaveInfo.FLAG_SAVE_ON_ALL_VIEWS_INVISIBLE)
        }
    }

    @Suppress("MaxLineLength")
    @Test
    fun `build should not set the save on all views invisible flag outside of compat mode when the improvements are disabled`() {
        // Setup
        mutableAutofillImprovementsFlag.value = false
        saveInfoBuilder = SaveInfoBuilderImpl(
            featureFlagManager = featureFlagManager,
            settingsRepository = settingsRepository,
        )
        every { settingsRepository.isAutofillSavePromptDisabled } returns false
        every { fillRequest.flags } returns 0
        mockBuilder<SaveInfo.Builder> {
            it.setOptionalIds(arrayOf(autofillIdOptional))
        }

        // Test
        val actual = saveInfoBuilder.build(
            autofillPartition = autofillPartitionCard,
            fillRequest = fillRequest,
            packageName = PACKAGE_NAME,
        )

        // Verify
        assertEquals(saveInfo, actual)
        verify(exactly = 0) {
            anyConstructed<SaveInfo.Builder>().setFlags(SaveInfo.FLAG_SAVE_ON_ALL_VIEWS_INVISIBLE)
        }
    }

    @Suppress("MaxLineLength")
    @Test
    fun `build should return SaveInfo with the delay save flag for a username only login when the improvements are enabled`() {
        // Setup: the first screen of a login split over two screens. The save is delayed so it
        // waits for the password screen instead of asking as soon as the username screen is left.
        saveInfoBuilder = SaveInfoBuilderImpl(
            featureFlagManager = featureFlagManager,
            settingsRepository = settingsRepository,
        )
        every { settingsRepository.isAutofillSavePromptDisabled } returns false
        every { fillRequest.flags } returns 0
        mockBuilder<SaveInfo.Builder> {
            it.setFlags(DELAY_AND_SAVE_ON_ALL_VIEWS_INVISIBLE)
        }

        // Test
        val actual = saveInfoBuilder.build(
            autofillPartition = autofillPartitionLoginUsernameOnly,
            fillRequest = fillRequest,
            packageName = PACKAGE_NAME,
        )

        // Verify
        assertEquals(saveInfo, actual)
        verify(exactly = 1) {
            anyConstructed<SaveInfo.Builder>().setFlags(DELAY_AND_SAVE_ON_ALL_VIEWS_INVISIBLE)
        }
    }

    @Suppress("MaxLineLength")
    @Test
    fun `build should return SaveInfo with the delay save flag for an email only login when the improvements are enabled`() {
        // Setup: an email only first screen. The save is delayed so it
        // waits for the password screen instead of asking as soon as the username screen is left.
        saveInfoBuilder = SaveInfoBuilderImpl(
            featureFlagManager = featureFlagManager,
            settingsRepository = settingsRepository,
        )
        every { settingsRepository.isAutofillSavePromptDisabled } returns false
        every { fillRequest.flags } returns 0
        mockBuilder<SaveInfo.Builder> {
            it.setFlags(DELAY_AND_SAVE_ON_ALL_VIEWS_INVISIBLE)
        }

        // Test
        val actual = saveInfoBuilder.build(
            autofillPartition = autofillPartitionLoginEmailOnly,
            fillRequest = fillRequest,
            packageName = PACKAGE_NAME,
        )

        // Verify
        assertEquals(saveInfo, actual)
        verify(exactly = 1) {
            anyConstructed<SaveInfo.Builder>().setFlags(DELAY_AND_SAVE_ON_ALL_VIEWS_INVISIBLE)
        }
    }

    @Suppress("MaxLineLength")
    @Test
    fun `build should return null for a username only login when the improvements are disabled`() {
        // Setup: the original behavior, a username only screen has no save info
        mutableAutofillImprovementsFlag.value = false
        saveInfoBuilder = SaveInfoBuilderImpl(
            featureFlagManager = featureFlagManager,
            settingsRepository = settingsRepository,
        )
        every { settingsRepository.isAutofillSavePromptDisabled } returns false
        every { fillRequest.flags } returns 0

        // Test
        val actual = saveInfoBuilder.build(
            autofillPartition = autofillPartitionLoginUsernameOnly,
            fillRequest = fillRequest,
            packageName = PACKAGE_NAME,
        )

        // Verify
        assertNull(actual)
    }
}

private const val PACKAGE_NAME: String = "com.google"
private const val DELAY_AND_SAVE_ON_ALL_VIEWS_INVISIBLE: Int =
    SaveInfo.FLAG_DELAY_SAVE or SaveInfo.FLAG_SAVE_ON_ALL_VIEWS_INVISIBLE
private val AUTOFILL_PARTITION_LOGIN_EMPTY: AutofillPartition.Login = AutofillPartition.Login(
    views = listOf(),
)
