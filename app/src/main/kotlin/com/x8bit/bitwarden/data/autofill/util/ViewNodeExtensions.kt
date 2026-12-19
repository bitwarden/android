@file:Suppress("TooManyFunctions")

package com.x8bit.bitwarden.data.autofill.util

import android.app.assist.AssistStructure
import android.view.View
import android.view.autofill.AutofillId
import android.widget.EditText
import androidx.annotation.VisibleForTesting
import androidx.autofill.HintConstants
import com.bitwarden.ui.platform.base.util.orNullIfBlank
import com.x8bit.bitwarden.data.autofill.model.AutofillHint
import com.x8bit.bitwarden.data.autofill.model.AutofillView

/**
 * The default web URI scheme.
 */
private const val DEFAULT_SCHEME: String = "https"

/**
 * The W3C HTML `autocomplete="address-line2"` token, surfaced verbatim by Chrome in
 * [AssistStructure.ViewNode.getAutofillHints]. Kept as a raw string because no androidx
 * [HintConstants] value equals it — [HintConstants.AUTOFILL_HINT_POSTAL_ADDRESS_EXTENDED_ADDRESS]
 * is "extendedAddress", which Chrome does not emit.
 */
private const val AUTOFILL_HINT_ADDRESS_LINE_2: String = "address-line2"

/**
 * The supported autofill Android View hints that predate identity autofill.
 */
private val SUPPORTED_VIEW_HINTS: List<String> = listOf(
    // Chromium can pass HTML autocomplete tokens directly as Android autofill hints.
    "cc-exp-month",
    "cc-exp-year",
    "cc-exp",
    "cc-number",
    "cc-csc",
    "cc-name",
    "cc-type",
    View.AUTOFILL_HINT_CREDIT_CARD_EXPIRATION_MONTH,
    View.AUTOFILL_HINT_CREDIT_CARD_EXPIRATION_YEAR,
    View.AUTOFILL_HINT_CREDIT_CARD_EXPIRATION_DATE,
    View.AUTOFILL_HINT_CREDIT_CARD_NUMBER,
    View.AUTOFILL_HINT_CREDIT_CARD_SECURITY_CODE,
    View.AUTOFILL_HINT_EMAIL_ADDRESS,
    View.AUTOFILL_HINT_PASSWORD,
    View.AUTOFILL_HINT_USERNAME,
)

/**
 * The supported autofill Android View hints that are only meaningful for identity autofill.
 * Consulted only when identity autofill is enabled --
 * see [AssistStructure.ViewNode.toAutofillView].
 */
private val SUPPORTED_IDENTITY_VIEW_HINTS: List<String> = listOf(
    HintConstants.AUTOFILL_HINT_PERSON_NAME,
    HintConstants.AUTOFILL_HINT_PERSON_NAME_PREFIX,
    HintConstants.AUTOFILL_HINT_PERSON_NAME_GIVEN,
    HintConstants.AUTOFILL_HINT_PERSON_NAME_MIDDLE,
    HintConstants.AUTOFILL_HINT_PERSON_NAME_FAMILY,
    View.AUTOFILL_HINT_POSTAL_ADDRESS,
    HintConstants.AUTOFILL_HINT_POSTAL_ADDRESS_STREET_ADDRESS,
    HintConstants.AUTOFILL_HINT_POSTAL_ADDRESS_EXTENDED_ADDRESS,
    HintConstants.AUTOFILL_HINT_POSTAL_ADDRESS_APT_NUMBER,
    // Raw W3C `autocomplete` token Chrome reports verbatim; no androidx constant equals it.
    AUTOFILL_HINT_ADDRESS_LINE_2,
    HintConstants.AUTOFILL_HINT_POSTAL_ADDRESS_LOCALITY,
    HintConstants.AUTOFILL_HINT_POSTAL_ADDRESS_REGION,
    HintConstants.AUTOFILL_HINT_POSTAL_ADDRESS_COUNTRY,
    View.AUTOFILL_HINT_POSTAL_CODE,
    View.AUTOFILL_HINT_PHONE,
)

/**
 * Whether this [AssistStructure.ViewNode] represents an input field.
 */
private val AssistStructure.ViewNode.isInputField: Boolean
    get() {
        val isEditText = className
            ?.let {
                try {
                    Class.forName(it)
                } catch (_: ClassNotFoundException) {
                    null
                }
            }
            ?.let { EditText::class.java.isAssignableFrom(it) } == true
        return isEditText || htmlInfo.isInputField
    }

/**
 * Attempt to convert this [AssistStructure.ViewNode] into an [AutofillView]. If the view node
 * doesn't contain a valid autofillId, it isn't an a view setup for autofill, so we return null. If
 * it doesn't have a supported hint and isn't an input field, we also return null.
 */
