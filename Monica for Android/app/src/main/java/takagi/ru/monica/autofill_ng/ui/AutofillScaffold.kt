package takagi.ru.monica.autofill_ng.ui

import android.graphics.drawable.Drawable
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.indication
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import com.google.accompanist.drawablepainter.rememberDrawablePainter
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import takagi.ru.monica.R
import takagi.ru.monica.autofill_ng.AutofillRequestContextPolicy
import takagi.ru.monica.autofill_ng.core.AutofillLogger
import takagi.ru.monica.ui.screens.rememberScreenStrings

/**
 * 自动填充布局骨架
 * 参考 Keyguard 的 ExtensionScaffold 设计，采用 M3 Expressive 色阶与横竖屏自适应圆角。
 *
 * 顶部: 柔和色调的 Header 区域（surfaceContainerHigh）
 * 底部: 顶部圆角的内容区域（background）
 *
 * @param topBar 顶部栏内容
 * @param content 主内容区域
 */
@Composable
fun AutofillScaffold(
    topBar: @Composable () -> Unit,
    content: @Composable () -> Unit
) {
    val compactHeight = LocalConfiguration.current.screenHeightDp <= 500
    val sheetCorner = if (compactHeight) 22.dp else 26.dp

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.surfaceContainerHigh)
            .statusBarsPadding()
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp)
        ) {
            topBar()
        }

        val shape = RoundedCornerShape(
            topStart = sheetCorner,
            topEnd = sheetCorner,
            bottomStart = 0.dp,
            bottomEnd = 0.dp
        )
        Box(
            modifier = Modifier
                .clip(shape)
                .background(MaterialTheme.colorScheme.background)
                .fillMaxSize()
                .navigationBarsPadding()
        ) {
            content()
        }
    }
}

/**
 * AutofillScaffold 的简化版本
 * 自动显示应用图标和名称，适用于添加密码页面
 *
 * @param packageName 应用包名
 * @param webDomain 网站域名
 * @param appIcon 应用图标
 * @param appName 应用名称
 * @param showClose 是否显示关闭按钮
 * @param onClose 关闭按钮回调
 */
@Composable
fun AutofillScaffold(
    packageName: String?,
    webDomain: String?,
    appIcon: Drawable? = null,
    appName: String? = null,
    showClose: Boolean = false,
    onClose: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit
) {
    val compactHeight = LocalConfiguration.current.screenHeightDp <= 500
    AutofillScaffold(
        topBar = {
            Row(
                modifier = modifier
                    .fillMaxWidth()
                    .padding(vertical = if (compactHeight) 4.dp else 8.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(modifier = Modifier.weight(1f)) {
                    AppInfo(
                        packageName = packageName,
                        webDomain = webDomain,
                        appIcon = appIcon,
                        appName = appName,
                        compact = compactHeight
                    )
                }

                if (showClose && onClose != null) {
                    AutofillClosePillButton(
                        onClick = onClose,
                        compact = compactHeight
                    )
                }
            }
        },
        content = content
    )
}

/**
 * 自动填充顶部信息栏
 * 显示：应用/网站信息 + M3E 风格关闭按钮（保持 48dp 触控区）
 */
@Composable
fun AutofillHeader(
    title: String,
    username: String? = null,
    password: String? = null,
    applicationId: String? = null,
    webDomain: String? = null,
    appIcon: android.graphics.drawable.Drawable? = null,
    appName: String? = null,
    onClose: () -> Unit
) {
    val compactHeight = LocalConfiguration.current.screenHeightDp <= 500
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = if (compactHeight) 4.dp else 8.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(
                modifier = Modifier.weight(1f)
            ) {
                AppInfo(
                    packageName = applicationId,
                    webDomain = webDomain,
                    appIcon = appIcon,
                    appName = appName,
                    compact = compactHeight
                )
            }

            AutofillClosePillButton(
                onClick = onClose,
                compact = compactHeight
            )
        }

        // 如果有捕获的凭据信息，显示预览（仅在保存模式下）
        if (!username.isNullOrEmpty() || !password.isNullOrEmpty()) {
            Spacer(modifier = Modifier.height(if (compactHeight) 8.dp else 10.dp))
            HorizontalDivider(
                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)
            )
            Spacer(modifier = Modifier.height(6.dp))

            if (!username.isNullOrEmpty()) {
                TwoColumnRow(
                    title = stringResource(R.string.autofill_username),
                    value = username.toSafeComposeText()
                )
            }

            if (!password.isNullOrEmpty()) {
                TwoColumnRow(
                    title = stringResource(R.string.autofill_password),
                    value = colorizePassword(password.toSafeComposeText())
                )
            }
        }
    }
}

