package com.reslan.ytone;

import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.text.TextUtils;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;

/** What was just done, and for a few seconds the way to take it back. */
final class Snack {
    static final long STAYS = 6000;
    private final FrameLayout room;
    private View shown;
    private final Runnable gone = new Runnable() {
        @Override public void run() {
            hide();
        }
    };

    Snack(FrameLayout room) {
        this.room = room;
    }

    /** @param above how much of the bottom isn't free, in pixels */
    void show(String what, int above, final Runnable undo) {
        room.removeCallbacks(gone);
        if (shown != null) room.removeView(shown);
        LinearLayout box = new LinearLayout(room.getContext());
        box.setGravity(Gravity.CENTER_VERTICAL);
        GradientDrawable g = new GradientDrawable();
        g.setColor(0xFFF1F1F1);
        g.setCornerRadius(dp(10));
        box.setBackground(g);
        box.setElevation(dp(12));
        box.setClickable(true);
        TextView words = text(what, 0xFF0F0F0F, Typeface.NORMAL), back = text(room.getResources().getString(R.string.undo), 0xFF065FD4, Typeface.BOLD);
        words.setPadding(dp(16), 0, dp(8), 0);
        back.setPadding(dp(16), 0, dp(16), 0);
        back.setGravity(Gravity.CENTER);
        back.setMinWidth(dp(48));
        back.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                hide();
                undo.run();
            }
        });
        box.addView(words, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1));
        box.addView(back, new LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.MATCH_PARENT));
        int side = dp(10), wide = Math.min(room.getWidth() - 2 * side, dp(460));
        FrameLayout.LayoutParams p = new FrameLayout.LayoutParams(wide, dp(50), Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL);
        p.bottomMargin = above + side;
        room.addView(box, p);
        box.setTranslationY(dp(24));
        box.setAlpha(0);
        box.animate().translationY(0).alpha(1).setDuration(160);
        shown = box;
        room.postDelayed(gone, STAYS);
    }

    void hide() {
        room.removeCallbacks(gone);
        final View old = shown;
        shown = null;
        if (old == null) return;
        old.animate().alpha(0).setDuration(140).withEndAction(new Runnable() {
            @Override public void run() {
                room.removeView(old);
            }
        });
    }

    private TextView text(String words, int colour, int style) {
        TextView t = new TextView(room.getContext());
        t.setText(words);
        t.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 14.5f);
        t.setTextColor(colour);
        t.setTypeface(Typeface.DEFAULT, style);
        t.setSingleLine();
        t.setEllipsize(TextUtils.TruncateAt.END);
        t.setTextAlignment(View.TEXT_ALIGNMENT_VIEW_START);
        return t;
    }

    private int dp(float v) {
        return Math.round(v * room.getResources().getDisplayMetrics().density);
    }
}
