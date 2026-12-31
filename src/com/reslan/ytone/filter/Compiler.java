package com.reslan.ytone.filter;

import java.io.BufferedReader;
import java.io.DataOutputStream;
import java.io.IOException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;

/** Turns filter lists into the binary file Engine loads. Runs at build time, and on the phone after an update. */
public final class Compiler {
    static final int MAGIC = 0x44455241, VERSION = 1;

    private final Set<String> network = new HashSet<String>();
    private final Set<String> disabled = new HashSet<String>();
    private final HashIndex.Builder specific = new HashIndex.Builder();
    private final HashIndex.Builder generic = new HashIndex.Builder();
    private final HashIndex.Builder switches = new HashIndex.Builder();
    private int cosmetic;

    public void add(BufferedReader list) throws IOException {
        int skipping = 0;
        String line;
        while ((line = list.readLine()) != null) {
            line = line.trim();
            if (line.startsWith("!#if")) {
                // conditional blocks are for other browsers or desktop; keep only the mobile ones
                if (skipping > 0 || !(line.contains("env_mobile") && !line.contains("!env_mobile"))) skipping++;
                continue;
            }
            if (line.startsWith("!#endif")) {
                if (skipping > 0) skipping--;
                continue;
            }
            if (skipping > 0 || line.isEmpty() || line.charAt(0) == '!' || line.charAt(0) == '[') continue;
            if (line.startsWith("# ") || line.startsWith("##^")) continue;
            if (!addCosmetic(line)) addNetwork(line);
        }
    }

    private void addNetwork(String line) {
        int o = Rule.optionStart(line);
        if (o >= 0) {
            String options = "," + line.substring(o + 1) + ",";
            if (options.contains(",badfilter,")) {
                String rest = options.replace(",badfilter,", ",");
                rest = rest.length() <= 1 ? "" : "$" + rest.substring(1, rest.length() - 1);
                disabled.add(line.substring(0, o) + rest);
                return;
            }
        }
        network.add(line);
    }

    /** @return false when the line is not a cosmetic rule */
    private boolean addCosmetic(String line) {
        int hash = line.indexOf('#');
        while (hash >= 0 && hash + 1 < line.length() && "#@?$%".indexOf(line.charAt(hash + 1)) < 0) hash = line.indexOf('#', hash + 1);
        if (hash < 0 || hash + 1 >= line.length()) return false;
        boolean exception = line.startsWith("#@#", hash);
        if (!exception && !line.startsWith("##", hash)) {
            // #?# #$# #%#: procedural or scripted rules of other blockers
            return line.startsWith("#?#", hash) || line.startsWith("#$", hash) || line.startsWith("#@", hash) || line.startsWith("#%#", hash);
        }
        String selector = line.substring(hash + (exception ? 3 : 2)).trim();
        if (!supported(selector)) return true;
        cosmetic++;
        boolean tied = false;
        if (hash > 0) {
            for (String d : line.substring(0, hash).toLowerCase(Locale.ROOT).split(",")) {
                d = d.trim();
                if (d.isEmpty() || d.startsWith("/")) { tied = true; continue; }
                boolean not = d.charAt(0) == '~';
                if (not) d = d.substring(1); else tied = true;
                specific.add(Hashing.hash(d), (exception != not ? "-" : "+") + selector);
            }
        }
        if (tied) return true;
        if (exception) specific.add(Hashing.hash("*"), "-" + selector);
        else generic.add(genericKey(selector), selector);
        return true;
    }

    /** Lookup key of a generic selector: its leading class or id, or 0 when it has to be tried on every page. */
    static long genericKey(String s) {
        char c = s.charAt(0);
        if (c != '.' && c != '#') return 0;
        int i = 1;
        while (i < s.length() && (Character.isLetterOrDigit(s.charAt(i)) || s.charAt(i) == '-' || s.charAt(i) == '_')) i++;
        // an escaped or empty name can't be looked up as it is in the page
        return i == 1 || (i < s.length() && s.charAt(i) == '\\') ? 0 : Hashing.hash(s, 0, i);
    }

    private static boolean supported(String s) {
        if (s.isEmpty() || s.startsWith("+js(") || s.startsWith("^") || s.indexOf('{') >= 0 || s.indexOf('}') >= 0) return false;
        for (String p : new String[] {":has-text(", ":style(", ":remove(", ":matches-", ":upward(", ":xpath(", ":min-text-length(",
                ":watch-attr(", ":others(", ":-abp-", ":contains(", ":nth-ancestor(", ":if(", ":if-not(", ":remove-attr(", ":remove-class(",
                ":shadow("}) {
            if (s.contains(p)) return false;
        }
        return true;
    }

