package org.zeroc.lab;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.view.View;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

/** Фон: редкие полупрозрачные лапки, разбросанные по экрану. */
public class PawPatternView extends View {

    private static final class Spot {
        float x, y, size, rot;
        int alpha;
    }

    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final List<Spot> spots = new ArrayList<>();
    private boolean built;

    public PawPatternView(Context context) {
        super(context);
        setClickable(false);
        setFocusable(false);
        paint.setColor(0xFFB388FF);
    }

    private void build() {
        int w = getWidth(), h = getHeight();
        if (w <= 0 || h <= 0) { return; }
        spots.clear();
        Random rnd = new Random(93767L);
        float step = Math.max(w, h) / 3.4f;
        for (float y = -step / 2; y < h + step; y += step) {
            for (float x = -step / 2; x < w + step; x += step) {
                Spot s = new Spot();
                s.x = x + (rnd.nextFloat() - 0.5f) * step * 0.6f;
                s.y = y + (rnd.nextFloat() - 0.5f) * step * 0.6f;
                s.size = step * (0.34f + rnd.nextFloat() * 0.16f);
                s.rot = (rnd.nextFloat() - 0.5f) * 70f;
                s.alpha = 10 + rnd.nextInt(10);
                spots.add(s);
            }
        }
        built = true;
    }

    @Override
    protected void onSizeChanged(int w, int h, int oldw, int oldh) {
        super.onSizeChanged(w, h, oldw, oldh);
        built = false;
    }

    @Override
    protected void onDraw(Canvas canvas) {
        if (!built) { build(); }
        for (Spot s : spots) {
            paint.setAlpha(s.alpha);
            canvas.save();
            canvas.rotate(s.rot, s.x, s.y);
            Paw.draw(canvas, s.x, s.y, s.size, paint);
            canvas.restore();
        }
    }
}
