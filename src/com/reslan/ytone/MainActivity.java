package com.reslan.ytone;

import android.Manifest;
import android.animation.Animator;
import android.animation.AnimatorListenerAdapter;
import android.animation.ValueAnimator;
import android.annotation.SuppressLint;
import android.app.Activity;
import android.app.AppOpsManager;
import android.app.DownloadManager;
import android.app.PictureInPictureParams;
import android.app.role.RoleManager;
import android.content.ActivityNotFoundException;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.pm.ActivityInfo;
import android.content.pm.PackageManager;
import android.content.pm.ShortcutInfo;
import android.content.pm.ShortcutManager;
import android.content.res.Configuration;
import android.graphics.Color;
import android.graphics.Insets;
import android.graphics.Outline;
import android.graphics.Rect;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.Icon;
import android.graphics.drawable.InsetDrawable;
import android.media.AudioManager;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.SystemClock;
import android.os.Process;
import android.util.Log;
import android.util.Rational;
import android.view.Display;
import android.view.Gravity;
import android.view.HapticFeedbackConstants;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewOutlineProvider;
import android.view.WindowInsets;
import android.view.WindowInsetsController;
import android.view.WindowManager;
import android.view.animation.DecelerateInterpolator;
import android.webkit.RenderProcessGoneDetail;
import android.webkit.ValueCallback;
import android.webkit.WebChromeClient;
import android.webkit.WebResourceRequest;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.TextView;
import android.widget.Toast;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Iterator;
import java.util.List;
import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

/** A screen of the browser, on the phone or on the car: the page, the interface over it, and full screen video over both. */
public final class MainActivity extends Activity implements Browser.Host {
    /** Asks for the browser as it is, unlike opening the app from its icon. */
    static final String SHOW = "com.reslan.ytone.SHOW";
    /** From the menu of the app's icon. */
    private static final String GO_ON = "com.reslan.ytone.GO_ON", VOICE_SEARCH = "com.reslan.ytone.VOICE", SUBSCRIPTIONS = "com.reslan.ytone.SUBSCRIPTIONS";
    private boolean voiceWaits;
    /** Coming back sooner than this is going on with the same thing, not starting. */
    private static final long SHORT_BREAK = 10 * 60 * 1000;
    private static final int FILL = ViewGroup.LayoutParams.MATCH_PARENT;
    /** Sizes the interface is drawn for (assets/ui.html). */
    private static final int DOCK = 60, RAIL = 76, MINI = 56, CARD = 72, FLOAT = 72;

    private final Browser browser = Browser.get();
    private FrameLayout root, pages;
    private PageView.FullScreen full;
    private WebView ui;
    private boolean uiReady, pushing;
    private FrameLayout stage;
    private String mode = "full:dock", pipState = "";
    private int pageTheme;
    /** Lies over the small video: its buttons, and the fingers that open it or throw it away. */
    private FrameLayout miniBox;
    private ImageView miniPlay;
    /** In the small floating window. */
    private boolean small;
    /** The small window was put away with its headphones button, so the sound goes on without it. */
    private boolean listening;
    private WebChromeClient.CustomViewCallback fullDone;
    private boolean started;
    private Browser.Question question;
    private String questionAbout;
    private ValueCallback<Uri[]> picking;
    private static final int PICK = 1, PERMISSION = 2, ROLE = 3, BLUETOOTH = 4;

    @SuppressLint({"SetJavaScriptEnabled", "AddJavascriptInterface"})
    /** The pages take light or dark from the theme of their screen. */
    private void pageTheme() {
        boolean night = (getResources().getConfiguration().uiMode & Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES;
        int now = Settings.theme().equals("dark") || !Settings.theme().equals("light") && night ? R.style.Theme_Dera : R.style.Theme_Dera_Light;
        if (now == pageTheme) return;
        boolean first = pageTheme == 0;
        pageTheme = now;
        setTheme(now);
        if (!first) browser.themeChanged();
    }

    @Override protected void onCreate(Bundle saved) {
        pageTheme();
        super.onCreate(saved);
        getWindow().setDecorFitsSystemWindows(false);
        FrameLayout stage = new FrameLayout(this);
        this.stage = stage;
        colour(App.prefs().getString("chrome", "#000000 dark"));
        root = new FrameLayout(this);
        pages = new FrameLayout(this);
        ui = new WebView(this);
        ui.setBackgroundColor(Color.TRANSPARENT);
        ui.setOverScrollMode(View.OVER_SCROLL_NEVER);
        ui.setVerticalScrollBarEnabled(false);
        ui.getSettings().setJavaScriptEnabled(true);
        ui.getSettings().setTextZoom(100);
        ui.addJavascriptInterface(new UiBridge(this), "App");
        ui.setWebViewRenderProcessClient(Browser.HANGS);
        ui.setWebViewClient(new WebViewClient() {
            @Override public boolean shouldOverrideUrlLoading(WebView view, WebResourceRequest request) {
                return true;
            }

            @Override public boolean onRenderProcessGone(WebView view, RenderProcessGoneDetail detail) {
                recreate();
                return true;
            }
        });
        full = new PageView.FullScreen(this);
        full.setBackgroundColor(Color.BLACK);
        full.setVisibility(View.GONE);
        full.slide = slides();
        pages.addOnLayoutChangeListener(new View.OnLayoutChangeListener() {
            @Override public void onLayoutChange(View v, int l, int t, int r, int b, int ol, int ot, int or, int ob) {
                if (r - l == or - ol && b - t == ob - ot) return;
                pages.post(new Runnable() {
                    @Override public void run() {
                        if (posed != null && posed == browser.mini && mover == null && !held && !small) pose();
                    }
                });
            }
        });
        root.addView(pages, new FrameLayout.LayoutParams(FILL, FILL));
        root.addView(ui, new FrameLayout.LayoutParams(FILL, FILL));
        stage.addView(root, new FrameLayout.LayoutParams(FILL, FILL));
        stage.addView(full, new FrameLayout.LayoutParams(FILL, FILL));
        root.setOnApplyWindowInsetsListener(new View.OnApplyWindowInsetsListener() {
            @Override public WindowInsets onApplyWindowInsets(View v, WindowInsets insets) {
                Insets i = insets.getInsets(WindowInsets.Type.systemBars() | WindowInsets.Type.displayCutout() | WindowInsets.Type.ime());
                v.setPadding(i.left, i.top, i.right, i.bottom);
                return WindowInsets.CONSUMED;
            }
        });
        setContentView(stage);
        ui.loadUrl("file:///android_asset/ui.html");
        if (saved == null) openFrom(getIntent(), true, true);
        shortcuts();
    }

    @Override protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        openFrom(intent, browser.away() > SHORT_BREAK, false);
    }

    /** @param anew the app was closed, rather than left for a while */
    private void openFrom(Intent intent, boolean starting, boolean anew) {
        String action = intent == null ? null : intent.getAction();
        if (GO_ON.equals(action) || VOICE_SEARCH.equals(action) || SUBSCRIPTIONS.equals(action)) {
            if (!browser.isShownBy(this)) browser.attach(this);
            if (GO_ON.equals(action)) {
                if (!browser.goOnNow()) Toast.makeText(this, R.string.no_last, Toast.LENGTH_SHORT).show();
            } else if (SUBSCRIPTIONS.equals(action)) {
                if (Settings.tube()) browser.goTube("/feed/subscriptions");
                else browser.go(Browser.TUBE + "feed/subscriptions");
            } else {
                voiceWaits = true;
                if (uiReady) askAloud();
            }
            return;
        }
        if (!Intent.ACTION_VIEW.equals(action)) {
            if (starting && !SHOW.equals(action)) browser.openStart(anew);
            return;
        }
        Uri address = intent.getData();
        String scheme = address == null ? null : address.getScheme();
        if (!"http".equals(scheme) && !"https".equals(scheme)) return;
        if (!browser.isShownBy(this)) browser.attach(this);
        browser.openLink(address.toString());
    }

    private void askAloud() {
        voiceWaits = false;
        ui.evaluateJavascript("UI.voice()", null);
    }

    /** What a long press on the app's icon offers. */
    private void shortcuts() {
        ShortcutManager m = getSystemService(ShortcutManager.class);
        if (m == null) return;
        try {
            m.setDynamicShortcuts(Arrays.asList(shortcut(GO_ON, R.string.cut_go, R.mipmap.cut_go, 0), shortcut(VOICE_SEARCH, R.string.cut_voice, R.mipmap.cut_voice, 1),
                    shortcut(SUBSCRIPTIONS, R.string.cut_subs, R.mipmap.cut_subs, 2)));
        } catch (IllegalStateException | IllegalArgumentException e) {
            Log.w("Dera", "no shortcuts", e);
        }
    }

    private ShortcutInfo shortcut(String action, int name, int icon, int rank) {
        return new ShortcutInfo.Builder(this, action).setShortLabel(getString(name)).setIcon(Icon.createWithResource(this, icon)).setRank(rank)
                .setIntent(new Intent(action, null, this, MainActivity.class)).build();
    }

    @Override protected void onResume() {
        super.onResume();
        browser.settled();
    }

