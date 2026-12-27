@file:OptIn(ExperimentalMaterial3ExpressiveApi::class)

package takagi.ru.monica.steam.ui

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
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
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Badge
import androidx.compose.material.icons.rounded.Block
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Description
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
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.ripple
import androidx.compose.material3.toShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.graphics.shapes.Morph
import androidx.graphics.shapes.RoundedPolygon
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import takagi.ru.monica.R
import takagi.ru.monica.ui.accountsync.LocalApprovalMotion
import takagi.ru.monica.ui.components.MonicaExpandableContent
import takagi.ru.monica.ui.components.localExpressiveMotionEnabled

internal enum class SteamFieldSlot { SINGLE, TOP, MIDDLE, BOTTOM }

@Composable
internal fun SteamQrStep(
    challengeUrl: String?,
    busy: Boolean,
    onToggle: () -> Unit,
) {
    val compact = LocalDensity.current.fontScale >= 1.45f
    val motionEnabled = localExpressiveMotionEnabled()
    val motion = LocalApprovalMotion.current
    val qrReady = challengeUrl != null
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
    val stageRadius by animateDpAsState(
        targetValue = if (pressed && motionEnabled) 16.dp else if (compact) 20.dp else 24.dp,
        animationSpec = cornerSpec,
        label = "steamQrTopRadius",
    )
    val stageShape = RoundedCornerShape(stageRadius)

    Column(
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
                enabled = !busy,
                onClickLabel = stringResource(if (qrReady) R.string.cancel else R.string.steam_online_generate_qr),
                onClick = onToggle,
            ),
    ) {
        MonicaExpandableContent(expanded = qrReady, modifier = Modifier.fillMaxWidth()) {
            Column(
                modifier = Modifier.fillMaxWidth().padding(top = 14.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                // Keep the frame during collapse, but remove the invalidated code immediately.
                Box(Modifier.size(220.dp)) {
                    if (challengeUrl != null) SteamQrLoginCodeImage(challengeUrl)
                }
                LinearProgressIndicator(Modifier.fillMaxWidth().padding(horizontal = 14.dp))
                Text(
                    stringResource(R.string.steam_qr_login_import_waiting),
                    modifier = Modifier.padding(horizontal = 14.dp),
                    style = MaterialTheme.typography.bodySmall,
                )
            }
        }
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
                text = stringResource(if (busy) R.string.steam_qr_login_import_starting else R.string.steam_qr_login_import_message),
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

@Composable
internal fun SteamRiskStep() {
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
            slot = SteamFieldSlot.TOP,
            staggerIndex = 0,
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
            slot = SteamFieldSlot.MIDDLE,
            staggerIndex = 1,
        )
        StepNoticeTile(
            text = stringResource(R.string.steam_enrollment_local_only),
            icon = Icons.Rounded.Lock,
            polygon = MaterialShapes.Cookie9Sided,
            containerColor = baseColor,
            textColor = colorScheme.onSurface,
            badgeContainer = colorScheme.primaryContainer,
            badgeContent = colorScheme.onPrimaryContainer,
            slot = SteamFieldSlot.MIDDLE,
            staggerIndex = 2,
        )
        StepNoticeTile(
            text = stringResource(R.string.steam_step_risk_alternative),
            icon = Icons.Rounded.Key,
            polygon = MaterialShapes.Cookie6Sided,
            containerColor = colorScheme.secondaryContainer,
            textColor = colorScheme.onSecondaryContainer,
            badgeContainer = colorScheme.secondary,
            badgeContent = colorScheme.onSecondary,
            slot = SteamFieldSlot.BOTTOM,
            staggerIndex = 3,
            emphasized = true,
        )
    }
}

@Composable
internal fun SteamSecretNotice() {
    val colorScheme = MaterialTheme.colorScheme
    val baseColor = stepCardBaseColor()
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
            slot = SteamFieldSlot.TOP,
            staggerIndex = 0,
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
            slot = SteamFieldSlot.BOTTOM,
            staggerIndex = 1,
            smallText = true,
        )
    }
}

@Composable
internal fun SteamTransferStep(steamId: String) {
    val colorScheme = MaterialTheme.colorScheme
    val baseColor = stepCardBaseColor()

    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(3.dp),
    ) {
        StepNoticeTile(
            text = stringResource(R.string.steam_step_transfer_id, steamId),
            icon = Icons.Rounded.Badge,
            polygon = MaterialShapes.Cookie9Sided,
            containerColor = colorScheme.primaryContainer,
            textColor = colorScheme.onPrimaryContainer,
            badgeContainer = colorScheme.primary,
            badgeContent = colorScheme.onPrimary,
            slot = SteamFieldSlot.TOP,
            staggerIndex = 0,
            monospace = true,
            emphasized = true,
        )
        StepNoticeTile(
            text = stringResource(R.string.steam_step_transfer_intro) + "\n" +
                stringResource(R.string.steam_enrollment_local_only),
            icon = Icons.Rounded.Sync,
            polygon = MaterialShapes.Clover4Leaf,
            containerColor = baseColor,
            textColor = colorScheme.onSurface,
            badgeContainer = colorScheme.secondaryContainer,
            badgeContent = colorScheme.onSecondaryContainer,
            slot = SteamFieldSlot.MIDDLE,
            staggerIndex = 1,
        )
        StepNoticeTile(
            text = stringResource(R.string.steam_step_transfer_caution),
            icon = Icons.Rounded.WarningAmber,
            polygon = MaterialShapes.SoftBurst,
            containerColor = colorScheme.errorContainer,
            textColor = colorScheme.onErrorContainer,
            badgeContainer = colorScheme.error,
            badgeContent = colorScheme.onError,
            slot = SteamFieldSlot.BOTTOM,
            staggerIndex = 2,
            emphasized = true,
        )
    }
}

