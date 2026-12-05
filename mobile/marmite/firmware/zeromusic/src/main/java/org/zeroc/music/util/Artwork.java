package org.zeroc.music.util;

import android.content.ContentUris;
import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Color;
import android.net.Uri;
import android.os.Handler;
import android.os.Looper;
import android.util.LruCache;

import androidx.palette.graphics.Palette;

import java.io.InputStream;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** Album art loader with a memory cache and a small background pool. */
public final class Artwork {

    public interface Callback {
        void onArtwork(Bitmap bitmap);
    }

    private static final ExecutorService POOL = Executors.newFixedThreadPool(2);
    private static final Handler MAIN = new Handler(Looper.getMainLooper());
    private static final LruCache<Long, Bitmap> CACHE;

    static {
        int maxKb = (int) (Runtime.getRuntime().maxMemory() / 1024 / 8);
        CACHE = new LruCache<Long, Bitmap>(maxKb) {
            @Override
            protected int sizeOf(Long key, Bitmap value) {
                return value.getByteCount() / 1024;
            }
        };
    }

    private Artwork() {
    }

    public static Uri uriFor(long albumId) {
        return ContentUris.withAppendedId(
                Uri.parse("content://media/external/audio/albumart"), albumId);
    }

    public static Bitmap cached(long albumId) {
        return CACHE.get(albumId);
    }

    public static void load(Context context, long albumId, int size, Callback callback) {
        if (albumId <= 0) {
            callback.onArtwork(null);
            return;
        }
        Bitmap hit = CACHE.get(albumId);
        if (hit != null) {
            callback.onArtwork(hit);
            return;
        }
        Context app = context.getApplicationContext();
        POOL.execute(() -> {
            Bitmap bitmap = loadSync(app, albumId, size);
            MAIN.post(() -> callback.onArtwork(bitmap));
        });
    }

    public static Bitmap loadSync(Context context, long albumId, int size) {
        if (albumId <= 0) return null;
        Bitmap cached = CACHE.get(albumId);
        if (cached != null) return cached;
        try {
            BitmapFactory.Options bounds = new BitmapFactory.Options();
            bounds.inJustDecodeBounds = true;
            try (InputStream in = context.getContentResolver()
                    .openInputStream(uriFor(albumId))) {
                BitmapFactory.decodeStream(in, null, bounds);
            }
            int sample = 1;
            int longest = Math.max(bounds.outWidth, bounds.outHeight);
            while (longest / sample > size * 2) {
                sample *= 2;
            }
            BitmapFactory.Options opts = new BitmapFactory.Options();
            opts.inSampleSize = sample;
            Bitmap bitmap;
            try (InputStream in = context.getContentResolver()
                    .openInputStream(uriFor(albumId))) {
                bitmap = BitmapFactory.decodeStream(in, null, opts);
            }
            if (bitmap != null) {
                CACHE.put(albumId, bitmap);
            }
            return bitmap;
        } catch (Exception ignored) {
            return null;
        }
    }

    /** A muted colour from the artwork, blended with fallback if the palette fails. */
    public static int tint(Bitmap bitmap, int fallback) {
        if (bitmap == null) return fallback;
        Palette palette = Palette.from(bitmap).clearFilters().generate();
        int color = palette.getMutedColor(palette.getDarkMutedColor(fallback));
        if (Color.alpha(color) == 0) return fallback;
        return color;
    }

    public static int blend(int from, int to, float amount) {
        float a = Math.max(0f, Math.min(1f, amount));
        int r = (int) (Color.red(from) * (1f - a) + Color.red(to) * a);
        int g = (int) (Color.green(from) * (1f - a) + Color.green(to) * a);
        int b = (int) (Color.blue(from) * (1f - a) + Color.blue(to) * a);
        return Color.rgb(r, g, b);
    }
}
