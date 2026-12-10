package takagi.ru.monica.attachments

import android.graphics.Bitmap
import android.graphics.Color
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.LifecycleRegistry
import androidx.lifecycle.compose.LocalLifecycleOwner
import kotlinx.coroutines.CompletableDeferred
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import takagi.ru.monica.attachments.model.Attachment
import takagi.ru.monica.attachments.ui.AttachmentCarousel
import takagi.ru.monica.attachments.ui.RecentAttachmentThumbnails
import takagi.ru.monica.attachments.ui.rememberRecentAttachmentThumbnails
import takagi.ru.monica.security.SessionManager
import java.io.ByteArrayOutputStream
import java.util.concurrent.atomic.AtomicInteger

class AttachmentThumbnailFirstFrameTest {
    @get:Rule val compose = createComposeRule()
    private val backdrop = Color.rgb(10, 30, 50)
    private val photo = Color.rgb(184, 63, 30)
    private val item = Attachment(id = 7, parentPasswordId = 1, source = "LOCAL", mimeType = "image/png",
        fileName = "photo.png", sizeBytes = 1024, localPath = "fixture.enc", sha256Hex = "fixture",
        downloadState = "DOWNLOADED", createdAt = 1, updatedAt = 1)
    private fun bytes(color: Int = photo) = ByteArrayOutputStream().use { output ->
        val b = Bitmap.createBitmap(64, 64, Bitmap.Config.ARGB_8888)
        b.eraseColor(color)
        try { b.compress(Bitmap.CompressFormat.PNG, 100, output); output.toByteArray() } finally { b.recycle() }
    }
    private fun centerColor(): Int {
        val bitmap = compose.onNodeWithTag("attachment_tile_7").captureToImage().asAndroidBitmap()
        return bitmap.getPixel(bitmap.width / 2, bitmap.height / 2)
    }
    @Test fun pendingLocalImageDoesNotPaintAFileIconOrMoveTheTile() {
        val gate = CompletableDeferred<Unit>()
        val started = CompletableDeferred<Unit>()
        var taps = 0
        try {
            compose.setContent { MaterialTheme {
                Box(Modifier.fillMaxSize().background(androidx.compose.ui.graphics.Color(backdrop))) {
                    AttachmentCarousel(listOf(item), emptyMap(), { started.complete(Unit); gate.await(); bytes() }, { taps++ })
                }
            } }
            val tile = compose.onNodeWithTag("attachment_tile_7")
            compose.waitUntil(5_000) { started.isCompleted }
            val bounds = tile.getUnclippedBoundsInRoot()
            compose.onNodeWithText(item.fileName).assertIsDisplayed()
            assertEquals("Pending image painted a disposable file tile", backdrop, centerColor())
            tile.performClick()
            compose.runOnIdle { assertEquals(1, taps) }
            gate.complete(Unit)
            compose.waitUntil(5_000) { centerColor() == photo }
            assertEquals(bounds, tile.getUnclippedBoundsInRoot())
        } finally { gate.complete(Unit) }
    }

    @Test fun reenteringDrawsTheSameLocalPhotoWithoutReadingAgainAndAChangedRowNeverFlashesIt() {
        val reads = AtomicInteger()
        val replacement = Color.rgb(28, 66, 172)
        val gate = CompletableDeferred<Unit>()
        val memory = RecentAttachmentThumbnails { true }
        var open by mutableStateOf(true)
        var row by mutableStateOf(item)
        try {
            compose.setContent { MaterialTheme {
                Box(Modifier.fillMaxSize().background(androidx.compose.ui.graphics.Color(backdrop))) {
                    if (open) AttachmentCarousel(listOf(row), emptyMap(), {
                        if (reads.incrementAndGet() == 1) bytes() else { gate.await(); bytes(replacement) }
                    }, {}, recent = memory)
                }
            } }
            compose.waitUntil(5_000) { centerColor() == photo }
            compose.runOnIdle { open = false }
            compose.onNodeWithTag("attachment_tile_7").assertDoesNotExist()
            compose.runOnIdle { open = true }
            // A second read cannot finish. Only a synchronous memory hit can draw these pixels.
            assertEquals(photo, centerColor())
            assertEquals(1, reads.get())
            compose.runOnIdle { row = item.copy(updatedAt = 2, sha256Hex = "replaced") }
            compose.waitUntil(5_000) { reads.get() == 2 }
            assertEquals(backdrop, centerColor())
            gate.complete(Unit)
            compose.waitUntil(5_000) { centerColor() == replacement }
            compose.runOnIdle {
                assertNull(memory.get(row.copy(parentPasswordId = 2)))
                assertNull(memory.get(row.copy(source = "BITWARDEN")))
                assertNull(memory.get(row.copy(source = "KEEPASS")))
            }
        } finally { gate.complete(Unit); compose.runOnIdle { memory.close() } }
    }

