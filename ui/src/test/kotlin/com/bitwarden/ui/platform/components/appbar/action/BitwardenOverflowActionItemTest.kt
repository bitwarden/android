package com.bitwarden.ui.platform.components.appbar.action

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.performClick
import com.bitwarden.ui.platform.base.BaseComposeTest
import com.bitwarden.ui.platform.components.appbar.model.OverflowMenuItemData
import com.bitwarden.ui.platform.components.model.SupportingLabelData
import com.bitwarden.ui.platform.resource.BitwardenDrawable
import com.bitwarden.ui.platform.theme.BitwardenTheme
import kotlinx.collections.immutable.persistentListOf
import org.junit.Assert.assertTrue
import org.junit.Test

class BitwardenOverflowActionItemTest : BaseComposeTest() {

    @Test
    fun `menu item with a supporting label includes the label in its content description`() {
        var isClicked = false
        setTestContent {
            BitwardenTheme {
                BitwardenOverflowActionItem(
                    menuItemDataList = persistentListOf(
                        OverflowMenuItemData(text = "Collections", onClick = {}),
                        OverflowMenuItemData(
                            text = "Attachments",
                            onClick = { isClicked = true },
                            supportingLabel = SupportingLabelData(
                                text = "Included in your trial",
                                color = Color.Unspecified,
                                iconRes = BitwardenDrawable.ic_diamond_small,
                            ),
                        ),
                    ),
                )
            }
        }

        composeTestRule.onNodeWithContentDescription("More options").performClick()

        composeTestRule.onAllNodesWithText("Included in your trial").assertCountEquals(1)
        composeTestRule.onNodeWithContentDescription("Collections").assertIsDisplayed()
        composeTestRule
            .onNodeWithContentDescription("Attachments, Included in your trial")
            .assertIsDisplayed()
            .performClick()
        assertTrue(isClicked)
    }

    @Test
    fun `menu items without a supporting label show no label`() {
        setTestContent {
            BitwardenTheme {
                BitwardenOverflowActionItem(
                    menuItemDataList = persistentListOf(
                        OverflowMenuItemData(text = "Attachments", onClick = {}),
                    ),
                )
            }
        }

        composeTestRule.onNodeWithContentDescription("More options").performClick()

        composeTestRule.onNodeWithContentDescription("Attachments").assertIsDisplayed()
        composeTestRule.onAllNodesWithText("Included in your trial").assertCountEquals(0)
    }
}
