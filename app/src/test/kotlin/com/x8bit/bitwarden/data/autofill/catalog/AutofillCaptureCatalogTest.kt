package com.x8bit.bitwarden.data.autofill.catalog

import android.service.autofill.FillContext
import android.service.autofill.FillRequest
import com.bitwarden.core.data.manager.model.FlagKey
import com.x8bit.bitwarden.data.autofill.capture.model.AutofillCaptureType
import com.x8bit.bitwarden.data.autofill.capture.model.CapturedAutofillView
import com.x8bit.bitwarden.data.autofill.capture.model.CapturedParserResult
import com.x8bit.bitwarden.data.autofill.capture.util.toCapturedParserResult
import com.x8bit.bitwarden.data.autofill.manager.FillAssistManager
import com.x8bit.bitwarden.data.autofill.model.AutofillAppInfo
import com.x8bit.bitwarden.data.autofill.parser.AutofillParserImpl
import com.x8bit.bitwarden.data.platform.manager.FeatureFlagManager
import com.x8bit.bitwarden.data.platform.repository.SettingsRepository
import io.mockk.every
import io.mockk.mockk
import org.junit.jupiter.api.Assertions.assertAll
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Assertions.fail
import org.junit.jupiter.api.DynamicTest
import org.junit.jupiter.api.DynamicTest.dynamicTest
import org.junit.jupiter.api.TestFactory

/**
 * Replays every capture in the autofill catalog (`src/test/resources/autofill/catalog`) through
 * the real [AutofillParserImpl] and checks the result matches the fixture's `expectedResult`.
 * `recordedResult` (what the parser returned on the device) is a record only and is never checked.
 *
 * A capture with a `knownIssue` fails like any other until the parser is fixed. Its description
 * is included in the failure message.
 *
 * Fill Assist targeting rules and inline suggestions are turned off, so only the parser's own
 * heuristics are tested. The parser feature flags come from each capture's metadata, with the
 * fixture's `featureFlagOverrides` applied on top.
 */
class AutofillCaptureCatalogTest {

    @TestFactory
    fun `parser result should match each catalog capture`(): List<DynamicTest> {
        val fixtures = loadAutofillCaptureFixtures()
        assertTrue(fixtures.isNotEmpty(), "The autofill catalog has no captures")
        return fixtures.map { fixture ->
            dynamicTest(fixture.name) {
                val parser = createParser(featureFlags = fixture.featureFlags)
                val autofillAppInfo = AutofillAppInfo(
                    context = mockk(),
                    packageName = BITWARDEN_PACKAGE_NAME,
                    sdkInt = fixture.capture.metadata.sdkInt,
                )

                val autofillRequest = when (fixture.capture.metadata.requestType) {
                    AutofillCaptureType.FILL -> {
                        val fillContext: FillContext = mockk {
                            every { structure } returns fixture.assistStructure
                        }
                        val fillRequest: FillRequest = mockk {
                            every { id } returns FILL_REQUEST_ID
                            every { fillContexts } returns listOf(fillContext)
                        }
                        parser.parse(autofillAppInfo = autofillAppInfo, fillRequest = fillRequest)
                    }

                    AutofillCaptureType.SAVE -> {
                        parser.parse(
                            autofillAppInfo = autofillAppInfo,
                            assistStructure = fixture.assistStructure,
                        )
                    }
                }

                val actual = autofillRequest.toCapturedParserResult(
                    nodeIdsByAutofillId = fixture.nodeIdsByAutofillId,
                )
                val expectedResult = fixture.expectedResult
                    ?: fail<CapturedParserResult>(
                        "${fixture.name} has no \"expectedResult\". Review \"recordedResult\", " +
                            "then copy it into \"expectedResult\" (corrected if it's wrong).",
                    )
                assertParserResult(
                    expected = expectedResult,
                    actual = actual,
                    knownIssue = fixture.knownIssue,
                )
            }
        }
    }

    /**
     * Compares parser results field by field, so a failure names the field that changed instead of
     * printing both results on one line. Every differing field is reported, not just the first.
     */
    private fun assertParserResult(
        expected: CapturedParserResult,
        actual: CapturedParserResult,
        knownIssue: String?,
    ) {
        if (expected !is CapturedParserResult.Fillable || actual !is CapturedParserResult.Fillable) {
            assertEquals(
                expected.describe(),
                actual.describe(),
                listOfNotNull(knownIssue?.let { "Known issue: $it" }, "Parser result type changed")
                    .joinToString(separator = "\n"),
            )
            return
        }
        assertAll(
            knownIssue?.let { "Known issue: $it" },
            { assertEquals(expected.partition, actual.partition, "Partition changed") },
            { assertEquals(expected.packageName, actual.packageName, "Package name changed") },
            { assertEquals(expected.uri, actual.uri, "URI changed") },
            {
                assertEquals(
                    expected.views.describe(),
                    actual.views.describe(),
                    "Partition views changed",
                )
            },
            {
                val missing = expected.ignoredNodeIds - actual.ignoredNodeIds.toSet()
                val extra = actual.ignoredNodeIds - expected.ignoredNodeIds.toSet()
                assertTrue(
                    missing.isEmpty() && extra.isEmpty(),
                    "Ignored node ids changed: no longer ignored=$missing, newly ignored=$extra",
                )
            },
        )
    }

    private fun CapturedParserResult.describe(): String =
        when (this) {
            CapturedParserResult.Unfillable -> "Unfillable"
            is CapturedParserResult.Fillable -> "Fillable($partition)"
        }

    /**
     * One line per view, so a failure diff lines up view by view.
     */
    private fun List<CapturedAutofillView>.describe(): String =
        joinToString(separator = "\n", prefix = "\n") { view ->
            val focused = if (view.isFocused) " (focused)" else ""
            "  node ${view.nodeId}: ${view.type}$focused ${view.website.orEmpty()}".trimEnd()
        }

    private fun createParser(featureFlags: Map<String, Boolean>): AutofillParserImpl {
        val featureFlagManager: FeatureFlagManager = mockk {
            every { getFeatureFlag(FlagKey.IdentityAutofill) } returns featureFlags.valueOf(
                FlagKey.IdentityAutofill,
            )
            every { getFeatureFlag(FlagKey.FillAssistTargetingRules) } returns featureFlags.valueOf(
                FlagKey.FillAssistTargetingRules,
            )
            every { getFeatureFlag(FlagKey.AutofillImprovements) } returns featureFlags.valueOf(
                FlagKey.AutofillImprovements,
            )
        }
        val settingsRepository: SettingsRepository = mockk {
            every { blockedAutofillUris } returns emptyList()
            every { isFillAssistEnabled } returns false
            every { isInlineAutofillEnabled } returns false
        }
        val fillAssistManager: FillAssistManager = mockk()
        return AutofillParserImpl(
            settingsRepository = settingsRepository,
            fillAssistManager = fillAssistManager,
            featureFlagManager = featureFlagManager,
        )
    }

    private fun Map<String, Boolean>.valueOf(flagKey: FlagKey<Boolean>): Boolean =
        this[flagKey.keyName] ?: flagKey.defaultValue
}

private const val BITWARDEN_PACKAGE_NAME: String = "com.x8bit.bitwarden.dev"
private const val FILL_REQUEST_ID: Int = 1
