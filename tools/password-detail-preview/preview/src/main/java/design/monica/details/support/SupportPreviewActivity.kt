package design.monica.details.support

import android.content.Context
import android.content.Intent
import android.content.res.Configuration
import android.graphics.Color as AndroidColor
import android.os.Bundle
import android.os.LocaleList
import android.provider.Settings
import android.view.View
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import java.util.Locale

class SupportPreviewActivity : ComponentActivity() {

    override fun attachBaseContext(newBase: Context) {
        val defaultLocale = Locale.SIMPLIFIED_CHINESE
        val overrideConfig = Configuration(newBase.resources.configuration).apply {
            densityDpi = SupportLaunchConfig.DEFAULT_DENSITY_DPI
            setLocale(defaultLocale)
            setLocales(LocaleList(defaultLocale))
        }
        super.attachBaseContext(newBase.createConfigurationContext(overrideConfig))
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val config = parseLaunchConfig(intent)
        applyEdgeToEdgeBars(dark = config.dark)
        window.decorView.layoutDirection =
            if (config.rtl) View.LAYOUT_DIRECTION_RTL else View.LAYOUT_DIRECTION_LTR

        val localizedContext = createLocalizedPreviewContext(this, config)
        val systemAnimationDisabled = isSystemAnimationDisabled(this)
        val motionEnabled = !config.reduceMotion && !systemAnimationDisabled

        setContent {
            val effectiveDensity = remember(config.densityDpi, config.fontScale) {
                Density(
                    density = config.densityDpi / 160f,
                    fontScale = config.fontScale,
                )
            }
            val effectiveDirection =
                if (config.rtl) LayoutDirection.Rtl else LayoutDirection.Ltr

            CompositionLocalProvider(
                LocalConfiguration provides localizedContext.resources.configuration,
                LocalSupportResources provides localizedContext.resources,
                LocalDensity provides effectiveDensity,
                LocalLayoutDirection provides effectiveDirection,
            ) {
                BackHandler { finish() }
                SupportAuthorTheme(darkTheme = config.dark) {
                    SupportAuthorScreen(
                        motionEnabled = motionEnabled,
                        onBack = { finish() },
                    )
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

    private fun createLocalizedPreviewContext(
        base: Context,
        config: SupportLaunchConfig,
    ): Context {
        val locale = config.resolveLocale()
        val overrideConfig = Configuration(base.resources.configuration).apply {
            densityDpi = config.densityDpi
            fontScale = config.fontScale
            setLocale(locale)
            setLocales(LocaleList(locale))
            setLayoutDirection(locale)
        }
        return base.createConfigurationContext(overrideConfig)
    }

    private fun isSystemAnimationDisabled(context: Context): Boolean {
        val scale = runCatching {
            Settings.Global.getFloat(
                context.contentResolver,
                Settings.Global.ANIMATOR_DURATION_SCALE,
                1f,
            )
        }.getOrDefault(1f)
        return scale <= 0f
    }

    private fun parseLaunchConfig(intent: Intent?): SupportLaunchConfig {
        val dark = readBooleanExtra(intent, "dark", defaultValue = false)
        val fontScale = readFloatExtra(intent, "fontScale", defaultValue = 1f)
            .let { if (it.isFinite()) it.coerceIn(0.6f, 2.2f) else 1f }
        val rtl = readBooleanExtra(intent, "rtl", defaultValue = false)
        val reduceMotion = readBooleanExtra(intent, "reduceMotion", defaultValue = false)
        val language = intent?.getStringExtra("language")
            ?.trim()
            ?.takeIf { it.isNotEmpty() }
            ?: SupportLaunchConfig.DEFAULT_LANGUAGE
        val densityDpi = readIntExtra(
            intent = intent,
            key = "densityDpi",
            defaultValue = SupportLaunchConfig.DEFAULT_DENSITY_DPI,
        ).coerceIn(120, 960)

        return SupportLaunchConfig(
            dark = dark,
            fontScale = fontScale,
            rtl = rtl,
            reduceMotion = reduceMotion,
            language = language,
            densityDpi = densityDpi,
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
}