    @Override protected void onStart() {
        super.onStart();
        started = true;
        listening = false;
        Diary.note(inCar() ? "screen shown, car" : "screen shown");
        screenChanged();
    }

    /** Behind the bars of the phone, in the colour of the interface. */
    private void colour(String chrome) {
        stage.setBackgroundColor(Color.parseColor(chrome.substring(0, 7)));
        WindowInsetsController c = stage.getWindowInsetsController();
        int dark = WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS | WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS;
        if (c != null) c.setSystemBarsAppearance(chrome.endsWith("light") ? dark : 0, dark);
    }

    private void screenChanged() {
        pageTheme();
        browser.attach(this);
        // the car's screen goes on when the phone in the pocket is locked; the phone's own stays private
        setShowWhenLocked(inCar());
        keyboardChanged();
        bars();
    }

    @Override protected void onStop() {
        started = false;
        if (check != null) check.stop();
        Diary.note("screen gone");
        stopListening();
        browser.hide(this);
        super.onStop();
    }

    /* ---------- floating window ---------- */

    /** Whose video goes along when the app is left. */
    private Tab floater() {
        return browser.mini != null ? browser.mini : browser.active;
    }

    private boolean floatsByItself() {
        Tab t = floater();
        return Settings.floating() && !browser.soundOnly && !inCar() && t != null && t.playing && t.videoWidth > 0;
    }

    private PictureInPictureParams floatingParams() {
        Tab t = floater();
        // Android refuses shapes longer than 2.39 to 1
        double ratio = t.videoWidth > 0 && t.videoHeight > 0 ? Math.max(0.42, Math.min(2.38, (double) t.videoWidth / t.videoHeight)) : 16 / 9.0;
        PictureInPictureParams.Builder b = new PictureInPictureParams.Builder().setAspectRatio(new Rational((int) Math.round(ratio * 1000), 1000))
                .setActions(PlaybackService.floatingActions(this, t.playing, getMaxNumPictureInPictureActions()));
        if (Build.VERSION.SDK_INT >= 31) b.setAutoEnterEnabled(floatsByItself());
        return b.build();
    }

    /** Since Android 12 the system itself turns the app into the window when the user leaves; it has to know beforehand. */
    private void prepareFloating() {
        Tab t = floater();
        String now = t == null ? "" : floatsByItself() + " " + t.playing + " " + t.videoWidth + "x" + t.videoHeight;
        if (now.equals(pipState) || now.isEmpty()) return;
        pipState = now;
        if (canFloat()) setPictureInPictureParams(floatingParams());
    }

    private boolean canFloat() {
        return getPackageManager().hasSystemFeature(PackageManager.FEATURE_PICTURE_IN_PICTURE);
    }

    @Override protected void onUserLeaveHint() {
        super.onUserLeaveHint();
        if (Build.VERSION.SDK_INT < 31 && floatsByItself() && canFloat()) floatNow();
    }

    private boolean floatNow() {
        try {
            return enterPictureInPictureMode(floatingParams());
        } catch (IllegalStateException e) {
            Diary.note("no small window: " + e);
            return false;
        }
    }

    @Override public void hideFloating() {
        if (!small) return;
        listening = true;
        Diary.note("sound only");
        // Android puts a small window sent to the back away, and keeps the app as it is
        if (!moveTaskToBack(true)) finish();
        else root.postDelayed(new Runnable() {
            @Override public void run() {
                // not on this phone; without a screen the pages and their sound go on as well
                if (listening && isInPictureInPictureMode()) {
                    Diary.note("small window stayed, closing the screen");
                    finish();
                }
            }
        }, 1500);
    }

    /** The button. When it doesn't work, it says why. */
    private void floatOnRequest() {
        AppOpsManager ops = getSystemService(AppOpsManager.class);
        if (inCar()) {
            say("phoneOnly");
        } else if (ops.unsafeCheckOpNoThrow(AppOpsManager.OPSTR_PICTURE_IN_PICTURE, Process.myUid(), getPackageName()) != AppOpsManager.MODE_ALLOWED) {
            say("pipBlocked");
            outside(new Intent("android.settings.PICTURE_IN_PICTURE_SETTINGS", Uri.parse("package:" + getPackageName())));
        } else if (!canFloat() || !floatNow()) {
            say("pipNone");
        }
    }

    @Override public void onPictureInPictureModeChanged(boolean nowSmall, Configuration c) {
        super.onPictureInPictureModeChanged(nowSmall, c);
        small = nowSmall;
        if (small) listening = false;
        Diary.note(small ? "small window" : started ? "small window opened up" : "small window closed");
        browser.setSmall(small);
        ui.setVisibility(small ? View.GONE : View.VISIBLE);
        if (small) pages.setLayoutParams(new FrameLayout.LayoutParams(FILL, FILL));
        else layout(mode);
        if (browser.mini == null) browser.command(browser.active, "pip", small);
        else if (browser.mini.view != null) miniFloats(small);
        if (!small) changed();
        // the small window was closed, rather than opened up again
        if (!small && !started && !listening) browser.mediaCommand("pause");
    }

    @Override protected void onDestroy() {
        if (small) browser.setSmall(false);
        browser.detach(this);
        lower();
        root.removeView(ui);
        ui.destroy();
        super.onDestroy();
    }

    /** A move between the phone and the car changes the density too, and Android then starts this screen again instead. */
    @Override public void onConfigurationChanged(Configuration c) {
        super.onConfigurationChanged(c);
        if (started && browser.isShownBy(this)) screenChanged();
    }

    @Override public void onWindowFocusChanged(boolean focused) {
        super.onWindowFocusChanged(focused);
        if (focused) bars();
    }

    /** In the car the whole screen is ours; on the phone only while a video fills it. */
    private void bars() {
        WindowInsetsController c = getWindow().getInsetsController();
        if (c == null) return;
        c.setSystemBarsBehavior(WindowInsetsController.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE);
        if (inCar() || full.getVisibility() == View.VISIBLE) c.hide(WindowInsets.Type.systemBars());
        else c.show(WindowInsets.Type.systemBars());
    }

    /** With our keyboard on, the phone's must not come up as well. */
    private void keyboardChanged() {
        if (browser.ownKeyboard) getWindow().addFlags(WindowManager.LayoutParams.FLAG_ALT_FOCUSABLE_IM);
        else getWindow().clearFlags(WindowManager.LayoutParams.FLAG_ALT_FOCUSABLE_IM);
    }

    @SuppressWarnings("deprecation") // the replacement can't ask the interface first
    @Override public void onBackPressed() {
        if (full.getVisibility() == View.VISIBLE && !lifted) {
            leaveFullscreen();
            return;
        }
        ui.evaluateJavascript("!!(window.UI&&UI.back())", new ValueCallback<String>() {
            @Override public void onReceiveValue(String handled) {
                if (!"true".equals(handled) && !browser.back()) moveTaskToBack(true);
            }
        });
    }

    /* ---------- orders from the interface ---------- */

