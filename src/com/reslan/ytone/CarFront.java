package com.reslan.ytone;

import android.content.Context;
import android.graphics.Color;
import android.graphics.Typeface;
import android.view.Gravity;
import android.view.View;
import android.widget.TextView;

/** In the car: as many videos at once as the screen has room for, and nothing else but the name of the list. */
final class CarFront extends Front {
    /** How wide a video is at least. */
    private static final int WIDTH = 200, HEAD = 40, GAP = 12;
    /** Whose list it is or what was looked for. It goes up with the first row. */
    private final TextView head;

    CarFront(Context context, Owner owner) {
        super(context, owner);
        head = words(17, Color.WHITE, 1);
        head.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        head.setGravity(Gravity.CENTER_VERTICAL);
        head.setPadding(dp(GAP + 2), 0, dp(GAP + 2), 0);
        head.setVisibility(GONE);
        grid.setHorizontalSpacing(dp(GAP));
        grid.setVerticalSpacing(dp(GAP));
        grid.setPadding(dp(GAP), dp(GAP), dp(GAP), dp(2 * GAP));
        addView(head, new LayoutParams(FILL, dp(HEAD), Gravity.TOP));
        begin();
    }

    @Override int columnsFor(int width) {
        return Math.max(2, Math.round(width / (float) dp(WIDTH)));
    }

    /** The title moves as if it were the first thing in the list. */
    @Override void scrolled() {
        if (head.getVisibility() != VISIBLE) return;
        View top = grid.getChildAt(0);
        head.setTranslationY(top == null ? 0 : grid.getFirstVisiblePosition() > 0 ? -head.getHeight() : Math.min(0, top.getTop() - grid.getPaddingTop()));
    }

    @Override void named(String name, String title) {
        head.setText(title);
        head.setVisibility(title.isEmpty() ? GONE : VISIBLE);
        head.setTranslationY(0);
        grid.setPadding(dp(GAP), dp(title.isEmpty() ? GAP : HEAD), dp(GAP), dp(2 * GAP));
    }

    @Override void coloured() {
        setBackgroundColor(dark ? Color.BLACK : Color.WHITE);
        head.setTextColor(dark ? Color.WHITE : Color.BLACK);
    }

    @Override boolean keeps() {
        return false;
    }

    @Override Cell cell() {
        final Still still = new Still(8);
        final TextView title = words(13.5f, dark ? Color.WHITE : Color.BLACK, 2), about = words(12, dark ? 0xFFA0A0A0 : 0xFF646464, 1);
        Cell c = new Cell(getContext()) {
            @Override void show(FrontList.Item x) {
                still.show(x, false);
                title.setText(x == null ? "" : x.title);
                about.setText(x == null ? "" : x.channel.isEmpty() ? x.about : x.about.isEmpty() ? x.channel : x.channel + " · " + x.about);
                setContentDescription(x == null ? null : x.title);
            }
        };
        // all are equally high, or a row would take the height of its first
        title.setLines(2);
        about.setLines(1);
        title.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        title.setPadding(dp(2), dp(5), dp(2), 0);
        about.setPadding(dp(2), dp(1), dp(2), 0);
        c.addView(still);
        c.addView(title);
        c.addView(about);
        return c;
    }
}
