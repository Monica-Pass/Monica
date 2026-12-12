package takagi.ru.monica.credentialexchange

import android.os.Process
import androidx.test.platform.app.InstrumentationRegistry
import java.io.File

/** Only call with a file built entirely from synthetic inputs by the current test. */
internal fun retainPortabilityFixture(name: String, source: File) {
    val context = InstrumentationRegistry.getInstrumentation().targetContext
    val args = InstrumentationRegistry.getArguments()
    if (args.getString("retainPortabilityFixtures") != "true") return
    check(Process.myUid() / 100000 > 0 && args.getString("isolatedPackage") == context.packageName)
    require(name in setOf("cross-vault.kdbx", "cross-vault.mdbx.zip", "monica-local.enc.zip", "bitwarden-mixed.json"))
    val folder = File(context.cacheDir, "cross-vault-fixtures").apply { mkdirs() }
    source.copyTo(File(folder, name), overwrite = true)
}
