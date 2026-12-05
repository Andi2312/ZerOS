package org.zeroc.lab;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.util.AttributeSet;
import android.view.View;

/** Одна лапка, вписанная в квадрат. Используется в диалоге и на экране прогресса. */
public class PawView extends View {

    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private float scale = 1f;

    public PawView(Context context) {
        super(context);
        paint.setColor(0xFFB388FF);
    }

    public PawView(Context context, AttributeSet attrs) {
        super(context, attrs);
        paint.setColor(0xFFB388FF);
    }

    public void setColor(int color) {
        paint.setColor(color);
        invalidate();
    }

    public void setPawScale(float s) {
        scale = s;
        invalidate();
    }

    @Override
    protected void onDraw(Canvas canvas) {
        float size = Math.min(getWidth(), getHeight()) * 0.86f * scale;
        Paw.draw(canvas, getWidth() / 2f, getHeight() / 2f, size, paint);
    }
}
