package com.reslan.ytone;

import android.os.Build;
import android.webkit.JavascriptInterface;
import android.webkit.WebView;

/** What the app's own interface (assets/ui.html) can do. Only that page gets it. */
public final class UiBridge {
    private final MainActivity screen;

    UiBridge(MainActivity screen) {
        this.screen = screen;
    }

    /** Every order runs on the main thread, in the order it was given. */
    @JavascriptInterface public void run(final String name, final String argument) {
        App.MAIN.post(new Runnable() {
            @Override public void run() {
                screen.order(name, argument);
            }
        });
    }

    @JavascriptInterface public String get(String key) {
        return App.prefs().getString("ui." + key, "");
    }

    @JavascriptInterface public void put(String key, String value) {
        App.prefs().edit().putString("ui." + key, value).apply();
    }

    @JavascriptInterface public String icon(String host) {
        return Icons.get(host);
    }

    @JavascriptInterface public String shot(String tab) {
        String s = Browser.get().shots.get(Integer.valueOf(tab));
        return s == null ? "" : s;
    }

    /** What can be the car's Bluetooth. */
    @JavascriptInterface public String paired() {
        return CarSound.paired().toString();
    }

    @JavascriptInterface public String diary() {
        return Build.MANUFACTURER + " " + Build.MODEL + ", Android " + Build.VERSION.RELEASE + ", WebView "
                + (WebView.getCurrentWebViewPackage() == null ? "?" : WebView.getCurrentWebViewPackage().versionName) + "\n" + Diary.read();
    }

    @JavascriptInterface public String crash() {
        return App.readFile(App.crashFile());
    }
}
