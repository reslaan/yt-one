package com.reslan.ytone;

import android.content.Context;
import android.content.MutableContextWrapper;
import android.os.SystemClock;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewConfiguration;
import android.webkit.WebView;
import android.widget.FrameLayout;

/**
 * A page that doesn't know when its screen goes away: the engine pauses the video of a page it thinks is hidden. It
 * only learns that when we decide it should rest.
 */
final class PageView extends WebView {
    private final MutableContextWrapper wrapper;
    private boolean resting;
    /** Small: it still has its whole size, and fingers next to the video are for the page under it. */
    boolean passive;
    /** Asked about a finger pulling the page down; null for pages that can't be pulled. */
    Pull pull;
    /** Told of every touch; null when nobody asks. */
    Runnable touchBegins;
    private boolean pulling, undecided;
    private float downX, downY, downRawX, downRawY, pulledFrom;
    private long touchedAt;

    /** For how long nobody has touched it. */
    long still() {
        return SystemClock.uptimeMillis() - touchedAt;
    }

    /** Where the last touch began, from the top, as a part of the width. */
    float touched() {
        return getWidth() == 0 ? 0 : downY / getWidth();
    }

    interface Pull {
        boolean mayStart(float x, float y);
        void moved(float by);
        void ended(boolean letGoLow);
    }

    PageView(MutableContextWrapper wrapper) {
        super(wrapper);
        this.wrapper = wrapper;
    }

    /** Menus and dialogs of the page need the screen that is showing it now. */
    void moveTo(Context context) {
        wrapper.setBaseContext(context);
    }

    /** A pull is taken over from the page: it gets a cancel, and nothing more of that touch. Measured on the screen, because the page moves with the finger. */
    @Override public boolean dispatchTouchEvent(MotionEvent e) {
        if (passive) return false;
        touchedAt = e.getEventTime();
        float dx = e.getRawX() - downRawX, dy = e.getRawY() - downRawY;
        int slop = ViewConfiguration.get(getContext()).getScaledTouchSlop();
        switch (e.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                if (touchBegins != null) touchBegins.run();
                undecided = pull != null;
                pulling = false;
                downX = e.getX();
                downY = e.getY();
                downRawX = e.getRawX();
                downRawY = e.getRawY();
                break;
            case MotionEvent.ACTION_POINTER_DOWN:
                undecided = false;
                break;
            case MotionEvent.ACTION_MOVE:
                if (undecided && (dy < -slop || Math.abs(dx) > slop && Math.abs(dx) > Math.abs(dy))) undecided = false;
                if (undecided && dy > 1.5f * slop && dy > 1.5f * Math.abs(dx)) {
                    undecided = false;
                    pulling = pull.mayStart(downX, downY);
                    pulledFrom = e.getRawY();
                    if (pulling) {
                        MotionEvent cancel = MotionEvent.obtain(e);
                        cancel.setAction(MotionEvent.ACTION_CANCEL);
                        super.dispatchTouchEvent(cancel);
                        cancel.recycle();
                    }
                }
                if (pulling) pull.moved(Math.max(0, e.getRawY() - pulledFrom));
                break;
            case MotionEvent.ACTION_UP:
            case MotionEvent.ACTION_CANCEL:
                undecided = false;
                if (pulling) {
                    pulling = false;
                    float by = e.getRawY() - pulledFrom, density = getResources().getDisplayMetrics().density;
                    boolean flick = e.getEventTime() - e.getDownTime() < 300 && by > 30 * density;
                    pull.ended(e.getActionMasked() == MotionEvent.ACTION_UP && (flick || by > 90 * density));
                    return true;
                }
                break;
            default:
        }
        return pulling || super.dispatchTouchEvent(e);
    }

    @Override protected void onWindowVisibilityChanged(int visibility) {
        super.onWindowVisibilityChanged(resting ? View.GONE : View.VISIBLE);
    }

    /** The engine reads the real visibility again in some moments, such as when a video leaves full screen. */
    void stayVisible() {
        onWindowVisibilityChanged(getWindowVisibility());
    }

    void rest() {
        if (resting) return;
        resting = true;
        stayVisible();
        onPause();
    }

    void wake() {
        if (!resting) return;
        resting = false;
        onResume();
        stayVisible();
    }

    /** While a video fills the screen the engine follows the view of the video, not the page, so that one must not know either. */
    static final class FullScreen extends FrameLayout {
        /** Asked about a finger that slides up or down at a side. The middle is left to the page. */
        interface Slide {
            boolean begins(boolean right);
            /** @param part of the height, upwards */
            void moves(boolean right, float part);
            void ends();
        }

        Slide slide;
        private boolean undecided, sliding, right;
        private float downX, downY, lastY;

        FullScreen(Context context) {
            super(context);
        }

        @Override public boolean dispatchTouchEvent(MotionEvent e) {
            float x = e.getX(), y = e.getY(), dx = x - downX, dy = y - downY;
            int slop = ViewConfiguration.get(getContext()).getScaledTouchSlop();
            switch (e.getActionMasked()) {
                case MotionEvent.ACTION_DOWN:
                    downX = x;
                    downY = y;
                    sliding = false;
                    right = x > getWidth() / 2f;
                    // the edges are the phone's, and the page has its line at the bottom
                    undecided = slide != null && Math.abs(x - getWidth() / 2f) > getWidth() / 6f && y > getHeight() * .12f && y < getHeight() * .82f;
                    break;
                case MotionEvent.ACTION_POINTER_DOWN:
                    undecided = false;
                    break;
                case MotionEvent.ACTION_MOVE:
                    if (undecided && Math.abs(dx) > slop && Math.abs(dx) > Math.abs(dy)) undecided = false;
                    if (undecided && Math.abs(dy) > 1.5f * slop && Math.abs(dy) > 1.5f * Math.abs(dx)) {
                        undecided = false;
                        sliding = slide.begins(right);
                        lastY = y;
                        if (sliding) {
                            MotionEvent cancel = MotionEvent.obtain(e);
                            cancel.setAction(MotionEvent.ACTION_CANCEL);
                            super.dispatchTouchEvent(cancel);
                            cancel.recycle();
                        }
                    }
                    if (sliding) {
                        slide.moves(right, (lastY - y) / getHeight());
                        lastY = y;
                    }
                    break;
                case MotionEvent.ACTION_UP:
                case MotionEvent.ACTION_CANCEL:
                    undecided = false;
                    if (sliding) {
                        sliding = false;
                        slide.ends();
                        return true;
                    }
                    break;
                default:
            }
            return sliding || super.dispatchTouchEvent(e);
        }

        @Override public void dispatchWindowVisibilityChanged(int visibility) {
            super.dispatchWindowVisibilityChanged(View.VISIBLE);
        }
    }
}
