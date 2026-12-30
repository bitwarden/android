package com.bitwarden.network.service

import com.bitwarden.core.data.util.asFailure
import com.bitwarden.network.api.DigitalAssetLinkApi
import com.bitwarden.network.api.DigitalAssetLinkStatementsApi
import com.bitwarden.network.model.DigitalAssetLinkCheckResponseJson
import com.bitwarden.network.util.isTimeoutError
import com.bitwarden.network.util.toResult
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull

private const val ASSET_LINK_STATEMENTS_PATH = "/.well-known/assetlinks.json"
private const val ANDROID_APP_NAMESPACE = "android_app"

/**
 * Primary implementation of [DigitalAssetLinkService].
 */
internal class DigitalAssetLinkServiceImpl(
    private val digitalAssetLinkApi: DigitalAssetLinkApi,
    private val digitalAssetLinkStatementsApi: DigitalAssetLinkStatementsApi,
) : DigitalAssetLinkService {

    override suspend fun checkDigitalAssetLinksRelations(
        sourceWebSite: String,
        targetPackageName: String,
        targetCertificateFingerprint: String,
        relations: List<String>,
    ): Result<DigitalAssetLinkCheckResponseJson> {
        val result = digitalAssetLinkApi
            .checkDigitalAssetLinksRelations(
                sourceWebSite = sourceWebSite,
                targetPackageName = targetPackageName,
                targetCertificateFingerprint = targetCertificateFingerprint,
                relations = relations,
            )
            .toResult()
        if (!result.exceptionOrNull().isTimeoutError()) return result

        return checkWebsiteStatements(
            sourceWebSite = sourceWebSite,
            targetPackageName = targetPackageName,
            targetCertificateFingerprint = targetCertificateFingerprint,
            relations = relations,
        )
    }

    private suspend fun checkWebsiteStatements(
        sourceWebSite: String,
        targetPackageName: String,
        targetCertificateFingerprint: String,
        relations: List<String>,
    ): Result<DigitalAssetLinkCheckResponseJson> {
        val sourceUrl = sourceWebSite
            .toHttpUrlOrNull()
            ?.takeIf { url ->
                val isRootUrl = url.encodedPath == "/" && url.query == null && url.fragment == null
                val hasCredentials = url.username.isNotEmpty() || url.password.isNotEmpty()
                url.isHttps && isRootUrl && !hasCredentials
            }
            ?: return IllegalArgumentException("Expected an HTTPS Digital Asset Links origin")
                .asFailure()
        val statementsUrl = sourceUrl.newBuilder().encodedPath(ASSET_LINK_STATEMENTS_PATH).build()
        return digitalAssetLinkStatementsApi
            .getStatements(url = statementsUrl)
            .toResult()
            .map { statements ->
                val grantedRelations = statements
                    .asSequence()
                    .filter { statement ->
                        val target = statement.target
                        target?.namespace == ANDROID_APP_NAMESPACE &&
                            target.packageName == targetPackageName &&
                            target.certificateFingerprints.any {
                                it.equals(targetCertificateFingerprint, ignoreCase = true)
                            }
                    }
                    .flatMap { it.relations }
                    .toSet()
                DigitalAssetLinkCheckResponseJson(
                    linked = targetCertificateFingerprint.isNotBlank() &&
                        relations.isNotEmpty() &&
                        grantedRelations.containsAll(relations),
                    maxAge = null,
                    debugString = null,
                )
            }
    }
}
