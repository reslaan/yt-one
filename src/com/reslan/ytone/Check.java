package com.reslan.ytone;

import android.app.ActivityManager;
import android.app.NotificationManager;
import android.os.SystemClock;
import android.webkit.ValueCallback;
import android.webkit.WebView;
import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

/**
 * The app tries itself on the real YouTube: it opens the front page, looks for something, plays a video and asks each page what
 * works there. Nothing of what the user had open is changed but the small video, which is closed.
 */
final class Check {
    interface Told {
        /** @param state {"on": still going, "rows": [{"g": group, "k": what, "ok": 1 yes, 0 no, -1 can't be told, "d": more}]} */
        void checked(String state);
    }

    private static final long EVERY = 400;
    private static final String WORDS = "nature";

    private final Browser browser = Browser.get();
    private final Told told;
    private final JSONArray rows = new JSONArray();
    private final JSONObject pages = new JSONObject();
    private boolean on = true;
    private Tab list, video;
    private long began;
    private String first = "";

    Check(Told told) {
        this.told = told;
    }

    /** Something that is waited for. */
    private abstract static class Wait {
        abstract boolean there();
        abstract void then(boolean came);
    }

    void stop() {
        if (!on) return;
        on = false;
        browser.checking = false;
        if (video != null) browser.close(video);
        if (list != null) browser.close(list);
        tell();
    }

    boolean on() {
        return on;
    }

    /** For the clipboard: everything, with what the pages are made of. No titles, and nothing of the account. */
    String report() {
        try {
            return new JSONObject().put("app", App.context().getPackageManager().getPackageInfo(App.context().getPackageName(), 0).versionName)
                    .put("set", new JSONObject().put("qWifi", Settings.quality("qWifi")).put("qData", Settings.quality("qData")).put("phoneFront", Settings.phoneFront()).put("voices", Settings.voiceOnly()))
                    .put("diary", tail(Diary.read(), 4000)).put("phone", android.os.Build.MODEL + ", Android " + android.os.Build.VERSION.RELEASE).put("rows", rows).put("pages", pages).toString();
        } catch (JSONException | android.content.pm.PackageManager.NameNotFoundException e) {
            throw new IllegalStateException(e);
        }
    }

    private static String tail(String s, int most) {
        return s.length() <= most ? s : s.substring(s.length() - most);
    }

    private void row(String group, String what, int ok, String more) {
        try {
            rows.put(new JSONObject().put("g", group).put("k", what).put("ok", ok).put("d", more));
        } catch (JSONException e) {
            throw new IllegalStateException(e);
        }
        tell();
    }

    private void tell() {
        try {
            told.checked(new JSONObject().put("on", on).put("rows", rows).toString());
        } catch (JSONException e) {
            throw new IllegalStateException(e);
        }
    }

    private void until(final long most, final Wait w) {
        final long till = SystemClock.elapsedRealtime() + most;
        App.MAIN.postDelayed(new Runnable() {
            @Override public void run() {
                if (!on) return;
                boolean there = w.there();
                if (there || SystemClock.elapsedRealtime() > till) w.then(there);
                else App.MAIN.postDelayed(this, EVERY);
            }
        }, EVERY);
    }

    private interface Said {
        void said(JSONObject o);
    }

    /** What the page says of itself; an empty answer when it says nothing. */
    private void probe(Tab t, final String name, final Said to) {
        if (t.view == null) {
            to.said(new JSONObject());
            return;
        }
        t.view.evaluateJavascript("window.__deraCmd?__deraCmd('probe'):null", new ValueCallback<String>() {
            @Override public void onReceiveValue(String s) {
                if (!on) return;
                JSONObject o;
                try {
                    o = s == null || s.equals("null") ? new JSONObject() : new JSONObject(s);
                    pages.put(name, o);
                } catch (JSONException e) {
                    o = new JSONObject();
                }
                to.said(o);
            }
        });
    }

    private static int yes(boolean b) {
        return b ? 1 : 0;
    }

    private static String ms(long since) {
        return seconds(SystemClock.elapsedRealtime() - since);
    }

    private static String seconds(long ms) {
        return String.format(java.util.Locale.US, "%.1f s", ms / 1000f);
    }

    /* ---------- the steps ---------- */

