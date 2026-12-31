package com.reslan.ytone;

import android.util.Log;
import android.webkit.WebView;
import java.lang.reflect.InvocationHandler;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import org.chromium.support_lib_boundary.ProfileBoundaryInterface;
import org.chromium.support_lib_boundary.ProfileStoreBoundaryInterface;
import org.chromium.support_lib_boundary.WebViewProviderBoundaryInterface;
import org.chromium.support_lib_boundary.WebViewProviderFactoryBoundaryInterface;

/** What the WebView on the phone can do beyond Android's own API. Same door androidx.webkit uses, without the library. */
final class Chromium {
    private static final String PRIVATE = "private-";
    private static WebViewProviderFactoryBoundaryInterface factory;
    private static List<String> features;
    /** Storage of the private tabs open now; a new one for every time private tabs are opened again. */
    private static ProfileBoundaryInterface privateProfile;
    private static String privateName;

    private Chromium() {}

    private static boolean has(String feature) {
        if (features == null) {
            features = Collections.emptyList();
            try {
                Class<?> glue = Class.forName("org.chromium.support_lib_glue.SupportLibReflectionUtil", false,
                        WebView.getWebViewClassLoader());
                Method create = glue.getDeclaredMethod("createWebViewProviderFactory");
                factory = cast(WebViewProviderFactoryBoundaryInterface.class, (InvocationHandler) create.invoke(null));
                features = Arrays.asList(factory.getSupportedFeatures());
            } catch (Throwable e) {
                Log.w("Dera", "this WebView has no extras", e);
            }
        }
        return features.contains(feature) || features.contains(feature + ":1");
    }

    /**
     * Runs a script in every frame before the page's own scripts.
     * @return false when this WebView can't, and the script has to be injected on page start
     */
    static boolean addStartScript(WebView view, String script) {
        if (!has("DOCUMENT_START_SCRIPT")) return false;
        try {
            provider(view).addDocumentStartJavaScript(script, new String[] {"*"});
            return true;
        } catch (RuntimeException e) {
            Log.w("Dera", "no start script", e);
            return false;
        }
    }

    static boolean canBePrivate() {
        return has("MULTI_PROFILE");
    }

    /** Gives a page its own cookies and storage, shared only with the other private tabs. Must be the first thing done to it. */
    static ProfileBoundaryInterface makePrivate(WebView view) {
        if (privateProfile == null) {
            privateName = PRIVATE + System.currentTimeMillis();
            privateProfile = cast(ProfileBoundaryInterface.class, store().getOrCreateProfile(privateName));
        }
        provider(view).setProfile(privateName);
        return privateProfile;
    }

    static ProfileBoundaryInterface privateProfile() {
        return privateProfile;
    }

    /** The last private tab is closed. Its files go at the next start: Android can't delete a profile it has used. */
    static void forgetPrivate() {
        if (privateProfile == null) return;
        privateProfile.getCookieManager().removeAllCookies(null);
        privateProfile.getWebStorage().deleteAllData();
        privateProfile = null;
    }

    static void deleteOldPrivate() {
        if (!canBePrivate()) return;
        for (String name : new ArrayList<String>(store().getAllProfileNames())) {
            if (!name.startsWith(PRIVATE)) continue;
            try {
                store().deleteProfile(name);
            } catch (RuntimeException e) {
                Log.w("Dera", "can't delete " + name, e);
            }
        }
    }

    private static ProfileStoreBoundaryInterface store() {
        return cast(ProfileStoreBoundaryInterface.class, factory.getProfileStore());
    }

    private static WebViewProviderBoundaryInterface provider(WebView view) {
        return cast(WebViewProviderBoundaryInterface.class, factory.createWebView(view));
    }

    private static <T> T cast(Class<T> type, InvocationHandler handler) {
        return type.cast(Proxy.newProxyInstance(Chromium.class.getClassLoader(), new Class<?>[] {type}, handler));
    }
}
