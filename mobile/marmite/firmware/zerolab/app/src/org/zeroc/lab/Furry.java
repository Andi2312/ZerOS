package org.zeroc.lab;

import android.app.WallpaperManager;
import android.content.ComponentName;
import android.content.Context;
import android.content.res.AssetManager;
import android.util.Log;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.lang.reflect.Method;

/**
 * Фурри-режим: применение и полный откат.
 *
 * Обои ставятся через WallpaperManager, а при откате возвращается живая
 * мита-обоима ZerOS (setWallpaperComponent — скрытый метод, вызывается
 * рефлексией; приложение подписано платформенным ключом и имеет
 * SET_WALLPAPER_COMPONENT).
 *
 * Всё остальное — Magisk-модуль zeros_furry (загрузочная анимация, шрифт
 * Comic Relief и system/etc/fonts.xml), RRO фиолетового акцента и икон-пак
 * Lawnchair. Всё это удаляется при откате.
 */
final class Furry {

    static final String ACCENT_PKG = "org.zeroc.theme.accent.furry";
    static final String ICON_PKG = "org.zeroc.iconpack.furry";
    static final String LAUNCHER = "ch.deletescape.lawnchair.ci";
    static final String APPLY_ICONS = "ch.deletescape.lawnchair.iconpack.ApplyIconPackActivity";
    static final String MODULE = "/data/adb/modules/zeros_furry";
    static final String BACKUP = "/data/adb/zeros_furry_backup";
    static final String ACCENT_APK = "/system/product/overlay/ZerOSAccentFurry.apk";
    static final String WALL_PKG = "com.zeroc.mitawallpaper";
    static final String WALL_SERVICE = "com.zeroc.mitawallpaper.MitaWallpaperService";

    private static final String PREFS = "zerolab";
    private static final String KEY = "furry";

    /** Идёт применение/откат: активность может пересоздаться из-за RRO. */
    static volatile boolean busy;
    static volatile boolean busyRevert;
    /** Ошибка, которую покажет ожидающий экран после пересоздания. */
    static volatile String error;

    private Furry() { }

    // --- режим -----------------------------------------------------------

    static boolean isActive(Context c) {
        if (c.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getBoolean(KEY, false)) {
            return true;
        }
        try {
            c.getPackageManager().getPackageInfo(ICON_PKG, 0);
            return true;
        } catch (Exception e) {
            return false;
        }
    }

    static void setActive(Context c, boolean on) {
        c.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
                .edit().putBoolean(KEY, on).apply();
    }

    // --- обои ------------------------------------------------------------

    static void applyWallpaper(Context c) throws IOException {
        AssetManager am = c.getAssets();
        String name = find(am, "wallpaper.");
        if (name == null) { return; }
        InputStream in = am.open("furry/" + name);
        try {
            WallpaperManager wm = WallpaperManager.getInstance(c);
            wm.setStream(in, null, true,
                    WallpaperManager.FLAG_SYSTEM | WallpaperManager.FLAG_LOCK);
        } finally {
            in.close();
        }
    }

    /** Возвращает живые обои ZerOS. */
    static boolean restoreWallpaper(Context c) {
        WallpaperManager wm = WallpaperManager.getInstance(c);

        // На экране блокировки лежала фурри-картинка. Снимаем её до возврата
        // живой обоимы, иначе блокировка останется статической.
        try {
            wm.clear(WallpaperManager.FLAG_LOCK);
        } catch (Throwable t) {
            Log.w("ZerOSLab", "lock wallpaper: " + t);
        }

        try {
            ComponentName comp = new ComponentName(WALL_PKG, WALL_SERVICE);
            Method m = WallpaperManager.class.getMethod(
                    "setWallpaperComponent", ComponentName.class);
            m.invoke(wm, comp);
            return true;
        } catch (Throwable t) {
            Log.w("ZerOSLab", "live wallpaper: " + t);
            try {
                wm.clear();
                return true;
            } catch (Throwable t2) {
                return false;
            }
        }
    }

    // --- root: применить -------------------------------------------------

