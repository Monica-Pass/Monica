package design.monica.details

import android.content.Context
import android.content.Intent
import android.content.res.Configuration
import android.graphics.Color as AndroidColor
import android.os.Bundle
import android.view.View
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import design.monica.details.chooser.ReviewChooserScreen
import design.monica.details.codesheet.CodeFormat
import design.monica.details.codesheet.CodeSheetPreviewHost
import design.monica.details.codesheet.CodeSheetPreviewOptions
import design.monica.details.codesheet.CodeSheetScenario
import design.monica.details.designs.AtelierCapsuleScreen
import design.monica.details.designs.AtelierRefinedScreen
import design.monica.details.designs.FolioSheetScreen
import design.monica.details.designs.ObsidianVaultScreen
import design.monica.details.designs.PrismDeckScreen
import design.monica.details.expansion.DatabaseExpansionKind
import design.monica.details.expansion.DatabaseExpansionOptions
import design.monica.details.expansion.DatabaseExpansionPreviewScreen
import design.monica.details.model.AtelierPreviewOptions
import design.monica.details.model.AtelierRefinement
import design.monica.details.model.DesignVariant
import design.monica.details.model.DetailFixtures
import design.monica.details.model.ScenarioId
import design.monica.details.model.withSecretLengthOverride
import design.monica.details.motion.CreateMotionOptions
import design.monica.details.motion.CreateMotionStart
import design.monica.details.motion.CreateMotionVariant
import design.monica.details.motion.KeePassCreateMotionFlowScreen
import design.monica.details.moveconfirm.MoveConfirmLanguage
import design.monica.details.moveconfirm.MoveConfirmOperation
import design.monica.details.moveconfirm.MoveConfirmPreviewHost
import design.monica.details.moveconfirm.MoveConfirmPreviewOptions
import design.monica.details.moveconfirm.MoveConfirmScenario
import design.monica.details.settings.SettingsDesignPreviewScreen
import design.monica.details.settings.SettingsPreviewCallbacks
import design.monica.details.settings.SettingsPreviewOptions
import design.monica.details.theme.DesignPreviewTheme
import design.monica.details.vaultmotion.VaultFormKind
import design.monica.details.vaultmotion.VaultFormMotionOptions
import design.monica.details.vaultmotion.VaultFormMotionScreen
import design.monica.details.original.OriginalDetailMotionScreen
import design.monica.details.theme.OriginalDetailPreviewTheme

private const val CAPTURE_DENSITY_DPI = 480

private data class LaunchConfig(
    val directOriginalDetail: Boolean,
    val directFieldMenu: Boolean,
    val fieldMenuHaptics: Boolean,
    val directVaultFormOptions: VaultFormMotionOptions?,
    val directCodeSheetOptions: CodeSheetPreviewOptions?,
    val directMoveConfirmOptions: MoveConfirmPreviewOptions?,
    val directSettingsOptions: SettingsPreviewOptions?,
    val directDatabaseExpansionKind: DatabaseExpansionKind?,
    val animationScale: Float,
    val slowMotion: Boolean,
    val hasExplicitAnimationScale: Boolean,
    val directMotionVariant: CreateMotionVariant?,
    val motionStart: CreateMotionStart,
    val directVariant: DesignVariant?,
    val directRefinement: AtelierRefinement?,
    val scenario: ScenarioId,
    val dark: Boolean,
    val fontScale: Float,
    val rtl: Boolean,
    val secretLength: Int,
    val countdownStart: Int,
    val reduceMotion: Boolean,
    val revealSecret: Boolean,
)

class PreviewActivity : ComponentActivity() {

