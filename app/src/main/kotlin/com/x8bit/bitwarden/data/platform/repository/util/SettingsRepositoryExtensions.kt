package com.x8bit.bitwarden.data.platform.repository.util

import com.bitwarden.collections.CollectionView
import com.x8bit.bitwarden.data.platform.repository.SettingsRepository

/**
 * Validates and optionally resets the stored default item organization and collection IDs
 * against [enabledOrgIds] and writable [collections].
 *
 * When [shouldReset] is `true`, stale organization IDs, stale or read-only collection IDs,
 * and orphaned collection IDs (where no default organization is stored) are cleared in this
 * [SettingsRepository].
 *
 * @return A [Pair] containing the validated `(organizationId, collectionId)`.
 */
fun SettingsRepository.resolveDefaultItemOwnership(
    enabledOrgIds: Set<String>,
    collections: List<CollectionView>,
    savedOrganizationId: String? = defaultItemOrganizationId,
    savedCollectionId: String? = defaultItemCollectionId,
    shouldReset: Boolean,
): Pair<String?, String?> {
    val isSavedOrgInvalid = savedOrganizationId != null && savedOrganizationId !in enabledOrgIds
    if (isSavedOrgInvalid) {
        if (shouldReset) {
            defaultItemOrganizationId = null
        }
        return null to null
    }
    if (savedOrganizationId == null) {
        if (shouldReset && savedCollectionId != null) {
            defaultItemCollectionId = null
        }
        return null to null
    }
    val isSavedCollectionInvalid = savedCollectionId != null &&
        collections.none {
            !it.readOnly &&
                it.organizationId == savedOrganizationId &&
                it.id == savedCollectionId
        }
    if (isSavedCollectionInvalid) {
        if (shouldReset) {
            defaultItemCollectionId = null
        }
        return savedOrganizationId to null
    }
    return savedOrganizationId to savedCollectionId
}
