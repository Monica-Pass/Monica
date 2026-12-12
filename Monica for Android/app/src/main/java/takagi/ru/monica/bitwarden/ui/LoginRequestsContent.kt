package takagi.ru.monica.bitwarden.ui

import android.text.format.DateFormat
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.outlined.AlternateEmail
import androidx.compose.material.icons.outlined.Devices
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.Fingerprint
import androidx.compose.material.icons.outlined.Language
import androidx.compose.material.icons.outlined.Laptop
import androidx.compose.material.icons.outlined.Public
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material.icons.outlined.Smartphone
import androidx.compose.material.icons.outlined.TabletAndroid
import androidx.compose.material.icons.outlined.Terminal
import androidx.compose.material.icons.outlined.TimerOff
import androidx.compose.material.icons.outlined.VerifiedUser
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.VerifiedUser
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.LinearWavyProgressIndicator
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.ripple
import androidx.compose.material3.toShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.intl.LocaleList
import androidx.compose.ui.text.style.LineBreak
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.util.Date
import java.util.Locale
import kotlinx.coroutines.delay
import takagi.ru.monica.R
import takagi.ru.monica.ui.navigation.MonicaPageContent

private const val DEFAULT_REQUEST_LIFETIME_MS = 15 * 60_000L
private const val URGENT_THRESHOLD_MS = 2 * 60_000L

