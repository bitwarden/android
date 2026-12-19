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

class BitwardenPremiumTrialBadgeTest : BaseComposeTest() {

    @Test
    fun `badge renders the label`() {
        setTestContent {
            BitwardenTheme {
                BitwardenPremiumTrialBadge(label = "30 days")
            }
        }
        composeTestRule.onNodeWithText("30 days").assertIsDisplayed()
    }

    @Test
    fun `badge diamond is not exposed to screen readers`() {
        setTestContent {
            BitwardenTheme {
                BitwardenPremiumTrialBadge(label = "30 days")
            }
        }
        composeTestRule
            .onNodeWithTag(testTag = "PremiumTrialBadge", useUnmergedTree = true)
            .onChildren()
            .assertAll(!SemanticsMatcher.keyIsDefined(SemanticsProperties.ContentDescription))
    }
}
