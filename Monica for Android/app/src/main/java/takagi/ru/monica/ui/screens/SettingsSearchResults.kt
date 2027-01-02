package takagi.ru.monica.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.rounded.VolunteerActivism
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.AdminPanelSettings
import androidx.compose.material.icons.rounded.Animation
import androidx.compose.material.icons.rounded.Apps
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Autorenew
import androidx.compose.material.icons.rounded.Build
import androidx.compose.material.icons.rounded.CloudSync
import androidx.compose.material.icons.rounded.Code
import androidx.compose.material.icons.rounded.Colorize
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.ContentPasteOff
import androidx.compose.material.icons.rounded.DeleteForever
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Devices
import androidx.compose.material.icons.rounded.Extension
import androidx.compose.material.icons.rounded.Fingerprint
import androidx.compose.material.icons.rounded.FormatSize
import androidx.compose.material.icons.rounded.HealthAndSafety
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.Keyboard
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.LockClock
import androidx.compose.material.icons.rounded.MergeType
import androidx.compose.material.icons.rounded.Notifications
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.PhoneAndroid
import androidx.compose.material.icons.rounded.Science
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.SearchOff
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.Storage
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.Update
import androidx.compose.material.icons.rounded.Vibration
import androidx.compose.material.icons.rounded.ViewWeek
import androidx.compose.material.icons.rounded.VpnKey
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.toShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import java.text.BreakIterator
import java.text.Normalizer
import java.util.Locale
import takagi.ru.monica.R
import takagi.ru.monica.ui.common.layout.readableWidth

internal fun highlightSettingsQueryMatches(
    text: String,
    query: String,
    highlightColor: Color,
    highlightWeight: FontWeight = FontWeight.Bold,
): AnnotatedString {
    if (text.isEmpty() || query.isBlank()) return AnnotatedString(text)
    val terms = normalizeSettingsQuery(query)
        .split(Regex("\\s+"))
        .filter { it.isNotBlank() }
        .distinct()
    if (terms.isEmpty()) return AnnotatedString(text)

    // Folding a title can change its UTF-16 offsets (e.g. the Turkish setting "İzin Yönetimi").
    // Map each folded character back to its original grapheme before styling the displayed title.
    val lowerText = Normalizer.normalize(text, Normalizer.Form.NFKC).lowercase(Locale.ROOT)
    val original = ArrayList<IntRange>(lowerText.length)
    val clusters = BreakIterator.getCharacterInstance(Locale.ROOT).apply { setText(text) }
    var start = clusters.first()
    var end = clusters.next()
    while (end != BreakIterator.DONE) {
        val range = start until end
        val length = Normalizer.normalize(text.substring(start, end), Normalizer.Form.NFKC).lowercase(Locale.ROOT).length
        repeat(length) { original.add(range) }
        start = end
        end = clusters.next()
    }
    if (original.size != lowerText.length) return AnnotatedString(text)
    val ranges = mutableListOf<IntRange>()
    terms.forEach { term ->
        var startIndex = 0
        while (startIndex < lowerText.length) {
            val found = lowerText.indexOf(term, startIndex = startIndex)
            if (found < 0) break
            ranges.add(original[found].first..original[found + term.length - 1].last)
            startIndex = found + term.length
        }
    }
    if (ranges.isEmpty()) return AnnotatedString(text)

    val sorted = ranges.sortedBy { it.first }
    val merged = mutableListOf<IntRange>()
    for (range in sorted) {
        val last = merged.lastOrNull()
        if (last == null || range.first > last.last + 1) {
            merged.add(range)
        } else {
            merged[merged.lastIndex] = last.first..maxOf(last.last, range.last)
        }
    }

    return buildAnnotatedString {
        append(text)
        merged.forEach { span ->
            addStyle(
                style = SpanStyle(
                    color = highlightColor,
                    fontWeight = highlightWeight,
                ),
                start = span.first,
                end = span.last + 1,
            )
        }
    }
}

internal fun SettingsSearchEntry.isDestructiveResult(): Boolean =
    setting == Setting.CLEAR_ALL_DATA || id == "clear_all_data"

