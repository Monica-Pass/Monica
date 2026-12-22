package design.monica.details.sheetlab

import android.content.res.Configuration
import android.os.Bundle
import android.provider.Settings
import android.view.View
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.*
import takagi.ru.monica.ui.components.LocalExpansionAnimationsEnabled
import androidx.compose.material3.*
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.testTagsAsResourceId
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import design.monica.details.approvaldesign.ApprovalDesignTheme
import java.util.Locale

class SheetLabActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (intent.getBooleanExtra("portraitPreview", false)) {
            requestedOrientation = android.content.pm.ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
        }
        val configuration = Configuration(resources.configuration).apply {
            intent.getStringExtra("lang")?.let { setLocale(Locale.forLanguageTag(it)) }
        }
        val localized = createConfigurationContext(configuration).resources
        val dark = intent.getBooleanExtra(
            "dark",
            configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK == Configuration.UI_MODE_NIGHT_YES,
        )
        val reduced = intent.getBooleanExtra("reduceMotion", false)
        val motion = !reduced && Settings.Global.getFloat(
            contentResolver,
            Settings.Global.ANIMATOR_DURATION_SCALE,
            1f,
        ) > 0f
        val fontScale = intent.getFloatExtra("fontScale", configuration.fontScale)
            .takeIf { it.isFinite() }?.coerceIn(0.8f, 2.2f) ?: configuration.fontScale
        val rtl = configuration.layoutDirection == View.LAYOUT_DIRECTION_RTL
        enableEdgeToEdge(statusBarStyle = SystemBarStyle.auto(0, 0) { dark })
        window.decorView.layoutDirection = configuration.layoutDirection
        setContent {
            val density = LocalDensity.current
            CompositionLocalProvider(
                LocalResources provides localized,
                LocalConfiguration provides configuration,
                LocalLayoutDirection provides if (rtl) LayoutDirection.Rtl else LayoutDirection.Ltr,
                LocalDensity provides Density(density.density, fontScale),
            ) {
                ApprovalDesignTheme(darkTheme = dark, motionEnabled = motion) {
                    CompositionLocalProvider(LocalExpansionAnimationsEnabled provides motion) {
                        Surface(Modifier.fillMaxSize().semantics { testTagsAsResourceId = true }) {
                            SheetLab(intent.getStringExtra("view")) { finish() }
                        }
                    }
                }
            }
        }
    }
}
