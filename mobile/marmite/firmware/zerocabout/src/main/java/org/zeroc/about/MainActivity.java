package org.zeroc.about;

import android.app.ActivityManager;
import android.content.Context;
import android.os.Build;
import android.os.Bundle;
import android.os.Environment;
import android.os.StatFs;
import android.provider.Settings;
import android.util.DisplayMetrics;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.Toast;

import androidx.appcompat.app.AppCompatActivity;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

/**
 * ZerOS "About device" screen, iOS style: one large title, grouped rounded
 * cards with label/value rows (§ Устройство / Система / ZerOS).
 *
 * Values come from Build, getprop, ActivityManager and StatFs. Tapping the
 * build number enables Developer options after the usual seven taps, like
 * stock Android.
 */
public class MainActivity extends AppCompatActivity {

    /** Taps on the build number so far (stock Android needs seven). */
    private int buildTaps;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        IosUi.setupWindow(this);

        ScrollView sv = IosUi.page(this);
        LinearLayout col = IosUi.column(this);

        col.addView(IosUi.largeTitle(this, "Об устройстве"));

        IosUi.section(this, col, "Устройство", new String[][]{
                {"Модель", model()},
                {"Кодовое имя", Build.DEVICE},
                {"Экран", screen()},
                {"Оперативная память", memory()},
                {"Накопитель", storage()},
        });

        // System card is built by hand: the build number row is tappable.
        col.addView(IosUi.sectionHeader(this, "Система"));
        LinearLayout sys = IosUi.card(this);
        sys.addView(IosUi.row(this, "Версия Android",
                Build.VERSION.RELEASE + " · API " + Build.VERSION.SDK_INT));
        sys.addView(IosUi.divider(this));
        sys.addView(IosUi.row(this, "Патч безопасности", securityPatch()));
        sys.addView(IosUi.divider(this));
        sys.addView(IosUi.row(this, "Ядро", kernel()));
        sys.addView(IosUi.divider(this));
        sys.addView(IosUi.rowClickable(this, "Номер сборки", buildId(),
                new View.OnClickListener() {
                    @Override public void onClick(View v) { onBuildNumberTap(); }
                }));
        sys.addView(IosUi.divider(this));
        sys.addView(IosUi.row(this, "Дата сборки", buildDate()));
        col.addView(sys);

        IosUi.section(this, col, "ZerOS", new String[][]{
                {"Версия", "ZerOS " + roman() + " · " + version()},
                {"Поколение", "ZerOS " + roman()},
                {"Тип сборки", releaseType()},
        });

        sv.addView(col);
        setContentView(sv);
    }

    // --- developer options (build number taps) ----------------------------

    private void onBuildNumberTap() {
        if (developerEnabled()) {
            toast("Вы уже разработчик");
            return;
        }
        buildTaps++;
        if (buildTaps == 4) {
            toast("До статуса разработчика осталось 3 шага");
        } else if (buildTaps == 5) {
            toast("До статуса разработчика осталось 2 шага");
        } else if (buildTaps == 6) {
            toast("До статуса разработчика остался 1 шаг");
        } else if (buildTaps >= 7) {
            try {
                Settings.Global.putInt(getContentResolver(),
                        Settings.Global.DEVELOPMENT_SETTINGS_ENABLED, 1);
            } catch (Exception ignored) {
                // WRITE_SECURE_SETTINGS is granted to platform-signed apps
            }
            toast("Вы теперь разработчик!");
        }
    }

    private boolean developerEnabled() {
        try {
            return Settings.Global.getInt(getContentResolver(),
                    Settings.Global.DEVELOPMENT_SETTINGS_ENABLED, 0) == 1;
        } catch (Exception e) {
            return false;
        }
    }

    private void toast(String text) {
        Toast.makeText(this, text, Toast.LENGTH_SHORT).show();
    }

    // -------------------------------------------------------------------- data

    private String securityPatch() {
        String raw = Build.VERSION.SECURITY_PATCH;
        try {
            Date d = new SimpleDateFormat("yyyy-MM-dd", Locale.US).parse(raw);
            return new SimpleDateFormat("d MMMM yyyy", new Locale("ru", "RU")).format(d);
        } catch (Exception e) {
            return raw;
        }
    }

    private String kernel() {
        return System.getProperty("os.version", "—");
    }

    private String buildId() {
        return prop("ro.build.display.id", Build.DISPLAY);
    }

    private String buildDate() {
        try {
            long utc = Long.parseLong(prop("ro.build.date.utc", "0"));
            if (utc > 0) {
                return new SimpleDateFormat("d MMMM yyyy", new Locale("ru", "RU"))
                        .format(new Date(utc * 1000L));
            }
        } catch (Exception ignored) {
            // fall through to the raw property
        }
        String raw = prop("ro.build.date", "");
        return raw.isEmpty() ? "—" : raw;
    }

    private String model() {
        return Build.MANUFACTURER + " " + Build.MODEL;
    }

    private String screen() {
        DisplayMetrics m = new DisplayMetrics();
        getWindowManager().getDefaultDisplay().getRealMetrics(m);
        return m.widthPixels + " × " + m.heightPixels + " · " + m.densityDpi + " dpi";
    }

    private String memory() {
        ActivityManager am = (ActivityManager) getSystemService(Context.ACTIVITY_SERVICE);
        ActivityManager.MemoryInfo info = new ActivityManager.MemoryInfo();
        am.getMemoryInfo(info);
        return String.format(new Locale("ru", "RU"), "%.1f ГБ", info.totalMem / 1073741824.0);
    }

    private String storage() {
        try {
            StatFs fs = new StatFs(Environment.getDataDirectory().getPath());
            double total = fs.getTotalBytes() / 1073741824.0;
            double free = fs.getAvailableBytes() / 1073741824.0;
            return String.format(new Locale("ru", "RU"), "%.1f из %.0f ГБ свободно", free, total);
        } catch (Exception e) {
            return "—";
        }
    }

    private String roman() {
        String[] roman = {"I", "II", "III", "IV", "V", "VI", "VII", "VIII"};
        int index = Build.VERSION.SDK_INT - 29;
        if (index >= 0 && index < roman.length) {
            return roman[index];
        }
        return "?";
    }

    private String version() {
        return prop("ro.lineage.version", "—");
    }

    private String releaseType() {
        String type = prop("ro.lineage.releasetype", "");
        if ("OFFICIAL".equalsIgnoreCase(type)) {
            return "Официальная";
        }
        if ("UNOFFICIAL".equalsIgnoreCase(type)) {
            return "Неофициальная";
        }
        return type.isEmpty() ? "—" : type;
    }

    /** Read a system property without touching hidden APIs. */
    private String prop(String key, String fallback) {
        BufferedReader reader = null;
        try {
            Process p = Runtime.getRuntime().exec(new String[]{"getprop", key});
            reader = new BufferedReader(new InputStreamReader(p.getInputStream()));
            String line = reader.readLine();
            p.waitFor();
            if (line != null && !line.trim().isEmpty()) {
                return line.trim();
            }
        } catch (Exception ignored) {
            // fall through
        } finally {
            if (reader != null) {
                try {
                    reader.close();
                } catch (Exception ignored) {
                }
            }
        }
        return fallback;
    }
}
