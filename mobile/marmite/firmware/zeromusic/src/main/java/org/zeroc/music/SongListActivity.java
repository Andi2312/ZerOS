package org.zeroc.music;

import android.content.Intent;
import android.graphics.Bitmap;
import android.os.Bundle;
import android.view.View;
import android.widget.TextView;

import androidx.appcompat.app.AppCompatActivity;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.google.android.material.appbar.MaterialToolbar;
import com.google.android.material.button.MaterialButton;
import com.google.android.material.imageview.ShapeableImageView;

import org.zeroc.music.model.Song;
import org.zeroc.music.playback.PlayerService;
import org.zeroc.music.ui.SongAdapter;
import org.zeroc.music.util.Artwork;

import java.util.ArrayList;

/** Album or artist screen: header plus the track list. */
public class SongListActivity extends AppCompatActivity {

    public static final String EXTRA_TITLE = "title";
    public static final String EXTRA_SUBTITLE = "subtitle";
    public static final String EXTRA_SONGS = "songs";
    public static final String EXTRA_ALBUM_ID = "album_id";

    private SongAdapter adapter;
    private ArrayList<Song> songs = new ArrayList<>();

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_song_list);

        Intent intent = getIntent();
        String title = intent.getStringExtra(EXTRA_TITLE);
        String subtitle = intent.getStringExtra(EXTRA_SUBTITLE);
        long albumId = intent.getLongExtra(EXTRA_ALBUM_ID, -1L);
        ArrayList<Song> extra = intent.getParcelableArrayListExtra(EXTRA_SONGS);
        if (extra != null) songs = extra;

        MaterialToolbar toolbar = findViewById(R.id.toolbar);
        toolbar.setNavigationOnClickListener(v -> finish());
        toolbar.setTitle(title == null || title.isEmpty()
                ? getString(R.string.app_name) : title);

        TextView titleView = findViewById(R.id.title);
        TextView subtitleView = findViewById(R.id.subtitle);
        ShapeableImageView art = findViewById(R.id.art);
        MaterialButton playAll = findViewById(R.id.play_all);

        titleView.setText(title == null || title.isEmpty()
                ? getString(R.string.unknown_album) : title);
        if (subtitle == null || subtitle.isEmpty()) {
            subtitleView.setVisibility(View.GONE);
        } else {
            subtitleView.setText(subtitle);
        }

        if (albumId >= 0) {
            art.setTag(albumId);
            Bitmap cached = Artwork.cached(albumId);
            if (cached != null) {
                art.setImageBitmap(cached);
            } else {
                Artwork.load(this, albumId, 512, bitmap -> {
                    if (bitmap != null) art.setImageBitmap(bitmap);
                });
            }
        } else {
            art.setVisibility(View.GONE);
        }

        RecyclerView list = findViewById(R.id.list);
        list.setLayoutManager(new LinearLayoutManager(this));
        adapter = new SongAdapter();
        adapter.setItems(songs);
        adapter.setListener((song, position) -> {
            PlayerService.start(this, songs, position, false);
            startActivity(new Intent(this, NowPlayingActivity.class));
        });
        list.setAdapter(adapter);

        playAll.setOnClickListener(v -> {
            if (songs.isEmpty()) return;
            PlayerService.start(this, songs, 0, false);
            startActivity(new Intent(this, NowPlayingActivity.class));
        });
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (adapter != null) adapter.refreshNow();
    }
}
