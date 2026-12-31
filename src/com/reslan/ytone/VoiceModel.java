package com.reslan.ytone;

import android.os.StatFs;
import com.reslan.ytone.voice.Engine;
import com.reslan.ytone.voice.Package;
import com.reslan.ytone.voice.Strong;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;

/**
 * The networks that take music out of sound, and the engine they run on. They are 15 times as big as the app and not
 * everybody wants them, so they are fetched when somebody does, from where they are published, and only the very files
 * the app was tested with are taken.
 */
final class VoiceModel {
    private static final int TRIES = 6;
    /** "none", "load", "open", "ready", "failed", "full" */
    private static volatile String state = "none";
    private static volatile int percent;
    /** The same for the network that hears better, which is fetched for itself. */
    private static volatile String strong = "none";
    private static volatile int strongPercent;
    private static Thread work;
    private static volatile HttpURLConnection line;

    private VoiceModel() {}

    private static File folder() {
        return new File(App.context().getNoBackupFilesDir(), "voice");
    }

    static File file(String name) {
        return new File(folder(), name);
    }

    private static File packed() {
        return file("package");
    }

    private static File packedEngine() {
        return file("engine");
    }

    private static boolean networks() {
        return file("voices.onnx").exists() && file("rest.onnx").exists();
    }

    private static boolean engine() {
        for (String name : Engine.NAMES) if (!file(name).exists()) return false;
        return true;
    }

    static void start() {
        // where the engine looks for its library
        System.setProperty("onnxruntime.native.path", folder().getPath());
        if (networks() && engine()) state = "ready";
        if (file("strong.onnx").exists()) strong = "ready";
    }

    /** Bytes of the whole that is to be fetched, and what of it is here. */
    private static long whole() {
        return (engine() ? 0 : Engine.SIZE) + (networks() ? 0 : Package.SIZE);
    }

    private static int here() {
        long all = whole(), have = (engine() ? 0 : packedEngine().length()) + (networks() ? 0 : packed().length());
        return all == 0 ? 100 : (int) (have * 100 / all);
    }

    /** For the button: how much there is to fetch, in millions of bytes. */
    static int size() {
        return ready() ? 0 : (int) ((whole() + 500_000) / 1_000_000);
    }

    static boolean ready() {
        return state.equals("ready");
    }

    static boolean strongReady() {
        return strong.equals("ready");
    }

    static String strong() {
        return strong;
    }

    static int strongPercent() {
        return strongPercent;
    }

    static String state() {
        return state;
    }

    static int percent() {
        return percent;
    }

    private static void tell(String now, int part) {
        if (now.equals(state) && part == percent) return;
        state = now;
        percent = part;
        App.MAIN.post(new Runnable() {
            @Override public void run() {
                Browser.get().changed();
            }
        });
    }

    private static void tellStrong(String now, int part) {
        if (now.equals(strong) && part == strongPercent) return;
        strong = now;
        strongPercent = part;
        App.MAIN.post(new Runnable() {
            @Override public void run() {
                Browser.get().changed();
            }
        });
    }

    /** Main thread. */
    static void getStrong() {
        if (work != null && work.isAlive() || !ready() || strongReady()) return;
        final File fetched = file("strong");
        tellStrong("load", (int) (fetched.length() * 100 / Strong.SIZE));
        work = new Thread("voice-model") {
            @Override public void run() {
                try {
                    if (new StatFs(folder().getPath()).getAvailableBytes() < Strong.SIZE - fetched.length() + 20_000_000L) {
                        tellStrong("full", 0);
                        return;
                    }
                    fetch(this, Strong.ADDRESS, 0, Strong.SIZE, fetched);
                    try {
                        Strong.open(fetched, file("strong.onnx"));
                    } finally {
                        fetched.delete();
                    }
                    Diary.note("strong voice model: here");
                    tellStrong("ready", 100);
                    App.MAIN.post(new Runnable() {
                        @Override public void run() {
                            Browser.get().setVoiceStrong(true);
                        }
                    });
                } catch (IOException | RuntimeException e) {
                    if (isInterrupted()) {
                        tellStrong("none", 0);
                        return;
                    }
                    Diary.note("strong voice model: " + e);
                    tellStrong("failed", 0);
                }
            }
        };
        work.start();
    }

