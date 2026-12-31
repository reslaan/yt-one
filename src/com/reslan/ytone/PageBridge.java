package com.reslan.ytone;

import android.media.AudioManager;
import android.os.SystemClock;
import android.webkit.JavascriptInterface;
import com.reslan.ytone.filter.Engine;
import org.json.JSONException;
import org.json.JSONObject;

/**
 * What shield.js can ask from inside a page. Pages could call it too before the script hides it, so nothing here reads
 * or changes anything of the user's.
 */
public final class PageBridge {
    private static final String SEED = Long.toHexString(new java.security.SecureRandom().nextLong());
    private final Tab tab;

    PageBridge(Tab tab) {
        this.tab = tab;
    }

    @JavascriptInterface public String conf(String host, boolean top) throws JSONException {
        if (top && !host.isEmpty()) tab.site = host;
        // the first video then finds the networks open
        if (top && Settings.voiceOnly() && host.endsWith("youtube.com")) Voices.ready();
        boolean on = Shields.on(tab.site);
        Engine e = on ? Shields.engine() : null;
        return new JSONObject()
                .put("on", e != null)
                .put("css", e == null || host.isEmpty() ? "" : e.siteCss(host))
                .put("fill", Settings.fill())
                .put("keyboard", Browser.get().ownKeyboard)
                .put("tube", Settings.tube())
                .put("noShorts", Settings.noShorts())
                .put("sponsor", Settings.sponsor())
                .put("deck", Settings.deck())
                .put("arabic", !java.util.Locale.getDefault().getLanguage().equals("en"))
                .put("away", Browser.get().outOfReach(tab))
                .put("quality", Browser.get().quality())
                .put("sleep", Browser.get().sleepAtEnd())
                .put("mini", Browser.get().mini != null)
                .put("captions", Settings.captions())
                .put("plain", Settings.plain())
                .put("voice", Settings.voiceOnly())
                .put("noPreviews", Settings.noPreviews())
                .put("slow", Codecs.slow())
                .put("clean", top ? Browser.clean() : null)
                .put("resume", top ? resume() : null)
                .put("queue", Queue.waiting)
                .put("soundOnly", Browser.get().soundOnly)
                .put("alone", Browser.get().mini == tab)
                .put("car", Browser.get().carLook())
                .put("front", Browser.get().wantsFront(tab))
                // nothing from the last time stands on the screen meanwhile
                .put("bare", App.prefs().getString("front", "[]").length() < 3)
                .put("pick", tab.pick)
                .put("busy", Browser.get().busy(tab))
                .put("seed", SEED).toString();
    }

    private JSONObject resume() throws JSONException {
        String id = tab.resumeId;
        if (id.isEmpty()) return null;
        tab.resumeTill = SystemClock.elapsedRealtime() + 60_000;
        return new JSONObject().put("id", id).put("at", tab.resumeAt / 1000.0);
    }

    @JavascriptInterface public String names(String host, String names) {
        Engine e = Shields.on(tab.site) ? Shields.engine() : null;
        return e == null || host.isEmpty() ? "" : e.genericCss(host, names.split("\n"));
    }

    @JavascriptInterface public void media(final boolean playing, final String title, final String artist, final String art,
            final int width, final int height, final double duration, final double position, final double rate, final String video) {
        final long at = SystemClock.elapsedRealtime();
        App.MAIN.post(new Runnable() {
            @Override public void run() {
                tab.videoWidth = width;
                tab.videoHeight = height;
                // first, so a pause is told with the place it happened at
                Browser.get().onPosition(tab, playing, Math.round(duration * 1000), Math.round(position * 1000), (float) rate, at);
                Browser.get().onMedia(tab, playing, title, artist, art);
                Browser.get().remember(tab, video, title, artist, Math.round(position * 1000), Math.round(duration * 1000));
            }
        });
    }

    /** A phone call, or another app that has the sound now. */
    @JavascriptInterface public boolean soundTaken(boolean alsoOtherApps) {
        AudioManager audio = App.context().getSystemService(AudioManager.class);
        return audio.getMode() != AudioManager.MODE_NORMAL || alsoOtherApps && audio.isMusicActive();
    }

    @JavascriptInterface public void note(String what) {
        Diary.note("page: " + what.substring(0, Math.min(160, what.length())));
    }

    @JavascriptInterface public void player(double top, double bottom) {
        tab.playerTop = (float) top;
        tab.playerBottom = (float) bottom;
        // the next video may have another shape
        if (tab == Browser.get().mini) App.MAIN.post(new Runnable() {
            @Override public void run() {
                Browser.get().changed();
            }
        });
    }

    /** A piece of sound to take the music out of. The page is told when it can fetch what is left. */
    @JavascriptInterface public void voice(String key, boolean goesOn, int after, boolean hurry, String sound) {
        if (Settings.voiceOnly()) Voices.split(tab, key, goesOn, after, hurry, sound);
    }

    @JavascriptInterface public String voiced(String key) {
        return Voices.take(tab, key);
    }

    /** This video plays with its own sound, although the user asked for the voices alone. */
    @JavascriptInterface public void voiceless() {
        App.MAIN.post(new Runnable() {
            @Override public void run() {
                Browser.get().voiceless(tab);
            }
        });
    }

    @JavascriptInterface public void segments(String video) {
        Sponsors.ask(video, tab);
    }

