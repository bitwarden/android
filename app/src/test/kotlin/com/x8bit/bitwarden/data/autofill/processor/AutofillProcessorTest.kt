package com.x8bit.bitwarden.data.autofill.processor

import android.app.assist.AssistStructure
import android.content.IntentSender
import android.os.CancellationSignal
import android.service.autofill.FillCallback
import android.service.autofill.FillContext
import android.service.autofill.FillRequest
import android.service.autofill.FillResponse
import android.service.autofill.SaveCallback
import android.service.autofill.SaveInfo
import android.service.autofill.SaveRequest
import com.bitwarden.core.data.manager.dispatcher.FakeDispatcherManager
import com.bitwarden.core.data.manager.model.FlagKey
import com.bitwarden.policies.Policy
import com.bitwarden.policies.PolicyType
import com.x8bit.bitwarden.data.autofill.builder.FillResponseBuilder
import com.x8bit.bitwarden.data.autofill.builder.FilledDataBuilder
import com.x8bit.bitwarden.data.autofill.builder.SaveInfoBuilder
import com.x8bit.bitwarden.data.autofill.capture.manager.AutofillCaptureManager
import com.x8bit.bitwarden.data.autofill.model.AutofillAppInfo
import com.x8bit.bitwarden.data.autofill.model.AutofillPartition
import com.x8bit.bitwarden.data.autofill.model.AutofillRequest
import com.x8bit.bitwarden.data.autofill.model.AutofillSaveItem
import com.x8bit.bitwarden.data.autofill.model.FilledData
import com.x8bit.bitwarden.data.autofill.parser.AutofillParser
import com.x8bit.bitwarden.data.autofill.util.createAutofillSavedItemIntentSender
import com.x8bit.bitwarden.data.autofill.util.toAutofillSaveItem
import com.x8bit.bitwarden.data.platform.manager.FeatureFlagManager
import com.x8bit.bitwarden.data.platform.manager.PolicyManager
import com.x8bit.bitwarden.data.platform.repository.SettingsRepository
import io.mockk.clearMocks
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.just
import io.mockk.mockk
import io.mockk.mockkObject
import io.mockk.mockkStatic
import io.mockk.runs
import io.mockk.slot
import io.mockk.unmockkObject
import io.mockk.unmockkStatic
import io.mockk.verify
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import timber.log.Timber

@Suppress("LargeClass")
class AutofillProcessorTest {
    private lateinit var autofillProcessor: AutofillProcessor

    private val autofillCaptureManager: AutofillCaptureManager = mockk(relaxed = true)
    private val testDispatcher = StandardTestDispatcher()
    private val dispatcherManager: FakeDispatcherManager =
        FakeDispatcherManager(unconfined = testDispatcher)
    private val cancellationSignal: CancellationSignal = mockk()
    private val featureFlagManager: FeatureFlagManager = mockk {
        every { getFeatureFlag(FlagKey.AutofillImprovements) } returns true
    }
    private val filledDataBuilder: FilledDataBuilder = mockk()
    private val fillResponseBuilder: FillResponseBuilder = mockk()
    private val parser: AutofillParser = mockk()
    private val policyManager: PolicyManager = mockk()
    private val saveInfoBuilder: SaveInfoBuilder = mockk()
    private val settingsRepository: SettingsRepository = mockk()

    private val appInfo: AutofillAppInfo = AutofillAppInfo(
        context = mockk(),
        packageName = "com.x8bit.bitwarden",
        sdkInt = 42,
    )
    private val fillCallback: FillCallback = mockk()

    @BeforeEach
    fun setup() {
        mockkObject(Timber.Forest)
        mockkStatic(::createAutofillSavedItemIntentSender)
        mockkStatic(AutofillRequest.Fillable::toAutofillSaveItem)

        autofillProcessor = AutofillProcessorImpl(
            autofillCaptureManager = autofillCaptureManager,
            dispatcherManager = dispatcherManager,
            featureFlagManager = featureFlagManager,
            filledDataBuilder = filledDataBuilder,
            fillResponseBuilder = fillResponseBuilder,
            parser = parser,
            policyManager = policyManager,
            saveInfoBuilder = saveInfoBuilder,
            settingsRepository = settingsRepository,
        )
    }

    @AfterEach
    fun teardown() {
        unmockkObject(Timber.Forest)
        unmockkStatic(::createAutofillSavedItemIntentSender)
        unmockkStatic(AutofillRequest.Fillable::toAutofillSaveItem)
    }

    private fun verifyLogged(reason: String) {
        verify(exactly = 1) { Timber.d(match<String> { it.contains(reason) }) }
    }

