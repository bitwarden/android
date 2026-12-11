package com.bitwarden.testharness.ui.platform.feature.autofill

import android.text.InputType
import android.view.View
import android.widget.EditText
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.rememberTopAppBarState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import com.bitwarden.testharness.R
import com.bitwarden.ui.platform.base.util.EventsEffect
import com.bitwarden.ui.platform.base.util.standardHorizontalMargin
import com.bitwarden.ui.platform.components.appbar.BitwardenTopAppBar
import com.bitwarden.ui.platform.components.appbar.NavigationIcon
import com.bitwarden.ui.platform.components.scaffold.BitwardenScaffold
import com.bitwarden.ui.platform.components.util.rememberVectorPainter
import com.bitwarden.ui.platform.resource.BitwardenDrawable
import com.bitwarden.ui.platform.resource.BitwardenString

/**
 * View-based login form for Autofill testing. Autofill services read framework views differently
 * from Compose semantics, so the fields are framework [EditText]s with autofill hints, hosted in
 * Compose to keep the harness single-activity.
 */
@Composable
fun AutofillViewLoginScreen(
    onNavigateBack: () -> Unit,
    viewModel: AutofillViewLoginViewModel = hiltViewModel(),
) {
    EventsEffect(viewModel = viewModel) { event ->
        when (event) {
            AutofillViewLoginEvent.NavigateBack -> onNavigateBack()
        }
    }

    val scrollBehavior = TopAppBarDefaults.pinnedScrollBehavior(rememberTopAppBarState())

    BitwardenScaffold(
        modifier = Modifier.nestedScroll(scrollBehavior.nestedScrollConnection),
        topBar = {
            BitwardenTopAppBar(
                title = stringResource(id = R.string.autofill_view_form_title),
                scrollBehavior = scrollBehavior,
                navigationIcon = NavigationIcon(
                    navigationIcon = rememberVectorPainter(id = BitwardenDrawable.ic_back),
                    navigationIconContentDescription = stringResource(BitwardenString.back),
                    onNavigationIconClick = {
                        viewModel.trySendAction(AutofillViewLoginAction.BackClick)
                    },
                ),
            )
        },
    ) {
        AutofillViewLoginContent()
    }
}

@Composable
private fun AutofillViewLoginContent(
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .fillMaxSize()
            .imePadding()
            .verticalScroll(rememberScrollState()),
    ) {
        Spacer(modifier = Modifier.height(8.dp))

        HintedEditText(
            hint = stringResource(R.string.username),
            autofillHint = View.AUTOFILL_HINT_USERNAME,
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_EMAIL_ADDRESS,
            modifier = Modifier
                .fillMaxWidth()
                .standardHorizontalMargin()
                .testTag("AutofillViewUsernameField"),
        )

        Spacer(modifier = Modifier.height(16.dp))

        HintedEditText(
            hint = stringResource(R.string.password),
            autofillHint = View.AUTOFILL_HINT_PASSWORD,
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD,
            modifier = Modifier
                .fillMaxWidth()
                .standardHorizontalMargin()
                .testTag("AutofillViewPasswordField"),
        )

        Spacer(modifier = Modifier.height(16.dp))
        Spacer(modifier = Modifier.navigationBarsPadding())
    }
}

@Composable
private fun HintedEditText(
    hint: String,
    autofillHint: String,
    inputType: Int,
    modifier: Modifier = Modifier,
) {
    AndroidView(
        factory = { context ->
            EditText(context).apply {
                this.hint = hint
                this.inputType = inputType
                setAutofillHints(autofillHint)
                importantForAutofill = View.IMPORTANT_FOR_AUTOFILL_YES
            }
        },
        modifier = modifier,
    )
}
