package com.newtube.mobile.downloads;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.os.Handler;
import android.os.Looper;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.LayoutInflater;
import android.view.View;
import android.widget.EditText;

import androidx.appcompat.app.AlertDialog;

import androidx.annotation.Nullable;

import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.android.material.slider.RangeSlider;
import com.google.android.material.textfield.TextInputLayout;
import com.liskovsoft.smartyoutubetv2.common.app.presenters.PlaybackPresenter;
import com.liskovsoft.mediaserviceinterfaces.data.MediaItemFormatInfo;
import com.liskovsoft.sharedutils.rx.RxHelper;
import com.liskovsoft.smartyoutubetv2.common.app.models.data.Video;
import com.liskovsoft.smartyoutubetv2.common.app.models.playback.ui.UiOptionItem;
import com.liskovsoft.smartyoutubetv2.common.app.presenters.AppDialogPresenter;
import com.liskovsoft.youtubeapi.service.YouTubeMediaItemService;
import com.liskovsoft.youtubeapi.videoinfo.V2.sources.PhoneSourcePlanner;
import com.liskovsoft.smartyoutubetv2.tv.R;
import com.newtube.mobile.ui.browse.MobileBrowseActivity;
import com.newtube.mobile.ui.common.MetaSeparator;
import com.newtube.mobile.ui.common.MobileSnackbar;
import com.newtube.mobile.ui.playback.SeekFilmstrip;

import java.util.List;

import io.reactivex.rxjava3.android.schedulers.AndroidSchedulers;
import io.reactivex.rxjava3.disposables.Disposable;

/**
 * "Download" tapped: resolve the formats (the same single-flight /player fetch the player uses,
 * so from the watch page it is instant), then offer the rungs as one app dialog - the same
 * bottom sheet every other picker in the app is - and hand the choice to the service.
 */
public final class DownloadPicker {
    private static final long SLOW_FETCH_NOTICE_MS = 700;
    /** A little over the action Snackbar's 4 s on screen. */
    private static final long REWORD_WINDOW_MS = 6_000;

    @Nullable private static Disposable sFetch;
    /** MEETUBE(subtitles): the tracks of the video the dialog is for (one dialog at a time, like sFetch). */
    @Nullable private static List<com.liskovsoft.mediaserviceinterfaces.data.MediaSubtitle> sSubtitles;
    /** MEETUBE(issue #371): that video's description, saved when a download starts. */
    @Nullable private static String sDescription;
    @Nullable private static MediaItemFormatInfo sInfo;
    @Nullable private static String sSelectedAudioTrack;
    /** Active chapter title when picking quality for a chapter clip; null for full video or manual range. */
    @Nullable private static String sSelectedChapterTitle;

    private DownloadPicker() {
    }

    public static void show(Context context, Video video) {
        show(context, video, context != null ? AutoDownload.defaultQuality(context) : AutoDownload.ASK, false);
    }

    /** MEETUNE: a song's Low download (sound only, the smallest AAC); {@link AutoDownload#AUDIO} is its High. */
    public static final int AUDIO_LOW = -2;

    /** MEETUNE: a song's Download, at MeeTune's own download quality instead of Settings > Downloads'. */
    public static void show(Context context, Video video, int quality) {
        show(context, video, quality, true);
    }

    private static void show(Context context, Video video, int quality, boolean song) {
        if (context == null || video == null || video.videoId == null) {
            return;
        }
        if (video.isLive || video.isUpcoming) {
            MobileSnackbar.show(context, R.string.mobile_download_unavailable_live);
            return;
        }

        RxHelper.disposeActions(sFetch);

        Handler main = new Handler(Looper.getMainLooper());
        Runnable slowNotice = () -> MobileSnackbar.show(context, R.string.mobile_download_preparing);
        main.postDelayed(slowNotice, SLOW_FETCH_NOTICE_MS);

        sFetch = YouTubeMediaItemService.instance()
                .getFormatInfoObserve(video.videoId)
                .observeOn(AndroidSchedulers.mainThread())
                .subscribe(info -> {
                    main.removeCallbacks(slowNotice);
                    present(context, video, info, quality, song);
                }, error -> {
                    main.removeCallbacks(slowNotice);
                    MobileSnackbar.show(context, R.string.mobile_download_unavailable);
                });
    }

