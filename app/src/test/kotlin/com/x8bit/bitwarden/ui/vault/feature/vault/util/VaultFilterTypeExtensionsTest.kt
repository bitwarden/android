package com.x8bit.bitwarden.ui.vault.feature.vault.util

import com.x8bit.bitwarden.ui.vault.feature.vault.model.VaultFilterType
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test

class VaultFilterTypeExtensionsTest {
    @Test
    fun `organizationIdOrNull should return null for AllVaults`() {
        assertNull(VaultFilterType.AllVaults.organizationIdOrNull)
    }

    @Test
    fun `organizationIdOrNull should return null for MyVault`() {
        assertNull(VaultFilterType.MyVault.organizationIdOrNull)
    }

    @Test
    fun `organizationIdOrNull should return the organization ID for OrganizationVault`() {
        assertEquals(
            "mockOrganizationId-1",
            VaultFilterType.OrganizationVault(
                organizationId = "mockOrganizationId-1",
                organizationName = "mockOrganizationName-1",
            )
                .organizationIdOrNull,
        )
    }
}