    override fun attachBaseContext(newBase: Context) {
        val overrideConfig = Configuration(newBase.resources.configuration).apply {
            densityDpi = CAPTURE_DENSITY_DPI
        }
        super.attachBaseContext(newBase.createConfigurationContext(overrideConfig))
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val launch = parseLaunchConfig(intent)
        val isHeroDarkTop = !launch.directOriginalDetail &&
            launch.directCodeSheetOptions == null &&
            launch.directMoveConfirmOptions == null &&
            launch.directSettingsOptions == null &&
            launch.directDatabaseExpansionKind == null &&
            launch.directMotionVariant == null &&
            launch.directVariant == DesignVariant.FOLIO_SHEET
        applySystemBars(dark = launch.dark, isHeroDarkTop = isHeroDarkTop)
        window.decorView.layoutDirection = if (launch.rtl) View.LAYOUT_DIRECTION_RTL else View.LAYOUT_DIRECTION_LTR

        setContent {
            PreviewRoot(
                initialConfig = launch,
                onUpdateSystemBars = { isDark, forceDarkTopIcons ->
                    applySystemBars(dark = isDark, isHeroDarkTop = forceDarkTopIcons)
                },
                onUpdateRtl = { isRtl ->
                    window.decorView.layoutDirection =
                        if (isRtl) View.LAYOUT_DIRECTION_RTL else View.LAYOUT_DIRECTION_LTR
                },
                onFinishDirect = { finish() },
            )
        }
    }

    private fun applySystemBars(dark: Boolean, isHeroDarkTop: Boolean) {
        val statusStyle = if (dark || isHeroDarkTop) {
            SystemBarStyle.dark(AndroidColor.TRANSPARENT)
        } else {
            SystemBarStyle.light(AndroidColor.TRANSPARENT, AndroidColor.TRANSPARENT)
        }
        val navStyle = if (dark) {
            SystemBarStyle.dark(AndroidColor.TRANSPARENT)
        } else {
            SystemBarStyle.light(AndroidColor.TRANSPARENT, AndroidColor.TRANSPARENT)
        }
        enableEdgeToEdge(statusBarStyle = statusStyle, navigationBarStyle = navStyle)
    }