fun AssistStructure.ViewNode.toAutofillView(
    parentWebsite: String?,
    isIdentityAutofillEnabled: Boolean,
    isAutofillImprovementsEnabled: Boolean,
): AutofillView? {
    val nonNullAutofillId = this.autofillId ?: return null
    val hint = this.supportedAutofillHint(
        isIdentityAutofillEnabled = isIdentityAutofillEnabled,
        isAutofillImprovementsEnabled = isAutofillImprovementsEnabled,
    )
    val isInput = this.isInputField
    if (hint == null && !isInput) return null

    // When a container (autofillType=NONE) is classified with a semantic hint, the container
    // itself cannot receive an autofill value. Redirect to the first autofillable child so the
    // fill reaches the inner EditText instead of silently failing on the wrapper.
    // The child's autofillType must also be used — the container's type=0 (NONE) would cause
    // buildFilledItemOrNull to return null and drop the field from the fill dataset entirely.
    val autofillableChild =
        if (hint != null && autofillType == View.AUTOFILL_TYPE_NONE) {
            findFirstAutofillableChild(
                isIdentityAutofillEnabled = isIdentityAutofillEnabled,
                isAutofillImprovementsEnabled = isAutofillImprovementsEnabled,
            )
        } else {
            null
        }
    // If that child classifies itself, let it. A container's classification usually comes from a
    // loose id or hint match (for example, an id like `username_password_ll`), so redirecting would
    // claim the child's autofillId for the container's classification and the child's own, more
    // specific classification would be dropped as a duplicate. Returning null is safe because a
    // container cannot be filled anyway, and its id is then simply ignored. `hasOwnHint` is only
    // ever true when the autofill improvements are enabled.
    if (autofillableChild?.hasOwnHint == true) return null
    val effectiveAutofillId = autofillableChild?.autofillId ?: nonNullAutofillId
    val effectiveAutofillType = autofillableChild?.autofillType ?: autofillType

    val autofillOptions = this
        .autofillOptions
        .orEmpty()
        .map { it.toString() }
    val autofillViewData = AutofillView.Data(
        autofillId = effectiveAutofillId,
        autofillOptions = autofillOptions,
        autofillType = effectiveAutofillType,
        isFocused = this.isFocused,
        textValue = this.autofillValue?.extractTextValue(),
        hasPasswordTerms = this.hasPasswordTerms(),
        website = this.website ?: parentWebsite,
    )
    return buildAutofillView(
        autofillOptions = autofillOptions,
        autofillViewData = autofillViewData,
        autofillHint = hint,
    )
}

/**
 * The first autofillable descendant of a container.
 *
 * @property hasOwnHint Whether the descendant classifies itself with a supported hint. When it
 * does, the container must not take over its [autofillId], see [toAutofillView]. This is only
 * looked up when the autofill improvements are enabled, and is false otherwise.
 */
private data class AutofillableChild(
    val autofillId: AutofillId,
    val autofillType: Int,
    val hasOwnHint: Boolean,
)

/**
 * Find the first descendant of this container that can receive an autofill value, and whether that
 * descendant classifies itself. [isIdentityAutofillEnabled] and [isAutofillImprovementsEnabled] are
 * needed because the descendant's own classification depends on them, the same as it does for any
 * other node. Whether the descendant classifies itself is only looked up when
 * [isAutofillImprovementsEnabled] is true.
 */
private fun AssistStructure.ViewNode.findFirstAutofillableChild(
    isIdentityAutofillEnabled: Boolean,
    isAutofillImprovementsEnabled: Boolean,
): AutofillableChild? {
    for (i in 0 until childCount) {
        val child = getChildAt(i)
        if (child.autofillType == View.AUTOFILL_TYPE_TEXT) {
            val id = child.autofillId ?: continue
            return AutofillableChild(
                autofillId = id,
                autofillType = child.autofillType,
                // A non-null hint means the child will be classified on its own when it is
                // traversed, so the container does not need to redirect to it.
                hasOwnHint = isAutofillImprovementsEnabled &&
                    child.supportedAutofillHint(
                        isIdentityAutofillEnabled = isIdentityAutofillEnabled,
                        isAutofillImprovementsEnabled = true,
                    ) != null,
            )
        }
        child
            .findFirstAutofillableChild(
                isIdentityAutofillEnabled = isIdentityAutofillEnabled,
                isAutofillImprovementsEnabled = isAutofillImprovementsEnabled,
            )
            ?.let { return it }
    }
    return null
}

/**
 * Builds an [AutofillView.Data] for this [AssistStructure.ViewNode] using the given [autofillId]
 * and [website].
 */
internal fun AssistStructure.ViewNode.toAutofillViewData(
    autofillId: AutofillId,
    website: String?,
): AutofillView.Data = AutofillView.Data(
    autofillId = autofillId,
    autofillOptions = autofillOptions?.map { it.toString() }.orEmpty(),
    autofillType = autofillType,
    isFocused = isFocused,
    textValue = autofillValue?.extractTextValue(),
    hasPasswordTerms = hasPasswordTerms(),
    website = website,
)

/**
 * The first supported autofill hint for this view node, or null if none are found. Identity
 * classification is gated on [isIdentityAutofillEnabled] so that, until identity fulfillment
 * ships, a node classifies exactly as it did before identity heuristics existed -- e.g. falling
 * through to [isUsernameField] rather than being claimed by an identity heuristic.
 */
