package com.newtube.mobile.ui.common;

import android.app.Activity;
import android.content.Context;
import android.content.SharedPreferences;
import android.content.res.Resources;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.Drawable;
import android.view.SurfaceView;
import android.view.TextureView;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import com.liskovsoft.smartyoutubetv2.tv.R;
import com.newtube.mobile.ui.playback.AmbientGlow;

/**
 * Extended mixable customization engine for YouTube Mod:
 * decouples YouTube Original vs Liquid Glass components (Dark Surface Tone, Bottom Nav Bar Style,
 * Top Bar Style, Topic Chips Style, Video Card Corners, Card Density, Player Codec Pill,
 * Ambient Glow Strength, Glass Blur/Transparency, Animation Speed, Tilt Parallax) plus 1-tap Theme Presets.
 */
public final class UiStylePrefs {
    private static final String PREFS = "yt_mod_ui_style";

    // Theme style presets (1-tap combos; every individual component stays freely mixable afterward)
    public static final int PRESET_CUSTOM = -1;
    public static final int PRESET_LIQUID_GLASS = 0;
    public static final int PRESET_YOUTUBE_ORIGINAL = 1;
    public static final int PRESET_YOUTUBE_GLASS_MIX = 2;
    public static final int PRESET_GLASS_YOUTUBE_DOCK = 3;
    public static final int PRESET_AMOLED_STEALTH = 4;

    // Dark surface tone (Dark mode)
    public static final int SURFACE_OLED = 0;          // #FF000000
    public static final int SURFACE_YOUTUBE_DARK = 1;  // #FF0F0F0F
    public static final int SURFACE_SLATE = 2;         // #FF141720
    public static final int SURFACE_MIDNIGHT = 3;      // #FF09111E
    public static final int SURFACE_PLUM = 4;          // #FF120B18

    // Video card corners (mixable independent of bottom bar)
    public static final int CORNERS_FOLLOW = 0;
    public static final int CORNERS_SHARP = 1;     // 0dp (YouTube Original)
    public static final int CORNERS_SUBTLE = 2;    // 8dp
    public static final int CORNERS_ROUNDED = 3;   // 14dp
    public static final int CORNERS_EXTRA = 4;     // 22dp

    // Bottom navigation bar style (mixable independent of card corners)
    public static final int NAV_FOLLOW = 0;
    public static final int NAV_GLASS = 1;         // Floating Liquid Glass pill
    public static final int NAV_DOCKED = 2;        // YouTube Original docked full-width flat bar
    public static final int NAV_COMPACT = 3;       // Compact floating glass pill

    // Top bar style (mixable)
    public static final int TOP_FOLLOW = 0;
    public static final int TOP_GLASS = 1;         // Floating glass pills
    public static final int TOP_YOUTUBE = 2;       // YouTube Original flat header

    // Topic chips style override (mixable)
    public static final int CHIPS_FOLLOW = 0;
    public static final int CHIPS_GLASS = 1;       // Glass segment / pills
    public static final int CHIPS_YOUTUBE_TABS = 2; // YouTube underline text tabs

    // Home topic chips scroll behavior
    public static final int CHIPS_BEHAVIOR_ALWAYS = 0;     // Always visible (no arrow button)
    public static final int CHIPS_BEHAVIOR_AUTO_SHOW = 1;  // Hide on scroll down, auto-show on scroll up
    public static final int CHIPS_BEHAVIOR_ARROW = 2;      // Classic MeeTube glass arrow on scroll up

    // Ambient glow intensity
    public static final int AMBIENT_OFF = 0;
    public static final int AMBIENT_SUBTLE = 1;    // 45%
    public static final int AMBIENT_NORMAL = 2;    // 82% (default)
    public static final int AMBIENT_VIBRANT = 3;   // 100%

