package takagi.ru.monica.ui.screens.support

import android.graphics.Bitmap
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.VolunteerActivism
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.toShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.testTagsAsResourceId
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import takagi.ru.monica.R
import takagi.ru.monica.ui.components.rememberDonationQrBitmap

@OptIn(
    ExperimentalMaterial3Api::class,
    ExperimentalMaterial3ExpressiveApi::class,
    ExperimentalComposeUiApi::class,
)
@Composable
internal fun SupportContent(
    onOpenPlatform: (SupportPlatform) -> Unit,
    onSaveQr: (Bitmap) -> Unit,
    motionEnabled: Boolean,
    onBack: () -> Unit,
    footer: @Composable () -> Unit,
    modifier: Modifier = Modifier,
) {
    var freeAmountEnabled by rememberSaveable { mutableStateOf(false) }
    var showZoomDialog by rememberSaveable { mutableStateOf(false) }

    val qr = rememberDonationQrBitmap(if (freeAmountEnabled) R.drawable.support_author_qr_free else R.drawable.support_author_qr)
    val scrollBehavior = TopAppBarDefaults.pinnedScrollBehavior()
    val scrollState = rememberScrollState()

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
                            contentDescription = stringResource(R.string.back),
                        )
                    }
                },
                title = {
                    Text(
                        text = stringResource(R.string.support_author_title),
                        style = MaterialTheme.typography.titleLarge,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                },
            )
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
                bitmap = qr,
                freeAmountEnabled = freeAmountEnabled,
                onToggleFreeAmount = { freeAmountEnabled = it },
                onEnlargeQr = { showZoomDialog = true },
            )

            SupportPlatformsSection(
                onSelectPlatform = onOpenPlatform,
            )

            footer()
        }
    }

    if (showZoomDialog && qr != null) {
        EnlargedQrDialog(
            bitmap = qr,
            onSave = { onSaveQr(qr) },
            freeAmountEnabled = freeAmountEnabled,
            motionEnabled = motionEnabled,
            onDismiss = { showZoomDialog = false },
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
                text = stringResource(R.string.support_hero_headline),
                style = MaterialTheme.typography.headlineMedium,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.semantics { heading() },
            )
            Text(
                text = stringResource(R.string.support_hero_body),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SupportQrPlinthCard(
    bitmap: Bitmap?,
    freeAmountEnabled: Boolean,
    onToggleFreeAmount: (Boolean) -> Unit,
    onEnlargeQr: () -> Unit,
) {
    val qrImageCd = stringResource(R.string.qr_code_description)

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
                    text = stringResource(R.string.support_qr_section_title),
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
                        .testTag(SupportTestTags.FREE_AMOUNT_SWITCH)
                        .padding(horizontal = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(
                        text = stringResource(R.string.free_donation_toggle),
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
                bitmap = bitmap,
                contentDescription = qrImageCd,
                onClick = if (bitmap != null) onEnlargeQr else null,
                modifier = Modifier.fillMaxWidth().testTag(SupportTestTags.QR_IMAGE_BUTTON),
            )
        }
    }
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
            text = stringResource(R.string.support_platforms_section_title),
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
                val platformName = stringResource(platform.nameRes)
                val openCd = stringResource(R.string.support_platform_open_cd, platformName)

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
