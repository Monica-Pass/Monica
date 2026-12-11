package design.monica.details.autofilldesign

import android.content.Intent
import android.content.res.Configuration
import android.graphics.Color as AndroidColor
import android.os.Bundle
import android.os.LocaleList
import android.provider.Settings
import android.view.View
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.testTagsAsResourceId
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection

/**
 * Runnable Android preview for Monica's redesigned Material 3 Expressive native autofill dropdown.
 *
 * Supported intent extras (accepts typed or string values via adb am start):
 * - `dark` (Boolean, default `false`): Light vs Night mode for both fixture and RemoteViews rows.
 * - `widthDp` (Int, default `268`, range `176..380`): Simulated OEM dropdown popup width in dp.
 * - `fontScale` (Float, default `1.0`, range `0.8..2.0`): Text scale for fixture and RemoteViews.
 * - `language` (String, default `"zh"`): `"zh"` (Simplified Chinese) or `"en"` (English).
 * - `scenario` (String, default `"qq_pair"`):
 *   `"qq_pair"` | `"new_password"` | `"single"` | `"single_only"` | `"action_only"` | `"locked"` | `"dense_long"` | `"gallery"`.
 * - `rtl` (Boolean, default `false`): Force RTL layout direction.
 * - `reduceMotion` (Boolean, default `false`): Disable preview transitions.
 * - `compactChrome` (Boolean, default `false`): Hide bottom control deck for clean framing.
 */
class AutofillDropdownPreviewActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val initialConfig = parseLaunchConfig(intent)
        val systemAnimationDisabled = isSystemAnimationDisabled()
        applyEdgeToEdgeBars(dark = initialConfig.dark)
        window.decorView.layoutDirection =
            if (initialConfig.rtl) View.LAYOUT_DIRECTION_RTL else View.LAYOUT_DIRECTION_LTR

        setContent {
            var config by remember { mutableStateOf(initialConfig) }
            var oemStyle by remember { mutableStateOf(OemPopupSurfaceStyle.STANDARD) }
            val motionEnabled = !config.reduceMotion && !systemAnimationDisabled

            LaunchedEffect(config.dark) {
                applyEdgeToEdgeBars(dark = config.dark)
            }

            val locale = remember(config.language) { config.resolveLocale() }
            val baseDensity = resources.displayMetrics.density

            val localizedComposeContext = remember(config.dark, config.fontScale, locale) {
                createConfigurationContext(
                    Configuration(resources.configuration).apply {
                        uiMode = (uiMode and Configuration.UI_MODE_NIGHT_MASK.inv()) or
                            if (config.dark) {
                                Configuration.UI_MODE_NIGHT_YES
                            } else {
                                Configuration.UI_MODE_NIGHT_NO
                            }
                        this.fontScale = config.fontScale
                        setLocale(locale)
                        setLocales(LocaleList(locale))
                        setLayoutDirection(locale)
                    },
                )
            }

            val remoteViewsInflationContext = remember(config.dark, config.fontScale, locale) {
                AutofillDropdownRemoteViews.createInflationContext(
                    base = this@AutofillDropdownPreviewActivity,
                    dark = config.dark,
                    fontScale = config.fontScale,
                    locale = locale,
                )
            }

            val effectiveDensity = remember(baseDensity, config.fontScale) {
                Density(density = baseDensity, fontScale = config.fontScale)
            }
            val effectiveLayoutDirection =
                if (config.rtl) LayoutDirection.Rtl else LayoutDirection.Ltr

            CompositionLocalProvider(
                LocalContext provides localizedComposeContext,
                LocalResources provides localizedComposeContext.resources,
                LocalConfiguration provides localizedComposeContext.resources.configuration,
                LocalDensity provides effectiveDensity,
                LocalLayoutDirection provides effectiveLayoutDirection,
            ) {
                AutofillDropdownStudioTheme(darkTheme = config.dark) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .semantics { testTagsAsResourceId = true },
                    ) {
                        AutofillDropdownPreviewScreen(
                            state = config,
                            rowContext = remoteViewsInflationContext,
                            oemStyle = oemStyle,
                            motionEnabled = motionEnabled,
                            onToggleDark = { config = config.copy(dark = !config.dark) },
                            onSelectScenario = { config = config.copy(scenario = it) },
                            onSelectWidthDp = {
                                config = config.copy(
                                    widthDp = it.coerceIn(
                                        AutofillPreviewLaunchConfig.MIN_WIDTH_DP,
                                        AutofillPreviewLaunchConfig.MAX_WIDTH_DP,
                                    ),
                                )
                            },
                            onSelectFontScale = {
                                config = config.copy(fontScale = it.coerceIn(0.8f, 2.0f))
                            },
                            onSelectLanguage = { config = config.copy(language = it) },
                            onSelectOemStyle = { oemStyle = it },
                        )
                    }
                }
            }
        }
    }

    private fun applyEdgeToEdgeBars(dark: Boolean) {
        val barStyle = if (dark) {
            SystemBarStyle.dark(AndroidColor.TRANSPARENT)
        } else {
            SystemBarStyle.light(AndroidColor.TRANSPARENT, AndroidColor.TRANSPARENT)
        }
        enableEdgeToEdge(
            statusBarStyle = barStyle,
            navigationBarStyle = barStyle,
        )
    }

    private fun isSystemAnimationDisabled(): Boolean {
        val scale = runCatching {
            Settings.Global.getFloat(
                contentResolver,
                Settings.Global.ANIMATOR_DURATION_SCALE,
                1f,
            )
        }.getOrDefault(1f)
        return scale <= 0f
    }

    private fun parseLaunchConfig(intent: Intent?): AutofillPreviewLaunchConfig {
        val dark = readBooleanExtra(intent, "dark", defaultValue = false)
        val widthDp = readIntExtra(
            intent = intent,
            key = "widthDp",
            defaultValue = AutofillPreviewLaunchConfig.DEFAULT_WIDTH_DP,
        ).coerceIn(
            AutofillPreviewLaunchConfig.MIN_WIDTH_DP,
            AutofillPreviewLaunchConfig.MAX_WIDTH_DP,
        )
        val fontScale = readFloatExtra(intent, "fontScale", defaultValue = 1.0f)
            .let { if (it.isFinite()) it.coerceIn(0.8f, 2.0f) else 1.0f }
        val language = intent?.getStringExtra("language")
            ?.trim()
            ?.takeIf { it.isNotEmpty() }
            ?: AutofillPreviewLaunchConfig.DEFAULT_LANGUAGE
        val scenario = AutofillPreviewScenario.fromWireKey(intent?.getStringExtra("scenario"))
        val rtl = readBooleanExtra(intent, "rtl", defaultValue = false)
        val reduceMotion = readBooleanExtra(intent, "reduceMotion", defaultValue = false)
        val compactChrome = readBooleanExtra(intent, "compactChrome", defaultValue = false)

        return AutofillPreviewLaunchConfig(
            dark = dark,
            widthDp = widthDp,
            fontScale = fontScale,
            language = language,
            scenario = scenario,
            rtl = rtl,
            reduceMotion = reduceMotion,
            compactChrome = compactChrome,
        )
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
    private fun readIntExtra(intent: Intent?, key: String, defaultValue: Int): Int {
        if (intent == null || !intent.hasExtra(key)) return defaultValue
        val extras = intent.extras ?: return defaultValue
        return when (val raw = extras.get(key)) {
            is Int -> raw
            is Number -> raw.toInt()
            is String -> raw.trim().toIntOrNull() ?: defaultValue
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
