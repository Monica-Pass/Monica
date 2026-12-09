package design.monica.details.support

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.Crossfade
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.RadioButtonUnchecked
import androidx.compose.material.icons.rounded.VerifiedUser
import androidx.compose.material.icons.rounded.VolunteerActivism
import androidx.compose.material.icons.rounded.WorkspacePremium
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.MotionScheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Snackbar
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.material3.toShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.semantics.testTagsAsResourceId
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import design.monica.details.R
import kotlinx.coroutines.launch

@OptIn(
    ExperimentalMaterial3Api::class,
    ExperimentalMaterial3ExpressiveApi::class,
    ExperimentalComposeUiApi::class,
)
@Composable
internal fun SupportAuthorScreen(
    motionEnabled: Boolean,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var freeAmountEnabled by rememberSaveable { mutableStateOf(false) }
    var showZoomDialog by rememberSaveable { mutableStateOf(false) }
    var selectedPlatform by rememberSaveable { mutableStateOf<SupportPlatform?>(null) }
    var showPlusConfirmDialog by rememberSaveable { mutableStateOf(false) }

    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val scrollBehavior = TopAppBarDefaults.pinnedScrollBehavior()
    val scrollState = rememberScrollState()

    val plusFeedbackText = supportString(R.string.support_feedback_plus_preview)

    fun showFeedback(message: String) {
        scope.launch {
            snackbarHostState.currentSnackbarData?.dismiss()
            snackbarHostState.showSnackbar(
                message = message,
                duration = SnackbarDuration.Short,
            )
        }
    }

    Scaffold(
        modifier = modifier
            .fillMaxSize()
            .nestedScroll(scrollBehavior.nestedScrollConnection)
            .semantics { testTagsAsResourceId = true }
            .testTag(SupportTestTags.SCREEN_ROOT),
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                modifier = Modifier.testTag(SupportTestTags.TOP_BAR),
                scrollBehavior = scrollBehavior,
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background,
                    scrolledContainerColor = MaterialTheme.colorScheme.surfaceContainer,
                    titleContentColor = MaterialTheme.colorScheme.onSurface,
                ),
                navigationIcon = {
                    FilledTonalIconButton(
                        onClick = onBack,
                        modifier = Modifier
                            .padding(start = 8.dp)
                            .size(48.dp)
                            .testTag(SupportTestTags.BACK_BUTTON),
                        colors = IconButtonDefaults.filledTonalIconButtonColors(
                            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                            contentColor = MaterialTheme.colorScheme.onSurface,
                        ),
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                            contentDescription = supportString(R.string.support_nav_back_cd),
                        )
                    }
                },
                title = {
                    Text(
                        text = supportString(R.string.support_page_title),
                        style = MaterialTheme.typography.titleLarge,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                },
            )
        },
        snackbarHost = {
            SnackbarHost(
                hostState = snackbarHostState,
                modifier = Modifier.testTag(SupportTestTags.SNACKBAR_HOST),
            ) { data ->
                Snackbar(
                    snackbarData = data,
                    shape = RoundedCornerShape(18.dp),
                    containerColor = MaterialTheme.colorScheme.inverseSurface,
                    contentColor = MaterialTheme.colorScheme.inverseOnSurface,
                )
            }
        },
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(top = innerPadding.calculateTopPadding())
                .windowInsetsPadding(WindowInsets.displayCutout.only(WindowInsetsSides.Horizontal))
                .verticalScroll(scrollState)
                .testTag(SupportTestTags.SCROLL_CONTENT)
                .padding(
                    start = 16.dp,
                    end = 16.dp,
                    top = 12.dp,
                    bottom = innerPadding.calculateBottomPadding() + 28.dp,
                ),
            verticalArrangement = Arrangement.spacedBy(20.dp),
        ) {
            SupportHeroSection(
                freeAmountEnabled = freeAmountEnabled,
                motionEnabled = motionEnabled,
            )

            SupportQrPlinthCard(
                freeAmountEnabled = freeAmountEnabled,
                motionEnabled = motionEnabled,
                onToggleFreeAmount = { freeAmountEnabled = it },
                onEnlargeQr = { showZoomDialog = true },
            )

            SupportPlatformsSection(
                onSelectPlatform = { selectedPlatform = it },
            )

            SupportPlusStatusCard(
                onRequestActivate = { showPlusConfirmDialog = true },
            )

            Text(
                text = supportString(R.string.support_footer_note),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp, vertical = 4.dp),
            )
        }
    }

    if (showZoomDialog) {
        EnlargedQrDialog(
            freeAmountEnabled = freeAmountEnabled,
            motionEnabled = motionEnabled,
            onDismiss = { showZoomDialog = false },
        )
    }

    val activePlatform = selectedPlatform
    if (activePlatform != null) {
        PlatformDetailBottomSheet(
            platform = activePlatform,
            onDismiss = { selectedPlatform = null },
        )
    }

    if (showPlusConfirmDialog) {
        PlusActivationConfirmDialog(
            onDismiss = { showPlusConfirmDialog = false },
            onConfirmPreview = {
                showPlusConfirmDialog = false
                showFeedback(plusFeedbackText)
            },
        )
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun SupportHeroSection(
    freeAmountEnabled: Boolean,
    motionEnabled: Boolean,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 4.dp, vertical = 4.dp)
            .testTag(SupportTestTags.HERO_SECTION),
        verticalAlignment = Alignment.Top,
        horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        SupportMorphingSeal(
            morphed = freeAmountEnabled,
            icon = Icons.Rounded.VolunteerActivism,
            containerColor = if (freeAmountEnabled) {
                MaterialTheme.colorScheme.primaryContainer
            } else {
                MaterialTheme.colorScheme.tertiaryContainer
            },
            contentColor = if (freeAmountEnabled) {
                MaterialTheme.colorScheme.onPrimaryContainer
            } else {
                MaterialTheme.colorScheme.onTertiaryContainer
            },
            motionEnabled = motionEnabled,
            fromPolygon = MaterialShapes.Cookie7Sided,
            toPolygon = MaterialShapes.Sunny,
            size = 54.dp,
            iconSize = 26.dp,
            modifier = Modifier.padding(top = 2.dp),
        )

        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Text(
                text = supportString(R.string.support_hero_headline),
                style = MaterialTheme.typography.headlineMedium,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.semantics { heading() },
            )
            Text(
                text = supportString(R.string.support_hero_body),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SupportQrPlinthCard(
    freeAmountEnabled: Boolean,
    motionEnabled: Boolean,
    onToggleFreeAmount: (Boolean) -> Unit,
    onEnlargeQr: () -> Unit,
) {
    val stateOnText = supportString(R.string.support_free_amount_state_on)
    val stateOffText = supportString(R.string.support_free_amount_state_off)
    val qrImageCd = supportString(
        if (freeAmountEnabled) R.string.support_qr_image_cd_free
        else R.string.support_qr_image_cd_suggested,
    )

    Surface(
        modifier = Modifier.fillMaxWidth().testTag(SupportTestTags.QR_CARD),
        shape = RoundedCornerShape(24.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalArrangement = Arrangement.spacedBy(2.dp),
                itemVerticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = supportString(R.string.support_qr_section_title),
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.padding(start = 4.dp).semantics { heading() },
                )
                Row(
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .clip(RoundedCornerShape(16.dp))
                        .toggleable(
                            value = freeAmountEnabled,
                            role = Role.Switch,
                            onValueChange = onToggleFreeAmount,
                        )
                        .semantics {
                            stateDescription = if (freeAmountEnabled) stateOnText else stateOffText
                        }
                        .testTag(SupportTestTags.FREE_AMOUNT_SWITCH)
                        .padding(horizontal = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(
                        text = supportString(R.string.support_free_amount_title),
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.weight(1f, fill = false),
                    )
                    Switch(
                        checked = freeAmountEnabled,
                        onCheckedChange = null,
                        thumbContent = if (freeAmountEnabled) {
                            {
                                Icon(
                                    imageVector = Icons.Rounded.Check,
                                    contentDescription = null,
                                    modifier = Modifier.size(SwitchDefaults.IconSize),
                                )
                            }
                        } else null,
                    )
                }
            }
            SupportQrWhitePlate(
                freeAmountEnabled = freeAmountEnabled,
                motionEnabled = motionEnabled,
                quietZonePadding = 8.dp,
                contentDescription = qrImageCd,
                onClick = onEnlargeQr,
                modifier = Modifier.fillMaxWidth().testTag(SupportTestTags.QR_IMAGE_BUTTON),
            )
        }
    }
}
@Composable
private fun SupportQrWhitePlate(
    freeAmountEnabled: Boolean,
    motionEnabled: Boolean,
    quietZonePadding: Dp,
    contentDescription: String,
    onClick: (() -> Unit)?,
    modifier: Modifier = Modifier,
) {
    val clickableModifier = if (onClick != null) {
        Modifier
            .clickable(
                role = Role.Button,
                onClickLabel = supportString(R.string.support_qr_action_enlarge),
                onClick = onClick,
            )
            .semantics {
                this.contentDescription = contentDescription
            }
    } else {
        Modifier.semantics {
            this.contentDescription = contentDescription
        }
    }

    Surface(
        modifier = modifier
            .clip(RoundedCornerShape(20.dp))
            .then(clickableModifier),
        shape = RoundedCornerShape(20.dp),
        color = Color.White,
        border = BorderStroke(
            width = 1.dp,
            color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f),
        ),
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .background(Color.White)
                .padding(quietZonePadding),
            contentAlignment = Alignment.Center,
        ) {
            if (motionEnabled) {
                Crossfade(
                    targetState = freeAmountEnabled,
                    animationSpec = tween(durationMillis = 200),
                    label = "qrSourceCrossfade",
                ) { isFree ->
                    SupportQrImageContent(freeAmountEnabled = isFree)
                }
            } else {
                SupportQrImageContent(freeAmountEnabled = freeAmountEnabled)
            }
        }
    }
}

