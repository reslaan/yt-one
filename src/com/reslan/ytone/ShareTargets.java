package com.reslan.ytone;

import android.content.ComponentName;
import android.content.Intent;
import android.content.pm.ActivityInfo;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.drawable.Drawable;
import android.util.Base64;
import java.io.ByteArrayOutputStream;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

/** The apps a link can be sent to, those the user sends to most first. */
final class ShareTargets {
    interface Answer {
        /** @param apps [{c: which, n: its name, p: its picture}] */
        void targets(String apps);
    }

    private static final int MOST = 7, SIZE = 132;
    /** Until the user has sent something: where most people send videos. */
    private static final List<String> USUAL = Arrays.asList("com.whatsapp", "com.whatsapp.w4b", "org.telegram.messenger", "com.snapchat.android",
            "com.google.android.apps.messaging", "com.samsung.android.messaging", "com.instagram.android", "com.twitter.android",
            "com.facebook.orca", "com.google.android.gm");
    private static final ExecutorService LINE = Executors.newSingleThreadExecutor();
    /** Only used on LINE. */
    private static final Map<String, String> PICTURES = new HashMap<String, String>();

    private ShareTargets() {}

    static Intent link(String address, String title) {
        Intent i = new Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, address);
        if (!title.isEmpty()) i.putExtra(Intent.EXTRA_TITLE, title).putExtra(Intent.EXTRA_SUBJECT, title);
        return i;
    }

    /** Drawing the pictures takes a moment, so the answer comes later, on the main thread. */
    static void ask(final Answer answer) {
        LINE.execute(new Runnable() {
            @Override public void run() {
                final String apps = find().toString();
                App.MAIN.post(new Runnable() {
                    @Override public void run() {
                        answer.targets(apps);
                    }
                });
            }
        });
    }

    static void used(String target) {
        try {
            JSONObject uses = uses();
            uses.put(target, uses.optInt(target) + 1);
            App.prefs().edit().putString("sharedTo", uses.toString()).apply();
        } catch (JSONException e) {
            throw new IllegalStateException(e);
        }
    }

    private static JSONObject uses() {
        try {
            return new JSONObject(App.prefs().getString("sharedTo", "{}"));
        } catch (JSONException e) {
            return new JSONObject();
        }
    }

    private static JSONArray find() {
        final PackageManager pm = App.context().getPackageManager();
        final JSONObject uses = uses();
        List<ResolveInfo> all = new ArrayList<ResolveInfo>();
        Set<String> packages = new HashSet<String>();
        for (ResolveInfo r : pm.queryIntentActivities(link("https://youtu.be/", ""), 0)) {
            ActivityInfo a = r.activityInfo;
            // some apps offer several ways in; the first is their main one
            if (a.exported && a.permission == null && !a.packageName.equals(App.context().getPackageName()) && packages.add(a.packageName)) all.add(r);
        }
        Collections.sort(all, new Comparator<ResolveInfo>() {
            @Override public int compare(ResolveInfo a, ResolveInfo b) {
                int byUse = uses.optInt(name(b)) - uses.optInt(name(a));
                return byUse != 0 ? byUse : place(a) - place(b);
            }
        });
        JSONArray out = new JSONArray();
        try {
            for (ResolveInfo r : all.subList(0, Math.min(MOST, all.size()))) {
                out.put(new JSONObject().put("c", name(r)).put("n", r.loadLabel(pm).toString()).put("p", picture(r, pm)));
            }
        } catch (JSONException e) {
            throw new IllegalStateException(e);
        }
        return out;
    }

    private static int place(ResolveInfo r) {
        int at = USUAL.indexOf(r.activityInfo.packageName);
        return at < 0 ? USUAL.size() : at;
    }

    private static String name(ResolveInfo r) {
        return new ComponentName(r.activityInfo.packageName, r.activityInfo.name).flattenToString();
    }

    private static String picture(ResolveInfo r, PackageManager pm) {
        String known = PICTURES.get(name(r));
        if (known != null) return known;
        Drawable d = r.loadIcon(pm);
        Bitmap b = Bitmap.createBitmap(SIZE, SIZE, Bitmap.Config.ARGB_8888);
        d.setBounds(0, 0, SIZE, SIZE);
        d.draw(new Canvas(b));
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        b.compress(Bitmap.CompressFormat.PNG, 100, out);
        b.recycle();
        String made = "data:image/png;base64," + Base64.encodeToString(out.toByteArray(), Base64.NO_WRAP);
        PICTURES.put(name(r), made);
        return made;
    }
}
