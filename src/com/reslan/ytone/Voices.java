package com.reslan.ytone;

import android.os.Process;
import android.os.SystemClock;
import android.util.Base64;
import com.reslan.ytone.voice.Splitter;
import com.reslan.ytone.voice.Stretch;
import java.io.FileInputStream;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.channels.FileChannel;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.ScheduledThreadPoolExecutor;
import java.util.concurrent.ThreadFactory;
import java.util.concurrent.TimeUnit;

/** Takes the music out of the pieces of sound that voice.js sends, one after another, away from everything that shows. */
final class Voices {
    /** 40 seconds: far more than a piece. */
    private static final int MOST = 40 * Splitter.RATE * 4 / 3 * 4 + 8, IDLE = 240;
    private static final ScheduledExecutorService WORK = worker();
    private static final Map<String, String> DONE = new ConcurrentHashMap<>();
    // from here on only on the worker's thread
    private static final Map<String, Stretch> STRETCHES = new LinkedHashMap<String, Stretch>(8, 0.75f, true) {
        @Override protected boolean removeEldestEntry(Map.Entry<String, Stretch> eldest) {
            return size() > 3;
        }
    };
    private static Splitter splitter;
    private static ScheduledFuture<?> rest;
    private static long heard, worked, told, pieces, wellHeard, wellWorked;
    /** The strong network can't keep up, or didn't open; tried again after a while. */
    private static long tiredUntil;
    private static int slow;

    private Voices() {}

    private static ScheduledExecutorService worker() {
        ScheduledThreadPoolExecutor e = new ScheduledThreadPoolExecutor(1, new ThreadFactory() {
            @Override public Thread newThread(final Runnable r) {
                return new Thread("voices") {
                    @Override public void run() {
                        Process.setThreadPriority(Process.THREAD_PRIORITY_DEFAULT);
                        r.run();
                    }
                };
            }
        });
        e.setRemoveOnCancelPolicy(true);
        return e;
    }

    /** @param key the page's number for its player, ":" and one for the piece
     *  @param hurry little is left to play, so the quick network does this one
     *  @param after samples at the end that are only there to be listened to, and come again */
    static void split(final Tab tab, final String key, final boolean goesOn, final int after, final boolean hurry, final String sound) {
        final boolean sane = sound.length() < MOST && key.matches("\\d{1,9}:\\d{1,9}");
        WORK.execute(new Runnable() {
            @Override public void run() {
                boolean ok = false;
                if (sane) try {
                    if (rest != null) rest.cancel(false);
                    String name = tab.id + "/" + key.substring(0, key.indexOf(':'));
                    byte[] pcm = Base64.decode(sound, Base64.NO_WRAP);
                    if (splitter == null) open();
                    Stretch s = STRETCHES.get(name);
                    if (s == null) STRETCHES.put(name, s = new Stretch());
                    if (!goesOn) s.forget();
                    long at = SystemClock.elapsedRealtime();
                    int wanted = pcm.length - 4 * Math.max(0, Math.min(after, pcm.length / 4 - 1));
                    boolean well = !hurry && strengthened(at);
                    if (well) at = SystemClock.elapsedRealtime();
                    s.voices(splitter, pcm, (pcm.length - wanted) / 4, well);
                    measure(wanted / 4 * 1000L / Splitter.RATE, SystemClock.elapsedRealtime() - at, well);
                    // what a page that is gone never came for
                    if (DONE.size() > 6) DONE.clear();
                    DONE.put(tab.id + "/" + key, Base64.encodeToString(pcm, 0, wanted, Base64.NO_WRAP));
                    ok = true;
                } catch (Throwable e) {
                    // the library may be missing for this phone, or memory short: the page then plays the sound as it is
                    Diary.note("voices: " + e);
                    STRETCHES.clear();
                }
                rest = WORK.schedule(CLOSE, IDLE, TimeUnit.SECONDS);
                final String answer = (ok ? "+" : "-") + key;
                App.MAIN.post(new Runnable() {
                    @Override public void run() {
                        Browser.get().command(tab, "voiced", answer);
                    }
                });
            }
        });
    }

