package com.newtube.mobile.ui.settings;

import android.content.Context;

import androidx.annotation.NonNull;
import androidx.core.content.ContextCompat;

import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.liskovsoft.mediaserviceinterfaces.data.MediaGroup;
import com.liskovsoft.smartyoutubetv2.common.app.models.data.Video;
import com.liskovsoft.smartyoutubetv2.common.app.presenters.BrowsePresenter;
import com.liskovsoft.smartyoutubetv2.common.app.presenters.dialogs.menu.providers.ContextMenuManager;
import com.liskovsoft.smartyoutubetv2.common.app.presenters.dialogs.menu.providers.ContextMenuProvider;
import com.liskovsoft.smartyoutubetv2.common.app.presenters.service.SidebarService;
import com.liskovsoft.smartyoutubetv2.common.app.presenters.settings.BackupSettingsPresenter;
import com.liskovsoft.smartyoutubetv2.common.app.presenters.settings.LanguageSettingsPresenter;
import com.liskovsoft.smartyoutubetv2.common.misc.BackupAndRestoreManager;
import com.liskovsoft.smartyoutubetv2.common.misc.MediaServiceManager;
import com.liskovsoft.smartyoutubetv2.common.misc.VideoDownloads;
import com.liskovsoft.smartyoutubetv2.common.prefs.GeneralData;
import com.liskovsoft.smartyoutubetv2.common.prefs.MainUIData;
import com.liskovsoft.smartyoutubetv2.common.prefs.SearchData;
import com.liskovsoft.smartyoutubetv2.common.utils.ClickbaitRemover;
import com.liskovsoft.smartyoutubetv2.tv.R;
import com.liskovsoft.youtubeapi.service.internal.MediaServiceData;
import com.newtube.mobile.CardMenuMigration;
import com.newtube.mobile.ui.browse.HomeLayout;
import com.newtube.mobile.ui.browse.NavTabs;
import com.newtube.mobile.ui.common.AppIcon;
import com.newtube.mobile.ui.common.CountStyle;
import com.newtube.mobile.ui.common.Loader;
import com.newtube.mobile.ui.common.MobileSnackbar;
import com.newtube.mobile.ui.common.RefreshFeedback;
import com.newtube.mobile.ui.common.ThemeMode;
import com.newtube.mobile.ui.common.WatchedBar;
import com.newtube.mobile.ui.playback.WatchLook;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.Supplier;

/**
 * The app-side pages of the phone Settings: General, Feeds (tabs, hidden videos, the video menu),
 * History and privacy, Backup. Every row here was checked against what the phone actually reads
 * (the 2026-10 audit); rows that only ever did something on a TV are not offered (their stored
 * values are left alone).
 */
final class AppPages {
    private AppPages() {
    }

    // ---------------------------------------------------------------------------------------------
    // General
    // ---------------------------------------------------------------------------------------------

    static SettingsPages.Page general(Context context) {
        List<SettingsRow> rows = new ArrayList<>();
        GeneralData generalData = GeneralData.instance(context);
        SearchData searchData = SearchData.instance(context);

        LanguageSettingsPresenter language = LanguageSettingsPresenter.instance(context);
        rows.add(SettingsRow.fromRadio(language.createLanguageCategory(),
                context.getString(R.string.mobile_settings_language)).needsRestart());
        rows.add(SettingsRow.fromRadio(language.createCountryCategory(),
                context.getString(R.string.mobile_settings_country)).needsRestart());

        rows.add(interfaceSize(context, MainUIData.instance(context)));

        rows.add(SettingsRow.toggle(context.getString(R.string.mobile_settings_voice_search),
                context.getString(R.string.mobile_settings_voice_search_summary),
                searchData::isInstantVoiceSearchEnabled, searchData::setInstantVoiceSearchEnabled));

        rows.add(SettingsRow.toggle(context.getString(R.string.mobile_settings_24_hour),
                context.getString(R.string.mobile_settings_24_hour_summary),
                generalData::is24HourLocaleEnabled, generalData::set24HourLocaleEnabled).needsRestart());

        // MEETUBE(counts): K and M by default; lakh and crore, as YouTube writes them for India, here.
        rows.add(SettingsRow.toggle(context.getString(R.string.mobile_settings_indian_counts),
                context.getString(R.string.mobile_settings_indian_counts_summary),
                () -> CountStyle.isIndian(context), on -> CountStyle.setIndian(context, on)).needsRestart());

        // MEETUBE(performance): every screen at the display's top refresh rate.
        rows.add(SettingsRow.header(context.getString(R.string.mobile_settings_performance)));
        rows.add(SettingsRow.toggle(context.getString(R.string.mobile_settings_high_refresh),
                context.getString(R.string.mobile_settings_high_refresh_summary,
                        com.newtube.mobile.ui.common.HighRefresh.topRate(context)),
                () -> com.newtube.mobile.ui.common.HighRefresh.isEnabled(context), on -> {
                    com.newtube.mobile.ui.common.HighRefresh.setEnabled(context, on);
                    if (context instanceof android.app.Activity) {
                        com.newtube.mobile.ui.common.HighRefresh.apply((android.app.Activity) context);
                    }
                }));

        return new SettingsPages.Page(context.getString(R.string.mobile_settings_general), rows);
    }

    // ---------------------------------------------------------------------------------------------
    // Customization: how the app looks and what it shows where
    // ---------------------------------------------------------------------------------------------

    /**
     * MEETUBE(customize): five pages by topic, so a setting is where its name says (it was one
     * page of 40 rows). The pickers are tiles, a picture per option, and every switch has a
     * picture of what it turns on (Tiles).
     */
    static SettingsPages.Page customize(Context context) {
        List<SettingsRow> rows = new ArrayList<>();
        rows.add(SettingsRow.page(context.getString(R.string.mobile_settings_customize_theme),
                () -> context.getString(R.string.mobile_settings_customize_theme_summary), SettingsPages.CUSTOMIZE_THEME));
        rows.add(SettingsRow.page(context.getString(R.string.mobile_settings_customize_lists),
                () -> context.getString(R.string.mobile_settings_customize_lists_summary), SettingsPages.CUSTOMIZE_LISTS));
        rows.add(SettingsRow.page(context.getString(R.string.mobile_settings_customize_player),
                () -> context.getString(R.string.mobile_settings_customize_player_summary), SettingsPages.CUSTOMIZE_PLAYER));
        rows.add(SettingsRow.page(context.getString(R.string.mobile_settings_customize_bars),
                () -> context.getString(R.string.mobile_settings_customize_bars_summary), SettingsPages.CUSTOMIZE_BARS));
        rows.add(SettingsRow.page(context.getString(R.string.mobile_settings_customize_effects),
                () -> context.getString(R.string.mobile_settings_customize_effects_summary), SettingsPages.CUSTOMIZE_EFFECTS));
        return new SettingsPages.Page(context.getString(R.string.mobile_settings_customize), rows);
    }

