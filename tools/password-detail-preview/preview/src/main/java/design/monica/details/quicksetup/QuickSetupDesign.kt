package design.monica.details.quicksetup

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.CloudSync
import androidx.compose.material.icons.rounded.DashboardCustomize
import androidx.compose.material.icons.rounded.FilterList
import androidx.compose.material.icons.rounded.Fingerprint
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.GridView
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Info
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
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.ripple
import androidx.compose.material3.toShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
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
import design.monica.details.R
import takagi.ru.monica.data.AppSettings
import takagi.ru.monica.data.AuthenticatorCardDisplayField
import takagi.ru.monica.data.BottomNavContentTab
import takagi.ru.monica.data.Language
import takagi.ru.monica.data.PasswordCardDisplayField
import takagi.ru.monica.data.QuickSetupPreset
import takagi.ru.monica.data.UnifiedProgressBarMode
import takagi.ru.monica.data.VaultV2LayoutMode
import takagi.ru.monica.data.quickSetupVisibleTabs

@Composable
internal fun QuickSetupDesign(
    dark: Boolean,
    revisit: Boolean,
    motionEnabled: Boolean,
    onLanguageChanged: (Language) -> Unit = {},
    onDone: (skipped: Boolean) -> Unit,
) {
    val steps = QuickSetupStep.entries
    var settings by rememberSaveable(revisit, stateSaver = QuickSetupSettingsSaver) {
        mutableStateOf(initialQuickSetupSettings(revisit))
    }
    var stepIndex by rememberSaveable { mutableIntStateOf(0) }
    var pendingPresetName by rememberSaveable { mutableStateOf<String?>(null) }
    var returnToReady by rememberSaveable { mutableStateOf(false) }
    var dockDragging by remember { mutableStateOf(false) }
    var showLanguageDialog by rememberSaveable { mutableStateOf(false) }
    var activePreviewRoute by remember { mutableStateOf<QuickSetupPreviewRoute?>(null) }

    val pendingPreset = pendingPresetName?.let { name ->
        QuickSetupPreset.entries.firstOrNull { it.name == name }
    }
    val step = steps[stepIndex.coerceIn(steps.indices)]
    val stepStateHolder = rememberSaveableStateHolder()

    // First-time setup runs right after setting the master password; revisit also has it set.
    val masterPasswordSet = true
    val securityQuestionsSet = false

    BackHandler(
        enabled = activePreviewRoute != null ||
            showLanguageDialog ||
            dockDragging ||
            returnToReady ||
            stepIndex > 0,
    ) {
        when {
            activePreviewRoute != null -> activePreviewRoute = null
            showLanguageDialog -> showLanguageDialog = false
            dockDragging -> Unit
            returnToReady && step != QuickSetupStep.READY -> {
                returnToReady = false
                pendingPresetName = null
                stepIndex = QuickSetupStep.READY.ordinal
            }
            stepIndex > 0 -> stepIndex -= 1
        }
    }

    ProductionQuickSetupTheme(
        scheme = settings.colorScheme,
        dark = dark,
        animateSchemeChanges = motionEnabled,
    ) {
        CompositionLocalProvider(LocalQuickSetupMotionEnabled provides motionEnabled) {
            val primaryButtonText = stringResource(
                when {
                    step == QuickSetupStep.WELCOME ->
                        if (revisit) R.string.qs_start_revisit else R.string.qs_start
                    step == QuickSetupStep.PRESET && pendingPreset != null ->
                        if (returnToReady) R.string.qs_use_preset_return else R.string.qs_use_preset
                    step == QuickSetupStep.PRESET ->
                        if (returnToReady) R.string.qs_return_summary else R.string.qs_keep_and_next
                    step == QuickSetupStep.READY ->
                        if (revisit) R.string.qs_done_revisit else R.string.qs_enter_monica
                    returnToReady -> R.string.qs_return_summary
                    else -> R.string.qs_next
                },
            )

            Scaffold(
                containerColor = MaterialTheme.colorScheme.surface,
                topBar = {
                    QuickSetupTopBar(
                        step = step,
                        stepIndex = stepIndex,
                        totalSteps = steps.size,
                        returnToReady = returnToReady,
                        enabled = !dockDragging,
                        onSkip = { onDone(true) },
                        onReturnToReady = {
                            returnToReady = false
                            pendingPresetName = null
                            stepIndex = QuickSetupStep.READY.ordinal
                        },
                    )
                },
                bottomBar = {
                    QuickSetupBottomBar(
                        primaryText = primaryButtonText,
                        isFinalAction = step == QuickSetupStep.READY,
                        enabled = !dockDragging,
                        onBack = when {
                            stepIndex == 0 -> null
                            returnToReady && step != QuickSetupStep.READY -> ({
                                returnToReady = false
                                pendingPresetName = null
                                stepIndex = QuickSetupStep.READY.ordinal
                            })
                            else -> ({ stepIndex -= 1 })
                        },
                        onNext = {
                            when {
                                step == QuickSetupStep.READY -> onDone(false)
                                step == QuickSetupStep.PRESET && pendingPreset != null -> {
                                    settings = pendingPreset.applyTo(settings)
                                    // Clear staged preset so returning later preserves subsequent edits.
                                    pendingPresetName = null
                                    if (returnToReady) {
                                        returnToReady = false
                                        stepIndex = QuickSetupStep.READY.ordinal
                                    } else {
                                        stepIndex += 1
                                    }
                                }
                                returnToReady -> {
                                    returnToReady = false
                                    stepIndex = QuickSetupStep.READY.ordinal
                                }
                                else -> stepIndex += 1
                            }
                        },
                    )
                },
            ) { innerPadding ->
                AnimatedContent(
                    targetState = step,
                    transitionSpec = {
                        if (!motionEnabled) {
                            EnterTransition.None togetherWith ExitTransition.None
                        } else {
                            val dir = if (targetState.ordinal >= initialState.ordinal) 1 else -1
                            (slideInHorizontally(tween(220)) { it * dir / 7 } + fadeIn(tween(180)))
                                .togetherWith(slideOutHorizontally(tween(180)) { -it * dir / 7 } + fadeOut(tween(130)))
                        }
                    },
                    label = "quickSetupStepTransition",
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding),
                ) { targetStep ->
                    stepStateHolder.SaveableStateProvider(targetStep.name) {
                        if (targetStep == QuickSetupStep.BOTTOM_NAV) {
                            QuickSetupDockStep(
                                settings = settings,
                                onDraggingChanged = { dockDragging = it },
                                onNavigationChanged = { order, visible ->
                                    settings = settings.withQuickSetupNavigation(order, visible)
                                },
                            )
                        } else {
                            Column(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .testTag("quick_setup_${targetStep.name}")
                                    .verticalScroll(rememberScrollState())
                                    .padding(horizontal = 16.dp, vertical = 14.dp),
                                verticalArrangement = Arrangement.spacedBy(14.dp),
                            ) {
                                if (targetStep != QuickSetupStep.WELCOME) {
                                    StepHeading(
                                        title = stringResource(
                                            if (targetStep == QuickSetupStep.READY && revisit) {
                                                R.string.qs_step_ready_revisit_title
                                            } else {
                                                targetStep.titleRes
                                            },
                                        ),
                                        subtitle = stringResource(targetStep.subtitleRes),
                                    )
                                }

                                when (targetStep) {
                                    QuickSetupStep.WELCOME -> WelcomeStepContent(
                                        revisit = revisit,
                                        selectedLanguage = settings.language,
                                        onOpenLanguageDialog = { showLanguageDialog = true },
                                        onJumpToSummary = {
                                            returnToReady = false
                                            stepIndex = QuickSetupStep.READY.ordinal
                                        },
                                    )

                                    QuickSetupStep.PRESET -> PresetStepContent(
                                        settings = settings,
                                        selectedPreset = pendingPreset,
                                        onPresetSelected = { pendingPresetName = it?.name },
                                    )

                                    QuickSetupStep.BOTTOM_NAV -> Unit

                                    QuickSetupStep.CUSTOMIZE -> CustomizeStepContent(
                                        settings = settings,
                                        dark = dark,
                                        onSettingsChange = { settings = it },
                                    )

                                    QuickSetupStep.SECURITY -> SecurityStepContent(
                                        biometricEnabled = settings.biometricEnabled,
                                        masterPasswordSet = masterPasswordSet,
                                        securityQuestionsSet = securityQuestionsSet,
                                        onOpenRoute = { activePreviewRoute = it },
                                    )

                                    QuickSetupStep.DATA_IMPORT -> DataImportStepContent(
                                        onOpenRoute = { activePreviewRoute = it },
                                    )

                                    QuickSetupStep.READY -> ReadyStepContent(
                                        settings = settings,
                                        dark = dark,
                                        masterPasswordSet = masterPasswordSet,
                                        onJumpToStep = { target ->
                                            returnToReady = true
                                            pendingPresetName = null
                                            stepIndex = target.ordinal
                                        },
                                        onOpenRoute = { activePreviewRoute = it },
                                    )
                                }
                            }
                        }
                    }
                }
            }

            if (showLanguageDialog) {
                QuickSetupLanguageDialog(
                    currentLanguage = settings.language,
                    onLanguageSelected = { chosen ->
                        showLanguageDialog = false
                        settings = settings.copy(language = chosen)
                        onLanguageChanged(chosen)
                    },
                    onDismiss = { showLanguageDialog = false },
                )
            }

            activePreviewRoute?.let { route ->
                PreviewRouteNoticeSheet(
                    route = route,
                    onDismiss = { activePreviewRoute = null },
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun WelcomeStepContent(
    revisit: Boolean,
    selectedLanguage: Language,
    onOpenLanguageDialog: () -> Unit,
    onJumpToSummary: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme

    // Expressive solid brand hero
    Surface(
        shape = RoundedCornerShape(28.dp),
        color = colors.primaryContainer,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Surface(
                    shape = MaterialShapes.Cookie7Sided.toShape(),
                    color = colors.primary,
                    contentColor = colors.onPrimary,
                    modifier = Modifier.size(48.dp),
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Rounded.Shield,
                            contentDescription = null,
                            modifier = Modifier.size(24.dp),
                        )
                    }
                }
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Text(
                        text = "Monica",
                        style = MaterialTheme.typography.headlineMedium,
                        fontWeight = FontWeight.Bold,
                        color = colors.onPrimaryContainer,
                    )
                    Surface(
                        shape = CircleShape,
                        color = colors.surfaceContainerLowest,
                    ) {
                        Text(
                            text = stringResource(
                                if (revisit) R.string.qs_welcome_badge_revisit else R.string.qs_welcome_badge_first,
                            ),
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = colors.primary,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 3.dp),
                        )
                    }
                }
            }

            Text(
                text = stringResource(
                    if (revisit) R.string.qs_welcome_revisit_heading else R.string.qs_welcome_heading,
                ),
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
                color = colors.onPrimaryContainer,
            )
            Text(
                text = stringResource(
                    if (revisit) R.string.qs_welcome_revisit_desc else R.string.qs_welcome_desc,
                ),
                style = MaterialTheme.typography.bodyMedium,
                color = colors.onPrimaryContainer.copy(alpha = 0.85f),
            )

            if (revisit) {
                FilledTonalButton(
                    onClick = onJumpToSummary,
                    shape = CircleShape,
                    modifier = Modifier.testTag("quick_setup_jump_ready"),
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                ) {
                    Text(
                        text = stringResource(R.string.qs_welcome_jump_summary),
                        style = MaterialTheme.typography.labelLarge,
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

    // Language selector card
    GroupedActionCard(
        icon = Icons.Rounded.Language,
        title = languageDisplayName(selectedLanguage),
        description = stringResource(R.string.qs_language_selection),
        badge = stringResource(R.string.qs_change),
        badgeEmphasized = true,
        onClick = onOpenLanguageDialog,
        modifier = Modifier.testTag("quick_setup_language_button"),
    )

    if (!selectedLanguage.isSupportedInStandalonePreview()) {
        Surface(
            shape = RoundedCornerShape(16.dp),
            color = colors.surfaceContainerHigh,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                verticalAlignment = Alignment.Top,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Icon(
                    imageVector = Icons.Rounded.Info,
                    contentDescription = null,
                    tint = colors.primary,
                    modifier = Modifier
                        .padding(top = 1.dp)
                        .size(18.dp),
                )
                Text(
                    text = stringResource(R.string.qs_lang_preview_only_note, languageDisplayName(selectedLanguage)),
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.onSurfaceVariant,
                )
            }
        }
    }

    // Compact 2x2 overview of what the wizard configures
    val pillars = listOf(
        Icons.Rounded.DashboardCustomize to R.string.qs_welcome_pillar_preset,
        Icons.Rounded.Widgets to R.string.qs_welcome_pillar_dock,
        Icons.Rounded.Palette to R.string.qs_welcome_pillar_pages,
        Icons.Rounded.Shield to R.string.qs_welcome_pillar_security,
    )
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        pillars.chunked(2).forEach { rowItems ->
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                rowItems.forEach { (icon, labelRes) ->
                    Surface(
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(18.dp),
                        color = colors.surfaceContainerLow,
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(32.dp)
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(colors.surfaceContainerHigh),
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(
                                    imageVector = icon,
                                    contentDescription = null,
                                    tint = colors.primary,
                                    modifier = Modifier.size(17.dp),
                                )
                            }
                            Text(
                                text = stringResource(labelRes),
                                style = MaterialTheme.typography.labelLarge,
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
    Row(
        modifier = Modifier.padding(horizontal = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Icon(
            imageVector = Icons.Rounded.SettingsSuggest,
            contentDescription = null,
            tint = colors.onSurfaceVariant,
            modifier = Modifier.size(16.dp),
        )
        Text(
            text = stringResource(R.string.qs_welcome_reentry_hint),
            style = MaterialTheme.typography.bodySmall,
            color = colors.onSurfaceVariant,
        )
    }
}

@Composable
private fun PresetStepContent(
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
                QuickSetupPreset.BITWARDEN_PREVIEW -> stringResource(R.string.qs_preset_badge_overview)
                QuickSetupPreset.BITWARDEN_LIST -> stringResource(R.string.qs_preset_badge_list)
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
                        .heightIn(min = 74.dp)
                        .padding(horizontal = 14.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .size(40.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .background(if (selected) colors.primaryContainer else colors.surfaceContainerHigh),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = preset?.icon() ?: Icons.Rounded.SettingsSuggest,
                            contentDescription = null,
                            tint = if (selected) colors.onPrimaryContainer else colors.primary,
                            modifier = Modifier.size(20.dp),
                        )
                    }
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(3.dp),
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
                                    text = stringResource(R.string.qs_preset_badge_active),
                                    emphasized = false,
                                )
                            }
                        }
                        Text(
                            text = stringResource(preset?.descriptionRes() ?: R.string.qs_keep_layout_desc),
                            style = MaterialTheme.typography.bodySmall,
                            color = if (selected) {
                                colors.onSecondaryContainer.copy(alpha = 0.82f)
                            } else {
                                colors.onSurfaceVariant
                            },
                        )
                    }

                    // Clean expressive selection indicator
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
                                .size(24.dp)
                                .clip(CircleShape)
                                .background(colors.surfaceContainerLowest),
                            contentAlignment = Alignment.Center,
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(18.dp)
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

@Composable
private fun CustomizeStepContent(
    settings: AppSettings,
    dark: Boolean,
    onSettingsChange: (AppSettings) -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val visibleTabs = settings.quickSetupVisibleTabs()
    val hasVault = BottomNavContentTab.VAULT_V2 in visibleTabs
    val hasPasswords = BottomNavContentTab.PASSWORDS in visibleTabs
    val hasPasswordCard = hasPasswords || hasVault
    val hasAuthenticator = BottomNavContentTab.AUTHENTICATOR in visibleTabs

    // Always-reachable instant color scheme card using real Monica palettes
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
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Box(
                    modifier = Modifier
                        .size(34.dp)
                        .clip(RoundedCornerShape(11.dp))
                        .background(colors.primaryContainer),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Palette,
                        contentDescription = null,
                        tint = colors.onPrimaryContainer,
                        modifier = Modifier.size(18.dp),
                    )
                }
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
                onSchemeSelected = { scheme -> onSettingsChange(settings.copy(colorScheme = scheme)) },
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
                        R.string.qs_section_vault_sub_overview
                    } else {
                        R.string.qs_section_vault_sub_list
                    },
                ),
            )
            if (hierarchical) {
                append(" · ")
                append(stringResource(R.string.qs_section_vault_sub_hierarchy))
            }
        }
        ExpandableSetupSection(
            title = stringResource(R.string.qs_section_vault),
            icon = Icons.Rounded.Home,
            subtitle = vaultSummary,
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
                subtitle = stringResource(R.string.qs_vault_overview_desc),
                checked = settings.vaultOverviewEnabled,
                onCheckedChange = { onSettingsChange(settings.copy(vaultOverviewEnabled = it)) },
                modifier = Modifier.testTag("quick_setup_switch_vault_overview"),
            )
            InlineSwitchRow(
                icon = Icons.Rounded.Folder,
                title = stringResource(R.string.qs_vault_hierarchy),
                subtitle = stringResource(R.string.qs_vault_hierarchy_desc),
                checked = hierarchical,
                onCheckedChange = { enabled ->
                    onSettingsChange(
                        settings.copy(
                            vaultV2LayoutMode = if (enabled) {
                                VaultV2LayoutMode.HIERARCHICAL
                            } else {
                                VaultV2LayoutMode.CLASSIC
                            },
                        ),
                    )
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
            if (settings.passwordListQuickAccessEnabled) add(stringResource(R.string.qs_pw_list_sample_recent))
            if (settings.passwordListQuickFiltersEnabled) add(stringResource(R.string.qs_quick_filters))
            if (settings.passwordListCategoryQuickFiltersEnabled) add(stringResource(R.string.qs_pw_list_sample_cat_work))
        }
        ExpandableSetupSection(
            title = stringResource(R.string.qs_section_password_list),
            icon = Icons.Rounded.ViewList,
            subtitle = activeListParts.joinToString(" · ").ifEmpty { null },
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
                onCheckedChange = { onSettingsChange(settings.copy(passwordListQuickAccessEnabled = it)) },
                modifier = Modifier.testTag("quick_setup_switch_pw_quick_access"),
            )
            InlineSwitchRow(
                icon = Icons.Rounded.FilterList,
                title = stringResource(R.string.qs_quick_filters),
                checked = settings.passwordListQuickFiltersEnabled,
                onCheckedChange = { onSettingsChange(settings.copy(passwordListQuickFiltersEnabled = it)) },
                modifier = Modifier.testTag("quick_setup_switch_pw_quick_filters"),
            )
            InlineSwitchRow(
                icon = Icons.Rounded.DashboardCustomize,
                title = stringResource(R.string.qs_category_quick_filters),
                checked = settings.passwordListCategoryQuickFiltersEnabled,
                onCheckedChange = { onSettingsChange(settings.copy(passwordListCategoryQuickFiltersEnabled = it)) },
                modifier = Modifier.testTag("quick_setup_switch_pw_category_filters"),
            )
        }
    }

    // 3. Password card adjustments (if PASSWORDS or VAULT_V2 is in visible Dock)
    if (hasPasswordCard) {
        val openInitially = !firstConditionalExpanded
        firstConditionalExpanded = true
        ExpandableSetupSection(
            title = stringResource(R.string.qs_section_password_card),
            icon = Icons.Rounded.Password,
            subtitle = stringResource(R.string.qs_live_preview),
            initialExpanded = openInitially,
            headerTag = "quick_setup_section_PASSWORD_CARD",
        ) {
            LivePasswordCardPreview(
                selectedFields = settings.passwordCardDisplayFields,
                showAuthenticator = settings.passwordCardShowAuthenticator,
                hideOtherContentWhenAuthenticator = settings.passwordCardHideOtherContentWhenAuthenticator,
            )
            InlineSwitchRow(
                icon = Icons.Rounded.Person,
                title = stringResource(R.string.qs_show_username),
                checked = PasswordCardDisplayField.USERNAME in settings.passwordCardDisplayFields,
                onCheckedChange = { checked ->
                    onSettingsChange(
                        settings.copy(
                            passwordCardDisplayFields = togglePasswordCardFieldPreservingOthers(
                                fields = settings.passwordCardDisplayFields,
                                field = PasswordCardDisplayField.USERNAME,
                                enabled = checked,
                            ),
                        ),
                    )
                },
                modifier = Modifier.testTag("quick_setup_switch_pw_field_username"),
            )
            InlineSwitchRow(
                icon = Icons.Rounded.Language,
                title = stringResource(R.string.qs_show_website),
                checked = PasswordCardDisplayField.WEBSITE in settings.passwordCardDisplayFields,
                onCheckedChange = { checked ->
                    onSettingsChange(
                        settings.copy(
                            passwordCardDisplayFields = togglePasswordCardFieldPreservingOthers(
                                fields = settings.passwordCardDisplayFields,
                                field = PasswordCardDisplayField.WEBSITE,
                                enabled = checked,
                            ),
                        ),
                    )
                },
                modifier = Modifier.testTag("quick_setup_switch_pw_field_website"),
            )
            InlineSwitchRow(
                icon = Icons.Rounded.Security,
                title = stringResource(R.string.qs_show_bound_authenticator),
                checked = settings.passwordCardShowAuthenticator,
                onCheckedChange = { onSettingsChange(settings.copy(passwordCardShowAuthenticator = it)) },
                modifier = Modifier.testTag("quick_setup_switch_pw_show_auth"),
            )
            InlineSwitchRow(
                icon = Icons.Rounded.VisibilityOff,
                title = stringResource(R.string.qs_hide_other_when_authenticator),
                checked = settings.passwordCardHideOtherContentWhenAuthenticator,
                enabled = settings.passwordCardShowAuthenticator,
                onCheckedChange = {
                    onSettingsChange(settings.copy(passwordCardHideOtherContentWhenAuthenticator = it))
                },
                modifier = Modifier.testTag("quick_setup_switch_pw_hide_others"),
            )
        }
    }

    // 4. Authenticator card adjustments (only if AUTHENTICATOR is in visible Dock)
    if (hasAuthenticator) {
        val openInitially = !firstConditionalExpanded
        ExpandableSetupSection(
            title = stringResource(R.string.qs_section_authenticator_card),
            icon = Icons.Rounded.Security,
            subtitle = stringResource(R.string.qs_live_preview),
            initialExpanded = openInitially,
            headerTag = "quick_setup_section_AUTHENTICATOR_CARD",
        ) {
            LiveAuthenticatorCardPreview(
                selectedFields = settings.authenticatorCardDisplayFields,
                unifiedProgressMode = settings.validatorUnifiedProgressBar,
                smoothProgress = settings.validatorSmoothProgress,
            )
            InlineSwitchRow(
                icon = Icons.Rounded.Shield,
                title = stringResource(R.string.qs_show_issuer),
                checked = AuthenticatorCardDisplayField.ISSUER in settings.authenticatorCardDisplayFields,
                onCheckedChange = { checked ->
                    onSettingsChange(
                        settings.copy(
                            authenticatorCardDisplayFields = toggleAuthenticatorFieldPreservingOthers(
                                fields = settings.authenticatorCardDisplayFields,
                                field = AuthenticatorCardDisplayField.ISSUER,
                                enabled = checked,
                            ),
                        ),
                    )
                },
                modifier = Modifier.testTag("quick_setup_switch_auth_field_issuer"),
            )
            InlineSwitchRow(
                icon = Icons.Rounded.Person,
                title = stringResource(R.string.qs_show_account_name),
                checked = AuthenticatorCardDisplayField.ACCOUNT_NAME in settings.authenticatorCardDisplayFields,
                onCheckedChange = { checked ->
                    onSettingsChange(
                        settings.copy(
                            authenticatorCardDisplayFields = toggleAuthenticatorFieldPreservingOthers(
                                fields = settings.authenticatorCardDisplayFields,
                                field = AuthenticatorCardDisplayField.ACCOUNT_NAME,
                                enabled = checked,
                            ),
                        ),
                    )
                },
                modifier = Modifier.testTag("quick_setup_switch_auth_field_account"),
            )
            InlineSwitchRow(
                icon = Icons.Rounded.Widgets,
                title = stringResource(R.string.qs_unified_progress_bar),
                checked = settings.validatorUnifiedProgressBar == UnifiedProgressBarMode.ENABLED,
                onCheckedChange = { enabled ->
                    onSettingsChange(
                        settings.copy(
                            validatorUnifiedProgressBar = if (enabled) {
                                UnifiedProgressBarMode.ENABLED
                            } else {
                                UnifiedProgressBarMode.DISABLED
                            },
                        ),
                    )
                },
                modifier = Modifier.testTag("quick_setup_switch_auth_unified_bar"),
            )
            InlineSwitchRow(
                icon = Icons.Rounded.AutoAwesome,
                title = stringResource(R.string.qs_smooth_progress_animation),
                checked = settings.validatorSmoothProgress,
                onCheckedChange = { onSettingsChange(settings.copy(validatorSmoothProgress = it)) },
                modifier = Modifier.testTag("quick_setup_switch_auth_smooth"),
            )
        }
    }
}

