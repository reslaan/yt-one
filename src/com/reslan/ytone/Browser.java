package com.reslan.ytone;

import android.annotation.SuppressLint;
import android.app.ActivityManager;
import android.app.DownloadManager;
import android.content.ActivityNotFoundException;
import android.content.Context;
import android.content.Intent;
import android.content.MutableContextWrapper;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.net.Uri;
import android.net.http.SslError;
import android.os.Build;
import android.os.Bundle;
import android.os.Environment;
import android.os.Handler;
import android.os.Looper;
import android.os.Message;
import android.os.SystemClock;
import android.util.DisplayMetrics;
import android.util.Log;
import android.view.View;
import android.view.ViewGroup;
import android.webkit.CookieManager;
import android.webkit.DownloadListener;
import android.webkit.GeolocationPermissions;
import android.webkit.PermissionRequest;
import android.webkit.RenderProcessGoneDetail;
import android.webkit.ServiceWorkerClient;
import android.webkit.ServiceWorkerController;
import android.webkit.SslErrorHandler;
import android.webkit.URLUtil;
import android.webkit.ValueCallback;
import android.webkit.WebChromeClient;
import android.webkit.WebIconDatabase;
import android.webkit.WebResourceError;
import android.webkit.WebResourceRequest;
import android.webkit.WebResourceResponse;
import android.webkit.WebSettings;
import android.webkit.WebStorage;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.webkit.WebViewRenderProcess;
import android.webkit.WebViewRenderProcessClient;
import com.reslan.ytone.filter.Domains;
import java.io.ByteArrayInputStream;
import java.net.URISyntaxException;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

/** The tabs and their pages. Lives as long as the app does, so sound goes on when the screen that showed it is gone. Main thread only. */
final class Browser {
    /** The screen showing the browser right now. */
    interface Host {
        Context context();
        boolean inCar();
        /** @param mini the page of the video that goes on small over it, or null */
        void showPage(PageView view, PageView mini);
        /** Puts a page under the one that is shown. */
        void showBehind(PageView view);
        /** Whether a page is on its way between large and small. */
        boolean moving();
        void changed();
        void field(String type);
        void enterFullscreen(View view, WebChromeClient.CustomViewCallback done);
        void leaveFullscreen();
        void say(String messageKey);
        void longPressed(String link, String image);
        void share(String address, String title);
        void hideFloating();
        /** Opens a menu over the video: "quality", "more" or "model". */
        void deck(String what);
        void found(int current, int count);
        void ask(String site, String what, Question question);
        boolean pickFiles(ValueCallback<Uri[]> result, WebChromeClient.FileChooserParams params);
    }

    /** A site wants the camera, the microphone or the location. */
    interface Question {
        void answer(boolean yes);
    }

    static final String TUBE = "https://m.youtube.com/";
    private static final int LIVE_PAGES = 3;
    /** For how long a page is kept that nobody sees. Its list stays, and the page comes back under it. */
    private static final long UNSEEN = 10 * 60 * 1000;
    private static final Browser INSTANCE = new Browser();

    final List<Tab> tabs = new ArrayList<Tab>();
    Tab active;
    /** Small pictures of the pages by tab, as addresses. The interface reads them from its own thread. */
    final ConcurrentHashMap<Integer, String> shots = new ConcurrentHashMap<Integer, String>();
    /** Read by the page bridge from WebView's threads. */
    volatile boolean ownKeyboard;
    private Host host;
    /** Whether the last screen was the car's. */
    volatile boolean lastInCar;
    /** Whether anyone is looking at the host. Read by the page bridge too. */
    volatile boolean shown;
    /** In the small floating window. */
    private volatile boolean small;
    private long hiddenAt, awayFor;
    private final Set<String> httpOnly = new HashSet<String>();
    private String script;
    private boolean startScripts = true;
    private volatile Tab mediaTab;
    /** A video of YouTube made small, over the rest of its app; null when there is none. Read by the page bridge too. */
    volatile Tab mini;

    private Browser() {}

    static Browser get() {
        return INSTANCE;
    }

    /* ---------- screens ---------- */

    void attach(Host next) {
        boolean first = tabs.isEmpty();
        if (host != null && host != next) host.leaveFullscreen();
        if (mini != null && host != next) {
            // another screen begins with the video itself
            command(mini, "alone", false);
            active = mini;
            mini = null;
        }
        host = next;
        lastInCar = next.inCar();
        App.MAIN.removeCallbacks(watchMemory);
        App.MAIN.postDelayed(watchMemory, MEMORY_EVERY);
        if (!shown) awayFor = SystemClock.elapsedRealtime() - hiddenAt;
        setShown(true);
        if (first) restore();
        if (first && Settings.tube() && active.isHome()) {
            active.url = TUBE;
            active.site = Domains.host(TUBE);
            active.place = "/";
        }
        for (Tab t : tabs) {
            command(t, "car", carLook());
            command(t, "front", wantsFront(t));
        }
        ownKeyboard = "on".equals(Settings.keyboard()) || "auto".equals(Settings.keyboard()) && next.inCar();
        for (Tab t : tabs) if (t.view != null) command(t, "keyboard", ownKeyboard);
        activate(active);
    }

    /** Nobody is looking any more: sound stays, everything else rests. */
    void hide(Host old) {
        if (host != old) return;
        if (shown) hiddenAt = SystemClock.elapsedRealtime();
        setShown(false);
        for (Tab t : tabs) {
            // a paused video stays ready for the play button of the steering wheel
            if (t.view != null && t != mediaTab && t != mini) sleep(t);
        }
        save();
    }

    /** The screen is gone for good; its pages wait for the next one. */
    void detach(Host old) {
        if (host != old) return;
        hide(old);
        old.leaveFullscreen();
        host = null;
        for (Tab t : tabs) {
            if (t.view == null) continue;
            removeFromParent(t.view);
            t.view.moveTo(App.context());
            t.view.stayVisible();
        }
    }

    private void setShown(boolean now) {
        shown = now;
        tellReach();
    }

    void setSmall(boolean now) {
        small = now;
        tellReach();
    }

    /** Nobody can touch the page: it is out of sight, or in the small window. */
    boolean outOfReach(Tab t) {
        return !shown || small || t == mini;
    }

    private void tellReach() {
        for (Tab t : tabs) if (t.view != null) command(t, "away", outOfReach(t));
        App.MAIN.removeCallbacks(onlyHeard);
        if (shown || small) {
            heardOnly = false;
            qualityChanged();
        } else {
            App.MAIN.postDelayed(onlyHeard, HEARD_AFTER);
        }
    }

    /* ---------- quality ---------- */

    private static final long HEARD_AFTER = 20 * 1000;
    /** Out of sight for longer than a look at another app. */
    private volatile boolean heardOnly;
    private String toldQuality = "";
    private final Runnable onlyHeard = new Runnable() {
        @Override public void run() {
            heardOnly = true;
            qualityChanged();
        }
    };

    /** The best a video may have now. Also read by the page bridge. */
    String quality() {
        if (soundOnly || heardOnly && !Net.wifi && Settings.thrift()) return "tiny";
        return Settings.quality(qualityFor());
    }

    /** The setting that counts now: the car's, the one for Wi-Fi or the one for the phone's data. */
    String qualityFor() {
        return lastInCar && shown ? "qCar" : Net.wifi ? "qWifi" : "qData";
    }

    void qualityChanged() {
        String now = quality();
        if (now.equals(toldQuality)) return;
        toldQuality = now;
        for (Tab t : tabs) command(t, "quality", now);
    }

    /** Videos are listened to: no picture, and the least of it is loaded. Until it is turned off, or the app is started again. */
    volatile boolean soundOnly;

    void setSoundOnly(boolean on) {
        soundOnly = on;
        for (Tab t : tabs) command(t, "soundOnly", on);
        qualityChanged();
        changed();
    }

    /** The sound that is waiting in a player already came with its music, so the page starts again, at the same place. */
    void setVoiceOnly(boolean on) {
        App.prefs().edit().putBoolean("voiceOnly", on).apply();
        if (on) Voices.ready();
        for (Tab t : tabs) {
            if (t.view == null || !isTube(t)) continue;
            // the lists have no sound, and stay as they are
            if (!isVideo(t) && !t.playing) {
                command(t, "voiceOnly", on);
                continue;
            }
            if (isVideo(t) && !t.video.isEmpty() && t.url.contains(t.video)) t.goOnAt(t.video, t.placeAt);
            t.view.reload();
        }
        if (on && host != null) host.say("voiceStarts");
        changed();
    }

    /** One of the app's buttons over the video. */
    void deck(Tab t, String what) {
        if (t != active || host == null || !shown) return;
        if (what.equals("small")) shrink();
        else if (what.equals("next")) mediaCommand("next");
        else if (what.equals("voice") && VoiceModel.ready()) setVoiceOnly(!Settings.voiceOnly());
        else host.deck(what.equals("voice") ? "model" : what);
    }

