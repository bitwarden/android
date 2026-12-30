package com.x8bit.bitwarden.ui.vault.feature.vault.util

import com.x8bit.bitwarden.ui.vault.feature.vault.model.VaultFilterType

/**
 * The ID of the organization selected in the filter, or `null` if the filter isn't scoped to an
 * organization.
 */
val VaultFilterType.organizationIdOrNull: String?
    get() = (this as? VaultFilterType.OrganizationVault)?.organizationId
