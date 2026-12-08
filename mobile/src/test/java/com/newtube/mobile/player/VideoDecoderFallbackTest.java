package com.newtube.mobile.player;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Before;
import org.junit.Test;

public class VideoDecoderFallbackTest {

    @Before
    public void setUp() {
        VideoDecoderFallback.clearAll();
    }

    @Test
    public void mediaCodecFailureEscalatesSwCodecThenLibgav1() {
        assertEquals(VideoDecoderFallback.MODE_DEFAULT, VideoDecoderFallback.currentMode("vid1"));

        int step1 = VideoDecoderFallback.onLocalVideoRendererError(
                "vid1", "MediaCodecVideoRenderer", /* hasSwMediaCodecAv1= */ true, /* libgav1Usable= */ true);
        assertEquals(VideoDecoderFallback.MODE_SW_MEDIACODEC, step1);
        assertTrue(VideoDecoderFallback.isActiveFor("vid1"));

        int step2 = VideoDecoderFallback.onLocalVideoRendererError(
                "vid1", "MediaCodecVideoRenderer", /* hasSwMediaCodecAv1= */ true, /* libgav1Usable= */ true);
        assertEquals(VideoDecoderFallback.MODE_FORCE_LIBGAV1, step2);

        int step3 = VideoDecoderFallback.onLocalVideoRendererError(
                "vid1", "SafeLibgav1VideoRenderer", /* hasSwMediaCodecAv1= */ true, /* libgav1Usable= */ true);
        assertEquals(VideoDecoderFallback.MODE_MEDIACODEC_ONLY, step3);
    }

    @Test
    public void skipsUnavailableSwMediaCodecAndJumpsToLibgav1() {
        int step1 = VideoDecoderFallback.onLocalVideoRendererError(
                "vid2", "MediaCodecVideoRenderer", /* hasSwMediaCodecAv1= */ false, /* libgav1Usable= */ true);
        assertEquals(VideoDecoderFallback.MODE_FORCE_LIBGAV1, step1);
    }

    @Test
    public void libgav1FailureJumpsDirectlyToMediaCodecOnly() {
        int step1 = VideoDecoderFallback.onLocalVideoRendererError(
                "vid3", "SafeLibgav1VideoRenderer", /* hasSwMediaCodecAv1= */ true, /* libgav1Usable= */ true);
        assertEquals(VideoDecoderFallback.MODE_MEDIACODEC_ONLY, step1);

        int step2 = VideoDecoderFallback.onLocalVideoRendererError(
                "vid3", "MediaCodecVideoRenderer", /* hasSwMediaCodecAv1= */ true, /* libgav1Usable= */ true);
        assertEquals(VideoDecoderFallback.MODE_SW_MEDIACODEC, step2);
    }

    @Test
    public void resetClearsOnlyMatchingVideo() {
        VideoDecoderFallback.onLocalVideoRendererError("vidA", "MediaCodecVideoRenderer", false, true);
        assertTrue(VideoDecoderFallback.isActiveFor("vidA"));
        assertFalse(VideoDecoderFallback.isActiveFor("vidB"));

        VideoDecoderFallback.reset("vidB");
        assertTrue(VideoDecoderFallback.isActiveFor("vidA"));

        VideoDecoderFallback.reset("vidA");
        assertFalse(VideoDecoderFallback.isActiveFor("vidA"));
        assertEquals(VideoDecoderFallback.MODE_DEFAULT, VideoDecoderFallback.currentMode("vidA"));
    }
}
