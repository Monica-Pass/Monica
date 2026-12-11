package takagi.ru.monica.autofill_ng

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.rounded.PhoneAndroid
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.testTagsAsResourceId
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import kotlinx.coroutines.delay
import takagi.ru.monica.R
import takagi.ru.monica.utils.ClipboardUtils
import takagi.ru.monica.utils.PasswordGenerator
import takagi.ru.monica.utils.PasswordStrengthCalculator
import takagi.ru.monica.utils.PasswordStrengthCalculator.PasswordStrength

@OptIn(androidx.compose.ui.ExperimentalComposeUiApi::class)
@Composable
internal fun PasswordSuggestionDialog(
    username: String,
    generatedPassword: String,
    packageName: String,
    webDomain: String?,
    onAccept: (String) -> Unit,
    onDismiss: () -> Unit,
    onCopied: (String) -> Unit,
) {
    var password by remember(generatedPassword) { mutableStateOf(generatedPassword) }
    var revealed by remember { mutableStateOf(false) }
    var copyCount by remember { mutableIntStateOf(0) }
    var showCopied by remember { mutableStateOf(false) }
    var submitting by remember { mutableStateOf(false) }
    val context = LocalContext.current
    val clipboardLabel = stringResource(R.string.password)
    val colors = MaterialTheme.colorScheme
    val strength = remember(password) { PasswordStrengthCalculator.calculateStrength(password) }
    val target = webDomain?.takeIf(String::isNotBlank) ?: packageName
    val fontScale = LocalDensity.current.fontScale

    LifecycleEventEffect(Lifecycle.Event.ON_PAUSE) { revealed = false }
    LaunchedEffect(copyCount) {
        if (copyCount == 0) return@LaunchedEffect
        delay(2200)
        showCopied = false
    }

    Dialog(
        onDismissRequest = { if (!submitting) onDismiss() },
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            dismissOnBackPress = !submitting,
            dismissOnClickOutside = !submitting,
        ),
    ) {
        Surface(
            modifier = Modifier
                .padding(horizontal = 20.dp, vertical = 12.dp)
                .widthIn(max = 360.dp)
                .fillMaxWidth()
                .heightIn(max = 640.dp)
                .semantics { testTagsAsResourceId = true }
                .testTag("autofill_dd_suggestion_dialog"),
            shape = RoundedCornerShape(28.dp),
            color = colors.surfaceContainerLow,
            shadowElevation = 10.dp,
        ) {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()).padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Surface(
                        modifier = Modifier.size(42.dp),
                        color = colors.tertiaryContainer,
                        contentColor = colors.onTertiaryContainer,
                        shape = RoundedCornerShape(14.dp),
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(Icons.Rounded.AutoAwesome, contentDescription = null, modifier = Modifier.size(22.dp))
                        }
                    }
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(stringResource(R.string.password_suggestion_title), style = MaterialTheme.typography.titleMedium)
                        if (target.isNotBlank()) {
                            Surface(shape = CircleShape, color = colors.surfaceContainerHigh) {
                                Row(
                                    Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                                ) {
                                    Icon(
                                        if (webDomain.isNullOrBlank()) Icons.Rounded.PhoneAndroid else Icons.Rounded.Language,
                                        contentDescription = null,
                                        modifier = Modifier.size(13.dp),
                                    )
                                    Text(
                                        target, style = MaterialTheme.typography.labelSmall,
                                        color = colors.onSurfaceVariant, maxLines = 2, overflow = TextOverflow.Ellipsis,
                                    )
                                }
                            }
                        }
                        if (username.isNotBlank()) {
                            Text(
                                username, style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant,
                                maxLines = 2, overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }

                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Surface(
                        shape = RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp, bottomStart = 4.dp, bottomEnd = 4.dp),
                        color = colors.surfaceContainerHigh,
                    ) {
                        Row(
                            Modifier.fillMaxWidth().padding(start = 16.dp, end = 8.dp, top = 10.dp, bottom = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Text(
                                // Do not retain the clear text in transition content after hiding.
                                if (revealed) password else "•".repeat(password.length),
                                style = MaterialTheme.typography.titleMedium.copy(fontFamily = FontFamily.Monospace),
                                modifier = Modifier.weight(1f).testTag("autofill_dd_suggestion_value"),
                            )
                            FilledTonalIconButton(
                                onClick = { revealed = !revealed },
                                enabled = !submitting,
                                modifier = Modifier.testTag("autofill_dd_suggestion_reveal"),
                            ) {
                                Icon(
                                    if (revealed) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                                    stringResource(if (revealed) R.string.hide_password else R.string.show_password),
                                    modifier = Modifier.size(20.dp),
                                )
                            }
                        }
                    }
                    PasswordSuggestionStrength(strength, password.length)
                }

                BoxWithConstraints(Modifier.fillMaxWidth()) {
                    val stacked = maxWidth < 260.dp || fontScale > 1.25f
                    val regenerate = {
                        password = PasswordGenerator().generatePassword(
                            PasswordGenerator.PasswordOptions(
                                length = 16,
                                includeUppercase = true,
                                includeLowercase = true,
                                includeNumbers = true,
                                includeSymbols = true,
                                excludeSimilar = true,
                            ),
                        )
                        showCopied = false
                    }
                    val copy: () -> Unit = {
                        ClipboardUtils.copyToClipboard(context, password, clipboardLabel, sensitive = true)
                        onCopied(password)
                        showCopied = true
                        copyCount++
                    }
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        if (stacked) {
                            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                PasswordSuggestionAction(
                                    Icons.Rounded.Refresh, stringResource(R.string.regenerate), regenerate, !submitting,
                                    Modifier.fillMaxWidth().testTag("autofill_dd_suggestion_regenerate"),
                                )
                                PasswordSuggestionAction(
                                    Icons.Rounded.ContentCopy, stringResource(R.string.copy), copy, !submitting,
                                    Modifier.fillMaxWidth().testTag("autofill_dd_suggestion_copy"),
                                )
                            }
                        } else {
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                PasswordSuggestionAction(
                                    Icons.Rounded.Refresh, stringResource(R.string.regenerate), regenerate, !submitting,
                                    Modifier.weight(1f).testTag("autofill_dd_suggestion_regenerate"),
                                )
                                PasswordSuggestionAction(
                                    Icons.Rounded.ContentCopy, stringResource(R.string.copy), copy, !submitting,
                                    Modifier.weight(1f).testTag("autofill_dd_suggestion_copy"),
                                )
                            }
                        }
                        if (showCopied) {
                            Text(
                                stringResource(R.string.password_suggestion_copied),
                                modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                                style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant,
                            )
                        }
                        val accept: () -> Unit = {
                            if (!submitting && password.isNotBlank()) {
                                submitting = true
                                revealed = false
                                onAccept(password)
                            }
                        }
                        if (stacked) {
                            PasswordSuggestionAccept(Modifier.fillMaxWidth(), !submitting, accept)
                            PasswordSuggestionCancel(Modifier.align(Alignment.CenterHorizontally), !submitting, onDismiss)
                        } else {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                PasswordSuggestionCancel(Modifier, !submitting, onDismiss)
                                PasswordSuggestionAccept(Modifier.weight(1f), !submitting, accept)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun PasswordSuggestionAction(
    icon: ImageVector,
    label: String,
    action: () -> Unit,
    enabled: Boolean,
    modifier: Modifier,
) {
    FilledTonalButton(
        onClick = action,
        enabled = enabled,
        modifier = modifier,
        shape = RoundedCornerShape(14.dp),
        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
        colors = ButtonDefaults.filledTonalButtonColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
            contentColor = MaterialTheme.colorScheme.onSurface,
        ),
    ) {
        Icon(icon, contentDescription = null, modifier = Modifier.size(17.dp))
        Spacer(Modifier.width(6.dp))
        Text(label)
    }
}

