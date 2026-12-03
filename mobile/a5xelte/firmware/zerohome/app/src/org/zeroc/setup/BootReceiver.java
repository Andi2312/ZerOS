package org.zeroc.setup;

import android.content.BroadcastReceiver;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.provider.Settings;

/**
 * One-shot seed of the ZerOS defaults that cannot be set by a resource overlay.
 *
 * clock_seconds and sysui_nav_bar_inverse have no def_* entries in
 * SettingsProvider, so the only way to have them on a fresh install is to write
 * them at runtime. A platform-signed priv-app is allowed to do that
 * (WRITE_SECURE_SETTINGS). After a successful write the receiver disables
 * itself, so it runs exactly once per /data and never overwrites a later change
 * by the user.
 *
 * The other defaults need no code here: icon_blacklist is empty by default and
 * the quick settings tiles come from the ZerOSQs overlay.
 */
public class BootReceiver extends BroadcastReceiver {

    private static final String CLOCK_SECONDS = "clock_seconds";
    private static final String NAV_BAR_INVERSE = "sysui_nav_bar_inverse";

    @Override
    public void onReceive(Context context, Intent intent) {
        if (!Intent.ACTION_BOOT_COMPLETED.equals(intent.getAction())) {
            return;
        }
        if (!Settings.Secure.putInt(context.getContentResolver(), CLOCK_SECONDS, 1)) {
            // Retry on the next boot instead of giving up for good.
            return;
        }
        Settings.Secure.putInt(context.getContentResolver(), NAV_BAR_INVERSE, 1);

        context.getPackageManager().setComponentEnabledSetting(
                new ComponentName(context, BootReceiver.class),
                PackageManager.COMPONENT_ENABLED_STATE_DISABLED,
                PackageManager.DONT_KILL_APP);
    }
}
