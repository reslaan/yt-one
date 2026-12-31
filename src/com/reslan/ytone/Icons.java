package com.reslan.ytone;

import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Rect;
import android.util.Base64;
import android.util.Log;
import com.reslan.ytone.filter.Domains;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.URL;
import java.net.URLConnection;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicInteger;
import javax.net.ssl.HttpsURLConnection;

/** The icons of the sites visited, one small file for each. */
final class Icons {
    private static final int SIZE = 144;
    /** From here on it is an icon made to fill a square; the interface draws it that way. */
    private static final int LARGE = 96;
    private static final ExecutorService LINE = Executors.newSingleThreadExecutor();
    /** Goes up with every new icon, so the interface knows when to ask again. */
    static final AtomicInteger version = new AtomicInteger(1);

    private Icons() {}

    private static File folder() {
        return new File(App.context().getFilesDir(), "icons");
    }

    /** The interface names a site the same way: without www. or m. */
    private static File file(String host) {
        String name = Domains.bare(host);
        return name.isEmpty() || !name.matches("[\\p{L}\\p{N}.-]+") ? null : new File(folder(), name);
    }

    static void keep(String host, Bitmap icon) {
        final File to = file(host);
        if (to == null || icon == null || icon.getWidth() < 16) return;
        // sites send several; a smaller one adds nothing
        if (icon.getWidth() < width(to)) return;
        folder().mkdirs();
        Bitmap small = icon.getWidth() > SIZE ? Bitmap.createScaledBitmap(icon, SIZE, SIZE, true) : icon;
        try (OutputStream out = new FileOutputStream(to)) {
            small.compress(Bitmap.CompressFormat.PNG, 100, out);
            version.incrementAndGet();
        } catch (IOException e) {
            Log.w("Dera", "icon not kept", e);
        }
    }

    private static int width(File icon) {
        BitmapFactory.Options o = new BitmapFactory.Options();
        o.inJustDecodeBounds = true;
        if (icon.exists()) BitmapFactory.decodeFile(icon.getPath(), o);
        return Math.max(0, o.outWidth);
    }

    static boolean hasLarge(String host) {
        File f = file(host);
        return f != null && width(f) >= LARGE;
    }

    /** The icon a site offers for the phone's home screen, much finer than the one of the tab. */
    static void fetchLarge(final String host, final String icon) {
        LINE.execute(new Runnable() {
            @Override public void run() {
                try {
                    if (!hasLarge(host)) keepLarge(host, icon);
                } catch (IOException e) {
                    Log.i("Dera", "no large icon for " + host + ": " + e);
                }
            }
        });
    }

    /** For favourites that were never opened. No cookies are sent. */
    static void fetchMissing(final String page) {
        if (!page.startsWith("https://")) return;
        LINE.execute(new Runnable() {
            @Override public void run() {
                String host = Domains.host(page);
                try {
                    if (!hasLarge(host)) keepLarge(host, IconLinks.best(new String(download(page, 1 << 20), StandardCharsets.UTF_8), page));
                } catch (IOException e) {
                    Log.i("Dera", "no icon for " + host + ": " + e);
                }
            }
        });
    }

    private static void keepLarge(String host, String address) throws IOException {
        byte[] bytes = download(address, 1 << 20);
        BitmapFactory.Options o = new BitmapFactory.Options();
        o.inJustDecodeBounds = true;
        BitmapFactory.decodeByteArray(bytes, 0, bytes.length, o);
        if (o.outWidth < 16 || o.outWidth > 2048 || o.outHeight > 2048) return;
        Bitmap icon = BitmapFactory.decodeByteArray(bytes, 0, bytes.length);
        if (icon == null) return;
        if (icon.getWidth() >= LARGE) {
            // some are transparent where they count on a light background
            Bitmap filled = Bitmap.createBitmap(SIZE, SIZE, Bitmap.Config.ARGB_8888);
            Canvas c = new Canvas(filled);
            c.drawColor(Color.WHITE);
            c.drawBitmap(icon, null, new Rect(0, 0, SIZE, SIZE), new Paint(Paint.FILTER_BITMAP_FLAG));
            icon = filled;
        }
        final Bitmap ready = icon;
        final String to = host;
        App.MAIN.post(new Runnable() {
            @Override public void run() {
                keep(to, ready);
                Browser.get().changed();
            }
        });
    }

    /** The start of what is at an address, up to a limit. */
    private static byte[] download(String address, int limit) throws IOException {
        URLConnection c = new URL(address).openConnection();
        if (!(c instanceof HttpsURLConnection)) throw new IOException("not https");
        c.setConnectTimeout(8000);
        c.setReadTimeout(8000);
        c.setRequestProperty("User-Agent", "Mozilla/5.0 (Linux; Android 10; K) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/140.0.0.0 Mobile Safari/537.36");
        try (InputStream in = c.getInputStream()) {
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            byte[] part = new byte[16384];
            for (int n; out.size() < limit && (n = in.read(part)) > 0; ) out.write(part, 0, n);
            return out.toByteArray();
        } finally {
            ((HttpsURLConnection) c).disconnect();
        }
    }

    /** @return the icon as an address an image can show, or "" */
    static String get(String host) {
        File f = file(host);
        if (f == null || !f.exists()) return "";
        try (InputStream in = new FileInputStream(f)) {
            byte[] bytes = new byte[(int) f.length()];
            int at = 0;
            for (int n; at < bytes.length && (n = in.read(bytes, at, bytes.length - at)) > 0; ) at += n;
            return "data:image/png;base64," + Base64.encodeToString(bytes, 0, at, Base64.NO_WRAP);
        } catch (IOException e) {
            return "";
        }
    }

    static String picture(Bitmap b) {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        b.compress(Bitmap.CompressFormat.JPEG, 70, out);
        return "data:image/jpeg;base64," + Base64.encodeToString(out.toByteArray(), Base64.NO_WRAP);
    }

    static void clear() {
        File[] all = folder().listFiles();
        if (all != null) for (File f : all) f.delete();
        version.incrementAndGet();
    }
}
