package com.x8bit.bitwarden.data.platform.manager.sdk

import com.bitwarden.core.ClientSettings
import com.bitwarden.core.DeviceType
import com.bitwarden.data.datasource.disk.ConfigDiskSource
import com.bitwarden.network.interceptor.BaseUrlsProvider
import com.bitwarden.network.model.BitwardenServiceClientConfig
import com.bitwarden.network.provider.AppIdProvider
import com.x8bit.bitwarden.data.auth.datasource.disk.AuthDiskSource
import com.x8bit.bitwarden.data.platform.datasource.disk.CookieDiskSource
import com.x8bit.bitwarden.data.vault.datasource.disk.VaultDiskSource
import io.mockk.mockk
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNotEquals
import org.junit.jupiter.api.Test
import java.time.Clock
import java.time.Instant
import java.time.ZoneOffset

class SdkRepositoryFactoryTests {

    private val vaultDiskSource: VaultDiskSource = mockk()
    private val cookieDiskSource: CookieDiskSource = mockk()
    private val configDiskSource: ConfigDiskSource = mockk()
    private val authDiskSource: AuthDiskSource = mockk()
    private val serviceClientConfig: BitwardenServiceClientConfig = BitwardenServiceClientConfig(
        clientData = BitwardenServiceClientConfig.ClientData(
            userAgent = USER_AGENT,
            clientName = CLIENT_NAME,
            clientVersion = CLIENT_VERSION,
        ),
        appIdProvider = object : AppIdProvider {
            override val uniqueAppId: String get() = UNIQUE_APP_ID
        },
        baseUrlsProvider = object : BaseUrlsProvider {
            override fun getBaseApiUrl(): String = BASE_API_URL
            override fun getBaseIdentityUrl(): String = BASE_IDENTITY_URL
            override fun getBaseEventsUrl(): String = BASE_EVENTS_URL
            override fun getBaseApiUrl(userId: String): String? =
                OWNER_API_URL.takeIf { userId == KNOWN_USER_ID }

            override fun getBaseIdentityUrl(userId: String): String? =
                OWNER_IDENTITY_URL.takeIf { userId == KNOWN_USER_ID }

            override fun getBaseEventsUrl(userId: String): String? =
                OWNER_EVENTS_URL.takeIf { userId == KNOWN_USER_ID }
            override fun getBaseFillAssistUrl(): String? = null
        },
        authTokenProvider = mockk(),
        certificateProvider = mockk(),
        cookieProvider = mockk(),
        permissionProvider = mockk(),
        clock = FIXED_CLOCK,
    )

    private val sdkRepoFactory: SdkRepositoryFactory = SdkRepositoryFactoryImpl(
        vaultDiskSource = vaultDiskSource,
        cookieDiskSource = cookieDiskSource,
        configDiskSource = configDiskSource,
        authDiskSource = authDiskSource,
        serviceClientConfig = serviceClientConfig,
    )

    @Test
    fun `getStateBridge should create a new bridge`() {
        val userId = "userId"
        val firstBridge = sdkRepoFactory.getStateBridge(userId = userId)

        // Additional calls for the same userId should create a new bridge
        val secondBridge = sdkRepoFactory.getStateBridge(userId = userId)
        assertNotEquals(firstBridge, secondBridge)

        // Additional calls for different userIds should return a different bridge
        val otherUserId = "otherUserId"
        val thirdBridge = sdkRepoFactory.getStateBridge(userId = otherUserId)
        assertNotEquals(firstBridge, thirdBridge)
    }

    @Test
    fun `getRepositories should create a new client`() {
        val userId = "userId"
        val firstClient = sdkRepoFactory.getRepositories(userId = userId)

        // Additional calls for the same userId should create a repo
        val secondClient = sdkRepoFactory.getRepositories(userId = userId)
        assertNotEquals(firstClient, secondClient)

        // Additional calls for different userIds should return a different repo
        val otherUserId = "otherUserId"
        val thirdClient = sdkRepoFactory.getRepositories(userId = otherUserId)
        assertNotEquals(firstClient, thirdClient)

        // Null should get its own client too
        val fourthClient = sdkRepoFactory.getRepositories(userId = null)
        assertNotEquals(firstClient, fourthClient)
        assertNotEquals(thirdClient, fourthClient)
    }

