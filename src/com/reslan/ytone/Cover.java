package com.reslan.ytone;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.text.Layout;
import android.text.StaticLayout;
import android.text.TextDirectionHeuristics;
import android.text.TextPaint;
import android.text.TextUtils;
import android.view.View;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * What stands on the screen from the moment something is pressed until its page can be seen: the picture and the title of the
 * video where they are going to be, or the shapes of a list.
 */
final class Cover extends View {
    private static final ExecutorService FETCH = Executors.newSingleThreadExecutor();

    final Tab.Cover of;
    private final boolean car, dark, rtl;
    /** Where the page is going to have its video, from the top, as a part of the width. */
    private final float top;
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
    private final TextPaint words = new TextPaint(Paint.ANTI_ALIAS_FLAG);
    private final RectF box = new RectF();
    private StaticLayout title;
    private Bitmap still;
    private float stillShown;

    Cover(Context c, Tab.Cover of, float top, boolean dark, boolean car) {
        super(c);
        this.of = of;
        this.top = car ? 0 : top;
        this.car = car;
        this.dark = dark || car;
        rtl = getResources().getConfiguration().getLayoutDirection() == LAYOUT_DIRECTION_RTL;
        // the page under it is still empty
        setClickable(true);
        setBackgroundColor(car ? Color.BLACK : dark ? 0xFF0F0F0F : Color.WHITE);
        if (of.video.matches("[\\w-]{11}")) fetch();
    }

    private void fetch() {
        FETCH.execute(new Runnable() {
            @Override public void run() {
                Bitmap one = of.still.isEmpty() ? null : Pictures.load(of.still);
                final Bitmap b = one != null ? one : Pictures.load("https://i.ytimg.com/vi/" + of.video + "/hqdefault.jpg");
                if (b == null) return;
                post(new Runnable() {
                    @Override public void run() {
                        still = b;
                        invalidate();
                    }
                });
            }
        });
    }

    private float dp(float v) {
        return v * getResources().getDisplayMetrics().density;
    }

    @Override protected void onSizeChanged(int w, int h, int oldW, int oldH) {
        title = null;
    }

    @Override protected void onDraw(Canvas c) {
        float w = getWidth(), h = getHeight();
        if (car) {
            float high = Math.min(h, w * 9 / 16), wide = high * 16 / 9;
            picture(c, (w - wide) / 2, (h - high) / 2, wide, high);
        } else if (of.video.isEmpty()) {
            for (float y = dp(8); y < h; ) {
                grey(c, 0, y, w, w * 9 / 16, 0);
                y = about(c, y + w * 9 / 16 + dp(12), w) + dp(20);
            }
        } else {
            float under = top * w + w * 9 / 16;
            picture(c, 0, top * w, w, w * 9 / 16);
            under = names(c, under + dp(14), w) + dp(18);
            // the buttons under a video
            float x = dp(12);
            for (int i = 0; i < 4; i++) {
                float wide = dp(i == 0 ? 116 : 88);
                grey(c, rtl ? w - x - wide : x, under, wide, dp(36), 18);
                x += wide + dp(8);
            }
            for (float y = under + dp(60); y < h; ) {
                grey(c, 0, y, w, w * 9 / 16, 0);
                y = about(c, y + w * 9 / 16 + dp(12), w) + dp(20);
            }
        }
    }

    private void picture(Canvas c, float x, float y, float w, float h) {
        paint.setColor(Color.BLACK);
        c.drawRect(x, y, x + w, y + h, paint);
        if (still == null) return;
        // some stills are 4 to 3, with black above and below what the video shows
        int high = still.getWidth() * 9 / 16, from = Math.max(0, (still.getHeight() - high) / 2);
        stillShown = Math.min(1, stillShown + .14f);
        paint.setAlpha(Math.round(255 * stillShown));
        box.set(x, y, x + w, y + h);
        c.drawBitmap(still, new Rect(0, from, still.getWidth(), Math.min(still.getHeight(), from + high)), box, paint);
        paint.setAlpha(255);
        if (stillShown < 1) postInvalidateOnAnimation();
    }

    /** The title and whose video it is, as far as they are known. */
    private float names(Canvas c, float y, float w) {
        if (of.title.isEmpty()) return about(c, y, w);
        int wide = Math.round(w - dp(24));
        if (title == null) {
            words.setColor(dark ? Color.WHITE : 0xFF0F0F0F);
            words.setTextSize(dp(18));
            words.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
            title = StaticLayout.Builder.obtain(of.title, 0, of.title.length(), words, wide).setMaxLines(2).setEllipsize(TextUtils.TruncateAt.END)
                    .setTextDirection(TextDirectionHeuristics.FIRSTSTRONG_LTR)
                    .setAlignment(rtl == TextDirectionHeuristics.FIRSTSTRONG_LTR.isRtl(of.title, 0, of.title.length()) ? Layout.Alignment.ALIGN_NORMAL : Layout.Alignment.ALIGN_OPPOSITE).build();
        }
        c.save();
        c.translate(dp(12), y);
        title.draw(c);
        c.restore();
        y += title.getHeight() + dp(16);
        round(c, y, w);
        if (of.channel.isEmpty()) {
            line(c, y + dp(11), w, .3f);
        } else {
            words.setTextSize(dp(15));
            String name = TextUtils.ellipsize(of.channel, words, w - dp(80), TextUtils.TruncateAt.END).toString();
            words.setTextAlign(rtl ? Paint.Align.RIGHT : Paint.Align.LEFT);
            c.drawText(name, rtl ? w - dp(60) : dp(60), y + dp(18) - (words.ascent() + words.descent()) / 2, words);
            words.setTextAlign(Paint.Align.LEFT);
            // the title is drawn with these again
            words.setTextSize(dp(18));
        }
        return y + dp(36);
    }

    /** A round picture and two lines. */
    private float about(Canvas c, float y, float w) {
        round(c, y, w);
        line(c, y + dp(3), w, .72f);
        line(c, y + dp(23), w, .44f);
        return y + dp(36);
    }

    private void round(Canvas c, float y, float w) {
        grey(c, rtl ? w - dp(12) - dp(36) : dp(12), y, dp(36), dp(36), 18);
    }

    private void line(Canvas c, float y, float w, float part) {
        float wide = (w - dp(72)) * part;
        grey(c, rtl ? w - dp(60) - wide : dp(60), y, wide, dp(12), 3);
    }

    private void grey(Canvas c, float x, float y, float w, float h, float corner) {
        paint.setColor(dark ? 0xFF272727 : 0xFFEDEDED);
        box.set(x, y, x + w, y + h);
        c.drawRoundRect(box, dp(corner), dp(corner), paint);
    }
}
