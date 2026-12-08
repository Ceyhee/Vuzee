package com.newtube.mobile.downloads;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

import java.io.File;
import java.io.FileOutputStream;
import java.nio.charset.StandardCharsets;

public class DownloadSubtitlesTest {
    @Rule
    public TemporaryFolder tmp = new TemporaryFolder();

    @Test
    public void acceptsValidVttWithOrWithoutBom() throws Exception {
        assertTrue(DownloadSubtitles.isValidSubtitleContent(
                "WEBVTT\n\n00:00:01.000 --> 00:00:03.000\nHello\n".getBytes(StandardCharsets.UTF_8), false));
        assertTrue(DownloadSubtitles.isValidSubtitleContent(
                "\uFEFFWEBVTT\r\nKind: captions\r\n".getBytes(StandardCharsets.UTF_8), false));

        File f = tmp.newFile("vid.en.vtt");
        try (FileOutputStream out = new FileOutputStream(f)) {
            out.write("WEBVTT\n\n00:00:00.000 --> 00:00:02.000\nHi\n".getBytes(StandardCharsets.UTF_8));
        }
        assertTrue(DownloadSubtitles.isValidSubtitleFile(f));
    }

    @Test
    public void acceptsValidTtmlAndRejectsHtmlOrEmpty() throws Exception {
        assertTrue(DownloadSubtitles.isValidSubtitleContent(
                "<?xml version=\"1.0\"?><tt xmlns=\"http://www.w3.org/ns/ttml\"><body></body></tt>"
                        .getBytes(StandardCharsets.UTF_8), true));
        assertFalse(DownloadSubtitles.isValidSubtitleContent(
                "<!DOCTYPE html><html><body>403 Forbidden</body></html>".getBytes(StandardCharsets.UTF_8), false));
        assertFalse(DownloadSubtitles.isValidSubtitleContent(
                "<!DOCTYPE html><html><body>Error</body></html>".getBytes(StandardCharsets.UTF_8), true));
        assertFalse(DownloadSubtitles.isValidSubtitleContent(new byte[0], false));

        File bad = tmp.newFile("vid.en.vtt");
        try (FileOutputStream out = new FileOutputStream(bad)) {
            out.write("<html>not vtt</html>".getBytes(StandardCharsets.UTF_8));
        }
        assertFalse(DownloadSubtitles.isValidSubtitleFile(bad));
        assertFalse(DownloadSubtitles.isValidSubtitleFile(null));
    }
}