    private fun parseLaunchConfig(intent: Intent?): LaunchConfig {
        val mode = intent?.getStringExtra("mode")?.trim()
        val directFieldMenu = mode.equals("field-menu", ignoreCase = true)
        val reduceMotion = readBooleanExtra(intent, "reduceMotion", defaultValue = false)
        val directVaultFormOptions = if (mode.equals("vault-form-motion", ignoreCase = true)) {
            VaultFormMotionOptions(
                formKind = VaultFormKind.fromKey(intent?.getStringExtra("formKind")),
                reduceMotion = reduceMotion,
                hapticsEnabled = readBooleanExtra(intent, "haptics", true),
                initialExpanded = readBooleanExtra(intent, "expanded", false),
                focusSection = readBooleanExtra(intent, "focusSection", false),
                animationScale = readFloatExtra(intent, "animationScale", 1f).let {
                    if (it.isFinite()) it.coerceIn(0.5f, 5f) else 1f
                },
            )
        } else null

        val isCodeSheetMode = mode.equals("code-sheet", ignoreCase = true) ||
            mode.equals("code_sheet", ignoreCase = true)
        val directCodeSheetOptions = if (isCodeSheetMode) {
            val initialFormat = CodeFormat.fromKey(intent?.getStringExtra("code"))
            val codeScenario = CodeSheetScenario.fromKey(intent?.getStringExtra("codeScenario"))
            val autoOpen = readBooleanExtra(intent, "autoOpen", defaultValue = true)
            CodeSheetPreviewOptions(
                initialFormat = initialFormat,
                scenario = codeScenario,
                autoOpen = autoOpen,
                reduceMotion = reduceMotion,
            )
        } else {
            null
        }

        val transferOperation = when (mode?.lowercase()) {
            "move-confirm", "move_confirm" -> MoveConfirmOperation.MOVE
            "copy-confirm", "copy_confirm" -> MoveConfirmOperation.COPY
            else -> null
        }
        val directMoveConfirmOptions = if (transferOperation != null) {
            val moveScenario = MoveConfirmScenario.fromKey(intent?.getStringExtra("moveScenario"))
            val expanded = if (intent?.hasExtra("expanded") == true) {
                readBooleanExtra(intent, "expanded", defaultValue = false)
            } else {
                null
            }
            val preserveCompat = readBooleanExtra(intent, "preserveCompat", defaultValue = true)
            val autoOpen = readBooleanExtra(intent, "autoOpen", defaultValue = true)
            val language = MoveConfirmLanguage.fromKey(intent?.getStringExtra("lang"))
            MoveConfirmPreviewOptions(
                operation = transferOperation,
                scenario = moveScenario,
                initialExpanded = expanded,
                initialPreserveCompatible = preserveCompat,
                autoOpen = autoOpen,
                language = language,
                reduceMotion = reduceMotion,
            )
        } else {
            null
        }

        val isSettingsDesignMode = directCodeSheetOptions == null &&
            directMoveConfirmOptions == null && (
                mode.equals("settings-design", ignoreCase = true) ||
                    mode.equals("settings_design", ignoreCase = true)
                )
        val directSettingsOptions = if (isSettingsDesignMode) {
            val plusActivated = readBooleanExtra(intent, "plusActivated", defaultValue = false)
            val query = intent?.getStringExtra("query").orEmpty()
            val searchOpen = if (intent?.hasExtra("searchOpen") == true) {
                readBooleanExtra(intent, "searchOpen", defaultValue = false)
            } else {
                query.isNotBlank()
            }
            val showKeyboard = readBooleanExtra(intent, "showKeyboard", defaultValue = false)
            SettingsPreviewOptions(
                plusActivated = plusActivated,
                initialSearchOpen = searchOpen,
                initialQuery = query,
                showKeyboard = showKeyboard,
                reduceMotion = reduceMotion,
            )
        } else {
            null
        }

        val isDatabaseExpansionMode = directCodeSheetOptions == null &&
            directMoveConfirmOptions == null &&
            directSettingsOptions == null && (
                mode.equals("database-expansion", ignoreCase = true) ||
                    mode.equals("database_expansion", ignoreCase = true)
                )
        val directDatabaseExpansionKind = if (isDatabaseExpansionMode) {
            DatabaseExpansionKind.fromKey(intent?.getStringExtra("databaseKind"))
        } else {
            null
        }
        val hasExplicitAnimationScale = intent?.hasExtra("animationScale") == true
        val animationScale = readFloatExtra(
            intent,
            "animationScale",
            defaultValue = DatabaseExpansionOptions.DEFAULT_ANIMATION_SCALE,
        )
        val slowMotion = readBooleanExtra(intent, "slowMotion", defaultValue = false)

        val parsedMotionVariant: CreateMotionVariant? = readIntExtraOrNull(intent, "motionVariant")
            ?.let(CreateMotionVariant::fromIndex)
        val isCreateMotionMode = mode.equals("create-motion", ignoreCase = true) ||
            mode.equals("create_motion", ignoreCase = true)
        val effectiveDirectMotionVariant = when {
            directCodeSheetOptions != null -> null
            directMoveConfirmOptions != null -> null
            directSettingsOptions != null -> null
            directDatabaseExpansionKind != null -> null
            isCreateMotionMode -> parsedMotionVariant ?: CreateMotionVariant.selected
            parsedMotionVariant != null -> parsedMotionVariant
            else -> null
        }
        val motionStart = CreateMotionStart.fromKey(intent?.getStringExtra("motionStart"))

        val parsedVariant: DesignVariant? = readIntExtraOrNull(intent, "variant")
            ?.let(DesignVariant::fromIndex)
        val parsedRefinement: AtelierRefinement? = readIntExtraOrNull(intent, "refinement")
            ?.let(AtelierRefinement::fromIndex)
        val effectiveDirectVariant = if (
            directCodeSheetOptions != null ||
            directMoveConfirmOptions != null ||
            directSettingsOptions != null ||
            directDatabaseExpansionKind != null ||
            effectiveDirectMotionVariant != null
        ) {
            null
        } else {
            parsedVariant ?: if (parsedRefinement != null) DesignVariant.ATELIER_CAPSULE else null
        }

        val scenario = ScenarioId.fromKey(intent?.getStringExtra("scenario"))
        val dark = readBooleanExtra(intent, "dark", defaultValue = false)
        val fontScale = readFloatExtra(intent, "fontScale", defaultValue = 1f).coerceIn(0.6f, 2.2f)
        val rtl = readBooleanExtra(
            intent, "rtl",
            defaultValue = isSettingsDesignMode && resources.configuration.layoutDirection == View.LAYOUT_DIRECTION_RTL,
        )
        val secretLength = (readIntExtraOrNull(intent, "secretLength") ?: 0).coerceIn(0, 512)
        val countdownStart = (readIntExtraOrNull(intent, "countdownStart")
            ?: AtelierPreviewOptions.DEFAULT_COUNTDOWN_START).coerceIn(1, 30)
        val revealSecret = readBooleanExtra(intent, "revealSecret", defaultValue = false)

        return LaunchConfig(
            directOriginalDetail = directFieldMenu || mode.equals("original-detail-motion", ignoreCase = true),
            directFieldMenu = directFieldMenu,
            fieldMenuHaptics = readBooleanExtra(intent, "haptics", defaultValue = true),
            directVaultFormOptions = directVaultFormOptions,
            directCodeSheetOptions = directCodeSheetOptions,
            directMoveConfirmOptions = directMoveConfirmOptions,
            directSettingsOptions = directSettingsOptions,
            directDatabaseExpansionKind = directDatabaseExpansionKind,
            animationScale = animationScale,
            slowMotion = slowMotion,
            hasExplicitAnimationScale = hasExplicitAnimationScale,
            directMotionVariant = effectiveDirectMotionVariant,
            motionStart = motionStart,
            directVariant = effectiveDirectVariant,
            directRefinement = if (effectiveDirectVariant == DesignVariant.ATELIER_CAPSULE) parsedRefinement else null,
            scenario = scenario,
            dark = dark,
            fontScale = fontScale,
            rtl = rtl,
            secretLength = secretLength,
            countdownStart = countdownStart,
            reduceMotion = reduceMotion,
            revealSecret = revealSecret,
        )
    }

