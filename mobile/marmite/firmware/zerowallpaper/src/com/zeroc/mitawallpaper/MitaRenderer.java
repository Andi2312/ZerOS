package com.zeroc.mitawallpaper;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Shader;

import java.util.ArrayList;
import java.util.Random;

/**
 * The whole scene: a blurred static background plus chibi Mitas that fall from the top
 * exactly once every {@link #SPAWN_INTERVAL} seconds and live under simple physics
 * (gravity, sway, spin, bounces off the side walls and the floor).
 *
 * <p>The renderer is shared by the live wallpaper engine and by the in-app preview,
 * so what you see in the setup screen is exactly what ends up on the home screen.</p>
 */
final class MitaRenderer {

    /** Seconds between two Mitas falling from the top. */
    static final float SPAWN_INTERVAL = 2.0f;

    /** How long the show lasts. Afterwards the wallpaper stays as a still background. */
    static final float ACTIVE_SECONDS = 120f;

    // Physics, all in density independent pixels.
    private static final float GRAVITY = 560f;
    private static final float SWAY_MIN = 20f;
    private static final float SWAY_MAX = 55f;
    private static final float SIDE_BOUNCE = 0.62f;
    private static final float FLOOR_BOUNCE = 0.45f;
    private static final float REST_SPEED = 55f;
    private static final float HIT_BOUNCE = 0.5f;

    // Look of the falling Mitas.
    private static final float MIN_WIDTH = 0.15f;   // fraction of the screen width
    private static final float MAX_WIDTH = 0.27f;
    private static final float SPIN_MAX = 85f;      // degrees per second
    private static final float LIFE_MIN = 18f;      // seconds: they stay long after landing
    private static final float LIFE_MAX = 30f;
    private static final float FADE_IN = 0.35f;
    private static final float FADE_OUT = 1.0f;
    private static final int MAX_MITAS = 32;

    // Background blur pipeline.
    private static final int BG_DOWNSCALE = 18;
    private static final int BG_BLUR_RADIUS = 3;
    private static final float BG_PAD_DP = 40f;

    private final Context context;
    private final Random random = new Random();
    private final ArrayList<Mita> mitas = new ArrayList<Mita>();
    private final Paint bitmapPaint = new Paint(Paint.FILTER_BITMAP_FLAG | Paint.DITHER_FLAG);
    private final Paint fillPaint = new Paint();

    private Bitmap mitaBitmap;
    private float mitaAspect = 4f / 3f;
    private Bitmap background;
    private int width;
    private int height;
    private int pad;
    private float floorOffset;
    private float density = 1f;
    private float spawnTimer;
    private float activeTime;
    private float offset = 0.5f;
    private boolean seeded;
    private boolean drained;

    MitaRenderer(Context context) {
        this.context = context.getApplicationContext();
        float d = context.getResources().getDisplayMetrics().density;
        if (d > 0f) {
            density = d;
        }
    }

    /** Rebuilds the background for the new surface size. */
    void setSize(int w, int h) {
        if (w <= 0 || h <= 0) {
            return;
        }
        if (w == width && h == height && background != null) {
            return;
        }
        releaseBackground();
        width = w;
        height = h;
        floorOffset = 0f;
        if (h > w) {
            // Keep the Mitas out of the navigation bar so they are not cut in half.
            int resId = context.getResources().getIdentifier("navigation_bar_height", "dimen", "android");
            if (resId > 0) {
                float nav = context.getResources().getDimensionPixelSize(resId);
                floorOffset = Math.min(nav, h * 0.12f);
            }
        }
        ensureMita();
        buildBackground();
        mitas.clear();
        spawnTimer = 0f;
        activeTime = 0f;
        seeded = false;
        drained = false;
    }

    /** Horizontal home screen scroll offset, 0..1. Used for a very light parallax. */
    void setOffset(float xOffset) {
        if (xOffset < 0f) {
            xOffset = 0f;
        } else if (xOffset > 1f) {
            xOffset = 1f;
        }
        offset = xOffset;
    }

    /**
     * Drops one more Mita right where the finger touched.
     *
     * @return true when the tap woke the wallpaper up after the {@link #ACTIVE_SECONDS} timeout,
     *         so the caller has to restart its frame loop.
     */
    boolean tap(float x, float y) {
        if (width <= 0) {
            return false;
        }
        boolean restarted = false;
        if (drained) {
            // Another two minute show, on the house.
            drained = false;
            activeTime = 0f;
            spawnTimer = 0f;
            restarted = true;
        }
        if (mitas.size() >= MAX_MITAS) {
            mitas.remove(0);
        }
        float size = width * (MIN_WIDTH + random.nextFloat() * (MAX_WIDTH - MIN_WIDTH));
        Mita m = new Mita();
        m.size = size;
        m.x = clamp(x, size * 0.5f, width - size * 0.5f);
        m.y = clamp(y, size * 0.5f, height - floorOffset - size * 0.5f);
        m.vx = (random.nextFloat() - 0.5f) * 140f * density;
        m.vy = -240f * density;
        m.spin = (random.nextFloat() - 0.5f) * SPIN_MAX * 2f;
        m.angle = (random.nextFloat() - 0.5f) * 24f;
        m.phase = random.nextFloat() * 6.283f;
        m.sway = (SWAY_MIN + random.nextFloat() * (SWAY_MAX - SWAY_MIN)) * density;
        m.maxLife = LIFE_MIN + random.nextFloat() * (LIFE_MAX - LIFE_MIN);
        mitas.add(m);
        return restarted;
    }