@Composable
private fun PasswordSuggestionAccept(modifier: Modifier, enabled: Boolean, onClick: () -> Unit) {
    Button(
        onClick = onClick,
        enabled = enabled,
        modifier = modifier.testTag("autofill_dd_suggestion_use"),
        shape = RoundedCornerShape(14.dp),
        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
    ) {
        Icon(Icons.Rounded.Check, contentDescription = null, modifier = Modifier.size(17.dp))
        Spacer(Modifier.width(6.dp))
        Text(stringResource(R.string.autofill_dd_use_password))
    }
}

@Composable
private fun PasswordSuggestionCancel(modifier: Modifier, enabled: Boolean, onClick: () -> Unit) {
    TextButton(onClick, modifier.testTag("autofill_dd_suggestion_cancel"), enabled = enabled) {
        Text(stringResource(R.string.cancel))
    }
}

@Composable
private fun PasswordSuggestionStrength(strength: PasswordStrength, length: Int) {
    val colors = MaterialTheme.colorScheme
    val (level, label) = when (strength) {
        PasswordStrength.WEAK -> 1 to R.string.password_strength_weak
        PasswordStrength.FAIR -> 2 to R.string.password_strength_moderate
        PasswordStrength.GOOD -> 3 to R.string.password_strength_strong
        PasswordStrength.STRONG, PasswordStrength.VERY_STRONG -> 4 to R.string.password_strength_very_strong
    }
    val accent = if (level == 1) colors.error else colors.tertiary
    Surface(
        shape = RoundedCornerShape(topStart = 4.dp, topEnd = 4.dp, bottomStart = 20.dp, bottomEnd = 20.dp),
        color = colors.surfaceContainer,
    ) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp)) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    stringResource(R.string.password_strength_label), Modifier.weight(1f),
                    style = MaterialTheme.typography.labelMedium, color = colors.onSurfaceVariant,
                )
                Text(stringResource(label), style = MaterialTheme.typography.labelMedium, color = accent)
            }
            Spacer(Modifier.height(6.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                repeat(4) { index ->
                    Box(
                        Modifier.weight(1f).height(4.dp)
                            .background(if (index < level) accent else colors.surfaceContainerHighest, CircleShape),
                    )
                }
            }
            Spacer(Modifier.height(5.dp))
            Text(
                stringResource(R.string.autofill_dd_password_length, length),
                style = MaterialTheme.typography.labelSmall, color = colors.onSurfaceVariant,
            )
        }
    }
}
