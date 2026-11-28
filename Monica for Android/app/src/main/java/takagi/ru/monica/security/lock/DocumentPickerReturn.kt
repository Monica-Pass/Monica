package takagi.ru.monica.security.lock

import android.app.Activity
import android.app.KeyguardManager
import android.content.Context
import android.content.Intent
import android.os.PowerManager
import android.os.SystemClock
import java.util.UUID
import takagi.ru.monica.security.SecurityManager
import takagi.ru.monica.security.SessionManager

/** Main-thread only. No picker, URI or authorization survives the calling Activity or process. */
internal class DocumentPickerReturn private constructor(
    val requestCode: Int, val task: Int, var picker: Intent?,
) {
    val id = UUID.randomUUID().toString()
    private val lock = SessionManager.lockGeneration.value
    private val store = SecurityManager.dataReadGeneration.value
    private var verifiedAt: Long? = null
    var result: androidx.activity.result.ActivityResult? = null
    var unregister: (() -> Unit)? = null

    fun current(activity: Activity): Boolean = active === this && activity.taskId == task &&
        !activity.isFinishing && !activity.isDestroyed && SessionManager.isUnlocked.value &&
        lock == SessionManager.lockGeneration.value && store == SecurityManager.dataReadGeneration.value &&
        activity.getSystemService(PowerManager::class.java)?.isInteractive == true &&
        activity.getSystemService(KeyguardManager::class.java)?.isKeyguardLocked == false

    fun verified(activity: Activity) = current(activity) &&
        verifiedAt?.let { SystemClock.elapsedRealtime() - it in 0L..5_000L } == true

    fun approve(activity: DocumentPickerActivity): Boolean {
        if (!current(activity) || verifiedAt != null) return false
        verifiedAt = SystemClock.elapsedRealtime()
        return true
    }

    fun close() {
        unregister?.invoke()
        unregister = null
        result = null
        picker = null
        if (active === this) active = null
    }

    companion object {
        const val TOKEN = "takagi.ru.monica.picker.REQUEST"
        var active: DocumentPickerReturn? = null
            private set

        @Suppress("DEPRECATION")
        fun isDocumentPicker(intent: Intent): Boolean {
            val action = if (intent.action == Intent.ACTION_CHOOSER)
                intent.getParcelableExtra<Intent>(Intent.EXTRA_INTENT)?.action else intent.action
            return action == Intent.ACTION_OPEN_DOCUMENT || action == Intent.ACTION_OPEN_DOCUMENT_TREE ||
                action == Intent.ACTION_CREATE_DOCUMENT || action == Intent.ACTION_GET_CONTENT
        }

        fun begin(activity: Activity, code: Int, intent: Intent): DocumentPickerReturn {
            active?.close()
            return DocumentPickerReturn(code, activity.taskId, Intent(intent)).also { active = it }
        }
    }
}

/** A selected item is not authentication. Only the original caller may use a freshly verified return. */
internal fun Context.hasVerifiedPickerReturn(): Boolean =
    (this as? takagi.ru.monica.MainActivity)?.hasVerifiedPickerReturn() == true
