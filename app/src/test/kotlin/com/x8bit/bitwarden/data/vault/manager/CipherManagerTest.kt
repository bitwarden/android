package com.x8bit.bitwarden.data.vault.manager

import android.net.Uri
import androidx.core.net.toUri
import com.bitwarden.core.data.manager.dispatcher.FakeDispatcherManager
import com.bitwarden.core.data.manager.model.FlagKey
import com.bitwarden.core.data.repository.util.bufferedMutableSharedFlow
import com.bitwarden.core.data.util.asFailure
import com.bitwarden.core.data.util.asSuccess
import com.bitwarden.data.manager.file.FileManager
import com.bitwarden.network.exception.CookieRedirectException
import com.bitwarden.network.model.ArchiveCipherResponseJson
import com.bitwarden.network.model.AttachmentJsonRequest
import com.bitwarden.network.model.CreateCipherInOrganizationJsonRequest
import com.bitwarden.network.model.CreateCipherResponseJson
import com.bitwarden.network.model.GetCipherResponse
import com.bitwarden.network.model.SdkInvalidJsonResponse
import com.bitwarden.network.model.ShareCipherJsonRequest
import com.bitwarden.network.model.SyncResponseJson
import com.bitwarden.network.model.UnarchiveCipherResponseJson
import com.bitwarden.network.model.UpdateCipherCollectionsJsonRequest
import com.bitwarden.network.model.UpdateCipherCollectionsResponseJson
import com.bitwarden.network.model.UpdateCipherResponseJson
import com.bitwarden.network.model.createMockAttachment
import com.bitwarden.network.model.createMockAttachmentResponse
import com.bitwarden.network.model.createMockCipher
import com.bitwarden.network.model.createMockCipherJsonRequest
import com.bitwarden.network.model.createMockCollection
import com.bitwarden.network.model.createMockLogin
import com.bitwarden.network.service.CiphersService
import com.bitwarden.network.service.DownloadService
import com.bitwarden.vault.Attachment
import com.bitwarden.vault.AttachmentFileUploadType
import com.bitwarden.vault.AttachmentView
import com.bitwarden.vault.Cipher
import com.bitwarden.vault.CipherView
import com.bitwarden.vault.CreateAttachmentRequest
import com.bitwarden.vault.CreatedAttachment
import com.bitwarden.vault.EditCipherException
import com.bitwarden.vault.EncryptionContext
import com.x8bit.bitwarden.data.auth.datasource.disk.model.AccountJson
import com.x8bit.bitwarden.data.auth.datasource.disk.model.AccountTokensJson
import com.x8bit.bitwarden.data.auth.datasource.disk.model.UserStateJson
import com.x8bit.bitwarden.data.auth.datasource.disk.util.FakeAuthDiskSource
import com.x8bit.bitwarden.data.platform.datasource.disk.util.FakeSettingsDiskSource
import com.x8bit.bitwarden.data.platform.error.NoActiveUserException
import com.x8bit.bitwarden.data.platform.manager.FeatureFlagManager
import com.x8bit.bitwarden.data.platform.manager.PushManager
import com.x8bit.bitwarden.data.platform.manager.ReviewPromptManager
import com.x8bit.bitwarden.data.platform.manager.model.SyncCipherDeleteData
import com.x8bit.bitwarden.data.platform.manager.model.SyncCipherUpsertData
import com.x8bit.bitwarden.data.vault.datasource.disk.VaultDiskSource
import com.x8bit.bitwarden.data.vault.datasource.sdk.VaultSdkSource
import com.x8bit.bitwarden.data.vault.datasource.sdk.model.SdkApiResult
import com.x8bit.bitwarden.data.vault.datasource.sdk.model.UpdateCipherCollectionsResult
import com.x8bit.bitwarden.data.vault.datasource.sdk.model.createMockAttachmentView
import com.x8bit.bitwarden.data.vault.datasource.sdk.model.createMockCipherView
import com.x8bit.bitwarden.data.vault.datasource.sdk.model.createMockEncryptionContext
import com.x8bit.bitwarden.data.vault.datasource.sdk.model.createMockSdkAttachment
import com.x8bit.bitwarden.data.vault.datasource.sdk.model.createMockSdkCipher
import com.x8bit.bitwarden.data.vault.manager.model.GetCipherResult
import com.x8bit.bitwarden.data.vault.repository.model.ArchiveCipherResult
import com.x8bit.bitwarden.data.vault.repository.model.CreateAttachmentResult
import com.x8bit.bitwarden.data.vault.repository.model.CreateCipherResult
import com.x8bit.bitwarden.data.vault.repository.model.DeleteAttachmentResult
import com.x8bit.bitwarden.data.vault.repository.model.DeleteCipherResult
import com.x8bit.bitwarden.data.vault.repository.model.DownloadAttachmentResult
import com.x8bit.bitwarden.data.vault.repository.model.RestoreCipherResult
import com.x8bit.bitwarden.data.vault.repository.model.ShareCipherResult
import com.x8bit.bitwarden.data.vault.repository.model.UnarchiveCipherResult
import com.x8bit.bitwarden.data.vault.repository.model.UpdateCipherResult
import com.x8bit.bitwarden.data.vault.repository.util.toAttachmentJsonResponse
import com.x8bit.bitwarden.data.vault.repository.util.toCipherCreateRequest
import com.x8bit.bitwarden.data.vault.repository.util.toCipherEditRequest
import com.x8bit.bitwarden.data.vault.repository.util.toEncryptedNetworkCipher
import com.x8bit.bitwarden.data.vault.repository.util.toEncryptedNetworkCipherResponse
import com.x8bit.bitwarden.data.vault.repository.util.toEncryptedSdkCipher
import com.x8bit.bitwarden.data.vault.repository.util.toNetworkAttachmentRequest
import io.mockk.Ordering
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.just
import io.mockk.mockk
import io.mockk.mockkConstructor
import io.mockk.mockkStatic
import io.mockk.runs
import io.mockk.unmockkConstructor
import io.mockk.unmockkStatic
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.runTest
import okhttp3.ResponseBody
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows
import java.io.File
import java.io.InputStream
import java.time.Clock
import java.time.Instant
import java.time.ZoneOffset
import java.time.temporal.ChronoUnit

@Suppress("LargeClass")
class CipherManagerTest {

    private val clock: Clock = Clock.fixed(
        Instant.parse("2023-10-27T12:00:00Z"),
        ZoneOffset.UTC,
    )
    private val fileManager: FileManager = mockk {
        coEvery { delete(*anyVararg()) } just runs
    }
    private val fakeAuthDiskSource = FakeAuthDiskSource()
    private val fakeSettingsDiskSource = FakeSettingsDiskSource()
    private val ciphersService: CiphersService = mockk()
    private val vaultDiskSource: VaultDiskSource = mockk()
    private val vaultSdkSource: VaultSdkSource = mockk()
    private val featureFlagManager: FeatureFlagManager = mockk {
        every { getFeatureFlag(FlagKey.SdkCipherOperations) } returns false
    }
    private val reviewPromptManager: ReviewPromptManager = mockk {
        every { registerAddCipherAction() } just runs
    }
    private val mutableSyncCipherDeleteFlow = bufferedMutableSharedFlow<SyncCipherDeleteData>()
    private val mutableSyncCipherUpsertFlow = bufferedMutableSharedFlow<SyncCipherUpsertData>()
    private val pushManager: PushManager = mockk {
        every { syncCipherDeleteFlow } returns mutableSyncCipherDeleteFlow
        every { syncCipherUpsertFlow } returns mutableSyncCipherUpsertFlow
    }
    private val downloadService: DownloadService = mockk()

    private val cipherManager: CipherManager = CipherManagerImpl(
        downloadService = downloadService,
        ciphersService = ciphersService,
        settingsDiskSource = fakeSettingsDiskSource,
        vaultDiskSource = vaultDiskSource,
        vaultSdkSource = vaultSdkSource,
        featureFlagManager = featureFlagManager,
        authDiskSource = fakeAuthDiskSource,
        fileManager = fileManager,
        clock = clock,
        reviewPromptManager = reviewPromptManager,
        pushManager = pushManager,
        dispatcherManager = FakeDispatcherManager(),
    )

    @BeforeEach
    fun setup() {
        mockkStatic(Uri::class)
        mockkConstructor(NoActiveUserException::class)
        every {
            anyConstructed<NoActiveUserException>() == any<NoActiveUserException>()
        } returns true
        mockkConstructor(IllegalStateException::class)
        every {
            anyConstructed<IllegalStateException>() == any<IllegalStateException>()
        } returns true
    }

    @AfterEach
    fun tearDown() {
        unmockkStatic(Uri::class, Instant::class)
        unmockkStatic(
            Cipher::toEncryptedNetworkCipherResponse,
            SyncResponseJson.Cipher::toEncryptedSdkCipher,
        )
        unmockkConstructor(NoActiveUserException::class)
        unmockkConstructor(IllegalStateException::class)
    }

    @Test
    fun `createCipher with no active user should return CreateCipherResult failure`() = runTest {
        fakeAuthDiskSource.userState = null

        val result = cipherManager.createCipher(cipherView = mockk())

        assertEquals(
            CreateCipherResult.Error(
                errorMessage = null,
                error = NoActiveUserException(),
            ),
            result,
        )
    }

    @Test
    fun `createCipher with encryptCipher failure should return CreateCipherResult failure`() =
        runTest {
            fakeAuthDiskSource.userState = MOCK_USER_STATE
            val userId = "mockId-1"
            val mockCipherView = createMockCipherView(number = 1)
            val error = IllegalStateException()
            coEvery {
                vaultSdkSource.encryptCipher(
                    userId = userId,
                    cipherView = mockCipherView,
                )
            } returns error.asFailure()

            val result = cipherManager.createCipher(cipherView = mockCipherView)

            assertEquals(CreateCipherResult.Error(errorMessage = null, error = error), result)
        }

    @Test
    @Suppress("MaxLineLength")
    fun `createCipher with ciphersService createCipher failure should return CreateCipherResult failure`() =
        runTest {
            fakeAuthDiskSource.userState = MOCK_USER_STATE
            val userId = "mockId-1"
            val mockCipherView = createMockCipherView(number = 1)
            val error = IllegalStateException()
            coEvery {
                vaultSdkSource.encryptCipher(
                    userId = userId,
                    cipherView = mockCipherView,
                )
            } returns createMockEncryptionContext(
                number = 1,
                cipher = createMockSdkCipher(number = 1, clock = clock),
            ).asSuccess()
            coEvery {
                ciphersService.createCipher(
                    body = createMockCipherJsonRequest(
                        number = 1,
                        login = createMockLogin(number = 1, uri = null),
                    ),
                )
            } returns error.asFailure()

            val result = cipherManager.createCipher(cipherView = mockCipherView)

            assertEquals(CreateCipherResult.Error(errorMessage = null, error = error), result)
        }

    @Suppress("MaxLineLength")
    @Test
    fun `createCipher with ciphersService createCipher Invalid response should return CreateCipherResult failure`() =
        runTest {
            fakeAuthDiskSource.userState = MOCK_USER_STATE
            val userId = "mockId-1"
            val mockCipherView = createMockCipherView(number = 1)
            coEvery {
                vaultSdkSource.encryptCipher(
                    userId = userId,
                    cipherView = mockCipherView,
                )
            } returns createMockEncryptionContext(
                number = 1,
                cipher = createMockSdkCipher(number = 1, clock = clock),
            ).asSuccess()
            coEvery {
                ciphersService.createCipher(
                    body = createMockCipherJsonRequest(
                        number = 1,
                        login = createMockLogin(number = 1, uri = null),
                    ),
                )
            } returns CreateCipherResponseJson.Invalid(
                message = "You do not have permission to edit this.",
                validationErrors = null,
            ).asSuccess()

            val result = cipherManager.createCipher(cipherView = mockCipherView)

            assertEquals(
                CreateCipherResult.Error(
                    errorMessage = "You do not have permission to edit this.",
                    error = null,
                ),
                result,
            )
        }

    @Test
    @Suppress("MaxLineLength")
    fun `createCipher with ciphersService createCipher success should return CreateCipherResult success and increment addCipherActionCount`() =
        runTest {
            fakeAuthDiskSource.userState = MOCK_USER_STATE
            val userId = "mockId-1"
            val mockCipherView = createMockCipherView(number = 1)
            coEvery {
                vaultSdkSource.encryptCipher(
                    userId = userId,
                    cipherView = mockCipherView,
                )
            } returns createMockEncryptionContext(
                number = 1,
                cipher = createMockSdkCipher(number = 1, clock = clock),
            ).asSuccess()
            val mockCipher = createMockCipher(number = 1)
            coEvery {
                ciphersService.createCipher(
                    body = createMockCipherJsonRequest(
                        number = 1,
                        login = createMockLogin(number = 1, uri = null),
                    ),
                )
            } returns CreateCipherResponseJson.Success(mockCipher).asSuccess()
            coEvery { vaultDiskSource.saveCipher(userId, mockCipher) } just runs

            val result = cipherManager.createCipher(cipherView = mockCipherView)

            assertEquals(
                CreateCipherResult.Success(cipherId = mockCipher.id),
                result,
            )
            coVerify(ordering = Ordering.ORDERED) {
                vaultDiskSource.saveCipher(userId, mockCipher)
                reviewPromptManager.registerAddCipherAction()
            }
        }

    @Test
    @Suppress("MaxLineLength")
    fun `createCipher with SdkCipherOperations enabled should create through the SDK without writing to disk`() =
        runTest {
            every { featureFlagManager.getFeatureFlag(FlagKey.SdkCipherOperations) } returns true
            fakeAuthDiskSource.userState = MOCK_USER_STATE
            val userId = "mockId-1"
            val mockCipherView = createMockCipherView(number = 1)
            val request = requireNotNull(
                mockCipherView.toCipherCreateRequest(collectionIds = emptyList()),
            )
            coEvery {
                vaultSdkSource.createCipher(userId = userId, request = request)
            } returns SdkApiResult.Success(data = mockCipherView).asSuccess()

            val result = cipherManager.createCipher(cipherView = mockCipherView)

            assertEquals(CreateCipherResult.Success(cipherId = "mockId-1"), result)
            coVerify(exactly = 1) {
                vaultSdkSource.createCipher(userId = userId, request = request)
                reviewPromptManager.registerAddCipherAction()
            }
            coVerify(exactly = 0) {
                vaultSdkSource.encryptCipher(any(), any())
                vaultDiskSource.saveCipher(any(), any())
            }
        }

    @Test
    fun `createCipher with SdkCipherOperations enabled and SDK failure should return Error`() =
        runTest {
            every { featureFlagManager.getFeatureFlag(FlagKey.SdkCipherOperations) } returns true
            fakeAuthDiskSource.userState = MOCK_USER_STATE
            val userId = "mockId-1"
            val mockCipherView = createMockCipherView(number = 1)
            val error = IllegalStateException("SDK failure")
            coEvery {
                vaultSdkSource.createCipher(userId = userId, request = any())
            } returns error.asFailure()

            val result = cipherManager.createCipher(cipherView = mockCipherView)

            assertEquals(CreateCipherResult.Error(error = error), result)
            coVerify(exactly = 0) {
                reviewPromptManager.registerAddCipherAction()
                vaultDiskSource.saveCipher(any(), any())
            }
        }

    @Test
    @Suppress("MaxLineLength")
    fun `updateCipher with SdkCipherOperations enabled and a server error should return the server message`() =
        runTest {
            every { featureFlagManager.getFeatureFlag(FlagKey.SdkCipherOperations) } returns true
            fakeAuthDiskSource.userState = MOCK_USER_STATE
            coEvery {
                vaultSdkSource.editCipher(userId = "mockId-1", request = any())
            } returns SdkApiResult
                .Error(
                    errorResponse = SdkInvalidJsonResponse(message = "The cipher is out of date."),
                )
                .asSuccess()

            val result = cipherManager.updateCipher(
                cipherId = "mockId-1",
                cipherView = createMockCipherView(number = 1),
            )

            assertEquals(
                UpdateCipherResult.Error(
                    errorMessage = "The cipher is out of date.",
                    error = null,
                ),
                result,
            )
        }

    @Test
    @Suppress("MaxLineLength")
    fun `hardDeleteCipher with SdkCipherOperations enabled should delete through the SDK without writing to disk`() =
        runTest {
            every { featureFlagManager.getFeatureFlag(FlagKey.SdkCipherOperations) } returns true
            fakeAuthDiskSource.userState = MOCK_USER_STATE
            coEvery {
                vaultSdkSource.deleteCipher(userId = "mockId-1", cipherId = "mockId-1")
            } returns Unit.asSuccess()

            val result = cipherManager.hardDeleteCipher(cipherId = "mockId-1")

            assertEquals(DeleteCipherResult.Success, result)
            coVerify(exactly = 0) {
                ciphersService.hardDeleteCipher(any())
                vaultDiskSource.deleteCipher(any(), any())
            }
        }

    @Test
    @Suppress("MaxLineLength")
    fun `hardDeleteCipher with SdkCipherOperations enabled and an SDK failure should return Error`() =
        runTest {
            every { featureFlagManager.getFeatureFlag(FlagKey.SdkCipherOperations) } returns true
            fakeAuthDiskSource.userState = MOCK_USER_STATE
            val error = IllegalStateException("SDK failure")
            coEvery {
                vaultSdkSource.deleteCipher(userId = "mockId-1", cipherId = "mockId-1")
            } returns error.asFailure()

            val result = cipherManager.hardDeleteCipher(cipherId = "mockId-1")

            assertEquals(DeleteCipherResult.Error(error = error), result)
        }