internal fun SettingsSearchEntry.searchResultIcon(): ImageVector = when (setting) {
    Setting.SECURITY_ANALYSIS,
    Setting.PASSWORD_DETAIL_SECURITY_ANALYSIS_TITLE -> Icons.Rounded.Shield
    Setting.SUPPORT_AUTHOR -> Icons.Rounded.VolunteerActivism
    Setting.MONICA_PLUS_TITLE -> Icons.Rounded.AutoAwesome
    Setting.MASTER_PASSWORD_AND_LOCKING,
    Setting.RESET_MASTER_PASSWORD -> Icons.Rounded.Lock
    Setting.SCREENSHOT_PROTECTION -> Icons.Rounded.Security
    Setting.PERMISSION_MANAGEMENT_TITLE -> Icons.Rounded.AdminPanelSettings
    Setting.BIOMETRIC_UNLOCK -> Icons.Rounded.Fingerprint
    Setting.BIOMETRIC_REPAIR -> Icons.Rounded.Build
    Setting.RECOVERY_PROTECTION,
    Setting.SECURITY_QUESTIONS -> Icons.Rounded.HealthAndSafety
    Setting.AUTO_LOCK -> Icons.Rounded.LockClock
    Setting.ACCOUNT_SYNC,
    Setting.SYNC_BACKUP_TITLE,
    Setting.EXPORT_DATA,
    Setting.IMPORT_DATA -> Icons.Rounded.Sync
    Setting.TRASH_BIN,
    Setting.TRASH_ENABLE,
    Setting.TRASH_AUTO_CLEAR_TIME -> Icons.Rounded.DeleteOutline
    Setting.CLEAR_ALL_DATA,
    Setting.DEVELOPER_CLEAR_LOG_BUFFER,
    Setting.DEVELOPER_BITWARDEN_FORENSICS_CLEAR_DIR -> Icons.Rounded.DeleteForever
    Setting.LOCAL_KEEPASS_DATABASE,
    Setting.MDBX_UI_MANAGER_ENTRY_TITLE,
    Setting.MDBX_FORMAT_TITLE,
    Setting.ALL_CREATE_DEFAULT_DATABASE -> Icons.Rounded.Storage
    Setting.SYNC_BACKUP_BITWARDEN_SYNC_TITLE,
    Setting.BITWARDEN_VAULT_REMARK,
    Setting.WEBDAV_BACKUP,
    Setting.ONEDRIVE_BACKUP_TITLE,
    Setting.GOOGLE_DRIVE_BACKUP,
    Setting.GOOGLE_DRIVE_AUTOMATIC,
    Setting.GOOGLE_DRIVE_CHANGES,
    Setting.FOLDER_BACKUP,
    Setting.FOLDER_BACKUP_FOLDER,
    Setting.FOLDER_BACKUP_PASSWORD,
    Setting.FOLDER_BACKUP_AUTOMATIC,
    Setting.FOLDER_BACKUP_CHANGES,
    Setting.FOLDER_BACKUP_KEEP -> Icons.Rounded.CloudSync
    Setting.RTC_TITLE,
    Setting.LAN_TITLE,
    Setting.LAN_SCAN,
    Setting.NEARBY_LOCAL,
    Setting.NEARBY_DATABASE,
    Setting.NEARBY_AUTO_FREQUENCY,
    Setting.NEARBY_DETAILS,
    Setting.NEARBY_PASSKEY_VIEW,
    Setting.NEARBY_PASSKEY_PROMPT,
    Setting.NEARBY_HOTSPOT_CREATE,
    Setting.DEVICE_SYNC_CUSTOM,
    Setting.DEVICE_SYNC_AUTOMATIC,
    Setting.DEVICE_SYNC_DIRECTION,
    Setting.DEVICE_SYNC_SHOW_QR,
    Setting.DEVICE_SYNC_USE_LINK -> Icons.Rounded.Devices
    Setting.HARDWARE_KEY_ENABLE,
    Setting.TRUSTED_BROWSERS -> Icons.Rounded.Key
    Setting.IME_MANAGE_INPUT_METHODS,
    Setting.IME_KEY_VIBRATION_TITLE,
    Setting.IME_SCRAMBLE_PIN_TITLE,
    Setting.IME_HIDE_PIN_PREVIEW_TITLE -> Icons.Rounded.Keyboard
    Setting.AUTOFILL_ACTIVE_FILL_NOTIFICATION_TITLE,
    Setting.AUTOFILL_SAVE_SHOW_NOTIFICATION,
    Setting.AUTOFILL_SHOW_OTP_NOTIFICATION,
    Setting.AUTOFILL_OTP_NOTIFICATION_DURATION -> Icons.Rounded.Notifications
    Setting.AUTOFILL_PASSKEY_SETTINGS_TITLE,
    Setting.AUTOFILL_PROTECTION_ENTRY_TITLE,
    Setting.AUTOFILL_V2_SET_SYSTEM_SERVICE,
    Setting.PASSKEY_CREATE_WITH_PRF,
    Setting.KEEPASS_PASSKEY_SUFFIX,
    Setting.AUTOFILL_SYSTEM_PASSKEY_SETTINGS,
    Setting.AUTOFILL_V2_ENABLE_SERVICE,
    Setting.AUTOFILL_AUTH_REQUIRED,
    Setting.AUTOFILL_V2_STRICT_MATCH,
    Setting.AUTOFILL_V2_SUBDOMAIN_MATCH,
    Setting.AUTOFILL_IDENTITY_ENHANCEMENT,
    Setting.AUTOFILL_V2_RESPECT_OFF,
    Setting.AUTOFILL_INLINE_SUGGESTIONS,
    Setting.PASSWORD_SUGGESTION_TITLE,
    Setting.AUTOFILL_SAVE_ENABLE,
    Setting.AUTOFILL_SAVE_UPDATE_DUPLICATE,
    Setting.AUTOFILL_SAVE_SMART_TITLE,
    Setting.AUTOFILL_SAVE_APP_INFO,
    Setting.AUTOFILL_SAVE_WEBSITE_INFO,
    Setting.AUTOFILL_AUTO_COPY_OTP,
    Setting.AUTOFILL_DOMAIN_STRATEGY_TITLE,
    Setting.AUTOFILL_BLACKLIST_MANAGE,
    Setting.AUTOFILL_BLOCKED_FIELDS_MANAGE,
    Setting.AUTOFILL_SAVE_BLOCKED_TARGETS_MANAGE,
    Setting.AUTOFILL_SAVE_CHECK_SCOPE,
    Setting.AUTOFILL_V2_DEFAULT_SCOPE_TITLE,
    Setting.DEFAULT_MANAGER_TITLE,
    Setting.AUTOFILL_SYSTEM_SET_PROVIDER,
    Setting.AUTOFILL_SYSTEM_CHROME_SETTINGS,
    Setting.AUTOFILL_FILL_SUGGESTIONS,
    Setting.AUTOFILL_FILL_MANUAL_SELECTION,
    Setting.AUTOFILL_RESPECT_DISABLED_FLAG_TITLE,
    Setting.AUTOFILL_BLACKLIST_ENABLE,
    Setting.AUTOFILL_KEEP_UNLOCKED,
    Setting.AUTOFILL_V2_BLACKLIST,
    Setting.AUTOFILL_V2_DEFAULT_KEEPASS_TITLE,
    Setting.AUTOFILL_V2_DEFAULT_BITWARDEN_TITLE,
    Setting.AUTOFILL_V2_DEFAULT_MDBX_TITLE,
    Setting.DEFAULT_MANAGER_CREDENTIAL,
    Setting.DEFAULT_MANAGER_AUTOFILL,
    Setting.DEFAULT_MANAGER_INCLUDE_AUTOFILL,
    Setting.DEFAULT_MANAGER_KEEP_OTHERS -> Icons.Rounded.VpnKey
    Setting.THEME -> Icons.Rounded.Palette
    Setting.COLOR_SCHEME -> Icons.Rounded.Colorize
    Setting.INTERFACE_SCALE_TITLE -> Icons.Rounded.FormatSize
    Setting.LANGUAGE -> Icons.Rounded.Language
    Setting.BOTTOM_NAV_SETTINGS,
    Setting.NAV_V2_VAULT,
    Setting.NAV_PASSWORDS,
    Setting.NAV_AUTHENTICATOR,
    Setting.NAV_CARD_WALLET,
    Setting.NAV_GENERATOR,
    Setting.NAV_NOTES,
    Setting.NAV_PASSKEY,
    Setting.NAV_V2_SEND,
    Setting.NAV_STEAM,
    Setting.NAV_SETTINGS,
    Setting.BOTTOM_NAV_AUTO_HIDE_SINGLE_TAB_TITLE -> Icons.Rounded.ViewWeek
    Setting.EXTENSIONS_TITLE,
    Setting.RE_QUICK_INIT_TITLE,
    Setting.STEAM_MINI_PROFILE_BACKGROUND_TITLE,
    Setting.SWIPE_SELECTION_MODE,
    Setting.PASSWORD_CARD_DISPLAY_MODE_TITLE -> Icons.Rounded.Extension
    Setting.SMART_DEDUPLICATION -> Icons.Rounded.MergeType
    Setting.HAPTIC_FEEDBACK,
    Setting.HAPTIC_STRENGTH,
    Setting.VALIDATOR_VIBRATION -> Icons.Rounded.Vibration
    Setting.COPY_NEXT_CODE_WHEN_EXPIRING -> Icons.Rounded.ContentCopy
    Setting.CLIPBOARD_AUTO_CLEAR_TITLE -> Icons.Rounded.ContentPasteOff
    Setting.AUTO_FOCUS_SEARCH_ON_STARTUP_TITLE -> Icons.Rounded.Search
    Setting.ICON_SETTINGS_TITLE,
    Setting.ICON_SETTINGS_APP_ICON_TITLE,
    Setting.ICON_SETTINGS_MASTER_SWITCH,
    Setting.ICON_SETTINGS_PAGE_SWITCHES_TITLE,
    Setting.ICON_SETTINGS_UNMATCHED_STRATEGY_TITLE,
    Setting.ICON_SETTINGS_PRIORITY_TITLE,
    Setting.ICON_SETTINGS_SOURCE_TITLE,
    Setting.IMAGE_SOURCES_TITLE,
    Setting.ICON_SETTINGS_MASTER_TITLE,
    Setting.ICON_SETTINGS_PASSWORD_PAGE_TITLE,
    Setting.ICON_SETTINGS_AUTHENTICATOR_PAGE_TITLE,
    Setting.ICON_SETTINGS_PASSKEY_PAGE_TITLE -> Icons.Rounded.Apps
    Setting.VERSION,
    Setting.OPEN_SOURCE_LICENSES -> Icons.Rounded.Info
    Setting.UPDATE_CHECK_TITLE -> Icons.Rounded.Update
    Setting.UPDATE_AUTO_CHECK -> Icons.Rounded.Autorenew
    Setting.PREVIEW_FEATURES_TITLE,
    Setting.HIDE_FAB_ON_SCROLL_TITLE,
    Setting.BITWARDEN_BOTTOM_STATUS_BAR_TITLE -> Icons.Rounded.Science
    Setting.DEVELOPER_SETTINGS,
    Setting.DEVELOPER_HTTP,
    Setting.DEVELOPER_SELF_SIGNED,
    Setting.DEVELOPER_VIEW_LOGS,
    Setting.DEVELOPER_DISABLE_PASSWORD_VERIFICATION,
    Setting.DEVELOPER_BITWARDEN_FORENSICS_TOGGLE,
    Setting.DEVELOPER_BITWARDEN_FORENSICS_RAW_TOGGLE,
    Setting.DEVELOPER_BITWARDEN_FORENSICS_DIR,
    Setting.DEVELOPER_LAUNCHER_NAME_USE_PASS -> Icons.Rounded.Code
    Setting.HYPEROS_COMPATIBILITY_TITLE,
    Setting.HYPEROS_DIAGNOSTICS_TITLE,
    Setting.HYPEROS_MODULE_TITLE,
    Setting.AUTOFILL_HYPEROS_SAVE_COMPATIBILITY,
    Setting.HYPEROS_DRIFT_TITLE,
    Setting.HYPEROS_HOOK_RESET,
    Setting.HYPEROS_HOOK_SETTINGS,
    Setting.HYPEROS_HOOK_CHOOSER,
    Setting.HYPEROS_HOOK_HYBRID,
    Setting.AUTOFILL_SAVE_OVERLAY_PERMISSION_ACTION -> Icons.Rounded.PhoneAndroid
    Setting.PREDICTIVE_BACK,
    Setting.REDUCE_ANIMATIONS -> Icons.Rounded.Animation
    Setting.PAGE_ADJUST_CUSTOM_TITLE,
    Setting.VAULT_V2_HIERARCHICAL_LAYOUT_TITLE,
    Setting.VAULT_OVERVIEW_ENABLED_TITLE,
    Setting.WALLET_STACK_LOOP_TITLE,
    Setting.SEPARATE_USERNAME_ACCOUNT_TITLE,
    Setting.PASSWORD_LIST_CUSTOMIZATION_TITLE,
    Setting.PASSWORD_CARD_ADJUST_TITLE,
    Setting.AUTHENTICATOR_CARD_ADJUST_TITLE,
    Setting.PASSWORD_FIELD_CUSTOMIZATION_TITLE,
    Setting.PASSWORD_LIST_QUICK_FILTERS_SWITCH_TITLE,
    Setting.PASSWORD_LIST_CATEGORY_QUICK_FILTERS_SWITCH_TITLE,
    Setting.PASSWORD_LIST_QUICK_FOLDER_PATH_BANNER_SWITCH_TITLE,
    Setting.PASSWORD_LIST_SYSTEM_BACK_TO_PARENT_FOLDER_SWITCH_TITLE,
    Setting.PASSWORD_LIST_QUICK_ACCESS_SWITCH_TITLE,
    Setting.PASSWORD_CARD_SHOW_AUTHENTICATOR_TITLE,
    Setting.PASSWORD_CARD_HIDE_OTHER_CONTENT_WHEN_AUTHENTICATOR_TITLE,
    Setting.GROUP_MODE_MENU_TITLE,
    Setting.STACK_MODE_MENU_TITLE,
    Setting.WEBSITE_STACK_MATCH_MODE_TITLE,
    Setting.AUTHENTICATOR_CARD_DISPLAY_CONTENT_TITLE,
    Setting.UNIFIED_PROGRESS_BAR_TITLE,
    Setting.VALIDATOR_PROGRESS_BAR_STYLE,
    Setting.SMOOTH_PROGRESS_BAR_TITLE,
    Setting.ADD_BUTTON_MODE_TITLE,
    Setting.ADD_BUTTON_ACTIONS_TITLE,
    Setting.CUSTOMIZATION_FILTERS_NAVIGATION,
    Setting.PASSWORD_CARD_SHOW_AUTHENTICATOR_SWITCH_LABEL,
    Setting.AUTHENTICATOR_LAYOUT_TITLE,
    Setting.AUTHENTICATOR_SORT_TITLE,
    Setting.VALIDATOR_SETTINGS_SECTION,
    Setting.AUTHENTICATOR_CARD_HIDE_CODE_TITLE,
    Setting.PASSWORD_FIELD_CUSTOMIZATION_SYSTEM_FIELDS,
    Setting.PASSWORD_FIELD_CUSTOMIZATION_PRESET_SECTION_TITLE,
    Setting.PASSWORD_FIELD_CUSTOMIZATION_CLEAR_PRESET_FIELDS -> Icons.Rounded.Tune
    null -> when (category) {
        SettingsSearchCategory.SECURITY -> Icons.Rounded.Shield
        SettingsSearchCategory.DATA_MANAGEMENT -> Icons.Rounded.Sync
        SettingsSearchCategory.APPEARANCE -> Icons.Rounded.Palette
        SettingsSearchCategory.ABOUT -> Icons.Rounded.Info
        SettingsSearchCategory.DEVELOPER -> Icons.Rounded.Code
        SettingsSearchCategory.TOP_ENTRY -> Icons.Rounded.Tune
    }
}

