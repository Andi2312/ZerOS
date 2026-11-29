package com.zeroc.mitawallpaper;

import android.app.AlarmManager;
import android.app.PendingIntent;
import android.app.WallpaperManager;
import android.content.BroadcastReceiver;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.os.Build;

import java.util.Calendar;

/**
 * Turns the live wallpaper on by itself on the 1st of December.
 *
 * The wallpaper service is disabled in the manifest, so the app is invisible:
 * no icon, nothing in the wallpaper picker. The receiver runs on boot, on a
 * clock/timezone change and on its own alarm, enabling the service and setting
 * the wallpaper once per year.
 */
public class DecFirstReceiver extends BroadcastReceiver {

    private static final String PREFS = "mita";
    private static final String KEY_YEAR = "applied_year";
    private static final int REQUEST = 1;
    private static final int HOUR = 0;
    private static final int MINUTE = 5;

    @Override
    public void onReceive(Context context, Intent intent) {
        boolean applied = applyIfDecember(context);
        scheduleNextCheck(context, applied);
    }

    /** @return true if the wallpaper was set on this run */
    private static boolean applyIfDecember(Context context) {
        Calendar now = Calendar.getInstance();
        if (now.get(Calendar.MONTH) != Calendar.DECEMBER) {
            return false;
        }
        int year = now.get(Calendar.YEAR);
        SharedPreferences prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        if (prefs.getInt(KEY_YEAR, 0) == year) {
            return false;
        }

        ComponentName service = new ComponentName(context, MitaWallpaperService.class);
        try {
            context.getPackageManager().setComponentEnabledSetting(
                    service,
                    PackageManager.COMPONENT_ENABLED_STATE_ENABLED,
                    PackageManager.DONT_KILL_APP);
            WallpaperManager.getInstance(context).setWallpaperComponent(service);
            prefs.edit().putInt(KEY_YEAR, year).apply();
            return true;
        } catch (Throwable ignored) {
            // no permission or the user is still locked: try again later
            return false;
        }
    }

    /** Sets one exact alarm for the next moment worth checking. */
    private static void scheduleNextCheck(Context context, boolean applied) {
        Calendar now = Calendar.getInstance();
        Calendar next = Calendar.getInstance();
        next.set(Calendar.HOUR_OF_DAY, HOUR);
        next.set(Calendar.MINUTE, MINUTE);
        next.set(Calendar.SECOND, 0);
        next.set(Calendar.MILLISECOND, 0);

        boolean december = now.get(Calendar.MONTH) == Calendar.DECEMBER;
        if (!december) {
            // 1 December, 00:05
            next.set(Calendar.MONTH, Calendar.DECEMBER);
            next.set(Calendar.DAY_OF_MONTH, 1);
        } else if (applied) {
            // next year
            next.set(Calendar.MONTH, Calendar.DECEMBER);
            next.set(Calendar.DAY_OF_MONTH, 1);
            next.add(Calendar.YEAR, 1);
        } else {
            // still not applied: check again tomorrow
            next.add(Calendar.DAY_OF_YEAR, 1);
        }

        Intent intent = new Intent(context, DecFirstReceiver.class);
        PendingIntent pending = PendingIntent.getBroadcast(
                context, REQUEST, intent, PendingIntent.FLAG_UPDATE_CURRENT);
        AlarmManager alarms = (AlarmManager) context.getSystemService(Context.ALARM_SERVICE);
        if (alarms == null) {
            return;
        }
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                alarms.setExactAndAllowWhileIdle(
                        AlarmManager.RTC_WAKEUP, next.getTimeInMillis(), pending);
            } else {
                alarms.setExact(AlarmManager.RTC_WAKEUP, next.getTimeInMillis(), pending);
            }
        } catch (Throwable ignored) {
            alarms.set(AlarmManager.RTC_WAKEUP, next.getTimeInMillis(), pending);
        }
    }
}
