@file:OptIn(ExperimentalMaterial3ExpressiveApi::class)

package design.monica.details.steamdesign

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
import takagi.ru.monica.ui.animation.AnimationUtils
import takagi.ru.monica.ui.components.LocalExpansionAnimationsEnabled
import takagi.ru.monica.ui.components.animateMonicaContentSize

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
            LocalExpansionAnimationsEnabled provides motionEnabled,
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
                    val scroll = rememberScrollState()
                    LaunchedEffect(current.page) { scroll.scrollTo(0) }
                    Column(
                        Modifier.fillMaxWidth().verticalScroll(scroll).padding(16.dp)
                            .testTag("step_${current.page}"),
                        verticalArrangement = Arrangement.spacedBy(14.dp),
                    ) {
                        SteamStepHeading(current, motionEnabled) {
                            if (!closing) {
                                previous = current
                                current = Step("risk")
                            }
                        }
                        SteamStepBody(current, motionEnabled) { shown, key ->
                            if (shown == current && !closing) current = current.toggle(key)
                        }
                        SteamStepActions(current, motionEnabled, onSecondary = {
                            if (!closing && current.page == "risk") {
                                previous = null
                                current = Step("secret")
                            } else back()
                        }) {
                            if (!closing) when (current.page) {
                                "risk" -> back()
                                "login" -> current = Step("transfer")
                                "qr" -> current = if (current.qrReady) Step("transfer") else current.toggle("qr")
                                else -> closing = true
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SteamStepBody(step: Step, motionEnabled: Boolean, onToggle: (Step, String) -> Unit) {
    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    AnimatedContent(
        targetState = step,
        contentKey = { it.page },
        modifier = Modifier.fillMaxWidth().clipToBounds(),
        transitionSpec = {
            val returning = initialState.page == "risk" && targetState.page != "secret"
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
        SteamStepContent(shown.page, shown.filled, motionEnabled) { onToggle(shown, it) }
    }
}

@Composable
private fun SteamStepHeading(step: Step, motionEnabled: Boolean, onHelp: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    val (label, icon) = when (step.page) {
        "login" -> R.string.steam_step_login to ApprovalSteamIcon
        "qr" -> R.string.steam_step_qr to Icons.Rounded.QrCode2
        "risk" -> R.string.steam_step_risk to Icons.Rounded.GppMaybe
        "secret" -> R.string.steam_step_secret to Icons.Rounded.Key
        else -> R.string.steam_step_transfer to Icons.Rounded.VerifiedUser
    }
    val risk = step.page == "risk"
    Row(Modifier.fillMaxWidth().animateMonicaContentSize().heightIn(min = 48.dp), verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        ApprovalMorphingBadge(
            icon = icon, active = risk || step.qrReady || (step.ready && step.page != "qr"),
            inactivePolygon = MaterialShapes.Cookie9Sided, activePolygon = MaterialShapes.Sunny,
            activeContainer = if (risk) colors.errorContainer else colors.primary,
            activeContent = if (risk) colors.onErrorContainer else colors.onPrimary,
            inactiveContainer = colors.primary, inactiveContent = colors.onPrimary,
        )
        AnimatedContent(
            targetState = label,
            modifier = Modifier.weight(1f).clipToBounds().semantics { heading() },
            transitionSpec = {
                if (motionEnabled) {
                    (slideInVertically { it } togetherWith slideOutVertically { -it }).using(null)
                } else (EnterTransition.None togetherWith ExitTransition.None).using(null)
            }, label = "Steam heading",
        ) { title ->
            Text(stringResource(title), style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
        }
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