    void order(String name, String a) {
        if (isDestroyed()) return;
        Tab tab = browser.active;
        switch (name) {
            case "ready":
                uiReady = true;
                push();
                if (voiceWaits) askAloud();
                break;
            case "layout": layout(a); break;
            case "go": browser.go(a); break;
            case "voice": listen(a); break;
            case "voiceStop": stopListening(); break;
            // a link opened from a private page stays private; a new empty tab is an ordinary one
            case "new": if (a.isEmpty()) browser.open("", false); else browser.open(a); break;
            case "private": browser.open(a, true); break;
            case "find": if (tab.view != null) tab.view.findAllAsync(a); break;
            case "findNext": if (tab.view != null) tab.view.findNext(a.equals("true")); break;
            case "findEnd": if (tab.view != null) tab.view.clearMatches(); break;
            case "reader": reader(tab, false); break;
            case "download": if (tab.view != null) browser.download(tab, a, null, null); break;
            case "downloads": outside(new Intent(DownloadManager.ACTION_VIEW_DOWNLOADS)); break;
            case "share": send(a); break;
            case "targets": targets(); break;
            case "undo": {
                int at = a.indexOf(' ');
                final String which = a.substring(0, at);
                snack(a.substring(at + 1), new Runnable() {
                    @Override public void run() {
                        if (uiReady) ui.evaluateJavascript("UI.undo(" + Integer.parseInt(which) + ")", null);
                    }
                });
                break;
            }
            case "check": checkItself(a); break;
            case "answer": answer(a.equals("true")); break;
            case "defaultBrowser": askToBeDefault(); break;
            case "pip": floatOnRequest(); break;
            case "speed": browser.command(browser.watching(), "speed", Double.parseDouble(a)); break;
            case "over": browser.openOver(Browser.TUBE + a.substring(1)); break;
            case "snap": browser.snap(tab); changed(); break;
            case "chrome":
                App.prefs().edit().putString("chrome", a).apply();
                colour(a);
                break;
            case "toast": Toast.makeText(this, a, Toast.LENGTH_SHORT).show(); break;
            case "select": if (find(a) != null) browser.activate(find(a)); break;
            case "close": if (find(a) != null) browser.close(find(a)); break;
            case "back": browser.back(); break;
            case "forward": if (tab.view != null) tab.view.goForward(); break;
            case "reload": if (tab.view != null) tab.view.reload(); break;
            case "stop": if (tab.view != null) tab.view.stopLoading(); break;
            case "home": browser.home(); break;
            case "site": browser.setSite(a.equals("true")); break;
            case "desktop":
                tab.desktop = a.equals("true");
                browser.applySettings();
                if (tab.view != null) tab.view.reload();
                changed();
                break;
            case "set": set(a); break;
            case "page":
                int cut = a.indexOf(':');
                browser.command(tab, a.substring(0, cut), a.substring(cut + 1));
                break;
            case "clear":
                browser.clearData();
                say("cleared");
                break;
            case "update": updateLists(); break;
            case "copy": getSystemService(ClipboardManager.class).setPrimaryClip(ClipData.newPlainText("Dera", a)); break;
            case "icons":
                try {
                    JSONArray pages = new JSONArray(a);
                    for (int i = 0; i < pages.length(); i++) Icons.fetchMissing(pages.getString(i));
                } catch (JSONException e) {
                    Log.w("Dera", "icons", e);
                }
                break;
            case "sleep": browser.setSleep(a); break;
            case "tube": browser.showTube(true); break;
            case "tubeGo":
                // there already: up first, then afresh
                if (!frontUp() || !a.equals(Browser.listOf(tab))) browser.goTube(a);
                else if (!front.toTop()) refreshFront();
                break;
            case "goOn": browser.goOn(); changed(); break;
            case "exit":
                if (!inCar()) break;
                browser.quit();
                finishAndRemoveTask();
                break;
            case "noOffer":
                browser.offered = false;
                changed();
                break;
            case "soundOnly": browser.setSoundOnly(a.equals("true")); break;
            case "voiceModel":
                if (a.equals("get")) VoiceModel.get();
                else if (a.equals("getStrong")) VoiceModel.getStrong();
                else if (a.equals("stop")) VoiceModel.stop();
                else if (a.equals("removeStrong")) VoiceModel.removeStrong();
                else {
                    if (Settings.voiceOnly()) browser.setVoiceOnly(false);
                    VoiceModel.remove();
                }
                break;
            case "voiceStrong": browser.setVoiceStrong(a.equals("true")); break;
            case "voiceOnly": browser.setVoiceOnly(a.equals("true")); break;
            case "queueFirst": case "queueLast":
                try {
                    Queue.add(a, name.equals("queueFirst"));
                } catch (JSONException e) {
                    Log.w("Dera", "queue", e);
                }
                browser.queueChanged();
                break;
            case "queueSet":
                Queue.set(a);
                browser.queueChanged();
                break;
            case "media": browser.mediaCommand(a); break;
            case "seekTo": browser.seek(Math.round(Double.parseDouble(a) * 1000)); break;
            case "choose": browser.choose(a); break;
            case "scroll":
                if (frontUp()) front.page(Integer.parseInt(a));
                else browser.command(tab, "scroll", Integer.parseInt(a));
                break;
            case "queuePlay": browser.playQueued(a); break;
            case "again": browser.command(browser.watching(), "again", a); break;
            case "phoneSound": outside(new Intent(android.provider.Settings.ACTION_SOUND_SETTINGS)); break;
            case "carSound": carSound(a.equals("true")); break;
            case "car":
                App.prefs().edit().putString("car", a.substring(0, a.indexOf('='))).putString("carName", a.substring(a.indexOf('=') + 1)).apply();
                changed();
                break;
            case "forgetCrash": App.crashFile().delete(); break;
            default: throw new IllegalArgumentException("unknown order " + name);
        }
    }

    private Tab find(String id) {
        return browser.byId(Integer.parseInt(id));
    }

    private void set(String a) {
        int cut = a.indexOf('=');
        String key = a.substring(0, cut), value = a.substring(cut + 1);
        switch (key) {
            case "shields":
                Shields.setEnabled(value.equals("true"));
                if (browser.active.view != null) browser.active.view.reload();
                break;
            case "fill": case "keyboard": case "theme": case "start": case "app": case "qWifi": case "qData": case "qCar": case "captions": case "plain": case "hidden": App.prefs().edit().putString(key, value).apply(); break;
            case "zoom": App.prefs().edit().putInt(key, Integer.parseInt(value)).apply(); break;
            case "dark": case "forget": case "floating": case "thrift": case "noShorts": case "deck": case "sponsor": case "slides": case "hideSeen": case "noPreviews": case "carMedia": case "carFront": case "phoneFront": App.prefs().edit().putBoolean(key, value.equals("true")).apply(); break;
            default: throw new IllegalArgumentException("unknown setting " + key);
        }
        browser.applySettings();
        if (key.equals(inCar() ? "carFront" : "phoneFront") && value.equals("false") && browser.active.covered) {
            browser.active.covered = false;
            browser.retry();
        }
        if (key.equals("carMedia")) CarMedia.listen(value.equals("true"));
        pageTheme();
        if (key.equals("app") && Settings.tube()) browser.showTube(false);
        keyboardChanged();
        changed();
    }

    /** The setting for the car's Bluetooth needs to know which one is the car's. */
    private void carSound(boolean on) {
        if (on && Build.VERSION.SDK_INT >= 31 && checkSelfPermission(Manifest.permission.BLUETOOTH_CONNECT) != PackageManager.PERMISSION_GRANTED) {
            if (inCar()) say("phoneOnly");
            else requestPermissions(Build.VERSION.SDK_INT >= 33 ? new String[] {Manifest.permission.BLUETOOTH_CONNECT, Manifest.permission.POST_NOTIFICATIONS}
                    : new String[] {Manifest.permission.BLUETOOTH_CONNECT}, BLUETOOTH);
            return;
        }
        App.prefs().edit().putBoolean("carSound", on).apply();
        CarSound.listen(on);
        push();
        if (on && Settings.car().isEmpty() && uiReady) ui.evaluateJavascript("UI.pickCar()", null);
    }

    private void reader(final Tab tab, final boolean loaded) {
        if (tab.view == null) return;
        tab.view.evaluateJavascript((loaded ? App.asset("readability.js") : "") + ";window.__deraCmd?__deraCmd('reader'):'none'", new ValueCallback<String>() {
            @Override public void onReceiveValue(String result) {
                if ("\"load\"".equals(result) && !loaded) reader(tab, true);
                else if (!"\"on\"".equals(result) && !"\"off\"".equals(result)) say("noReader");
            }
        });
    }

    /** Screens of other apps open on the phone only. */
    private void outside(Intent intent) {
        if (inCar()) {
            say("phoneOnly");
            return;
        }
        try {
            startActivity(intent);
        } catch (ActivityNotFoundException e) {
            Log.w("Dera", "nothing opens " + intent, e);
        }
    }

    private void askToBeDefault() {
        RoleManager roles = getSystemService(RoleManager.class);
        if (inCar()) say("phoneOnly");
        else if (roles.isRoleHeld(RoleManager.ROLE_BROWSER)) say("isDefault");
        else if (roles.isRoleAvailable(RoleManager.ROLE_BROWSER)) startActivityForResult(roles.createRequestRoleIntent(RoleManager.ROLE_BROWSER), ROLE);
    }

    /* ---------- files and permissions for sites ---------- */

    @Override public boolean pickFiles(ValueCallback<Uri[]> result, WebChromeClient.FileChooserParams params) {
        if (inCar()) {
            say("phoneOnly");
            return false;
        }
        if (picking != null) picking.onReceiveValue(null);
        picking = result;
        Intent intent = params.createIntent();
        intent.putExtra(Intent.EXTRA_ALLOW_MULTIPLE, params.getMode() == WebChromeClient.FileChooserParams.MODE_OPEN_MULTIPLE);
        try {
            startActivityForResult(intent, PICK);
            return true;
        } catch (ActivityNotFoundException e) {
            picking = null;
            return false;
        }
    }

    @Override protected void onActivityResult(int request, int result, Intent data) {
        super.onActivityResult(request, result, data);
        if (request != PICK || picking == null) return;
        ValueCallback<Uri[]> to = picking;
        picking = null;
        ClipData many = result == RESULT_OK && data != null ? data.getClipData() : null;
        if (many == null) {
            to.onReceiveValue(WebChromeClient.FileChooserParams.parseResult(result, data));
            return;
        }
        Uri[] files = new Uri[many.getItemCount()];
        for (int i = 0; i < files.length; i++) files[i] = many.getItemAt(i).getUri();
        to.onReceiveValue(files);
    }

    @Override public void ask(String site, String what, Browser.Question q) {
        if (question != null) question.answer(false);
        question = q;
        questionAbout = what;
        if (uiReady && started) ui.evaluateJavascript("UI.ask(" + JSONObject.quote(site) + "," + JSONObject.quote(what) + ")", null);
        else answer(false);
    }