    // Glass blur intensity
    public static final int BLUR_OFF = 0;
    public static final int BLUR_SUBTLE = 1;       // 4dp
    public static final int BLUR_NORMAL = 2;       // 8dp
    public static final int BLUR_HEAVY = 3;        // 16dp

    // Glass transparency / tint density
    public static final int TINT_CLEAR = 0;        // 0.60x
    public static final int TINT_NORMAL = 1;       // 1.00x
    public static final int TINT_SOLID = 2;        // 1.75x
    public static final int TINT_NONE = 3;         // Full opaque AMOLED black (zero transparency)

    // Animation speed
    public static final int ANIM_OFF = 0;
    public static final int ANIM_SNAPPY = 1;
    public static final int ANIM_NORMAL = 2;
    public static final int ANIM_SMOOTH = 3;

    private static SharedPreferences prefs(Context context) {
        return context.getApplicationContext().getSharedPreferences(PREFS, Context.MODE_PRIVATE);
    }

    private UiStylePrefs() {
    }

    // ---- Presets --------------------------------------------------------------------------------

    public static int preset(Context context) {
        return prefs(context).getInt("preset", PRESET_CUSTOM);
    }

    public static void applyPreset(Context context, int preset) {
        SharedPreferences.Editor ed = prefs(context).edit().putInt("preset", preset);
        switch (preset) {
            case PRESET_YOUTUBE_ORIGINAL:
                YouTubeMode.setOnRaw(context, true);
                ed.putInt("dark_surface", SURFACE_YOUTUBE_DARK)
                  .putInt("nav_bar_style", NAV_DOCKED)
                  .putInt("card_corners", CORNERS_SHARP)
                  .putInt("top_bar_style", TOP_YOUTUBE)
                  .putInt("chip_tabs_style", CHIPS_FOLLOW)
                  .putInt("glass_blur", BLUR_SUBTLE)
                  .putInt("glass_tint", TINT_SOLID);
                Accent.set(context, Accent.YOUTUBE_RED);
                Glass.setLiquid(context, false);
                Glass.setPlayerButtons(context, Glass.BUTTONS_MINIMAL);
                Glass.setChipStyle(context, Glass.CHIPS_SEGMENT);
                break;

            case PRESET_YOUTUBE_GLASS_MIX:
                YouTubeMode.setOnRaw(context, false);
                ed.putInt("dark_surface", SURFACE_YOUTUBE_DARK)
                  .putInt("nav_bar_style", NAV_GLASS)
                  .putInt("card_corners", CORNERS_SUBTLE)
                  .putInt("top_bar_style", TOP_GLASS)
                  .putInt("chip_tabs_style", CHIPS_GLASS)
                  .putInt("glass_blur", BLUR_NORMAL)
                  .putInt("glass_tint", TINT_NORMAL);
                Accent.set(context, Accent.YOUTUBE_RED);
                Glass.setLiquid(context, true);
                Glass.setPlayerButtons(context, Glass.BUTTONS_SEE_THROUGH);
                Glass.setChipStyle(context, Glass.CHIPS_SEGMENT);
                break;

            case PRESET_GLASS_YOUTUBE_DOCK:
                YouTubeMode.setOnRaw(context, false);
                ed.putInt("dark_surface", SURFACE_OLED)
                  .putInt("nav_bar_style", NAV_DOCKED)
                  .putInt("card_corners", CORNERS_ROUNDED)
                  .putInt("top_bar_style", TOP_YOUTUBE)
                  .putInt("chip_tabs_style", CHIPS_GLASS)
                  .putInt("glass_blur", BLUR_NORMAL)
                  .putInt("glass_tint", TINT_NORMAL);
                Glass.setLiquid(context, true);
                Glass.setPlayerButtons(context, Glass.BUTTONS_SEE_THROUGH);
                Glass.setChipStyle(context, Glass.CHIPS_SEGMENT);
                break;

            case PRESET_AMOLED_STEALTH:
                YouTubeMode.setOnRaw(context, false);
                ed.putInt("dark_surface", SURFACE_OLED)
                  .putInt("nav_bar_style", NAV_COMPACT)
                  .putInt("card_corners", CORNERS_EXTRA)
                  .putInt("top_bar_style", TOP_GLASS)
                  .putInt("chip_tabs_style", CHIPS_GLASS)
                  .putInt("glass_blur", BLUR_HEAVY)
                  .putInt("glass_tint", TINT_CLEAR);
                Accent.set(context, 7); // Pearl monochrome
                Glass.setLiquid(context, true);
                Glass.setPlayerButtons(context, Glass.BUTTONS_MINIMAL);
                Glass.setChipStyle(context, Glass.CHIPS_PILLS);
                break;

            case PRESET_LIQUID_GLASS:
            default:
                YouTubeMode.setOnRaw(context, false);
                ed.putInt("dark_surface", SURFACE_OLED)
                  .putInt("nav_bar_style", NAV_GLASS)
                  .putInt("card_corners", CORNERS_ROUNDED)
                  .putInt("top_bar_style", TOP_GLASS)
                  .putInt("chip_tabs_style", CHIPS_GLASS)
                  .putInt("glass_blur", BLUR_NORMAL)
                  .putInt("glass_tint", TINT_NORMAL);
                Accent.set(context, 0); // Ember
                Glass.setLiquid(context, true);
                Glass.setPlayerButtons(context, Glass.BUTTONS_SEE_THROUGH);
                Glass.setChipStyle(context, Glass.CHIPS_SEGMENT);
                break;
        }
        ed.apply();
    }

