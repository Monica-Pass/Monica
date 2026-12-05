package takagi.ru.monica.security;

import android.app.Activity;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.os.Bundle;
import android.os.Process;
import android.provider.DocumentsContract;

/** Grants only an owned synthetic backup from this test APK to a same-signed test app.
 * Used when an emulator's system-UID DocumentsUI cannot grant a third-party provider URI.
 * The target still performs its normal export/import UI, permission checks and readback.
 */
public final class RecoveryBackupGrantActivity extends Activity {
    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        String target = getIntent().getStringExtra("fixture_target");
        String name = getIntent().getStringExtra("fixture_document");
        if (Process.myUid() / 100000 == 0 || target == null || !target.startsWith("takagi.ru.monica.") ||
            name == null || !name.matches("recovery331-[a-z0-9-]+\\.enc\\.zip") ||
            getPackageManager().checkSignatures(getPackageName(), target) != PackageManager.SIGNATURE_MATCH) {
            throw new SecurityException("Owned secondary-user fixture and matching test signature required");
        }
        grantUriPermission(target, DocumentsContract.buildDocumentUri(getPackageName() + ".recovery-backups", name),
            Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_GRANT_WRITE_URI_PERMISSION);
        finish();
    }
}