    private static void present(Context context, Video video, @Nullable MediaItemFormatInfo info, int quality, boolean song) {
        if (info == null || info.isUnplayable()) {
            String reason = info != null ? info.getPlayabilityReason() : null;
            MobileSnackbar.show(context, reason != null ? reason : context.getString(R.string.mobile_download_unavailable), null, null);
            return;
        }

        String codec = AutoDownload.defaultCodec(context);
        sSelectedAudioTrack = null;
        sSelectedChapterTitle = null;
        if ((DownloadOptions.CODEC_AV1.equals(codec) || DownloadOptions.CODEC_ALL.equals(codec))
                && !DownloadOptions.hasAv1(info.getAdaptiveFormats()) && !song) {
            fetchWithAv1AndShow(context, video, quality, 0, 0, false);
            return;
        }
        List<DownloadOption> options = DownloadOptions.build(info.getAdaptiveFormats(), info.getUrlFormats(), codec, sSelectedAudioTrack);
        sInfo = info;
        sSubtitles = info.getSubtitles();
        sDescription = info.getDescription();
        if (options.isEmpty()) {
            options = DownloadOptions.build(info.getAdaptiveFormats(), info.getUrlFormats(), DownloadOptions.CODEC_AUTO);
        }
        if (options.isEmpty()) {
            MobileSnackbar.show(context, R.string.mobile_download_unavailable);
            return;
        }

        // The format info carries the canonical title/author; the card may only have a partial one.
        String title = video.getTitle() != null ? video.getTitle() : info.getTitle();
        String author = video.getAuthor() != null ? video.getAuthor() : info.getAuthor();
        // A card built from a download carries its local file:// thumbnail, which a new job cannot
        // fetch (the file goes with the deleted copy): only http(s) card images are used as is.
        String cardImage = video.getCardImageUrl();
        String thumb = cardImage != null && cardImage.startsWith("http") ? cardImage
                : "https://i.ytimg.com/vi/" + video.videoId + "/hqdefault.jpg";

        // MEETUBE(download quality): Settings > Downloads can set one, then a tap downloads at once.
        DownloadOption preset = quality == AutoDownload.ASK ? null
                : quality == AUDIO_LOW ? DownloadOptions.lowAudio(info.getAdaptiveFormats())
                : AutoDownload.pick(options, quality);
        if (preset == null && quality == AUDIO_LOW) preset = AutoDownload.pick(options, AutoDownload.AUDIO);
        if (preset != null) {
            DownloadItem existing = DownloadRegistry.instance(context).findDone(
                    video.videoId, preset.kind, preset.qualityLabel,
                    preset.video != null ? preset.video.getITag() : null,
                    preset.audio != null ? preset.audio.getITag() : null);
            start(context, video, title, author, thumb, preset, existing != null, song);
            return;
        }

        showOptions(context, video, title, author, thumb, options, lengthMs(info), 0, 0);
    }

    /** Re-fetches format info via an AV1-capable client route when AV1 is chosen but absent from cached VisionOS info. */
    private static void fetchWithAv1AndShow(Context context, Video video, int quality,
                                            long clipStartMs, long clipEndMs, boolean alreadyOpen) {
        RxHelper.disposeActions(sFetch);
        final boolean prevPreferAv1 = PhoneSourcePlanner.sPreferAv1Source;
        PhoneSourcePlanner.sPreferAv1Source = true;
        YouTubeMediaItemService.instance().invalidateFormatCache(video.videoId);
        MobileSnackbar.show(context, "Fetching AV1 streams…", null, null);
        sFetch = YouTubeMediaItemService.instance()
                .getFormatInfoObserve(video.videoId)
                .observeOn(AndroidSchedulers.mainThread())
                .doFinally(() -> PhoneSourcePlanner.sPreferAv1Source = prevPreferAv1)
                .subscribe(info -> {
                    if (info == null || info.isUnplayable()) {
                        MobileSnackbar.show(context, R.string.mobile_download_unavailable);
                        return;
                    }
                    sInfo = info;
                    sSubtitles = info.getSubtitles();
                    sDescription = info.getDescription();
                    String title = video.getTitle() != null ? video.getTitle() : info.getTitle();
                    String author = video.getAuthor() != null ? video.getAuthor() : info.getAuthor();
                    String cardImage = video.getCardImageUrl();
                    String thumb = cardImage != null && cardImage.startsWith("http") ? cardImage
                            : "https://i.ytimg.com/vi/" + video.videoId + "/hqdefault.jpg";
                    String activeCodec = AutoDownload.defaultCodec(context);
                    List<DownloadOption> opts = DownloadOptions.build(
                            info.getAdaptiveFormats(), info.getUrlFormats(), activeCodec, sSelectedAudioTrack);
                    if (quality != AutoDownload.ASK && !alreadyOpen) {
                        DownloadOption preset = AutoDownload.pick(opts, quality);
                        if (preset != null) {
                            DownloadItem existing = DownloadRegistry.instance(context).findDone(
                                    video.videoId, preset.kind, preset.qualityLabel,
                                    preset.video != null ? preset.video.getITag() : null,
                                    preset.audio != null ? preset.audio.getITag() : null);
                            start(context, video, title, author, thumb, preset, existing != null, false);
                            return;
                        }
                    }
                    showOptions(context, video, title, author, thumb, opts, lengthMs(info), clipStartMs, clipEndMs);
                }, error -> MobileSnackbar.show(context, R.string.mobile_download_unavailable));
    }