    @Test fun stopAndLockEachDiscardThePhotoAndRejectAnEarlierRead() {
        val wasUnlocked = SessionManager.isUnlocked.value
        val owner = compose.runOnUiThread {
            object : LifecycleOwner {
                val registry = LifecycleRegistry(this)
                override val lifecycle: Lifecycle get() = registry
            }.apply { registry.currentState = Lifecycle.State.RESUMED }
        }
        val reads = AtomicInteger()
        val gate = CompletableDeferred<Unit>()
        lateinit var memory: RecentAttachmentThumbnails
        try {
            SessionManager.markUnlocked()
            compose.setContent {
                CompositionLocalProvider(LocalLifecycleOwner provides owner) {
                    memory = rememberRecentAttachmentThumbnails()
                    MaterialTheme { Box(Modifier.fillMaxSize().background(androidx.compose.ui.graphics.Color(backdrop))) {
                        AttachmentCarousel(listOf(item), emptyMap(), {
                            if (reads.incrementAndGet() > 1) gate.await()
                            bytes()
                        }, {}, recent = memory)
                    } }
                }
            }
            compose.waitUntil(5_000) { centerColor() == photo }
            val original = compose.runOnIdle { memory }
            val image = compose.runOnIdle { requireNotNull(original.get(item)) }
            compose.runOnIdle { owner.registry.currentState = Lifecycle.State.CREATED }
            assertEquals(backdrop, centerColor())
            compose.runOnIdle { owner.registry.currentState = Lifecycle.State.RESUMED }
            compose.waitUntil(5_000) { reads.get() == 2 }
            val resumed = compose.runOnIdle { memory }
            compose.runOnIdle {
                original.put(item, image)
                assertNull(original.get(item))
                assertNull(resumed.get(item))
                SessionManager.markLocked()
            }
            gate.complete(Unit)
            assertEquals(backdrop, centerColor())
            compose.runOnIdle {
                resumed.put(item, image)
                assertNull(resumed.get(item))
                SessionManager.markUnlocked()
            }
            compose.waitUntil(5_000) { centerColor() == photo }
            assertEquals(3, reads.get())
        } finally {
            gate.complete(Unit)
            if (!wasUnlocked) SessionManager.markLocked()
        }
    }

    @Test fun unreadableLocalImageEndsOnAClickableFileTile() {
        val gate = CompletableDeferred<ByteArray>()
        var taps = 0
        compose.setContent { MaterialTheme {
            Box(Modifier.fillMaxSize().background(androidx.compose.ui.graphics.Color(backdrop))) {
                AttachmentCarousel(listOf(item), emptyMap(), { gate.await() }, { taps++ })
            }
        } }
        assertEquals(backdrop, centerColor())
        gate.complete(byteArrayOf(0, 1, 2))
        compose.waitUntil(5_000) { centerColor() != backdrop }
        compose.onNodeWithTag("attachment_tile_7").assertContentDescriptionEquals(item.fileName).performClick()
        compose.runOnIdle { assertEquals(1, taps) }
    }
}
