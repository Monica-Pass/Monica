@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)

package design.monica.details.sheetlab

import android.content.ContentResolver
import android.graphics.BitmapFactory
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringArrayResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.*
import androidx.compose.ui.unit.dp
import design.monica.details.R
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import takagi.ru.monica.ui.components.animateMonicaContentSize

// Same distinct Material glyphs as the native KeePass picker, with Folder as the default.
internal enum class GroupIcon(val vector: ImageVector? = null, val drawable: Int? = null) {
    Folder(Icons.Default.Folder), FolderOpen(Icons.Default.FolderOpen), Key(Icons.Default.VpnKey),
    World(Icons.Default.Language), Warning(Icons.Default.Warning), NetworkServer(Icons.Default.Dns),
    UserCommunication(Icons.Default.Badge), Parts(Icons.Default.Extension), Notepad(Icons.Default.Description),
    Email(Icons.Default.Email), Settings(Icons.Default.Settings), HomeBanking(Icons.Default.AccountBalance),
    Clock(Icons.Default.Schedule), LockOpen(Icons.Default.Lock), Home(Icons.Default.Home), Star(Icons.Default.Star),
    // Sample vault assets, never linked to an actual database.
    Bitwarden(drawable = R.drawable.sync_bitwarden), OneDrive(drawable = R.drawable.sync_onedrive),
    GoogleDrive(drawable = R.drawable.sync_googledrive), Imported
}

@Composable
private fun GroupIcon.Glyph(bitmap: ImageBitmap?) {
    val size = Modifier.size(24.dp)
    when {
        drawable != null -> Image(painterResource(drawable), null, size)
        this == GroupIcon.Imported && bitmap != null -> Image(bitmap, null, size)
        else -> Icon(vector ?: Icons.Default.Image, null, size)
    }
}

@Composable
internal fun GroupIconButton(selected: GroupIcon, onSelect: (GroupIcon) -> Unit) {
    val focus = LocalFocusManager.current
    val resolver = LocalContext.current.contentResolver
    val cs = MaterialTheme.colorScheme
    var open by rememberSaveable { mutableStateOf(false) }
    var imported by rememberSaveable { mutableStateOf<Uri?>(null) }
    var pending by rememberSaveable { mutableStateOf<Uri?>(null) }
    var bitmap by remember { mutableStateOf<ImageBitmap?>(null) }
    var invalid by remember { mutableStateOf(false) }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri != null) pending = uri
    }
    LaunchedEffect(pending, imported) {
        val uri = pending ?: imported?.takeIf { bitmap == null } ?: return@LaunchedEffect
        val image = withContext(Dispatchers.IO) { readIcon(resolver, uri) }
        invalid = image == null
        if (image != null) {
            bitmap = image
            imported = uri
            if (pending != null) {
                onSelect(GroupIcon.Imported)
                open = false
            }
        } else if (pending == null) {
            imported = null
            if (selected == GroupIcon.Imported) onSelect(GroupIcon.Folder)
        }
        pending = null
    }
    val title = stringResource(R.string.lab_form_icon)
    val names = stringArrayResource(R.array.lab_form_icon_names)
    IconButton(onClick = { focus.clearFocus(); open = true }, modifier = Modifier.testTag("form_icon")
        .semantics { contentDescription = title; stateDescription = names[selected.ordinal] }) {
        Box(Modifier.size(34.dp), contentAlignment = Alignment.Center) {
            selected.Glyph(bitmap)
            Surface(Modifier.align(Alignment.BottomEnd), color = cs.primary, shape = CircleShape) {
                Icon(Icons.Default.Edit, null, Modifier.size(14.dp).padding(2.dp))
            }
        }
    }
    if (!open) return
    val dismiss = { open = false; pending = null; invalid = false }
    BasicAlertDialog(onDismissRequest = dismiss) {
        Surface(shape = MaterialTheme.shapes.extraLarge, color = cs.surfaceContainerHigh,
            modifier = Modifier.fillMaxWidth().semantics { testTagsAsResourceId = true }.animateMonicaContentSize()) {
            Column(Modifier.padding(16.dp)) {
                LabHeader(title, Icons.Default.Palette, selected != GroupIcon.Folder, dismiss)
                Column(Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    @Composable fun choices(label: Int, icons: List<GroupIcon>) {
                        Text(stringResource(label), style = MaterialTheme.typography.labelLarge, color = cs.primary,
                            modifier = Modifier.padding(start = 6.dp, top = 6.dp))
                        FlowRow(Modifier.fillMaxWidth(), maxItemsInEachRow = 4, horizontalArrangement = Arrangement.spacedBy(4.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            icons.forEach { icon ->
                                val chosen = selected == icon
                                Surface(onClick = { onSelect(icon); dismiss() },
                                    shape = if (chosen) CircleShape else RoundedCornerShape(14.dp),
                                    color = if (chosen) cs.primaryContainer else cs.surfaceContainerLowest,
                                    contentColor = if (chosen) cs.onPrimaryContainer else cs.onSurfaceVariant,
                                    modifier = Modifier.weight(1f).height(48.dp).testTag("icon_${icon.name}")
                                        .semantics { contentDescription = names[icon.ordinal]; this.selected = chosen }) {
                                    Box(contentAlignment = Alignment.Center) {
                                        icon.Glyph(bitmap)
                                        if (chosen) Surface(Modifier.align(Alignment.CenterEnd).padding(end = 5.dp), color = cs.primary, shape = CircleShape) {
                                            Icon(Icons.Default.Check, null, Modifier.size(14.dp).padding(2.dp))
                                        }
                                    }
                                }
                            }
                        }
                    }
                    choices(R.string.lab_form_icon_builtin, GroupIcon.entries.filter { it.vector != null })
                    choices(R.string.lab_form_icon_vault, GroupIcon.entries.filter { it.drawable != null || (it == GroupIcon.Imported && bitmap != null) })
                    if (invalid) Text(stringResource(R.string.lab_form_icon_error), color = cs.error,
                        style = MaterialTheme.typography.bodySmall, modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite })
                    FilledTonalButton(onClick = { picker.launch("image/*") }, enabled = pending == null,
                        modifier = Modifier.fillMaxWidth().testTag("icon_import"), shapes = ButtonDefaults.shapes()) {
                        Icon(Icons.Default.AddPhotoAlternate, null, Modifier.size(20.dp))
                        Spacer(Modifier.width(8.dp))
                        Text(stringResource(R.string.lab_form_icon_device))
                    }
                }
            }
        }
    }
}

// Only a thumbnail is held in memory. Match the native icon pool's size limits.
private fun readIcon(resolver: ContentResolver, uri: Uri): ImageBitmap? = runCatching {
    val limit = 2 * 1024 * 1024
    val bytes = ByteArray(limit + 1)
    var size = 0
    resolver.openInputStream(uri)?.use { stream ->
        while (size <= limit) {
            val count = stream.read(bytes, size, bytes.size - size)
            if (count <= 0) break
            size += count
        }
    }
    if (size !in 1..limit) return null
    val options = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeByteArray(bytes, 0, size, options)
    if (options.outWidth !in 1..8192 || options.outHeight !in 1..8192) return null
    if (options.outMimeType !in setOf("image/png", "image/jpeg", "image/webp", "image/gif", "image/x-ico", "image/x-icon")) return null
    options.inJustDecodeBounds = false
    options.inSampleSize = 1
    while (maxOf(options.outWidth, options.outHeight) / options.inSampleSize > 192) options.inSampleSize *= 2
    BitmapFactory.decodeByteArray(bytes, 0, size, options)?.asImageBitmap()
}.getOrNull()