    static boolean applyRoot(Context c, Root.Line line) {
        File cache = c.getCacheDir();
        AssetManager am = c.getAssets();

        StringBuilder s = new StringBuilder();
        s.append("B=").append(BACKUP).append('\n');
        s.append("mount -o rw,remount / >/dev/null 2>&1\n");
        // Старый Magisk-модуль больше не нужен: на этих Magisk он не
        // монтируется, поэтому тема пишется прямо в /system.
        s.append("rm -rf ").append(MODULE).append('\n');
        s.append("mkdir -p $B/media $B/etc || exit 9\n");
        // Оригиналы сохраняем один раз, до первой подмены.
        s.append("[ -f /system/media/bootanimation.zip ] && [ ! -f $B/media/bootanimation.zip ]")
                .append(" && cp -f /system/media/bootanimation.zip $B/media/bootanimation.zip\n");
        s.append("[ -f /system/etc/fonts.xml ] && [ ! -f $B/etc/fonts.xml ]")
                .append(" && cp -f /system/etc/fonts.xml $B/etc/fonts.xml\n");

        String boot = find(am, "bootanimation.");
        if (boot != null) {
            String p = extract(c, "furry/" + boot, new File(cache, "bootanimation.zip"));
            s.append("cat '").append(p).append("' > /system/media/bootanimation.zip")
                    .append(" && chmod 644 /system/media/bootanimation.zip")
                    .append(" && chcon u:object_r:system_file:s0 /system/media/bootanimation.zip 2>/dev/null")
                    .append(" && echo '@@boot ok' || echo '@@boot fail'\n");
        } else {
            s.append("echo '@@boot skip'\n");
        }

        if (has(am, "furry/fonts.xml")) {
            String p = extract(c, "furry/fonts.xml", new File(cache, "fonts.xml"));
            s.append("cat '").append(p).append("' > /system/etc/fonts.xml")
                    .append(" && chmod 644 /system/etc/fonts.xml")
                    .append(" && chcon u:object_r:system_file:s0 /system/etc/fonts.xml 2>/dev/null")
                    .append(" && echo '@@font ok' || echo '@@font fail'\n");
        } else {
            s.append("echo '@@font skip'\n");
        }

        String font = findIn(am, "font", "");
        if (font != null) {
            String p = extract(c, "font/" + font, new File(cache, font));
            s.append("cp -f '").append(p).append("' /system/fonts/").append(font)
                    .append(" && chmod 644 /system/fonts/").append(font)
                    .append(" && chcon u:object_r:system_file:s0 /system/fonts/").append(font)
                    .append(" 2>/dev/null")
                    .append(" && echo '").append(font).append("' > $B/fontname")
                    .append(" && echo '@@fontfile ok' || echo '@@fontfile fail'\n");
        } else {
            s.append("echo '@@fontfile skip'\n");
        }

        // Акцент подменяет цвет темы. Оверлей кладём в /system рядом со
        // статическим ZerOSAccent.apk: он статический, поэтому включается
        // сам при загрузке и не требует pm install (который падает на
        // проверке подписи).
        if (has(am, "furry/accent.apk")) {
            String p = extract(c, "furry/accent.apk", new File(cache, "accent.apk"));
            s.append("cp -f '").append(p).append("' ").append(ACCENT_APK)
                    .append(" && chmod 644 ").append(ACCENT_APK)
                    .append(" && chcon u:object_r:vendor_overlay_file:s0 ").append(ACCENT_APK)
                    .append(" 2>/dev/null")
                    .append(" && echo '@@accent ok' || echo '@@accent fail'\n");
        } else {
            s.append("echo '@@accent skip'\n");
        }

        if (has(am, "furry/iconpack.apk")) {
            String p = extract(c, "furry/iconpack.apk", new File(cache, "iconpack.apk"));
            s.append("cp '").append(p).append("' /data/local/tmp/zerolab_icons.apk")
                    .append(" && pm install -r -t /data/local/tmp/zerolab_icons.apk >/dev/null 2>&1")
                    .append(" && echo '@@icons installed' || echo '@@icons fail'\n");
            // Включаем пак молча, через сам лончер: у ApplyIconPackActivity
            // прозрачная тема, она сразу закрывается и не показывает экран.
            s.append("sleep 1\n");
            s.append("am start --user 0 -n ").append(LAUNCHER).append('/').append(APPLY_ICONS)
                    .append(" --es packageName ").append(ICON_PKG)
                    .append(" >/dev/null 2>&1 && echo '@@icons applied' || echo '@@icons applyfail'\n");
            // Даём лончеру дописать настройки, прежде чем перезагружаться.
            s.append("sleep 2\n");
        } else {
            s.append("echo '@@icons skip'\n");
        }

        s.append("sync\n");
        s.append("mount -o ro,remount / >/dev/null 2>&1\n");
        s.append("echo '@@done'\n");
        return Root.run(c, s.toString(), line).ok();
    }

