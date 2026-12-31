package com.reslan.dera;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.RemoteAction;
import android.app.Service;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.drawable.Icon;
import android.media.AudioManager;
import android.media.MediaMetadata;
import android.media.session.MediaSession;
import android.media.session.PlaybackState;
import android.os.Bundle;
import android.os.IBinder;
import android.os.PowerManager;
import android.os.SystemClock;
import android.util.Log;
import android.view.KeyEvent;
import java.io.IOException;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.json.JSONException;
import org.json.JSONObject;

/** Keeps the sound going without a screen, and connects it to the steering wheel, the lock screen and headphones. */
public final class PlaybackService extends Service {
    private static final String CHANNEL = "playback", ACTION = "command";
    private static final String LISTEN = "listen";
    private static final int ID = 1;
    private static final long KEEP_PAUSED = 15 * 60 * 1000, LONGEST = 4 * 60 * 60 * 1000, RECOVERY = 60 * 1000;

    private static boolean playing;
    private static String title = "", artist = "", art = "";
    private static Bitmap picture;
    private static PlaybackService running;
    /** In milliseconds; no duration for what has no end. The place was true at a moment of the phone's clock, and moves on from there by itself. */
    private static long duration, place, placeAt;
    private static float rate = 1;
    /** A video of YouTube, which can be repeated, and whether it is. */
    private static boolean canRepeat, repeating;

    private static MediaSession session;
    /** Something was asked for and is on its way. */
    private static boolean loading;
    private PowerManager.WakeLock awake;
    private BroadcastReceiver unplugged;
    /** Paused for long: nobody is coming back to it. */
    private final Runnable letGo = new Runnable() {
        @Override public void run() {
            stopSelf();
        }
    };

    static void update(boolean nowPlaying, String newTitle, String newArtist, String newArt) {
        if (running != null && nowPlaying == playing && newArt.equals(art) && newArtist.equals(artist)
                && (newTitle.isEmpty() || newTitle.equals(title))) return;
        playing = nowPlaying;
        if (playing) loading = false;
        if (!newTitle.isEmpty()) title = newTitle;
        artist = newArtist;
        if (!newArt.equals(art)) {
            art = newArt;
            picture = null;
            if (art.startsWith("https://")) fetchPicture(art);
        }
        if (running != null) {
            running.show();
        } else if (playing) {
            try {
                App.context().startForegroundService(new Intent(App.context(), PlaybackService.class));
            } catch (IllegalStateException e) {
                // Android only allows this while the app is on a screen; without it the sound plays, but may be cut
                Diary.note("service refused: " + e);
            }
        }
    }

    static void buttons(boolean newCanRepeat, boolean newRepeating) {
        if (newCanRepeat == canRepeat && newRepeating == repeating) return;
        canRepeat = newCanRepeat;
        repeating = newRepeating;
        if (running != null) running.show();
    }

    static void position(long newDuration, long newPlace, float newRate, long at) {
        boolean known = duration > 0;
        long expected = place + (playing ? Math.round((at - placeAt) * rate) : 0);
        boolean asExpected = newDuration == duration && newRate == rate && Math.abs(newPlace - expected) < 1000;
        duration = newDuration;
        place = newPlace;
        placeAt = at;
        rate = newRate;
        if (running != null && !asExpected) running.tellSession();
        // what has no end can't be moved in, and has other buttons
        if (running != null && known != duration > 0) running.notifyPlaying();
    }

    /* ---------- the car's Bluetooth ---------- */

    private static final String CAR = "car";
    private static final int WAITING = 2;
    private static final long PATIENCE = 90;
    /** When it came last. It says so more than once, and a pause since then has to stay one. */
    private static long carAt;
    private int waited, steady;
    private final Runnable whenHeard = new Runnable() {
        @Override public void run() {
            if (playing) return;
            // it is announced a moment before it is really there
            steady = CarSound.ready() ? steady + 1 : 0;
            if (steady < 3 && ++waited < PATIENCE) {
                App.MAIN.postDelayed(this, 1000);
                return;
            }
            AudioManager audio = getSystemService(AudioManager.class);
            boolean free = audio.getMode() == AudioManager.MODE_NORMAL && !audio.isMusicActive();
            Diary.note("car: " + (steady < 3 ? "no sound there" : free ? "going on" : "something else is playing"));
            if (steady < 3 || !free || !Browser.get().goOnByItself()) stopSelf();
        }
    };

