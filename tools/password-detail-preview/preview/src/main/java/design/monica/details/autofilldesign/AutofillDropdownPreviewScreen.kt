package design.monica.details.autofilldesign

import android.content.Context
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import androidx.annotation.StringRes
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AlternateEmail
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.DarkMode
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.LightMode
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Password
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import design.monica.details.R

private val WidthPresetsDp = listOf(200, 232, 268, 320)
private val FontScalePresets = listOf(1.0f, 1.3f, 1.5f)

internal data class SampleTapFeedback(
    val filledAccount: String?,
    val filledPassword: Boolean = false,
    val message: String,
    val isActionEvent: Boolean,
)

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun AutofillDropdownPreviewScreen(
    state: AutofillPreviewLaunchConfig,
    rowContext: Context,
    oemStyle: OemPopupSurfaceStyle,
    motionEnabled: Boolean,
    onToggleDark: () -> Unit,
    onSelectScenario: (AutofillPreviewScenario) -> Unit,
    onSelectWidthDp: (Int) -> Unit,
    onSelectFontScale: (Float) -> Unit,
    onSelectLanguage: (String) -> Unit,
    onSelectOemStyle: (OemPopupSurfaceStyle) -> Unit,
) {
    var feedback by remember(state.scenario, state.language) {
        mutableStateOf<SampleTapFeedback?>(null)
    }
    var activeSuggestionTarget by remember(state.scenario) {
        mutableStateOf<String?>(null)
    }
    val localizedContext = LocalContext.current
    val motion = LocalAutofillStudioMotion.current
    val scrollState = rememberScrollState()

    val onRowTapped: (AutofillDropdownRowSpec) -> Unit = { spec ->
        when (spec) {
            is AutofillDropdownRowSpec.Credential -> {
                feedback = SampleTapFeedback(
                    filledAccount = spec.accountIdentifier.ifBlank { spec.serviceTitle },
                    filledPassword = true,
                    message = localizedContext.getString(
                        R.string.autofill_dd_feedback_filled,
                        spec.accountIdentifier.ifBlank { spec.serviceTitle },
                    ),
                    isActionEvent = false,
                )
            }

            is AutofillDropdownRowSpec.ManualAction -> {
                feedback = SampleTapFeedback(
                    filledAccount = null,
                    filledPassword = false,
                    message = localizedContext.getString(
                        if (spec.isLockedPrompt) {
                            R.string.autofill_dd_feedback_unlock
                        } else {
                            R.string.autofill_dd_feedback_manual
                        },
                    ),
                    isActionEvent = true,
                )
            }

            is AutofillDropdownRowSpec.PasswordSuggestion -> {
                activeSuggestionTarget = spec.targetSite
            }
        }
    }

    Surface(
        modifier = Modifier.fillMaxSize(),
        color = MaterialTheme.colorScheme.background,
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .verticalScroll(scrollState)
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            StudioTopBar(
                dark = state.dark,
                onToggleDark = onToggleDark,
            )

            if (state.scenario == AutofillPreviewScenario.GALLERY) {
                GalleryDropdownStage(
                    state = state,
                    rowContext = rowContext,
                    oemStyle = oemStyle,
                    motionEnabled = motionEnabled,
                    onRowTapped = onRowTapped,
                )
            } else {
                SimulatedHostLoginStage(
                    state = state,
                    rowContext = rowContext,
                    oemStyle = oemStyle,
                    motionEnabled = motionEnabled,
                    filledAccount = feedback?.filledAccount,
                    filledPassword = feedback?.filledPassword == true,
                    onRowTapped = onRowTapped,
                )
            }

            AnimatedVisibility(
                visible = feedback != null,
                enter = if (motionEnabled) {
                    fadeIn(motion.fastEffectsSpec()) + expandVertically(motion.fastSpatialSpec())
                } else {
                    fadeIn(snap())
                },
                exit = if (motionEnabled) {
                    fadeOut(motion.fastEffectsSpec()) + shrinkVertically(motion.fastSpatialSpec())
                } else {
                    fadeOut(snap())
                },
            ) {
                feedback?.let { activeFeedback ->
                    SampleFeedbackBanner(
                        feedback = activeFeedback,
                        onReset = { feedback = null },
                    )
                }
            }

            if (!state.compactChrome) {
                PreviewControlsDeck(
                    state = state,
                    oemStyle = oemStyle,
                    onSelectScenario = onSelectScenario,
                    onSelectWidthDp = onSelectWidthDp,
                    onSelectFontScale = onSelectFontScale,
                    onSelectLanguage = onSelectLanguage,
                    onToggleDark = onToggleDark,
                    onSelectOemStyle = onSelectOemStyle,
                )
            }

            Spacer(modifier = Modifier.height(8.dp))
        }

        activeSuggestionTarget?.let { targetSite ->
            AutofillPasswordSuggestionDialog(
                targetSite = targetSite,
                motionEnabled = motionEnabled,
                onDismiss = { activeSuggestionTarget = null },
                onSampleCopied = {
                    feedback = SampleTapFeedback(
                        filledAccount = null,
                        filledPassword = feedback?.filledPassword == true,
                        message = localizedContext.getString(R.string.autofill_dd_feedback_suggest_copied),
                        isActionEvent = false,
                    )
                },
                onSampleUsePassword = {
                    activeSuggestionTarget = null
                    feedback = SampleTapFeedback(
                        filledAccount = null,
                        filledPassword = true,
                        message = localizedContext.getString(R.string.autofill_dd_feedback_suggest_used),
                        isActionEvent = false,
                    )
                },
            )
        }
    }
}

