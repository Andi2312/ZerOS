package org.zeroc.setup;

import android.app.AlarmManager;
import android.app.PendingIntent;
import android.app.UiModeManager;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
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
 * The dark theme needs more care. marmite ships config_lockDayNightMode=true
 * with a light default, so only an app holding MODIFY_DAY_NIGHT_MODE can switch
 * it. UiModeManagerService also refuses the switch until the setup wizard has
 * finished, and on the very first boot BOOT_COMPLETED arrives before that. The
 * receiver therefore retries through AlarmManager until the user setup is
 * complete and the theme actually reads back as dark. A one-shot flag in this
 * app's data makes the whole thing run once per /data: a later choice by the
 * user is never overwritten.
 *
 * The other defaults need no code here: icon_blacklist is empty by default and
 * the quick settings tiles come from the ZerOSQs overlay.
 */
public class BootReceiver extends BroadcastReceiver {

    private static final String CLOCK_SECONDS = "clock_seconds";
    private static final String NAV_BAR_INVERSE = "sysui_nav_bar_inverse";
    private static final String UI_NIGHT_MODE = "ui_night_mode";
    private static final String UI_NIGHT_MODE_OVERRIDE = "ui_night_mode_override";
    private static final String USER_SETUP_COMPLETE = "user_setup_complete";

    private static final String ACTION_SEED_DARK = "org.zeroc.setup.action.SEED_DARK";
    private static final String ACTION_CHECK_DARK = "org.zeroc.setup.action.CHECK_DARK";
    static final String ACTION_MAGISK_RESULT = "org.zeroc.setup.action.MAGISK_RESULT";
    private static final String ACTION_MAGISK_RETRY = "org.zeroc.setup.action.MAGISK_RETRY";
    private static final String EXTRA_ATTEMPT = "attempt";
    private static final String EXTRA_MAGISK_ATTEMPT = "magisk_attempt";

    private static final String PREFS = "setup";
    private static final String KEY_DARK_DONE = "dark_done";

    private static final int REQUEST_SEED_DARK = 1;
    private static final int REQUEST_CHECK_DARK = 2;
    private static final int REQUEST_MAGISK_RETRY = 3;

    private static final long MAGISK_RETRY_DELAY_MS = 20_000L;

    /** 15 s x 120 = 30 minutes of retries after the first boot. */
    private static final long RETRY_DELAY_MS = 15_000L;
    private static final int MAX_ATTEMPTS = 120;

    @Override
    public void onReceive(Context context, Intent intent) {
        String action = intent.getAction();
        if (Intent.ACTION_BOOT_COMPLETED.equals(action)) {
            seedSimpleDefaults(context);
            seedDarkTheme(context, 0);
            MagiskInstaller.ensure(context);
        } else if (ACTION_SEED_DARK.equals(action)) {
            seedDarkTheme(context, intent.getIntExtra(EXTRA_ATTEMPT, 0));
        } else if (ACTION_CHECK_DARK.equals(action)) {
            checkDarkTheme(context, intent.getIntExtra(EXTRA_ATTEMPT, 0));
        } else if (ACTION_MAGISK_RESULT.equals(action)) {
            MagiskInstaller.onResult(context, intent);
        } else if (ACTION_MAGISK_RETRY.equals(action)) {
            MagiskInstaller.ensure(context, intent.getIntExtra(EXTRA_MAGISK_ATTEMPT, 0));
        }
    }

    private static void seedSimpleDefaults(Context context) {
        if (Settings.Secure.getInt(context.getContentResolver(), CLOCK_SECONDS, -1) == -1) {
            Settings.Secure.putInt(context.getContentResolver(), CLOCK_SECONDS, 1);
        }
        if (Settings.Secure.getInt(context.getContentResolver(), NAV_BAR_INVERSE, -1) == -1) {
            Settings.Secure.putInt(context.getContentResolver(), NAV_BAR_INVERSE, 1);
        }
    }

    /**
     * Turns the theme dark once. The setup wizard must be finished first, so
     * before that the call is only postponed; later the result is verified
     * before the one-shot flag is written.
     */
    private static void seedDarkTheme(Context context, int attempt) {
        if (isDarkDone(context) || attempt >= MAX_ATTEMPTS) {
            return;
        }
        if (Settings.Secure.getInt(context.getContentResolver(), USER_SETUP_COMPLETE, 0) != 1) {
            schedule(context, ACTION_SEED_DARK, attempt + 1, RETRY_DELAY_MS);
            return;
        }
        // Persist the value as well: setNightMode() is a no-op when the service
        // already sits in the dark mode, and then nothing would be stored.
        Settings.Secure.putInt(context.getContentResolver(),
                UI_NIGHT_MODE, UiModeManager.MODE_NIGHT_YES);
        Settings.Secure.putInt(context.getContentResolver(),
                UI_NIGHT_MODE_OVERRIDE, UiModeManager.MODE_NIGHT_YES);

        UiModeManager ui = (UiModeManager) context.getSystemService(Context.UI_MODE_SERVICE);
        if (ui != null) {
            ui.setNightMode(UiModeManager.MODE_NIGHT_YES);
        }
        schedule(context, ACTION_CHECK_DARK, attempt, RETRY_DELAY_MS / 2);
    }

    private static void checkDarkTheme(Context context, int attempt) {
        if (isDarkDone(context)) {
            return;
        }
        UiModeManager ui = (UiModeManager) context.getSystemService(Context.UI_MODE_SERVICE);
        boolean dark = ui != null && ui.getNightMode() == UiModeManager.MODE_NIGHT_YES;
        if (dark || Settings.Secure.getInt(context.getContentResolver(), UI_NIGHT_MODE, -1)
                == UiModeManager.MODE_NIGHT_YES) {
            setDarkDone(context);
            return;
        }
        schedule(context, ACTION_SEED_DARK, attempt + 1, RETRY_DELAY_MS);
    }

    private static boolean isDarkDone(Context context) {
        return context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
                .getBoolean(KEY_DARK_DONE, false);
    }

    private static void setDarkDone(Context context) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
                .edit().putBoolean(KEY_DARK_DONE, true).commit();
    }

    /** Retries the Magisk promotion if PackageInstaller failed at boot. */
    static void scheduleMagiskRetry(Context context, int attempt) {
        AlarmManager am = (AlarmManager) context.getSystemService(Context.ALARM_SERVICE);
        if (am == null) {
            return;
        }
        Intent intent = new Intent(context, BootReceiver.class)
                .setAction(ACTION_MAGISK_RETRY)
                .putExtra(EXTRA_MAGISK_ATTEMPT, attempt);
        PendingIntent pending = PendingIntent.getBroadcast(context, REQUEST_MAGISK_RETRY,
                intent, PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP,
                System.currentTimeMillis() + MAGISK_RETRY_DELAY_MS, pending);
    }

    private static void schedule(Context context, String action, int attempt, long delayMs) {
        AlarmManager am = (AlarmManager) context.getSystemService(Context.ALARM_SERVICE);
        if (am == null) {
            return;
        }
        Intent intent = new Intent(context, BootReceiver.class)
                .setAction(action)
                .putExtra(EXTRA_ATTEMPT, attempt);
        int request = ACTION_SEED_DARK.equals(action) ? REQUEST_SEED_DARK : REQUEST_CHECK_DARK;
        int flags = PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE;
        PendingIntent pending = PendingIntent.getBroadcast(context, request, intent, flags);
        am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP,
                System.currentTimeMillis() + delayMs, pending);
    }
}
