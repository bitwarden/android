package com.x8bit.bitwarden.data.vault.repository.util

import com.bitwarden.network.model.AttachmentJsonResponse
import com.bitwarden.network.model.FileUploadType
import com.bitwarden.vault.Attachment
import com.bitwarden.vault.AttachmentFileUploadType
import com.bitwarden.vault.CreateAttachmentRequest
import com.bitwarden.vault.CreatedAttachment
import java.time.Instant

/**
 * Converts this encrypted [Attachment] into a [CreateAttachmentRequest] for a cipher last
 * modified at [lastKnownRevisionDate], or `null` when a required field is missing.
 */
fun Attachment.toCreateAttachmentRequest(
    lastKnownRevisionDate: Instant,
): CreateAttachmentRequest? {
    val encryptedKey = key ?: return null
    val encryptedFileName = fileName ?: return null
    val encryptedFileSize = size?.toULongOrNull() ?: return null
    return CreateAttachmentRequest(
        key = encryptedKey,
        fileName = encryptedFileName,
        fileSize = encryptedFileSize,
        lastKnownRevisionDate = lastKnownRevisionDate,
    )
}

/**
 * Converts this [CreatedAttachment] into the [AttachmentJsonResponse.Success] used to upload the
 * encrypted file, for the cipher of the user with the given [userId].
 */
fun CreatedAttachment.toAttachmentJsonResponse(
    userId: String,
): AttachmentJsonResponse.Success =
    AttachmentJsonResponse.Success(
        attachmentId = attachmentId,
        url = uploadUrl,
        fileUploadType = fileUploadType.toNetworkFileUploadType(),
        cipherResponse = cipher.toEncryptedNetworkCipherResponse(encryptedFor = userId),
    )

private fun AttachmentFileUploadType.toNetworkFileUploadType(): FileUploadType =
    when (this) {
        AttachmentFileUploadType.DIRECT -> FileUploadType.DIRECT
        AttachmentFileUploadType.AZURE -> FileUploadType.AZURE
    }
