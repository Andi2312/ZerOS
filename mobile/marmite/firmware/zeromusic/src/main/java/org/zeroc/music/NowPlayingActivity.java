package org.zeroc.music;

import android.app.ActivityOptions;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.ServiceConnection;
import android.content.SharedPreferences;
import android.content.res.ColorStateList;
import android.graphics.Bitmap;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.view.Menu;
import android.view.MenuItem;
import android.view.View;
import android.view.animation.DecelerateInterpolator;
import android.widget.ImageButton;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatActivity;

import com.google.android.material.button.MaterialButton;
import com.google.android.material.imageview.ShapeableImageView;
import com.google.android.material.slider.Slider;

import org.zeroc.music.data.Now;
import org.zeroc.music.model.Song;
import org.zeroc.music.playback.PlayerService;
import org.zeroc.music.ui.QueueSheet;
import org.zeroc.music.util.Artwork;
import org.zeroc.music.util.TimeUtil;

import java.util.HashSet;
import java.util.Locale;
import java.util.Set;

public class NowPlayingActivity extends AppCompatActivity {

    private static final String PREFS = "music";
    private static final String FAVORITES = "favorites";

    private final Handler handler = new Handler(Looper.getMainLooper());

    private PlayerService service;
    private boolean bound;
    private boolean dragging;
    private boolean postponed = true;
    private long lastSongId = -1;
    private long lastAlbumId = -2;
    private boolean lastPlaying;

    private View root;
    private View content;
    private ShapeableImageView art;
    private TextView title;
    private TextView artist;
    private TextView timeCurrent;
    private TextView timeTotal;
    private Slider slider;
    private ImageButton shuffle;
    private ImageButton repeat;
    private MenuItem favoriteItem;
    private MaterialButton play;

    private final Runnable ticker = new Runnable() {
        @Override
        public void run() {
            updateProgress();
            handler.postDelayed(this, 400);
        }
    };

    private final PlayerService.Listener listener = new PlayerService.Listener() {
        @Override
        public void onPlaybackChanged() {
            updateAll();
        }

        @Override
        public void onTrackChanged() {
            lastSongId = -1;
            lastAlbumId = -2;
            updateAll();
        }
    };

    private final ServiceConnection connection = new ServiceConnection() {
        @Override
        public void onServiceConnected(ComponentName name, IBinder binder) {
            service = ((PlayerService.LocalBinder) binder).service();
            service.addListener(listener);
            bound = true;
            updateAll();
        }

        @Override
        public void onServiceDisconnected(ComponentName name) {
            service = null;
            bound = false;
        }
    };

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        postponeEnterTransition();
        handler.postDelayed(this::startPostponed, 700);

        setContentView(R.layout.activity_now_playing);
        root = findViewById(R.id.player_root);
        content = findViewById(R.id.content);
        art = findViewById(R.id.art);
        title = findViewById(R.id.title);
        artist = findViewById(R.id.artist);
        timeCurrent = findViewById(R.id.time_current);
        timeTotal = findViewById(R.id.time_total);
        slider = findViewById(R.id.slider);
        shuffle = findViewById(R.id.shuffle);
        repeat = findViewById(R.id.repeat);
        play = findViewById(R.id.play);

        com.google.android.material.appbar.MaterialToolbar toolbar =
                findViewById(R.id.toolbar);
        toolbar.setNavigationOnClickListener(v -> finishAfterTransition());
        Menu menu = toolbar.getMenu();
        favoriteItem = menu.findItem(R.id.action_favorite);
        if (favoriteItem != null) {
            favoriteItem.setOnMenuItemClickListener(item -> {
                toggleFavorite();
                return true;
            });
        }
        MenuItem queueItem = menu.findItem(R.id.action_queue);
        if (queueItem != null) {
            queueItem.setOnMenuItemClickListener(item -> {
                showQueue();
                return true;
            });
        }
        play.setOnClickListener(v -> {
            v.animate().scaleX(0.9f).scaleY(0.9f).setDuration(80)
                    .withEndAction(() -> v.animate().scaleX(1f).scaleY(1f)
                            .setDuration(140).start())
                    .start();
            if (service != null) service.toggle();
        });
        findViewById(R.id.prev).setOnClickListener(v -> {
            if (service != null) service.previous();
        });
        findViewById(R.id.next).setOnClickListener(v -> {
            if (service != null) service.next(false);
        });
        shuffle.setOnClickListener(v -> {
            if (service != null) service.setShuffle(!service.isShuffle());
        });
        repeat.setOnClickListener(v -> {
            if (service != null) service.cycleRepeat();
        });
        slider.addOnChangeListener((s, value, fromUser) -> {
            if (fromUser && service != null) {
                int duration = service.getDuration();
                timeCurrent.setText(TimeUtil.format((long) (value / 1000f * duration)));
            }
        });
        slider.addOnSliderTouchListener(new Slider.OnSliderTouchListener() {
            @Override
            public void onStartTrackingTouch(@NonNull Slider slider) {
                dragging = true;
            }

            @Override
            public void onStopTrackingTouch(@NonNull Slider slider) {
                dragging = false;
                if (service != null) {
                    int duration = service.getDuration();
                    service.seekTo((int) (slider.getValue() / 1000f * duration));
                }
            }
        });

