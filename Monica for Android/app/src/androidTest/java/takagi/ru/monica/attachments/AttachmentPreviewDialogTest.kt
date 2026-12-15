package takagi.ru.monica.attachments

import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.pdf.PdfDocument
import androidx.compose.runtime.*
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.core.content.FileProvider
import androidx.test.platform.app.InstrumentationRegistry
import java.io.File
import org.junit.After
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import takagi.ru.monica.R
import takagi.ru.monica.attachments.ui.AttachmentPreviewDialog
import takagi.ru.monica.ui.theme.MonicaTheme

class AttachmentPreviewDialogTest {
    @get:Rule val compose = createComposeRule()
    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val context = instrumentation.targetContext
    private val file = File.createTempFile("preview-", ".bin", File(context.cacheDir, "temp_share").apply { mkdirs() })
    private val uri get() = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
    private val events = mutableListOf<String>()

    @After fun cleanup() { file.delete() }

    private fun show(name: String, mime: String, dark: Boolean = false, largeRtl: Boolean = false) {
        var visible by mutableStateOf(true)
        compose.setContent {
            val density = LocalDensity.current
            CompositionLocalProvider(
                LocalDensity provides if (largeRtl) Density(density.density, 1.6f) else density,
                LocalLayoutDirection provides if (largeRtl) LayoutDirection.Rtl else LayoutDirection.Ltr,
            ) {
                MonicaTheme(darkTheme = dark) {
                    if (visible) AttachmentPreviewDialog(uri, mime, name,
                        onDismiss = { events += "close"; visible = false },
                        onOpenExternally = { events += "open" }, onSaveToDevice = { events += "save" })
                }
            }
        }
        await(hasText(name))
    }

    private fun await(matcher: SemanticsMatcher) {
        compose.waitUntil(5_000) {
            compose.onAllNodes(matcher).fetchSemanticsNodes(atLeastOneRootRequired = false).isNotEmpty()
        }
        compose.onNode(matcher).assertIsDisplayed()
    }

    private fun capture(name: String) {
        compose.waitForIdle()
        val bitmap = instrumentation.uiAutomation.takeScreenshot()
        try {
            File(context.cacheDir, "attachment-preview-$name.png").outputStream().use {
                check(bitmap.compress(Bitmap.CompressFormat.PNG, 100, it))
            }
        } finally { bitmap.recycle() }
    }

    private fun action(id: Int) = compose.onNode((hasContentDescription(context.getString(id)) or
        hasText(context.getString(id))) and hasClickAction()).assertIsDisplayed()

    @Test fun singleLineAndActions() {
        file.writeText("PuxPayloadProof")
        show("pux-proof.txt", "text/plain", dark = true)
        await(hasText("PuxPayloadProof"))
        capture("text")
        action(R.string.attachment_save_to_device).performClick()
        action(R.string.attachment_open).performClick()
        action(R.string.close).performClick()
        compose.onNodeWithText("PuxPayloadProof").assertDoesNotExist()
        assertEquals(listOf("save", "open", "close"), events)
    }

    @Test fun largeRtlDocumentKeepsActionsInReach() {
        file.writeText((1..80).joinToString("\n") { "نموذج $it  ·  Plan for the next review" })
        show("ملاحظات المشروع — monthly planning document with a long title.txt", "text/plain", largeRtl = true)
        await(hasText("نموذج 1", substring = true))
        val body = compose.onNodeWithText("نموذج 1", substring = true).fetchSemanticsNode()
        assertEquals(1.6f, body.layoutInfo.density.fontScale, 0.01f)
        capture("rtl")
        action(R.string.attachment_save_to_device)
        action(R.string.attachment_open)
        action(R.string.close).performClick()
        assertEquals(listOf("close"), events)
    }

    @Test fun pdfPageBoundaries() {
        val pdf = PdfDocument()
        try {
            for (number in 1..2) {
                val page = pdf.startPage(PdfDocument.PageInfo.Builder(420, 595, number).create())
                page.canvas.drawText("Page $number", 36f, 80f, android.graphics.Paint().apply { textSize = 30f })
                pdf.finishPage(page)
            }
            file.outputStream().use { pdf.writeTo(it) }
        } finally {
            pdf.close()
        }
        show("Review.pdf", "application/pdf")
        await(hasText("1 / 2"))
        action(R.string.previous).assertIsNotEnabled()
        action(R.string.next).performClick()
        await(hasText("2 / 2"))
        action(R.string.next).assertIsNotEnabled()
        capture("pdf")
        action(R.string.previous).performClick()
        await(hasText("1 / 2"))
    }

    @Test fun validImageFitsInThePreview() {
        val bitmap = Bitmap.createBitmap(480, 260, Bitmap.Config.ARGB_8888)
        bitmap.eraseColor(Color.rgb(17, 103, 135))
        file.outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
        bitmap.recycle()
        show("Landscape.png", "image/png", dark = true)
        await(hasTestTag("attachment_image"))
        capture("image")
        action(R.string.attachment_open).performClick()
        assertEquals(listOf("open"), events)
    }

    @Test fun unreadableImageStillAllowsSavingAndClosing() {
        file.writeText("invalid image")
        show("Lost.png", "image/png")
        await(hasText(context.getString(R.string.attachment_error_io)))
        capture("error")
        action(R.string.attachment_save_to_device).performClick()
        action(R.string.close).performClick()
        assertEquals(listOf("save", "close"), events)
    }
}
