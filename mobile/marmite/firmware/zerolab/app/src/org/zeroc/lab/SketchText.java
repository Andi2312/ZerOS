package org.zeroc.lab;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Typeface;
import android.text.Layout;
import android.text.StaticLayout;
import android.text.TextPaint;
import android.view.View;

/** Текст «наклейкой»: сначала контур, потом заливка. Поддерживает переносы \n. */
public class SketchText extends View {

    private final TextPaint tp = new TextPaint(Paint.ANTI_ALIAS_FLAG);
    private final float strokeW;
    private StaticLayout layout;
    private String text = "";
    private int fill = Color.WHITE;
    private int stroke = Color.BLACK;

    public SketchText(Context context, float sizePx, Typeface typeface, float strokePx) {
        super(context);
        tp.setTypeface(typeface);
        tp.setTextSize(sizePx);
        tp.setAntiAlias(true);
        tp.setSubpixelText(true);
        strokeW = strokePx;
    }

    public void setText(String value) {
        text = value == null ? "" : value;
        layout = null;
        requestLayout();
        invalidate();
    }

    public void setColors(int fillColor, int strokeColor) {
        fill = fillColor;
        stroke = strokeColor;
        invalidate();
    }

    private float maxLineWidth() {
        float max = 0;
        for (String line : text.split("\n", -1)) {
            max = Math.max(max, tp.measureText(line));
        }
        return max;
    }

    private void ensureLayout() {
        if (layout != null) { return; }
        int width = (int) Math.ceil(maxLineWidth()) + 8;
        if (width < 1) { width = 1; }
        layout = StaticLayout.Builder.obtain(text, 0, text.length(), tp, width)
                .setAlignment(Layout.Alignment.ALIGN_NORMAL)
                .setIncludePad(false)
                .build();
    }

    @Override
    protected void onMeasure(int widthSpec, int heightSpec) {
        ensureLayout();
        int w = (int) Math.ceil(maxLineWidth()) + (int) Math.ceil(strokeW * 2f) + 2;
        int h = layout.getHeight() + (int) Math.ceil(strokeW * 2f) + 2;
        setMeasuredDimension(resolveSize(w, widthSpec), resolveSize(h, heightSpec));
    }

    @Override
    protected void onDraw(Canvas canvas) {
        ensureLayout();
        canvas.save();
        canvas.translate(strokeW + 1, strokeW + 1);

        if (strokeW > 0) {
            tp.setStyle(Paint.Style.STROKE);
            tp.setStrokeWidth(strokeW);
            tp.setStrokeJoin(Paint.Join.ROUND);
            tp.setColor(stroke);
            layout.draw(canvas);
        }
        tp.setStyle(Paint.Style.FILL);
        tp.setColor(fill);
        layout.draw(canvas);

        canvas.restore();
    }
}
