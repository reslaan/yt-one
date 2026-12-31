package com.reslan.ytone;

import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.Outline;
import android.graphics.Typeface;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewConfiguration;
import android.view.ViewOutlineProvider;
import android.widget.HorizontalScrollView;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

/** On the phone: one video under the other as wide as the screen, with the search and the filters over them, which go out of the way. */
final class PhoneFront extends Front {
    private static final int BAR = 52, CHIPS = 48, WIDE = 420;
    private static final String CHANNELS = "/feed/channels";

    private final LinearLayout over, bar, chips;
    private final HorizontalScrollView chipsRoom;
    private final TextView title, channels, news;
    private final ImageView search, speak;
    private String filters = "[]";
    /** Where the list was the last time it moved, for how far that was. */
    private int lastFirst, lastTop;
    private float downX, downY, pulledFrom;
    private boolean pulling, undecided;

    PhoneFront(Context c, Owner to) {
        super(c, to);
        grid.setHorizontalSpacing(dp(12));
        over = new LinearLayout(c);
        over.setOrientation(LinearLayout.VERTICAL);
        // what is pressed here isn't for the video behind it
        over.setClickable(true);
        bar = new LinearLayout(c);
        bar.setGravity(Gravity.CENTER_VERTICAL);
        title = words(21, Color.WHITE, 1);
        title.setTypeface(Typeface.create("sans-serif", Typeface.BOLD));
        title.setPadding(dp(14), 0, dp(14), 0);
        bar.addView(title, new LinearLayout.LayoutParams(0, FILL, 1));
        title.setGravity(Gravity.CENTER_VERTICAL);
        channels = words(14, Color.WHITE, 1);
        channels.setText(R.string.all_channels);
        channels.setGravity(Gravity.CENTER);
        channels.setPadding(dp(12), 0, dp(12), 0);
        channels.setOnClickListener(new OnClickListener() {
            @Override public void onClick(View v) {
                owner.frontPlace(CHANNELS);
            }
        });
        bar.addView(channels, new LinearLayout.LayoutParams(LayoutParams.WRAP_CONTENT, FILL));
        speak = new ImageView(c);
        speak.setImageResource(R.drawable.ic_mic);
        speak.setPadding(dp(12), dp(12), dp(12), dp(12));
        speak.setContentDescription(c.getString(R.string.speak));
        speak.setOnClickListener(new OnClickListener() {
            @Override public void onClick(View v) {
                owner.frontVoice();
            }
        });
        bar.addView(speak, new LinearLayout.LayoutParams(dp(48), FILL));
        search = new ImageView(c);
        search.setImageResource(R.drawable.ic_search);
        search.setPadding(dp(12), dp(12), dp(12), dp(12));
        search.setContentDescription(c.getString(R.string.search));
        search.setOnClickListener(new OnClickListener() {
            @Override public void onClick(View v) {
                owner.frontSearch();
            }
        });
        bar.addView(search, new LinearLayout.LayoutParams(dp(52), FILL));
        over.addView(bar, new LinearLayout.LayoutParams(FILL, dp(BAR)));
        chips = new LinearLayout(c);
        chips.setGravity(Gravity.CENTER_VERTICAL);
        chips.setPadding(dp(12), 0, dp(4), 0);
        chipsRoom = new HorizontalScrollView(c);
        chipsRoom.setHorizontalScrollBarEnabled(false);
        chipsRoom.setOverScrollMode(OVER_SCROLL_NEVER);
        chipsRoom.addView(chips, new LayoutParams(LayoutParams.WRAP_CONTENT, FILL));
        chipsRoom.setVisibility(GONE);
        over.addView(chipsRoom, new LinearLayout.LayoutParams(FILL, dp(CHIPS)));
        addView(over, new LayoutParams(FILL, LayoutParams.WRAP_CONTENT, Gravity.TOP));
        news = words(14, Color.WHITE, 1);
        news.setText(R.string.new_videos);
        news.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        news.setGravity(Gravity.CENTER);
        news.setPadding(dp(18), 0, dp(18), 0);
        news.setVisibility(GONE);
        news.setElevation(dp(4));
        news.setOnClickListener(new OnClickListener() {
            @Override public void onClick(View v) {
                if (waiting != null) take(waiting, 0);
                begins();
                over.setTranslationY(0);
            }
        });
        addView(news, new LayoutParams(LayoutParams.WRAP_CONTENT, dp(40), Gravity.TOP | Gravity.CENTER_HORIZONTAL));
        begin();
    }

    private int high() {
        return dp(BAR) + (chipsRoom.getVisibility() == VISIBLE ? dp(CHIPS) : 0);
    }

    private void room() {
        int top = high();
        if (grid.getPaddingTop() == top) return;
        boolean up = atTop();
        grid.setPadding(0, top, 0, dp(16));
        ((LayoutParams) news.getLayoutParams()).topMargin = top + dp(8);
        news.requestLayout();
        if (up) begins();
    }

    @Override int columnsFor(int width) {
        return Math.round(width / (float) dp(WIDE));
    }

