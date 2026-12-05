package org.zeroc.lab;

import android.app.Activity;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.PowerManager;
import android.util.Log;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.TextView;

/**
 * ZerOS Lab. Открывается из меню или кодом *#*#93767#*#*.
 *
 * Если фурри-режим ещё не включён — спрашивает «Вы точно хотите перейти в
 * фурри режим?» и после «ДА» ставит обои, шрифт, загрузочную анимацию,
 * фиолетовый акцент и иконки, затем перезагружает телефон.
 *
 * Если режим уже включён — показывает обратный вопрос («Вы точно хотите
 * перейти в обычный режим?») и после «ДА» возвращает всё как было.
 *
 * Смена идёт незаметно: сразу после «ДА» экран гаснет (и на всякий случай
 * закрывается чёрным), всё меняется в фоне, потом перезагрузка. Пользователь
 * видит только результат после включения.
 *
 * Диалоги — картинки из макета (res/drawable-nodpi), 756x356: поверх них
 * лежат прозрачные зоны нажатия по координатам кнопок.
 */
public class MainActivity extends Activity {

    private static final String TAG = "ZerOSLab";

    private static final int PINK  = 0xFFFFA6C9;
    private static final int INK   = 0xFF000000;
    private static final int WHITE = 0xFFFFFFFF;

    // координаты кнопок в макете 756x356
    private static final int IMG_W = 756;
    private static final int IMG_H = 356;
    private static final int BTN_NO_X = 174;
    private static final int BTN_YES_X = 378;
    private static final int BTN_Y = 232;
    private static final int BTN_W = 192;
    private static final int BTN_H = 59;

    private final Handler ui = new Handler(Looper.getMainLooper());

    private Typeface font;

