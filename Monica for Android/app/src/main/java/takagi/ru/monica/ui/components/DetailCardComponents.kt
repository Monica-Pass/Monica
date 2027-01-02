package takagi.ru.monica.ui.components

import android.content.Context
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.AlternateEmail
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.unit.dp
import takagi.ru.monica.R
import takagi.ru.monica.ui.haptic.hapticClick
import takagi.ru.monica.ui.icons.MonicaIcons

internal val LocalCompactCredentialFields = staticCompositionLocalOf { false }

/** One surface per information section; embedded fields do not add another card. */
@Composable
fun DetailCardSurface(
    modifier: Modifier = Modifier,
    shape: Shape = RoundedCornerShape(24.dp),
    content: @Composable ColumnScope.() -> Unit,
) {
    Card(
        modifier = modifier.fillMaxWidth(),
        shape = shape,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
        content = content,
    )
}

/** Shared reading and action layout for native and custom fields. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun DetailField(
    label: String,
    value: String,
    context: Context,
    displayValue: String = value,
    protected: Boolean = false,
    visible: Boolean = true,
    onToggleVisibility: (() -> Unit)? = null,
    onCreateSend: ((String, String) -> Unit)? = null,
    sensitive: Boolean = protected,
    onCopy: () -> Unit = { copyPasswordDetailFieldValue(context, label, value, sensitive) },
    showDescription: String = stringResource(R.string.show),
    hideDescription: String = stringResource(R.string.hide),
    stateKey: Any = label,
) {
    val menu = rememberPasswordFieldActionMenuState()
    val revealMotion = if (protected) {
        rememberSecretRevealMotion(expanded = visible, stateKey = stateKey)
    } else {
        null
    }
    val containerModifier = if (protected) {
        Modifier.fillMaxWidth()
    } else {
        Modifier.fillMaxWidth().animateMonicaContentSize()
    }
    BoxWithConstraints(containerModifier) {
        if (LocalCompactCredentialFields.current) {
            PasswordFieldActionMenuHost(
                state = menu,
                label = label,
                value = value,
                displayValue = displayValue,
                context = context,
                includeVisibilityToggle = protected,
                isVisible = visible,
                onToggleVisibility = onToggleVisibility,
                onCreateSend = onCreateSend,
                onCopy = onCopy,
            )
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(8.dp))
                    .touchFieldMenuTrigger(
                        label = label,
                        onOpen = { anchor -> menu.openAt(anchor) },
                    )
                    .testTag("compact_credential_field"),
                verticalAlignment = if (protected) Alignment.Top else Alignment.CenterVertically,
            ) {
                Icon(
                    imageVector = if (protected) Icons.Default.Key else Icons.Default.AlternateEmail,
                    contentDescription = null,
                    modifier = if (protected) {
                        Modifier.padding(top = 12.dp).size(24.dp)
                    } else {
                        Modifier.size(24.dp)
                    },
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.width(12.dp))
                Column(
                    modifier = Modifier.weight(1f).padding(vertical = 4.dp),
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    Text(
                        text = label,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    if (protected && revealMotion != null) {
                        ExpandableSecretSlot(
                            revealed = visible,
                            motion = revealMotion,
                            stateKey = stateKey,
                            collapsedContent = {
                                SingleLineSecretMaskText(
                                    color = MaterialTheme.colorScheme.onSurface,
                                    style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Medium),
                                )
                            },
                            expandedContent = {
                                Text(
                                    text = displayValue,
                                    style = MaterialTheme.typography.bodyLarge.copy(
                                        fontWeight = FontWeight.Medium,
                                        fontFamily = FontFamily.Monospace,
                                        textDirection = TextDirection.Ltr,
                                    ),
                                    color = MaterialTheme.colorScheme.onSurface,
                                    modifier = Modifier.fillMaxWidth(),
                                )
                            },
                        )
                    } else {
                        Text(
                            text = displayValue,
                            style = MaterialTheme.typography.bodyLarge,
                            fontWeight = FontWeight.Medium,
                            maxLines = Int.MAX_VALUE,
                        )
                    }
                }
                if (protected && onToggleVisibility != null) {
                    IconButton(onClick = hapticClick(onToggleVisibility)) {
                        Icon(
                            imageVector = if (visible) MonicaIcons.Security.visibilityOff else MonicaIcons.Security.visibility,
                            contentDescription = if (visible) hideDescription else showDescription,
                            modifier = Modifier.size(20.dp),
                        )
                    }
                }
                IconButton(onClick = hapticClick(onCopy)) {
                    Icon(
                        imageVector = MonicaIcons.Action.copy,
                        contentDescription = stringResource(R.string.copy),
                        modifier = Modifier.size(20.dp),
                    )
                }
            }
            return@BoxWithConstraints
        }
        val separateActions = maxWidth < 240.dp || LocalDensity.current.fontScale > 1.25f
        val actions: @Composable () -> Unit = {
            FlowRow(horizontalArrangement = Arrangement.End) {
                if (protected && onToggleVisibility != null) {
                    IconButton(onClick = hapticClick(onToggleVisibility), modifier = Modifier.size(48.dp)) {
                        Icon(
                            if (visible) MonicaIcons.Security.visibilityOff else MonicaIcons.Security.visibility,
                            if (visible) hideDescription else showDescription,
                            modifier = Modifier.size(20.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                IconButton(onClick = hapticClick(onCopy), modifier = Modifier.size(48.dp)) {
                    Icon(MonicaIcons.Action.copy, stringResource(R.string.copy),
                        Modifier.size(20.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                PasswordFieldActionMenuButton(
                    state = menu, label = label, value = value, displayValue = displayValue,
                    context = context, includeVisibilityToggle = protected, isVisible = visible,
                    onToggleVisibility = onToggleVisibility, onCreateSend = onCreateSend,
                    onCopy = onCopy, modifier = Modifier.size(48.dp),
                )
            }
        }
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(label, Modifier.weight(1f), style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
                if (!separateActions) actions()
            }
            val valueTriggerModifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(4.dp))
                .touchFieldMenuTrigger(
                    label = label,
                    onOpen = { anchor -> menu.openAt(anchor) },
                )
                .padding(vertical = 6.dp)
            if (protected && revealMotion != null) {
                Box(modifier = valueTriggerModifier) {
                    ExpandableSecretSlot(
                        revealed = visible,
                        motion = revealMotion,
                        stateKey = stateKey,
                        collapsedContent = {
                            SingleLineSecretMaskText(
                                color = MaterialTheme.colorScheme.onSurface,
                                style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Medium),
                            )
                        },
                        expandedContent = {
                            Text(
                                text = displayValue,
                                style = MaterialTheme.typography.bodyLarge.copy(
                                    fontWeight = FontWeight.Medium,
                                    fontFamily = FontFamily.Monospace,
                                    textDirection = TextDirection.Ltr,
                                ),
                                color = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.fillMaxWidth(),
                            )
                        },
                    )
                }
            } else {
                Text(
                    text = displayValue,
                    modifier = valueTriggerModifier,
                    style = MaterialTheme.typography.bodyLarge,
                    fontWeight = FontWeight.Medium,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = Int.MAX_VALUE,
                )
            }
            if (separateActions) Box(Modifier.align(Alignment.End)) { actions() }
        }
    }
}
