package com.reslan.ytone;

import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.util.LruCache;
import android.widget.ImageView;
import java.io.File;
import java.io.IOException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** Pictures for the app's own lists: from memory, from the phone, or else from YouTube. */
final class Pictures {
    private static final ExecutorService FETCH = Executors.newFixedThreadPool(4);
    /** In kilobytes. A large still takes half a megabyte. */
    private static final LruCache<String, Bitmap> KEPT = new LruCache<String, Bitmap>(24 * 1024) {
        @Override protected int sizeOf(String address, Bitmap b) {
            return Math.max(1, b.getByteCount() / 1024);
        }
    };

    private Pictures() {}

    /** The phone runs short. */
    static void letGo() {
        KEPT.evictAll();
    }

    /** Not for the main thread. @return null when there is none */
    static Bitmap load(String address) {
        Bitmap b = KEPT.get(address);
        if (b != null) return b;
        try {
            File f = Stills.picture(App.context(), address);
            BitmapFactory.Options o = new BitmapFactory.Options();
            // the faces are cut round, and have no corners to see through
            o.inPreferredConfig = Bitmap.Config.RGB_565;
            b = BitmapFactory.decodeFile(f.getPath(), o);
            if (b == null) f.delete();
        } catch (IOException e) {
            return null;
        }
        if (b != null) KEPT.put(address, b);
        return b;
    }

    /** A view whose picture changes as the list moves. */
    static final class Slot {
        private final ImageView view;
        private volatile String wanted = "";

        Slot(ImageView view) {
            this.view = view;
        }

        void clear() {
            wanted = "";
            view.animate().cancel();
            view.setImageDrawable(null);
        }

        /** @param or what to show when there is no such picture */
        void show(final String address, final String or) {
            if (address.equals(wanted) && view.getDrawable() != null) return;
            wanted = address;
            view.animate().cancel();
            view.setAlpha(1f);
            Bitmap b = KEPT.get(address);
            if (b != null) {
                view.setImageBitmap(b);
                return;
            }
            view.setImageDrawable(null);
            if (address.isEmpty()) return;
            FETCH.execute(new Runnable() {
                @Override public void run() {
                    // moved out of sight before its turn came
                    if (!address.equals(wanted)) return;
                    Bitmap b = load(address);
                    if (b == null && !or.isEmpty()) b = load(or);
                    if (b == null) return;
                    final Bitmap got = b;
                    App.MAIN.post(new Runnable() {
                        @Override public void run() {
                            if (!address.equals(wanted)) return;
                            view.setImageBitmap(got);
                            view.setAlpha(0f);
                            view.animate().alpha(1).setDuration(120);
                        }
                    });
                }
            });
        }
    }
}
