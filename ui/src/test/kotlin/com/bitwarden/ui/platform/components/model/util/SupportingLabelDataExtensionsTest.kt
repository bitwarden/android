package com.bitwarden.ui.platform.components.model.util

import androidx.compose.ui.graphics.Color
import com.bitwarden.ui.platform.components.model.SupportingLabelData
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

class SupportingLabelDataExtensionsTest {

    @Test
    fun `withSupportingLabel should append the label text when there is a supporting label`() {
        val supportingLabel = SupportingLabelData(
            text = "Included in your trial",
            color = Color.Unspecified,
        )

        assertEquals(
            "Archive, Included in your trial",
            "Archive".withSupportingLabel(supportingLabel),
        )
    }

    @Test
    fun `withSupportingLabel should return the original text when there is no supporting label`() {
        assertEquals("Archive", "Archive".withSupportingLabel(null))
    }
}