    /** From the next piece of sound on; what is waiting to be played stays as it is. */
    void setVoiceStrong(boolean on) {
        App.prefs().edit().putBoolean("voiceStrong", on).apply();
        changed();
    }

    /** The phone doesn't keep up with the better network, and goes on with the quick one for a while. */
    void voiceTired() {
        if (host != null) host.say("voiceTired");
    }

    void voiceless(Tab t) {
        if (host != null && Settings.voiceOnly()) host.say("voiceless");
    }

    /* ---------- the videos the user put next ---------- */

    /** Whether the app draws the lists of this page itself. Any thread. */
    boolean wantsFront(Tab t) {
        return !t.plain && (carLook() ? Settings.carFront() : Settings.phoneFront() && signedIn());
    }

    private static final java.util.regex.Pattern ACCOUNT = java.util.regex.Pattern.compile("(^|;\\s*)(SID|SAPISID|LOGIN_INFO|__Secure-[13]P(API)?SID)=[^;\\s]");

    /** Whether YouTube knows whose lists these are. Any thread. */
    static boolean signedIn() {
        String cookies = CookieManager.getInstance().getCookie(TUBE);
        return cookies != null && ACCOUNT.matcher(cookies).find();
    }

    /** A page of YouTube begins. When the user has signed in or out since the others began, those are of somebody else. */
    private void whose(Tab t) {
        if (!isTube(t)) return;
        boolean stranger = !signedIn();
        if (stranger != t.stranger) {
            t.stranger = stranger;
            t.lists.clear();
            command(t, "front", wantsFront(t));
        }
        if (stranger && !carLook()) App.prefs().edit().remove("front").apply();
        for (Tab other : new ArrayList<Tab>(tabs)) {
            if (other == t || other.stranger == stranger || !isTube(other)) continue;
            other.stranger = stranger;
            other.lists.clear();
            // a video goes on as it is, and a page that isn't there begins anew by itself
            if (other.view != null && listOf(other) != null) other.view.reload();
        }
    }

    /** Whether pages arrange themselves for the car's screen. Any thread. */
    boolean carLook() {
        return lastInCar;
    }

    /** A video from the strip over the one that plays. */
    void choose(final String id) {
        final Tab t = active;
        if (t.view == null) return;
        t.view.evaluateJavascript("!!(window.__deraCmd&&__deraCmd('choose'," + JSONObject.quote(id) + "))", new ValueCallback<String>() {
            @Override public void onReceiveValue(String done) {
                if (!"true".equals(done) && t == active) play(t, id);
            }
        });
    }

    /** The list changed. */
    void queueChanged() {
        CarMedia.changed();
        for (Tab t : tabs) command(t, "queue", Queue.waiting);
        changed();
    }

    /** @param t the page whose video is over, or was passed over */
    void playNext(Tab t) {
        if (t.view == null || t != active && t != mini && t != mediaTab) return;
        String id = Queue.next();
        if (id == null) return;
        queueChanged();
        play(t, id);
    }

    private void play(Tab t, String id) {
        t.resumeId = "";
        load(t, TUBE + "watch?v=" + id);
        // a page made for it isn't on the screen yet
        if (t.view == null && host != null) activate(t);
        if (t.view == null) return;
        stir(t);
        pushOn(t);
    }

    /** One of the list, pressed. The others stay. */
    void playQueued(String id) {
        Queue.remove(id);
        queueChanged();
        play(videoPage(), id);
    }

    /* ---------- sleep timer ---------- */

    /** What was chosen: minutes, "end" for the end of the video, or "0". */
    private volatile String sleep = "0";
    /** When it is over, by the clock; 0 when it isn't about minutes. */
    long sleepAt;
    private final Runnable fallAsleep = new Runnable() {
        @Override public void run() {
            Diary.note("sleep: time is up");
            mediaCommand("pause");
            setSleep("0");
        }
    };

    String sleep() {
        return sleep;
    }

    boolean sleepAtEnd() {
        return sleep.equals("end");
    }

    void setSleep(String choice) {
        App.MAIN.removeCallbacks(fallAsleep);
        sleep = choice;
        sleepAt = 0;
        if (!choice.equals("0") && !choice.equals("end")) {
            long wait = Integer.parseInt(choice) * 60_000L;
            sleepAt = System.currentTimeMillis() + wait;
            // counts only while the phone is awake, and playing keeps it awake
            App.MAIN.postDelayed(fallAsleep, wait);
        }
        for (Tab t : tabs) command(t, "sleep", sleepAtEnd());
        changed();
    }

    /** Links to videos are for the small player while there is one. */
    private void tellMini() {
        for (Tab t : tabs) if (t.view != null) command(t, "mini", mini != null);
    }

    boolean isShown() {
        return host != null && shown;
    }

    boolean isShownBy(Host h) {
        return host == h;
    }

    /** The return is over: what follows is not an opening of the app any more. */
    void settled() {
        awayFor = 0;
    }

    /** How long nobody has looked, or hadn't until this very return. */
    long away() {
        return shown ? awayFor : SystemClock.elapsedRealtime() - hiddenAt;
    }

    /**
     * Opens what the user chose to start with. Works before a screen is attached, so the last page isn't loaded for nothing.
     * @param anew the app was closed, rather than left for a while
     */
    void openStart(boolean anew) {
        if (tabs.isEmpty()) restore();
        if (Settings.tube()) {
            openTube(anew);
            return;
        }
        String start = Settings.start();
        offered = false;
        if (start.equals("last") || mediaTab != null && mediaTab.playing) return;
        closeMini();
        boolean toHome = start.equals("home");
        String site = Domains.bare(Domains.host(start));
        // its own tab again when there is one, or every start would leave another behind
        Tab to = null;
        for (Tab t : tabs) {
            if (!t.secret && (toHome ? t.isHome() : !t.isHome() && Domains.bare(t.site).equals(site))) to = t;
        }
        if (to == null && active.isHome() && !active.secret) to = active;
        if (to == null) {
            to = new Tab();
            tabs.add(to);
        }
        if (host != null) host.leaveFullscreen();
        if (!toHome) load(to, start);
        activate(to);
    }

    private static boolean isRecent(Tab t) {
        return t.view != null && t.beganAt > 0 && SystemClock.elapsedRealtime() - t.beganAt < KEEPS;
    }

    /** What was left a while ago is found as it was. The app opened anew begins at the front page, and that isn't loaded again either while it is recent. */
    private void openTube(boolean anew) {
        offered = Watched.any() && !soundIsOn();
        if (soundIsOn() || !anew && isTube(active) && isRecent(active)) return;
        closeMini();
        if (host != null) host.leaveFullscreen();
        Tab front = place("/");
        if (front.view != null && !isRecent(front)) load(front, TUBE);
        else if (front.view == null) {
            front.url = TUBE;
            front.site = Domains.host(TUBE);
            front.state = null;
        }
        activate(front);
        for (Tab t : new ArrayList<Tab>(tabs)) if (t != front && (isTube(t) && t.place.isEmpty() || t.isHome())) close(t);
    }

    /* ---------- tabs ---------- */

    Tab open(String url) {
        return open(url, active != null && active.secret);
    }

    Tab open(String url, boolean secret) {
        Tab t = new Tab();
        t.secret = secret && Chromium.canBePrivate();
        if (secret && !t.secret && host != null) host.say("noPrivate");
        tabs.add(t);
        activate(t);
        if (!url.isEmpty()) load(t, url);
        return t;
    }

    void activate(Tab t) {
        // the pictures are for the tabs, which YouTube's app doesn't show; taking one would hold up the video
        if (active != null && active != t && host != null && !Settings.tube()) snap(active);
        // in YouTube's app only the small video goes on when its page is left
        if (active != null && active != t && active != mini && active.playing && Settings.tube() && isTube(t)) command(active, "pause", null);
        active = t;
        if (t == parted) parted = null;
        // reading it is tried once more: the network may have been slow
        if (t.plain && t.fails < 2) {
            t.plain = false;
            command(t, "front", wantsFront(t));
        }
        t.usedAt = SystemClock.uptimeMillis();
        if (host == null) return;
        if (t.isHome() && t.view == null) {
            host.showPage(null, null);
        } else {
            awake(t);
            show();
        }
        if (!host.moving()) rest();
        host.changed();
    }

    private void awake(Tab t) {
        int density = host.context().getResources().getConfiguration().densityDpi;
        // a page made for the phone's screen comes out at the wrong size on the car's, and the other way round
        if (t.view != null && t.density != density) freeze(t);
        if (t.view == null) wake(t, density);
        t.view.moveTo(host.context());
        stir(t);
    }

