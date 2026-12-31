package com.reslan.ytone.filter;

import java.io.BufferedInputStream;
import java.io.DataInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/** Answers "should this be blocked?" and "what should this page hide?". Immutable, so any thread may ask. */
public final class Engine {
    private static final Rule[] NO_RULES = new Rule[0];

    private final long[] hosts, thirdPartyHosts;
    private final HashIndex block, allow, switches, specific, generic;
    /** Rules are parsed the first time a page needs them. */
    private final ConcurrentHashMap<Integer, Rule[]> blockCache = new ConcurrentHashMap<Integer, Rule[]>();
    private final ConcurrentHashMap<Integer, Rule[]> allowCache = new ConcurrentHashMap<Integer, Rule[]>();

    private Engine(DataInputStream in) throws IOException {
        if (in.readInt() != Compiler.MAGIC || in.readInt() != Compiler.VERSION) throw new IOException("not a filter file of this version");
        hosts = HashIndex.readLongs(in);
        thirdPartyHosts = HashIndex.readLongs(in);
        block = HashIndex.read(in);
        allow = HashIndex.read(in);
        switches = HashIndex.read(in);
        specific = HashIndex.read(in);
        generic = HashIndex.read(in);
    }

    public static Engine load(InputStream in) throws IOException {
        DataInputStream data = new DataInputStream(new BufferedInputStream(in, 1 << 16));
        try {
            return new Engine(data);
        } finally {
            data.close();
        }
    }

    /** @param source host of the page or frame that asks */
    public boolean blocks(String url, String source, int type) {
        // data in the address can be huge and never decides a rule
        if (url.length() > 2048) url = url.substring(0, 2048);
        String lower = url.toLowerCase(Locale.ROOT);
        int start = lower.indexOf("://") + 3;
        if (start < 3) return false;
        String host = Domains.host(lower);
        if (host.isEmpty()) return false;
        int hostStart = lower.indexOf(host, start);
        int hostEnd = hostStart + host.length();
        boolean third = !Domains.registrable(host).equals(Domains.registrable(source));
        long[] tokens = tokens(lower);

        boolean blocked = (type & Type.DEFAULT) != 0 && hostListed(host, third);
        if (!blocked) {
            Rule hit = first(block, blockCache, tokens, url, lower, hostStart, hostEnd, source, third, type);
            if (hit == null) return false;
            if (hit.important) return true;
        }
        return first(allow, allowCache, tokens, url, lower, hostStart, hostEnd, source, third, type) == null;
    }

    private boolean hostListed(String host, boolean third) {
        for (int i = 0; i >= 0; ) {
            long h = Hashing.hash(host, i, host.length());
            if (Arrays.binarySearch(hosts, h) >= 0 || third && Arrays.binarySearch(thirdPartyHosts, h) >= 0) return true;
            int dot = host.indexOf('.', i);
            i = dot < 0 ? -1 : dot + 1;
        }
        return false;
    }

    private static Rule first(HashIndex index, ConcurrentHashMap<Integer, Rule[]> cache, long[] tokens, String url, String lower,
            int hostStart, int hostEnd, String source, boolean third, int type) {
        Rule found = null;
        for (long token : tokens) {
            int at = index.find(token);
            if (at < 0) continue;
            for (Rule r : rules(index, cache, at)) {
                if (found != null && !r.important) continue;
                if (r.matches(url, lower, hostStart, hostEnd, source, third, type)) {
                    if (r.important) return r;
                    found = r;
                }
            }
        }
        return found;
    }

    private static Rule[] rules(HashIndex index, ConcurrentHashMap<Integer, Rule[]> cache, int at) {
        Rule[] got = cache.get(at);
        if (got != null) return got;
        List<Rule> parsed = new ArrayList<Rule>();
        for (String line : index.at(at)) {
            Rule r = Rule.parse(line);
            if (r != null) parsed.add(r);
        }
        got = parsed.toArray(NO_RULES);
        cache.put(at, got);
        return got;
    }

    /** Hashes of the whole words of an address, plus 0 for the rules that have none. */
    private static long[] tokens(String lower) {
        long[] out = new long[32];
        int n = 1;
        for (int i = 0; i < lower.length(); ) {
            if (!Compiler.word(lower.charAt(i))) { i++; continue; }
            int j = i;
            while (j < lower.length() && Compiler.word(lower.charAt(j))) j++;
            if (j - i > 1) {
                if (n == out.length) out = Arrays.copyOf(out, n * 2);
                out[n++] = Hashing.hash(lower, i, j);
            }
            i = j;
        }
        return Arrays.copyOf(out, n);
    }

    /** Style that hides this site's ads: its own rules plus the few generic ones that can't be looked up by name. */
    public String siteCss(String host) {
        if (switchedOff(host, "e")) return "";
        Set<String> hide = new LinkedHashSet<String>();
        Set<String> except = exceptions(host, hide);
        if (!switchedOff(host, "g")) hide.addAll(Arrays.asList(generic.get(0)));
        hide.removeAll(except);
        return css(hide);
    }

    /** Style for the generic rules about the classes (".x") and ids ("#x") a page turned out to have. */
    public String genericCss(String host, String[] names) {
        if (switchedOff(host, "e") || switchedOff(host, "g")) return "";
        Set<String> hide = new LinkedHashSet<String>();
        for (String name : names) if (name.length() > 1) hide.addAll(Arrays.asList(generic.get(Hashing.hash(name))));
        if (hide.isEmpty()) return "";
        hide.removeAll(exceptions(host, new HashSet<String>()));
        return css(hide);
    }

    private Set<String> exceptions(String host, Set<String> hide) {
        Set<String> except = new HashSet<String>();
        collect("*", hide, except);
        for (int i = 0; i >= 0; ) {
            collect(host.substring(i), hide, except);
            int dot = host.indexOf('.', i);
            i = dot < 0 ? -1 : dot + 1;
        }
        String entity = Domains.entity(host);
        if (!entity.isEmpty()) collect(entity + ".*", hide, except);
        return except;
    }

    private void collect(String domain, Set<String> hide, Set<String> except) {
        for (String line : specific.get(Hashing.hash(domain))) {
            (line.charAt(0) == '-' ? except : hide).add(line.substring(1));
        }
    }

    private boolean switchedOff(String host, String what) {
        for (int i = 0; i >= 0; ) {
            if (Arrays.asList(switches.get(Hashing.hash(host.substring(i)))).contains(what)) return true;
            int dot = host.indexOf('.', i);
            i = dot < 0 ? -1 : dot + 1;
        }
        return false;
    }

    /** One rule per selector: a browser drops a whole list when it can't read one selector of it. */
    private static String css(Set<String> selectors) {
        StringBuilder b = new StringBuilder(selectors.size() * 40);
        for (String s : selectors) if (!s.isEmpty()) b.append(s).append("{display:none!important}\n");
        return b.toString();
    }
}
