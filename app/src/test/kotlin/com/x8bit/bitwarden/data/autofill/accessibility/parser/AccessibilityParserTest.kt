package com.x8bit.bitwarden.data.autofill.accessibility.parser

import android.net.Uri
import android.os.Bundle
import android.view.accessibility.AccessibilityNodeInfo
import androidx.core.net.toUri
import com.bitwarden.ui.platform.base.BaseRobolectricTest
import com.x8bit.bitwarden.data.autofill.accessibility.manager.AccessibilityNodeInfoManager
import com.x8bit.bitwarden.data.autofill.accessibility.manager.AccessibilityNodeInfoManagerImpl
import com.x8bit.bitwarden.data.autofill.accessibility.model.Browser
import com.x8bit.bitwarden.data.autofill.accessibility.model.FillableFields
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class AccessibilityParserTest : BaseRobolectricTest() {

    private val accessibilityNodeInfoManager: AccessibilityNodeInfoManager = mockk()

    private val accessibilityParser: AccessibilityParser = AccessibilityParserImpl(
        accessibilityNodeInfoManager = accessibilityNodeInfoManager,
    )

    private val scopedParser: AccessibilityParser = AccessibilityParserImpl(
        accessibilityNodeInfoManager = AccessibilityNodeInfoManagerImpl(),
    )

    @Test
    fun `parseForFillableFields with no accessibility nodes should return empty data`() {
        val uri = mockk<Uri>()
        val rootNode = mockk<AccessibilityNodeInfo> {
            every { packageName } returns "com.example.app"
        }
        every {
            accessibilityNodeInfoManager.findAccessibilityNodeInfoList(
                rootNode = rootNode,
                predicate = any(),
            )
        } returns emptyList()
        every {
            accessibilityNodeInfoManager.findUsernameAccessibilityNodeInfo(
                uri = uri,
                allNodes = emptyList(),
                passwordNodes = emptyList(),
            )
        } returns null
        val expectedResult = FillableFields(
            usernameField = null,
            passwordFields = emptyList(),
        )

        val result = accessibilityParser.parseForFillableFields(
            rootNode = rootNode,
            uri = uri,
        )

        assertEquals(expectedResult, result)
    }

    @Suppress("MaxLineLength")
    @Test
    fun `parseForFillableFields with password fields should return no username field and all password fields`() {
        val uri = mockk<Uri>()
        val rootNode = mockk<AccessibilityNodeInfo> {
            every { packageName } returns "com.example.app"
        }
        val passwordField = mockk<AccessibilityNodeInfo> {
            every { isPassword } returns true
            every { isFocused } returns false
            every { extras } returns null
        }
        val allFields = listOf(passwordField, passwordField)
        every {
            accessibilityNodeInfoManager.findAccessibilityNodeInfoList(
                rootNode = rootNode,
                predicate = any(),
            )
        } returns allFields
        every {
            accessibilityNodeInfoManager.findUsernameAccessibilityNodeInfo(
                uri = uri,
                allNodes = allFields,
                passwordNodes = allFields,
            )
        } returns null
        val expectedResult = FillableFields(
            usernameField = null,
            passwordFields = allFields,
        )

        val result = accessibilityParser.parseForFillableFields(
            rootNode = rootNode,
            uri = uri,
        )

        assertEquals(expectedResult, result)
    }

    @Suppress("MaxLineLength")
    @Test
    fun `parseForFillableFields with password fields and username field should return username field and all password fields`() {
        val uri = mockk<Uri>()
        val rootNode = mockk<AccessibilityNodeInfo> {
            every { packageName } returns "com.example.app"
        }
        val usernameField = mockk<AccessibilityNodeInfo> {
            every { isPassword } returns false
            every { isFocused } returns false
            every { extras } returns null
        }
        val passwordField = mockk<AccessibilityNodeInfo> {
            every { isPassword } returns true
            every { isFocused } returns false
            every { extras } returns null
        }
        val allFields = listOf(usernameField, passwordField, passwordField)
        val passwordFields = listOf(passwordField, passwordField)
        every {
            accessibilityNodeInfoManager.findAccessibilityNodeInfoList(
                rootNode = rootNode,
                predicate = any(),
            )
        } returns allFields
        every {
            accessibilityNodeInfoManager.findUsernameAccessibilityNodeInfo(
                uri = uri,
                allNodes = allFields,
                passwordNodes = passwordFields,
            )
        } returns usernameField
        val expectedResult = FillableFields(
            usernameField = usernameField,
            passwordFields = passwordFields,
        )

        val result = accessibilityParser.parseForFillableFields(
            rootNode = rootNode,
            uri = uri,
        )

        assertEquals(expectedResult, result)
    }

    @Suppress("MaxLineLength")
    @Test
    fun `parseForFillableFields with focused Chromium field should only return fields from the top-level document`() {
        val email = CHROMIUM.field()
        val password = CHROMIUM.field(isPassword = true, isFocused = true)
        val root = browserRoot(
            urlBar(),
            CHROMIUM.document(CHROMIUM.iframe(), email, password, CHROMIUM.iframe()),
        )

        assertEquals(
            FillableFields(usernameField = email, passwordFields = listOf(password)),
            scopedParser.parseForFillableFields(rootNode = root, uri = WEB_URI),
        )
    }

    @Test
    fun `parseForFillableFields with focused Gecko field should only return the focused field`() {
        val username = GECKO.field(isFocused = true)
        val password = GECKO.field(isPassword = true, isFocused = true)
        val iframe = GECKO.iframe(frameRole = "custom", documentRole = "custom")

        assertEquals(
            FillableFields(usernameField = username, passwordFields = emptyList()),
            scopedParser.parseForFillableFields(
                rootNode = browserRoot(
                    GECKO.document(username, GECKO.field(isPassword = true), iframe),
                ),
                uri = WEB_URI,
            ),
        )
        assertEquals(
            FillableFields(usernameField = null, passwordFields = listOf(password)),
            scopedParser.parseForFillableFields(
                rootNode = browserRoot(
                    GECKO.document(GECKO.field(), password, iframe),
                ),
                uri = WEB_URI,
            ),
        )
    }

    @Suppress("MaxLineLength")
    @Test
    fun `parseForFillableFields with Chromium element with ARIA document role should return its fields`() {
        val email = CHROMIUM.field()
        val password = CHROMIUM.field(isPassword = true, isFocused = true)
        val root = browserRoot(
            CHROMIUM.document(CHROMIUM.element(email, password, role = "document")),
        )

        assertEquals(
            FillableFields(usernameField = email, passwordFields = listOf(password)),
            scopedParser.parseForFillableFields(rootNode = root, uri = WEB_URI),
        )
    }

    @Suppress("MaxLineLength")
    @Test
    fun `parseForFillableFields with focused username and no password field should return no fields`() {
        val root = browserRoot(
            urlBar(),
            CHROMIUM.document(CHROMIUM.field(isFocused = true), CHROMIUM.iframe()),
        )

        assertEquals(
            NO_FIELDS,
            scopedParser.parseForFillableFields(rootNode = root, uri = WEB_URI),
        )
    }

    @Suppress("MaxLineLength")
    @Test
    fun `parseForFillableFields with focused field in iframe should return embedded document reason`() {
        listOf(CHROMIUM, GECKO).forEach { engine ->
            val root = browserRoot(
                urlBar(),
                engine.document(
                    engine.field(),
                    engine.field(isPassword = true),
                    engine.iframe(isFocused = true),
                ),
            )

            assertEquals(
                EMBEDDED_FIELDS,
                scopedParser.parseForFillableFields(rootNode = root, uri = WEB_URI),
            )
        }
    }

    @Suppress("MaxLineLength")
    @Test
    fun `parseForFillableFields with custom iframe role should return fields from the top-level document`() {
        listOf(CHROMIUM, GECKO).forEach { engine ->
            val password = engine.field(isPassword = true, isFocused = true)
            val root = browserRoot(
                engine.document(password, engine.iframe(frameRole = "custom")),
            )

            assertEquals(
                FillableFields(usernameField = null, passwordFields = listOf(password)),
                scopedParser.parseForFillableFields(rootNode = root, uri = WEB_URI),
            )
        }
    }

    @Suppress("MaxLineLength")
    @Test
    fun `parseForFillableFields with focused iframe field in app should return embedded document reason`() {
        val root = node(
            node(className = EDIT_TEXT, isPassword = true),
            CHROMIUM.document(CHROMIUM.iframe(isFocused = true)),
            packageName = "com.example.app",
        )

        assertEquals(
            EMBEDDED_FIELDS,
            scopedParser.parseForFillableFields(rootNode = root, uri = WEB_URI),
        )
    }

    @Test
    fun `parseForFillableFields with native app should return native fields and no web fields`() {
        val username = node(className = EDIT_TEXT)
        val password = node(className = EDIT_TEXT, isPassword = true)
        val root = node(
            username,
            password,
            CHROMIUM.document(CHROMIUM.field(isPassword = true)),
            packageName = "com.example.app",
        )

        assertEquals(
            FillableFields(usernameField = username, passwordFields = listOf(password)),
            scopedParser.parseForFillableFields(rootNode = root, uri = WEB_URI),
        )
    }

    @Test
    fun `parseForFillableFields with multiple web views should only return focused one`() {
        val password = CHROMIUM.field(isPassword = true, isFocused = true)
        val root = node(
            CHROMIUM.document(CHROMIUM.field(isPassword = true)),
            CHROMIUM.document(password),
            packageName = "com.example.app",
        )

        assertEquals(
            FillableFields(usernameField = null, passwordFields = listOf(password)),
            scopedParser.parseForFillableFields(rootNode = root, uri = WEB_URI),
        )
    }

    @Test
    fun `parseForFillableFields with browser and no focused field should require focus`() {
        val root = browserRoot(
            urlBar(),
            CHROMIUM.document(CHROMIUM.field(), CHROMIUM.field(isPassword = true)),
        )

        assertEquals(
            FOCUS_REQUIRED_FIELDS,
            scopedParser.parseForFillableFields(rootNode = root, uri = WEB_URI),
        )
    }

    @Test
    fun `parseForFillableFields with focused url bar should require focus`() {
        val root = browserRoot(
            urlBar(isFocused = true),
            CHROMIUM.document(CHROMIUM.field(isPassword = true)),
        )

        assertEquals(
            FOCUS_REQUIRED_FIELDS,
            scopedParser.parseForFillableFields(rootNode = root, uri = WEB_URI),
        )
    }

    @Test
    fun `parseForFillableFields with focused web field and no document should return no fields`() {
        listOf(CHROMIUM, GECKO).forEach { engine ->
            val root = browserRoot(
                engine.field(),
                engine.field(isPassword = true, isFocused = true),
            )

            assertEquals(
                NO_FIELDS,
                scopedParser.parseForFillableFields(rootNode = root, uri = WEB_URI),
            )
        }
    }

    @Test
    fun `parseForFillableFields with multiple focused web fields should return no fields`() {
        val root = node(
            CHROMIUM.document(CHROMIUM.field(isPassword = true, isFocused = true)),
            CHROMIUM.document(CHROMIUM.field(isPassword = true, isFocused = true)),
            packageName = "com.example.app",
        )

        assertEquals(
            NO_FIELDS,
            scopedParser.parseForFillableFields(rootNode = root, uri = WEB_URI),
        )
    }

    @Test
    fun `parseForFillableFields with focused native and web fields should return native fields`() {
        val username = node(className = EDIT_TEXT)
        val password = node(className = EDIT_TEXT, isPassword = true, isFocused = true)
        val root = node(
            CHROMIUM.document(CHROMIUM.field(isPassword = true, isFocused = true)),
            username,
            password,
            packageName = "com.example.app",
        )

        assertEquals(
            FillableFields(usernameField = username, passwordFields = listOf(password)),
            scopedParser.parseForFillableFields(rootNode = root, uri = WEB_URI),
        )
    }

    @Test
    fun `parseForFillableFields with unfocused known username field should require focus`() {
        val root = browserRoot(
            urlBar(),
            CHROMIUM.document(CHROMIUM.field(viewId = "ap_email")),
        )

        assertEquals(
            FOCUS_REQUIRED_FIELDS,
            scopedParser.parseForFillableFields(
                rootNode = root,
                uri = "https://www.amazon.com/ap/signin".toUri(),
            ),
        )
    }

    @Test
    fun `parseForFillableFields with unfocused unknown text field should not require focus`() {
        val root = browserRoot(urlBar(), CHROMIUM.document(CHROMIUM.field()))

        assertEquals(
            NO_FIELDS,
            scopedParser.parseForFillableFields(rootNode = root, uri = WEB_URI),
        )
    }

    @Test
    fun `parseForFillableFields with unfocused Gecko text field should require focus`() {
        val root = browserRoot(urlBar(), GECKO.document(GECKO.field()))

        assertEquals(
            FOCUS_REQUIRED_FIELDS,
            scopedParser.parseForFillableFields(rootNode = root, uri = WEB_URI),
        )
    }

    @Suppress("MaxLineLength")
    @Test
    fun `parseForFillableFields with browser that does not expose roles should only return the focused field`() {
        val username = node(className = EDIT_TEXT, isFocused = true)
        val password = node(className = EDIT_TEXT, isPassword = true, isFocused = true)

        assertEquals(
            FillableFields(usernameField = username, passwordFields = emptyList()),
            scopedParser.parseForFillableFields(
                rootNode = browserRoot(
                    node(
                        username,
                        node(className = EDIT_TEXT, isPassword = true),
                        className = WEB_VIEW,
                    ),
                ),
                uri = WEB_URI,
            ),
        )
        assertEquals(
            FillableFields(usernameField = null, passwordFields = listOf(password)),
            scopedParser.parseForFillableFields(
                rootNode = browserRoot(
                    node(
                        node(className = EDIT_TEXT),
                        password,
                        node(className = EDIT_TEXT, isPassword = true),
                        className = WEB_VIEW,
                    ),
                ),
                uri = WEB_URI,
            ),
        )
    }

    @Suppress("MaxLineLength")
    @Test
    fun `parseForUriOrPackageName should return the package name as a URI when not a supported browser`() {
        val testPackageName = "testPackageName"
        val rootNode = mockk<AccessibilityNodeInfo> {
            every { packageName } returns testPackageName
        }
        val expectedResult = "androidapp://$testPackageName".toUri()

        val result = accessibilityParser.parseForUriOrPackageName(rootNode = rootNode)

        assertEquals(expectedResult, result)
    }

    @Suppress("MaxLineLength")
    @Test
    fun `parseForUriOrPackageName should return null when package is a supported browser and URL bar is not found`() {
        val testPackageName = "com.android.chrome"
        val testBrowser = Browser(packageName = testPackageName, urlFieldId = "url_bar")
        val rootNode = mockk<AccessibilityNodeInfo> {
            every { packageName } returns testPackageName
            every {
                findAccessibilityNodeInfosByViewId(
                    "$testPackageName:id/${testBrowser.possibleUrlFieldIds.first()}",
                )
            } returns emptyList()
        }

        val result = accessibilityParser.parseForUriOrPackageName(rootNode = rootNode)

        assertNull(result)
    }

    @Suppress("MaxLineLength")
    @Test
    fun `parseForUriOrPackageName should return null when URL bar node has no text or content description`() {
        val testPackageName = "com.android.chrome"
        val testBrowser = Browser(packageName = testPackageName, urlFieldId = "url_bar")
        val emptyNode = mockk<AccessibilityNodeInfo> {
            every { text } returns null
            every { contentDescription } returns null
        }
        val rootNode = mockk<AccessibilityNodeInfo> {
            every { packageName } returns testPackageName
            every {
                findAccessibilityNodeInfosByViewId(
                    "$testPackageName:id/${testBrowser.possibleUrlFieldIds.first()}",
                )
            } returns listOf(emptyNode)
        }

        val result = accessibilityParser.parseForUriOrPackageName(rootNode = rootNode)

        assertNull(result)
    }

    @Test
    fun `parseForUriOrPackageName should not use semantic lookup when standard lookup succeeds`() {
        val firefoxPackage = "org.mozilla.firefox"
        val url = "https://www.reddit.com"
        val urlNode = mockk<AccessibilityNodeInfo> {
            every { text } returns url
        }
        val rootNode = mockk<AccessibilityNodeInfo> {
            every { packageName } returns firefoxPackage
            every { findAccessibilityNodeInfosByViewId(any()) } returns emptyList()
            every {
                findAccessibilityNodeInfosByViewId(
                    "$firefoxPackage:id/mozac_browser_toolbar_url_view",
                )
            } returns listOf(urlNode)
        }

        val result = accessibilityParser.parseForUriOrPackageName(rootNode = rootNode)

        assertEquals(url.toUri(), result)
        verify(exactly = 0) {
            accessibilityNodeInfoManager.findAccessibilityNodeInfoList(
                rootNode = any(),
                predicate = any(),
            )
        }
    }

    @Suppress("MaxLineLength")
    @Test
    fun `parseForUriOrPackageName should return null when package is a supported browser with semantic ids and no URL bar is found`() {
        val firefoxPackage = "org.mozilla.firefox"
        val rootNode = mockk<AccessibilityNodeInfo> {
            every { packageName } returns firefoxPackage
            every { findAccessibilityNodeInfosByViewId(any()) } returns emptyList()
        }
        every {
            accessibilityNodeInfoManager.findAccessibilityNodeInfoList(
                rootNode = rootNode,
                predicate = any(),
            )
        } returns emptyList()

        val result = accessibilityParser.parseForUriOrPackageName(rootNode = rootNode)

        assertNull(result)
    }

    @Suppress("MaxLineLength")
    @Test
    fun `parseForUriOrPackageName should return the site url from content description when URL bar is found via semantic id`() {
        val firefoxPackage = "org.mozilla.firefox"
        val contentDesc = " www.reddit.com. Search or enter address"
        val urlNode = mockk<AccessibilityNodeInfo> {
            every { text } returns null
            every { contentDescription } returns contentDesc
        }
        val rootNode = mockk<AccessibilityNodeInfo> {
            every { packageName } returns firefoxPackage
            every { findAccessibilityNodeInfosByViewId(any()) } returns emptyList()
        }
        every {
            accessibilityNodeInfoManager.findAccessibilityNodeInfoList(
                rootNode = rootNode,
                predicate = any(),
            )
        } returns listOf(urlNode)
        val expectedResult = Uri.parse("https://www.reddit.com")

        val result = accessibilityParser.parseForUriOrPackageName(rootNode = rootNode)

        assertEquals(expectedResult, result)
    }

    @Suppress("MaxLineLength")
    @Test
    fun `parseForUriOrPackageName should return the site url un-augmented with https protocol as a URI when package is a supported browser and URL is found`() {
        val testPackageName = "com.android.chrome"
        val testBrowser = Browser(packageName = testPackageName, urlFieldId = "url_bar")
        val url = "https://www.google.com"
        val urlNode = mockk<AccessibilityNodeInfo> {
            every { text } returns url
        }
        val rootNode = mockk<AccessibilityNodeInfo> {
            every { packageName } returns testPackageName
            every {
                findAccessibilityNodeInfosByViewId(
                    "$testPackageName:id/${testBrowser.possibleUrlFieldIds.first()}",
                )
            } returns listOf(urlNode)
        }
        val expectedResult = url.toUri()

        val result = accessibilityParser.parseForUriOrPackageName(rootNode = rootNode)

        assertEquals(expectedResult, result)
    }

    @Suppress("MaxLineLength")
    @Test
    fun `parseForUriOrPackageName should return the site url un-augmented with http protocol as a URI when package is a supported browser and URL is found`() {
        val testPackageName = "com.android.chrome"
        val testBrowser = Browser(packageName = testPackageName, urlFieldId = "url_bar")
        val url = "http://www.google.com"
        val urlNode = mockk<AccessibilityNodeInfo> {
            every { text } returns url
        }
        val rootNode = mockk<AccessibilityNodeInfo> {
            every { packageName } returns testPackageName
            every {
                findAccessibilityNodeInfosByViewId(
                    "$testPackageName:id/${testBrowser.possibleUrlFieldIds.first()}",
                )
            } returns listOf(urlNode)
        }
        val expectedResult = url.toUri()

        val result = accessibilityParser.parseForUriOrPackageName(rootNode = rootNode)

        assertEquals(expectedResult, result)
    }

    @Suppress("MaxLineLength")
    @Test
    fun `parseForUriOrPackageName should return the site url augmented with https protocol as a URI when package is a supported browser and URL is found`() {
        val testPackageName = "com.android.chrome"
        val testBrowser = Browser(packageName = testPackageName, urlFieldId = "url_bar")
        val url = "www.google.com"
        val urlNode = mockk<AccessibilityNodeInfo> {
            every { text } returns url
        }
        val rootNode = mockk<AccessibilityNodeInfo> {
            every { packageName } returns testPackageName
            every {
                findAccessibilityNodeInfosByViewId(
                    "$testPackageName:id/${testBrowser.possibleUrlFieldIds.first()}",
                )
            } returns listOf(urlNode)
        }
        val expectedResult = "https://$url".toUri()

        val result = accessibilityParser.parseForUriOrPackageName(rootNode = rootNode)

        assertEquals(expectedResult, result)
    }
}

