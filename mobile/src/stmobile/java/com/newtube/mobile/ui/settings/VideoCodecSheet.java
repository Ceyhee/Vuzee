package com.newtube.mobile.ui.settings;

import android.content.Context;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.HorizontalScrollView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.content.ContextCompat;

import com.google.android.material.bottomsheet.BottomSheetBehavior;
import com.google.android.material.bottomsheet.BottomSheetDialog;
import com.liskovsoft.smartyoutubetv2.common.exoplayer.selector.FormatItem;
import com.liskovsoft.smartyoutubetv2.common.exoplayer.selector.TrackSelectorUtil;
import com.liskovsoft.smartyoutubetv2.common.exoplayer.selector.track.MediaTrack;
import com.liskovsoft.smartyoutubetv2.tv.R;
import com.newtube.mobile.player.VideoCodecPrefs;
import com.newtube.mobile.player.VideoRung;
import com.newtube.mobile.ui.common.FocusRing;
import com.newtube.mobile.ui.common.GlassDrawable;
import com.newtube.mobile.ui.common.Haptics;
import com.newtube.mobile.ui.common.MobileSheets;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Liquid Glass Video Codec & Stream Picker Sheet.
 * Lets the user set their default preferred codec (Auto / AV1 / VP9 / H.264) AND pick any exact
 * codec+resolution+fps track offered for the currently playing video.
 */
public final class VideoCodecSheet {

    public interface Callback {
        void onPickTrack(@NonNull FormatItem item, boolean beyondDecoder);
        void onPickDefaultCodec(@NonNull String codecKey);
        void onReloadForAv1();
    }

    private static final class Entry {
        final FormatItem item;
        final boolean beyondDecoder;
        final String family;
        final String rawCodec;
        final int bitrate;
        final boolean hdr;

        Entry(FormatItem item, boolean beyondDecoder) {
            this.item = item;
            this.beyondDecoder = beyondDecoder;
            MediaTrack t = item.getTrack();
            this.rawCodec = t != null && t.format != null && t.format.codecs != null ? t.format.codecs : "";
            this.bitrate = t != null && t.format != null ? t.format.bitrate : -1;
            this.family = VideoCodecPrefs.familyKey(rawCodec);
            this.hdr = TrackSelectorUtil.isHdrFormat(item.getFormatId(), rawCodec);
        }
    }

    private final Context mContext;
    private final LayoutInflater mInflater;
    private final BottomSheetDialog mSheet;
    private final Callback mCallback;
    private final List<Entry> mAllEntries = new ArrayList<>();
    private final LinearLayout mDefaultRow;
    private final LinearLayout mFilterRow;
    private final LinearLayout mTrackList;
    private String mFilterCodec = VideoCodecPrefs.AUTO;

