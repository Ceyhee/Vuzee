package com.newtube.mobile.player;

import android.os.Handler;
import android.util.Log;
import android.view.Surface;

import androidx.annotation.Nullable;
import androidx.media3.common.C;
import androidx.media3.common.ColorInfo;
import androidx.media3.common.Format;
import androidx.media3.common.MimeTypes;
import androidx.media3.common.util.TraceUtil;
import androidx.media3.common.util.Util;
import androidx.media3.decoder.CryptoConfig;
import androidx.media3.decoder.DecoderException;
import androidx.media3.decoder.VideoDecoderOutputBuffer;
import androidx.media3.decoder.av1.Gav1Decoder;
import androidx.media3.decoder.av1.Gav1DecoderException;
import androidx.media3.decoder.av1.Gav1Library;
import androidx.media3.exoplayer.DecoderReuseEvaluation;
import androidx.media3.exoplayer.ExoPlaybackException;
import androidx.media3.exoplayer.RendererCapabilities;
import androidx.media3.exoplayer.video.DecoderVideoRenderer;
import androidx.media3.exoplayer.video.VideoRendererEventListener;

import com.liskovsoft.smartyoutubetv2.common.exoplayer.selector.TrackSelectorUtil;
import com.liskovsoft.smartyoutubetv2.common.misc.NetPath;

import java.util.List;
import java.util.Locale;

/**
 * Software AV1 renderer backed by {@link Gav1Decoder} that:
 * <ol>
 *   <li>Probes native decoder initialization once per process ({@link #isDecoderUsable()}) so
 *       devices/emulators where {@code gav1Init} fails (e.g. {@code Neon is not supported} under
 *       ARM translation) never select a doomed renderer.</li>
 *   <li>Renders decoded planar YUV420 buffers onto any {@link Surface} ({@code TextureView} or
 *       {@code SurfaceView}) via {@link EglYuvSurfaceRenderer} (OpenGL ES 2.0 + Canvas fallback)
 *       instead of libgav1's fragile {@code ANativeWindow_lock(HAL_PIXEL_FORMAT_YV12)} path.</li>
 *   <li>Declines 10-bit/12-bit HDR AV1 by default so hardware/platform 10-bit decoders keep HDR
 *       streams, while optionally allowing 10-bit (downshifted to 8-bit by libgav1's YUV path)
 *       when forced as a fallback.</li>
 * </ol>
 */
public final class SafeLibgav1VideoRenderer extends DecoderVideoRenderer {
    private static final String TAG = "SafeLibgav1VideoRenderer";
    private static final int DEFAULT_NUM_OF_INPUT_BUFFERS = 4;
    private static final int DEFAULT_NUM_OF_OUTPUT_BUFFERS = 4;
    private static final int DEFAULT_INPUT_BUFFER_SIZE =
            Util.ceilDivide(1280, 64) * Util.ceilDivide(720, 64) * 6144 / 2;

    @Nullable
    private static volatile Boolean sDecoderUsable;

    private final int mThreads;
    private final int mNumInputBuffers;
    private final int mNumOutputBuffers;
    private final boolean mAllowTenBit;
    private final EglYuvSurfaceRenderer mEglRenderer = new EglYuvSurfaceRenderer();

    @Nullable
    private Gav1Decoder mDecoder;
    @Nullable
    private Surface mCurrentSurface;
    private boolean mSwappedModeForRender;

    public SafeLibgav1VideoRenderer(
            long allowedJoiningTimeMs,
            @Nullable Handler eventHandler,
            @Nullable VideoRendererEventListener eventListener,
            int maxDroppedFramesToNotify) {
        this(
                allowedJoiningTimeMs,
                eventHandler,
                eventListener,
                maxDroppedFramesToNotify,
                /* threads= */ 0,
                DEFAULT_NUM_OF_INPUT_BUFFERS,
                DEFAULT_NUM_OF_OUTPUT_BUFFERS,
                /* allowTenBit= */ false);
    }

    public SafeLibgav1VideoRenderer(
            long allowedJoiningTimeMs,
            @Nullable Handler eventHandler,
            @Nullable VideoRendererEventListener eventListener,
            int maxDroppedFramesToNotify,
            boolean allowTenBit) {
        this(
                allowedJoiningTimeMs,
                eventHandler,
                eventListener,
                maxDroppedFramesToNotify,
                /* threads= */ 0,
                DEFAULT_NUM_OF_INPUT_BUFFERS,
                DEFAULT_NUM_OF_OUTPUT_BUFFERS,
                allowTenBit);
    }

    public SafeLibgav1VideoRenderer(
            long allowedJoiningTimeMs,
            @Nullable Handler eventHandler,
            @Nullable VideoRendererEventListener eventListener,
            int maxDroppedFramesToNotify,
            int threads,
            int numInputBuffers,
            int numOutputBuffers,
            boolean allowTenBit) {
        super(allowedJoiningTimeMs, eventHandler, eventListener, maxDroppedFramesToNotify);
        mThreads = threads;
        mNumInputBuffers = numInputBuffers;
        mNumOutputBuffers = numOutputBuffers;
        mAllowTenBit = allowTenBit;
    }