    /** True once the show is over and the last Mita has faded away. */
    boolean isIdle() {
        return drained && mitas.isEmpty();
    }

    /** Advances the scene. {@code dt} is in seconds. */
    void update(float dt) {
        if (width <= 0 || height <= 0 || dt <= 0f) {
            return;
        }
        if (dt > 0.05f) {
            dt = 0.05f; // after a hiccup do not teleport everything off screen
        }

        if (!seeded) {
            seeded = true;
            // Start with a couple already in the air, otherwise the first two seconds are empty.
            spawnTop();
            if (!mitas.isEmpty()) {
                mitas.get(0).y = height * 0.10f;
            }
            spawnTop();
            if (mitas.size() > 1) {
                Mita second = mitas.get(1);
                second.y = -height * 0.25f;
            }
        }

        activeTime += dt;
        if (activeTime < ACTIVE_SECONDS) {
            spawnTimer += dt;
            while (spawnTimer >= SPAWN_INTERVAL) {
                spawnTimer -= SPAWN_INTERVAL;
                if (mitas.size() >= MAX_MITAS) {
                    mitas.remove(0);
                }
                spawnTop();
            }
        } else if (!drained) {
            // Two minutes are up: everyone still on screen fades away and the wallpaper rests.
            drained = true;
            spawnTimer = 0f;
            for (int i = 0; i < mitas.size(); i++) {
                Mita m = mitas.get(i);
                m.maxLife = Math.min(m.maxLife, m.age + FADE_OUT);
            }
        }

        for (int i = mitas.size() - 1; i >= 0; i--) {
            Mita m = mitas.get(i);
            step(m, dt);
            if (m.age > m.maxLife || m.y - m.size * mitaAspect > height + m.size) {
                mitas.remove(i);
            }
        }
        resolveCollisions();
    }

    /** Draws the scene into the given full screen canvas. */
    void draw(Canvas canvas) {
        if (width <= 0 || height <= 0) {
            return;
        }
        if (background != null && !background.isRecycled()) {
            float shift = (offset - 0.5f) * pad * 0.9f;
            canvas.drawBitmap(background, -pad + shift, -pad, bitmapPaint);
        } else {
            canvas.drawColor(0xFF101018);
        }
        for (int i = 0; i < mitas.size(); i++) {
            drawMita(canvas, mitas.get(i));
        }
    }

    /** Frees every bitmap; the renderer can be used again through {@link #setSize}. */
    void release() {
        mitas.clear();
        releaseBackground();
        if (mitaBitmap != null) {
            mitaBitmap.recycle();
            mitaBitmap = null;
        }
        width = 0;
        height = 0;
        spawnTimer = 0f;
        activeTime = 0f;
        seeded = false;
        drained = false;
    }

    // ---------------------------------------------------------------- physics

    private void spawnTop() {
        float size = width * (MIN_WIDTH + random.nextFloat() * (MAX_WIDTH - MIN_WIDTH));
        Mita m = new Mita();
        m.size = size;
        m.x = size * 0.5f + random.nextFloat() * Math.max(1f, width - size);
        m.y = -size * mitaAspect - random.nextFloat() * size;
        m.vx = (random.nextFloat() - 0.5f) * 90f * density;
        m.vy = (60f + random.nextFloat() * 120f) * density;
        m.spin = (random.nextFloat() - 0.5f) * SPIN_MAX * 2f;
        m.angle = (random.nextFloat() - 0.5f) * 24f;
        m.phase = random.nextFloat() * 6.283f;
        m.sway = (SWAY_MIN + random.nextFloat() * (SWAY_MAX - SWAY_MIN)) * density;
        m.maxLife = LIFE_MIN + random.nextFloat() * (LIFE_MAX - LIFE_MIN);
        mitas.add(m);
    }

