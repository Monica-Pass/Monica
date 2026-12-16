package design.monica.details.identitydesign

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import design.monica.details.R
import design.monica.details.deletedesign.Sample
import design.monica.details.deletedesign.SampleDeleteDialog
import design.monica.details.deletedesign.VerificationAction
import design.monica.details.deletedesign.VerificationDialog
import kotlinx.coroutines.delay

private enum class Example(
    val id: String,
    val title: Int,
    val emblem: ImageVector,
    val biometric: Boolean = false,
    val confirm: Int = R.string.identity_verify,
) {
    Login("login", R.string.identity_login, Icons.Rounded.VerifiedUser, true, R.string.identity_approve),
    Unlock("unlock", R.string.identity_unlock_vault, Icons.Rounded.Lock, true, R.string.identity_unlock),
    Export("export", R.string.identity_export, Icons.Rounded.FileUpload, true),
    Rebind("rebind", R.string.identity_rebind, Icons.Rounded.Fingerprint),
    Error("error", R.string.delete_design_error, Icons.Rounded.ErrorOutline),
    Delete("delete", R.string.delete_design_password, Icons.Rounded.DeleteOutline),
}

@Composable
internal fun IdentityPreview(scenario: String?, motionEnabled: Boolean, biometric: Boolean, onOpen: (String?) -> Unit) {
    val colors = MaterialTheme.colorScheme
    Column(
        Modifier.safeDrawingPadding().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(3.dp),
    ) {
        Row(Modifier.padding(vertical = 16.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(stringResource(R.string.identity_title), Modifier.weight(1f), style = MaterialTheme.typography.headlineMedium)
            Text(stringResource(R.string.delete_design_demo), color = colors.primary, style = MaterialTheme.typography.labelLarge)
        }
        Example.entries.forEach { example ->
            val top = if (example == Example.entries.first()) 24.dp else 6.dp
            val bottom = if (example == Example.entries.last()) 24.dp else 6.dp
            Surface(
                onClick = { onOpen(example.id) },
                modifier = Modifier.fillMaxWidth().testTag("sample_${example.id}"),
                shape = RoundedCornerShape(top, top, bottom, bottom),
                color = colors.surfaceContainer,
            ) {
                Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                    Icon(example.emblem, null, tint = if (example == Example.Delete) colors.error else colors.primary)
                    Text(stringResource(example.title), Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
                    Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, null, tint = colors.onSurfaceVariant)
                }
            }
        }
    }
    val example = Example.entries.find { it.id == scenario } ?: return
    key(example) {
        if (example == Example.Delete) {
            SampleDeleteDialog(Sample.Password, motionEnabled) { onOpen(null) }
        } else {
            IdentityVerificationDialog(example, motionEnabled, biometric) { onOpen(null) }
        }
    }
}

/** Local animation fixture. Retain only the length and simulate a failed first attempt. */
@Composable
private fun IdentityVerificationDialog(example: Example, motionEnabled: Boolean, biometric: Boolean, onClosed: () -> Unit) {
    val sample = if (example == Example.Error) Example.Export else example
    var length by remember { mutableIntStateOf(0) }
    var failed by remember { mutableStateOf(example == Example.Error) }
    var retry by remember { mutableStateOf(failed) }
    var busy by remember { mutableStateOf(false) }
    var closing by remember { mutableStateOf(false) }
    LaunchedEffect(busy, closing) {
        if (!busy || closing) return@LaunchedEffect
        delay(700)
        if (retry) {
            closing = true
        } else {
            retry = true
            failed = true
            busy = false
        }
    }
    val login = sample == Example.Login
    VerificationDialog(
        action = VerificationAction(
            sample.emblem,
            if (sample == Example.Unlock) Icons.Rounded.LockOpen else Icons.Rounded.Check,
            stringResource(sample.confirm),
        ),
        title = stringResource(sample.title),
        target = if (login) stringResource(R.string.identity_service) else null,
        message = if (login) stringResource(R.string.identity_account) else null,
        passwordLabel = stringResource(if (login) R.string.identity_monica_password else R.string.delete_design_master_password),
        requirePassword = true,
        password = "•".repeat(length),
        error = if (failed) stringResource(R.string.delete_design_error) else null,
        busy = busy,
        biometricAvailable = sample.biometric && biometric,
        biometricLabel = stringResource(if (login) R.string.identity_biometric_approve else R.string.delete_design_biometric),
        motionEnabled = motionEnabled,
        closing = closing,
        onClosed = onClosed,
        onPasswordChange = {
            length = it.length.coerceAtMost(128)
            failed = false
        },
        onBiometric = {
            retry = true
            length = 0
            failed = false
            busy = true
        },
        onDismiss = { closing = true },
        onConfirm = {
            length = 0
            busy = true
        },
    )
}
