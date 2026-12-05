package org.zeroc.music.ui;

import android.content.Intent;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;
import androidx.recyclerview.widget.GridLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import org.zeroc.music.R;
import org.zeroc.music.SongListActivity;
import org.zeroc.music.data.Library;

import java.util.List;

public class AlbumsFragment extends Fragment implements Queryable {

    private final List<Library.Album> source = Library.albums();
    private AlbumAdapter adapter;
    private String query = "";

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container,
                             @Nullable Bundle savedInstanceState) {
        View view = inflater.inflate(R.layout.fragment_list, container, false);
        RecyclerView list = view.findViewById(R.id.list);
        list.setLayoutManager(new GridLayoutManager(requireContext(), 2));
        int pad = Math.round(8 * getResources().getDisplayMetrics().density);
        list.setPadding(pad, pad, pad, pad);
        adapter = new AlbumAdapter();
        adapter.setListener(album -> {
            Intent intent = new Intent(requireContext(), SongListActivity.class);
            intent.putExtra(SongListActivity.EXTRA_TITLE, album.title);
            intent.putExtra(SongListActivity.EXTRA_SUBTITLE, album.artist);
            intent.putExtra(SongListActivity.EXTRA_ALBUM_ID, album.id);
            intent.putParcelableArrayListExtra(SongListActivity.EXTRA_SONGS, album.songs);
            startActivity(intent);
        });
        list.setAdapter(adapter);
        adapter.setItems(Library.filterAlbums(source, query));
        return view;
    }

    @Override
    public void setQuery(String query) {
        this.query = query == null ? "" : query;
        if (adapter != null) {
            adapter.setItems(Library.filterAlbums(source, this.query));
        }
    }
}