@Composable
private fun SupportQrImageContent(
    freeAmountEnabled: Boolean,
) {
    val drawableRes = if (freeAmountEnabled) {
        R.drawable.support_preview_qr_free
    } else {
        R.drawable.support_preview_qr
    }
    val painter = painterResource(id = drawableRes)
    val aspectRatio = remember(drawableRes, painter.intrinsicSize) {
        val size = painter.intrinsicSize
        if (size.width.isFinite() && size.height.isFinite() && size.width > 0f && size.height > 0f) {
            size.width / size.height
        } else {
            1.96f
        }
    }

    Image(
        painter = painter,
        contentDescription = null,
        contentScale = ContentScale.Fit,
        modifier = Modifier
            .fillMaxWidth()
            .aspectRatio(aspectRatio),
    )
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun SupportPlatformsSection(
    onSelectPlatform: (SupportPlatform) -> Unit,
) {
    val platforms = SupportPlatform.entries
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .testTag(SupportTestTags.PLATFORMS_GROUP),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Text(
            text = supportString(R.string.support_platforms_section_title),
            style = MaterialTheme.typography.titleSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier
                .padding(horizontal = 8.dp)
                .semantics { heading() },
        )

        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(3.dp),
        ) {
            platforms.forEachIndexed { index, platform ->
                val itemShape = groupedItemShape(index = index, count = platforms.size)
                val (badgeShape, badgeContainer, badgeContent) = platformBadgeTokens(platform)
                val platformName = supportString(platform.nameRes)
                val openCd = supportString(R.string.support_platform_open_cd, platformName)

                Surface(
                    onClick = { onSelectPlatform(platform) },
                    shape = itemShape,
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 68.dp)
                        .semantics {
                            contentDescription = openCd
                        }
                        .testTag(platform.testTag),
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(14.dp),
                    ) {
                        Box(
                            modifier = Modifier
                                .size(42.dp)
                                .clip(badgeShape)
                                .background(badgeContainer),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                imageVector = platform.icon,
                                contentDescription = null,
                                tint = badgeContent,
                                modifier = Modifier.size(21.dp),
                            )
                        }

                        Text(
                            text = platformName,
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.weight(1f),
                        )

                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.OpenInNew,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(20.dp),
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun platformBadgeTokens(platform: SupportPlatform): Triple<Shape, Color, Color> {
    val colors = MaterialTheme.colorScheme
    return when (platform) {
        SupportPlatform.KOFI -> Triple(
            MaterialShapes.Cookie6Sided.toShape(),
            colors.tertiaryContainer,
            colors.onTertiaryContainer,
        )
        SupportPlatform.AFDIAN -> Triple(
            MaterialShapes.Sunny.toShape(),
            colors.primaryContainer,
            colors.onPrimaryContainer,
        )
        SupportPlatform.PAYPAL -> Triple(
            MaterialShapes.Clover4Leaf.toShape(),
            colors.secondaryContainer,
            colors.onSecondaryContainer,
        )
        SupportPlatform.LIBERAPAY -> Triple(
            MaterialShapes.Gem.toShape(),
            colors.surfaceContainerHighest,
            colors.primary,
        )
    }
}

private fun groupedItemShape(index: Int, count: Int): Shape {
    if (count <= 1) return RoundedCornerShape(24.dp)
    return when (index) {
        0 -> RoundedCornerShape(
            topStart = 24.dp,
            topEnd = 24.dp,
            bottomStart = 6.dp,
            bottomEnd = 6.dp,
        )
        count - 1 -> RoundedCornerShape(
            topStart = 6.dp,
            topEnd = 6.dp,
            bottomStart = 24.dp,
            bottomEnd = 24.dp,
        )
        else -> RoundedCornerShape(6.dp)
    }
}

@OptIn(
    ExperimentalLayoutApi::class,
    ExperimentalMaterial3ExpressiveApi::class,
)
@Composable
private fun SupportPlusStatusCard(
    onRequestActivate: () -> Unit,
) {
    val statusStateCd = supportString(R.string.support_plus_status_state_cd)

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .testTag(SupportTestTags.PLUS_CARD),
        shape = RoundedCornerShape(28.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.Top,
                horizontalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                Box(
                    modifier = Modifier
                        .size(44.dp)
                        .clip(MaterialShapes.SoftBurst.toShape())
                        .background(MaterialTheme.colorScheme.tertiaryContainer),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.Rounded.WorkspacePremium,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onTertiaryContainer,
                        modifier = Modifier.size(22.dp),
                    )
                }

                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                        itemVerticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = supportString(R.string.support_plus_title),
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.semantics { heading() },
                        )

                        Surface(
                            shape = CircleShape,
                            color = MaterialTheme.colorScheme.surfaceContainerHighest,
                            modifier = Modifier
                                .semantics {
                                    stateDescription = statusStateCd
                                }
                                .testTag(SupportTestTags.PLUS_STATUS_BADGE),
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(5.dp),
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.RadioButtonUnchecked,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(13.dp),
                                )
                                Text(
                                    text = supportString(R.string.support_plus_status_inactive),
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }

                    Text(
                        text = supportString(R.string.support_plus_body),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            FilledTonalButton(
                onClick = onRequestActivate,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .testTag(SupportTestTags.PLUS_ACTIVATE_BUTTON),
                contentPadding = PaddingValues(horizontal = 20.dp, vertical = 12.dp),
            ) {
                Icon(
                    imageVector = Icons.Rounded.FavoriteBorder,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp),
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    text = supportString(R.string.support_plus_activate_button),
                    style = MaterialTheme.typography.labelLarge,
                )
            }
        }
    }
}