@Suppress("CyclomaticComplexMethod")
private fun AssistStructure.ViewNode.supportedAutofillHint(
    isIdentityAutofillEnabled: Boolean,
    isAutofillImprovementsEnabled: Boolean,
): AutofillHint? = firstSupportedAutofillHintOrNull(
    isIdentityAutofillEnabled = isIdentityAutofillEnabled,
)
    ?: when {
        this.isLoginUsername(isAutofillImprovementsEnabled) -> AutofillHint.Login.USERNAME
        this.isLoginPassword(isAutofillImprovementsEnabled) -> AutofillHint.Login.PASSWORD
        this.isCardExpirationMonthField -> AutofillHint.Card.EXPIRATION_MONTH
        this.isCardExpirationYearField -> AutofillHint.Card.EXPIRATION_YEAR
        this.isCardExpirationDateField -> AutofillHint.Card.EXPIRATION_DATE
        this.isCardNumberField -> AutofillHint.Card.NUMBER
        this.isCardSecurityCodeField -> AutofillHint.Card.SECURITY_CODE
        this.isCardholderNameField -> AutofillHint.Card.CARDHOLDER
        this.isCardBrandField -> AutofillHint.Card.BRAND
        // Identity heuristics only below here; anything else would stop matching when the flag
        // is off. Add non-identity heuristics above this branch.
        !isIdentityAutofillEnabled -> null
        this.isPersonNameFullField -> AutofillHint.Identity.PERSON_NAME_FULL
        this.isPersonNamePrefixField -> AutofillHint.Identity.PERSON_NAME_PREFIX
        this.isPersonNameGivenField -> AutofillHint.Identity.PERSON_NAME_GIVEN
        this.isPersonNameMiddleField -> AutofillHint.Identity.PERSON_NAME_MIDDLE
        this.isPersonNameFamilyField -> AutofillHint.Identity.PERSON_NAME_FAMILY
        // Must be checked before isPostalAddressFullField: a line-2 name like "billing_address_2"
        // also substring-matches the postal-full terms, so the more specific check has to win.
        this.isAddressExtendedField -> AutofillHint.Identity.ADDRESS_EXTENDED
        this.isPostalAddressFullField -> AutofillHint.Identity.POSTAL_ADDRESS_FULL
        this.isAddressStreetField -> AutofillHint.Identity.ADDRESS_STREET
        this.isAddressLocalityField -> AutofillHint.Identity.ADDRESS_LOCALITY
        this.isAddressRegionField -> AutofillHint.Identity.ADDRESS_REGION
        this.isAddressCountryField -> AutofillHint.Identity.ADDRESS_COUNTRY
        this.isPostalCodeField -> AutofillHint.Identity.POSTAL_CODE
        this.isPhoneField -> AutofillHint.Login.USERNAME
        this.isCompanyField -> AutofillHint.Identity.COMPANY
        this.isSsnField -> AutofillHint.Identity.SSN
        this.isPassportNumberField -> AutofillHint.Identity.PASSPORT_NUMBER
        this.isLicenseNumberField -> AutofillHint.Identity.LICENSE_NUMBER
        else -> null
    }

/**
 * Get the first supported autofill hint from the view node's autofillHints, or null if none are
 * found. [SUPPORTED_IDENTITY_VIEW_HINTS] is only consulted when [isIdentityAutofillEnabled] is
 * true.
 */
private fun AssistStructure.ViewNode.firstSupportedAutofillHintOrNull(
    isIdentityAutofillEnabled: Boolean,
): AutofillHint? {
    val supportedHints = if (isIdentityAutofillEnabled) {
        SUPPORTED_VIEW_HINTS + SUPPORTED_IDENTITY_VIEW_HINTS
    } else {
        SUPPORTED_VIEW_HINTS
    }
    return autofillHints
        ?.firstOrNull { supportedHints.contains(it) }
        ?.toBitwardenAutofillHintOrNull()
}

