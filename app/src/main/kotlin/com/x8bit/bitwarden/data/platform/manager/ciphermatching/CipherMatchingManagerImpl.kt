package com.x8bit.bitwarden.data.platform.manager.ciphermatching

import com.bitwarden.core.data.manager.model.FlagKey
import com.bitwarden.vault.CipherListView
import com.bitwarden.vault.LoginUriView
import com.bitwarden.vault.UriMatchType
import com.x8bit.bitwarden.data.autofill.util.login
import com.x8bit.bitwarden.data.platform.manager.FeatureFlagManager
import com.x8bit.bitwarden.data.platform.manager.ResourceCacheManager
import com.x8bit.bitwarden.data.platform.repository.SettingsRepository
import com.x8bit.bitwarden.data.platform.util.firstWithTimeoutOrNull
import com.x8bit.bitwarden.data.platform.util.getDomainOrNull
import com.x8bit.bitwarden.data.platform.util.getHostOrNull
import com.x8bit.bitwarden.data.platform.util.getHostWithPortOrNull
import com.x8bit.bitwarden.data.platform.util.getWebHostFromAndroidUriOrNull
import com.x8bit.bitwarden.data.platform.util.hasPort
import com.x8bit.bitwarden.data.platform.util.isAndroidApp
import com.x8bit.bitwarden.data.platform.util.isDesktopAppUri
import com.x8bit.bitwarden.data.platform.util.regexOrNull
import com.x8bit.bitwarden.data.vault.repository.VaultRepository
import com.x8bit.bitwarden.data.vault.repository.model.DomainsData
import com.x8bit.bitwarden.ui.platform.feature.settings.autofill.util.toSdkUriMatchType
import kotlinx.coroutines.flow.mapNotNull

/**
 * The duration, in milliseconds, we should wait while retrieving domain data before we proceed.
 */
private const val GET_DOMAINS_TIMEOUT_MS: Long = 1_000L

/**
 * Matches a URI that has a scheme and a host but no path, query or fragment.
 */
private val HOST_ONLY_URI_REGEX =
    Regex("""^[a-z][a-z0-9+.-]*://[^/?#]+$""", RegexOption.IGNORE_CASE)

/**
 * The characters that can directly follow the host in a URI.
 */
private const val HOST_TERMINATORS: String = "/?#"

/**
 * The default [CipherMatchingManager] implementation. This class is responsible for matching
 * ciphers based on special criteria.
 */
internal class CipherMatchingManagerImpl(
    private val resourceCacheManager: ResourceCacheManager,
    private val settingsRepository: SettingsRepository,
    private val vaultRepository: VaultRepository,
    private val featureFlagManager: FeatureFlagManager,
) : CipherMatchingManager {
    override suspend fun filterCiphersForMatches(
        cipherListViews: List<CipherListView>,
        matchUri: String,
    ): List<CipherListView> {
        val equivalentDomainsData = vaultRepository
            .domainsStateFlow
            .mapNotNull { it.data }
            .firstWithTimeoutOrNull(timeMillis = GET_DOMAINS_TIMEOUT_MS)
            ?: return emptyList()

        val isAndroidApp = matchUri.isAndroidApp()
        val defaultUriMatchType = settingsRepository.defaultUriMatchType.toSdkUriMatchType()
        val domain = matchUri
            .getDomainOrNull(resourceCacheManager = resourceCacheManager)
            ?.lowercase()

        // Retrieve domains that are considered equivalent to the specified matchUri for cipher
        // comparison. If a cipher doesn't have a URI matching the matchUri, but matches a domain in
        // matchingDomains, it's considered a match.
        val matchingDomains = getMatchingDomains(
            domainsData = equivalentDomainsData,
            isAndroidApp = isAndroidApp,
            matchDomain = domain,
            matchUri = matchUri,
        )

        val exactMatchingCiphers = mutableListOf<CipherListView>()
        val fuzzyMatchingCiphers = mutableListOf<CipherListView>()

        val isDesktopAutoTypeEnabled = featureFlagManager.getFeatureFlag(
            key = FlagKey.DesktopAutoType,
        )
        cipherListViews
            .forEach { cipherListView ->
                val matchResult = checkForCipherMatch(
                    resourceCacheManager = resourceCacheManager,
                    cipherListView = cipherListView,
                    defaultUriMatchType = defaultUriMatchType,
                    isAndroidApp = isAndroidApp,
                    matchUri = matchUri,
                    matchingDomains = matchingDomains,
                    isDesktopAutoTypeEnabled = isDesktopAutoTypeEnabled,
                )

                when (matchResult) {
                    MatchResult.EXACT -> exactMatchingCiphers.add(cipherListView)
                    MatchResult.FUZZY -> fuzzyMatchingCiphers.add(cipherListView)
                    MatchResult.NONE -> Unit
                }
            }

        return exactMatchingCiphers + fuzzyMatchingCiphers
    }
}