    private void answer(boolean yes) {
        if (question == null) return;
        List<String> missing = new ArrayList<String>();
        if (yes) {
            if (questionAbout.contains("camera")) missing.add(Manifest.permission.CAMERA);
            if (questionAbout.contains("mic")) missing.add(Manifest.permission.RECORD_AUDIO);
            if (questionAbout.equals("location")) missing.add(Manifest.permission.ACCESS_FINE_LOCATION);
            for (Iterator<String> i = missing.iterator(); i.hasNext(); ) {
                if (checkSelfPermission(i.next()) == PackageManager.PERMISSION_GRANTED) i.remove();
            }
        }
        if (missing.isEmpty()) {
            finishQuestion(yes);
        } else if (inCar()) {
            say("phoneOnly");
            finishQuestion(false);
        } else {
            if (questionAbout.equals("location")) missing.add(Manifest.permission.ACCESS_COARSE_LOCATION);
            requestPermissions(missing.toArray(new String[0]), PERMISSION);
        }
    }

    @Override public void onRequestPermissionsResult(int request, String[] permissions, int[] results) {
        super.onRequestPermissionsResult(request, permissions, results);
        if (request == BLUETOOTH) {
            if (results.length > 0 && results[0] == PackageManager.PERMISSION_GRANTED) carSound(true);
            else say("noBluetooth");
            return;
        }
        if (request == VOICE) {
            if (results.length > 0 && results[0] == PackageManager.PERMISSION_GRANTED) listen(voiceLanguage);
            else heardUi("denied", "");
            return;
        }
        if (request != PERMISSION || question == null) return;
        boolean all = results.length > 0, any = false;
        for (int r : results) {
            all &= r == PackageManager.PERMISSION_GRANTED;
            any |= r == PackageManager.PERMISSION_GRANTED;
        }
        // an approximate location is a yes too
        finishQuestion(questionAbout.equals("location") ? any : all);
    }

    private void finishQuestion(boolean yes) {
        Browser.Question q = question;
        question = null;
        q.answer(yes);
    }

    private void updateLists() {
        new Thread("lists") {
            @Override public void run() {
                final boolean ok = Shields.update();
                App.MAIN.post(new Runnable() {
                    @Override public void run() {
                        say(ok ? "updated" : "notUpdated");
                        changed();
                    }
                });
            }
        }.start();
    }

    /**
     * "dock" (bar under the page) or "rail" (bar at its left), "full:dock" or "full:rail" (interface over everything, the
     * page where it was), "mini" (only the button that brings the bar back), or "keys:height" (keyboard under the page).
     */
    private void layout(String mode) {
        this.mode = mode;
        if (small) return;
        // a menu over a video that fills the phone; what lies under the video stays as it is
        if (full.getVisibility() == View.VISIBLE && mode.startsWith("full:")) {
            lift();
            return;
        }
        lower();
        FrameLayout.LayoutParams u = new FrameLayout.LayoutParams(FILL, FILL), p = new FrameLayout.LayoutParams(FILL, FILL);
        if (mode.endsWith("dock")) {
            p.bottomMargin = dp(DOCK);
            u.gravity = Gravity.BOTTOM;
            if (mode.equals("dock")) u.height = dp(DOCK);
        } else if (mode.endsWith("rail")) {
            p.leftMargin = dp(RAIL);
            u.gravity = Gravity.LEFT;
            if (mode.equals("rail")) u.width = dp(RAIL);
        } else if (mode.endsWith("over")) {
            // the page ends above the bar: it keeps things of its own at its bottom, such as the playlist that is playing.
            // What is being read doesn't move, because the page is held at its top.
            p.bottomMargin = dp(DOCK);
            u.gravity = Gravity.BOTTOM;
            if (mode.equals("over")) u.height = dp(DOCK);
        } else if (mode.equals("card")) {
            // the last video, offered over the page just above the bar
            p.bottomMargin = dp(DOCK);
            u.gravity = Gravity.BOTTOM;
            u.height = dp(DOCK + CARD);
        } else if (mode.equals("float")) {
            // the car: one button over the page, and only as much of ours as it needs, or the rest would take touches
            u.width = u.height = dp(FLOAT);
            u.gravity = Gravity.BOTTOM | Gravity.LEFT;
        } else if (mode.equals("stage")) {
            // the car: a video has it all, and our buttons lie over it
        } else if (mode.endsWith("bare")) {
            // the page has the whole screen; "full:bare" is something of ours over it
        } else if (mode.equals("mini")) {
            u.width = u.height = dp(MINI);
            u.gravity = Gravity.BOTTOM | Gravity.LEFT;
        } else if (mode.startsWith("keys:")) {
            u.height = p.bottomMargin = dp(Integer.parseInt(mode.substring(5)));
            u.gravity = Gravity.BOTTOM;
        } else {
            throw new IllegalArgumentException("unknown layout " + mode);
        }
        // touching the keyboard must not take the cursor out of the page
        boolean typing = mode.startsWith("keys:");
        ui.setFocusable(!typing);
        ui.setFocusableInTouchMode(!typing);
        ui.setVisibility(mode.equals("bare") ? View.GONE : View.VISIBLE);
        ui.setLayoutParams(u);
        pages.setLayoutParams(p);
    }

    /** The interface lies over the video that fills the screen, rather than under it. */
    private boolean lifted;

    private void lift() {
        ui.setVisibility(View.VISIBLE);
        if (lifted) return;
        lifted = true;
        root.removeView(ui);
        stage.addView(ui, new FrameLayout.LayoutParams(FILL, FILL));
    }

    private void lower() {
        if (!lifted) return;
        lifted = false;
        stage.removeView(ui);
        root.addView(ui, 1, new FrameLayout.LayoutParams(FILL, FILL));
    }

    @Override public void deck(String what) {
        if (!uiReady || small) return;
        // it has to know first whether the video fills the screen
        push();
        ui.evaluateJavascript("UI.deck(" + JSONObject.quote(what) + ")", null);
    }

    private int dp(int v) {
        return Math.round(v * getResources().getDisplayMetrics().density);
    }

    /* ---------- Browser.Host ---------- */

    @Override public Context context() {
        return this;
    }

    @Override public boolean inCar() {
        Display d = getDisplay();
        return d != null && d.getDisplayId() != Display.DEFAULT_DISPLAY;
    }

    @Override public void showPage(PageView view, PageView mini) {
        if (posed != null && view != null && posed.view == view && mini == null) {
            // under a finger that pulls it down: that decides
            if (held) return;
            if (frontUp() && behind == null) behind = frontTab;
            view.passive = false;
            if (miniBox != null) pages.removeView(miniBox);
            if (started && !small && shrunk > 0) {
                // the small video grows back over what is behind it, which goes when it has arrived
                if (mover == null || movingTo != 0) slide(0);
                return;
            }
            stopMoving();
            posed = null;
        } else if (posed != null && posed.view != view && posed.view != mini) {
            stopMoving();
            posed = null;
        }
        behind = null;
        for (int i = pages.getChildCount() - 1; i >= 0; i--) {
            View v = pages.getChildAt(i);
            if (v != view && v != mini && v != miniBox && v != front && v != cover && v != spinner && v != trouble) pages.removeViewAt(i);
        }
        // a page that stays where it is keeps its picture: taking it out and putting it back would show
        if (view != null) {
            showBehind(view);
            view.pull = inCar() ? null : pullOf(view);
            view.touchBegins = inCar() ? pageTouched : null;
        }
        if (mini != null && view != null && mini.getParent() != pages) {
            // taken back after it was closed: it is in its corner at once
            if (mini.getParent() instanceof ViewGroup) ((ViewGroup) mini.getParent()).removeView(mini);
            pages.addView(mini, new FrameLayout.LayoutParams(FILL, FILL));
            stopMoving();
            posed = browser.mini;
            shrunk = 1;
        }
        miniChanged();
        frontChanged();
        coverChanged();
    }

    /* ---------- until a page can be seen ---------- */

    private Cover cover;

    private void coverChanged() {
        Tab t = browser.active;
        troubleChanged(t);
        Tab.Cover now = small || t == null || t.view == null || t.view.getParent() != pages || frontUp() && behind == null ? null : t.cover;
        if (t != null && t.playerBottom > t.playerTop && t.cover == null) playerTop = t.playerTop;
        if (cover != null && cover.of != now) {
            final Cover old = cover;
            cover = null;
            // one that makes room for another must not shine through it
            if (now != null || t == null || t.view == null) {
                pages.removeView(old);
            } else {
                old.setClickable(false);
                old.animate().alpha(0).setDuration(160).withEndAction(new Runnable() {
                    @Override public void run() {
                        pages.removeView(old);
                    }
                });
            }
        }
        if (now != null && cover == null) {
            cover = new Cover(this, now, playerTop, pageTheme != R.style.Theme_Dera_Light, inCar());
            pages.addView(cover, pages.indexOfChild(t.view) + 1, new FrameLayout.LayoutParams(FILL, FILL));
        }
        spinnerChanged(t);
    }

    private Trouble trouble;

