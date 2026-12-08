package com.newtube.mobile.downloads;

import androidx.annotation.Nullable;

import com.liskovsoft.mediaserviceinterfaces.data.MediaFormat;

/**
 * One row of the download picker: a video rung (H.264 + AAC, or VP9 + Opus above 1080p, muxed on
 * the device) or the audio track alone. Built by {@link DownloadOptions} from the same format
 * info the player uses, so every URL here is already deciphered and ready to fetch.
 */
public final class DownloadOption {
    public static final int KIND_VIDEO = 0;
    public static final int KIND_AUDIO = 1;

    public final int kind;
    /** "1080p", "720p60" ... for video; null for audio. */
    @Nullable public final String qualityLabel;
    public final int height;
    /** Video-only track (DASH) or a muxed progressive stream when {@link #audio} is null. */
    @Nullable public final MediaFormat video;
    /** Audio-only track (DASH); null when {@link #video} is a progressive stream that has audio. */
    @Nullable public final MediaFormat audio;
    /** Sum of the known content lengths, or -1 when any part has no length. */
    public final long totalBytes;

    DownloadOption(int kind, @Nullable String qualityLabel, int height,
                   @Nullable MediaFormat video, @Nullable MediaFormat audio, long totalBytes) {
        this.kind = kind;
        this.qualityLabel = qualityLabel;
        this.height = height;
        this.video = video;
        this.audio = audio;
        this.totalBytes = totalBytes;
    }

    public boolean isAudioOnly() {
        return kind == KIND_AUDIO;
    }

    /** A VP9 + Opus rung or Opus audio-only track, saved as WebM instead of MP4/M4A. */
    public boolean isWebm() {
        if (isAudioOnly()) {
            String mime = audio != null ? audio.getMimeType() : null;
            return mime != null && mime.startsWith("audio/webm");
        }
        String mime = video != null ? video.getMimeType() : null;
        return mime != null && mime.startsWith("video/webm");
    }

    /** An AV1 + AAC rung, saved as MP4 via FastJoin. */
    public boolean isAv1() {
        String mime = video != null ? video.getMimeType() : null;
        return mime != null && mime.toLowerCase(java.util.Locale.US).contains("av01");
    }

    /** Short codec badge shown in the download picker: AV1, VP9, H.264, Opus, or AAC. */
    public String codecLabel() {
        if (isAudioOnly()) {
            return isWebm() ? "Opus" : "AAC";
        }
        String mime = video != null ? video.getMimeType() : null;
        if (mime != null) {
            String lower = mime.toLowerCase(java.util.Locale.US);
            if (lower.contains("av01")) return "AV1";
            if (lower.contains("vp9") || lower.contains("vp09")) return "VP9";
            if (lower.contains("avc1")) return "H.264";
        }
        return isWebm() ? "VP9" : "H.264";
    }

    /** A progressive stream: one file that already carries both tracks. */
    public boolean isProgressive() {
        return kind == KIND_VIDEO && audio == null;
    }
}
