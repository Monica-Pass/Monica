package takagi.ru.monica.ui.screens

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Input
import androidx.compose.material.icons.outlined.Security
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.VerifiedUser
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.State
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import takagi.ru.monica.R
import takagi.ru.monica.autofill_ng.core.AutofillServiceChecker
import takagi.ru.monica.ui.components.MonicaExpandableContent
import takagi.ru.monica.ui.components.MonicaExpansionChevron
import takagi.ru.monica.ui.components.LocalExpansionAnimationsEnabled
import takagi.ru.monica.ui.haptic.MonicaSwitch
import takagi.ru.monica.ui.haptic.hapticSwitchToggleable

internal enum class AutofillSectionTone {
    PRIMARY,
    SECONDARY,
    TERTIARY,
    ERROR,
}

/** Keep custom color feedback consistent with the app's reduced-motion setting. */
@Composable
internal fun autofillSettingColor(targetValue: Color, label: String): State<Color> =
    if (LocalExpansionAnimationsEnabled.current) {
        animateColorAsState(targetValue, label = label)
    } else {
        rememberUpdatedState(targetValue)
    }

@Composable
private fun AutofillSectionTone.containerColor(): Color = when (this) {
    AutofillSectionTone.PRIMARY -> MaterialTheme.colorScheme.primaryContainer
    AutofillSectionTone.SECONDARY -> MaterialTheme.colorScheme.secondaryContainer
    AutofillSectionTone.TERTIARY -> MaterialTheme.colorScheme.tertiaryContainer
    AutofillSectionTone.ERROR -> MaterialTheme.colorScheme.errorContainer
}

@Composable
private fun AutofillSectionTone.onContainerColor(): Color = when (this) {
    AutofillSectionTone.PRIMARY -> MaterialTheme.colorScheme.onPrimaryContainer
    AutofillSectionTone.SECONDARY -> MaterialTheme.colorScheme.onSecondaryContainer
    AutofillSectionTone.TERTIARY -> MaterialTheme.colorScheme.onTertiaryContainer
    AutofillSectionTone.ERROR -> MaterialTheme.colorScheme.onErrorContainer
}

@Composable
private fun AutofillSectionTone.accentColor(): Color = when (this) {
    AutofillSectionTone.PRIMARY -> MaterialTheme.colorScheme.primary
    AutofillSectionTone.SECONDARY -> MaterialTheme.colorScheme.secondary
    AutofillSectionTone.TERTIARY -> MaterialTheme.colorScheme.tertiary
    AutofillSectionTone.ERROR -> MaterialTheme.colorScheme.error
}

