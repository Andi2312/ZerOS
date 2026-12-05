package org.zeroc.music.widget;

import android.animation.ValueAnimator;
import android.content.Context;
import android.content.res.TypedArray;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.util.AttributeSet;
import android.view.View;
import android.view.animation.LinearInterpolator;

import androidx.annotation.Nullable;

import org.zeroc.music.R;

/** Three equaliser bars: animated while the track is playing, still when paused. */
public class PlayingBarsView extends View {

    private static final int BARS = 3;

    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final float[] phases = new float[]{0f, 0.34f, 0.67f};
    private final float density;

    private boolean playing;
    private float phase;
    private ValueAnimator animator;

    public PlayingBarsView(Context context) {
        this(context, null);
    }

    public PlayingBarsView(Context context, @Nullable AttributeSet attrs) {
        super(context, attrs);
        density = getResources().getDisplayMetrics().density;
        int color = 0xFFE6125E;
        if (attrs != null) {
            TypedArray a = context.obtainStyledAttributes(attrs, R.styleable.PlayingBarsView);
            color = a.getColor(R.styleable.PlayingBarsView_barColor, color);
            a.recycle();
        }
        paint.setColor(color);
        paint.setStyle(Paint.Style.FILL);
        paint.setStrokeCap(Paint.Cap.ROUND);
    }

    public void setPlaying(boolean playing) {
        if (this.playing == playing) return;
        this.playing = playing;
        if (playing) {
            start();
        } else {
            stop();
        }
        invalidate();
    }

    public void setBarColor(int color) {
        paint.setColor(color);
        invalidate();
    }

    private void start() {
        if (animator != null) return;
        animator = ValueAnimator.ofFloat(0f, 1f);
        animator.setDuration(900);
        animator.setRepeatCount(ValueAnimator.INFINITE);
        animator.setInterpolator(new LinearInterpolator());
        animator.addUpdateListener(a -> {
            phase = (float) a.getAnimatedValue();
            invalidate();
        });
        animator.start();
    }

    private void stop() {
        if (animator != null) {
            animator.cancel();
            animator = null;
        }
    }

    @Override
    protected void onAttachedToWindow() {
        super.onAttachedToWindow();
        if (playing) start();
    }

    @Override
    protected void onDetachedFromWindow() {
        stop();
        super.onDetachedFromWindow();
    }

    @Override
    protected void onDraw(Canvas canvas) {
        int width = getWidth();
        int height = getHeight();
        if (width == 0 || height == 0) return;
        float barWidth = Math.max(2f, 3f * density);
        float total = BARS * barWidth;
        float gap = (width - total) / (BARS - 1);
        float usable = height - barWidth;

        for (int i = 0; i < BARS; i++) {
            float level;
            if (playing) {
                double wave = Math.sin((phase + phases[i]) * Math.PI * 2.0);
                level = 0.25f + 0.75f * (float) Math.abs(wave);
            } else {
                level = 0.32f + 0.18f * i;
            }
            float barHeight = Math.max(barWidth, usable * level);
            float left = i * (barWidth + gap);
            float top = (height - barHeight) / 2f;
            float radius = barWidth / 2f;
            canvas.drawRoundRect(left, top, left + barWidth, top + barHeight,
                    radius, radius, paint);
        }
    }
}
