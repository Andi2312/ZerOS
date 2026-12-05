package org.zeroc.lab;

import android.content.Context;

import java.io.BufferedReader;
import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStreamReader;
import java.io.OutputStream;

/**
 * Запуск sh-скрипта через su. Скрипт пишется в кэш приложения и запускается
 * как `su -M -c "sh <файл>"`: так надёжнее, чем лить команды в stdin su,
 * и -M даёт глобальное пространство монтирования (видны модули Magisk).
 * Строки вывода отдаются слушателю.
 */
final class Root {

    interface Line {
        void onLine(String line);
    }

    static final class Result {
        final int code;
        Result(int code) { this.code = code; }
        boolean ok() { return code == 0; }
    }

    private Root() { }

    static Result run(Context c, String script, Line listener) {        Process p = null;
        File f = new File(c.getCacheDir(), "zrun.sh");
        try {
            OutputStream out = new FileOutputStream(f);
            try {
                out.write(script.getBytes("UTF-8"));
            } finally {
                out.close();
            }

            ProcessBuilder pb = new ProcessBuilder(
                    "su", "-M", "-c", "sh " + f.getAbsolutePath());
            pb.redirectErrorStream(true);
            p = pb.start();

            boolean any = false;
            BufferedReader r = new BufferedReader(
                    new InputStreamReader(p.getInputStream(), "UTF-8"));
            String line;
            while ((line = r.readLine()) != null) {
                any = true;
                if (listener != null) { listener.onLine(line); }
            }
            int code = p.waitFor();
            if (!any && listener != null) {
                listener.onLine("@@error su: no output");
            }
            return new Result(code);
        } catch (Exception e) {
            if (listener != null) { listener.onLine("@@error " + e.getMessage()); }
            return new Result(-1);
        } finally {
            if (p != null) { p.destroy(); }
            //noinspection ResultOfMethodCallIgnored
            f.delete();
        }
    }

    /** Простая root-команда без скрипта и вывода (погасить/разбудить экран). */
    static void exec(String command) {
        Process p = null;
        try {
            p = new ProcessBuilder("su", "-M", "-c", command)
                    .redirectErrorStream(true).start();
            p.waitFor();
        } catch (Exception ignored) {
        } finally {
            if (p != null) { p.destroy(); }
        }
    }

    /** Перезагрузка через root (если PowerManager.REBOOT недоступен). */
    static void reboot() {
        try {
            Process p = new ProcessBuilder("su", "-c", "reboot").redirectErrorStream(true).start();
            p.waitFor();
        } catch (Exception ignored) {
        }
    }
}
