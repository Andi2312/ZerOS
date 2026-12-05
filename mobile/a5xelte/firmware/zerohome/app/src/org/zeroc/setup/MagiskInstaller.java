package org.zeroc.setup;

import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageInstaller;
import android.content.pm.PackageManager;
import android.util.Log;

import java.io.File;
import java.io.FileInputStream;
import java.io.InputStream;
import java.io.OutputStream;

/**
 * Puts the bundled Magisk manager into /data/app.
 *
 * Magisk v31 finds its manager with find_apk_path(), which walks /data/app
 * only; a manager that lives in /system/app is not seen, and the daemon then
 * rejects every su request. The ROM ships Magisk as a system app, so on the
 * first boot the very same APK is installed as an update of that package.
 * The system copy keeps the boot patch working, the /data copy makes root
 * requests work.
 *
 * The install goes through PackageInstaller with INSTALL_PACKAGES (the app is
 * platform-signed and whitelisted in privapp-permissions-zerosetup.xml), which
 * is the supported way for a privileged app and needs no shell.
 */
final class MagiskInstaller {

    private static final String TAG = "ZerOSSetup";
    private static final String PKG = "com.topjohnwu.magisk";
    private static final String SYSTEM_APK = "/system/app/Magisk/Magisk.apk";

    private static final String EXTRA_ATTEMPT = "magisk_attempt";
    private static final int REQUEST = 3;
    private static final int MAX_ATTEMPTS = 5;

    private MagiskInstaller() { }

    static void ensure(Context context) {
        ensure(context, 0);
    }

    /** No-op once the manager is already a data app or is not in the ROM. */
    static void ensure(Context context, int attempt) {
        try {
            PackageManager pm = context.getPackageManager();
            if (pm.getPackageInfo(PKG, 0) == null) {
                return;
            }
            if (isDataApp(pm)) {
                return;
            }
            File apk = new File(SYSTEM_APK);
            if (!apk.isFile()) {
                Log.w(TAG, "Magisk system apk missing");
                return;
            }
            install(context, apk, attempt);
        } catch (Exception e) {
            Log.w(TAG, "Magisk install skipped, attempt=" + attempt, e);
        }
    }

    static void onResult(Context context, Intent intent) {
        int status = intent.getIntExtra(PackageInstaller.EXTRA_STATUS,
                PackageInstaller.STATUS_FAILURE);
        if (status == PackageInstaller.STATUS_SUCCESS) {
            Log.i(TAG, "Magisk manager installed into /data/app");
            return;
        }
        try {
            if (isDataApp(context.getPackageManager())) {
                return;
            }
        } catch (Exception ignored) {
        }
        int attempt = intent.getIntExtra(EXTRA_ATTEMPT, 0);
        Log.w(TAG, "Magisk install failed, status=" + status + ", attempt=" + attempt
                + ", message=" + intent.getStringExtra(PackageInstaller.EXTRA_STATUS_MESSAGE));
        if (attempt < MAX_ATTEMPTS) {
            BootReceiver.scheduleMagiskRetry(context, attempt + 1);
        }
    }

    private static boolean isDataApp(PackageManager pm) throws Exception {
        String path = pm.getApplicationInfo(PKG, 0).sourceDir;
        return path != null && path.startsWith("/data/");
    }

    private static void install(Context context, File apk, int attempt) throws Exception {
        PackageInstaller installer = context.getPackageManager().getPackageInstaller();
        PackageInstaller.SessionParams params = new PackageInstaller.SessionParams(
                PackageInstaller.SessionParams.MODE_FULL_INSTALL);
        params.setAppPackageName(PKG);
        params.setSize(apk.length());

        Intent result = new Intent(context, BootReceiver.class)
                .setAction(BootReceiver.ACTION_MAGISK_RESULT)
                .putExtra(EXTRA_ATTEMPT, attempt);
        PendingIntent pending = PendingIntent.getBroadcast(context, REQUEST, result,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);

        int id = installer.createSession(params);
        PackageInstaller.Session session = installer.openSession(id);
        try {
            long size = apk.length();
            try (InputStream in = new FileInputStream(apk);
                 OutputStream out = session.openWrite("base.apk", 0, size)) {
                byte[] buf = new byte[64 * 1024];
                int n;
                while ((n = in.read(buf)) != -1) {
                    out.write(buf, 0, n);
                }
                session.fsync(out);
            }
            session.commit(pending.getIntentSender());
        } catch (Exception e) {
            session.abandon();
            throw e;
        } finally {
            session.close();
        }
    }
}
