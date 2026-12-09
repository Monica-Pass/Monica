package takagi.ru.monica.ui.screens

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalResources
import takagi.ru.monica.utils.StringResolver

@Composable
internal fun rememberScreenStrings(): StringResolver {
    val resources = LocalResources.current
    val latestResources = rememberUpdatedState(resources)
    val configuration = LocalConfiguration.current
    // Recompose labels and cached models on configuration changes. Callbacks already in flight
    // resolve their feedback against the latest resources without restarting the operation.
    return remember(resources, configuration) {
        StringResolver { id, arguments ->
            if (arguments.isEmpty()) latestResources.value.getString(id)
            else latestResources.value.getString(id, *arguments)
        }
    }
}
