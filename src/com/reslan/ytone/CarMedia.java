package com.reslan.ytone;

import android.content.ComponentName;
import android.content.Context;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageManager;
import android.media.MediaDescription;
import android.media.browse.MediaBrowser.MediaItem;
import android.net.Uri;
import android.os.Bundle;
import android.os.Process;
import android.service.media.MediaBrowserService;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

/** What Android Auto shows of us while the car moves: a few lists, and its own player with the still of the video. Sound only. */
public final class CarMedia extends MediaBrowserService {
    private static final String ROOT = "root", QUEUE = "queue", FEED = "feed", PAST = "past";
    /** Nobody reads long lists on a drive. */
    private static final int MOST = 30;
    private static CarMedia running;

    static void listen(boolean on) {
        Context c = App.context();
        c.getPackageManager().setComponentEnabledSetting(new ComponentName(c, CarMedia.class),
                on ? PackageManager.COMPONENT_ENABLED_STATE_ENABLED : PackageManager.COMPONENT_ENABLED_STATE_DISABLED, PackageManager.DONT_KILL_APP);
    }

    static boolean open() {
        return running != null;
    }

    static void changed() {
        if (running == null) return;
        running.notifyChildrenChanged(QUEUE);
        running.notifyChildrenChanged(FEED);
        running.notifyChildrenChanged(PAST);
    }

    @Override public void onCreate() {
        super.onCreate();
        running = this;
        Diary.note("Android Auto's player opened");
        PlaybackService.prepare();
        setSessionToken(PlaybackService.session().getSessionToken());
    }

    @Override public void onDestroy() {
        running = null;
        PlaybackService.unprepare();
        super.onDestroy();
    }

    @Override public BrowserRoot onGetRoot(String client, int uid, Bundle hints) {
        // the lists say what somebody watches: for the phone's own parts, Android Auto among them, and for nobody else
        return trusted(client, uid) ? new BrowserRoot(ROOT, null) : null;
    }

    private boolean trusted(String client, int uid) {
        if (uid == Process.SYSTEM_UID || uid == Process.myUid()) return true;
        String[] names = getPackageManager().getPackagesForUid(uid);
        if (names == null) return false;
        for (String n : names) {
            if (!n.equals(client)) continue;
            try {
                return (getPackageManager().getApplicationInfo(n, 0).flags & ApplicationInfo.FLAG_SYSTEM) != 0;
            } catch (PackageManager.NameNotFoundException e) {
                return false;
            }
        }
        return false;
    }

    @Override public void onLoadChildren(String parent, Result<List<MediaItem>> result) {
        List<MediaItem> all = new ArrayList<MediaItem>();
        Set<String> seen = new HashSet<String>();
        try {
            switch (parent) {
                case ROOT:
                    all.add(tab(QUEUE, R.string.tab_queue, "ic_tab_queue"));
                    all.add(tab(FEED, R.string.tab_feed, "ic_tab_feed"));
                    all.add(tab(PAST, R.string.tab_past, "ic_tab_past"));
                    break;
                case QUEUE:
                    if (Watched.any()) add(all, seen, Watched.id(), Watched.title(), Watched.artist());
                    videos(all, seen, Queue.json());
                    break;
                case FEED:
                    videos(all, seen, new JSONArray(App.prefs().getString("feed", "[]")));
                    break;
                case PAST:
                    JSONArray past = new JSONArray(App.prefs().getString("ui.history", "[]"));
                    for (int i = 0; i < past.length(); i++) {
                        JSONObject o = past.getJSONObject(i);
                        Uri u = Uri.parse(o.optString("u"));
                        if ("/watch".equals(u.getPath())) add(all, seen, u.getQueryParameter("v"), o.optString("t").replaceFirst(" - YouTube$", ""), "");
                    }
                    break;
                default:
            }
        } catch (JSONException e) {
            Diary.note("lists for the car: " + e);
        }
        result.sendResult(all);
    }

    private MediaItem tab(String id, int name, String icon) {
        return new MediaItem(new MediaDescription.Builder().setMediaId(id).setTitle(getString(name))
                .setIconUri(Uri.parse("android.resource://" + getPackageName() + "/drawable/" + icon)).build(), MediaItem.FLAG_BROWSABLE);
    }

    private static void videos(List<MediaItem> to, Set<String> seen, JSONArray from) throws JSONException {
        for (int i = 0; i < from.length(); i++) {
            JSONObject o = from.getJSONObject(i);
            add(to, seen, o.optString("i"), o.optString("t"), o.optString("c"));
        }
    }

    private static void add(List<MediaItem> to, Set<String> seen, String id, String title, String by) {
        if (id == null || !id.matches("[\\w-]{11}") || title.isEmpty() || to.size() >= MOST || !seen.add(id)) return;
        to.add(new MediaItem(new MediaDescription.Builder().setMediaId(id).setTitle(title).setSubtitle(by).setIconUri(Stills.of(id)).build(), MediaItem.FLAG_PLAYABLE));
    }

    /** The title of something chosen from the lists, for the player until the page says it itself. */
    static String titleOf(String id) {
        for (String key : new String[] {"queue", "feed"}) {
            try {
                JSONArray all = new JSONArray(App.prefs().getString(key, "[]"));
                for (int i = 0; i < all.length(); i++) if (all.getJSONObject(i).optString("i").equals(id)) return all.getJSONObject(i).optString("t");
            } catch (JSONException e) {
                return "";
            }
        }
        return id.equals(Watched.id()) ? Watched.title() : "";
    }
}