/**
 * Expressive M3 status dashboard for autofill health, compatibility notices, and direct setup.
 * Uses pure solid tonal surfaces (no gradients) and single-layer expandable diagnostics.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun AutofillStatusHeroCard(
    serviceStatus: AutofillServiceChecker.ServiceStatus?,
    onOpenSystemSettings: () -> Unit,
    onOpenProtection: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    var diagnosticsExpanded by rememberSaveable { mutableStateOf(false) }

    val statusEnabled = serviceStatus?.let { it.isSystemEnabled && it.isAppEnabled } ?: false
    val hasIssues = serviceStatus?.compatibilityIssues?.isNotEmpty() == true
    val isOperational = serviceStatus?.isFullyOperational() == true

    val targetContainer = when {
        serviceStatus == null -> MaterialTheme.colorScheme.surfaceContainerHigh
        isOperational -> MaterialTheme.colorScheme.primaryContainer
        statusEnabled && hasIssues -> MaterialTheme.colorScheme.tertiaryContainer
        else -> MaterialTheme.colorScheme.errorContainer
    }
    val targetContent = when {
        serviceStatus == null -> MaterialTheme.colorScheme.onSurface
        isOperational -> MaterialTheme.colorScheme.onPrimaryContainer
        statusEnabled && hasIssues -> MaterialTheme.colorScheme.onTertiaryContainer
        else -> MaterialTheme.colorScheme.onErrorContainer
    }
    val targetBadgeContainer = when {
        serviceStatus == null -> MaterialTheme.colorScheme.surfaceContainerHighest
        isOperational -> MaterialTheme.colorScheme.primary
        statusEnabled && hasIssues -> MaterialTheme.colorScheme.tertiary
        else -> MaterialTheme.colorScheme.error
    }
    val targetBadgeContent = when {
        serviceStatus == null -> MaterialTheme.colorScheme.onSurfaceVariant
        isOperational -> MaterialTheme.colorScheme.onPrimary
        statusEnabled && hasIssues -> MaterialTheme.colorScheme.onTertiary
        else -> MaterialTheme.colorScheme.onError
    }

    val containerColor by autofillSettingColor(targetContainer, label = "autofillHeroContainer")
    val contentColor by autofillSettingColor(targetContent, label = "autofillHeroContent")
    val badgeContainer by autofillSettingColor(targetBadgeContainer, label = "autofillHeroBadgeBg")
    val badgeContent by autofillSettingColor(targetBadgeContent, label = "autofillHeroBadgeFg")

    val statusIcon = when {
        serviceStatus == null -> Icons.Outlined.Input
        isOperational -> Icons.Outlined.VerifiedUser
        statusEnabled && hasIssues -> Icons.Outlined.WarningAmber
        else -> Icons.Outlined.ErrorOutline
    }
    val statusTitle = when {
        serviceStatus == null -> stringResource(R.string.loading)
        statusEnabled -> stringResource(R.string.autofill_status_enabled)
        else -> stringResource(R.string.autofill_status_disabled)
    }
    val statusSummary = serviceStatus?.getSummary(context) ?: stringResource(R.string.loading)

    val issues = serviceStatus?.compatibilityIssues.orEmpty()
    val recommendations = serviceStatus?.recommendations.orEmpty()
    val hasDiagnostics = issues.isNotEmpty() || (!isOperational && recommendations.isNotEmpty())

    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(28.dp),
        color = containerColor,
        contentColor = contentColor,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 18.dp, vertical = 18.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                Box(
                    modifier = Modifier
                        .size(48.dp)
                        .clip(RoundedCornerShape(16.dp))
                        .background(badgeContainer),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = statusIcon,
                        contentDescription = null,
                        tint = badgeContent,
                        modifier = Modifier.size(26.dp),
                    )
                }
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(3.dp),
                ) {
                    Text(
                        text = statusTitle,
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.SemiBold,
                        color = contentColor,
                    )
                    Text(
                        text = statusSummary,
                        style = MaterialTheme.typography.bodyMedium,
                        color = contentColor.copy(alpha = 0.86f),
                    )
                }
            }

            if (serviceStatus != null) {
                Spacer(modifier = Modifier.height(14.dp))
                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    if (!serviceStatus.isSystemEnabled) {
                        FilledTonalButton(
                            onClick = onOpenSystemSettings,
                            shape = RoundedCornerShape(50),
                            colors = ButtonDefaults.filledTonalButtonColors(
                                containerColor = badgeContainer,
                                contentColor = badgeContent,
                            ),
                            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Settings,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp),
                            )
                            Spacer(modifier = Modifier.size(6.dp))
                            Text(
                                text = stringResource(R.string.autofill_status_go_to_settings),
                                style = MaterialTheme.typography.labelLarge,
                            )
                        }
                    }

                    if (isOperational) {
                        Surface(
                            shape = RoundedCornerShape(50),
                            color = MaterialTheme.colorScheme.surface.copy(alpha = 0.45f),
                            contentColor = contentColor,
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.CheckCircle,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp),
                                )
                                Text(
                                    text = stringResource(R.string.autofill_status_all_functional),
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.Medium,
                                )
                            }
                        }
                    }

                    if (hasDiagnostics) {
                        val noticeCountLabel = if (issues.isNotEmpty()) {
                            stringResource(R.string.autofill_status_compatibility_count, issues.size)
                        } else {
                            stringResource(R.string.autofill_status_recommendations_title)
                        }
                        Surface(
                            onClick = { diagnosticsExpanded = !diagnosticsExpanded },
                            shape = RoundedCornerShape(50),
                            color = MaterialTheme.colorScheme.surface.copy(alpha = 0.52f),
                            contentColor = contentColor,
                        ) {
                            Row(
                                modifier = Modifier
                                    .heightIn(min = 36.dp)
                                    .padding(start = 12.dp, end = 8.dp, top = 6.dp, bottom = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.WarningAmber,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp),
                                )
                                Text(
                                    text = noticeCountLabel,
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.Medium,
                                )
                                MonicaExpansionChevron(
                                    expanded = diagnosticsExpanded,
                                    contentDescription = if (diagnosticsExpanded) {
                                        stringResource(R.string.autofill_section_collapse, noticeCountLabel)
                                    } else {
                                        stringResource(R.string.autofill_section_expand, noticeCountLabel)
                                    },
                                    modifier = Modifier.size(18.dp),
                                    tint = contentColor,
                                )
                            }
                        }
                    }

                    if (!isOperational) {
                        Surface(
                            onClick = onOpenProtection,
                            shape = RoundedCornerShape(50),
                            color = MaterialTheme.colorScheme.surface.copy(alpha = 0.42f),
                            contentColor = contentColor,
                        ) {
                            Row(
                                modifier = Modifier
                                    .heightIn(min = 36.dp)
                                    .padding(horizontal = 12.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.Security,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp),
                                )
                                Text(
                                    text = stringResource(R.string.autofill_status_troubleshoot),
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.Medium,
                                )
                            }
                        }
                    }
                }
            }

            if (hasDiagnostics) {
                MonicaExpandableContent(expanded = diagnosticsExpanded) {
                    Surface(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 12.dp),
                        shape = RoundedCornerShape(20.dp),
                        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.72f),
                        contentColor = MaterialTheme.colorScheme.onSurface,
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 12.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            if (issues.isNotEmpty()) {
                                Text(
                                    text = stringResource(R.string.autofill_status_notices_title),
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.onSurface,
                                )
                                issues.forEach { issue ->
                                    DiagnosticBulletRow(
                                        text = issue,
                                        dotColor = badgeContainer,
                                    )
                                }
                            }
                            if (recommendations.isNotEmpty()) {
                                if (issues.isNotEmpty()) {
                                    Spacer(modifier = Modifier.height(2.dp))
                                }
                                Text(
                                    text = stringResource(R.string.autofill_status_recommendations_title),
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.onSurface,
                                )
                                recommendations.forEach { tip ->
                                    DiagnosticBulletRow(
                                        text = tip,
                                        dotColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun DiagnosticBulletRow(
    text: String,
    dotColor: Color,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.Top,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Box(
            modifier = Modifier
                .padding(top = 7.dp)
                .size(6.dp)
                .clip(CircleShape)
                .background(dotColor),
        )
        Text(
            text = text,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.weight(1f),
        )
    }
}

/**
 * Prominent M3 Expressive master service switch card anchored directly below the hero status card.
 */