    /** Out of sight and silent: neither the engine nor the scripts work for it. */
    private void sleep(Tab t) {
        if (t.leftAt == 0) t.leftAt = SystemClock.elapsedRealtime();
        command(t, "rest", true);
        t.view.rest();
    }

    private void stir(Tab t) {
        t.leftAt = 0;
        t.view.wake();
        command(t, "rest", false);
    }

    /** Takes the picture of a page for the tabs view. */
    void snap(Tab t) {
        if (t.view == null || t.view.getWidth() == 0) return;
        float scale = 360f / t.view.getWidth();
        Bitmap b = Bitmap.createBitmap(360, Math.max(1, Math.min(400, Math.round(t.view.getHeight() * scale))), Bitmap.Config.RGB_565);
        Canvas c = new Canvas(b);
        c.scale(scale, scale);
        c.translate(-t.view.getScrollX(), -t.view.getScrollY());
        t.view.draw(c);
        shots.put(t.id, Icons.picture(b));
        t.shot++;
    }

    private void show() {
        host.showPage(active.view, mini == null ? null : mini.view);
    }

    private void rest() {
        int live = 0;
        for (Tab t : tabs) {
            if (t.view == null) continue;
            live++;
            if (!inUse(t)) sleep(t);
        }
        for (Tab t; live > most() && (t = leastMissed()) != null; live--) freeze(t);
    }

    private boolean inUse(Tab t) {
        return t == active || t == mediaTab || t == mini || t == parted;
    }

    /** How many pages are kept as they are. YouTube's take a lot, so it goes by how much the phone has. */
    private int most() {
        if (!Settings.tube()) return LIVE_PAGES;
        ActivityManager.MemoryInfo m = new ActivityManager.MemoryInfo();
        App.context().getSystemService(ActivityManager.class).getMemoryInfo(m);
        // phones say a little less than what is written on them
        return m.totalMem > 9L << 30 ? 4 : m.totalMem > 5L << 30 ? 3 : 2;
    }

    /** Whether a list would be another one after its page came back, because the app doesn't have it itself. */
    private boolean precious(Tab t) {
        return (t.place.equals("/") || t.place.equals("/feed/subscriptions")) && !t.lists.containsKey(t.place);
    }

    /** The page whose going is noticed the least; null when all are in use. */
    private Tab leastMissed() {
        Tab best = null;
        for (Tab t : tabs) {
            if (t.view == null || inUse(t)) continue;
            if (best == null || precious(best) && !precious(t) || precious(best) == precious(t) && t.usedAt < best.usedAt) best = t;
        }
        return best;
    }

    private void wake(Tab t, int density) {
        t.view = create(t);
        t.density = density;
        Bundle state = t.state;
        t.state = null;
        cover(t, t.url, "", "");
        if (state == null || t.view.restoreState(state) == null) {
            if (!t.isHome()) t.view.loadUrl(t.url);
        }
    }

    private void freeze(Tab t) {
        keepPlace(t);
        Bundle state = new Bundle();
        t.state = t.view.saveState(state) == null ? null : state;
        drop(t);
    }

    /** Its page goes, and should come back at the same place of its video. */
    private static void keepPlace(Tab t) {
        if (isVideo(t) && !t.video.isEmpty() && t.url.contains(t.video) && t.placeAt > 5000) t.goOnAt(t.video, t.placeAt);
    }

    /* ---------- memory ---------- */

    private static final long MEMORY_EVERY = 30_000;
    private final Runnable watchMemory = new Runnable() {
        @Override public void run() {
            easeMemory();
            if (shown || soundIsOn()) App.MAIN.postDelayed(this, MEMORY_EVERY);
        }
    };

    /**
     * Pages that are out of sight and silent are given up when the phone runs short, before Android takes the page with the
     * video. They come back when they are needed. With enough memory they stay, because coming back takes a moment.
     */
    void easeMemory() {
        ActivityManager.MemoryInfo m = new ActivityManager.MemoryInfo();
        App.context().getSystemService(ActivityManager.class).getMemoryInfo(m);
        if (host != null && host.moving()) return;
        boolean bad = m.lowMemory || m.availMem < m.threshold * 5 / 4, little = bad || m.availMem < m.threshold * 5 / 2;
        if (bad) Pictures.letGo();
        int gone = 0;
        long now = SystemClock.elapsedRealtime();
        for (Tab t : tabs) {
            if (t.view == null || inUse(t)) continue;
            boolean old = Settings.tube() && t.leftAt > 0 && now - t.leftAt > UNSEEN;
            if (!bad && (precious(t) || !little && !old)) continue;
            freeze(t);
            gone++;
        }
        if (gone > 0) Diary.note((bad ? "memory short" : little ? "memory getting short" : "not seen for long") + ", pages let go: " + gone);
    }

    private void drop(Tab t) {
        if (t.view == null) return;
        PageView v = t.view;
        t.view = null;
        if (t == mini) {
            mini = null;
            tellMini();
        }
        removeFromParent(v);
        v.stopLoading();
        v.destroy();
        if (t.playing) onMedia(t, false, "", "", "");
    }

    void close(Tab t) {
        int i = tabs.indexOf(t);
        if (i < 0) return;
        tabs.remove(i);
        shots.remove(t.id);
        if (t == active) {
            if (host != null) host.leaveFullscreen();
            if (Settings.tube() && isTube(t)) {
                activate(under(t));
            } else {
                if (tabs.isEmpty()) tabs.add(new Tab());
                activate(tabs.get(Math.min(i, tabs.size() - 1)));
            }
        }
        drop(t);
        if (mediaTab == t) {
            mediaTab = null;
            PlaybackService.stop();
        }
        boolean privateLeft = false;
        for (Tab other : tabs) privateLeft |= other.secret;
        if (t.secret && !privateLeft) Chromium.forgetPrivate();
        changed();
    }

    Tab byId(int id) {
        for (Tab t : tabs) if (t.id == id) return t;
        return null;
    }

    /* ---------- moving around ---------- */

    void load(Tab t, String address) {
        String url = Links.clean(address);
        if (!t.resumeId.isEmpty() && !url.contains(t.resumeId)) t.resumeId = "";
        String secure = Links.upgrade(url, httpOnly);
        t.upgraded = secure.equals(url) ? null : Domains.host(url);
        t.url = secure;
        t.title = "";
        t.site = Domains.host(secure);
        if (t.view == null) {
            t.state = null;
            if (host != null && t == active) activate(t);
            return;
        }
        cover(t, secure, "", "");
        t.view.loadUrl(secure);
        if (host != null && t == active) show();
        changed();
    }

    void home() {
        Tab t = active;
        if (t.isHome()) return;
        // sound started on this page goes on in its own tab
        if (t.playing) {
            open("", t.secret);
            return;
        }
        drop(t);
        if (mediaTab == t) {
            mediaTab = null;
            PlaybackService.stop();
        }
        t.state = null;
        t.url = t.title = t.site = "";
        t.shot = t.videoWidth = 0;
        shots.remove(t.id);
        t.blocked.set(0);
        activate(t);
    }

    /* ---------- YouTube as an app of its own ---------- */

    static boolean isTube(Tab t) {
        return !t.secret && Domains.bare(t.site).equals("youtube.com");
    }

    /** The name of the list of videos that this page of YouTube is, as shield.js says it too; null for a page that is something else. */
    static String listOf(Tab t) {
        if (!isTube(t)) return null;
        Uri u = Uri.parse(t.url);
        String path = u.getPath();
        if (path == null || path.length() < 2) return "/";
        if (path.equals("/feed/subscriptions") || path.equals("/feed/history")) return path;
        if (!path.equals("/results")) return null;
        String words = u.getQueryParameter("search_query");
        return words == null ? null : "/results " + words.trim();
    }

    /** From the page: it has no videos, so it is shown itself. */
    void frontEmpty(Tab t, String name) {
        if (!isTube(t) || !name.equals(listOf(t)) || t.read.contains(name) || t.frontFailed) return;
        Diary.note("no videos there, so the page is shown itself: " + name.split(" ")[0] + (t.loadedAt > 0 ? ", " + (SystemClock.elapsedRealtime() - t.loadedAt) + " ms after loading" : ""));
        t.frontFailed = true;
        t.refreshing = false;
        if (t == active) changed();
    }

    /** From the page. The beginning of the front page is kept, so that the next start has something to show at once. */
    void frontRead(Tab t, String name, FrontList list) {
        if (list.items.isEmpty() || !isTube(t)) return;
        if (t.read.add(name)) Diary.note("list: " + name.split(" ")[0] + ", " + list.items.size() + " videos" + (t.loadedAt > 0 ? ", " + (SystemClock.elapsedRealtime() - t.loadedAt) + " ms after loading" : ""));
        t.lists.put(name, list);
        // it was empty before
        if (!t.plain) t.frontFailed = false;
        t.refreshing = false;
        if (name.equals("/")) App.prefs().edit().putString("front", FrontList.beginning(list.text, 40)).apply();
        if (t == active) changed();
    }

