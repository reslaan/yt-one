# YT One (package name: com.reslan.ytone, from its first name)

Personal browser for the phone and the car's screen (Android Auto, parked, Android 15+).

The app was `com.reslan.dera` up to 1.23.2; Android takes 1.24.0 for another app, so it installs next to it.

- `src/` the app, plain Java with no libraries. `assets/ui.html` its interface, `assets/shield.js` what runs inside pages.
- `lists/` the filter lists built into the app; the app updates its own copy later.
- `./build.sh` builds, tests the blocking engine and signs `build/dera.apk` (needs `aapt dalvik-exchange zipalign apksigner`, a JDK,
  and `android-35.jar` / `android-34.jar` through `ANDROID_JAR` / `ANDROID_RES_JAR`).
- `python3 test/ui_test.py`, `python3 test/deck_test.py` and `python3 test/shield_test.py` test the interface, the buttons over a video and the page script in Chrome (Playwright).
- Signing needs your own key, which is not in this repository: a keystore, and a `signing.properties` with `ks=`, `alias=` and `pass=`. Both are in `.gitignore`. An installed copy can only be updated by a build signed with the same key.
- `assets/filters.bin` is not in the repository either: `build.sh` makes it from `lists/`.

GPL-3.0 (`LICENSE`). Reading view: Mozilla Readability (Apache 2.0). Typeface: IBM Plex Sans Arabic (OFL, `assets/font/OFL.txt`). Icons: Phosphor (MIT, `assets/font/ICONS-MIT.txt`). Filter lists: EasyList, EasyPrivacy, EasyList Cookie, Liste AR, uBlock Origin filters.
`org.chromium.support_lib_boundary` interfaces follow Chromium's (BSD).

The interface has YouTube's dark grey, white, and its red for progress. The home page loads the pictures of recent YouTube videos from i.ytimg.com, and asks each favourite without an icon for one, without cookies.

In YouTube mode a video pulled down goes on small (`Browser.shrink`): it stays in its own WebView, and a second one shows the rest of YouTube behind it. The small video is its whole page, moved, scaled and clipped (`MainActivity.pose`): changing the size of a WebView on the way shows black frames. Links to videos on that second page open in the first (`watch` in shield.js).

On the phone the buttons over a video are the app's own (`assets/deck.js`, put into shield.js): no music, repeat, quality and the settings, next to play, subtitles and full screen. They hide YouTube's through `html[data-dera-deck]` and step aside for advertisements, the end of a video and anything unexpected; a setting turns them off. A menu opened over a video that fills the screen lifts the interface above it (`MainActivity.lift`).

SponsorBlock (`Sponsors.java`): data under CC BY-NC-SA 4.0, asked for by hash prefix.