@Composable
internal fun PickPasswordTile(
    picked: Boolean,
    enabled: Boolean,
    label: String,
    onClick: () -> Unit,
) {
    val colorScheme = MaterialTheme.colorScheme
    val compact = LocalDensity.current.fontScale >= 1.45f
    val motionEnabled = localExpressiveMotionEnabled()
    val motion = LocalApprovalMotion.current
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
                enabled = enabled,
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
                        shape = SteamMorphingPolygonShape(morph, morphProgress.value)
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
                text = label,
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

@Composable
internal fun SteamField(
    label: String,
    value: String,
    onChange: (String) -> Unit,
    icon: ImageVector,
    slot: SteamFieldSlot,
    enabled: Boolean = true,
    masked: Boolean = false,
) {
    val compact = LocalDensity.current.fontScale >= 1.45f
    val motionEnabled = localExpressiveMotionEnabled()
    val motion = LocalApprovalMotion.current
    val isFilled = value.isNotEmpty()
    val colorScheme = MaterialTheme.colorScheme
    val isLight = colorScheme.surface.luminance() > 0.5f
    val baseColor = stepCardBaseColor()
    val filledBaseColor = lerp(baseColor, colorScheme.primaryContainer, if (isLight) 0.34f else 0.36f)
    val idleBadgeColor = if (isLight) colorScheme.surfaceContainerHigh else colorScheme.surfaceContainerHighest

    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val focused by interactionSource.collectIsFocusedAsState()
    val active = pressed || focused || isFilled

    val cornerSpec = if (motionEnabled) motion.fastSpatialSpec<Dp>() else snap()
    val floatSpec = if (motionEnabled) motion.fastSpatialSpec<Float>() else snap()
    val colorSpec = if (motionEnabled) motion.fastEffectsSpec<Color>() else snap()

    val outer = if (compact) 18.dp else 22.dp
    val inner = 6.dp
    val restTop = if (slot == SteamFieldSlot.SINGLE || slot == SteamFieldSlot.TOP) outer else inner
    val restBottom = if (slot == SteamFieldSlot.SINGLE || slot == SteamFieldSlot.BOTTOM) outer else inner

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

    val morph = remember(icon) {
        when (icon) {
            Icons.Rounded.Person -> Morph(MaterialShapes.Cookie7Sided, MaterialShapes.SoftBurst)
            Icons.Rounded.Description -> Morph(MaterialShapes.Cookie6Sided, MaterialShapes.Sunny)
            Icons.Rounded.Lock -> Morph(MaterialShapes.Clover4Leaf, MaterialShapes.Cookie6Sided)
            else -> Morph(MaterialShapes.Clover4Leaf, MaterialShapes.Cookie9Sided)
        }
    }
    val tileShape = RoundedCornerShape(
        topStart = topRadius,
        topEnd = topRadius,
        bottomStart = bottomRadius,
        bottomEnd = bottomRadius,
    )
    BasicTextField(
        value = value,
        onValueChange = onChange,
        enabled = enabled,
        singleLine = true,
        interactionSource = interactionSource,
        keyboardOptions = KeyboardOptions(keyboardType = if (masked) KeyboardType.Password else KeyboardType.Text),
        visualTransformation = if (masked) PasswordVisualTransformation() else VisualTransformation.None,
        textStyle = MaterialTheme.typography.bodyLarge.copy(color = colorScheme.onSurface, fontWeight = FontWeight.SemiBold),
        cursorBrush = SolidColor(colorScheme.primary),
        modifier = Modifier
            .fillMaxWidth()
            .semantics { contentDescription = label }
            .graphicsLayer {
                scaleX = pressScale
                scaleY = pressScale
            }
            .clip(tileShape)
            .background(containerColor),
    ) { innerTextField ->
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
                        shape = SteamMorphingPolygonShape(morph, morphProgress.value)
                        clip = true
                    }
                    .background(badgeContainer),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = icon,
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
                if (isFilled || focused) {
                    Text(label, style = MaterialTheme.typography.labelSmall, color = colorScheme.primary)
                    innerTextField()
                } else {
                    Box(contentAlignment = Alignment.CenterStart) {
                        Text(label, style = MaterialTheme.typography.titleSmall, color = colorScheme.onSurfaceVariant)
                        innerTextField()
                    }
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

@Composable
private fun StepNoticeTile(
    text: String,
    icon: ImageVector,
    polygon: RoundedPolygon,
    containerColor: Color,
    textColor: Color,
    badgeContainer: Color,
    badgeContent: Color,
    slot: SteamFieldSlot,
    staggerIndex: Int,
    smallText: Boolean = false,
    monospace: Boolean = false,
    emphasized: Boolean = false,
) {
    val compact = LocalDensity.current.fontScale >= 1.45f
    val motionEnabled = localExpressiveMotionEnabled()
    val motion = LocalApprovalMotion.current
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
    val topRadius = if (slot == SteamFieldSlot.SINGLE || slot == SteamFieldSlot.TOP) outer else inner
    val bottomRadius = if (slot == SteamFieldSlot.SINGLE || slot == SteamFieldSlot.BOTTOM) outer else inner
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
