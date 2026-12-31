package com.reslan.ytone;

import android.content.SharedPreferences;
import android.net.Uri;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashSet;
import java.util.Set;
import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

/** The video that was watched last and where it was left, and the ones that were seen to their end. Changed on the main thread only. */
final class Watched {
    /** In milliseconds: less than this isn't worth going back to, and this close to the end it is over. */
    private static final long WORTH = 10_000, END = 15_000;
    private static final int MOST_SEEN = 400;

    private static String id = "", url = "", title = "", artist = "";
    private static long place, duration;
    private static final Set<String> seen = new LinkedHashSet<String>();
    /** For the page bridge, which asks from other threads. */
    private static volatile JSONArray seenNow = new JSONArray();

    private Watched() {}

    static void start() {
        SharedPreferences p = App.prefs();
        try {
            JSONObject o = new JSONObject(p.getString("last", "{}"));
            id = o.optString("id");
            url = o.optString("url");
            title = o.optString("title");
            artist = o.optString("artist");
            place = o.optLong("place");
            duration = o.optLong("duration");
        } catch (JSONException e) {
            id = "";
        }
        String all = p.getString("seen", "");
        if (!all.isEmpty()) seen.addAll(Arrays.asList(all.split(",")));
        seenNow = new JSONArray(seen);
    }

    /** @return whether the video counts as seen from now on, and didn't before */
    static boolean note(String video, String address, String name, String by, long at, long length) {
        if (!video.matches("[\\w-]{11}") || length <= 0) return false;
        if (length - at < END) {
            if (video.equals(id)) forgetLast();
        } else if (at >= WORTH || video.equals(id)) {
            id = video;
            url = addressOf(video, address);
            title = name;
            artist = by;
            place = at;
            duration = length;
            write();
        }
        if (at < length * .8 || seen.contains(video)) return false;
        seen.add(video);
        if (seen.size() > MOST_SEEN) seen.remove(seen.iterator().next());
        seenNow = new JSONArray(seen);
        App.prefs().edit().putString("seen", String.join(",", seen)).apply();
        return true;
    }

    /** With its playlist, when the page is still at this video: it can be a step behind or ahead of the player. */
    private static String addressOf(String video, String page) {
        Uri u = Uri.parse(page);
        String list = u.isHierarchical() && video.equals(u.getQueryParameter("v")) ? u.getQueryParameter("list") : null;
        return Browser.TUBE + "watch?v=" + video + (list == null ? "" : "&list=" + Uri.encode(list));
    }

    private static void write() {
        try {
            App.prefs().edit().putString("last", new JSONObject().put("id", id).put("url", url).put("title", title).put("artist", artist)
                    .put("place", place).put("duration", duration).toString()).apply();
        } catch (JSONException e) {
            throw new IllegalStateException(e);
        }
    }

    private static void forgetLast() {
        id = url = title = artist = "";
        place = duration = 0;
        App.prefs().edit().remove("last").apply();
    }

    static void forget() {
        forgetLast();
        seen.clear();
        seenNow = new JSONArray();
        App.prefs().edit().remove("seen").apply();
    }

    static boolean any() {
        return !id.isEmpty() && place >= WORTH;
    }

    static String id() { return id; }

    static String url() { return url; }

    static String title() { return title; }

    static String artist() { return artist; }

    static long place() { return place; }

    static JSONArray seen() { return seenNow; }

    /** For the interface; null when there is nothing to go on with. */
    static JSONObject last() throws JSONException {
        return any() ? new JSONObject().put("url", url).put("title", title).put("at", place / 1000).put("length", duration / 1000) : null;
    }
}
