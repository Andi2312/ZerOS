package org.zeroc.setup;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.provider.Settings;

/**
 * Seeds the ZerOS defaults that cannot be set by a resource overlay.
 *
 * clock_seconds and sysui_nav_bar_inverse have no def_* entries in
 * SettingsProvider, so the only way to have them on a fresh install is to write
 * them at runtime. A platform-signed priv-app is allowed to do that
 * (WRITE_SECURE_SETTINGS).
 *
 * The receiver runs on every boot and only fills what is missing: a value the
 * user has already set in Settings is never overwritten, so turning the seconds
 * or the inverted nav buttons off stays off.
 *
 * The same receiver keeps the ZerOS Shell notification listener enabled: the
 * bar cannot add itself (it does not hold WRITE_SECURE_SETTINGS, because an
 * unlisted privileged permission aborted the boot), so the installer seeds it
 * here. The check repeats because replacing the APK on /system can drop the
 * entry.
 *
 * The other defaults need no code here: icon_blacklist is empty by default and
 * the quick settings tiles come from the ZerOSQs overlay.
 */
public class BootReceiver extends BroadcastReceiver {

    private static final String CLOCK_SECONDS = "clock_seconds";
    private static final String NAV_BAR_INVERSE = "sysui_nav_bar_inverse";
    private static final String ENABLED_LISTENERS = "enabled_notification_listeners";
    private static final String SHELL_LISTENER =
            "org.zeroc.shell/org.zeroc.shell.NotifListener";

    @Override
    public void onReceive(Context context, Intent intent) {
        if (!Intent.ACTION_BOOT_COMPLETED.equals(intent.getAction())) {
            return;
        }
        if (Settings.Secure.getInt(context.getContentResolver(), CLOCK_SECONDS, -1) == -1) {
            Settings.Secure.putInt(context.getContentResolver(), CLOCK_SECONDS, 1);
        }
        if (Settings.Secure.getInt(context.getContentResolver(), NAV_BAR_INVERSE, -1) == -1) {
            Settings.Secure.putInt(context.getContentResolver(), NAV_BAR_INVERSE, 1);
        }
        addShellListener(context);
    }

    /** Adds the bar's listener next to whatever the user already has enabled. */
    private static void addShellListener(Context context) {
        String current = Settings.Secure.getString(context.getContentResolver(),
                ENABLED_LISTENERS);
        if (current != null && current.contains(SHELL_LISTENER)) {
            return;
        }
        String value = current == null || current.isEmpty()
                ? SHELL_LISTENER
                : current + ":" + SHELL_LISTENER;
        Settings.Secure.putString(context.getContentResolver(), ENABLED_LISTENERS, value);
    }
}
