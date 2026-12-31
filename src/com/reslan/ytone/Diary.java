package com.reslan.ytone;

import android.util.Log;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

/** What happened to the playback, for finding out why it stopped. Only events: no addresses, no titles. Any thread. */
final class Diary {
    private static final int LIMIT = 24000;

    private Diary() {}

    private static File file() {
        return new File(App.context().getFilesDir(), "diary.txt");
    }

    static synchronized void note(String what) {
        String line = new SimpleDateFormat("MM-dd HH:mm:ss.SSS", Locale.ROOT).format(new Date()) + " " + what.replace('\n', ' ') + "\n";
        Log.i("Dera", what);
        try {
            if (file().length() > LIMIT) {
                String all = App.readFile(file());
                write(all.substring(all.indexOf('\n', all.length() / 2) + 1), false);
            }
            write(line, true);
        } catch (IOException e) {
            Log.w("Dera", "diary not written", e);
        }
    }

    private static void write(String text, boolean append) throws IOException {
        try (OutputStream out = new FileOutputStream(file(), append)) {
            out.write(text.getBytes(StandardCharsets.UTF_8));
        }
    }

    static synchronized String read() {
        return App.readFile(file());
    }
}