    private VideoCodecSheet(Context context, BottomSheetDialog sheet,
            @Nullable List<FormatItem> supported,
            @Nullable List<FormatItem> beyond,
            @Nullable String activeSummary,
            Callback callback) {
        mContext = context;
        mInflater = LayoutInflater.from(context);
        mSheet = sheet;
        mCallback = callback;

        if (supported != null) {
            for (FormatItem f : supported) {
                if (f != null && f.getHeight() > 0) {
                    mAllEntries.add(new Entry(f, false));
                }
            }
        }
        if (beyond != null) {
            for (FormatItem f : beyond) {
                if (f != null && f.getHeight() > 0) {
                    mAllEntries.add(new Entry(f, true));
                }
            }
        }

        float dp = context.getResources().getDisplayMetrics().density;
        int pad = Math.round(18 * dp);

        LinearLayout container = new LinearLayout(context);
        container.setOrientation(LinearLayout.VERTICAL);
        container.setPadding(pad, Math.round(10 * dp), pad, Math.round(28 * dp));

        TextView title = new TextView(context);
        title.setText("Video Codec & Streams");
        title.setTextSize(TypedValue.COMPLEX_UNIT_SP, 20);
        title.setTypeface(title.getTypeface(), android.graphics.Typeface.BOLD);
        title.setTextColor(ContextCompat.getColor(context, R.color.mobile_color_on_surface));
        container.addView(title);

        if (activeSummary != null && !activeSummary.isEmpty()) {
            TextView sub = new TextView(context);
            sub.setText("Playing: " + activeSummary);
            sub.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
            sub.setTextColor(ContextCompat.getColor(context, R.color.mobile_color_on_surface_secondary));
            container.addView(sub);
        }

        // Section 1: Global Default Preferred Codec
        container.addView(sectionLabel("Default Preferred Codec (All Videos)"));
        mDefaultRow = new LinearLayout(context);
        mDefaultRow.setOrientation(LinearLayout.HORIZONTAL);
        int gap = Math.round(8 * dp);
        for (String key : new String[]{VideoCodecPrefs.AUTO, VideoCodecPrefs.AV1, VideoCodecPrefs.VP9, VideoCodecPrefs.AVC}) {
            TextView chip = makeChip(VideoCodecPrefs.label(key));
            chip.setTag(key);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            lp.setMarginEnd(gap);
            chip.setOnClickListener(v -> {
                Haptics.tick(v);
                VideoCodecPrefs.set(mContext, key);
                syncChipRow(mDefaultRow, key);
                mCallback.onPickDefaultCodec(key);
            });
            mDefaultRow.addView(chip, lp);
        }
        HorizontalScrollView defScroll = new HorizontalScrollView(context);
        defScroll.setHorizontalScrollBarEnabled(false);
        defScroll.addView(mDefaultRow);
        container.addView(defScroll);

        // Section 2: Filter Current Video Streams by Codec
        container.addView(sectionLabel("Streams For This Video (" + mAllEntries.size() + ")"));
        mFilterRow = new LinearLayout(context);
        mFilterRow.setOrientation(LinearLayout.HORIZONTAL);
        for (String key : new String[]{VideoCodecPrefs.AUTO, VideoCodecPrefs.AV1, VideoCodecPrefs.VP9, VideoCodecPrefs.AVC}) {
            int count = countByFamily(key);
            String text = VideoCodecPrefs.AUTO.equals(key)
                    ? "All (" + count + ")"
                    : VideoCodecPrefs.shortTag(key) + " (" + count + ")";
            TextView chip = makeChip(text);
            chip.setTag(key);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            lp.setMarginEnd(gap);
            chip.setOnClickListener(v -> {
                Haptics.tick(v);
                mFilterCodec = key;
                syncChipRow(mFilterRow, mFilterCodec);
                rebuildTracks();
            });
            mFilterRow.addView(chip, lp);
        }
        HorizontalScrollView filterScroll = new HorizontalScrollView(context);
        filterScroll.setHorizontalScrollBarEnabled(false);
        filterScroll.addView(mFilterRow);
        container.addView(filterScroll);

        // Track list
        mTrackList = new LinearLayout(context);
        mTrackList.setOrientation(LinearLayout.VERTICAL);
        LinearLayout.LayoutParams listLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        listLp.topMargin = Math.round(10 * dp);
        container.addView(mTrackList, listLp);

        syncChipRow(mDefaultRow, VideoCodecPrefs.get(context));
        syncChipRow(mFilterRow, mFilterCodec);
        rebuildTracks();

        ScrollView scroll = new ScrollView(context);
        scroll.setVerticalScrollBarEnabled(false);
        scroll.addView(container);
        sheet.setContentView(scroll);
    }

    private int countByFamily(String key) {
        if (VideoCodecPrefs.AUTO.equals(key)) {
            return mAllEntries.size();
        }
        int c = 0;
        for (Entry e : mAllEntries) {
            if (key.equals(e.family)) {
                c++;
            }
        }
        return c;
    }

