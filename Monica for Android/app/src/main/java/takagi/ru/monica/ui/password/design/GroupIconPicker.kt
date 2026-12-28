@file:OptIn(ExperimentalMaterial3ExpressiveApi::class)

package takagi.ru.monica.ui.password.design

import android.content.Context
import android.graphics.Bitmap
import android.content.ContentResolver
import android.graphics.BitmapFactory
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.*
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringArrayResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.*
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import takagi.ru.monica.ui.haptic.hapticClick
import takagi.ru.monica.R
import takagi.ru.monica.ui.icons.EmojiIconText
import takagi.ru.monica.ui.icons.InstalledIconCatalog
import takagi.ru.monica.ui.icons.InstalledIconOption
import takagi.ru.monica.ui.icons.SimpleIconCache
import java.util.UUID
import app.keemobile.kotpass.models.CustomIcon
import takagi.ru.monica.ui.images.ImageSourceClient
import takagi.ru.monica.utils.rememberDialogScreenshotPolicy
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

// Names match Kotpass PredefinedIcon. Imported refers to the database's custom icon pool.
internal enum class GroupIcon(val vector: ImageVector? = null) {
    Key(Icons.Rounded.VpnKey),
    World(Icons.Rounded.Language),
    Warning(Icons.Rounded.Warning),
    NetworkServer(Icons.Rounded.Dns),
    MarkedDirectory(Icons.Rounded.PushPin),
    UserCommunication(Icons.Rounded.Forum),
    Parts(Icons.Rounded.Extension),
    Notepad(Icons.Rounded.EditNote),
    WorldSocket(Icons.Rounded.Power),
    Identity(Icons.Rounded.Badge),
    PaperReady(Icons.Rounded.RequestPage),
    Digicam(Icons.Rounded.PhotoCamera),
    IRCommunication(Icons.Rounded.Wifi),
    MultiKeys(Icons.Rounded.Key),
    Energy(Icons.Rounded.BatteryFull),
    Scanner(Icons.Rounded.QrCodeScanner),
    WorldStar(Icons.Rounded.Public),
    CDRom(Icons.Rounded.Album),
    Monitor(Icons.Rounded.DesktopWindows),
    Email(Icons.Rounded.Email),
    Configuration(Icons.Rounded.Tune),
    ClipboardReady(Icons.Rounded.AssignmentTurnedIn),
    PaperNew(Icons.AutoMirrored.Rounded.Send),
    Screen(Icons.Rounded.AutoFixHigh),
    EnergyCareful(Icons.Rounded.Bolt),
    EmailBox(Icons.Rounded.Inbox),
    Disk(Icons.Rounded.Save),
    Drive(Icons.Rounded.Storage),
    PaperQ(Icons.Rounded.PlayCircle),
    TerminalEncrypted(Icons.Rounded.Lock),
    Console(Icons.Rounded.Terminal),
    Printer(Icons.Rounded.Print),
    ProgramIcons(Icons.Rounded.Apps),
    Run(Icons.Rounded.Flag),
    Settings(Icons.Rounded.Settings),
    WorldComputer(Icons.Rounded.Computer),
    Archive(Icons.Rounded.Inventory2),
    HomeBanking(Icons.Rounded.AccountBalance),
    DriveWindows(Icons.Rounded.Window),
    Clock(Icons.Rounded.Schedule),
    EmailSearch(Icons.Rounded.MarkEmailRead),
    PaperFlag(Icons.Rounded.Bookmark),
    Memory(Icons.Rounded.Memory),
    TrashBin(Icons.Rounded.Delete),
    Note(Icons.AutoMirrored.Rounded.StickyNote2),
    Expired(Icons.Rounded.TimerOff),
    Info(Icons.Rounded.Info),
    Package(Icons.Rounded.LocalShipping),
    Folder(Icons.Rounded.Folder),
    FolderOpen(Icons.Rounded.FolderOpen),
    FolderPackage(Icons.Rounded.FolderZip),
    LockOpen(Icons.Rounded.LockOpen),
    PaperLocked(Icons.Rounded.EnhancedEncryption),
    Checked(Icons.Rounded.CheckCircle),
    Pen(Icons.Rounded.Edit),
    Thumbnail(Icons.Rounded.Image),
    Book(Icons.AutoMirrored.Rounded.MenuBook),
    List(Icons.AutoMirrored.Rounded.FormatListBulleted),
    UserKey(Icons.Rounded.ManageAccounts),
    Tool(Icons.Rounded.Build),
    Home(Icons.Rounded.Home),
    Star(Icons.Rounded.Star),
    Tux(Icons.Rounded.Pets),
    Feather(Icons.Rounded.Brush),
    Apple(Icons.Rounded.LaptopMac),
    Wiki(Icons.AutoMirrored.Rounded.Article),
    Money(Icons.Rounded.Payments),
    Certificate(Icons.Rounded.WorkspacePremium),
    BlackBerry(Icons.Rounded.Smartphone),
    Imported
}