@Composable
internal fun AutofillMasterToggleCard(
    setting: Setting,
    icon: ImageVector,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
) {
    val containerColor by autofillSettingColor(
        targetValue = if (checked) {
            MaterialTheme.colorScheme.secondaryContainer
        } else {
            MaterialTheme.colorScheme.surfaceContainerHigh
        },
        label = "autofillMasterContainer",
    )
    val contentColor by autofillSettingColor(
        targetValue = if (checked) {
            MaterialTheme.colorScheme.onSecondaryContainer
        } else {
            MaterialTheme.colorScheme.onSurface
        },
        label = "autofillMasterContent",
    )
    val iconContainer by autofillSettingColor(
        targetValue = if (checked) {
            MaterialTheme.colorScheme.secondary
        } else {
            MaterialTheme.colorScheme.surfaceContainerHighest
        },
        label = "autofillMasterIconBg",
    )
    val iconTint by autofillSettingColor(
        targetValue = if (checked) {
            MaterialTheme.colorScheme.onSecondary
        } else {
            MaterialTheme.colorScheme.onSurfaceVariant
        },
        label = "autofillMasterIconFg",
    )

    val title = setting.title()
    val summary = setting.summary()

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .settingsSearchAnchor(title)
            .clip(RoundedCornerShape(28.dp))
            .hapticSwitchToggleable(
                value = checked,
                role = Role.Switch,
                onValueChange = onCheckedChange,
            ),
        shape = RoundedCornerShape(28.dp),
        color = containerColor,
        contentColor = contentColor,
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 72.dp)
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(42.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(iconContainer),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = iconTint,
                    modifier = Modifier.size(22.dp),
                )
            }
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = contentColor,
                )
                if (summary.isNotBlank()) {
                    Text(
                        text = summary,
                        style = MaterialTheme.typography.bodySmall,
                        color = contentColor.copy(alpha = 0.82f),
                    )
                }
            }
            MonicaSwitch(
                checked = checked,
                onCheckedChange = null,
            )
        }
    }
}

