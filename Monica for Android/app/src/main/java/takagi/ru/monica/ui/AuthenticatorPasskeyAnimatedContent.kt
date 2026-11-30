package takagi.ru.monica.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.key
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.dp
import takagi.ru.monica.ui.components.LocalExpansionAnimationsEnabled
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.ui.Modifier
import takagi.ru.monica.ui.main.navigation.BottomNavItem
import takagi.ru.monica.ui.navigation.parallaxEnterFromLeft
import takagi.ru.monica.ui.navigation.parallaxExitToLeft
import takagi.ru.monica.ui.navigation.slideInFromRight
import takagi.ru.monica.ui.navigation.slideOutToRight

@Composable
internal fun AuthenticatorPasskeyAnimatedContent(
    currentTab: BottomNavItem,
    modifier: Modifier = Modifier,
    content: @Composable (BottomNavItem) -> Unit
) {
    val saveableStateHolder = rememberSaveableStateHolder()

    val motion = LocalExpansionAnimationsEnabled.current
    // Remember the last committed tab without recomposing or replaying the first screen.
    val lastTab = remember { arrayOf(currentTab) }
    val entering = remember(currentTab) { lastTab[0] != currentTab && motion }
    SideEffect { lastTab[0] = currentTab }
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
                    content(targetTab)
                }
            }
        )
    } else {
        key(currentTab.key) {
            val progress = remember { Animatable(if (entering && motion) 0f else 1f) }
            LaunchedEffect(motion) {
                if (!motion) progress.snapTo(1f)
                else if (progress.value < 1f) progress.animateTo(1f, tween(160))
            }
            Box(modifier.graphicsLayer {
                val remaining = if (motion) 1f - progress.value else 0f
                alpha = 1f - 0.16f * remaining
                translationY = 6.dp.toPx() * remaining
            }) {
                saveableStateHolder.SaveableStateProvider(currentTab.key) {
                    content(currentTab)
                }
            }
        }
    }
}

private fun BottomNavItem.isAuthenticatorPasskeyTab(): Boolean =
    this == BottomNavItem.Authenticator || this == BottomNavItem.Passkey
