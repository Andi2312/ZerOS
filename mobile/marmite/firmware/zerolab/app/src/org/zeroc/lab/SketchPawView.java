package org.zeroc.lab;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.view.View;

/** Лапка-наклейка: белая с чёрным контуром. */
public class SketchPawView extends View {

    public SketchPawView(Context context) {
        super(context);
    }

    @Override
    protected void onDraw(Canvas canvas) {
        float size = Math.min(getWidth(), getHeight()) * 0.90f;
        float stroke = Math.max(2f, size * 0.065f);
        Paw.drawOutlined(canvas, getWidth() / 2f, getHeight() / 2f, size,
                Color.WHITE, Color.BLACK, stroke);
    }
}
