package org.zeroc.music.ui;

import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;

import org.zeroc.music.R;
import org.zeroc.music.data.Library;

import java.util.ArrayList;
import java.util.List;

public class ArtistAdapter extends RecyclerView.Adapter<ArtistAdapter.Holder> {

    public interface OnArtistClick {
        void onArtist(Library.Artist artist);
    }

    private final ArrayList<Library.Artist> items = new ArrayList<>();
    private OnArtistClick listener;

    public void setItems(List<Library.Artist> artists) {
        items.clear();
        items.addAll(artists);
        notifyDataSetChanged();
    }

    public void setListener(OnArtistClick listener) {
        this.listener = listener;
    }

    @NonNull
    @Override
    public Holder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        View view = LayoutInflater.from(parent.getContext())
                .inflate(R.layout.item_artist, parent, false);
        return new Holder(view);
    }

    @Override
    public void onBindViewHolder(@NonNull Holder holder, int position) {
        Library.Artist artist = items.get(position);
        holder.title.setText(artist.name.isEmpty()
                ? holder.itemView.getContext().getString(R.string.unknown_artist)
                : artist.name);
        holder.subtitle.setText(holder.itemView.getContext().getResources()
                .getQuantityString(R.plurals.tracks, artist.size(), artist.size()));
        holder.itemView.setOnClickListener(v -> {
            if (listener != null) listener.onArtist(artist);
        });
    }

    @Override
    public int getItemCount() {
        return items.size();
    }

    static class Holder extends RecyclerView.ViewHolder {
        final TextView title;
        final TextView subtitle;

        Holder(@NonNull View itemView) {
            super(itemView);
            title = itemView.findViewById(R.id.title);
            subtitle = itemView.findViewById(R.id.subtitle);
        }
    }
}
