package com.reslan.ytone;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

/** The videos of YouTube's front page, as shield.js read them. */
final class FrontList {
    static final FrontList NONE = new FrontList(Collections.<Item>emptyList(), "");

    static final class Item {
        final String id, title, channel, about, length;
        /** The addresses of the channel's face and of a large still, and the channel's place on YouTube; "" when they aren't known. */
        final String face, path;
        /** The playlist or mix that begins with it, or "". */
        final String series;
        private final String still;
        /** How much of it was seen, in hundredths. */
        final int seen;
        final boolean live;

        Item(JSONObject o) {
            id = o.optString("i");
            title = o.optString("t");
            channel = o.optString("c");
            about = o.optString("m");
            length = o.optString("d");
            face = secure(o.optString("a"));
            still = secure(o.optString("u"));
            path = o.optString("h").matches("/[^/?#:].*") ? o.optString("h") : "";
            seen = Math.max(0, Math.min(100, o.optInt("p")));
            live = o.optBoolean("l");
            series = o.optString("x").matches("[\\w-]{2,80}") ? o.optString("x") : "";
        }

        private static String secure(String address) {
            return address.matches("https://[\\w.-]+\\.(ytimg\\.com|ggpht\\.com|googleusercontent\\.com)/.*") ? address : "";
        }

        /** Large enough for a phone's whole width. */
        String still() {
            return still.isEmpty() ? "https://i.ytimg.com/vi/" + id + "/hq720.jpg" : still;
        }

        /** Every video has this one. */
        String smallStill() {
            return "https://i.ytimg.com/vi/" + id + "/hqdefault.jpg";
        }
    }

    final List<Item> items;
    /** What it was read from: the same text is the same list. */
    final String text;

    private FrontList(List<Item> items, String text) {
        this.items = items;
        this.text = text;
    }

    static FrontList of(String text) {
        List<Item> all = new ArrayList<Item>();
        try {
            JSONArray a = new JSONArray(text);
            for (int i = 0; i < a.length(); i++) {
                Item x = new Item(a.getJSONObject(i));
                if (x.id.matches("[\\w-]{11}") && !x.title.isEmpty()) all.add(x);
            }
        } catch (JSONException e) {
            return NONE;
        }
        return new FrontList(all, text);
    }

    /**
     * Where to stand in this list after "old" was looked at from its place "first" on.
     * @return -1 when nothing that was in sight, or just before it, is here: another list
     */
    int placeOf(FrontList old, int first) {
        if (first <= 0 || old.items.isEmpty()) return 0;
        Map<String, Integer> here = new HashMap<String, Integer>();
        for (int i = 0; i < items.size(); i++) here.put(items.get(i).id, i);
        for (int i = Math.min(first, old.items.size() - 1); i >= Math.max(0, first - 12); i--) {
            Integer at = here.get(old.items.get(i).id);
            if (at == null) continue;
            int place = at + Math.min(first, old.items.size() - 1) - i;
            return place < items.size() ? place : -1;
        }
        return -1;
    }

    /** Whether most of what this one begins with isn't near the beginning of the other: other videos, rather than the same with more or fewer. */
    boolean isAnother(FrontList old) {
        if (old.items.isEmpty()) return false;
        Set<String> before = new HashSet<String>();
        for (int i = 0; i < old.items.size() && i < 24; i++) before.add(old.items.get(i).id);
        int same = 0, some = Math.min(12, items.size());
        for (int i = 0; i < some; i++) if (before.contains(items.get(i).id)) same++;
        return same * 2 < some;
    }

    /** Those of another list after these, without what is here already. */
    FrontList followedBy(FrontList next) {
        List<Item> all = new ArrayList<Item>(items);
        Set<String> here = new HashSet<String>();
        for (Item x : items) here.add(x.id);
        for (Item x : next.items) if (here.add(x.id)) all.add(x);
        return new FrontList(all, text + next.text);
    }

    /** The beginning, for the next start of the app. */
    static String beginning(String text, int most) {
        try {
            JSONArray a = new JSONArray(text), b = new JSONArray();
            for (int i = 0; i < a.length() && i < most; i++) b.put(a.get(i));
            return b.toString();
        } catch (JSONException e) {
            return "[]";
        }
    }
}
