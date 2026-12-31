package android.net;
import java.net.*;
public class Uri {
    private final URI u; private final String s;
    private Uri(String s) { this.s = s; URI x; try { x = new URI(s); } catch (URISyntaxException e) { x = URI.create("about:bad"); } u = x; }
    public static Uri parse(String s) { return new Uri(s); }
    public String getScheme() { return u.getScheme(); }
    public boolean isHierarchical() { return !u.isOpaque(); }
    public String getHost() { return u.getHost(); }
    public String getPath() { return u.isOpaque() ? null : u.getPath(); }
    public String getLastPathSegment() { String p = getPath(); return p == null ? null : p.substring(p.lastIndexOf('/') + 1); }
    public String getQueryParameter(String k) {
        if (u.getRawQuery() == null) return null;
        for (String p : u.getRawQuery().split("&")) if (p.startsWith(k + "=")) try { return URLDecoder.decode(p.substring(k.length() + 1), "UTF-8"); } catch (java.io.UnsupportedEncodingException e) { throw new AssertionError(e); }
        return null;
    }
    public static String encode(String s) { try { return URLEncoder.encode(s, "UTF-8").replace("+", "%20"); } catch (java.io.UnsupportedEncodingException e) { throw new AssertionError(e); } }
    public String toString() { return s; }
}
