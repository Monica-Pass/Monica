package takagi.ru.monica.attachments.ui

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.pdf.PdfRenderer
import android.net.Uri
import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.InsertDriveFile
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import takagi.ru.monica.R
import takagi.ru.monica.ui.components.localExpressiveMotionEnabled

@Composable
fun AttachmentPreviewDialog(
    previewUri: Uri,
    mimeType: String,
    fileName: String,
    onDismiss: () -> Unit,
    onOpenExternally: () -> Unit,
    onSaveToDevice: () -> Unit
) {
    val density = LocalDensity.current
    val direction = LocalLayoutDirection.current
    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        CompositionLocalProvider(LocalDensity provides density, LocalLayoutDirection provides direction) {
            PreviewWindow(previewUri, mimeType, fileName, onDismiss, onOpenExternally, onSaveToDevice)
        }
    }
}

@Composable
private fun PreviewWindow(
    previewUri: Uri, mimeType: String, fileName: String,
    onDismiss: () -> Unit, onOpenExternally: () -> Unit, onSaveToDevice: () -> Unit,
) {
    BoxWithConstraints(Modifier.padding(horizontal = 16.dp, vertical = 12.dp)) {
        val compact = maxHeight < 400.dp
        val text = mimeType.startsWith("text/")
        val motion = localExpressiveMotionEnabled()
        val inset = if (compact) 10.dp else 16.dp
        Surface(
            modifier = Modifier.widthIn(max = if (text) 560.dp else 840.dp).fillMaxWidth()
                .heightIn(max = maxHeight * if (compact) 1f else 0.92f),
            shape = RoundedCornerShape(32.dp),
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
        ) {
            Column(
                Modifier.then(if (motion) Modifier.animateContentSize() else Modifier).padding(inset),
                verticalArrangement = Arrangement.spacedBy(if (compact) 8.dp else 16.dp),
            ) {
                PreviewHeader(fileName, mimeType, compact, onDismiss)
                Surface(
                    modifier = Modifier.fillMaxWidth().weight(1f, fill = false),
                    shape = RoundedCornerShape(20.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerLowest,
                ) {
                    key(previewUri, mimeType) {
                        when {
                            text -> TextPreview(previewUri)
                            mimeType.startsWith("image/") -> ImagePreview(previewUri)
                            mimeType == "application/pdf" -> PdfPreview(previewUri, compact)
                            else -> PreviewMessage(unsupported = true)
                        }
                    }
                }
                PreviewActions(onSaveToDevice, onOpenExternally)
            }
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun PreviewHeader(name: String, mime: String, compact: Boolean, onDismiss: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    val image = mime.startsWith("image/")
    val pdf = mime == "application/pdf"
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Surface(
            modifier = Modifier.size(if (compact) 44.dp else 52.dp),
            shape = when {
                image -> MaterialShapes.Sunny
                pdf -> MaterialShapes.Clover4Leaf
                else -> MaterialShapes.Cookie7Sided
            }.toShape(),
            color = when {
                image -> colors.tertiaryContainer
                pdf -> colors.secondaryContainer
                else -> colors.primaryContainer
            },
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(when {
                    image -> Icons.Rounded.Image
                    pdf -> Icons.Rounded.PictureAsPdf
                    mime.startsWith("text/") -> Icons.Rounded.Description
                    else -> Icons.AutoMirrored.Rounded.InsertDriveFile
                }, null, Modifier.size(24.dp))
            }
        }
        Column(Modifier.weight(1f)) {
            Text(name, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold,
                maxLines = if (compact) 1 else 2, overflow = TextOverflow.Ellipsis)
            if (!compact) {
                val extension = name.substringAfterLast('.', "").takeIf { it.length in 1..8 && it.all(Char::isLetterOrDigit) }
                Text(extension?.uppercase() ?: mime, style = MaterialTheme.typography.labelMedium,
                    color = colors.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
        FilledTonalIconButton(onClick = onDismiss) {
            Icon(Icons.Rounded.Close, stringResource(R.string.close))
        }
    }
}

@Composable
private fun PreviewActions(save: () -> Unit, open: () -> Unit) {
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val iconsOnly = maxWidth.value / LocalDensity.current.fontScale < 265f
        val saveLabel = stringResource(R.string.attachment_save_to_device)
        val openLabel = stringResource(R.string.attachment_open)
        Row(horizontalArrangement = Arrangement.spacedBy(4.dp), modifier = Modifier.fillMaxWidth()) {
            FilledTonalButton(onClick = open, modifier = Modifier.weight(1f).heightIn(min = 52.dp),
                shape = RoundedCornerShape(28.dp, 6.dp, 6.dp, 28.dp), contentPadding = PaddingValues(8.dp)) {
                Icon(Icons.AutoMirrored.Rounded.OpenInNew, if (iconsOnly) openLabel else null, Modifier.size(20.dp))
                if (!iconsOnly) {
                    Spacer(Modifier.width(8.dp))
                    Text(openLabel, maxLines = 2, overflow = TextOverflow.Ellipsis)
                }
            }
            Button(onClick = save, modifier = Modifier.weight(1.35f).heightIn(min = 52.dp),
                shape = RoundedCornerShape(6.dp, 28.dp, 28.dp, 6.dp), contentPadding = PaddingValues(8.dp)) {
                Icon(Icons.Rounded.Download, if (iconsOnly) saveLabel else null, Modifier.size(20.dp))
                if (!iconsOnly) {
                    Spacer(Modifier.width(8.dp))
                    Text(saveLabel, maxLines = 2, overflow = TextOverflow.Ellipsis)
                }
            }
        }
    }
}

// Scope results to this dialog and source. A late read must never replace a different preview.
@Composable
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
private fun <T : Any> PreviewData(load: () -> T?, content: @Composable (T) -> Unit) {
    val result by produceState<Result<T>?>(null) {
        value = try {
            Result.success(withContext(Dispatchers.IO) { requireNotNull(load()) })
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (failure: Exception) {
            Result.failure(failure)
        }
    }
    val data = result?.getOrNull()
    when {
        data != null -> content(data)
        result != null -> PreviewMessage()
        else -> Box(Modifier.fillMaxWidth().height(88.dp), contentAlignment = Alignment.Center) {
            LoadingIndicator()
        }
    }
}

@Composable
private fun TextPreview(uri: Uri) {
    val resolver = LocalContext.current.contentResolver
    PreviewData({ resolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() } }) { text ->
        Text(text, modifier = Modifier.fillMaxWidth().heightIn(min = 88.dp)
            .verticalScroll(rememberScrollState()).padding(20.dp),
            style = MaterialTheme.typography.bodyLarge.copy(fontFamily = FontFamily.Monospace))
    }
}

@Composable
private fun ImagePreview(uri: Uri) {
    val resolver = LocalContext.current.contentResolver
    PreviewData({ resolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it) } }) { bitmap ->
        Image(bitmap.asImageBitmap(), null, Modifier.fillMaxSize().testTag("attachment_image"),
            contentScale = ContentScale.Fit)
    }
}

private data class RenderedPage(val bitmap: Bitmap, val count: Int)

@Composable
private fun PdfPreview(uri: Uri, compact: Boolean) {
    val resolver = LocalContext.current.contentResolver
    var current by remember { mutableIntStateOf(0) }
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        val index = current
        key(index) {
            PreviewData({
                resolver.openFileDescriptor(uri, "r")?.use { descriptor ->
                    PdfRenderer(descriptor).use { renderer ->
                        renderer.openPage(index).use { page ->
                            val bitmap = Bitmap.createBitmap(page.width, page.height, Bitmap.Config.ARGB_8888)
                            bitmap.eraseColor(android.graphics.Color.WHITE)
                            page.render(bitmap, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                            RenderedPage(bitmap, renderer.pageCount)
                        }
                    }
                }
            }) { page ->
                Column(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally) {
                    Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                        val pageSize = if (compact) {
                            Modifier.widthIn(max = 400.dp).verticalScroll(rememberScrollState()).fillMaxWidth()
                                .aspectRatio(page.bitmap.width.toFloat() / page.bitmap.height)
                        } else Modifier.fillMaxSize()
                        Image(page.bitmap.asImageBitmap(), null, pageSize.padding(8.dp),
                            contentScale = ContentScale.Fit)
                    }
                    if (page.count > 1) {
                        Surface(Modifier.padding(bottom = 8.dp), shape = CircleShape,
                            color = MaterialTheme.colorScheme.secondaryContainer) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                IconButton(enabled = index > 0, onClick = { current = index - 1 }) {
                                    Icon(Icons.AutoMirrored.Rounded.KeyboardArrowLeft, stringResource(R.string.previous))
                                }
                                Text("${index + 1} / ${page.count}", Modifier.padding(horizontal = 8.dp),
                                    style = MaterialTheme.typography.labelLarge, maxLines = 1)
                                IconButton(enabled = index < page.count - 1, onClick = { current = index + 1 }) {
                                    Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, stringResource(R.string.next))
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun PreviewMessage(unsupported: Boolean = false) {
    Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(20.dp),
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Icon(if (unsupported) Icons.AutoMirrored.Rounded.InsertDriveFile else Icons.Rounded.ErrorOutline, null,
            tint = if (unsupported) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error)
        Text(stringResource(if (unsupported) R.string.attachment_preview_unsupported else R.string.attachment_error_io),
            textAlign = TextAlign.Center, style = MaterialTheme.typography.bodyLarge)
        if (unsupported) Text(stringResource(R.string.attachment_preview_unsupported_hint),
            textAlign = TextAlign.Center, style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}