    @Test
    fun `processFillRequest should invoke callback with null when parse returns Unfillable`() {
        // Setup
        val autofillRequest = AutofillRequest.Unfillable
        val fillRequest: FillRequest = mockk {
            every { id } returns 55
        }
        every { cancellationSignal.setOnCancelListener(any()) } just runs
        every {
            parser.parse(
                autofillAppInfo = appInfo,
                fillRequest = fillRequest,
            )
        } returns autofillRequest
        every { fillCallback.onSuccess(null) } just runs

        // Test
        autofillProcessor.processFillRequest(
            autofillAppInfo = appInfo,
            cancellationSignal = cancellationSignal,
            fillCallback = fillCallback,
            request = fillRequest,
        )
        testDispatcher.scheduler.runCurrent()

        // Verify
        verify(exactly = 1) {
            cancellationSignal.setOnCancelListener(any())
            parser.parse(
                autofillAppInfo = appInfo,
                fillRequest = fillRequest,
            )
            fillCallback.onSuccess(null)
        }
    }

    @Test
    fun `processFillRequest should invoke callback with filled response when has filledItems`() =
        runTest {
            // Setup
            val fillRequest: FillRequest = mockk {
                every { id } returns 55
            }
            val filledData = FilledData(
                filledPartitions = listOf(mockk()),
                ignoreAutofillIds = emptyList(),
                originalPartition = mockk(),
                uri = null,
                vaultItemInlinePresentationSpec = null,
                isVaultLocked = false,
            )
            val fillResponse: FillResponse = mockk()
            val autofillPartition: AutofillPartition = mockk()
            val autofillRequest: AutofillRequest.Fillable = mockk {
                every { packageName } returns PACKAGE_NAME
                every { partition } returns autofillPartition
            }
            val saveInfo: SaveInfo = mockk()
            coEvery {
                filledDataBuilder.build(
                    autofillRequest = autofillRequest,
                )
            } returns filledData
            every { cancellationSignal.setOnCancelListener(any()) } just runs
            every {
                parser.parse(
                    autofillAppInfo = appInfo,
                    fillRequest = fillRequest,
                )
            } returns autofillRequest
            every {
                saveInfoBuilder.build(
                    autofillPartition = autofillPartition,
                    fillRequest = fillRequest,
                    packageName = PACKAGE_NAME,
                )
            } returns saveInfo
            every {
                fillResponseBuilder.build(
                    autofillAppInfo = appInfo,
                    filledData = filledData,
                    saveInfo = saveInfo,
                )
            } returns fillResponse
            every { fillCallback.onSuccess(fillResponse) } just runs

            // Test
            autofillProcessor.processFillRequest(
                autofillAppInfo = appInfo,
                cancellationSignal = cancellationSignal,
                fillCallback = fillCallback,
                request = fillRequest,
            )

            testDispatcher.scheduler.runCurrent()

            // Verify
            coVerify(exactly = 1) {
                filledDataBuilder.build(
                    autofillRequest = autofillRequest,
                )
            }
            verify(exactly = 1) {
                cancellationSignal.setOnCancelListener(any())
                parser.parse(
                    autofillAppInfo = appInfo,
                    fillRequest = fillRequest,
                )
                fillResponseBuilder.build(
                    autofillAppInfo = appInfo,
                    filledData = filledData,
                    saveInfo = saveInfo,
                )
                fillCallback.onSuccess(fillResponse)
            }
        }

    @Suppress("MaxLineLength")
    @Test
    fun `processFillRequest should invoke callback with filled response when has filledItems and track exceptions thrown by callback`() =
        runTest {
            // Setup
            val fillRequest: FillRequest = mockk {
                every { id } returns 55
            }
            val filledData = FilledData(
                filledPartitions = listOf(mockk()),
                ignoreAutofillIds = emptyList(),
                originalPartition = mockk(),
                uri = null,
                vaultItemInlinePresentationSpec = null,
                isVaultLocked = false,
            )
            val fillResponse: FillResponse = mockk()
            val autofillPartition: AutofillPartition = mockk()
            val autofillRequest: AutofillRequest.Fillable = mockk {
                every { packageName } returns PACKAGE_NAME
                every { partition } returns autofillPartition
            }
            val saveInfo: SaveInfo = mockk()
            coEvery {
                filledDataBuilder.build(autofillRequest = autofillRequest)
            } returns filledData
            every { cancellationSignal.setOnCancelListener(any()) } just runs
            every {
                parser.parse(autofillAppInfo = appInfo, fillRequest = fillRequest)
            } returns autofillRequest
            every {
                saveInfoBuilder.build(
                    autofillPartition = autofillPartition,
                    fillRequest = fillRequest,
                    packageName = PACKAGE_NAME,
                )
            } returns saveInfo
            every {
                fillResponseBuilder.build(
                    autofillAppInfo = appInfo,
                    filledData = filledData,
                    saveInfo = saveInfo,
                )
            } returns fillResponse
            val runtimeException = RuntimeException("TransactionToLarge")
            every { fillCallback.onSuccess(fillResponse) } throws runtimeException

            // Test
            autofillProcessor.processFillRequest(
                autofillAppInfo = appInfo,
                cancellationSignal = cancellationSignal,
                fillCallback = fillCallback,
                request = fillRequest,
            )

            testDispatcher.scheduler.runCurrent()

            // Verify
            coVerify(exactly = 1) {
                filledDataBuilder.build(autofillRequest = autofillRequest)
            }
            verify(exactly = 1) {
                cancellationSignal.setOnCancelListener(any())
                parser.parse(autofillAppInfo = appInfo, fillRequest = fillRequest)
                fillResponseBuilder.build(
                    autofillAppInfo = appInfo,
                    filledData = filledData,
                    saveInfo = saveInfo,
                )
                fillCallback.onSuccess(fillResponse)
            }
        }