/**
 * Collapsible M3 Expressive section card stack.
 * Expanded by default so all settings remain immediately discoverable and scrollable;
 * automatically re-expands if settings search navigates to any contained Setting.
 */
@Composable
internal fun AutofillExpressiveSection(
    title: String,
    icon: ImageVector,
    tone: AutofillSectionTone,
    containedSettingTitleRes: Set<Int> = emptySet(),
    summaryBadge: String? = null,
    collapsible: Boolean = true,
    initiallyExpanded: Boolean = true,
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit,
) {
    var expanded by rememberSaveable(title) { mutableStateOf(initiallyExpanded) }
    val searchFocus = LocalSettingsSearchNavigation.current?.focusTitleRes ?: 0
    LaunchedEffect(searchFocus, containedSettingTitleRes) {
        if (searchFocus != 0 && searchFocus in containedSettingTitleRes) {
            expanded = true
        }
    }

    val expandDescription = if (expanded) {
        stringResource(R.string.autofill_section_collapse, title)
    } else {
        stringResource(R.string.autofill_section_expand, title)
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .settingsSearchAnchor(title),
    ) {
        val headerModifier = if (collapsible) {
            Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(16.dp))
                .clickable(role = Role.Button) { expanded = !expanded }
                .semantics { contentDescription = expandDescription }
        } else {
            Modifier.fillMaxWidth()
        }

        Row(
            modifier = headerModifier
                .heightIn(min = 44.dp)
                .padding(horizontal = 6.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(30.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(tone.containerColor()),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = tone.onContainerColor(),
                    modifier = Modifier.size(18.dp),
                )
            }
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier
                    .weight(1f)
                    .semantics { heading() },
            )
            if (!summaryBadge.isNullOrBlank()) {
                Surface(
                    shape = RoundedCornerShape(50),
                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                    contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                ) {
                    Text(
                        text = summaryBadge,
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Medium,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                    )
                }
            }
            if (collapsible) {
                MonicaExpansionChevron(
                    expanded = expanded,
                    contentDescription = null,
                    modifier = Modifier.size(20.dp),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }

        MonicaExpandableContent(expanded = expanded) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 4.dp)
                    .clip(RoundedCornerShape(24.dp)),
                verticalArrangement = Arrangement.spacedBy(2.dp),
                content = content,
            )
        }
    }
}

/**
 * Expressive navigation / picker setting row aligned with SettingsPanelRow's icon centerline.
 */