    public String write(DataOutputStream out) throws IOException {
        network.removeAll(disabled);
        TreeSet<Long> anywhere = new TreeSet<Long>(), third = new TreeSet<Long>();
        List<String> kept = new ArrayList<String>();
        for (String line : network) {
            if (isHostRule(line, "^")) { anywhere.add(Hashing.hash(line, 2, line.length() - 1)); continue; }
            if (isHostRule(line, "^$third-party")) { third.add(Hashing.hash(line, 2, line.length() - 13)); continue; }
            Rule r = Rule.parse(line);
            if (r == null) continue;
            if (r.genericHide || r.elemHide) {
                String host = switchHost(line);
                if (host != null) switches.add(Hashing.hash(host), r.elemHide ? "e" : "g");
                continue;
            }
            kept.add(line);
        }
        Map<String, int[]> histogram = new HashMap<String, int[]>();
        for (String line : kept) for (String t : tokens(line)) {
            int[] c = histogram.get(t);
            if (c == null) histogram.put(t, new int[] {1}); else c[0]++;
        }
        HashIndex.Builder block = new HashIndex.Builder(), allow = new HashIndex.Builder();
        for (String line : kept) {
            String best = null;
            int bestCount = Integer.MAX_VALUE;
            for (String t : tokens(line)) {
                int c = histogram.get(t)[0] + (t.length() < 3 || COMMON.contains(t) ? 100000 : 0);
                if (c < bestCount || c == bestCount && t.length() > best.length()) { best = t; bestCount = c; }
            }
            (line.startsWith("@@") ? allow : block).add(best == null ? 0 : Hashing.hash(best), line);
        }
        out.writeInt(MAGIC);
        out.writeInt(VERSION);
        HashIndex.writeLongs(out, array(anywhere));
        HashIndex.writeLongs(out, array(third));
        block.write(out);
        allow.write(out);
        switches.write(out);
        specific.write(out);
        generic.write(out);
        out.flush();
        return anywhere.size() + third.size() + " hosts, " + kept.size() + " patterns, " + cosmetic + " cosmetic";
    }

    /** Number of blocking rules, to refuse a truncated or wrong download. */
    public int size() {
        return network.size();
    }

    private static final Set<String> COMMON = new HashSet<String>(java.util.Arrays.asList(
            "http", "https", "www", "com", "net", "org", "js", "html", "php", "images", "cdn", "api", "static", "ads", "ad", "min"));

    private static boolean isHostRule(String line, String tail) {
        if (!line.startsWith("||") || !line.endsWith(tail)) return false;
        for (int i = 2; i < line.length() - tail.length(); i++) {
            char c = line.charAt(i);
            if (!(c >= 'a' && c <= 'z' || c >= '0' && c <= '9' || c == '.' || c == '-' || c == '_')) return false;
        }
        return line.length() > tail.length() + 2;
    }

    private static String switchHost(String line) {
        if (!line.startsWith("@@||")) return null;
        int end = 4;
        while (end < line.length() && (Character.isLetterOrDigit(line.charAt(end)) || line.charAt(end) == '.' || line.charAt(end) == '-')) end++;
        // a path-scoped switch would be applied to the whole site
        return end < line.length() && "^$".indexOf(line.charAt(end)) >= 0
                && (line.charAt(end) == '$' || end + 1 < line.length() && line.charAt(end + 1) == '$') ? line.substring(4, end) : null;
    }

    /** Whole words of the pattern: those a matching address is certain to contain as whole words too. */
    static List<String> tokens(String line) {
        List<String> out = new ArrayList<String>();
        String s = line.startsWith("@@") ? line.substring(2) : line;
        if (s.startsWith("/") && Rule.parse(line) != null && isRegex(s)) return out;
        int o = Rule.optionStart(s);
        if (o >= 0) s = s.substring(0, o);
        s = s.toLowerCase(Locale.ROOT);
        for (int i = 0; i < s.length(); ) {
            if (!word(s.charAt(i))) { i++; continue; }
            int j = i;
            while (j < s.length() && word(s.charAt(j))) j++;
            boolean left = i > 0 && s.charAt(i - 1) != '*';
            boolean right = j < s.length() && s.charAt(j) != '*';
            if (left && right && j - i > 1) out.add(s.substring(i, j));
            i = j;
        }
        return out;
    }

    private static boolean isRegex(String s) {
        int close = s.lastIndexOf('/');
        return close > 1 && (close == s.length() - 1 || s.charAt(close + 1) == '$');
    }

    static boolean word(char c) {
        return c >= 'a' && c <= 'z' || c >= '0' && c <= '9' || c == '%';
    }

    private static long[] array(TreeSet<Long> set) {
        long[] out = new long[set.size()];
        int i = 0;
        for (long v : set) out[i++] = v;
        return out;
    }
}
