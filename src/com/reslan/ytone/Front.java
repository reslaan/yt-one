package com.reslan.ytone;

import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.Outline;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.text.TextUtils;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.HapticFeedbackConstants;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewOutlineProvider;
import android.view.ViewTreeObserver;
import android.widget.AbsListView;
import android.widget.AdapterView;
import android.widget.BaseAdapter;
import android.widget.FrameLayout;
import android.widget.GridView;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import java.util.HashMap;
import java.util.Map;

/**
 * YouTube's lists, all in one shape and drawn by Android itself: they follow a finger at once, where a page waits for its
 * own scripts. The page lies under them, reads the list and opens what is chosen, so account and suggestions stay as they are.
 * How a video looks, and what stands over the list, is for the car's and the phone's kind to say.
 */
abstract class Front extends FrameLayout {
    interface Owner {
        void frontTouched();
        void frontChosen(String video);
        void frontHeld(String video);
        /** The end of the list is near. */
        void frontWantsMore();
        void frontMenu(FrontList.Item x);
        /** A channel, or something else of YouTube, by its path. */
        void frontPlace(String path);
        void frontSearch();
        void frontVoice();
        /** One of the filters over the list, counted from its beginning. */
        void frontChip(int at);
        /** A finger pulls the list down, which is at its top. @param by how far, or -1 when it let go */
        void frontPulled(float by, boolean over);
    }

    static final int FILL = ViewGroup.LayoutParams.MATCH_PARENT, WRAP = ViewGroup.LayoutParams.WRAP_CONTENT;
    /** How many places are kept for those on their way. */
    private static final int WAITING = 12;
    private static final long PATIENCE = 12_000;
    final Owner owner;
    final GridView grid;
    String name = "";
    /** Where each list was left. */
    private final Map<String, int[]> places = new HashMap<String, int[]>();
    /** Where this one is: its first video that can be seen, and how high that stands. */
    private int placeFirst, placeTop;
    private boolean placed;
    private final Videos videos = new Videos();
    FrontList list = FrontList.NONE, waiting;
    boolean dark = true;
    private boolean moreAsked;
    /** The next list is one that was asked for: it takes its place at once, whatever it is. */
    boolean expecting;
    private boolean untouched;
    private long moreAt;
    private int moreFrom;
    int columns;
    private String opening = "";

