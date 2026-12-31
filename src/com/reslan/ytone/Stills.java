package com.reslan.ytone;

import android.content.ContentProvider;
import android.content.ContentValues;
import android.content.Context;
import android.database.Cursor;
import android.net.Uri;
import android.os.ParcelFileDescriptor;
import java.io.File;
import java.io.FileNotFoundException;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.Arrays;
import java.util.Comparator;
import java.util.HashMap;
import java.util.Map;

/** The still of a video by its number: content://com.reslan.ytone.stills/number. Reads only, and nothing but these. */
public final class Stills extends ContentProvider {
    private static final int MOST = 500;

    static Uri of(String video) {
        return Uri.parse("content://com.reslan.ytone.stills/" + video);
    }

    @Override public ParcelFileDescriptor openFile(Uri uri, String mode) throws FileNotFoundException {
        String id = uri.getLastPathSegment();
        if (id == null || !id.matches("[\\w-]{11}") || !"r".equals(mode)) throw new FileNotFoundException();
        try {
            return ParcelFileDescriptor.open(file(getContext(), id), ParcelFileDescriptor.MODE_READ_ONLY);
        } catch (IOException e) {
            throw new FileNotFoundException(e.toString());
        }
    }

    /** Fetched when it isn't here yet. Not for the main thread. */
    static File file(Context c, String id) throws IOException {
        File dir = new File(c.getCacheDir(), "stills"), f = new File(dir, id + ".jpg");
        if (f.exists()) return f;
        dir.mkdirs();
        tidy(dir);
        fetch("https://i.ytimg.com/vi/" + id + "/hqdefault.jpg", f);
        return f;
    }

    /** Any picture of YouTube by its address. Not for the main thread. */
    static File picture(Context c, String address) throws IOException {
        String small = "https://i.ytimg.com/vi/";
        if (address.startsWith(small) && address.endsWith("/hqdefault.jpg")) return file(c, address.substring(small.length(), address.length() - "/hqdefault.jpg".length()));
        // what follows the question mark is the same picture, signed anew every day
        int end = address.indexOf('?');
        String plain = end < 0 ? address : address.substring(0, end);
        File dir = new File(c.getCacheDir(), "stills"), f = new File(dir, "p" + Long.toHexString(hash(plain)) + ".jpg");
        if (f.exists()) return f;
        dir.mkdirs();
        tidy(dir);
        fetch(address, f);
        return f;
    }

    private static long hash(String s) {
        long h = 1125899906842597L;
        for (int i = 0; i < s.length(); i++) h = 31 * h + s.charAt(i);
        return h;
    }

    private static void fetch(String address, File to) throws IOException {
        HttpURLConnection c = (HttpURLConnection) new URL(address).openConnection();
        c.setConnectTimeout(8000);
        c.setReadTimeout(8000);
        // two may ask for the same one, and half a picture must never be found
        File part = File.createTempFile("part", null, to.getParentFile());
        try (InputStream in = c.getInputStream(); OutputStream out = new FileOutputStream(part)) {
            byte[] b = new byte[16384];
            for (int n; (n = in.read(b)) > 0; ) out.write(b, 0, n);
        }
        if (!part.renameTo(to)) throw new IOException("not kept");
    }

    private static synchronized void tidy(File dir) {
        File[] all = dir.listFiles();
        if (all == null || all.length < MOST) return;
        // the older half, by when they came
        final Map<File, Long> at = new HashMap<File, Long>();
        for (File f : all) at.put(f, f.lastModified());
        Arrays.sort(all, new Comparator<File>() {
            @Override public int compare(File a, File b) {
                return at.get(a).compareTo(at.get(b));
            }
        });
        for (int i = 0; i < all.length / 2; i++) all[i].delete();
    }

    @Override public boolean onCreate() { return true; }

    @Override public String getType(Uri uri) { return "image/jpeg"; }

    @Override public Cursor query(Uri uri, String[] columns, String where, String[] with, String order) { return null; }

    @Override public Uri insert(Uri uri, ContentValues values) { return null; }

    @Override public int delete(Uri uri, String where, String[] with) { return 0; }

    @Override public int update(Uri uri, ContentValues values, String where, String[] with) { return 0; }
}