    private static void markCustom(Context context) {
        prefs(context).edit().putInt("preset", PRESET_CUSTOM).apply();
    }

    // ---- Theme & Colours ------------------------------------------------------------------------

    public static int darkSurface(Context context) {
        return prefs(context).getInt("dark_surface", SURFACE_OLED);
    }

    public static void setDarkSurface(Context context, int surface) {
        prefs(context).edit().putInt("dark_surface", surface).putInt("preset", PRESET_CUSTOM).apply();
    }

    public static int darkSurfaceColor(Context context) {
        if (isNoGlassTransparency(context)) {
            return 0xFF000000;
        }
        switch (darkSurface(context)) {
            case SURFACE_YOUTUBE_DARK: return 0xFF0F0F0F;
            case SURFACE_SLATE:        return 0xFF141720;
            case SURFACE_MIDNIGHT:     return 0xFF09111E;
            case SURFACE_PLUM:         return 0xFF120B18;
            case SURFACE_OLED:
            default:                   return 0xFF000000;
        }
    }

    /**
     * Applies the chosen dark surface tone to the Activity window, system bars, and root #000000
     * containers in dark mode (leaves Light mode and video playback surfaces untouched).
     */
    public static void applySurfaceTone(@NonNull Activity activity) {
        if (ThemeMode.isLight(activity)) {
            return;
        }
        int color = darkSurfaceColor(activity);
        if (color == 0xFF000000) {
            return;
        }
        boolean isPlayer = activity instanceof com.newtube.mobile.ui.playback.MobilePlaybackActivity;
        Window window = activity.getWindow();
        if (window != null) {
            if (!isPlayer) {
                window.setBackgroundDrawable(new ColorDrawable(color));
                window.setStatusBarColor(color);
            }
            window.setNavigationBarColor(color);
        }
        View content = activity.findViewById(android.R.id.content);
        if (content instanceof ViewGroup) {
            tintBlackContainers((ViewGroup) content, color, isPlayer ? 2 : 4);
        }
    }