    /** A video of the app's own front page. */
    void chooseFront(String id) {
        FrontList.Item x = null;
        for (FrontList list : active.lists.values()) for (FrontList.Item y : list.items) if (y.id.equals(id)) x = y;
        String address = TUBE + "watch?v=" + id;
        if (x == null) watch(videoPage(), address, "", "", "");
        else watch(videoPage(), x.series.isEmpty() ? address : address + "&list=" + x.series, x.title, x.channel, x.still());
    }

    private static boolean atFront(Tab t) {
        String path = Uri.parse(t.url).getPath();
        return isTube(t) && (path == null || path.length() < 2);
    }

    /** Whether there is anything to go back to. YouTube's front page is where its app ends, whatever was open before. */
    boolean canGoBack() {
        return Settings.tube() ? !atFront(active) || active.over != null : !active.isHome();
    }

    /** The tab with YouTube, or a new one. The page left for it can be closed. */
    void showTube(boolean closeOther) {
        Tab from = active, to = isTube(active) ? active : recent(null);
        if (to == null && active.isHome() && !active.secret) {
            to = active;
            to.url = TUBE;
            to.site = Domains.host(TUBE);
            to.place = "/";
        }
        if (to == null) to = place("/");
        if (host != null) host.leaveFullscreen();
        activate(to);
        if (closeOther && from != to) close(from);
    }

    /* ---------- YouTube's pages lie over each other, like the screens of an app ----------
       Every place in the bar has a page of its own, and what is opened from one lies over it: a video, what was looked for,
       a channel. So whatever is gone back to is as it was left: the same videos, at the same height. */

    /** For how long a page that was left is still what the user expects to find. */
    private static final long KEEPS = 4 * 60 * 60 * 1000L;

    private Tab page(String address, int at) {
        Tab t = new Tab();
        t.url = address;
        t.site = Domains.host(address);
        tabs.add(at, t);
        return t;
    }

    /** The page of a place in the bar, as it was left, or a new one that isn't loaded yet. */
    private Tab place(String path) {
        for (Tab t : tabs) if (t.place.equals(path) && t != mini) return t;
        Tab t = page(TUBE + path.substring(1), 0);
        t.place = path;
        return t;
    }

    /** The list of YouTube that was looked at last; null when there is none. */
    private Tab recent(Tab except) {
        Tab best = null;
        for (Tab t : tabs) if (t != except && t != mini && isTube(t) && !isVideo(t) && (best == null || t.usedAt > best.usedAt)) best = t;
        return best;
    }

    /** What lies under a page. */
    private Tab under(Tab t) {
        for (Tab o = t.over; o != null; o = o.over) if (o != t && o != mini && tabs.contains(o) && !isVideo(o)) return o;
        Tab last = recent(t);
        return last != null ? last : place("/");
    }

    /** What lay over the places is done with once another place is chosen. */
    private void tidy() {
        for (Tab t : new ArrayList<Tab>(tabs)) if (t.over != null && t != active && t != mini && !t.playing) close(t);
    }

    /** The page a video is to be played on: the one that has a video, or a new one over the list it was chosen from. */
    private Tab videoPage() {
        endParted();
        if (mini != null) {
            Tab t = mini;
            command(t, "pause", null);
            t.over = active;
            expand();
            return t;
        }
        if (!isTube(active)) showTube(false);
        if (!Settings.tube() || isVideo(active)) return active;
        Tab t = page(TUBE, tabs.indexOf(active) + 1);
        t.over = active;
        return t;
    }

    private void watch(Tab t, String address, String title, String channel, String still) {
        cover(t, address, title, channel, still);
        load(t, address);
        if (t != active) activate(t);
        if (t.view != null) pushOn(t);
    }

    /** Anything else of YouTube that isn't a place in the bar. A video that plays goes on small. */
    void openOver(String address) {
        if (!isTube(active)) showTube(false);
        boolean video = isVideo(active);
        // looked for again from what was found: the same page, and the way back leads to the first words
        if (video && !canShrink() || !video && active.over != null && atResults(active.url) && atResults(address)) {
            load(active, address);
            return;
        }
        Tab below = video ? under(active) : active, t = page(address, tabs.indexOf(below) + 1);
        t.over = below;
        if (video) shrinkTo(t);
        else activate(t);
    }

    private static boolean atResults(String address) {
        return "/results".equals(Uri.parse(address).getPath());
    }

    /** From a page of YouTube: a link that leads away from the video on it. */
    void leaveVideo(Tab from, String address) {
        if (from == active) openOver(address);
    }

    /** A list of YouTube that is at its top, on the phone. */
    boolean canRefresh() {
        return Settings.tube() && isTube(active) && !isVideo(active) && active.atTop && active.cover == null && !active.url.contains("/shorts");
    }

    /** The user pulled the list down. */
    void refresh(final Tab t) {
        if (t.view == null) return;
        t.refreshing = true;
        t.view.reload();
        changed();
        final long began = SystemClock.elapsedRealtime();
        App.MAIN.postDelayed(new Runnable() {
            @Override public void run() {
                // nothing came, and it says so elsewhere
                if (!t.refreshing || t.beganAt > began + 2000) return;
                t.refreshing = false;
                changed();
            }
        }, 12_000);
    }

    /* ---------- the network ---------- */

    private boolean toldGone;
    private final Runnable tellGone = new Runnable() {
        @Override public void run() {
            if (Net.online || host == null || !shown) return;
            toldGone = true;
            host.say("netGone");
        }
    };

    /** Pages that didn't come are loaded once there is a network again, and what stood still goes on. */
    void netChanged() {
        App.MAIN.removeCallbacks(tellGone);
        Diary.note(Net.online ? "network back" : "network gone");
        if (!Net.online) {
            // a moment without one is ordinary when it changes from Wi-Fi to the phone's own
            App.MAIN.postDelayed(tellGone, 3000);
            return;
        }
        if (toldGone && host != null && shown) host.say("netBack");
        toldGone = false;
        for (Tab t : new ArrayList<Tab>(tabs)) {
            if (t.view == null) continue;
            if (t.trouble.isEmpty()) {
                command(t, "online", null);
            } else if (inUse(t)) {
                t.view.reload();
            } else {
                t.trouble = "";
                t.state = null;
                drop(t);
            }
        }
    }

    void retry() {
        if (active.view != null) active.view.reload();
    }

    /* ---------- until a page has something to show ---------- */

    private static final long COVERS = 10_000, VIDEO_SHOWS = 2500, LIST_SHOWS = 150;

    private void cover(Tab t, String address, String title, String channel) {
        cover(t, address, title, channel, "");
    }

    private void cover(Tab t, String address, String title, String channel, String still) {
        Uri u = Uri.parse(address);
        if (!Settings.tube() || t.secret || !"youtube.com".equals(Domains.bare(Domains.host(address)))) return;
        String id = "/watch".equals(u.getPath()) ? u.getQueryParameter("v") : "";
        if (id == null) id = "";
        // what is known of the video already is more than its address says
        if (t.cover != null && t.cover.video.equals(id) && title.isEmpty()) return;
        t.cover = new Tab.Cover(id, title, channel, still);
        lift(t, COVERS);
    }

    private void lift(final Tab t, long after) {
        final Tab.Cover c = t.cover;
        if (c == null) return;
        App.MAIN.postDelayed(new Runnable() {
            @Override public void run() {
                if (t.cover != c) return;
                t.cover = null;
                changed();
            }
        }, after);
    }

    private static boolean isVideo(Tab t) {
        return isTube(t) && "/watch".equals(Uri.parse(t.url).getPath());
    }

    boolean canShrink() {
        return Settings.tube() && host != null && mini == null && active.view != null && isVideo(active);
    }

    /** A finger begins to pull the video down: what it uncovers has to be there already. */
    Tab uncover() {
        Tab to = under(active);
        awake(to);
        host.showBehind(to.view);
        return to;
    }

    /** Nothing moves any more: what is out of sight can go. */
    void arrived() {
        if (host == null) return;
        show();
        rest();
        command(mini, "alone", true);
    }

    /** The first time there is nothing to uncover. Loaded ahead where it costs nothing, under the video that hides it. */
    private final Runnable prepare = new Runnable() {
        @Override public void run() {
            if (!canShrink() || !shown || small || !Net.wifi || host.moving()) return;
            for (Tab t : tabs) if (t != active && isTube(t) && t.view != null) return;
            uncover();
            App.MAIN.postDelayed(new Runnable() {
                @Override public void run() {
                    if (mini == null && host != null && !host.moving()) arrived();
                }
            }, 7000);
        }
    };