private fun String.toBitwardenAutofillHintOrNull(): AutofillHint? =
    when (this) {
        View.AUTOFILL_HINT_CREDIT_CARD_EXPIRATION_MONTH,
        "cc-exp-month",
            -> AutofillHint.Card.EXPIRATION_MONTH

        View.AUTOFILL_HINT_CREDIT_CARD_EXPIRATION_YEAR,
        "cc-exp-year",
            -> AutofillHint.Card.EXPIRATION_YEAR

        View.AUTOFILL_HINT_CREDIT_CARD_EXPIRATION_DATE,
        "cc-exp",
            -> AutofillHint.Card.EXPIRATION_DATE

        View.AUTOFILL_HINT_CREDIT_CARD_NUMBER,
        "cc-number",
            -> AutofillHint.Card.NUMBER

        View.AUTOFILL_HINT_CREDIT_CARD_SECURITY_CODE,
        "cc-csc",
            -> AutofillHint.Card.SECURITY_CODE

        "cc-name" -> AutofillHint.Card.CARDHOLDER
        "cc-type" -> AutofillHint.Card.BRAND
        View.AUTOFILL_HINT_PASSWORD -> AutofillHint.Login.PASSWORD
        View.AUTOFILL_HINT_EMAIL_ADDRESS,
        View.AUTOFILL_HINT_USERNAME,
            -> AutofillHint.Login.USERNAME

        HintConstants.AUTOFILL_HINT_PERSON_NAME -> AutofillHint.Identity.PERSON_NAME_FULL
        HintConstants.AUTOFILL_HINT_PERSON_NAME_PREFIX -> AutofillHint.Identity.PERSON_NAME_PREFIX
        HintConstants.AUTOFILL_HINT_PERSON_NAME_GIVEN -> AutofillHint.Identity.PERSON_NAME_GIVEN
        HintConstants.AUTOFILL_HINT_PERSON_NAME_MIDDLE -> AutofillHint.Identity.PERSON_NAME_MIDDLE
        HintConstants.AUTOFILL_HINT_PERSON_NAME_FAMILY -> AutofillHint.Identity.PERSON_NAME_FAMILY
        View.AUTOFILL_HINT_POSTAL_ADDRESS -> AutofillHint.Identity.POSTAL_ADDRESS_FULL
        HintConstants.AUTOFILL_HINT_POSTAL_ADDRESS_STREET_ADDRESS -> {
            AutofillHint.Identity.ADDRESS_STREET
        }

        HintConstants.AUTOFILL_HINT_POSTAL_ADDRESS_EXTENDED_ADDRESS,
        HintConstants.AUTOFILL_HINT_POSTAL_ADDRESS_APT_NUMBER,
        AUTOFILL_HINT_ADDRESS_LINE_2,
            -> {
            AutofillHint.Identity.ADDRESS_EXTENDED
        }

        HintConstants.AUTOFILL_HINT_POSTAL_ADDRESS_LOCALITY -> {
            AutofillHint.Identity.ADDRESS_LOCALITY
        }

        HintConstants.AUTOFILL_HINT_POSTAL_ADDRESS_REGION -> AutofillHint.Identity.ADDRESS_REGION
        HintConstants.AUTOFILL_HINT_POSTAL_ADDRESS_COUNTRY -> {
            AutofillHint.Identity.ADDRESS_COUNTRY
        }

        View.AUTOFILL_HINT_POSTAL_CODE -> AutofillHint.Identity.POSTAL_CODE
        View.AUTOFILL_HINT_PHONE -> AutofillHint.Login.USERNAME

        else -> null
    }

/**
 * Attempt to convert this [AssistStructure.ViewNode] and [autofillViewData] into an [AutofillView],
 * dispatching to [buildCardView], [buildLoginView] or [buildIdentityView] by [autofillHint]
 * category.
 */
private fun AssistStructure.ViewNode.buildAutofillView(
    autofillOptions: List<String>,
    autofillViewData: AutofillView.Data,
    autofillHint: AutofillHint?,
): AutofillView = when (autofillHint) {
    is AutofillHint.Card -> {
        buildCardView(
            autofillOptions = autofillOptions,
            autofillViewData = autofillViewData,
            autofillHint = autofillHint,
        )
    }

    is AutofillHint.Login -> {
        buildLoginView(
            autofillViewData = autofillViewData,
            autofillHint = autofillHint,
        )
    }

    is AutofillHint.Identity -> {
        buildIdentityView(
            autofillViewData = autofillViewData,
            autofillHint = autofillHint,
        )
    }

    null -> {
        AutofillView.Unused(data = autofillViewData)
    }
}

/**
 * Whether this [AssistStructure.ViewNode] is a username field, using the checks of the autofill
 * improvements when [isAutofillImprovementsEnabled] is true and the original checks when it is
 * false. This is the one place that chooses between them.
 */
private fun AssistStructure.ViewNode.isLoginUsername(
    isAutofillImprovementsEnabled: Boolean,
): Boolean =
    if (isAutofillImprovementsEnabled) isUsernameFieldWithImprovements else isUsernameField

/**
 * Whether this [AssistStructure.ViewNode] is a password field, using the checks of the autofill
 * improvements when [isAutofillImprovementsEnabled] is true and the original checks when it is
 * false. This is the one place that chooses between them.
 */
private fun AssistStructure.ViewNode.isLoginPassword(
    isAutofillImprovementsEnabled: Boolean,
): Boolean =
    if (isAutofillImprovementsEnabled) isPasswordFieldWithImprovements else isPasswordField

/**
 * Check whether this [AssistStructure.ViewNode] represents a password field.
 */
@VisibleForTesting(otherwise = VisibleForTesting.PRIVATE)
internal val AssistStructure.ViewNode.isPasswordField: Boolean
    get() = isPasswordField(
        isUsernameField = this.isUsernameField,
        isPasswordInputType = this.inputType.isPasswordInputType,
    )

/**
 * Check whether this [AssistStructure.ViewNode] represents a password field, with the checks of
 * the autofill improvements: a password input type needs the text class, and a field labelled as a
 * username by its content description is not a password.
 */
@VisibleForTesting(otherwise = VisibleForTesting.PRIVATE)
internal val AssistStructure.ViewNode.isPasswordFieldWithImprovements: Boolean
    get() = isPasswordField(
        isUsernameField = this.isUsernameFieldWithImprovements,
        isPasswordInputType = this.inputType.isTextClassPasswordInputType,
    )

/**
 * The password field check that [isPasswordField] and [isPasswordFieldWithImprovements] share. They
 * only differ in how the username check and the input type check are made.
 */
