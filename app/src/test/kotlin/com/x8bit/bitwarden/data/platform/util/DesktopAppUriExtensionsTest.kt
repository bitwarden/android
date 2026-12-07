package com.x8bit.bitwarden.data.platform.util

import com.bitwarden.ui.platform.base.BaseRobolectricTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Base64

class DesktopAppUriExtensionsTest : BaseRobolectricTest() {

    @Test
    fun `isDesktopAppUri should return true for desktop app URIs ignoring case and whitespace`() {
        listOf(
            "desktopapp://autotype?version=1.0.0",
            "desktopapp://",
        )
            .forEach { assertTrue(it.isDesktopAppUri()) }
    }

    @Test
    fun `isDesktopAppUri should return false for non desktop app URIs`() {
        listOf(
            null,
            "",
            "https://www.example.com",
            "androidapp://com.example",
            "desktopapp:/missing-slash",
            "www.desktopapp://example.com",
            "DesktopApp://anything",
            "  desktopapp://anything  ",
        )
            .forEach { assertFalse(it.isDesktopAppUri()) }
    }

    @Test
    fun `getDesktopAutotypePairingAppNameOrNull should return the app name for a valid pairing`() {
        assertEquals("Notepad", createPairingUri().getDesktopAutotypePairingAppNameOrNull())
    }

    @Test
    fun `getDesktopAutotypePairingAppNameOrNull should support any 1 x y version and schema`() {
        val uri = createPairingUri(
            version = "1.12.34",
            json = createPairingJson(minor = "7", patch = "8"),
        )
        assertEquals("Notepad", uri.getDesktopAutotypePairingAppNameOrNull())
    }

    @Test
    fun `getDesktopAutotypePairingAppNameOrNull should ignore unknown params and properties`() {
        val json = """
            {
              "metadata": {
                "schemaVersion": { "major": 1, "minor": 1, "patch": 0, "extra": true },
                "pairingTimestamp": 1700000000,
                "extra": "value"
              },
              "appData": {
                "name": "Notepad",
                "normalizedPath": "C:\\Windows\\notepad.exe",
                "extra": [1, 2, 3]
              },
              "clientData": { "packagingType": "some-future-type" },
              "extra": { "nested": null }
            }
        """.trimIndent()
        val uri = createPairingUri(json = json) + "&future=param&other"
        assertEquals("Notepad", uri.getDesktopAutotypePairingAppNameOrNull())
    }

    @Test
    fun `getDesktopAutotypePairingAppNameOrNull should accept integers written with a fraction`() {
        val uri = createPairingUri(
            json = createPairingJson(major = "1.0", timestamp = "1.7e9"),
        )
        assertEquals("Notepad", uri.getDesktopAutotypePairingAppNameOrNull())
    }

    @Test
    fun `getDesktopAutotypePairingAppNameOrNull should accept padded base64url data`() {
        val data = Base64
            .getUrlEncoder()
            .encodeToString(createPairingJson().toByteArray(Charsets.UTF_8))
        val uri = "desktopapp://autotype?version=1.0.0&data=$data"
        assertEquals("Notepad", uri.getDesktopAutotypePairingAppNameOrNull())
    }

    @Test
    fun `getDesktopAutotypePairingAppNameOrNull should use the first version and data params`() {
        val validData = createPairingJson().toBase64Url()
        val invalidData = "invalid"
        assertEquals(
            "Notepad",
            "desktopapp://autotype?version=1.0.0&data=$validData&version=2.0.0&data=$invalidData"
                .getDesktopAutotypePairingAppNameOrNull(),
        )
        assertNull(
            "desktopapp://autotype?version=2.0.0&data=$validData&version=1.0.0"
                .getDesktopAutotypePairingAppNameOrNull(),
        )
        assertNull(
            "desktopapp://autotype?version=1.0.0&data=$invalidData&data=$validData"
                .getDesktopAutotypePairingAppNameOrNull(),
        )
    }

    @Test
    fun `getDesktopAutotypePairingAppNameOrNull should return null for an invalid URI format`() {
        val data = createPairingJson().toBase64Url()
        listOf(
            "",
            "https://www.example.com",
            "desktopapp://",
            "desktopapp://autotype",
            "desktopapp://other?version=1.0.0&data=$data",
            "DESKTOPAPP://autotype?version=1.0.0&data=$data",
            "desktopapp://AUTOTYPE?version=1.0.0&data=$data",
            " desktopapp://autotype?version=1.0.0&data=$data",
            "desktopapp://autotype/?version=1.0.0&data=$data",
            "desktopapp://autotype?version=1.0.0&data=$data#fragment",
            "desktopapp://autotype?data=$data",
            "desktopapp://autotype?version=1.0.0",
            "desktopapp://autotype?version=1.0.0&data=",
            "desktopapp://autotype?version=1.0.0&data=$data%",
        )
            .forEach { assertNull(it.getDesktopAutotypePairingAppNameOrNull()) }
    }