    /** A video is over, and the page leaves what comes next to the app. */
    @JavascriptInterface public void over() {
        App.MAIN.post(new Runnable() {
            @Override public void run() {
                Browser.get().playNext(tab);
            }
        });
    }

    @JavascriptInterface public void levels(final String levels) {
        if (levels.length() > 500) return;
        try {
            new JSONObject(levels);
        } catch (JSONException e) {
            return;
        }
        App.MAIN.post(new Runnable() {
            @Override public void run() {
                tab.levels = levels;
                Browser.get().changed();
            }
        });
    }

    /** The videos under this one, for the strip in the car. */
    @JavascriptInterface public void related(final String videos) {
        if (videos.length() > 20000) return;
        App.MAIN.post(new Runnable() {
            @Override public void run() {
                tab.related = videos;
                Browser.get().changed();
            }
        });
    }

    /** The first videos on YouTube's front page, for the list in the car. */
    @JavascriptInterface public void feed(final String videos) {
        if (videos.length() > 20000) return;
        App.MAIN.post(new Runnable() {
            @Override public void run() {
                if (!Browser.isTube(tab)) return;
                App.prefs().edit().putString("feed", videos).apply();
                CarMedia.changed();
            }
        });
    }

    /** The videos in a list of YouTube, all of them, for the app's own list in the car. */
    @JavascriptInterface public void frontNone(final String name) {
        if (name.length() > 500) return;
        App.MAIN.post(new Runnable() {
            @Override public void run() {
                Browser.get().frontEmpty(tab, name);
            }
        });
    }

    @JavascriptInterface public void front(final String name, String videos) {
        if (videos.length() > 400_000 || name.length() > 500) return;
        final FrontList list = FrontList.of(videos);
        App.MAIN.post(new Runnable() {
            @Override public void run() {
                Browser.get().frontRead(tab, name, list);
            }
        });
    }

    /** The filters over the front page. */
    @JavascriptInterface public void chips(final String chips) {
        if (chips.length() > 5000) return;
        App.MAIN.post(new Runnable() {
            @Override public void run() {
                tab.chips = chips;
                if (tab == Browser.get().active) Browser.get().changed();
            }
        });
    }

    /** What was found for something said aloud; nothing when there is nothing. */
    @JavascriptInterface public void picked(final String video) {
        App.MAIN.post(new Runnable() {
            @Override public void run() {
                Browser.get().picked(tab, video.matches("[\\w-]{11}") ? video : "");
            }
        });
    }

    /** What is repeated now. */
    @JavascriptInterface public void again(final String mode, final double from, final double to) {
        if (!mode.matches("off|all|part")) return;
        App.MAIN.post(new Runnable() {
            @Override public void run() {
                tab.again = mode;
                tab.againFrom = from;
                tab.againTo = to;
                Browser.get().tellButtons();
                Browser.get().changed();
            }
        });
    }

    /** The video ended that the sleep timer waited for. */
    @JavascriptInterface public void slept() {
        App.MAIN.post(new Runnable() {
            @Override public void run() {
                Diary.note("sleep: end of the video");
                Browser.get().setSleep("0");
            }
        });
    }

    /** Whether the app's own buttons are over the video, or YouTube's. */
    @JavascriptInterface public void decked(final boolean now) {
        App.MAIN.post(new Runnable() {
            @Override public void run() {
                tab.decked = now;
                Browser.get().changed();
            }
        });
    }

    /** One of them was pressed that the page can't answer itself. */
    @JavascriptInterface public void deck(final String what) {
        if (!what.matches("small|voice|quality|more|next")) return;
        App.MAIN.post(new Runnable() {
            @Override public void run() {
                Browser.get().deck(tab, what);
            }
        });
    }

    /** The page's own "Share" was pressed. */
    @JavascriptInterface public void share(final String address, final String title) {
        if (!address.startsWith("https://") || address.length() > 2000 || title.length() > 500) return;
        App.MAIN.post(new Runnable() {
            @Override public void run() {
                Browser.get().shareAsked(tab, address, title);
            }
        });
    }

    /** A video was chosen in a list. */
    @JavascriptInterface public void watch(final String address, final String title, final String channel) {
        if (!address.startsWith("https://") || address.length() > 2000 || title.length() > 500 || channel.length() > 200) return;
        App.MAIN.post(new Runnable() {
            @Override public void run() {
                Browser.get().openVideo(tab, address, title, channel);
            }
        });
    }

    /** From a video's page to a channel, a playlist or something else that isn't a video. */
    @JavascriptInterface public void leave(final String address) {
        if (!address.startsWith("https://") || address.length() > 2000) return;
        App.MAIN.post(new Runnable() {
            @Override public void run() {
                Browser.get().leaveVideo(tab, address);
            }
        });
    }

    /** A finger was put down. */
    @JavascriptInterface public void touched(boolean atTop) {
        tab.atTop = atTop;
    }

    @JavascriptInterface public void bar(final boolean wanted) {
        App.MAIN.post(new Runnable() {
            @Override public void run() {
                tab.bar = wanted;
                Browser.get().changed();
            }
        });
    }

    @JavascriptInterface public void tint(final String colour) {
        if (!colour.matches("#[0-9a-f]{6}")) return;
        App.MAIN.post(new Runnable() {
            @Override public void run() {
                tab.tint = colour;
                Browser.get().changed();
            }
        });
    }

    @JavascriptInterface public void field(final String type) {
        App.MAIN.post(new Runnable() {
            @Override public void run() {
                Browser.get().onField(tab, type);
            }
        });
    }
}