    /** Customize > Theme and colours: how the whole app looks. */
    static SettingsPages.Page customizeTheme(Context context) {
        List<SettingsRow> rows = new ArrayList<>();
        MainUIData mainUIData = MainUIData.instance(context);

        // One-tap mixable theme presets (YouTube Original, Glass, or hybrid mixes).
        rows.add(SettingsRow.<Integer>choice(context.getString(R.string.ytmod_theme_preset))
                .option(context.getString(R.string.ytmod_preset_youtube_original),
                        context.getString(R.string.ytmod_preset_youtube_original_desc),
                        com.newtube.mobile.ui.common.UiStylePrefs.PRESET_YOUTUBE_ORIGINAL)
                .option(context.getString(R.string.ytmod_preset_liquid_glass),
                        context.getString(R.string.ytmod_preset_liquid_glass_desc),
                        com.newtube.mobile.ui.common.UiStylePrefs.PRESET_LIQUID_GLASS)
                .option(context.getString(R.string.ytmod_preset_youtube_glass_mix),
                        context.getString(R.string.ytmod_preset_youtube_glass_mix_desc),
                        com.newtube.mobile.ui.common.UiStylePrefs.PRESET_YOUTUBE_GLASS_MIX)
                .option(context.getString(R.string.ytmod_preset_glass_youtube_dock),
                        context.getString(R.string.ytmod_preset_glass_youtube_dock_desc),
                        com.newtube.mobile.ui.common.UiStylePrefs.PRESET_GLASS_YOUTUBE_DOCK)
                .option(context.getString(R.string.ytmod_preset_amoled_stealth),
                        context.getString(R.string.ytmod_preset_amoled_stealth_desc),
                        com.newtube.mobile.ui.common.UiStylePrefs.PRESET_AMOLED_STEALTH)
                .option(context.getString(R.string.ytmod_preset_custom),
                        context.getString(R.string.ytmod_preset_custom_desc),
                        com.newtube.mobile.ui.common.UiStylePrefs.PRESET_CUSTOM)
                .bind(() -> com.newtube.mobile.ui.common.UiStylePrefs.preset(context), preset -> {
                    if (preset != com.newtube.mobile.ui.common.UiStylePrefs.PRESET_CUSTOM) {
                        com.newtube.mobile.ui.common.UiStylePrefs.applyPreset(context, preset);
                        if (context instanceof android.app.Activity) {
                            ((android.app.Activity) context).recreate();
                        }
                    }
                }));

        // MEETUBE(youtube mode): square video cards and the bottom bar docked flat, frosted.
        rows.add(Tiles.toggle(SettingsRow.toggle(context.getString(R.string.mobile_settings_youtube_mode),
                context.getString(R.string.mobile_settings_youtube_mode_summary),
                () -> com.newtube.mobile.ui.common.YouTubeMode.rawIsOn(context),
                on -> com.newtube.mobile.ui.common.YouTubeMode.setOn(context, on)), Tiles.YOUTUBE_MODE));

        rows.add(Tiles.of(SettingsRow.<Integer>choice(context.getString(R.string.mobile_theme))
                .option(context.getString(R.string.mobile_theme_system), ThemeMode.SYSTEM)
                .option(context.getString(R.string.mobile_theme_light), ThemeMode.LIGHT)
                .option(context.getString(R.string.mobile_theme_dark), ThemeMode.DARK)
                .bind(ThemeMode::get, mode -> ThemeMode.set(context, mode)),
                132, Tiles.THEME_SYSTEM, Tiles.THEME_LIGHT, Tiles.THEME_DARK));

        // Dark mode background surface tone (mixable with any accent or layout).
        rows.add(SettingsRow.<Integer>choice(context.getString(R.string.ytmod_dark_surface))
                .option(context.getString(R.string.ytmod_surface_youtube),
                        context.getString(R.string.ytmod_surface_youtube_desc),
                        com.newtube.mobile.ui.common.UiStylePrefs.SURFACE_YOUTUBE_DARK)
                .option(context.getString(R.string.ytmod_surface_oled),
                        context.getString(R.string.ytmod_surface_oled_desc),
                        com.newtube.mobile.ui.common.UiStylePrefs.SURFACE_OLED)
                .option(context.getString(R.string.ytmod_surface_slate),
                        context.getString(R.string.ytmod_surface_slate_desc),
                        com.newtube.mobile.ui.common.UiStylePrefs.SURFACE_SLATE)
                .option(context.getString(R.string.ytmod_surface_midnight),
                        context.getString(R.string.ytmod_surface_midnight_desc),
                        com.newtube.mobile.ui.common.UiStylePrefs.SURFACE_MIDNIGHT)
                .option(context.getString(R.string.ytmod_surface_plum),
                        context.getString(R.string.ytmod_surface_plum_desc),
                        com.newtube.mobile.ui.common.UiStylePrefs.SURFACE_PLUM)
                .bind(() -> com.newtube.mobile.ui.common.UiStylePrefs.darkSurface(context), surface -> {
                    com.newtube.mobile.ui.common.UiStylePrefs.setDarkSurface(context, surface);
                    if (context instanceof android.app.Activity) {
                        ((android.app.Activity) context).recreate();
                    }
                }));

        // MEETUBE(accent): the accent colour palette, and the Player and Shorts progress lines, in one sheet.
        rows.add(SettingsRow.action(0, context.getString(R.string.mobile_settings_progress_color),
                () -> ProgressColorSheet.summary(context), ProgressColorSheet::show));

        // MEETUBE(app icon): the launcher may take a few seconds to redraw it.
        rows.add(Tiles.ofFirst(SettingsRow.<String>choice(context.getString(R.string.mobile_settings_app_icon))
                .option(context.getString(R.string.mobile_app_icon_default), R.mipmap.app_icon,
                        com.newtube.mobile.ui.common.AppIcon.DEFAULT)
                .option(context.getString(R.string.mobile_app_icon_classic), R.mipmap.app_icon_classic,
                        com.newtube.mobile.ui.common.AppIcon.CLASSIC)
                .option(context.getString(R.string.mobile_app_icon_fantasy), R.mipmap.app_icon_fantasy,
                        com.newtube.mobile.ui.common.AppIcon.FANTASY)
                .option(context.getString(R.string.mobile_app_icon_glass_heart), R.mipmap.app_icon_glass_heart,
                        com.newtube.mobile.ui.common.AppIcon.GLASS_HEART)
                .option(context.getString(R.string.mobile_app_icon_ruby), R.mipmap.app_icon_ruby, AppIcon.RUBY)
                .option(context.getString(R.string.mobile_app_icon_play), R.mipmap.app_icon_play, AppIcon.PLAY)
                .option(context.getString(R.string.mobile_app_icon_play_dark), R.mipmap.app_icon_play_dark, AppIcon.PLAY_DARK)
                .option(context.getString(R.string.mobile_app_icon_blaze), R.mipmap.app_icon_blaze, AppIcon.BLAZE)
                .option(context.getString(R.string.mobile_app_icon_red_crt), R.mipmap.app_icon_red_crt, AppIcon.RED_CRT)
                .option(context.getString(R.string.mobile_app_icon_chrome), R.mipmap.app_icon_chrome, AppIcon.CHROME)
                .option(context.getString(R.string.mobile_app_icon_pixel_play), R.mipmap.app_icon_pixel_play, AppIcon.PIXEL_PLAY)
                .option(context.getString(R.string.mobile_app_icon_starry_night), R.mipmap.app_icon_starry_night,
                        AppIcon.STARRY_NIGHT)
                .option(context.getString(R.string.mobile_app_icon_gta_vi), R.mipmap.app_icon_gta_vi, AppIcon.VICE_CITY)
                .bind(() -> AppIcon.current(context), icon -> AppIcon.set(context, icon)),
                88, 8,
                Tiles.ICON, Tiles.ICON, Tiles.ICON, Tiles.ICON, Tiles.ICON, Tiles.ICON, Tiles.ICON, Tiles.ICON,
                Tiles.ICON, Tiles.ICON, Tiles.ICON, Tiles.ICON, Tiles.ICON));

        // MEETUBE(loader): every spinner in the app, from this list; each tile spins its own.
        rows.add(Tiles.of(SettingsRow.<String>choice(context.getString(R.string.mobile_settings_loader))
                .option(context.getString(R.string.mobile_loader_youtube), Loader.drawable(Loader.YOUTUBE), Loader.YOUTUBE)
                .option(context.getString(R.string.mobile_loader_neon), Loader.drawable(Loader.NEON), Loader.NEON)
                .option(context.getString(R.string.mobile_loader_frosted), Loader.drawable(Loader.FROSTED), Loader.FROSTED)
                .option(context.getString(R.string.mobile_loader_cookie), Loader.drawable(Loader.COOKIE), Loader.COOKIE)
                .option(context.getString(R.string.mobile_loader_frosted_cookie), Loader.drawable(Loader.FROSTED_COOKIE),
                        Loader.FROSTED_COOKIE)
                .option(context.getString(R.string.mobile_loader_liquid_ring), Loader.drawable(Loader.LIQUID_RING),
                        Loader.LIQUID_RING)
                .option(context.getString(R.string.mobile_loader_glass_orb), Loader.drawable(Loader.GLASS_ORB), Loader.GLASS_ORB)
                .option(context.getString(R.string.mobile_loader_morphing_blob), Loader.drawable(Loader.MORPHING_BLOB),
                        Loader.MORPHING_BLOB)
                .option(context.getString(R.string.mobile_loader_glass_orbit), Loader.drawable(Loader.GLASS_ORBIT),
                        Loader.GLASS_ORBIT)
                .bind(() -> Loader.current(context), loader -> Loader.set(context, loader)),
                80, Tiles.LOADER, Tiles.LOADER, Tiles.LOADER, Tiles.LOADER, Tiles.LOADER,
                Tiles.LOADER, Tiles.LOADER, Tiles.LOADER, Tiles.LOADER));

        // MEETUBE(font): every screen's text, MeeTube's and MeeTune's (AppFont; Android 8+).
        if (com.newtube.mobile.ui.common.AppFont.isSupported()) {
            rows.add(SettingsRow.<String>choice(context.getString(R.string.mobile_settings_font))
                    .option(context.getString(R.string.mobile_theme_system), com.newtube.mobile.ui.common.AppFont.SYSTEM)
                    .option("Google Sans", com.newtube.mobile.ui.common.AppFont.GOOGLE_SANS)
                    .option("Minecraft", com.newtube.mobile.ui.common.AppFont.MINECRAFT)
                    .option("Vazirmatn", com.newtube.mobile.ui.common.AppFont.VAZIRMATN)
                    .option(context.getString(R.string.mobile_settings_font_file),
                            customFontHint(context), com.newtube.mobile.ui.common.AppFont.CUSTOM)
                    .bind(() -> com.newtube.mobile.ui.common.AppFont.current(context),
                            font -> com.newtube.mobile.ui.common.AppFont.set(context, font))
                    .needsRestart());
        }

        rows.add(Tiles.slider(interfaceSize(context, mainUIData), mainUIData));

        // MEETUBE(card style): the glass cards Settings' groups and the You page's tiles sit on.
        rows.add(SettingsRow.<Integer>choice(context.getString(R.string.mobile_settings_card_style))
                .option(context.getString(R.string.mobile_card_style_plain), context.getString(R.string.mobile_card_style_plain_desc), com.newtube.mobile.ui.common.AccentCard.PLAIN)
                .option(context.getString(R.string.mobile_card_style_minimal),context.getString(R.string.mobile_card_style_minimal_desc), com.newtube.mobile.ui.common.AccentCard.MINIMAL)
                .option(context.getString(R.string.mobile_card_style_ember), context.getString(R.string.mobile_card_style_ember_desc), com.newtube.mobile.ui.common.AccentCard.CORNER_EMBER)
                .option(context.getString(R.string.mobile_card_style_frosted), context.getString(R.string.mobile_card_style_frosted_desc), com.newtube.mobile.ui.common.AccentCard.FROSTED_GLASS)
                .option(context.getString(R.string.mobile_card_style_mist), context.getString(R.string.mobile_card_style_mist_desc), com.newtube.mobile.ui.common.AccentCard.ACCENT_MIST)
                .option(context.getString(R.string.mobile_card_style_rim), context.getString(R.string.mobile_card_style_rim_desc), com.newtube.mobile.ui.common.AccentCard.LIT_RIM)
                .option(context.getString(R.string.mobile_card_style_dual), context.getString(R.string.mobile_card_style_dual_desc), com.newtube.mobile.ui.common.AccentCard.DUAL_LIGHT)
                .bind(() -> com.newtube.mobile.ui.common.AccentCard.style(context),
                        style -> com.newtube.mobile.ui.common.AccentCard.setStyle(context, style)));

        rows.add(widgetGlass(context));

        // MEETUBE(launch): the animation played as the app opens.
        rows.add(Tiles.of(SettingsRow.<Integer>choice(context.getString(R.string.mobile_settings_launch_animation))
                .option(context.getString(R.string.mobile_launch_youtube_original), context.getString(R.string.mobile_launch_youtube_original_desc), R.drawable.avd_splash_youtube, com.newtube.mobile.ui.common.LaunchSplash.YOUTUBE_ORIGINAL)
                .option(context.getString(R.string.mobile_launch_glass_tile), context.getString(R.string.mobile_launch_glass_tile_desc), R.drawable.avd_splash_glass, com.newtube.mobile.ui.common.LaunchSplash.GLASS_TILE)
                .option(context.getString(R.string.mobile_launch_glass_shadow), context.getString(R.string.mobile_launch_glass_shadow_desc), R.drawable.avd_splash_shadow, com.newtube.mobile.ui.common.LaunchSplash.GLASS_SHADOW)
                .option(context.getString(R.string.mobile_launch_trace), context.getString(R.string.mobile_launch_trace_desc), R.drawable.avd_splash_trace, com.newtube.mobile.ui.common.LaunchSplash.TRACE)
                .option(context.getString(R.string.mobile_launch_pill), context.getString(R.string.mobile_launch_pill_desc), R.drawable.avd_splash_pill, com.newtube.mobile.ui.common.LaunchSplash.PILL)
                .option(context.getString(R.string.mobile_launch_ripple), context.getString(R.string.mobile_launch_ripple_desc), R.drawable.avd_splash_ripple, com.newtube.mobile.ui.common.LaunchSplash.RIPPLE)
                .option(context.getString(R.string.mobile_launch_off), context.getString(R.string.mobile_launch_off_desc), R.drawable.ic_nav_home_outline, com.newtube.mobile.ui.common.LaunchSplash.OFF)
                .bind(() -> com.newtube.mobile.ui.common.LaunchSplash.style(context),
                        style -> com.newtube.mobile.ui.common.LaunchSplash.setStyle(context, style)),
                96, Tiles.SPLASH, Tiles.SPLASH, Tiles.SPLASH, Tiles.SPLASH, Tiles.SPLASH, Tiles.SPLASH, Tiles.SPLASH));

        // MEETUBE(rgb glow): the light in the You page's top left, accent / RGB / solid AMOLED.
        rows.add(Tiles.of(SettingsRow.<Integer>choice(context.getString(R.string.mobile_settings_you_glow))
                .option(context.getString(R.string.mobile_settings_tab_glow_accent),
                        context.getString(R.string.mobile_settings_you_glow_accent_desc),
                        com.newtube.mobile.ui.common.RgbGlow.MODE_ACCENT)
                .option(context.getString(R.string.mobile_settings_you_glow_rgb),
                        context.getString(R.string.mobile_settings_you_glow_rgb_desc),
                        com.newtube.mobile.ui.common.RgbGlow.MODE_RGB)
                .option(context.getString(R.string.mobile_settings_you_glow_amoled),
                        context.getString(R.string.mobile_settings_you_glow_amoled_desc),
                        com.newtube.mobile.ui.common.RgbGlow.MODE_AMOLED)
                .bind(() -> com.newtube.mobile.ui.common.RgbGlow.mode(context),
                        mode -> com.newtube.mobile.ui.common.RgbGlow.setMode(context, mode)),
                88, Tiles.YOU_GLOW_ACCENT, Tiles.YOU_GLOW_RGB, Tiles.YOU_GLOW_AMOLED));

        return new SettingsPages.Page(context.getString(R.string.mobile_settings_customize_theme), rows);
    }