private const val EDIT_TEXT: String = "android.widget.EditText"
private const val WEB_VIEW: String = "android.webkit.WebView"
private val WEB_URI: Uri = "https://www.example.com/login".toUri()
private val NO_FIELDS: FillableFields = FillableFields(
    usernameField = null,
    passwordFields = emptyList(),
)
private val EMBEDDED_FIELDS: FillableFields = NO_FIELDS.copy(
    unfillableReason = FillableFields.UnfillableReason.EMBEDDED_DOCUMENT,
)
private val FOCUS_REQUIRED_FIELDS: FillableFields = NO_FIELDS.copy(
    unfillableReason = FillableFields.UnfillableReason.FOCUS_REQUIRED,
)

private val CHROMIUM: WebEngine = WebEngine(
    roleKey = "AccessibilityNodeInfo.chromeRole",
    frameRole = "iframe",
    documentRole = "rootWebArea",
    topLevelDocumentRole = "rootWebArea",
)
private val GECKO: WebEngine = WebEngine(
    roleKey = "AccessibilityNodeInfo.geckoRole",
    frameRole = "internal frame",
    documentRole = "document",
    topLevelDocumentRole = null,
)

/**
 * Creates nodes in the same way that a browser engine exposes them.
 */
private class WebEngine(
    private val roleKey: String,
    private val frameRole: String,
    private val documentRole: String,
    private val topLevelDocumentRole: String?,
) {
    fun field(
        isPassword: Boolean = false,
        isFocused: Boolean = false,
        viewId: String? = null,
    ): AccessibilityNodeInfo = node(
        className = EDIT_TEXT,
        viewId = viewId,
        role = "textField",
        roleKey = roleKey,
        isPassword = isPassword,
        isFocused = isFocused,
    )

    fun element(
        vararg children: AccessibilityNodeInfo,
        role: String,
    ): AccessibilityNodeInfo = node(*children, role = role, roleKey = roleKey)

    fun document(vararg children: AccessibilityNodeInfo): AccessibilityNodeInfo = node(
        *children,
        className = WEB_VIEW,
        role = topLevelDocumentRole,
        roleKey = roleKey,
    )

    fun iframe(
        isFocused: Boolean = false,
        frameRole: String = this.frameRole,
        documentRole: String = this.documentRole,
    ): AccessibilityNodeInfo = node(
        node(
            field(),
            field(isPassword = true, isFocused = isFocused),
            role = documentRole,
            roleKey = roleKey,
        ),
        role = frameRole,
        roleKey = roleKey,
    )
}