@Composable
private fun SettingsSearchCategoryHeader(
    title: String,
    modifier: Modifier = Modifier,
) {
    Text(
        text = title,
        style = MaterialTheme.typography.titleSmall,
        color = MaterialTheme.colorScheme.primary,
        fontWeight = FontWeight.SemiBold,
        modifier = modifier
            .padding(start = 20.dp, end = 20.dp, top = 16.dp, bottom = 8.dp)
            .semantics { heading() },
    )
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun SettingsSearchEmptyState(
    modifier: Modifier = Modifier,
) {
    val colors = MaterialTheme.colorScheme
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 24.dp, vertical = 72.dp)
            .testTag("settings_search_results_empty"),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Surface(
            modifier = Modifier.size(64.dp),
            shape = MaterialShapes.SoftBurst.toShape(),
            color = colors.surfaceContainerHigh,
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = Icons.Rounded.SearchOff,
                    contentDescription = null,
                    tint = colors.onSurfaceVariant,
                    modifier = Modifier.size(28.dp),
                )
            }
        }
        Text(
            text = stringResource(R.string.settings_search_no_results),
            style = MaterialTheme.typography.titleMedium,
            color = colors.onSurface,
            textAlign = TextAlign.Center,
        )
        Text(
            text = stringResource(R.string.settings_search_empty_hint),
            style = MaterialTheme.typography.bodyMedium,
            color = colors.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
    }
}