    @Test
    fun `processSaveRequest should invoke empty callback when autofill prompt disabled`() {
        // Setup
        val saveCallback: SaveCallback = mockk {
            every { onSuccess() } just runs
        }
        val saveRequest: SaveRequest = mockk()
        every { settingsRepository.isAutofillSavePromptDisabled } returns true

        // Test
        autofillProcessor.processSaveRequest(
            autofillAppInfo = appInfo,
            request = saveRequest,
            saveCallback = saveCallback,
        )

        // Verify
        verify(exactly = 1) {
            settingsRepository.isAutofillSavePromptDisabled
            saveCallback.onSuccess()
        }
    }

    @Test
    fun `processSaveRequest should log SAVE_PROMPT_DISABLED when prompt disabled`() {
        // Setup
        val saveCallback: SaveCallback = mockk {
            every { onSuccess() } just runs
        }
        val saveRequest: SaveRequest = mockk()
        every { settingsRepository.isAutofillSavePromptDisabled } returns true

        // Test
        autofillProcessor.processSaveRequest(
            autofillAppInfo = appInfo,
            request = saveRequest,
            saveCallback = saveCallback,
        )

        // Verify
        verifyLogged("SAVE_PROMPT_DISABLED")
    }

    @Test
    fun `processSaveRequest should invoke empty callback when personal ownership applies`() {
        // Setup
        val saveCallback: SaveCallback = mockk {
            every { onSuccess() } just runs
        }
        val saveRequest: SaveRequest = mockk()
        val policies: List<Policy> = listOf(mockk())
        every { settingsRepository.isAutofillSavePromptDisabled } returns false
        every {
            policyManager.getActivePolicies(PolicyType.ORGANIZATION_DATA_OWNERSHIP)
        } returns policies

        // Test
        autofillProcessor.processSaveRequest(
            autofillAppInfo = appInfo,
            request = saveRequest,
            saveCallback = saveCallback,
        )

        // Verify
        verify(exactly = 1) {
            settingsRepository.isAutofillSavePromptDisabled
            policyManager.getActivePolicies(PolicyType.ORGANIZATION_DATA_OWNERSHIP)
            saveCallback.onSuccess()
        }
    }

    @Test
    fun `processSaveRequest should invoke empty callback when no fill contexts`() {
        // Setup
        val saveCallback: SaveCallback = mockk {
            every { onSuccess() } just runs
        }
        val saveRequest: SaveRequest = mockk {
            every { fillContexts } returns emptyList()
        }
        every { settingsRepository.isAutofillSavePromptDisabled } returns false
        every {
            policyManager.getActivePolicies(PolicyType.ORGANIZATION_DATA_OWNERSHIP)
        } returns emptyList()

        // Test
        autofillProcessor.processSaveRequest(
            autofillAppInfo = appInfo,
            request = saveRequest,
            saveCallback = saveCallback,
        )

        // Verify
        verify(exactly = 1) {
            settingsRepository.isAutofillSavePromptDisabled
            policyManager.getActivePolicies(PolicyType.ORGANIZATION_DATA_OWNERSHIP)
            saveCallback.onSuccess()
        }
    }

    @Test
    fun `processSaveRequest should log SAVE_NO_FILL_CONTEXT when no fill contexts`() {
        // Setup
        val saveCallback: SaveCallback = mockk {
            every { onSuccess() } just runs
        }
        val saveRequest: SaveRequest = mockk {
            every { fillContexts } returns emptyList()
        }
        every { settingsRepository.isAutofillSavePromptDisabled } returns false
        every {
            policyManager.getActivePolicies(PolicyType.ORGANIZATION_DATA_OWNERSHIP)
        } returns emptyList()

        // Test
        autofillProcessor.processSaveRequest(
            autofillAppInfo = appInfo,
            request = saveRequest,
            saveCallback = saveCallback,
        )

        // Verify
        verifyLogged("SAVE_NO_FILL_CONTEXT")
    }