internal sealed interface GroupArtwork {
    class Vault(val uuid: UUID, val icon: CustomIcon?) : GroupArtwork
    data class Subscription(val url: String, override val label: String) : Option {
        override val id get() = url
    }
    data class Photo(val uri: String) : GroupArtwork
    sealed interface Option : GroupArtwork {
        val label: String
        val id: String
    }
    data class Library(val slug: String, override val label: String) : Option {
        override val id get() = slug
    }
    data class Installed(val packageName: String, override val label: String, val drawable: String?) : Option {
        override val id get() = "$packageName:${drawable.orEmpty()}"
    }
    data class Emoji(val value: String) : GroupArtwork
}

internal data class GroupArt(
    val icon: GroupIcon = GroupIcon.Folder,
    val source: GroupArtwork? = null,
    val thumbnail: ImageBitmap? = null,
) {
    fun label(names: Array<String>): String = when {
        icon != GroupIcon.Imported -> names[icon.ordinal]
        source is GroupArtwork.Option -> source.label
        source is GroupArtwork.Emoji -> source.value
        source is GroupArtwork.Vault -> source.icon?.name?.takeIf { it.isNotBlank() } ?: names.last()
        else -> names.last()
    }
}

internal suspend fun GroupArtwork.load(context: Context, dark: Boolean): ImageBitmap? = try {
    withContext(Dispatchers.IO) {
        when (val art = this@load) {
            is GroupArtwork.Vault -> art.icon?.data?.let(::groupThumbnail)
            is GroupArtwork.Subscription -> ImageSourceClient(context).image(art.url).boundedIcon().asImageBitmap()
            is GroupArtwork.Photo -> readIcon(context.contentResolver, Uri.parse(art.uri))
            is GroupArtwork.Library -> if (art.slug == "monica") {
                // The 1024px launcher asset includes the adaptive icon's transparent safe zone.
                val options = BitmapFactory.Options().apply { inSampleSize = 4; inScaled = false }
                val logo = BitmapFactory.decodeResource(context.resources, R.drawable.monica_launcher, options)
                val side = minOf(logo.width, logo.height) * 2 / 3
                Bitmap.createBitmap(logo, (logo.width - side) / 2, (logo.height - side) / 2, side, side).asImageBitmap()
            } else SimpleIconCache.getIcon(context, art.slug, dark)
            is GroupArtwork.Installed -> InstalledIconCatalog.bitmap(context,
                InstalledIconOption(art.packageName, art.label, art.drawable), 144).asImageBitmap()
            is GroupArtwork.Emoji -> null
        }
    }
} catch (cancelled: CancellationException) {
    throw cancelled
} catch (_: Exception) {
    null
}

@Composable
internal fun GroupArt.rememberThumbnail(): ImageBitmap? {
    if (thumbnail != null || source == null || source is GroupArtwork.Emoji) return thumbnail
    val context = LocalContext.current
    val dark = MaterialTheme.colorScheme.surface.luminance() < .5f
    return key(source, dark) {
        produceState<ImageBitmap?>(null) { value = source.load(context, dark) }.value
    }
}