    Front(Context context, final Owner owner) {
        super(context);
        this.owner = owner;
        // nothing of a touch is for the page under it
        setClickable(true);
        grid = new GridView(context);
        grid.setStretchMode(GridView.STRETCH_COLUMN_WIDTH);
        grid.setClipToPadding(false);
        grid.setSelector(new ColorDrawable(Color.TRANSPARENT));
        grid.setVerticalScrollBarEnabled(false);
        grid.setOverScrollMode(OVER_SCROLL_NEVER);
        grid.setAdapter(videos);
        grid.setOnItemClickListener(new AdapterView.OnItemClickListener() {
            @Override public void onItemClick(AdapterView<?> parent, View view, int at, long id) {
                FrontList.Item x = videos.getItem(at);
                if (x == null) return;
                opening = x.id;
                view.setAlpha(.5f);
                removeCallbacks(opened);
                postDelayed(opened, 4000);
                owner.frontChosen(x.id);
            }
        });
        grid.setOnItemLongClickListener(new AdapterView.OnItemLongClickListener() {
            @Override public boolean onItemLongClick(AdapterView<?> parent, View view, int at, long id) {
                FrontList.Item x = videos.getItem(at);
                if (x == null) return false;
                view.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS);
                owner.frontHeld(x.id);
                return true;
            }
        });
        // a list that was away from the screen forgets where it was
        grid.addOnAttachStateChangeListener(new OnAttachStateChangeListener() {
            @Override public void onViewAttachedToWindow(View v) {
                if (placed) stand(placeFirst, placeTop);
            }

            @Override public void onViewDetachedFromWindow(View v) {}
        });
        addView(grid, new LayoutParams(FILL, FILL));
    }

    /** The place that is still to be taken, once the list has been laid out; -1 for none. */
    private int standFirst = -1, standTop;
    private final ViewTreeObserver.OnPreDrawListener standing = new ViewTreeObserver.OnPreDrawListener() {
        @Override public boolean onPreDraw() {
            grid.getViewTreeObserver().removeOnPreDrawListener(this);
            View at = standFirst < 0 ? null : grid.getChildAt(standFirst - grid.getFirstVisiblePosition());
            standFirst = -1;
            if (at != null && at.getTop() != standTop) grid.scrollListBy(at.getTop() - standTop);
            return true;
        }
    };

    /** Puts a video at a height of the screen. */
    private void stand(int first, int top) {
        grid.setSelection(first);
        if (standFirst < 0) grid.getViewTreeObserver().addOnPreDrawListener(standing);
        standFirst = first;
        standTop = top;
    }

    void begins() {
        if (standFirst >= 0) grid.getViewTreeObserver().removeOnPreDrawListener(standing);
        standFirst = -1;
        grid.setSelection(0);
    }

    /** When everything the kind has is there: the grid tells of its scrolling as soon as it is asked to. */
    void begin() {
        grid.setOnScrollListener(new AbsListView.OnScrollListener() {
            @Override public void onScrollStateChanged(AbsListView view, int state) {
                if (state == SCROLL_STATE_IDLE && waiting != null && atTop() && !keeps()) take(waiting, 0);
            }

            @Override public void onScroll(AbsListView view, int first, int shown, int all) {
                View top = grid.getChildAt(0);
                if (top != null) {
                    placed = true;
                    placeFirst = first;
                    placeTop = top.getTop();
                }
                scrolled();
                if (shown > 0 && !list.items.isEmpty() && first + shown >= list.items.size() - Math.max(6, 2 * columns)) askMore();
            }
        });
    }

    /* ---------- what the kinds say ---------- */

    abstract int columnsFor(int width);

    abstract Cell cell();

    abstract void scrolled();

    /** Another list, or the same with another title. */
    abstract void named(String name, String title);

    abstract void coloured();

    /** Whether a list that is all new waits until it is asked for. */
    abstract boolean keeps();

    /** One waits, or doesn't any more. */
    void waits(boolean now) {}

    /** It wasn't opened after all, or the user came back. */
    private final Runnable opened = new Runnable() {
        @Override public void run() {
            removeCallbacks(this);
            if (opening.isEmpty()) return;
            opening = "";
            videos.notifyDataSetChanged();
        }
    };

    final int dp(float v) {
        return Math.round(v * getResources().getDisplayMetrics().density);
    }

    @Override protected void onMeasure(int widthSpec, int heightSpec) {
        int now = Math.max(1, columnsFor(MeasureSpec.getSize(widthSpec)));
        if (now != columns) grid.setNumColumns(columns = now);
        super.onMeasure(widthSpec, heightSpec);
    }

    @Override public boolean dispatchTouchEvent(MotionEvent e) {
        if (e.getActionMasked() == MotionEvent.ACTION_DOWN) {
            if (!list.items.isEmpty()) untouched = false;
            owner.frontTouched();
        }
        return super.dispatchTouchEvent(e);
    }

    @Override protected void onAttachedToWindow() {
        super.onAttachedToWindow();
        opened.run();
    }

    void colours(boolean dark) {
        if (this.dark == dark && getBackground() != null) return;
        this.dark = dark;
        coloured();
        // the cells carry their colours
        grid.setAdapter(videos);
    }

    /**
     * @param name of the list, which changes when the user goes to another
     * @param title over it, or ""
     * @param fresh what the page says now, rather than what it said the last time
     * @param stale from the last time the app was open: while nobody has touched it, the new one takes its place
     */
    void show(String name, String title, FrontList now, boolean fresh, boolean stale) {
        if (!name.equals(this.name)) {
            before = FrontList.NONE;
            places.put(this.name, new int[] {placeFirst, placeTop});
            int[] left = places.get(name);
            this.name = name;
            opening = "";
            moreAsked = false;
            waiting = null;
            expecting = false;
            untouched = stale;
            list = now;
            named(name, title);
            waits(false);
            videos.notifyDataSetChanged();
            // one that was looked for anew begins at its beginning
            if (left != null && left[0] < now.items.size() && !name.startsWith("/results")) stand(left[0], left[1]);
            else begins();
            return;
        }
        // it is told of the old one again and again until the new one is there
        if (expecting && now.text.equals(before.text)) return;
        if (now.text.equals(list.text)) {
            waiting = null;
            waits(false);
            return;
        }
        if ((expecting || untouched) && fresh) {
            expecting = untouched = false;
            take(now, 0);
            return;
        }
        if (now.items.size() > moreFrom || !fresh) moreAsked = false;
        int first = grid.getFirstVisiblePosition(), to = atTop() && !(keeps() && now.isAnother(list)) ? 0 : now.placeOf(list, first);
        // a list of its own waits until the user is back at the top, or asks for it: nothing changes under a finger
        if (to < 0 || to == 0 && first == 0 && keeps() && now.isAnother(list)) {
            waiting = now;
            waits(true);
        } else {
            take(now, to);
        }
    }

    void take(FrontList now, int to) {
        boolean moved = to != grid.getFirstVisiblePosition();
        int top = placeTop;
        waiting = null;
        list = now;
        waits(false);
        videos.notifyDataSetChanged();
        if (moved && to > 0) stand(to, top);
        else if (moved) begins();
    }

    /** The list goes, and what was asked for takes its place when it comes. */
    void expect() {
        expectHere();
        list = FrontList.NONE;
        waiting = null;
        waits(false);
        videos.notifyDataSetChanged();
        begins();
    }

    /** ... or stays until then. */
    void expectHere() {
        if (!list.items.isEmpty()) before = list;
        expecting = true;
        removeCallbacks(notCome);
        postDelayed(notCome, PATIENCE);
    }

    /** What was there, for when nothing comes. */
    private FrontList before = FrontList.NONE;
    private final Runnable notCome = new Runnable() {
        @Override public void run() {
            if (!expecting) return;
            expecting = false;
            if (list.items.isEmpty() && !before.items.isEmpty()) take(before, 0);
        }
    };

    boolean atTop() {
        View top = grid.getChildAt(0);
        return grid.getFirstVisiblePosition() == 0 && (top == null || top.getTop() >= grid.getPaddingTop() - dp(24));
    }

    /** @return false when it is there already */
    boolean toTop() {
        if (atTop()) return false;
        // from far down it would run past everything
        if (grid.getFirstVisiblePosition() > 4 * columns) grid.setSelection(3 * columns);
        grid.smoothScrollToPosition(0);
        return true;
    }

    void page(int way) {
        grid.smoothScrollBy(way * Math.round(getHeight() * .82f), 350);
    }

    private void askMore() {
        if (waiting != null) {
            // the end of what the last time had: what there is now follows on it
            final FrontList both = list.followedBy(waiting);
            waiting = null;
            waits(false);
            if (both.items.size() > list.items.size()) {
                post(new Runnable() {
                    @Override public void run() {
                        take(both, grid.getFirstVisiblePosition());
                    }
                });
                return;
            }
        }
        long now = android.os.SystemClock.elapsedRealtime();
        if (moreAsked && now - moreAt < PATIENCE) return;
        moreAsked = true;
        moreAt = now;
        moreFrom = list.items.size();
        // this comes in the middle of a layout, and is answered with another
        post(new Runnable() {
            @Override public void run() {
                videos.notifyDataSetChanged();
                owner.frontWantsMore();
            }
        });
    }

    private final class Videos extends BaseAdapter {
        @Override public int getCount() {
            int n = list.items.size();
            return n == 0 ? WAITING : n + (moreAsked ? Math.max(1, columns) : 0);
        }

        /** @return null for one that is still to come */
        @Override public FrontList.Item getItem(int at) {
            return at < list.items.size() ? list.items.get(at) : null;
        }

        @Override public long getItemId(int at) {
            return at;
        }

        @Override public boolean areAllItemsEnabled() {
            return false;
        }

        @Override public boolean isEnabled(int at) {
            return at < list.items.size();
        }

        @Override public View getView(int at, View old, ViewGroup parent) {
            Cell c = old instanceof Cell ? (Cell) old : cell();
            FrontList.Item x = getItem(at);
            c.setAlpha(x != null && x.id.equals(opening) ? .5f : 1);
            c.show(x);
            return c;
        }
    }

    /** One video. */
    abstract static class Cell extends LinearLayout {
        Cell(Context c) {
            super(c);
            setOrientation(VERTICAL);
        }

        /** @param x null for one that is still to come */
        abstract void show(FrontList.Item x);
    }

    final TextView words(float size, int colour, int lines) {
        TextView t = new TextView(getContext());
        t.setTextSize(TypedValue.COMPLEX_UNIT_DIP, size);
        t.setTextColor(colour);
        t.setMaxLines(lines);
        t.setEllipsize(TextUtils.TruncateAt.END);
        // a title is read its own way, and stands at the side where the lists begin
        t.setTextDirection(TEXT_DIRECTION_FIRST_STRONG);
        t.setTextAlignment(TEXT_ALIGNMENT_VIEW_START);
        return t;
    }

    /** The picture of a video: as wide as its column, 16 to 9, with its length and how much of it was seen. */
    final class Still extends FrameLayout {
        private final ImageView picture;
        private final TextView length;
        private final View seen;
        private final Pictures.Slot slot;
        private int part;

        Still(final int corner) {
            super(Front.this.getContext());
            Context c = Front.this.getContext();
            setBackgroundColor(dark ? 0xFF1C1C1C : 0xFFE8E8E8);
            if (corner > 0) {
                setClipToOutline(true);
                setOutlineProvider(new ViewOutlineProvider() {
                    @Override public void getOutline(View v, Outline o) {
                        o.setRoundRect(0, 0, v.getWidth(), v.getHeight(), dp(corner));
                    }
                });
            }
            picture = new ImageView(c);
            picture.setScaleType(ImageView.ScaleType.CENTER_CROP);
            slot = new Pictures.Slot(picture);
            addView(picture, new LayoutParams(FILL, FILL));
            length = new TextView(c);
            length.setTextSize(TypedValue.COMPLEX_UNIT_DIP, corner > 0 ? 11 : 12);
            length.setTextColor(Color.WHITE);
            length.setPadding(dp(5), dp(1), dp(5), dp(1));
            length.setTextDirection(TEXT_DIRECTION_LOCALE);
            LayoutParams low = new LayoutParams(WRAP, WRAP, Gravity.BOTTOM | Gravity.END);
            int edge = dp(corner > 0 ? 5 : 8);
            low.setMargins(edge, edge, edge, edge);
            addView(length, low);
            seen = new View(c);
            seen.setBackgroundColor(0xFFFF0033);
            addView(seen, new LayoutParams(0, dp(4), Gravity.BOTTOM | Gravity.START));
            setForeground(new RippleDrawable(ColorStateList.valueOf(0x55FFFFFF), null, new ColorDrawable(Color.WHITE)));
        }

        void show(FrontList.Item x, boolean large) {
            if (x == null) {
                slot.clear();
                length.setVisibility(GONE);
                seen.setVisibility(GONE);
                return;
            }
            String mark = x.live ? getResources().getString(R.string.live) : x.length;
            length.setVisibility(mark.isEmpty() ? GONE : VISIBLE);
            length.setText(mark);
            GradientDrawable chip = new GradientDrawable();
            chip.setCornerRadius(dp(4));
            chip.setColor(x.live ? 0xFFCC0022 : 0xCC000000);
            length.setBackground(chip);
            part = x.seen;
            seen.setVisibility(x.seen > 0 ? VISIBLE : GONE);
            requestLayout();
            slot.show(large ? x.still() : x.smallStill(), large ? x.smallStill() : "");
        }

        @Override protected void onMeasure(int widthSpec, int heightSpec) {
            int w = MeasureSpec.getSize(widthSpec);
            seen.getLayoutParams().width = w * part / 100;
            super.onMeasure(MeasureSpec.makeMeasureSpec(w, MeasureSpec.EXACTLY), MeasureSpec.makeMeasureSpec(w * 9 / 16, MeasureSpec.EXACTLY));
        }
    }
}
