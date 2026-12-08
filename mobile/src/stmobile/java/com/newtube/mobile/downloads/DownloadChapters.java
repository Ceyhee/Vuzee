package com.newtube.mobile.downloads;

import androidx.annotation.Nullable;

import com.liskovsoft.smartyoutubetv2.common.app.models.data.Video;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Resolves video chapters for the download picker ("Download a chapter") and offline playback.
 *
 * <p>Uses YouTube's official chapter list when the video is currently loaded in the player
 * (supporting both creator-defined and auto-generated chapters), and falls back to parsing
 * timestamp lines in the video description (e.g. {@code 0:00 Intro}, {@code 01:23 - Topic},
 * {@code 1:05:10 Outro}).</p>
 */
public final class DownloadChapters {
    /** Matches timestamps like 0:00, 01:23, 1:02:03 with optional surrounding brackets. */
    private static final Pattern LINE_START_TIME = Pattern.compile(
            "^\\s*[\\[\\(]?((?:\\d{1,2}:)?\\d{1,2}:\\d{2})[\\]\\)]?\\s*[-–—:|•·]?\\s*(.+?)\\s*$");
    private static final Pattern LINE_END_TIME = Pattern.compile(
            "^\\s*(.+?)\\s*[-–—:|•·]?\\s*[\\[\\(]?((?:\\d{1,2}:)?\\d{1,2}:\\d{2})[\\]\\)]?\\s*$");

    @Nullable
    private static volatile String sActiveVideoId;
    @Nullable
    private static volatile List<Video> sActiveChapters;

    public static final class Chapter {
        public final String title;
        public final long startMs;
        public final long endMs;

        public Chapter(String title, long startMs, long endMs) {
            this.title = title;
            this.startMs = startMs;
            this.endMs = endMs;
        }
    }

    private DownloadChapters() {
    }

    /** Called by the playback screen whenever the active video's chapters update. */
    public static void setActiveChapters(@Nullable String videoId, @Nullable List<Video> chapters) {
        if (videoId == null || chapters == null || chapters.isEmpty()) {
            if (videoId == null || videoId.equals(sActiveVideoId)) {
                sActiveVideoId = null;
                sActiveChapters = null;
            }
            return;
        }
        sActiveVideoId = videoId;
        sActiveChapters = new ArrayList<>(chapters);
    }

    /**
     * Returns chapters with valid {@code startMs < endMs} ranges for {@code videoId}.
     * Prefers live YouTube chapter metadata when available, otherwise parses {@code description}.
     */
    public static List<Chapter> extract(@Nullable String videoId, @Nullable String description, long durationMs) {
        if (videoId != null && videoId.equals(sActiveVideoId)) {
            List<Video> active = sActiveChapters;
            if (active != null && !active.isEmpty()) {
                List<Chapter> resolved = fromVideos(active, durationMs);
                if (!resolved.isEmpty()) {
                    return resolved;
                }
            }
        }
        return parseFromDescription(description, durationMs);
    }

    /** Converts {@link Video} chapter entries (from the player) into bounded {@link Chapter} ranges. */
    public static List<Chapter> fromVideos(@Nullable List<Video> videos, long durationMs) {
        if (videos == null || videos.isEmpty()) {
            return Collections.emptyList();
        }
        List<RawEntry> raw = new ArrayList<>();
        for (Video v : videos) {
            if (v == null || v.startTimeMs < 0) {
                continue;
            }
            String title = v.title != null ? v.title.trim() : "";
            if (title.isEmpty()) {
                title = DownloadOptions.formatDuration(v.startTimeMs);
            }
            raw.add(new RawEntry(title, v.startTimeMs));
        }
        return buildRanges(raw, durationMs);
    }

    /** Parses chapter timestamps out of a plain-text YouTube description. */
    public static List<Chapter> parseFromDescription(@Nullable String description, long durationMs) {
        if (description == null || description.isEmpty()) {
            return Collections.emptyList();
        }
        List<RawEntry> raw = new ArrayList<>();
        String[] lines = description.split("\\r?\\n");
        for (String line : lines) {
            String trimmed = line.trim();
            if (trimmed.isEmpty() || trimmed.length() > 200) {
                continue;
            }
            String timeToken = null;
            String title = null;
            Matcher start = LINE_START_TIME.matcher(trimmed);
            if (start.matches()) {
                timeToken = start.group(1);
                title = start.group(2);
            } else {
                Matcher end = LINE_END_TIME.matcher(trimmed);
                if (end.matches()) {
                    title = end.group(1);
                    timeToken = end.group(2);
                }
            }
            if (timeToken == null || title == null) {
                continue;
            }
            long ms = DownloadOptions.parseTime(timeToken);
            if (ms < 0 || (durationMs > 0 && ms >= durationMs)) {
                continue;
            }
            String cleaned = cleanTitle(title);
            if (cleaned.isEmpty()) {
                cleaned = DownloadOptions.formatDuration(ms);
            }
            raw.add(new RawEntry(cleaned, ms));
        }
        if (raw.size() < 2) {
            return Collections.emptyList();
        }
        return buildRanges(raw, durationMs);
    }

    /** Turns parsed chapters into player {@link Video} chapter items (for offline playback). */
    public static List<Video> toPlayerVideos(@Nullable List<Chapter> chapters) {
        if (chapters == null || chapters.isEmpty()) {
            return Collections.emptyList();
        }
        List<Video> result = new ArrayList<>(chapters.size());
        for (Chapter ch : chapters) {
            Video v = new Video();
            v.isChapter = true;
            v.title = ch.title;
            v.startTimeMs = ch.startMs;
            v.badge = DownloadOptions.formatDuration(ch.startMs);
            result.add(v);
        }
        return result;
    }

    private static List<Chapter> buildRanges(List<RawEntry> raw, long durationMs) {
        if (raw.isEmpty()) {
            return Collections.emptyList();
        }
        Collections.sort(raw, Comparator.comparingLong(e -> e.startMs));
        List<RawEntry> unique = new ArrayList<>();
        for (RawEntry entry : raw) {
            if (unique.isEmpty() || unique.get(unique.size() - 1).startMs != entry.startMs) {
                unique.add(entry);
            }
        }
        if (unique.isEmpty()) {
            return Collections.emptyList();
        }
        List<Chapter> result = new ArrayList<>(unique.size());
        for (int i = 0; i < unique.size(); i++) {
            RawEntry cur = unique.get(i);
            long endMs = (i + 1 < unique.size()) ? unique.get(i + 1).startMs : durationMs;
            if (endMs <= cur.startMs) {
                continue;
            }
            result.add(new Chapter(cur.title, cur.startMs, endMs));
        }
        return result;
    }

    private static String cleanTitle(String raw) {
        String s = raw.trim();
        // Strip leading/trailing bullet/dash punctuation left around timestamps.
        while (!s.isEmpty() && "-–—:|•·".indexOf(s.charAt(0)) >= 0) {
            s = s.substring(1).trim();
        }
        while (!s.isEmpty() && "-–—:|•·".indexOf(s.charAt(s.length() - 1)) >= 0) {
            s = s.substring(0, s.length() - 1).trim();
        }
        return s;
    }

    private static final class RawEntry {
        final String title;
        final long startMs;

        RawEntry(String title, long startMs) {
            this.title = title;
            this.startMs = startMs;
        }
    }
}