    /** The rungs; with {@code clipEndMs > clipStartMs}, for that part of the video only (issue #241). */
    private static void showOptions(Context context, Video video, String title, String author, String thumb,
                                    List<DownloadOption> options, long lengthMs, long clipStartMs, long clipEndMs) {
        boolean clip = clipEndMs > clipStartMs;
        AppDialogPresenter dialog = AppDialogPresenter.instance(context);
        DownloadRegistry registry = DownloadRegistry.instance(context);

        String activeCodec = AutoDownload.defaultCodec(context);
        dialog.appendSingleButton(UiOptionItem.from(
                "Video codec",
                AutoDownload.codecLabel(activeCodec),
                optionItem -> askCodec(context, video, title, author, thumb, lengthMs, clipStartMs, clipEndMs)));

        List<com.liskovsoft.mediaserviceinterfaces.data.MediaFormat> audioTracks = sInfo != null
                ? DownloadOptions.audioTracks(sInfo.getAdaptiveFormats()) : java.util.Collections.emptyList();
        if (audioTracks.size() > 1) {
            String currentAudioLabel = "Original / Default";
            for (com.liskovsoft.mediaserviceinterfaces.data.MediaFormat f : audioTracks) {
                if (sSelectedAudioTrack != null && sSelectedAudioTrack.equals(DownloadOptions.audioTrackKey(f))) {
                    currentAudioLabel = f.getLanguage() != null && !f.getLanguage().isEmpty() ? f.getLanguage() : currentAudioLabel;
                    break;
                }
            }
            dialog.appendSingleButton(UiOptionItem.from(
                    "Audio language",
                    currentAudioLabel,
                    optionItem -> askAudioTrack(context, video, title, author, thumb, audioTracks, lengthMs, clipStartMs, clipEndMs)));
        }

        boolean hasVideo = false;
        for (DownloadOption option : options) {
            if (!option.isAudioOnly()) {
                hasVideo = true;
            }
            String label = option.isAudioOnly()
                    ? context.getString(R.string.mobile_download_audio_only) + " (" + option.codecLabel() + ")"
                    : option.qualityLabel;
            String format = option.isAudioOnly() ? (option.isWebm() ? "WEBM" : "M4A") : option.isWebm() ? "WEBM" : "MP4";
            String codecTag = option.isAudioOnly() ? option.codecLabel() + MetaSeparator.DOT + format
                    : option.codecLabel() + MetaSeparator.DOT + format;
            // A part's MP4 fetches only its share; WebM still downloads whole.
            long bytes = clip && !option.isWebm() ? partBytes(option.totalBytes, lengthMs, clipStartMs, clipEndMs)
                    : option.totalBytes;
            String size = DownloadOptions.formatBytes(bytes);
            String description = size.isEmpty() ? codecTag : codecTag + MetaSeparator.DOT + size;

            DownloadItem existing = clip ? null : registry.findDone(
                    video.videoId, option.kind, option.qualityLabel,
                    option.video != null ? option.video.getITag() : null,
                    option.audio != null ? option.audio.getITag() : null);
            boolean alreadyHere = existing != null;
            if (alreadyHere) {
                description += MetaSeparator.DOT + context.getString(R.string.mobile_download_already);
            }

            dialog.appendSingleButton(UiOptionItem.from(label, description, optionItem -> {
                dialog.closeDialog();
                String itemTitle = (clip && sSelectedChapterTitle != null && !sSelectedChapterTitle.isEmpty())
                        ? (title != null ? title + " - " + sSelectedChapterTitle : sSelectedChapterTitle)
                        : title;
                start(context, video, itemTitle, author, thumb, option, alreadyHere, clipStartMs, clipEndMs, bytes, false);
            }));
        }
        if (!hasVideo && DownloadOptions.CODEC_AV1.equals(activeCodec)) {
            dialog.appendSingleButton(UiOptionItem.from(
                    "No AV1 video streams on this video",
                    "Tap to switch codec back to Auto",
                    optionItem -> {
                        dialog.clearBackstack();
                        AutoDownload.setDefaultCodec(context, DownloadOptions.CODEC_AUTO);
                        List<DownloadOption> rebuilt = sInfo != null
                                ? DownloadOptions.build(sInfo.getAdaptiveFormats(), sInfo.getUrlFormats(), DownloadOptions.CODEC_AUTO)
                                : options;
                        showOptions(context, video, title, author, thumb, rebuilt, lengthMs, clipStartMs, clipEndMs);
                    }));
        }

        List<com.liskovsoft.mediaserviceinterfaces.data.MediaSubtitle> tracks = DownloadSubtitles.tracks(sSubtitles);
        if (!clip && !tracks.isEmpty()) { // MEETUBE(subtitles): which language comes with it, or none
            com.liskovsoft.mediaserviceinterfaces.data.MediaSubtitle picked = DownloadSubtitles.pick(context, sSubtitles);
            dialog.appendSingleButton(UiOptionItem.from(context.getString(R.string.mobile_download_subtitles),
                    picked != null ? picked.getName() : context.getString(R.string.mobile_download_subtitles_off),
                    optionItem -> { // in the same sheet: a close then a new sheet flashed a second dim
                        askSubtitles(context, tracks, () -> showOptions(context, video, title, author, thumb,
                                options, lengthMs, clipStartMs, clipEndMs));
                    }));
        }

        if (!clip) {
            List<DownloadChapters.Chapter> chapters = DownloadChapters.extract(video.videoId, sDescription, lengthMs);
            if (!chapters.isEmpty()) {
                dialog.appendSingleButton(UiOptionItem.from(
                        context.getString(R.string.mobile_download_chapter),
                        context.getString(R.string.mobile_download_chapter_count, chapters.size()),
                        optionItem -> askChapter(context, video, title, author, thumb, options, chapters, lengthMs)));
            }
        }

        if (!clip && context instanceof Activity) {
            dialog.appendSingleButton(UiOptionItem.from(context.getString(R.string.mobile_download_part),
                    context.getString(R.string.mobile_download_part_description), optionItem -> {
                        dialog.closeDialog();
                        sSelectedChapterTitle = null;
                        askPart(context, video, title, author, thumb, options, lengthMs);
                    }));
        }

        if (!clip) {
            dialog.appendSingleButton(UiOptionItem.from(
                    "Download thumbnail (HD)",
                    "Save cover image (JPG) to Pictures/Vuzee",
                    optionItem -> {
                        dialog.closeDialog();
                        downloadThumbnail(context, video.videoId, title, thumb);
                    }));
        }

        String dialogTitle;
        if (clip && sSelectedChapterTitle != null && !sSelectedChapterTitle.isEmpty()) {
            dialogTitle = context.getString(R.string.mobile_download_chapter_title, sSelectedChapterTitle);
        } else if (clip) {
            dialogTitle = context.getString(R.string.mobile_download_part_title, DownloadOptions.clipLabel(clipStartMs, clipEndMs));
        } else {
            dialogTitle = context.getString(R.string.dialog_download);
        }
        dialog.showDialog(dialogTitle);
    }

