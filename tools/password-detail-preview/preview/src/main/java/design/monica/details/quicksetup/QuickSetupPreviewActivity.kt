package design.monica.details.quicksetup

import android.content.res.Configuration
import android.graphics.Color
import android.os.Bundle
import android.os.LocaleList
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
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
import takagi.ru.monica.data.Language
import java.util.Locale

/** Runs the Quick Setup redesign with real Monica models and theme in the standalone preview app. */
class QuickSetupPreviewActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val dark = intent.getBooleanExtra("dark", false)
        val revisit = intent.getBooleanExtra("revisit", false)
        val rtl = intent.getBooleanExtra("rtl", false)
        val motionEnabled = !intent.getBooleanExtra("reduceMotion", false) &&
            Settings.Global.getFloat(contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) > 0f
        val fontScale = intent.getFloatExtra("fontScale", 1f).let {
            if (it.isFinite()) it.coerceIn(0.6f, 2.2f) else 1f
        }
        val densityDpi = intent.getIntExtra("densityDpi", 480).coerceIn(120, 960)
        val initialLangTag = if (intent.getStringExtra("language")?.equals("en", ignoreCase = true) == true) {
            "en"
        } else {
            "zh"
        }
        val bars = if (dark) {
            SystemBarStyle.dark(Color.TRANSPARENT)
        } else {
            SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT)
        }
        enableEdgeToEdge(statusBarStyle = bars, navigationBarStyle = bars)

        setContent {
            var activeLangTag by rememberSaveable { mutableStateOf(initialLangTag) }
            val activeLocale = remember(activeLangTag) {
                if (activeLangTag == "en") Locale.ENGLISH else Locale.SIMPLIFIED_CHINESE
            }
            val localized = remember(activeLocale, fontScale, densityDpi) {
                createConfigurationContext(
                    Configuration(resources.configuration).apply {
                        setLocales(LocaleList(activeLocale))
                        setLayoutDirection(activeLocale)
                        this.fontScale = fontScale
                        this.densityDpi = densityDpi
                    },
                )
            }

            CompositionLocalProvider(
                LocalContext provides localized,
                LocalResources provides localized.resources,
                LocalConfiguration provides localized.resources.configuration,
                LocalDensity provides Density(densityDpi / 160f, fontScale),
                LocalLayoutDirection provides if (rtl) LayoutDirection.Rtl else LayoutDirection.Ltr,
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .semantics { testTagsAsResourceId = true },
                ) {
                    QuickSetupDesign(
                        dark = dark,
                        revisit = revisit,
                        motionEnabled = motionEnabled,
                        onLanguageChanged = { chosen ->
                            activeLangTag = when (chosen) {
                                Language.SYSTEM -> initialLangTag
                                Language.ENGLISH -> "en"
                                Language.CHINESE -> "zh"
                                else -> activeLangTag
                            }
                        },
                        onDone = { skipped ->
                            setResult(if (skipped) RESULT_CANCELED else RESULT_OK)
                            finish()
                        },
                    )
                }
            }
        }
    }
}