    @Test
    @Suppress("MaxLineLength")
    fun `softDeleteCipher with SdkCipherOperations enabled should trash it through the SDK without writing to disk`() =
        runTest {
            every { featureFlagManager.getFeatureFlag(FlagKey.SdkCipherOperations) } returns true
            fakeAuthDiskSource.userState = MOCK_USER_STATE
            coEvery {
                vaultSdkSource.softDeleteCipher(userId = "mockId-1", cipherId = "mockId-1")
            } returns Unit.asSuccess()

            val result = cipherManager.softDeleteCipher(
                cipherId = "mockId-1",
                cipherView = createMockCipherView(number = 1),
            )

            assertEquals(DeleteCipherResult.Success, result)
            coVerify(exactly = 0) {
                vaultSdkSource.editCipher(any(), any())
                ciphersService.softDeleteCipher(any())
                vaultDiskSource.saveCipher(any(), any())
            }
        }

    @Test
    @Suppress("MaxLineLength")
    fun `restoreCipher with SdkCipherOperations enabled should restore through the SDK without writing to disk`() =
        runTest {
            every { featureFlagManager.getFeatureFlag(FlagKey.SdkCipherOperations) } returns true
            fakeAuthDiskSource.userState = MOCK_USER_STATE
            val cipherView = createMockCipherView(number = 1)
            coEvery {
                vaultSdkSource.restoreCipher(userId = "mockId-1", cipherId = "mockId-1")
            } returns cipherView.asSuccess()

            val result = cipherManager.restoreCipher(cipherId = "mockId-1", cipherView = cipherView)

            assertEquals(RestoreCipherResult.Success, result)
            coVerify(exactly = 0) {
                ciphersService.restoreCipher(any())
                vaultDiskSource.saveCipher(any(), any())
            }
        }

    @Test
    @Suppress("MaxLineLength")
    fun `shareCipher with SdkCipherOperations enabled should share through the SDK without writing to disk`() =
        runTest {
            every { featureFlagManager.getFeatureFlag(FlagKey.SdkCipherOperations) } returns true
            fakeAuthDiskSource.userState = MOCK_USER_STATE
            val cipherView = createMockCipherView(number = 1).copy(attachments = null)
            val collectionIds = listOf("mockCollectionId-1")
            coEvery {
                vaultSdkSource.shareCipher(
                    userId = "mockId-1",
                    cipherView = cipherView,
                    organizationId = "mockOrganizationId-1",
                    collectionIds = collectionIds,
                )
            } returns cipherView.asSuccess()

            val result = cipherManager.shareCipher(
                cipherId = "mockId-1",
                organizationId = "mockOrganizationId-1",
                cipherView = cipherView,
                collectionIds = collectionIds,
            )

            assertEquals(ShareCipherResult.Success, result)
            coVerify(exactly = 0) {
                ciphersService.shareCipher(any(), any())
                vaultDiskSource.saveCipher(any(), any())
            }
        }

    @Test
    @Suppress("MaxLineLength")
    fun `updateCipherCollections with SdkCipherOperations enabled should update through the SDK without writing to disk`() =
        runTest {
            every { featureFlagManager.getFeatureFlag(FlagKey.SdkCipherOperations) } returns true
            fakeAuthDiskSource.userState = MOCK_USER_STATE
            val collectionIds = listOf("mockCollectionId-1")
            coEvery {
                vaultSdkSource.updateCipherCollections(
                    userId = "mockId-1",
                    cipherId = "mockId-1",
                    collectionIds = collectionIds,
                )
            } returns UpdateCipherCollectionsResult
                .Updated(cipherView = createMockCipherView(number = 1))
                .asSuccess()

            val result = cipherManager.updateCipherCollections(
                cipherId = "mockId-1",
                collectionIds = collectionIds,
            )

            assertEquals(ShareCipherResult.Success, result)
            coVerify(exactly = 0) {
                vaultDiskSource.saveCipher(any(), any())
                vaultDiskSource.deleteCipher(any(), any())
            }
        }

    @Test
    @Suppress("MaxLineLength")
    fun `updateCipherCollections with SdkCipherOperations enabled and no longer accessible should delete it from disk`() =
        runTest {
            every { featureFlagManager.getFeatureFlag(FlagKey.SdkCipherOperations) } returns true
            fakeAuthDiskSource.userState = MOCK_USER_STATE
            coEvery {
                vaultSdkSource.updateCipherCollections(any(), any(), any())
            } returns UpdateCipherCollectionsResult.NoLongerAccessible.asSuccess()
            coEvery { vaultDiskSource.deleteCipher("mockId-1", "mockId-1") } just runs

            val result = cipherManager.updateCipherCollections(
                cipherId = "mockId-1",
                collectionIds = emptyList(),
            )

            assertEquals(ShareCipherResult.Success, result)
            coVerify(exactly = 1) { vaultDiskSource.deleteCipher("mockId-1", "mockId-1") }
        }

    @Test
    @Suppress("MaxLineLength")
    fun `updateCipherCollections with SdkCipherOperations enabled and another SDK failure should return Error`() =
        runTest {
            every { featureFlagManager.getFeatureFlag(FlagKey.SdkCipherOperations) } returns true
            fakeAuthDiskSource.userState = MOCK_USER_STATE
            val error = IllegalStateException("SDK failure")
            coEvery {
                vaultSdkSource.updateCipherCollections(any(), any(), any())
            } returns error.asFailure()

            val result = cipherManager.updateCipherCollections(
                cipherId = "mockId-1",
                collectionIds = emptyList(),
            )

            assertEquals(ShareCipherResult.Error(error = error), result)
            coVerify(exactly = 0) { vaultDiskSource.deleteCipher(any(), any()) }
        }

    @Test
    @Suppress("MaxLineLength")
    fun `createCipher with SdkCipherOperations enabled and a server error should return the server message`() =
        runTest {
            every { featureFlagManager.getFeatureFlag(FlagKey.SdkCipherOperations) } returns true
            fakeAuthDiskSource.userState = MOCK_USER_STATE
            coEvery {
                vaultSdkSource.createCipher(userId = "mockId-1", request = any())
            } returns SdkApiResult
                .Error(errorResponse = SdkInvalidJsonResponse(message = "Name is invalid."))
                .asSuccess()

            val result = cipherManager.createCipher(cipherView = createMockCipherView(number = 1))

            assertEquals(
                CreateCipherResult.Error(errorMessage = "Name is invalid.", error = null),
                result,
            )
            coVerify(exactly = 0) { reviewPromptManager.registerAddCipherAction() }
        }

    @Test
    @Suppress("MaxLineLength")
    fun `createCipherInOrganization with SdkCipherOperations enabled should create through the SDK with the collections`() =
        runTest {
            every { featureFlagManager.getFeatureFlag(FlagKey.SdkCipherOperations) } returns true
            fakeAuthDiskSource.userState = MOCK_USER_STATE
            val userId = "mockId-1"
            val collectionIds = listOf("mockCollectionId-1", "mockCollectionId-2")
            val mockCipherView = createMockCipherView(number = 1)
            val request = requireNotNull(
                mockCipherView.toCipherCreateRequest(collectionIds = collectionIds),
            )
            coEvery {
                vaultSdkSource.createCipher(userId = userId, request = request)
            } returns SdkApiResult.Success(data = mockCipherView).asSuccess()

            val result = cipherManager.createCipherInOrganization(
                cipherView = mockCipherView,
                collectionIds = collectionIds,
            )

            assertEquals(CreateCipherResult.Success(cipherId = "mockId-1"), result)
            coVerify(exactly = 1) {
                vaultSdkSource.createCipher(userId = userId, request = request)
                reviewPromptManager.registerAddCipherAction()
            }
            coVerify(exactly = 0) {
                ciphersService.createCipherInOrganization(any())
                vaultDiskSource.saveCipher(any(), any())
            }
        }

    @Test
    @Suppress("MaxLineLength")
    fun `updateCipher with SdkCipherOperations enabled should edit through the SDK without writing to disk`() =
        runTest {
            every { featureFlagManager.getFeatureFlag(FlagKey.SdkCipherOperations) } returns true
            fakeAuthDiskSource.userState = MOCK_USER_STATE
            val userId = "mockId-1"
            val cipherId = "mockId-1"
            val mockCipherView = createMockCipherView(number = 1)
            val request = requireNotNull(mockCipherView.toCipherEditRequest(cipherId = cipherId))
            coEvery {
                vaultSdkSource.editCipher(userId = userId, request = request)
            } returns SdkApiResult.Success(data = mockCipherView).asSuccess()

            val result = cipherManager.updateCipher(
                cipherId = cipherId,
                cipherView = mockCipherView,
            )

            assertEquals(UpdateCipherResult.Success, result)
            coVerify(exactly = 1) {
                vaultSdkSource.editCipher(userId = userId, request = request)
            }
            coVerify(exactly = 0) {
                vaultSdkSource.encryptCipher(any(), any())
                vaultDiskSource.saveCipher(any(), any())
            }
        }

    @Test
    fun `updateCipher with SdkCipherOperations enabled and SDK failure should return Error`() =
        runTest {
            every { featureFlagManager.getFeatureFlag(FlagKey.SdkCipherOperations) } returns true
            fakeAuthDiskSource.userState = MOCK_USER_STATE
            val userId = "mockId-1"
            val cipherId = "mockId-1"
            val error = EditCipherException.ItemNotFound(message = "Item not found")
            coEvery {
                vaultSdkSource.editCipher(userId = userId, request = any())
            } returns error.asFailure()

            val result = cipherManager.updateCipher(
                cipherId = cipherId,
                cipherView = createMockCipherView(number = 1),
            )

            assertEquals(UpdateCipherResult.Error(error = error), result)
            coVerify(exactly = 0) {
                vaultDiskSource.saveCipher(any(), any())
            }
        }

    @Test
    fun `createCipherInOrganization with no active user should return CreateCipherResult Error`() =
        runTest {
            fakeAuthDiskSource.userState = null

            val result = cipherManager.createCipherInOrganization(
                cipherView = mockk(),
                collectionIds = mockk(),
            )

            assertEquals(
                CreateCipherResult.Error(
                    errorMessage = null,
                    error = NoActiveUserException(),
                ),
                result,
            )
        }

    @Test
    @Suppress("MaxLineLength")
    fun `createCipherInOrganization with encryptCipher failure should return CreateCipherResult Error`() =
        runTest {
            fakeAuthDiskSource.userState = MOCK_USER_STATE
            val userId = "mockId-1"
            val mockCipherView = createMockCipherView(number = 1)
            val error = IllegalStateException()
            coEvery {
                vaultSdkSource.encryptCipher(
                    userId = userId,
                    cipherView = mockCipherView,
                )
            } returns error.asFailure()

            val result = cipherManager.createCipherInOrganization(
                cipherView = mockCipherView,
                collectionIds = mockk(),
            )

            assertEquals(CreateCipherResult.Error(errorMessage = null, error = error), result)
        }

    @Test
    @Suppress("MaxLineLength")
    fun `createCipherInOrganization with ciphersService createCipher failure should return CreateCipherResult Error`() =
        runTest {
            fakeAuthDiskSource.userState = MOCK_USER_STATE
            val userId = "mockId-1"
            val mockCipherView = createMockCipherView(number = 1)
            val error = IllegalStateException()
            coEvery {
                vaultSdkSource.encryptCipher(
                    userId = userId,
                    cipherView = mockCipherView,
                )
            } returns createMockEncryptionContext(
                number = 1,
                cipher = createMockSdkCipher(number = 1, clock = clock),
            ).asSuccess()
            coEvery {
                ciphersService.createCipherInOrganization(
                    body = CreateCipherInOrganizationJsonRequest(
                        cipher = createMockCipherJsonRequest(
                            number = 1,
                            login = createMockLogin(number = 1, uri = null),
                        ),
                        collectionIds = listOf("mockId-1"),
                    ),
                )
            } returns error.asFailure()

            val result = cipherManager.createCipherInOrganization(
                cipherView = mockCipherView,
                collectionIds = listOf("mockId-1"),
            )

            assertEquals(CreateCipherResult.Error(errorMessage = null, error = error), result)
        }

    @Suppress("MaxLineLength")
    @Test
    fun `createCipherInOrganization with ciphersService createCipher Invalid response should return CreateCipherResult failure`() =
        runTest {
            fakeAuthDiskSource.userState = MOCK_USER_STATE
            val userId = "mockId-1"
            val mockCipherView = createMockCipherView(number = 1)
            coEvery {
                vaultSdkSource.encryptCipher(
                    userId = userId,
                    cipherView = mockCipherView,
                )
            } returns createMockEncryptionContext(
                number = 1,
                cipher = createMockSdkCipher(number = 1, clock = clock),
            ).asSuccess()
            coEvery {
                ciphersService.createCipherInOrganization(
                    body = CreateCipherInOrganizationJsonRequest(
                        cipher = createMockCipherJsonRequest(
                            number = 1,
                            login = createMockLogin(number = 1, uri = null),
                        ),
                        collectionIds = listOf("mockId-1"),
                    ),
                )
            } returns CreateCipherResponseJson.Invalid(
                message = "You do not have permission to edit this.",
                validationErrors = null,
            ).asSuccess()

            val result = cipherManager.createCipherInOrganization(
                cipherView = mockCipherView,
                collectionIds = listOf("mockId-1"),
            )

            assertEquals(
                CreateCipherResult.Error(
                    errorMessage = "You do not have permission to edit this.",
                    error = null,
                ),
                result,
            )
        }

    @Test
    @Suppress("MaxLineLength")
    fun `createCipherInOrganization with ciphersService createCipher success should return CreateCipherResult success and increment addCipherActionCount`() =
        runTest {
            fakeAuthDiskSource.userState = MOCK_USER_STATE
            val userId = "mockId-1"
            val mockCipherView = createMockCipherView(number = 1)
            coEvery {
                vaultSdkSource.encryptCipher(
                    userId = userId,
                    cipherView = mockCipherView,
                )
            } returns createMockEncryptionContext(
                number = 1,
                cipher = createMockSdkCipher(number = 1, clock = clock),
            ).asSuccess()
            val mockCipher = createMockCipher(number = 1)
            coEvery {
                ciphersService.createCipherInOrganization(
                    body = CreateCipherInOrganizationJsonRequest(
                        cipher = createMockCipherJsonRequest(
                            number = 1,
                            login = createMockLogin(number = 1, uri = null),
                        ),
                        collectionIds = listOf("mockId-1"),
                    ),
                )
            } returns CreateCipherResponseJson.Success(mockCipher).asSuccess()
            coEvery {
                vaultDiskSource.saveCipher(
                    userId,
                    mockCipher.copy(collectionIds = listOf("mockId-1")),
                )
            } just runs

            val result = cipherManager.createCipherInOrganization(
                cipherView = mockCipherView,
                collectionIds = listOf("mockId-1"),
            )

            assertEquals(
                CreateCipherResult.Success(cipherId = mockCipher.id),
                result,
            )
            coVerify(ordering = Ordering.ORDERED) {
                vaultDiskSource.saveCipher(
                    userId,
                    mockCipher.copy(collectionIds = listOf("mockId-1")),
                )
                reviewPromptManager.registerAddCipherAction()
            }
        }

    @Test
    fun `updateCipher with no active user should return UpdateCipherResult Error`() = runTest {
        fakeAuthDiskSource.userState = null

        val result = cipherManager.updateCipher(
            cipherId = "cipherId",
            cipherView = mockk(),
        )

        assertEquals(
            UpdateCipherResult.Error(errorMessage = null, error = NoActiveUserException()),
            result,
        )
    }

    @Test
    fun `updateCipher with encryptCipher failure should return UpdateCipherResult failure`() =
        runTest {
            fakeAuthDiskSource.userState = MOCK_USER_STATE
            val userId = "mockId-1"
            val cipherId = "cipherId1234"
            val mockCipherView = createMockCipherView(number = 1)
            val error = IllegalStateException()
            coEvery {
                vaultSdkSource.encryptCipher(
                    userId = userId,
                    cipherView = mockCipherView,
                )
            } returns error.asFailure()

            val result = cipherManager.updateCipher(
                cipherId = cipherId,
                cipherView = mockCipherView,
            )

            assertEquals(UpdateCipherResult.Error(errorMessage = null, error = error), result)
        }

    @Test
    @Suppress("MaxLineLength")
    fun `updateCipher with ciphersService updateCipher failure should return UpdateCipherResult Error with a null message`() =
        runTest {
            fakeAuthDiskSource.userState = MOCK_USER_STATE
            val userId = "mockId-1"
            val cipherId = "cipherId1234"
            val mockCipherView = createMockCipherView(number = 1)
            val error = IllegalStateException()
            coEvery {
                vaultSdkSource.encryptCipher(
                    userId = userId,
                    cipherView = mockCipherView,
                )
            } returns createMockEncryptionContext(
                number = 1,
                cipher = createMockSdkCipher(number = 1, clock = clock),
            ).asSuccess()
            coEvery {
                ciphersService.updateCipher(
                    cipherId = cipherId,
                    body = createMockCipherJsonRequest(
                        number = 1,
                        login = createMockLogin(number = 1, uri = null),
                    ),
                )
            } returns error.asFailure()

            val result = cipherManager.updateCipher(
                cipherId = cipherId,
                cipherView = mockCipherView,
            )

            assertEquals(UpdateCipherResult.Error(errorMessage = null, error = error), result)
        }

    @Test
    @Suppress("MaxLineLength")
    fun `updateCipher with ciphersService updateCipher Invalid response should return UpdateCipherResult Error with a non-null message`() =
        runTest {
            fakeAuthDiskSource.userState = MOCK_USER_STATE
            val userId = "mockId-1"
            val cipherId = "cipherId1234"
            val mockCipherView = createMockCipherView(number = 1)
            coEvery {
                vaultSdkSource.encryptCipher(
                    userId = userId,
                    cipherView = mockCipherView,
                )
            } returns createMockEncryptionContext(
                number = 1,
                cipher = createMockSdkCipher(number = 1, clock = clock),
            ).asSuccess()
            coEvery {
                ciphersService.updateCipher(
                    cipherId = cipherId,
                    body = createMockCipherJsonRequest(
                        number = 1,
                        login = createMockLogin(number = 1, uri = null),
                    ),
                )
            } returns UpdateCipherResponseJson
                .Invalid(
                    message = "You do not have permission to edit this.",
                    validationErrors = null,
                )
                .asSuccess()

            val result = cipherManager.updateCipher(
                cipherId = cipherId,
                cipherView = mockCipherView,
            )

            assertEquals(
                UpdateCipherResult.Error(
                    errorMessage = "You do not have permission to edit this.",
                    error = null,
                ),
                result,
            )
        }