    static void carCame() {
        long now = SystemClock.elapsedRealtime();
        if (playing || !Watched.any() || carAt != 0 && now - carAt < 60 * 1000) return;
        Context c = App.context();
        Intent start = new Intent(c, PlaybackService.class).putExtra(ACTION, CAR);
        c.getSystemService(NotificationManager.class).cancel(WAITING);
        try {
            c.startForegroundService(start);
            carAt = now;
        } catch (IllegalStateException e) {
            Diary.note("car: not allowed to start, asking instead");
            channel(c);
            c.getSystemService(NotificationManager.class).notify(WAITING, new Notification.Builder(c, CHANNEL).setSmallIcon(R.drawable.ic_one)
                    .setContentTitle(c.getString(R.string.go_on)).setContentText(Watched.title()).setAutoCancel(true)
                    .setContentIntent(PendingIntent.getForegroundService(c, 6, start, PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT)).build());
        }
    }

    private static void channel(Context c) {
        c.getSystemService(NotificationManager.class).createNotificationChannel(new NotificationChannel(CHANNEL, c.getString(R.string.playback), NotificationManager.IMPORTANCE_LOW));
    }

    /** One for as long as the app runs: Android Auto holds on to it. */
    static MediaSession session() {
        if (session != null) return session;
        session = new MediaSession(App.context(), "Dera");
        session.setCallback(new MediaSession.Callback() {
            @Override public void onPlay() {
                if (Browser.get().soundIsOn()) return;
                if (running == null) begin("", "", "");
                if (!Browser.get().goOnByItself()) stop();
            }
            @Override public void onPlayFromMediaId(String id, Bundle extras) {
                if (id == null || !id.matches("[\\w-]{11}")) return;
                if (id.equals(Watched.id()) && Watched.any()) {
                    onPlay();
                    return;
                }
                begin(CarMedia.titleOf(id), "", id);
                Browser.get().playQuietly(id);
            }
            /** "Play ... on YT One". */
            @Override public void onPlayFromSearch(String words, Bundle extras) {
                if (words == null || words.trim().isEmpty()) {
                    onPlay();
                    return;
                }
                begin(words, "", "");
                Browser.get().search(words);
            }
            @Override public void onPause() { Browser.get().mediaCommand("pause"); }
            @Override public void onStop() { Browser.get().mediaCommand("pause"); }
            @Override public void onSeekTo(long to) {
                Browser.get().seek(to);
                // where the finger let go, until the page says so itself
                place = to;
                placeAt = SystemClock.elapsedRealtime();
                tellSession();
            }
            @Override public void onCustomAction(String action, Bundle extras) { Browser.get().mediaCommand(action); }
            @Override public void onFastForward() { Browser.get().mediaCommand("ahead10"); }
            @Override public void onRewind() { Browser.get().mediaCommand("back10"); }
            /** The steering wheel and headphones have a button for the video before, also when the lock screen has none. */
            @Override public boolean onMediaButtonEvent(Intent press) {
                KeyEvent key = press.getParcelableExtra(Intent.EXTRA_KEY_EVENT);
                if (key == null || key.getKeyCode() != KeyEvent.KEYCODE_MEDIA_PREVIOUS) return super.onMediaButtonEvent(press);
                if (key.getAction() == KeyEvent.ACTION_DOWN && key.getRepeatCount() == 0) Browser.get().mediaCommand("prev");
                return true;
            }
            @Override public void onSkipToNext() { Browser.get().mediaCommand("next"); }
            @Override public void onSkipToPrevious() { Browser.get().mediaCommand("prev"); }
        });
        return session;
    }

    /** Android Auto looks at us: what was heard last is there to go on with. */
    static void prepare() {
        if (title.isEmpty() && Watched.any()) {
            title = Watched.title();
            artist = Watched.artist();
            showStill(Watched.id());
        }
        session().setActive(true);
        tellSession();
    }

    static void unprepare() {
        if (running == null) session().setActive(false);
    }

    private static void showStill(String video) {
        art = "https://i.ytimg.com/vi/" + video + "/hqdefault.jpg";
        picture = null;
        fetchPicture(art);
    }

    /** Something begins without a page to say so yet. */
    private static void begin(String newTitle, String by, String video) {
        loading = true;
        if (!newTitle.isEmpty()) {
            title = newTitle;
            artist = by;
            duration = 0;
        }
        if (!video.isEmpty()) showStill(video);
        if (running != null) {
            running.show();
            return;
        }
        tellSession();
        try {
            App.context().startForegroundService(new Intent(App.context(), PlaybackService.class));
        } catch (IllegalStateException e) {
            Diary.note("service refused: " + e);
        }
    }

    /** Where the sound is, for the buttons over the video. In seconds; the place moves on by itself while it plays. */
    static JSONObject now() throws JSONException {
        long at = place + (playing ? Math.round((SystemClock.elapsedRealtime() - placeAt) * rate) : 0);
        return new JSONObject().put("playing", playing).put("at", at / 1000.0).put("length", duration / 1000.0).put("rate", rate).put("title", title).put("artist", artist);
    }

    static void stop() {
        playing = loading = false;
        if (running != null) running.stopSelf();
        else if (session != null) tellSession();
    }

