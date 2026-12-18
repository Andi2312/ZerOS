package org.zeroc.about;

import android.app.Activity;
import android.content.Context;
import android.content.res.Configuration;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Build;
import android.util.TypedValue;
import android.view.ContextThemeWrapper;
import android.view.Gravity;
import android.view.View;
import android.view.Window;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

/**
 * Minimal iOS-style "grouped list" UI builder: large title, section headers,
 * rounded cards with label/value rows and inset separators.
 *
 * Colours are taken from the running system theme (framework
 * colorBackground / colorBackgroundFloating / textColorPrimary / colorAccent),
 * so the screens follow the current ZerOS theme — e.g. the Polish theme, whose
 * RRO recolours the framework background, also recolours these screens.
 *
 * Deliberately no Material widgets: everything is framework views so the look
 * matches iOS "About / Battery" screens instead of Material cards.
 */
final class IosUi {

    private IosUi() { }

    // Palette cache: the resolved colours depend only on the current night mode.
    private static boolean cached;
    private static boolean cachedDark;
    private static int cBg;
    private static int cCard;
    private static int cPrimary;
    private static int cSecondary;
    private static int cAccent;

    static boolean dark(Activity a) {
        int mode = a.getResources().getConfiguration().uiMode
                & Configuration.UI_MODE_NIGHT_MASK;
        return mode == Configuration.UI_MODE_NIGHT_YES;
    }

    static int dp(Activity a, float v) {
        return Math.round(v * a.getResources().getDisplayMetrics().density);
    }

    /** Resolve a framework colour attribute from a DeviceDefault theme context. */
    private static int resolve(Activity a, int attr, int fallback) {
        int style = dark(a)
                ? android.R.style.Theme_DeviceDefault
                : android.R.style.Theme_DeviceDefault_Light;
        Context ctx = new ContextThemeWrapper(a, style);
        TypedValue tv = new TypedValue();
        if (ctx.getTheme().resolveAttribute(attr, tv, true)) {
            try {
                if (tv.resourceId != 0) {
                    return ctx.getResources().getColor(tv.resourceId, ctx.getTheme());
                }
                if (tv.type >= TypedValue.TYPE_FIRST_COLOR_INT
                        && tv.type <= TypedValue.TYPE_LAST_COLOR_INT) {
                    return tv.data;
                }
            } catch (Exception ignored) {
                // fall through to the fallback
            }
        }
        return fallback;
    }

    private static void ensure(Activity a) {
        boolean d = dark(a);
        if (cached && cachedDark == d) {
            return;
        }
        cBg = resolve(a, android.R.attr.colorBackground,
                d ? 0xFF000000 : 0xFFF2F2F7);
        cCard = resolve(a, android.R.attr.colorBackgroundFloating,
                d ? 0xFF1C1C1E : 0xFFFFFFFF);
        cPrimary = resolve(a, android.R.attr.textColorPrimary,
                d ? 0xFFFFFFFF : 0xFF000000);
        cSecondary = resolve(a, android.R.attr.textColorSecondary,
                d ? 0x8FFFFFFF : 0x8A000000);
        cAccent = resolve(a, android.R.attr.colorAccent, 0xFFD01F3C);
        cached = true;
        cachedDark = d;
    }

    static int bg(Activity a)        { ensure(a); return cBg; }
    static int cardColor(Activity a) { ensure(a); return cCard; }
    static int primary(Activity a)   { ensure(a); return cPrimary; }
    static int secondary(Activity a) { ensure(a); return cSecondary; }
    static int accent(Activity a)    { ensure(a); return cAccent; }
    static int green()               { return 0xFF34C759; }
    static int red()                 { return 0xFFFF3B30; }

    /** Paint the status/navigation bars to match the grouped background. */
    static void setupWindow(Activity a) {
        Window w = a.getWindow();
        int bg = bg(a);
        w.setStatusBarColor(bg);
        w.setNavigationBarColor(bg);
        View decor = w.getDecorView();
        int flags = decor.getSystemUiVisibility();
        if (dark(a)) {
            flags &= ~View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR;
        } else {
            flags |= View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR;
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            if (dark(a)) {
                flags &= ~View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR;
            } else {
                flags |= View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR;
            }
        }
        decor.setSystemUiVisibility(flags);
    }

