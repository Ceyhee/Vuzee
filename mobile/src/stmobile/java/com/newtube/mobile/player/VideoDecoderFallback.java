package com.newtube.mobile.player;

import androidx.annotation.Nullable;

import com.liskovsoft.smartyoutubetv2.common.misc.NetPath;

/**
 * Per-video escalation ladder for video renderer failures on downloaded (local) files.
 *
 * <p>Streaming videos can fall back to another codec (e.g. H.264) when a video renderer fails,
 * whereas a downloaded file only contains one video track (such as AV1 1080p60). Without a
 * renderer-level escalation ladder, {@code ErrorFixerController} restarts the player with the
 * exact same failing decoder until the retry cap trips and surfaces
 * "Selected VIDEO format isn't supported".</p>
 *
 * <p>Each failure advances this video to the next untested strategy:
 * <ol>
 *   <li>{@link #MODE_DEFAULT}: normal {@code MediaCodecVideoRenderer} (HW + platform SW) plus
 *       {@code SafeLibgav1VideoRenderer} (OpenGL YUV).</li>
 *   <li>{@link #MODE_SW_MEDIACODEC}: software-only platform {@code MediaCodec} decoders
 *       (e.g. {@code c2.android.av1-dav1d} / {@code c2.android.av1}), skipping broken OEM HW codecs
 *       and disabling foreground codec reuse so the surface is clean.</li>
 *   <li>{@link #MODE_FORCE_LIBGAV1}: bypass {@code MediaCodec} for AV1 and decode directly via
 *       {@code SafeLibgav1VideoRenderer} (libgav1 + OpenGL ES 2.0 YUV surface rendering) on a
 *       clean surface.</li>
 *   <li>{@link #MODE_MEDIACODEC_ONLY}: omit {@code SafeLibgav1VideoRenderer} completely so
 *       {@code MediaCodecVideoRenderer} (with {@code exceedRendererCapabilitiesIfNecessary}) takes
 *       ownership even when a codec under-reports its max fps/resolution.</li>
 * </ol>
 */
public final class VideoDecoderFallback {
    public static final int MODE_DEFAULT = 0;
    public static final int MODE_SW_MEDIACODEC = 1;
    public static final int MODE_FORCE_LIBGAV1 = 2;
    public static final int MODE_MEDIACODEC_ONLY = 3;

    @Nullable
    private static String sVideoId;
    private static int sMode = MODE_DEFAULT;
    private static int sTriedMask;

    private VideoDecoderFallback() {
    }

    public static synchronized int currentMode(@Nullable String videoId) {
        if (videoId == null || !videoId.equals(sVideoId)) {
            return MODE_DEFAULT;
        }
        return sMode;
    }

    public static synchronized boolean isActiveFor(@Nullable String videoId) {
        return currentMode(videoId) != MODE_DEFAULT;
    }

    /** Clears fallback state when a new video opens or playback renders cleanly. */
    public static synchronized void reset(@Nullable String videoId) {
        if (videoId == null || videoId.equals(sVideoId)) {
            sVideoId = null;
            sMode = MODE_DEFAULT;
            sTriedMask = 0;
        }
    }

    /** Clears all fallback state unconditionally. */
    public static synchronized void clearAll() {
        sVideoId = null;
        sMode = MODE_DEFAULT;
        sTriedMask = 0;
    }

    /**
     * Advances the fallback strategy after a video renderer failure on a local file.
     *
     * @param videoId            the failing video's id
     * @param failedRendererName renderer name from {@code ExoPlaybackException} (if known)
     * @param hasSwMediaCodecAv1 whether Android exposes a software MediaCodec AV1 decoder
     * @param libgav1Usable      whether {@link SafeLibgav1VideoRenderer#isDecoderUsable()} is true
     * @return the newly selected mode
     */
    public static synchronized int onLocalVideoRendererError(
            @Nullable String videoId,
            @Nullable String failedRendererName,
            boolean hasSwMediaCodecAv1,
            boolean libgav1Usable) {
        if (videoId == null) {
            return MODE_DEFAULT;
        }
        if (!videoId.equals(sVideoId)) {
            sVideoId = videoId;
            sMode = MODE_DEFAULT;
            sTriedMask = 1 << MODE_DEFAULT;
        } else {
            sTriedMask |= (1 << sMode);
        }

        boolean failedWasGav1 = failedRendererName != null
                && failedRendererName.contains("Libgav1");

        int[] order = failedWasGav1
                ? new int[]{MODE_MEDIACODEC_ONLY, MODE_SW_MEDIACODEC, MODE_FORCE_LIBGAV1}
                : new int[]{MODE_SW_MEDIACODEC, MODE_FORCE_LIBGAV1, MODE_MEDIACODEC_ONLY};

        int next = sMode;
        for (int candidate : order) {
            if ((sTriedMask & (1 << candidate)) != 0) {
                continue;
            }
            if (candidate == MODE_SW_MEDIACODEC && !hasSwMediaCodecAv1) {
                sTriedMask |= (1 << candidate);
                continue;
            }
            if (candidate == MODE_FORCE_LIBGAV1 && !libgav1Usable) {
                sTriedMask |= (1 << candidate);
                continue;
            }
            next = candidate;
            break;
        }

        sMode = next;
        sTriedMask |= (1 << next);
        NetPath.log("local-video-fallback video=" + videoId
                + " failed=" + failedRendererName
                + " next=" + modeName(next)
                + " swCodec=" + (hasSwMediaCodecAv1 ? "y" : "n")
                + " gav1=" + (libgav1Usable ? "y" : "n"));
        return next;
    }

    public static String modeName(int mode) {
        switch (mode) {
            case MODE_SW_MEDIACODEC:
                return "sw-mediacodec";
            case MODE_FORCE_LIBGAV1:
                return "force-libgav1";
            case MODE_MEDIACODEC_ONLY:
                return "mediacodec-only";
            case MODE_DEFAULT:
            default:
                return "default";
        }
    }
}