    @Test
    @Suppress("MaxLineLength")
    fun `updateCipher with ciphersService updateCipher Success response should return UpdateCipherResult success`() =
        runTest {
            fakeAuthDiskSource.userState = MOCK_USER_STATE
            val userId = "mockId-1"
            val cipherId = "cipherId1234"
            val mockCipherView = createMockCipherView(number = 1)
            coEvery {
                vaultSdkSource.encryptCipher(
                    userId = userId,
                    cipherView = mockCipherView,
                )
            } returns createMockEncryptionContext(
                number = 1,
                cipher = createMockSdkCipher(number = 1, clock = clock),
            ).asSuccess()
            val mockCipher = createMockCipher(number = 1)
            coEvery {
                ciphersService.updateCipher(
                    cipherId = cipherId,
                    body = createMockCipherJsonRequest(
                        number = 1,
                        login = createMockLogin(number = 1, uri = null),
                    ),
                )
            } returns UpdateCipherResponseJson
                .Success(cipher = mockCipher)
                .asSuccess()
            coEvery {
                vaultDiskSource.saveCipher(
                    userId = userId,
                    cipher = mockCipher.copy(collectionIds = mockCipherView.collectionIds),
                )
            } just runs

            val result = cipherManager.updateCipher(
                cipherId = cipherId,
                cipherView = mockCipherView,
            )

            assertEquals(UpdateCipherResult.Success, result)
        }

    @Test
    fun `getCipher with no active user should return Failure`() = runTest {
        fakeAuthDiskSource.userState = null

        val result = cipherManager.getCipher(cipherId = "cipherId")

        assertEquals(GetCipherResult.Failure(NoActiveUserException()), result)
    }

    @Test
    fun `getCipher with decryption error should return Failure`() = runTest {
        mockkStatic(SyncResponseJson.Cipher::toEncryptedSdkCipher)
        fakeAuthDiskSource.userState = MOCK_USER_STATE
        val cipherId = "cipherId"
        val sdkCipher = mockk<Cipher>()
        val cipher = mockk<SyncResponseJson.Cipher> {
            every { toEncryptedSdkCipher() } returns sdkCipher
        }
        val expected = Throwable("Fail")
        coEvery {
            vaultDiskSource.getCipher(userId = "mockId-1", cipherId = cipherId)
        } returns cipher
        coEvery {
            vaultSdkSource.decryptCipher(userId = "mockId-1", cipher = sdkCipher)
        } returns expected.asFailure()

        val result = cipherManager.getCipher(cipherId = "cipherId")

        assertEquals(GetCipherResult.Failure(expected), result)
    }

    @Test
    fun `getCipher with no cipher found should return CipherNotFound`() = runTest {
        fakeAuthDiskSource.userState = MOCK_USER_STATE
        val cipherId = "cipherId"
        coEvery { vaultDiskSource.getCipher(userId = "mockId-1", cipherId = cipherId) } returns null

        val result = cipherManager.getCipher(cipherId = cipherId)

        assertEquals(GetCipherResult.CipherNotFound, result)
        coVerify(exactly = 1) {
            vaultDiskSource.getCipher(userId = "mockId-1", cipherId = cipherId)
        }
    }

    @Test
    fun `getCipher with cipher found should return Success`() = runTest {
        mockkStatic(SyncResponseJson.Cipher::toEncryptedSdkCipher)
        fakeAuthDiskSource.userState = MOCK_USER_STATE
        val cipherId = "cipherId"
        val sdkCipher = mockk<Cipher>()
        val cipher = mockk<SyncResponseJson.Cipher> {
            every { toEncryptedSdkCipher() } returns sdkCipher
        }
        val expected = mockk<CipherView>()
        coEvery {
            vaultDiskSource.getCipher(userId = "mockId-1", cipherId = cipherId)
        } returns cipher
        coEvery {
            vaultSdkSource.decryptCipher(userId = "mockId-1", cipher = sdkCipher)
        } returns expected.asSuccess()

        val result = cipherManager.getCipher(cipherId = cipherId)

        assertEquals(GetCipherResult.Success(expected), result)
        coVerify(exactly = 1) {
            vaultDiskSource.getCipher(userId = "mockId-1", cipherId = cipherId)
            vaultSdkSource.decryptCipher(userId = "mockId-1", cipher = sdkCipher)
        }
    }

    @Test
    fun `archiveCipher with no active user should return ArchiveCipherResult Error`() = runTest {
        fakeAuthDiskSource.userState = null

        val result = cipherManager.archiveCipher(
            cipherId = "cipherId",
            cipherView = mockk(),
        )

        assertEquals(ArchiveCipherResult.Error(error = NoActiveUserException()), result)
    }

    @Suppress("MaxLineLength")
    @Test
    fun `archiveCipher with ciphersService archiveCipher failure should return ArchiveCipherResult Error`() =
        runTest {
            fakeAuthDiskSource.userState = MOCK_USER_STATE
            val cipherId = "mockId-1"
            val error = Throwable("Fail")
            coEvery {
                ciphersService.archiveCipher(cipherId = cipherId)
            } returns error.asFailure()

            val result = cipherManager.archiveCipher(
                cipherId = cipherId,
                cipherView = createMockCipherView(number = 1),
            )

            assertEquals(ArchiveCipherResult.Error(error = error), result)
        }

    @Suppress("MaxLineLength")
    @Test
    fun `archiveCipher with ciphersService archiveCipher invalid should return ArchiveCipherResult Error`() =
        runTest {
            fakeAuthDiskSource.userState = MOCK_USER_STATE
            val cipherId = "mockId-1"
            coEvery {
                ciphersService.archiveCipher(cipherId = cipherId)
            } returns ArchiveCipherResponseJson.Invalid(
                message = "You do not have permission to edit this.",
                validationErrors = null,
            ).asSuccess()

            val result = cipherManager.archiveCipher(
                cipherId = cipherId,
                cipherView = createMockCipherView(number = 1),
            )

            assertTrue(result is ArchiveCipherResult.Error)
        }

    @Suppress("MaxLineLength")
    @Test
    fun `archiveCipher with ciphersService archiveCipher success should return ArchiveCipherResult success`() =
        runTest {
            val userId = "mockId-1"
            val cipherId = "mockId-1"
            val cipher = createMockCipher(number = 1)
            val cipherView = createMockCipherView(number = 1)
            fakeSettingsDiskSource.storeIntroducingArchiveActionCardDismissed(
                userId = userId,
                isDismissed = null,
            )
            fakeAuthDiskSource.userState = MOCK_USER_STATE
            coEvery {
                ciphersService.archiveCipher(cipherId = cipherId)
            } returns ArchiveCipherResponseJson.Success(cipher = cipher).asSuccess()
            coEvery {
                vaultDiskSource.saveCipher(
                    userId = userId,
                    cipher = cipher.copy(
                        collectionIds = cipherView.collectionIds,
                    ),
                )
            } just runs

            val result = cipherManager.archiveCipher(
                cipherId = cipherId,
                cipherView = cipherView,
            )

            fakeSettingsDiskSource.assertIntroducingArchiveActionCardDismissed(
                userId = userId,
                expected = true,
            )
            assertEquals(ArchiveCipherResult.Success, result)
        }

    @Test
    fun `unarchiveCipher with no active user should return UnarchiveCipherResult Error`() =
        runTest {
            fakeAuthDiskSource.userState = null

            val result = cipherManager.unarchiveCipher(
                cipherId = "cipherId",
                cipherView = mockk(),
            )

            assertEquals(UnarchiveCipherResult.Error(error = NoActiveUserException()), result)
        }

    @Suppress("MaxLineLength")
    @Test
    fun `unarchiveCipher with ciphersService unarchiveCipher failure should return UnarchiveCipherResult Error`() =
        runTest {
            fakeAuthDiskSource.userState = MOCK_USER_STATE
            val cipherId = "mockId-1"
            val error = Throwable("Fail")
            coEvery {
                ciphersService.unarchiveCipher(cipherId = cipherId)
            } returns error.asFailure()

            val result = cipherManager.unarchiveCipher(
                cipherId = cipherId,
                cipherView = createMockCipherView(number = 1),
            )

            assertEquals(UnarchiveCipherResult.Error(error = error), result)
        }

    @Suppress("MaxLineLength")
    @Test
    fun `unarchiveCipher with ciphersService unarchiveCipher invalid should return UnarchiveCipherResult Error`() =
        runTest {
            fakeAuthDiskSource.userState = MOCK_USER_STATE
            val cipherId = "mockId-1"
            coEvery {
                ciphersService.unarchiveCipher(cipherId = cipherId)
            } returns UnarchiveCipherResponseJson.Invalid(
                message = "You do not have permission to edit this.",
                validationErrors = null,
            ).asSuccess()

            val result = cipherManager.unarchiveCipher(
                cipherId = cipherId,
                cipherView = createMockCipherView(number = 1),
            )

            assertTrue(result is UnarchiveCipherResult.Error)
        }

    @Suppress("MaxLineLength")
    @Test
    fun `unarchiveCipher with ciphersService unarchiveCipher success should return UnarchiveCipherResult success`() =
        runTest {
            val userId = "mockId-1"
            val cipherId = "mockId-1"
            val cipher = createMockCipher(number = 1)
            val cipherView = createMockCipherView(number = 1)
            fakeAuthDiskSource.userState = MOCK_USER_STATE
            coEvery {
                ciphersService.unarchiveCipher(cipherId = cipherId)
            } returns UnarchiveCipherResponseJson.Success(cipher = cipher).asSuccess()
            coEvery {
                vaultDiskSource.saveCipher(
                    userId = userId,
                    cipher = cipher.copy(
                        collectionIds = cipherView.collectionIds,
                    ),
                )
            } just runs

            val result = cipherManager.unarchiveCipher(
                cipherId = cipherId,
                cipherView = cipherView,
            )

            assertEquals(UnarchiveCipherResult.Success, result)
        }

    @Test
    fun `hardDeleteCipher with no active user should return DeleteCipherResult Error`() = runTest {
        fakeAuthDiskSource.userState = null

        val result = cipherManager.hardDeleteCipher(
            cipherId = "cipherId",
        )

        assertEquals(DeleteCipherResult.Error(error = NoActiveUserException()), result)
    }

    @Suppress("MaxLineLength")
    @Test
    fun `hardDeleteCipher with ciphersService hardDeleteCipher failure should return DeleteCipherResult Error`() =
        runTest {
            fakeAuthDiskSource.userState = MOCK_USER_STATE
            val cipherId = "mockId-1"
            val error = Throwable("Fail")
            coEvery {
                ciphersService.hardDeleteCipher(cipherId = cipherId)
            } returns error.asFailure()

            val result = cipherManager.hardDeleteCipher(cipherId)

            assertEquals(DeleteCipherResult.Error(error = error), result)
        }

    @Suppress("MaxLineLength")
    @Test
    fun `hardDeleteCipher with ciphersService hardDeleteCipher success should return DeleteCipherResult success`() =
        runTest {
            fakeAuthDiskSource.userState = MOCK_USER_STATE
            val userId = "mockId-1"
            val cipherId = "mockId-1"
            coEvery { ciphersService.hardDeleteCipher(cipherId = cipherId) } returns Unit.asSuccess()
            coEvery { vaultDiskSource.deleteCipher(userId, cipherId) } just runs

            val result = cipherManager.hardDeleteCipher(cipherId)

            assertEquals(DeleteCipherResult.Success, result)
        }

    @Test
    fun `softDeleteCipher with no active user should return DeleteCipherResult Error`() = runTest {
        fakeAuthDiskSource.userState = null

        val result = cipherManager.softDeleteCipher(
            cipherId = "cipherId",
            cipherView = mockk(),
        )

        assertEquals(DeleteCipherResult.Error(error = NoActiveUserException()), result)
    }

    @Suppress("MaxLineLength")
    @Test
    fun `softDeleteCipher with ciphersService softDeleteCipher failure should return DeleteCipherResult Error`() =
        runTest {
            fakeAuthDiskSource.userState = MOCK_USER_STATE
            val userId = MOCK_USER_STATE.activeUserId
            val cipherId = "mockId-1"
            val cipherView = createMockCipherView(number = 1)
            val encryptionContext = createMockEncryptionContext(number = 1)
            val error = Throwable("Fail")
            coEvery {
                vaultSdkSource.encryptCipher(userId = userId, cipherView = cipherView)
            } returns encryptionContext.asSuccess()
            coEvery {
                ciphersService.softDeleteCipher(cipherId = cipherId)
            } returns error.asFailure()

            val result = cipherManager.softDeleteCipher(
                cipherId = cipherId,
                cipherView = cipherView,
            )

            assertEquals(DeleteCipherResult.Error(error = error), result)
        }

    @Suppress("MaxLineLength")
    @Test
    fun `softDeleteCipher with ciphersService softDeleteCipher success should return DeleteCipherResult success`() =
        runTest {
            val fixedInstant = Instant.parse("2023-10-27T12:00:00Z")
            val userId = "mockId-1"
            val cipherId = "mockId-1"
            val encryptionContext = createMockEncryptionContext(
                number = 1,
                cipher = createMockSdkCipher(number = 1, clock = clock),
            )
            val cipherView = createMockCipherView(number = 1)
            coEvery {
                vaultSdkSource.encryptCipher(userId = userId, cipherView = cipherView)
            } returns encryptionContext.asSuccess()
            coEvery {
                vaultSdkSource.encryptCipher(
                    userId = userId,
                    cipherView = cipherView.copy(deletedDate = fixedInstant),
                )
            } returns encryptionContext.asSuccess()
            coEvery {
                vaultSdkSource.decryptCipher(
                    userId = userId,
                    cipher = encryptionContext.cipher,
                )
            } returns cipherView.asSuccess()
            fakeAuthDiskSource.userState = MOCK_USER_STATE
            coEvery { ciphersService.softDeleteCipher(cipherId = cipherId) } returns Unit.asSuccess()
            coEvery {
                vaultDiskSource.saveCipher(
                    userId = userId,
                    cipher = encryptionContext.toEncryptedNetworkCipherResponse(),
                )
            } just runs

            val result = cipherManager.softDeleteCipher(
                cipherId = cipherId,
                cipherView = cipherView,
            )

            assertEquals(DeleteCipherResult.Success, result)
        }

    @Suppress("MaxLineLength")
    @Test
    fun `softDeleteCipher with cipher migration success should return DeleteCipherResult success`() =
        runTest {
            val fixedInstant = Instant.parse("2023-10-27T12:00:00Z")
            val userId = "mockId-1"
            val cipherId = "mockId-1"
            val encryptionContext = createMockEncryptionContext(
                number = 1,
                cipher = createMockSdkCipher(number = 1, clock = clock),
            )
            val cipherView = createMockCipherView(number = 1).copy(key = null)
            val networkCipher = createMockCipher(number = 1).copy(key = null)
            coEvery {
                vaultSdkSource.encryptCipher(userId = userId, cipherView = cipherView)
            } returns encryptionContext.asSuccess()
            coEvery {
                ciphersService.updateCipher(
                    cipherId = cipherId,
                    body = encryptionContext.toEncryptedNetworkCipher(),
                )
            } returns UpdateCipherResponseJson.Success(networkCipher).asSuccess()
            coEvery {
                vaultDiskSource.saveCipher(userId = userId, cipher = networkCipher)
            } just runs
            coEvery {
                vaultSdkSource.decryptCipher(
                    userId = userId,
                    cipher = networkCipher.toEncryptedSdkCipher(),
                )
            } returns cipherView.asSuccess()
            coEvery {
                vaultSdkSource.encryptCipher(
                    userId = userId,
                    cipherView = cipherView.copy(deletedDate = fixedInstant),
                )
            } returns encryptionContext.asSuccess()
            coEvery {
                vaultSdkSource.decryptCipher(userId = userId, cipher = encryptionContext.cipher)
            } returns cipherView.asSuccess()
            fakeAuthDiskSource.userState = MOCK_USER_STATE
            coEvery { ciphersService.softDeleteCipher(cipherId = cipherId) } returns Unit.asSuccess()
            coEvery {
                vaultDiskSource.saveCipher(
                    userId = userId,
                    cipher = encryptionContext.toEncryptedNetworkCipherResponse(),
                )
            } just runs

            val result = cipherManager.softDeleteCipher(
                cipherId = cipherId,
                cipherView = cipherView,
            )

            assertEquals(DeleteCipherResult.Success, result)
            coVerify(exactly = 1) {
                ciphersService.updateCipher(
                    cipherId = cipherId,
                    body = encryptionContext.toEncryptedNetworkCipher(),
                )
                vaultDiskSource.saveCipher(userId = userId, cipher = networkCipher)
            }
        }

    @Test
    fun `deleteCipherAttachment with no active user should return DeleteAttachmentResult Error`() =
        runTest {
            fakeAuthDiskSource.userState = null

            val result = cipherManager.deleteCipherAttachment(
                cipherId = "cipherId",
                attachmentId = "attachmentId",
                cipherView = mockk(),
            )

            assertEquals(
                DeleteAttachmentResult.Error(error = NoActiveUserException()),
                result,
            )
        }

    @Test
    @Suppress("MaxLineLength")
    fun `deleteCipherAttachment with SdkCipherOperations enabled should delete through the SDK without writing to disk`() =
        runTest {
            every { featureFlagManager.getFeatureFlag(FlagKey.SdkCipherOperations) } returns true
            fakeAuthDiskSource.userState = MOCK_USER_STATE
            coEvery {
                vaultSdkSource.deleteAttachment(
                    userId = "mockId-1",
                    cipherId = "mockId-1",
                    attachmentId = "mockId-1",
                )
            } returns createMockSdkCipher(number = 1, clock = clock).asSuccess()

            val result = cipherManager.deleteCipherAttachment(
                cipherId = "mockId-1",
                attachmentId = "mockId-1",
                cipherView = createMockCipherView(number = 1),
            )

            assertEquals(DeleteAttachmentResult.Success, result)
            coVerify(exactly = 0) {
                ciphersService.deleteCipherAttachment(any(), any())
                vaultSdkSource.encryptCipher(any(), any())
                vaultDiskSource.saveCipher(any(), any())
            }
        }