@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun LoginRequestsContent(
    email: String,
    server: String,
    requests: List<LoginRequestItem>,
    busy: Boolean,
    error: String?,
    onRefresh: () -> Unit,
    onBack: () -> Unit,
    onRespond: (LoginRequestItem, Boolean) -> Unit,
) {
    val motion = bitwardenMotionEnabled()
    val scrollBehavior = TopAppBarDefaults.pinnedScrollBehavior()

    var nowMs by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(requests) {
        nowMs = System.currentTimeMillis()
        while (requests.any { it.expiresAt > nowMs }) {
            val nextDelay = requests
                .asSequence()
                .filter { it.expiresAt > nowMs }
                .minOfOrNull { item ->
                    val left = item.expiresAt - nowMs
                    val mod = left % 1_000L
                    if (mod in 1L..999L) mod else 1_000L
                } ?: break
            delay(nextDelay.coerceIn(250L, 1_000L))
            nowMs = System.currentTimeMillis()
        }
    }

    var selectedRequestId by remember { mutableStateOf<String?>(null) }
    val activeReviewRequest = selectedRequestId?.let { id -> requests.firstOrNull { it.id == id } }

    LaunchedEffect(requests, selectedRequestId) {
        if (selectedRequestId != null && requests.none { it.id == selectedRequestId }) {
            selectedRequestId = null
        }
    }

    // Never retain phrase confirmation across request switches, content changes, or list refreshes.
    var phraseConfirmed by remember(activeReviewRequest, requests) { mutableStateOf(false) }
    val reviewExpired = activeReviewRequest != null && nowMs >= activeReviewRequest.expiresAt
    LaunchedEffect(reviewExpired) {
        if (reviewExpired) {
            phraseConfirmed = false
        }
    }

    val inReview = activeReviewRequest != null
    BackHandler(enabled = inReview) {
        selectedRequestId = null
    }

    val pageBackground = bitwardenPageBackgroundColor()
    val scrolledTopBarColor = bitwardenScrolledBarColor()

    Scaffold(
        modifier = Modifier
            .fillMaxSize()
            .nestedScroll(scrollBehavior.nestedScrollConnection),
        containerColor = pageBackground,
        topBar = {
            Column(Modifier.fillMaxWidth()) {
                TopAppBar(
                    title = {
                        Text(
                            text = stringResource(
                                if (inReview) {
                                    R.string.bw_login_requests_review_title
                                } else {
                                    R.string.bw_login_requests_title
                                },
                            ),
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                    },
                    navigationIcon = {
                        BitwardenTonalIconAction(
                            icon = Icons.AutoMirrored.Rounded.ArrowBack,
                            contentDescription = stringResource(R.string.bw_login_requests_back),
                            onClick = {
                                if (inReview) {
                                    selectedRequestId = null
                                } else {
                                    onBack()
                                }
                            },
                            modifier = Modifier.padding(start = 6.dp),
                        )
                    },
                    actions = {
                        BitwardenTonalIconAction(
                            icon = Icons.Rounded.Refresh,
                            contentDescription = stringResource(R.string.bw_login_requests_refresh),
                            onClick = onRefresh,
                            enabled = !busy,
                            modifier = Modifier.padding(end = 6.dp),
                            iconContent = if (busy) {
                                {
                                    BitwardenExpressiveSpinner(
                                        color = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(22.dp),
                                    )
                                }
                            } else {
                                null
                            },
                        )
                    },
                    scrollBehavior = scrollBehavior,
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = pageBackground,
                        scrolledContainerColor = scrolledTopBarColor,
                    ),
                )
                AnimatedVisibility(
                    visible = busy,
                    enter = if (motion) {
                        expandVertically(MaterialTheme.motionScheme.fastSpatialSpec()) +
                            fadeIn(MaterialTheme.motionScheme.fastEffectsSpec())
                    } else {
                        fadeIn(snap())
                    },
                    exit = if (motion) {
                        shrinkVertically(MaterialTheme.motionScheme.fastSpatialSpec()) +
                            fadeOut(MaterialTheme.motionScheme.fastEffectsSpec())
                    } else {
                        fadeOut(snap())
                    },
                ) {
                    if (motion) {
                        LinearWavyProgressIndicator(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 2.dp),
                            color = MaterialTheme.colorScheme.primary,
                            trackColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                        )
                    } else {
                        LinearProgressIndicator(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 2.dp),
                            color = MaterialTheme.colorScheme.primary,
                            trackColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                        )
                    }
                }
            }
        },
    ) { innerPadding ->
        MonicaPageContent(
            pageKey = if (activeReviewRequest != null) "review:${activeReviewRequest.id}" else "list",
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            animate = motion,
        ) {
            if (activeReviewRequest != null) {
                LoginRequestReviewStep(
                    request = activeReviewRequest,
                    email = email,
                    server = server,
                    nowMs = nowMs,
                    busy = busy,
                    error = error,
                    phraseConfirmed = phraseConfirmed,
                    onPhraseConfirmedChange = { confirmed ->
                        if (!busy && nowMs < activeReviewRequest.expiresAt) {
                            phraseConfirmed = confirmed
                        }
                    },
                    onRefresh = onRefresh,
                    onApprove = {
                        if (!busy && nowMs < activeReviewRequest.expiresAt && phraseConfirmed) {
                            onRespond(activeReviewRequest, true)
                        }
                    },
                    onDeny = {
                        if (!busy && nowMs < activeReviewRequest.expiresAt) {
                            phraseConfirmed = false
                            onRespond(activeReviewRequest, false)
                        }
                    },
                )
            } else {
                LoginRequestsListStep(
                    email = email,
                    server = server,
                    requests = requests,
                    nowMs = nowMs,
                    busy = busy,
                    error = error,
                    onRefresh = onRefresh,
                    onSelectRequest = { item ->
                        if (!busy && nowMs < item.expiresAt) {
                            selectedRequestId = item.id
                        }
                    },
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun LoginRequestsListStep(
    email: String,
    server: String,
    requests: List<LoginRequestItem>,
    nowMs: Long,
    busy: Boolean,
    error: String?,
    onRefresh: () -> Unit,
    onSelectRequest: (LoginRequestItem) -> Unit,
) {
    val activeCount = requests.count { nowMs < it.expiresAt }
    val allExpired = requests.isNotEmpty() && activeCount == 0

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        if (!error.isNullOrBlank()) {
            item(key = "error_banner") {
                LoginRequestsErrorCard(
                    error = error,
                    busy = busy,
                    onRetry = onRefresh,
                )
            }
        }

        item(key = "account_header") {
            AccountIdentityCard(
                email = email,
                server = server,
                activeCount = activeCount,
            )
        }

        when {
            busy && requests.isEmpty() && error.isNullOrBlank() -> {
                item(key = "loading_state") {
                    LoginRequestsLoadingCard()
                }
            }

            requests.isEmpty() -> {
                item(key = "empty_state") {
                    LoginRequestsEmptyCard(
                        busy = busy,
                        onRefresh = onRefresh,
                    )
                }
            }

            else -> {
                item(key = "pending_header") {
                    BitwardenSectionTitle(
                        title = stringResource(R.string.bw_login_requests_pending_section),
                        badgeText = activeCount.toString(),
                    )
                }

                if (allExpired) {
                    item(key = "all_expired_banner") {
                        LoginRequestsExpiredNoticeCard(
                            message = stringResource(R.string.bw_login_requests_all_expired),
                            busy = busy,
                            onRefresh = onRefresh,
                        )
                    }
                }

                itemsIndexed(
                    items = requests,
                    key = { _, item -> item.id },
                ) { index, item ->
                    LoginRequestListCard(
                        item = item,
                        nowMs = nowMs,
                        busy = busy,
                        first = index == 0,
                        last = index == requests.lastIndex,
                        onClick = { onSelectRequest(item) },
                    )
                }
            }
        }

        item(key = "bottom_spacer") {
            Spacer(Modifier.height(16.dp))
        }
    }
}

@OptIn(ExperimentalLayoutApi::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun AccountIdentityCard(
    email: String,
    server: String,
    activeCount: Int,
) {
    val colorScheme = MaterialTheme.colorScheme
    val host = remember(server) { formatServerHost(server) }

    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(BitwardenGroupOuterRadius),
        color = bitwardenCardSurfaceColor(),
        border = BorderStroke(1.dp, colorScheme.outlineVariant.copy(alpha = 0.28f)),
    ) {
        FlowRow(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 14.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalArrangement = Arrangement.spacedBy(10.dp),
            itemVerticalAlignment = Alignment.CenterVertically,
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Surface(
                    modifier = Modifier.size(40.dp),
                    shape = MaterialShapes.Clover4Leaf.toShape(),
                    color = colorScheme.secondaryContainer,
                    contentColor = colorScheme.onSecondaryContainer,
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Outlined.VerifiedUser,
                            contentDescription = null,
                            modifier = Modifier.size(20.dp),
                        )
                    }
                }
                Column(
                    modifier = Modifier.weight(1f, fill = false),
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    if (email.isNotBlank()) {
                        Text(
                            text = email,
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = colorScheme.onSurface,
                        )
                    }
                    if (host.isNotBlank()) {
                        Text(
                            text = host,
                            style = MaterialTheme.typography.bodySmall,
                            color = colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }

            if (activeCount > 0) {
                Surface(
                    shape = RoundedCornerShape(50),
                    color = colorScheme.primaryContainer,
                    contentColor = colorScheme.onPrimaryContainer,
                ) {
                    Text(
                        text = stringResource(R.string.bw_login_requests_active_count, activeCount),
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun LoginRequestsErrorCard(
    error: String,
    busy: Boolean,
    onRetry: () -> Unit,
) {
    val colorScheme = MaterialTheme.colorScheme
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(BitwardenGroupOuterRadius),
        color = colorScheme.errorContainer,
        contentColor = colorScheme.onErrorContainer,
        border = BorderStroke(1.dp, colorScheme.error.copy(alpha = 0.24f)),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(
                verticalAlignment = Alignment.Top,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Surface(
                    modifier = Modifier.size(36.dp),
                    shape = MaterialShapes.SoftBurst.toShape(),
                    color = colorScheme.error.copy(alpha = 0.16f),
                    contentColor = colorScheme.error,
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Outlined.ErrorOutline,
                            contentDescription = null,
                            modifier = Modifier.size(20.dp),
                        )
                    }
                }
                Text(
                    text = error,
                    style = MaterialTheme.typography.bodyMedium,
                    color = colorScheme.onErrorContainer,
                    modifier = Modifier
                        .weight(1f)
                        .padding(top = 4.dp),
                )
            }
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End,
            ) {
                FilledTonalButton(
                    onClick = onRetry,
                    enabled = !busy,
                    shapes = ButtonDefaults.shapes(),
                    colors = ButtonDefaults.filledTonalButtonColors(
                        containerColor = colorScheme.surface.copy(alpha = 0.72f),
                        contentColor = colorScheme.onErrorContainer,
                    ),
                    modifier = Modifier.heightIn(min = 42.dp),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Refresh,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = stringResource(R.string.bw_login_requests_retry),
                        style = MaterialTheme.typography.labelLarge,
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun LoginRequestsExpiredNoticeCard(
    message: String,
    busy: Boolean,
    onRefresh: () -> Unit,
) {
    val colorScheme = MaterialTheme.colorScheme
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(22.dp),
        color = colorScheme.errorContainer.copy(alpha = 0.62f),
        contentColor = colorScheme.onErrorContainer,
        border = BorderStroke(1.dp, colorScheme.error.copy(alpha = 0.22f)),
    ) {
        FlowRow(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 14.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalArrangement = Arrangement.spacedBy(10.dp),
            itemVerticalAlignment = Alignment.CenterVertically,
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Surface(
                    modifier = Modifier.size(36.dp),
                    shape = MaterialShapes.SoftBurst.toShape(),
                    color = colorScheme.error.copy(alpha = 0.16f),
                    contentColor = colorScheme.error,
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Outlined.TimerOff,
                            contentDescription = null,
                            modifier = Modifier.size(19.dp),
                        )
                    }
                }
                Text(
                    text = message,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.Medium,
                    color = colorScheme.onErrorContainer,
                    modifier = Modifier.weight(1f, fill = false),
                )
            }
            FilledTonalButton(
                onClick = onRefresh,
                enabled = !busy,
                shapes = ButtonDefaults.shapes(),
                colors = ButtonDefaults.filledTonalButtonColors(
                    containerColor = colorScheme.surface.copy(alpha = 0.72f),
                    contentColor = colorScheme.onErrorContainer,
                ),
                modifier = Modifier.heightIn(min = 40.dp),
            ) {
                Icon(
                    imageVector = Icons.Rounded.Refresh,
                    contentDescription = null,
                    modifier = Modifier.size(17.dp),
                )
                Spacer(Modifier.width(6.dp))
                Text(
                    text = stringResource(R.string.bw_login_requests_refresh),
                    style = MaterialTheme.typography.labelLarge,
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun LoginRequestsLoadingCard() {
    val colorScheme = MaterialTheme.colorScheme
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(28.dp),
        color = bitwardenCardSurfaceColor(),
        border = BorderStroke(1.dp, colorScheme.outlineVariant.copy(alpha = 0.24f)),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 24.dp, vertical = 40.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Surface(
                modifier = Modifier.size(68.dp),
                shape = MaterialShapes.Cookie9Sided.toShape(),
                color = colorScheme.primaryContainer.copy(alpha = 0.65f),
            ) {
                Box(contentAlignment = Alignment.Center) {
                    BitwardenExpressiveSpinner(
                        color = colorScheme.primary,
                        modifier = Modifier.size(34.dp),
                    )
                }
            }
            Text(
                text = stringResource(R.string.bw_login_requests_loading),
                style = MaterialTheme.typography.titleMedium,
                color = colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun LoginRequestsEmptyCard(
    busy: Boolean,
    onRefresh: () -> Unit,
) {
    val colorScheme = MaterialTheme.colorScheme
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(28.dp),
        color = bitwardenCardSurfaceColor(),
        border = BorderStroke(1.dp, colorScheme.outlineVariant.copy(alpha = 0.24f)),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 24.dp, vertical = 36.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Surface(
                modifier = Modifier.size(72.dp),
                shape = MaterialShapes.Sunny.toShape(),
                color = colorScheme.secondaryContainer.copy(alpha = 0.72f),
                contentColor = colorScheme.onSecondaryContainer,
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = Icons.Outlined.Devices,
                        contentDescription = null,
                        modifier = Modifier.size(30.dp),
                    )
                }
            }
            Spacer(Modifier.height(4.dp))
            Text(
                text = stringResource(R.string.bw_login_requests_empty_title),
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.SemiBold,
                color = colorScheme.onSurface,
                textAlign = TextAlign.Center,
            )
            Text(
                text = stringResource(R.string.bw_login_requests_empty_subtitle),
                style = MaterialTheme.typography.bodyMedium,
                color = colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )
            Spacer(Modifier.height(6.dp))
            FilledTonalButton(
                onClick = onRefresh,
                enabled = !busy,
                shapes = ButtonDefaults.shapes(),
                modifier = Modifier.heightIn(min = 48.dp),
            ) {
                Icon(
                    imageVector = Icons.Rounded.Refresh,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp),
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    text = stringResource(R.string.bw_login_requests_refresh),
                    style = MaterialTheme.typography.labelLarge,
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun LoginRequestListCard(
    item: LoginRequestItem,
    nowMs: Long,
    busy: Boolean,
    first: Boolean,
    last: Boolean,
    onClick: () -> Unit,
) {
    val context = LocalContext.current
    val colorScheme = MaterialTheme.colorScheme
    val motion = bitwardenMotionEnabled()
    val remainingMs = (item.expiresAt - nowMs).coerceAtLeast(0L)
    val isExpired = nowMs >= item.expiresAt
    val isUrgent = !isExpired && remainingMs <= URGENT_THRESHOLD_MS
    val progress = computeRemainingProgress(item.createdAt, item.expiresAt, remainingMs)
    val enabled = !busy && !isExpired

    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val shape = rememberBitwardenInteractiveShape(
        radii = BitwardenCornerRadii.vertical(
            first = first,
            last = last,
            outer = BitwardenGroupOuterRadius,
            inner = 8.dp,
        ),
        pressed = pressed && enabled,
    )

    val colorSpec = if (motion) MaterialTheme.motionScheme.fastEffectsSpec<Color>() else snap()
    val badgeBg by animateColorAsState(
        targetValue = when {
            isExpired -> colorScheme.surfaceContainerHighest
            isUrgent -> colorScheme.errorContainer
            else -> colorScheme.primaryContainer
        },
        animationSpec = colorSpec,
        label = "bwReqBadgeBg",
    )
    val badgeFg by animateColorAsState(
        targetValue = when {
            isExpired -> colorScheme.onSurfaceVariant
            isUrgent -> colorScheme.onErrorContainer
            else -> colorScheme.onPrimaryContainer
        },
        animationSpec = colorSpec,
        label = "bwReqBadgeFg",
    )
    val timerColor by animateColorAsState(
        targetValue = when {
            isExpired -> colorScheme.outlineVariant
            isUrgent -> colorScheme.error
            else -> colorScheme.primary
        },
        animationSpec = colorSpec,
        label = "bwReqTimerColor",
    )

    val deviceLabel = item.device.ifBlank { stringResource(R.string.bw_login_requests_unknown_device) }
    val ipLabel = item.ip.ifBlank { stringResource(R.string.bw_login_requests_unknown_ip) }
    val timeLabel = remember(item.createdAt) { formatShortTime(context, item.createdAt) }
    val countdownLabel = if (isExpired) {
        stringResource(R.string.bw_login_requests_expired)
    } else {
        formatCountdown(remainingMs)
    }
    val countdownA11y = if (isExpired) {
        countdownLabel
    } else {
        stringResource(R.string.bw_login_requests_expires_in, countdownLabel)
    }
    val deviceIcon = remember(item.device) { deviceIconFor(item.device) }
    val medallionShape = when {
        isExpired -> RoundedCornerShape(14.dp)
        isUrgent -> MaterialShapes.Cookie7Sided.toShape()
        else -> MaterialShapes.Clover4Leaf.toShape()
    }

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("bw_request_review_${item.id}")
            .clip(shape)
            .clickable(
                enabled = enabled,
                role = Role.Button,
                interactionSource = interactionSource,
                indication = ripple(color = colorScheme.primary),
                onClickLabel = stringResource(R.string.bw_login_requests_review_action),
                onClick = onClick,
            ),
        shape = shape,
        color = if (isExpired) {
            colorScheme.surfaceContainerLow
        } else {
            bitwardenCardSurfaceColor()
        },
        border = BorderStroke(
            width = 1.dp,
            color = when {
                isUrgent -> colorScheme.error.copy(alpha = 0.28f)
                isExpired -> colorScheme.outlineVariant.copy(alpha = 0.20f)
                else -> colorScheme.outlineVariant.copy(alpha = 0.28f)
            },
        ),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.Top,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Surface(
                    modifier = Modifier.size(44.dp),
                    shape = medallionShape,
                    color = badgeBg.copy(alpha = if (enabled) 1f else 0.65f),
                    contentColor = badgeFg.copy(alpha = if (enabled) 1f else 0.55f),
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = deviceIcon,
                            contentDescription = null,
                            modifier = Modifier.size(22.dp),
                        )
                    }
                }

                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Text(
                        text = deviceLabel,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = colorScheme.onSurface.copy(alpha = if (enabled) 1f else 0.52f),
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Text(
                            text = ipLabel,
                            style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"),
                            color = colorScheme.onSurfaceVariant.copy(alpha = if (enabled) 1f else 0.52f),
                        )
                        if (timeLabel.isNotBlank()) {
                            Text(
                                text = timeLabel,
                                style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"),
                                color = colorScheme.onSurfaceVariant.copy(alpha = if (enabled) 0.85f else 0.45f),
                            )
                        }
                    }
                }

                Surface(
                    shape = RoundedCornerShape(50),
                    color = badgeBg,
                    contentColor = badgeFg,
                    modifier = Modifier.semantics(mergeDescendants = true) {
                        contentDescription = countdownA11y
                    },
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Icon(
                            imageVector = if (isExpired) Icons.Outlined.TimerOff else Icons.Outlined.Schedule,
                            contentDescription = null,
                            modifier = Modifier.size(14.dp),
                        )
                        Text(
                            text = countdownLabel,
                            style = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = "tnum"),
                            fontWeight = FontWeight.SemiBold,
                        )
                    }
                }
            }

            if (!isExpired) {
                LinearProgressIndicator(
                    progress = { progress },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(4.dp)
                        .clip(CircleShape),
                    color = timerColor,
                    trackColor = colorScheme.surfaceContainerHighest,
                )
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .background(bitwardenInnerTileColor().copy(alpha = if (enabled) 1f else 0.55f))
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Icon(
                    imageVector = Icons.Outlined.Fingerprint,
                    contentDescription = null,
                    tint = if (enabled) colorScheme.primary else colorScheme.onSurfaceVariant.copy(alpha = 0.45f),
                    modifier = Modifier.size(18.dp),
                )
                Text(
                    text = if (isExpired) {
                        stringResource(R.string.bw_login_requests_expired)
                    } else {
                        stringResource(R.string.bw_login_requests_review_action)
                    },
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Medium,
                    color = if (enabled) colorScheme.onSurface else colorScheme.onSurfaceVariant.copy(alpha = 0.52f),
                    modifier = Modifier.weight(1f),
                )
                if (!isExpired) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                        contentDescription = null,
                        tint = colorScheme.onSurfaceVariant.copy(alpha = if (enabled) 0.85f else 0.35f),
                        modifier = Modifier.size(20.dp),
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun LoginRequestReviewStep(
    request: LoginRequestItem,
    email: String,
    server: String,
    nowMs: Long,
    busy: Boolean,
    error: String?,
    phraseConfirmed: Boolean,
    onPhraseConfirmedChange: (Boolean) -> Unit,
    onRefresh: () -> Unit,
    onApprove: () -> Unit,
    onDeny: () -> Unit,
) {
    val context = LocalContext.current
    val colorScheme = MaterialTheme.colorScheme
    val motion = bitwardenMotionEnabled()
    val remainingMs = (request.expiresAt - nowMs).coerceAtLeast(0L)
    val isExpired = nowMs >= request.expiresAt
    val isUrgent = !isExpired && remainingMs <= URGENT_THRESHOLD_MS
    val progress = computeRemainingProgress(request.createdAt, request.expiresAt, remainingMs)
    val actionsEnabled = !busy && !isExpired

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        if (!error.isNullOrBlank()) {
            LoginRequestsErrorCard(
                error = error,
                busy = busy,
                onRetry = onRefresh,
            )
        }

        if (isExpired) {
            LoginRequestsExpiredNoticeCard(
                message = stringResource(R.string.bw_login_requests_expired_banner),
                busy = busy,
                onRefresh = onRefresh,
            )
        } else {
            ReviewCountdownBanner(
                remainingMs = remainingMs,
                progress = progress,
                urgent = isUrgent,
                motion = motion,
            )
        }

        FingerprintPhraseStageCard(
            phrase = request.phrase,
            confirmed = phraseConfirmed && !isExpired,
            expired = isExpired,
            motion = motion,
        )

        RequestDetailsCard(
            device = request.device.ifBlank { stringResource(R.string.bw_login_requests_unknown_device) },
            deviceIcon = remember(request.device) { deviceIconFor(request.device) },
            ip = request.ip.ifBlank { stringResource(R.string.bw_login_requests_unknown_ip) },
            email = email,
            server = remember(server) { formatServerHost(server) },
            requestedTime = remember(request.createdAt) { formatShortTime(context, request.createdAt) },
        )

        FingerprintMatchConfirmationCard(
            checked = phraseConfirmed,
            enabled = actionsEnabled,
            onCheckedChange = onPhraseConfirmedChange,
        )

        ReviewDecisionActions(
            busy = busy,
            canApprove = actionsEnabled && phraseConfirmed,
            canDeny = actionsEnabled,
            onApprove = onApprove,
            onDeny = onDeny,
        )

        Spacer(Modifier.height(12.dp))
    }
}

@OptIn(ExperimentalLayoutApi::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun ReviewCountdownBanner(
    remainingMs: Long,
    progress: Float,
    urgent: Boolean,
    motion: Boolean,
) {
    val colorScheme = MaterialTheme.colorScheme
    val colorSpec = if (motion) MaterialTheme.motionScheme.fastEffectsSpec<Color>() else snap()
    val containerColor by animateColorAsState(
        targetValue = if (urgent) {
            colorScheme.errorContainer.copy(alpha = 0.62f)
        } else {
            bitwardenCardSurfaceColor()
        },
        animationSpec = colorSpec,
        label = "bwReviewTimerBg",
    )
    val accentColor by animateColorAsState(
        targetValue = if (urgent) colorScheme.error else colorScheme.primary,
        animationSpec = colorSpec,
        label = "bwReviewTimerAccent",
    )
    val countdownText = formatCountdown(remainingMs)
    val spoken = stringResource(R.string.bw_login_requests_expires_in, countdownText)

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .semantics(mergeDescendants = true) {
                contentDescription = spoken
            },
        shape = RoundedCornerShape(20.dp),
        color = containerColor,
        border = BorderStroke(
            width = 1.dp,
            color = if (urgent) {
                colorScheme.error.copy(alpha = 0.30f)
            } else {
                colorScheme.outlineVariant.copy(alpha = 0.26f)
            },
        ),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalArrangement = Arrangement.spacedBy(4.dp),
                itemVerticalAlignment = Alignment.CenterVertically,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Schedule,
                        contentDescription = null,
                        tint = accentColor,
                        modifier = Modifier.size(18.dp),
                    )
                    Text(
                        text = stringResource(R.string.bw_login_requests_expires_label),
                        style = MaterialTheme.typography.labelLarge,
                        color = if (urgent) colorScheme.onErrorContainer else colorScheme.onSurfaceVariant,
                    )
                }
                Text(
                    text = countdownText,
                    style = MaterialTheme.typography.titleMedium.copy(fontFeatureSettings = "tnum"),
                    fontWeight = FontWeight.Bold,
                    color = accentColor,
                )
            }

            if (motion) {
                LinearWavyProgressIndicator(
                    progress = { progress },
                    modifier = Modifier.fillMaxWidth(),
                    color = accentColor,
                    trackColor = colorScheme.surfaceContainerHighest,
                )
            } else {
                LinearProgressIndicator(
                    progress = { progress },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(5.dp)
                        .clip(CircleShape),
                    color = accentColor,
                    trackColor = colorScheme.surfaceContainerHighest,
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun FingerprintPhraseStageCard(
    phrase: String,
    confirmed: Boolean,
    expired: Boolean,
    motion: Boolean,
) {
    val colorScheme = MaterialTheme.colorScheme
    val colorSpec = if (motion) MaterialTheme.motionScheme.fastEffectsSpec<Color>() else snap()
    val morphProgress by animateFloatAsState(
        targetValue = if (confirmed) 1f else 0f,
        animationSpec = if (motion) MaterialTheme.motionScheme.defaultSpatialSpec() else snap(),
        label = "bwPhraseMorph",
    )
    val stageContainer by animateColorAsState(
        targetValue = when {
            expired -> colorScheme.surfaceContainerLow
            confirmed -> colorScheme.primaryContainer.copy(alpha = 0.62f)
            else -> colorScheme.primaryContainer.copy(alpha = 0.34f)
        },
        animationSpec = colorSpec,
        label = "bwPhraseStageBg",
    )
    val stageBorder by animateColorAsState(
        targetValue = when {
            expired -> colorScheme.outlineVariant.copy(alpha = 0.28f)
            confirmed -> colorScheme.primary.copy(alpha = 0.72f)
            else -> colorScheme.primary.copy(alpha = 0.24f)
        },
        animationSpec = colorSpec,
        label = "bwPhraseStageBorder",
    )

    val wordColor = colorScheme.onSurface.copy(alpha = if (expired) 0.45f else 1f)
    val hyphenColor = colorScheme.primary.copy(alpha = if (expired) 0.40f else 0.90f)
    val styledPhrase = remember(phrase, wordColor, hyphenColor) {
        buildStyledPhrase(phrase, wordColor, hyphenColor)
    }
    val wordCount = remember(phrase) {
        phrase.split('-').count { it.isNotBlank() }.coerceIn(1, 8)
    }

    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(28.dp),
        color = stageContainer,
        border = BorderStroke(if (confirmed) 1.5.dp else 1.dp, stageBorder),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                BitwardenMorphingMedallion(
                    icon = if (confirmed) Icons.Rounded.VerifiedUser else Icons.Outlined.Fingerprint,
                    containerColor = when {
                        expired -> colorScheme.surfaceContainerHighest
                        confirmed -> colorScheme.primary
                        else -> colorScheme.primaryContainer
                    },
                    contentColor = when {
                        expired -> colorScheme.onSurfaceVariant
                        confirmed -> colorScheme.onPrimary
                        else -> colorScheme.onPrimaryContainer
                    },
                    fromPolygon = MaterialShapes.Circle,
                    toPolygon = MaterialShapes.Sunny,
                    progress = { morphProgress },
                    size = 44.dp,
                    iconSize = 22.dp,
                )
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    Text(
                        text = stringResource(R.string.bw_login_requests_phrase_title),
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = if (expired) colorScheme.onSurfaceVariant else colorScheme.primary,
                        modifier = Modifier.semantics { heading() },
                    )
                    Text(
                        text = stringResource(R.string.bw_login_requests_phrase_hint),
                        style = MaterialTheme.typography.bodySmall,
                        color = colorScheme.onSurfaceVariant,
                    )
                }
            }

            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(20.dp),
                color = bitwardenCardSurfaceColor(),
                border = BorderStroke(
                    width = 1.dp,
                    color = if (confirmed) {
                        colorScheme.primary.copy(alpha = 0.25f)
                    } else {
                        colorScheme.outlineVariant.copy(alpha = 0.22f)
                    },
                ),
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 18.dp, vertical = 18.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Text(
                        text = styledPhrase,
                        style = MaterialTheme.typography.headlineSmall.copy(
                            fontWeight = FontWeight.SemiBold,
                            lineHeight = 34.sp,
                            letterSpacing = 0.15.sp,
                            lineBreak = LineBreak.Heading,
                            localeList = LocaleList("en"),
                        ),
                    )
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clearAndSetSemantics {},
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        repeat(wordCount) {
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .height(4.dp)
                                    .clip(CircleShape)
                                    .background(
                                        when {
                                            expired -> colorScheme.outlineVariant.copy(alpha = 0.35f)
                                            confirmed -> colorScheme.primary
                                            else -> colorScheme.primary.copy(alpha = 0.28f)
                                        },
                                    ),
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun RequestDetailsCard(
    device: String,
    deviceIcon: ImageVector,
    ip: String,
    email: String,
    server: String,
    requestedTime: String,
) {
    val colorScheme = MaterialTheme.colorScheme
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(BitwardenGroupOuterRadius),
        color = bitwardenCardSurfaceColor(),
        border = BorderStroke(1.dp, colorScheme.outlineVariant.copy(alpha = 0.26f)),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Text(
                text = stringResource(R.string.bw_login_requests_details_title),
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.SemiBold,
                color = colorScheme.primary,
                modifier = Modifier.semantics { heading() },
            )
            RequestDetailRow(
                icon = deviceIcon,
                label = stringResource(R.string.bw_login_requests_device_label),
                value = device,
            )
            HorizontalDivider(color = colorScheme.outlineVariant.copy(alpha = 0.24f), thickness = 1.dp)
            RequestDetailRow(
                icon = Icons.Outlined.Public,
                label = stringResource(R.string.bw_login_requests_ip_label),
                value = ip,
                tabular = true,
            )
            if (email.isNotBlank() || server.isNotBlank()) {
                HorizontalDivider(color = colorScheme.outlineVariant.copy(alpha = 0.24f), thickness = 1.dp)
                RequestDetailRow(
                    icon = Icons.Outlined.AlternateEmail,
                    label = stringResource(R.string.bw_login_requests_account_label),
                    value = email.ifBlank { server },
                    supporting = if (email.isNotBlank() && server.isNotBlank()) server else null,
                )
            }
            if (requestedTime.isNotBlank()) {
                HorizontalDivider(color = colorScheme.outlineVariant.copy(alpha = 0.24f), thickness = 1.dp)
                RequestDetailRow(
                    icon = Icons.Outlined.Schedule,
                    label = stringResource(R.string.bw_login_requests_requested_label),
                    value = requestedTime,
                    tabular = true,
                )
            }
        }
    }
}

@Composable
private fun RequestDetailRow(
    icon: ImageVector,
    label: String,
    value: String,
    supporting: String? = null,
    tabular: Boolean = false,
) {
    val colorScheme = MaterialTheme.colorScheme
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .semantics(mergeDescendants = true) {},
        verticalAlignment = Alignment.Top,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = colorScheme.onSurfaceVariant,
            modifier = Modifier
                .padding(top = 2.dp)
                .size(18.dp),
        )
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                color = colorScheme.onSurfaceVariant,
            )
            Text(
                text = value,
                style = if (tabular) {
                    MaterialTheme.typography.bodyMedium.copy(fontFeatureSettings = "tnum")
                } else {
                    MaterialTheme.typography.bodyMedium
                },
                fontWeight = FontWeight.Medium,
                color = colorScheme.onSurface,
            )
            if (!supporting.isNullOrBlank()) {
                Text(
                    text = supporting,
                    style = MaterialTheme.typography.bodySmall,
                    color = colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun FingerprintMatchConfirmationCard(
    checked: Boolean,
    enabled: Boolean,
    onCheckedChange: (Boolean) -> Unit,
) {
    val colorScheme = MaterialTheme.colorScheme
    val motion = bitwardenMotionEnabled()
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val shape = rememberBitwardenInteractiveShape(
        radii = BitwardenCornerRadii.uniform(22.dp),
        pressed = pressed && enabled,
    )
    val colorSpec = if (motion) MaterialTheme.motionScheme.fastEffectsSpec<Color>() else snap()
    val containerColor by animateColorAsState(
        targetValue = when {
            !enabled -> colorScheme.surfaceContainerLow
            checked -> colorScheme.primaryContainer.copy(alpha = 0.56f)
            else -> bitwardenCardSurfaceColor()
        },
        animationSpec = colorSpec,
        label = "bwMatchBg",
    )
    val borderColor by animateColorAsState(
        targetValue = when {
            !enabled -> colorScheme.outlineVariant.copy(alpha = 0.24f)
            checked -> colorScheme.primary
            else -> colorScheme.outline.copy(alpha = 0.45f)
        },
        animationSpec = colorSpec,
        label = "bwMatchBorder",
    )

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("bw_request_match")
            .clip(shape)
            .toggleable(
                value = checked,
                enabled = enabled,
                role = Role.Checkbox,
                interactionSource = interactionSource,
                indication = ripple(color = colorScheme.primary),
                onValueChange = onCheckedChange,
            ),
        shape = shape,
        color = containerColor,
        border = BorderStroke(if (checked && enabled) 1.5.dp else 1.dp, borderColor),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 64.dp)
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Checkbox(
                checked = checked,
                onCheckedChange = null,
                enabled = enabled,
                colors = CheckboxDefaults.colors(
                    checkedColor = colorScheme.primary,
                    checkmarkColor = colorScheme.onPrimary,
                ),
                modifier = Modifier.clearAndSetSemantics {},
            )
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Text(
                    text = stringResource(R.string.bw_login_requests_match_label),
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = colorScheme.onSurface.copy(alpha = if (enabled) 1f else 0.42f),
                )
                Text(
                    text = stringResource(R.string.bw_login_requests_match_hint),
                    style = MaterialTheme.typography.bodySmall,
                    color = colorScheme.onSurfaceVariant.copy(alpha = if (enabled) 1f else 0.42f),
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun ReviewDecisionActions(
    busy: Boolean,
    canApprove: Boolean,
    canDeny: Boolean,
    onApprove: () -> Unit,
    onDeny: () -> Unit,
) {
    val colorScheme = MaterialTheme.colorScheme
    val fontScale = LocalDensity.current.fontScale

    BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
        val stackVertically = maxWidth < 340.dp || fontScale >= 1.35f
        if (stackVertically) {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                ApproveDecisionButton(
                    busy = busy,
                    enabled = canApprove,
                    onClick = onApprove,
                    modifier = Modifier.fillMaxWidth(),
                )
                DenyDecisionButton(
                    enabled = canDeny,
                    onClick = onDeny,
                    containerColor = colorScheme.errorContainer,
                    contentColor = colorScheme.onErrorContainer,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        } else {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                DenyDecisionButton(
                    enabled = canDeny,
                    onClick = onDeny,
                    containerColor = colorScheme.errorContainer,
                    contentColor = colorScheme.onErrorContainer,
                    modifier = Modifier.weight(1f),
                )
                ApproveDecisionButton(
                    busy = busy,
                    enabled = canApprove,
                    onClick = onApprove,
                    modifier = Modifier.weight(1.25f),
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun ApproveDecisionButton(
    busy: Boolean,
    enabled: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Button(
        onClick = onClick,
        enabled = enabled,
        shapes = ButtonDefaults.shapes(),
        modifier = modifier
            .heightIn(min = 54.dp)
            .testTag("bw_request_approve"),
    ) {
        if (busy) {
            BitwardenExpressiveSpinner(
                color = LocalContentColor.current,
                modifier = Modifier.size(20.dp),
            )
        } else {
            Icon(
                imageVector = Icons.Rounded.Check,
                contentDescription = null,
                modifier = Modifier.size(19.dp),
            )
        }
        Spacer(Modifier.width(8.dp))
        Text(
            text = stringResource(R.string.bw_login_requests_approve),
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.SemiBold,
        )
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun DenyDecisionButton(
    enabled: Boolean,
    onClick: () -> Unit,
    containerColor: Color,
    contentColor: Color,
    modifier: Modifier = Modifier,
) {
    FilledTonalButton(
        onClick = onClick,
        enabled = enabled,
        shapes = ButtonDefaults.shapes(),
        colors = ButtonDefaults.filledTonalButtonColors(
            containerColor = containerColor,
            contentColor = contentColor,
        ),
        modifier = modifier
            .heightIn(min = 54.dp)
            .testTag("bw_request_deny"),
    ) {
        Icon(
            imageVector = Icons.Rounded.Close,
            contentDescription = null,
            modifier = Modifier.size(19.dp),
        )
        Spacer(Modifier.width(8.dp))
        Text(
            text = stringResource(R.string.bw_login_requests_deny),
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.SemiBold,
        )
    }
}

private fun buildStyledPhrase(
    phrase: String,
    wordColor: Color,
    hyphenColor: Color,
): AnnotatedString = buildAnnotatedString {
    val parts = phrase.split('-')
    parts.forEachIndexed { index, part ->
        withStyle(SpanStyle(color = wordColor, fontWeight = FontWeight.SemiBold)) {
            append(part)
        }
        if (index < parts.lastIndex) {
            withStyle(SpanStyle(color = hyphenColor, fontWeight = FontWeight.Normal)) {
                append("-")
            }
        }
    }
}

private fun computeRemainingProgress(
    createdAt: Long,
    expiresAt: Long,
    remainingMs: Long,
): Float {
    val totalMs = (expiresAt - createdAt).takeIf { it > 0L } ?: DEFAULT_REQUEST_LIFETIME_MS
    return (remainingMs.toFloat() / totalMs.toFloat()).coerceIn(0f, 1f)
}

private fun formatCountdown(remainingMs: Long): String {
    val totalSeconds = ((remainingMs.coerceAtLeast(0L) + 999L) / 1_000L)
    val hours = totalSeconds / 3_600L
    val minutes = (totalSeconds % 3_600L) / 60L
    val seconds = totalSeconds % 60L
    return if (hours > 0L) {
        String.format(Locale.US, "%d:%02d:%02d", hours, minutes, seconds)
    } else {
        String.format(Locale.US, "%d:%02d", minutes, seconds)
    }
}

private fun formatShortTime(context: android.content.Context, epochMs: Long): String {
    if (epochMs <= 0L) return ""
    return DateFormat.getTimeFormat(context).format(Date(epochMs))
}

private fun formatServerHost(server: String): String {
    val trimmed = server.trim()
    if (trimmed.isEmpty()) return ""
    return trimmed
        .removePrefix("https://")
        .removePrefix("http://")
        .trimEnd('/')
}

private fun deviceIconFor(device: String): ImageVector {
    val lower = device.lowercase(Locale.ROOT)
    return when {
        "ipad" in lower || "tablet" in lower -> Icons.Outlined.TabletAndroid
        "android" in lower || "ios" in lower || "iphone" in lower || "mobile" in lower || "phone" in lower ->
            Icons.Outlined.Smartphone
        "cli" in lower || "terminal" in lower -> Icons.Outlined.Terminal
        "chrome" in lower || "firefox" in lower || "safari" in lower || "edge" in lower ||
            "opera" in lower || "brave" in lower || "vivaldi" in lower || "web" in lower ||
            "browser" in lower || "extension" in lower -> Icons.Outlined.Language
        "windows" in lower || "mac" in lower || "linux" in lower || "desktop" in lower || "laptop" in lower ->
            Icons.Outlined.Laptop
        else -> Icons.Outlined.Devices
    }
}
