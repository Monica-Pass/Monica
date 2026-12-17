@file:OptIn(ExperimentalMaterial3ExpressiveApi::class)

package takagi.ru.monica.steam.ui

import androidx.compose.animation.*
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.*
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.annotation.StringRes
import takagi.ru.monica.R
import takagi.ru.monica.ui.components.localExpressiveMotionEnabled
import takagi.ru.monica.ui.accountsync.ApprovalMorphingBadge
import takagi.ru.monica.ui.accountsync.ApprovalSteamIcon
import takagi.ru.monica.ui.accountsync.LocalApprovalMotion
import takagi.ru.monica.ui.animation.AnimationUtils
import takagi.ru.monica.ui.components.LocalExpansionAnimationsEnabled
import takagi.ru.monica.ui.components.animateMonicaContentSize

internal enum class SteamPage { LOGIN, QR, RISK, SECRET, TRANSFER, VERIFY }

internal class SteamStep(
    val page: SteamPage,
    @StringRes val title: Int,
    @StringRes val primary: Int?,
    val ready: Boolean,
    val onPrimary: () -> Unit,
    val onSecondary: () -> Unit,
    val active: Boolean = ready,
    val content: @Composable () -> Unit,
)

@Composable
internal fun SteamStepsDialog(
    step: SteamStep,
    onDismiss: () -> Unit,
    onHelp: (() -> Unit)? = null,
) {
    val motionEnabled = localExpressiveMotionEnabled()
    val dismiss by rememberUpdatedState(onDismiss)
    val motion = LocalApprovalMotion.current
    val progress = remember { Animatable(if (motionEnabled) 0f else 1f) }
    LaunchedEffect(motionEnabled) {
        if (motionEnabled) progress.animateTo(1f, motion.defaultSpatialSpec()) else progress.snapTo(1f)
    }
    val density = LocalDensity.current
    val config = LocalConfiguration.current
    val resources = LocalResources.current
    val direction = LocalLayoutDirection.current
    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(
        usePlatformDefaultWidth = false, decorFitsSystemWindows = false,
    )) {
        CompositionLocalProvider(
            LocalDensity provides density, LocalConfiguration provides config,
            LocalLayoutDirection provides direction, LocalResources provides resources,
            LocalExpansionAnimationsEnabled provides motionEnabled,
        ) {
            Box(
                Modifier.fillMaxSize()
                    .pointerInput(Unit) { detectTapGestures { dismiss() } }
                    .safeDrawingPadding().padding(horizontal = 18.dp, vertical = 12.dp),
                contentAlignment = Alignment.Center,
            ) {
                Surface(
                    modifier = Modifier.widthIn(max = 380.dp).fillMaxWidth().testTag("steam_steps")
                        .pointerInput(Unit) { detectTapGestures { } }
                        .graphicsLayer {
                            val p = progress.value
                            scaleX = .92f + .08f * p
                            scaleY = scaleX
                            translationY = (1f - p) * 16.dp.toPx()
                            alpha = (p * 1.5f).coerceIn(0f, 1f)
                        },
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    shape = RoundedCornerShape(30.dp), shadowElevation = 8.dp,
                ) {
                    val scroll = rememberScrollState()
                    val focus = LocalFocusManager.current
                    LaunchedEffect(step.page) {
                        focus.clearFocus()
                        scroll.scrollTo(0)
                    }
                    Column(
                        Modifier.fillMaxWidth().verticalScroll(scroll).padding(16.dp)
                            .testTag("step_${step.page}"),
                        verticalArrangement = Arrangement.spacedBy(14.dp),
                    ) {
                        SteamStepHeading(step, motionEnabled, onHelp)
                        SteamStepBody(step, motionEnabled)
                        SteamStepActions(step, motionEnabled)
                    }
                }
            }
        }
    }
}

