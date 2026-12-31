package com.reslan.ytone;

import android.content.Context;
import android.net.ConnectivityManager;
import android.util.Log;
import android.webkit.WebResourceRequest;
import android.webkit.WebResourceResponse;
import com.reslan.ytone.filter.Compiler;
import com.reslan.ytone.filter.Domains;
import com.reslan.ytone.filter.Engine;
import com.reslan.ytone.filter.Type;
import java.io.BufferedOutputStream;
import java.io.BufferedReader;
import java.io.ByteArrayInputStream;
import java.io.DataOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStreamReader;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.Collections;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicLong;

/** Ad and tracker blocking: which sites it is on for, the filter lists, and the answer to each request. */
final class Shields {
    private static final String TAG = "Dera";
    private static final String RAW = "https://raw.githubusercontent.com/";
    private static final String[] LISTS = {
            RAW + "uBlockOrigin/uAssets/gh-pages/thirdparties/easylist.txt",
            RAW + "uBlockOrigin/uAssets/gh-pages/thirdparties/easyprivacy.txt",
            RAW + "easylist/listear/master/Liste_AR.txt",
            RAW + "uBlockOrigin/uAssets/gh-pages/thirdparties/easylist-cookies.txt",
            RAW + "uBlockOrigin/uAssets/master/filters/filters.txt",
            RAW + "uBlockOrigin/uAssets/master/filters/quick-fixes.txt"};
    private static final long UPDATE_EVERY = TimeUnit.DAYS.toMillis(4);
    /** Fewer rules than this means a broken download, not a real list. */
    private static final int MIN_RULES = 60000;
    private static final byte[] PIXEL = {71, 73, 70, 56, 57, 97, 1, 0, 1, 0, -128, 0, 0, 0, 0, 0, -1, -1, -1, 33, -7, 4, 1, 0, 0, 0, 0, 44, 0,
            0, 0, 0, 1, 0, 1, 0, 0, 2, 2, 68, 1, 0, 59};
    private static final Map<String, String> ANY_ORIGIN = Collections.singletonMap("Access-Control-Allow-Origin", "*");

    private static final CountDownLatch READY = new CountDownLatch(1);
    private static final AtomicBoolean UPDATING = new AtomicBoolean();
    static final AtomicLong total = new AtomicLong();
    private static volatile Engine engine;
    private static volatile boolean enabled = true;
    private static volatile Set<String> off = Collections.emptySet();

    private Shields() {}

    static void start() {
        enabled = App.prefs().getBoolean("shields", true);
        off = new HashSet<String>(App.prefs().getStringSet("shieldsOff", Collections.<String>emptySet()));
        total.set(App.prefs().getLong("blocked", 0));
        new Thread("filters") {
            @Override public void run() {
                engine = loadBest();
                READY.countDown();
                long age = System.currentTimeMillis() - App.prefs().getLong("listsAt", 0);
                ConnectivityManager net = (ConnectivityManager) App.context().getSystemService(Context.CONNECTIVITY_SERVICE);
                if (age > UPDATE_EVERY && !net.isActiveNetworkMetered()) update();
            }
        }.start();
    }

    private static File updated() {
        return new File(App.context().getFilesDir(), "filters.bin");
    }

    private static Engine loadBest() {
        if (updated().exists()) {
            try {
                return Engine.load(new FileInputStream(updated()));
            } catch (IOException e) {
                Log.w(TAG, "updated lists unreadable, using the built-in ones", e);
                updated().delete();
            }
        }
        try {
            return Engine.load(App.context().getAssets().open("filters.bin"));
        } catch (IOException e) {
            throw new IllegalStateException("built-in filter lists unreadable", e);
        }
    }

