package design.monica.details.quicksetup

import android.app.Activity
import android.content.res.Configuration
import android.os.LocaleList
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
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Dashboard
import androidx.compose.material.icons.rounded.Fingerprint
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.Widgets
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat
import design.monica.details.R
import java.util.Locale

@Composable
internal fun QuickSetupDesign(
    darkTheme: Boolean,
    revisit: Boolean,
    motionEnabled: Boolean,
    onExit: (skipped: Boolean) -> Unit,
) {
    var setup by rememberSaveable(stateSaver = QuickSetupStateSaver) {
        mutableStateOf(QuickSetupPreviewState.initial(revisit))
    }
    var step by rememberSaveable { mutableStateOf(QuickSetupStep.WELCOME) }
    var pending by rememberSaveable { mutableStateOf<QuickSetupPreset?>(null) }
    var editingFromReview by rememberSaveable { mutableStateOf(false) }
    var route by remember { mutableStateOf<QuickSetupRouteId?>(null) }
    val steps = QuickSetupStep.entries
    val holder = rememberSaveableStateHolder()
    val direction = if (LocalLayoutDirection.current == LayoutDirection.Rtl) -1 else 1
    val dark = when (setup.themeMode) {
        QuickSetupThemeMode.SYSTEM -> darkTheme
        QuickSetupThemeMode.LIGHT -> false
        QuickSetupThemeMode.DARK -> true
    }
    val view = LocalView.current
    val activity = view.context as? Activity
    SideEffect {
        activity?.window?.let { window ->
            WindowCompat.getInsetsController(window, view).apply {
                isAppearanceLightStatusBars = !dark
                isAppearanceLightNavigationBars = !dark
            }
        }
    }
    fun returnToReview() {
        pending = null
        editingFromReview = false
        step = QuickSetupStep.REVIEW
    }
    fun previous() {
        when {
            route != null -> route = null
            editingFromReview -> returnToReview()
            step != steps.first() -> {
                if (step == QuickSetupStep.PRESETS) pending = null
                step = steps[step.ordinal - 1]
            }
            else -> onExit(true)
        }
    }
    BackHandler { previous() }

    LocalizedSetup(setup.language) {
        QuickSetupTheme(dark, setup.palette, setup.scale) {
            val primary = when {
                editingFromReview && step == QuickSetupStep.PRESETS && pending != null ->
                    R.string.qs_design_apply_preset_review
                editingFromReview -> R.string.qs_design_back_to_review
                step == QuickSetupStep.WELCOME ->
                    if (revisit) R.string.qs_design_start_revisit else R.string.qs_design_start
                step == QuickSetupStep.PRESETS ->
                    if (pending != null) R.string.qs_design_apply_preset_continue else R.string.qs_design_keep_continue
                step == QuickSetupStep.REVIEW ->
                    if (revisit) R.string.qs_design_done_revisit else R.string.qs_design_enter_monica
                else -> R.string.qs_design_next
            }
            Scaffold(
                modifier = Modifier.fillMaxSize().testTag("qs_preview_root"),
                topBar = {
                    QuickSetupTopHeader(step, step.ordinal, steps.size, !editingFromReview, motionEnabled) {
                        onExit(true)
                    }
                },
                bottomBar = {
                    QuickSetupFooterBar(
                        primaryLabel = stringResource(primary),
                        showBack = editingFromReview || step != steps.first(),
                        isFinalStep = step == steps.last(),
                        onBack = ::previous,
                        onPrimary = {
                            if (step == steps.last()) {
                                onExit(false)
                            } else {
                                if (step == QuickSetupStep.PRESETS) {
                                    pending?.let { setup = setup.applyPreset(it) }
                                    pending = null
                                }
                                if (editingFromReview) returnToReview() else step = steps[step.ordinal + 1]
                            }
                        }
                    )
                }
            ) { insets ->
                AnimatedContent(
                    targetState = step,
                    modifier = Modifier.fillMaxSize().padding(insets),
                    transitionSpec = {
                        if (!motionEnabled) EnterTransition.None togetherWith ExitTransition.None
                        else {
                            val sign = if (targetState.ordinal > initialState.ordinal) direction else -direction
                            (slideInHorizontally(tween(240)) { sign * it / 10 } + fadeIn(tween(180))) togetherWith
                                (slideOutHorizontally(tween(165)) { -sign * it / 10 } + fadeOut(tween(120)))
                        }
                    },
                    label = "quick-setup-step",
                ) { current ->
                    holder.SaveableStateProvider(current.name) {
                        Column(
                            Modifier.fillMaxSize().testTag("qs_step_" + current.name)
                                .verticalScroll(rememberScrollState())
                                .padding(horizontal = 18.dp, vertical = 16.dp),
                            verticalArrangement = Arrangement.spacedBy(14.dp),
                        ) {
                            if (current != QuickSetupStep.WELCOME) {
                                StepTitleBlock(
                                    if (current == QuickSetupStep.REVIEW && revisit)
                                        stringResource(R.string.qs_design_step_review_revisit_title)
                                    else stringResource(current.titleRes),
                                    stringResource(current.subtitleRes),
                                )
                            }
                            when (current) {
                                QuickSetupStep.WELCOME -> WelcomeContent(setup.language, revisit,
                                    { setup = setup.copy(language = it) }, ::returnToReview)
                                QuickSetupStep.PRESETS -> PresetContent(setup, pending) {
                                    pending = it.takeUnless { value -> value == pending }
                                }
                                QuickSetupStep.BOTTOM_NAV -> DockContent(setup,
                                    { setup = setup.toggleTab(it) }, { tab, delta -> setup = setup.moveTab(tab, delta) })
                                QuickSetupStep.INTERFACE -> InterfaceContent(setup, motionEnabled) { setup = it }
                                QuickSetupStep.PROTECTION -> ProtectionContent(setup, { route = it }) {
                                    setup = setup.copy(biometricEnabled = it)
                                }
                                QuickSetupStep.MIGRATION -> MigrationContent(setup, { route = it })
                                QuickSetupStep.REVIEW -> ReviewContent(setup, {
                                    editingFromReview = true
                                    step = it
                                }) {
                                    route = QuickSetupRouteId.MONICA_PLUS
                                }
                            }
                        }
                    }
                }
            }
            route?.let { selected ->
                val ready = selected in setup.simulatedProtectionRoutes || selected in setup.plannedMigrationRoutes
                HonestRoutePlaceholderSheet(
                    route = selected,
                    isMarkedInPreview = ready,
                    onTogglePreviewMark = when (selected.kind) {
                        QuickSetupRouteKind.PROTECTION -> {{ setup = setup.toggleSimulatedProtection(selected) }}
                        QuickSetupRouteKind.MIGRATION -> {{ setup = setup.togglePlannedMigration(selected) }}
                        QuickSetupRouteKind.INFO -> null
                    },
                    onDismiss = { route = null }
                )
            }
        }
    }
}

