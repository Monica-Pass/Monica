package takagi.ru.monica.ui.quicksetup

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.CloudSync
import androidx.compose.material.icons.rounded.DashboardCustomize
import androidx.compose.material.icons.rounded.FilterList
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.GridView
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.Password
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.QuestionAnswer
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.SettingsSuggest
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.Storage
import androidx.compose.material.icons.rounded.SwapHoriz
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.UploadFile
import androidx.compose.material.icons.rounded.ViewList
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material.icons.rounded.Widgets
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import takagi.ru.monica.R
import takagi.ru.monica.data.AppSettings
import takagi.ru.monica.data.AuthenticatorCardDisplayField
import takagi.ru.monica.data.BottomNavContentTab
import takagi.ru.monica.data.Language
import takagi.ru.monica.data.PasswordCardDisplayField
import takagi.ru.monica.data.QuickSetupPreset
import takagi.ru.monica.data.UnifiedProgressBarMode
import takagi.ru.monica.data.VaultV2LayoutMode
import takagi.ru.monica.data.quickSetupVisibleTabs
import takagi.ru.monica.ui.screens.AuthenticatorCardLivePreview
import takagi.ru.monica.ui.screens.PasswordCardLivePreview
import takagi.ru.monica.ui.screens.QuickSetupBiometricChoice
import takagi.ru.monica.viewmodel.SettingsViewModel

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun WelcomeStepContent(
    selectedLanguage: Language,
    onOpenLanguageDialog: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme

    // Language selector card with Clover4Leaf emblem
    GroupedActionCard(
        icon = Icons.Rounded.Language,
        title = stringResource(languageLabelRes(selectedLanguage)),
        description = stringResource(R.string.qs_language_selection),
        badge = stringResource(R.string.qs_change),
        badgeEmphasized = true,
        iconPolygon = MaterialShapes.Clover4Leaf,
        onClick = onOpenLanguageDialog,
        modifier = Modifier.testTag("quick_setup_language_button"),
    )

    // Compact 2x2 M3E roadmap bento — each tile carries a distinct content-matched shape
    val pillars = listOf(
        Triple(Icons.Rounded.DashboardCustomize, R.string.qs_chip_preset, MaterialShapes.Clover4Leaf),
        Triple(Icons.Rounded.Widgets, R.string.qs_welcome_pillar_dock, MaterialShapes.Cookie9Sided),
        Triple(Icons.Rounded.Palette, R.string.page_adjust_custom_title, MaterialShapes.SoftBurst),
        Triple(Icons.Rounded.Shield, R.string.qs_step_protect_title, MaterialShapes.Pentagon),
    )
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        pillars.chunked(2).forEachIndexed { rowIdx, rowItems ->
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                rowItems.forEachIndexed { colIdx, (icon, labelRes, polygon) ->
                    val useTertiary = (rowIdx + colIdx) % 2 == 1
                    Surface(
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(20.dp),
                        color = colors.surfaceContainerLow,
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 11.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            ShapedIconBadge(
                                icon = icon,
                                polygon = polygon,
                                containerColor = if (useTertiary) colors.tertiaryContainer else colors.secondaryContainer,
                                contentColor = if (useTertiary) colors.onTertiaryContainer else colors.onSecondaryContainer,
                                size = 34.dp,
                                iconSize = 17.dp,
                            )
                            Text(
                                text = stringResource(labelRes),
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.SemiBold,
                                color = colors.onSurface,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }
            }
        }
    }

    // Authentic re-entry path hint matching ExtensionsScreen
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = colors.surfaceContainer,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Icon(
                imageVector = Icons.Rounded.SettingsSuggest,
                contentDescription = null,
                tint = colors.primary,
                modifier = Modifier.size(18.dp),
            )
            Text(
                text = quickSetupReentryPath(),
                style = MaterialTheme.typography.bodySmall,
                color = colors.onSurfaceVariant,
            )
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun PresetStepContent(
    settings: AppSettings,
    selectedPreset: QuickSetupPreset?,
    onPresetSelected: (QuickSetupPreset?) -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val haptics = LocalHapticFeedback.current
    val previewSettings = selectedPreset?.applyTo(settings) ?: settings
    val options: List<QuickSetupPreset?> = listOf(null) + QuickSetupPreset.entries

    PresetVisualStage(
        previewSettings = previewSettings,
        selectedPreset = selectedPreset,
    )

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .selectableGroup(),
        verticalArrangement = Arrangement.spacedBy(3.dp),
    ) {
        options.forEachIndexed { index, preset ->
            val selected = preset == selectedPreset
            val matchesCurrent = preset != null && preset.matches(settings)
            val interactionSource = remember { MutableInteractionSource() }
            val pressed by interactionSource.collectIsPressedAsState()
            val shape = rememberInteractiveGroupedShape(index, options.size, pressed)

            val modeTag = when (preset) {
                QuickSetupPreset.BITWARDEN_PREVIEW -> stringResource(R.string.vault_overview_enabled_title)
                QuickSetupPreset.BITWARDEN_LIST -> stringResource(R.string.authenticator_layout_standard)
                else -> null
            }

            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = shape,
                color = if (selected) colors.secondaryContainer else colors.surfaceContainerLow,
                border = if (selected) BorderStroke(1.5.dp, colors.primary) else null,
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("quick_setup_preset_${preset?.name ?: "CURRENT"}")
                        .selectable(
                            selected = selected,
                            role = Role.RadioButton,
                            interactionSource = interactionSource,
                            indication = ripple(),
                            onClick = {
                                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                onPresetSelected(preset)
                            },
                        )
                        .heightIn(min = 66.dp)
                        .padding(horizontal = 13.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    ExpressiveMorphIconBadge(
                        icon = preset?.icon() ?: Icons.Rounded.SettingsSuggest,
                        active = selected,
                        activePolygon = presetPolygon(preset),
                        activeContainer = colors.primary,
                        activeContent = colors.onPrimary,
                        inactiveContainer = colors.surfaceContainerHigh,
                        inactiveContent = colors.primary,
                        size = 40.dp,
                        iconSize = 19.dp,
                    )
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(2.dp),
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Text(
                                text = stringResource(preset?.titleRes() ?: R.string.qs_keep_layout),
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold,
                                color = if (selected) colors.onSecondaryContainer else colors.onSurface,
                                modifier = Modifier.weight(1f, fill = false),
                            )
                            if (modeTag != null) {
                                StatusPill(text = modeTag, emphasized = selected)
                            } else if (matchesCurrent) {
                                StatusPill(
                                    text = stringResource(R.string.qs_current_layout),
                                    emphasized = false,
                                )
                            }
                        }
                        Text(
                            text = stringResource(preset?.descriptionRes() ?: R.string.qs_keep_layout_desc),
                            style = MaterialTheme.typography.bodySmall,
                            color = if (selected) {
                                colors.onSecondaryContainer.copy(alpha = 0.84f)
                            } else {
                                colors.onSurfaceVariant
                            },
                        )
                    }

                    if (selected) {
                        Box(
                            modifier = Modifier
                                .size(24.dp)
                                .clip(CircleShape)
                                .background(colors.primary),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Check,
                                contentDescription = null,
                                tint = colors.onPrimary,
                                modifier = Modifier.size(15.dp),
                            )
                        }
                    } else {
                        Box(
                            modifier = Modifier
                                .size(22.dp)
                                .clip(CircleShape)
                                .background(colors.outlineVariant.copy(alpha = 0.6f)),
                            contentAlignment = Alignment.Center,
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(16.dp)
                                    .clip(CircleShape)
                                    .background(colors.surfaceContainerLow),
                            )
                        }
                    }
                }
            }
        }
    }

    Text(
        text = stringResource(R.string.qs_presets_hint),
        style = MaterialTheme.typography.bodySmall,
        color = colors.onSurfaceVariant,
        modifier = Modifier.padding(horizontal = 4.dp),
    )
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun CustomizeStepContent(
    settings: AppSettings,
    dark: Boolean,
    onColorSchemeSelected: (takagi.ru.monica.data.ColorScheme) -> Unit,
    viewModel: SettingsViewModel,
) {
    val colors = MaterialTheme.colorScheme
    val visibleTabs = settings.quickSetupVisibleTabs()
    val hasVault = BottomNavContentTab.VAULT_V2 in visibleTabs
    val hasPasswords = BottomNavContentTab.PASSWORDS in visibleTabs
    val hasPasswordCard = hasPasswords || hasVault
    val hasAuthenticator = BottomNavContentTab.AUTHENTICATOR in visibleTabs

    // Instant live Monica 6-scheme color studio card
    Surface(
        shape = RoundedCornerShape(22.dp),
        color = colors.surfaceContainerLow,
        modifier = Modifier
            .fillMaxWidth()
            .testTag("quick_setup_section_APPEARANCE"),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                ShapedIconBadge(
                    icon = Icons.Rounded.Palette,
                    polygon = MaterialShapes.SoftBurst,
                    containerColor = colors.primaryContainer,
                    contentColor = colors.onPrimaryContainer,
                    size = 36.dp,
                    iconSize = 18.dp,
                )
                Text(
                    text = stringResource(R.string.qs_color_scheme),
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = colors.onSurface,
                    modifier = Modifier.weight(1f),
                )
                StatusPill(
                    text = stringResource(colorSchemeLabelRes(settings.colorScheme)),
                    emphasized = true,
                )
            }
            ColorSchemeSwatchGrid(
                selectedScheme = settings.colorScheme,
                dark = dark,
                onSchemeSelected = onColorSchemeSelected,
            )
        }
    }

    var firstConditionalExpanded = false

    // 1. Vault V2 page adjustments (only if VAULT_V2 is in visible Dock)
    if (hasVault) {
        val openInitially = !firstConditionalExpanded
        firstConditionalExpanded = true
        val hierarchical = settings.vaultV2LayoutMode == VaultV2LayoutMode.HIERARCHICAL
        val vaultSummary = buildString {
            append(
                stringResource(
                    if (settings.vaultOverviewEnabled) {
                        R.string.vault_overview_enabled_title
                    } else {
                        R.string.authenticator_layout_standard
                    },
                ),
            )
            if (hierarchical) {
                append(" · ")
                append(stringResource(R.string.vault_v2_hierarchical_layout_title))
            }
        }
        ExpandableSetupSection(
            title = stringResource(R.string.nav_v2_vault),
            icon = Icons.Rounded.Home,
            subtitle = vaultSummary,
            iconPolygon = MaterialShapes.Clover4Leaf,
            initialExpanded = openInitially,
            headerTag = "quick_setup_section_VAULT",
        ) {
            VaultPreviewSchematic(
                overviewEnabled = settings.vaultOverviewEnabled,
                hierarchical = hierarchical,
            )
            InlineSwitchRow(
                icon = Icons.Rounded.GridView,
                title = stringResource(R.string.qs_vault_overview),
                subtitle = stringResource(R.string.vault_overview_enabled_desc),
                checked = settings.vaultOverviewEnabled,
                onCheckedChange = { viewModel.updateVaultOverviewEnabled(it) },
                modifier = Modifier.testTag("quick_setup_switch_vault_overview"),
            )
            InlineSwitchRow(
                icon = Icons.Rounded.Folder,
                title = stringResource(R.string.vault_v2_hierarchical_layout_title),
                subtitle = stringResource(R.string.vault_v2_hierarchical_layout_desc),
                checked = hierarchical,
                onCheckedChange = { enabled ->
                    viewModel.updateVaultV2LayoutMode(if (enabled) VaultV2LayoutMode.HIERARCHICAL else VaultV2LayoutMode.CLASSIC)
                },
                modifier = Modifier.testTag("quick_setup_switch_vault_hierarchy"),
            )
        }
    }

    // 2. Password list adjustments (only if PASSWORDS is in visible Dock)
    if (hasPasswords) {
        val openInitially = !firstConditionalExpanded
        firstConditionalExpanded = true
        val activeListParts = buildList {
            if (settings.passwordListQuickAccessEnabled) add(stringResource(R.string.password_quick_access_recent))
            if (settings.passwordListQuickFiltersEnabled) add(stringResource(R.string.qs_quick_filters))
            if (settings.passwordListCategoryQuickFiltersEnabled) add(stringResource(R.string.nav_notes))
        }
        ExpandableSetupSection(
            title = stringResource(R.string.qs_step_password_list_title),
            icon = Icons.Rounded.ViewList,
            subtitle = activeListParts.joinToString(" · ").ifEmpty { null },
            iconPolygon = MaterialShapes.Cookie6Sided,
            initialExpanded = openInitially,
            headerTag = "quick_setup_section_PASSWORD_LIST",
        ) {
            PasswordListHeaderPreview(
                quickAccessEnabled = settings.passwordListQuickAccessEnabled,
                quickFiltersEnabled = settings.passwordListQuickFiltersEnabled,
                categoryFiltersEnabled = settings.passwordListCategoryQuickFiltersEnabled,
            )
            InlineSwitchRow(
                icon = Icons.Rounded.Schedule,
                title = stringResource(R.string.qs_quick_access),
                checked = settings.passwordListQuickAccessEnabled,
                onCheckedChange = { viewModel.updatePasswordListQuickAccessEnabled(it) },
                modifier = Modifier.testTag("quick_setup_switch_pw_quick_access"),
            )
            InlineSwitchRow(
                icon = Icons.Rounded.FilterList,
                title = stringResource(R.string.qs_quick_filters),
                checked = settings.passwordListQuickFiltersEnabled,
                onCheckedChange = { viewModel.updatePasswordListQuickFiltersEnabled(it) },
                modifier = Modifier.testTag("quick_setup_switch_pw_quick_filters"),
            )
            InlineSwitchRow(
                icon = Icons.Rounded.DashboardCustomize,
                title = stringResource(R.string.qs_category_quick_filters),
                checked = settings.passwordListCategoryQuickFiltersEnabled,
                onCheckedChange = { viewModel.updatePasswordListCategoryQuickFiltersEnabled(it) },
                modifier = Modifier.testTag("quick_setup_switch_pw_category_filters"),
            )
        }
    }

    // 3. Password card adjustments (if PASSWORDS or VAULT_V2 is in visible Dock)
    if (hasPasswordCard) {
        val openInitially = !firstConditionalExpanded
        firstConditionalExpanded = true
        ExpandableSetupSection(
            title = stringResource(R.string.qs_step_password_card_title),
            icon = Icons.Rounded.Password,
            subtitle = stringResource(R.string.qs_live_preview),
            iconPolygon = MaterialShapes.Pentagon,
            initialExpanded = openInitially,
            headerTag = "quick_setup_section_PASSWORD_CARD",
        ) {
            PasswordCardLivePreview(settings, settings.passwordCardDisplayFields)
            InlineSwitchRow(
                icon = Icons.Rounded.Person,
                title = stringResource(R.string.qs_show_username),
                checked = PasswordCardDisplayField.USERNAME in settings.passwordCardDisplayFields,
                onCheckedChange = { checked ->
                    viewModel.updatePasswordCardDisplayFields(
                        togglePasswordCardFieldPreservingOthers(settings.passwordCardDisplayFields, PasswordCardDisplayField.USERNAME, checked),
                    )
                },
                modifier = Modifier.testTag("quick_setup_switch_pw_field_username"),
            )
            InlineSwitchRow(
                icon = Icons.Rounded.Language,
                title = stringResource(R.string.qs_show_website),
                checked = PasswordCardDisplayField.WEBSITE in settings.passwordCardDisplayFields,
                onCheckedChange = { checked ->
                    viewModel.updatePasswordCardDisplayFields(
                        togglePasswordCardFieldPreservingOthers(settings.passwordCardDisplayFields, PasswordCardDisplayField.WEBSITE, checked),
                    )
                },
                modifier = Modifier.testTag("quick_setup_switch_pw_field_website"),
            )
            InlineSwitchRow(
                icon = Icons.Rounded.Security,
                title = stringResource(R.string.qs_show_bound_authenticator),
                checked = settings.passwordCardShowAuthenticator,
                onCheckedChange = { viewModel.updatePasswordCardShowAuthenticator(it) },
                modifier = Modifier.testTag("quick_setup_switch_pw_show_auth"),
            )
            InlineSwitchRow(
                icon = Icons.Rounded.VisibilityOff,
                title = stringResource(R.string.qs_hide_other_when_authenticator),
                checked = settings.passwordCardHideOtherContentWhenAuthenticator,
                enabled = settings.passwordCardShowAuthenticator,
                onCheckedChange = {
                    viewModel.updatePasswordCardHideOtherContentWhenAuthenticator(it)
                },
                modifier = Modifier.testTag("quick_setup_switch_pw_hide_others"),
            )
        }
    }

    // 4. Authenticator card adjustments (only if AUTHENTICATOR is in visible Dock)
    if (hasAuthenticator) {
        val openInitially = !firstConditionalExpanded
        ExpandableSetupSection(
            title = stringResource(R.string.qs_step_authenticator_card_title),
            icon = Icons.Rounded.Security,
            subtitle = stringResource(R.string.qs_live_preview),
            iconPolygon = MaterialShapes.SoftBurst,
            initialExpanded = openInitially,
            headerTag = "quick_setup_section_AUTHENTICATOR_CARD",
        ) {
            AuthenticatorCardLivePreview(settings, settings.authenticatorCardDisplayFields)
            InlineSwitchRow(
                icon = Icons.Rounded.Shield,
                title = stringResource(R.string.qs_show_issuer),
                checked = AuthenticatorCardDisplayField.ISSUER in settings.authenticatorCardDisplayFields,
                onCheckedChange = { checked ->
                    viewModel.updateAuthenticatorCardDisplayFields(
                        toggleAuthenticatorFieldPreservingOthers(settings.authenticatorCardDisplayFields, AuthenticatorCardDisplayField.ISSUER, checked),
                    )
                },
                modifier = Modifier.testTag("quick_setup_switch_auth_field_issuer"),
            )
            InlineSwitchRow(
                icon = Icons.Rounded.Person,
                title = stringResource(R.string.qs_show_account_name),
                checked = AuthenticatorCardDisplayField.ACCOUNT_NAME in settings.authenticatorCardDisplayFields,
                onCheckedChange = { checked ->
                    viewModel.updateAuthenticatorCardDisplayFields(
                        toggleAuthenticatorFieldPreservingOthers(settings.authenticatorCardDisplayFields, AuthenticatorCardDisplayField.ACCOUNT_NAME, checked),
                    )
                },
                modifier = Modifier.testTag("quick_setup_switch_auth_field_account"),
            )
            InlineSwitchRow(
                icon = Icons.Rounded.Widgets,
                title = stringResource(R.string.qs_unified_progress_bar),
                checked = settings.validatorUnifiedProgressBar == UnifiedProgressBarMode.ENABLED,
                onCheckedChange = { enabled ->
                    viewModel.updateValidatorUnifiedProgressBar(if (enabled) UnifiedProgressBarMode.ENABLED else UnifiedProgressBarMode.DISABLED)
                },
                modifier = Modifier.testTag("quick_setup_switch_auth_unified_bar"),
            )
            InlineSwitchRow(
                icon = Icons.Rounded.AutoAwesome,
                title = stringResource(R.string.qs_smooth_progress_animation),
                checked = settings.validatorSmoothProgress,
                onCheckedChange = { viewModel.updateValidatorSmoothProgress(it) },
                modifier = Modifier.testTag("quick_setup_switch_auth_smooth"),
            )
        }
    }
    if (BottomNavContentTab.NOTES in visibleTabs) {
        ExpandableSetupSection(
            title = stringResource(R.string.nav_notes),
            subtitle = stringResource(if (settings.noteGridLayout) R.string.authenticator_layout_tile else R.string.authenticator_layout_standard),
            icon = Icons.Rounded.Description,
            iconPolygon = MaterialShapes.Pill,
            initialExpanded = !firstConditionalExpanded && !hasAuthenticator,
            headerTag = "quick_setup_section_NOTES",
        ) {
            InlineSwitchRow(
                icon = Icons.Rounded.GridView,
                title = stringResource(R.string.authenticator_layout_tile),
                checked = settings.noteGridLayout,
                onCheckedChange = viewModel::updateNoteGridLayout,
                modifier = Modifier.testTag("quick_setup_switch_note_tiles"),
            )
        }
    }

}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun SecurityStepContent(
    biometricEnabled: Boolean,
    masterPasswordSet: Boolean,
    securityQuestionsSet: Boolean,
    onOpenMasterPassword: () -> Unit,
    onOpenSecurityQuestions: () -> Unit,
    onOpenAutofillSettings: () -> Unit,
    onBiometricChange: (Boolean) -> Unit,
) {
    val colors = MaterialTheme.colorScheme

    Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
        SectionLabel(stringResource(R.string.qs_step_security_title))
        Spacer(Modifier.size(2.dp))
        GroupedActionCard(
            icon = Icons.Rounded.Password,
            title = stringResource(R.string.qs_master_password),
            description = stringResource(
                if (masterPasswordSet) R.string.qs_master_password_set else R.string.qs_master_password_unset,
            ),
            badge = stringResource(if (masterPasswordSet) R.string.qs_completed else R.string.qs_go_setup),
            badgeEmphasized = masterPasswordSet,
            iconPolygon = MaterialShapes.Pentagon,
            groupIndex = 0,
            groupSize = 3,
            onClick = onOpenMasterPassword,
            modifier = Modifier.testTag("quick_setup_route_MASTER_PASSWORD"),
        )

        QuickSetupBiometricChoice(biometricEnabled, onBiometricChange)

        GroupedActionCard(
            icon = Icons.Rounded.QuestionAnswer,
            title = stringResource(R.string.qs_security_questions),
            description = stringResource(
                if (securityQuestionsSet) R.string.qs_security_questions_set else R.string.qs_security_questions_unset,
            ),
            badge = stringResource(if (securityQuestionsSet) R.string.qs_completed else R.string.permission_importance_optional),
            badgeEmphasized = securityQuestionsSet,
            iconPolygon = MaterialShapes.Gem,
            groupIndex = 2,
            groupSize = 3,
            onClick = onOpenSecurityQuestions,
            modifier = Modifier.testTag("quick_setup_route_SECURITY_QUESTIONS"),
        )
    }

    Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
        SectionLabel(stringResource(R.string.qs_step_autofill_title))
        Spacer(Modifier.size(2.dp))
        GroupedActionCard(
            icon = Icons.Rounded.Security,
            title = stringResource(R.string.qs_autofill_enable),
            description = stringResource(R.string.qs_autofill_enable_desc),
            badge = stringResource(R.string.qs_open_autofill_settings),
            badgeEmphasized = true,
            iconPolygon = MaterialShapes.SoftBurst,
            containerColor = colors.secondaryContainer.copy(alpha = 0.55f),
            onClick = onOpenAutofillSettings,
            modifier = Modifier.testTag("quick_setup_route_AUTOFILL"),
        )
    }

    Text(
        text = stringResource(R.string.qs_autofill_hint),
        style = MaterialTheme.typography.bodySmall,
        color = colors.onSurfaceVariant,
        modifier = Modifier.padding(horizontal = 4.dp),
    )
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun DataImportStepContent(
    onOpenBitwardenSettings: () -> Unit,
    onOpenLocalKeePass: () -> Unit,
    onOpenWebDavBackup: () -> Unit,
    onOpenImportData: (Boolean) -> Unit,
) {
    val colors = MaterialTheme.colorScheme

    Surface(
        shape = RoundedCornerShape(16.dp),
        color = colors.surfaceContainerHigh,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Text(
            text = stringResource(R.string.qs_data_optional),
            style = MaterialTheme.typography.bodySmall,
            color = colors.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 9.dp),
        )
    }

    // Group 1: Connect & Sync (Bitwarden, KeePass, WebDAV)
    Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
        SectionLabel(stringResource(R.string.sync_backup_title))
        Spacer(Modifier.size(2.dp))
        GroupedActionCard(
            icon = Icons.Rounded.CloudSync,
            title = stringResource(R.string.qs_link_bitwarden),
            description = stringResource(R.string.qs_link_bitwarden_desc),
            badge = stringResource(R.string.qs_go_link),
            iconPolygon = MaterialShapes.Clover4Leaf,
            groupIndex = 0,
            groupSize = 3,
            onClick = onOpenBitwardenSettings,
            modifier = Modifier.testTag("quick_setup_route_BITWARDEN"),
        )
        GroupedActionCard(
            icon = Icons.Rounded.Key,
            title = stringResource(R.string.qs_link_keepass),
            description = stringResource(R.string.qs_link_keepass_desc),
            badge = stringResource(R.string.qs_go_link),
            iconPolygon = MaterialShapes.Pentagon,
            groupIndex = 1,
            groupSize = 3,
            onClick = onOpenLocalKeePass,
            modifier = Modifier.testTag("quick_setup_route_KEEPASS"),
        )
        GroupedActionCard(
            icon = Icons.Rounded.Link,
            title = stringResource(R.string.qs_link_webdav),
            description = stringResource(R.string.qs_link_webdav_desc),
            badge = stringResource(R.string.qs_go_setup),
            iconPolygon = MaterialShapes.Cookie6Sided,
            groupIndex = 2,
            groupSize = 3,
            onClick = onOpenWebDavBackup,
            modifier = Modifier.testTag("quick_setup_route_WEBDAV"),
        )
    }

    // Group 2: One-Time Import (From apps, Manual file)
    Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
        SectionLabel(stringResource(R.string.qs_step_data_import_title))
        Spacer(Modifier.size(2.dp))
        GroupedActionCard(
            icon = Icons.Rounded.SwapHoriz,
            title = stringResource(R.string.qs_import_from_apps),
            description = stringResource(R.string.qs_import_from_apps_desc),
            badge = stringResource(R.string.qs_go_import),
            iconPolygon = MaterialShapes.Gem,
            groupIndex = 0,
            groupSize = 2,
            onClick = { onOpenImportData(true) },
            modifier = Modifier.testTag("quick_setup_route_IMPORT_APPS"),
        )
        GroupedActionCard(
            icon = Icons.Rounded.UploadFile,
            title = stringResource(R.string.qs_manual_import),
            description = stringResource(R.string.qs_manual_import_desc),
            badge = stringResource(R.string.qs_go_import),
            iconPolygon = MaterialShapes.SoftBurst,
            groupIndex = 1,
            groupSize = 2,
            onClick = { onOpenImportData(false) },
            modifier = Modifier.testTag("quick_setup_route_IMPORT_FILES"),
        )
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun ReadyStepContent(
    settings: AppSettings,
    masterPasswordSet: Boolean,
    onJumpToStep: (QuickSetupStep) -> Unit,
    onOpenMonicaPlus: () -> Unit,
    databaseLabel: String?,
) {
    val colors = MaterialTheme.colorScheme
    val visibleTabs = settings.quickSetupVisibleTabs()
    val matchedPreset = QuickSetupPreset.entries.firstOrNull { it.matches(settings) }
    val activePalette = colors
    val tabNamesSummary = visibleTabs.map { stringResource(tabShortLabelRes(it)) }.joinToString(" · ")

    // Final layout & palette summary stage
    Surface(
        shape = RoundedCornerShape(24.dp),
        color = colors.surfaceContainerLow,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                ShapedIconBadge(
                    icon = matchedPreset?.icon() ?: Icons.Rounded.DashboardCustomize,
                    polygon = presetPolygon(matchedPreset),
                    containerColor = colors.primaryContainer,
                    contentColor = colors.onPrimaryContainer,
                    size = 36.dp,
                    iconSize = 18.dp,
                )
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    Text(
                        text = stringResource(matchedPreset?.titleRes() ?: R.string.qs_current_layout),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = colors.onSurface,
                    )
                    Text(
                        text = "${stringResource(languageLabelRes(settings.language))} · ${stringResource(R.string.qs_preset_tabs_count, visibleTabs.size)}",
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.onSurfaceVariant,
                    )
                }
                FilledTonalButton(
                    onClick = { onJumpToStep(QuickSetupStep.PRESET) },
                    shape = CircleShape,
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                    modifier = Modifier
                        .heightIn(min = 34.dp)
                        .testTag("quick_setup_ready_edit_PRESET"),
                ) {
                    Text(
                        text = stringResource(R.string.qs_chip_preset),
                        style = MaterialTheme.typography.labelMedium,
                    )
                }
            }

            MonicaDockPreviewBar(tabs = visibleTabs)

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 2.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                TriTonePaletteDot(
                    primary = activePalette.primary,
                    container = activePalette.primaryContainer,
                    tertiary = activePalette.tertiary,
                    ringColor = colors.outlineVariant,
                    selected = true,
                    modifier = Modifier.size(22.dp),
                )
                Text(
                    text = stringResource(colorSchemeLabelRes(settings.colorScheme)),
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold,
                    color = colors.onSurface,
                )
            }
        }
    }

    // Quick jump-back edit cards
    Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
        SectionLabel(stringResource(R.string.page_adjust_custom_title))
        Spacer(Modifier.size(2.dp))
        GroupedActionCard(
            icon = Icons.Rounded.Widgets,
            title = stringResource(R.string.qs_step_bottom_nav_title),
            description = tabNamesSummary,
            badge = stringResource(R.string.qs_change),
            iconPolygon = MaterialShapes.Cookie9Sided,
            groupIndex = 0,
            groupSize = 4,
            onClick = { onJumpToStep(QuickSetupStep.BOTTOM_NAV) },
            modifier = Modifier.testTag("quick_setup_ready_edit_BOTTOM_NAV"),
        )
        GroupedActionCard(
            icon = Icons.Rounded.Tune,
            title = stringResource(R.string.qs_step_customize_title),
            description = stringResource(colorSchemeLabelRes(settings.colorScheme)),
            badge = stringResource(R.string.qs_change),
            iconPolygon = MaterialShapes.SoftBurst,
            groupIndex = 1,
            groupSize = 4,
            onClick = { onJumpToStep(QuickSetupStep.CUSTOMIZE) },
            modifier = Modifier.testTag("quick_setup_ready_edit_CUSTOMIZE"),
        )
        GroupedActionCard(
            icon = Icons.Rounded.Shield,
            title = stringResource(R.string.qs_step_security_title),
            description = stringResource(
                if (masterPasswordSet) R.string.qs_master_password_set else R.string.qs_master_password_unset,
            ),
            badge = stringResource(R.string.qs_change),
            iconPolygon = MaterialShapes.Pentagon,
            groupIndex = 2,
            groupSize = 4,
            onClick = { onJumpToStep(QuickSetupStep.SECURITY) },
            modifier = Modifier.testTag("quick_setup_ready_edit_SECURITY"),
        )
        GroupedActionCard(
            icon = Icons.Rounded.UploadFile,
            title = stringResource(R.string.qs_step_data_import_title),
            description = stringResource(R.string.qs_data_optional),
            badge = stringResource(R.string.qs_go_import),
            iconPolygon = MaterialShapes.Gem,
            groupIndex = 3,
            groupSize = 4,
            onClick = { onJumpToStep(QuickSetupStep.DATA_IMPORT) },
            modifier = Modifier.testTag("quick_setup_ready_edit_DATA_IMPORT"),
        )
    }

    if (databaseLabel != null) {
        GroupedActionCard(
            icon = Icons.Rounded.Storage,
            title = stringResource(R.string.all_create_default_database_title),
            description = databaseLabel,
            badge = stringResource(R.string.qs_change),
            onClick = { onJumpToStep(QuickSetupStep.DEFAULT_DATABASE) },
            modifier = Modifier.testTag("quick_setup_ready_edit_DEFAULT_DATABASE"),
        )
    }

    // Authentic re-entry path card
    Surface(
        shape = RoundedCornerShape(20.dp),
        color = colors.surfaceContainer,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 11.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Icon(
                imageVector = Icons.Rounded.SettingsSuggest,
                contentDescription = null,
                tint = colors.primary,
                modifier = Modifier.size(20.dp),
            )
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = stringResource(R.string.re_quick_init_title),
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold,
                    color = colors.onSurface,
                )
                Text(
                    text = quickSetupReentryPath(),
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.onSurfaceVariant,
                )
            }
        }
    }

    // Optional expandable Monica Plus section matching production
    ExpandableSetupSection(
        title = stringResource(R.string.qs_step_monica_plus_title),
        icon = Icons.Rounded.AutoAwesome,
        subtitle = stringResource(if (settings.isPlusActivated) R.string.qs_plus_activated else R.string.permission_importance_optional),
        iconPolygon = MaterialShapes.Sunny,
        initialExpanded = false,
        headerTag = "quick_setup_section_MONICA_PLUS",
    ) {
        Text(
            text = stringResource(
                if (settings.isPlusActivated) R.string.qs_plus_activated else R.string.qs_plus_prompt,
            ),
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
            color = colors.onSurface,
        )
        Text(
            text = stringResource(
                if (settings.isPlusActivated) R.string.qs_plus_activated_desc else R.string.qs_plus_prompt_desc,
            ),
            style = MaterialTheme.typography.bodyMedium,
            color = colors.onSurfaceVariant,
        )
        if (!settings.isPlusActivated) {
            Button(
                onClick = onOpenMonicaPlus,
                shape = CircleShape,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .testTag("quick_setup_route_MONICA_PLUS"),
            ) {
                Text(
                    text = stringResource(R.string.qs_open_monica_plus),
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                )
                Spacer(Modifier.width(4.dp))
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp),
                )
            }
        }
    }
}

@Composable
private fun quickSetupReentryPath() = listOf(
    stringResource(R.string.nav_settings),
    stringResource(R.string.extensions_title),
    stringResource(R.string.re_quick_init_title),
).joinToString(" › ")