    private void rebuildTracks() {
        mTrackList.removeAllViews();
        float dp = mContext.getResources().getDisplayMetrics().density;
        int shown = 0;
        for (Entry e : mAllEntries) {
            if (!VideoCodecPrefs.AUTO.equals(mFilterCodec) && !mFilterCodec.equals(e.family)) {
                continue;
            }
            shown++;
            LinearLayout row = new LinearLayout(mContext);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.setPadding(Math.round(12 * dp), Math.round(10 * dp), Math.round(12 * dp), Math.round(10 * dp));

            GradientDrawable rowBg = new GradientDrawable();
            rowBg.setCornerRadius(14 * dp);
            boolean sel = e.item.isSelected();
            rowBg.setColor(sel ? 0x38FF2D55 : 0x16FFFFFF);
            rowBg.setStroke(Math.round(dp), sel ? 0x88FF2D55 : 0x22FFFFFF);
            row.setBackground(rowBg);

            // Color-coded codec badge
            TextView badge = new TextView(mContext);
            String tag = VideoCodecPrefs.shortTag(e.rawCodec);
            badge.setText(tag);
            badge.setTextColor(Color.WHITE);
            badge.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11);
            badge.setTypeface(badge.getTypeface(), android.graphics.Typeface.BOLD);
            badge.setGravity(Gravity.CENTER);
            badge.setPadding(Math.round(8 * dp), Math.round(4 * dp), Math.round(8 * dp), Math.round(4 * dp));
            GradientDrawable badgeBg = new GradientDrawable();
            badgeBg.setCornerRadius(8 * dp);
            badgeBg.setColor(VideoCodecPrefs.AV1.equals(e.family) ? 0xFF7C3AED
                    : VideoCodecPrefs.VP9.equals(e.family) ? 0xFF0284C7
                    : VideoCodecPrefs.AVC.equals(e.family) ? 0xFF059669 : 0xFF475569);
            badge.setBackground(badgeBg);
            LinearLayout.LayoutParams badgeLp = new LinearLayout.LayoutParams(
                    Math.round(52 * dp), ViewGroup.LayoutParams.WRAP_CONTENT);
            badgeLp.setMarginEnd(Math.round(10 * dp));
            row.addView(badge, badgeLp);

            // Resolution + details
            LinearLayout col = new LinearLayout(mContext);
            col.setOrientation(LinearLayout.VERTICAL);
            int cls = VideoRung.classHeight(e.item.getWidth(), e.item.getHeight());
            int fps = Math.round(e.item.getFrameRate());
            StringBuilder primary = new StringBuilder();
            primary.append(cls > 0 ? cls + "p" : e.item.getHeight() + "p");
            if (fps > 30) {
                primary.append(" ").append(fps).append("fps");
            }
            if (e.hdr) {
                primary.append(" HDR");
            }
            if (e.beyondDecoder) {
                primary.append(" (Force)");
            }
            TextView resTv = new TextView(mContext);
            resTv.setText(primary.toString());
            resTv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
            resTv.setTypeface(resTv.getTypeface(), android.graphics.Typeface.BOLD);
            resTv.setTextColor(ContextCompat.getColor(mContext, R.color.mobile_color_on_surface));
            col.addView(resTv);

            StringBuilder meta = new StringBuilder();
            if (!e.rawCodec.isEmpty()) {
                meta.append(e.rawCodec);
            }
            if (e.bitrate > 0) {
                if (meta.length() > 0) meta.append(" · ");
                if (e.bitrate >= 1_000_000) {
                    meta.append(String.format(Locale.US, "%.1f Mbps", e.bitrate / 1_000_000f));
                } else {
                    meta.append(e.bitrate / 1000).append(" kbps");
                }
            }
            if (e.item.getFormatId() != null) {
                if (meta.length() > 0) meta.append(" · itag ");
                meta.append(e.item.getFormatId());
            }
            TextView metaTv = new TextView(mContext);
            metaTv.setText(meta.toString());
            metaTv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11);
            metaTv.setTextColor(ContextCompat.getColor(mContext, R.color.mobile_color_on_surface_secondary));
            col.addView(metaTv);

            row.addView(col, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

            if (sel) {
                TextView check = new TextView(mContext);
                check.setText("✓");
                check.setTextColor(0xFFFF6B8A);
                check.setTextSize(TypedValue.COMPLEX_UNIT_SP, 16);
                check.setTypeface(check.getTypeface(), android.graphics.Typeface.BOLD);
                row.addView(check);
            }

            row.setOnClickListener(v -> {
                Haptics.tick(v);
                mSheet.dismiss();
                mCallback.onPickTrack(e.item, e.beyondDecoder);
            });

            LinearLayout.LayoutParams rowLp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            rowLp.bottomMargin = Math.round(7 * dp);
            mTrackList.addView(row, rowLp);
        }