    @Test
    @Suppress("MaxLineLength")
    fun `deleteCipherAttachment with SdkCipherOperations enabled and an SDK failure should return Error`() =
        runTest {
            every { featureFlagManager.getFeatureFlag(FlagKey.SdkCipherOperations) } returns true
            fakeAuthDiskSource.userState = MOCK_USER_STATE
            val error = IllegalStateException("SDK failure")
            coEvery {
                vaultSdkSource.deleteAttachment(any(), any(), any())
            } returns error.asFailure()

            val result = cipherManager.deleteCipherAttachment(
                cipherId = "mockId-1",
                attachmentId = "mockId-1",
                cipherView = createMockCipherView(number = 1),
            )

            assertEquals(DeleteAttachmentResult.Error(error = error), result)
        }

    @Suppress("MaxLineLength")
    @Test
    fun `deleteCipherAttachment with ciphersService deleteCipherAttachment failure should return DeleteAttachmentResult Error`() =
        runTest {
            fakeAuthDiskSource.userState = MOCK_USER_STATE
            val cipherId = "mockId-1"
            val attachmentId = "mockId-1"
            val error = Throwable("Fail")
            coEvery {
                ciphersService.deleteCipherAttachment(
                    cipherId = cipherId,
                    attachmentId = attachmentId,
                )
            } returns error.asFailure()

            val result = cipherManager.deleteCipherAttachment(
                cipherId = cipherId,
                attachmentId = attachmentId,
                cipherView = createMockCipherView(number = 1),
            )

            assertEquals(DeleteAttachmentResult.Error(error = error), result)
        }

    @Suppress("MaxLineLength")
    @Test
    fun `deleteCipherAttachment with ciphersService deleteCipherAttachment success should return DeleteAttachmentResult success`() =
        runTest {
            mockkStatic(Cipher::toEncryptedNetworkCipherResponse)
            every {
                createMockEncryptionContext(
                    number = 1,
                    cipher = createMockSdkCipher(number = 1, clock = clock),
                )
                    .toEncryptedNetworkCipherResponse()
            } returns createMockCipher(number = 1)
            val userId = "mockId-1"
            val cipherId = "mockId-1"
            val attachmentId = "mockId-1"
            coEvery {
                vaultSdkSource.encryptCipher(
                    userId = userId,
                    cipherView = createMockCipherView(number = 1).copy(attachments = emptyList()),
                )
            } returns createMockEncryptionContext(
                number = 1,
                cipher = createMockSdkCipher(number = 1, clock = clock),
            ).asSuccess()
            fakeAuthDiskSource.userState = MOCK_USER_STATE
            coEvery {
                ciphersService.deleteCipherAttachment(
                    cipherId = cipherId,
                    attachmentId = attachmentId,
                )
            } returns Unit.asSuccess()
            coEvery {
                vaultDiskSource.saveCipher(
                    userId = userId,
                    cipher = createMockCipher(number = 1),
                )
            } just runs
            val cipherView = createMockCipherView(number = 1)

            val result = cipherManager.deleteCipherAttachment(
                cipherId = cipherId,
                attachmentId = attachmentId,
                cipherView = cipherView,
            )

            assertEquals(DeleteAttachmentResult.Success, result)
            unmockkStatic(Cipher::toEncryptedNetworkCipherResponse)
        }

    @Test
    fun `restoreCipher with no active user should return RestoreCipherResult Error`() = runTest {
        fakeAuthDiskSource.userState = null

        val result = cipherManager.restoreCipher(
            cipherId = "cipherId",
            cipherView = createMockCipherView(number = 1),
        )

        assertEquals(RestoreCipherResult.Error(error = NoActiveUserException()), result)
    }

    @Suppress("MaxLineLength")
    @Test
    fun `restoreCipher with ciphersService restoreCipher failure should return RestoreCipherResult Error`() =
        runTest {
            fakeAuthDiskSource.userState = MOCK_USER_STATE
            val cipherId = "mockId-1"
            val cipherView = createMockCipherView(number = 1)
            val error = Throwable("Fail")
            coEvery {
                ciphersService.restoreCipher(cipherId = cipherId)
            } returns error.asFailure()

            val result = cipherManager.restoreCipher(
                cipherId = cipherId,
                cipherView = cipherView,
            )

            assertEquals(RestoreCipherResult.Error(error = error), result)
        }

    @Suppress("MaxLineLength")
    @Test
    fun `restoreCipher with ciphersService restoreCipher success should return RestoreCipherResult success`() =
        runTest {
            val userId = "mockId-1"
            val cipherId = "mockId-1"
            val cipher = createMockCipher(number = 1)
            val cipherView = createMockCipherView(number = 1)
            fakeAuthDiskSource.userState = MOCK_USER_STATE
            coEvery { ciphersService.restoreCipher(cipherId = cipherId) } returns cipher.asSuccess()
            coEvery {
                vaultDiskSource.saveCipher(
                    userId = userId,
                    cipher = cipher.copy(collectionIds = cipherView.collectionIds),
                )
            } just runs

            val result = cipherManager.restoreCipher(
                cipherId = cipherId,
                cipherView = cipherView,
            )

            assertEquals(RestoreCipherResult.Success, result)
        }

    @Test
    fun `shareCipher with no active user should return ShareCipherResult Error`() = runTest {
        fakeAuthDiskSource.userState = null

        val result = cipherManager.shareCipher(
            cipherId = "cipherId",
            organizationId = "organizationId",
            cipherView = mockk(),
            collectionIds = emptyList(),
        )

        assertEquals(ShareCipherResult.Error(error = NoActiveUserException()), result)
    }

    @Test
    @Suppress("MaxLineLength")
    fun `shareCipher with cipherService shareCipher success should return ShareCipherResultSuccess`() =
        runTest {
            fakeAuthDiskSource.userState = MOCK_USER_STATE
            val userId = "mockId-1"
            val organizationId = "organizationId"
            val mockCipherView = createMockCipherView(number = 1)
            coEvery {
                vaultSdkSource.moveToOrganization(
                    userId = userId,
                    organizationId = organizationId,
                    cipherView = createMockCipherView(number = 1),
                )
            } returns mockCipherView.asSuccess()
            coEvery {
                vaultSdkSource.encryptCipher(userId = userId, cipherView = mockCipherView)
            } returns createMockEncryptionContext(
                number = 1,
                cipher = createMockSdkCipher(number = 1, clock = clock),
            ).asSuccess()
            coEvery {
                ciphersService.shareCipher(
                    cipherId = "mockId-1",
                    body = ShareCipherJsonRequest(
                        cipher = createMockCipherJsonRequest(
                            number = 1,
                            login = createMockLogin(number = 1, uri = null),
                        ),
                        collectionIds = listOf("mockId-1"),
                    ),
                )
            } returns createMockCipher(number = 1).asSuccess()
            coEvery {
                vaultDiskSource.saveCipher(
                    userId = userId,
                    cipher = createMockCipher(number = 1).copy(collectionIds = listOf("mockId-1")),
                )
            } just runs

            val result = cipherManager.shareCipher(
                cipherId = "mockId-1",
                organizationId = organizationId,
                cipherView = createMockCipherView(number = 1),
                collectionIds = listOf("mockId-1"),
            )

            assertEquals(ShareCipherResult.Success, result)
        }

    @Test
    fun `shareCipher with attachment migration success should return ShareCipherResultSuccess`() =
        runTest {
            fakeAuthDiskSource.userState = MOCK_USER_STATE
            val userId = "mockId-1"
            val organizationId = "mockOrganizationId"
            val mockAttachmentView = createMockAttachmentView(number = 1, key = null)
            val initialCipherView = createMockCipherView(number = 1).copy(
                attachments = listOf(mockAttachmentView),
            )
            val mockAttachment = createMockSdkAttachment(number = 1, key = null)
            val mockCipher = createMockSdkCipher(number = 1).copy(
                attachments = listOf(mockAttachment),
            )
            val mockEncryptionContext = createMockEncryptionContext(
                number = 1,
                cipher = mockCipher,
            )
            val attachment = createMockAttachment(number = 1)
            val encryptedFile = File("path/to/encrypted/file")
            val decryptedFile = File("path/to/encrypted/file_decrypted")
            val mockCipherView = createMockCipherView(number = 1)
            val mockAttachmentJsonResponse = createMockAttachmentResponse(number = 1)
            val mockNetworkCipher = createMockCipher(number = 1)

            // Handle mocks for migration
            coEvery {
                vaultSdkSource.encryptCipher(userId = userId, cipherView = initialCipherView)
            } returns mockEncryptionContext.asSuccess()
            coEvery {
                vaultSdkSource.decryptCipher(userId = userId, cipher = mockCipher)
            } returns initialCipherView.asSuccess()
            coEvery {
                ciphersService.getCipherAttachment(cipherId = "mockId-1", attachmentId = "mockId-1")
            } returns attachment.asSuccess()
            val mockInputStream = mockk<InputStream>()
            val mockResponseBody = mockk<ResponseBody> {
                every { byteStream() } returns mockInputStream
            }
            coEvery {
                downloadService.getDataStream(url = "mockUrl-1")
            } returns mockResponseBody.asSuccess()
            coEvery {
                fileManager.streamFileToCache(stream = mockInputStream)
            } returns encryptedFile.asSuccess()
            coEvery {
                vaultSdkSource.decryptFile(
                    userId = userId,
                    cipher = mockCipher,
                    attachmentView = mockAttachmentView,
                    encryptedFilePath = encryptedFile.path,
                    decryptedFilePath = decryptedFile.path,
                )
            } returns Unit.asSuccess()
            val cacheFile = File("path/to/cache/file")
            coEvery {
                fileManager.writeUriToCache(fileUri = decryptedFile.toUri())
            } returns cacheFile.asSuccess()
            coEvery {
                vaultSdkSource.encryptAttachment(
                    userId = userId,
                    cipher = mockCipher,
                    attachmentView = AttachmentView(
                        id = null,
                        url = null,
                        size = "1",
                        sizeName = null,
                        fileName = "mockFileName-1",
                        key = null,
                    ),
                    decryptedFilePath = cacheFile.absolutePath,
                    encryptedFilePath = "${cacheFile.absolutePath}.enc",
                )
            } returns mockAttachment.asSuccess()
            coEvery {
                ciphersService.createAttachment(
                    cipherId = "mockId-1",
                    body = mockAttachment.toNetworkAttachmentRequest(),
                )
            } returns mockAttachmentJsonResponse.asSuccess()
            coEvery {
                ciphersService.uploadAttachment(
                    attachment = createMockAttachmentResponse(number = 1),
                    encryptedFile = File("${cacheFile.absolutePath}.enc"),
                )
            } returns mockNetworkCipher.asSuccess()
            coEvery {
                vaultDiskSource.saveCipher(
                    userId = userId,
                    cipher = mockNetworkCipher.copy(collectionIds = listOf("mockId-1")),
                )
            } just runs
            coEvery {
                vaultSdkSource.decryptCipher(
                    userId = userId,
                    cipher = mockNetworkCipher
                        .copy(collectionIds = listOf("mockId-1"))
                        .toEncryptedSdkCipher(),
                )
            } returns mockCipherView.asSuccess()
            coEvery {
                ciphersService.deleteCipherAttachment(
                    cipherId = "mockId-1",
                    attachmentId = "mockId-1",
                )
            } returns Unit.asSuccess()
            coEvery {
                vaultSdkSource.encryptCipher(
                    userId = userId,
                    cipherView = mockCipherView.copy(attachments = emptyList()),
                )
            } returns mockEncryptionContext.asSuccess()
            coEvery {
                vaultDiskSource.saveCipher(
                    userId = userId,
                    cipher = mockCipher.toEncryptedNetworkCipherResponse("mockEncryptedFor-1"),
                )
            } just runs
            // Done with mocks for migration

            coEvery {
                vaultSdkSource.moveToOrganization(
                    userId = userId,
                    organizationId = organizationId,
                    cipherView = initialCipherView,
                )
            } returns mockCipherView.asSuccess()
            coEvery {
                vaultSdkSource.encryptCipher(userId = userId, cipherView = mockCipherView)
            } returns createMockEncryptionContext(
                number = 1,
                cipher = createMockSdkCipher(number = 1, clock = clock),
            ).asSuccess()
            coEvery {
                ciphersService.shareCipher(
                    cipherId = "mockId-1",
                    body = ShareCipherJsonRequest(
                        cipher = createMockCipherJsonRequest(
                            number = 1,
                            login = createMockLogin(number = 1, uri = null),
                        ),
                        collectionIds = listOf("mockId-1"),
                    ),
                )
            } returns createMockCipher(number = 1).asSuccess()
            coEvery {
                vaultDiskSource.saveCipher(
                    userId = userId,
                    cipher = createMockCipher(number = 1).copy(collectionIds = listOf("mockId-1")),
                )
            } just runs

            val result = cipherManager.shareCipher(
                cipherId = "mockId-1",
                organizationId = organizationId,
                cipherView = initialCipherView,
                collectionIds = listOf("mockId-1"),
            )

            assertEquals(ShareCipherResult.Success, result)
        }

    @Test
    @Suppress("MaxLineLength")
    fun `shareCipher with cipherService shareCipher failure should return ShareCipherResultError`() =
        runTest {
            fakeAuthDiskSource.userState = MOCK_USER_STATE
            val userId = "mockId-1"
            val organizationId = "organizationId"
            val mockCipherView = createMockCipherView(number = 1)
            coEvery {
                vaultSdkSource.moveToOrganization(
                    userId = userId,
                    organizationId = organizationId,
                    cipherView = createMockCipherView(number = 1),
                )
            } returns mockCipherView.asSuccess()
            coEvery {
                vaultSdkSource.encryptCipher(userId = userId, cipherView = mockCipherView)
            } returns createMockEncryptionContext(
                number = 1,
                cipher = createMockSdkCipher(number = 1, clock = clock),
            ).asSuccess()
            val error = Throwable("Fail")
            coEvery {
                ciphersService.shareCipher(
                    cipherId = "mockId-1",
                    body = ShareCipherJsonRequest(
                        cipher = createMockCipherJsonRequest(
                            number = 1,
                            login = createMockLogin(number = 1, uri = null),
                        ),
                        collectionIds = listOf("mockId-1"),
                    ),
                )
            } returns error.asFailure()
            coEvery { vaultDiskSource.saveCipher(userId, createMockCipher(number = 1)) } just runs

            val result = cipherManager.shareCipher(
                cipherId = "mockId-1",
                organizationId = organizationId,
                cipherView = createMockCipherView(number = 1),
                collectionIds = listOf("mockId-1"),
            )

            assertEquals(ShareCipherResult.Error(error = error), result)
        }

    @Test
    @Suppress("MaxLineLength")
    fun `shareCipher with cipherService encryptCipher failure should return ShareCipherResultError`() =
        runTest {
            fakeAuthDiskSource.userState = MOCK_USER_STATE
            val userId = "mockId-1"
            val organizationId = "organizationId"
            val error = Throwable("Fail")
            coEvery {
                vaultSdkSource.moveToOrganization(
                    userId = userId,
                    organizationId = organizationId,
                    cipherView = createMockCipherView(number = 1),
                )
            } returns error.asFailure()
            coEvery {
                ciphersService.shareCipher(
                    cipherId = "mockId-1",
                    body = ShareCipherJsonRequest(
                        cipher = createMockCipherJsonRequest(number = 1),
                        collectionIds = listOf("mockId-1"),
                    ),
                )
            } returns createMockCipher(number = 1).asSuccess()
            coEvery { vaultDiskSource.saveCipher(userId, createMockCipher(number = 1)) } just runs

            val result = cipherManager.shareCipher(
                cipherId = "mockId-1",
                organizationId = organizationId,
                cipherView = createMockCipherView(number = 1),
                collectionIds = listOf("mockId-1"),
            )

            assertEquals(ShareCipherResult.Error(error = error), result)
        }

    @Test
    fun `updateCipherCollections with no active user should return ShareCipherResult Error`() =
        runTest {
            fakeAuthDiskSource.userState = null

            val result = cipherManager.updateCipherCollections(
                cipherId = "cipherId",
                collectionIds = emptyList(),
            )

            assertEquals(ShareCipherResult.Error(error = NoActiveUserException()), result)
        }

    @Test
    @Suppress("MaxLineLength")
    fun `updateCipherCollections with cipherService updateCipherCollections failure should return Error`() =
        runTest {
            fakeAuthDiskSource.userState = MOCK_USER_STATE
            val userId = "mockId-1"
            val cipherId = "mockCipherId-1"
            val error = Throwable("Fail")
            coEvery {
                ciphersService.updateCipherCollections(
                    cipherId = cipherId,
                    body = UpdateCipherCollectionsJsonRequest(
                        collectionIds = listOf("mockId-1"),
                    ),
                )
            } returns error.asFailure()

            val result = cipherManager.updateCipherCollections(
                cipherId = cipherId,
                collectionIds = listOf("mockId-1"),
            )

            assertEquals(ShareCipherResult.Error(error), result)
            coVerify(exactly = 0) {
                vaultDiskSource.deleteCipher(userId = userId, cipherId = any())
                vaultDiskSource.saveCipher(userId = userId, cipher = any())
            }
        }

