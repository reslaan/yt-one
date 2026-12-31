package com.reslan.dera;

/** Choices made in the settings page. */
final class Settings {
    private Settings() {}

    static String fill() { return App.prefs().getString("fill", "cover"); }

    static int zoom() { return App.prefs().getInt("zoom", 100); }

    static boolean dark() { return App.prefs().getBoolean("dark", false); }

    /** "auto": with the phone, or with the car's headlights. */
    static String theme() { return App.prefs().getString("theme", "auto"); }

    /** "auto": only on the car's screen. */
    static String keyboard() { return App.prefs().getString("keyboard", "auto"); }

    /** Small floating video when leaving the app from full screen. */
    static boolean floating() { return App.prefs().getBoolean("floating", true); }

    /** The app is YouTube and nothing else, or else a whole browser. */
    static boolean tube() { return !"browser".equals(App.prefs().getString("app", "youtube")); }

    /** What opening the app shows: "last" page, "home", or an address. */
    static String start() { return App.prefs().getString("start", "last"); }

    /** The best quality a video may have, in YouTube's own words, or "auto". */
    static String quality(String which) { return App.prefs().getString(which, "auto"); }

    /** The least quality on the phone's data while nobody sees the video. */
    static boolean thrift() { return App.prefs().getBoolean("thrift", true); }

    /** YouTube without its short videos. */
    static boolean noShorts() { return App.prefs().getBoolean("noShorts", false); }

    /** Skips what the maker of a video advertises inside it. */
    static boolean sponsor() { return App.prefs().getBoolean("sponsor", true); }

    /** Sliding on a video that fills the phone: brightness at the left, sound at the right. */
    static boolean slides() { return App.prefs().getBoolean("slides", true); }

    /** Arabic subtitles by themselves: "off", "made" for those the maker added, "any" for YouTube's translation too. */
    static String captions() { return App.prefs().getString("captions", "made"); }

    /** Videos on YouTube without their music: only people's voices are left. */
    static boolean voiceOnly() { return VoiceModel.ready() && App.prefs().getBoolean("voiceOnly", false); }

    /** ... with the network that hears better and takes longer. */
    static boolean voiceStrong() { return VoiceModel.strongReady() && App.prefs().getBoolean("voiceStrong", false); }

    /** Words that every search on YouTube gets: "off", "beat" or "music". */
    static String plain() { return App.prefs().getString("plain", "off"); }

    /** What the first button on the lock screen does: "back10" or "prev". */
    static String lockButton() { return App.prefs().getString("lockButton", "back10"); }

    /** Android Auto lists the app among those for sound too, which work on the drive. Off: its player may then stand where the videos should. */
    static boolean carMedia() { return App.prefs().getBoolean("carMedia", false); }

    /** Videos seen to the end are left out of YouTube's front page. */
    static boolean hideSeen() { return App.prefs().getBoolean("hideSeen", false); }

    /** YouTube's front page in the car is drawn by the app. */
    static boolean carFront() { return App.prefs().getBoolean("carFront", true); }

    /** ... and on the phone, with the subscriptions. */
    static boolean phoneFront() { return App.prefs().getBoolean("phoneFront", true); }

    /** Videos in lists don't start by themselves. */
    static boolean noPreviews() { return App.prefs().getBoolean("noPreviews", true); }

    /** Channels and words that are left out, as the interface wrote them: [{"k":"word","n":"..."},{"k":"channel","n":"...","h":"/@..."}] */
    static String hidden() { return App.prefs().getString("hidden", "[]"); }

    /** Goes on by itself when the car's Bluetooth connects. */
    static boolean carSound() { return App.prefs().getBoolean("carSound", false); }

    /** Address and name of the car's Bluetooth, or "". */
    static String car() { return App.prefs().getString("car", ""); }

    static String carName() { return App.prefs().getString("carName", ""); }

    static boolean forgetful() { return App.prefs().getBoolean("forget", false); }
}
