package org.zeroc.music.ui;

import androidx.annotation.NonNull;
import androidx.fragment.app.Fragment;
import androidx.fragment.app.FragmentActivity;
import androidx.viewpager2.adapter.FragmentStateAdapter;

public class LibraryPagerAdapter extends FragmentStateAdapter {

    private final SongsFragment songs = new SongsFragment();
    private final AlbumsFragment albums = new AlbumsFragment();
    private final ArtistsFragment artists = new ArtistsFragment();

    public LibraryPagerAdapter(@NonNull FragmentActivity activity) {
        super(activity);
    }

    @NonNull
    @Override
    public Fragment createFragment(int position) {
        switch (position) {
            case 1:
                return albums;
            case 2:
                return artists;
            default:
                return songs;
        }
    }

    @Override
    public int getItemCount() {
        return 3;
    }

    public SongsFragment songs() {
        return songs;
    }

    public AlbumsFragment albums() {
        return albums;
    }

    public ArtistsFragment artists() {
        return artists;
    }

    public void refreshNow() {
        songs.refreshNow();
    }
}
