@file:OmitFromCoverage

package com.bitwarden.testharness.ui.platform.feature.autofill

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.enableEdgeToEdge
import com.bitwarden.annotation.OmitFromCoverage
import com.bitwarden.testharness.R

/**
 * View-based login form for Autofill testing. Autofill services read framework views differently
 * from Compose semantics, so this covers the path a traditional XML-layout app takes.
 */
class AutofillViewLoginActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_autofill_view_login)
    }
}
