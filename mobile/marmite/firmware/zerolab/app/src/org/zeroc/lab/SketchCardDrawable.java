package org.zeroc.lab;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.drawable.Drawable;

import java.util.Random;

/** Персиковая карточка с «пушистым» краем. */
public class SketchCardDrawable extends Drawable {

    private final Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint fuzz = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final float density;
    private final float radius;
    private final float step;
    private final Random rnd = new Random(93767L);

    public SketchCardDrawable(Context context, int color) {
        density = context.getResources().getDisplayMetrics().density;
        radius = 10 * density;
        step = 3.5f * density;

        fill.setColor(color);
        fill.setStyle(Paint.Style.FILL);

        fuzz.setColor(color);
        fuzz.setStyle(Paint.Style.STROKE);
        fuzz.setStrokeWidth(Math.max(1.2f, 1.4f * density));
        fuzz.setStrokeCap(Paint.Cap.ROUND);
    }

    @Override
    public void draw(Canvas c) {
        Rect b = getBounds();
        RectF r = new RectF(b.left, b.top, b.right, b.bottom);
        c.drawRoundRect(r, radius, radius, fill);

        for (float x = r.left + radius; x <= r.right - radius; x += step) {
            tuft(c, x, r.top, 0, -1);
            tuft(c, x, r.bottom, 0, 1);
        }
        for (float y = r.top + radius; y <= r.bottom - radius; y += step) {
            tuft(c, r.left, y, -1, 0);
            tuft(c, r.right, y, 1, 0);
        }
        corner(c, r.left + radius, r.top + radius, Math.PI, 1.5 * Math.PI);
        corner(c, r.right - radius, r.top + radius, 1.5 * Math.PI, 2 * Math.PI);
        corner(c, r.right - radius, r.bottom - radius, 0, 0.5 * Math.PI);
        corner(c, r.left + radius, r.bottom - radius, 0.5 * Math.PI, Math.PI);
    }

    private void corner(Canvas c, float cx, float cy, double a0, double a1) {
        double da = step / Math.max(radius, 1f);
        for (double a = a0; a <= a1; a += da) {
            float x = cx + (float) (Math.cos(a) * radius);
            float y = cy + (float) (Math.sin(a) * radius);
            tuft(c, x, y, (float) Math.cos(a), (float) Math.sin(a));
        }
    }

    private void tuft(Canvas c, float x, float y, float nx, float ny) {
        float len = (1.2f + rnd.nextFloat() * 3.2f) * density;
        float tx = x + nx * len + (rnd.nextFloat() - 0.5f) * step * 0.7f;
        float ty = y + ny * len + (rnd.nextFloat() - 0.5f) * step * 0.7f;
        c.drawLine(x, y, tx, ty, fuzz);
    }

    @Override
    public void setAlpha(int alpha) { }

    @Override
    public void setColorFilter(android.graphics.ColorFilter colorFilter) { }

    @Override
    public int getOpacity() { return android.graphics.PixelFormat.OPAQUE; }
}
