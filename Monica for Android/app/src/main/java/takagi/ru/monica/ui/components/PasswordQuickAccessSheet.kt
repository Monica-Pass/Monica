package takagi.ru.monica.ui.components

import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Whatshot
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ButtonGroupDefaults
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.ToggleButton
import androidx.compose.material3.toShape
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.Velocity
import takagi.ru.monica.R
import takagi.ru.monica.data.PasswordEntry
import takagi.ru.monica.data.primaryLinkedAppPackageName
import takagi.ru.monica.ui.icons.PASSWORD_ICON_TYPE_NONE
import takagi.ru.monica.ui.icons.PASSWORD_ICON_TYPE_SIMPLE
import takagi.ru.monica.ui.icons.PASSWORD_ICON_TYPE_UPLOADED
import takagi.ru.monica.ui.icons.PASSWORD_ICON_TYPE_EMOJI
import takagi.ru.monica.ui.icons.EmojiIconText
import takagi.ru.monica.ui.icons.rememberAutoMatchedSimpleIcon
import takagi.ru.monica.ui.icons.rememberSimpleIconBitmap
import takagi.ru.monica.ui.icons.rememberUploadedPasswordIcon
import takagi.ru.monica.autofill_ng.ui.rememberAppIcon
import takagi.ru.monica.autofill_ng.ui.rememberFavicon
import java.net.URI
import java.text.DateFormat
import java.util.Date

enum class PasswordQuickAccessMode {
    RECENT,
    FREQUENT
}

data class PasswordQuickAccessItem(
    val entry: PasswordEntry,
    val openCount: Int,
    val lastOpenedAt: Long
)

private const val QUICK_ACCESS_LIMIT = 80
private const val MIN_FREQUENT_OPEN_COUNT = 2
private val QUICK_ACCESS_TOP_HANDOFF_GUARD = 8.dp

/**
 * Absorbs the tiny downward delta at the top edge of the list before the modal sheet receives it.
 * Without this handoff window, the list and ModalBottomSheet can both settle the same gesture at
 * the safe-area boundary, which appears as a one-frame sheet jump.
 */
internal class PasswordQuickAccessTopHandoffGuard(
    private val guardPx: Float
) {
    var consumedPx: Float = 0f
        private set

    fun consume(availableY: Float, listAtTop: Boolean): Float {
        if (availableY <= 0f || !listAtTop || guardPx <= 0f) {
            reset()
            return 0f
        }

        val remainingPx = (guardPx - consumedPx).coerceAtLeast(0f)
        val consumedNowPx = availableY.coerceAtMost(remainingPx)
        consumedPx = (consumedPx + consumedNowPx).coerceAtMost(guardPx)
        return consumedNowPx
    }

    fun reset() {
        consumedPx = 0f
    }
}

internal fun rankRecentPasswordQuickAccessItems(
    items: List<PasswordQuickAccessItem>,
    limit: Int = QUICK_ACCESS_LIMIT
): List<PasswordQuickAccessItem> {
    return items
        .filter { it.entry.id > 0L && it.openCount > 0 && it.lastOpenedAt > 0L }
        .sortedWith(
            compareByDescending<PasswordQuickAccessItem> { it.lastOpenedAt }
                .thenByDescending { it.entry.id }
        )
        .take(limit.coerceAtLeast(0))
}

internal fun rankFrequentPasswordQuickAccessItems(
    items: List<PasswordQuickAccessItem>,
    limit: Int = QUICK_ACCESS_LIMIT
): List<PasswordQuickAccessItem> {
    return items
        .filter {
            it.entry.id > 0L &&
                it.openCount >= MIN_FREQUENT_OPEN_COUNT &&
                it.lastOpenedAt > 0L
        }
        .sortedWith(
            compareByDescending<PasswordQuickAccessItem> { it.openCount }
                .thenByDescending { it.lastOpenedAt }
                .thenByDescending { it.entry.id }
        )
        .take(limit.coerceAtLeast(0))
}

internal fun passwordQuickAccessIdentity(entry: PasswordEntry): String {
    val title = entry.title.trim()
    val username = entry.username.trim()
    val websiteLabel = passwordQuickAccessWebsiteLabel(entry.website)
    val titleWebsiteLabel = if (title.none(Char::isWhitespace) && '@' !in title) {
        passwordQuickAccessWebsiteLabel(title)
    } else ""

    return listOf(
        username.takeUnless { it == title }.orEmpty(),
        websiteLabel.takeUnless {
            it.equals(titleWebsiteLabel, ignoreCase = true) || it.equals(username, ignoreCase = true)
        }.orEmpty()
    ).filter { it.isNotBlank() }.joinToString(" • ")
}