    /** MEETUBE(widget): how see-through the home screen widgets are, 0% clear to 100% solid. */
    private static SettingsRow widgetGlass(Context context) {
        String title = context.getString(R.string.mobile_settings_widget_glass);
        return SettingsRow.custom(title, (parent, page) -> {
            android.widget.LinearLayout root = Tiles.column(parent.getContext());
            android.widget.TextView summary = Tiles.heading(root, title);
            summary.setVisibility(android.view.View.VISIBLE);
            com.newtube.mobile.ui.common.GlassSlider slider = new com.newtube.mobile.ui.common.GlassSlider(parent.getContext());
            slider.setMax(100);
            slider.setProgress(com.newtube.mobile.ui.common.WidgetGlass.opacity(context));
            slider.setContentDescription(title);
            // The real Quick actions widget on a wallpaper-like backdrop, its glass following the slider.
            Context ui = parent.getContext();
            float dp = ui.getResources().getDisplayMetrics().density;
            android.widget.FrameLayout preview = new android.widget.FrameLayout(ui);
            android.graphics.drawable.GradientDrawable wallpaper = new android.graphics.drawable.GradientDrawable(
                    android.graphics.drawable.GradientDrawable.Orientation.TL_BR,
                    new int[] {0xFF0B2A5B, 0xFF2F6FB5, 0xFF8FC3E8, 0xFFE07A5F});
            wallpaper.setCornerRadius(20 * dp);
            preview.setBackground(wallpaper);
            preview.setClipToOutline(true);
            int pad = Math.round(14 * dp);
            preview.setPadding(pad, pad, pad, pad);
            android.view.View widget = android.view.LayoutInflater.from(ui).inflate(R.layout.widget_quick_actions, preview, false);
            ((android.widget.ImageView) widget.findViewById(R.id.widget_logo))
                    .setImageResource(com.newtube.mobile.ui.common.AppIcon.mark(context));
            android.widget.ImageView glass = widget.findViewById(R.id.widget_glass);
            preview.addView(widget, new android.widget.FrameLayout.LayoutParams(
                    android.view.ViewGroup.LayoutParams.MATCH_PARENT, Math.round(140 * dp)));
            android.widget.LinearLayout.LayoutParams previewParams = new android.widget.LinearLayout.LayoutParams(
                    android.view.ViewGroup.LayoutParams.MATCH_PARENT, android.view.ViewGroup.LayoutParams.WRAP_CONTENT);
            previewParams.topMargin = Math.round(8 * dp);
            previewParams.bottomMargin = Math.round(4 * dp);
            root.addView(preview, previewParams);
            root.addView(slider, new android.widget.LinearLayout.LayoutParams(
                    android.view.ViewGroup.LayoutParams.MATCH_PARENT, android.view.ViewGroup.LayoutParams.WRAP_CONTENT));
            glass.setImageAlpha(Math.round(slider.getProgress() * 2.55f));
            // Shown as transparency: 100% opacity reads 0%.
            Runnable show = () -> summary.setText(String.format(Locale.US, "%d%%", 100 - slider.getProgress()));
            show.run();
            slider.setOnSeekBarChangeListener(new android.widget.SeekBar.OnSeekBarChangeListener() {
                @Override
                public void onProgressChanged(android.widget.SeekBar s, int progress, boolean fromUser) {
                    if (fromUser) {
                        if (progress % 5 == 0) com.newtube.mobile.ui.common.Haptics.tick(s);
                        show.run();
                        glass.setImageAlpha(Math.round(progress * 2.55f));
                    }
                }

                @Override
                public void onStartTrackingTouch(android.widget.SeekBar s) {
                }

                @Override
                public void onStopTrackingTouch(android.widget.SeekBar s) {
                    com.newtube.mobile.ui.common.WidgetGlass.setOpacity(context, s.getProgress());
                }
            });
            return root;
        });
    }

    /** Customize > Home and video lists: how Home and every list of videos is laid out. */
    static SettingsPages.Page customizeLists(Context context) {
        List<SettingsRow> rows = new ArrayList<>();
        MainUIData mainUIData = MainUIData.instance(context);

        // Mixable video card corner style (works independently from bottom nav bar).
        rows.add(SettingsRow.<Integer>choice(context.getString(R.string.ytmod_card_corners))
                .option(context.getString(R.string.ytmod_follow_theme),
                        context.getString(R.string.ytmod_follow_theme_desc),
                        com.newtube.mobile.ui.common.UiStylePrefs.CORNERS_FOLLOW)
                .option(context.getString(R.string.ytmod_corners_sharp),
                        context.getString(R.string.ytmod_corners_sharp_desc),
                        com.newtube.mobile.ui.common.UiStylePrefs.CORNERS_SHARP)
                .option(context.getString(R.string.ytmod_corners_subtle),
                        context.getString(R.string.ytmod_corners_subtle_desc),
                        com.newtube.mobile.ui.common.UiStylePrefs.CORNERS_SUBTLE)
                .option(context.getString(R.string.ytmod_corners_rounded),
                        context.getString(R.string.ytmod_corners_rounded_desc),
                        com.newtube.mobile.ui.common.UiStylePrefs.CORNERS_ROUNDED)
                .option(context.getString(R.string.ytmod_corners_extra),
                        context.getString(R.string.ytmod_corners_extra_desc),
                        com.newtube.mobile.ui.common.UiStylePrefs.CORNERS_EXTRA)
                .bind(() -> com.newtube.mobile.ui.common.UiStylePrefs.cardCorners(context),
                        corners -> com.newtube.mobile.ui.common.UiStylePrefs.setCardCorners(context, corners)));

        rows.add(SettingsRow.<Integer>choice(context.getString(R.string.ytmod_title_max_lines))
                .option(context.getString(R.string.ytmod_title_lines_1),
                        context.getString(R.string.ytmod_title_lines_1_desc), 1)
                .option(context.getString(R.string.ytmod_title_lines_2),
                        context.getString(R.string.ytmod_title_lines_2_desc), 2)
                .option(context.getString(R.string.ytmod_title_lines_3),
                        context.getString(R.string.ytmod_title_lines_3_desc), 3)
                .bind(() -> com.newtube.mobile.ui.common.UiStylePrefs.titleMaxLines(context),
                        lines -> com.newtube.mobile.ui.common.UiStylePrefs.setTitleMaxLines(context, lines)));

        rows.add(SettingsRow.toggle(context.getString(R.string.ytmod_compact_card_spacing),
                context.getString(R.string.ytmod_compact_card_spacing_desc),
                () -> com.newtube.mobile.ui.common.UiStylePrefs.compactCardSpacing(context),
                on -> com.newtube.mobile.ui.common.UiStylePrefs.setCompactCardSpacing(context, on)));

        rows.add(SettingsRow.toggle(context.getString(R.string.ytmod_hide_card_avatars),
                context.getString(R.string.ytmod_hide_card_avatars_desc),
                () -> com.newtube.mobile.ui.common.UiStylePrefs.hideCardAvatars(context),
                on -> com.newtube.mobile.ui.common.UiStylePrefs.setHideCardAvatars(context, on)));

        rows.add(SettingsRow.toggle(context.getString(R.string.ytmod_hide_duration_badges),
                context.getString(R.string.ytmod_hide_duration_badges_desc),
                () -> com.newtube.mobile.ui.common.UiStylePrefs.hideDurationBadges(context),
                on -> com.newtube.mobile.ui.common.UiStylePrefs.setHideDurationBadges(context, on)));

        // MEETUBE(home-rows, issue #4): Home as one feed, or as SmartTube's rows of shelves.
        rows.add(Tiles.of(SettingsRow.<Boolean>choice(context.getString(R.string.mobile_settings_home_layout))
                .option(context.getString(R.string.mobile_settings_home_layout_feed),
                        context.getString(R.string.mobile_settings_home_layout_feed_desc), false)
                .option(context.getString(R.string.mobile_settings_home_layout_rows),
                        context.getString(R.string.mobile_settings_home_layout_rows_desc), true)
                .bind(() -> com.newtube.mobile.ui.browse.HomeLayout.isRows(context),
                        rowsOn -> com.newtube.mobile.ui.browse.HomeLayout.setRows(context, rowsOn)),
                132, Tiles.FEED, Tiles.SHELVES));

        // MEETUBE(issue #43): Home's Shorts rows as a sideways shelf, or left out as before.
        rows.add(Tiles.toggle(SettingsRow.toggle(context.getString(R.string.mobile_settings_home_shorts),
                context.getString(R.string.mobile_settings_home_shorts_summary),
                () -> com.newtube.mobile.ui.browse.HomeLayout.isShortsShelf(context),
                on -> com.newtube.mobile.ui.browse.HomeLayout.setShortsShelf(context, on)), Tiles.FX_SHORTS));

        rows.add(Tiles.of(SettingsRow.<Integer>choice(context.getString(R.string.mobile_settings_thumbnails))
                .option(context.getString(R.string.mobile_settings_thumbnails_default_short),
                        context.getString(R.string.mobile_settings_thumbnails_default), ClickbaitRemover.THUMB_QUALITY_DEFAULT)
                .option(context.getString(R.string.mobile_settings_thumbnails_start_short),
                        context.getString(R.string.mobile_settings_thumbnails_start), ClickbaitRemover.THUMB_QUALITY_START)
                .option(context.getString(R.string.mobile_settings_thumbnails_middle_short),
                        context.getString(R.string.mobile_settings_thumbnails_middle), ClickbaitRemover.THUMB_QUALITY_MIDDLE)
                .option(context.getString(R.string.mobile_settings_thumbnails_end_short),
                        context.getString(R.string.mobile_settings_thumbnails_end), ClickbaitRemover.THUMB_QUALITY_END)
                .bind(mainUIData::getThumbQuality, mainUIData::setThumbQuality),
                64, Tiles.THUMB_DEFAULT, Tiles.THUMB_START, Tiles.THUMB_MIDDLE, Tiles.THUMB_END));

        rows.add(Tiles.of(SettingsRow.<Integer>choice(context.getString(R.string.mobile_settings_playlists_style))
                .option(context.getString(R.string.mobile_settings_playlists_style_grid_short),
                        context.getString(R.string.mobile_settings_playlists_style_grid), MainUIData.PLAYLISTS_STYLE_GRID)
                .option(context.getString(R.string.mobile_settings_playlists_style_rows_short),
                        context.getString(R.string.mobile_settings_playlists_style_rows), MainUIData.PLAYLISTS_STYLE_ROWS)
                .bind(mainUIData::getPlaylistsStyle, style -> {
                    mainUIData.setPlaylistsStyle(style);
                    BrowsePresenter.instance(context).updatePlaylistsStyle();
                }),
                132, Tiles.GRID, Tiles.LIST));

        // MEETUBE(list layout, issue #82): feeds, channels, playlists and search as cards or as rows;
        // issue #92: then a page at a time, each following this one until set.
        rows.add(Tiles.of(SettingsRow.<Boolean>choice(context.getString(R.string.mobile_settings_video_layout_all))
                .option(context.getString(R.string.mobile_settings_video_layout_cards),
                        context.getString(R.string.mobile_settings_video_layout_cards_desc), false)
                .option(context.getString(R.string.mobile_settings_video_layout_list),
                        context.getString(R.string.mobile_settings_video_layout_list_desc), true)
                .bind(() -> com.newtube.mobile.ui.browse.HomeLayout.isVideoList(context),
                        list -> com.newtube.mobile.ui.browse.HomeLayout.setVideoList(context, list)),
                132, Tiles.FEED, Tiles.LIST));
        videoLayoutPerPage(context, rows); // issue #92

        return new SettingsPages.Page(context.getString(R.string.mobile_settings_customize_lists), rows);
    }

    /** Issue #92: Cards or List for one page, or the same as All pages. */
    private static void videoLayoutPerPage(Context context, List<SettingsRow> rows) {
        String[] pages = {HomeLayout.PAGE_HOME, HomeLayout.PAGE_SUBSCRIPTIONS, HomeLayout.PAGE_LIBRARY,
                HomeLayout.PAGE_PLAYLISTS, HomeLayout.PAGE_CHANNELS, HomeLayout.PAGE_SEARCH, HomeLayout.PAGE_UP_NEXT};
        int[] titles = {R.string.mobile_settings_video_layout_home, R.string.mobile_settings_video_layout_subscriptions,
                R.string.mobile_settings_video_layout_library, R.string.mobile_settings_video_layout_playlists,
                R.string.mobile_settings_video_layout_channels, R.string.mobile_settings_video_layout_search,
                R.string.mobile_settings_video_layout_up_next};
        for (int i = 0; i < pages.length; i++) {
            String page = pages[i];
            rows.add(SettingsRow.<Integer>choice(context.getString(titles[i]))
                    .option(context.getString(R.string.mobile_settings_video_layout_follow), HomeLayout.FOLLOW)
                    .option(context.getString(R.string.mobile_settings_video_layout_cards), HomeLayout.CARDS)
                    .option(context.getString(R.string.mobile_settings_video_layout_list), HomeLayout.LIST)
                    .bind(() -> HomeLayout.videoLayout(context, page), layout -> HomeLayout.setVideoLayout(context, page, layout)));
        }
    }

