package com.x8bit.bitwarden.data.platform.repository.util

import com.x8bit.bitwarden.data.platform.repository.SettingsRepository
import com.x8bit.bitwarden.data.vault.datasource.sdk.model.createMockCollectionView
import io.mockk.every
import io.mockk.just
import io.mockk.mockk
import io.mockk.runs
import io.mockk.verify
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

class SettingsRepositoryExtensionsTest {
    private val settingsRepository = mockk<SettingsRepository> {
        every { defaultItemOrganizationId = any() } just runs
        every { defaultItemCollectionId = any() } just runs
    }

    @Test
    fun `resolveDefaultItemOwnership should return valid org and collection without writing`() {
        every { settingsRepository.defaultItemOrganizationId } returns "org-1"
        every { settingsRepository.defaultItemCollectionId } returns "col-1"

        val result = settingsRepository.resolveDefaultItemOwnership(
            enabledOrgIds = setOf("org-1"),
            collections = listOf(
                createMockCollectionView(number = 1, readOnly = false)
                    .copy(id = "col-1", organizationId = "org-1"),
            ),
            shouldReset = true,
        )

        assertEquals("org-1" to "col-1", result)
        verify(exactly = 0) { settingsRepository.defaultItemOrganizationId = any() }
        verify(exactly = 0) { settingsRepository.defaultItemCollectionId = any() }
    }

    @Test
    fun `resolveDefaultItemOwnership should clear invalid org when shouldReset is true`() {
        every { settingsRepository.defaultItemOrganizationId } returns "org-missing"
        every { settingsRepository.defaultItemCollectionId } returns "col-1"

        val result = settingsRepository.resolveDefaultItemOwnership(
            enabledOrgIds = setOf("org-1"),
            collections = emptyList(),
            shouldReset = true,
        )

        assertEquals(null to null, result)
        verify(exactly = 1) { settingsRepository.defaultItemOrganizationId = null }
    }

    @Test
    fun `resolveDefaultItemOwnership should clear orphaned collection when org is null`() {
        every { settingsRepository.defaultItemOrganizationId } returns null
        every { settingsRepository.defaultItemCollectionId } returns "col-orphan"

        val result = settingsRepository.resolveDefaultItemOwnership(
            enabledOrgIds = setOf("org-1"),
            collections = emptyList(),
            shouldReset = true,
        )

        assertEquals(null to null, result)
        verify(exactly = 1) { settingsRepository.defaultItemCollectionId = null }
        verify(exactly = 0) { settingsRepository.defaultItemOrganizationId = any() }
    }

    @Test
    fun `resolveDefaultItemOwnership should clear read-only collection when shouldReset is true`() {
        every { settingsRepository.defaultItemOrganizationId } returns "org-1"
        every { settingsRepository.defaultItemCollectionId } returns "col-ro"

        val result = settingsRepository.resolveDefaultItemOwnership(
            enabledOrgIds = setOf("org-1"),
            collections = listOf(
                createMockCollectionView(number = 1, readOnly = true)
                    .copy(id = "col-ro", organizationId = "org-1"),
            ),
            shouldReset = true,
        )

        assertEquals("org-1" to null, result)
        verify(exactly = 1) { settingsRepository.defaultItemCollectionId = null }
        verify(exactly = 0) { settingsRepository.defaultItemOrganizationId = any() }
    }

    @Test
    fun `resolveDefaultItemOwnership should clear cross-org collection when shouldReset is true`() {
        every { settingsRepository.defaultItemOrganizationId } returns "org-1"
        every { settingsRepository.defaultItemCollectionId } returns "col-org2"
        val collections = listOf(
            createMockCollectionView(number = 1, readOnly = false)
                .copy(id = "col-org2", organizationId = "org-2"),
        )

        val resultNoReset = settingsRepository.resolveDefaultItemOwnership(
            enabledOrgIds = setOf("org-1", "org-2"),
            collections = collections,
            shouldReset = false,
        )
        assertEquals("org-1" to null, resultNoReset)
        verify(exactly = 0) { settingsRepository.defaultItemCollectionId = any() }

        val resultWithReset = settingsRepository.resolveDefaultItemOwnership(
            enabledOrgIds = setOf("org-1", "org-2"),
            collections = collections,
            shouldReset = true,
        )
        assertEquals("org-1" to null, resultWithReset)
        verify(exactly = 1) { settingsRepository.defaultItemCollectionId = null }
        verify(exactly = 0) { settingsRepository.defaultItemOrganizationId = any() }
    }

    @Test
    fun `resolveDefaultItemOwnership should not write when shouldReset is false`() {
        every { settingsRepository.defaultItemOrganizationId } returns "org-missing"
        every { settingsRepository.defaultItemCollectionId } returns "col-missing"

        val result = settingsRepository.resolveDefaultItemOwnership(
            enabledOrgIds = setOf("org-1"),
            collections = emptyList(),
            shouldReset = false,
        )

        assertEquals(null to null, result)
        verify(exactly = 0) { settingsRepository.defaultItemOrganizationId = any() }
        verify(exactly = 0) { settingsRepository.defaultItemCollectionId = any() }
    }
}