    @Suppress("MaxLineLength")
    @Test
    fun `processSaveRequest should invoke intentSender callback when autofill enabled, has fill contexts, and parser returns Fillable`() {
        // Setup
        val intentSender: IntentSender = mockk()
        val saveCallback: SaveCallback = mockk {
            every { onSuccess(intentSender) } just runs
        }
        val assistStructure: AssistStructure = mockk()
        val fillContext: FillContext = mockk {
            every { structure } returns assistStructure
        }
        val saveRequest: SaveRequest = mockk {
            every { fillContexts } returns listOf(fillContext)
        }
        val autofillPartition: AutofillPartition = mockk()
        val autofillSaveItem: AutofillSaveItem = mockk()
        val autofillRequest: AutofillRequest.Fillable = mockk {
            every { packageName } returns PACKAGE_NAME
            every { partition } returns autofillPartition
            every { toAutofillSaveItem() } returns autofillSaveItem
        }
        every { settingsRepository.isAutofillSavePromptDisabled } returns false
        every {
            policyManager.getActivePolicies(PolicyType.ORGANIZATION_DATA_OWNERSHIP)
        } returns emptyList()
        every {
            parser.parse(
                autofillAppInfo = appInfo,
                assistStructure = assistStructure,
            )
        } returns autofillRequest
        every {
            createAutofillSavedItemIntentSender(
                autofillAppInfo = appInfo,
                autofillSaveItem = autofillSaveItem,
            )
        } returns intentSender

        // Test
        autofillProcessor.processSaveRequest(
            autofillAppInfo = appInfo,
            request = saveRequest,
            saveCallback = saveCallback,
        )

        // Verify
        verify(exactly = 1) {
            settingsRepository.isAutofillSavePromptDisabled
            policyManager.getActivePolicies(PolicyType.ORGANIZATION_DATA_OWNERSHIP)
            parser.parse(
                autofillAppInfo = appInfo,
                assistStructure = assistStructure,
            )
            createAutofillSavedItemIntentSender(
                autofillAppInfo = appInfo,
                autofillSaveItem = autofillSaveItem,
            )
            saveCallback.onSuccess(intentSender)
        }
    }

    @Suppress("MaxLineLength")
    @Test
    fun `processSaveRequest should use the username from an earlier fill context when the last one has only a password`() {
        // Setup: a login split over two screens. The username is on the first screen and only
        // the password is on the last, so the save needs both contexts.
        val intentSender: IntentSender = mockk()
        val saveCallback: SaveCallback = mockk {
            every { onSuccess(intentSender) } just runs
        }
        val usernameStructure: AssistStructure = mockk()
        val passwordStructure: AssistStructure = mockk()
        val saveRequest: SaveRequest = mockk {
            every { fillContexts } returns listOf(
                mockk<FillContext> { every { structure } returns usernameStructure },
                mockk<FillContext> { every { structure } returns passwordStructure },
            )
        }
        val usernameItem = AutofillSaveItem.Login(
            username = "user@example.com",
            password = null,
            uri = "androidapp://com.example",
        )
        val passwordItem = AutofillSaveItem.Login(
            username = null,
            password = "password",
            uri = "androidapp://com.example",
        )
        val expectedItem = passwordItem.copy(username = "user@example.com")
        every { settingsRepository.isAutofillSavePromptDisabled } returns false
        every {
            policyManager.getActivePolicies(PolicyType.ORGANIZATION_DATA_OWNERSHIP)
        } returns emptyList()
        every {
            parser.parse(autofillAppInfo = appInfo, assistStructure = usernameStructure)
        } returns mockk<AutofillRequest.Fillable> {
            every { toAutofillSaveItem() } returns usernameItem
        }
        every {
            parser.parse(autofillAppInfo = appInfo, assistStructure = passwordStructure)
        } returns mockk<AutofillRequest.Fillable> {
            every { toAutofillSaveItem() } returns passwordItem
        }
        every {
            createAutofillSavedItemIntentSender(
                autofillAppInfo = appInfo,
                autofillSaveItem = expectedItem,
            )
        } returns intentSender

        // Test
        autofillProcessor.processSaveRequest(
            autofillAppInfo = appInfo,
            request = saveRequest,
            saveCallback = saveCallback,
        )

        // Verify
        verify(exactly = 1) {
            createAutofillSavedItemIntentSender(
                autofillAppInfo = appInfo,
                autofillSaveItem = expectedItem,
            )
            saveCallback.onSuccess(intentSender)
        }
    }

