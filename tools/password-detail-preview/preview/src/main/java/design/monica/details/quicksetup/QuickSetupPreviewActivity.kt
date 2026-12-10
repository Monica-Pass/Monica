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
import java.util.Locale

/** Runs the Quick Setup design with sample state in the independent preview app. */
class QuickSetupPreviewActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val dark = intent.getBooleanExtra("dark", false)
        val revisit = intent.getBooleanExtra("revisit", false)
        val rtl = intent.getBooleanExtra("rtl", false)
        val motionEnabled = !intent.getBooleanExtra("reduceMotion", false) &&
            Settings.Global.getFloat(contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) > 0f
        val fontScale = intent.getFloatExtra("fontScale", 1f).let {
            if (it.isFinite()) it.coerceIn(.6f, 2.2f) else 1f
        }
        val densityDpi = intent.getIntExtra("densityDpi", 480).coerceIn(120, 960)
        val locale = if (intent.getStringExtra("language") == "en") {
            Locale.ENGLISH
        } else {
            Locale.SIMPLIFIED_CHINESE
        }
        val localized = createConfigurationContext(Configuration(resources.configuration).apply {
            setLocales(LocaleList(locale))
            setLayoutDirection(locale)
            this.fontScale = fontScale
            this.densityDpi = densityDpi
        })
        val bars = if (dark) SystemBarStyle.dark(Color.TRANSPARENT) else {
            SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT)
        }
        enableEdgeToEdge(statusBarStyle = bars, navigationBarStyle = bars)
        setContent {
            CompositionLocalProvider(
                LocalContext provides localized,
                LocalResources provides localized.resources,
                LocalConfiguration provides localized.resources.configuration,
                LocalDensity provides Density(densityDpi / 160f, fontScale),
                LocalLayoutDirection provides if (rtl) LayoutDirection.Rtl else LayoutDirection.Ltr,
            ) {
                Box(Modifier.fillMaxSize().semantics { testTagsAsResourceId = true }) {
                    QuickSetupDesign(dark, revisit, motionEnabled) { skipped ->
                        setResult(if (skipped) RESULT_CANCELED else RESULT_OK)
                        finish()
                    }
                }
            }
        }
    }
}
