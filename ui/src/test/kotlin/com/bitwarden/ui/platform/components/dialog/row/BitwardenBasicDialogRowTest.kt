package com.bitwarden.ui.platform.components.dialog.row

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.bitwarden.ui.platform.base.BaseComposeTest
import com.bitwarden.ui.platform.components.model.SupportingLabelData
import com.bitwarden.ui.platform.resource.BitwardenDrawable
import com.bitwarden.ui.platform.theme.BitwardenTheme
import org.junit.Assert.assertTrue
import org.junit.Test

class BitwardenBasicDialogRowTest : BaseComposeTest() {

    @Test
    fun `row without a supporting label renders only its text`() {
        setTestContent {
            BitwardenTheme {
                BitwardenBasicDialogRow(text = "Text", onClick = {})
            }
        }
        composeTestRule.onNodeWithText("Text").assertTextEquals("Text")
    }

    @Test
    fun `row with a supporting label renders the label beneath its text`() {
        setTestContent {
            BitwardenTheme {
                BitwardenBasicDialogRow(
                    text = "File",
                    onClick = {},
                    supportingLabel = SupportingLabelData(
                        text = "Included in your trial",
                        color = Color.Unspecified,
                        iconRes = BitwardenDrawable.ic_diamond_small,
                    ),
                )
            }
        }
        composeTestRule
            .onNodeWithText("File")
            .assertIsDisplayed()
            .assertTextEquals("File", "Included in your trial")
    }

    @Test
    fun `row click invokes onClick`() {
        var isClicked = false
        setTestContent {
            BitwardenTheme {
                BitwardenBasicDialogRow(
                    text = "File",
                    onClick = { isClicked = true },
                    supportingLabel = SupportingLabelData(
                        text = "Included in your trial",
                        color = Color.Unspecified,
                    ),
                )
            }
        }
        composeTestRule.onNodeWithText("File").performClick()
        assertTrue(isClicked)
    }
}