    @Test
    @Suppress("MaxLineLength")
    fun `updateCipherCollections with cipherService updateCipherCollections success and null cipher should delete the cipher and return Success`() =
        runTest {
            fakeAuthDiskSource.userState = MOCK_USER_STATE
            val userId = "mockId-1"
            val cipherId = "mockCipherId-1"
            val response = UpdateCipherCollectionsResponseJson(cipher = null)
            coEvery {
                ciphersService.updateCipherCollections(
                    cipherId = cipherId,
                    body = UpdateCipherCollectionsJsonRequest(
                        collectionIds = listOf("mockId-1"),
                    ),
                )
            } returns response.asSuccess()
            coEvery { vaultDiskSource.deleteCipher(userId = userId, cipherId = cipherId) } just runs

            val result = cipherManager.updateCipherCollections(
                cipherId = cipherId,
                collectionIds = listOf("mockId-1"),
            )

            assertEquals(ShareCipherResult.Success, result)
            coVerify(exactly = 0) {
                vaultDiskSource.saveCipher(userId = userId, cipher = any())
            }
            coVerify(exactly = 1) {
                vaultDiskSource.deleteCipher(userId = userId, cipherId = cipherId)
            }
        }

    @Test
    @Suppress("MaxLineLength")
    fun `updateCipherCollections with cipherService updateCipherCollections success and valid cipher should save the cipher and return Success`() =
        runTest {
            fakeAuthDiskSource.userState = MOCK_USER_STATE
            val userId = "mockId-1"
            val cipherId = "mockCipherId-1"
            val cipher = mockk<SyncResponseJson.Cipher>()
            val response = UpdateCipherCollectionsResponseJson(cipher = cipher)
            coEvery {
                ciphersService.updateCipherCollections(
                    cipherId = cipherId,
                    body = UpdateCipherCollectionsJsonRequest(
                        collectionIds = listOf("mockId-1"),
                    ),
                )
            } returns response.asSuccess()
            coEvery { vaultDiskSource.saveCipher(userId = userId, cipher = cipher) } just runs

            val result = cipherManager.updateCipherCollections(
                cipherId = cipherId,
                collectionIds = listOf("mockId-1"),
            )

            assertEquals(ShareCipherResult.Success, result)
            coVerify(exactly = 0) {
                vaultDiskSource.deleteCipher(userId = userId, cipherId = any())
            }
            coVerify(exactly = 1) {
                vaultDiskSource.saveCipher(userId = userId, cipher = cipher)
            }
        }

    @Test
    fun `createAttachment with no active user should return CreateAttachmentResult Error`() =
        runTest {
            fakeAuthDiskSource.userState = null

            val result = cipherManager.createAttachment(
                cipherId = "cipherId",
                cipherView = mockk(),
                fileSizeBytes = "mockFileSize",
                fileName = "mockFileName",
                fileUri = mockk(),
            )

            assertEquals(
                CreateAttachmentResult.Error(
                    error = NoActiveUserException(),
                    message = "No current active user!",
                ),
                result,
            )
        }

    @Suppress("MaxLineLength")
    @Test
    fun `createAttachment with encryptCipher failure should return CreateAttachmentResult Error`() =
        runTest {
            fakeAuthDiskSource.userState = MOCK_USER_STATE
            val userId = "mockId-1"
            val cipherId = "cipherId-1"
            val mockUri = setupMockUri(url = "www.test.com")
            val mockCipherView = createMockCipherView(number = 1)
            val mockFileName = "mockFileName-1"
            val mockFileSize = "1"
            val error = Throwable("Fail")
            coEvery {
                vaultSdkSource.encryptCipher(userId = userId, cipherView = mockCipherView)
            } returns error.asFailure()

            val result = cipherManager.createAttachment(
                cipherId = cipherId,
                cipherView = mockCipherView,
                fileSizeBytes = mockFileSize,
                fileName = mockFileName,
                fileUri = mockUri,
            )

            assertEquals(CreateAttachmentResult.Error(error = error), result)
        }

    @Suppress("MaxLineLength")
    @Test
    fun `createAttachment with encryptAttachment failure should return CreateAttachmentResult Error`() =
        runTest {
            fakeAuthDiskSource.userState = MOCK_USER_STATE
            val userId = "mockId-1"
            val cipherId = "cipherId-1"
            val mockUri = setupMockUri(url = "www.test.com")
            val mockCipherView = createMockCipherView(number = 1)
            val mockCipher = createMockSdkCipher(number = 1, clock = clock)
            val mockEncryptionContext = createMockEncryptionContext(number = 1, cipher = mockCipher)
            val mockFile = File.createTempFile("mockFile", "temp")
            val mockFileName = "mockFileName-1"
            val mockFileSize = "1"
            val mockAttachmentView = createMockAttachmentView(number = 1).copy(
                sizeName = null,
                id = null,
                url = null,
                key = null,
            )
            val error = Throwable("Fail")
            coEvery {
                vaultSdkSource.encryptCipher(userId = userId, cipherView = mockCipherView)
            } returns mockEncryptionContext.asSuccess()
            coEvery {
                fileManager.writeUriToCache(fileUri = mockUri)
            } returns mockFile.asSuccess()
            coEvery {
                vaultSdkSource.encryptAttachment(
                    userId = userId,
                    cipher = mockCipher,
                    attachmentView = mockAttachmentView,
                    decryptedFilePath = mockFile.absolutePath,
                    encryptedFilePath = "${mockFile.absolutePath}.enc",
                )
            } returns error.asFailure()

            val result = cipherManager.createAttachment(
                cipherId = cipherId,
                cipherView = mockCipherView,
                fileSizeBytes = mockFileSize,
                fileName = mockFileName,
                fileUri = mockUri,
            )

            assertEquals(CreateAttachmentResult.Error(error = error), result)
        }

    @Suppress("MaxLineLength")
    @Test
    fun `createAttachment with uriToByteArray failure should return CreateAttachmentResult Error`() =
        runTest {
            fakeAuthDiskSource.userState = MOCK_USER_STATE
            val userId = "mockId-1"
            val cipherId = "cipherId-1"
            val mockUri = setupMockUri(url = "www.test.com")
            val mockCipherView = createMockCipherView(number = 1)
            val mockCipher = createMockSdkCipher(number = 1, clock = clock)
            val mockEncryptionContext = createMockEncryptionContext(number = 1, cipher = mockCipher)
            val mockFileName = "mockFileName-1"
            val mockFileSize = "1"
            val error = Throwable("Fail")
            coEvery {
                vaultSdkSource.encryptCipher(userId = userId, cipherView = mockCipherView)
            } returns mockEncryptionContext.asSuccess()
            coEvery {
                fileManager.writeUriToCache(fileUri = mockUri)
            } returns error.asFailure()

            val result = cipherManager.createAttachment(
                cipherId = cipherId,
                cipherView = mockCipherView,
                fileSizeBytes = mockFileSize,
                fileName = mockFileName,
                fileUri = mockUri,
            )

            assertEquals(CreateAttachmentResult.Error(error = error), result)
        }

    @Suppress("MaxLineLength")
    @Test
    fun `createAttachment with createAttachment failure should return CreateAttachmentResult Error`() =
        runTest {
            fakeAuthDiskSource.userState = MOCK_USER_STATE
            val userId = "mockId-1"
            val cipherId = "cipherId-1"
            val mockUri = setupMockUri(url = "www.test.com")
            val mockCipherView = createMockCipherView(number = 1)
            val mockCipher = createMockSdkCipher(number = 1, clock = clock)
            val mockEncryptionContext = createMockEncryptionContext(number = 1, cipher = mockCipher)
            val mockFileName = "mockFileName-1"
            val mockFileSize = "1"
            val mockAttachmentView = createMockAttachmentView(number = 1).copy(
                sizeName = null,
                id = null,
                url = null,
                key = null,
            )
            val mockFile = File.createTempFile("mockFile", "temp")
            val mockAttachment = createMockSdkAttachment(number = 1)
            val error = Throwable("Fail")
            coEvery {
                vaultSdkSource.encryptCipher(userId = userId, cipherView = mockCipherView)
            } returns mockEncryptionContext.asSuccess()
            coEvery {
                fileManager.writeUriToCache(fileUri = mockUri)
            } returns mockFile.asSuccess()
            coEvery {
                vaultSdkSource.encryptAttachment(
                    userId = userId,
                    cipher = mockCipher,
                    attachmentView = mockAttachmentView,
                    decryptedFilePath = mockFile.absolutePath,
                    encryptedFilePath = "${mockFile.absolutePath}.enc",
                )
            } returns mockAttachment.asSuccess()
            coEvery {
                ciphersService.createAttachment(
                    cipherId = cipherId,
                    body = AttachmentJsonRequest(
                        fileName = mockFileName,
                        key = "mockKey-1",
                        fileSize = mockFileSize,
                    ),
                )
            } returns error.asFailure()

            val result = cipherManager.createAttachment(
                cipherId = cipherId,
                cipherView = mockCipherView,
                fileSizeBytes = mockFileSize,
                fileName = mockFileName,
                fileUri = mockUri,
            )

            assertEquals(CreateAttachmentResult.Error(error = error), result)
        }

    @Suppress("MaxLineLength")
    @Test
    fun `createAttachment with uploadAttachment failure should return CreateAttachmentResult Error`() =
        runTest {
            fakeAuthDiskSource.userState = MOCK_USER_STATE
            val userId = "mockId-1"
            val cipherId = "cipherId-1"
            val mockUri = setupMockUri(url = "www.test.com")
            val mockCipherView = createMockCipherView(number = 1)
            val mockCipher = createMockSdkCipher(number = 1, clock = clock)
            val mockEncryptionContext = createMockEncryptionContext(number = 1, cipher = mockCipher)
            val mockFileName = "mockFileName-1"
            val mockFileSize = "1"
            val mockAttachmentView = createMockAttachmentView(number = 1).copy(
                sizeName = null,
                id = null,
                url = null,
                key = null,
            )
            val mockFile = File.createTempFile("mockFile", "temp")
            val mockAttachment = createMockSdkAttachment(number = 1)
            val mockAttachmentJsonResponse = createMockAttachmentResponse(number = 1)
            val error = Throwable("Fail")
            coEvery {
                vaultSdkSource.encryptCipher(userId = userId, cipherView = mockCipherView)
            } returns mockEncryptionContext.asSuccess()
            coEvery {
                fileManager.writeUriToCache(fileUri = mockUri)
            } returns mockFile.asSuccess()
            coEvery {
                vaultSdkSource.encryptAttachment(
                    userId = userId,
                    cipher = mockCipher,
                    attachmentView = mockAttachmentView,
                    decryptedFilePath = mockFile.absolutePath,
                    encryptedFilePath = "${mockFile.absolutePath}.enc",
                )
            } returns mockAttachment.asSuccess()
            coEvery {
                ciphersService.createAttachment(
                    cipherId = cipherId,
                    body = AttachmentJsonRequest(
                        fileName = mockFileName,
                        key = "mockKey-1",
                        fileSize = mockFileSize,
                    ),
                )
            } returns mockAttachmentJsonResponse.asSuccess()
            coEvery {
                ciphersService.uploadAttachment(
                    attachment = createMockAttachmentResponse(number = 1),
                    encryptedFile = File("${mockFile.absoluteFile}.enc"),
                )
            } returns error.asFailure()

            val result = cipherManager.createAttachment(
                cipherId = cipherId,
                cipherView = mockCipherView,
                fileSizeBytes = mockFileSize,
                fileName = mockFileName,
                fileUri = mockUri,
            )

            assertEquals(CreateAttachmentResult.Error(error = error), result)
        }

    @Suppress("MaxLineLength")
    @Test
    fun `createAttachment with decryptCipher failure should return CreateAttachmentResult Error`() =
        runTest {
            fakeAuthDiskSource.userState = MOCK_USER_STATE
            val userId = "mockId-1"
            val cipherId = "cipherId-1"
            val mockUri = setupMockUri(url = "www.test.com")
            val mockCipherView = createMockCipherView(number = 1)
            val mockCipher = createMockSdkCipher(number = 1, clock = clock)
            val mockEncryptionContext = createMockEncryptionContext(number = 1, cipher = mockCipher)
            val mockFileName = "mockFileName-1"
            val mockFileSize = "1"
            val mockAttachmentView = createMockAttachmentView(number = 1).copy(
                sizeName = null,
                id = null,
                url = null,
                key = null,
            )
            val mockFile = File.createTempFile("mockFile", "temp")
            val mockAttachment = createMockSdkAttachment(number = 1)
            val mockAttachmentJsonResponse = createMockAttachmentResponse(number = 1)
            val mockCipherResponse = createMockCipher(number = 1).copy(collectionIds = null)
            val mockUpdatedCipherResponse = createMockCipher(number = 1).copy(
                collectionIds = listOf("mockId-1"),
            )
            val error = Throwable("Fail")
            coEvery {
                vaultSdkSource.encryptCipher(userId = userId, cipherView = mockCipherView)
            } returns mockEncryptionContext.asSuccess()
            coEvery {
                fileManager.writeUriToCache(fileUri = mockUri)
            } returns mockFile.asSuccess()
            coEvery {
                vaultSdkSource.encryptAttachment(
                    userId = userId,
                    cipher = mockCipher,
                    attachmentView = mockAttachmentView,
                    decryptedFilePath = mockFile.absolutePath,
                    encryptedFilePath = "${mockFile.absolutePath}.enc",
                )
            } returns mockAttachment.asSuccess()
            coEvery {
                ciphersService.createAttachment(
                    cipherId = cipherId,
                    body = AttachmentJsonRequest(
                        fileName = mockFileName,
                        key = "mockKey-1",
                        fileSize = mockFileSize,
                    ),
                )
            } returns mockAttachmentJsonResponse.asSuccess()
            coEvery {
                ciphersService.uploadAttachment(
                    attachment = createMockAttachmentResponse(number = 1),
                    encryptedFile = File("${mockFile.absoluteFile}.enc"),
                )
            } returns mockCipherResponse.asSuccess()
            coEvery {
                vaultDiskSource.saveCipher(userId = userId, cipher = mockUpdatedCipherResponse)
            } just runs
            coEvery {
                vaultSdkSource.decryptCipher(
                    userId = userId,
                    cipher = mockUpdatedCipherResponse.toEncryptedSdkCipher(),
                )
            } returns error.asFailure()

            val result = cipherManager.createAttachment(
                cipherId = cipherId,
                cipherView = mockCipherView,
                fileSizeBytes = mockFileSize,
                fileName = mockFileName,
                fileUri = mockUri,
            )

            assertEquals(CreateAttachmentResult.Error(error = error), result)
        }

    @Test
    @Suppress("MaxLineLength")
    fun `createAttachment with SdkCipherOperations enabled should register through the SDK and upload the file without writing to disk`() =
        runTest {
            every { featureFlagManager.getFeatureFlag(FlagKey.SdkCipherOperations) } returns true
            fakeAuthDiskSource.userState = MOCK_USER_STATE
            val userId = "mockId-1"
            val cipherId = "cipherId-1"
            val mockUri = setupMockUri(url = "www.test.com")
            val mockCipherView = createMockCipherView(number = 1)
            val mockCipher = createMockSdkCipher(number = 1, clock = clock)
            val mockFile = File.createTempFile("mockFile", "temp")
            val encryptedFile = File("${mockFile.absolutePath}.enc")
            val createdAttachment = CreatedAttachment(
                attachmentId = "mockId-1",
                uploadUrl = "mockUrl-1",
                fileUploadType = AttachmentFileUploadType.DIRECT,
                cipher = mockCipher,
            )
            coEvery {
                vaultSdkSource.encryptCipher(userId = userId, cipherView = mockCipherView)
            } returns createMockEncryptionContext(number = 1, cipher = mockCipher).asSuccess()
            coEvery { fileManager.writeUriToCache(fileUri = mockUri) } returns mockFile.asSuccess()
            coEvery {
                vaultSdkSource.encryptAttachment(
                    userId = userId,
                    cipher = mockCipher,
                    attachmentView = AttachmentView(
                        id = null,
                        url = null,
                        size = "1",
                        sizeName = null,
                        fileName = "mockFileName-1",
                        key = null,
                    ),
                    decryptedFilePath = mockFile.absolutePath,
                    encryptedFilePath = encryptedFile.absolutePath,
                )
            } returns createMockSdkAttachment(number = 1).asSuccess()
            coEvery {
                vaultSdkSource.createAttachment(
                    userId = userId,
                    cipherId = cipherId,
                    request = CreateAttachmentRequest(
                        key = "mockKey-1",
                        fileName = "mockFileName-1",
                        fileSize = 1UL,
                        lastKnownRevisionDate = mockCipher.revisionDate,
                    ),
                )
            } returns SdkApiResult.Success(data = createdAttachment).asSuccess()
            coEvery {
                ciphersService.uploadAttachment(
                    attachment = createdAttachment.toAttachmentJsonResponse(userId = userId),
                    encryptedFile = encryptedFile,
                )
            } returns createMockCipher(number = 1).asSuccess()
            coEvery {
                vaultSdkSource.decryptCipher(
                    userId = userId,
                    cipher = mockCipher.copy(collectionIds = mockCipherView.collectionIds),
                )
            } returns mockCipherView.asSuccess()

            val result = cipherManager.createAttachment(
                cipherId = cipherId,
                cipherView = mockCipherView,
                fileSizeBytes = "1",
                fileName = "mockFileName-1",
                fileUri = mockUri,
            )

            assertEquals(CreateAttachmentResult.Success(cipherView = mockCipherView), result)
            coVerify(exactly = 0) {
                ciphersService.createAttachment(any(), any())
                vaultDiskSource.saveCipher(any(), any())
                vaultSdkSource.deleteAttachment(any(), any(), any())
            }
        }