private fun AssistStructure.ViewNode.isPasswordField(
    isUsernameField: Boolean,
    isPasswordInputType: Boolean,
): Boolean {
    if (isPasswordInputType && !this.containsIgnoredHintTerms() && !isUsernameField) {
        return true
    }

    return hint?.containsAnyTerms(SUPPORTED_RAW_PASSWORD_HINTS) == true ||
        htmlInfo.isPasswordField()
}

/**
 * Check whether this [AssistStructure.ViewNode] includes any password specific terms.
 */
@VisibleForTesting(otherwise = VisibleForTesting.PRIVATE)
internal fun AssistStructure.ViewNode.hasPasswordTerms(): Boolean =
    this.idEntry?.containsAnyTerms(SUPPORTED_RAW_PASSWORD_HINTS) == true ||
        this.hint?.containsAnyTerms(SUPPORTED_RAW_PASSWORD_HINTS) == true ||
        this.htmlInfo.hints().any { it.containsAnyTerms(SUPPORTED_RAW_PASSWORD_HINTS) }

/**
 * Check whether this [AssistStructure.ViewNode] represents a username field.
 */
@VisibleForTesting(otherwise = VisibleForTesting.PRIVATE)
internal val AssistStructure.ViewNode.isUsernameField: Boolean
    get() = inputType.isUsernameInputType ||
        idEntry?.containsAnyTerms(SUPPORTED_RAW_USERNAME_HINTS) == true ||
        hint?.containsAnyTerms(SUPPORTED_RAW_USERNAME_HINTS) == true ||
        htmlInfo.isUsernameField()

/**
 * Check whether this [AssistStructure.ViewNode] represents a username field, with the checks of
 * the autofill improvements: [isUsernameField], or an input labelled as a username by its content
 * description.
 */
@VisibleForTesting(otherwise = VisibleForTesting.PRIVATE)
internal val AssistStructure.ViewNode.isUsernameFieldWithImprovements: Boolean
    get() = isUsernameField || hasUsernameContentDescription

/**
 * Check whether this [AssistStructure.ViewNode] is an input that is labelled as a username only
 * through its content description. Some apps (for example Mazda Financial Services) leave the hint
 * and id empty, so without this the field has no signal and no suggestion is offered when it is the
 * only login field in the structure. Only input fields are considered so that a plain `TextView`
 * label with the same description is not mistaken for the field itself.
 *
 * A content description is free text, so a password field can mention a username term too (for
 * example "Email address password"). A field with a password input type, or a description that
 * also contains a password term, is therefore not treated as a username here.
 */
private val AssistStructure.ViewNode.hasUsernameContentDescription: Boolean
    get() {
        if (!isInputField || inputType.isTextClassPasswordInputType) return false
        val description = contentDescription?.toString() ?: return false
        return description.containsAnyTerms(SUPPORTED_RAW_USERNAME_HINTS) &&
            !description.containsAnyTerms(SUPPORTED_RAW_PASSWORD_HINTS)
    }

/**
 * Check whether this [AssistStructure.ViewNode] represents a card expiration month field.
 */
@VisibleForTesting(otherwise = VisibleForTesting.PRIVATE)
internal val AssistStructure.ViewNode.isCardExpirationMonthField: Boolean
    get() = idEntry?.matchesAnyExpressions(SUPPORTED_RAW_CARD_EXP_MONTH_HINT_PATTERNS) == true ||
        hint?.matchesAnyExpressions(SUPPORTED_RAW_CARD_EXP_MONTH_HINT_PATTERNS) == true ||
        htmlInfo.isCardExpirationMonthField()

/**
 * Check whether this [AssistStructure.ViewNode] represents a card expiration year field.
 */
@VisibleForTesting(otherwise = VisibleForTesting.PRIVATE)
internal val AssistStructure.ViewNode.isCardExpirationYearField: Boolean
    get() = idEntry?.matchesAnyExpressions(SUPPORTED_RAW_CARD_EXP_YEAR_HINT_PATTERNS) == true ||
        hint?.matchesAnyExpressions(SUPPORTED_RAW_CARD_EXP_YEAR_HINT_PATTERNS) == true ||
        htmlInfo.isCardExpirationYearField()

/**
 * Check whether this [AssistStructure.ViewNode] represents a card expiration date field.
 */
@VisibleForTesting(otherwise = VisibleForTesting.PRIVATE)
internal val AssistStructure.ViewNode.isCardExpirationDateField: Boolean
    get() = idEntry?.matchesAnyExpressions(SUPPORTED_RAW_CARD_EXP_DATE_HINT_PATTERNS) == true ||
        hint?.matchesAnyExpressions(SUPPORTED_RAW_CARD_EXP_DATE_HINT_PATTERNS) == true ||
        htmlInfo.isCardExpirationDateField()

/**
 * Check whether this [AssistStructure.ViewNode] represents a card number field based.
 */
@VisibleForTesting(otherwise = VisibleForTesting.PRIVATE)
internal val AssistStructure.ViewNode.isCardNumberField: Boolean
    get() = idEntry?.matchesAnyExpressions(SUPPORTED_RAW_CARD_NUMBER_HINT_PATTERNS) == true ||
        hint?.matchesAnyExpressions(SUPPORTED_RAW_CARD_NUMBER_HINT_PATTERNS) == true ||
        htmlInfo.isCardNumberField()