@Composable
private fun SecurityStepContent(
    biometricEnabled: Boolean,
    masterPasswordSet: Boolean,
    securityQuestionsSet: Boolean,
    onOpenRoute: (QuickSetupPreviewRoute) -> Unit,
) {
    val colors = MaterialTheme.colorScheme

    Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
        SectionLabel(stringResource(R.string.qs_security_group_vault))
        Spacer(Modifier.size(2.dp))
        GroupedActionCard(
            icon = Icons.Rounded.Password,
            title = stringResource(R.string.qs_master_password),
            description = stringResource(
                if (masterPasswordSet) R.string.qs_master_password_set else R.string.qs_master_password_unset,
            ),
            badge = stringResource(if (masterPasswordSet) R.string.qs_status_set else R.string.qs_go_setup),
            badgeEmphasized = masterPasswordSet,
            groupIndex = 0,
            groupSize = 3,
            onClick = { onOpenRoute(QuickSetupPreviewRoute.MASTER_PASSWORD) },
            modifier = Modifier.testTag("quick_setup_route_MASTER_PASSWORD"),
        )

        // Biometric verification: displays true default state; tapping shows honest preview notice
        // instead of faking BiometricPrompt / Keystore enrollment.
        val bioInteraction = remember { MutableInteractionSource() }
        val bioPressed by bioInteraction.collectIsPressedAsState()
        val bioShape = rememberInteractiveGroupedShape(1, 3, bioPressed)
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .testTag("quick_setup_route_BIOMETRIC"),
            shape = bioShape,
            color = colors.surfaceContainerLow,
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(
                        interactionSource = bioInteraction,
                        indication = ripple(),
                        role = Role.Button,
                        onClick = { onOpenRoute(QuickSetupPreviewRoute.BIOMETRIC) },
                    )
                    .padding(horizontal = 14.dp, vertical = 13.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(colors.surfaceContainerHigh),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Fingerprint,
                        contentDescription = null,
                        tint = colors.primary,
                        modifier = Modifier.size(20.dp),
                    )
                }
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(3.dp),
                ) {
                    Text(
                        text = stringResource(R.string.qs_biometric),
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = colors.onSurface,
                    )
                    Text(
                        text = stringResource(R.string.qs_biometric_desc),
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.onSurfaceVariant,
                    )
                }
                Switch(
                    checked = biometricEnabled,
                    onCheckedChange = null,
                )
            }
        }

        GroupedActionCard(
            icon = Icons.Rounded.QuestionAnswer,
            title = stringResource(R.string.qs_security_questions),
            description = stringResource(
                if (securityQuestionsSet) R.string.qs_security_questions_set else R.string.qs_security_questions_unset,
            ),
            badge = stringResource(if (securityQuestionsSet) R.string.qs_status_set else R.string.qs_status_optional),
            badgeEmphasized = securityQuestionsSet,
            groupIndex = 2,
            groupSize = 3,
            onClick = { onOpenRoute(QuickSetupPreviewRoute.SECURITY_QUESTIONS) },
            modifier = Modifier.testTag("quick_setup_route_SECURITY_QUESTIONS"),
        )
    }

    Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
        SectionLabel(stringResource(R.string.qs_security_group_autofill))
        Spacer(Modifier.size(2.dp))
        GroupedActionCard(
            icon = Icons.Rounded.Security,
            title = stringResource(R.string.qs_autofill_enable),
            description = stringResource(R.string.qs_autofill_enable_desc),
            badge = stringResource(R.string.qs_open_autofill_settings),
            badgeEmphasized = true,
            onClick = { onOpenRoute(QuickSetupPreviewRoute.AUTOFILL) },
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

@Composable
private fun DataImportStepContent(
    onOpenRoute: (QuickSetupPreviewRoute) -> Unit,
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
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
        )
    }

    // Group 1: Connect & Sync (Bitwarden, KeePass, WebDAV)
    Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
        SectionLabel(stringResource(R.string.qs_import_group_sync))
        Spacer(Modifier.size(2.dp))
        GroupedActionCard(
            icon = Icons.Rounded.CloudSync,
            title = stringResource(R.string.qs_link_bitwarden),
            description = stringResource(R.string.qs_link_bitwarden_desc),
            badge = stringResource(R.string.qs_go_link),
            groupIndex = 0,
            groupSize = 3,
            onClick = { onOpenRoute(QuickSetupPreviewRoute.BITWARDEN) },
            modifier = Modifier.testTag("quick_setup_route_BITWARDEN"),
        )
        GroupedActionCard(
            icon = Icons.Rounded.Key,
            title = stringResource(R.string.qs_link_keepass),
            description = stringResource(R.string.qs_link_keepass_desc),
            badge = stringResource(R.string.qs_go_link),
            groupIndex = 1,
            groupSize = 3,
            onClick = { onOpenRoute(QuickSetupPreviewRoute.KEEPASS) },
            modifier = Modifier.testTag("quick_setup_route_KEEPASS"),
        )
        GroupedActionCard(
            icon = Icons.Rounded.Link,
            title = stringResource(R.string.qs_link_webdav),
            description = stringResource(R.string.qs_link_webdav_desc),
            badge = stringResource(R.string.qs_go_setup),
            groupIndex = 2,
            groupSize = 3,
            onClick = { onOpenRoute(QuickSetupPreviewRoute.WEBDAV) },
            modifier = Modifier.testTag("quick_setup_route_WEBDAV"),
        )
    }

    // Group 2: One-Time Import (From apps, Manual file)
    Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
        SectionLabel(stringResource(R.string.qs_import_group_migrate))
        Spacer(Modifier.size(2.dp))
        GroupedActionCard(
            icon = Icons.Rounded.SwapHoriz,
            title = stringResource(R.string.qs_import_from_apps),
            description = stringResource(R.string.qs_import_from_apps_desc),
            badge = stringResource(R.string.qs_go_import),
            groupIndex = 0,
            groupSize = 2,
            onClick = { onOpenRoute(QuickSetupPreviewRoute.IMPORT_APPS) },
            modifier = Modifier.testTag("quick_setup_route_IMPORT_APPS"),
        )
        GroupedActionCard(
            icon = Icons.Rounded.UploadFile,
            title = stringResource(R.string.qs_manual_import),
            description = stringResource(R.string.qs_manual_import_desc),
            badge = stringResource(R.string.qs_go_import),
            groupIndex = 1,
            groupSize = 2,
            onClick = { onOpenRoute(QuickSetupPreviewRoute.IMPORT_FILES) },
            modifier = Modifier.testTag("quick_setup_route_IMPORT_FILES"),
        )
    }
}

