package com.bitwarden.testharness.ui.platform.feature.autofill

import app.cash.turbine.test
import com.bitwarden.ui.platform.base.BaseViewModelTest
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

class AutofillViewLoginViewModelTest : BaseViewModelTest() {

    @Test
    fun `BackClick action emits NavigateBack event`() = runTest {
        val viewModel = AutofillViewLoginViewModel()

        viewModel.eventFlow.test {
            viewModel.trySendAction(AutofillViewLoginAction.BackClick)

            assertEquals(
                AutofillViewLoginEvent.NavigateBack,
                awaitItem(),
            )
        }
    }
}