    /** Chapter picker inside the download sheet: selecting one scopes quality options to that chapter's range. */
    private static void askChapter(Context context, Video video, String title, String author, String thumb,
                                   List<DownloadOption> options, List<DownloadChapters.Chapter> chapters, long lengthMs) {
        AppDialogPresenter dialog = AppDialogPresenter.instance(context);
        for (int i = 0; i < chapters.size(); i++) {
            DownloadChapters.Chapter ch = chapters.get(i);
            String rowTitle = (i + 1) + ". " + ch.title;
            String range = DownloadOptions.formatDuration(ch.startMs) + " – " + DownloadOptions.formatDuration(ch.endMs);
            String dur = DownloadOptions.formatDuration(ch.endMs - ch.startMs);
            String desc = range + MetaSeparator.DOT + dur;
            dialog.appendSingleButton(UiOptionItem.from(rowTitle, desc, item -> {
                dialog.clearBackstack();
                sSelectedChapterTitle = ch.title;
                showOptions(context, video, title, author, thumb, options, lengthMs, ch.startMs, ch.endMs);
            }));
        }
        dialog.showDialog(context.getString(R.string.mobile_download_chapter_pick));
    }

    /** Codec picker inside the download sheet: switches between Auto, H.264, VP9, AV1, and All codecs in place. */
    private static void askCodec(Context context, Video video, String title, String author, String thumb,
                                 long lengthMs, long clipStartMs, long clipEndMs) {
        AppDialogPresenter dialog = AppDialogPresenter.instance(context);
        String current = AutoDownload.defaultCodec(context);
        String[][] choices = {
                {DownloadOptions.CODEC_AUTO, "Auto (H.264 / VP9)", "Best compatibility up to 1080p, VP9 for 1440p/4K"},
                {DownloadOptions.CODEC_AVC, "H.264 (MP4)", "Maximum compatibility · up to 1080p60"},
                {DownloadOptions.CODEC_VP9, "VP9 (WebM)", "Sharp quality · 144p to 4K 60fps"},
                {DownloadOptions.CODEC_AV1, "AV1 (MP4)", "Smallest file size · 8-bit Main Profile"},
                {DownloadOptions.CODEC_ALL, "All codecs", "Show H.264, VP9, and AV1 together"}
        };
        for (String[] c : choices) {
            String key = c[0];
            String desc = key.equals(current)
                    ? context.getString(R.string.mobile_download_subtitles_current) + MetaSeparator.DOT + c[2]
                    : c[2];
            dialog.appendSingleButton(UiOptionItem.from(c[1], desc, item -> {
                dialog.clearBackstack();
                AutoDownload.setDefaultCodec(context, key);
                if ((DownloadOptions.CODEC_AV1.equals(key) || DownloadOptions.CODEC_ALL.equals(key))
                        && (sInfo == null || !DownloadOptions.hasAv1(sInfo.getAdaptiveFormats()))) {
                    dialog.closeDialog();
                    fetchWithAv1AndShow(context, video, AutoDownload.ASK, clipStartMs, clipEndMs, true);
                    return;
                }
                List<DownloadOption> rebuilt = sInfo != null
                        ? DownloadOptions.build(sInfo.getAdaptiveFormats(), sInfo.getUrlFormats(), key, sSelectedAudioTrack)
                        : java.util.Collections.emptyList();
                showOptions(context, video, title, author, thumb, rebuilt, lengthMs, clipStartMs, clipEndMs);
            }));
        }
        dialog.showDialog("Video codec");
    }