    /** The subscriptions are pressed next more often than not. Loaded under the front page while nothing is waited for, where it costs nothing. */
    private final Runnable ahead = new Runnable() {
        @Override public void run() {
            if (host == null || !shown || small || host.inCar() || !Settings.tube() || !Net.wifi || mini != null || host.moving() || !active.place.equals("/") || active.stranger) return;
            final Tab to = place("/feed/subscriptions");
            if (to.view != null || to.lists.containsKey(to.place)) return;
            // all pages share one thread, and this would hold up a list that is being moved
            if (active.view == null || active.view.still() < 5000) {
                App.MAIN.postDelayed(this, 5000);
                return;
            }
            awake(to);
            host.showBehind(to.view);
            App.MAIN.postDelayed(new Runnable() {
                @Override public void run() {
                    if (mini == null && host != null && !host.moving()) arrived();
                    // its list is here, and that is all that is wanted of it for now
                    if (to.view != null && !inUse(to) && !precious(to)) freeze(to);
                }
            }, 7000);
        }
    };

    /** The video goes on small in a corner, and what lies under it comes back, as it was left. */
    void shrink() {
        if (canShrink()) shrinkTo(under(active));
    }

    private void shrinkTo(Tab to) {
        Diary.note("made small, " + (active.playing ? "playing" : "not playing"));
        host.leaveFullscreen();
        final Tab video = active;
        mini = video;
        activate(to);
        App.MAIN.postDelayed(new Runnable() {
            @Override public void run() {
                // when nothing moved on the way, nobody says that it arrived
                if (mini == video) command(video, "alone", true);
            }
        }, 700);
        tellReach();
        tellMini();
    }

    /** The small video takes the screen again. */
    void expand() {
        Tab video = mini;
        if (video == null) return;
        Diary.note("made large");
        command(video, "alone", false);
        mini = null;
        activate(video);
        tellReach();
        tellMini();
    }

    /** An address chosen in the interface. */
    void go(String address) {
        if (Settings.tube() && "youtube.com".equals(Domains.bare(Domains.host(address)))) route(address);
        else load(active, address);
    }

    private void route(String address) {
        Uri u = Uri.parse(address);
        // a short address becomes one of a video on the way
        if ("/watch".equals(u.getPath()) || "youtu.be".equals(Domains.bare(Domains.host(address)))) watch(videoPage(), address, "", "", "");
        else openOver(address);
    }

    void closeMini() {
        if (mini != null) close(mini);
    }

    /** The small video that was closed just now: it waits for a moment, in case that was a mistake. */
    private Tab parted;
    private boolean partedPlayed;
    private final Runnable partedOver = new Runnable() {
        @Override public void run() {
            endParted();
        }
    };

    private void endParted() {
        App.MAIN.removeCallbacks(partedOver);
        Tab t = parted;
        parted = null;
        if (t != null && t != active && t != mini) close(t);
    }

    /** The user closed the small video. */
    void partMini() {
        if (mini == null) return;
        endParted();
        parted = mini;
        partedPlayed = mini.playing;
        command(mini, "pause", null);
        mini = null;
        tellMini();
        if (host != null) show();
        App.MAIN.postDelayed(partedOver, Snack.STAYS + 500);
        changed();
    }

    /** ... and wants it back. */
    void takeBack() {
        App.MAIN.removeCallbacks(partedOver);
        Tab t = parted;
        parted = null;
        if (t == null || t.view == null || !tabs.contains(t)) return;
        if (mini != null || isVideo(active) || host == null) {
            close(t);
            return;
        }
        mini = t;
        show();
        tellMini();
        if (partedPlayed) command(t, "play", null);
        changed();
    }

    /** A video chosen on a page of YouTube. The place it was chosen from stays as it is. */
    void openVideo(Tab from, String address, String title, String channel) {
        if (from == active) watch(videoPage(), address, title, channel, "");
    }

    /* ---------- going on with the last video ---------- */

    /** From the app's icon: the video that is still there, or else the one that was. @return false when there is none */
    boolean goOnNow() {
        if (mediaTab != null && mediaTab.view != null && isVideo(mediaTab)) {
            if (mediaTab == mini) expand();
            else if (mediaTab != active) activate(mediaTab);
            mediaCommand("play");
            return true;
        }
        if (!Watched.any()) return false;
        goOn();
        return true;
    }

    /** The last video is offered: since the app was opened nothing else was played, and nobody said no. */
    boolean offered;

    void shareAsked(Tab from, String address, String title) {
        if (host != null && from == active && isTube(from)) host.share(address, title);
    }

    /** Out of the app for good, sound and all. The place in the video stays known. */
    void quit() {
        mediaCommand("pause");
        App.MAIN.postDelayed(new Runnable() {
            @Override public void run() {
                // what the page said just before it stopped can have started it again
                if (!soundIsOn()) PlaybackService.stop();
            }
        }, 700);
    }

    void goOn() {
        offered = false;
        if (!Watched.any()) return;
        Tab t = videoPage();
        t.goOnAt(Watched.id(), Watched.place());
        watch(t, Watched.url(), Watched.title(), Watched.artist(), "");
    }

    /** What pages say about their video, every few seconds. */
    /** The app tries itself: what it plays wasn't chosen by anyone. */
    boolean checking;

    void remember(Tab t, String video, String title, String artist, long place, long duration) {
        if (checking) return;
        if (video.isEmpty() || t.secret || t.view == null) return;
        if (!t.resumeId.isEmpty()) {
            // it begins at the start, and is only then taken to its place
            if (t.resumeId.equals(video) && place < t.resumeAt - 5000 && SystemClock.elapsedRealtime() < t.resumeTill) return;
            t.resumeId = "";
        }
        t.video = video;
        t.placeAt = place;
        if (!Watched.note(video, t.url, title, artist, place, duration)) return;
        for (Tab other : tabs) command(other, "seen", video);
    }

    /** The car is there, and maybe nobody looks at the app, or it wasn't even open. @return false when there is nothing to go on with */
    boolean goOnByItself() {
        if (soundIsOn()) return true;
        if (mediaTab != null && mediaTab.view != null) {
            mediaCommand("play");
            return true;
        }
        if (!Watched.any()) return false;
        if (host != null) {
            goOn();
            stir(active);
            pushOn(active);
            return true;
        }
        pushOn(alone(Watched.url(), Watched.id(), Watched.place()));
        return true;
    }

