package com.zeroc.mitawallpaper;

import android.graphics.Canvas;
import android.os.Build;
import android.service.wallpaper.WallpaperService;
import android.view.Choreographer;
import android.view.MotionEvent;
import android.view.SurfaceHolder;

/**
 * Live wallpaper: blurred background with Mitas falling from the top every two seconds.
 * Frames are driven by Choreographer, which stops as soon as the wallpaper is hidden.
 */
public class MitaWallpaperService extends WallpaperService {

    @Override
    public Engine onCreateEngine() {
        return new MitaEngine();
    }

    private final class MitaEngine extends Engine implements Choreographer.FrameCallback {

        private final MitaRenderer renderer = new MitaRenderer(MitaWallpaperService.this);
        private boolean visible;
        private long lastFrameNanos;

        @Override
        public void onCreate(SurfaceHolder surfaceHolder) {
            super.onCreate(surfaceHolder);
            setOffsetNotificationsEnabled(true);
            setTouchEventsEnabled(true);
        }

        @Override
        public void onVisibilityChanged(boolean visible) {
            this.visible = visible;
            Choreographer choreographer = Choreographer.getInstance();
            choreographer.removeFrameCallback(this);
            if (visible) {
                lastFrameNanos = 0L;
                choreographer.postFrameCallback(this);
            }
        }

        @Override
        public void onSurfaceChanged(SurfaceHolder holder, int format, int width, int height) {
            super.onSurfaceChanged(holder, format, width, height);
            renderer.setSize(width, height);
            drawFrame();
        }

        @Override
        public void onSurfaceDestroyed(SurfaceHolder holder) {
            visible = false;
            Choreographer.getInstance().removeFrameCallback(this);
            renderer.release();
            super.onSurfaceDestroyed(holder);
        }

        @Override
        public void onOffsetsChanged(float xOffset, float yOffset, float xOffsetStep,
                                     float yOffsetStep, int xPixelOffset, int yPixelOffset) {
            renderer.setOffset(xOffset);
            if (renderer.isIdle()) {
                drawFrame(); // parallax still has to follow the launcher
            }
        }

        @Override
        public void onTouchEvent(MotionEvent event) {
            if (event.getActionMasked() == MotionEvent.ACTION_DOWN) {
                boolean restarted = renderer.tap(event.getX(), event.getY());
                if (restarted && visible) {
                    lastFrameNanos = 0L;
                    Choreographer choreographer = Choreographer.getInstance();
                    choreographer.removeFrameCallback(this);
                    choreographer.postFrameCallback(this);
                }
            }
            super.onTouchEvent(event);
        }

        @Override
        public void doFrame(long frameTimeNanos) {
            if (!visible) {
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
            drawFrame();
            if (!renderer.isIdle()) {
                Choreographer.getInstance().postFrameCallback(this);
            }
        }

        private void drawFrame() {
            SurfaceHolder holder = getSurfaceHolder();
            Canvas canvas = null;
            try {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                    try {
                        canvas = holder.lockHardwareCanvas();
                    } catch (Throwable hardwareNotAvailable) {
                        canvas = null;
                    }
                }
                if (canvas == null) {
                    canvas = holder.lockCanvas();
                }
                if (canvas != null) {
                    renderer.draw(canvas);
                }
            } catch (Throwable ignored) {
                // the surface can disappear at any moment; just skip this frame
            } finally {
                if (canvas != null) {
                    try {
                        holder.unlockCanvasAndPost(canvas);
                    } catch (Throwable ignored) {
                    }
                }
            }
        }
    }
}