@Composable
private fun StudioTopBar(
    dark: Boolean,
    onToggleDark: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("autofill_dd_top_bar"),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(3.dp),
        ) {
            Text(
                text = stringResource(R.string.autofill_dd_studio_title),
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.onBackground,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Surface(
                shape = RoundedCornerShape(999.dp),
                color = MaterialTheme.colorScheme.secondaryContainer,
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 9.dp, vertical = 3.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Shield,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSecondaryContainer,
                        modifier = Modifier.size(13.dp),
                    )
                    Text(
                        text = stringResource(R.string.autofill_dd_studio_badge),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSecondaryContainer,
                    )
                }
            }
        }

        IconButton(
            onClick = onToggleDark,
            modifier = Modifier.testTag("autofill_dd_toggle_dark"),
            colors = IconButtonDefaults.filledTonalIconButtonColors(
                containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                contentColor = MaterialTheme.colorScheme.onSurface,
            ),
        ) {
            Icon(
                imageVector = if (dark) Icons.Rounded.LightMode else Icons.Rounded.DarkMode,
                contentDescription = stringResource(
                    if (dark) R.string.autofill_dd_mode_light else R.string.autofill_dd_mode_dark,
                ),
            )
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun SimulatedHostLoginStage(
    state: AutofillPreviewLaunchConfig,
    rowContext: Context,
    oemStyle: OemPopupSurfaceStyle,
    motionEnabled: Boolean,
    filledAccount: String?,
    filledPassword: Boolean,
    onRowTapped: (AutofillDropdownRowSpec) -> Unit,
) {
    val rows = remember(state.scenario) { state.scenario.rows() }
    val isNewPasswordScenario = state.scenario == AutofillPreviewScenario.NEW_PASSWORD

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("autofill_dd_host_stage"),
        shape = RoundedCornerShape(24.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            // Host app header
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.weight(1f),
                ) {
                    Box(
                        modifier = Modifier
                            .size(34.dp)
                            .clip(RoundedCornerShape(11.dp))
                            .background(MaterialTheme.colorScheme.surfaceContainerHighest),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Key,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = state.scenario.hostAppTitle,
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            text = state.scenario.hostAppHandle,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }

                Surface(
                    shape = RoundedCornerShape(999.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                ) {
                    Text(
                        text = stringResource(
                            if (isNewPasswordScenario) {
                                R.string.autofill_dd_host_label_signup
                            } else {
                                R.string.autofill_dd_host_label
                            },
                        ),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp),
                    )
                }
            }

            if (isNewPasswordScenario) {
                // Prefilled synthetic account above the focused new-password field
                SimulatedInactiveAccountField(
                    value = "alex.chen@work.example",
                )
                SimulatedFocusedInputField(
                    value = if (filledPassword) "••••••••••••••••" else null,
                    placeholder = stringResource(R.string.autofill_dd_host_new_password_hint),
                    isPasswordField = true,
                )
            } else {
                // Focused host account field (anchor for Android's dropdown popup)
                SimulatedFocusedInputField(
                    value = filledAccount,
                    placeholder = stringResource(R.string.autofill_dd_host_account_hint),
                    isPasswordField = false,
                )
            }

            // Anchored simulated Android/OEM dropdown popup containing REAL RemoteViews rows
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Text(
                    text = stringResource(R.string.autofill_dd_popup_caption, state.widthDp),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.padding(start = 4.dp),
                )

                SystemAutofillPopupHost(
                    rows = rows,
                    rowContext = rowContext,
                    dark = state.dark,
                    fontScale = state.fontScale,
                    languageTag = state.language,
                    rtl = state.rtl,
                    targetWidthDp = state.widthDp.dp,
                    oemStyle = oemStyle,
                    motionEnabled = motionEnabled,
                    popupTag = "autofill_dd_popup_main",
                    onRowTapped = onRowTapped,
                )
            }

            if (!isNewPasswordScenario) {
                // Secondary password input field below to complete realistic host context
                SimulatedInactivePasswordField(
                    isFilled = filledPassword,
                    placeholder = stringResource(R.string.autofill_dd_host_password_hint),
                )
            }
        }
    }
}