@Composable
private fun LocalizedSetup(language: QuickSetupLanguage, content: @Composable () -> Unit) {
    val locale = when (language) {
        QuickSetupLanguage.ENGLISH -> Locale.ENGLISH
        QuickSetupLanguage.CHINESE_SIMPLIFIED -> Locale.SIMPLIFIED_CHINESE
        else -> null
    }
    val base = LocalContext.current
    val configuration = LocalConfiguration.current
    val context = remember(base, configuration, locale) {
        if (locale == null) base else {
            base.createConfigurationContext(Configuration(configuration).apply { setLocales(LocaleList(locale)) })
        }
    }
    CompositionLocalProvider(LocalContext provides context, LocalResources provides context.resources) {
        content()
    }
}

@Composable
private fun WelcomeContent(
    selected: QuickSetupLanguage,
    revisit: Boolean,
    onLanguage: (QuickSetupLanguage) -> Unit,
    onReview: () -> Unit,
) {
    Surface(
        color = MaterialTheme.colorScheme.primaryContainer,
        contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
        shape = MaterialTheme.shapes.extraLarge,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(
                stringResource(if (revisit) R.string.qs_design_welcome_badge_revisit else R.string.qs_design_welcome_badge_first),
                style = MaterialTheme.typography.labelLarge,
            )
            Text(
                stringResource(if (revisit) R.string.qs_design_step_welcome_revisit_title else R.string.qs_design_step_welcome_title),
                style = MaterialTheme.typography.headlineLarge,
            )
            Text(
                stringResource(if (revisit) R.string.qs_design_step_welcome_revisit_subtitle else R.string.qs_design_step_welcome_subtitle),
                style = MaterialTheme.typography.bodyLarge,
            )
        }
    }
    SectionHeading(stringResource(R.string.qs_design_lang_section_title))
    ChoiceChips(QuickSetupLanguage.entries.filter { it.isLivePreviewSupported }, selected, ::languageName, "qs_lang_", onLanguage)
    var showMore by rememberSaveable { mutableStateOf(false) }
    TextButton(onClick = { showMore = !showMore }, modifier = Modifier.testTag("qs_more_languages")) {
        Text(stringResource(R.string.qs_design_lang_more))
    }
    if (showMore) {
        ChoiceChips(QuickSetupLanguage.entries.filterNot { it.isLivePreviewSupported }, selected, ::languageName, "qs_lang_", onLanguage)
        if (!selected.isLivePreviewSupported) {
            Text(stringResource(R.string.qs_design_lang_sample_note, selected.nativeLabel),
                style = MaterialTheme.typography.bodyMedium)
        }
    }
    if (revisit) {
        TextButton(onClick = onReview, modifier = Modifier.testTag("qs_jump_review")) {
            Text(stringResource(R.string.qs_design_welcome_jump_review))
        }
    }
}