    /** A page that is only to be heard, while there is no screen to put it on. */
    private Tab alone(String address, String id, long place) {
        if (tabs.isEmpty()) restore();
        Tab to = null;
        // the lists stay as they are
        for (Tab t : tabs) if (isTube(t) && t.place.isEmpty()) to = t;
        if (to == null) {
            to = new Tab();
            tabs.add(to);
        }
        if (to.view != null) drop(to);
        to.state = null;
        to.url = address;
        to.site = Domains.host(to.url);
        if (id != null) to.goOnAt(id, place);
        to.pick = findNext;
        findNext = false;
        active = to;
        offered = false;
        // only to be heard, from the first second
        heardOnly = true;
        toldQuality = quality();
        DisplayMetrics d = App.context().getResources().getDisplayMetrics();
        wake(to, d.densityDpi);
        // a page without a screen has no size, and YouTube arranges itself by it
        to.view.measure(View.MeasureSpec.makeMeasureSpec(d.widthPixels, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(d.heightPixels, View.MeasureSpec.EXACTLY));
        to.view.layout(0, 0, d.widthPixels, d.heightPixels);
        return to;
    }

    /** Where something chosen without looking at a page is played; null when there has to be a new one. */
    private Tab player() {
        if (mediaTab != null && mediaTab.view != null && isTube(mediaTab)) return mediaTab;
        if (host == null) return null;
        return mini != null ? mini : videoPage();
    }

    /** Chosen in Android Auto's player. */
    void playQuietly(String id) {
        Queue.remove(id);
        queueChanged();
        Tab t = player();
        if (t != null) {
            t.pick = false;
            play(t, id);
        } else {
            pushOn(alone(TUBE + "watch?v=" + id, null, 0));
        }
    }

    /** The next page that is only to be heard has to look for something first. It must know before it loads. */
    private boolean findNext;

    /** Asked for aloud: the first video YouTube finds. */
    void search(String words) {
        String address = TUBE + "results?search_query=" + Uri.encode(words);
        Tab t = player();
        if (t == null) {
            findNext = true;
            alone(address, null, 0);
        } else {
            t.pick = true;
            if (t.playing) command(t, "pause", null);
            t.resumeId = "";
            load(t, address);
            if (t.view == null) activate(t);
            stir(t);
        }
    }

    void picked(Tab t, String id) {
        if (!t.pick) return;
        t.pick = false;
        if (id.isEmpty()) {
            Diary.note("nothing found for what was said");
            PlaybackService.stop();
        } else {
            play(t, id);
        }
    }

    /** YouTube starts a video by itself. When it doesn't, it is asked to. */
    private void pushOn(Tab t) {
        t.heard = false;
        pushOn(t, t.url, 0);
    }

    private void pushOn(final Tab t, final String address, final int times) {
        App.MAIN.postDelayed(new Runnable() {
            @Override public void run() {
                if (t.view == null || t.heard || soundIsOn() || !t.url.equals(address)) return;
                if (times == 6) {
                    Diary.note("the video didn't start");
                    PlaybackService.stop();
                    return;
                }
                command(t, "play", null);
                pushOn(t, address, times + 1);
            }
        }, 7000);
    }

    /** The page with a video that is on the screen, large or small; null when there is none. */
    Tab watching() {
        return active != null && isVideo(active) ? active : mini;
    }

    /** What the page has to leave out of YouTube's lists. Any thread. */
    static JSONObject clean() throws JSONException {
        return new JSONObject().put("hidden", new JSONArray(Settings.hidden())).put("watched", Settings.hideSeen()).put("seen", Settings.hideSeen() ? Watched.seen() : new JSONArray());
    }

    /** One of the places in the bar of YouTube's app: as it was left, and pressed again, at its beginning. */
    void goTube(final String path) {
        Tab from = active;
        if (from.place.equals(path) && from.view != null) {
            startOf(from, path);
            return;
        }
        Tab to = place(path);
        if (canShrink()) {
            // the way back from the video is now this place
            from.over = to;
            shrinkTo(to);
        } else {
            activate(to);
        }
        tidy();
        // Shorts play by themselves, and other sites were only visited
        if (from != active && from != mini && (from.place.equals("/shorts") || !isTube(from))) close(from);
    }

    /** From something that was opened on it, back to it. There already: up first, then afresh. */
    private void startOf(final Tab t, final String path) {
        int steps = t.view.copyBackForwardList().getCurrentIndex();
        if (steps > 0 && !isTubeAt(t, path)) {
            t.view.goBackOrForward(-steps);
            return;
        }
        t.view.evaluateJavascript("!!(window.__deraCmd&&__deraCmd('go'," + JSONObject.quote(path) + "))", new ValueCallback<String>() {
            @Override public void onReceiveValue(String done) {
                if (!"true".equals(done)) load(t, TUBE + path.substring(1));
            }
        });
    }

    private static boolean isTubeAt(Tab t, String path) {
        String now = Uri.parse(t.url).getPath();
        return path.equals("/") ? atFront(t) : now != null && now.startsWith(path);
    }

    /** A link from another app. A video opens in the YouTube that is there already. */
    void openLink(String address) {
        String host = Domains.bare(Domains.host(address));
        if (!Settings.tube() || !host.equals("youtube.com") && !host.equals("youtu.be")) {
            open(address, false);
            return;
        }
        if (tabs.isEmpty()) restore();
        route(address);
    }

    boolean back() {
        if (active == null) return false;
        if (Settings.tube()) {
            if (canShrink()) {
                shrink();
                return true;
            }
            if (atFront(active) && active.over == null) return false;
            if (active.view != null && active.view.canGoBack()) active.view.goBack();
            else if (!isTube(active)) showTube(true);
            else if (active.place.isEmpty()) close(active);
            else if (active.place.equals("/")) load(active, TUBE);
            else goTube("/");
            return true;
        }
        if (active.view != null && active.view.canGoBack()) {
            active.view.goBack();
            return true;
        }
        if (!active.isHome()) {
            home();
            return true;
        }
        return false;
    }

    void setSite(boolean on) {
        Shields.setSite(active.site, on);
        if (active.view != null) {
            CookieManager.getInstance().setAcceptThirdPartyCookies(active.view, !on);
            active.view.reload();
        }
        changed();
    }

    void applySettings() {
        if (!Settings.tube()) expand();
        for (Tab t : tabs) {
            if (t.view == null) continue;
            configure(t);
            command(t, "fill", Settings.fill());
            command(t, "tube", Settings.tube());
            command(t, "noShorts", Settings.noShorts());
            command(t, "sponsor", Settings.sponsor());
            command(t, "deck", Settings.deck());
            command(t, "captions", Settings.captions());
            command(t, "plain", Settings.plain());
            command(t, "noPreviews", Settings.noPreviews());
            command(t, "car", carLook());
            command(t, "front", wantsFront(t));
            try {
                command(t, "clean", clean().toString());
            } catch (JSONException e) {
                throw new IllegalStateException(e);
            }
        }
        qualityChanged();
        if (host != null) {
            ownKeyboard = "on".equals(Settings.keyboard()) || "auto".equals(Settings.keyboard()) && host.inCar();
            for (Tab t : tabs) if (t.view != null) command(t, "keyboard", ownKeyboard);
        }
    }

    void command(Tab t, String name, Object argument) {
        if (t == null || t.view == null) return;
        t.view.evaluateJavascript("window.__deraCmd&&__deraCmd(" + JSONObject.quote(name) + ","
                + (argument instanceof String ? JSONObject.quote((String) argument) : String.valueOf(argument)) + ")", null);
    }

    /** Where the sound is, for the line in the notification. */
    void onPosition(Tab t, boolean playing, long duration, long position, float rate, long at) {
        if (playing || t == mediaTab) PlaybackService.position(duration, position, rate, at);
    }

    void seek(long position) {
        command(mediaTab, "seek", position / 1000.0);
    }

    /** Something else is being played than what this page has. Also read by the page bridge. */
    boolean busy(Tab t) {
        Tab m = mediaTab;
        return m != null && m != t && m.playing;
    }

    /** What the buttons on the lock screen can do now. */
    void tellButtons() {
        PlaybackService.buttons(mediaTab != null && isVideo(mediaTab), mediaTab != null && !mediaTab.again.equals("off"));
    }

    boolean soundIsOn() {
        return mediaTab != null && mediaTab.playing;
    }

    /** The headphones in the small window: it goes, the sound stays. */
    void listenOnly() {
        if (host != null) host.hideFloating();
    }

    void mediaCommand(String name) {
        if (mediaTab == null) {
            // on the screen, but never heard yet
            if (shown && active != null && isVideo(active) && name.equals("play")) command(active, name, null);
            return;
        }
        if (name.equals("next") && Queue.waiting && isVideo(mediaTab)) {
            playNext(mediaTab);
            return;
        }
        if (name.equals("repeat")) {
            command(mediaTab, "again", mediaTab.again.equals("off") ? "all" : "off");
            return;
        }
        if (name.equals("back10") || name.equals("ahead10")) {
            command(mediaTab, "step", name.equals("back10") ? -10 : 10);
            return;
        }
        command(mediaTab, name, null);
    }

    /* ---------- news from the pages ---------- */

    void onMedia(Tab t, boolean playing, String title, String artist, String art) {
        boolean before = t.playing;
        t.playing = playing && t.view != null;
        if (t.playing && (!before || mediaTab != t)) {
            // Android gives the sound to one page at a time; the others must not try to get it back
            for (Tab other : tabs) if (other != t && other.view != null) command(other, "pause", null);
        }
        if (before != t.playing) Diary.note(t.playing ? "sound on" : "sound off");
        if (!before && t.playing && t == active) {
            App.MAIN.removeCallbacks(prepare);
            App.MAIN.postDelayed(prepare, 3000);
        }
        if (t.playing) {
            mediaTab = t;
            t.heard = true;
            offered = false;
            if (t.cover != null) Diary.note("video began after " + (SystemClock.elapsedRealtime() - t.cover.at) + " ms");
            t.cover = null;
        }
        if (before != t.playing) for (Tab other : tabs) if (other.view != null) command(other, "busy", busy(other));
        if (t == mediaTab) {
            tellButtons();
            // nothing of a private page on the lock screen
            if (t.secret) PlaybackService.update(t.playing, App.context().getString(R.string.private_tab), "", "");
            else PlaybackService.update(t.playing, title.isEmpty() ? t.title : title, artist, art);
        }
        changed();
    }

    void onField(Tab t, String type) {
        if (host != null && t == active && ownKeyboard) host.field(type);
    }

    void changed() {
        if (host != null) host.changed();
    }

    /* ---------- keeping the tabs ---------- */

    void save() {
        JSONArray list = new JSONArray();
        try {
            for (Tab t : tabs) {
                // of YouTube's app only the front page and what is on the screen
                if (t.isHome() || t.secret || Settings.tube() && isTube(t) && t != active && !t.place.equals("/")) continue;
                list.put(new JSONObject().put("u", t.url).put("t", t.title).put("d", t.desktop).put("a", t == active).put("p", t.place));
            }
        } catch (JSONException e) {
            throw new IllegalStateException(e);
        }
        App.prefs().edit().putString("tabs", list.toString()).apply();
        Shields.save();
    }

    private void restore() {
        Chromium.deleteOldPrivate();
        if (Settings.forgetful()) clearData();
        try {
            JSONArray list = new JSONArray(App.prefs().getString("tabs", "[]"));
            for (int i = 0; i < list.length() && !Settings.forgetful(); i++) {
                JSONObject o = list.getJSONObject(i);
                Tab t = new Tab();
                t.url = o.getString("u");
                t.title = o.optString("t");
                t.desktop = o.optBoolean("d");
                t.place = o.optString("p");
                t.site = Domains.host(t.url);
                tabs.add(t);
                if (o.optBoolean("a")) active = t;
            }
        } catch (JSONException e) {
            Log.w("Dera", "saved tabs unreadable", e);
        }
        if (tabs.isEmpty()) tabs.add(new Tab());
        if (active == null) active = tabs.get(tabs.size() - 1);
    }

    void clearData() {
        CookieManager.getInstance().removeAllCookies(null);
        CookieManager.getInstance().flush();
        WebStorage.getInstance().deleteAllData();
        for (Tab t : tabs) if (t.view != null) t.view.clearCache(true);
        App.prefs().edit().remove("ui.history").remove("feed").apply();
        Watched.forget();
        offered = false;
        Icons.clear();
    }

    /* ---------- pages ---------- */

    /**
     * All pages share one process, and the bar and the menus are a page too: when one hangs, nothing answers any more but
     * scrolling. Android says so every five seconds; the second time the process is ended, and everything in it built again.
     */
    static final WebViewRenderProcessClient HANGS = new WebViewRenderProcessClient() {
        private long since;

        @Override public void onRenderProcessUnresponsive(WebView view, WebViewRenderProcess process) {
            long now = SystemClock.elapsedRealtime();
            if (since == 0 || now - since > 20_000) {
                since = now;
                Diary.note("pages hang");
            } else if (now - since > 4000 && process != null) {
                since = 0;
                Diary.note("pages still hang, started again");
                process.terminate();
            }
        }

        @Override public void onRenderProcessResponsive(WebView view, WebViewRenderProcess process) {
            if (since != 0) Diary.note("pages answer again");
            since = 0;
        }
    };

    @SuppressWarnings("deprecation") // the icon database has no replacement
    @SuppressLint({"SetJavaScriptEnabled", "AddJavascriptInterface"})
    private PageView create(final Tab t) {
        PageView v = new PageView(new MutableContextWrapper(host != null ? host.context() : App.context()));
        ServiceWorkerController workers = t.secret ? Chromium.makePrivate(v).getServiceWorkerController() : ServiceWorkerController.getInstance();
        workers.setServiceWorkerClient(new ServiceWorkerClient() {
            @Override public WebResourceResponse shouldInterceptRequest(WebResourceRequest request) {
                return Shields.interceptWorker(request);
            }
        });
        // the page goes on working as hard when the app is behind another one
        v.setWebViewRenderProcessClient(HANGS);
        v.setRendererPriorityPolicy(WebView.RENDERER_PRIORITY_IMPORTANT, false);
        // what shows behind pages that set no colour of their own, and their text is black
        v.setBackgroundColor(Color.WHITE);
        v.setOverScrollMode(View.OVER_SCROLL_NEVER);
        t.view = v;
        WebSettings s = v.getSettings();
        s.setJavaScriptEnabled(true);
        s.setDomStorageEnabled(true);
        s.setUseWideViewPort(true);
        s.setLoadWithOverviewMode(true);
        s.setBuiltInZoomControls(true);
        s.setDisplayZoomControls(false);
        s.setSupportMultipleWindows(true);
        s.setMediaPlaybackRequiresUserGesture(false);
        s.setMixedContentMode(WebSettings.MIXED_CONTENT_NEVER_ALLOW);
        s.setAllowFileAccess(false);
        s.setAllowContentAccess(false);
        configure(t);
        t.stranger = !signedIn();
        CookieManager.getInstance().setAcceptThirdPartyCookies(v, !Shields.on(t.site));
        if (script == null) {
            script = App.asset("shield.js").replace("/*voice.js*/", App.asset("voice.js")).replace("/*deck.js*/", App.asset("deck.js"));
            // without this WebView doesn't fetch the icons of sites
            WebIconDatabase.getInstance().open(App.context().getCacheDir().getPath());
        }
        v.addJavascriptInterface(new PageBridge(t), "_dera");
        startScripts = Chromium.addStartScript(v, script) && startScripts;
        v.setWebViewClient(new Client(t));
        v.setWebChromeClient(new Chrome(t));
        v.setDownloadListener(new DownloadListener() {
            @Override public void onDownloadStart(String url, String agent, String disposition, String mime, long length) {
                download(t, url, disposition, mime);
            }
        });
        v.setFindListener(new WebView.FindListener() {
            @Override public void onFindResultReceived(int current, int count, boolean done) {
                if (host != null && t == active && done) host.found(count == 0 ? 0 : current + 1, count);
            }
        });
        v.setOnLongClickListener(new View.OnLongClickListener() {
            @Override public boolean onLongClick(View view) {
                return longPress(t);
            }
        });
        return v;
    }

    /** @return true when there was something to offer a menu for; selecting text stays with the page */
    private boolean longPress(final Tab t) {
        if (host == null) return false;
        // on the video a long press is for its speed
        if (isVideo(t) && t.view.touched() >= t.playerTop && t.view.touched() < t.playerBottom) return false;
        WebView.HitTestResult hit = t.view.getHitTestResult();
        final String what = hit.getExtra();
        if (what == null) return false;
        switch (hit.getType()) {
            case WebView.HitTestResult.SRC_ANCHOR_TYPE: host.longPressed(what, ""); return true;
            case WebView.HitTestResult.IMAGE_TYPE: host.longPressed("", what); return true;
            case WebView.HitTestResult.SRC_IMAGE_ANCHOR_TYPE:
                t.view.requestFocusNodeHref(new Handler(Looper.getMainLooper()) {
                    @Override public void handleMessage(Message m) {
                        String link = m.getData().getString("url");
                        if (host != null) host.longPressed(link == null ? "" : link, what);
                    }
                }.obtainMessage());
                return true;
            default: return false;
        }
    }

    void download(Tab t, String url, String disposition, String mime) {
        if (!url.startsWith("http")) {
            // made inside the page (blob:, data:): there is no address to download from
            if (host != null) host.say("cantDownload");
            return;
        }
        String cookies = (t.secret ? Chromium.privateProfile().getCookieManager() : CookieManager.getInstance()).getCookie(url);
        DownloadManager.Request r = new DownloadManager.Request(Uri.parse(url))
                .setMimeType(mime)
                .addRequestHeader("User-Agent", t.view.getSettings().getUserAgentString())
                .addRequestHeader("Referer", t.url)
                .setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED)
                .setDestinationInExternalPublicDir(Environment.DIRECTORY_DOWNLOADS, URLUtil.guessFileName(url, disposition, mime));
        if (cookies != null) r.addRequestHeader("Cookie", cookies);
        App.context().getSystemService(DownloadManager.class).enqueue(r);
        if (host != null) host.say("downloading");
    }