    /** Customize > Watch page and player. */
    static SettingsPages.Page customizePlayer(Context context) {
        List<SettingsRow> rows = new ArrayList<>();

        // Quick entry to GPU Video Filters (Sharpen, Clarity, Warmth, Color Grading)
        rows.add(SettingsRow.action(R.drawable.ic_player_brightness_high,
                context.getString(R.string.mobile_player_video_filters),
                () -> VideoFilterEngine.summary(context), VideoFilterSheet::show));

        rows.add(SettingsRow.toggle(context.getString(R.string.ytmod_codec_on_pill),
                context.getString(R.string.ytmod_codec_on_pill_desc),
                () -> com.newtube.mobile.ui.common.UiStylePrefs.showCodecOnQualityPill(context),
                on -> com.newtube.mobile.ui.common.UiStylePrefs.setShowCodecOnQualityPill(context, on)));

        rows.add(SettingsRow.<Integer>choice(context.getString(R.string.ytmod_ambient_strength))
                .option(context.getString(R.string.ytmod_ambient_off),
                        context.getString(R.string.ytmod_ambient_off_desc),
                        com.newtube.mobile.ui.common.UiStylePrefs.AMBIENT_OFF)
                .option(context.getString(R.string.ytmod_ambient_subtle),
                        context.getString(R.string.ytmod_ambient_subtle_desc),
                        com.newtube.mobile.ui.common.UiStylePrefs.AMBIENT_SUBTLE)
                .option(context.getString(R.string.ytmod_ambient_normal),
                        context.getString(R.string.ytmod_ambient_normal_desc),
                        com.newtube.mobile.ui.common.UiStylePrefs.AMBIENT_NORMAL)
                .option(context.getString(R.string.ytmod_ambient_vibrant),
                        context.getString(R.string.ytmod_ambient_vibrant_desc),
                        com.newtube.mobile.ui.common.UiStylePrefs.AMBIENT_VIBRANT)
                .bind(() -> com.newtube.mobile.ui.common.UiStylePrefs.ambientStrength(context),
                        v -> com.newtube.mobile.ui.common.UiStylePrefs.setAmbientStrength(context, v)));

        com.liskovsoft.smartyoutubetv2.common.prefs.PlayerData playerData =
                com.liskovsoft.smartyoutubetv2.common.prefs.PlayerData.instance(context);
        rows.add(SettingsRow.<Integer>choice(context.getString(R.string.ytmod_default_zoom))
                .option(context.getString(R.string.ytmod_zoom_fit),
                        context.getString(R.string.ytmod_zoom_fit_desc),
                        com.liskovsoft.smartyoutubetv2.common.app.models.playback.manager.PlayerConstants.RESIZE_MODE_DEFAULT)
                .option(context.getString(R.string.ytmod_zoom_fill),
                        context.getString(R.string.ytmod_zoom_fill_desc),
                        com.liskovsoft.smartyoutubetv2.common.app.models.playback.manager.PlayerConstants.RESIZE_MODE_FIT_BOTH)
                .option(context.getString(R.string.ytmod_zoom_stretch),
                        context.getString(R.string.ytmod_zoom_stretch_desc),
                        com.liskovsoft.smartyoutubetv2.common.app.models.playback.manager.PlayerConstants.RESIZE_MODE_STRETCH)
                .bind(playerData::getResizeMode, playerData::setResizeMode));

        // MEETUBE(watch-look): the watch page compact (default) or as it was, and the player's buttons.
        rows.add(Tiles.of(SettingsRow.<Boolean>choice(context.getString(R.string.mobile_settings_watch_style))
                .option(context.getString(R.string.mobile_settings_watch_style_compact),
                        context.getString(R.string.mobile_settings_watch_style_compact_desc), false)
                .option(context.getString(R.string.mobile_settings_watch_style_classic),
                        context.getString(R.string.mobile_settings_watch_style_classic_desc), true)
                .bind(() -> WatchLook.isClassic(context), classic -> WatchLook.setClassic(context, classic))
                .needsRestart(), 132, Tiles.WATCH_COMPACT, Tiles.WATCH_CLASSIC));
        rows.add(SettingsRow.page(context.getString(R.string.mobile_settings_player_buttons),
                () -> context.getString(R.string.mobile_settings_player_buttons_summary), SettingsPages.PLAYER_BUTTONS));

        // MEETUBE(glass, minimal buttons): the discs under the player's, Shorts' and the mini player's
        // buttons - see-through (default), a frost of the video, or none.
        rows.add(Tiles.of(SettingsRow.<Integer>choice(context.getString(R.string.mobile_settings_player_buttons_look))
                .option(context.getString(R.string.mobile_settings_player_buttons_see_through),
                        context.getString(R.string.mobile_settings_player_buttons_see_through_desc),
                        com.newtube.mobile.ui.common.Glass.BUTTONS_SEE_THROUGH)
                .option(context.getString(R.string.mobile_settings_player_buttons_frosted),
                        context.getString(R.string.mobile_settings_player_buttons_frosted_desc),
                        com.newtube.mobile.ui.common.Glass.BUTTONS_FROSTED)
                .option(context.getString(R.string.mobile_settings_player_buttons_minimal),
                        context.getString(R.string.mobile_settings_player_buttons_minimal_desc),
                        com.newtube.mobile.ui.common.Glass.BUTTONS_MINIMAL)
                .bind(() -> com.newtube.mobile.ui.common.Glass.playerButtons(context),
                        style -> com.newtube.mobile.ui.common.Glass.setPlayerButtons(context, style))
                .needsRestart(), 72, Tiles.BUTTONS_SEE_THROUGH, Tiles.FX_FROST, Tiles.BUTTONS_MINIMAL));

        // MEETUBE(issue #303): the landscape controls at the screen corners, over the black bars.
        rows.add(Tiles.toggle(SettingsRow.toggle(context.getString(R.string.mobile_settings_controls_corners),
                context.getString(R.string.mobile_settings_controls_corners_summary),
                () -> com.newtube.mobile.ui.playback.MobilePlaybackActivity.cornerControls(context),
                on -> com.newtube.mobile.ui.playback.MobilePlaybackActivity.setCornerControls(context, on)),
                Tiles.BUTTONS_SEE_THROUGH));

        // MEETUBE(seek thumb): the player seek bar's dot, or a picture the user picks.
        rows.add(Tiles.of(SettingsRow.<Integer>choice(context.getString(R.string.mobile_settings_seek_thumb))
                .option(context.getString(R.string.mobile_settings_seek_thumb_dot), null,
                        com.newtube.mobile.ui.playback.SeekThumb.DOT)
                .option(context.getString(R.string.mobile_settings_seek_thumb_picture),
                        context.getString(R.string.mobile_settings_seek_thumb_picture_desc),
                        com.newtube.mobile.ui.playback.SeekThumb.PICTURE)
                .bind(() -> com.newtube.mobile.ui.playback.SeekThumb.type(context),
                        v -> com.newtube.mobile.ui.playback.SeekThumb.setType(context, v)),
                72, Tiles.SEEK_DOT, Tiles.SEEK_PICTURE));

        // MEETUBE(issue #200): the seek bar's line on the video's bottom edge while the controls hide.
        rows.add(Tiles.toggle(SettingsRow.toggle(context.getString(R.string.mobile_settings_seek_line),
                context.getString(R.string.mobile_settings_seek_line_summary),
                () -> com.newtube.mobile.ui.playback.PlayerTimeBar.isLineOn(context),
                on -> com.newtube.mobile.ui.playback.PlayerTimeBar.setLineOn(context, on)), Tiles.FX_SEEK_LINE));

        // MEETUBE(most replayed): YouTube's graph of the most watched parts, over the dragged seek bar.
        rows.add(Tiles.toggle(SettingsRow.toggle(context.getString(R.string.mobile_settings_most_replayed),
                context.getString(R.string.mobile_settings_most_replayed_summary),
                () -> com.newtube.mobile.ui.playback.MostReplayed.isOn(context),
                on -> com.newtube.mobile.ui.playback.MostReplayed.setOn(context, on)), Tiles.FX_HEATMAP));

        // MEETUBE(seek pill): off brings back the original double-tap ripple.
        rows.add(Tiles.toggle(SettingsRow.toggle(context.getString(R.string.mobile_settings_seek_pill),
                context.getString(R.string.mobile_settings_seek_pill_summary),
                () -> com.newtube.mobile.ui.common.SeekStyle.isPill(context),
                on -> com.newtube.mobile.ui.common.SeekStyle.setPill(context, on)), Tiles.FX_SEEK_PILL));

        // MEETUBE(issue #188): the floating mini player's type (a pinch on the Default card sizes it).
        rows.add(Tiles.of(SettingsRow.<Integer>choice(context.getString(R.string.mobile_settings_mini_type))
                .option(context.getString(R.string.mobile_settings_mini_type_default),
                        context.getString(R.string.mobile_settings_mini_type_default_desc),
                        com.newtube.mobile.ui.playback.MiniSize.DEFAULT)
                .option(context.getString(R.string.mobile_settings_mini_type_minimal), null,
                        com.newtube.mobile.ui.playback.MiniSize.MINIMAL)
                .option(context.getString(R.string.mobile_settings_mini_type_minimal2), null,
                        com.newtube.mobile.ui.playback.MiniSize.MINIMAL2)
                .option(context.getString(R.string.mobile_settings_mini_type_disabled),
                        context.getString(R.string.mobile_settings_mini_type_disabled_desc),
                        com.newtube.mobile.ui.playback.MiniSize.DISABLED)
                .bind(() -> com.newtube.mobile.ui.playback.MiniSize.type(context),
                        v -> com.newtube.mobile.ui.playback.MiniSize.setType(context, v)),
                72, Tiles.MINI_DEFAULT, Tiles.MINI_MINIMAL, Tiles.MINI_MINIMAL2, Tiles.MINI_OFF));

        return new SettingsPages.Page(context.getString(R.string.mobile_settings_customize_player), rows);
    }