/**
 * Check whether this [AssistStructure.ViewNode] represents a card security code field based.
 */
@VisibleForTesting(otherwise = VisibleForTesting.PRIVATE)
internal val AssistStructure.ViewNode.isCardSecurityCodeField: Boolean
    get() =
        idEntry?.matchesAnyExpressions(SUPPORTED_RAW_CARD_SECURITY_CODE_HINT_PATTERNS) == true ||
            hint?.matchesAnyExpressions(SUPPORTED_RAW_CARD_SECURITY_CODE_HINT_PATTERNS) == true ||
            htmlInfo.isCardSecurityCodeField()

/**
 * Check whether this [AssistStructure.ViewNode] represents a cardholder name field based.
 */
@VisibleForTesting(otherwise = VisibleForTesting.PRIVATE)
internal val AssistStructure.ViewNode.isCardholderNameField: Boolean
    get() = idEntry?.matchesAnyExpressions(SUPPORTED_RAW_CARDHOLDER_NAME_HINT_PATTERNS) == true ||
        hint?.matchesAnyExpressions(SUPPORTED_RAW_CARDHOLDER_NAME_HINT_PATTERNS) == true ||
        htmlInfo.isCardholderNameField()

/**
 * Check whether this [AssistStructure.ViewNode] represents a card brand field.
 */
@VisibleForTesting(otherwise = VisibleForTesting.PRIVATE)
internal val AssistStructure.ViewNode.isCardBrandField: Boolean
    get() = idEntry
        ?.toLowerCaseAndStripNonAlpha()
        ?.containsAnyTerms(SUPPORTED_RAW_CARD_BRAND_HINTS) == true ||
        hint
            ?.toLowerCaseAndStripNonAlpha()
            ?.containsAnyTerms(SUPPORTED_RAW_CARD_BRAND_HINTS) == true ||
        htmlInfo.isCardBrandField()

/**
 * Check whether this [AssistStructure.ViewNode] represents an email field. Kept separate from
 * [isUsernameField] so an email-hinted or email-heuristic field can be independently offered as
 * an identity candidate alongside the existing username classification.
 */
@VisibleForTesting(otherwise = VisibleForTesting.PRIVATE)
internal val AssistStructure.ViewNode.isEmailField: Boolean
    get() = autofillHints?.contains(View.AUTOFILL_HINT_EMAIL_ADDRESS) == true ||
        idEntry
            ?.toLowerCaseAndStripNonAlpha()
            ?.containsAnyTerms(SUPPORTED_RAW_EMAIL_HINTS) == true ||
        hint
            ?.toLowerCaseAndStripNonAlpha()
            ?.containsAnyTerms(SUPPORTED_RAW_EMAIL_HINTS) == true ||
        htmlInfo.isEmailField()

/**
 * Check whether this [AssistStructure.ViewNode] represents a full person name field.
 */
@VisibleForTesting(otherwise = VisibleForTesting.PRIVATE)
internal val AssistStructure.ViewNode.isPersonNameFullField: Boolean
    get() = idEntry
        ?.toLowerCaseAndStripNonAlpha()
        ?.containsAnyTerms(SUPPORTED_RAW_PERSON_NAME_FULL_HINTS) == true ||
        hint
            ?.toLowerCaseAndStripNonAlpha()
            ?.containsAnyTerms(SUPPORTED_RAW_PERSON_NAME_FULL_HINTS) == true ||
        htmlInfo.isPersonNameFullField()

/**
 * Check whether this [AssistStructure.ViewNode] represents a person name prefix field.
 */
@VisibleForTesting(otherwise = VisibleForTesting.PRIVATE)
internal val AssistStructure.ViewNode.isPersonNamePrefixField: Boolean
    get() = idEntry
        ?.toLowerCaseAndStripNonAlpha()
        ?.containsAnyTerms(SUPPORTED_RAW_PERSON_NAME_PREFIX_HINTS) == true ||
        hint
            ?.toLowerCaseAndStripNonAlpha()
            ?.containsAnyTerms(SUPPORTED_RAW_PERSON_NAME_PREFIX_HINTS) == true ||
        htmlInfo.isPersonNamePrefixField()

/**
 * Check whether this [AssistStructure.ViewNode] represents a given (first) name field.
 */
@VisibleForTesting(otherwise = VisibleForTesting.PRIVATE)
internal val AssistStructure.ViewNode.isPersonNameGivenField: Boolean
    get() = idEntry
        ?.toLowerCaseAndStripNonAlpha()
        ?.containsAnyTerms(SUPPORTED_RAW_PERSON_NAME_GIVEN_HINTS) == true ||
        hint
            ?.toLowerCaseAndStripNonAlpha()
            ?.containsAnyTerms(SUPPORTED_RAW_PERSON_NAME_GIVEN_HINTS) == true ||
        htmlInfo.isPersonNameGivenField()

/**
 * Check whether this [AssistStructure.ViewNode] represents a middle name field.
 */
