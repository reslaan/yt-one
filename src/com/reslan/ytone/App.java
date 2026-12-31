package com.reslan.ytone;

import android.app.Application;
import android.content.Context;
import android.content.SharedPreferences;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.util.Log;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.util.Date;

public final class App extends Application {
    static final Handler MAIN = new Handler(Looper.getMainLooper());
    private static App app;

    @Override public void onCreate() {
        super.onCreate();
        app = this;
        saveCrashes();
        Shields.start();
        VoiceModel.start();
        CarMedia.listen(Settings.carMedia());
        Net.start();
        Codecs.start();
        Watched.start();
        Queue.start();
        Diary.note("app started");
    }

    @Override public void onTrimMemory(int level) {
        super.onTrimMemory(level);
        if (level >= TRIM_MEMORY_UI_HIDDEN) Pictures.letGo();
        if (level >= TRIM_MEMORY_BACKGROUND) Browser.get().easeMemory();
    }

    static Context context() {
        return app;
    }

    static SharedPreferences prefs() {
        return app.getSharedPreferences("dera", MODE_PRIVATE);
    }

    static File crashFile() {
        return new File(app.getFilesDir(), "crash.txt");
    }

    /** Keeps the last crash, so it can be read in the settings: there is no log to look at in a car. */
    private void saveCrashes() {
        final Thread.UncaughtExceptionHandler system = Thread.getDefaultUncaughtExceptionHandler();
        Thread.setDefaultUncaughtExceptionHandler(new Thread.UncaughtExceptionHandler() {
            @Override public void uncaughtException(Thread t, Throwable e) {
                try (OutputStream out = new FileOutputStream(crashFile())) {
                    String text = new Date() + "\n" + Build.MANUFACTURER + " " + Build.MODEL + ", Android " + Build.VERSION.RELEASE
                            + "\n" + Log.getStackTraceString(e);
                    out.write(text.getBytes(StandardCharsets.UTF_8));
                    // in the car a screen that breaks would break again at every start; the page itself takes its place
                    if (text.contains("dera.CarFront") || text.contains("dera.Front") && Browser.get().lastInCar) prefs().edit().putBoolean("carFront", false).commit();
                    else if (text.contains("dera.PhoneFront") || text.contains("dera.Front")) prefs().edit().putBoolean("phoneFront", false).commit();
                } catch (IOException ignored) {
                    // the crash itself is what matters; it still goes to the system below
                }
                if (system != null) system.uncaughtException(t, e);
            }
        });
    }

    static String read(InputStream in) throws IOException {
        try {
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            byte[] buffer = new byte[16384];
            for (int n; (n = in.read(buffer)) > 0; ) out.write(buffer, 0, n);
            return new String(out.toByteArray(), StandardCharsets.UTF_8);
        } finally {
            in.close();
        }
    }

    static String readFile(File f) {
        try {
            return f.exists() ? read(new FileInputStream(f)) : "";
        } catch (IOException e) {
            return "";
        }
    }

    static String asset(String name) {
        try {
            return read(app.getAssets().open(name));
        } catch (IOException e) {
            throw new IllegalStateException("missing asset " + name, e);
        }
    }
}