    private boolean furryMode;
    private boolean bootOk, fontOk, accentOk, iconsOk;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        font = loadFont();
        if (Furry.busy) {
            showBusy();
            return;
        }
        furryMode = Furry.isActive(this);
        showConfirm();
    }

    /** Экран на время работы: смена оверлея пересоздаёт активность. */
    private void showBusy() {
        setContentView(blankScreen());

        ui.postDelayed(new Runnable() {
            @Override public void run() {
                if (Furry.busy) {
                    ui.postDelayed(this, 500);
                    return;
                }
                if (isFinishing() || isDestroyed()) { return; }
                String err = Furry.error;
                if (err != null) {
                    Furry.error = null;
                    wakeScreen();
                    showFail(err);
                } else {
                    furryMode = Furry.isActive(MainActivity.this);
                    showConfirm();
                }
            }
        }, 500);
    }

    private Typeface loadFont() {
        try {
            return Typeface.createFromAsset(getAssets(), "font/ComicRelief-Bold.ttf");
        } catch (Exception e) {
            return Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD);
        }
    }

    private int dp(float v) {
        return (int) (v * getResources().getDisplayMetrics().density + 0.5f);
    }

    private float sp(float v) {
        return TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, v,
                getResources().getDisplayMetrics());
    }

    /** Масштаб макета под ширину экрана. */
    private float k() {
        return getResources().getDisplayMetrics().widthPixels / (float) IMG_W;
    }

    private FrameLayout screen() {
        FrameLayout root = new FrameLayout(this);
        root.setBackgroundColor(0x00000000);
        return root;
    }

    /** Чёрная заглушка: прячет всё, пока меняется тема. */
    private FrameLayout blankScreen() {
        FrameLayout root = new FrameLayout(this);
        root.setBackgroundColor(0xFF000000);
        return root;
    }

    private FrameLayout cardImage(int res) {
        FrameLayout holder = new FrameLayout(this);
        ImageView img = new ImageView(this);
        img.setImageResource(res);
        img.setScaleType(ImageView.ScaleType.FIT_XY);
        holder.addView(img, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        return holder;
    }

    private void putCard(FrameLayout root, FrameLayout card) {
        root.addView(card, new FrameLayout.LayoutParams(
                getResources().getDisplayMetrics().widthPixels,
                Math.round(IMG_H * k()), Gravity.CENTER));
    }

    private FrameLayout.LayoutParams at(int x, int y, int w, int h) {
        FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(
                Math.round(w * k()), Math.round(h * k()));
        lp.leftMargin = Math.round(x * k());
        lp.topMargin = Math.round(y * k());
        return lp;
    }

    /** Прозрачная зона нажатия поверх нарисованной кнопки. */
    private void zone(FrameLayout card, int x, View.OnClickListener l) {
        View v = new View(this);
        v.setClickable(true);
        v.setOnClickListener(l);
        card.addView(v, at(x, BTN_Y, BTN_W, BTN_H));
    }

    /** Кнопка, нарисованная кодом (для экрана ошибки). */
    private View button(String label, int bg, float radiusDp, int fg, boolean comic,
                        View.OnClickListener l) {
        FrameLayout b = new FrameLayout(this);
        GradientDrawable g = new GradientDrawable();
        g.setColor(bg);
        g.setCornerRadius(dp(radiusDp));
        b.setBackground(g);
        b.setClickable(true);
        b.setFocusable(true);
        b.setOnClickListener(l);

        View t;
        if (comic) {
            SketchText st = new SketchText(this, sp(16), font, 0);
            st.setText(label);
            st.setColors(fg, INK);
            t = st;
        } else {
            TextView tv = new TextView(this);
            tv.setText(label);
            tv.setTextSize(16);
            tv.setTextColor(fg);
            tv.setIncludeFontPadding(false);
            t = tv;
        }
        b.addView(t, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT,
                Gravity.CENTER));
        return b;
    }

    // --- диалог ----------------------------------------------------------

    private void showConfirm() {
        FrameLayout root = screen();
        FrameLayout card = cardImage(furryMode
                ? R.drawable.dialog_back_confirm
                : R.drawable.dialog_confirm);

        zone(card, BTN_NO_X, new View.OnClickListener() {
            @Override public void onClick(View v) { finishAffinity(); }
        });
        zone(card, BTN_YES_X, new View.OnClickListener() {
            @Override public void onClick(View v) { showProgress(); }
        });

        putCard(root, card);
        setContentView(root);
    }

    // --- смена режима ----------------------------------------------------

    private void showProgress() {
        bootOk = fontOk = accentOk = iconsOk = false;

        Furry.busy = true;
        Furry.busyRevert = furryMode;
        Furry.error = null;

        // Мгновенно закрываем экран чёрным, через секунду погасим его совсем:
        // так не видно, как меняются обои и иконки.
        setContentView(blankScreen());

        new Thread(new Runnable() {
            @Override public void run() {
                if (furryMode) {
                    revert();
                } else {
                    apply();
                }
            }
        }).start();
    }

    private void apply() {
        screenOff();

        try {
            Furry.applyWallpaper(this);
        } catch (Exception e) {
            Log.w(TAG, "wallpaper: " + e);
        }

        boolean rootOk = Furry.applyRoot(this, new Root.Line() {
            @Override public void onLine(String line) { handleMarker(line); }
        });

        final boolean ok = rootOk;
        ui.post(new Runnable() {
            @Override public void run() { finishApply(ok); }
        });
    }

    private void revert() {
        screenOff();

        boolean rootOk = Furry.revertRoot(this, new Root.Line() {
            @Override public void onLine(String line) { handleMarker(line); }
        });

        try {
            Furry.restoreWallpaper(this);
        } catch (Exception e) {
            Log.w(TAG, "wallpaper back: " + e);
        }

        final boolean ok = rootOk;
        ui.post(new Runnable() {
            @Override public void run() { finishRevert(ok); }
        });
    }

    private void handleMarker(String line) {
        if (line.startsWith("@@boot ok")) {
            bootOk = true;
        } else if (line.startsWith("@@font ok") || line.startsWith("@@fontfile ok")) {
            fontOk = true;
        } else if (line.startsWith("@@accent ok")) {
            accentOk = true;
        } else if (line.startsWith("@@icons installed") || line.startsWith("@@icons applied")) {
            iconsOk = true;
        } else if (line.startsWith("@@error")) {
            Log.w(TAG, "root: " + line.substring(7).trim());
        }
    }

    private void finishApply(boolean rootOk) {
        boolean theme = bootOk || fontOk || accentOk || iconsOk;
        if (rootOk && theme) {
            Furry.setActive(this, true);
            reboot("furry");
        } else {
            fail("Не получилось применить тему.\nНужен root (Magisk).");
        }
    }

    private void finishRevert(boolean rootOk) {
        if (rootOk) {
            Furry.setActive(this, false);
            reboot("normal");
        } else {
            fail("Не получилось вернуть тему.\nНужен root (Magisk).");
        }
    }

    /**
     * Ошибка: будим экран и показываем карточку. Если активность уже
     * пересоздалась (оверлей), её экран ожидания сам покажет ошибку.
     */
    private void fail(final String message) {
        Furry.busy = false;
        Furry.error = message;
        ui.post(new Runnable() {
            @Override public void run() {
                if (isFinishing() || isDestroyed()) { return; }
                Furry.error = null;
                wakeScreen();
                showFail(message);
            }
        });
    }

    private void showFail(String message) {
        FrameLayout root = screen();
        FrameLayout card = cardImage(furryMode
                ? R.drawable.dialog_back_card
                : R.drawable.dialog_card);

        TextView t = new TextView(this);
        t.setTypeface(font);
        t.setTextSize(13);
        t.setTextColor(INK);
        t.setGravity(Gravity.CENTER);
        t.setText(message);
        card.addView(t, at(70, 180, 590, 48));

        View close = button("Закрыть", WHITE, 0, INK, false, new View.OnClickListener() {
            @Override public void onClick(View v) { finishAffinity(); }
        });
        card.addView(close, at(BTN_NO_X, BTN_Y, BTN_W, BTN_H));

        View still = button("Всё равно", PINK, 15, WHITE, true, new View.OnClickListener() {
            @Override public void onClick(View v) { reboot(furryMode ? "furry" : "normal"); }
        });
        card.addView(still, at(BTN_YES_X, BTN_Y, BTN_W, BTN_H));

        putCard(root, card);
        setContentView(root);
    }

    // --- экран и перезагрузка -------------------------------------------

    private void screenOff() {
        Root.exec("input keyevent 223");   // KEYCODE_SLEEP
    }

    private void wakeScreen() {
        new Thread(new Runnable() {
            @Override public void run() { Root.exec("input keyevent 224"); }
        }).start();
    }

    private void reboot(final String reason) {
        try {
            PowerManager pm = (PowerManager) getSystemService(POWER_SERVICE);
            pm.reboot(reason);
        } catch (Throwable t) {
            Log.w(TAG, "reboot: " + t);
            new Thread(new Runnable() {
                @Override public void run() { Root.exec("reboot"); }
            }).start();
        }
    }
}
