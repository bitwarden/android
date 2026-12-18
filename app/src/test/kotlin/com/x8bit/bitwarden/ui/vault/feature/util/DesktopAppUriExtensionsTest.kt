package com.x8bit.bitwarden.ui.vault.feature.util

import com.bitwarden.ui.platform.base.BaseRobolectricTest
import com.bitwarden.ui.platform.resource.BitwardenString
import com.bitwarden.ui.util.asText
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class DesktopAppUriExtensionsTest : BaseRobolectricTest() {

    @Test
    fun `toDesktopAppDisplayOrNull should return null for invalid or non desktop app URIs`() {
        listOf(
            null,
            "",
            "   ",
            "https://www.example.com",
            "androidapp://com.example",
            "desktopapp:/missing-slash",
            "www.desktopapp://example.com",
            "DesktopApp://invalid",
            "DESKTOPAPP://invalid",
            "  desktopapp://invalid  ",
            " $VALID_DESKTOP_APP_PAIRING_URI",
            VALID_DESKTOP_APP_PAIRING_URI.replace("desktopapp://", "DesktopApp://"),
        )
            .forEach { assertNull(it.toDesktopAppDisplayOrNull()) }
    }

    @Test
    fun `toDesktopAppDisplayOrNull should return the app name for a valid pairing`() {
        assertEquals(
            DesktopAppDisplay(
                name = "Notepad".asText(),
                isValid = true,
            ),
            VALID_DESKTOP_APP_PAIRING_URI.toDesktopAppDisplayOrNull(),
        )
    }

    @Test
    fun `toDesktopAppDisplayOrNull should return invalid app pairing for an invalid pairing`() {
        listOf(
            "desktopapp://",
            "desktopapp://invalid",
            "desktopapp://autotype?version=2.0.0&data=e30",
        )
            .forEach {
                assertEquals(INVALID_DESKTOP_APP_DISPLAY, it.toDesktopAppDisplayOrNull())
            }
    }

    @Suppress("MaxLineLength")
    @Test
    fun `toDesktopAppDisplayOrNull should return invalid app pairing for desktop app URIs that are invalid`() {
        listOf(
            "desktopapp://invalid  ",
            "$VALID_DESKTOP_APP_PAIRING_URI ",
            VALID_DESKTOP_APP_PAIRING_URI.replace("autotype", "windows"),
            VALID_DESKTOP_APP_PAIRING_URI.replace("1.0.0", "2.0.0"),
            VALID_DESKTOP_APP_PAIRING_URI.replace("data=", "data=77"),
            "$VALID_DESKTOP_APP_PAIRING_URI#",
        )
            .forEach {
                assertEquals(INVALID_DESKTOP_APP_DISPLAY, it.toDesktopAppDisplayOrNull())
            }
    }
}

private val INVALID_DESKTOP_APP_DISPLAY: DesktopAppDisplay = DesktopAppDisplay(
    name = BitwardenString.invalid_app_pairing.asText(),
    isValid = false,
)

private const val VALID_DESKTOP_APP_PAIRING_URI: String =
    "desktopapp://autotype?version=1.0.0&data=" +
        "eyJtZXRhZGF0YSI6eyJzY2hlbWFWZXJzaW9uIjp7Im1ham9yIjoxLCJtaW5vciI6MCwicGF0Y2giOjB9LCJwYWly" +
        "aW5nVGltZXN0YW1wIjoxNzAwMDAwMDAwfSwiYXBwRGF0YSI6eyJuYW1lIjoiTm90ZXBhZCIsIm5vcm1hbGl6ZWRQ" +
        "YXRoIjoiQzpcXFdpbmRvd3NcXG5vdGVwYWQuZXhlIn0sImNsaWVudERhdGEiOnsicGFja2FnaW5nVHlwZSI6Indp" +
        "bmRvd3MtbXNpeCJ9fQ"
