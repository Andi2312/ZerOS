package org.zeroc.lab;

import android.graphics.Canvas;
import android.graphics.Paint;

/** Рисует лапку: подушечка и четыре пальца в квадрате 100x100. */
final class Paw {

    private Paw() { }

    static void draw(Canvas c, float cx, float cy, float size, Paint p) {
        c.save();
        c.translate(cx - size / 2f, cy - size / 2f);
        float k = size / 100f;
        c.scale(k, k);
        c.drawOval(18f, 46f, 82f, 96f, p);
        c.drawCircle(17f, 35f, 12f, p);
        c.drawCircle(37f, 17f, 12.5f, p);
        c.drawCircle(63f, 17f, 12.5f, p);
        c.drawCircle(83f, 35f, 12f, p);
        c.restore();
    }

    /** Лапка-наклейка: снизу контур, сверху заливка. */
    static void drawOutlined(Canvas c, float cx, float cy, float size,
                             int fill, int stroke, float strokeW) {
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeJoin(Paint.Join.ROUND);
        p.setColor(stroke);
        p.setStrokeWidth(strokeW);
        draw(c, cx, cy, size, p);
        p.setStyle(Paint.Style.FILL);
        p.setColor(fill);
        draw(c, cx, cy, size, p);
    }
}