    /**
     * Verifies once per process that {@code libgav1JNI.so} not only loads, but can actually
     * initialize a {@link Gav1Decoder} on this CPU/ABI.
     */
    public static boolean isDecoderUsable() {
        Boolean cached = sDecoderUsable;
        if (cached != null) {
            return cached;
        }
        synchronized (SafeLibgav1VideoRenderer.class) {
            if (sDecoderUsable != null) {
                return sDecoderUsable;
            }
            boolean usable = false;
            try {
                if (Gav1Library.isAvailable()) {
                    Gav1Decoder probe = new Gav1Decoder(1, 1, 1024, 1);
                    probe.release();
                    usable = true;
                }
            } catch (Throwable t) {
                Log.w(TAG, "libgav1 probe failed; disabling SafeLibgav1VideoRenderer: " + t.getMessage());
                NetPath.log("libgav1 probe=failed reason=" + t.getMessage());
            }
            sDecoderUsable = usable;
            return usable;
        }
    }

    @Override
    public String getName() {
        return "SafeLibgav1VideoRenderer";
    }

    @Override
    public int supportsFormat(Format format) {
        if (!MimeTypes.VIDEO_AV1.equalsIgnoreCase(format.sampleMimeType) || !isDecoderUsable()) {
            return RendererCapabilities.create(C.FORMAT_UNSUPPORTED_TYPE);
        }
        if (format.cryptoType != C.CRYPTO_TYPE_NONE) {
            return RendererCapabilities.create(C.FORMAT_UNSUPPORTED_DRM);
        }
        if (isBitDepth12Av1(format)) {
            return RendererCapabilities.create(C.FORMAT_UNSUPPORTED_SUBTYPE);
        }
        if (!mAllowTenBit && isHighBitDepthAv1(format)) {
            return RendererCapabilities.create(C.FORMAT_UNSUPPORTED_SUBTYPE);
        }
        return RendererCapabilities.create(
                C.FORMAT_HANDLED,
                ADAPTIVE_SEAMLESS,
                TUNNELING_NOT_SUPPORTED);
    }

    /**
     * Detects 10-bit or 12-bit AV1 from Media3 {@link ColorInfo}, RFC/ISOBMFF codec string
     * ({@code av01.P.LLT.DD...}), YouTube HDR itag/suffix, or the raw {@code av1C} config box.
     */
    static boolean isHighBitDepthAv1(@Nullable Format format) {
        if (format == null) {
            return false;
        }
        ColorInfo colorInfo = format.colorInfo;
        if (colorInfo != null) {
            if (colorInfo.lumaBitdepth > 8 || colorInfo.chromaBitdepth > 8) {
                return true;
            }
            if (colorInfo.colorTransfer == C.COLOR_TRANSFER_ST2084
                    || colorInfo.colorTransfer == C.COLOR_TRANSFER_HLG) {
                return true;
            }
        }
        if (isHighBitDepthAv1Codec(format.codecs)
                || TrackSelectorUtil.isHdrFormat(format.id, format.codecs)) {
            return true;
        }
        List<byte[]> initData = format.initializationData;
        if (initData != null) {
            for (byte[] data : initData) {
                // AV1CodecConfigurationRecord (av1C): byte 0 = 0x81 (marker=1, version=1),
                // byte 2 bit 6 (0x40) = high_bitdepth (10 or 12 bpp).
                if (data != null && data.length >= 3 && (data[0] & 0xFF) == 0x81 && (data[2] & 0x40) != 0) {
                    return true;
                }
            }
        }
        return false;
    }

    /** Detects 12-bit AV1 (libgav1JNI's YUV path supports 8-bit and 10-bit, not 12-bit). */
    static boolean isBitDepth12Av1(@Nullable Format format) {
        if (format == null) {
            return false;
        }
        ColorInfo colorInfo = format.colorInfo;
        if (colorInfo != null && (colorInfo.lumaBitdepth > 10 || colorInfo.chromaBitdepth > 10)) {
            return true;
        }
        if (format.codecs != null) {
            String lower = format.codecs.trim().toLowerCase(Locale.ROOT);
            if (lower.startsWith("av01.")) {
                String[] parts = lower.split("\\.");
                if (parts.length >= 4 && "12".equals(parts[3])) {
                    return true;
                }
            }
        }
        List<byte[]> initData = format.initializationData;
        if (initData != null) {
            for (byte[] data : initData) {
                // av1C byte 2: bit 6 (0x40) = high_bitdepth, bit 5 (0x20) = twelve_bit.
                if (data != null && data.length >= 3 && (data[0] & 0xFF) == 0x81
                        && (data[2] & 0x60) == 0x60) {
                    return true;
                }
            }
        }
        return false;
    }

