package com.reslan.ytone;

import android.content.Context;
import android.net.Uri;
import android.os.Handler;
import android.os.SystemClock;
import android.view.View;
import android.webkit.ValueCallback;
import android.webkit.WebChromeClient;
import android.webkit.WebView;
import java.util.ArrayList;
import java.util.List;

/** Walks through YouTube's app the way a user does, and looks whether what he goes back to is what he left. */
public final class NavTest {
    static final class Screen implements Browser.Host {
        final Phone phone = new Phone();
        boolean car;
        PageView page, small;
        @Override public Context context() { return phone; }
        @Override public boolean inCar() { return car; }
        @Override public void showPage(PageView v, PageView m) { page = v; small = m; }
        @Override public void showBehind(PageView v) {}
        @Override public boolean moving() { return false; }
        @Override public void changed() {}
        @Override public void field(String t) {}
        @Override public void enterFullscreen(View v, WebChromeClient.CustomViewCallback d) {}
        @Override public void leaveFullscreen() {}
        @Override public void say(String k) {}
        @Override public void longPressed(String l, String i) {}
        @Override public void share(String a, String t) {}
        @Override public void hideFloating() {}
        @Override public void deck(String w) {}
        @Override public void found(int c, int n) {}
        @Override public void ask(String s, String w, Browser.Question q) {}
        @Override public boolean pickFiles(ValueCallback<Uri[]> r, WebChromeClient.FileChooserParams p) { return false; }
    }

    static final String T = Browser.TUBE, V = T + "watch?v=";
    static final String A = "aaaaaaaaaa1", B = "aaaaaaaaaa2", C = "aaaaaaaaaa3";
    static int checks;
    static final Browser b = Browser.get();
    static final Screen s = new Screen();

    static void is(Object is, Object wanted, String what) {
        checks++;
        if (!String.valueOf(is).equals(String.valueOf(wanted))) throw new AssertionError(what + ": " + is + ", not " + wanted + "\n" + tabs());
    }

    static String tabs() {
        StringBuilder t = new StringBuilder();
        for (Tab x : b.tabs) t.append(x == b.active ? "* " : x == b.mini ? "m " : "  ").append(x.id).append(' ').append(x.url).append(" place=").append(x.place).append(" over=").append(x.over == null ? "" : x.over.id).append(x.view == null ? " (no page)" : " doc " + (x.view.now() == null ? "-" : x.view.now().document)).append('\n');
        return t.toString();
    }

    static void pass(long ms) { Handler.pass(ms); }
    static String at() { return b.active.url.replace(T, "/"); }
    static int document() { return s.page.now().document; }
    static void start() { App.kept.put("app", "youtube"); b.openStart(true); b.attach(s); pass(1000); is(at(), "/", "start"); }
    static void play(Tab t, String id) { b.onMedia(t, true, "t", "c", ""); b.remember(t, id, "t", "c", 60_000, 600_000); }
    static void video(String id) { b.openVideo(b.active, V + id, "عنوان", "قناة"); is(b.active.cover.video + b.active.cover.title, id + "عنوان", "cover at once"); pass(1000); is(at(), "/watch?v=" + id, "video"); play(b.active, id); is(b.active.cover, null, "cover gone when it plays"); }

    static final String home9;
    static { StringBuilder t = new StringBuilder("["); for (int i = 1; i < 10; i++) t.append(i > 1 ? "," : "").append("{\"i\":\"bbbbbbbbbb").append(i).append("\",\"t\":\"t").append(i).append("\"}"); home9 = t.append("]").toString(); }
    static void read(String list) { b.frontRead(b.active, "/", FrontList.of(list)); }