/**
 * Returns a list of domains that match the specified domain. If the domain is contained within
 * the [DomainsData], this will return all matching domains. Otherwise, it will return
 * [matchDomain] or [matchUri] depending on [isAndroidApp].
 */
private fun getMatchingDomains(
    domainsData: DomainsData,
    isAndroidApp: Boolean,
    matchDomain: String?,
    matchUri: String,
): MatchingDomains {
    val androidAppWebHost = matchUri.getWebHostFromAndroidUriOrNull()
    val equivalentDomainsList = domainsData
        .equivalentDomains
        .plus(
            elements = domainsData
                .globalEquivalentDomains
                .map { it.domains },
        )

    val exactMatchDomains = mutableListOf<String>()
    val fuzzyMatchDomains = mutableListOf<String>()
    equivalentDomainsList
        .forEach { equivalentDomains ->
            when {
                isAndroidApp && equivalentDomains.contains(matchUri) -> {
                    exactMatchDomains.addAll(equivalentDomains)
                }

                isAndroidApp && equivalentDomains.contains(androidAppWebHost) -> {
                    fuzzyMatchDomains.addAll(equivalentDomains)
                }

                !isAndroidApp && equivalentDomains.contains(matchDomain) -> {
                    exactMatchDomains.addAll(equivalentDomains)
                }
            }
        }

    // If there are no equivalent domains, add a version of the original URI to the list.
    when {
        exactMatchDomains.isEmpty() && isAndroidApp -> exactMatchDomains.add(matchUri)
        exactMatchDomains.isEmpty() && matchDomain != null -> exactMatchDomains.add(matchDomain)
    }

    return MatchingDomains(
        exactMatches = exactMatchDomains,
        fuzzyMatches = fuzzyMatchDomains,
    )
}

/**
 * Check to see if [cipherListView] matches [matchUri] in some way. The returned [MatchResult] will
 * provide details on the match quality.
 *
 * @param cipherListView The cipher to be judged for a match.
 * @param resourceCacheManager The [ResourceCacheManager] for fetching cached resources.
 * @param defaultUriMatchType The global default [UriMatchType].
 * @param isAndroidApp Whether the [matchUri] belongs to an Android app.
 * @param matchingDomains The set of domains that match the domain of [matchUri].
 * @param matchUri The uri that this cipher is being matched to.
 * @param isDesktopAutoTypeEnabled Indicates that Desktop AutoType is enabled.
 */
@Suppress("LongParameterList")
private fun checkForCipherMatch(
    resourceCacheManager: ResourceCacheManager,
    cipherListView: CipherListView,
    defaultUriMatchType: UriMatchType,
    isAndroidApp: Boolean,
    matchingDomains: MatchingDomains,
    matchUri: String,
    isDesktopAutoTypeEnabled: Boolean,
): MatchResult {
    val matchResults = cipherListView
        .login
        ?.uris
        ?.map { loginUriView ->
            loginUriView.checkForMatch(
                resourceCacheManager = resourceCacheManager,
                defaultUriMatchType = defaultUriMatchType,
                isAndroidApp = isAndroidApp,
                matchingDomains = matchingDomains,
                matchUri = matchUri,
                isDesktopAutoTypeEnabled = isDesktopAutoTypeEnabled,
            )
        }

    return matchResults
        ?.firstOrNull { it == MatchResult.EXACT }
        ?: matchResults
            ?.firstOrNull { it == MatchResult.FUZZY }
        ?: MatchResult.NONE
}

/**
 * Check to see how well this [LoginUriView] matches [matchUri].
 *
 * @param resourceCacheManager The [ResourceCacheManager] for fetching cached resources.
 * @param defaultUriMatchType The global default [UriMatchType].
 * @param isAndroidApp Whether the [matchUri] belongs to an Android app.
 * @param matchingDomains The set of domains that match the domain of [matchUri].
 * @param matchUri The uri that this [LoginUriView] is being matched to.
 * @param isDesktopAutoTypeEnabled Indicates that Desktop AutoType is enabled.
 */