    // --- root: откатить --------------------------------------------------

    static boolean revertRoot(Context c, Root.Line line) {
        StringBuilder s = new StringBuilder();
        s.append("B=").append(BACKUP).append('\n');
        s.append("mount -o rw,remount / >/dev/null 2>&1\n");

        // Возвращаем оригинальные файлы из бэкапа. cat в тот же inode
        // сохраняет SELinux-метку, как делает и установщик ROM.
        s.append("[ -f $B/media/bootanimation.zip ] && cat $B/media/bootanimation.zip")
                .append(" > /system/media/bootanimation.zip\n");
        s.append("[ -f $B/etc/fonts.xml ] && cat $B/etc/fonts.xml")
                .append(" > /system/etc/fonts.xml\n");
        s.append("echo '@@boot off'\n");

        s.append("if [ -f $B/fontname ]; then rm -f \"/system/fonts/$(cat $B/fontname)\"; fi\n");
        s.append("echo '@@font off'\n");
        s.append("rm -f ").append(ACCENT_APK).append("; echo '@@accent off'\n");
        s.append("rm -rf ").append(MODULE).append('\n');

        // Сначала снимаем икон-пак, потом перезапускаем лончер: он загрузит
        // список пакетов заново и вернёт системные иконки. Кэш иконок
        // (app_icons.db) хранит уже отрисованные фурри-битмапы, поэтому его
        // тоже удаляем — иначе старые иконки остаются на месте.
        s.append("pm uninstall ").append(ICON_PKG).append(" >/dev/null 2>&1; ")
                .append("echo '@@icons off'\n");
        s.append("am force-stop ").append(LAUNCHER).append(" >/dev/null 2>&1\n");
        s.append("rm -f /data/data/").append(LAUNCHER).append("/databases/app_icons.db*\n");
        s.append("rm -rf /data/data/").append(LAUNCHER).append("/cache/*\n");

        // Живые обои ZerOS отключены в манифесте — включаем перед возвратом.
        s.append("pm enable ").append(WALL_PKG).append("/.MitaWallpaperService")
                .append(" >/dev/null 2>&1; echo '@@wallpaper ready'\n");

        s.append("rm -f /data/local/tmp/zerolab_icons.apk\n");
        s.append("sync\n");
        s.append("mount -o ro,remount / >/dev/null 2>&1\n");
        s.append("echo '@@done'\n");
        return Root.run(c, s.toString(), line).ok();
    }

    // --- helpers ---------------------------------------------------------

    static boolean has(AssetManager am, String path) {
        try {
            InputStream in = am.open(path);
            in.close();
            return true;
        } catch (IOException e) {
            return false;
        }
    }

    /** Ищет в assets/furry первый файл, начинающийся с prefix. */
    static String find(AssetManager am, String prefix) {
        return findIn(am, "furry", prefix);
    }

    static String findIn(AssetManager am, String dir, String prefix) {
        try {
            for (String n : am.list(dir)) {
                if (n.startsWith(prefix)) { return n; }
            }
        } catch (IOException ignored) {
        }
        return null;
    }

    static String extract(Context c, String asset, File dst) {
        try {
            InputStream in = c.getAssets().open(asset);
            try {
                OutputStream out = new FileOutputStream(dst);
                try {
                    byte[] buf = new byte[65536];
                    int n;
                    while ((n = in.read(buf)) > 0) { out.write(buf, 0, n); }
                } finally {
                    out.close();
                }
            } finally {
                in.close();
            }
        } catch (IOException e) {
            return "";
        }
        return dst.getAbsolutePath();
    }
}