    static final Runnable[] WALKS = {
        // what the user told: front page, a video, back
        () -> { start(); int home = document(); s.page.scroll = 900; video(A); b.back(); pass(1000); is(at(), "/", "back"); is(document(), home, "same front page"); is(s.page.scroll, 900, "same height"); is(b.mini != null && b.mini.playing, true, "video goes on small");
            video(B); is(b.mini, null, "one video"); is(b.tabs.size(), 2, "pages"); b.back(); pass(500); is(document(), home, "again"); b.partMini(); pass(7000); is(document(), home, "closed"); is(b.tabs.size(), 1, "one page left"); is(b.back(), false, "out"); },
        // the bar instead of the way back
        () -> { start(); int home = document(); video(A); b.goTube("/"); pass(1000); is(document(), home, "front page by the bar"); is(b.mini != null, true, "small"); },
        // places keep what they had
        () -> { start(); int home = document(); s.page.scroll = 500; b.goTube("/feed/subscriptions"); pass(1000); int subs = document(); s.page.scroll = 70; is(at(), "/feed/subscriptions", "subs"); b.goTube("/"); pass(500); is(document() + "@" + s.page.scroll, home + "@500", "home kept"); b.goTube("/feed/subscriptions"); pass(500); is(document() + "@" + s.page.scroll, subs + "@70", "subs kept");
            video(A); b.back(); pass(500); is(document(), subs, "back to where it was chosen"); video(B); b.goTube("/"); pass(500); is(document(), home, "other place from a video"); b.expand(); pass(500); is(at(), "/watch?v=" + B, "large"); b.back(); pass(500); is(document(), home, "the way back is the place last seen"); is(b.back(), false, "out"); },
        // back from a place leads home, then out
        () -> { start(); int home = document(); b.goTube("/feed/library"); pass(1000); is(b.canGoBack(), true, "can"); is(b.back(), true, "home first"); pass(500); is(document(), home, "home"); is(b.canGoBack(), false, "no more"); is(b.back(), false, "out"); },
        // search over home, again from the results, a video from there
        () -> { start(); int home = document(); b.go(T + "results?search_query=x"); pass(1000); int found = document(); is(at(), "/results?search_query=x", "results"); video(A); b.back(); pass(500); is(document(), found, "results kept"); b.closeMini(); b.go(T + "results?search_query=y"); pass(1000); is(at(), "/results?search_query=y", "second search"); is(b.tabs.size(), 2, "in the same page"); b.back(); pass(1000); is(at(), "/results?search_query=x", "first search"); b.back(); pass(500); is(document(), home, "home"); is(b.tabs.size(), 1, "results gone"); },
        // search while a video plays
        () -> { start(); int home = document(); video(A); b.go(T + "results?search_query=x"); pass(1000); is(at(), "/results?search_query=x", "results"); is(b.mini != null && b.mini.playing, true, "goes on small"); b.back(); pass(500); is(document(), home, "home under them"); is(b.mini != null, true, "still small"); b.goTube("/feed/subscriptions"); pass(1000); is(b.mini != null && b.mini.playing, true, "small in another place"); },
        // from a video to its channel and back
        () -> { start(); int home = document(); video(A); b.leaveVideo(b.active, T + "@x"); pass(1000); is(at(), "/@x", "channel"); is(b.mini != null, true, "small"); int ch = document(); video(B); b.back(); pass(500); is(document(), ch, "channel kept"); b.back(); pass(500); is(document(), home, "home"); },
        // a place pressed ends what lay over it
        () -> { start(); int home = document(); b.go(T + "results?search_query=x"); pass(1000); b.goTube("/"); pass(500); is(document(), home, "home"); is(b.tabs.size(), 1, "results gone"); b.go(T + "results?search_query=x"); pass(1000); video(A); b.goTube("/feed/subscriptions"); pass(1000); is(b.tabs.size(), 3, "home, subs, video"); b.back(); pass(500); is(document(), home, "home"); },
        // a channel opened in the list itself, and home pressed
        () -> { start(); int home = document(); s.page.goesTo(T + "@x"); is(b.canGoBack(), true, "can"); b.goTube("/"); pass(500); is(at(), "/", "home"); is(document(), home, "same"); s.page.scroll = 300; b.goTube("/"); pass(500); is(s.page.scroll + "@" + document(), "0@" + home, "up"); b.goTube("/"); pass(1000); is(document() != home, true, "afresh when asked twice"); },
        // the page opened a video by itself after all
        () -> { start(); s.page.goesTo(V + A); is(b.active.place, "", "no place"); play(b.active, A); b.back(); pass(1000); is(at(), "/", "home"); is(b.mini != null, true, "small"); is(b.tabs.size(), 2, "pages"); is(b.active.place, "/", "place"); },
        // the last video, from its card
        () -> { App.kept.clear(); start(); int home = document(); video(A); b.back(); pass(500); b.closeMini(); pass(500); b.goOn(); pass(1000); is(b.active.url.contains(A), true, "last video"); is(b.active.resumeId, A, "at its place"); is(b.tabs.size(), 2, "over home"); b.back(); pass(500); is(document(), home, "home kept"); },
        // away for a while, and for long
        () -> { start(); int home = document(); video(A); b.onMedia(b.active, false, "", "", ""); b.hide(s); pass(20 * 60_000); b.openStart(false); b.attach(s); pass(1000); is(at(), "/watch?v=" + A, "as it was left"); b.back(); pass(500); is(document(), home, "home as well"); b.hide(s); pass(5 * 60 * 60_000L); b.openStart(false); b.attach(s); pass(1000); is(at(), "/", "front page"); is(document() != home, true, "afresh"); is(b.mini, null, "no old video"); is(b.tabs.size(), 1, "one page"); },
        // the app closed and opened while it lives on
        () -> { start(); int home = document(); video(A); b.onMedia(b.active, false, "", "", ""); b.detach(s); pass(60_000); b.openStart(true); b.attach(s); pass(1000); is(at(), "/", "front page"); is(document(), home, "the same"); is(b.tabs.size(), 1, "one page"); is(b.offered, true, "last video offered"); },
        // sound goes on while it is opened again
        () -> { start(); video(A); b.detach(s); pass(60_000); b.openStart(true); b.attach(s); pass(1000); is(at(), "/watch?v=" + A, "the video that plays"); },
        // the process ended: kept is only the front page
        () -> { start(); b.goTube("/feed/subscriptions"); pass(1000); video(A); b.hide(s); String kept = (String) App.kept.get("tabs"); is(kept.contains("subscriptions"), false, "saved: " + kept); is(kept.contains(A) && kept.contains("\"p\":\"/\""), true, "saved " + kept); },
        // Shorts end when they are left, and don't take home with them
        () -> { start(); int home = document(); b.goTube("/shorts"); pass(1000); s.page.goesTo(T + "shorts/" + C); b.onMedia(b.active, true, "s", "", ""); b.goTube("/"); pass(500); is(document(), home, "home"); is(b.soundIsOn(), false, "silent"); is(b.tabs.size(), 1, "gone"); b.goTube("/shorts"); pass(1000); b.back(); pass(500); is(document(), home, "home by back"); is(b.tabs.size(), 1, "gone too"); },
        // looked for from Shorts: they fall silent under it
        () -> { start(); b.goTube("/shorts"); pass(1000); Tab shorts = b.active; b.onMedia(shorts, true, "s", "", ""); b.go(T + "results?search_query=x"); is(shorts.view.orders.contains("'pause'") || shorts.view.orders.contains("\"pause\",null"), true, "paused " + shorts.view.orders); pass(1000); b.onMedia(shorts, false, "", "", ""); b.back(); pass(500); is(b.active, shorts, "back to them"); },
        // an older list under a video, though another was seen later
        () -> { start(); int home = document(); b.go(T + "results?search_query=x"); pass(1000); int found = document(); video(A); b.tabs.get(0).usedAt = Long.MAX_VALUE; b.back(); pass(500); is(document(), found, "the one it was chosen from"); },
        // a link from another app
        () -> { start(); int home = document(); b.openLink("https://youtu.be/" + A); pass(1000); is(b.tabs.size(), 2, "over home"); s.page.goesTo(V + A); play(b.active, A); b.openLink("https://www.youtube.com/watch?v=" + B); pass(1000); is(b.tabs.size(), 2, "same page"); b.back(); pass(500); is(document(), home, "home"); },
        // the queue and Android Auto's player begin from a list
        () -> { start(); int home = document(); b.playQueued(A); pass(1000); is(b.active.url.contains(A), true, "queued"); play(b.active, A); b.back(); pass(500); is(document(), home, "home"); b.playQuietly(B); pass(1000); is(b.mini.url.contains(B), true, "in the small one"); b.closeMini(); b.playQuietly(C); pass(1000); is(b.active.url.contains(C), true, "a new one"); b.back(); pass(500); is(document(), home, "home again"); },
        // without a screen: the lists stay
        () -> { App.kept.clear(); start(); int home = document(); video(A); b.back(); b.closeMini(); b.detach(s); pass(1000); is(b.goOnByItself(), true, "goes on"); pass(1000); b.onMedia(b.active, false, "", "", ""); b.attach(s); pass(500); is(b.active.url.contains(A), true, "the video"); b.back(); pass(500); is(document(), home, "home"); },
        // spoken
        () -> { start(); int home = document(); b.search("كلمة"); pass(1000); is(b.active.url.contains("results"), true, "looks"); b.picked(b.active, B); pass(1000); is(at(), "/watch?v=" + B, "found"); b.back(); pass(500); is(document(), home, "home"); },
        // the car: the same, on another density
        () -> { start(); video(A); Screen c = new Screen(); c.car = true; c.phone.density = 200; b.hide(s); b.attach(c); pass(1000); is(b.active.url.contains(A), true, "the video in the car"); b.back(); pass(1000); is(b.active.place, "/", "home"); int home = c.page.now().document; b.active.lists.put("/", FrontList.of("[{\"i\":\"" + B + "\",\"t\":\"اسم\",\"c\":\"ق\"}]")); b.chooseFront(B); is(b.active.cover.title + b.active.cover.channel, "اسمق", "known from the list"); pass(1000); play(b.active, B); b.back(); pass(500); is(c.page.now().document, home, "same list"); },
        // no more pages than the phone has room for; those whose list the app has go first, and the list stays
        () -> { start(); read(home9); int home = document(); for (String p : new String[] {"/feed/subscriptions", "/feed/library", "/feed/history"}) { b.goTube(p); pass(1000); } b.go(T + "results?search_query=x"); pass(1000); video(A); is(WebView.alive <= 4, true, "pages alive " + WebView.alive); b.back(); pass(500); is(b.active.url.contains("results"), true, "results"); b.goTube("/"); is(b.active.lists.get("/").items.size(), 9, "the list is here at once"); pass(1000); is(document() != home, true, "its page came back"); is(b.active.lists.get("/").items.size(), 9, "and the list stays"); },
        // a list the app couldn't read is kept as a page
        () -> { start(); int home = document(); for (String p : new String[] {"/feed/library", "/feed/history"}) { b.goTube(p); pass(1000); } b.go(T + "results?search_query=x"); pass(1000); video(A); is(WebView.alive <= 4, true, "pages alive"); b.back(); b.goTube("/"); pass(1000); is(document(), home, "home kept"); },
        // small phones keep fewer
        () -> { Phone.total = 4L << 30; start(); read(home9); b.goTube("/feed/library"); pass(1000); video(A); is(WebView.alive, 2, "two"); b.back(); pass(1000); is(at(), "/feed/library", "library"); is(b.mini != null && b.mini.playing, true, "video goes on"); },
        // nobody saw them for long, and then the phone runs short
        () -> { start(); read(home9); b.goTube("/feed/library"); pass(1000); is(WebView.alive, 2, "both"); is(b.tabs.get(1).view.orders.contains("\"rest\",true"), true, "rests " + b.tabs.get(1).view.orders); pass(11 * 60_000); is(WebView.alive, 1, "let go"); b.goTube("/"); pass(1000); is(at(), "/", "comes back"); is(b.active.lists.get("/").items.size(), 9, "with its list"); is(b.active.view.orders.contains("\"rest\",true"), false, "awake"); },
        () -> { start(); b.goTube("/feed/subscriptions"); pass(1000); Phone.left = 20; b.easeMemory(); is(WebView.alive, 2, "what can't be made again stays while it can"); Phone.poor = true; b.easeMemory(); Phone.poor = false; is(WebView.alive, 1, "let go"); b.goTube("/"); pass(1000); is(at(), "/", "comes back"); },
        // the small video closed by mistake
        () -> { start(); int home = document(); video(A); Tab v = b.active; b.back(); pass(500); b.partMini(); b.onMedia(v, false, "", "", ""); is(b.mini, null, "gone"); is(s.small, null, "not on the screen"); pass(2000); b.takeBack(); is(b.mini, v, "back"); is(v.view.orders.get(v.view.orders.size() - 1), "\"play\",null", "goes on"); pass(20_000); is(b.mini, v, "stays"); b.partMini(); pass(7000); is(b.tabs.size(), 1, "closed for good"); b.takeBack(); is(b.mini, null, "too late"); is(document(), home, "home"); },
        () -> { start(); video(A); Tab v = b.active; b.back(); pass(500); b.partMini(); video(B); is(b.tabs.contains(v), false, "another video ends the wait"); b.takeBack(); is(at(), "/watch?v=" + B, "nothing comes back over it"); },
        // no connection: said, and loaded by itself afterwards
        () -> { WebView.offline = true; Net.online = false; start(); is(b.active.trouble, "net", "says why"); b.goTube("/feed/library"); pass(1000); is(b.active.trouble, "net", "here too"); WebView.offline = false; Net.online = true; b.netChanged(); pass(1000); is(b.active.trouble, "", "came by itself"); b.goTube("/"); pass(1000); is(b.active.trouble, "", "home too"); is(at(), "/", "home"); },
        // a list pulled down without one keeps what it had
        () -> { start(); read(home9); WebView.offline = true; Net.online = false; b.refresh(b.active); pass(1000); is(b.active.refreshing, false, "stops"); is(b.active.lists.get("/").items.size(), 9, "list kept"); },
        // the app tries itself, and leaves everything as it was
        () -> { start(); read(home9); int home = document(); s.page.scroll = 400; video(A); b.back(); pass(500); String[] said = {""}; Check c = new Check(x -> said[0] = x); c.begin(true); for (int i = 0; i < 200 && c.on(); i++) { pass(500); if (b.active.url.equals(T) && b.active.place.isEmpty() && b.active.loadedAt > 0) b.frontRead(b.active, "/", FrontList.of(home9)); if (b.active.url.contains("watch")) b.onMedia(b.active, !b.active.view.orders.contains("\"pause\",null"), "t", "c", ""); }
            is(c.on(), false, "ends"); is(said[0].contains("\"on\":false"), true, "said"); is(said[0].contains("\"k\":\"pause\",\"ok\":1"), true, said[0]); is(said[0].contains("\"k\":\"read\",\"ok\":1,\"d\":\"9\""), true, "read: " + said[0]); is(said[0].contains("\"k\":\"subs\""), true, "subscriptions too"); is(document() + "@" + s.page.scroll, home + "@400", "home as it was"); is(b.tabs.size(), 1, "nothing left"); is(b.checking, false, "over"); },
        // with videos that were seen before, a quicker way to open them is tried too
        () -> { start(); read(home9); int home = document(); Watched.note(B, V + B, "b", "c", 590_000, 600_000); Watched.note(C, V + C, "b", "c", 590_000, 600_000); video(A); b.back(); pass(500); String[] said = {""}; Check c = new Check(x -> said[0] = x); c.begin(true); for (int i = 0; i < 300 && c.on(); i++) { pass(500); if (b.active.url.equals(T) && b.active.place.isEmpty() && b.active.loadedAt > 0) b.frontRead(b.active, "/", FrontList.of(home9)); if (b.active.url.contains("watch")) { String last = ""; for (String o : b.active.view.orders) if (o.startsWith("\"pause\"") || o.startsWith("\"trial\"") || o.startsWith("\"play\"")) last = o; b.onMedia(b.active, !last.startsWith("\"pause\""), "t", "c", ""); } }
            is(c.on(), false, "ends"); is(said[0].contains("\"k\":\"faster\""), true, said[0]); is(c.report().contains("trial-state"), true, "both ways"); is(document(), home, "home as it was"); },
        // a mix opens as one, and a page that couldn't be read twice stays a page
        () -> { start(); b.active.lists.put("/", FrontList.of("[{\"i\":\"" + B + "\",\"t\":\"مزيج\",\"x\":\"RDabc\"}]")); Tab home = b.active; b.chooseFront(B); is(b.active.url.endsWith(B + "&list=RDabc"), true, b.active.url); b.back(); for (int i = 1; i < 4; i++) { home.plain = true; home.fails = i; is(b.wantsFront(home), false, "a page"); b.goTube("/feed/library"); pass(500); b.goTube("/"); pass(500); is(home.plain, i >= 2, "tried again " + i); } },
        // which list is another one: what stands at the top must not change by itself
        () -> { java.util.function.BiFunction<Integer, Integer, String> l = (from, to) -> { StringBuilder t = new StringBuilder("["); for (int i = from; i < to; i++) t.append(i > from ? "," : "").append(String.format("{\"i\":\"id%09d\",\"t\":\"t\"}", i)); return t.append("]").toString(); };
            FrontList a = FrontList.of(l.apply(0, 30)), more = FrontList.of(l.apply(0, 60)), fewer = FrontList.of(l.apply(3, 30)), other = FrontList.of(l.apply(100, 130)), both = a.followedBy(other);
            is(more.isAnother(a), false, "more of it"); is(fewer.isAnother(a), false, "some left out"); is(other.isAnother(a), true, "other videos"); is(both.items.size(), 60, "one after the other"); is(other.isAnother(both), true, "its end isn't its beginning"); is(a.isAnother(FrontList.NONE), false, "after nothing"); is(other.placeOf(both, 45), 15, "in the second part"); is(other.placeOf(both, 10), -1, "in the first"); },
        // pulled down
        () -> { start(); int home = document(); is(b.canRefresh(), false, "not without a finger at the top"); b.active.atTop = true; is(b.canRefresh(), true, "at the top"); b.refresh(b.active); is(b.active.refreshing, true, "spins"); pass(1000); is(b.active.refreshing, false, "done"); is(document() != home, true, "afresh"); video(A); b.active.atTop = true; is(b.canRefresh(), false, "not on a video"); },
        // not signed in: YouTube's own page from the first moment, nothing read or kept; signed in, all pages begin anew with the app's lists
        () -> { App.kept.put("front", home9); android.webkit.CookieManager.kept = "PREF=1; VISITOR=SID"; start(); Tab home = b.active; is(home.stranger, true, "nobody"); is(b.wantsFront(home), false, "YouTube's own page"); is(App.kept.get("front"), null, "nothing of another one");
            int first = document(); video(A); is(b.active.stranger, true, "the video too"); b.back(); pass(500); is(document(), first, "back as it was"); b.goTube("/feed/subscriptions"); pass(500); Tab subs = b.active; is(subs.stranger, true, "subscriptions"); int before = subs.view.now().document, old = home.view == null ? 0 : home.view.now().document;
            android.webkit.CookieManager.kept = "SAPISID=x; PREF=1"; b.refresh(b.active); pass(1500); is(subs.stranger || home.stranger, false, "somebody"); is(b.wantsFront(home), true, "the app's list"); is(subs.view.now().document != before, true, "anew"); if (old > 0) is(home.view.now().document != old, true, "the other too");
            read(home9); b.goTube("/"); pass(500); int mine = document(); read(home9); is(home.lists.containsKey("/"), true, "read"); pass(1000); is(document(), mine, "once only");
            android.webkit.CookieManager.kept = null; b.refresh(b.active); pass(1500); is(home.stranger, true, "signed out"); is(home.lists.isEmpty(), true, "the lists went too"); is(App.kept.get("front"), null, "and what was kept"); },
        // another site from a description, and back
        () -> { start(); int home = document(); video(A); b.open("https://a.com/", false); pass(1000); b.showTube(true); pass(500); is(b.active.url.contains("youtube"), true, "YouTube"); while (b.back()) pass(500); is(document(), home, "home"); },
        // the other way of the app is as it was
        () -> { App.kept.put("app", "browser"); App.kept.put("start", "home"); b.openStart(true); b.attach(s); pass(500); b.go("https://a.com/"); pass(500); is(b.active.url, "https://a.com/", "site"); b.go(V + A); pass(500); is(b.active.url, V + A, "in place"); is(b.tabs.size(), 1, "one tab"); is(b.back(), true, "back"); pass(500); is(b.active.url, "https://a.com/", "site again"); },
    };

    public static void main(String[] a) {
        int n = Integer.parseInt(a[0]);
        if (n >= WALKS.length) { System.out.print("-"); return; }
        WALKS[n].run();
        // nothing is left behind by what comes later
        pass(60_000);
        System.out.print(checks);
    }
}
