package takagi.ru.monica.ui.components

import android.graphics.Color as AndroidColor
import android.os.Build
import android.view.WindowManager
import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.SportsEsports
import androidx.compose.material.icons.rounded.VerifiedUser
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.center
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Matrix
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.testTagsAsResourceId
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.DialogWindowProvider
import androidx.compose.ui.window.SecureFlagPolicy
import androidx.graphics.shapes.Morph
import androidx.graphics.shapes.RoundedPolygon
import kotlinx.coroutines.launch
import takagi.ru.monica.R
import takagi.ru.monica.notifications.LoginService

internal val LocalLoginApprovalDismiss = compositionLocalOf<(() -> Unit)?> { null }

@Composable
internal fun LoginApprovalSheet(service: LoginService, onDismiss: () -> Unit, content: @Composable () -> Unit) {
    LoginApprovalDialog(service, onDismiss) { _, _ ->
        Box(
            Modifier.fillMaxWidth().weight(1f, fill = false)
                .navigationBarsPadding().padding(horizontal = 14.dp),
        ) {
            content()
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun LoginApprovalHeader(
    service: LoginService,
    title: String,
    onDismiss: () -> Unit,
    navigation: (@Composable () -> Unit)? = null,
    actions: @Composable () -> Unit = {},
) {
    val colors = MaterialTheme.colorScheme
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Box(Modifier.size(48.dp), contentAlignment = Alignment.Center) {
            if (navigation != null) {
                navigation()
            } else {
                Icon(
                    imageVector = if (service == LoginService.Steam) Icons.Rounded.SportsEsports else Icons.Rounded.VerifiedUser,
                    contentDescription = null,
                    tint = colors.onPrimaryContainer,
                    modifier = Modifier.size(36.dp)
                        .background(colors.primaryContainer, MaterialShapes.Clover4Leaf.toShape()).padding(8.dp),
                )
            }
        }
        Column(Modifier.weight(1f).semantics(mergeDescendants = true) { heading() }) {
            Text(stringResource(service.label), style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.SemiBold, color = colors.primary)
            Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
        }
        actions()
        FilledTonalIconButton(onClick = LocalLoginApprovalDismiss.current ?: onDismiss) {
            Icon(Icons.Rounded.Close, stringResource(R.string.close), Modifier.size(18.dp))
        }
    }
}

@Composable
internal fun LoginApprovalDetail(
    icon: ImageVector,
    label: String,
    value: String,
    supporting: String? = null,
    tabular: Boolean = false,
) {
    val colors = MaterialTheme.colorScheme
    Row(Modifier.fillMaxWidth().semantics(mergeDescendants = true) {},
        horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Icon(icon, null, Modifier.size(18.dp), tint = colors.primary)
        Column(Modifier.weight(1f)) {
            Text(label, style = MaterialTheme.typography.labelSmall, color = colors.onSurfaceVariant)
            Text(value, style = MaterialTheme.typography.bodyMedium.copy(
                fontFeatureSettings = if (tabular) "tnum" else null), fontWeight = FontWeight.Medium)
            if (!supporting.isNullOrBlank()) {
                Text(supporting, style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
            }
        }
    }
}

@Composable
internal fun SteamReviewDialog(
    busy: Boolean,
    onRefresh: () -> Unit,
    onDismiss: () -> Unit,
    content: @Composable (closing: Boolean) -> Unit,
) {
    LoginApprovalDialog(LoginService.Steam, onDismiss) { closing, dismiss ->
        SteamReviewContent(
            busy = busy,
            onRefresh = { if (!closing) onRefresh() },
            onDismiss = dismiss,
        ) {
            content(closing)
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun LoginApprovalDialog(
    service: LoginService,
    onDismiss: () -> Unit,
    content: @Composable ColumnScope.(closing: Boolean, dismiss: () -> Unit) -> Unit,
) {
    val motionEnabled = localExpressiveMotionEnabled()
    val motion = remember { MotionScheme.expressive() }
    val capturedContext = LocalContext.current
    val capturedResources = LocalResources.current
    val capturedConfig = LocalConfiguration.current
    val capturedDensity = LocalDensity.current
    val capturedDirection = LocalLayoutDirection.current
    val hostContainerSize = LocalWindowInfo.current.containerSize
    val safeDrawing = WindowInsets.safeDrawing.asPaddingValues()

    val hostHeightDp = if (hostContainerSize.height > 0) {
        with(capturedDensity) { hostContainerSize.height.toDp() }
    } else {
        capturedConfig.screenHeightDp.dp
    }
    val topSafeDp = safeDrawing.calculateTopPadding().coerceAtLeast(20.dp)
    val sheetMaxHeightDp = (hostHeightDp - topSafeDp - 12.dp).coerceAtLeast(300.dp)
    val fallbackTravelPx = with(capturedDensity) { (hostHeightDp * 0.58f).coerceAtLeast(320.dp).toPx() }

    val latestOnDismiss by rememberUpdatedState(onDismiss)
    val scope = rememberCoroutineScope()

    var closingInFlight by remember { mutableStateOf(false) }
    var dismissNotified by remember { mutableStateOf(false) }
    var sheetHeightPx by remember { mutableIntStateOf(0) }

    val presentation = remember { Animatable(if (!motionEnabled) 1f else 0f) }
    val dragOffsetPx = remember { Animatable(0f) }

    val enterSpatialSpec = remember(motion) { motion.defaultSpatialSpec<Float>() }
    val exitSpatialSpec = remember {
        spring<Float>(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = 520f)
    }

    suspend fun runExitAnimation() {
        if (closingInFlight) return
        closingInFlight = true
        try {
            val travel = if (sheetHeightPx > 0) sheetHeightPx.toFloat() else fallbackTravelPx
            if (motionEnabled) {
                val currentVisibleFraction =
                    (presentation.value - dragOffsetPx.value / travel.coerceAtLeast(1f))
                        .coerceIn(0f, 1f)
                dragOffsetPx.snapTo(0f)
                presentation.snapTo(currentVisibleFraction)
                presentation.animateTo(0f, animationSpec = exitSpatialSpec)
            } else {
                dragOffsetPx.snapTo(0f)
                presentation.snapTo(0f)
            }
            if (!dismissNotified) {
                dismissNotified = true
                latestOnDismiss()
            }
        } finally {
            closingInFlight = false
        }
    }

    fun requestAnimatedClose() {
        if (closingInFlight || dismissNotified) return
        scope.launch { runExitAnimation() }
    }

    LaunchedEffect(motionEnabled) {
        if (motionEnabled) {
            presentation.animateTo(1f, animationSpec = enterSpatialSpec)
        } else {
            presentation.snapTo(1f)
        }
    }

    val dismissDistancePx = with(capturedDensity) { 104.dp.toPx() }
    val dismissVelocityPx = with(capturedDensity) { 640.dp.toPx() }

    fun settleDrag(velocityY: Float) {
        if (closingInFlight) return
        val threshold = if (sheetHeightPx > 0) {
            minOf(dismissDistancePx, (sheetHeightPx * 0.25f).coerceAtLeast(dismissDistancePx * 0.6f))
        } else {
            dismissDistancePx
        }
        if (dragOffsetPx.value > threshold || velocityY > dismissVelocityPx) {
            requestAnimatedClose()
        } else {
            scope.launch {
                if (motionEnabled) {
                    dragOffsetPx.animateTo(0f, animationSpec = enterSpatialSpec)
                } else {
                    dragOffsetPx.snapTo(0f)
                }
            }
        }
    }

    val sheetNestedScroll = remember(motionEnabled, sheetHeightPx) {
        object : NestedScrollConnection {
            override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
                if (closingInFlight) return Offset.Zero
                val dy = available.y
                if (dy < 0f && dragOffsetPx.value > 0f && source == NestedScrollSource.UserInput) {
                    val consumedY = maxOf(dy, -dragOffsetPx.value)
                    scope.launch { dragOffsetPx.snapTo((dragOffsetPx.value + consumedY).coerceAtLeast(0f)) }
                    return Offset(0f, consumedY)
                }
                return Offset.Zero
            }

            override fun onPostScroll(
                consumed: Offset,
                available: Offset,
                source: NestedScrollSource,
            ): Offset {
                if (closingInFlight) return Offset.Zero
                val dy = available.y
                if (dy > 0f && source == NestedScrollSource.UserInput) {
                    scope.launch { dragOffsetPx.snapTo((dragOffsetPx.value + dy).coerceAtLeast(0f)) }
                    return Offset(0f, dy)
                }
                return Offset.Zero
            }

            override suspend fun onPreFling(available: Velocity): Velocity {
                if (dragOffsetPx.value > 0f) {
                    settleDrag(available.y)
                    return available
                }
                return Velocity.Zero
            }

            override suspend fun onPostFling(consumed: Velocity, available: Velocity): Velocity {
                if (dragOffsetPx.value > 0f) {
                    settleDrag(available.y)
                }
                return Velocity.Zero
            }
        }
    }

    val scrimBase = BottomSheetDefaults.ScrimColor

    Dialog(
        onDismissRequest = ::requestAnimatedClose,
        properties = DialogProperties(
            securePolicy = SecureFlagPolicy.SecureOn,
            dismissOnBackPress = false,
            dismissOnClickOutside = false,
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false,
        ),
    ) {
        val dialogWindow = (LocalView.current.parent as? DialogWindowProvider)?.window
        SideEffect {
            dialogWindow?.apply {
                setDimAmount(0f)
                setLayout(
                    WindowManager.LayoutParams.MATCH_PARENT,
                    WindowManager.LayoutParams.MATCH_PARENT,
                )
                @Suppress("DEPRECATION")
                statusBarColor = AndroidColor.TRANSPARENT
                @Suppress("DEPRECATION")
                navigationBarColor = AndroidColor.TRANSPARENT
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    isNavigationBarContrastEnforced = false
                }
            }
        }

        CompositionLocalProvider(
            LocalLoginApprovalDismiss provides ::requestAnimatedClose,
            LocalContext provides capturedContext,
            LocalResources provides capturedResources,
            LocalConfiguration provides capturedConfig,
            LocalDensity provides capturedDensity,
            LocalLayoutDirection provides capturedDirection,
        ) {
            BackHandler { requestAnimatedClose() }

            val travelPx = if (sheetHeightPx > 0) sheetHeightPx.toFloat() else fallbackTravelPx
            val dragFraction = (dragOffsetPx.value / travelPx.coerceAtLeast(1f)).coerceIn(0f, 1f)
            val effectiveVisibleFraction = (presentation.value.coerceIn(0f, 1f) * (1f - dragFraction))
                .coerceIn(0f, 1f)
            val sheetTranslationY = ((1f - presentation.value.coerceAtMost(1f)) * travelPx + dragOffsetPx.value)
                .coerceAtLeast(0f)

            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .semantics { testTagsAsResourceId = true },
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .testTag("approval_sheet_scrim")
                        .background(scrimBase.copy(alpha = scrimBase.alpha * effectiveVisibleFraction))
                        .clickable(
                            enabled = !closingInFlight,
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                            onClick = ::requestAnimatedClose,
                        ),
                )

                LoginApprovalSurface(
                    service = service,
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .widthIn(max = BottomSheetDefaults.SheetMaxWidth)
                        .fillMaxWidth()
                        .heightIn(max = sheetMaxHeightDp)
                        .imePadding()
                        .onSizeChanged { sheetHeightPx = it.height }
                        .graphicsLayer { translationY = sheetTranslationY }
                        .pointerInput(Unit) { detectTapGestures {} },
                    scrollModifier = Modifier.nestedScroll(sheetNestedScroll),
                    handleModifier = Modifier.draggable(
                        orientation = Orientation.Vertical,
                        enabled = !closingInFlight,
                        state = rememberDraggableState { delta ->
                            scope.launch {
                                dragOffsetPx.snapTo((dragOffsetPx.value + delta).coerceAtLeast(0f))
                            }
                        },
                        onDragStopped = { velocity ->
                            scope.launch { settleDrag(velocity) }
                        },
                    ),
                ) {
                    content(closingInFlight, ::requestAnimatedClose)
                }
            }
        }
    }
}

@Composable
internal fun SteamReviewSurface(
    busy: Boolean,
    onRefresh: () -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
    scrollModifier: Modifier = Modifier,
    handleModifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    LoginApprovalSurface(LoginService.Steam, modifier, scrollModifier, handleModifier) {
        SteamReviewContent(busy, onRefresh, onDismiss, content)
    }
}

@Composable
private fun LoginApprovalSurface(
    service: LoginService,
    modifier: Modifier,
    scrollModifier: Modifier,
    handleModifier: Modifier,
    content: @Composable ColumnScope.() -> Unit,
) {
    val serviceName = stringResource(service.label)
    Surface(
        modifier = modifier.fillMaxWidth().semantics { paneTitle = serviceName }.testTag("approval_sheet"),
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        shadowElevation = 6.dp,
    ) {
        Column(modifier = Modifier.fillMaxWidth().then(scrollModifier)) {
            Box(
                modifier = Modifier.fillMaxWidth().then(handleModifier)
                    .padding(top = 10.dp, bottom = 6.dp),
                contentAlignment = Alignment.Center,
            ) {
                Box(
                    modifier = Modifier
                        .width(34.dp)
                        .height(4.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.36f)),
                )
            }

            content()
        }
    }
}

@Composable
private fun ColumnScope.SteamReviewContent(
    busy: Boolean,
    onRefresh: () -> Unit,
    onDismiss: () -> Unit,
    content: @Composable () -> Unit,
) {
    val motionEnabled = localExpressiveMotionEnabled()
    val density = LocalDensity.current
    val scrollState = rememberScrollState()
    val collapseDistance = with(density) { 48.dp.toPx() }
    val collapse by remember(scrollState, collapseDistance, motionEnabled) {
        derivedStateOf {
            if (motionEnabled) (scrollState.value / collapseDistance).coerceIn(0f, 1f) else 0f
        }
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .weight(1f, fill = false)
            .verticalScroll(scrollState)
            .testTag("approval_sheet_scroll")
            .navigationBarsPadding()
            .padding(start = 14.dp, end = 14.dp, bottom = 14.dp),
    ) {
        ApprovalSheetHeader(
            collapse = collapse,
            busy = busy,
            onRefresh = onRefresh,
            onDismiss = onDismiss,
        )
        content()
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun ApprovalSheetHeader(
    collapse: Float,
    busy: Boolean,
    onRefresh: () -> Unit,
    onDismiss: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val backLabel = stringResource(R.string.back)
    val title = stringResource(R.string.steam_approval_review)

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(bottom = 6.dp)
            .graphicsLayer {
                scaleX = 1f - collapse * 0.045f
                scaleY = scaleX
            },
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        val backModifier = Modifier.clip(CircleShape)
            .clickable(role = Role.Button, onClick = onDismiss)
            .semantics { contentDescription = backLabel }
            .testTag("approval_sheet_back")
        Box(Modifier.size(48.dp).then(backModifier), contentAlignment = Alignment.Center) {
            ApprovalProgressMorphBadge(
                icon = Icons.AutoMirrored.Rounded.ArrowBack,
                fromPolygon = MaterialShapes.Circle,
                toPolygon = MaterialShapes.Cookie7Sided,
                progress = collapse,
                containerColor = colors.primaryContainer,
                contentColor = colors.onPrimaryContainer,
                size = 36.dp,
                iconSize = 18.dp,
            )
        }

        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(0.dp),
        ) {
            Text(
                text = stringResource(LoginService.Steam.label),
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.SemiBold,
                color = colors.primary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = colors.onSurface,
                modifier = Modifier
                    .semantics { heading() }
                    .testTag("approval_sheet_title"),
            )
        }

        FilledTonalIconButton(
            onClick = onRefresh,
            enabled = !busy,
            colors = IconButtonDefaults.filledTonalIconButtonColors(
                containerColor = approvalInsetTileColor(),
                contentColor = colors.onSurface,
            ),
            modifier = Modifier
                .size(36.dp)
                .testTag("approval_sheet_refresh"),
        ) {
            if (busy) {
                ApprovalExpressiveSpinner(
                    color = colors.primary,
                    modifier = Modifier.size(18.dp),
                )
            } else {
                Icon(
                    imageVector = Icons.Rounded.Refresh,
                    contentDescription = stringResource(R.string.refresh),
                    modifier = Modifier.size(18.dp),
                )
            }
        }
        FilledTonalIconButton(
            onClick = onDismiss,
            colors = IconButtonDefaults.filledTonalIconButtonColors(
                containerColor = approvalInsetTileColor(),
                contentColor = colors.onSurfaceVariant,
            ),
            modifier = Modifier
                .size(36.dp)
                .testTag("approval_sheet_close"),
        ) {
            Icon(
                imageVector = Icons.Rounded.Close,
                contentDescription = stringResource(R.string.close),
                modifier = Modifier.size(18.dp),
            )
        }
    }
}

@Composable
private fun approvalRaisedCardColor(): Color {
    val scheme = MaterialTheme.colorScheme
    return if (scheme.surface.luminance() > 0.5f) {
        scheme.surfaceContainerLowest
    } else {
        scheme.surfaceContainer
    }
}

@Composable
private fun approvalInsetTileColor(): Color = MaterialTheme.colorScheme.surfaceContainerHigh

private fun staticGroupedShape(
    index: Int,
    count: Int,
    outer: Dp = 20.dp,
    inner: Dp = 6.dp,
): RoundedCornerShape = when {
    count <= 1 -> RoundedCornerShape(outer)
    index == 0 -> RoundedCornerShape(topStart = outer, topEnd = outer, bottomStart = inner, bottomEnd = inner)
    index == count - 1 -> RoundedCornerShape(topStart = inner, topEnd = inner, bottomStart = outer, bottomEnd = outer)
    else -> RoundedCornerShape(inner)
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
private class ApprovalMorphingPolygonShape(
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

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun ApprovalProgressMorphBadge(
    icon: ImageVector,
    fromPolygon: RoundedPolygon,
    toPolygon: RoundedPolygon,
    progress: Float,
    containerColor: Color,
    contentColor: Color,
    modifier: Modifier = Modifier,
    size: Dp = 36.dp,
    iconSize: Dp = 18.dp,
    maxRotationDeg: Float = 20f,
) {
    val clamped = progress.coerceIn(0f, 1f)
    val morph = remember(fromPolygon, toPolygon) { Morph(fromPolygon, toPolygon) }
    val angle = maxRotationDeg * clamped

    Box(
        modifier = modifier
            .size(size)
            .graphicsLayer {
                rotationZ = angle
                shape = ApprovalMorphingPolygonShape(morph, clamped)
                clip = true
            }
            .background(containerColor),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = contentColor,
            modifier = Modifier
                .size(iconSize)
                .graphicsLayer { rotationZ = -angle },
        )
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun ApprovalShapedBadge(
    icon: ImageVector,
    polygon: RoundedPolygon,
    containerColor: Color,
    contentColor: Color,
    modifier: Modifier = Modifier,
    size: Dp = 42.dp,
    iconSize: Dp = 20.dp,
) {
    Surface(
        modifier = modifier.size(size),
        shape = polygon.toShape(),
        color = containerColor,
        contentColor = contentColor,
    ) {
        Box(contentAlignment = Alignment.Center) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                modifier = Modifier.size(iconSize),
            )
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun ApprovalExpressiveSpinner(
    color: Color,
    modifier: Modifier = Modifier,
) {
    val motionEnabled = localExpressiveMotionEnabled()
    val clean = modifier.clearAndSetSemantics {}
    if (motionEnabled) {
        LoadingIndicator(modifier = clean, color = color)
    } else {
        LoadingIndicator(
            progress = { 0.35f },
            modifier = clean,
            color = color,
            polygons = LoadingIndicatorDefaults.IndeterminateIndicatorPolygons,
        )
    }
}

internal data class ApprovalDetailCell(
    val icon: ImageVector,
    val label: String,
    val value: String,
    val supporting: String? = null,
    val tabular: Boolean = false,
)

internal data class ApprovalDetailPairRow(
    val primary: ApprovalDetailCell,
    val secondary: ApprovalDetailCell? = null,
)

@Composable
internal fun ApprovalCompactDetailCard(
    rows: List<ApprovalDetailPairRow>,
) {
    val fontScale = LocalDensity.current.fontScale

    BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
        val stackPairs = maxWidth < 312.dp || fontScale >= 1.3f
        val flattened = if (stackPairs) {
            rows.flatMap { row -> listOfNotNull(row.primary, row.secondary) }
        } else {
            emptyList()
        }

        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            if (stackPairs) {
                flattened.forEachIndexed { index, cell ->
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = staticGroupedShape(index = index, count = flattened.size, outer = 18.dp, inner = 5.dp),
                        color = approvalRaisedCardColor(),
                    ) {
                        ApprovalDetailCellContent(
                            cell = cell,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 8.dp),
                        )
                    }
                }
            } else {
                rows.forEachIndexed { index, row ->
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = staticGroupedShape(index = index, count = rows.size, outer = 18.dp, inner = 5.dp),
                        color = approvalRaisedCardColor(),
                    ) {
                        if (row.secondary == null) {
                            ApprovalDetailCellContent(
                                cell = row.primary,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp, vertical = 8.dp),
                            )
                        } else {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp, vertical = 8.dp),
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                verticalAlignment = Alignment.Top,
                            ) {
                                ApprovalDetailCellContent(
                                    cell = row.primary,
                                    modifier = Modifier.weight(1.35f),
                                )
                                ApprovalDetailCellContent(
                                    cell = row.secondary,
                                    modifier = Modifier.weight(1f),
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ApprovalDetailCellContent(
    cell: ApprovalDetailCell,
    modifier: Modifier = Modifier,
) {
    val colors = MaterialTheme.colorScheme
    Row(
        modifier = modifier.semantics(mergeDescendants = true) {},
        verticalAlignment = Alignment.Top,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Icon(
            imageVector = cell.icon,
            contentDescription = null,
            tint = colors.primary,
            modifier = Modifier
                .padding(top = 2.dp)
                .size(16.dp),
        )
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(1.dp),
        ) {
            Text(
                text = cell.label,
                style = MaterialTheme.typography.labelSmall,
                color = colors.onSurfaceVariant,
            )
            Text(
                text = cell.value,
                style = if (cell.tabular) {
                    MaterialTheme.typography.bodyMedium.copy(fontFeatureSettings = "tnum")
                } else {
                    MaterialTheme.typography.bodyMedium
                },
                fontWeight = FontWeight.Medium,
                color = colors.onSurface,
            )
            if (!cell.supporting.isNullOrBlank()) {
                Text(
                    text = cell.supporting,
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.onSurfaceVariant,
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun ApprovalDecisionButtonBar(
    busy: Boolean,
    approveLabel: String,
    denyLabel: String,
    canApprove: Boolean,
    canDeny: Boolean,
    approveTag: String,
    denyTag: String,
    onApprove: () -> Unit,
    onDeny: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val fontScale = LocalDensity.current.fontScale

    BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
        val stack = maxWidth < 320.dp || fontScale >= 1.35f
        val approveButton: @Composable (Modifier) -> Unit = { mod ->
            Button(
                onClick = onApprove,
                enabled = canApprove,
                shapes = ButtonDefaults.shapes(),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 11.dp),
                modifier = mod
                    .heightIn(min = 48.dp)
                    .testTag(approveTag),
            ) {
                if (busy) {
                    ApprovalExpressiveSpinner(
                        color = LocalContentColor.current,
                        modifier = Modifier.size(18.dp),
                    )
                } else {
                    Icon(
                        imageVector = Icons.Rounded.Check,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp),
                    )
                }
                Spacer(Modifier.width(6.dp))
                Text(
                    text = approveLabel,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                )
            }
        }
        val denyButton: @Composable (Modifier) -> Unit = { mod ->
            FilledTonalButton(
                onClick = onDeny,
                enabled = canDeny,
                shapes = ButtonDefaults.shapes(),
                colors = ButtonDefaults.filledTonalButtonColors(
                    containerColor = colors.errorContainer,
                    contentColor = colors.onErrorContainer,
                ),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 11.dp),
                modifier = mod
                    .heightIn(min = 48.dp)
                    .testTag(denyTag),
            ) {
                Icon(
                    imageVector = Icons.Rounded.Close,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp),
                )
                Spacer(Modifier.width(6.dp))
                Text(
                    text = denyLabel,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                )
            }
        }

        if (stack) {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                approveButton(Modifier.fillMaxWidth())
                denyButton(Modifier.fillMaxWidth())
            }
        } else {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                denyButton(Modifier.weight(1f))
                approveButton(Modifier.weight(1.3f))
            }
        }
    }
}

@Composable
internal fun LoginApprovalDetails(content: @Composable ColumnScope.() -> Unit) {
    Surface(Modifier.fillMaxWidth(), shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh) {
        Column(Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp), content = content)
    }
}

@Composable
internal fun LoginApprovalPair(first: @Composable () -> Unit, second: @Composable () -> Unit) {
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        if (maxWidth < 288.dp || LocalDensity.current.fontScale >= 1.3f) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                first()
                second()
            }
        } else {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Box(Modifier.weight(1.2f)) { first() }
                Box(Modifier.weight(1f)) { second() }
            }
        }
    }
}

@Composable
internal fun LoginApprovalActions(deny: @Composable (Modifier) -> Unit, approve: @Composable (Modifier) -> Unit) {
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        if (maxWidth < 320.dp || LocalDensity.current.fontScale >= 1.35f) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                approve(Modifier.fillMaxWidth())
                deny(Modifier.fillMaxWidth())
            }
        } else {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                deny(Modifier.weight(1f))
                approve(Modifier.weight(1.25f))
            }
        }
    }
}
