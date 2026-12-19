package design.monica.details.bitwardendesign

import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.ui.platform.testTag
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import design.monica.details.R
import design.monica.details.approvaldesign.ApprovalMorphingBadge
import design.monica.details.approvaldesign.ApprovalExpressiveSpinner
import design.monica.details.approvaldesign.LocalApprovalMotionEnabled
import design.monica.details.approvaldesign.staticGroupedShape
import kotlinx.coroutines.delay
import takagi.ru.monica.bitwarden.ui.*
import takagi.ru.monica.ui.components.animateMonicaContentSize

@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun BitwardenLogin(
    initialError: Boolean,
    onBack: () -> Unit,
    onContinue: () -> Unit,
    onServer: () -> Unit,
    server: String,
    onRegister: () -> Unit,
    onHint: () -> Unit,
) {
    val cs = MaterialTheme.colorScheme
    val focusManager = LocalFocusManager.current
    val motionEnabled = LocalApprovalMotionEnabled.current

    var email by remember(initialError) { mutableStateOf(if (initialError) "alex@example.com" else "") }
    var password by remember(initialError) { mutableStateOf(if (initialError) "example-only" else "") }
    var passwordVisible by remember { mutableStateOf(false) }
    var showError by remember(initialError) { mutableStateOf(initialError) }
    var failedOnce by remember(initialError) { mutableStateOf(initialError) }
    var submitting by remember { mutableStateOf(false) }
    var securityExpanded by remember { mutableStateOf(false) }
    val securityMotion = rememberBitwardenVaultMotion(securityExpanded)
    val errorMotion = rememberBitwardenVaultMotion(showError)
    val toggleSecurity = { securityExpanded = !securityExpanded }

    fun reset() {
        password = ""
        passwordVisible = false
        showError = false
        focusManager.clearFocus()
    }

    val submit: () -> Unit = {
        if (!submitting && email.isNotBlank() && password.isNotBlank()) {
            focusManager.clearFocus()
            showError = false
            submitting = true
        }
    }

    LaunchedEffect(submitting) {
        if (!submitting) return@LaunchedEffect
        delay(if (motionEnabled) 650L else 120L)
        submitting = false
        if (!failedOnce) {
            failedOnce = true
            showError = true
        } else {
            onContinue()
        }
    }

    val buttonCorner by animateDpAsState(
        targetValue = if (submitting) 16.dp else 28.dp,
        animationSpec = if (motionEnabled) spring(dampingRatio = 0.72f, stiffness = 460f) else snap(),
        label = "bwlButtonCorner",
    )
    val fieldColors = TextFieldDefaults.colors(
        focusedContainerColor = cs.primaryContainer.copy(alpha = 0.45f),
        unfocusedContainerColor = cs.surfaceContainerLow,
        focusedIndicatorColor = Color.Transparent,
        unfocusedIndicatorColor = Color.Transparent,
        errorIndicatorColor = Color.Transparent,
        disabledIndicatorColor = Color.Transparent,
        errorContainerColor = cs.errorContainer.copy(alpha = 0.25f),
    )

    Scaffold(
        containerColor = cs.surface,
        topBar = {
            TopAppBar(
                title = {},
                navigationIcon = {
                    FilledTonalIconButton(onClick = onBack, modifier = Modifier.padding(start = 4.dp)) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, stringResource(R.string.bwl_back))
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = Color.Transparent),
            )
        },
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .consumeWindowInsets(innerPadding)
                .imePadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 12.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                ApprovalMorphingBadge(
                    icon = Icons.Rounded.Shield,
                    active = submitting || showError,
                    inactivePolygon = MaterialShapes.Cookie9Sided,
                    activePolygon = MaterialShapes.SoftBurst,
                    activeContainer = cs.tertiaryContainer,
                    activeContent = cs.onTertiaryContainer,
                    inactiveContainer = cs.primaryContainer,
                    inactiveContent = cs.onPrimaryContainer,
                    size = 62.dp,
                    iconSize = 29.dp,
                )
                Text(
                    text = stringResource(R.string.bwl_title),
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.Bold,
                    color = cs.onSurface,
                    modifier = Modifier.weight(1f),
                )
            }

            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                GroupedActionRow(
                    title = stringResource(R.string.bwl_server),
                    subtitle = server,
                    icon = Icons.Rounded.Cloud,
                    shape = staticGroupedShape(0, 2),
                    badgeContainer = cs.secondaryContainer,
                    badgeContent = cs.onSecondaryContainer,
                    enabled = !submitting,
                    onClick = {
                        reset()
                        onServer()
                    },
                )
                Surface(shape = staticGroupedShape(1, 2), color = cs.surfaceContainer, modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(0.dp)) {
                        TextField(
                            value = email,
                            onValueChange = { email = it; showError = false },
                            label = { Text(stringResource(R.string.bwl_email)) },
                            leadingIcon = { Icon(Icons.Rounded.Email, null) },
                            singleLine = true,
                            enabled = !submitting,
                            shape = RoundedCornerShape(16.dp),
                            colors = fieldColors,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email, imeAction = ImeAction.Next),
                            keyboardActions = KeyboardActions(onNext = { focusManager.moveFocus(FocusDirection.Down) }),
                            modifier = Modifier.fillMaxWidth().testTag("email"),
                        )
                        Spacer(Modifier.height(6.dp))
                        TextField(
                            value = password,
                            onValueChange = { password = it; showError = false },
                            label = { Text(stringResource(R.string.bwl_password)) },
                            leadingIcon = { Icon(Icons.Rounded.Key, null) },
                            trailingIcon = {
                                IconButton(onClick = { passwordVisible = !passwordVisible }) {
                                    Icon(
                                        if (passwordVisible) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                                        stringResource(if (passwordVisible) R.string.bwl_hide else R.string.bwl_show),
                                    )
                                }
                            },
                            visualTransformation = if (passwordVisible) VisualTransformation.None else PasswordVisualTransformation(),
                            isError = showError,
                            singleLine = true,
                            enabled = !submitting,
                            shape = RoundedCornerShape(16.dp),
                            colors = fieldColors,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password, imeAction = ImeAction.Done),
                            keyboardActions = KeyboardActions(onDone = { submit() }),
                            modifier = Modifier.fillMaxWidth().testTag("password"),
                        )
                        BitwardenExpandableSection(errorMotion) {
                            Surface(
                                shape = RoundedCornerShape(16.dp),
                                color = cs.errorContainer.copy(alpha = .48f),
                                modifier = Modifier.fillMaxWidth().padding(top = 6.dp)
                                    .bitwardenActionEntrance(errorMotion).testTag("error"),
                            ) {
                                Row(
                                    modifier = Modifier.padding(12.dp),
                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Icon(Icons.Rounded.ErrorOutline, null, tint = cs.onErrorContainer)
                                    Text(stringResource(R.string.bwl_error), style = MaterialTheme.typography.bodyMedium, color = cs.onErrorContainer)
                                }
                            }
                        }
                        Spacer(Modifier.height(12.dp))
                        Button(
                            onClick = submit,
                            enabled = !submitting && email.isNotBlank() && password.isNotBlank(),
                            shape = RoundedCornerShape(buttonCorner),
                            modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp).testTag("submit"),
                        ) {
                            if (submitting) {
                                ApprovalExpressiveSpinner(color = cs.primary, modifier = Modifier.size(22.dp))
                                Spacer(Modifier.width(10.dp))
                            }
                            Text(stringResource(R.string.bwl_login), style = MaterialTheme.typography.titleMedium)
                        }
                    }
                }
            }

            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                GroupedActionRow(
                    stringResource(R.string.bwl_register), null, Icons.Rounded.PersonAdd, staticGroupedShape(0, 2),
                    cs.tertiaryContainer, cs.onTertiaryContainer, { reset(); onRegister() }, !submitting,
                )
                GroupedActionRow(
                    stringResource(R.string.bwl_hint), null, Icons.Rounded.Lightbulb, staticGroupedShape(1, 2),
                    cs.secondaryContainer, cs.onSecondaryContainer, { reset(); onHint() }, !submitting,
                )
            }

            Surface(
                onClick = toggleSecurity,
                shape = RoundedCornerShape(24.dp),
                color = cs.surfaceContainerLow,
                modifier = Modifier.fillMaxWidth().testTag("security"),
            ) {
                Column(modifier = Modifier.padding(start = 14.dp, end = 6.dp, top = 6.dp, bottom = 6.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        ApprovalMorphingBadge(
                            icon = Icons.Rounded.Lock,
                            active = securityExpanded,
                            inactivePolygon = MaterialShapes.Circle,
                            activePolygon = MaterialShapes.Clover4Leaf,
                            activeContainer = cs.tertiaryContainer,
                            activeContent = cs.onTertiaryContainer,
                            inactiveContainer = cs.surfaceContainerHighest,
                            inactiveContent = cs.onSurfaceVariant,
                            size = 38.dp,
                            iconSize = 19.dp,
                        )
                        Text(
                            text = stringResource(R.string.bwl_security),
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.weight(1f).bitwardenIdentityMotion(securityMotion),
                        )
                        BitwardenVaultToggleButton(securityExpanded, securityMotion, toggleSecurity)
                    }
                    BitwardenExpandableSection(securityMotion) {
                        Text(
                            text = stringResource(R.string.bwl_explanation),
                            style = MaterialTheme.typography.bodyMedium,
                            color = cs.onSurfaceVariant,
                            modifier = Modifier.bitwardenActionEntrance(securityMotion)
                                .padding(top = 6.dp, start = 4.dp, end = 12.dp, bottom = 10.dp),
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun GroupedActionRow(
    title: String,
    subtitle: String?,
    icon: ImageVector,
    shape: Shape,
    badgeContainer: Color,
    badgeContent: Color,
    onClick: () -> Unit,
    enabled: Boolean = true,
) {
    Surface(onClick = onClick, enabled = enabled, shape = shape, color = MaterialTheme.colorScheme.surfaceContainer, modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            ApprovalMorphingBadge(
                icon = icon,
                active = subtitle != null,
                inactivePolygon = MaterialShapes.Circle,
                activePolygon = MaterialShapes.Clover4Leaf,
                activeContainer = badgeContainer,
                activeContent = badgeContent,
                inactiveContainer = badgeContainer,
                inactiveContent = badgeContent,
                size = 38.dp,
                iconSize = 19.dp,
            )
            Column(modifier = Modifier.weight(1f).animateMonicaContentSize()) {
                Text(
                    text = title,
                    style = if (subtitle == null) MaterialTheme.typography.titleSmall else MaterialTheme.typography.labelMedium,
                    color = if (subtitle == null) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
                )
                if (subtitle != null) {
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}
