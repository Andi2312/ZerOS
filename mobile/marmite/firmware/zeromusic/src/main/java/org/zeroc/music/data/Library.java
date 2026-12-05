package org.zeroc.music.data;

import android.content.ContentResolver;
import android.content.Context;
import android.database.Cursor;
import android.provider.MediaStore;

import org.zeroc.music.model.Song;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/** Loads the audio library from MediaStore and caches grouped views. */
public final class Library {

    public static final class Album {
        public final long id;
        public final String title;
        public final String artist;
        public final ArrayList<Song> songs = new ArrayList<>();

        Album(long id, String title, String artist) {
            this.id = id;
            this.title = title;
            this.artist = artist;
        }

        public int size() {
            return songs.size();
        }
    }

    public static final class Artist {
        public final String name;
        public final ArrayList<Song> songs = new ArrayList<>();

        Artist(String name) {
            this.name = name;
        }

        public int size() {
            return songs.size();
        }
    }

    private static volatile ArrayList<Song> sSongs = new ArrayList<>();
    private static volatile ArrayList<Album> sAlbums = new ArrayList<>();
    private static volatile ArrayList<Artist> sArtists = new ArrayList<>();

    private Library() {
    }

    public static List<Song> songs() {
        return sSongs;
    }

    public static List<Album> albums() {
        return sAlbums;
    }

    public static List<Artist> artists() {
        return sArtists;
    }

    public static Album album(long id) {
        for (Album a : sAlbums) {
            if (a.id == id) return a;
        }
        return null;
    }

    /** Blocking query - call it off the UI thread. */
    public static synchronized void load(Context context) {
        ArrayList<Song> songs = new ArrayList<>();
        ContentResolver resolver = context.getContentResolver();
        String[] projection = {
                MediaStore.Audio.Media._ID,
                MediaStore.Audio.Media.ALBUM_ID,
                MediaStore.Audio.Media.TITLE,
                MediaStore.Audio.Media.ARTIST,
                MediaStore.Audio.Media.ALBUM,
                MediaStore.Audio.Media.DURATION,
                MediaStore.Audio.Media.TRACK,
                MediaStore.Audio.Media.DATA,
        };
        String selection = MediaStore.Audio.Media.IS_MUSIC + " != 0";
        try (Cursor c = resolver.query(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI,
                projection, selection, null,
                MediaStore.Audio.Media.DEFAULT_SORT_ORDER)) {
            if (c != null) {
                while (c.moveToNext()) {
                    songs.add(new Song(
                            c.getLong(0),
                            c.getLong(1),
                            clean(c.getString(2)),
                            clean(c.getString(3)),
                            clean(c.getString(4)),
                            c.getLong(5),
                            c.getInt(6),
                            c.getString(7)));
                }
            }
        } catch (Exception ignored) {
            // No permission or a broken media provider: keep the library empty.
        }

        songs.sort(Comparator.comparing((Song s) -> s.title.toLowerCase(Locale.getDefault())));

        Map<Long, Album> albums = new LinkedHashMap<>();
        Map<String, Artist> artists = new LinkedHashMap<>();
        for (Song s : songs) {
            Album album = albums.get(s.albumId);
            if (album == null) {
                album = new Album(s.albumId, s.album, s.artist);
                albums.put(s.albumId, album);
            }
            album.songs.add(s);

            Artist artist = artists.get(s.artist);
            if (artist == null) {
                artist = new Artist(s.artist);
                artists.put(s.artist, artist);
            }
            artist.songs.add(s);
        }

        ArrayList<Album> albumList = new ArrayList<>(albums.values());
        for (Album a : albumList) {
            a.songs.sort(Comparator
                    .comparingInt((Song s) -> s.track)
                    .thenComparing(s -> s.title.toLowerCase(Locale.getDefault())));
        }
        albumList.sort(Comparator.comparing(
                (Album a) -> a.title.toLowerCase(Locale.getDefault())));

        ArrayList<Artist> artistList = new ArrayList<>(artists.values());
        artistList.sort(Comparator.comparing(
                (Artist a) -> a.name.toLowerCase(Locale.getDefault())));

        sSongs = songs;
        sAlbums = albumList;
        sArtists = artistList;
    }

    public static ArrayList<Song> filterSongs(List<Song> source, String query) {
        String q = query == null ? "" : query.trim().toLowerCase(Locale.getDefault());
        ArrayList<Song> out = new ArrayList<>();
        for (Song s : source) {
            if (q.isEmpty()
                    || s.title.toLowerCase(Locale.getDefault()).contains(q)
                    || s.artist.toLowerCase(Locale.getDefault()).contains(q)
                    || s.album.toLowerCase(Locale.getDefault()).contains(q)) {
                out.add(s);
            }
        }
        return out;
    }

    public static ArrayList<Album> filterAlbums(List<Album> source, String query) {
        String q = query == null ? "" : query.trim().toLowerCase(Locale.getDefault());
        ArrayList<Album> out = new ArrayList<>();
        for (Album a : source) {
            if (q.isEmpty()
                    || a.title.toLowerCase(Locale.getDefault()).contains(q)
                    || a.artist.toLowerCase(Locale.getDefault()).contains(q)) {
                out.add(a);
            }
        }
        return out;
    }

    public static ArrayList<Artist> filterArtists(List<Artist> source, String query) {
        String q = query == null ? "" : query.trim().toLowerCase(Locale.getDefault());
        ArrayList<Artist> out = new ArrayList<>();
        for (Artist a : source) {
            if (q.isEmpty()
                    || a.name.toLowerCase(Locale.getDefault()).contains(q)) {
                out.add(a);
            }
        }
        return out;
    }

    public static ArrayList<Song> shuffleCopy(List<Song> source) {
        ArrayList<Song> copy = new ArrayList<>(source);
        Collections.shuffle(copy);
        return copy;
    }

    private static String clean(String value) {
        if (value == null) return "";
        String v = value.trim();
        if (v.equals("<unknown>") || v.equals("unknown")) return "";
        return v;
    }
}