@Composable
private fun SettingsSearchResultRow(
    result: SettingsSearchEntry,
    query: String,
    index: Int,
    totalItems: Int,
    onSelect: (SettingsSearchEntry) -> Unit,
    modifier: Modifier = Modifier,
    interactive: Boolean = true,
) {
    val colors = MaterialTheme.colorScheme
    val isDark = colors.surface.luminance() < 0.5f
    val isDestructive = remember(result.id, result.setting) { result.isDestructiveResult() }
    val icon = remember(result.id, result.setting, result.category) { result.searchResultIcon() }
    val shape = settingsSectionItemShape(index, totalItems)
    val iconTint = if (isDestructive) colors.error else colors.primary
    val iconWell = if (isDestructive) {
        colors.errorContainer.copy(alpha = if (isDark) 0.42f else 0.72f)
    } else {
        colors.primaryContainer.copy(alpha = if (isDark) 0.34f else 0.56f)
    }
    val highlightedTitle = remember(result.title, query, colors.primary) {
        highlightSettingsQueryMatches(
            text = result.title,
            query = query,
            highlightColor = colors.primary,
            highlightWeight = FontWeight.Bold,
        )
    }
    val settingsRootLabel = stringResource(R.string.settings_title)
    val compactLocation = remember(result.shortLocation, result.path, settingsRootLabel) {
        if (result.shortLocation.isNotBlank()) {
            result.shortLocation
        } else {
            result.path
                .split(" › ")
                .dropWhile { it == settingsRootLabel }
                .ifEmpty { listOf(result.path) }
                .joinToString(" › ")
        }
    }

    Surface(
        onClick = { onSelect(result) },
        enabled = interactive,
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp)
            .padding(bottom = if (index < totalItems - 1) 2.dp else 0.dp)
            .testTag("settings_search_result_${result.id}"),
        shape = shape,
        color = colors.surfaceContainer,
        tonalElevation = 0.dp,
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 68.dp)
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(iconWell),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = iconTint,
                    modifier = Modifier.size(21.dp),
                )
            }

            Spacer(Modifier.width(14.dp))

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(3.dp),
            ) {
                Text(
                    text = highlightedTitle,
                    style = MaterialTheme.typography.bodyLarge,
                    fontWeight = FontWeight.Medium,
                    color = colors.onSurface,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                if (compactLocation.isNotBlank()) {
                    Text(
                        text = compactLocation,
                        style = MaterialTheme.typography.labelSmall,
                        color = colors.onSurfaceVariant.copy(alpha = 0.68f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }

            Spacer(Modifier.width(10.dp))

            Icon(
                imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                contentDescription = null,
                tint = colors.onSurfaceVariant.copy(alpha = 0.6f),
                modifier = Modifier.size(20.dp),
            )
        }
    }
}

/**
 * Full-bleed compact search results overlay for [SettingsScreen], grouped in original Monica
 * category order. The active panel blocks touches from reaching the home list.
 */
@Composable
internal fun SettingsSearchResultsOverlay(
    query: String,
    groupedSections: List<GroupedSettingsSearchResults>,
    listState: LazyListState,
    topContentPadding: Dp,
    dockPadding: PaddingValues,
    onSelectResult: (SettingsSearchEntry) -> Unit,
    motionEnabled: Boolean,
    interactive: Boolean,
    modifier: Modifier = Modifier,
) {
    val colors = MaterialTheme.colorScheme
    val totalCount = remember(groupedSections) { groupedSections.sumOf { it.items.size } }
    val fadeIn = SettingsSearchListMotion.itemEnter.takeIf { motionEnabled }
    val fadeOut = SettingsSearchListMotion.itemExit.takeIf { motionEnabled }
    val placement = SettingsSearchListMotion.itemPlacement.takeIf { motionEnabled }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(colors.surface)
            .then(if (interactive) Modifier.pointerInput(Unit) { } else Modifier),
    ) {
        LazyColumn(
            state = listState,
            userScrollEnabled = interactive,
            modifier = Modifier
                .fillMaxSize()
                .readableWidth()
                .testTag("settings_search_results"),
            contentPadding = remember(topContentPadding, dockPadding) {
                SettingsSearchVerticalPadding(top = topContentPadding + 12.dp) {
                    dockPadding.calculateBottomPadding() + 84.dp
                }
            },
        ) {
            if (groupedSections.isEmpty()) {
                item(key = "empty_state", contentType = "empty") {
                    SettingsSearchEmptyState(Modifier.animateItem(fadeIn, placement, fadeOut))
                }
            } else {
                item(key = "result_count_header", contentType = "count") {
                    Text(
                        text = stringResource(R.string.settings_search_result_count, totalCount),
                        style = MaterialTheme.typography.labelLarge,
                        color = colors.onSurfaceVariant,
                        modifier = Modifier.animateItem(fadeIn, placement, fadeOut)
                            .padding(start = 20.dp, end = 20.dp, top = 4.dp, bottom = 4.dp),
                    )
                }

                groupedSections.forEach { section ->
                    item(key = "search_section_${section.category.name}", contentType = "section") {
                        SettingsSearchCategoryHeader(
                            title = stringResource(section.category.titleRes),
                            modifier = Modifier.animateItem(fadeIn, placement, fadeOut),
                        )
                    }

                    itemsIndexed(
                        items = section.items,
                        key = { _, item -> "search_result_${item.id}" },
                        contentType = { _, _ -> "result" },
                    ) { index, item ->
                        SettingsSearchResultRow(
                            result = item,
                            query = query,
                            index = index,
                            totalItems = section.items.size,
                            onSelect = onSelectResult,
                            modifier = Modifier.animateItem(fadeIn, placement, fadeOut),
                            interactive = interactive,
                        )
                    }
                }
            }
        }
    }
}

