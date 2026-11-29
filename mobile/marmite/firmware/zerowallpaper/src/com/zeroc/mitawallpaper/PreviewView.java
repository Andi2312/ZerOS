package com.zeroc.mitawallpaper;

import android.content.Context;
import android.graphics.Canvas;
import android.util.AttributeSet;
import android.view.Choreographer;
import android.view.MotionEvent;
import android.view.View;

/**
 * In-app live preview of the wallpaper. Runs the very same {@link MitaRenderer}
 * as the wallpaper service, so the setup screen shows the real thing.
 */
public class PreviewView extends View implements Choreographer.FrameCallback {

    private final MitaRenderer renderer;
    private boolean running;
    private long lastFrameNanos;

    public PreviewView(Context context) {
        this(context, null);
    }

    public PreviewView(Context context, AttributeSet attrs) {
        this(context, attrs, 0);
    }

    public PreviewView(Context context, AttributeSet attrs, int defStyleAttr) {
        super(context, attrs, defStyleAttr);
        renderer = new MitaRenderer(context);
        setWillNotDraw(false);
    }

    @Override
    protected void onSizeChanged(int w, int h, int oldw, int oldh) {
        super.onSizeChanged(w, h, oldw, oldh);
        renderer.setSize(w, h);
    }

    @Override
    protected void onAttachedToWindow() {
        super.onAttachedToWindow();
        renderer.setSize(getWidth(), getHeight());
        running = true;
        lastFrameNanos = 0L;
        Choreographer.getInstance().postFrameCallback(this);
    }

    @Override
    protected void onDetachedFromWindow() {
        running = false;
        Choreographer.getInstance().removeFrameCallback(this);
        renderer.release();
        super.onDetachedFromWindow();
    }

    @Override
    public void doFrame(long frameTimeNanos) {
        if (!running) {
            return;
        }
        long delta = lastFrameNanos == 0L ? 16_000_000L : frameTimeNanos - lastFrameNanos;
        lastFrameNanos = frameTimeNanos;
        if (delta < 0L) {
            delta = 0L;
        } else if (delta > 60_000_000L) {
            delta = 60_000_000L;
        }
        renderer.update(delta / 1_000_000_000f);
        invalidate();
        if (!renderer.isIdle()) {
            Choreographer.getInstance().postFrameCallback(this);
        }
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        renderer.draw(canvas);
    }

    @Override
    public boolean onTouchEvent(MotionEvent event) {
        if (event.getActionMasked() == MotionEvent.ACTION_DOWN) {
            boolean restarted = renderer.tap(event.getX(), event.getY());
            if (restarted && running) {
                lastFrameNanos = 0L;
                Choreographer choreographer = Choreographer.getInstance();
                choreographer.removeFrameCallback(this);
                choreographer.postFrameCallback(this);
            }
        }
        return true;
    }
}