    private void step(Mita m, float dt) {
        m.age += dt;
        m.vy += GRAVITY * density * dt;
        m.vx += Math.sin(m.phase + m.age * 2.1f) * m.sway * dt;
        m.x += m.vx * dt;
        m.y += m.vy * dt;
        m.angle += m.spin * dt;

        float halfW = m.size * 0.5f;
        float halfH = halfW * mitaAspect;
        double rad = Math.toRadians(m.angle);
        float cos = (float) Math.abs(Math.cos(rad));
        float sin = (float) Math.abs(Math.sin(rad));
        float boundX = halfW * cos + halfH * sin;
        float boundY = halfW * sin + halfH * cos;

        if (m.x - boundX < 0f) {
            m.x = boundX;
            if (m.vx < 0f) {
                m.vx = -m.vx * SIDE_BOUNCE;
                m.spin = -m.spin * 0.9f;
            }
        } else if (m.x + boundX > width) {
            m.x = width - boundX;
            if (m.vx > 0f) {
                m.vx = -m.vx * SIDE_BOUNCE;
                m.spin = -m.spin * 0.9f;
            }
        }

        float floor = height - floorOffset;
        if (m.y + boundY > floor) {
            m.y = floor - boundY;
            if (m.vy > 0f) {
                m.vy = -m.vy * FLOOR_BOUNCE;
                m.vx *= 0.86f;
                m.spin *= 0.72f;
                if (Math.abs(m.vy) < REST_SPEED * density) {
                    m.vy = 0f;
                }
            }
            if (m.vy == 0f) {
                m.vx *= 0.93f;
                m.spin *= 0.9f;
                // Landed: get back on her feet while she fades out.
                float diff = m.angle % 360f;
                if (diff > 180f) {
                    diff -= 360f;
                } else if (diff < -180f) {
                    diff += 360f;
                }
                m.angle -= diff * Math.min(1f, dt * 5f);
                m.spin *= Math.max(0f, 1f - dt * 8f);
                double upright = Math.toRadians(m.angle);
                m.y = floor - (halfW * (float) Math.abs(Math.sin(upright))
                        + halfH * (float) Math.abs(Math.cos(upright)));
            }
        }
    }

    /**
     * Simple circle based collisions: Mitas bump into each other, push apart and
     * exchange part of their velocity, so they visibly bounce off one another.
     */
    private void resolveCollisions() {
        int count = mitas.size();
        if (count < 2) {
            return;
        }
        for (int pass = 0; pass < 2; pass++) {
            for (int i = 0; i < count; i++) {
                Mita a = mitas.get(i);
                float ra = a.size * (1f + mitaAspect) * 0.25f;
                for (int j = i + 1; j < count; j++) {
                    Mita b = mitas.get(j);
                    float rb = b.size * (1f + mitaAspect) * 0.25f;
                    float dx = b.x - a.x;
                    float dy = b.y - a.y;
                    float minDist = ra + rb;
                    float distSq = dx * dx + dy * dy;
                    if (distSq >= minDist * minDist) {
                        continue;
                    }
                    float dist = (float) Math.sqrt(distSq);
                    float nx;
                    float ny;
                    if (dist < 0.001f) {
                        nx = 0f;
                        ny = -1f;
                        dist = 0.001f;
                    } else {
                        nx = dx / dist;
                        ny = dy / dist;
                    }

                    // Push apart, the lighter Mita moves more.
                    float massA = a.size * a.size;
                    float massB = b.size * b.size;
                    float massSum = massA + massB;
                    float overlap = minDist - dist;
                    float shiftA = overlap * (massB / massSum);
                    float shiftB = overlap * (massA / massSum);
                    a.x -= nx * shiftA;
                    a.y -= ny * shiftA;
                    b.x += nx * shiftB;
                    b.y += ny * shiftB;

                    // Bounce: only when they are still flying into each other.
                    float vn = (b.vx - a.vx) * nx + (b.vy - a.vy) * ny;
                    if (vn < 0f) {
                        float impulse = -(1f + HIT_BOUNCE) * vn * 0.5f;
                        a.vx -= impulse * nx;
                        a.vy -= impulse * ny;
                        b.vx += impulse * nx;
                        b.vy += impulse * ny;
                    }
                }
            }
        }
    }

    // ---------------------------------------------------------------- drawing

    private void drawMita(Canvas canvas, Mita m) {
        if (mitaBitmap == null || mitaBitmap.isRecycled()) {
            return;
        }
        float alpha = 1f;
        if (m.age < FADE_IN) {
            alpha = m.age / FADE_IN;
        }
        float left = m.maxLife - m.age;
        if (left < FADE_OUT) {
            alpha = Math.min(alpha, left / FADE_OUT);
        }
        if (alpha <= 0f) {
            return;
        }
        int intAlpha = (int) (alpha * 255f);
        if (intAlpha > 255) {
            intAlpha = 255;
        }
        bitmapPaint.setAlpha(intAlpha);
        float scale = m.size / mitaBitmap.getWidth();
        canvas.save();
        canvas.translate(m.x, m.y);
        canvas.rotate(m.angle);
        canvas.scale(scale, scale);
        canvas.drawBitmap(mitaBitmap,
                -mitaBitmap.getWidth() * 0.5f,
                -mitaBitmap.getHeight() * 0.5f,
                bitmapPaint);
        canvas.restore();
        bitmapPaint.setAlpha(255);
    }