    private static void tintBlackContainers(ViewGroup group, int color, int depth) {
        if (depth < 0) return;
        Drawable bg = group.getBackground();
        if (bg instanceof ColorDrawable && ((ColorDrawable) bg).getColor() == 0xFF000000) {
            group.setBackgroundColor(color);
        }
        for (int i = 0; i < group.getChildCount(); i++) {
            View child = group.getChildAt(i);
            if (child instanceof SurfaceView || child instanceof TextureView
                    || child instanceof androidx.media3.ui.PlayerView
                    || child instanceof androidx.media3.ui.AspectRatioFrameLayout) {
                continue;
            }
            int id = child.getId();
            if (id == R.id.mobile_player_container || id == R.id.mobile_player_view) {
                continue;
            }
            if (child instanceof ViewGroup) {
                tintBlackContainers((ViewGroup) child, color, depth - 1);
            }
        }
    }

    // ---- Home & Video Lists ---------------------------------------------------------------------

    public static int cardCorners(Context context) {
        return prefs(context).getInt("card_corners", CORNERS_EXTRA);
    }

    public static void setCardCorners(Context context, int corners) {
        prefs(context).edit().putInt("card_corners", corners).putInt("preset", PRESET_CUSTOM).apply();
    }

    public static int titleMaxLines(Context context) {
        return prefs(context).getInt("title_max_lines", 3);
    }

    public static void setTitleMaxLines(Context context, int lines) {
        prefs(context).edit().putInt("title_max_lines", Math.max(1, Math.min(3, lines))).apply();
    }

    public static boolean hideCardAvatars(Context context) {
        return prefs(context).getBoolean("hide_card_avatars", false);
    }

    public static void setHideCardAvatars(Context context, boolean hide) {
        prefs(context).edit().putBoolean("hide_card_avatars", hide).apply();
    }

    public static boolean hideDurationBadges(Context context) {
        return prefs(context).getBoolean("hide_duration_badges", false);
    }

    public static void setHideDurationBadges(Context context, boolean hide) {
        prefs(context).edit().putBoolean("hide_duration_badges", hide).apply();
    }

    public static boolean compactCardSpacing(Context context) {
        return prefs(context).getBoolean("compact_card_spacing", false);
    }

    public static void setCompactCardSpacing(Context context, boolean compact) {
        prefs(context).edit().putBoolean("compact_card_spacing", compact).apply();
    }

    // ---- Watch Page & Player --------------------------------------------------------------------

    public static boolean showCodecOnQualityPill(Context context) {
        return prefs(context).getBoolean("codec_on_quality_pill", true);
    }

    public static void setShowCodecOnQualityPill(Context context, boolean show) {
        prefs(context).edit().putBoolean("codec_on_quality_pill", show).apply();
    }

    public static int ambientStrength(Context context) {
        if (!AmbientGlow.isOn(context)) {
            return AMBIENT_OFF;
        }
        return prefs(context).getInt("ambient_strength", AMBIENT_NORMAL);
    }

    public static void setAmbientStrength(Context context, int strength) {
        prefs(context).edit().putInt("ambient_strength", strength).apply();
        AmbientGlow.setOn(context, strength != AMBIENT_OFF);
    }

    public static int ambientAlpha(Context context) {
        switch (ambientStrength(context)) {
            case AMBIENT_OFF:     return 0;
            case AMBIENT_SUBTLE:  return 115;
            case AMBIENT_VIBRANT: return 255;
            case AMBIENT_NORMAL:
            default:              return 210;
        }
    }

    // ---- Tabs & Bars ----------------------------------------------------------------------------

    public static int navBarStyle(Context context) {
        return prefs(context).getInt("nav_bar_style", NAV_FOLLOW);
    }

    public static void setNavBarStyle(Context context, int style) {
        prefs(context).edit().putInt("nav_bar_style", style).putInt("preset", PRESET_CUSTOM).apply();
    }

    public static boolean isNavBarDocked(Context context) {
        int s = navBarStyle(context);
        if (s == NAV_DOCKED) return true;
        if (s == NAV_GLASS || s == NAV_COMPACT) return false;
        return YouTubeMode.rawIsOn(context);
    }