    /** Customize > Tabs and bars: the bottom tabs, the top bar and the menus. */
    static SettingsPages.Page customizeBars(Context context) {
        List<SettingsRow> rows = new ArrayList<>();

        // Mixable navigation bar, top bar, and topic chips styles (independent from cards and colors).
        rows.add(SettingsRow.<Integer>choice(context.getString(R.string.ytmod_nav_bar_style))
                .option(context.getString(R.string.ytmod_follow_theme),
                        context.getString(R.string.ytmod_follow_theme_desc),
                        com.newtube.mobile.ui.common.UiStylePrefs.NAV_FOLLOW)
                .option(context.getString(R.string.ytmod_nav_glass),
                        context.getString(R.string.ytmod_nav_glass_desc),
                        com.newtube.mobile.ui.common.UiStylePrefs.NAV_GLASS)
                .option(context.getString(R.string.ytmod_nav_docked),
                        context.getString(R.string.ytmod_nav_docked_desc),
                        com.newtube.mobile.ui.common.UiStylePrefs.NAV_DOCKED)
                .option(context.getString(R.string.ytmod_nav_compact),
                        context.getString(R.string.ytmod_nav_compact_desc),
                        com.newtube.mobile.ui.common.UiStylePrefs.NAV_COMPACT)
                .bind(() -> com.newtube.mobile.ui.common.UiStylePrefs.navBarStyle(context),
                        style -> com.newtube.mobile.ui.common.UiStylePrefs.setNavBarStyle(context, style)));

        rows.add(SettingsRow.<Integer>choice(context.getString(R.string.ytmod_top_bar_style))
                .option(context.getString(R.string.ytmod_follow_theme),
                        context.getString(R.string.ytmod_follow_theme_desc),
                        com.newtube.mobile.ui.common.UiStylePrefs.TOP_FOLLOW)
                .option(context.getString(R.string.ytmod_top_glass),
                        context.getString(R.string.ytmod_top_glass_desc),
                        com.newtube.mobile.ui.common.UiStylePrefs.TOP_GLASS)
                .option(context.getString(R.string.ytmod_top_youtube),
                        context.getString(R.string.ytmod_top_youtube_desc),
                        com.newtube.mobile.ui.common.UiStylePrefs.TOP_YOUTUBE)
                .bind(() -> com.newtube.mobile.ui.common.UiStylePrefs.topBarStyle(context),
                        style -> com.newtube.mobile.ui.common.UiStylePrefs.setTopBarStyle(context, style)));

        rows.add(SettingsRow.<Integer>choice(context.getString(R.string.ytmod_chips_appearance))
                .option(context.getString(R.string.ytmod_follow_theme),
                        context.getString(R.string.ytmod_follow_theme_desc),
                        com.newtube.mobile.ui.common.UiStylePrefs.CHIPS_FOLLOW)
                .option(context.getString(R.string.ytmod_chips_glass),
                        context.getString(R.string.ytmod_chips_glass_desc),
                        com.newtube.mobile.ui.common.UiStylePrefs.CHIPS_GLASS)
                .option(context.getString(R.string.ytmod_chips_youtube_tabs),
                        context.getString(R.string.ytmod_chips_youtube_tabs_desc),
                        com.newtube.mobile.ui.common.UiStylePrefs.CHIPS_YOUTUBE_TABS)
                .bind(() -> com.newtube.mobile.ui.common.UiStylePrefs.chipTabsStyle(context),
                        style -> com.newtube.mobile.ui.common.UiStylePrefs.setChipTabsStyle(context, style)));

        rows.add(SettingsRow.toggle(context.getString(R.string.ytmod_compact_nav_bar),
                context.getString(R.string.ytmod_compact_nav_bar_desc),
                () -> com.newtube.mobile.ui.common.UiStylePrefs.compactNavBar(context),
                on -> com.newtube.mobile.ui.common.UiStylePrefs.setCompactNavBar(context, on)));

        // MEETUBE(home bar): the topic chips under Home's top bar. Its Cast and Notifications
        // buttons are in Tabs' top bar section (BarEditor, issue #326).
        rows.add(Tiles.toggle(SettingsRow.toggle(context.getString(R.string.mobile_settings_home_chips),
                context.getString(R.string.mobile_settings_home_chips_summary),
                () -> com.newtube.mobile.ui.common.HomeBar.chipsShown(context),
                on -> com.newtube.mobile.ui.common.HomeBar.setChipsShown(context, on)), Tiles.FX_TOP_BAR));

        rows.add(SettingsRow.<Integer>choice(context.getString(R.string.ytmod_home_chips_behavior))
                .option(context.getString(R.string.ytmod_chips_always),
                        context.getString(R.string.ytmod_chips_always_desc),
                        com.newtube.mobile.ui.common.UiStylePrefs.CHIPS_BEHAVIOR_ALWAYS)
                .option(context.getString(R.string.ytmod_chips_auto_show),
                        context.getString(R.string.ytmod_chips_auto_show_desc),
                        com.newtube.mobile.ui.common.UiStylePrefs.CHIPS_BEHAVIOR_AUTO_SHOW)
                .option(context.getString(R.string.ytmod_chips_arrow),
                        context.getString(R.string.ytmod_chips_arrow_desc),
                        com.newtube.mobile.ui.common.UiStylePrefs.CHIPS_BEHAVIOR_ARROW)
                .bind(() -> com.newtube.mobile.ui.common.UiStylePrefs.homeChipsBehavior(context),
                        mode -> com.newtube.mobile.ui.common.UiStylePrefs.setHomeChipsBehavior(context, mode)));

        // MEETUBE(fixed bars): the top bar and the nav bar stay put while a list scrolls.
        rows.add(Tiles.toggle(SettingsRow.toggle(context.getString(R.string.mobile_settings_fixed_top),
                context.getString(R.string.mobile_settings_fixed_top_summary),
                () -> com.newtube.mobile.ui.common.NavHider.isFixed(context, true),
                on -> com.newtube.mobile.ui.common.NavHider.setFixed(context, true, on)), Tiles.FX_TOP_BAR));
        rows.add(Tiles.toggle(SettingsRow.toggle(context.getString(R.string.mobile_settings_fixed_nav),
                context.getString(R.string.mobile_settings_fixed_nav_summary),
                () -> com.newtube.mobile.ui.common.NavHider.isFixed(context, false),
                on -> com.newtube.mobile.ui.common.NavHider.setFixed(context, false, on)), Tiles.FX_MOTION));

        // MEETUBE(glass segmented): Home's topic chips and the search filters.
        rows.add(Tiles.of(SettingsRow.<Integer>choice(context.getString(R.string.mobile_settings_chip_style))
                .option(context.getString(R.string.mobile_settings_chip_style_segment),
                        context.getString(R.string.mobile_settings_chip_style_segment_desc),
                        com.newtube.mobile.ui.common.Glass.CHIPS_SEGMENT)
                .option(context.getString(R.string.mobile_settings_chip_style_pills),
                        context.getString(R.string.mobile_settings_chip_style_pills_desc),
                        com.newtube.mobile.ui.common.Glass.CHIPS_PILLS)
                .bind(() -> com.newtube.mobile.ui.common.Glass.chipStyle(context),
                        style -> com.newtube.mobile.ui.common.Glass.setChipStyle(context, style)),
                56, Tiles.CHIPS_SEGMENT, Tiles.CHIPS_PILLS));

        // MEETUBE(nav lens): the tab switch's lens and wiggle; off by default on a low-end phone.
        rows.add(Tiles.toggle(SettingsRow.toggle(context.getString(R.string.mobile_settings_tab_motion),
                context.getString(R.string.mobile_settings_tab_motion_summary),
                () -> com.newtube.mobile.ui.common.NavLens.enabled(context),
                on -> com.newtube.mobile.ui.common.NavLens.setEnabled(context, on)), Tiles.FX_MOTION));

        // MEETUBE(nav bloom, issue #47): a glow behind the lit tab, with or without Liquid glass.
        // The plain glow is grey on a light page: named for what it shows there.
        boolean light = com.newtube.mobile.ui.common.ThemeMode.isLight(context);
        rows.add(Tiles.of(SettingsRow.<Integer>choice(context.getString(R.string.mobile_settings_tab_glow))
                .option(context.getString(light ? R.string.mobile_settings_tab_glow_grey : R.string.mobile_settings_tab_glow_white),
                        context.getString(light ? R.string.mobile_settings_tab_glow_grey_desc : R.string.mobile_settings_tab_glow_white_desc),
                        com.newtube.mobile.ui.browse.NavBloom.MODE_WHITE)
                .option(context.getString(R.string.mobile_settings_tab_glow_tabs),
                        context.getString(R.string.mobile_settings_tab_glow_tabs_desc), com.newtube.mobile.ui.browse.NavBloom.MODE_TABS)
                .option(context.getString(R.string.mobile_settings_tab_glow_accent),
                        context.getString(R.string.mobile_settings_tab_glow_accent_desc), com.newtube.mobile.ui.browse.NavBloom.MODE_ACCENT)
                .option(context.getString(R.string.mobile_settings_tab_glow_off), null, com.newtube.mobile.ui.browse.NavBloom.MODE_OFF)
                .bind(() -> com.newtube.mobile.ui.browse.NavBloom.mode(context), mode -> com.newtube.mobile.ui.browse.NavBloom.setMode(context, mode)),
                56, Tiles.GLOW_WHITE, Tiles.GLOW_TABS, Tiles.GLOW_ACCENT, Tiles.GLOW_OFF));

        rows.add(Tiles.toggle(SettingsRow.toggle(context.getString(R.string.mobile_settings_nav_labels),
                context.getString(R.string.mobile_settings_nav_labels_summary),
                () -> NavTabs.showLabels(context), on -> NavTabs.setShowLabels(context, on)), Tiles.FX_LABELS));

        rows.add(Tiles.toggle(SettingsRow.toggle(context.getString(R.string.mobile_settings_brand_name),
                context.getString(R.string.mobile_settings_brand_name_summary),
                () -> NavTabs.showBrandName(context), on -> NavTabs.setShowBrandName(context, on)), Tiles.FX_BRAND_NAME));

        // MEETUBE(app label): the brand pill's name, up to 10 characters.
        rows.add(SettingsRow.action(R.drawable.ic_menu_edit, context.getString(R.string.mobile_settings_brand_label),
                () -> com.newtube.mobile.ui.common.BrandLabel.summary(context, NavTabs.brandLabel(context)),
                page -> page.showDialog(com.newtube.mobile.ui.common.BrandLabel.ask(page.requireContext(),
                        NavTabs.brandLabel(context), context.getString(R.string.app_name), label -> {
                            NavTabs.setBrandLabel(context, label);
                            page.rebuild();
                        }))));

        // MEETUBE(issue #181): off by default - the top pills slide away with the bottom bar.
        rows.add(Tiles.toggle(SettingsRow.toggle(context.getString(R.string.mobile_settings_top_bar),
                context.getString(R.string.mobile_settings_top_bar_summary),
                () -> NavTabs.topBarAlwaysShown(context), on -> NavTabs.setTopBarAlwaysShown(context, on)), Tiles.FX_TOP_BAR));

        // MEETUBE(search fab): the corner Search floats to while a scroll has the bar slid away.
        rows.add(Tiles.of(SettingsRow.<Boolean>choice(context.getString(R.string.mobile_settings_search_fab))
                .option(context.getString(R.string.mobile_settings_search_fab_right), false)
                .option(context.getString(R.string.mobile_settings_search_fab_left), true)
                .bind(() -> NavTabs.searchFabLeft(context), left -> NavTabs.setSearchFabLeft(context, left)),
                132, Tiles.FAB_RIGHT, Tiles.FAB_LEFT));

        rows.add(SettingsRow.page(context.getString(R.string.mobile_settings_tabs),
                () -> context.getString(R.string.mobile_settings_tabs_summary), SettingsPages.FEEDS_TABS));
        rows.add(SettingsRow.page(context.getString(R.string.mobile_settings_video_menu),
                () -> context.getString(R.string.mobile_settings_video_menu_summary), SettingsPages.FEEDS_MENU));

        return new SettingsPages.Page(context.getString(R.string.mobile_settings_customize_bars), rows);
    }