    private static void askAudioTrack(Context context, Video video, String title, String author, String thumb,
                                      List<com.liskovsoft.mediaserviceinterfaces.data.MediaFormat> tracks,
                                      long lengthMs, long clipStartMs, long clipEndMs) {
        AppDialogPresenter dialog = AppDialogPresenter.instance(context);
        for (com.liskovsoft.mediaserviceinterfaces.data.MediaFormat f : tracks) {
            String key = DownloadOptions.audioTrackKey(f);
            String label = f.getLanguage() != null && !f.getLanguage().isEmpty() ? f.getLanguage() : "Original";
            boolean selected = key != null && key.equals(sSelectedAudioTrack);
            dialog.appendSingleButton(UiOptionItem.from(label,
                    selected ? context.getString(R.string.mobile_download_subtitles_current) : null,
                    item -> {
                        dialog.clearBackstack();
                        sSelectedAudioTrack = key;
                        List<DownloadOption> rebuilt = sInfo != null
                                ? DownloadOptions.build(sInfo.getAdaptiveFormats(), sInfo.getUrlFormats(),
                                AutoDownload.defaultCodec(context), sSelectedAudioTrack)
                                : java.util.Collections.emptyList();
                        showOptions(context, video, title, author, thumb, rebuilt, lengthMs, clipStartMs, clipEndMs);
                    }));
        }
        dialog.showDialog("Audio language");
    }