@VisibleForTesting(otherwise = VisibleForTesting.PRIVATE)
internal val AssistStructure.ViewNode.isPersonNameMiddleField: Boolean
    get() = idEntry
        ?.toLowerCaseAndStripNonAlpha()
        ?.containsAnyTerms(SUPPORTED_RAW_PERSON_NAME_MIDDLE_HINTS) == true ||
        hint
            ?.toLowerCaseAndStripNonAlpha()
            ?.containsAnyTerms(SUPPORTED_RAW_PERSON_NAME_MIDDLE_HINTS) == true ||
        htmlInfo.isPersonNameMiddleField()

/**
 * Check whether this [AssistStructure.ViewNode] represents a family (last) name field.
 */
@VisibleForTesting(otherwise = VisibleForTesting.PRIVATE)
internal val AssistStructure.ViewNode.isPersonNameFamilyField: Boolean
    get() = idEntry
        ?.toLowerCaseAndStripNonAlpha()
        ?.containsAnyTerms(SUPPORTED_RAW_PERSON_NAME_FAMILY_HINTS) == true ||
        hint
            ?.toLowerCaseAndStripNonAlpha()
            ?.containsAnyTerms(SUPPORTED_RAW_PERSON_NAME_FAMILY_HINTS) == true ||
        htmlInfo.isPersonNameFamilyField()

/**
 * Check whether this [AssistStructure.ViewNode] represents a full postal address field.
 */
@VisibleForTesting(otherwise = VisibleForTesting.PRIVATE)
internal val AssistStructure.ViewNode.isPostalAddressFullField: Boolean
    get() = idEntry
        ?.toLowerCaseAndStripNonAlpha()
        ?.containsAnyTerms(SUPPORTED_RAW_POSTAL_ADDRESS_FULL_HINTS) == true ||
        hint
            ?.toLowerCaseAndStripNonAlpha()
            ?.containsAnyTerms(SUPPORTED_RAW_POSTAL_ADDRESS_FULL_HINTS) == true ||
        htmlInfo.isPostalAddressFullField()

/**
 * Check whether this [AssistStructure.ViewNode] represents a street address field.
 */
@VisibleForTesting(otherwise = VisibleForTesting.PRIVATE)
internal val AssistStructure.ViewNode.isAddressStreetField: Boolean
    get() = idEntry
        ?.toLowerCaseAndStripNonAlpha()
        ?.containsAnyTerms(SUPPORTED_RAW_ADDRESS_STREET_HINTS) == true ||
        hint
            ?.toLowerCaseAndStripNonAlpha()
            ?.containsAnyTerms(SUPPORTED_RAW_ADDRESS_STREET_HINTS) == true ||
        htmlInfo.isAddressStreetField()

/**
 * Check whether this [AssistStructure.ViewNode] represents an extended/secondary address (e.g.
 * apartment, suite, unit) field.
 */
@VisibleForTesting(otherwise = VisibleForTesting.PRIVATE)
internal val AssistStructure.ViewNode.isAddressExtendedField: Boolean
    get() = idEntry
        ?.toLowerCaseAndStripNonAlphanumeric()
        ?.containsAnyTerms(SUPPORTED_RAW_ADDRESS_EXTENDED_HINTS) == true ||
        hint
            ?.toLowerCaseAndStripNonAlphanumeric()
            ?.containsAnyTerms(SUPPORTED_RAW_ADDRESS_EXTENDED_HINTS) == true ||
        htmlInfo.isAddressExtendedField()

/**
 * Check whether this [AssistStructure.ViewNode] represents a locality (city) field.
 */
@VisibleForTesting(otherwise = VisibleForTesting.PRIVATE)
internal val AssistStructure.ViewNode.isAddressLocalityField: Boolean
    get() = idEntry
        ?.toLowerCaseAndStripNonAlpha()
        ?.containsAnyTerms(SUPPORTED_RAW_ADDRESS_LOCALITY_HINTS) == true ||
        hint
            ?.toLowerCaseAndStripNonAlpha()
            ?.containsAnyTerms(SUPPORTED_RAW_ADDRESS_LOCALITY_HINTS) == true ||
        htmlInfo.isAddressLocalityField()

/**
 * Check whether this [AssistStructure.ViewNode] represents a region (state/province) field.
 */
@VisibleForTesting(otherwise = VisibleForTesting.PRIVATE)
internal val AssistStructure.ViewNode.isAddressRegionField: Boolean
    get() = idEntry
        ?.toLowerCaseAndStripNonAlpha()
        ?.containsAnyTerms(SUPPORTED_RAW_ADDRESS_REGION_HINTS) == true ||
        hint
            ?.toLowerCaseAndStripNonAlpha()
            ?.containsAnyTerms(SUPPORTED_RAW_ADDRESS_REGION_HINTS) == true ||
        htmlInfo.isAddressRegionField()

/**
 * Check whether this [AssistStructure.ViewNode] represents a country field.
 */