    /** Customize > Effects: glass, glows, sounds and vibration. */
    static SettingsPages.Page customizeEffects(Context context) {
        List<SettingsRow> rows = new ArrayList<>();

        // Global toggle to disable all blur and glass transparency effects across the app.
        rows.add(SettingsRow.toggle(context.getString(R.string.ytmod_disable_global_blur),
                context.getString(R.string.ytmod_disable_global_blur_desc),
                () -> com.newtube.mobile.ui.common.UiStylePrefs.isGlobalBlurDisabled(context),
                disabled -> {
                    com.newtube.mobile.ui.common.UiStylePrefs.setGlobalBlurDisabled(context, disabled);
                    if (context instanceof android.app.Activity) {
                        ((android.app.Activity) context).recreate();
                    }
                }));

        // MEETUBE(glass): the lens shader runs every frame something scrolls under the glass.
        rows.add(Tiles.toggle(SettingsRow.toggle(context.getString(R.string.mobile_settings_liquid_glass),
                context.getString(R.string.mobile_settings_liquid_glass_summary),
                () -> com.newtube.mobile.ui.common.Glass.isLiquid(context),
                on -> com.newtube.mobile.ui.common.Glass.setLiquid(context, on)).needsRestart(), Tiles.FX_GLASS));

        rows.add(SettingsRow.<Integer>choice(context.getString(R.string.ytmod_glass_blur))
                .option(context.getString(R.string.ytmod_blur_off),
                        context.getString(R.string.ytmod_blur_off_desc),
                        com.newtube.mobile.ui.common.UiStylePrefs.BLUR_OFF)
                .option(context.getString(R.string.ytmod_blur_subtle),
                        context.getString(R.string.ytmod_blur_subtle_desc),
                        com.newtube.mobile.ui.common.UiStylePrefs.BLUR_SUBTLE)
                .option(context.getString(R.string.ytmod_blur_normal),
                        context.getString(R.string.ytmod_blur_normal_desc),
                        com.newtube.mobile.ui.common.UiStylePrefs.BLUR_NORMAL)
                .option(context.getString(R.string.ytmod_blur_heavy),
                        context.getString(R.string.ytmod_blur_heavy_desc),
                        com.newtube.mobile.ui.common.UiStylePrefs.BLUR_HEAVY)
                .bind(() -> com.newtube.mobile.ui.common.UiStylePrefs.glassBlurLevel(context),
                        v -> com.newtube.mobile.ui.common.UiStylePrefs.setGlassBlurLevel(context, v)));

        rows.add(SettingsRow.<Integer>choice(context.getString(R.string.ytmod_glass_tint))
                .option(context.getString(R.string.ytmod_tint_clear),
                        context.getString(R.string.ytmod_tint_clear_desc),
                        com.newtube.mobile.ui.common.UiStylePrefs.TINT_CLEAR)
                .option(context.getString(R.string.ytmod_tint_normal),
                        context.getString(R.string.ytmod_tint_normal_desc),
                        com.newtube.mobile.ui.common.UiStylePrefs.TINT_NORMAL)
                .option(context.getString(R.string.ytmod_tint_solid),
                        context.getString(R.string.ytmod_tint_solid_desc),
                        com.newtube.mobile.ui.common.UiStylePrefs.TINT_SOLID)
                .option(context.getString(R.string.ytmod_tint_none),
                        context.getString(R.string.ytmod_tint_none_desc),
                        com.newtube.mobile.ui.common.UiStylePrefs.TINT_NONE)
                .bind(() -> com.newtube.mobile.ui.common.UiStylePrefs.glassTintLevel(context),
                        v -> {
                            com.newtube.mobile.ui.common.UiStylePrefs.setGlassTintLevel(context, v);
                            if (context instanceof android.app.Activity) {
                                ((android.app.Activity) context).recreate();
                            }
                        }));

        rows.add(SettingsRow.<Integer>choice(context.getString(R.string.ytmod_anim_speed))
                .option(context.getString(R.string.ytmod_anim_off),
                        context.getString(R.string.ytmod_anim_off_desc),
                        com.newtube.mobile.ui.common.UiStylePrefs.ANIM_OFF)
                .option(context.getString(R.string.ytmod_anim_snappy),
                        context.getString(R.string.ytmod_anim_snappy_desc),
                        com.newtube.mobile.ui.common.UiStylePrefs.ANIM_SNAPPY)
                .option(context.getString(R.string.ytmod_anim_normal),
                        context.getString(R.string.ytmod_anim_normal_desc),
                        com.newtube.mobile.ui.common.UiStylePrefs.ANIM_NORMAL)
                .option(context.getString(R.string.ytmod_anim_smooth),
                        context.getString(R.string.ytmod_anim_smooth_desc),
                        com.newtube.mobile.ui.common.UiStylePrefs.ANIM_SMOOTH)
                .bind(() -> com.newtube.mobile.ui.common.UiStylePrefs.animationSpeed(context),
                        v -> com.newtube.mobile.ui.common.UiStylePrefs.setAnimationSpeed(context, v)));

        rows.add(SettingsRow.toggle(context.getString(R.string.ytmod_tilt_parallax),
                context.getString(R.string.ytmod_tilt_parallax_desc),
                () -> com.newtube.mobile.ui.common.UiStylePrefs.tiltParallaxEnabled(context),
                on -> com.newtube.mobile.ui.common.UiStylePrefs.setTiltParallaxEnabled(context, on)));

        // MEETUBE(progress glow): the light at the head of the seek bar and the cards' watched line.
        rows.add(Tiles.toggle(SettingsRow.toggle(context.getString(R.string.mobile_settings_progress_glow),
                context.getString(R.string.mobile_settings_progress_glow_summary),
                () -> com.newtube.mobile.ui.common.GlowProgressBar.enabled(context),
                on -> com.newtube.mobile.ui.common.GlowProgressBar.setEnabled(context, on)), Tiles.FX_PROGRESS));

        // MEETUBE(search glow): the screen's edges when Search opens, and the query while typing.
        rows.add(Tiles.toggle(SettingsRow.toggle(context.getString(R.string.mobile_settings_search_glow),
                context.getString(R.string.mobile_settings_search_glow_summary),
                () -> com.newtube.mobile.ui.search.SiriGlow.enabled(context),
                on -> com.newtube.mobile.ui.search.SiriGlow.setEnabled(context, on)), Tiles.FX_SEARCH));
        rows.add(Tiles.toggle(SettingsRow.toggle(context.getString(R.string.mobile_settings_typing_glow),
                context.getString(R.string.mobile_settings_typing_glow_summary),
                () -> com.newtube.mobile.ui.search.GlowEditText.enabled(context),
                on -> com.newtube.mobile.ui.search.GlowEditText.setEnabled(context, on)), Tiles.FX_TYPING));

        // MEETUBE(issue #132): the red watched line on thumbnails, which YouTube keeps sending even
        // with watch history paused.
        rows.add(Tiles.toggle(SettingsRow.toggle(context.getString(R.string.mobile_settings_watched_bar),
                context.getString(R.string.mobile_settings_watched_bar_summary),
                () -> WatchedBar.isShown(context), on -> WatchedBar.setShown(context, on)).needsRestart(), Tiles.FX_WATCHED));

        // MEETUBE(badge icons): the waves before "Mix" and the note before a music video's time.
        rows.add(Tiles.toggle(SettingsRow.toggle(context.getString(R.string.mobile_settings_badge_icons),
                context.getString(R.string.mobile_settings_badge_icons_summary),
                () -> com.newtube.mobile.ui.common.BadgeIcons.isShown(context),
                on -> com.newtube.mobile.ui.common.BadgeIcons.setShown(context, on)).needsRestart(), Tiles.FX_BADGES));

        // MEETUBE(issue #120): the pop when a pull-to-refresh lets go; off by default.
        rows.add(Tiles.toggle(SettingsRow.toggle(context.getString(R.string.mobile_settings_refresh_sound),
                context.getString(R.string.mobile_settings_refresh_sound_summary),
                () -> RefreshFeedback.isSoundOn(context), on -> RefreshFeedback.setSoundOn(context, on)), Tiles.FX_REFRESH));

        // MEETUBE(haptics): the app's vibration on taps, drags and holds; on by default.
        rows.add(Tiles.toggle(SettingsRow.toggle(context.getString(R.string.mobile_settings_haptics),
                context.getString(R.string.mobile_settings_haptics_summary),
                () -> com.newtube.mobile.ui.common.Haptics.isOn(context),
                on -> com.newtube.mobile.ui.common.Haptics.setOn(context, on)), Tiles.FX_REFRESH));

        return new SettingsPages.Page(context.getString(R.string.mobile_settings_customize_effects), rows);
    }

    /** MEETUBE(watch-look): which buttons the player shows (PlayerButton hides the rest). */
    static SettingsPages.Page playerButtons(Context context) {
        List<SettingsRow> rows = new ArrayList<>();
        rows.add(SettingsRow.note(context.getString(R.string.mobile_settings_player_buttons_note)));

        rows.add(SettingsRow.header(context.getString(R.string.mobile_settings_player_buttons_top)));
        playerButton(context, rows, R.string.mobile_player_audio_only, "mobile_player_audio");
        playerButton(context, rows, R.string.mobile_player_video_filters, "mobile_player_filter");
        playerButton(context, rows, R.string.mobile_player_filter_compare, "mobile_player_compare");
        playerButton(context, rows, R.string.mobile_cast_button, "mobile_player_cast");
        playerButton(context, rows, R.string.mobile_player_subtitles, "mobile_player_subtitles");

        rows.add(SettingsRow.header(context.getString(R.string.mobile_settings_player_buttons_center)));
        playerButton(context, rows, R.string.mobile_settings_player_prev_next, "mobile_player_previous", "mobile_player_next");

        // The speed and quality pills outside fullscreen too; on by default.
        rows.add(SettingsRow.header(context.getString(R.string.mobile_settings_player_buttons_inline)));
        playerButton(context, rows, R.string.mobile_settings_player_inline_pills, "mobile_player_pills_inline");

        rows.add(SettingsRow.header(context.getString(R.string.mobile_settings_player_buttons_fullscreen)));
        playerButton(context, rows, R.string.mobile_watch_like, "mobile_player_like");
        playerButton(context, rows, R.string.mobile_watch_dislike, "mobile_player_dislike");
        playerButton(context, rows, R.string.mobile_comments_entry, "mobile_player_comments");
        playerButton(context, rows, R.string.mobile_live_chat_entry, "mobile_player_chat");
        playerButton(context, rows, R.string.dialog_download, "mobile_player_download");
        playerButton(context, rows, R.string.mobile_watch_share, "mobile_player_share");
        playerButton(context, rows, R.string.mobile_ask, "mobile_player_ask");
        playerButton(context, rows, R.string.mobile_player_lock, "mobile_player_lock"); // issue #98
        playerButton(context, rows, R.string.mobile_player_speed, "mobile_player_speed_pill"); // issue #271
        playerButton(context, rows, R.string.mobile_player_quality, "mobile_player_quality_pill");

        return new SettingsPages.Page(context.getString(R.string.mobile_settings_player_buttons), rows);
    }

    /** One switch for one or more buttons that show and hide together. */
    private static void playerButton(Context context, List<SettingsRow> rows, int titleRes, String... buttons) {
        rows.add(SettingsRow.toggle(context.getString(titleRes), null,
                () -> WatchLook.isShown(context, buttons[0]),
                on -> {
                    for (String button : buttons) {
                        WatchLook.setShown(context, button, on);
                    }
                }));
    }

    /** The tab NewTube opens on: the enabled sections, then pinned channels and playlists. */
    private static SettingsRow startScreen(Context context) {
        SidebarService sidebar = SidebarService.instance(context);
        SettingsRow.Choice<Integer> choice = SettingsRow.choice(context.getString(R.string.mobile_settings_start_screen));
        // MEETUBE(issue #213): a removed Home is not offered; a start screen still set to it opens
        // the tab that took Home's place (MobileBrowseActivity), so that is what the row shows.
        boolean home = NavTabs.showHome(context);
        int landing = NavTabs.landingSectionId(context);
        Supplier<Integer> current = () -> {
            int boot = sidebar.getBootSectionId();
            return boot == MediaGroup.TYPE_HOME && !home && landing != NavTabs.NONE ? landing : boot;
        };
        int shown = current.get();
        for (Map.Entry<Integer, Integer> section : sidebar.getDefaultSections().entrySet()) {
            int sectionId = section.getValue();
            if (sectionId == MediaGroup.TYPE_SHORTS || sectionId == MediaGroup.TYPE_SETTINGS
                    || (sectionId == MediaGroup.TYPE_HOME && !home)
                    || (sectionId == MediaGroup.TYPE_CHANNEL_UPLOADS && sectionId != shown) // Subscriptions again
                    || (sectionId != shown && !sidebar.isSectionPinned(sectionId))) {
                continue;
            }
            choice.option(context.getString(sectionTitle(section.getKey())), sectionId);
        }
        for (Video item : sidebar.getPinnedItems()) {
            if (item != null && item.getTitle() != null) {
                choice.option(item.getTitle(), item.getId());
            }
        }
        return choice.bind(current, sidebar::setBootSectionId);
    }

    /**
     * UI scale. The TV list ran from 0.4x; on a phone the useful range is a step or two either way
     * of 1x (a value stored from the old list stays listed so the row still shows it).
     */
    /** MEETUBE(font): the loaded file's name, or how to load one; picking the option always opens the picker. */
    private static CharSequence customFontHint(Context context) {
        String name = com.newtube.mobile.ui.common.AppFont.customName(context);
        return name != null ? name : context.getString(R.string.mobile_settings_font_file_hint);
    }

    private static SettingsRow interfaceSize(Context context, MainUIData mainUIData) {
        List<Float> scales = new ArrayList<>();
        for (float scale : new float[] {0.65f, 0.7f, 0.75f, 0.8f, 0.85f, 0.9f, 0.95f, 1.0f, 1.05f, 1.1f, 1.15f, 1.2f, 1.25f, 1.3f, 1.4f, 1.5f}) {
            scales.add(scale);
        }
        float current = mainUIData.getUIScale();
        boolean listed = false;
        for (float scale : scales) {
            listed |= Math.abs(scale - current) < 0.001f;
        }
        if (!listed) {
            scales.add(current);
            Collections.sort(scales);
        }
        SettingsRow.Choice<Float> choice = SettingsRow.choice(context.getString(R.string.ytmod_app_ui_scale));
        for (float scale : scales) {
            String label = String.format(Locale.US, "%d%%", Math.round(scale * 100));
            choice.option(Math.abs(scale - 1.0f) < 0.001f
                    ? context.getString(R.string.mobile_settings_default_value, label) : label, scale);
        }
        // Equality on the rounded percentage: the stored float may not be bit-identical.
        return choice.bind(() -> nearest(scales, mainUIData.getUIScale()), mainUIData::setUIScale).needsRestart();
    }