    @Suppress("DEPRECATION")
    private fun readIntExtraOrNull(intent: Intent?, key: String): Int? {
        if (intent == null || !intent.hasExtra(key)) return null
        val extras = intent.extras ?: return null
        return when (val raw = extras.get(key)) {
            is Int -> raw
            is Number -> raw.toInt()
            is String -> raw.trim().toIntOrNull()
            else -> null
        }
    }

    @Suppress("DEPRECATION")
    private fun readBooleanExtra(intent: Intent?, key: String, defaultValue: Boolean): Boolean {
        if (intent == null || !intent.hasExtra(key)) return defaultValue
        val extras = intent.extras ?: return defaultValue
        return when (val raw = extras.get(key)) {
            is Boolean -> raw
            is String -> raw.equals("true", ignoreCase = true) || raw == "1"
            is Number -> raw.toInt() != 0
            else -> defaultValue
        }
    }

    @Suppress("DEPRECATION")
    private fun readFloatExtra(intent: Intent?, key: String, defaultValue: Float): Float {
        if (intent == null || !intent.hasExtra(key)) return defaultValue
        val extras = intent.extras ?: return defaultValue
        return when (val raw = extras.get(key)) {
            is Float -> raw
            is Double -> raw.toFloat()
            is Int -> raw.toFloat()
            is String -> raw.trim().toFloatOrNull() ?: defaultValue
            else -> defaultValue
        }
    }
}