    @Suppress("MaxLineLength")
    @Test
    fun `processSaveRequest should only use the last fill context when the improvements are disabled`() {
        // Setup: a login split over two screens. The username is on the first screen and only
        // the password is on the last, so the save needs both contexts.
        val intentSender: IntentSender = mockk()
        val saveCallback: SaveCallback = mockk {
            every { onSuccess(intentSender) } just runs
        }
        val usernameStructure: AssistStructure = mockk()
        val passwordStructure: AssistStructure = mockk()
        val saveRequest: SaveRequest = mockk {
            every { fillContexts } returns listOf(
                mockk<FillContext> { every { structure } returns usernameStructure },
                mockk<FillContext> { every { structure } returns passwordStructure },
            )
        }
        val passwordItem = AutofillSaveItem.Login(
            username = null,
            password = "password",
            uri = "androidapp://com.example",
        )
        val expectedItem = passwordItem
        every { featureFlagManager.getFeatureFlag(FlagKey.AutofillImprovements) } returns false
        every { settingsRepository.isAutofillSavePromptDisabled } returns false
        every {
            policyManager.getActivePolicies(PolicyType.ORGANIZATION_DATA_OWNERSHIP)
        } returns emptyList()
        every {
            parser.parse(autofillAppInfo = appInfo, assistStructure = passwordStructure)
        } returns mockk<AutofillRequest.Fillable> {
            every { toAutofillSaveItem() } returns passwordItem
        }
        every {
            createAutofillSavedItemIntentSender(
                autofillAppInfo = appInfo,
                autofillSaveItem = expectedItem,
            )
        } returns intentSender

        // Test
        autofillProcessor.processSaveRequest(
            autofillAppInfo = appInfo,
            request = saveRequest,
            saveCallback = saveCallback,
        )

        // Verify
        verify(exactly = 0) {
            parser.parse(autofillAppInfo = appInfo, assistStructure = usernameStructure)
        }
        verify(exactly = 1) {
            createAutofillSavedItemIntentSender(
                autofillAppInfo = appInfo,
                autofillSaveItem = expectedItem,
            )
            saveCallback.onSuccess(intentSender)
        }
    }

    @Suppress("MaxLineLength")
    @Test
    fun `processSaveRequest should invoke empty callback when the last fill context is a login with no password`() {
        // Setup: the flow stopped on the username screen, so there is no password to save
        val saveCallback: SaveCallback = mockk {
            every { onSuccess() } just runs
        }
        val assistStructure: AssistStructure = mockk()
        val saveRequest: SaveRequest = mockk {
            every { fillContexts } returns listOf(
                mockk<FillContext> { every { structure } returns assistStructure },
            )
        }
        val usernameOnlyItem = AutofillSaveItem.Login(
            username = "user@example.com",
            password = null,
            uri = "androidapp://com.example",
        )
        every { settingsRepository.isAutofillSavePromptDisabled } returns false
        every {
            policyManager.getActivePolicies(PolicyType.ORGANIZATION_DATA_OWNERSHIP)
        } returns emptyList()
        every {
            parser.parse(autofillAppInfo = appInfo, assistStructure = assistStructure)
        } returns mockk<AutofillRequest.Fillable> {
            every { toAutofillSaveItem() } returns usernameOnlyItem
        }

        // Test
        autofillProcessor.processSaveRequest(
            autofillAppInfo = appInfo,
            request = saveRequest,
            saveCallback = saveCallback,
        )

        // Verify
        verify(exactly = 1) { saveCallback.onSuccess() }
        verify(exactly = 0) {
            createAutofillSavedItemIntentSender(
                autofillAppInfo = any(),
                autofillSaveItem = any(),
            )
        }
    }

    @Suppress("MaxLineLength")
    @Test
    fun `processSaveRequest should invoke empty callback when the last fill context has nothing to save`() {
        // Setup: an earlier screen has a username, but the last screen has no item, so the last
        // screen decides that there is nothing to save
        val saveCallback: SaveCallback = mockk {
            every { onSuccess() } just runs
        }
        val usernameStructure: AssistStructure = mockk()
        val lastStructure: AssistStructure = mockk()
        val saveRequest: SaveRequest = mockk {
            every { fillContexts } returns listOf(
                mockk<FillContext> { every { structure } returns usernameStructure },
                mockk<FillContext> { every { structure } returns lastStructure },
            )
        }
        val usernameItem = AutofillSaveItem.Login(
            username = "user@example.com",
            password = null,
            uri = "androidapp://com.example",
        )
        every { settingsRepository.isAutofillSavePromptDisabled } returns false
        every {
            policyManager.getActivePolicies(PolicyType.ORGANIZATION_DATA_OWNERSHIP)
        } returns emptyList()
        every {
            parser.parse(autofillAppInfo = appInfo, assistStructure = usernameStructure)
        } returns mockk<AutofillRequest.Fillable> {
            every { toAutofillSaveItem() } returns usernameItem
        }
        every {
            parser.parse(autofillAppInfo = appInfo, assistStructure = lastStructure)
        } returns AutofillRequest.Unfillable

        // Test
        autofillProcessor.processSaveRequest(
            autofillAppInfo = appInfo,
            request = saveRequest,
            saveCallback = saveCallback,
        )

        // Verify
        verify(exactly = 1) { saveCallback.onSuccess() }
        verify(exactly = 0) {
            createAutofillSavedItemIntentSender(
                autofillAppInfo = any(),
                autofillSaveItem = any(),
            )
        }
    }