    private static Float nearest(List<Float> values, float value) {
        for (Float candidate : values) {
            if (Math.abs(candidate - value) < 0.001f) {
                return candidate;
            }
        }
        return value;
    }

    /** The section list keys Live by the upper-case badge string; the phone says "Live". */
    static int sectionTitle(int resId) {
        return resId == R.string.badge_live ? R.string.header_live : resId;
    }

    // ---------------------------------------------------------------------------------------------
    // Feeds
    // ---------------------------------------------------------------------------------------------

    static SettingsPages.Page feeds(Context context) {
        List<SettingsRow> rows = new ArrayList<>();
        MainUIData mainUIData = MainUIData.instance(context);

        rows.add(SettingsRow.page(context.getString(R.string.mobile_settings_hidden),
                () -> hiddenSummary(context), SettingsPages.FEEDS_HIDDEN).summary(() -> hiddenSummary(context))); // a count: stays in sight

        rows.add(SettingsRow.divider());

        rows.add(SettingsRow.toggle(context.getString(R.string.mobile_settings_original_titles),
                context.getString(R.string.mobile_settings_original_titles_summary),
                // NEWTUBE(#45): no longer turns DeArrow titles off - both can be on; DeArrow's
                // crowd title wins and the original title is the fallback (Video.getTitle()).
                mainUIData::isUnlocalizedTitlesEnabled, mainUIData::setUnlocalizedTitlesEnabled));

        // On the phone these change what the feed holds, not its layout (both work): kept as choices.
        rows.add(SettingsRow.<Boolean>choice(context.getString(R.string.mobile_settings_pinned_channels))
                .option(context.getString(R.string.mobile_settings_pinned_channels_all), true)
                .option(context.getString(R.string.mobile_settings_pinned_channels_uploads), false)
                .bind(mainUIData::isPinnedChannelRowsEnabled, mainUIData::setPinnedChannelRowsEnabled)
                .needsRestart());

        rows.add(SettingsRow.<Integer>choice(context.getString(R.string.mobile_settings_channels_order))
                .option(context.getString(R.string.mobile_settings_channels_order_recent), MainUIData.CHANNEL_SORTING_LAST_VIEWED)
                .option(context.getString(R.string.mobile_settings_channels_order_name), MainUIData.CHANNEL_SORTING_NAME)
                .option(context.getString(R.string.mobile_settings_channels_order_new), MainUIData.CHANNEL_SORTING_NEW_CONTENT)
                .bind(mainUIData::getChannelCategorySorting, sorting -> {
                    mainUIData.setChannelCategorySorting(sorting);
                    BrowsePresenter.instance(context).updateChannelSorting();
                }));

        return new SettingsPages.Page(context.getString(R.string.mobile_settings_feeds), rows);
    }

    /** Which feeds exist, grouped the way the app shows them: bottom bar, You, Explore. */
    static SettingsPages.Page tabs(Context context) {
        List<SettingsRow> rows = new ArrayList<>();
        SidebarService sidebar = SidebarService.instance(context);

        rows.add(BarEditor.row(context)); // MEETUBE(bar editor): the bars as a stack to drag
        rows.add(SettingsRow.note(context.getString(R.string.mobile_settings_tabs_bar_note)));
        // MEETUBE(bar reset): Home, Shorts, Search, Subs, You - Search in the bar, not on top.
        rows.add(SettingsRow.action(context.getString(R.string.mobile_settings_tabs_reset),
                context.getString(R.string.mobile_settings_tabs_reset_summary), page -> {
                    NavTabs.setLayout(context, MediaGroup.TYPE_SHORTS, MediaGroup.TYPE_SUBSCRIPTIONS, 1, false);
                    page.rebuild();
                }));
        rows.add(startScreen(context)); // MEETUBE(start screen): next to the bar it opens on
        rows.add(SettingsRow.header(context.getString(R.string.mobile_settings_tabs_you)));
        rows.add(SettingsRow.toggle(context.getString(R.string.mobile_settings_you_hide_email),
                context.getString(R.string.mobile_settings_you_hide_email_summary),
                () -> com.newtube.mobile.ui.browse.MobileBrowseActivity.isYouEmailHidden(context),
                on -> com.newtube.mobile.ui.browse.MobileBrowseActivity.setYouEmailHidden(context, on)));
        rows.add(SettingsRow.toggle(context.getString(R.string.header_history), null,
                () -> sidebar.isSectionPinned(MediaGroup.TYPE_HISTORY),
                on -> BrowsePresenter.instance(context).enableSection(MediaGroup.TYPE_HISTORY, on)));
        rows.add(SettingsRow.header(context.getString(R.string.mobile_you_library)));
        rows.add(YouSectionEditor.row(context, true)); // MEETUBE(you order): save each group's order on drop
        rows.add(SettingsRow.header(context.getString(R.string.mobile_you_explore)));
        rows.add(YouSectionEditor.row(context, false));
        rows.add(SettingsRow.note(context.getString(R.string.mobile_settings_tabs_note)));

        return new SettingsPages.Page(context.getString(R.string.mobile_settings_tabs), rows);
    }

    /** "Upcoming on Home" / "3 kinds of videos" / "Nothing hidden". */
    private static CharSequence hiddenSummary(Context context) {
        MediaServiceData data = MediaServiceData.instance();
        int count = 0;
        for (int flag : HIDDEN_FLAGS) {
            if (data.isContentHidden(flag)) {
                count++;
            }
        }
        return count == 0 ? context.getString(R.string.mobile_settings_hidden_none)
                : context.getResources().getQuantityString(R.plurals.mobile_settings_hidden_count, count, count);
    }

    private static final int[] HIDDEN_FLAGS = {
            MediaServiceData.CONTENT_WATCHED_HOME,
            MediaServiceData.CONTENT_WATCHED_SUBSCRIPTIONS,
            MediaServiceData.CONTENT_UPCOMING_HOME,
            MediaServiceData.CONTENT_UPCOMING_SUBSCRIPTIONS,
            MediaServiceData.CONTENT_UPCOMING_CHANNEL,
            MediaServiceData.CONTENT_STREAMS_SUBSCRIPTIONS,
            MediaServiceData.CONTENT_WATCHED_WATCH_LATER,
    };

    static SettingsPages.Page hidden(Context context) {
        List<SettingsRow> rows = new ArrayList<>();
        MediaServiceData data = MediaServiceData.instance();

        rows.add(SettingsRow.header(context.getString(R.string.mobile_settings_hidden_watched)));
        rows.add(hiddenToggle(context, data, R.string.mobile_settings_hidden_watched_home, 0, MediaServiceData.CONTENT_WATCHED_HOME));
        rows.add(hiddenToggle(context, data, R.string.mobile_settings_hidden_watched_subscriptions, 0, MediaServiceData.CONTENT_WATCHED_SUBSCRIPTIONS));
        rows.add(hiddenToggle(context, data, R.string.mobile_settings_hidden_watched_later,
                R.string.mobile_settings_hidden_watched_later_summary, MediaServiceData.CONTENT_WATCHED_WATCH_LATER));
        rows.add(SettingsRow.note(context.getString(R.string.mobile_settings_hidden_watched_note)));

        rows.add(SettingsRow.header(context.getString(R.string.mobile_settings_hidden_upcoming)));
        rows.add(hiddenToggle(context, data, R.string.mobile_settings_hidden_upcoming_home, 0, MediaServiceData.CONTENT_UPCOMING_HOME));
        rows.add(hiddenToggle(context, data, R.string.mobile_settings_hidden_upcoming_subscriptions, 0, MediaServiceData.CONTENT_UPCOMING_SUBSCRIPTIONS));
        rows.add(hiddenToggle(context, data, R.string.mobile_settings_hidden_upcoming_channels, 0, MediaServiceData.CONTENT_UPCOMING_CHANNEL));

        rows.add(SettingsRow.header(context.getString(R.string.mobile_settings_hidden_live)));
        rows.add(hiddenToggle(context, data, R.string.mobile_settings_hidden_live_subscriptions, 0, MediaServiceData.CONTENT_STREAMS_SUBSCRIPTIONS));

        return new SettingsPages.Page(context.getString(R.string.mobile_settings_hidden), rows);
    }

    private static SettingsRow hiddenToggle(Context context, MediaServiceData data, int titleRes, int summaryRes, int flag) {
        return SettingsRow.toggle(context.getString(titleRes), summaryRes != 0 ? context.getString(summaryRes) : null,
                () -> data.isContentHidden(flag), on -> data.setContentHidden(flag, on));
    }

