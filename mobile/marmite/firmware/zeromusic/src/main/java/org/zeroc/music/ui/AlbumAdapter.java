package org.zeroc.music.ui;

import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;

import com.google.android.material.imageview.ShapeableImageView;

import org.zeroc.music.R;
import org.zeroc.music.data.Library;
import org.zeroc.music.util.Artwork;

import java.util.ArrayList;
import java.util.List;

public class AlbumAdapter extends RecyclerView.Adapter<AlbumAdapter.Holder> {

    public interface OnAlbumClick {
        void onAlbum(Library.Album album);
    }

    private final ArrayList<Library.Album> items = new ArrayList<>();
    private OnAlbumClick listener;

    public void setItems(List<Library.Album> albums) {
        items.clear();
        items.addAll(albums);
        notifyDataSetChanged();
    }

    public void setListener(OnAlbumClick listener) {
        this.listener = listener;
    }

    @NonNull
    @Override
    public Holder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        View view = LayoutInflater.from(parent.getContext())
                .inflate(R.layout.item_album, parent, false);
        return new Holder(view);
    }

    @Override
    public void onBindViewHolder(@NonNull Holder holder, int position) {
        Library.Album album = items.get(position);
        holder.title.setText(album.title.isEmpty()
                ? holder.itemView.getContext().getString(R.string.unknown_album)
                : album.title);
        String artist = album.artist.isEmpty()
                ? holder.itemView.getContext().getString(R.string.unknown_artist)
                : album.artist;
        holder.subtitle.setText(artist);

        holder.art.setTag(album.id);
        holder.art.setImageResource(R.drawable.art_placeholder);
        Artwork.load(holder.itemView.getContext(), album.id, 512, bitmap -> {
            Object tag = holder.art.getTag();
            if (tag == null || (Long) tag != album.id) return;
            if (bitmap != null) {
                holder.art.setImageBitmap(bitmap);
            } else {
                holder.art.setImageResource(R.drawable.art_placeholder);
            }
        });

        holder.itemView.setOnClickListener(v -> {
            if (listener != null) listener.onAlbum(album);
        });
    }

    @Override
    public int getItemCount() {
        return items.size();
    }

    static class Holder extends RecyclerView.ViewHolder {
        final ShapeableImageView art;
        final TextView title;
        final TextView subtitle;

        Holder(@NonNull View itemView) {
            super(itemView);
            art = itemView.findViewById(R.id.art);
            title = itemView.findViewById(R.id.title);
            subtitle = itemView.findViewById(R.id.subtitle);
        }
    }
}