    /** The bar goes with the list, and comes back as soon as the list is moved back. */
    @Override void scrolled() {
        View child = grid.getChildAt(0);
        int first = grid.getFirstVisiblePosition(), top = child == null ? 0 : child.getTop(), by = 0;
        if (child != null) {
            int step = child.getHeight();
            by = first == lastFirst ? lastTop - top : first > lastFirst ? Math.max(0, lastTop + step - top) : -Math.max(0, top + step - lastTop);
        }
        lastFirst = first;
        lastTop = top;
        float to = over.getTranslationY() - by;
        // at the beginning the list stands right under it
        if (first == 0 && child != null) to = Math.max(to, Math.min(0, top - grid.getPaddingTop()));
        to = Math.max(-high(), Math.min(0, to));
        over.setTranslationY(to);
        // it lies lower, and goes out of sight as well
        news.setTranslationY(to * (high() + dp(56)) / high());
    }

    @Override void named(String name, String is) {
        boolean front = name.equals("/");
        title.setText(front ? getResources().getString(R.string.app_name) : is);
        channels.setVisibility(front ? GONE : VISIBLE);
        over.setTranslationY(0);
        news.setTranslationY(0);
        lastFirst = lastTop = 0;
        room();
    }

    /** @param now the filters of the page: [{"t": word, "on": chosen}] */
    void filters(String now) {
        if (now.equals(filters)) return;
        filters = now;
        draw();
    }

    private void draw() {
        chips.removeAllViews();
        try {
            JSONArray all = new JSONArray(filters);
            for (int i = 0; i < all.length(); i++) {
                JSONObject o = all.getJSONObject(i);
                chips.addView(chip(o.getString("t"), o.optBoolean("on"), i));
            }
        } catch (JSONException e) {
            chips.removeAllViews();
        }
        chipsRoom.setVisibility(chips.getChildCount() > 1 ? VISIBLE : GONE);
        room();
    }

    private View chip(String word, boolean on, final int at) {
        TextView t = words(14, 0, 1);
        t.setText(word);
        t.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        t.setGravity(Gravity.CENTER);
        t.setPadding(dp(12), 0, dp(12), 0);
        dress(t, on);
        t.setOnClickListener(new OnClickListener() {
            @Override public void onClick(View v) {
                for (int i = 0; i < chips.getChildCount(); i++) dress((TextView) chips.getChildAt(i), i == at);
                expect();
                owner.frontChip(at);
            }
        });
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(LayoutParams.WRAP_CONTENT, dp(34));
        p.setMarginEnd(dp(8));
        t.setLayoutParams(p);
        return t;
    }

    private void dress(TextView t, boolean on) {
        GradientDrawable g = new GradientDrawable();
        g.setCornerRadius(dp(8));
        g.setColor(on ? dark ? 0xFFF1F1F1 : 0xFF0F0F0F : dark ? 0xFF272727 : 0xFFF2F2F2);
        t.setBackground(g);
        t.setTextColor(on == dark ? 0xFF0F0F0F : Color.WHITE);
        t.setSelected(on);
    }

    @Override void coloured() {
        int behind = dark ? 0xFF0F0F0F : Color.WHITE, ink = dark ? Color.WHITE : 0xFF0F0F0F;
        setBackgroundColor(behind);
        over.setBackgroundColor(behind);
        title.setTextColor(ink);
        channels.setTextColor(ink);
        search.setImageTintList(ColorStateList.valueOf(ink));
        speak.setImageTintList(ColorStateList.valueOf(ink));
        for (View v : new View[] {channels, search, speak}) v.setBackground(touch(true));
        GradientDrawable g = new GradientDrawable();
        g.setCornerRadius(dp(20));
        g.setColor(ink);
        news.setBackground(g);
        news.setTextColor(behind);
        draw();
    }

    private RippleDrawable touch(boolean round) {
        return new RippleDrawable(ColorStateList.valueOf(dark ? 0x33FFFFFF : 0x22000000), null, round ? null : new ColorDrawable(Color.WHITE));
    }

    @Override boolean keeps() {
        return true;
    }

    @Override void waits(boolean now) {
        news.setVisibility(now ? VISIBLE : GONE);
    }

    @Override boolean toTop() {
        over.setTranslationY(0);
        news.setTranslationY(0);
        return super.toTop();
    }

    /* ---------- pulled down at its beginning ---------- */

    @Override public boolean onInterceptTouchEvent(MotionEvent e) {
        int slop = ViewConfiguration.get(getContext()).getScaledTouchSlop();
        float dx = e.getX() - downX, dy = e.getY() - downY;
        if (e.getActionMasked() == MotionEvent.ACTION_DOWN) {
            downX = e.getX();
            downY = e.getY();
            View top = grid.getChildAt(0);
            undecided = grid.getFirstVisiblePosition() == 0 && (top == null || top.getTop() >= grid.getPaddingTop());
            pulling = false;
        } else if (e.getActionMasked() == MotionEvent.ACTION_MOVE && undecided) {
            if (dy < -slop || Math.abs(dx) > slop && Math.abs(dx) > Math.abs(dy)) undecided = false;
            // no later: the list itself begins to move here, and wouldn't give the finger back
            else if (dy > slop) {
                undecided = false;
                pulling = true;
                pulledFrom = e.getY();
                owner.frontPulled(0, false);
                return true;
            }
        }
        return false;
    }

