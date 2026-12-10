package com.bitwarden.testharness.ui.platform.feature.autofill

import com.bitwarden.ui.platform.base.BaseViewModel
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject

/**
 * ViewModel for the View-based Autofill login form screen.
 */
@HiltViewModel
class AutofillViewLoginViewModel @Inject constructor() :
    BaseViewModel<Unit, AutofillViewLoginEvent, AutofillViewLoginAction>(
        initialState = Unit,
    ) {

    override fun handleAction(action: AutofillViewLoginAction) {
        when (action) {
            AutofillViewLoginAction.BackClick -> handleBackClick()
        }
    }

    private fun handleBackClick() {
        sendEvent(AutofillViewLoginEvent.NavigateBack)
    }
}

/**
 * Events for the View-based Autofill login form screen.
 */
sealed class AutofillViewLoginEvent {
    /**
     * Navigate back to previous screen.
     */
    data object NavigateBack : AutofillViewLoginEvent()
}

/**
 * Actions for the View-based Autofill login form screen.
 */
sealed class AutofillViewLoginAction {
    /**
     * User clicked back button.
     */
    data object BackClick : AutofillViewLoginAction()
}