private fun browserRoot(vararg children: AccessibilityNodeInfo): AccessibilityNodeInfo =
    node(*children, packageName = "com.android.chrome")

private fun urlBar(isFocused: Boolean = false): AccessibilityNodeInfo =
    node(className = EDIT_TEXT, isFocused = isFocused)

@Suppress("LongParameterList")
private fun node(
    vararg children: AccessibilityNodeInfo,
    className: String = "android.view.View",
    role: String? = null,
    roleKey: String? = null,
    isPassword: Boolean = false,
    isFocused: Boolean = false,
    packageName: String? = null,
    viewId: String? = null,
): AccessibilityNodeInfo {
    val node = mockk<AccessibilityNodeInfo> {
        every { this@mockk.className } returns className
        every { this@mockk.extras } returns Bundle().apply { putCharSequence(roleKey, role) }
        every { this@mockk.isPassword } returns isPassword
        every { this@mockk.isFocused } returns isFocused
        every { this@mockk.packageName } returns packageName
        every { this@mockk.viewIdResourceName } returns viewId
        every { this@mockk.parent } returns null
        every { this@mockk.childCount } returns children.size
        every { this@mockk.getChild(any()) } answers { children[firstArg()] }
    }
    children.forEach { every { it.parent } returns node }
    return node
}
