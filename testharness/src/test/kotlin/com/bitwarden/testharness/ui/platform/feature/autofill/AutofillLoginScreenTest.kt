package com.bitwarden.testharness.ui.platform.feature.autofill

import androidx.compose.ui.autofill.ContentType
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import com.bitwarden.ui.platform.base.BaseComposeTest
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class AutofillLoginScreenTest : BaseComposeTest() {
    private var haveCalledOnNavigateBack = false
    private var haveCalledOnNavigateToViewForm = false

    private val mutableEventFlow = MutableSharedFlow<AutofillLoginEvent>(replay = 1)
    private val mutableStateFlow = MutableStateFlow(AutofillLoginState())
    private val viewModel = mockk<AutofillLoginViewModel>(relaxed = true) {
        every { eventFlow } returns mutableEventFlow
        every { stateFlow } returns mutableStateFlow
    }

    @Before
    fun setup() {
        setTestContent {
            AutofillLoginScreen(
                onNavigateBack = { haveCalledOnNavigateBack = true },
                onNavigateToViewForm = { haveCalledOnNavigateToViewForm = true },
                viewModel = viewModel,
            )
        }
    }

    @Test
    fun `username field has the Username autofill content type`() {
        composeTestRule
            .onNodeWithTag("AutofillUsernameField")
            .assert(hasContentType(ContentType.Username))
    }

    @Test
    fun `password field has the Password autofill content type`() {
        composeTestRule
            .onNodeWithTag("AutofillPasswordField")
            .assert(hasContentType(ContentType.Password))
    }

    @Test
    fun `typing in the username field should send UsernameChanged action`() {
        composeTestRule
            .onNodeWithTag("AutofillUsernameField")
            .performTextInput("user@example.com")

        verify {
            viewModel.trySendAction(AutofillLoginAction.UsernameChanged("user@example.com"))
        }
    }

    @Test
    fun `typing in the password field should send PasswordChanged action`() {
        composeTestRule
            .onNodeWithTag("AutofillPasswordField")
            .performTextInput("hunter2")

        verify {
            viewModel.trySendAction(AutofillLoginAction.PasswordChanged("hunter2"))
        }
    }

    @Test
    fun `open View-based form button click should send OpenViewFormClick action`() {
        composeTestRule
            .onNodeWithTag("AutofillOpenViewFormButton")
            .performClick()

        verify {
            viewModel.trySendAction(AutofillLoginAction.OpenViewFormClick)
        }
    }

    @Test
    fun `NavigateToViewForm event should call onNavigateToViewForm`() {
        mutableEventFlow.tryEmit(AutofillLoginEvent.NavigateToViewForm)

        assertTrue(haveCalledOnNavigateToViewForm)
    }

    @Test
    fun `back button click should send BackClick action`() {
        composeTestRule
            .onNodeWithContentDescription("Back")
            .performClick()

        verify {
            viewModel.trySendAction(AutofillLoginAction.BackClick)
        }
    }

    @Test
    fun `NavigateBack event should call onNavigateBack`() {
        mutableEventFlow.tryEmit(AutofillLoginEvent.NavigateBack)

        assertTrue(haveCalledOnNavigateBack)
    }

    private fun hasContentType(contentType: ContentType): SemanticsMatcher =
        SemanticsMatcher.expectValue(SemanticsProperties.ContentType, contentType)
}
