package com.reslan.ytone;

import com.reslan.ytone.filter.Domains;
import java.io.UnsupportedEncodingException;
import java.net.URLDecoder;
import java.util.Arrays;
import java.util.HashSet;
import java.util.Locale;
import java.util.Set;

/** Cleans addresses before they are opened: https instead of http, and no tracking parameters. */
final class Links {
    private static final Set<String> TRACKING = new HashSet<String>(Arrays.asList(
            "fbclid", "gclid", "gclsrc", "dclid", "gbraid", "wbraid", "msclkid", "yclid", "ysclid", "twclid", "ttclid", "igshid", "igsh",
            "mc_eid", "mc_cid", "_openstat", "vero_id", "wickedid", "oly_enc_id", "oly_anon_id", "__s", "rb_clickid", "s_cid",
            "ml_subscriber", "ml_subscriber_hash", "_hsenc", "_hsmi", "__hssc", "__hstc", "__hsfp", "hsctatracking", "mkt_tok", "srsltid"));

    private Links() {}

    /** Pages that only count the click and pass on: host, path, and the parameter with the real address. */
    private static final String[][] BOUNCERS = {
            {"l.facebook.com", "/l.php", "u"}, {"lm.facebook.com", "/l.php", "u"}, {"l.instagram.com", "/", "u"},
            {"www.google.com", "/url", "q"}, {"www.google.com", "/url", "url"}, {"www.youtube.com", "/redirect", "q"},
            {"m.youtube.com", "/redirect", "q"}, {"out.reddit.com", "/", "url"}, {"vk.com", "/away.php", "to"},
            {"steamcommunity.com", "/linkfilter/", "u"}, {"steamcommunity.com", "/linkfilter/", "url"}};

    /** The address a click-counting page leads to, or the same address. */
    static String unwrap(String url) {
        String host = Domains.host(url);
        int path = url.indexOf('/', 8);
        if (path < 0) return url;
        if (host.startsWith("www.google.") && url.startsWith("/amp/s/", path)) return "https://" + url.substring(path + 7);
        for (String[] b : BOUNCERS) {
            if (!host.equals(b[0]) || !url.startsWith(b[1], path)) continue;
            int q = url.indexOf('?');
            if (q < 0) return url;
            for (String part : url.substring(q + 1).split("[&#]")) {
                if (!part.startsWith(b[2] + "=")) continue;
                try {
                    String to = URLDecoder.decode(part.substring(b[2].length() + 1), "UTF-8");
                    if (to.startsWith("http://") || to.startsWith("https://")) return to;
                } catch (UnsupportedEncodingException | IllegalArgumentException e) {
                    return url;
                }
            }
        }
        return url;
    }

    static String clean(String address) {
        String url = unwrap(address);
        int q = url.indexOf('?');
        int hash = url.indexOf('#');
        if (q < 0 || hash >= 0 && hash < q) return url;
        int end = hash < 0 ? url.length() : hash;
        StringBuilder kept = new StringBuilder();
        boolean removed = false;
        for (String part : url.substring(q + 1, end).split("&")) {
            int eq = part.indexOf('=');
            String name = (eq < 0 ? part : part.substring(0, eq)).toLowerCase(Locale.ROOT);
            if (name.startsWith("utm_") || TRACKING.contains(name)) {
                removed = true;
            } else {
                if (kept.length() > 0) kept.append('&');
                kept.append(part);
            }
        }
        // untouched addresses go back exactly as they came
        if (!removed) return url;
        return url.substring(0, q) + (kept.length() > 0 ? "?" + kept : "") + url.substring(end);
    }

    static String upgrade(String url, Set<String> httpOnly) {
        if (!url.regionMatches(true, 0, "http://", 0, 7)) return url;
        String host = Domains.host(url);
        boolean local = host.indexOf('.') < 0 || host.endsWith(".local") || Character.isDigit(host.charAt(host.length() - 1));
        boolean port = url.indexOf(host + ":", 7) == 7 || url.toLowerCase(Locale.ROOT).startsWith("http://" + host + ":");
        return local || port || httpOnly.contains(host) ? url : "https://" + url.substring(7);
    }
}
