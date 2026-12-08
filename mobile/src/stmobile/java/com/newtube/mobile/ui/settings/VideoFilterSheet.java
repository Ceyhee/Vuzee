package com.newtube.mobile.ui.settings;

import android.content.Context;
import android.graphics.drawable.GradientDrawable;
import android.os.Build;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.HorizontalScrollView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.SeekBar;
import android.widget.TextView;

import androidx.core.content.ContextCompat;

import com.google.android.material.bottomsheet.BottomSheetBehavior;
import com.google.android.material.bottomsheet.BottomSheetDialog;
import com.liskovsoft.smartyoutubetv2.tv.R;
import com.newtube.mobile.ui.common.FocusRing;
import com.newtube.mobile.ui.common.GlassDrawable;
import com.newtube.mobile.ui.common.GlassSlider;
import com.newtube.mobile.ui.common.GlassSwitch;
import com.newtube.mobile.ui.common.Haptics;
import com.newtube.mobile.ui.common.MobileSheets;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * MeeTube Liquid Glass Bottom Sheet for real-time GPU Video Filters:
 * Sharpen, Clarity, Brightness, Contrast, Saturation, Vibrance, Warmth, Tint, Gamma, Hue,
 * Vignette, Grayscale, Invert, and 1-tap presets.
 */
public final class VideoFilterSheet {
    private final Context mContext;
    private final LayoutInflater mInflater;
    private VideoFilterEngine.State mState;
    private final LinearLayout mPresetRow;
    private final List<Runnable> mSliderSyncers = new ArrayList<>();
    private GlassSwitch mEnableSwitch;
    private GlassSwitch mGraySwitch;
    private GlassSwitch mInvertSwitch;