@Composable
private fun languageName(language: QuickSetupLanguage): String =
    if (language == QuickSetupLanguage.SYSTEM) stringResource(R.string.qs_design_lang_system) else language.nativeLabel

@Composable
private fun PresetContent(
    state: QuickSetupPreviewState,
    pending: QuickSetupPreset?,
    onChoose: (QuickSetupPreset) -> Unit,
) {
    val active = state.matchedPreset
    LiveBottomNavStage(
        visibleTabs = pending?.visibleTabs ?: state.visibleTabsInOrder,
        headerLabel = stringResource(R.string.qs_design_dock_preview_title),
        headerBadge = stringResource(if (pending == null) R.string.qs_design_preset_active_label else R.string.qs_design_preset_selected_badge)
    )
    Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
        QuickSetupPreset.entries.forEachIndexed { index, preset ->
            Surface(
                onClick = { onChoose(preset) },
                color = if (pending == preset) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainerLow,
                shape = groupedItemShape(index, QuickSetupPreset.entries.size),
                modifier = Modifier.fillMaxWidth().testTag("qs_preset_" + preset.name)
                    .semantics { selected = pending == preset },
            ) {
                Row(Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Icon(if (pending == preset) Icons.Rounded.Check else Icons.Rounded.Dashboard, contentDescription = null)
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                        Text(stringResource(preset.titleRes), style = MaterialTheme.typography.titleMedium)
                        Text(stringResource(preset.descRes), style = MaterialTheme.typography.bodyMedium)
                        if (active == preset) Text(stringResource(R.string.qs_design_preset_applied_badge),
                            style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
                    }
                }
            }
        }
    }
}

@Composable
private fun DockContent(
    state: QuickSetupPreviewState,
    onToggle: (QuickSetupTab) -> Unit,
    onMove: (QuickSetupTab, Int) -> Unit,
) {
    LiveBottomNavStage(
        visibleTabs = state.visibleTabsInOrder,
        headerLabel = stringResource(R.string.qs_design_dock_preview_title),
        hintText = stringResource(R.string.qs_design_dock_preview_hint),
    )
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        state.tabOrder.forEachIndexed { index, tab ->
            val name = stringResource(tab.labelRes)
            val checked = tab in state.visibleTabs
            val only = checked && state.visibleTabs.size == 1
            Row(verticalAlignment = Alignment.CenterVertically) {
                ExpressiveSwitchRow(tab.icon, name, checked, { onToggle(tab) },
                    modifier = Modifier.weight(1f).testTag("qs_dock_toggle_" + tab.name),
                    subtitle = if (only) stringResource(R.string.qs_design_dock_min_guard) else null,
                    enabled = !only)
                Row {
                    IconButton(onClick = { onMove(tab,-1) }, enabled = index > 0,
                        modifier = Modifier.testTag("qs_dock_up_" + tab.name)) {
                        Icon(Icons.Rounded.ArrowUpward, stringResource(R.string.qs_design_dock_move_up,name))
                    }
                    IconButton(onClick = { onMove(tab,1) }, enabled = index < state.tabOrder.lastIndex,
                        modifier = Modifier.testTag("qs_dock_down_" + tab.name)) {
                        Icon(Icons.Rounded.ArrowDownward, stringResource(R.string.qs_design_dock_move_down,name))
                    }
                }
            }
        }
    }
    Text(stringResource(R.string.qs_design_dock_settings_locked), style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant)
}