    void begin(boolean canFloat) {
        phone(canFloat);
        if (!Net.online) {
            finish();
            return;
        }
        browser.mediaCommand("pause");
        browser.shrink();
        browser.closeMini();
        browser.checking = true;
        began = SystemClock.elapsedRealtime();
        browser.openOver(Browser.TUBE);
        list = browser.active;
        until(20_000, new Wait() {
            @Override boolean there() { return list.loadedAt > 0 && (strange() || list.read.contains("/")); }
            @Override void then(final boolean came) {
                // reading the list takes longer than opening its page
                final String took = list.loadedAt == 0 ? "" : seconds(list.loadedAt - began);
                probe(list, "front", new Said() {
                    @Override public void said(JSONObject o) {
                        front(came, took, o);
                    }
                });
            }
        });
    }

    private void phone(boolean canFloat) {
        row("phone", "net", yes(Net.online), Net.online ? Net.wifi ? "Wi-Fi" : "4G/5G" : "");
        android.content.pm.PackageInfo web = WebView.getCurrentWebViewPackage();
        row("phone", "web", yes(web != null), web == null ? "" : web.versionName);
        NotificationManager n = App.context().getSystemService(NotificationManager.class);
        row("phone", "notes", yes(n.areNotificationsEnabled()), "");
        row("phone", "float", yes(canFloat), "");
        ActivityManager.MemoryInfo m = new ActivityManager.MemoryInfo();
        App.context().getSystemService(ActivityManager.class).getMemoryInfo(m);
        int live = 0;
        for (Tab t : browser.tabs) if (t.view != null) live++;
        row("phone", "memory", yes(!m.lowMemory), String.format(java.util.Locale.US, "%.1f / %.1f GB, %d", m.availMem / 1e9, m.totalMem / 1e9, live));
    }

    /** Who isn't signed in sees YouTube's own page, and there is no list to read. */
    private boolean strange() {
        return list.stranger && !browser.carLook();
    }

    private void front(boolean came, String took, JSONObject o) {
        boolean opened = list.trouble.isEmpty() && o.has("path");
        row("lists", "open", yes(opened), took);
        int videos = o.optInt("videos"), read = list.lists.containsKey("/") ? list.lists.get("/").items.size() : 0;
        // someone who isn't signed in gets an empty front page
        boolean empty = opened && videos == 0;
        row("lists", "read", empty || strange() ? -1 : yes(came && read >= 4), String.valueOf(read));
        row("lists", "names", empty ? -1 : yes(o.optInt("names") * 2 > videos), "");
        row("lists", "chips", empty || o.optInt("chips") == 0 ? -1 : 1, String.valueOf(o.optInt("chips")));
        row("lists", "ads", opened ? yes(o.optInt("ads") == 0) : -1, "");
        row("lists", "frame", opened ? yes(o.optInt("bar") + o.optInt("nag") == 0) : -1, "");
        first = o.optString("first");
        next("feed/subscriptions", new Runnable() {
            @Override public void run() {
                probe(list, "subs", new Said() {
                    @Override public void said(JSONObject o) {
                        // they are empty for someone who isn't signed in
                        int there = o.optInt("videos"), read = list.lists.containsKey("/feed/subscriptions") ? list.lists.get("/feed/subscriptions").items.size() : 0;
                        row("lists", "subs", there == 0 || strange() ? -1 : yes(read > 0), String.valueOf(read));
                        search();
                    }
                });
            }
        });
    }

    private void search() {
        next("results?search_query=" + WORDS, new Runnable() {
            @Override public void run() {
                probe(list, "search", new Said() {
                    @Override public void said(JSONObject o) {
                        row("lists", "search", yes(o.optInt("titles") >= 3), String.valueOf(o.optInt("ids")));
                        if (first.isEmpty()) first = o.optString("first");
                        play();
                    }
                });
            }
        });
    }

    /** Another list on the same page, and some time for it to fill. */
    private void next(final String path, final Runnable then) {
        began = SystemClock.elapsedRealtime();
        browser.load(list, Browser.TUBE + path);
        until(20_000, new Wait() {
            private long since;

            @Override boolean there() {
                if (list.beganAt < began || list.loadedAt == 0) return false;
                if (since == 0) since = SystemClock.elapsedRealtime();
                long by = SystemClock.elapsedRealtime() - since;
                return by > 3000 && list.read.contains("/" + path) || by > (path.startsWith("feed") ? 9000 : 3000);
            }

            @Override void then(boolean came) {
                then.run();
            }
        });
    }