    /** Downloads the lists and switches to them. Blocks; never call it on the main thread. */
    static boolean update() {
        if (!UPDATING.compareAndSet(false, true)) return false;
        File temp = new File(App.context().getFilesDir(), "filters.tmp");
        try {
            Compiler compiler = new Compiler();
            for (String address : LISTS) {
                HttpURLConnection c = (HttpURLConnection) new URL(address).openConnection();
                c.setConnectTimeout(15000);
                c.setReadTimeout(30000);
                try {
                    if (c.getResponseCode() != 200) throw new IOException(address + ": " + c.getResponseCode());
                    compiler.add(new BufferedReader(new InputStreamReader(c.getInputStream(), StandardCharsets.UTF_8), 1 << 16));
                } finally {
                    c.disconnect();
                }
            }
            if (compiler.size() < MIN_RULES) throw new IOException("only " + compiler.size() + " rules");
            try (DataOutputStream out = new DataOutputStream(new BufferedOutputStream(new FileOutputStream(temp), 1 << 16))) {
                compiler.write(out);
            }
            Engine fresh = Engine.load(new FileInputStream(temp));
            if (!temp.renameTo(updated())) throw new IOException("can't replace the lists");
            engine = fresh;
            App.prefs().edit().putLong("listsAt", System.currentTimeMillis()).apply();
            return true;
        } catch (IOException e) {
            Log.w(TAG, "lists not updated", e);
            temp.delete();
            return false;
        } finally {
            UPDATING.set(false);
        }
    }

    static boolean enabled() {
        return enabled;
    }

    static void setEnabled(boolean on) {
        enabled = on;
        App.prefs().edit().putBoolean("shields", on).apply();
    }

    static boolean on(String host) {
        return enabled && !off.contains(Domains.registrable(host.isEmpty() ? "-" : host));
    }

    static void setSite(String host, boolean on) {
        if (host.isEmpty()) return;
        Set<String> next = new HashSet<String>(off);
        if (on) next.remove(Domains.registrable(host)); else next.add(Domains.registrable(host));
        off = next;
        App.prefs().edit().putStringSet("shieldsOff", next).apply();
    }

    /** The lists load in moments at start; a page opened before that waits rather than showing its ads. */
    static Engine engine() {
        if (engine == null) {
            try {
                READY.await(5, TimeUnit.SECONDS);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
        }
        return engine;
    }

    /** Called on WebView's own threads. @return what to answer instead of loading, or null to load */
    static WebResourceResponse intercept(Tab tab, WebResourceRequest request) {
        // the app's own list has its own pictures, and those under it would be fetched for nobody
        if (tab.covered && isPicture(request.getUrl())) return nothing(Type.IMAGE);
        WebResourceResponse answer = answer(tab.site, request);
        if (answer != null) tab.blocked.incrementAndGet();
        return answer;
    }

    private static boolean isPicture(android.net.Uri u) {
        String host = u.getHost(), path = u.getPath();
        if (host == null || path == null) return false;
        return host.equals("i.ytimg.com") && !path.startsWith("/generate_204") || host.matches("yt\\d\\.(ggpht|googleusercontent)\\.com");
    }

    /** Requests of a site's background worker, which belong to no tab. */
    static WebResourceResponse interceptWorker(WebResourceRequest request) {
        String site = Domains.host(request.getRequestHeaders().get("Referer"));
        return site.isEmpty() ? null : answer(site, request);
    }

    private static WebResourceResponse answer(String site, WebResourceRequest request) {
        String url = request.getUrl().toString();
        if (!url.startsWith("http") || !on(site)) return null;
        Engine e = engine();
        if (e == null) return null;
        Map<String, String> headers = request.getRequestHeaders();
        String accept = headers.get("Accept");
        boolean ajax = headers.containsKey("X-Requested-With") && !App.context().getPackageName().equals(headers.get("X-Requested-With"))
                || accept != null && accept.contains("json");
        int type = Type.guess(url, accept, headers.containsKey("Range"), ajax);
        String source = Domains.host(headers.get("Referer"));
        if (!e.blocks(url, source.isEmpty() ? site : source, type)) return null;
        total.incrementAndGet();
        return nothing(type);
    }

    static boolean blocksPopup(String url, String opener) {
        Engine e = engine();
        return e != null && on(opener) && e.blocks(url, opener, Type.POPUP);
    }

    private static WebResourceResponse nothing(int type) {
        boolean image = type == Type.IMAGE;
        String mime = image ? "image/gif" : type == Type.FRAME ? "text/html" : type == Type.STYLE ? "text/css"
                : type == Type.SCRIPT ? "application/javascript" : "text/plain";
        // a script answered with an error makes some pages say "turn off your blocker"; an empty one doesn't
        boolean ok = image || type == Type.FRAME || type == Type.STYLE || type == Type.SCRIPT;
        return new WebResourceResponse(mime, "utf-8", ok ? 200 : 403, ok ? "OK" : "Blocked", ANY_ORIGIN,
                new ByteArrayInputStream(image ? PIXEL : new byte[0]));
    }

    static void save() {
        App.prefs().edit().putLong("blocked", total.get()).apply();
    }
}