@Composable
private fun SimulatedInactiveAccountField(
    value: String,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(MaterialTheme.colorScheme.surfaceContainer)
            .padding(horizontal = 12.dp, vertical = 11.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Icon(
            imageVector = Icons.Rounded.AlternateEmail,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.75f),
            modifier = Modifier.size(18.dp),
        )
        Text(
            text = value,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun SimulatedFocusedInputField(
    value: String?,
    placeholder: String,
    isPasswordField: Boolean = false,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.42f))
            .padding(horizontal = 12.dp, vertical = 11.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Icon(
            imageVector = if (isPasswordField) Icons.Rounded.Password else Icons.Rounded.AlternateEmail,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(18.dp),
        )
        Text(
            text = value ?: placeholder,
            style = MaterialTheme.typography.bodyMedium.copy(
                fontWeight = if (value != null) FontWeight.Medium else FontWeight.Normal,
            ),
            color = if (value != null) {
                MaterialTheme.colorScheme.onSurface
            } else {
                MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.78f)
            },
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        Box(
            modifier = Modifier
                .width(2.dp)
                .height(16.dp)
                .clip(CircleShape)
                .background(MaterialTheme.colorScheme.primary),
        )
    }
}

@Composable
private fun SimulatedInactivePasswordField(
    isFilled: Boolean,
    placeholder: String,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(MaterialTheme.colorScheme.surfaceContainer)
            .padding(horizontal = 12.dp, vertical = 11.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Icon(
            imageVector = Icons.Rounded.Password,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.75f),
            modifier = Modifier.size(18.dp),
        )
        Text(
            text = if (isFilled) "••••••••••••" else placeholder,
            style = MaterialTheme.typography.bodyMedium,
            color = if (isFilled) {
                MaterialTheme.colorScheme.onSurface
            } else {
                MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.65f)
            },
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun GalleryDropdownStage(
    state: AutofillPreviewLaunchConfig,
    rowContext: Context,
    oemStyle: OemPopupSurfaceStyle,
    motionEnabled: Boolean,
    onRowTapped: (AutofillDropdownRowSpec) -> Unit,
) {
    val sections = remember {
        listOf(
            Triple(
                R.string.autofill_dd_gallery_pair,
                "gallery_pair",
                AutofillPreviewScenario.QQ_PAIR.rows(),
            ),
            Triple(
                R.string.autofill_dd_gallery_single,
                "gallery_single",
                AutofillPreviewScenario.SINGLE.rows(),
            ),
            Triple(
                R.string.autofill_dd_gallery_action_only,
                "gallery_action",
                AutofillPreviewScenario.ACTION_ONLY.rows(),
            ),
            Triple(
                R.string.autofill_dd_gallery_locked,
                "gallery_locked",
                AutofillPreviewScenario.LOCKED.rows(),
            ),
        )
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("autofill_dd_gallery_stage"),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        sections.forEach { (titleRes, tag, rows) ->
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    text = "${stringResource(titleRes)} · ${state.widthDp}dp",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(start = 4.dp),
                )
                SystemAutofillPopupHost(
                    rows = rows,
                    rowContext = rowContext,
                    dark = state.dark,
                    fontScale = state.fontScale,
                    languageTag = state.language,
                    rtl = state.rtl,
                    targetWidthDp = state.widthDp.dp,
                    oemStyle = oemStyle,
                    motionEnabled = motionEnabled,
                    popupTag = "autofill_dd_popup_$tag",
                    onRowTapped = onRowTapped,
                )
            }
        }
    }
}