@Composable
private fun <T : Enum<T>> ChoiceChips(
    items: List<T>,
    selected: T?,
    label: @Composable (T) -> String,
    prefix: String,
    onSelect: (T) -> Unit,
) {
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
        items.forEach { item ->
            FilterChip(selected = selected == item, onClick = { onSelect(item) },
                label = { Text(label(item)) }, modifier = Modifier.testTag(prefix + item.name))
        }
    }
}

@Composable
private fun InterfaceContent(
    s: QuickSetupPreviewState, motionEnabled: Boolean, onChange: (QuickSetupPreviewState) -> Unit,
) {
    var group by rememberSaveable { mutableStateOf("theme") }
    @Composable
    fun Panel(
        key: String, title: Int, icon: androidx.compose.ui.graphics.vector.ImageVector,
        content: @Composable androidx.compose.foundation.layout.ColumnScope.() -> Unit,
    ) = ExpressiveExpandableCard(
        title = stringResource(title), icon = icon,
        expanded = group == key, onToggle = { group = if (group == key) "" else key },
        motionEnabled = motionEnabled, headerTag = "qs_interface_" + key, content = content,
    )
    Panel("theme", R.string.qs_design_ui_theme_section, Icons.Rounded.Palette) {
        Text(stringResource(R.string.qs_design_ui_theme_mode), style = MaterialTheme.typography.labelLarge)
        ChoiceChips(QuickSetupThemeMode.entries, s.themeMode, { stringResource(it.labelRes) }, "qs_theme_") {
            onChange(s.copy(themeMode = it))
        }
        Text(stringResource(R.string.qs_design_ui_palette), style = MaterialTheme.typography.labelLarge)
        ChoiceChips(QuickSetupPalette.entries, s.palette, { stringResource(it.labelRes) }, "qs_palette_") {
            onChange(s.copy(palette = it))
        }
        Text(stringResource(R.string.qs_design_ui_scale), style = MaterialTheme.typography.labelLarge)
        ChoiceChips(QuickSetupScale.entries, s.scale, { stringResource(it.labelRes) }, "qs_scale_") {
            onChange(s.copy(scale = it))
        }
    }
    Panel("list", R.string.qs_design_ui_vault_list_section, Icons.Rounded.Dashboard) {
        SwitchSetting(R.string.qs_design_ui_vault_overview,s.vaultOverviewEnabled) { onChange(s.copy(vaultOverviewEnabled = it)) }
        SwitchSetting(R.string.qs_design_ui_vault_hierarchy,s.vaultHierarchical) { onChange(s.copy(vaultHierarchical = it)) }
        SwitchSetting(R.string.qs_design_ui_pw_quick_filters,s.passwordQuickFilters) { onChange(s.copy(passwordQuickFilters = it)) }
        SwitchSetting(R.string.qs_design_ui_pw_category_filters,s.passwordCategoryFilters) { onChange(s.copy(passwordCategoryFilters = it)) }
        SwitchSetting(R.string.qs_design_ui_pw_quick_access,s.passwordQuickAccess) { onChange(s.copy(passwordQuickAccess = it)) }
    }
    Panel("password", R.string.qs_design_ui_pw_card_section, Icons.Rounded.Lock) {
        SampleCard(stringResource(R.string.qs_design_sample_pw_title)) {
            if (!s.passwordCardShowTotp || !s.passwordCardHideOthersWhenTotp) {
                PasswordCardField.entries.filter { it in s.passwordCardFields }.forEach {
                    Text(stringResource(when(it) {
                        PasswordCardField.USERNAME -> R.string.qs_design_sample_pw_user
                        PasswordCardField.WEBSITE -> R.string.qs_design_sample_pw_url
                        PasswordCardField.NOTES -> R.string.qs_design_sample_pw_note
                        PasswordCardField.CATEGORY -> R.string.qs_design_sample_pw_category
                    }), style = MaterialTheme.typography.bodyMedium)
                }
            }
            if (s.passwordCardShowTotp) Text("284 510", style = MaterialTheme.typography.titleLarge)
        }
        MultiChips(PasswordCardField.entries,s.passwordCardFields,{stringResource(it.labelRes)}) {
            onChange(s.togglePasswordField(it))
        }
        SwitchSetting(R.string.qs_design_ui_pw_show_totp,s.passwordCardShowTotp) { onChange(s.copy(passwordCardShowTotp = it)) }
        SwitchSetting(R.string.qs_design_ui_pw_hide_others_totp,s.passwordCardHideOthersWhenTotp,
            enabled = s.passwordCardShowTotp) { onChange(s.copy(passwordCardHideOthersWhenTotp = it)) }
    }
    Panel("authenticator", R.string.qs_design_ui_auth_card_section, Icons.Rounded.Security) {
        SampleCard(if (AuthenticatorCardField.ISSUER in s.authenticatorCardFields)
            stringResource(R.string.qs_design_sample_auth_issuer) else null) {
            if (AuthenticatorCardField.ACCOUNT in s.authenticatorCardFields) Text(stringResource(R.string.qs_design_sample_auth_account))
            Text("413 256", style = MaterialTheme.typography.titleLarge)
            if (AuthenticatorCardField.NEXT_CODE in s.authenticatorCardFields) Text(stringResource(R.string.qs_design_sample_auth_next))
            if (!s.authenticatorUnifiedBar) Text(stringResource(R.string.qs_design_sample_auth_remaining), style = MaterialTheme.typography.labelMedium)
        }
        MultiChips(AuthenticatorCardField.entries,s.authenticatorCardFields,{stringResource(it.labelRes)}) {
            onChange(s.toggleAuthField(it))
        }
        SwitchSetting(R.string.qs_design_ui_auth_unified_bar,s.authenticatorUnifiedBar) { onChange(s.copy(authenticatorUnifiedBar = it)) }
        SwitchSetting(R.string.qs_design_ui_auth_smooth,s.authenticatorSmoothProgress) { onChange(s.copy(authenticatorSmoothProgress = it)) }
    }
}

