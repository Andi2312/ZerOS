package org.zeroc.music.ui;

import android.content.Intent;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import org.zeroc.music.R;
import org.zeroc.music.SongListActivity;
import org.zeroc.music.data.Library;

import java.util.List;

public class ArtistsFragment extends Fragment implements Queryable {

    private final List<Library.Artist> source = Library.artists();
    private ArtistAdapter adapter;
    private String query = "";

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container,
                             @Nullable Bundle savedInstanceState) {
        View view = inflater.inflate(R.layout.fragment_list, container, false);
        RecyclerView list = view.findViewById(R.id.list);
        list.setLayoutManager(new LinearLayoutManager(requireContext()));
        adapter = new ArtistAdapter();
        adapter.setListener(artist -> {
            Intent intent = new Intent(requireContext(), SongListActivity.class);
            intent.putExtra(SongListActivity.EXTRA_TITLE, artist.name);
            intent.putExtra(SongListActivity.EXTRA_SUBTITLE, "");
            intent.putExtra(SongListActivity.EXTRA_ALBUM_ID, -1L);
            intent.putParcelableArrayListExtra(SongListActivity.EXTRA_SONGS, artist.songs);
            startActivity(intent);
        });
        list.setAdapter(adapter);
        adapter.setItems(Library.filterArtists(source, query));
        return view;
    }

    @Override
    public void setQuery(String query) {
        this.query = query == null ? "" : query;
        if (adapter != null) {
            adapter.setItems(Library.filterArtists(source, this.query));
        }
    }
}
