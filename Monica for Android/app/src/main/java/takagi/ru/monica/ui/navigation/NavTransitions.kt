package takagi.ru.monica.ui.navigation

import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.AnimatedContentTransitionScope
import androidx.navigation.NavBackStackEntry
import takagi.ru.monica.navigation.Screen

/**
 * Monica Android 导航过渡动画。短过渡让复杂编辑页先显示首帧，避免新建操作出现明显停顿。
 *
 * 进入（GoForward）：新页面从右侧 1/8 屏宽滑入 + fadeIn，
 *                   旧页面向左 1/12 屏宽滑出 + fadeOut。
 * 返回（GoBack）：  旧页面从左侧 -1/12 屏宽滑回 + fadeIn，
 *                   新页面向右 1/8 屏宽滑出 + fadeOut。
 *
 * easing 使用 CubicBezierEasing(0.6, 0.0, 0.4, 1.0)，与 Keyguard 一致。
 */

private const val DURATION_FORWARD = 170
private const val DURATION_BACK = 150
internal const val EASY_NOTES_FADE_DURATION = 160
internal const val EASY_NOTES_SCALE_DURATION = 180
internal const val EASY_NOTES_INITIAL_SCALE = 0.98f

private val navEasing = CubicBezierEasing(0.6f, 0.0f, 0.4f, 1.0f)

private fun AnimatedContentTransitionScope<NavBackStackEntry>.isDetailEditorSwitch(): Boolean {
    val from = initialState.destination.route
    val to = targetState.destination.route
    return (from == Screen.PasswordDetail.route && to == Screen.AddEditPassword.route) ||
        (from == Screen.AddEditPassword.route && to == Screen.PasswordDetail.route)
}

internal fun AnimatedContentTransitionScope<NavBackStackEntry>.passwordPageEnter() =
    if (isDetailEditorSwitch()) EnterTransition.None else easyNotesScreenEnter()

internal fun AnimatedContentTransitionScope<NavBackStackEntry>.passwordPageExit() =
    if (isDetailEditorSwitch()) ExitTransition.None else easyNotesScreenExit()

private fun <T> tweenForward() = tween<T>(durationMillis = DURATION_FORWARD, easing = navEasing)
private fun <T> tweenBack() = tween<T>(durationMillis = DURATION_BACK, easing = navEasing)
private fun <T> tweenFadeOut() = tween<T>(durationMillis = DURATION_FORWARD / 2, easing = navEasing)

/** 子页面进入：从右侧 1/8 屏宽滑入 + fadeIn。 */
fun slideInFromRight(direction: Int = 1): EnterTransition =
    slideInHorizontally(
        animationSpec = tweenForward(),
        initialOffsetX = { fullWidth -> fullWidth / 8 * direction },
    ) + fadeIn(animationSpec = tweenBack())

/** 子页面返回时退出：向右 1/8 屏宽滑出 + fadeOut。 */
fun slideOutToRight(direction: Int = 1): ExitTransition =
    slideOutHorizontally(
        animationSpec = tweenBack(),
        targetOffsetX = { fullWidth -> fullWidth / 8 * direction },
    ) + fadeOut(animationSpec = tweenFadeOut())

/** 列表页退出：向左 1/12 屏宽滑出 + fadeOut（配合子页面进入）。 */
fun parallaxExitToLeft(direction: Int = 1): ExitTransition =
    slideOutHorizontally(
        animationSpec = tweenForward(),
        targetOffsetX = { fullWidth -> -fullWidth / 12 * direction },
    ) + fadeOut(animationSpec = tweenFadeOut())

/** 列表页返回时进入：从左侧 -1/12 屏宽滑回 + fadeIn。 */
fun parallaxEnterFromLeft(direction: Int = 1): EnterTransition =
    slideInHorizontally(
        animationSpec = tweenBack(),
        initialOffsetX = { fullWidth -> -fullWidth / 12 * direction },
    ) + fadeIn(animationSpec = tweenBack())

/** EasyNotes 风格页面进入：从 0.9 缩放到 1，同时淡入。 */
fun easyNotesScreenEnter(): EnterTransition =
    fadeIn(animationSpec = tween(EASY_NOTES_FADE_DURATION)) +
        scaleIn(
            initialScale = EASY_NOTES_INITIAL_SCALE,
            animationSpec = tween(EASY_NOTES_SCALE_DURATION)
        )

/** EasyNotes 风格页面退出：从 1 缩到 0.9，同时淡出。 */
fun easyNotesScreenExit(): ExitTransition =
    fadeOut(animationSpec = tween(EASY_NOTES_FADE_DURATION)) +
        scaleOut(
            targetScale = EASY_NOTES_INITIAL_SCALE,
            animationSpec = tween(EASY_NOTES_SCALE_DURATION)
        )