@Composable
private fun SteamStepBody(step: SteamStep, motionEnabled: Boolean) {
    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    AnimatedContent(
        targetState = step,
        contentKey = { it.page },
        modifier = Modifier.fillMaxWidth().clipToBounds(),
        transitionSpec = {
            val returning = initialState.page == SteamPage.RISK && targetState.page != SteamPage.SECRET
            val direction = if (returning xor rtl) -1 else 1
            val slide = spring<androidx.compose.ui.unit.IntOffset>(
                stiffness = androidx.compose.animation.core.Spring.StiffnessMediumLow,
            )
            if (motionEnabled && initialState.page != targetState.page) {
                (slideInHorizontally(slide) { direction * it } togetherWith
                    slideOutHorizontally(slide) { -direction * it })
                    .using(SizeTransform { _, _ -> AnimationUtils.expansionSizeSpec })
            } else (EnterTransition.None togetherWith ExitTransition.None).using(null)
        },
        label = "Steam body",
    ) { shown ->
        shown.content()
    }
}

@Composable
private fun SteamStepHeading(step: SteamStep, motionEnabled: Boolean, onHelp: (() -> Unit)?) {
    val colors = MaterialTheme.colorScheme
    val icon = when (step.page) {
        SteamPage.LOGIN -> ApprovalSteamIcon
        SteamPage.QR -> Icons.Rounded.QrCode2
        SteamPage.RISK -> Icons.Rounded.GppMaybe
        SteamPage.SECRET -> Icons.Rounded.Key
        SteamPage.TRANSFER, SteamPage.VERIFY -> Icons.Rounded.VerifiedUser
    }
    val risk = step.page == SteamPage.RISK
    Row(Modifier.fillMaxWidth().animateMonicaContentSize().heightIn(min = 48.dp), verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        ApprovalMorphingBadge(
            icon = icon, active = step.active,
            inactivePolygon = MaterialShapes.Cookie9Sided, activePolygon = MaterialShapes.Sunny,
            activeContainer = if (risk) colors.errorContainer else colors.primary,
            activeContent = if (risk) colors.onErrorContainer else colors.onPrimary,
            inactiveContainer = colors.primary, inactiveContent = colors.onPrimary,
        )
        AnimatedContent(
            targetState = step.title,
            modifier = Modifier.weight(1f).clipToBounds().semantics { heading() },
            transitionSpec = {
                if (motionEnabled) {
                    (slideInVertically { it } togetherWith slideOutVertically { -it }).using(null)
                } else (EnterTransition.None togetherWith ExitTransition.None).using(null)
            }, label = "Steam heading",
        ) { title ->
            Text(stringResource(title), style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
        }
        if (onHelp != null) SteamRiskButton(onHelp)
    }
}

@Composable
private fun SteamStepActions(step: SteamStep, motionEnabled: Boolean) {
    val risk = step.page == SteamPage.RISK
    val secondary = if (risk) R.string.steam_key_only_import_button else R.string.cancel
    val padding = PaddingValues(horizontal = 10.dp, vertical = 10.dp)
    val shapes = if (motionEnabled) ButtonDefaults.shapes() else ButtonDefaults.shapes(
        shape = ButtonDefaults.shape, pressedShape = ButtonDefaults.shape,
    )
    val actions: @Composable (Modifier, Modifier) -> Unit = { left, right ->
        FilledTonalButton(onClick = step.onSecondary, shapes = shapes, contentPadding = padding,
            modifier = left.heightIn(min = 48.dp).testTag("step_secondary")) {
            Text(stringResource(secondary), textAlign = TextAlign.Center)
        }
        if (step.primary != null) Button(onClick = step.onPrimary, enabled = step.ready, shapes = shapes, contentPadding = padding,
            modifier = right.heightIn(min = 48.dp).testTag("step_primary")) {
            Text(stringResource(step.primary), textAlign = TextAlign.Center)
        }
    }
    if (step.primary == null || LocalDensity.current.fontScale > 1.25f) {
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            actions(Modifier.fillMaxWidth(), Modifier.fillMaxWidth())
        }
    } else {
        Row(Modifier.fillMaxWidth().animateMonicaContentSize(), horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically) {
            val split by animateFloatAsState(
                targetValue = if (risk) .60f else 1f / 2.55f,
                animationSpec = if (motionEnabled) AnimationUtils.expansionRotationSpec else snap(),
                label = "Steam action split",
            )
            actions(Modifier.weight(split), Modifier.weight(1f - split))
        }
    }
}