    @Test
    @Suppress("MaxLineLength")
    fun `createAttachment with SdkCipherOperations enabled and an upload failure should delete the registered attachment`() =
        runTest {
            every { featureFlagManager.getFeatureFlag(FlagKey.SdkCipherOperations) } returns true
            fakeAuthDiskSource.userState = MOCK_USER_STATE
            val userId = "mockId-1"
            val cipherId = "cipherId-1"
            val mockUri = setupMockUri(url = "www.test.com")
            val mockCipherView = createMockCipherView(number = 1)
            val mockCipher = createMockSdkCipher(number = 1, clock = clock)
            val mockFile = File.createTempFile("mockFile", "temp")
            val error = Throwable("upload failed")
            val createdAttachment = CreatedAttachment(
                attachmentId = "mockId-1",
                uploadUrl = "mockUrl-1",
                fileUploadType = AttachmentFileUploadType.DIRECT,
                cipher = mockCipher,
            )
            coEvery {
                vaultSdkSource.encryptCipher(userId = userId, cipherView = mockCipherView)
            } returns createMockEncryptionContext(number = 1, cipher = mockCipher).asSuccess()
            coEvery { fileManager.writeUriToCache(fileUri = mockUri) } returns mockFile.asSuccess()
            coEvery {
                vaultSdkSource.encryptAttachment(any(), any(), any(), any(), any())
            } returns createMockSdkAttachment(number = 1).asSuccess()
            coEvery {
                vaultSdkSource.createAttachment(userId = userId, cipherId = cipherId, request = any())
            } returns SdkApiResult.Success(data = createdAttachment).asSuccess()
            coEvery {
                ciphersService.uploadAttachment(attachment = any(), encryptedFile = any())
            } returns error.asFailure()
            coEvery {
                vaultSdkSource.deleteAttachment(
                    userId = userId,
                    cipherId = cipherId,
                    attachmentId = "mockId-1",
                )
            } returns mockCipher.asSuccess()

            val result = cipherManager.createAttachment(
                cipherId = cipherId,
                cipherView = mockCipherView,
                fileSizeBytes = "1",
                fileName = "mockFileName-1",
                fileUri = mockUri,
            )

            assertEquals(CreateAttachmentResult.Error(error = error), result)
            coVerify(exactly = 1) {
                vaultSdkSource.deleteAttachment(
                    userId = userId,
                    cipherId = cipherId,
                    attachmentId = "mockId-1",
                )
            }
            coVerify(exactly = 1) { fileManager.delete(mockFile, File("${mockFile.absolutePath}.enc")) }
        }

    @Test
    @Suppress("MaxLineLength")
    fun `createAttachment with SdkCipherOperations enabled and a failed cleanup should remove the attachment from the stored cipher`() =
        runTest {
            every { featureFlagManager.getFeatureFlag(FlagKey.SdkCipherOperations) } returns true
            fakeAuthDiskSource.userState = MOCK_USER_STATE
            val userId = "mockId-1"
            val cipherId = "cipherId-1"
            val mockUri = setupMockUri(url = "www.test.com")
            val mockCipherView = createMockCipherView(number = 1)
            val mockCipher = createMockSdkCipher(number = 1, clock = clock)
            val mockFile = File.createTempFile("mockFile", "temp")
            val createdAttachment = CreatedAttachment(
                attachmentId = "mockId-1",
                uploadUrl = "mockUrl-1",
                fileUploadType = AttachmentFileUploadType.DIRECT,
                cipher = mockCipher,
            )
            val uploadError = Throwable("offline")
            val keptAttachment = createMockAttachment(number = 2)
            val storedCipher = createMockCipher(
                number = 1,
                attachments = listOf(createMockAttachment(number = 1), keptAttachment),
            )
            coEvery {
                vaultSdkSource.encryptCipher(userId = userId, cipherView = mockCipherView)
            } returns createMockEncryptionContext(number = 1, cipher = mockCipher).asSuccess()
            coEvery { fileManager.writeUriToCache(fileUri = mockUri) } returns mockFile.asSuccess()
            coEvery {
                vaultSdkSource.encryptAttachment(any(), any(), any(), any(), any())
            } returns createMockSdkAttachment(number = 1).asSuccess()
            coEvery {
                vaultSdkSource.createAttachment(userId = userId, cipherId = cipherId, request = any())
            } returns SdkApiResult.Success(data = createdAttachment).asSuccess()
            coEvery {
                ciphersService.uploadAttachment(attachment = any(), encryptedFile = any())
            } returns uploadError.asFailure()
            coEvery {
                vaultSdkSource.deleteAttachment(
                    userId = userId,
                    cipherId = cipherId,
                    attachmentId = "mockId-1",
                )
            } returns IllegalStateException("offline").asFailure()
            coEvery {
                vaultDiskSource.getCipher(userId = userId, cipherId = cipherId)
            } returns storedCipher
            coEvery { vaultDiskSource.saveCipher(any(), any()) } just runs

            val result = cipherManager.createAttachment(
                cipherId = cipherId,
                cipherView = mockCipherView,
                fileSizeBytes = "1",
                fileName = "mockFileName-1",
                fileUri = mockUri,
            )

            assertEquals(CreateAttachmentResult.Error(error = uploadError), result)
            coVerify(exactly = 1) {
                vaultDiskSource.saveCipher(
                    userId = userId,
                    cipher = storedCipher.copy(attachments = listOf(keptAttachment)),
                )
            }
        }

    @Test
    @Suppress("MaxLineLength")
    fun `createAttachment with SdkCipherOperations enabled and a cancelled upload should delete the files and the registered attachment and rethrow`() =
        runTest {
            every { featureFlagManager.getFeatureFlag(FlagKey.SdkCipherOperations) } returns true
            fakeAuthDiskSource.userState = MOCK_USER_STATE
            val userId = "mockId-1"
            val cipherId = "cipherId-1"
            val mockUri = setupMockUri(url = "www.test.com")
            val mockCipherView = createMockCipherView(number = 1)
            val mockCipher = createMockSdkCipher(number = 1, clock = clock)
            val mockFile = File.createTempFile("mockFile", "temp")
            val createdAttachment = CreatedAttachment(
                attachmentId = "mockId-1",
                uploadUrl = "mockUrl-1",
                fileUploadType = AttachmentFileUploadType.DIRECT,
                cipher = mockCipher,
            )
            coEvery {
                vaultSdkSource.encryptCipher(userId = userId, cipherView = mockCipherView)
            } returns createMockEncryptionContext(number = 1, cipher = mockCipher).asSuccess()
            coEvery { fileManager.writeUriToCache(fileUri = mockUri) } returns mockFile.asSuccess()
            coEvery {
                vaultSdkSource.encryptAttachment(any(), any(), any(), any(), any())
            } returns createMockSdkAttachment(number = 1).asSuccess()
            coEvery {
                vaultSdkSource.createAttachment(userId = userId, cipherId = cipherId, request = any())
            } returns SdkApiResult.Success(data = createdAttachment).asSuccess()
            coEvery {
                ciphersService.uploadAttachment(attachment = any(), encryptedFile = any())
            } throws CancellationException()
            coEvery {
                vaultSdkSource.deleteAttachment(
                    userId = userId,
                    cipherId = cipherId,
                    attachmentId = "mockId-1",
                )
            } returns mockCipher.asSuccess()

            assertThrows<CancellationException> {
                cipherManager.createAttachment(
                    cipherId = cipherId,
                    cipherView = mockCipherView,
                    fileSizeBytes = "1",
                    fileName = "mockFileName-1",
                    fileUri = mockUri,
                )
            }

            coVerify(exactly = 1) {
                fileManager.delete(mockFile, File("${mockFile.absolutePath}.enc"))
            }
            coVerify(exactly = 1) {
                vaultSdkSource.deleteAttachment(
                    userId = userId,
                    cipherId = cipherId,
                    attachmentId = "mockId-1",
                )
            }
        }

    @Test
    @Suppress("MaxLineLength")
    fun `createAttachment with SdkCipherOperations enabled and a rejected request should return the server message`() =
        runTest {
            every { featureFlagManager.getFeatureFlag(FlagKey.SdkCipherOperations) } returns true
            fakeAuthDiskSource.userState = MOCK_USER_STATE
            val userId = "mockId-1"
            val mockUri = setupMockUri(url = "www.test.com")
            val mockCipherView = createMockCipherView(number = 1)
            val mockFile = File.createTempFile("mockFile", "temp")
            coEvery {
                vaultSdkSource.encryptCipher(userId = userId, cipherView = mockCipherView)
            } returns createMockEncryptionContext(number = 1).asSuccess()
            coEvery { fileManager.writeUriToCache(fileUri = mockUri) } returns mockFile.asSuccess()
            coEvery {
                vaultSdkSource.encryptAttachment(any(), any(), any(), any(), any())
            } returns createMockSdkAttachment(number = 1).asSuccess()
            coEvery {
                vaultSdkSource.createAttachment(userId = userId, cipherId = any(), request = any())
            } returns SdkApiResult
                .Error(
                    errorResponse = SdkInvalidJsonResponse(message = "The cipher is out of date."),
                )
                .asSuccess()

            val result = cipherManager.createAttachment(
                cipherId = "cipherId-1",
                cipherView = mockCipherView,
                fileSizeBytes = "1",
                fileName = "mockFileName-1",
                fileUri = mockUri,
            )

            assertEquals(
                "The cipher is out of date.",
                (result as CreateAttachmentResult.Error).message,
            )
            coVerify(exactly = 0) {
                ciphersService.uploadAttachment(any(), any())
                vaultSdkSource.deleteAttachment(any(), any(), any())
            }
        }

    @Test
    @Suppress("MaxLineLength")
    fun `createAttachment with SdkCipherOperations enabled and a cipher without a key should save it through the SDK first`() =
        runTest {
            every { featureFlagManager.getFeatureFlag(FlagKey.SdkCipherOperations) } returns true
            fakeAuthDiskSource.userState = MOCK_USER_STATE
            val userId = "mockId-1"
            val cipherId = "cipherId-1"
            val mockUri = setupMockUri(url = "www.test.com")
            val keylessCipherView = createMockCipherView(number = 1).copy(key = null)
            val migratedCipherView = createMockCipherView(number = 1)
            val mockCipher = createMockSdkCipher(number = 1, clock = clock)
            val mockFile = File.createTempFile("mockFile", "temp")
            val createdAttachment = CreatedAttachment(
                attachmentId = "mockId-1",
                uploadUrl = "mockUrl-1",
                fileUploadType = AttachmentFileUploadType.DIRECT,
                cipher = mockCipher,
            )
            coEvery {
                vaultSdkSource.encryptCipher(userId = userId, cipherView = keylessCipherView)
            } returns createMockEncryptionContext(number = 1, cipher = mockCipher).asSuccess()
            coEvery {
                vaultSdkSource.editCipher(userId = userId, request = any())
            } returns SdkApiResult.Success(data = migratedCipherView).asSuccess()
            coEvery {
                vaultSdkSource.encryptCipher(userId = userId, cipherView = migratedCipherView)
            } returns createMockEncryptionContext(number = 1, cipher = mockCipher).asSuccess()
            coEvery { fileManager.writeUriToCache(fileUri = mockUri) } returns mockFile.asSuccess()
            coEvery {
                vaultSdkSource.encryptAttachment(any(), any(), any(), any(), any())
            } returns createMockSdkAttachment(number = 1).asSuccess()
            coEvery {
                vaultSdkSource.createAttachment(userId = userId, cipherId = cipherId, request = any())
            } returns SdkApiResult.Success(data = createdAttachment).asSuccess()
            coEvery {
                ciphersService.uploadAttachment(attachment = any(), encryptedFile = any())
            } returns createMockCipher(number = 1).asSuccess()
            coEvery {
                vaultSdkSource.decryptCipher(
                    userId = userId,
                    cipher = mockCipher.copy(collectionIds = keylessCipherView.collectionIds),
                )
            } returns migratedCipherView.asSuccess()

            val result = cipherManager.createAttachment(
                cipherId = cipherId,
                cipherView = keylessCipherView,
                fileSizeBytes = "1",
                fileName = "mockFileName-1",
                fileUri = mockUri,
            )

            assertEquals(CreateAttachmentResult.Success(cipherView = migratedCipherView), result)
            coVerify(ordering = Ordering.ORDERED) {
                vaultSdkSource.editCipher(userId = userId, request = any())
                vaultSdkSource.encryptAttachment(any(), any(), any(), any(), any())
            }
            coVerify(exactly = 0) {
                ciphersService.updateCipher(any(), any())
                vaultDiskSource.saveCipher(any(), any())
            }
        }

    @Suppress("MaxLineLength")
    @Test
    fun `createAttachment with createAttachment success should return CreateAttachmentResult Success`() =
        runTest {
            fakeAuthDiskSource.userState = MOCK_USER_STATE
            val userId = "mockId-1"
            val cipherId = "cipherId-1"
            val mockUri = setupMockUri(url = "www.test.com")
            val mockCipherView = createMockCipherView(number = 1)
            val mockCipher = createMockSdkCipher(number = 1, clock = clock)
            val mockEncryptionContext = createMockEncryptionContext(number = 1, cipher = mockCipher)
            val mockFileName = "mockFileName-1"
            val mockFileSize = "1"
            val mockAttachmentView = createMockAttachmentView(number = 1).copy(
                sizeName = null,
                id = null,
                url = null,
                key = null,
            )
            val mockFile = File.createTempFile("mockFile", "temp")
            val mockAttachment = createMockSdkAttachment(number = 1)
            val mockAttachmentJsonResponse = createMockAttachmentResponse(number = 1)
            val mockCipherResponse = createMockCipher(number = 1).copy(collectionIds = null)
            val mockUpdatedCipherResponse = createMockCipher(number = 1).copy(
                collectionIds = listOf("mockId-1"),
            )
            coEvery {
                vaultSdkSource.encryptCipher(userId = userId, cipherView = mockCipherView)
            } returns mockEncryptionContext.asSuccess()
            coEvery {
                fileManager.writeUriToCache(fileUri = mockUri)
            } returns mockFile.asSuccess()
            coEvery {
                vaultSdkSource.encryptAttachment(
                    userId = userId,
                    cipher = mockCipher,
                    attachmentView = mockAttachmentView,
                    decryptedFilePath = mockFile.absolutePath,
                    encryptedFilePath = "${mockFile.absolutePath}.enc",
                )
            } returns mockAttachment.asSuccess()
            coEvery {
                ciphersService.createAttachment(
                    cipherId = cipherId,
                    body = AttachmentJsonRequest(
                        fileName = mockFileName,
                        key = "mockKey-1",
                        fileSize = mockFileSize,
                    ),
                )
            } returns mockAttachmentJsonResponse.asSuccess()
            coEvery {
                ciphersService.uploadAttachment(
                    attachment = createMockAttachmentResponse(number = 1),
                    encryptedFile = File("${mockFile.absolutePath}.enc"),
                )
            } returns mockCipherResponse.asSuccess()
            coEvery {
                vaultDiskSource.saveCipher(userId = userId, cipher = mockUpdatedCipherResponse)
            } just runs
            coEvery {
                vaultSdkSource.decryptCipher(
                    userId = userId,
                    cipher = mockUpdatedCipherResponse.toEncryptedSdkCipher(),
                )
            } returns mockCipherView.asSuccess()

            val result = cipherManager.createAttachment(
                cipherId = cipherId,
                cipherView = mockCipherView,
                fileSizeBytes = mockFileSize,
                fileName = mockFileName,
                fileUri = mockUri,
            )

            assertEquals(CreateAttachmentResult.Success(cipherView = mockCipherView), result)
        }

    @Test
    fun `createAttachment should delete temp files after upload success`() = runTest {
        fakeAuthDiskSource.userState = MOCK_USER_STATE
        val userId = "mockId-1"
        val cipherId = "cipherId-1"
        val mockUri = setupMockUri(url = "www.test.com")
        val mockCipherView = createMockCipherView(number = 1)
        val mockCipher = createMockSdkCipher(number = 1, clock = clock)
        val mockEncryptionContext = createMockEncryptionContext(number = 1, cipher = mockCipher)
        val mockFileName = "mockFileName-1"
        val mockFileSize = "1"
        val mockAttachmentView = createMockAttachmentView(number = 1).copy(
            sizeName = null,
            id = null,
            url = null,
            key = null,
        )
        val mockFile = File.createTempFile("mockFile", "temp")
        val mockAttachment = createMockSdkAttachment(number = 1)
        val mockAttachmentJsonResponse = createMockAttachmentResponse(number = 1)
        val mockCipherResponse = createMockCipher(number = 1).copy(collectionIds = null)
        val mockUpdatedCipherResponse = createMockCipher(number = 1).copy(
            collectionIds = listOf("mockId-1"),
        )
        coEvery {
            vaultSdkSource.encryptCipher(userId = userId, cipherView = mockCipherView)
        } returns mockEncryptionContext.asSuccess()
        coEvery {
            fileManager.writeUriToCache(fileUri = mockUri)
        } returns mockFile.asSuccess()
        coEvery {
            vaultSdkSource.encryptAttachment(
                userId = userId,
                cipher = mockCipher,
                attachmentView = mockAttachmentView,
                decryptedFilePath = mockFile.absolutePath,
                encryptedFilePath = "${mockFile.absolutePath}.enc",
            )
        } returns mockAttachment.asSuccess()
        coEvery {
            ciphersService.createAttachment(
                cipherId = cipherId,
                body = AttachmentJsonRequest(
                    fileName = mockFileName,
                    key = "mockKey-1",
                    fileSize = mockFileSize,
                ),
            )
        } returns mockAttachmentJsonResponse.asSuccess()
        coEvery {
            ciphersService.uploadAttachment(
                attachment = createMockAttachmentResponse(number = 1),
                encryptedFile = File("${mockFile.absolutePath}.enc"),
            )
        } returns mockCipherResponse.asSuccess()
        coEvery {
            vaultDiskSource.saveCipher(userId = userId, cipher = mockUpdatedCipherResponse)
        } just runs
        coEvery {
            vaultSdkSource.decryptCipher(
                userId = userId,
                cipher = mockUpdatedCipherResponse.toEncryptedSdkCipher(),
            )
        } returns mockCipherView.asSuccess()

        cipherManager.createAttachment(
            cipherId = cipherId,
            cipherView = mockCipherView,
            fileSizeBytes = mockFileSize,
            fileName = mockFileName,
            fileUri = mockUri,
        )

        coVerify(exactly = 1) {
            fileManager.delete(*anyVararg())
        }
    }

