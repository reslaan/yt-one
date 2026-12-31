import com.reslan.ytone.filter.*;
import java.io.*;
public class EngineTest {
    static int failed, run;
    static void check(String what, boolean ok) { run++; if (!ok) { failed++; System.out.println("FAIL " + what); } }
    static Engine of(String rules) throws Exception {
        com.reslan.ytone.filter.Compiler c = new com.reslan.ytone.filter.Compiler();
        c.add(new BufferedReader(new StringReader(rules)));
        ByteArrayOutputStream b = new ByteArrayOutputStream();
        c.write(new DataOutputStream(b));
        return Engine.load(new ByteArrayInputStream(b.toByteArray()));
    }
    public static void main(String[] a) throws Exception {
        Engine e = of("||ads.com^\n||track.net^$third-party\n/banner/*/img^\n|https://start.com/x\nend.gif|\n@@||ads.com/ok/\n"
            + "||only.com^$script,domain=site.com|~sub.site.com\n||imp.com^$important\n@@||imp.com^\n/ad[0-9]+\\.js/\n||bad.com^\n||bad.com^$badfilter\n"
            + "||pop.com^$popup\n||pat.com/a*b/c$xhr\n||ent.com^$domain=google.*\n||case.com/AbC$match-case\n||csp.com^$csp=x\n&adslot=\n*$script,domain=x.com\n"
            + "##.ad-box\n###top-ad\nsite.com##.promo\nsite.com#@#.ad-box\n~no.com##.maybe\ngoogle.*##.g\n##div[id^=\"ad\"]\n##.x:has-text(a)\nsite.com##+js(foo)\n@@||gh.com^$generichide\n!#if env_firefox\n||ff.com^\n!#endif\n||after.com^\n");
        int S = Type.SCRIPT, I = Type.IMAGE;
        check("host", e.blocks("https://ads.com/a.js", "site.com", S));
        check("subdomain", e.blocks("https://x.y.ads.com/a.js", "site.com", S));
        check("not suffix", !e.blocks("https://badads.com/a.js", "site.com", S));
        check("exception", !e.blocks("https://ads.com/ok/a.js", "site.com", S));
        check("third", e.blocks("https://track.net/t", "site.com", S));
        check("own site", !e.blocks("https://cdn.track.net/t", "www.track.net", S));
        check("wildcard sep", e.blocks("https://z.com/banner/9/img?x", "z.com", I));
        check("sep at end", e.blocks("https://z.com/banner/9/img", "z.com", I));
        check("sep no", !e.blocks("https://z.com/banner/9/imgs", "z.com", I));
        check("start", e.blocks("https://start.com/xy", "z.com", I));
        check("start no", !e.blocks("https://q.com/?u=https://start.com/xy", "z.com", I));
        check("end", e.blocks("https://q.com/end.gif", "z.com", I));
        check("end no", !e.blocks("https://q.com/end.gif?1", "z.com", I));
        check("domain", e.blocks("https://only.com/a.js", "www.site.com", S));
        check("domain not", !e.blocks("https://only.com/a.js", "sub.site.com", S));
        check("domain other", !e.blocks("https://only.com/a.js", "o.com", S));
        check("type", !e.blocks("https://only.com/a.png", "site.com", I));
        check("important", e.blocks("https://imp.com/a", "site.com", S));
        check("regex", e.blocks("https://q.com/ad12.js", "z.com", S));
        check("badfilter", !e.blocks("https://bad.com/", "z.com", S));
        check("popup", e.blocks("https://pop.com/", "z.com", Type.POPUP));
        check("popup only", !e.blocks("https://pop.com/", "z.com", S));
        check("middle", e.blocks("https://pat.com/azzb/c", "z.com", Type.XHR));
        check("entity", e.blocks("https://ent.com/", "www.google.com.sa", S));
        check("entity no", !e.blocks("https://ent.com/", "notgoogle.com", S));
        check("case", e.blocks("https://case.com/AbC", "z.com", S));
        check("case no", !e.blocks("https://case.com/abc", "z.com", S));
        check("csp skipped", !e.blocks("https://csp.com/abc", "z.com", S));
        check("amp token", e.blocks("https://q.com/?a=1&adslot=2", "z.com", S));
        check("star domain", e.blocks("https://any.com/1", "x.com", S));
        check("star domain no", !e.blocks("https://any.com/1", "y.com", S));
        check("ifdef", !e.blocks("https://ff.com/1", "y.com", S));
        check("after ifdef", e.blocks("https://after.com/1", "y.com", S));
        check("junk", !e.blocks("data:text/html,x", "y.com", S) && !e.blocks("https://", "", S));
        check("css site", e.siteCss("www.site.com").contains(".promo{"));
        check("css complex", e.siteCss("o.com").contains("div[id^=\"ad\"]{") && !e.siteCss("o.com").contains(".promo"));
        check("css generic", e.genericCss("o.com", new String[] {".ad-box", "#top-ad", ".zz"}).split("\n").length == 2);
        check("css except", e.genericCss("site.com", new String[] {".ad-box"}).isEmpty());
        check("css not", !e.genericCss("o.com", new String[] {".maybe"}).isEmpty() && e.genericCss("no.com", new String[] {".maybe"}).isEmpty());
        check("css entity", e.siteCss("www.google.com.sa").contains(".g{"));
        check("css procedural", !e.siteCss("o.com").contains("has-text"));
        check("ghide", e.siteCss("gh.com").isEmpty() && e.genericCss("a.gh.com", new String[] {".ad-box"}).isEmpty());
        check("registrable", Domains.registrable("a.b.com.sa").equals("b.com.sa") && Domains.registrable("a.b.com").equals("b.com") && Domains.registrable("1.2.3.4").equals("1.2.3.4") && Domains.registrable("b.com.sa").equals("b.com.sa"));
        check("host parse", Domains.host("https://U:p@Ex.com:80/x").equals("ex.com") && Domains.host("https://e.com?a@b").equals("e.com"));
        if (a.length > 0) real(a[0]);
        System.out.println(run - failed + "/" + run + " passed");
        if (failed > 0) System.exit(1);
    }
    static void real(String file) throws Exception {
        for (int k = 0; k < 3; k++) { long t = System.nanoTime(); Engine.load(new FileInputStream(file)); System.out.println("load " + (System.nanoTime() - t) / 1000 + " us"); }
        Engine e = Engine.load(new FileInputStream(file));
        String[][] bad = {{"https://googleads.g.doubleclick.net/pagead/id","www.youtube.com","8"},{"https://www.google-analytics.com/analytics.js","cnn.com","1"},{"https://pagead2.googlesyndication.com/pagead/js/adsbygoogle.js","kooora.com","1"},{"https://connect.facebook.net/en_US/fbevents.js","noon.com","1"},{"https://static.criteo.net/js/ld/ld.js","aljazeera.net","1"},{"https://securepubads.g.doubleclick.net/tag/js/gpt.js","sabq.org","1"},{"https://www.youtube.com/pagead/interaction/?ai=1","m.youtube.com","8"},{"https://cdn.taboola.com/libtrc/x/loader.js","cnn.com","1"},{"https://www.googletagmanager.com/gtm.js?id=1","argaam.com","1"}};
        String[][] good = {{"https://rr4---sn-abc.googlevideo.com/videoplayback?expire=1&ei=x&mime=video%2Fmp4","m.youtube.com","64"},{"https://m.youtube.com/youtubei/v1/player?prettyPrint=false","m.youtube.com","8"},{"https://i.ytimg.com/vi/abc/hqdefault.jpg","m.youtube.com","2"},{"https://www.gstatic.com/youtube/img/x.png","m.youtube.com","2"},{"https://accounts.google.com/gsi/client","x.com","1"},{"https://code.jquery.com/jquery-3.6.0.min.js","a.com","1"},{"https://ar.wikipedia.org/w/load.php?lang=ar","ar.wikipedia.org","1"},{"https://www.absher.sa/main.js","www.absher.sa","1"},{"https://js.stripe.com/v3/","shop.com","1"},{"https://m.youtube.com/s/player/abc/player_ias.vflset/ar/base.js","m.youtube.com","1"}};
        for (String[] b : bad) check("real block " + b[0], e.blocks(b[0], b[1], Integer.parseInt(b[2])));
        for (String[] g : good) check("real allow " + g[0], !e.blocks(g[0], g[1], Integer.parseInt(g[2])));
        String[][] all = new String[bad.length + good.length][]; System.arraycopy(bad, 0, all, 0, bad.length); System.arraycopy(good, 0, all, bad.length, good.length);
        long cold = System.nanoTime(); Engine f = Engine.load(new FileInputStream(file)); cold = System.nanoTime(); for (String[] x : all) f.blocks(x[0], x[1], Integer.parseInt(x[2])); cold = System.nanoTime() - cold;
        for (int w = 0; w < 3000; w++) for (String[] x : all) e.blocks(x[0], x[1], Integer.parseInt(x[2]));
        long t = System.nanoTime(); int n = 0; for (int w = 0; w < 3000; w++) for (String[] x : all) { e.blocks(x[0], x[1], Integer.parseInt(x[2])); n++; }
        System.out.println("match: first page " + cold / all.length / 1000 + " us each, warm " + (System.nanoTime() - t) / n + " ns each");
        for (String h : new String[] {"m.youtube.com", "www.google.com", "aljazeera.net"}) System.out.println(h + " css " + e.siteCss(h).length() + " chars");
        System.out.println(e.siteCss("m.youtube.com").replace("{display:none!important}", "").substring(0, 900));
    }
}
