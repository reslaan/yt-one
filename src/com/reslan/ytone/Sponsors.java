package com.reslan.ytone;

import java.io.IOException;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;

/**
 * The parts of a video where its maker advertises, as people marked them in SponsorBlock. Asked for by the first four
 * characters of a hash, so the service gets many videos back to us and doesn't learn which one is being watched.
 */
final class Sponsors {
    private Sponsors() {}

    static String prefix(String video) {
        try {
            byte[] hash = MessageDigest.getInstance("SHA-256").digest(video.getBytes(StandardCharsets.UTF_8));
            return String.format("%02x%02x", hash[0], hash[1]);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }

    static void ask(final String video, final Tab tab) {
        if (!video.matches("[\\w-]{11}")) return;
        new Thread("sponsors") {
            @Override public void run() {
                try {
                    HttpURLConnection c = (HttpURLConnection) new URL("https://sponsor.ajay.app/api/skipSegments/" + prefix(video)
                            + "?category=sponsor&actionType=skip").openConnection();
                    c.setConnectTimeout(8000);
                    c.setReadTimeout(8000);
                    // nothing marked in any of them
                    if (c.getResponseCode() == HttpURLConnection.HTTP_NOT_FOUND) return;
                    final String answer;
                    try (InputStream in = c.getInputStream()) {
                        answer = App.read(in);
                    }
                    App.MAIN.post(new Runnable() {
                        @Override public void run() {
                            Browser.get().command(tab, "segments", answer);
                        }
                    });
                } catch (IOException e) {
                    Diary.note("sponsors: " + e.getClass().getSimpleName());
                }
            }
        }.start();
    }
}