    @Override public void onCreate() {
        super.onCreate();
        running = this;
        channel(this);
        if (title.isEmpty() && !playing) {
            title = Watched.title();
            artist = Watched.artist();
        }
        session().setActive(true);
        awake = getSystemService(PowerManager.class).newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "dera:sound");
        awake.setReferenceCounted(false);
        unplugged = new BroadcastReceiver() {
            @Override public void onReceive(Context context, Intent intent) {
                Browser.get().mediaCommand("pause");
            }
        };
        registerReceiver(unplugged, new IntentFilter(AudioManager.ACTION_AUDIO_BECOMING_NOISY));
    }

    @Override public int onStartCommand(Intent intent, int flags, int startId) {
        show();
        String command = intent == null ? null : intent.getStringExtra(ACTION);
        if (CAR.equals(command)) {
            App.MAIN.removeCallbacks(whenHeard);
            waited = steady = 0;
            // the wait, and the page that has to load after it
            awake.acquire(4 * 60 * 1000);
            App.MAIN.post(whenHeard);
        } else if (LISTEN.equals(command)) Browser.get().listenOnly();
        else if (command != null) Browser.get().mediaCommand(command);
        return START_NOT_STICKY;
    }

    private void show() {
        tellSession();
        notifyPlaying();
    }

    private static void tellSession() {
        MediaMetadata.Builder data = new MediaMetadata.Builder()
                .putString(MediaMetadata.METADATA_KEY_TITLE, title)
                .putString(MediaMetadata.METADATA_KEY_ARTIST, artist);
        if (duration > 0) data.putLong(MediaMetadata.METADATA_KEY_DURATION, duration);
        if (picture != null) data.putBitmap(MediaMetadata.METADATA_KEY_ART, picture);
        session().setMetadata(data.build());
        // Android has five places: playing, before, after, and two more. Where there is no "before", the first of ours goes.
        PlaybackState.Builder state = new PlaybackState.Builder()
                .setActions(PlaybackState.ACTION_PLAY | PlaybackState.ACTION_PAUSE | PlaybackState.ACTION_PLAY_PAUSE | PlaybackState.ACTION_STOP
                        | PlaybackState.ACTION_PLAY_FROM_MEDIA_ID | PlaybackState.ACTION_PLAY_FROM_SEARCH
                        | PlaybackState.ACTION_SKIP_TO_NEXT | (stepsBack() ? 0 : PlaybackState.ACTION_SKIP_TO_PREVIOUS)
                        | (duration > 0 ? PlaybackState.ACTION_SEEK_TO | PlaybackState.ACTION_FAST_FORWARD | PlaybackState.ACTION_REWIND : 0));
        if (stepsBack()) state.addCustomAction("back10", App.context().getString(R.string.back10), R.drawable.ic_back10);
        if (duration > 0) state.addCustomAction("ahead10", App.context().getString(R.string.ahead10), R.drawable.ic_ahead10);
        if (canRepeat) state.addCustomAction("repeat", App.context().getString(R.string.repeat), repeating ? R.drawable.ic_repeat_on : R.drawable.ic_repeat);
        session().setPlaybackState(state
                .setState(playing ? PlaybackState.STATE_PLAYING : loading ? PlaybackState.STATE_BUFFERING : title.isEmpty() ? PlaybackState.STATE_NONE : PlaybackState.STATE_PAUSED, duration > 0 ? place : PlaybackState.PLAYBACK_POSITION_UNKNOWN,
                        playing ? rate : 0, placeAt)
                .build());
    }

    private static boolean stepsBack() {
        return duration > 0 && Settings.lockButton().equals("back10");
    }

    /** The settings changed. */
    static void refresh() {
        if (running != null) running.show();
    }

    private void notifyPlaying() {
        Notification.Builder n = new Notification.Builder(this, CHANNEL)
                .setSmallIcon(R.drawable.ic_one)
                .setContentTitle(title)
                .setContentText(artist)
                .setLargeIcon(picture)
                .setOngoing(playing)
                .setVisibility(Notification.VISIBILITY_PUBLIC)
                .setContentIntent(PendingIntent.getActivity(this, 0, new Intent(this, MainActivity.class).setAction(MainActivity.SHOW), PendingIntent.FLAG_IMMUTABLE))
                .addAction(stepsBack() ? action(R.drawable.ic_back10, R.string.back10, "back10", 7) : action(android.R.drawable.ic_media_previous, R.string.previous, "prev", 1))
                .addAction(playing ? action(android.R.drawable.ic_media_pause, R.string.pause, "pause", 2)
                        : action(android.R.drawable.ic_media_play, R.string.play, "play", 3))
                .addAction(action(android.R.drawable.ic_media_next, R.string.next, "next", 4))
                .setStyle(new Notification.MediaStyle().setMediaSession(session().getSessionToken()).setShowActionsInCompactView(0, 1, 2));
        // Android 13 and later take the buttons from the session instead
        if (duration > 0) n.addAction(action(R.drawable.ic_ahead10, R.string.ahead10, "ahead10", 8));
        if (canRepeat) n.addAction(action(repeating ? R.drawable.ic_repeat_on : R.drawable.ic_repeat, R.string.repeat, "repeat", 9));
        try {
            startForeground(ID, n.build());
        } catch (IllegalStateException e) {
            Diary.note("service can't stay in front: " + e);
        }
        App.MAIN.removeCallbacks(letGo);
        if (playing) {
            // a limit, in case the page never says that it stopped
            awake.acquire(LONGEST);
        } else {
            // long enough for the page to go on by itself when it was not the user who paused it
            awake.acquire(RECOVERY);
            App.MAIN.postDelayed(letGo, KEEP_PAUSED);
        }
    }

    private Notification.Action action(int icon, int label, String command, int code) {
        return new Notification.Action.Builder(Icon.createWithResource(this, icon), getString(label),
                order(this, command, code)).build();
    }

    private static PendingIntent order(Context context, String command, int code) {
        Intent i = new Intent(context, PlaybackService.class).putExtra(ACTION, command);
        return PendingIntent.getService(context, code, i, PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
    }

    /** The buttons of the small window. Once there are any, Android leaves out its own. */
    static List<RemoteAction> floatingActions(Context context, boolean playing, int most) {
        List<RemoteAction> all = new ArrayList<>();
        all.add(button(context, R.drawable.ic_listen, R.string.listen, LISTEN, 5));
        all.add(playing ? button(context, R.drawable.ic_pause, R.string.pause, "pause", 2) : button(context, R.drawable.ic_play, R.string.play, "play", 3));
        all.add(button(context, R.drawable.ic_next, R.string.next, "next", 4));
        return all.subList(0, Math.min(most, all.size()));
    }

    private static RemoteAction button(Context context, int icon, int label, String command, int code) {
        String name = context.getString(label);
        return new RemoteAction(Icon.createWithResource(context, icon), name, name, order(context, command, code));
    }

    /** The lock screen shows it large; what the page names is a small one. */
    private static final int PICTURE = 1080;

    /** The same picture in the sizes YouTube keeps, the best first. Not every video has all of them. */
    static String[] sizes(String address) {
        Matcher m = Pattern.compile("https://i\\d*\\.ytimg\\.com/vi(?:_webp)?/([\\w-]{11})/.*").matcher(address);
        if (!m.matches()) return new String[] {address};
        String all = "https://i.ytimg.com/vi/" + m.group(1) + "/";
        return new String[] {all + "maxresdefault.jpg", all + "hq720.jpg", address};
    }

    private static void fetchPicture(final String address) {
        new Thread("artwork") {
            @Override public void run() {
                for (String each : sizes(address)) {
                    final Bitmap b = picture(each);
                    if (b == null) continue;
                    App.MAIN.post(new Runnable() {
                        @Override public void run() {
                            if (!address.equals(art)) return;
                            picture = b;
                            if (running != null) running.show();
                            else if (session != null) tellSession();
                        }
                    });
                    return;
                }
            }
        }.start();
    }

    /** @return null when there is none at the address */
    private static Bitmap picture(String address) {
        try {
            HttpURLConnection c = (HttpURLConnection) new URL(address).openConnection();
            c.setConnectTimeout(8000);
            c.setReadTimeout(8000);
            if (c.getResponseCode() != HttpURLConnection.HTTP_OK) return null;
            try (InputStream in = c.getInputStream()) {
                Bitmap full = BitmapFactory.decodeStream(in);
                if (full == null || full.getWidth() <= PICTURE) return full;
                return Bitmap.createScaledBitmap(full, PICTURE, Math.max(1, full.getHeight() * PICTURE / full.getWidth()), true);
            }
        } catch (IOException e) {
            Log.i("Dera", "no artwork", e);
            return null;
        }
    }

    @Override public void onTaskRemoved(Intent rootIntent) {
        // swiped away on the phone means enough; the car takes its screen away by itself, and the sound should go on
        if (playing && Browser.get().lastInCar) return;
        Browser.get().mediaCommand("pause");
        stopSelf();
    }

    @Override public void onDestroy() {
        Diary.note("service gone");
        running = null;
        unregisterReceiver(unplugged);
        awake.release();
        playing = loading = false;
        tellSession();
        if (!CarMedia.open()) session().setActive(false);
        App.MAIN.removeCallbacks(letGo);
        App.MAIN.removeCallbacks(whenHeard);
        super.onDestroy();
    }

    @Override public IBinder onBind(Intent intent) {
        return null;
    }
}
