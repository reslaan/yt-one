package com.reslan.ytone;
import android.webkit.*;
final class Chromium { static boolean addStartScript(WebView v, String s) { return true; } static boolean canBePrivate() { return false; } static void deleteOldPrivate() {} static void forgetPrivate() {} static P makePrivate(WebView v) { return new P(); } static P privateProfile() { return new P(); }
 static class P { CookieManager getCookieManager() { return CookieManager.getInstance(); } ServiceWorkerController getServiceWorkerController() { return ServiceWorkerController.getInstance(); } } }