@Composable
private fun SampleCard(title: String?, content: @Composable () -> Unit) {
    Surface(color = MaterialTheme.colorScheme.secondaryContainer,
        shape = MaterialTheme.shapes.large, modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Text(stringResource(R.string.qs_design_ui_sample_preview_badge), style = MaterialTheme.typography.labelMedium)
            if (title != null) Text(title, style = MaterialTheme.typography.titleMedium)
            content()
        }
    }
}

@Composable
private fun <T> MultiChips(items: List<T>, selected: Set<T>, label: @Composable (T) -> String, onToggle: (T) -> Unit) {
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        items.forEach { item ->
            FilterChip(selected = item in selected, onClick = { onToggle(item) }, label = { Text(label(item)) })
        }
    }
}

@Composable
private fun SwitchSetting(res: Int, checked: Boolean, enabled: Boolean = true, onChange: (Boolean) -> Unit) {
    ExpressiveSwitchRow(Icons.Rounded.Widgets, stringResource(res),checked,onChange,enabled=enabled)
}

@Composable
private fun ProtectionContent(state: QuickSetupPreviewState, onRoute: (QuickSetupRouteId) -> Unit, onBiometric: (Boolean) -> Unit) {
    RouteGroup(
        QuickSetupRouteId.entries.filter { it.kind == QuickSetupRouteKind.PROTECTION },
        state.simulatedProtectionRoutes,
        R.string.qs_design_protect_master_set,
        onRoute,
    )
    ExpressiveSwitchRow(Icons.Rounded.Fingerprint, stringResource(R.string.qs_design_protect_biometric_title),
        state.biometricEnabled, onBiometric, modifier = Modifier.testTag("qs_protect_biometric"))
}

@Composable
private fun MigrationContent(state: QuickSetupPreviewState, onRoute: (QuickSetupRouteId) -> Unit) {
    val migration = QuickSetupRouteId.entries.filter { it.kind == QuickSetupRouteKind.MIGRATION }
    SectionHeading(stringResource(R.string.qs_design_migrate_group_sync))
    RouteGroup(migration.take(3),state.plannedMigrationRoutes,R.string.qs_design_status_planned,onRoute)
    SectionHeading(stringResource(R.string.qs_design_migrate_group_import))
    RouteGroup(migration.drop(3),state.plannedMigrationRoutes,R.string.qs_design_status_planned,onRoute)
}