    static boolean isHighBitDepthAv1Codec(@Nullable String codecs) {
        if (codecs == null) {
            return false;
        }
        String lower = codecs.trim().toLowerCase(Locale.ROOT);
        if (!lower.startsWith("av01.")) {
            return false;
        }
        String[] parts = lower.split("\\.");
        if (parts.length >= 4) {
            String bitDepth = parts[3];
            if ("10".equals(bitDepth) || "12".equals(bitDepth)) {
                return true;
            }
        }
        // Profile 2 (Professional) with 12-bit/10-bit or HDR transfer markers
        return parts.length >= 2 && "2".equals(parts[1]);
    }

    @Override
    public void handleMessage(int messageType, @Nullable Object message) throws ExoPlaybackException {
        if (messageType == MSG_SET_VIDEO_OUTPUT) {
            Surface nextSurface = message instanceof Surface ? (Surface) message : null;
            if (nextSurface != mCurrentSurface) {
                mEglRenderer.detachSurface();
                mCurrentSurface = nextSurface;
            }
        }
        super.handleMessage(messageType, message);
    }

    @Override
    protected Gav1Decoder createDecoder(Format format, @Nullable CryptoConfig cryptoConfig)
            throws Gav1DecoderException {
        TraceUtil.beginSection("createGav1Decoder");
        int initialInputBufferSize =
                format.maxInputSize != Format.NO_VALUE ? format.maxInputSize : DEFAULT_INPUT_BUFFER_SIZE;
        Gav1Decoder decoder =
                new Gav1Decoder(mNumInputBuffers, mNumOutputBuffers, initialInputBufferSize, mThreads);
        decoder.setOutputMode(C.VIDEO_OUTPUT_MODE_YUV);
        mDecoder = decoder;
        TraceUtil.endSection();
        return decoder;
    }

    @Override
    protected void setDecoderOutputMode(int outputMode) {
        if (mDecoder != null) {
            // Decode into planar YUV buffers instead of native ANativeWindow_lock(HAL_PIXEL_FORMAT_YV12),
            // then blit onto the target Surface via EglYuvSurfaceRenderer (works on both TextureView
            // and SurfaceView without ANativeWindow YV12 errors).
            mDecoder.setOutputMode(outputMode == C.VIDEO_OUTPUT_MODE_SURFACE_YUV
                    ? C.VIDEO_OUTPUT_MODE_YUV : outputMode);
        }
    }

    @Override
    protected void renderOutputBuffer(
            VideoDecoderOutputBuffer outputBuffer, long presentationTimeUs, Format outputFormat)
            throws DecoderException {
        if (outputBuffer.mode == C.VIDEO_OUTPUT_MODE_YUV && mCurrentSurface != null) {
            // Bridge YUV output through DecoderVideoRenderer's Surface path so video-size callbacks,
            // decoderCounters, and onRenderedFirstFrame(surface) fire identically to MediaCodec.
            outputBuffer.mode = C.VIDEO_OUTPUT_MODE_SURFACE_YUV;
            mSwappedModeForRender = true;
            try {
                super.renderOutputBuffer(outputBuffer, presentationTimeUs, outputFormat);
            } finally {
                mSwappedModeForRender = false;
            }
            return;
        }
        super.renderOutputBuffer(outputBuffer, presentationTimeUs, outputFormat);
    }

    @Override
    protected void renderOutputBufferToSurface(VideoDecoderOutputBuffer outputBuffer, Surface surface)
            throws DecoderException {
        if (mSwappedModeForRender) {
            // Restore mode BEFORE release so Gav1Decoder.releaseOutputBuffer skips gav1ReleaseFrame.
            outputBuffer.mode = C.VIDEO_OUTPUT_MODE_YUV;
            try {
                mEglRenderer.render(outputBuffer, surface);
            } finally {
                outputBuffer.release();
            }
            return;
        }
        if (mDecoder == null) {
            throw new DecoderException(
                    "Failed to render output buffer to surface: decoder is not initialized.");
        }
        mDecoder.renderToSurface(outputBuffer, surface);
        outputBuffer.release();
    }

    @Override
    protected void onDisabled() {
        mEglRenderer.release();
        super.onDisabled();
    }

    @Override
    protected void onReset() {
        mEglRenderer.release();
        super.onReset();
    }

    @Override
    protected DecoderReuseEvaluation canReuseDecoder(
            String decoderName, Format oldFormat, Format newFormat) {
        return new DecoderReuseEvaluation(
                decoderName,
                oldFormat,
                newFormat,
                DecoderReuseEvaluation.REUSE_RESULT_YES_WITHOUT_RECONFIGURATION,
                /* discardReasons= */ 0);
    }
}
