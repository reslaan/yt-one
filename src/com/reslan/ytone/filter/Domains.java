package com.reslan.ytone.filter;

import java.util.Arrays;
import java.util.HashSet;
import java.util.Set;

/** Host helpers. The registrable domain is a heuristic: a full public suffix list is not worth its size here. */
public final class Domains {
    private static final Set<String> SECOND_LEVEL = new HashSet<String>(Arrays.asList(
            "com", "co", "net", "org", "gov", "edu", "ac", "gob", "gouv", "go", "or", "ne", "sch", "med", "mil", "info", "nom"));

    private Domains() {}

    /** Lowercase host of a URL, or "" when it has none. */
    public static String host(String url) {
        if (url == null) return "";
        int start = url.indexOf("://");
        if (start < 0) return "";
        start += 3;
        int end = start;
        while (end < url.length() && "/?#".indexOf(url.charAt(end)) < 0) end++;
        int at = url.lastIndexOf('@', end - 1);
        if (at >= start) start = at + 1;
        int colon = url.indexOf(':', start);
        if (colon >= start && colon < end && url.charAt(start) != '[') end = colon;
        return url.substring(start, end).toLowerCase(java.util.Locale.ROOT);
    }

    /** A site as people name it: the same one with or without www. or m. */
    public static String bare(String host) {
        return host.startsWith("www.") ? host.substring(4) : host.startsWith("m.") ? host.substring(2) : host;
    }

    public static String registrable(String host) {
        int last = host.lastIndexOf('.');
        if (last <= 0 || isIp(host)) return host;
        int second = host.lastIndexOf('.', last - 1);
        if (second < 0) return host;
        boolean compound = host.length() - last - 1 == 2 && SECOND_LEVEL.contains(host.substring(second + 1, last));
        if (!compound) return host.substring(second + 1);
        return host.substring(host.lastIndexOf('.', second - 1) + 1);
    }

    public static boolean sameOrSub(String host, String domain) {
        return host.endsWith(domain)
                && (host.length() == domain.length() || host.charAt(host.length() - domain.length() - 1) == '.');
    }

    /** "google" for www.google.com.sa: what a list means by google.* */
    static String entity(String host) {
        String base = registrable(host);
        int dot = base.indexOf('.');
        return dot > 0 && !isIp(host) ? base.substring(0, dot) : "";
    }

    private static boolean isIp(String host) {
        char c = host.charAt(host.length() - 1);
        return (c >= '0' && c <= '9') || host.charAt(0) == '[';
    }
}
