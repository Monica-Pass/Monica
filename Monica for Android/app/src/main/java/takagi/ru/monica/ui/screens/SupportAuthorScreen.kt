package takagi.ru.monica.ui.screens

import android.animation.ValueAnimator
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalContext
import takagi.ru.monica.R
import takagi.ru.monica.ui.components.LocalExpansionAnimationsEnabled
import takagi.ru.monica.ui.components.rememberDonationQrSaver
import takagi.ru.monica.ui.screens.support.SupportAuthorTheme
import takagi.ru.monica.ui.screens.support.SupportContent
import takagi.ru.monica.utils.ScreenshotProtection

@Composable
fun SupportAuthorScreen(
    onNavigateBack: () -> Unit,
    onRequestPermission: ((String, (Boolean) -> Unit) -> Unit)? = null,
    footer: @Composable () -> Unit = {},
) {
    val context = LocalContext.current
    val strings = rememberScreenStrings()
    val saveQr = rememberDonationQrSaver(onRequestPermission)
    ScreenshotProtection(enabled = false)
    SupportAuthorTheme(darkTheme = MaterialTheme.colorScheme.surface.luminance() < 0.5f) {
        SupportContent(
            onBack = onNavigateBack,
            onSaveQr = saveQr,
            footer = footer,
            motionEnabled = LocalExpansionAnimationsEnabled.current && ValueAnimator.areAnimatorsEnabled(),
            onOpenPlatform = { platform ->
                try {
                    context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(platform.url)))
                } catch (_: Exception) {
                    Toast.makeText(context, strings.get(R.string.error_opening_link), Toast.LENGTH_SHORT).show()
                }
            },
        )
    }
}
