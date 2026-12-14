package com.x8bit.bitwarden.data.vault.repository.util

import com.bitwarden.network.model.AttachmentJsonResponse
import com.bitwarden.network.model.FileUploadType
import com.bitwarden.vault.AttachmentFileUploadType
import com.bitwarden.vault.CreateAttachmentRequest
import com.bitwarden.vault.CreatedAttachment
import com.x8bit.bitwarden.data.vault.datasource.sdk.model.createMockSdkAttachment
import com.x8bit.bitwarden.data.vault.datasource.sdk.model.createMockSdkCipher
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test
import java.time.Clock
import java.time.Instant
import java.time.ZoneOffset

class VaultSdkAttachmentExtensionsTest {

    @Test
    fun `toCreateAttachmentRequest should convert an Attachment to a request`() {
        assertEquals(
            CreateAttachmentRequest(
                key = "mockKey-1",
                fileName = "mockFileName-1",
                fileSize = 1UL,
                lastKnownRevisionDate = REVISION_DATE,
            ),
            createMockSdkAttachment(number = 1)
                .toCreateAttachmentRequest(lastKnownRevisionDate = REVISION_DATE),
        )
    }

    @Test
    fun `toCreateAttachmentRequest should return null when the attachment has no key`() {
        assertNull(
            createMockSdkAttachment(number = 1, key = null)
                .toCreateAttachmentRequest(lastKnownRevisionDate = REVISION_DATE),
        )
    }

    @Test
    fun `toCreateAttachmentRequest should return null when the size is not a number`() {
        assertNull(
            createMockSdkAttachment(number = 1)
                .copy(size = "notANumber")
                .toCreateAttachmentRequest(lastKnownRevisionDate = REVISION_DATE),
        )
    }

    @Test
    fun `toAttachmentJsonResponse should convert a direct CreatedAttachment`() {
        val cipher = createMockSdkCipher(number = 1, clock = CLOCK)

        assertEquals(
            AttachmentJsonResponse.Success(
                attachmentId = "mockId-1",
                url = "mockUrl-1",
                fileUploadType = FileUploadType.DIRECT,
                cipherResponse = cipher.toEncryptedNetworkCipherResponse(encryptedFor = "userId"),
            ),
            CreatedAttachment(
                attachmentId = "mockId-1",
                uploadUrl = "mockUrl-1",
                fileUploadType = AttachmentFileUploadType.DIRECT,
                cipher = cipher,
            )
                .toAttachmentJsonResponse(userId = "userId"),
        )
    }

    @Test
    fun `toAttachmentJsonResponse should convert an Azure CreatedAttachment`() {
        val response = CreatedAttachment(
            attachmentId = "mockId-1",
            uploadUrl = "mockUrl-1",
            fileUploadType = AttachmentFileUploadType.AZURE,
            cipher = createMockSdkCipher(number = 1, clock = CLOCK),
        )
            .toAttachmentJsonResponse(userId = "userId")

        assertEquals(FileUploadType.AZURE, response.fileUploadType)
    }
}

private val CLOCK: Clock = Clock.fixed(Instant.parse("2023-10-27T12:00:00Z"), ZoneOffset.UTC)
private val REVISION_DATE: Instant = CLOCK.instant()