    /** A page that didn't open says so in the app's own words. */
    private void troubleChanged(Tab t) {
        String why = small || t == null || t.view == null || t.view.getParent() != pages || frontUp() && behind == null ? "" : t.trouble;
        if (trouble != null && (!trouble.why.equals(why) || pages.indexOfChild(trouble) != pages.indexOfChild(t.view) + 1)) {
            pages.removeView(trouble);
            trouble = null;
        }
        if (why.isEmpty() || trouble != null) return;
        trouble = new Trouble(this, why, pageTheme != R.style.Theme_Dera_Light || inCar(), new Runnable() {
            @Override public void run() {
                browser.retry();
            }
        });
        pages.addView(trouble, pages.indexOfChild(t.view) + 1, new FrameLayout.LayoutParams(FILL, FILL));
    }

    /** Where YouTube had its last video on the page, for the picture of the next one. */
    private float playerTop;

    /* ---------- pulling a list down to have it afresh ---------- */

    private static final int REFRESH = 90;
    private ProgressBar spinner;
    private boolean refreshPulled;

    private void spinnerChanged(Tab t) {
        if (refreshPulled || t != null && t.refreshing && !small || spinner == null || spinner.getParent() == null) return;
        final ProgressBar old = spinner;
        spinner = null;
        old.animate().scaleX(0).scaleY(0).setDuration(140).withEndAction(new Runnable() {
            @Override public void run() {
                pages.removeView(old);
            }
        });
    }

    private void pullSpinner(float by) {
        if (spinner == null) {
            spinner = new ProgressBar(this);
            GradientDrawable disc = new GradientDrawable();
            disc.setShape(GradientDrawable.OVAL);
            boolean dark = pageTheme != R.style.Theme_Dera_Light;
            disc.setColor(dark ? 0xFF2B2B2B : Color.WHITE);
            spinner.setBackground(disc);
            spinner.setIndeterminateTintList(android.content.res.ColorStateList.valueOf(dark ? Color.WHITE : 0xFF0F0F0F));
            spinner.setPadding(dp(8), dp(8), dp(8), dp(8));
            spinner.setElevation(dp(4));
            pages.addView(spinner, new FrameLayout.LayoutParams(dp(42), dp(42), Gravity.TOP | Gravity.CENTER_HORIZONTAL));
        }
        // slower the further it goes
        float part = by / dp(REFRESH);
        spinner.setTranslationY(-dp(44) + dp(90) * (part < 1 ? part : 1 + (1 - 1 / part) * .5f));
        spinner.setAlpha(Math.min(1, part * .9f + .1f));
    }

    /* ---------- YouTube's lists in the car, drawn by the app over the page itself ---------- */

    /** How long the page may take to say what is on it: after it has loaded, and altogether. */
    private static final long READ_WITHIN = 10_000, LOAD_WITHIN = 45_000;
    private static final Rect ALMOST_NOTHING = new Rect(0, 0, 1, 1);
    private Front front;
    /** What is under a video that is on its way: its list has to be there while it is uncovered. */
    private Tab behind, frontTab;
    /** The page that lies under it. It works on, but only a dot of it is drawn. */
    private PageView covered;
    /** Whose list is waited for, which, and since when. */
    private Tab asked;
    private String askedFor;
    private long askedAt;

    /** @return the name of the list to show, or null for the page itself */
    private String frontWanted(final Tab t) {
        if (small || t != null && t.plain || !Settings.tube() || !(inCar() ? Settings.carFront() : Settings.phoneFront()) || t == null || t.view == null || t.view.getParent() != pages) return null;
        if (t.stranger && !inCar()) return null;
        String name = Browser.listOf(t);
        if (name == null || !inCar() && !name.equals("/") && !name.equals("/feed/subscriptions")) return null;
        long now = SystemClock.elapsedRealtime();
        if (asked != t || !name.equals(askedFor) || t.beganAt > askedAt) {
            asked = t;
            askedFor = name;
            askedAt = now;
        }
        // one that was read before stays, whatever the page does
        if (!t.read.contains(name) && !t.frontFailed && !t.lists.containsKey(name) && t.trouble.isEmpty() && (t.loadedAt > 0 && now - Math.max(t.loadedAt, askedAt) > READ_WITHIN || now - askedAt > LOAD_WITHIN)) {
            t.frontFailed = true;
            // its pictures were left out while nobody saw them
            if (t.covered) {
                t.covered = false;
                t.plain = true;
                t.fails++;
                t.view.post(new Runnable() {
                    @Override public void run() {
                        if (t.view != null) t.view.reload();
                    }
                });
            }
            Diary.note("list not read, so the page is shown itself: " + name.split(" ")[0]);
        }
        return t.frontFailed ? null : name;
    }

    private final Runnable frontCheck = new Runnable() {
        @Override public void run() {
            if (!isDestroyed() && browser.isShownBy(MainActivity.this)) frontChanged();
        }
    };

    private void frontChanged() {
        Tab t = behind != null ? behind : browser.active;
        String name = frontWanted(t);
        if (covered != null && (name == null || covered != t.view)) {
            // one that was made small in the meantime has a shape of its own
            if (posed == null || posed.view != covered) covered.setClipBounds(null);
            // it became something else than a list, and is looked at
            if (t != null && t.view == covered) t.covered = false;
            covered = null;
        }
        if (name == null) {
            if (t == null || !t.frontFailed) asked = null;
            if (front != null) pages.removeView(front);
            return;
        }
        FrontList list = t.lists.get(name);
        boolean fresh = list != null && t.read.contains(name);
        if (list == null) list = name.equals("/") ? lastFront() : FrontList.NONE;
        if (list.items.isEmpty() && !t.trouble.isEmpty()) {
            // nothing to show instead of the page that didn't come
            if (front != null) pages.removeView(front);
            if (covered != null) covered.setClipBounds(null);
            covered = null;
            t.covered = false;
            return;
        }
        if (front != null && front instanceof CarFront != inCar()) {
            pages.removeView(front);
            front = null;
        }
        if (front == null) {
            front = inCar() ? new CarFront(this, frontOwner) : new PhoneFront(this, frontOwner);
            Diary.note("list on the screen " + (SystemClock.elapsedRealtime() - Process.getStartElapsedRealtime()) + " ms after the app began, " + list.items.size() + " videos");
        }
        frontTab = t;
        if (front.getParent() == null) pages.addView(front, pages.indexOfChild(t.view) + 1, new FrameLayout.LayoutParams(FILL, FILL));
        front.colours(pageTheme != R.style.Theme_Dera_Light);
        front.show(name, titleOf(name), list, fresh, !t.lists.containsKey(name));
        if (front instanceof PhoneFront) ((PhoneFront) front).filters(name.equals("/") ? t.chips : "[]");
        // nobody tells when nothing comes
        ui.removeCallbacks(frontCheck);
        if (!fresh) ui.postDelayed(frontCheck, 1000);
        covered = t.view;
        t.covered = true;
        covered.setClipBounds(ALMOST_NOTHING);
    }

    private FrontList lastFront = FrontList.NONE;
    private String lastFrontText = "";

    /** What the front page had the last time the app was open. It is asked for with every change of the page. */
    private FrontList lastFront() {
        String now = App.prefs().getString("front", "[]");
        if (!now.equals(lastFrontText)) {
            lastFrontText = now;
            lastFront = FrontList.of(now);
        }
        return lastFront;
    }

    private String titleOf(String name) {
        return name.equals("/") ? "" : name.equals("/feed/subscriptions") ? getString(R.string.cut_subs) : name.equals("/feed/history") ? getString(R.string.history) : name.substring("/results ".length());
    }

    private boolean frontUp() {
        return front != null && front.getParent() == pages;
    }

    private final CarFront.Owner frontOwner = new CarFront.Owner() {
        @Override public void frontTouched() {
            if (inCar()) pageTouched.run();
        }

        @Override public void frontChosen(String video) {
            browser.chooseFront(video);
        }

        @Override public void frontHeld(String video) {
            longPressed(Browser.TUBE + "watch?v=" + video, "");
        }

        @Override public void frontMenu(FrontList.Item x) {
            if (!uiReady) return;
            try {
                linkUi(Browser.TUBE + "watch?v=" + x.id, "", new JSONObject().put("n", x.channel).put("h", x.path.isEmpty() ? "" : Uri.decode(x.path.substring(1)).toLowerCase(java.util.Locale.ROOT)).put("t", x.title).toString());
            } catch (JSONException e) {
                throw new IllegalStateException(e);
            }
        }

        @Override public void frontPlace(String path) {
            browser.openOver(Browser.TUBE + path.substring(1));
        }

        @Override public void frontSearch() {
            if (!uiReady) return;
            // the keyboard comes for what has the focus, and that was the list
            ui.requestFocus();
            ui.evaluateJavascript("UI.search()", null);
            ui.postDelayed(new Runnable() {
                @Override public void run() {
                    getSystemService(android.view.inputmethod.InputMethodManager.class).showSoftInput(ui, 0);
                }
            }, 120);
        }

        @Override public void frontVoice() {
            if (uiReady) askAloud();
        }

        @Override public void frontChip(int at) {
            browser.command(browser.active, "chip", at);
        }

        @Override public void frontPulled(float by, boolean over) {
            if (!over) {
                refreshPulled = true;
                pullSpinner(by);
                return;
            }
            refreshPulled = false;
            if (by >= dp(REFRESH)) {
                front.performHapticFeedback(HapticFeedbackConstants.CONTEXT_CLICK);
                refreshFront();
            } else {
                spinnerChanged(browser.active);
            }
        }

        @Override public void frontWantsMore() {
            browser.command(browser.active, "more", null);
        }
    };

