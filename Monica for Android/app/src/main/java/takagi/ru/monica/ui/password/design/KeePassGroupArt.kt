package takagi.ru.monica.ui.password.design

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import app.keemobile.kotpass.constants.PredefinedIcon
import app.keemobile.kotpass.models.CustomIcon
import java.io.ByteArrayOutputStream
import java.lang.ref.WeakReference
import java.util.UUID
import java.util.WeakHashMap
import kotlin.math.roundToInt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import takagi.ru.monica.keepass.KeePassNativeCustomIconPayload
import takagi.ru.monica.keepass.KeePassNativeGroupRecord
import takagi.ru.monica.keepass.KeePassNativeGroupUpdate
import takagi.ru.monica.security.SessionManager
import takagi.ru.monica.ui.icons.decodeKeePassCustomIcon
import takagi.ru.monica.utils.KeePassKdbxService

internal fun KeePassNativeGroupRecord.artwork(): GroupArt = groupArt(icon, customIconUuid, customIcon)

private fun groupArt(icon: PredefinedIcon, uuid: UUID?, custom: CustomIcon?): GroupArt =
    if (uuid != null) GroupArt(GroupIcon.Imported, GroupArtwork.Vault(uuid, custom))
    else GroupArt(GroupIcon.valueOf(icon.name))

// A thumbnail can be shared while visible, without keeping a vault or decoded pixels alive.
private val thumbnails = WeakHashMap<ByteArray, WeakReference<ImageBitmap>>()

internal fun groupThumbnail(data: ByteArray): ImageBitmap? = synchronized(thumbnails) {
    thumbnails[data]?.get() ?: decodeKeePassCustomIcon(data)?.also {
        thumbnails[data] = WeakReference(it)
    }
}

@Composable
internal fun GroupGlyph(databaseId: Long, uuid: String?, path: String, modifier: Modifier, open: Boolean = false) {
    val unlocked by SessionManager.isUnlocked.collectAsState()
    val versions by KeePassKdbxService.nativeIconVersions.collectAsState()
    val version = versions[databaseId]
    val fallback = if (open) GroupIcon.FolderOpen else GroupIcon.Folder
    key(databaseId, uuid, path, open, version, unlocked) {
        val art by produceState(GroupArt(fallback)) {
            if (!unlocked) return@produceState
            val result = withContext(Dispatchers.Default) {
                val record = KeePassKdbxService.cachedGroupArtwork(databaseId, uuid, path)
                    ?: return@withContext null
                val (icon, custom) = record
                val bitmap = custom?.data?.let(::groupThumbnail)
                when {
                    bitmap != null -> GroupArt(GroupIcon.Imported, thumbnail = bitmap)
                    open && icon == PredefinedIcon.Folder -> GroupArt(fallback)
                    else -> GroupArt(GroupIcon.valueOf(icon.name))
                }
            }
            if (result != null && SessionManager.isUnlocked.value &&
                KeePassKdbxService.nativeIconVersions.value[databaseId] == version) value = result
        }
        art.Glyph(modifier)
    }
}

internal fun Bitmap.boundedIcon(): Bitmap {
    val longest = maxOf(width, height)
    if (longest <= 192) return this
    val scale = 192f / longest
    return Bitmap.createScaledBitmap(this, (width * scale).roundToInt().coerceAtLeast(1),
        (height * scale).roundToInt().coerceAtLeast(1), true)
}

private fun emojiIcon(text: String): Bitmap {
    val bitmap = Bitmap.createBitmap(192, 192, Bitmap.Config.ARGB_8888)
    val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textSize = 144f
        textAlign = Paint.Align.CENTER
    }
    require(paint.hasGlyph(text))
    val metrics = paint.fontMetrics
    Canvas(bitmap).drawText(text, 96f, 96f - (metrics.ascent + metrics.descent) / 2f, paint)
    return bitmap
}

internal fun KeePassNativeGroupUpdate.withGroupArt(art: GroupArt, previous: KeePassNativeGroupRecord?): KeePassNativeGroupUpdate {
    if (art.icon != GroupIcon.Imported) {
        val standard = PredefinedIcon.valueOf(art.icon.name)
        return copy(icon = standard.takeIf { it != previous?.icon }, clearCustomIcon = previous?.customIconUuid != null)
    }
    val source = art.source
    if (source is GroupArtwork.Vault) {
        if (source.uuid == previous?.customIconUuid) return this
        requireNotNull(source.icon)
        return copy(customIconUuid = source.uuid)
    }
    val bitmap = when (source) {
        is GroupArtwork.Emoji -> emojiIcon(source.value)
        else -> requireNotNull(art.thumbnail).asAndroidBitmap().boundedIcon()
    }
    val bytes = ByteArrayOutputStream().use {
        check(bitmap.compress(Bitmap.CompressFormat.PNG, 100, it))
        it.toByteArray()
    }
    val label = when (source) {
        is GroupArtwork.Option -> source.label
        is GroupArtwork.Emoji -> source.value
        else -> name ?: previous?.name
    }
    return copy(customIcon = KeePassNativeCustomIconPayload(bytes, label))
}
