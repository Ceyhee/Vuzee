package com.newtube.mobile.ui.channel;

import android.content.Context;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.content.res.ColorStateList;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.HorizontalScrollView;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.content.ContextCompat;
import androidx.recyclerview.widget.RecyclerView;

import com.liskovsoft.mediaserviceinterfaces.data.MediaGroup;
import com.liskovsoft.smartyoutubetv2.tv.R;
import com.newtube.mobile.ui.common.Haptics;
import com.newtube.mobile.ui.common.ThemeMode;

import java.util.ArrayList;
import java.util.List;

/**
 * YouTube-original inline sort chip strip (Latest / Popular / Oldest) shown at the top of a
 * channel's Videos feed so switching sort order is a single tap right above the cards.
 */
final class ChannelSortHeaderAdapter extends RecyclerView.Adapter<ChannelSortHeaderAdapter.VH> {

    interface OnSortSelectedListener {
        void onSortSelected(MediaGroup group, int index);
    }

    private final OnSortSelectedListener mListener;
    private final List<MediaGroup> mOptions = new ArrayList<>();
    private boolean mVisible;
    @Nullable
    private String mSelectedTitle;
    private int mSelectedIndex = 0;

    ChannelSortHeaderAdapter(@NonNull OnSortSelectedListener listener) {
        mListener = listener;
    }

    void setOptions(@Nullable List<MediaGroup> options) {
        boolean wasShown = getItemCount() > 0;
        mOptions.clear();
        if (options != null) {
            for (MediaGroup g : options) {
                if (g != null && g.getTitle() != null && !g.getTitle().isEmpty()) {
                    mOptions.add(g);
                }
            }
        }
        syncSelectedIndex();
        notifyVisibilityChange(wasShown);
    }

    void setVisible(boolean visible) {
        boolean wasShown = getItemCount() > 0;
        mVisible = visible;
        notifyVisibilityChange(wasShown);
    }

    void setSelectedTitle(@Nullable String title) {
        mSelectedTitle = title;
        syncSelectedIndex();
        if (getItemCount() > 0) {
            notifyItemChanged(0);
        }
    }

    void setSelectedIndex(int index) {
        if (index >= 0 && index < mOptions.size()) {
            mSelectedIndex = index;
            mSelectedTitle = mOptions.get(index).getTitle();
            if (getItemCount() > 0) {
                notifyItemChanged(0);
            }
        }
    }

    private void syncSelectedIndex() {
        if (mOptions.isEmpty()) {
            mSelectedIndex = 0;
            return;
        }
        if (mSelectedTitle != null) {
            for (int i = 0; i < mOptions.size(); i++) {
                if (mSelectedTitle.equalsIgnoreCase(mOptions.get(i).getTitle())) {
                    mSelectedIndex = i;
                    return;
                }
            }
        }
        mSelectedIndex = 0;
    }

    private void notifyVisibilityChange(boolean wasShown) {
        boolean nowShown = getItemCount() > 0;
        if (wasShown && !nowShown) {
            notifyItemRemoved(0);
        } else if (!wasShown && nowShown) {
            notifyItemInserted(0);
        } else if (nowShown) {
            notifyItemChanged(0);
        }
    }

    @Override
    public int getItemCount() {
        return mVisible && !mOptions.isEmpty() ? 1 : 0;
    }

    @NonNull
    @Override
    public VH onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        Context ctx = parent.getContext();
        float dp = ctx.getResources().getDisplayMetrics().density;

        HorizontalScrollView scroll = new HorizontalScrollView(ctx);
        scroll.setHorizontalScrollBarEnabled(false);
        scroll.setOverScrollMode(View.OVER_SCROLL_NEVER);
        scroll.setClipToPadding(false);
        scroll.setPadding(Math.round(4 * dp), Math.round(8 * dp), Math.round(4 * dp), Math.round(8 * dp));
        scroll.setLayoutParams(new RecyclerView.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        LinearLayout row = new LinearLayout(ctx);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        scroll.addView(row, new HorizontalScrollView.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        return new VH(scroll, row);
    }

    @Override
    public void onBindViewHolder(@NonNull VH holder, int position) {
        holder.bind(mOptions, mSelectedIndex, mListener);
    }

    static final class VH extends RecyclerView.ViewHolder {
        private final LinearLayout mRow;

        VH(@NonNull View root, @NonNull LinearLayout row) {
            super(root);
            mRow = row;
        }

        void bind(List<MediaGroup> options, int selectedIndex, OnSortSelectedListener listener) {
            Context ctx = mRow.getContext();
            float dp = ctx.getResources().getDisplayMetrics().density;
            boolean light = ThemeMode.isLight(ctx);

            int activeBg = light ? 0xFF0F0F0F : 0xFFF1F1F1;
            int activeFg = light ? 0xFFFFFFFF : 0xFF0F0F0F;
            int idleBg = light ? 0x14000000 : 0x22FFFFFF;
            int idleFg = ContextCompat.getColor(ctx, R.color.mobile_color_on_surface);
            int rippleColor = light ? 0x22000000 : 0x33FFFFFF;

            mRow.removeAllViews();
            int chipHeight = Math.round(32 * dp);
            int padH = Math.round(14 * dp);
            int gap = Math.round(8 * dp);
            float radius = 8 * dp;

            for (int i = 0; i < options.size(); i++) {
                final int index = i;
                final MediaGroup group = options.get(i);
                boolean selected = (i == selectedIndex);

                TextView chip = new TextView(ctx);
                chip.setText(group.getTitle());
                chip.setTextSize(13f);
                chip.setTypeface(Typeface.DEFAULT, selected ? Typeface.BOLD : Typeface.NORMAL);
                chip.setTextColor(selected ? activeFg : idleFg);
                chip.setGravity(Gravity.CENTER);
                chip.setPadding(padH, 0, padH, 0);
                chip.setSingleLine(true);
                chip.setClickable(true);
                chip.setFocusable(true);

                GradientDrawable shape = new GradientDrawable();
                shape.setShape(GradientDrawable.RECTANGLE);
                shape.setCornerRadius(radius);
                shape.setColor(selected ? activeBg : idleBg);

                GradientDrawable mask = new GradientDrawable();
                mask.setShape(GradientDrawable.RECTANGLE);
                mask.setCornerRadius(radius);
                mask.setColor(0xFFFFFFFF);

                chip.setBackground(new RippleDrawable(ColorStateList.valueOf(rippleColor), shape, mask));
                chip.setOnClickListener(v -> {
                    Haptics.click(v);
                    listener.onSortSelected(group, index);
                });

                LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.WRAP_CONTENT, chipHeight);
                if (i > 0) {
                    lp.setMarginStart(gap);
                }
                mRow.addView(chip, lp);
            }
        }
    }
}