    private void refreshFront() {
        front.expectHere();
        pullSpinner(dp(REFRESH));
        spinner.animate().translationY(dp(60)).setDuration(160);
        browser.refresh(browser.active);
    }

    /** The buttons in the car come back with the first touch. */
    private final Runnable pageTouched = new Runnable() {
        @Override public void run() {
            if (uiReady) ui.evaluateJavascript("UI.touched()", null);
        }
    };

    @Override public void showBehind(PageView view) {
        whole(view);
        view.setVisibility(View.VISIBLE);
        if (view.getParent() == pages) return;
        if (view.getParent() instanceof ViewGroup) ((ViewGroup) view.getParent()).removeView(view);
        pages.addView(view, 0, new FrameLayout.LayoutParams(FILL, FILL));
    }

    /* ---------- the video made small ----------
       Its page keeps its size. It is moved, scaled and cut down to the video like a picture, so nothing has to be laid out
       or drawn again on the way, and the video goes on moving. */

    /** The tab whose page is small, or on its way; null when there is none. */
    private Tab posed;
    /** How far it is: 0 for the whole screen, 1 for the corner. */
    private float shrunk, movingTo;
    /** How far a finger has pulled it out of its corner, and how far it has to go from its place on the page. */
    private float offX, offY, travel = 1;
    private ValueAnimator mover;
    /** A finger holds it. */
    private boolean held;
    private final Rect cut = new Rect();
    private float cutRadius;
    private final ViewOutlineProvider cutOut = new ViewOutlineProvider() {
        @Override public void getOutline(View view, Outline outline) {
            outline.setRoundRect(cut, cutRadius);
        }
    };

    @Override public boolean moving() {
        return posed != null && (mover != null || held);
    }

    private static void whole(PageView v) {
        if (!v.passive && v.getClipBounds() == null) return;
        v.passive = false;
        v.setClipBounds(null);
        v.setClipToOutline(false);
        v.setOutlineProvider(ViewOutlineProvider.BACKGROUND);
        v.setElevation(0);
        v.setScaleX(1);
        v.setScaleY(1);
        v.setTranslationX(0);
        v.setTranslationY(0);
        v.setAlpha(1);
    }

    /** Puts the page where it is on its way. */
    private void pose() {
        PageView v = posed == null ? null : posed.view;
        if (v == null || v.getWidth() == 0) return;
        float width = v.getWidth(), top = posed.playerTop * width, bottom = posed.playerBottom * width;
        if (bottom - top < width / 5) bottom = top + width * 9 / 16;
        float corner = inCar() ? Math.min(dp(220), width * .3f) : Math.min(dp(280), width * .58f), little = Math.min(corner / width, corner * .8f / (bottom - top));
        float x = pages.getWidth() - dp(10) - width * little, y = room() - dp(10) - (bottom - top) * little;
        float p = shrunk, scale = 1 + (little - 1) * p, close = Math.min(1, p * 1.5f);
        travel = Math.max(1, y - top);
        v.setPivotX(0);
        v.setPivotY(0);
        v.setScaleX(scale);
        v.setScaleY(scale);
        v.setTranslationX(x * p + offX);
        v.setTranslationY((y - top * little) * p + offY);
        cut.set(0, Math.round(top * close), Math.round(width), Math.round(v.getHeight() + (bottom - v.getHeight()) * close));
        cutRadius = dp(12) * p / scale;
        v.setClipBounds(cut);
        v.setOutlineProvider(cutOut);
        v.setClipToOutline(true);
        v.invalidateOutline();
        v.setElevation(dp(8) * p);
        if (miniBox == null || miniBox.getParent() != pages) return;
        int w = Math.round(width * little), h = Math.round((bottom - top) * little), left = Math.round(x), above = Math.round(y);
        FrameLayout.LayoutParams now = (FrameLayout.LayoutParams) miniBox.getLayoutParams();
        if (now.width != w || now.height != h || now.leftMargin != left || now.topMargin != above) {
            FrameLayout.LayoutParams next = new FrameLayout.LayoutParams(w, h, Gravity.TOP | Gravity.LEFT);
            next.leftMargin = left;
            next.topMargin = above;
            miniBox.setLayoutParams(next);
        }
        miniBox.setTranslationX(offX);
        miniBox.setTranslationY(offY);
    }

    /** Where the pages end once the bar is there. It comes while the video is on its way, and must not move its goal. */
    private int room() {
        int bar = inCar() || "1".equals(App.prefs().getString("ui.tubeCollapsed", "")) ? 0 : dp(DOCK);
        return root.getHeight() - root.getPaddingTop() - root.getPaddingBottom() - bar;
    }

    private void stopMoving() {
        ValueAnimator m = mover;
        mover = null;
        if (m != null) m.cancel();
        held = false;
        shrunk = offX = offY = 0;
    }

    private void slide(float to) {
        ValueAnimator old = mover;
        mover = null;
        if (old != null) old.cancel();
        held = false;
        movingTo = to;
        final float from = shrunk, fromX = offX, fromY = offY, goal = to;
        final ValueAnimator m = ValueAnimator.ofFloat(0, 1);
        mover = m;
        m.setDuration(Math.max(140, Math.round(280 * Math.abs(to - from))));
        m.setInterpolator(new DecelerateInterpolator(1.7f));
        m.addUpdateListener(new ValueAnimator.AnimatorUpdateListener() {
            @Override public void onAnimationUpdate(ValueAnimator a) {
                if (mover != m) return;
                float f = (Float) a.getAnimatedValue();
                shrunk = from + (goal - from) * f;
                offX = fromX * (1 - f);
                offY = fromY * (1 - f);
                pose();
            }
        });
        m.addListener(new AnimatorListenerAdapter() {
            @Override public void onAnimationEnd(Animator a) {
                if (mover != m) return;
                mover = null;
                if (goal == 0) {
                    PageView v = posed == null ? null : posed.view;
                    posed = null;
                    if (v != null) whole(v);
                }
                browser.arrived();
            }
        });
        m.start();
    }

    /** Pulling YouTube's video down makes it small, and pulling a list down loads it afresh. */
    private PageView.Pull pullOf(final PageView view) {
        return new PageView.Pull() {
            private float pulled;

            @Override public boolean mayStart(float x, float y) {
                Tab t = browser.active;
                if (small || t == null || t.view != view || full.getVisibility() == View.VISIBLE) return false;
                if (browser.canRefresh() && !t.refreshing && view.getScrollY() <= dp(1)) {
                    refreshPulled = true;
                    pulled = 0;
                    return true;
                }
                if (!browser.canShrink()) return false;
                float at = y / view.getWidth();
                if (at < t.playerTop || at >= t.playerBottom) return false;
                stopMoving();
                posed = t;
                held = true;
                behind = browser.uncover();
                frontChanged();
                pose();
                return true;
            }

            @Override public void moved(float by) {
                if (refreshPulled) {
                    pulled = by;
                    pullSpinner(by);
                    return;
                }
                if (!held) return;
                shrunk = Math.min(1, by / travel);
                pose();
            }

            @Override public void ended(boolean letGoLow) {
                if (refreshPulled) {
                    refreshPulled = false;
                    // the finger may have been taken away by something else
                    if (pulled >= dp(REFRESH) && letGoLow) {
                        view.performHapticFeedback(HapticFeedbackConstants.CONTEXT_CLICK);
                        spinner.animate().translationY(dp(28)).setDuration(160);
                        browser.refresh(browser.active);
                    } else {
                        spinnerChanged(browser.active);
                    }
                    return;
                }
                if (!held) return;
                held = false;
                if (letGoLow && browser.canShrink() && browser.active.view == view) browser.shrink();
                else slide(0);
            }
        };
    }

    /** Makes the screen agree with the browser about the small video. */
    private void miniChanged() {
        Tab m = browser.mini;
        if (m == null || m.view == null) {
            if (miniBox != null) pages.removeView(miniBox);
            if (posed != null && posed != browser.active) {
                // it was closed
                stopMoving();
                posed = null;
            }
            return;
        }
        // in the floating window outside the app it is all there is
        if (small || m.view.getParent() != pages) return;
        if (posed != m) {
            stopMoving();
            posed = m;
        }
        m.view.passive = true;
        if (mover == null && !held) {
            if (shrunk < 1 && started && pages.getWidth() > 0) {
                slide(1);
            } else {
                shrunk = 1;
                if (miniBox == null) miniBox = miniBox();
                if (miniBox.getParent() != pages) {
                    miniBox.setAlpha(0);
                    pages.addView(miniBox, new FrameLayout.LayoutParams(1, 1));
                    miniBox.animate().alpha(1).setDuration(120);
                }
                pose();
            }
        }
        if (miniPlay == null) return;
        miniPlay.setImageResource(m.playing ? R.drawable.ic_pause : R.drawable.ic_play);
        miniPlay.setContentDescription(getString(m.playing ? R.string.pause : R.string.play));
    }

