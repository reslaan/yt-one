package com.reslan.ytone.filter;

import java.util.Locale;
import java.util.regex.Pattern;
import java.util.regex.PatternSyntaxException;

/** One network rule (Adblock Plus / uBlock syntax). parse() returns null for anything the engine can't honour. */
final class Rule {
    static final int THIRD = 1, FIRST = 2;

    boolean exception, important, matchCase;
    int types;
    int party;
    String[] include, exclude;
    /** Host-scoped cosmetic switch ($generichide / $elemhide) instead of a network rule. */
    boolean genericHide, elemHide;

    private String pattern;
    private boolean hostAnchor, startAnchor, endAnchor;
    private Pattern regex;

    static Rule parse(String line) {
        Rule r = new Rule();
        String s = line;
        if (s.startsWith("@@")) {
            r.exception = true;
            s = s.substring(2);
        }
        boolean isRegex = false;
        int dollar;
        if (s.startsWith("/") && s.length() > 2) {
            int close = s.lastIndexOf('/');
            isRegex = close > 1 && (close == s.length() - 1 || s.charAt(close + 1) == '$');
            dollar = isRegex ? (close == s.length() - 1 ? -1 : close + 1) : optionStart(s);
        } else {
            dollar = optionStart(s);
        }
        if (dollar >= 0) {
            if (!r.options(s.substring(dollar + 1))) return null;
            s = s.substring(0, dollar);
        }
        if (r.types == 0) r.types = Type.DEFAULT;
        if (isRegex) {
            try {
                r.regex = Pattern.compile(s.substring(1, s.length() - 1), r.matchCase ? 0 : Pattern.CASE_INSENSITIVE);
            } catch (PatternSyntaxException e) {
                return null;
            }
            r.pattern = "";
            return r;
        }
        if (s.startsWith("||")) {
            r.hostAnchor = true;
            s = s.substring(2);
        } else if (s.startsWith("|")) {
            r.startAnchor = true;
            s = s.substring(1);
        }
        if (s.endsWith("|")) {
            r.endAnchor = true;
            s = s.substring(0, s.length() - 1);
        }
        while (s.startsWith("*")) {
            s = s.substring(1);
            r.startAnchor = r.hostAnchor = false;
        }
        while (s.endsWith("*")) {
            s = s.substring(0, s.length() - 1);
            r.endAnchor = false;
        }
        // a pattern that matches everything is only safe when it is tied to some sites
        if (s.length() < 2 && r.include == null) return null;
        r.pattern = r.matchCase ? s : s.toLowerCase(Locale.ROOT);
        return r;
    }

    /** Options start at the last '$' that is followed by something that looks like an option. */
    static int optionStart(String s) {
        int i = s.lastIndexOf('$');
        while (i >= 0) {
            if (i + 1 < s.length()) {
                char c = s.charAt(i + 1);
                if (c == '~' || c == '_' || (c >= 'a' && c <= 'z') || (c >= '0' && c <= '9')) return i;
            }
            i = s.lastIndexOf('$', i - 1);
        }
        return -1;
    }

    private boolean options(String text) {
        int excluded = 0;
        for (String raw : text.split(",")) {
            String o = raw.trim();
            if (o.isEmpty() || o.charAt(0) == '_') continue;
            boolean not = o.charAt(0) == '~';
            if (not) o = o.substring(1);
            int eq = o.indexOf('=');
            String name = eq < 0 ? o : o.substring(0, eq);
            String value = eq < 0 ? "" : o.substring(eq + 1);
            switch (name) {
                case "third-party": case "3p": party = not ? FIRST : THIRD; break;
                case "first-party": case "1p": party = not ? THIRD : FIRST; break;
                case "important": important = true; break;
                case "match-case": matchCase = true; break;
                case "domain": case "from": if (!domains(value)) return false; break;
                case "all": types |= Type.DEFAULT | Type.POPUP; break;
                // the block itself still applies; the replacement resource is ours
                case "redirect": case "rewrite": case "mp4": case "empty": break;
                case "generichide": case "ghide": genericHide = true; break;
                case "elemhide": case "ehide": elemHide = true; break;
                default:
                    int t = Type.fromOption(name);
                    if (t == 0) return false;
                    if (not) excluded |= t; else types |= t;
            }
        }
        if (genericHide || elemHide) return exception;
        if (excluded != 0) types = (types == 0 ? Type.DEFAULT : types) & ~excluded;
        // only about opening documents: not something a resource request can match
        return types != Type.DOCUMENT;
    }

    private boolean domains(String value) {
        int in = 0, out = 0;
        String[] parts = value.toLowerCase(Locale.ROOT).split("\\|");
        for (String d : parts) if (d.startsWith("~")) out++; else in++;
        include = in == 0 ? null : new String[in];
        exclude = out == 0 ? null : new String[out];
        in = out = 0;
        for (String d : parts) {
            if (d.startsWith("/")) return false;
            if (d.startsWith("~")) exclude[out++] = d.substring(1); else include[in++] = d;
        }
        return true;
    }

    boolean matches(String url, String lower, int hostStart, int hostEnd, String source, boolean third, int type) {
        if ((types & type) == 0) return false;
        if (party == THIRD && !third || party == FIRST && third) return false;
        if (exclude != null && inList(source, exclude)) return false;
        if (include != null && !inList(source, include)) return false;
        if (regex != null) return regex.matcher(url).find();
        String text = matchCase ? url : lower;
        if (hostAnchor) {
            for (int i = hostStart; i >= 0 && i < hostEnd; ) {
                if (matchAt(text, i, 0)) return true;
                i = text.indexOf('.', i) + 1;
                if (i == 0) return false;
            }
            return false;
        }
        if (startAnchor) return matchAt(text, 0, 0);
        return findFrom(text, 0, 0);
    }

    private static boolean inList(String host, String[] list) {
        for (String d : list) {
            if (d.endsWith(".*")) {
                if (Domains.entity(host).equals(d.substring(0, d.length() - 2))) return true;
            } else if (Domains.sameOrSub(host, d)) {
                return true;
            }
        }
        return false;
    }

    /** Matches pattern[p..] with text[t..], anchored at t. */
    private boolean matchAt(String text, int t, int p) {
        int n = pattern.length(), m = text.length();
        for (; p < n; p++) {
            char c = pattern.charAt(p);
            if (c == '*') return findFrom(text, t, p + 1);
            if (t == m) return c == '^' && p == n - 1; // ^ also stands for the end of the address
            char u = text.charAt(t++);
            if (c == '^' ? !separator(u) : c != u) return false;
        }
        return !endAnchor || t == m;
    }

    private boolean findFrom(String text, int t, int p) {
        if (p >= pattern.length()) return true;
        char first = pattern.charAt(p);
        boolean literal = first != '^' && first != '*';
        for (; t <= text.length(); t++) {
            if (literal) {
                t = text.indexOf(first, t);
                if (t < 0) return false;
            }
            if (matchAt(text, t, p)) return true;
        }
        return false;
    }

    static boolean separator(char c) {
        return !(c >= 'a' && c <= 'z' || c >= 'A' && c <= 'Z' || c >= '0' && c <= '9'
                || c == '_' || c == '-' || c == '.' || c == '%');
    }
}