    static String take(Tab tab, String key) {
        String s = DONE.remove(tab.id + "/" + key);
        return s == null ? "" : s;
    }

    /** Opens the networks before the first video needs them. */
    static void ready() {
        WORK.execute(new Runnable() {
            @Override public void run() {
                try {
                    if (splitter == null) open();
                    if (rest != null) rest.cancel(false);
                    rest = WORK.schedule(CLOSE, IDLE, TimeUnit.SECONDS);
                } catch (Throwable e) {
                    Diary.note("voices: " + e);
                }
            }
        });
    }

    private static void open() throws Exception {
        long at = SystemClock.elapsedRealtime();
        int threads = Math.max(2, Math.min(4, Runtime.getRuntime().availableProcessors() / 2));
        splitter = new Splitter(model("voices.onnx"), model("rest.onnx"), threads);
        Diary.note("voices: ready in " + (SystemClock.elapsedRealtime() - at) + " ms, " + threads + " threads");
    }

    private static ByteBuffer model(String name) throws IOException {
        try (FileInputStream in = new FileInputStream(VoiceModel.file(name))) {
            return in.getChannel().map(FileChannel.MapMode.READ_ONLY, 0, in.getChannel().size());
        }
    }

    static void close(final Runnable then) {
        WORK.execute(new Runnable() {
            @Override public void run() {
                CLOSE.run();
                then.run();
            }
        });
    }

    /** Whether the strong network is wanted, here and quick enough. */
    private static boolean strengthened(long now) {
        if (!Settings.voiceStrong()) {
            if (splitter.isStrong()) try {
                splitter.strengthen(null);
            } catch (Exception e) {
                Diary.note("voices: " + e);
            }
            return false;
        }
        if (now < tiredUntil) return false;
        if (!splitter.isStrong()) try {
            splitter.strengthen(model("strong.onnx"));
            Diary.note("voices: strong one ready in " + (SystemClock.elapsedRealtime() - now) + " ms");
        } catch (Exception e) {
            Diary.note("voices: strong one, " + e);
            tiredUntil = now + 600_000;
            return false;
        }
        return true;
    }

    /** What a phone gets done depends on how warm it is, so it is looked at all the time. */
    private static void measure(long sound, long took, boolean well) {
        if (well) {
            wellHeard += sound;
            wellWorked += took;
            // a short piece costs nearly as much as a long one, and says little
            if (sound > 3000) slow = took > sound * .8 ? slow + 1 : 0;
            if (slow >= 3) {
                slow = 0;
                tiredUntil = SystemClock.elapsedRealtime() + 300_000;
                Diary.note("voices: the strong one is too slow now, " + sound + " ms of sound in " + took + " ms");
                App.MAIN.post(new Runnable() {
                    @Override public void run() {
                        Browser.get().voiceTired();
                    }
                });
            }
        } else {
            heard += sound;
            worked += took;
        }
        pieces++;
        long now = SystemClock.elapsedRealtime();
        if (told != 0 && now - told < 60_000) return;
        told = now;
        Diary.note("voices: " + heard / 1000 + " s of sound in " + worked + " ms" + (wellHeard > 0 ? ", strong " + wellHeard / 1000 + " s in " + wellWorked + " ms" : "") + ", " + pieces + " pieces");
        heard = worked = pieces = wellHeard = wellWorked = 0;
    }

    private static final Runnable CLOSE = new Runnable() {
        @Override public void run() {
            STRETCHES.clear();
            DONE.clear();
            Splitter s = splitter;
            splitter = null;
            if (s != null) try {
                s.close();
            } catch (Exception e) {
                Diary.note("voices: " + e);
            }
        }
    };
}