    /** The window outside the app is too small for a cut-out: there the page is whole, and shows its video alone. */
    private void miniFloats(boolean now) {
        PageView behind = browser.active == null ? null : browser.active.view;
        if (now) {
            stopMoving();
            posed = null;
            if (miniBox != null) pages.removeView(miniBox);
            whole(browser.mini.view);
        }
        if (behind != null) behind.setVisibility(now ? View.INVISIBLE : View.VISIBLE);
        browser.command(browser.mini, "pip", now);
        if (now) return;
        posed = browser.mini;
        shrunk = 1;
        miniChanged();
    }

    private void partMini() {
        browser.partMini();
        snack(getString(R.string.mini_closed), new Runnable() {
            @Override public void run() {
                browser.takeBack();
            }
        });
    }

    private Snack snack;

    private void snack(String what, Runnable undo) {
        if (snack == null) snack = new Snack(root);
        snack.show(what, mode.contains("dock") || mode.contains("over") || mode.equals("card") ? dp(DOCK) : 0, undo);
    }

    private FrameLayout miniBox() {
        final FrameLayout box = new FrameLayout(this);
        box.setElevation(dp(9));
        box.setOutlineProvider(null);
        box.setContentDescription(getString(R.string.expand));
        ImageView close = miniButton(Gravity.TOP | Gravity.RIGHT);
        close.setImageResource(R.drawable.ic_close);
        close.setContentDescription(getString(R.string.close));
        close.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View b) {
                partMini();
            }
        });
        miniPlay = miniButton(Gravity.TOP | Gravity.LEFT);
        miniPlay.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View b) {
                if (browser.mini != null) browser.command(browser.mini, browser.mini.playing ? "pause" : "play", null);
            }
        });
        box.addView(close);
        box.addView(miniPlay);
        box.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View b) {
                browser.expand();
            }
        });
        box.setOnTouchListener(new View.OnTouchListener() {
            private float fromX, fromY;

            @Override public boolean onTouch(View b, MotionEvent e) {
                if (browser.mini == null || posed != browser.mini || mover != null) return true;
                float dx = e.getRawX() - fromX, dy = e.getRawY() - fromY;
                boolean up = dy < 0 && -dy > Math.abs(dx);
                switch (e.getActionMasked()) {
                    case MotionEvent.ACTION_DOWN:
                        fromX = e.getRawX();
                        fromY = e.getRawY();
                        held = true;
                        break;
                    case MotionEvent.ACTION_MOVE:
                        if (!held) break;
                        // upwards it grows under the finger; any other way it is being thrown out
                        shrunk = up ? 1 - Math.min(1, -dy / travel) : 1;
                        offX = up ? 0 : dx;
                        offY = up ? 0 : Math.max(0, dy);
                        for (int i = 0; i < box.getChildCount(); i++) box.getChildAt(i).setAlpha(up ? Math.max(0, 1 - (1 - shrunk) * 6) : 1);
                        pose();
                        break;
                    case MotionEvent.ACTION_UP:
                    case MotionEvent.ACTION_CANCEL:
                        if (!held) break;
                        held = false;
                        for (int i = 0; i < box.getChildCount(); i++) box.getChildAt(i).setAlpha(1);
                        if (e.getActionMasked() == MotionEvent.ACTION_CANCEL) {
                            slide(1);
                        } else if (Math.abs(dx) < dp(8) && Math.abs(dy) < dp(8)) {
                            offX = offY = 0;
                            box.performClick();
                        } else if (up && -dy > dp(40)) {
                            browser.expand();
                        } else if (!up && (dy > dp(40) || Math.abs(dx) > dp(90))) {
                            partMini();
                        } else {
                            slide(1);
                        }
                        break;
                    default:
                }
                return true;
            }
        });
        return box;
    }

    /* ---------- sliding on a video that fills the phone ---------- */

    private LinearLayout level;
    private ImageView levelSign;
    private TextView levelText;
    private float levelNow;
    private final Runnable levelGone = new Runnable() {
        @Override public void run() {
            level.setVisibility(View.GONE);
        }
    };

    private PageView.FullScreen.Slide slides() {
        return new PageView.FullScreen.Slide() {
            private final AudioManager audio = getSystemService(AudioManager.class);

            @Override public boolean begins(boolean right) {
                if (inCar() || small || !Settings.slides()) return false;
                if (right) {
                    levelNow = (float) audio.getStreamVolume(AudioManager.STREAM_MUSIC) / audio.getStreamMaxVolume(AudioManager.STREAM_MUSIC);
                } else {
                    float set = getWindow().getAttributes().screenBrightness;
                    // the phone's own is on a scale of its own; this is only where the finger begins
                    levelNow = set >= 0 ? set : android.provider.Settings.System.getInt(getContentResolver(), android.provider.Settings.System.SCREEN_BRIGHTNESS, 128) / 255f;
                }
                moves(right, 0);
                return true;
            }

            @Override public void moves(boolean right, float part) {
                levelNow = Math.max(0, Math.min(1, levelNow + part * 1.4f));
                if (right) audio.setStreamVolume(AudioManager.STREAM_MUSIC, Math.round(levelNow * audio.getStreamMaxVolume(AudioManager.STREAM_MUSIC)), 0);
                else brightness(Math.max(.01f, levelNow));
                showLevel(right);
            }

            @Override public void ends() {
                App.MAIN.postDelayed(levelGone, 500);
            }
        };
    }

    /** @param to 0 to 1, or -1 for the phone's own */
    private void brightness(float to) {
        WindowManager.LayoutParams p = getWindow().getAttributes();
        if (p.screenBrightness == to) return;
        p.screenBrightness = to;
        getWindow().setAttributes(p);
    }

    private void showLevel(boolean sound) {
        if (level == null) {
            level = new LinearLayout(this);
            level.setGravity(Gravity.CENTER);
            level.setPadding(dp(16), dp(8), dp(16), dp(8));
            GradientDrawable pill = new GradientDrawable();
            pill.setCornerRadius(dp(22));
            pill.setColor(0xB3000000);
            level.setBackground(pill);
            levelSign = new ImageView(this);
            levelText = new TextView(this);
            levelText.setTextColor(Color.WHITE);
            levelText.setTextSize(16);
            levelText.setGravity(Gravity.CENTER);
            level.addView(levelSign, new LinearLayout.LayoutParams(dp(24), dp(24)));
            level.addView(levelText, new LinearLayout.LayoutParams(dp(56), LinearLayout.LayoutParams.WRAP_CONTENT));
            FrameLayout.LayoutParams p = new FrameLayout.LayoutParams(FrameLayout.LayoutParams.WRAP_CONTENT, FrameLayout.LayoutParams.WRAP_CONTENT, Gravity.TOP | Gravity.CENTER_HORIZONTAL);
            p.topMargin = dp(28);
            stage.addView(level, p);
        }
        App.MAIN.removeCallbacks(levelGone);
        level.setVisibility(View.VISIBLE);
        levelSign.setImageResource(sound ? R.drawable.ic_volume : R.drawable.ic_sun);
        levelText.setText(Math.round(levelNow * 100) + "%");
    }

    /* ---------- searching by voice ---------- */

    private static final int VOICE = 7;
    private Voice voice;
    private String voiceLanguage;
    private boolean soundWaits;

    private void listen(String language) {
        stopListening();
        voiceLanguage = language;
        if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(new String[] {Manifest.permission.RECORD_AUDIO}, VOICE);
            return;
        }
        // or it would hear the video
        soundWaits = browser.soundIsOn();
        if (soundWaits) browser.mediaCommand("pause");
        voice = Voice.listen(this, language, new Voice.Heard() {
            @Override public void heard(String how, String words) {
                if (!how.equals("part")) {
                    voice = null;
                    letSoundGoOn();
                }
                heardUi(how, words);
            }
        });
        if (voice == null) {
            letSoundGoOn();
            heardUi("none", "");
        }
    }

    private void heardUi(String how, String words) {
        if (uiReady) ui.evaluateJavascript("UI.heard(" + JSONObject.quote(how) + "," + JSONObject.quote(words) + ")", null);
    }

    private void letSoundGoOn() {
        if (soundWaits) browser.mediaCommand("play");
        soundWaits = false;
    }

    private void stopListening() {
        if (voice == null) return;
        voice.stop();
        voice = null;
        letSoundGoOn();
    }

    private ImageView miniButton(int gravity) {
        ImageView b = new ImageView(this);
        // a dark disc behind the sign, smaller than what answers to a finger
        GradientDrawable disc = new GradientDrawable();
        disc.setShape(GradientDrawable.OVAL);
        disc.setColor(0x99000000);
        b.setBackground(new InsetDrawable(disc, dp(6)));
        b.setPadding(dp(14), dp(14), dp(14), dp(14));
        b.setLayoutParams(new FrameLayout.LayoutParams(dp(46), dp(46), gravity));
        return b;
    }

    @Override public void changed() {
        miniChanged();
        frontChanged();
        coverChanged();
        if (floater() != null && floater().playing) getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        else getWindow().clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        prepareFloating();
        // private pages stay out of screenshots and the recent apps; on the car's screen this would show black
        if (browser.active != null && browser.active.secret && !inCar()) getWindow().addFlags(WindowManager.LayoutParams.FLAG_SECURE);
        else getWindow().clearFlags(WindowManager.LayoutParams.FLAG_SECURE);
        if (!uiReady || pushing) return;
        pushing = true;
        // pages report many small changes while they load
        ui.postDelayed(new Runnable() {
            @Override public void run() {
                pushing = false;
                push();
            }
        }, 60);
    }

    private void push() {
        // the interface is not there in the small window, and must not arrange itself for its size
        if (isDestroyed() || small || !browser.isShownBy(this)) return;
        Tab a = browser.active;
        Tab v = browser.watching();
        Configuration c = getResources().getConfiguration();
        try {
            JSONArray tabs = new JSONArray();
            for (Tab t : browser.tabs) {
                tabs.put(new JSONObject().put("id", t.id).put("url", t.url).put("title", t.title).put("on", t == a).put("playing", t.playing)
                        .put("secret", t.secret).put("shot", t.shot));
            }
            JSONObject state = new JSONObject()
                    .put("tabs", tabs).put("secret", a.secret).put("url", a.url).put("title", a.title).put("site", a.isHome() ? "" : a.site)
                    .put("progress", a.view == null ? 100 : a.progress)
                    .put("video", a.videoWidth > 0).put("icons", Icons.version.get())
                    .put("rail", c.screenWidthDp > c.screenHeightDp)
                    .put("night", (c.uiMode & Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES).put("theme", Settings.theme()).put("start", Settings.start())
                    .put("canBack", browser.canGoBack()).put("app", Settings.tube() ? "youtube" : "browser").put("tint", a.tint).put("bar", a.bar).put("sleep", browser.sleep()).put("sleepAt", browser.sleepAt)
                    .put("qWifi", Settings.quality("qWifi")).put("qData", Settings.quality("qData")).put("qCar", Settings.quality("qCar")).put("qFor", browser.qualityFor()).put("levels", a.levels.isEmpty() ? null : new JSONObject(a.levels)).put("thrift", Settings.thrift())
                    .put("noShorts", Settings.noShorts()).put("sponsor", Settings.sponsor()).put("slides", Settings.slides()).put("canForward", a.view != null && a.view.canGoForward())
                    .put("blocked", a.blocked.get()).put("total", Shields.total.get())
                    .put("shields", Shields.enabled()).put("siteOn", Shields.on(a.site)).put("desktop", a.desktop)
                    .put("fill", Settings.fill()).put("zoom", Settings.zoom()).put("dark", Settings.dark())
                    .put("keyboard", Settings.keyboard()).put("forget", Settings.forgetful()).put("floating", Settings.floating())
                    .put("last", Settings.tube() ? Watched.last() : null).put("offer", browser.offered)
                    .put("again", v == null ? null : new JSONObject().put("mode", v.again).put("from", v.againFrom).put("to", v.againTo))
                    .put("captions", Settings.captions()).put("plain", Settings.plain()).put("voiceOnly", Settings.voiceOnly()).put("model", VoiceModel.state()).put("modelAt", VoiceModel.percent()).put("modelSize", VoiceModel.size()).put("modelUses", VoiceModel.ready() ? VoiceModel.uses() : 0).put("strong", VoiceModel.strong()).put("strongAt", VoiceModel.strongPercent()).put("strongOn", Settings.voiceStrong()).put("deck", Settings.deck()).put("decked", a.decked).put("guest", a.stranger).put("full", full.getVisibility() == View.VISIBLE).put("queue", Queue.json()).put("soundOnly", browser.soundOnly).put("hideSeen", Settings.hideSeen()).put("noPreviews", Settings.noPreviews()).put("hidden", new JSONArray(Settings.hidden()))
                    .put("carSound", Settings.carSound()).put("related", new JSONArray(a.related)).put("now", v != null && v == a ? PlaybackService.now() : null).put("carMedia", Settings.carMedia()).put("carFront", Settings.carFront()).put("phoneFront", Settings.phoneFront()).put("carAddress", Settings.car()).put("carName", Settings.carName())
                    .put("listsAt", App.prefs().getLong("listsAt", 0))
                    .put("car", inCar()).put("ownKeyboard", browser.ownKeyboard)
                    .put("version", getPackageManager().getPackageInfo(getPackageName(), 0).versionName);
            ui.evaluateJavascript("UI.state(" + state + ")", null);
        } catch (JSONException | PackageManager.NameNotFoundException e) {
            throw new IllegalStateException(e);
        }
    }

    @Override public void field(String type) {
        if (uiReady) ui.evaluateJavascript("UI.field(" + JSONObject.quote(type) + ")", null);
    }

    @Override public void say(String messageKey) {
        if (uiReady) ui.evaluateJavascript("UI.say(" + JSONObject.quote(messageKey) + ")", null);
    }

    @Override public void longPressed(final String link, final String image) {
        if (!uiReady) return;
        PageView page = browser.active.view;
        if (!Settings.tube() || page == null || link.isEmpty()) {
            linkUi(link, image, "null");
            return;
        }
        // whose video it is, so that the channel can be left out from now on
        page.evaluateJavascript("window.__deraCmd?__deraCmd('channel'," + JSONObject.quote(link) + "):null", new ValueCallback<String>() {
            @Override public void onReceiveValue(String channel) {
                if (!isDestroyed()) linkUi(link, image, channel);
            }
        });
    }

    @Override public void share(String address, String title) {
        if (inCar()) say("phoneOnly");
        else ui.evaluateJavascript("UI.share(" + JSONObject.quote(address) + "," + JSONObject.quote(title) + ")", null);
    }

    private void targets() {
        ShareTargets.ask(new ShareTargets.Answer() {
            @Override public void targets(String apps) {
                if (!isDestroyed()) ui.evaluateJavascript("UI.targets(" + apps + ")", null);
            }
        });
    }

    /** @param what {u: address, t: title, c: the app it goes to, or nothing for Android's own list} */
    private void send(String what) {
        String address, title, target;
        try {
            JSONObject o = new JSONObject(what);
            address = o.getString("u");
            title = o.optString("t");
            target = o.optString("c");
        } catch (JSONException e) {
            throw new IllegalArgumentException(e);
        }
        Intent link = ShareTargets.link(address, title);
        ComponentName to = target.isEmpty() ? null : ComponentName.unflattenFromString(target);
        if (to == null) {
            outside(Intent.createChooser(link, null));
        } else {
            ShareTargets.used(target);
            outside(link.setComponent(to));
        }
    }

    private Check check;

    /** @param what "begin", "stop" or "copy" */
    private void checkItself(String what) {
        if (what.equals("copy")) {
            if (check != null) getSystemService(ClipboardManager.class).setPrimaryClip(ClipData.newPlainText("YT One", check.report()));
            return;
        }
        if (check != null) check.stop();
        if (!what.equals("begin") || inCar() || !Settings.tube()) return;
        AppOpsManager ops = getSystemService(AppOpsManager.class);
        check = new Check(new Check.Told() {
            @Override public void checked(String state) {
                if (!isDestroyed() && uiReady) ui.evaluateJavascript("UI.checked(" + state + ")", null);
            }
        });
        check.begin(canFloat() && ops.unsafeCheckOpNoThrow(AppOpsManager.OPSTR_PICTURE_IN_PICTURE, Process.myUid(), getPackageName()) == AppOpsManager.MODE_ALLOWED);
    }

    private void linkUi(String link, String image, String channel) {
        ui.evaluateJavascript("UI.link(" + JSONObject.quote(link) + "," + JSONObject.quote(image) + "," + channel + ")", null);
    }

    @Override public void found(int current, int count) {
        if (uiReady) ui.evaluateJavascript("UI.found(" + current + "," + count + ")", null);
    }

    @Override public void enterFullscreen(View view, WebChromeClient.CustomViewCallback done) {
        if (fullDone != null) leaveFullscreen();
        fullDone = done;
        full.addView(view, new FrameLayout.LayoutParams(FILL, FILL));
        full.setVisibility(View.VISIBLE);
        Configuration c = getResources().getConfiguration();
        // turned by hand: turning the phone back ends it as well
        boolean turned = Settings.tube() && c.orientation == Configuration.ORIENTATION_LANDSCAPE;
        if (!inCar() && !turned) setRequestedOrientation(ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE);
        bars();
    }

    @Override public void leaveFullscreen() {
        if (fullDone == null) return;
        WebChromeClient.CustomViewCallback done = fullDone;
        fullDone = null;
        full.removeAllViews();
        full.setVisibility(View.GONE);
        if (lifted) {
            lower();
            layout(mode);
        }
        changed();
        brightness(-1);
        done.onCustomViewHidden();
        // the page takes over from the video's view, and would find out that it is hidden
        final PageView page = browser.active == null ? null : browser.active.view;
        if (page != null) {
            page.stayVisible();
            page.postDelayed(new Runnable() {
                @Override public void run() {
                    page.stayVisible();
                }
            }, 300);
        }
        setRequestedOrientation(ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED);
        bars();
    }
}