    // ------------------------------------------------------------- background

    private void ensureMita() {
        if (mitaBitmap != null && !mitaBitmap.isRecycled()) {
            return;
        }
        try {
            mitaBitmap = BitmapFactory.decodeStream(context.getResources().openRawResource(R.raw.mita));
        } catch (Exception ignored) {
            mitaBitmap = null;
        }
        if (mitaBitmap != null && mitaBitmap.getWidth() > 0) {
            mitaAspect = mitaBitmap.getHeight() / (float) mitaBitmap.getWidth();
        } else {
            mitaAspect = 4f / 3f;
        }
    }

    private void buildBackground() {
        pad = Math.round(BG_PAD_DP * density);
        int fullW = width + pad * 2;
        int fullH = height + pad * 2;
        int smallW = Math.max(8, fullW / BG_DOWNSCALE);
        int smallH = Math.max(8, Math.round(smallW * (float) fullH / fullW));

        Bitmap small = Bitmap.createBitmap(smallW, smallH, Bitmap.Config.ARGB_8888);
        Canvas canvas = new Canvas(small);
        canvas.drawColor(0xFF101018);

        Bitmap source = null;
        try {
            source = BitmapFactory.decodeStream(context.getResources().openRawResource(R.raw.bg));
        } catch (Exception ignored) {
            source = null;
        }
        if (source != null) {
            float scale = Math.max((float) smallW / source.getWidth(),
                    (float) smallH / source.getHeight());
            canvas.save();
            canvas.translate((smallW - source.getWidth() * scale) * 0.5f,
                    (smallH - source.getHeight() * scale) * 0.5f);
            canvas.scale(scale, scale);
            canvas.drawBitmap(source, 0f, 0f, bitmapPaint);
            canvas.restore();
            source.recycle();
        }
        boxBlur(small, BG_BLUR_RADIUS);

        Bitmap full = Bitmap.createScaledBitmap(small, fullW, fullH, true);
        small.recycle();

        // Pre-baked scrim: keeps the status bar and the icon labels readable.
        fillPaint.setShader(new LinearGradient(0f, 0f, 0f, fullH,
                new int[]{0x7A000000, 0x15000000, 0x20000000, 0x6E000000},
                new float[]{0f, 0.28f, 0.70f, 1f}, Shader.TileMode.CLAMP));
        new Canvas(full).drawRect(0f, 0f, fullW, fullH, fillPaint);
        fillPaint.setShader(null);

        background = full;
    }

    private void releaseBackground() {
        if (background != null) {
            background.recycle();
            background = null;
        }
    }

    /** Cheap two pass box blur, run on the small downscaled copy only. */
    private static void boxBlur(Bitmap bitmap, int radius) {
        int w = bitmap.getWidth();
        int h = bitmap.getHeight();
        int[] pixels = new int[w * h];
        int[] temp = new int[w * h];
        bitmap.getPixels(pixels, 0, w, 0, 0, w, h);
        blurPass(pixels, temp, w, h, radius, true);
        blurPass(temp, pixels, w, h, radius, false);
        bitmap.setPixels(pixels, 0, w, 0, 0, w, h);
    }

    private static void blurPass(int[] in, int[] out, int w, int h, int radius, boolean horizontal) {
        int div = radius * 2 + 1;
        for (int y = 0; y < h; y++) {
            for (int x = 0; x < w; x++) {
                int a = 0;
                int r = 0;
                int g = 0;
                int b = 0;
                for (int k = -radius; k <= radius; k++) {
                    int sx = horizontal ? clampInt(x + k, 0, w - 1) : x;
                    int sy = horizontal ? y : clampInt(y + k, 0, h - 1);
                    int color = in[sy * w + sx];
                    a += color >>> 24;
                    r += (color >> 16) & 0xFF;
                    g += (color >> 8) & 0xFF;
                    b += color & 0xFF;
                }
                out[y * w + x] = ((a / div) << 24) | ((r / div) << 16) | ((g / div) << 8) | (b / div);
            }
        }
    }

    // ---------------------------------------------------------------- helpers

    private static float clamp(float value, float min, float max) {
        if (value < min) {
            return min;
        }
        if (value > max) {
            return max;
        }
        return value;
    }

    private static int clampInt(int value, int min, int max) {
        if (value < min) {
            return min;
        }
        if (value > max) {
            return max;
        }
        return value;
    }

    private static final class Mita {
        float x;
        float y;
        float vx;
        float vy;
        float angle;
        float spin;
        float size;
        float sway;
        float phase;
        float age;
        float maxLife;
    }
}