@VisibleForTesting(otherwise = VisibleForTesting.PRIVATE)
internal val AssistStructure.ViewNode.isAddressCountryField: Boolean
    get() = idEntry
        ?.toLowerCaseAndStripNonAlpha()
        ?.containsAnyTerms(SUPPORTED_RAW_ADDRESS_COUNTRY_HINTS) == true ||
        hint
            ?.toLowerCaseAndStripNonAlpha()
            ?.containsAnyTerms(SUPPORTED_RAW_ADDRESS_COUNTRY_HINTS) == true ||
        htmlInfo.isAddressCountryField()

/**
 * Check whether this [AssistStructure.ViewNode] represents a postal code field.
 */
@VisibleForTesting(otherwise = VisibleForTesting.PRIVATE)
internal val AssistStructure.ViewNode.isPostalCodeField: Boolean
    get() = idEntry
        ?.toLowerCaseAndStripNonAlpha()
        ?.containsAnyTerms(SUPPORTED_RAW_POSTAL_CODE_HINTS) == true ||
        hint
            ?.toLowerCaseAndStripNonAlpha()
            ?.containsAnyTerms(SUPPORTED_RAW_POSTAL_CODE_HINTS) == true ||
        htmlInfo.isPostalCodeField()

/**
 * Check whether this [AssistStructure.ViewNode] represents a phone number field.
 */
@VisibleForTesting(otherwise = VisibleForTesting.PRIVATE)
internal val AssistStructure.ViewNode.isPhoneField: Boolean
    get() = autofillHints?.contains(View.AUTOFILL_HINT_PHONE) == true ||
        idEntry
            ?.toLowerCaseAndStripNonAlpha()
            ?.containsAnyTerms(SUPPORTED_RAW_PHONE_HINTS) == true ||
        hint
            ?.toLowerCaseAndStripNonAlpha()
            ?.containsAnyTerms(SUPPORTED_RAW_PHONE_HINTS) == true ||
        htmlInfo.isPhoneField()

/**
 * Check whether this [AssistStructure.ViewNode] represents a company field.
 */
@VisibleForTesting(otherwise = VisibleForTesting.PRIVATE)
internal val AssistStructure.ViewNode.isCompanyField: Boolean
    get() = idEntry
        ?.toLowerCaseAndStripNonAlpha()
        ?.containsAnyTerms(SUPPORTED_RAW_COMPANY_HINTS) == true ||
        hint
            ?.toLowerCaseAndStripNonAlpha()
            ?.containsAnyTerms(SUPPORTED_RAW_COMPANY_HINTS) == true ||
        htmlInfo.isCompanyField()

/**
 * Check whether this [AssistStructure.ViewNode] represents a social security number field.
 */
@VisibleForTesting(otherwise = VisibleForTesting.PRIVATE)
internal val AssistStructure.ViewNode.isSsnField: Boolean
    get() = idEntry
        ?.toLowerCaseAndStripNonAlpha()
        ?.containsAnyTerms(SUPPORTED_RAW_SSN_HINTS) == true ||
        hint
            ?.toLowerCaseAndStripNonAlpha()
            ?.containsAnyTerms(SUPPORTED_RAW_SSN_HINTS) == true ||
        htmlInfo.isSsnField()

/**
 * Check whether this [AssistStructure.ViewNode] represents a passport number field.
 */
@VisibleForTesting(otherwise = VisibleForTesting.PRIVATE)
internal val AssistStructure.ViewNode.isPassportNumberField: Boolean
    get() = idEntry
        ?.toLowerCaseAndStripNonAlpha()
        ?.containsAnyTerms(SUPPORTED_RAW_PASSPORT_HINTS) == true ||
        hint
            ?.toLowerCaseAndStripNonAlpha()
            ?.containsAnyTerms(SUPPORTED_RAW_PASSPORT_HINTS) == true ||
        htmlInfo.isPassportNumberField()

/**
 * Check whether this [AssistStructure.ViewNode] represents a license number field.
 */
@VisibleForTesting(otherwise = VisibleForTesting.PRIVATE)
internal val AssistStructure.ViewNode.isLicenseNumberField: Boolean
    get() = idEntry
        ?.toLowerCaseAndStripNonAlpha()
        ?.containsAnyTerms(SUPPORTED_RAW_LICENSE_HINTS) == true ||
        hint
            ?.toLowerCaseAndStripNonAlpha()
            ?.containsAnyTerms(SUPPORTED_RAW_LICENSE_HINTS) == true ||
        htmlInfo.isLicenseNumberField()

/**
 * Check whether this [AssistStructure.ViewNode] contains any ignored hint terms.
 */
private fun AssistStructure.ViewNode.containsIgnoredHintTerms(): Boolean =
    this.idEntry?.containsAnyTerms(IGNORED_RAW_HINTS) == true ||
        this.hint?.containsAnyTerms(IGNORED_RAW_HINTS) == true ||
        this.htmlInfo.hints().any { it.containsAnyTerms(IGNORED_RAW_HINTS) }

/**
 * The website that this [AssistStructure.ViewNode] is a part of representing.
 */
val AssistStructure.ViewNode.website: String?
    get() = this
        .webDomain
        .takeUnless { it?.isBlank() == true }
        ?.let { webDomain ->
            val webScheme = this
                .webScheme
                .orNullIfBlank()
                ?: DEFAULT_SCHEME

            buildUri(
                domain = webDomain,
                scheme = webScheme,
            )
        }