@Composable
private fun RouteGroup(routes: List<QuickSetupRouteId>, marked: Set<QuickSetupRouteId>, label: Int, onRoute: (QuickSetupRouteId) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
        routes.forEachIndexed { index, route ->
            val summary = when (route) {
                QuickSetupRouteId.MASTER_PASSWORD -> R.string.qs_design_protect_master_desc
                QuickSetupRouteId.SECURITY_QUESTIONS -> R.string.qs_design_protect_questions_desc
                QuickSetupRouteId.ANDROID_AUTOFILL -> R.string.qs_design_protect_autofill_desc
                QuickSetupRouteId.BITWARDEN -> R.string.qs_design_migrate_bitwarden_desc
                QuickSetupRouteId.KEEPASS -> R.string.qs_design_migrate_keepass_desc
                QuickSetupRouteId.WEBDAV -> R.string.qs_design_migrate_webdav_desc
                QuickSetupRouteId.IMPORT_APPS -> R.string.qs_design_migrate_apps_desc
                QuickSetupRouteId.IMPORT_FILES -> R.string.qs_design_migrate_files_desc
                QuickSetupRouteId.MONICA_PLUS -> R.string.qs_design_review_plus_sub
            }
            GroupedRouteCard(route.icon,stringResource(route.titleRes),stringResource(summary),
                shape = groupedItemShape(index,routes.size), onClick = { onRoute(route) },
                modifier = Modifier.testTag("qs_route_" + route.name),
                statusBadge = if (route in marked) stringResource(label) else null, statusHighlighted = route in marked)
        }
    }
}

@Composable
private fun ReviewContent(state: QuickSetupPreviewState, goTo: (QuickSetupStep) -> Unit, onPlus: () -> Unit) {
    LiveBottomNavStage(state.visibleTabsInOrder,headerLabel=stringResource(R.string.qs_design_review_layout_section))
    val preset = stringResource(state.matchedPreset?.titleRes ?: R.string.qs_design_preset_custom_name)
    val plannedNames = state.plannedMigrationRoutes.map { stringResource(it.titleRes) }.joinToString(" · ")
    val rows = listOf(
        Triple(QuickSetupStep.PRESETS, R.string.qs_design_step_presets_title, preset),
        Triple(QuickSetupStep.BOTTOM_NAV, R.string.qs_design_step_dock_title,
            stringResource(R.string.qs_design_review_dock_count, state.visibleTabs.size)),
        Triple(QuickSetupStep.WELCOME, R.string.qs_design_lang_section_title, languageName(state.language)),
        Triple(QuickSetupStep.INTERFACE, R.string.qs_design_step_interface_title,
            listOf(stringResource(state.themeMode.labelRes), stringResource(state.scale.labelRes)).joinToString(" · ")),
        Triple(QuickSetupStep.PROTECTION,R.string.qs_design_review_protect_title,
            if (state.protectionReadyCount>0) stringResource(R.string.qs_design_protect_status_pill,state.protectionReadyCount)
            else stringResource(R.string.qs_design_review_protect_none)),
        Triple(QuickSetupStep.MIGRATION,R.string.qs_design_review_migrate_title,
            if (plannedNames.isEmpty()) stringResource(R.string.qs_design_review_migrate_fresh)
            else stringResource(R.string.qs_design_review_migrate_planned,plannedNames)),
    )
    SectionHeading(stringResource(R.string.qs_design_review_summary_section))
    Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
        rows.forEachIndexed { index, (step,title,summary) ->
            GroupedRouteCard(step.icon,stringResource(title),summary,groupedItemShape(index,rows.size),
                onClick = { goTo(step) }, modifier = Modifier.testTag("qs_review_" + step.name))
        }
    }
    val plus = QuickSetupRouteId.MONICA_PLUS
    GroupedRouteCard(plus.icon,stringResource(plus.titleRes),stringResource(R.string.qs_design_review_plus_sub),
        MaterialTheme.shapes.large,onPlus,modifier=Modifier.testTag("qs_route_MONICA_PLUS"))
}
