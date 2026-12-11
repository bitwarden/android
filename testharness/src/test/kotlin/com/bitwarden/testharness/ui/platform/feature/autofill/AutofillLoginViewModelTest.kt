package com.bitwarden.testharness.ui.platform.feature.autofill

import app.cash.turbine.test
import com.bitwarden.ui.platform.base.BaseViewModelTest
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

class AutofillLoginViewModelTest : BaseViewModelTest() {

    @Test
    fun `UsernameChanged action updates the username`() {
        val viewModel = AutofillLoginViewModel()

        viewModel.trySendAction(AutofillLoginAction.UsernameChanged("user@example.com"))

        assertEquals(
            AutofillLoginState(username = "user@example.com"),
            viewModel.stateFlow.value,
        )
    }

    @Test
    fun `PasswordChanged action updates the password`() {
        val viewModel = AutofillLoginViewModel()

        viewModel.trySendAction(AutofillLoginAction.PasswordChanged("hunter2"))

        assertEquals(
            AutofillLoginState(password = "hunter2"),
            viewModel.stateFlow.value,
        )
    }

    @Test
    fun `OpenViewFormClick action emits NavigateToViewForm event`() = runTest {
        val viewModel = AutofillLoginViewModel()

        viewModel.eventFlow.test {
            viewModel.trySendAction(AutofillLoginAction.OpenViewFormClick)

            assertEquals(
                AutofillLoginEvent.NavigateToViewForm,
                awaitItem(),
            )
        }
    }

    @Test
    fun `BackClick action emits NavigateBack event`() = runTest {
        val viewModel = AutofillLoginViewModel()

        viewModel.eventFlow.test {
            viewModel.trySendAction(AutofillLoginAction.BackClick)

            assertEquals(
                AutofillLoginEvent.NavigateBack,
                awaitItem(),
            )
        }
    }
}
