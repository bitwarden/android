package com.bitwarden.ui.platform.components.badge

import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertAll
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.onChildren
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import com.bitwarden.ui.platform.base.BaseComposeTest
import com.bitwarden.ui.platform.theme.BitwardenTheme
import org.junit.Test

class BitwardenPremiumTrialLabelTest : BaseComposeTest() {

    @Test
    fun `label renders the included in your trial text`() {
        setTestContent {
            BitwardenTheme {
                BitwardenPremiumTrialLabel()
            }
        }
        composeTestRule.onNodeWithText("Included in your trial").assertIsDisplayed()
    }

    @Test
    fun `label diamond is not exposed to screen readers`() {
        setTestContent {
            BitwardenTheme {
                BitwardenPremiumTrialLabel()
            }
        }
        composeTestRule
            .onNodeWithTag(testTag = "PremiumTrialLabel", useUnmergedTree = true)
            .onChildren()
            .assertAll(!SemanticsMatcher.keyIsDefined(SemanticsProperties.ContentDescription))
    }
}
