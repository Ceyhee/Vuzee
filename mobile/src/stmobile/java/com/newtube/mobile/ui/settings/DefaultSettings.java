package com.newtube.mobile.ui.settings;

import android.content.Context;
import android.content.SharedPreferences;
import android.text.TextUtils;
import android.util.Log;

import com.liskovsoft.sharedutils.helpers.FileHelpers;
import com.liskovsoft.smartyoutubetv2.tv.R;
import com.newtube.mobile.ui.common.AppIcon;
import com.newtube.mobile.ui.common.Loader;

import org.json.JSONException;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.Iterator;

/**
 * Applies Vuzee's bundled default settings ({@code res/raw/vuzee_default_settings.json}) once on
 * first launch (or on upgrading to this defaults profile), before preferences singletons initialize.
 *
 * <p>Uses the same allowlist semantics as {@link SettingsTransferActivity}: accounts, watch
 * history, downloads, caches, and existing passwords are never touched. Subsequent user edits to
 * any setting are preserved permanently.</p>
 */
public final class DefaultSettings {
    private static final String TAG = "DefaultSettings";
    private static final String MIGRATIONS_PREFS = "newtube_migrations";
    private static final String KEY_APPLIED = "vuzee_default_settings_20261208_v5";
    private static final String FORMAT = "vuzee-settings";

    private static final String[] DATA = {"general_data", "main_ui_data2", "video_player_data",
            "video_player_tweaks_data", "search_data", "content_block_data", "sidebar_data",
            "channel_group_data", "blocked_channel_data"};
    private static final String[] PREFS = {"vuzee_app", "vuzee_ui", "vuzee_background",
            "vuzee_performance", "vuzee_player", "vuzee_player_ui", "vuzee_nav_tabs", "vuzee_loader",
            "vuzee_shorts", "mini_pip", "newtube_theme", "newtube_playback_sources", "yt_mod_ui_style"};

    private DefaultSettings() {
    }

    /** Seeds the bundled default settings if not yet applied for this install. */
    public static void applyOnce(Context context) {
        if (context == null) {
            return;
        }
        Context app = context.getApplicationContext();
        SharedPreferences migrations = app.getSharedPreferences(MIGRATIONS_PREFS, Context.MODE_PRIVATE);
        if (!migrations.getBoolean(KEY_APPLIED, false)) {
            try {
                JSONObject root = new JSONObject(readRaw(app, R.raw.vuzee_default_settings));
                apply(app, root);
                migrations.edit().putBoolean(KEY_APPLIED, true).commit();
            } catch (IOException | JSONException | RuntimeException e) {
                Log.w(TAG, "Failed to seed bundled default settings", e);
            }
        }
    }

    private static void apply(Context context, JSONObject root) throws JSONException {
        if (!FORMAT.equals(root.optString("format"))) {
            throw new JSONException("not a Vuzee settings file");
        }
        JSONObject data = root.optJSONObject("data");
        if (data != null) {
            for (String key : DATA) {
                String value = data.optString(key, null);
                if (value == null) {
                    continue;
                }
                if ("general_data".equals(key)) {
                    String mine = contents(dataFile(context, key, true));
                    if (mine == null) {
                        mine = contents(dataFile(context, key, false));
                    }
                    value = SettingsTransferActivity.withPasswords(value, mine);
                }
                FileHelpers.stringToFile(value, dataFile(context, key, false));
                File profile = dataFile(context, key, true);
                if (profile != null) {
                    FileHelpers.stringToFile(value, profile);
                }
            }
        }
        JSONObject prefs = root.optJSONObject("prefs");
        if (prefs != null) {
            for (String name : PREFS) {
                JSONObject values = prefs.optJSONObject(name);
                if (values == null) {
                    continue;
                }
                SharedPreferences.Editor editor = context.getSharedPreferences(name, Context.MODE_PRIVATE).edit().clear();
                for (Iterator<String> keys = values.keys(); keys.hasNext(); ) {
                    String key = keys.next();
                    JSONObject entry = values.getJSONObject(key);
                    switch (entry.getString("t")) {
                        case "b": editor.putBoolean(key, entry.getBoolean("v")); break;
                        case "i": editor.putInt(key, entry.getInt("v")); break;
                        case "l": editor.putLong(key, entry.getLong("v")); break;
                        case "f": editor.putFloat(key, (float) entry.getDouble("v")); break;
                        case "s": editor.putString(key, entry.getString("v")); break;
                        default: break;
                    }
                }
                editor.commit();
            }
        }
        String icon = root.optString("app_icon", null);
        if (icon != null && AppIcon.exists(icon)) {
            AppIcon.set(context, icon);
        }
    }

    private static File dataFile(Context context, String key, boolean profile) {
        File dir = new File(context.getFilesDir(), "app_prefs");
        if (!profile) {
            return new File(dir, key);
        }
        String name = context.getSharedPreferences(context.getPackageName() + "_preferences", Context.MODE_PRIVATE)
                .getString("last_profile_name", null);
        return TextUtils.isEmpty(name) ? null : new File(dir, name + "_" + key);
    }

    private static String contents(File file) {
        return file != null && file.exists() ? FileHelpers.getFileContents(file) : null;
    }

    private static String readRaw(Context context, int resId) throws IOException {
        try (InputStream in = context.getResources().openRawResource(resId);
             ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            byte[] buf = new byte[8192];
            int n;
            while ((n = in.read(buf)) != -1) {
                out.write(buf, 0, n);
            }
            return new String(out.toByteArray(), StandardCharsets.UTF_8);
        }
    }
}
