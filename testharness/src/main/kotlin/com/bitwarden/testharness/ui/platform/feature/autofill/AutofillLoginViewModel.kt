package com.bitwarden.testharness.ui.platform.feature.autofill

import com.bitwarden.ui.platform.base.BaseViewModel
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.update
import javax.inject.Inject

/**
 * ViewModel for the Autofill login form screen.
 */
@HiltViewModel
class AutofillLoginViewModel @Inject constructor() :
    BaseViewModel<AutofillLoginState, AutofillLoginEvent, AutofillLoginAction>(
        initialState = AutofillLoginState(),
    ) {

    override fun handleAction(action: AutofillLoginAction) {
        when (action) {
            is AutofillLoginAction.UsernameChanged -> handleUsernameChanged(action)
            is AutofillLoginAction.PasswordChanged -> handlePasswordChanged(action)
            AutofillLoginAction.OpenViewFormClick -> handleOpenViewFormClick()
            AutofillLoginAction.BackClick -> handleBackClick()
        }
    }

    private fun handleUsernameChanged(action: AutofillLoginAction.UsernameChanged) {
        mutableStateFlow.update { it.copy(username = action.username) }
    }

    private fun handlePasswordChanged(action: AutofillLoginAction.PasswordChanged) {
        mutableStateFlow.update { it.copy(password = action.password) }
    }

    private fun handleOpenViewFormClick() {
        sendEvent(AutofillLoginEvent.NavigateToViewForm)
    }

    private fun handleBackClick() {
        sendEvent(AutofillLoginEvent.NavigateBack)
    }
}

/**
 * State for the Autofill login form screen.
 */
data class AutofillLoginState(
    val username: String = "",
    val password: String = "",
)

/**
 * Events for the Autofill login form screen.
 */
sealed class AutofillLoginEvent {
    /**
     * Navigate to the View-based login form.
     */
    data object NavigateToViewForm : AutofillLoginEvent()

    /**
     * Navigate back to previous screen.
     */
    data object NavigateBack : AutofillLoginEvent()
}

/**
 * Actions for the Autofill login form screen.
 */
sealed class AutofillLoginAction {
    /**
     * The username field changed, by typing or by autofill.
     */
    data class UsernameChanged(val username: String) : AutofillLoginAction()

    /**
     * The password field changed, by typing or by autofill.
     */
    data class PasswordChanged(val password: String) : AutofillLoginAction()

    /**
     * User clicked the button that opens the View-based login form.
     */
    data object OpenViewFormClick : AutofillLoginAction()

    /**
     * User clicked back button.
     */
    data object BackClick : AutofillLoginAction()
}