    @Suppress("MaxLineLength")
    @Test
    fun `processSaveRequest should invoke empty callback when autofill enabled, has fill contexts, and toAutofillSaveItem returns null`() {
        // Setup
        val saveCallback: SaveCallback = mockk {
            every { onSuccess() } just runs
        }
        val assistStructure: AssistStructure = mockk()
        val fillContext: FillContext = mockk {
            every { structure } returns assistStructure
        }
        val saveRequest: SaveRequest = mockk {
            every { fillContexts } returns listOf(fillContext)
        }
        val autofillPartition: AutofillPartition = AutofillPartition.Login(views = emptyList())
        val autofillRequest: AutofillRequest.Fillable = mockk {
            every { packageName } returns PACKAGE_NAME
            every { partition } returns autofillPartition
            every { toAutofillSaveItem() } returns null
        }
        every { settingsRepository.isAutofillSavePromptDisabled } returns false
        every {
            policyManager.getActivePolicies(PolicyType.ORGANIZATION_DATA_OWNERSHIP)
        } returns emptyList()
        every {
            parser.parse(
                autofillAppInfo = appInfo,
                assistStructure = assistStructure,
            )
        } returns autofillRequest

        // Test
        autofillProcessor.processSaveRequest(
            autofillAppInfo = appInfo,
            request = saveRequest,
            saveCallback = saveCallback,
        )

        // Verify
        verify(exactly = 1) {
            settingsRepository.isAutofillSavePromptDisabled
            policyManager.getActivePolicies(PolicyType.ORGANIZATION_DATA_OWNERSHIP)
            parser.parse(
                autofillAppInfo = appInfo,
                assistStructure = assistStructure,
            )
            saveCallback.onSuccess()
        }
        verify(exactly = 0) {
            createAutofillSavedItemIntentSender(any(), any())
        }
    }

    @Test
    fun `processSaveRequest should log NO_SAVE_ITEM when no save item`() {
        // Setup
        val saveCallback: SaveCallback = mockk {
            every { onSuccess() } just runs
        }
        val assistStructure: AssistStructure = mockk()
        val fillContext: FillContext = mockk {
            every { structure } returns assistStructure
        }
        val saveRequest: SaveRequest = mockk {
            every { fillContexts } returns listOf(fillContext)
        }
        val autofillPartition: AutofillPartition = AutofillPartition.Login(views = emptyList())
        val autofillRequest: AutofillRequest.Fillable = mockk {
            every { packageName } returns PACKAGE_NAME
            every { partition } returns autofillPartition
            every { toAutofillSaveItem() } returns null
        }
        every { settingsRepository.isAutofillSavePromptDisabled } returns false
        every {
            policyManager.getActivePolicies(PolicyType.ORGANIZATION_DATA_OWNERSHIP)
        } returns emptyList()
        every {
            parser.parse(
                autofillAppInfo = appInfo,
                assistStructure = assistStructure,
            )
        } returns autofillRequest

        // Test
        autofillProcessor.processSaveRequest(
            autofillAppInfo = appInfo,
            request = saveRequest,
            saveCallback = saveCallback,
        )

        // Verify
        verifyLogged("NO_SAVE_ITEM")
    }

    @Suppress("MaxLineLength")
    @Test
    fun `processSaveRequest should invoke empty callback when autofill enabled, has fill contexts, and parser returns Unfillable`() {
        // Setup
        val saveCallback: SaveCallback = mockk {
            every { onSuccess() } just runs
        }
        val assistStructure: AssistStructure = mockk()
        val fillContext: FillContext = mockk {
            every { structure } returns assistStructure
        }
        val saveRequest: SaveRequest = mockk {
            every { fillContexts } returns listOf(fillContext)
        }
        val autofillRequest = AutofillRequest.Unfillable
        every { settingsRepository.isAutofillSavePromptDisabled } returns false
        every {
            policyManager.getActivePolicies(PolicyType.ORGANIZATION_DATA_OWNERSHIP)
        } returns emptyList()
        every {
            parser.parse(
                autofillAppInfo = appInfo,
                assistStructure = assistStructure,
            )
        } returns autofillRequest

        // Test
        autofillProcessor.processSaveRequest(
            autofillAppInfo = appInfo,
            request = saveRequest,
            saveCallback = saveCallback,
        )

        // Verify
        verify(exactly = 1) {
            settingsRepository.isAutofillSavePromptDisabled
            policyManager.getActivePolicies(PolicyType.ORGANIZATION_DATA_OWNERSHIP)
            parser.parse(
                autofillAppInfo = appInfo,
                assistStructure = assistStructure,
            )
            saveCallback.onSuccess()
        }
    }