@OptIn(
    ExperimentalLayoutApi::class,
    ExperimentalMaterial3ExpressiveApi::class,
    ExperimentalComposeUiApi::class,
)
@Composable
private fun EnlargedQrDialog(
    freeAmountEnabled: Boolean,
    motionEnabled: Boolean,
    onDismiss: () -> Unit,
) {
    var saveFeedbackVisible by rememberSaveable { mutableStateOf(false) }
    val motionScheme = remember { MotionScheme.expressive() }
    val qrImageCd = supportString(
        if (freeAmountEnabled) R.string.support_qr_image_cd_free
        else R.string.support_qr_image_cd_suggested,
    )

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 560.dp)
                .padding(horizontal = 8.dp, vertical = 24.dp)
                .semantics { testTagsAsResourceId = true }
                .testTag(SupportTestTags.QR_ZOOM_DIALOG),
            shape = RoundedCornerShape(28.dp),
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
            tonalElevation = 6.dp,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .animateContentSize(
                        animationSpec = if (motionEnabled) {
                            motionScheme.defaultSpatialSpec<IntSize>()
                        } else {
                            snap()
                        },
                    )
                    .padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.Top,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Text(
                            text = supportString(
                                if (freeAmountEnabled) R.string.support_qr_zoom_title_free
                                else R.string.support_qr_zoom_title_suggested,
                            ),
                            style = MaterialTheme.typography.titleLarge,
                            color = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.semantics { heading() },
                        )
                        Text(
                            text = supportString(R.string.support_qr_zoom_subtitle),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }

                    IconButton(
                        onClick = onDismiss,
                        modifier = Modifier
                            .size(48.dp)
                            .testTag(SupportTestTags.QR_ZOOM_CLOSE_BUTTON),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Close,
                            contentDescription = supportString(R.string.support_qr_zoom_close_cd),
                        )
                    }
                }

                SupportQrWhitePlate(
                    freeAmountEnabled = freeAmountEnabled,
                    motionEnabled = false,
                    quietZonePadding = 8.dp,
                    contentDescription = qrImageCd,
                    onClick = null,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag(SupportTestTags.QR_ZOOM_IMAGE),
                )

                Text(
                    text = supportString(R.string.support_qr_caption_channels),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 4.dp),
                )

                AnimatedVisibility(
                    visible = saveFeedbackVisible,
                    enter = if (motionEnabled) fadeIn() + expandVertically() else EnterTransition.None,
                    exit = if (motionEnabled) fadeOut() + shrinkVertically() else ExitTransition.None,
                ) {
                    Surface(
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag(SupportTestTags.QR_ZOOM_FEEDBACK),
                        shape = RoundedCornerShape(16.dp),
                        color = MaterialTheme.colorScheme.secondaryContainer,
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.Top,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Info,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSecondaryContainer,
                                modifier = Modifier
                                    .padding(top = 1.dp)
                                    .size(18.dp),
                            )
                            Text(
                                text = supportString(R.string.support_feedback_save_preview),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSecondaryContainer,
                            )
                        }
                    }
                }

                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Button(
                        onClick = { saveFeedbackVisible = true },
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag(SupportTestTags.QR_ZOOM_SAVE_BUTTON),
                        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 12.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Download,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp),
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = supportString(R.string.support_qr_action_save),
                            style = MaterialTheme.typography.labelLarge,
                        )
                    }

                    OutlinedButton(
                        onClick = onDismiss,
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag(SupportTestTags.QR_ZOOM_DISMISS_BUTTON),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 12.dp),
                    ) {
                        Text(
                            text = supportString(R.string.support_qr_zoom_close_button),
                            style = MaterialTheme.typography.labelLarge,
                        )
                    }
                }
            }
        }
    }
}

