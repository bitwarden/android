package com.x8bit.bitwarden.data.platform.manager.model

import com.bitwarden.network.model.SendAccessTypeJson
import com.bitwarden.network.model.SendTypeJson

/**
 * The effective, precedence-resolved Send policy for the active user, combining the legacy
 * DisableSend/SendOptions policies with the newer SendControls policy (type 21) per the
 * `pm-31885-send-controls` feature flag.
 *
 * When an organization has an active SendControls policy, that organization's legacy
 * DisableSend/SendOptions policies are ignored in favor of the SendControls values; other
 * organizations' legacy policies remain in effect.
 *
 * @property allowedDomains The allowed recipient email domains as a comma-separated list,
 * combined across every organization's active SendControls policy, or `null` if no organization
 * restricts recipient domains.
 * @property allowedSendTypes The types of Sends that are allowed to be created: the intersection
 * of the allowed types across every active SendControls policy that sets them, or `null` when none
 * does. When the intersection is empty, [disableSend] is `true`.
 * @property deletionHours The enforced number of hours until a Send is deleted, sourced from
 * whichever organization's active SendControls policy has the earliest revision date, if any.
 * @property disableHideEmail Whether the ability to hide one's email address on a Send should be
 * disabled.
 * @property disableSend Whether the ability to create and edit Sends should be disabled, either
 * because a policy disables Send or because the organizations' allowed Send types do not overlap.
 * @property whoCanAccess The access type Sends are restricted to, sourced the same way as
 * [deletionHours].
 */
data class EffectiveSendPolicy(
    val allowedDomains: String?,
    val allowedSendTypes: List<SendTypeJson>?,
    val deletionHours: Int?,
    val disableHideEmail: Boolean,
    val disableSend: Boolean,
    val whoCanAccess: SendAccessTypeJson?,
) {
    /**
     * Whether the policy prevents removing the password from an existing Send. Removing a password
     * makes a Send accessible to anyone with the link, which is not allowed when [whoCanAccess]
     * restricts access to anything other than [SendAccessTypeJson.ANY].
     */
    val disablesRemovePassword: Boolean
        get() = whoCanAccess != null && whoCanAccess != SendAccessTypeJson.ANY
}