@Composable
private fun AutofillClosePillButton(
    onClick: () -> Unit,
    compact: Boolean,
    modifier: Modifier = Modifier,
) {
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val pillShape = rememberAutofillInteractiveShape(
        radii = AutofillCornerRadii.uniform(18.dp),
        pressed = pressed,
        pressedRadius = 10.dp,
    )
    Box(
        modifier = modifier
            .heightIn(min = 48.dp)
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                role = Role.Button,
                onClick = onClick,
            ),
        contentAlignment = Alignment.Center,
    ) {
        Surface(
            modifier = Modifier
                .heightIn(min = if (compact) 34.dp else 36.dp)
                .clip(pillShape)
                .indication(interactionSource, ripple(bounded = true)),
            shape = pillShape,
            color = MaterialTheme.colorScheme.surfaceContainerHighest,
            contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp),
            ) {
                Icon(
                    imageVector = Icons.Outlined.Close,
                    contentDescription = null,
                    modifier = Modifier.size(16.dp),
                )
                Text(
                    text = stringResource(R.string.close),
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Medium,
                    maxLines = 1,
                    softWrap = false,
                )
            }
        }
    }
}

/**
 * 两列布局行
 */
@Composable
private fun TwoColumnRow(
    title: String,
    value: CharSequence,
    isSecondary: Boolean = false
) {
    val contentColor = if (isSecondary) {
        MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f)
    } else {
        MaterialTheme.colorScheme.onSurfaceVariant
    }

    val textStyle = if (isSecondary) {
        MaterialTheme.typography.bodySmall
    } else {
        MaterialTheme.typography.bodyMedium
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 2.dp),
        verticalAlignment = Alignment.Top
    ) {
        Text(
            text = title,
            style = textStyle,
            fontWeight = FontWeight.Medium,
            color = contentColor,
            modifier = Modifier.widthIn(max = 80.dp)
        )

        Spacer(modifier = Modifier.width(16.dp))

        when (value) {
            is String -> Text(
                text = value.toSafeComposeText(),
                style = textStyle,
                color = contentColor,
                overflow = TextOverflow.Ellipsis,
                maxLines = 1,
                modifier = Modifier.weight(1f)
            )
            is AnnotatedString -> Text(
                text = value,
                style = textStyle,
                overflow = TextOverflow.Ellipsis,
                maxLines = 1,
                modifier = Modifier.weight(1f)
            )
        }
    }
}

/**
 * 密码彩色化显示
 * 数字使用主色，特殊字符使用第三色，字母使用普通颜色
 * 参考 Keyguard 的密码显示风格
 */
@Composable
fun colorizePassword(password: String): AnnotatedString {
    val digitColor = MaterialTheme.colorScheme.primary
    val specialColor = MaterialTheme.colorScheme.tertiary
    val normalColor = MaterialTheme.colorScheme.onSurfaceVariant

    return buildAnnotatedString {
        password.forEach { char ->
            val color = when {
                char.isDigit() -> digitColor
                !char.isLetterOrDigit() -> specialColor
                else -> normalColor
            }
            withStyle(SpanStyle(color = color)) {
                append(char)
            }
        }
    }
}

/**
 * 密码彩色化显示（别名，保持兼容性）
 */
@Composable
fun colorizePasswordString(password: String): AnnotatedString {
    return colorizePassword(password)
}