    @Suppress("MaxLineLength")
    @Test
    fun `processFillRequest should allow additional requests to be invoked after cancellation signal is triggered`() {
        // Setup
        val autofillPartition: AutofillPartition = mockk()
        val autofillRequest: AutofillRequest.Fillable = mockk {
            every { packageName } returns PACKAGE_NAME
            every { partition } returns autofillPartition
        }
        val fillRequest: FillRequest = mockk {
            every { id } returns 55
        }
        val saveInfo: SaveInfo = mockk()
        val filledData = FilledData(
            filledPartitions = listOf(mockk()),
            ignoreAutofillIds = emptyList(),
            originalPartition = mockk(),
            uri = null,
            vaultItemInlinePresentationSpec = null,
            isVaultLocked = false,
        )
        val fillResponse: FillResponse = mockk()
        val cancellationSignalListener = slot<CancellationSignal.OnCancelListener>()
        every {
            cancellationSignal.setOnCancelListener(capture(cancellationSignalListener))
        } just runs
        every {
            parser.parse(autofillAppInfo = appInfo, fillRequest = fillRequest)
        } returns autofillRequest
        coEvery { filledDataBuilder.build(autofillRequest = autofillRequest) } returns filledData
        every {
            saveInfoBuilder.build(
                autofillPartition = autofillPartition,
                fillRequest = fillRequest,
                packageName = PACKAGE_NAME,
            )
        } returns saveInfo
        every {
            fillResponseBuilder.build(
                autofillAppInfo = appInfo,
                filledData = filledData,
                saveInfo = saveInfo,
            )
        } returns fillResponse
        every { fillCallback.onSuccess(fillResponse) } just runs

        // Test
        autofillProcessor.processFillRequest(
            autofillAppInfo = appInfo,
            cancellationSignal = cancellationSignal,
            fillCallback = fillCallback,
            request = fillRequest,
        )

        // Cancel the job and validate that nothing runs
        cancellationSignalListener.captured.onCancel()
        testDispatcher.scheduler.runCurrent()
        verify(exactly = 1) {
            // These run as they are not part of the coroutine
            cancellationSignal.setOnCancelListener(any())
        }
        coVerify(exactly = 0) {
            parser.parse(autofillAppInfo = appInfo, fillRequest = fillRequest)
            filledDataBuilder.build(autofillRequest = autofillRequest)
        }
        verify(exactly = 0) {
            fillResponseBuilder.build(
                autofillAppInfo = appInfo,
                filledData = filledData,
                saveInfo = saveInfo,
            )
            fillCallback.onSuccess(fillResponse)
        }
        clearMocks(cancellationSignal, parser, answers = false)

        // Test again after cancelling
        autofillProcessor.processFillRequest(
            autofillAppInfo = appInfo,
            cancellationSignal = cancellationSignal,
            fillCallback = fillCallback,
            request = fillRequest,
        )

        testDispatcher.scheduler.runCurrent()

        // Verify
        verify(exactly = 1) {
            cancellationSignal.setOnCancelListener(any())
            parser.parse(autofillAppInfo = appInfo, fillRequest = fillRequest)
            fillResponseBuilder.build(
                autofillAppInfo = appInfo,
                filledData = filledData,
                saveInfo = saveInfo,
            )
            fillCallback.onSuccess(fillResponse)
        }
        coVerify(exactly = 1) {
            filledDataBuilder.build(autofillRequest = autofillRequest)
        }
    }

    @Suppress("MaxLineLength")
    @Test
    fun `processSaveRequest should invoke intentSender callback with the last fill context when the improvements are disabled`() {
        // Setup
        every { featureFlagManager.getFeatureFlag(FlagKey.AutofillImprovements) } returns false
        val intentSender: IntentSender = mockk()
        val saveCallback: SaveCallback = mockk {
            every { onSuccess(intentSender) } just runs
        }
        val assistStructure: AssistStructure = mockk()
        val fillContext: FillContext = mockk {
            every { structure } returns assistStructure
        }
        val saveRequest: SaveRequest = mockk {
            every { fillContexts } returns listOf(fillContext)
        }
        val autofillPartition: AutofillPartition = mockk()
        val autofillSaveItem: AutofillSaveItem = mockk()
        val autofillRequest: AutofillRequest.Fillable = mockk {
            every { packageName } returns PACKAGE_NAME
            every { partition } returns autofillPartition
            every { toAutofillSaveItem() } returns autofillSaveItem
        }
        every { settingsRepository.isAutofillSavePromptDisabled } returns false
        every {
            policyManager.getActivePolicies(PolicyType.ORGANIZATION_DATA_OWNERSHIP)
        } returns emptyList()
        every {
            parser.parse(
                autofillAppInfo = appInfo,
                assistStructure = assistStructure,
            )
        } returns autofillRequest
        every {
            createAutofillSavedItemIntentSender(
                autofillAppInfo = appInfo,
                autofillSaveItem = autofillSaveItem,
            )
        } returns intentSender

        // Test
        autofillProcessor.processSaveRequest(
            autofillAppInfo = appInfo,
            request = saveRequest,
            saveCallback = saveCallback,
        )

        // Verify
        verify(exactly = 1) {
            settingsRepository.isAutofillSavePromptDisabled
            policyManager.getActivePolicies(PolicyType.ORGANIZATION_DATA_OWNERSHIP)
            parser.parse(
                autofillAppInfo = appInfo,
                assistStructure = assistStructure,
            )
            createAutofillSavedItemIntentSender(
                autofillAppInfo = appInfo,
                autofillSaveItem = autofillSaveItem,
            )
            saveCallback.onSuccess(intentSender)
        }
    }

