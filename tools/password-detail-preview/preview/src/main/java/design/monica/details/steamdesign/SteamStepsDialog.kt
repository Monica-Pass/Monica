@file:OptIn(ExperimentalMaterial3ExpressiveApi::class)

package design.monica.details.steamdesign

import androidx.compose.animation.*
import androidx.compose.animation.core.Animatable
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
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.*
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.testTagsAsResourceId
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import design.monica.details.R
import design.monica.details.approvaldesign.ApprovalMorphingBadge
import design.monica.details.approvaldesign.ApprovalSteamIcon
import design.monica.details.approvaldesign.LocalApprovalMotion

// Synthetic field flags only. No credential input, scanning, or account operations.
private data class Step(val page: String, val filled: Set<String> = emptySet()) {
    val qrReady get() = page == "qr" && "qr" in filled
    val ready get() = when (page) {
        "login" -> "account" in filled && "password" in filled
        "secret" -> "account" in filled && "key" in filled
        else -> true
    }

    fun toggle(key: String): Step {
        val group = if (key == "pick") setOf("account", "password") else setOf(key)
        return copy(filled = if (filled.containsAll(group)) filled - group else filled + group)
    }
}

@Composable
internal fun SteamStepsDialog(initial: String, motionEnabled: Boolean, onDismiss: () -> Unit) {
    var current by remember { mutableStateOf(Step(initial)) }
    var previous by remember { mutableStateOf<Step?>(null) }
    var closing by remember { mutableStateOf(false) }
    fun back() {
        if (closing) return
        val returnTo = previous
        if (current.page == "risk" && returnTo != null) {
            current = returnTo
            previous = null
        } else closing = true
    }
    val motion = LocalApprovalMotion.current
    val progress = remember { Animatable(if (motionEnabled) 0f else 1f) }
    LaunchedEffect(closing) {
        if (motionEnabled) {
            if (closing) progress.animateTo(0f, motion.fastEffectsSpec())
            else progress.animateTo(1f, motion.defaultSpatialSpec())
        }
        if (closing) onDismiss()
    }
    val density = LocalDensity.current
    val config = LocalConfiguration.current
    val resources = LocalResources.current
    val direction = LocalLayoutDirection.current
    Dialog(onDismissRequest = ::back, properties = DialogProperties(
        usePlatformDefaultWidth = false, decorFitsSystemWindows = false,
    )) {
        CompositionLocalProvider(
            LocalDensity provides density, LocalConfiguration provides config,
            LocalLayoutDirection provides direction, LocalResources provides resources,
        ) {
            Box(
                Modifier.fillMaxSize().semantics { testTagsAsResourceId = true }
                    .pointerInput(Unit) { detectTapGestures { back() } }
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
                    // The surface follows one measured height, including large text and QR expansion.
                    AnimatedContent(
                        modifier = if (motionEnabled) Modifier.animateContentSize(
                            motion.defaultSpatialSpec(), alignment = Alignment.TopCenter,
                        ) else Modifier,
                        targetState = current,
                        contentKey = { it.page },
                        transitionSpec = {
                            if (!motionEnabled) {
                                (EnterTransition.None togetherWith ExitTransition.None).using(null)
                            } else {
                                val returning = initialState.page == "risk" && targetState.page != "secret"
                                val sign = if (returning xor (direction == LayoutDirection.Rtl)) -1 else 1
                                ((slideInHorizontally(motion.defaultSpatialSpec()) { it * sign / 6 } +
                                    fadeIn(motion.fastEffectsSpec())) togetherWith
                                    (slideOutHorizontally(motion.fastSpatialSpec()) { -it * sign / 6 } +
                                        fadeOut(motion.fastEffectsSpec()))).using(null)
                            }
                        }, label = "Steam step",
                    ) { shown ->
                        Column(
                            Modifier.fillMaxWidth().verticalScroll(rememberScrollState())
                                .padding(16.dp).testTag("step_${shown.page}"),
                            verticalArrangement = Arrangement.spacedBy(14.dp),
                        ) {
                            SteamStepHeading(shown) {
                                if (shown == current && !closing) {
                                    previous = current
                                    current = Step("risk")
                                }
                            }
                            SteamStepContent(shown.page, shown.filled, motionEnabled) { key ->
                                if (shown == current && !closing) current = current.toggle(key)
                            }
                            SteamStepActions(shown, motionEnabled, onSecondary = {
                                if (shown == current && !closing) {
                                    if (shown.page == "risk") {
                                        previous = null
                                        current = Step("secret")
                                    } else back()
                                }
                            }) {
                                if (shown == current && !closing) when (shown.page) {
                                    "risk" -> back()
                                    "login" -> current = Step("transfer")
                                    "qr" -> current = if (shown.qrReady) Step("transfer") else shown.toggle("qr")
                                    else -> closing = true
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
private fun SteamStepHeading(step: Step, onHelp: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    val (label, icon) = when (step.page) {
        "login" -> R.string.steam_step_login to ApprovalSteamIcon
        "qr" -> R.string.steam_step_qr to Icons.Rounded.QrCode2
        "risk" -> R.string.steam_step_risk to Icons.Rounded.GppMaybe
        "secret" -> R.string.steam_step_secret to Icons.Rounded.Key
        else -> R.string.steam_step_transfer to Icons.Rounded.VerifiedUser
    }
    val risk = step.page == "risk"
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        ApprovalMorphingBadge(
            icon = icon, active = risk || step.qrReady || (step.ready && step.page != "qr"),
            inactivePolygon = MaterialShapes.Cookie9Sided, activePolygon = MaterialShapes.Sunny,
            activeContainer = if (risk) colors.errorContainer else colors.primary,
            activeContent = if (risk) colors.onErrorContainer else colors.onPrimary,
            inactiveContainer = colors.primary, inactiveContent = colors.onPrimary,
        )
        Text(stringResource(label), Modifier.weight(1f).semantics { heading() },
            style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
        if (step.page == "login" || step.page == "qr") {
            FilledTonalIconButton(onClick = onHelp, modifier = Modifier.testTag("step_help")) {
                Icon(Icons.Rounded.HelpOutline, stringResource(R.string.steam_step_risk))
            }
        }
    }
}

@Composable
private fun SteamStepActions(step: Step, motionEnabled: Boolean, onSecondary: () -> Unit, onPrimary: () -> Unit) {
    val risk = step.page == "risk"
    val primary = when (step.page) {
        "login" -> R.string.steam_step_signin
        "qr" -> if (step.qrReady) R.string.steam_step_next else R.string.steam_step_generate
        "secret" -> R.string.steam_step_local
        "risk" -> R.string.steam_step_ok
        else -> R.string.steam_step_confirm
    }
    val secondary = if (risk) R.string.steam_step_local else R.string.steam_add_cancel
    val padding = PaddingValues(horizontal = 10.dp, vertical = 10.dp)
    val shapes = if (motionEnabled) ButtonDefaults.shapes() else ButtonDefaults.shapes(
        shape = ButtonDefaults.shape, pressedShape = ButtonDefaults.shape,
    )
    val actions: @Composable (Modifier, Modifier) -> Unit = { left, right ->
        FilledTonalButton(onClick = onSecondary, shapes = shapes, contentPadding = padding,
            modifier = left.heightIn(min = 48.dp).testTag("step_secondary")) {
            Text(stringResource(secondary), textAlign = TextAlign.Center)
        }
        Button(onClick = onPrimary, enabled = step.ready, shapes = shapes, contentPadding = padding,
            modifier = right.heightIn(min = 48.dp).testTag("step_primary")) {
            Text(stringResource(primary), textAlign = TextAlign.Center)
        }
    }
    if (LocalDensity.current.fontScale > 1.25f) {
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            actions(Modifier.fillMaxWidth(), Modifier.fillMaxWidth())
        }
    } else {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically) {
            actions(Modifier.weight(if (risk) 1.5f else 1f), Modifier.weight(if (risk) 1f else 1.55f))
        }
    }
}