    /** Pages ask for the theme of the screen they are on, and only when something else about them changes too. */
    void themeChanged() {
        for (Tab t : tabs) {
            if (t.view == null) continue;
            t.view.getSettings().setTextZoom(Settings.zoom() + 1);
            t.view.getSettings().setTextZoom(Settings.zoom());
        }
    }

    private void configure(Tab t) {
        WebSettings s = t.view.getSettings();
        s.setTextZoom(Settings.zoom());
        if (Build.VERSION.SDK_INT >= 33) s.setAlgorithmicDarkeningAllowed(Settings.dark());
        // sites give a plain "app" view of themselves, or refuse to sign in, to what says it is a WebView
        String mobile = WebSettings.getDefaultUserAgent(App.context()).replace("; wv", "").replaceAll("Version/\\S+ ", "");
        String agent = t.desktop ? mobile.replaceFirst("\\([^)]*\\)", "(X11; Linux x86_64)").replace(" Mobile", "") : mobile;
        if (!agent.equals(s.getUserAgentString())) s.setUserAgentString(agent);
    }

    private static void removeFromParent(View v) {
        if (v.getParent() instanceof ViewGroup) ((ViewGroup) v.getParent()).removeView(v);
    }

    private static WebResourceResponse empty() {
        return new WebResourceResponse("text/html", "utf-8", new ByteArrayInputStream(new byte[0]));
    }

    private final class Client extends WebViewClient {
        private final Tab tab;

        Client(Tab tab) {
            this.tab = tab;
        }

        @Override public WebResourceResponse shouldInterceptRequest(WebView view, WebResourceRequest request) {
            if (!request.isForMainFrame()) return Shields.intercept(tab, request);
            String url = request.getUrl().toString();
            String opener = tab.popupOf;
            if (opener != null) {
                tab.popupOf = null;
                if (Shields.blocksPopup(url, opener)) {
                    App.MAIN.post(new Runnable() {
                        @Override public void run() {
                            close(tab);
                        }
                    });
                    return empty();
                }
            }
            tab.site = Domains.host(url);
            tab.blocked.set(0);
            return null;
        }

