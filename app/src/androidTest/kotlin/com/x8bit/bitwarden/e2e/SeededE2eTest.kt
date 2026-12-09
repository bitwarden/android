package com.x8bit.bitwarden.e2e

import com.x8bit.bitwarden.e2e.config.E2eConfig
import com.x8bit.bitwarden.e2e.seeder.SeederClient
import org.junit.After

/**
 * Base class for end-to-end tests against a real server: seeds data and deletes it after each
 * test. It doesn't launch the app.
 */
abstract class SeededE2eTest {
    /**
     * Environment settings from the instrumentation arguments.
     */
    protected val config: E2eConfig = E2eConfig.fromInstrumentationArguments()

    /**
     * Seeds this test's data; everything it creates shares one play id.
     */
    protected val seeder: SeederClient = SeederClient(config)

    /**
     * Removes this test's seeded data.
     */
    @After
    fun deleteSeededData() {
        seeder.deleteSeededData()
    }
}
