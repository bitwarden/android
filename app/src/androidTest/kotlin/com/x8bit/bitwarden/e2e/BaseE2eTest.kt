package com.x8bit.bitwarden.e2e

import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import com.x8bit.bitwarden.MainActivity
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import org.junit.Rule

/**
 * Base class for in-app end-to-end tests: launches [MainActivity] and drives its Compose UI, on top
 * of the seeding and cleanup from [SeededE2eTest]. Every test expects a cleared app and starts from
 * the accessibility disclosure: the orchestrator clears app data in Gradle runs, and
 * `scripts/run-e2e-tests.sh` runs `pm clear` before each test.
 */
abstract class BaseE2eTest : SeededE2eTest() {
    /**
     * Launches the app and drives its Compose UI. Effects run eagerly: MainActivity only removes
     * its splash screen from a composition effect, which the v2 default (queued) dispatcher never
     * runs during launch.
     */
    @OptIn(ExperimentalCoroutinesApi::class)
    @get:Rule
    val composeRule = createAndroidComposeRule<MainActivity>(
        effectContext = UnconfinedTestDispatcher(),
    )
}
