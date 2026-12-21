package takagi.ru.monica.ui.cardwallet

import android.graphics.Bitmap
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Test
import takagi.ru.monica.attachments.model.Attachment
import takagi.ru.monica.attachments.model.AttachmentDownloadState
import takagi.ru.monica.attachments.model.AttachmentSource
import takagi.ru.monica.data.ItemType
import takagi.ru.monica.data.SecureItem

class CardFaceImageLoaderTest {

    @Test
    fun loadIdentityStaysStableAcrossRemoteDownloadStateAndUpdatedAtChanges() {
        val item = SecureItem(
            id = 10L,
            itemType = ItemType.BANK_CARD,
            title = "BOC",
            itemData = "{}",
            bitwardenVaultId = 1L,
            bitwardenCipherId = "cipher-1"
        )
        val pending = bitwardenAttachment(
            downloadState = AttachmentDownloadState.PENDING,
            localPath = null,
            sha256Hex = null,
            updatedAt = 1_000L
        )
        val downloading = pending.copy(
            downloadState = AttachmentDownloadState.DOWNLOADING.name,
            updatedAt = 2_000L
        )
        val downloaded = pending.copy(
            downloadState = AttachmentDownloadState.DOWNLOADED.name,
            localPath = "secure_attachments/abc.enc",
            wrappedCek = "wrapped-cek",
            sha256Hex = "sha-1",
            updatedAt = 3_000L
        )
        val urlRefreshed = downloaded.copy(
            bitwardenUrl = "https://vault.example/attachments/fresh",
            updatedAt = 4_000L
        )

        val pendingKey = cardFaceLoadIdentity(item, pending.fileName, pending, 640)
        val downloadingKey = cardFaceLoadIdentity(item, downloading.fileName, downloading, 640)
        val downloadedKey = cardFaceLoadIdentity(item, downloaded.fileName, downloaded, 640)
        val refreshedKey = cardFaceLoadIdentity(item, urlRefreshed.fileName, urlRefreshed, 640)

        assertEquals(pendingKey, downloadingKey)
        assertEquals(pendingKey, downloadedKey)
        assertEquals(pendingKey, refreshedKey)
        assertEquals(cardFaceCacheKey(downloaded, 640), cardFaceCacheKey(urlRefreshed, 640))

        val replacedRemote = downloaded.copy(
            bitwardenFileKeyEnc = "2.new-key",
            localPath = null,
            wrappedCek = null,
            sha256Hex = null,
            downloadState = AttachmentDownloadState.PENDING.name,
            updatedAt = 5_000L
        )
        assertNotEquals(downloadedKey, cardFaceLoadIdentity(item, replacedRemote.fileName, replacedRemote, 640))
    }

    @Test
    fun selectCardFaceAttachmentRequiresUniqueFileNameMatch() {
        val unique = bitwardenAttachment(id = 1L, fileName = "card.png")
        val other = bitwardenAttachment(id = 2L, fileName = "statement.pdf")
        assertEquals(unique, selectCardFaceAttachment(listOf(unique, other), "card.png"))

        val duplicate = bitwardenAttachment(id = 3L, fileName = "card.png")
        assertNull(selectCardFaceAttachment(listOf(unique, duplicate), "card.png"))
        assertNull(selectCardFaceAttachment(listOf(unique, other), "missing.png"))
    }

    @Test
    fun preferredBitmapConfigUsesRgb565OnlyForJpegAndPreservesAlphaForPngAndWebp() {
        assertEquals(Bitmap.Config.RGB_565, preferredCardFaceBitmapConfig("image/jpeg"))
        assertEquals(Bitmap.Config.RGB_565, preferredCardFaceBitmapConfig("IMAGE/JPEG"))
        assertEquals(Bitmap.Config.ARGB_8888, preferredCardFaceBitmapConfig("image/png"))
        assertEquals(Bitmap.Config.ARGB_8888, preferredCardFaceBitmapConfig("image/webp"))
        assertEquals(Bitmap.Config.ARGB_8888, preferredCardFaceBitmapConfig("image/gif"))
        assertEquals(Bitmap.Config.ARGB_8888, preferredCardFaceBitmapConfig(null))
    }

    private fun bitwardenAttachment(
        id: Long = 42L,
        fileName: String = "monica_card_face_f724add7c2f14daca0c8275b26a6ce4e.jpg",
        downloadState: AttachmentDownloadState = AttachmentDownloadState.PENDING,
        localPath: String? = null,
        sha256Hex: String? = null,
        updatedAt: Long = 1_000L
    ) = Attachment(
        id = id,
        parentSecureItemId = 10L,
        source = AttachmentSource.BITWARDEN.name,
        fileName = fileName,
        mimeType = "image/jpeg",
        sizeBytes = 0L,
        sha256Hex = sha256Hex,
        wrappedCek = localPath?.let { "wrapped" },
        localPath = localPath,
        bitwardenAttachmentId = "att-$id",
        bitwardenUrl = "https://vault.example/attachments/cipher-1/att-$id",
        bitwardenFileKeyEnc = "2.old-key",
        downloadState = downloadState.name,
        createdAt = 1_000L,
        updatedAt = updatedAt
    )
}