/**
 * Standalone Column presentation of compact grouped search results for callers that host results
 * inside an existing scrollable container.
 */
@Composable
internal fun SettingsSearchResults(
    results: List<SettingsSearchEntry>,
    onSelect: (SettingsSearchEntry) -> Unit,
    query: String = "",
    modifier: Modifier = Modifier,
) {
    val groupedSections = remember(results) { groupSettingsSearchResults(results) }
    val colors = MaterialTheme.colorScheme

    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(vertical = 8.dp)
            .testTag("settings_search_results"),
    ) {
        if (groupedSections.isEmpty()) {
            SettingsSearchEmptyState()
        } else {
            Text(
                text = stringResource(R.string.settings_search_result_count, results.size),
                style = MaterialTheme.typography.labelLarge,
                color = colors.onSurfaceVariant,
                modifier = Modifier.padding(start = 20.dp, end = 20.dp, top = 4.dp, bottom = 4.dp),
            )
            groupedSections.forEach { section ->
                SettingsSearchCategoryHeader(title = stringResource(section.category.titleRes))
                section.items.forEachIndexed { index, result ->
                    key(result.id) {
                        SettingsSearchResultRow(
                            result = result,
                            query = query,
                            index = index,
                            totalItems = section.items.size,
                            onSelect = onSelect,
                        )
                    }
                }
            }
        }
    }
}
