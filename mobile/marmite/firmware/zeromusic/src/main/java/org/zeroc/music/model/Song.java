package org.zeroc.music.model;

import android.content.ContentUris;
import android.net.Uri;
import android.os.Parcel;
import android.os.Parcelable;
import android.provider.MediaStore;

/** One audio track from the system MediaStore. */
public class Song implements Parcelable {

    public final long id;
    public final long albumId;
    public final String title;
    public final String artist;
    public final String album;
    public final long duration;
    public final int track;
    public final String path;

    public Song(long id, long albumId, String title, String artist, String album,
                long duration, int track, String path) {
        this.id = id;
        this.albumId = albumId;
        this.title = title == null ? "" : title;
        this.artist = artist == null ? "" : artist;
        this.album = album == null ? "" : album;
        this.duration = duration;
        this.track = track;
        this.path = path == null ? "" : path;
    }

    public Uri uri() {
        return ContentUris.withAppendedId(
                MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, id);
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) return true;
        if (!(o instanceof Song)) return false;
        return id == ((Song) o).id;
    }

    @Override
    public int hashCode() {
        return Long.valueOf(id).hashCode();
    }

    // Parcelable ------------------------------------------------------------

    protected Song(Parcel in) {
        id = in.readLong();
        albumId = in.readLong();
        title = in.readString();
        artist = in.readString();
        album = in.readString();
        duration = in.readLong();
        track = in.readInt();
        path = in.readString();
    }

    public static final Creator<Song> CREATOR = new Creator<Song>() {
        @Override
        public Song createFromParcel(Parcel in) {
            return new Song(in);
        }

        @Override
        public Song[] newArray(int size) {
            return new Song[size];
        }
    };

    @Override
    public int describeContents() {
        return 0;
    }

    @Override
    public void writeToParcel(Parcel out, int flags) {
        out.writeLong(id);
        out.writeLong(albumId);
        out.writeString(title);
        out.writeString(artist);
        out.writeString(album);
        out.writeLong(duration);
        out.writeInt(track);
        out.writeString(path);
    }
}
