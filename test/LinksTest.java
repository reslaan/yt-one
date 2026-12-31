package com.reslan.ytone;
import java.util.*;
public class LinksTest {
    static void eq(String a, String b) { if (!a.equals(b)) throw new AssertionError(a + " != " + b); }
    public static void main(String[] x) {
        Set<String> none = Collections.emptySet();
        eq(Links.clean("https://a.com/?utm_source=x&id=5&fbclid=1#t"), "https://a.com/?id=5#t");
        eq(Links.clean("https://a.com/?utm_source=x"), "https://a.com/");
        eq(Links.clean("https://a.com/?a&b=&&c"), "https://a.com/?a&b=&&c");
        eq(Links.clean("https://a.com/#/?utm_source=x"), "https://a.com/#/?utm_source=x");
        eq(Links.upgrade("http://a.com/x", none), "https://a.com/x");
        eq(Links.upgrade("HTTP://a.com/x", none), "https://a.com/x");
        eq(Links.upgrade("http://192.168.1.1/", none), "http://192.168.1.1/");
        eq(Links.upgrade("http://a.com:8080/", none), "http://a.com:8080/");
        eq(Links.upgrade("http://a.com/", Collections.singleton("a.com")), "http://a.com/");
        eq(Links.clean("https://l.facebook.com/l.php?u=https%3A%2F%2Fa.com%2F%3Fid%3D1%26fbclid%3Dx&h=9"), "https://a.com/?id=1");
        eq(Links.clean("https://www.google.com/url?sa=t&url=https%3A%2F%2Fa.com%2Fx&ved=2"), "https://a.com/x");
        eq(Links.clean("https://www.google.com/url?q=javascript%3Aalert(1)"), "https://www.google.com/url?q=javascript%3Aalert(1)");
        eq(Links.clean("https://www.google.com.sa/amp/s/a.com/x"), "https://a.com/x");
        eq(Links.clean("https://www.google.com/search?q=https%3A%2F%2Fa.com"), "https://www.google.com/search?q=https%3A%2F%2Fa.com");
        eq(Links.clean("https://a.com"), "https://a.com");
        try {
            eq(IconLinks.best("<link rel=icon href=/f.ico><link rel='apple-touch-icon' sizes='76x76' href='/76.png'><LINK rel=\"apple-touch-icon-precomposed\" sizes=\"180x180\" href=\"//s.a.com/180.png?a=1&amp;b=2\">", "https://m.a.com/x/y"), "https://s.a.com/180.png?a=1&b=2");
            eq(IconLinks.best("<link rel=\"icon\" href=\"i/192.png\" sizes=\"192x192\"><link rel=stylesheet href=a.css><link rel=mask-icon href=m.svg>", "https://a.com/x/"), "https://a.com/x/i/192.png");
            eq(IconLinks.best("<link rel=apple-touch-icon href=t.png><link rel=icon sizes=512x512 href=big.png>", "https://a.com/"), "https://a.com/t.png");
            eq(IconLinks.best("<p>no icons, <link rel=icon href=data:image/png;base64,AA sizes=192x192>", "https://a.com/x"), "https://a.com/apple-touch-icon.png");
        } catch (java.net.MalformedURLException e) { throw new AssertionError(e); }
        System.out.println("links ok");
    }
}
