package org.zeroc.music.data;

/** The track shown on the mini player and highlighted in the lists. */
public final class Now {
    public static volatile long songId = -1;
    public static volatile boolean playing;

    private Now() {
    }

    public static void reset() {
        songId = -1;
        playing = false;
    }
}
