package com.reslan.ytone;

import android.media.MediaCodecInfo;
import android.media.MediaCodecList;
import org.json.JSONArray;

/**
 * Which kinds of video this phone has no chip for. Its processor can work them out as well, but that is what makes it warm
 * and empties the battery; YouTube has every video in H.264 too, which every phone has a chip for.
 */
final class Codecs {
    private static JSONArray slow;

    private Codecs() {}

    /** Asking takes a moment, so it is done before the first page needs it. */
    static void start() {
        new Thread("codecs") {
            @Override public void run() {
                slow();
            }
        }.start();
    }

    /** As in the names pages use for them. Any thread. */
    static synchronized JSONArray slow() {
        if (slow != null) return slow;
        boolean avc = false, vp9 = false, av1 = false;
        for (MediaCodecInfo c : new MediaCodecList(MediaCodecList.REGULAR_CODECS).getCodecInfos()) {
            if (c.isEncoder() || !c.isHardwareAccelerated()) continue;
            for (String type : c.getSupportedTypes()) {
                avc |= type.equalsIgnoreCase("video/avc");
                vp9 |= type.equalsIgnoreCase("video/x-vnd.on2.vp9");
                av1 |= type.equalsIgnoreCase("video/av01");
            }
        }
        slow = new JSONArray();
        // without the one to fall back on, nothing is won by refusing the others
        if (avc && !av1) slow.put("av01");
        if (avc && !vp9) slow.put("vp0?9");
        Diary.note("chips: h264 " + avc + ", vp9 " + vp9 + ", av1 " + av1);
        return slow;
    }
}
