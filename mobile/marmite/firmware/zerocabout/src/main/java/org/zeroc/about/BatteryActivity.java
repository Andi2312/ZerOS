package org.zeroc.about;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.os.BatteryManager;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import androidx.appcompat.app.AppCompatActivity;

import java.util.Locale;

/**
 * ZerOS "Battery" screen, iOS style and extended: a large battery glyph with
 * the percentage, then grouped cards with state (level, status, power source,
 * health, temperature, voltage, technology) and capacity (charge, estimated
 * full capacity, current, remaining time).
 *
 * Colours come from the system theme (see IosUi), so the screen follows the
 * current ZerOS theme. Live: it listens to ACTION_BATTERY_CHANGED.
 */
public class BatteryActivity extends AppCompatActivity {

    private LinearLayout sections;
    private BatteryBar bar;
    private TextView percentView;
    private TextView statusView;
    private boolean receiverOn;

    private final BroadcastReceiver receiver = new BroadcastReceiver() {
        @Override public void onReceive(Context c, Intent intent) { render(intent); }
    };

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        IosUi.setupWindow(this);
        build();
    }

    @Override
    protected void onStart() {
        super.onStart();
        if (!receiverOn) {
            registerReceiver(receiver, new IntentFilter(Intent.ACTION_BATTERY_CHANGED));
            receiverOn = true;
        }
    }

    @Override
    protected void onStop() {
        super.onStop();
        if (receiverOn) {
            try { unregisterReceiver(receiver); } catch (Exception ignored) { }
            receiverOn = false;
        }
    }

    private void build() {
        ScrollView sv = IosUi.page(this);
        LinearLayout col = IosUi.column(this);

        col.addView(IosUi.largeTitle(this, "Аккумулятор"));

        LinearLayout card = IosUi.card(this);
        card.setPadding(0, IosUi.dp(this, 22), 0, IosUi.dp(this, 22));

        bar = new BatteryBar(this);
        LinearLayout.LayoutParams blp = new LinearLayout.LayoutParams(
                IosUi.dp(this, 184), IosUi.dp(this, 78));
        blp.gravity = Gravity.CENTER_HORIZONTAL;
        card.addView(bar, blp);

        percentView = new TextView(this);
        percentView.setTextSize(38);
        percentView.setTextColor(IosUi.primary(this));
        percentView.setTypeface(Typeface.create("sans-serif", Typeface.BOLD));
        percentView.setGravity(Gravity.CENTER);
        percentView.setPadding(0, IosUi.dp(this, 14), 0, 0);
        card.addView(percentView);

        statusView = new TextView(this);
        statusView.setTextSize(15);
        statusView.setTextColor(IosUi.secondary(this));
        statusView.setGravity(Gravity.CENTER);
        statusView.setPadding(0, IosUi.dp(this, 4), 0, 0);
        card.addView(statusView);

        col.addView(card);

        sections = new LinearLayout(this);
        sections.setOrientation(LinearLayout.VERTICAL);
        col.addView(sections);

        sv.addView(col);
        setContentView(sv);

        render(registerReceiver(null, new IntentFilter(Intent.ACTION_BATTERY_CHANGED)));
    }

    private void render(Intent b) {
        if (b == null || sections == null) { return; }

        int level = b.getIntExtra(BatteryManager.EXTRA_LEVEL, -1);
        int scale = b.getIntExtra(BatteryManager.EXTRA_SCALE, -1);
        int pct = (level >= 0 && scale > 0) ? Math.round(level * 100f / scale) : -1;

        int status = b.getIntExtra(BatteryManager.EXTRA_STATUS,
                BatteryManager.BATTERY_STATUS_UNKNOWN);
        int plugged = b.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0);
        int health = b.getIntExtra(BatteryManager.EXTRA_HEALTH,
                BatteryManager.BATTERY_HEALTH_UNKNOWN);
        int temp = b.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, Integer.MIN_VALUE);
        int volt = b.getIntExtra(BatteryManager.EXTRA_VOLTAGE, -1);
        String tech = b.getStringExtra(BatteryManager.EXTRA_TECHNOLOGY);

        BatteryManager bm = (BatteryManager) getSystemService(BATTERY_SERVICE);
        long counter = bm == null ? 0 : bm.getLongProperty(BatteryManager.BATTERY_PROPERTY_CHARGE_COUNTER);
        long current = bm == null ? 0 : bm.getLongProperty(BatteryManager.BATTERY_PROPERTY_CURRENT_NOW);

        boolean charging = status == BatteryManager.BATTERY_STATUS_CHARGING
                || plugged != 0;

        double chargeMah = counter > 0 ? counter / 1000.0 : -1;
        double currentMah = (current > Long.MIN_VALUE && current != 0) ? current / 1000.0 : 0;
        double fullMah = (pct > 0 && chargeMah > 0) ? chargeMah * 100.0 / pct : -1;

        String statusText = statusText(status);
        String plugText = plugText(plugged);
        String healthText = healthText(health);
        String tempText = temp == Integer.MIN_VALUE ? "—"
                : String.format(new Locale("ru", "RU"), "%.1f °C", temp / 10.0);
        String voltText = volt > 0
                ? String.format(new Locale("ru", "RU"), "%.2f В", volt / 1000.0) : "—";
        String techText = (tech == null || tech.trim().isEmpty()) ? "—" : tech;

        String chargeText = chargeMah > 0
                ? String.format(new Locale("ru", "RU"), "%.0f мА·ч", chargeMah) : "—";
        String fullText = fullMah > 0
                ? String.format(new Locale("ru", "RU"), "%.0f мА·ч", fullMah) : "—";
        String currentText = currentMah != 0
                ? String.format(new Locale("ru", "RU"), "%+.0f мА", currentMah) : "—";
        String timeText = timeText(chargeMah, fullMah, currentMah, current != 0, charging);

        // Large glyph + captions. Charging is green; otherwise the theme accent;
        // below 20% it turns red.
        if (bar != null) {
            bar.setLevel(pct < 0 ? 0 : pct);
            int fill;
            if (pct >= 0 && pct < 20) {
                fill = IosUi.red();
            } else if (charging) {
                fill = IosUi.green();
            } else {
                fill = IosUi.accent(this);
            }
            bar.setColors(IosUi.secondary(this), fill);
        }
        if (percentView != null) {
            percentView.setText(pct < 0 ? "—" : pct + " %");
        }
        if (statusView != null) {
            String line = statusText;
            if (!"—".equals(plugText)) { line = line + " · " + plugText; }
            statusView.setText(line);
        }

        if (sections == null) { return; }
        sections.removeAllViews();
        IosUi.section(this, sections, "Состояние", new String[][]{
                {"Уровень", pct < 0 ? "—" : pct + " %"},
                {"Статус", statusText},
                {"Питание", plugText},
                {"Здоровье", healthText},
                {"Температура", tempText},
                {"Напряжение", voltText},
                {"Технология", techText},
        });
        IosUi.section(this, sections, "Ёмкость", new String[][]{
                {"Заряд", chargeText},
                {"Оценка полной ёмкости", fullText},
                {"Ток", currentText},
                {charging ? "До полного заряда" : "Осталось", timeText},
        });
    }

    private String statusText(int status) {
        switch (status) {
            case BatteryManager.BATTERY_STATUS_CHARGING:
                return "Заряжается";
            case BatteryManager.BATTERY_STATUS_DISCHARGING:
                return "Разряжается";
            case BatteryManager.BATTERY_STATUS_FULL:
                return "Полностью заряжен";
            case BatteryManager.BATTERY_STATUS_NOT_CHARGING:
                return "Не заряжается";
            default:
                return "—";
        }
    }

    private String plugText(int plugged) {
        switch (plugged) {
            case BatteryManager.BATTERY_PLUGGED_AC:
                return "От сети";
            case BatteryManager.BATTERY_PLUGGED_USB:
                return "USB";
            case BatteryManager.BATTERY_PLUGGED_WIRELESS:
                return "Беспроводная";
            default:
                return "От батареи";
        }
    }

    private String healthText(int health) {
        switch (health) {
            case BatteryManager.BATTERY_HEALTH_GOOD:
                return "Хорошее";
            case BatteryManager.BATTERY_HEALTH_OVERHEAT:
                return "Перегрев";
            case BatteryManager.BATTERY_HEALTH_DEAD:
                return "Изношен";
            case BatteryManager.BATTERY_HEALTH_OVER_VOLTAGE:
                return "Перенапряжение";
            case BatteryManager.BATTERY_HEALTH_COLD:
                return "Переохлаждение";
            case BatteryManager.BATTERY_HEALTH_UNSPECIFIED_FAILURE:
                return "Неизвестно";
            default:
                return "—";
        }
    }

    /** Rough estimate from charge counter and instantaneous current. */
    private String timeText(double chargeMah, double fullMah, double currentMah,
                            boolean hasCurrent, boolean charging) {
        if (!hasCurrent || currentMah == 0) { return "—"; }
        double hours;
        if (charging && fullMah > 0 && fullMah > chargeMah) {
            hours = (fullMah - chargeMah) / Math.abs(currentMah);
        } else if (chargeMah > 0) {
            hours = chargeMah / Math.abs(currentMah);
        } else {
            return "—";
        }
        if (!(hours > 0) || Double.isInfinite(hours) || Double.isNaN(hours) || hours > 99) {
            return "—";
        }
        int h = (int) hours;
        int m = (int) Math.round((hours - h) * 60);
        if (m == 60) { h += 1; m = 0; }
        return String.format(new Locale("ru", "RU"), "%d ч %02d мин", h, m);
    }

    /**
     * iOS-like battery glyph: a rounded outline with a small nib on the right
     * and a proportional fill, with the percentage drawn inside the cell.
     */
    static final class BatteryBar extends View {
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final float density;
        private int level;
        private int strokeColor = 0x8FFFFFFF;
        private int fillColor = 0xFF34C759;

        BatteryBar(Context c) {
            super(c);
            density = c.getResources().getDisplayMetrics().density;
        }

        void setLevel(int value) {
            level = Math.max(0, Math.min(100, value));
            invalidate();
        }

        void setColors(int stroke, int fill) {
            strokeColor = stroke;
            fillColor = fill;
            invalidate();
        }

        @Override
        protected void onDraw(Canvas canvas) {
            int w = getWidth();
            int h = getHeight();
            float nubW = 7 * density;
            float gap = 3 * density;
            float bodyW = w - nubW - gap;
            float r = h * 0.24f;

            // Outline (the cell).
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeWidth(2.5f * density);
            paint.setColor(strokeColor);
            RectF body = new RectF(1.25f * density, 1.25f * density,
                    bodyW - 1.25f * density, h - 1.25f * density);
            canvas.drawRoundRect(body, r, r, paint);

            // Nib (the terminal).
            paint.setStyle(Paint.Style.FILL);
            paint.setColor(strokeColor);
            float nubH = h * 0.40f;
            RectF nub = new RectF(bodyW + gap * 0.4f, (h - nubH) / 2f,
                    bodyW + gap * 0.4f + nubW, (h + nubH) / 2f);
            canvas.drawRoundRect(nub, nubW * 0.35f, nubW * 0.35f, paint);

            // Fill (the charge).
            float inset = 5 * density;
            float availW = body.width() - 2 * inset;
            float fw = availW * level / 100f;
            if (fw > 1) {
                paint.setColor(fillColor);
                RectF fill = new RectF(body.left + inset, body.top + inset,
                        body.left + inset + fw, body.bottom - inset);
                float fr = Math.max(2 * density, r - 2 * density);
                canvas.drawRoundRect(fill, fr, fr, paint);
            }
        }
    }
}
