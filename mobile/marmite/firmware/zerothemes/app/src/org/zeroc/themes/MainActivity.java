package org.zeroc.themes;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.DialogInterface;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.PowerManager;
import android.util.Log;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.RadioButton;
import android.widget.TextView;
import android.widget.Toast;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.util.ArrayList;
import java.util.List;

/**
 * ZerOS Themes — выбор оформления системы.
 *
 * Список тем, отметка включённой (по persist-свойству — читается без root) и
 * применение выбранной: включает/выключает RRO-оверлеи, ставит свойство
 * плиток и перезагружает телефон — оформление фреймворка подхватывается
 * только при загрузке.
 */
public class MainActivity extends Activity {

    private static final String TAG = "ZerOSThemes";

    /** Применение переживает пересоздание активности (меняется оверлей). */
    private static volatile boolean busy;

    private final Handler ui = new Handler(Looper.getMainLooper());
    private final List<RadioButton> checks = new ArrayList<>();

    private TextView note;
    private String current;        // id включённой темы
    private boolean applying;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        if (busy) {
            showBusy();
            return;
        }
        setContentView(R.layout.activity_main);
        note = (TextView) findViewById(R.id.note);
        buildRows();
        refresh();
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (!busy && !applying && note != null) { refresh(); }
    }

    // --- экран ------------------------------------------------------------

    private int dp(float v) {
        return (int) (v * getResources().getDisplayMetrics().density + 0.5f);
    }

    private void buildRows() {
        LinearLayout box = (LinearLayout) findViewById(R.id.themes);
        box.removeAllViews();
        checks.clear();

        TypedValue bg = new TypedValue();
        getTheme().resolveAttribute(android.R.attr.selectableItemBackground, bg, true);

        int secondary = 0;
        TypedValue tv = new TypedValue();
        if (getTheme().resolveAttribute(android.R.attr.textColorSecondary, tv, true)) {
            secondary = getResources().getColor(tv.resourceId, getTheme());
        }

        for (final Theme theme : Themes.ALL) {
            LinearLayout row = new LinearLayout(this);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.setPadding(0, dp(12), 0, dp(12));
            if (bg.resourceId != 0) {
                row.setBackground(getDrawable(bg.resourceId));
            }

            RadioButton check = new RadioButton(this);
            check.setClickable(false);
            check.setFocusable(false);
            check.setId(View.generateViewId());
            row.addView(check);

            LinearLayout texts = new LinearLayout(this);
            texts.setOrientation(LinearLayout.VERTICAL);
            texts.setPadding(dp(8), 0, 0, 0);

            TextView title = new TextView(this);
            title.setText(theme.titleRes);
            title.setTextSize(17);
            texts.addView(title);

            TextView summary = new TextView(this);
            summary.setText(theme.summaryRes);
            summary.setTextSize(13);
            if (secondary != 0) { summary.setTextColor(secondary); }
            texts.addView(summary);

            row.addView(texts, new LinearLayout.LayoutParams(
                    0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

            row.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) { ask(theme); }
            });
            box.addView(row);
            checks.add(check);
        }
    }

    /** Чёрный экран на время применения темы. */
    private void showBusy() {
        TextView t = new TextView(this);
        t.setText(R.string.themes_working);
        t.setGravity(Gravity.CENTER);
        t.setTextSize(16);
        t.setBackgroundColor(0xFF000000);
        t.setTextColor(0xFFFFFFFF);
        setContentView(t);
    }

    // --- состояние --------------------------------------------------------

    /** Состояние темы берётся из persist-свойства: root для этого не нужен. */
    private void refresh() {
        new Thread(new Runnable() {
            @Override public void run() {
                final String value = exec("getprop", Themes.POLISH_PROP);
                ui.post(new Runnable() {
                    @Override public void run() { showState(Themes.stateFromProp(value)); }
                });
            }
        }).start();
    }

    private void showState(String state) {
        if (isFinishing() || isDestroyed() || note == null) { return; }
        current = state;
        for (int i = 0; i < checks.size() && i < Themes.ALL.length; i++) {
            checks.get(i).setChecked(Themes.ALL[i].id.equals(current));
        }
        note.setText(R.string.themes_note);
    }

    /** Вывод команды (без root). */
    private String exec(String... command) {
        Process p = null;
        try {
            p = new ProcessBuilder(command).redirectErrorStream(true).start();
            BufferedReader r = new BufferedReader(
                    new InputStreamReader(p.getInputStream(), "UTF-8"));
            StringBuilder sb = new StringBuilder();
            String line;
            while ((line = r.readLine()) != null) { sb.append(line).append('\n'); }
            p.waitFor();
            return sb.toString();
        } catch (Exception e) {
            Log.w(TAG, "exec: " + e);
            return "";
        } finally {
            if (p != null) { p.destroy(); }
        }
    }

    // --- применение -------------------------------------------------------

    private void ask(final Theme theme) {
        if (applying) { return; }
        if (theme.id.equals(current)) {
            Toast.makeText(this, R.string.themes_already, Toast.LENGTH_SHORT).show();
            return;
        }
        new AlertDialog.Builder(this)
                .setTitle(getString(R.string.themes_confirm_title,
                        getString(theme.titleRes)))
                .setMessage(R.string.themes_confirm_text)
                .setPositiveButton(R.string.themes_apply,
                        new DialogInterface.OnClickListener() {
                            @Override public void onClick(DialogInterface d, int w) {
                                apply(theme);
                            }
                        })
                .setNegativeButton(R.string.themes_cancel, null)
                .show();
    }

    private void apply(final Theme theme) {
        applying = true;
        showBusy();

        new Thread(new Runnable() {
            @Override public void run() {
                final StringBuilder out = new StringBuilder();
                final boolean su = Root.run(MainActivity.this,
                        Themes.applyScript(theme), new Root.Line() {
                            @Override public void onLine(String line) {
                                out.append(line).append('\n');
                            }
                        }).ok();
                Log.i(TAG, "apply " + theme.id + " su=" + su + "\n" + out);

                final Boolean ok = su ? Themes.verify(theme.id, out.toString()) : null;

                ui.post(new Runnable() {
                    @Override public void run() {
                        applying = false;
                        if (ok == null) {
                            fail(R.string.themes_no_root);
                            return;
                        }
                        if (!ok) {
                            fail(R.string.themes_missing);
                            return;
                        }
                        busy = true;
                        reboot();
                    }
                });
            }
        }).start();
    }

    private void fail(int message) {
        if (isFinishing() || isDestroyed()) { return; }
        new AlertDialog.Builder(this)
                .setMessage(message)
                .setPositiveButton(android.R.string.ok, null)
                .show();
        setContentView(R.layout.activity_main);
        note = (TextView) findViewById(R.id.note);
        buildRows();
        refresh();
    }

    private void reboot() {
        try {
            PowerManager pm = (PowerManager) getSystemService(POWER_SERVICE);
            pm.reboot("theme");
        } catch (Throwable t) {
            Log.w(TAG, "reboot: " + t);
            new Thread(new Runnable() {
                @Override public void run() { Root.reboot(); }
            }).start();
        }
    }
}
