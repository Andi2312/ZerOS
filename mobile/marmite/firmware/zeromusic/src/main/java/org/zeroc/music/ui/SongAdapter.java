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
import org.zeroc.music.data.Now;
import org.zeroc.music.model.Song;
import org.zeroc.music.util.Artwork;
import org.zeroc.music.util.TimeUtil;
import org.zeroc.music.widget.PlayingBarsView;

import java.util.ArrayList;
import java.util.List;

public class SongAdapter extends RecyclerView.Adapter<SongAdapter.Holder> {

    public interface OnSongClick {
        void onSong(Song song, int position);
    }

    private final ArrayList<Song> items = new ArrayList<>();
    private OnSongClick listener;

    public void setItems(List<Song> songs) {
        items.clear();
        items.addAll(songs);
        notifyDataSetChanged();
    }

    public void setListener(OnSongClick listener) {
        this.listener = listener;
    }

    public void refreshNow() {
        notifyDataSetChanged();
    }

    @NonNull
    @Override
    public Holder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        View view = LayoutInflater.from(parent.getContext())
                .inflate(R.layout.item_song, parent, false);
        return new Holder(view);
    }

    @Override
    public void onBindViewHolder(@NonNull Holder holder, int position) {
        Song song = items.get(position);
        holder.title.setText(song.title.isEmpty()
                ? holder.itemView.getContext().getString(R.string.no_title)
                : song.title);
        String artist = song.artist.isEmpty()
                ? holder.itemView.getContext().getString(R.string.unknown_artist)
                : song.artist;
        holder.subtitle.setText(artist + " · " + TimeUtil.format(song.duration));

        boolean current = song.id == Now.songId;
        holder.bars.setVisibility(current ? View.VISIBLE : View.GONE);
        holder.bars.setPlaying(current && Now.playing);
        holder.title.setTextColor(current
                ? holder.itemView.getContext().getColor(R.color.brand)
                : holder.itemView.getContext().getColor(R.color.on_surface));

        holder.art.setTag(song.id);
        holder.art.setImageResource(R.drawable.art_placeholder);
        Artwork.load(holder.itemView.getContext(), song.albumId, 256, bitmap -> {
            Object tag = holder.art.getTag();
            if (tag == null || (Long) tag != song.id) return;
            if (bitmap != null) {
                holder.art.setImageBitmap(bitmap);
            } else {
                holder.art.setImageResource(R.drawable.art_placeholder);
            }
        });

        holder.itemView.setOnClickListener(v -> {
            if (listener != null) listener.onSong(song, holder.getBindingAdapterPosition());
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
        final PlayingBarsView bars;

        Holder(@NonNull View itemView) {
            super(itemView);
            art = itemView.findViewById(R.id.art);
            title = itemView.findViewById(R.id.title);
            subtitle = itemView.findViewById(R.id.subtitle);
            bars = itemView.findViewById(R.id.bars);
        }
    }
}