/**
 * Simulates Android's outer FillUi popup window and inflates each row via real RemoteViews.apply().
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun SystemAutofillPopupHost(
    rows: List<AutofillDropdownRowSpec>,
    rowContext: Context,
    dark: Boolean,
    fontScale: Float,
    languageTag: String,
    rtl: Boolean,
    targetWidthDp: Dp,
    oemStyle: OemPopupSurfaceStyle,
    motionEnabled: Boolean,
    popupTag: String,
    onRowTapped: (AutofillDropdownRowSpec) -> Unit,
) {
    val motion = LocalAutofillStudioMotion.current
    val popupSurfaceTarget = remember(dark, oemStyle) {
        when {
            dark && oemStyle == OemPopupSurfaceStyle.STANDARD -> Color(0xFF14161D)
            dark && oemStyle == OemPopupSurfaceStyle.ALTERNATE -> Color(0xFF07080C)
            !dark && oemStyle == OemPopupSurfaceStyle.STANDARD -> Color(0xFFFFFFFF)
            else -> Color(0xFFE6E8F2)
        }
    }
    val popupSurface by animateColorAsState(
        targetValue = popupSurfaceTarget,
        animationSpec = if (motionEnabled) motion.fastEffectsSpec() else snap(),
        label = "oemPopupSurface",
    )

    BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
        val clampedTarget = targetWidthDp.coerceAtMost(maxWidth)
        val animatedWidth by animateDpAsState(
            targetValue = clampedTarget,
            animationSpec = if (motionEnabled) motion.fastSpatialSpec() else snap(),
            label = "oemPopupWidth",
        )

        Surface(
            modifier = Modifier
                .width(animatedWidth)
                .testTag(popupTag),
            shape = RoundedCornerShape(24.dp),
            color = popupSurface,
            tonalElevation = 0.dp,
            shadowElevation = if (dark) 8.dp else 6.dp,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 3.dp),
            ) {
                rows.forEachIndexed { index, rowSpec ->
                    val position = AutofillRowGroupPosition.forIndex(index, rows.size)
                    InflatedRemoteViewsRow(
                        rowSpec = rowSpec,
                        position = position,
                        rowContext = rowContext,
                        dark = dark,
                        fontScale = fontScale,
                        languageTag = languageTag,
                        rtl = rtl,
                        onClick = { onRowTapped(rowSpec) },
                    )
                }
            }
        }
    }
}

private data class RemoteRowRenderKey(
    val spec: AutofillDropdownRowSpec,
    val position: AutofillRowGroupPosition,
    val dark: Boolean,
    val fontScale: Float,
    val languageTag: String,
    val rtl: Boolean,
)

@Composable
private fun InflatedRemoteViewsRow(
    rowSpec: AutofillDropdownRowSpec,
    position: AutofillRowGroupPosition,
    rowContext: Context,
    dark: Boolean,
    fontScale: Float,
    languageTag: String,
    rtl: Boolean,
    onClick: () -> Unit,
) {
    val renderKey = remember(rowSpec, position, dark, fontScale, languageTag, rtl) {
        RemoteRowRenderKey(
            spec = rowSpec,
            position = position,
            dark = dark,
            fontScale = fontScale,
            languageTag = languageTag,
            rtl = rtl,
        )
    }
    val clipShape = remember(position) {
        when (position) {
            AutofillRowGroupPosition.SINGLE -> RoundedCornerShape(20.dp)
            AutofillRowGroupPosition.TOP -> RoundedCornerShape(
                topStart = 20.dp,
                topEnd = 20.dp,
                bottomStart = 4.dp,
                bottomEnd = 4.dp,
            )
            AutofillRowGroupPosition.MIDDLE -> RoundedCornerShape(4.dp)
            AutofillRowGroupPosition.BOTTOM -> RoundedCornerShape(
                topStart = 4.dp,
                topEnd = 4.dp,
                bottomStart = 20.dp,
                bottomEnd = 20.dp,
            )
        }
    }

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .clip(clipShape)
            .clickable(onClick = onClick)
            .testTag("autofill_dd_row_${rowSpec.stableId}"),
    ) {
        AndroidView(
            modifier = Modifier.fillMaxWidth(),
            factory = { ctx ->
                FrameLayout(ctx).apply {
                    layoutParams = ViewGroup.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.WRAP_CONTENT,
                    )
                    clipChildren = false
                    clipToPadding = false
                }
            },
            update = { holder ->
                if (holder.tag == renderKey) return@AndroidView
                holder.tag = renderKey
                holder.removeAllViews()
                val remoteViews = AutofillDropdownRemoteViews.createRow(rowContext, rowSpec, position)
                val inflated = remoteViews.apply(rowContext, holder)
                inflated.layoutDirection = if (rtl) {
                    View.LAYOUT_DIRECTION_RTL
                } else {
                    View.LAYOUT_DIRECTION_LTR
                }
                holder.addView(
                    inflated,
                    FrameLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.WRAP_CONTENT,
                    ),
                )
            },
        )
    }
}

@Composable
private fun SampleFeedbackBanner(
    feedback: SampleTapFeedback,
    onReset: () -> Unit,
) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("autofill_dd_feedback_banner"),
        shape = RoundedCornerShape(18.dp),
        color = if (feedback.isActionEvent) {
            MaterialTheme.colorScheme.primaryContainer
        } else {
            MaterialTheme.colorScheme.tertiaryContainer
        },
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 12.dp, top = 8.dp, end = 6.dp, bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Icon(
                imageVector = if (feedback.isActionEvent) {
                    Icons.Rounded.Lock
                } else {
                    Icons.Rounded.CheckCircle
                },
                contentDescription = null,
                tint = if (feedback.isActionEvent) {
                    MaterialTheme.colorScheme.onPrimaryContainer
                } else {
                    MaterialTheme.colorScheme.onTertiaryContainer
                },
                modifier = Modifier.size(18.dp),
            )
            Text(
                text = feedback.message,
                style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Medium),
                color = if (feedback.isActionEvent) {
                    MaterialTheme.colorScheme.onPrimaryContainer
                } else {
                    MaterialTheme.colorScheme.onTertiaryContainer
                },
                modifier = Modifier.weight(1f),
            )
            TextButton(
                onClick = onReset,
                modifier = Modifier.testTag("autofill_dd_reset_button"),
            ) {
                Icon(
                    imageVector = Icons.Rounded.Refresh,
                    contentDescription = null,
                    modifier = Modifier.size(15.dp),
                )
                Spacer(modifier = Modifier.width(4.dp))
                Text(
                    text = stringResource(R.string.autofill_dd_reset_sample),
                    style = MaterialTheme.typography.labelMedium,
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun PreviewControlsDeck(
    state: AutofillPreviewLaunchConfig,
    oemStyle: OemPopupSurfaceStyle,
    onSelectScenario: (AutofillPreviewScenario) -> Unit,
    onSelectWidthDp: (Int) -> Unit,
    onSelectFontScale: (Float) -> Unit,
    onSelectLanguage: (String) -> Unit,
    onToggleDark: () -> Unit,
    onSelectOemStyle: (OemPopupSurfaceStyle) -> Unit,
) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("autofill_dd_controls_deck"),
        shape = RoundedCornerShape(24.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            // Scenario selector
            ControlSectionHeader(R.string.autofill_dd_section_scenario)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                AutofillPreviewScenario.entries.forEach { scenario ->
                    CompactReviewChip(
                        selected = state.scenario == scenario,
                        label = stringResource(scenario.chipLabelRes),
                        tag = "autofill_dd_scenario_${scenario.wireKey}",
                        onClick = { onSelectScenario(scenario) },
                    )
                }
            }

            // Constrained popup width selector
            ControlSectionHeader(R.string.autofill_dd_section_width)
            val widthChoices = remember(state.widthDp) {
                if (state.widthDp in WidthPresetsDp) {
                    WidthPresetsDp
                } else {
                    (WidthPresetsDp + state.widthDp).sorted()
                }
            }
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                widthChoices.forEach { width ->
                    CompactReviewChip(
                        selected = state.widthDp == width,
                        label = "${width}dp",
                        tag = "autofill_dd_width_$width",
                        onClick = { onSelectWidthDp(width) },
                    )
                }
            }

            // Theme, fontScale, language & OEM popup surface
            ControlSectionHeader(R.string.autofill_dd_section_display)
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                CompactReviewChip(
                    selected = !state.dark,
                    label = stringResource(R.string.autofill_dd_mode_light),
                    tag = "autofill_dd_mode_light",
                    onClick = { if (state.dark) onToggleDark() },
                )
                CompactReviewChip(
                    selected = state.dark,
                    label = stringResource(R.string.autofill_dd_mode_dark),
                    tag = "autofill_dd_mode_dark",
                    onClick = { if (!state.dark) onToggleDark() },
                )
                FontScalePresets.forEach { scale ->
                    val isSelected = kotlin.math.abs(state.fontScale - scale) < 0.05f
                    CompactReviewChip(
                        selected = isSelected,
                        label = "${scale}x",
                        tag = "autofill_dd_font_${(scale * 10).toInt()}",
                        onClick = { onSelectFontScale(scale) },
                    )
                }
                CompactReviewChip(
                    selected = !state.language.startsWith("en", ignoreCase = true),
                    label = "中文",
                    tag = "autofill_dd_lang_zh",
                    onClick = { onSelectLanguage("zh") },
                )
                CompactReviewChip(
                    selected = state.language.startsWith("en", ignoreCase = true),
                    label = "EN",
                    tag = "autofill_dd_lang_en",
                    onClick = { onSelectLanguage("en") },
                )
                CompactReviewChip(
                    selected = oemStyle == OemPopupSurfaceStyle.ALTERNATE,
                    label = stringResource(
                        if (oemStyle == OemPopupSurfaceStyle.ALTERNATE) {
                            R.string.autofill_dd_oem_high_contrast
                        } else {
                            R.string.autofill_dd_oem_standard
                        },
                    ),
                    tag = "autofill_dd_oem_toggle",
                    onClick = {
                        onSelectOemStyle(
                            if (oemStyle == OemPopupSurfaceStyle.STANDARD) {
                                OemPopupSurfaceStyle.ALTERNATE
                            } else {
                                OemPopupSurfaceStyle.STANDARD
                            },
                        )
                    },
                )
            }
        }
    }
}

@Composable
private fun ControlSectionHeader(@StringRes titleRes: Int) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Icon(
            imageVector = Icons.Rounded.Tune,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(14.dp),
        )
        Text(
            text = stringResource(titleRes),
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun CompactReviewChip(
    selected: Boolean,
    label: String,
    tag: String,
    onClick: () -> Unit,
) {
    FilterChip(
        selected = selected,
        onClick = onClick,
        modifier = Modifier.testTag(tag),
        shape = RoundedCornerShape(12.dp),
        border = null,
        label = {
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                maxLines = 1,
            )
        },
        colors = FilterChipDefaults.filterChipColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
            labelColor = MaterialTheme.colorScheme.onSurfaceVariant,
            selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
            selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer,
        ),
    )
}