    @Test
    fun `createAttachment should delete temp files after upload failure`() = runTest {
        fakeAuthDiskSource.userState = MOCK_USER_STATE
        val userId = "mockId-1"
        val cipherId = "cipherId-1"
        val mockUri = setupMockUri(url = "www.test.com")
        val mockCipherView = createMockCipherView(number = 1)
        val mockCipher = createMockSdkCipher(number = 1, clock = clock)
        val mockEncryptionContext = createMockEncryptionContext(number = 1, cipher = mockCipher)
        val mockFileName = "mockFileName-1"
        val mockFileSize = "1"
        val mockAttachmentView = createMockAttachmentView(number = 1).copy(
            sizeName = null,
            id = null,
            url = null,
            key = null,
        )
        val mockFile = File.createTempFile("mockFile", "temp")
        val mockAttachment = createMockSdkAttachment(number = 1)
        val mockAttachmentJsonResponse = createMockAttachmentResponse(number = 1)
        coEvery {
            vaultSdkSource.encryptCipher(userId = userId, cipherView = mockCipherView)
        } returns mockEncryptionContext.asSuccess()
        coEvery {
            fileManager.writeUriToCache(fileUri = mockUri)
        } returns mockFile.asSuccess()
        coEvery {
            vaultSdkSource.encryptAttachment(
                userId = userId,
                cipher = mockCipher,
                attachmentView = mockAttachmentView,
                decryptedFilePath = mockFile.absolutePath,
                encryptedFilePath = "${mockFile.absolutePath}.enc",
            )
        } returns mockAttachment.asSuccess()
        coEvery {
            ciphersService.createAttachment(
                cipherId = cipherId,
                body = AttachmentJsonRequest(
                    fileName = mockFileName,
                    key = "mockKey-1",
                    fileSize = mockFileSize,
                ),
            )
        } returns mockAttachmentJsonResponse.asSuccess()
        coEvery {
            ciphersService.uploadAttachment(
                attachment = createMockAttachmentResponse(number = 1),
                encryptedFile = File("${mockFile.absolutePath}.enc"),
            )
        } returns Throwable("Fail").asFailure()

        cipherManager.createAttachment(
            cipherId = cipherId,
            cipherView = mockCipherView,
            fileSizeBytes = mockFileSize,
            fileName = mockFileName,
            fileUri = mockUri,
        )

        coVerify(exactly = 1) {
            fileManager.delete(*anyVararg())
        }
    }

    @Test
    fun `downloadAttachment with missing attachment should return Failure`() = runTest {
        fakeAuthDiskSource.userState = MOCK_USER_STATE

        val attachmentId = "mockId-1"
        val mockCipher = mockk<Cipher> {
            every { key } returns "key"
            every { attachments } returns emptyList()
            every { id } returns "mockId-1"
        }
        val mockEncryptionContext = mockk<EncryptionContext> {
            every { encryptedFor } returns "mockEncryptedFor-1"
            every { cipher } returns mockCipher
        }
        val cipherView = createMockCipherView(number = 1, attachments = emptyList())
        coEvery {
            vaultSdkSource.encryptCipher(
                userId = MOCK_USER_STATE.activeUserId,
                cipherView = cipherView,
            )
        } returns mockEncryptionContext.asSuccess()

        assertEquals(
            DownloadAttachmentResult.Failure(IllegalStateException()),
            cipherManager.downloadAttachment(
                cipherView = cipherView,
                attachmentId = attachmentId,
            ),
        )

        coVerify(exactly = 1) {
            vaultSdkSource.encryptCipher(
                userId = MOCK_USER_STATE.activeUserId,
                cipherView = cipherView,
            )
        }
        coVerify(exactly = 0) {
            ciphersService.getCipherAttachment(cipherId = any(), attachmentId = any())
        }
    }

    @Test
    fun `downloadAttachment with failed attachment details request should return Failure`() =
        runTest {
            fakeAuthDiskSource.userState = MOCK_USER_STATE

            val attachmentId = "mockId-1"
            val attachment = mockk<Attachment> {
                every { id } returns attachmentId
            }
            val mockCipher = mockk<Cipher> {
                every { key } returns "key"
                every { attachments } returns listOf(attachment)
                every { id } returns "mockId-1"
            }
            val mockEncryptionContext = mockk<EncryptionContext> {
                every { encryptedFor } returns "mockEncryptedFor-1"
                every { cipher } returns mockCipher
            }
            val cipherView = createMockCipherView(number = 1)
            coEvery {
                vaultSdkSource.encryptCipher(
                    userId = MOCK_USER_STATE.activeUserId,
                    cipherView = cipherView,
                )
            } returns mockEncryptionContext.asSuccess()
            val error = Throwable()

            coEvery {
                ciphersService.getCipherAttachment(cipherId = any(), attachmentId = any())
            } returns error.asFailure()

            assertEquals(
                DownloadAttachmentResult.Failure(error = error),
                cipherManager.downloadAttachment(
                    cipherView = cipherView,
                    attachmentId = attachmentId,
                ),
            )

            coVerify(exactly = 1) {
                vaultSdkSource.encryptCipher(
                    userId = MOCK_USER_STATE.activeUserId,
                    cipherView = cipherView,
                )
                ciphersService.getCipherAttachment(
                    cipherId = requireNotNull(cipherView.id),
                    attachmentId = attachmentId,
                )
            }
        }

    @Test
    fun `downloadAttachment with attachment details missing url should return Failure`() = runTest {
        fakeAuthDiskSource.userState = MOCK_USER_STATE

        val attachmentId = "mockId-1"
        val attachment = mockk<Attachment> {
            every { id } returns attachmentId
        }
        val mockCipher = mockk<Cipher> {
            every { key } returns "key"
            every { attachments } returns listOf(attachment)
            every { id } returns "mockId-1"
        }
        val mockEncryptionContext = mockk<EncryptionContext> {
            every { encryptedFor } returns "mockEncryptedFor-1"
            every { cipher } returns mockCipher
        }
        val cipherView = createMockCipherView(number = 1)
        coEvery {
            vaultSdkSource.encryptCipher(
                userId = MOCK_USER_STATE.activeUserId,
                cipherView = cipherView,
            )
        } returns mockEncryptionContext.asSuccess()

        val response = mockk<SyncResponseJson.Cipher.Attachment> {
            every { url } returns null
        }
        coEvery {
            ciphersService.getCipherAttachment(any(), any())
        } returns response.asSuccess()

        assertEquals(
            DownloadAttachmentResult.Failure(error = IllegalStateException()),
            cipherManager.downloadAttachment(
                cipherView = cipherView,
                attachmentId = attachmentId,
            ),
        )

        coVerify(exactly = 1) {
            vaultSdkSource.encryptCipher(
                userId = MOCK_USER_STATE.activeUserId,
                cipherView = cipherView,
            )
            ciphersService.getCipherAttachment(
                cipherId = requireNotNull(cipherView.id),
                attachmentId = attachmentId,
            )
        }
    }

    @Test
    fun `downloadAttachment with failed data stream request should return Failure`() = runTest {
        fakeAuthDiskSource.userState = MOCK_USER_STATE

        val attachmentId = "mockId-1"
        val attachment = mockk<Attachment> {
            every { id } returns attachmentId
        }
        val mockCipher = mockk<Cipher> {
            every { key } returns "key"
            every { attachments } returns listOf(attachment)
            every { id } returns "mockId-1"
        }
        val mockEncryptionContext = mockk<EncryptionContext> {
            every { encryptedFor } returns "mockEncryptedFor-1"
            every { cipher } returns mockCipher
        }

        val cipherView = createMockCipherView(number = 1)
        coEvery {
            vaultSdkSource.encryptCipher(
                userId = MOCK_USER_STATE.activeUserId,
                cipherView = cipherView,
            )
        } returns mockEncryptionContext.asSuccess()

        val response = mockk<SyncResponseJson.Cipher.Attachment> {
            every { url } returns "https://bitwarden.com"
        }
        coEvery {
            ciphersService.getCipherAttachment(cipherId = any(), attachmentId = any())
        } returns response.asSuccess()
        coEvery {
            downloadService.getDataStream(url = any())
        } returns Throwable("Fail!").asFailure()

        assertEquals(
            DownloadAttachmentResult.Failure(IllegalStateException()),
            cipherManager.downloadAttachment(
                cipherView = cipherView,
                attachmentId = attachmentId,
            ),
        )

        coVerify(exactly = 1) {
            vaultSdkSource.encryptCipher(
                userId = MOCK_USER_STATE.activeUserId,
                cipherView = cipherView,
            )
            ciphersService.getCipherAttachment(
                cipherId = requireNotNull(cipherView.id),
                attachmentId = attachmentId,
            )
            downloadService.getDataStream(url = "https://bitwarden.com")
        }
        coVerify(exactly = 0) {
            fileManager.streamFileToCache(stream = any())
        }
    }

    @Test
    fun `downloadAttachment with failed stream to cache should return Failure`() = runTest {
        fakeAuthDiskSource.userState = MOCK_USER_STATE

        val attachmentId = "mockId-1"
        val attachment = mockk<Attachment> {
            every { id } returns attachmentId
        }
        val mockCipher = mockk<Cipher> {
            every { key } returns "key"
            every { attachments } returns listOf(attachment)
            every { id } returns "mockId-1"
        }
        val mockEncryptionContext = mockk<EncryptionContext> {
            every { encryptedFor } returns "mockEncryptedFor-1"
            every { cipher } returns mockCipher
        }

        val cipherView = createMockCipherView(number = 1)
        coEvery {
            vaultSdkSource.encryptCipher(
                userId = MOCK_USER_STATE.activeUserId,
                cipherView = cipherView,
            )
        } returns mockEncryptionContext.asSuccess()

        val response = mockk<SyncResponseJson.Cipher.Attachment> {
            every { url } returns "https://bitwarden.com"
        }
        coEvery {
            ciphersService.getCipherAttachment(cipherId = any(), attachmentId = any())
        } returns response.asSuccess()
        val mockInputStream = mockk<InputStream>()
        val mockResponseBody = mockk<ResponseBody> {
            every { byteStream() } returns mockInputStream
        }
        coEvery {
            downloadService.getDataStream(url = any())
        } returns mockResponseBody.asSuccess()
        coEvery {
            fileManager.streamFileToCache(stream = mockInputStream)
        } returns Throwable("Fail!").asFailure()

        assertEquals(
            DownloadAttachmentResult.Failure(IllegalStateException()),
            cipherManager.downloadAttachment(
                cipherView = cipherView,
                attachmentId = attachmentId,
            ),
        )

        coVerify(exactly = 1) {
            vaultSdkSource.encryptCipher(
                userId = MOCK_USER_STATE.activeUserId,
                cipherView = cipherView,
            )
            ciphersService.getCipherAttachment(
                cipherId = requireNotNull(cipherView.id),
                attachmentId = attachmentId,
            )
            downloadService.getDataStream(url = "https://bitwarden.com")
            fileManager.streamFileToCache(stream = mockInputStream)
        }
    }

    @Test
    fun `downloadAttachment with failed decryption should delete file and return Failure`() =
        runTest {
            fakeAuthDiskSource.userState = MOCK_USER_STATE

            val attachmentId = "mockId-1"
            val attachment = mockk<Attachment> {
                every { id } returns attachmentId
            }
            val mockCipher = mockk<Cipher> {
                every { key } returns "key"
                every { attachments } returns listOf(attachment)
                every { id } returns "mockId-1"
            }
            val mockEncryptionContext = mockk<EncryptionContext> {
                every { encryptedFor } returns "mockEncryptedFor-1"
                every { cipher } returns mockCipher
            }
            val attachmentView = createMockAttachmentView(number = 1)
            val cipherView = createMockCipherView(number = 1, attachments = listOf(attachmentView))
            coEvery {
                vaultSdkSource.encryptCipher(
                    userId = MOCK_USER_STATE.activeUserId,
                    cipherView = cipherView,
                )
            } returns mockEncryptionContext.asSuccess()

            val response = mockk<SyncResponseJson.Cipher.Attachment> {
                every { url } returns "https://bitwarden.com"
            }
            coEvery {
                ciphersService.getCipherAttachment(cipherId = any(), attachmentId = any())
            } returns response.asSuccess()

            val file = mockk<File> {
                every { path } returns "path/to/encrypted/file"
            }
            coEvery { fileManager.delete(file) } just runs
            val mockInputStream = mockk<InputStream>()
            val mockResponseBody = mockk<ResponseBody> {
                every { byteStream() } returns mockInputStream
            }
            coEvery {
                downloadService.getDataStream(url = any())
            } returns mockResponseBody.asSuccess()
            coEvery {
                fileManager.streamFileToCache(stream = mockInputStream)
            } returns file.asSuccess()
            val error = Throwable("Fail")
            coEvery {
                vaultSdkSource.decryptFile(
                    userId = MOCK_USER_STATE.activeUserId,
                    cipher = mockCipher,
                    attachmentView = attachmentView,
                    encryptedFilePath = "path/to/encrypted/file",
                    decryptedFilePath = "path/to/encrypted/file_decrypted",
                )
            } returns error.asFailure()

            assertEquals(
                DownloadAttachmentResult.Failure(error = error),
                cipherManager.downloadAttachment(
                    cipherView = cipherView,
                    attachmentId = attachmentId,
                ),
            )

            coVerify(exactly = 1) {
                vaultSdkSource.encryptCipher(
                    userId = MOCK_USER_STATE.activeUserId,
                    cipherView = cipherView,
                )
                ciphersService.getCipherAttachment(
                    cipherId = requireNotNull(cipherView.id),
                    attachmentId = attachmentId,
                )
                downloadService.getDataStream(url = "https://bitwarden.com")
                fileManager.streamFileToCache(stream = mockInputStream)
                vaultSdkSource.decryptFile(
                    userId = MOCK_USER_STATE.activeUserId,
                    cipher = mockCipher,
                    attachmentView = attachmentView,
                    encryptedFilePath = "path/to/encrypted/file",
                    decryptedFilePath = "path/to/encrypted/file_decrypted",
                )
                fileManager.delete(file)
            }
        }

    @Test
    fun `downloadAttachment with successful decryption should delete file and return Success`() =
        runTest {
            fakeAuthDiskSource.userState = MOCK_USER_STATE

            val attachmentId = "mockId-1"
            val attachment = mockk<Attachment> {
                every { id } returns attachmentId
            }
            val mockCipher = mockk<Cipher> {
                every { key } returns "key"
                every { attachments } returns listOf(attachment)
                every { id } returns "mockId-1"
            }
            val mockEncryptionContext = mockk<EncryptionContext> {
                every { encryptedFor } returns "mockEncryptedFor-1"
                every { cipher } returns mockCipher
            }
            val attachmentView = mockk<AttachmentView> {
                every { id } returns attachmentId
            }
            val cipherView = createMockCipherView(number = 1, attachments = listOf(attachmentView))
            coEvery {
                vaultSdkSource.encryptCipher(
                    userId = MOCK_USER_STATE.activeUserId,
                    cipherView = cipherView,
                )
            } returns mockEncryptionContext.asSuccess()

            val response = mockk<SyncResponseJson.Cipher.Attachment> {
                every { url } returns "https://bitwarden.com"
            }
            coEvery {
                ciphersService.getCipherAttachment(any(), any())
            } returns response.asSuccess()

            val file = mockk<File> {
                every { path } returns "path/to/encrypted/file"
            }
            coEvery { fileManager.delete(file) } just runs
            val mockInputStream = mockk<InputStream>()
            val mockResponseBody = mockk<ResponseBody> {
                every { byteStream() } returns mockInputStream
            }
            coEvery {
                downloadService.getDataStream(url = any())
            } returns mockResponseBody.asSuccess()
            coEvery {
                fileManager.streamFileToCache(stream = mockInputStream)
            } returns file.asSuccess()

            coEvery {
                vaultSdkSource.decryptFile(
                    userId = MOCK_USER_STATE.activeUserId,
                    cipher = mockCipher,
                    attachmentView = attachmentView,
                    encryptedFilePath = "path/to/encrypted/file",
                    decryptedFilePath = "path/to/encrypted/file_decrypted",
                )
            } returns Unit.asSuccess()

            assertEquals(
                DownloadAttachmentResult.Success(
                    file = File("path/to/encrypted/file_decrypted"),
                ),
                cipherManager.downloadAttachment(
                    cipherView = cipherView,
                    attachmentId = attachmentId,
                ),
            )

            coVerify(exactly = 1) {
                vaultSdkSource.encryptCipher(
                    userId = MOCK_USER_STATE.activeUserId,
                    cipherView = cipherView,
                )
                ciphersService.getCipherAttachment(
                    cipherId = requireNotNull(cipherView.id),
                    attachmentId = attachmentId,
                )
                downloadService.getDataStream(url = "https://bitwarden.com")
                fileManager.streamFileToCache(stream = mockInputStream)
                vaultSdkSource.decryptFile(
                    userId = MOCK_USER_STATE.activeUserId,
                    cipher = mockCipher,
                    attachmentView = attachmentView,
                    encryptedFilePath = "path/to/encrypted/file",
                    decryptedFilePath = "path/to/encrypted/file_decrypted",
                )
                fileManager.delete(file)
            }
        }

    @Test
    fun `syncCipherDeleteFlow should delete cipher from disk`() {
        val userId = "mockId-1"
        val cipherId = "mockId-1"

        coEvery { vaultDiskSource.deleteCipher(userId = userId, cipherId = cipherId) } just runs

        mutableSyncCipherDeleteFlow.tryEmit(
            SyncCipherDeleteData(userId = userId, cipherId = cipherId),
        )

        coVerify { vaultDiskSource.deleteCipher(userId = userId, cipherId = cipherId) }
    }

