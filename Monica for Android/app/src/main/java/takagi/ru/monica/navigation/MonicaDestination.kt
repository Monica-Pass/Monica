package takagi.ru.monica.navigation

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContentScope
import androidx.compose.animation.AnimatedContentTransitionScope
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.navigation.NamedNavArgument
import androidx.navigation.NavBackStackEntry
import androidx.navigation.NavGraphBuilder
import androidx.navigation.NavHostController
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState

/** Null delegates predictive gestures to NavHost. A normal BackHandler receives only completion. */
internal val LocalCommitOnlyBack = compositionLocalOf<NavHostController?> { null }

internal fun NavGraphBuilder.monicaDestination(
    route: String,
    arguments: List<NamedNavArgument> = emptyList(),
    enterTransition: (AnimatedContentTransitionScope<NavBackStackEntry>.() -> EnterTransition?)? = null,
    exitTransition: (AnimatedContentTransitionScope<NavBackStackEntry>.() -> ExitTransition?)? = null,
    popEnterTransition: (AnimatedContentTransitionScope<NavBackStackEntry>.() -> EnterTransition?)? = enterTransition,
    popExitTransition: (AnimatedContentTransitionScope<NavBackStackEntry>.() -> ExitTransition?)? = exitTransition,
    content: @Composable AnimatedContentScope.(NavBackStackEntry) -> Unit,
) = composable(route, arguments, enterTransition = enterTransition, exitTransition = exitTransition,
    popEnterTransition = popEnterTransition, popExitTransition = popExitTransition) { entry ->
    // Register before the screen so its own search, selection and editor handlers take priority.
    val controller = LocalCommitOnlyBack.current
    val current = controller?.currentBackStackEntryAsState()?.value
    BackHandler(enabled = current === entry && controller?.previousBackStackEntry != null) {
        if (controller?.currentBackStackEntry === entry) controller.popBackStack()
    }
    content(entry)
}
