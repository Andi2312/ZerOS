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

import java.util.Calendar;

/**
 * Turns the live wallpaper on by itself on the 1st of December.
 *
 * The wallpaper service is disabled in the manifest, so the app is invisible:
 * no icon, nothing in the wallpaper picker. On the first boot (or the daily
 * check) of December it enables the service and sets it as the wallpaper,
 * once per year.
 */
public class DecFirstReceiver extends BroadcastReceiver {

    private static final String PREFS = "mita";
    private static final String KEY_YEAR = "applied_year";

    @Override
    public void onReceive(Context context, Intent intent) {
        applyIfDecember(context);
        scheduleNextCheck(context);
    }

    private static void applyIfDecember(Context context) {
        Calendar now = Calendar.getInstance();
        if (now.get(Calendar.MONTH) != Calendar.DECEMBER) {
            return;
        }
        int year = now.get(Calendar.YEAR);
        SharedPreferences prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        if (prefs.getInt(KEY_YEAR, 0) == year) {
            return;
        }

        ComponentName service = new ComponentName(context, MitaWallpaperService.class);
        try {
            context.getPackageManager().setComponentEnabledSetting(
                    service,
                    PackageManager.COMPONENT_ENABLED_STATE_ENABLED,
                    PackageManager.DONT_KILL_APP);
            WallpaperManager.getInstance(context).setWallpaperComponent(service);
            prefs.edit().putInt(KEY_YEAR, year).apply();
        } catch (Throwable ignored) {
            // no permission or the user is still locked: try again at the next check
        }
    }

    private static void scheduleNextCheck(Context context) {
        Calendar next = Calendar.getInstance();
        next.set(Calendar.HOUR_OF_DAY, 0);
        next.set(Calendar.MINUTE, 5);
        next.set(Calendar.SECOND, 0);
        next.set(Calendar.MILLISECOND, 0);
        next.add(Calendar.DAY_OF_YEAR, 1);

        Intent intent = new Intent(context, DecFirstReceiver.class);
        PendingIntent pending = PendingIntent.getBroadcast(
                context, 0, intent, PendingIntent.FLAG_UPDATE_CURRENT);
        AlarmManager alarms = (AlarmManager) context.getSystemService(Context.ALARM_SERVICE);
        if (alarms != null) {
            alarms.setRepeating(AlarmManager.RTC_WAKEUP, next.getTimeInMillis(),
                    AlarmManager.INTERVAL_DAY, pending);
        }
    }
}