        if (shown == 0) {
            if (VideoCodecPrefs.AV1.equals(mFilterCodec)) {
                TextView empty = new TextView(mContext);
                empty.setText("Current source did not return AV1 tracks (e.g. VisionOS). Tap below to reload this video from an AV1-capable source (TV/Android VR):");
                empty.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
                empty.setTextColor(ContextCompat.getColor(mContext, R.color.mobile_color_on_surface_secondary));
                empty.setPadding(0, Math.round(10 * dp), 0, Math.round(10 * dp));
                mTrackList.addView(empty);

                TextView btn = new TextView(mContext);
                btn.setText("Reload Video With AV1 Streams");
                btn.setTextColor(Color.WHITE);
                btn.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
                btn.setTypeface(btn.getTypeface(), android.graphics.Typeface.BOLD);
                btn.setGravity(Gravity.CENTER);
                btn.setPadding(Math.round(16 * dp), Math.round(12 * dp), Math.round(16 * dp), Math.round(12 * dp));
                GradientDrawable bg = new GradientDrawable();
                bg.setCornerRadius(14 * dp);
                bg.setColor(0xFF7C3AED);
                btn.setBackground(bg);
                btn.setOnClickListener(v -> {
                    Haptics.tick(v);
                    VideoCodecPrefs.set(mContext, VideoCodecPrefs.AV1);
                    mSheet.dismiss();
                    mCallback.onReloadForAv1();
                });
                mTrackList.addView(btn, new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
            } else {
                TextView empty = new TextView(mContext);
                empty.setText("No streams available for this codec on the current video.");
                empty.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
                empty.setTextColor(ContextCompat.getColor(mContext, R.color.mobile_color_on_surface_secondary));
                empty.setPadding(0, Math.round(12 * dp), 0, Math.round(12 * dp));
                mTrackList.addView(empty);
            }
        }
    }

    private TextView sectionLabel(String text) {
        float dp = mContext.getResources().getDisplayMetrics().density;
        TextView tv = new TextView(mContext);
        tv.setText(text);
        tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
        tv.setTypeface(tv.getTypeface(), android.graphics.Typeface.BOLD);
        tv.setTextColor(ContextCompat.getColor(mContext, R.color.mobile_color_on_surface_secondary));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.topMargin = Math.round(14 * dp);
        lp.bottomMargin = Math.round(6 * dp);
        tv.setLayoutParams(lp);
        return tv;
    }

    private TextView makeChip(String label) {
        TextView chip = (TextView) mInflater.inflate(R.layout.mobile_search_chip, null, false);
        chip.setElevation(0);
        chip.setText(label);
        GlassDrawable.applyPage(chip, null, 0);
        chip.setTag(R.id.equalizer_presets, chip.getBackground());
        return chip;
    }

    private void syncChipRow(LinearLayout row, String activeKey) {
        float dp = mContext.getResources().getDisplayMetrics().density;
        for (int i = 0; i < row.getChildCount(); i++) {
            TextView chip = (TextView) row.getChildAt(i);
            String tag = (String) chip.getTag();
            boolean picked = tag != null && tag.equals(activeKey);
            chip.setSelected(picked);
            if (picked) {
                GradientDrawable bg = new GradientDrawable();
                bg.setCornerRadius(18 * dp);
                bg.setColor(GlassDrawable.pickedPill(mContext));
                chip.setBackground(bg);
            } else {
                chip.setBackground((android.graphics.drawable.Drawable) chip.getTag(R.id.equalizer_presets));
            }
            chip.setTextColor(picked ? GlassDrawable.pickedInk(mContext) : GlassDrawable.pageInk(mContext));
        }
    }

    public static BottomSheetDialog create(Context context,
            @Nullable List<FormatItem> supported,
            @Nullable List<FormatItem> beyond,
            @Nullable String activeSummary,
            Callback callback) {
        BottomSheetDialog sheet = Haptics.watch(new BottomSheetDialog(context));
        new VideoCodecSheet(sheet.getContext(), sheet, supported, beyond, activeSummary, callback);
        sheet.setOnShowListener(d -> MobileSheets.expandTo(sheet, 0.80f));
        sheet.getBehavior().setSkipCollapsed(true);
        sheet.getBehavior().setState(BottomSheetBehavior.STATE_EXPANDED);
        FocusRing.install(sheet.getWindow());
        return sheet;
    }
}