    private VideoFilterSheet(Context context, ViewGroup root) {
        mContext = context;
        mInflater = LayoutInflater.from(context);
        mState = VideoFilterEngine.load(context);
        float dp = context.getResources().getDisplayMetrics().density;
        int pad = Math.round(18 * dp);

        LinearLayout container = new LinearLayout(context);
        container.setOrientation(LinearLayout.VERTICAL);
        container.setPadding(pad, Math.round(10 * dp), pad, Math.round(28 * dp));

        // Header + Reset pill
        LinearLayout header = new LinearLayout(context);
        header.setOrientation(LinearLayout.HORIZONTAL);
        header.setGravity(Gravity.CENTER_VERTICAL);

        LinearLayout titleCol = new LinearLayout(context);
        titleCol.setOrientation(LinearLayout.VERTICAL);
        TextView title = new TextView(context);
        title.setText("Video Filters");
        title.setTextSize(TypedValue.COMPLEX_UNIT_SP, 20);
        title.setTypeface(title.getTypeface(), android.graphics.Typeface.BOLD);
        title.setTextColor(ContextCompat.getColor(context, R.color.mobile_color_on_surface));
        titleCol.addView(title);

        TextView subtitle = new TextView(context);
        subtitle.setText(Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU
                ? "Live GPU Sharpen, Clarity & Color Grading"
                : "Live Color Grading");
        subtitle.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
        subtitle.setTextColor(ContextCompat.getColor(context, R.color.mobile_color_on_surface_secondary));
        titleCol.addView(subtitle);
        header.addView(titleCol, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        TextView resetBtn = makeChip("Reset");
        resetBtn.setOnClickListener(v -> {
            Haptics.tick(v);
            mState = VideoFilterEngine.presetState(VideoFilterEngine.PRESET_NORMAL);
            VideoFilterEngine.save(mContext, mState);
            syncAllUi();
        });
        header.addView(resetBtn);
        container.addView(header);

        // Master Enable Switch row
        mEnableSwitch = addToggleRow(container, "Enable video filters", mState.enabled, on -> {
            mState.enabled = on;
            if (on && VideoFilterEngine.PRESET_NORMAL.equals(mState.preset)) {
                mState.preset = VideoFilterEngine.PRESET_CUSTOM;
            }
            VideoFilterEngine.save(mContext, mState);
            syncPresetChips();
        });

        // Presets horizontal glass chips
        TextView presetHdr = sectionLabel("Presets");
        container.addView(presetHdr);

        HorizontalScrollView hsv = new HorizontalScrollView(context);
        hsv.setHorizontalScrollBarEnabled(false);
        mPresetRow = new LinearLayout(context);
        mPresetRow.setOrientation(LinearLayout.HORIZONTAL);
        int chipGap = Math.round(8 * dp);
        for (String preset : VideoFilterEngine.PRESETS) {
            TextView chip = makeChip(preset);
            chip.setTag(preset);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            lp.setMarginEnd(chipGap);
            chip.setOnClickListener(v -> {
                Haptics.tick(v);
                mState = VideoFilterEngine.presetState(preset);
                VideoFilterEngine.save(mContext, mState);
                syncAllUi();
            });
            mPresetRow.addView(chip, lp);
        }
        hsv.addView(mPresetRow);
        container.addView(hsv, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        // Detail & Sharpness section
        container.addView(sectionLabel("Sharpness & Detail"));
        addSlider(container, "Sharpen (Unsharp Mask)", 0, 100, "%",
                () -> mState.sharpen, val -> mState.sharpen = val);
        addSlider(container, "Clarity (Local Detail)", 0, 100, "%",
                () -> mState.clarity, val -> mState.clarity = val);

        // Tone & Exposure section
        container.addView(sectionLabel("Tone & Exposure"));
        addSlider(container, "Brightness", -50, 50, "%",
                () -> mState.brightness, val -> mState.brightness = val);
        addSlider(container, "Contrast", -50, 80, "%",
                () -> mState.contrast, val -> mState.contrast = val);
        addSlider(container, "Gamma", 50, 180, "",
                () -> mState.gamma, val -> mState.gamma = val,
                v -> String.format(Locale.US, "%.2f", v / 100f));

        // Color & Temperature section
        container.addView(sectionLabel("Color & Eye-Care"));
        addSlider(container, "Saturation", -100, 100, "%",
                () -> mState.saturation, val -> mState.saturation = val);
        addSlider(container, "Vibrance", -100, 100, "%",
                () -> mState.vibrance, val -> mState.vibrance = val);
        addSlider(container, "Warmth / Night Eye-Care", -50, 50, "%",
                () -> mState.warmth, val -> mState.warmth = val);
        addSlider(container, "Tint (Green / Magenta)", -50, 50, "%",
                () -> mState.tint, val -> mState.tint = val);
        addSlider(container, "Hue Shift", -180, 180, "°",
                () -> mState.hue, val -> mState.hue = val);
        addSlider(container, "Vignette", 0, 100, "%",
                () -> mState.vignette, val -> mState.vignette = val);

        // Special Effects toggles
        container.addView(sectionLabel("Special Effects"));
        mGraySwitch = addToggleRow(container, "Grayscale (Black & White)", mState.grayscale, on -> {
            mState.grayscale = on;
            mState.enabled = true;
            mState.preset = VideoFilterEngine.PRESET_CUSTOM;
            VideoFilterEngine.save(mContext, mState);
            syncEnableAndPresets();
        });
        mInvertSwitch = addToggleRow(container, "Invert Colors", mState.invert, on -> {
            mState.invert = on;
            mState.enabled = true;
            mState.preset = VideoFilterEngine.PRESET_CUSTOM;
            VideoFilterEngine.save(mContext, mState);
            syncEnableAndPresets();
        });

        ScrollView scroll = new ScrollView(context);
        scroll.setVerticalScrollBarEnabled(false);
        scroll.addView(container);
        root.addView(scroll, new ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        syncAllUi();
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

    private GlassSwitch addToggleRow(LinearLayout parent, String label, boolean initial,
            java.util.function.Consumer<Boolean> onChanged) {
        float dp = mContext.getResources().getDisplayMetrics().density;
        LinearLayout row = new LinearLayout(mContext);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(0, Math.round(8 * dp), 0, Math.round(6 * dp));

        TextView tv = new TextView(mContext);
        tv.setText(label);
        tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15);
        tv.setTextColor(ContextCompat.getColor(mContext, R.color.mobile_color_on_surface));
        row.addView(tv, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        GlassSwitch sw = new GlassSwitch(mContext);
        sw.setChecked(initial);
        sw.setOnCheckedChangeListener((b, checked) -> onChanged.accept(checked));
        row.setOnClickListener(v -> sw.toggle());
        row.addView(sw);
        parent.addView(row);
        return sw;
    }

    private interface IntGetter {
        int get();
    }

    private interface IntSetter {
        void set(int value);
    }

    private interface ValueFormatter {
        String format(int value);
    }

    private void addSlider(LinearLayout parent, String label, int min, int max, String unit,
            IntGetter getter, IntSetter setter) {
        addSlider(parent, label, min, max, unit, getter, setter,
                v -> (v > 0 && min < 0 ? "+" : "") + v + unit);
    }

    private void addSlider(LinearLayout parent, String label, int min, int max, String unit,
            IntGetter getter, IntSetter setter, ValueFormatter formatter) {
        float dp = mContext.getResources().getDisplayMetrics().density;
        LinearLayout block = new LinearLayout(mContext);
        block.setOrientation(LinearLayout.VERTICAL);
        block.setPadding(0, Math.round(4 * dp), 0, Math.round(4 * dp));

        LinearLayout top = new LinearLayout(mContext);
        top.setOrientation(LinearLayout.HORIZONTAL);
        top.setGravity(Gravity.CENTER_VERTICAL);

        TextView nameTv = new TextView(mContext);
        nameTv.setText(label);
        nameTv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
        nameTv.setTextColor(ContextCompat.getColor(mContext, R.color.mobile_color_on_surface));
        top.addView(nameTv, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        TextView valTv = new TextView(mContext);
        valTv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
        valTv.setTextColor(ContextCompat.getColor(mContext, R.color.mobile_color_on_surface_secondary));
        top.addView(valTv);
        block.addView(top);

        GlassSlider slider = new GlassSlider(mContext);
        slider.setMax(max - min);
        block.addView(slider, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        Runnable sync = () -> {
            int val = getter.get();
            valTv.setText(formatter.format(val));
            int p = Math.max(0, Math.min(max - min, val - min));
            if (slider.getProgress() != p) {
                slider.setProgress(p);
            }
        };
        mSliderSyncers.add(sync);

        slider.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override
            public void onProgressChanged(SeekBar seekBar, int progress, boolean fromUser) {
                if (fromUser) {
                    int val = min + progress;
                    setter.set(val);
                    mState.enabled = true;
                    mState.preset = VideoFilterEngine.PRESET_CUSTOM;
                    valTv.setText(formatter.format(val));
                    VideoFilterEngine.save(mContext, mState);
                    syncEnableAndPresets();
                }
            }

            @Override
            public void onStartTrackingTouch(SeekBar seekBar) {
            }

            @Override
            public void onStopTrackingTouch(SeekBar seekBar) {
                Haptics.tick(seekBar);
            }
        });

        parent.addView(block);
    }

    private void syncEnableAndPresets() {
        if (mEnableSwitch != null && mEnableSwitch.isChecked() != mState.enabled) {
            mEnableSwitch.setChecked(mState.enabled);
        }
        syncPresetChips();
    }

    private void syncAllUi() {
        syncEnableAndPresets();
        if (mGraySwitch != null && mGraySwitch.isChecked() != mState.grayscale) {
            mGraySwitch.setChecked(mState.grayscale);
        }
        if (mInvertSwitch != null && mInvertSwitch.isChecked() != mState.invert) {
            mInvertSwitch.setChecked(mState.invert);
        }
        for (Runnable r : mSliderSyncers) {
            r.run();
        }
    }

    private void syncPresetChips() {
        float dp = mContext.getResources().getDisplayMetrics().density;
        for (int i = 0; i < mPresetRow.getChildCount(); i++) {
            TextView chip = (TextView) mPresetRow.getChildAt(i);
            String tag = (String) chip.getTag();
            boolean picked = tag != null && tag.equals(mState.preset);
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

    public static void show(SettingsPageFragment page) {
        BottomSheetDialog sheet = create(page.requireContext());
        sheet.setOnDismissListener(d -> page.rebuild());
        page.showDialog(sheet);
        sheet.show();
    }

    public static BottomSheetDialog create(Context context) {
        BottomSheetDialog sheet = Haptics.watch(new BottomSheetDialog(context));
        LinearLayout wrapper = new LinearLayout(sheet.getContext());
        wrapper.setOrientation(LinearLayout.VERTICAL);
        new VideoFilterSheet(sheet.getContext(), wrapper);
        sheet.setContentView(wrapper);
        sheet.setOnShowListener(d -> MobileSheets.expandTo(sheet, 0.78f));
        sheet.getBehavior().setSkipCollapsed(true);
        sheet.getBehavior().setState(BottomSheetBehavior.STATE_EXPANDED);
        FocusRing.install(sheet.getWindow());
        return sheet;
    }
}
