package com.newtube.mobile.ui.browse;

import android.view.View;
import android.view.animation.DecelerateInterpolator;

/**
 * MEETUBE(feed-strip): how Home's floating chip row behaves while the feed scrolls. At the top the
 * chips show; scrolling down slides them away; scrolling back up (still down the feed) brings only
 * a small glass arrow, and a tap on it brings the chips. The row keeps its layout height while
 * hidden (INVISIBLE, never GONE) so the feed never jumps under it.
 */
public final class ChipBar {
    private static final int SHOWN = 0;
    private static final int HIDDEN = 1;
    private static final int ARROW = 2;
    private static final long DURATION_MS = 220;

    private final View mRow;
    private final View mArrow;
    private final int mSlopPx;
    private boolean mActive;
    private int mState = SHOWN;
    private int mTravel; // signed scroll distance since the last change of direction
    private float mTopOffsetY; // follows top bar hide/show when chips stay pinned

    public ChipBar(View row, View arrow) {
        mRow = row;
        mArrow = arrow;
        mSlopPx = Math.round(24 * row.getResources().getDisplayMetrics().density);
        mArrow.setOnClickListener(v -> show());
    }

    /** On for Home and its topics (not over the You panel); off hides both, without animation. */
    public void setActive(boolean active) {
        if (active == mActive) {
            return;
        }
        mActive = active;
        mRow.animate().cancel();
        mArrow.animate().cancel();
        mState = SHOWN;
        mTravel = 0;
        mTopOffsetY = 0f;
        mRow.setAlpha(1f);
        mRow.setTranslationY(0f);
        mRow.setVisibility(active ? View.VISIBLE : View.GONE);
        mArrow.setVisibility(View.GONE);
    }

    boolean isActive() {
        return mActive;
    }

    /** Called when Customization > Tabs and bars changes the Home topic chips display mode. */
    public void syncBehavior() {
        if (!mActive) {
            return;
        }
        int behavior = com.newtube.mobile.ui.common.UiStylePrefs.homeChipsBehavior(mRow.getContext());
        if (behavior == com.newtube.mobile.ui.common.UiStylePrefs.CHIPS_BEHAVIOR_ALWAYS) {
            show();
        } else if (mTopOffsetY != 0f) {
            mTopOffsetY = 0f;
            if (mState == SHOWN) {
                mRow.animate().translationY(0f).setDuration(DURATION_MS)
                        .setInterpolator(new DecelerateInterpolator()).start();
            }
        }
    }

    /**
     * When chips are pinned ({@code CHIPS_BEHAVIOR_ALWAYS}) and the top bar slides away on scroll,
     * glide the chip strip smoothly up into the top bar's slot so there is no floating gap.
     */
    public void setTopBarOffset(float offsetY) {
        if (!mActive) {
            return;
        }
        int behavior = com.newtube.mobile.ui.common.UiStylePrefs.homeChipsBehavior(mRow.getContext());
        float target = behavior == com.newtube.mobile.ui.common.UiStylePrefs.CHIPS_BEHAVIOR_ALWAYS ? offsetY : 0f;
        if (Math.abs(target - mTopOffsetY) < 0.5f) {
            return;
        }
        mTopOffsetY = target;
        if (mState == SHOWN) {
            mRow.animate().cancel();
            mRow.setVisibility(View.VISIBLE);
            mRow.animate().alpha(1f).translationY(mTopOffsetY).setDuration(DURATION_MS)
                    .setInterpolator(new DecelerateInterpolator()).start();
        }
    }

    /** From the feed's scroll listener; {@code atTop} = the feed cannot scroll further up. */
    public void onScrolled(int dy, boolean atTop) {
        if (!mActive) {
            return;
        }
        int behavior = com.newtube.mobile.ui.common.UiStylePrefs.homeChipsBehavior(mRow.getContext());
        if (behavior == com.newtube.mobile.ui.common.UiStylePrefs.CHIPS_BEHAVIOR_ALWAYS) {
            if (mState != SHOWN || mRow.getVisibility() != View.VISIBLE || mArrow.getVisibility() == View.VISIBLE) {
                show();
            }
            return;
        }
        if (atTop) {
            show();
            return;
        }
        if (dy == 0) {
            return;
        }
        mTravel = Integer.signum(dy) == Integer.signum(mTravel) ? mTravel + dy : dy;
        if (mTravel > mSlopPx && mState != HIDDEN) {
            hide();
        } else if (mTravel < -mSlopPx && mState == HIDDEN) {
            if (behavior == com.newtube.mobile.ui.common.UiStylePrefs.CHIPS_BEHAVIOR_AUTO_SHOW) {
                show();
            } else {
                showArrow();
            }
        }
    }

    /** A new section or a scroll to the top: the chips again. */
    void show() {
        if (!mActive) {
            return;
        }
        int behavior = com.newtube.mobile.ui.common.UiStylePrefs.homeChipsBehavior(mRow.getContext());
        float targetY = behavior == com.newtube.mobile.ui.common.UiStylePrefs.CHIPS_BEHAVIOR_ALWAYS ? mTopOffsetY : 0f;
        if (mState == SHOWN && mRow.getVisibility() == View.VISIBLE && mArrow.getVisibility() != View.VISIBLE
                && Math.abs(mRow.getTranslationY() - targetY) < 0.5f && mRow.getAlpha() >= 0.99f) {
            return;
        }
        mState = SHOWN;
        fadeOut(mArrow, View.GONE, 0);
        mRow.setVisibility(View.VISIBLE);
        mRow.animate().cancel();
        mRow.animate().alpha(1f).translationY(targetY).setDuration(DURATION_MS)
                .setInterpolator(new DecelerateInterpolator()).start();
    }

    private void hide() {
        boolean fromArrow = mState == ARROW;
        mState = HIDDEN;
        if (fromArrow) {
            fadeOut(mArrow, View.GONE, 0);
        } else {
            fadeOut(mRow, View.INVISIBLE, -mRow.getHeight() / 2f);
        }
    }

    private void showArrow() {
        mState = ARROW;
        mArrow.animate().cancel();
        mArrow.setVisibility(View.VISIBLE);
        mArrow.setAlpha(0f);
        mArrow.setScaleX(0.6f);
        mArrow.setScaleY(0.6f);
        mArrow.animate().alpha(1f).scaleX(1f).scaleY(1f).setDuration(DURATION_MS)
                .setInterpolator(new DecelerateInterpolator()).start();
    }

    private static void fadeOut(View view, int endVisibility, float translationY) {
        view.animate().cancel();
        if (view.getVisibility() != View.VISIBLE) {
            return;
        }
        view.animate().alpha(0f).translationY(translationY).setDuration(DURATION_MS)
                .setInterpolator(new DecelerateInterpolator())
                .withEndAction(() -> view.setVisibility(endVisibility)).start();
    }
}