    @Test
    fun `getDesktopAutotypePairingAppNameOrNull should return null for an unsupported version`() {
        listOf(
            "2.0.0",
            "0.1.0",
            "1.0", "1",
            "1.0.0.0",
            "v1.0.0",
            "1.0.0-beta",
            "1.a.0",
            "",
        )
            .forEach { version ->
                assertNull(
                    createPairingUri(version = version).getDesktopAutotypePairingAppNameOrNull(),
                )
            }
    }

    @Test
    fun `getDesktopAutotypePairingAppNameOrNull should return null for invalid data encoding`() {
        listOf(
            "not base64!",
            "e30+",
            "not json".toBase64Url(),
            "[]".toBase64Url(),
            "\"string\"".toBase64Url(),
            "null".toBase64Url(),
            "{}".toBase64Url(),
        )
            .forEach { data ->
                val uri = "desktopapp://autotype?version=1.0.0&data=$data"
                assertNull(uri.getDesktopAutotypePairingAppNameOrNull())
            }
    }

    @Suppress("LongMethod")
    @Test
    fun `getDesktopAutotypePairingAppNameOrNull should return null for data not in the schema`() {
        listOf(
            createPairingJson(major = "2"),
            createPairingJson(major = "0"),
            createPairingJson(major = "\"1\""),
            createPairingJson(major = "1.5"),
            createPairingJson(minor = "-1"),
            createPairingJson(minor = "0.5"),
            createPairingJson(minor = "null"),
            createPairingJson(patch = "\"0\""),
            createPairingJson(patch = "true"),
            createPairingJson(timestamp = "-1"),
            createPairingJson(timestamp = "1.5"),
            createPairingJson(timestamp = "\"1700000000\""),
            createPairingJson(name = "\"\""),
            createPairingJson(name = "1"),
            createPairingJson(name = "null"),
            createPairingJson(path = "\"\""),
            createPairingJson(path = "[]"),
            createPairingJson(packagingType = "\"\""),
            createPairingJson(packagingType = "{}"),
            """
                {
                  "metadata": { "pairingTimestamp": 1 },
                  "appData": { "name": "Notepad", "normalizedPath": "path" },
                  "clientData": { "packagingType": "windows-msix" }
                }
            """.trimIndent(),
            """
                {
                  "metadata": { "schemaVersion": { "major": 1, "minor": 0, "patch": 0 } },
                  "appData": { "name": "Notepad", "normalizedPath": "path" },
                  "clientData": { "packagingType": "windows-msix" }
                }
            """.trimIndent(),
            """
                {
                  "metadata": {
                    "schemaVersion": { "major": 1, "minor": 0 },
                    "pairingTimestamp": 1
                  },
                  "appData": { "name": "Notepad", "normalizedPath": "path" },
                  "clientData": { "packagingType": "windows-msix" }
                }
            """.trimIndent(),
            """
                {
                  "metadata": {
                    "schemaVersion": { "major": 1, "minor": 0, "patch": 0 },
                    "pairingTimestamp": 1
                  },
                  "appData": { "normalizedPath": "path" },
                  "clientData": { "packagingType": "windows-msix" }
                }
            """.trimIndent(),
            """
                {
                  "metadata": {
                    "schemaVersion": { "major": 1, "minor": 0, "patch": 0 },
                    "pairingTimestamp": 1
                  },
                  "appData": { "name": "Notepad", "normalizedPath": "path" }
                }
            """.trimIndent(),
            """
                {
                  "metadata": [],
                  "appData": { "name": "Notepad", "normalizedPath": "path" },
                  "clientData": { "packagingType": "windows-msix" }
                }
            """.trimIndent(),
        )
            .forEach { json ->
                assertNull(createPairingUri(json = json).getDesktopAutotypePairingAppNameOrNull())
            }
    }
}

private fun createPairingUri(
    version: String = "1.0.0",
    json: String = createPairingJson(),
): String = "desktopapp://autotype?version=$version&data=${json.toBase64Url()}"

@Suppress("LongParameterList")
private fun createPairingJson(
    major: String = "1",
    minor: String = "0",
    patch: String = "0",
    timestamp: String = "1700000000",
    name: String = "\"Notepad\"",
    path: String = "\"C:\\\\Windows\\\\notepad.exe\"",
    packagingType: String = "\"windows-msix\"",
): String =
    """
        {
          "metadata": {
            "schemaVersion": { "major": $major, "minor": $minor, "patch": $patch },
            "pairingTimestamp": $timestamp
          },
          "appData": { "name": $name, "normalizedPath": $path },
          "clientData": { "packagingType": $packagingType }
        }
    """.trimIndent()

private fun String.toBase64Url(): String =
    Base64.getUrlEncoder().withoutPadding().encodeToString(this.toByteArray(Charsets.UTF_8))