    @Override public boolean onTouchEvent(MotionEvent e) {
        if (!pulling) return super.onTouchEvent(e);
        float by = Math.max(0, e.getY() - pulledFrom);
        switch (e.getActionMasked()) {
            case MotionEvent.ACTION_MOVE: owner.frontPulled(by, false); break;
            case MotionEvent.ACTION_UP: case MotionEvent.ACTION_CANCEL:
                pulling = false;
                owner.frontPulled(e.getActionMasked() == MotionEvent.ACTION_UP ? by : -1, true);
                break;
            default:
        }
        return true;
    }

    /* ---------- one video ---------- */

    @Override Cell cell() {
        return new Video(getContext());
    }

    private final class Video extends Cell {
        private final Still still = new Still(0);
        private final ImageView face;
        private final Pictures.Slot faceSlot;
        private final TextView name, about;
        private final ImageView more;
        /** Where words are going to be. */
        private final View[] bars = new View[2];
        private FrontList.Item now;

        Video(Context c) {
            super(c);
            addView(still);
            LinearLayout low = new LinearLayout(c);
            low.setPadding(dp(12), dp(12), 0, dp(20));
            face = new ImageView(c);
            face.setScaleType(ImageView.ScaleType.CENTER_CROP);
            face.setBackgroundColor(dark ? 0xFF272727 : 0xFFEDEDED);
            face.setClipToOutline(true);
            face.setOutlineProvider(new ViewOutlineProvider() {
                @Override public void getOutline(View v, Outline o) {
                    o.setOval(0, 0, v.getWidth(), v.getHeight());
                }
            });
            faceSlot = new Pictures.Slot(face);
            low.addView(face, new LinearLayout.LayoutParams(dp(36), dp(36)));
            LinearLayout texts = new LinearLayout(c);
            texts.setOrientation(VERTICAL);
            texts.setPadding(dp(12), 0, dp(4), 0);
            name = words(15.5f, dark ? 0xFFF1F1F1 : 0xFF0F0F0F, 2);
            name.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
            about = words(12.5f, dark ? 0xFFAAAAAA : 0xFF606060, 2);
            about.setPadding(0, dp(3), 0, 0);
            texts.addView(name, new LinearLayout.LayoutParams(FILL, LayoutParams.WRAP_CONTENT));
            texts.addView(about, new LinearLayout.LayoutParams(FILL, LayoutParams.WRAP_CONTENT));
            for (int i = 0; i < 2; i++) {
                bars[i] = new View(c);
                bars[i].setBackgroundColor(dark ? 0xFF272727 : 0xFFEDEDED);
                LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(dp(i == 0 ? 220 : 130), dp(12));
                p.topMargin = dp(i == 0 ? 3 : 9);
                texts.addView(bars[i], p);
            }
            low.addView(texts, new LinearLayout.LayoutParams(0, LayoutParams.WRAP_CONTENT, 1));
            more = new ImageView(c);
            more.setImageResource(R.drawable.ic_more);
            more.setImageTintList(ColorStateList.valueOf(dark ? 0xFFF1F1F1 : 0xFF0F0F0F));
            more.setPadding(dp(12), dp(2), dp(12), dp(22));
            more.setContentDescription(c.getString(R.string.more));
            more.setBackground(touch(true));
            low.addView(more, new LinearLayout.LayoutParams(dp(44), dp(44)));
            addView(low, new LinearLayout.LayoutParams(FILL, LayoutParams.WRAP_CONTENT));
            // the rest of the cell is pressed as a whole, and a child that takes the focus would keep that from the list
            more.setOnClickListener(new OnClickListener() {
                @Override public void onClick(View v) {
                    if (now != null) owner.frontMenu(now);
                }
            });
            face.setOnClickListener(new OnClickListener() {
                @Override public void onClick(View v) {
                    if (now == null) return;
                    if (now.path.isEmpty()) owner.frontChosen(now.id);
                    else owner.frontPlace(now.path);
                }
            });
            more.setFocusable(false);
            face.setFocusable(false);
        }

        @Override void show(FrontList.Item x) {
            now = x;
            still.show(x, true);
            for (View b : bars) b.setVisibility(x == null ? VISIBLE : GONE);
            name.setVisibility(x == null ? GONE : VISIBLE);
            about.setVisibility(x == null ? GONE : VISIBLE);
            more.setVisibility(x == null ? INVISIBLE : VISIBLE);
            // next to each other they have to be equally high
            name.setMinLines(columns > 1 ? 2 : 1);
            about.setMaxLines(columns > 1 ? 1 : 2);
            if (x == null) {
                faceSlot.clear();
                setContentDescription(null);
                return;
            }
            name.setText(x.title);
            about.setText(x.channel.isEmpty() ? x.about : x.about.isEmpty() ? x.channel : x.channel + " · " + x.about);
            face.setContentDescription(x.channel);
            faceSlot.show(x.face, "");
            setContentDescription(x.title);
        }
    }
}