/**
 * AppInfo 组件
 * 显示应用图标和名称/包名，或网站域名，横屏短视口自动压缩为紧凑两行以释放列表空间。
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun AppInfo(
    packageName: String?,
    webDomain: String?,
    appIcon: Drawable? = null,
    appName: String? = null,
    compact: Boolean = false,
) {
    val context = LocalContext.current
    val screenStrings = rememberScreenStrings()
    val fontScale = LocalDensity.current.fontScale

    val appContext = context.applicationContext
    val resolvedAppInfo by produceState<Pair<Drawable?, String?>>(
        initialValue = appIcon to appName,
        appContext,
        packageName,
        appIcon,
        appName
    ) {
        if (appIcon != null || appName != null) {
            value = appIcon to appName
        } else if (packageName != null) {
            value = withContext(Dispatchers.IO) {
                runCatching {
                    val pm = appContext.packageManager
                    val appInfo = pm.getApplicationInfo(packageName, 0)
                    val icon = pm.getApplicationIcon(appInfo)
                    val name = pm.getApplicationLabel(appInfo).toString()
                    icon to name
                }.getOrDefault(null to null)
            }
        } else {
            value = null to null
        }
    }
    val (resolvedIcon, resolvedName) = resolvedAppInfo
    val resolvedMainTitle = (webDomain
        ?: resolvedName
        ?: packageName?.substringAfterLast('.')?.replaceFirstChar { it.uppercaseChar() }
        ?: screenStrings.get(R.string.app_name))
    LaunchedEffect(packageName, webDomain, appName, resolvedName, resolvedIcon, resolvedMainTitle) {
        AutofillLogger.i(
            "PICKER_UI",
            "Header app info diagnostics",
            metadata = mapOf(
                "packageName" to (packageName ?: "none"),
                "webDomain" to (webDomain ?: "none"),
                "providedAppName" to (appName ?: "none"),
                "resolvedAppName" to (resolvedName ?: "none"),
                "hasResolvedIcon" to (resolvedIcon != null),
                "resolvedMainTitle" to resolvedMainTitle,
            )
        )
    }

    val medallionSize = if (compact) 38.dp else 42.dp
    val medallionShape = MaterialShapes.Cookie6Sided.toShape()
    val innerIconSize = if (compact) 24.dp else 26.dp
    val innerIconShape = RoundedCornerShape(if (compact) 6.dp else 7.dp)
    val mainTitle = resolvedMainTitle.toSafeComposeText()
    val isBrowser = packageName?.let(AutofillRequestContextPolicy::isKnownBrowser) == true
    val targetLabel = stringResource(if (webDomain != null || isBrowser) R.string.autofill_for_website else R.string.autofill_for_app)
    val detailSubtitle: String? = when {
        webDomain != null -> {
            val subTitle = resolvedName ?: packageName
            subTitle?.let {
                stringResource(R.string.autofill_source_with_value, it.toSafeComposeText())
            }
        }
        isBrowser -> stringResource(R.string.autofill_browser_domain_unavailable)
        packageName != null && resolvedName != null && packageName != resolvedName -> {
            packageName.toSafeComposeText()
        }
        else -> null
    }
    val useInlineCompactMeta = compact && fontScale < 1.35f

    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        if (resolvedIcon != null) {
            Surface(
                modifier = Modifier.size(medallionSize),
                shape = medallionShape,
                color = MaterialTheme.colorScheme.surfaceContainerHighest,
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Image(
                        painter = rememberDrawablePainter(drawable = resolvedIcon),
                        contentDescription = null,
                        modifier = Modifier
                            .size(innerIconSize)
                            .clip(innerIconShape),
                    )
                }
            }
        } else {
            val displayText = (webDomain
                ?: resolvedName
                ?: packageName?.substringAfterLast('.')
                ?: stringResource(R.string.app_name)).toSafeComposeText()
            val initial = displayText.firstOrNull()?.uppercaseChar() ?: 'M'

            Surface(
                modifier = Modifier.size(medallionSize),
                shape = medallionShape,
                color = MaterialTheme.colorScheme.primaryContainer,
                contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Text(
                        text = initial.toString(),
                        style = if (compact) MaterialTheme.typography.titleSmall else MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                    )
                }
            }
        }

        Column(verticalArrangement = Arrangement.spacedBy(1.dp)) {
            if (useInlineCompactMeta) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Text(
                        text = mainTitle,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        overflow = TextOverflow.Ellipsis,
                        maxLines = 1,
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.weight(1f, fill = false),
                    )
                    if (!detailSubtitle.isNullOrBlank()) {
                        Text(
                            text = "· $detailSubtitle",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.78f),
                            overflow = TextOverflow.Ellipsis,
                            maxLines = 1,
                            modifier = Modifier.weight(1f, fill = false),
                        )
                    }
                }
                Text(
                    text = targetLabel,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.76f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            } else {
                Text(
                    text = targetLabel,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.76f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )

                Text(
                    text = mainTitle,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    overflow = TextOverflow.Ellipsis,
                    maxLines = 1,
                    color = MaterialTheme.colorScheme.onSurface,
                )

                if (!detailSubtitle.isNullOrBlank()) {
                    Text(
                        text = detailSubtitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.74f),
                        overflow = TextOverflow.Ellipsis,
                        maxLines = 1,
                    )
                }
            }
        }
    }
}