@Composable
internal fun GroupArt.Glyph(modifier: Modifier, bitmap: ImageBitmap? = null) {
    when {
        icon.vector != null -> Icon(icon.vector, null, modifier)
        source is GroupArtwork.Emoji -> BoxWithConstraints(modifier, contentAlignment = Alignment.Center) {
            EmojiIconText(source.value, minOf(maxWidth, maxHeight) * .8f)
        }
        else -> {
            val image = bitmap ?: rememberThumbnail()
            if (image != null) takagi.ru.monica.ui.icons.KeePassCustomIconImage(image, modifier)
            else Icon(Icons.Rounded.Folder, null, modifier)
        }
    }
}

@Composable
internal fun GroupIconButton(art: GroupArt, icons: Map<UUID, CustomIcon>, onSelect: (GroupArt) -> Unit) {
    val focus = LocalFocusManager.current
    val resolver = LocalContext.current.contentResolver
    val colors = MaterialTheme.colorScheme
    var open by remember { mutableStateOf(false) }
    var pending by remember { mutableStateOf<Uri?>(null) }
    var invalid by remember { mutableStateOf(false) }
    val bitmap = art.rememberThumbnail()
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (open && uri != null) pending = uri
    }
    val title = stringResource(R.string.kp_folder_change_icon)
    val name = art.label(stringArrayResource(R.array.kp_folder_icon_names))
    Column(Modifier.fillMaxWidth().padding(vertical = 6.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Box(Modifier.size(96.dp).testTag("form_icon")
            .clickable(role = Role.Button, onClick = hapticClick {
                focus.clearFocus()
                open = true
            })
            .semantics { contentDescription = title; stateDescription = name },
            contentAlignment = Alignment.Center) {
            Surface(Modifier.fillMaxSize(), shape = MaterialShapes.Cookie9Sided.toShape(),
                color = colors.primaryContainer, contentColor = colors.onPrimaryContainer) {
                Box(contentAlignment = Alignment.Center) { art.Glyph(Modifier.size(46.dp), bitmap) }
            }
            Surface(Modifier.align(Alignment.BottomEnd).size(30.dp), color = colors.primary, shape = CircleShape) {
                Icon(Icons.Rounded.Edit, null, Modifier.padding(7.dp))
            }
        }
    }
    if (!open) return
    var page by remember { mutableStateOf<GroupIconPage?>(null) }
    fun dismiss() {
        pending = null
        invalid = false
        open = false
    }
    LaunchedEffect(pending) {
        val uri = pending ?: return@LaunchedEffect
        val result = withContext(Dispatchers.IO) { readIcon(resolver, uri) }
        if (pending != uri) return@LaunchedEffect
        pending = null
        invalid = result == null
        if (result != null) {
            onSelect(GroupArt(GroupIcon.Imported, GroupArtwork.Photo(uri.toString()), result))
            dismiss()
        }
    }
    fun back() {
        if (page != null) page = null else dismiss()
    }
    Dialog(onDismissRequest = ::back, properties = DialogProperties(
        securePolicy = rememberDialogScreenshotPolicy(), usePlatformDefaultWidth = false, decorFitsSystemWindows = false,
    )) {
        GroupIconScreen(art, icons, bitmap, pending != null, invalid, page, onPage = { page = it },
            onImport = { invalid = false; picker.launch("image/*") },
            onSelect = { onSelect(it); dismiss() },
            onBack = ::back)
    }
}

// Only a thumbnail is held in memory. Match the native icon pool's size limits.
private fun readIcon(resolver: ContentResolver, uri: Uri): ImageBitmap? = runCatching {
    val limit = takagi.ru.monica.keepass.KeePassCustomIconEditor.MAX_ICON_BYTES
    if (uri.scheme != ContentResolver.SCHEME_CONTENT) return null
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
    while (maxOf(options.outWidth, options.outHeight) > 192 * options.inSampleSize) options.inSampleSize *= 2
    val bitmap = BitmapFactory.decodeByteArray(bytes, 0, size, options) ?: return null
    if (maxOf(bitmap.width, bitmap.height) > 192) {
        bitmap.recycle()
        return null
    }
    bitmap.asImageBitmap()
}.getOrNull()