        content.setAlpha(0f);
        content.setTranslationY(32f * getResources().getDisplayMetrics().density);
        content.animate().alpha(1f).translationY(0f)
                .setDuration(320).setInterpolator(new DecelerateInterpolator()).start();
    }

    @Override
    protected void onStart() {
        super.onStart();
        bindService(new Intent(this, PlayerService.class), connection, Context.BIND_AUTO_CREATE);
        handler.post(ticker);
    }

    @Override
    protected void onStop() {
        handler.removeCallbacks(ticker);
        if (bound) {
            if (service != null) service.removeListener(listener);
            unbindService(connection);
            bound = false;
        }
        super.onStop();
    }

    private void startPostponed() {
        if (!postponed) return;
        postponed = false;
        startPostponedEnterTransition();
    }

    private void updateAll() {
        if (service == null) return;
        Song song = service.currentSong();
        if (song == null) {
            finish();
            return;
        }
        if (song.id != lastSongId) {
            lastSongId = song.id;
            title.setText(song.title.isEmpty() ? getString(R.string.no_title) : song.title);
            artist.setText(song.artist.isEmpty()
                    ? getString(R.string.unknown_artist) : song.artist);
            updateFavoriteIcon();
            Now.songId = song.id;
        }
        if (song.albumId != lastAlbumId) {
            lastAlbumId = song.albumId;
            loadArtwork(song);
        }
        lastPlaying = service.isPlaying();
        play.setIconResource(lastPlaying ? R.drawable.ic_pause : R.drawable.ic_play);
        play.setContentDescription(getString(lastPlaying ? R.string.pause : R.string.play));
        Now.playing = lastPlaying;
        shuffle.setImageTintList(ColorStateList.valueOf(getColor(
                service.isShuffle() ? R.color.brand : R.color.muted)));
        repeat.setImageResource(service.getRepeat() == PlayerService.REPEAT_ONE
                ? R.drawable.ic_repeat_one : R.drawable.ic_repeat);
        repeat.setImageTintList(ColorStateList.valueOf(getColor(
                service.getRepeat() == PlayerService.REPEAT_OFF
                        ? R.color.muted : R.color.brand)));
        updateProgress();
    }

    private void loadArtwork(Song song) {
        Bitmap cached = Artwork.cached(song.albumId);
        if (cached != null) {
            applyArtwork(cached);
            return;
        }
        art.setImageResource(R.drawable.art_placeholder);
        root.setBackgroundColor(getColor(R.color.background));
        Artwork.load(this, song.albumId, 800, bitmap -> {
            Song current = service == null ? null : service.currentSong();
            if (current == null || current.albumId != song.albumId) return;
            applyArtwork(bitmap);
        });
    }

    private void applyArtwork(Bitmap bitmap) {
        if (bitmap != null) {
            art.setImageBitmap(bitmap);
            int base = Artwork.tint(bitmap, getColor(R.color.brand));
            int background = getColor(R.color.background);
            int top = Artwork.blend(background, base, 0.42f);
            GradientDrawable gradient = new GradientDrawable(
                    GradientDrawable.Orientation.TOP_BOTTOM,
                    new int[]{top, background});
            root.setBackground(gradient);
        } else {
            art.setImageResource(R.drawable.art_placeholder);
            root.setBackgroundColor(getColor(R.color.background));
        }
        startPostponed();
    }

    private void updateProgress() {
        if (service == null) return;
        int duration = service.getDuration();
        int position = service.getPosition();
        if (duration <= 0) {
            timeTotal.setText("0:00");
            return;
        }
        timeTotal.setText(TimeUtil.format(duration));
        if (!dragging) {
            int value = (int) (position * 1000L / duration);
            value = Math.max(0, Math.min(1000, value));
            float currentValue = slider.getValue();
            if (Math.abs(currentValue - value) > 2) {
                slider.setValue(value);
            }
            timeCurrent.setText(TimeUtil.format(position));
        }
        boolean playing = service.isPlaying();
        if (playing != lastPlaying) {
            lastPlaying = playing;
            play.setIconResource(playing ? R.drawable.ic_pause : R.drawable.ic_play);
            play.setContentDescription(getString(playing ? R.string.pause : R.string.play));
            refreshLists();
        }
        if (playing != Now.playing) {
            Now.playing = playing;
            refreshLists();
        }
    }

    private void refreshLists() {
        // The library behind the player reads the static Now holder on bind.
    }

    private Set<String> favorites() {
        SharedPreferences prefs = getSharedPreferences(PREFS, MODE_PRIVATE);
        return new HashSet<>(prefs.getStringSet(FAVORITES, new HashSet<>()));
    }

    private void updateFavoriteIcon() {
        if (favoriteItem == null || service == null || service.currentSong() == null) return;
        boolean in = favorites().contains(String.valueOf(service.currentSong().id));
        favoriteItem.setIcon(in ? R.drawable.ic_favorite : R.drawable.ic_favorite_border);
        favoriteItem.setIconTintList(ColorStateList.valueOf(getColor(
                in ? R.color.brand : R.color.on_surface)));
    }

    private void toggleFavorite() {
        if (service == null || service.currentSong() == null) return;
        String key = String.valueOf(service.currentSong().id);
        SharedPreferences prefs = getSharedPreferences(PREFS, MODE_PRIVATE);
        Set<String> set = favorites();
        if (!set.remove(key)) {
            set.add(key);
        }
        prefs.edit().putStringSet(FAVORITES, set).apply();
        updateFavoriteIcon();
    }

    private void showQueue() {
        if (service == null) return;
        QueueSheet sheet = QueueSheet.create(service.getQueue(), service.getIndex(),
                service.isPlaying());
        sheet.setCallback(position -> {
            if (service != null) service.playAt(position, true);
        });
        sheet.show(getSupportFragmentManager(), "queue");
    }
}
