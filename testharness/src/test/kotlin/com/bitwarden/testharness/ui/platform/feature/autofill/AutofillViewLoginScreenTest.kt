package com.bitwarden.testharness.ui.platform.feature.autofill

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import com.bitwarden.ui.platform.base.BaseComposeTest
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class AutofillViewLoginScreenTest : BaseComposeTest() {
    private var haveCalledOnNavigateBack = false

    private val mutableEventFlow = MutableSharedFlow<AutofillViewLoginEvent>(replay = 1)
    private val mutableStateFlow = MutableStateFlow(Unit)
    private val viewModel = mockk<AutofillViewLoginViewModel>(relaxed = true) {
        every { eventFlow } returns mutableEventFlow
        every { stateFlow } returns mutableStateFlow
    }

    @Before
    fun setup() {
        setTestContent {
            AutofillViewLoginScreen(
                onNavigateBack = { haveCalledOnNavigateBack = true },
                viewModel = viewModel,
            )
        }
    }

    @Test
    fun `username and password View fields are displayed`() {
        composeTestRule.onNodeWithTag("AutofillViewUsernameField").assertIsDisplayed()
        composeTestRule.onNodeWithTag("AutofillViewPasswordField").assertIsDisplayed()
    }

    @Test
    fun `back button click should send BackClick action`() {
        composeTestRule
            .onNodeWithContentDescription("Back")
            .performClick()

        verify {
            viewModel.trySendAction(AutofillViewLoginAction.BackClick)
        }
    }

    @Test
    fun `NavigateBack event should call onNavigateBack`() {
        mutableEventFlow.tryEmit(AutofillViewLoginEvent.NavigateBack)

        assertTrue(haveCalledOnNavigateBack)
    }
}
