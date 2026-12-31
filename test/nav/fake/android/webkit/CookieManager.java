package android.webkit;

/** Keeps one line of cookies for all sites. */
public class CookieManager {
    public static String kept = "PREF=1; SAPISID=x";
    private static final CookieManager ONE = new CookieManager();
    public static CookieManager getInstance() { return ONE; }
    public String getCookie(String url) { return kept; }
    public void setAcceptCookie(boolean on) {}
    public void setAcceptThirdPartyCookies(WebView v, boolean on) {}
    public void removeAllCookies(ValueCallback<Boolean> then) { kept = null; }
    public void flush() {}
}
