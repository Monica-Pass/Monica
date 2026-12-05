package takagi.ru.monica.bitwarden

import android.app.Service
import android.content.Intent
import android.os.*
import android.os.Process
import kotlinx.coroutines.*
import takagi.ru.monica.data.bitwarden.BitwardenVault

/** Same-UID debug fixture exercises the real display store in the IME process. */
class BitwardenRemarkProcessService : Service() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private lateinit var messenger: Messenger
    override fun onCreate() {
        super.onCreate()
        messenger = Messenger(Handler(Looper.getMainLooper()) { message ->
            if (message.sendingUid != Process.myUid()) return@Handler true
            val reply = message.replyTo
            scope.launch {
                BitwardenVaultLabels.observe(this@BitwardenRemarkProcessService).collect { remarks ->
                    val vault = BitwardenVault(905, "process@example.invalid", userId = "remark-process-fixture")
                    reply.send(Message.obtain().apply {
                        data = Bundle().apply {
                            putInt("pid", Process.myPid())
                            putString("label", vault.displayLabel(remarks))
                        }
                    })
                }
            }
            true
        })
    }
    override fun onBind(intent: Intent?): IBinder = messenger.binder
    override fun onDestroy() { scope.cancel(); super.onDestroy() }
}