private fun passwordQuickAccessWebsiteLabel(value: String): String {
    val website = value.trim()
    if (website.isBlank()) return ""
    val normalized = website.substringAfter("://", website)
        .substringBefore('/')
        .substringBefore('?')
        .substringBefore('#')
        .trim()
    val host = runCatching { URI("https://$normalized").host.orEmpty() }
        .getOrNull().orEmpty().ifBlank { normalized }
    return if (host.startsWith("www.", ignoreCase = true)) {
        host.substring(4)
    } else {
        host
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun PasswordQuickAccessSheet(
    visible: Boolean,
    recentItems: List<PasswordQuickAccessItem>,
    frequentItems: List<PasswordQuickAccessItem>,
    iconCardsEnabled: Boolean = true,
    onOpenPassword: (Long) -> Unit,
    onDismiss: () -> Unit
) {
    if (!visible) return

    var selectedMode by rememberSaveable { mutableStateOf(PasswordQuickAccessMode.RECENT) }
    // One accepted tap per presentation; outgoing rows cannot dispatch another navigation.
    var opening by remember { mutableStateOf(false) }
    val density = LocalDensity.current
    val reduceAnimations = takagi.ru.monica.ui.LocalReduceAnimations.current
    val guardPx = with(density) { QUICK_ACCESS_TOP_HANDOFF_GUARD.toPx() }
    val statusBarPadding = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val recentListState = rememberLazyListState()
    val frequentListState = rememberLazyListState()
    val listState = if (selectedMode == PasswordQuickAccessMode.RECENT) recentListState else frequentListState
    val activeItems = if (selectedMode == PasswordQuickAccessMode.RECENT) recentItems else frequentItems
    val topHandoffGuard = remember(listState, guardPx) { PasswordQuickAccessTopHandoffGuard(guardPx) }
    val topHandoffConnection = remember(listState, topHandoffGuard) {
        object : NestedScrollConnection {
            override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
                if (source != NestedScrollSource.UserInput) return Offset.Zero
                val atTop = listState.firstVisibleItemIndex == 0 && listState.firstVisibleItemScrollOffset == 0
                return Offset(0f, topHandoffGuard.consume(available.y, atTop))
            }
            override suspend fun onPreFling(available: Velocity): Velocity {
                topHandoffGuard.reset()
                return Velocity.Zero
            }
            override suspend fun onPostFling(consumed: Velocity, available: Velocity): Velocity {
                topHandoffGuard.reset()
                return Velocity.Zero
            }
        }
    }

    MonicaModalBottomSheet(
        onDismissRequest = onDismiss,
        contentWindowInsets = { WindowInsets(0, 0, 0, 0) }
    ) {
        // The header scrolls too: even a single item remains reachable with very large text.
        // Switch the list immediately so outgoing rows cannot remain clickable in a crossfade.
        LazyColumn(
            state = listState,
            modifier = Modifier.fillMaxWidth()
                .padding(top = statusBarPadding)
                .navigationBarsPadding()
                .animateContentSize(animationSpec = if (reduceAnimations) snap() else tween(220))
                .heightIn(max = 640.dp)
                .nestedScroll(topHandoffConnection)
                .testTag("quick_access_list"),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 16.dp),
            verticalArrangement = Arrangement.spacedBy(3.dp)
        ) {
            item(key = "header", contentType = "header") {
                Row(
                    Modifier.fillMaxWidth().padding(start = 4.dp, end = 4.dp, bottom = 20.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalAlignment = Alignment.Top
                ) {
                    Surface(Modifier.size(48.dp), shape = MaterialShapes.Sunny.toShape(),
                        color = MaterialTheme.colorScheme.tertiaryContainer) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(Icons.Default.History, null, Modifier.size(24.dp),
                                tint = MaterialTheme.colorScheme.onTertiaryContainer)
                        }
                    }
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(stringResource(R.string.password_quick_access_title),
                            style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold)
                        Text(stringResource(R.string.password_quick_access_desc),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
            item(key = "modes", contentType = "modes") {
                Row(Modifier.fillMaxWidth().padding(bottom = 16.dp).selectableGroup(),
                    horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                    PasswordQuickAccessMode.entries.forEachIndexed { index, mode ->
                        ToggleButton(
                            checked = mode == selectedMode,
                            onCheckedChange = { selectedMode = mode },
                            modifier = Modifier.weight(1f).heightIn(min = 48.dp)
                                .testTag("quick_access_mode_${mode.name}")
                                .semantics { role = Role.RadioButton },
                            shapes = if (index == 0) ButtonGroupDefaults.connectedLeadingButtonShapes()
                                else ButtonGroupDefaults.connectedTrailingButtonShapes(),
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 10.dp)
                        ) {
                            if (density.fontScale < 1.3f) {
                                Icon(if (mode == PasswordQuickAccessMode.RECENT) Icons.Default.History else Icons.Default.Whatshot,
                                    null, Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                            }
                            Text(stringResource(if (mode == PasswordQuickAccessMode.RECENT)
                                R.string.password_quick_access_recent else R.string.password_quick_access_frequent))
                        }
                    }
                }
            }
            if (activeItems.isEmpty()) {
                item(key = "empty", contentType = "empty") { PasswordQuickAccessEmptyState(selectedMode) }
            } else {
                itemsIndexed(activeItems, key = { _, item -> item.entry.id }, contentType = { _, _ -> "password" }) { index, item ->
                    PasswordQuickAccessRow(
                        item = item,
                        iconCardsEnabled = iconCardsEnabled,
                        first = index == 0,
                        last = index == activeItems.lastIndex,
                        onClick = {
                            if (!opening) {
                                opening = true
                                onDismiss()
                                onOpenPassword(item.entry.id)
                            }
                        }
                    )
                }
            }
        }
    }
}

@Composable
private fun PasswordQuickAccessEmptyState(mode: PasswordQuickAccessMode) {
    val icon = when (mode) {
        PasswordQuickAccessMode.RECENT -> Icons.Default.History
        PasswordQuickAccessMode.FREQUENT -> Icons.Default.Whatshot
    }
    val message = when (mode) {
        PasswordQuickAccessMode.RECENT -> R.string.password_quick_access_empty_recent
        PasswordQuickAccessMode.FREQUENT -> R.string.password_quick_access_empty_frequent
    }

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 4.dp),
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surfaceContainer
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 36.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(28.dp)
            )
            Text(
                text = stringResource(message),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun PasswordQuickAccessRow(
    item: PasswordQuickAccessItem,
    iconCardsEnabled: Boolean,
    first: Boolean,
    last: Boolean,
    onClick: () -> Unit
) {
    val identity = remember(item.entry) { passwordQuickAccessIdentity(item.entry) }
    val locale = LocalConfiguration.current.locales[0]
    val lastOpenedText = remember(item.lastOpenedAt, locale) {
        DateFormat.getDateTimeInstance(DateFormat.SHORT, DateFormat.SHORT, locale)
            .format(Date(item.lastOpenedAt))
    }
    val lastOpenedDescription = stringResource(R.string.password_quick_access_last_opened, lastOpenedText)
    Card(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth().testTag("quick_access_entry_${item.entry.id}"),
        shape = RoundedCornerShape(
            topStart = if (first) 24.dp else 6.dp, topEnd = if (first) 24.dp else 6.dp,
            bottomStart = if (last) 24.dp else 6.dp, bottomEnd = if (last) 24.dp else 6.dp
        ),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp)
    ) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.Top) {
            PasswordQuickAccessLeadingIcon(item.entry, iconCardsEnabled)
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(item.entry.title.ifBlank { stringResource(R.string.untitled) },
                    style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold,
                    maxLines = 2, overflow = TextOverflow.Ellipsis)
                if (identity.isNotBlank()) {
                    Text(identity, style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 2, overflow = TextOverflow.Ellipsis)
                }
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(stringResource(R.string.password_quick_access_open_count, item.openCount),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text(lastOpenedText, style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.semantics { contentDescription = lastOpenedDescription })
                }
            }
        }
    }
}

