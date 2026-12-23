package takagi.ru.monica.passkey

import android.animation.ValueAnimator
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import takagi.ru.monica.R
import takagi.ru.monica.data.PasskeyEntry

internal enum class PasskeyAuthPhase { Ready, Verifying, SigningIn }

@Composable
internal fun PasskeyAuthScreen(
    passkey: PasskeyEntry,
    phase: PasskeyAuthPhase,
    reduceAnimations: Boolean,
    onConfirm: () -> Unit,
    onCancel: () -> Unit,
    onUseMasterPassword: () -> Unit,
    delegatedOrigin: String? = null,
    callingApp: String? = null,
) {
    val ready = phase == PasskeyAuthPhase.Ready
    val colors = MaterialTheme.colorScheme
    Scaffold(containerColor = colors.background) { insets ->
        BoxWithConstraints(
            Modifier.fillMaxSize().padding(insets),
            contentAlignment = Alignment.TopCenter,
        ) {
            val viewport = maxHeight
            Column(
                Modifier.widthIn(max = 540.dp).fillMaxWidth().verticalScroll(rememberScrollState())
                    .heightIn(min = viewport).padding(horizontal = 20.dp, vertical = 16.dp),
                verticalArrangement = Arrangement.SpaceBetween,
            ) {
                Column(
                    Modifier.fillMaxWidth(),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    PasskeyPhaseEmblem(phase, reduceAnimations)
                    Spacer(Modifier.height(12.dp))
                    Text(
                        stringResource(R.string.passkey_auth_title),
                        Modifier.semantics { heading() },
                        style = MaterialTheme.typography.headlineMedium,
                        textAlign = TextAlign.Center,
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        stringResource(R.string.passkey_auth_message, passkey.rpName.ifBlank { passkey.rpId }),
                        style = MaterialTheme.typography.bodyMedium,
                        color = colors.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                    )
                    Spacer(Modifier.height(24.dp))
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        AuthDetail(Icons.Default.Language, stringResource(R.string.passkey_rp_id), passkey.rpId,
                            RoundedCornerShape(24.dp, 24.dp, 6.dp, 6.dp))
                        if (delegatedOrigin != null && callingApp != null) {
                            AuthDetail(Icons.Default.Apps, stringResource(R.string.passkey_requesting_app),
                                callingApp, RoundedCornerShape(6.dp))
                        }
                        if (delegatedOrigin != null) {
                            AuthDetail(Icons.Default.Link, stringResource(R.string.passkey_sign_in_origin),
                                delegatedOrigin, RoundedCornerShape(6.dp))
                        }
                        val account = passkey.authenticationTitle()
                        AuthDetail(Icons.Default.Person, stringResource(R.string.passkey_username),
                            if (passkey.userName.isNotBlank() && passkey.userName != account) "$account\n${passkey.userName}" else account,
                            RoundedCornerShape(6.dp))
                        AuthDetail(Icons.Default.TouchApp, stringResource(R.string.passkey_use_count),
                            stringResource(R.string.passkey_used_count, passkey.useCount),
                            RoundedCornerShape(6.dp, 6.dp, 24.dp, 24.dp))
                    }
                }
                Column(
                    Modifier.fillMaxWidth().padding(top = 24.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Button(
                        onClick = onConfirm, enabled = ready,
                        modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp),
                        colors = ButtonDefaults.buttonColors(
                            disabledContainerColor = colors.primaryContainer,
                            disabledContentColor = colors.onPrimaryContainer,
                        ),
                    ) {
                        Text(
                            stringResource(when (phase) {
                                PasskeyAuthPhase.Ready -> R.string.passkey_auth_confirm
                                PasskeyAuthPhase.Verifying -> R.string.passkey_verifying_identity
                                PasskeyAuthPhase.SigningIn -> R.string.passkey_signing_in
                            }),
                            Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                            style = MaterialTheme.typography.titleMedium,
                            textAlign = TextAlign.Center,
                        )
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                        FilledTonalButton(onClick = onUseMasterPassword, enabled = ready,
                            modifier = Modifier.weight(1.6f).heightIn(min = 48.dp)) {
                            Text(stringResource(R.string.use_master_password), textAlign = TextAlign.Center)
                        }
                        TextButton(onClick = onCancel, enabled = ready,
                            modifier = Modifier.weight(1f).heightIn(min = 48.dp)) {
                            Text(stringResource(R.string.cancel), textAlign = TextAlign.Center)
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun PasskeyPhaseEmblem(phase: PasskeyAuthPhase, reduceAnimations: Boolean) {
    val motion = !reduceAnimations && ValueAnimator.areAnimatorsEnabled()
    val colors = MaterialTheme.colorScheme
    val signing = phase == PasskeyAuthPhase.SigningIn
    val target = if (signing) colors.tertiaryContainer else colors.primaryContainer
    val fill = if (motion) animateColorAsState(target, tween(200), label = "passkey emblem").value else target
    val ink = if (signing) colors.onTertiaryContainer else colors.onPrimaryContainer
    // The button announces the phase. The shape has no measurable completion percentage.
    Box(Modifier.size(96.dp).testTag("passkey-phase-emblem"), contentAlignment = Alignment.Center) {
        val shape = Modifier.fillMaxSize().clearAndSetSemantics {}
        if (motion && phase != PasskeyAuthPhase.Ready) {
            LoadingIndicator(modifier = shape, color = fill)
        } else {
            LoadingIndicator(progress = { 0f }, modifier = shape, color = fill,
                polygons = LoadingIndicatorDefaults.IndeterminateIndicatorPolygons)
        }
        Icon(when (phase) {
            PasskeyAuthPhase.Ready -> Icons.Default.Key
            PasskeyAuthPhase.Verifying -> Icons.Default.Fingerprint
            PasskeyAuthPhase.SigningIn -> Icons.Default.Login
        }, contentDescription = null, modifier = Modifier.size(28.dp), tint = ink)
    }
}

@Composable
private fun AuthDetail(icon: ImageVector, label: String, value: String, shape: RoundedCornerShape) {
    val colors = MaterialTheme.colorScheme
    Surface(Modifier.fillMaxWidth(), shape = shape, color = colors.surfaceContainer) {
        Row(
            Modifier.padding(horizontal = 18.dp, vertical = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(icon, contentDescription = null, tint = colors.onSurfaceVariant, modifier = Modifier.size(22.dp))
            Column {
                Text(label, style = MaterialTheme.typography.labelMedium, color = colors.onSurfaceVariant)
                Text(value, style = MaterialTheme.typography.bodyLarge, color = colors.onSurface)
            }
        }
    }
}
