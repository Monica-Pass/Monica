package takagi.ru.monica.utils

import android.app.Application
import android.content.ClipData
import android.content.ClipboardManager
import android.os.Looper
import org.junit.After
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import java.util.concurrent.TimeUnit

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [29, 34], application = Application::class)
class ClipboardUtilsTest {
    private val app get() = RuntimeEnvironment.getApplication()
    private val clipboard get() = app.getSystemService(ClipboardManager::class.java)
    private fun tick() = shadowOf(Looper.getMainLooper()).idleFor(1100, TimeUnit.MILLISECONDS)
    private fun copy(seconds: Int = 1, secret: Boolean = true) =
        ClipboardUtils.copyToClipboard(app, "fixture", "Identifiant", seconds, secret)

    @After fun cancel() = ClipboardUtils.cancelPendingAutoClear()

    @Test fun expiresOnlyOurSensitiveCopy() {
        copy()
        assertTrue(clipboard.primaryClipDescription!!.extras!!.getBoolean("android.content.extra.IS_SENSITIVE"))
        tick()
        assertFalse(clipboard.hasPrimaryClip())
    }

    @Test fun sameLabelAndTextDoesNotMakeANewerCopyOurs() {
        copy()
        clipboard.setPrimaryClip(ClipData.newPlainText("Identifiant", "fixture"))
        tick()
        assertEquals("fixture", clipboard.primaryClip!!.getItemAt(0).text)
    }

    @Test fun publicAndDisabledCopiesSurviveTheOldTimer() {
        for (secret in listOf(true, false)) {
            copy()
            copy(if (secret) 0 else 1, secret)
            tick()
            assertTrue(clipboard.hasPrimaryClip())
            assertEquals(secret, clipboard.primaryClipDescription!!.extras?.getBoolean("android.content.extra.IS_SENSITIVE") == true)
        }
    }
}