    @Test
    fun `getClientManagedTokens should create a new client`() {
        val userId = "userId"
        val firstClient = sdkRepoFactory.getClientManagedTokens(
            userId = userId,
            accessToken = null,
        )

        // Additional calls for the same userId should create a repo
        val secondClient = sdkRepoFactory.getClientManagedTokens(
            userId = userId,
            accessToken = null,
        )
        assertNotEquals(firstClient, secondClient)

        // Additional calls for different userIds should return a different repo
        val otherUserId = "otherUserId"
        val thirdClient = sdkRepoFactory.getClientManagedTokens(
            userId = otherUserId,
            accessToken = null,
        )
        assertNotEquals(firstClient, thirdClient)
    }

    @Test
    fun `getClientSettings should use the selected environment when there is no user`() {
        assertEquals(
            ClientSettings(
                identityUrl = BASE_IDENTITY_URL,
                apiUrl = BASE_API_URL,
                userAgent = USER_AGENT,
                deviceType = DeviceType.ANDROID,
                deviceIdentifier = UNIQUE_APP_ID,
                bitwardenClientVersion = CLIENT_VERSION,
                bitwardenPackageType = null,
            ),
            sdkRepoFactory.getClientSettings(userId = null),
        )
    }

    @Test
    fun `getClientSettings should use the user's own environment for a known user`() {
        assertEquals(
            ClientSettings(
                identityUrl = OWNER_IDENTITY_URL,
                apiUrl = OWNER_API_URL,
                userAgent = USER_AGENT,
                deviceType = DeviceType.ANDROID,
                deviceIdentifier = UNIQUE_APP_ID,
                bitwardenClientVersion = CLIENT_VERSION,
                bitwardenPackageType = null,
            ),
            sdkRepoFactory.getClientSettings(userId = KNOWN_USER_ID),
        )
    }

    @Test
    fun `getClientSettings should use the selected environment for an unknown user`() {
        assertEquals(
            ClientSettings(
                identityUrl = BASE_IDENTITY_URL,
                apiUrl = BASE_API_URL,
                userAgent = USER_AGENT,
                deviceType = DeviceType.ANDROID,
                deviceIdentifier = UNIQUE_APP_ID,
                bitwardenClientVersion = CLIENT_VERSION,
                bitwardenPackageType = null,
            ),
            sdkRepoFactory.getClientSettings(userId = "unknownUserId"),
        )
    }

    @Test
    fun `getServerCommunicationConfigRepository should create a new repository`() {
        val firstRepo = sdkRepoFactory.getServerCommunicationConfigRepository()
        val secondRepo = sdkRepoFactory.getServerCommunicationConfigRepository()
        assertNotEquals(firstRepo, secondRepo)
    }
}

private val FIXED_CLOCK: Clock = Clock.fixed(
    Instant.parse("2023-10-27T12:00:00Z"),
    ZoneOffset.UTC,
)

private const val BASE_API_URL: String = "https://api.bitwarden.com"
private const val BASE_EVENTS_URL: String = "https://events.bitwarden.com"
private const val BASE_IDENTITY_URL: String = "https://identity.bitwarden.com"
private const val KNOWN_USER_ID: String = "knownUserId"
private const val OWNER_API_URL: String = "https://self-hosted.example.com/api"
private const val OWNER_EVENTS_URL: String = "https://self-hosted.example.com/events"
private const val OWNER_IDENTITY_URL: String = "https://self-hosted.example.com/identity"
private const val CLIENT_NAME: String = "mobile"
private const val CLIENT_VERSION: String = "2026.4.1"
private const val UNIQUE_APP_ID: String = "app_id_12345"
private const val USER_AGENT: String = "user (agent)"
