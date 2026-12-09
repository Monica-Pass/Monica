package takagi.ru.monica.backup;

import android.content.ContentProvider;
import android.content.ContentValues;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.database.Cursor;
import android.net.Uri;
import android.os.Binder;
import android.os.Bundle;
import android.provider.DocumentsContract;

/** In its own test-APK process. Grants only this provider's fixed synthetic tree to its target. */
public final class FolderBackupFixtureGrant extends ContentProvider {
    @Override public boolean onCreate() { return true; }

    @Override public Bundle call(String method, String arg, Bundle extras) {
        Context owner = getContext();
        String target = getCallingPackage();
        if (owner == null || target == null || !"grant".equals(method)
                || !owner.getPackageName().equals(target + ".test")
                || !(target.contains("folderbackup") || "takagi.ru.monica.pr201review".equals(target)
                        || "takagi.ru.monica.modernformatfd".equals(target))
                || owner.getPackageManager().checkSignatures(target, owner.getPackageName()) != PackageManager.SIGNATURE_MATCH) {
            throw new SecurityException("Not the signed isolated test target");
        }
        long token = Binder.clearCallingIdentity();
        try {
            Uri tree = DocumentsContract.buildTreeDocumentUri(owner.getPackageName() + ".folder-backups", "folder332");
            owner.grantUriPermission(target, tree, Intent.FLAG_GRANT_READ_URI_PERMISSION
                    | Intent.FLAG_GRANT_WRITE_URI_PERMISSION | Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION
                    | Intent.FLAG_GRANT_PREFIX_URI_PERMISSION);
        } finally {
            Binder.restoreCallingIdentity(token);
        }
        return Bundle.EMPTY;
    }

    @Override public Cursor query(Uri uri, String[] projection, String selection, String[] args, String sort) {
        throw new UnsupportedOperationException();
    }
    @Override public Uri insert(Uri uri, ContentValues values) { throw new UnsupportedOperationException(); }
    @Override public int update(Uri uri, ContentValues values, String where, String[] args) { throw new UnsupportedOperationException(); }
    @Override public int delete(Uri uri, String where, String[] args) { throw new UnsupportedOperationException(); }
    @Override public String getType(Uri uri) { return null; }
}
