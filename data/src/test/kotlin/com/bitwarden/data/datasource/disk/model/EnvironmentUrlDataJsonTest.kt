package com.bitwarden.data.datasource.disk.model

import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class EnvironmentUrlDataJsonTest {
    @Test
    fun `isFedRamp should be true for FedRAMP environments`() {
        listOf(
            "https://vault.bitwarden-gov.com",
            "https://dev.bitwarden-gov.com",
            "https://vault.dev.bitwarden-gov.com",
            "https://stg.bitwarden-gov.com",
            "https://vault.stg.bitwarden-gov.com",
            "https://vault.fedramp.usdev.bitwarden.pw",
        ).forEach { assertTrue(EnvironmentUrlDataJson(base = it).isFedRamp, it) }
    }

    @Test
    fun `isFedRamp should be false for non-FedRAMP environments`() {
        listOf(
            "https://vault.bitwarden.com",
            "https://vault.bitwarden.eu",
            "https://vault.usdev.bitwarden.pw",
            "https://vault.example.com",
        ).forEach { assertFalse(EnvironmentUrlDataJson(base = it).isFedRamp, it) }
    }
}
