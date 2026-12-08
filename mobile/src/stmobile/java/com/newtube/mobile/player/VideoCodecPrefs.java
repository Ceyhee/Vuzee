package com.newtube.mobile.player;

import android.content.Context;
import android.content.SharedPreferences;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.media3.common.MimeTypes;

/**
 * Global preferred video codec preference (Auto / AV1 / VP9 / H.264-AVC).
 * Read by {@link Media3TrackAdapter} on Auto track selection and configurable from both
 * the in-player Video Codec sheet and Settings -> Video quality.
 */
public final class VideoCodecPrefs {
    private static final String PREFS = "vuzee_player";
    private static final String KEY_CODEC = "preferred_video_codec";

    public static final String AUTO = "auto";
    public static final String AV1 = "av01";
    public static final String VP9 = "vp9";
    public static final String AVC = "avc";

    private static volatile String sPreferred = AUTO;
    private static volatile boolean sLoaded;

    private VideoCodecPrefs() {
    }

    public static void load(Context context) {
        SharedPreferences p = context.getApplicationContext().getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        sPreferred = p.getString(KEY_CODEC, AUTO);
        sLoaded = true;
        syncSourcePlanner();
    }

    @NonNull
    public static String get(Context context) {
        if (!sLoaded) {
            load(context);
        }
        return sPreferred;
    }

    @NonNull
    public static String getCached() {
        return sPreferred;
    }

    public static void set(Context context, @NonNull String codec) {
        sPreferred = codec;
        sLoaded = true;
        context.getApplicationContext().getSharedPreferences(PREFS, Context.MODE_PRIVATE)
                .edit().putString(KEY_CODEC, codec).apply();
        syncSourcePlanner();
    }

    private static void syncSourcePlanner() {
        com.liskovsoft.youtubeapi.videoinfo.V2.sources.PhoneSourcePlanner.sPreferAv1Source = AV1.equals(sPreferred);
    }

    @NonNull
    public static String label(@Nullable String codec) {
        if (codec == null) {
            return "Auto";
        }
        switch (codec) {
            case AV1:
                return "AV1 (av01)";
            case VP9:
                return "VP9 (vp09)";
            case AVC:
                return "H.264 / AVC";
            case AUTO:
            default:
                return "Auto";
        }
    }

    @NonNull
    public static String shortTag(@Nullable String rawCodec) {
        if (rawCodec == null) {
            return "AUTO";
        }
        String c = rawCodec.toLowerCase();
        if (c.contains("av01") || c.contains("av1")) {
            return "AV1";
        }
        if (c.contains("vp9") || c.contains("vp09")) {
            return "VP9";
        }
        if (c.contains("avc") || c.contains("264")) {
            return "H.264";
        }
        return "VID";
    }

    @NonNull
    public static String familyKey(@Nullable String rawCodec) {
        if (rawCodec == null) {
            return AUTO;
        }
        String c = rawCodec.toLowerCase();
        if (c.contains("av01") || c.contains("av1")) {
            return AV1;
        }
        if (c.contains("vp9") || c.contains("vp09")) {
            return VP9;
        }
        if (c.contains("avc") || c.contains("264")) {
            return AVC;
        }
        return AUTO;
    }

    @NonNull
    public static String[] preferredMimeTypes() {
        switch (sPreferred) {
            case AV1:
                return new String[]{MimeTypes.VIDEO_AV1, MimeTypes.VIDEO_VP9, MimeTypes.VIDEO_H264};
            case VP9:
                return new String[]{MimeTypes.VIDEO_VP9, MimeTypes.VIDEO_H264, MimeTypes.VIDEO_AV1};
            case AVC:
                return new String[]{MimeTypes.VIDEO_H264, MimeTypes.VIDEO_VP9, MimeTypes.VIDEO_AV1};
            case AUTO:
            default:
                return new String[0];
        }
    }
}
