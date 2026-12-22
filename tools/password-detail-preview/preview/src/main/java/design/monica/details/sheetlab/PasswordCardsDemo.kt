package design.monica.details.sheetlab

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import design.monica.details.R

private data class Sample(
    val name: String,
    val account: String? = null,
    val labels: List<String> = emptyList(),
    val icon: ImageVector? = null,
    val key: Boolean = false,
    val otp: Boolean = false,
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun PasswordCardsDemo(onBack: () -> Unit) {
    val work = stringResource(R.string.pc_work)
    val personal = stringResource(R.string.pc_personal)
    val shared = stringResource(R.string.pc_shared)
    val finance = stringResource(R.string.pc_finance)
    val samples = listOf(
        Sample(stringResource(R.string.pc_internal), labels = listOf("vghb"), key = true),
        Sample("Google", "lin@example.com", listOf(personal, stringResource(R.string.pc_travel)), key = true),
        Sample("GitHub", "lin-dev", listOf(work, stringResource(R.string.pc_dev), shared,
            stringResource(R.string.pc_long), stringResource(R.string.pc_archive)), Icons.Rounded.Code, key = true, otp = true),
        Sample(stringResource(R.string.pc_router), icon = Icons.Rounded.Wifi),
        Sample("Microsoft 365", "studio@example.org", listOf(work, shared), otp = true),
        Sample(stringResource(R.string.pc_bank), "•••• 6812", listOf(finance, personal), Icons.Rounded.AccountBalance),
        Sample("Proton Mail", "lin@example.net", icon = Icons.Rounded.Mail),
        Sample("GitHub Enterprise Cloud", "long-account-name@example.org", listOf(stringResource(R.string.pc_long), work, shared), Icons.Rounded.Code, otp = true),
    )
    val additionalAccounts = listOf(
        Sample("Google", "studio@example.org", listOf(work, shared), otp = true),
        Sample("Google", "family@example.net", listOf(personal), key = true),
    )
    val entries = samples + additionalAccounts
    var stackOpen by rememberSaveable { mutableStateOf(false) }
    var favorites by rememberSaveable { mutableStateOf(listOf(1, 4)) }
    var onlyFavorites by rememberSaveable { mutableStateOf(false) }
    var open by rememberSaveable { mutableIntStateOf(-1) }
    var order by rememberSaveable { mutableStateOf(listOf(1, samples.size, samples.size + 1)) }
    var selected by rememberSaveable { mutableStateOf(emptyList<Int>()) }
    val choosing = selected.isNotEmpty()
    BackHandler(choosing) { selected = emptyList() }
    Scaffold(topBar = {
        TopAppBar(
            title = { Text(if (choosing) stringResource(R.string.pc_selected, selected.size) else stringResource(R.string.pc_title)) },
            navigationIcon = { IconButton({ if (choosing) selected = emptyList() else onBack() }) { Icon(if (choosing) Icons.Rounded.Close else Icons.AutoMirrored.Rounded.ArrowBack, stringResource(R.string.df_back)) } },
            actions = {
                if (!choosing) IconToggleButton(onlyFavorites, { onlyFavorites = it }, enabled = favorites.isNotEmpty()) {
                    Icon(if (onlyFavorites) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                        stringResource(if (onlyFavorites) R.string.pc_all else R.string.pc_favorites))
                }
            },
        )
    }) { inset ->
        LazyColumn(Modifier.fillMaxSize().padding(inset), contentPadding = PaddingValues(12.dp, 6.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)) {
            val visible = if (onlyFavorites) favorites.sorted() else samples.indices.toList()
            items(visible, key = { it }) { index ->
                @Composable
                fun EntryCard(id: Int, inner: Boolean = false, modifier: Modifier = Modifier) {
                    val item = entries[id]
                    val favorite = id in favorites
                    PasswordPreviewCard(item.name, item.account, item.labels, item.icon, item.key, item.otp,
                        favorite, open == id,
                        onToggle = {
                            if (choosing) selected = if (id in selected) selected - id else selected + id
                            else if (item.labels.size > 1) open = if (open == id) -1 else id
                        },
                        onFavorite = {
                            favorites = if (favorite) favorites - id else favorites + id
                            if (favorites.isEmpty()) onlyFavorites = false
                        },
                        favoriteLabel = stringResource(if (favorite) R.string.pc_unstar else R.string.pc_star),
                        keyLabel = stringResource(R.string.pc_key), otpLabel = stringResource(R.string.pc_otp),
                        modifier = modifier, selecting = choosing, checked = id in selected,
                        onLongClick = if (choosing) null else ({ selected = listOf(id) }), inGroup = inner)
                }
                if (index != 1 || onlyFavorites) {
                    EntryCard(index)
                } else {
                    PasswordPreviewStack(order, stackOpen, choosing, { stackOpen = !stackOpen }, { order = it }) { id, handle ->
                        EntryCard(id, true, handle)
                    }
                }
            }
        }
    }
}