    @Suppress("MaxLineLength")
    @Test
    fun `syncCipherUpsertFlow create with local cipher with no common collections should do nothing`() =
        runTest {
            val number = 1
            val userId = MOCK_USER_STATE.activeUserId
            val cipherId = "mockId-$number"
            val originalCipher = createMockCipher(
                number = number,
                revisionDate = clock.instant().minus(5, ChronoUnit.MINUTES),
            )

            fakeAuthDiskSource.userState = MOCK_USER_STATE
            coEvery {
                vaultDiskSource.getCipher(userId = userId, cipherId = cipherId)
            } returns originalCipher

            mutableSyncCipherUpsertFlow.tryEmit(
                SyncCipherUpsertData(
                    userId = userId,
                    cipherId = cipherId,
                    revisionDate = clock.instant(),
                    isUpdate = false,
                    collectionIds = null,
                    organizationId = null,
                ),
            )

            coVerify(exactly = 1) {
                vaultDiskSource.getCipher(userId = userId, cipherId = cipherId)
            }
            coVerify(exactly = 0) {
                ciphersService.getCipher(cipherId = any())
                vaultDiskSource.saveCipher(userId = any(), cipher = any())
            }
        }

    @Suppress("MaxLineLength")
    @Test
    fun `syncCipherUpsertFlow create with local cipher, and with common collections, should make a request and save cipher to disk`() =
        runTest {
            val number = 1
            val userId = MOCK_USER_STATE.activeUserId
            val cipherId = "mockId-$number"
            val collection = createMockCollection(number = number)
            val originalCipher = createMockCipher(
                number = number,
                revisionDate = clock.instant().minus(5, ChronoUnit.MINUTES),
            )
            val updatedCipher = mockk<SyncResponseJson.Cipher>()
            val updatedCipherResponse = GetCipherResponse.Success(cipher = updatedCipher)

            fakeAuthDiskSource.userState = MOCK_USER_STATE
            coEvery {
                vaultDiskSource.getCipher(userId = userId, cipherId = cipherId)
            } returns originalCipher
            coEvery {
                vaultDiskSource.getCollectionsFlow(userId = userId)
            } returns MutableStateFlow(listOf(collection))
            coEvery {
                ciphersService.getCipher(cipherId = cipherId)
            } returns updatedCipherResponse.asSuccess()
            coEvery {
                vaultDiskSource.saveCipher(userId = userId, cipher = updatedCipher)
            } just runs

            mutableSyncCipherUpsertFlow.tryEmit(
                SyncCipherUpsertData(
                    userId = userId,
                    cipherId = cipherId,
                    revisionDate = clock.instant(),
                    isUpdate = false,
                    collectionIds = listOf("mockId-1"),
                    organizationId = "mock-id",
                ),
            )

            coVerify(exactly = 1) {
                vaultDiskSource.getCipher(userId = userId, cipherId = cipherId)
                ciphersService.getCipher(cipherId = cipherId)
                vaultDiskSource.saveCipher(userId = userId, cipher = updatedCipher)
            }
        }

    @Suppress("MaxLineLength")
    @Test
    fun `syncCipherUpsertFlow update with no local cipher, but with common collections, should make a request save cipher to disk`() =
        runTest {
            val userId = MOCK_USER_STATE.activeUserId
            val number = 1
            val cipherId = "mockId-$number"
            val originalCipher = createMockCipher(
                number = number,
                revisionDate = clock.instant().minus(5, ChronoUnit.MINUTES),
            )
            val updatedCipher = mockk<SyncResponseJson.Cipher>()
            val updatedCipherResponse = GetCipherResponse.Success(cipher = updatedCipher)
            val collection = createMockCollection(number = number)

            fakeAuthDiskSource.userState = MOCK_USER_STATE
            coEvery { vaultDiskSource.getCipher(any(), any()) } returns originalCipher
            coEvery {
                vaultDiskSource.getCollectionsFlow(userId = userId)
            } returns MutableStateFlow(listOf(collection))

            coEvery { ciphersService.getCipher(cipherId) } returns updatedCipherResponse.asSuccess()
            coEvery {
                vaultDiskSource.saveCipher(userId = userId, cipher = updatedCipher)
            } just runs

            mutableSyncCipherUpsertFlow.tryEmit(
                SyncCipherUpsertData(
                    userId = userId,
                    cipherId = cipherId,
                    revisionDate = clock.instant(),
                    isUpdate = true,
                    collectionIds = listOf("mockId-1"),
                    organizationId = "mock-id",
                ),
            )

            coVerify(exactly = 1) {
                vaultDiskSource.getCipher(userId = userId, cipherId = cipherId)
                ciphersService.getCipher(cipherId = cipherId)
                vaultDiskSource.saveCipher(userId = userId, cipher = updatedCipher)
            }
        }

    @Test
    fun `syncCipherUpsertFlow update with no local cipher should do nothing`() = runTest {
        val number = 1
        val userId = MOCK_USER_STATE.activeUserId
        val cipherId = "mockId-$number"

        fakeAuthDiskSource.userState = MOCK_USER_STATE
        coEvery { vaultDiskSource.getCipher(userId = userId, cipherId = cipherId) } returns null

        mutableSyncCipherUpsertFlow.tryEmit(
            SyncCipherUpsertData(
                userId = userId,
                cipherId = cipherId,
                revisionDate = clock.instant(),
                isUpdate = true,
                collectionIds = null,
                organizationId = null,
            ),
        )

        coVerify(exactly = 1) {
            vaultDiskSource.getCipher(userId = userId, cipherId = cipherId)
        }
        coVerify(exactly = 0) {
            ciphersService.getCipher(cipherId = any())
            vaultDiskSource.saveCipher(userId = any(), cipher = any())
        }
    }

    @Test
    fun `syncCipherUpsertFlow update with more recent local cipher should do nothing`() = runTest {
        val number = 1
        val userId = MOCK_USER_STATE.activeUserId
        val cipherId = "mockId-$number"
        val originalCipher = createMockCipher(
            number = number,
            revisionDate = clock.instant(),
        )

        fakeAuthDiskSource.userState = MOCK_USER_STATE
        coEvery {
            vaultDiskSource.getCipher(userId = userId, cipherId = cipherId)
        } returns originalCipher

        mutableSyncCipherUpsertFlow.tryEmit(
            SyncCipherUpsertData(
                userId = userId,
                cipherId = cipherId,
                revisionDate = clock.instant().minus(5, ChronoUnit.MINUTES),
                isUpdate = true,
                collectionIds = null,
                organizationId = null,
            ),
        )

        coVerify(exactly = 1) {
            vaultDiskSource.getCipher(userId = userId, cipherId = cipherId)
        }
        coVerify(exactly = 0) {
            ciphersService.getCipher(cipherId = any())
            vaultDiskSource.saveCipher(userId = any(), cipher = any())
        }
    }

    @Suppress("MaxLineLength")
    @Test
    fun `syncCipherUpsertFlow update failure with 404 code should make a request for a cipher and then delete it`() =
        runTest {
            val number = 1
            val userId = MOCK_USER_STATE.activeUserId
            val cipherId = "mockId-$number"

            coEvery {
                vaultDiskSource.getCipher(userId = userId, cipherId = cipherId)
            } returns createMockCipher(number = number)
            val response = GetCipherResponse.NotFound(throwable = Throwable("Fail"))

            coEvery { ciphersService.getCipher(cipherId = cipherId) } returns response.asSuccess()
            coEvery { vaultDiskSource.deleteCipher(userId = userId, cipherId = cipherId) } just runs
            fakeAuthDiskSource.userState = MOCK_USER_STATE

            mutableSyncCipherUpsertFlow.tryEmit(
                SyncCipherUpsertData(
                    userId = userId,
                    cipherId = cipherId,
                    revisionDate = clock.instant(),
                    isUpdate = true,
                    collectionIds = null,
                    organizationId = null,
                ),
            )

            coVerify(exactly = 1) {
                vaultDiskSource.getCipher(userId = userId, cipherId = cipherId)
                ciphersService.getCipher(cipherId = cipherId)
                vaultDiskSource.deleteCipher(userId = userId, cipherId = cipherId)
            }
        }

    @Suppress("MaxLineLength")
    @Test
    fun `syncCipherUpsertFlow create failure with 404 code should make a request for a cipher and do nothing`() =
        runTest {
            val userId = MOCK_USER_STATE.activeUserId
            val cipherId = "mockId-1"

            fakeAuthDiskSource.userState = MOCK_USER_STATE
            val response = GetCipherResponse.NotFound(throwable = Throwable("Fail"))
            coEvery { ciphersService.getCipher(cipherId = cipherId) } returns response.asSuccess()
            coEvery { vaultDiskSource.getCipher(userId = userId, cipherId = cipherId) } returns null

            mutableSyncCipherUpsertFlow.tryEmit(
                SyncCipherUpsertData(
                    userId = userId,
                    cipherId = cipherId,
                    revisionDate = clock.instant(),
                    isUpdate = false,
                    collectionIds = null,
                    organizationId = null,
                ),
            )

            coVerify(exactly = 1) {
                vaultDiskSource.getCipher(userId = userId, cipherId = cipherId)
                ciphersService.getCipher(cipherId = cipherId)
            }
            coVerify(exactly = 0) {
                vaultDiskSource.deleteCipher(userId = any(), cipherId = any())
            }
        }

    @Suppress("MaxLineLength")
    @Test
    fun `syncCipherUpsertFlow valid create success should make a request for a cipher and then store it`() =
        runTest {
            val number = 1
            val userId = MOCK_USER_STATE.activeUserId
            val cipherId = "mockId-$number"
            val updatedCipher = mockk<SyncResponseJson.Cipher>()
            val updatedCipherResponse = GetCipherResponse.Success(cipher = updatedCipher)

            fakeAuthDiskSource.userState = MOCK_USER_STATE
            coEvery {
                vaultDiskSource.getCipher(userId = userId, cipherId = cipherId)
            } returns null
            coEvery {
                ciphersService.getCipher(cipherId = cipherId)
            } returns updatedCipherResponse.asSuccess()
            coEvery {
                vaultDiskSource.saveCipher(userId = userId, cipher = updatedCipher)
            } just runs

            mutableSyncCipherUpsertFlow.tryEmit(
                SyncCipherUpsertData(
                    userId = userId,
                    cipherId = cipherId,
                    revisionDate = clock.instant(),
                    isUpdate = false,
                    collectionIds = null,
                    organizationId = null,
                ),
            )

            coVerify(exactly = 1) {
                vaultDiskSource.getCipher(userId = userId, cipherId = cipherId)
                ciphersService.getCipher(cipherId = cipherId)
                vaultDiskSource.saveCipher(userId = userId, cipher = updatedCipher)
            }
        }

    @Suppress("MaxLineLength")
    @Test
    fun `syncCipherUpsertFlow valid update success should make a request for a cipher and then store it`() =
        runTest {
            val number = 1
            val userId = MOCK_USER_STATE.activeUserId
            val cipherId = "mockId-$number"
            val originalCipher = mockk<SyncResponseJson.Cipher> {
                every { revisionDate } returns clock.instant().minus(5, ChronoUnit.MINUTES)
            }
            val updatedCipher = mockk<SyncResponseJson.Cipher>()
            val updatedCipherResponse = GetCipherResponse.Success(cipher = updatedCipher)

            fakeAuthDiskSource.userState = MOCK_USER_STATE
            coEvery {
                vaultDiskSource.getCipher(userId = userId, cipherId = cipherId)
            } returns originalCipher
            coEvery { ciphersService.getCipher(cipherId) } returns updatedCipherResponse.asSuccess()
            coEvery {
                vaultDiskSource.saveCipher(userId = userId, cipher = updatedCipher)
            } just runs

            mutableSyncCipherUpsertFlow.tryEmit(
                SyncCipherUpsertData(
                    userId = userId,
                    cipherId = cipherId,
                    revisionDate = clock.instant(),
                    isUpdate = true,
                    collectionIds = null,
                    organizationId = null,
                ),
            )

            coVerify(exactly = 1) {
                vaultDiskSource.getCipher(userId = userId, cipherId = cipherId)
                ciphersService.getCipher(cipherId)
                vaultDiskSource.saveCipher(userId = userId, cipher = updatedCipher)
            }
        }

    @Test
    fun `syncCipherUpsertFlow with inactive userId should clear the last sync time`() = runTest {
        val number = 1
        val userId = "nonActiveUserId"
        val cipherId = "mockId-$number"
        val originalCipher = mockk<SyncResponseJson.Cipher> {
            every { revisionDate } returns clock.instant().minus(5, ChronoUnit.MINUTES)
        }
        val lastSyncTime = clock.instant()

        fakeSettingsDiskSource.storeLastSyncTime(userId = userId, lastSyncTime = lastSyncTime)
        fakeAuthDiskSource.userState = MOCK_USER_STATE
        coEvery {
            vaultDiskSource.getCipher(userId = userId, cipherId = cipherId)
        } returns originalCipher

        mutableSyncCipherUpsertFlow.tryEmit(
            SyncCipherUpsertData(
                userId = userId,
                cipherId = cipherId,
                revisionDate = clock.instant(),
                isUpdate = true,
                collectionIds = null,
                organizationId = null,
            ),
        )

        fakeSettingsDiskSource.assertLastSyncTime(userId = userId, expected = null)
        coVerify(exactly = 1) {
            vaultDiskSource.getCipher(userId = userId, cipherId = cipherId)
        }
        coVerify(exactly = 0) {
            ciphersService.getCipher(cipherId)
            vaultDiskSource.saveCipher(userId = userId, cipher = any())
        }
    }

    @Suppress("MaxLineLength")
    @Test
    fun `hardDeleteCipher with CookieRedirectException should return DeleteCipherResult Error with errorMessage`() =
        runTest {
            fakeAuthDiskSource.userState = MOCK_USER_STATE
            val cipherId = "mockId-1"
            val message = "Your request was interrupted because " +
                "the app needed to re-authenticate. Please try again."
            val error = CookieRedirectException(hostname = "test.host", message = message)
            coEvery {
                ciphersService.hardDeleteCipher(cipherId = cipherId)
            } returns error.asFailure()

            val result = cipherManager.hardDeleteCipher(cipherId)

            assertEquals(
                DeleteCipherResult.Error(
                    errorMessage = message,
                    error = error,
                ),
                result,
            )
        }

    @Suppress("MaxLineLength")
    @Test
    fun `softDeleteCipher with CookieRedirectException should return DeleteCipherResult Error with errorMessage`() =
        runTest {
            fakeAuthDiskSource.userState = MOCK_USER_STATE
            val userId = MOCK_USER_STATE.activeUserId
            val cipherId = "mockId-1"
            val cipherView = createMockCipherView(number = 1)
            val encryptionContext = createMockEncryptionContext(number = 1)
            val message = "Your request was interrupted because " +
                "the app needed to re-authenticate. Please try again."
            val error = CookieRedirectException(hostname = "test.host", message = message)
            coEvery {
                vaultSdkSource.encryptCipher(userId = userId, cipherView = cipherView)
            } returns encryptionContext.asSuccess()
            coEvery {
                ciphersService.softDeleteCipher(cipherId = cipherId)
            } returns error.asFailure()

            val result = cipherManager.softDeleteCipher(
                cipherId = cipherId,
                cipherView = cipherView,
            )

            assertEquals(
                DeleteCipherResult.Error(
                    errorMessage = message,
                    error = error,
                ),
                result,
            )
        }

    @Suppress("MaxLineLength")
    @Test
    fun `restoreCipher with CookieRedirectException should return RestoreCipherResult Error with errorMessage`() =
        runTest {
            fakeAuthDiskSource.userState = MOCK_USER_STATE
            val cipherId = "mockId-1"
            val cipherView = createMockCipherView(number = 1)
            val message = "Your request was interrupted because " +
                "the app needed to re-authenticate. Please try again."
            val error = CookieRedirectException(hostname = "test.host", message = message)
            coEvery {
                ciphersService.restoreCipher(cipherId = cipherId)
            } returns error.asFailure()

            val result = cipherManager.restoreCipher(
                cipherId = cipherId,
                cipherView = cipherView,
            )

            assertEquals(
                RestoreCipherResult.Error(
                    errorMessage = message,
                    error = error,
                ),
                result,
            )
        }

    @Suppress("MaxLineLength")
    @Test
    fun `archiveCipher with CookieRedirectException should return ArchiveCipherResult Error with errorMessage`() =
        runTest {
            fakeAuthDiskSource.userState = MOCK_USER_STATE
            val cipherId = "mockId-1"
            val message = "Your request was interrupted because " +
                "the app needed to re-authenticate. Please try again."
            val error = CookieRedirectException(hostname = "test.host", message = message)
            coEvery {
                ciphersService.archiveCipher(cipherId = cipherId)
            } returns error.asFailure()

            val result = cipherManager.archiveCipher(
                cipherId = cipherId,
                cipherView = createMockCipherView(number = 1),
            )

            assertEquals(
                ArchiveCipherResult.Error(
                    errorMessage = message,
                    error = error,
                ),
                result,
            )
        }

    private fun setupMockUri(
        url: String,
        queryParams: Map<String, String> = emptyMap(),
    ): Uri {
        val mockUri = mockk<Uri> {
            queryParams.forEach {
                every { getQueryParameter(it.key) } returns it.value
            }
        }
        every { Uri.parse(url) } returns mockUri
        return mockUri
    }
}

private val MOCK_PROFILE = AccountJson.Profile(
    userId = "mockId-1",
    email = "email",
    isEmailVerified = true,
    name = null,
    stamp = "mockSecurityStamp-1",
    organizationId = null,
    avatarColorHex = null,
    hasPremiumPersonally = false,
    hasPremiumFromOrganization = null,
    forcePasswordResetReason = null,
    kdfType = null,
    kdfIterations = null,
    kdfMemory = null,
    kdfParallelism = null,
    userDecryptionOptions = null,
    isTwoFactorEnabled = false,
    creationDate = Instant.parse("2024-09-13T01:00:00.00Z"),
    premiumTrialEndDate = null,
)

private val MOCK_ACCOUNT = AccountJson(
    profile = MOCK_PROFILE,
    tokens = AccountTokensJson(
        accessToken = "accessToken",
        refreshToken = "refreshToken",
    ),
    settings = AccountJson.Settings(
        environmentUrlData = null,
    ),
)

private val MOCK_USER_STATE = UserStateJson(
    activeUserId = "mockId-1",
    accounts = mapOf(
        "mockId-1" to MOCK_ACCOUNT,
    ),
)