@Suppress("CyclomaticComplexMethod", "LongParameterList")
private fun LoginUriView.checkForMatch(
    resourceCacheManager: ResourceCacheManager,
    defaultUriMatchType: UriMatchType,
    isAndroidApp: Boolean,
    matchingDomains: MatchingDomains,
    matchUri: String,
    isDesktopAutoTypeEnabled: Boolean,
): MatchResult {
    val matchType = this.match ?: defaultUriMatchType
    val loginViewUri = this.uri

    // Desktop app URIs (such as Autotype pairings) are only used by the desktop app and must
    // never be used for matching.
    return if (!loginViewUri.isNullOrBlank() &&
        (!loginViewUri.isDesktopAppUri() || !isDesktopAutoTypeEnabled)
    ) {
        when (matchType) {
            UriMatchType.DOMAIN -> {
                checkUriForDomainMatch(
                    resourceCacheManager = resourceCacheManager,
                    isAndroidApp = isAndroidApp,
                    matchingDomains = matchingDomains,
                    uri = loginViewUri,
                )
            }

            UriMatchType.EXACT -> exactIfTrue(loginViewUri == matchUri)

            UriMatchType.HOST -> {
                if (loginViewUri.hasPort() && matchUri.hasPort()) {
                    val loginUriHost = loginViewUri.getHostWithPortOrNull()
                    val matchUriHost = matchUri.getHostWithPortOrNull()
                    exactIfTrue(matchUriHost != null && loginUriHost == matchUriHost)
                } else {
                    val loginUriHost = loginViewUri.getHostOrNull()
                    val matchUriHost = matchUri.getHostOrNull()
                    exactIfTrue(matchUriHost != null && loginUriHost == matchUriHost)
                }
            }

            UriMatchType.NEVER -> MatchResult.NONE

            UriMatchType.REGULAR_EXPRESSION -> {
                regexOrNull(loginViewUri, RegexOption.IGNORE_CASE)
                    ?.let { exactIfTrue(matchUri.matches(it)) }
                    ?: MatchResult.NONE
            }

            UriMatchType.STARTS_WITH -> exactIfTrue(matchUri.startsWithUri(loginViewUri))
        }
    } else {
        MatchResult.NONE
    }
}

/**
 * Check to see if [uri] matches [matchingDomains] in some way.
 */
private fun checkUriForDomainMatch(
    resourceCacheManager: ResourceCacheManager,
    isAndroidApp: Boolean,
    matchingDomains: MatchingDomains,
    uri: String,
): MatchResult = when {
    matchingDomains.exactMatches.contains(uri) -> MatchResult.EXACT
    isAndroidApp && matchingDomains.fuzzyMatches.contains(uri) -> MatchResult.FUZZY
    else -> {
        val domain = uri
            .getDomainOrNull(resourceCacheManager = resourceCacheManager)
            ?.lowercase()

        // We only care about fuzzy matches if we are isAndroidApp is true because the fuzzu
        // matches are generated using a app URI derived host.
        when {
            matchingDomains.exactMatches.contains(domain) -> MatchResult.EXACT
            isAndroidApp && matchingDomains.fuzzyMatches.contains(domain) -> MatchResult.FUZZY
            else -> MatchResult.NONE
        }
    }
}

/**
 * Whether this URI starts with [uri]. When [uri] has no path, query or fragment, its host must also
 * be the complete host of this URI.
 */
private fun String.startsWithUri(uri: String): Boolean =
    this.startsWith(uri) &&
        (!uri.matches(HOST_ONLY_URI_REGEX) ||
            this.length == uri.length ||
            this[uri.length] in HOST_TERMINATORS)

/**
 * Simple function to return [MatchResult.EXACT] if [condition] is true, and
 * [MatchResult.NONE] otherwise.
 */
private fun exactIfTrue(condition: Boolean): MatchResult =
    if (condition) MatchResult.EXACT else MatchResult.NONE

/**
 * A convenience data class for holding domain matches.
 */
private data class MatchingDomains(
    val exactMatches: List<String>,
    val fuzzyMatches: List<String>,
)

/**
 * A enum to represent the quality of a match.
 */
private enum class MatchResult {
    EXACT,
    FUZZY,
    NONE,
}
