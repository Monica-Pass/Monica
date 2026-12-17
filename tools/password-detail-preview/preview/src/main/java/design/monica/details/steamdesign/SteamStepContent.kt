package design.monica.details.steamdesign

import androidx.annotation.StringRes
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Badge
import androidx.compose.material.icons.rounded.Block
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.QrCode2
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.material.icons.rounded.VerifiedUser
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MotionScheme
import androidx.compose.material3.Text
import androidx.compose.material3.ripple
import androidx.compose.material3.toPath
import androidx.compose.material3.toShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.center
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Matrix
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.graphics.shapes.Morph
import androidx.graphics.shapes.RoundedPolygon
import design.monica.details.R
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private const val MASKED_PASSWORD_DOTS = "••••••••••••"
private const val MASKED_SECRET_KEY_DOTS = "•••• •••• ••••"

private enum class ConnectedSlot {
    SINGLE,
    TOP,
    MIDDLE,
    BOTTOM,
}

private data class DemoFieldSpec(
    val key: String,
    @StringRes val labelRes: Int,
    @StringRes val demoValueRes: Int?,
    val maskedDots: String?,
    val icon: ImageVector,
    val restPolygon: RoundedPolygon,
    val activePolygon: RoundedPolygon,
    val slot: ConnectedSlot,
)

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun SteamStepContent(
    step: String,
    filled: Set<String>,
    motionEnabled: Boolean,
    onToggle: (String) -> Unit,
) {
    val motion = remember { MotionScheme.expressive() }
    val compact = LocalDensity.current.fontScale >= 1.45f

    when (step) {
        "login" -> SteamLoginStep(filled, compact, motionEnabled, motion, onToggle)
        "qr" -> SteamQrStep(qrReady = "qr" in filled, compact = compact, motionEnabled = motionEnabled, motion = motion, onToggle = onToggle)
        "risk" -> SteamRiskStep(compact, motionEnabled, motion)
        "secret" -> SteamSecretStep(filled, compact, motionEnabled, motion, onToggle)
        "transfer" -> SteamTransferStep(compact, motionEnabled, motion)
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun SteamLoginStep(
    filled: Set<String>,
    compact: Boolean,
    motionEnabled: Boolean,
    motion: MotionScheme,
    onToggle: (String) -> Unit,
) {
    val fields = remember {
        listOf(
            DemoFieldSpec(
                key = "account",
                labelRes = R.string.steam_step_account,
                demoValueRes = R.string.steam_step_demo_account,
                maskedDots = null,
                icon = Icons.Rounded.Person,
                restPolygon = MaterialShapes.Cookie7Sided,
                activePolygon = MaterialShapes.SoftBurst,
                slot = ConnectedSlot.TOP,
            ),
            DemoFieldSpec(
                key = "password",
                labelRes = R.string.steam_step_password,
                demoValueRes = null,
                maskedDots = MASKED_PASSWORD_DOTS,
                icon = Icons.Rounded.Lock,
                restPolygon = MaterialShapes.Clover4Leaf,
                activePolygon = MaterialShapes.Cookie6Sided,
                slot = ConnectedSlot.MIDDLE,
            ),
            DemoFieldSpec(
                key = "note",
                labelRes = R.string.steam_step_note,
                demoValueRes = R.string.steam_step_demo_note,
                maskedDots = null,
                icon = Icons.Rounded.Description,
                restPolygon = MaterialShapes.Cookie6Sided,
                activePolygon = MaterialShapes.Sunny,
                slot = ConnectedSlot.BOTTOM,
            ),
        )
    }
    val picked = "pick" in filled || ("account" in filled && "password" in filled)

    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(if (compact) 8.dp else 10.dp),
    ) {
        PickPasswordTile(
            picked = picked,
            compact = compact,
            motionEnabled = motionEnabled,
            motion = motion,
            onClick = { onToggle("pick") },
        )
        DemoFieldGroup(
            fields = fields,
            filled = filled,
            compact = compact,
            motionEnabled = motionEnabled,
            motion = motion,
            onToggle = onToggle,
        )
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun SteamQrStep(
    qrReady: Boolean,
    compact: Boolean,
    motionEnabled: Boolean,
    motion: MotionScheme,
    onToggle: (String) -> Unit,
) {
    val colorScheme = MaterialTheme.colorScheme
    val baseColor = stepCardBaseColor()
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val cornerSpec = if (motionEnabled) motion.fastSpatialSpec<Dp>() else snap()
    val floatSpec = if (motionEnabled) motion.fastSpatialSpec<Float>() else snap()

    val stageScale by animateFloatAsState(
        targetValue = if (pressed && motionEnabled) 0.985f else 1f,
        animationSpec = floatSpec,
        label = "steamQrStageScale",
    )
    val topRadius by animateDpAsState(
        targetValue = if (pressed && motionEnabled) 16.dp else if (compact) 20.dp else 24.dp,
        animationSpec = cornerSpec,
        label = "steamQrTopRadius",
    )
    val bottomRadius by animateDpAsState(
        targetValue = when {
            pressed && motionEnabled -> 14.dp
            qrReady -> 6.dp
            compact -> 20.dp
            else -> 24.dp
        },
        animationSpec = cornerSpec,
        label = "steamQrBottomRadius",
    )

    val morphProgress = remember { Animatable(if (qrReady || !motionEnabled) 1f else 0f) }
    val badgeAngle = remember { Animatable(0f) }
    LaunchedEffect(qrReady, motionEnabled) {
        val targetMorph = if (qrReady) 1f else 0f
        if (motionEnabled) {
            launch { morphProgress.animateTo(targetMorph, motion.defaultSpatialSpec()) }
            launch {
                if (qrReady) {
                    badgeAngle.snapTo(-16f)
                    badgeAngle.animateTo(0f, motion.defaultSpatialSpec())
                } else {
                    badgeAngle.animateTo(0f, motion.fastSpatialSpec())
                }
            }
        } else {
            morphProgress.snapTo(targetMorph)
            badgeAngle.snapTo(0f)
        }
    }

    val stageMorph = remember { Morph(MaterialShapes.Circle, MaterialShapes.Cookie9Sided) }
    val stageShape = RoundedCornerShape(
        topStart = topRadius,
        topEnd = topRadius,
        bottomStart = bottomRadius,
        bottomEnd = bottomRadius,
    )

    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(3.dp),
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .graphicsLayer {
                    scaleX = stageScale
                    scaleY = stageScale
                }
                .clip(stageShape)
                .background(baseColor)
                .testTag("field_qr")
                .clickable(
                    interactionSource = interactionSource,
                    indication = ripple(bounded = true, color = colorScheme.primary),
                    role = Role.Button,
                    onClick = { onToggle("qr") },
                ),
        ) {
            if (qrReady) {
                val badgeSize = if (compact) 96.dp else 112.dp
                val innerFrameSize = if (compact) 56.dp else 66.dp
                val innerFrameColor = if (colorScheme.surface.luminance() > 0.5f) {
                    colorScheme.surfaceContainerLowest
                } else {
                    colorScheme.surfaceContainer
                }
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(
                            horizontal = if (compact) 14.dp else 18.dp,
                            vertical = if (compact) 14.dp else 18.dp,
                        ),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .size(badgeSize)
                            .graphicsLayer {
                                val angle = badgeAngle.value
                                rotationZ = angle
                                shape = StepMorphShape(stageMorph, morphProgress.value)
                                clip = true
                            }
                            .background(colorScheme.primaryContainer),
                        contentAlignment = Alignment.Center,
                    ) {
                        Box(
                            modifier = Modifier
                                .size(innerFrameSize)
                                .graphicsLayer { rotationZ = -badgeAngle.value }
                                .clip(RoundedCornerShape(18.dp))
                                .background(innerFrameColor),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.QrCode2,
                                contentDescription = null,
                                tint = colorScheme.primary,
                                modifier = Modifier.size(if (compact) 34.dp else 40.dp),
                            )
                        }
                    }

                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(14.dp))
                            .background(colorScheme.secondaryContainer)
                            .padding(horizontal = 12.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Info,
                            contentDescription = null,
                            tint = colorScheme.onSecondaryContainer,
                            modifier = Modifier.size(16.dp),
                        )
                        Text(
                            text = stringResource(R.string.steam_step_qr_demo),
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = colorScheme.onSecondaryContainer,
                            textAlign = TextAlign.Center,
                            softWrap = true,
                            maxLines = Int.MAX_VALUE,
                            overflow = TextOverflow.Clip,
                            modifier = Modifier.weight(1f, fill = false),
                        )
                    }
                }
            } else {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(
                            horizontal = if (compact) 12.dp else 14.dp,
                            vertical = if (compact) 12.dp else 14.dp,
                        ),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(if (compact) 10.dp else 13.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .size(if (compact) 38.dp else 44.dp)
                            .clip(MaterialShapes.Cookie6Sided.toShape())
                            .background(colorScheme.primaryContainer),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.QrCode2,
                            contentDescription = null,
                            tint = colorScheme.onPrimaryContainer,
                            modifier = Modifier.size(if (compact) 20.dp else 22.dp),
                        )
                    }
                    Text(
                        text = stringResource(R.string.steam_step_qr_intro),
                        style = MaterialTheme.typography.bodyMedium,
                        color = colorScheme.onSurface,
                        softWrap = true,
                        maxLines = Int.MAX_VALUE,
                        overflow = TextOverflow.Clip,
                        modifier = Modifier.weight(1f),
                    )
                }
            }
        }

        if (qrReady) {
            StepNoticeTile(
                text = stringResource(R.string.steam_step_qr_intro),
                icon = Icons.Rounded.QrCode2,
                polygon = MaterialShapes.Cookie6Sided,
                containerColor = baseColor,
                textColor = colorScheme.onSurfaceVariant,
                badgeContainer = colorScheme.primaryContainer,
                badgeContent = colorScheme.onPrimaryContainer,
                slot = ConnectedSlot.BOTTOM,
                compact = compact,
                staggerIndex = 0,
                motionEnabled = motionEnabled,
                motion = motion,
                smallText = true,
            )
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun SteamRiskStep(
    compact: Boolean,
    motionEnabled: Boolean,
    motion: MotionScheme,
) {
    val colorScheme = MaterialTheme.colorScheme
    val baseColor = stepCardBaseColor()

    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(3.dp),
    ) {
        StepNoticeTile(
            text = stringResource(R.string.steam_step_risk_intro),
            icon = Icons.Rounded.WarningAmber,
            polygon = MaterialShapes.SoftBurst,
            containerColor = colorScheme.errorContainer,
            textColor = colorScheme.onErrorContainer,
            badgeContainer = colorScheme.error,
            badgeContent = colorScheme.onError,
            slot = ConnectedSlot.TOP,
            compact = compact,
            staggerIndex = 0,
            motionEnabled = motionEnabled,
            motion = motion,
            emphasized = true,
        )
        StepNoticeTile(
            text = stringResource(R.string.steam_step_risk_caution),
            icon = Icons.Rounded.VerifiedUser,
            polygon = MaterialShapes.Clover4Leaf,
            containerColor = baseColor,
            textColor = colorScheme.onSurface,
            badgeContainer = colorScheme.tertiaryContainer,
            badgeContent = colorScheme.onTertiaryContainer,
            slot = ConnectedSlot.MIDDLE,
            compact = compact,
            staggerIndex = 1,
            motionEnabled = motionEnabled,
            motion = motion,
        )
        StepNoticeTile(
            text = stringResource(R.string.steam_step_risk_alternative),
            icon = Icons.Rounded.Key,
            polygon = MaterialShapes.Cookie6Sided,
            containerColor = colorScheme.secondaryContainer,
            textColor = colorScheme.onSecondaryContainer,
            badgeContainer = colorScheme.secondary,
            badgeContent = colorScheme.onSecondary,
            slot = ConnectedSlot.BOTTOM,
            compact = compact,
            staggerIndex = 2,
            motionEnabled = motionEnabled,
            motion = motion,
            emphasized = true,
        )
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun SteamSecretStep(
    filled: Set<String>,
    compact: Boolean,
    motionEnabled: Boolean,
    motion: MotionScheme,
    onToggle: (String) -> Unit,
) {
    val colorScheme = MaterialTheme.colorScheme
    val baseColor = stepCardBaseColor()
    val fields = remember {
        listOf(
            DemoFieldSpec(
                key = "note",
                labelRes = R.string.steam_step_note,
                demoValueRes = R.string.steam_step_demo_note,
                maskedDots = null,
                icon = Icons.Rounded.Description,
                restPolygon = MaterialShapes.Cookie6Sided,
                activePolygon = MaterialShapes.Sunny,
                slot = ConnectedSlot.TOP,
            ),
            DemoFieldSpec(
                key = "account",
                labelRes = R.string.steam_step_account,
                demoValueRes = R.string.steam_step_demo_account,
                maskedDots = null,
                icon = Icons.Rounded.Person,
                restPolygon = MaterialShapes.Cookie7Sided,
                activePolygon = MaterialShapes.SoftBurst,
                slot = ConnectedSlot.MIDDLE,
            ),
            DemoFieldSpec(
                key = "key",
                labelRes = R.string.steam_step_key,
                demoValueRes = null,
                maskedDots = MASKED_SECRET_KEY_DOTS,
                icon = Icons.Rounded.Key,
                restPolygon = MaterialShapes.Clover4Leaf,
                activePolygon = MaterialShapes.Cookie9Sided,
                slot = ConnectedSlot.BOTTOM,
            ),
        )
    }

    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(if (compact) 8.dp else 10.dp),
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(3.dp),
        ) {
            StepNoticeTile(
                text = stringResource(R.string.steam_step_secret_intro),
                icon = Icons.Rounded.Shield,
                polygon = MaterialShapes.Cookie6Sided,
                containerColor = colorScheme.primaryContainer,
                textColor = colorScheme.onPrimaryContainer,
                badgeContainer = colorScheme.primary,
                badgeContent = colorScheme.onPrimary,
                slot = ConnectedSlot.TOP,
                compact = compact,
                staggerIndex = 0,
                motionEnabled = motionEnabled,
                motion = motion,
                smallText = true,
                emphasized = true,
            )
            StepNoticeTile(
                text = stringResource(R.string.steam_step_secret_limit),
                icon = Icons.Rounded.Block,
                polygon = MaterialShapes.SoftBurst,
                containerColor = baseColor,
                textColor = colorScheme.onSurfaceVariant,
                badgeContainer = colorScheme.tertiaryContainer,
                badgeContent = colorScheme.onTertiaryContainer,
                slot = ConnectedSlot.BOTTOM,
                compact = compact,
                staggerIndex = 1,
                motionEnabled = motionEnabled,
                motion = motion,
                smallText = true,
            )
        }

        DemoFieldGroup(
            fields = fields,
            filled = filled,
            compact = compact,
            motionEnabled = motionEnabled,
            motion = motion,
            onToggle = onToggle,
        )
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun SteamTransferStep(
    compact: Boolean,
    motionEnabled: Boolean,
    motion: MotionScheme,
) {
    val colorScheme = MaterialTheme.colorScheme
    val baseColor = stepCardBaseColor()

    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(3.dp),
    ) {
        StepNoticeTile(
            text = stringResource(R.string.steam_step_transfer_id),
            icon = Icons.Rounded.Badge,
            polygon = MaterialShapes.Cookie9Sided,
            containerColor = colorScheme.primaryContainer,
            textColor = colorScheme.onPrimaryContainer,
            badgeContainer = colorScheme.primary,
            badgeContent = colorScheme.onPrimary,
            slot = ConnectedSlot.TOP,
            compact = compact,
            staggerIndex = 0,
            motionEnabled = motionEnabled,
            motion = motion,
            monospace = true,
            emphasized = true,
        )
        StepNoticeTile(
            text = stringResource(R.string.steam_step_transfer_intro),
            icon = Icons.Rounded.Sync,
            polygon = MaterialShapes.Clover4Leaf,
            containerColor = baseColor,
            textColor = colorScheme.onSurface,
            badgeContainer = colorScheme.secondaryContainer,
            badgeContent = colorScheme.onSecondaryContainer,
            slot = ConnectedSlot.MIDDLE,
            compact = compact,
            staggerIndex = 1,
            motionEnabled = motionEnabled,
            motion = motion,
        )
        StepNoticeTile(
            text = stringResource(R.string.steam_step_transfer_caution),
            icon = Icons.Rounded.WarningAmber,
            polygon = MaterialShapes.SoftBurst,
            containerColor = colorScheme.errorContainer,
            textColor = colorScheme.onErrorContainer,
            badgeContainer = colorScheme.error,
            badgeContent = colorScheme.onError,
            slot = ConnectedSlot.BOTTOM,
            compact = compact,
            staggerIndex = 2,
            motionEnabled = motionEnabled,
            motion = motion,
            emphasized = true,
        )
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun PickPasswordTile(
    picked: Boolean,
    compact: Boolean,
    motionEnabled: Boolean,
    motion: MotionScheme,
    onClick: () -> Unit,
) {
    val colorScheme = MaterialTheme.colorScheme
    val layoutDirection = LocalLayoutDirection.current
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val active = pressed || picked

    val cornerSpec = if (motionEnabled) motion.fastSpatialSpec<Dp>() else snap()
    val floatSpec = if (motionEnabled) motion.fastSpatialSpec<Float>() else snap()
    val colorSpec = if (motionEnabled) motion.fastEffectsSpec<Color>() else snap()

    val cornerRadius by animateDpAsState(
        targetValue = if (pressed && motionEnabled) 14.dp else if (compact) 18.dp else 20.dp,
        animationSpec = cornerSpec,
        label = "steamPickRadius",
    )
    val pressScale by animateFloatAsState(
        targetValue = if (pressed && motionEnabled) 0.985f else 1f,
        animationSpec = floatSpec,
        label = "steamPickScale",
    )
    val arrowNudge by animateDpAsState(
        targetValue = if (pressed && motionEnabled) 3.dp else 0.dp,
        animationSpec = cornerSpec,
        label = "steamPickNudge",
    )
    val containerColor by animateColorAsState(
        targetValue = if (picked) colorScheme.primaryContainer else colorScheme.secondaryContainer,
        animationSpec = colorSpec,
        label = "steamPickBg",
    )
    val contentColor by animateColorAsState(
        targetValue = if (picked) colorScheme.onPrimaryContainer else colorScheme.onSecondaryContainer,
        animationSpec = colorSpec,
        label = "steamPickFg",
    )
    val badgeBg by animateColorAsState(
        targetValue = if (active) colorScheme.primary else colorScheme.secondary,
        animationSpec = colorSpec,
        label = "steamPickBadgeBg",
    )
    val badgeFg by animateColorAsState(
        targetValue = if (active) colorScheme.onPrimary else colorScheme.onSecondary,
        animationSpec = colorSpec,
        label = "steamPickBadgeFg",
    )

    val morphProgress = remember { Animatable(if (active) 1f else 0f) }
    val angle = remember { Animatable(if (active && motionEnabled) 14f else 0f) }
    LaunchedEffect(active, motionEnabled) {
        val targetMorph = if (active) 1f else 0f
        val targetAngle = if (active && motionEnabled) 14f else 0f
        if (motionEnabled) {
            launch { morphProgress.animateTo(targetMorph, motion.fastSpatialSpec()) }
            launch { angle.animateTo(targetAngle, motion.fastSpatialSpec()) }
        } else {
            morphProgress.snapTo(targetMorph)
            angle.snapTo(0f)
        }
    }

    val morph = remember { Morph(MaterialShapes.Clover4Leaf, MaterialShapes.Cookie7Sided) }
    val tileShape = RoundedCornerShape(cornerRadius)
    val rtlSign = if (layoutDirection == LayoutDirection.Rtl) -1f else 1f

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .graphicsLayer {
                scaleX = pressScale
                scaleY = pressScale
            }
            .clip(tileShape)
            .background(containerColor)
            .testTag("field_pick")
            .clickable(
                interactionSource = interactionSource,
                indication = ripple(bounded = true, color = colorScheme.primary),
                role = Role.Button,
                onClick = onClick,
            ),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 50.dp)
                .padding(horizontal = if (compact) 12.dp else 14.dp, vertical = 9.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(if (compact) 10.dp else 12.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(if (compact) 32.dp else 34.dp)
                    .graphicsLayer {
                        rotationZ = angle.value
                        shape = StepMorphShape(morph, morphProgress.value)
                        clip = true
                    }
                    .background(badgeBg),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = if (picked) Icons.Rounded.Check else Icons.Rounded.Key,
                    contentDescription = null,
                    tint = badgeFg,
                    modifier = Modifier
                        .size(18.dp)
                        .graphicsLayer { rotationZ = -angle.value },
                )
            }

            Text(
                text = stringResource(R.string.steam_step_pick),
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
                color = contentColor,
                softWrap = true,
                maxLines = Int.MAX_VALUE,
                overflow = TextOverflow.Clip,
                modifier = Modifier.weight(1f),
            )

            Icon(
                imageVector = if (picked) Icons.Rounded.CheckCircle else Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                contentDescription = null,
                tint = contentColor,
                modifier = Modifier
                    .size(19.dp)
                    .graphicsLayer { translationX = arrowNudge.toPx() * rtlSign },
            )
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun DemoFieldGroup(
    fields: List<DemoFieldSpec>,
    filled: Set<String>,
    compact: Boolean,
    motionEnabled: Boolean,
    motion: MotionScheme,
    onToggle: (String) -> Unit,
) {
    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(3.dp),
    ) {
        fields.forEach { field ->
            DemoFieldTile(
                field = field,
                isFilled = field.key in filled,
                compact = compact,
                motionEnabled = motionEnabled,
                motion = motion,
                onClick = { onToggle(field.key) },
            )
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun DemoFieldTile(
    field: DemoFieldSpec,
    isFilled: Boolean,
    compact: Boolean,
    motionEnabled: Boolean,
    motion: MotionScheme,
    onClick: () -> Unit,
) {
    val colorScheme = MaterialTheme.colorScheme
    val isLight = colorScheme.surface.luminance() > 0.5f
    val baseColor = stepCardBaseColor()
    val filledBaseColor = lerp(baseColor, colorScheme.primaryContainer, if (isLight) 0.34f else 0.36f)
    val idleBadgeColor = if (isLight) colorScheme.surfaceContainerHigh else colorScheme.surfaceContainerHighest

    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val active = pressed || isFilled

    val cornerSpec = if (motionEnabled) motion.fastSpatialSpec<Dp>() else snap()
    val floatSpec = if (motionEnabled) motion.fastSpatialSpec<Float>() else snap()
    val colorSpec = if (motionEnabled) motion.fastEffectsSpec<Color>() else snap()

    val outer = if (compact) 18.dp else 22.dp
    val inner = 6.dp
    val restTop = if (field.slot == ConnectedSlot.SINGLE || field.slot == ConnectedSlot.TOP) outer else inner
    val restBottom = if (field.slot == ConnectedSlot.SINGLE || field.slot == ConnectedSlot.BOTTOM) outer else inner

    val topRadius by animateDpAsState(
        targetValue = if (pressed && motionEnabled) 14.dp else restTop,
        animationSpec = cornerSpec,
        label = "steamFieldTopRadius",
    )
    val bottomRadius by animateDpAsState(
        targetValue = if (pressed && motionEnabled) 14.dp else restBottom,
        animationSpec = cornerSpec,
        label = "steamFieldBottomRadius",
    )
    val pressScale by animateFloatAsState(
        targetValue = if (pressed && motionEnabled) 0.985f else 1f,
        animationSpec = floatSpec,
        label = "steamFieldScale",
    )
    val containerColor by animateColorAsState(
        targetValue = when {
            isFilled -> filledBaseColor
            pressed -> lerp(baseColor, colorScheme.primaryContainer, 0.24f)
            else -> baseColor
        },
        animationSpec = colorSpec,
        label = "steamFieldBg",
    )
    val badgeContainer by animateColorAsState(
        targetValue = when {
            isFilled -> colorScheme.primary
            pressed -> colorScheme.primaryContainer
            else -> idleBadgeColor
        },
        animationSpec = colorSpec,
        label = "steamFieldBadgeBg",
    )
    val badgeContent by animateColorAsState(
        targetValue = when {
            isFilled -> colorScheme.onPrimary
            pressed -> colorScheme.onPrimaryContainer
            else -> colorScheme.onSurfaceVariant
        },
        animationSpec = colorSpec,
        label = "steamFieldBadgeFg",
    )

    val morphProgress = remember(field.key) { Animatable(if (active) 1f else 0f) }
    val angle = remember(field.key) { Animatable(if (active && motionEnabled) 14f else 0f) }
    LaunchedEffect(active, motionEnabled) {
        val targetMorph = if (active) 1f else 0f
        val targetAngle = if (active && motionEnabled) 14f else 0f
        if (motionEnabled) {
            launch { morphProgress.animateTo(targetMorph, motion.fastSpatialSpec()) }
            launch { angle.animateTo(targetAngle, motion.fastSpatialSpec()) }
        } else {
            morphProgress.snapTo(targetMorph)
            angle.snapTo(0f)
        }
    }

    val morph = remember(field.restPolygon, field.activePolygon) {
        Morph(field.restPolygon, field.activePolygon)
    }
    val tileShape = RoundedCornerShape(
        topStart = topRadius,
        topEnd = topRadius,
        bottomStart = bottomRadius,
        bottomEnd = bottomRadius,
    )
    val labelText = stringResource(field.labelRes)
    val valueText = field.maskedDots ?: field.demoValueRes?.let { stringResource(it) }.orEmpty()

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .graphicsLayer {
                scaleX = pressScale
                scaleY = pressScale
            }
            .clip(tileShape)
            .background(containerColor)
            .testTag("field_${field.key}")
            .clickable(
                interactionSource = interactionSource,
                indication = ripple(bounded = true, color = colorScheme.primary),
                role = Role.Button,
                onClick = onClick,
            ),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = if (compact) 52.dp else 56.dp)
                .padding(
                    horizontal = if (compact) 12.dp else 14.dp,
                    vertical = if (compact) 9.dp else 10.dp,
                ),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(if (compact) 10.dp else 12.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(if (compact) 34.dp else 36.dp)
                    .graphicsLayer {
                        rotationZ = angle.value
                        shape = StepMorphShape(morph, morphProgress.value)
                        clip = true
                    }
                    .background(badgeContainer),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = field.icon,
                    contentDescription = null,
                    tint = badgeContent,
                    modifier = Modifier
                        .size(18.dp)
                        .graphicsLayer { rotationZ = -angle.value },
                )
            }

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Text(
                    text = labelText,
                    style = if (isFilled) MaterialTheme.typography.labelSmall else MaterialTheme.typography.titleSmall,
                    fontWeight = if (isFilled) FontWeight.SemiBold else FontWeight.Medium,
                    color = if (isFilled) colorScheme.primary else colorScheme.onSurfaceVariant,
                    softWrap = true,
                    maxLines = Int.MAX_VALUE,
                    overflow = TextOverflow.Clip,
                )
                if (isFilled) {
                    val isMasked = field.maskedDots != null
                    Text(
                        text = valueText,
                        style = if (isMasked) {
                            MaterialTheme.typography.titleSmall.copy(letterSpacing = 1.6.sp)
                        } else {
                            MaterialTheme.typography.bodyLarge
                        },
                        fontWeight = FontWeight.SemiBold,
                        color = colorScheme.onSurface,
                        softWrap = true,
                        maxLines = Int.MAX_VALUE,
                        overflow = TextOverflow.Clip,
                    )
                }
            }

            Icon(
                imageVector = if (isFilled) Icons.Rounded.CheckCircle else Icons.Rounded.Add,
                contentDescription = null,
                tint = if (isFilled) colorScheme.primary else colorScheme.onSurfaceVariant.copy(alpha = 0.65f),
                modifier = Modifier.size(18.dp),
            )
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun StepNoticeTile(
    text: String,
    icon: ImageVector,
    polygon: RoundedPolygon,
    containerColor: Color,
    textColor: Color,
    badgeContainer: Color,
    badgeContent: Color,
    slot: ConnectedSlot,
    compact: Boolean,
    staggerIndex: Int,
    motionEnabled: Boolean,
    motion: MotionScheme,
    smallText: Boolean = false,
    monospace: Boolean = false,
    emphasized: Boolean = false,
) {
    val reveal = remember(staggerIndex) { Animatable(if (motionEnabled) 0f else 1f) }
    LaunchedEffect(reveal, motionEnabled) {
        if (motionEnabled) {
            if (reveal.value < 1f) {
                delay(staggerIndex * 24L)
                reveal.animateTo(1f, motion.fastSpatialSpec())
            }
        } else {
            reveal.snapTo(1f)
        }
    }

    val outer = if (compact) 18.dp else 22.dp
    val inner = 6.dp
    val topRadius = if (slot == ConnectedSlot.SINGLE || slot == ConnectedSlot.TOP) outer else inner
    val bottomRadius = if (slot == ConnectedSlot.SINGLE || slot == ConnectedSlot.BOTTOM) outer else inner
    val tileShape = RoundedCornerShape(
        topStart = topRadius,
        topEnd = topRadius,
        bottomStart = bottomRadius,
        bottomEnd = bottomRadius,
    )
    val badgeSize = when {
        smallText -> if (compact) 30.dp else 32.dp
        compact -> 34.dp
        else -> 36.dp
    }
    val baseTextStyle = when {
        monospace -> MaterialTheme.typography.titleSmall.copy(fontFamily = FontFamily.Monospace)
        smallText -> MaterialTheme.typography.bodySmall
        else -> MaterialTheme.typography.bodyMedium
    }
    val alignTop = !monospace

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .graphicsLayer {
                val progress = reveal.value
                alpha = progress.coerceIn(0f, 1f)
                translationY = 8.dp.toPx() * (1f - progress)
            }
            .clip(tileShape)
            .background(containerColor)
            .padding(
                horizontal = if (compact) 12.dp else 14.dp,
                vertical = if (smallText) 10.dp else 12.dp,
            ),
        verticalAlignment = if (alignTop) Alignment.Top else Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(if (compact) 10.dp else 12.dp),
    ) {
        Box(
            modifier = Modifier
                .padding(top = if (alignTop) 2.dp else 0.dp)
                .size(badgeSize)
                .clip(polygon.toShape())
                .background(badgeContainer),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = badgeContent,
                modifier = Modifier.size(if (smallText) 16.dp else 18.dp),
            )
        }
        Text(
            text = text,
            style = baseTextStyle,
            fontWeight = if (emphasized) FontWeight.Medium else FontWeight.Normal,
            color = textColor,
            softWrap = true,
            maxLines = Int.MAX_VALUE,
            overflow = TextOverflow.Clip,
            modifier = Modifier.weight(1f),
        )
    }
}

@Composable
private fun stepCardBaseColor(): Color {
    val colorScheme = MaterialTheme.colorScheme
    return if (colorScheme.surface.luminance() > 0.5f) {
        colorScheme.surfaceContainerLowest
    } else {
        colorScheme.surfaceContainerHigh
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
private data class StepMorphShape(
    private val morph: Morph,
    private val progress: Float,
) : Shape {
    override fun createOutline(
        size: Size,
        layoutDirection: LayoutDirection,
        density: Density,
    ): Outline {
        val path = morph.toPath(progress.coerceIn(0f, 1f))
        val scale = minOf(size.width, size.height)
        path.transform(Matrix().apply { scale(scale, scale) })
        val bounds = path.getBounds()
        path.translate(size.center - bounds.center)
        return Outline.Generic(path)
    }
}