@OptIn(
    ExperimentalMaterial3Api::class,
    ExperimentalMaterial3ExpressiveApi::class,
    ExperimentalComposeUiApi::class,
)
@Composable
private fun PlatformDetailBottomSheet(
    platform: SupportPlatform,
    onDismiss: () -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val (badgeShape, badgeContainer, badgeContent) = platformBadgeTokens(platform)
    val platformName = supportString(platform.nameRes)

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .semantics { testTagsAsResourceId = true }
                .testTag(SupportTestTags.LINK_SHEET)
                .verticalScroll(rememberScrollState())
                .navigationBarsPadding()
                .padding(start = 24.dp, end = 24.dp, top = 4.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                Box(
                    modifier = Modifier
                        .size(46.dp)
                        .clip(badgeShape)
                        .background(badgeContainer),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = platform.icon,
                        contentDescription = null,
                        tint = badgeContent,
                        modifier = Modifier.size(22.dp),
                    )
                }

                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    Text(
                        text = supportString(R.string.support_link_sheet_title, platformName),
                        style = MaterialTheme.typography.titleLarge,
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.semantics { heading() },
                    )
                }
            }

            Surface(
                shape = RoundedCornerShape(18.dp),
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Link,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(16.dp),
                        )
                        Text(
                            text = supportString(R.string.support_link_sheet_url_label),
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Text(
                        text = platform.url,
                        style = MaterialTheme.typography.bodyMedium.copy(
                            fontFamily = FontFamily.Monospace,
                        ),
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.testTag(SupportTestTags.LINK_SHEET_URL),
                    )
                }
            }

            Surface(
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.72f),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Row(
                    modifier = Modifier.padding(14.dp),
                    verticalAlignment = Alignment.Top,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Info,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSecondaryContainer,
                        modifier = Modifier
                            .padding(top = 1.dp)
                            .size(18.dp),
                    )
                    Text(
                        text = supportString(R.string.support_link_sheet_preview_notice),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSecondaryContainer,
                    )
                }
            }

            FilledTonalButton(
                onClick = onDismiss,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .testTag(SupportTestTags.LINK_SHEET_CLOSE_BUTTON),
            ) {
                Text(
                    text = supportString(R.string.support_link_sheet_close),
                    style = MaterialTheme.typography.labelLarge,
                )
            }
        }
    }
}

