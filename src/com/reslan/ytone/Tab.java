package com.reslan.ytone;

import android.os.Bundle;
import android.os.SystemClock;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.atomic.AtomicInteger;

/** A tab. Its page (view) comes and goes: only the ones in use keep one, the rest are just an address and a state. */
final class Tab {
    private static int lastId;

    final int id = ++lastId;
    final AtomicInteger blocked = new AtomicInteger();
    /** Host of the page, read by WebView's threads while it loads. */
    volatile String site = "";
    /** Host that opened this tab as a pop-up, until its first address is known to be fine. */
    volatile String popupOf;

    String url = "";
    String title = "";
    boolean desktop;
    /** Private: own storage, and never written down. */
    boolean secret;
    boolean playing;
    /** It has played since it was last asked to begin. */
    boolean heard;
    int progress = 100;
    /** Size of the video that plays or was playing; 0 when there is none, or only sound. */
    int videoWidth, videoHeight;
    /** Colour behind the page of YouTube, as #rrggbb, for the bars next to it. */
    String tint = "";
    /** The bar is wanted over the video's page: the page was swiped. */
    boolean bar;
    /** The app's own buttons are over its video. */
    boolean decked;
    /** Where the video is on its page, from the top, as parts of the page's width. Written by WebView's threads. */
    volatile float playerTop, playerBottom;
    /** Counts the pictures taken of the page, for the tabs view; 0 for none. */
    int shot;
    /** Host of an address moved from http to https, to go back if it doesn't answer. */
    String upgraded;

    /** The video of YouTube that was heard last here, and where it was. */
    String video = "";
    long placeAt;
    /** Where the page has to go on when it comes back: a video, a place in it, and until when that is waited for. Read by WebView's threads. */
    volatile String resumeId = "";
    volatile long resumeAt, resumeTill;
    /** What YouTube puts under the video: [{"i": number, "t": title}]. */
    String related = "[]";
    /** The qualities its video has and the one that is shown: {"v": number, "have": [...], "now": ...}, or "". */
    String levels = "";
    /** Its page looks for something said aloud, and the first video found is played. Read by WebView's threads. */
    volatile boolean pick;
    /** What is repeated on its page: "off", "all" or "part", and from where to where in seconds. */
    String again = "off";
    double againFrom, againTo;

    /** The videos of YouTube's lists that were read here, by the list's name (Browser.listOf); the last few. */
    final Map<String, FrontList> lists = new LinkedHashMap<String, FrontList>(8, .75f, true) {
        @Override protected boolean removeEldestEntry(Map.Entry<String, FrontList> eldest) {
            return size() > 6;
        }
    };
    /** Which of them the page has said since it began, when it began, and when it had loaded; 0 for not yet. */
    final Set<String> read = new HashSet<String>();
    long beganAt, loadedAt;
    /** The page could not be read, so it is shown itself. */
    boolean frontFailed;
    /** ... and was loaded again for that, with its pictures. It stays so until the page is left. */
    volatile boolean plain;
    int fails;
    /** Its page began for someone who isn't signed in to YouTube: it is shown as YouTube made it, without a list of the app's own. */
    boolean stranger;
    /** The app's own list lies over it, so its pictures aren't wanted. Read by WebView's threads. */
    volatile boolean covered;

    /** Which of the places in the bar of YouTube's app this page is, "/" or "/feed/subscriptions"; "" for any other page. */
    String place = "";
    /** The page this one was opened over. The way back leads there. */
    Tab over;
    /** What is shown in its place until it has something of its own to show; null when it has. */
    Cover cover;
    /** The user pulled it down to have it afresh, and it is on its way. */
    boolean refreshing;
    /** Why its page isn't there: "net" without a connection, "page" for anything else, or "". */
    String trouble = "";
    /** The page that is loading now didn't come. */
    boolean erred;
    /** Since when nobody sees it. */
    long leftAt;
    /** The filters over YouTube's front page: [{"t": word, "on": chosen}] */
    String chips = "[]";
    /** The last touch began at the top of its list, with nothing over it. Written by WebView's threads. */
    volatile boolean atTop;

    static final class Cover {
        /** The video that is opened, or "" for a list. */
        final String video, title, channel, still;
        final long at = SystemClock.elapsedRealtime();

        /** @param still the address of its picture, or "" for the one that every video has */
        Cover(String video, String title, String channel, String still) {
            this.video = video;
            this.title = title;
            this.channel = channel;
            this.still = still;
        }
    }

    PageView view;
    Bundle state;
    int density;
    long usedAt;

    void goOnAt(String id, long at) {
        resumeAt = at;
        resumeId = id;
        resumeTill = Long.MAX_VALUE;
    }

    boolean isHome() {
        return url.isEmpty();
    }
}
