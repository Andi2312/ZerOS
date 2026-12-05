package org.zeroc.music.ui;

import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import org.zeroc.music.MainActivity;
import org.zeroc.music.R;
import org.zeroc.music.data.Library;
import org.zeroc.music.model.Song;

import java.util.List;

public class SongsFragment extends Fragment implements Queryable {

    private final List<Song> source = Library.songs();
    private SongAdapter adapter;
    private String query = "";

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container,
                             @Nullable Bundle savedInstanceState) {
        View view = inflater.inflate(R.layout.fragment_list, container, false);
        RecyclerView list = view.findViewById(R.id.list);
        list.setLayoutManager(new LinearLayoutManager(requireContext()));
        adapter = new SongAdapter();
        adapter.setListener((song, position) -> {
            if (getActivity() instanceof MainActivity) {
                ((MainActivity) getActivity()).play(source, source.indexOf(song));
            }
        });
        list.setAdapter(adapter);
        adapter.setItems(Library.filterSongs(source, query));
        return view;
    }

    @Override
    public void setQuery(String query) {
        this.query = query == null ? "" : query;
        if (adapter != null) {
            adapter.setItems(Library.filterSongs(source, this.query));
        }
    }

    public void refreshNow() {
        if (adapter != null) adapter.refreshNow();
    }
}
