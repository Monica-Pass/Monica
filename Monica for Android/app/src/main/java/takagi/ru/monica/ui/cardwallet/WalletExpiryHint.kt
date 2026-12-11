package takagi.ru.monica.ui.cardwallet

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import androidx.compose.runtime.*
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.core.content.ContextCompat
import takagi.ru.monica.R
import takagi.ru.monica.data.model.WalletExpiry
import takagi.ru.monica.data.model.WalletExpiryStatus
import java.time.LocalDate

data class WalletExpiryHint(val text: String, val status: WalletExpiryStatus)

/** Calendar changes include midnight, a manual time change and crossing a time zone. */
@Composable
internal fun rememberWalletToday(): LocalDate {
    val context = LocalContext.current
    var today by remember { mutableStateOf(LocalDate.now()) }
    DisposableEffect(context) {
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(context: Context, intent: Intent) { today = LocalDate.now() }
        }
        val filter = IntentFilter(Intent.ACTION_DATE_CHANGED).apply {
            addAction(Intent.ACTION_TIME_CHANGED)
            addAction(Intent.ACTION_TIMEZONE_CHANGED)
        }
        ContextCompat.registerReceiver(context, receiver, filter, ContextCompat.RECEIVER_NOT_EXPORTED)
        today = LocalDate.now()
        onDispose { context.unregisterReceiver(receiver) }
    }
    return today
}

@Composable
fun walletExpiryHint(date: LocalDate?): WalletExpiryHint? {
    if (date == null) return null
    val status = WalletExpiry.status(date, rememberWalletToday())
    return WalletExpiryHint(stringResource(status.labelRes()), status)
}

internal fun WalletExpiryStatus.labelRes() = when (this) {
    WalletExpiryStatus.EXPIRED -> R.string.wallet_expiry_expired
    WalletExpiryStatus.DUE_TODAY -> R.string.wallet_expiry_today
    WalletExpiryStatus.DUE_SOON -> R.string.wallet_expiry_soon
    WalletExpiryStatus.VALID -> R.string.wallet_expiry_valid
}
