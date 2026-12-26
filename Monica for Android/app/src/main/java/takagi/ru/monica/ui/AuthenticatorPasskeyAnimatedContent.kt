package takagi.ru.monica.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.togetherWith
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.EaseOutQuad
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.dp
import takagi.ru.monica.ui.animation.HighRefreshDuringMotion
import takagi.ru.monica.ui.components.localExpressiveMotionEnabled
import takagi.ru.monica.ui.main.navigation.BottomNavItem
import takagi.ru.monica.ui.navigation.parallaxEnterFromLeft
import takagi.ru.monica.ui.navigation.parallaxExitToLeft
import takagi.ru.monica.ui.navigation.slideInFromRight
import takagi.ru.monica.ui.navigation.slideOutToRight

// Applied below page-owned toolbars and pinned status rows, once per list viewport.
internal val LocalDockListMotion = compositionLocalOf<Modifier> { Modifier }

@Composable
internal fun AuthenticatorPasskeyAnimatedContent(
    currentTab: BottomNavItem,
    modifier: Modifier = Modifier,
    content: @Composable (BottomNavItem) -> Unit
) {
    val saveableStateHolder = rememberSaveableStateHolder()

    val motion = localExpressiveMotionEnabled()
    // Remember the last committed tab without recomposing or replaying the first screen.
    val lastTab = remember { arrayOf(currentTab) }
    var entering by remember(currentTab, motion) {
        val previous = lastTab[0]
        val directional = previous.isAuthenticatorPasskeyTab() && currentTab.isAuthenticatorPasskeyTab()
        mutableStateOf(motion && previous != currentTab && !directional)
    }
    SideEffect { lastTab[0] = currentTab }
    val listMotion = if (entering) {
        val progress = remember(currentTab) { Animatable(0f) }
        HighRefreshDuringMotion(active = true, enabled = motion)
        LaunchedEffect(progress) {
            progress.animateTo(1f, tween(280, easing = EaseOutQuad))
            entering = false
        }
        remember(progress) {
            Modifier.clipToBounds().graphicsLayer {
                // Only invalidate the layer, never remeasure the list for an entry frame.
                translationY = -16.dp.toPx() * (1f - progress.value)
            }
        }
    } else Modifier

    if (currentTab.isAuthenticatorPasskeyTab()) {
        AnimatedContent(
            targetState = currentTab,
            modifier = modifier,
            transitionSpec = {
                when {
                    !motion -> EnterTransition.None togetherWith ExitTransition.None
                    initialState == BottomNavItem.Authenticator && targetState == BottomNavItem.Passkey ->
                        (slideInFromRight() togetherWith parallaxExitToLeft()).using(
                            SizeTransform(clip = false)
                        )

                    initialState == BottomNavItem.Passkey && targetState == BottomNavItem.Authenticator ->
                        (parallaxEnterFromLeft() togetherWith slideOutToRight()).using(
                            SizeTransform(clip = false)
                        )

                    else -> EnterTransition.None togetherWith ExitTransition.None
                }
            },
            contentKey = BottomNavItem::key,
            label = "authenticator_passkey_switch",
            content = { targetTab ->
                saveableStateHolder.SaveableStateProvider(targetTab.key) {
                    CompositionLocalProvider(LocalDockListMotion provides listMotion) {
                        content(targetTab)
                    }
                }
            }
        )
    } else {
        key(currentTab.key) {
            Box(modifier) {
                saveableStateHolder.SaveableStateProvider(currentTab.key) {
                    CompositionLocalProvider(LocalDockListMotion provides listMotion) {
                        content(currentTab)
                    }
                }
            }
        }
    }
}

private fun BottomNavItem.isAuthenticatorPasskeyTab(): Boolean =
    this == BottomNavItem.Authenticator || this == BottomNavItem.Passkey
