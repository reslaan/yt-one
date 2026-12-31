package com.reslan.ytone;

import java.net.MalformedURLException;
import java.net.URL;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Finds the large icon a page offers for the phone's home screen. */
final class IconLinks {
    private static final Pattern LINK = Pattern.compile("<link\\b[^>]*>", Pattern.CASE_INSENSITIVE);
    private static final Pattern SIZE = Pattern.compile("(\\d{2,4})x\\d{2,4}", Pattern.CASE_INSENSITIVE);

    private IconLinks() {}

    /** @return the address of the best icon, or the place where it is by custom */
    static String best(String html, String page) throws MalformedURLException {
        String found = "/apple-touch-icon.png";
        int most = 0;
        for (Matcher m = LINK.matcher(html); m.find(); ) {
            String rel = attribute(m.group(), "rel").toLowerCase(), href = attribute(m.group(), "href");
            boolean touch = rel.contains("apple-touch-icon");
            if (href.isEmpty() || !touch && !rel.matches("(shortcut )?icon") || href.startsWith("data:") || href.matches("(?i).*\\.svg(\\?.*)?")) continue;
            Matcher s = SIZE.matcher(attribute(m.group(), "sizes"));
            int size = s.find() ? Integer.parseInt(s.group(1)) : touch ? 120 : 16;
            // made to fill a square, unlike the one for the tab
            int worth = size < 96 ? 0 : Math.min(size, 256) + (touch ? 1000 : 0);
            if (worth > most) {
                most = worth;
                found = href;
            }
        }
        return new URL(new URL(page), found).toString();
    }

    private static String attribute(String tag, String name) {
        Matcher m = Pattern.compile("\\s" + name + "\\s*=\\s*(?:\"([^\"]*)\"|'([^']*)'|([^\\s>]+))", Pattern.CASE_INSENSITIVE).matcher(tag);
        if (!m.find()) return "";
        String v = m.group(1) != null ? m.group(1) : m.group(2) != null ? m.group(2) : m.group(3);
        return v.trim().replace("&amp;", "&");
    }
}
