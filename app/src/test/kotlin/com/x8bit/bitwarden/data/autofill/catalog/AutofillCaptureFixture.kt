package com.x8bit.bitwarden.data.autofill.catalog

import android.app.assist.AssistStructure
import android.view.ViewStructure
import android.view.autofill.AutofillId
import com.bitwarden.core.di.CoreModule
import com.x8bit.bitwarden.data.autofill.capture.model.AutofillCapture
import com.x8bit.bitwarden.data.autofill.capture.model.CapturedHtmlInfo
import com.x8bit.bitwarden.data.autofill.capture.model.CapturedParserResult
import com.x8bit.bitwarden.data.autofill.capture.model.CapturedViewNode
import com.x8bit.bitwarden.data.autofill.capture.model.CapturedWindowNode
import com.x8bit.bitwarden.data.autofill.capture.util.toVisibilityValue
import io.mockk.every
import io.mockk.mockk
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import java.io.File

/**
 * The test resources folder that holds the autofill capture catalog.
 */
private const val CATALOG_RESOURCE_PATH: String = "autofill/catalog"

/**
 * Optional, hand-written fields a reviewer can add to a capture file. They are only read by tests,
 * so the app's capture format stays unchanged.
 *
 * @property expectedResult The result the parser should produce, and the only result the test
 * checks. Copied from `recordedResult` when the capture is reviewed, then corrected by hand if the
 * parser got it wrong.
 * @property knownIssue A short description of a known parser bug this capture shows. It is
 * included in the failure message; the test still fails until the bug is fixed.
 * @property featureFlagOverrides Feature flag values (by key name) to replay the capture with,
 * applied on top of the flags recorded in its metadata. Lets one capture be tested again with a
 * flag on, in its own file, without changing what was recorded.
 */
@Serializable
private data class CatalogAnnotations(
    @SerialName("expectedResult")
    val expectedResult: CapturedParserResult? = null,

    @SerialName("knownIssue")
    val knownIssue: String? = null,

    @SerialName("featureFlagOverrides")
    val featureFlagOverrides: Map<String, Boolean> = emptyMap(),
)

/**
 * A capture loaded from the catalog, rebuilt as a mocked [AssistStructure] that behaves like the
 * one the OS originally sent.
 *
 * @property name The fixture path relative to the catalog folder, used as the test name.
 * @property capture The decoded capture.
 * @property expectedResult The fixture's `expectedResult`, or null if it has none yet.
 * @property knownIssue The description of a known parser bug this capture shows, if any.
 * @property featureFlags The feature flags to replay the capture with: the recorded flags, with
 * the fixture's `featureFlagOverrides` applied on top.
 * @property assistStructure The mocked structure to feed to the parser.
 * @property nodeIdsByAutofillId Maps each mocked [AutofillId] back to its capture node id, so the
 * parser's output can be compared with the capture's.
 */
data class AutofillCaptureFixture(
    val name: String,
    val capture: AutofillCapture,
    val expectedResult: CapturedParserResult?,
    val knownIssue: String?,
    val featureFlags: Map<String, Boolean>,
    val assistStructure: AssistStructure,
    val nodeIdsByAutofillId: Map<AutofillId, Int>,
)

/**
 * Loads every capture in the catalog, sorted by path.
 */
fun loadAutofillCaptureFixtures(): List<AutofillCaptureFixture> {
    val catalogDirectory = requireNotNull(
        AutofillCaptureFixture::class.java.classLoader?.getResource(CATALOG_RESOURCE_PATH),
    ) { "Missing test resources folder: $CATALOG_RESOURCE_PATH" }
        .let { File(it.toURI()) }
    val json = CoreModule.createJson()
    return catalogDirectory
        .walkTopDown()
        .filter { it.isFile && it.extension == "json" }
        .sortedBy { it.path }
        .map { file ->
            val text = file.readText()
            createFixture(
                name = file.relativeTo(catalogDirectory).path,
                capture = json.decodeFromString(AutofillCapture.serializer(), text),
                annotations = json.decodeFromString(CatalogAnnotations.serializer(), text),
            )
        }
        .toList()
}

