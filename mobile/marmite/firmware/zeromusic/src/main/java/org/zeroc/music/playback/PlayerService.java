package org.zeroc.music.playback;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.graphics.Bitmap;
import android.media.AudioAttributes;
import android.media.AudioFocusRequest;
import android.media.AudioManager;
import android.media.MediaMetadata;
import android.media.MediaPlayer;
import android.media.session.MediaSession;
import android.media.session.PlaybackState;
import android.os.Binder;
import android.os.Build;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;

import org.zeroc.music.NowPlayingActivity;
import org.zeroc.music.R;
import org.zeroc.music.data.Library;
import org.zeroc.music.model.Song;
import org.zeroc.music.util.Artwork;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Random;
import java.util.concurrent.CopyOnWriteArrayList;

/** Foreground playback service with a MediaSession and a MediaStyle notification. */
public class PlayerService extends Service implements
        MediaPlayer.OnPreparedListener,
        MediaPlayer.OnCompletionListener,
        MediaPlayer.OnErrorListener,
        AudioManager.OnAudioFocusChangeListener {

    public static final String ACTION_START = "org.zeroc.music.action.START";
    public static final String ACTION_TOGGLE = "org.zeroc.music.action.TOGGLE";
    public static final String ACTION_NEXT = "org.zeroc.music.action.NEXT";
    public static final String ACTION_PREV = "org.zeroc.music.action.PREV";
    public static final String ACTION_STOP = "org.zeroc.music.action.STOP";

    public static final String EXTRA_SONGS = "songs";
    public static final String EXTRA_INDEX = "index";
    public static final String EXTRA_SHUFFLE = "shuffle";

    public static final int REPEAT_OFF = 0;
    public static final int REPEAT_ALL = 1;
    public static final int REPEAT_ONE = 2;

    public interface Listener {
        void onPlaybackChanged();

        void onTrackChanged();
    }

    public class LocalBinder extends Binder {
        public PlayerService service() {
            return PlayerService.this;
        }
    }

    private static final String CHANNEL_ID = "playback";
    private static final int NOTIFICATION_ID = 1;

    private final IBinder binder = new LocalBinder();
    private final List<Listener> listeners = new CopyOnWriteArrayList<>();
    private final Handler handler = new Handler(Looper.getMainLooper());
    private final Random random = new Random();

    private MediaPlayer player;
    private MediaSession session;
    private AudioManager audioManager;
    private AudioFocusRequest focusRequest;

    private ArrayList<Song> queue = new ArrayList<>();
    private int index = -1;
    private boolean prepared;
    private boolean playing;
    private boolean foreground;
    private boolean pausedByFocus;
    private boolean shuffle;
    private int repeat = REPEAT_OFF;
    private Bitmap artwork;

    private final BroadcastReceiver noisyReceiver = new BroadcastReceiver() {
        @Override
        public void onReceive(Context context, Intent intent) {
            if (AudioManager.ACTION_AUDIO_BECOMING_NOISY.equals(intent.getAction())) {
                pause();
            }
        }
    };

    // Lifecycle -------------------------------------------------------------

    @Override
    public void onCreate() {
        super.onCreate();
        createChannel();
        audioManager = (AudioManager) getSystemService(AUDIO_SERVICE);
        initPlayer();
        initSession();
        registerReceiver(noisyReceiver,
                new IntentFilter(AudioManager.ACTION_AUDIO_BECOMING_NOISY));
    }

    @Override
    public IBinder onBind(Intent intent) {
        return binder;
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        String action = intent == null ? null : intent.getAction();
        if (ACTION_START.equals(action)) {
            ArrayList<Song> songs = intent.getParcelableArrayListExtra(EXTRA_SONGS);
            int start = intent.getIntExtra(EXTRA_INDEX, 0);
            boolean wantShuffle = intent.getBooleanExtra(EXTRA_SHUFFLE, false);
            if (songs != null && !songs.isEmpty()) {
                startQueue(new ArrayList<>(songs), start, wantShuffle);
            }
        } else if (ACTION_TOGGLE.equals(action)) {
            toggle();
        } else if (ACTION_NEXT.equals(action)) {
            next(false);
        } else if (ACTION_PREV.equals(action)) {
            previous();
        } else if (ACTION_STOP.equals(action)) {
            stopPlayback();
        }
        return START_NOT_STICKY;
    }

    @Override
    public void onDestroy() {
        unregisterReceiver(noisyReceiver);
        abandonFocus();
        if (player != null) {
            player.release();
            player = null;
        }
        if (session != null) {
            session.setActive(false);
            session.release();
            session = null;
        }
        super.onDestroy();
    }

    // Public API ------------------------------------------------------------

    public static void start(Context context, List<Song> songs, int index, boolean shuffle) {
        Intent intent = new Intent(context, PlayerService.class);
        intent.setAction(ACTION_START);
        intent.putParcelableArrayListExtra(EXTRA_SONGS, new ArrayList<>(songs));
        intent.putExtra(EXTRA_INDEX, index);
        intent.putExtra(EXTRA_SHUFFLE, shuffle);
        context.startForegroundService(intent);
    }

    public void addListener(Listener listener) {
        if (!listeners.contains(listener)) {
            listeners.add(listener);
        }
    }

    public void removeListener(Listener listener) {
        listeners.remove(listener);
    }

    public List<Song> getQueue() {
        return new ArrayList<>(queue);
    }

    public int getIndex() {
        return index;
    }

    public Song currentSong() {
        if (index < 0 || index >= queue.size()) return null;
        return queue.get(index);
    }

    public boolean isPlaying() {
        return playing;
    }

    public boolean isShuffle() {
        return shuffle;
    }

    public int getRepeat() {
        return repeat;
    }

    public int getPosition() {
        if (player == null || !prepared) return 0;
        try {
            return player.getCurrentPosition();
        } catch (IllegalStateException e) {
            return 0;
        }
    }

    public int getDuration() {
        if (player == null || !prepared) {
            Song song = currentSong();
            return song == null ? 0 : (int) song.duration;
        }
        try {
            return player.getDuration();
        } catch (IllegalStateException e) {
            return 0;
        }
    }

    public Bitmap getArtwork() {
        return artwork;
    }

    public void toggle() {
        if (currentSong() == null) return;
        if (prepared && player.isPlaying()) {
            pause();
        } else if (prepared) {
            resume();
        } else {
            playing = !playing;
            publish();
        }
    }

    public void pause() {
        if (player != null && prepared && player.isPlaying()) {
            player.pause();
        }
        playing = false;
        publish();
    }

    public void resume() {
        if (currentSong() == null) return;
        if (!prepared) {
            playing = true;
            publish();
            return;
        }
        if (!requestFocus()) return;
        player.start();
        playing = true;
        ensureForeground();
        publish();
    }

    public void next(boolean automatic) {
        if (queue.isEmpty()) return;
        int size = queue.size();
        int target;
        if (shuffle && size > 1) {
            do {
                target = random.nextInt(size);
            } while (target == index);
        } else {
            target = index + 1;
        }
        if (target >= size) {
            if (repeat == REPEAT_ALL || !automatic) {
                target = 0;
            } else {
                // End of the queue, repeat is off: stop on the last track.
                playing = false;
                if (player != null && prepared) {
                    try {
                        player.pause();
                        player.seekTo(0);
                    } catch (IllegalStateException ignored) {
                    }
                }
                publish();
                return;
            }
        }
        playAt(target, true);
    }

    public void previous() {
        if (queue.isEmpty()) return;
        if (prepared && getPosition() > 3000) {
            seekTo(0);
            return;
        }
        int size = queue.size();
        int target;
        if (shuffle && size > 1) {
            do {
                target = random.nextInt(size);
            } while (target == index);
        } else {
            target = index - 1;
            if (target < 0) target = size - 1;
        }
        playAt(target, true);
    }

    public void playAt(int position, boolean play) {
        if (queue.isEmpty()) return;
        int target = Math.max(0, Math.min(position, queue.size() - 1));
        index = target;
        playing = play;
        prepared = false;
        artwork = null;
        initPlayer();
        try {
            player.reset();
            player.setAudioAttributes(new AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_MEDIA)
                    .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                    .build());
            player.setDataSource(this, currentSong().uri());
            player.prepareAsync();
        } catch (Exception e) {
            prepared = false;
            playing = false;
        }
        if (playing) ensureForeground();
        updateMetadata();
        publish();
        notifyTrack();
        loadArtwork();
    }

    public void seekTo(int millis) {
        if (player == null || !prepared) return;
        int duration = getDuration();
        int target = Math.max(0, Math.min(millis, duration));
        try {
            player.seekTo(target);
        } catch (IllegalStateException ignored) {
        }
        publish();
    }

    public void setShuffle(boolean enabled) {
        if (shuffle == enabled) return;
        shuffle = enabled;
        if (enabled && queue.size() > 1) {
            Song current = currentSong();
            ArrayList<Song> rest = new ArrayList<>(queue);
            if (current != null) rest.remove(current);
            Collections.shuffle(rest, random);
            ArrayList<Song> reordered = new ArrayList<>();
            if (current != null) reordered.add(current);
            reordered.addAll(rest);
            queue = reordered;
            index = 0;
        }
        publish();
        notifyTrack();
    }

    public void cycleRepeat() {
        repeat = (repeat + 1) % 3;
        publish();
    }

    public void stopPlayback() {
        if (player != null && prepared) {
            try {
                player.pause();
            } catch (IllegalStateException ignored) {
            }
        }
        playing = false;
        foreground = false;
        stopForeground(true);
        stopSelf();
    }

    // Playback internals ----------------------------------------------------

    private void startQueue(ArrayList<Song> songs, int start, boolean wantShuffle) {
        shuffle = wantShuffle;
        if (wantShuffle) {
            Collections.shuffle(songs, random);
            start = 0;
        }
        queue = songs;
        index = Math.max(0, Math.min(start, queue.size() - 1));
        playAt(index, true);
    }

    private void initPlayer() {
        if (player != null) return;
        player = new MediaPlayer();
        player.setOnPreparedListener(this);
        player.setOnCompletionListener(this);
        player.setOnErrorListener(this);
    }

    @Override
    public void onPrepared(MediaPlayer mp) {
        prepared = true;
        if (playing) {
            if (requestFocus()) {
                mp.start();
            } else {
                playing = false;
            }
        }
        updateMetadata();
        publish();
    }

    @Override
    public void onCompletion(MediaPlayer mp) {
        if (repeat == REPEAT_ONE) {
            try {
                mp.seekTo(0);
                mp.start();
            } catch (IllegalStateException ignored) {
            }
            publish();
            return;
        }
        next(true);
    }

    @Override
    public boolean onError(MediaPlayer mp, int what, int extra) {
        playing = false;
        prepared = false;
        publish();
        handler.postDelayed(() -> next(true), 600);
        return true;
    }

    private void loadArtwork() {
        final Song song = currentSong();
        if (song == null) return;
        Artwork.load(this, song.albumId, 512, bitmap -> {
            Song still = currentSong();
            if (still == null || still.id != song.id) return;
            artwork = bitmap;
            updateMetadata();
            updateNotification();
            notifyTrack();
        });
    }

    // Media session ---------------------------------------------------------

    private void initSession() {
        session = new MediaSession(this, "ZerOS Music");
        session.setActive(true);
        session.setCallback(new MediaSession.Callback() {
            @Override
            public void onPlay() {
                resume();
            }

            @Override
            public void onPause() {
                pause();
            }

            @Override
            public void onSkipToNext() {
                next(false);
            }

            @Override
            public void onSkipToPrevious() {
                previous();
            }

            @Override
            public void onSeekTo(long pos) {
                seekTo((int) pos);
            }

            @Override
            public void onStop() {
                stopPlayback();
            }
        });
    }

    private void updateMetadata() {
        if (session == null) return;
        Song song = currentSong();
        if (song == null) {
            session.setMetadata(null);
            return;
        }
        MediaMetadata.Builder builder = new MediaMetadata.Builder()
                .putString(MediaMetadata.METADATA_KEY_TITLE, song.title)
                .putString(MediaMetadata.METADATA_KEY_ARTIST,
                        song.artist.isEmpty() ? getString(R.string.unknown_artist) : song.artist)
                .putString(MediaMetadata.METADATA_KEY_ALBUM,
                        song.album.isEmpty() ? getString(R.string.unknown_album) : song.album)
                .putLong(MediaMetadata.METADATA_KEY_DURATION, song.duration);
        if (artwork != null) {
            builder.putBitmap(MediaMetadata.METADATA_KEY_ALBUM_ART, artwork);
        }
        session.setMetadata(builder.build());
    }

    private void publish() {
        updatePlaybackState();
        updateNotification();
        notifyChanged();
    }

    private void updatePlaybackState() {
        if (session == null) return;
        long actions = PlaybackState.ACTION_PLAY
                | PlaybackState.ACTION_PAUSE
                | PlaybackState.ACTION_PLAY_PAUSE
                | PlaybackState.ACTION_SKIP_TO_NEXT
                | PlaybackState.ACTION_SKIP_TO_PREVIOUS
                | PlaybackState.ACTION_SEEK_TO
                | PlaybackState.ACTION_STOP;
        PlaybackState.Builder builder = new PlaybackState.Builder()
                .setActions(actions)
                .setState(playing ? PlaybackState.STATE_PLAYING : PlaybackState.STATE_PAUSED,
                        getPosition(), playing ? 1f : 0f);
        session.setPlaybackState(builder.build());
    }

    private void notifyChanged() {
        for (Listener listener : listeners) {
            listener.onPlaybackChanged();
        }
    }

    private void notifyTrack() {
        for (Listener listener : listeners) {
            listener.onTrackChanged();
        }
    }

    // Notification ----------------------------------------------------------

    private void createChannel() {
        NotificationManager manager = getSystemService(NotificationManager.class);
        if (manager == null) return;
        NotificationChannel channel = new NotificationChannel(CHANNEL_ID,
                getString(R.string.channel_name), NotificationManager.IMPORTANCE_LOW);
        channel.setDescription(getString(R.string.channel_description));
        channel.setShowBadge(false);
        channel.setLockscreenVisibility(Notification.VISIBILITY_PUBLIC);
        channel.setSound(null, null);
        manager.createNotificationChannel(channel);
    }

    private void ensureForeground() {
        if (!foreground) {
            startForeground(NOTIFICATION_ID, buildNotification());
            foreground = true;
        }
    }

    private void updateNotification() {
        if (!foreground) return;
        NotificationManager manager = getSystemService(NotificationManager.class);
        if (manager != null) {
            manager.notify(NOTIFICATION_ID, buildNotification());
        }
    }

    private Notification buildNotification() {
        Song song = currentSong();
        String title = song != null ? song.title : getString(R.string.app_name);
        String text;
        if (song == null) {
            text = getString(R.string.nothing_playing);
        } else if (song.artist.isEmpty()) {
            text = getString(R.string.unknown_artist);
        } else {
            text = song.artist;
        }

        Intent open = new Intent(this, NowPlayingActivity.class);
        open.addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP | Intent.FLAG_ACTIVITY_CLEAR_TOP);
        PendingIntent content = PendingIntent.getActivity(this, 0, open,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);

        Notification.Builder builder = new Notification.Builder(this, CHANNEL_ID)
                .setSmallIcon(R.drawable.ic_stat_music)
                .setColor(getColor(R.color.brand))
                .setContentTitle(title)
                .setContentText(text)
                .setContentIntent(content)
                .setVisibility(Notification.VISIBILITY_PUBLIC)
                .setShowWhen(false)
                .setOnlyAlertOnce(true)
                .setOngoing(playing)
                .setDeleteIntent(actionIntent(ACTION_STOP, 9))
                .setStyle(new Notification.MediaStyle()
                        .setMediaSession(session.getSessionToken())
                        .setShowActionsInCompactView(0, 1, 2));

        if (artwork != null) {
            builder.setLargeIcon(artwork);
        }
        builder.addAction(R.drawable.ic_skip_previous,
                getString(R.string.previous), actionIntent(ACTION_PREV, 1));
        builder.addAction(playing ? R.drawable.ic_pause : R.drawable.ic_play,
                getString(R.string.play), actionIntent(ACTION_TOGGLE, 2));
        builder.addAction(R.drawable.ic_skip_next,
                getString(R.string.next), actionIntent(ACTION_NEXT, 3));
        return builder.build();
    }

    private PendingIntent actionIntent(String action, int code) {
        Intent intent = new Intent(this, PlayerService.class).setAction(action);
        return PendingIntent.getService(this, code, intent,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
    }

    // Audio focus -----------------------------------------------------------

    @Override
    public void onAudioFocusChange(int change) {
        switch (change) {
            case AudioManager.AUDIOFOCUS_LOSS:
                pausedByFocus = playing;
                pause();
                break;
            case AudioManager.AUDIOFOCUS_LOSS_TRANSIENT:
                pausedByFocus = playing;
                pause();
                break;
            case AudioManager.AUDIOFOCUS_LOSS_TRANSIENT_CAN_DUCK:
                if (player != null) player.setVolume(0.2f, 0.2f);
                break;
            case AudioManager.AUDIOFOCUS_GAIN:
                if (player != null) player.setVolume(1f, 1f);
                if (pausedByFocus) {
                    pausedByFocus = false;
                    resume();
                }
                break;
        }
    }

    private boolean requestFocus() {
        if (audioManager == null) return true;
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            if (focusRequest == null) {
                focusRequest = new AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN)
                        .setAudioAttributes(new AudioAttributes.Builder()
                                .setUsage(AudioAttributes.USAGE_MEDIA)
                                .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                                .build())
                        .setOnAudioFocusChangeListener(this)
                        .build();
            }
            return audioManager.requestAudioFocus(focusRequest)
                    == AudioManager.AUDIOFOCUS_REQUEST_GRANTED;
        }
        return audioManager.requestAudioFocus(this, AudioManager.STREAM_MUSIC,
                AudioManager.AUDIOFOCUS_GAIN) == AudioManager.AUDIOFOCUS_REQUEST_GRANTED;
    }

    private void abandonFocus() {
        if (audioManager == null) return;
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && focusRequest != null) {
            audioManager.abandonAudioFocusRequest(focusRequest);
        } else {
            audioManager.abandonAudioFocus(this);
        }
    }
}
