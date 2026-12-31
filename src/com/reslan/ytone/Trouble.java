package com.reslan.ytone;

import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

/** In the place of a page that didn't open: why, and a way to try again. */
final class Trouble extends LinearLayout {
    final String why;

    /** @param why "net" without a connection, or "page" */
    Trouble(Context c, String why, boolean dark, final Runnable again) {
        super(c);
        this.why = why;
        boolean net = why.equals("net");
        int ink = dark ? Color.WHITE : 0xFF0F0F0F, behind = dark ? 0xFF0F0F0F : Color.WHITE;
        setOrientation(VERTICAL);
        setGravity(Gravity.CENTER);
        setPadding(dp(32), dp(16), dp(32), dp(16));
        setBackgroundColor(behind);
        // the page under it has nothing to press
        setClickable(true);
        ImageView sign = new ImageView(c);
        sign.setImageResource(R.drawable.ic_offline);
        sign.setImageTintList(ColorStateList.valueOf(dark ? 0xFFAAAAAA : 0xFF606060));
        addView(sign, new LayoutParams(dp(56), dp(56)));
        TextView title = text(net ? R.string.no_net : R.string.no_page, 18, ink);
        title.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        title.setPadding(0, dp(14), 0, 0);
        TextView note = text(net ? R.string.no_net_note : R.string.no_page_note, 14, dark ? 0xFFAAAAAA : 0xFF606060);
        note.setPadding(0, dp(6), 0, dp(20));
        TextView b = text(R.string.try_again, 15, behind);
        b.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        GradientDrawable g = new GradientDrawable();
        g.setColor(ink);
        g.setCornerRadius(dp(24));
        b.setBackground(g);
        b.setPadding(dp(24), 0, dp(24), 0);
        b.getLayoutParams().height = dp(48);
        b.setOnClickListener(new OnClickListener() {
            @Override public void onClick(View v) {
                again.run();
            }
        });
    }

    private TextView text(int words, float size, int colour) {
        TextView t = new TextView(getContext());
        t.setText(words);
        t.setTextSize(TypedValue.COMPLEX_UNIT_DIP, size);
        t.setTextColor(colour);
        t.setGravity(Gravity.CENTER);
        addView(t, new LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT));
        return t;
    }

    private int dp(float v) {
        return Math.round(v * getResources().getDisplayMetrics().density);
    }
}