    @Suppress("MaxLineLength")
    @Test
    fun `processSaveRequest should invoke empty callback for an Unfillable last fill context when the improvements are disabled`() {
        // Setup
        every { featureFlagManager.getFeatureFlag(FlagKey.AutofillImprovements) } returns false
        val saveCallback: SaveCallback = mockk {
            every { onSuccess() } just runs
        }
        val assistStructure: AssistStructure = mockk()
        val fillContext: FillContext = mockk {
            every { structure } returns assistStructure
        }
        val saveRequest: SaveRequest = mockk {
            every { fillContexts } returns listOf(fillContext)
        }
        val autofillRequest = AutofillRequest.Unfillable
        every { settingsRepository.isAutofillSavePromptDisabled } returns false
        every {
            policyManager.getActivePolicies(PolicyType.ORGANIZATION_DATA_OWNERSHIP)
        } returns emptyList()
        every {
            parser.parse(
                autofillAppInfo = appInfo,
                assistStructure = assistStructure,
            )
        } returns autofillRequest

        // Test
        autofillProcessor.processSaveRequest(
            autofillAppInfo = appInfo,
            request = saveRequest,
            saveCallback = saveCallback,
        )

        // Verify
        verify(exactly = 1) {
            settingsRepository.isAutofillSavePromptDisabled
            policyManager.getActivePolicies(PolicyType.ORGANIZATION_DATA_OWNERSHIP)
            parser.parse(
                autofillAppInfo = appInfo,
                assistStructure = assistStructure,
            )
            saveCallback.onSuccess()
        }
    }

    @Suppress("MaxLineLength")
    @Test
    fun `processSaveRequest should log SAVE_NO_FILL_CONTEXT when no fill contexts and the improvements are disabled`() {
        // Setup
        every { featureFlagManager.getFeatureFlag(FlagKey.AutofillImprovements) } returns false
        val saveCallback: SaveCallback = mockk {
            every { onSuccess() } just runs
        }
        val saveRequest: SaveRequest = mockk {
            every { fillContexts } returns emptyList()
        }
        every { settingsRepository.isAutofillSavePromptDisabled } returns false
        every {
            policyManager.getActivePolicies(PolicyType.ORGANIZATION_DATA_OWNERSHIP)
        } returns emptyList()

        // Test
        autofillProcessor.processSaveRequest(
            autofillAppInfo = appInfo,
            request = saveRequest,
            saveCallback = saveCallback,
        )

        // Verify
        verifyLogged("SAVE_NO_FILL_CONTEXT")
    }

    @Suppress("MaxLineLength")
    @Test
    fun `processSaveRequest should log NO_SAVE_ITEM when no save item and the improvements are disabled`() {
        // Setup
        every { featureFlagManager.getFeatureFlag(FlagKey.AutofillImprovements) } returns false
        val saveCallback: SaveCallback = mockk {
            every { onSuccess() } just runs
        }
        val assistStructure: AssistStructure = mockk()
        val fillContext: FillContext = mockk {
            every { structure } returns assistStructure
        }
        val saveRequest: SaveRequest = mockk {
            every { fillContexts } returns listOf(fillContext)
        }
        val autofillPartition: AutofillPartition = AutofillPartition.Login(views = emptyList())
        val autofillRequest: AutofillRequest.Fillable = mockk {
            every { packageName } returns PACKAGE_NAME
            every { partition } returns autofillPartition
            every { toAutofillSaveItem() } returns null
        }
        every { settingsRepository.isAutofillSavePromptDisabled } returns false
        every {
            policyManager.getActivePolicies(PolicyType.ORGANIZATION_DATA_OWNERSHIP)
        } returns emptyList()
        every {
            parser.parse(
                autofillAppInfo = appInfo,
                assistStructure = assistStructure,
            )
        } returns autofillRequest

        // Test
        autofillProcessor.processSaveRequest(
            autofillAppInfo = appInfo,
            request = saveRequest,
            saveCallback = saveCallback,
        )

        // Verify
        verifyLogged("NO_SAVE_ITEM")
    }
}

private const val PACKAGE_NAME: String = "com.google"