@OptIn(
    ExperimentalMaterial3ExpressiveApi::class,
    ExperimentalComposeUiApi::class,
)
@Composable
private fun PlusActivationConfirmDialog(
    onDismiss: () -> Unit,
    onConfirmPreview: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        modifier = Modifier
            .semantics { testTagsAsResourceId = true }
            .testTag(SupportTestTags.PLUS_CONFIRM_DIALOG),
        shape = RoundedCornerShape(28.dp),
        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
        icon = {
            Box(
                modifier = Modifier
                    .size(48.dp)
                    .clip(MaterialShapes.SoftBurst.toShape())
                    .background(MaterialTheme.colorScheme.tertiaryContainer),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.Rounded.VerifiedUser,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onTertiaryContainer,
                    modifier = Modifier.size(24.dp),
                )
            }
        },
        title = {
            Text(
                text = supportString(R.string.support_plus_confirm_title),
                style = MaterialTheme.typography.titleLarge,
            )
        },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
            ) {
                Text(
                    text = supportString(R.string.support_plus_confirm_body),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag(SupportTestTags.PLUS_CONFIRM_CANCEL),
            ) {
                Text(
                    text = supportString(R.string.support_plus_confirm_cancel),
                    style = MaterialTheme.typography.labelLarge,
                )
            }
        },
        confirmButton = {
            Button(
                onClick = onConfirmPreview,
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag(SupportTestTags.PLUS_CONFIRM_PROCEED),
            ) {
                Text(
                    text = supportString(R.string.support_plus_confirm_proceed),
                    style = MaterialTheme.typography.labelLarge,
                )
            }
        },
    )
}
