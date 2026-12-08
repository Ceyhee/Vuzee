package com.newtube.mobile.player;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import androidx.media3.common.C;
import androidx.media3.common.ColorInfo;
import androidx.media3.common.Format;
import androidx.media3.common.MimeTypes;

import org.junit.Test;

import java.util.Collections;

public class SafeLibgav1VideoRendererTest {

    @Test
    public void acceptsStandard8BitSdrAv1() {
        Format sdr = new Format.Builder()
                .setId("399")
                .setSampleMimeType(MimeTypes.VIDEO_AV1)
                .setCodecs("av01.0.09M.08")
                .setColorInfo(new ColorInfo.Builder().setLumaBitdepth(8).setChromaBitdepth(8).build())
                .setInitializationData(Collections.singletonList(new byte[]{(byte) 0x81, 0x09, 0x00, 0x00}))
                .build();
        assertFalse(SafeLibgav1VideoRenderer.isHighBitDepthAv1(sdr));
    }

    @Test
    public void detectsHighBitDepthAv1AcrossMetadataSources() {
        Format byCodec10 = new Format.Builder()
                .setSampleMimeType(MimeTypes.VIDEO_AV1)
                .setCodecs("av01.0.09M.10.0.110.09.16.09.0")
                .build();
        assertTrue(SafeLibgav1VideoRenderer.isHighBitDepthAv1(byCodec10));

        Format byColorInfo = new Format.Builder()
                .setSampleMimeType(MimeTypes.VIDEO_AV1)
                .setColorInfo(new ColorInfo.Builder().setLumaBitdepth(10).setChromaBitdepth(10).build())
                .build();
        assertTrue(SafeLibgav1VideoRenderer.isHighBitDepthAv1(byColorInfo));

        Format byPqTransfer = new Format.Builder()
                .setSampleMimeType(MimeTypes.VIDEO_AV1)
                .setColorInfo(new ColorInfo.Builder().setColorTransfer(C.COLOR_TRANSFER_ST2084).build())
                .build();
        assertTrue(SafeLibgav1VideoRenderer.isHighBitDepthAv1(byPqTransfer));

        Format byAv1cBox = new Format.Builder()
                .setSampleMimeType(MimeTypes.VIDEO_AV1)
                .setInitializationData(Collections.singletonList(new byte[]{(byte) 0x81, 0x09, 0x40, 0x00}))
                .build();
        assertTrue(SafeLibgav1VideoRenderer.isHighBitDepthAv1(byAv1cBox));

        Format byHdrItag = new Format.Builder()
                .setId("699")
                .setSampleMimeType(MimeTypes.VIDEO_AV1)
                .build();
        assertTrue(SafeLibgav1VideoRenderer.isHighBitDepthAv1(byHdrItag));
    }

    @Test
    public void distinguishes10BitFrom12BitAv1() {
        Format tenBit = new Format.Builder()
                .setSampleMimeType(MimeTypes.VIDEO_AV1)
                .setCodecs("av01.0.09M.10")
                .setColorInfo(new ColorInfo.Builder().setLumaBitdepth(10).setChromaBitdepth(10).build())
                .setInitializationData(Collections.singletonList(new byte[]{(byte) 0x81, 0x09, 0x40, 0x00}))
                .build();
        assertFalse(SafeLibgav1VideoRenderer.isBitDepth12Av1(tenBit));

        Format twelveBitCodec = new Format.Builder()
                .setSampleMimeType(MimeTypes.VIDEO_AV1)
                .setCodecs("av01.2.09M.12")
                .build();
        assertTrue(SafeLibgav1VideoRenderer.isBitDepth12Av1(twelveBitCodec));

        Format twelveBitAv1c = new Format.Builder()
                .setSampleMimeType(MimeTypes.VIDEO_AV1)
                .setInitializationData(Collections.singletonList(new byte[]{(byte) 0x81, 0x49, 0x60, 0x00}))
                .build();
        assertTrue(SafeLibgav1VideoRenderer.isBitDepth12Av1(twelveBitAv1c));
    }
}
