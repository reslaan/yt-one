package org.chromium.support_lib_boundary;

import android.webkit.WebView;
import java.lang.reflect.InvocationHandler;

/** The part we use of the contract between apps and the WebView on the phone. Names must stay exactly as they are. */
public interface WebViewProviderFactoryBoundaryInterface {
    InvocationHandler createWebView(WebView webview);

    String[] getSupportedFeatures();

    InvocationHandler getProfileStore();
}