@Composable
private fun ReadyStepContent(
    settings: AppSettings,
    dark: Boolean,
    masterPasswordSet: Boolean,
    onJumpToStep: (QuickSetupStep) -> Unit,
    onOpenRoute: (QuickSetupPreviewRoute) -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val visibleTabs = settings.quickSetupVisibleTabs()
    val matchedPreset = QuickSetupPreset.entries.firstOrNull { it.matches(settings) }
    val activePalette = productionQuickSetupColors(scheme = settings.colorScheme, dark = dark)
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
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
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
                        text = "${languageDisplayName(settings.language)} · ${stringResource(R.string.qs_preset_tabs_count, visibleTabs.size)}",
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
                        text = stringResource(R.string.qs_ready_change_preset),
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
                    modifier = Modifier.size(20.dp),
                )
                Text(
                    text = stringResource(colorSchemeLabelRes(settings.colorScheme)),
                    style = MaterialTheme.typography.labelLarge,
                    color = colors.onSurface,
                )
            }
        }
    }

    // Quick jump-back edit cards
    Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
        SectionLabel(stringResource(R.string.qs_ready_edit_section))
        Spacer(Modifier.size(2.dp))
        GroupedActionCard(
            icon = Icons.Rounded.Widgets,
            title = stringResource(R.string.qs_step_dock_title),
            description = tabNamesSummary,
            badge = stringResource(R.string.qs_change),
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
            groupIndex = 2,
            groupSize = 4,
            onClick = { onJumpToStep(QuickSetupStep.SECURITY) },
            modifier = Modifier.testTag("quick_setup_ready_edit_SECURITY"),
        )
        GroupedActionCard(
            icon = Icons.Rounded.UploadFile,
            title = stringResource(R.string.qs_step_import_title),
            description = stringResource(R.string.qs_data_optional),
            badge = stringResource(R.string.qs_go_import),
            groupIndex = 3,
            groupSize = 4,
            onClick = { onJumpToStep(QuickSetupStep.DATA_IMPORT) },
            modifier = Modifier.testTag("quick_setup_ready_edit_DATA_IMPORT"),
        )
    }

    // Authentic re-entry path card
    Surface(
        shape = RoundedCornerShape(20.dp),
        color = colors.surfaceContainer,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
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
                    text = stringResource(R.string.qs_ready_reentry_title),
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold,
                    color = colors.onSurface,
                )
                Text(
                    text = stringResource(R.string.qs_ready_reentry_body),
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.onSurfaceVariant,
                )
            }
        }
    }

    // Optional expandable Monica Plus section matching production
    ExpandableSetupSection(
        title = stringResource(R.string.qs_plus_title),
        icon = Icons.Rounded.AutoAwesome,
        subtitle = stringResource(if (settings.isPlusActivated) R.string.qs_plus_activated else R.string.qs_status_optional),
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
                onClick = { onOpenRoute(QuickSetupPreviewRoute.MONICA_PLUS) },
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