    /** Downloads the video's highest-resolution thumbnail into Pictures/Vuzee. */
    private static void downloadThumbnail(Context context, String videoId, @Nullable String title, @Nullable String fallbackThumb) {
        Context app = context.getApplicationContext();
        MobileSnackbar.show(context, "Downloading thumbnail…", null, null);
        ParallelFetch.POOL.execute(() -> {
            String[] candidates = {
                    "https://i.ytimg.com/vi/" + videoId + "/maxresdefault.jpg",
                    "https://i.ytimg.com/vi/" + videoId + "/sddefault.jpg",
                    fallbackThumb != null ? fallbackThumb : "https://i.ytimg.com/vi/" + videoId + "/hqdefault.jpg"
            };
            byte[] data = null;
            okhttp3.OkHttpClient client = com.liskovsoft.sharedutils.okhttp.OkHttpManager.instance().getClient();
            for (String url : candidates) {
                try (okhttp3.Response resp = client.newCall(new okhttp3.Request.Builder().url(url).build()).execute()) {
                    if (resp.isSuccessful() && resp.body() != null) {
                        byte[] bytes = resp.body().bytes();
                        if (bytes.length > 2048) {
                            data = bytes;
                            break;
                        }
                    }
                } catch (Exception ignored) {
                }
            }
            if (data == null) {
                new Handler(Looper.getMainLooper()).post(() ->
                        MobileSnackbar.show(context, R.string.mobile_download_unavailable));
                return;
            }
            String fileName = DownloadOptions.fileNameFor((title != null ? title : videoId) + " [Thumbnail]", videoId, "jpg");
            try {
                if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.Q) {
                    android.content.ContentValues values = new android.content.ContentValues();
                    values.put(android.provider.MediaStore.MediaColumns.DISPLAY_NAME, fileName);
                    values.put(android.provider.MediaStore.MediaColumns.MIME_TYPE, "image/jpeg");
                    values.put(android.provider.MediaStore.MediaColumns.RELATIVE_PATH, "Pictures/Vuzee");
                    android.net.Uri uri = app.getContentResolver().insert(
                            android.provider.MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values);
                    if (uri != null) {
                        try (java.io.OutputStream out = app.getContentResolver().openOutputStream(uri)) {
                            if (out != null) out.write(data);
                        }
                    }
                } else {
                    java.io.File dir = new java.io.File(android.os.Environment.getExternalStoragePublicDirectory(
                            android.os.Environment.DIRECTORY_PICTURES), "Vuzee");
                    //noinspection ResultOfMethodCallIgnored
                    dir.mkdirs();
                    java.io.File outFile = new java.io.File(dir, fileName);
                    try (java.io.FileOutputStream out = new java.io.FileOutputStream(outFile)) {
                        out.write(data);
                    }
                    android.media.MediaScannerConnection.scanFile(app, new String[] {outFile.getAbsolutePath()}, null, null);
                }
                new Handler(Looper.getMainLooper()).post(() ->
                        MobileSnackbar.show(context, "Thumbnail saved to Pictures/Vuzee", null, null));
            } catch (Exception e) {
                new Handler(Looper.getMainLooper()).post(() ->
                        MobileSnackbar.show(context, R.string.mobile_download_unavailable));
            }
        });
    }

    /** Off, or one of the video's languages; remembered, then back to the rungs. */
    private static void askSubtitles(Context context, List<com.liskovsoft.mediaserviceinterfaces.data.MediaSubtitle> tracks,
                                     Runnable back) {
        AppDialogPresenter dialog = AppDialogPresenter.instance(context);
        String current = DownloadSubtitles.language(context);
        dialog.appendSingleButton(UiOptionItem.from(context.getString(R.string.mobile_download_subtitles_off),
                current.isEmpty() ? context.getString(R.string.mobile_download_subtitles_current) : null, item -> {
                    dialog.clearBackstack(); // back to the rungs in place, not a level deeper
                    DownloadSubtitles.setLanguage(context, "");
                    back.run();
                }));
        for (com.liskovsoft.mediaserviceinterfaces.data.MediaSubtitle track : tracks) {
            dialog.appendSingleButton(UiOptionItem.from(track.getName(),
                    current.equals(track.getLanguageCode()) ? context.getString(R.string.mobile_download_subtitles_current) : null,
                    item -> {
                        dialog.clearBackstack();
                        DownloadSubtitles.setLanguage(context, track.getLanguageCode());
                        back.run();
                    }));
        }
        dialog.showDialog(context.getString(R.string.mobile_download_subtitles));
    }

    private static long lengthMs(MediaItemFormatInfo info) {
        try {
            return Long.parseLong(info.getLengthSeconds()) * 1000;
        } catch (RuntimeException e) {
            return -1;
        }
    }

    /**
     * Where the part starts and ends, then the rungs for it: the start and end frames from the
     * storyboard (the seek preview's), a two-handle slider, and the times to type for precision.
     */
    private static void askPart(Context context, Video video, String title, String author, String thumb,
                                List<DownloadOption> options, long lengthMs) {
        MaterialAlertDialogBuilder builder = new MaterialAlertDialogBuilder(context, R.style.MobileCastCodeDialog);
        View content = LayoutInflater.from(builder.getContext()).inflate(R.layout.dialog_mobile_download_part, null);
        TextInputLayout endLayout = content.findViewById(R.id.download_part_end_layout);
        EditText start = content.findViewById(R.id.download_part_start);
        EditText end = content.findViewById(R.id.download_part_end);
        RangeSlider slider = content.findViewById(R.id.download_part_slider);
        SeekFilmstrip startFrame = content.findViewById(R.id.download_part_start_frame);
        SeekFilmstrip endFrame = content.findViewById(R.id.download_part_end_frame);

        long lengthSec = lengthMs / 1000;
        boolean previews = lengthSec > 1;
        long startSec = previews ? Math.min(currentPositionMs(context, video) / 1000, lengthSec - 1) : 0;
        boolean[] syncing = {false};
        Runnable showFrames = () -> {
            long from = DownloadOptions.parseTime(start.getText());
            long to = DownloadOptions.parseTime(end.getText());
            if (from >= 0) {
                startFrame.update(from);
            }
            if (to > 0) {
                endFrame.update(Math.max(0, to - 1000)); // the last frame kept, not the one after
            }
        };

        if (previews) {
            for (SeekFilmstrip frame : new SeekFilmstrip[] {startFrame, endFrame}) {
                frame.setDimmed(false);
                frame.prepare(video.videoId);
            }
            slider.setValueTo(lengthSec);
            slider.setValues((float) startSec, (float) lengthSec);
            slider.addOnChangeListener((s, value, fromUser) -> {
                if (!fromUser) {
                    return;
                }
                List<Float> values = s.getValues();
                syncing[0] = true;
                start.setText(DownloadOptions.formatDuration(values.get(0).longValue() * 1000));
                end.setText(DownloadOptions.formatDuration(values.get(1).longValue() * 1000));
                syncing[0] = false;
                endLayout.setError(null);
                showFrames.run();
            });
        } else {
            content.findViewById(R.id.download_part_start_card).setVisibility(View.GONE);
            content.findViewById(R.id.download_part_end_card).setVisibility(View.GONE);
            slider.setVisibility(View.GONE);
        }
        start.setText(DownloadOptions.formatDuration(startSec * 1000));
        if (lengthMs > 0) {
            end.setText(DownloadOptions.formatDuration(lengthMs));
        }
        showFrames.run();

        // Typed times move the slider and the frames once they read as a time.
        TextWatcher typed = new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence text, int a, int b, int c) {}
            @Override public void onTextChanged(CharSequence text, int a, int b, int c) {}
            @Override public void afterTextChanged(Editable text) {
                if (syncing[0]) {
                    return;
                }
                endLayout.setError(null);
                long from = DownloadOptions.parseTime(start.getText());
                long to = DownloadOptions.parseTime(end.getText());
                if (previews && from >= 0 && to > from && to <= lengthMs) {
                    slider.setValues((float) (from / 1000), (float) (to / 1000));
                }
                showFrames.run();
            }
        };
        start.addTextChangedListener(typed);
        end.addTextChangedListener(typed);

        // Haptics.watch: frosted like every other alert (SheetGlass.frostAlert), and its taps click.
        AlertDialog alert = com.newtube.mobile.ui.common.Haptics.watch(builder
                .setTitle(R.string.mobile_download_part)
                .setView(content)
                .setNegativeButton(android.R.string.cancel, null)
                .setPositiveButton(R.string.mobile_download_part_next, null)
                .create());
        alert.setOnShowListener(d -> {
            View next = alert.getButton(AlertDialog.BUTTON_POSITIVE);
            next.setOnClickListener(v -> {
                long startMs = DownloadOptions.parseTime(start.getText());
                long endMs = DownloadOptions.parseTime(end.getText());
                if (lengthMs > 0 && endMs > lengthMs) {
                    endMs = lengthMs;
                }
                if (startMs < 0 || endMs <= startMs) {
                    endLayout.setError(context.getString(R.string.mobile_download_part_invalid));
                    return;
                }
                alert.dismiss();
                showOptions(context, video, title, author, thumb, options, lengthMs, startMs, endMs);
            });
            end.setOnEditorActionListener((v, actionId, event) -> next.performClick());
        });
        alert.show();
    }

    /** Where the player is in this video, when it is the one playing; else 0. */
    private static long currentPositionMs(Context context, Video video) {
        try {
            PlaybackPresenter playback = PlaybackPresenter.instance(context);
            Video playing = playback.getVideo();
            if (playing != null && video.videoId.equals(playing.videoId) && playback.getPlayer() != null) {
                return Math.max(0, playback.getPlayer().getPositionMs());
            }
        } catch (RuntimeException ignored) {
            // no player: from the start
        }
        return 0;
    }

    /** A part's share of the whole download's size; the whole size when the length is unknown. */
    private static long partBytes(long totalBytes, long lengthMs, long clipStartMs, long clipEndMs) {
        if (totalBytes <= 0 || lengthMs <= 0 || clipEndMs <= clipStartMs) {
            return totalBytes;
        }
        return totalBytes * Math.min(lengthMs, clipEndMs - clipStartMs) / lengthMs;
    }

    private static void start(Context context, Video video, String title, String author, String thumb,
                              DownloadOption option, boolean alreadyHere, boolean song) {
        start(context, video, title, author, thumb, option, alreadyHere, 0, 0, option.totalBytes, song);
    }

    private static void start(Context context, Video video, String title, String author, String thumb,
                              DownloadOption option, boolean alreadyHere, long clipStartMs, long clipEndMs,
                              long bytes, boolean song) {
        if (alreadyHere) {
            // NEWTUBE(snackbar): the same file is already on the device - say so rather
            // than queue a second copy under a "Download started".
            MobileSnackbar.show(context, context.getString(R.string.mobile_download_already_here),
                    context.getString(R.string.mobile_download_view), () -> openDownloads(context));
            return;
        }
        String size = DownloadOptions.formatBytes(bytes);
        DownloadItem item = DownloadItem.create(video.videoId, title != null ? title : video.videoId,
                author, thumb, option);
        item.clipStartMs = clipStartMs;
        item.clipEndMs = clipEndMs;
        MobileDownloadService.enqueue(context, item);
        DownloadDescription.save(context, video.videoId, sDescription);
        if (clipEndMs <= clipStartMs && !option.isAudioOnly()) { // a part's times wouldn't match the track
            DownloadSubtitles.save(context, video.videoId, DownloadSubtitles.pick(context, sSubtitles));
        }
        if (AutoDownload.mustWait(context)) { // issue #318: queued, it starts on Wi-Fi
            MobileSnackbar.show(context, context.getString(R.string.mobile_download_wifi_wait),
                    context.getString(R.string.mobile_download_view), () -> openDownloads(context));
            return;
        }
        // NEWTUBE(snackbar): confirm with the size, and a way to the Downloads tab.
        String started = size.isEmpty()
                ? context.getString(R.string.mobile_download_started)
                : context.getString(R.string.mobile_download_started_size, size);
        MobileSnackbar.show(context, started,
                context.getString(R.string.mobile_download_view), () -> openDownloads(context));
        rewordWhenDone(context, item, started, size);
    }

    /**
     * A small file can finish while its "Download started" message is still up (next to a pill that
     * already says "Downloaded"); reword the message when that happens. The listener lets go after
     * the item ends or after a few seconds, whichever comes first.
     */
    private static void rewordWhenDone(Context context, DownloadItem item, String started, String size) {
        DownloadRegistry registry = DownloadRegistry.instance(context);
        Handler main = new Handler(Looper.getMainLooper());
        DownloadRegistry.Listener[] holder = new DownloadRegistry.Listener[1];
        Runnable release = () -> registry.removeListener(holder[0]);
        holder[0] = () -> {
            if (item.isDone()) {
                MobileSnackbar.replaceText(started, size.isEmpty()
                        ? context.getString(R.string.mobile_download_done)
                        : context.getString(R.string.mobile_download_done_size, size));
                release.run();
            } else if (item.isFailed()) {
                release.run();
            }
        };
        registry.addListener(holder[0]);
        main.postDelayed(release, REWORD_WINDOW_MS);
    }

    /** The Downloads tab, as the download notification opens it. */
    private static void openDownloads(Context context) {
        context.startActivity(new Intent(context, MobileBrowseActivity.class)
                .setAction(MobileBrowseActivity.ACTION_OPEN_DOWNLOADS)
                .setFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_SINGLE_TOP
                        | Intent.FLAG_ACTIVITY_REORDER_TO_FRONT));
    }
}