    public static int topBarStyle(Context context) {
        return prefs(context).getInt("top_bar_style", TOP_FOLLOW);
    }

    public static void setTopBarStyle(Context context, int style) {
        prefs(context).edit().putInt("top_bar_style", style).putInt("preset", PRESET_CUSTOM).apply();
    }

    public static boolean isTopBarYouTube(Context context) {
        int s = topBarStyle(context);
        if (s == TOP_YOUTUBE) return true;
        if (s == TOP_GLASS) return false;
        return YouTubeMode.rawIsOn(context);
    }

    public static int chipTabsStyle(Context context) {
        return prefs(context).getInt("chip_tabs_style", CHIPS_FOLLOW);
    }

    public static void setChipTabsStyle(Context context, int style) {
        prefs(context).edit().putInt("chip_tabs_style", style).putInt("preset", PRESET_CUSTOM).apply();
    }

    public static boolean isYouTubeChipTabs(Context context) {
        int s = chipTabsStyle(context);
        if (s == CHIPS_YOUTUBE_TABS) return true;
        if (s == CHIPS_GLASS) return false;
        return YouTubeMode.rawIsOn(context);
    }

    public static int homeChipsBehavior(Context context) {
        return prefs(context).getInt("home_chips_behavior", CHIPS_BEHAVIOR_AUTO_SHOW);
    }

    public static void setHomeChipsBehavior(Context context, int behavior) {
        prefs(context).edit().putInt("home_chips_behavior", behavior).apply();
    }

    public static boolean compactNavBar(Context context) {
        return prefs(context).getBoolean("compact_nav_bar", false);
    }

    public static void setCompactNavBar(Context context, boolean compact) {
        prefs(context).edit().putBoolean("compact_nav_bar", compact).apply();
    }

    // ---- Effects & Feedback ---------------------------------------------------------------------

    public static boolean isGlobalBlurDisabled(Context context) {
        return prefs(context).getBoolean("disable_global_blur", false);
    }

    public static void setGlobalBlurDisabled(Context context, boolean disabled) {
        prefs(context).edit().putBoolean("disable_global_blur", disabled).apply();
    }

    public static int glassBlurLevel(Context context) {
        return prefs(context).getInt("glass_blur", BLUR_NORMAL);
    }

    public static void setGlassBlurLevel(Context context, int level) {
        prefs(context).edit().putInt("glass_blur", level).apply();
    }

    public static float glassBlurDp(Context context) {
        if (isGlobalBlurDisabled(context) || isNoGlassTransparency(context)) {
            return 0f;
        }
        switch (glassBlurLevel(context)) {
            case BLUR_OFF:    return 0f;
            case BLUR_SUBTLE: return 4f;
            case BLUR_HEAVY:  return 16f;
            case BLUR_NORMAL:
            default:          return 8f;
        }
    }

    public static int glassTintLevel(Context context) {
        return prefs(context).getInt("glass_tint", TINT_SOLID);
    }

    public static void setGlassTintLevel(Context context, int level) {
        prefs(context).edit().putInt("glass_tint", level).apply();
    }

    public static boolean isNoGlassTransparency(Context context) {
        return glassTintLevel(context) == TINT_NONE;
    }

    public static boolean isOpaqueGlass(Context context) {
        return isGlobalBlurDisabled(context) || isNoGlassTransparency(context);
    }

    public static int solidGlassSurfaceColor(Context context) {
        if (ThemeMode.isLight(context)) {
            return 0xFFFFFFFF;
        }
        return isNoGlassTransparency(context) ? 0xFF000000 : darkSurfaceColor(context);
    }