@Composable
private fun PasswordQuickAccessLeadingIcon(
    entry: PasswordEntry,
    iconCardsEnabled: Boolean
) {
    val simpleIcon = if (iconCardsEnabled && entry.customIconType == PASSWORD_ICON_TYPE_SIMPLE) {
        rememberSimpleIconBitmap(
            slug = entry.customIconValue,
            tintColor = MaterialTheme.colorScheme.primary,
            enabled = true
        )
    } else null
    val uploadedIcon = if (iconCardsEnabled && entry.customIconType == PASSWORD_ICON_TYPE_UPLOADED) {
        rememberUploadedPasswordIcon(entry.customIconValue)
    } else null
    val emojiIcon = entry.customIconValue.takeIf {
        iconCardsEnabled && entry.customIconType == PASSWORD_ICON_TYPE_EMOJI
    }
    val primaryAppPackageName = entry.primaryLinkedAppPackageName()
    val appIcon = if (
        iconCardsEnabled &&
        primaryAppPackageName.isNotBlank() &&
        !takagi.ru.monica.autofill_ng.ui.isWebAddress(entry.website)
    ) {
        rememberAppIcon(primaryAppPackageName)
    } else null
    val autoMatchedSimpleIcon = rememberAutoMatchedSimpleIcon(
        website = entry.website,
        title = entry.title,
        appPackageName = primaryAppPackageName,
        tintColor = MaterialTheme.colorScheme.primary,
        enabled = iconCardsEnabled && entry.customIconType == PASSWORD_ICON_TYPE_NONE
    )
    val favicon = if (iconCardsEnabled && entry.website.isNotBlank()) {
        rememberFavicon(
            url = entry.website,
            enabled = autoMatchedSimpleIcon.resolved && autoMatchedSimpleIcon.slug == null
        )
    } else null

    Surface(
        modifier = Modifier.size(36.dp),
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.primaryContainer
    ) {
        Box(contentAlignment = Alignment.Center) {
            val image: ImageBitmap? = simpleIcon
                ?: uploadedIcon
                ?: autoMatchedSimpleIcon.bitmap
                ?: favicon
                ?: appIcon
            if (emojiIcon != null) {
                EmojiIconText(emoji = emojiIcon, size = 22.dp)
            } else if (image != null) {
                Image(
                    bitmap = image,
                    contentDescription = null,
                    contentScale = ContentScale.Fit,
                    modifier = Modifier.size(26.dp)
                )
            } else {
                Icon(
                    imageVector = Icons.Outlined.Lock,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onPrimaryContainer,
                    modifier = Modifier.size(22.dp)
                )
            }
        }
    }
}