        @Override public boolean shouldOverrideUrlLoading(WebView view, WebResourceRequest request) {
            String url = request.getUrl().toString();
            String scheme = String.valueOf(request.getUrl().getScheme());
            if (scheme.equals("http") || scheme.equals("https")) {
                if (!request.isForMainFrame() || !"GET".equals(request.getMethod())) return false;
                String to = Domains.host(url);
                if (request.isRedirect()) {
                    // a site that sends https back to http, or puts back what we removed, would go round forever
                    if (scheme.equals("http") && to.equals(tab.upgraded)) httpOnly.add(to);
                    if (scheme.equals("https")) return false;
                }
                String better = Links.upgrade(request.isRedirect() ? url : Links.clean(url), httpOnly);
                if (better.equals(url)) return false;
                load(tab, better);
                if (scheme.equals("http")) tab.upgraded = to;
                return true;
            }
            if (scheme.equals("about") || scheme.equals("blob") || scheme.equals("data")) return false;
            if (request.isForMainFrame() && request.hasGesture()) openOutside(url);
            return true;
        }

        /** Addresses of other apps: their web version when they give one; the app itself only on the phone. */
        private void openOutside(String url) {
            try {
                Intent intent = Intent.parseUri(url, Intent.URI_INTENT_SCHEME);
                String web = intent.getStringExtra("browser_fallback_url");
                if (web != null && web.startsWith("http")) {
                    load(tab, web);
                } else if (host != null && !host.inCar()) {
                    intent.addCategory(Intent.CATEGORY_BROWSABLE);
                    intent.setComponent(null);
                    intent.setSelector(null);
                    host.context().startActivity(intent);
                }
            } catch (URISyntaxException | ActivityNotFoundException | SecurityException e) {
                Log.i("Dera", "nothing opens " + url, e);
            }
        }

        @Override public void onPageStarted(WebView view, String url, Bitmap icon) {
            if (!startScripts) view.evaluateJavascript(script, null);
            CookieManager.getInstance().setAcceptThirdPartyCookies(view, !Shields.on(Domains.host(url)));
            tab.videoWidth = 0;
            tab.bar = false;
            tab.again = "off";
            tab.related = "[]";
            tab.beganAt = SystemClock.elapsedRealtime();
            tab.loadedAt = 0;
            tab.read.clear();
            tab.erred = false;
            tab.frontFailed = false;
            address(url);
            whose(tab);
        }

        @Override public void doUpdateVisitedHistory(WebView view, String url, boolean reload) {
            address(url);
        }

        private void address(String url) {
            if (tab.view == null || !url.startsWith("http")) return;
            String was = listOf(tab);
            tab.url = url;
            tab.site = Domains.host(url);
            // another list may be read where one could not
            String now = listOf(tab);
            if (now == null || !now.equals(was)) tab.frontFailed = false;
            // a list that opened a video by itself is the video's page from then on
            if (Settings.tube() && isVideo(tab)) tab.place = "";
            // its page opened another video by itself
            if (mini != null && tab == active && isVideo(tab)) closeMini();
            changed();
        }

        /** The first of the new page can be seen. */
        @Override public void onPageCommitVisible(WebView view, String url) {
            if (tab.cover != null) lift(tab, tab.cover.video.isEmpty() ? LIST_SHOWS : VIDEO_SHOWS);
            // a list of the app's own comes later
            if (!tab.lists.containsKey(String.valueOf(listOf(tab)))) tab.refreshing = false;
            if (!tab.erred) tab.trouble = "";
            changed();
        }

        @Override public void onPageFinished(WebView view, String url) {
            tab.progress = 100;
            if (tab.place.equals("/")) {
                App.MAIN.removeCallbacks(ahead);
                App.MAIN.postDelayed(ahead, 12_000);
            }
            if (tab.loadedAt == 0) tab.loadedAt = SystemClock.elapsedRealtime();
            changed();
        }

        @Override public void onReceivedError(WebView view, WebResourceRequest request, WebResourceError error) {
            if (!request.isForMainFrame()) return;
            String url = request.getUrl().toString();
            if (tab.upgraded == null || !Domains.host(url).equals(tab.upgraded) || !url.startsWith("https://")) {
                tab.erred = true;
                tab.trouble = Net.online ? "page" : "net";
                tab.refreshing = false;
                tab.cover = null;
                Diary.note("page didn't open: " + error.getDescription());
                changed();
                return;
            }
            httpOnly.add(tab.upgraded);
            load(tab, "http://" + url.substring(8));
        }

        @Override public void onReceivedSslError(WebView view, SslErrorHandler handler, SslError error) {
            handler.cancel();
            if (host != null && tab == active) host.say("unsafe");
        }

        @Override public boolean onRenderProcessGone(WebView view, RenderProcessGoneDetail detail) {
            // the pages share one process, so each of them gets this call; every one rebuilds itself when it is needed
            boolean shown = tab == active;
            tab.state = null;
            keepPlace(tab);
            if (tab == mini) offered = Watched.any();
            if (shown && host != null) host.leaveFullscreen();
            drop(tab);
            if (shown && host != null) {
                App.MAIN.post(new Runnable() {
                    @Override public void run() {
                        if (host != null && tab == active) activate(tab);
                    }
                });
            }
            return true;
        }
    }

    private final class Chrome extends WebChromeClient {
        private final Tab tab;

        Chrome(Tab tab) {
            this.tab = tab;
        }

        @Override public void onProgressChanged(WebView view, int progress) {
            tab.progress = progress;
            if (tab == active) changed();
        }

        @Override public void onReceivedIcon(WebView view, Bitmap icon) {
            if (tab.secret) return;
            Icons.keep(Domains.host(view.getUrl()), icon);
            changed();
        }

        @Override public void onReceivedTouchIconUrl(WebView view, String icon, boolean precomposed) {
            String host = Domains.host(view.getUrl());
            if (!tab.secret && icon.startsWith("https://") && !Icons.hasLarge(host)) Icons.fetchLarge(host, icon);
        }

        @Override public void onReceivedTitle(WebView view, String title) {
            tab.title = title;
            changed();
        }

        @Override public void onShowCustomView(View view, CustomViewCallback callback) {
            if (host == null || tab != active) callback.onCustomViewHidden();
            else host.enterFullscreen(view, callback);
        }

        @Override public void onHideCustomView() {
            if (host != null) host.leaveFullscreen();
        }

        @Override public boolean onCreateWindow(WebView view, boolean dialog, boolean gesture, Message result) {
            // windows nobody asked for are ads
            if (!gesture || host == null) return false;
            Tab t = new Tab();
            t.secret = tab.secret;
            t.popupOf = tab.site;
            t.site = tab.site;
            // an address must exist, or the tab would count as the home page
            t.url = "about:blank";
            t.density = host.context().getResources().getConfiguration().densityDpi;
            create(t);
            tabs.add(tabs.indexOf(tab) + 1, t);
            ((WebView.WebViewTransport) result.obj).setWebView(t.view);
            result.sendToTarget();
            activate(t);
            return true;
        }

        @Override public void onCloseWindow(WebView window) {
            close(tab);
        }

        @Override public void onPermissionRequest(final PermissionRequest request) {
            boolean camera = false, sound = false;
            for (String r : request.getResources()) {
                if (r.equals(PermissionRequest.RESOURCE_PROTECTED_MEDIA_ID)) {
                    request.grant(new String[] {r});
                    return;
                }
                camera |= r.equals(PermissionRequest.RESOURCE_VIDEO_CAPTURE);
                sound |= r.equals(PermissionRequest.RESOURCE_AUDIO_CAPTURE);
            }
            if (!camera && !sound || host == null || tab != active) {
                request.deny();
                return;
            }
            host.ask(Domains.host(request.getOrigin().toString()), camera && sound ? "camera+mic" : camera ? "camera" : "mic", new Question() {
                @Override public void answer(boolean yes) {
                    if (yes) request.grant(request.getResources()); else request.deny();
                }
            });
        }

        @Override public void onGeolocationPermissionsShowPrompt(final String origin, final GeolocationPermissions.Callback callback) {
            if (host == null || tab != active) {
                callback.invoke(origin, false, false);
                return;
            }
            host.ask(Domains.host(origin), "location", new Question() {
                @Override public void answer(boolean yes) {
                    callback.invoke(origin, yes, false);
                }
            });
        }

        @Override public boolean onShowFileChooser(WebView view, ValueCallback<Uri[]> result, FileChooserParams params) {
            return host != null && host.pickFiles(result, params);
        }

        @Override public Bitmap getDefaultVideoPoster() {
            return Bitmap.createBitmap(1, 1, Bitmap.Config.ARGB_8888);
        }
    }
}
