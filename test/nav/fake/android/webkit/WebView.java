package android.webkit;
import android.content.Context;
import android.graphics.Bitmap;
import android.os.*;
import java.util.*;
import java.util.regex.*;
/** A page with a history. Every document that is loaded is another one: what a list shows changes with it. */
public class WebView extends android.widget.AbsoluteLayout {
    public static final int RENDERER_PRIORITY_IMPORTANT = 2;
    public static final class HitTestResult { public static final int IMAGE_TYPE = 5, SRC_ANCHOR_TYPE = 7, SRC_IMAGE_ANCHOR_TYPE = 8; public String getExtra() { return null; } public int getType() { return 0; } }
    public class WebViewTransport { public void setWebView(WebView v) {} }
    public interface FindListener { void onFindResultReceived(int a, int b, boolean c); }
    public static final class Entry { public final String url; public final int document; Entry(String url, int document) { this.url = url; this.document = document; } }
    public static int documents, alive;
    private static final Handler H = new Handler();
    public final List<Entry> history = new ArrayList<Entry>();
    public int index = -1, scroll;
    public boolean gone, paused;
    /** The next pages don't come. */
    public static boolean offline;
    public final List<String> orders = new ArrayList<String>();
    private WebViewClient client;
    public WebView(Context c) { super(c); alive++; }
    public void setWebViewClient(WebViewClient c) { client = c; }
    public void setWebChromeClient(WebChromeClient c) {}
    public WebSettings getSettings() { try { return (WebSettings) Blank.of(WebSettings.class); } catch (Exception e) { throw new AssertionError(e); } }
    private static final class Blank { static Object of(Class<?> c) throws Exception { return Class.forName("Blank").getMethod("of", Class.class).invoke(null, c); } }
    public void loadUrl(final String url) { if (gone) throw new IllegalStateException("destroyed"); H.postDelayed(new Runnable() { public void run() { arrive(url, true); } }, 300); }
    private void arrive(String url, boolean add) {
        if (gone) return;
        if (add) { while (history.size() > index + 1) history.remove(history.size() - 1); index++; } else history.remove(index);
        history.add(index, new Entry(url, ++documents));
        scroll = 0;
        client.onPageStarted(this, url, (Bitmap) null);
        client.doUpdateVisitedHistory(this, url, !add);
        if (offline) client.onReceivedError(this, new WebResourceRequest() { public android.net.Uri getUrl() { return android.net.Uri.parse(now().url); } public boolean isForMainFrame() { return true; } public boolean isRedirect() { return false; } public boolean hasGesture() { return false; } public String getMethod() { return "GET"; } public Map<String, String> getRequestHeaders() { return new HashMap<String, String>(); } }, new WebResourceError());
        client.onPageCommitVisible(this, url);
        client.onPageFinished(this, url);
    }
    /** The page goes on by itself, without loading. */
    public void goesTo(String url) { while (history.size() > index + 1) history.remove(history.size() - 1); history.add(new Entry(url, history.get(index).document)); index++; client.doUpdateVisitedHistory(this, url, false); }
    public Entry now() { return index < 0 ? null : history.get(index); }
    public void reload() { final String u = now().url; H.postDelayed(new Runnable() { public void run() { arrive(u, false); } }, 300); }
    public boolean canGoBack() { return index > 0; }
    public boolean canGoForward() { return index < history.size() - 1; }
    public void goBack() { goBackOrForward(-1); }
    public void goForward() { goBackOrForward(1); }
    public void goBackOrForward(int by) {
        int from = history.get(index).document; index += by;
        if (history.get(index).document != from) { history.set(index, new Entry(now().url, ++documents)); client.onPageStarted(this, now().url, null); }
        client.doUpdateVisitedHistory(this, now().url, false);
    }
    public WebBackForwardList copyBackForwardList() { return new WebBackForwardList() { public int getCurrentIndex() { return index; } }; }
    public void evaluateJavascript(String s, ValueCallback<String> done) {
        if (gone) throw new IllegalStateException("destroyed");
        Matcher m = Pattern.compile("__deraCmd\\((.*?)\\)+$").matcher(s);
        String order = m.find() ? m.group(1) : s;
        orders.add(order);
        if (order.startsWith("\"seek\"")) at = Double.parseDouble(order.substring(7));
        if (order.contains("'probe'")) { done.onReceiveValue("{\"path\":\"/\",\"ids\":9,\"videos\":9,\"titles\":9,\"names\":9,\"chips\":5,\"first\":\"bbbbbbbbbb1\",\"quality\":[\"hd1080\"],\"height\":720,\"named\":true,\"next\":true,\"share\":1,\"length\":600,\"at\":" + at + "}"); return; }
        if (order.startsWith("'go'")) { if (scroll > 0) scroll = 0; else reload(); if (done != null) done.onReceiveValue("true"); }
        else if (done != null) done.onReceiveValue("false");
    }
    public static android.content.pm.PackageInfo getCurrentWebViewPackage() { return null; }
    private double at = 12;
    public WebBackForwardList saveState(Bundle b) { return null; }
    public WebBackForwardList restoreState(Bundle b) { return null; }
    public void onPause() { paused = true; }
    public void onResume() { paused = false; }
    public void stopLoading() {}
    public void destroy() { gone = true; alive--; }
    public void clearCache(boolean b) {}
    public String getUrl() { return now() == null ? null : now().url; }
    public HitTestResult getHitTestResult() { return new HitTestResult(); }
    public void addJavascriptInterface(Object o, String n) {}
    public void setWebViewRenderProcessClient(WebViewRenderProcessClient c) {}
    public void setRendererPriorityPolicy(int a, boolean b) {}
    public void setDownloadListener(DownloadListener l) {}
    public void setFindListener(FindListener l) {}
    public void findAllAsync(String s) {}
    public void findNext(boolean b) {}
    public void requestFocusNodeHref(Message m) {}
    protected void onWindowVisibilityChanged(int v) {}
}
