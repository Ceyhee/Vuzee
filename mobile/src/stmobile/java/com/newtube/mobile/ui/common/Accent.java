package com.newtube.mobile.ui.common;

import android.content.Context;
import android.content.SharedPreferences;
import android.content.res.Resources;
import android.graphics.Color;

import androidx.core.graphics.ColorUtils;

import com.liskovsoft.smartyoutubetv2.tv.R;

/**
 * MEETUBE(accent): the app's accent palette. Each palette is a slight gradient (START to END) with
 * a name; the accent itself (section titles, switches, radios, the nav tab, badges) is its START,
 * through the theme attributes meetubeAccent / meetubeAccentDeep that the accent colour resources
 * read. Ember (the red) is the base theme's own; another is a theme overlay put on each screen,
 * like the loader's. The progress lines pick from the same palette ({@link ProgressColor}).
 */
public final class Accent {
    /** Classic YouTube Red (#FF0000) palette index. */
    public static final int YOUTUBE_RED = 8;

    public static final int[] START = {
            0xFFFF453A, 0xFFFF2D87, 0xFFFF7A00, 0xFFFFC300,
            0xFF1FD67A, 0xFF0A84FF, 0xFF8E5CFF, 0xFFF2F2F7,
            0xFFFF0000, 0xFFDC143C, 0xFFFF5E5B, 0xFFF59E0B,
            0xFF10B981, 0xFF00D4FF, 0xFF3B82F6, 0xFFA855F7,
            0
    };
    public static final int[] END = {
            0xFFFF2791, 0xFFFF7AC6, 0xFFFFB340, 0xFFFFE066,
            0xFF7BF1A8, 0xFF40C8FF, 0xFFD17BFF, 0xFFC7D2FE,
            0xFFFF4D4D, 0xFFFF5C7A, 0xFFFF9A8B, 0xFFFDE047,
            0xFF6EE7B7, 0xFF80F0FF, 0xFF93C5FD, 0xFFE9D5FF,
            0
    };
    public static final int[] NAMES = {
            R.string.mobile_accent_ember, R.string.mobile_accent_sakura, R.string.mobile_accent_sunset, R.string.mobile_accent_honey,
            R.string.mobile_accent_jade, R.string.mobile_accent_ocean, R.string.mobile_accent_amethyst, R.string.mobile_accent_pearl,
            R.string.mobile_accent_youtube_red, R.string.mobile_accent_crimson, R.string.mobile_accent_coral, R.string.mobile_accent_gold,
            R.string.mobile_accent_emerald, R.string.mobile_accent_cyan_neon, R.string.mobile_accent_cobalt, R.string.mobile_accent_lavender,
            R.string.mobile_accent_custom
    };
    private static final int[] OVERLAYS = {
            0, R.style.ThemeOverlay_MeeTube_Accent_Sakura, R.style.ThemeOverlay_MeeTube_Accent_Sunset, R.style.ThemeOverlay_MeeTube_Accent_Honey,
            R.style.ThemeOverlay_MeeTube_Accent_Jade, R.style.ThemeOverlay_MeeTube_Accent_Ocean, R.style.ThemeOverlay_MeeTube_Accent_Amethyst, R.style.ThemeOverlay_MeeTube_Accent_Pearl,
            R.style.ThemeOverlay_MeeTube_Accent_YouTubeRed, R.style.ThemeOverlay_MeeTube_Accent_Crimson, R.style.ThemeOverlay_MeeTube_Accent_Coral, R.style.ThemeOverlay_MeeTube_Accent_Gold,
            R.style.ThemeOverlay_MeeTube_Accent_Emerald, R.style.ThemeOverlay_MeeTube_Accent_CyanNeon, R.style.ThemeOverlay_MeeTube_Accent_Cobalt, R.style.ThemeOverlay_MeeTube_Accent_Lavender
    };

    /** The last slot: any colour, from the picker; its START and END are filled from the prefs. */
    public static final int CUSTOM = START.length - 1;

    private static int sIndex = -1;

    private Accent() {
    }

    public static int index(Context context) {
        if (sIndex < 0) {
            fill(prefs(context).getInt("accent_custom", 0xFF00C2B8));
            int i = prefs(context).getInt("accent_palette", YOUTUBE_RED);
            sIndex = i >= 0 && i < START.length ? i : 0;
        }
        return sIndex;
    }

    public static void set(Context context, int index) {
        sIndex = index;
        prefs(context).edit().putInt("accent_palette", index).apply();
    }

    /** Changes whenever the accent does: the palette, or the custom colour (always opaque, so never 0-8). */
    public static int key(Context context) {
        int i = index(context);
        return i == CUSTOM ? START[CUSTOM] : i;
    }

    public static int custom(Context context) {
        index(context);
        return START[CUSTOM];
    }

    /** Picks {@code color} as the custom accent. */
    public static void setCustom(Context context, int color) {
        index(context);
        fill(color | 0xFF000000);
        prefs(context).edit().putInt("accent_custom", START[CUSTOM]).apply();
        set(context, CUSTOM);
    }

    private static void fill(int color) {
        START[CUSTOM] = color;
        END[CUSTOM] = ColorUtils.blendARGB(color, Color.WHITE, 0.35f); // the palette's slight gradient
    }

    /** Puts the picked palette into {@code theme}; Ember is the base theme's own. */
    static void applyTo(Context context, Resources.Theme theme) {
        int i = index(context);
        if (i == CUSTOM) {
            // The theme only takes style resources: the nearest of the 4096 generated overlays
            // (styles_accent_custom.xml), at most 8 off per channel. The gradients use the exact colour.
            int c = START[CUSTOM];
            String name = String.format("MeeTubeAccent.C%X%X%X", snap(Color.red(c)), snap(Color.green(c)), snap(Color.blue(c)));
            int style = context.getResources().getIdentifier(name, "style", context.getPackageName());
            if (style != 0) {
                theme.applyStyle(style, true);
            }
        } else if (i > 0) {
            theme.applyStyle(OVERLAYS[i], true);
        }
    }

    private static int snap(int channel) {
        return Math.round(channel / 17f);
    }

    private static SharedPreferences prefs(Context context) {
        return context.getApplicationContext().getSharedPreferences("vuzee_app", Context.MODE_PRIVATE);
    }
}
