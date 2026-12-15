package com.x8bit.bitwarden.data.platform.manager

import com.bitwarden.core.data.manager.model.FlagKey
import com.bitwarden.network.model.SendTypeJson
import com.bitwarden.policies.OrganizationUserPolicyContext
import com.bitwarden.policies.Policy
import com.bitwarden.policies.PolicyType
import com.x8bit.bitwarden.data.auth.datasource.disk.AuthDiskSource
import com.x8bit.bitwarden.data.auth.datasource.sdk.AuthSdkSource
import com.x8bit.bitwarden.data.auth.repository.model.PolicyInformation
import com.x8bit.bitwarden.data.auth.repository.util.activeUserIdChangesFlow
import com.x8bit.bitwarden.data.auth.repository.util.policyInformation
import com.x8bit.bitwarden.data.platform.manager.model.EffectiveSendPolicy
import com.x8bit.bitwarden.data.platform.manager.util.splitToDomains
import com.x8bit.bitwarden.data.vault.repository.util.toSdkOrganizationPolicyContext
import com.x8bit.bitwarden.data.vault.repository.util.toSdkPolicies
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map

/**
 * The default [PolicyManager] implementation. This class is responsible for
 * loading policies for the current user and filtering them as needed.
 */
class PolicyManagerImpl(
    private val authDiskSource: AuthDiskSource,
    private val authSdkSource: AuthSdkSource,
    private val featureFlagManager: FeatureFlagManager,
) : PolicyManager {
    @OptIn(ExperimentalCoroutinesApi::class)
    override fun getActivePoliciesFlow(type: PolicyType): Flow<List<Policy>> =
        authDiskSource
            .activeUserIdChangesFlow
            .flatMapLatest { activeUserId ->
                activeUserId
                    ?.let { userId -> getAppliedPoliciesFlow(userId = userId, type = type) }
                    ?: emptyFlow()
            }
            .distinctUntilChanged()

    override fun getActivePolicies(type: PolicyType): List<Policy> =
        authDiskSource
            .userState
            ?.activeUserId
            ?.let { userId -> getUserPolicies(userId = userId, type = type) }
            .orEmpty()

    override fun getEffectiveSendPolicy(): EffectiveSendPolicy =
        resolveEffectiveSendPolicy(
            disableSendPolicies = getActivePolicies(type = PolicyType.DISABLE_SEND),
            isSendControlsEnabled = featureFlagManager.getFeatureFlag(key = FlagKey.SendControls),
            sendControlsPolicies = getActivePolicies(type = PolicyType.SEND_CONTROLS),
            sendOptionsPolicies = getActivePolicies(type = PolicyType.SEND_OPTIONS),
        )

    override fun getEffectiveSendPolicyFlow(): Flow<EffectiveSendPolicy> =
        combine(
            featureFlagManager.getFeatureFlagFlow(key = FlagKey.SendControls),
            getActivePoliciesFlow(type = PolicyType.SEND_CONTROLS),
            getActivePoliciesFlow(type = PolicyType.DISABLE_SEND),
            getActivePoliciesFlow(type = PolicyType.SEND_OPTIONS),
        ) { isSendControlsEnabled, sendControlsPolicies, disableSendPolicies, sendOptionsPolicies ->
            resolveEffectiveSendPolicy(
                disableSendPolicies = disableSendPolicies,
                isSendControlsEnabled = isSendControlsEnabled,
                sendControlsPolicies = sendControlsPolicies,
                sendOptionsPolicies = sendOptionsPolicies,
            )
        }
            .distinctUntilChanged()

    override fun getUserPolicies(
        userId: String,
        type: PolicyType,
    ): List<Policy> =
        this
            .filterPolicies(
                type = type,
                policies = authDiskSource
                    .getPolicies(userId = userId)
                    ?.toSdkPolicies(),
                organizations = authDiskSource
                    .getOrganizations(userId = userId)
                    ?.map { it.toSdkOrganizationPolicyContext() },
            )
            .orEmpty()

    override fun getPersonalOwnershipPolicyOrganizationId(): String? =
        this
            .getActivePolicies(type = PolicyType.ORGANIZATION_DATA_OWNERSHIP)
            .sortedBy { it.revisionDate }
            .firstOrNull()
            ?.organizationId

    private fun getAppliedPoliciesFlow(
        userId: String,
        type: PolicyType,
    ): Flow<List<Policy>> = combine(
        authDiskSource
            .getPoliciesFlow(userId = userId)
            .map { it?.toSdkPolicies() },
        authDiskSource
            .getOrganizationsFlow(userId = userId)
            .map { organizations -> organizations?.map { it.toSdkOrganizationPolicyContext() } },
    ) { policies, organizations ->
        filterPolicies(
            type = type,
            policies = policies,
            organizations = organizations,
        )
    }
        // We do not have any policies yet if it is null, so do not emit at all.
        .filterNotNull()

    private fun filterPolicies(
        type: PolicyType,
        policies: List<Policy>?,
        organizations: List<OrganizationUserPolicyContext>?,
    ): List<Policy>? =
        when {
            policies == null -> null
            policies.isEmpty() -> emptyList()
            else -> {
                authSdkSource
                    .filterPolicies(
                        policies = policies,
                        policyType = type,
                        organizations = organizations.orEmpty(),
                    )
                    .getOrElse { emptyList() }
            }
        }

    /**
     * Resolves the [EffectiveSendPolicy] from the raw, already-filtered active policies of each
     * relevant type. When [isSendControlsEnabled] is `false`, this is equivalent to the legacy
     * DisableSend/SendOptions logic. When `true`, an organization's active SendControls policy
     * (if any) takes precedence over that same organization's legacy DisableSend/SendOptions
     * policies, while other organizations' legacy policies remain in effect. Allowed domains are
     * combined across every organization's SendControls policy, so a recipient domain allowed by
     * any one of the user's organizations is accepted. Allowed Send types are the intersection
     * across the SendControls policies that set them, and Send is disabled when that intersection
     * is empty.
     */
    private fun resolveEffectiveSendPolicy(
        disableSendPolicies: List<Policy>,
        isSendControlsEnabled: Boolean,
        sendControlsPolicies: List<Policy>,
        sendOptionsPolicies: List<Policy>,
    ): EffectiveSendPolicy {
        if (!isSendControlsEnabled) {
            return EffectiveSendPolicy(
                allowedDomains = null,
                allowedSendTypes = null,
                deletionHours = null,
                disableHideEmail = sendOptionsPolicies
                    .mapNotNull { it.policyInformation as? PolicyInformation.SendOptions }
                    .any { it.shouldDisableHideEmail ?: false },
                disableSend = disableSendPolicies.any(),
                whoCanAccess = null,
            )
        }

        val decodedSendControls = sendControlsPolicies
            // Sorted so that the passthrough fields below are sourced deterministically when
            // multiple organizations have an active SendControls policy.
            .sortedBy { it.revisionDate }
            .mapNotNull { policy ->
                (policy.policyInformation as? PolicyInformation.SendControls)
                    ?.let { policy.organizationId to it }
            }
        val organizationIdsWithSendControls = decodedSendControls.map { it.first }.toSet()

        val remainingDisableSendPolicies = disableSendPolicies
            .filterNot { organizationIdsWithSendControls.contains(it.organizationId) }
        val remainingSendOptions = sendOptionsPolicies
            .filterNot { organizationIdsWithSendControls.contains(it.organizationId) }
            .mapNotNull { it.policyInformation as? PolicyInformation.SendOptions }

        val firstSendControls = decodedSendControls.firstOrNull()?.second
        val allowedSendTypes = decodedSendControls
            .map { it.second }
            .intersectAllowedSendTypes()

        return EffectiveSendPolicy(
            allowedDomains = decodedSendControls.mergeAllowedDomains(),
            allowedSendTypes = allowedSendTypes,
            deletionHours = firstSendControls?.deletionHours,
            disableHideEmail = decodedSendControls.any { it.second.disableHideEmail == true } ||
                remainingSendOptions.any { it.shouldDisableHideEmail ?: false },
            disableSend = decodedSendControls.any { it.second.disableSend == true } ||
                remainingDisableSendPolicies.any() ||
                allowedSendTypes?.isEmpty() == true,
            whoCanAccess = firstSendControls?.whoCanAccess,
        )
    }

    /**
     * Returns the Send types allowed by every policy that restricts Send types, preserving the
     * [SendTypeJson] declaration order. Returns `null` when no policy restricts Send types, and an
     * empty list when the restricting policies share no Send type. A policy whose allowed types
     * are all unknown to this client decodes to an empty list and therefore allows no Send type.
     */
    private fun List<PolicyInformation.SendControls>.intersectAllowedSendTypes():
        List<SendTypeJson>? =
        this
            .mapNotNull { it.allowedSendTypes }
            .takeIf { it.isNotEmpty() }
            ?.let { restrictions ->
                SendTypeJson.entries.filter { type -> restrictions.all { type in it } }
            }
}

/**
 * Combines the comma-separated allowed domains from each organization's SendControls policy into
 * a single comma-separated list, dropping blanks and case-insensitive duplicates. Returns `null`
 * when no organization restricts recipient domains.
 */
private fun List<Pair<String, PolicyInformation.SendControls>>.mergeAllowedDomains(): String? =
    this
        .flatMap { (_, sendControls) -> sendControls.allowedDomains.splitToDomains() }
        .distinctBy { it.lowercase() }
        .takeIf { it.isNotEmpty() }
        ?.joinToString(separator = ",")