private fun createFixture(
    name: String,
    capture: AutofillCapture,
    annotations: CatalogAnnotations,
): AutofillCaptureFixture {
    // Nodes that shared an AutofillId on the device must share one mocked id here too.
    val autofillIdsByCapturedId = mutableMapOf<String, AutofillId>()
    val nodeIdsByAutofillId = mutableMapOf<AutofillId, Int>()

    fun CapturedViewNode.toMockViewNode(): AssistStructure.ViewNode {
        val mockAutofillId = autofillId?.let { capturedId ->
            autofillIdsByCapturedId.getOrPut(capturedId) { mockk(name = "AutofillId($capturedId)") }
        }
        mockAutofillId?.let { nodeIdsByAutofillId.putIfAbsent(it, nodeId) }
        val mockChildren = children.map { it.toMockViewNode() }
        val node = this
        return mockk(name = "ViewNode($nodeId)") {
            every { autofillId } returns mockAutofillId
            every { autofillHints } returns node.autofillHints?.toTypedArray()
            every { autofillType } returns node.autofillType
            every { autofillOptions } returns node.autofillOptions?.toTypedArray<CharSequence>()
            // Captures never hold field values.
            every { autofillValue } returns null
            every { text } returns null
            every { className } returns node.className
            every { idEntry } returns node.idEntry
            every { idPackage } returns node.idPackage
            every { hint } returns node.hint
            every { contentDescription } returns node.contentDescription
            every { inputType } returns node.inputType
            every { isFocused } returns node.isFocused
            // Older captures did not record these, so they default to a visible, enabled view.
            every { visibility } returns node.visibility.toVisibilityValue()
            every { alpha } returns (node.alpha ?: 1f)
            every { isEnabled } returns (node.isEnabled ?: true)
            every { webDomain } returns node.webDomain
            every { webScheme } returns node.webScheme
            every { htmlInfo } returns node.htmlInfo?.toMockHtmlInfo()
            every { childCount } returns mockChildren.size
            mockChildren.forEachIndexed { index, child ->
                every { getChildAt(index) } returns child
            }
        }
    }

    fun CapturedWindowNode.toMockWindowNode(): AssistStructure.WindowNode {
        val mockRoot = root?.toMockViewNode()
        val window = this
        return mockk {
            every { rootViewNode } returns mockRoot
            every { title } returns window.title
            every { displayId } returns window.displayId
        }
    }

    val mockWindows = capture.windows.map { it.toMockWindowNode() }
    val assistStructure: AssistStructure = mockk(name = "AssistStructure($name)") {
        every { windowNodeCount } returns mockWindows.size
        mockWindows.forEachIndexed { index, window ->
            every { getWindowNodeAt(index) } returns window
        }
    }
    return AutofillCaptureFixture(
        name = name,
        capture = capture,
        expectedResult = annotations.expectedResult,
        knownIssue = annotations.knownIssue,
        featureFlags = capture.metadata.featureFlags + annotations.featureFlagOverrides,
        assistStructure = assistStructure,
        nodeIdsByAutofillId = nodeIdsByAutofillId,
    )
}

private fun CapturedHtmlInfo.toMockHtmlInfo(): ViewStructure.HtmlInfo {
    val info = this
    val mockAttributes = attributes.map { createAndroidPair(first = it.name, second = it.value) }
    return mockk {
        every { tag } returns info.tag
        every { attributes } returns mockAttributes
    }
}

/**
 * Creates a real [android.util.Pair]. In JVM unit tests the Android stub constructor does not set
 * `first` and `second`, and they are fields rather than methods so MockK cannot stub them. They
 * are set through reflection instead.
 */
private fun createAndroidPair(
    first: String,
    second: String?,
): android.util.Pair<String, String> {
    val pair = android.util.Pair<String, String>(first, second)
    listOf("first" to first, "second" to second).forEach { (fieldName, value) ->
        android.util.Pair::class.java.getField(fieldName).apply {
            isAccessible = true
            set(pair, value)
        }
    }
    return pair
}