    /**
     * The "⋮" menu on videos and the long-press menu on tabs: one switch per item, grouped by what
     * it does instead of the menu's order. Left out: items whose switch the phone ignores (Return to
     * background video and Open playlist always show when they apply; Move section up follows Move
     * section down), and the ones PhoneOnlyPrefs keeps off: two broken there (Open comments, Pause
     * history) and three from the TV (QR code, the TV's account picker, Check for updates, in About).
     * No per-item position picker: "Usual order" puts back the phone's order.
     */
    static SettingsPages.Page videoMenu(Context context) {
        List<SettingsRow> rows = new ArrayList<>();
        MainUIData data = MainUIData.instance(context);

        rows.add(SettingsRow.note(context.getString(R.string.mobile_settings_video_menu_note)));

        rows.add(SettingsRow.header(context.getString(R.string.mobile_settings_menu_play)));
        menuToggle(context, rows, data, MainUIData.MENU_ITEM_PLAY_NEXT, R.string.play_next);
        menuToggle(context, rows, data, MainUIData.MENU_ITEM_ADD_TO_QUEUE, R.string.mobile_settings_menu_queue_add);
        menuToggle(context, rows, data, MainUIData.MENU_ITEM_SHOW_QUEUE, R.string.action_playback_queue);
        menuToggle(context, rows, data, MainUIData.MENU_ITEM_PLAY_VIDEO_INCOGNITO, R.string.play_video_incognito);
        menuToggle(context, rows, data, MainUIData.MENU_ITEM_PLAY_FROM_START, R.string.play_from_start);
        menuToggle(context, rows, data, MainUIData.MENU_ITEM_PLAY_VIDEO, R.string.play_video);
        menuToggle(context, rows, data, MainUIData.MENU_ITEM_STREAM_REMINDER, R.string.set_stream_reminder);

        rows.add(SettingsRow.header(context.getString(R.string.mobile_settings_menu_save)));
        menuToggle(context, rows, data, MainUIData.MENU_ITEM_ADD_TO_WATCH_LATER, R.string.add_video_to_watch_later);
        menuToggle(context, rows, data, MainUIData.MENU_ITEM_ADD_TO_PLAYLIST, R.string.dialog_add_to_playlist);
        menuToggle(context, rows, data, MainUIData.MENU_ITEM_RECENT_PLAYLIST, R.string.mobile_settings_menu_recent_playlist);
        menuToggle(context, rows, data, MainUIData.MENU_ITEM_ADD_TO_NEW_PLAYLIST, R.string.add_video_to_new_playlist);
        menuToggle(context, rows, data, MainUIData.MENU_ITEM_DOWNLOAD, R.string.dialog_download);
        menuToggle(context, rows, data, MainUIData.MENU_ITEM_MARK_AS_WATCHED, R.string.mark_as_watched);
        menuToggle(context, rows, data, MainUIData.MENU_ITEM_REMOVE_FROM_HISTORY, R.string.remove_from_history);

        rows.add(SettingsRow.header(context.getString(R.string.mobile_settings_menu_channel)));
        menuToggle(context, rows, data, MainUIData.MENU_ITEM_OPEN_CHANNEL, R.string.open_channel);
        menuToggle(context, rows, data, MainUIData.MENU_ITEM_SUBSCRIBE, R.string.subscribe_to_channel);
        menuToggle(context, rows, data, MainUIData.MENU_ITEM_PIN_TO_SIDEBAR, R.string.pin_unpin_from_sidebar);
        menuToggle(context, rows, data, MainUIData.MENU_ITEM_NOT_INTERESTED, R.string.not_interested);
        menuToggle(context, rows, data, MainUIData.MENU_ITEM_NOT_RECOMMEND_CHANNEL, R.string.not_recommend_channel);
        menuToggle(context, rows, data, MainUIData.MENU_ITEM_REMOVE_FROM_SUBSCRIPTIONS, R.string.mobile_settings_menu_hide_subscriptions);
        menuToggle(context, rows, data, MainUIData.MENU_ITEM_BLOCK_CHANNEL, R.string.dialog_block_channel);
        menuToggle(context, rows, data, MainUIData.MENU_ITEM_EXCLUDE_FROM_CONTENT_BLOCK, R.string.content_block_exclude_channel);

        rows.add(SettingsRow.header(context.getString(R.string.mobile_settings_menu_share)));
        menuToggle(context, rows, data, MainUIData.MENU_ITEM_SHARE_LINK, R.string.share_link);
        menuToggle(context, rows, data, MainUIData.MENU_ITEM_SHARE_EMBED_LINK, R.string.share_embed_link);
        menuToggle(context, rows, data, MainUIData.MENU_ITEM_OPEN_DESCRIPTION, R.string.action_video_info);

        rows.add(SettingsRow.header(context.getString(R.string.mobile_settings_menu_playlists)));
        menuToggle(context, rows, data, MainUIData.MENU_ITEM_SAVE_REMOVE_PLAYLIST, R.string.mobile_settings_menu_save_playlist);
        menuToggle(context, rows, data, MainUIData.MENU_ITEM_CREATE_PLAYLIST, R.string.create_playlist);
        menuToggle(context, rows, data, MainUIData.MENU_ITEM_RENAME_PLAYLIST, R.string.rename_playlist);
        menuToggle(context, rows, data, MainUIData.MENU_ITEM_PLAYLIST_ORDER, R.string.playlist_order);

        rows.add(SettingsRow.header(context.getString(R.string.mobile_settings_menu_tabs)));
        menuToggle(context, rows, data, MainUIData.MENU_ITEM_MOVE_SECTION_DOWN, R.string.mobile_settings_menu_move_section);
        menuToggle(context, rows, data, MainUIData.MENU_ITEM_RENAME_SECTION, R.string.rename_section);
        menuToggle(context, rows, data, MainUIData.MENU_ITEM_CLEAR_HISTORY, R.string.clear_history);
        for (ContextMenuProvider provider : new ContextMenuManager(context).getProviders()) {
            menuToggle(context, rows, data, provider.getId(), provider.getTitleResId());
        }

        // Shown only to people whose menu was reordered (by the old per-item picker).
        List<Long> stock = data.getDefaultMenuItemsOrder();
        List<Long> usual = CardMenuMigration.phoneOrder(stock);
        List<Long> current = data.getMenuItemsOrdered();
        if (current.size() < usual.size() || !current.subList(0, usual.size()).equals(usual)) {
            rows.add(SettingsRow.divider());
            rows.add(SettingsRow.action(context.getString(R.string.mobile_settings_menu_usual_order),
                    context.getString(R.string.mobile_settings_menu_usual_order_summary),
                    page -> {
                        data.setMenuItemsOrder(usual);
                        page.rebuild();
                        MobileSnackbar.show(context, R.string.mobile_settings_menu_usual_order_done);
                    }));
        }

        return new SettingsPages.Page(context.getString(R.string.mobile_settings_video_menu), rows);
    }

    private static void menuToggle(Context context, List<SettingsRow> rows, MainUIData data, long item, int titleRes) {
        rows.add(SettingsRow.toggle(context.getString(titleRes), null,
                () -> data.isMenuItemEnabled(item),
                on -> {
                    if (on) {
                        data.setMenuItemEnabled(item);
                    } else {
                        data.setMenuItemDisabled(item);
                    }
                }));
    }

    // ---------------------------------------------------------------------------------------------
    // History and privacy
    // ---------------------------------------------------------------------------------------------

    static SettingsPages.Page privacy(Context context) {
        List<SettingsRow> rows = new ArrayList<>();
        GeneralData generalData = GeneralData.instance(context);
        SearchData searchData = SearchData.instance(context);
        boolean signedIn = MediaServiceManager.instance().getSelectedAccount() != null;

        rows.add(SettingsRow.<Integer>choice(context.getString(R.string.mobile_settings_watch_history))
                .option(context.getString(R.string.mobile_settings_watch_history_auto),
                        context.getString(R.string.mobile_settings_watch_history_auto_desc), GeneralData.HISTORY_AUTO)
                .option(context.getString(R.string.mobile_settings_watch_history_on),
                        context.getString(R.string.mobile_settings_watch_history_on_desc), GeneralData.HISTORY_ENABLED)
                .option(context.getString(R.string.mobile_settings_watch_history_off),
                        context.getString(R.string.mobile_settings_watch_history_off_desc), GeneralData.HISTORY_DISABLED)
                .option(context.getString(R.string.mobile_settings_watch_history_off_shown),
                        context.getString(R.string.mobile_settings_watch_history_off_shown_desc), GeneralData.HISTORY_DISABLED_SHOWN)
                .bind(generalData::getHistoryState, state -> {
                    generalData.setHistoryState(state);
                    MediaServiceManager.instance().enableHistory(state == GeneralData.HISTORY_AUTO || state == GeneralData.HISTORY_ENABLED);
                }));

        // The TV's "Hide Shorts from history", as the phone's own row (PhoneOnlyPrefs keeps it).
        rows.add(SettingsRow.toggle(context.getString(R.string.mobile_settings_history_hide_shorts),
                context.getString(R.string.mobile_settings_history_hide_shorts_summary),
                () -> com.newtube.mobile.PhoneOnlyPrefs.hidesHistoryShorts(context),
                hide -> com.newtube.mobile.PhoneOnlyPrefs.setHidesHistoryShorts(context, hide)));
        if (signedIn) {
            rows.add(SettingsRow.action(context.getString(R.string.mobile_settings_clear_watch_history),
                    context.getString(R.string.mobile_settings_clear_watch_history_summary),
                    page -> confirm(page, R.string.mobile_settings_clear_watch_history_confirm,
                            R.string.mobile_settings_clear_watch_history_body, R.string.mobile_settings_clear,
                            () -> MediaServiceManager.instance().clearHistory(context, () ->
                                    MobileSnackbar.show(context, R.string.mobile_settings_cleared)))));
        }

        rows.add(SettingsRow.divider());

        // The searches NewTube keeps on the phone (signed in or not); Search also clears them
        // whenever it closes while this is on, as the old dialog did when it closed.
        rows.add(SettingsRow.toggle(context.getString(R.string.mobile_settings_search_history_off),
                context.getString(R.string.mobile_settings_search_history_off_summary),
                searchData::isSearchHistoryDisabled, off -> {
                    searchData.setSearchHistoryDisabled(off);
                    if (off) {
                        MediaServiceManager.instance().clearSearchHistory();
                    }
                }));

        rows.add(SettingsRow.action(context.getString(R.string.mobile_settings_clear_search_history),
                context.getString(R.string.mobile_settings_clear_search_history_summary),
                page -> confirm(page, R.string.mobile_settings_clear_search_history_confirm,
                        R.string.mobile_settings_clear_search_history_body, R.string.mobile_settings_clear,
                        () -> {
                            MediaServiceManager.instance().clearSearchHistory();
                            MobileSnackbar.show(context, R.string.mobile_settings_cleared);
                        })));

        return new SettingsPages.Page(context.getString(R.string.mobile_settings_privacy), rows);
    }

    /** A confirmation whose button repeats the verb ("Clear"), red because it deletes something. */
    static void confirm(@NonNull SettingsPageFragment page, int titleRes, int bodyRes, int buttonRes, Runnable onConfirm) {
        page.showDialog(new MaterialAlertDialogBuilder(page.requireContext(), R.style.MobileAlertDialog)
                .setTitle(titleRes)
                .setMessage(bodyRes)
                .setPositiveButton(buttonRes, (dialog, which) -> onConfirm.run())
                .setNegativeButton(android.R.string.cancel, null)
                .show());
    }

    // ---------------------------------------------------------------------------------------------
    // Backup
    // ---------------------------------------------------------------------------------------------

    static SettingsPages.Page backup(Context context) {
        List<SettingsRow> rows = new ArrayList<>();
        GeneralData generalData = GeneralData.instance(context);
        // Read without BackupSettingsPresenter: while that exists the auto-backup worker only
        // retries (the TV dialog released it on close), so it is created for an action and let go.
        BackupAndRestoreManager paths = new BackupAndRestoreManager(context);
        String backupPath = paths.getBackupRootPath();
        String restorePath = paths.getRestoreRootPath();

        rows.add(SettingsRow.action(context.getString(R.string.mobile_settings_backup_now),
                backupPath != null ? context.getString(R.string.mobile_settings_backup_now_summary, shortPath(backupPath)) : null,
                page -> {
                    BackupSettingsPresenter.instance(page.requireContext()).backupLocal();
                    BackupSettingsPresenter.unhold();
                    MobileSnackbar.show(context, R.string.mobile_settings_backup_done);
                }));

        rows.add(SettingsRow.action(context.getString(R.string.mobile_settings_restore),
                restorePath != null ? context.getString(R.string.mobile_settings_restore_summary, shortPath(restorePath)) : null,
                page -> {
                    BackupSettingsPresenter.instance(page.requireContext()).restoreLocal();
                    BackupSettingsPresenter.unhold();
                }));

        rows.add(SettingsRow.<Integer>choice(context.getString(R.string.mobile_settings_auto_backup))
                .option(context.getString(R.string.mobile_settings_auto_backup_off), -1)
                .option(context.getString(R.string.once_a_day), 1)
                .option(context.getString(R.string.once_a_week), 7)
                .option(context.getString(R.string.once_a_month), 30)
                .bind(generalData::getLocalDriveBackupFreqDays,
                        days -> {
                            BackupSettingsPresenter.instance(context).setAutoBackupDays(days);
                            BackupSettingsPresenter.unhold();
                        }));

        rows.add(SettingsRow.note(context.getString(R.string.mobile_settings_backup_note)));

        // MEETUBE(settings-transfer): settings only, as a file to keep, send a friend, or load.
        rows.add(SettingsRow.header(context.getString(R.string.mobile_settings_transfer)));
        rows.add(SettingsRow.action(context.getString(R.string.mobile_settings_transfer_export),
                context.getString(R.string.mobile_settings_transfer_export_summary),
                page -> SettingsTransferActivity.export(page.requireContext())));
        rows.add(SettingsRow.action(context.getString(R.string.mobile_settings_transfer_share),
                context.getString(R.string.mobile_settings_transfer_share_summary),
                page -> SettingsTransferActivity.share(page.requireContext())));
        rows.add(SettingsRow.action(context.getString(R.string.mobile_settings_transfer_import),
                context.getString(R.string.mobile_settings_transfer_import_summary),
                page -> confirm(page, R.string.mobile_settings_transfer_import, R.string.mobile_settings_transfer_import_confirm,
                        R.string.mobile_settings_transfer_import_button,
                        () -> SettingsTransferActivity.importFile(page.requireContext()))));

        return new SettingsPages.Page(context.getString(R.string.mobile_settings_backup), rows);
    }

    /**
     * "/storage/emulated/0/Documents/SmartTubeBackup/<pkg>_<date>.zip" -> "Documents/SmartTubeBackup":
     * the folder to look in, not the file name of the next backup.
     */
    private static String shortPath(String path) {
        if (path.endsWith(".zip") && path.lastIndexOf('/') > 0) {
            path = path.substring(0, path.lastIndexOf('/'));
        }
        String prefix = "/storage/emulated/0/";
        return path.startsWith(prefix) ? path.substring(prefix.length()) : path;
    }
}