@Composable
private fun PreviewRoot(
    initialConfig: LaunchConfig,
    onUpdateSystemBars: (dark: Boolean, forceDarkTopIcons: Boolean) -> Unit,
    onUpdateRtl: (rtl: Boolean) -> Unit,
    onFinishDirect: () -> Unit,
) {
    var activeOriginalDetail by remember { mutableStateOf(initialConfig.directOriginalDetail) }
    var fieldMenuPreview by remember { mutableStateOf(initialConfig.directFieldMenu) }
    var activeVaultFormOptions by remember { mutableStateOf(initialConfig.directVaultFormOptions) }
    var activeCodeSheetOptions by remember { mutableStateOf(initialConfig.directCodeSheetOptions) }
    var activeMoveConfirmOptions by remember { mutableStateOf(initialConfig.directMoveConfirmOptions) }
    var activeSettingsOptions by remember { mutableStateOf(initialConfig.directSettingsOptions) }
    var activeDatabaseExpansionKind by remember { mutableStateOf(initialConfig.directDatabaseExpansionKind) }
    var activeMotionVariant by remember { mutableStateOf(initialConfig.directMotionVariant) }
    var activeVariant by remember { mutableStateOf(initialConfig.directVariant) }
    var activeRefinement by remember { mutableStateOf(initialConfig.directRefinement) }
    var activeScenario by remember { mutableStateOf(initialConfig.scenario) }
    var darkTheme by remember { mutableStateOf(initialConfig.dark) }
    var fontScale by remember { mutableFloatStateOf(initialConfig.fontScale) }
    var rtl by remember { mutableStateOf(initialConfig.rtl) }
    var reduceMotion by remember { mutableStateOf(initialConfig.reduceMotion) }
    var secretLength by remember { mutableIntStateOf(initialConfig.secretLength) }

    val baseDensity = LocalDensity.current
    val effectiveDensity = remember(baseDensity.density, fontScale) {
        Density(density = CAPTURE_DENSITY_DPI / 160f, fontScale = fontScale)
    }
    val effectiveDirection = if (rtl) LayoutDirection.Rtl else LayoutDirection.Ltr

    SideEffect {
        onUpdateSystemBars(
            darkTheme,
            !activeOriginalDetail &&
                activeCodeSheetOptions == null &&
                activeMoveConfirmOptions == null &&
                activeSettingsOptions == null &&
                activeDatabaseExpansionKind == null &&
                activeMotionVariant == null &&
                activeVariant == DesignVariant.FOLIO_SHEET,
        )
        onUpdateRtl(rtl)
    }

    CompositionLocalProvider(
        LocalDensity provides effectiveDensity,
        LocalLayoutDirection provides effectiveDirection,
    ) {
        val currentCodeSheetOptions = activeCodeSheetOptions
        val currentMoveConfirmOptions = activeMoveConfirmOptions
        val currentSettingsOptions = activeSettingsOptions
        val currentExpansionKind = activeDatabaseExpansionKind
        val currentMotionVariant = activeMotionVariant
        val currentVariant = activeVariant
        val currentVaultFormOptions = activeVaultFormOptions
        if (activeOriginalDetail) {
            val goBack: () -> Unit = {
                if (initialConfig.directOriginalDetail) onFinishDirect() else activeOriginalDetail = false
            }
            BackHandler { goBack() }
            OriginalDetailPreviewTheme(darkTheme) {
                OriginalDetailMotionScreen(
                    secretLength = if (secretLength > 0) secretLength else if (fieldMenuPreview) 32 else 96,
                    multiAccount = activeScenario == ScenarioId.MULTI,
                    reduceMotion = reduceMotion,
                    onBack = goBack,
                    fieldMenuPreview = fieldMenuPreview,
                    fieldMenuHaptics = initialConfig.fieldMenuHaptics,
                )
            }
        } else if (currentVaultFormOptions != null) {
            val goBack: () -> Unit = {
                if (initialConfig.directVaultFormOptions == null) activeVaultFormOptions = null
                else onFinishDirect()
            }
            BackHandler { goBack() }
            DesignPreviewTheme(variant = DesignVariant.ATELIER_CAPSULE, darkTheme = darkTheme) {
                VaultFormMotionScreen(
                    options = currentVaultFormOptions.copy(reduceMotion = reduceMotion),
                    onBack = goBack,
                )
            }
        } else if (currentCodeSheetOptions != null) {
            BackHandler(enabled = initialConfig.directCodeSheetOptions == null) {
                activeCodeSheetOptions = null
            }
            DesignPreviewTheme(variant = DesignVariant.ATELIER_CAPSULE, darkTheme = darkTheme) {
                CodeSheetPreviewHost(
                    options = currentCodeSheetOptions.copy(reduceMotion = reduceMotion),
                    onBack = {
                        if (initialConfig.directCodeSheetOptions == null) {
                            activeCodeSheetOptions = null
                        } else {
                            onFinishDirect()
                        }
                    },
                )
            }
        } else if (currentMoveConfirmOptions != null) {
            BackHandler(enabled = initialConfig.directMoveConfirmOptions == null) {
                activeMoveConfirmOptions = null
            }
            DesignPreviewTheme(variant = DesignVariant.ATELIER_CAPSULE, darkTheme = darkTheme) {
                MoveConfirmPreviewHost(
                    options = currentMoveConfirmOptions.copy(reduceMotion = reduceMotion),
                    onBack = {
                        if (initialConfig.directMoveConfirmOptions == null) {
                            activeMoveConfirmOptions = null
                        } else {
                            onFinishDirect()
                        }
                    },
                )
            }
        } else if (currentSettingsOptions != null) {
            BackHandler(enabled = initialConfig.directSettingsOptions == null) {
                activeSettingsOptions = null
            }
            DesignPreviewTheme(variant = DesignVariant.ATELIER_CAPSULE, darkTheme = darkTheme) {
                SettingsDesignPreviewScreen(
                    options = currentSettingsOptions.copy(reduceMotion = reduceMotion),
                    callbacks = SettingsPreviewCallbacks(),
                )
            }
        } else if (currentExpansionKind != null) {
            BackHandler(enabled = initialConfig.directDatabaseExpansionKind == null) {
                activeDatabaseExpansionKind = null
            }
            DesignPreviewTheme(variant = DesignVariant.ATELIER_CAPSULE, darkTheme = darkTheme) {
                DatabaseExpansionPreviewScreen(
                    options = DatabaseExpansionOptions(
                        kind = currentExpansionKind,
                        reduceMotion = reduceMotion,
                        animationScale = initialConfig.animationScale,
                        slowMotion = initialConfig.slowMotion,
                        hasExplicitAnimationScale = initialConfig.hasExplicitAnimationScale,
                    ),
                    onBack = {
                        if (initialConfig.directDatabaseExpansionKind == null) {
                            activeDatabaseExpansionKind = null
                        } else {
                            onFinishDirect()
                        }
                    },
                )
            }
        } else if (currentMotionVariant != null) {
            BackHandler(enabled = initialConfig.directMotionVariant == null) {
                activeMotionVariant = null
            }
            DesignPreviewTheme(variant = DesignVariant.ATELIER_CAPSULE, darkTheme = darkTheme) {
                KeePassCreateMotionFlowScreen(
                    options = CreateMotionOptions(
                        variant = currentMotionVariant,
                        start = initialConfig.motionStart,
                        reduceMotion = reduceMotion,
                    ),
                    onExitFlow = {
                        if (initialConfig.directMotionVariant == null) {
                            activeMotionVariant = null
                        } else {
                            onFinishDirect()
                        }
                    },
                )
            }
        } else if (currentVariant != null) {
            BackHandler(enabled = initialConfig.directVariant == null) {
                activeVariant = null
                activeRefinement = null
            }
            val fixture = remember(activeScenario, secretLength) {
                DetailFixtures.forScenario(activeScenario).withSecretLengthOverride(secretLength)
            }
            DesignPreviewTheme(variant = currentVariant, darkTheme = darkTheme) {
                val handleBack: () -> Unit = {
                    if (initialConfig.directVariant == null) {
                        activeVariant = null
                        activeRefinement = null
                    } else {
                        onFinishDirect()
                    }
                }
                when (currentVariant) {
                    DesignVariant.ATELIER_CAPSULE -> {
                        val refinement = activeRefinement
                        if (refinement != null) {
                            AtelierRefinedScreen(
                                fixture = fixture,
                                refinement = refinement,
                                options = AtelierPreviewOptions(
                                    refinement = refinement,
                                    secretLength = secretLength,
                                    countdownStart = initialConfig.countdownStart,
                                    reduceMotion = reduceMotion,
                                    revealSecret = initialConfig.revealSecret,
                                ),
                                onBack = handleBack,
                            )
                        } else {
                            AtelierCapsuleScreen(fixture = fixture, onBack = handleBack)
                        }
                    }
                    DesignVariant.PRISM_DECK -> PrismDeckScreen(fixture = fixture, onBack = handleBack)
                    DesignVariant.FOLIO_SHEET -> FolioSheetScreen(fixture = fixture, onBack = handleBack)
                    DesignVariant.OBSIDIAN_VAULT -> ObsidianVaultScreen(fixture = fixture, onBack = handleBack)
                }
            }
        } else {
            DesignPreviewTheme(variant = DesignVariant.ATELIER_CAPSULE, darkTheme = darkTheme) {
                ReviewChooserScreen(
                    onOpenOriginalDetail = {
                        fieldMenuPreview = false
                        activeOriginalDetail = true
                    },
                    onOpenFieldMenu = {
                        fieldMenuPreview = true
                        activeOriginalDetail = true
                    },
                    onOpenVaultForm = { kind ->
                        activeVaultFormOptions = VaultFormMotionOptions(formKind = kind, reduceMotion = reduceMotion)
                    },
                    selectedScenario = activeScenario,
                    onSelectScenario = { activeScenario = it },
                    darkTheme = darkTheme,
                    onToggleDark = { darkTheme = it },
                    fontScale = fontScale,
                    onSelectFontScale = { fontScale = it },
                    rtl = rtl,
                    onToggleRtl = { rtl = it },
                    reduceMotion = reduceMotion,
                    onToggleReduceMotion = { reduceMotion = it },
                    secretLength = secretLength,
                    onSelectSecretLength = { secretLength = it },
                    onOpenCodeSheet = {
                        activeMoveConfirmOptions = null
                        activeSettingsOptions = null
                        activeDatabaseExpansionKind = null
                        activeMotionVariant = null
                        activeVariant = null
                        activeRefinement = null
                        activeCodeSheetOptions = CodeSheetPreviewOptions(
                            reduceMotion = reduceMotion,
                        )
                    },
                    onOpenTransferConfirm = { operation ->
                        activeCodeSheetOptions = null
                        activeSettingsOptions = null
                        activeDatabaseExpansionKind = null
                        activeMotionVariant = null
                        activeVariant = null
                        activeRefinement = null
                        activeMoveConfirmOptions = MoveConfirmPreviewOptions(
                            operation = operation,
                            reduceMotion = reduceMotion,
                        )
                    },
                    onOpenSettingsDesign = { plusActivated ->
                        activeCodeSheetOptions = null
                        activeMoveConfirmOptions = null
                        activeDatabaseExpansionKind = null
                        activeMotionVariant = null
                        activeVariant = null
                        activeRefinement = null
                        activeSettingsOptions = SettingsPreviewOptions(
                            plusActivated = plusActivated,
                            reduceMotion = reduceMotion,
                        )
                    },
                    onOpenDatabaseExpansion = { kind ->
                        activeCodeSheetOptions = null
                        activeMoveConfirmOptions = null
                        activeSettingsOptions = null
                        activeMotionVariant = null
                        activeVariant = null
                        activeRefinement = null
                        activeDatabaseExpansionKind = kind
                    },
                    onOpenCreateMotion = { motionVariant ->
                        activeCodeSheetOptions = null
                        activeMoveConfirmOptions = null
                        activeSettingsOptions = null
                        activeDatabaseExpansionKind = null
                        activeVariant = null
                        activeRefinement = null
                        activeMotionVariant = motionVariant
                    },
                    onOpenVariant = { variant ->
                        activeCodeSheetOptions = null
                        activeMoveConfirmOptions = null
                        activeSettingsOptions = null
                        activeDatabaseExpansionKind = null
                        activeMotionVariant = null
                        activeRefinement = null
                        activeVariant = variant
                    },
                    onOpenAtelierRefinement = { refinement ->
                        activeCodeSheetOptions = null
                        activeMoveConfirmOptions = null
                        activeSettingsOptions = null
                        activeDatabaseExpansionKind = null
                        activeMotionVariant = null
                        activeRefinement = refinement
                        activeVariant = DesignVariant.ATELIER_CAPSULE
                    },
                )
            }
        }
    }
}
