package org.chromium.support_lib_boundary;

import android.webkit.CookieManager;
import android.webkit.ServiceWorkerController;
import android.webkit.WebStorage;

public interface ProfileBoundaryInterface {
    CookieManager getCookieManager();

    WebStorage getWebStorage();

    ServiceWorkerController getServiceWorkerController();
}
