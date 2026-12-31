package com.reslan.ytone;

import java.util.ArrayList;
import java.util.List;
import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

/** The videos the user wants next, before anything YouTube would choose. Kept in the settings. Changed on the main thread only. */
final class Queue {
    private static final int MOST = 200;
    /** Each is {"i": its number, "t": its title}. */
    private static final List<JSONObject> all = new ArrayList<JSONObject>();
    /** For the page bridge, which asks from other threads. */
    static volatile boolean waiting;

    private Queue() {}

    static void start() {
        set(App.prefs().getString("queue", "[]"));
    }

    /** @param json the whole list, in its new order */
    static void set(String json) {
        try {
            JSONArray list = new JSONArray(json);
            all.clear();
            for (int i = 0; i < list.length(); i++) put(list.getJSONObject(i), false);
        } catch (JSONException e) {
            all.clear();
        }
        keep();
    }

    static void add(String json, boolean first) throws JSONException {
        put(new JSONObject(json), first);
        keep();
    }

    private static void put(JSONObject o, boolean first) throws JSONException {
        String id = o.optString("i");
        if (!id.matches("[\\w-]{11}")) return;
        // chosen again it only changes its place
        take(id);
        if (all.size() >= MOST) return;
        all.add(first ? 0 : all.size(), new JSONObject().put("i", id).put("t", o.optString("t")));
    }

    private static boolean take(String id) {
        for (int i = 0; i < all.size(); i++) {
            if (!all.get(i).optString("i").equals(id)) continue;
            all.remove(i);
            return true;
        }
        return false;
    }

    static void remove(String id) {
        if (take(id)) keep();
    }

    /** The number of the next one, which leaves the list; null when there is none. */
    static String next() {
        if (all.isEmpty()) return null;
        String id = all.remove(0).optString("i");
        keep();
        return id;
    }

    private static void keep() {
        waiting = !all.isEmpty();
        App.prefs().edit().putString("queue", json().toString()).apply();
    }

    static JSONArray json() {
        return new JSONArray(all);
    }
}