    public static int adjustGlassTint(Context context, int tint) {
        int level = glassTintLevel(context);
        if (level == TINT_NONE) {
            return ThemeMode.isLight(context) ? 0xFFFFFFFF : 0xFF000000;
        }
        if (level == TINT_NORMAL) return tint;
        int alpha = (tint >>> 24) & 0xFF;
        if (alpha == 0) return tint;
        float mult = level == TINT_CLEAR ? 0.6f : 1.75f;
        int newAlpha = Math.max(24, Math.min(242, Math.round(alpha * mult)));
        return (tint & 0x00FFFFFF) | (newAlpha << 24);
    }

    public static int animationSpeed(Context context) {
        return prefs(context).getInt("anim_speed", ANIM_OFF);
    }

    public static void setAnimationSpeed(Context context, int speed) {
        prefs(context).edit().putInt("anim_speed", speed).apply();
    }

    public static float animationScale(Context context) {
        switch (animationSpeed(context)) {
            case ANIM_OFF:    return 0f;
            case ANIM_SNAPPY: return 0.55f;
            case ANIM_SMOOTH: return 1.4f;
            case ANIM_NORMAL:
            default:          return 1.0f;
        }
    }

    public static boolean tiltParallaxEnabled(Context context) {
        return prefs(context).getBoolean("tilt_parallax", false);
    }

    public static void setTiltParallaxEnabled(Context context, boolean enabled) {
        prefs(context).edit().putBoolean("tilt_parallax", enabled).apply();
    }

    // ---- Theme overlays & live recreation key ---------------------------------------------------

    static void applyThemeOverlays(Context context, Resources.Theme theme) {
        // 1. Bottom Nav Bar style (independent!)
        int nav = navBarStyle(context);
        if (nav == NAV_DOCKED || (nav == NAV_FOLLOW && YouTubeMode.rawIsOn(context))) {
            theme.applyStyle(R.style.ThemeOverlay_MeeTube_NavBar_Docked, true);
        } else if (nav == NAV_COMPACT) {
            theme.applyStyle(R.style.ThemeOverlay_MeeTube_NavBar_Compact, true);
        }

        // 2. Video Card Corner Radius (independent!)
        int corners = cardCorners(context);
        if (corners == CORNERS_SHARP || (corners == CORNERS_FOLLOW && YouTubeMode.rawIsOn(context))) {
            theme.applyStyle(R.style.ThemeOverlay_MeeTube_Corners_Sharp, true);
        } else if (corners == CORNERS_SUBTLE) {
            theme.applyStyle(R.style.ThemeOverlay_MeeTube_Corners_Subtle, true);
        } else if (corners == CORNERS_ROUNDED) {
            theme.applyStyle(R.style.ThemeOverlay_MeeTube_Corners_Rounded, true);
        } else if (corners == CORNERS_EXTRA) {
            theme.applyStyle(R.style.ThemeOverlay_MeeTube_Corners_Extra, true);
        }
    }

    /** Changes whenever any screen-wide style option changes so open Activities refresh cleanly on resume. */
    public static int styleKey(Context context) {
        int h = 17;
        h = 31 * h + darkSurface(context);
        h = 31 * h + navBarStyle(context);
        h = 31 * h + cardCorners(context);
        h = 31 * h + topBarStyle(context);
        h = 31 * h + chipTabsStyle(context);
        h = 31 * h + (compactNavBar(context) ? 1 : 0);
        h = 31 * h + (isGlobalBlurDisabled(context) ? 1 : 0);
        h = 31 * h + glassBlurLevel(context);
        h = 31 * h + glassTintLevel(context);
        h = 31 * h + (YouTubeMode.rawIsOn(context) ? 1 : 0);
        h = 31 * h + titleMaxLines(context);
        h = 31 * h + (hideCardAvatars(context) ? 1 : 0);
        h = 31 * h + (hideDurationBadges(context) ? 1 : 0);
        h = 31 * h + (compactCardSpacing(context) ? 1 : 0);
        h = 31 * h + Math.round(com.liskovsoft.smartyoutubetv2.common.prefs.MainUIData.instance(context).getUIScale() * 100f);
        return h;
    }
}
