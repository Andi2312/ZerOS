package org.zeroc.music;

import android.Manifest;
import android.app.ActivityOptions;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.ServiceConnection;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.view.Menu;
import android.view.MenuItem;
import android.view.View;
import android.view.animation.DecelerateInterpolator;
import android.widget.ImageButton;
import android.widget.ImageView;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatActivity;
import androidx.appcompat.widget.SearchView;
import androidx.core.content.ContextCompat;
import androidx.viewpager2.widget.ViewPager2;

import com.google.android.material.button.MaterialButton;
import com.google.android.material.imageview.ShapeableImageView;
import com.google.android.material.progressindicator.LinearProgressIndicator;
import com.google.android.material.tabs.TabLayout;
import com.google.android.material.tabs.TabLayoutMediator;

import org.zeroc.music.data.Library;
import org.zeroc.music.data.Now;
import org.zeroc.music.model.Song;
import org.zeroc.music.playback.PlayerService;
import org.zeroc.music.ui.LibraryPagerAdapter;
import org.zeroc.music.ui.Queryable;
import org.zeroc.music.util.Artwork;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public class MainActivity extends AppCompatActivity {

    private static final int REQUEST_AUDIO = 10;

    private final ExecutorService executor = Executors.newSingleThreadExecutor();
    private final Handler handler = new Handler(Looper.getMainLooper());

    private PlayerService service;
    private boolean bound;
    private LibraryPagerAdapter pagerAdapter;
    private SearchView searchView;
    private boolean miniShown;

    private ViewPager2 pager;
    private TabLayout tabs;
    private View loading;
    private View empty;
    private ImageView emptyIcon;
    private TextView emptyTitle;
    private TextView emptyText;
    private MaterialButton emptyAction;
    private View fab;
    private View mini;
    private ShapeableImageView miniArt;
    private TextView miniTitle;
    private TextView miniArtist;
    private ImageButton miniToggle;
    private LinearProgressIndicator miniProgress;

    private final Runnable progressTick = new Runnable() {
        @Override
        public void run() {
            updateProgress();
            handler.postDelayed(this, 400);
        }
    };

    private final PlayerService.Listener playerListener = new PlayerService.Listener() {
        @Override
        public void onPlaybackChanged() {
            syncNowState();
            refreshMini();
            refreshLists();
        }

        @Override
        public void onTrackChanged() {
            syncNowState();
            refreshMini();
            refreshLists();
        }
    };

    private final ServiceConnection connection = new ServiceConnection() {
        @Override
        public void onServiceConnected(ComponentName name, IBinder binder) {
            service = ((PlayerService.LocalBinder) binder).service();
            service.addListener(playerListener);
            bound = true;
            syncNowState();
            refreshMini();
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
        setContentView(R.layout.activity_main);

        pager = findViewById(R.id.pager);
        tabs = findViewById(R.id.tabs);
        loading = findViewById(R.id.loading);
        empty = findViewById(R.id.empty);
        emptyIcon = empty.findViewById(R.id.icon);
        emptyTitle = empty.findViewById(R.id.title);
        emptyText = empty.findViewById(R.id.text);
        emptyAction = empty.findViewById(R.id.action);
        fab = findViewById(R.id.fab_shuffle);
        mini = findViewById(R.id.mini_player);
        miniArt = mini.findViewById(R.id.mini_art);
        miniTitle = mini.findViewById(R.id.mini_title);
        miniArtist = mini.findViewById(R.id.mini_artist);
        miniToggle = mini.findViewById(R.id.mini_toggle);
        miniProgress = mini.findViewById(R.id.mini_progress);

        setSupportActionBar(findViewById(R.id.toolbar));
        if (getSupportActionBar() != null) {
            getSupportActionBar().setTitle(R.string.app_name);
        }

        mini.setVisibility(View.GONE);
        fab.setVisibility(View.GONE);
        empty.setVisibility(View.GONE);

        fab.setOnClickListener(v -> shuffleAll());
        mini.setOnClickListener(v -> openPlayer());
        miniToggle.setOnClickListener(v -> {
            v.animate().scaleX(0.85f).scaleY(0.85f).setDuration(90)
                    .withEndAction(() -> v.animate().scaleX(1f).scaleY(1f)
                            .setDuration(120).start())
                    .start();
            if (service != null) service.toggle();
        });
        emptyAction.setOnClickListener(v -> {
            if (hasPermission()) {
                loadLibrary();
            } else {
                requestPermission();
            }
        });

        if (hasPermission()) {
            loadLibrary();
        } else {
            showEmpty(R.string.no_permission_title, R.string.no_permission_text,
                    R.string.grant);
            requestPermission();
        }
    }

    @Override
    protected void onStart() {
        super.onStart();
        bindService(new Intent(this, PlayerService.class), connection, Context.BIND_AUTO_CREATE);
        handler.post(progressTick);
    }

    @Override
    protected void onStop() {
        handler.removeCallbacks(progressTick);
        if (bound) {
            if (service != null) service.removeListener(playerListener);
            unbindService(connection);
            bound = false;
        }
        super.onStop();
    }

    @Override
    protected void onDestroy() {
        executor.shutdownNow();
        super.onDestroy();
    }

    @Override
    public boolean onCreateOptionsMenu(Menu menu) {
        getMenuInflater().inflate(R.menu.main, menu);
        MenuItem favorites = menu.findItem(R.id.action_favorites);
        if (favorites != null) {
            favorites.setOnMenuItemClickListener(item -> {
                openFavorites();
                return true;
            });
        }
        MenuItem item = menu.findItem(R.id.action_search);
        searchView = (SearchView) item.getActionView();
        if (searchView != null) {
            searchView.setQueryHint(getString(R.string.search_hint));
            searchView.setMaxWidth(Integer.MAX_VALUE);
            searchView.setOnQueryTextListener(new SearchView.OnQueryTextListener() {
                @Override
                public boolean onQueryTextSubmit(String query) {
                    applyQuery(query);
                    searchView.clearFocus();
                    return true;
                }

                @Override
                public boolean onQueryTextChange(String newText) {
                    applyQuery(newText);
                    return true;
                }
            });
        }
        return true;
    }

    // Library ---------------------------------------------------------------

    private String audioPermission() {
        return Build.VERSION.SDK_INT >= 33
                ? Manifest.permission.READ_MEDIA_AUDIO
                : Manifest.permission.READ_EXTERNAL_STORAGE;
    }

    private boolean hasPermission() {
        return ContextCompat.checkSelfPermission(this, audioPermission())
                == PackageManager.PERMISSION_GRANTED;
    }

    private void requestPermission() {
        requestPermissions(new String[]{audioPermission()}, REQUEST_AUDIO);
    }

    @Override
    public void onRequestPermissionsResult(int requestCode, @NonNull String[] permissions,
                                           @NonNull int[] grantResults) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);
        if (requestCode != REQUEST_AUDIO) return;
        if (grantResults.length > 0 && grantResults[0] == PackageManager.PERMISSION_GRANTED) {
            loadLibrary();
        } else {
            showEmpty(R.string.no_permission_title, R.string.no_permission_text,
                    R.string.grant);
        }
    }

    private void loadLibrary() {
        loading.setVisibility(View.VISIBLE);
        empty.setVisibility(View.GONE);
        executor.execute(() -> {
            Library.load(this);
            runOnUiThread(() -> {
                loading.setVisibility(View.GONE);
                if (Library.songs().isEmpty()) {
                    showEmpty(R.string.no_music_title, R.string.no_music_text,
                            R.string.refresh);
                } else {
                    setupPager();
                }
            });
        });
    }

    private void setupPager() {
        empty.setVisibility(View.GONE);
        fab.setVisibility(View.VISIBLE);
        pagerAdapter = new LibraryPagerAdapter(this);
        pager.setAdapter(pagerAdapter);
        pager.setOffscreenPageLimit(2);
        new TabLayoutMediator(tabs, pager, (tab, position) -> {
            switch (position) {
                case 1:
                    tab.setText(R.string.tab_albums);
                    break;
                case 2:
                    tab.setText(R.string.tab_artists);
                    break;
                default:
                    tab.setText(R.string.tab_songs);
            }
        }).attach();
        pager.registerOnPageChangeCallback(new ViewPager2.OnPageChangeCallback() {
            @Override
            public void onPageSelected(int position) {
                if (searchView != null && !searchView.getQuery().toString().isEmpty()) {
                    applyQuery(searchView.getQuery().toString());
                }
            }
        });
        if (searchView != null && !searchView.getQuery().toString().isEmpty()) {
            applyQuery(searchView.getQuery().toString());
        }
    }

    private void applyQuery(String query) {
        if (pagerAdapter == null) return;
        Queryable current;
        switch (pager.getCurrentItem()) {
            case 1:
                current = pagerAdapter.albums();
                break;
            case 2:
                current = pagerAdapter.artists();
                break;
            default:
                current = pagerAdapter.songs();
        }
        current.setQuery(query);
    }

    private void showEmpty(int titleRes, int textRes, int actionRes) {
        empty.setVisibility(View.VISIBLE);
        fab.setVisibility(View.GONE);
        emptyIcon.setImageResource(R.drawable.ic_music_note);
        emptyTitle.setText(titleRes);
        emptyText.setText(textRes);
        emptyAction.setText(actionRes);
        emptyAction.setVisibility(View.VISIBLE);
        emptyAction.setOnClickListener(v -> {
            if (hasPermission()) {
                loadLibrary();
            } else {
                requestPermission();
            }
        });
    }

    // Playback --------------------------------------------------------------

    public void play(List<Song> songs, int index) {
        if (songs == null || songs.isEmpty()) return;
        PlayerService.start(this, songs, Math.max(0, index), false);
    }

    private void shuffleAll() {
        List<Song> songs = Library.songs();
        if (songs.isEmpty()) return;
        PlayerService.start(this, songs, 0, true);
    }

    private void openFavorites() {
        SharedPreferences prefs = getSharedPreferences("music", MODE_PRIVATE);
        Set<String> favorites = new HashSet<>(
                prefs.getStringSet("favorites", new HashSet<>()));
        ArrayList<Song> songs = new ArrayList<>();
        for (Song song : Library.songs()) {
            if (favorites.contains(String.valueOf(song.id))) {
                songs.add(song);
            }
        }
        if (songs.isEmpty()) {
            Toast.makeText(this, R.string.no_favorites, Toast.LENGTH_SHORT).show();
            return;
        }
        Intent intent = new Intent(this, SongListActivity.class);
        intent.putExtra(SongListActivity.EXTRA_TITLE, getString(R.string.favorites));
        intent.putExtra(SongListActivity.EXTRA_SUBTITLE,
                getResources().getQuantityString(R.plurals.tracks,
                        songs.size(), songs.size()));
        intent.putExtra(SongListActivity.EXTRA_ALBUM_ID, -1L);
        intent.putParcelableArrayListExtra(SongListActivity.EXTRA_SONGS, songs);
        startActivity(intent);
    }

    private void openPlayer() {
        if (service == null || service.currentSong() == null) return;
        Intent intent = new Intent(this, NowPlayingActivity.class);
        ActivityOptions options = ActivityOptions.makeSceneTransitionAnimation(
                this, miniArt, "player_art");
        startActivity(intent, options.toBundle());
    }

    private void syncNowState() {
        if (service == null) {
            Now.reset();
            return;
        }
        Song song = service.currentSong();
        Now.songId = song == null ? -1 : song.id;
        Now.playing = service.isPlaying();
    }

    private void refreshLists() {
        if (pagerAdapter != null) pagerAdapter.refreshNow();
    }

    private void refreshMini() {
        if (service == null || service.currentSong() == null) {
            if (miniShown) {
                miniShown = false;
                mini.setVisibility(View.GONE);
            }
            return;
        }
        Song song = service.currentSong();
        if (!miniShown) {
            miniShown = true;
            mini.setVisibility(View.VISIBLE);
            mini.setAlpha(0f);
            mini.setTranslationY(mini.getHeight() > 0 ? mini.getHeight() : 80);
            mini.animate().alpha(1f).translationY(0f)
                    .setDuration(220).setInterpolator(new DecelerateInterpolator()).start();
        }
        miniTitle.setText(song.title.isEmpty() ? getString(R.string.no_title) : song.title);
        miniArtist.setText(song.artist.isEmpty()
                ? getString(R.string.unknown_artist) : song.artist);
        miniToggle.setImageResource(service.isPlaying()
                ? R.drawable.ic_pause : R.drawable.ic_play);
        miniToggle.setContentDescription(getString(service.isPlaying()
                ? R.string.pause : R.string.play));

        miniArt.setTag(song.id);
        miniArt.setImageResource(R.drawable.art_placeholder);
        Artwork.load(this, song.albumId, 256, bitmap -> {
            Object tag = miniArt.getTag();
            if (tag == null || (Long) tag != song.id) return;
            if (bitmap != null) miniArt.setImageBitmap(bitmap);
        });
        updateProgress();
    }

    private void updateProgress() {
        if (service == null || service.currentSong() == null) return;
        int duration = service.getDuration();
        int position = service.getPosition();
        int value = duration <= 0 ? 0 : (int) (position * 1000L / duration);
        miniProgress.setProgressCompat(Math.max(0, Math.min(1000, value)), true);
        if (service.isPlaying() != Now.playing) {
            Now.playing = service.isPlaying();
            refreshMini();
            refreshLists();
        }
    }
}
