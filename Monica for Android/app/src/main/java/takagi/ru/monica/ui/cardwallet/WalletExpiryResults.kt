package takagi.ru.monica.ui.cardwallet

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.outlined.Badge
import androidx.compose.material.icons.outlined.CreditCard
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import takagi.ru.monica.R
import takagi.ru.monica.data.ItemType
import takagi.ru.monica.data.model.WalletExpiry
import takagi.ru.monica.security.WalletExpiryRecord
import takagi.ru.monica.security.WalletExpiryReport
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle

@Composable
internal fun WalletExpiryResults(report: WalletExpiryReport, state: WalletScanState, today: LocalDate,
    onOpen: (WalletExpiryRecord) -> Unit, onScan: () -> Unit, modifier: Modifier = Modifier) {
    val locale = LocalConfiguration.current.locales[0]
    val formatter = remember(locale) { DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM).withLocale(locale) }
    LazyColumn(modifier.fillMaxSize(), contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp)) {
        if (state != WalletScanState.READY || report.incomplete) item {
            val label = when (state) {
                WalletScanState.IDLE -> R.string.wallet_expiry_idle
                WalletScanState.READING -> R.string.loading
                else -> R.string.wallet_expiry_partial
            }
            Column {
                Text(stringResource(label))
                if (state != WalletScanState.READING) TextButton(onClick = onScan) { Text(stringResource(R.string.refresh)) }
            }
        }
        if (state == WalletScanState.READY) {
            if (report.expired.isEmpty() && report.upcoming.isEmpty() && !report.incomplete) item {
                Text(stringResource(R.string.wallet_expiry_empty, WalletExpiry.WARNING_DAYS))
            }
            listOf(true to report.expired, false to report.upcoming).forEach { (expired, records) ->
                if (records.isNotEmpty()) {
                    item {
                        Text(if (expired) stringResource(R.string.wallet_expiry_expired)
                            else stringResource(R.string.wallet_expiry_window, WalletExpiry.WARNING_DAYS),
                            Modifier.padding(top = 12.dp, bottom = 4.dp), style = MaterialTheme.typography.titleSmall,
                            color = if (expired) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary)
                    }
                    items(records, key = { "${it.type}:${it.id}" }) { record ->
                        val date = requireNotNull(record.date)
                        val bank = record.type == ItemType.BANK_CARD
                        val type = stringResource(if (bank) R.string.item_type_bank_card else R.string.item_type_document)
                        Surface(shape = MaterialTheme.shapes.medium, color = MaterialTheme.colorScheme.surfaceContainer) {
                            ListItem(modifier = Modifier.clickable { onOpen(record) },
                                colors = ListItemDefaults.colors(containerColor = androidx.compose.ui.graphics.Color.Transparent),
                                leadingContent = { Icon(if (bank) Icons.Outlined.CreditCard else Icons.Outlined.Badge, null) },
                                headlineContent = { Text(record.title.ifBlank { type }) },
                                supportingContent = {
                                    Text(if (date == today) "${stringResource(R.string.wallet_expiry_today)} · ${formatter.format(date)}"
                                        else "$type · ${formatter.format(date)}")
                                },
                                trailingContent = { Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, null) })
                        }
                    }
                }
            }
        }
    }
}