    static ScrollView page(Activity a) {
        ScrollView sv = new ScrollView(a);
        sv.setFillViewport(true);
        sv.setBackgroundColor(bg(a));
        return sv;
    }

    static LinearLayout column(Activity a) {
        LinearLayout c = new LinearLayout(a);
        c.setOrientation(LinearLayout.VERTICAL);
        c.setPadding(dp(a, 20), dp(a, 4), dp(a, 20), dp(a, 40));
        return c;
    }

    static TextView largeTitle(Activity a, String text) {
        TextView v = new TextView(a);
        v.setText(text);
        v.setTextColor(primary(a));
        v.setTextSize(34);
        v.setTypeface(Typeface.create("sans-serif", Typeface.BOLD));
        v.setPadding(dp(a, 4), dp(a, 12), dp(a, 4), dp(a, 12));
        return v;
    }

    static TextView sectionHeader(Activity a, String text) {
        TextView v = new TextView(a);
        v.setText(text.toUpperCase());
        v.setTextColor(secondary(a));
        v.setTextSize(13);
        v.setLetterSpacing(0.02f);
        v.setPadding(dp(a, 16), dp(a, 22), dp(a, 16), dp(a, 8));
        return v;
    }

    static LinearLayout card(Activity a) {
        LinearLayout c = new LinearLayout(a);
        c.setOrientation(LinearLayout.VERTICAL);
        GradientDrawable d = new GradientDrawable();
        d.setColor(cardColor(a));
        d.setCornerRadius(dp(a, 12));
        c.setBackground(d);
        return c;
    }

    static View divider(Activity a) {
        LinearLayout wrap = new LinearLayout(a);
        wrap.setOrientation(LinearLayout.VERTICAL);
        wrap.setPadding(dp(a, 16), 0, 0, 0);
        View line = new View(a);
        line.setBackgroundColor(sep(a));
        wrap.addView(line, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, Math.max(1, dp(a, 0.4f))));
        return wrap;
    }

    /** Separator colour derived from the primary text colour at low alpha. */
    static int sep(Activity a) {
        int p = primary(a);
        return (p & 0x00FFFFFF) | (dark(a) ? 0x2E000000 : 0x1A000000);
    }

    static View row(Activity a, String label, String value) {
        LinearLayout r = new LinearLayout(a);
        r.setOrientation(LinearLayout.HORIZONTAL);
        r.setGravity(Gravity.CENTER_VERTICAL);
        r.setPadding(dp(a, 16), dp(a, 12), dp(a, 16), dp(a, 12));

        TextView l = new TextView(a);
        l.setText(label);
        l.setTextColor(primary(a));
        l.setTextSize(16);
        r.addView(l, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT));

        TextView v = new TextView(a);
        v.setText(value);
        v.setTextColor(secondary(a));
        v.setTextSize(16);
        v.setGravity(Gravity.END);
        v.setMaxLines(2);
        v.setEllipsize(android.text.TextUtils.TruncateAt.END);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
        lp.leftMargin = dp(a, 16);
        r.addView(v, lp);
        return r;
    }

    /** Clickable row (with ripple) — e.g. the build number. */
    static View rowClickable(Activity a, String label, String value, View.OnClickListener l) {
        View r = row(a, label, value);
        TypedValue tv = new TypedValue();
        if (a.getTheme().resolveAttribute(android.R.attr.selectableItemBackground, tv, true)
                && tv.resourceId != 0) {
            r.setBackground(a.getDrawable(tv.resourceId));
        }
        r.setClickable(true);
        r.setOnClickListener(l);
        return r;
    }

    static void section(Activity a, LinearLayout parent, String header, String[][] rows) {
        parent.addView(sectionHeader(a, header));
        LinearLayout c = card(a);
        for (int i = 0; i < rows.length; i++) {
            c.addView(row(a, rows[i][0], rows[i][1]));
            if (i < rows.length - 1) {
                c.addView(divider(a));
            }
        }
        parent.addView(c);
    }

    static TextView footer(Activity a, String text) {
        TextView v = new TextView(a);
        v.setText(text);
        v.setTextColor(secondary(a));
        v.setTextSize(12);
        v.setGravity(Gravity.CENTER);
        v.setPadding(0, dp(a, 28), 0, 0);
        return v;
    }
}