    /** Main thread. What was fetched before a stop isn't fetched again. */
    static void get() {
        if (work != null && work.isAlive() || ready()) return;
        tell("load", here());
        work = new Thread("voice-model") {
            @Override public void run() {
                try {
                    if (!folder().isDirectory() && !folder().mkdirs()) throw new IOException("no folder");
                    if (new StatFs(folder().getPath()).getAvailableBytes() < whole() + Package.OPEN + Engine.OPEN + 20_000_000L) {
                        tell("full", 0);
                        return;
                    }
                    boolean engine = !engine(), networks = !networks();
                    if (engine) fetch(this, Engine.ADDRESS, Engine.FROM, Engine.SIZE, packedEngine());
                    if (networks) fetch(this, Package.ADDRESS, 0, Package.SIZE, packed());
                    tell("open", 0);
                    if (engine) try {
                        Engine.open(packedEngine(), folder());
                    } finally {
                        packedEngine().delete();
                    }
                    if (networks) {
                        if (!Package.isWhole(packed())) {
                            packed().delete();
                            throw new IOException("not the file it should be");
                        }
                        Package.open(packed(), folder(), new Package.Progress() {
                            @Override public boolean at(int now) {
                                tell("open", now);
                                return !isInterrupted();
                            }
                        });
                        packed().delete();
                    }
                    Diary.note("voice model: here");
                    tell("ready", 100);
                    App.MAIN.post(new Runnable() {
                        @Override public void run() {
                            Browser.get().setVoiceOnly(true);
                        }
                    });
                } catch (IOException | RuntimeException e) {
                    if (isInterrupted()) {
                        tell("none", 0);
                        return;
                    }
                    Diary.note("voice model: " + e);
                    tell("failed", 0);
                }
            }
        };
        work.start();
    }

    /** A stretch of a published file, from its byte "first" on. */
    private static void fetch(Thread me, String address, int first, int size, File to) throws IOException {
        for (int tries = 1; to.length() < size; tries++) {
            long had = to.length();
            try {
                part(me, address, first, size, to);
            } catch (IOException e) {
                if (me.isInterrupted() || tries >= TRIES) throw e;
                // as long as it gets on, a line that breaks now and then is fine
                if (to.length() > had + 500_000) tries = 0;
                try {
                    Thread.sleep(1500L * (tries + 1));
                } catch (InterruptedException stop) {
                    me.interrupt();
                    throw e;
                }
            }
        }
        if (to.length() != size) {
            to.delete();
            throw new IOException("too long");
        }
    }

    private static void part(Thread me, String address, int first, int size, File to) throws IOException {
        long had = to.length(), from = first + had, end = first + size - 1L;
        HttpURLConnection c = (HttpURLConnection) new URL(address).openConnection();
        line = c;
        c.setConnectTimeout(15_000);
        c.setReadTimeout(20_000);
        c.setRequestProperty("Accept-Encoding", "identity");
        c.setRequestProperty("Range", "bytes=" + from + "-" + end);
        try {
            int code = c.getResponseCode();
            String range = c.getHeaderField("Content-Range");
            if (code != 206 || range == null || !range.startsWith("bytes " + from + "-")) throw new IOException("answer " + code + " " + range);
            long at = had;
            try (InputStream in = c.getInputStream(); OutputStream out = new FileOutputStream(to, true)) {
                byte[] b = new byte[65536];
                for (int n; (n = in.read(b)) > 0; ) {
                    if (me.isInterrupted()) throw new IOException("stopped");
                    out.write(b, 0, n);
                    at += n;
                    if (at > size) throw new IOException("too long");
                    if (me.isInterrupted()) continue;
                    if (ready()) tellStrong("load", (int) (at * 100 / size));
                    else tell("load", here());
                }
            }
            if (at < size) throw new IOException("cut short at " + at);
        } finally {
            c.disconnect();
        }
    }

    static void stop() {
        if (work == null || !work.isAlive()) return;
        work.interrupt();
        if (ready()) tellStrong("none", 0);
        else tell("none", 0);
        // a line where nothing comes would keep it waiting
        final HttpURLConnection c = line;
        if (c != null) new Thread("hang-up") {
            @Override public void run() {
                c.disconnect();
            }
        }.start();
    }

    /** What all of it takes on the phone, in millions of bytes. */
    static int uses() {
        long all = 0;
        File[] files = folder().listFiles();
        if (files != null) for (File f : files) all += f.length();
        return (int) ((all + 500_000) / 1_000_000);
    }

    /** Only the better network; the quick one goes on. */
    static void removeStrong() {
        if (strong.equals("load")) stop();
        tellStrong("none", 0);
        // the engine lets go of it first
        Voices.close(new Runnable() {
            @Override public void run() {
                file("strong.onnx").delete();
                file("strong").delete();
                Diary.note("strong voice model: removed");
                App.MAIN.post(new Runnable() {
                    @Override public void run() {
                        Browser.get().changed();
                    }
                });
            }
        });
    }

    static void remove() {
        stop();
        tell("none", 0);
        tellStrong("none", 0);
        // the engine lets go of them first
        Voices.close(new Runnable() {
            @Override public void run() {
                File[] all = folder().listFiles();
                if (all != null) for (File f : all) f.delete();
                Diary.note("voice model: removed");
                App.MAIN.post(new Runnable() {
                    @Override public void run() {
                        Browser.get().changed();
                    }
                });
            }
        });
    }
}