    private void play() {
        // what was seen last changes the account's history the least
        final String id = Watched.any() ? Watched.id() : first;
        if (id.isEmpty()) {
            row("video", "play", 0, "");
            finish();
            return;
        }
        began = SystemClock.elapsedRealtime();
        browser.openVideo(list, Browser.TUBE + "watch?v=" + id, "", "");
        video = browser.active == list ? null : browser.active;
        if (video == null) {
            row("video", "play", 0, "");
            finish();
            return;
        }
        until(20_000, new Wait() {
            @Override boolean there() { return video.playing; }
            @Override void then(boolean came) {
                row("video", "play", yes(came), ms(began));
                if (!came) {
                    probe(video, "video", new Said() {
                        @Override public void said(JSONObject o) {
                            finish();
                        }
                    });
                    return;
                }
                App.MAIN.postDelayed(new Runnable() {
                    @Override public void run() {
                        if (on) playing();
                    }
                }, 5000);
            }
        });
    }

    private void playing() {
        probe(video, "video", new Said() {
            @Override public void said(JSONObject o) {
                row("video", "ads", yes(o.optInt("ads") == 0), "");
                row("video", "title", yes(o.optBoolean("named")), "");
                JSONArray levels = o.optJSONArray("quality");
                row("video", "quality", yes(levels != null && levels.length() > 0 && o.optInt("height") > 0), o.optInt("height") + "p" + (levels == null || levels.length() == 0 ? "" : " / " + levels.optString(0)));
                row("video", "share", yes(o.optInt("share") > 0), "");
                row("video", "next", yes(o.optBoolean("next")), "");
                final double at = o.optDouble("at"), length = o.optDouble("length");
                if (!(length > 60)) {
                    row("video", "seek", -1, "");
                    pause();
                    return;
                }
                // to where it wouldn't have come by itself
                final double to = at + 40 < length ? at + 30 : Math.max(5, at - 30);
                browser.command(video, "seek", to);
                App.MAIN.postDelayed(new Runnable() {
                    @Override public void run() {
                        if (!on) return;
                        probe(video, "later", new Said() {
                            @Override public void said(JSONObject o) {
                                double now = o.optDouble("at");
                                row("video", "seek", yes(now > to - 3 && now < to + 12), "");
                                pause();
                            }
                        });
                    }
                }, 3500);
            }
        });
    }

    private void pause() {
        browser.command(video, "pause", null);
        until(4000, new Wait() {
            @Override boolean there() { return !video.playing; }
            @Override void then(boolean came) {
                row("video", "pause", yes(came), "");
                trials();
            }
        });
    }

    /* Opening a video loads YouTube anew. What would be quicker is tried with videos that were seen before, so nothing new is in the account's history. */

    private void trials() {
        JSONArray seen = Watched.seen();
        String now = Watched.id();
        final java.util.List<String> ids = new java.util.ArrayList<String>();
        for (int i = seen.length() - 1; i >= 0 && ids.size() < 2; i--) {
            String id = seen.optString(i);
            if (id.matches("[\\w-]{11}") && !id.equals(now)) ids.add(id);
        }
        if (ids.size() < 2) {
            finish();
            return;
        }
        attempt("link", ids.get(0), new Runnable() {
            @Override public void run() {
                attempt("state", ids.get(1), new Runnable() {
                    @Override public void run() {
                        row("video", "faster", best.isEmpty() ? -1 : 1, best);
                        finish();
                    }
                });
            }
        });
    }

    private String best = "";

    private void attempt(final String way, final String id, final Runnable then) {
        browser.command(video, "pause", null);
        until(2500, new Wait() {
            @Override boolean there() { return !video.playing; }
            @Override void then(boolean silent) {
                if (!silent) {
                    then.run();
                    return;
                }
                began = SystemClock.elapsedRealtime();
                browser.command(video, "trial", way + " " + id);
                until(8000, new Wait() {
                    @Override boolean there() { return video.playing; }
                    @Override void then(final boolean came) {
                        final String took = ms(began);
                        probe(video, "trial-" + way, new Said() {
                            @Override public void said(JSONObject o) {
                                // the page forgets that it was asked when it was loaded anew
                                boolean same = o.optString("trial").equals(way + " " + id), right = o.optString("now").equals(id);
                                try {
                                    o.remove("tags");
                                    o.put("took", took).put("came", came).put("same", same).put("right", right);
                                } catch (JSONException e) {
                                    throw new IllegalStateException(e);
                                }
                                if (came && same && right && (best.isEmpty() || took.compareTo(best) < 0)) best = took;
                                then.run();
                            }
                        });
                    }
                });
            }
        });
    }

    private void finish() {
        Diary.note("checked itself: " + rows.toString());
        stop();
    }
}
