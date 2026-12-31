package com.reslan.dera;
import android.webkit.*; import com.reslan.dera.filter.Engine;
final class Shields { static java.util.concurrent.atomic.AtomicInteger total = new java.util.concurrent.atomic.AtomicInteger(); static boolean blocksPopup(String a, String b) { return false; } static Engine engine() { return null; } static WebResourceResponse intercept(Tab t, WebResourceRequest r) { return null; } static WebResourceResponse interceptWorker(WebResourceRequest r) { return null; } static boolean on(String s) { return true; } static void save() {} static void setSite(String s, boolean on) {} }