@Composable
internal fun AutofillActionRow(
    icon: ImageVector,
    setting: Setting,
    subtitle: String = setting.summary(),
    valueBadge: String? = null,
    trailingCount: Int? = null,
    tone: AutofillSectionTone = AutofillSectionTone.PRIMARY,
    enabled: Boolean = true,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val title = setting.title()
    val alpha = if (enabled) 1f else 0.38f

    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(4.dp))
            .background(MaterialTheme.colorScheme.surfaceContainer)
            .settingsSearchAnchor(title)
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
            .heightIn(min = 64.dp)
            .padding(start = 10.dp, end = 16.dp, top = 12.dp, bottom = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Box(
            modifier = Modifier
                .size(36.dp)
                .clip(RoundedCornerShape(12.dp))
                .background(MaterialTheme.colorScheme.surfaceContainerHigh),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = tone.accentColor().copy(alpha = alpha),
                modifier = Modifier.size(20.dp),
            )
        }

        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = FontWeight.Medium,
                color = MaterialTheme.colorScheme.onSurface.copy(alpha = alpha),
            )
            if (!valueBadge.isNullOrBlank()) {
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = tone.containerColor().copy(alpha = if (enabled) 0.72f else 0.3f),
                    contentColor = tone.onContainerColor().copy(alpha = alpha),
                ) {
                    Text(
                        text = valueBadge,
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Medium,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                    )
                }
            }
            if (subtitle.isNotBlank()) {
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = alpha),
                )
            }
        }

        if (trailingCount != null) {
            val highlightCount = trailingCount > 0
            Surface(
                shape = RoundedCornerShape(50),
                color = if (highlightCount) tone.containerColor() else MaterialTheme.colorScheme.surfaceContainerHigh,
                contentColor = if (highlightCount) tone.onContainerColor() else MaterialTheme.colorScheme.onSurfaceVariant,
            ) {
                Text(
                    text = trailingCount.toString(),
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.padding(horizontal = 9.dp, vertical = 3.dp),
                )
            }
        }

        Icon(
            imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = alpha),
            modifier = Modifier.size(18.dp),
        )
    }
}

/**
 * Expressive toggle setting row with subtle animated tonal icon pill feedback.
 */
@Composable
internal fun AutofillSwitchRow(
    icon: ImageVector,
    setting: Setting,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    subtitle: String = setting.summary(),
    tone: AutofillSectionTone = AutofillSectionTone.SECONDARY,
    enabled: Boolean = true,
    modifier: Modifier = Modifier,
) {
    val title = setting.title()
    val alpha = if (enabled) 1f else 0.38f

    val iconBg by autofillSettingColor(
        targetValue = if (checked && enabled) {
            tone.containerColor()
        } else {
            MaterialTheme.colorScheme.surfaceContainerHigh
        },
        label = "autofillSwitchIconBg",
    )
    val iconFg by autofillSettingColor(
        targetValue = if (checked && enabled) {
            tone.onContainerColor()
        } else {
            MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = alpha)
        },
        label = "autofillSwitchIconFg",
    )

    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(4.dp))
            .background(MaterialTheme.colorScheme.surfaceContainer)
            .settingsSearchAnchor(title)
            .hapticSwitchToggleable(
                value = checked,
                enabled = enabled,
                role = Role.Switch,
                onValueChange = onCheckedChange,
            )
            .heightIn(min = 64.dp)
            .padding(start = 10.dp, end = 16.dp, top = 12.dp, bottom = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Box(
            modifier = Modifier
                .size(36.dp)
                .clip(RoundedCornerShape(12.dp))
                .background(iconBg),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = iconFg,
                modifier = Modifier.size(20.dp),
            )
        }

        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(3.dp),
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = FontWeight.Medium,
                color = MaterialTheme.colorScheme.onSurface.copy(alpha = alpha),
            )
            if (subtitle.isNotBlank()) {
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = alpha),
                )
            }
        }

        MonicaSwitch(
            checked = checked,
            onCheckedChange = null,
            enabled = enabled,
        )
    }
}

/**
 * Quiet tonal footer note for the V2 migration/freeze explanation.
 */
@Composable
internal fun AutofillFooterNoticeCard(
    text: String,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalAlignment = Alignment.Top,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Icon(
                imageVector = Icons.Outlined.Info,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier
                    .padding(top = 1.dp)
                    .size(18.dp),
            )
            Text(
                text = text,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.weight(1f),
            )
        }
    }
}
