package com.reslan.ytone;
final class PlaybackService { static boolean on; static String title = ""; static void buttons(boolean a, boolean b) {} static void position(long d, long p, float r, long at) {} static void stop() { on = false; } static void update(boolean p, String t, String a, String i) { on = true; title = t; } }
